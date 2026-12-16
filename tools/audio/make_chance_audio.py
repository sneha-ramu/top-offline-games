#!/usr/bin/env python3
"""Sounds for the machine games: Lucky 777, Five Reel Spin, Fortune Wheel, Peg Drop, Rocket Cash-Out and Scratch Cards.
Everything is made from shaped noise, swept sines and struck models; nothing is recorded or copied.
Each file is 44.1 kHz mono 16-bit, at most 2 s, peak at most .7.
Usage: python3 tools/audio/make_chance_audio.py"""
import math, random
from make_audio import HI, midi, save, add, partials, noise, CELESTA

die = lambda k: (lambda t: (1 - t) ** k)

def sweep(dur, f0, f1, env, shape=1.0):
    n = int(dur * HI); ph = 0.0; out = []
    for i in range(n):
        t = i / n; f = f0 + (f1 - f0) * t ** shape
        ph += 2 * math.pi * f / HI; out.append(math.sin(ph) * env(t))
    return out

def click(seed, bright=4200, dur=.018):
    """A small hard tick of metal on metal."""
    c = noise(dur, HI, 900, bright, die(4), seed); add(c, 0, partials(bright * .55, dur, HI, ((1, .5, .004),), .0003), .6)
    return c

# ---------- slot machines ----------
# The lever: a ratchet of clicks as it comes down, then a spring and a soft clunk.
lv = [0.0] * int(.62 * HI)
for k in range(9): add(lv, int((.012 + k * .026 * (1 + k * .04)) * HI), click(10 + k, 3600 - k * 120), .55 - k * .02)
add(lv, int(.29 * HI), partials(140, .25, HI, ((1, 1, .06), (2.3, .3, .03))), .7)
add(lv, int(.29 * HI), noise(.12, HI, 150, 1600, die(3), 21), .5)
add(lv, int(.33 * HI), sweep(.25, 420, 260, lambda t: (1 - t) ** 3 * .25), 1)
save("chance_lever.wav", lv, HI, .5)

# The reels running: a fast soft whirr of the drums with a light tick of the strips, fading as they slow.
rl = [0.0] * int(1.6 * HI)
add(rl, 0, noise(1.6, HI, 120, lambda t: 900 - 300 * t, lambda t: min(1, t * 12) * (1 - t) ** 1.4, 31), .55)
t = .0; k = 0
while t < 1.5:
    add(rl, int(t * HI), click(40 + k % 9, 2600, .01), .22 * (1 - t / 1.6)); t += .035 + t * .012; k += 1
save("chance_reels.wav", rl, HI, .32)

# A reel landing: a firm woody clunk with a tiny rattle.
st = partials(118, .22, HI, ((1, 1, .05), (2.6, .35, .025), (5.1, .12, .01)), .001)
add(st, 0, noise(.06, HI, 300, 2400, die(3), 51), .7); add(st, int(.008 * HI), click(52, 3000, .012), .4)
save("chance_reel_stop.wav", st, HI, .55)

# Free spins begin: a bright rising sparkle.
fs = [0.0] * int(1.3 * HI)
for i, n in enumerate((72, 76, 79, 84, 88, 91)): add(fs, int(i * .07 * HI), partials(midi(n), .9, HI, CELESTA), .8 - i * .07)
add(fs, 0, noise(1.0, HI, 2000, 9000, lambda t: math.sin(math.pi * t) * .2, 61), .4)
save("chance_bonus.wav", fs, HI, .5)

# ---------- the prize wheel ----------
# The flapper slapping a peg: a short leather-and-wood tick.
fl = noise(.04, HI, 500, 5200, die(5), 71); add(fl, 0, partials(1250, .04, HI, ((1, .6, .008), (2.3, .2, .004)), .0004), .7)
save("chance_flap.wav", fl, HI, .45)

# ---------- the peg drop ----------
# A ball on a peg: a tiny glassy plink.
pg = partials(2350, .09, HI, ((1, 1, .02), (2.76, .35, .008)), .0004); add(pg, 0, noise(.012, HI, 1500, 7000, die(3), 81), .3)
save("chance_peg.wav", pg, HI, .3)
# A ball into its cup: a hollow plop.
cu = sweep(.16, 380, 220, lambda t: (1 - t) ** 2.4 * min(1, t * 60), .6); add(cu, 0, noise(.06, HI, 200, 1800, die(3), 82), .5)
save("chance_cup.wav", cu, HI, .42)

# ---------- the rocket ----------
# Lift-off: a soft rising rush of air.
rk = noise(1.8, HI, lambda t: 90 + 160 * t, lambda t: 700 + 1900 * t, lambda t: min(1, t * 5) * (1 - t) ** .8, 91)
add(rk, 0, sweep(1.8, 70, 130, lambda t: min(1, t * 4) * (1 - t) * .35), 1)
save("chance_rocket.wav", rk, HI, .42)
# Flying away: a quick whoosh past and into the distance.
fa = noise(.9, HI, lambda t: 300 + 900 * (1 - t), lambda t: 5200 * (1 - t) + 400, lambda t: math.sin(math.pi * t ** .35) * (1 - t) ** 1.5, 92)
add(fa, 0, sweep(.9, 900, 240, lambda t: (1 - t) ** 2 * .3, .5), 1)
save("chance_away.wav", fa, HI, .46)
# Cashing out: a bright double chime.
co = [0.0] * int(1.0 * HI)
for i, n in enumerate((84, 91)): add(co, int(i * .09 * HI), partials(midi(n), .8, HI, CELESTA), .8)
save("chance_cash.wav", co, HI, .42)

# ---------- scratch cards ----------
# Scratching: a short dry rasp of a coin on foil (played again and again while the finger moves).
for i in range(3):
    sc = noise(.11, HI, 1400, 7500, lambda t: math.sin(math.pi * t ** .5) * (1 - t) ** .7, 101 + i)
    r = random.Random(110 + i)
    for k in range(6): add(sc, int(r.uniform(0, .09) * HI), noise(.008, HI, 2500, 9000, die(3), 120 + k + i * 7), .5)
    save(f"chance_scratch_{i + 1}.wav", sc, HI, .3)
print("done")
