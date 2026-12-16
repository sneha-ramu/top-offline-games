#!/usr/bin/env python3
"""Builds original game sounds and music from scratch (no samples, no licences to track).
Usage: python3 tools/audio/make_audio.py   -> writes WAVs into composeResources/files/audio
Effects are 44.1 kHz for crispness; music is 22.05 kHz to keep the download small."""
import array, math, os, random, wave

OUT = os.path.join(os.path.dirname(__file__), "../../composeApp/src/commonMain/composeResources/files/audio")
HI, LO = 44100, 22050
midi = lambda n: 440.0 * 2 ** ((n - 69) / 12)

def save(name, buf, sr, peak):
    top = max(1e-9, max(abs(x) for x in buf)); g = peak * 32767 / top
    with wave.open(os.path.join(OUT, name), "wb") as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(sr)
        w.writeframes(array.array("h", (int(x * g) for x in buf)).tobytes())

def add(buf, at, part, gain=1.0, wrap=False):
    n = len(buf)
    for i, x in enumerate(part):
        j = at + i
        if j >= n:
            if not wrap: break
            j %= n
        buf[j] += x * gain

def partials(freq, dur, sr, parts, attack=0.003):
    """parts = (ratio, level, decay seconds). Rotating-phasor sines: quick and click-free."""
    n = int(dur * sr); out = [0.0] * n; a = max(1, int(attack * sr))
    for ratio, lvl, dec in parts:
        f = freq * ratio
        if f > sr * 0.45: continue
        w = 2 * math.pi * f / sr; k = 2 * math.cos(w); y1, y2 = -math.sin(w), -math.sin(2 * w)
        d = math.exp(-1 / (dec * sr)); e = lvl
        for i in range(n):
            y = k * y1 - y2; y2, y1 = y1, y
            out[i] += y * e * (i / a if i < a else 1.0); e *= d
    tail = min(n, int(0.02 * sr))
    for i in range(tail): out[n - 1 - i] *= i / tail
    return out

def noise(dur, sr, lo, hi, env, seed=1):
    """Band-limited noise: one-pole low-pass minus a slower low-pass. lo/hi may be functions of 0..1."""
    r = random.Random(seed); n = int(dur * sr); a = b = 0.0; out = []
    for i in range(n):
        t = i / n; x = r.uniform(-1, 1)
        fh = hi(t) if callable(hi) else hi; fl = lo(t) if callable(lo) else lo
        a += (x - a) * (1 - math.exp(-2 * math.pi * fh / sr)); b += (a - b) * (1 - math.exp(-2 * math.pi * fl / sr))
        out.append((a - b) * env(t))
    return out

KALIMBA = ((1, 1.0, .42), (2.0, .16, .22), (5.8, .07, .05))
CELESTA = ((1, 1.0, .70), (2.0, .10, .40), (4.0, .16, .16))
MARIMBA = ((1, 1.0, .24), (3.93, .22, .07), (9.5, .05, .02))
bell = lambda peak: (lambda t: math.sin(math.pi * t ** peak) ** 2)

def sugar_effects():
    for i, n in enumerate((65, 67, 69, 72, 74, 77, 79, 81)):           # F major pentatonic, same key as the music
        b = partials(midi(n), .5, HI, MARIMBA)
        add(b, 0, noise(.035, HI, 500, 3800, lambda t: (1 - t) ** 3, i), .5)
        save(f"sugar_pop_{i+1}.wav", b, HI, .55)
    save("sugar_swap.wav", noise(.15, HI, 500, lambda t: 1400 + 2200 * t, bell(.7), 3), HI, .22)
    land = partials(172, .12, HI, ((1, 1, .030), (2.1, .3, .015))); add(land, 0, noise(.02, HI, 300, 1800, lambda t: (1 - t) ** 2, 5), .4)
    save("sugar_land.wav", land, HI, .26)
    save("sugar_rocket.wav", noise(.42, HI, lambda t: 400 + 900 * t, lambda t: 1200 + 5200 * t, bell(.5), 7), HI, .42)
    boom = partials(74, .6, HI, ((1, 1, .16), (1.5, .4, .09)), .004); add(boom, 0, noise(.3, HI, 120, lambda t: 2600 * (1 - t) + 200, lambda t: (1 - t) ** 3, 9), 1.1)
    save("sugar_burst.wav", boom, HI, .62)
    sp = [0.0] * int(.95 * HI)
    for i, n in enumerate((77, 81, 84, 89)): add(sp, int(i * .055 * HI), partials(midi(n), .7, HI, CELESTA), .8 - i * .12)
    save("sugar_special.wav", sp, HI, .42)
    no = partials(196, .22, HI, ((1, 1, .05), (2.7, .25, .02))); add(no, int(.085 * HI), partials(165, .13, HI, ((1, 1, .05), (2.7, .2, .02))), .9)
    save("sugar_no.wav", no, HI, .34)
    win = [0.0] * int(2.6 * HI)
    for t, n, g in ((0, 65, .7), (.13, 69, .7), (.26, 72, .75), (.39, 77, .9), (.62, 76, .6), (.75, 77, 1), (.75, 69, .5), (.75, 60, .5), (.95, 84, .5)):
        add(win, int(t * HI), partials(midi(n), 1.6, HI, CELESTA), g)
    save("sugar_win.wav", win, HI, .55)

def reverb(buf, sr, mix):
    """Small warm room. Runs the loop twice so the tail wraps and the loop point is seamless."""
    n = len(buf); wet = [0.0] * n
    for ms, fb in ((29.7, .77), (37.1, .75), (41.1, .73), (43.7, .71)):
        d = int(ms * sr / 1000); line = [0.0] * d; lp = 0.0; p = 0
        for rnd in (0, 1):
            for i in range(n):
                y = line[p]; lp += (y - lp) * .38; line[p] = buf[i] + lp * fb; p = p + 1 if p + 1 < d else 0
                if rnd: wet[i] += y * .25
    return [a + b * mix for a, b in zip(buf, wet)]

def calm_theme(name, root, bpm, chords, lead, arp, seed, peak=.42):
    """A gentle loop: breathing pad, round bass, plucked arpeggio and a sparse singable melody."""
    r = random.Random(seed); beat = 60 / bpm; n = int(len(chords) * 4 * beat * LO); buf = [0.0] * n
    scale = [root + o + s for o in (12, 24) for s in (0, 2, 4, 7, 9)]; note = 4
    for bar, (deg, kind) in enumerate(chords):
        at = bar * 4 * beat; third = 3 if kind == "m" else 4; seventh = 10 if kind == "m" else 11
        base = root + deg; tones = [base, base + third, base + 7, base + seventh]
        dur = 4 * beat + 1.2; m = int(dur * LO)                           # pad: two slightly detuned voices per note
        pad = [0.0] * m
        for t in tones:
            for det in (.9975, 1.0025):
                w = 2 * math.pi * midi(t) * det / LO; ph = r.random() * 6.28
                for i in range(m): pad[i] += math.sin(w * i + ph)
        for i in range(m): pad[i] *= .020 * min(1, i / (1.1 * LO), (m - i) / (1.2 * LO))
        add(buf, int(at * LO), pad, 1, True)
        for b, g in ((0, .30), (2.5, .17)):
            add(buf, int((at + b * beat) * LO), partials(midi(base - 12), 1.5, LO, ((1, 1, .55), (2, .22, .3)), .012), g, True)
        order = (0, 2, 3, 1, 2, 3, 1, 2)
        for k in range(8):
            if k and r.random() < .22: continue
            t = at + k * beat / 2 + r.uniform(-.008, .012)
            add(buf, int(max(0, t) * LO), partials(midi(tones[order[k]] + 12), 1.3, LO, arp), .11 * (1.25 if k == 0 else r.uniform(.7, 1)), True)
        if bar % 4 != 3:                                                   # melody rests every fourth bar so it can breathe
            for b, length in r.choice((((0, 1.5), (1.5, .5), (2, 2)), ((0, 1), (1, 1), (2, 2)), ((.5, 1), (1.5, 2.5)), ((0, 3), (3, 1)))):
                note = min(8, max(1, note + r.choice((-2, -1, -1, 0, 1, 1, 2)))); p = scale[note]
                if b in (0, 2): p = min((q for q in scale if (q - base) % 12 in (0, third, 7)), key=lambda q: abs(q - p))
                add(buf, int((at + b * beat) * LO), partials(midi(p), 2.2, LO, lead), .20 * r.uniform(.8, 1), True)
    save(name, reverb(buf, LO, .55), LO, peak)

if __name__ == "__main__":
    sugar_effects()
    A = [(0, ""), (9, "m"), (5, ""), (7, "")]; B = [(4, "m"), (9, "m"), (2, "m"), (7, "")]; C = [(5, ""), (4, "m"), (2, "m"), (7, "")]
    calm_theme("stem_candy_sparkle.wav", 53, 82, A + A + B + A + C + B, CELESTA, KALIMBA, 11)
