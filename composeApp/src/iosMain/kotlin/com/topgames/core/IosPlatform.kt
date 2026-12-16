package com.topgames.core

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Foundation.NSBundle
import platform.Foundation.NSData
import platform.Foundation.NSDate
import platform.Foundation.timeIntervalSince1970
import platform.Foundation.NSUserDefaults
import platform.Foundation.create
import platform.Foundation.dataWithContentsOfFile
import platform.posix.memcpy

@OptIn(ExperimentalForeignApi::class)
actual object BundledAudioLoader {
    actual fun loadWavPcm(assetFileName: String): ShortArray? {
        val baseName = assetFileName.substringBeforeLast('.')
        val ext = assetFileName.substringAfterLast('.', "wav")
        // Where the Compose resources plugin puts bundled files inside the app.
        val path = listOf("compose-resources/composeResources/topofflinegames.composeapp.generated.resources/files/audio", "compose-resources/files/audio", null)
            .firstNotNullOfOrNull { NSBundle.mainBundle.pathForResource(baseName, ofType = ext, inDirectory = it) } ?: return null
        val nsData = NSData.dataWithContentsOfFile(path) ?: return null
        val len = nsData.length.toInt()
        if (len < 44) return null
        val bytes = ByteArray(len)
        bytes.usePinned { pinned ->
            memcpy(pinned.addressOf(0), nsData.bytes, nsData.length)
        }
        return WavPcmDecoder.decode16BitMono(bytes)
    }
}

actual class LocalVaultStorage actual constructor() {
    private val key = "top_offline_games_config_json"
    actual fun loadConfigJson(): String? = NSUserDefaults.standardUserDefaults.stringForKey(key)
    actual fun saveConfigJson(json: String) {
        NSUserDefaults.standardUserDefaults.setObject(json, forKey = key)
    }

    private val slotPrefix = "saved_game_"
    actual fun loadSlot(key: String): String? = NSUserDefaults.standardUserDefaults.stringForKey(slotPrefix + key)
    actual fun saveSlot(key: String, json: String) {
        NSUserDefaults.standardUserDefaults.setObject(json, forKey = slotPrefix + key)
    }
    actual fun clearSlot(key: String) {
        NSUserDefaults.standardUserDefaults.removeObjectForKey(slotPrefix + key)
    }
    actual fun listSlots(): Set<String> =
        NSUserDefaults.standardUserDefaults.dictionaryRepresentation().keys
            .mapNotNull { it as? String }
            .filter { it.startsWith(slotPrefix) }
            .map { it.removePrefix(slotPrefix) }
            .toSet()
}

@OptIn(ExperimentalForeignApi::class)
actual class VaultSoundEngine actual constructor() {
    /** Sounds still ringing. Several can play at once, like pieces landing one after the other. */
    private val ringing = ArrayList<platform.AVFAudio.AVAudioPlayer>()
    private var musicPlayer: platform.AVFAudio.AVAudioPlayer? = null

    init {
        // Plays along with the player's own music and stays quiet when the phone is on silent.
        runCatching { platform.AVFAudio.AVAudioSession.sharedInstance().setCategory(platform.AVFAudio.AVAudioSessionCategoryAmbient, error = null) }
    }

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
        val wav = SharedGameSoundSynth.encodeWavBytes(StudioAudioAssets.loadMusicStem(profile))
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
                ringing.removeAll { !it.playing }
                if (ringing.size >= 12) ringing.removeAt(0).stop()
                ringing += player
                player.prepareToPlay()
                player.play()
            }
        }
    }
}

actual fun currentHour(): Int =
    platform.Foundation.NSCalendar.currentCalendar.component(platform.Foundation.NSCalendarUnitHour, fromDate = NSDate()).toInt()

actual fun currentEpochDay(): Long = (NSDate().timeIntervalSince1970 / 86400.0).toLong()
actual fun currentEpochMillis(): Long = (NSDate().timeIntervalSince1970 * 1000.0).toLong()

actual fun shareChallengeText(title: String, message: String): Boolean {
    return runCatching {
        platform.UIKit.UIPasteboard.generalPasteboard.string = message
        val rootVc = platform.UIKit.UIApplication.sharedApplication.keyWindow?.rootViewController
        if (rootVc != null) {
            val activityVc = platform.UIKit.UIActivityViewController(
                activityItems = listOf(message),
                applicationActivities = null
            )
            rootVc.presentViewController(activityVc, animated = true, completion = null)
        }
        true
    }.getOrDefault(false)
}

private val iosPraiseSynth by lazy { platform.AVFAudio.AVSpeechSynthesizer() }

actual fun speakGamePraise(phrase: String) {
    runCatching {
        iosPraiseSynth.stopSpeakingAtBoundary(platform.AVFAudio.AVSpeechBoundary.AVSpeechBoundaryImmediate)
        val u = platform.AVFAudio.AVSpeechUtterance(string = phrase)
        u.pitchMultiplier = 1.10f
        iosPraiseSynth.speakUtterance(u)
    }
}

actual fun stopGamePraise() {
    runCatching {
        iosPraiseSynth.stopSpeakingAtBoundary(platform.AVFAudio.AVSpeechBoundary.AVSpeechBoundaryImmediate)
    }
}
