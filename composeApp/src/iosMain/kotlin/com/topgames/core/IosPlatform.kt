package com.topgames.core

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Foundation.NSData
import platform.Foundation.NSDate
import platform.Foundation.NSUserDefaults
import platform.Foundation.create

actual class LocalVaultStorage actual constructor() {
    private val key = "top_offline_games_config_json"
    actual fun loadConfigJson(): String? = NSUserDefaults.standardUserDefaults.stringForKey(key)
    actual fun saveConfigJson(json: String) {
        NSUserDefaults.standardUserDefaults.setObject(json, forKey = key)
    }
}

@OptIn(ExperimentalForeignApi::class)
actual class VaultSoundEngine actual constructor() {
    private var activePlayer: platform.AVFAudio.AVAudioPlayer? = null
    private var musicPlayer: platform.AVFAudio.AVAudioPlayer? = null

    actual fun playTone(freqHz: Double, durationMs: Int) {
        playWav(SharedGameSoundSynth.encodeWavBytes(SharedGameSoundSynth.synthesizeTone(freqHz, durationMs)))
    }

    actual fun playMelody(freqsHz: List<Double>, stepMs: Int) {
        playWav(SharedGameSoundSynth.encodeWavBytes(SharedGameSoundSynth.synthesizeMelody(freqsHz, stepMs)))
    }

    actual fun playWin() {
        playMelody(SharedGameSoundSynth.WIN_FANFARE, 85)
    }

    actual fun playSamples(samples: ShortArray) {
        if (samples.isEmpty()) return
        playWav(SharedGameSoundSynth.encodeWavBytes(samples))
    }

    private var activeProfile: GameMusicProfile? = null

    actual fun startAmbientMusic() = startGameMusic(GameMusicProfile.LOGIC_LOFI)

    actual fun startGameMusic(profile: GameMusicProfile) {
        if (musicPlayer != null && activeProfile == profile) return
        runCatching { musicPlayer?.stop() }
        musicPlayer = null
        activeProfile = profile
        val wav = SharedGameSoundSynth.encodeWavBytes(SharedGameSoundSynth.synthesizeGameTheme(profile))
        runCatching {
            wav.usePinned { pinned ->
                val data = NSData.create(bytes = pinned.addressOf(0), length = wav.size.toULong())
                val player = platform.AVFAudio.AVAudioPlayer(data = data, error = null)
                player.numberOfLoops = -1
                player.volume = 0.65f
                player.prepareToPlay()
                player.play()
                musicPlayer = player
            }
        }
    }

    actual fun stopAmbientMusic() {
        runCatching { musicPlayer?.stop() }
        musicPlayer = null
        activeProfile = null
    }

    private fun playWav(wav: ByteArray) {
        if (wav.isEmpty()) return
        runCatching {
            wav.usePinned { pinned ->
                val data = NSData.create(bytes = pinned.addressOf(0), length = wav.size.toULong())
                val player = platform.AVFAudio.AVAudioPlayer(data = data, error = null)
                activePlayer = player
                player.prepareToPlay()
                player.play()
            }
        }
    }
}

actual fun currentEpochDay(): Long = (NSDate().timeIntervalSince1970 / 86400.0).toLong()
actual fun currentEpochMillis(): Long = (NSDate().timeIntervalSince1970 * 1000.0).toLong()
