// SPDX-License-Identifier: GPL-3.0-or-later
#include <jni.h>

#include <atomic>
#include <string>

#include "whisper.h"

// One model in memory, and the wish to stop: read by the engine between two steps.
struct Ear {
    whisper_context *model = nullptr;
    std::atomic<bool> stop{false};
};

static void quiet(ggml_log_level, const char *, void *) {}

// Half of a letter at the end of a piece, or bytes that are no text at all, would make Java throw.
static std::string clean(const char *s) {
    std::string out;
    const auto *p = reinterpret_cast<const unsigned char *>(s);
    while (*p) {
        const int n = *p < 0x80 ? 1 : (*p & 0xE0) == 0xC0 ? 2 : (*p & 0xF0) == 0xE0 ? 3 : (*p & 0xF8) == 0xF0 ? 4 : 0;
        bool good = n > 0;
        for (int i = 1; good && i < n; i++) good = (p[i] & 0xC0) == 0x80;
        if (!good) { p++; continue; }
        // Java wants another writing for what lies above 0xFFFF: no speech needs it.
        if (n < 4) out.append(reinterpret_cast<const char *>(p), n);
        p += n;
    }
    return out;
}

extern "C" JNIEXPORT jlong JNICALL Java_io_github_joynix28_hearing_Hearing_open(JNIEnv *env, jobject, jstring path) {
    whisper_log_set(quiet, nullptr);
    const char *p = env->GetStringUTFChars(path, nullptr);
    if (p == nullptr) return 0;
    whisper_context_params params = whisper_context_default_params();
    params.use_gpu = false;
    whisper_context *model = nullptr;
    // A file cut short, or no memory left: Java hears "no" and lives on.
    try { model = whisper_init_from_file_with_params(p, params); } catch (...) {}
    env->ReleaseStringUTFChars(path, p);
    if (model == nullptr) return 0;
    auto *ear = new Ear();
    ear->model = model;
    return reinterpret_cast<jlong>(ear);
}

// How sure the engine was of its words: the mean of their log probabilities.
static double sure(whisper_context *m, int segment) {
    const int n = whisper_full_n_tokens(m, segment);
    double sum = 0;
    for (int i = 0; i < n; i++) sum += whisper_full_get_token_data(m, segment, i).plog;
    return n > 0 ? sum / n : 0;
}

// Lines "start<tab>end<tab>sure<tab>nobody spoke<tab>words", times in hundredths of a second; null when it was stopped or failed.
extern "C" JNIEXPORT jstring JNICALL Java_io_github_joynix28_hearing_Hearing_listen(JNIEnv *env, jobject, jlong handle, jfloatArray sound, jstring language, jint threads) {
    auto *ear = reinterpret_cast<Ear *>(handle);
    if (ear == nullptr || ear->stop) return nullptr;
    const char *lang = env->GetStringUTFChars(language, nullptr);
    if (lang == nullptr) return nullptr;
    const std::string tongue = lang;
    env->ReleaseStringUTFChars(language, lang);

    whisper_full_params p = whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
    p.n_threads = threads;
    p.language = tongue.c_str();
    p.translate = false;
    p.no_context = true;
    p.suppress_blank = true;
    p.suppress_nst = true;
    p.print_progress = p.print_realtime = p.print_timestamps = p.print_special = false;
    p.abort_callback = [](void *u) { return static_cast<Ear *>(u)->stop.load(); };
    p.abort_callback_user_data = ear;

    const jsize n = env->GetArrayLength(sound);
    // The engine looks at thirty seconds whatever it is given: for a short piece, less of it is enough.
    const int seconds = n / WHISPER_SAMPLE_RATE + 2;
    if (seconds < 24) p.audio_ctx = seconds * 50 + 128 < 768 ? 768 : seconds * 50 + 128;

    jfloat *pcm = env->GetFloatArrayElements(sound, nullptr);
    if (pcm == nullptr) return nullptr;
    std::string out;
    bool good = false;
    try {
        good = whisper_full(ear->model, p, pcm, n) == 0 && !ear->stop;
        for (int i = 0, count = good ? whisper_full_n_segments(ear->model) : 0; i < count; i++) {
            out += std::to_string(whisper_full_get_segment_t0(ear->model, i)) + "\t" + std::to_string(whisper_full_get_segment_t1(ear->model, i)) + "\t" + std::to_string(sure(ear->model, i)) + "\t"
                + std::to_string(whisper_full_get_segment_no_speech_prob(ear->model, i)) + "\t" + clean(whisper_full_get_segment_text(ear->model, i)) + "\n";
        }
    } catch (...) { good = false; }
    env->ReleaseFloatArrayElements(sound, pcm, JNI_ABORT);
    if (!good) return nullptr;
    return env->NewStringUTF(out.c_str());
}

extern "C" JNIEXPORT void JNICALL Java_io_github_joynix28_hearing_Hearing_stop(JNIEnv *, jobject, jlong handle) {
    if (handle != 0) reinterpret_cast<Ear *>(handle)->stop = true;
}

extern "C" JNIEXPORT void JNICALL Java_io_github_joynix28_hearing_Hearing_close(JNIEnv *, jobject, jlong handle) {
    auto *ear = reinterpret_cast<Ear *>(handle);
    if (ear == nullptr) return;
    whisper_free(ear->model);
    delete ear;
}
