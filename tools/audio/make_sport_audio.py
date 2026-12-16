"""Makes the sounds of the sports games: bat, stumps, glove, crowd, kick, net, posts, whistle, darts.

Everything is built from struck-wood and struck-metal models (a few fading tones and a click) and shaped noise.
The crowd is some sixty voices, each a buzzing tone through two throat bands, gliding and fading on its own.
Run: python3 tools/audio/make_sport_audio.py
"""
import array, math, pathlib, random, wave

OUT = pathlib.Path(__file__).resolve().parents[2] / "composeApp/src/commonMain/composeResources/files/audio"
RATE = 44100

def save(name, x, level):
    peak = max(map(abs, x)) or 1; fade = min(400, len(x))
    x = [v * min(1, (len(x) - i) / fade) for i, v in enumerate(x)]
    with wave.open(str(OUT / name), "wb") as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(RATE); w.writeframes(array.array("h", (int(v / peak * level * 32767) for v in x)).tobytes())
    print(name, round(len(x) / RATE, 2), "s")

def blank(sec): return [0.0] * int(sec * RATE)

def struck(x, at, tones, loud=1.0, click=.5, soft=.0012):
    """tones: (Hz, loudness, seconds to fade). click: the very first knock, as noise."""
    s = int(at * RATE)
    for hz, amp, fade in tones:
        ph = random.random() * 6.28; w = 2 * math.pi * hz / RATE
        for i in range(min(len(x) - s, int(fade * 7 * RATE))):
            t = i / RATE; x[s + i] += loud * amp * math.sin(ph + w * i) * math.exp(-t / fade) * min(1, t / soft)
    low = 0.0
    for i in range(min(len(x) - s, int(.012 * RATE))):
        t = i / RATE; low += .45 * (random.uniform(-1, 1) - low); x[s + i] += loud * click * low * math.exp(-t / .0026)

def noise(x, at, sec, hz, width, shape, loud=1.0):
    """Noise through one band whose middle hz(t) and loudness shape(t) may change; t is 0..1."""
    s = int(at * RATE); n = min(len(x) - s, int(sec * RATE)); low = band = 0.0
    for i in range(n):
        u = i / n; f = 2 * math.sin(math.pi * min(hz(u), 7000) / RATE); low += f * band; high = random.uniform(-1, 1) - low - width * band; band += f * high
        x[s + i] += band * shape(u) * loud

def hump(a, b): return lambda u: min(1, u / a) * min(1, (1 - u) / b)

random.seed(21)
# A leather ball on willow: short, woody, with a dark body.
x = blank(.32); struck(x, 0, [(415, 1, .030), (905, .75, .018), (1480, .5, .011), (2350, .28, .006), (210, .55, .035)], click=1.3); save("cricket_bat.wav", x, .68)
x = blank(.16); struck(x, 0, [(1250, 1, .010), (2600, .7, .006), (690, .4, .014)], click=1.0); save("cricket_edge.wav", x, .40)
# Three stumps and two bails knocked about.
x = blank(.9)
for at, k, hz in [(0, 1, 620), (.012, .9, 760), (.035, .7, 690), (.16, .30, 980), (.24, .35, 720), (.36, .22, 1100), (.47, .16, 830)]: struck(x, at, [(hz, 1, .022), (hz * 2.31, .6, .012), (hz * 3.9, .3, .006)], loud=k, click=.8)
save("cricket_stumps.wav", x, .62)
# A ball into gloves: no tone, just a soft thump.
x = blank(.22); struck(x, 0, [(135, 1, .030), (260, .5, .016)], click=1.6, soft=.002); noise(x, 0, .10, lambda u: 700 - 400 * u, .9, lambda u: math.exp(-u * 7), .35); save("glove_catch.wav", x, .55)

def crowd(sec, people, glide, envelope, wide=1.0):
    x = blank(sec); n = len(x)
    for _ in range(people):
        f0 = random.choice([random.uniform(130, 210), random.uniform(200, 330)]) * wide; start = random.uniform(0, .20); a = random.uniform(.5, 1); phase = random.random(); wob = random.uniform(4, 7); wp = random.random() * 6.28
        f1 = random.uniform(620, 820); f2 = random.uniform(1050, 1350); l1 = b1 = l2 = b2 = 0.0; k1 = 2 * math.sin(math.pi * f1 / RATE); k2 = 2 * math.sin(math.pi * f2 / RATE); s = int(start * RATE); gain = .5 + random.random()
        for i in range(s, n):
            u = (i - s) / (n - s); t = i / RATE; phase += f0 * glide(u) * (1 + .012 * math.sin(wp + wob * 6.28 * t)) / RATE; saw = 2 * (phase % 1) - 1 + random.uniform(-.25, .25)
            l1 += k1 * b1; h1 = saw - l1 - .16 * b1; b1 += k1 * h1; l2 += k2 * b2; h2 = saw - l2 - .18 * b2; b2 += k2 * h2
            x[i] += (b1 + .6 * b2) * envelope(min(1, u * a + (1 - a) * u * u)) * gain
    return x

def clap(x, count, first, last, loud):
    for _ in range(count):
        s = int((first + (last - first) * random.random()) * RATE); g = loud * random.uniform(.3, 1); hz = random.uniform(900, 2100); f = 2 * math.sin(math.pi * hz / RATE); low = band = 0.0
        for i in range(min(len(x) - s, int(.014 * RATE))): low += f * band; high = random.uniform(-1, 1) - low - .5 * band; band += f * high; x[s + i] += g * band * math.exp(-i / RATE / .0035)

swell = lambda u: min(1, u / .10) * (1 - u) ** 1.4
x = crowd(2.0, 46, lambda u: 1.0 + .16 * min(1, u / .16) - .10 * u, swell); clap(x, 420, .12, 1.8, 5.0); noise(x, 0, 2.0, lambda u: 1500, 1.4, swell, 5.0); save("crowd_cheer.wav", x, .62)
x = crowd(1.35, 34, lambda u: 1.06 - .26 * u, lambda u: min(1, u / .12) * (1 - u) ** 1.2, .92); noise(x, 0, 1.3, lambda u: 800 - 250 * u, 1.3, hump(.12, .8), 3.0); save("crowd_ooh.wav", x, .46)
x = blank(1.5); clap(x, 300, 0, 1.25, 1); save("crowd_clap.wav", x, .34)

# Football: boot on ball, net, post, whistle.
x = blank(.30); struck(x, 0, [(92, 1, .045), (168, .7, .026), (330, .25, .012)], click=1.1, soft=.0015); save("ball_kick.wav", x, .68)
x = blank(.55); noise(x, 0, .5, lambda u: 2600 - 1500 * u, 1.0, lambda u: min(1, u / .05) * (1 - u) ** 2.2); noise(x, .03, .4, lambda u: 5200, 1.2, lambda u: min(1, u / .08) * (1 - u) ** 3, .6); save("net_swish.wav", x, .42)
x = blank(1.1); struck(x, 0, [(523, 1, .20), (1187, .6, .13), (2210, .35, .07), (262, .5, .09), (3350, .18, .035)], click=.7); save("goal_post.wav", x, .50)
x = blank(.62); n = len(x); low = band = 0.0
for i in range(n):
    t = i / RATE; u = i / n; trill = .62 + .38 * math.sin(2 * math.pi * 31 * t); e = min(1, u / .04) * min(1, (1 - u) / .12); hz = 2730 + 45 * math.sin(2 * math.pi * 31 * t)
    f = 2 * math.sin(math.pi * hz / RATE); low += f * band; high = random.uniform(-1, 1) - low - .03 * band; band += f * high; x[i] = e * trill * (.75 * math.sin(2 * math.pi * 2730 * t + 1.45 * math.sin(2 * math.pi * 31 * t)) + band * .05)
save("ref_whistle.wav", x, .26)

# Darts: the point into sisal, or on the wire.
x = blank(.20); struck(x, 0, [(185, 1, .022), (410, .5, .010), (980, .2, .005)], click=1.5, soft=.0008); save("dart_stick.wav", x, .60)
x = blank(.45); struck(x, 0, [(2890, .8, .045), (4630, .5, .028), (6120, .3, .016), (190, .7, .018)], click=.9); save("dart_wire.wav", x, .42)
x = blank(.18); noise(x, 0, .17, lambda u: 1400 + 1800 * u, .8, hump(.4, .5)); save("dart_throw.wav", x, .20)
# Pool: the long soft roll under the break is left out on purpose; this is the rack being lifted away.
x = blank(.5); noise(x, 0, .22, lambda u: 900 - 300 * u, .8, hump(.2, .6), .4)
for at, k in [(.02, .5), (.05, .6), (.09, .35), (.15, .25)]: struck(x, at, [(2350, .8, .010), (3900, .5, .006)], loud=k, click=.5)
save("pool_rack.wav", x, .40)
