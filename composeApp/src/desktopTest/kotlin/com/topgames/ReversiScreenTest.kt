package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.random.Random
import kotlin.test.*

/** Opens reversi on pretend screens and takes pictures (SHOTS=dir). */
class ReversiScreenTest {
    private val g = GameCatalog500.byId("reversi_bot")!!
    private fun json(s: ReversiState) = GameSaveJson.encodeToString(ReversiState.serializer(), s)
    private fun GameScreen.hit(s: Int) { val e = 1014 * .045f; val c = (1014 - e * 2) / 8; tap((33 + e + (s % 8 + .5f) * c) / 1080f, (660 + e + (s / 8 + .5f) * c) / 2340f) }
    /** Black plays at [black], white anyhow, until [want] is true with black to move. */
    private fun find(black: Int, want: (ReversiState, ReversiBoard) -> Boolean): ReversiState {
        for (seed in 1..400) { var s = ReversiState(1, seed = seed); val rng = Random(seed); while (true) { val b = Reversi.board(s.moves); if (b.over()) break; if (b.blackMoves && want(s, b)) return s; s = Reversi.play(s, if (b.blackMoves) Reversi.think(s, black) else Reversi.legal(b).random(rng)) } }
        error("no such position")
    }
    private val middle by lazy { find(3) { s, _ -> s.moves.size >= 32 } }
    private val wave by lazy { find(3) { s, b -> s.moves.size > 24 && Reversi.legal(b).any { Reversi.count(Reversi.flips(b.me, b.you, it)) >= 9 } } }
    private val winning by lazy { find(12) { _, b -> Reversi.legal(b).any { m -> val c = b.copy(); c.play(m); c.over() && Reversi.count(c.black) > Reversi.count(c.white) } } }
    private fun last(s: ReversiState) = Reversi.board(s.moves).let { b -> Reversi.legal(b).first { m -> val c = b.copy(); c.play(m); c.over() && Reversi.count(c.black) > Reversi.count(c.white) } }

    @Test fun start() = GameScreen("reversi", g, level = 1).use { s -> s.wait(1500); s.shot("start"); s.hit(Reversi.legal(ReversiBoard())[0]); s.wait(200); s.shot("first"); repeat(50) { s.wait(64); Thread.sleep(10) }; s.shot("reply") }
    @Test fun wave() = GameScreen("reversi", g, level = 1, save = json(wave)).use { s -> s.wait(600); s.shot("before"); val b = Reversi.board(wave.moves); s.hit(Reversi.legal(b).maxBy { Reversi.count(Reversi.flips(b.me, b.you, it)) }); s.wait(230); s.shot("wave1"); s.wait(130); s.shot("wave2"); s.wait(130); s.shot("wave3"); s.wait(800); s.shot("after") }
    @Test fun middle() { for (dark in listOf(false, true)) GameScreen("reversi", g, dark, level = 5, save = json(middle.copy(level = 5))).use { s -> s.wait(500); s.shot("middle") } }
    @Test fun sizes() {
        val save = json(middle.copy(level = 5)); GameScreen("reversi", g, false, 1280, 800, 1f, level = 5, save = save).use { it.wait(500); it.shot("desk") }
        GameScreen("reversi", g, true, 2340, 1080, 2.75f, level = 5, save = save).use { it.wait(500); it.shot("side") }; GameScreen("reversi", g, false, 720, 1280, 2.1f, level = 5, save = save).use { it.wait(500); it.shot("small") }
    }
    @Test fun guide() = GameScreen("reversi", g, guide = true).use { s -> s.wait(1400); s.shot("guide1"); for (i in 2..4) { s.tap(.63f, .741f); s.wait(1900); s.shot("guide$i") } }
    @Test fun winTheLevel() = GameScreen("reversi", g, level = 1, save = json(winning)).use { s -> s.wait(400); s.hit(last(winning)); s.wait(6000); s.shot("won"); assertEquals(2, s.store.statsFor(g).currentLevel) }
    @Test fun endlessRound() = GameScreen("reversi", g, endless = true, save = json(winning.copy(endless = true))).use { s -> s.wait(400); s.hit(last(winning)); s.wait(6000); s.shot("round") }
    /** Many moves by touch on one screen: each must arrive in the saved game. */
    @Test fun twoPlayers() = GameScreen("reversi", g).use { s ->
        s.tap(.62f, .948f); s.wait(1800); val rng = Random(3); var moves = emptyList<Int>()
        fun now() = GameSaveJson.decodeFromString(ReversiState.serializer(), s.store.loadGameJson(s.store.saveSlotFor("reversi_bot__friends"))!!).moves
        for (i in 0 until 24) { val m = Reversi.legal(Reversi.board(moves)).random(rng); s.hit(m); s.wait(1700); moves = moves + m; assertEquals(moves, now(), "move ${i + 1}") }
        s.shot("friends"); s.tap(.14f, .948f); s.wait(400); assertEquals(23, now().size)
    }
}
