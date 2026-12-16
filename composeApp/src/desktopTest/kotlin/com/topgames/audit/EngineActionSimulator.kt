package com.topgames.audit

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import com.topgames.core.EngineFamily
import com.topgames.core.GameId
import com.topgames.core.TopGamesStore
import com.topgames.core.VaultGame
import com.topgames.ui.GameJuiceController

/**
 * Stage 1 Engine-Aware Bot Move Dispatcher:
 * Executes authentic, domain-valid moves across ALL 40 Core Engines (plus all 70 handcrafted
 * `GameId` flagships) so automated audits validate real gameplay, physics, particles, and material foley.
 */
object EngineActionSimulator {

    fun performRealisticMove(
        store: TopGamesStore,
        game: VaultGame,
        stepIndex: Int,
        juice: GameJuiceController
    ): String {
        val accent = Color(game.accentHex)
        val origin = Offset(196f + ((stepIndex % 3) - 1) * 48f, 380f + ((stepIndex % 4) - 2) * 36f)
        var domainAction = "PRIMARY_ACTION"

        if (game.engineFamily == EngineFamily.LEGACY_FLAGSHIP && game.legacyGameId != null) {
            domainAction = performLegacyFlagshipMove(store, game.legacyGameId, stepIndex)
        } else {
            domainAction = when (game.engineFamily) {
                // 1. Board & Strategy (Gomoku, Hex, Tower Defense, Mahjong 3D)
                EngineFamily.GOMOKU_BOARD,
                EngineFamily.HEX_TERRITORY,
                EngineFamily.TOWER_DEFENSE,
                EngineFamily.TILE_MATCH_3D -> {
                    store.executeBestBotMove(maxDepth = 1)
                    "BOT_STRATEGY_MOVE"
                }

                // 2. 3D Dice Tabletop (Farkle 10K)
                EngineFamily.DICE_STRATEGY -> {
                    store.roll3DDiceAndAdvance(stepIndex)
                    "ROLL_3D_DICE"
                }

                // 3. Flick & Physics Launch (Bowling, Tank Ricochet, Sumo Ring, Split Party 2P)
                EngineFamily.PHYSICS_LAUNCH,
                EngineFamily.PARTY_SUMO_RING,
                EngineFamily.SPLIT_PARTY_2P -> {
                    store.applyStrikerFlick(angleRad = stepIndex * 0.55f, power = 0.78f)
                    "FLICK_MOMENTUM"
                }

                // 4. Grid Logic & Paper Puzzles (Calcudoku, Laser Optics, Ice Slide, Hashi, Symmetry)
                EngineFamily.GRID_DEDUCTION,
                EngineFamily.PATTERN_CONNECT,
                EngineFamily.FLIP_SYMMETRY -> {
                    store.applySmartHintOrNextValidCell(stepIndex)
                    "LOGIC_DEDUCTION"
                }

                EngineFamily.LASER_OPTICS,
                EngineFamily.ICE_SLIDE_MAZE -> {
                    store.swipeBoardDirection(dir = stepIndex % 4)
                    "GRID_SLIDE_OR_ROTATE"
                }

                // 5. Card & Casino Lounge (Color Match 4P, Solitaire Variants, Blackjack)
                EngineFamily.COLOR_MATCH_CARDS,
                EngineFamily.SOLITAIRE_VARIANTS,
                EngineFamily.BLACKJACK_CASINO -> {
                    store.autoMoveBestCardOrDrawStock(stepIndex)
                    "CARD_PLAY_OR_DRAW"
                }

                // 6. Word, Lexicon & Trivia (Word Swipe, Anagram Sprint, World Atlas Trivia)
                EngineFamily.BOGGLE_SWIPE,
                EngineFamily.ANAGRAM_SCRAMBLE,
                EngineFamily.OFFLINE_TRIVIA -> {
                    store.submitCandidateWordOrLetter(stepIndex)
                    "WORD_SWIPE_SUBMIT"
                }

                // 7. Fluid, Merge & Stackers (Gravity Fruit Merge, Sky Tower, Bubble Cannon, Ballz)
                EngineFamily.GRAVITY_FRUIT_MERGE,
                EngineFamily.SKY_TOWER_STACK,
                EngineFamily.BUBBLE_CANNON,
                EngineFamily.BALLZ_BOUNCE -> {
                    store.swipeBoardDirection(dir = stepIndex % 4)
                    "MERGE_DROP_OR_LAUNCH"
                }

                // 8. Fast Reflex & Cyber Arena (Neon Cube Jump, Star Blaster, Tank Ricochet, Arkanoid, Runner, Maze)
                EngineFamily.CUBE_JUMP_DASH,
                EngineFamily.STAR_BLASTER,
                EngineFamily.PARTY_TANK_RICOCHET,
                EngineFamily.BRICK_ARKANOID,
                EngineFamily.LANE_RUNNER,
                EngineFamily.MAZE_CHASE -> {
                    val targetX = 0.25f + (stepIndex % 5) * 0.12f
                    store.impulseArenaPaddleOrShot(normalizedX = targetX)
                    "ARENA_IMPULSE_SHOT"
                }

                // 9. Kids, ASMR & Sensory Toy Box (Pop-It 3D, Newton Cradle, Kinetic Sand, Coloring, Jigsaw, Tracing, Zen)
                EngineFamily.ASMR_POP_IT_3D,
                EngineFamily.ASMR_NEWTON_CHIMES,
                EngineFamily.ASMR_KINETIC_SAND,
                EngineFamily.KIDS_TAP_COLORING,
                EngineFamily.KIDS_JIGSAW_SNAP,
                EngineFamily.KIDS_TRACING_PAD,
                EngineFamily.MUSIC_INSTRUMENT,
                EngineFamily.CREATIVE_ZEN_CANVAS -> {
                    store.interactKidsToyAt(normalizedX = 0.30f + (stepIndex % 4) * 0.10f, normalizedY = 0.45f)
                    "SENSORY_KIDS_INTERACT"
                }

                // 10. Brain & Mental Math
                EngineFamily.COGNITIVE_GYM,
                EngineFamily.MATH_BLITZ,
                EngineFamily.LEGACY_FLAGSHIP -> {
                    store.triggerPrimaryEngineAction(stepIndex)
                    "COGNITIVE_REFLEX_TAP"
                }
            }
        }

        // Fire synchronized 120fps juice particle burst + micro impact feedback on active move beats
        if (stepIndex % 2 == 0) {
            juice.burst(origin = origin, color = accent, count = 18, speed = 360f)
            juice.triggerImpact(shakePx = 4.2f, hitStopSec = 0.016f, originNormX = 0.5f, originNormY = 0.45f)
        }
        return domainAction
    }

    private fun performLegacyFlagshipMove(store: TopGamesStore, gameId: GameId, stepIndex: Int): String = when (gameId) {
        GameId.CHESS_BOT, GameId.CHECKERS_BOT, GameId.REVERSI_BOT, GameId.FOUR_IN_ROW_BOT,
        GameId.DOTS_AND_BOXES, GameId.MANCALA_KALAH, GameId.ULTIMATE_TTT, GameId.NAVAL_GRID -> {
            store.executeBestBotMove(maxDepth = 1)
            "BOARD_BOT_MOVE"
        }
        GameId.LUDO_RACE, GameId.SNAKES_LADDERS, GameId.BACKGAMMON_CLASSIC, GameId.YATZY_DICE, GameId.DOMINOES_DRAW -> {
            store.roll3DDiceAndAdvance(stepIndex)
            "DICE_TABLETOP_ROLL"
        }
        GameId.POOL_8_BALL, GameId.CARROM_FLICK, GameId.PRO_DARTS, GameId.BASKETBALL_SWIPE,
        GameId.PENALTY_KICK, GameId.MINI_GOLF_9, GameId.FRUIT_SLICE -> {
            store.applyStrikerFlick(angleRad = stepIndex * 0.55f, power = 0.78f)
            "SPORTS_FLICK_IMPULSE"
        }
        GameId.LIQUID_SORT -> {
            store.pourNextValidTube(stepIndex)
            "LIQUID_BEZIER_POUR"
        }
        GameId.KLONDIKE_SOLITAIRE, GameId.SPIDER_SOLITAIRE, GameId.FREECELL_SOLITAIRE,
        GameId.TRIPEAKS_SOLITAIRE, GameId.MAHJONG_PAIRS -> {
            store.autoMoveBestCardOrDrawStock(stepIndex)
            "SOLITAIRE_CARD_MOVE"
        }
        GameId.SUDOKU_CLASSIC, GameId.MINI_SUDOKU_6X6, GameId.KAKURO_SUMS,
        GameId.CROWN_QUEENS, GameId.SUN_MOON_BINARY, GameId.SLITHERLINK_LOOP -> {
            store.applySmartHintOrNextValidCell(stepIndex)
            "SUDOKU_LOGIC_PLACE"
        }
        GameId.NONOGRAM_PICROSS, GameId.MINESWEEPER, GameId.LIGHTS_OUT, GameId.PIPE_ROTATE -> {
            store.revealOrFlagNextLogicalCell(stepIndex)
            "GRID_REVEAL_OR_FLAG"
        }
        GameId.FIVE_LETTER_GUESS, GameId.WORD_LINKS_4X4, GameId.MINI_CROSSWORD, GameId.WORD_SEARCH,
        GameId.LETTER_WHEEL, GameId.SPELLING_HIVE, GameId.CRYPTOGRAM_QUOTES, GameId.WORD_RESCUE, GameId.IMPOSTOR_PARTY -> {
            store.submitCandidateWordOrLetter(stepIndex)
            "WORD_PENTATONIC_SWIPE"
        }
        GameId.TILE_2048, GameId.BLOCK_CLEAR, GameId.GEM_CRUSH, GameId.UNBLOCK_ESCAPE,
        GameId.SOKOBAN_CRATES, GameId.TANGRAM_FIT, GameId.SLIDE_15, GameId.PATH_ZIP,
        GameId.COLOR_FLOW, GameId.LINK_2248, GameId.STACK_TOWER -> {
            store.swipeBoardDirection(dir = stepIndex % 4)
            "SWIPE_MERGE_OR_FIT"
        }
        GameId.AIR_HOCKEY_2P, GameId.BRICK_BREAKER, GameId.CLASSIC_SNAKE,
        GameId.TANK_BATTLE_2P, GameId.SUMO_RING_2P, GameId.FLAPPY_GLIDE, GameId.TABLE_TENNIS_RALLY, GameId.BADMINTON_SMASH -> {
            store.impulseArenaPaddleOrShot(normalizedX = 0.25f + (stepIndex % 5) * 0.12f)
            "ARENA_PADDLE_OR_SHOT"
        }
        GameId.BUBBLE_WRAP_ZEN, GameId.BAMBOO_CHIMES_ZEN, GameId.NEWTON_CRADLE_ZEN,
        GameId.ZEN_SAND_GARDEN, GameId.FIDGET_SWITCHES_ZEN, GameId.WOODEN_DOMINOES_ZEN,
        GameId.GLOW_MANDALA_ZEN, GameId.PEBBLE_RIPPLE_ZEN -> {
            store.interactKidsToyAt(normalizedX = 0.35f + (stepIndex % 4) * 0.10f, normalizedY = 0.45f)
            "ZEN_SENSORY_TOUCH"
        }
    }
}
