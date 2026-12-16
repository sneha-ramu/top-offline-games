#!/usr/bin/env python3
"""Soft natural sounds for the games with a little world (farm, hotel, hopping, running, garden), made from filtered
noise and struck-wood, bell and whistle models. Nothing is sampled. Run: python3 tools/audio/make_world_audio.py"""
import math, random
from make_audio import HI, add, bell, midi, noise, partials, save

WOOD = ((1, 1.0, .045), (2.71, .45, .022), (5.2, .2, .010))
BELL = ((1, 1.0, .55), (2.0, .35, .34), (3.01, .22, .20), (4.2, .10, .10))
blank = lambda s: [0.0] * int(s * HI)
hit = lambda p: (lambda t: (1 - t) ** p)

def sweep(dur, f0, f1, env, harm=((1, 1.0),), wob=0.0):
    out, ph = [], 0.0; n = int(dur * HI)
    for i in range(n):
        t = i / n; f = (f0(t) if callable(f0) else f0 + (f1 - f0) * t) * (1 + wob * math.sin(2 * math.pi * 6 * i / HI)); ph += 2 * math.pi * f / HI
        out.append(sum(l * math.sin(ph * h) for h, l in harm) * env(t))
    return out

def farm():
    for k in range(3):                                                        # a handful of stalks being picked
        r = random.Random(k); b = blank(.30)
        for j in range(7): add(b, int((.012 + j * .026 + r.random() * .012) * HI), noise(.05, HI, 900 + 300 * r.random(), 5200 + 1800 * r.random(), hit(2.4), k * 10 + j), .5 + .5 * r.random())
        add(b, int(.02 * HI), partials(230 + k * 30, .10, HI, ((1, 1, .02), (2.3, .3, .01))), .35); save(f"farm_pick_{k+1}.wav", b, HI, .42)
    b = partials(120, .16, HI, ((1, 1, .035), (1.9, .4, .02))); add(b, 0, noise(.12, HI, 200, 1500, hit(2), 4), 1.1); save("farm_sow.wav", b, HI, .40)
    r = random.Random(8); b = blank(.8)
    for j in range(22): f = 700 + 1500 * r.random(); add(b, int(r.random() ** 1.3 * .62 * HI), sweep(.05, f, f * 1.6, lambda t: math.sin(math.pi * t) ** 2), .25 + .4 * r.random())
    add(b, 0, noise(.75, HI, 1500, 6000, bell(.6), 3), .28); save("farm_water.wav", b, HI, .34)
    b = blank(.62)
    for j, (t, g) in enumerate(((0, .8), (.17, .9), (.34, 1))): add(b, int(t * HI), partials(410 + j * 24, .2, HI, WOOD), g); add(b, int(t * HI), noise(.03, HI, 500, 3500, hit(3), j), g * .6)
    save("farm_build.wav", b, HI, .55)
    b = blank(1.5)                                                            # an old lorry pulls away
    for j in range(34):
        t = j * .05 - .0007 * j * j * .6; env = min(1, j / 4) * (1 - j / 36)
        add(b, int(max(0, t) * HI), partials(62 + j * .9, .09, HI, ((1, 1, .03), (2, .6, .02), (3.1, .35, .012))), env); add(b, int(max(0, t) * HI), noise(.05, HI, 90, 700, hit(2), j), env * .5)
    save("farm_truck.wav", b, HI, .42)
    b = blank(1.9)                                                            # steam whistle, two friendly toots, then puffs
    for t, d in ((0, .26), (.36, .55)):
        for f, g in ((587, 1), (740, .7), (880, .5)): add(b, int(t * HI), sweep(d, f * .985, f, lambda u: min(1, u * 14) * min(1, (1 - u) * 6), ((1, 1), (2, .25)), .004), g * .30)
        add(b, int(t * HI), noise(d, HI, 1500, 5000, bell(.5), 5), .35)
    for j in range(4): add(b, int((1.02 + j * .20) * HI), noise(.16, HI, 250, 1700, hit(2.2), 20 + j), .5 - j * .08)
    save("farm_train.wav", b, HI, .42)
    b = blank(.75); r = random.Random(3)                                      # a few coins into a purse
    for j in range(6): add(b, int((j * .052 + r.random() * .015) * HI), partials(2100 + r.choice((0, 260, 420, 700)), .35, HI, ((1, 1, .07), (1.52, .6, .05), (2.63, .4, .03))), .9 - j * .09); add(b, int(j * .052 * HI), noise(.012, HI, 2500, 9000, hit(2), j), .5)
    save("coins_in.wav", b, HI, .36)
    b = blank(1.1)                                                            # shop door bell
    for t, n, g in ((0, 88, 1), (.14, 84, .8)): add(b, int(t * HI), partials(midi(n), .9, HI, BELL), g)
    save("shop_bell.wav", b, HI, .34)

def hotel():
    b = blank(.55)                                                            # two strokes of a broom, then a soft plump
    for k, t in enumerate((0, .20)): add(b, int(t * HI), noise(.19, HI, 1400, 6500, lambda u: math.sin(math.pi * u) ** 1.4, 11 + k), .8)
    add(b, int(.40 * HI), noise(.10, HI, 120, 900, hit(2), 14), .9); save("hotel_sweep.wav", b, HI, .36)
    b = blank(.40)                                                            # a cup set on its saucer
    for t, f, g in ((0, 2350, 1), (.055, 2870, .55), (.095, 2350, .3)): add(b, int(t * HI), partials(f, .25, HI, ((1, 1, .035), (1.59, .6, .022), (2.83, .35, .012))), g); add(b, int(t * HI), noise(.008, HI, 3000, 9000, hit(1), 3), g * .5)
    save("hotel_cup.wav", b, HI, .30)
    b = blank(.95); r = random.Random(6)                                      # somebody hops into the pool
    add(b, 0, noise(.10, HI, 150, 1200, hit(1.5), 21), 1.0); add(b, int(.03 * HI), noise(.55, HI, 700, 5200, hit(2.4), 22), .75)
    for j in range(14): f = 500 + 900 * r.random(); add(b, int((.12 + r.random() * .6) * HI), sweep(.06, f, f * 1.7, lambda t: math.sin(math.pi * t) ** 2), .35 * r.random() + .1)
    save("hotel_splash.wav", b, HI, .40)

def hop():
    for k in range(3):                                                        # soft little paws
        b = sweep(.10, 260 + k * 24, 430 + k * 34, lambda t: (1 - t) ** 2 * min(1, t * 30), ((1, 1), (2, .2))); add(b, 0, noise(.03, HI, 300, 2200, hit(2), k), .5); add(b, int(.085 * HI) if len(b) > int(.10 * HI) else 0, noise(.03, HI, 200, 1500, hit(2), 9 + k), .25); save(f"hop_{k+1}.wav", b, HI, .30)
    b = blank(.95)                                                            # the bell at the railway
    for j in range(3): add(b, int(j * .24 * HI), partials(midi(81 if j % 2 == 0 else 78), .6, HI, BELL), .9 - j * .12)
    save("hop_bell.wav", b, HI, .30)

def crowd():
    b = sweep(.09, 320, 560, lambda t: (1 - t) ** 2.2 * min(1, t * 25), ((1, 1), (2, .25))); add(b, 0, noise(.035, HI, 400, 2600, hit(2), 2), .5); save("crowd_go.wav", b, HI, .28)
    b = noise(.13, HI, 350, 2400, hit(2.6), 5); save("crowd_puff.wav", b, HI, .26)
    b = blank(.95)                                                            # a small hunting horn far away
    for t, d, f in ((0, .30, 294), (.30, .55, 392)): add(b, int(t * HI), sweep(d, f * .97, f, lambda u: min(1, u * 9) * min(1, (1 - u) * 4), ((1, 1), (2, .55), (3, .32), (4, .14), (5, .06)), .003), .5)
    save("crowd_horn.wav", b, HI, .34)

def metro():
    save("metro_jump.wav", noise(.22, HI, 500, 3200, lambda t: math.sin(math.pi * min(1, t)) ** 2, 3), HI, .20)      # air rushing past a jacket
    save("metro_slide.wav", noise(.45, HI, 250, 2200, lambda t: min(1, t * 12) * (1 - t) ** 1.5, 8), HI, .30)
    b = noise(1.1, HI, 90, 900, lambda t: min(1, t * 5) * (1 - t) ** 1.4, 4)                                              # a train going by
    for j in range(5): add(b, int((.10 + j * .16) * HI), noise(.05, HI, 120, 1400, hit(2.4), 20 + j), .8 * (1 - j * .15))
    save("metro_pass.wav", b, HI, .36)

def garden():
    b = sweep(.13, 420, 260, lambda t: (1 - t) ** 2 * min(1, t * 30), ((1, 1), (2, .2))); add(b, 0, noise(.06, HI, 400, 2600, hit(2), 6), .5); save("garden_toss.wav", b, HI, .26)
    b = noise(.10, HI, 250, 2000, hit(2.4), 11); add(b, 0, sweep(.08, 300, 150, hit(2)), .6); save("garden_splat.wav", b, HI, .28)
    save("garden_boing.wav", sweep(.42, 190, 360, lambda t: (1 - t) ** 1.8 * min(1, t * 40), ((1, 1), (2, .4), (3, .15)), .10), HI, .42)           # a rubbery cap
    save("garden_bee.wav", sweep(.55, 205, 228, lambda t: math.sin(math.pi * t) ** 1.4, ((1, 1), (2, .6), (3, .4), (4, .2), (5, .1)), .02), HI, .20)

if __name__ == "__main__":
    farm(); hotel(); hop(); crowd(); metro(); garden()
