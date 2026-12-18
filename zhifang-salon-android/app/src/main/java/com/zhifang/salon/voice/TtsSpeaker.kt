package com.zhifang.salon.voice

import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.Locale

/** 离线中文语音播报（用于查询余额、核销完成与 RAG 回答播报） */
class TtsSpeaker(context: Context) {
    @Volatile
    private var ready = false

    private val tts: TextToSpeech? = runCatching {
        TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                runCatching {
                    tts?.language = Locale.CHINA
                    tts?.setSpeechRate(1.05f)
                    ready = true
                }
            }
        }
    }.getOrNull()

    fun speak(text: String) {
        if (!ready || text.isBlank()) return
        runCatching {
            tts?.language = Locale.CHINA
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "zhifang_${System.currentTimeMillis()}")
        }
    }

    fun shutdown() {
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
    }
}
