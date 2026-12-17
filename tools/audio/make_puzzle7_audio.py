#!/usr/bin/env python3
"""Sounds for Nuts & Bolts, Fill the Glass, Candy Rope, Bridge Builder and Paper Land. Everything is made from shaped
noise, swept sines and struck or bell models; nothing is recorded or copied.
Each file is 44.1 kHz mono 16-bit, at most 2 s, peak at most .7.
Usage: python3 tools/audio/make_puzzle7_audio.py"""
import math, random
from make_audio import HI, midi, save, add, partials, noise, CELESTA, MARIMBA

die = lambda k: (lambda t: (1 - t) ** k)
swell = lambda t: math.sin(math.pi * t)

def sweep(dur, f0, f1, env, shape=1.0):
    n = int(dur * HI); ph = 0.0; out = []
    for i in range(n):
        t = i / n; f = f0 + (f1 - f0) * t ** shape; ph += 2 * math.pi * f / HI; out.append(math.sin(ph) * env(t))
    return out

def nuts():
    # A nut spins along a thread: a quick run of small metal ticks that speeds up and fades, with a faint ring.
    buf = [0.0] * int(.42 * HI); rnd = random.Random(701); at = 0.0; gap = .034
    for i in range(11):
        tick = partials(3200 + rnd.random() * 900, .03, HI, ((1, 1, .006), (2.4, .45, .003)), .0002)
        add(tick, 0, noise(.012, HI, 2000, 9000, die(3), 702 + i), .6); add(buf, int(at * HI), tick, .9 - i * .06)
        at += gap; gap *= .86
    add(buf, 0, partials(1850, .35, HI, ((1, 1, .09), (2.76, .35, .05), (5.4, .12, .02))), .18)
    save("nut_whirr.wav", buf, HI, .36)

def water():
    # One drop lands in water: a tiny falling plink.
    d = sweep(.09, 1900, 900, lambda t: (1 - t) ** 2 * min(1, t * 90), .6); add(d, 0, noise(.03, HI, 1500, 6000, die(4), 711), .2)
    save("glass_drip.wav", d, HI, .3)
    # Water spills into the glass: a soft, bubbly wash.
    w = noise(.9, HI, lambda t: 300 + 300 * t, lambda t: 2600 - 900 * t, lambda t: min(1, t * 8) * (1 - t) ** 1.6, 712)
    rnd = random.Random(713)
    for i in range(14): add(w, int(rnd.random() * .7 * HI), sweep(.05, 700 + rnd.random() * 900, 1400 + rnd.random() * 900, lambda t: (1 - t) ** 2 * min(1, t * 50), .7), .25)
    save("glass_splash.wav", w, HI, .38)

def candy():
    # A rope is cut: a crisp snip and a short twang as the tension goes.
    s = noise(.05, HI, 2500, 11000, die(3), 721); add(s, int(.01 * HI), sweep(.22, 260, 140, lambda t: (1 - t) ** 2.5 * min(1, t * 80), .5), .55)
    save("candy_snip.wav", s, HI, .42)
    # An air cushion is squeezed: a soft puff of air.
    save("candy_puff.wav", noise(.32, HI, 120, lambda t: 1800 - 1200 * t, lambda t: min(1, t * 30) * (1 - t) ** 1.8, 722), HI, .4)
    # The sweet touches spikes and breaks: a short sugary crunch.
    c = [0.0] * int(.4 * HI); rnd = random.Random(723)
    for i in range(7): add(c, int((i * .035 + rnd.random() * .02) * HI), noise(.06, HI, 900, 7000, die(3), 724 + i), .9 - i * .1)
    add(c, 0, partials(900, .2, HI, ((1, 1, .03), (2.3, .5, .015))), .3); save("candy_crack.wav", c, HI, .4)
    # The little creature munches: three soft, happy chomps.
    m = [0.0] * int(.75 * HI)
    for i in range(3): ch = noise(.09, HI, 200, 1500, lambda t: math.sin(math.pi * t) ** 2, 730 + i); add(ch, 0, partials(220 + i * 25, .08, HI, ((1, 1, .03),)), .5); add(m, int(i * .2 * HI), ch, 1 - i * .15)
    save("candy_munch.wav", m, HI, .45)

def bridge():
    # A little wind-up motor: a soft purring buzz, made to loop.
    n = int(1.0 * HI); f0 = 62.0; out = []; ph = 0.0
    for i in range(n):
        ph += 2 * math.pi * f0 / HI; x = math.sin(ph) * .6 + math.sin(ph * 2) * .3 + math.sin(ph * 3.02) * .15; out.append(x * (.75 + .25 * math.sin(2 * math.pi * 6 * i / HI)))
    add(out, 0, noise(1.0, HI, 300, 2200, lambda t: 1.0, 741), .15)
    fade = int(.02 * HI)
    for i in range(fade): out[i] *= i / fade; out[n - 1 - i] *= i / fade
    save("car_motor.wav", out, HI, .26)
    # The drawn beam settles: a dull wooden knock.
    b = partials(180, .3, HI, ((1, 1, .05), (2.5, .5, .02), (4.1, .2, .01)), .0006); add(b, 0, noise(.05, HI, 400, 4000, die(4), 742), .6)
    save("beam_thunk.wav", b, HI, .45)

def paper():
    # Land is claimed: a paper swish and a soft bell.
    p = noise(.35, HI, lambda t: 600 + 1800 * t, lambda t: 3000 + 5000 * t, swell, 751)
    add(p, int(.12 * HI), partials(midi(81), .7, HI, CELESTA), .5); add(p, int(.2 * HI), partials(midi(88), .6, HI, CELESTA), .35)
    save("paper_claim.wav", p, HI, .4)
    # Someone is knocked out: a quick paper crumple.
    c = [0.0] * int(.45 * HI); rnd = random.Random(752)
    for i in range(16): add(c, int(rnd.random() * .35 * HI), noise(.04, HI, 800, 8000, die(2), 753 + i), .5 + rnd.random() * .5)
    save("paper_crumple.wav", c, HI, .42)

def jade():
    # A thick stone tile is picked up: a short, woody-stone clack with a dull ring.
    for i, f in enumerate((1450, 1620)):
        c = [0.0] * int(.18 * HI); add(c, 0, noise(.03, HI, 800, 7000, die(5), 741 + i), 1.0); add(c, 0, partials(f, .16, HI, ((1, 1, .025), (2.21, .55, .012), (3.9, .2, .006))), .7)
        save("jade_clack_%d.wav" % (i + 1), c, HI, .42)
    # Three alike chime away: three quick stone notes rising into a soft bell.
    out = [0.0] * int(.9 * HI)
    for k, m in enumerate((76, 79, 84)): add(out, int(k * .07 * HI), partials(midi(m), .5, HI, ((1, 1, .12), (2.0, .3, .06), (3.01, .15, .03))), .5)
    add(out, int(.2 * HI), partials(midi(88), .6, HI, CELESTA), .22)
    save("jade_trio.wav", out, HI, .42)

if __name__ == "__main__":
    nuts(); water(); candy(); bridge(); paper(); jade()
