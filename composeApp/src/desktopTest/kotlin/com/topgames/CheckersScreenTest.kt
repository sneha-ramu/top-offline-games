package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.random.Random
import kotlin.test.*

/** Opens checkers on pretend screens and takes pictures (SHOTS=dir). */
class CheckersScreenTest {
    private val g = GameCatalog500.byId("checkers_bot")!!
    private fun json(s: CheckersState) = GameSaveJson.encodeToString(CheckersState.serializer(), s)
    private fun GameScreen.sq(s: Int): Pair<Float, Float> { val e = 1014 * .045f; val c = (1014 - e * 2) / 8; return (33 + e + (CheckersBoard.col(s) + .5f) * c) / 1080f to (660 + e + (7 - s / 4 + .5f) * c) / 2340f }
    private fun GameScreen.hit(s: Int) { val (x, y) = sq(s); tap(x, y) }

    /** Plays on from the start until [want] is true with red to move. */
    private fun find(red: Int, white: Int, want: (CheckersState, CheckersBoard) -> Boolean): CheckersState {
        for (seed in 1..600) { var s = CheckersState(1, seed = seed); while (true) { val b = Checkers.board(s.moves); if (Checkers.ended(s, b) != null || s.moves.size > 160) break; if (b.dark && want(s, b)) return s; s = Checkers.play(s, if (b.dark) Checkers.think(s, red) else if (white == 0) b.moves().random(Random(seed * 99 + s.moves.size)).path.toList() else Checkers.think(s, white)) } }
        error("no such position")
    }
    private val twoJumps by lazy { find(4, 1) { s, b -> s.moves.size > 14 && b.moves().let { m -> m[0].taken.size >= 2 && m.map { it.path[0] }.distinct().size == 1 } } }
    private val kings by lazy { find(8, 0) { s, b -> s.moves.size > 30 && b.sq.count { it == 2 } >= 2 && b.sq.count { it == 4 } >= 1 } }
    private val crowning by lazy { find(6, 1) { _, b -> b.moves().any { it.path.last() >= 28 && b.sq[it.path[0]] == 1 } } }
    private val winning by lazy { find(8, 0) { _, b -> b.moves().any { m -> val c = b.copy(); c.play(m); c.moves().isEmpty() } } }

    @Test fun start() = GameScreen("checkers", g, level = 1).use { s -> s.wait(420); s.shot("enter"); s.wait(1200); s.shot("start"); s.hit(9); s.wait(300); s.shot("chosen"); s.hit(13); s.wait(100); s.shot("slide"); repeat(50) { s.wait(64); Thread.sleep(10) }; s.shot("reply") }
    @Test fun jumps() = GameScreen("checkers", g, level = 1, save = json(twoJumps)).use { s -> s.wait(600); s.shot("must"); val m = Checkers.board(twoJumps.moves).moves().maxBy { it.path.size }; s.hit(m.path[0]); s.wait(250); s.hit(m.path.last()); s.wait(150); s.shot("jump1"); s.wait(330); s.shot("jump2"); s.wait(900); s.shot("jumped") }
    @Test fun crown() = GameScreen("checkers", g, level = 1, save = json(crowning)).use { s -> s.wait(500); val b = Checkers.board(crowning.moves); val m = b.moves().first { it.path.last() >= 28 && b.sq[it.path[0]] == 1 }; s.hit(m.path[0]); s.wait(250); s.hit(m.path.last()); s.wait(230 * (m.path.size - 1) + 120); s.shot("crown"); s.wait(500); s.shot("crowned") }
    @Test fun middle() { for (dark in listOf(false, true)) GameScreen("checkers", g, dark, level = 5, save = json(kings.copy(level = 5))).use { s -> s.wait(500); s.shot("middle") } }
    @Test fun sizes() {
        val save = json(kings.copy(level = 5)); GameScreen("checkers", g, false, 1280, 800, 1f, level = 5, save = save).use { it.wait(500); it.shot("desk") }
        GameScreen("checkers", g, true, 2340, 1080, 2.75f, level = 5, save = save).use { it.wait(500); it.shot("side") }; GameScreen("checkers", g, false, 720, 1280, 2.1f, level = 5, save = save).use { it.wait(500); it.shot("small") }
    }
    @Test fun guide() = GameScreen("checkers", g, guide = true).use { s -> s.wait(900); s.shot("guide1"); for (i in 2..4) { s.tap(.63f, .741f); s.wait(1700); s.shot("guide$i") } }
    @Test fun winTheLevel() = GameScreen("checkers", g, level = 1, save = json(winning)).use { s ->
        s.wait(400); val m = Checkers.board(winning.moves).let { b -> b.moves().first { val c = b.copy(); c.play(it); c.moves().isEmpty() } }; s.hit(m.path[0]); s.wait(250); s.hit(m.path.last()); s.wait(4500); s.shot("won"); assertEquals(2, s.store.statsFor(g).currentLevel)
    }
    /** A whole game by touch on one screen, taps and drags in turn: each move must arrive in the saved game. */
    @Test fun twoPlayers() = GameScreen("checkers", g).use { s ->
        s.tap(.62f, .948f); s.wait(2200); val rng = Random(5); var moves = emptyList<List<Int>>()
        fun now() = GameSaveJson.decodeFromString(CheckersState.serializer(), s.store.loadGameJson(s.store.saveSlotFor("checkers_bot__friends"))!!)
        for (i in 0 until 26) {
            val m = Checkers.board(moves).moves().random(rng).path.toList(); val (x, y) = s.sq(m[0]); val (p, q) = s.sq(m.last())
            if (i % 3 == 1) s.drag(x, y, p, q) { if (i == 4) s.shot("drag") } else { s.hit(m[0]); s.wait(120); s.hit(m.last()) }
            s.wait(360 * m.size + 500); val n = now().moves; assertEquals(moves.size + 1, n.size, "move ${i + 1}: $m"); assertEquals(m.first() to m.last(), n.last().first() to n.last().last()); moves = n; if (i == 11) s.shot("friends")
        }
        s.tap(.14f, .948f); s.wait(200); assertEquals(25, now().moves.size)
    }
}
