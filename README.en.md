<h1 align="center">Yet Another Dialer</h1>
<p align="center"><b>(YAD, Phone)</b></p>

<p align="center"><b>The Android phone app that does more and asks for nothing in return.</b><br>
Liquid glass, spam filter, recording, AI summaries and offline mode. Free, open source, no account, no ads.</p>

<p align="center">
  <a href="https://github.com/joynix28/yet-another-dialer/releases/latest"><img alt="Version" src="https://img.shields.io/github/v/release/joynix28/yet-another-dialer?label=version&color=16A34A"></a>
  <a href="https://github.com/joynix28/yet-another-dialer/actions"><img alt="Build" src="https://img.shields.io/github/check-runs/joynix28/yet-another-dialer/main?nameFilter=apk&label=build"></a>
  <a href="https://github.com/joynix28/yet-another-dialer/releases"><img alt="downloads" src="https://img.shields.io/github/downloads/joynix28/yet-another-dialer/total?label=downloads&color=0C8F9E"></a>
  <a href="https://hits.sh/github.com/joynix28/yet-another-dialer/"><img alt="views" src="https://hits.sh/github.com/joynix28/yet-another-dialer.svg?label=views&color=8A44D6"></a>
  <a href="https://github.com/joynix28/yet-another-dialer/stargazers"><img alt="stars" src="https://img.shields.io/github/stars/joynix28/yet-another-dialer?label=stars&color=E08A00"></a>
  <img alt="Android 9+" src="https://img.shields.io/badge/Android-9%2B-3DDC84?logo=android&logoColor=white">
  <a href="LICENSE"><img alt="GPL-3.0" src="https://img.shields.io/badge/GPL--3.0-or--later-3A66F0"></a>
</p>

<p align="center">
  <a href="https://github.com/joynix28/yet-another-dialer/releases/latest"><b>⬇️ Download the APK</b></a> ·
  <a href="CHANGELOG.md">What's new</a> ·
  <a href="https://github.com/joynix28/yet-another-dialer/issues">Report a bug</a> ·
  <a href="README.md">🇫🇷 Français</a>
</p>

![The Phone app](docs/ecrans.jpg)

<p align="center"><sub>Pictures taken on a simulated phone, in French. Names, numbers and the summary are made up.</sub></p>

## What it does

- 📞 **Calls**: smart keypad, dual SIM, conference, reminders, quick messages, bubble
- 👥 **Contacts**: Google, phone and SIM together, duplicates merged, `.vcf` import and export
- 🎙️ **Call recording**: both voices *(with Shizuku)*, or the microphone without it
- ✨ **AI summary of conversations**: the essentials, what to do, the dates *(your API key; Shizuku to hear both voices)*
- 🤖 **AI answers when you are not available**: an assistant picks up and writes everything down, experimental *(Shizuku + API key)*
- ⌨️ **Speak by text**: you type, a voice says it in the call, without your microphone; transcript with or without AI *(Shizuku)*
- ☎️ **Switchboard**: calls are answered in your place with your welcome and music, then the phone rings; answering machine, hours, filters, several pieces of music, repeated messages, keys of your choice *(Shizuku)*
- ⏸️ **Putting on hold**: during a call, the other person hears your music, a file or your voice *(Shizuku)*
- 🎭 **Changed voice during a call**: 15 voices *(Shizuku)*
- 🛡️ **Spam protection**: French telemarketing known from the start, public lists, your own rules
- 🔕 **Silent mode** ("Offline mode" in the app): refuses every call for as long as you choose, except your favourites if you like. Emergencies always get through
- 💧 **Liquid glass**, in the spirit of Apple's Liquid Glass: four strengths, one of them none
- 🎨 **Deep customisation**: styles, colours, fonts, keypad, call screen, app icon (1,400 symbols, emoji or your picture, every colour)
- 🧩 **18 widgets**, one of them a whole keypad on the home screen
- 🌍 **Multilingual**: English, French, Spanish, German, Italian, Portuguese, Arabic
- ✈️ **100% without the internet if you like**: one switch, and the app talks to nobody
- 📜 **Live logs**: everything the app does, to filter, copy or share, without any name, number or message
- 🔓 **Open source** (GPL-3.0) and **free**: no account, no ads, no tracking

Everything works **on Wi-Fi and on 4G/5G**. The **API key** is created at the service you choose (Gemini, Groq, Mistral, Cloudflare) and pasted into the app. **[Shizuku](https://shizuku.rikka.app)** is a free app, without root; on a rooted phone, root can take its place. Both are optional: everything else works without them.

## Install it

1. [Download the APK](https://github.com/joynix28/yet-another-dialer/releases/latest) and open it.
2. Follow the welcome: default app, permissions, steps for your brand of phone.
3. With Shizuku, one button grants all the rest.

A setting is greyed out? **App info → menu at the top right → Allow restricted settings.** Then make a test call each way, and keep the original phone app installed.

**Two versions**: [the normal one](https://github.com/joynix28/yet-another-dialer/releases/latest) and [the beta](https://github.com/joynix28/yet-another-dialer/releases), which gets what is new first and installs beside it.

## Which Android for what

| Feature | From | What it takes |
|---|---|---|
| Calls, contacts, spam protection, offline mode, 18 widgets, looks | Android 9 (API 28) | Phone chosen as the default app |
| Recording by microphone (mostly your voice) | Android 9 (API 28) | The app's accessibility switch |
| Call summary by AI | Android 9 (API 28) | Internet and your own key (Gemini, Groq, Mistral or Cloudflare) |
| Liquid glass | Android 12 (API 31), complete from Android 13 (API 33) | Nothing. Before: a plain, light display |
| Wallpaper colours | Android 12 (API 31) | Nothing |
| Icon: 12 logos, 10 colours | Android 9 (API 28) | Nothing |
| Icon studio | Android 9 (API 28) | A home screen that accepts shortcuts |
| Doing without the internet | Android 9 (API 28) | Nothing |
| Updates from the app | Android 9 (API 28), without a question from Android 12 (API 31) | Letting the app install its updates |
| Root in place of Shizuku (experimental) | Android 12 (API 31) | A rooted phone |
| Recording both voices | Android 12 (API 31) | Shizuku, or the built-in ADB link |
| Hearing the other person louder than the maximum | Android 12 (API 31) | Shizuku. Before: volume at its highest |
| Assistant that answers (experimental) | Android 13 (API 33) | Shizuku, an AI key and a phone that allows it |
| Speak by text (experimental) | Android 13 (API 33) | Shizuku and a phone that allows it. AI is optional |
| Switchboard and answering machine (experimental) | Android 13 (API 33) | Shizuku and a phone that allows it. AI is optional |
| Changed voice during a call | Android 13 (API 33), 64 bits | Shizuku, 57 MB of voices downloaded once and a phone that allows it |
| Trying the changed voices on yourself | Android 9 (API 28), 64 bits | The downloaded voices |

**Shizuku** is a free, optional app, without root. It starts without a computer from Android 11 on, and has to be started again after each reboot. It also grants every permission in one touch and switches Wi-Fi calling from the app. **On Android 9, 10 and 11**, Phone works without it: the features of the table that need it only begin with Android 12.

**Languages**: 7, fully translated. English, French, Spanish, German, Italian, Portuguese, and Arabic laid out from right to left. Chosen in the app on every version, and in Android's settings too from version 13.

**Checked on**: simulated Android 9 and 16, and a Xiaomi 15. Other phones should work, but have not been tried.

> **Recording a call**: tell the other person, and check the law where you live.
>
> **Changed voice**: for fun or for privacy, never to deceive. Not available in emergency calls.

## Your data

- Contacts, call log, notes and recordings stay on the phone. No server of ours.
- A call only goes to an AI once you entered your key and agreed.
- The voice is changed on the phone, nothing is sent.
- **"Do not use the internet"** (first launch or settings): the app sends and receives nothing any more. Can be undone at any time.
- For updates, the app reads the list of versions on GitHub each day and says nothing about you. It can be turned off in the settings.

<details>
<summary><b>Compared with other apps</b></summary>

| | **Phone** (this app) | Phone by Google | Fossify Phone | Rill Phone | One Dialer |
|---|---|---|---|---|---|
| Open source | ✅ GPL-3.0 | ❌ | ✅ GPL-3.0 | ✅ GPL-3.0 | ✅ GPL-3.0 |
| Recording | ✅ both voices with Shizuku, microphone otherwise | ⚠️ depends on country and phone, an announcement tells the other person | ❌ | ❌ | ⚠️ with a second app |
| AI summary | ✅ with your key, from Android 9 | ⚠️ Pixel 9 and later, some countries | ❌ | ❌ | ❌ |
| Assistant that answers | 🧪 experimental, with Shizuku | ⚠️ mostly Pixel, some countries | ❌ | ❌ | ❌ |
| French cold-call ranges (Arcep) | ✅ | not documented | ❌ | ❌ | ❌ |
| Refuse everything, with duration and SMS | ✅ | not documented | ❌ | ❌ | ❌ |
| Widgets | ✅ 18 | not compared | ❌ | 1 | ❌ |
| Liquid glass | ✅ | ❌ | ❌ | ✅ | ✅ |
| Works without the Internet | ⚠️ yes, except lists and AI | not documented | ✅ no Internet permission | ⚠️ | ⚠️ |
| Languages | 7 | dozens | about 80 | about 18 | 8 |
| Where to get it | GitHub | Google Play | F-Droid, Google Play | Google Play, GitHub | Google Play (open testing), GitHub |

<sub>Checked at the end of December 2026 in the public code and documentation of each project ([Google help: recording](https://support.google.com/phoneapp/answer/9803950), [Call Screen](https://support.google.com/phoneapp/answer/9118387), [Fossify Phone](https://github.com/FossifyOrg/Phone), [Rill Phone](https://github.com/Goodwy/RPhone), [One Dialer](https://github.com/syedarhamraza/one-dialer)). Something wrong? [Tell us](../../issues/new) and it will be fixed.</sub>

This app is young. For one proven for years that never touches the Internet, Fossify Phone is excellent.

</details>

## Take part

An idea, a bug, a translation? [Open an issue](../../issues/new). To build it: JDK 21, then `./gradlew :app:assembleRelease`. More in [docs/COMPILER.md](docs/COMPILER.md) (French).

<a id="credits"></a>
## Credits

**Code included**

- **[VoiceMaude](https://github.com/joynix28/VoiceMaude)** — by Joy (joynix28), based on [Voracle](https://github.com/fox3000foxy/Voracle) by Foxy (fox3000foxy): the changed voice. The engine follows [Beatrice 2](https://github.com/ichigirl/beatrice-v2-kotlin-port) (Project Beatrice, IchiGirl).
- **[Joynix Androcord](https://github.com/joynix28/joynix-androcord)**: the recording engine.
- **[Phosphor Icons](https://github.com/phosphor-icons/core)**: the icons.

Data, ideas and every other project that helped are named in [NOTICE](NOTICE). Not affiliated with Google, Xiaomi, Apple or Orange.

## Licence and use of AI

**Licence.** [GPL-3.0-or-later](LICENSE). Use it, change it, share it. Every copy, fork and modified version must stay open source under the same licence and **keep the credit to [joynix28](https://github.com/joynix28)** in [NOTICE](NOTICE), the README and the About page (section 7(b) of the GPL). Please also [tell me](../../issues/new) about your fork: this is a request, the GPL does not allow making it a condition.

**AI.** I own it: this app is written with the help of an AI (Claude, by Anthropic). I decide what it does, I try it on my own phone and I answer for what I publish. For each version, the code goes through unit tests and automatic analysis, then the APK is installed on a simulated phone that receives simulated calls. Everything is public: the code, the tests and their results.
