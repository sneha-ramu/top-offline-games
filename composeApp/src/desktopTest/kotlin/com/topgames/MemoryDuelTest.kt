package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import com.topgames.ui.games.DuoSave
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MemoryDuelTest {
    private val game get() = GameCatalog500.byId("air_hockey_2p")!!.copy(id = "memory_duel_2p", title = "Memory Duel", subtitle = "Find more pairs than your rival")

    @Test fun rules() {
        for (n in listOf(12, 16, 20, 24, 30, 36)) { val s = MemoryDuel.deal(3, false, false, n, n); assertEquals(n, s.cards.size); assertTrue(s.cards.groupBy { it }.values.all { it.size == 2 }); val (c, r) = MemoryDuel.grid(n); assertEquals(n, c * r) }
        var s = MemoryDuel.deal(1, false, true, 11, 12)
        val a = 0; val b = s.cards.indices.first { it != a && s.cards[it] == s.cards[a] }; val other = s.cards.indices.first { s.cards[it] != s.cards[a] }
        // Any face-down card may be turned, even one that makes a bad guess.
        s = MemoryDuel.flip(s, a); assertEquals(listOf(a), s.up); assertEquals(s, MemoryDuel.flip(s, a), "the same card twice does nothing")
        s = MemoryDuel.flip(s, b); assertEquals(0, s.turn, "a pair goes again"); assertEquals(1, s.pairs[0]); assertTrue(s.up.isEmpty())
        val c0 = s.cards.indices.first { s.taken[it] < 0 && it != other && s.cards[it] != s.cards[other] }
        s = MemoryDuel.flip(MemoryDuel.flip(s, other), c0); assertTrue(s.miss); assertEquals(s, MemoryDuel.flip(s, s.cards.indices.first { s.taken[it] < 0 && it !in s.up }), "nothing turns while two differ")
        s = MemoryDuel.settle(s); assertEquals(1, s.turn); assertTrue(s.up.isEmpty())
        val save = DuoSave(s, MemoryDuel.next(s), true); assertEquals(save, GameSaveJson.decodeFromString(DuoSave.serializer(MemoryDuelState.serializer()), GameSaveJson.encodeToString(DuoSave.serializer(MemoryDuelState.serializer()), save)))
    }

    /** The computer remembers only what it has seen: on a fresh board it never finds a pair on purpose. */
    @Test fun computerNeverPeeks() {
        for (seed in 1..200) { val s = MemoryDuel.deal(30, false, false, seed, 36).copy(turn = 1); val a = MemoryDuel.botPick(s); val t = MemoryDuel.flip(s, a)
            val b = MemoryDuel.botPick(t); assertTrue(b != a && t.taken[b] < 0)
            // Its second pick may match only by luck: what it knows is the first card alone.
            assertTrue(t.known.all { it == a }) }
    }

    /** A plain person keeps about eight cards in mind and forgets some. Early levels are easy, later ones are still winnable, every board ends. */
    private fun play(level: Int, seed: Int, n: Int = MemoryDuel.count(level)): MemoryDuelState {
        var s = MemoryDuel.deal(level, false, false, seed, n); val rng = Random(seed * 5); val mine = ArrayList<Int>()
        fun see(i: Int) { if (rng.nextFloat() < .75f) { mine.remove(i); mine += i; if (mine.size > 8) mine.removeAt(0) } }
        var steps = 0
        while (!s.over && steps < 2000) {
            steps++
            if (s.miss) { s = MemoryDuel.settle(s); continue }
            val pick = if (s.turn == 1) MemoryDuel.botPick(s) else {
                val left = s.cards.indices.filter { s.taken[it] < 0 && it !in s.up }; val known = mine.filter { s.taken[it] < 0 }
                if (s.up.size == 1) known.firstOrNull { it != s.up[0] && s.cards[it] == s.cards[s.up[0]] } ?: left.filter { it !in known }.ifEmpty { left }.random(rng)
                else known.flatMap { x -> known.filter { y -> y > x && s.cards[x] == s.cards[y] }.map { x } }.firstOrNull() ?: left.filter { it !in known }.ifEmpty { left }.random(rng)
            }
            see(pick); s = MemoryDuel.flip(s, pick)
        }
        assertTrue(s.over, "a board never ended"); return s
    }

    @Test fun levelsAreFair() {
        for (level in listOf(1, 4, 8, 14)) {
            val n = 200; var wins = 0; var draws = 0
            for (seed in 1..n) { val s = play(level, seed); if (s.winner == 0) wins++ else if (s.winner == 2) draws++ }
            println("@ level $level (${MemoryDuel.count(level)} cards): a plain person wins $wins, draws $draws of $n")
            if (level == 1) assertTrue(wins > n * 55 / 100, "level 1 too hard")
            if (level == 14) assertTrue(wins in n * 8 / 100 until n * 55 / 100, "level 14 not right")
        }
    }

    @Test fun playOnScreen() {
        val g = game
        fun json(solo: MemoryDuelState, duo: MemoryDuelState = MemoryDuel.deal(1, true, true, 5, 20), two: Boolean = false) = GameSaveJson.encodeToString(DuoSave.serializer(MemoryDuelState.serializer()), DuoSave(solo, duo, two))
        SportScreen("memory", g, false, level = 1).use { v ->
            v.wait(500); v.shot("start"); v.tap(.2f, .35f); v.wait(400); v.shot("one"); v.tap(.5f, .5f); v.wait(300); v.shot("two"); v.wait(2600); v.shot("bot"); v.wait(3000); v.shot("later")
        }
        // A board half played, with pairs on both sides.
        var mid = MemoryDuel.deal(6, false, false, 9, 24); val rng = Random(3)
        repeat(30) { mid = if (mid.miss) MemoryDuel.settle(mid) else MemoryDuel.flip(mid, mid.cards.indices.filter { mid.taken[it] < 0 && it !in mid.up }.random(rng)) }
        if (mid.miss) mid = MemoryDuel.settle(mid)
        SportScreen("memory", g, true, level = 6, save = json(mid.copy(turn = 0))).use { v -> v.wait(500); v.shot("night"); v.tap(.5f, .5f); v.wait(500); v.shot("night2") }
        SportScreen("memory", g, false, save = json(MemoryDuel.deal(1, false, false, 2, 12), MemoryDuel.deal(1, true, true, 8, 36, 2).copy(turn = 1), true)).use { v -> v.wait(400); v.tap(.5f, .5f); v.wait(500); v.shot("two36") }
        SportScreen("memory", g, false, save = json(MemoryDuel.deal(1, false, false, 2, 12), MemoryDuel.deal(1, true, true, 4, 20, 1), true)).use { v -> v.wait(400); v.tap(.3f, .4f); v.wait(400); v.tap(.6f, .6f); v.wait(500); v.shot("two20") }
        SportScreen("memory", g, false, 1280, 800, 1f, level = 4).use { it.wait(500); it.tap(.6f, .5f); it.wait(600); it.shot("desk") }
        SportScreen("memory", g, true, 2340, 1080, 2.75f, level = 8).use { it.wait(500); it.tap(.6f, .5f); it.wait(600); it.shot("side") }
        SportScreen("memory", g, false, 720, 1280, 2.1f, endless = true).use { it.wait(900); it.shot("small") }
        for (i in 0..3) SportScreen("memory", g, i == 1, guide = true).use { v -> repeat(i) { v.tap(.6f, .74f); v.wait(500) }; v.wait(2000); v.shot("guide$i") }
    }
}
