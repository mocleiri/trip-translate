#include <jni.h>
#include <android/log.h>
#include <ggml-backend.h>
#include <llama.h>

#include <algorithm>
#include <sys/stat.h>
#include <string>
#include <vector>

#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, "llama-android", __VA_ARGS__)
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, "llama-android", __VA_ARGS__)

static void llama_android_log(ggml_log_level level, const char * text, void *) {
    if (!text) return;
    const android_LogPriority priority = level == GGML_LOG_LEVEL_ERROR
            ? ANDROID_LOG_ERROR
            : level == GGML_LOG_LEVEL_WARN ? ANDROID_LOG_WARN : ANDROID_LOG_INFO;
    __android_log_print(priority, "llama-android", "%s", text);
}

static void log_backend_inventory() {
    const size_t count = ggml_backend_reg_count();
    LOGI("backend inventory count=%zu", count);
    for (size_t index = 0; index < count; ++index) {
        const ggml_backend_reg_t backend = ggml_backend_reg_get(index);
        const char * name = backend == nullptr ? nullptr : ggml_backend_reg_name(backend);
        LOGI("backend[%zu]=%s", index, name == nullptr ? "<unknown>" : name);
    }
}

struct Engine {
    llama_model * model = nullptr;
    llama_context * context = nullptr;
};

static std::string jstring_to_string(JNIEnv * env, jstring value) {
    const char * chars = env->GetStringUTFChars(value, nullptr);
    std::string result(chars ? chars : "");
    if (chars) env->ReleaseStringUTFChars(value, chars);
    return result;
}

static jstring native_error(JNIEnv * env, const std::string & message) {
    jclass exception_class = env->FindClass("java/lang/IllegalStateException");
    if (exception_class) {
        env->ThrowNew(exception_class, message.c_str());
    }
    return nullptr;
}

extern "C" JNIEXPORT jlong JNICALL
Java_com_example_instantvoicetranslate_translation_LlamaCppEngine_nativeLoad(
        JNIEnv * env, jobject, jstring path, jstring native_lib_dir, jint context_size, jint threads) {
    llama_log_set(llama_android_log, nullptr);

    const std::string native_lib_path = jstring_to_string(env, native_lib_dir);
    llama_backend_init();
    // Initialize the registry before loading the packaged dynamically-linked
    // CPU backend libraries. Loading them before backend init leaves the
    // registry empty and causes llama.cpp to report "no backends are loaded".
    LOGI("Loading backends from %s", native_lib_path.c_str());
    ggml_backend_load_all_from_path(native_lib_path.c_str());
    auto * engine = new Engine();

    auto model_params = llama_model_default_params();
    model_params.n_gpu_layers = 0;
    const std::string model_path = jstring_to_string(env, path);
    struct stat model_stat{};
    const bool stat_ok = stat(model_path.c_str(), &model_stat) == 0;
    LOGI("model load start path=%s exists=%s size=%lld context=%d threads=%d gpu_layers=%d",
         model_path.c_str(), stat_ok ? "true" : "false",
         stat_ok ? static_cast<long long>(model_stat.st_size) : -1LL,
         context_size, threads, model_params.n_gpu_layers);
    log_backend_inventory();
    engine->model = llama_model_load_from_file(model_path.c_str(), model_params);
    if (!engine->model) {
        LOGE("model load failed path=%s", model_path.c_str());
        delete engine;
        llama_backend_free();
        return 0;
    }

    auto context_params = llama_context_default_params();
    context_params.n_ctx = static_cast<uint32_t>(std::max(256, context_size));
    context_params.n_batch = context_params.n_ctx;
    context_params.n_threads = std::max(1, threads);
    context_params.n_threads_batch = context_params.n_threads;
    engine->context = llama_init_from_model(engine->model, context_params);
    if (!engine->context) {
        LOGE("context init failed context=%d batch=%u threads=%d",
             context_size, context_params.n_batch, context_params.n_threads);
        llama_model_free(engine->model);
        delete engine;
        llama_backend_free();
        return 0;
    }
    LOGI("model load success context=%u batch=%u threads=%d",
         llama_n_ctx(engine->context), llama_n_batch(engine->context),
         context_params.n_threads);
    return reinterpret_cast<jlong>(engine);
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_example_instantvoicetranslate_translation_LlamaCppEngine_nativeGenerate(
        JNIEnv * env, jobject, jlong handle, jstring prompt, jint max_tokens) {
    auto * engine = reinterpret_cast<Engine *>(handle);
    if (!engine || !engine->model || !engine->context) return env->NewStringUTF("");

    const auto * vocab = llama_model_get_vocab(engine->model);
    const std::string input = jstring_to_string(env, prompt);
    const int token_capacity = static_cast<int>(llama_n_ctx(engine->context));
    const int limit = std::max(1, static_cast<int>(max_tokens));
    const int prompt_capacity = token_capacity - limit;
    if (prompt_capacity <= 0) {
        return native_error(env, "maxTokens must be smaller than the llama context size");
    }
    std::vector<llama_token> tokens(static_cast<size_t>(prompt_capacity));
    const int token_count = llama_tokenize(
            vocab, input.c_str(), static_cast<int>(input.size()), tokens.data(), prompt_capacity, false, true);
    if (token_count < 0) {
        return native_error(env, "prompt exceeds the llama context size after reserving generation tokens");
    }
    tokens.resize(static_cast<size_t>(token_count));

    auto batch = llama_batch_get_one(tokens.data(), token_count);
    if (llama_decode(engine->context, batch) != 0) {
        return native_error(env, "llama failed to decode the prompt");
    }

    auto * sampler = llama_sampler_init_greedy();
    std::string output;
    for (int i = 0; i < limit; ++i) {
        llama_token token = llama_sampler_sample(sampler, engine->context, -1);
        if (llama_vocab_is_eog(vocab, token)) break;
        char piece[512];
        const int length = llama_token_to_piece(vocab, token, piece, sizeof(piece), 0, false);
        if (length > 0) output.append(piece, static_cast<size_t>(length));
        llama_sampler_accept(sampler, token);
        batch = llama_batch_get_one(&token, 1);
        if (llama_decode(engine->context, batch) != 0) {
            llama_sampler_free(sampler);
            return native_error(env, "llama failed while generating a response");
        }
    }
    llama_sampler_free(sampler);
    return env->NewStringUTF(output.c_str());
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_instantvoicetranslate_translation_LlamaCppEngine_nativeReset(
        JNIEnv *, jobject, jlong handle) {
    auto * engine = reinterpret_cast<Engine *>(handle);
    if (engine && engine->context) {
        llama_memory_clear(llama_get_memory(engine->context), true);
    }
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_instantvoicetranslate_translation_LlamaCppEngine_nativeFree(
        JNIEnv *, jobject, jlong handle) {
    auto * engine = reinterpret_cast<Engine *>(handle);
    if (!engine) return;
    llama_free(engine->context);
    llama_model_free(engine->model);
    delete engine;
    llama_backend_free();
}
