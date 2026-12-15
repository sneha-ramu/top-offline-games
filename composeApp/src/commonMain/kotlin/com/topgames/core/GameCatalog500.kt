package com.topgames.core

/**
 * 40 Modular Core Game Engines powering all 5,000 Global Offline Games.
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
    val howToPlay: List<String> = emptyList(),
    // 5,000-Game World Catalog + 4-Layer GameFeelDNA metadata
    val worldCode: String = "G${number.toString().padStart(4, '0')}",
    val worldEngineId: String = engineFamily.name,
    val pillar: String = category.label,
    val dimension: String = "2.5D_Tilt",
    val cameraTiltDeg: Float = 12f,
    val shaderPreset: String = "WOOD_SPECULAR",
    val gesturePhysics: String = "MAGNETIC_LIFT_SNAP",
    val screenLayout: String = "CLASSIC_BOARD",
    val isFreeStarter: Boolean = number <= 30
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

    private fun layoutForLegacy(g: GameId): String = when (g) {
        GameId.CHESS_BOT -> "DUAL_CLOCK_BOARD"
        GameId.LUDO_RACE, GameId.SNAKES_LADDERS -> "FOUR_CORNER_PODS"
        GameId.AIR_HOCKEY_2P, GameId.TANK_BATTLE_2P, GameId.SUMO_RING_2P -> "SPLIT_2P_HUD"
        GameId.SUDOKU_CLASSIC, GameId.MINI_SUDOKU_6X6, GameId.KAKURO_SUMS -> "NUMPAD_LOGIC_HUD"
        GameId.KLONDIKE_SOLITAIRE, GameId.SPIDER_SOLITAIRE, GameId.FREECELL_SOLITAIRE, GameId.TRIPEAKS_SOLITAIRE -> "FELT_TABLE_HUD"
        GameId.LIQUID_SORT -> "CLEAN_TUBE_STAGE"
        GameId.POOL_8_BALL, GameId.CARROM_FLICK -> "STRIKER_SLIDER_HUD"
        GameId.WORD_SEARCH, GameId.LETTER_WHEEL, GameId.SPELLING_HIVE -> "LETTER_WHEEL_HUD"
        GameId.FIVE_LETTER_GUESS, GameId.MINI_CROSSWORD -> "QWERTY_TILE_HUD"
        else -> "CLASSIC_BOARD"
    }

    private fun dimensionForLegacy(g: GameId): Pair<String, Float> = when (g.category) {
        GameCategory.BOARD_BOT -> "3D_PBR" to 20f
        GameCategory.CARDS_ARCADE -> "2.5D_Felt" to 12f
        GameCategory.PARTY_PHYSICS -> "2.5D_Arena" to 10f
        GameCategory.ACTION_ARCADE -> "2D_Neon" to 0f
        GameCategory.LOGIC_GRID, GameCategory.WORD_CIPHER -> "2D_Paper" to 0f
        GameCategory.ANTISTRESS_ZEN -> "3D_PBR" to 14f
        else -> if (g == GameId.LIQUID_SORT) "2D_Shader" to 0f else "2.5D_Tilt" to 10f
    }

    private fun shaderForLegacy(g: GameId): String = when (g.category) {
        GameCategory.BOARD_BOT -> "WOOD_SPECULAR"
        GameCategory.CARDS_ARCADE -> "FOIL_SHIMMER"
        GameCategory.PARTY_PHYSICS, GameCategory.ACTION_ARCADE -> "NEON_RIPPLE"
        GameCategory.LOGIC_GRID, GameCategory.WORD_CIPHER -> "INK_RIPPLE"
        else -> if (g == GameId.LIQUID_SORT) "LIQUID_WAVE" else "FOIL_SHIMMER"
    }

    /**
     * Complete 5,000-Game Global World Catalog (`G0001`..`G5000`):
     *  - #1–#70    : Individually Handcrafted Flagship Games (with #1–#30 Free Starters!)
     *  - #71–#100  : 30 Standalone Hero Engine Hits
     *  - #101–#5000: 4,900 Global World Games across all 40 Core Engines & 10 Global Pillars
     */
    val allGames: List<VaultGame> by lazy {
        val list = ArrayList<VaultGame>(5000)

        // #1–#70: Handcrafted Flagship Games
        GameId.entries.forEach { g ->
            val (dim, tilt) = dimensionForLegacy(g)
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
                howToPlay = g.howToPlaySteps(),
                worldCode = "G${g.number.toString().padStart(4, '0')}",
                worldEngineId = "LEGACY_${g.name}",
                pillar = g.category.label,
                dimension = dim,
                cameraTiltDeg = tilt,
                shaderPreset = shaderForLegacy(g),
                screenLayout = layoutForLegacy(g),
                isFreeStarter = g.number <= 30
            )
        }

        // #71–#100: 30 Standalone Hero Engine Hits
        list += CuratedFlagship100.buildDistinct30(startNum = list.size + 1)

        // #101–#5000: 4,900 Global World Games across 40 Core Engines & 10 Pillars
        val existingTitles = list.map { it.title }.toSet()
        list += WorldCatalog5000.buildRemaining4900(startNum = list.size + 1, existingTitles = existingTitles)

        list
    }

    val flagships100: List<VaultGame> by lazy { allGames.take(100) }

    /** Older legacy twins superseded by upgraded 3D/120fps flagships — excluded from player browsing so zero duplicates appear. */
    private val DUPLICATE_LEGACY_TWIN_IDS: Set<String> = setOf(
        GameId.STACK_TOWER.id,
        GameId.TANK_BATTLE_2P.id,
        GameId.SUMO_RING_2P.id,
        GameId.NEWTON_CRADLE_ZEN.id,
        GameId.ZEN_SAND_GARDEN.id
    )

    /** World catalog base titles that duplicate an already-present handcrafted Flagship — excluded from player browsing. */
    private val OVERLAPPING_WORLD_BASE_TITLES: Set<String> = setOf(
        "International Chess",
        "American Checkers",
        "Reversi Classic 8x8",
        "Classic 4-Player Ludo",
        "Snakes & Ladders Temple",
        "Kalah Classic",
        "Indian Carrom Classic",
        "International Backgammon",
        "Dots & Boxes Classic",
        "Gomoku Five-in-a-Row",
        "Hex Connection 11x11",
        "Tank Ricochet 2P",
        "Sumo Ring Push 2P",
        "Infinite Bubble Pop",
        "Newton's Steel Cradle",
        "Bamboo Wind Chimes",
        "ABC Letter Tracing",
        "123 Number Tracing",
        "9-Piece Kids Jigsaw",
        "Animal Coloring Book",
        "Minesweeper Beginner",
        "Klondike Draw-1",
        "Spider 1-Suit",
        "FreeCell Classic",
        "TriPeaks Resort",
        "Classic 9x9 Sudoku",
        "Mini 6x6 Sudoku",
        "Kakuro Cross-Sums",
        "Nonogram 10x10",
        "Slitherlink Fences",
        "Mahjong Shanghai",
        "Block Dominoes",
        "Draw Dominoes",
        "8-Ball Billiards",
        "Air Hockey 2P",
        "Brick Breaker Neon",
        "Snake Classic",
        "Flappy Tap Wing",
        "Water Sort Classic",
        "2048 Classic",
        "Block Blast 8x8",
        "Wordle 5-Letter",
        "Crossword Mini 5x5",
        "Word Search Classic",
        "Blackjack 21 Classic",
        "Yatzy 5-Dice"
    )

    /**
     * Flagships whose GAMEPLAY duplicates another flagship (same core loop, different art) —
     * hidden so every game on the shelf plays genuinely differently.
     *  - Infinite Bubble Wrap  ≈ Silicone Pop-It 3D (bubble popping)
     *  - Ballz Volley Bounce   ≈ Brick Breaker Chain (multi-ball numbered-block volley, already polished)
     */
    private val GAMEPLAY_TWIN_IDS: Set<String> = setOf(
        GameId.BUBBLE_WRAP_ZEN.id,
        "ballz_volley_bounce"
    )

    /**
     * World engine families with no flagship representative that still offer a genuinely new core loop.
     * One hand-picked representative each (everything else in the world catalog is a reskin of a flagship).
     */
    private val DISTINCT_WORLD_ENGINE_REPS: Set<EngineFamily> = setOf(
        EngineFamily.LANE_RUNNER
    )

    /** Genuinely distinct Flagship games: zero legacy twins and zero gameplay twins. */
    val uniqueFlagships: List<VaultGame> by lazy {
        flagships100.filterNot { it.id in DUPLICATE_LEGACY_TWIN_IDS || it.id in GAMEPLAY_TWIN_IDS }
    }

    /**
     * THE player-facing catalog: only real, distinct games (~94) — every one plays differently.
     * All reskins ("— Master", "— Tokyo Club", recoloured world variants of the same engine) are hidden.
     * `allGames` is kept only for id lookups / legacy challenge codes.
     */
    val uniqueGames: List<VaultGame> by lazy {
        val result = ArrayList<VaultGame>(uniqueFlagships)
        val seenTitles = result.map { it.title.lowercase() }.toMutableSet()
        DISTINCT_WORLD_ENGINE_REPS.forEach { fam ->
            allGames.drop(100).firstOrNull { g ->
                g.engineFamily == fam && !g.title.contains(" — ") && g.title !in OVERLAPPING_WORLD_BASE_TITLES
            }?.let { g -> if (seenTitles.add(g.title.lowercase())) result += g }
        }
        result
    }

    /** Count of genuinely distinct games shown to players. */
    val distinctGameCount: Int get() = uniqueGames.size

    /**
     * Legacy wide view (95 flagships + every non-suffixed world base title). Not shown to players —
     * kept for QA audits of the world catalog.
     */
    val worldBaseTitleGames: List<VaultGame> by lazy {
        val seenNormalized = HashSet<String>(512)
        val result = ArrayList<VaultGame>(420)
        fun norm(title: String): String = title.lowercase().replace(Regex("[^a-z0-9]+"), " ").trim()

        uniqueFlagships.forEach { g ->
            if (seenNormalized.add(norm(g.title))) {
                result += g
            }
        }
        allGames.drop(100).forEach { g ->
            // Drop every suffixed reskin clone ("— Master", "— Zen", "— Tokyo Club", etc.) & flagship overlap
            if (!g.title.contains(" — ") && g.title !in OVERLAPPING_WORLD_BASE_TITLES) {
                if (seenNormalized.add(norm(g.title))) {
                    result += g
                }
            }
        }
        result
    }

    /** Zero-duplicate Kids Safe collection with distinct icons and categories. */
    val uniqueKidsSafeGames: List<VaultGame> by lazy {
        uniqueGames.filter { it.isKidsSafe }
    }

    /**
     * Authoritative list of games upgraded & visually QA-verified to Play Store Studio standard
     * (Art-Deco Victory Card, native OS Share Sheet, SFX-on/Music-off, infinite Easy -> Master levels).
     * Add each game ID here one by one as it finishes full Play Store polish!
     */
    val POLISHED_READY_IDS: List<String> = listOf(
        GameId.POOL_8_BALL.id,
        GameId.CARROM_FLICK.id,
        GameId.AIR_HOCKEY_2P.id,
        GameId.CHESS_BOT.id,
        GameId.SUDOKU_CLASSIC.id,
        GameId.LIQUID_SORT.id,
        "star_blaster_wing",
        GameId.LUDO_RACE.id,
        GameId.SNAKES_LADDERS.id,
        GameId.BLOCK_CLEAR.id,
        GameId.GEM_CRUSH.id,
        GameId.KLONDIKE_SOLITAIRE.id,
        GameId.CHECKERS_BOT.id,
        GameId.REVERSI_BOT.id,
        GameId.TILE_2048.id,
        GameId.FIVE_LETTER_GUESS.id,
        "club_21_blackjack",
        GameId.MINESWEEPER.id,
        GameId.FOUR_IN_ROW_BOT.id,
        GameId.COLOR_FLOW.id,
        GameId.BRICK_BREAKER.id,
        "color_match_4p_classic",
        GameId.DOTS_AND_BOXES.id,
        GameId.MANCALA_KALAH.id,
        GameId.MINI_SUDOKU_6X6.id,
        GameId.YATZY_DICE.id,
        GameId.CLASSIC_SNAKE.id,
        GameId.SPIDER_SOLITAIRE.id,
        GameId.FREECELL_SOLITAIRE.id,
        GameId.TRIPEAKS_SOLITAIRE.id,
        GameId.MAHJONG_PAIRS.id,
        GameId.UNBLOCK_ESCAPE.id,
        GameId.ULTIMATE_TTT.id,
        GameId.NONOGRAM_PICROSS.id,
        GameId.CROWN_QUEENS.id,
        GameId.NAVAL_GRID.id,
        GameId.BACKGAMMON_CLASSIC.id
    )

    val polishedReadyGames: List<VaultGame> by lazy {
        POLISHED_READY_IDS.mapNotNull { id -> byId(id) }
    }

    private val byIdMap: Map<String, VaultGame> by lazy { allGames.associateBy { it.id } }
    private val byWorldCodeMap: Map<String, VaultGame> by lazy { allGames.associateBy { it.worldCode } }

    fun byId(id: String): VaultGame? = byIdMap[id] ?: byWorldCodeMap[id]
    fun fromId(id: String): VaultGame = byId(id) ?: allGames.first()
    fun fromLegacy(gameId: GameId): VaultGame = byIdMap[gameId.id] ?: allGames.first()
    fun byCategory(category: GameCategory): List<VaultGame> = uniqueGames.filter { it.category == category }
    fun byTab(tab: VaultTab): List<VaultGame> = when (tab) {
        VaultTab.HOME -> uniqueGames
        else -> uniqueGames.filter { it.category.tab == tab }
    }
}
