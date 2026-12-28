#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Writes the app icons that can be chosen: every logo in every colour, and their entry points in the manifest.

Android only lets an app show icons that were in it from the start, hence so many files. Drawn for this app;
the handset is from Material Symbols (Apache 2.0),
the six last logos from Phosphor Icons (MIT), taken from the symbols the app holds. With --preview <file.svg>, also draws them all on one sheet.
"""
import math, os, re, sys

RES = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../../app/src/main/res")
MANIFEST = os.path.join(RES, "../AndroidManifest.xml")
HANDSET = ("M798,840Q673,840 551,785.5Q429,731 329,631Q229,531 174.5,409Q120,287 120,162Q120,144 132,132Q144,120 162,120L324,120Q338,120 349,129.5Q360,139 362,152"
           "L388,292Q390,308 387,319Q384,330 376,338L279,436Q299,473 326.5,507.5Q354,542 387,574Q418,605 452,631.5Q486,658 524,680L618,586Q627,577 641.5,572.5Q656,568 670,570"
           "L808,598Q822,602 831,612.5Q840,623 840,636L840,798Q840,816 828,828Q816,840 798,840Z")
COLOURS = {"green": ("#1C7A50", "#0C4029"), "blue": ("#4C8DFF", "#1E3FAE"), "sunset": ("#FF9A3D", "#C2246A"), "violet": ("#A06BFF", "#4A21A8"), "night": ("#2A2E38", "#08090C"),
           "snow": ("#FFFFFF", "#DFE4EC"), "pink": ("#FF7DB4", "#B4236F"), "teal": ("#2CC5C0", "#0B5A78"), "gold": ("#F2B134", "#A05A00"), "red": ("#FF6259", "#A3121F")}
NEW = ("pink", "teal", "gold", "red")
INK = "#178A54"


def handset(cx, cy, size):
    """The handset, [size] wide, centred there: 960 units become ours."""
    k = size / 720
    n = lambda m: f"{cx + (float(m[1]) - 480) * k:.2f},{cy + (float(m[2]) - 480) * k:.2f}"
    return re.sub(r"(-?[\d.]+),(-?[\d.]+)", n, HANDSET)


def circle(x, y, r): return f"M{x - r:.2f},{y:.2f}a{r},{r} 0 1,0 {2 * r},0a{r},{r} 0 1,0 {-2 * r},0Z"


def arc(cx, cy, r, w):
    """A quarter of a ring, towards the top right, with round ends."""
    a, b = math.radians(-78), math.radians(-12)
    p = lambda q, t: f"{cx + q * math.cos(t):.2f},{cy + q * math.sin(t):.2f}"
    o, i = r + w / 2, r - w / 2
    return f"M{p(o, a)}A{o},{o} 0 0,1 {p(o, b)}A{w / 2},{w / 2} 0 0,1 {p(i, b)}A{i},{i} 0 0,0 {p(i, a)}A{w / 2},{w / 2} 0 0,1 {p(o, a)}Z"


LOGOS = {
    "disc": circle(54, 54, 23) + handset(54, 54, 20.2),
    "handset": handset(54, 54, 37),
    "waves": handset(50, 58, 31) + arc(53, 55, 11, 4) + arc(53, 55, 19.5, 4),
    "bubble": "M40,33H68A9,9 0 0,1 77,42V61A9,9 0 0,1 68,70H52L41.5,79.2A1.6,1.6 0 0,1 38.8,78V70A9,9 0 0,1 31,61V42A9,9 0 0,1 40,33Z" + handset(54, 51.5, 20),
    "keypad": "".join(circle(54 + 14.5 * c, 54 + 14.5 * r, 5) for r in (-1, 0, 1) for c in (-1, 0, 1)),
    "dial": circle(54, 54, 25) + "".join(circle(54 + 16.5 * math.cos(math.radians(a)), 54 + 16.5 * math.sin(math.radians(a)), 3.7) for a in range(-150, 151, 33)) + circle(54, 54, 7),
}
# From the library of symbols, 256 units wide.
ENDS = ("</activity-alias>\n", 'android:targetActivity=".ui.MainActivity" />\n')
SYMBOLS = {"heart": "heart", "star": "star", "cat": "cat", "ghost": "ghost", "rocket": "rocket", "crown": "crown"}
for line in open(os.path.join(RES, "../assets/symbols.txt")):
    name, _, _, path = line.rstrip("\n").split("|")
    if name in SYMBOLS: LOGOS[name] = (path, 44 / 256)
LOGOS = {k: LOGOS[k] for k in ["disc", "handset", "waves", "bubble", "keypad", "dial", *SYMBOLS]}
HEAD = '<?xml version="1.0" encoding="utf-8"?>\n<!-- SPDX-License-Identifier: GPL-3.0-or-later. Written by tools/icons/launcher.py -->\n'
VECTOR = '<vector xmlns:android="http://schemas.android.com/apk/res/android"%s\n    android:width="108dp"\n    android:height="108dp"\n    android:viewportWidth="108"\n    android:viewportHeight="108">\n%s</vector>\n'


def write(path, text):
    with open(os.path.join(RES, path), "w") as f: f.write(HEAD + text)


def main():
    for c in NEW:
        a, b = COLOURS[c]
        rings = "".join(f'    <path android:fillColor="#FFFFFF" android:fillAlpha="{o}" android:pathData="{circle(54, 54, r)}" />\n' for r, o in ((60, 0.05), (47, 0.07), (35, 0.11)))
        write(f"drawable/launcher_background_{c}.xml", VECTOR % ('\n    xmlns:aapt="http://schemas.android.com/aapt"',
              '    <path android:pathData="M0,0 h108 v108 h-108 z">\n        <aapt:attr name="android:fillColor">\n            <gradient android:startX="20" android:startY="14" android:endX="88" android:endY="94" android:type="linear" '
              f'android:startColor="{a}" android:endColor="{b}" />\n        </aapt:attr>\n    </path>\n' + rings))
    for l, d in LOGOS.items():
        for ink, end in (("#FFFFFF", ""), (INK, "_ink")):
            if isinstance(d, str): body = f'    <path android:fillColor="{ink}" android:fillType="evenOdd" android:pathData="{d}" />\n'
            else: body = f'    <group android:scaleX="{d[1]:.5f}" android:scaleY="{d[1]:.5f}" android:translateX="{54 - 128 * d[1]:.2f}" android:translateY="{54 - 128 * d[1]:.2f}">\n        <path android:fillColor="{ink}" android:pathData="{d[0]}" />\n    </group>\n'
            write(f"drawable/launcher_logo_{l}{end}.xml", VECTOR % ("", body))
    out = []
    for l in LOGOS:
        for c in COLOURS:
            old = l == "disc" and c not in NEW
            name = "ic_launcher" + ("" if l == "disc" else "_" + l) + ("" if c == "green" else "_" + c)
            back = "launcher_background" + ("" if c == "green" else "_" + c)
            front = "launcher_foreground" + ("" if c == "green" else "_" + c) if old else f"launcher_logo_{l}" + ("_ink" if c == "snow" else "")
            if not old:
                mono = "launcher_monochrome" if l == "disc" else f"launcher_logo_{l}"
                write(f"mipmap-anydpi-v26/{name}.xml", '<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n'
                      f'    <background android:drawable="@drawable/{back}" />\n    <foreground android:drawable="@drawable/{front}" />\n    <monochrome android:drawable="@drawable/{mono}" />\n</adaptive-icon>\n')
            entry = "Icon" + ("" if l == "disc" else l.capitalize()) + c.capitalize()
            out.append(f'''        <activity-alias
            android:name="io.github.joynix28.dialer.{entry}"
            android:enabled="{'true' if entry == 'IconGreen' else 'false'}"
            android:exported="true"
            android:icon="@mipmap/{name}"
            android:targetActivity=".ui.MainActivity">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity-alias>
''')
    # The picture of the user, which only a rooted phone can put there, see system/RootIcon.kt.
    out.append('''        <activity-alias
            android:name="io.github.joynix28.dialer.IconOwn"
            android:enabled="false"
            android:exported="true"
            android:icon="@mipmap/ic_launcher_own"
            android:targetActivity=".ui.MainActivity">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity-alias>
        <!-- Opens nothing. Switched on and off so that the home screen reads the icons again. -->
        <activity-alias
            android:name="io.github.joynix28.dialer.IconNudge"
            android:enabled="false"
            android:exported="false"
            android:targetActivity=".ui.MainActivity" />
''')
    m = open(MANIFEST).read()
    first, last = m.index("        <activity-alias"), max(m.rindex(e) + len(e) for e in ENDS if e in m)
    between = re.sub(r"        (<!-- Opens nothing.*? -->\s*)?<activity-alias[^>]*?(/>|>.*?</activity-alias>)\n", "", m[first:last], flags=re.S).strip()
    assert not between, between[:200]
    open(MANIFEST, "w").write(m[:first] + "".join(out) + m[last:])
    print(len(out), "icons")
    if "--preview" in sys.argv:
        s = [f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {len(COLOURS) * 80} {len(LOGOS) * 80}">']
        for y, (l, d) in enumerate(LOGOS.items()):
            for x, (c, (a, b)) in enumerate(COLOURS.items()):
                s.append(f'<defs><linearGradient id="g{c}" x1="0.2" y1="0.1" x2="0.8" y2="0.9"><stop stop-color="{a}"/><stop offset="1" stop-color="{b}"/></linearGradient></defs>'
                         f'<svg x="{x * 80 + 4}" y="{y * 80 + 4}" width="72" height="72" viewBox="18 18 72 72"><rect x="18" y="18" width="72" height="72" rx="18" fill="url(#g{c})"/>'
                         + (f'<path fill-rule="evenodd" fill="{INK if c == "snow" else "#fff"}" d="{d}"/></svg>' if isinstance(d, str) else
                            f'<path fill="{INK if c == "snow" else "#fff"}" transform="translate({54 - 128 * d[1]},{54 - 128 * d[1]}) scale({d[1]})" d="{d[0]}"/></svg>'))
        open(sys.argv[sys.argv.index("--preview") + 1], "w").write("".join(s) + "</svg>")


main()
