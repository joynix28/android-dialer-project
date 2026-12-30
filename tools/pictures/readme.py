#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Puts the pictures of tools/device/pictures.py together for the READMEs: docs/images/<lang>/<name>.webp

Usage: readme.py <folder of the pictures> [names]
Needs Pillow, and Playwright with Chromium.
"""
import base64, glob, io, os, re, sys
from PIL import Image
from playwright.sync_api import sync_playwright

SHOTS, ONLY = sys.argv[1], sys.argv[2:]
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../../docs/images")
W, H = 2400, 1320

# Name: ground, then the phones: picture, place of the centre, top, width, tilt. Those written first stand behind.
STRIPS = {
    "accueil": ("green", [("calls", 420, 200, 640, -6), ("settings", 1980, 200, 640, 6), ("ringing", 1200, 90, 700, 0)]),
    "enregistrer": ("violet", [("ai", 420, 210, 640, -5), ("ear", 1980, 210, 640, 5), ("call", 1200, 100, 700, 0)]),
    "liaison": ("teal", [("copies", 1980, 210, 640, 5), ("shizuku", 1200, 100, 700, 0), ("recording", 420, 210, 640, -5)]),
    "styles": ("rainbow", [("night-calls", 300, 250, 540, -7), ("ocean-calls", 2100, 250, 540, 7), ("candy-keypad", 760, 160, 560, -3), ("dusk-keypad", 1640, 160, 560, 3), ("look", 1200, 80, 600, 0)]),
    "epure": ("mist", [("light-contacts", 1980, 200, 640, 5), ("light-calls", 1200, 90, 700, 0), ("calls", 420, 200, 640, -5)]),
    "proteger": ("red", [("protection", 420, 210, 640, -5), ("dead", 1200, 100, 700, 0), ("widgets", 1980, 210, 640, 5)]),
}
GROUNDS = {
    "green": ("#0b3d25", "#16a34a", "#7ee2a8", "#0c8f9e"), "violet": ("#25104a", "#7a3fe0", "#c08bff", "#2f6be8"), "teal": ("#06333a", "#0c8f9e", "#5fe0d0", "#16a34a"),
    "rainbow": ("#1b1440", "#d63e9c", "#ffb347", "#1d8fe0"), "mist": ("#dff3e7", "#ffffff", "#a8e6c1", "#bfe6f0"), "red": ("#3a0d12", "#c62828", "#ff8a65", "#7a3fe0"),
}


def data(path, width):
    im = Image.open(path).convert("RGB"); im = im.resize((width, round(im.height * width / im.width)), Image.LANCZOS)
    b = io.BytesIO(); im.save(b, "PNG"); return "data:image/png;base64," + base64.b64encode(b.getvalue()).decode()


def picture(lang, name):
    hits = [f for f in glob.glob(f"{SHOTS}/**/*.png", recursive=True) if re.fullmatch(rf"(\d+-)?{lang}-{name}\.png", os.path.basename(f))]
    if not hits: raise SystemExit(f"no picture {lang}-{name} in {SHOTS}")
    return sorted(hits)[-1]


def page(lang, strip):
    ground, phones = STRIPS[strip]; a, b, c, d = GROUNDS[ground]
    out = "".join(
        f'<div class="phone" style="left:{x - w // 2}px;top:{y}px;width:{w}px;transform:rotate({t}deg);--r:{w * .075:.0f}px"><img src="{data(picture(lang, n), w - 24)}"></div>' for n, x, y, w, t in phones
    )
    # Long soft waves: the sound of a call, and the light under the glass of the app.
    waves = "".join(f'<path d="M-100 {y} C 500 {y - k} 900 {y + k} 1300 {y} S 2100 {y - k} 2500 {y + 40}" stroke="{col}" stroke-width="{s}" stroke-opacity="{o}" fill="none" stroke-linecap="round"/>' for y, k, col, s, o in ((260, 210, c, 5, .55), (330, 250, "#fff", 3, .35), (640, 330, d, 90, .22), (900, 260, c, 130, .16), (1080, 300, "#fff", 4, .3), (1160, 240, c, 6, .4)))
    return f"""<style>*{{margin:0;box-sizing:border-box}}body{{width:{W}px;height:{H}px;background:transparent}}
    .strip{{position:relative;width:{W}px;height:{H}px;border-radius:72px;overflow:hidden;background:radial-gradient(1300px 900px at 18% 0,{b}dd,transparent 70%),radial-gradient(1200px 1000px at 88% 100%,{d}cc,transparent 70%),radial-gradient(900px 700px at 60% 30%,{c}44,transparent 70%),{a}}}
    svg{{position:absolute;inset:0}}.phone{{position:absolute;background:#0a0c10;padding:12px;border-radius:calc(var(--r) + 12px);box-shadow:0 60px 120px #0007,0 8px 30px #0005,inset 0 0 0 2px #ffffff26}}
    .phone img{{display:block;width:100%;border-radius:var(--r)}}</style><div class="strip"><svg viewBox="0 0 {W} {H}">{waves}</svg>{out}</div>"""


with sync_playwright() as p:
    b = p.chromium.launch(); t = b.new_page(viewport={"width": W, "height": H})
    for lang in ("fr", "en"):
        os.makedirs(f"{OUT}/{lang}", exist_ok=True)
        for s in ONLY or STRIPS:
            t.set_content(page(lang, s)); t.wait_for_timeout(200)
            Image.open(io.BytesIO(t.screenshot(omit_background=True))).save(f"{OUT}/{lang}/{s}.webp", quality=84, method=6); print(lang, s, os.path.getsize(f"{OUT}/{lang}/{s}.webp") // 1024, "KB")
    b.close()
