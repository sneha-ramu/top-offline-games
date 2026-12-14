package com.topgames.core

import kotlinx.serialization.Serializable

enum class VaultTab(val id: String, val label: String, val title: String) {
    HOME("home", "Home", "Top Offline Games"),
    DAILY("daily", "Daily & Hits", "Daily Brain Shorts & Viral Hits"),
    BOARD("board", "Board & Bot", "Classic Tabletop vs Thinking Bot"),
    LOGIC("logic", "Logic Grids", "Deep Logic & Grid Puzzles"),
    WORDS("words", "Words", "Word, Crossword & Cipher Vault"),
    ARCADE("arcade", "Cards & Arcade", "Solitaire, Dice & One-Thumb Arcade");

    companion object {
        fun fromId(id: String): VaultTab = entries.firstOrNull { it.id == id } ?: HOME
    }
}

enum class GameCategory(val tab: VaultTab, val label: String, val accentHex: Long) {
    DAILY_VIRAL(VaultTab.DAILY, "Daily & Viral", 0xFF6366F1),
    BOARD_BOT(VaultTab.BOARD, "Board & Bot", 0xFFD97706),
    LOGIC_GRID(VaultTab.LOGIC, "Logic Grids", 0xFF0EA5E9),
    WORD_CIPHER(VaultTab.WORDS, "Word & Cipher", 0xFF10B981),
    CARDS_ARCADE(VaultTab.ARCADE, "Cards & Arcade", 0xFFEC4899)
}

enum class VaultThemeMode(val id: String, val label: String, val subtitle: String) {
    OBSIDIAN_DARK("obsidian", "Obsidian OLED", "Low-glare dark studio for flights & night commutes"),
    DAYLIGHT_PAPER("daylight", "Daylight Paper", "Crisp warm editorial ivory for bright daylight"),
    EMERALD_CLUB("emerald", "Club Felt", "Classic tabletop emerald & brushed gold accents");

    companion object {
        fun fromId(id: String): VaultThemeMode = entries.firstOrNull { it.id == id } ?: OBSIDIAN_DARK
    }
}

enum class BotSkillLevel(val id: String, val label: String, val depth: Int, val eloTag: String) {
    CASUAL("casual", "Casual", 1, "~900 ELO"),
    CLUB("club", "Club", 2, "~1450 ELO"),
    GRANDMASTER("grandmaster", "Master", 3, "~1900 ELO");

    companion object {
        fun fromId(id: String): BotSkillLevel = entries.firstOrNull { it.id == id } ?: CLUB
    }
}

/**
 * All 50 Offline Games in Top Offline Games — strictly zero ads, zero internet,
 * trademark-safe original implementations across 5 clean tabs.
 */
enum class GameId(
    val id: String,
    val number: Int,
    val title: String,
    val subtitle: String,
    val category: GameCategory,
    val accentHex: Long,
    val badge: String,
    val supportsThinkingBot: Boolean = false,
    val supportsDailySeed: Boolean = true
) {
    // ==================== TAB 1: DAILY BRAIN SHORTS & VIRAL HITS (1–10) ====================
    BLOCK_CLEAR(
        "block_clear", 1, "Block Clear 8×8",
        "Place 3 polyomino blocks to clear rows & columns with combo chains",
        GameCategory.DAILY_VIRAL, 0xFF6366F1, "VIRAL"
    ),
    GEM_CRUSH(
        "gem_crush", 2, "Gem Crush Match-3",
        "Swap sparkling gems for cascades, bombs & endless level targets",
        GameCategory.DAILY_VIRAL, 0xFFEC4899, "HIT"
    ),
    LIQUID_SORT(
        "liquid_sort", 3, "Liquid Sort",
        "Pour vibrant liquids between flasks until every vial is pure",
        GameCategory.DAILY_VIRAL, 0xFF06B6D4, "CALM"
    ),
    TILE_2048(
        "tile_2048", 4, "2048 Tile Merge",
        "Slide and fuse powers of 2 with unlimited undo & best score",
        GameCategory.DAILY_VIRAL, 0xFFF59E0B, "CLASSIC"
    ),
    CROWN_QUEENS(
        "crown_queens", 5, "Crown Queens",
        "Place 1 crown per row, column & color zone with zero touching",
        GameCategory.DAILY_VIRAL, 0xFF8B5CF6, "DAILY"
    ),
    SUN_MOON_BINARY(
        "sun_moon_binary", 6, "Sun & Moon",
        "Balance suns & moons with max 2 in a row and = / × clues",
        GameCategory.DAILY_VIRAL, 0xFFEAB308, "DAILY"
    ),
    PATH_ZIP(
        "path_zip", 7, "Path Zip",
        "Draw one unbroken trail from 1 to N covering every single tile",
        GameCategory.DAILY_VIRAL, 0xFF14B8A6, "DAILY"
    ),
    MINI_SUDOKU_6X6(
        "mini_sudoku_6x6", 8, "Mini 6×6 Sudoku",
        "Fast 90-second commuter Sudoku with instant error check",
        GameCategory.DAILY_VIRAL, 0xFF3B82F6, "DAILY"
    ),
    FIVE_LETTER_GUESS(
        "five_letter_guess", 9, "Five-Letter Guess",
        "Crack the hidden 5-letter word in 6 tries — unlimited offline play",
        GameCategory.DAILY_VIRAL, 0xFF10B981, "DAILY"
    ),
    WORD_LINKS_4X4(
        "word_links_4x4", 10, "Word Links 4×4",
        "Group 16 words into 4 clever hidden connections before 4 mistakes",
        GameCategory.DAILY_VIRAL, 0xFFA855F7, "DAILY"
    ),

    // ==================== TAB 2: CLASSIC BOARD & THINKING AI BOT (11–22) ====================
    CHESS_BOT(
        "chess_bot", 11, "Chess vs Thinking Bot",
        "Full 8×8 legal Chess with Alpha-Beta Minimax AI & 2-Player mode",
        GameCategory.BOARD_BOT, 0xFFD97706, "AI BOT", supportsThinkingBot = true
    ),
    CHECKERS_BOT(
        "checkers_bot", 12, "Checkers / Draughts",
        "8×8 jumps, multi-captures & King promotion vs Thinking Bot",
        GameCategory.BOARD_BOT, 0xFFEF4444, "AI BOT", supportsThinkingBot = true
    ),
    REVERSI_BOT(
        "reversi_bot", 13, "Reversi / Othello",
        "Flip opponent discs & lock down corners against a strategic AI",
        GameCategory.BOARD_BOT, 0xFF10B981, "AI BOT", supportsThinkingBot = true
    ),
    FOUR_IN_ROW_BOT(
        "four_in_row_bot", 14, "Four-in-a-Row",
        "Drop discs into the 7×6 rack vs Alpha-Beta Bot or 2P Pass-and-Play",
        GameCategory.BOARD_BOT, 0xFF3B82F6, "AI BOT", supportsThinkingBot = true
    ),
    DOTS_AND_BOXES(
        "dots_and_boxes", 15, "Dots & Boxes",
        "Claim boxes & trigger chain captures vs smart Bot or friend",
        GameCategory.BOARD_BOT, 0xFF8B5CF6, "AI BOT", supportsThinkingBot = true
    ),
    MANCALA_KALAH(
        "mancala_kalah", 16, "Mancala (Kalah)",
        "Sow seeds, steal opposite pits & earn bonus turns vs Bot",
        GameCategory.BOARD_BOT, 0xFFB45309, "AI BOT", supportsThinkingBot = true
    ),
    ULTIMATE_TTT(
        "ultimate_ttt", 17, "Tic-Tac-Toe & 9×9",
        "Classic 3×3 unbeatable Minimax Bot + strategic 9×9 Ultimate mode",
        GameCategory.BOARD_BOT, 0xFF06B6D4, "AI BOT", supportsThinkingBot = true
    ),
    LUDO_RACE(
        "ludo_race", 18, "Ludo Classic",
        "Roll the die, land on safe stars & race home vs offline Bots",
        GameCategory.BOARD_BOT, 0xFFF43F5E, "BOT / 2P", supportsThinkingBot = true
    ),
    SNAKES_LADDERS(
        "snakes_ladders", 19, "Snakes & Ladders",
        "Climb wooden ladders & dodge snakes to tile 100 vs Bot or 2P",
        GameCategory.BOARD_BOT, 0xFF22C55E, "BOT / 2P", supportsThinkingBot = true
    ),
    NAVAL_GRID(
        "naval_grid", 20, "Naval Fleet Grid",
        "Hunt hidden ships on an 8×8 radar against a target-seeking Bot",
        GameCategory.BOARD_BOT, 0xFF0284C7, "AI BOT", supportsThinkingBot = true
    ),
    BACKGAMMON_CLASSIC(
        "backgammon_classic", 21, "Backgammon",
        "Roll twin dice, race 15 checkers home & bear off vs Bot",
        GameCategory.BOARD_BOT, 0xFF92400E, "AI BOT", supportsThinkingBot = true
    ),
    DOMINOES_DRAW(
        "dominoes_draw", 22, "Dominoes Draw",
        "Match double-six bone chains & empty your hand before the Bot",
        GameCategory.BOARD_BOT, 0xFF475569, "AI BOT", supportsThinkingBot = true
    ),

    // ==================== TAB 3: CLASSIC LOGIC & GRID PUZZLES (23–34) ====================
    SUDOKU_CLASSIC(
        "sudoku_classic", 23, "Classic 9×9 Sudoku",
        "Full 9×9 Sudoku with pencil notes, mistake check & smart hint",
        GameCategory.LOGIC_GRID, 0xFF2563EB, "CLASSIC"
    ),
    NONOGRAM_PICROSS(
        "nonogram_picross", 24, "Nonogram (Picross)",
        "Use row & column number clues to reveal crisp pixel art",
        GameCategory.LOGIC_GRID, 0xFF7C3AED, "LOGIC"
    ),
    MINESWEEPER(
        "minesweeper", 25, "Minesweeper",
        "First-tap safe guarantee, quick flag mode & crisp chord reveal",
        GameCategory.LOGIC_GRID, 0xFFDC2626, "CLASSIC"
    ),
    COLOR_FLOW(
        "color_flow", 26, "Color Flow",
        "Connect matching glowing nodes without crossing any pipes",
        GameCategory.LOGIC_GRID, 0xFF0EA5E9, "CALM"
    ),
    UNBLOCK_ESCAPE(
        "unblock_escape", 27, "Unblock Escape",
        "Slide wooden blocks clear so the crimson bar glides out the gate",
        GameCategory.LOGIC_GRID, 0xFFEA580C, "LOGIC"
    ),
    KAKURO_SUMS(
        "kakuro_sums", 28, "Kakuro Cross Sums",
        "Fill unique digits 1–9 matching every horizontal & vertical sum",
        GameCategory.LOGIC_GRID, 0xFF059669, "MATH"
    ),
    SLITHERLINK_LOOP(
        "slitherlink_loop", 29, "Slitherlink Loop",
        "Draw one continuous closed loop satisfying numbered cell sides",
        GameCategory.LOGIC_GRID, 0xFF4F46E5, "DEEP"
    ),
    SOKOBAN_CRATES(
        "sokoban_crates", 30, "Sokoban Crates",
        "Push every wooden crate onto glowing dock targets with undo",
        GameCategory.LOGIC_GRID, 0xFFD97706, "CLASSIC"
    ),
    TANGRAM_FIT(
        "tangram_fit", 31, "Polyomino Fit",
        "Rotate & place crisp geometric shapes to fill the board completely",
        GameCategory.LOGIC_GRID, 0xFFEC4899, "SPATIAL"
    ),
    LIGHTS_OUT(
        "lights_out", 32, "Lights Out",
        "Tap lamps to flip neighbors until the entire board goes dark",
        GameCategory.LOGIC_GRID, 0xFFF59E0B, "PURE"
    ),
    PIPE_ROTATE(
        "pipe_rotate", 33, "Pipe Circuit",
        "Spin copper pipes to deliver glowing power to every terminal",
        GameCategory.LOGIC_GRID, 0xFF06B6D4, "ZEN"
    ),
    SLIDE_15(
        "slide_15", 34, "15-Slide Puzzle",
        "Guaranteed-solvable 3×3 & 4×4 classic sliding number tile boards",
        GameCategory.LOGIC_GRID, 0xFF6366F1, "CLASSIC"
    ),

    // ==================== TAB 4: WORD, CROSSWORD & CIPHER VAULT (35–41) ====================
    MINI_CROSSWORD(
        "mini_crossword", 35, "Mini 5×5 Crossword",
        "Handcrafted offline 5×5 crosswords with Across & Down clues",
        GameCategory.WORD_CIPHER, 0xFF10B981, "DAILY"
    ),
    WORD_SEARCH(
        "word_search", 36, "Word Search",
        "Spot hidden words across Travel, Space, Food & World grids",
        GameCategory.WORD_CIPHER, 0xFF0EA5E9, "CALM"
    ),
    LETTER_WHEEL(
        "letter_wheel", 37, "Letter Wheel",
        "Tap letters around the wheel to unlock every hidden crossword slot",
        GameCategory.WORD_CIPHER, 0xFF8B5CF6, "WORD"
    ),
    SPELLING_HIVE(
        "spelling_hive", 38, "Spelling Honeycomb",
        "Build words from 7 honeycomb letters using the golden center letter",
        GameCategory.WORD_CIPHER, 0xFFEAB308, "DAILY"
    ),
    CRYPTOGRAM_QUOTES(
        "cryptogram_quotes", 39, "Cryptogram Quotes",
        "Decode substitution ciphers to reveal timeless wisdom quotes",
        GameCategory.WORD_CIPHER, 0xFF14B8A6, "CIPHER"
    ),
    WORD_RESCUE(
        "word_rescue", 40, "Word Rescue",
        "Guess letters before the rocket runs out of fuel — streak tracker",
        GameCategory.WORD_CIPHER, 0xFFF43F5E, "CLASSIC"
    ),
    IMPOSTOR_PARTY(
        "impostor_party", 41, "Impostor Word Party",
        "Pass-the-phone secret word party for 3–8 friends (zero Wi-Fi!)",
        GameCategory.WORD_CIPHER, 0xFF6366F1, "PARTY"
    ),

    // ==================== TAB 5: CARDS, DICE & ONE-THUMB ARCADE (42–50) ====================
    KLONDIKE_SOLITAIRE(
        "klondike_solitaire", 42, "Klondike Solitaire",
        "Draw-1 & Draw-3 classic solitaire with smart tap-to-move & undo",
        GameCategory.CARDS_ARCADE, 0xFF15803D, "CLASSIC"
    ),
    SPIDER_SOLITAIRE(
        "spider_solitaire", 43, "Spider Solitaire",
        "Build full King-to-Ace runs in calm 1-Suit & 2-Suit modes",
        GameCategory.CARDS_ARCADE, 0xFF1D4ED8, "CLASSIC"
    ),
    FREECELL_SOLITAIRE(
        "freecell_solitaire", 44, "FreeCell",
        "All cards visible — pure strategic solitaire with 4 free cells",
        GameCategory.CARDS_ARCADE, 0xFF0F766E, "STRATEGY"
    ),
    TRIPEAKS_SOLITAIRE(
        "tripeaks_solitaire", 45, "TriPeaks Solitaire",
        "Fast ±1 card streaks clearing three sunlit card pyramids",
        GameCategory.CARDS_ARCADE, 0xFFD97706, "FAST"
    ),
    MAHJONG_PAIRS(
        "mahjong_pairs", 46, "Mahjong Tile Match",
        "Match free carved ivory tiles with guaranteed-solvable deals",
        GameCategory.CARDS_ARCADE, 0xFFB91C1C, "ZEN"
    ),
    YATZY_DICE(
        "yatzy_dice", 47, "Yatzy 5-Dice",
        "Hold dice, roll 3 times & chase 5-of-a-kind solo or vs Bot",
        GameCategory.CARDS_ARCADE, 0xFF7C3AED, "BOT / 1P", supportsThinkingBot = true
    ),
    BRICK_BREAKER(
        "brick_breaker", 48, "Brick Breaker Chain",
        "Aim & fire glowing ball streams to shatter numbered blocks",
        GameCategory.CARDS_ARCADE, 0xFFEC4899, "ARCADE"
    ),
    CLASSIC_SNAKE(
        "classic_snake", 49, "Classic Snake",
        "Crisp retro grid snake with swipe, D-pad & keyboard arrows",
        GameCategory.CARDS_ARCADE, 0xFF22C55E, "ARCADE"
    ),
    STACK_TOWER(
        "stack_tower", 50, "Stack Tower",
        "One-tap timing precision — stack moving slabs to the stratosphere",
        GameCategory.CARDS_ARCADE, 0xFF0EA5E9, "REFLEX"
    );

    companion object {
        fun fromId(id: String): GameId = entries.firstOrNull { it.id == id } ?: BLOCK_CLEAR
        fun byCategory(cat: GameCategory): List<GameId> = entries.filter { it.category == cat }
    }
}

@Serializable
data class GameStats(
    val playedCount: Int = 0,
    val winsCount: Int = 0,
    val bestScore: Int = 0,
    val currentLevel: Int = 1
)

@Serializable
data class TopGamesConfig(
    val onboardingCompleted: Boolean = false,
    val themeModeId: String = VaultThemeMode.OBSIDIAN_DARK.id,
    val botSkillId: String = BotSkillLevel.CLUB.id,
    val soundEnabled: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val proLifetimeUnlocked: Boolean = true,
    val dailyStreak: Int = 1,
    val lastPlayedEpochDay: Long = 0L,
    val totalScorePoints: Int = 0,
    val completedDailyKeys: List<String> = emptyList(),
    val favoriteGameIds: List<String> = listOf(
        GameId.CHESS_BOT.id,
        GameId.BLOCK_CLEAR.id,
        GameId.CROWN_QUEENS.id,
        GameId.SUDOKU_CLASSIC.id
    ),
    val recentGameIds: List<String> = listOf(
        GameId.CHESS_BOT.id,
        GameId.BLOCK_CLEAR.id,
        GameId.LIQUID_SORT.id,
        GameId.FIVE_LETTER_GUESS.id
    ),
    val statsByGame: Map<String, GameStats> = emptyMap()
)
