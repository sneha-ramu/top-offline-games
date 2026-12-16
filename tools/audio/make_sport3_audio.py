"""Makes the sounds of the third sports family: home run derby, tanks, sumo, tug of war, table tennis and badminton.

Built the same way as make_sport2_audio.py: struck-wood and struck-metal models (a few fading tones and a click)
and shaped noise. Every sound starts from its own seed, so adding one never changes the others.
44.1 kHz mono 16-bit, at most 2 s, peak at most .7.
Run: python3 tools/audio/make_sport3_audio.py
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

def tone(x, at, sec, hz, shape, loud=1.0, harmonics=((1, 1),)):
    """A held note: hz(t) may glide; harmonics are (multiple, loudness)."""
    s = int(at * RATE); n = min(len(x) - s, int(sec * RATE)); ph = 0.0
    for i in range(n):
        u = i / n; ph += 2 * math.pi * hz(u) / RATE
        x[s + i] += loud * shape(u) * sum(a * math.sin(ph * m) for m, a in harmonics)

def hump(a, b): return lambda u: min(1, u / a) * min(1, (1 - u) / b)

def make(name, seed, sec, level, build):
    random.seed(seed); x = blank(sec); build(x); save(name, x, level)

# ---------- Home run derby ----------
# Maple on a hard ball: a sharp, high crack with a short woody ring.
make("derby_crack.wav", 601, .55, .70, lambda x: (struck(x, 0, [(1180, 1, .018), (2350, .7, .010), (3900, .45, .006), (610, .5, .030), (240, .35, .040)], click=2.2, soft=.0004), noise(x, 0, .09, lambda u: 3200, .9, lambda u: math.exp(-u * 7), .5)))
# The bat through the air: a quick low swish.
make("derby_whiff.wav", 602, .32, .40, lambda x: noise(x, 0, .30, lambda u: 500 + 1400 * math.sin(math.pi * u), 1.4, lambda u: math.sin(math.pi * u) ** 2))
# The pitch on its way: a thin breath of air.
make("derby_pitch.wav", 603, .45, .25, lambda x: noise(x, 0, .42, lambda u: 1800 + 1800 * u, 1.6, lambda u: min(1, u / .5) * (1 - u) ** .6))
# A ballpark organ: a rising run of four bright chords.
def organ(x):
    pipes = ((1, 1), (2, .55), (3, .32), (4, .22), (6, .12))
    for i, (root, at) in enumerate([(392.0, 0), (523.3, .16), (659.3, .32), (784.0, .48)]):
        for k in (1, 1.26, 1.5):
            tone(x, at, .55 if i < 3 else 1.05, lambda u, r=root * k: r * (1 + .004 * math.sin(u * 40)), hump(.04, .25 if i < 3 else .4), .3, pipes)
make("derby_organ.wav", 604, 1.6, .55, organ)

# ---------- Tank ricochet ----------
# A shell glancing off a wall: a short metal ping that falls in pitch.
def ping(x):
    s = 0
    for i in range(int(.35 * RATE)):
        t = i / RATE; f = 2600 - 1300 * t / .35; s += 2 * math.pi * f / RATE; x[i] += .8 * math.sin(s) * math.exp(-t / .07) * min(1, t / .001)
    struck(x, 0, [(900, .4, .02)], click=.9)
make("tank_ping.wav", 701, .4, .45, ping)
# A tank hit: a deep blast and crackle.
def blast(x):
    noise(x, 0, 1.3, lambda u: 140 + 500 * math.exp(-u * 5), 1.0, lambda u: min(1, u / .01) * math.exp(-u * 3.2), 1.4)
    struck(x, 0, [(55, 1, .18), (90, .7, .10)], loud=1.4, click=2.0, soft=.002)
    for _ in range(40): struck(x, random.uniform(.03, .7) ** 1.3, [(random.uniform(1200, 3600), .3, .004)], loud=random.uniform(.1, .4), click=.8)
make("tank_blast.wav", 702, 1.4, .68, blast)
# Picking up a crate: two bright bell notes, a fifth apart.
make("tank_pickup.wav", 703, .7, .45, lambda x: (struck(x, 0, [(880, 1, .12), (2640, .3, .04), (1760, .2, .06)], click=.2), struck(x, .09, [(1318.5, 1, .16), (3955, .25, .05), (2637, .2, .07)], click=.2)))

# ---------- Sumo ----------
# Bodies meeting: a deep padded thump.
make("sumo_thud.wav", 801, .5, .66, lambda x: (struck(x, 0, [(62, 1, .07), (124, .55, .04), (230, .25, .02)], click=1.6, soft=.003), noise(x, 0, .12, lambda u: 700, 1.0, lambda u: math.exp(-u * 6), .5)))
# A palm slap: a short bright crack of skin.
make("sumo_slap.wav", 802, .25, .55, lambda x: (noise(x, 0, .12, lambda u: 2600 - 1200 * u, .9, lambda u: math.exp(-u * 9), 1.4), struck(x, 0, [(330, .5, .012)], click=1.8, soft=.0005)))
# A stamp on hard clay.
make("sumo_stomp.wav", 803, .45, .60, lambda x: (struck(x, 0, [(48, 1, .08), (96, .5, .05), (180, .25, .02)], click=1.0, soft=.004), noise(x, .005, .25, lambda u: 400, 1.2, lambda u: math.exp(-u * 4), .6)))
# A big barrel drum for the start and the end of a bout.
def taiko(x):
    for at, k in [(0, 1), (.32, .7)]:
        struck(x, at, [(72, 1, .22), (108, .45, .12), (165, .25, .06)], loud=k, click=1.2, soft=.004)
        noise(x, at, .18, lambda u: 900, 1.1, lambda u: math.exp(-u * 8), .35 * k)
make("sumo_drum.wav", 804, 1.3, .66, taiko)

# ---------- Tug of war ----------
# The beat to pull on: a deep drum with a soft skin.
make("tug_drum.wav", 901, .45, .60, lambda x: (struck(x, 0, [(88, 1, .11), (132, .4, .06), (210, .2, .03)], click=.9, soft=.003), noise(x, 0, .06, lambda u: 1200, 1.0, lambda u: math.exp(-u * 8), .25)))
# The rope pulled tight: a dry creak of fibres.
def creak(x):
    for i in range(14): struck(x, i * .018 + random.uniform(0, .006), [(random.uniform(260, 420), .6, .006), (random.uniform(900, 1300), .3, .003)], loud=random.uniform(.4, 1), click=.7)
    noise(x, 0, .28, lambda u: 650, 2.0, hump(.2, .4), .4)
make("tug_creak.wav", 902, .32, .38, creak)
# Into the mud: a heavy wet plop with a slap of spray.
def mud(x):
    for i in range(int(.28 * RATE)):
        t = i / RATE; x[i] += math.sin(2 * math.pi * (180 * t + 260 * t * t / .28)) * math.exp(-t / .09) * .9
    noise(x, 0, .9, lambda u: 900 - 500 * u, .9, lambda u: min(1, u / .02) * (1 - u) ** 2.4, 1.0)
    for _ in range(26): struck(x, random.uniform(.04, .6), [(random.uniform(300, 900), .3, .01)], loud=random.uniform(.15, .5), click=.6)
make("tug_splash.wav", 903, 1.0, .62, mud)

# ---------- Table tennis ----------
# A celluloid ball off a rubber paddle: a hollow, soft tock.
make("pong_paddle.wav", 1001, .25, .55, lambda x: struck(x, 0, [(1450, 1, .014), (2950, .45, .007), (720, .5, .012)], click=1.0, soft=.0004))
# Off the table: higher and drier.
make("pong_table.wav", 1002, .22, .50, lambda x: struck(x, 0, [(2100, 1, .010), (4100, .35, .005), (980, .35, .008)], click=.8, soft=.0003))
# Into the net: a soft thrum.
make("pong_net.wav", 1003, .35, .40, lambda x: (noise(x, 0, .3, lambda u: 900, 1.6, lambda u: math.exp(-u * 5), 1.0), struck(x, 0, [(240, .5, .03)], click=.4)))

# ---------- Badminton ----------
# Gut strings on a feather shuttle: a light, crisp ping.
make("shuttle_hit.wav", 1101, .3, .50, lambda x: (struck(x, 0, [(1900, .8, .012), (3600, .5, .007), (950, .35, .010)], click=1.3, soft=.0003), noise(x, 0, .05, lambda u: 4200, 1.0, lambda u: math.exp(-u * 8), .3)))
# A smash: the same, harder, with the whip of the racket before it.
def smash(x):
    noise(x, 0, .10, lambda u: 800 + 2400 * u, 1.3, lambda u: u ** 2, .6)
    struck(x, .095, [(1650, 1, .016), (3300, .6, .008), (780, .5, .014)], loud=1.3, click=2.0, soft=.0003)
make("shuttle_smash.wav", 1102, .4, .62, smash)
# The shuttle lands on the court: a soft feathery tap.
make("shuttle_floor.wav", 1103, .22, .35, lambda x: (struck(x, 0, [(520, .6, .010), (1300, .3, .005)], click=.8), noise(x, 0, .08, lambda u: 2600, 1.0, lambda u: math.exp(-u * 9), .3)))
# A shoe on a sprung wooden floor.
make("court_squeak.wav", 1104, .22, .28, lambda x: tone(x, 0, .2, lambda u: 1450 + 650 * math.sin(math.pi * u), hump(.15, .3), .6, ((1, 1), (2, .4), (3, .2))))
