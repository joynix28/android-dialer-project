#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""The oldest Android the app accepts: it starts, becomes the phone app, shows its pages and takes a call.

Usage: old.py <apk> <output folder>
"""
import os, re, sys, time
import run
from run import APK, OUT, PKG, active, adb, back, every, find, gsm, launch, problems, see, sh, shot, tab, tap

adb("root"); time.sleep(3); adb("wait-for-device")
sh("setprop persist.sys.locale fr-FR; stop; sleep 2; start")
for _ in range(90):
    if sh("getprop sys.boot_completed").strip() == "1" and sh("pidof com.android.systemui").strip():
        break
    time.sleep(2)
time.sleep(15)
sh("settings put system screen_off_timeout 1800000; svc power stayon true; input keyevent 82; wm dismiss-keyguard")
print("Android", sh("getprop ro.build.version.release").strip(), sh("getprop persist.sys.locale").strip())
said = adb("install", "-r", "-g", APK, timeout=240).strip(); print(said[-200:])
if "Success" not in said:
    problems.append("does not install: " + said[-300:])
print("dialer:", sh(f"telecom set-default-dialer {PKG}").strip())
adb("logcat", "-c")
launch(); time.sleep(3); shot("welcome")
for _ in range(9):
    if not (tap("Suivant", must=False, tries=1) or tap("Plus tard", must=False, tries=1) or tap("Continuer sans Shizuku", must=False, tries=1)):
        break
shot("last-step"); tap("Démarrer", must=False)
for t in ("Contacts", "Favoris", "Réglages", "Appels"):
    tab(t, must=False, wait=3); shot(t.encode("ascii", "ignore").decode().lower())
for p in ("Personnaliser", "Autorisations et réglages", "Contacts en double"):
    run.settings(p, must=False); time.sleep(1); shot("page-" + re.sub(r"\W+", "-", p)[:12]); back()
gsm("call 0639981240"); time.sleep(6); shot("ringing")
tap("Répondre", must=False) or run.slide(must=False)
if not active():
    gsm("accept 0639981240")
time.sleep(3); shot("in-call")
if "0639981240" not in sh("dumpsys telecom") and not find("Raccrocher"):
    problems.append("the call is not on screen")
see("Raccrocher")
tap("Raccrocher", must=False, wait=3); shot("after-call")
launch(); tab("Appels", must=False); time.sleep(2); shot("log")
log = adb("logcat", "-d", "-v", "time", timeout=120); open(f"{OUT}/logcat.txt", "w").write(log)
for b in [b for b in log.split("FATAL EXCEPTION")[1:] if PKG in b[:600]][:5]:
    problems.append("crash" + b[:1800])
for l in sorted(set(re.findall(r"NoSuchMethodError[^\n]*|NoClassDefFoundError[^\n]*", log)))[:10]:
    print("  ", l[:200])
text = "\n\n".join(problems) or "No problem found."
open(f"{OUT}/report.txt", "w").write(text); print("\n==== report ====\n" + text)
sys.exit(1 if problems else 0)
