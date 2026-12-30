---
name: dialer-core-telecom
description: Rules for the call engine of the Téléphone app (Telecom, InCallService, screening, SIM choice, ringtones, recording, assistant). Use when touching telecom/, spam/ScreeningService.kt, recording/, assistant/ or userservice/.
---

# Call engine

`telecom/CallManager.kt` is the only owner of Telecom's `Call` objects. Main thread only. Everything else reads the immutable `CallsUi` from its flow and calls its commands.

## Never break

1. **A call must always ring and always show.** A filter, a sound or a picture that fails must fall back to what Android does. `ScreeningService` answers within 3.5 s whatever happens (Android allows 5).
2. **Never call `cancelMissedCallsNotification()` from `MissedCallReceiver`.** Telecom answers with the same broadcast: this looped 60,000 times in 1.0.0. The receiver only hides our own notification.
3. **Emergency numbers bypass everything**: confirmation, SIM choice, `#31#` prefix, filters, recording, assistant.
4. **The number dialled never changes.** Formatting is for the eye (`Labels.number`, `NumberSpacing`).
5. **Commands on the call screen use the real `UiCall`.** `UiCall.discreet()` is for display on a locked phone only.

## Where things are decided

| Question | File |
|---|---|
| Which SIM calls | `telecom/Placer.kt`: forced line, then per-number choice, then the system default, then ask |
| USSD, MMI, `*#06#`, `*#*#4636#*#*` | `Placer.handleSpecial`; everything else goes to the network as an ordinary call |
| Block, silence, warn | `spam/SpamEngine.kt`, pure and tested; `SpamGuard` feeds it |
| Who rings, Android or the app | `telecom/Ringer.kt`: the app only takes over for a sound, a vibration or a rising volume the user chose, never in silent mode, Do Not Disturb, with a headset or during another call |
| Audio routes | `CallManager.setRoute`, endpoints on Android 14 and later, route mask before |
| Floating window | PiP from `CallActivity`, `Bubble` as the other choice, the green bar of `AppShell` inside the app |

## Recording

Androcord's engine, package `dev.lyo.callrec`, kept under its own name. Order: Shizuku, wireless debugging, microphone. It opens only once the audio mode says "in call". The legal notice must have been accepted (`recordConsentSeen`) before any automatic start.

## Assistant that answers

- `userservice/CallBridge.kt` runs as the shell and uses the hidden call-redirection mode of Android 13. Permission checks only pass on the main looper.
- A refused track does not throw: it plays in the room. `Bridge.open()` therefore trusts the route (`TYPE_TELEPHONY`), not the state.
- The microphone is muted before the first word. The first sentence always says that a machine is speaking and that the call is written down: keep it outside every setting.
- Automatic answering stays locked until a real call worked on this system version (`assistantProven`).

## AIDL

Methods of `IRecorderService` have fixed numbers. Add with a free number, never reuse one, then raise `userServiceVersion` in `userservice/build.gradle.kts`. `LocalMicClient` implements the interface too.

The same service is reached through Shizuku, through root (`system/RootLink`) and through the app itself (`system/OwnLink`): test a new method with at least two of them.

## Check

`./gradlew :app:testDebugUnitTest`, then `tools/device/run.py` on an emulator: it simulates calls with `adb emu gsm` and keeps a picture of each step. Recording, Shizuku, Wi-Fi calling and the assistant can only be proven on a real phone: say so.
