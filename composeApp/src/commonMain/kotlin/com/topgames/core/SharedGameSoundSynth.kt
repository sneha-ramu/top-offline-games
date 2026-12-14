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
}
