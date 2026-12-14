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
     * Warm, calm 12-second seamless offline lounge loop (Cmaj9 -> Am9 -> Fmaj7 -> G6)
     * with soft velvet sine chords & gentle kalimba top notes — zero APK asset bloat.
     */
    fun synthesizeAmbientMusicLoop(): ShortArray {
        val durationSec = 12.0
        val total = (SAMPLE_RATE * durationSec).toInt()
        val out = ShortArray(total)
        val chords = listOf(
            doubleArrayOf(130.81, 196.00, 246.94, 293.66, 329.63), // Cmaj9
            doubleArrayOf(110.00, 164.81, 220.00, 246.94, 261.63), // Am9
            doubleArrayOf(87.31, 174.61, 220.00, 261.63, 329.63),  // Fmaj7
            doubleArrayOf(98.00, 196.00, 246.94, 293.66, 329.63)   // G6
        )
        val melodyNotes = doubleArrayOf(
            523.25, 659.25, 587.33, 493.88,
            523.25, 659.25, 783.99, 659.25,
            587.33, 523.25, 440.00, 523.25,
            587.33, 493.88, 392.00, 440.00
        )
        val chordLenSec = 3.0
        val noteLenSec = 0.75
        val masterGain = 3100.0

        for (i in 0 until total) {
            val t = i.toDouble() / SAMPLE_RATE
            val chordIdx = ((t / chordLenSec).toInt()).coerceIn(0, chords.lastIndex)
            val ct = t - chordIdx * chordLenSec
            // Smooth pad envelope across each 3-second bar
            val padEnv = (1.0 - exp(-ct * 3.5)) * exp(-ct * 0.28)
            var pad = 0.0
            val freqs = chords[chordIdx]
            for (k in freqs.indices) {
                pad += sin(2.0 * PI * freqs[k] * t) * (if (k == 0) 0.28 else 0.16)
            }
            // Gentle plucked kalimba note every 0.75s
            val noteIdx = ((t / noteLenSec).toInt()).coerceIn(0, melodyNotes.lastIndex)
            val nt = t - noteIdx * noteLenSec
            val pluckFreq = melodyNotes[noteIdx]
            val pluckEnv = (1.0 - exp(-nt * 55.0)) * exp(-nt * 3.8)
            val pluck = (0.78 * sin(2.0 * PI * pluckFreq * nt) +
                0.22 * sin(2.0 * PI * pluckFreq * 2.0 * nt) * exp(-nt * 9.0)) * pluckEnv * 0.36

            // Seamless 120ms fade at exact loop boundaries so loop never clicks
            val edgeFade = when {
                t < 0.12 -> t / 0.12
                t > durationSec - 0.12 -> (durationSec - t) / 0.12
                else -> 1.0
            }
            val sample = ((pad * padEnv * 0.65 + pluck) * edgeFade * masterGain).toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            out[i] = sample.toShort()
        }
        return out
    }
}
