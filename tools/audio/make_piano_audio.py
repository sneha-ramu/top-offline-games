"""Piano notes for Piano Rhythm, made with a struck string model. Run: python3 tools/audio/make_piano_audio.py

Every note is two slightly mistuned strings, each a row of partials. The partials are stretched as on real steel strings,
hit by a soft hammer an eighth of the way along (so every eighth partial is missing), and high ones die away first. The first
moments ring off quickly and the rest sings on, as a real piano does. One note in four half-tones is made; the app bends
it by at most two half-tones to reach its neighbours. 22.05 kHz keeps them small.
"""
import math, random, struct, wave, os
RATE = 22050
OUT = os.path.join(os.path.dirname(__file__), "../../composeApp/src/commonMain/composeResources/files/audio")

def note(midi):
    f0 = 440.0 * 2 ** ((midi - 69) / 12); secs = 2.0 if midi < 66 else 1.75 if midi < 76 else 1.45; n = int(secs * RATE); out = [0.0] * n; rng = random.Random(midi)
    b = 0.00032 * 2 ** ((midi - 60) / 9.0); bright = 5.2 - (midi - 60) * 0.045
    for string, cents in ((0, -0.45), (1, 0.55)):
        k = 1
        while True:
            f = f0 * k * math.sqrt(1 + b * k * k) * 2 ** (cents / 1200)
            if f > 9500 or k > 34: break
            # Hammer place, hammer softness, and the wooden board that likes the middle.
            a = abs(math.sin(math.pi * k / 8.0)) / k ** 0.72 * math.exp(-k / bright) * (0.55 + 0.45 / (1 + (f / 2600.0) ** 2)); a *= 0.94 + 0.12 * rng.random()
            fast = 5.5 + 0.0042 * f; slow = 0.62 + 0.00105 * f + 0.010 * (midi - 48); w = 2 * math.pi * f / RATE; ph = rng.random() * 0.6
            c = 2 * math.cos(w); s1 = math.sin(ph - w); s2 = math.sin(ph - 2 * w); ef = 0.58 * a; es = 0.42 * a; df = math.exp(-fast / RATE); ds = math.exp(-slow / RATE)
            for i in range(n):
                s0 = c * s1 - s2; s2 = s1; s1 = s0; ef *= df; es *= ds; out[i] += s0 * (ef + es)
            k += 1
    # The felt and wood knock at the start, very quiet.
    y = 0.0; z = 0.0
    for i in range(int(0.05 * RATE)):
        y += 0.20 * (rng.uniform(-1, 1) - y); z += 0.35 * (y - z); out[i] += z * 0.5 * math.exp(-i / (0.010 * RATE))
    rise = int(0.0018 * RATE); fall = int(0.28 * RATE)
    for i in range(rise): out[i] *= i / rise
    for i in range(fall): out[n - 1 - i] *= (i / fall) ** 1.5
    # A soft low-pass so that the top does not sound like glass.
    y = 0.0; a = 0.62 if midi < 70 else 0.72
    for i in range(n): y += a * (out[i] - y); out[i] = y
    top = max(abs(v) for v in out); g = 0.68 / top
    return [v * g for v in out]

if __name__ == "__main__":
    total = 0
    for m in range(48, 85, 4):
        d = note(m); path = os.path.join(OUT, f"piano_{m}.wav")
        with wave.open(path, "wb") as w: w.setnchannels(1); w.setsampwidth(2); w.setframerate(RATE); w.writeframes(b"".join(struct.pack("<h", int(max(-1, min(1, v)) * 32767)) for v in d))
        rms = math.sqrt(sum(v * v for v in d[: RATE // 4]) / (RATE // 4)); size = os.path.getsize(path); total += size; print(f"piano_{m}.wav {len(d) / RATE:.2f} s {size // 1024} KB, loudness {rms:.3f}")
    print(total // 1024, "KB")
