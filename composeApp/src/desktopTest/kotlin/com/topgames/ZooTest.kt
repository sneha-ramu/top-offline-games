package com.topgames

import androidx.compose.ui.unit.Density
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.*

class ZooTest {
    private val game get() = GameCatalog500.byId("penalty_kick")!!.copy(id = "kids_memory_zoo", title = "Memory Zoo", subtitle = "Find the animal pairs")

    /** A forgetful bot: remembers only some of what it saw, so it misses pairs now and then like a child. */
    private fun play(start: ZooState, memory: Int): ZooState {
        var s = start; val seen = HashMap<Int, Int>(); val r = kotlin.random.Random(memory); var guard = 0
        while (!Zoo.won(s) && guard++ < 2000) {
            val hidden = s.cards.indices.filter { !s.matched[it] }
            val a = hidden[r.nextInt(hidden.size)]; s = Zoo.flip(s, a).first; if (r.nextInt(10) < memory) seen[a] = s.cards[a]
            if (s.open.isEmpty()) continue
            val known = seen.entries.firstOrNull { it.key != a && it.value == s.cards[a] && !s.matched[it.key] }?.key
            val b = known ?: hidden.filter { it != a }.let { it[r.nextInt(it.size)] }
            s = Zoo.flip(s, b).first; if (r.nextInt(10) < memory) seen[b] = s.cards[b]
        }
        return s
    }

    @Test fun everyGameCanBeFinished() {
        for (level in 1..15) { val s0 = Zoo.new(level, false, level); assertTrue(s0.isUsable); assertEquals(Zoo.cardsFor(level), s0.cards.size)
            val s = play(s0, 6); assertTrue(Zoo.won(s), "level $level"); assertEquals(s.cards.size / 2, Zoo.pairs(s)); assertNull(Zoo.hint(s)) }
        assertEquals(4, Zoo.cardsFor(1)); assertEquals(20, Zoo.cardsFor(11))
    }

    @Test fun turningRules() {
        var s = Zoo.new(4, false, 3); val a = 0; val twin = s.cards.indices.first { it != a && s.cards[it] == s.cards[a] }; val other = s.cards.indices.first { s.cards[it] != s.cards[a] }
        var r = Zoo.flip(s, a); assertEquals(ZooTurn.First, r.second); s = r.first
        assertEquals(ZooTurn.Nothing, Zoo.flip(s, a).second, "the same card twice does nothing")
        r = Zoo.flip(s, other); assertEquals(ZooTurn.Miss, r.second); s = r.first; assertEquals(2, s.open.size)
        // The next tap turns the two back and starts again with the new card.
        r = Zoo.flip(s, a); assertEquals(ZooTurn.First, r.second); s = r.first; assertEquals(listOf(a), s.open)
        r = Zoo.flip(s, twin); assertEquals(ZooTurn.Pair, r.second); s = r.first; assertTrue(s.matched[a] && s.matched[twin]); assertTrue(s.open.isEmpty())
        assertEquals(ZooTurn.Nothing, Zoo.flip(s, twin).second)
        val h = Zoo.hint(Zoo.flip(s, other).first)!!; assertEquals(other, h.first); assertEquals(s.cards[other], s.cards[h.second])
    }

    @Test fun twoPlayersTakeTurns() {
        var s = Zoo.new(4, false, 3, players = 2); assertEquals(0, s.turn)
        val a = 0; val twin = s.cards.indices.first { it != a && s.cards[it] == s.cards[a] }; val other = s.cards.indices.first { s.cards[it] != s.cards[a] }
        s = Zoo.flip(Zoo.flip(s, a).first, twin).first; assertEquals(listOf(1, 0), s.found); assertEquals(0, s.turn, "a pair earns another go")
        s = Zoo.flip(Zoo.flip(s, other).first, s.cards.indices.first { !s.matched[it] && it != other && s.cards[it] != s.cards[other] }).first
        s = Zoo.settle(s); assertEquals(1, s.turn, "a miss passes the turn")
        while (!Zoo.won(s)) { val (x, y) = Zoo.hint(s)!!; s = Zoo.flip(Zoo.flip(s, x).first, y).first }
        assertEquals(s.cards.size / 2, s.found.sum()); assertEquals(1, Zoo.winner(s)); assertEquals(-1, Zoo.winner(Zoo.new(1)))
        assertEquals(2, Zoo.next(s, 4).players)
    }

    @Test fun gridsKeepCardsBig() {
        for (n in listOf(4, 6, 8, 10, 12, 16, 20)) for (aspect in listOf(.8f, 1.7f)) { val (c, r) = Zoo.grid(n, aspect); assertEquals(n, c * r); assertTrue(c in 2..10 && r in 1..10, "$n at $aspect: $c x $r") }
        assertEquals(4 to 5, Zoo.grid(20, .8f)); assertEquals(5 to 4, Zoo.grid(20, 1.7f))
    }

    @Test fun endlessAndSaving() {
        for (pace in 0..2) { var s = Zoo.new(1, true, 5, pace); repeat(4) { k -> assertTrue(s.cards.size in when (pace) { 0 -> 4..8; 1 -> 10..12; else -> 16..20 }); s = Zoo.next(play(s, 9), 60 + k); assertEquals(k + 1, s.done) } }
        var s = Zoo.new(6, false, 2); s = Zoo.flip(s, 0).first
        assertEquals(s, GameSaveJson.decodeFromString(ZooState.serializer(), GameSaveJson.encodeToString(ZooState.serializer(), s)))
    }

    @Test fun playOnScreen() {
        val g = game
        fun at(level: Int, pairs: Int, endless: Boolean = false, pace: Int = 1, open: Boolean = false): String {
            var s = Zoo.new(level, endless, 6, pace); repeat(pairs) { val (a, b) = Zoo.hint(s)!!; s = Zoo.flip(Zoo.flip(s, a).first, b).first }
            if (open) s = Zoo.flip(s, s.cards.indices.first { !s.matched[it] }).first
            return GameSaveJson.encodeToString(ZooState.serializer(), s)
        }
        GameScreen("zoo", g, false).use { s -> s.wait(1200); s.shot("start"); s.tap(.3f, .35f); s.wait(500); s.shot("flip") }
        GameScreen("zoo7", g, false, level = 7, save = at(7, 3, open = true)).use { s -> s.wait(600); s.shot("mid") }
        GameScreen("zoo9", g, true, level = 9, save = at(9, 5)).use { s -> s.wait(600); s.shot("dark") }
        GameScreen("zoo11", g, false, level = 11, save = at(11, 6)).use { s -> s.wait(600); s.shot("twenty"); s.tap(.38f, .94f); s.wait(600); s.shot("hint") }
        val duo = Zoo.new(8, false, 6, players = 2).let { var z = it; repeat(2) { val (x, y) = Zoo.hint(z)!!; z = Zoo.flip(Zoo.flip(z, x).first, y).first }; z.copy(turn = 1, found = listOf(2, 0)) }
        GameScreen("zoo2p", g, false, level = 8, save = GameSaveJson.encodeToString(ZooState.serializer(), duo)).use { s -> s.wait(600); s.shot("twoplayers") }
        GameScreen("zoo", g, false, endless = true, save = at(1, 1, true, 0)).use { s -> s.wait(600); s.shot("endless") }
        GameScreen("zoo", g, false, 1280, 800, 1f, level = 8, save = at(8, 2)).use { s -> s.wait(600); s.shot("desk") }
        GameScreen("zoo", g, true, 2340, 1080, 2.75f, level = 10, save = at(10, 4)).use { s -> s.wait(600); s.shot("side") }
        GameScreen("zoo", g, false, 720, 1280, 2.1f, level = 5, save = at(5, 1)).use { s -> s.wait(600); s.shot("small") }
        GameScreen("zoo", g, false, guide = true).use { s -> s.wait(1500); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .74f); s.wait(1700); s.shot("guide$i") } }
        val dir = System.getenv("SHOTS") ?: return
        val scene = androidx.compose.ui.ImageComposeScene(1200, 290, Density(1f)) { com.topgames.ui.CoverSheet(listOf(g)) }
        repeat(4) { scene.render(it * 100_000_000L) }; File(dir, "zoo_cover.png").writeBytes(scene.render(500_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes); scene.close()
    }
}
