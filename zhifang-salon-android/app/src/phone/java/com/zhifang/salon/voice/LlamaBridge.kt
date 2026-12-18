package com.zhifang.salon.voice

/** 手机轻量版占位实现（不含 1GB 大模型与原生 llama.cpp 库） */
object LlamaBridge {
    fun isNativeAvailable(): Boolean = false
    fun isModelLoaded(): Boolean = false
    fun currentModelPath(): String = ""

    suspend fun loadModel(
        @Suppress("UNUSED_PARAMETER") filePath: String,
        @Suppress("UNUSED_PARAMETER") nThreads: Int = 4,
        @Suppress("UNUSED_PARAMETER") nCtx: Int = 2048
    ): Result<Unit> = Result.failure(UnsupportedOperationException("手机轻量版未内置大模型推理引擎"))

    suspend fun askSalonAssistant(
        @Suppress("UNUSED_PARAMETER") userSpeech: String,
        @Suppress("UNUSED_PARAMETER") retrievedRagContext: String
    ): String = ""

    suspend fun unload() = Unit
}
