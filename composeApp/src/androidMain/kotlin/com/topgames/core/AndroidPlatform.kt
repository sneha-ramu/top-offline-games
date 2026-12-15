package com.topgames.core

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.io.File
import java.util.concurrent.atomic.AtomicLong
import kotlin.concurrent.thread

object AndroidVaultContext {
    @Volatile
    var appContext: Context? = null
}

actual object BundledAudioLoader {
    @Volatile
    private var cachedAudioDir: String? = null

    private fun resolveAudioAssetDir(ctx: Context): String? {
        cachedAudioDir?.let { return it }
        val candidates = listOf(
            "composeResources/topofflinegames.composeapp.generated.resources/files/audio",
            "composeResources/top_offline_games.composeapp.generated.resources/files/audio",
            "files/audio"
        )
        for (dir in candidates) {
            val list = runCatching { ctx.assets.list(dir) }.getOrNull()
            if (!list.isNullOrEmpty()) {
                cachedAudioDir = dir
                return dir
            }
        }
        // Dynamic scan under composeResources/
        val roots = runCatching { ctx.assets.list("composeResources") }.getOrNull().orEmpty()
        for (pkg in roots) {
            val dir = "composeResources/$pkg/files/audio"
            val list = runCatching { ctx.assets.list(dir) }.getOrNull()
            if (!list.isNullOrEmpty()) {
                cachedAudioDir = dir
                return dir
            }
        }
        return null
    }

    actual fun loadWavPcm(assetFileName: String): ShortArray? {
        val ctx = AndroidVaultContext.appContext ?: return null
        val dir = resolveAudioAssetDir(ctx) ?: return null
        return runCatching {
            ctx.assets.open("$dir/$assetFileName").use { stream ->
                WavPcmDecoder.decode16BitMono(stream.readBytes())
            }
        }.getOrNull()
    }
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
    @Volatile private var musicTrack: AudioTrack? = null
    private val musicLock = Any()
    private val duckSeq = AtomicLong(0L)

    /**
     * Automatically ducks active background music by -6dB (0.50x gain) for 250ms
     * whenever foley SFX trigger, then smoothly restores full warmth.
     */
    private fun duckMusicTemporarily() {
        val track = musicTrack ?: return
        val token = duckSeq.incrementAndGet()
        runCatching { track.setVolume(0.50f) }
        thread(isDaemon = true, name = "VaultMusicDuckRestore") {
            runCatching {
                Thread.sleep(210L)
                if (duckSeq.get() != token) return@thread
                musicTrack?.setVolume(0.76f)
                Thread.sleep(55L)
                if (duckSeq.get() != token) return@thread
                musicTrack?.setVolume(1.0f)
            }
        }
    }

    actual fun playTone(freqHz: Double, durationMs: Int) {
        duckMusicTemporarily()
        thread(isDaemon = true) { playPcm(SharedGameSoundSynth.synthesizeTone(freqHz, durationMs)) }
    }

    actual fun playMelody(freqsHz: List<Double>, stepMs: Int) {
        duckMusicTemporarily()
        thread(isDaemon = true) { playPcm(SharedGameSoundSynth.synthesizeMelody(freqsHz, stepMs)) }
    }

    actual fun playWin() {
        playMelody(SharedGameSoundSynth.WIN_FANFARE, 85)
    }

    actual fun playSamples(samples: ShortArray) {
        if (samples.isEmpty()) return
        duckMusicTemporarily()
        thread(isDaemon = true) { playPcm(samples) }
    }

    @Volatile private var activeProfile: GameMusicProfile? = null

    actual fun startAmbientMusic() = startGameMusic(GameMusicProfile.LOGIC_LOFI)

    actual fun startGameMusic(profile: GameMusicProfile) {
        thread(isDaemon = true, name = "VaultGameMusic") {
            synchronized(musicLock) {
                if (musicTrack != null && activeProfile == profile) return@thread
                runCatching {
                    musicTrack?.stop()
                    musicTrack?.release()
                }
                musicTrack = null
                activeProfile = profile
                runCatching {
                    val samples = StudioAudioAssets.loadMusicStem(profile)
                    val sr = SharedGameSoundSynth.SAMPLE_RATE
                    val bytesLen = samples.size * 2
                    val track = AudioTrack.Builder()
                        .setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_GAME)
                                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                                .build()
                        )
                        .setAudioFormat(
                            AudioFormat.Builder()
                                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                .setSampleRate(sr)
                                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                                .build()
                        )
                        .setBufferSizeInBytes(bytesLen)
                        .setTransferMode(AudioTrack.MODE_STATIC)
                        .build()
                    track.write(samples, 0, samples.size)
                    track.setLoopPoints(0, samples.size, -1)
                    track.setVolume(1.0f)
                    track.play()
                    musicTrack = track
                }
            }
        }
    }

    actual fun stopAmbientMusic() {
        synchronized(musicLock) {
            runCatching {
                musicTrack?.stop()
                musicTrack?.release()
            }
            musicTrack = null
            activeProfile = null
        }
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
