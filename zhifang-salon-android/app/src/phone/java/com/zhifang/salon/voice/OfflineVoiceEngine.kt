package com.zhifang.salon.voice

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** 手机轻量版占位实现（精简掉 233MB 离线语音模型，减小安装包体积并省电） */
class OfflineVoiceEngine(
    @Suppress("UNUSED_PARAMETER") context: Context,
    @Suppress("UNUSED_PARAMETER") onWakeTriggered: () -> Unit,
    @Suppress("UNUSED_PARAMETER") onTranscriptReady: (String) -> Unit
) {
    val engineReady: StateFlow<Boolean> = MutableStateFlow(false)
    val isRecordingCommand: StateFlow<Boolean> = MutableStateFlow(false)
    val isProcessingSpeech: StateFlow<Boolean> = MutableStateFlow(false)

    fun initialize(@Suppress("UNUSED_PARAMETER") wakeWord: String) = Unit
    fun updateWakeWord(@Suppress("UNUSED_PARAMETER") newWord: String) = Unit
    fun setWakeWordSuppressed(@Suppress("UNUSED_PARAMETER") suppressed: Boolean) = Unit
    fun enterCommandListeningMode() = Unit
    fun finishSpeakingAndRecognize() = Unit
    fun cancelCommandListeningMode() = Unit
    fun ensureListeningActive() = Unit
    fun startListeningLoop() = Unit
    fun release() = Unit
}
