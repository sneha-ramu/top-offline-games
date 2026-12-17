package com.topgames

import com.topgames.core.GameCatalog500
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*

class PachisiTest {
    @Test fun theCrossFitsTogether() {
        assertEquals(96, Pachisi.Squares.toSet().size); assertEquals(12, Pachisi.Castles.size)
        for (seat in 0..3) {
            val way = (0 until Pachisi.HOME).map { Pachisi.square(seat, it)!! }
            assertEquals(83, way.size); assertEquals(Pachisi.cell(seat, 1, 0), way.first()); assertEquals(Pachisi.cell(seat, 1, 0), way.last())
            for (i in 1 until way.size - 1) { val (a, b) = way[i - 1]; val (c, d) = way[i]; assertEquals(1, maxOf(kotlin.math.abs(a - c), kotlin.math.abs(b - d)), "seat $seat step $i is one square on") }
            assertTrue(way.all { it in Pachisi.Squares }); assertEquals(Pachisi.cell(seat, 1, 1), way[81])
        }
    }
    @Test fun theShellsCountFairly() {
        var s = Pachisi.new(1, 7, listOf(1, 0, 2, 0), true); val seen = IntArray(7)
        repeat(64_000) { s = Pachisi.throwShells(s); seen[s.shells]++; assertEquals(s.shells, s.faces.countOneBits()) }
        val expect = listOf(1, 6, 15, 20, 15, 6, 1); for (i in 0..6) assertTrue(seen[i] in expect[i] * 1000 * 8 / 10..expect[i] * 1000 * 12 / 10 + 50, "$i up: ${seen[i]}")
        assertEquals(listOf(25, 10, 2, 3, 4, 5, 6), (0..6).map { Pachisi.move(it) })
    }
    private fun at(a: List<Int>, b: List<Int>, n: Int, turn: Int = 0) = PachisiState(1, listOf(1, 0, 2, 0), true, listOf(a, emptyList(), b, emptyList()), turn, n)
    @Test fun rules() {
        // Any throw brings a piece out; it lands on the throw's square counted from the middle.
        assertEquals(2, Pachisi.step(at(listOf(-1, -1), listOf(-1, -1), 3), 0).to)
        // Any throw that reaches the middle brings a piece home; a piece at home does not move.
        assertEquals(listOf(0), Pachisi.legal(at(listOf(82, Pachisi.HOME), listOf(-1, -1), 4))); assertEquals(Pachisi.HOME, Pachisi.step(at(listOf(80, -1), listOf(-1, -1), 3), 0).to); assertEquals(Pachisi.HOME, Pachisi.step(at(listOf(82, -1), listOf(-1, -1), 25), 0).to)
        // Catching on an open square sends the rival back; it does not throw again.
        val a = 20; val sq = Pachisi.square(0, a + 3)!!; val b = (0 until Pachisi.HOME).first { Pachisi.square(2, it) == sq }
        val hit = Pachisi.step(at(listOf(a, -1), listOf(b, -1), 3), 0); assertTrue(sq !in Pachisi.Castles); assertEquals(listOf(2 to 0), hit.hit); assertEquals(-1, hit.state.pieces[2][0]); assertFalse(hit.again); assertEquals(2, hit.state.turn)
        // Nobody is caught on a castle.
        val c = Pachisi.Castles.first { it in (0 until Pachisi.HOME).map { i -> Pachisi.square(0, i) } && it in (0 until Pachisi.HOME).map { i -> Pachisi.square(2, i) } }
        val ca = (0 until Pachisi.HOME).first { Pachisi.square(0, it) == c }; val cb = (0 until Pachisi.HOME).first { Pachisi.square(2, it) == c }
        if (ca >= 2) { val st = Pachisi.step(at(listOf(ca - 2, -1), listOf(cb, -1), 2), 0); assertTrue(st.hit.isEmpty()); assertEquals(cb, st.state.pieces[2][0]) }
        // Only the top throw, 25, throws again; 6 and 10 pass the turn, and so does a throw with no move.
        assertTrue(Pachisi.step(at(listOf(5, -1), listOf(-1, -1), 25), 0).again); assertFalse(Pachisi.step(at(listOf(5, -1), listOf(-1, -1), 10), 0).again); assertFalse(Pachisi.step(at(listOf(5, -1), listOf(-1, -1), 6), 0).again); assertEquals(2, Pachisi.pass(at(listOf(Pachisi.HOME, -1), listOf(-1, -1), 25)).turn); assertEquals(2, Pachisi.step(at(listOf(5, -1), listOf(-1, -1), 3), 0).state.turn)
        assertEquals(0, Pachisi.step(at(listOf(Pachisi.HOME, 80), listOf(-1, -1), 3), 1).state.winner)
        val u = Pachisi.step(at(listOf(28, 3), listOf(5, -1), 3), 0, keep = true).state; val back = Pachisi.undo(u); assertEquals(listOf(28, 3), back.pieces[0]); assertEquals(3, back.throwN); assertEquals(1, back.helps)
        assertEquals(u, GameSaveJson.decodeFromString(PachisiState.serializer(), GameSaveJson.encodeToString(PachisiState.serializer(), u)))
    }
    private fun play(seed: Int, level: Int, seats: List<Int>, quick: Boolean, who: (PachisiState) -> Int): PachisiState {
        var s = Pachisi.new(level, seed, seats, quick); var n = 0
        while (s.winner < 0) { assertTrue(n++ < 20000, "a round never ends"); s = Pachisi.throwShells(s); s = if (Pachisi.legal(s).isEmpty()) Pachisi.pass(s) else Pachisi.step(s, who(s)).state; for (o in 0..3) assertTrue(s.pieces[o].all { it in -1..Pachisi.HOME }) }
        return s
    }
    @Test fun roundsEndAndLevelsCanBeWon() {
        for (quick in listOf(true, false)) for (seats in listOf(listOf(1, 0, 2, 0), listOf(1, 2, 2, 2))) { var turns = 0; val w = IntArray(4); repeat(200) { val e = play(it, 30, seats, quick) { s -> Pachisi.best(s) }; w[e.winner]++; turns += e.turns }; println("quick $quick ${seats.count { it > 0 }} players: ${turns / 200} turns, wins ${w.toList()}"); val fair = 200 / seats.count { it > 0 }; assertTrue(seats.indices.filter { seats[it] > 0 }.all { w[it] in fair * 6 / 10..fair * 14 / 10 }) }
        for (level in listOf(1, 4, 10, 25)) { val seats = Pachisi.rivals(level); val wins = (1..200).count { play(it, level, seats, Pachisi.quickLevel(level)) { s -> if (s.turn == 0) Pachisi.best(s) else Pachisi.think(s, level) }.winner == 0 }; println("level $level: a careful player wins $wins of 200 (${seats.count { it > 0 }} players)"); assertTrue(wins > 200 / seats.count { it > 0 } * 8 / 10) }
        // A careful player beats a careless one, so the levels rise.
        val careful = (1..300).count { play(it, 1, listOf(1, 0, 2, 0), true) { s -> if (s.turn == 0) Pachisi.best(s) else Pachisi.think(s, 1) }.winner == 0 }; println("careful beats level 1 in $careful of 300"); assertTrue(careful > 165)
    }
}

class PachisiScreenTest {
    private val g = GameCatalog500.byId("ludo_race")!!.copy(id = "pachisi_cross", title = "Pachisi", subtitle = "Throw the cowries round the royal cross")
    private fun json(s: PachisiState) = GameSaveJson.encodeToString(PachisiState.serializer(), s)
    private fun GameScreen.throwIt() { runCatching { duelBoard("Throw the shells") }.getOrNull()?.let { duelTap(it.center) } }
    private val four = listOf(1, 2, 2, 2)
    private val middle = PachisiState(4, four, false, listOf(listOf(-1, 14, 14, 60), listOf(8, 30, -1, Pachisi.HOME), listOf(-1, 22, 41, 77), listOf(3, 47, 25, -1)), seed = 5)

    @Test fun start() = GameScreen("pachisi", g, level = 1).use { s -> s.wait(900); s.shot("start"); s.throwIt(); s.wait(200); s.shot("throw"); s.wait(700); s.shot("thrown"); s.wait(2500); s.shot("after") }
    @Test fun dark() = GameScreen("pachisi", g, true, level = 4, save = json(middle)).use { s -> s.wait(500); s.shot("middle") }
    @Test fun light() = GameScreen("pachisi", g, false, level = 4, save = json(middle)).use { s -> s.wait(500); s.shot("middle_light") }
    /** You throw and move by touch, three computers answer; the round must go on without sticking. */
    @Test fun roundGoesOn() = GameScreen("pachisi", g, level = 4, save = json(middle)).use { s ->
        fun now() = s.store.loadGameJson(s.store.saveSlotFor("pachisi_cross"))?.let { GameSaveJson.decodeFromString(PachisiState.serializer(), it) }
        var t = 0; var shots = 0; var last = 0
        while (true) {
            val n = now() ?: break; last = n.turns; if (n.turns >= 16 || n.winner >= 0) break
            if (n.turn == 0 && n.throwN == 0) s.throwIt() else if (n.turn == 0) Pachisi.choices(n).firstOrNull()?.let { p -> val r = s.duelBoard("Pachisi board"); val side = r.width; val cell = side / 20.2f; val edge = cell * .6f; val at = n.pieces[0][p]; val (x, y) = if (at >= 0) Pachisi.square(0, at)!! else Pachisi.cell(0, 1, 0).let { it.first to it.second - 1 }; s.duelTap(androidx.compose.ui.geometry.Offset(r.left + edge + (x + .5f) * cell, r.top + edge + (y + .3f) * cell)) }
            repeat(22) { s.wait(64) }; t++; if (t % 12 == 0 && shots < 3) s.shot("on${shots++}"); assertTrue(t < 260, "the round stands still at turn ${n.turns}, seat ${n.turn}, throw ${n.throwN}")
        }
        assertTrue(last > 6)
    }
    @Test fun friends() = GameScreen("pachisi", g).use { s -> s.duelTapText("Players"); s.wait(1500); s.shot("friends") }
    @Test fun sizes() {
        val save = json(middle); GameScreen("pachisi", g, false, 1280, 800, 1f, level = 4, save = save).use { it.wait(500); it.shot("desk") }
        GameScreen("pachisi", g, true, 2340, 1080, 2.75f, level = 4, save = save).use { it.wait(500); it.shot("side") }; GameScreen("pachisi", g, false, 720, 1280, 2.1f, level = 4, save = save).use { it.wait(500); it.shot("small") }
    }
    @Test fun guide() = GameScreen("pachisi", g, guide = true).use { s -> s.wait(1500); s.shot("guide1"); for (i in 2..4) { s.tap(.63f, .741f); s.wait(2200); s.shot("guide$i") } }
    @Test fun cover() = eastCovers("pachisi", g)
}
