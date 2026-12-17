#!/usr/bin/env python3
"""Sounds for the fifth set of quick arcade games: Bubble Cannon, Bus Jam, Screw Jam, Chicken Cross and Knife Duel.
Everything is made from shaped noise, swept sines and struck or bell models; nothing is recorded or copied.
Each file is 44.1 kHz mono 16-bit, at most 2 s, peak at most .7.
Usage: python3 tools/audio/make_arcade5_audio.py [game ...]   (no names: every game)"""
import math, random, sys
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

def bloop(dur, f0, f1, seed, fizz=.2, shape=.5):
    """A water bubble: a quick sine glide upward (a bubble's ring as it forms) with a little fizz."""
    b = sweep(dur, f0, f1, lambda t: (1 - t) ** 2.2 * min(1, t * 90), shape)
    add(b, 0, noise(dur * .6, HI, 1500, 7000, die(3), seed), fizz)
    return b

def bubble():
    # The cannon puffs a bubble out: a soft pneumatic thump with a deep rising bloop.
    f = noise(.18, HI, 120, lambda t: 1800 - 1200 * t, lambda t: (1 - t) ** 2.4 * min(1, t * 70), 501)
    add(f, 0, sweep(.2, 160, 420, lambda t: math.sin(math.pi * min(1, t * 1.3)) * (1 - t), .55), .75)
    add(f, int(.02 * HI), bloop(.09, 500, 1100, 502, .1), .35); save("bubble_fire.wav", f, HI, .44)
    # The bubble brushes the side wall: a soft wet tick.
    save("bubble_wall.wav", bloop(.06, 1300, 2100, 503, .15), HI, .2)
    # The bubble snaps into the cluster: a rubbery little plip.
    st = sweep(.1, 520, 320, lambda t: (1 - t) ** 3 * min(1, t * 80), .4); add(st, 0, noise(.03, HI, 600, 3500, die(4), 504), .3)
    add(st, 0, partials(980, .06, HI, ((1, 1, .012), (2.3, .3, .006))), .25); save("bubble_stick.wav", st, HI, .34)
    # A bubble pops: a bright wet pop with a ring (the game raises it a step for each bubble in a row).
    po = bloop(.11, 620, 1700, 505, .35, .35); add(po, 0, partials(midi(81), .18, HI, ((1, 1, .04), (2.0, .25, .02))), .35)
    add(po, 0, noise(.025, HI, 2500, 10000, die(5), 506), .5); save("bubble_pop.wav", po, HI, .36)
    # Loose bubbles tumble down and land in the sand: a patter of soft plops.
    dr = [0.0] * int(.8 * HI); rnd = random.Random(507)
    for i in range(10):
        at = .02 + i * .06 + rnd.random() * .03; f0 = 260 + rnd.random() * 220
        add(dr, int(at * HI), bloop(.08, f0, f0 * 2.2, 508 + i, .15), .7 - i * .05)
    save("bubble_drop.wav", dr, HI, .34)
    # The dock comes down a row: a wooden creak and a heavy, muffled thud under water.
    dk = noise(.35, HI, lambda t: 250 + 300 * t, lambda t: 900 + 500 * math.sin(t * 20), lambda t: math.sin(math.pi * t) * .5, 509)
    add(dk, 0, sweep(.3, 330, 260, lambda t: math.sin(math.pi * t) * .4, 1, vib=18, vibf=26), .4)
    add(dk, int(.28 * HI), partials(72, .5, HI, ((1, 1, .14), (2.1, .5, .07), (3.3, .2, .03)), .002), 1.0)
    add(dk, int(.28 * HI), noise(.3, HI, 60, 700, die(2), 510), .6); save("bubble_dock.wav", dk, HI, .5)
    # Bubbles swap places: two quick blubs.
    sw = bloop(.07, 700, 1200, 511, .1); add(sw, int(.06 * HI), bloop(.07, 900, 1500, 512, .1), .8); save("bubble_swap.wav", sw, HI, .28)
    # The lagoon is clear: a rising run of bell bubbles.
    wn = [0.0] * int(1.6 * HI)
    for i, m in enumerate((72, 76, 79, 84, 88)): add(wn, int(i * .09 * HI), partials(midi(m), .9, HI, CELESTA, .002), .6 - .05 * i); add(wn, int(i * .09 * HI), bloop(.08, 700 + i * 150, 1500 + i * 300, 513 + i, .1), .25)
    save("bubble_win.wav", wn, HI, .45)
    # The bubbles reach the cannon: a slow, sinking, soft bloop.
    ls = sweep(.7, 420, 140, lambda t: (1 - t) ** 1.5 * min(1, t * 40), .7, vib=10, vibf=6); add(ls, 0, noise(.4, HI, 200, 1200, die(2), 518), .2)
    save("bubble_lose.wav", ls, HI, .4)

def bus():
    # A vehicle pulls away: a short, soft engine rev that rises.
    n = int(.55 * HI); go = [0.0] * n; ph = 0.0
    for i in range(n):
        t = i / n; f = 55 + 70 * t ** .7; ph += 2 * math.pi * f / HI
        go[i] = (math.sin(ph) + .5 * math.sin(2 * ph) + .25 * math.sin(3 * ph)) * math.sin(math.pi * min(1, t * 1.4)) * (1 - t * .5)
    add(go, 0, noise(.55, HI, 80, 900, lambda t: math.sin(math.pi * t) * .6, 601), .5); save("bus_go.wav", go, HI, .4)
    # Bumper meets bumper: a dull rubbery thud and a short cheeky toot.
    bu = partials(110, .25, HI, ((1, 1, .05), (2.3, .4, .02)), .001); add(bu, 0, noise(.06, HI, 200, 2000, die(4), 602), .6)
    add(bu, int(.08 * HI), sweep(.12, 520, 500, lambda t: min(1, t * 30) * (1 - t) ** .5), .25); add(bu, int(.08 * HI), sweep(.12, 655, 630, lambda t: min(1, t * 30) * (1 - t) ** .5), .2)
    save("bus_bump.wav", bu, HI, .45)
    # A person hops aboard: a soft step and a little rising blip (raised by the game seat by seat).
    bo = noise(.04, HI, 300, 2500, die(3), 603); add(bo, int(.02 * HI), sweep(.09, 600, 900, lambda t: (1 - t) ** 2 * min(1, t * 60)), .5); save("bus_board.wav", bo, HI, .3)
    # The vehicle settles in its bay: a hiss of brakes.
    save("bus_park.wav", noise(.32, HI, 2500, 9000, lambda t: (1 - t) ** 1.5 * min(1, t * 40) * .8, 604), HI, .22)
    # Full and away: two friendly horn toots.
    fu = [0.0] * int(.5 * HI)
    for k, at in enumerate((0, .17)):
        for f, g in ((440, 1), (554, .8)):
            add(fu, int(at * HI), [math.sin(2 * math.pi * f * i / HI) * min(1, i / 200) * (1 - i / (.13 * HI)) ** .3 for i in range(int(.13 * HI))], g * .5)
    save("bus_full.wav", fu, HI, .36)
    # Car park clear: a bright rising run.
    wn = [0.0] * int(1.4 * HI)
    for i, m in enumerate((67, 71, 74, 79, 83)): add(wn, int(i * .08 * HI), partials(midi(m), .8, HI, MARIMBA, .002), .7 - .06 * i)
    save("bus_win.wav", wn, HI, .45)
    # No room: a low, sad two-note horn.
    ls = [0.0] * int(.9 * HI)
    for k, (f, at) in enumerate(((330, 0), (262, .3))): add(ls, int(at * HI), [math.sin(2 * math.pi * f * i / HI) * min(1, i / 300) * (1 - i / (.5 * HI)) for i in range(int(.5 * HI))], .5)
    save("bus_lose.wav", ls, HI, .36)
    # Undo: a quick reverse whoosh.
    save("bus_undo.wav", noise(.18, HI, lambda t: 2000 - 1500 * t, lambda t: 6000 - 3000 * t, swell, 605), HI, .25)

def screw():
    # Unscrewing: a quick ratchet of tiny clicks rising in pitch, then a light zip.
    n = int(.34 * HI); out = [0.0] * n
    for k in range(9):
        at = int((k * .028) * HI); add(out, at, noise(.012, HI, 2500 + k * 300, 7000, die(3), 700 + k), .5 - k * .02)
    add(out, int(.24 * HI), sweep(.09, 900, 1700, lambda t: (1 - t) ** 2 * min(1, t * 50), .3), .25); save("screw_out.wav", out, HI, .35)
    # Landing in a box or a slot: a small bright metal clink.
    save("screw_drop.wav", partials(1850, .3, HI, ((1, 1, .07), (2.76, .5, .04), (5.4, .25, .02)), .0005), HI, .3)
    # Blocked: a dull plastic tock.
    bl = partials(300, .12, HI, ((1, 1, .03), (2.1, .3, .015)), .001); add(bl, 0, noise(.03, HI, 300, 1500, die(4), 711), .4); save("screw_blocked.wav", bl, HI, .35)
    # Spare slots full: a short low buzz.
    save("screw_full.wav", sweep(.22, 180, 150, lambda t: min(1, t * 40) * (1 - t) ** .6, .9), HI, .3)
    # A box shuts: a snap of the lid and a happy two-note chime.
    bx = noise(.05, HI, 400, 4000, die(3), 712); add(bx, int(.05 * HI), partials(midi(76), .5, HI, MARIMBA, .002), .55); add(bx, int(.13 * HI), partials(midi(83), .6, HI, MARIMBA, .002), .55)
    save("screw_box.wav", bx, HI, .4)
    # A plate drops: a hollow acrylic clatter falling away.
    pl = [0.0] * int(.7 * HI)
    for k, at in enumerate((0, .14, .26)): add(pl, int(at * HI), partials(520 - k * 60, .25, HI, ((1, 1, .05), (1.7, .6, .04), (2.9, .3, .02)), .001), .5 - k * .12)
    add(pl, 0, noise(.5, HI, lambda t: 2000 - 1500 * t, lambda t: 5000 - 3000 * t, lambda t: (1 - t) ** 2 * .4, 713), .4); save("screw_plate.wav", pl, HI, .36)
    # Board clear: a rising run of bright notes.
    wn = [0.0] * int(1.4 * HI)
    for i, m in enumerate((72, 76, 79, 84, 88)): add(wn, int(i * .075 * HI), partials(midi(m), .8, HI, MARIMBA, .002), .7 - .06 * i)
    save("screw_win.wav", wn, HI, .45)
    # Lost: a slow falling pair of low notes.
    ls = [0.0] * int(1.0 * HI)
    for f, at in ((294, 0), (220, .3)): add(ls, int(at * HI), partials(f, .6, HI, MARIMBA, .003), .6)
    save("screw_lose.wav", ls, HI, .4)
    save("screw_undo.wav", noise(.18, HI, lambda t: 2000 - 1500 * t, lambda t: 6000 - 3000 * t, swell, 714), HI, .25)

def chick():
    # A hop: a soft little boing with a pat of feet.
    hp = sweep(.09, 380, 620, lambda t: (1 - t) ** 2 * min(1, t * 80), .5); add(hp, 0, noise(.03, HI, 400, 2500, die(4), 801), .35); save("chick_hop.wav", hp, HI, .3)
    # Bump into a tree: a dull thock.
    save("chick_bump.wav", partials(160, .12, HI, ((1, 1, .03), (2.2, .4, .015)), .001), HI, .35)
    # Coin: two bright pings.
    cn = partials(midi(88), .25, HI, MARIMBA, .001); add(cn, int(.06 * HI), partials(midi(93), .35, HI, MARIMBA, .001), .9); save("chick_coin.wav", cn, HI, .35)
    # A car horn and a squawk.
    hn = [0.0] * int(.35 * HI)
    for f, g in ((392, 1), (494, .7)): add(hn, 0, [math.sin(2 * math.pi * f * i / HI) * min(1, i / 300) * (1 - i / (.3 * HI)) ** .3 for i in range(int(.3 * HI))], g * .45)
    save("chick_honk.wav", hn, HI, .35)
    sq = sweep(.32, 900, 1300, lambda t: math.sin(math.pi * t) ** .6, .8, vib=120, vibf=28); add(sq, 0, noise(.3, HI, 1500, 5000, swell, 802), .3); save("chick_squawk.wav", sq, HI, .3)
    # Train: a rumble and a whistle.
    tr = noise(1.0, HI, 60, 500, lambda t: math.sin(math.pi * min(1, t * 1.6)) * (1 - t) ** .5, 803); add(tr, 0, sweep(.6, 880, 860, lambda t: min(1, t * 20) * (1 - t) ** .4), .25); save("chick_train.wav", tr, HI, .45)
    # Splash.
    save("chick_splash.wav", noise(.5, HI, lambda t: 300 + 1500 * (1 - t), lambda t: 6000 - 4000 * t, lambda t: (1 - t) ** 1.6 * min(1, t * 60), 804), HI, .4)
    # The hawk's cry.
    save("chick_hawk.wav", sweep(.7, 2400, 1500, lambda t: math.sin(math.pi * t) ** .5 * (1 - t * .5), .3, vib=40, vibf=9), HI, .3)
    # Back in the race: a little rising pop.
    save("chick_back.wav", sweep(.16, 500, 1000, lambda t: (1 - t) ** 2 * min(1, t * 60), .5), HI, .3)
    # Countdown ticks and go.
    save("chick_tick.wav", partials(midi(76), .2, HI, MARIMBA, .001), HI, .35)
    save("chick_go.wav", partials(midi(88), .5, HI, MARIMBA, .001), HI, .45)
    wn = [0.0] * int(1.4 * HI)
    for i, m in enumerate((67, 72, 76, 79, 84)): add(wn, int(i * .08 * HI), partials(midi(m), .8, HI, MARIMBA, .002), .7 - .06 * i)
    save("chick_win.wav", wn, HI, .45)
    ls = [0.0] * int(1.0 * HI)
    for f, at in ((330, 0), (247, .28)): add(ls, int(at * HI), partials(f, .6, HI, MARIMBA, .003), .6)
    save("chick_lose.wav", ls, HI, .4)

def knife():
    # Throw: a short whoosh.
    save("kduel_throw.wav", noise(.12, HI, lambda t: 800 + 3000 * t, lambda t: 4000 + 4000 * t, lambda t: math.sin(math.pi * t) ** 1.5, 901), HI, .3)
    # Thud into wood: a deep knock with a woody body.
    th = partials(140, .22, HI, ((1, 1, .05), (2.4, .5, .03), (3.9, .25, .02)), .0008); add(th, 0, noise(.04, HI, 800, 4000, die(5), 902), .5); save("kduel_thud.wav", th, HI, .4)
    # Clang: metal on metal, ringing.
    cl = partials(1240, .6, HI, ((1, 1, .25), (2.76, .7, .18), (5.4, .45, .1), (8.9, .25, .06)), .0005); add(cl, 0, noise(.03, HI, 2000, 9000, die(4), 903), .6); save("kduel_clang.wav", cl, HI, .4)
    # The log splits: a crack and falling pieces.
    sp = noise(.08, HI, 200, 5000, die(3), 904)
    for k in range(5): add(sp, int((.1 + k * .07) * HI), partials(300 + k * 70, .12, HI, ((1, 1, .03), (2.3, .4, .015)), .001), .35)
    save("kduel_split.wav", sp, HI, .45)
    # Round over: a bell.
    save("kduel_round.wav", partials(midi(81), 1.0, HI, ((1, 1, .9), (2.0, .5, .6), (2.76, .35, .4), (5.4, .2, .2)), .001), HI, .35)
    wn = [0.0] * int(1.6 * HI)
    for i, m in enumerate((60, 64, 67, 72, 76, 79)): add(wn, int(i * .09 * HI), partials(midi(m), .9, HI, MARIMBA, .002), .7 - .05 * i)
    save("kduel_win.wav", wn, HI, .45)
    ls = [0.0] * int(1.0 * HI)
    for f, at in ((262, 0), (196, .3)): add(ls, int(at * HI), partials(f, .6, HI, MARIMBA, .003), .6)
    save("kduel_lose.wav", ls, HI, .4)

GAMES = {"bubble": bubble, "bus": bus, "screw": screw, "chick": chick, "knife": knife}

if __name__ == "__main__":
    for name in (sys.argv[1:] or GAMES.keys()): GAMES[name]()
