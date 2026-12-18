"""Makes the sounds of the fourth arcade set: Mole Bop, Block Drop, Sky Hopper, Swing Hero, Paper Plane and Snowball Fight.

Built the same way as make_sport4_audio.py: struck models (a few fading tones and a click), shaped noise and gliding tones.
Every sound starts from its own seed, so adding one never changes the others.
44.1 kHz mono 16-bit, at most 2 s, peak at most .7.
Run: python3 tools/audio/make_fam4_audio.py
"""
import array, math, pathlib, random, sys, wave

OUT = pathlib.Path(__file__).resolve().parents[2] / "composeApp/src/commonMain/composeResources/files/audio"
RATE = 44100
ONLY = sys.argv[1:]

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
def fall(k): return lambda u: math.exp(-u * k) * min(1, u * 60)

def make(name, seed, sec, level, build):
    if ONLY and not any(name.startswith(o) for o in ONLY): return
    random.seed(seed); x = blank(sec); build(x); save(name, x, level)

# ---------- Mole Bop ----------
# A mole popping out of soft earth: a muffled pop and a little crumble of soil.
def mole_up(x):
    struck(x, 0, [(150, 1, .03), (300, .35, .015)], click=.8, soft=.002)
    noise(x, .005, .16, lambda u: 900 - 500 * u, 1.2, lambda u: math.exp(-u * 5), .55)
    for k in range(4): struck(x, .03 + k * .025, [(random.uniform(500, 900), .12, .01)], loud=.4, click=.25)
make("mole_up.wav", 4101, .3, .42, mole_up)
# The squeaky toy mallet landing: a soft thump and a springy boing that wobbles down.
def mole_bop(x):
    struck(x, 0, [(120, 1, .04), (240, .4, .02)], click=1.0, soft=.001)
    tone(x, .01, .42, lambda u: 330 + 260 * math.exp(-u * 5) + 22 * math.sin(u * 70) * (1 - u), fall(5.5), .8, ((1, 1), (2, .35), (3, .12)))
    tone(x, 0, .05, lambda u: 1400 - 600 * u, fall(6), .25, ((1, 1),))
make("mole_bop.wav", 4102, .5, .6, mole_bop)
# The hard hat knocked off: a hollow plastic clonk.
def mole_clonk(x):
    struck(x, 0, [(620, 1, .05), (1310, .55, .03), (2240, .3, .015), (410, .4, .04)], click=1.2, soft=.0005)
    struck(x, .16, [(700, .4, .03), (1500, .2, .02)], loud=.5, click=.5, soft=.0005)
make("mole_clonk.wav", 4103, .45, .55, mole_clonk)
# A golden mole: a bright run of little bells.
def mole_gold(x):
    for k, hz in enumerate((1318, 1661, 1976, 2637)):
        struck(x, k * .055, [(hz, 1, .22), (hz * 2.76, .25, .06), (hz * .5, .15, .2)], loud=.8, click=.15, soft=.0004)
make("mole_gold.wav", 4104, .9, .5, mole_gold)
# The bunny, surprised: a short soft squeak that rises and falls.
def mole_bunny(x):
    tone(x, 0, .22, lambda u: 900 + 700 * math.sin(math.pi * u), hump(.15, .35), 1, ((1, 1), (2, .25)))
    noise(x, 0, .2, lambda u: 2200, 1.4, hump(.2, .4), .12)
make("mole_bunny.wav", 4105, .3, .45, mole_bunny)
# The mallet on bare grass: a soft cushioned thump.
def mole_whiff(x):
    struck(x, 0, [(90, 1, .04), (170, .4, .02)], click=.6, soft=.002)
    noise(x, 0, .1, lambda u: 700, 1.1, lambda u: math.exp(-u * 7), .5)
make("mole_whiff.wav", 4106, .22, .38, mole_whiff)
# A mole getting away with a carrot: a cheeky slide down.
make("mole_away.wav", 4107, .4, .34, lambda x: tone(x, 0, .34, lambda u: 820 - 480 * u, hump(.1, .3), 1, ((1, 1), (2, .2), (3, .08))))

# ---------- Block Drop ----------
# A gem sliding one step: a tiny glassy tick.
make("drop_move.wav", 4201, .08, .28, lambda x: struck(x, 0, [(2600, 1, .012), (4100, .4, .006)], click=.3, soft=.0003))
# A gem turning: a light double glass click.
def drop_turn(x):
    struck(x, 0, [(1900, 1, .018), (3300, .5, .01)], click=.4, soft=.0003)
    struck(x, .035, [(2300, .6, .014)], loud=.6, click=.2, soft=.0003)
make("drop_turn.wav", 4202, .14, .32, drop_turn)
# A piece setting down: a soft glass clink on glass with a small low knock.
def drop_lock(x):
    struck(x, 0, [(1250, .8, .05), (2790, .4, .025), (190, .6, .03)], click=.8, soft=.0004)
make("drop_lock.wav", 4203, .3, .45, drop_lock)
# A piece thrown straight down: a quick swish into a firm knock.
def drop_slam(x):
    noise(x, 0, .09, lambda u: 1200 + 2400 * u, 1.3, lambda u: u * u, .5)
    struck(x, .08, [(150, 1, .06), (980, .5, .04), (2100, .3, .02)], loud=1.1, click=1.2, soft=.0005)
make("drop_slam.wav", 4204, .4, .6, drop_slam)
# A row shattering: a bright cascade of small glass bells and fine sparkle.
def drop_clear(x):
    for k, hz in enumerate((1568, 1976, 2349, 2637, 3136)):
        struck(x, k * .03, [(hz, 1, .16), (hz * 2.3, .3, .05)], loud=.7, click=.25, soft=.0003)
    noise(x, 0, .45, lambda u: 5200, 1.6, lambda u: math.exp(-u * 4) * min(1, u * 30), .25)
make("drop_clear.wav", 4205, .75, .5, drop_clear)
# Four rows at once: a fuller chord of bells that rings on.
def drop_big(x):
    for k, hz in enumerate((1046, 1318, 1568, 2093, 2637, 3136)):
        struck(x, k * .045, [(hz, 1, .35), (hz * 2.0, .25, .1), (hz * .5, .2, .3)], loud=.6, click=.2, soft=.0004)
    noise(x, 0, .8, lambda u: 6000, 1.8, lambda u: math.exp(-u * 3) * min(1, u * 20), .22)
make("drop_big.wav", 4206, 1.4, .55, drop_big)
# A piece put aside: a soft airy swoosh.
make("drop_hold.wav", 4207, .25, .3, lambda x: noise(x, 0, .22, lambda u: 800 + 1800 * u, 1.5, lambda u: math.sin(math.pi * u) ** 2))
# The lake washing the well: a long soft splash.
def drop_wash(x):
    noise(x, 0, 1.2, lambda u: 900 - 500 * u, 1.0, lambda u: min(1, u * 8) * math.exp(-u * 2.5), 1)
    for k in range(10): struck(x, .05 + k * .06 + random.random() * .03, [(random.uniform(700, 1500), .2, .02)], loud=.4, click=.1)
make("drop_wash.wav", 4208, 1.4, .5, drop_wash)

# ---------- Sky Hopper ----------
# A bounce on a cloud: a soft rubbery pop that rises.
def sky_hop(x):
    tone(x, 0, .16, lambda u: 260 + 520 * u, fall(4), 1, ((1, 1), (2, .3)))
    noise(x, 0, .05, lambda u: 900, 1.2, lambda u: math.exp(-u * 8), .25)
make("sky_hop.wav", 4301, .2, .42, sky_hop)
# A spring: a twangy boing that climbs high.
def sky_spring(x):
    struck(x, 0, [(180, .6, .03)], click=.8, soft=.001)
    tone(x, 0, .6, lambda u: 220 + 900 * u + 40 * math.sin(u * 90) * (1 - u), fall(3), 1, ((1, 1), (2, .4), (3, .15)))
make("sky_spring.wav", 4302, .65, .55, sky_spring)
# A dry twig snapping.
def sky_snap(x):
    struck(x, 0, [(900, .6, .01), (2100, .4, .006)], click=2.2, soft=.0002)
    struck(x, .03, [(700, .4, .01)], loud=.7, click=1.5, soft=.0002)
    noise(x, .02, .25, lambda u: 2400 - 1600 * u, 1.3, lambda u: math.exp(-u * 6), .35)
make("sky_snap.wav", 4303, .32, .5, sky_snap)
# A star: two quick bright bell notes.
def sky_star(x):
    struck(x, 0, [(1760, 1, .12), (3520, .3, .04)], loud=.8, click=.1, soft=.0003)
    struck(x, .07, [(2637, 1, .18), (5274, .25, .05)], loud=.8, click=.1, soft=.0003)
make("sky_star.wav", 4304, .55, .45, sky_star)
# A balloon lifting you: a soft rising whoosh with a little squeak of rubber.
def sky_balloon(x):
    noise(x, 0, .8, lambda u: 500 + 1400 * u, 1.5, hump(.3, .5), .8)
    tone(x, 0, .25, lambda u: 700 + 300 * u, hump(.2, .5), .25, ((1, 1), (3, .2)))
make("sky_balloon.wav", 4305, .85, .4, sky_balloon)
# The balloon letting go: a light pop.
make("sky_pop.wav", 4306, .2, .45, lambda x: (struck(x, 0, [(400, .5, .01)], click=2.5, soft=.0002), noise(x, 0, .12, lambda u: 2500, 1.2, lambda u: math.exp(-u * 10), .6)))
# Falling: a long slide down.
make("sky_fall.wav", 4307, .9, .38, lambda x: tone(x, 0, .85, lambda u: 900 * (1 - u * .7), hump(.05, .3), 1, ((1, 1), (2, .15))))
# A gust of wind lifting you back up.
make("sky_gust.wav", 4308, 1.0, .4, lambda x: noise(x, 0, .95, lambda u: 400 + 900 * math.sin(math.pi * u), 1.4, hump(.25, .5), 1))

# ---------- Swing Hero ----------
# The rope shooting out: a quick airy thwip.
make("swing_shoot.wav", 4401, .2, .4, lambda x: (noise(x, 0, .14, lambda u: 2600 - 1800 * u, 1.0, lambda u: math.exp(-u * 4) * min(1, u * 40), .9), tone(x, 0, .1, lambda u: 1300 - 700 * u, fall(5), .25)))
# The rope catching the hook: a small metal clink and a taut twang.
def swing_grab(x):
    struck(x, 0, [(1850, .7, .04), (3100, .4, .02), (720, .3, .03)], click=.6, soft=.0003)
    tone(x, .01, .25, lambda u: 160 - 20 * u, fall(6), .5, ((1, 1), (2, .5), (3, .25)))
make("swing_grab.wav", 4402, .3, .45, swing_grab)
# Letting go: a rush of air.
make("swing_whoosh.wav", 4403, .45, .36, lambda x: noise(x, 0, .42, lambda u: 500 + 1500 * math.sin(math.pi * u), 1.3, lambda u: math.sin(math.pi * u) ** 1.5))
# A speed ring: a rising shimmer.
def swing_ring(x):
    for k in range(6): struck(x, k * .04, [(880 * 2 ** (k / 5), .8, .12)], loud=.6, click=.05, soft=.0004)
    noise(x, 0, .4, lambda u: 3000 + 3000 * u, 1.6, hump(.2, .6), .2)
make("swing_ring.wav", 4404, .65, .45, swing_ring)
# Landing on a bouncy awning: a soft fabric thump and a springy rebound.
def swing_bounce(x):
    struck(x, 0, [(85, 1, .06), (170, .4, .03)], click=.8, soft=.002)
    tone(x, .02, .4, lambda u: 180 + 320 * u, fall(3.5), .55, ((1, 1), (2, .3)))
    noise(x, 0, .12, lambda u: 600, 1.1, lambda u: math.exp(-u * 6), .4)
make("swing_bounce.wav", 4405, .5, .5, swing_bounce)

# ---------- Paper Plane ----------
# Paper crumpling against something: a dry crackle of little clicks.
def plane_bump(x):
    for k in range(26):
        t = random.uniform(0, .28) * (k / 26) ** .6
        struck(x, t, [(random.uniform(1800, 4200), .08, .004)], loud=random.uniform(.4, 1), click=random.uniform(.6, 1.2), soft=.0002)
    noise(x, 0, .32, lambda u: 2500, 1.4, lambda u: math.exp(-u * 4), .5)
make("plane_bump.wav", 4501, .4, .55, plane_bump)
# The plane folded again: two crisp creases and a flick.
def plane_fold(x):
    for k, t in enumerate((0, .12)):
        noise(x, t, .07, lambda u: 3200 - 900 * u, .8, lambda u: math.sin(math.pi * u), .8)
        struck(x, t + .05, [(2400 + 400 * k, .2, .006)], click=.7, soft=.0002)
    noise(x, .24, .12, lambda u: 1200 + 3000 * u, 1.2, lambda u: math.sin(math.pi * u), .7)
make("plane_fold.wav", 4502, .4, .45, plane_fold)
# Warm air lifting you: a soft rising breath with a faint warm chord.
def plane_warm(x):
    noise(x, 0, .9, lambda u: 350 + 500 * u, 1.5, hump(.3, .4), .9)
    for hz in (392, 494, 587): tone(x, .05, .8, lambda u, h=hz: h * (1 + .03 * u), hump(.3, .5), .05)
make("plane_warm.wav", 4503, .95, .35, plane_warm)
# A paper flag passed: a little flutter.
def plane_flag(x):
    for k in range(6): noise(x, k * .03, .03, lambda u: 2200, 1.0, lambda u: math.sin(math.pi * u), .6 * (1 - k / 7))
    struck(x, .02, [(1320, .3, .06), (1980, .15, .04)], click=.1)
make("plane_flag.wav", 4504, .3, .35, plane_flag)
# A ceiling fan's push: a low whirring thrum.
def plane_fan(x):
    noise(x, 0, .7, lambda u: 260, 1.1, lambda u: hump(.15, .4)(u) * (.6 + .4 * math.sin(u * 2 * math.pi * 9)), 1)
make("plane_fan.wav", 4505, .7, .4, plane_fan)
# The cat's playful chirrup: a short rolled trill that rises then falls.
def plane_cat(x):
    tone(x, 0, .28, lambda u: 520 + 380 * math.sin(math.pi * u * .8), lambda u: hump(.1, .3)(u) * (.7 + .3 * math.sin(u * 2 * math.pi * 14)), .7, ((1, 1), (2, .35), (3, .12)))
make("plane_cat.wav", 4506, .32, .35, plane_cat)

# ---------- Snowball Fight ----------
# A snowball thrown: a short soft whoosh.
make("snow_throw.wav", 4601, .3, .35, lambda x: noise(x, 0, .28, lambda u: 700 + 900 * math.sin(math.pi * u), 1.3, lambda u: math.sin(math.pi * u) ** 1.3))
# A snowball landing in snow: a soft crunchy thud.
def snow_splat(x):
    struck(x, 0, [(110, .8, .03), (190, .3, .02)], click=.6, soft=.002)
    noise(x, 0, .2, lambda u: 1800 - 1000 * u, 1.6, lambda u: math.exp(-u * 6), .9)
    for k in range(6): struck(x, random.uniform(.0, .08), [(random.uniform(2500, 4500), .05, .003)], loud=.5, click=.7, soft=.0002)
make("snow_splat.wav", 4602, .25, .5, snow_splat)
# A hit on a snowman: a fuller thump and a sparkle.
def snow_hit(x):
    struck(x, 0, [(140, 1, .05), (260, .4, .03)], click=.9, soft=.001)
    noise(x, 0, .25, lambda u: 1400 - 600 * u, 1.4, lambda u: math.exp(-u * 5), .8)
    for k, hz in enumerate((1568, 2093, 2637)): struck(x, .04 + k * .04, [(hz, .25, .08)], loud=.6, click=.05, soft=.0004)
make("snow_hit.wav", 4603, .45, .55, snow_hit)
# A hat or head flying off: a hollow pop.
def snow_pop(x):
    tone(x, 0, .12, lambda u: 380 + 500 * u, fall(9), .9, ((1, 1), (2, .3)))
    noise(x, 0, .15, lambda u: 1500, 1.2, lambda u: math.exp(-u * 7), .5)
make("snow_pop.wav", 4604, .2, .5, snow_pop)
# A snowman toppling: a crumbling slide of snow and a final soft flump.
def snow_topple(x):
    noise(x, 0, .55, lambda u: 1200 - 800 * u, 1.5, hump(.1, .5), .8)
    for k in range(10): struck(x, random.uniform(0, .45), [(random.uniform(300, 900), .1, .02)], loud=.5, click=.5)
    struck(x, .5, [(80, 1, .08), (160, .4, .04)], click=.8, soft=.003)
make("snow_topple.wav", 4605, .8, .55, snow_topple)
# A wall block knocked off: a crisp crunch.
def snow_wall(x):
    for k in range(14): struck(x, random.uniform(0, .06), [(random.uniform(1500, 3800), .08, .004)], loud=random.uniform(.5, 1), click=1, soft=.0002)
    noise(x, 0, .18, lambda u: 2200, 1.1, lambda u: math.exp(-u * 6), .6)
    struck(x, 0, [(130, .6, .03)], click=.3)
make("snow_wall.wav", 4606, .25, .5, snow_wall)
# Scooping a new snowball: a gentle pack-pack.
def snow_scoop(x):
    for t in (0, .09): noise(x, t, .07, lambda u: 1500, 1.0, lambda u: math.sin(math.pi * u), .6); struck(x, t + .03, [(200, .2, .02)], click=.3)
make("snow_scoop.wav", 4607, .2, .3, snow_scoop)
