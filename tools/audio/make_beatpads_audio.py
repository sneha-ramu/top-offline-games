#!/usr/bin/env python3
"""Sounds for Beat Pads: three kits of sixteen, each with four drums, four more drums and shakers, four bass notes and four melody notes.

Everything is made here from oscillators, filtered noise, frequency modulation and struck-bar models; nothing is recorded or copied.
The notes are in A minor pentatonic (A C D E G), so any two pads played together sound kind.
Each file is 44.1 kHz mono 16-bit, at most 2 s, with its peak at most .7. Every sound starts from its own seed.
Run: python3 tools/audio/make_beatpads_audio.py
"""
import array, math, pathlib, random, wave

OUT = pathlib.Path(__file__).resolve().parents[2] / "composeApp/src/commonMain/composeResources/files/audio"
RATE = 44100
midi = lambda n: 440.0 * 2 ** ((n - 69) / 12)
TAU = 2 * math.pi


def save(name, x, level):
    assert level <= .7 and len(x) <= 2 * RATE, name
    peak = max(map(abs, x)) or 1; fade = min(700, len(x) // 5)
    x = [v * min(1, (len(x) - i) / fade) for i, v in enumerate(x)]
    with wave.open(str(OUT / name), "wb") as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(RATE)
        w.writeframes(array.array("h", (int(v / peak * level * 32767) for v in x)).tobytes())
    print(name, round(len(x) / RATE, 2), "s")


def blank(sec): return [0.0] * int(sec * RATE)


def lowpass(x, hz):
    a = 1 - math.exp(-TAU * hz / RATE); y = 0.0; out = []
    for v in x: y += a * (v - y); out.append(y)
    return out


def highpass(x, hz):
    lo = lowpass(x, hz); return [a - b for a, b in zip(x, lo)]


def soft(x, drive):
    return [math.tanh(v * drive) for v in x]


def noise(sec, seed): r = random.Random(seed); return [r.uniform(-1, 1) for _ in range(int(sec * RATE))]


def env(n, attack, decay, curve=1.0):
    a = max(1, int(attack * RATE)); out = []
    for i in range(n):
        out.append(i / a if i < a else math.exp(-((i - a) / RATE) / decay) ** curve)
    return out


def band(x, hz, q):
    """Two-pole resonant band-pass."""
    w = TAU * min(hz, RATE * .45) / RATE; rr = math.exp(-w / (2 * q)); c1 = 2 * rr * math.cos(w); c2 = -rr * rr; y1 = y2 = 0.0; out = []
    for v in x: y = (1 - rr) * v + c1 * y1 + c2 * y2; y2, y1 = y1, y; out.append(y)
    return out


def mixin(x, y, at=0.0, gain=1.0):
    s = int(at * RATE)
    for i, v in enumerate(y):
        if s + i < len(x): x[s + i] += v * gain


def kick(sec, top, low, sweep, decay, click=.3, seed=1, drive=1.5):
    n = int(sec * RATE); x = []; ph = 0.0; r = random.Random(seed)
    for i in range(n):
        t = i / RATE; f = low + (top - low) * math.exp(-t / sweep); ph += TAU * f / RATE
        x.append(math.sin(ph) * math.exp(-t / decay) * min(1, i / 40))
    for i in range(int(.004 * RATE)): x[i] += click * r.uniform(-1, 1) * (1 - i / (.004 * RATE))
    return soft(x, drive)


def tone(sec, f, decay, partials=((1, 1),), attack=.002, seed=1, drop=0.0):
    n = int(sec * RATE); x = [0.0] * n; r = random.Random(seed)
    for k, a in partials:
        ph = r.random() * TAU
        for i in range(n):
            t = i / RATE; ff = f * k * (1 - drop * (1 - math.exp(-t / .03)))
            ph += TAU * ff / RATE; x[i] += a * math.sin(ph) * (min(1, t / attack)) * math.exp(-t / (decay / (1 + .35 * (k - 1))))
    return x


def snare(sec, body, tone_decay, noise_decay, hz, q, seed, bright=1.0):
    x = tone(sec, body, tone_decay, ((1, 1), (1.6, .5)), .001, seed)
    nz = band(noise(sec, seed + 1), hz, q); nz = [v * e for v, e in zip(nz, env(len(nz), .001, noise_decay))]
    if bright > 0: hi = highpass(noise(sec, seed + 2), 5000); mixin(nz, [v * e * bright * .5 for v, e in zip(hi, env(len(hi), .001, noise_decay * .6))])
    mixin(x, nz, 0, 2.2); return x


def clap(sec, hz, decay, seed, spread=.011):
    x = blank(sec)
    for k in range(4):
        nz = band(noise(sec, seed + k), hz, 1.4); d = decay if k == 3 else .008
        mixin(x, [v * e for v, e in zip(nz, env(len(nz), .0008, d))], k * spread, 1.0 if k == 3 else .8)
    return x


def hat(sec, decay, seed, metal=True, hp=6500):
    n = int(sec * RATE); x = [0.0] * n
    if metal:
        for f in (205.3, 304.4, 369.6, 522.7, 540.0, 800.0):
            ph = 0.0
            for i in range(n): ph += TAU * f * 1.0 / RATE; x[i] += 1 if math.sin(ph) > 0 else -1
    nz = noise(sec, seed); x = [a * .25 + b for a, b in zip(x, nz)]
    x = highpass(highpass(x, hp), hp)
    return [v * e for v, e in zip(x, env(n, .0005, decay))]


def shaker(sec, decay, seed, hz=7000, swell=.02):
    nz = band(noise(sec, seed), hz, .9); n = len(nz)
    return [v * (min(1, (i / RATE) / swell) * math.exp(-max(0, i / RATE - swell) / decay)) for i, v in enumerate(nz)]


def fm(sec, f, ratio, index, idecay, decay, attack=.003, seed=1, trem=0.0):
    n = int(sec * RATE); x = []; pc = random.Random(seed).random() * TAU; pm = 0.0
    for i in range(n):
        t = i / RATE; pm += TAU * f * ratio / RATE; I = index * math.exp(-t / idecay)
        pc += TAU * f / RATE; v = math.sin(pc + I * math.sin(pm))
        x.append(v * min(1, t / attack) * math.exp(-t / decay) * (1 + trem * math.sin(TAU * 5.2 * t)))
    return x


def saw(sec, f, cut0, cut1, cdec, decay, seed=1, sq=False, detune=0.0):
    n = int(sec * RATE); x = []; ph = random.Random(seed).random(); ph2 = ph; y = 0.0; y2 = 0.0
    for i in range(n):
        t = i / RATE; ph = (ph + f / RATE) % 1; ph2 = (ph2 + f * (1 + detune) / RATE) % 1
        v = (2 * ph - 1) if not sq else (1 if ph < .5 else -1)
        if detune: v = .5 * v + .5 * ((2 * ph2 - 1) if not sq else (1 if ph2 < .5 else -1))
        cut = cut1 + (cut0 - cut1) * math.exp(-t / cdec); a = 1 - math.exp(-TAU * cut / RATE)
        y += a * (v - y); y2 += a * (y - y2)
        x.append(y2 * min(1, t / .003) * math.exp(-t / decay))
    return x


def room(x, wet=.16, seed=5, tail=.25, lp=7000):
    out = x[:] + [0.0] * int(tail * RATE); r = random.Random(seed)
    for k in range(8):
        d = int((.011 + .017 * k + r.uniform(0, .005)) * RATE); g = wet * (.75 ** k) * (1 if k % 2 == 0 else -1)
        for i, v in enumerate(x):
            if i + d < len(out): out[i + d] += v * g
    return lowpass(out, lp)


BASS = (45, 48, 50, 52)       # A1 C2 D2 E2
KEYS = (69, 72, 76, 79)       # A4 C5 E5 G5

# ---------------- Lo-fi: warm, soft and a little dusty ----------------
k = "lofi"; s = 3000
save(f"beat_{k}_1.wav", lowpass(kick(.5, 120, 46, .035, .16, .2, s + 1, 1.8), 2400), .66)
save(f"beat_{k}_2.wav", lowpass(room(snare(.4, 185, .06, .12, 1700, 1.1, s + 2, .4), .14, s + 3), 6000), .55)
save(f"beat_{k}_3.wav", lowpass(room(clap(.4, 1300, .11, s + 4), .2, s + 5), 6500), .5)
save(f"beat_{k}_4.wav", lowpass(hat(.12, .022, s + 6, False, 6000), 9500), .28)
save(f"beat_{k}_5.wav", lowpass(hat(.45, .15, s + 7, False, 5500), 9000), .26)
save(f"beat_{k}_6.wav", lowpass(room(tone(.5, 130, .16, ((1, 1), (1.5, .3)), .002, s + 8, .25), .15, s + 9), 3000), .6)
x = tone(.18, 820, .02, ((1, 1), (2.3, .4)), .0005, s + 10); mixin(x, [v * e for v, e in zip(band(noise(.05, s + 11), 2500, 2), env(int(.05 * RATE), .0005, .006))], 0, .8)
save(f"beat_{k}_7.wav", room(x, .12, s + 12), .44)
save(f"beat_{k}_8.wav", lowpass(shaker(.22, .05, s + 13, 6000, .03), 9000), .26)
for i, n in enumerate(BASS):
    f = midi(n); x = [a + .35 * b for a, b in zip(tone(.8, f, .45, ((1, 1), (2, .25), (3, .08)), .008, s + 20 + i), tone(.8, f * 2, .2, ((1, 1),), .005, s + 30 + i))]
    save(f"beat_{k}_{9 + i}.wav", lowpass(soft(x, 1.6), 900), .6)
for i, n in enumerate(KEYS):
    f = midi(n); x = fm(1.2, f, 1.0, 1.8, .25, .7, .004, s + 40 + i, .12); mixin(x, fm(1.2, f * 2, 1.0, .6, .1, .3, .002, s + 50 + i), 0, .25)
    save(f"beat_{k}_{13 + i}.wav", lowpass(room(x, .2, s + 60 + i, .3), 3800)[:int(1.5 * RATE)], .48)

# ---------------- Electro: tight, bright and punchy ----------------
k = "electro"; s = 3100
save(f"beat_{k}_1.wav", kick(.55, 180, 44, .05, .22, .45, s + 1, 2.4), .68)
save(f"beat_{k}_2.wav", room(snare(.35, 220, .05, .09, 2600, .9, s + 2, 1.0), .12, s + 3, .2, 11000), .55)
save(f"beat_{k}_3.wav", room(clap(.45, 1500, .14, s + 4, .009), .3, s + 5, .3, 11000), .5)
save(f"beat_{k}_4.wav", hat(.1, .018, s + 6, True, 7500), .3)
save(f"beat_{k}_5.wav", hat(.5, .16, s + 7, True, 7000), .28)
save(f"beat_{k}_6.wav", soft(tone(.5, 160, .18, ((1, 1),), .001, s + 8, .45), 1.5), .58)
x = tone(.25, 1200, .05, ((1, 1),), .0005, s + 9, .7); save(f"beat_{k}_7.wav", room(x, .15, s + 10), .4)
x = [v * (1 - i / (.3 * RATE)) for i, v in enumerate(band(noise(.3, s + 11), 4000, .7))]; x = [v * min(1, (i / RATE) / .2) for i, v in enumerate(x)]
save(f"beat_{k}_8.wav", highpass(x, 2500), .24)
for i, n in enumerate(BASS):
    f = midi(n); x = saw(.7, f, 2400, 260, .08, .35, s + 20 + i, False, .006)
    save(f"beat_{k}_{9 + i}.wav", soft(x, 2.0), .58)
for i, n in enumerate(KEYS):
    f = midi(n); x = saw(1.0, f, 5200, 700, .09, .3, s + 40 + i, True, .004)
    save(f"beat_{k}_{13 + i}.wav", room(x, .3, s + 50 + i, .4, 9000)[:int(1.4 * RATE)], .44)

# ---------------- Island: hand drums, wood and warm bars ----------------
k = "island"; s = 3200
x = tone(.5, 92, .16, ((1, 1), (1.6, .25)), .003, s + 1, .2); mixin(x, [v * e for v, e in zip(band(noise(.06, s + 2), 900, 1.5), env(int(.06 * RATE), .001, .012))], 0, .6)
save(f"beat_{k}_1.wav", soft(x, 1.4), .66)
x = tone(.3, 330, .05, ((1, 1), (1.47, .6), (2.1, .3)), .0008, s + 3); mixin(x, [v * e for v, e in zip(band(noise(.2, s + 4), 3200, 1.2), env(int(.2 * RATE), .0008, .04))], 0, 1.6)
save(f"beat_{k}_2.wav", room(x, .14, s + 5), .55)
save(f"beat_{k}_3.wav", room(clap(.35, 1100, .07, s + 6, .014), .18, s + 7), .5)
save(f"beat_{k}_4.wav", shaker(.14, .03, s + 8, 7500, .012), .3)
x = blank(.5); r = random.Random(s + 9)
for j in range(5): mixin(x, tone(.4, 3800 + 1700 * r.random(), .08, ((1, 1), (1.41, .6), (2.3, .3)), .0005, s + 10 + j), j * .006, .4)
mixin(x, shaker(.3, .08, s + 16, 8000, .005), 0, .7); save(f"beat_{k}_5.wav", x, .28)
save(f"beat_{k}_6.wav", room(tone(.45, 215, .12, ((1, 1), (1.5, .35), (2.2, .15)), .001, s + 17, .08), .12, s + 18), .58)
save(f"beat_{k}_7.wav", room(tone(.25, 980, .035, ((1, 1), (2.6, .5), (4.1, .2)), .0004, s + 19), .14, s + 20), .46)
save(f"beat_{k}_8.wav", shaker(.28, .07, s + 21, 5200, .04), .27)
for i, n in enumerate(BASS):
    f = midi(n + 12); x = tone(.9, f, .32, ((1, 1), (4.0, .35), (9.9, .08)), .001, s + 30 + i)
    save(f"beat_{k}_{9 + i}.wav", room(x, .12, s + 40 + i), .6)
for i, n in enumerate(KEYS):
    f = midi(n); x = tone(1.2, f, .5, ((1, 1), (2.0, .3), (3.0, .22), (4.95, .12), (6.1, .05)), .0012, s + 50 + i)
    save(f"beat_{k}_{13 + i}.wav", room(x, .2, s + 60 + i, .3)[:int(1.5 * RATE)], .46)

# A lesson learned: a short drum fill and a bright chord.
x = blank(1.6)
for j, at in enumerate((0, .09, .18, .27)): mixin(x, tone(.3, 200 - 25 * j, .1, ((1, 1), (1.5, .3)), .001, 3300 + j, .2), at, .5)
for n in (69, 72, 76, 81): mixin(x, fm(1.2, midi(n), 1.0, 1.2, .2, .6, .004, 3310 + n), .38, .35)
save("beat_lesson.wav", room(x, .22, 3320, .3)[:int(1.9 * RATE)], .5)
