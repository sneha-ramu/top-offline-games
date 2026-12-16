"""Turns the CC0 Kenney "Casino Audio" recordings in ./kenney-casino into the app's card, chip and dice sounds.

Each file becomes 44.1 kHz mono 16-bit, starts right on the sound (so a card lands when the player lets go),
fades out cleanly and peaks at -3 dB. Run: python3 tools/audio/make_casino_audio.py
"""
import array, math, pathlib, subprocess, wave

HERE = pathlib.Path(__file__).resolve().parent
SRC = HERE / "kenney-casino"
OUT = HERE.parents[1] / "composeApp/src/commonMain/composeResources/files/audio"
RATE = 44100

# source -> (app file, longest length in seconds)
SOUNDS = {
    **{f"card-slide-{i}": (f"card_deal_slide_0{i}", 0.35) for i in range(1, 7)},
    "card-place-1": ("card_flip_snap", 0.30),
    "card-place-2": ("card_flip_snap_02", 0.30),
    "card-place-4": ("card_flip_snap_03", 0.30),
    "card-fan-1": ("card_shuffle_riffle", 0.75),
    "chips-stack-1": ("chip_stack_clink", 0.25),
    "chips-stack-2": ("chip_stack_clink_02", 0.25),
    "chips-stack-4": ("chip_stack_clink_03", 0.25),
    "chips-stack-5": ("chip_stack_clink_04", 0.25),
    "chip-lay-1": ("chip_stack_clink_05", 0.25),
    "chip-lay-3": ("chip_stack_clink_06", 0.25),
    "dice-throw-1": ("dice_roll_wood_01", 0.60),
    "dice-throw-2": ("dice_roll_wood_02", 0.60),
    "dice-throw-3": ("dice_roll_wood_03", 0.60),
    "die-throw-2": ("dice_roll_wood_04", 0.60),
}

for name, (out, longest) in SOUNDS.items():
    raw = subprocess.run(["ffmpeg", "-v", "error", "-i", str(SRC / f"{name}.ogg"), "-ac", "1", "-ar", str(RATE),
                          "-f", "s16le", "-"], capture_output=True, check=True).stdout
    x = [v / 32768 for v in array.array("h", raw)]
    peak = max(map(abs, x))
    # A landing card has a rustle before it touches down; start at the touch itself.
    start = 0.35 if name.startswith("card-place") else 0.06
    first = next(i for i, v in enumerate(x) if abs(v) > peak * start)
    x = x[max(0, first - RATE // 250):][: int(longest * RATE)]
    # A little soft saturation lifts the quiet body of the recording towards its sharp first click.
    x = [math.tanh(1.8 * v / peak) for v in x]
    peak = max(map(abs, x))
    fade_in, fade_out = RATE // 500, min(len(x) // 3, RATE // 12)
    for i in range(fade_in):
        x[i] *= i / fade_in
    for i in range(fade_out):
        x[-1 - i] *= i / fade_out
    pcm = array.array("h", (int(v / peak * 0.708 * 32767) for v in x))
    with wave.open(str(OUT / f"{out}.wav"), "wb") as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(RATE)
        w.writeframes(pcm.tobytes())
    print(f"{out:24} {len(pcm) / RATE:.2f}s")
