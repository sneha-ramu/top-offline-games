package com.topgames.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.ui.graphics.vector.ImageVector
import com.topgames.core.*

/**
 * THE switch for betting games (casino, slots, poker, bingo, keno, scratch cards). While it is false they disappear
 * from every list, row, chip and search in this app, and the Casino row is gone. Kids mode never shows them either way.
 * It follows the build's feature flag ([CasinoGamesFlag]): on in debug builds, off in QA and release.
 */
val SHOW_CASINO_GAMES: Boolean get() = CasinoGamesFlag

/** A game played for chips: everything in the Casino kind. */
internal fun isBettingGame(g: VaultGame): Boolean = with(GameCatalog500) { g.isBetting } || Section.CASINO.has(g)

/**
 * The best-known, most-played games of their kind, best first. They lead the "Top games" row on Home
 * and come first in every other row and in All games. Edit freely: ids that are not in the app are skipped.
 */
internal val SpotlightIds = listOf(
    "pool_8_ball", "carrom_flick", "air_hockey_2p", "ludo_race", "gem_crush", "sudoku_classic",
    "super_over_cricket", "hill_climb_buggy", "pocket_pet_buddy", "township_farm_city", "kabaddi_raid", "impostor_party"
)

private val localMatches = setOf(
    "pool_8_ball", "carrom_flick", "kabaddi_raid", "pub_snooker_147", "uk_9ball_pool", "dominoes_draw",
    "mancala_kalah", "backgammon_classic", "yatzy_dice", "naval_grid", "shogi_board", "xiangqi_board",
    "kite_fighter", "war_speed_flip", "chicken_road_2p", "knife_duel_2p", "mental_math_sprint", "pachisi_cross"
)
internal val VaultGame.localMatch get() = id in localMatches
internal fun availableGames(casino: Boolean = SHOW_CASINO_GAMES) =
    if (casino) GameCatalog500.uniqueGames else GameCatalog500.uniqueGames.filterNot { isBettingGame(it) || it.id in GameCatalog500.rummyIds }

internal val TopGameIds: List<String> = SpotlightIds + listOf(
    "gem_crush",              // Sugar Pop
    "block_clear",            // Block Clear
    "chess_bot",              // Grandmaster Chess
    "ludo_race",              // Ludo
    "sudoku_classic",         // Sudoku
    "klondike_solitaire",     // Klondike
    "spider_solitaire",       // Spider
    "pool_8_ball",            // 8-Ball Pool
    "super_over_cricket",     // Cricket
    "carrom_flick",           // Carrom
    "snakes_ladders",         // Snakes & Ladders
    "color_match_4p_classic", // Colour Match cards
    "indian_rummy_13",        // Rummy
    "teen_patti_classic",     // Teen Patti
    "mahjong_pairs",          // Mahjong tiles
    "word_swipe_grid",        // Word Swipe
    "tile_2048",              // 2048
    "european_roulette",      // Roulette
    "club_21_blackjack",      // Blackjack
    "classic_snake",          // Snake
    "bubble_cannon_pop",      // Bubble Cannon
    "color_cannon_blast",     // Bubble shooter
    "ultimate_ttt",           // Noughts and crosses
    "four_in_row_bot",        // Four in a Row
    "dominoes_draw",          // Dominoes
    "air_hockey_2p"           // Air Hockey
).filterNot { it in SpotlightIds }

private val TopRank: Map<String, Int> by lazy { TopGameIds.withIndex().associate { (i, id) -> id to i } }

/** The three places at the bottom of the screen. */
internal enum class HomeTab(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Rounded.Home),
    ALL("All games", Icons.Rounded.GridView),
    LEARN("Little Learners", Icons.Rounded.School),
    MINE("My games", Icons.Rounded.Bookmark)
}

/** One kind of game: a row on Home, a chip in All games, a line in the side panel. A game may be in several. */
internal enum class Section(val title: String, val icon: ImageVector, val tint: Long) {
    RECENT("Recently played", Icons.Rounded.History, 0xFF7A3E8E),
    CONTINUE("Continue playing", Icons.Rounded.Bookmark, 0xFF7A3E8E),
    TOP("Top games", Icons.Rounded.EmojiEvents, 0xFFE59A0B),
    FAVOURITES("Favourites", Icons.Rounded.Favorite, 0xFFD8315B),
    FAMILY("Family", Icons.Rounded.FamilyRestroom, 0xFF399986),
    STRATEGY("Strategy", Icons.Rounded.Psychology, 0xFF5447CA),
    KIDS("Kids", Icons.Rounded.ChildCare, 0xFF1E9FD8),
    CASINO("Casino", Icons.Rounded.Casino, 0xFFC0263F),
    CARDS("Cards & solitaire", Icons.Rounded.Style, 0xFFDB3F8E),
    BOARD("Board games", Icons.Rounded.Castle, 0xFFC96A06),
    PUZZLES("Puzzles & logic", Icons.Rounded.Extension, 0xFF0C8FD0),
    WORDS("Word games", Icons.Rounded.Abc, 0xFF0E9A6C),
    BRAIN("Brain", Icons.Rounded.Psychology, 0xFF7C4FE0),
    ARCADE("Arcade", Icons.Rounded.SportsEsports, 0xFFE23B3B),
    SPORTS("Sports", Icons.Rounded.SportsSoccer, 0xFFEA6A10),
    TWO("Two players", Icons.Rounded.Groups, 0xFF5457E0),
    CALM("Calm", Icons.Rounded.Spa, 0xFF119E92);

    /** Kinds you can browse in All games (the personal rows live in My games). */
    val browsable get() = this != RECENT && this != CONTINUE && this != FAVOURITES

    companion object {
        /** In the order the rows and chips appear. Kids mode never shows the casino. */
        fun kinds(kids: Boolean, casino: Boolean = SHOW_CASINO_GAMES): List<Section> = entries.filter { it.browsable && !((kids || !casino) && it == CASINO) }
    }
}

private val TrickCards = setOf("classic_spades_4p", "hearts_moonshot_4p")
private val CasinoDice = setOf("classic_craps_dice", "sic_bo_dice", "bingo_75_hall")
private val SoloCards = setOf("klondike_solitaire", "spider_solitaire", "freecell_solitaire", "tripeaks_solitaire", "mahjong_pairs", "mahjong_3d_triple", "tile_rummy_walnut", "teen_patti_classic")
private val ArcadeExtras = setOf("brick_breaker", "classic_snake", "flappy_glide", "fruit_slice", "slingshot_fortress", "sky_tower_stack", "bastion_tower_defense")
private val PuzzleExtras = setOf("bus_jam_escape", "screw_pin_jam", "link_2248", "trap_path_hex_fox", "unblock_escape")
private val WordExtras = setOf("letter_tiles_duel", "five_letter_guess", "word_links_4x4")
private val KidsExtras = setOf("domino_cascade", "pocket_pet_buddy", "snakes_ladders", "silicone_pop_it_3d", "bubble_wrap_zen", "kids_travel_coloring", "piano_tiles_rhythm", "liquid_sort")
private val ExtraSport = setOf("court_tennis_match", "track_field_meet", "ice_hockey_shootout")
private val StrategyGames = setOf("chess_bot", "mancala_kalah", "naval_grid", "reversi_bot", "shogi_board", "xiangqi_board", "bastion_tower_defense", "four_in_row_bot", "ultimate_ttt", "backgammon_classic")
private val FamilyGames = setOf("ludo_race", "snakes_ladders", "impostor_party", "memory_duel_2p", "air_hockey_2p", "pocket_pet_buddy", "township_farm_city", "dominoes_draw", "yatzy_dice", "gem_crush")
private val NotSport = setOf("memory_duel_2p", "kids_train_track", "fruit_slice", "flappy_glide", "link_2248", "slingshot_fortress")
private val KidsEngines = setOf(EngineFamily.KIDS_TAP_COLORING, EngineFamily.KIDS_JIGSAW_SNAP, EngineFamily.KIDS_TRACING_PAD)
private val DuelEngines = setOf(EngineFamily.SPLIT_PARTY_2P, EngineFamily.PARTY_TANK_RICOCHET, EngineFamily.PARTY_SUMO_RING)

/** Whether [g] belongs to this kind, worked out from the catalogue: its group, flags, engine and id. */
internal fun Section.has(g: VaultGame): Boolean = when (this) {
    Section.RECENT, Section.FAVOURITES, Section.CONTINUE -> false
    Section.STRATEGY -> g.id in StrategyGames
    Section.FAMILY -> g.id in FamilyGames
    Section.TOP -> g.id in TopRank
    Section.KIDS -> g.isKidsSafe && (g.id.startsWith("kids_") || g.engineFamily in KidsEngines || g.id in KidsExtras)
    // Every betting game, so the Casino row and its "See all" list hold all of them in one place.
    Section.CASINO -> (g.engineFamily == EngineFamily.BLACKJACK_CASINO && g.id !in TrickCards) || g.id in CasinoDice || with(GameCatalog500) { g.isBetting }
    Section.CARDS -> g.id in SoloCards || g.id in TrickCards || g.engineFamily == EngineFamily.SOLITAIRE_VARIANTS || g.engineFamily == EngineFamily.COLOR_MATCH_CARDS
    Section.BOARD -> (g.category == GameCategory.BOARD_BOT && g.engineFamily != EngineFamily.TOWER_DEFENSE) || g.id == "yatzy_dice"
    Section.PUZZLES -> g.category == GameCategory.LOGIC_GRID || g.engineFamily == EngineFamily.GRID_DEDUCTION || g.id in PuzzleExtras ||
        (g.category == GameCategory.DAILY_VIRAL && g.id !in WordExtras && g.id != "sky_tower_stack")
    Section.WORDS -> g.category == GameCategory.WORD_CIPHER || g.id in WordExtras
    Section.BRAIN -> g.category == GameCategory.BRAIN_MEMORY && !g.id.startsWith("kids_") && g.engineFamily != EngineFamily.KIDS_JIGSAW_SNAP && g.engineFamily != EngineFamily.KIDS_TRACING_PAD
    Section.ARCADE -> g.category == GameCategory.ACTION_ARCADE || g.id in ArcadeExtras
    Section.SPORTS -> g.id in ExtraSport || g.category == GameCategory.PARTY_PHYSICS && g.engineFamily !in DuelEngines && g.id !in NotSport
    Section.TWO -> g.id != "impostor_party" && (g.isTwoPlayer || g.localMatch)
    Section.CALM -> g.category == GameCategory.ANTISTRESS_ZEN
}

/**
 * The order games are shown in everywhere: top games (in their ranked order), then what this player plays most,
 * then other rebuilt games, then the rest. Stable, so ties keep the catalogue's order.
 */
internal fun rankGames(games: List<VaultGame>, stats: Map<String, GameStats>): List<VaultGame> {
    fun tier(g: VaultGame) = when {
        g.id in TopRank -> 0
        (stats[g.id]?.playedCount ?: 0) > 0 -> 1
        g.id in RebuiltGames -> 2
        else -> 3
    }
    return games.sortedWith(compareBy<VaultGame>({ tier(it) }, { TopRank[it.id] ?: 0 }, { -(stats[it.id]?.playedCount ?: 0) }))
}

/** Everything a search can match for one game: its name, its line and the kinds it belongs to. */
internal fun searchText(g: VaultGame): String =
    (listOf(g.title, g.subtitle, if (Section.TWO.has(g)) "2 players multiplayer" else "", if (g.id == "impostor_party") "party multiplayer" else "") + Section.entries.filter { it.browsable && it.has(g) }.map { it.title.replace(" games", "") }).joinToString(" ").lowercase()

/** Keep catalogue order for ties and never search outside the current filtered shelf. */
internal fun findGames(games: List<VaultGame>, words: Map<String, String>, query: String): List<VaultGame> {
    val q = query.trim().lowercase()
    if (q.isEmpty()) return games
    val terms = q.split(' ').filter { it.isNotEmpty() }
    val phrase = terms.joinToString(" ")
    val exact = mutableListOf<VaultGame>()
    val prefixes = mutableListOf<VaultGame>()
    val named = mutableListOf<VaultGame>()
    val related = mutableListOf<VaultGame>()
    for (game in games) {
        val title = game.title.lowercase()
        when {
            title == phrase -> exact.add(game)
            title.startsWith(phrase) -> prefixes.add(game)
            terms.all { it in title } -> named.add(game)
            terms.all { it in (words[game.id] ?: title) } -> related.add(game)
        }
    }
    return exact + prefixes + named + related
}

/** Every word typed must appear somewhere. */
internal fun matches(text: String, query: String): Boolean =
    query.lowercase().split(' ').filter { it.isNotBlank() }.all { it in text }

/** What a child may play: the kids-safe games, never a betting game, minus the ones a parent turned off. */
internal fun kidsGames(off: Collection<String>): List<VaultGame> {
    val no = off.toSet()
    return GameCatalog500.uniqueKidsSafeGames.filter { it.id !in no && it.id !in GameCatalog500.rummyIds && !isBettingGame(it) }
}
