"""Makes roulette_spin.wav: a ball rolling round a wooden rim, then knocking into its pocket.

The roll is shaped noise that slows down with the same curve as the ball on screen (RouletteBall in
RouletteEngine.kt); the knocks are the CC0 Kenney chip and dice recordings. Also cuts wheel_tick.wav for
prize wheels. Run: python3 tools/audio/make_roulette_audio.py
"""
import array, math, pathlib, random, subprocess, wave

HERE = pathlib.Path(__file__).resolve().parent
SRC, OUT = HERE / "kenney-casino", HERE.parents[1] / "composeApp/src/commonMain/composeResources/files/audio"
RATE, SECONDS, DROP = 44100, 5.4, 0.70
random.seed(7)

def load(name, longest):
    raw = subprocess.run(["ffmpeg", "-v", "error", "-i", str(SRC / f"{name}.ogg"), "-ac", "1", "-ar", str(RATE), "-f", "s16le", "-"], capture_output=True, check=True).stdout
    x = [v / 32768 for v in array.array("h", raw)]; peak = max(map(abs, x))
    first = next(i for i, v in enumerate(x) if abs(v) > peak * .2); x = [v / peak for v in x[max(0, first - 60):][: int(longest * RATE)]]
    fade = len(x) // 2
    return [v * (1 if i < len(x) - fade else (len(x) - i) / fade) for i, v in enumerate(x)]

def save(name, x, level):
    peak = max(map(abs, x))
    with wave.open(str(OUT / name), "wb") as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(RATE); w.writeframes(array.array("h", (int(v / peak * level * 32767) for v in x)).tobytes())
    print(name, round(len(x) / RATE, 2), "s")

def turns(u):
    left = 1 - u
    return 9 * left * left * (.55 + .45 * left)

n = int((SECONDS + .25) * RATE); out = [0.0] * n
low = band = prev = 0.0
for i in range(int(SECONDS * RATE * (DROP + .05))):
    u = i / RATE / SECONDS
    speed = (turns(u) - turns(u + .001)) / .001 / SECONDS            # turns a second
    f = 2 * math.sin(math.pi * (260 + 420 * speed) / RATE)            # a rolling ball sounds higher when it is faster
    noise = random.uniform(-1, 1)
    low += f * band; high = noise - low - .55 * band; band += f * high
    grain = .72 + .28 * math.sin(2 * math.pi * turns(u) * 8)          # passes eight studs each turn
    sway = .75 + .25 * math.sin(2 * math.pi * turns(u))               # nearer and further away
    ends = min(1, i / (RATE * .12)) * min(1, max(0, (DROP + .05 - u) / .06))
    out[i] += band * grain * sway * ends * min(1, .35 + speed * .28) * .42

knock = [load("die-throw-2", .09), load("chip-lay-1", .10), load("chip-lay-3", .09)]
k, long, loud = .34, .30, .95
out_add = [(DROP * SECONDS, knock[1], .40)]
for j in range(5):
    out_add.append(((DROP + (1 - DROP) * k) * SECONDS, knock[j % 3], loud)); k += long; long *= .52; loud *= .66
for at, clip, gain in out_add:
    s = int(at * RATE)
    for i, v in enumerate(clip):
        if s + i < n: out[s + i] += v * gain
save("roulette_spin.wav", out, .70)
save("wheel_tick.wav", load("chip-lay-3", .05), .55)
