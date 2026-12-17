#!/usr/bin/env python3
"""Sounds for Koi Pond: drops, food, a fish gulping and darting, lanterns, lotus flowers, rain and the pond at night.

Everything is made here from bubble resonances, shaped noise and struck-bell models; nothing is recorded or copied.
Each file is 44.1 kHz mono 16-bit, at most 2 s, with its peak at most .7. Every sound starts from its own seed.
Run: python3 tools/audio/make_koipond_audio.py
"""
import array, math, pathlib, random, wave

OUT = pathlib.Path(__file__).resolve().parents[2] / "composeApp/src/commonMain/composeResources/files/audio"
RATE = 44100
midi = lambda n: 440.0 * 2 ** ((n - 69) / 12)


def save(name, x, level, fade_in=0):
    assert level <= .7 and len(x) <= 2 * RATE, name
    peak = max(map(abs, x)) or 1; fade = min(900, len(x) // 4)
    x = [v * min(1, (len(x) - i) / fade) * (min(1, i / fade_in) if fade_in else 1) for i, v in enumerate(x)]
    with wave.open(str(OUT / name), "wb") as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(RATE)
        w.writeframes(array.array("h", (int(v / peak * level * 32767) for v in x)).tobytes())
    print(name, round(len(x) / RATE, 2), "s")


def blank(sec): return [0.0] * int(sec * RATE)


def bubble(x, at, f0, sec, loud=1.0, rise=1.6, seed=1):
    """A drop meeting water rings a little air bubble: a sine whose pitch climbs as it fades (Minnaert resonance)."""
    s = int(at * RATE); n = min(len(x) - s, int(sec * 5 * RATE)); ph = random.Random(seed).random() * 6.28
    for i in range(n):
        t = i / RATE; f = f0 * (1 + rise * t / sec); ph += 2 * math.pi * f / RATE
        x[s + i] += loud * math.sin(ph) * math.exp(-t / sec) * min(1, i / 30)


def tones(x, at, parts, loud=1.0, attack=.0015, rng=None):
    r = rng or random; s = int(at * RATE)
    for hz, amp, fade in parts:
        if hz > RATE * .45: continue
        ph = r.random() * 6.28; w = 2 * math.pi * hz / RATE; d = math.exp(-1 / (fade * RATE)); e = amp * loud
        a = max(1, int(attack * RATE)); n = min(len(x) - s, int(fade * 8 * RATE))
        for i in range(n):
            x[s + i] += e * math.sin(ph + w * i) * (i / a if i < a else 1.0); e *= d


def band(x, at, sec, hz, q, shape, loud=1.0, seed=1):
    r = random.Random(seed); s = int(at * RATE); n = min(len(x) - s, int(sec * RATE)); y1 = y2 = 0.0
    for i in range(n):
        t = i / n; f = hz(t) if callable(hz) else hz; f = min(f, RATE * .45)
        w = 2 * math.pi * f / RATE; rr = math.exp(-w / (2 * q)); c1 = 2 * rr * math.cos(w); c2 = -rr * rr
        y = (1 - rr) * r.uniform(-1, 1) + c1 * y1 + c2 * y2; y2, y1 = y1, y
        x[s + i] += y * shape(t) * loud


def click(x, at, loud, sec=.0025, seed=1, bright=.6):
    r = random.Random(seed); s = int(at * RATE); low = 0.0
    for i in range(min(len(x) - s, int(sec * 6 * RATE))):
        t = i / RATE; low += bright * (r.uniform(-1, 1) - low); x[s + i] += loud * low * math.exp(-t / sec)


def lowpass(x, hz):
    a = 1 - math.exp(-2 * math.pi * hz / RATE); y = 0.0; out = []
    for v in x: y += a * (v - y); out.append(y)
    return out


hump = lambda a, b: (lambda t: min(1, t / a) * min(1, (1 - t) / b))
die = lambda k: (lambda t: (1 - t) ** k)


def room(x, wet=.2, seed=5, tail=.35):
    out = x[:] + [0.0] * int(tail * RATE); r = random.Random(seed)
    for k in range(10):
        d = int((.013 + .023 * k + r.uniform(0, .007)) * RATE); g = wet * (.8 ** k) * (1 if k % 2 == 0 else -1)
        for i, v in enumerate(x):
            if i + d < len(out): out[i + d] += v * g
    return lowpass(out, 6500)


# A finger touches the water: a soft plop, the bubble ringing up in pitch, and a faint wash.
for k in range(4):
    r = random.Random(1000 + k); x = blank(.5)
    click(x, 0, .25, .0008, 1001 + k, .7)
    bubble(x, .004, 520 + 260 * k + 80 * r.random(), .045 + .01 * r.random(), 1, 1.5, 1010 + k)
    bubble(x, .03 + .02 * r.random(), 1300 + 400 * r.random(), .02, .25, 2.0, 1020 + k)
    band(x, 0, .25, 1600, .8, die(3), .12, 1030 + k)
    save(f"pond_drop_{k + 1}.wav", room(x, .22, 1040 + k)[:int(.8 * RATE)], .5)

# Food lands: three little pellets pattering on the surface.
for k in range(2):
    r = random.Random(1100 + k); x = blank(.45)
    for j in range(3 + k):
        t = .02 + j * (.05 + .03 * r.random()); bubble(x, t, 1500 + 900 * r.random(), .012 + .006 * r.random(), .6 + .4 * r.random(), 2.2, 1110 + 10 * k + j)
        click(x, t, .12, .0004, 1130 + 10 * k + j, .9)
    save(f"pond_food_{k + 1}.wav", room(x, .15, 1150 + k)[:int(.7 * RATE)], .36)

# A koi takes a pellet: a round low bloop and a tiny slurp of water.
for k in range(3):
    r = random.Random(1200 + k); x = blank(.4)
    bubble(x, 0, 260 + 70 * k, .05, 1, 1.0, 1201 + k)
    band(x, .01, .08, lambda t: 900 + 1400 * t, 2, hump(.2, .6), .25, 1210 + k)
    bubble(x, .06, 800 + 200 * r.random(), .02, .25, 2, 1220 + k)
    save(f"pond_gulp_{k + 1}.wav", room(x, .18, 1230 + k)[:int(.6 * RATE)], .48)

# A koi darts away: a flick of its tail through the surface, then a few drops falling back.
for k in range(2):
    r = random.Random(1300 + k); x = blank(.7)
    band(x, 0, .22, lambda t: 1200 + 2400 * (1 - t), .9, lambda t: min(1, t / .08) * (1 - t) ** 2, 1, 1301 + k)
    band(x, 0, .12, 420, 1.2, die(2), .5, 1305 + k)
    for j in range(4): bubble(x, .16 + .08 * j + .04 * r.random(), 900 + 900 * r.random(), .015, .3 * r.random() + .15, 2, 1310 + 10 * k + j)
    save(f"pond_splash_{k + 1}.wav", room(x, .2, 1320 + k)[:int(.9 * RATE)], .36)

# A lantern lights: a small warm temple bell, soft at the start so it glows rather than strikes.
for k, n in enumerate((74, 76, 79, 81)):
    r = random.Random(1400 + k); x = blank(1.6); f = midi(n)
    tones(x, 0, ((f, 1, .55), (f * 2.0, .3, .3), (f * 2.76, .18, .2), (f * 5.4, .05, .08), (f * .5, .12, .5)), 1, .012, r)
    save(f"pond_lantern_{k + 1}.wav", room(x, .25, 1410 + k)[:int(1.9 * RATE)], .38)

# A bud rocks open: a soft plucked string; a full flower adds a higher note and a shimmer.
for k, n in enumerate((69, 72, 74, 76)):
    r = random.Random(1500 + k); x = blank(1.2); f = midi(n)
    tones(x, 0, ((f, 1, .35), (f * 2, .5, .2), (f * 3, .25, .12), (f * 4, .12, .07), (f * 5, .06, .05)), 1, .002, r)
    save(f"pond_lotus_{k + 1}.wav", room(x, .22, 1510 + k)[:int(1.5 * RATE)], .4)
x = blank(1.8); r = random.Random(1550)
for i, n in enumerate((69, 76, 81, 88)): tones(x, i * .07, ((midi(n), 1, .5), (midi(n) * 2, .3, .25)), .8 - .12 * i, .003, r)
band(x, .1, 1.2, 6500, 3, lambda t: math.sin(math.pi * t) ** 2, .05, 1551)
save("pond_bloom.wav", room(x, .28, 1552)[:int(2.0 * RATE)], .4)

# Every koi gathered at the finger: a warm swell of bowls.
x = blank(1.9); r = random.Random(1600)
for i, n in enumerate((57, 64, 69, 73)): tones(x, i * .09, ((midi(n), 1, .8), (midi(n) * 2.0, .25, .4), (midi(n) * 2.9, .08, .2)), .7, .06, r)
save("pond_gather.wav", room(x, .3, 1601)[:int(2.0 * RATE)], .38)

# Rain on the pond: a soft hiss and many tiny drops. Fades in and out, so copies that overlap make a steady shower.
x = blank(1.95); r = random.Random(1700)
band(x, 0, 1.95, 2600, .5, lambda t: 1, .5, 1701); band(x, 0, 1.95, 700, .6, lambda t: 1, .35, 1702)
for j in range(70):
    bubble(x, r.random() * 1.9, 1200 + 2600 * r.random(), .006 + .008 * r.random(), .15 + .35 * r.random(), 2.2, 1710 + j)
x = lowpass(x, 7500)
save("pond_rain.wav", x, .22, fade_in=int(.45 * RATE))

# Crickets at night: a few bright trilled chirps.
x = blank(1.7); r = random.Random(1800)
for g, at in enumerate((.05, .55, 1.05)):
    f = 4300 + 150 * r.random()
    for p in range(5):
        s = int((at + p * .045) * RATE)
        for i in range(int(.028 * RATE)):
            t = i / RATE; x[s + i] += math.sin(2 * math.pi * f * t) * math.sin(math.pi * t / .028) * (.7 if g == 1 else 1)
save("pond_cricket.wav", room(x, .15, 1801)[:int(1.95 * RATE)], .16)

# A small bird by day: three quick rising whistles and a trill.
x = blank(1.3); r = random.Random(1900); ph = 0.0
for j, (at, a, b, sec) in enumerate(((.02, 2600, 3900, .09), (.16, 2700, 4100, .08), (.3, 2800, 4300, .08), (.48, 3600, 3000, .3))):
    s = int(at * RATE); n = int(sec * RATE)
    for i in range(n):
        t = i / n; f = a + (b - a) * t + (220 * math.sin(2 * math.pi * 38 * i / RATE) if j == 3 else 0)
        ph += 2 * math.pi * f / RATE; x[s + i] += math.sin(ph) * math.sin(math.pi * t) ** .7
save("pond_bird.wav", room(x, .2, 1901)[:int(1.6 * RATE)], .16)

# A petal settles on the water: barely a touch.
x = blank(.25); bubble(x, 0, 1900, .01, 1, 2.5, 1950); click(x, 0, .1, .0003, 1951, .9)
save("pond_petal.wav", room(x, .12, 1952)[:int(.4 * RATE)], .14)
