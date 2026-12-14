package com.topgames.core

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Shared cross-platform tactile audio synthesizer (wood chess clack, crisp tile chime,
 * card flick, soft error thud, and win fanfare) — 100% identical across Android, iOS & Desktop.
 */
object SharedGameSoundSynth {
    const val SAMPLE_RATE = 22050
    const val GAIN = 13500.0

    val WIN_FANFARE = listOf(523.25, 659.25, 783.99, 1046.50)

    fun synthesizeTone(freqHz: Double, durationMs: Int): ShortArray {
        val count = ((SAMPLE_RATE * durationMs) / 1000).coerceAtLeast(1)
        val out = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toDouble() / SAMPLE_RATE
            val attack = 1.0 - exp(-t * 140.0)
            val decay = exp(-t * 8.5)
            val overtone = exp(-t * 22.0)
            val wave = 0.74 * sin(2.0 * PI * freqHz * t) +
                0.18 * sin(2.0 * PI * (freqHz * 2.0) * t) * overtone +
                0.08 * sin(2.0 * PI * (freqHz * 3.0) * t) * overtone
            val v = (wave * attack * decay * GAIN).toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            out[i] = v.toShort()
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

    /**
     * 8 distinct procedural game-genre music loops (8–12 s seamless offline loops).
     * Menus stay peacefully silent; entering any game plays its matching soundtrack
     * (globally toggleable with the Music button).
     */
    fun synthesizeGameTheme(profile: GameMusicProfile): ShortArray {
        val durationSec = 8.0
        val total = (SAMPLE_RATE * durationSec).toInt()
        val out = ShortArray(total)

        val chords: List<DoubleArray>
        val melody: DoubleArray
        val tempoStepSec: Double
        val padWeight: Double
        val pluckWeight: Double
        val overtoneDecay: Double
        val masterGain: Double

        when (profile) {
            GameMusicProfile.CANDY_SPARKLE -> {
                // Bright upbeat marimba pop (C - G - Am - F) like Candy Crush / Match-3
                chords = listOf(
                    doubleArrayOf(261.63, 329.63, 392.00),
                    doubleArrayOf(196.00, 246.94, 293.66),
                    doubleArrayOf(220.00, 261.63, 329.63),
                    doubleArrayOf(174.61, 220.00, 261.63)
                )
                melody = doubleArrayOf(
                    523.25, 659.25, 783.99, 659.25, 880.00, 783.99, 659.25, 587.33,
                    523.25, 659.25, 783.99, 1046.50, 880.00, 783.99, 659.25, 523.25
                )
                tempoStepSec = 0.5; padWeight = 0.42; pluckWeight = 0.55; overtoneDecay = 12.0; masterGain = 3000.0
            }
            GameMusicProfile.ROYAL_TABLETOP -> {
                // Warm lute/harp parlor theme (D - A - Bm - G) for Chess, Ludo, Snakes & Checkers
                chords = listOf(
                    doubleArrayOf(146.83, 220.00, 293.66, 369.99),
                    doubleArrayOf(110.00, 164.81, 220.00, 277.18),
                    doubleArrayOf(123.47, 185.00, 246.94, 293.66),
                    doubleArrayOf(98.00, 196.00, 246.94, 293.66)
                )
                melody = doubleArrayOf(
                    587.33, 493.88, 440.00, 587.33, 554.37, 440.00, 369.99, 440.00,
                    493.88, 587.33, 659.25, 587.33, 493.88, 440.00, 392.00, 440.00
                )
                tempoStepSec = 0.5; padWeight = 0.58; pluckWeight = 0.40; overtoneDecay = 9.0; masterGain = 2800.0
            }
            GameMusicProfile.LOGIC_LOFI -> {
                // Calm Rhodes studio focus (Cmaj9 - Am9 - Fmaj7 - G6) for Sudoku, 2048, Nonograms
                chords = listOf(
                    doubleArrayOf(130.81, 196.00, 246.94, 329.63),
                    doubleArrayOf(110.00, 164.81, 220.00, 261.63),
                    doubleArrayOf(87.31, 174.61, 220.00, 261.63),
                    doubleArrayOf(98.00, 196.00, 246.94, 329.63)
                )
                melody = doubleArrayOf(
                    523.25, 659.25, 587.33, 493.88, 523.25, 659.25, 783.99, 659.25,
                    587.33, 523.25, 440.00, 523.25, 587.33, 493.88, 392.00, 440.00
                )
                tempoStepSec = 0.5; padWeight = 0.65; pluckWeight = 0.34; overtoneDecay = 10.0; masterGain = 2700.0
            }
            GameMusicProfile.WORD_CAFE -> {
                // Warm coffeehouse acoustic kalimba (Fmaj7 - Cmaj7 - Dm7 - Cmaj7)
                chords = listOf(
                    doubleArrayOf(174.61, 220.00, 261.63, 329.63),
                    doubleArrayOf(130.81, 196.00, 246.94, 329.63),
                    doubleArrayOf(146.83, 220.00, 261.63, 349.23),
                    doubleArrayOf(130.81, 196.00, 261.63, 329.63)
                )
                melody = doubleArrayOf(
                    440.00, 523.25, 587.33, 523.25, 493.88, 392.00, 440.00, 523.25,
                    587.33, 523.25, 440.00, 349.23, 392.00, 440.00, 523.25, 392.00
                )
                tempoStepSec = 0.5; padWeight = 0.56; pluckWeight = 0.42; overtoneDecay = 11.0; masterGain = 2750.0
            }
            GameMusicProfile.CASINO_VELVET -> {
                // Smooth velvet lounge jazz (Dm9 - G13 - Cmaj9 - A7) for Solitaire, Pool, Poker
                chords = listOf(
                    doubleArrayOf(146.83, 174.61, 220.00, 261.63, 329.63),
                    doubleArrayOf(98.00, 174.61, 246.94, 329.63),
                    doubleArrayOf(130.81, 196.00, 246.94, 293.66),
                    doubleArrayOf(110.00, 164.81, 196.00, 277.18)
                )
                melody = doubleArrayOf(
                    329.63, 392.00, 440.00, 523.25, 493.88, 440.00, 392.00, 329.63,
                    293.66, 329.63, 392.00, 493.88, 440.00, 392.00, 329.63, 277.18
                )
                tempoStepSec = 0.5; padWeight = 0.68; pluckWeight = 0.30; overtoneDecay = 8.0; masterGain = 2650.0
            }
            GameMusicProfile.ARCADE_PULSE -> {
                // Energetic retro-modern synth pulse (Am - F - C - G) for Air Hockey, Tank, Space, Breaker
                chords = listOf(
                    doubleArrayOf(110.00, 220.00, 261.63, 329.63),
                    doubleArrayOf(87.31, 174.61, 220.00, 261.63),
                    doubleArrayOf(130.81, 196.00, 261.63, 329.63),
                    doubleArrayOf(98.00, 196.00, 246.94, 293.66)
                )
                melody = doubleArrayOf(
                    440.00, 523.25, 659.25, 523.25, 440.00, 659.25, 783.99, 659.25,
                    523.25, 659.25, 783.99, 880.00, 783.99, 659.25, 587.33, 493.88
                )
                tempoStepSec = 0.25; padWeight = 0.44; pluckWeight = 0.58; overtoneDecay = 16.0; masterGain = 2900.0
            }
            GameMusicProfile.BRAIN_FOCUS -> {
                // Crisp rhythmic marimba tick-tock (Em - C - G - D) for Math, Stroop, Memory
                chords = listOf(
                    doubleArrayOf(164.81, 196.00, 246.94),
                    doubleArrayOf(130.81, 196.00, 261.63),
                    doubleArrayOf(196.00, 246.94, 293.66),
                    doubleArrayOf(146.83, 220.00, 293.66)
                )
                melody = doubleArrayOf(
                    659.25, 493.88, 587.33, 493.88, 523.25, 659.25, 587.33, 523.25,
                    587.33, 659.25, 783.99, 659.25, 587.33, 493.88, 440.00, 493.88
                )
                tempoStepSec = 0.5; padWeight = 0.48; pluckWeight = 0.48; overtoneDecay = 14.0; masterGain = 2650.0
            }
            GameMusicProfile.ZEN_SPA -> {
                // Deep Tibetan singing bowl drone + spaced pentatonic chimes for Antistress & Zen
                chords = listOf(
                    doubleArrayOf(130.81, 196.00, 261.63),
                    doubleArrayOf(146.83, 220.00, 293.66),
                    doubleArrayOf(130.81, 196.00, 329.63),
                    doubleArrayOf(110.00, 164.81, 261.63)
                )
                melody = doubleArrayOf(
                    523.25, 0.0, 659.25, 0.0, 587.33, 0.0, 783.99, 0.0
                )
                tempoStepSec = 1.0; padWeight = 0.80; pluckWeight = 0.28; overtoneDecay = 4.5; masterGain = 2400.0
            }
        }

        val chordLenSec = durationSec / chords.size
        for (i in 0 until total) {
            val t = i.toDouble() / SAMPLE_RATE
            val chordIdx = ((t / chordLenSec).toInt()).coerceIn(0, chords.lastIndex)
            val ct = t - chordIdx * chordLenSec
            val padEnv = (1.0 - exp(-ct * 4.0)) * exp(-ct * 0.35)
            var pad = 0.0
            val freqs = chords[chordIdx]
            for (k in freqs.indices) {
                pad += sin(2.0 * PI * freqs[k] * t) * (if (k == 0) 0.30 else 0.17)
            }

            val stepIdx = ((t / tempoStepSec).toInt()) % melody.size
            val nt = t - ((t / tempoStepSec).toInt()) * tempoStepSec
            val pluckFreq = melody[stepIdx]
            val pluck = if (pluckFreq > 1.0) {
                val pluckEnv = (1.0 - exp(-nt * 60.0)) * exp(-nt * (if (profile == GameMusicProfile.ZEN_SPA) 2.1 else 4.2))
                (0.76 * sin(2.0 * PI * pluckFreq * nt) +
                    0.24 * sin(2.0 * PI * pluckFreq * 2.0 * nt) * exp(-nt * overtoneDecay)) * pluckEnv * pluckWeight
            } else 0.0

            val edgeFade = when {
                t < 0.10 -> t / 0.10
                t > durationSec - 0.10 -> (durationSec - t) / 0.10
                else -> 1.0
            }
            val sample = ((pad * padEnv * padWeight + pluck) * edgeFade * masterGain).toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            out[i] = sample.toShort()
        }
        return out
    }

    /**
     * Backward-compatible 12-second ambient lounge loop (used in unit tests).
     */
    fun synthesizeAmbientMusicLoop(): ShortArray {
        val durationSec = 12.0
        val total = (SAMPLE_RATE * durationSec).toInt()
        val theme = synthesizeGameTheme(GameMusicProfile.LOGIC_LOFI)
        val out = ShortArray(total)
        for (i in 0 until total) out[i] = theme[i % theme.size]
        return out
    }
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
