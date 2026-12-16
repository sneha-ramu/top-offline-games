"""Makes the sounds of the second sports family: basketball, mini golf, bowling, archery and field goal.

Built the same way as make_sport_audio.py: struck-wood and struck-metal models (a few fading tones and a click)
and shaped noise. Every sound starts from its own seed, so adding one never changes the others.
Run: python3 tools/audio/make_sport2_audio.py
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

def make(name, seed, sec, level, build):
    random.seed(seed); x = blank(sec); build(x); save(name, x, level)

# ---------- Basketball ----------
# The ball on hardwood: a deep thump of the floor and the ball's own hollow ring.
make("hoop_bounce.wav", 101, .40, .66, lambda x: (struck(x, 0, [(118, 1, .040), (236, .45, .022), (720, .35, .030), (1310, .12, .012)], click=1.2, soft=.0018), noise(x, 0, .05, lambda u: 900, 1.0, lambda u: math.exp(-u * 6), .3)))
# The steel rim: a bright clang with a long, slightly beating ring.
make("hoop_rim.wav", 102, 1.0, .55, lambda x: struck(x, 0, [(410, .8, .16), (417, .5, .18), (1135, .9, .10), (2190, .6, .06), (3420, .35, .035), (5100, .15, .02)], click=.9))
# The board: a firm thud with a short shiver of the frame.
make("hoop_board.wav", 103, .45, .62, lambda x: (struck(x, 0, [(84, 1, .05), (176, .55, .03), (640, .25, .018), (1460, .15, .010)], click=1.4, soft=.002), noise(x, .005, .12, lambda u: 2400 - 1200 * u, 1.2, lambda u: math.exp(-u * 5), .25)))
# Nylon net: a soft rising-and-falling swish, no tone.
make("hoop_swish.wav", 104, .55, .45, lambda x: (noise(x, 0, .5, lambda u: 3600 - 2000 * u, 1.1, lambda u: min(1, u / .08) * (1 - u) ** 2.4), noise(x, .04, .32, lambda u: 6200, 1.4, lambda u: min(1, u / .1) * (1 - u) ** 3, .5)))
def fire(x):
    noise(x, 0, .9, lambda u: 260 + 700 * u, 1.3, lambda u: min(1, u / .25) * (1 - u) ** 1.5)
    for _ in range(46):
        s = random.uniform(.05, .8); struck(x, s, [(random.uniform(1800, 4200), .25, .004)], loud=random.uniform(.2, .6), click=.8)
make("hoop_fire.wav", 105, .95, .40, fire)

# ---------- Mini golf ----------
# A putter on the ball: a small, clean tick of steel on a hard ball.
make("golf_putt.wav", 201, .30, .55, lambda x: struck(x, 0, [(1650, 1, .016), (3900, .5, .008), (820, .35, .010)], click=1.1, soft=.0006))
# The ball drops and rattles in the plastic cup.
def cup(x):
    for at, k, hz in [(0, 1, 980), (.07, .6, 1120), (.12, .45, 1040), (.165, .30, 1180), (.20, .2, 1010), (.23, .14, 1150)]: struck(x, at, [(hz, 1, .025), (hz * 2.7, .5, .012), (380, .6, .03)], loud=k, click=.6)
make("golf_cup.wav", 202, .7, .60, cup)
# Off a wooden border.
make("golf_wall.wav", 203, .26, .55, lambda x: struck(x, 0, [(520, 1, .020), (1180, .55, .011), (2300, .25, .006), (240, .4, .025)], click=1.0))
# Into the water: a plop and a little spray.
def splash(x):
    n = len(x)
    for i in range(int(.16 * RATE)):
        t = i / RATE; f = 520 + 1400 * t / .16; x[i] += math.sin(2 * math.pi * (520 * t + 700 * t * t / .16)) * math.exp(-t / .05) * .8
    noise(x, .01, .55, lambda u: 2500 - 1200 * u, 1.0, lambda u: min(1, u / .05) * (1 - u) ** 2, .9)
    for _ in range(30): struck(x, random.uniform(.05, .45), [(random.uniform(1500, 3500), .2, .006)], loud=random.uniform(.1, .4), click=.3)
make("golf_splash.wav", 204, .65, .55, splash)

# ---------- Bowling ----------
# The ball rolling down the lane: a low rumble that slowly grows, as long as a throw.
def roll(x):
    n = len(x); low = 0.0; low2 = 0.0
    for i in range(n):
        u = i / n; low += .010 * (random.uniform(-1, 1) - low); low2 += .002 * (random.uniform(-1, 1) - low2)
        x[i] += (low * 6 + low2 * 14 + .25 * math.sin(2 * math.pi * 52 * i / RATE) * (.6 + .4 * math.sin(2 * math.pi * 7.3 * i / RATE))) * min(1, u / .08) * (1 - .4 * u) * min(1, (1 - u) / .05)
make("bowl_roll.wav", 301, 2.0, .50, roll)
# Pins: many hollow maple knocks in a few hundredths of a second, then a few late ones.
def crash(x):
    struck(x, 0, [(95, 1, .05), (190, .5, .03)], loud=1.2, click=1.5, soft=.002)
    for _ in range(26):
        s = random.uniform(0, .25) ** 1.4 + random.uniform(0, .01); hz = random.uniform(700, 1500)
        struck(x, s, [(hz, 1, .028), (hz * 2.35, .55, .014), (hz * 3.9, .25, .007)], loud=random.uniform(.3, 1), click=.7)
    for _ in range(8):
        s = random.uniform(.35, .9); hz = random.uniform(600, 1300); struck(x, s, [(hz, 1, .02), (hz * 2.3, .4, .01)], loud=random.uniform(.1, .35), click=.5)
make("bowl_strike.wav", 302, 1.2, .66, crash)
make("bowl_pin.wav", 303, .35, .55, lambda x: struck(x, 0, [(980, 1, .03), (2290, .55, .015), (3870, .25, .008), (420, .3, .02)], click=.8))

# ---------- Archery ----------
# The string drawn: a dry creak of wood and the string stretching.
def draw(x):
    noise(x, 0, .55, lambda u: 700 + 500 * u, 2.0, hump(.3, .3), .5)
    for i in range(12): struck(x, .04 + i * .042 + random.uniform(0, .01), [(random.uniform(300, 520), .5, .008)], loud=random.uniform(.2, .45), click=.6)
make("arrow_draw.wav", 401, .6, .30, draw)
# Release: a low twang of the string and the air of the arrow.
make("arrow_release.wav", 402, .55, .55, lambda x: (struck(x, 0, [(118, 1, .07), (236, .55, .04), (355, .3, .025)], click=1.0, soft=.001), noise(x, .01, .3, lambda u: 2000 + 1200 * u, 1.0, lambda u: (1 - u) ** 2, .35)))
# Into the boss: a thick, dull thock with a short quiver of the shaft.
def thock(x):
    struck(x, 0, [(150, 1, .035), (310, .6, .018), (900, .2, .008)], click=1.6, soft=.0015)
    for i in range(int(.3 * RATE)):
        t = i / RATE; x[i] += .18 * math.sin(2 * math.pi * 48 * t) * math.sin(2 * math.pi * 410 * t) * math.exp(-t / .08) * min(1, t / .01)
make("arrow_hit.wav", 403, .40, .62, thock)

# ---------- Field goal ----------
# A boot on a leather oval ball: deeper and harder than a round one.
make("football_kick.wav", 501, .36, .70, lambda x: (struck(x, 0, [(74, 1, .05), (140, .65, .03), (290, .3, .014), (620, .12, .006)], click=1.3, soft=.0012), noise(x, 0, .06, lambda u: 1200, 1.0, lambda u: math.exp(-u * 8), .3)))
