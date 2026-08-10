#include <jni.h>
#include <android/log.h>
#include <fcntl.h>
#include <ggml-backend.h>
#include <llama.h>
#include <sched.h>
#include <sys/mman.h>
#include <sys/stat.h>
#include <unistd.h>

#include <algorithm>
#include <chrono>
#include <cstdio>
#include <mutex>
#include <string>
#include <string_view>
#include <vector>

#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, "llama-android", __VA_ARGS__)
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, "llama-android", __VA_ARGS__)

static void bind_to_performance_cores() {
    long num_cores = sysconf(_SC_NPROCESSORS_CONF);
    if (num_cores <= 4) return;

    std::vector<std::pair<long, int>> core_freqs;
    for (int i = 0; i < num_cores; ++i) {
        char path[128];
        snprintf(path, sizeof(path), "/sys/devices/system/cpu/cpu%d/cpufreq/cpuinfo_max_freq", i);
        FILE * f = fopen(path, "r");
        long max_freq = 0;
        if (f) {
            if (fscanf(f, "%ld", &max_freq) != 1) max_freq = 0;
            fclose(f);
        }
        if (max_freq <= 0) {
            max_freq = (i >= num_cores / 2) ? 2000000 + i * 100000 : 1000000;
        }
        core_freqs.push_back({max_freq, i});
    }

    std::sort(core_freqs.rbegin(), core_freqs.rend());

    cpu_set_t cpuset;
    CPU_ZERO(&cpuset);
    const size_t cores_to_bind = std::min<size_t>(6, core_freqs.size());
    for (size_t i = 0; i < cores_to_bind; ++i) {
        CPU_SET(core_freqs[i].second, &cpuset);
    }

    if (sched_setaffinity(0, sizeof(cpu_set_t), &cpuset) == 0) {
        LOGI("Bound inference thread to %zu performance cores", cores_to_bind);
    }
}

static void prefault_model_file(const std::string & model_path) {
    int fd = open(model_path.c_str(), O_RDONLY);
    if (fd >= 0) {
        struct stat st{};
        if (fstat(fd, &st) == 0 && st.st_size > 0) {
            void * addr = mmap(nullptr, static_cast<size_t>(st.st_size), PROT_READ, MAP_SHARED, fd, 0);
            if (addr != MAP_FAILED) {
                madvise(addr, static_cast<size_t>(st.st_size), MADV_WILLNEED);
                munmap(addr, static_cast<size_t>(st.st_size));
                LOGI("Prefaulted model weights size=%lld with MADV_WILLNEED", static_cast<long long>(st.st_size));
            }
        }
        close(fd);
    }
}

static std::once_flag g_backend_init_flag;
static void init_llama_backend_once() {
    std::call_once(g_backend_init_flag, []() {
        llama_backend_init();
    });
}

static void llama_android_log(ggml_log_level level, const char * text, void *) {
    if (!text) return;
    const android_LogPriority priority = level == GGML_LOG_LEVEL_ERROR
            ? ANDROID_LOG_ERROR
            : level == GGML_LOG_LEVEL_WARN ? ANDROID_LOG_WARN : ANDROID_LOG_INFO;
    __android_log_print(priority, "llama-android", "%s", text);
}

static bool is_eog_token(const llama_vocab * vocab, llama_token token, const char * piece, size_t piece_len) {
    if (llama_vocab_is_eog(vocab, token)) return true;
    if (llama_vocab_is_control(vocab, token)) return true;
    if (token == llama_vocab_eos(vocab) || token == llama_vocab_eot(vocab)) return true;
    if (piece != nullptr && piece_len > 0) {
        std::string_view sv(piece, piece_len);
        if (sv.find("<|") != std::string_view::npos ||
            sv.find(u8"<｜") != std::string_view::npos ||
            sv.find(u8"<\uff5c") != std::string_view::npos ||
            sv.find("\xef\xbd\x9c") != std::string_view::npos) {
            return true;
        }
    }
    return false;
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
    std::string cached_prefix;
    int cached_prefix_tokens = 0;
};

static std::string jstring_to_string(JNIEnv * env, jstring value) {
    const char * chars = env->GetStringUTFChars(value, nullptr);
    std::string result(chars ? chars : "");
    if (chars) env->ReleaseStringUTFChars(value, chars);
    return result;
}

static jstring native_error(JNIEnv * env, const std::string & message) {
    LOGE("%s", message.c_str());
    jclass exception_class = env->FindClass("java/lang/IllegalStateException");
    if (exception_class) {
        env->ThrowNew(exception_class, message.c_str());
    }
    return nullptr;
}

static bool decode_tokens(
        Engine * engine, const std::vector<llama_token> & tokens, int position_offset, bool logits_on_last) {
    const int batch_capacity = static_cast<int>(llama_n_batch(engine->context));
    auto batch = llama_batch_init(batch_capacity, 0, 1);
    for (int offset = 0; offset < static_cast<int>(tokens.size()); offset += batch_capacity) {
        const int chunk_size = std::min(batch_capacity, static_cast<int>(tokens.size()) - offset);
        batch.n_tokens = chunk_size;
        for (int index = 0; index < chunk_size; ++index) {
            batch.token[index] = tokens[static_cast<size_t>(offset + index)];
            batch.pos[index] = position_offset + offset + index;
            batch.n_seq_id[index] = 1;
            batch.seq_id[index][0] = 0;
            batch.logits[index] = logits_on_last && offset + index == static_cast<int>(tokens.size()) - 1;
        }
        if (llama_decode(engine->context, batch) != 0) {
            llama_batch_free(batch);
            return false;
        }
    }
    llama_batch_free(batch);
    return true;
}

extern "C" JNIEXPORT jlong JNICALL
Java_com_example_instantvoicetranslate_translation_LlamaCppEngine_nativeLoad(
        JNIEnv * env, jobject, jstring path, jstring native_lib_dir, jint context_size,
        jint threads, jint prompt_threads) {
    llama_log_set(llama_android_log, nullptr);

    const std::string native_lib_path = jstring_to_string(env, native_lib_dir);
    init_llama_backend_once();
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
    LOGI("model load start path=%s exists=%s size=%lld context=%d decode_threads=%d prompt_threads=%d gpu_layers=%d",
         model_path.c_str(), stat_ok ? "true" : "false",
         stat_ok ? static_cast<long long>(model_stat.st_size) : -1LL,
         context_size, threads, prompt_threads, model_params.n_gpu_layers);
    bind_to_performance_cores();
    prefault_model_file(model_path);
    engine->model = llama_model_load_from_file(model_path.c_str(), model_params);
    if (!engine->model) {
        LOGE("model load failed path=%s", model_path.c_str());
        delete engine;
        return 0;
    }

    auto context_params = llama_context_default_params();
    context_params.n_ctx = static_cast<uint32_t>(std::max(256, context_size));
    // S25 FE ARMv9 NEON/SVE2 vector pipelines achieve higher arithmetic intensity
    // with larger micro-batches during prompt evaluation.
    context_params.n_batch = std::min<uint32_t>(512, context_params.n_ctx);
    context_params.n_ubatch = std::min<uint32_t>(128, context_params.n_batch);
    context_params.flash_attn_type = LLAMA_FLASH_ATTN_TYPE_ENABLED;
    context_params.n_threads = std::max(1, threads);
    context_params.n_threads_batch = std::max(1, prompt_threads);
    engine->context = llama_init_from_model(engine->model, context_params);
    if (!engine->context) {
        LOGE("context init failed context=%d batch=%u ubatch=%u threads=%d",
             context_size, context_params.n_batch, context_params.n_ubatch, context_params.n_threads);
        llama_model_free(engine->model);
        delete engine;
        return 0;
    }
    LOGI("model load success context=%u batch=%u ubatch=%u decode_threads=%d prompt_threads=%d",
         llama_n_ctx(engine->context), llama_n_batch(engine->context),
         context_params.n_ubatch, context_params.n_threads, context_params.n_threads_batch);
    return reinterpret_cast<jlong>(engine);
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_example_instantvoicetranslate_translation_LlamaCppEngine_nativeGenerate(
        JNIEnv * env, jobject, jlong handle, jstring prompt, jint max_tokens) {
    auto * engine = reinterpret_cast<Engine *>(handle);
    if (!engine || !engine->model || !engine->context) return env->NewStringUTF("");

    bind_to_performance_cores();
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
    const auto started_at = std::chrono::steady_clock::now();
    LOGI("generation start prompt_chars=%zu prompt_tokens=%d max_tokens=%d",
         input.size(), token_count, limit);

    const auto prompt_decode_started_at = std::chrono::steady_clock::now();
    const int prompt_batch_capacity = static_cast<int>(llama_n_batch(engine->context));
    auto prompt_batch = llama_batch_init(prompt_batch_capacity, 0, 1);
    for (int offset = 0; offset < token_count; offset += prompt_batch_capacity) {
        const int chunk_size = std::min(prompt_batch_capacity, token_count - offset);
        prompt_batch.n_tokens = chunk_size;
        for (int index = 0; index < chunk_size; ++index) {
            prompt_batch.token[index] = tokens[static_cast<size_t>(offset + index)];
            prompt_batch.pos[index] = offset + index;
            prompt_batch.n_seq_id[index] = 1;
            prompt_batch.seq_id[index][0] = 0;
            prompt_batch.logits[index] = offset + index == token_count - 1;
        }
        if (llama_decode(engine->context, prompt_batch) != 0) {
            llama_batch_free(prompt_batch);
            return native_error(env, "llama failed to decode the prompt");
        }
    }
    llama_batch_free(prompt_batch);
    const auto prompt_decode_ms = std::chrono::duration_cast<std::chrono::milliseconds>(
            std::chrono::steady_clock::now() - prompt_decode_started_at).count();

    auto * sampler = llama_sampler_init_greedy();
    std::string output;
    int generated_tokens = 0;
    const auto generation_decode_started_at = std::chrono::steady_clock::now();
    auto next_batch = llama_batch_init(1, 0, 1);
    for (int i = 0; i < limit; ++i) {
        const llama_token token = llama_sampler_sample(sampler, engine->context, -1);
        char piece[512];
        const int length = llama_token_to_piece(vocab, token, piece, sizeof(piece), 0, false);
        const size_t piece_len = length > 0 ? static_cast<size_t>(length) : 0;
        if (is_eog_token(vocab, token, piece, piece_len)) break;
        if (piece_len > 0) output.append(piece, piece_len);
        llama_sampler_accept(sampler, token);
        ++generated_tokens;
        next_batch.token[0] = token;
        next_batch.pos[0] = token_count + i;
        next_batch.n_seq_id[0] = 1;
        next_batch.seq_id[0][0] = 0;
        next_batch.logits[0] = true;
        next_batch.n_tokens = 1;
        if (llama_decode(engine->context, next_batch) != 0) {
            llama_batch_free(next_batch);
            llama_sampler_free(sampler);
            return native_error(env, "llama failed while generating a response");
        }
    }
    llama_batch_free(next_batch);
    llama_sampler_free(sampler);
    const auto generation_decode_ms = std::chrono::duration_cast<std::chrono::milliseconds>(
            std::chrono::steady_clock::now() - generation_decode_started_at).count();
    const auto duration_ms = std::chrono::duration_cast<std::chrono::milliseconds>(
            std::chrono::steady_clock::now() - started_at).count();
    LOGI("generation complete output_chars=%zu generated_tokens=%d prompt_decode_ms=%lld generation_decode_ms=%lld duration_ms=%lld",
         output.size(), generated_tokens, static_cast<long long>(prompt_decode_ms),
         static_cast<long long>(generation_decode_ms), static_cast<long long>(duration_ms));
    return env->NewStringUTF(output.c_str());
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_example_instantvoicetranslate_translation_LlamaCppEngine_nativeGenerateWithCachedPrefix(
        JNIEnv * env, jobject, jlong handle, jstring prefix, jstring suffix, jint max_tokens) {
    auto * engine = reinterpret_cast<Engine *>(handle);
    if (!engine || !engine->model || !engine->context) return env->NewStringUTF("");

    bind_to_performance_cores();
    const auto * vocab = llama_model_get_vocab(engine->model);
    const std::string prefix_text = jstring_to_string(env, prefix);
    const std::string suffix_text = jstring_to_string(env, suffix);
    const int limit = std::max(1, static_cast<int>(max_tokens));
    const int token_capacity = static_cast<int>(llama_n_ctx(engine->context)) - limit;
    if (token_capacity <= 0) return native_error(env, "maxTokens must be smaller than the llama context size");

    std::vector<llama_token> prefix_tokens(static_cast<size_t>(token_capacity));
    const int prefix_count = llama_tokenize(vocab, prefix_text.c_str(), static_cast<int>(prefix_text.size()),
                                            prefix_tokens.data(), token_capacity, false, true);
    if (prefix_count <= 0) return native_error(env, "failed to tokenize the cached prompt prefix");
    prefix_tokens.resize(static_cast<size_t>(prefix_count));

    std::vector<llama_token> suffix_tokens(static_cast<size_t>(token_capacity - prefix_count));
    const int suffix_count = llama_tokenize(vocab, suffix_text.c_str(), static_cast<int>(suffix_text.size()),
                                            suffix_tokens.data(), token_capacity - prefix_count, false, true);
    if (suffix_count <= 0) return native_error(env, "prompt suffix exceeds the llama context size");
    suffix_tokens.resize(static_cast<size_t>(suffix_count));

    const auto started_at = std::chrono::steady_clock::now();
    const bool cache_hit = engine->cached_prefix == prefix_text && engine->cached_prefix_tokens == prefix_count;
    const auto prefix_started_at = std::chrono::steady_clock::now();
    if (cache_hit) {
        if (!llama_memory_seq_rm(llama_get_memory(engine->context), 0, prefix_count, -1)) {
            return native_error(env, "failed to clear the previous prompt suffix from the KV cache");
        }
    } else {
        llama_memory_clear(llama_get_memory(engine->context), true);
        if (!decode_tokens(engine, prefix_tokens, 0, false)) {
            return native_error(env, "llama failed to decode the prompt prefix");
        }
        engine->cached_prefix = prefix_text;
        engine->cached_prefix_tokens = prefix_count;
    }
    const auto prefix_decode_ms = std::chrono::duration_cast<std::chrono::milliseconds>(
            std::chrono::steady_clock::now() - prefix_started_at).count();

    const auto suffix_started_at = std::chrono::steady_clock::now();
    if (!decode_tokens(engine, suffix_tokens, prefix_count, true)) {
        return native_error(env, "llama failed to decode the prompt suffix");
    }
    const auto suffix_decode_ms = std::chrono::duration_cast<std::chrono::milliseconds>(
            std::chrono::steady_clock::now() - suffix_started_at).count();

    auto * sampler = llama_sampler_init_greedy();
    std::string output;
    int generated_tokens = 0;
    auto next_batch = llama_batch_init(1, 0, 1);
    const auto generation_started_at = std::chrono::steady_clock::now();
    for (int index = 0; index < limit; ++index) {
        const llama_token token = llama_sampler_sample(sampler, engine->context, -1);
        char piece[512];
        const int length = llama_token_to_piece(vocab, token, piece, sizeof(piece), 0, false);
        const size_t piece_len = length > 0 ? static_cast<size_t>(length) : 0;
        if (is_eog_token(vocab, token, piece, piece_len)) break;
        if (piece_len > 0) output.append(piece, piece_len);
        llama_sampler_accept(sampler, token);
        ++generated_tokens;
        next_batch.token[0] = token;
        next_batch.pos[0] = prefix_count + suffix_count + index;
        next_batch.n_seq_id[0] = 1;
        next_batch.seq_id[0][0] = 0;
        next_batch.logits[0] = true;
        next_batch.n_tokens = 1;
        if (llama_decode(engine->context, next_batch) != 0) {
            llama_batch_free(next_batch);
            llama_sampler_free(sampler);
            return native_error(env, "llama failed while generating a response");
        }
    }
    llama_batch_free(next_batch);
    llama_sampler_free(sampler);
    const auto generation_ms = std::chrono::duration_cast<std::chrono::milliseconds>(
            std::chrono::steady_clock::now() - generation_started_at).count();
    const auto duration_ms = std::chrono::duration_cast<std::chrono::milliseconds>(
            std::chrono::steady_clock::now() - started_at).count();
    LOGI("cached generation cache_hit=%s prefix_tokens=%d suffix_tokens=%d output_chars=%zu generated_tokens=%d prefix_decode_ms=%lld suffix_decode_ms=%lld generation_decode_ms=%lld duration_ms=%lld",
         cache_hit ? "true" : "false", prefix_count, suffix_count, output.size(), generated_tokens,
         static_cast<long long>(prefix_decode_ms), static_cast<long long>(suffix_decode_ms),
         static_cast<long long>(generation_ms), static_cast<long long>(duration_ms));
    return env->NewStringUTF(output.c_str());
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_example_instantvoicetranslate_translation_LlamaCppEngine_nativeGenerateWithCachedPrefixStream(
        JNIEnv * env, jobject, jlong handle, jstring prefix, jstring suffix, jint max_tokens, jobject callback) {
    auto * engine = reinterpret_cast<Engine *>(handle);
    if (!engine || !engine->model || !engine->context) return env->NewStringUTF("");

    bind_to_performance_cores();
    const auto * vocab = llama_model_get_vocab(engine->model);
    const std::string prefix_text = jstring_to_string(env, prefix);
    const std::string suffix_text = jstring_to_string(env, suffix);
    const int limit = std::max(1, static_cast<int>(max_tokens));
    const int token_capacity = static_cast<int>(llama_n_ctx(engine->context)) - limit;
    if (token_capacity <= 0) return native_error(env, "maxTokens must be smaller than the llama context size");

    std::vector<llama_token> prefix_tokens(static_cast<size_t>(token_capacity));
    const int prefix_count = llama_tokenize(vocab, prefix_text.c_str(), static_cast<int>(prefix_text.size()),
                                            prefix_tokens.data(), token_capacity, false, true);
    if (prefix_count <= 0) return native_error(env, "failed to tokenize the cached prompt prefix");
    prefix_tokens.resize(static_cast<size_t>(prefix_count));

    std::vector<llama_token> suffix_tokens(static_cast<size_t>(token_capacity - prefix_count));
    const int suffix_count = llama_tokenize(vocab, suffix_text.c_str(), static_cast<int>(suffix_text.size()),
                                            suffix_tokens.data(), token_capacity - prefix_count, false, true);
    if (suffix_count <= 0) return native_error(env, "prompt suffix exceeds the llama context size");
    suffix_tokens.resize(static_cast<size_t>(suffix_count));

    const auto started_at = std::chrono::steady_clock::now();
    const bool cache_hit = engine->cached_prefix == prefix_text && engine->cached_prefix_tokens == prefix_count;
    const auto prefix_started_at = std::chrono::steady_clock::now();
    if (cache_hit) {
        if (!llama_memory_seq_rm(llama_get_memory(engine->context), 0, prefix_count, -1)) {
            return native_error(env, "failed to clear the previous prompt suffix from the KV cache");
        }
    } else {
        llama_memory_clear(llama_get_memory(engine->context), true);
        if (!decode_tokens(engine, prefix_tokens, 0, false)) {
            return native_error(env, "llama failed to decode the prompt prefix");
        }
        engine->cached_prefix = prefix_text;
        engine->cached_prefix_tokens = prefix_count;
    }
    const auto prefix_decode_ms = std::chrono::duration_cast<std::chrono::milliseconds>(
            std::chrono::steady_clock::now() - prefix_started_at).count();

    const auto suffix_started_at = std::chrono::steady_clock::now();
    if (!decode_tokens(engine, suffix_tokens, prefix_count, true)) {
        return native_error(env, "llama failed to decode the prompt suffix");
    }
    const auto suffix_decode_ms = std::chrono::duration_cast<std::chrono::milliseconds>(
            std::chrono::steady_clock::now() - suffix_started_at).count();

    jclass callback_class = callback ? env->GetObjectClass(callback) : nullptr;
    jmethodID on_token_mid = callback_class ? env->GetMethodID(callback_class, "onToken", "(Ljava/lang/String;)V") : nullptr;

    auto * sampler = llama_sampler_init_greedy();
    std::string output;
    int generated_tokens = 0;
    auto next_batch = llama_batch_init(1, 0, 1);
    const auto generation_started_at = std::chrono::steady_clock::now();
    for (int index = 0; index < limit; ++index) {
        const llama_token token = llama_sampler_sample(sampler, engine->context, -1);
        char piece[512];
        const int length = llama_token_to_piece(vocab, token, piece, sizeof(piece), 0, false);
        const size_t piece_len = length > 0 ? static_cast<size_t>(length) : 0;
        if (is_eog_token(vocab, token, piece, piece_len)) break;
        if (piece_len > 0) {
            output.append(piece, piece_len);
            if (callback && on_token_mid) {
                jstring jpiece = env->NewStringUTF(std::string(piece, piece_len).c_str());
                if (jpiece) {
                    env->CallVoidMethod(callback, on_token_mid, jpiece);
                    env->DeleteLocalRef(jpiece);
                    if (env->ExceptionCheck()) {
                        LOGE("Exception thrown during onToken callback, aborting generation");
                        break;
                    }
                }
            }
        }
        llama_sampler_accept(sampler, token);
        ++generated_tokens;
        next_batch.token[0] = token;
        next_batch.pos[0] = prefix_count + suffix_count + index;
        next_batch.n_seq_id[0] = 1;
        next_batch.seq_id[0][0] = 0;
        next_batch.logits[0] = true;
        next_batch.n_tokens = 1;
        if (llama_decode(engine->context, next_batch) != 0) {
            llama_batch_free(next_batch);
            llama_sampler_free(sampler);
            if (callback_class) env->DeleteLocalRef(callback_class);
            return native_error(env, "llama failed while generating a response");
        }
    }
    llama_batch_free(next_batch);
    llama_sampler_free(sampler);
    if (callback_class) env->DeleteLocalRef(callback_class);
    const auto generation_ms = std::chrono::duration_cast<std::chrono::milliseconds>(
            std::chrono::steady_clock::now() - generation_started_at).count();
    const auto duration_ms = std::chrono::duration_cast<std::chrono::milliseconds>(
            std::chrono::steady_clock::now() - started_at).count();
    LOGI("cached generation stream cache_hit=%s prefix_tokens=%d suffix_tokens=%d output_chars=%zu generated_tokens=%d prefix_decode_ms=%lld suffix_decode_ms=%lld generation_decode_ms=%lld duration_ms=%lld",
         cache_hit ? "true" : "false", prefix_count, suffix_count, output.size(), generated_tokens,
         static_cast<long long>(prefix_decode_ms), static_cast<long long>(suffix_decode_ms),
         static_cast<long long>(generation_ms), static_cast<long long>(duration_ms));
    return env->NewStringUTF(output.c_str());
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_instantvoicetranslate_translation_LlamaCppEngine_nativeReset(
        JNIEnv *, jobject, jlong handle) {
    auto * engine = reinterpret_cast<Engine *>(handle);
    if (engine && engine->context) {
        llama_memory_clear(llama_get_memory(engine->context), true);
        engine->cached_prefix.clear();
        engine->cached_prefix_tokens = 0;
    }
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_instantvoicetranslate_translation_LlamaCppEngine_nativeFree(
        JNIEnv *, jobject, jlong handle) {
    auto * engine = reinterpret_cast<Engine *>(handle);
    if (!engine) return;
    if (engine->context) llama_free(engine->context);
    if (engine->model) llama_model_free(engine->model);
    delete engine;
}
