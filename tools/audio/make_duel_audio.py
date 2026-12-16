#!/usr/bin/env python3
"""Sounds for the second set of board games, made from scratch: discs that land in a standing frame, seeds in wooden pits,
dominoes on a table, water and a soft hit for the fleet game.
Usage: python3 tools/audio/make_duel_audio.py   -> writes WAVs into composeResources/files/audio (44.1 kHz mono 16-bit, peak at most .7)"""
import math, random
from make_audio import HI, MARIMBA, add, midi, noise, partials, save
from make_board_audio import knock

def frame():
    """A thick disc dropping into a wooden frame: a hollow clack on the disc below and a small bounce."""
    for k in range(3):
        out = [0.0] * int(.30 * HI)
        add(out, 0, knock(610 + k * 47, .16, .9, .7, 5200, 201 + k, 1.25), 1.0)
        add(out, 0, noise(.05, HI, 900, 4200, lambda t: (1 - t) ** 5, 211 + k), .35)
        add(out, int((.075 + k * .008) * HI), knock(660 + k * 40, .10, .7, .35, 5600, 221 + k, .8), .32)
        add(out, int((.125 + k * .006) * HI), knock(690 + k * 30, .06, .5, .2, 6000, 231 + k, .5), .10)
        save(f"fourrow_drop_{k+1}.wav", out, HI, .58)

def seeds():
    """A small round seed falling into a carved pit: a bright tick, a softer roll against the wall."""
    for k in range(4):
        r = random.Random(300 + k); out = [0.0] * int(.20 * HI)
        f = 2300 + k * 180
        add(out, 0, partials(f, .06, HI, ((1, 1.0, .012), (1.62, .45, .008), (2.71, .2, .005)), attack=.0006), .8)
        add(out, 0, noise(.025, HI, 1500, 9000, lambda t: (1 - t) ** 4, 310 + k), .5)
        add(out, int(.040 * HI), knock(420 + k * 30, .10, .5, .25, 3000, 320 + k, .6), .35)
        add(out, int((.075 + r.uniform(0, .02)) * HI), partials(f * 1.07, .04, HI, ((1, 1.0, .008), (1.6, .4, .005)), attack=.0006), .25)
        save(f"seed_drop_{k+1}.wav", out, HI, .46)
    # Many seeds swept up together.
    out = [0.0] * int(.55 * HI); r = random.Random(340)
    for i in range(16):
        at = int((r.uniform(0, .32) ** 1.3) * HI); f = r.uniform(1900, 3100)
        add(out, at, partials(f, .05, HI, ((1, 1.0, .010), (1.62, .4, .006)), attack=.0006), r.uniform(.25, .6))
    add(out, 0, noise(.40, HI, 700, 5000, lambda t: math.sin(math.pi * t ** .6) ** 2, 341), .25)
    save("seed_scoop.wav", out, HI, .50)

def dominoes():
    """A heavy tile set down on a table: a low knock with a short click of the edge."""
    for k in range(3):
        out = [0.0] * int(.30 * HI)
        add(out, 0, partials(1800 + k * 120, .05, HI, ((1, 1.0, .010), (2.3, .4, .006)), attack=.0005), .5)
        add(out, int(.004 * HI), knock(330 + k * 25, .22, 1.0, .9, 3800, 401 + k, 1.0), 1.0)
        add(out, int(.004 * HI), noise(.06, HI, 200, 2500, lambda t: (1 - t) ** 3, 411 + k), .4)
        save(f"domino_click_{k+1}.wav", out, HI, .60)
    save("domino_slide.wav", noise(.26, HI, 300, lambda t: 1700 + 700 * math.sin(math.pi * t), lambda t: math.sin(math.pi * t ** .6) ** 1.4, 421), HI, .30)

def sea():
    """Water and a soft, far hit: nothing harsh."""
    out = [0.0] * int(.9 * HI)
    add(out, 0, noise(.85, HI, lambda t: 300 + 500 * t, lambda t: 5200 - 3800 * t, lambda t: min(1, t / .02) * (1 - t) ** 2.2, 501), 1.0)
    add(out, 0, noise(.30, HI, 80, 500, lambda t: (1 - t) ** 3, 502), .9)
    for i in range(10):
        r = random.Random(510 + i); at = int(r.uniform(.12, .55) * HI); f = r.uniform(700, 1500)
        add(out, at, partials(f, .06, HI, ((1, 1.0, .02), (1.5, .3, .01)), attack=.004), r.uniform(.08, .2))
    save("sea_splash.wav", out, HI, .55)
    hit = [0.0] * int(1.1 * HI)
    add(hit, 0, partials(62, .9, HI, ((1, 1.0, .25), (1.6, .5, .12), (2.4, .2, .06)), attack=.004), 1.0)
    add(hit, 0, noise(.9, HI, 60, lambda t: 2400 * (1 - t) ** 2 + 150, lambda t: min(1, t / .01) * (1 - t) ** 2.5, 520), 1.1)
    add(hit, int(.05 * HI), knock(240, .25, .6, .5, 2000, 521, .8), .5)
    save("sea_hit.wav", hit, HI, .62)
    shot = noise(.32, HI, lambda t: 500 + 900 * t, lambda t: 2400 + 3600 * t, lambda t: math.sin(math.pi * t ** .4) ** 2 * (1 - t), 530)
    add(shot, 0, partials(110, .12, HI, ((1, 1.0, .04),), attack=.003), .5)
    save("sea_shot.wav", shot, HI, .40)
    sink = [0.0] * int(1.6 * HI)
    for i, n in enumerate((60, 55, 52, 48)): add(sink, int(i * .14 * HI), partials(midi(n), .9, HI, MARIMBA), .7)
    add(sink, 0, noise(1.5, HI, 120, 900, lambda t: min(1, t / .1) * (1 - t) ** 1.5, 540), .5)
    save("sea_sink.wav", sink, HI, .50)

def chimes():
    """A small board taken: three soft marimba notes going up."""
    out = [0.0] * int(1.0 * HI)
    for i, n in enumerate((72, 76, 79)): add(out, int(i * .07 * HI), partials(midi(n), .7, HI, MARIMBA), .8)
    save("duel_claim.wav", out, HI, .46)

if __name__ == "__main__":
    frame(); seeds(); dominoes(); sea(); chimes()
