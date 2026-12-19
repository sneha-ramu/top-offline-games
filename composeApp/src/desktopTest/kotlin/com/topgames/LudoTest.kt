package com.topgames

import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.random.Random
import kotlin.test.*

class LudoTest {
    @Test fun theBoardFitsTogether() {
        assertEquals(52, Ludo.Ring.toSet().size); Ludo.Ring.indices.forEach { i -> val a = Ludo.Ring[i]; val b = Ludo.Ring[(i + 1) % 52]; assertTrue(kotlin.math.abs(a.first - b.first) <= 1 && kotlin.math.abs(a.second - b.second) <= 1, "$i") }
        for (seat in 0..3) { val lane = (51..56).map { Ludo.cell(seat, it) }; assertTrue(lane.none { it in Ludo.Ring }); val before = Ludo.cell(seat, 50); assertEquals(1, kotlin.math.abs(before.first - lane[0].first) + kotlin.math.abs(before.second - lane[0].second)) }
        assertEquals(24, (0..3).flatMap { s -> (51..56).map { Ludo.cell(s, it) } }.toSet().size)
    }
    @Test fun theDieIsFair() {
        val n = IntArray(7); val pair = IntArray(37); var seed = 12345; var last = 1
        repeat(60000) { val r = FairDice.roll(seed); n[r.face]++; pair[(last - 1) * 6 + r.face]++; last = r.face; seed = r.next }
        val chi = (1..6).sumOf { val d = n[it] - 10000.0; d * d / 10000 }; val chi2 = (1..36).sumOf { val d = pair[it] - 60000 / 36.0; d * d / (60000 / 36.0) }; println("faces ${n.drop(1)} chi $chi pairs $chi2"); assertTrue(chi < 20.5); assertTrue(chi2 < 67)
        val firsts = IntArray(7); for (s in 1..12000) firsts[FairDice.roll(s).face]++; assertTrue((1..6).all { firsts[it] in 1820..2180 }, "${firsts.toList()}")
    }
    private fun at(a: List<Int>, b: List<Int>, die: Int, turn: Int = 0, quick: Boolean = false) = LudoState(1, listOf(1, 0, 2, 0), quick, listOf(a, emptyList(), b, emptyList()), turn, die)
    @Test fun allPawnsWaitForASix() {
        for (quick in listOf(true, false)) for (friends in listOf(true, false)) {
            val game = Ludo.new(4, 15, listOf(1, 1, 2, 2), quick, friend = friends)
            for (seat in 0..3) {
                assertEquals(List(4) { -1 }, game.pawns[seat])
                val start = game.copy(turn = seat)
                for (die in 1..5) assertTrue(Ludo.legal(start.copy(die = die)).isEmpty())
                assertFailsWith<IllegalArgumentException> { Ludo.move(start.copy(die = 1), 0) }
                val six = start.copy(die = 6)
                assertEquals(listOf(0, 1, 2, 3), Ludo.legal(six))
                val out = Ludo.move(six, 2).state
                assertEquals(listOf(-1, -1, 0, -1), out.pawns[seat])
                assertEquals(listOf(2), Ludo.legal(out.copy(die = 1)))
            }
        }
    }

    @Test fun forfeitedSixAndFinishedRaceCannotMovePawns() {
        val start = Ludo.new(1, 32, Ludo.rivals(1), quick = true)
        val third = start.copy(die = 6, sixes = 3)
        assertTrue(Ludo.choices(third).isEmpty())
        assertTrue(Ludo.legal(third).isEmpty())
        assertFailsWith<IllegalArgumentException> { Ludo.move(third, 0) }
        assertTrue(Ludo.pass(third).pawns.all { row -> row.all { it == -1 } })
        assertFalse(Ludo.canMove(start.copy(die = 6, winner = 0), 0))
    }

    @Test fun rules() {
        assertEquals(emptyList(), Ludo.legal(at(listOf(-1, -1, -1, -1), listOf(-1, -1, -1, -1), 5))); assertEquals(4, Ludo.legal(at(listOf(-1, -1, -1, -1), listOf(-1, -1, -1, -1), 6)).size)
        // Catching: seat 2 at its 5 stands on ring 31; seat 0 comes from 28 with a 3.
        val hit = Ludo.move(at(listOf(28, -1, -1, -1), listOf(5, -1, -1, -1), 3), 0); assertEquals(listOf(2 to 0), hit.hit); assertEquals(-1, hit.state.pawns[2][0]); assertFalse(hit.again); assertEquals(2, hit.state.turn)
        // Safe star: ring 34 is seat 2's place 8.
        assertTrue(Ludo.move(at(listOf(31, -1, -1, -1), listOf(8, -1, -1, -1), 3), 0).hit.isEmpty())
        // Two together are a wall, except on a star.
        assertEquals(emptyList(), Ludo.legal(at(listOf(28, -1, -1, -1), listOf(5, 5, -1, -1), 5))); assertEquals(listOf(0), Ludo.legal(at(listOf(31, -1, -1, -1), listOf(8, 8, -1, -1), 5)))
        // Home needs the exact number.
        assertEquals(emptyList(), Ludo.legal(at(listOf(53, -1, -1, -1), listOf(-1, -1, -1, -1), 4))); assertEquals(56, Ludo.move(at(listOf(53, -1, -1, -1), listOf(-1, -1, -1, -1), 3), 0).to)
        assertEquals(0, Ludo.move(at(listOf(56, 56, 56, 53), listOf(-1, -1, -1, -1), 3), 3).state.winner)
        val u = Ludo.move(at(listOf(28, 3, -1, -1), listOf(5, -1, -1, -1), 3), 0, keep = true).state; val b = Ludo.undo(u); assertEquals(listOf(28, 3, -1, -1), b.pawns[0]); assertEquals(3, b.die); assertEquals(1, b.helps)
        assertEquals(u, GameSaveJson.decodeFromString(LudoState.serializer(), GameSaveJson.encodeToString(LudoState.serializer(), u)))
    }
    private fun play(seed: Int, seats: List<Int>, quick: Boolean, who: (LudoState) -> Int): LudoState {
        var s = Ludo.new(4, seed, seats, quick); var n = 0
        while (s.winner < 0) { assertTrue(n++ < 9000, "a round never ends"); s = Ludo.roll(s); s = if (Ludo.tooManySixes(s) || Ludo.legal(s).isEmpty()) Ludo.pass(s) else Ludo.move(s, who(s)).state; for (o in 0..3) assertTrue(s.pawns[o].all { it in -1..56 }) }
        return s
    }
    @Test fun roundsAlwaysEndAndLevelsCanBeWon() {
        for (quick in listOf(true, false)) for (seats in listOf(listOf(1, 0, 2, 0), listOf(1, 2, 2, 0), listOf(1, 2, 2, 2))) { var turns = 0; val w = IntArray(4); repeat(240) { val e = play(it, seats, quick) { s -> Ludo.best(s) }; w[e.winner]++; turns += e.turns }; println("quick $quick ${seats.count { it > 0 }} players: ${turns / 240} turns, wins ${w.toList()}"); val fair = 240 / seats.count { it > 0 }; assertTrue(seats.indices.filter { seats[it] > 0 }.all { w[it] in fair * 6 / 10..fair * 14 / 10 }) }
        for (level in listOf(1, 3, 4, 10, 25)) { val wins = (1..200).count { play(it, Ludo.rivals(level), true) { s -> if (s.turn == 0) Ludo.best(s) else Ludo.think(s, level) }.winner == 0 }; println("level $level: a careful player wins $wins of 200 (${Ludo.rivals(level).count { it > 0 }} players)"); assertTrue(wins > 35) }
    }
}
