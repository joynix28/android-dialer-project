#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Is the mark found through real telephone codecs and poor microphones, how soon, and is it ever found where it is not?

Usage: measure.py. Needs kotlinc, Java, ffmpeg, libopencore-amrnb, libvo-amrwbenc and the internet: FLEURS (Google, CC BY 4.0), 7 languages.
"""
import csv, ctypes, os, subprocess, sys, tarfile, zlib
from concurrent.futures import ThreadPoolExecutor
import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__)); os.makedirs("measure", exist_ok=True); os.chdir("measure")
TONGUES = {"fr_fr": 8, "en_us": 5, "es_419": 4, "de_de": 4, "it_it": 4, "pt_br": 4, "ar_eg": 4}
RAW = ["-f", "s16le", "-ar", "16000", "-ac", "1"]
STRENGTH = sys.argv[1:] or ["2.5"]


def run(*a, **k): return subprocess.run(a, check=True, capture_output=True, **k).stdout
def java(*a): return run("java", "-jar", "bench.jar", *a, text=True)
def save(n, v): np.clip(v, -32768, 32767).astype(np.int16).tofile(n); return n


run("bash", "-lc", f"kotlinc {HERE}/Bench.kt {HERE}/../../mark/src/main/kotlin/io/github/joynix28/mark/Mark.kt -include-runtime -d bench.jar")
calls = []; quiet = []
for name, many in TONGUES.items():
    base = f"https://huggingface.co/datasets/google/fleurs/resolve/main/data/{name}"
    run("curl", "-sSfL", "--retry", "3", "-o", name + ".tar.gz", f"{base}/audio/test.tar.gz"); run("curl", "-sSfL", "-o", name + ".tsv", f"{base}/test.tsv")
    sex = {r[1]: r[-1] for r in csv.reader(open(name + ".tsv", encoding="utf-8"), delimiter="\t", quoting=csv.QUOTE_NONE)}
    voices = {"MALE": [], "FEMALE": []}
    with tarfile.open(name + ".tar.gz") as t:
        for m in t:
            f = os.path.basename(m.name)
            if m.isfile() and f in sex and sum(map(len, voices.values())) < 420:
                b = run("ffmpeg", "-v", "error", "-i", "-", *RAW, "-", input=t.extractfile(m).read()); voices.get(sex[f], voices["MALE"]).append(np.frombuffer(b, np.int16).astype(float))
    # One kind of voice after the other: whole calls of half a minute, levels as different as people are.
    r = np.random.RandomState(1)
    for k, l in voices.items():
        some = np.concatenate([np.concatenate([x / max(np.abs(x).max(), 1) * r.choice([3000, 8000, 16000]), np.zeros(8000)]) for x in l]) if l else np.zeros(0)
        for i in range(len(some) // 480_000):
            p = some[i * 480_000:(i + 1) * 480_000]; quiet.append(save(f"q-{name}-{k}-{i}.raw", p))
            if i < many: calls.append((f"{name}-{k}-{i}", p))
print(f"{len(quiet) / 120:.1f} hours without the mark, {len(calls)} calls of 30 s with it", flush=True)


def ff(x, out, fmt, *pre):
    b = np.clip(x, -32768, 32767).astype(np.int16).tobytes()
    return np.frombuffer(run("ffmpeg", "-v", "error", "-f", fmt, "-i", "-", *RAW, "-", input=run("ffmpeg", "-v", "error", *RAW, "-i", "-", *pre, *out, "-f", fmt, "-", input=b)), np.int16).astype(float)


NB, WB = ctypes.CDLL("libopencore-amrnb.so.0"), ctypes.CDLL("libvo-amrwbenc.so.0")
NB.Encoder_Interface_init.restype = WB.E_IF_init.restype = ctypes.c_void_p


def amr(x, wide, n):
    """The codecs of mobile networks: 12.2 kbit/s for the old ones, 12.65 for the newer."""
    if not wide: x = np.frombuffer(run("ffmpeg", "-v", "error", *RAW, "-i", "-", "-ar", "8000", "-f", "s16le", "-", input=np.clip(x, -32768, 32767).astype(np.int16).tobytes()), np.int16)
    x = np.clip(x, -32768, 32767).astype(np.int16); size = 320 if wide else 160; x = np.pad(x, (0, -len(x) % size)); o = ctypes.create_string_buffer(500); out = [b"#!AMR-WB\n" if wide else b"#!AMR\n"]
    e = ctypes.c_void_p(WB.E_IF_init() if wide else NB.Encoder_Interface_init(0))
    for i in range(0, len(x), size):
        f = x[i:i + size].ctypes.data_as(ctypes.c_void_p); k = WB.E_IF_encode(e, 2, f, o, 0) if wide else NB.Encoder_Interface_Encode(e, 7, f, o, 0); out.append(o.raw[:k])
    (WB.E_IF_exit if wide else NB.Encoder_Interface_exit)(e)
    return np.frombuffer(run("ffmpeg", "-v", "error", "-f", "amr", "-i", "-", *RAW, "-", input=b"".join(out)), np.int16).astype(float)


rnd = np.random.RandomState(3)
BAD = ["-af", "highpass=f=500,lowpass=f=2600,acompressor=threshold=0.05:ratio=6:makeup=4"]
ROOM = ["-af", "aecho=0.8:0.7:23|41|67:0.5|0.35|0.25"]
def noisy(x, db): s = np.sqrt((x ** 2).mean()); return x + rnd.randn(len(x)) * s * 10 ** (-db / 20)
def lossy(x):
    y = x.copy()
    for i in range(0, len(y) - 320, 320):
        if rnd.rand() < 0.05: y[i:i + 320] = 0
    return y
def bad(x): return ff(noisy(x, 12), ["-c:a", "pcm_s16le"], "wav", *BAD)
opus = lambda rate, k: ["-ar", str(rate), "-c:a", "libopus", "-b:a", k, "-application", "voip"]
WAYS = {
    "nothing": lambda x, n: x, "VoLTE, AMR-WB": lambda x, n: amr(x, True, n), "old network, AMR-NB": lambda x, n: amr(x, False, n), "GSM": lambda x, n: ff(x, ["-ar", "8000", "-c:a", "libgsm"], "gsm"),
    "WhatsApp-like, Opus 24k": lambda x, n: ff(x, opus(48000, "24k"), "ogg"), "poor network, Opus 8k": lambda x, n: ff(x, opus(8000, "8k"), "ogg"), "5 % lost, AMR-WB": lambda x, n: lossy(amr(x, True, n)),
    "poor microphone, AMR-WB": lambda x, n: amr(bad(x), True, n), "poor microphone, AMR-NB": lambda x, n: amr(bad(x), False, n), "poor microphone, Opus 12k": lambda x, n: ff(bad(x), opus(16000, "12k"), "ogg"),
    "echoing room, AMR-WB": lambda x, n: amr(ff(x, ["-c:a", "pcm_s16le"], "wav", *ROOM), True, n), "noise reduction, Opus 16k": lambda x, n: ff(noisy(x, 15), opus(16000, "16k"), "ogg", "-af", "afftdn=nr=20"),
}
# The other person speaks at the same time, in the same channel: phones that only give one.
other = [c for _, c in calls]
pool = ThreadPoolExecutor(os.cpu_count())
for g in STRENGTH if "all" in os.environ.get("MARK", "") else []:
    def one(c):
        i, (n, x) = c; save(n + ".x", x); java("mark", n + ".x", n + ".m", g, str(rnd.randint(0, 122_880))); m = np.fromfile(n + ".m", np.int16).astype(float); f = []
        for k, (w, way) in enumerate(WAYS.items()): f.append(save(f"{n}-{k}.raw", way(m, f"{n}-{k}")))
        f.append(save(f"{n}-both.raw", amr(m, True, n) [:470_000] + other[(i + 7) % len(other)][:470_000] * 0.7)); f.append(save(f"{n}-self.raw", x))
        return [l.split("\t") for l in java("find", *f).splitlines()]
    all_ = list(pool.map(one, enumerate(calls))); d = np.array([np.sqrt((c ** 2).mean()) for _, c in calls])
    for k, w in enumerate([*WAYS, "both voices in one channel", "the same calls, not marked"]):
        t = np.array([float(r[k][1]) for r in all_]); z = np.array([float(r[k][2]) for r in all_]); ok = t[t >= 0]
        print(f"{g} dB, {w:28}: {100 * len(ok) / len(t):5.1f} % found in 30 s, half of them before {np.median(ok) if len(ok) else -1:4.1f} s, nine in ten before {np.percentile(ok, 90) if len(ok) else -1:4.1f} s, lowest score {z.min():.1f}, highest {z.max():.1f}", flush=True)
# How a call begins: a breath before the first word, or the first word at once. What matters is the first seconds.
def quiet_line(x, wide):
    """With the silence savings of mobile networks: what is not a voice is hardly sent."""
    if wide: return amr(x, True, "")
    y = np.frombuffer(run("ffmpeg", "-v", "error", *RAW, "-i", "-", "-ar", "8000", "-f", "s16le", "-", input=np.clip(x, -32768, 32767).astype(np.int16).tobytes()), np.int16); e = ctypes.c_void_p(NB.Encoder_Interface_init(1)); o = ctypes.create_string_buffer(500); out = [b"#!AMR\n"]
    for i in range(0, len(y) // 160 * 160, 160): out.append(o.raw[:NB.Encoder_Interface_Encode(e, 7, y[i:i + 160].copy().ctypes.data_as(ctypes.c_void_p), o, 0)])
    NB.Encoder_Interface_exit(e)
    return np.frombuffer(run("ffmpeg", "-v", "error", "-f", "amr", "-i", "-", *RAW, "-", input=b"".join(out)), np.int16).astype(float)
def stumble(x, n):
    """The sound stops a few times in the first second, and what follows comes later."""
    r = np.random.RandomState(len(n)); out = []; at = 0
    for _ in range(4): k = at + r.randint(1_600, 5_000); out += [x[at:k], np.zeros(r.randint(320, 1_600))]; at = k
    return amr(np.concatenate([*out, x[at:]])[:len(x)], True, n)
STARTS = {"stumbling, AMR-WB": stumble, **WAYS, "AMR-NB saving silence": lambda x, n: quiet_line(x, False)}
def start(c):
    i, (n, x) = c; x = x[24_000:24_000 + 160_000]; f = []; r = []
    for lead in (0, 16_000, 160_000):
        y = np.concatenate([np.zeros(lead), x])[:160_000]; save(f"{n}.sx", y); java("mark", f"{n}.sx", f"{n}.sm", "2.5", str((i * 7013) % 122_880), "20"); m = np.fromfile(f"{n}.sm", np.int16).astype(float)
        f = [save(f"{n}-s{k}.raw", way(m, f"{n}-s{k}")) for k, way in enumerate(STARTS.values())]; r.append([float(l.split("\t")[1]) for l in java("find", *f).splitlines()])
    return r
z = np.array(list(pool.map(start, enumerate(calls))))
for j, w in enumerate(("speaks at once", "speaks after 1 s", "never speaks")):
    for k, way in enumerate(STARTS):
        t = z[:, j, k]; print(f"beginning, {w:16}, {way:28}: " + ", ".join(f"{100 * ((t >= 0) & (t <= s)).mean():3.0f} % by {s} s" for s in (2, 3, 5, 10)), flush=True)
# Music while one waits, and the tones of a telephone: neither is a voice.
rs = np.random.RandomState(5); T = np.arange(16000 * 30) / 16000; odd = []
for i in range(60):
    beat = rs.choice([0.16, 0.25, 0.32, 0.5]); v = np.zeros(len(T))
    for a in np.arange(0, 30, beat):
        g = (T >= a) & (T < a + beat)
        for h in rs.choice([262, 294, 330, 392, 440, 523, 587, 659, 784, 1047, 1319, 1568, 2093, 2637], 4): v[g] += np.sin(2 * np.pi * h * T[g]) * np.exp(-(T[g] - a) * rs.choice([2, 8]))
    odd.append(save(f"odd-{i}.raw", v * 2500))
odd.append(save("odd-ring.raw", 4000 * np.sin(2 * np.pi * 440 * T) * (T % 5 < 1.5))); odd.append(save("odd-noise.raw", rs.randn(len(T)) * 300))
o = [l.split("\t") for l in java("find", *odd).splitlines()]; print(f"music, tones and noise: {sum(float(r[1]) >= 0 for r in o)} found in {len(o)}; best {max(float(r[2]) for r in o):.2f}, most alike {max(float(r[6]) for r in o):.3f}", flush=True)
# Voices pushed very high and very low, and the noises of the world, real ones (ESC-50, K. J. Piczak): horns, sirens, babies, dogs, engines, alarms.
def pushed(f, k): return save(f"push-{k}-{f}", np.frombuffer(run("ffmpeg", "-v", "error", *RAW, "-i", f, "-af", f"asetrate={int(16000 * k)},atempo={1 / k if k <= 2 else 0.5},aresample=16000", *RAW, "-"), np.int16).astype(float))
def none(what, files):
    o = [l.split("\t") for i in range(0, len(files), 40) for l in java("find", *files[i:i + 40]).splitlines()]; w = sorted(o, key=lambda r: -max(float(r[6]), float(r[7])))[:4]
    print(f"{what}: {sum(float(r[1]) >= 0 for r in o)} found in {len(o)}, {sum(os.path.getsize(f) for f in files) / 32000 / 3600:.1f} h; best {max(float(r[2]) for r in o):.2f}, most alike {max(float(r[6]) for r in o):.3f}, in two seconds {max(float(r[7]) for r in o):.3f}, in the first second {max(float(r[8]) for r in o):.3f}; doubts {sorted([round(float(r[9]), 2) for r in o if float(r[9]) > 0])[-8:]}; nearest {[r[0] for r in w]}; found {[r[0] for r in o if float(r[1]) >= 0][:6]}", flush=True)
for k, what in ((1.35, "high voices"), (1.8, "very high voices"), (0.75, "low voices"), (0.6, "very low voices")): none(what, list(pool.map(lambda f: pushed(f, k), quiet[::5])))
run("curl", "-sSfL", "--retry", "3", "-o", "esc.tar.gz", "https://codeload.github.com/karolpiczak/ESC-50/tar.gz/refs/heads/master"); kinds = {}
with tarfile.open("esc.tar.gz") as t:
    for m in t:
        if m.name.endswith("meta/esc50.csv"): kinds.update({r["filename"]: r["category"] for r in csv.DictReader(t.extractfile(m).read().decode().splitlines())})
        elif m.name.endswith(".wav"): open("esc-" + os.path.basename(m.name), "wb").write(t.extractfile(m).read())
def noise(f):
    x = np.frombuffer(run("ffmpeg", "-v", "error", "-stream_loop", "3", "-i", "esc-" + f, *RAW, "-"), np.int16).astype(float); h = zlib.crc32(f.encode()); v = np.fromfile(quiet[h % len(quiet)], np.int16).astype(float)[:len(x)]
    # Alone, then over somebody who speaks.
    return save(f"alone-{kinds.get(f)}-{f}.raw", x), save(f"over-{kinds.get(f)}-{f}.raw", x[:len(v)] * 0.7 + v)
n = list(pool.map(noise, sorted(kinds))); none(f"noises of {len(set(kinds.values()))} kinds, alone", [a for a, _ in n]); none("the same over a voice", [b for _, b in n])
for k in ("car_horn", "siren", "crying_baby", "dog", "clock_alarm", "engine"): none("  " + k, [f for p in n for f in p if f"-{k}-" in f])
crowd = [save(f"crowd-{i}.raw", sum(np.fromfile(quiet[(i * 37 + j * 101) % len(quiet)], np.int16).astype(float) for j in range(5)) * 0.4) for i in range(120)]; none("five people at once", crowd)
horn = []
for i in range(60):
    a, b = rs.choice([330, 370, 420, 440, 500, 520], 2, replace=False); on = np.repeat(rs.rand(int(30 / 0.16) + 1) < 0.5, 2560)[:len(T)]; horn.append(save(f"horn-{i}.raw", sum(np.sign(np.sin(2 * np.pi * h * T)) for h in (a, b)) * on * 5000))
none("horns that honk like madmen", horn)
# Hours of people who never asked for anything: nothing may be found.
res = [l.split("\t") for i in range(0, len(quiet), 40) for l in java("find", *quiet[i:i + 40]).splitlines()]
z = np.array([float(r[2]) for r in res]); print(f"never marked: {sum(float(r[1]) >= 0 for r in res)} found in {len(res)} pieces, {len(res) / 120:.1f} h; best scores {np.sort(z)[-8:].round(2)}; most alike {np.sort([float(r[6]) for r in res])[-12:].round(3)}; in two seconds {np.sort([float(r[7]) for r in res])[-6:].round(3)}; in the first second {np.sort([float(r[8]) for r in res])[-6:].round(3)}")
# The same, one after the other, as in long calls.
long = [];
for i in range(0, len(quiet) - 40, 40): long.append(save(f"long-{i}.raw", np.concatenate([np.fromfile(q, np.int16).astype(float) for q in quiet[i:i + 40]])))
for l in java("find", *long).splitlines(): print("long call:", l)
