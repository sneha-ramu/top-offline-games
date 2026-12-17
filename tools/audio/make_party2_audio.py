"""Makes the sounds of the second set of party games for one phone: bumper cars, memory duel, colour grab,
castle siege, light racers and spin tops.

Built like make_sport3_audio.py: struck models (a few fading tones and a click) and shaped noise.
Every sound starts from its own seed, so adding one never changes the others.
44.1 kHz mono 16-bit, at most 2 s, peak at most .7.
Run: python3 tools/audio/make_party2_audio.py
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

# ---------- Bumper cars ----------
# Rubber bumper on rubber bumper: a dull, bouncy thump with a little rattle of the car body.
make("bumper_bump.wav", 901, .35, .6, lambda x: (noise(x, 0, .14, lambda u: 420 - 240 * u, 1.0, lambda u: min(1, u / .02) * (1 - u) ** 2, 1.3), struck(x, 0, [(95, .9, .06), (190, .4, .03), (1250, .12, .02)], click=.5, soft=.002), noise(x, .03, .12, lambda u: 2600, 2.0, lambda u: math.exp(-u * 6), .15)))
# A big hit: heavier thump, a metal clank and the body ringing.
make("bumper_wallop.wav", 902, .6, .68, lambda x: (noise(x, 0, .2, lambda u: 380 - 220 * u, .9, lambda u: min(1, u / .015) * (1 - u) ** 2, 1.6), struck(x, 0, [(70, 1, .09), (140, .5, .05)], click=.9, soft=.002), struck(x, .01, [(620, .25, .12), (1480, .2, .08), (2330, .12, .05)], click=.3, soft=.001)))
# A car drops into the water: a plop and a wash of spray.
def splash(x):
    tone(x, 0, .12, lambda u: 260 + 500 * u, lambda u: min(1, u / .05) * (1 - u), .6, ((1, 1), (2, .2)))
    noise(x, .02, .7, lambda u: 2400 - 1600 * u, .7, lambda u: min(1, u / .04) * (1 - u) ** 1.5, 1.4)
    noise(x, .05, .9, lambda u: 700, 1.2, lambda u: math.exp(-u * 3) * (.7 + .3 * random.random()), .7)
    for _ in range(40): t = .1 + random.random() * .7; struck(x, t, [(random.uniform(900, 2600), .2, .01)], loud=random.uniform(.05, .25), click=.2, soft=.001)
make("bumper_splash.wav", 903, 1.1, .62, splash)
# A power-up taken: three quick glassy notes going up.
make("bumper_pick.wav", 904, .55, .5, lambda x: [struck(x, k * .06, [(f, 1, .12), (f * 2, .3, .05), (f * 3.01, .12, .03)], click=.25, soft=.0005) for k, f in enumerate((880, 1109, 1319))])
# The count before a round: a fairground bell, single and bright.
make("bumper_count.wav", 905, .7, .5, lambda x: struck(x, 0, [(1046, 1, .18), (2093, .35, .1), (2794, .25, .06), (1568, .2, .12)], click=.5, soft=.0005))
# Go: the power comes on, a buzz that rises.
make("bumper_go.wav", 906, .8, .45, lambda x: (tone(x, 0, .75, lambda u: 110 + 25 * u, hump(.05, .25), .8, ((1, 1), (2, .5), (3, .35), (4, .25), (6, .12))), noise(x, 0, .75, lambda u: 3200, 2.0, hump(.05, .25), .25)))

# ---------- Memory duel ----------
# A card turned on felt: a papery flick and a soft pat.
make("memory_flip.wav", 911, .22, .5, lambda x: (noise(x, 0, .09, lambda u: 3000 + 2500 * u, 1.4, lambda u: math.sin(math.pi * u) ** 2, .9), noise(x, .06, .07, lambda u: 500, 1.0, lambda u: min(1, u / .1) * (1 - u) ** 2, .8), struck(x, .06, [(240, .3, .015)], click=.4, soft=.001)))
# A pair: two warm marimba notes a fifth apart.
make("memory_pair.wav", 912, .8, .55, lambda x: (struck(x, 0, [(659, 1, .16), (2636, .2, .03), (1318, .12, .05)], click=.3, soft=.0008), struck(x, .1, [(988, 1, .22), (3952, .15, .03), (1976, .12, .06)], click=.3, soft=.0008)))
# Not a pair: a soft hollow knock, twice and lower.
make("memory_miss.wav", 913, .4, .4, lambda x: (struck(x, 0, [(330, .8, .04), (660, .2, .02)], click=.4, soft=.001), struck(x, .11, [(262, .8, .05), (524, .2, .02)], click=.4, soft=.001)))

# ---------- Colour grab ----------
# The nozzle fires: a soft hollow thup of air.
make("colour_fire.wav", 921, .25, .45, lambda x: (tone(x, 0, .12, lambda u: 320 - 150 * u, lambda u: min(1, u / .05) * (1 - u) ** 2, .8, ((1, 1), (2, .3))), noise(x, 0, .1, lambda u: 1200, 1.0, lambda u: math.exp(-u * 5), .5)))
# Paint lands: a wet, sticky splat.
def splat(x):
    noise(x, 0, .18, lambda u: 900 - 500 * u, .6, lambda u: min(1, u / .02) * (1 - u) ** 1.5, 1.4)
    noise(x, .01, .12, lambda u: 2800, 1.6, lambda u: math.exp(-u * 6) * (.6 + .4 * random.random()), .5)
    for _ in range(12): struck(x, random.uniform(.02, .2), [(random.uniform(500, 1400), .2, .008)], loud=random.uniform(.1, .3), click=.6, soft=.0005)
make("colour_splat.wav", 922, .32, .55, splat)
# A loop closed: a quick rising brush stroke and a bright little chord.
make("colour_close.wav", 923, .9, .5, lambda x: (noise(x, 0, .35, lambda u: 800 + 3000 * u, 1.2, lambda u: math.sin(math.pi * u) ** 2, .6), struck(x, .25, [(784, 1, .2), (988, .8, .2), (1175, .7, .2), (1568, .3, .1)], click=.2, soft=.001)))
# The last seconds: a light woodblock tick.
make("colour_tick.wav", 924, .15, .45, lambda x: struck(x, 0, [(1760, .7, .012), (880, .5, .02)], click=.8, soft=.0003))
# Brushes down: a small handbell.
make("colour_bell.wav", 925, 1.4, .5, lambda x: struck(x, 0, [(1568, 1, .3), (3136, .4, .15), (2352, .3, .2), (4180, .15, .08)], click=.6, soft=.0006))

# ---------- Castle siege ----------
# The cannon: a deep boom, a sharp crack of powder and the rumble rolling away.
make("siege_fire.wav", 931, 1.3, .7, lambda x: (struck(x, 0, [(48, 1, .18), (75, .6, .12), (110, .3, .08)], click=1.0, soft=.002), noise(x, 0, 1.2, lambda u: 500 - 380 * u, .8, lambda u: min(1, u / .01) * (1 - u) ** 2.5, 1.4), noise(x, 0, .08, lambda u: 3000, 1.5, lambda u: math.exp(-u * 4), .6)))
# A ball bursts: a thump and stones and dust spilling down.
def siege_burst(x):
    struck(x, 0, [(60, 1, .12), (95, .5, .08)], click=.9, soft=.002)
    noise(x, 0, .9, lambda u: 900 - 600 * u, .9, lambda u: min(1, u / .01) * (1 - u) ** 2, 1.2)
    for _ in range(18): struck(x, random.uniform(.05, .7), [(random.uniform(700, 2200), .3, .01), (random.uniform(200, 500), .2, .02)], loud=random.uniform(.1, .35), click=.7, soft=.0005)
make("siege_burst.wav", 932, 1.1, .68, siege_burst)
# A block breaks: a dry stony crack with bits falling.
def siege_crack(x):
    noise(x, 0, .1, lambda u: 2200 - 900 * u, 1.4, lambda u: math.exp(-u * 5), 1.0)
    struck(x, 0, [(340, .6, .03), (820, .4, .02)], click=1.0, soft=.0004)
    for _ in range(6): struck(x, random.uniform(.06, .35), [(random.uniform(900, 2600), .3, .008)], loud=random.uniform(.15, .3), click=.6, soft=.0004)
make("siege_crack.wav", 933, .45, .6, siege_crack)
# A block lands on another: a dull heavy knock.
make("siege_thud.wav", 934, .3, .55, lambda x: (struck(x, 0, [(85, 1, .05), (170, .4, .03)], click=.8, soft=.0015), noise(x, 0, .18, lambda u: 380, 1.0, lambda u: math.exp(-u * 6), .7)))
# The crown falls: bright metal clattering and a ring.
def siege_crown(x):
    for k, at in enumerate([0, .14, .24, .31, .36]):
        struck(x, at, [(1318 + k * 40, .7, .25), (1975, .4, .18), (2637, .25, .12), (3520, .15, .06)], loud=1 - k * .15, click=.5, soft=.0005)
make("siege_crown.wav", 935, 1.4, .6, siege_crown)
# A split shot breaks open: a quick pop and a whistle.
make("siege_split.wav", 936, .4, .5, lambda x: (struck(x, 0, [(520, .6, .02)], click=.9, soft=.0005), tone(x, .02, .35, lambda u: 1800 - 900 * u, lambda u: math.sin(math.pi * u) ** 2, .35, ((1, 1), (2, .15)))))

# ---------- Light racers ----------
# Countdown and start: clean electronic beeps.
make("light_count.wav", 941, .3, .5, lambda x: tone(x, 0, .22, lambda u: 660, hump(.02, .5), 1, ((1, 1), (2, .25), (3, .1))))
make("light_go.wav", 942, .7, .55, lambda x: (tone(x, 0, .6, lambda u: 880 + 440 * min(1, u * 3), hump(.02, .5), 1, ((1, 1), (2, .3), (3, .15))), noise(x, 0, .6, lambda u: 1500 + 3000 * u, 1.5, hump(.1, .6), .3)))
# A turn: a soft clipped blip.
make("light_turn.wav", 943, .09, .4, lambda x: tone(x, 0, .08, lambda u: 1200 - 300 * u, hump(.05, .6), 1, ((1, 1), (2, .2))))
# Boost: a rising whoosh with a hum underneath.
make("light_boost.wav", 944, 1.0, .55, lambda x: (noise(x, 0, .95, lambda u: 400 + 4000 * u, 1.0, lambda u: math.sin(math.pi * u) ** 1.5, 1.0), tone(x, 0, .9, lambda u: 110 + 220 * u, hump(.1, .5), .5, ((1, 1), (2, .5), (3, .3)))))
# A crash: a glassy burst and a low hit.
def light_crash(x):
    struck(x, 0, [(70, 1, .1), (140, .4, .05)], click=1.0, soft=.002)
    noise(x, 0, .6, lambda u: 5000 - 3500 * u, 1.2, lambda u: math.exp(-u * 4), .8)
    for _ in range(16): struck(x, random.uniform(0, .4), [(random.uniform(2500, 6000), .3, .02)], loud=random.uniform(.1, .3), click=.3, soft=.0003)
    tone(x, 0, .5, lambda u: 900 - 800 * u, lambda u: (1 - u) ** 2, .4, ((1, 1), (1.5, .4)))
make("light_crash.wav", 945, .9, .65, light_crash)

# ---------- Spin tops ----------
# Countdown: a wooden tock; then the rip: a ripcord zip and a whirr.
make("spin_count.wav", 951, .25, .5, lambda x: struck(x, 0, [(980, .8, .02), (490, .5, .03)], click=.8, soft=.0004))
make("spin_rip.wav", 952, 1.0, .6, lambda x: (noise(x, 0, .35, lambda u: 1200 + 3000 * u, 2.0, lambda u: min(1, u / .05) * (1 - u), 1.0), tone(x, .25, .75, lambda u: 300 + 250 * u, hump(.15, .5), .5, ((1, 1), (2, .5), (3, .35), (5, .15)))))
# Tops clash: a bright metal clink over a scrape.
def spin_clash(x):
    struck(x, 0, [(2300, .6, .05), (3450, .4, .035), (5200, .2, .02), (880, .3, .04)], click=.9, soft=.0003)
    noise(x, 0, .12, lambda u: 4000, 1.4, lambda u: math.exp(-u * 4), .35)
make("spin_clash.wav", 953, .4, .6, spin_clash)
# A top hits the wooden rim: a hollow knock.
make("spin_rim.wav", 954, .3, .5, lambda x: struck(x, 0, [(240, .8, .04), (520, .4, .025), (1100, .15, .015)], click=.7, soft=.0006))
# A nudge: a quick soft swish.
make("spin_nudge.wav", 955, .25, .45, lambda x: noise(x, 0, .22, lambda u: 900 + 2000 * u, 1.4, lambda u: math.sin(math.pi * u) ** 2, 1.0))
# Low spin: a slow rattling wobble.
def spin_wobble(x):
    for k in range(9): struck(x, k * .09 * (1 + k * .06), [(620, .4, .02), (1300, .2, .01)], loud=1 - k * .08, click=.6, soft=.0004)
make("spin_wobble.wav", 956, 1.2, .45, spin_wobble)
# A top falls over: a clatter that speeds up and stops.
def spin_topple(x):
    t = 0.0; gap = .12
    for k in range(12): struck(x, t, [(700 + k * 30, .5, .015), (1500, .25, .01)], loud=1 - k * .05, click=.7, soft=.0004); t += gap; gap *= .78
    struck(x, t + .02, [(400, .6, .05)], click=.8, soft=.0005)
make("spin_topple.wav", 957, 1.0, .55, spin_topple)
# Knocked out of the bowl: a whoosh and a clatter far off.
make("spin_flyout.wav", 958, 1.1, .6, lambda x: (noise(x, 0, .5, lambda u: 2500 - 1800 * u, 1.2, lambda u: math.sin(math.pi * u), 1.0), struck(x, .55, [(900, .4, .02), (1800, .2, .015)], loud=.5, click=.6, soft=.0004), struck(x, .7, [(760, .3, .02)], loud=.35, click=.6, soft=.0004)))
