package com.topgames

import androidx.compose.ui.geometry.Offset
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.random.Random
import kotlin.test.*

class DotsBoxesTest {
    @Test fun boxesAndTurns() {
        assertEquals(60, DotsBoxes.L); assertEquals(25, DotsBoxes.B)
        // Every box has four different lines, and every line borders the boxes that list it.
        for (b in 0 until DotsBoxes.B) { assertEquals(4, DotsBoxes.linesOf[b].toSet().size); for (l in DotsBoxes.linesOf[b]) assertTrue(b in DotsBoxes.boxesOf[l]) }
        assertEquals(20, (0 until DotsBoxes.L).count { DotsBoxes.boxesOf[it].size == 1 })
        val rng = Random(2)
        repeat(1500) {
            val b = DotsBoxesBoard(); var t = 0
            for (l in (0 until DotsBoxes.L).shuffled(rng)) { val before = b.turn; val made = b.play(l); if (made == 0) assertEquals(1 - before, b.turn) else assertEquals(before, b.turn); t += made }
            assertEquals(25, t); assertEquals(25, b.score.sum()); assertTrue(b.owner.all { it >= 0 })
            while (b.count > 0) b.undo(); assertTrue(b.sides.all { it == 0 } && b.score.all { it == 0 })
        }
    }

    @Test fun chainSums() {
        // One chain of three: whoever opens it loses all three.
        assertEquals(-3, DotsBoxes.value(listOf(3), emptyList()))
        // Two long chains: the opener gives the first away; the taker keeps control and takes the last.
        assertEquals(-2, DotsBoxes.value(listOf(3, 3), emptyList()))
        // Short chains cannot be handed back: open the single box, then take the pair.
        assertEquals(1, DotsBoxes.value(listOf(1, 2), emptyList()))
        assertEquals(-4, DotsBoxes.value(emptyList(), listOf(4)))
    }

    private fun game(seed: Int, a: (DotsBoxesState) -> Int, b: (DotsBoxesState) -> Int): Int {
        var s = DotsBoxesState(1, seed = seed)
        while (true) { val bd = DotsBoxes.board(s); if (bd.over()) return if (bd.score[0] > bd.score[1]) 2 else if (bd.score[0] < bd.score[1]) 0 else 1; val m = if (bd.turn == 0) a(s) else b(s); assertFalse(bd.lines[m]); s = DotsBoxes.play(s, m) }
    }
    /** Takes any box it can and otherwise avoids third sides; when forced, anything. */
    private fun learner(s: DotsBoxesState, r: Random): Int { val b = DotsBoxes.board(s); val free = b.free(); free.filter { b.closes(it) }.let { if (it.isNotEmpty()) return it.random(r) }; free.filter { b.safe(it) }.let { if (it.isNotEmpty()) return it.random(r) }; return free.random(r) }

    @Test fun levelsRiseGently() {
        SearchClock.patience = 3f // a busy test computer must not blur the levels
        for (level in listOf(1, 3, 6, 10)) { val pts = (1..20).sumOf { i -> val r = Random(i); val f = { s: DotsBoxesState -> learner(s, r) }; val m = { s: DotsBoxesState -> DotsBoxes.think(s, level) }; if (i % 2 == 0) game(i, f, m) else 2 - game(i, m, f) }; println("a learner takes $pts of 40 points from level $level"); if (level == 1) assertTrue(pts >= 26) }
        for ((low, high) in listOf(1 to 4, 4 to 8, 8 to 13, 13 to 19, 19 to 25, 25 to 32)) {
            val n = if (low < 19) 12 else 10
            val pts = (1..n).sumOf { i -> val hi = { s: DotsBoxesState -> DotsBoxes.think(s, high) }; val lo = { s: DotsBoxesState -> DotsBoxes.think(s, low) }; if (i % 2 == 0) game(i, hi, lo) else 2 - game(i, lo, hi) }
            println("level $high takes $pts of ${n * 2} from level $low"); assertTrue(pts > n, "level $high against $low")
        }
        for (level in listOf(1, 20, 40)) { val s = (1..1).fold(DotsBoxesState(level, seed = 4)) { st, _ -> var x = st; repeat(30) { x = DotsBoxes.play(x, DotsBoxes.think(x, 8)) }; x }; val t = System.nanoTime(); DotsBoxes.think(s, level); println("level $level answers in ${(System.nanoTime() - t) / 1_000_000} ms") }
    }
    @Test fun undoAndSave() {
        var s = DotsBoxes.new(1, 5); repeat(20) { if (!DotsBoxes.board(s).over()) s = DotsBoxes.play(s, DotsBoxes.think(s, 2)) }
        val u = DotsBoxes.undo(s); assertEquals(0, DotsBoxes.board(u).turn); assertTrue(u.moves.size < s.moves.size)
        assertEquals(s, GameSaveJson.decodeFromString(DotsBoxesState.serializer(), GameSaveJson.encodeToString(DotsBoxesState.serializer(), s)))
    }
}

/** Opens Dots & Boxes on pretend screens and takes pictures (SHOTS=dir). */
class DotsBoxesScreenTest {
    private val g = GameCatalog500.byId("dots_and_boxes")!!
    private fun json(s: DotsBoxesState) = GameSaveJson.encodeToString(DotsBoxesState.serializer(), s)
    private fun GameScreen.line(l: Int): Offset {
        val r = duelBoard("Dots and Boxes page"); val side = r.width; val pad = side * .09f; val gap = (side - pad * 2) / 5
        val (a, b) = if (l < DotsBoxes.H) { val rr = l / 5; val c = l % 5; Offset(c * gap, rr * gap) to Offset((c + 1) * gap, rr * gap) } else { val k = l - DotsBoxes.H; val rr = k / 6; val c = k % 6; Offset(c * gap, rr * gap) to Offset(c * gap, (rr + 1) * gap) }
        return Offset(r.left + pad, r.top + pad) + (a + b) / 2f
    }
    private val middle by lazy { var s = DotsBoxesState(5, seed = 9); while (DotsBoxes.board(s).count < 34 || DotsBoxes.board(s).turn != 0) s = DotsBoxes.play(s, DotsBoxes.think(s, 6)); s }
    private val winning by lazy {
        for (seed in 1..300) { var s = DotsBoxesState(1, seed = seed); while (true) { val b = DotsBoxes.board(s); if (b.over()) break
            if (b.turn == 0 && b.free().size == 1 && b.score[0] + DotsBoxes.boxesOf[b.free()[0]].count { b.sides[it] == 3 } > b.score[1]) return@lazy s
            s = DotsBoxes.play(s, DotsBoxes.think(s, if (b.turn == 0) 16 else 3)) } }
        error("none")
    }
    @Test fun start() = GameScreen("dots", g, level = 1).use { s -> s.wait(1500); s.shot("start"); s.duelTap(s.line(12)); s.wait(120); s.shot("drawing"); s.wait(400); s.shot("drawn"); repeat(40) { s.wait(64); Thread.sleep(10) }; s.shot("reply") }
    @Test fun middle() { for (dark in listOf(false, true)) GameScreen("dots", g, dark, level = 5, save = json(middle)).use { s -> s.wait(700); s.shot("middle") } }
    @Test fun sizes() {
        val save = json(middle); GameScreen("dots", g, false, 1280, 800, 1f, level = 5, save = save).use { it.wait(600); it.shot("desk") }
        GameScreen("dots", g, true, 2340, 1080, 2.75f, level = 5, save = save).use { it.wait(600); it.shot("side") }; GameScreen("dots", g, false, 720, 1280, 2.1f, level = 5, save = save).use { it.wait(600); it.shot("small") }
    }
    @Test fun guide() = GameScreen("dots", g, guide = true).use { s -> s.wait(1400); s.shot("guide1"); for (i in 2..4) { s.tap(.63f, .741f); s.wait(2600); s.shot("guide$i") } }
    @Test fun winTheLevel() = GameScreen("dots", g, level = 1, save = json(winning)).use { s -> s.wait(500); s.duelTap(s.line(DotsBoxes.board(winning).free()[0])); s.wait(900); s.shot("last"); s.wait(5000); s.shot("won"); assertEquals(2, s.store.statsFor(g).currentLevel) }
    @Test fun twoPlayers() = GameScreen("dots", g).use { s ->
        s.tap(.62f, .948f); s.wait(1800); var st = DotsBoxesState(1, friend = true); val rng = Random(3)
        fun now() = GameSaveJson.decodeFromString(DotsBoxesState.serializer(), s.store.loadGameJson(s.store.saveSlotFor("dots_and_boxes__friends"))!!).moves
        for (i in 0 until 14) { val b = DotsBoxes.board(st); val l = b.free().random(rng); s.duelTap(s.line(l)); s.wait(700); st = DotsBoxes.play(st, l); assertEquals(st.moves, now(), "line ${i + 1}") }
        s.shot("friends"); s.tap(.14f, .948f); s.wait(400); assertEquals(st.moves.size - 1, now().size)
    }
}
