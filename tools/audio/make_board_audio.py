#!/usr/bin/env python3
"""Sounds for board games, built from scratch: turned wood on a wooden board, small discs, pawns that hop, a sliding snake.
Usage: python3 tools/audio/make_board_audio.py   -> writes WAVs into composeResources/files/audio"""
import math, random
from make_audio import HI, MARIMBA, add, midi, noise, partials, save

def knock(freq, dur, body, hit, dull, seed, ring=1.0):
    """A piece of wood set down: a few crooked tones of the board that die quickly, a thud and the touch of felt."""
    r = random.Random(seed); wob = lambda: 1 + r.uniform(-.03, .03)
    parts = [(1 * wob(), 1.0, .050 * ring), (2.31 * wob(), .55, .030 * ring), (3.87 * wob(), .28, .018 * ring), (5.9 * wob(), .12, .010 * ring)]
    b = partials(freq, dur, HI, parts, attack=.0012)
    b = [x * body for x in b]
    add(b, 0, noise(.030, HI, 90, dull, lambda t: (1 - t) ** 4, seed), hit)
    add(b, 0, noise(.075, HI, 60, 420, lambda t: (1 - t) ** 3, seed + 9), hit * 1.6)
    return b

def board():
    for i, f in enumerate((196, 211, 184)):
        save(f"board_place_{i+1}.wav", knock(f, .24, .9, 1.0, 2600 - i * 250, 11 + i), HI, .62)
    take = [0.0] * int(.34 * HI); add(take, 0, knock(402, .14, .7, .8, 5200, 31, .7), .75); add(take, int(.055 * HI), knock(188, .24, .9, 1.1, 2600, 33), 1.0)
    save("board_take.wav", take, HI, .68)
    lift = noise(.075, HI, 420, 3400, lambda t: math.sin(math.pi * t ** .5) ** 2, 41); add(lift, 0, knock(540, .07, .35, .10, 3000, 42, .5), .5)
    save("board_lift.wav", lift, HI, .26)
    save("board_slide.wav", noise(.20, HI, 260, lambda t: 1500 + 900 * math.sin(math.pi * t), lambda t: math.sin(math.pi * t ** .7) ** 1.5, 51), HI, .28)
    crown = [0.0] * int(.9 * HI)
    for i, n in enumerate((72, 76, 79, 84)): add(crown, int(i * .075 * HI), partials(midi(n), .6, HI, MARIMBA), .8)
    save("board_crown.wav", crown, HI, .50)
    check = [0.0] * int(.42 * HI)
    for i, f in enumerate((612, 740)): add(check, int(i * .115 * HI), knock(f, .24, 1.0, .25, 4200, 61 + i, 1.7), .9)
    save("board_check.wav", check, HI, .46)

def discs():
    """Two thin discs of bone and wood: brighter, shorter, with a tiny second touch."""
    for k in range(3):
        b = [0.0] * int(.15 * HI); add(b, 0, knock(930 + k * 85, .12, .8, .45, 7000, 71 + k, .55), 1.0); add(b, int((.026 + k * .004) * HI), knock(1180 + k * 60, .09, .6, .30, 7600, 81 + k, .4), .35)
        save(f"disc_flip_{k+1}.wav", b, HI, .46)

def race():
    for k in range(2): save(f"pawn_hop_{k+1}.wav", knock(468 + 36 * k, .16, 1.0, .35, 3600, 91 + k, 1.15), HI, .46)
    home = [0.0] * int(1.2 * HI)
    for i, n in enumerate((67, 71, 74, 79)): add(home, int(i * .09 * HI), partials(midi(n), .9, HI, MARIMBA), .8)
    save("pawn_home.wav", home, HI, .52)
    # Scales over wood: a soft hiss that sways as it goes and sinks at the end.
    sway = lambda t: .55 + .45 * math.sin(2 * math.pi * 5.2 * t + 3 * t * t)
    env = lambda t: min(1.0, t / .08) * (1 - t) ** .8 * sway(t)
    s = noise(1.15, HI, lambda t: 900 - 500 * t, lambda t: 5200 - 3300 * t, env, 101); add(s, 0, noise(1.15, HI, 160, 520, lambda t: min(1.0, t / .1) * (1 - t) * .9, 102), .8)
    save("snake_slide.wav", s, HI, .40)
    gulp = partials(150, .20, HI, ((1, 1.0, .07), (1.5, .3, .04)), attack=.02); save("snake_gulp.wav", gulp, HI, .40)

def flute():
    """Three soft notes on a wooden flute: breath, a slow vibrato, hardly any overtones."""
    out = [0.0] * int(1.15 * HI)
    for i, (n, at, long) in enumerate(((79, 0, .34), (83, .24, .34), (81, .50, .60))):
        f = midi(n); c = int(long * HI); air = noise(long, HI, f * .8, f * 2.2, lambda t: math.sin(math.pi * min(1, t)) ** .6, 120 + i); ph = 0.0
        for j in range(c):
            t = j / HI; k = j / c; env = min(1, t / .045) * min(1, (1 - k) / .35); ph += 2 * math.pi * f * (1 + .005 * math.sin(2 * math.pi * 5.2 * t) * min(1, t / .2)) / HI; v = (math.sin(ph) + .16 * math.sin(2 * ph) + .05 * math.sin(3 * ph)) * env * .8 + (air[j] if j < len(air) else 0) * env * .10
            if int(at * HI) + j < len(out): out[int(at * HI) + j] += v
    save("flute_call.wav", out, HI, .40)

if __name__ == "__main__":
    board(); discs(); race(); flute()
