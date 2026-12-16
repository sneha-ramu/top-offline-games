package com.topgames

import androidx.compose.ui.geometry.Offset
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.random.Random
import kotlin.test.*

class HexBridgesTest {
    @Test fun fullBoardsHaveOneWinner() {
        val rng = Random(1)
        for (n in listOf(5, 7, 9, 11)) repeat(300) {
            val b = HexBridgesBoard(n); for (c in (0 until n * n).shuffled(rng)) b.play(c)
            val red = HexBridges.joins(b, 0); val blue = HexBridges.joins(b, 1); assertTrue(red != blue, "exactly one side joins")
            val p = HexBridges.path(b, if (red) 0 else 1)!!; for (i in 0 until p.size - 1) assertTrue(p[i + 1] in HexBridges.neighbours(n)[p[i]])
        }
        // Six neighbours inside, fewer on the edge; neighbours are mutual.
        val nb = HexBridges.neighbours(7); assertEquals(6, nb[24].size); assertEquals(2, nb[0].size); assertEquals(3, nb[6].size)
        for (c in 0 until 49) for (m in nb[c]) assertTrue(c in nb[m])
        // The swap mirrors the first stone and turns it blue; red moves again.
        val s = HexBridgesState(1, 7, listOf(3, HexBridges.SWAP), swapRule = true); val b = HexBridges.board(s); assertEquals(1, b.cells[21]); assertEquals(-1, b.cells[3]); assertEquals(0, b.turn)
    }
    @Test fun winsAndBlocks() {
        // Red needs one more stone in the middle column; blue must block it.
        val n = 7; val s0 = HexBridgesState(9, n, moves = listOf(3, 0, 10, 1, 17, 2, 31, 4, 38, 5, 45, 6))
        val b = HexBridges.board(s0); assertEquals(0, b.turn); assertEquals(24, HexBridges.think(s0, 9))
        val s1 = s0.copy(moves = s0.moves.dropLast(1)); val b1 = HexBridges.board(s1); assertEquals(1, b1.turn)
        assertEquals(24, HexBridges.think(s1, 9))
        // Bridge carriers: two stones a bridge apart share exactly two empty neighbours.
        val br = HexBridgesBoard(n); br.cells[8] = 0; br.cells[16] = 0; br.turn = 1
        val carriers = HexBridges.neighbours(n)[8].filter { it in HexBridges.neighbours(n)[16] }; assertEquals(2, carriers.size)
    }
    private fun game(n: Int, red: Int, blue: Int, seed: Int): Int {
        var s = HexBridgesState(1, n, seed = seed); var b = HexBridges.board(s)
        // A fixed fair first stone so the duel does not just measure who moves first.
        s = s.copy(moves = listOf(Random(seed).nextInt(n))); b = HexBridges.board(s)
        while (b.winner() < 0) { val m = HexBridges.think(s, if (b.turn == 0) red else blue); assertTrue(b.cells[m] < 0); s = s.copy(moves = s.moves + m); b = HexBridges.board(s) }
        return b.winner()
    }
    @Test fun levelsRiseGently() {
        SearchClock.patience = 3f // a busy test computer must not blur the levels
        val r = Random(3)
        // A learner who plays next to its own stones, else at random, takes most games from level 1.
        var learner = 0
        for (i in 0 until 20) { val n = 7; var s = HexBridgesState(1, n, seed = i, youRed = i % 2 == 0); var b = HexBridges.board(s); val me = if (i % 2 == 0) 0 else 1
            while (b.winner() < 0) { val m = if (b.turn == me) { val own = (0 until n * n).filter { b.cells[it] < 0 && HexBridges.neighbours(n)[it].any { x -> b.cells[x] == me } }; if (own.isNotEmpty() && r.nextFloat() < .7f) own.random(r) else b.empty().random(r) } else HexBridges.think(s, 1)
                s = s.copy(moves = s.moves + m); b = HexBridges.board(s) }
            if (b.winner() == me) learner++ }
        println("a learner wins $learner of 20 from level 1"); assertTrue(learner >= 12)
        for ((low, high) in listOf(1 to 4, 4 to 8, 8 to 13, 13 to 19, 19 to 25, 25 to 32)) {
            val n = if (high <= 13) 7 else 9; val games = if (high <= 13) 16 else 8; var won = 0
            for (i in 0 until games) { val hiRed = i % 2 == 0; val w = game(n, if (hiRed) high else low, if (hiRed) low else high, i + 11); if ((w == 0) == hiRed) won++ }
            println("level $high wins $won of $games against level $low on $n by $n"); assertTrue(won * 2 > games, "level $high against $low")
        }
        for ((level, n) in listOf(1 to 7, 20 to 9, 40 to 11)) { val s = HexBridgesState(level, n, moves = listOf(n + 2, n * 2 + 3), seed = 2); val t = System.nanoTime(); HexBridges.think(s, level); println("level $level answers in ${(System.nanoTime() - t) / 1_000_000} ms on $n by $n") }
    }
    @Test fun undoAndSave() {
        var s = HexBridges.new(1, 5); repeat(9) { s = HexBridges.play(s, HexBridges.think(s, 3)) }
        val u = HexBridges.undo(s); assertEquals(HexBridges.personSide(s), HexBridges.board(u).turn); assertTrue(u.moves.size < s.moves.size)
        assertEquals(s, GameSaveJson.decodeFromString(HexBridgesState.serializer(), GameSaveJson.encodeToString(HexBridgesState.serializer(), s)))
        // Under the swap rule the computer swaps a stone in the middle and leaves one on the edge.
        val mid = HexBridgesState(8, 7, listOf(24), swapRule = true, youRed = true); assertEquals(HexBridges.SWAP, HexBridges.think(mid, 8))
        val edge = HexBridgesState(8, 7, listOf(3), swapRule = true, youRed = true); assertNotEquals(HexBridges.SWAP, HexBridges.think(edge, 8))
    }
}

/** Opens Hex Bridges on pretend screens and takes pictures (SHOTS=dir). */
class HexBridgesScreenTest {
    private val g = GameCatalog500.byId("hex_bridge_strategy")!!
    private fun json(s: HexBridgesState) = GameSaveJson.encodeToString(HexBridgesState.serializer(), s)
    private fun GameScreen.cell(n: Int, c: Int): Offset {
        val r = duelBoard("Hex Bridges board"); val w = r.width; val h = r.height; val tall = h > w; val f = 1.2f; val root3 = 1.7320508f
        val sw0 = 1.5f * root3 * (n - 1 + 2 * f); val sh0 = 1.5f * (n - 1 + 2 * f); val sw = if (tall) sh0 else sw0; val sh = if (tall) sw0 else sh0
        val u = minOf(w / sw, h / sh); val ox = (w - sw * u) / 2; val oy = (h - sh * u) / 2
        val row = c / n; val col = c % n; val x = (col + row * .5f + 1.5f * f) * root3; val y = (row + f) * 1.5f
        return if (tall) Offset(r.left + ox + y * u, r.top + oy + x * u) else Offset(r.left + ox + x * u, r.top + oy + y * u)
    }
    private val middle by lazy { var s = HexBridgesState(5, 7, seed = 3); repeat(16) { s = HexBridges.play(s, HexBridges.think(s, 6)) }; s }
    @Test fun start() = GameScreen("hex", g, level = 1).use { s -> s.wait(1500); s.shot("start"); s.duelTap(s.cell(7, 24)); s.wait(120); s.shot("dropping"); repeat(40) { s.wait(64); Thread.sleep(10) }; s.shot("reply")
        val st = GameSaveJson.decodeFromString(HexBridgesState.serializer(), s.store.loadGameJson(s.store.saveSlotFor("hex_bridge_strategy"))!!); assertEquals(24, st.moves.first()); assertEquals(2, st.moves.size) }
    @Test fun middle() { for (dark in listOf(false, true)) GameScreen("hex", g, dark, level = 5, save = json(middle)).use { s -> s.wait(700); s.shot("middle") } }
    @Test fun sizes() {
        val save = json(middle); GameScreen("hex", g, false, 1280, 800, 1f, level = 5, save = save).use { it.wait(600); it.shot("desk") }
        GameScreen("hex", g, true, 2340, 1080, 2.75f, level = 5, save = save).use { it.wait(600); it.shot("side") }; GameScreen("hex", g, false, 720, 1280, 2.1f, level = 5, save = save).use { it.wait(600); it.shot("small") }
        val big = HexBridgesState(30, 11, seed = 2).let { var s = it; repeat(30) { s = HexBridges.play(s, HexBridges.think(s, 4)) }; s }
        GameScreen("hex", g, false, level = 30, save = json(big)).use { it.wait(600); it.shot("eleven") }
    }
    @Test fun guide() = GameScreen("hex", g, guide = true).use { s -> s.wait(1400); s.shot("guide1"); for (i in 2..4) { s.tap(.63f, .741f); s.wait(2600); s.shot("guide$i") } }
    @Test fun winTheLevel() {
        // Red (the person) has a column all but one stone; it is red's turn.
        val n = 7; val st = HexBridgesState(1, n, moves = listOf(3, 0, 10, 1, 17, 2, 31, 4, 38, 5, 45, 6), seed = 4)
        GameScreen("hex", g, level = 1, save = json(st)).use { s -> s.wait(600); s.duelTap(s.cell(n, 24)); s.wait(1100); s.shot("joined"); s.wait(5000); s.shot("won"); assertEquals(2, s.store.statsFor(g).currentLevel) }
    }
    @Test fun swapAndFriends() = GameScreen("hex", g).use { s ->
        s.tap(.62f, .948f); s.wait(1800); s.duelTapText("Swap rule: off"); s.wait(300); s.duelTap(s.cell(7, 24)); s.wait(500); s.shot("canswap"); s.duelTapText("Swap"); s.wait(600); s.shot("swapped")
        val st = GameSaveJson.decodeFromString(HexBridgesState.serializer(), s.store.loadGameJson(s.store.saveSlotFor("hex_bridge_strategy__friends"))!!); assertEquals(listOf(24, HexBridges.SWAP), st.moves)
    }
}

/** The covers of the eight new duel games, three to a picture, the size they have in the list. */
class DuelCoverSheetTest {
    @Test fun covers() {
        val dir = System.getenv("SHOTS") ?: return
        val ids = listOf("four_in_row_bot", "ultimate_ttt", "gomoku_five_stones", "mancala_kalah", "dominoes_draw", "naval_grid", "dots_and_boxes", "hex_bridge_strategy")
        ids.map { GameCatalog500.byId(it)!! }.chunked(3).forEachIndexed { i, games ->
            val scene = androidx.compose.ui.ImageComposeScene(1500, 340, androidx.compose.ui.unit.Density(2.5f)) { com.topgames.ui.CoverSheet(games) }
            repeat(6) { scene.render(it * 100_000_000L); Thread.sleep(30) }
            java.io.File(dir, "duelcovers${i + 1}.png").writeBytes(scene.render(900_000_000L).encodeToData(org.jetbrains.skia.EncodedImageFormat.PNG)!!.bytes); scene.close()
        }
    }
}
