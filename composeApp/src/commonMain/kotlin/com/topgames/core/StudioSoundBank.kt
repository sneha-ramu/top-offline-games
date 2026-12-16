package com.topgames.core

import kotlin.math.pow

/**
 * Cross-platform loader for bundled studio-mastered WAV audio assets inside
 * `composeApp/src/commonMain/composeResources/files/audio/`.
 */
expect object BundledAudioLoader {
    fun loadWavPcm(assetFileName: String): ShortArray?
}

/**
 * Parses standard 16-bit little-endian PCM WAV bytes into a ShortArray,
 * scanning cleanly for the `data` chunk so metadata chunks never corrupt playback.
 */
object WavPcmDecoder {
    fun decode16BitMono(bytes: ByteArray): ShortArray? {
        if (bytes.size < 44) return null
        if (bytes[0] != 'R'.code.toByte() || bytes[1] != 'I'.code.toByte() ||
            bytes[2] != 'F'.code.toByte() || bytes[3] != 'F'.code.toByte()
        ) return null
        var sampleRate = SharedGameSoundSynth.SAMPLE_RATE
        var offset = 12
        while (offset + 8 <= bytes.size) {
            val c0 = bytes[offset].toInt() and 0xFF
            val c1 = bytes[offset + 1].toInt() and 0xFF
            val c2 = bytes[offset + 2].toInt() and 0xFF
            val c3 = bytes[offset + 3].toInt() and 0xFF
            val chunkSize = (bytes[offset + 4].toInt() and 0xFF) or
                ((bytes[offset + 5].toInt() and 0xFF) shl 8) or
                ((bytes[offset + 6].toInt() and 0xFF) shl 16) or
                ((bytes[offset + 7].toInt() and 0xFF) shl 24)
            offset += 8
            if (c0 == 'f'.code && c1 == 'm'.code && c2 == 't'.code && offset + 8 <= bytes.size) {
                sampleRate = (bytes[offset + 4].toInt() and 0xFF) or
                    ((bytes[offset + 5].toInt() and 0xFF) shl 8) or
                    ((bytes[offset + 6].toInt() and 0xFF) shl 16)
            }
            if (c0 == 'd'.code && c1 == 'a'.code && c2 == 't'.code && c3 == 'a'.code) {
                val safeBytes = minOf(chunkSize, bytes.size - offset).coerceAtLeast(0)
                val count = safeBytes / 2
                val out = ShortArray(count)
                for (i in 0 until count) {
                    val lo = bytes[offset + i * 2].toInt() and 0xFF
                    val hi = bytes[offset + i * 2 + 1].toInt()
                    out[i] = ((hi shl 8) or lo).toShort()
                }
                return toEngineRate(out, sampleRate)
            }
            offset += chunkSize + (chunkSize and 1)
        }
        return null
    }
}

/** Converts any file rate to the engine rate with smooth cubic interpolation, so 22 kHz music and 44 kHz effects mix. */
internal fun toEngineRate(src: ShortArray, fileRate: Int): ShortArray {
    val engine = SharedGameSoundSynth.SAMPLE_RATE
    if (fileRate == engine || fileRate <= 0 || src.size < 4) return src
    val step = fileRate.toDouble() / engine
    val last = src.lastIndex
    return ShortArray((src.size / step).toInt()) { i ->
        val pos = i * step
        val k = pos.toInt().coerceAtMost(last)
        val t = pos - k
        val a = src[(k - 1).coerceAtLeast(0)].toDouble()
        val b = src[k].toDouble()
        val c = src[(k + 1).coerceAtMost(last)].toDouble()
        val d = src[(k + 2).coerceAtMost(last)].toDouble()
        val v = b + 0.5 * t * (c - a + t * (2 * a - 5 * b + 4 * c - d + t * (3 * (b - c) + d - a)))
        v.toInt().coerceIn(-32768, 32767).toShort()
    }
}

/**
 * Resolves bundled warm acoustic/lo-fi music stems (`stem_*.wav`) with graceful fallback
 * to `SharedGameSoundSynth` if an asset is absent on a test target.
 */
object StudioAudioAssets {
    private val stemFileMap = mapOf(
        GameMusicProfile.ROYAL_TABLETOP to "stem_royal_tabletop.wav",
        GameMusicProfile.CASINO_VELVET to "stem_casino_velvet.wav",
        GameMusicProfile.LOGIC_LOFI to "stem_logic_lofi.wav",
        GameMusicProfile.WORD_CAFE to "stem_word_cafe.wav",
        GameMusicProfile.CANDY_SPARKLE to "stem_candy_sparkle.wav",
        GameMusicProfile.ARCADE_PULSE to "stem_arcade_pulse.wav",
        GameMusicProfile.BRAIN_FOCUS to "stem_brain_focus.wav",
        GameMusicProfile.ZEN_SPA to "stem_zen_spa.wav"
    )

    private val musicCache = HashMap<GameMusicProfile, ShortArray>()

    fun musicFileFor(profile: GameMusicProfile): String =
        stemFileMap[profile] ?: "stem_logic_lofi.wav"

    fun loadMusicStem(profile: GameMusicProfile): ShortArray {
        musicCache[profile]?.let { return it }
        val loaded = BundledAudioLoader.loadWavPcm(musicFileFor(profile))
            ?: SharedGameSoundSynth.synthesizeGameTheme(profile)
        musicCache[profile] = loaded
        return loaded
    }
}

/**
 * Studio Foley SoundBank for Top Offline Games (Wave B Real Audio Engine):
 * - Loads bundled studio-mastered WAV foley variants from `composeResources/files/audio/`
 *   with automatic graceful fallback to physical-modeling synthesis.
 * - Randomizes across multi-sample variations (e.g., `dice_roll_wood_01..03.wav`,
 *   `card_deal_slide_01..03.wav`, `carrom_coin_clack_01..03.wav`, `candy_pop_01..04.wav`).
 * - Applies organic ±6% pitch randomization (0.94..1.06) and ±10% velocity variation.
 * - Escalates pitch by +1 semitone per consecutive combo step (2^(streak / 12.0)).
 * - Platform sound engines automatically duck active music by -6dB for 250ms on every trigger.
 */
enum class FoleyEffect {
    SOFT_TICK,
    WOOD_THUD,
    DICE_ROLL,
    CARD_SNAP,
    CARD_SLIDE,
    BUBBLE_POP,
    LIQUID_POUR,
    CUSHION_THUD,
    POCKET_DROP,
    BILLIARD_SOFT,
    BILLIARD_MID,
    BILLIARD_HARD,
    CANDY_CHIME,
    PENCIL_SCRATCH,
    MARBLE_STONE,
    SYNTH_HIT,
    CHIP_CLINK,
    CARD_RIFFLE,
    ROULETTE_SPIN,
    WHEEL_TICK,
    SUGAR_POP,
    SUGAR_SWAP,
    SUGAR_LAND,
    SUGAR_ROCKET,
    SUGAR_BURST,
    SUGAR_SPECIAL,
    SUGAR_NO,
    SUGAR_WIN;

    /** Musical effects stay in tune with the music, and the roulette ball in step with its picture, so neither gets the random pitch wobble. */
    val inTune: Boolean get() = this == SUGAR_POP || this == ROULETTE_SPIN || this == SUGAR_SPECIAL || this == SUGAR_WIN
}

class StudioSoundBank(
    private val engine: VaultSoundEngine,
    val maxConcurrentStreams: Int = 12
) {
    private val variantAssetNames: Map<FoleyEffect, List<String>> = mapOf(
        FoleyEffect.SOFT_TICK to listOf("wood_piece_lift.wav", "typewriter_key_soft.wav"),
        FoleyEffect.WOOD_THUD to listOf("wood_piece_place_heavy.wav", "wood_capture_thock.wav"),
        FoleyEffect.DICE_ROLL to listOf("dice_roll_wood_01.wav", "dice_roll_wood_02.wav", "dice_roll_wood_03.wav", "dice_roll_wood_04.wav"),
        FoleyEffect.CARD_SNAP to listOf("card_flip_snap.wav", "card_flip_snap_02.wav", "card_flip_snap_03.wav"),
        FoleyEffect.CARD_SLIDE to List(6) { "card_deal_slide_0${it + 1}.wav" },
        FoleyEffect.BUBBLE_POP to listOf("bubble_pop_soft.wav", "candy_pop_01.wav"),
        FoleyEffect.LIQUID_POUR to listOf("liquid_pour_start.wav", "liquid_pour_loop.wav"),
        FoleyEffect.CUSHION_THUD to listOf("pool_cushion_thud.wav"),
        FoleyEffect.POCKET_DROP to listOf("pool_pocket_drop.wav"),
        FoleyEffect.BILLIARD_SOFT to listOf("pool_cue_hit.wav", "carrom_coin_clack_02.wav"),
        FoleyEffect.BILLIARD_MID to listOf("pool_ball_clack_hard.wav", "carrom_striker_flick.wav"),
        FoleyEffect.BILLIARD_HARD to listOf("pool_ball_clack_hard.wav"),
        FoleyEffect.CANDY_CHIME to listOf("candy_pop_01.wav", "candy_pop_02.wav", "candy_pop_03.wav", "candy_pop_04.wav"),
        FoleyEffect.PENCIL_SCRATCH to listOf("paper_pencil_tap.wav", "paper_swipe_brush.wav"),
        FoleyEffect.MARBLE_STONE to listOf("carrom_coin_clack_01.wav", "carrom_coin_clack_02.wav", "carrom_coin_clack_03.wav", "go_stone_slate.wav"),
        FoleyEffect.SYNTH_HIT to listOf("air_hockey_puck_wall.wav", "brick_laser_ping.wav"),
        FoleyEffect.CHIP_CLINK to listOf("chip_stack_clink.wav") + List(5) { "chip_stack_clink_0${it + 2}.wav" },
        FoleyEffect.CARD_RIFFLE to listOf("card_shuffle_riffle.wav"),
        FoleyEffect.ROULETTE_SPIN to listOf("roulette_spin.wav"),
        FoleyEffect.WHEEL_TICK to listOf("wheel_tick.wav"),
        FoleyEffect.SUGAR_POP to List(8) { "sugar_pop_${it + 1}.wav" },
        FoleyEffect.SUGAR_SWAP to listOf("sugar_swap.wav"),
        FoleyEffect.SUGAR_LAND to listOf("sugar_land.wav"),
        FoleyEffect.SUGAR_ROCKET to listOf("sugar_rocket.wav"),
        FoleyEffect.SUGAR_BURST to listOf("sugar_burst.wav"),
        FoleyEffect.SUGAR_SPECIAL to listOf("sugar_special.wav"),
        FoleyEffect.SUGAR_NO to listOf("sugar_no.wav"),
        FoleyEffect.SUGAR_WIN to listOf("sugar_win.wav")
    )

    private val loadedVariantClips: Map<FoleyEffect, List<ShortArray>> by lazy {
        FoleyEffect.entries.associateWith { eff ->
            val files = variantAssetNames[eff].orEmpty()
            val bundled = files.mapNotNull { BundledAudioLoader.loadWavPcm(it) }
            if (bundled.isNotEmpty()) bundled else listOf(synthesizeFallback(eff))
        }
    }

    private fun synthesizeFallback(eff: FoleyEffect): ShortArray = when (eff) {
        FoleyEffect.SOFT_TICK -> SharedGameSoundSynth.synthesizeSoftTick()
        FoleyEffect.ROULETTE_SPIN, FoleyEffect.WHEEL_TICK -> SharedGameSoundSynth.synthesizeSoftTick()
        FoleyEffect.WOOD_THUD -> SharedGameSoundSynth.synthesizeWoodPieceThud()
        FoleyEffect.DICE_ROLL -> SharedGameSoundSynth.synthesizeWoodenDiceRoll()
        FoleyEffect.CARD_SNAP, FoleyEffect.CARD_SLIDE, FoleyEffect.CARD_RIFFLE -> SharedGameSoundSynth.synthesizeCardSnap()
        FoleyEffect.BUBBLE_POP -> SharedGameSoundSynth.synthesizeBubblePop()
        FoleyEffect.LIQUID_POUR -> SharedGameSoundSynth.synthesizeLiquidPour()
        FoleyEffect.CUSHION_THUD -> SharedGameSoundSynth.synthesizeCushionThud()
        FoleyEffect.POCKET_DROP -> SharedGameSoundSynth.synthesizePocketDrop()
        FoleyEffect.BILLIARD_SOFT -> SharedGameSoundSynth.synthesizeBilliardClack(0.45)
        FoleyEffect.BILLIARD_MID -> SharedGameSoundSynth.synthesizeBilliardClack(0.75)
        FoleyEffect.BILLIARD_HARD -> SharedGameSoundSynth.synthesizeBilliardClack(1.0)
        FoleyEffect.CANDY_CHIME -> SharedGameSoundSynth.synthesizeCandyCascade(2)
        FoleyEffect.PENCIL_SCRATCH -> SharedGameSoundSynth.synthesizePencilScratch()
        FoleyEffect.MARBLE_STONE, FoleyEffect.CHIP_CLINK -> SharedGameSoundSynth.synthesizeMarbleStone()
        FoleyEffect.SYNTH_HIT -> SharedGameSoundSynth.synthesizeSynthHit()
        FoleyEffect.SUGAR_POP, FoleyEffect.SUGAR_SPECIAL, FoleyEffect.SUGAR_WIN -> SharedGameSoundSynth.synthesizeCandyCascade(2)
        FoleyEffect.SUGAR_SWAP, FoleyEffect.SUGAR_LAND, FoleyEffect.SUGAR_NO -> SharedGameSoundSynth.synthesizeSoftTick()
        FoleyEffect.SUGAR_ROCKET, FoleyEffect.SUGAR_BURST -> SharedGameSoundSynth.synthesizeBubblePop()
    }

    private var rng = 0x7F4A7C15L
    private fun nextUnit(): Double {
        rng = rng * 6364136223846793005L + 1442695040888963407L
        return ((rng ushr 33) and 0x7FFFFFFFL).toDouble() / 0x7FFFFFFFL.toDouble()
    }

    fun effectForMaterial(material: FoleyMaterial): FoleyEffect = when (material) {
        FoleyMaterial.WOOD_CLACK -> FoleyEffect.WOOD_THUD
        FoleyMaterial.CARD_SNAP -> FoleyEffect.CARD_SNAP
        FoleyMaterial.WATER_GLUG -> FoleyEffect.LIQUID_POUR
        FoleyMaterial.SYNTH_HIT -> FoleyEffect.SYNTH_HIT
        FoleyMaterial.PENCIL_SCRATCH -> FoleyEffect.PENCIL_SCRATCH
        FoleyMaterial.MARBLE_STONE -> FoleyEffect.MARBLE_STONE
        FoleyMaterial.CRYSTAL_POP -> FoleyEffect.BUBBLE_POP
    }

    /**
     * Picks a multi-sample studio variant and applies ±6% organic pitch jitter, ±10% gain jitter,
     * and +1 semitone/streak escalation for crisp combo cascades.
     */
    fun buildVariedClip(effect: FoleyEffect, comboStreak: Int = 0): ShortArray {
        val variants = loadedVariantClips.getValue(effect)
        val pickIdx = if (variants.size > 1) {
            if (effect == FoleyEffect.CANDY_CHIME || effect == FoleyEffect.SUGAR_POP) comboStreak.coerceIn(0, variants.lastIndex)
            else (nextUnit() * variants.size).toInt().coerceIn(0, variants.lastIndex)
        } else 0
        val base = variants[pickIdx]
        if (effect.inTune) return base
        val pitchJitter = 0.94 + nextUnit() * 0.12 // 0.94..1.06 (±6%)
        val gainJitter = 0.90 + nextUnit() * 0.20  // 0.90..1.10 (±10%)
        val semitoneBoost = if (comboStreak > 0) 2.0.pow(comboStreak.coerceIn(0, 14) / 12.0) else 1.0
        return SharedGameSoundSynth.resamplePitchAndGain(
            samples = base,
            pitchMultiplier = pitchJitter * semitoneBoost,
            gainMultiplier = gainJitter
        )
    }

    private val clips = HashMap<String, ShortArray?>()

    /** Plays any bundled recording by file name, so a game can bring its own sounds. [step] raises it by that many semitones. */
    fun playClip(file: String, step: Int = 0, gain: Double = 1.0, enabled: Boolean = true) {
        if (!enabled) return
        val base = clips.getOrPut(file) { BundledAudioLoader.loadWavPcm(file) } ?: return
        totalPlaysTriggered++
        engine.playSamples(if (step == 0 && gain == 1.0) base else SharedGameSoundSynth.resamplePitchAndGain(base, 2.0.pow(step / 12.0), gain))
    }

    var totalPlaysTriggered: Int = 0
        private set

    fun play(effect: FoleyEffect, comboStreak: Int = 0, enabled: Boolean = true) {
        if (!enabled) return
        totalPlaysTriggered++
        engine.playSamples(buildVariedClip(effect, comboStreak))
    }

    fun playMaterial(material: FoleyMaterial, comboStreak: Int = 0, enabled: Boolean = true) {
        play(effectForMaterial(material), comboStreak = comboStreak, enabled = enabled)
    }
}
