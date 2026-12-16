#!/usr/bin/env python3
"""Soft natural sounds for Bastion, Blade Survivor, Pocket Pet, Kabaddi Raid and Kite Fighter, made from filtered noise and
struck-string, wood and bell models. Nothing is sampled. Run: python3 tools/audio/make_action_audio.py"""
import math, random
from make_audio import HI, add, bell, midi, noise, partials, save

BELL = ((1, 1.0, .55), (2.0, .35, .34), (3.01, .22, .20), (4.2, .10, .10))
GLASS = ((1, 1.0, .30), (2.76, .45, .18), (5.4, .25, .08))
blank = lambda s: [0.0] * int(s * HI)
hit = lambda p: (lambda t: (1 - t) ** p)

def sweep(dur, f0, f1, env, harm=((1, 1.0),), wob=0.0):
    out, ph = [], 0.0; n = int(dur * HI)
    for i in range(n):
        t = i / n; f = (f0(t) if callable(f0) else f0 + (f1 - f0) * t) * (1 + wob * math.sin(2 * math.pi * 6 * i / HI)); ph += 2 * math.pi * f / HI
        out.append(sum(l * math.sin(ph * h) for h, l in harm) * env(t))
    return out

def bastion():
    b = partials(180, .22, HI, ((1, 1, .05), (2.02, .5, .03), (3.1, .2, .015)))          # a bow string let go, then the arrow hissing away
    add(b, int(.01 * HI), noise(.18, HI, 1800, 7000, lambda t: math.sin(math.pi * t) ** 2 * (1 - t), 2), .7); save("bastion_arrow.wav", b, HI, .38)
    b = noise(.55, HI, 40, 420, lambda t: min(1, t * 60) * (1 - t) ** 2.4, 5); add(b, 0, sweep(.35, 95, 45, hit(2)), .9)   # a muffled cannon
    add(b, 0, noise(.06, HI, 600, 4000, hit(3), 6), .5); save("bastion_cannon.wav", b, HI, .55)
    b = blank(.7)                                                                         # glassy frost chime
    for j, f in enumerate((1568, 2093, 2637)): add(b, int(j * .045 * HI), partials(f, .6, HI, GLASS), .8 - j * .15)
    add(b, 0, noise(.25, HI, 3000, 9000, hit(2), 9), .25); save("bastion_frost.wav", b, HI, .32)
    b = blank(.32); r = random.Random(4)                                                  # crackle of a spark jumping across
    for j in range(16): add(b, int(r.random() * .24 * HI), noise(.012 + r.random() * .02, HI, 1200, 8000, hit(1.5), 20 + j), .4 + r.random() * .6)
    add(b, 0, sweep(.28, 900, 2200, lambda t: (1 - t) ** 2, ((1, .5), (3, .2))), .15); save("bastion_zap.wav", b, HI, .36)
    b = noise(.45, HI, 50, 300, lambda t: min(1, t * 50) * (1 - t) ** 3, 11); add(b, 0, sweep(.2, 70, 40, hit(2)), .8); add(b, int(.05 * HI), noise(.35, HI, 400, 1600, lambda t: math.sin(math.pi * t), 12), .25)
    save("bastion_mortar.wav", b, HI, .50)
    b = noise(.9, HI, lambda t: 300 + 2500 * (1 - t), lambda t: 1500 + 6000 * (1 - t), lambda t: min(1, t * 4) * (1 - t) ** .8, 14)   # a comet rushing down
    save("bastion_comet.wav", b, HI, .40)

def blade():
    save("blade_slash.wav", noise(.16, HI, lambda t: 900 + 2600 * t, lambda t: 3000 + 5000 * t, lambda t: math.sin(math.pi * t) ** 1.5, 3), HI, .30)
    save("blade_knife.wav", noise(.10, HI, 2000, 8000, lambda t: math.sin(math.pi * t) ** 2, 7), HI, .22)
    b = partials(midi(96), .35, HI, GLASS); add(b, 0, partials(midi(103), .3, HI, GLASS), .4); save("blade_gem.wav", b, HI, .22)
    b = blank(.9)                                                                          # a rising little run of bells
    for j, n in enumerate((79, 83, 86, 91)): add(b, int(j * .08 * HI), partials(midi(n), .6, HI, BELL), .9)
    save("blade_level.wav", b, HI, .34)
    b = noise(.12, HI, 120, 900, hit(2.5), 9); add(b, 0, sweep(.08, 220, 110, hit(2)), .5); save("blade_hit.wav", b, HI, .30)
    b = noise(.25, HI, 300, 2600, hit(1.8), 15); add(b, 0, sweep(.22, 520, 180, hit(1.6), ((1, 1), (2, .3))), .5); save("blade_pop.wav", b, HI, .26)

def pet():
    b = blank(.55); r = random.Random(2)                                                   # three soft bites into something crunchy
    for j in range(3):
        for k in range(5): add(b, int((j * .17 + k * .012 + r.random() * .01) * HI), noise(.03, HI, 800, 5000, hit(2), j * 10 + k), .5 + .5 * r.random())
    save("pet_munch.wav", b, HI, .36)
    b = blank(.7); r = random.Random(5)                                                    # soap and little bubbles
    add(b, 0, noise(.6, HI, 900, 4500, lambda t: math.sin(math.pi * t) ** 1.2, 31), .5)
    for j in range(12): f = 700 + 1300 * r.random(); add(b, int(r.random() * .55 * HI), sweep(.05, f, f * 1.8, lambda t: math.sin(math.pi * t) ** 2), .25 + .35 * r.random())
    save("pet_scrub.wav", b, HI, .30)
    save("pet_squeak.wav", sweep(.24, lambda t: 900 + 700 * math.sin(math.pi * t), 0, lambda t: math.sin(math.pi * t) ** .8, ((1, 1), (2, .5), (3, .25)), .03), HI, .26)
    b = sweep(.16, 520, 380, lambda t: (1 - t) ** 2 * min(1, t * 40), ((1, 1), (2, .25))); add(b, 0, noise(.02, HI, 400, 2000, hit(2), 3), .3); save("pet_boop.wav", b, HI, .28)
    b = noise(1.6, HI, 120, 700, lambda t: math.sin(math.pi * min(1, t * 1.6)) ** 2 * .9 + .05, 8); save("pet_snore.wav", b, HI, .16)
    b = blank(1.0)                                                                         # a happy little tune of three notes
    for j, n in enumerate((84, 88, 91)): add(b, int(j * .11 * HI), partials(midi(n), .5, HI, ((1, 1, .35), (2, .2, .2), (3, .1, .1))), .9)
    save("pet_happy.wav", b, HI, .30)

def kabaddi():
    b = noise(.07, HI, 900, 7000, hit(3), 4); add(b, 0, noise(.05, HI, 200, 1200, hit(2.5), 5), .6); save("kabaddi_tag.wav", b, HI, .38)
    b = noise(.35, HI, 60, 600, lambda t: min(1, t * 40) * (1 - t) ** 2.5, 9); add(b, int(.02 * HI), noise(.25, HI, 300, 2400, hit(2), 10), .4); save("kabaddi_tackle.wav", b, HI, .46)
    b = noise(.06, HI, 150, 1100, hit(3), 13); save("kabaddi_step.wav", b, HI, .22)

def kite():
    save("kite_wind.wav", noise(1.6, HI, lambda t: 200 + 300 * math.sin(math.pi * t), lambda t: 900 + 1200 * math.sin(math.pi * t), lambda t: math.sin(math.pi * t) ** 1.5, 21), HI, .26)
    b = sweep(.55, lambda t: 1900 - 900 * t, 0, lambda t: min(1, t * 80) * (1 - t) ** 1.6, ((1, 1), (2, .4), (3, .2)), .01)   # a tight string snapping
    add(b, 0, noise(.08, HI, 2000, 9000, hit(3), 2), .7); save("kite_cut.wav", b, HI, .36)
    b = blank(.5); r = random.Random(7)                                                    # paper fluttering
    for j in range(9): add(b, int(j * .05 * HI), noise(.04, HI, 500, 3500, lambda t: math.sin(math.pi * t), 40 + j), .5 + .5 * r.random())
    save("kite_flutter.wav", b, HI, .22)
    b = partials(330, .4, HI, ((1, 1, .12), (2, .45, .08), (3, .2, .05))); add(b, 0, noise(.03, HI, 1500, 6000, hit(2), 3), .4); save("kite_pull.wav", b, HI, .24)

if __name__ == "__main__":
    bastion(); blade(); pet(); kabaddi(); kite()
