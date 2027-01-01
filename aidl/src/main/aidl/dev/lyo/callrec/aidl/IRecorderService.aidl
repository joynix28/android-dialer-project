// SPDX-License-Identifier: GPL-3.0-or-later
package dev.lyo.callrec.aidl;

import android.os.ParcelFileDescriptor;

/**
 * Bridge between the user-facing app process (UID u0_aXXX) and the privileged
 * recorder running inside the Shizuku UserService process (UID 2000 = shell).
 *
 * The AIDL transaction codes are pinned via the `= N` markers so that a daemon
 * UserService surviving an APK upgrade keeps a stable wire format with old
 * clients. Add new methods with the next free integer; never reuse a slot.
 */
interface IRecorderService {

    /**
     * Returns this service's BuildConfig.VERSION_CODE so the client can detect
     * a stale daemon (e.g. after an APK upgrade) and rebind with `remove=true`.
     */
    int getVersion() = 1;

    /**
     * Open two parallel AudioRecord instances and stream raw 16-bit little-endian
     * PCM into the supplied pipes. Caller writes to the pipe's read-end.
     *
     * @param uplinkSource   MediaRecorder.AudioSource (e.g. VOICE_UPLINK = 2, MIC = 1)
     * @param downlinkSource MediaRecorder.AudioSource (e.g. VOICE_DOWNLINK = 3)
     * @param sampleRate     16_000 recommended; 8_000 / 48_000 also valid
     * @param uplinkFd       write-end of pipe; service writes mono PCM
     * @param downlinkFd     write-end of pipe; service writes mono PCM
     *
     * @return result bitmask:
     *           bit0 (0x01) — uplink stream started successfully
     *           bit1 (0x02) — downlink stream started successfully
     *           0           — both failed; caller must release pfds and try fallback
     */
    int startDualRecord(
        int uplinkSource,
        int downlinkSource,
        int sampleRate,
        in ParcelFileDescriptor uplinkFd,
        in ParcelFileDescriptor downlinkFd
    ) = 2;

    /**
     * Single-stream fallback (used when dual-stream is denied by the audio HAL,
     * notably on Samsung One UI 5.1+).
     *
     * @param source       MediaRecorder.AudioSource (typically VOICE_CALL = 4 or MIC = 1)
     * @param sampleRate   16_000 / 8_000 / 48_000
     * @param channelMask  AudioFormat.CHANNEL_IN_MONO (16) or CHANNEL_IN_STEREO (12)
     * @param pcmFd        write-end of pipe; service writes interleaved PCM if stereo
     *
     * @return 1 on success, 0 on failure
     */
    int startSingleRecord(
        int source,
        int sampleRate,
        int channelMask,
        in ParcelFileDescriptor pcmFd
    ) = 3;

    /**
     * Reports the WrappedShellContext patch coverage so the app can detect
     * silent bypass degradation (a future AOSP minor renaming any of
     * sCurrentActivityThread / mSystemThread / mInitialApplication /
     * mBoundApplication produces a Degraded/Failed health here without
     * the recorder caching strategy-level failures).
     *
     * @return 0 = Failed (no patches applied — bypass non-functional),
     *         1 = Degraded (1-3 of 4 patches applied),
     *         2 = Full (all 4 applied; or root UID where bypass is unneeded)
     */
    int getBypassHealth() = 4;

    /** Stops any active recording. Safe to call from idle. */
    void stop() = 10;

    /**
     * @return one of:
     *           0 — idle
     *           1 — starting (transient)
     *           2 — recording dual
     *           3 — recording single
     *           9 — error (call getLastError for details)
     */
    int getState() = 11;

    /** Last error string from the recorder threads, or null. */
    @nullable
    String getLastError() = 12;

    // = 20 reserved (was probeSource — removed in v0.3, never used by app)

    // = 30 reserved (was grantPermission — removed in v0.3, never used by app)

    // --- Added for the phone app: the assistant that answers calls, and calling over Wi-Fi.

    /** @return 1 when this phone lets the system read and replace the sound of a cellular call, else 0. */
    int bridgeProbe() = 40;

    /**
     * Connects the current call to the app instead of the microphone and the earpiece.
     *
     * @param sampleRate 8_000 or 16_000, mono, 16-bit little endian, both ways
     * @param way        how the voice reaches the modem, see CallBridge
     * @param heard      write-end of a pipe: what the other person says
     * @param spoken     read-end of a pipe: what the other person must hear
     * @return bitmask: 1 capture started, 2 injection started, 4 and 8 the same once confirmed on the modem's own route,
     *         16 earpiece and microphone taken off the line, 32 earpiece silent by that or by its volume
     */
    int startBridge(int sampleRate, int way, in ParcelFileDescriptor heard, in ParcelFileDescriptor spoken) = 45;

    /** Forgets speech not played yet: the other person started talking. */
    void flushBridge() = 42;

    void stopBridge() = 43;

    // = 41 was startBridge without a way, until version 13

    /**
     * Listens for a second to what leaves this phone, while the assistant speaks. For the test page only.
     * @return loudest sample, or -1 when the phone does not let this side be heard.
     */
    int bridgeUplink() = 46;

    /**
     * While a bridge is open: the call's own volume at zero, or as it was. Android then lets a ringtone be as loud as
     * usual, which it does not under a call. Given back with stopBridge in any case.
     */
    void silenceCall(boolean on) = 47;

    /**
     * While a bridge is open: the phone rings with this sound, on the loudspeaker, again and again until told to stop.
     * @param sound bare samples in a file, one channel, 16 bits. @param volume 0 to 1, on top of the volume of the ringtone.
     * @return false when it does not play: the app has to ring by itself then.
     */
    boolean startRing(in ParcelFileDescriptor sound, int rate, float volume) = 95;
    oneway void setRing(float volume) = 91;
    oneway void stopRing() = 92;
    /** Where the ringtone comes out, how loud it is and how loud it should be. For the logs. */
    String ringInfo() = 93;
    /** The same about a ringtone that the app plays itself, by its audio session. "weak": something holds it down. */
    String ringHeard(int session) = 94;

    /** What went wrong, or which routes are used and how much sound went through. For the test page. */
    @nullable
    String bridgeInfo() = 44;

    // --- The other person a little louder, see CallBooster

    /**
     * Reads a copy of what the other person says and gets ready to play it louder. Silent until openBoost.
     * Called again while it runs, only changes how much.
     *
     * @param db     how much louder
     * @param device AudioDeviceInfo type of the output in use: earpiece or wired headset
     * @param owner  when its process dies, the call gets its ordinary volume back
     * @return bitmask: 1 copy open, 2 output open, 4 output confirmed on that device
     */
    int startBoost(int db, int device, IBinder owner) = 70;

    void openBoost(boolean on) = 71;

    /** Loudest sample of the copy since the last question, 0 for perfect silence, -1 when nothing runs. */
    int boostPeak() = 72;

    void stopBoost() = 73;

    @nullable
    String boostInfo() = 74;

    // --- The microphone behind a changed voice: beside a recording, never in its place

    /** @param pcmFd write-end of a pipe, mono, 16-bit little endian. @return 1 when it runs, else 0. */
    int startEar(int source, int sampleRate, in ParcelFileDescriptor pcmFd) = 80;

    void stopEar() = 81;

    /** @param what 0 calling over Wi-Fi, 1 calling over 4G. @return 0, 1, or -1 when the phone does not say. */
    int getImsSetting(int subId, int what) = 50;

    boolean setImsSetting(int subId, int what, boolean on) = 51;

    /**
     * Grants this app one item of its setup page, after the user pressed the button there.
     * @param what one of the names in SetUp @return "" when done, else what the system answered
     */
    String setUp(String what) = 60;

    /** Android 13 and later: may this app, installed by hand, use the restricted settings? "allow", "deny", "" when unknown. */
    String restrictedSettings() = 61;

    // --- Calls of other apps, see AppCallTap. Recorded with startDualRecord and the source 1001 as the other side.

    /** Asks Android for a copy of the voices that other apps play in a call, or no longer. Before the call: later is too late. @return false when it refuses */
    boolean hearApps(boolean on) = 100;

    /** Package of the app that is in a call right now, "" for none. */
    String appInCall() = 101;

    /** For the logs: what the two above were answered. */
    String hearInfo() = 102;

    // --- Another voice in place of the microphone of other apps, see VoiceSwap. For the shield only.

    /** From now on a call that begins in another app hears what startSwap is given, and the real microphone while nothing is given. @return false when Android refuses */
    boolean armSwap(boolean on) = 110;

    /** Package of the app that listens to the microphone for a call right now, "" for none; with "!" before it when that microphone is ours. */
    String swapApp() = 111;

    /** @param voice read-end of a pipe, 16 000 samples a second, mono, 16-bit little endian. */
    boolean startSwap(in ParcelFileDescriptor voice) = 112;

    void stopSwap() = 113;

    String swapInfo() = 114;

    /** For an app that calls with an ordinary microphone: every microphone while [on], only that of calls otherwise. */
    boolean widenSwap(boolean on) = 116;

    /** Package of the app that records during a call with such a microphone, "" for none. */
    String swapOther() = 117;

    /** An emergency call: 1 yes, 0 no, -1 when the phone does not say. */
    int emergency() = 115;

    /** An ordinary call: 2 somebody answered, 1 not yet, 0 none, -1 when the phone does not say. */
    int answered() = 118;

    /** Starts the same service for another app of this family, which it goes to by itself, see RootMain.command. @return false when the app is not one of them */
    boolean lend(String app, String ticket, int port, String word) = 103;
}
