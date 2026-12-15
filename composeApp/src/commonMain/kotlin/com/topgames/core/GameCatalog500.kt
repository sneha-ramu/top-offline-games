package com.topgames.core

/**
 * Modular Core Game Engines powering our curated 100-Game Zero-Filler Flagship Suite:
 * - #1–#70: Individually handcrafted flagship screens (LEGACY_FLAGSHIP)
 * - #71–#100: 30 genuinely distinct standalone game mechanics (zero reskins, zero filler)
 */
enum class EngineFamily {
    LEGACY_FLAGSHIP,
    BRICK_ARKANOID,
    STAR_BLASTER,
    LANE_RUNNER,
    BUBBLE_CANNON,
    BALLZ_BOUNCE,
    MAZE_CHASE,
    GOMOKU_BOARD,
    HEX_TERRITORY,
    TOWER_DEFENSE,
    DICE_STRATEGY,
    LASER_OPTICS,
    ICE_SLIDE_MAZE,
    GRID_DEDUCTION,
    FLIP_SYMMETRY,
    PATTERN_CONNECT,
    BOGGLE_SWIPE,
    ANAGRAM_SCRAMBLE,
    OFFLINE_TRIVIA,
    BLACKJACK_CASINO,
    SOLITAIRE_VARIANTS,
    TILE_MATCH_3D,
    PHYSICS_LAUNCH,
    SPLIT_PARTY_2P,
    COGNITIVE_GYM,
    MATH_BLITZ,
    MUSIC_INSTRUMENT,
    CREATIVE_ZEN_CANVAS,
    COLOR_MATCH_CARDS,
    GRAVITY_FRUIT_MERGE,
    CUBE_JUMP_DASH,
    SKY_TOWER_STACK,
    ASMR_POP_IT_3D,
    ASMR_NEWTON_CHIMES,
    ASMR_KINETIC_SAND,
    KIDS_TAP_COLORING,
    KIDS_JIGSAW_SNAP,
    KIDS_TRACING_PAD,
    PARTY_TANK_RICOCHET,
    PARTY_SUMO_RING
}

data class VaultGame(
    val id: String,
    val number: Int,
    val title: String,
    val subtitle: String,
    val category: GameCategory,
    val accentHex: Long,
    val badge: String,
    val musicProfile: GameMusicProfile,
    val artworkKind: GameArtworkKind,
    val engineFamily: EngineFamily,
    val legacyGameId: GameId? = null,
    val variantIndex: Int = 0,
    val variantTag: String = "",
    val supportsThinkingBot: Boolean = false,
    val isTwoPlayer: Boolean = false,
    val isQuick2Min: Boolean = false,
    val isKidsSafe: Boolean = false,
    val isBrainteaser: Boolean = false,
    val howToPlay: List<String> = emptyList()
)

object GameCatalog500 {

    private fun musicForLegacy(g: GameId): GameMusicProfile = when (g) {
        GameId.BLOCK_CLEAR, GameId.GEM_CRUSH, GameId.FRUIT_SLICE, GameId.STACK_TOWER, GameId.LINK_2248 -> GameMusicProfile.CANDY_SPARKLE
        GameId.CHESS_BOT, GameId.CHECKERS_BOT, GameId.REVERSI_BOT, GameId.FOUR_IN_ROW_BOT,
        GameId.DOTS_AND_BOXES, GameId.MANCALA_KALAH, GameId.ULTIMATE_TTT, GameId.LUDO_RACE,
        GameId.SNAKES_LADDERS, GameId.NAVAL_GRID, GameId.BACKGAMMON_CLASSIC, GameId.DOMINOES_DRAW -> GameMusicProfile.ROYAL_TABLETOP
        GameId.FIVE_LETTER_GUESS, GameId.WORD_LINKS_4X4, GameId.MINI_CROSSWORD, GameId.WORD_SEARCH,
        GameId.LETTER_WHEEL, GameId.SPELLING_HIVE, GameId.CRYPTOGRAM_QUOTES, GameId.WORD_RESCUE,
        GameId.IMPOSTOR_PARTY -> GameMusicProfile.WORD_CAFE
        GameId.KLONDIKE_SOLITAIRE, GameId.SPIDER_SOLITAIRE, GameId.FREECELL_SOLITAIRE,
        GameId.TRIPEAKS_SOLITAIRE, GameId.MAHJONG_PAIRS, GameId.YATZY_DICE, GameId.POOL_8_BALL,
        GameId.PRO_DARTS, GameId.CARROM_FLICK -> GameMusicProfile.CASINO_VELVET
        GameId.BRICK_BREAKER, GameId.CLASSIC_SNAKE, GameId.AIR_HOCKEY_2P, GameId.BASKETBALL_SWIPE,
        GameId.TANK_BATTLE_2P, GameId.SUMO_RING_2P, GameId.PENALTY_KICK, GameId.FLAPPY_GLIDE,
        GameId.MINI_GOLF_9 -> GameMusicProfile.ARCADE_PULSE
        GameId.BUBBLE_WRAP_ZEN, GameId.BAMBOO_CHIMES_ZEN, GameId.NEWTON_CRADLE_ZEN,
        GameId.ZEN_SAND_GARDEN, GameId.FIDGET_SWITCHES_ZEN, GameId.WOODEN_DOMINOES_ZEN,
        GameId.GLOW_MANDALA_ZEN, GameId.PEBBLE_RIPPLE_ZEN -> GameMusicProfile.ZEN_SPA
        else -> GameMusicProfile.LOGIC_LOFI
    }

    /**
     * Quality-First Curated Catalog: EXACTLY 100 Handcrafted, 100%-Distinct Offline Games
     * (#1–#70 flagship handcrafted screens + #71–#100 distinct standalone engines).
     * Zero reskins, zero filler, unlimited procedural levels in every game!
     */
    val allGames: List<VaultGame> by lazy {
        val list = mutableListOf<VaultGame>()

        // #1–#70: Individually Handcrafted Flagship Games
        GameId.entries.forEach { g ->
            list += VaultGame(
                id = g.id,
                number = g.number,
                title = g.title,
                subtitle = g.subtitle,
                category = g.category,
                accentHex = g.accentHex,
                badge = g.badge,
                musicProfile = musicForLegacy(g),
                artworkKind = GameArtworkKind.LEGACY_FLAGSHIP,
                engineFamily = EngineFamily.LEGACY_FLAGSHIP,
                legacyGameId = g,
                supportsThinkingBot = g.supportsThinkingBot,
                isTwoPlayer = g.isTwoPlayer,
                isQuick2Min = g.isQuick2Min,
                isKidsSafe = g.isKidsSafe,
                isBrainteaser = g.isBrainteaser,
                howToPlay = g.howToPlaySteps()
            )
        }

        // #71–#100: 30 Curated, Genuinely Distinct Standalone Engine Hits (Zero Reskins)
        list += CuratedFlagship100.buildDistinct30(startNum = list.size + 1)

        list.toList()
    }

    private val byIdMap: Map<String, VaultGame> by lazy { allGames.associateBy { it.id } }

    fun byId(id: String): VaultGame? = byIdMap[id]
    fun fromId(id: String): VaultGame = byIdMap[id] ?: allGames.first()
    fun fromLegacy(gameId: GameId): VaultGame = byIdMap[gameId.id] ?: allGames.first()
    fun byCategory(category: GameCategory): List<VaultGame> = allGames.filter { it.category == category }
    fun byTab(tab: VaultTab): List<VaultGame> = when (tab) {
        VaultTab.HOME -> allGames
        else -> allGames.filter { it.category.tab == tab }
    }
}
