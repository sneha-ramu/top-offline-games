package com.topgames.core

import kotlin.math.pow

/**
 * Standardized Zero-Bloat Foley SoundBank for Top Offline Games (4-Layer Audio Identity):
 * - Pre-caches all physical-modeling acoustic foley clips at startup (0 KB external audio assets).
 * - Maps every `FoleyMaterial` (WOOD_CLACK, CARD_SNAP, WATER_GLUG, SYNTH_HIT, PENCIL_SCRATCH, MARBLE_STONE, CRYSTAL_POP).
 * - Applies organic ±6% pitch randomization (0.94..1.06) and ±10% velocity variation.
 * - Escalates pitch by +1 semitone per consecutive combo step (2^(streak / 12.0)).
 * - Supports 12 concurrent audio stream slots (matching Android SoundPool maxStreams = 12).
 */
enum class FoleyEffect {
    SOFT_TICK,
    WOOD_THUD,
    DICE_ROLL,
    CARD_SNAP,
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
    SYNTH_HIT
}

class StudioSoundBank(
    private val engine: VaultSoundEngine,
    val maxConcurrentStreams: Int = 12
) {
    private val clips: Map<FoleyEffect, ShortArray> by lazy {
        mapOf(
            FoleyEffect.SOFT_TICK to SharedGameSoundSynth.synthesizeSoftTick(),
            FoleyEffect.WOOD_THUD to SharedGameSoundSynth.synthesizeWoodPieceThud(),
            FoleyEffect.DICE_ROLL to SharedGameSoundSynth.synthesizeWoodenDiceRoll(),
            FoleyEffect.CARD_SNAP to SharedGameSoundSynth.synthesizeCardSnap(),
            FoleyEffect.BUBBLE_POP to SharedGameSoundSynth.synthesizeBubblePop(),
            FoleyEffect.LIQUID_POUR to SharedGameSoundSynth.synthesizeLiquidPour(),
            FoleyEffect.CUSHION_THUD to SharedGameSoundSynth.synthesizeCushionThud(),
            FoleyEffect.POCKET_DROP to SharedGameSoundSynth.synthesizePocketDrop(),
            FoleyEffect.BILLIARD_SOFT to SharedGameSoundSynth.synthesizeBilliardClack(0.45),
            FoleyEffect.BILLIARD_MID to SharedGameSoundSynth.synthesizeBilliardClack(0.75),
            FoleyEffect.BILLIARD_HARD to SharedGameSoundSynth.synthesizeBilliardClack(1.0),
            FoleyEffect.CANDY_CHIME to SharedGameSoundSynth.synthesizeCandyCascade(2),
            FoleyEffect.PENCIL_SCRATCH to SharedGameSoundSynth.synthesizePencilScratch(),
            FoleyEffect.MARBLE_STONE to SharedGameSoundSynth.synthesizeMarbleStone(),
            FoleyEffect.SYNTH_HIT to SharedGameSoundSynth.synthesizeSynthHit()
        )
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
     * Synthesizes a pitch-varied (±6%) + combo-escalated (+1 semitone/streak) buffer ready for playback.
     */
    fun buildVariedClip(effect: FoleyEffect, comboStreak: Int = 0): ShortArray {
        val base = clips.getValue(effect)
        val pitchJitter = 0.94 + nextUnit() * 0.12 // 0.94..1.06 (±6%)
        val gainJitter = 0.90 + nextUnit() * 0.20  // 0.90..1.10 (±10%)
        val semitoneBoost = if (comboStreak > 0) 2.0.pow(comboStreak.coerceIn(0, 14) / 12.0) else 1.0
        return SharedGameSoundSynth.resamplePitchAndGain(
            samples = base,
            pitchMultiplier = pitchJitter * semitoneBoost,
            gainMultiplier = gainJitter
        )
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
