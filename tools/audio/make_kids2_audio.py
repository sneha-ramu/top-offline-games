#!/usr/bin/env python3
"""Sounds for Dress the Bear, Car Wash, Train Builder and Bug Hunt.

Everything is made here from shaped noise, struck bodies and a little whistle model; nothing is recorded or copied.
Each file is 44.1 kHz mono 16-bit, at most 2 s, with its peak at most .7, and soft enough for small ears.
Run: python3 tools/audio/make_kids2_audio.py
"""
import array, math, pathlib, random, wave

OUT = pathlib.Path(__file__).resolve().parents[2] / "composeApp/src/commonMain/composeResources/files/audio"
RATE = 44100


def save(name, x, level):
    assert level <= .7 and len(x) <= 2 * RATE, name
    peak = max(map(abs, x)) or 1; fade = min(600, len(x) // 4)
    x = [v * min(1, (len(x) - i) / fade) for i, v in enumerate(x)]
    with wave.open(str(OUT / name), "wb") as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(RATE)
        w.writeframes(array.array("h", (int(v / peak * level * 32767) for v in x)).tobytes())
    print(name, round(len(x) / RATE, 2), "s")


def blank(sec): return [0.0] * int(sec * RATE)


def tones(x, at, parts, loud=1.0, attack=.0015, seed=1):
    """parts: (Hz, loudness, seconds to fade to a third). A struck body: a few fading sines with a soft start."""
    r = random.Random(seed); s = int(at * RATE)
    for hz, amp, fade in parts:
        if hz > RATE * .45: continue
        ph = r.random() * 6.28; w = 2 * math.pi * hz / RATE; d = math.exp(-1 / (fade * RATE)); e = amp * loud
        a = max(1, int(attack * RATE)); n = min(len(x) - s, int(fade * 8 * RATE))
        for i in range(n):
            x[s + i] += e * math.sin(ph + w * i) * (i / a if i < a else 1.0); e *= d


def band(x, at, sec, hz, q, shape, loud=1.0, seed=1):
    """White noise through a resonant band-pass. hz may change with t, 0..1; shape is the loudness over t."""
    r = random.Random(seed); s = int(at * RATE); n = min(len(x) - s, int(sec * RATE)); y1 = y2 = 0.0
    for i in range(n):
        t = i / n; f = hz(t) if callable(hz) else hz; f = min(f, RATE * .45)
        w = 2 * math.pi * f / RATE; rr = math.exp(-w / (2 * q)); c1 = 2 * rr * math.cos(w); c2 = -rr * rr
        y = (1 - rr) * r.uniform(-1, 1) + c1 * y1 + c2 * y2; y2, y1 = y1, y
        x[s + i] += y * shape(t) * loud


def chirp(x, at, sec, f0, f1, loud, shape):
    """A sine that slides from f0 to f1: a tiny bubble or a squeak."""
    s = int(at * RATE); n = min(len(x) - s, int(sec * RATE)); ph = 0.0
    for i in range(n):
        t = i / n; f = f0 + (f1 - f0) * t; ph += 2 * math.pi * f / RATE
        x[s + i] += loud * math.sin(ph) * shape(t)


def click(x, at, loud, sec=.0025, seed=1, bright=.6):
    r = random.Random(seed); s = int(at * RATE); low = 0.0
    for i in range(min(len(x) - s, int(sec * 6 * RATE))):
        t = i / RATE; low += bright * (r.uniform(-1, 1) - low); x[s + i] += loud * low * math.exp(-t / sec)


def lowpass(x, hz):
    a = 1 - math.exp(-2 * math.pi * hz / RATE); y = 0.0; out = []
    for v in x: y += a * (v - y); out.append(y)
    return out


def room(x, wet=.18, seed=5):
    out = x[:] + [0.0] * int(.25 * RATE); r = random.Random(seed)
    for k in range(9):
        d = int((.011 + .019 * k + r.uniform(0, .006)) * RATE); g = wet * (.78 ** k) * (1 if k % 2 == 0 else -1)
        for i, v in enumerate(x):
            if i + d < len(out): out[i + d] += v * g
    return lowpass(out, 7000)


hump = lambda a, b: (lambda t: min(1, t / a) * min(1, (1 - t) / b))
die = lambda k: (lambda t: (1 - t) ** k)

# ---------- Dress the Bear ----------
# The photo booth: a soft shutter, two clicks with a little whirr between them.
x = blank(.5); click(x, .01, 1.0, .004, 11, .5); band(x, .04, .16, lambda t: 1800 + 1600 * t, 3, hump(.2, .3), .25, 12); click(x, .2, .7, .003, 13, .7)
tones(x, .01, [(2400, .15, .02), (3900, .08, .015)], 1, seed=14)
save("dress_shutter.wav", room(x, .1, 15)[:int(.6 * RATE)], .45)
# A twirl of sparkles when the outfit suits the weather.
x = blank(1.0)
for k, hz in enumerate([1568, 1976, 2349, 2637, 3136]):
    tones(x, .02 + k * .07, [(hz, .5, .25), (hz * 2.01, .12, .1)], 1, seed=20 + k)
save("dress_twirl.wav", room(x, .2, 26)[:int(1.2 * RATE)], .38)

# ---------- Car Wash ----------
# The hose: a steady hiss of water with a little flutter.
x = blank(1.2); band(x, 0, 1.2, lambda t: 2600 + 300 * math.sin(t * 40), 1.2, hump(.06, .15), 1, 31); band(x, 0, 1.2, 900, 2, hump(.06, .15), .35, 32)
save("wash_spray.wav", x, .3)
# Soap: soft squishy suds with tiny bubbles popping in them.
x = blank(.8); band(x, 0, .8, 1200, 1.5, hump(.1, .4), .3, 41); r = random.Random(42)
for k in range(26):
    at = r.uniform(0, .7); f = r.uniform(1300, 3200); chirp(x, at, .02 + r.uniform(0, .02), f, f * 1.5, r.uniform(.2, .5), die(2))
save("wash_foam.wav", room(x, .1, 43)[:int(1.0 * RATE)], .34)
# A clean squeak, the way a shiny surface squeaks under a cloth.
x = blank(.35)
s0 = 0
for i in range(int(.3 * RATE)):
    t = i / (.3 * RATE); f = 950 + 420 * t + 30 * math.sin(i / RATE * 2 * math.pi * 31); s0 += 2 * math.pi * f / RATE
    x[i] += (math.sin(s0) + .3 * math.sin(2 * s0) + .12 * math.sin(3 * s0)) * hump(.12, .3)(t)
save("wash_squeak.wav", room(x, .08, 51)[:int(.45 * RATE)], .25)
# The blower: a warm whoosh of air.
x = blank(1.1); band(x, 0, 1.1, lambda t: 380 + 250 * t, .9, hump(.2, .35), 1, 61); band(x, 0, 1.1, 1500, 1, hump(.25, .35), .25, 62)
save("wash_dry.wav", x, .3)
# A polish sparkle: a bright little ting.
x = blank(.7); tones(x, .01, [(2794, .6, .18), (4186, .25, .1), (5588, .1, .06)], 1, seed=71)
save("wash_ting.wav", room(x, .22, 72)[:int(.9 * RATE)], .32)

# ---------- Train Builder ----------
# One puff of steam.
x = blank(.3); band(x, 0, .26, lambda t: 700 - 300 * t, .8, lambda t: min(1, t / .04) * (1 - t) ** 2, 1, 81); click(x, 0, .3, .003, 82, .3)
save("train_chuff.wav", lowpass(x, 3000), .32)
# A toy whistle: two breathy notes sliding up.
x = blank(1.0)
for k, hz in enumerate([740, 932]):
    ph = 0.0; s = int((.02 + k * .38) * RATE); n = int(.42 * RATE); r = random.Random(90 + k)
    for i in range(n):
        t = i / n; f = hz * (1 + .03 * min(1, t * 6)) * (1 + .006 * math.sin(i / RATE * 2 * math.pi * 6)); ph += 2 * math.pi * f / RATE
        x[s + i] += (math.sin(ph) + .25 * math.sin(2 * ph) + .25 * r.uniform(-1, 1) * .4) * hump(.08, .2)(t)
save("train_whistle.wav", room(x, .16, 93)[:int(1.2 * RATE)], .32)
# A wooden track piece clicking into place.
x = blank(.3); click(x, .005, 1, .003, 101, .5); tones(x, .005, [(620, .6, .05), (1380, .3, .03), (2250, .12, .02)], 1, seed=102); click(x, .06, .5, .002, 103, .6)
save("train_click.wav", room(x, .1, 104)[:int(.4 * RATE)], .4)

# ---------- Bug Hunt ----------
# Little wings: a soft flutter as a bug flies off and lands again.
x = blank(.6); r = random.Random(111)
for i in range(int(.55 * RATE)):
    t = i / (.55 * RATE); x[i] += r.uniform(-1, 1) * (.5 + .5 * math.sin(i / RATE * 2 * math.pi * 38)) * hump(.1, .4)(t)
x = lowpass(x, 2200)
save("bug_flutter.wav", x, .22)
# A bug found: a friendly two-note pip.
x = blank(.6); tones(x, .01, [(1319, .6, .12), (2638, .15, .05)], 1, seed=121); tones(x, .11, [(1760, .6, .16), (3520, .15, .06)], 1, seed=122)
save("bug_found.wav", room(x, .18, 123)[:int(.8 * RATE)], .34)
