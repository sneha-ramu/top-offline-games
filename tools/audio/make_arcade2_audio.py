#!/usr/bin/env python3
"""Sounds for the second set of quick arcade games: Glide Bird, Star Wing, Fruit Slice, Sky Tower, Ball Volley, Fish Reef
and Doggy Guard. Everything is made from shaped noise, swept sines and struck or bell models; nothing is recorded or copied.
Each file is 44.1 kHz mono 16-bit, at most 2 s, peak at most .7.
Usage: python3 tools/audio/make_arcade2_audio.py"""
import math, random
from make_audio import HI, midi, save, add, partials, noise, KALIMBA, CELESTA, MARIMBA

die = lambda k: (lambda t: (1 - t) ** k)
swell = lambda t: math.sin(math.pi * t)

def sweep(dur, f0, f1, env, shape=1.0, vib=0.0, vibf=0.0):
    """A sine that glides from f0 to f1; shape bends the glide, vib adds a little wobble."""
    n = int(dur * HI); ph = 0.0; out = []
    for i in range(n):
        t = i / n; f = f0 + (f1 - f0) * t ** shape + vib * math.sin(2 * math.pi * vibf * t * dur)
        ph += 2 * math.pi * f / HI; out.append(math.sin(ph) * env(t))
    return out

# ---------- Glide Bird ----------
# A soft flap: two quick strokes of air through feathers.
fl = [0.0] * int(.22 * HI)
for i, (at, lvl) in enumerate(((0, 1), (.07, .55))):
    add(fl, int(at * HI), noise(.12, HI, lambda t: 260 + 200 * t, lambda t: 1500 - 700 * t, lambda t: math.sin(math.pi * t ** .6) ** 2, 31 + i), lvl)
save("glide_flap.wav", fl, HI, .30)
# A little bird chirp: three quick rising whistles.
ch = [0.0] * int(.42 * HI)
for i, (at, f0, f1) in enumerate(((0, 2600, 3900), (.12, 2900, 4300), (.24, 3100, 4700))):
    add(ch, int(at * HI), sweep(.08, f0, f1, lambda t: math.sin(math.pi * t) ** 2, .7, 120, 30), .8 - .15 * i)
save("glide_chirp.wav", ch, HI, .26)
# A berry: a soft round plop.
be = sweep(.11, 520, 980, lambda t: (1 - t) ** 2 * min(1, t * 40), .5); add(be, 0, partials(midi(84), .11, HI, ((1, .3, .04),)), .5)
save("glide_berry.wav", be, HI, .34)
# A bump into a pillar: a soft cushioned thud with a little rattle of leaves.
bo = partials(120, .3, HI, ((1, 1, .07), (1.7, .4, .04))); add(bo, 0, noise(.25, HI, 200, 2200, die(3), 41), .6)
save("glide_bonk.wav", bo, HI, .44)

# ---------- Star Wing ----------
# The ship's shot: a soft puff of air with a quick falling whistle, quiet enough to fire all the time.
sh = sweep(.09, 1900, 700, lambda t: (1 - t) ** 2 * min(1, t * 60), .6); add(sh, 0, noise(.07, HI, 900, 5200, die(3), 51), .5)
save("wing_shot.wav", sh, HI, .22)
# A shot that hits without breaking: a light glassy tick.
save("wing_tick.wav", partials(2100, .07, HI, ((1, 1, .012), (2.6, .4, .006)), .0005), HI, .2)
# A critter pops: a round bubbly burst.
po = sweep(.16, 300, 900, lambda t: (1 - t) ** 2.5 * min(1, t * 50), .4); add(po, 0, noise(.22, HI, 300, lambda t: 4200 - 3000 * t, die(2.5), 52), .8)
save("wing_pop.wav", po, HI, .38)
# A big soft boom for the boss and the star burst.
bm = partials(62, .9, HI, ((1, 1, .3), (1.5, .5, .18), (2.2, .2, .1)), .004); add(bm, 0, noise(.8, HI, 80, lambda t: 2600 * (1 - t) + 200, die(2.2), 53), 1.2)
save("wing_boom.wav", bm, HI, .55)
# Power up: a quick rising shimmer.
pw = [0.0] * int(.6 * HI)
for i, n in enumerate((72, 76, 79, 84, 88)): add(pw, int(i * .045 * HI), partials(midi(n), .4, HI, CELESTA), .8 - .08 * i)
add(pw, 0, noise(.35, HI, 3000, 9000, swell, 54), .15); save("wing_power.wav", pw, HI, .36)
# The shield takes a hit: a cushioned thump and a falling glassy ring.
ou = partials(140, .25, HI, ((1, 1, .06),)); add(ou, 0, sweep(.3, 1300, 500, die(2), .5), .4); add(ou, 0, noise(.12, HI, 600, 4000, die(3), 55), .4)
save("wing_ouch.wav", ou, HI, .42)
# The boss comes: two soft low horn swells.
al = [0.0] * int(1.3 * HI)
for at in (0, .6): add(al, int(at * HI), [x * (0.6 + 0.4 * math.sin(2 * math.pi * 5 * i / HI)) for i, x in enumerate(partials(midi(45), .6, HI, ((1, 1, .5), (2, .5, .4), (3, .25, .3)), .08))])
save("wing_alarm.wav", al, HI, .40)
# A critter fires: a soft low bloop.
save("wing_blip.wav", sweep(.12, 520, 260, lambda t: math.sin(math.pi * t) ** 1.5, .7), HI, .22)

# ---------- Fruit Slice ----------
# A fruit is tossed up: a soft low whoosh.
save("fruit_toss.wav", noise(.28, HI, lambda t: 200 + 300 * t, lambda t: 900 + 900 * t, swell, 61), HI, .2)
# The blade swish through the air.
save("fruit_swish.wav", noise(.22, HI, lambda t: 900 + 2500 * t, lambda t: 3000 + 6000 * t, lambda t: math.sin(math.pi * t ** .5) ** 2, 62), HI, .3)
# A clean cut: a crisp wet slice, a short bright scrape with a juicy squelch under it.
sl = noise(.09, HI, 2500, 9000, die(4), 63); add(sl, int(.01 * HI), noise(.2, HI, 300, lambda t: 2200 - 1500 * t, lambda t: (1 - t) ** 2 * min(1, t * 30), 64), .9)
add(sl, 0, sweep(.12, 900, 300, die(3), .5), .25); save("fruit_slice.wav", sl, HI, .5)
# A big melon splat.
sp = noise(.35, HI, 150, lambda t: 1800 - 1300 * t, die(2.5), 65); add(sp, 0, partials(95, .25, HI, ((1, 1, .06),)), .7)
for i in range(6): add(sp, int((.03 + .03 * i) * HI), noise(.05, HI, 1200, 5000, die(3), 66 + i), .3)
save("fruit_splat.wav", sp, HI, .44)
# The bomb: a soft muffled boom with a fizz before it, never harsh.
bb = noise(.25, HI, 3000, 8000, swell, 72); add(bb, int(.12 * HI), partials(55, 1.0, HI, ((1, 1, .35), (1.6, .5, .2)), .004), 1.2)
add(bb, int(.12 * HI), noise(.9, HI, 60, lambda t: 2000 * (1 - t) + 150, die(2), 73), 1.2); save("fruit_bomb.wav", bb, HI, .55)

# ---------- Sky Tower ----------
# A floor lands: a solid wooden thunk.
th = partials(110, .3, HI, ((1, 1, .07), (2.3, .5, .03), (3.9, .2, .015)), .001); add(th, 0, noise(.06, HI, 400, 3500, die(4), 81), .5)
save("tower_thud.wav", th, HI, .5)
# The overhang is cut: a quick saw-like scrape.
cu = noise(.16, HI, lambda t: 1800 - 600 * t, lambda t: 6000 - 2000 * t, lambda t: (1 - t) ** 1.5 * min(1, t * 40), 82); add(cu, 0, sweep(.14, 1400, 700, die(2), .7), .2)
save("tower_cut.wav", cu, HI, .36)

# ---------- Ball Volley ----------
# The volley goes: a soft thump of air.
save("volley_launch.wav", [a + b for a, b in zip(sweep(.14, 380, 180, lambda t: (1 - t) ** 2 * min(1, t * 50), .6), noise(.14, HI, 200, 1600, die(3), 91))], HI, .34)
# A ball touches a block: a light woody tock (pitched up and down by the game).
save("volley_hit.wav", partials(midi(79), .09, HI, ((1, 1, .02), (2.8, .3, .008), (5.2, .1, .004)), .0005), HI, .3)
# A block breaks: a glassy pop with a sparkle.
br = partials(midi(84), .25, HI, ((1, 1, .07), (2.4, .5, .04), (4.1, .3, .02))); add(br, 0, noise(.12, HI, 2500, 9000, die(3), 92), .5)
save("volley_break.wav", br, HI, .4)
# A ring is taken: two quick bright notes.
rg = [0.0] * int(.4 * HI)
for i, n in enumerate((84, 91)): add(rg, int(i * .07 * HI), partials(midi(n), .3, HI, CELESTA), .9)
save("volley_ring.wav", rg, HI, .34)

# ---------- Fish Reef ----------
# The net is cast: a rope whirr and a soft splash.
ca = noise(.2, HI, lambda t: 600 + 900 * t, lambda t: 2400 + 2000 * t, swell, 101); add(ca, int(.16 * HI), noise(.4, HI, 300, lambda t: 5000 - 3500 * t, lambda t: (1 - t) ** 2 * min(1, t * 25), 102), 1.0)
save("reef_cast.wav", ca, HI, .4)
# The net closes with fish: a watery swirl and bubbles.
cc = noise(.4, HI, 250, 1800, swell, 103)
for i in range(7): add(cc, int((.04 + .05 * i) * HI), sweep(.06, 500 + 90 * i, 1400 + 120 * i, lambda t: math.sin(math.pi * t), .5), .35)
save("reef_catch.wav", cc, HI, .38)
# A golden fish: a warm sparkling run.
gd = [0.0] * int(.9 * HI)
for i, n in enumerate((76, 79, 83, 86, 88, 91)): add(gd, int(i * .06 * HI), partials(midi(n), .5, HI, CELESTA), .85)
add(gd, 0, noise(.7, HI, 4000, 10000, swell, 104), .1); save("reef_gold.wav", gd, HI, .38)

# ---------- Doggy Guard ----------
# The line turns solid: a soft pencil whoosh.
save("doggy_whoosh.wav", noise(.25, HI, lambda t: 500 + 1500 * t, lambda t: 2500 + 3500 * t, lambda t: math.sin(math.pi * t ** .7), 111), HI, .3)
# Drawing: a tiny pencil scratch.
save("doggy_pen.wav", noise(.05, HI, 2000, 7000, swell, 112), HI, .12)
# Bees: a soft, low buzz with a wobble, never shrill.
bz = []; ph = 0.0; n = int(.6 * HI)
for i in range(n):
    t = i / n; f = 205 + 12 * math.sin(2 * math.pi * 7 * t * .6); ph += 2 * math.pi * f / HI
    s = sum(math.sin(ph * k) / k ** 1.3 for k in range(1, 7)); bz.append(s * math.sin(math.pi * t) * (0.75 + 0.25 * math.sin(2 * math.pi * 23 * t * .6)))
save("doggy_buzz.wav", bz, HI, .2)
# A bee bounces off the line: a tiny soft tick.
save("doggy_tick.wav", partials(1500, .05, HI, ((1, 1, .01), (2.3, .3, .005)), .0005), HI, .16)
# The puppy yelps: a short falling whine.
save("doggy_yelp.wav", sweep(.32, 1250, 700, lambda t: math.sin(math.pi * min(1, t * 1.3)) * (1 - t) ** .5, .5, 40, 9), HI, .4)
# The puppy is safe: two happy little barks.
bk = [0.0] * int(.5 * HI)
for at in (0, .2): add(bk, int(at * HI), [a * .8 + b * .5 for a, b in zip(sweep(.12, 520, 760, lambda t: math.sin(math.pi * t) ** .8, .4), noise(.12, HI, 400, 2500, lambda t: math.sin(math.pi * t), 113))])
save("doggy_bark.wav", bk, HI, .44)
