package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*

/** Opens snakes and ladders on pretend screens and takes pictures (SHOTS=dir). */
class SnakesScreenTest {
    private val g = GameCatalog500.byId("snakes_ladders")!!
    private fun json(s: SnakesState) = GameSaveJson.encodeToString(SnakesState.serializer(), s)
    private fun GameScreen.throwDie() = tap(.39f, .948f)
    /** A place from which the next throw does what we want to see. */
    private fun before(level: Int, seats: List<Int>, kind: SnakesStep.Kind, flutes: Int = 0): SnakesState {
        for (seed in 1..4000) { val b = Snakes.board(level); val at = 1 + seed % (b.last - 1); if (at in b.snakes || at in b.ladders) continue
            val s = Snakes.new(level, level, seed, seats).copy(at = listOf(at, 5, 9, 2), flutes = listOf(flutes, 0, 1, 0)); val t = Snakes.walk(Snakes.throwDie(s).second); if (t.kind == kind && (kind == SnakesStep.Kind.WON || kind == SnakesStep.Kind.CHOICE && t.from - b.snakes.getValue(t.from) > b.cols || kotlin.math.abs(t.to - t.from) > b.cols)) return s }
        error("no such place")
    }
    private val four = listOf(1, 2, 2, 2)

    @Test fun boards() { for (n in listOf(1, 2, 4, 5, 8)) GameScreen("snakes$n", g, level = n, save = json(Snakes.new(n, n, 5, Snakes.rivals(n)).copy(at = listOf(3, 8, 11, 4)))).use { s -> s.wait(700); s.shot("board") } }
    @Test fun dark() = GameScreen("snakes", g, true, level = 9, save = json(Snakes.new(9, 9, 5, four).copy(at = listOf(23, 41, 58, 41)))).use { s -> s.wait(700); s.shot("middle") }
    @Test fun ladder() = GameScreen("snakes", g, level = 4, save = json(before(4, four, SnakesStep.Kind.LADDER))).use { s -> s.wait(500); s.throwDie(); s.wait(300); s.shot("throw"); s.wait(1900); s.shot("ladder"); s.wait(500); s.shot("ladder2") }
    @Test fun snake() = GameScreen("snakes", g, level = 4, save = json(before(4, four, SnakesStep.Kind.SNAKE))).use { s -> s.wait(500); s.throwDie(); repeat(16) { i -> s.wait(250); if (i in 6..13) s.shot("snake$i") } }
    @Test fun flute() = GameScreen("snakes", g, level = 4, save = json(before(4, four, SnakesStep.Kind.CHOICE, 2))).use { s -> s.wait(500); s.throwDie(); s.wait(3600); s.shot("choice") }
    @Test fun win() = GameScreen("snakes", g, level = 2, save = json(before(2, Snakes.rivals(2), SnakesStep.Kind.WON))).use { s -> s.wait(500); s.throwDie(); s.wait(2500); s.shot("top"); s.wait(4000); s.shot("won"); assertEquals(3, s.store.statsFor(g).currentLevel) }
    /** Throws by touch while three computers play along; the round must reach its end. */
    @Test fun roundGoesOn() = GameScreen("snakes", g, level = 4).use { s ->
        fun now() = s.store.loadGameJson(s.store.saveSlotFor("snakes_ladders"))?.let { GameSaveJson.decodeFromString(SnakesState.serializer(), it) }
        s.throwDie(); s.wait(2500); var t = 0; while (true) { val n = now() ?: break; if (n.winner >= 0 || n.turns > 40) break; if (n.choosing && n.turn == 0) { s.tap(.5f, if (Snakes.board(4).y(n.at[0]) > Snakes.board(4).rows / 2f) .672f else .449f) } else if (n.turn == 0 && n.die == 0) s.throwDie(); repeat(20) { s.wait(64) }; t++; if (t == 30) s.shot("later"); assertTrue(t < 200, "the round stands still at turn ${n.turns}, seat ${n.turn}, die ${n.die}") }
    }
    @Test fun sizes() {
        val save = json(Snakes.new(9, 9, 5, four).copy(at = listOf(23, 41, 58, 41))); GameScreen("snakes", g, false, 1280, 800, 1f, level = 9, save = save).use { it.wait(500); it.shot("desk") }
        GameScreen("snakes", g, true, 2340, 1080, 2.75f, level = 9, save = save).use { it.wait(500); it.shot("side") }; GameScreen("snakes", g, false, 720, 1280, 2.1f, level = 9, save = save).use { it.wait(500); it.shot("small") }
    }
    @Test fun guide() = GameScreen("snakes", g, guide = true).use { s -> s.wait(900); s.shot("guide1"); for (i in 2..4) { s.tap(.63f, .741f); s.wait(1700); s.shot("guide$i") } }
    @Test fun friends() = GameScreen("snakes", g).use { s -> s.tap(.62f, .948f); s.wait(1500); s.shot("friends") }
}
