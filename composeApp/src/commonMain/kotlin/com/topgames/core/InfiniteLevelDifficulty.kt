package com.topgames.core

/**
 * Shared Infinite Progressive Level Ladder (`Lv. 1 -> Lv. 2 -> Lv. 3 -> ... ∞`)
 * powering all 5,000 games (`G0001–G5000`) with deterministic scaling difficulty tiers:
 *  - Lv. 1–3   : EASY   (forgiving AI, full aim-assist guides, generous shot/move par)
 *  - Lv. 4–7   : MEDIUM (smarter positioning, tighter par, varied seeded layouts)
 *  - Lv. 8–12  : HARD   (shortened aim guides, aggressive AI, faster pacing)
 *  - Lv. 13+   : MASTER (endless tournament rules scaling infinitely with level)
 */
enum class DifficultyTier(val label: String, val badgeHex: Long) {
    EASY("EASY", 0xFF10B981),
    MEDIUM("MEDIUM", 0xFFF5B041),
    HARD("HARD", 0xFFF97316),
    MASTER("MASTER", 0xFFEF4444)
}

data class LevelScalingProfile(
    val level: Int,
    val tier: DifficultyTier,
    val aimGuideScale: Float,
    val pocketForgiveness: Float,
    val aiStrength: Float,
    val parAllowanceDelta: Int,
    val rewardMultiplier: Float,
    val seed: Long
)

object InfiniteLevelDifficulty {

    fun tierFor(level: Int): DifficultyTier = when {
        level <= 3 -> DifficultyTier.EASY
        level <= 7 -> DifficultyTier.MEDIUM
        level <= 12 -> DifficultyTier.HARD
        else -> DifficultyTier.MASTER
    }

    fun forLevel(level: Int, gameNumber: Int = 1): LevelScalingProfile {
        val lv = level.coerceAtLeast(1)
        val tier = tierFor(lv)
        val aimGuide = when (tier) {
            DifficultyTier.EASY -> if (lv <= 2) 1.0f else 0.92f
            DifficultyTier.MEDIUM -> (0.82f - (lv - 4) * 0.03f).coerceIn(0.70f, 0.84f)
            DifficultyTier.HARD -> (0.58f - (lv - 8) * 0.03f).coerceIn(0.42f, 0.60f)
            DifficultyTier.MASTER -> (0.34f - (lv - 13) * 0.01f).coerceIn(0.22f, 0.36f)
        }
        val pocketScale = when (tier) {
            DifficultyTier.EASY -> 1.08f
            DifficultyTier.MEDIUM -> 1.00f
            DifficultyTier.HARD -> 0.94f
            DifficultyTier.MASTER -> 0.89f
        }
        val ai = when (tier) {
            DifficultyTier.EASY -> 0.35f + (lv - 1) * 0.06f
            DifficultyTier.MEDIUM -> 0.56f + (lv - 4) * 0.05f
            DifficultyTier.HARD -> 0.78f + (lv - 8) * 0.03f
            DifficultyTier.MASTER -> (0.92f + (lv - 13) * 0.005f).coerceAtMost(0.99f)
        }
        val parDelta = when (tier) {
            DifficultyTier.EASY -> 4
            DifficultyTier.MEDIUM -> 0
            DifficultyTier.HARD -> -3
            DifficultyTier.MASTER -> -5
        }
        val mult = when (tier) {
            DifficultyTier.EASY -> 1.0f
            DifficultyTier.MEDIUM -> 1.35f
            DifficultyTier.HARD -> 1.75f
            DifficultyTier.MASTER -> 2.25f + (lv - 13) * 0.12f
        }
        val seed = gameNumber.toLong() * 100003L + lv.toLong() * 7919L + 42L
        return LevelScalingProfile(
            level = lv,
            tier = tier,
            aimGuideScale = aimGuide,
            pocketForgiveness = pocketScale,
            aiStrength = ai,
            parAllowanceDelta = parDelta,
            rewardMultiplier = mult,
            seed = seed
        )
    }
}
