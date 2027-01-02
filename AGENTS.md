# Téléphone, by joynix28

Android phone app: Kotlin, Compose, Material 3. No Google services, no account.

## Commands

    ./gradlew :app:testDebugUnitTest      # plain JVM tests, no device
    ./gradlew :app:assembleRelease        # APK in app/build/outputs/apk/release
    ./gradlew :app:lintDebug

JDK 21, compileSdk 37.2, minSdk 28 (Android 9); `tools/device/old.py` tries it on a virtual Android 9. New Android calls go behind a version check, lint says which.

## Map

- Skills for each subject are in `.claude/skills`: read the one that fits before changing anything.
- `core/` pure helpers and settings, `data/` providers and SQLite, `spam/` call filter,
  `telecom/` calls, `ai/` summaries, `assistant/` answers calls, `desk/` the switchboard, `recording/` recorder front, `system/` Android integration, `ui/` Compose.
- `dev/lyo/callrec`, `:userservice`, `:aidl`: engine from Joynix Androcord. The package name stays.
- `Graph` is the whole dependency injection. No Hilt, Room, DataStore or navigation library.

## Rules

- `spam/SpamEngine`, `core/PhoneNumbers`, `core/T9`, `core/KeypadSearch`, `core/Palette` and
  `data/CallGrouping` have no Android import. Keep it so, and test every change.
- `CallManager` runs on the main thread only. A failure in filtering must let the call through.
- `system/OwnLink` takes the place of Shizuku: the app pairs with the wireless debugging of its own phone (`PairService` takes the code in a notification) and starts `RootMain` with the `stay` words. It is the same service as Shizuku's, never a second one: what works with one works with the other. It only ever talks to 127.0.0.1, `NetTest` checks it. `ShizukuClient.link()` is the only door for the rest of the app.
- Every wait of the link has an end. The ADB library can read for ever when the last words of a command and its end come together: `adb/AdbLine` is one conversation with the phone for one attempt, reads only what is there, and is thrown away after. `core/Attempt` ends an attempt even when its work does not answer, and a new code or a touch on "Start" drops the old one. `AdbLineTest` plays the phone.
- The service of the beta listens on its own port (`OwnLink`), or the two apps would take each other's.
- `recording/AppCalls` records the calls of other apps: the mode of the phone says that one began, `AppCallTap` (privileged) whose it is and what the other side says. Off until asked for. Ordinary calls always go first.
- `data/Copies` writes to a folder of another app (Drive, Nextcloud): only through an unstable client, or its crash ends ours. What to copy is decided by `CopyPlan`, pure and tested.
- `ai/LocalEar` writes calls down on the phone with whisper.cpp (`:hearing`, bundled unchanged, see its NOTICE). The models are downloaded, checked by their SHA-256, never shipped. `EarPlan` cuts the speech and puts both sides in order, pure and tested.
- Look: `Settings.show(Level)` changes how much is on screen, never the colours nor the glass. A new detail of the look is a setting, a line in `core/Styles.KEYS` so that it travels with the styles, a choice in `StylePages`, and an entry of the index in `MoreTab`. Rows lie on `Plate`/`plateColor()`, never on a `Surface` of their own.
- Android rings by itself. The app only does it for a sound the user chose (`telecom/Ringer`), and
  only while the call's foreground service runs: Android 17 mutes everything else in the background.
- Change `userServiceVersion` with every change in `:userservice` or its AIDL file.
- `applicationId` and `appPackageId` in `:userservice` must be the same.
- Every text goes in the seven `values*/strings.xml`, with the same placeholders.
- Person colours come from `ui/theme/Person.kt`. No new colour on the call screen.
- Nothing about a call, a contact or a number may leave the phone, except the call the user asks the
  AI service of their choice to summarise or to answer, after the consent dialog, and the copies of recordings and
  settings to the folder they chose themselves (`data/Copies`).
- `system/DeadMode` refuses every call: emergency services always pass, a notification says it is on, and it is read
  through `Settings.deadNow`, never through `deadMode` alone.
- After an emergency call (`core/Rescue`, `Settings.helpAwaited`) nothing answers in the user's place and no filter refuses for an hour, except the numbers they blocked themselves. Whatever is added that answers or refuses calls looks at it first.
- A widget is one class in `widget/Widgets.kt`, one `res/xml/widget_*.xml`, one receiver and one line of `WidgetKind`.
  Its colours come from `widget/Skin.kt`, not from its layout. Their number is written in `widgets_text` and in both READMEs.
- Icons are written by `tools/icons/phosphor.py`: add a line there, do not draw them by hand.
- The launcher icons and their manifest entries are written by `tools/icons/launcher.py`, the symbols of the icon studio by `tools/icons/symbols.py`. Android takes no fabricated overlay from the shell, so a picture of the user goes on the home screen as a pinned shortcut, see `OwnIcon`.
- Every connection goes through `system/Net.kt` (`Net.use`, `Net.open`, `Net.check` before a WebSocket); `NetTest` fails otherwise. What the user starts asks `Net.missing()` first, what runs by itself looks at `Net.closed`. `[net]` in a commit message counts the packets on the emulator.
- The words Gemini Live writes are guesses, often in another language: `Scribe` writes them again from the sound and `Transcript` puts them in their place. Speech goes through `AiClient.writer`, with its own queue: Groq's free plan counts requests (10 a minute, 100 a day per model). `[assistant]` in a commit message tests a whole conversation with a fake live service.
- `Updates` reads the GitHub releases: an APK named `telephone-<version>.apk` under the tag `v<version>`, `-betaN` for the beta app. Changing either breaks the updates of everybody.
- `[maj]` in a commit message builds an older version and tests the update on the emulator.
- A tab may stand ready beside the one on screen: use `LocalTabShown` before taking the back key or marking things as seen.
- A button answers when the finger lands, not when it leaves: `ui/components/Press` (`springy`, `watch`). Compose alone waits a tenth
  of a second inside a pager.
- `ShizukuClient` reaches our privileged part by two ways: Shizuku's user service, and `RootMain` run by a plain command (`ShizukuShell`), because `LoadedApk.makeApplicationInner` crashes the first on MediaTek phones. Say "works" only when the part has answered; write each step to `core/Console`, never a number.
- `core/Logbook` holds everything the app does, for the user to read and share: write what happened, never to whom. No name, number, typed or spoken word, key. `Journal.add` and `Console.add` go there too. New windows of the interface get `Modifier.taps()` (sheets, dialogs, menus) or `Watched {}` (activities).
- While a `Bridge` is open the sound of the call belongs to it: `CallManager.takeSound` when it opens, `giveSound` once it is closed. Android moves the sound of a call only for the owner of its mode, and that is Shizuku's part then. Buttons show `CallManager.ui` (the last wish), never ask Android themselves.
- `system/Rights` only puts back what the user had given. `system/Admin` asks for no policy, and must stay that way. What was switched off while the app lived was switched off by its user: `Rights.left` forgets it. Android takes permissions back after an update, a restart or a forced stop: `moment()` sees all three.
- `system/Tune` asks Android, through the link, to compile the app once after each installation: `baseline-prof.txt` says what, so a new package of screens or of calls is added there.
- A list that is not there yet shows its shape (`ListToCome`), a wait of a few seconds is a `Waiting`. The outline of a picture comes from `PersonShape`, which draws each size once: never build a path in a row.
- `assistant/TextCall` speaks typed words in a call. It shares the way into the line with the assistant (`assistantWay`, `assistantProven`) and the "played by the phone itself" of the changed voice. It must work without any AI and with "Do not use the Internet". `PhoneEar` gives the sound of the call to Android's speech recognition, never the microphone.
- `desk/` is the switchboard (off until asked for). What a caller goes through is `DeskTalk`: pure, tested, twenty milliseconds at a time, the same on the line (`Desk`) and in the rehearsal (`Rehearsal`). Whose calls: `DeskRules` and `DeskPlan`, pure and tested, one line of text each in the settings; a value this version does not know must keep its usual one.
- The switchboard answers before Android rings, so every doubt is settled first, in `Desk.wants`: when it says yes the app has to ring if need be (`Ringer.promise`). To Telecom the call is active from the first second: the screens are told `CallPhase.DESK` or `RINGING` instead (`CallManager.hold`), and `UiCall.connected` tells the truth. A phone that rings over an open line needs `Ringer.startOver`: loudspeaker by hand, silent mode and Do Not Disturb looked at by us.
- Sounds of the switchboard are ready before the first call (`DeskSounds.prepare`), at 16 kHz and at one loudness (`Levels`). The music is computed (`Tunes`): old pieces or our own, no recording. `[standard]` in a commit message tests all of it on the emulator, `[appels]` only its calls, with `caller.pcm` in place of the caller.
- One slot of a reception holds a list of sounds (`DeskPlan.list`), played by `Mixer`: `Say` for voices (parts, times, silence between), `Bed` for music (pieces, left in their files). `DeskStep` is the order of the settings and of the call screen. A new sentence is a `DeskSlot`, with its line in `DeskSounds.words` and in `needed`.
- Keys of the caller come by their sound (`KeyEar`, pure, tried on hours of voices: loosen nothing without trying it again) or only by their name in the log of the phone (`KeyNames`, `KeyLog`, through Shizuku). `RingOver` rings from the privileged part when the app's own ringtone is not heard over an open line. No `MediaPlayer` in that process: it dies looking for subtitles, and the line with it. Bare samples only.
- `HoldLine` plays the user's sound to somebody put on hold in an ordinary call: Telecom goes on seeing an active call, the screens are told `HOLDING` (`CallManager.pause`). Its plan is the reception number `DeskPlan.HOLD`. When anything is in doubt the network holds the call.
- Every method of `IRecorderService.aidl` has a number of its own that never changes.
- The keyboard never changes the size or the place of anything on the call screen: its insets are left out of the frame (`CallRoot`), only the field follows it (`OverKeys`), and nothing is composed or removed because it is there (`UnderKeys`).
- Android 13 and later forget the language chosen for an app when its last screen is closed. A service or a widget starts from `Locales.own(base)`, a receiver uses `applicationContext`, never the context it is given: `App.getResources` keeps the language.
- Languages of a call come from `Tongues.known` (the usual one first) and change only through `Tongue`. The app's own sentences are read in the language of the conversation with `Tongues.words`, never with `ctx.getString`.
- `assistant/Paths`, `assistant/Turns` and `data/Origins` are pure and tested. The assistant never ends a call before `Farewell` agrees.
- AI requests go through `ai/Relay`, never through one client: `Rota` (pure, tested) decides who rests and who is asked. A 503 rests the whole service, a 429 only its key.
- `data/Merge` (pure, tested) finds people entered twice. Only what is `sure` may be joined in bulk. "Not the same person" is kept by Android itself (aggregation exceptions), not by us.
- `telecom/LouderVoice` only ever touches the sound received. The original goes down only once the copy is known to carry sound, and comes back at the first doubt.
- The signing key lives in the Actions cache (`signing-good`), read twice a week so that GitHub keeps it. A cache belongs to its branch, or to all when it is on the default one: `main` must stay the default. The workflow refuses to publish with any other key. Safer still: the `SIGNING_*` secrets.
- Two branches. `main`: the app; a new `versionName` publishes it. `beta`: the same code, from which a new `betaVersion` publishes the beta. Work goes to `main` first, then `git merge main` in `beta`.
- The beta is the same code under another name (`.beta`, `src/beta` holds only that), with its own version, `betaVersion`, and its own notes, `CHANGELOG-BETA.md`. What is risky is published there first.
- `voice/Signer` writes the signal of Protector (branch `protection`) in the user's voice, in the calls of this app: Protector only asks for it through `LinkShare` ("sign"), again and again while it wants it. Two apps on one line leave the other person in silence. Whatever goes wrong, the real microphone comes back at once and nothing is tried again by itself: the user has to be heard. `HoldLine`, `Desk`, `Assistant` and `TextCall` call `VoiceCall.leave()` before they take the line.
- The usual mute of a call (`isMicrophoneMute`) silences every capture of the microphone on the drivers of recent Snapdragon phones, the direct path included: a voice that stands in for the user's cannot be caught through it. Their own switch (`device_mute`, ten more in `CallBridge`) takes the microphone off the line alone, and some of them keep the capture of a phone that translates its calls open through the mute (`translate_record`, `RecorderService.translating`). Which ear hears is looked for while it rings at the other end (`VoiceCall.look`): in the call it would cost the other person the user's voice. Nobody can tell from outside whether a driver obeys it: `VoiceCall.clear` leaves the real microphone where it is until `Witness` has seen, in what our own recording catches of the user's side, that the line fell silent.
- In a `finally`, put everything inside one `withContext(NonCancellable) { … }`, and change thread inside it. `withContext(NonCancellable + Dispatchers.IO)` runs, but a job that was cancelled drops whatever follows it: the mute button once stayed with a voice that was over.
- Android looks for the microphone of an ordinary call with the mark VOICE_COMMUNICATION, for user number 0. Any audio rule (`AudioMixingRule`) on that mark must exclude number 0, or every ordinary call of the phone loses its microphone.
- `voice/` changes the user's voice in a call; off until asked for. The microphone of the call is shut first, given back whatever happens (`VoiceCall.recover`), and `recording/CallTap` gives recordings what really goes over the line. The engine in `:voicelab` is not ours: keep `voicelab/NOTICE`, and never commit or ship its voices.
- No punctuation glued to a translation in the code: `x_is` for "name: value", `quoted` for quotes. `tools/device/langs.py` ("[langues]" in the message of a commit) walks through the seven languages.
- `[essai]` in the message of a commit: built and tested, not published. `[seul news looks]`: only these tours. `[seul quick]`: five minutes on any branch (it opens, rings, is answered, shows its pages), before a version that changes what everybody sees; the result is `quick-test-<branch>.zip`. `[images]`: the pictures of the READMEs, in both languages, put together by `tools/pictures/readme.py`. `[mots]`: how much the transcription on the phone understands, measured on real voices in seven languages by `tools/hearing/words.py`.
- What needs Shizuku says so (`ui/components/ShizukuParts`): greyed, with what is missed. Never a dead end, never a condition to go on.
- A clock or a poll in a page runs in `WhileSeen`, never in a bare `LaunchedEffect`: a page left open in the background must cost nothing.
- Lists show twins once (`Twins`, in `data/Origins`): anything that changes a contact goes through `Contact.ids`, not `id` alone.
- A notification opens a screen of this app, never another app: HyperOS drops the touch without a word.
- Something under the finger moves with `ui/components/Glide`, never with `Animatable.snapTo` in a
  coroutine: the end of a quick swipe would be lost.
- `USE_EXACT_ALARM` serves call-back reminders. Google Play refuses it here: remove it for a Play build.
- `tools/device/run.py` drives the APK on an emulator and saves a picture of each step. Look at them.
  It keeps animations on: a spring overshoots, and a negative padding, corner or weight throws.
- `tools/device/deep.py` goes further: a cloud account as the default place for contacts, a real Shizuku, a fake AI
  service (`fake_google.py`), a recorded call and its summary. It cannot prove the assistant's sound: only a real call can.
  With names of parts at the end it runs only those: `own_link app_calls outside ear` is the tour "news", with `:trialcall` in the part of WhatsApp.
- Keys typed by users live in `ai/Keys`. Never in settings, logs, backups or tests.
- The app is called "Téléphone" ("Phone" in English). Joynix is the author, not part of the name.
- Never copy assets, names or layouts from Xiaomi or another vendor.
