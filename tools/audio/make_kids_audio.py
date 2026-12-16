#!/usr/bin/env python3
"""Sounds for the little children's toys: Colouring Book, Jigsaw, ABC Trace, Animal Piano, Shape Sorter and Memory Zoo.

Everything is made here: animal voices from a small voice model (a buzzing throat shaped by mouth resonances, the way
speech is made), toy piano and xylophone notes from struck-bar models, and wax, card, wood and paper from shaped noise.
Nothing is recorded or copied. Each file is 44.1 kHz mono 16-bit, at most 2 s, with its peak at most .7. Every sound
starts from its own seed, so adding one never changes the others. Everything is soft: these are for small ears.
Run: python3 tools/audio/make_kids_audio.py
"""
import array, math, pathlib, random, wave

OUT = pathlib.Path(__file__).resolve().parents[2] / "composeApp/src/commonMain/composeResources/files/audio"
RATE = 44100
midi = lambda n: 440.0 * 2 ** ((n - 69) / 12)


def save(name, x, level):
    assert level <= .7 and len(x) <= 2 * RATE, name
    peak = max(map(abs, x)) or 1; fade = min(600, len(x) // 4)
    x = [v * min(1, (len(x) - i) / fade) for i, v in enumerate(x)]
    with wave.open(str(OUT / name), "wb") as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(RATE)
        w.writeframes(array.array("h", (int(v / peak * level * 32767) for v in x)).tobytes())
    print(name, round(len(x) / RATE, 2), "s")


def blank(sec): return [0.0] * int(sec * RATE)


def tones(x, at, parts, loud=1.0, attack=.0015, rng=None):
    """parts: (Hz, loudness, seconds to fade to a third). A struck body: a few fading sines with a soft start."""
    r = rng or random; s = int(at * RATE)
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


def room(x, wet=.18, seed=5):
    out = x[:] + [0.0] * int(.25 * RATE); r = random.Random(seed)
    for k in range(9):
        d = int((.011 + .019 * k + r.uniform(0, .006)) * RATE); g = wet * (.78 ** k) * (1 if k % 2 == 0 else -1)
        for i, v in enumerate(x):
            if i + d < len(out): out[i + d] += v * g
    return lowpass(out, 7000)


def voice(x, at, sec, f0, formants, env, breath=.05, seed=1, tilt=.35, vib=(0, 0), trem=(0, 0), jitter=0.0, am=(0, 0)):
    """A throat and a mouth. f0(t): the buzz in Hz; formants(t): [(Hz, width, gain)], the mouth's resonances; env(t): loudness.
    The buzz is a soft-edged sawtooth (made smooth at each jump), tilted down like a real throat, plus a little breath."""
    r = random.Random(seed); s = int(at * RATE); n = min(len(x) - s, int(sec * RATE)); ph = 0.0; low = 0.0
    k = len(formants(0)); ys = [[0.0, 0.0] for _ in range(k)]; jit = 1.0
    for i in range(n):
        t = i / n; tt = i / RATE
        f = f0(t) * (1 + vib[1] * math.sin(2 * math.pi * vib[0] * tt))
        if jitter and i % 220 == 0: jit = 1 + r.uniform(-jitter, jitter)
        f *= jit; dt = f / RATE; ph += dt
        if ph >= 1: ph -= 1
        saw = 2 * ph - 1
        # Smooth the jump so the buzz is not harsh.
        if ph < dt: q = ph / dt; saw -= q + q - q * q - 1
        elif ph > 1 - dt: q = (ph - 1) / dt; saw -= q * q + q + q + 1
        low += tilt * (saw - low)
        src = low + breath * r.uniform(-1, 1)
        if am[1]: src *= 1 - am[1] * (.5 + .5 * math.cos(2 * math.pi * am[0] * tt))
        if trem[1]: src *= 1 - trem[1] * (.5 + .5 * math.sin(2 * math.pi * trem[0] * tt))
        out = 0.0
        for j, (hz, bw, g) in enumerate(formants(t)):
            rr = math.exp(-math.pi * bw / RATE); c1 = 2 * rr * math.cos(2 * math.pi * min(hz, RATE * .45) / RATE); c2 = -rr * rr
            y = (1 - rr) * src + c1 * ys[j][0] + c2 * ys[j][1]; ys[j][1] = ys[j][0]; ys[j][0] = y; out += y * g
        x[s + i] += out * env(t)


def glide(*pts):
    """A value that moves through (t, v) points in straight lines."""
    def f(t):
        for (a, va), (b, vb) in zip(pts, pts[1:]):
            if t <= b: return va + (vb - va) * ((t - a) / (b - a) if b > a else 1)
        return pts[-1][1]
    return f


def vowels(*pts):
    """Mouth shapes over time: (t, [(Hz, width, gain)...]) points, blended in straight lines."""
    def f(t):
        for (a, va), (b, vb) in zip(pts, pts[1:]):
            if t <= b:
                k = (t - a) / (b - a) if b > a else 1
                return [(p[0] + (q[0] - p[0]) * k, p[1] + (q[1] - p[1]) * k, p[2] + (q[2] - p[2]) * k) for p, q in zip(va, vb)]
        return pts[-1][1]
    return f


A = [(800, 110, 1), (1250, 130, .55), (2600, 200, .18)]
O = [(480, 90, 1), (850, 110, .45), (2500, 200, .1)]
U = [(330, 80, 1), (780, 100, .3), (2300, 200, .06)]
I = [(320, 80, 1), (2200, 160, .4), (2900, 200, .2)]
E = [(500, 90, 1), (1850, 140, .45), (2600, 200, .2)]
M = [(260, 70, 1), (1000, 300, .05), (2300, 300, .02)]

# ---------- Animal voices: the order matches TotAnimals in TotKit.kt ----------
# Cat: a rising, then falling "mi-a-ow".
x = blank(.85); voice(x, .02, .78, glide((0, 470), (.35, 760), (.75, 600), (1, 430)), vowels((0, I), (.4, A), (1, U)), hump(.12, .35), .04, 10, .4)
save("tot_voice_0.wav", room(x, .12, 11)[:int(1.1 * RATE)], .5)
# Dog: two friendly woofs.
x = blank(.75)
for k, at in enumerate((.02, .34)):
    voice(x, at, .2, glide((0, 280 - 20 * k), (1, 170)), vowels((0, U), (.25, A), (1, O)), hump(.06, .7), .3, 20 + k, .45)
save("tot_voice_1.wav", room(x, .14, 21)[:int(1.0 * RATE)], .55)
# Cow: a long, low "mmmooo".
x = blank(1.4); voice(x, .02, 1.3, glide((0, 100), (.3, 122), (1, 92)), vowels((0, M), (.25, U), (.5, O), (.9, O), (1, M)), hump(.18, .3), .06, 30, .25, vib=(4.5, .015))
save("tot_voice_2.wav", room(x, .15, 31)[:int(1.6 * RATE)], .55)
# Pig: two snuffly oinks.
x = blank(.7)
for k, at in enumerate((.02, .3)):
    voice(x, at, .22, glide((0, 150), (1, 120)), vowels((0, O), (.5, I), (1, U)), hump(.1, .5), .45, 40 + k, .3, jitter=.18)
    band(x, at, .2, 900, 2, hump(.05, .6), .15, 42 + k)
save("tot_voice_3.wav", room(x, .12, 43)[:int(.95 * RATE)], .5)
# Duck: two nasal quacks.
x = blank(.6)
nasal = [(950, 140, 1), (1650, 160, .8), (2800, 250, .3), (1150, 60, .6)]
for k, at in enumerate((.02, .27)):
    voice(x, at, .2, glide((0, 420), (1, 300)), vowels((0, nasal), (1, [(800, 140, 1), (1500, 160, .7), (2700, 250, .3), (1100, 60, .5)])), hump(.05, .5), .12, 50 + k, .7)
save("tot_voice_4.wav", room(x, .12, 52)[:int(.85 * RATE)], .45)
# Sheep: a wobbly "baa".
x = blank(1.0); voice(x, .02, .9, glide((0, 300), (1, 265)), vowels((0, M), (.08, A), (1, A)), hump(.1, .35), .08, 60, .45, vib=(8, .05), trem=(9, .55))
save("tot_voice_5.wav", room(x, .15, 61)[:int(1.25 * RATE)], .5)
# Frog: "rib-bit", a quick bubbling croak.
x = blank(.62)
for k, (at, d) in enumerate(((.02, .16), (.25, .2))):
    voice(x, at, d, glide((0, 190), (1, 160)), vowels((0, [(600, 200, 1), (1400, 250, .5), (2400, 300, .1)]), (1, [(500, 200, 1), (1300, 250, .5), (2300, 300, .1)])), hump(.1, .3), .05, 70 + k, .5, am=(34, .9))
save("tot_voice_6.wav", room(x, .12, 72)[:int(.85 * RATE)], .5)
# Lion: a soft, sleepy roar (never a scary one).
x = blank(1.2); voice(x, .02, 1.1, glide((0, 95), (.3, 110), (1, 78)), vowels((0, O), (.3, A), (1, O)), hump(.25, .5), .5, 80, .22, jitter=.12)
save("tot_voice_7.wav", room(x, .2, 81)[:int(1.45 * RATE)], .45)
# Elephant: a cheerful little trumpet.
x = blank(1.0); voice(x, .02, .9, glide((0, 430), (.3, 680), (.7, 620), (1, 520)), vowels((0, [(600, 100, 1), (1150, 120, .9), (2400, 180, .6), (3400, 250, .3)]), (1, [(650, 100, 1), (1200, 120, .9), (2500, 180, .6), (3500, 250, .3)])), hump(.12, .4), .06, 90, .85, vib=(6, .025))
save("tot_voice_8.wav", room(x, .16, 91)[:int(1.25 * RATE)], .42)
# Owl: "hoo, hoo".
x = blank(1.0)
for k, at in enumerate((.02, .45)):
    tones(x, at, ((390 - 15 * k, 1, .25), (780, .06, .1)), 1, .05)
    band(x, at, .3, 400, 3, hump(.3, .6), .2, 100 + k)
y = blank(1.0)
for k, at in enumerate((.02, .45)):
    s = int(at * RATE)
    for i in range(int(.32 * RATE)):
        t = i / (.32 * RATE); y[s + i] = math.sin(2 * math.pi * (390 - 15 * k - 30 * t) * i / RATE) * math.sin(math.pi * t) ** 1.5
x = [a * .2 + b for a, b in zip(x, y)]
save("tot_voice_9.wav", room(x, .2, 102)[:int(1.25 * RATE)], .45)
# Bunny: two tiny squeaks and a sniff.
x = blank(.6)
for k, at in enumerate((.02, .16)):
    voice(x, at, .09, glide((0, 1300), (.5, 1650), (1, 1450)), vowels((0, [(1500, 200, 1), (3000, 300, .3)]), (1, [(1700, 200, 1), (3200, 300, .3)])), hump(.2, .4), .1, 110 + k, .8)
band(x, .34, .18, 4500, 1.2, hump(.3, .5), .15, 112); band(x, .42, .14, 4200, 1.2, hump(.3, .5), .12, 113)
save("tot_voice_10.wav", room(x, .1, 114)[:int(.8 * RATE)], .4)
# Bear: a warm, happy "hmmm-ohh".
x = blank(1.0); voice(x, .02, .9, glide((0, 120), (.4, 140), (1, 100)), vowels((0, M), (.4, O), (1, U)), hump(.2, .4), .25, 120, .25, jitter=.06)
save("tot_voice_11.wav", room(x, .18, 121)[:int(1.25 * RATE)], .5)
# Monkey: "ooh ooh aah aah".
x = blank(1.0)
for k in range(4):
    v = U if k < 2 else A; voice(x, .02 + k * .2, .15, glide((0, 450 + 90 * k), (1, 520 + 90 * k)), vowels((0, v), (1, v)), hump(.2, .4), .1, 130 + k, .45)
save("tot_voice_12.wav", room(x, .14, 135)[:int(1.2 * RATE)], .45)
# Penguin: a happy rattling "brraa".
x = blank(.8); voice(x, .02, .7, glide((0, 320), (.5, 380), (1, 300)), vowels((0, O), (.3, A), (1, A)), hump(.1, .4), .15, 140, .5, am=(16, .8))
save("tot_voice_13.wav", room(x, .14, 141)[:int(1.0 * RATE)], .45)
# Fox: two light yips.
x = blank(.6)
for k, at in enumerate((.02, .24)):
    voice(x, at, .13, glide((0, 820 - 40 * k), (1, 600)), vowels((0, E), (1, A)), hump(.1, .5), .2, 150 + k, .5)
save("tot_voice_14.wav", room(x, .12, 152)[:int(.85 * RATE)], .45)
# Chick: "cheep cheep cheep".
x = blank(.7)
for k in range(3):
    s = int((.02 + k * .19) * RATE); n = int(.1 * RATE); ph = 0.0
    for i in range(n):
        t = i / n; f = 2900 + 1300 * math.sin(math.pi * min(1, t * 1.4)) - 300 * t; ph += 2 * math.pi * f / RATE
        x[s + i] += (math.sin(ph) + .15 * math.sin(2 * ph)) * math.sin(math.pi * t) ** .8
save("tot_voice_15.wav", room(x, .1, 160)[:int(.9 * RATE)], .38)

# ---------- Toy piano: a felt hammer on short tuned rods in a little wooden box ----------
for n in range(60, 77):
    r = random.Random(300 + n); f = midi(n); x = blank(1.6)
    click(x, 0, .25, .002, 301 + n, .35)
    # The two strings of each note start together, so every key is as loud as the next.
    tones(x, 0, ((f, 1, .55),), 1, .002, random.Random(5)); tones(x, 0, ((f * 1.002, .45, .5),), 1, .002, random.Random(5))
    tones(x, 0, ((f * 2.0, .32, .22), (f * 3.01, .12, .1), (f * 4.17, .06, .05), (f * 6.3, .02, .03)), 1, .002, r)
    tones(x, 0, ((f * .5, .06, .08),), 1, .004, r)
    save(f"tot_key_{n}.wav", room(x, .2, 320 + n)[:int(1.9 * RATE)], .5)

# ---------- Xylophone notes for tracing: C major pentatonic, rising ----------
for i, n in enumerate((72, 74, 76, 79, 81, 84, 86, 88)):
    r = random.Random(400 + i); f = midi(n); x = blank(.7)
    click(x, 0, .35, .0012, 401 + i, .5)
    tones(x, 0, ((f, 1, .16), (f * 3.93, .22, .05), (f * 9.4, .05, .015)), 1, .0008, r)
    save(f"tot_tone_{i + 1}.wav", room(x, .16, 410 + i)[:int(.9 * RATE)], .38)

# ---------- Praise ----------
# A star: three high bells and a sparkle.
x = blank(1.1)
for i, n in enumerate((88, 91, 96)): tones(x, i * .07, ((midi(n), 1, .3), (midi(n) * 2.76, .12, .08)), .8 - .15 * i)
band(x, .05, .7, lambda t: 7000 + 2000 * t, .8, lambda t: math.sin(math.pi * t) * .25, .2, 500)
save("tot_star.wav", room(x, .2, 501)[:int(1.3 * RATE)], .34)
# Well done: a quick climbing xylophone run and a warm chord.
x = blank(1.6)
for i, n in enumerate((72, 76, 79, 84)): tones(x, i * .08, ((midi(n), 1, .2), (midi(n) * 3.93, .18, .05)), .8); click(x, i * .08, .2, .001, 510 + i, .5)
for n in (72, 79, 84, 88): tones(x, .36, ((midi(n), 1, .6), (midi(n) * 2.0, .2, .25)), .35)
band(x, .3, .9, lambda t: 6000 + 3000 * t, .7, lambda t: math.sin(math.pi * t) * .2, .15, 515)
save("tot_yay.wav", room(x, .2, 516)[:int(1.9 * RATE)], .46)
# All done: a longer run over two octaves that blooms into a chord with a shimmer.
x = blank(1.95)
for i, n in enumerate((60, 64, 67, 72, 76, 79, 84)): tones(x, i * .07, ((midi(n), 1, .22), (midi(n) * 3.93, .15, .05)), .75); click(x, i * .07, .18, .001, 520 + i, .5)
for n in (60, 67, 72, 76, 84): tones(x, .52, ((midi(n), 1, .8), (midi(n) * 2.0, .25, .3), (midi(n) * 3.0, .06, .12)), .32)
band(x, .45, 1.3, lambda t: 5000 + 4000 * t, .6, lambda t: math.sin(math.pi * t) ** 1.5 * .3, .2, 530)
save("tot_tada.wav", room(x, .22, 531)[:int(2.0 * RATE)], .48)

# ---------- Colouring Book ----------
# Wax on paper: a scratchy little scribble going back and forth.
for k in range(3):
    r = random.Random(600 + k); x = blank(.34); n = len(x); y1 = y2 = 0.0; g = 0.0
    for i in range(n):
        t = i / n; f = 2600 + 900 * k + 800 * math.sin(2 * math.pi * 3 * t)
        w = 2 * math.pi * f / RATE; rr = math.exp(-w / 1.4); y = (1 - rr) * r.uniform(-1, 1) + 2 * rr * math.cos(w) * y1 - rr * rr * y2; y2, y1 = y1, y
        if r.random() < .015: g = .6 + .4 * r.random()
        g *= .997; x[i] = y * (.4 + g) * (.55 + .45 * abs(math.sin(2 * math.pi * (5 + k) * t))) * hump(.12, .3)(t)
    save(f"tot_crayon_{k + 1}.wav", x, .2)
# Paint pouring in: a round "bloop".
for k in range(3):
    r = random.Random(620 + k); x = blank(.42); n = int(.2 * RATE); ph = 0.0; base = 240 * 2 ** (k * 3 / 12)
    for i in range(n):
        t = i / n; f = base * (1 + 1.6 * t ** .7); ph += 2 * math.pi * f / RATE; x[i] += (math.sin(ph) + .2 * math.sin(2 * ph)) * math.sin(math.pi * min(1, t * 1.15)) ** 1.2
    band(x, .02, .2, 1800, 1.5, die(3), .25, 621 + k)
    save(f"tot_fill_{k + 1}.wav", room(x, .15, 622 + k)[:int(.6 * RATE)], .4)
# A sticker: peeled off the sheet, then patted down.
x = blank(.42); band(x, 0, .16, lambda t: 1500 + 5000 * t, 1.2, hump(.3, .3), .6, 640)
click(x, .2, 1, .003, 641, .3); tones(x, .2, ((180, 1, .03), (420, .3, .015)), .8, .002)
save("tot_sticker.wav", room(x, .12, 642)[:int(.6 * RATE)], .45)
# A new page: paper turning over.
x = blank(.6); band(x, 0, .55, lambda t: 1200 + 3800 * t, .8, hump(.2, .5), 1, 650)
for j in range(10): rr = random.Random(651 + j); click(x, .08 + .4 * rr.random(), .25 * rr.random(), .0006, 660 + j, .95)
save("tot_page.wav", x, .24)
# Kept in the gallery: a little camera-like double bell.
x = blank(1.0); tones(x, 0, ((midi(79), 1, .35), (midi(79) * 2.0, .2, .15)), .7); tones(x, .11, ((midi(84), 1, .45), (midi(84) * 2.0, .2, .2)), .7)
save("tot_keep.wav", room(x)[:int(1.2 * RATE)], .38)

# ---------- Jigsaw ----------
# Picking up a thick card piece.
x = blank(.18); click(x, 0, .6, .0015, 700, .4); band(x, .01, .1, 1400, 1.2, die(2), .25, 701); save("tot_lift.wav", x, .3)
# A piece snapping home: a crisp card click on top of a soft magnetic thunk.
for k in range(3):
    r = random.Random(710 + k); x = blank(.35)
    click(x, 0, 1, .0007, 711 + k, .9); tones(x, 0, ((150 + 12 * k, 1, .05), (330 + 20 * k, .5, .03), (2300 + 200 * k, .15, .01)), .9, .001, r)
    save(f"tot_snap_{k + 1}.wav", room(x, .14, 720 + k)[:int(.5 * RATE)], .5)
# Put down somewhere else: a soft pat on the table.
x = blank(.15); click(x, 0, .7, .002, 730, .3); tones(x, 0, ((210, .5, .02),), 1, .002); save("tot_pat.wav", x, .3)
# The pieces tumble out of the box.
x = blank(.9)
for j in range(14):
    rr = random.Random(740 + j); t = .05 + .7 * rr.random(); click(x, t, .3 + .5 * rr.random(), .0012, 750 + j, .5)
    tones(x, t, ((300 + 300 * rr.random(), .3, .02),), .6, .001, rr)
band(x, 0, .8, 1200, .8, hump(.2, .5), .15, 770)
save("tot_tumble.wav", room(x, .14, 771)[:int(1.1 * RATE)], .38)

# ---------- Shape Sorter ----------
# Picking a wooden shape up off the floor.
x = blank(.14); click(x, 0, .8, .001, 800, .55); tones(x, 0, ((900, .5, .015), (2100, .2, .007)), .8, .0006); save("tot_pick.wav", x, .32)
# A wooden shape dropping through its hole: a hollow tock and a little rattle in the box.
for k in range(3):
    r = random.Random(810 + k); x = blank(.5)
    click(x, 0, 1, .0012, 811 + k, .5); tones(x, 0, ((520 + 60 * k, 1, .05), (1250 + 90 * k, .4, .02), (260 + 30 * k, .5, .06)), .9, .0006, r)
    for j in range(3): t = .09 + .06 * j + .02 * r.random(); click(x, t, .35 / (j + 1), .001, 820 + 3 * k + j, .5); tones(x, t, ((700 + 80 * j, .25 / (j + 1), .015),), 1, .0005, r)
    save(f"tot_plonk_{k + 1}.wav", room(x, .2, 830 + k)[:int(.7 * RATE)], .5)
# The wrong hole: a springy, friendly "boing".
x = blank(.6); n = len(x); ph = 0.0
for i in range(n):
    t = i / n; f = 190 * (1 + .35 * t) * (1 + .12 * math.sin(2 * math.pi * 16 * i / RATE) * (1 - t)); ph += 2 * math.pi * f / RATE
    x[i] = (math.sin(ph) + .25 * math.sin(2 * ph)) * min(1, t * 60) * (1 - t) ** 1.6
save("tot_boing.wav", x, .4)
# The truck: two squeaky honks, then a little engine putters away.
x = blank(1.9)
for k, at in enumerate((.02, .22)):
    voice(x, at, .14, glide((0, 360), (1, 350)), vowels((0, [(800, 140, 1), (1600, 180, .8), (2500, 250, .4)]), (1, [(800, 140, 1), (1600, 180, .8), (2500, 250, .4)])), hump(.15, .3), .04, 900 + k, .8)
s = int(.45 * RATE); n = int(1.4 * RATE); ph = 0.0; r = random.Random(905); y = 0.0
for i in range(n):
    t = i / n; rate = 11 + 12 * t; ph += rate / RATE
    if ph >= 1: ph -= 1
    puff = math.exp(-ph * 9); y += .25 * (r.uniform(-1, 1) - y)
    x[s + i] += (y * 1.5 + .6 * math.sin(2 * math.pi * 70 * i / RATE)) * puff * min(1, t * 6) * (1 - t) ** 1.2
save("tot_truck.wav", room(x, .12, 906)[:int(2.0 * RATE)], .42)

# ---------- Memory Zoo ----------
# A card turning over: a quick swish and a light tap.
x = blank(.2); band(x, 0, .09, lambda t: 2200 + 3000 * t, 1, hump(.3, .4), .7, 1000); click(x, .085, .5, .0008, 1001, .8); save("tot_flip.wav", x, .3)
# Turning back: softer and lower.
x = blank(.18); band(x, 0, .1, lambda t: 3500 - 1800 * t, 1, hump(.3, .4), .5, 1010); click(x, .095, .3, .001, 1011, .6); save("tot_unflip.wav", x, .22)
# A pair found: two bright bells.
x = blank(1.0); tones(x, 0, ((midi(84), 1, .35), (midi(84) * 2.76, .12, .1)), .7); tones(x, .1, ((midi(91), 1, .45), (midi(91) * 2.76, .12, .1)), .7)
save("tot_pair.wav", room(x)[:int(1.2 * RATE)], .38)
