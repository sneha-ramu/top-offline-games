"""Makes the sounds of the party games for one phone: finger football, thumb war, hand slap, quick draw,
maths tug and hot potato.

Built like make_sport3_audio.py: struck models (a few fading tones and a click) and shaped noise.
Every sound starts from its own seed, so adding one never changes the others.
44.1 kHz mono 16-bit, at most 2 s, peak at most .7.
Run: python3 tools/audio/make_party_audio.py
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

# ---------- Finger football ----------
# A fingernail flicking a plastic cap: a dry tick and a small hollow knock.
make("footy_flick.wav", 801, .22, .55, lambda x: (struck(x, 0, [(2600, .5, .006), (1450, .8, .012), (620, .5, .02)], click=1.6, soft=.0004), noise(x, 0, .05, lambda u: 3800, 1.2, lambda u: math.exp(-u * 6), .25)))
# Cap against cap: a bright plastic clack.
make("footy_clack.wav", 802, .2, .55, lambda x: struck(x, 0, [(2150, 1, .010), (3420, .6, .006), (1180, .45, .014)], click=1.2, soft=.0003))
# The little ball struck: a hollow tock, rounder and lower than a cap.
make("footy_ball.wav", 803, .25, .6, lambda x: (struck(x, 0, [(880, 1, .022), (1320, .5, .012), (440, .35, .03)], click=1.0, soft=.0005), noise(x, 0, .03, lambda u: 2500, 1.4, lambda u: 1 - u, .2)))

# ---------- Thumb war ----------
# A thumb pressed down on a knuckle: a soft, fleshy thump.
make("thumb_slam.wav", 811, .3, .6, lambda x: (noise(x, 0, .12, lambda u: 380 - 200 * u, 1.1, lambda u: min(1, u / .04) * (1 - u) ** 2, 1.2), struck(x, 0, [(120, .8, .04), (210, .4, .025)], click=.3, soft=.002)))
# A thumb ducking away: a quick small swish.
make("thumb_whoosh.wav", 812, .26, .4, lambda x: noise(x, 0, .24, lambda u: 700 + 2000 * math.sin(math.pi * u), 1.5, lambda u: math.sin(math.pi * u) ** 2))
# The ring bell: a bright struck bell with a long ring.
make("thumb_bell.wav", 813, 1.6, .55, lambda x: struck(x, 0, [(1318, 1, .35), (2637, .45, .18), (3520, .3, .09), (1975, .35, .25), (659, .25, .4)], click=.8, soft=.0006))
# The count, knocked on the wooden ring post.
make("thumb_count.wav", 814, .3, .6, lambda x: struck(x, 0, [(620, 1, .03), (1240, .4, .015), (310, .5, .04)], click=1.0, soft=.0006))
# Wriggling free: a rubbery squeak.
make("thumb_squeak.wav", 815, .3, .35, lambda x: tone(x, 0, .28, lambda u: 820 + 600 * u + 60 * math.sin(u * 60), hump(.08, .3), 1, ((1, 1), (2, .35), (3, .15))))

# ---------- Hand slap ----------
# Palm on the back of a hand: a crisp crack of skin and a short low body.
def slap(x):
    noise(x, 0, .09, lambda u: 2600 - 1200 * u, .7, lambda u: min(1, u / .01) * math.exp(-u * 5), 1.4)
    noise(x, 0, .05, lambda u: 900, 1.2, lambda u: math.exp(-u * 4), .6)
    struck(x, 0, [(160, .5, .03)], click=2.2, soft=.0004)
make("slap_hit.wav", 821, .3, .68, slap)
# Hands snatched away: a fast swish.
make("slap_whoosh.wav", 822, .28, .45, lambda x: noise(x, 0, .26, lambda u: 500 + 2600 * u, 1.6, lambda u: math.sin(math.pi * u ** .6) ** 2))
# A feint: a twitch of sleeves.
make("slap_twitch.wav", 823, .16, .3, lambda x: noise(x, 0, .14, lambda u: 1800, 2.2, lambda u: math.sin(math.pi * u) * (.6 + .4 * random.random())))

# ---------- Quick draw ----------
# The noon bell in the church tower: a deep bell with its out of tune partials.
def bell(x):
    f = 262
    struck(x, 0, [(f * .5, .5, .9), (f, 1, .7), (f * 1.19, .6, .45), (f * 1.5, .45, .35), (f * 2, .55, .3), (f * 2.51, .3, .2), (f * 3.01, .2, .14)], click=.6, soft=.002)
make("noon_bell.wav", 831, 2.0, .62, bell)
# A cap gun: a sharp pop with a little ring, friendly rather than fierce.
make("noon_pop.wav", 832, .45, .68, lambda x: (struck(x, 0, [(1900, .3, .02), (900, .4, .03)], click=3.0, soft=.0003), noise(x, 0, .25, lambda u: 1800 - 1400 * u, .9, lambda u: math.exp(-u * 9), 1.3), noise(x, .01, .4, lambda u: 300, 1.0, lambda u: math.exp(-u * 4), .5)))
# Drawn too soon: the hammer clicks on nothing.
make("noon_click.wav", 833, .2, .5, lambda x: (struck(x, 0, [(3200, .6, .004), (5100, .4, .003)], click=1.4, soft=.0002), struck(x, .045, [(2700, .4, .004)], loud=.6, click=.9, soft=.0002)))
# A gust of hot wind down the street.
make("noon_wind.wav", 834, 2.0, .35, lambda x: noise(x, 0, 2.0, lambda u: 350 + 450 * math.sin(math.pi * u) + 120 * math.sin(u * 17), 2.4, lambda u: math.sin(math.pi * u) ** 1.5 * (.8 + .2 * math.sin(u * 23))))
# Spurs: a few small jingles.
def spur(x):
    for k in range(4): struck(x, k * .07 + random.uniform(0, .02), [(random.uniform(3800, 5200), .5, .03), (random.uniform(2400, 3000), .3, .04)], loud=.8 - k * .15, click=.4, soft=.0003)
make("noon_spur.wav", 835, .5, .4, spur)
# A crow on the roof: two rough caws.
def caw(x):
    for k, at in enumerate((0, .32)):
        tone(x, at, .24, lambda u: 760 - 240 * u + 40 * math.sin(u * 90), hump(.05, .4), .9 - k * .2, ((1, 1), (2, .8), (3, .6), (4, .4), (5, .25)))
        noise(x, at, .24, lambda u: 1400, 1.3, hump(.05, .4), .5)
make("noon_caw.wav", 836, .7, .4, caw)
# The saloon doors swinging: a dry wooden creak.
def creak(x):
    s = 0; n = int(.6 * RATE); ph = 0.0
    for i in range(n):
        u = i / n; ph += 2 * math.pi * (170 + 110 * u) / RATE; grab = 1 if math.sin(ph) > .6 else .15
        x[i] += grab * math.sin(ph * 3) * math.sin(math.pi * u) * (.7 + .3 * random.random())
make("noon_creak.wav", 837, .65, .3, creak)

# ---------- Maths tug ----------
# Right answer: two bright wooden notes going up.
make("mathtug_right.wav", 841, .5, .55, lambda x: (struck(x, 0, [(784, 1, .09), (1568, .3, .04), (2352, .12, .02)], click=.4), struck(x, .09, [(1047, 1, .12), (2094, .3, .05), (3141, .1, .02)], click=.4)))
# Wrong answer: a soft low bonk that sags.
make("mathtug_wrong.wav", 842, .4, .45, lambda x: (tone(x, 0, .3, lambda u: 220 - 60 * u, lambda u: min(1, u / .02) * math.exp(-u * 4), 1, ((1, 1), (2, .25))), struck(x, 0, [(180, .4, .05)], click=.3)))
# Chalk on the board: a tap and a short scratch.
make("mathtug_chalk.wav", 843, .25, .35, lambda x: (struck(x, 0, [(2400, .3, .004)], click=1.0, soft=.0003), noise(x, .01, .18, lambda u: 4200 + 1200 * u, 1.8, lambda u: (1 - u) * (.5 + .5 * random.random()), .8)))

# ---------- Hot potato ----------
# The fuse fizzing: hiss with crackles, made to repeat.
def fizz(x):
    noise(x, 0, 1.0, lambda u: 5200, 1.6, lambda u: .55 + .1 * math.sin(u * 40), .7)
    for _ in range(70): struck(x, random.uniform(0, .97), [(random.uniform(2500, 6000), .2, .0015)], loud=random.uniform(.2, .8), click=1.4, soft=.0001)
make("potato_fizz.wav", 851, 1.0, .32, fizz)
# The bomb thrown: an airy swish.
make("potato_toss.wav", 852, .32, .4, lambda x: noise(x, 0, .3, lambda u: 600 + 1800 * math.sin(math.pi * u), 1.3, lambda u: math.sin(math.pi * u) ** 2))
# Caught: a soft pat on two hands.
make("potato_catch.wav", 853, .22, .5, lambda x: (noise(x, 0, .08, lambda u: 700, 1.0, lambda u: min(1, u / .05) * (1 - u) ** 2, 1.0), struck(x, 0, [(150, .6, .03), (320, .3, .02)], click=.6, soft=.001)))
# It goes off: a party popper and a flutter of paper.
def popper(x):
    struck(x, 0, [(700, .4, .03), (1400, .3, .015)], click=3.0, soft=.0003)
    noise(x, 0, .3, lambda u: 1500 - 900 * u, .8, lambda u: math.exp(-u * 8), 1.6)
    noise(x, .02, .5, lambda u: 160, 1.0, lambda u: math.exp(-u * 5), 1.0)
    for _ in range(140): t = .05 + random.random() ** 1.6 * 1.3; struck(x, t, [(random.uniform(3000, 7000), .2, .002)], loud=random.uniform(.05, .3) * (1.4 - t), click=.9, soft=.0002)
make("potato_pop.wav", 854, 1.6, .66, popper)
# A clock tick, light and wooden.
make("potato_tick.wav", 855, .12, .4, lambda x: struck(x, 0, [(2900, .6, .006), (1500, .5, .008)], click=1.0, soft=.0002))
