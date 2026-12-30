#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""The pictures of the READMEs and of the store page, in French and in English: real screens, invented people.

Asked for with "[images]" in the message of a commit. tools/pictures/readme.py then puts them together.

Usage: pictures.py <apk> <output folder> [fr en]
"""
import json, os, sys, time
import xml.etree.ElementTree as ET
import run
from run import MAIN, OUT, PKG, active, adb, back, find, gsm, launch, problems, reach, settle, sh, shot, slide, tab, tap, write

HERE = os.path.dirname(os.path.abspath(__file__))
LANGS = sys.argv[3:] or ["fr", "en"]
SUMMARY = {
    "fr": {"title": "Dîner chez Inès samedi", "summary": "Inès invite tout le monde samedi à 20 h pour l'anniversaire de Camille. C'est une surprise : ne rien lui dire.",
           "points": ["Samedi à 20 h, chez Inès", "Camille n'est pas au courant", "Papa vient en train, arrivée à 18 h 12"], "actions": ["Apporter le dessert", "Aller chercher Papa à la gare"],
           "dates": [{"text": "Dîner samedi à 20 h", "start": "2027-01-09T20:00"}], "importance": 1,
           "transcript": [{"who": "other", "text": "Samedi à 20 h, ça te va ? C'est pour Camille."}, {"who": "me", "text": "Parfait, j'apporte le dessert."}]},
    "en": {"title": "Dinner at Inès's on Saturday", "summary": "Inès invites everybody on Saturday at 8 pm for Camille's birthday. It is a surprise: not a word to her.",
           "points": ["Saturday at 8 pm, at Inès's", "Camille does not know", "Dad comes by train, at 6:12 pm"], "actions": ["Bring the dessert", "Fetch Dad at the station"],
           "dates": [{"text": "Dinner on Saturday at 8 pm", "start": "2027-01-09T20:00"}], "importance": 1,
           "transcript": [{"who": "other", "text": "Saturday at 8, does it suit you? It is for Camille."}, {"who": "me", "text": "Perfect, I will bring the dessert."}]},
}


def words(lang):
    root = ET.parse(f"{HERE}/../../app/src/main/res/values{'' if lang == 'en' else '-' + lang}/strings.xml").getroot()
    return {x.get("name"): "".join(x.itertext()).replace("\\'", "'").replace('\\"', '"') for x in root if x.tag == "string"}


def calm_bar():
    """The same quiet status bar on every picture."""
    sh("settings put global sysui_demo_allowed 1")
    for c in ("enter", "clock -e hhmm 0930", "battery -e level 100 -e plugged false", "network -e wifi show -e level 4", "network -e mobile show -e datatype none -e level 4", "notifications -e visible false"):
        sh(f"am broadcast -a com.android.systemui.demo -e command {c}")


def open_(target, extra="", wait=3):
    # From nothing: what is still on its way to an app that starts slowly would close the page just opened.
    sh(f"am force-stop {PKG}"); time.sleep(1); sh(f"am start -W -n {MAIN} -a io.github.joynix28.dialer.OPEN --es target {target} {extra}"); time.sleep(wait + 2)


def tour(lang):
    w = words(lang); keep = lambda name: shot(f"{lang}-{name}")
    sh(f"am force-stop {PKG}; cmd locale set-app-locales {PKG} --user 0 --locales {lang}")
    base = dict(theme="LIGHT", level="RICH", accent="GREEN", backdrop="AURORA", glass_level="MEDIUM", keypad_open="false", app_calls="ALL", record_consent_seen="true", glass_hint_seen="true")
    def page(*path):
        """Down the settings, by the names of the rows."""
        launch(); back(2); launch()
        for _ in range(2): p = find(w["settings"], True, True); sh(f"input tap {p[0]} {p[1]}") if p else None; time.sleep(1)
        for k in path: reach(w[k], wait=2)
    def bar(k): p = find(w[k], True, True); sh(f"input tap {p[0]} {p[1]}") if p else problems.append(f"{lang}: no tab {k}"); time.sleep(1.5)

    write(**base); calm_bar()
    bar("tab_calls"); keep("calls"); bar("tab_contacts"); keep("contacts"); bar("tab_favourites"); keep("favourites"); bar("settings"); keep("settings")
    open_("keypad"); [sh(f"input tap {p[0]} {p[1]}") or time.sleep(0.3) for p in [find(d, True, True) for d in "4637"] if p]; time.sleep(1.5); keep("keypad"); sh(f"am force-stop {PKG}")
    row = SUMMARY[lang]; now = int(time.time() * 1000) - 25 * 60_000; q = lambda t: "'" + t.replace("'", "''") + "'"
    sql = f"insert or replace into summaries(call_id,number,name,started,duration,title,text,json,assistant) values('pic','+33639981240','Inès Marchand',{now},184000,{q(row['title'])},{q(row['summary'])},{q(json.dumps(row, ensure_ascii=False))},0);"
    open("s.sql", "w", encoding="utf-8").write(sql); adb("push", "s.sql", "/data/local/tmp/s.sql"); print(sh(f"sqlite3 /data/data/{PKG}/databases/joynix-phone.db < /data/local/tmp/s.sql"))
    open_("summary", "--es number pic"); keep("summary")
    for t in ("link", "apps", "protection", "dead", "shizuku", "ai", "recording"): open_(t); keep(t)
    page("set_look"); keep("look"); tap(w["colours"], exact=True, must=False); keep("look-colours"); tap(w["st_lists"], exact=True, must=False); keep("look-lists")
    page("widgets"); keep("widgets"); sh("input swipe 540 1800 540 500 500"); time.sleep(1); keep("widgets-2")
    page("set_backup"); reach(w["copy_title"], wait=2); keep("copies")
    open_("ai"); reach(w["ear_title"], wait=2); keep("ear")
    # Calls, on the screen the user sees most.
    settle(); launch(); back(2); calm_bar(); gsm("call +33639981240"); time.sleep(5); keep("ringing"); slide(must=False)
    if not active(): gsm("accept +33639981240")
    time.sleep(4); keep("call"); gsm("cancel +33639981240"); time.sleep(4); settle()
    # Other looks.
    light = dict(level="LIGHT", cards="BARE", icon_ink="ACCENT", row_style="LIGHT", filter_style="BUTTON", menu_short="true", bar_shape="PILL", bar_labels="NEVER", call_panel="BARE", backdrop_force="45", key_shape="NONE")
    write(**{**base, **light}); calm_bar(); bar("tab_calls"); keep("light-calls"); bar("settings"); keep("light-settings"); bar("tab_contacts"); keep("light-contacts")
    full = dict(level="RICH", cards="FILLED", icon_ink="COLOUR", row_style="FULL", filter_style="WORDS", menu_short="false", bar_shape="WIDE", bar_labels="ALWAYS", call_panel="GLASS", backdrop_force="100", key_shape="PILL")
    for name, look in (("night", dict(theme="DARK", accent="GREEN", backdrop="AURORA")), ("ocean", dict(accent="SKY", backdrop="MESH", avatar_shape="SQUIRCLE")), ("candy", dict(accent="PINK", backdrop="AURORA", avatar_shape="FLOWER", corners="ROUND")), ("dusk", dict(theme="DARK", accent="VIOLET", backdrop="MESH", pure_black="true"))):
        write(**{**base, **full, "avatar_shape": "CIRCLE", "corners": "SOFT", "pure_black": "false", **look}); calm_bar(); bar("tab_calls"); keep(name + "-calls"); open_("keypad"); keep(name + "-keypad")
    write(**{**base, **full, "avatar_shape": "CIRCLE", "corners": "SOFT", "pure_black": "false"})


run.prepare(); run.onboarding(); run.import_photos()
for l in LANGS:
    try: tour(l)
    except Exception as e: problems.append(f"{l}: {e!r}"); shot(f"{l}-error")
text = "\n\n".join(problems) or "No problem found."
open(f"{OUT}/report.txt", "w").write(text); print("\n==== report ====\n" + text)
sys.exit(1 if problems else 0)
