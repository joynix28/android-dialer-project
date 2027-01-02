#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Drives the app on an emulator: first launch, every main screen, and real (simulated) calls.

Usage: run.py <apk> <output folder> [screens incoming outgoing variants looks dead quick]
Saves a picture of each step and the log. Fails when the app crashes or a step cannot be done.
"""
import base64, os, re, subprocess, sys, time
import xml.etree.ElementTree as ET

APK, OUT = sys.argv[1], sys.argv[2]
PKG = "io.github.joynix28.phone"
MAIN = f"{PKG}/io.github.joynix28.dialer.ui.MainActivity"
os.makedirs(OUT, exist_ok=True)
problems, step_no, BEGAN = [], 0, time.time()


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


def animations(on):
    """On while the app is used, as on a real phone: a spring that goes too far once stopped the app."""
    sh(f"settings put global animator_duration_scale {1 if on else 0}")


def tree():
    # Android only describes a screen that stands still, and a ringing one never does.
    animations(False)
    try:
        return still_tree()
    finally:
        animations(True)


def still_tree():
    for _ in range(4):
        sh("rm -f /sdcard/ui.xml; uiautomator dump /sdcard/ui.xml")
        xml = adb("exec-out", "cat", "/sdcard/ui.xml")
        # Somebody is late: Android's question stands before everything until it is answered.
        who = re.search(r'text="([^"]*) isn.t responding"', xml)
        late = who and re.search(r'text="Wait"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', xml)
        if late:
            x1, y1, x2, y2 = map(int, late.groups()); print(f"  not responding: {who.group(1)}", flush=True)
            # The machine that has just started has forty things to do at once: only later is it the app's own fault.
            if who.group(1).startswith(("Phone", "Téléphone")) and time.time() - BEGAN > 300: problems.append("the app did not respond for five seconds")
            sh(f"input tap {(x1 + x2) // 2} {(y1 + y2) // 2}"); time.sleep(4); continue
        if "<hierarchy" in xml:
            try:
                return list(ET.fromstring(xml[xml.index("<"):]).iter("node"))
            except ET.ParseError:
                pass
        time.sleep(1)
    return []


def find(label, exact=False, lowest=False):
    """Centre of the first control with this text; of the lowest one on screen when asked."""
    want = label.lower()
    hits = []
    for n in tree():
        for a in ("text", "content-desc"):
            v = re.sub(r"[\u00a0\u202f]", " ", n.get(a, "")).lower()
            if v == want or (not exact and want in v):
                x1, y1, x2, y2 = map(int, re.findall(r"\d+", n.get("bounds")))
                if x2 > x1 and y2 > y1:
                    hits.append(((x1 + x2) // 2, (y1 + y2) // 2))
    if not hits:
        return None
    return max(hits, key=lambda p: p[1]) if lowest else hits[0]


def every(label):
    """Centres of all the controls with exactly this text."""
    out = []
    for n in tree():
        if label in (n.get("text"), n.get("content-desc")):
            x1, y1, x2, y2 = map(int, re.findall(r"\d+", n.get("bounds")))
            if x2 > x1 and y2 > y1:
                out.append(((x1 + x2) // 2, (y1 + y2) // 2))
    return out


def front():
    return PKG in sh("dumpsys window | grep mCurrentFocus")


def tap(label, exact=False, wait=1.2, must=True, tries=3, lowest=False):
    for i in range(tries):
        p = find(label, exact, lowest)
        if p:
            sh(f"input tap {p[0]} {p[1]}")
            time.sleep(wait)
            return True
        # One "back" too many leaves the app: come back to it instead of failing all that follows.
        if i == 0 and not front():
            print("  the app was not in front, looking for", label, flush=True)
            launch()
        time.sleep(1)
    if must:
        problems.append(f"« {label} » not found on screen (after picture {step_no})")
        shot("missing-" + re.sub(r"\W+", "-", label)[:24])
    return False


def tab(label, wait=1.2, must=True):
    """A tab of the bottom bar. Pages can hold a row with the same name."""
    # On a busy emulator a swipe can arrive as a touch, and open the page under the finger.
    for _ in range(3):
        if find("Favoris", True, True) and find("Réglages", True, True):
            break
        back()
        if not front():
            launch()
    # A row of the page can show through the bar, lower than the tab of the same name: the neighbours tell the line.
    line = find("Favoris" if label != "Favoris" else "Contacts", True, True)
    spots = [p for p in every(label) if line and abs(p[1] - line[1]) < 12]
    if spots:
        sh(f"input tap {spots[-1][0]} {spots[-1][1]}"); time.sleep(wait)
        return True
    return tap(label, exact=True, wait=wait, must=must, lowest=True)


def reach(label, exact=True, wait=1.2, must=True, tries=10):
    """Scrolls down until this row is on screen, above the floating bar, then touches it."""
    for i in range(tries):
        p = find(label, exact)
        # The end of a page cannot be pulled any higher.
        if p and p[1] < (2060 if i < tries - 1 else 2290):
            sh(f"input tap {p[0]} {p[1]}")
            time.sleep(wait)
            return True
        sh("input swipe 540 1650 540 900 900"); time.sleep(0.8)
    if must:
        problems.append(f"« {label} » not reached by scrolling (after picture {step_no})")
        shot("missing-" + re.sub(r"\W+", "-", label)[:24])
    return False


def settings(label=None, wait=1.2, must=True):
    """The settings tab from its top, then one of its pages."""
    launch()
    for _ in range(5):
        if tab("Réglages", wait=2, must=False): break
        back()
    # Touched again, the tab goes back to its top.
    tab("Réglages", wait=2)
    return reach(label, wait=wait, must=must) if label else True


def finger(points, name=None):
    """A slow finger, with a picture taken while it is still down."""
    (x, y), *rest = points
    sh(f"input motionevent DOWN {x} {y}")
    for x, y in rest:
        sh(f"input motionevent MOVE {x} {y}")
    if name:
        shot(name)
    sh(f"input motionevent UP {x} {y}"); time.sleep(1)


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


def france():
    """A French SIM, so that prices, ranges and formats are those of France. The modem goes back to its own country now and then."""
    sh("setprop gsm.sim.operator.iso-country fr; setprop gsm.operator.iso-country fr")


def launch(action=None):
    france()
    sh(f"am start -W -n {MAIN}" if not action else action)
    time.sleep(2)


def write(**values):
    """Puts these into the settings of the app, the way it does itself. It only reads them when it starts: it is stopped meanwhile."""
    from xml.sax.saxutils import escape
    f = f"/data/data/{PKG}/shared_prefs/settings.xml"
    sh(f"am force-stop {PKG}"); time.sleep(1); t = sh(f"cat {f}")
    for k, v in values.items():
        t = re.sub(rf'\s*<string name="{k}">.*?</string>', "", t, flags=re.S).replace("</map>", f'    <string name="{k}">{escape(v)}</string>\n</map>')
    open("settings.xml", "w", encoding="utf-8").write(t); adb("push", "settings.xml", "/data/local/tmp/settings.xml")
    # Written into the same file: another one would belong to somebody else.
    sh(f"cat /data/local/tmp/settings.xml > {f}"); launch(); time.sleep(4)


def gsm(cmd):
    france()
    print("  gsm", cmd, adb("emu", "gsm", *cmd.split()).strip())


def settle():
    """No call left from the step before: one that went wrong must not spoil the next ones."""
    for n in re.findall(r"(?:from|to)\s+(\+?\d+)", adb("emu", "gsm", "list")):
        gsm("cancel " + n)
        time.sleep(1.5)


def key(k):
    """A key of the keypad, by its spoken name: "4, GHI"."""
    for n in tree():
        d = n.get("content-desc", "")
        if d == k or d.startswith(k + ","):
            x1, y1, x2, y2 = map(int, re.findall(r"\d+", n.get("bounds")))
            sh(f"input tap {(x1 + x2) // 2} {(y1 + y2) // 2}")
            time.sleep(0.2)
            return
    problems.append(f"key {k} not found (after picture {step_no})")


HERE = os.path.dirname(os.path.abspath(__file__))


def vcard():
    """A file like those written by phones, with pictures: read by the app's own import."""
    lines = []
    for first, last, number, photo in (("Inès", "Marchand", "+33639981240", "ines"), ("Papa", "", "0199004518", "papa"), ("Camille", "Berthelot", "+33639982761", "camille")):
        with open(f"{HERE}/photos/{photo}.jpg", "rb") as f:
            data = base64.b64encode(f.read()).decode()
        lines += ["BEGIN:VCARD", "VERSION:3.0", f"N:{last};{first};;;", "FN:" + f"{first} {last}".strip(), f"TEL;TYPE=CELL:{number}", "PHOTO;ENCODING=b;TYPE=JPEG:" + data[:44]]
        lines += [" " + data[i:i + 74] for i in range(44, len(data), 74)] + ["END:VCARD"]
    with open("contacts.vcf", "w", newline="") as f:
        f.write("\r\n".join(lines) + "\r\n")
    adb("push", "contacts.vcf", "/sdcard/Download/contacts.vcf")


def contact(name, number, starred=0):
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


def call_log(number, kind, minutes_ago, seconds):
    when = int((time.time() - minutes_ago * 60) * 1000)
    sh(f"content insert --uri content://call_log/calls --bind number:s:{number} --bind type:i:{kind} --bind date:l:{when} "
       f"--bind duration:i:{seconds} --bind new:i:0 --bind presentation:i:1")


def prepare():
    adb("root"); time.sleep(3); adb("wait-for-device")
    print(adb("install", "-r", "-g", APK, timeout=240))
    for k in ("window_animation_scale", "transition_animation_scale"):
        sh(f"settings put global {k} 0")
    animations(True)
    sh("settings put system screen_off_timeout 1800000; svc power stayon true; wm dismiss-keyguard")
    sh(f"cmd locale set-app-locales {PKG} --user 0 --locales fr-FR")
    sh(f"appops set {PKG} USE_FULL_SCREEN_INTENT allow; appops set {PKG} SYSTEM_ALERT_WINDOW allow")
    france()
    vcard()
    people = [("Yanis", "0639984402", 1), ("Garage du Port", "0199001177", 0), ("Lina Costa", "0639985510", 0), ("Mamie", "0199003322", 0), ("Théo Rivière", "0639986677", 0),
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


def slide(must=True, ms=420):
    b = box("Répondre")
    if not b:
        if must:
            problems.append(f"slider not found (after picture {step_no})")
        return False
    x1, y1, x2, y2 = b
    y, r = (y1 + y2) // 2, (y2 - y1) // 2
    sh(f"input swipe {x1 + r} {y} {x2 - 6} {y} {ms}")
    time.sleep(3)
    return True


def active():
    """Telecom's own opinion: is a call being talked in?"""
    return "state=ACTIVE" in sh("dumpsys telecom | grep -m4 'state=ACTIVE'")


def pick_up(number, ms=420):
    """Answers with the finger; otherwise says so and lets the network answer, for the steps that follow."""
    if slide(ms=ms) and not active():
        time.sleep(3)
    if not active():
        problems.append(f"sliding for {ms} ms did not answer (after picture {step_no})")
        shot("slide-failed")
        gsm("accept " + number)
        time.sleep(2)


def onboarding():
    launch()
    shot("welcome")
    tap("Suivant"); shot("default-app")
    sh(f"cmd role add-role-holder --user 0 android.app.role.DIALER {PKG}")
    print("dialer:", sh("cmd role get-role-holders --user 0 android.app.role.DIALER").strip())
    tap("Plus tard", must=False); shot("permissions")
    tap("Suivant", must=False); shot("system")
    tap("Suivant", must=False); shot("background")
    tap("Suivant", must=False); shot("internet"); see("Ne pas utiliser Internet"); tap("Suivant", must=False); shot("extras")
    tap("Suivant", must=False); shot("shizuku-optional"); see("Ce qu'on manque sans lui"); tap("Continuer sans Shizuku", must=False); shot("done")
    tap("Démarrer")


def import_photos():
    """More > Import and export > Import a file, through the system's file picker."""
    tap("Masquer le clavier", must=False, tries=1)
    settings("Gérer les contacts"); shot("import-export")
    reach("Importer un fichier", wait=3); shot("file-picker")
    if not tap("contacts.vcf", must=False, tries=2, wait=4):
        tap("Show roots", must=False, tries=1); tap("Downloads", must=False, tries=1, wait=2); tap("contacts.vcf", wait=4)
    shot("imported")
    n = sh("content query --uri content://com.android.contacts/contacts --projection display_name:photo_uri").count("photo_uri=content")
    print("  contacts with a photo:", n)
    if n < 3:
        problems.append(f"import: {n} photos instead of 3")
    for who in ("Inès Marchand", "Papa", "Camille Berthelot"):
        sh(f"content update --uri content://com.android.contacts/contacts --bind starred:i:1 --where \"display_name='{who}'\"")
    launch(); back(); launch()
    tab("Appels", must=False); time.sleep(1)


def screens():
    time.sleep(2); shot("calls-keypad")
    import_photos(); shot("calls-photos")
    if not find("4, "):
        tab("Appels")
        if not find("4, "):
            tap("Clavier", exact=True)
    for k in "4637":
        key(k)
    time.sleep(1); shot("t9-ines"); see("Inès Marchand")
    tap("Clavier en plein écran", wait=1.5); shot("keypad-full")
    b = find("Effacer")
    if b:
        sh(f"input swipe {b[0]} {b[1]} {b[0]} {b[1]} 900"); time.sleep(0.5)
    for k in "0639990011":
        key(k)
    shot("keypad-full-number")
    tap("Ajouter aux contacts", wait=5, must=False); shot("quick-save")
    # The first "back" only puts the letters away.
    for _ in range(2):
        if find("Plus de détails"): back(); time.sleep(2)
    # A quick pull down with the finger, as people do.
    # Android's "swipe" waits for the app after the first touch: on a slow machine the time is then up, and it lifts the
    # finger without having moved it. No real finger does that: a second, longer pull tells.
    for ms in (160, 500):
        sh(f"input swipe 540 330 540 1500 {ms}"); time.sleep(2); shot("keypad-pulled-down")
        if not find("Réduire le clavier"): break
        print(f"  pulled down in {ms} ms: not followed")
    else:
        problems.append("the full-screen keypad did not follow a pull down"); tap("Réduire le clavier", must=False, tries=1)
    for way in ("540 1290 540 1150", "540 1290 540 300", "540 220 540 420", "540 220 540 1900"):
        sh(f"input swipe {way} 200"); time.sleep(1.5)
    shot("keypad-played-with")
    if not front():
        problems.append("the app left the screen while the keypad was pulled up and down"); launch()
    tab("Appels", must=False); shot("calls-list")
    tap("Garage du Port", wait=1.5, must=False); shot("calls-actions")
    tab("Contacts"); shot("contacts"); see("Camille Berthelot")
    sh("input swipe 500 1500 500 900 250"); time.sleep(1); shot("contacts-scrolled"); sh("input swipe 500 900 500 1700 250"); time.sleep(1)
    tap("Camille Berthelot"); shot("contact"); sh("input swipe 500 1700 500 500 250"); time.sleep(1); shot("contact-scrolled"); back()
    tab("Favoris"); shot("favourites")
    # The pages and the drop follow the finger, on the list as on the bar.
    tab("Appels", must=False); sh("input swipe 900 900 200 900 260"); time.sleep(1); see("Nouveau contact"); shot("swiped-to-contacts")
    finger([(850, 900), (760, 900), (640, 900), (520, 900), (400, 900)], "sliding-pages")
    tab("Appels", must=False); p = find("Appels", True, True)
    if p: finger([(p[0], p[1]), (p[0] + 60, p[1]), (p[0] + 120, p[1]), (p[0] + 170, p[1])], "sliding-drop")
    tab("Appels", must=False)
    settings(); shot("more")
    sh("input swipe 500 1800 500 700 900"); time.sleep(1); shot("more-middle"); sh("input swipe 500 1800 500 400 900"); time.sleep(1); shot("more-bottom")
    for page, name in (("Protection", "protection"), ("Enregistrements", "recordings"), ("Assistant", "assistant")):
        if settings(page):
            shot(name)
            if name == "protection":
                sh("input swipe 500 1700 500 500 250"); time.sleep(1)
                if tap("Listes et sources", must=False): shot("sources"); back()
            if name == "assistant":
                if tap("Voir un exemple", must=False): time.sleep(9); shot("assistant-demo"); back()
            back()
    for query, page, name in (("vibration", "Vibration", "ringtones"), ("propos", "Délais proposés", "replies"), ("service", "Service", "ai"),
                              ("touches", "Taille des touches", "keypad-settings"), ("poche", "Mode poche", "call-settings"), ("dossier", "Dossier", "recorder"),
                              ("wi-fi", "Appels Wi-Fi", "network"), ("micro", "Micro", "tests"), ("batterie", "Pas de restriction de batterie", "health")):
        launch()
        tab("Réglages", wait=0.6, must=False)
        tap("Effacer", exact=True, wait=0.4, must=False, tries=1)
        tap("Rechercher un réglage", wait=0.6, must=False, tries=1)
        sh(f"input text '{query}'"); time.sleep(1)
        if name == "ringtones": shot("settings-search")
        if tap(page, exact=True, must=False, tries=1, lowest=True):
            shot(name)
            if name in ("health", "network", "look"):
                sh("input swipe 500 1700 500 500 250"); time.sleep(1); shot(name + "-bottom")
            back()
        else:
            problems.append(f"settings search: « {page} » not found with « {query} »"); shot("search-" + name)
    launch(); tap("Effacer", exact=True, must=False, tries=1); tab("Appels", must=False)


def ringing_now():
    """Android's own list of players tells whether a ringtone is really playing."""
    return [l.strip() for l in sh("dumpsys audio").splitlines() if "USAGE_NOTIFICATION_RINGTONE" in l and "state:started" in l]


def incoming():
    settle(); sh("input keyevent 3"); time.sleep(1)
    gsm("call 0639981240"); time.sleep(6); shot("ringing-photo"); see("Inès Marchand")
    r = ringing_now()
    print("  ringtone:", r[:1] or "none")
    if not r:
        problems.append("no ringtone is playing during a call")
    if tap("Message", exact=True, wait=1.5): shot("reply-sheet"); back()
    if tap("Me rappeler", exact=True, wait=1.5): shot("remind-sheet"); back()
    pick_up("0639981240", ms=150); time.sleep(1); shot("talking"); see("Raccrocher")
    tap("Haut-parleur", wait=1, must=False); shot("speaker")
    tap("Clavier", exact=True, wait=1); shot("call-keypad"); tap("Masquer le clavier", wait=1, must=False)
    sh("input keyevent 3"); time.sleep(3); shot("floating-window")
    sh("cmd statusbar expand-notifications"); time.sleep(2); shot("call-notification"); sh("cmd statusbar collapse"); time.sleep(1)
    launch(); time.sleep(1); shot("return-bar")
    tab("Contacts", must=False); tap("Papa", must=False); shot("return-bar-contact"); back()
    tap("Revenir", exact=True, must=False); time.sleep(1); shot("returned")
    tap("Raccrocher", wait=1, must=False); shot("after-call-known"); time.sleep(6)

    settle(); gsm("call 0639985510"); time.sleep(6); shot("ringing-initials"); pick_up("0639985510"); shot("talking-initials"); gsm("cancel 0639985510"); time.sleep(7)
    settle(); gsm("call 0639986677"); time.sleep(6); tap("Message", exact=True, wait=1.5, must=False); tap("Je suis en réunion.", wait=4); shot("reply-chosen"); sh("input keyevent 3"); time.sleep(4)
    settle(); gsm("call 0639987788"); time.sleep(6); tap("Me rappeler", exact=True, wait=1.5, must=False); tap("10 min", wait=2); shot("remind-chosen"); time.sleep(4)
    settle(); gsm("call 0639993311"); time.sleep(6); shot("ringing-unknown"); pick_up("0639993311", ms=800); time.sleep(1); gsm("cancel 0639993311"); time.sleep(2); shot("after-call-unknown"); time.sleep(6)
    settle(); gsm("call 0899123456"); time.sleep(6); shot("ringing-warned"); gsm("cancel 0899123456"); time.sleep(4)
    settle(); gsm("call 0948217603"); time.sleep(6); shot("spam-silenced")
    if ringing_now():
        problems.append("the phone rings for an unwanted call")
    gsm("cancel 0948217603"); time.sleep(3)
    sh("cmd statusbar expand-notifications"); time.sleep(2); shot("notifications"); sh("cmd statusbar collapse")

    # A phone locked with a code: the call wakes it, shows above the lock, and can be answered there.
    settle(); print("  lock:", sh("locksettings set-pin 1234").strip())
    sh("svc power stayon false; input keyevent 223"); time.sleep(4)
    gsm("call 0639990000"); time.sleep(7)
    if "mWakefulness=Awake" not in sh("dumpsys power | grep mWakefulness="):
        problems.append("the screen stays off during a call")
    shot("ringing-locked")
    pick_up("0639990000"); shot("talking-locked")
    print(sh("dumpsys window | grep -E 'mCurrentFocus|mFocusedApp|isKeyguardShowing|mOccluded'"))
    gsm("cancel 0639990000"); time.sleep(2); shot("after-call-card"); time.sleep(1)
    sh("input keyevent 224; locksettings clear --old 1234; svc power stayon true; wm dismiss-keyguard"); time.sleep(1); back(); time.sleep(2)


def outgoing():
    settle(); launch()
    sh("am start -a android.intent.action.DIAL -d tel:0199001177"); time.sleep(2); shot("dial-link")
    tap("Appeler", exact=True, wait=3); shot("dialling"); gsm("accept 0199001177"); time.sleep(3); shot("outgoing-active")
    # The emulator only ends calls it received: outgoing ones are ended as a person would.
    if not tap("Raccrocher", wait=2, must=False):
        gsm("cancel 0199001177")
    time.sleep(6)
    sh("am start -a android.intent.action.DIAL -d tel:0899123456"); time.sleep(2); tap("Appeler", exact=True, wait=2); shot("premium-question"); tap("Annuler", must=False); back()


def icons():
    """The icon of the app: another logo in another colour, then one of the user's own beside it."""
    def page():
        settings("Personnaliser"); time.sleep(1)
        for _ in range(4):
            p = find("Icône", True)
            if p: break
            sh("input swipe 900 985 300 985 300"); time.sleep(0.8)
        if not p:
            problems.append("personalisation: « Icône » not found"); return False
        sh(f"input tap {p[0]} {p[1]}"); time.sleep(1.5); return True

    def starts():
        return sh(f"cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.LAUNCHER {PKG}").strip().split("\n")[-1]

    def drawer(name):
        sh("input keyevent 3"); time.sleep(2); sh("input swipe 540 1700 540 400 250"); time.sleep(3); shot(name); sh("input keyevent 3"); time.sleep(1)

    if not page(): return
    shot("icon-page"); tap("Combiné", exact=True); tap("Bleu", exact=True); shot("icon-blue"); tap("Utiliser cette icône", exact=True, wait=4); shot("icon-used"); print("  starts:", starts())
    if "IconHandsetBlue" not in starts():
        problems.append("the icon chosen is not the one that opens the app: " + starts())
    drawer("icon-drawer")
    if not page(): return
    tap("Atelier d'icônes", wait=3); shot("studio-ideas"); tap("fusée", must=False, tries=1); tap("rocket", exact=True, must=False, tries=1, wait=2); shot("studio-rocket")
    tap("Symboles", exact=True, wait=3); shot("studio-symbols"); tap("Chat, étoile", wait=1.5); sh("input text etoile"); time.sleep(2); shot("studio-search")
    tap("star", exact=True, wait=1.5); sh("input keyevent 4"); time.sleep(1); shot("studio-star")
    tap("Emoji", exact=True, wait=2); shot("studio-emoji"); tap("🦊", exact=True, wait=2); shot("studio-fox")
    tap("Couleurs", exact=True, wait=2); shot("studio-colours"); reach("Couleur du haut", wait=2); shot("studio-colour"); tap("Enregistrer", exact=True, wait=1.5)
    reach("Rayures", wait=1.5); shot("studio-stripes"); sh("input swipe 540 1700 540 500 400"); time.sleep(1); shot("studio-end")
    tap("Ajouter à l'écran d'accueil", exact=True, wait=4); shot("icon-question")
    tap("Add to home screen", must=False, tries=2, wait=3) or tap("Ajouter automatiquement", must=False, tries=1, wait=3); sh("input keyevent 3"); time.sleep(3); shot("icon-home")
    n = len(re.findall(r"id=own_icon", sh("dumpsys shortcut"))); print("  pinned:", n)
    if not n: problems.append("the icon of one's own was not placed")
    launch(); page(); tap("Atelier d'icônes", wait=3); tap("Au hasard", must=False, wait=2); shot("studio-random"); tap("Ajouter à l'écran d'accueil", exact=True, wait=3); shot("studio-changed"); sh("input keyevent 3"); time.sleep(3); shot("icon-home-2")


def update():
    """An older version, built from the same code, finds the published one, fetches it and puts it in its own place, with everything it held."""
    old = os.path.join(os.path.dirname(APK), "telephone-old.apk")
    if not os.path.exists(old):
        problems.append("no older version to start from"); return
    print(adb("uninstall", PKG).strip(), adb("push", old, "/data/local/tmp/old.apk").strip()[-60:]); print(" ", sh("pm install -r -g /data/local/tmp/old.apk", timeout=240).strip())
    version = lambda: re.search(r"versionName=(\S+)", sh(f"dumpsys package {PKG}"))[1]
    print("  before:", version()); sh(f"cmd locale set-app-locales {PKG} --user 0 --locales fr-FR; cmd role add-role-holder --user 0 android.app.role.DIALER {PKG}; logcat -c")
    launch()
    for _ in range(8):
        if not (tap("Suivant", must=False, tries=1) or tap("Plus tard", must=False, tries=1) or tap("Continuer sans Shizuku", must=False, tries=1)):
            break
    tap("Démarrer", must=False)
    settings("Mises à jour", wait=6); shot("update-page"); see("est disponible")
    tap("Autoriser les mises à jour", wait=3, must=False); shot("update-allow"); sh(f"appops set {PKG} REQUEST_INSTALL_PACKAGES allow"); launch()
    settings("Mises à jour", wait=3); reach("Chaque jour", wait=2); shot("update-mode"); tap("Installer toute seule", exact=True, wait=2, must=False); shot("update-mode-2")
    kept = sh(f"cat /data/data/{PKG}/shared_prefs/*.xml | sort | md5sum; ls /data/data/{PKG}/shared_prefs /data/data/{PKG}/files /data/data/{PKG}/databases"); print("  holds:", kept.replace("\n", " ")[:600])
    chosen = sh(f"grep -rh update_mode /data/data/{PKG}/shared_prefs/").strip(); print("  chosen:", chosen[-120:])
    settings("Mises à jour", wait=3); tap("Mettre à jour (", wait=3); shot("update-fetching")
    was = version(); now = was
    for i in range(80):
        time.sleep(2); now = version()
        if now != was: break
        if i in (6, 20, 40): shot("update-wait")
        tap("Update", exact=True, must=False, tries=1, wait=1) if not front() else None
    print("  after:", now); time.sleep(6); shot("update-after")
    print("  journal:", " | ".join(l for l in sh(f"cat /data/data/{PKG}/files/journal.txt").splitlines() if "update" in l)[-600:])
    if now == was: problems.append("still " + was)
    again = sh(f"grep -rh update_mode /data/data/{PKG}/shared_prefs/").strip()
    if chosen != again or not chosen: problems.append(f"the settings changed: {chosen!r} then {again!r}")
    sh("cmd statusbar expand-notifications"); time.sleep(2); shot("update-notice"); sh("cmd statusbar collapse"); launch(); shot("update-opened")


def offline():
    """"Do not use the internet": counted by the firewall of the phone, packet by packet, while everything that could use it is tried."""
    uid = re.search(r"(?:userId|appId)=(\d+)", sh(f"dumpsys package {PKG}"))[1]
    for t in ("iptables", "ip6tables"):
        sh(f"{t} -w -I OUTPUT 1 ! -o lo -m owner --uid-owner {uid}")

    def packets():
        return sum(int(l.split()[0]) for t in ("iptables", "ip6tables") for l in sh(f"{t} -w -L OUTPUT -v -n -x").splitlines()[2:] if l.split() and l.split()[2:3] != ["LOG"] and uid in l and l.split()[0].isdigit())

    def told(name):
        ok = see("Impossible sans Internet"); shot(name); tap("Rester sans Internet", exact=True, wait=1.5, must=False); return ok

    # First with the internet: the count has to move, or it proves nothing.
    a = packets(); settings("Mises à jour", wait=8); tap("Vérifier maintenant", must=False, tries=1, wait=5); b = packets(); print("  packets with the internet:", a, ">", b)
    if b <= a: problems.append("the counter does not see the app talk")
    settings("Ne pas utiliser Internet", wait=2); shot("net-ask"); see("les résumés d'appels par IA"); tap("Me passer d'Internet", exact=True, wait=4); shot("net-off")
    see("Rien n'est envoyé, rien n'est reçu"); time.sleep(3); start = packets()
    # Whatever still leaves is written down with its kind.
    for t in ("iptables", "ip6tables"): sh(f"{t} -w -I OUTPUT 1 ! -o lo -m owner --uid-owner {uid} -j LOG --log-prefix NETLEFT --log-tcp-options")
    settings("Mises à jour", wait=4); shot("net-updates"); see("Réutiliser Internet"); reach("Chaque jour", wait=1.5); tap("Chercher et me prévenir", exact=True, wait=1.5); told("net-updates-told")
    launch(); settings(); shot("net-menu"); reach("Activer : Résumé par IA", exact=False, wait=2, must=False); shot("net-ai-tile"); tap("Rester sans Internet", exact=True, must=False, tries=1)
    settings(); reach("Résumé par IA", wait=3, must=False) or reach("IA", wait=3, must=False); shot("net-ai"); launch()
    settings(); tap("Protection", exact=True, wait=2); shot("net-protection"); reach("Listes et sources", wait=2); shot("net-lists"); see("Réutiliser Internet"); tap("Mettre à jour", exact=True, wait=1.5); told("net-lists-told")
    print("  daily job:", sh(f"cmd jobscheduler run -f {PKG} 7301").strip()); time.sleep(12)
    # Started again from nothing: what runs by itself at the start stays quiet too.
    sh(f"am force-stop {PKG}"); time.sleep(2); launch(); time.sleep(14); launch(); time.sleep(6)
    end = packets(); print("  packets without:", start, ">", end)
    print("  what they were:", sh("dmesg | grep NETLEFT | tail -5").strip())
    if end != start: problems.append(f"{end - start} packets left the app without the internet")
    settings("Mises à jour", wait=3); tap("Réutiliser Internet", exact=True, wait=9); shot("net-back"); see("dernière version"); print("  packets again:", end, ">", packets())
    if packets() <= end: problems.append("the internet did not come back")


def looks():
    """Every part of the personalisation page, two whole styles, and the widgets."""
    if not settings("Personnaliser"):
        return
    first = find("Styles", True); line = first[1] if first else 1200
    for part in ("Styles", "Écran d'appel", "Couleurs", "Verre et barre", "Texte", "Listes", "Clavier", "Icône"):
        p = find(part, True)
        if not p:
            sh(f"input swipe 900 {line} 300 {line} 300"); time.sleep(0.8); p = find(part, True)
        if not p:
            problems.append(f"personalisation: « {part} » not found"); continue
        sh(f"input tap {p[0]} {p[1]}"); time.sleep(1.3); shot("style-" + re.sub(r"\W+", "-", part))
        if part in ("Couleurs", "Clavier", "Écran d'appel", "Listes"):
            sh("input swipe 540 1900 540 1100 250"); time.sleep(0.8); shot("style-" + re.sub(r"\W+", "-", part) + "-2")
    for style in ("Bonbon", "Papier", "Nuit", "Océan"):
        settings("Personnaliser"); tap("Styles", exact=True, must=False)
        if tap(style, exact=True, wait=2, must=False) or reach(style, must=False):
            shot("look-" + style); launch(); tab("Appels", must=False); shot("look-" + style + "-calls")
            if style in ("Bonbon", "Nuit"):
                tap("Clavier", exact=True, must=False, lowest=True); shot("look-" + style + "-keypad")
                back(); settle(); gsm("call 0639981240"); time.sleep(5); shot("look-" + style + "-ringing"); gsm("cancel 0639981240"); time.sleep(3)
        else:
            problems.append(f"style « {style} » not found")
    # Each arrangement of the call screen, in the studio and with a real call.
    for n, (layout, keys, panel) in enumerate((("Portrait", "Carré doux", "Verre sombre"), ("Bandeau", "Ovale", "Seuls"), ("Carte", "Ronde", "Sur du verre"), ("Nom", "Ronde", "Sur du verre"))):
        settings("Personnaliser"); tap("Écran d'appel", exact=True, wait=1.3, must=False)
        if not reach(layout, wait=1, must=False): problems.append(f"call screen: « {layout} » not found"); continue
        reach(panel, wait=1, must=False); reach(keys, wait=1, must=False); shot(f"call-{layout}-studio")
        if n == 0:
            tap("Voir en grand", exact=True, wait=2, must=False); shot("sample-full"); tap("Voir l'autre écran", exact=True, wait=2, must=False); shot("sample-other"); back()
        gsm("call 0639981240"); time.sleep(5); shot(f"call-{layout}-ringing"); sh("input keyevent 5"); time.sleep(4); shot(f"call-{layout}-talking"); gsm("cancel 0639981240"); time.sleep(3); launch()
    new_shapes(); new_styles("Jardin", "Été")
    if settings("Widgets"):
        shot("widgets")
        for i in range(11):
            sh("input swipe 540 1800 540 700 300"); time.sleep(1.2); shot(f"widgets-{i + 2}")


def quick():
    """What must hold before anybody installs a version, in five minutes: it opens, rings, is answered, shows its pages. With the looks of the day."""
    time.sleep(2); shot("quick-calls")
    settle(); gsm("call 0639981240"); time.sleep(5); shot("quick-ringing"); pick_up("0639981240"); shot("quick-talking"); gsm("cancel 0639981240"); time.sleep(4); launch()
    for t in ("Contacts", "Favoris", "Réglages"): tab(t, must=False); shot("quick-" + t)
    tab("Contacts", must=False)
    if tap("Rechercher un contact", must=False, tries=1): sh("input text zzqx"); time.sleep(1.5); shot("quick-nobody"); back(2); launch()
    tab("Appels", must=False)
    if not find("5, "): tap("Clavier", exact=True, must=False, lowest=True)
    p = find("5, ")
    if p:
        # Under the finger, then the moment it is let go.
        sh(f"input motionevent DOWN {p[0]} {p[1]}"); time.sleep(0.5); shot("quick-key-held"); sh(f"input motionevent UP {p[0]} {p[1]}"); time.sleep(0.6); shot("quick-key-left")
    else: problems.append("no key to hold")
    back(); new_shapes(); new_styles("Jardin", "Été")
    sh("cmd uimode night yes"); time.sleep(2); launch(); tab("Appels", must=False); shot("quick-dark"); gsm("call 0639981240"); time.sleep(5); shot("quick-dark-ringing"); gsm("cancel 0639981240"); time.sleep(3); sh("cmd uimode night no")
    if not front(): launch()
    if not front(): problems.append("the app does not come back in front")


def part(name):
    """One of the parts of the personalisation page: their row goes on beyond the screen."""
    line = (find("Styles", True) or (0, 1200))[1]
    for _ in range(3):
        p = find(name, True)
        if p and p[0] < 1000: sh(f"input tap {p[0]} {p[1]}"); time.sleep(1.3); return True
        sh(f"input swipe 900 {line} 300 {line} 300"); time.sleep(0.8)
    return False


def new_shapes():
    """The shapes of the pictures that are not on screen at first: their row is pulled aside."""
    for name in ("Trèfle", "Soleil", "Feuille", "Bulle"):
        settings("Personnaliser"); part("Listes")
        p = find("Hexagone", True)
        for _ in range(3):
            if not p or find(name, True): break
            sh(f"input swipe 900 {p[1] - 70} 250 {p[1] - 70} 400"); time.sleep(1)
        if not tap(name, exact=True, wait=1.5, must=False): problems.append(f"shape « {name} » not found"); continue
        shot("shape-" + name); launch(); tab("Contacts", must=False); shot("shape-" + name + "-contacts")


def new_styles(*names):
    for style in names:
        settings("Personnaliser"); tap("Styles", exact=True, must=False)
        if not reach(style, wait=2, must=False): problems.append(f"style « {style} » not found"); continue
        shot("look-" + style); launch(); tab("Appels", must=False); shot("look-" + style + "-calls")
    settings("Personnaliser"); tap("Styles", exact=True, must=False); tap("Fraîcheur", exact=True, wait=1.5, must=False)


def light():
    """The three amounts of things on screen, the user's own styles, and the way back."""
    settings("Personnaliser"); tap("Styles", exact=True, must=False); shot("level-full")
    for name, tag in (("Équilibré", "calm"), ("Épuré", "light")):
        settings("Personnaliser"); tap("Styles", exact=True, must=False)
        if not tap(name, exact=True, wait=2): continue
        shot(f"level-{tag}"); launch(); tab("Appels", must=False); shot(f"level-{tag}-calls")
        tab("Contacts", must=False); shot(f"level-{tag}-contacts"); tab("Favoris", must=False); shot(f"level-{tag}-favourites")
        settings(); shot(f"level-{tag}-settings"); reach("Appels", exact=True, must=False, tries=4); shot(f"level-{tag}-settings-open")
        launch(); tab("Appels", must=False); tap("Clavier", exact=True, must=False, lowest=True); shot(f"level-{tag}-keypad"); back()
        if tag == "light":
            tab("Appels", must=False); tap("Filtrer les appels", exact=False, must=False); shot("level-light-filter"); back()
            settle(); gsm("call 0639981247"); time.sleep(5); shot("level-light-ringing"); slide(must=False)
            if not active(): gsm("accept 0639981247")
            time.sleep(3); shot("level-light-call"); gsm("cancel 0639981247"); time.sleep(4)
    # A look of one's own: kept, then taken again.
    settings("Personnaliser"); tap("Styles", exact=True, must=False); reach("Garder ce style", wait=2); sh("input text Essai"); time.sleep(1); tap("Enregistrer", exact=True, wait=2); shot("style-kept"); see("Essai")
    settings("Personnaliser"); tap("Styles", exact=True, must=False); tap("Complet", exact=True, wait=2); launch(); tab("Appels", must=False); shot("level-back-calls")
    settings("Personnaliser"); tap("Styles", exact=True, must=False); reach("Revenir au style du premier jour", wait=1.5); shot("style-reset"); tap("Revenir", exact=True, wait=2); shot("style-first")


def ease():
    """The glass under the finger, contacts held and chosen, twins, Shizuku, larger display."""
    launch(); tab("Appels", must=False)
    names = {n: find(n, True, True) for n in ("Appels", "Contacts", "Favoris", "Réglages")}
    if all(names.values()):
        y = names["Appels"][1]
        a, b, r = names["Appels"][0], names["Contacts"][0], names["Réglages"][0]
        # Held, not lifted: whatever is on these pictures happened under the finger.
        sh(f"input motionevent DOWN {b} {y}"); time.sleep(1.5); shot("bar-held")
        sh(f"input motionevent MOVE {(a + b) // 2} {y}"); time.sleep(1.5); shot("bar-between")
        sh(f"input motionevent MOVE {r} {y}"); time.sleep(2); shot("bar-far")
        sh(f"input motionevent UP {r} {y}"); time.sleep(2); see("Rechercher un réglage"); shot("bar-left")
        # Touching the tab one is already on still opens and closes the keypad.
        tab("Appels", must=False, wait=5); up = bool(find("1, Messagerie")); shot("again-1"); tab("Appels", must=False, wait=4); shot("again-2")
        if bool(find("1, Messagerie")) == up:
            problems.append("touching Appels again no longer moves the keypad")
    # Two entries, one number, two ways to write the name: proposed, joined, taken back, told apart.
    contact("Ada Martin", "0639984477"); contact("Ada", "+33639984477"); contact("Maison Martin", "0199009911"); contact("Paul Martin", "0199009911")
    time.sleep(3); tab("Contacts", must=False, wait=4); shot("twins-list")
    tap("Ada Martin", must=False) or tap("ADA MARTIN", must=False); reach("Enregistré dans", must=False); shot("origins"); see("Téléphone"); back()
    p = find("Élodie Nowak")
    if p:
        sh(f"input swipe {p[0]} {p[1]} {p[0]} {p[1]} 900"); time.sleep(2); shot("selected"); see("1 sélectionné")
        tap("Plus d'options", exact=True, must=False); shot("selected-menu"); see("Modifier"); back(); time.sleep(1)
        tap("Bureau", exact=True, must=False); see("2 sélectionnés"); tap("Plus d'options", exact=True, must=False); see("Fusionner"); shot("selected-two"); back(2)
    else:
        problems.append("Élodie Nowak is not in the list")
    settings("Contacts en double"); time.sleep(2); shot("twins-page"); see("Même numéro"); see("Même numéro, noms différents")
    def people(name): return sh("content query --uri content://com.android.contacts/contacts --projection display_name").count("display_name=" + name)
    both = people("Ada")
    tap("Fusionner", exact=True, wait=3.5); shot("twins-joined"); one = people("Ada")
    tap("Annuler", exact=True, must=False, wait=4); shot("twins-undone"); again = people("Ada")
    print("  Ada:", both, "entries, joined", one, "undone", again)
    if (both, one, again) != (2, 1, 2):
        problems.append(f"joining and undoing: {both}, {one}, {again} instead of 2, 1, 2")
    tap("Pas la même personne", exact=True, must=False, wait=3); shot("twins-apart")
    if find("Même numéro", True):
        problems.append("two people told apart are still proposed")
    # The low back button: there, then out of the way while reading, and it does go back.
    settings("Personnaliser", must=False); shot("back-low")
    n = len(every("Retour"))
    print("  back buttons:", n)
    if n < 2:
        problems.append("the back button within reach is not there")
    sh("input swipe 540 1700 540 900 300"); time.sleep(1); shot("back-reading")
    sh("input swipe 540 1000 540 1300 300"); time.sleep(1); tap("Retour", exact=True, must=False, wait=2, lowest=True); shot("back-done")
    settings("Accessibilité"); shot("ease-page")
    if tap("Affichage simple", exact=True, wait=2.5, must=False):
        shot("ease-on"); launch(); tab("Appels", must=False); shot("ease-calls"); gsm("call 0639981240"); time.sleep(5); shot("ease-ringing"); gsm("cancel 0639981240"); time.sleep(3)
        settings("Accessibilité"); tap("Affichage simple", exact=True, wait=2, must=False)
    settings("Liaison avancée"); time.sleep(2); shot("shizuku-page")
    sh(f"am start -n {PKG}/io.github.joynix28.dialer.ui.ShizukuCheckActivity"); time.sleep(3); shot("shizuku-touch"); print("  in front after the touch:", sh("dumpsys window | grep mCurrentFocus").strip()[-120:]); sh("input keyevent 3")
    launch(); tab("Favoris", must=False); shot("favourites-often")
    # A real keyboard writes the number, from any tab.
    sh("input keyevent 7 13 10 16"); time.sleep(1.5); shot("typed-by-keyboard")


def dead():
    """Refuses a call without a ring, says so, and stops when asked."""
    settle()
    if not settings("Mode hors ligne"):
        return
    shot("dead-off"); tap("Mode hors ligne", exact=True, wait=1.5, lowest=True, must=False)
    on = "dead_mode\">true" in sh(f"cat /data/data/{PKG}/shared_prefs/settings.xml")
    if not on:
        p = box("Mode hors ligne"); print("  dead mode is still off", p); tap("Jusqu'à l'arrêt", exact=True, wait=1.5)
    shot("dead-on")
    tap("Envoyer un SMS", exact=True, must=False); sh("input swipe 540 1700 540 900 250"); time.sleep(1); shot("dead-message")
    launch(); tab("Appels", must=False); shot("dead-banner")
    sh("input keyevent 3"); time.sleep(1)
    gsm("call 0639985511"); time.sleep(3)
    if ringing_now():
        problems.append("dead mode: the phone rings")
    # Refused at once, but the modem of a busy emulator takes its time to let go.
    for _ in range(7):
        if "RINGING" not in sh("dumpsys telecom | grep -m3 'state=RINGING'"): break
        time.sleep(1)
    else: problems.append("dead mode: the call was not refused")
    shot("dead-call"); gsm("cancel 0639985511"); time.sleep(2)
    sh("cmd statusbar expand-notifications"); time.sleep(2); shot("dead-notification")
    sh("cmd statusbar collapse"); time.sleep(1)
    launch(); tab("Appels", must=False); tap("Désactiver", exact=True, wait=2); shot("dead-stopped"); sh("input keyevent 3"); time.sleep(1)
    gsm("call 0639985512"); time.sleep(6)
    if "RINGING" not in sh("dumpsys telecom | grep -m3 'state=RINGING'"):
        problems.append("after dead mode: a call no longer rings")
    shot("dead-over"); gsm("cancel 0639985512"); time.sleep(3)


def variants():
    settle()

    def tour(tag):
        launch(); time.sleep(1); shot(tag + "-calls")
        tab("Contacts", must=False); tap("Papa", must=False); shot(tag + "-contact"); back()
        tab("Appels", must=False)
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
    sh("wm size 1600x2400; wm density 280"); time.sleep(4); launch(); time.sleep(1); tab("Contacts", must=False); tap("Camille", must=False); shot("tablet"); back()
    sh("wm size 720x1280; wm density 320"); time.sleep(4); launch(); tab("Appels", must=False); shot("small-calls")
    gsm("call 0639981240"); time.sleep(6); shot("small-ringing"); pick_up("0639981240"); shot("small-talking"); gsm("cancel 0639981240"); time.sleep(3)
    sh("wm size reset; wm density reset"); time.sleep(3)
    # Last of all: once a call was on hold, the emulator's modem mixes up the next ones.
    settle(); gsm("call 0639981240"); time.sleep(6); slide(must=False); tap("Attente", exact=True, wait=2, must=False); shot("on-hold"); gsm("cancel 0639981240"); time.sleep(3)


def main():
    prepare()
    wanted = sys.argv[3:] or ["screens", "incoming", "outgoing", "variants"]
    for part in [onboarding] + [globals()[w] for w in wanted]:
        print("==", part.__name__, flush=True)
        try:
            part()
        except Exception as e:  # keep going: later pictures still help
            problems.append(f"{part.__name__}: {e!r}")
            shot("error-" + part.__name__)
    open(f"{OUT}/gfxinfo.txt", "w").write(sh(f"dumpsys gfxinfo {PKG}"))
    log = adb("logcat", "-d", "-v", "time", timeout=120)
    open(f"{OUT}/logcat.txt", "w").write(log)
    ours = [b for b in log.split("FATAL EXCEPTION")[1:] if PKG in b[:600]]
    for b in ours[:5]:
        problems.append("crash" + b[:1800])
    for l in [l for l in log.splitlines() if f"ANR in {PKG}" in l][:3]:
        problems.append(l)
    report = "\n\n".join(problems) or "No problem found."
    open(f"{OUT}/report.txt", "w").write(report)
    print("\n==== report ====\n" + report)
    sys.exit(1 if problems else 0)


if __name__ == "__main__":
    main()
