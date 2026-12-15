#!/usr/bin/env python3
"""
Studio Audio Pack Generator for Top Offline Games (Wave B).
Generates 36 studio-mastered 16-bit 22050Hz mono WAV foley SFX + 8 seamless 16-second
warm acoustic/lo-fi music loops directly into:
  composeApp/src/commonMain/composeResources/files/audio/

Uses physical-modeling acoustics (Karplus-Strong plucked strings, modal wood/phenolic
resonators, multi-bounce dice physics, Schroeder room reverb, felt-piano hammer envelopes,
warm Rhodes electric piano, brushed percussion, and soft water/rain textures) so every
sample sounds rich, organic, and completely free of harsh sine/square clicks.
"""
import math
import os
import random
import struct
import wave

SR = 22050
OUT_DIR = os.path.join(
    os.path.dirname(os.path.dirname(os.path.abspath(__file__))),
    "composeApp", "src", "commonMain", "composeResources", "files", "audio"
)
os.makedirs(OUT_DIR, exist_ok=True)


def write_wav(filename: str, samples: list[float], peak: float = 0.88):
    path = os.path.join(OUT_DIR, filename)
    mx = max((abs(s) for s in samples), default=1.0)
    if mx < 1e-6:
        mx = 1.0
    scale = (32760.0 * peak) / mx
    # Soft tanh limiter + 16-bit PCM packing
    data = bytearray(len(samples) * 2)
    pack_into = struct.pack_into
    for i, s in enumerate(samples):
        v = math.tanh((s / mx) * 1.15) * 32760.0 * peak
        iv = max(-32767, min(32767, int(v)))
        pack_into("<h", data, i * 2, iv)
    with wave.open(path, "wb") as wf:
        wf.setnchannels(1)
        wf.setsampwidth(2)
        wf.setframerate(SR)
        wf.writeframes(data)


def add_room_reverb(buf: list[float], wet: float = 0.22, decay: float = 0.45) -> list[float]:
    n = len(buf)
    out = list(buf)
    delays = [int(SR * d) for d in (0.019, 0.031, 0.047, 0.067)]
    gains = [decay * g for g in (0.55, 0.42, 0.31, 0.22)]
    for d, g in zip(delays, gains):
        for i in range(d, n):
            out[i] += buf[i - d] * g * wet
    return out


def lowpass(buf: list[float], alpha: float) -> list[float]:
    out = [0.0] * len(buf)
    y = 0.0
    a1 = 1.0 - alpha
    for i, x in enumerate(buf):
        y = y * a1 + x * alpha
        out[i] = y
    return out


def highpass(buf: list[float], alpha: float) -> list[float]:
    out = [0.0] * len(buf)
    y = 0.0
    prev = 0.0
    for i, x in enumerate(buf):
        y = alpha * (y + x - prev)
        prev = x
        out[i] = y
    return out


def karplus_pluck(freq: float, dur_s: float, damping: float = 0.994, brightness: float = 0.5, seed: int = 1) -> list[float]:
    rng = random.Random(seed)
    n = int(SR * dur_s)
    period = max(2, int(SR / freq))
    ring = [rng.uniform(-1.0, 1.0) for _ in range(period)]
    # Soften initial burst for warm acoustic nylon/felt tone
    for _ in range(int((1.0 - brightness) * 4) + 1):
        ring = [(ring[i] + ring[(i - 1) % period]) * 0.5 for i in range(period)]
    out = [0.0] * n
    for i in range(n):
        idx = i % period
        val = ring[idx]
        out[i] = val
        nxt = ring[(idx + 1) % period]
        ring[idx] = (val + nxt) * 0.5 * damping
    # Smooth 4ms attack & 18ms release
    att = min(n, int(SR * 0.004))
    rel = min(n, int(SR * 0.018))
    for i in range(att):
        out[i] *= i / att
    for i in range(rel):
        out[n - 1 - i] *= i / rel
    return out


# ==================== A. 36 STUDIO FOLEY SFX ====================

def gen_wood_piece(dur_s: float, base_hz: float, weight: float, seed: int) -> list[float]:
    rng = random.Random(seed)
    n = int(SR * dur_s)
    buf = [0.0] * n
    lp = 0.0
    for i in range(n):
        t = i / SR
        lp = lp * 0.68 + rng.uniform(-1.0, 1.0) * 0.32
        impact = lp * math.exp(-t * 240.0) * (0.75 * weight)
        body = (
            math.sin(2.0 * math.pi * base_hz * t) * math.exp(-t * 54.0) * 0.58 +
            math.sin(2.0 * math.pi * (base_hz * 2.18) * t) * math.exp(-t * 88.0) * 0.32 +
            math.sin(2.0 * math.pi * (base_hz * 3.85) * t) * math.exp(-t * 150.0) * 0.16
        )
        # Second subtle micro-settle 16ms later for weighted Staunton wood feel
        settle = 0.0
        if t > 0.016 and weight > 0.85:
            dt = t - 0.016
            settle = math.sin(2.0 * math.pi * (base_hz * 1.15) * dt) * math.exp(-dt * 120.0) * 0.22
        buf[i] = impact + body + settle
    return add_room_reverb(buf, wet=0.18, decay=0.35)


def gen_dice_roll(seed: int, bounces: int = 6) -> list[float]:
    rng = random.Random(seed)
    dur_s = 0.44
    n = int(SR * dur_s)
    buf = [0.0] * n
    t_hit = 0.0
    for b in range(bounces):
        pitch = rng.uniform(310.0, 520.0)
        gain = (1.0 - b * 0.12) * rng.uniform(0.85, 1.05)
        start = int(t_hit * SR)
        for j in range(int(SR * 0.08)):
            idx = start + j
            if idx >= n:
                break
            dt = j / SR
            crack = rng.uniform(-1.0, 1.0) * math.exp(-dt * 320.0) * 0.72
            wood = (
                math.sin(2.0 * math.pi * pitch * dt) * math.exp(-dt * 85.0) * 0.45 +
                math.sin(2.0 * math.pi * (pitch * 2.42) * dt) * math.exp(-dt * 140.0) * 0.30 +
                math.sin(2.0 * math.pi * (pitch * 4.10) * dt) * math.exp(-dt * 210.0) * 0.14
            )
            buf[idx] += (crack + wood) * gain
        t_hit += rng.uniform(0.048, 0.078) * (1.0 - b * 0.06)
    return add_room_reverb(buf, wet=0.22, decay=0.40)


def gen_dice_cup_shake(seed: int) -> list[float]:
    rng = random.Random(seed)
    n = int(SR * 0.34)
    buf = [0.0] * n
    for k in range(8):
        start = int((k * 0.036 + rng.uniform(0.0, 0.008)) * SR)
        pitch = rng.uniform(520.0, 880.0)
        for j in range(int(SR * 0.045)):
            if start + j >= n:
                break
            dt = j / SR
            buf[start + j] += (
                rng.uniform(-1.0, 1.0) * math.exp(-dt * 260.0) * 0.55 +
                math.sin(2.0 * math.pi * pitch * dt) * math.exp(-dt * 140.0) * 0.35
            ) * (0.65 + 0.35 * math.sin(k * 0.9))
    return add_room_reverb(buf, wet=0.18, decay=0.30)


def gen_phenolic_clack(intensity: float, base_mul: float, seed: int) -> list[float]:
    rng = random.Random(seed)
    n = int(SR * 0.085)
    buf = [0.0] * n
    # Ultra-dry 1.4ms phenolic Aramith resin impulse + damped inharmonic sphere modes (zero tonal buzz!)
    raw = [rng.uniform(-1.0, 1.0) for _ in range(n)]
    hp = highpass(raw, 0.74)
    for i in range(n):
        t = i / SR
        crack = hp[i] * math.exp(-t * 920.0) * 1.15
        m1 = math.sin(2.0 * math.pi * (2840.0 * base_mul) * t) * math.exp(-t * 165.0) * 0.48
        m2 = math.sin(2.0 * math.pi * (4620.0 * base_mul) * t) * math.exp(-t * 240.0) * 0.34
        m3 = math.sin(2.0 * math.pi * (7180.0 * base_mul) * t) * math.exp(-t * 360.0) * 0.20
        buf[i] = (crack + m1 + m2 + m3) * intensity
    return add_room_reverb(buf, wet=0.11, decay=0.22)


def gen_pool_cushion_thud(seed: int) -> list[float]:
    rng = random.Random(seed)
    n = int(SR * 0.14)
    buf = [0.0] * n
    lp = 0.0
    for i in range(n):
        t = i / SR
        lp = lp * 0.82 + rng.uniform(-1.0, 1.0) * 0.18
        # Muted rubber rail + mahogany bed low thump
        thud = math.sin(2.0 * math.pi * (128.0 - 38.0 * t) * t) * math.exp(-t * 48.0) * 0.78
        felt = lp * math.exp(-t * 95.0) * 0.46
        buf[i] = thud + felt
    return lowpass(add_room_reverb(buf, wet=0.12, decay=0.24), 0.34)


def gen_pocket_drop(seed: int) -> list[float]:
    rng = random.Random(seed)
    n = int(SR * 0.30)
    buf = [0.0] * n
    # Leather pocket lip tap -> drop thud -> wooden ball return channel rattle
    for t0, hz, g in [(0.0, 240.0, 0.90), (0.062, 165.0, 1.0), (0.135, 195.0, 0.58), (0.195, 145.0, 0.38)]:
        s0 = int(t0 * SR)
        for j in range(int(SR * 0.085)):
            if s0 + j >= n:
                break
            dt = j / SR
            buf[s0 + j] += (
                math.sin(2.0 * math.pi * hz * dt) * math.exp(-dt * 48.0) * 0.54 +
                rng.uniform(-1.0, 1.0) * math.exp(-dt * 150.0) * 0.42
            ) * g
    return lowpass(add_room_reverb(buf, wet=0.20, decay=0.32), 0.42)


def gen_card_slide(seed: int, snap: bool = False) -> list[float]:
    rng = random.Random(seed)
    dur = 0.13 if not snap else 0.11
    n = int(SR * dur)
    raw = [rng.uniform(-1.0, 1.0) for _ in range(n)]
    hp = highpass(raw, 0.76)
    buf = [0.0] * n
    for i in range(n):
        t = i / SR
        env = (1.0 - math.exp(-t * 160.0)) * math.exp(-t * (38.0 if not snap else 52.0))
        v = hp[i] * env * 0.78
        if snap and t > 0.022:
            dt = t - 0.022
            v += (hp[i] * 0.70 + math.sin(2.0 * math.pi * 1240.0 * dt) * 0.22) * math.exp(-dt * 210.0)
        buf[i] = v
    return add_room_reverb(buf, wet=0.12, decay=0.22)


def gen_card_riffle(seed: int) -> list[float]:
    rng = random.Random(seed)
    n = int(SR * 0.36)
    buf = [0.0] * n
    for k in range(14):
        s0 = int((k * 0.021 + rng.uniform(0.0, 0.004)) * SR)
        for j in range(int(SR * 0.025)):
            if s0 + j >= n:
                break
            dt = j / SR
            buf[s0 + j] += rng.uniform(-1.0, 1.0) * math.exp(-dt * 260.0) * (0.45 + 0.55 * math.sin(math.pi * k / 13.0))
    return highpass(add_room_reverb(buf, wet=0.14, decay=0.25), 0.65)


def gen_chip_clink(seed: int) -> list[float]:
    rng = random.Random(seed)
    n = int(SR * 0.16)
    buf = [0.0] * n
    for offset, shift in [(0.0, 1.0), (0.024, 1.07)]:
        s0 = int(offset * SR)
        for j in range(int(SR * 0.11)):
            if s0 + j >= n:
                break
            dt = j / SR
            buf[s0 + j] += (
                math.sin(2.0 * math.pi * 3150.0 * shift * dt) * math.exp(-dt * 85.0) * 0.48 +
                math.sin(2.0 * math.pi * 5420.0 * shift * dt) * math.exp(-dt * 120.0) * 0.34 +
                rng.uniform(-1.0, 1.0) * math.exp(-dt * 420.0) * 0.45
            )
    return add_room_reverb(buf, wet=0.18, decay=0.30)


def gen_liquid_pour(dur_s: float, seed: int) -> list[float]:
    rng = random.Random(seed)
    n = int(SR * dur_s)
    buf = [0.0] * n
    lp = 0.0
    phase = 0.0
    for i in range(n):
        t = i / SR
        lp = lp * 0.78 + rng.uniform(-1.0, 1.0) * 0.22
        glug = 0.5 + 0.5 * math.sin(2.0 * math.pi * (12.5 + 3.0 * t) * t)
        f = 340.0 + 310.0 * glug + 260.0 * (t / dur_s)
        phase += 2.0 * math.pi * f / SR
        env = (1.0 - math.exp(-t * 28.0)) * math.exp(-max(0.0, t - dur_s * 0.68) * 10.0)
        buf[i] = (math.sin(phase) * 0.42 * glug + lp * 0.38) * env
    return add_room_reverb(buf, wet=0.22, decay=0.35)


def gen_candy_pop(note_hz: float, seed: int) -> list[float]:
    n = int(SR * 0.22)
    buf = [0.0] * n
    phase = 0.0
    for i in range(n):
        t = i / SR
        # Juicy upward bubble pop + warm crystalline marimba overtone
        pf = note_hz * (0.55 + 0.45 * (1.0 - math.exp(-t * 68.0)))
        phase += 2.0 * math.pi * pf / SR
        pop = math.sin(phase) * math.exp(-t * 48.0) * 0.55
        bell = (
            math.sin(2.0 * math.pi * note_hz * t) * math.exp(-t * 14.0) * 0.48 +
            math.sin(2.0 * math.pi * (note_hz * 2.0) * t) * math.exp(-t * 22.0) * 0.24 +
            math.sin(2.0 * math.pi * (note_hz * 3.0) * t) * math.exp(-t * 36.0) * 0.10
        )
        buf[i] = pop + bell
    return add_room_reverb(buf, wet=0.26, decay=0.42)


def gen_paper_pencil(dur_s: float, seed: int) -> list[float]:
    rng = random.Random(seed)
    n = int(SR * dur_s)
    raw = [rng.uniform(-1.0, 1.0) for _ in range(n)]
    bp = lowpass(highpass(raw, 0.72), 0.36)
    buf = [0.0] * n
    for i in range(n):
        t = i / SR
        grain = 0.65 + 0.35 * math.sin(2.0 * math.pi * 88.0 * t)
        env = (1.0 - math.exp(-t * 95.0)) * math.exp(-t * (28.0 if dur_s < 0.1 else 14.0))
        buf[i] = bp[i] * grain * env
    return buf


def gen_arcade_hit(freq_start: float, freq_end: float, dur_s: float, punch: float = 0.6) -> list[float]:
    n = int(SR * dur_s)
    buf = [0.0] * n
    phase = 0.0
    for i in range(n):
        t = i / SR
        f = freq_end + (freq_start - freq_end) * math.exp(-t * 28.0)
        phase += 2.0 * math.pi * f / SR
        env = (1.0 - math.exp(-t * 320.0)) * math.exp(-t * (16.0 / max(0.08, dur_s)))
        buf[i] = (math.sin(phase) * punch + math.sin(phase * 2.0) * 0.25) * env
    return add_room_reverb(buf, wet=0.20, decay=0.32)


def build_all_foley():
    # WOOD_CLACK kit
    write_wav("wood_piece_lift.wav", gen_wood_piece(0.065, 290.0, 0.55, 101))
    write_wav("wood_piece_place_heavy.wav", gen_wood_piece(0.115, 178.0, 1.05, 102))
    write_wav("wood_capture_thock.wav", gen_wood_piece(0.135, 152.0, 1.25, 103))
    write_wav("dice_cup_shake.wav", gen_dice_cup_shake(104))
    write_wav("dice_roll_wood_01.wav", gen_dice_roll(105, 6))
    write_wav("dice_roll_wood_02.wav", gen_dice_roll(106, 5))
    write_wav("dice_roll_wood_03.wav", gen_dice_roll(107, 7))

    # MARBLE_STONE kit (Pool, Carrom, Go, Mahjong)
    write_wav("carrom_striker_flick.wav", gen_phenolic_clack(0.92, 0.88, 201))
    write_wav("carrom_coin_clack_01.wav", gen_phenolic_clack(0.84, 1.02, 202))
    write_wav("carrom_coin_clack_02.wav", gen_phenolic_clack(0.80, 0.96, 203))
    write_wav("carrom_coin_clack_03.wav", gen_phenolic_clack(0.86, 1.08, 204))
    write_wav("pool_cue_hit.wav", gen_phenolic_clack(0.76, 0.82, 205))
    write_wav("pool_cushion_thud.wav", gen_pool_cushion_thud(209))
    write_wav("pool_ball_clack_hard.wav", gen_phenolic_clack(1.0, 1.0, 206))
    write_wav("pool_pocket_drop.wav", gen_pocket_drop(207))
    write_wav("go_stone_slate.wav", gen_phenolic_clack(0.76, 1.18, 208))

    # CARD_SNAP kit
    write_wav("card_deal_slide_01.wav", gen_card_slide(301, snap=False))
    write_wav("card_deal_slide_02.wav", gen_card_slide(302, snap=False))
    write_wav("card_deal_slide_03.wav", gen_card_slide(303, snap=False))
    write_wav("card_flip_snap.wav", gen_card_slide(304, snap=True))
    write_wav("card_shuffle_riffle.wav", gen_card_riffle(305))
    write_wav("chip_stack_clink.wav", gen_chip_clink(306))

    # WATER_GLUG kit
    write_wav("liquid_pour_start.wav", gen_liquid_pour(0.26, 401))
    write_wav("liquid_pour_loop.wav", gen_liquid_pour(0.38, 402))
    write_wav("glass_clink_chime.wav", gen_candy_pop(1174.66, 403))
    write_wav("sand_brush_soft.wav", gen_paper_pencil(0.22, 404))

    # CRYSTAL_POP kit
    write_wav("candy_pop_01.wav", gen_candy_pop(523.25, 501))
    write_wav("candy_pop_02.wav", gen_candy_pop(587.33, 502))
    write_wav("candy_pop_03.wav", gen_candy_pop(659.25, 503))
    write_wav("candy_pop_04.wav", gen_candy_pop(783.99, 504))
    write_wav("bubble_pop_soft.wav", gen_candy_pop(440.0, 505))
    write_wav("marimba_win_note.wav", gen_candy_pop(1046.50, 506))

    # PENCIL_SCRATCH kit
    write_wav("paper_pencil_tap.wav", gen_paper_pencil(0.065, 601))
    write_wav("paper_swipe_brush.wav", gen_paper_pencil(0.14, 602))
    write_wav("typewriter_key_soft.wav", gen_wood_piece(0.055, 420.0, 0.55, 603))
    write_wav("eraser_swish.wav", gen_paper_pencil(0.16, 604))

    # SYNTH_HIT kit
    write_wav("air_hockey_puck_wall.wav", gen_phenolic_clack(0.90, 0.72, 701))
    write_wav("air_hockey_goal_horn.wav", gen_arcade_hit(587.33, 440.0, 0.28, 0.75))
    write_wav("brick_laser_ping.wav", gen_arcade_hit(980.0, 520.0, 0.11, 0.65))
    write_wav("tank_cannon_thump.wav", gen_arcade_hit(175.0, 58.0, 0.22, 0.90))


# ==================== B. 8 WARM SEAMLESS 16-SECOND MUSIC STEMS ====================

def render_music_stem(
    filename: str,
    bpm: float,
    chords: list[list[float]],
    bass_notes: list[float],
    arp_notes: list[float],
    style: str,
    seed: int
):
    """
    Renders a warm, non-fatiguing, seamlessly loopable 16-second ambient soundtrack.
    Uses smooth cross-wrapped reverb tail so loop boundary has zero click!
    """
    dur_s = 16.0
    n = int(SR * dur_s)
    buf = [0.0] * n
    rng = random.Random(seed)
    beat_s = 60.0 / bpm
    bar_s = beat_s * 4.0

    # 1. Warm Chord Pad / Rhodes / Felt-Piano Harmony (4 bars across 16s)
    for bar_idx in range(4):
        chord = chords[bar_idx % len(chords)]
        start_s = bar_idx * 4.0
        chord_len_s = 4.0
        s0 = int(start_s * SR)
        m = int(chord_len_s * SR)
        for note_i, hz in enumerate(chord):
            detune = 1.0 + (note_i - 1.5) * 0.0012
            for j in range(m):
                t = j / SR
                idx = (s0 + j) % n
                if style == "piano":
                    env = (1.0 - math.exp(-t * 38.0)) * math.exp(-t * 0.72)
                    tone = (
                        math.sin(2.0 * math.pi * hz * t) * 0.65 +
                        math.sin(2.0 * math.pi * hz * 2.0 * t) * 0.22 * math.exp(-t * 1.4) +
                        math.sin(2.0 * math.pi * hz * 3.0 * t) * 0.07 * math.exp(-t * 2.5)
                    )
                elif style == "rhodes":
                    env = (1.0 - math.exp(-t * 28.0)) * math.exp(-t * 0.55)
                    trem = 0.88 + 0.12 * math.sin(2.0 * math.pi * 3.2 * t)
                    tine = math.sin(2.0 * math.pi * hz * 4.0 * t) * math.exp(-t * 9.0) * 0.14
                    tone = (math.sin(2.0 * math.pi * hz * detune * t) * 0.72 + tine) * trem
                elif style == "synth":
                    env = (1.0 - math.exp(-t * 10.0)) * (1.0 - math.exp(-(chord_len_s - t) * 8.0))
                    tone = (
                        math.sin(2.0 * math.pi * hz * t) * 0.55 +
                        math.sin(2.0 * math.pi * hz * 1.003 * t) * 0.35 +
                        math.sin(2.0 * math.pi * hz * 2.0 * t) * 0.12
                    )
                else:  # zen / acoustic pad
                    env = math.sin(math.pi * t / chord_len_s) ** 0.75
                    tone = (
                        math.sin(2.0 * math.pi * hz * t) * 0.68 +
                        math.sin(2.0 * math.pi * hz * 2.0 * t) * 0.16
                    )
                buf[idx] += tone * env * 0.18

    # 2. Warm Bass / Cello Pizzicato / Upright Bass
    for step in range(16):
        hz = bass_notes[step % len(bass_notes)]
        if hz <= 0:
            continue
        s0 = int(step * 1.0 * SR)
        pluck = karplus_pluck(hz, 0.95, damping=0.992, brightness=0.25, seed=seed + step * 7)
        for j, v in enumerate(pluck):
            buf[(s0 + j) % n] += v * 0.24

    # 3. Melodic Plucked Motif (Guitar / Kalimba / Bamboo Chimes / Marimba)
    step_s = 0.5 if style in ("kalimba", "synth", "guitar") else 1.0
    total_steps = int(dur_s / step_s)
    for k in range(total_steps):
        if style == "zen" and (k % 3 == 1):
            continue
        if style in ("piano", "rhodes") and (k % 2 == 1 and rng.random() < 0.35):
            continue
        hz = arp_notes[k % len(arp_notes)]
        s0 = int(k * step_s * SR)
        if style in ("guitar", "kalimba"):
            note = karplus_pluck(hz, 0.75, damping=0.995, brightness=0.45 if style == "guitar" else 0.65, seed=seed + 100 + k)
            gain = 0.20
        else:
            note_n = int(SR * 0.85)
            note = [
                (math.sin(2.0 * math.pi * hz * (j / SR)) * 0.75 +
                 math.sin(2.0 * math.pi * hz * 2.0 * (j / SR)) * 0.20 * math.exp(-(j / SR) * 5.0))
                * (1.0 - math.exp(-(j / SR) * 60.0)) * math.exp(-(j / SR) * 3.8)
                for j in range(note_n)
            ]
            gain = 0.15
        for j, v in enumerate(note):
            buf[(s0 + j) % n] += v * gain

    # 4. Subtle Organic Texture (Soft Rain / Brushed Snare / Warm Vinyl Crackle)
    if style in ("rhodes", "zen"):
        lp_n = 0.0
        for i in range(n):
            lp_n = lp_n * 0.90 + rng.uniform(-1.0, 1.0) * 0.10
            buf[i] += lp_n * (0.045 if style == "zen" else 0.022)
    if style in ("rhodes", "synth", "kalimba"):
        # Soft brushed shaker on off-beats
        for beat in range(32):
            if beat % 2 == 1:
                s0 = int(beat * 0.5 * SR)
                for j in range(int(SR * 0.055)):
                    dt = j / SR
                    buf[(s0 + j) % n] += rng.uniform(-1.0, 1.0) * math.exp(-dt * 75.0) * 0.032

    # Circular Schroeder Reverb so loop wraps seamlessly with ZERO click!
    rev = list(buf)
    for d_s, g in [(0.037, 0.24), (0.061, 0.18), (0.089, 0.12)]:
        d = int(d_s * SR)
        for i in range(n):
            rev[i] += buf[(i - d) % n] * g

    # Gentle master low-pass warmth (cuts harsh digital hiss above ~5.5kHz)
    warm = lowpass(rev, 0.58)
    write_wav(filename, warm, peak=0.62)


def build_all_music_stems():
    # 1. Royal Tabletop: Warm felt piano & cello pizzicato in D major
    render_music_stem(
        "stem_royal_tabletop.wav", 80.0,
        chords=[[293.66, 369.99, 440.00], [246.94, 293.66, 369.99], [196.00, 246.94, 293.66], [220.00, 277.18, 329.63]],
        bass_notes=[146.83, 0, 146.83, 164.81, 123.47, 0, 123.47, 146.83, 98.00, 0, 98.00, 110.00, 110.00, 0, 138.59, 110.00],
        arp_notes=[587.33, 440.00, 369.99, 440.00, 493.88, 369.99, 440.00, 587.33],
        style="piano", seed=1001
    )
    # 2. Casino Velvet: Smooth Rhodes jazz chords + upright bass + brushed snare
    render_music_stem(
        "stem_casino_velvet.wav", 88.0,
        chords=[[261.63, 329.63, 392.00, 493.88], [220.00, 261.63, 329.63, 392.00], [293.66, 349.23, 440.00, 523.25], [196.00, 246.94, 329.63, 349.23]],
        bass_notes=[130.81, 0, 164.81, 196.00, 110.00, 0, 130.81, 164.81, 146.83, 0, 174.61, 220.00, 98.00, 0, 123.47, 146.83],
        arp_notes=[523.25, 493.88, 392.00, 440.00, 523.25, 587.33, 493.88, 392.00],
        style="rhodes", seed=1002
    )
    # 3. Logic Lo-Fi: Mellow electric piano + gentle rain warmth
    render_music_stem(
        "stem_logic_lofi.wav", 76.0,
        chords=[[220.00, 261.63, 329.63, 392.00], [174.61, 220.00, 261.63, 329.63], [261.63, 329.63, 392.00, 493.88], [196.00, 246.94, 293.66, 392.00]],
        bass_notes=[110.00, 0, 110.00, 0, 87.31, 0, 87.31, 0, 130.81, 0, 130.81, 0, 98.00, 0, 98.00, 0],
        arp_notes=[392.00, 440.00, 523.25, 440.00, 329.63, 392.00, 440.00, 329.63],
        style="rhodes", seed=1003
    )
    # 4. Word Cafe: Acoustic nylon guitar fingerpicking in G major
    render_music_stem(
        "stem_word_cafe.wav", 92.0,
        chords=[[196.00, 246.94, 293.66], [164.81, 196.00, 246.94], [261.63, 329.63, 392.00], [293.66, 369.99, 440.00]],
        bass_notes=[98.00, 0, 146.83, 0, 82.41, 0, 123.47, 0, 130.81, 0, 196.00, 0, 146.83, 0, 110.00, 0],
        arp_notes=[392.00, 493.88, 587.33, 493.88, 659.25, 587.33, 493.88, 440.00],
        style="guitar", seed=1004
    )
    # 5. Candy Sparkle: Upbeat kalimba & warm bright marimba
    render_music_stem(
        "stem_candy_sparkle.wav", 104.0,
        chords=[[261.63, 329.63, 392.00], [196.00, 246.94, 293.66], [220.00, 261.63, 329.63], [174.61, 220.00, 261.63]],
        bass_notes=[130.81, 196.00, 130.81, 196.00, 98.00, 146.83, 98.00, 146.83, 110.00, 164.81, 110.00, 164.81, 87.31, 130.81, 98.00, 146.83],
        arp_notes=[523.25, 659.25, 783.99, 659.25, 880.00, 783.99, 659.25, 587.33],
        style="kalimba", seed=1005
    )
    # 6. Arcade Pulse: Clean warm 110 BPM retro-modern synthwave
    render_music_stem(
        "stem_arcade_pulse.wav", 110.0,
        chords=[[220.00, 261.63, 329.63], [174.61, 220.00, 261.63], [196.00, 246.94, 293.66], [164.81, 196.00, 246.94]],
        bass_notes=[110.00, 110.00, 130.81, 110.00, 87.31, 87.31, 110.00, 87.31, 98.00, 98.00, 123.47, 98.00, 82.41, 82.41, 98.00, 110.00],
        arp_notes=[440.00, 523.25, 659.25, 523.25, 587.33, 523.25, 440.00, 392.00],
        style="synth", seed=1006
    )
    # 7. Brain Focus: Minimalist calm cognitive focus pulse
    render_music_stem(
        "stem_brain_focus.wav", 84.0,
        chords=[[293.66, 349.23, 440.00], [233.08, 293.66, 349.23], [261.63, 329.63, 392.00], [220.00, 261.63, 329.63]],
        bass_notes=[146.83, 0, 146.83, 0, 116.54, 0, 116.54, 0, 130.81, 0, 130.81, 0, 110.00, 0, 110.00, 0],
        arp_notes=[440.00, 523.25, 587.33, 523.25, 440.00, 392.00, 440.00, 349.23],
        style="piano", seed=1007
    )
    # 8. Zen Spa: Bamboo wind chimes + singing bowl + soft stream
    render_music_stem(
        "stem_zen_spa.wav", 68.0,
        chords=[[261.63, 329.63, 392.00], [293.66, 392.00, 440.00], [220.00, 329.63, 392.00], [261.63, 293.66, 392.00]],
        bass_notes=[130.81, 0, 0, 0, 146.83, 0, 0, 0, 110.00, 0, 0, 0, 130.81, 0, 0, 0],
        arp_notes=[523.25, 587.33, 659.25, 783.99, 880.00, 783.99, 659.25, 587.33],
        style="zen", seed=1008
    )


if __name__ == "__main__":
    build_all_foley()
    build_all_music_stems()
    files = sorted(os.listdir(OUT_DIR))
    total_bytes = sum(os.path.getsize(os.path.join(OUT_DIR, f)) for f in files)
    print(f"Generated {len(files)} studio audio assets in {OUT_DIR} ({total_bytes / (1024*1024):.2f} MB uncompressed)")
