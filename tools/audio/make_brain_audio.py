#!/usr/bin/env python3
"""Sounds for the brain games: paper riddle cards and a sleepy owl (Brain Riddles), brass tags and a turning
globe (Atlas Trivia), paint pots and a soft studio clock (Colour Clash), glass tiles (Memory Grid), six singing
pond stones (Echo Lights) and wooden number blocks and cards (Number Hunt).
Usage: python3 tools/audio/make_brain_audio.py   -> writes WAVs into composeResources/files/audio"""
import math, random
from make_audio import HI, KALIMBA, CELESTA, MARIMBA, add, midi, noise, partials, save

def knock(freq, dur, body, hit, dull, seed, ring=1.0):
    """Something hard set down: a few crooked tones that die quickly and a short thud."""
    r = random.Random(seed); wob = lambda: 1 + r.uniform(-.03, .03)
    parts = [(1 * wob(), 1.0, .045 * ring), (2.41 * wob(), .5, .026 * ring), (4.1 * wob(), .25, .014 * ring), (6.3 * wob(), .10, .008 * ring)]
    b = partials(freq, dur, HI, parts, attack=.0010); b = [x * body for x in b]
    add(b, 0, noise(.022, HI, 120, dull, lambda t: (1 - t) ** 4, seed), hit)
    return b

GLASS = ((1, 1.0, .9), (2.32, .35, .5), (4.25, .18, .25), (6.8, .06, .12))
BOWL = ((1, 1.0, 1.6), (1.007, .6, 1.5), (2.71, .3, .7), (5.1, .12, .3))

def riddles():
    save("riddle_tap.wav", knock(700, .1, .6, 1.0, 3400, 201, .4), HI, .32)
    good = [0.0] * int(.9 * HI)
    for i, n in enumerate((72, 76, 79)): add(good, int(i * .07 * HI), partials(midi(n), .6, HI, KALIMBA, .002), .8 - i * .1)
    save("riddle_right.wav", good, HI, .44)
    bad = [0.0] * int(.42 * HI); add(bad, 0, knock(190, .2, 1.0, .8, 900, 202, .9)); add(bad, int(.12 * HI), knock(160, .2, .9, .7, 800, 203, .9), .8)
    save("riddle_wrong.wav", bad, HI, .34)
    lamp = [0.0] * int(.9 * HI); add(lamp, 0, noise(.012, HI, 2000, 8000, lambda t: (1 - t) ** 2, 204), .6); add(lamp, int(.03 * HI), partials(midi(84), .8, HI, CELESTA, .002), .6)
    save("riddle_hint.wav", lamp, HI, .36)
    # A sleepy owl: two soft hollow hoots that bend down a little.
    owl = [0.0] * int(1.1 * HI)
    for k, (at, f) in enumerate(((0, 392), (.38, 370))):
        n = int(.3 * HI); part = []
        ph = 0.0
        for i in range(n):
            t = i / n; fr = f * (1.02 - .06 * t); ph += 2 * math.pi * fr / HI
            env = math.sin(math.pi * t) ** 1.5
            part.append((math.sin(ph) + .18 * math.sin(2 * ph)) * env)
        add(owl, int(at * HI), part, .9)
        add(owl, int(at * HI), noise(.3, HI, 300, 1500, lambda t: math.sin(math.pi * t) ** 2 * .3, 205 + k), .5)
    save("riddle_owl.wav", owl, HI, .40)

def atlas():
    save("atlas_tap.wav", knock(1250, .09, .6, .8, 6000, 211, .4), HI, .30)
    good = [0.0] * int(1.0 * HI)
    for i, n in enumerate((79, 84)): add(good, int(i * .09 * HI), partials(midi(n), .8, HI, CELESTA, .002), .8)
    save("atlas_right.wav", good, HI, .42)
    bad = partials(midi(50), .35, HI, ((1, 1, .09), (2.02, .3, .05), (3.1, .1, .02)), .004); add(bad, 0, noise(.05, HI, 200, 1200, lambda t: (1 - t) ** 3, 212), .5)
    save("atlas_wrong.wav", bad, HI, .32)
    save("atlas_spin.wav", noise(.6, HI, lambda t: 300 + 500 * t, lambda t: 1200 + 2400 * math.sin(math.pi * t), lambda t: math.sin(math.pi * t) ** 2, 213), HI, .26)
    fan = [0.0] * int(1.6 * HI)
    for i, n in enumerate((72, 76, 79, 84)): add(fan, int(i * .1 * HI), partials(midi(n), 1.1, HI, CELESTA, .002), .7)
    save("atlas_round.wav", fan, HI, .44)

def clash():
    save("clash_good.wav", partials(midi(76), .35, HI, MARIMBA, .002), HI, .40)
    miss = knock(140, .18, 1.0, .9, 700, 221, .8)
    save("clash_miss.wav", miss, HI, .32)
    save("clash_tick.wav", knock(2100, .05, .5, 1.0, 9000, 222, .25), HI, .22)
    go = [0.0] * int(.9 * HI); add(go, 0, partials(midi(81), .8, HI, CELESTA, .002), .8); add(go, int(.06 * HI), partials(midi(88), .7, HI, CELESTA, .002), .5)
    save("clash_go.wav", go, HI, .40)
    end = [0.0] * int(1.8 * HI); add(end, 0, partials(midi(57), 1.7, HI, BOWL, .004), 1.0); add(end, 0, partials(midi(64), 1.6, HI, BOWL, .004), .6)
    save("clash_end.wav", end, HI, .44)

def grid():
    sh = [0.0] * int(.7 * HI)
    for i, n in enumerate((84, 88, 91)): add(sh, int(i * .03 * HI), partials(midi(n), .6, HI, GLASS, .002), .5)
    add(sh, 0, noise(.3, HI, 3000, 9000, lambda t: (1 - t) ** 2, 231), .2)
    save("grid_flash.wav", sh, HI, .32)
    save("grid_tap.wav", partials(midi(79), .4, HI, GLASS, .001), HI, .34)
    save("grid_miss.wav", knock(230, .22, 1.0, .5, 1200, 232, 1.1), HI, .32)
    save("grid_turn.wav", noise(.5, HI, lambda t: 200 + 600 * t, lambda t: 900 + 3000 * t, lambda t: math.sin(math.pi * t) ** 2, 233), HI, .24)
    up = [0.0] * int(1.1 * HI)
    for i, n in enumerate((79, 83, 86, 91)): add(up, int(i * .07 * HI), partials(midi(n), .7, HI, GLASS, .001), .7)
    save("grid_clear.wav", up, HI, .40)

def echo():
    # Six stones that sing like a struck bowl over water, a major pentatonic so any order sounds kind.
    for k, n in enumerate((60, 62, 64, 67, 69, 72)):
        b = [0.0] * int(1.4 * HI); add(b, 0, partials(midi(n), 1.35, HI, BOWL, .004), 1.0); add(b, 0, partials(midi(n + 12), .5, HI, KALIMBA, .002), .25)
        add(b, 0, noise(.03, HI, 400, 2400, lambda t: (1 - t) ** 3, 241 + k), .25)
        save(f"echo_stone_{k+1}.wav", b, HI, .46)
    miss = [0.0] * int(.6 * HI); ph = 0.0
    for i in range(int(.4 * HI)):
        t = i / (.4 * HI); ph += 2 * math.pi * (300 - 160 * t) / HI; miss[i] = math.sin(ph) * math.sin(math.pi * min(1, t * 3)) * (1 - t) ** 1.5
    save("echo_miss.wav", miss, HI, .30)

def hunt():
    for k, n in enumerate((72, 74, 76, 79, 81)):
        save(f"hunt_block_{k+1}.wav", knock(midi(n), .14, .8, .6, 4200, 251 + k, .7), HI, .34)
    save("hunt_miss.wav", knock(180, .16, 1.0, .6, 900, 258, .7), HI, .28)
    save("hunt_card.wav", noise(.12, HI, 700, 4500, lambda t: math.sin(math.pi * t) ** 2, 259), HI, .28)
    join = [0.0] * int(.8 * HI); add(join, 0, noise(.05, HI, 900, 5000, lambda t: (1 - t) ** 2, 260), .4); add(join, int(.02 * HI), partials(midi(81), .7, HI, KALIMBA, .002), .8)
    save("hunt_join.wav", join, HI, .40)

if __name__ == "__main__":
    riddles(); atlas(); clash(); grid(); echo(); hunt()
