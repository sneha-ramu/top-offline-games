"""Makes the sounds of the fourth sports family: boxing, beach volley, ski slalom, fishing and the skate park.

Built the same way as make_sport3_audio.py: struck models (a few fading tones and a click) and shaped noise.
Every sound starts from its own seed, so adding one never changes the others.
44.1 kHz mono 16-bit, at most 2 s, peak at most .7.
Run: python3 tools/audio/make_sport4_audio.py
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

# ---------- Boxing ----------
# A jab landing: a quick padded smack of leather.
make("box_jab.wav", 1201, .3, .55, lambda x: (noise(x, 0, .09, lambda u: 1500 - 700 * u, .9, lambda u: math.exp(-u * 7), 1.3), struck(x, 0, [(140, .8, .03), (290, .4, .015)], click=1.6, soft=.0006)))
# A heavy punch: a deep thump with a crack of leather on top.
def punch(x):
    struck(x, 0, [(68, 1, .09), (120, .6, .05), (240, .3, .02)], loud=1.2, click=2.2, soft=.0015)
    noise(x, 0, .16, lambda u: 1900 - 1200 * u, .8, lambda u: math.exp(-u * 6), 1.4)
make("box_punch.wav", 1202, .5, .68, punch)
# A punch caught on the gloves: dull and soft, more pillow than crack.
make("box_block.wav", 1203, .3, .50, lambda x: (struck(x, 0, [(110, 1, .04), (210, .4, .02)], click=.6, soft=.002), noise(x, 0, .08, lambda u: 600, 1.1, lambda u: math.exp(-u * 8), .6)))
# A glove through the air: a short swish.
make("box_whoosh.wav", 1204, .26, .38, lambda x: noise(x, 0, .24, lambda u: 600 + 1600 * math.sin(math.pi * u), 1.4, lambda u: math.sin(math.pi * u) ** 2))
# The ring bell: two strokes on a brass bell.
def bell(x):
    for at in (0, .34):
        struck(x, at, [(1180, 1, .45), (2950, .45, .20), (2050, .35, .25), (4300, .15, .08), (590, .2, .5)], click=.6, soft=.0005)
make("box_bell.wav", 1205, 1.6, .55, bell)
# A body landing on the canvas: a big low thud and the ring boards shaking.
def canvas(x):
    struck(x, 0, [(46, 1, .14), (82, .7, .08), (150, .35, .04)], loud=1.3, click=1.6, soft=.004)
    noise(x, 0, .5, lambda u: 380, 1.0, lambda u: math.exp(-u * 4), .7)
    for k in range(5): struck(x, .05 + k * .045, [(random.uniform(180, 260), .25, .02)], loud=.5 / (k + 1), click=.4)
make("box_canvas.wav", 1206, .8, .66, canvas)
# The referee's count: a firm low clap.
make("box_count.wav", 1207, .25, .48, lambda x: (noise(x, 0, .07, lambda u: 1300, .8, lambda u: math.exp(-u * 9), 1.4), struck(x, 0, [(220, .3, .01)], click=1.2, soft=.0005)))

# ---------- Beach volley ----------
# The ball on forearms: a soft hollow bump.
make("beach_bump.wav", 1301, .3, .52, lambda x: (struck(x, 0, [(190, 1, .035), (380, .4, .015), (95, .5, .03)], click=.9, soft=.0012), noise(x, 0, .05, lambda u: 900, 1.0, lambda u: math.exp(-u * 8), .4)))
# A set with the fingers: lighter and higher.
make("beach_set.wav", 1302, .25, .45, lambda x: struck(x, 0, [(330, 1, .025), (690, .35, .012)], click=.8, soft=.0008))
# A spike: a hard palm slap with a ringing ball.
def spike(x):
    noise(x, 0, .12, lambda u: 2600 - 900 * u, .85, lambda u: math.exp(-u * 8), 1.6)
    struck(x, 0, [(240, .8, .05), (480, .45, .03), (720, .2, .02)], loud=1.1, click=2.2, soft=.0004)
make("beach_spike.wav", 1303, .45, .66, spike)
# The ball into sand: a muffled thump and a spray of grains.
def sand(x):
    struck(x, 0, [(90, 1, .05), (160, .4, .02)], click=1.0, soft=.003)
    noise(x, .005, .45, lambda u: 3500 - 1500 * u, .9, lambda u: min(1, u / .03) * (1 - u) ** 2, .7)
make("beach_sand.wav", 1304, .5, .55, sand)
# A wave running up the beach and back.
make("beach_wave.wav", 1305, 1.9, .30, lambda x: (noise(x, 0, 1.9, lambda u: 500 + 900 * math.sin(math.pi * u), .7, lambda u: math.sin(math.pi * min(1, u * 1.2)) ** 1.5, 1.0), noise(x, .5, 1.3, lambda u: 2600, 1.2, hump(.3, .6), .35)))
# A jump off the sand: a short dry scuff.
make("beach_jump.wav", 1306, .25, .35, lambda x: noise(x, 0, .22, lambda u: 2200, 1.0, hump(.05, .6), 1.0))

# ---------- Ski slalom ----------
# Edges biting into snow: a hiss that swells and fades.
make("ski_carve.wav", 1401, .6, .40, lambda x: (noise(x, 0, .58, lambda u: 3200 + 900 * math.sin(math.pi * u), 1.3, lambda u: math.sin(math.pi * u) ** 1.3, 1.0), noise(x, 0, .58, lambda u: 900, 1.5, lambda u: math.sin(math.pi * u) ** 2, .4)))
# Brushing a gate pole: a whip of plastic.
make("ski_gate.wav", 1402, .3, .50, lambda x: (struck(x, 0, [(620, .7, .03), (1450, .5, .015), (330, .4, .04)], click=1.3, soft=.0006), noise(x, 0, .12, lambda u: 2400, 1.1, lambda u: math.exp(-u * 7), .5)))
# Missing a gate: a low soft knock, no beep.
make("ski_miss.wav", 1403, .4, .45, lambda x: struck(x, 0, [(150, 1, .09), (230, .5, .05)], click=.5, soft=.003))
# Taking off from a jump: rushing air.
make("ski_jump.wav", 1404, .6, .38, lambda x: noise(x, 0, .58, lambda u: 700 + 1800 * u, 1.3, lambda u: min(1, u / .2) * (1 - u) ** .8))
# Landing: a crunch of packed snow.
def crunch(x):
    struck(x, 0, [(85, 1, .05)], click=1.0, soft=.003)
    for _ in range(30): struck(x, random.uniform(0, .12), [(random.uniform(1800, 4200), .3, .003)], loud=random.uniform(.2, .6), click=.8)
    noise(x, 0, .3, lambda u: 2600, 1.0, lambda u: math.exp(-u * 5), .6)
make("ski_land.wav", 1405, .4, .55, crunch)
# Cowbells at the finish.
def cowbell(x):
    for k in range(5):
        at = k * .16 + random.uniform(0, .03); f = random.choice([540, 600, 680])
        struck(x, at, [(f, 1, .09), (f * 1.48, .6, .05), (f * 2.3, .3, .03)], loud=random.uniform(.6, 1), click=.7, soft=.0006)
make("ski_bell.wav", 1406, 1.3, .55, cowbell)
# A fall into soft snow: a big muffled flump.
make("ski_crash.wav", 1407, .8, .55, lambda x: (struck(x, 0, [(60, 1, .1), (110, .5, .05)], click=1.2, soft=.004), noise(x, 0, .7, lambda u: 1400 - 800 * u, 1.0, lambda u: min(1, u / .02) * (1 - u) ** 2, 1.1)))
# The start gate: one soft wooden clack.
make("ski_start.wav", 1408, .3, .45, lambda x: struck(x, 0, [(420, 1, .04), (900, .4, .02)], click=1.0, soft=.0006))

# ---------- Fishing ----------
# The rod swishing forward and the reel spinning out.
def cast(x):
    noise(x, 0, .22, lambda u: 700 + 2000 * u, 1.2, lambda u: math.sin(math.pi * u) ** 2, 1.0)
    for i in range(46): struck(x, .12 + i * .016 * (1 + i * .02), [(2400 + random.uniform(-80, 80), .2, .004)], loud=.35 * math.exp(-i / 30), click=.6)
make("fish_cast.wav", 1501, 1.4, .45, cast)
# The float or lure dropping into water.
def plop(x):
    for i in range(int(.16 * RATE)):
        t = i / RATE; x[i] += math.sin(2 * math.pi * (300 * t + 2200 * t * t)) * math.exp(-t / .035) * .9
    noise(x, .01, .35, lambda u: 1800, 1.0, lambda u: math.exp(-u * 5), .5)
make("fish_plop.wav", 1502, .45, .50, plop)
# A fish nibbling: a tiny bloop.
def nibble(x):
    for i in range(int(.1 * RATE)):
        t = i / RATE; x[i] += math.sin(2 * math.pi * (520 * t + 1800 * t * t)) * math.exp(-t / .02)
make("fish_nibble.wav", 1503, .15, .32, nibble)
# The reel turning: a run of soft ratchet clicks.
def reel(x):
    for i in range(18): struck(x, i * .022, [(3100, .4, .003), (1500, .3, .004)], loud=.6 + .4 * random.random(), click=.9)
make("fish_reel.wav", 1504, .45, .35, reel)
# A fish thrashing at the surface.
def splash(x):
    noise(x, 0, .6, lambda u: 1600 - 600 * u, .9, lambda u: min(1, u / .02) * (1 - u) ** 1.8, 1.2)
    for _ in range(16): struck(x, random.uniform(0, .4), [(random.uniform(600, 1400), .3, .008)], loud=random.uniform(.2, .5), click=.5)
make("fish_splash.wav", 1505, .7, .52, splash)
# The line snapping: a sharp twang.
def snap(x):
    s = 0
    for i in range(int(.5 * RATE)):
        t = i / RATE; f = 880 - 300 * t; s += 2 * math.pi * f / RATE; x[i] += .7 * math.sin(s) * math.exp(-t / .09) * min(1, t / .0004)
    noise(x, 0, .05, lambda u: 4000, 1.0, lambda u: math.exp(-u * 9), 1.0)
make("fish_snap.wav", 1506, .5, .5, snap)
# A catch: a splash and a rising run of soft bell notes.
def catch(x):
    noise(x, 0, .3, lambda u: 1400, 1.0, lambda u: math.exp(-u * 6), .6)
    for k, f in enumerate([784.0, 987.8, 1174.7, 1568.0]): struck(x, .08 + k * .09, [(f, 1, .18), (f * 2, .25, .06), (f * 3, .1, .03)], loud=.55, click=.15)
make("fish_catch.wav", 1507, 1.3, .52, catch)
# The strike: the rod whipping up.
make("fish_strike.wav", 1508, .25, .40, lambda x: noise(x, 0, .22, lambda u: 900 + 2200 * u, 1.2, lambda u: math.sin(math.pi * u) ** 1.5))

# ---------- Skate park ----------
# The tail popping on concrete: a sharp clack of maple.
make("skate_pop.wav", 1601, .3, .62, lambda x: (struck(x, 0, [(880, 1, .015), (1760, .5, .008), (300, .5, .02)], click=2.4, soft=.0003), noise(x, 0, .05, lambda u: 3000, 1.0, lambda u: math.exp(-u * 9), .5)))
# Four wheels landing together: a heavier double clack.
def land(x):
    for at, k in ((0, 1), (.018, .8)): struck(x, at, [(620, 1, .02), (140, .8, .04), (1250, .4, .01)], loud=k, click=2.0, soft=.0004)
    noise(x, 0, .2, lambda u: 1200, 1.0, lambda u: math.exp(-u * 6), .4)
make("skate_land.wav", 1602, .35, .64, land)
# Trucks sliding along steel: a gritty ring.
def grind(x):
    noise(x, 0, .9, lambda u: 2600 + 300 * math.sin(u * 30), .25, hump(.04, .2), 1.0)
    tone(x, 0, .9, lambda u: 1320 + 40 * math.sin(u * 50), hump(.05, .25), .12, ((1, 1), (2.7, .5)))
make("skate_grind.wav", 1603, .95, .45, grind)
# The board spinning under the feet: a quick whirr.
make("skate_flip.wav", 1604, .25, .32, lambda x: noise(x, 0, .24, lambda u: 1100 + 800 * math.sin(u * 40), 1.4, hump(.2, .4)))
# A fall: a thud and a scrape of grip tape.
def bail(x):
    struck(x, 0, [(70, 1, .08), (130, .5, .04)], click=1.4, soft=.003)
    noise(x, .03, .55, lambda u: 1900 - 900 * u, .9, lambda u: min(1, u / .05) * (1 - u) ** 1.4, 1.0)
    struck(x, .12, [(700, .6, .02), (1500, .3, .01)], loud=.6, click=1.2)
make("skate_bail.wav", 1605, .7, .58, bail)
# Rolling on smooth concrete: a low rumble with a little grit.
make("skate_roll.wav", 1606, 1.0, .30, lambda x: (noise(x, 0, 1.0, lambda u: 160, .9, hump(.15, .3), 1.0), noise(x, 0, 1.0, lambda u: 1600, 1.4, hump(.15, .3), .15)))
# Pumping in the bottom of the ramp: a soft whoosh of air.
make("skate_pump.wav", 1607, .3, .30, lambda x: noise(x, 0, .28, lambda u: 500 + 700 * math.sin(math.pi * u), 1.5, lambda u: math.sin(math.pi * u) ** 2))
