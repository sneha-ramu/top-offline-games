#!/usr/bin/env python3
"""Sounds for the fourth set of quick arcade games: Maze Muncher, Rock Blaster, Star Defenders, Neon Pinball,
Highway Nitro and Drift Racer. Everything is made from shaped noise, swept sines and struck or bell models; nothing is
recorded or copied. Each file is 44.1 kHz mono 16-bit, at most 2 s, peak at most .7.
Usage: python3 tools/audio/make_arcade4_audio.py [game ...]   (no names: every game)"""
import math, random, sys
from make_audio import HI, midi, save, add, partials, noise, CELESTA, MARIMBA, KALIMBA

die = lambda k: (lambda t: (1 - t) ** k)
swell = lambda t: math.sin(math.pi * t)

def sweep(dur, f0, f1, env, shape=1.0, vib=0.0, vibf=0.0):
    """A sine that glides from f0 to f1; shape bends the glide, vib adds a little wobble."""
    n = int(dur * HI); ph = 0.0; out = []
    for i in range(n):
        t = i / n; f = f0 + (f1 - f0) * t ** shape + vib * math.sin(2 * math.pi * vibf * t * dur)
        ph += 2 * math.pi * f / HI; out.append(math.sin(ph) * env(t))
    return out

def munch():
    # A dot is eaten: a short, round "mup" of a mouth closing, with a tiny soft click (the game swaps two pitches).
    mu = sweep(.07, 420, 250, lambda t: math.sin(math.pi * min(1, t * 1.6)) * (1 - t) ** .8, .7)
    add(mu, 0, noise(.02, HI, 900, 4000, die(4), 801), .18); save("munch_dot.wav", mu, HI, .34)
    # A berry: a warm wobbling swell that climbs, with a sparkle on top.
    be = sweep(.55, 260, 780, lambda t: math.sin(math.pi * t) ** .7, 1.3, vib=30, vibf=14)
    for i, m in enumerate((79, 83, 86)): add(be, int((.18 + i * .07) * HI), partials(midi(m), .35, HI, CELESTA, .002), .25)
    save("munch_berry.wav", be, HI, .44)
    # A blue puff is eaten: a quick slurp upwards and a bright pop (the game raises it for each one in a row).
    pu = sweep(.18, 300, 1300, lambda t: math.sin(math.pi * t) * (1 - t * .3), .6); add(pu, int(.15 * HI), partials(midi(84), .3, HI, ((1, 1, .07), (2.0, .35, .04), (3.0, .12, .02))), .55)
    add(pu, int(.15 * HI), noise(.06, HI, 3000, 9000, die(3), 802), .2); save("munch_puff.wav", pu, HI, .42)
    # Fruit: a two-note bell, bright and happy.
    fr = [0.0] * int(.9 * HI)
    add(fr, 0, partials(midi(76), .7, HI, CELESTA, .002), .6); add(fr, int(.09 * HI), partials(midi(83), .8, HI, CELESTA, .002), .6)
    save("munch_fruit.wav", fr, HI, .4)
    # Caught: a soft descending wobble, more "oh no" than crash, ending in a little puff.
    ca = sweep(1.0, 640, 140, lambda t: (1 - t) ** 1.2 * min(1, t * 40), 1.4, vib=26, vibf=9)
    add(ca, int(.88 * HI), noise(.12, HI, 300, 2500, die(2), 803), .5); save("munch_caught.wav", ca, HI, .42)
    # Ready: a little marimba call to start again.
    re = [0.0] * int(.8 * HI)
    for i, m in enumerate((67, 72, 76)): add(re, int(i * .11 * HI), partials(midi(m), .45, HI, MARIMBA, .002), .5)
    save("munch_ready.wav", re, HI, .4)

def rock():
    # The ship fires: a soft round "pew", a quick falling sine with a breath of air.
    fi = sweep(.12, 1500, 520, lambda t: (1 - t) ** 1.6 * min(1, t * 80), .5); add(fi, 0, noise(.05, HI, 2000, 7000, die(3), 901), .15)
    save("rock_fire.wav", fi, HI, .3)
    # Thrust: a short warm rumble of the engine, played over and over while held.
    save("rock_thrust.wav", noise(.32, HI, 60, 700, lambda t: math.sin(math.pi * t) * .9, 902), HI, .3)
    # A rock breaks: a crunchy thud of stone with a short scatter of grit (the game lowers it for big rocks).
    br = noise(.3, HI, 120, lambda t: 2600 - 1800 * t, lambda t: (1 - t) ** 2.2 * min(1, t * 90), 903); add(br, 0, partials(95, .3, HI, ((1, 1, .08), (2.3, .4, .04))), .7)
    rnd = random.Random(904)
    for i in range(6): add(br, int((.03 + i * .03 + rnd.random() * .015) * HI), noise(.03, HI, 1500, 6000, die(3), 905 + i), .25 - i * .03)
    save("rock_break.wav", br, HI, .5)
    # The saucer: a warbling hum that wavers up and down.
    sa = sweep(.6, 520, 520, lambda t: math.sin(math.pi * t) ** .5, vib=120, vibf=7); add(sa, 0, sweep(.6, 780, 780, lambda t: math.sin(math.pi * t) ** .5, vib=160, vibf=7), .4)
    save("rock_saucer.wav", sa, HI, .26)
    # The saucer shoots: a thin bright zap.
    save("rock_zap.wav", sweep(.14, 2200, 900, lambda t: (1 - t) ** 2 * min(1, t * 60), .4), HI, .26)
    # A big blast: the ship or the saucer goes up, a deep boom with crackle.
    bo = noise(.9, HI, 40, lambda t: 2500 - 2200 * t, lambda t: (1 - t) ** 2 * min(1, t * 100), 911); add(bo, 0, sweep(.6, 110, 35, die(2)), .9)
    for i in range(8): add(bo, int((.05 + i * .06 + rnd.random() * .03) * HI), noise(.04, HI, 2000, 8000, die(3), 912 + i), .3 - i * .03)
    save("rock_boom.wav", bo, HI, .55)
    # Jump: a rising and falling shimmer, there and back.
    ju = sweep(.5, 300, 1800, lambda t: math.sin(math.pi * t), 2.0, vib=60, vibf=20); add(ju, 0, noise(.5, HI, 3000, 9000, swell, 920), .15)
    save("rock_jump.wav", ju, HI, .36)
    # A new wave: three soft rising bells.
    wv = [0.0] * int(1.0 * HI)
    for i, m in enumerate((72, 79, 84)): add(wv, int(i * .12 * HI), partials(midi(m), .6, HI, CELESTA, .002), .5)
    save("rock_wave.wav", wv, HI, .38)
    # A button: a tiny soft click.
    save("rock_click.wav", partials(2400, .04, HI, ((1, 1, .008), (2.4, .3, .004)), .0004), HI, .16)

def defend():
    # The cannon fires: a short bright blip that slides up.
    save("def_shot.wav", sweep(.1, 700, 1600, lambda t: (1 - t) ** 1.5 * min(1, t * 60), .6), HI, .26)
    # The formation steps: one soft low wooden knock (the game plays it a little lower on every other step).
    st = partials(150, .16, HI, ((1, 1, .06), (2.7, .35, .03), (4.1, .15, .015)), .001); add(st, 0, noise(.03, HI, 200, 1200, die(3), 930), .25)
    save("def_step.wav", st, HI, .3)
    # An invader pops: a round bubbly "blip-pop" with a tiny scatter.
    po = sweep(.16, 900, 300, lambda t: (1 - t) ** 1.8 * min(1, t * 70), .7); add(po, int(.02 * HI), noise(.08, HI, 1500, 6000, die(3), 931), .3)
    save("def_pop.wav", po, HI, .4)
    # A shield crumbles: a gritty little crunch.
    save("def_crumble.wav", noise(.12, HI, 400, 4000, lambda t: (1 - t) ** 2.5 * min(1, t * 100), 932), HI, .26)
    # A bomb drops: a short falling whistle, quiet.
    save("def_bomb.wav", sweep(.22, 1300, 700, lambda t: math.sin(math.pi * t) * (1 - t), 1.0), HI, .16)
    # The mystery ship: a gentle rising and falling siren.
    uf = sweep(1.2, 700, 700, lambda t: math.sin(math.pi * t) ** .4, vib=180, vibf=4); add(uf, 0, sweep(1.2, 1050, 1050, lambda t: math.sin(math.pi * t) ** .4, vib=270, vibf=4), .35)
    save("def_ufo.wav", uf, HI, .26)
    # The mystery ship goes down: a sparkly falling cascade of bells.
    ud = [0.0] * int(1.2 * HI)
    for i, m in enumerate((88, 84, 81, 76, 72, 69)): add(ud, int(i * .07 * HI), partials(midi(m), .5, HI, CELESTA, .002), .45)
    add(ud, 0, noise(.4, HI, 2000, 8000, die(2), 933), .2)
    save("def_ufo_down.wav", ud, HI, .45)

def pinball():
    # A flipper: a quick solenoid clack, a thump with a short click on top.
    fl = partials(110, .12, HI, ((1, 1, .04), (2.2, .4, .02)), .0005); add(fl, 0, noise(.025, HI, 1500, 6000, die(4), 940), .6)
    save("pin_flip.wav", fl, HI, .42)
    # A pop bumper: a bright metallic pop with a little ring (the game shifts it per bumper).
    bu = partials(660, .4, HI, ((1, 1, .12), (2.76, .5, .06), (5.4, .25, .03)), .0005); add(bu, 0, noise(.03, HI, 2000, 8000, die(4), 941), .5)
    save("pin_bump.wav", bu, HI, .45)
    # A slingshot: a snappy rubber thwack.
    sl = sweep(.09, 420, 140, lambda t: (1 - t) ** 2 * min(1, t * 120), .5); add(sl, 0, noise(.04, HI, 600, 3000, die(3), 942), .4)
    save("pin_sling.wav", sl, HI, .4)
    # A drop target falls: a plastic clunk.
    save("pin_drop.wav", partials(300, .16, HI, ((1, 1, .04), (1.9, .6, .03), (3.3, .3, .02)), .0005), HI, .4)
    # A bank done or bonus up: a happy three-note chime.
    ba = [0.0] * int(1.0 * HI)
    for i, m in enumerate((76, 79, 84)): add(ba, int(i * .09 * HI), partials(midi(m), .6, HI, CELESTA, .002), .5)
    save("pin_bank.wav", ba, HI, .42)
    # A top lane: a light glassy ding.
    save("pin_lane.wav", partials(midi(81), .5, HI, CELESTA, .002), HI, .3)
    # The scoop: a hollow gulp.
    save("pin_scoop.wav", sweep(.3, 320, 120, lambda t: math.sin(math.pi * min(1, t * 3)) * (1 - t), .8), HI, .45)
    # Multiball: a bright rising fanfare of bells over a swell.
    mu = [0.0] * int(1.8 * HI)
    for i, m in enumerate((72, 76, 79, 84, 88)): add(mu, int(i * .1 * HI), partials(midi(m), .9, HI, CELESTA, .002), .45)
    add(mu, 0, noise(1.2, HI, 2000, 9000, swell, 943), .12)
    save("pin_multi.wav", mu, HI, .5)
    # The plunger: a spring thwang.
    pl = sweep(.3, 180, 90, lambda t: (1 - t) ** 1.5 * min(1, t * 100), 1.0, vib=30, vibf=40); add(pl, 0, noise(.03, HI, 1000, 5000, die(3), 944), .4)
    save("pin_launch.wav", pl, HI, .45)
    # A drain: a soft low falling hum, no crash.
    save("pin_drain.wav", sweep(.7, 260, 80, lambda t: math.sin(math.pi * min(1, t * 4)) * (1 - t), 1.2), HI, .4)
    # A hard knock on a rail.
    save("pin_tock.wav", partials(900, .06, HI, ((1, 1, .015), (2.3, .4, .008)), .0003), HI, .3)

def highway():
    # A coin: a quick two-note sparkle.
    co = partials(midi(88), .25, HI, CELESTA, .001); add(co, int(.05 * HI), partials(midi(93), .3, HI, CELESTA, .001), .8)
    save("nitro_coin.wav", co, HI, .3)
    # A close pass: an air whoosh that sweeps by.
    save("nitro_whoosh.wav", noise(.45, HI, lambda t: 300 + 2500 * math.sin(math.pi * t), lambda t: 900 + 4000 * math.sin(math.pi * t), lambda t: math.sin(math.pi * t) ** 1.5, 950), HI, .42)
    # A bump: a dull crunch with a little rattle of bits, more bumper-car than disaster.
    cr = noise(.55, HI, 60, lambda t: 2200 - 1800 * t, lambda t: (1 - t) ** 2.2 * min(1, t * 120), 951); add(cr, 0, sweep(.3, 120, 50, die(2)), .8)
    rnd = random.Random(952)
    for i in range(6): add(cr, int((.06 + i * .05 + rnd.random() * .02) * HI), partials(1400 + rnd.random() * 1600, .05, HI, ((1, 1, .012),), .0003), .25)
    save("nitro_crash.wav", cr, HI, .55)
    # Nitro: a rising jet whoosh.
    bo = noise(.9, HI, lambda t: 200 + 1500 * t, lambda t: 1500 + 6000 * t, lambda t: min(1, t * 6) * (1 - t) ** .6, 953); add(bo, 0, sweep(.9, 180, 520, lambda t: min(1, t * 6) * (1 - t), .7), .35)
    save("nitro_boost.wav", bo, HI, .45)
    # The engine: a short warm hum that loops by being played again and again (the game shifts its pitch with speed).
    en = [0.0] * int(.4 * HI)
    for i in range(len(en)):
        t = i / HI; env = math.sin(math.pi * i / len(en)) ** .3
        en[i] = env * (math.sin(2 * math.pi * 95 * t) * .6 + math.sin(2 * math.pi * 190 * t + 1) * .3 + math.sin(2 * math.pi * 285 * t) * .12) * (1 + .3 * math.sin(2 * math.pi * 30 * t))
    save("nitro_engine.wav", en, HI, .3)

def drift():
    # The start lights: a clean electronic beep (the game raises it for "Go").
    save("drift_beep.wav", partials(880, .22, HI, ((1, 1, .2), (2, .15, .1)), .002), HI, .3)
    # A drift banked: a bright rising sparkle of marimba notes.
    dk = [0.0] * int(.9 * HI)
    for i, m in enumerate((72, 76, 79, 83)): add(dk, int(i * .06 * HI), partials(midi(m), .45, HI, MARIMBA, .002), .5)
    save("drift_bank.wav", dk, HI, .4)
    # A tyre wall: a soft rubbery thud.
    th = sweep(.22, 140, 60, lambda t: (1 - t) ** 2 * min(1, t * 150), 1.0); add(th, 0, noise(.08, HI, 100, 900, die(3), 960), .5)
    save("drift_thud.wav", th, HI, .45)
    # Tyres squealing: a wavering high whine with hiss, short so it can repeat while the slide lasts.
    sq = sweep(.34, 1700, 1600, lambda t: math.sin(math.pi * t) ** .6, vib=90, vibf=18); add(sq, 0, noise(.34, HI, 2500, 7000, swell, 961), .5)
    save("drift_squeal.wav", sq, HI, .22)

GAMES = {"munch": munch, "rock": rock, "defend": defend, "pin": pinball, "highway": highway, "drift": drift}

if __name__ == "__main__":
    for name in (sys.argv[1:] or GAMES.keys()): GAMES[name]()
