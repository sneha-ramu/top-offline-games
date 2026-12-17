#!/usr/bin/env python3
"""Sounds for Target Range, Dolls House, Garden Bloom, Room Makeover and Math Sprint.

Everything is made here from small physical models: struck metal and glass as fading partials, cork, card, cloth and
water as shaped noise, a cat's purr as a slow pulsing growl. Nothing is recorded or copied. Each file is 44.1 kHz mono
16-bit, at most 2 s, with its peak at most .7. Every sound starts from its own seed, so adding one never changes the others.
Run: python3 tools/audio/make_last6_audio.py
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


def click(x, at, loud, sec=.0025, seed=1, bright=.6):
    r = random.Random(seed); s = int(at * RATE); low = 0.0
    for i in range(min(len(x) - s, int(sec * 6 * RATE))):
        t = i / RATE; low += bright * (r.uniform(-1, 1) - low); x[s + i] += loud * low * math.exp(-t / sec)


def thump(x, at, hz, sec, loud, drop=.5):
    s = int(at * RATE); ph = 0.0
    for i in range(min(len(x) - s, int(sec * RATE))):
        t = i / (sec * RATE); f = hz * (1 - drop * t); ph += 2 * math.pi * f / RATE; x[s + i] += loud * math.sin(ph) * (1 - t) ** 2.5


def lowpass(x, hz):
    a = 1 - math.exp(-2 * math.pi * hz / RATE); y = 0.0; out = []
    for v in x: y += a * (v - y); out.append(y)
    return out


def room(x, wet=.14, seed=5):
    out = x[:] + [0.0] * int(.2 * RATE); r = random.Random(seed)
    for k in range(8):
        d = int((.011 + .017 * k + r.uniform(0, .005)) * RATE); g = wet * (.76 ** k) * (1 if k % 2 == 0 else -1)
        for i, v in enumerate(x):
            if i + d < len(out): out[i + d] += v * g
    return lowpass(out, 8000)


hump = lambda a, b: (lambda t: min(1, t / a) * min(1, (1 - t) / b))
die = lambda k: (lambda t: (1 - t) ** k)

# ---------- Target Range ----------
# A toy cork gun: a sharp little pop, the cork's hollow note, a breath of air after.
x = blank(.42); click(x, 0, 1.0, .0018, 3, .8); band(x, .001, .06, lambda t: 1500 - 700 * t, 6, die(3), 1.6, 4); thump(x, .002, 190, .09, .5, .4); band(x, .02, .3, 3800, 1.2, die(2), .12, 5)
save("range_cork.wav", room(x, .1, 6)[:int(.6 * RATE)], .6)
# The scope turning to zoom: three soft detent clicks over a quiet whirr.
x = blank(.42); band(x, 0, .36, lambda t: 1100 + 900 * t, 5, hump(.2, .3), .08, 7)
for k, at in enumerate((.04, .14, .24)): click(x, at, .5 - .08 * k, .0012, 8 + k, .5); tones(x, at, [(2600 + 300 * k, .05, .01)], seed=9 + k)
save("range_zoom.wav", x, .35)
# A tin can hit: bright, slightly out-of-tune ringing modes and a hollow knock.
x = blank(.7); click(x, 0, .8, .002, 11, .7); tones(x, 0, [(812, .5, .16), (1307, .4, .12), (2143, .3, .08), (3390, .2, .05), (4210, .12, .04)], seed=12); thump(x, 0, 260, .06, .4, .3)
save("range_tin.wav", room(x, .12, 13)[:int(.9 * RATE)], .55)
# A cardboard target slapped back on its hinge.
x = blank(.35); click(x, 0, .9, .003, 14, .4); band(x, 0, .09, 520, 2.5, die(3), 1.2, 15); thump(x, 0, 150, .1, .7, .4); band(x, .06, .12, 300, 2, die(2), .3, 16)
save("range_card.wav", room(x, .1, 17)[:int(.5 * RATE)], .55)


# ---------- Dolls House ----------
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



def strike(x, at, hz, loud, fade, seed, parts=(1, 2.0, 3.0, 4.2)):
    tones(x, at, [(hz * k, loud / (1 + i * 1.4), fade / (1 + i * .6)) for i, k in enumerate(parts)], seed=seed)


# Running water: a bright splashy hiss with little bubbling tones.
x = blank(1.6); band(x, 0, 1.55, lambda t: 2600 + 400 * math.sin(t * 40), 1.1, hump(.06, .2), .5, 101)
r = random.Random(102)
for k in range(22): tones(x, .05 + k * .065 + r.uniform(0, .03), [(r.uniform(900, 2200), .06, .025)], seed=103 + k)
save("doll_water.wav", lowpass(x, 9000), .45)
# A pot bubbling: low plops.
x = blank(1.4); r = random.Random(110)
for k in range(14): at = .03 + k * .095 + r.uniform(0, .04); f = r.uniform(180, 360); thump(x, at, f, .07, .5, -.6); click(x, at, .12, .001, 111 + k, .3)
save("doll_bubble.wav", room(x, .12, 112), .5)
# The fridge: a door unsealing, a soft hum and a little bottle clink.
x = blank(1.5); band(x, 0, .12, 700, 2, die(2), .6, 120); thump(x, 0, 120, .15, .5, .3)
tones(x, .1, [(100, .2, .6), (200, .08, .5), (300, .04, .4)], seed=121); tones(x, .55, [(2350, .2, .1), (3460, .1, .07)], seed=122); tones(x, .62, [(2650, .14, .1)], seed=123)
band(x, 1.25, .1, 600, 2, die(2), .5, 124); thump(x, 1.25, 110, .12, .6, .3)
save("doll_fridge.wav", room(x, .1, 125), .5)
# The kitchen clock: tick tock, then a little two-note chime.
x = blank(1.5)
for k in range(4): click(x, .02 + k * .17, .6, .0015, 130 + k, .7 if k % 2 == 0 else .4); tones(x, .02 + k * .17, [(3000 if k % 2 == 0 else 2400, .08, .02)], seed=135 + k)
strike(x, .75, midi(79), .5, .5, 140); strike(x, 1.05, midi(75), .5, .6, 141)
save("doll_cuckoo.wav", room(x, .15, 142), .5)
# Curtains drawn along their rail: a soft cloth swish and rings sliding.
x = blank(.6); band(x, 0, .55, lambda t: 1500 + 2500 * t, .8, hump(.2, .5), .6, 150)
for k in range(5): tones(x, .03 + k * .09, [(4200 + 200 * k, .03, .02)], seed=151 + k)
save("doll_swish.wav", x, .4)
# A lamp's switch.
x = blank(.25); click(x, 0, 1, .0012, 160, .8); tones(x, 0, [(2100, .3, .012), (5200, .1, .006)], seed=161); click(x, .05, .4, .001, 162, .6)
save("doll_click.wav", x, .5)
# A music box: a small, calm tune on bright tines.
x = blank(2.0); tune = [72, 76, 79, 84, 81, 79, 76, 79, 72]
for k, n in enumerate(tune): strike(x, .02 + k * .2, midi(n), .5, .35, 170 + k, (1, 3.9, 9.2))
save("doll_music.wav", room(x, .18, 171)[:int(2.0 * RATE)], .45)
# A bath bubble popping.
x = blank(.3); tones(x, 0, [(700, .4, .03), (1400, .2, .02)], seed=180); click(x, 0, .5, .0008, 181, .9)
save("doll_bloop.wav", x, .45)
# Flowers opening: a rising sparkle.
x = blank(1.0)
for k, n in enumerate([72, 76, 79, 83, 86]): strike(x, k * .08, midi(n), .4, .3, 190 + k, (1, 2.0, 4.0))
band(x, 0, .5, 6000, 2, die(2), .05, 196)
save("doll_bloom.wav", room(x, .16, 197), .4)
# Leaves rustling in the tree.
x = blank(.9); r = random.Random(200)
for k in range(16): band(x, k * .05 + r.uniform(0, .02), .08, r.uniform(2500, 5500), 1.5, die(2), .4, 201 + k)
save("doll_rustle.wav", x, .4)
# The rocking horse creaking on its rockers.
x = blank(1.4)
for k in range(3): band(x, .05 + k * .42, .3, lambda t: 380 + 140 * math.sin(t * 3.14), 8, hump(.3, .4), .8, 210 + k); thump(x, .05 + k * .42, 90, .1, .3, .2)
save("doll_creak.wav", room(x, .12, 214), .45)
# A drum: a soft boom with a skin slap.
x = blank(.7); thump(x, 0, 150, .5, 1, .45); band(x, 0, .08, 1800, 1.5, die(3), .5, 220); tones(x, 0, [(230, .3, .1), (370, .15, .06)], seed=221)
save("doll_drum.wav", room(x, .15, 222), .6)
# A toy guitar strum: six plucked strings, low to high.
x = blank(1.6)
for k, n in enumerate([52, 57, 62, 67, 71, 76]):
    hz = midi(n); s0 = int((.02 + k * .025) * RATE); ln = int(1.0 * RATE); buf = [random.Random(230 + k).uniform(-1, 1) for _ in range(int(RATE / hz))]
    for i in range(min(ln, len(x) - s0)):
        j = i % len(buf); nxt = buf[(j + 1) % len(buf)]; v = buf[j]; buf[j] = .5 * (v + nxt) * .996; x[s0 + i] += v * .5
save("doll_strum.wav", lowpass(x, 5000), .5)
# A toy robot: three friendly beeps.
x = blank(.6)
for k, n in enumerate([84, 88, 91]):
    s0 = int((.02 + k * .15) * RATE)
    for i in range(int(.1 * RATE)): t = i / RATE; x[s0 + i] += .4 * (1 if math.sin(2 * math.pi * midi(n) * t) > 0 else -1) * min(1, i / 200) * min(1, (int(.1 * RATE) - i) / 400)
save("doll_beep.wav", lowpass(x, 3500), .35)
# A toy train whistle: two soft breathy notes.
x = blank(1.0)
for k, (at, sec) in enumerate([(.02, .3), (.38, .5)]):
    tones(x, at, [(midi(79), .3, sec), (midi(83), .25, sec), (midi(86), .15, sec)], attack=.04, seed=240 + k); band(x, at, sec, 2400, 3, hump(.1, .3), .25, 243 + k)
save("doll_toot.wav", room(x, .14, 245), .45)
# A cat's purr: a slow pulsing low rumble.
x = blank(1.6)
voice(x, .02, 1.5, glide((0, 26), (1, 24)), vowels((0, U), (1, U)), hump(.15, .25), .6, 250, .15, am=(24, .7))
save("doll_purr.wav", lowpass(x, 1200), .55)
# Giggles: a few quick bright "hee-hee"s, in three voices.
for v, (f0, seed) in enumerate([(420, 260), (360, 270), (500, 280)]):
    x = blank(.8)
    for k in range(4): voice(x, .02 + k * .13, .1, glide((0, f0 * (1.1 - .05 * k)), (1, f0 * .95)), vowels((0, I), (1, E)), hump(.2, .5), .35, seed + k, .4)
    save(f"doll_giggle_{v}.wav", room(x, .12, seed + 9)[:int(1.0 * RATE)], .45)
# "Wheee!" down the slide.
x = blank(1.1); voice(x, .02, 1.0, glide((0, 380), (.25, 620), (1, 300)), vowels((0, U), (.15, I), (1, I)), hump(.1, .35), .2, 290, .4)
save("doll_whee.wav", room(x, .12, 291)[:int(1.3 * RATE)], .5)

# ---------- Garden Bloom ----------
# A soft, leafy pop as pieces are picked (played higher for each cascade).
x = blank(.35); band(x, 0, .06, lambda t: 1800 - 900 * t, 3, die(2), .8, 300); tones(x, 0, [(midi(76), .35, .06), (midi(88), .12, .04)], seed=301); thump(x, 0, 240, .05, .3, .4)
save("garden_pop.wav", room(x, .1, 302)[:int(.5 * RATE)], .5)
# A special going off: a breezy whoosh with a bright shimmer.
x = blank(.8); band(x, 0, .7, lambda t: 600 + 4000 * t * (1 - t) * 4, 1.2, hump(.25, .6), .8, 310)
for k, n in enumerate([84, 88, 91, 96]): tones(x, .1 + k * .05, [(midi(n), .12, .15)], seed=311 + k)
save("garden_whoosh.wav", room(x, .14, 315), .55)
# Weeds snipped or a stone cracked: a crisp snip and a small crunch.
x = blank(.35); click(x, 0, 1, .0015, 320, .9); tones(x, 0, [(3400, .2, .02)], seed=321); band(x, .02, .12, 900, 1.5, die(3), .6, 322); thump(x, .01, 140, .08, .4, .3)
save("garden_snip.wav", x, .5)
# Pieces settling after a fall: a soft wooden tap.
x = blank(.25); thump(x, 0, 330, .06, .6, .2); band(x, 0, .03, 1200, 3, die(3), .3, 330)
save("garden_land.wav", x, .3)
# A part of the garden returns: a warm, rising chime with a breath of wind.
x = blank(1.9); band(x, 0, 1.6, lambda t: 500 + 900 * t, .8, hump(.4, .5), .15, 340)
for k, n in enumerate([60, 64, 67, 72, 76, 79, 84]): tones(x, k * .12, [(midi(n), .3, .5), (midi(n) * 2, .08, .3)], attack=.01, seed=341 + k)
save("garden_reveal.wav", room(x, .2, 349)[:int(2.0 * RATE)], .5)

# ---------- Room Makeover ----------
# A soft, bright button click as pieces are picked.
x = blank(.35); click(x, 0, .8, .0012, 400, .8); tones(x, 0, [(midi(81), .3, .05), (midi(93), .1, .03)], seed=401); band(x, .005, .05, 2400, 3, die(2), .3, 402)
save("room_pop.wav", room(x, .1, 403)[:int(.5 * RATE)], .5)
# A special: fabric swished through the air with a glitter of bells.
x = blank(.8); band(x, 0, .6, lambda t: 1200 + 3000 * t, 1, hump(.3, .6), .7, 410)
for k, n in enumerate([88, 91, 95, 100]): tones(x, .15 + k * .06, [(midi(n), .1, .12)], seed=411 + k)
save("room_swish.wav", room(x, .14, 415), .5)
# A cardboard box knocked open.
x = blank(.4); thump(x, 0, 120, .12, .8, .3); band(x, 0, .14, 450, 2, die(2), .7, 420); click(x, .03, .4, .002, 421, .5)
save("room_box.wav", room(x, .1, 422), .55)
