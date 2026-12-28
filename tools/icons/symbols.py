#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Writes the symbols offered for an icon of one's own, from Phosphor Icons (MIT, https://github.com/phosphor-icons/core).

Usage: symbols.py <folder of phosphor-icons/core>
words.txt adds the names of the most looked for in the languages of the app, without accents.
One line each: name|group|words to search|path on 256 units. Brands are left out: their logos are not ours to give.
"""
import os, re, sys, unicodedata

HERE = os.path.dirname(os.path.abspath(__file__))
SRC = sys.argv[1]
OUT = os.path.join(HERE, "../../app/src/main/assets/symbols.txt")
text = open(f"{SRC}/src/icons.ts").read()
# The order of the groups is the one on screen.
ORDER = ["NATURE", "PEOPLE", "GAMES", "THINGS", "TALK", "MEDIA", "TRAVEL", "HEALTH", "WORK", "SAFE", "SHAPES", "ARROWS"]
GROUPS = {"WEATHER": "NATURE", "COMMUNICATION": "TALK", "MAP": "TRAVEL", "COMMERCE": "THINGS", "FINANCE": "THINGS", "TIME": "WORK", "OFFICE": "WORK", "EDUCATION": "WORK", "SECURITY": "SAFE",
          "DESIGN": "SHAPES", "DEVELOPMENT": "SHAPES", "SYSTEM": "SHAPES", **{c: c for c in ["PEOPLE", "GAMES", "MEDIA", "HEALTH", "ARROWS"]}}
rows, left = [], {}
plain = lambda s: "".join(c for c in unicodedata.normalize("NFD", s.lower().replace("œ", "oe").replace("ß", "ss")) if not unicodedata.combining(c))
WORDS = {l.split("|")[0]: plain(" ".join(l.strip().split("|")[1:])) for l in open(f"{HERE}/words.txt") if "|" in l}
for b in re.split(r"\n  \{\n", text)[1:]:
    name = re.search(r'name: "([^"]+)"', b)[1]
    cat = re.search(r"figma_category: FigmaCategory\.(\w+)", b)[1]
    if name.endswith("-logo") or cat == "BRAND":
        continue
    tags = [t for t in re.findall(r'"([^"]*)"', re.search(r"tags: \[(.*?)\]", b, re.S)[1]) if not t.startswith("*")]
    svg = open(f"{SRC}/assets/fill/{name}-fill.svg").read()
    inner = re.search(r"<svg[^>]*>(.*)</svg>", svg, re.S)[1]
    paths = re.findall(r'<path d="([^"]+)"/>', inner)
    if not paths or re.sub(r'<path d="[^"]+"/>', "", inner).strip():
        left[name] = inner[:80]; continue
    tags += [w for k, v in WORDS.items() if f"-{k}-" in f"-{name}-" for w in v.split()]
    cat = GROUPS[cat]
    rows.append((ORDER.index(cat), name, cat, " ".join(dict.fromkeys(tags)).replace("|", " "), "".join(paths)))
rows.sort()
os.makedirs(os.path.dirname(OUT), exist_ok=True)
open(OUT, "w").write("".join(f"{n}|{c}|{t}|{p}\n" for _, n, c, t, p in rows))
from collections import Counter
print(len(rows), "symbols", Counter(r[2] for r in rows), "left out:", left)
