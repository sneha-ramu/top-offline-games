package com.topgames.core

import java.io.File
import java.util.concurrent.atomic.AtomicLong
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.FloatControl
import kotlin.concurrent.thread

object DesktopVaultTestControl {
    @Volatile var inMemoryOnlyForTests: Boolean = false
    @Volatile var muteAudioForTests: Boolean = false
    @Volatile var lastSharedChallenge: String? = null
    @Volatile var fixedHour: Int? = null
    private var cache: String? = null

    fun clearMemory() {
        cache = null
        slots.clear()
        lastSharedChallenge = null
    }
    internal fun read(): String? = cache
    internal fun write(v: String) { cache = v }
    internal val slots = mutableMapOf<String, String>()
}

actual object BundledAudioLoader {
    actual fun loadWavPcm(assetFileName: String): ShortArray? {
        val cl = Thread.currentThread().contextClassLoader ?: BundledAudioLoader::class.java.classLoader
        val cpPaths = listOf(
            "composeResources/topofflinegames.composeapp.generated.resources/files/audio/$assetFileName",
            "composeResources/top_offline_games.composeapp.generated.resources/files/audio/$assetFileName",
            "files/audio/$assetFileName"
        )
        for (p in cpPaths) {
            val stream = cl?.getResourceAsStream(p)
            if (stream != null) {
                val decoded = runCatching { stream.use { WavPcmDecoder.decode16BitMono(it.readBytes()) } }.getOrNull()
                if (decoded != null) return decoded
            }
        }
        val fsCandidates = listOf(
            File("src/commonMain/composeResources/files/audio/$assetFileName"),
            File("composeApp/src/commonMain/composeResources/files/audio/$assetFileName")
        )
        for (f in fsCandidates) {
            if (f.exists()) {
                val decoded = runCatching { WavPcmDecoder.decode16BitMono(f.readBytes()) }.getOrNull()
                if (decoded != null) return decoded
            }
        }
        return null
    }
}

actual class LocalVaultStorage actual constructor() {
    private val file: File
        get() = File(File(System.getProperty("user.home"), ".topofflinegames"), "config.json")

    actual fun loadConfigJson(): String? {
        if (DesktopVaultTestControl.inMemoryOnlyForTests) return DesktopVaultTestControl.read()
        return runCatching { if (file.exists()) file.readText() else null }.getOrNull()
    }

    actual fun saveConfigJson(json: String) {
        if (DesktopVaultTestControl.inMemoryOnlyForTests) {
            DesktopVaultTestControl.write(json)
            return
        }
        runCatching {
            file.parentFile?.mkdirs()
            file.writeText(json)
        }
    }

    private val slotDir: File
        get() = File(file.parentFile, "saved_games")

    actual fun loadSlot(key: String): String? {
        if (DesktopVaultTestControl.inMemoryOnlyForTests) return DesktopVaultTestControl.slots[key]
        return runCatching { File(slotDir, "$key.json").takeIf { it.exists() }?.readText() }.getOrNull()
    }

    actual fun saveSlot(key: String, json: String) {
        if (DesktopVaultTestControl.inMemoryOnlyForTests) {
            DesktopVaultTestControl.slots[key] = json
            return
        }
        runCatching {
            slotDir.mkdirs()
            File(slotDir, "$key.json").writeText(json)
        }
    }

    actual fun clearSlot(key: String) {
        if (DesktopVaultTestControl.inMemoryOnlyForTests) {
            DesktopVaultTestControl.slots.remove(key)
            return
        }
        runCatching { File(slotDir, "$key.json").delete() }
    }

    actual fun listSlots(): Set<String> {
        if (DesktopVaultTestControl.inMemoryOnlyForTests) return DesktopVaultTestControl.slots.keys.toSet()
        return runCatching {
            slotDir.listFiles()?.filter { it.name.endsWith(".json") }?.map { it.name.removeSuffix(".json") }?.toSet()
        }.getOrNull().orEmpty()
    }
}

actual class VaultSoundEngine actual constructor() {
    @Volatile private var musicClip: javax.sound.sampled.Clip? = null
    private val musicLock = Any()
    private val duckSeq = AtomicLong(0L)

    private fun setClipGainDb(clip: javax.sound.sampled.Clip?, db: Float) {
        if (clip == null) return
        runCatching {
            if (clip.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
                val ctrl = clip.getControl(FloatControl.Type.MASTER_GAIN) as FloatControl
                ctrl.value = db.coerceIn(ctrl.minimum, ctrl.maximum)
            }
        }
    }

    /**
     * Smoothly ducks background music by -6dB for 250ms whenever foley SFX trigger.
     */
    private fun duckMusicTemporarily() {
        val clip = musicClip ?: return
        val token = duckSeq.incrementAndGet()
        setClipGainDb(clip, -6.0f)
        thread(isDaemon = true, name = "DesktopMusicDuckRestore") {
            runCatching {
                Thread.sleep(210L)
                if (duckSeq.get() != token) return@thread
                setClipGainDb(musicClip, -2.5f)
                Thread.sleep(55L)
                if (duckSeq.get() != token) return@thread
                setClipGainDb(musicClip, 0.0f)
            }
        }
    }

    actual fun playTone(freqHz: Double, durationMs: Int) {
        if (DesktopVaultTestControl.muteAudioForTests) return
        duckMusicTemporarily()
        thread(isDaemon = true) { playPcm(SharedGameSoundSynth.synthesizeTone(freqHz, durationMs)) }
    }

    actual fun playMelody(freqsHz: List<Double>, stepMs: Int) {
        if (DesktopVaultTestControl.muteAudioForTests) return
        duckMusicTemporarily()
        thread(isDaemon = true) { playPcm(SharedGameSoundSynth.synthesizeMelody(freqsHz, stepMs)) }
    }

    actual fun playWin() {
        playMelody(SharedGameSoundSynth.WIN_FANFARE, 85)
    }

    actual fun playSamples(samples: ShortArray) {
        if (DesktopVaultTestControl.muteAudioForTests || samples.isEmpty()) return
        duckMusicTemporarily()
        thread(isDaemon = true) { playPcm(samples) }
    }

    @Volatile private var activeProfile: GameMusicProfile? = null

    actual fun startAmbientMusic() = startGameMusic(GameMusicProfile.LOGIC_LOFI)

    actual fun startGameMusic(profile: GameMusicProfile) {
        if (DesktopVaultTestControl.muteAudioForTests) return
        thread(isDaemon = true, name = "DesktopGameMusic") {
            synchronized(musicLock) {
                if (musicClip != null && activeProfile == profile) return@thread
                runCatching {
                    musicClip?.stop()
                    musicClip?.close()
                }
                musicClip = null
                activeProfile = profile
                runCatching {
                    val samples = StudioAudioAssets.loadMusicStem(profile)
                    val bytes = SharedGameSoundSynth.shortsToLittleEndianBytes(samples)
                    val fmt = AudioFormat(SharedGameSoundSynth.SAMPLE_RATE.toFloat(), 16, 1, true, false)
                    val clip = AudioSystem.getClip()
                    clip.open(fmt, bytes, 0, bytes.size)
                    setClipGainDb(clip, 0.0f)
                    clip.loop(javax.sound.sampled.Clip.LOOP_CONTINUOUSLY)
                    musicClip = clip
                }
            }
        }
    }

    actual fun stopAmbientMusic() {
        synchronized(musicLock) {
            runCatching {
                musicClip?.stop()
                musicClip?.close()
            }
            musicClip = null
            activeProfile = null
        }
    }

    private fun playPcm(samples: ShortArray) {
        if (samples.isEmpty()) return
        runCatching {
            val fmt = AudioFormat(SharedGameSoundSynth.SAMPLE_RATE.toFloat(), 16, 1, true, false)
            val line = AudioSystem.getSourceDataLine(fmt)
            line.open(fmt)
            line.start()
            val bytes = SharedGameSoundSynth.shortsToLittleEndianBytes(samples)
            line.write(bytes, 0, bytes.size)
            line.drain()
            line.close()
        }
    }
}

actual fun currentEpochDay(): Long = java.time.LocalDate.now().toEpochDay()
actual fun currentHour(): Int = DesktopVaultTestControl.fixedHour ?: java.time.LocalTime.now().hour
actual fun currentEpochMillis(): Long = System.currentTimeMillis()

actual fun shareChallengeText(title: String, message: String): Boolean {
    DesktopVaultTestControl.lastSharedChallenge = message
    if (DesktopVaultTestControl.inMemoryOnlyForTests) return true
    return runCatching {
        val selection = java.awt.datatransfer.StringSelection(message)
        java.awt.Toolkit.getDefaultToolkit().systemClipboard.setContents(selection, selection)
        true
    }.getOrDefault(false)
}

actual fun speakGamePraise(phrase: String) {
    // Silent on headless desktop tests; no-op
}

actual fun stopGamePraise() {}
