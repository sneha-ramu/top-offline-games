package com.topgames.core

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.io.File
import kotlin.concurrent.thread

object AndroidVaultContext {
    @Volatile
    var appContext: Context? = null
}

actual class LocalVaultStorage actual constructor() {
    actual fun loadConfigJson(): String? {
        val ctx = AndroidVaultContext.appContext ?: return null
        return runCatching {
            val f = File(ctx.filesDir, "top_offline_games_config.json")
            if (f.exists()) f.readText() else null
        }.getOrNull()
    }

    actual fun saveConfigJson(json: String) {
        val ctx = AndroidVaultContext.appContext ?: return
        runCatching {
            File(ctx.filesDir, "top_offline_games_config.json").writeText(json)
        }
    }
}

actual class VaultSoundEngine actual constructor() {
    actual fun playTone(freqHz: Double, durationMs: Int) {
        thread(isDaemon = true) { playPcm(SharedGameSoundSynth.synthesizeTone(freqHz, durationMs)) }
    }

    actual fun playMelody(freqsHz: List<Double>, stepMs: Int) {
        thread(isDaemon = true) { playPcm(SharedGameSoundSynth.synthesizeMelody(freqsHz, stepMs)) }
    }

    actual fun playWin() {
        playMelody(SharedGameSoundSynth.WIN_FANFARE, 85)
    }

    private fun playPcm(samples: ShortArray) {
        if (samples.isEmpty()) return
        runCatching {
            val sr = SharedGameSoundSynth.SAMPLE_RATE
            val minBuf = AudioTrack.getMinBufferSize(
                sr, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(samples.size * 2)
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sr)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(minBuf)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            track.write(samples, 0, samples.size)
            track.play()
            val ms = ((samples.size * 1000L) / sr).coerceAtLeast(45L)
            Thread.sleep(ms + 30L)
            track.stop()
            track.release()
        }
    }
}

actual fun currentEpochDay(): Long {
    val now = System.currentTimeMillis()
    val offset = java.util.TimeZone.getDefault().getOffset(now)
    return (now + offset) / 86_400_000L
}

actual fun currentEpochMillis(): Long = System.currentTimeMillis()
