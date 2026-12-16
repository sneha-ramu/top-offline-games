package com.topgames

import androidx.compose.ui.geometry.Offset
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.random.Random
import kotlin.test.*

class UltimateTest {
    private fun count(b: UltimateBoard, depth: Int): Long { if (depth == 0) return 1; if (b.over()) return 0; var n = 0L; for (m in b.legal()) { b.play(m); n += count(b, depth - 1); b.undo() }; return n }

    /** 81 first moves, then 9 replies each; the counts after that come from a plain, slow rule check. */
    @Test fun movesAreCounted() {
        val b = UltimateBoard(); assertEquals(81L, count(b, 1)); assertEquals(720L, count(b, 2))
        // Every move must agree with a plain version of the rules, all the way through many random games.
        val rng = Random(9)
        repeat(400) {
            val s = UltimateBoard(); val plain = IntArray(81); var next = -1; var who = 1
            while (!s.over()) {
                val open = { k: Int -> !won(plain, k, 1) && !won(plain, k, 2) && (0..8).any { plain[k * 9 + it] == 0 } }
                val mine = (0 until 81).filter { plain[it] == 0 && open(it / 9) && (next < 0 || it / 9 == next) }
                assertEquals(mine, s.legal().toList())
                val m = mine.random(rng); s.play(m); plain[m] = who; who = 3 - who; next = if (open(m % 9)) m % 9 else -1
            }
            val small = IntArray(9) { k -> if (won(plain, k, 1)) 1 else if (won(plain, k, 2)) 2 else 0 }
            val big = Ultimate.lines.firstOrNull { l -> small[l[0]] != 0 && l.all { small[it] == small[l[0]] } }?.let { small[it[0]] } ?: 3
            assertEquals(big, s.winner)
            while (s.count > 0) s.undo(); assertTrue(s.cells.all { it == 0 } && s.small.all { it == 0 } && s.next == -1 && s.winner == 0)
        }
    }
    private fun won(p: IntArray, k: Int, who: Int) = Ultimate.lines.any { l -> l.all { p[k * 9 + it] == who } }

    /** Whenever the whole game can be won at once, a computer above the first levels does it. */
    @Test fun takesTheWin() {
        var found = 0
        for (seed in 1..300) { var s = UltimateState(1, seed = seed); val rng = Random(seed)
            while (true) { val b = Ultimate.board(s.moves); if (b.over()) break
                val win = b.legal().filter { m -> b.play(m); val w = b.winner == b.turn.let { 3 - it }; b.undo(); w }
                if (win.isNotEmpty()) { found++; assertTrue(Ultimate.think(s, 12) in win); break }
                s = Ultimate.play(s, b.legal().random(rng)) } }
        assertTrue(found > 50)
    }

    private fun game(seed: Int, a: (UltimateState, UltimateBoard, Random) -> Int, b: (UltimateState, UltimateBoard, Random) -> Int): Int {
        var s = UltimateState(1, seed = seed); val rng = Random(seed)
        while (true) { val bd = Ultimate.board(s.moves); if (bd.over()) return when (bd.winner) { 1 -> 2; 2 -> 0; else -> 1 }; val m = if (bd.turn == 1) a(s, bd, rng) else b(s, bd, rng); assertTrue(m in bd.legal()); s = Ultimate.play(s, m) }
    }
    /** Takes a small board when it can, otherwise does not hand one over, otherwise anything. */
    private fun learner(b: UltimateBoard, r: Random): Int {
        val all = b.legal().toList(); val me = b.turn
        all.firstOrNull { m -> b.play(m); val t = b.small[m / 9] == me; b.undo(); t }?.let { return it }
        val safe = all.filter { m -> b.play(m); val n = b.next; val bad = n < 0 || b.legal().any { x -> b.play(x); val t = b.small[x / 9] == 3 - me; b.undo(); t }; b.undo(); !bad }
        return (safe.ifEmpty { all }).random(r)
    }

    @Test fun levelsRiseGently() {
        for (level in listOf(1, 3, 6, 10)) { val pts = (1..20).sumOf { i -> if (i % 2 == 0) game(i, { _, b, r -> learner(b, r) }, { s, _, _ -> Ultimate.think(s, level) }) else 2 - game(i, { s, _, _ -> Ultimate.think(s, level) }, { _, b, r -> learner(b, r) }) }; println("a learner takes $pts of 40 points from level $level"); if (level == 1) assertTrue(pts >= 28) }
        for ((low, high) in listOf(1 to 4, 4 to 8, 8 to 13, 13 to 19, 19 to 25, 25 to 32)) {
            val n = if (low < 19) 10 else 6
            val pts = (1..n).sumOf { i -> if (i % 2 == 0) game(i, { s, _, _ -> Ultimate.think(s, high) }, { s, _, _ -> Ultimate.think(s, low) }) else 2 - game(i, { s, _, _ -> Ultimate.think(s, low) }, { s, _, _ -> Ultimate.think(s, high) }) }
            println("level $high takes $pts of ${n * 2} from level $low"); assertTrue(pts > n, "level $high against $low")
        }
        for (level in listOf(1, 20, 40)) { val t = System.nanoTime(); Ultimate.think(UltimateState(level, moves = listOf(40, 36, 4), seed = 3), level); println("level $level answers in ${(System.nanoTime() - t) / 1_000_000} ms") }
    }
    @Test fun undoAndSave() {
        var s = UltimateState(1, seed = 5); repeat(7) { s = Ultimate.play(s, Ultimate.think(s, 1)) }; assertEquals(6, Ultimate.undo(s).moves.size); assertEquals(5, Ultimate.undo(s.copy(cross = false)).moves.size)
        assertEquals(s, GameSaveJson.decodeFromString(UltimateState.serializer(), GameSaveJson.encodeToString(UltimateState.serializer(), s)))
    }
}

/** Opens Ultimate Noughts on pretend screens and takes pictures (SHOTS=dir). */
class UltimateScreenTest {
    private val g = GameCatalog500.byId("ultimate_ttt")!!
    private fun json(s: UltimateState) = GameSaveJson.encodeToString(UltimateState.serializer(), s)
    private fun GameScreen.cell(m: Int): Offset { val r = duelBoard("Ultimate Noughts board"); val side = r.width; val e = side * .05f; val gap = (side - e * 2) * .035f; val b = (side - e * 2 - gap * 2) / 3; val u = b / 3; val k = m / 9; val sq = m % 9; return Offset(r.left + e + k % 3 * (b + gap) + (sq % 3 + .5f) * u, r.top + e + k / 3 * (b + gap) + (sq / 3 + .5f) * u) }
    private fun find(cross: Int, want: (UltimateState, UltimateBoard) -> Boolean): UltimateState {
        for (seed in 1..400) { var s = UltimateState(1, seed = seed); val rng = Random(seed); while (true) { val b = Ultimate.board(s.moves); if (b.over()) break; if (b.turn == 1 && want(s, b)) return s; s = Ultimate.play(s, if (b.turn == 1) Ultimate.think(s, cross) else b.legal().random(rng)) } }
        error("no such position")
    }
    private val middle by lazy { find(8) { s, b -> s.moves.size >= 24 && (0..8).count { b.small[it] != 0 } >= 2 } }
    private fun winsNow(b: UltimateBoard) = b.legal().firstOrNull { m -> b.play(m); val w = b.winner == 1; b.undo(); w }
    private val winning by lazy { find(14) { _, b -> winsNow(b) != null } }

    @Test fun start() = GameScreen("ultimate", g, level = 1).use { s -> s.wait(1500); s.shot("start"); s.duelTap(s.cell(40)); s.wait(120); s.shot("drawing"); s.wait(500); s.shot("first"); repeat(40) { s.wait(64); Thread.sleep(10) }; s.shot("reply") }
    @Test fun middle() { for (dark in listOf(false, true)) GameScreen("ultimate", g, dark, level = 5, save = json(middle.copy(level = 5))).use { s -> s.wait(700); s.shot("middle") } }
    @Test fun sizes() {
        val save = json(middle.copy(level = 5)); GameScreen("ultimate", g, false, 1280, 800, 1f, level = 5, save = save).use { it.wait(600); it.shot("desk") }
        GameScreen("ultimate", g, true, 2340, 1080, 2.75f, level = 5, save = save).use { it.wait(600); it.shot("side") }; GameScreen("ultimate", g, false, 720, 1280, 2.1f, level = 5, save = save).use { it.wait(600); it.shot("small") }
    }
    @Test fun guide() = GameScreen("ultimate", g, guide = true).use { s -> s.wait(1400); s.shot("guide1"); for (i in 2..4) { s.tap(.63f, .741f); s.wait(2400); s.shot("guide$i") } }
    @Test fun winTheLevel() = GameScreen("ultimate", g, level = 1, save = json(winning)).use { s -> s.wait(500); s.duelTap(s.cell(winsNow(Ultimate.board(winning.moves))!!)); s.wait(1100); s.shot("big"); s.wait(5000); s.shot("won"); assertEquals(2, s.store.statsFor(g).currentLevel) }
    @Test fun twoPlayers() = GameScreen("ultimate", g).use { s ->
        s.tap(.62f, .948f); s.wait(1800); val rng = Random(3); var moves = emptyList<Int>()
        fun now() = GameSaveJson.decodeFromString(UltimateState.serializer(), s.store.loadGameJson(s.store.saveSlotFor("ultimate_ttt__friends"))!!).moves
        for (i in 0 until 16) { val b = Ultimate.board(moves); val m = b.legal().filter { x -> b.play(x); val ok = b.winner == 0; b.undo(); ok }.random(rng); s.duelTap(s.cell(m)); s.wait(900); moves = moves + m; assertEquals(moves, now(), "move ${i + 1}") }
        s.shot("friends"); s.tap(.14f, .948f); s.wait(400); assertEquals(moves.size - 1, now().size)
    }
}
