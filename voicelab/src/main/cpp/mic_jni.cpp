// SPDX-License-Identifier: GPL-3.0-or-later
// The microphone through AAudio, as directly as the phone allows. When it is granted a stream of its
// own, the samples come from the hardware without passing where other captures are read.
#include <aaudio/AAudio.h>
#include <jni.h>
#include <array>
#include <cmath>
#include <vector>

namespace {
constexpr int TAPS = 48;
struct Mic {
    AAudioStream* s = nullptr;
    int step = 3, phase = 0, at = 0;
    std::array<float, TAPS> h{}, past{};
    std::vector<int16_t> raw;
    std::vector<int16_t> left;
};
void design(Mic& m, int rate) {
    const double fc = 2 * 7200.0 / rate; double sum = 0;
    for (int k = 0; k < TAPS; k++) {
        const double t = k - (TAPS - 1) / 2.0;
        m.h[k] = static_cast<float>(sin(M_PI * fc * t) / (M_PI * t) * (0.54 + 0.46 * cos(2 * M_PI * t / (TAPS + 1))));
        sum += m.h[k];
    }
    for (auto& v : m.h) v /= static_cast<float>(sum);
}
}

extern "C" JNIEXPORT jlong JNICALL
Java_io_github_joynix28_voicelab_NativeMic_open(JNIEnv*, jobject, jint preset, jboolean alone) {
    AAudioStreamBuilder* b = nullptr;
    if (AAudio_createStreamBuilder(&b) != AAUDIO_OK) return 0;
    AAudioStreamBuilder_setDirection(b, AAUDIO_DIRECTION_INPUT);
    AAudioStreamBuilder_setPerformanceMode(b, AAUDIO_PERFORMANCE_MODE_LOW_LATENCY);
    AAudioStreamBuilder_setSharingMode(b, alone ? AAUDIO_SHARING_MODE_EXCLUSIVE : AAUDIO_SHARING_MODE_SHARED);
    AAudioStreamBuilder_setInputPreset(b, preset);
    AAudioStreamBuilder_setFormat(b, AAUDIO_FORMAT_PCM_I16);
    AAudioStreamBuilder_setChannelCount(b, 1);
    AAudioStreamBuilder_setSampleRate(b, 48000);
    auto* m = new Mic();
    const auto r = AAudioStreamBuilder_openStream(b, &m->s);
    AAudioStreamBuilder_delete(b);
    if (r != AAUDIO_OK || AAudioStream_getSampleRate(m->s) != 48000 || AAudioStream_getFormat(m->s) != AAUDIO_FORMAT_PCM_I16 ||
        AAudioStream_getChannelCount(m->s) != 1 || AAudioStream_requestStart(m->s) != AAUDIO_OK) {
        if (m->s) AAudioStream_close(m->s);
        delete m;
        return 0;
    }
    design(*m, 48000);
    return reinterpret_cast<jlong>(m);
}

/** Bits: 1 a stream of its own, 2 low latency. */
extern "C" JNIEXPORT jint JNICALL
Java_io_github_joynix28_voicelab_NativeMic_kind(JNIEnv*, jobject, jlong h) {
    auto* m = reinterpret_cast<Mic*>(h);
    return (AAudioStream_getSharingMode(m->s) == AAUDIO_SHARING_MODE_EXCLUSIVE ? 1 : 0) | (AAudioStream_getPerformanceMode(m->s) == AAUDIO_PERFORMANCE_MODE_LOW_LATENCY ? 2 : 0);
}

/** Fills the array at 16 kHz. @return its size, or less than one when the microphone is gone. */
extern "C" JNIEXPORT jint JNICALL
Java_io_github_joynix28_voicelab_NativeMic_read(JNIEnv* env, jobject, jlong h, jshortArray out) {
    auto* m = reinterpret_cast<Mic*>(h);
    const int n = env->GetArrayLength(out);
    m->raw.resize(480);
    int idle = 0;
    while (static_cast<int>(m->left.size()) < n) {
        const auto got = AAudioStream_read(m->s, m->raw.data(), 480, 100'000'000);
        if (got < 0) return -1;
        if (got == 0) { if (++idle > 10) return -1; continue; }
        idle = 0;
        for (int i = 0; i < got; i++) {
            m->past[m->at] = m->raw[i]; m->at = (m->at + 1) % TAPS;
            if (++m->phase < m->step) continue;
            m->phase = 0;
            float s = 0;
            for (int k = 0; k < TAPS; k++) s += m->h[k] * m->past[(m->at - 1 - k + 2 * TAPS) % TAPS];
            m->left.push_back(static_cast<int16_t>(std::fmax(-32768.f, std::fmin(32767.f, s))));
        }
    }
    env->SetShortArrayRegion(out, 0, n, m->left.data());
    m->left.erase(m->left.begin(), m->left.begin() + n);
    return n;
}

extern "C" JNIEXPORT void JNICALL
Java_io_github_joynix28_voicelab_NativeMic_close(JNIEnv*, jobject, jlong h) {
    auto* m = reinterpret_cast<Mic*>(h);
    AAudioStream_requestStop(m->s);
    AAudioStream_close(m->s);
    delete m;
}
