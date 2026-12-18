"""Makes the sounds of the fifth sports family: tennis, golf, curling, track and field, arm wrestling and the hockey shoot-out.

Built the same way as make_sport4_audio.py: struck models (a few fading tones and a click) and shaped noise.
Every sound starts from its own seed, so adding one never changes the others.
44.1 kHz mono 16-bit, at most 2 s, peak at most .7.
Run: python3 tools/audio/make_sport5_audio.py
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
    s = int(at * RATE)
    for hz, amp, fade in tones:
        ph = random.random() * 6.28; w = 2 * math.pi * hz / RATE
        for i in range(min(len(x) - s, int(fade * 7 * RATE))):
            t = i / RATE; x[s + i] += loud * amp * math.sin(ph + w * i) * math.exp(-t / fade) * min(1, t / soft)
    low = 0.0
    for i in range(min(len(x) - s, int(.012 * RATE))):
        t = i / RATE; low += .45 * (random.uniform(-1, 1) - low); x[s + i] += loud * click * low * math.exp(-t / .0026)

def noise(x, at, sec, hz, width, shape, loud=1.0):
    s = int(at * RATE); n = min(len(x) - s, int(sec * RATE)); low = band = 0.0
    for i in range(n):
        u = i / n; f = 2 * math.sin(math.pi * min(hz(u), 7000) / RATE); low += f * band; high = random.uniform(-1, 1) - low - width * band; band += f * high
        x[s + i] += band * shape(u) * loud

def hump(a, b): return lambda u: min(1, u / a) * min(1, (1 - u) / b)

def make(name, seed, sec, level, build):
    random.seed(seed); x = blank(sec); build(x); save(name, x, level)

# ---------- Tennis ----------
# Strings meeting the ball: a bright hollow pock.
make("tennis_hit.wav", 1501, .35, .60, lambda x: (struck(x, 0, [(520, 1, .018), (1180, .5, .010), (260, .45, .03)], click=1.8, soft=.0004), noise(x, 0, .08, lambda u: 2600, 1.0, lambda u: math.exp(-u * 9), .5)))
# A serve: the racket's swish, then a hard pock.
def serve(x):
    noise(x, 0, .14, lambda u: 700 + 2200 * u, 1.3, lambda u: math.sin(math.pi * u) ** 2, .7)
    struck(x, .12, [(560, 1, .02), (1260, .55, .012), (280, .5, .03)], loud=1.2, click=2.2, soft=.0004)
make("tennis_serve.wav", 1502, .45, .66, serve)
# The ball on the court: a soft dull bounce.
make("tennis_bounce.wav", 1503, .25, .45, lambda x: (struck(x, 0, [(300, 1, .016), (150, .6, .02)], click=1.0, soft=.0008), noise(x, 0, .05, lambda u: 1200, 1.1, lambda u: math.exp(-u * 9), .4)))
# Into the net: a soft shake of cord.
make("tennis_net.wav", 1504, .5, .45, lambda x: (noise(x, 0, .45, lambda u: 900 - 400 * u, .7, lambda u: math.exp(-u * 5), 1.0), struck(x, 0, [(180, .5, .04)], click=.6, soft=.002)))

# ---------- Golf ----------
# A driver: a swish through the air and a crisp hollow click off the face.
def drive(x):
    noise(x, 0, .22, lambda u: 500 + 2600 * u, 1.3, lambda u: math.sin(math.pi * u) ** 2, .8)
    struck(x, .2, [(2100, .8, .012), (4300, .5, .006), (980, .5, .02)], loud=1.2, click=2.0, soft=.0003)
make("golf_drive.wav", 1601, .55, .62, drive)
# An iron: a swish, a sharp click and a little turf.
def iron(x):
    noise(x, 0, .2, lambda u: 600 + 2000 * u, 1.3, lambda u: math.sin(math.pi * u) ** 2, .6)
    struck(x, .18, [(1600, .9, .01), (3400, .4, .006), (700, .5, .02)], loud=1.1, click=1.8, soft=.0003)
    noise(x, .19, .18, lambda u: 1800 - 900 * u, .9, lambda u: math.exp(-u * 6), .7)
make("golf_iron.wav", 1602, .5, .60, iron)
# The ball coming down on grass: a soft thud.
make("golf_land.wav", 1603, .3, .45, lambda x: (struck(x, 0, [(120, 1, .03), (240, .3, .015)], click=.8, soft=.002), noise(x, 0, .1, lambda u: 900, 1.1, lambda u: math.exp(-u * 8), .3)))

# ---------- Curling ----------
# A stone gliding on pebbled ice: a long low rumble that wavers.
def slide(x):
    noise(x, 0, 1.9, lambda u: 160 + 40 * math.sin(u * 30), .5, lambda u: min(1, u / .08) * (1 - u) ** .6, 1.0)
    noise(x, 0, 1.9, lambda u: 2200, 1.4, lambda u: min(1, u / .08) * (1 - u) * .25, .4)
make("curl_slide.wav", 1701, 1.9, .45, slide)
# Granite on granite: a deep hard clack that rings a little.
make("curl_clack.wav", 1702, .6, .66, lambda x: (struck(x, 0, [(820, 1, .03), (1650, .5, .015), (410, .7, .06), (2700, .2, .008)], loud=1.2, click=2.0, soft=.0003)))
# A broom on the ice: quick brushing strokes.
def sweep(x):
    for k in range(4):
        noise(x, k * .11, .1, lambda u: 3200 + 800 * u, 1.2, lambda u: math.sin(math.pi * u) ** 1.5, random.uniform(.7, 1.0))
make("curl_sweep.wav", 1703, .48, .40, sweep)
# Letting the stone go: a soft scrape of the handle and a push.
make("curl_release.wav", 1704, .4, .40, lambda x: (noise(x, 0, .35, lambda u: 500 + 300 * u, .9, hump(.1, .6), 1.0), struck(x, 0, [(260, .4, .03)], click=.5, soft=.002)))

# ---------- Track and field ----------
# The start: two wooden clappers struck hard (no gun).
make("track_clap.wav", 1801, .5, .66, lambda x: (struck(x, 0, [(980, 1, .02), (1900, .5, .01), (450, .6, .03)], loud=1.3, click=2.6, soft=.0002), noise(x, 0, .3, lambda u: 1600, 1.0, lambda u: math.exp(-u * 10), .5)))
# A spiked shoe on the track: a short dry tap.
make("track_step.wav", 1802, .12, .40, lambda x: (noise(x, 0, .06, lambda u: 2400, 1.0, lambda u: math.exp(-u * 10), 1.0), struck(x, 0, [(170, .6, .01)], click=.9, soft=.0005)))
# Clipping a hurdle: a wooden knock and a clatter.
def hurdle(x):
    struck(x, 0, [(420, 1, .03), (900, .5, .015)], loud=1.1, click=1.5, soft=.0004)
    for k in range(3): struck(x, .08 + k * .07, [(random.uniform(300, 600), .5, .02)], loud=.5 / (k + 1), click=.6)
make("track_hurdle.wav", 1803, .5, .55, hurdle)
# A javelin leaving the hand: a rising whoosh.
make("javelin_throw.wav", 1804, .7, .45, lambda x: noise(x, 0, .68, lambda u: 500 + 2500 * u, 1.2, lambda u: min(1, u / .15) * (1 - u) ** 1.2))
# The javelin sticking in the turf: a dull thunk with a quiver.
def stick(x):
    struck(x, 0, [(140, 1, .05), (280, .4, .02)], loud=1.1, click=1.4, soft=.001)
    struck(x, .01, [(36, .5, .15)], loud=.6, click=0)
make("javelin_land.wav", 1805, .5, .55, stick)

# ---------- Arm wrestling ----------
# Knuckles slammed onto the table: a heavy wooden thump.
make("wrestle_slam.wav", 1901, .6, .66, lambda x: (struck(x, 0, [(90, 1, .08), (180, .6, .04), (420, .3, .02)], loud=1.3, click=2.0, soft=.001), noise(x, 0, .2, lambda u: 700, 1.0, lambda u: math.exp(-u * 7), .6)))
# Grips locking: a squeeze of skin and a creak of the table.
make("wrestle_grip.wav", 1902, .35, .45, lambda x: (noise(x, 0, .3, lambda u: 1100 + 600 * u, 1.0, hump(.1, .5), 1.0), struck(x, .05, [(230, .5, .05), (350, .3, .03)], click=.4, soft=.003)))
# A strong push: the table groans.
make("wrestle_strain.wav", 1903, .7, .45, lambda x: (noise(x, 0, .65, lambda u: 260 + 120 * math.sin(u * 18), .35, hump(.2, .4), 1.0), struck(x, .1, [(140, .3, .2)], click=0, soft=.05)))

# ---------- Hockey ----------
# A stick slapping the puck: a sharp wooden crack.
make("hockey_shot.wav", 2001, .4, .66, lambda x: (struck(x, 0, [(700, 1, .02), (1500, .6, .01), (330, .6, .03)], loud=1.3, click=2.6, soft=.0002), noise(x, 0, .1, lambda u: 3000, 1.0, lambda u: math.exp(-u * 9), .6)))
# Skates carving: a crisp icy scrape.
make("hockey_skate.wav", 2002, .4, .38, lambda x: noise(x, 0, .38, lambda u: 4200 - 1200 * u, 1.3, lambda u: min(1, u / .1) * (1 - u) ** 1.5))
# The puck into the boards: a hollow thump.
make("hockey_board.wav", 2003, .45, .55, lambda x: (struck(x, 0, [(110, 1, .06), (230, .5, .03), (480, .2, .015)], loud=1.1, click=1.4, soft=.001), noise(x, 0, .25, lambda u: 500, .9, lambda u: math.exp(-u * 6), .5)))
# A pad save: a deep padded thud.
make("hockey_pad.wav", 2004, .35, .55, lambda x: (struck(x, 0, [(95, 1, .04), (190, .4, .02)], click=1.0, soft=.0015), noise(x, 0, .1, lambda u: 700, 1.1, lambda u: math.exp(-u * 8), .6)))
