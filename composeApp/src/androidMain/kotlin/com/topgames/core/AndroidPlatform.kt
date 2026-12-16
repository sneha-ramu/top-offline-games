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
            writeAtomically(File(ctx.filesDir, "top_offline_games_config.json"), json)
        }
    }

    private fun slotDir(): File? = AndroidVaultContext.appContext?.let { File(it.filesDir, "saved_games") }

    /** Write to a temp file then rename, so a kill mid-write can never leave a half-written save. */
    private fun writeAtomically(target: File, text: String) {
        val tmp = File(target.parentFile, target.name + ".tmp")
        tmp.writeText(text)
        if (!tmp.renameTo(target)) {
            target.writeText(text)
            tmp.delete()
        }
    }

    actual fun loadSlot(key: String): String? = runCatching {
        slotDir()?.let { File(it, "$key.json") }?.takeIf { it.exists() }?.readText()
    }.getOrNull()

    actual fun saveSlot(key: String, json: String) {
        runCatching {
            val dir = slotDir() ?: return
            dir.mkdirs()
            writeAtomically(File(dir, "$key.json"), json)
        }
    }

    actual fun clearSlot(key: String) {
        runCatching { slotDir()?.let { File(it, "$key.json").delete() } }
    }

    actual fun listSlots(): Set<String> = runCatching {
        slotDir()?.listFiles()?.filter { it.name.endsWith(".json") }?.map { it.name.removeSuffix(".json") }?.toSet()
    }.getOrNull().orEmpty()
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
    @Volatile private var musicRunning: Boolean = false

    actual fun startAmbientMusic() = startGameMusic(GameMusicProfile.LOGIC_LOFI)

    actual fun startGameMusic(profile: GameMusicProfile) {
        synchronized(musicLock) {
            if (musicRunning && activeProfile == profile) return
            musicRunning = false
            runCatching {
                musicTrack?.stop()
                musicTrack?.release()
            }
            musicTrack = null
            activeProfile = profile
            musicRunning = true
        }
        thread(isDaemon = true, name = "VaultGameMusicStream") {
            runCatching {
                val samples = StudioAudioAssets.loadMusicStem(profile)
                if (samples.isEmpty()) return@thread
                val sr = SharedGameSoundSynth.SAMPLE_RATE
                val minBuf = AudioTrack.getMinBufferSize(
                    sr, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT
                ).coerceAtLeast(8192)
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
                    .setBufferSizeInBytes(minBuf * 2)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
                synchronized(musicLock) {
                    if (!musicRunning || activeProfile != profile) {
                        track.release()
                        return@thread
                    }
                    musicTrack = track
                }
                track.setVolume(0.95f)
                track.play()
                val chunkSamples = 2048
                var offset = 0
                while (musicRunning && activeProfile == profile) {
                    val count = minOf(chunkSamples, samples.size - offset)
                    val written = track.write(samples, offset, count)
                    if (written < 0) break
                    offset += count
                    if (offset >= samples.size) offset = 0
                }
                runCatching {
                    track.stop()
                    track.release()
                }
            }
        }
    }

    actual fun stopAmbientMusic() {
        synchronized(musicLock) {
            musicRunning = false
            runCatching {
                musicTrack?.pause()
                musicTrack?.flush()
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

actual fun currentHour(): Int = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)

actual fun currentEpochDay(): Long {
    val now = System.currentTimeMillis()
    val offset = java.util.TimeZone.getDefault().getOffset(now)
    return (now + offset) / 86_400_000L
}

actual fun currentEpochMillis(): Long = System.currentTimeMillis()

actual fun shareChallengeText(title: String, message: String): Boolean {
    val ctx = AndroidVaultContext.appContext ?: return false
    return runCatching {
        val sendIntent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(android.content.Intent.EXTRA_SUBJECT, title)
            putExtra(android.content.Intent.EXTRA_TEXT, message)
        }
        val chooser = android.content.Intent.createChooser(sendIntent, title).apply {
            addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        ctx.startActivity(chooser)
        true
    }.getOrDefault(false)
}

private object AndroidPraiseVoice {
    @Volatile private var tts: android.speech.tts.TextToSpeech? = null
    @Volatile private var ready: Boolean = false
    @Volatile private var pendingPhrase: String? = null
    private val lock = Any()

    fun speak(phrase: String) {
        val ctx = AndroidVaultContext.appContext ?: return
        runCatching {
            val engine = synchronized(lock) {
                var cur = tts
                if (cur == null) {
                    pendingPhrase = phrase
                    cur = android.speech.tts.TextToSpeech(ctx.applicationContext) { status ->
                        if (status == android.speech.tts.TextToSpeech.SUCCESS) {
                            runCatching {
                                tts?.language = java.util.Locale.US
                                tts?.setPitch(1.10f)
                                tts?.setSpeechRate(1.04f)
                                ready = true
                                pendingPhrase?.let { p ->
                                    pendingPhrase = null
                                    tts?.speak(p, android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, "sugar_praise")
                                }
                            }
                        }
                    }
                    tts = cur
                    return
                }
                cur
            }
            if (ready) {
                engine.speak(phrase, android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, "sugar_praise")
            } else {
                pendingPhrase = phrase
            }
        }
    }

    fun stop() {
        pendingPhrase = null
        runCatching { tts?.stop() }
    }
}

actual fun speakGamePraise(phrase: String) {
    AndroidPraiseVoice.speak(phrase)
}

actual fun stopGamePraise() {
    AndroidPraiseVoice.stop()
}
