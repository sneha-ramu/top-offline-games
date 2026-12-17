package com.topgames

import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*

class SnakesTest {
    @Test fun boardsAreCleanAndAlwaysTheSame() = (1..60).forEach { n ->
        val b = Snakes.board(n); val ends = b.ladders.keys + b.ladders.values + b.snakes.keys + b.snakes.values; assertEquals((b.ladders.size + b.snakes.size) * 2, ends.size, "board $n shares a square")
        assertTrue(b.last !in ends && 1 !in ends, "board $n"); assertTrue(b.ladders.all { it.value > it.key } && b.snakes.all { it.value < it.key }); assertTrue(b.ladders.size >= 3 && b.snakes.size >= 2, "board $n: ${b.ladders.size} ladders ${b.snakes.size} snakes")
        // Six snakes in a row would be a wall nobody can pass.
        assertTrue((1..b.last - 6).none { s -> (s until s + 6).all { it in b.snakes } })
        if (n in listOf(1, 3, 5, 8, 12, 20, 40)) println("board $n ${b.cols}x${b.rows} ladders ${b.ladders} snakes ${b.snakes}")
    }
    private fun play(seed: Int, level: Int, seats: List<Int>, friend: Boolean = false): SnakesState {
        var s = Snakes.new(level, level, seed, seats, friend = friend); var n = 0
        while (s.winner < 0) { assertTrue(n++ < 4000, "never ends"); if (s.choosing) { s = Snakes.choose(s, Snakes.wantsFlute(s)).state; continue }; val (f, t) = Snakes.throwDie(s); assertTrue(f in 1..6); val step = Snakes.walk(t); assertTrue(step.hops.size == f + 1 || step.hops.size <= 2, "hops ${step.hops.size} for $f"); s = step.state }
        return s
    }
    @Test fun roundsEndAndLevelsCanBeWon() { for (level in listOf(1, 2, 3, 5, 9, 12, 21, 40)) { val r = (1..400).map { play(it, level, Snakes.rivals(level)) }; val w = r.count { it.winner == 0 }; val n = Snakes.rivals(level).count { it > 0 }; println("level $level: you win $w of 400 against ${n - 1}, ${r.sumOf { it.turns } / 400} turns"); assertTrue(w > 400 / n * 6 / 10); if (level <= 2) assertTrue(w > 205, "early levels should be kind") } }
    @Test fun tooManyWalksBackAndFlutesHold() {
        val b = Snakes.board(1); val s = Snakes.new(1, 1, 3, listOf(1, 0, 2, 0)).copy(at = listOf(b.last - 2, 0, 0, 0), die = 5); val w = Snakes.walk(s); assertEquals(listOf(b.last - 2), w.hops); assertEquals(b.last - 2, w.state.at[0])
        assertEquals(b.last, Snakes.walk(s.copy(die = 2)).state.at[0]); assertEquals(0, Snakes.walk(s.copy(at = listOf(0, 0, 0, 0), die = 5)).state.at[0]); assertEquals(1, Snakes.walk(s.copy(at = listOf(0, 0, 0, 0), die = 6)).state.at[0])
        val (head, tail) = b.snakes.entries.first(); val on = s.copy(at = listOf(head - 1, 0, 0, 0), die = 1); val c = Snakes.walk(on); assertEquals(SnakesStep.Kind.CHOICE, c.kind); assertTrue(c.state.choosing)
        val stay = Snakes.choose(c.state, true).state; assertEquals(head, stay.at[0]); assertEquals(2, stay.flutes[0]); assertEquals(2, stay.turn); assertEquals(tail, Snakes.choose(c.state, false).state.at[0])
        assertEquals(stay, GameSaveJson.decodeFromString(SnakesState.serializer(), GameSaveJson.encodeToString(SnakesState.serializer(), stay)))
    }
}
