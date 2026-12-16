#!/usr/bin/env python3
"""Sounds for the word games, built from scratch: ceramic letter tiles on a wooden tray, soft keys, paper cards,
a felt marker on paper, a wooden letter wheel with kalimba notes, and wax honeycomb.
Usage: python3 tools/audio/make_word_audio.py   -> writes WAVs into composeResources/files/audio"""
import math, random
from make_audio import HI, KALIMBA, CELESTA, MARIMBA, add, midi, noise, partials, save

def knock(freq, dur, body, hit, dull, seed, ring=1.0):
    """Something hard set down on wood: a few crooked tones that die quickly, a thud and a touch of grit."""
    r = random.Random(seed); wob = lambda: 1 + r.uniform(-.03, .03)
    parts = [(1 * wob(), 1.0, .045 * ring), (2.41 * wob(), .5, .026 * ring), (4.1 * wob(), .25, .014 * ring), (6.3 * wob(), .10, .008 * ring)]
    b = partials(freq, dur, HI, parts, attack=.0010)
    b = [x * body for x in b]
    add(b, 0, noise(.022, HI, 120, dull, lambda t: (1 - t) ** 4, seed), hit)
    return b

def tiles():
    # A key of the letter keyboard: a small, dry tock.
    key = knock(1350, .09, .55, .9, 6200, 3, .45); add(key, 0, noise(.012, HI, 1800, 9000, lambda t: (1 - t) ** 2, 4), .35)
    save("word_key.wav", key, HI, .34)
    back = knock(880, .09, .5, .7, 4200, 5, .4); save("word_back.wav", back, HI, .26)
    # An ivory tile set into its wooden well.
    save("word_tile_set.wav", knock(720, .16, .9, 1.0, 3800, 7, .8), HI, .46)
    # A tile turning over: a short rush of air and a porcelain click when it lands. Three pitches so a row sings.
    for k, f in enumerate((1180, 1320, 1480)):
        b = noise(.11, HI, 900, 5200, lambda t: math.sin(math.pi * t) ** 2, 11 + k); c = [0.0] * int(.24 * HI)
        add(c, 0, b, .5); add(c, int(.085 * HI), partials(f, .15, HI, ((1, 1.0, .05), (2.76, .45, .025), (5.4, .2, .012)), .0008), .8)
        add(c, int(.085 * HI), noise(.015, HI, 1500, 8000, lambda t: (1 - t) ** 3, 21 + k), .5)
        save(f"word_flip_{k+1}.wav", c, HI, .44)
    # Not a word: two soft, low taps, like a head shaking.
    no = knock(240, .14, 1.0, .6, 1500, 31, .9); add(no, int(.11 * HI), knock(205, .14, 1.0, .5, 1400, 32, .9), .85)
    save("word_no.wav", no, HI, .36)

def cards():
    # A word card picked up from the table and set down.
    pick = noise(.07, HI, 600, 4800, lambda t: math.sin(math.pi * t ** .6) ** 2, 41); add(pick, int(.02 * HI), knock(980, .07, .35, .3, 5200, 42, .4), .6)
    save("word_card_pick.wav", pick, HI, .30)
    drop = noise(.06, HI, 400, 3600, lambda t: (1 - t) ** 2, 43); add(drop, 0, knock(640, .08, .4, .35, 4000, 44, .5), .7)
    save("word_card_drop.wav", drop, HI, .26)
    # A group found: four cards gather and a warm chord rises.
    found = [0.0] * int(1.3 * HI)
    for i, n in enumerate((69, 73, 76, 81)): add(found, int(i * .07 * HI), partials(midi(n), 1.0, HI, CELESTA), .75 - i * .08)
    save("word_group.wav", found, HI, .46)

def marker():
    # A felt marker drawn across paper: a soft squeak that rises with the stroke.
    m = noise(.26, HI, lambda t: 700 + 500 * t, lambda t: 2600 + 1600 * t, lambda t: math.sin(math.pi * min(1, t * 1.2)) ** 1.5, 51)
    save("word_marker.wav", m, HI, .26)
    # A word found: a small glass bell.
    for k, n in enumerate((79, 83, 86)):
        b = partials(midi(n), .9, HI, ((1, 1.0, .5), (2.76, .3, .18), (5.4, .12, .07)), .001); save(f"word_found_{k+1}.wav", b, HI, .40)

def wheel():
    # Each letter on the wheel is a kalimba note; a longer word climbs higher (C major pentatonic).
    for k, n in enumerate((72, 74, 76, 79, 81, 84, 86, 88)):
        b = partials(midi(n), .7, HI, KALIMBA, .002); add(b, 0, noise(.01, HI, 1200, 6000, lambda t: (1 - t) ** 3, 61 + k), .15)
        save(f"wheel_note_{k+1}.wav", b, HI, .40)
    # Letters flying into the crossword land with a soft wooden pop.
    save("wheel_land.wav", knock(820, .12, .8, .5, 4200, 71, .6), HI, .36)
    shuffle = noise(.32, HI, 300, lambda t: 1800 + 1800 * math.sin(math.pi * t), lambda t: math.sin(math.pi * t) ** 1.2, 73)
    save("wheel_shuffle.wav", shuffle, HI, .30)

def hive():
    # A letter cell pressed: a soft knock on wax.
    for k, f in enumerate((520, 560, 600)): save(f"hive_tap_{k+1}.wav", knock(f, .12, .7, .9, 2400, 81 + k, .55), HI, .34)
    # A good word: a warm bell. A long word adds a second, higher bell.
    for k, n in enumerate((74, 77, 81)):
        b = partials(midi(n), 1.2, HI, ((1, 1.0, .6), (2.0, .25, .35), (3.01, .12, .2), (4.2, .05, .1)), .002); save(f"hive_word_{k+1}.wav", b, HI, .42)
    # Every letter in one word: a run of bells.
    p = [0.0] * int(2.0 * HI)
    for i, n in enumerate((74, 77, 81, 84, 86, 89, 93)): add(p, int(i * .085 * HI), partials(midi(n), 1.2, HI, CELESTA), .8 - i * .06)
    save("hive_pangram.wav", p, HI, .50)

if __name__ == "__main__":
    tiles(); cards(); marker(); wheel(); hive()
