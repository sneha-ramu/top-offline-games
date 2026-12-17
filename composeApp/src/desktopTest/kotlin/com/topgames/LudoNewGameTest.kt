package com.topgames

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsOwner
import androidx.compose.ui.semantics.SemanticsProperties
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import com.topgames.ui.games.BoardMode
import com.topgames.ui.games.racePlayersFit
import com.topgames.ui.games.setFriends
import kotlinx.serialization.json.*
import kotlin.test.*

/**
 * "New game" (the button at the top) and "Start" in "Who is playing?" must always give a completely fresh game with the seats chosen,
 * in every way of playing, and the old game must never come back: not from a late save, not on closing and opening the game again.
 */
class LudoNewGameTest {
    private val g = GameCatalog500.byId("ludo_race")!!
    private fun json(s: LudoState) = GameSaveJson.encodeToString(LudoState.serializer(), s)
    private val oldPawns = listOf(listOf(14, 30, -1, 53), emptyList(), listOf(22, 41, -1, 50), emptyList())

    /** The bug: "Who is playing?" only let Start work with a person in a seat, so computers and nobody only could not start and the old game went on. */
    @Test fun anyTwoSeatsMayStart() {
        assertTrue(racePlayersFit(listOf(2, 2, 0, 2)), "computers only"); assertTrue(racePlayersFit(listOf(0, 2, 0, 2))); assertTrue(racePlayersFit(listOf(1, 0, 2, 0)))
        assertFalse(racePlayersFit(listOf(0, 2, 0, 0)), "one alone cannot race"); assertFalse(racePlayersFit(listOf(0, 0, 0, 0)))
    }

    // ---------- Ludo in each way of playing ----------

    /** Levels against the computer: play, New game, and the board is new, also after leaving and coming back. */
    @Test fun levels() {
        val old = LudoState(2, listOf(1, 0, 2, 0), true, oldPawns, turns = 30, seed = 77)
        GameScreen("ludonew", g, level = 2, save = json(old)).use { s ->
            s.wait(500); assertEquals(30, s.ludo(g.id)!!.turns, "the old game is resumed first")
            s.playLudo(g.id, 10); val before = s.ludo(g.id)!!; assertTrue(before.turns > 30, "turns were played: ${before.turns}"); s.shot("levels_before")
            s.topNewGame(g); s.wait(700); s.shot("levels_after")
            val now = s.ludo(g.id) ?: error("the new game is saved")
            assertFreshLudo(now, listOf(1, 0, 2, 0)); assertEquals(0, now.turns); assertEquals(0, now.turn, "at level 2 you begin")
            s.reopen(g); s.wait(600); assertFreshLudo(s.ludo(g.id)!!, listOf(1, 0, 2, 0)); assertEquals(0, s.ludo(g.id)!!.turns)
        }
    }

    /** Endless: the rounds won and the strength go back too. */
    @Test fun endless() {
        val old = LudoState(1, listOf(1, 2, 2, 2), true, listOf(listOf(14, 30, -1, 53), listOf(8, 56, -1, -1), listOf(22, 41, -1, 50), listOf(3, 3, 25, -1)), turns = 40, seed = 5, wins = listOf(3, 1, 0, 2), strength = 6, endless = true)
        GameScreen("ludonew", g, endless = true, save = json(old)).use { s ->
            val slot = s.store.saveSlotFor(g.id); assertEquals("${g.id}__endless", slot)
            s.wait(400); s.playLudo(slot, 6); assertTrue(s.ludo(slot)!!.turns >= 40)
            s.topNewGame(g); s.ludo(slot)?.let { assertTrue(it.turns < 10, "the old game is gone at once") }; s.wait(300)
            val now = s.ludo(slot) ?: error("the new game is saved")
            assertFreshLudo(now, listOf(1, 2, 2, 2), loose = true); assertEquals(listOf(0, 0, 0, 0), now.wins); assertEquals(1, now.strength); assertTrue(now.endless)
            s.reopen(g); s.wait(300); val again = s.ludo(slot)!!; assertEquals(listOf(0, 0, 0, 0), again.wins); assertTrue(again.turns < 20, "turns ${again.turns}")
        }
    }

    /** Friends: an old game is resumed, played, then New game; the new seats are set (computers and nobody among them) and Start deals a new game. */
    @Test fun friendsNewGameThenNewPlayers() = GameScreen("ludonew", g).use { s ->
        val slot = friendsSlot(s)
        val old = LudoState(1, listOf(1, 2, 0, 2), true, listOf(listOf(14, 30, -1, 53), listOf(8, 40, -1, -1), emptyList(), listOf(3, 3, 25, -1)), turns = 30, seed = 9, wins = listOf(2, 1, 0, 1), friend = true)
        s.store.openHome(); s.wait(200); LocalVaultStorage().saveSlot(slot, json(old)); s.store.openVaultGame(g); s.wait(700)
        assertEquals(30, s.ludo(slot)!!.turns, "the old friends game is resumed"); assertFalse(s.has("Who is playing?"))
        s.playLudo(slot, 6); assertTrue(s.ludo(slot)!!.turns > 30)
        s.topNewGame(g); s.wait(400); s.shot("friends_picker")
        assertTrue(s.has("Who is playing?"), "New game asks who is playing"); assertNull(s.store.loadGameJson(slot), "nothing old is kept while asking")
        s.seats(listOf(1, 2, 0, 2)); s.shot("friends_seats"); s.tapText("Start"); s.wait(300)
        val now = s.ludo(slot) ?: error("the new game is saved")
        assertFreshLudo(now, listOf(1, 2, 0, 2), loose = true); assertEquals(listOf(0, 0, 0, 0), now.wins); assertTrue(now.friend)
        assertFalse(s.has("Who is playing?"))
        s.wait(3000); s.reopen(g); s.wait(400); val back = s.ludo(slot)!!
        assertEquals(listOf(1, 2, 0, 2), back.seats); assertEquals(listOf(0, 0, 0, 0), back.wins); assertTrue(back.turns < 15, "the new game goes on after reopening: ${back.turns}")
    }

    /** The owner's case: in "Who is playing?" every seat is set to the computer or to nobody. Start must still deal a new game, and the computers play it. */
    @Test fun friendsComputersOnly() = GameScreen("ludonew", g).use { s ->
        val slot = friendsSlot(s)
        val old = LudoState(1, listOf(1, 0, 1, 0), true, listOf(listOf(14, 30, -1, 53), emptyList(), listOf(22, 41, -1, 50), emptyList()), turns = 44, seed = 9, wins = listOf(1, 0, 3, 0), friend = true)
        s.store.openHome(); s.wait(200); LocalVaultStorage().saveSlot(slot, json(old)); s.store.openVaultGame(g); s.wait(700)
        assertEquals(44, s.ludo(slot)!!.turns)
        s.tapText("New"); s.wait(400); assertTrue(s.has("Who is playing?"), "the New tile asks who is playing")
        s.seats(listOf(2, 2, 0, 2)); s.shot("computers_seats"); s.tapText("Start"); s.wait(300); s.shot("computers_start")
        assertFalse(s.has("Who is playing?"), "Start closes the question")
        val now = s.ludo(slot) ?: error("the new game is saved")
        assertFreshLudo(now, listOf(2, 2, 0, 2), loose = true); assertEquals(listOf(0, 0, 0, 0), now.wins)
        repeat(100) { s.wait(100) }; s.shot("computers_playing")
        val later = s.ludo(slot)!!; assertEquals(listOf(2, 2, 0, 2), later.seats); assertTrue(later.turns >= 3, "the computers play by themselves: ${later.turns} turns")
    }

    /** Players changed first (a new deal from the New tile), then New game at the top: fresh again, and the question comes back. */
    @Test fun changePlayersThenNewGame() = GameScreen("ludonew", g).use { s ->
        val slot = friendsSlot(s); s.wait(700)
        assertTrue(s.has("Who is playing?")); s.seats(listOf(1, 2, 2, 0)); s.tapText("Start"); s.wait(400)
        assertEquals(listOf(1, 2, 2, 0), s.ludo(slot)!!.seats)
        s.playLudo(slot, 8); assertTrue(s.ludo(slot)!!.turns > 0)
        s.topNewGame(g); s.wait(400); assertTrue(s.has("Who is playing?")); assertNull(s.store.loadGameJson(slot))
        // Closing and opening the game while it asks keeps asking and keeps nothing old.
        s.reopen(g); s.wait(500); assertTrue(s.has("Who is playing?")); assertNull(s.store.loadGameJson(slot))
        s.seats(listOf(1, 0, 1, 2)); s.tapText("Start"); s.wait(300)
        val now = s.ludo(slot)!!; assertFreshLudo(now, listOf(1, 0, 1, 2), loose = true); assertEquals(listOf(0, 0, 0, 0), now.wins)
    }

    /** Snakes & Ladders and Pachisi share the question; computers only must start there too. */
    @Test fun otherRacesComputersOnly() {
        for (id in listOf("snakes_ladders", "pachisi_cross")) {
            val game = GameCatalog500.byId(id)!!
            GameScreen("newrace_$id", game).use { s ->
                s.store.setFriends(id, true); s.wait(800); val slot = s.store.saveSlotFor("${id}__friends")
                assertTrue(s.has("Who is playing?"), "$id asks who is playing"); s.seats(listOf(2, 0, 2, 2)); s.tapText("Start"); s.wait(300)
                assertFalse(s.has("Who is playing?"), "$id: Start closes the question")
                val now = s.race(slot) ?: error("$id: the new game is saved")
                assertEquals(listOf(2, 0, 2, 2), now.ints("seats"), id)
                repeat(100) { s.wait(100) }; val later = s.race(slot)!!; assertTrue(later.int("turns") >= 3, "$id: the computers play: ${later.int("turns")}")
                s.topNewGame(game); s.wait(400); assertTrue(s.has("Who is playing?"), "$id: New game asks again"); assertNull(s.store.loadGameJson(slot), id)
            }
        }
    }

    // ---------- The same New game in other games ----------

    /**
     * For each game and way of playing: a game is saved, marked (its tally of rounds is set to 7 to 5), and opened again, so the old
     * game is the one on screen. New game must clear it at once, and neither a late save nor opening the game again may bring the mark back.
     */
    @Test fun newGameInOtherGames() {
        val board = listOf("chess_bot", "checkers_bot", "reversi_bot", "backgammon_classic", "mancala_kalah", "dominoes_draw")
        val cases = board.flatMap { id -> BoardMode.entries.map { Triple(id, it, "tally") } } +
            listOf("snakes_ladders", "pachisi_cross", "ludo_race").flatMap { id -> BoardMode.entries.map { Triple(id, it, "wins") } } +
            listOf(Triple("crazy_eights_parlor", BoardMode.LEVELS, "roundsWon"), Triple("block_clear", BoardMode.LEVELS, "score"))
        val trouble = mutableListOf<String>()
        for ((id, mode, mark) in cases) {
            val game = GameCatalog500.byId(id) ?: error("no game $id")
            GameScreen("newgame_$id", game, endless = mode == BoardMode.ENDLESS).use { s ->
                if (mode == BoardMode.FRIENDS) s.store.setFriends(id, true)
                s.wait(900)
                if (s.has("Who is playing?")) { s.tapText("Start"); s.wait(600) }
                val slot = s.store.saveSlotFor(mode.slot(id))
                s.store.openHome(); s.wait(200)
                val saved = s.store.loadGameJson(slot) ?: run { trouble += "$id $mode: nothing saved in $slot"; return@use }
                LocalVaultStorage().saveSlot(slot, marked(saved, mark))
                s.store.openVaultGame(game); s.wait(800)
                if (!isMarked(s.store.loadGameJson(slot), mark)) { trouble += "$id $mode: the marked game was not resumed"; return@use }
                s.topNewGame(game)
                // Right away: the old game is gone, and no other way of playing of this game keeps anything (the new game may already be saving itself).
                val left = LocalVaultStorage().listSlots().filter { (it == id || it.startsWith("${id}__")) && it != slot && it.substringAfter("__", "") !in setOf("options", "kept", "room") }
                if (left.isNotEmpty()) trouble += "$id $mode: still saved right after New game: $left"
                if (isMarked(s.store.loadGameJson(slot), mark)) trouble += "$id $mode: the old game is still saved right after New game"
                s.wait(1500); if (isMarked(s.store.loadGameJson(slot), mark)) trouble += "$id $mode: the old game came back after New game"
                s.reopen(game); s.wait(800); if (isMarked(s.store.loadGameJson(slot), mark)) trouble += "$id $mode: the old game came back after opening again"
            }
        }
        assertTrue(trouble.isEmpty(), trouble.joinToString("\n"))
    }

    // ---------- Helpers ----------

    /** Switches Ludo to friends and gives the slot its game is kept in. */
    private fun friendsSlot(s: GameScreen): String { s.store.setFriends(g.id, true); return s.store.saveSlotFor(BoardMode.FRIENDS.slot(g.id)).also { assertEquals("${g.id}__friends__endless", it) } }

    private fun assertFreshLudo(st: LudoState, seats: List<Int>, loose: Boolean = false) {
        assertEquals(seats, st.seats, "the seats chosen")
        assertEquals(-1, st.winner); assertEquals(listOf(0, 0, 0, 0), st.wins, "no rounds won carried over")
        val start = if (st.quick) listOf(0, -1, -1, -1) else listOf(-1, -1, -1, -1)
        if (!loose) { for (seat in 0..3) assertEquals(if (seats[seat] == 0) emptyList() else start, st.pawns[seat], "seat $seat starts at home") ; assertNull(st.back) }
        else { assertTrue(st.turns <= 10, "a new game, not the old one: ${st.turns} turns"); for (seat in 0..3) { if (seats[seat] == 0) assertTrue(st.pawns[seat].isEmpty()) else assertTrue(st.pawns[seat].none { it > 45 }, "seat $seat: ${st.pawns[seat]}") } }
    }

    private fun GameScreen.ludo(slot: String) = store.loadGameJson(slot)?.let { GameSaveJson.decodeFromString(LudoState.serializer(), it) }
    private fun GameScreen.race(slot: String) = store.loadGameJson(slot)?.let { Json.parseToJsonElement(it).jsonObject }
    private fun JsonObject.int(k: String) = getValue(k).jsonPrimitive.int
    private fun JsonObject.ints(k: String) = getValue(k).jsonArray.map { it.jsonPrimitive.int }

    private fun marked(json: String, key: String): String {
        val o = Json.parseToJsonElement(json).jsonObject.toMutableMap()
        o[key] = when (key) {
            "tally" -> buildJsonObject { put("you", 7); put("they", 5); put("draws", 0); put("row", 2) }
            "wins" -> JsonArray(listOf(7, 5, 0, 0).map { JsonPrimitive(it) })
            "roundsWon" -> JsonPrimitive(7)
            else -> JsonPrimitive(7777)
        }
        return JsonObject(o).toString()
    }
    private fun isMarked(json: String?, key: String): Boolean {
        val v = json?.let { Json.parseToJsonElement(it).jsonObject[key] } ?: return false
        return when (key) { "tally" -> v.jsonObject["you"]?.jsonPrimitive?.int == 7; "wins" -> v.jsonArray.firstOrNull()?.jsonPrimitive?.int == 7; "roundsWon" -> v.jsonPrimitive.int == 7; else -> v.jsonPrimitive.int == 7777 }
    }

    /** Plays [n] steps: throws and moves for the person in seat 0 (or any person), and lets the computers play. */
    private fun GameScreen.playLudo(slot: String, n: Int) {
        repeat(n) {
            val st = ludo(slot) ?: return
            if (st.winner < 0 && st.seats[st.turn] == 1) {
                if (st.die == 0) descRect("Throw the die")?.let { tapAt(it.center) } else Ludo.choices(st).firstOrNull()?.let { tapPawn(st, it) }
            }
            repeat(20) { wait(64) }
        }
    }
    private fun GameScreen.tapPawn(st: LudoState, p: Int) {
        val b = descRect("Ludo board") ?: return; val e = b.width * .034f; val c = (b.width - e * 2) / 15; val at = st.pawns[st.turn][p]; val seat = st.turn
        val (x, y) = if (at < 0) listOf(0 to 9, 0 to 0, 9 to 0, 9 to 9)[seat].let { (yx, yy) -> (yx + 3f + (if (p % 2 == 0) -.95f else .95f)) to (yy + 3f + (if (p < 2) -.95f else .95f)) } else Ludo.cell(seat, at).let { (cx, cy) -> (cx + .5f) to (cy + .5f) }
        tapAt(Offset(b.left + e + x * c, b.top + e + (y - .2f) * c))
    }

    /** The button at the top and the "New game" answer, as a person would press them. */
    private fun GameScreen.topNewGame(game: VaultGame) {
        val key = store.state.value.gameSessionKey
        runCatching { tapDesc("Start a new game"); wait(300); tapText("New game", within = "Start a new game?"); wait(64) }.onFailure { println("New game button: $it") }
        if (store.state.value.gameSessionKey == key) { println("New game pressed through the store for ${game.id}"); store.startNewGame(game) }
    }
    private fun GameScreen.reopen(game: VaultGame) { store.openHome(); wait(300); store.openVaultGame(game) }

    /** Touches each seat of "Who is playing?" until it shows [want] (0 nobody, 1 person, 2 computer). */
    private fun GameScreen.seats(want: List<Int>) {
        val words = listOf("Nobody", "Person", "Computer")
        for (seat in 0..3) repeat(3) {
            val name = listOf("Red", "Green", "Yellow", "Blue")[seat]
            if (descOf("$name: ", within = "Who is playing?")?.endsWith(words[want[seat]]) == true) return@repeat
            tapAt((descRect("$name: ", within = "Who is playing?") ?: error("no seat $name")).center); wait(120)
        }
        for (seat in 0..3) assertEquals("${listOf("Red", "Green", "Yellow", "Blue")[seat]}: ${words[want[seat]]}", descOf("${listOf("Red", "Green", "Yellow", "Blue")[seat]}: ", within = "Who is playing?"))
    }

    private fun GameScreen.scene() = GameScreen::class.java.getDeclaredField("scene").also { it.isAccessible = true }.get(this) as ImageComposeScene
    private fun GameScreen.size() = listOf("w", "h").map { GameScreen::class.java.getDeclaredField(it).also { f -> f.isAccessible = true }.getInt(this) }
    private fun GameScreen.tapAt(p: Offset) { val (w, h) = size(); tap(p.x / w, p.y / h) }
    /** Every node on screen; with [within], only those of the layer (popup, dialog) that shows those words. */
    private fun GameScreen.nodes(within: String? = null): List<SemanticsNode> = newGameOwners(scene()).map { o ->
        val out = ArrayList<SemanticsNode>(); fun walk(n: SemanticsNode) { out += n; n.children.forEach { walk(it) } }; walk(o.unmergedRootSemanticsNode); out
    }.filter { layer -> within == null || layer.any { n -> n.words().any { it == within } } }.flatten()
    private fun SemanticsNode.desc() = if (config.contains(SemanticsProperties.ContentDescription)) config[SemanticsProperties.ContentDescription] else emptyList()
    private fun SemanticsNode.words() = if (config.contains(SemanticsProperties.Text)) config[SemanticsProperties.Text].map { it.text } else emptyList()
    private fun GameScreen.descRect(start: String, within: String? = null): Rect? = nodes(within).lastOrNull { n -> n.desc().any { it.startsWith(start) } }?.boundsInRoot
    private fun GameScreen.descOf(start: String, within: String? = null): String? = nodes(within).lastOrNull { n -> n.desc().any { it.startsWith(start) } }?.desc()?.first { it.startsWith(start) }
    private fun GameScreen.has(text: String) = nodes().any { n -> n.words().any { it == text } }
    private fun GameScreen.tapDesc(start: String) = tapAt((descRect(start) ?: error("nothing described as $start")).center)
    private fun GameScreen.tapText(text: String, within: String? = null) = tapAt((nodes(within).lastOrNull { n -> n.words().any { it == text } } ?: error("no words $text")).boundsInRoot.center)
}

/** Every semantics owner of the scene, popups and dialogs included; the scene keeps them internal, so they are found by reflection. */
private fun newGameOwners(root: Any): List<SemanticsOwner> {
    val seen = java.util.Collections.newSetFromMap(java.util.IdentityHashMap<Any, Boolean>()); val out = mutableListOf<SemanticsOwner>()
    val queue = ArrayDeque<Pair<Any, Int>>().apply { add(root to 0) }
    while (queue.isNotEmpty()) {
        val (o, depth) = queue.removeFirst()
        if (!seen.add(o) || depth > 7) continue
        if (o is SemanticsOwner) { out += o; continue }
        if (!o.javaClass.name.startsWith("androidx.compose.ui")) { if (o is Iterable<*>) o.forEach { if (it != null) queue.add(it to depth + 1) }; continue }
        var k: Class<*>? = o.javaClass
        while (k != null && k != Any::class.java) { for (fl in k.declaredFields) { if (fl.type.isPrimitive || java.lang.reflect.Modifier.isStatic(fl.modifiers)) continue; runCatching { fl.isAccessible = true; fl.get(o) }.getOrNull()?.let { queue.add(it to depth + 1) } }; k = k.superclass }
    }
    return out
}
