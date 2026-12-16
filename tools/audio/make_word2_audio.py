#!/usr/bin/env python3
"""Sounds for the second set of word games: a typewriter and wax seal (Cryptogram), a glassy well and little
friends floating home (Word Rescue), a stage drum and reveal (Impostor), sea-glass tiles (Word Swipe),
ivory tiles on a walnut rack (Anagram Tiles) and wooden ladder rungs (Word Ladder).
Usage: python3 tools/audio/make_word2_audio.py   -> writes WAVs into composeResources/files/audio"""
import math, random
from make_audio import HI, KALIMBA, CELESTA, MARIMBA, add, midi, noise, partials, save

def knock(freq, dur, body, hit, dull, seed, ring=1.0):
    """Something hard set down on wood: a few crooked tones that die quickly and a short thud."""
    r = random.Random(seed); wob = lambda: 1 + r.uniform(-.03, .03)
    parts = [(1 * wob(), 1.0, .045 * ring), (2.41 * wob(), .5, .026 * ring), (4.1 * wob(), .25, .014 * ring), (6.3 * wob(), .10, .008 * ring)]
    b = partials(freq, dur, HI, parts, attack=.0010); b = [x * body for x in b]
    add(b, 0, noise(.022, HI, 120, dull, lambda t: (1 - t) ** 4, seed), hit)
    return b

def crypto():
    # A typewriter key: a sharp metal tick and a type bar striking paper on a platen.
    k = [0.0] * int(.1 * HI); add(k, 0, noise(.012, HI, 2500, 9000, lambda t: (1 - t) ** 2, 101), 1.0); add(k, int(.018 * HI), knock(410, .07, .6, 1.0, 2600, 102, .3), .9)
    save("crypto_key.wav", k, HI, .36)
    # The wax seal pressed down: a soft dull thump, then a warm low chime.
    seal = [0.0] * int(1.05 * HI); add(seal, 0, knock(150, .28, 1.0, 1.0, 900, 103, 1.2)); add(seal, int(.12 * HI), partials(midi(64), .9, HI, MARIMBA, .002), .5)
    save("crypto_seal.wav", seal, HI, .46)

def rescue():
    # A friend reaches the floor and floats away in a bubble: a bright, rising three-note chirp and a pop.
    b = [0.0] * int(1.0 * HI)
    for i, n in enumerate((79, 84, 88)): add(b, int(i * .075 * HI), partials(midi(n), .45, HI, KALIMBA, .002), .8 - i * .12)
    add(b, 0, noise(.03, HI, 1500, 7000, lambda t: (1 - t) ** 3, 111), .35)
    save("rescue_friend.wav", b, HI, .44)
    # Blocks of moonstone settling in the glass well.
    save("rescue_land.wav", knock(520, .14, .8, .8, 3000, 112, .5), HI, .34)

def impostor():
    # A short drum roll on a stage, ending on one firm hit.
    roll = [0.0] * int(1.0 * HI); r = random.Random(121)
    for i in range(14):
        add(roll, int(i * .045 * HI), knock(150 + r.uniform(-8, 8), .09, .5 + i * .03, .9, 1100, 122 + i, .7), .4 + i * .035)
    add(roll, int(.68 * HI), knock(110, .3, 1.0, 1.0, 900, 140, 1.3), 1.0)
    save("impostor_drum.wav", roll, HI, .5)
    # The card turned over: paper slide and a soft bell.
    peek = [0.0] * int(.6 * HI); add(peek, 0, noise(.08, HI, 700, 4800, lambda t: math.sin(math.pi * t) ** 2, 141)); add(peek, int(.06 * HI), partials(midi(81), .5, HI, CELESTA, .002), .55)
    save("impostor_peek.wav", peek, HI, .38)

def swipe():
    # A word lifts out of the tray: glassy taps rising.
    b = [0.0] * int(.8 * HI)
    for i, n in enumerate((76, 81, 85, 88)): add(b, int(i * .05 * HI), partials(midi(n), .4, HI, ((1, 1.0, .35), (2.9, .3, .12), (5.1, .1, .05)), .001), .7)
    save("swipe_clear.wav", b, HI, .42)

def anagram():
    # Ivory tile picked from a walnut rack and set in the tray.
    save("anagram_tile.wav", knock(980, .1, .7, .9, 5200, 151, .5), HI, .34)

def ladder():
    # Stepping up a wooden rung: a hollow knock tuned up a little each time.
    for k, n in enumerate((60, 62, 64, 67, 69, 72)):
        b = [0.0] * int(.34 * HI); add(b, 0, knock(midi(n), .22, .9, .7, 2600, 161 + k, 1.0)); add(b, 0, partials(midi(n + 12), .3, HI, MARIMBA, .002), .35)
        save(f"ladder_rung_{k+1}.wav", b, HI, .40)

if __name__ == "__main__":
    crypto(); rescue(); impostor(); swipe(); anagram(); ladder()
