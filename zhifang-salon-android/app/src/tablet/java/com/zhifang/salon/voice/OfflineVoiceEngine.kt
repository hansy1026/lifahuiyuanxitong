package com.zhifang.salon.voice

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Log
import com.k2fsa.sherpa.onnx.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 纯离线三段式语音管道（适配 vivo Pad3 骁龙 8s Gen 3）：
 * 1. 待命态：Sherpa-ONNX KWS（4.5MB int8）低功耗监听自定义中文唤醒词
 * 2. 唤醒态：Silero VAD（0.6MB）抗理发店吹风机噪声智能断句采集
 * 3. 转写态：SenseVoice-Small int8（228MB）约 0.15 秒离线转中文文字
 */
class OfflineVoiceEngine(
    private val context: Context,
    private val onWakeTriggered: () -> Unit,
    private val onTranscriptReady: (String) -> Unit
) {
    companion object {
        private const val TAG = "OfflineVoiceEngine"
        private const val SAMPLE_RATE = 16000
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var kws: KeywordSpotter? = null
    private var kwsStream: OnlineStream? = null
    private var vad: Vad? = null
    private var asr: OfflineRecognizer? = null

    private var audioRecord: AudioRecord? = null
    private var loopJob: Job? = null

    @Volatile
    private var activeCommandMode = false

    @Volatile
    private var finishSpeechRequested = false

    @Volatile
    private var resetCommandBufferRequested = false

    @Volatile
    private var wakeWordSuppressed = false

    @Volatile
    private var pendingKwsReset = false

    @Volatile
    private var pendingNewWakeWord: String? = null

    @Volatile
    private var restartAudioRequested = false

    @Volatile
    private var currentWakeWord = "小芳小芳"

    private val initializing = AtomicBoolean(false)

    private val _engineReady = MutableStateFlow(false)
    val engineReady: StateFlow<Boolean> = _engineReady

    private val _isRecordingCommand = MutableStateFlow(false)
    val isRecordingCommand: StateFlow<Boolean> = _isRecordingCommand

    private val _isProcessingSpeech = MutableStateFlow(false)
    val isProcessingSpeech: StateFlow<Boolean> = _isProcessingSpeech

    fun initialize(wakeWord: String) {
        currentWakeWord = wakeWord.ifBlank { "小芳小芳" }
        if (_engineReady.value || !initializing.compareAndSet(false, true)) return
        scope.launch {
            try {
                val modelRoot = copyAssetsIfNeeded()
                val kwFile = writeKeywordsFile(modelRoot, currentWakeWord)

                // 1. KWS 自定义唤醒词
                val kwsConfig = KeywordSpotterConfig(
                    featConfig = FeatureConfig(sampleRate = SAMPLE_RATE, featureDim = 80),
                    modelConfig = OnlineModelConfig(
                        transducer = OnlineTransducerModelConfig(
                            encoder = File(modelRoot, "kws/encoder-epoch-12-avg-2-chunk-16-left-64.int8.onnx").absolutePath,
                            decoder = File(modelRoot, "kws/decoder-epoch-12-avg-2-chunk-16-left-64.onnx").absolutePath,
                            joiner = File(modelRoot, "kws/joiner-epoch-12-avg-2-chunk-16-left-64.int8.onnx").absolutePath
                        ),
                        tokens = File(modelRoot, "kws/tokens.txt").absolutePath,
                        numThreads = 2,
                        debug = false,
                        provider = "cpu"
                    ),
                    maxActivePaths = 4,
                    keywordsFile = kwFile.absolutePath,
                    keywordsScore = 2.0f,
                    keywordsThreshold = 0.15f,
                    numTrailingBlanks = 2
                )
                kws = KeywordSpotter(assetManager = null, config = kwsConfig)
                kwsStream = kws?.createStream("")

                // 2. Silero VAD（抗吹风机稳态断句）
                val vadConfig = VadModelConfig(
                    sileroVadModelConfig = SileroVadModelConfig(
                        model = File(modelRoot, "vad/silero_vad.onnx").absolutePath,
                        threshold = 0.52f,
                        minSilenceDuration = 0.75f,
                        minSpeechDuration = 0.25f,
                        windowSize = 512,
                        maxSpeechDuration = 10.0f
                    ),
                    sampleRate = SAMPLE_RATE,
                    numThreads = 1,
                    provider = "cpu",
                    debug = false
                )
                vad = Vad(assetManager = null, config = vadConfig)

                // 3. SenseVoice-Small int8 中文离线识别
                val asrConfig = OfflineRecognizerConfig(
                    featConfig = FeatureConfig(sampleRate = SAMPLE_RATE, featureDim = 80),
                    modelConfig = OfflineModelConfig(
                        senseVoice = OfflineSenseVoiceModelConfig(
                            model = File(modelRoot, "asr/model.int8.onnx").absolutePath,
                            language = "zh",
                            useInverseTextNormalization = true
                        ),
                        tokens = File(modelRoot, "asr/tokens.txt").absolutePath,
                        numThreads = 4,
                        debug = false,
                        provider = "cpu"
                    )
                )
                asr = OfflineRecognizer(assetManager = null, config = asrConfig)
                _engineReady.value = true
                Log.i(TAG, "Offline voice engine initialized (wakeWord=$currentWakeWord)")
                startListeningLoop()
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to initialize offline voice engine", t)
                _engineReady.value = false
            } finally {
                initializing.set(false)
            }
        }
    }

    /** 热更新自定义中文唤醒词（交回音频采集单线程重建 kwsStream，避免 JNI 跨线程释放竞态） */
    fun updateWakeWord(newWord: String) {
        val clean = newWord.ifBlank { "小芳小芳" }
        if (clean == currentWakeWord && _engineReady.value) return
        currentWakeWord = clean
        pendingNewWakeWord = clean
    }

    /** App 从文件选择器/微信分享/后台切回前台，或导入大模型后强制确保麦克风录音流存活 */
    fun ensureListeningActive() {
        if (!_engineReady.value) return
        if (loopJob?.isActive != true) {
            startListeningLoop()
        } else {
            restartAudioRequested = true
        }
    }

    /**
     * 展板界面 / 锁屏界面期间禁止语音唤醒与指令采集，
     * 切回管理台后自动恢复 KWS 唤醒词监听（状态重置放在采集线程内执行避免 JNI 并发）
     */
    fun setWakeWordSuppressed(suppressed: Boolean) {
        wakeWordSuppressed = suppressed
        if (suppressed) {
            activeCommandMode = false
            finishSpeechRequested = false
            _isRecordingCommand.value = false
            _isProcessingSpeech.value = false
            pendingKwsReset = true
        } else {
            pendingKwsReset = true
        }
    }

    /** 手动点顶部按钮或语音唤醒后进入指令聆听态（持续录音，等待用户点「说完了」才送去识别） */
    fun enterCommandListeningMode() {
        if (wakeWordSuppressed) return
        finishSpeechRequested = false
        resetCommandBufferRequested = true
        _isProcessingSpeech.value = false
        activeCommandMode = true
        _isRecordingCommand.value = true
    }

    /** 用户点击「说完了」按钮：立刻结束本次录音并送 SenseVoice 转写 */
    fun finishSpeakingAndRecognize() {
        if (!activeCommandMode) return
        finishSpeechRequested = true
    }

    fun cancelCommandListeningMode() {
        activeCommandMode = false
        finishSpeechRequested = false
        resetCommandBufferRequested = true
        _isRecordingCommand.value = false
        _isProcessingSpeech.value = false
    }

    @SuppressLint("MissingPermission")
    private fun createAndStartRecorder(): AudioRecord? {
        val minBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(3200)

        val sources = listOf(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            MediaRecorder.AudioSource.MIC
        )
        for (src in sources) {
            val recorder = runCatching {
                AudioRecord(
                    src,
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuf * 2
                )
            }.getOrNull() ?: continue

            if (recorder.state == AudioRecord.STATE_INITIALIZED) {
                val started = runCatching {
                    recorder.startRecording()
                    recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING
                }.getOrDefault(false)
                if (started) {
                    return recorder
                }
            }
            runCatching { recorder.release() }
        }
        return null
    }

    private fun releaseRecorderSafely() {
        runCatching {
            audioRecord?.stop()
        }
        runCatching {
            audioRecord?.release()
        }
        audioRecord = null
    }

    @SuppressLint("MissingPermission")
    fun startListeningLoop() {
        if (loopJob?.isActive == true) {
            restartAudioRequested = true
            return
        }

        loopJob = scope.launch {
            val shortBuf = ShortArray(512)
            val floatBuf = FloatArray(512)
            val commandBuffer = ArrayList<Float>(SAMPLE_RATE * 15)
            val maxSamples = SAMPLE_RATE * 30 // 最长支持连续说 30 秒，绝不抢答
            var commandStartMillis = 0L
            var consecutiveReadErrors = 0

            audioRecord = createAndStartRecorder()

            while (isActive) {
                // 处理切回前台 / 选文件返回后的麦克风重建请求，解决 Android 14 / OriginOS 4 后台静音挂起问题
                if (restartAudioRequested || audioRecord == null || audioRecord?.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                    restartAudioRequested = false
                    consecutiveReadErrors = 0
                    releaseRecorderSafely()
                    delay(120L)
                    audioRecord = createAndStartRecorder()
                    if (audioRecord == null) {
                        delay(500L)
                        continue
                    }
                    pendingKwsReset = true
                    Log.i(TAG, "AudioRecord started/recovered successfully")
                }

                // 单线程安全热更新唤醒词（绝不跨线程释放 kwsStream）
                val newWord = pendingNewWakeWord
                if (newWord != null) {
                    pendingNewWakeWord = null
                    runCatching {
                        val modelRoot = File(context.filesDir, "sherpa_models")
                        writeKeywordsFile(modelRoot, newWord)
                        val line = PinyinPhonemeHelper.toKwsKeywordLine(newWord)
                        kwsStream?.release()
                        kwsStream = kws?.createStream(line)
                        Log.i(TAG, "Updated wake word safely on audio thread -> $line")
                    }.onFailure {
                        Log.e(TAG, "Failed to update wake word stream", it)
                    }
                }

                val recorder = audioRecord ?: continue
                val read = runCatching { recorder.read(shortBuf, 0, shortBuf.size) }.getOrDefault(-1)
                if (read <= 0) {
                    consecutiveReadErrors++
                    if (consecutiveReadErrors >= 15) {
                        Log.w(TAG, "AudioRecord read error ($read) x$consecutiveReadErrors, restarting recorder...")
                        restartAudioRequested = true
                        consecutiveReadErrors = 0
                    } else {
                        delay(20L)
                    }
                    continue
                }
                consecutiveReadErrors = 0

                // 展板或锁屏期间屏蔽 KWS 唤醒与指令录制，确保不会误唤醒
                if (wakeWordSuppressed) {
                    if (activeCommandMode) {
                        activeCommandMode = false
                        finishSpeechRequested = false
                        _isRecordingCommand.value = false
                        commandStartMillis = 0L
                        commandBuffer.clear()
                        vad?.reset()
                    }
                    if (pendingKwsReset) {
                        pendingKwsReset = false
                        val spotter = kws
                        val stream = kwsStream
                        if (spotter != null && stream != null) {
                            spotter.reset(stream)
                        }
                        vad?.reset()
                    }
                    continue
                }

                if (pendingKwsReset) {
                    pendingKwsReset = false
                    val spotter = kws
                    val stream = kwsStream
                    if (spotter != null && stream != null) {
                        spotter.reset(stream)
                    }
                    vad?.reset()
                }

                for (i in 0 until read) {
                    floatBuf[i] = shortBuf[i] / 32768.0f
                }

                if (!activeCommandMode) {
                    if (resetCommandBufferRequested) {
                        resetCommandBufferRequested = false
                        commandBuffer.clear()
                        commandStartMillis = 0L
                        vad?.reset()
                    }
                    // 常驻 KWS 唤醒词监听
                    val spotter = kws
                    val stream = kwsStream
                    if (spotter != null && stream != null) {
                        stream.acceptWaveform(floatBuf.copyOf(read), SAMPLE_RATE)
                        while (spotter.isReady(stream)) {
                            spotter.decode(stream)
                            val kw = spotter.getResult(stream).keyword
                            if (kw.isNotBlank()) {
                                Log.i(TAG, "Wake word detected: $kw")
                                spotter.reset(stream)
                                commandBuffer.clear()
                                resetCommandBufferRequested = false
                                finishSpeechRequested = false
                                vad?.reset()
                                commandStartMillis = System.currentTimeMillis()
                                activeCommandMode = true
                                _isRecordingCommand.value = true
                                _isProcessingSpeech.value = false
                                withContext(Dispatchers.Main) { onWakeTriggered() }
                                break
                            }
                        }
                    }
                } else {
                    if (resetCommandBufferRequested) {
                        resetCommandBufferRequested = false
                        commandBuffer.clear()
                        commandStartMillis = System.currentTimeMillis()
                        vad?.reset()
                    }
                    if (commandStartMillis == 0L) commandStartMillis = System.currentTimeMillis()

                    for (i in 0 until read) {
                        if (commandBuffer.size < maxSamples) {
                            commandBuffer.add(floatBuf[i])
                        }
                    }

                    // 仅在用户主动点击「说完了」或达到 30 秒上限时才结束录制并识别，绝不中途打断
                    val reachedLimit = commandBuffer.size >= maxSamples
                    if (finishSpeechRequested || reachedLimit) {
                        val samples = commandBuffer.toFloatArray()
                        activeCommandMode = false
                        finishSpeechRequested = false
                        _isRecordingCommand.value = false
                        _isProcessingSpeech.value = true
                        commandStartMillis = 0L
                        commandBuffer.clear()
                        vad?.reset()
                        runAsrAndDispatch(samples)
                        _isProcessingSpeech.value = false
                    }
                }
            }
        }
    }

    private suspend fun runAsrAndDispatch(samples: FloatArray) {
        val recognizer = asr ?: return
        if (samples.size < SAMPLE_RATE / 4) {
            withContext(Dispatchers.Main) { onTranscriptReady("") }
            return
        }
        val text = runCatching {
            val stream = recognizer.createStream()
            stream.acceptWaveform(samples, SAMPLE_RATE)
            recognizer.decode(stream)
            val res = recognizer.getResult(stream).text.trim()
            stream.release()
            res
        }.getOrDefault("")
        withContext(Dispatchers.Main) {
            onTranscriptReady(text)
        }
    }

    private fun copyAssetsIfNeeded(): File {
        val destRoot = File(context.filesDir, "sherpa_models")
        val required = listOf(
            "kws/encoder-epoch-12-avg-2-chunk-16-left-64.int8.onnx",
            "kws/decoder-epoch-12-avg-2-chunk-16-left-64.onnx",
            "kws/joiner-epoch-12-avg-2-chunk-16-left-64.int8.onnx",
            "kws/tokens.txt",
            "asr/model.int8.onnx",
            "asr/tokens.txt",
            "vad/silero_vad.onnx"
        )
        for (rel in required) {
            val outFile = File(destRoot, rel)
            if (!outFile.exists() || outFile.length() == 0L) {
                outFile.parentFile?.mkdirs()
                context.assets.open("models/$rel").use { input ->
                    outFile.outputStream().use { output -> input.copyTo(output) }
                }
            }
        }
        return destRoot
    }

    private fun writeKeywordsFile(modelRoot: File, wakeWord: String): File {
        val f = File(modelRoot, "kws/custom_keywords.txt")
        f.parentFile?.mkdirs()
        val line = PinyinPhonemeHelper.toKwsKeywordLine(wakeWord)
        f.writeText("$line\n", Charsets.UTF_8)
        return f
    }

    fun release() {
        loopJob?.cancel()
        runCatching {
            audioRecord?.stop()
            audioRecord?.release()
        }
        audioRecord = null
        runCatching { kwsStream?.release() }
        runCatching { kws?.release() }
        runCatching { vad?.release() }
        runCatching { asr?.release() }
        scope.cancel()
    }
}
