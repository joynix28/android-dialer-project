---
name: reliability-battery-notif
description: Staying reachable without draining the battery in the Téléphone app, notifications, permissions, Shizuku reminders, background jobs and privacy. Use when touching system/, notification code, jobs, receivers, onboarding, ai/ or the manifest.
---

# Reliable, quiet, private

## Battery

- Telecom starts the app for each call: no permanent service, no wake lock of our own except the proximity one during a call.
- Allowed background work: `ListUpdateJob` once a day, `ShizukuJob` every four hours and only for people who use Shizuku, `SummaryJob` when a summary was asked for. Everything is a `JobScheduler` job.
- Screens stop their loops when they leave (`produceState`, `LaunchedEffect`). No animation runs during a long call.
- A receiver never triggers the broadcast it receives.

## Notifications

| Channel | Use |
|---|---|
| incoming | rings through Android, no sound of its own |
| ongoing | the call, attached to a foreground service |
| missed | badge, call back, message |
| voicemail | new messages of the operator |
| filtered, recordings, service | silent |
| assistant | loud: the caller says it cannot wait |

- One notification per subject, replaced and not piled up.
- `VISIBILITY_PRIVATE` for anything that repeats what was said in a call. The call notification follows `lockInfo`.

## Permissions

- Asked where they are needed, with the reason, and skippable. The app looks around fine without any.
- `Health.check` is the single list of what is missing. A new requirement goes there, in the first-launch steps and in `HealthPage`.
- Manufacturers: automatic start and battery pages in `Device`, with the words of that system in `autostartHint`.

## Shizuku

- Optional. Without it: calls, contacts, filter, ringtones, summaries of what the microphone heard. With it: both voices, the assistant, calling over Wi-Fi.
- It stops at each reboot. `ShizukuWatch` looks four minutes after a start, every four hours, when the app opens and after calls, and shows one reminder with "Open" and "Test".

## Privacy

- No server of ours, no statistics, no advertising, no crash report sent by itself.
- Keys typed by the user live in `ai/Keys.kt`, encrypted by the phone. Never in `Settings`, a log, a backup, an error message or a test file.
- A recording leaves the phone only for the service the user chose, after `AiConsent`, for the call they asked for.
- The report of the test page holds no name, number or account.
