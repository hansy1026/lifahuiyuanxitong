#include <jni.h>
#include <android/log.h>
#include <algorithm>
#include <string>
#include <vector>
#include <mutex>
#include <cstring>
#include "llama.h"

#define LOG_TAG "ZhifangLlama"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace {
struct LlamaSession {
    llama_model* model = nullptr;
    llama_context* ctx = nullptr;
    const llama_vocab* vocab = nullptr;
    int n_ctx = 2048;
    int n_batch = 512;
    int n_ubatch = 256;
    int n_threads = 4;
    std::mutex mtx;
};

std::once_flag g_backend_init_flag;

jbyteArray toJavaByteArray(JNIEnv* env, const std::string& str) {
    const jsize len = static_cast<jsize>(str.size());
    jbyteArray arr = env->NewByteArray(len);
    if (!arr) return nullptr;
    if (len > 0) {
        env->SetByteArrayRegion(arr, 0, len, reinterpret_cast<const jbyte*>(str.data()));
    }
    return arr;
}
}

extern "C" {

JNIEXPORT void JNICALL
Java_com_zhifang_salon_voice_LlamaBridge_nativeInitBackend(JNIEnv*, jobject) {
    std::call_once(g_backend_init_flag, []() {
        llama_backend_init();
        LOGI("llama.cpp backend initialized");
    });
}

JNIEXPORT jlong JNICALL
Java_com_zhifang_salon_voice_LlamaBridge_nativeLoadModel(
    JNIEnv* env,
    jobject,
    jstring jModelPath,
    jint nThreads,
    jint nCtx
) {
    try {
        if (!jModelPath) return 0L;
        const char* path = env->GetStringUTFChars(jModelPath, nullptr);
        if (!path) return 0L;
        std::string modelPath(path);
        env->ReleaseStringUTFChars(jModelPath, path);

        std::call_once(g_backend_init_flag, []() {
            llama_backend_init();
        });

        llama_model_params mparams = llama_model_default_params();
        mparams.n_gpu_layers = 0; // CPU ARM64 稳态运行，兼容所有驱动
        mparams.use_mmap = true;

        llama_model* model = llama_model_load_from_file(modelPath.c_str(), mparams);
        if (!model) {
            LOGE("Failed to load GGUF model: %s", modelPath.c_str());
            return 0L;
        }

        llama_context_params cparams = llama_context_default_params();
        cparams.n_ctx = nCtx > 512 ? nCtx : 2048;
        cparams.n_batch = 512;
        cparams.n_ubatch = 256;
        cparams.n_threads = nThreads > 0 ? nThreads : 4;
        cparams.n_threads_batch = cparams.n_threads;

        llama_context* ctx = llama_init_from_model(model, cparams);
        if (!ctx) {
            LOGE("Failed to create llama_context");
            llama_model_free(model);
            return 0L;
        }

        auto* session = new LlamaSession();
        session->model = model;
        session->ctx = ctx;
        session->vocab = llama_model_get_vocab(model);
        session->n_ctx = cparams.n_ctx;
        session->n_batch = cparams.n_batch;
        session->n_ubatch = cparams.n_ubatch;
        session->n_threads = cparams.n_threads;

        LOGI("Loaded Qwen GGUF successfully: %s (n_ctx=%d, n_batch=%d, n_ubatch=%d)",
             modelPath.c_str(), session->n_ctx, session->n_batch, session->n_ubatch);
        return reinterpret_cast<jlong>(session);
    } catch (...) {
        LOGE("Unexpected C++ exception in nativeLoadModel");
        return 0L;
    }
}

JNIEXPORT jbyteArray JNICALL
Java_com_zhifang_salon_voice_LlamaBridge_nativeGenerateBytes(
    JNIEnv* env,
    jobject,
    jlong handle,
    jbyteArray jPromptUtf8,
    jint maxTokens
) {
    try {
        if (handle == 0L || !jPromptUtf8) {
            return toJavaByteArray(env, "");
        }
        const jsize promptLen = env->GetArrayLength(jPromptUtf8);
        if (promptLen <= 0) {
            return toJavaByteArray(env, "");
        }

        std::string prompt(static_cast<size_t>(promptLen), '\0');
        env->GetByteArrayRegion(jPromptUtf8, 0, promptLen, reinterpret_cast<jbyte*>(&prompt[0]));

        auto* session = reinterpret_cast<LlamaSession*>(handle);
        std::lock_guard<std::mutex> lock(session->mtx);
        if (!session->ctx || !session->vocab) {
            return toJavaByteArray(env, "");
        }

        llama_kv_cache_clear(session->ctx);

        const int n_prompt = -llama_tokenize(
            session->vocab,
            prompt.c_str(),
            static_cast<int32_t>(prompt.size()),
            nullptr,
            0,
            true,
            true
        );
        if (n_prompt <= 0) {
            LOGE("llama_tokenize returned %d", n_prompt);
            return toJavaByteArray(env, "");
        }

        std::vector<llama_token> prompt_tokens(static_cast<size_t>(n_prompt));
        if (llama_tokenize(
                session->vocab,
                prompt.c_str(),
                static_cast<int32_t>(prompt.size()),
                prompt_tokens.data(),
                static_cast<int32_t>(prompt_tokens.size()),
                true,
                true) < 0) {
            LOGE("llama_tokenize second pass failed");
            return toJavaByteArray(env, "");
        }

        const int limit = std::clamp(static_cast<int>(maxTokens > 0 ? maxTokens : 180), 16, 384);
        const int maxPromptTokens = std::max(128, session->n_ctx - limit - 32);
        if (static_cast<int>(prompt_tokens.size()) > maxPromptTokens) {
            LOGI("Truncating prompt tokens from %zu to %d to fit n_ctx=%d",
                 prompt_tokens.size(), maxPromptTokens, session->n_ctx);
            prompt_tokens.resize(static_cast<size_t>(maxPromptTokens));
        }

        // 严格按 <= n_ubatch (256) 分块 prefill，彻底杜绝超 n_batch 触发 GGML_ASSERT 闪退
        const int chunkLimit = std::min(session->n_batch, session->n_ubatch);
        const int totalPrompt = static_cast<int>(prompt_tokens.size());
        for (int offset = 0; offset < totalPrompt; offset += chunkLimit) {
            const int chunkSize = std::min(chunkLimit, totalPrompt - offset);
            llama_batch batch = llama_batch_get_one(prompt_tokens.data() + offset, chunkSize);
            if (llama_decode(session->ctx, batch) != 0) {
                LOGE("llama_decode failed on prompt chunk offset=%d size=%d total=%d",
                     offset, chunkSize, totalPrompt);
                return toJavaByteArray(env, "");
            }
        }

        auto sparams = llama_sampler_chain_default_params();
        llama_sampler* smpl = llama_sampler_chain_init(sparams);
        llama_sampler_chain_add(smpl, llama_sampler_init_temp(0.2f));
        llama_sampler_chain_add(smpl, llama_sampler_init_top_p(0.9f, 1));
        llama_sampler_chain_add(smpl, llama_sampler_init_dist(42));

        std::string output;
        output.reserve(512);
        for (int i = 0; i < limit; ++i) {
            llama_token new_token = llama_sampler_sample(smpl, session->ctx, -1);
            if (llama_vocab_is_eog(session->vocab, new_token)) {
                break;
            }

            char buf[256];
            int n = llama_token_to_piece(session->vocab, new_token, buf, sizeof(buf), 0, true);
            if (n > 0) {
                output.append(buf, static_cast<size_t>(n));
                const size_t endPos = output.find("<|im_end|>");
                if (endPos != std::string::npos) {
                    output.erase(endPos);
                    break;
                }
            }

            llama_batch nextBatch = llama_batch_get_one(&new_token, 1);
            if (llama_decode(session->ctx, nextBatch) != 0) {
                LOGE("llama_decode failed during generation step %d", i);
                break;
            }
        }

        llama_sampler_free(smpl);
        // 返回原始 UTF-8 字节数组，交由 Kotlin String(bytes, UTF_8) 安全解码，杜绝 NewStringUTF 崩溃
        return toJavaByteArray(env, output);
    } catch (...) {
        LOGE("Unexpected C++ exception in nativeGenerateBytes");
        return toJavaByteArray(env, "");
    }
}

JNIEXPORT void JNICALL
Java_com_zhifang_salon_voice_LlamaBridge_nativeUnloadModel(
    JNIEnv*,
    jobject,
    jlong handle
) {
    if (handle == 0L) return;
    auto* session = reinterpret_cast<LlamaSession*>(handle);
    {
        std::lock_guard<std::mutex> lock(session->mtx);
        if (session->ctx) {
            llama_free(session->ctx);
            session->ctx = nullptr;
        }
        if (session->model) {
            llama_model_free(session->model);
            session->model = nullptr;
        }
    }
    delete session;
    LOGI("Unloaded Qwen GGUF model");
}

} // extern "C"
