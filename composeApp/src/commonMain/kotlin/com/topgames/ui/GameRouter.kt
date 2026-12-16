package com.topgames.ui

import androidx.compose.runtime.Composable
import com.topgames.core.EngineFamily
import com.topgames.core.GameId
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.ui.games.Rebuilts

/**
 * Exhaustive 500-game router:
 * - #1–#70 route directly to their handcrafted flagship screens.
 * - #71–#500 route exhaustively to all 27 interactive, animated, gesture-driven engines.
 */
@Composable
fun RenderVaultGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    Rebuilts[game.id]?.let { it.screen(game, state, store); return }
    when (game.variantTag) {
        "PIANO_TILES" -> { PianoTilesRhythmEngine(game, store); return }
        "HILL_CLIMB" -> { HillClimbProAAAEngine(game, state, store); return }
        "SLINGSHOT" -> { SlingshotFortressEngine(game, store); return }
        "CROSSWALK" -> { CrosswalkHopAAAEngine(game, state, store); return }
        "CROWD_GATE" -> { CrowdGateRushAAAEngine(game, state, store); return }
        "METRO_SURFER" -> { MetroLaneSurferEngine(game, store); return }
        "GARDEN_DEFENSE" -> { GardenLaneDefenseEngine(game, store); return }
        "SHADOW_SURVIVAL", "SURVIVAL" -> { ShadowBladeSurvivalEngine(game, store); return }
        "BRAIN_RIDDLES", "BRAIN_TEST" -> { TrickyBrainAAAEngine(game, state, store); return }
        "HOTEL_TYCOON", "COZY_SIM" -> { PocketHotelAAAEngine(game, state, store); return }
        "PET_BUDDY" -> { PocketPetBuddyEngine(game, store); return }
        "ROYAL_SLOTS" -> { Royal777SlotsEngine(game, store); return }
        "ROULETTE" -> { RouletteGame(game, state, store); return }
        "FORTUNE_WHEEL" -> { MegaFortuneWheelEngine(game, store); return }
        "VIDEO_POKER" -> { RoyalVideoPokerEngine(game, store); return }
        "VEGAS_5REEL" -> { Vegas5ReelSlotsEngine(game, store); return }
        "PLINKO_DROP" -> { PlinkoPrizeDropEngine(game, store); return }
        "CRASH_ROCKET" -> { LuckyCrashRocketEngine(game, store); return }
        "HILO_STREAK" -> { HiLoCardStreakEngine(game, store); return }
        "BACCARAT" -> { RoyalBaccaratEngine(game, store); return }
        "SCRATCH_CARDS" -> { GoldenScratchCardsEngine(game, store); return }
        "SUPER_OVER_CRICKET" -> { RealCricket360AAAEngine(game, state, store); return }
        "PUB_SNOOKER" -> { PubSnooker147Engine(game, store); return }
        "BINGO_75" -> { Bingo75HallEngine(game, store); return }
        "FOOTBALL_FG" -> { AmericanFootballFgEngine(game, store); return }
        "BASEBALL_HR" -> { BaseballHomeRunEngine(game, store); return }
        "TEEN_PATTI" -> { TeenPattiClassicEngine(game, store); return }
        "INDIAN_RUMMY" -> { IndianRummyEngine(game, store); return }
        "CLASSIC_CRAPS" -> { ClassicCrapsDiceEngine(game, store); return }
        "KENO_80" -> { Keno80DrawEngine(game, store); return }
        "SIC_BO" -> { SicBoDiceEngine(game, store); return }
        "COLOR_CANNON" -> { ColorCannonBlastEngine(game, state, store); return }
        "ONE_NET_FISH" -> { OneNetFishEngine(game, state, store); return }
        "SAVE_THE_DOGGY" -> { SaveTheDoggyEngine(game, state, store); return }
        "TRAP_PATH_HEX" -> { TrapPathHexEngine(game, state, store); return }
        "ARCHERY_WIND" -> { ArcheryWindMasterEngine(game, state, store); return }
        "TEXAS_HOLDEM" -> { TexasHoldemPokerEngine(game, state, store); return }
        "CASINO_MINES" -> { CasinoMinesGridEngine(game, state, store); return }
        "LIMBO_MULT" -> { LimboMultiplierEngine(game, state, store); return }
        "DRAGON_TIGER" -> { DragonTigerCasinoEngine(game, state, store); return }
        "TUG_OF_WAR" -> { PartyTugOfWarEngine(game, state, store); return }
        "THREE_TILES_ZEN" -> { ThreeTilesZenMatchEngine(game, state, store); return }
        "ROYAL_KINGDOM" -> { RoyalKingdomCastleEngine(game, state, store); return }
        "TOWNSHIP_FARM" -> { FarmTownEngine(game, state, store); return }
        "GIN_RUMMY" -> { GinRummyClassicEngine(game, state, store); return }
        "CLASSIC_SPADES" -> { ClassicSpades4PEngine(game, state, store); return }
        "HEARTS_MOONSHOT" -> { HeartsMoonshotEngine(game, state, store); return }
        "CRAZY_EIGHTS" -> { CrazyEightsParlorEngine(game, state, store); return }
        "TILE_RUMMY" -> { TileRummyEngine(game, state, store); return }
    }
    when (game.engineFamily) {
        EngineFamily.LEGACY_FLAGSHIP -> RenderGameById(game.legacyGameId ?: GameId.CHESS_BOT, state, store)
        EngineFamily.BRICK_ARKANOID -> BrickArkanoidEngine(game, store)
        EngineFamily.STAR_BLASTER -> StarBlasterEngine(game, store)
        EngineFamily.LANE_RUNNER -> LaneRunnerEngine(game, store)
        EngineFamily.BUBBLE_CANNON -> BubbleCannonEngine(game, store)
        EngineFamily.BALLZ_BOUNCE -> BallzBounceEngine(game, store)
        EngineFamily.MAZE_CHASE -> MazeChaseEngine(game, store)
        EngineFamily.GOMOKU_BOARD -> GomokuBoardEngine(game, store)
        EngineFamily.HEX_TERRITORY -> HexTerritoryEngine(game, store)
        EngineFamily.TOWER_DEFENSE -> TowerDefenseEngine(game, store)
        EngineFamily.DICE_STRATEGY -> DiceStrategyEngine(game, store)
        EngineFamily.LASER_OPTICS -> LaserOpticsEngine(game, store)
        EngineFamily.ICE_SLIDE_MAZE -> IceSlideMazeEngine(game, store)
        EngineFamily.GRID_DEDUCTION -> GridDeductionEngine(game, store)
        EngineFamily.FLIP_SYMMETRY -> FlipSymmetryEngine(game, store)
        EngineFamily.PATTERN_CONNECT -> PatternConnectEngine(game, store)
        EngineFamily.BOGGLE_SWIPE -> BoggleSwipeEngine(game, store)
        EngineFamily.ANAGRAM_SCRAMBLE -> AnagramScrambleEngine(game, store)
        EngineFamily.OFFLINE_TRIVIA -> OfflineTriviaEngine(game, store)
        EngineFamily.BLACKJACK_CASINO -> BlackjackCasinoEngine(game, store)
        EngineFamily.SOLITAIRE_VARIANTS -> SolitaireVariantsEngine(game, store)
        EngineFamily.TILE_MATCH_3D -> TileMatch3DEngine(game, store)
        EngineFamily.PHYSICS_LAUNCH -> PhysicsLaunchEngine(game, store)
        EngineFamily.SPLIT_PARTY_2P -> SplitParty2PEngine(game, store)
        EngineFamily.COGNITIVE_GYM -> CognitiveGymEngine(game, store)
        EngineFamily.MATH_BLITZ -> MathBlitzEngine(game, store)
        EngineFamily.MUSIC_INSTRUMENT -> MusicInstrumentEngine(game, store)
        EngineFamily.CREATIVE_ZEN_CANVAS -> CreativeZenCanvasEngine(game, store)
        EngineFamily.COLOR_MATCH_CARDS -> ColorMatch4PCardsEngine(game, store)
        EngineFamily.GRAVITY_FRUIT_MERGE -> GravityFruitMergeEngine(game, store)
        EngineFamily.CUBE_JUMP_DASH -> NeonCubeJumpAAAEngine(game, state, store)
        EngineFamily.SKY_TOWER_STACK -> SkyTowerStackEngine(game, store)
        EngineFamily.ASMR_POP_IT_3D -> AsmrPopIt3DEngine(game, store)
        EngineFamily.ASMR_NEWTON_CHIMES -> AsmrNewtonChimesEngine(game, store)
        EngineFamily.ASMR_KINETIC_SAND -> AsmrKineticSandEngine(game, store)
        EngineFamily.KIDS_TAP_COLORING -> KidsTapColoringEngine(game, store)
        EngineFamily.KIDS_JIGSAW_SNAP -> KidsJigsawSnapEngine(game, store)
        EngineFamily.KIDS_TRACING_PAD -> KidsTracingPadEngine(game, store)
        EngineFamily.PARTY_TANK_RICOCHET -> PartyTankRicochetEngine(game, store)
        EngineFamily.PARTY_SUMO_RING -> PartySumoRingEngine(game, store)
    }
}

@Composable
fun RenderGameById(game: GameId, state: TopGamesUiState, store: TopGamesStore) {
    when (game) {
        // Tab 1: Daily Brain Shorts & Viral Hits (1–10)
        GameId.BLOCK_CLEAR -> BlockClearGame(state, store)
        GameId.GEM_CRUSH -> SugarPopGame(state, store)
        GameId.LIQUID_SORT -> LiquidSortGame(state, store)
        GameId.TILE_2048 -> Tile2048Game(state, store)
        GameId.CROWN_QUEENS -> CrownQueensGame(state, store)
        GameId.SUN_MOON_BINARY -> SunMoonBinaryGame(state, store)
        GameId.PATH_ZIP -> PathZipGame(state, store)
        GameId.MINI_SUDOKU_6X6 -> MiniSudoku6x6Game(state, store)
        GameId.FIVE_LETTER_GUESS -> FiveLetterGuessGame(state, store)
        GameId.WORD_LINKS_4X4 -> WordLinks4x4Game(state, store)

        // Tab 2: Classic Board & Thinking AI Bot (11–22)
        GameId.CHESS_BOT -> ChessBotGame(state, store)
        GameId.CHECKERS_BOT -> CheckersBotGame(state, store)
        GameId.REVERSI_BOT -> ReversiBotGame(state, store)
        GameId.FOUR_IN_ROW_BOT -> FourInRowBotGame(state, store)
        GameId.DOTS_AND_BOXES -> DotsAndBoxesGame(state, store)
        GameId.MANCALA_KALAH -> MancalaKalahGame(state, store)
        GameId.ULTIMATE_TTT -> UltimateTttGame(state, store)
        GameId.LUDO_RACE -> LudoRaceGame(state, store)
        GameId.SNAKES_LADDERS -> SnakesLaddersGame(state, store)
        GameId.NAVAL_GRID -> NavalGridGame(state, store)
        GameId.BACKGAMMON_CLASSIC -> BackgammonClassicGame(state, store)
        GameId.DOMINOES_DRAW -> DominoesDrawGame(state, store)

        // Tab 3: Classic Logic & Grid Puzzles (23–34)
        GameId.SUDOKU_CLASSIC -> ClassicSudoku9x9Game(state, store)
        GameId.NONOGRAM_PICROSS -> NonogramPicrossGame(state, store)
        GameId.MINESWEEPER -> MinesweeperGame(state, store)
        GameId.COLOR_FLOW -> ColorFlowGame(state, store)
        GameId.UNBLOCK_ESCAPE -> UnblockEscapeGame(state, store)
        GameId.KAKURO_SUMS -> KakuroSumsGame(state, store)
        GameId.SLITHERLINK_LOOP -> SlitherlinkLoopGame(state, store)
        GameId.SOKOBAN_CRATES -> SokobanCratesGame(state, store)
        GameId.TANGRAM_FIT -> TangramFitGame(state, store)
        GameId.LIGHTS_OUT -> LightsOutGame(state, store)
        GameId.PIPE_ROTATE -> PipeRotateGame(state, store)
        GameId.SLIDE_15 -> Slide15Game(state, store)

        // Tab 4: Word, Crossword & Cipher Vault (35–41)
        GameId.MINI_CROSSWORD -> MiniCrosswordGame(state, store)
        GameId.WORD_SEARCH -> WordSearchGame(state, store)
        GameId.LETTER_WHEEL -> LetterWheelGame(state, store)
        GameId.SPELLING_HIVE -> SpellingHiveGame(state, store)
        GameId.CRYPTOGRAM_QUOTES -> CryptogramQuotesGame(state, store)
        GameId.WORD_RESCUE -> WordRescueGame(state, store)
        GameId.IMPOSTOR_PARTY -> ImpostorPartyGame(state, store)

        // Tab 5: Cards, Dice & One-Thumb Arcade (42–50)
        GameId.KLONDIKE_SOLITAIRE -> KlondikeSolitaireGame(state, store)
        GameId.SPIDER_SOLITAIRE -> SpiderSolitaireGame(state, store)
        GameId.FREECELL_SOLITAIRE -> FreeCellSolitaireGame(state, store)
        GameId.TRIPEAKS_SOLITAIRE -> TriPeaksSolitaireGame(state, store)
        GameId.MAHJONG_PAIRS -> MahjongPairsGame(state, store)
        GameId.YATZY_DICE -> YatzyDiceGame(state, store)
        GameId.BRICK_BREAKER -> BrickBreakerGame(state, store)
        GameId.CLASSIC_SNAKE -> ClassicSnakeGame(state, store)
        GameId.STACK_TOWER -> StackTowerGame(state, store)

        // Tab 6: 2-Player Party, Sports & Real Physics (51–62)
        GameId.AIR_HOCKEY_2P -> AirHockey2PGame(state, store)
        GameId.POOL_8_BALL -> Pool8BallGame(state, store)
        GameId.PRO_DARTS -> ProDartsGame(state, store)
        GameId.BASKETBALL_SWIPE -> BasketballSwipeGame(state, store)
        GameId.FRUIT_SLICE -> FruitSliceGame(state, store)
        GameId.TANK_BATTLE_2P -> TankBattle2PGame(state, store)
        GameId.SUMO_RING_2P -> SumoRingPushGame(state, store)
        GameId.PENALTY_KICK -> PenaltyKickGame(state, store)
        GameId.CARROM_FLICK -> CarromFlickGame(state, store)
        GameId.FLAPPY_GLIDE -> FlappyGlideGame(state, store)
        GameId.LINK_2248 -> Link2248Game(state, store)
        GameId.MINI_GOLF_9 -> MiniGolf9HoleGame(state, store)

        // Tab 7: Antistress Zen & ASMR Toys (63–70)
        GameId.BUBBLE_WRAP_ZEN -> BubbleWrapZenGame(state, store)
        GameId.BAMBOO_CHIMES_ZEN -> BambooChimesZenGame(state, store)
        GameId.NEWTON_CRADLE_ZEN -> NewtonsCradleZenGame(state, store)
        GameId.ZEN_SAND_GARDEN -> ZenSandGardenGame(state, store)
        GameId.FIDGET_SWITCHES_ZEN -> FidgetSwitchesZenGame(state, store)
        GameId.WOODEN_DOMINOES_ZEN -> WoodenDominoesZenGame(state, store)
        GameId.GLOW_MANDALA_ZEN -> GlowMandalaZenGame(state, store)
        GameId.PEBBLE_RIPPLE_ZEN -> PebbleRippleZenGame(state, store)
        // Rebuilt games only: RenderVaultGame shows them before it gets here.
        GameId.TABLE_TENNIS_RALLY, GameId.BADMINTON_SMASH -> {}
    }
}
