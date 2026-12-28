<h1 align="center">Yet Another Dialer</h1>
<p align="center"><b>(YAD, Phone)</b></p>

<p align="center"><b>The Android phone app that does more and asks for nothing in return.</b><br>
Liquid glass, spam filter, recording, AI summaries and offline mode. Free, open source, no account, no ads.</p>

<p align="center">
  <a href="https://github.com/joynix28/yet-another-dialer/releases/latest"><img alt="Version" src="https://img.shields.io/github/v/release/joynix28/yet-another-dialer?label=version&color=16A34A"></a>
  <a href="https://github.com/joynix28/yet-another-dialer/actions"><img alt="Build" src="https://img.shields.io/github/actions/workflow/status/joynix28/yet-another-dialer/build.yml?branch=main&label=build"></a>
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

## Why you'll switch

**🛡️ Cold calls, over.** Official French cold-call ranges are recognised out of the box, with public lists and your own rules on top. Every filtered call says why.

**📵 Offline mode.** One button and no call gets through: for an hour, for the night, or until you say so. It can answer with a text message and let your favourites in. Emergency services always get through.

**🎙️ Both voices recorded, without root.** With [Shizuku](https://shizuku.rikka.app), recordings hold you and the other person. Without it, the microphone takes over.

**✨ Hang up, the summary is ready.** What you talked about, what is left to do, the dates to remember. With your own Gemini, Groq, Mistral or Cloudflare keys, up to five per service: when one is overloaded, the next takes over. Nothing goes through a server of ours.

**💧 Real liquid glass.** A lens that bends light, and a drop that follows your finger from screen to screen. Four strengths, including none.

**🎨 Yours.** Eight complete styles, any colour, typefaces, shapes, keypad, call screen with your picture, app icon, and fifteen widgets, one of them a whole keypad on the home screen.

**🎭 Your voice, changed.** Fifteen voices, for fun or for privacy during a call. Off at first, never in emergency calls, and never to deceive anybody.

**🤖 An assistant that answers** *(experimental)*. It says it is a machine, asks why people call and writes everything down live. Listen in or take over whenever you like.

Also: slide to answer, reminders, quick messages, ringtones by contact and SIM, dual SIM, conference, Wi-Fi calling, bubble, notes, import from every Google account, `.vcf` export, backup, tablets and 7 languages.

## Next to the others

| | **Phone** (this app) | Phone by Google | Fossify Phone | Rill Phone | One Dialer |
|---|---|---|---|---|---|
| Open source | ✅ GPL-3.0 | ❌ | ✅ GPL-3.0 | ✅ GPL-3.0 | ✅ GPL-3.0 |
| Recording | ✅ both voices with Shizuku, microphone otherwise | ⚠️ depends on country and phone, an announcement tells the other person | ❌ | ❌ | ⚠️ with a second app |
| AI summary | ✅ with your key, from Android 9 | ⚠️ Pixel 9 and later, some countries | ❌ | ❌ | ❌ |
| Assistant that answers | 🧪 experimental, with Shizuku | ⚠️ mostly Pixel, some countries | ❌ | ❌ | ❌ |
| French cold-call ranges (Arcep) | ✅ | not documented | ❌ | ❌ | ❌ |
| Refuse everything, with duration and SMS | ✅ | not documented | ❌ | ❌ | ❌ |
| Widgets | ✅ 15 | not compared | ❌ | 1 | ❌ |
| Liquid glass | ✅ | ❌ | ❌ | ✅ | ✅ |
| Works without the Internet | ⚠️ yes, except lists and AI | not documented | ✅ no Internet permission | ⚠️ | ⚠️ |
| Languages | 7 | dozens | about 80 | about 18 | 8 |
| Where to get it | GitHub | Google Play | F-Droid, Google Play | Google Play, GitHub | Google Play (open testing), GitHub |

<sub>Checked at the end of December 2026 in the public code and documentation of each project ([Google help: recording](https://support.google.com/phoneapp/answer/9803950), [Call Screen](https://support.google.com/phoneapp/answer/9118387), [Fossify Phone](https://github.com/FossifyOrg/Phone), [Rill Phone](https://github.com/Goodwy/RPhone), [One Dialer](https://github.com/syedarhamraza/one-dialer)). Something wrong? [Tell us](../../issues/new) and it will be fixed.</sub>

**Let's be honest.** This app is young. If you want one proven for years that never touches the Internet, Fossify Phone is excellent. If you want everything in one place, you found it.

## What stays with you

- No account, no ads, no tracking, no server of ours.
- Contacts, call log, notes and recordings stay on the phone.
- A call only goes to an AI once you entered your key and agreed. You choose the service.
- The code is here: check it.

## Installed in two minutes

1. [Download the APK](https://github.com/joynix28/yet-another-dialer/releases/latest) and open it.
2. Follow the welcome: default app, permissions, steps for your brand of phone.
3. With Shizuku, one button grants all the rest.

A setting is greyed out? **App info → menu at the top right → Allow restricted settings.** Then make a test call each way, locked phone included, and keep the original phone app installed.

## Which Android for what

| Feature | From | What it takes |
|---|---|---|
| Calls, contacts, spam protection, offline mode, 15 widgets, looks | Android 9 (API 28) | Phone chosen as the default app |
| Recording by microphone (mostly your voice) | Android 9 (API 28) | The app's accessibility switch |
| Call summary by AI | Android 9 (API 28) | Internet and your own key (Gemini, Groq, Mistral or Cloudflare) |
| Liquid glass | Android 12 (API 31), complete from Android 13 (API 33) | Nothing. Before: a plain, light display |
| Wallpaper colours | Android 12 (API 31) | Nothing |
| Recording both voices | Android 12 (API 31) | Shizuku, or the built-in ADB link |
| Hearing the other person louder than the maximum | Android 12 (API 31) | Shizuku. Before: volume at its highest |
| Assistant that answers (experimental) | Android 13 (API 33) | Shizuku, an AI key and a phone that allows it |
| Changed voice during a call | Android 13 (API 33), 64 bits | Shizuku, 57 MB of voices downloaded once and a phone that allows it |
| Trying the changed voices on yourself | Android 9 (API 28), 64 bits | The downloaded voices |

**Shizuku** is a free, optional app, without root. It starts without a computer from Android 11 on, and has to be started again after each reboot. It also grants every permission in one touch and switches Wi-Fi calling from the app. **On Android 9, 10 and 11**, Phone works without it: the features of the table that need it only begin with Android 12.

**Languages**: 7, fully translated. English, French, Spanish, German, Italian, Portuguese, and Arabic laid out from right to left. Chosen in the app on every version, and in Android's settings too from version 13.

**Checked on**: simulated Android 9 and 16, and a Xiaomi 15. Other phones should work, but have not been tried.

> **Recording a call**: tell the other person, and check the law where you live.

## Take part

An idea, a bug, a translation? [Open an issue](../../issues/new). To build it: JDK 21, then `./gradlew :app:assembleRelease`. More in [docs/COMPILER.md](docs/COMPILER.md) (French).

## Credits

Every project whose code, data or ideas helped is named in [NOTICE](NOTICE). Not affiliated with Google, Xiaomi, Apple or Orange.

## Licence and use of AI

**Licence.** [GPL-3.0-or-later](LICENSE). Use it, change it, share it. Every copy, fork and modified version must stay open source under the same licence and **keep the credit to [joynix28](https://github.com/joynix28)** in [NOTICE](NOTICE), the README and the About page (section 7(b) of the GPL). Please also [tell me](../../issues/new) about your fork: this is a request, the GPL does not allow making it a condition.

**AI.** I own it: this app is written with the help of an AI (Claude, by Anthropic). I decide what it does, I try it on my own phone and I answer for what I publish. For each version, the code goes through unit tests and automatic analysis, then the APK is installed on a simulated phone that receives simulated calls. Everything is public: the code, the tests and their results.
