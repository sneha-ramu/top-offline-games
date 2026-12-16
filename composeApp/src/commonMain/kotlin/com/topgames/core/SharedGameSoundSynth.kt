package com.topgames.core

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.tanh

/**
 * Physical-Modeling Acoustic Foley & 4-Layer Reverb Music Synthesizer.
 *
 * Replaces harsh toy sine beeps ("took-took") with realistic, 100% offline synthesized
 * physical impacts (phenolic ivory billiard clacks, multi-bounce wooden dice tumbles,
 * crisp paper card snaps, resonant mahogany chess thuds, bubbly liquid pours, ascending
 * crystalline candy cascade bells) and warm 4-layer reverb-tail soundtracks across
 * Android, iOS, and Desktop.
 */
object SharedGameSoundSynth {
    const val SAMPLE_RATE = 44100
    const val GAIN = 13500.0

    val WIN_FANFARE = listOf(523.25, 659.25, 783.99, 1046.50)

    // Deterministic fast LCG noise generator for realistic acoustic transients (wood, paper, brush, splash)
    private class FastNoise(seed: Int = 0x51A7F3) {
        private var s = seed
        fun next(): Double {
            s = s * 1664525 + 1013904223
            return ((s ushr 16) and 0x7FFF) / 16384.0 - 1.0
        }
    }

    private fun clampSample(v: Double): Short =
        (tanh(v) * 28500.0).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()

    // ==================== 1. REAL PHYSICAL-MODELING ACOUSTIC FOLEY ====================

    /**
     * Phenolic resin / ivory billiard ball clack (modal resonator bank at 2.45 kHz, 4.18 kHz, 6.85 kHz
     * + ultra-short 2.5ms impulse click). Scaled dynamically by collision velocity intensity (0.25..1.0).
     */
    fun synthesizeBilliardClack(intensity: Double = 0.85): ShortArray {
        val vol = intensity.coerceIn(0.2, 1.0)
        val count = (SAMPLE_RATE * 0.085).toInt()
        val out = ShortArray(count)
        val noise = FastNoise(104729 + (vol * 997).toInt())
        var lp = 0.0
        for (i in 0 until count) {
            val t = i.toDouble() / SAMPLE_RATE
            val n = noise.next()
            lp = lp * 0.35 + n * 0.65
            val impulse = lp * exp(-t * 420.0) * 0.85
            val mode1 = sin(2.0 * PI * 2450.0 * t) * exp(-t * 95.0) * 0.55
            val mode2 = sin(2.0 * PI * 4180.0 * t) * exp(-t * 145.0) * 0.38
            val mode3 = sin(2.0 * PI * 6850.0 * t) * exp(-t * 210.0) * 0.22
            val body = sin(2.0 * PI * 920.0 * t) * exp(-t * 160.0) * 0.20
            out[i] = clampSample((impulse + mode1 + mode2 + mode3 + body) * vol * 0.85)
        }
        return out
    }

    /**
     * Warm felt-over-rubber billiard rail cushion bounce thud.
     */
    fun synthesizeCushionThud(): ShortArray {
        val count = (SAMPLE_RATE * 0.09).toInt()
        val out = ShortArray(count)
        val noise = FastNoise(31337)
        var lp = 0.0
        for (i in 0 until count) {
            val t = i.toDouble() / SAMPLE_RATE
            lp = lp * 0.88 + noise.next() * 0.12
            val thud = sin(2.0 * PI * (135.0 - 45.0 * t) * t) * exp(-t * 42.0) * 0.65
            val felt = lp * exp(-t * 65.0) * 0.35
            out[i] = clampSample((thud + felt) * 0.72)
        }
        return out
    }

    /**
     * Hollow leather billiard pocket drop rattle.
     */
    fun synthesizePocketDrop(): ShortArray {
        val count = (SAMPLE_RATE * 0.24).toInt()
        val out = ShortArray(count)
        val noise = FastNoise(88112)
        val hits = doubleArrayOf(0.0, 0.055, 0.115)
        val freqs = doubleArrayOf(190.0, 235.0, 165.0)
        var lp = 0.0
        for (i in 0 until count) {
            val t = i.toDouble() / SAMPLE_RATE
            lp = lp * 0.82 + noise.next() * 0.18
            var v = 0.0
            for (k in hits.indices) {
                val dt = t - hits[k]
                if (dt >= 0.0) {
                    val gain = 1.0 - k * 0.25
                    v += (sin(2.0 * PI * freqs[k] * dt) * exp(-dt * 38.0) * 0.55 + lp * exp(-dt * 95.0) * 0.45) * gain
                }
            }
            out[i] = clampSample(v * 0.75)
        }
        return out
    }

    /**
     * Authentic multi-bounce wooden dice tumble on a hardwood board (6 accelerating/settling wood impacts).
     */
    fun synthesizeWoodenDiceRoll(): ShortArray {
        val count = (SAMPLE_RATE * 0.48).toInt()
        val out = ShortArray(count)
        val noise = FastNoise(44219)
        val bounceTimes = doubleArrayOf(0.00, 0.072, 0.145, 0.215, 0.285, 0.360)
        val woodPitch = doubleArrayOf(340.0, 420.0, 310.0, 470.0, 365.0, 390.0)
        val gains = doubleArrayOf(0.95, 0.85, 0.78, 0.64, 0.48, 0.32)
        var bp = 0.0
        var prev = 0.0
        for (i in 0 until count) {
            val t = i.toDouble() / SAMPLE_RATE
            val n = noise.next()
            bp = bp * 0.65 + (n - prev) * 0.35
            prev = n
            var sum = 0.0
            for (k in bounceTimes.indices) {
                val dt = t - bounceTimes[k]
                if (dt >= 0.0 && dt < 0.09) {
                    val f = woodPitch[k]
                    val woodBody = sin(2.0 * PI * f * dt) * exp(-dt * 78.0) * 0.45 +
                        sin(2.0 * PI * (f * 2.35) * dt) * exp(-dt * 125.0) * 0.30
                    val crack = bp * exp(-dt * 260.0) * 0.85
                    sum += (woodBody + crack) * gains[k]
                }
            }
            out[i] = clampSample(sum * 0.85)
        }
        return out
    }

    /**
     * Crisp playing card flick / deal snap (filtered paper friction whoosh + quick slap).
     */
    fun synthesizeCardSnap(): ShortArray {
        val count = (SAMPLE_RATE * 0.11).toInt()
        val out = ShortArray(count)
        val noise = FastNoise(71923)
        var hp = 0.0
        var last = 0.0
        for (i in 0 until count) {
            val t = i.toDouble() / SAMPLE_RATE
            val n = noise.next()
            hp = 0.78 * (hp + n - last)
            last = n
            val swish = hp * (1.0 - exp(-t * 140.0)) * exp(-t * 48.0) * 0.75
            val snap = if (t > 0.025) {
                val dt = t - 0.025
                (hp * 0.65 + sin(2.0 * PI * 1150.0 * dt) * 0.25) * exp(-dt * 190.0)
            } else 0.0
            out[i] = clampSample((swish + snap) * 0.72)
        }
        return out
    }

    /**
     * Heavy mahogany chess / checkers / wood block placement thud.
     */
    fun synthesizeWoodPieceThud(): ShortArray {
        val count = (SAMPLE_RATE * 0.095).toInt()
        val out = ShortArray(count)
        val noise = FastNoise(29811)
        var lp = 0.0
        for (i in 0 until count) {
            val t = i.toDouble() / SAMPLE_RATE
            lp = lp * 0.74 + noise.next() * 0.26
            val knock = lp * exp(-t * 210.0) * 0.75
            val body = sin(2.0 * PI * 185.0 * t) * exp(-t * 58.0) * 0.52 +
                sin(2.0 * PI * 430.0 * t) * exp(-t * 95.0) * 0.28 +
                sin(2.0 * PI * 980.0 * t) * exp(-t * 160.0) * 0.14
            out[i] = clampSample((knock + body) * 0.80)
        }
        return out
    }

    /**
     * Soft tactile micro-click for tiles, sliders, and quiet UI moves (never harsh).
     */
    fun synthesizeSoftTick(): ShortArray {
        val count = (SAMPLE_RATE * 0.042).toInt()
        val out = ShortArray(count)
        val noise = FastNoise(5501)
        var lp = 0.0
        for (i in 0 until count) {
            val t = i.toDouble() / SAMPLE_RATE
            lp = lp * 0.62 + noise.next() * 0.38
            val click = lp * exp(-t * 280.0) * 0.42
            val ping = sin(2.0 * PI * 680.0 * t) * exp(-t * 120.0) * 0.30
            out[i] = clampSample((click + ping) * 0.62)
        }
        return out
    }

    /**
     * Bubbly glassy pop (Bubble Shooter, Liquid Sort droplets, Antistress Bubble Wrap).
     */
    fun synthesizeBubblePop(): ShortArray {
        val count = (SAMPLE_RATE * 0.095).toInt()
        val out = ShortArray(count)
        var phase = 0.0
        for (i in 0 until count) {
            val t = i.toDouble() / SAMPLE_RATE
            val freq = 320.0 + 780.0 * (1.0 - exp(-t * 55.0))
            phase += 2.0 * PI * freq / SAMPLE_RATE
            val env = (1.0 - exp(-t * 240.0)) * exp(-t * 48.0)
            out[i] = clampSample(sin(phase) * env * 0.72)
        }
        return out
    }

    /**
     * Bubbly continuous liquid pour glug for Liquid Sort glass flasks.
     */
    fun synthesizeLiquidPour(): ShortArray {
        val count = (SAMPLE_RATE * 0.36).toInt()
        val out = ShortArray(count)
        val noise = FastNoise(90125)
        var lp = 0.0
        var phase = 0.0
        for (i in 0 until count) {
            val t = i.toDouble() / SAMPLE_RATE
            lp = lp * 0.80 + noise.next() * 0.20
            val glugMod = 0.5 + 0.5 * sin(2.0 * PI * 14.0 * t)
            val freq = 360.0 + 280.0 * glugMod + 220.0 * t
            phase += 2.0 * PI * freq / SAMPLE_RATE
            val env = (1.0 - exp(-t * 28.0)) * exp(-t * 3.8)
            val v = (sin(phase) * 0.45 * glugMod + lp * 0.35) * env
            out[i] = clampSample(v * 0.75)
        }
        return out
    }

    /**
     * Shimmering Candy Pop Crush crystalline harp/bell cascade scaled by combo index (0..7).
     */
    fun synthesizeCandyCascade(comboStep: Int = 0): ShortArray {
        val scale = doubleArrayOf(523.25, 587.33, 659.25, 783.99, 880.00, 1046.50, 1174.66, 1318.51)
        val base = scale[comboStep.coerceIn(0, scale.lastIndex)]
        val count = (SAMPLE_RATE * 0.24).toInt()
        val out = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toDouble() / SAMPLE_RATE
            val popEnv = (1.0 - exp(-t * 320.0)) * exp(-t * 55.0)
            val bellEnv = (1.0 - exp(-t * 160.0)) * exp(-t * 11.5)
            val pop = sin(2.0 * PI * (base * 0.75 + 420.0 * t) * t) * popEnv * 0.35
            val bell = (0.62 * sin(2.0 * PI * base * t) +
                0.24 * sin(2.0 * PI * (base * 2.0) * t) * exp(-t * 14.0) +
                0.14 * sin(2.0 * PI * (base * 3.0) * t) * exp(-t * 22.0)) * bellEnv
            out[i] = clampSample((pop + bell) * 0.78)
        }
        return out
    }

    fun synthesizeTone(freqHz: Double, durationMs: Int): ShortArray {
        val count = ((SAMPLE_RATE * durationMs) / 1000).coerceAtLeast(1)
        val out = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toDouble() / SAMPLE_RATE
            val attack = 1.0 - exp(-t * 140.0)
            val decay = exp(-t * 7.8)
            val overtone = exp(-t * 18.0)
            val wave = 0.70 * sin(2.0 * PI * freqHz * t) +
                0.20 * sin(2.0 * PI * (freqHz * 2.0) * t) * overtone +
                0.10 * sin(2.0 * PI * (freqHz * 3.0) * t) * overtone
            out[i] = clampSample(wave * attack * decay * 0.65)
        }
        return out
    }

    fun synthesizeMelody(freqsHz: List<Double>, stepMs: Int = 85): ShortArray {
        if (freqsHz.isEmpty()) return ShortArray(0)
        val parts = freqsHz.map { synthesizeTone(it, stepMs) }
        val total = parts.sumOf { it.size }
        val out = ShortArray(total)
        var off = 0
        for (p in parts) {
            p.copyInto(out, off)
            off += p.size
        }
        return out
    }

    fun shortsToLittleEndianBytes(samples: ShortArray): ByteArray {
        val bytes = ByteArray(samples.size * 2)
        for (i in samples.indices) {
            val v = samples[i].toInt()
            bytes[i * 2] = (v and 0xFF).toByte()
            bytes[i * 2 + 1] = ((v shr 8) and 0xFF).toByte()
        }
        return bytes
    }

    fun encodeWavBytes(samples: ShortArray): ByteArray {
        val pcm = shortsToLittleEndianBytes(samples)
        val dataSize = pcm.size
        val wav = ByteArray(44 + dataSize)
        fun ascii(pos: Int, s: String) { for (i in s.indices) wav[pos + i] = s[i].code.toByte() }
        fun intLE(pos: Int, v: Int) {
            wav[pos] = (v and 0xFF).toByte()
            wav[pos + 1] = ((v ushr 8) and 0xFF).toByte()
            wav[pos + 2] = ((v ushr 16) and 0xFF).toByte()
            wav[pos + 3] = ((v ushr 24) and 0xFF).toByte()
        }
        fun shortLE(pos: Int, v: Int) {
            wav[pos] = (v and 0xFF).toByte()
            wav[pos + 1] = ((v ushr 8) and 0xFF).toByte()
        }
        ascii(0, "RIFF")
        intLE(4, 36 + dataSize)
        ascii(8, "WAVE")
        ascii(12, "fmt ")
        intLE(16, 16)
        shortLE(20, 1)
        shortLE(22, 1)
        intLE(24, SAMPLE_RATE)
        intLE(28, SAMPLE_RATE * 2)
        shortLE(32, 2)
        shortLE(34, 16)
        ascii(36, "data")
        intLE(40, dataSize)
        pcm.copyInto(wav, 44)
        return wav
    }

    // ==================== 2. 4-LAYER STUDIO SOUNDTRACK SYNTHESIZER (WITH REVERB TAIL) ====================

    /**
     * 8 lush 4-layer procedural game-genre soundtracks (12-second seamless offline loops):
     * Layer 1: Warm Sub-Bass root groove
     * Layer 2: Lush detuned stereo-warm chord pad
     * Layer 3: Expressive FM/Bell/Harp/Marimba/Rhodes lead melody
     * Layer 4: Subtle brushed percussion groove (soft shaker/kick where genre fits)
     * + Lightweight multi-tap studio reverb tail so music sounds warm & musical — never beepy!
     */
    fun synthesizeGameTheme(profile: GameMusicProfile): ShortArray {
        val durationSec = 12.0
        val total = (SAMPLE_RATE * durationSec).toInt()
        val dry = DoubleArray(total)

        val chords: List<DoubleArray>
        val bassRoots: DoubleArray
        val melody: DoubleArray
        val tempoStepSec: Double
        val padWeight: Double
        val leadWeight: Double
        val bassWeight: Double
        val grooveWeight: Double
        val fmIndex: Double
        val leadDecay: Double
        val masterGain: Double

        when (profile) {
            GameMusicProfile.CANDY_SPARKLE -> {
                // Upbeat playful marimba & celesta pop (C - G - Am - F)
                chords = listOf(
                    doubleArrayOf(261.63, 329.63, 392.00, 523.25),
                    doubleArrayOf(196.00, 246.94, 293.66, 392.00),
                    doubleArrayOf(220.00, 261.63, 329.63, 440.00),
                    doubleArrayOf(174.61, 220.00, 261.63, 349.23)
                )
                bassRoots = doubleArrayOf(130.81, 98.00, 110.00, 87.31)
                melody = doubleArrayOf(
                    523.25, 659.25, 783.99, 659.25, 880.00, 783.99, 659.25, 587.33,
                    523.25, 659.25, 783.99, 1046.50, 880.00, 783.99, 659.25, 523.25,
                    659.25, 783.99, 880.00, 783.99, 659.25, 587.33, 523.25, 587.33
                )
                tempoStepSec = 0.5; padWeight = 0.34; leadWeight = 0.42; bassWeight = 0.28; grooveWeight = 0.14
                fmIndex = 0.45; leadDecay = 5.5; masterGain = 0.22
            }
            GameMusicProfile.ROYAL_TABLETOP -> {
                // Warm parlor acoustic harp & cello (D - A - Bm - G) for Ludo, Chess, Snakes & Checkers
                chords = listOf(
                    doubleArrayOf(146.83, 220.00, 293.66, 369.99),
                    doubleArrayOf(110.00, 164.81, 220.00, 277.18),
                    doubleArrayOf(123.47, 185.00, 246.94, 293.66),
                    doubleArrayOf(98.00, 196.00, 246.94, 293.66)
                )
                bassRoots = doubleArrayOf(73.42, 55.00, 61.74, 98.00)
                melody = doubleArrayOf(
                    587.33, 493.88, 440.00, 587.33, 554.37, 440.00, 369.99, 440.00,
                    493.88, 587.33, 659.25, 587.33, 493.88, 440.00, 392.00, 440.00,
                    587.33, 659.25, 739.99, 659.25, 587.33, 493.88, 440.00, 0.0
                )
                tempoStepSec = 0.5; padWeight = 0.46; leadWeight = 0.36; bassWeight = 0.30; grooveWeight = 0.06
                fmIndex = 0.28; leadDecay = 3.8; masterGain = 0.21
            }
            GameMusicProfile.LOGIC_LOFI -> {
                // Warm Rhodes lo-fi studio chords (Cmaj9 - Am9 - Fmaj7 - G6) for Sudoku, 2048, Nonograms
                chords = listOf(
                    doubleArrayOf(130.81, 196.00, 246.94, 293.66, 329.63),
                    doubleArrayOf(110.00, 164.81, 220.00, 246.94, 261.63),
                    doubleArrayOf(87.31, 174.61, 220.00, 261.63, 329.63),
                    doubleArrayOf(98.00, 196.00, 246.94, 293.66, 329.63)
                )
                bassRoots = doubleArrayOf(65.41, 55.00, 87.31, 98.00)
                melody = doubleArrayOf(
                    523.25, 0.0, 659.25, 587.33, 493.88, 0.0, 523.25, 659.25,
                    783.99, 0.0, 659.25, 587.33, 523.25, 0.0, 440.00, 523.25,
                    587.33, 493.88, 392.00, 0.0, 440.00, 523.25, 493.88, 0.0
                )
                tempoStepSec = 0.5; padWeight = 0.52; leadWeight = 0.30; bassWeight = 0.30; grooveWeight = 0.10
                fmIndex = 0.22; leadDecay = 3.2; masterGain = 0.20
            }
            GameMusicProfile.WORD_CAFE -> {
                // Warm acoustic guitar / kalimba coffeehouse (Fmaj7 - Cmaj7 - Dm7 - Cmaj7)
                chords = listOf(
                    doubleArrayOf(174.61, 220.00, 261.63, 329.63),
                    doubleArrayOf(130.81, 196.00, 246.94, 329.63),
                    doubleArrayOf(146.83, 220.00, 261.63, 349.23),
                    doubleArrayOf(130.81, 196.00, 246.94, 329.63)
                )
                bassRoots = doubleArrayOf(87.31, 65.41, 73.42, 65.41)
                melody = doubleArrayOf(
                    440.00, 523.25, 587.33, 523.25, 493.88, 392.00, 440.00, 0.0,
                    587.33, 523.25, 440.00, 349.23, 392.00, 440.00, 523.25, 0.0,
                    440.00, 523.25, 659.25, 587.33, 523.25, 440.00, 392.00, 0.0
                )
                tempoStepSec = 0.5; padWeight = 0.45; leadWeight = 0.35; bassWeight = 0.28; grooveWeight = 0.08
                fmIndex = 0.25; leadDecay = 4.0; masterGain = 0.20
            }
            GameMusicProfile.CASINO_VELVET -> {
                // Smooth velvet club lounge jazz (Dm9 - G13 - Cmaj9 - A7) for 8-Ball Pool, Solitaire, Blackjack
                chords = listOf(
                    doubleArrayOf(146.83, 174.61, 220.00, 261.63, 329.63),
                    doubleArrayOf(98.00, 174.61, 246.94, 329.63),
                    doubleArrayOf(130.81, 196.00, 246.94, 293.66),
                    doubleArrayOf(110.00, 164.81, 196.00, 277.18)
                )
                bassRoots = doubleArrayOf(73.42, 98.00, 65.41, 55.00)
                melody = doubleArrayOf(
                    329.63, 392.00, 440.00, 0.0, 523.25, 493.88, 440.00, 392.00,
                    329.63, 0.0, 293.66, 329.63, 392.00, 493.88, 440.00, 0.0,
                    392.00, 329.63, 293.66, 329.63, 440.00, 392.00, 329.63, 0.0
                )
                tempoStepSec = 0.5; padWeight = 0.54; leadWeight = 0.28; bassWeight = 0.34; grooveWeight = 0.12
                fmIndex = 0.18; leadDecay = 3.0; masterGain = 0.20
            }
            GameMusicProfile.ARCADE_PULSE -> {
                // Crisp modern synthwave pulse (Am - F - C - G) for Air Hockey, Breakout, Star Blaster
                chords = listOf(
                    doubleArrayOf(110.00, 220.00, 261.63, 329.63),
                    doubleArrayOf(87.31, 174.61, 220.00, 261.63),
                    doubleArrayOf(130.81, 196.00, 261.63, 329.63),
                    doubleArrayOf(98.00, 196.00, 246.94, 293.66)
                )
                bassRoots = doubleArrayOf(55.00, 87.31, 65.41, 98.00)
                melody = doubleArrayOf(
                    440.00, 523.25, 659.25, 523.25, 440.00, 659.25, 783.99, 659.25,
                    523.25, 659.25, 783.99, 880.00, 783.99, 659.25, 587.33, 493.88,
                    440.00, 523.25, 659.25, 783.99, 659.25, 587.33, 523.25, 493.88
                )
                tempoStepSec = 0.25; padWeight = 0.36; leadWeight = 0.42; bassWeight = 0.34; grooveWeight = 0.18
                fmIndex = 0.55; leadDecay = 6.5; masterGain = 0.21
            }
            GameMusicProfile.BRAIN_FOCUS -> {
                // Crisp minimal focus marimba (Em - C - G - D)
                chords = listOf(
                    doubleArrayOf(164.81, 196.00, 246.94),
                    doubleArrayOf(130.81, 196.00, 261.63),
                    doubleArrayOf(196.00, 246.94, 293.66),
                    doubleArrayOf(146.83, 220.00, 293.66)
                )
                bassRoots = doubleArrayOf(82.41, 65.41, 98.00, 73.42)
                melody = doubleArrayOf(
                    659.25, 493.88, 587.33, 0.0, 523.25, 659.25, 587.33, 523.25,
                    587.33, 659.25, 783.99, 0.0, 587.33, 493.88, 440.00, 493.88,
                    523.25, 587.33, 659.25, 587.33, 493.88, 440.00, 392.00, 0.0
                )
                tempoStepSec = 0.5; padWeight = 0.44; leadWeight = 0.36; bassWeight = 0.26; grooveWeight = 0.10
                fmIndex = 0.32; leadDecay = 5.2; masterGain = 0.20
            }
            GameMusicProfile.ZEN_SPA -> {
                // Deep Tibetan singing bowl drone + spaced wind-chime harmonics
                chords = listOf(
                    doubleArrayOf(130.81, 196.00, 261.63),
                    doubleArrayOf(146.83, 220.00, 293.66),
                    doubleArrayOf(130.81, 196.00, 329.63),
                    doubleArrayOf(110.00, 164.81, 261.63)
                )
                bassRoots = doubleArrayOf(65.41, 73.42, 65.41, 55.00)
                melody = doubleArrayOf(523.25, 0.0, 0.0, 659.25, 0.0, 0.0, 587.33, 0.0, 0.0, 783.99, 0.0, 0.0)
                tempoStepSec = 1.0; padWeight = 0.72; leadWeight = 0.24; bassWeight = 0.28; grooveWeight = 0.0
                fmIndex = 0.12; leadDecay = 1.6; masterGain = 0.19
            }
        }

        val chordLenSec = durationSec / chords.size
        val noise = FastNoise(99173 + profile.ordinal * 37)
        var brushHp = 0.0
        var lastNoise = 0.0

        for (i in 0 until total) {
            val t = i.toDouble() / SAMPLE_RATE
            val chordIdx = ((t / chordLenSec).toInt()).coerceIn(0, chords.lastIndex)
            val ct = t - chordIdx * chordLenSec

            // Layer 1: Warm Sub-Bass (gentle breathing envelope)
            val bassF = bassRoots[chordIdx]
            val beatT = t % 1.0
            val bassEnv = (1.0 - exp(-beatT * 28.0)) * exp(-beatT * 1.4)
            val bass = (0.78 * sin(2.0 * PI * bassF * t) + 0.22 * sin(2.0 * PI * bassF * 2.0 * t)) * bassEnv * bassWeight

            // Layer 2: Lush detuned stereo-warm chord pad
            val padEnv = (1.0 - exp(-ct * 2.6)) * exp(-ct * 0.22)
            var pad = 0.0
            val freqs = chords[chordIdx]
            for (k in freqs.indices) {
                val f = freqs[k]
                pad += (sin(2.0 * PI * f * t) + 0.35 * sin(2.0 * PI * (f * 1.003) * t)) * (if (k == 0) 0.22 else 0.13)
            }
            pad *= padEnv * padWeight

            // Layer 3: Expressive FM Electric Piano / Marimba / Harp lead
            val stepNum = (t / tempoStepSec).toInt()
            val stepIdx = stepNum % melody.size
            val nt = t - stepNum * tempoStepSec
            val leadF = melody[stepIdx]
            val lead = if (leadF > 1.0) {
                val env = (1.0 - exp(-nt * 95.0)) * exp(-nt * leadDecay)
                val mod = fmIndex * exp(-nt * (leadDecay * 1.8)) * sin(2.0 * PI * (leadF * 2.0) * nt)
                sin(2.0 * PI * leadF * nt + mod) * env * leadWeight
            } else 0.0

            // Layer 4: Subtle soft brushed shaker & warm pulse
            val n = noise.next()
            brushHp = 0.80 * (brushHp + n - lastNoise)
            lastNoise = n
            val groove = if (grooveWeight > 0.0) {
                val subBeat = t % 0.5
                val softKick = if (beatT < 0.12) sin(2.0 * PI * (95.0 * exp(-beatT * 22.0)) * beatT) * exp(-beatT * 26.0) * 0.55 else 0.0
                val shaker = brushHp * exp(-subBeat * 34.0) * 0.28
                (softKick + shaker) * grooveWeight
            } else 0.0

            dry[i] = (bass + pad + lead + groove) * masterGain
        }

        // Studio multi-tap reverb tail (4 prime-ish taps wrapped seamlessly for loop continuity!)
        val taps = intArrayOf(1103, 2389, 3917, 5641)
        val decays = doubleArrayOf(0.24, 0.18, 0.13, 0.08)
        val out = ShortArray(total)
        for (i in 0 until total) {
            var wet = dry[i]
            for (k in taps.indices) {
                val src = (i - taps[k] + total) % total
                wet += dry[src] * decays[k]
            }
            val t = i.toDouble() / SAMPLE_RATE
            val edgeFade = when {
                t < 0.08 -> t / 0.08
                t > durationSec - 0.08 -> (durationSec - t) / 0.08
                else -> 1.0
            }
            out[i] = clampSample(wet * edgeFade)
        }
        return out
    }

    /**
     * Fast linear-interpolation pitch & gain resampler for procedural foley variation:
     * - ±6% organic pitch jitter (0.94..1.06)
     * - ±10% volume variation (0.90..1.10)
     * - +1 semitone per combo streak via 2^(streak / 12.0)
     */
    fun resamplePitchAndGain(
        samples: ShortArray,
        pitchMultiplier: Double,
        gainMultiplier: Double = 1.0
    ): ShortArray {
        if (samples.isEmpty()) return samples
        val ratio = pitchMultiplier.coerceIn(0.65, 2.25)
        val outLen = (samples.size / ratio).toInt().coerceAtLeast(32)
        val out = ShortArray(outLen)
        val gain = gainMultiplier.coerceIn(0.25, 1.35)
        for (i in 0 until outLen) {
            val pos = i * ratio
            val idx = pos.toInt().coerceIn(0, samples.lastIndex)
            val next = (idx + 1).coerceAtMost(samples.lastIndex)
            val frac = pos - idx
            val interp = samples[idx] * (1.0 - frac) + samples[next] * frac
            val scaled = (interp * gain).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            out[i] = scaled.toShort()
        }
        return out
    }

    /**
     * Equal-power 1.5-second cross-fade bridge between two adaptive music stems.
     */
    fun crossfadeStemTransition(
        fromStem: ShortArray,
        toStem: ShortArray,
        fadeSec: Double = 1.5
    ): ShortArray {
        val fadeSamples = (SAMPLE_RATE * fadeSec).toInt().coerceIn(256, minOf(fromStem.size, toStem.size))
        val out = ShortArray(fadeSamples)
        for (i in 0 until fadeSamples) {
            val t = i.toDouble() / fadeSamples
            val fadeOut = cos(t * PI * 0.5)
            val fadeIn = sin(t * PI * 0.5)
            val mixed = fromStem[i] * fadeOut + toStem[i] * fadeIn
            out[i] = mixed.toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return out
    }

    /**
     * Layer 4 Track-3 Material Foley: Crisp graphite pencil scratch on textured cream paper.
     */
    fun synthesizePencilScratch(): ShortArray {
        val len = (SAMPLE_RATE * 0.085).toInt()
        val out = ShortArray(len)
        var rng = 0x51A3C2D1L
        var prev = 0.0
        for (i in 0 until len) {
            val t = i.toDouble() / SAMPLE_RATE
            val env = sin((i.toDouble() / len) * PI) * exp(-t * 14.0)
            rng = rng * 6364136223846793005L + 1442695040888963407L
            val white = ((rng ushr 33).toDouble() / Int.MAX_VALUE.toDouble()) - 1.0
            val hp = white - prev * 0.72
            prev = white
            val grain = sin(2.0 * PI * 2850.0 * t) * 0.22 + hp * 0.78
            out[i] = (grain * env * 0.34 * Short.MAX_VALUE).toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return out
    }

    /**
     * Layer 4 Track-3 Material Foley: High-Q polished marble/Go stone resonant click.
     */
    fun synthesizeMarbleStone(): ShortArray {
        val len = (SAMPLE_RATE * 0.095).toInt()
        val out = ShortArray(len)
        for (i in 0 until len) {
            val t = i.toDouble() / SAMPLE_RATE
            val click = sin(2.0 * PI * 2420.0 * t) * exp(-t * 58.0) * 0.55
            val ring = sin(2.0 * PI * 3680.0 * t) * exp(-t * 42.0) * 0.32
            val body = sin(2.0 * PI * 760.0 * t) * exp(-t * 70.0) * 0.28
            out[i] = ((click + ring + body) * 0.58 * Short.MAX_VALUE).toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return out
    }

    /**
     * Layer 4 Track-3 Material Foley: Punchy neon arcade synth impact with fast pitch drop.
     */
    fun synthesizeSynthHit(): ShortArray {
        val len = (SAMPLE_RATE * 0.11).toInt()
        val out = ShortArray(len)
        var phase = 0.0
        for (i in 0 until len) {
            val t = i.toDouble() / SAMPLE_RATE
            val freq = 620.0 * exp(-t * 16.0) + 140.0
            phase += 2.0 * PI * freq / SAMPLE_RATE
            val env = exp(-t * 28.0)
            val sig = (sin(phase) * 0.72 + sin(phase * 2.0) * 0.28) * env
            out[i] = (sig * 0.52 * Short.MAX_VALUE).toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return out
    }

    /**
     * Layer 2D Swipe-Paint Musical Ladder: Ascending pentatonic notes (C5 -> D5 -> E5 -> G5 -> A5 -> C6...).
     */
    fun synthesizePentatonicNote(stepIndex: Int): ShortArray {
        val scale = doubleArrayOf(523.25, 587.33, 659.25, 783.99, 880.0, 1046.50, 1174.66, 1318.51, 1567.98)
        val freq = scale[stepIndex.coerceIn(0, scale.lastIndex)]
        val len = (SAMPLE_RATE * 0.14).toInt()
        val out = ShortArray(len)
        for (i in 0 until len) {
            val t = i.toDouble() / SAMPLE_RATE
            val env = (1.0 - exp(-t * 160.0)) * exp(-t * 19.0)
            val bell = sin(2.0 * PI * freq * t) * 0.75 + sin(2.0 * PI * freq * 2.0 * t) * 0.25 * exp(-t * 12.0)
            out[i] = (bell * env * 0.42 * Short.MAX_VALUE).toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return out
    }

    /**
     * Layer 4 Track-1: Procedural Ambient Room-Tone Looping Bed (4 seconds, zero external audio assets!).
     * Blends softly underneath the adaptive music stem to give each genre authentic room presence.
     */
    fun synthesizeAmbientBed(bed: AmbientBedId, durationSec: Double = 4.0): ShortArray {
        val len = (SAMPLE_RATE * durationSec).toInt().coerceAtLeast(1024)
        val out = ShortArray(len)
        if (bed == AmbientBedId.NONE) return out
        var rng = (bed.ordinal.toLong() + 1L) * 0x2545F4914F6CDD1DL
        var lp = 0.0
        var lp2 = 0.0
        for (i in 0 until len) {
            val t = i.toDouble() / SAMPLE_RATE
            rng = rng * 6364136223846793005L + 1442695040888963407L
            val white = ((rng ushr 33).toDouble() / Int.MAX_VALUE.toDouble()) - 1.0
            // Smooth crossfade envelope at loop boundaries for seamless looping
            val edgeEnv = when {
                i < 1024 -> i / 1024.0
                i > len - 1024 -> (len - i) / 1024.0
                else -> 1.0
            }
            val sample = when (bed) {
                AmbientBedId.CAFE_MURMUR -> {
                    lp += (white - lp) * 0.045
                    lp2 += (lp - lp2) * 0.03
                    val swell = 0.7 + 0.3 * sin(2.0 * PI * 0.35 * t)
                    lp2 * 0.16 * swell
                }
                AmbientBedId.ARCADE_HUM -> {
                    lp += (white - lp) * 0.08
                    val hum = sin(2.0 * PI * 60.0 * t) * 0.055 + sin(2.0 * PI * 120.0 * t) * 0.032
                    hum + lp * 0.04
                }
                AmbientBedId.RAIN_VINYL -> {
                    lp += (white - lp) * 0.14
                    val crackle = if ((rng and 0x1FFFL) == 0L) 0.12 else 0.0
                    lp * 0.11 + crackle
                }
                AmbientBedId.QUIET_LIBRARY -> {
                    lp += (white - lp) * 0.025
                    lp * 0.07
                }
                AmbientBedId.PARLOR_CLOCK -> {
                    lp += (white - lp) * 0.03
                    val beatPhase = t - kotlin.math.floor(t)
                    val tick = if (beatPhase < 0.015) sin(2.0 * PI * 1450.0 * beatPhase) * exp(-beatPhase * 220.0) * 0.10 else 0.0
                    lp * 0.06 + tick
                }
                AmbientBedId.NONE -> 0.0
            }
            out[i] = (sample * edgeEnv * Short.MAX_VALUE).toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return out
    }

    /**
     * Mixes Track 1 (Ambient Room Tone Bed) beneath Track 2 (Adaptive Music Stem) into one unified playback buffer.
     */
    fun mixMusicWithAmbientBed(musicStem: ShortArray, ambientBed: ShortArray, bedGain: Double = 0.30): ShortArray {
        if (ambientBed.isEmpty()) return musicStem
        val out = ShortArray(musicStem.size)
        for (i in musicStem.indices) {
            val mixed = musicStem[i] * 0.90 + ambientBed[i % ambientBed.size] * bedGain
            out[i] = mixed.toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return out
    }

    /**
     * Backward-compatible 12-second ambient lounge loop.
     */
    fun synthesizeAmbientMusicLoop(): ShortArray = synthesizeGameTheme(GameMusicProfile.LOGIC_LOFI)
}

enum class GameMusicProfile(val id: String, val label: String) {
    CANDY_SPARKLE("candy_sparkle", "Sparkle Pop"),
    ROYAL_TABLETOP("royal_tabletop", "Royal Parlor"),
    LOGIC_LOFI("logic_lofi", "Studio Lo-Fi"),
    WORD_CAFE("word_cafe", "Acoustic Cafe"),
    CASINO_VELVET("casino_velvet", "Velvet Lounge"),
    ARCADE_PULSE("arcade_pulse", "Arcade Synth"),
    BRAIN_FOCUS("brain_focus", "Focus Marimba"),
    ZEN_SPA("zen_spa", "Zen Bowls")
}
