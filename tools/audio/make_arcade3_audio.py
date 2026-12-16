#!/usr/bin/env python3
"""Sounds for the third set of quick arcade games: Colour Cannon, Knife Toss, Helix Drop, Ball Smash, Hole Gobble and
Jetpack Dash. Everything is made from shaped noise, swept sines and struck or bell models; nothing is recorded or copied.
Each file is 44.1 kHz mono 16-bit, at most 2 s, peak at most .7.
Usage: python3 tools/audio/make_arcade3_audio.py [game ...]   (no names: every game)"""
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

def mix(*parts):
    n = max(len(p) for p in parts); out = [0.0] * n
    for p in parts:
        for i, x in enumerate(p): out[i] += x
    return out

def cannon():
    # The cannon fires: a soft pneumatic puff with a round, rising whoop of air.
    f = noise(.16, HI, 180, lambda t: 2400 - 1600 * t, lambda t: (1 - t) ** 2.2 * min(1, t * 80), 201)
    add(f, 0, sweep(.18, 240, 520, lambda t: math.sin(math.pi * min(1, t * 1.2)) * (1 - t), .6), .6)
    add(f, 0, partials(95, .12, HI, ((1, 1, .03),)), .5); save("cannon_fire.wav", f, HI, .42)
    # The ball brushes a glass wall: a light, high glass tick.
    save("cannon_tick.wav", partials(2600, .08, HI, ((1, 1, .014), (2.7, .35, .006), (5.1, .1, .003)), .0004), HI, .18)
    # The ball settles into the cluster: a soft glass-on-glass clack.
    st = partials(1400, .12, HI, ((1, 1, .02), (2.3, .45, .012), (4.4, .2, .006)), .0004); add(st, 0, noise(.03, HI, 800, 6000, die(3), 202), .4)
    save("cannon_stick.wav", st, HI, .34)
    # A ball pops: a bubbly glassy blip with a sparkle; the game raises it a step for each ball in a row.
    po = sweep(.1, 700, 1500, lambda t: (1 - t) ** 2 * min(1, t * 60), .5); add(po, 0, partials(midi(79), .22, HI, ((1, 1, .05), (2.01, .3, .03), (3.0, .1, .02))), .55)
    add(po, 0, noise(.05, HI, 3000, 9000, die(3), 203), .25); save("cannon_pop.wav", po, HI, .36)
    # Loose balls tumble away: a soft clatter of glass marbles.
    dr = [0.0] * int(.7 * HI); rnd = random.Random(204)
    for i in range(9):
        at = .02 + i * .06 + rnd.random() * .03; add(dr, int(at * HI), partials(1100 + rnd.random() * 900, .1, HI, ((1, 1, .018), (2.6, .4, .008))), .7 - i * .05)
    save("cannon_drop.wav", dr, HI, .32)
    # A star is freed: a bright celesta sparkle (raised by the game for each star).
    sr = [0.0] * int(1.0 * HI)
    for i, n in enumerate((84, 88, 91, 96)): add(sr, int(i * .05 * HI), partials(midi(n), .7, HI, CELESTA), .9 - .12 * i)
    add(sr, 0, noise(.5, HI, 5000, 11000, swell, 205), .08); save("cannon_star.wav", sr, HI, .36)
    # The rail comes down a row: a soft mechanical clunk with a short slide.
    ra = noise(.22, HI, lambda t: 300 + 200 * t, lambda t: 1800 - 800 * t, lambda t: math.sin(math.pi * t) * (1 - t * .5), 206)
    add(ra, int(.16 * HI), partials(130, .3, HI, ((1, 1, .06), (2.4, .4, .03), (3.9, .15, .015)), .001), 1.0); save("cannon_rail.wav", ra, HI, .45)
    # Balls swap places: a little rolling flick.
    sw = noise(.12, HI, lambda t: 900 + 1400 * t, lambda t: 3000 + 3000 * t, swell, 207); add(sw, int(.06 * HI), partials(1800, .06, HI, ((1, 1, .012),)), .5)
    save("cannon_swap.wav", sw, HI, .26)

def knife():
    # The throw: a quick, thin swish of a blade through the air.
    save("knife_throw.wav", noise(.13, HI, lambda t: 1500 + 3000 * t, lambda t: 5000 + 5000 * t, lambda t: math.sin(math.pi * t ** .6) ** 2, 301), HI, .26)
    # The blade bites into wood: a dry woody thunk with a short knock (raised by the game for each knife).
    th = partials(190, .16, HI, ((1, 1, .035), (2.6, .5, .015), (4.3, .25, .008)), .0006); add(th, 0, noise(.05, HI, 600, 5000, die(4), 302), .7)
    add(th, 0, partials(820, .05, HI, ((1, 1, .01),)), .25); save("knife_stick.wav", th, HI, .5)
    # Knife on knife: a bright metal ping that rings, with a short scrape.
    cl = partials(2350, .7, HI, ((1, 1, .22), (2.76, .6, .12), (5.4, .3, .06), (8.9, .15, .03)), .0003); add(cl, 0, noise(.06, HI, 3000, 10000, die(3), 303), .4)
    save("knife_clink.wav", cl, HI, .4)
    # An apple is sliced: a crisp wet crunch.
    ap = noise(.08, HI, 2500, 9000, die(3.5), 304); add(ap, int(.008 * HI), noise(.18, HI, 400, lambda t: 2600 - 1800 * t, lambda t: (1 - t) ** 2 * min(1, t * 30), 305), .9)
    add(ap, 0, partials(520, .08, HI, ((1, 1, .02),)), .2); save("knife_apple.wav", ap, HI, .44)
    # The log bursts: a sharp wooden crack, a hollow thump and a patter of chips.
    bu = noise(.08, HI, 800, 8000, die(5), 306); add(bu, 0, partials(85, .45, HI, ((1, 1, .12), (1.9, .5, .07), (3.1, .2, .04)), .002), 1.0)
    rnd = random.Random(307)
    for i in range(10): add(bu, int((.05 + i * .035 + rnd.random() * .02) * HI), partials(900 + rnd.random() * 1600, .05, HI, ((1, 1, .01), (2.4, .3, .005))), .35 - i * .025)
    save("knife_burst.wav", bu, HI, .55)
    # A boss log shatters: a bigger crack and boom, iron bands ringing and a long rain of splinters.
    bo = noise(.12, HI, 600, 9000, die(4), 308); add(bo, 0, partials(58, 1.0, HI, ((1, 1, .3), (1.6, .5, .16), (2.4, .25, .08)), .003), 1.3)
    add(bo, int(.02 * HI), partials(640, .9, HI, ((1, 1, .3), (2.7, .4, .15), (4.9, .2, .07)), .001), .25)
    for i in range(22): add(bo, int((.06 + i * .04 + rnd.random() * .03) * HI), partials(800 + rnd.random() * 2400, .05, HI, ((1, 1, .01), (2.4, .3, .005))), .32 - i * .012)
    save("knife_boss.wav", bo, HI, .6)

def helix():
    # The ball lands: a soft rubbery plop, a short sine drop under a little tap (the game raises it bounce by bounce).
    pl = sweep(.16, 420, 190, lambda t: (1 - t) ** 3 * min(1, t * 60), .5); add(pl, 0, noise(.03, HI, 800, 3000, die(4), 401), .25)
    save("helix_bounce.wav", pl, HI, .42)
    # Dropping through a ring: a quick airy whoosh with a glassy tick on top (raised for each ring of a fall).
    ps = noise(.22, HI, lambda t: 600 + 1800 * t, lambda t: 2400 + 3500 * t, lambda t: math.sin(math.pi * t ** .7), 402)
    add(ps, int(.03 * HI), partials(1320, .25, HI, ((1, 1, .08), (2.0, .4, .05), (3.0, .2, .03)), .002), .35); save("helix_pass.wav", ps, HI, .34)
    # Catching fire: a rising roar of noise and a bright swell.
    fi = noise(.7, HI, lambda t: 200 + 900 * t, lambda t: 1500 + 5000 * t, lambda t: math.sin(math.pi * t) ** .8, 403)
    add(fi, 0, sweep(.7, 220, 660, swell, 2.0), .35); save("helix_fire.wav", fi, HI, .45)
    # A fiery smash through a ring: a crack, a boom and tinkling pieces.
    sm = noise(.1, HI, 700, 9000, die(4), 404); add(sm, 0, partials(70, .5, HI, ((1, 1, .14), (2.1, .4, .07)), .002), 1.0)
    rnd = random.Random(405)
    for i in range(12): add(sm, int((.04 + i * .03 + rnd.random() * .02) * HI), partials(1400 + rnd.random() * 2400, .12, HI, ((1, 1, .03), (2.7, .3, .015))), .3 - i * .02)
    save("helix_smash.wav", sm, HI, .55)
    # The ball bursts on red: a wet pop and a falling tone, gentle rather than harsh.
    bu = noise(.06, HI, 500, 4000, die(3), 406); add(bu, 0, sweep(.45, 520, 140, die(2), .6), .8)
    add(bu, int(.02 * HI), noise(.25, HI, 300, 1800, die(2.5), 407), .4); save("helix_burst.wav", bu, HI, .45)

def smash():
    # A plate breaks: a short crisp crack of thin glazed clay with a small ring (the game raises it through a run).
    br = noise(.05, HI, 1500, 9000, die(5), 501); add(br, 0, partials(680, .14, HI, ((1, 1, .03), (2.3, .6, .02), (4.1, .3, .01)), .0005), .7)
    save("smash_break.wav", br, HI, .36)
    # White hot: the same crack with a fizzing burn on it.
    ho = noise(.06, HI, 1200, 9000, die(4), 502); add(ho, 0, partials(880, .14, HI, ((1, 1, .03), (2.3, .5, .02)), .0005), .6)
    add(ho, 0, noise(.16, HI, 3000, 11000, die(1.5), 503), .3); save("smash_hot.wav", ho, HI, .38)
    # The fever bar fills: a rising roar and a bright chord.
    fe = noise(.8, HI, lambda t: 300 + 1500 * t, lambda t: 2000 + 6000 * t, lambda t: math.sin(math.pi * t) ** .7, 504)
    for f in (523.25, 659.25, 783.99): add(fe, int(.25 * HI), partials(f, .55, HI, ((1, 1, .2), (2, .3, .1)), .01), .18)
    save("smash_fever.wav", fe, HI, .48)
    # The ball meets a dark plate: a dull heavy clonk and a buzz, more "no" than crash.
    dk = partials(110, .4, HI, ((1, 1, .12), (2.4, .5, .06), (3.7, .2, .03)), .001); add(dk, 0, noise(.05, HI, 300, 2500, die(3), 505), .6)
    add(dk, int(.03 * HI), sweep(.25, 160, 120, die(2)), .25); save("smash_dark.wav", dk, HI, .5)

def hole():
    # Something small drops in: a soft low gulp, a falling sine with a breathy edge (raised for bigger things).
    gu = sweep(.2, 300, 120, lambda t: math.sin(math.pi * min(1, t * 4)) * (1 - t) ** 1.5, .6); add(gu, 0, noise(.12, HI, 200, 1200, die(2), 601), .3)
    save("hole_gulp.wav", gu, HI, .4)
    # Something big goes down: a deep rumbling slide and thud.
    bg = noise(.6, HI, lambda t: 80 + 300 * (1 - t), lambda t: 600 + 1200 * (1 - t), lambda t: math.sin(math.pi * t ** .5) * (1 - t), 602)
    add(bg, 0, sweep(.6, 140, 50, lambda t: math.sin(math.pi * min(1, t * 3)) * (1 - t)), .8); add(bg, int(.42 * HI), partials(60, .25, HI, ((1, 1, .08), (2.2, .4, .04)), .002), .7)
    save("hole_big.wav", bg, HI, .55)
    # The hole can fit a new size: a happy rising arpeggio on marimba.
    gr = [0.0] * int(.9 * HI)
    for i, m in enumerate((60, 64, 67, 72)): add(gr, int(i * .09 * HI), partials(midi(m), .5, HI, MARIMBA, .002), .5)
    save("hole_grow.wav", gr, HI, .45)
    # Last ten seconds: a gentle wooden tick.
    save("hole_tick.wav", partials(1500, .08, HI, ((1, 1, .015), (2.8, .3, .008)), .0005), HI, .3)
    # Time is up: a soft two-note bell going down.
    tu = [0.0] * int(1.2 * HI); add(tu, 0, partials(midi(72), 1.0, HI, CELESTA, .002), .6); add(tu, int(.25 * HI), partials(midi(67), .9, HI, CELESTA, .002), .6)
    save("hole_time.wav", tu, HI, .42)

def jet():
    # Jetpack puff: a short rush of warm noise, played over and over while you hold.
    save("jet_thrust.wav", noise(.28, HI, 150, 1800, lambda t: math.sin(math.pi * t) * .9, 701), HI, .28)
    # A coin: a bright two-step ding (the game climbs it through a run of coins).
    co = partials(1568, .22, HI, ((1, 1, .1), (2.0, .3, .06), (3.0, .15, .04)), .0008); add(co, int(.05 * HI), partials(2093, .2, HI, ((1, 1, .09), (2.0, .3, .05)), .0008), .8)
    save("jet_coin.wav", co, HI, .3)
    # Zapped: a crackling electric buzz.
    zp = [0.0] * int(.45 * HI); rnd = random.Random(702)
    for i in range(len(zp)): t = i / len(zp); zp[i] = (1 if math.sin(2 * math.pi * 120 * i / HI) > 0 else -1) * .3 * (1 - t) + (rnd.random() * 2 - 1) * .5 * (1 - t) ** 2 * (1 if rnd.random() < .3 else .2)
    save("jet_zap.wav", zp, HI, .45)
    # A missile hit: a puffy boom.
    bm = noise(.6, HI, 60, lambda t: 3000 - 2600 * t, lambda t: (1 - t) ** 2 * min(1, t * 80), 703); add(bm, 0, sweep(.4, 120, 40, die(2)), .8)
    save("jet_boom.wav", bm, HI, .55)
    # Missile warning: two quick beeps.
    wa = [0.0] * int(.36 * HI)
    for k in range(2): add(wa, int(k * .17 * HI), sweep(.1, 1760, 1760, lambda t: 1 if t < .9 else (1 - t) * 10), .5)
    save("jet_warn.wav", wa, HI, .3)
    # Missile away: a rising whoosh.
    save("jet_launch.wav", noise(.5, HI, lambda t: 400 + 2000 * t, lambda t: 2000 + 5000 * t, lambda t: math.sin(math.pi * t) * (1 - t * .4), 704), HI, .36)
    # A pickup: a sparkling rising chime (three steps for shield, magnet, mission).
    pk = [0.0] * int(.7 * HI)
    for i, m in enumerate((72, 76, 79, 84)): add(pk, int(i * .07 * HI), partials(midi(m), .4, HI, CELESTA, .002), .45)
    save("jet_pickup.wav", pk, HI, .42)
    # A bubble or a machine bursts: a round pop and a fizz.
    po = sweep(.12, 900, 250, die(2), .5); add(po, 0, noise(.25, HI, 2000, 8000, die(2), 705), .4); save("jet_pop.wav", po, HI, .45)
    # Gravity flip: a quick swooping "whoop".
    save("jet_flip.wav", sweep(.22, 300, 900, lambda t: math.sin(math.pi * t), 1.5), HI, .35)
    # Mech hop: a springy boing.
    save("jet_hop.wav", sweep(.35, 180, 420, lambda t: (1 - t) ** 1.5 * min(1, t * 50), .4, vib=40, vibf=18), HI, .4)

GAMES = {"cannon": cannon, "knife": knife, "helix": helix, "smash": smash, "hole": hole, "jet": jet}

if __name__ == "__main__":
    for name in (sys.argv[1:] or GAMES.keys()): GAMES[name]()
