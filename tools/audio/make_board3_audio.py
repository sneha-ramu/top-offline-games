#!/usr/bin/env python3
"""Sounds for the third set of board games, made from scratch: dice in a leather cup and on felt, a pencil on a score pad,
slate stones on a thick wooden board, glass marbles in wooden holes and wooden walls sliding into grooves.
Usage: python3 tools/audio/make_board3_audio.py   -> writes WAVs into composeResources/files/audio (44.1 kHz mono 16-bit, peak at most .7)"""
import math, random
from make_audio import HI, MARIMBA, add, midi, noise, partials, save
from make_board_audio import knock

def die_click(seed, bright=1.0):
    """One plastic die touching another: a short bright click with two crooked tones."""
    r = random.Random(seed); f = r.uniform(2600, 4200) * bright
    out = partials(f, .035, HI, ((1, 1.0, .006), (1.47 + r.uniform(-.05, .05), .5, .004), (2.2, .2, .003)), attack=.0004)
    add(out, 0, noise(.012, HI, 2000, 11000, lambda t: (1 - t) ** 3, seed + 1), .6)
    return out

def dice():
    # Dice shaken in a leather cup: many clicks, a hollow body that comes and goes.
    out = [0.0] * int(.55 * HI); r = random.Random(700)
    for i in range(26):
        at = int((.03 + .45 * (i / 26) + r.uniform(-.015, .015)) * HI)
        add(out, at, die_click(710 + i, .8), r.uniform(.25, .7) * (.6 + .4 * math.sin(math.pi * i / 26)))
    add(out, 0, noise(.52, HI, 200, 1400, lambda t: math.sin(math.pi * t) ** 1.5 * (.6 + .4 * math.sin(2 * math.pi * 7 * t)), 750), .55)
    save("yatzy_shake.wav", out, HI, .52)
    # Dice landing on felt: soft thuds of the cloth, a few clicks as they meet, then quiet.
    for k in range(3):
        out = [0.0] * int(.50 * HI); r = random.Random(760 + k)
        for i in range(5):
            at = int((r.uniform(0, .09) + i * .012) * HI)
            add(out, at, noise(.05, HI, 60, 700, lambda t: (1 - t) ** 3, 770 + k * 10 + i), r.uniform(.6, 1.0))
            add(out, at, knock(r.uniform(260, 340), .07, .4, .2, 1500, 780 + k * 10 + i, .4), .35)
        for i in range(7):
            at = int((.02 + r.uniform(0, .30) ** 1.4) * HI)
            add(out, at, die_click(800 + k * 20 + i), r.uniform(.12, .38) * (1 - at / (.4 * HI)))
        save(f"yatzy_felt_{k+1}.wav", out, HI, .55)
    # A die picked up or set down on the cloth.
    hold = [0.0] * int(.16 * HI); add(hold, 0, noise(.04, HI, 120, 1200, lambda t: (1 - t) ** 3, 850), .9); add(hold, int(.004 * HI), die_click(851, .7), .35); add(hold, int(.004 * HI), knock(420, .08, .5, .2, 2000, 852, .5), .4)
    save("yatzy_hold.wav", hold, HI, .42)
    let = [0.0] * int(.14 * HI); add(let, 0, noise(.03, HI, 200, 2200, lambda t: (1 - t) ** 2, 860), .7); add(let, int(.003 * HI), die_click(861, .9), .25)
    save("yatzy_let.wav", let, HI, .32)
    # A pencil writes a number: two quick strokes of rough paper.
    out = [0.0] * int(.32 * HI)
    for i, (a, l) in enumerate(((0, .11), (.13, .14))):
        add(out, int(a * HI), noise(l, HI, lambda t: 1800 + 900 * t, lambda t: 6500 - 1500 * t, lambda t: math.sin(math.pi * t) ** .7 * (.7 + .3 * math.sin(2 * math.pi * 38 * t)), 870 + i), 1.0)
    save("yatzy_write.wav", out, HI, .36)
    # Farkle: the dice show nothing that scores.
    out = [0.0] * int(1.0 * HI)
    for i, n in enumerate((64, 60, 57)): add(out, int(i * .13 * HI), partials(midi(n), .7, HI, MARIMBA), .8)
    save("farkle_bust.wav", out, HI, .46)
    # Points banked: a warm rising run.
    out = [0.0] * int(1.0 * HI)
    for i, n in enumerate((67, 71, 74, 79, 83)): add(out, int(i * .055 * HI), partials(midi(n), .6, HI, MARIMBA), .7)
    save("farkle_bank.wav", out, HI, .48)

def stones():
    """Slate stones set on a thick wooden board: the sharp click of stone on wood, a short ring of the board below."""
    for k in range(3):
        r = random.Random(900 + k); out = [0.0] * int(.30 * HI)
        add(out, 0, partials(r.uniform(3300, 3900), .03, HI, ((1, 1.0, .005), (1.31, .6, .004), (2.04, .3, .003)), attack=.0003), .8)
        add(out, 0, noise(.010, HI, 2500, 12000, lambda t: (1 - t) ** 3, 910 + k), .7)
        add(out, int(.0015 * HI), knock(r.uniform(560, 640), .22, .9, .25, 4800, 920 + k, 1.4), .9)
        save(f"go_stone_{k+1}.wav", out, HI, .58)
    # Stones taken off and dropped into a bowl lid.
    out = [0.0] * int(.6 * HI); r = random.Random(940)
    for i in range(6):
        at = int((.03 + i * .07 + r.uniform(0, .02)) * HI)
        add(out, at, partials(r.uniform(2400, 3400), .06, HI, ((1, 1.0, .02), (1.42, .4, .012), (2.6, .2, .006)), attack=.0004), r.uniform(.4, .7))
        add(out, at, knock(r.uniform(380, 460), .1, .5, .2, 3000, 950 + i, .6), .3)
    save("go_capture.wav", out, HI, .50)

def marbles():
    """Glass marbles: a bright glassy tick with long, high, slightly crooked rings, and the wooden hole below."""
    for k in range(3):
        r = random.Random(1000 + k); f = r.uniform(2900, 3500); out = [0.0] * int(.45 * HI)
        add(out, 0, partials(f, .40, HI, ((1, 1.0, .09), (2.76, .5, .05), (5.4, .25, .03), (8.9, .1, .015)), attack=.0003), .55)
        add(out, 0, noise(.008, HI, 3000, 14000, lambda t: (1 - t) ** 3, 1010 + k), .6)
        add(out, int(.001 * HI), knock(r.uniform(480, 560), .12, .7, .3, 4000, 1020 + k, .7), .6)
        add(out, int((.045 + r.uniform(0, .01)) * HI), partials(f * 1.02, .2, HI, ((1, 1.0, .05), (2.76, .3, .03)), attack=.0003), .18)
        save(f"marble_click_{k+1}.wav", out, HI, .52)
    out = [0.0] * int(.22 * HI); add(out, 0, partials(3600, .2, HI, ((1, 1.0, .05), (2.76, .4, .03)), attack=.0003), .4); add(out, 0, noise(.06, HI, 900, 6000, lambda t: math.sin(math.pi * t), 1030), .25)
    save("marble_lift.wav", out, HI, .30)

def walls():
    """A wooden wall slid into its groove: a dry rub that rises, then a firm low knock as it seats."""
    out = [0.0] * int(.42 * HI)
    add(out, 0, noise(.20, HI, 400, lambda t: 1800 + 1400 * t, lambda t: math.sin(math.pi * t ** .6) ** 1.6, 1100), .5)
    add(out, int(.17 * HI), knock(205, .24, 1.0, 1.1, 2400, 1101, 1.1), 1.0)
    add(out, int(.205 * HI), knock(240, .10, .5, .3, 2600, 1102, .5), .25)
    save("wall_set.wav", out, HI, .62)
    save("wall_slide.wav", noise(.18, HI, 300, lambda t: 1500 + 800 * math.sin(math.pi * t), lambda t: math.sin(math.pi * t ** .7) ** 1.5, 1110), HI, .26)

if __name__ == "__main__":
    dice(); stones(); marbles(); walls()
