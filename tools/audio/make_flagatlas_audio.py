#!/usr/bin/env python3
"""Sounds for Flag Atlas and Picture Riddles, all made here from tones and filtered noise.
flag_right: a bright two-note chime. flag_wrong: a soft low double knock. flag_flap: cloth snapping in the wind.
flag_key: a light key click. flag_round: a short rising fanfare on soft brass. flag_map: paper unfolding.
pic_tile: a wooden tile tap. pic_right: a warm three-note arpeggio with a sparkle. pic_wrong: a gentle wobble down.
44.1 kHz mono 16-bit, at most 2 s, peak at most .7.  Run: python3 tools/audio/make_flagatlas_audio.py
"""
import array, math, pathlib, random, wave
OUT = pathlib.Path(__file__).resolve().parents[2] / "composeApp/src/commonMain/composeResources/files/audio"
RATE = 44100; TAU = 2 * math.pi
midi = lambda n: 440.0 * 2 ** ((n - 69) / 12)

def save(name, x, level):
    assert level <= .7 and len(x) <= 2 * RATE
    peak = max(map(abs, x)) or 1; fade = min(600, len(x) // 5)
    x = [v * min(1, (len(x) - i) / fade) for i, v in enumerate(x)]
    with wave.open(str(OUT / name), "wb") as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(RATE)
        w.writeframes(array.array("h", (int(v / peak * level * 32767) for v in x)).tobytes())
    print(name, round(len(x) / RATE, 2))

def blank(s): return [0.0] * int(s * RATE)
def mixin(x, y, at=0.0, g=1.0):
    s = int(at * RATE)
    for i, v in enumerate(y):
        if s + i < len(x): x[s + i] += v * g
def lowpass(x, hz):
    a = 1 - math.exp(-TAU * hz / RATE); y = 0.0; o = []
    for v in x: y += a * (v - y); o.append(y)
    return o
def band(x, hz, q):
    w = TAU * hz / RATE; r = math.exp(-w / (2 * q)); c1 = 2 * r * math.cos(w); c2 = -r * r; y1 = y2 = 0.0; o = []
    for v in x: y = (1 - r) * v + c1 * y1 + c2 * y2; y2, y1 = y1, y; o.append(y)
    return o
def noise(s, seed): r = random.Random(seed); return [r.uniform(-1, 1) for _ in range(int(s * RATE))]
def bell(s, f, d, parts=((1, 1), (2.76, .35), (5.4, .12)), att=.002):
    n = int(s * RATE); x = [0.0] * n
    for k, a in parts:
        for i in range(n): t = i / RATE; x[i] += a * math.sin(TAU * f * k * t) * min(1, t / att) * math.exp(-t / (d / (1 + .6 * (k - 1))))
    return x
def brass(s, f, d, att=.03):
    n = int(s * RATE); x = []; ph = 0.0; y = 0.0
    for i in range(n):
        t = i / RATE; ph = (ph + f / RATE) % 1; v = 2 * ph - 1
        cut = 900 + 2600 * min(1, t / att) * math.exp(-t / .5); a = 1 - math.exp(-TAU * cut / RATE); y += a * (v - y)
        x.append(y * min(1, t / att) * math.exp(-t / d))
    return x
def room(x, wet=.18, seed=3, tail=.3):
    o = x[:] + [0.0] * int(tail * RATE); r = random.Random(seed)
    for k in range(7):
        dl = int((.013 + .019 * k + r.uniform(0, .004)) * RATE); g = wet * .72 ** k * (1 if k % 2 == 0 else -1)
        for i, v in enumerate(x):
            if i + dl < len(o): o[i + dl] += v * g
    return lowpass(o, 8000)

x = blank(1.1); mixin(x, bell(1, midi(84), .35)); mixin(x, bell(.9, midi(91), .45), .085); save("flag_right.wav", room(x)[:int(1.4 * RATE)], .55)
x = blank(.5)
for j, at in enumerate((0, .11)):
    k = [math.sin(TAU * (150 - 30 * j) * i / RATE) * math.exp(-i / RATE / .05) for i in range(int(.3 * RATE))]
    mixin(x, [a + .3 * b for a, b in zip(k, lowpass(noise(.3, 50 + j), 900))], at, 1)
save("flag_wrong.wav", lowpass(x, 1800), .5)
x = blank(.6)
for j in range(4):
    nz = band(noise(.25, 60 + j), 1400 + 500 * j, .8); e = [math.exp(-i / RATE / .03) * min(1, i / (RATE * .004)) for i in range(len(nz))]
    mixin(x, [a * b for a, b in zip(nz, e)], j * .085, 1 - j * .18)
save("flag_flap.wav", x, .32)
x = band(noise(.07, 70), 3500, 1.5); x = [v * math.exp(-i / RATE / .01) for i, v in enumerate(x)]; mixin(x, bell(.07, 1800, .01, ((1, 1),), .0005), 0, .3)
save("flag_key.wav", x, .35)
x = blank(1.6)
for j, (n, at, d) in enumerate(((67, 0, .2), (72, .13, .2), (76, .26, .25), (79, .42, .7))):
    mixin(x, brass(1.1, midi(n), d), at, .6); mixin(x, brass(1.1, midi(n) * 1.003, d), at, .4)
mixin(x, bell(1.2, midi(91), .5), .42, .25)
save("flag_round.wav", room(x, .22)[:int(1.9 * RATE)], .55)
x = blank(.7)
for j in range(9):
    nz = band(noise(.12, 80 + j), 2500 + 700 * (j % 3), 1.0); mixin(x, [v * math.exp(-i / RATE / .025) for i, v in enumerate(nz)], j * .055 + random.Random(j).uniform(0, .02), .9 - j * .07)
save("flag_map.wav", x, .3)
# Picture Riddles
x = bell(.25, 820, .04, ((1, 1), (2.3, .5), (4.1, .2)), .0004); mixin(x, [v * math.exp(-i / RATE / .006) for i, v in enumerate(band(noise(.05, 90), 2200, 2))], 0, .6)
save("pic_tile.wav", room(x, .1), .42)
x = blank(1.5)
for j, n in enumerate((72, 76, 79, 84)): mixin(x, bell(1.1, midi(n), .5, ((1, 1), (2, .25), (3, .1))), j * .08, .7)
r = random.Random(5)
for j in range(10): mixin(x, bell(.2, midi(96 + r.choice((0, 3, 5, 7, 10, 12))), .06, ((1, 1),), .001), .3 + j * .04, .18)
save("pic_right.wav", room(x, .22)[:int(1.8 * RATE)], .55)
n = int(.45 * RATE); x = []; ph = 0.0
for i in range(n): t = i / RATE; f = 330 * (1 - .25 * t / .45) * (1 + .03 * math.sin(TAU * 11 * t)); ph += TAU * f / RATE; x.append((math.sin(ph) + .3 * math.sin(2 * ph)) * math.exp(-t / .2) * min(1, t / .01))
save("pic_wrong.wav", lowpass(x, 2500), .42)
