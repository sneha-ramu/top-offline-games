package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*

/** Opens ludo on pretend screens and takes pictures (SHOTS=dir). */
class LudoScreenTest {
    private val g = GameCatalog500.byId("ludo_race")!!
    private fun json(s: LudoState) = GameSaveJson.encodeToString(LudoState.serializer(), s)
    private fun GameScreen.throwDie() = tap(.39f, .948f)
    private fun GameScreen.pawn(s: LudoState, p: Int) { val e = 1014 * .034f; val c = (1014 - e * 2) / 15; val (x, y) = if (s.pawns[0][p] >= 0) Ludo.cell(0, s.pawns[0][p]) else (if (p % 2 == 0) 1.55f else 3.45f).let { a -> a.toInt() to (if (p < 2) 10 else 12) }; tap((33 + e + (x + .5f) * c) / 1080f, (660 + e + (y + .3f) * c) / 2340f) }
    private val four = listOf(1, 2, 2, 2)
    private fun set(a: List<Int>, b: List<Int>, c: List<Int>, d: List<Int>, seed: Int = 1, level: Int = 4, die: Int = 0) = LudoState(level, four, level < 5, listOf(a, b, c, d), seed = seed, die = die)
    /** A seed whose next throw shows [face]. */
    private fun seed(face: Int) = (1..999).first { FairDice.roll(it).face == face }
    private val middle = set(listOf(-1, 14, 14, 53), listOf(8, 30, -1, 56), listOf(-1, 22, 41, 56), listOf(3, 3, 25, -1))

    @Test fun start() = GameScreen("ludo", g, level = 1).use { s -> s.wait(900); s.shot("start"); s.throwDie(); s.wait(250); s.shot("throw"); s.wait(2500); s.shot("after") }
    @Test fun choose() = GameScreen("ludo", g, level = 4, save = json(middle.copy(seed = seed(6)))).use { s -> s.wait(500); s.throwDie(); s.wait(1400); s.shot("choose"); s.pawn(middle, 3); s.wait(200); s.pawn(middle, 1); s.wait(420); s.shot("hop"); s.wait(1500); s.shot("again") }
    /** The pawn on 14 meets a red one five squares on, at its own place 19. */
    @Test fun takes() { val st = set(listOf(14, -1, -1, 56), listOf(5, -1, -1, 30), listOf(-1, -1, 41, 56), listOf(-1, 2, 25, -1), seed(4)); GameScreen("ludo", g, level = 4, save = json(st)).use { s -> s.wait(500); s.throwDie(); s.wait(2100); s.shot("take"); s.wait(400); s.shot("take2"); s.wait(700); s.shot("taken") } }
    @Test fun dark() = GameScreen("ludo", g, true, level = 4, save = json(middle)).use { s -> s.wait(500); s.shot("middle") }
    @Test fun win() { val st = set(listOf(56, 53, 2, -1), listOf(8, 30, -1, -1), listOf(-1, 22, 41, -1), listOf(3, 3, 25, -1), seed(3)); GameScreen("ludo", g, level = 4, save = json(st)).use { s -> s.wait(500); s.throwDie(); s.wait(1300); s.pawn(st, 1); s.wait(1500); s.shot("home"); s.wait(4000); s.shot("won"); assertEquals(5, s.store.statsFor(g).currentLevel) } }
/** You throw and move by touch, three computers answer; the round must go on and on without sticking. */
    @Test fun roundGoesOn() = GameScreen("ludo", g, level = 4, save = json(middle)).use { s ->
        fun now() = s.store.loadGameJson(s.store.saveSlotFor("ludo_race"))?.let { GameSaveJson.decodeFromString(LudoState.serializer(), it) }
        var t = 0; var shots = 0; var last = 0
        while (true) {
            val n = now() ?: break; last = n.turns; if (n.turns >= 24 || n.winner >= 0) break
            if (n.turn == 0 && n.die == 0) s.throwDie() else if (n.turn == 0) Ludo.choices(n).firstOrNull()?.let { s.pawn(n, it) }
            repeat(22) { s.wait(64) }; t++; if (t % 14 == 0 && shots < 3) s.shot("on${shots++}"); assertTrue(t < 260, "the round stands still at turn ${n.turns}, seat ${n.turn}, die ${n.die}")
        }
        assertTrue(last > 8)
    }
    @Test fun friends() = GameScreen("ludo", g).use { s -> s.tap(.62f, .948f); s.wait(1500); s.shot("friends") }
    @Test fun sizes() {
        val save = json(middle); GameScreen("ludo", g, false, 1280, 800, 1f, level = 4, save = save).use { it.wait(500); it.shot("desk") }
        GameScreen("ludo", g, true, 2340, 1080, 2.75f, level = 4, save = save).use { it.wait(500); it.shot("side") }; GameScreen("ludo", g, false, 720, 1280, 2.1f, level = 4, save = save).use { it.wait(500); it.shot("small") }
    }
    @Test fun guide() = GameScreen("ludo", g, guide = true).use { s -> s.wait(1200); s.shot("guide1"); for (i in 2..4) { s.tap(.63f, .741f); s.wait(1700); s.shot("guide$i") } }
}
