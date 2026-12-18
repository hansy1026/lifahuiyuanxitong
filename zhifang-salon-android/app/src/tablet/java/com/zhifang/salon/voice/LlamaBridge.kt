package com.zhifang.salon.voice

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/**
 * 方案 B：通过 Android NDK + llama.cpp JNI 在 vivo Pad3 本地加载外置 qwen2.5-1.5b-instruct-q4_k_m.gguf
 * - 模型文件不打进 APK（避免 1.3GB 臃肿包），运行时按需从平板外置目录加载
 * - 负责自由口语问答与门店统计智能回答（标准收银高频指令仍优先走毫秒级 CommandParser）
 */
object LlamaBridge {
    private const val TAG = "LlamaBridge"
    private var nativeReady = false
    private var modelHandle: Long = 0L
    private var loadedPath: String = ""
    private val mutex = Mutex()

    init {
        runCatching {
            System.loadLibrary("zhifang_llama")
            nativeInitBackend()
            nativeReady = true
            Log.i(TAG, "libzhifang_llama loaded successfully")
        }.onFailure {
            Log.e(TAG, "Failed to load libzhifang_llama", it)
            nativeReady = false
        }
    }

    private external fun nativeInitBackend()
    private external fun nativeLoadModel(modelPath: String, nThreads: Int, nCtx: Int): Long
    private external fun nativeGenerateBytes(handle: Long, promptUtf8: ByteArray, maxTokens: Int): ByteArray?
    private external fun nativeUnloadModel(handle: Long)

    fun isNativeAvailable(): Boolean = nativeReady
    fun isModelLoaded(): Boolean = modelHandle != 0L
    fun currentModelPath(): String = loadedPath

    suspend fun loadModel(filePath: String, nThreads: Int = 4, nCtx: Int = 2048): Result<Unit> =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                if (!nativeReady) {
                    return@withContext Result.failure(IllegalStateException("原生 llama.cpp 库未加载"))
                }
                val f = File(filePath)
                if (!f.exists() || !f.canRead()) {
                    return@withContext Result.failure(IllegalArgumentException("找不到模型文件：$filePath"))
                }
                if (modelHandle != 0L && loadedPath == filePath) {
                    return@withContext Result.success(Unit)
                }
                if (modelHandle != 0L) {
                    nativeUnloadModel(modelHandle)
                    modelHandle = 0L
                    loadedPath = ""
                }
                val h = nativeLoadModel(filePath, nThreads, nCtx)
                if (h == 0L) {
                    Result.failure(IllegalStateException("GGUF 模型加载失败，请确认文件完整且内存充足"))
                } else {
                    modelHandle = h
                    loadedPath = filePath
                    Result.success(Unit)
                }
            }
        }

    suspend fun askSalonAssistant(userSpeech: String, retrievedRagContext: String): String =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                if (modelHandle == 0L) return@withContext ""
                val prompt = buildString {
                    append("<|im_start|>system\n")
                    append("你是「志芳发艺」理发店的离线 RAG 智能助手。你必须严格依据下面从本地 SQLite 数据库实时检索出来的证据片段回答问题：\n")
                    append("1. 只能陈述检索证据中明确存在的会员、余额、次卡、活动、价格或统计数字，绝不编造；\n")
                    append("2. 如果检索结果里没有该会员或活动，直接如实回答“本地数据库里未查到相关记录”；\n")
                    append("3. 用简洁、自然、口语化的简体中文回答，控制在 100 字以内方便语音播报。\n")
                    append("【本地数据库 RAG 实时检索结果】\n")
                    append(retrievedRagContext)
                    append("\n<|im_end|>\n")
                    append("<|im_start|>user\n")
                    append(userSpeech)
                    append("\n<|im_end|>\n")
                    append("<|im_start|>assistant\n")
                }
                runCatching {
                    val promptBytes = prompt.toByteArray(Charsets.UTF_8)
                    val outBytes = nativeGenerateBytes(modelHandle, promptBytes, 180)
                    if (outBytes != null && outBytes.isNotEmpty()) {
                        String(outBytes, Charsets.UTF_8).trim()
                    } else ""
                }.getOrDefault("")
            }
        }

    suspend fun unload() = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (modelHandle != 0L) {
                nativeUnloadModel(modelHandle)
                modelHandle = 0L
                loadedPath = ""
            }
        }
    }
}
