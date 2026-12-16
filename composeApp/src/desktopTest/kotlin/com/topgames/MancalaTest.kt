package com.topgames

import androidx.compose.ui.geometry.Offset
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.random.Random
import kotlin.test.*

class MancalaTest {
    @Test fun sowsCapturesAndGoesAgain() {
        // The opening: pit 2 holds four seeds, the last lands in the store, so south goes again.
        val b = MancalaBoard(); val sw = b.play(2, true)!!
        assertEquals(listOf(3, 4, 5, 6), sw.path); assertTrue(sw.extra); assertEquals(0, b.turn); assertEquals(1, b.a[6])
        // Sowing past the other player's store skips it.
        val c = MancalaBoard(); c.a[5] = 10; c.play(5); assertEquals(0, c.a[13]); assertEquals(1, c.a[6]); assertEquals(5, c.a[0])
        // A last seed in an own empty pit takes the seeds opposite.
        val d = MancalaBoard(); d.a[0] = 1; d.a[1] = 0; d.a[11] = 6; val cap = d.play(0, true)!!
        assertEquals(1, cap.captureFrom); assertEquals(7, cap.captured); assertEquals(7, d.a[6]); assertEquals(0, d.a[1]); assertEquals(0, d.a[11])
        // No capture when the pit opposite is empty.
        val e = MancalaBoard(); e.a[0] = 1; e.a[1] = 0; e.a[11] = 0; val none = e.play(0, true)!!; assertEquals(-1, none.captureFrom); assertEquals(1, e.a[1])
    }

    /** Random games: 48 seeds always, the game ends when a side is empty, and the store totals decide. */
    @Test fun seedsAreKept() {
        val rng = Random(6)
        repeat(3000) {
            val b = MancalaBoard(if (it % 3 == 0) 3 else 4); val total = b.a.sum(); var n = 0
            while (!b.over) { val l = b.legal(); assertTrue(l.isNotEmpty()); b.play(l.random(rng)); assertEquals(total, b.a.sum()); n++; assertTrue(n < 400) }
            assertTrue((0..5).all { b.a[it] == 0 } && (7..12).all { b.a[it] == 0 }); assertEquals(total, b.a[6] + b.a[13])
        }
    }

    private fun game(seed: Int, a: (MancalaState) -> Int, b: (MancalaState) -> Int): Int {
        // Each pair of games (seeds 2k and 2k + 1) starts from the same two random sowings, so the strong side meets every opening from both seats.
        val o = Random(seed / 2); var s = MancalaState(1, seed = seed); repeat(2) { val l = Mancala.board(s).legal(); s = Mancala.play(s, l[o.nextInt(l.size)]) }
        while (true) { val bd = Mancala.board(s); if (bd.over) return when (bd.winner) { 1 -> 2; 2 -> 0; else -> 1 }; val m = if (bd.turn == 0) a(s) else b(s); assertTrue(bd.can(m)); s = Mancala.play(s, m) }
    }
    /** Takes free turns and captures when it sees them at once, otherwise anything. */
    private fun learner(s: MancalaState, r: Random): Int {
        val b = Mancala.board(s); val all = b.legal()
        all.firstOrNull { i -> val c = b.copy(); c.play(i, true)!!.extra }?.let { return it }
        all.maxByOrNull { i -> val c = b.copy(); c.play(i, true)!!.captured }?.takeIf { i -> val c = b.copy(); c.play(i, true)!!.captured > 0 }?.let { return it }
        return all.random(r)
    }

    @Test fun levelsRiseGently() {
        SearchClock.patience = 3f // a busy test computer must not blur the levels
        for (level in listOf(1, 3, 6, 10)) { val pts = (1..20).sumOf { i -> val r = Random(i); val f = { s: MancalaState -> learner(s, r) }; val m = { s: MancalaState -> Mancala.think(s, level) }; if (i % 2 == 0) game(i, f, m) else 2 - game(i, m, f) }; println("a learner takes $pts of 40 points from level $level"); if (level == 1) assertTrue(pts >= 26) }
        for ((low, high) in listOf(1 to 4, 4 to 8, 8 to 13, 13 to 19, 19 to 25, 25 to 32)) {
            val n = if (low < 19) 12 else 8
            val pts = (1..n).sumOf { i -> val hi = { s: MancalaState -> Mancala.think(s, high) }; val lo = { s: MancalaState -> Mancala.think(s, low) }; if (i % 2 == 0) game(i, hi, lo) else 2 - game(i, lo, hi) }
            println("level $high takes $pts of ${n * 2} from level $low"); assertTrue(pts > n, "level $high against $low")
        }
        for (level in listOf(1, 20, 40)) { val t = System.nanoTime(); Mancala.think(MancalaState(level, moves = listOf(2, 5), seed = 3), level); println("level $level answers in ${(System.nanoTime() - t) / 1_000_000} ms") }
    }
    @Test fun undoAndSave() {
        // South opens with a free turn (pit 2) and then plays pit 5: undo takes back both, to the start of the turn.
        val s = MancalaState(1, moves = listOf(2, 5)); assertEquals(0, Mancala.undo(s).moves.size)
        var t = MancalaState(1, seed = 5); repeat(9) { if (!Mancala.board(t).over) t = Mancala.play(t, Mancala.think(t, 1)) }
        val u = Mancala.undo(t); assertEquals(0, Mancala.board(u).turn); assertTrue(u.moves.size < t.moves.size)
        assertEquals(t, GameSaveJson.decodeFromString(MancalaState.serializer(), GameSaveJson.encodeToString(MancalaState.serializer(), t)))
    }
}

/** Opens Mancala on pretend screens and takes pictures (SHOTS=dir). */
class MancalaScreenTest {
    private val g = GameCatalog500.byId("mancala_kalah")!!
    private fun json(s: MancalaState) = GameSaveJson.encodeToString(MancalaState.serializer(), s)
    /** The middle of a pit on screen, with the board standing up on a tall screen (south on the left, north's store at the top). */
    private fun GameScreen.pit(p: Int): Offset {
        val r = duelBoard("Mancala board"); val vertical = r.height > r.width
        val c = if (vertical) minOf(r.width / 4.2f, r.height / 9.05f) else minOf(r.width / 9.05f, r.height / 4.2f)
        val ox = r.left + (r.width - (if (vertical) 3.9f else 8.6f) * c) / 2; val oy = r.top + (r.height - (if (vertical) 8.6f else 3.9f) * c) / 2
        val col = if (p in 0..5) p else 12 - p; val x = 1.95f + col * .94f; val y = if (p <= 5) 2.7f else 1.2f
        return if (vertical) Offset(ox + (3.9f - y) * c, oy + x * c) else Offset(ox + x * c, oy + y * c)
    }
    private fun play(n: Int, seed: Int, a: Int, b: Int): MancalaState { var s = MancalaState(1, seed = seed); repeat(n) { val bd = Mancala.board(s); if (bd.over) return s; s = Mancala.play(s, Mancala.think(s, if (bd.turn == 0) a else b)) }; return s }
    private val middle by lazy { (1..40).map { play(14, it, 8, 8) }.first { val b = Mancala.board(it); !b.over && b.turn == 0 } }
    /** South to move, and one move ends the game with south ahead. */
    private val winning by lazy {
        for (seed in 1..300) { var s = MancalaState(1, seed = seed); while (true) { val b = Mancala.board(s); if (b.over) break
            if (b.turn == 0) b.legal().firstOrNull { i -> val c = b.copy(); c.play(i); c.over && c.winner == 1 }?.let { return@lazy s to it }
            s = Mancala.play(s, Mancala.think(s, if (b.turn == 0) 14 else 2)) } }
        error("none")
    }

    @Test fun start() = GameScreen("mancala", g, level = 1).use { s -> s.wait(1500); s.shot("start"); s.duelTap(s.pit(1)); s.wait(260); s.shot("sowing"); s.wait(900); s.shot("sown"); repeat(50) { s.wait(64); Thread.sleep(10) }; s.shot("reply") }
    @Test fun middle() { for (dark in listOf(false, true)) GameScreen("mancala", g, dark, level = 5, save = json(middle.copy(level = 5))).use { s -> s.wait(700); s.shot("middle") } }
    @Test fun press() = GameScreen("mancala", g, level = 5, save = json(middle.copy(level = 5))).use { s -> s.wait(700); val b = Mancala.board(middle); val i = b.legal().first(); val (w, h) = s.duelSize(); val o = s.pit(i); s.press(o.x / w, o.y / h); s.wait(200); s.shot("press"); s.release(o.x / w, o.y / h); s.wait(2500) }
    @Test fun sizes() {
        val save = json(middle.copy(level = 5)); GameScreen("mancala", g, false, 1280, 800, 1f, level = 5, save = save).use { it.wait(600); it.shot("desk") }
        GameScreen("mancala", g, true, 2340, 1080, 2.75f, level = 5, save = save).use { it.wait(600); it.shot("side") }; GameScreen("mancala", g, false, 720, 1280, 2.1f, level = 5, save = save).use { it.wait(600); it.shot("small") }
    }
    @Test fun guide() = GameScreen("mancala", g, guide = true).use { s -> s.wait(1400); s.shot("guide1"); for (i in 2..4) { s.tap(.63f, .741f); s.wait(2600); s.shot("guide$i") } }
    @Test fun winTheLevel() { val (st, i) = winning; GameScreen("mancala", g, level = 1, save = json(st.copy(level = 1))).use { s -> s.wait(500); s.duelTap(s.pit(i)); s.wait(4000); s.shot("end"); s.wait(5000); s.shot("won"); assertEquals(2, s.store.statsFor(g).currentLevel) } }
    @Test fun twoPlayers() = GameScreen("mancala", g).use { s ->
        s.tap(.62f, .948f); s.wait(1800); var st = MancalaState(1, friend = true); val rng = Random(2)
        fun now() = GameSaveJson.decodeFromString(MancalaState.serializer(), s.store.loadGameJson(s.store.saveSlotFor("mancala_kalah__friends"))!!).moves
        for (n in 0 until 10) { val b = Mancala.board(st); if (b.over) break; val i = b.legal().random(rng); s.duelTap(s.pit(b.pit(b.turn, i))); s.wait(2600); st = Mancala.play(st, i); assertEquals(st.moves, now(), "move ${n + 1}") }
        s.shot("friends"); s.tap(.14f, .948f); s.wait(400); assertEquals(st.moves.size - 1, now().size)
    }
}
