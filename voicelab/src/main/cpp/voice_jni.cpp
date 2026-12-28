// SPDX-License-Identifier: GPL-3.0-or-later
// Adapted from Voracle's beatrice_jni.cpp, Apache-2.0, see NOTICE.
#include <jni.h>
#include <filesystem>
#include <stdexcept>
#include <vector>
#include "stream.hpp"

static void fail(JNIEnv* env, const char* why) {
    if (!env->ExceptionCheck()) env->ThrowNew(env->FindClass("java/lang/IllegalStateException"), why);
}

extern "C" JNIEXPORT jlong JNICALL
Java_io_github_joynix28_voicelab_NativeVoice_create(JNIEnv* env, jobject, jstring path, jint speaker) {
    const char* chars = path ? env->GetStringUTFChars(path, nullptr) : nullptr;
    if (!chars) { fail(env, "no path"); return 0; }
    std::filesystem::path dir(chars);
    env->ReleaseStringUTFChars(path, chars);
    try { return reinterpret_cast<jlong>(new beatrice::Stream(dir, speaker)); }
    catch (const std::exception& e) { fail(env, e.what()); return 0; }
}

extern "C" JNIEXPORT jfloatArray JNICALL
Java_io_github_joynix28_voicelab_NativeVoice_process(JNIEnv* env, jobject, jlong handle, jfloatArray input, jint pitch) {
    try {
        if (!handle || !input) throw std::invalid_argument("closed");
        const auto n = env->GetArrayLength(input);
        if (n <= 0 || n % 160 || n > 5120 || pitch < -12 || pitch > 12) throw std::invalid_argument("block or pitch");
        std::vector<float> x(n);
        env->GetFloatArrayRegion(input, 0, n, x.data());
        auto y = reinterpret_cast<beatrice::Stream*>(handle)->push_batch(x.data(), n / 160, pitch);
        auto out = env->NewFloatArray(static_cast<jsize>(y.size()));
        if (out && !y.empty()) env->SetFloatArrayRegion(out, 0, static_cast<jsize>(y.size()), y.data());
        return out;
    } catch (const std::exception& e) { fail(env, e.what()); return nullptr; }
}

extern "C" JNIEXPORT void JNICALL
Java_io_github_joynix28_voicelab_NativeVoice_destroy(JNIEnv*, jobject, jlong handle) {
    delete reinterpret_cast<beatrice::Stream*>(handle);
}
