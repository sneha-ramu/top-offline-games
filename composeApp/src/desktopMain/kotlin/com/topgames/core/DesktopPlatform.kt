package com.topgames.core

import java.io.File
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import kotlin.concurrent.thread

object DesktopVaultTestControl {
    @Volatile var inMemoryOnlyForTests: Boolean = false
    @Volatile var muteAudioForTests: Boolean = false
    private var cache: String? = null

    fun clearMemory() { cache = null }
    internal fun read(): String? = cache
    internal fun write(v: String) { cache = v }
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
}

actual class VaultSoundEngine actual constructor() {
    @Volatile private var musicClip: javax.sound.sampled.Clip? = null
    private val musicLock = Any()

    actual fun playTone(freqHz: Double, durationMs: Int) {
        if (DesktopVaultTestControl.muteAudioForTests) return
        thread(isDaemon = true) { playPcm(SharedGameSoundSynth.synthesizeTone(freqHz, durationMs)) }
    }

    actual fun playMelody(freqsHz: List<Double>, stepMs: Int) {
        if (DesktopVaultTestControl.muteAudioForTests) return
        thread(isDaemon = true) { playPcm(SharedGameSoundSynth.synthesizeMelody(freqsHz, stepMs)) }
    }

    actual fun playWin() {
        playMelody(SharedGameSoundSynth.WIN_FANFARE, 85)
    }

    actual fun playSamples(samples: ShortArray) {
        if (DesktopVaultTestControl.muteAudioForTests || samples.isEmpty()) return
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
                    val samples = SharedGameSoundSynth.synthesizeGameTheme(profile)
                    val bytes = SharedGameSoundSynth.shortsToLittleEndianBytes(samples)
                    val fmt = AudioFormat(SharedGameSoundSynth.SAMPLE_RATE.toFloat(), 16, 1, true, false)
                    val clip = AudioSystem.getClip()
                    clip.open(fmt, bytes, 0, bytes.size)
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
actual fun currentEpochMillis(): Long = System.currentTimeMillis()
