#!/usr/bin/env python3
"""Sounds for the second set of little children's games: Balloon Pop, Dino Dig, Pizza Chef, Spot the Difference,
Pop Tray and Domino Cascade.

Everything is made here from shaped noise, resonant filters and struck-body models; nothing is recorded or copied.
Each file is 44.1 kHz mono 16-bit, at most 2 s, with its peak at most .7. Every sound starts from its own seed, so
adding one never changes the others. Everything is soft: these are for small ears.
Run: python3 tools/audio/make_toybox_audio.py            (all games)
     python3 tools/audio/make_toybox_audio.py balloon    (one game: balloon, dino, pizza, spot, tray, domino)
"""
import array, math, pathlib, random, sys, wave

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


def sweep(x, at, sec, hz, shape, loud=1.0, harm=(1.0,)):
    """A tone whose pitch moves: hz(t) and shape(t) over t in 0..1; harm gives the loudness of each overtone."""
    s = int(at * RATE); n = min(len(x) - s, int(sec * RATE)); ph = 0.0
    for i in range(n):
        t = i / n; ph += 2 * math.pi * hz(t) / RATE
        x[s + i] += loud * shape(t) * sum(a * math.sin(ph * (k + 1)) for k, a in enumerate(harm))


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


def highpass(x, hz):
    return [a - b for a, b in zip(x, lowpass(x, hz))]


hump = lambda a, b: (lambda t: min(1, t / a) * min(1, (1 - t) / b))
die = lambda k: (lambda t: (1 - t) ** k)


def room(x, wet=.18, seed=5):
    out = x[:] + [0.0] * int(.25 * RATE); r = random.Random(seed)
    for k in range(9):
        d = int((.011 + .019 * k + r.uniform(0, .006)) * RATE); g = wet * (.78 ** k) * (1 if k % 2 == 0 else -1)
        for i, v in enumerate(x):
            if i + d < len(out): out[i + d] += v * g
    return lowpass(out, 7000)


# ==================== BALLOON POP ====================
def balloon():
    # A rubber balloon popping: a sharp crack (the skin tearing), a low "thup" of the air rushing out, and the flapping
    # rubber. Kept round and soft, with the harshest top taken off.
    for k in range(4):
        r = random.Random(100 + k); x = blank(.5)
        click(x, 0, 1, .0009 + .0002 * k, 101 + k, .85)
        click(x, .0015, .6, .002, 105 + k, .45)
        tones(x, 0, ((95 + 14 * k, 1.1, .035), (190 + 20 * k, .45, .02)), 1, .0008, r)
        band(x, .002, .14, lambda t: 2400 - 1400 * t, .9, die(2.5), .55, 110 + k)
        for j in range(3):  # the torn rubber slapping
            t = .03 + .025 * j + .01 * r.random(); click(x, t, .18 / (j + 1), .0012, 120 + 4 * k + j, .5)
        save(f"balloon_pop_{k + 1}.wav", room(lowpass(x, 6500), .16, 130 + k)[:int(.65 * RATE)], .55)
    # A squeaky rubber rub, for grabbing the sign.
    x = blank(.32); sweep(x, 0, .3, lambda t: 620 + 260 * math.sin(math.pi * t) + 40 * math.sin(2 * math.pi * 28 * t), hump(.15, .4), .8, (1, .5, .25, .12))
    band(x, 0, .3, 1600, 2, hump(.2, .4), .2, 140)
    save("balloon_squeak.wav", room(x, .1, 141)[:int(.5 * RATE)], .32)
    # A balloon floating away: a soft rising whistle of wind.
    x = blank(.9); band(x, 0, .85, lambda t: 700 + 1300 * t, 6, hump(.3, .5), 1, 150)
    save("balloon_away.wav", room(x, .15, 151)[:int(1.1 * RATE)], .2)


def voice(x, at, sec, f0, formants, env, breath=.05, seed=1, tilt=.35, jitter=0.0):
    """A throat and a mouth: a soft buzz at f0(t) shaped by resonances formants(t) = [(Hz, width, gain)], loudness env(t)."""
    r = random.Random(seed); s = int(at * RATE); n = min(len(x) - s, int(sec * RATE)); ph = 0.0; low = 0.0
    k = len(formants(0)); ys = [[0.0, 0.0] for _ in range(k)]; jit = 1.0
    for i in range(n):
        t = i / n
        if jitter and i % 220 == 0: jit = 1 + r.uniform(-jitter, jitter)
        dt = f0(t) * jit / RATE; ph += dt
        if ph >= 1: ph -= 1
        saw = 2 * ph - 1; low += tilt * (saw - low); src = low + breath * r.uniform(-1, 1); out = 0.0
        for j, (hz, bw, g) in enumerate(formants(t)):
            rr = math.exp(-math.pi * bw / RATE); c1 = 2 * rr * math.cos(2 * math.pi * min(hz, RATE * .45) / RATE); c2 = -rr * rr
            y = (1 - rr) * src + c1 * ys[j][0] + c2 * ys[j][1]; ys[j][1] = ys[j][0]; ys[j][0] = y; out += y * g
        x[s + i] += out * env(t)


def glide(*pts):
    def f(t):
        for (a, va), (b, vb) in zip(pts, pts[1:]):
            if t <= b: return va + (vb - va) * ((t - a) / (b - a) if b > a else 1)
        return pts[-1][1]
    return f


# ==================== DINO DIG ====================
def dino():
    # A soft brush through dry sand: a hissing sweep of fine grains.
    for k in range(3):
        x = blank(.3); band(x, 0, .28, lambda t, k=k: 3200 + 1400 * k + 1500 * math.sin(math.pi * t), .7, hump(.25, .45), 1, 200 + k)
        r = random.Random(205 + k)
        for j in range(12): click(x, .02 + .24 * r.random(), .15 * r.random(), .0004, 210 + 12 * k + j, .95)
        save(f"dino_brush_{k + 1}.wav", x, .22)
    # A brush rubbing on stone: drier and duller.
    x = blank(.25); band(x, 0, .23, 1800, 1.2, hump(.2, .5), 1, 240); save("dino_scrape.wav", x, .16)
    # The little hammer on rock: a bright stony clink.
    x = blank(.4); click(x, 0, 1, .0006, 250, .9)
    tones(x, 0, ((1850, 1, .03), (2930, .55, .02), (4400, .3, .012), (640, .4, .03)), .9, .0004, random.Random(251))
    save("dino_chip.wav", room(x, .14, 252)[:int(.6 * RATE)], .45)
    # The hammer on sand: a soft dull pat.
    x = blank(.25); click(x, 0, .8, .003, 260, .25); band(x, 0, .12, 900, .8, die(3), .5, 261); tones(x, 0, ((140, .6, .03),), 1, .002)
    save("dino_thud.wav", x, .38)
    # A rock breaking into pebbles that patter down.
    x = blank(.8); click(x, 0, 1, .0015, 270, .7); band(x, 0, .25, lambda t: 2500 - 1500 * t, .8, die(2), .6, 271)
    r = random.Random(272)
    for j in range(16):
        t = .03 + .55 * r.random() ** 1.4; click(x, t, .25 + .4 * r.random(), .0008, 273 + j, .8)
        tones(x, t, ((1200 + 2200 * r.random(), .2, .01),), .6, .0004, r)
    save("dino_crumble.wav", room(x, .16, 290)[:int(1.0 * RATE)], .45)
    # Roars: never scary, more of a happy sleepy rumble. A big one and a small squeaky one.
    O = [(480, 90, 1), (850, 110, .45), (2500, 200, .1)]; A = [(780, 110, 1), (1200, 130, .55), (2600, 200, .18)]
    x = blank(1.3)
    voice(x, .02, 1.2, glide((0, 85), (.3, 120), (.7, 105), (1, 75)), lambda t: [(o[0] + (a[0] - o[0]) * math.sin(math.pi * t), o[1], o[2]) for o, a in zip(O, A)], hump(.2, .45), .45, 300, .22, .12)
    save("dino_roar_big.wav", room(x, .22, 301)[:int(1.6 * RATE)], .5)
    x = blank(.9)
    voice(x, .02, .8, glide((0, 300), (.35, 420), (1, 260)), lambda t: [(o[0] + (a[0] - o[0]) * math.sin(math.pi * t), o[1], o[2]) for o, a in zip(O, A)], hump(.15, .4), .25, 310, .35, .08)
    save("dino_roar_small.wav", room(x, .18, 311)[:int(1.1 * RATE)], .45)


# ==================== PIZZA CHEF ====================
def pizza():
    # The shop door bell as a customer comes in: two little brass bells.
    x = blank(1.0)
    for j, f in enumerate((1568, 1976)):
        tones(x, .09 * j, ((f, 1, .5), (f * 2.76, .3, .12), (f * 5.4, .1, .05)), .8, .001, random.Random(400 + j))
    save("pizza_bell.wav", room(x, .2, 402)[:int(1.2 * RATE)], .38)
    # The kitchen timer: a soft wooden tick, and the ding when the pizza is ready.
    x = blank(.12); click(x, 0, 1, .0012, 410, .6); tones(x, 0, ((2400, .2, .012),), .4, .0005)
    save("pizza_tick.wav", x, .22)
    x = blank(1.4); tones(x, 0, ((2093, 1, 1.0), (2093 * 2.0, .25, .5), (2093 * 2.9, .18, .25), (1046, .15, .6)), .9, .001, random.Random(420))
    save("pizza_ding.wav", room(x, .2, 421)[:int(1.6 * RATE)], .45)
    # The oven door: a warm whoosh of hot air and a soft metal clunk.
    x = blank(.7); band(x, 0, .55, lambda t: 500 + 700 * t, .7, hump(.25, .5), .8, 430); click(x, .02, .7, .004, 431, .3)
    tones(x, .02, ((180, .6, .06), (430, .3, .04)), .8, .001)
    save("pizza_oven.wav", room(x, .14, 432)[:int(.9 * RATE)], .38)
    # The rolling pin on dough: a soft wooden rumble.
    x = blank(.35); band(x, 0, .33, lambda t: 260 + 120 * math.sin(math.pi * t), .9, hump(.3, .5), 1, 440); band(x, 0, .33, 1400, 1.2, hump(.3, .5), .12, 441)
    save("pizza_roll.wav", x, .3)
    # Spreading sauce: small wet squelches.
    for k in range(3):
        x = blank(.25); sweep(x, 0, .2, lambda t, k=k: 300 + 500 * t + 80 * k, hump(.1, .4), .6, (1, .6, .3)); band(x, 0, .2, 900 + 300 * k, 2, hump(.15, .4), .5, 450 + k)
        save(f"pizza_sauce_{k + 1}.wav", lowpass(x, 3000), .26)
    # Cheese falling: a light patter of crumbs.
    x = blank(.35); r = random.Random(460)
    for j in range(22): click(x, .3 * r.random(), .2 + .3 * r.random(), .0006, 461 + j, .7)
    band(x, 0, .32, 5200, 1.5, hump(.2, .5), .25, 490)
    save("pizza_cheese.wav", x, .2)
    # Toppings landing: soft plops.
    for k in range(3):
        x = blank(.25); sweep(x, 0, .12, lambda t, k=k: (520 + 90 * k) * (1 - .55 * t), die(5), .9, (1, .3)); click(x, 0, .4, .002, 500 + k, .3)
        save(f"pizza_plop_{k + 1}.wav", x, .38)
    # The pizza wheel rolling through the crust: a zip with a crunch.
    x = blank(.4); band(x, 0, .3, lambda t: 1800 + 2400 * t, 3, hump(.15, .6), .8, 510); r = random.Random(511)
    for j in range(10): click(x, .03 * j, .35, .0008, 512 + j, .8)
    save("pizza_cut.wav", x, .32)
    # Munching: a crunchy bite and a happy chew.
    for k in range(2):
        x = blank(.45); r = random.Random(530 + k)
        for j in range(3):
            t = .02 + .13 * j; click(x, t, .9 - .2 * j, .003, 532 + 4 * k + j, .45); band(x, t, .08, 1100 + 400 * r.random(), 1.2, die(4), .6, 540 + 4 * k + j)
        save(f"pizza_munch_{k + 1}.wav", room(x, .1, 550 + k)[:int(.55 * RATE)], .36)


# ==================== SPOT THE DIFFERENCE ====================
def spot():
    # Finding a difference: a bright two-note chime that climbs a little each time (the game also steps the pitch).
    for k, (a, b) in enumerate(((1047, 1568), (1175, 1760), (1319, 1976))):
        x = blank(.9)
        tones(x, 0, ((a, 1, .35), (a * 2, .25, .2), (a * 3, .08, .1)), .8, .001, random.Random(600 + k))
        tones(x, .085, ((b, 1, .45), (b * 2, .25, .25), (b * 3, .08, .12)), .8, .001, random.Random(610 + k))
        save(f"spot_found_{k + 1}.wav", room(x, .18, 620 + k)[:int(1.0 * RATE)], .45)
    # A tap somewhere else: just a soft, friendly wooden boop, never a "wrong" sound.
    x = blank(.18); tones(x, 0, ((520, 1, .05), (1040, .2, .03)), .8, .002); click(x, 0, .25, .002, 630, .3)
    save("spot_tap.wav", x, .22)
    # A new picture sliding in: a page swoosh.
    x = blank(.5); band(x, 0, .45, lambda t: 900 + 2600 * t, 1.2, hump(.35, .5), 1, 640)
    save("spot_swoosh.wav", room(x, .12, 641)[:int(.6 * RATE)], .26)


# ==================== POP TRAY ====================
def squish():
    # A silicone bubble popping through: a deep, soft "thup" with a little suction click, rounder than bubble wrap.
    for k in range(4):
        r = random.Random(700 + k); x = blank(.32)
        sweep(x, 0, .09, lambda t, k=k: (210 + 25 * k) * (1.25 - .55 * t), die(4.5), 1, (1, .45, .15))
        click(x, .004, .45, .0025 + .0005 * k, 710 + k, .35)
        band(x, 0, .05, 900 + 150 * k, 1.5, die(5), .25, 720 + k)
        save(f"squish_pop_{k + 1}.wav", room(lowpass(x, 4200), .1, 730 + k)[:int(.4 * RATE)], .55)
    # The tray turning over: a floppy rubbery flap and a whoosh.
    x = blank(.5); band(x, 0, .3, lambda t: 500 + 900 * t, .9, hump(.4, .5), .7, 740)
    for j in range(3): sweep(x, .05 + .07 * j, .06, lambda t: 160 - 60 * t, die(5), .4, (1, .4))
    save("squish_flip.wav", room(x, .12, 741)[:int(.6 * RATE)], .34)
    # The tray landing on the table: a soft slap.
    x = blank(.25); click(x, 0, .9, .005, 750, .25); sweep(x, 0, .08, lambda t: 140 - 50 * t, die(5), .8, (1, .3))
    save("squish_land.wav", x, .34)


# ==================== DOMINO CASCADE ====================
def cascade():
    # A wooden domino knocking the next: a short bright clack with a hollow body.
    for k in range(4):
        r = random.Random(800 + k); x = blank(.2)
        click(x, 0, 1, .0007 + .0002 * k, 801 + k, .8)
        tones(x, 0, ((1650 + 180 * k, .8, .018), (2600 + 210 * k, .4, .01), (820 + 60 * k, .5, .025)), .8, .0003, r)
        save(f"cascade_click_{k + 1}.wav", room(x, .08, 810 + k)[:int(.25 * RATE)], .42)
    # The first push: a fingertip tap on wood.
    x = blank(.2); click(x, 0, .8, .002, 820, .4); tones(x, 0, ((900, .5, .03),), .6, .001); save("cascade_tip.wav", x, .3)
    # Standing a domino on the table: a soft little tock.
    x = blank(.15); click(x, 0, .6, .0015, 830, .5); tones(x, 0, ((1300, .4, .02), (640, .3, .02)), .5, .0005); save("cascade_place.wav", x, .22)
    # A stamp of several at once.
    x = blank(.4)
    for j in range(4): click(x, .045 * j, .6, .0012, 840 + j, .55); tones(x, .045 * j, ((1200 + 90 * j, .3, .015),), .5, .0004)
    save("cascade_stamp.wav", x, .3)
    # All standing up again: a quick wooden rattle and whoosh.
    x = blank(.5); r = random.Random(850)
    for j in range(14): click(x, .02 + .3 * j / 14 + .01 * r.random(), .35, .0008, 851 + j, .7)
    band(x, 0, .4, lambda t: 1500 + 2000 * t, 1, hump(.4, .5), .35, 870); save("cascade_stand.wav", room(x, .1, 871)[:int(.6 * RATE)], .3)
    # The rubber: a soft rub.
    x = blank(.2); band(x, 0, .18, 1200, 1.4, hump(.3, .5), 1, 880); save("cascade_erase.wav", x, .18)
    # A small bell: bright with a long ring.
    x = blank(1.9); tones(x, 0, ((1318, 1, 1.4), (1318 * 2.42, .45, .7), (1318 * 3.9, .2, .35), (1318 * .5, .12, .9)), .9, .0008, random.Random(890))
    save("cascade_bell.wav", room(x, .2, 891)[:int(2.0 * RATE)], .45)
    # The big gong: low and shimmering.
    x = blank(2.0); r = random.Random(900)
    tones(x, 0, ((196, 1, 1.5), (196 * 1.51, .6, 1.2), (196 * 2.3, .35, .9), (196 * 3.1, .25, .6), (196 * 4.6, .12, .4)), 1, .004, r)
    band(x, 0, .5, 900, 2, die(3), .1, 901)
    save("cascade_gong.wav", room(x, .25, 902)[:int(2.0 * RATE)], .5)


SECTIONS = {"balloon": balloon, "dino": dino, "pizza": pizza, "spot": spot, "squish": squish, "cascade": cascade}

if __name__ == "__main__":
    for name in (sys.argv[1:] or SECTIONS.keys()): SECTIONS[name]()
