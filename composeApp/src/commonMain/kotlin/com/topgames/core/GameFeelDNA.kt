package com.topgames.core

import kotlinx.serialization.Serializable

/**
 * 4-Layer "Game Identity" Pipeline (`GameFeelDNA`):
 * Every game carries a compact DNA signature that dynamically configures:
 *  - Layer 1: Physical Surface Material, Procedural Lighting & 2.5D Camera Tilt
 *  - Layer 2: Authentic Physics & Input Signature (Magnetic Snap, Flick Momentum, Fluid Pour, Swipe Paint)
 *  - Layer 3: Micro-Drama Tension Lighting & Genre-Tailored Signature Win Celebration
 *  - Layer 4: 3-Track Procedural Audio Identity (Ambient Room Tone + Adaptive Music Stem + Material Foley)
 */
@Serializable
enum class EngineType(val label: String) {
    BOARD_GRID("Board Grid"),
    CARD_TABLE("Card Table"),
    FLUID_SORT("Fluid & Merge"),
    ARCADE_ARENA("Arcade Arena"),
    WORD_GRID("Word Studio"),
    LOGIC_PAPER("Logic Atelier"),
    ASMR_ZEN("Tactile Zen"),
    KIDS_STUDIO("Kids Storybook"),
    PARTY_DUEL("2P Party Arena")
}

@Serializable
enum class SurfaceMaterial(val label: String) {
    WOOD_MAHOGANY("Mahogany Wood"),
    WOOD_WALNUT("Walnut Parlor"),
    CASINO_FELT_EMERALD("Emerald Baize"),
    CASINO_FELT_ROYAL("Royal Navy Felt"),
    CASINO_FELT_BURGUNDY("Burgundy Velvet"),
    NEON_GLASS("Neon Cyber Glass"),
    PAPER_CREAM("Warm Cream Paper"),
    PAPER_CHARCOAL("Charcoal Slate"),
    CLAY_MATTE("Kyoto Matte Clay"),
    STORYBOOK_PAPER("Storybook Canvas"),
    CANDY_FROST("Frosted Candy Studio")
}

@Serializable
enum class PhysicsPreset(val label: String, val dampingRatio: Float, val friction: Float, val restitution: Float) {
    MAGNETIC_SNAP("Weighted Magnetic Snap", dampingRatio = 0.65f, friction = 0.92f, restitution = 0.25f),
    FLICK_MOMENTUM("Flick & Spin Momentum", dampingRatio = 0.78f, friction = 0.985f, restitution = 0.88f),
    FLUID_POUR("Fluid Bézier & Ripple", dampingRatio = 0.70f, friction = 0.94f, restitution = 0.35f),
    SWIPE_PAINT("Elastic Swipe Paint", dampingRatio = 0.75f, friction = 0.90f, restitution = 0.20f),
    DIRECT_1TO1("Direct 1:1 Tactile", dampingRatio = 0.68f, friction = 0.90f, restitution = 0.50f)
}

@Serializable
enum class FoleyMaterial(val label: String) {
    WOOD_CLACK("Carved Wood"),
    CARD_SNAP("Crisp Linen Card"),
    WATER_GLUG("Glass & Liquid"),
    SYNTH_HIT("Neon Synth"),
    PENCIL_SCRATCH("Graphite Pencil"),
    MARBLE_STONE("Polished Marble"),
    CRYSTAL_POP("Glazed Crystal")
}

@Serializable
enum class WinCelebration(val label: String) {
    CARD_CASCADE("52-Card Waterfall Cascade"),
    NEON_EXPLOSION("Neon Shockwave Burst"),
    CROWN_DROP_2P("Champion Crown Drop"),
    TILE_WAVE("Sequential Tile Wave"),
    GOLDEN_CONFETTI("Golden Studio Confetti")
}

@Serializable
enum class AmbientBedId(val id: String, val label: String) {
    CAFE_MURMUR("cafe_rain", "Cozy Café Ambience"),
    ARCADE_HUM("arcade_hum", "Neon Arcade Hum"),
    RAIN_VINYL("rain_vinyl", "Velvet Rain & Vinyl"),
    QUIET_LIBRARY("quiet_library", "Quiet Paper Atelier"),
    PARLOR_CLOCK("parlor_clock", "Warm Parlor Tone"),
    NONE("none", "Pure Silence")
}

@Serializable
data class GameFeelDNA(
    val gameId: String,
    val engineType: EngineType,
    val surfaceMaterial: SurfaceMaterial,
    val cameraTiltDeg: Float,
    val physicsPreset: PhysicsPreset,
    val foleyMaterial: FoleyMaterial,
    val winCelebration: WinCelebration,
    val ambientBed: AmbientBedId,
    val musicStemId: String,
    val dimension: String = "2.5D_Tilt",
    val shaderPreset: String = "WOOD_SPECULAR",
    val gesturePhysics: String = "MAGNETIC_LIFT_SNAP",
    val screenLayout: String = "CLASSIC_BOARD",
    val isFreeStarter: Boolean = false
)

/**
 * Deterministic DNA mapper that equips EVERY game in the 5,000-game World Catalog (`G0001`..`G5000`)
 * with its own authentic 4-Layer Game Identity the millisecond the user taps Play.
 */
object GameFeelDnaRegistry {

    fun dnaFor(game: VaultGame): GameFeelDNA {
        val base = baseDnaFor(game)
        return base.copy(
            cameraTiltDeg = if (game.cameraTiltDeg > 0f) game.cameraTiltDeg else base.cameraTiltDeg,
            dimension = game.dimension,
            shaderPreset = game.shaderPreset,
            gesturePhysics = game.gesturePhysics,
            screenLayout = game.screenLayout,
            isFreeStarter = game.isFreeStarter
        )
    }

    private fun baseDnaFor(game: VaultGame): GameFeelDNA {
        val id = game.id
        val fam = game.engineFamily
        val legacy = game.legacyGameId

        // 1. Gold-Standard Flagship hero overrides (standalone 4.9-star app feel!)
        when (legacy) {
            GameId.CHESS_BOT, GameId.CHECKERS_BOT, GameId.BACKGAMMON_CLASSIC, GameId.MANCALA_KALAH -> return GameFeelDNA(
                gameId = id,
                engineType = EngineType.BOARD_GRID,
                surfaceMaterial = if (legacy == GameId.CHESS_BOT || legacy == GameId.MANCALA_KALAH) SurfaceMaterial.WOOD_MAHOGANY else SurfaceMaterial.WOOD_WALNUT,
                cameraTiltDeg = 18f,
                physicsPreset = PhysicsPreset.MAGNETIC_SNAP,
                foleyMaterial = FoleyMaterial.WOOD_CLACK,
                winCelebration = WinCelebration.GOLDEN_CONFETTI,
                ambientBed = AmbientBedId.PARLOR_CLOCK,
                musicStemId = game.musicProfile.name.lowercase()
            )
            GameId.LUDO_RACE, GameId.SNAKES_LADDERS, GameId.REVERSI_BOT, GameId.FOUR_IN_ROW_BOT, GameId.DOMINOES_DRAW, GameId.DOTS_AND_BOXES, GameId.ULTIMATE_TTT, GameId.NAVAL_GRID -> return GameFeelDNA(
                gameId = id,
                engineType = EngineType.BOARD_GRID,
                surfaceMaterial = SurfaceMaterial.WOOD_WALNUT,
                cameraTiltDeg = 16f,
                physicsPreset = PhysicsPreset.MAGNETIC_SNAP,
                foleyMaterial = if (legacy == GameId.REVERSI_BOT || legacy == GameId.DOMINOES_DRAW) FoleyMaterial.MARBLE_STONE else FoleyMaterial.WOOD_CLACK,
                winCelebration = if (game.isTwoPlayer) WinCelebration.CROWN_DROP_2P else WinCelebration.GOLDEN_CONFETTI,
                ambientBed = AmbientBedId.PARLOR_CLOCK,
                musicStemId = game.musicProfile.name.lowercase()
            )
            GameId.KLONDIKE_SOLITAIRE, GameId.SPIDER_SOLITAIRE, GameId.FREECELL_SOLITAIRE, GameId.TRIPEAKS_SOLITAIRE, GameId.MAHJONG_PAIRS, GameId.YATZY_DICE -> return GameFeelDNA(
                gameId = id,
                engineType = EngineType.CARD_TABLE,
                surfaceMaterial = when (legacy) {
                    GameId.SPIDER_SOLITAIRE -> SurfaceMaterial.CASINO_FELT_ROYAL
                    GameId.YATZY_DICE -> SurfaceMaterial.CASINO_FELT_BURGUNDY
                    else -> SurfaceMaterial.CASINO_FELT_EMERALD
                },
                cameraTiltDeg = 14f,
                physicsPreset = PhysicsPreset.MAGNETIC_SNAP,
                foleyMaterial = if (legacy == GameId.MAHJONG_PAIRS) FoleyMaterial.MARBLE_STONE else if (legacy == GameId.YATZY_DICE) FoleyMaterial.WOOD_CLACK else FoleyMaterial.CARD_SNAP,
                winCelebration = WinCelebration.CARD_CASCADE,
                ambientBed = AmbientBedId.RAIN_VINYL,
                musicStemId = game.musicProfile.name.lowercase()
            )
            GameId.POOL_8_BALL, GameId.CARROM_FLICK, GameId.PRO_DARTS, GameId.MINI_GOLF_9, GameId.BASKETBALL_SWIPE, GameId.PENALTY_KICK -> return GameFeelDNA(
                gameId = id,
                engineType = EngineType.PARTY_DUEL,
                surfaceMaterial = if (legacy == GameId.CARROM_FLICK) SurfaceMaterial.WOOD_WALNUT else SurfaceMaterial.CASINO_FELT_EMERALD,
                cameraTiltDeg = 16f,
                physicsPreset = PhysicsPreset.FLICK_MOMENTUM,
                foleyMaterial = FoleyMaterial.MARBLE_STONE,
                winCelebration = WinCelebration.CROWN_DROP_2P,
                ambientBed = AmbientBedId.PARLOR_CLOCK,
                musicStemId = game.musicProfile.name.lowercase()
            )
            GameId.AIR_HOCKEY_2P, GameId.TANK_BATTLE_2P, GameId.SUMO_RING_2P, GameId.BRICK_BREAKER, GameId.CLASSIC_SNAKE, GameId.FLAPPY_GLIDE -> return GameFeelDNA(
                gameId = id,
                engineType = EngineType.ARCADE_ARENA,
                surfaceMaterial = if (legacy == GameId.SUMO_RING_2P) SurfaceMaterial.WOOD_WALNUT else SurfaceMaterial.NEON_GLASS,
                cameraTiltDeg = 10f,
                physicsPreset = PhysicsPreset.FLICK_MOMENTUM,
                foleyMaterial = FoleyMaterial.SYNTH_HIT,
                winCelebration = if (game.isTwoPlayer) WinCelebration.CROWN_DROP_2P else WinCelebration.NEON_EXPLOSION,
                ambientBed = AmbientBedId.ARCADE_HUM,
                musicStemId = game.musicProfile.name.lowercase()
            )
            GameId.LIQUID_SORT, GameId.PEBBLE_RIPPLE_ZEN, GameId.ZEN_SAND_GARDEN, GameId.BAMBOO_CHIMES_ZEN, GameId.NEWTON_CRADLE_ZEN, GameId.BUBBLE_WRAP_ZEN, GameId.FIDGET_SWITCHES_ZEN, GameId.WOODEN_DOMINOES_ZEN, GameId.GLOW_MANDALA_ZEN -> return GameFeelDNA(
                gameId = id,
                engineType = if (legacy == GameId.LIQUID_SORT) EngineType.FLUID_SORT else EngineType.ASMR_ZEN,
                surfaceMaterial = SurfaceMaterial.CLAY_MATTE,
                cameraTiltDeg = 6f,
                physicsPreset = if (legacy == GameId.LIQUID_SORT) PhysicsPreset.FLUID_POUR else PhysicsPreset.DIRECT_1TO1,
                foleyMaterial = if (legacy == GameId.LIQUID_SORT || legacy == GameId.PEBBLE_RIPPLE_ZEN) FoleyMaterial.WATER_GLUG else FoleyMaterial.CRYSTAL_POP,
                winCelebration = WinCelebration.TILE_WAVE,
                ambientBed = AmbientBedId.RAIN_VINYL,
                musicStemId = game.musicProfile.name.lowercase()
            )
            GameId.GEM_CRUSH, GameId.BLOCK_CLEAR, GameId.TILE_2048, GameId.FRUIT_SLICE, GameId.STACK_TOWER, GameId.LINK_2248 -> return GameFeelDNA(
                gameId = id,
                engineType = EngineType.FLUID_SORT,
                surfaceMaterial = SurfaceMaterial.CANDY_FROST,
                cameraTiltDeg = 8f,
                physicsPreset = if (legacy == GameId.TILE_2048 || legacy == GameId.FRUIT_SLICE) PhysicsPreset.FLICK_MOMENTUM else PhysicsPreset.MAGNETIC_SNAP,
                foleyMaterial = FoleyMaterial.CRYSTAL_POP,
                winCelebration = WinCelebration.GOLDEN_CONFETTI,
                ambientBed = AmbientBedId.CAFE_MURMUR,
                musicStemId = game.musicProfile.name.lowercase()
            )
            GameId.SUDOKU_CLASSIC, GameId.MINI_SUDOKU_6X6, GameId.NONOGRAM_PICROSS, GameId.MINESWEEPER, GameId.KAKURO_SUMS, GameId.SLITHERLINK_LOOP, GameId.CROWN_QUEENS, GameId.SUN_MOON_BINARY, GameId.PATH_ZIP, GameId.COLOR_FLOW, GameId.UNBLOCK_ESCAPE, GameId.SOKOBAN_CRATES, GameId.TANGRAM_FIT, GameId.LIGHTS_OUT, GameId.PIPE_ROTATE, GameId.SLIDE_15 -> return GameFeelDNA(
                gameId = id,
                engineType = EngineType.LOGIC_PAPER,
                surfaceMaterial = if (legacy == GameId.SUDOKU_CLASSIC || legacy == GameId.MINI_SUDOKU_6X6 || legacy == GameId.KAKURO_SUMS) SurfaceMaterial.PAPER_CREAM else SurfaceMaterial.PAPER_CHARCOAL,
                cameraTiltDeg = 0f,
                physicsPreset = PhysicsPreset.SWIPE_PAINT,
                foleyMaterial = FoleyMaterial.PENCIL_SCRATCH,
                winCelebration = WinCelebration.TILE_WAVE,
                ambientBed = AmbientBedId.QUIET_LIBRARY,
                musicStemId = game.musicProfile.name.lowercase()
            )
            GameId.FIVE_LETTER_GUESS, GameId.WORD_LINKS_4X4, GameId.MINI_CROSSWORD, GameId.WORD_SEARCH, GameId.LETTER_WHEEL, GameId.SPELLING_HIVE, GameId.CRYPTOGRAM_QUOTES, GameId.WORD_RESCUE, GameId.IMPOSTOR_PARTY -> return GameFeelDNA(
                gameId = id,
                engineType = EngineType.WORD_GRID,
                surfaceMaterial = SurfaceMaterial.PAPER_CREAM,
                cameraTiltDeg = 0f,
                physicsPreset = PhysicsPreset.SWIPE_PAINT,
                foleyMaterial = FoleyMaterial.PENCIL_SCRATCH,
                winCelebration = WinCelebration.TILE_WAVE,
                ambientBed = AmbientBedId.CAFE_MURMUR,
                musicStemId = game.musicProfile.name.lowercase()
            )
            // Table Tennis and Badminton have no flagship look of their own here; they fall through to their family below.
            GameId.TABLE_TENNIS_RALLY, GameId.BADMINTON_SMASH -> Unit
            null -> Unit
        }

        // 2. Engine-family DNA mapping (scales seamlessly across all 30 standalone hits & 5,000+ future variants!)
        return when (fam) {
            EngineFamily.COLOR_MATCH_CARDS, EngineFamily.SOLITAIRE_VARIANTS, EngineFamily.BLACKJACK_CASINO -> GameFeelDNA(
                gameId = id, engineType = EngineType.CARD_TABLE,
                surfaceMaterial = if (fam == EngineFamily.BLACKJACK_CASINO) SurfaceMaterial.CASINO_FELT_BURGUNDY else SurfaceMaterial.CASINO_FELT_EMERALD,
                cameraTiltDeg = 14f, physicsPreset = PhysicsPreset.MAGNETIC_SNAP,
                foleyMaterial = FoleyMaterial.CARD_SNAP, winCelebration = WinCelebration.CARD_CASCADE,
                ambientBed = AmbientBedId.RAIN_VINYL, musicStemId = game.musicProfile.name.lowercase()
            )
            EngineFamily.GRAVITY_FRUIT_MERGE, EngineFamily.SKY_TOWER_STACK, EngineFamily.BUBBLE_CANNON, EngineFamily.BALLZ_BOUNCE -> GameFeelDNA(
                gameId = id, engineType = EngineType.FLUID_SORT,
                surfaceMaterial = SurfaceMaterial.CANDY_FROST,
                cameraTiltDeg = 8f, physicsPreset = PhysicsPreset.FLICK_MOMENTUM,
                foleyMaterial = FoleyMaterial.CRYSTAL_POP, winCelebration = WinCelebration.GOLDEN_CONFETTI,
                ambientBed = AmbientBedId.CAFE_MURMUR, musicStemId = game.musicProfile.name.lowercase()
            )
            EngineFamily.CUBE_JUMP_DASH, EngineFamily.STAR_BLASTER, EngineFamily.BRICK_ARKANOID, EngineFamily.LANE_RUNNER, EngineFamily.MAZE_CHASE, EngineFamily.LASER_OPTICS -> GameFeelDNA(
                gameId = id, engineType = EngineType.ARCADE_ARENA,
                surfaceMaterial = SurfaceMaterial.NEON_GLASS,
                cameraTiltDeg = 10f, physicsPreset = PhysicsPreset.DIRECT_1TO1,
                foleyMaterial = FoleyMaterial.SYNTH_HIT, winCelebration = WinCelebration.NEON_EXPLOSION,
                ambientBed = AmbientBedId.ARCADE_HUM, musicStemId = game.musicProfile.name.lowercase()
            )
            EngineFamily.PARTY_TANK_RICOCHET, EngineFamily.PARTY_SUMO_RING, EngineFamily.SPLIT_PARTY_2P, EngineFamily.PHYSICS_LAUNCH -> GameFeelDNA(
                gameId = id, engineType = EngineType.PARTY_DUEL,
                surfaceMaterial = if (fam == EngineFamily.PARTY_SUMO_RING) SurfaceMaterial.WOOD_WALNUT else SurfaceMaterial.NEON_GLASS,
                cameraTiltDeg = 14f, physicsPreset = PhysicsPreset.FLICK_MOMENTUM,
                foleyMaterial = if (fam == EngineFamily.PARTY_TANK_RICOCHET) FoleyMaterial.SYNTH_HIT else FoleyMaterial.WOOD_CLACK,
                winCelebration = WinCelebration.CROWN_DROP_2P,
                ambientBed = AmbientBedId.ARCADE_HUM, musicStemId = game.musicProfile.name.lowercase()
            )
            EngineFamily.ASMR_POP_IT_3D, EngineFamily.ASMR_NEWTON_CHIMES, EngineFamily.ASMR_KINETIC_SAND, EngineFamily.MUSIC_INSTRUMENT, EngineFamily.CREATIVE_ZEN_CANVAS -> GameFeelDNA(
                gameId = id, engineType = EngineType.ASMR_ZEN,
                surfaceMaterial = SurfaceMaterial.CLAY_MATTE,
                cameraTiltDeg = 8f, physicsPreset = PhysicsPreset.DIRECT_1TO1,
                foleyMaterial = if (fam == EngineFamily.ASMR_KINETIC_SAND) FoleyMaterial.WATER_GLUG else FoleyMaterial.CRYSTAL_POP,
                winCelebration = WinCelebration.TILE_WAVE,
                ambientBed = AmbientBedId.RAIN_VINYL, musicStemId = game.musicProfile.name.lowercase()
            )
            EngineFamily.KIDS_TAP_COLORING, EngineFamily.KIDS_JIGSAW_SNAP, EngineFamily.KIDS_TRACING_PAD -> GameFeelDNA(
                gameId = id, engineType = EngineType.KIDS_STUDIO,
                surfaceMaterial = SurfaceMaterial.STORYBOOK_PAPER,
                cameraTiltDeg = 4f, physicsPreset = PhysicsPreset.MAGNETIC_SNAP,
                foleyMaterial = FoleyMaterial.WOOD_CLACK, winCelebration = WinCelebration.GOLDEN_CONFETTI,
                ambientBed = AmbientBedId.CAFE_MURMUR, musicStemId = game.musicProfile.name.lowercase()
            )
            EngineFamily.GOMOKU_BOARD, EngineFamily.HEX_TERRITORY, EngineFamily.TOWER_DEFENSE, EngineFamily.DICE_STRATEGY, EngineFamily.TILE_MATCH_3D -> GameFeelDNA(
                gameId = id, engineType = EngineType.BOARD_GRID,
                surfaceMaterial = SurfaceMaterial.WOOD_MAHOGANY,
                cameraTiltDeg = 18f, physicsPreset = PhysicsPreset.MAGNETIC_SNAP,
                foleyMaterial = if (fam == EngineFamily.GOMOKU_BOARD || fam == EngineFamily.TILE_MATCH_3D) FoleyMaterial.MARBLE_STONE else FoleyMaterial.WOOD_CLACK,
                winCelebration = WinCelebration.GOLDEN_CONFETTI,
                ambientBed = AmbientBedId.PARLOR_CLOCK, musicStemId = game.musicProfile.name.lowercase()
            )
            EngineFamily.BOGGLE_SWIPE, EngineFamily.ANAGRAM_SCRAMBLE, EngineFamily.OFFLINE_TRIVIA -> GameFeelDNA(
                gameId = id, engineType = EngineType.WORD_GRID,
                surfaceMaterial = SurfaceMaterial.PAPER_CREAM,
                cameraTiltDeg = 0f, physicsPreset = PhysicsPreset.SWIPE_PAINT,
                foleyMaterial = FoleyMaterial.PENCIL_SCRATCH, winCelebration = WinCelebration.TILE_WAVE,
                ambientBed = AmbientBedId.CAFE_MURMUR, musicStemId = game.musicProfile.name.lowercase()
            )
            else -> GameFeelDNA(
                gameId = id,
                engineType = EngineType.LOGIC_PAPER,
                surfaceMaterial = SurfaceMaterial.PAPER_CHARCOAL,
                cameraTiltDeg = 0f,
                physicsPreset = PhysicsPreset.SWIPE_PAINT,
                foleyMaterial = FoleyMaterial.PENCIL_SCRATCH,
                winCelebration = WinCelebration.TILE_WAVE,
                ambientBed = AmbientBedId.QUIET_LIBRARY,
                musicStemId = game.musicProfile.name.lowercase()
            )
        }
    }
}
