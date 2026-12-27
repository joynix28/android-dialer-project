#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Drives the app on an emulator: first launch, every main screen, and real (simulated) calls.

Usage: run.py <apk> <output folder>
Saves a picture of each step and the log. Fails when the app crashes or a step cannot be done.
"""
import os, re, subprocess, sys, time
import xml.etree.ElementTree as ET

APK, OUT = sys.argv[1], sys.argv[2]
PKG = "io.github.joynix28.phone"
MAIN = f"{PKG}/io.github.joynix28.dialer.ui.MainActivity"
os.makedirs(OUT, exist_ok=True)
problems, step_no = [], 0


def adb(*args, check=False, binary=False, timeout=60):
    try:
        r = subprocess.run(["adb", *args], capture_output=True, timeout=timeout)
    except subprocess.TimeoutExpired:
        return b"" if binary else ""
    if check and r.returncode:
        print("adb", args, r.stderr.decode(errors="ignore"))
    return r.stdout if binary else r.stdout.decode(errors="ignore")


def sh(cmd, **k):
    return adb("shell", cmd, **k)


def shot(name):
    global step_no
    step_no += 1
    path = f"{OUT}/{step_no:02d}-{name}.png"
    with open(path, "wb") as f:
        f.write(adb("exec-out", "screencap", "-p", binary=True))
    print("·", os.path.basename(path), flush=True)


def tree():
    for _ in range(4):
        sh("rm -f /sdcard/ui.xml; uiautomator dump /sdcard/ui.xml")
        xml = adb("exec-out", "cat", "/sdcard/ui.xml")
        if "<hierarchy" in xml:
            try:
                return list(ET.fromstring(xml[xml.index("<"):]).iter("node"))
            except ET.ParseError:
                pass
        time.sleep(1)
    return []


def find(label, exact=False):
    want = label.lower()
    for n in tree():
        for a in ("text", "content-desc"):
            v = n.get(a, "").lower()
            if v == want or (not exact and want in v):
                x1, y1, x2, y2 = map(int, re.findall(r"\d+", n.get("bounds")))
                if x2 > x1 and y2 > y1:
                    return (x1 + x2) // 2, (y1 + y2) // 2
    return None


def tap(label, exact=False, wait=1.2, must=True, tries=3):
    for _ in range(tries):
        p = find(label, exact)
        if p:
            sh(f"input tap {p[0]} {p[1]}")
            time.sleep(wait)
            return True
        time.sleep(1)
    if must:
        problems.append(f"« {label} » not found on screen (after picture {step_no})")
        shot("missing-" + re.sub(r"\W+", "-", label)[:24])
    return False


def see(label, tries=4):
    for _ in range(tries):
        if find(label):
            return True
        time.sleep(1)
    problems.append(f"« {label} » should be visible (after picture {step_no})")
    shot("missing-" + re.sub(r"\W+", "-", label)[:24])
    return False


def back(n=1):
    for _ in range(n):
        sh("input keyevent 4")
        time.sleep(0.9)


def launch(action=None):
    sh(f"am start -W -n {MAIN}" if not action else action)
    time.sleep(2)


def gsm(cmd):
    print("  gsm", cmd, adb("emu", "gsm", *cmd.split()).strip())


HERE = os.path.dirname(os.path.abspath(__file__))


def contact(name, number, starred=0, photo=None):
    first, _, last = name.partition(" ")
    out = sh("content insert --uri content://com.android.contacts/raw_contacts --bind account_name:n: --bind account_type:n:")
    rid = re.findall(r"_id=(\d+)", sh("content query --uri content://com.android.contacts/raw_contacts --projection _id"))
    if not rid:
        problems.append("contacts could not be created: " + out.strip())
        return
    r = max(map(int, rid))
    d = "content insert --uri content://com.android.contacts/data --bind raw_contact_id:i:%d --bind mimetype:s:vnd.android.cursor.item/" % r
    sh(f"{d}name --bind data2:s:'{first}' --bind data3:s:'{last}'")
    sh(f"{d}phone_v2 --bind data1:s:'{number}' --bind data2:i:2")
    if starred:
        sh(f"content update --uri content://com.android.contacts/raw_contacts/{r} --bind starred:i:1")
    if photo:
        with open(f"{HERE}/photos/{photo}.jpg", "rb") as f:
            subprocess.run(["adb", "shell", f"content write --uri content://com.android.contacts/raw_contacts/{r}/display_photo"], stdin=f, timeout=60)


def call_log(number, kind, minutes_ago, seconds):
    when = int((time.time() - minutes_ago * 60) * 1000)
    sh(f"content insert --uri content://call_log/calls --bind number:s:{number} --bind type:i:{kind} --bind date:l:{when} "
       f"--bind duration:i:{seconds} --bind new:i:0 --bind presentation:i:1")


def prepare():
    adb("root"); time.sleep(3); adb("wait-for-device")
    print(adb("install", "-r", "-g", APK, timeout=240))
    for k in ("window_animation_scale", "transition_animation_scale", "animator_duration_scale"):
        sh(f"settings put global {k} 0")
    sh("settings put system screen_off_timeout 1800000; svc power stayon true; wm dismiss-keyguard")
    sh(f"cmd locale set-app-locales {PKG} --user 0 --locales fr-FR")
    sh(f"appops set {PKG} USE_FULL_SCREEN_INTENT allow; appops set {PKG} SYSTEM_ALERT_WINDOW allow")
    # A French SIM, so that prices, ranges and formats are those of France.
    sh("setprop gsm.sim.operator.iso-country fr; setprop gsm.operator.iso-country fr")
    people = [("Inès Marchand", "+33639981240", 1, "ines"), ("Papa", "0199004518", 1, "papa"), ("Camille Berthelot", "+33639982761", 1, "camille"), ("Yanis", "0639984402", 1),
              ("Garage du Port", "0199001177", 0), ("Lina Costa", "0639985510", 0), ("Mamie", "0199003322", 0), ("Théo Rivière", "0639986677", 0),
              ("Élodie Nowak", "0639987788", 0), ("Zoé", "0639989900", 0), ("Karim Haddad", "0639981111", 0), ("Bureau", "0199008800", 0)]
    for p in people:
        contact(*p)
    for c in (("+33639981240", 1, 25, 184), ("+33639981240", 1, 31, 60), ("0948217603", 3, 100, 0), ("0199004518", 2, 310, 760), ("0639985510", 2, 1500, 45),
              ("0899123456", 1, 1600, 12), ("+447700900123", 3, 1720, 0), ("0199001177", 1, 2900, 260), ("+33639982761", 2, 4300, 1290), ("0639984402", 5, 5800, 0)):
        call_log(*c)
    adb("logcat", "-c")


def box(label):
    """Bounds of the control with exactly this description."""
    for n in tree():
        if n.get("content-desc", "").lower() == label.lower() or n.get("text", "").lower() == label.lower():
            return tuple(map(int, re.findall(r"\d+", n.get("bounds"))))
    return None


def slide(must=True):
    b = box("Répondre")
    if not b:
        if must:
            problems.append(f"slider not found (after picture {step_no})")
        return False
    x1, y1, x2, y2 = b
    y, r = (y1 + y2) // 2, (y2 - y1) // 2
    sh(f"input swipe {x1 + r} {y} {x2 - 6} {y} 420")
    time.sleep(3)
    return True


def onboarding():
    launch()
    shot("welcome")
    tap("Suivant"); shot("default-app")
    sh(f"cmd role add-role-holder --user 0 android.app.role.DIALER {PKG}")
    print("dialer:", sh("cmd role get-role-holders --user 0 android.app.role.DIALER").strip())
    tap("Plus tard", must=False); shot("permissions")
    tap("Suivant", must=False); shot("system")
    tap("Suivant", must=False); shot("background")
    tap("Suivant", must=False); shot("extras")
    tap("Suivant", must=False); shot("done")
    tap("Démarrer")


def screens():
    time.sleep(2); shot("calls-keypad")
    for k in "4637":
        tap(k + ", ", wait=0.4)
    time.sleep(1); shot("t9-ines"); see("Inès Marchand")
    tap("Clavier en plein écran", wait=1.5); shot("keypad-full")
    tap("Effacer", wait=0.3, must=False)
    for k in "899123456":
        tap(k if k == "1" else k + ", ", wait=0.15, must=False)
    shot("keypad-full-number")
    tap("Ajouter un contact", wait=2, must=False); shot("quick-save"); back(2)
    tap("Réduire le clavier", wait=1.5, must=False); back(); time.sleep(1)
    tap("Masquer le clavier", must=False); shot("calls-list")
    tap("Garage du Port", wait=1.5, must=False); shot("calls-actions")
    tap("Contacts", exact=True); shot("contacts"); see("Camille Berthelot")
    sh("input swipe 500 1500 500 900 250"); time.sleep(1); shot("contacts-scrolled"); sh("input swipe 500 900 500 1700 250"); time.sleep(1)
    tap("Camille Berthelot"); shot("contact"); sh("input swipe 500 1700 500 500 250"); time.sleep(1); shot("contact-scrolled"); back()
    tap("Favoris", exact=True); shot("favourites")
    tap("Plus", exact=True); shot("more")
    sh("input swipe 500 1800 500 500 250"); time.sleep(1); shot("more-bottom"); sh("input swipe 500 500 500 1900 200"); time.sleep(1)
    for page, name in (("Protection", "protection"), ("Enregistrements", "recordings"), ("Assistant", "assistant"), ("Contacts et Google", "accounts")):
        if tap(page, exact=True):
            shot(name)
            if name == "protection":
                sh("input swipe 500 1700 500 500 250"); time.sleep(1)
                if tap("Listes et sources", must=False): shot("sources"); back()
            if name == "assistant":
                if tap("Voir un exemple", must=False): time.sleep(9); shot("assistant-demo"); tap("Raccrocher", must=False)
            back()
    for query, page, name in (("vibration", "Vibration", "ringtones"), ("propos", "Délais proposés", "replies"), ("liquide", "Verre liquide", "look"), ("service", "Service", "ai"),
                              ("touches", "Taille des touches", "keypad-settings"), ("poche", "Mode poche", "call-settings"), ("dossier", "Dossier", "recorder"),
                              ("wi-fi", "Appels Wi-Fi", "network"), ("micro", "Micro", "tests"), ("batterie", "Pas de restriction de batterie", "health")):
        if not tap("Rechercher un réglage", wait=0.6, must=False, tries=1):
            tap("Effacer", exact=True, wait=0.4, must=False, tries=1)
            tap("Rechercher un réglage", wait=0.6, must=False, tries=1)
        sh(f"input text '{query}'"); time.sleep(1)
        if name == "ringtones": shot("settings-search")
        if tap(page, exact=True, must=False, tries=1): shot(name); back()
        else: print("  page not found:", page); shot("search-" + name)
    tap("Effacer", exact=True, must=False, tries=1); back(); launch(); tap("Appels", exact=True, must=False)


def incoming():
    sh("input keyevent 3"); time.sleep(1)
    gsm("call 0639981240"); time.sleep(5); shot("ringing-photo"); see("Inès Marchand")
    tap("Message", exact=True, wait=1.5, must=False); shot("reply-sheet"); back()
    tap("Me rappeler", wait=1.5, must=False); shot("remind-sheet"); back()
    slide(); shot("talking"); see("Raccrocher")
    tap("Haut-parleur", wait=1, must=False); shot("speaker")
    tap("Clavier", exact=True, wait=1); shot("call-keypad"); tap("Masquer le clavier", wait=1, must=False)
    tap("Attente", exact=True); shot("on-hold"); tap("Attente", exact=True)
    sh("input keyevent 3"); time.sleep(3); shot("floating-window")
    sh("cmd statusbar expand-notifications"); time.sleep(2); shot("call-notification"); sh("cmd statusbar collapse"); time.sleep(1)
    launch(); time.sleep(1); shot("return-bar")
    tap("Revenir", exact=True, must=False); time.sleep(1); shot("returned")
    gsm("call 0199004518"); time.sleep(5); shot("second-call")
    gsm("cancel 0199004518"); time.sleep(3)
    launch(f"am start -W -n {PKG}/io.github.joynix28.dialer.ui.call.CallActivity"); shot("back-in-call")
    tap("Raccrocher", wait=1, must=False); shot("after-call-known"); time.sleep(6)

    gsm("call 0639985510"); time.sleep(5); shot("ringing-initials"); slide(); shot("talking-initials"); gsm("cancel 0639985510"); time.sleep(7)
    gsm("call 0899123456"); time.sleep(5); shot("ringing-warned"); gsm("cancel 0899123456"); time.sleep(4)
    gsm("call 0948217603"); time.sleep(5); shot("spam-silenced"); gsm("cancel 0948217603"); time.sleep(3)
    sh("cmd statusbar expand-notifications"); time.sleep(2); shot("notifications"); sh("cmd statusbar collapse")

    sh("svc power stayon false; input keyevent 223"); time.sleep(3)
    gsm("call 0639990000"); time.sleep(6); shot("ringing-locked")
    gsm("accept 0639990000"); time.sleep(3); shot("talking-locked")
    gsm("cancel 0639990000"); time.sleep(2); shot("after-call-card"); time.sleep(1)
    sh("svc power stayon true; input keyevent 224; wm dismiss-keyguard"); back(); time.sleep(2)


def outgoing():
    launch()
    sh("am start -a android.intent.action.DIAL -d tel:0199001177"); time.sleep(2); shot("dial-link")
    tap("Appeler", exact=True, wait=3); shot("dialling"); gsm("accept 0199001177"); time.sleep(3); shot("outgoing-active")
    # The emulator only ends calls it received: outgoing ones are ended as a person would.
    tap("Raccrocher", wait=2, must=False); time.sleep(6)
    sh("am start -a android.intent.action.DIAL -d tel:0899123456"); time.sleep(2); tap("Appeler", exact=True, wait=2); shot("premium-question"); tap("Annuler", must=False); back()


def variants():
    def tour(tag):
        launch(); time.sleep(1); shot(tag + "-calls")
        tap("Contacts", exact=True, must=False); tap("Papa", must=False); shot(tag + "-contact"); back()
        tap("Appels", exact=True, must=False)
    sh("cmd uimode night yes"); time.sleep(2); tour("dark"); tap("Clavier en plein écran", wait=1.5, must=False); shot("dark-keypad-full"); back()
    gsm("call 0639981240"); time.sleep(5); shot("dark-ringing"); gsm("cancel 0639981240"); time.sleep(3)
    sh("cmd uimode night no; settings put system font_scale 2.0"); time.sleep(3); tour("font200")
    gsm("call 0639981240"); time.sleep(5); shot("font200-ringing"); gsm("accept 0639981240"); time.sleep(3); shot("font200-talking"); gsm("cancel 0639981240"); time.sleep(3)
    sh("settings put system font_scale 1.0; settings put system accelerometer_rotation 0; settings put system user_rotation 1"); time.sleep(3)
    launch(); shot("landscape-calls")
    gsm("call 0639981240"); time.sleep(5); shot("landscape-ringing"); gsm("accept 0639981240"); time.sleep(3); shot("landscape-talking"); gsm("cancel 0639981240"); time.sleep(3)
    sh("settings put system user_rotation 0"); time.sleep(2)
    sh(f"cmd locale set-app-locales {PKG} --user 0 --locales ar"); time.sleep(2)
    launch(); shot("arabic-calls"); gsm("call 0639981240"); time.sleep(5); shot("arabic-ringing"); gsm("cancel 0639981240"); time.sleep(3)
    sh(f"cmd locale set-app-locales {PKG} --user 0 --locales fr-FR")
    sh("wm size 1600x2400; wm density 280"); time.sleep(4); launch(); time.sleep(1); tap("Contacts", exact=True, must=False); tap("Camille", must=False); shot("tablet"); back()
    sh("wm size 720x1280; wm density 320"); time.sleep(4); launch(); tap("Appels", exact=True, must=False); shot("small-calls")
    gsm("call 0639981240"); time.sleep(5); shot("small-ringing"); slide(must=False); shot("small-talking"); gsm("cancel 0639981240"); time.sleep(3)
    sh("wm size reset; wm density reset")


def main():
    prepare()
    for part in (onboarding, screens, incoming, outgoing, variants):
        print("==", part.__name__, flush=True)
        try:
            part()
        except Exception as e:  # keep going: later pictures still help
            problems.append(f"{part.__name__}: {e!r}")
            shot("error-" + part.__name__)
    log = adb("logcat", "-d", "-v", "time", timeout=120)
    open(f"{OUT}/logcat.txt", "w").write(log)
    crashes = re.findall(r"FATAL EXCEPTION.*?(?=\n.*?(?:I|D|W)/)", log, re.S)
    ours = [b for b in log.split("FATAL EXCEPTION")[1:] if PKG in b[:600]]
    for b in ours[:5]:
        problems.append("crash" + b[:1800])
    report = "\n\n".join(problems) or "No problem found."
    open(f"{OUT}/report.txt", "w").write(report)
    print("\n==== report ====\n" + report)
    sys.exit(1 if problems else 0)


main()
