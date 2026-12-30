#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""How much of a call the phone really understands: real people, seven languages, clean and as a telephone carries them.

Usage: words.py LIBRARY. Needs ffmpeg, a JDK and the internet: the models of the app, and FLEURS (Google, CC BY 4.0).
The result is a table: words that are wrong, missing or made up, for a hundred that were said.
"""
import csv, io, os, re, subprocess, sys, tarfile, unicodedata, urllib.request

HERE = os.path.dirname(os.path.abspath(__file__)); LIB = os.path.abspath(sys.argv[1]); os.makedirs("words", exist_ok=True); os.chdir("words")
MODELS = {"light": "ggml-base-q5_1.bin", "good": "ggml-small-q5_1.bin", "best": "ggml-large-v3-turbo-q5_0.bin"}
TONGUES = {"fr": ("fr_fr", 40), "en": ("en_us", 40), "es": ("es_419", 20), "de": ("de_de", 20), "it": ("it_it", 20), "pt": ("pt_br", 20), "ar": ("ar_eg", 20)}
CALL = 5  # sentences in one recording
# What a mobile network leaves of a voice: its band, its coding, and a little noise under it.
PHONE = "highpass=f=300,lowpass=f=3400,volume=0.6"


def run(*a): return subprocess.run(a, check=True, capture_output=True, text=True).stdout


def fetch(url, to):
    if not os.path.exists(to): run("curl", "-sSfL", "--retry", "3", "-o", to, url)
    return to


def words(t):
    t = unicodedata.normalize("NFKC", t).lower().replace("’", "'")
    t = re.sub(r"[\u064b-\u0652\u0640]", "", t)  # the short vowels of Arabic are written by nobody
    return re.sub(r"[^\w]+", " ", t).split()


def wrong(said, heard):
    row = list(range(len(heard) + 1))
    for i, w in enumerate(said, 1):
        old, row = row, [i]
        for j, g in enumerate(heard, 1): row.append(min(old[j] + 1, row[-1] + 1, old[j - 1] + (w != g)))
    return row[-1]


def calls(tongue):
    """@return [(what was said, {quality: file})], several sentences a call, with the silence of people who listen between them."""
    name, many = TONGUES[tongue]; base = f"https://huggingface.co/datasets/google/fleurs/resolve/main/data/{name}"
    said = {}
    for r in csv.reader(open(fetch(f"{base}/test.tsv", name + ".tsv"), encoding="utf-8"), delimiter="\t", quoting=csv.QUOTE_NONE): said.setdefault(r[1], r[3])
    got = []; os.makedirs(name, exist_ok=True)
    with tarfile.open(fetch(f"{base}/audio/test.tar.gz", name + ".tar.gz")) as t:
        for m in t:
            f = os.path.basename(m.name)
            if m.isfile() and f in said and len(got) < many:
                open(f"{name}/{f}", "wb").write(t.extractfile(m).read()); got.append(f)
    out = []
    for i in range(0, len(got), CALL):
        part = got[i:i + CALL]; gap = b"\0" * (16_000 * 2 * 3 // 2)
        clean = gap.join(subprocess.run(["ffmpeg", "-v", "error", "-i", f"{name}/{f}", "-ac", "1", "-ar", "16000", "-f", "s16le", "-"], check=True, capture_output=True).stdout for f in part)
        a, b, g = f"{name}/{i}-clean.raw", f"{name}/{i}-phone.raw", f"{name}/{i}.gsm"; open(a, "wb").write(clean)
        raw = ["-f", "s16le", "-ar", "16000", "-ac", "1"]
        run("ffmpeg", "-v", "error", "-y", *raw, "-i", a, "-filter_complex", f"[0]{PHONE}[v];anoisesrc=a=0.004:c=pink:r=16000[n];[v][n]amix=inputs=2:duration=first:normalize=0", "-ar", "8000", "-c:a", "libgsm", "-f", "gsm", g)
        run("ffmpeg", "-v", "error", "-y", "-f", "gsm", "-i", g, "-ar", "16000", "-ac", "1", "-f", "s16le", b)
        out.append((" ".join(said[f] for f in part), {"clean": a, "phone": b}))
    return out


run("javac", "-d", ".", f"{HERE}/io/github/joynix28/hearing/Hearing.java")
table, seen = [], []
for tongue in TONGUES:
    try: all_ = calls(tongue)
    except Exception as e: print("no speech for", tongue, e, getattr(e, "stderr", "")); continue
    for model, file in MODELS.items():
        fetch(f"https://huggingface.co/ggerganov/whisper.cpp/resolve/main/{file}", file)
        for quality in ("clean", "phone"):
            # As in the app before anything is chosen: nobody says which language it is.
            for how in (("auto", tongue) if model == "light" and quality == "phone" else ("auto",)):
                heard = [l.split("\t") for l in run("java", "-cp", ".", "io.github.joynix28.hearing.Hearing", LIB, file, how, *(q[quality] for _, q in all_)).splitlines() if l.count("\t") == 3]
                bad = sum(wrong(words(s), words(h[3])) for (s, _), h in zip(all_, heard)); many = sum(len(words(s)) for s, _ in all_)
                work, long = sum(int(h[1]) for h in heard) / 1000, sum(int(h[2]) for h in heard) / 1000
                line = f"{tongue} {model:5} {quality:5} {'told' if how != 'auto' else 'found'}: {100 * bad / many:5.1f} wrong of 100, {many} words, {long:.0f} s of speech in {work:.0f} s"
                print(line, flush=True); table.append(line)
                if quality == "phone": seen.append(f"--- {line}\nsaid : {all_[0][0]}\nheard: {heard[0][3]}")
# Nobody speaks: nothing may be made up.
run("ffmpeg", "-v", "error", "-y", "-f", "lavfi", "-i", "anoisesrc=a=0.01:c=pink:r=16000:d=60", "-ac", "1", "-f", "s16le", "noise.raw")
for model, file in MODELS.items():
    h = run("java", "-cp", ".", "io.github.joynix28.hearing.Hearing", LIB, file, "auto", "noise.raw").strip().split("\t"); line = f"noise {model}: {h[3] if len(h) > 3 else ''!r}"; print(line); table.append(line)
open("words.txt", "w").write("\n".join(table) + "\n\n" + "\n".join(seen) + "\n"); print("\n".join(seen))
