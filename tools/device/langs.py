#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Every language of the app, one after the other: the main pages and a call, with a picture of each.

A word that belongs to the translation of another language is a fault. What stands in Latin letters in
Arabic is listed, to be read by somebody: names and brands are right there, sentences are not.

"[langues standard de es]" in the message of a commit: only the pages of the switchboard, in these languages.

Usage: langs.py <apk> <output folder> [en es de it pt ar fr]
"""
import os, re, sys, time
import xml.etree.ElementTree as ET
import run
from run import OUT, PKG, active, adb, back, gsm, launch, problems, sh, shot, tree

HERE = os.path.dirname(os.path.abspath(__file__))
ASKED = re.findall(r"\[langues ([a-z ]+)\]", os.environ.get("MESSAGE", ""))
DESK = bool(ASKED) and "standard" in ASKED[0].split()
LANGS = sys.argv[3:] or ([l for l in ASKED[0].split() if l != "standard"] if ASKED else None) or ["en", "es", "de", "it", "pt", "ar", "fr"]
ROWS = ["protection", "my_rules", "recordings", "assistant", "set_look", "widgets", "ease", "set_calls", "set_ring", "set_replies", "keypad", "network", "twins", "contacts_io", "set_backup", "shizuku", "health", "tests", "about"]


def words(lang):
    root = ET.parse(f"{HERE}/../../app/src/main/res/values{'' if lang == 'en' else '-' + lang}/strings.xml").getroot()
    return {x.get("name"): "".join(x.itertext()).replace("\\'", "'").replace('\\"', '"').replace("\\n", "\n") for x in root if x.tag == "string"}


ALL = {l: words(l) for l in ("en", "fr", "es", "de", "it", "pt", "ar")}
clean = lambda t: re.sub(r"[\u00a0\u202f\u200e\u200f\u2066-\u2069]", " ", t).strip()


def look(lang, where):
    """Reads the screen. @return its texts with their places."""
    own = {clean(v) for v in ALL[lang].values()}
    seen = []
    for n in tree():
        if n.get("package") != PKG:
            continue
        x1, y1, x2, y2 = map(int, re.findall(r"\d+", n.get("bounds")))
        for a in ("text", "content-desc"):
            t = clean(n.get(a, ""))
            if not t:
                continue
            seen.append((t, (x1 + x2) // 2, (y1 + y2) // 2))
            left[(t, (y1 + y2) // 2)] = x1
            # Contacts of this test are French.
            if t in own or len(t) < 4 or t in ("Bureau", "Papa", "Mamie"):
                continue
            for other, w in ALL.items():
                key = next((k for k, v in w.items() if clean(v) == t), None) if other != lang else None
                # The name of a language is always written in that language, and the voices have first names.
                if key:
                    foreign.setdefault((lang, t), f"{where}: « {t} » is {other} ({key})")
                    break
            else:
                if lang == "ar" and re.search(r"[A-Za-z]{4,}", t):
                    latin.setdefault(t, where)
    return seen


foreign, latin, left = {}, {}, {}


def touch(lang, key, seen, lowest=False, wait=1.5):
    want = clean(ALL[lang][key])
    hits = [(x, y) for t, x, y in seen if t == want]
    if not hits:
        return False
    x, y = max(hits, key=lambda p: p[1]) if lowest else hits[0]
    sh(f"input tap {x} {y}"); time.sleep(wait)
    return True


def row(lang, key):
    """Down the settings until this row is above the bar."""
    for _ in range(9):
        seen = look(lang, "settings")
        want = clean(ALL[lang][key])
        # A group can have the name of its first row: the row stands further in, beside its icon.
        edge = lambda t, x, y: left.get((t, y), 0) if lang != "ar" else 2 * x - 1080 - left.get((t, y), 0) + 1080
        hits = sorted(((edge(t, x, y), x, y) for t, x, y in seen if t == want and y < 2050), reverse=lang != "ar")
        hit = hits[0][1:] if hits and (len(hits) > 1 or key != "set_calls" or (hits[0][0] > 150 if lang != "ar" else hits[0][0] < 930)) else None
        if hit:
            sh(f"input tap {hit[0]} {hit[1]}"); time.sleep(1.6)
            return True
        sh("input swipe 540 1650 540 950 700"); time.sleep(0.7)
    return False


def down(lang, where, name, times):
    for i in range(times):
        sh("input swipe 540 1750 540 640 700"); time.sleep(0.9); look(lang, where); shot(f"{lang}-{name}-{i + 2}")


def desk(lang):
    """The pages of the switchboard, as on a phone where it works. Without Shizuku here: no call is taken."""
    f = f"/data/data/{PKG}/shared_prefs/settings.xml"
    if "desk_consent_seen" not in sh(f"cat {f}"):
        from xml.sax.saxutils import escape
        sh(f"am force-stop {PKG}"); time.sleep(1); t = sh(f"cat {f}")
        put = dict(assistant_alone=sh("getprop ro.build.fingerprint").strip(), assistant_path="110", desk="true", desk_consent_seen="true", desk_plans="id=1&business=DRS+Info&ring=20\nid=2&on=false")
        t = t.replace("</map>", "".join(f'    <string name="{k}">{escape(v)}</string>\n' for k, v in put.items()) + "</map>")
        open("settings.xml", "w", encoding="utf-8").write(t); adb("push", "settings.xml", "/data/local/tmp/settings.xml"); sh(f"cat /data/local/tmp/settings.xml > {f}")
    # Left first: a page that is still open stays where it was scrolled to.
    page = lambda: (launch(), back(2), launch(), sh(f"am start -n {run.MAIN} -a io.github.joynix28.dialer.OPEN --es target desk"), time.sleep(3))
    sh(f"am force-stop {PKG}; cmd locale set-app-locales {PKG} --user 0 --locales {lang}"); time.sleep(1); launch(); time.sleep(3)
    page(); look(lang, "desk"); shot(f"{lang}-desk"); down(lang, "desk", "desk", 3)
    page()
    if touch(lang, "desk_try", look(lang, "desk")):
        # Seen, not read: a screen that moves all the time is never still enough for that.
        time.sleep(9); shot(f"{lang}-desk-try"); back(); time.sleep(1)
    title = clean(ALL[lang]["desk_plan_n"].replace("%1$d", "1"))
    page(); own = [(x, y) for t, x, y in look(lang, "desk") if t == title and y < 2050]
    if not own:
        sh("input swipe 540 1750 540 1150 700"); time.sleep(1); own = [(x, y) for t, x, y in look(lang, "desk") if t == title]
    if not own:
        problems.append(f"{lang}: the reception was not found"); return
    sh(f"input tap {own[0][0]} {own[0][1]}"); time.sleep(2); look(lang, "reception"); shot(f"{lang}-plan")
    def path():
        page(); own = [(x, y) for t, x, y in look(lang, "desk") if t == title and y < 2050]
        if not own: sh("input swipe 540 1750 540 1150 700"); time.sleep(1); own = [(x, y) for t, x, y in look(lang, "desk") if t == title]
        if own: sh(f"input tap {own[0][0]} {own[0][1]}"); time.sleep(2)
    for k, slot in (("desk_who", None), ("desk_when", None), ("desk_step_welcome", "desk_slot_welcome"), ("desk_step_hold", "desk_slot_music"), ("desk_step_ring", None), ("desk_step_told", None), ("desk_step_message", "desk_slot_again")):
        path(); seen = look(lang, "reception")
        if not touch(lang, k, seen):
            sh("input swipe 540 1750 540 1000 700"); time.sleep(1)
            if not touch(lang, k, look(lang, "reception")): problems.append(f"{lang}: the step {k} was not reached"); continue
        time.sleep(1.2); seen = look(lang, k); shot(f"{lang}-{k}")
        if k == "desk_step_message": sh("input swipe 540 1750 540 640 700"); time.sleep(1); seen = look(lang, k); shot(f"{lang}-{k}-2")
        if slot and touch(lang, slot, seen, wait=2.5): look(lang, "sound"); shot(f"{lang}-{slot}"); sh("input swipe 540 1750 540 640 700"); time.sleep(1); look(lang, "sound"); shot(f"{lang}-{slot}-2")
        elif slot: problems.append(f"{lang}: the sound {slot} was not reached")
    for k in ("desk_voice_pick", "hold_page"):
        page()
        for i in range(4):
            if touch(lang, k, look(lang, "desk"), wait=3): look(lang, k); shot(f"{lang}-{k}"); sh("input swipe 540 1750 540 640 700"); time.sleep(1); look(lang, k); shot(f"{lang}-{k}-2"); break
            sh("input swipe 540 1750 540 900 700"); time.sleep(1)
        else: problems.append(f"{lang}: the page {k} was not reached")
    launch(); seen = look(lang, "settings"); touch(lang, "settings", seen, True, 0.8); touch(lang, "settings", seen, True, 0.8)
    if row(lang, "widgets"):
        for _ in range(7): sh("input swipe 540 1800 540 300 160"); time.sleep(0.4)
        time.sleep(1); look(lang, "widgets"); shot(f"{lang}-widgets-end")


def tour(lang):
    print("==", lang, flush=True)
    sh(f"am force-stop {PKG}; cmd locale set-app-locales {PKG} --user 0 --locales {lang}"); time.sleep(1)
    launch(); time.sleep(2)
    back() if not touch(lang, "tab_calls", look(lang, "start"), True) else None
    if not run.front():
        launch()
    for k in ("tab_contacts", "tab_favourites", "tab_calls", "settings"):
        if not touch(lang, k, look(lang, k), True):
            back(); launch()
            if not touch(lang, k, look(lang, k), True):
                problems.append(f"{lang}: the tab {k} was not found"); shot(f"{lang}-no-{k}"); continue
        look(lang, k); shot(f"{lang}-{k}")
    missing = []
    for k in ROWS:
        launch(); seen = look(lang, "settings")
        # Twice: to the tab, then to its top.
        touch(lang, "settings", seen, True, 0.8); touch(lang, "settings", seen, True, 0.8)
        if not row(lang, k):
            missing.append(k); continue
        look(lang, k); shot(f"{lang}-{k}")
        sh("input swipe 540 1800 540 500 500"); time.sleep(0.8); look(lang, k + ", lower"); shot(f"{lang}-{k}-2")
        if k == "set_calls":
            for _ in range(6):
                if touch(lang, "lab_title", look(lang, k)):
                    look(lang, "voice"); shot(f"{lang}-voice"); back(); break
                sh("input swipe 540 1650 540 950 700"); time.sleep(0.7)
            else:
                missing.append("lab_title")
        back()
    if missing:
        problems.append(f"{lang}: pages not reached: {', '.join(missing)}")
    launch(); sh("input keyevent 3"); time.sleep(1)
    gsm("call 0639981240"); time.sleep(6); look(lang, "ringing"); shot(f"{lang}-ringing")
    gsm("accept 0639981240"); time.sleep(3)
    launch() if not active() else None
    look(lang, "in a call"); shot(f"{lang}-call")
    gsm("cancel 0639981240"); time.sleep(4); look(lang, "after the call"); shot(f"{lang}-after")
    # Said at once: the tour may be cut short.
    print("\n".join(v for (l, _), v in foreign.items() if l == lang) or "  no word of another language", flush=True)


run.prepare()
sh(f"cmd role add-role-holder --user 0 android.app.role.DIALER {PKG}")
launch()
for _ in range(9):
    if not (run.tap("Suivant", must=False, tries=1) or run.tap("Plus tard", must=False, tries=1) or run.tap("Continuer sans Shizuku", must=False, tries=1)):
        break
run.tap("Démarrer", must=False); launch()
for l in LANGS:
    try:
        desk(l) if DESK else tour(l)
    except Exception as e:
        problems.append(f"{l}: {e!r}"); shot(f"{l}-error")
problems += sorted(foreign.values())
print("\nLatin letters in Arabic, to be read:\n" + "\n".join(f"  {w}: {t}" for t, w in latin.items()))
log = adb("logcat", "-d", "-v", "time", timeout=120)
open(f"{OUT}/logcat.txt", "w").write(log)
for b in [b for b in log.split("FATAL EXCEPTION")[1:] if PKG in b[:600]][:5]:
    problems.append("crash" + b[:1800])
text = "\n\n".join(problems) or "No problem found."
open(f"{OUT}/report.txt", "w").write(text); print("\n==== report ====\n" + text)
sys.exit(1 if problems else 0)
