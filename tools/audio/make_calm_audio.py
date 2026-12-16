#!/usr/bin/env python3
"""Sounds for the calm toys: Bubble Wrap, Wind Chimes, Newton's Cradle, Sand Garden, Fidget Board and Glow Mandala.

Everything is made here from shaped noise, resonant filters and struck-bar, tube and bell models; nothing is recorded or
copied. Each file is 44.1 kHz mono 16-bit, at most 2 s, with its peak at most .7. Every sound starts from its own seed, so
adding one never changes the others.
Run: python3 tools/audio/make_calm_audio.py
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
    """White noise through a resonant band-pass (two-pole). hz and shape may change with t, 0..1."""
    r = random.Random(seed); s = int(at * RATE); n = min(len(x) - s, int(sec * RATE)); y1 = y2 = 0.0
    for i in range(n):
        t = i / n; f = hz(t) if callable(hz) else hz; f = min(f, RATE * .45)
        w = 2 * math.pi * f / RATE; rr = math.exp(-w / (2 * q)); c1 = 2 * rr * math.cos(w); c2 = -rr * rr
        y = (1 - rr) * r.uniform(-1, 1) + c1 * y1 + c2 * y2; y2, y1 = y1, y
        x[s + i] += y * shape(t) * loud


def click(x, at, loud, sec=.0025, seed=1, bright=.6):
    """A very short knock: noise that dies in a few thousandths of a second."""
    r = random.Random(seed); s = int(at * RATE); low = 0.0
    for i in range(min(len(x) - s, int(sec * 6 * RATE))):
        t = i / RATE; low += bright * (r.uniform(-1, 1) - low); x[s + i] += loud * low * math.exp(-t / sec)


def lowpass(x, hz):
    a = 1 - math.exp(-2 * math.pi * hz / RATE); y = 0.0; out = []
    for v in x: y += a * (v - y); out.append(y)
    return out


def mix(*parts):
    n = max(len(p) for p in parts); out = [0.0] * n
    for p in parts:
        for i, v in enumerate(p): out[i] += v
    return out


hump = lambda a, b: (lambda t: min(1, t / a) * min(1, (1 - t) / b))
die = lambda k: (lambda t: (1 - t) ** k)


def room(x, wet=.18, seed=5):
    """A small soft room: a few short echoes, low-passed, so struck things sit in a space instead of a void."""
    out = x[:] + [0.0] * int(.25 * RATE); r = random.Random(seed)
    for k in range(9):
        d = int((.011 + .019 * k + r.uniform(0, .006)) * RATE); g = wet * (.78 ** k) * (1 if k % 2 == 0 else -1)
        for i, v in enumerate(x):
            if i + d < len(out): out[i + d] += v * g
    return lowpass(out, 7000)


# ---------- Bubble Wrap ----------
# A real pop: a sharp burst of air, the little drum of plastic ringing for a moment, and a faint crackle as the film folds.
for k in range(6):
    r = random.Random(100 + k); x = blank(.16)
    click(x, 0, 1.0, .0006 + .0003 * r.random(), 101 + k, .9)
    body = 1400 + 900 * r.random(); band(x, 0, .05, lambda t, b=body: b * (1 - .25 * t), 7 + 5 * r.random(), die(3.5), .9, 110 + k)
    band(x, 0, .02, 5200 + 2000 * r.random(), 2.5, die(2), .5, 120 + k)
    tones(x, .0005, ((body * .52, .12, .010), (body * 1.03, .08, .006)), 1, .0004, r)
    for j in range(2 + k % 3): click(x, .018 + .012 * j + .01 * r.random(), .14 * r.random() + .05, .0005, 130 + k * 7 + j, .95)
    save(f"bwrap_pop_{k + 1}.wav", x, .58)
# Pressing a bubble that is already flat: a soft crinkle of thin plastic.
for k in range(2):
    r = random.Random(140 + k); x = blank(.22)
    for j in range(16):
        t = .19 * (j / 16) ** 1.3 + .01 * r.random(); click(x, t, .25 + .5 * r.random() * (1 - j / 18), .0004, 141 + 20 * k + j, .97)
    band(x, 0, .2, 3800, 1.2, hump(.1, .6), .12, 150 + k)
    save(f"bwrap_crinkle_{k + 1}.wav", x, .26)
# A fresh sheet slides in: a long rustle of film over the table.
x = blank(.62); band(x, 0, .6, lambda t: 1800 + 2600 * t, .9, hump(.25, .55), 1.0, 160)
for j in range(22): r = random.Random(161 + j); click(x, .05 + .5 * r.random(), .3 * r.random(), .0005, 170 + j, .97)
save("bwrap_sheet.wav", x, .26)

# ---------- Calm goals ----------
# A goal reached: three soft bells rising, in the same pentatonic key as the chimes.
x = blank(1.6)
for i, n in enumerate((74, 78, 81)): tones(x, i * .12, ((midi(n), 1, .45), (midi(n) * 2.0, .18, .25), (midi(n) * 3.01, .06, .12)), .8 - .1 * i)
save("calm_goal.wav", room(x)[:int(1.9 * RATE)], .42)
# A level done: a longer climbing run that settles on a warm chord.
x = blank(1.9)
for i, n in enumerate((62, 66, 69, 74, 78, 81)): tones(x, i * .1, ((midi(n), 1, .55), (midi(n) * 2.0, .15, .3), (midi(n) * 3.0, .05, .14)), .75)
for n in (62, 69, 78): tones(x, .62, ((midi(n), 1, .7),), .35)
save("calm_win.wav", room(x)[:int(2.0 * RATE)], .46)

# ---------- Wind Chimes ----------
# D major pentatonic, low to high. Bamboo: a hollow tube knocked by a wooden clapper, warm and short.
PENTA = (62, 64, 66, 69, 71, 74, 76, 78)
for i, n in enumerate(PENTA):
    r = random.Random(200 + i); f = midi(n - 12); x = blank(1.3)
    click(x, 0, .55, .0016, 201 + i, .5)
    tones(x, 0, ((f, 1, .34), (f * 2.01, .42, .2), (f * 3.02, .2, .11), (f * 4.1, .08, .06), (f * .5, .1, .08)), 1, .001, r)
    band(x, 0, .12, f * 2, 6, die(3), .25, 210 + i)
    save(f"chime_bamboo_{i + 1}.wav", room(x, .22, 220 + i)[:int(1.6 * RATE)], .5)
# Metal: a hanging tube struck near its end. Free bar partials, slow fade and a gentle beating.
for i, n in enumerate(PENTA):
    r = random.Random(230 + i); f = midi(n + 12); x = blank(2.0)
    click(x, 0, .25, .0007, 231 + i, .8)
    tones(x, 0, ((f, 1, .75), (f * 1.003, .6, .7), (f * 2.756, .35, .3), (f * 5.404, .14, .12), (f * 8.933, .05, .05)), 1, .0008, r)
    save(f"chime_metal_{i + 1}.wav", x, .4)
# A breeze: air through leaves, swelling and fading.
x = blank(1.9); band(x, 0, 1.9, lambda t: 500 + 500 * math.sin(math.pi * t), .7, lambda t: math.sin(math.pi * t) ** 1.5, 1.0, 240)
band(x, 0, 1.9, lambda t: 3000 + 1500 * t, 1.0, lambda t: math.sin(math.pi * t) ** 2 * .4, .4, 241)
save("chime_breeze.wav", x, .2)

# ---------- Newton's Cradle ----------
# Steel: a hard bright click with a short metallic ring.
for k in range(3):
    r = random.Random(300 + k); x = blank(.32)
    click(x, 0, 1, .0004, 301 + k, .95)
    tones(x, 0, ((3150 + 140 * k, 1, .045), (5230 + 200 * k, .5, .025), (8100, .25, .012), (1890, .2, .02)), .6, .0002, r)
    save(f"cradle_steel_{k + 1}.wav", room(x, .12, 310 + k)[:int(.5 * RATE)], .5)
# Glass: a clear little clink that rings a touch longer.
for k in range(3):
    r = random.Random(320 + k); x = blank(.6)
    click(x, 0, .6, .0003, 321 + k, .97)
    tones(x, 0, ((2480 + 160 * k, 1, .16), (2480 * 2.71 + 90 * k, .35, .07), (2480 * 5.1, .12, .03)), .7, .0002, r)
    save(f"cradle_glass_{k + 1}.wav", room(x, .12, 330 + k)[:int(.8 * RATE)], .42)
# Wood: a soft hollow tock.
for k in range(3):
    r = random.Random(340 + k); x = blank(.3)
    click(x, 0, .8, .0012, 341 + k, .55)
    tones(x, 0, ((760 + 50 * k, 1, .03), (1830 + 60 * k, .35, .015), (380, .2, .02)), .8, .0006, r)
    save(f"cradle_wood_{k + 1}.wav", room(x, .15, 350 + k)[:int(.45 * RATE)], .5)
# Lifting a ball: the strings creak very softly.
x = blank(.25); band(x, 0, .25, lambda t: 900 + 400 * t, 9, hump(.3, .5), 1, 360); save("cradle_lift.wav", x, .14)

# ---------- Sand Garden ----------
# The rake through fine sand: many tiny grains scraping, in a soft band.
for k in range(3):
    r = random.Random(400 + k); x = blank(.42); n = len(x); y1 = y2 = 0.0; env = 0.0
    for i in range(n):
        t = i / n
        if r.random() < .02: env = .5 + .5 * r.random()
        env *= .9985; f = 1500 + 700 * k + 600 * math.sin(math.pi * t); w = 2 * math.pi * f / RATE; rr = math.exp(-w / 1.6)
        y = (1 - rr) * r.uniform(-1, 1) + 2 * rr * math.cos(w) * y1 - rr * rr * y2; y2, y1 = y1, y
        x[i] = y * (.35 + env) * hump(.18, .4)(t)
    band(x, 0, .42, 5200, .8, hump(.2, .5), .15, 410 + k)
    save(f"sand_rake_{k + 1}.wav", x, .3)
# The brush smoothing: a soft airy sweep.
x = blank(.5); band(x, 0, .5, lambda t: 2500 + 1500 * t, .6, hump(.3, .55), 1, 420); save("sand_sweep.wav", x, .2)
# A stone set down in sand: a low soft bump and a crunch of grains.
x = blank(.35); tones(x, 0, ((105, 1, .05), (190, .4, .03)), 1, .004); band(x, 0, .18, 2200, 1, die(2.5), .5, 430)
save("sand_stone.wav", x, .5)
# Moss pressed in: a soft damp pat.
x = blank(.2); band(x, 0, .12, 700, 1.5, die(3), 1, 440); tones(x, 0, ((240, .4, .02),), 1, .003); save("sand_moss.wav", x, .32)
# Saving a garden: a wooden block, then a little bell.
x = blank(1.0); tones(x, 0, ((midi(69) * .5, 1, .05), (midi(69) * 1.5, .3, .02)), .8); click(x, 0, .3, .001, 450, .5)
tones(x, .12, ((midi(81), 1, .5), (midi(81) * 2.0, .2, .2)), .5); save("sand_keep.wav", room(x)[:int(1.2 * RATE)], .4)

# ---------- Fidget Board ----------
# A toggle switch: the lever travels, then snaps home with a crisp double click and a faint spring.
for k, name in enumerate(("fid_toggle_on", "fid_toggle_off")):
    r = random.Random(500 + k); x = blank(.18)
    click(x, 0, .35, .0006, 501 + k, .9); click(x, .009 + .002 * k, 1, .0005, 503 + k, .92)
    tones(x, .009, ((2900 - 300 * k, .4, .012), (5100, .2, .006), (900, .25, .01)), 1, .0002, r)
    save(f"{name}.wav", room(x, .1, 505 + k)[:int(.3 * RATE)], .5)
# A push button: a soft thock going down, a lighter tick coming back up.
x = blank(.12); click(x, 0, 1, .0012, 510, .5); tones(x, 0, ((420, 1, .018), (1350, .4, .008)), .7, .0005); save("fid_button_down.wav", room(x, .1, 511)[:int(.25 * RATE)], .5)
x = blank(.1); click(x, 0, .6, .0006, 512, .85); tones(x, 0, ((2200, .5, .006),), .5, .0002); save("fid_button_up.wav", x, .32)
# A dial notch: a tiny crisp tick.
for k in range(2):
    x = blank(.06); click(x, 0, 1, .0003, 520 + k, .95); tones(x, 0, ((4100 + 500 * k, .5, .004),), .6, .0001); save(f"fid_dial_{k + 1}.wav", x, .3)
# A slider notch: a softer, duller tick.
x = blank(.07); click(x, 0, 1, .0007, 530, .7); tones(x, 0, ((1700, .4, .006),), .5, .0002); save("fid_slide.wav", x, .26)
# A pen clicker: the classic two-part click.
x = blank(.16); click(x, 0, 1, .0004, 540, .95); tones(x, 0, ((3600, .5, .008),), .8, .0001); click(x, .045, .7, .0004, 541, .95)
tones(x, .045, ((2700, .4, .007),), .7, .0001); save("fid_pen.wav", room(x, .1, 542)[:int(.3 * RATE)], .5)
# A mechanical key: a deep thock with a little spring ping.
x = blank(.2); click(x, 0, 1, .0015, 550, .45); tones(x, 0, ((240, 1, .03), (560, .5, .02), (2300, .15, .01)), .9, .0008)
band(x, .004, .05, 3600, 8, die(3), .08, 551); save("fid_key.wav", room(x, .12, 552)[:int(.35 * RATE)], .52)
# A rocker switch: chunky and plastic.
x = blank(.14); click(x, 0, 1, .001, 560, .7); tones(x, 0, ((1100, 1, .012), (2600, .3, .006), (520, .3, .015)), .8, .0003)
save("fid_rocker.wav", room(x, .1, 561)[:int(.3 * RATE)], .5)
# The spinner: ball bearings whirring, slowing down.
x = blank(1.8); n = len(x); ph = 0.0; r = random.Random(570); y1 = y2 = 0.0
for i in range(n):
    t = i / n; rate = 38 * (1 - t) ** 1.4 + 3; ph += 2 * math.pi * rate / RATE
    w = 2 * math.pi * 2600 / RATE; rr = math.exp(-w / 6); y = (1 - rr) * r.uniform(-1, 1) + 2 * rr * math.cos(w) * y1 - rr * rr * y2; y2, y1 = y1, y
    x[i] = y * (.55 + .45 * math.sin(ph)) * min(1, t * 30) * (1 - t) ** .8
save("fid_spin.wav", x, .22)

# ---------- Glow Mandala ----------
# Soft glassy notes that bloom slowly and fade, one for each ring of the mandala.
for i, n in enumerate(PENTA):
    r = random.Random(600 + i); f = midi(n + 12); x = blank(1.9); s = len(x)
    for k, (ratio, amp) in enumerate(((1, 1), (2.0, .22), (3.0, .07), (1.002, .5))):
        ph = r.random() * 6.28; w = 2 * math.pi * f * ratio / RATE
        for j in range(s):
            t = j / RATE; x[j] += amp * math.sin(ph + w * j) * min(1, t / .06) * math.exp(-t / .55)
    save(f"mandala_note_{i + 1}.wav", room(x, .25, 610 + i)[:int(2.0 * RATE)], .3)
# A picture kept in the gallery: a soft shimmer that opens up.
x = blank(1.6)
for i, n in enumerate((78, 81, 83, 86, 90)): tones(x, i * .07, ((midi(n), 1, .5), (midi(n) * 2.0, .12, .2)), .5)
band(x, 0, 1.2, lambda t: 5000 + 3000 * t, .7, lambda t: math.sin(math.pi * t) * .3, .2, 620)
save("mandala_keep.wav", room(x)[:int(1.8 * RATE)], .36)
