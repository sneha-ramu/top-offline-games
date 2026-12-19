package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.random.Random
import kotlin.test.*

class NutSortTest {
    private val game get() = GameCatalog500.byId("color_cannon_blast")!!.copy(id = "nuts_bolts_sort", title = "Nuts & Bolts", subtitle = "Spin each colour onto its own bolt")

    private fun playOut(s0: NutSortState): NutSortState { var s = s0; for (m in NutSort.solve(s.bolts, s.cap, 200_000)!!) s = NutSort.move(s, m.from, m.to)!!; return s }

    @Test fun everyLevelCanBeFinished() {
        val out = ArrayList<String>()
        for (level in (1..60) + listOf(80, 120, 300)) { val s = NutSort.new(level, 0); assertTrue(s.isUsable); assertFalse(NutSort.won(s), "level $level starts solved")
            val end = playOut(s); assertTrue(NutSort.won(end), "level $level"); out += "$level:${s.colours}x${s.cap}/${end.moves}" }
        println(out.joinToString(" "))
    }

    @Test fun endlessKeepsGoing() { for (n in 0 until 25) { val s = NutSort.new(1, 99, true, n); assertTrue(NutSort.won(playOut(s)), "puzzle $n") } }

    @Test fun onlyMatchingOrEmptyAndNoOverfill() {
        val s = NutSortState(bolts = listOf(listOf(0, 1), listOf(0), listOf(1, 1, 1), listOf()), cap = 4, colours = 2)
        assertEquals(0, NutSort.fits(s.bolts, 4, 0, 1), "red on blue")
        assertEquals(1, NutSort.fits(s.bolts, 4, 0, 2)); assertEquals(1, NutSort.fits(s.bolts, 4, 0, 3))
        val full = NutSortState(bolts = listOf(listOf(1, 1), listOf(0, 1, 1, 1), listOf()), cap = 4, colours = 2)
        assertEquals(0, NutSort.fits(full.bolts, 4, 0, 1), "no room"); assertEquals(3, NutSort.fits(full.bolts, 4, 1, 2), "a run moves together")
    }

    @Test fun undoAndSpareBolt() {
        val s = NutSort.new(5, 0); val m = NutSort.solve(s.bolts, s.cap, 100_000)!!.first(); val a = NutSort.move(s, m.from, m.to)!!
        assertEquals(s.bolts, NutSort.undo(a)!!.bolts); val b = NutSort.addBolt(s)!!; assertEquals(s.bolts.size + 1, b.bolts.size); assertNull(NutSort.addBolt(b)); assertEquals(2, NutSort.stars(b))
    }

    /** A careless player who moves at random can always be helped: from any position reached, a spare bolt or undo brings back a finish. */
    @Test fun neverStuck() {
        val rng = Random(4)
        repeat(30) { trial -> var s = NutSort.new(6 + trial, 0)
            repeat(25) { val moves = s.bolts.indices.flatMap { f -> s.bolts.indices.filter { t -> NutSort.fits(s.bolts, s.cap, f, t) > 0 }.map { f to it } }; if (moves.isNotEmpty()) { val (f, t) = moves[rng.nextInt(moves.size)]; s = NutSort.move(s, f, t)!! } }
            var back = s; while (NutSort.solve(back.bolts, back.cap, 60_000) == null) back = NutSort.undo(back) ?: break
            assertNotNull(NutSort.solve(back.bolts, back.cap, 60_000), "trial $trial cannot be rescued by undo") }
    }

    @Test fun saveCarriesOn() { val s = NutSort.move(NutSort.new(8, 0), 0, NutSort.new(8, 0).bolts.size - 1) ?: NutSort.new(8, 0); assertEquals(s, GameSaveJson.decodeFromString(NutSortState.serializer(), GameSaveJson.encodeToString(NutSortState.serializer(), s))) }

    @Test fun tapDuringFinalFlightStillAwardsTheLevel() {
        val game = GameCatalog500.byId("nuts_bolts_sort")!!
        SportScreen("nut-fast-finish", game, w = 360, h = 760, density = 1f).use { screen ->
            screen.wait(1600)
            val b = NutSort.new(1, 0)
            val moves = assertNotNull(NutSort.solve(b.bolts, b.cap, 200_000))
            fun tapBolt(i: Int) = screen.tap((84 + i * 96) / 360f, 440f / 760f)
            for (m in moves) {
                tapBolt(m.from)
                tapBolt(m.to)
            }
            tapBolt(moves.last().to)
            screen.wait(1808)
            assertEquals(OutcomeKind.WIN, screen.store.state.value.activeOutcome?.kind)
            assertEquals(2, screen.store.statsFor(game).currentLevel)
        }
    }

    @Test fun playOnScreen() {
        val g = game
        fun json(s: NutSortState) = GameSaveJson.encodeToString(NutSortState.serializer(), s)
        fun nearlyDone(level: Int): NutSortState { val s = NutSort.new(level, 0); val plan = NutSort.solve(s.bolts, s.cap, 200_000)!!; var x = s; for (m in plan.dropLast(1)) x = NutSort.move(x, m.from, m.to)!!; return x }
        GameScreen("nuts", g, false, level = 4).use { s -> s.wait(300); s.shot("enter"); s.wait(1500); s.shot("start"); s.wait(2500); s.shot("start_quiet")
            val st = NutSort.new(4, 0); val m = NutSort.solve(st.bolts, st.cap, 100_000)!!.first()
            // Bolts stand in one or two rows; find them by tapping where the layout puts them.
            s.tap(.5f, .5f); s.wait(500); s.shot("tap") }
        GameScreen("nuts9", g, false, level = 9).use { s -> s.wait(2500); s.shot("start") }
        GameScreen("nuts30", g, true, level = 30).use { s -> s.wait(2500); s.shot("start") }
        GameScreen("nuts", g, false, level = 3, save = json(nearlyDone(3))).use { s -> s.wait(1500); s.shot("nearly") }
        GameScreen("nuts", g, true, endless = true).use { s -> s.wait(2500); s.shot("endless") }
        GameScreen("nuts", g, false, 1280, 800, 1f, level = 12).use { s -> s.wait(2500); s.shot("desk") }
        GameScreen("nuts", g, true, 2340, 1080, 2.75f, level = 7).use { s -> s.wait(2500); s.shot("side") }
        GameScreen("nuts", g, false, 720, 1280, 2.1f, level = 15).use { s -> s.wait(2500); s.shot("small") }
        GameScreen("nuts", g, false, guide = true).use { s -> s.wait(1500); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .74f); s.wait(1400); s.shot("guide$i") } }
    }
}
