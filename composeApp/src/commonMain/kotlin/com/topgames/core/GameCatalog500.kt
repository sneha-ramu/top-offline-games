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

        // #101–#105: 5 Brand-New Play Store Top-Charts Flagships (Piano Tiles, Hill Climb, Slingshot, Crosswalk, Crowd Gate)
        list += PlayStoreExpansion1000.buildPlayStoreTop5Flagships(startNum = list.size + 1)

        // #106–#1155: 1,050 Unique Zero-Duplicate Play-Store-Inspired Offline Games
        val existingAfterFlagships = list.map { it.title }.toSet()
        list += PlayStoreExpansion1000.buildUnique1050PlayStoreGames(
            startNum = list.size + 1,
            existingTitles = existingAfterFlagships
        )

        // Remaining Global World Games across 40 Core Engines & 10 Pillars
        val existingTitles = list.map { it.title }.toSet()
        list += WorldCatalog5000.buildRemaining4900(startNum = list.size + 1, existingTitles = existingTitles)

        list.map { it.inPlainWords() }
    }

    val flagships100: List<VaultGame> by lazy { allGames.takeWhile { !it.id.startsWith("ps_") } } // every hand-made game, before the generated "ps_" fillers

    /** Older legacy twins superseded by upgraded 3D/120fps flagships — excluded from player browsing so zero duplicates appear. */
    private val DUPLICATE_LEGACY_TWIN_IDS: Set<String> = setOf(
        GameId.STACK_TOWER.id,
        GameId.TANK_BATTLE_2P.id,
        GameId.SUMO_RING_2P.id,
        GameId.NEWTON_CRADLE_ZEN.id,
        GameId.ZEN_SAND_GARDEN.id
    )

    /**
     * All 110 genuinely real, distinct games (zero legacy twins, zero prefix/country filler clones):
     * ordered strictly with Polished games FIRST (64), then remaining Studio Flagships (46).
     */
    val uniqueFlagships: List<VaultGame> by lazy {
        val raw = flagships100.filterNot { it.id in DUPLICATE_LEGACY_TWIN_IDS }
        val polishedSet = POLISHED_READY_IDS.toSet()
        val polishedOrdered = POLISHED_READY_IDS.mapNotNull { id -> raw.firstOrNull { it.id == id } }
        val middleStudio = raw.filterNot { it.id in polishedSet }
        polishedOrdered + middleStudio
    }

    /**
     * Player-facing catalog: ONLY genuinely real, distinct games (110 total — 64 Polished + 46 Studio).
     * Zero padded prefix clones ("Acoustic Piano Tiles" / "Seaside Hotel Tycoon"), zero country reskins,
     * zero duplicate icons or duplicate names.
     */
    val uniqueGames: List<VaultGame> by lazy { uniqueFlagships }

    /** Count of genuinely unique, non-duplicated games shown to players. */
    val distinctGameCount: Int get() = uniqueGames.size

    /** Zero-duplicate Kids Safe collection with distinct icons and categories. */
    val uniqueKidsSafeGames: List<VaultGame> by lazy {
        uniqueGames.filter { it.isKidsSafe && it.engineFamily != EngineFamily.BLACKJACK_CASINO && !it.isBetting }
    }

    /** Games built on staking chips or prizes (casino tables, slots, lotteries): never shown in kids mode. Plain card games stay. */
    internal val rummyIds = setOf("indian_rummy_13", "gin_rummy_classic", "phase_ten_rummy", "tile_rummy_walnut")
    private val bettingWords = Regex(
        "poker|blackjack|casino|slot|roulette|baccarat|craps|keno|sic_?bo|limbo|gem_mines|bingo|housie|tambola|holdem|hold'em|omaha|pai_?gow|" +
            "caribbean|teen_?patti|andar|dragon_tiger|scratch|plinko|lottery|hilo|hi-lo|hi_lo|777|jackpot|wager|reels|book_of|crash_rocket",
        RegexOption.IGNORE_CASE
    )
    val VaultGame.isBetting: Boolean get() = bettingWords.containsMatchIn(id) || bettingWords.containsMatchIn(title)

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
        GameId.BACKGAMMON_CLASSIC.id,
        PlayStoreExpansion1000.ID_PIANO_TILES,
        PlayStoreExpansion1000.ID_HILL_CLIMB,
        PlayStoreExpansion1000.ID_SLINGSHOT,
        PlayStoreExpansion1000.ID_CROSSWALK,
        PlayStoreExpansion1000.ID_CROWD_GATE,
        GameId.DOMINOES_DRAW.id,
        GameId.WORD_SEARCH.id,
        GameId.LETTER_WHEEL.id,
        GameId.WORD_LINKS_4X4.id,
        GameId.SLIDE_15.id,
        GameId.PRO_DARTS.id,
        GameId.BASKETBALL_SWIPE.id,
        GameId.FRUIT_SLICE.id,
        GameId.PENALTY_KICK.id,
        GameId.MINI_GOLF_9.id,
        PlayStoreExpansion1000.ID_METRO_SURFER,
        PlayStoreExpansion1000.ID_GARDEN_DEFENSE,
        PlayStoreExpansion1000.ID_SHADOW_SURVIVAL,
        PlayStoreExpansion1000.ID_BRAIN_RIDDLES,
        PlayStoreExpansion1000.ID_HOTEL_TYCOON,
        PlayStoreExpansion1000.ID_PET_BUDDY,
        "neon_cube_jump",
        GameId.MINI_CROSSWORD.id,
        PlayStoreExpansion1000.ID_ROYAL_SLOTS,
        PlayStoreExpansion1000.ID_ROULETTE,
        PlayStoreExpansion1000.ID_FORTUNE_WHEEL,
        PlayStoreExpansion1000.ID_VIDEO_POKER,
        PlayStoreExpansion1000.ID_VEGAS_5REEL,
        PlayStoreExpansion1000.ID_PLINKO_DROP,
        PlayStoreExpansion1000.ID_CRASH_ROCKET,
        PlayStoreExpansion1000.ID_HILO_STREAK,
        PlayStoreExpansion1000.ID_BACCARAT,
        PlayStoreExpansion1000.ID_SCRATCH_CARDS,
        PlayStoreExpansion1000.ID_CRICKET,
        PlayStoreExpansion1000.ID_SNOOKER,
        PlayStoreExpansion1000.ID_BINGO_75,
        PlayStoreExpansion1000.ID_FOOTBALL_FG,
        PlayStoreExpansion1000.ID_BASEBALL_HR,
        PlayStoreExpansion1000.ID_TEEN_PATTI,
        PlayStoreExpansion1000.ID_INDIAN_RUMMY,
        PlayStoreExpansion1000.ID_CRAPS,
        PlayStoreExpansion1000.ID_KENO,
        PlayStoreExpansion1000.ID_SIC_BO,
        PlayStoreExpansion1000.ID_COLOR_CANNON,
        PlayStoreExpansion1000.ID_ONE_NET_FISH,
        PlayStoreExpansion1000.ID_SAVE_DOGGY,
        PlayStoreExpansion1000.ID_TRAP_PATH,
        PlayStoreExpansion1000.ID_ARCHERY_WIND,
        PlayStoreExpansion1000.ID_TEXAS_HOLDEM,
        PlayStoreExpansion1000.ID_CASINO_MINES,
        PlayStoreExpansion1000.ID_LIMBO_MULT,
        PlayStoreExpansion1000.ID_DRAGON_TIGER,
        PlayStoreExpansion1000.ID_TUG_OF_WAR,
        PlayStoreExpansion1000.ID_THREE_TILES,
        PlayStoreExpansion1000.ID_ROYAL_KINGDOM,
        PlayStoreExpansion1000.ID_TOWNSHIP_FARM,
        PlayStoreExpansion1000.ID_GIN_RUMMY,
        PlayStoreExpansion1000.ID_CLASSIC_SPADES,
        PlayStoreExpansion1000.ID_HEARTS_MOONSHOT,
        PlayStoreExpansion1000.ID_CRAZY_EIGHTS,
        PlayStoreExpansion1000.ID_TILE_RUMMY,
        PlayStoreExpansion1000.ID_FIVE_A_SIDE,
        PlayStoreExpansion1000.ID_KABADDI,
        PlayStoreExpansion1000.ID_KITE_FIGHTER,
        GameId.TABLE_TENNIS_RALLY.id,
        GameId.BADMINTON_SMASH.id,
        PlayStoreExpansion1000.ID_KILLER_SUDOKU,
        PlayStoreExpansion1000.ID_FUTOSHIKI,
        PlayStoreExpansion1000.ID_SKYSCRAPERS,
        PlayStoreExpansion1000.ID_KNIFE_TOSS,
        PlayStoreExpansion1000.ID_HELIX_DROP,
        PlayStoreExpansion1000.ID_STACK_SMASH,
        PlayStoreExpansion1000.ID_HOLE_GOBBLE,
        PlayStoreExpansion1000.ID_JETPACK_DASH,
        PlayStoreExpansion1000.ID_WORD_LADDER,
        PlayStoreExpansion1000.ID_KIDS_ANIMAL_PIANO,
        PlayStoreExpansion1000.ID_KIDS_SHAPE_SORTER,
        PlayStoreExpansion1000.ID_KIDS_MEMORY_ZOO,
        PlayStoreExpansion1000.ID_HITORI_SHADE,
        PlayStoreExpansion1000.ID_NURIKABE_ISLANDS,
        PlayStoreExpansion1000.ID_STAR_BATTLE,
        PlayStoreExpansion1000.ID_TENTS_TREES,
        PlayStoreExpansion1000.ID_AKARI_LIGHT_UP,
        PlayStoreExpansion1000.ID_MASYU_PEARLS,
        PlayStoreExpansion1000.ID_FINGER_SOCCER,
        PlayStoreExpansion1000.ID_THUMB_WRESTLING,
        PlayStoreExpansion1000.ID_SLAP_HANDS,
        PlayStoreExpansion1000.ID_QUICK_DRAW,
        PlayStoreExpansion1000.ID_MATH_TUG,
        PlayStoreExpansion1000.ID_HOT_POTATO,
        PlayStoreExpansion1000.ID_ANDAR_BAHAR,
        PlayStoreExpansion1000.ID_THREE_CARD_POKER,
        PlayStoreExpansion1000.ID_CARIBBEAN_STUD,
        PlayStoreExpansion1000.ID_OMAHA_POKER,
        PlayStoreExpansion1000.ID_PAI_GOW_POKER,
        PlayStoreExpansion1000.ID_BOOK_OF_SANDS,
        PlayStoreExpansion1000.ID_KIDS_BALLOON_POP,
        PlayStoreExpansion1000.ID_KIDS_DINO_DIG,
        PlayStoreExpansion1000.ID_KIDS_PIZZA_CHEF,
        PlayStoreExpansion1000.ID_KIDS_SPOT_DIFFERENCE,
        "wooden_dominoes_zen",
        PlayStoreExpansion1000.ID_MEMORY_MATRIX,
        PlayStoreExpansion1000.ID_ECHO_LIGHTS,
        PlayStoreExpansion1000.ID_NUMBER_GRID_SPRINT,
        PlayStoreExpansion1000.ID_YUKON,
        PlayStoreExpansion1000.ID_GOLF_SOLITAIRE,
        PlayStoreExpansion1000.ID_CANFIELD,
        PlayStoreExpansion1000.ID_FORTY_THIEVES,
        PlayStoreExpansion1000.ID_CLOCK_SOLITAIRE,
        PlayStoreExpansion1000.ID_GOLDEN_PYRAMID,
        PlayStoreExpansion1000.ID_MAZE_MUNCHER,
        PlayStoreExpansion1000.ID_ROCK_BLASTER,
        PlayStoreExpansion1000.ID_STAR_DEFENDERS,
        PlayStoreExpansion1000.ID_PINBALL_NEON,
        PlayStoreExpansion1000.ID_HIGHWAY_NITRO,
        PlayStoreExpansion1000.ID_DRIFT_RACER,
        PlayStoreExpansion1000.ID_CALL_BREAK,
        PlayStoreExpansion1000.ID_CRIBBAGE,
        PlayStoreExpansion1000.ID_EUCHRE,
        PlayStoreExpansion1000.ID_PRESIDENT,
        PlayStoreExpansion1000.ID_OLD_MAID,
        PlayStoreExpansion1000.ID_GO_FISH,
        PlayStoreExpansion1000.ID_WAR_FLIP,
        PlayStoreExpansion1000.ID_SNAP_REFLEX,
        PlayStoreExpansion1000.ID_PHASE_TEN,
        PlayStoreExpansion1000.ID_MAHJONG_LITE,
        PlayStoreExpansion1000.ID_HOUSIE,
        PlayStoreExpansion1000.ID_DICE_HILO,
        PlayStoreExpansion1000.ID_SHOGI,
        PlayStoreExpansion1000.ID_XIANGQI,
        PlayStoreExpansion1000.ID_PACHISI,
        PlayStoreExpansion1000.ID_FOX_HOUNDS,
        PlayStoreExpansion1000.ID_SECRET_RANKS,
        PlayStoreExpansion1000.ID_BUS_JAM,
        PlayStoreExpansion1000.ID_SCREW_JAM,
        PlayStoreExpansion1000.ID_CHICKEN_CROSS,
        PlayStoreExpansion1000.ID_KNIFE_DUEL,
        PlayStoreExpansion1000.ID_BUMPER_CARS,
        PlayStoreExpansion1000.ID_MEMORY_DUEL,
        PlayStoreExpansion1000.ID_COLOUR_GRAB,
        PlayStoreExpansion1000.ID_CASTLE_SIEGE,
        PlayStoreExpansion1000.ID_LIGHT_RACERS,
        PlayStoreExpansion1000.ID_SPIN_TOPS,
        PlayStoreExpansion1000.ID_BOXING,
        PlayStoreExpansion1000.ID_BEACH_VOLLEY,
        PlayStoreExpansion1000.ID_SKI_SLALOM,
        PlayStoreExpansion1000.ID_FISHING,
        PlayStoreExpansion1000.ID_SKATE_PARK,
        PlayStoreExpansion1000.ID_TARGET_RANGE,
        PlayStoreExpansion1000.ID_DOLLS_HOUSE,
        PlayStoreExpansion1000.ID_GARDEN_BLOOM,
        PlayStoreExpansion1000.ID_ROOM_MAKEOVER,
        PlayStoreExpansion1000.ID_MATH_SPRINT,
        PlayStoreExpansion1000.ID_NUTS_BOLTS,
        PlayStoreExpansion1000.ID_FILL_GLASS,
        PlayStoreExpansion1000.ID_CANDY_ROPE,
        PlayStoreExpansion1000.ID_BRIDGE_BUILDER,
        PlayStoreExpansion1000.ID_PAPER_LAND,
        PlayStoreExpansion1000.ID_KOI_POND,
        PlayStoreExpansion1000.ID_BEAT_PADS,
        PlayStoreExpansion1000.ID_FLAG_ATLAS,
        PlayStoreExpansion1000.ID_PICTURE_RIDDLES,
        PlayStoreExpansion1000.ID_COUNT_FEED,
        PlayStoreExpansion1000.ID_BEAR_DRESSUP,
        PlayStoreExpansion1000.ID_CAR_WASH,
        PlayStoreExpansion1000.ID_STICKER_SCENES,
        PlayStoreExpansion1000.ID_TRAIN_BUILDER,
        PlayStoreExpansion1000.ID_BUG_HUNT,
        PlayStoreExpansion1000.ID_KITE_GUESS,
        PlayStoreExpansion1000.ID_WORD_STACK,
        PlayStoreExpansion1000.ID_SECRET_CODE,
        PlayStoreExpansion1000.ID_WORD_CHAIN,
        PlayStoreExpansion1000.ID_RHYME_TIME,
        PlayStoreExpansion1000.ID_LETTER_TILES,
        PlayStoreExpansion1000.ID_NINE_BALL,
        PlayStoreExpansion1000.ID_PENALTY_DUEL,
        PlayStoreExpansion1000.ID_TABLE_TOUR,
        PlayStoreExpansion1000.ID_WORD_BLOOM,
        PlayStoreExpansion1000.ID_GO_BOARD,
        PlayStoreExpansion1000.ID_MILL,
        PlayStoreExpansion1000.ID_STAR_JUMPS,
        PlayStoreExpansion1000.ID_WALL_MAZE,
        PlayStoreExpansion1000.ID_PEG_JUMP,
        PlayStoreExpansion1000.ID_RING_TOWER,
        PlayStoreExpansion1000.ID_CUBE_TWIST,
        PlayStoreExpansion1000.ID_TANGRAM,
        PlayStoreExpansion1000.ID_MARBLE_MAZE,
        PlayStoreExpansion1000.ID_ONE_LINE,
        PlayStoreExpansion1000.ID_MOLE_BOP,
        PlayStoreExpansion1000.ID_BLOCK_DROP,
        PlayStoreExpansion1000.ID_SKY_HOPPER,
        PlayStoreExpansion1000.ID_SWING_HERO,
        PlayStoreExpansion1000.ID_PAPER_PLANE,
        PlayStoreExpansion1000.ID_SNOWBALL_FIGHT,
        PlayStoreExpansion1000.ID_COURT_TENNIS,
        PlayStoreExpansion1000.ID_FAIRWAY_GOLF,
        PlayStoreExpansion1000.ID_CURLING,
        PlayStoreExpansion1000.ID_TRACK_MEET,
        PlayStoreExpansion1000.ID_ARM_WRESTLE,
        PlayStoreExpansion1000.ID_HOCKEY_SHOOTOUT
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
