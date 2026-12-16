#!/usr/bin/env python3
"""Natural sounds for the matching and merging games: ceramic tiles, castle stone and wood, glass and water,
glass beads, fruit. Everything is modelled (struck plates, drops of air in water, filtered noise); no samples.
Usage: python3 tools/audio/make_match_audio.py"""
import math, random
from make_audio import HI, add, noise, partials, save, midi

R = random.Random(21)
blank = lambda sec: [0.0] * int(sec * HI)
hit = lambda dur, lo, hi, seed: noise(dur, HI, lo, hi, lambda t: (1 - t) ** 4, seed)

def plate(f, dur, ring, seed, bright=1.0):
    """A small fired-clay tile: a few uneven modes that die at once, and the click of the touch."""
    b = partials(f, dur, HI, ((1, 1, ring), (1.83, .55 * bright, ring * .7), (2.74, .34 * bright, ring * .45), (4.21, .16 * bright, ring * .25)), .0008)
    add(b, 0, hit(.012, 900, 7000, seed), .5 * bright)
    return b

def wood(f, dur, ring, seed):
    b = partials(f, dur, HI, ((1, 1, ring), (2.57, .40, ring * .5), (4.9, .14, ring * .25)), .001)
    add(b, 0, hit(.018, 200, 2400, seed), .7)
    return b

def water(dur, low, high, seed, thick=1.0):
    """Pouring is many small air bubbles ringing one after another. The tube fills, so they ring higher."""
    r = random.Random(seed); b = blank(dur + .22); t = 0.0
    while t < dur:
        u = t / dur; f = (low + (high - low) * u) * 2 ** r.gauss(0, .34); ring = r.uniform(.012, .040) * (700 / f) ** .4
        n = int(min(.16, ring * 5) * HI); at = int(t * HI); ph = 0.0; level = r.uniform(.25, 1) ** 2 * min(1, t / .05) * min(1, (dur - t) / .07 + .15)
        for i in range(n):
            ph += 2 * math.pi * f * (1 + .55 * i / n) / HI
            if at + i < len(b): b[at + i] += math.sin(ph) * math.exp(-i / (ring * HI)) * min(1, i / 60) * level
        t += r.expovariate(95 * thick)
    hiss = noise(dur, HI, 500, lambda u: 1500 + 1700 * u, lambda u: min(1, u / .10) * min(1, (1 - u) / .14) * .22, seed)
    add(b, 0, hiss); return b

def bubble(f, ring, bend, dur):
    out = []; ph = 0.0
    for i in range(int(dur * HI)):
        u = i / HI; ph += 2 * math.pi * f * (1 + bend * min(1, u / (ring * 3))) / HI
        out.append(math.sin(ph) * math.exp(-u / ring) * min(1, i / 50))
    return out

# Tiles and ceramic
b = plate(1480, .14, .016, 1); add(b, 0, wood(410, .10, .014, 2), .35); save("tile_lift.wav", b, HI, .34)
b = wood(330, .20, .026, 3); add(b, 0, plate(1260, .16, .018, 4), .55); save("tile_set.wav", b, HI, .42)
b = blank(.75)
for at, f, g in ((0, 1480, .8), (.045, 1660, .8), (.09, 1975, 1)): add(b, int(at * HI), plate(f, .2, .02, int(f)), g * .55)
for n, at, g in ((72, .05, .55), (79, .10, .5), (84, .15, .42)): add(b, int(at * HI), partials(midi(n), .55, HI, ((1, 1, .16), (3.93, .18, .05)), .003), g)
save("tile_trio.wav", b, HI, .50)
b = noise(.16, HI, lambda t: 700 + 500 * t, lambda t: 2100 + 900 * t, lambda t: math.sin(math.pi * t ** .6) ** 2, 8); save("clay_slide.wav", b, HI, .20)
b = plate(1180, .34, .050, 9, .8); add(b, int(.012 * HI), wood(392, .2, .030, 10), .6); add(b, 0, partials(1174.7, .34, HI, ((.5, 1, .09), (1, .35, .05)), .002), .6); save("clay_merge.wav", b, HI, .46)

# Castle
def crumble(dur, n, lo, hi, seed, fall=2.4):
    r = random.Random(seed); b = blank(dur + .1)
    for k in range(n):
        at = dur * r.random() ** fall; f = r.uniform(lo, hi); ring = r.uniform(.005, .016)
        add(b, int(at * HI), partials(f, .09, HI, ((1, 1, ring), (2.3, .5, ring * .6)), .0006), r.uniform(.25, 1) * (1 - at / dur * .7))
    return b
b = crumble(.40, 26, 240, 1500, 31); add(b, 0, noise(.30, HI, 90, 900, lambda t: (1 - t) ** 3, 32), 1.6); save("castle_stone.wav", b, HI, .52)
b = crumble(.30, 18, 380, 2400, 33); add(b, 0, noise(.05, HI, 600, 5200, lambda t: (1 - t) ** 2, 34), 1.5); add(b, 0, wood(210, .25, .035, 35), 1.4); save("castle_crate.wav", b, HI, .55)
b = blank(.42)
for k, (n, at) in enumerate(((74, 0), (78, .03), (81, .06))): add(b, int(at * HI), partials(midi(n), .34, HI, ((1, 1, .07), (2.76, .30, .035), (5.4, .12, .015)), .0015), .6)
add(b, 0, noise(.09, HI, 140, 1500, lambda t: (1 - t) ** 3, 36), 1.5); save("castle_blast.wav", b, HI, .48)
b = partials(62, .7, HI, ((1, 1, .17), (1.6, .45, .08)), .003); add(b, 0, noise(.5, HI, 70, lambda t: 2200 * (1 - t) ** 2 + 120, lambda t: (1 - t) ** 3, 37), 1.6); add(b, int(.04 * HI), crumble(.4, 18, 260, 1300, 38), .5); save("castle_boom.wav", b, HI, .64)
b = blank(.6); add(b, 0, wood(262, .22, .03, 39)); add(b, int(.11 * HI), wood(294, .22, .03, 40), .9); add(b, int(.22 * HI), wood(330, .3, .04, 41), 1)
add(b, int(.22 * HI), partials(midi(81), .3, HI, ((1, 1, .1), (2, .2, .05)), .003), .4); save("castle_build.wav", b, HI, .50)

# Glass and water
for k, dur in enumerate((.42, .62, .84, 1.06)): save(f"tube_pour_{k + 1}.wav", water(dur, 430, 900, 50 + k), HI, .44)
b = partials(1890, .26, HI, ((1, 1, .035), (2.32, .45, .022), (4.25, .2, .010)), .0008); add(b, 0, hit(.006, 2000, 9000, 55), .3); save("tube_lift.wav", b, HI, .22)
b = partials(1320, .30, HI, ((1, 1, .030), (2.32, .4, .02)), .001); add(b, 0, wood(250, .16, .02, 56), .7); save("tube_set.wav", b, HI, .26)
b = blank(1.25); add(b, 0, bubble(300, .030, .9, .16), .9)
for n, at, g in ((76, .06, .7), (83, .13, .6), (88, .20, .5)): add(b, int(at * HI), partials(midi(n), 1.0, HI, ((1, 1, .30), (2.32, .22, .12), (4.25, .08, .04)), .002), g)
save("tube_full.wav", b, HI, .46)

# Glass beads for the number chain, one clean note each; the game raises it step by step
b = partials(midi(67), .42, HI, ((1, 1, .10), (2.0, .20, .06), (5.2, .10, .018)), .0015); add(b, 0, hit(.008, 1500, 8000, 60), .35); save("bead_note.wav", b, HI, .40)
b = blank(.6)
for k, at in enumerate((0, .035, .07, .105)): add(b, int(at * HI), plate(1900 + 260 * k, .12, .014, 61 + k), .4)
add(b, int(.10 * HI), partials(midi(60), .5, HI, ((1, 1, .13), (2, .3, .08), (3.93, .12, .04)), .003), 1); save("bead_join.wav", b, HI, .50)

# Fruit
b = noise(.13, HI, 260, lambda t: 1600 - 900 * t, lambda t: math.sin(math.pi * t ** .7) ** 2, 70); save("fruit_let_go.wav", b, HI, .18)
b = partials(150, .16, HI, ((1, 1, .030), (1.9, .35, .016)), .002); add(b, 0, noise(.04, HI, 120, 900, lambda t: (1 - t) ** 3, 71), 1.1); save("fruit_land.wav", b, HI, .34)
b = blank(.42); add(b, 0, noise(.14, HI, 350, lambda t: 2600 - 1500 * t, lambda t: math.sin(math.pi * t ** .45) ** 2, 72), 1.0)
add(b, int(.02 * HI), bubble(340, .045, 1.1, .25), 1.0); add(b, int(.075 * HI), bubble(620, .030, .8, .2), .55); add(b, int(.12 * HI), bubble(880, .022, .7, .15), .35)
add(b, int(.03 * HI), partials(midi(72), .35, HI, ((1, 1, .08), (3.93, .2, .03)), .003), .35); save("fruit_melt.wav", b, HI, .52)
