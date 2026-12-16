#!/usr/bin/env python3
"""Sounds for the quick arcade games: coins, springs, catapult, breaking wood, stone and glass, bat and bricks, a soft drum.
Everything is made from shaped noise and struck-wood or bell models, nothing is recorded or copied.
Usage: python3 tools/audio/make_arcade_audio.py"""
import math, random
from make_audio import HI, midi, save, add, partials, noise, KALIMBA, CELESTA, MARIMBA

die = lambda k: (lambda t: (1 - t) ** k)

# A coin: two thin metal rings a fourth apart, very short.
c = partials(midi(88), .42, HI, ((1, .8, .10), (2.76, .30, .05), (5.4, .12, .02)), .001); add(c, int(.045 * HI), partials(midi(93), .37, HI, ((1, 1, .13), (2.76, .25, .05), (5.4, .10, .02)), .001))
save("arcade_coin.wav", c, HI, .34)
g = [0.0] * int(.9 * HI)
for i, n in enumerate((81, 85, 88, 93)): add(g, int(i * .05 * HI), partials(midi(n), .7, HI, CELESTA), .8)
save("arcade_gem.wav", g, HI, .38)
# Filling a tank: four round drops of air, each a little higher.
f = [0.0] * int(.62 * HI)
for i in range(4):
    n = int(.13 * HI); ph = 0.0; drop = []
    for k in range(n):
        t = k / n; ph += 2 * math.pi * (260 + 60 * i + 150 * t * t) / HI; drop.append(math.sin(ph) * math.sin(math.pi * t) ** 1.5)
    add(f, int(i * .115 * HI), drop, .7 + .1 * i)
add(f, 0, noise(.5, HI, 300, 1400, lambda t: math.sin(math.pi * t) * .25, 4)); save("arcade_fuel.wav", f, HI, .42)
# A car coming down on its springs: rubber and a creak.
b = partials(86, .26, HI, ((1, 1, .06), (1.9, .35, .03))); add(b, 0, noise(.16, HI, 90, 900, die(3), 8), .9); save("arcade_bump.wav", b, HI, .48)
# A flag unfolding.
save("arcade_flag.wav", noise(.24, HI, 350, lambda t: 1500 + 1800 * math.sin(math.pi * t), lambda t: math.sin(math.pi * t) * (.6 + .4 * math.sin(40 * t)), 12), HI, .26)
# A soft hop and a soft landing.
n = int(.16 * HI); ph = 0.0; hop = []
for k in range(n):
    t = k / n; ph += 2 * math.pi * (300 + 330 * t) / HI; hop.append(math.sin(ph) * (1 - t) ** 2 * min(1, t * 30))
add(hop, 0, noise(.06, HI, 400, 2600, die(3), 2), .35); save("arcade_hop.wav", hop, HI, .30)
# Soft drum and brush for keeping the beat.
k = int(.22 * HI); ph = 0.0; kick = []
for i in range(k):
    t = i / k; ph += 2 * math.pi * (52 + 90 * math.exp(-t * 22)) / HI; kick.append(math.sin(ph) * (1 - t) ** 2.4)
add(kick, 0, noise(.012, HI, 300, 2500, die(2), 1), .3); save("arcade_kick.wav", kick, HI, .50)
save("arcade_hat.wav", noise(.07, HI, 5200, 11000, die(5), 6), HI, .13)
sn = partials(185, .13, HI, ((1, .6, .03), (1.6, .3, .02))); add(sn, 0, noise(.13, HI, 900, 6000, die(3), 3), .9); save("arcade_snare.wav", sn, HI, .26)
# Catapult: the rubber lets go, then air.
s = [0.0] * int(.45 * HI); n = int(.16 * HI); ph = 0.0
for i in range(n):
    t = i / n; ph += 2 * math.pi * (150 + 70 * math.sin(60 * t) * (1 - t)) / HI; s[i] = math.sin(ph) * (1 - t) ** 2 * .8
add(s, int(.02 * HI), noise(.40, HI, lambda t: 500 - 250 * t, lambda t: 2600 - 1700 * t, lambda t: math.sin(math.pi * min(1, t * 1.3) ** .5) ** 2 if t < .77 else 0, 5), .9); save("arcade_sling.wav", s, HI, .42)
save("arcade_stretch.wav", noise(.20, HI, 180, lambda t: 500 + 500 * t, lambda t: math.sin(math.pi * t) * (.55 + .45 * math.sin(70 * t)), 3), HI, .18)
# Breaking: wood cracks, stone crumbles, glass tinkles.
r = random.Random(4); w = [0.0] * int(.42 * HI)
for at, f0, lvl in ((0, 310, 1), (.028, 420, .8), (.06, 250, .7), (.10, 520, .4), (.15, 380, .3)):
    add(w, int(at * HI), partials(f0, .12, HI, ((1, 1, .022), (2.4, .5, .012), (4.1, .3, .006)), .0008), lvl); add(w, int(at * HI), noise(.05, HI, 500, 5200, die(4), int(f0)), lvl)
save("arcade_wood_break.wav", w, HI, .46)
st = [0.0] * int(.55 * HI); add(st, 0, partials(120, .2, HI, ((1, 1, .04), (2.3, .5, .02))))
for i in range(16): add(st, int((.01 + .42 * (i / 16) ** 1.4) * HI), noise(.035, HI, 250, r.uniform(1200, 3200), die(3), i + 20), (1 - i / 17) * r.uniform(.5, 1))
save("arcade_stone_break.wav", st, HI, .44)
gl = [0.0] * int(.75 * HI); add(gl, 0, noise(.06, HI, 2500, 9000, die(3), 2), .5)
for i in range(13): add(gl, int((.5 * (i / 13) ** 1.5) * HI), partials(r.uniform(2300, 5200), .3, HI, ((1, 1, r.uniform(.03, .09)), (1.52, .5, .04), (2.3, .2, .02)), .0006), (1 - i / 15) * r.uniform(.3, .7))
save("arcade_glass_break.wav", gl, HI, .30)
save("arcade_poof.wav", noise(.30, HI, 250, lambda t: 2200 - 1500 * t, lambda t: math.sin(math.pi * t ** .45) ** 2, 13), HI, .34)
# Ball on a wooden bat, ball on a ceramic brick.
bat = partials(330, .16, HI, ((1, 1, .035), (2.7, .35, .015), (5.1, .12, .006)), .0008); add(bat, 0, noise(.02, HI, 500, 4200, die(3), 7), .4); save("arcade_bat.wav", bat, HI, .40)
br = partials(midi(76), .30, HI, ((1, 1, .06), (2.71, .30, .03), (5.2, .10, .012)), .0008); add(br, 0, noise(.025, HI, 900, 5000, die(3), 9), .35); save("arcade_brick.wav", br, HI, .38)
wl = partials(210, .10, HI, ((1, 1, .02), (2.2, .3, .01))); save("arcade_wall.wav", wl, HI, .20)
# A bite of an apple.
ap = [0.0] * int(.24 * HI)
for i, (at, lvl) in enumerate(((0, 1), (.035, .7), (.062, .8), (.10, .4), (.13, .25))): add(ap, int(at * HI), noise(.045, HI, 700, 4600, die(3), 40 + i), lvl)
add(ap, 0, partials(240, .08, HI, ((1, 1, .02),)), .6); save("arcade_bite.wav", ap, HI, .42)
save("arcade_turn.wav", noise(.07, HI, 600, 2400, lambda t: math.sin(math.pi * t), 17), HI, .10)
