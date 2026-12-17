package com.topgames

import com.topgames.core.GameCatalog500
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*

class SecretRanksTest {
    private fun empty() = MutableList(100) { 0 }
    @Test fun armiesAreWhole() {
        for (seed in 1..50) { val s = SecretRanks.new(1, seed); for (side in 0..1) { val a = SecretRanks.armyOf(s.start, side); for (k in 1..12) assertEquals(SecretRank.Count[k], a.count { it == k }, "rank $k"); assertTrue(a.indexOf(SecretRank.BANNER) >= 30, "the banner stays at the back") }
            assertTrue((0 until 100).filter { SecretField.lake(it) }.all { s.start[it] == 0 }); assertEquals(80, s.start.count { it != 0 }) }
    }
    @Test fun fights() {
        assertEquals(1, SecretRank.fight(8, 4)); assertEquals(-1, SecretRank.fight(4, 8)); assertEquals(0, SecretRank.fight(5, 5))
        assertEquals(1, SecretRank.fight(SecretRank.SHADOW, SecretRank.DRAGON)); assertEquals(-1, SecretRank.fight(SecretRank.DRAGON - 1, SecretRank.DRAGON)); assertEquals(-1, SecretRank.fight(SecretRank.DRAGON, SecretRank.TRAP)); assertEquals(1, SecretRank.fight(SecretRank.DIGGER, SecretRank.TRAP)); assertEquals(1, SecretRank.fight(SecretRank.SHADOW, SecretRank.BANNER))
        // The dragon attacking the shadow wins.
        assertEquals(1, SecretRank.fight(SecretRank.DRAGON, SecretRank.SHADOW))
    }
    @Test fun movesFollowTheRules() {
        val f0 = empty(); f0[95] = 12; f0[5] = 16 + 12; f0[64] = 2; f0[62] = 8; f0[40] = 16 + 4; f0[50] = 3; f0[99] = 11
        val f = SecretField(f0); val m = f.legal(0).map { it % 100 to it / 100 }.toSet()
        // The runner goes far in straight lines, not into lakes; the knight steps once; traps and banners stay.
        assertTrue((64 to 4) in m && (64 to 69) in m && (64 to 63) in m && (64 to 62) !in m && (64 to 61) !in m)
        assertTrue((62 to 52) !in m, "lakes are water"); assertTrue((62 to 61) in m && (62 to 72) in m && (62 to 63) in m); assertTrue(m.none { it.first == 95 || it.first == 99 })
        assertTrue((50 to 40) in m, "attacks are moves")
        // Attack, reveal, fall.
        val step = f.make(50 + 100 * 40); assertEquals(-1, step.result); assertEquals(16 + 4, f.sq[40]); assertTrue(f.shown[40]); assertEquals(0, f.sq[50]); assertEquals(1, f.fallen[0][3])
    }
    @Test fun twoSquareRule() {
        val f0 = empty(); f0[95] = 12; f0[5] = 16 + 12; f0[80] = 6; f0[0] = 16 + 6
        val f = SecretField(f0); for (m in listOf(80 + 100 * 70, 0 + 100 * 10, 70 + 100 * 80, 10 + 100 * 0, 80 + 100 * 70, 0 + 100 * 10)) { assertTrue(m in f.legal()); f.make(m) }
        assertTrue((70 + 100 * 80) !in f.legal(), "the fourth time back is not allowed"); assertTrue((70 + 100 * 60) in f.legal())
    }
    @Test fun theComputerNeverPeeks() {
        // Two fields alike but for hidden ranks the computer has never seen: it must play the same.
        for (seed in 1..20) {
            val s = SecretRanks.new(2, seed).copy(sun = false, ready = true); var a = s; repeat(12) { a = SecretRanks.play(a, SecretRanks.think(a, 12)) }
            val f = SecretRanks.field(a); val start = a.start.toMutableList()
            // Swap two hidden, never-moved Sun pieces that are not traps or the banner for each other in the start.
            val hidden = (60 until 100).filter { f.owner(it) == 0 && !f.shown[it] && !f.moved[it] && a.start[it] == f.sq[it] && SecretRank.moves(f.rank(it)) }
            val x = hidden.first(); val y = hidden.firstOrNull { f.rank(it) != f.rank(x) } ?: continue
            start[x] = a.start[y]; start[y] = a.start[x]; val b = a.copy(start = start)
            if (a.moves.size % 2 == 1) assertEquals(SecretRanks.think(a, 20), SecretRanks.think(b, 20), "seed $seed")
        }
    }
    private fun game(seed: Int, sun: (SecretState) -> Int, moon: (SecretState) -> Int): SecretEnd {
        var s = SecretRanks.new(1, seed).copy(ready = true)
        while (true) { val f = SecretRanks.field(s); f.ended()?.let { return it }; val m = if (f.side == 0) sun(s) else moon(s); assertTrue(m in f.legal()); s = SecretRanks.play(s, m) }
    }
    @Test fun levelsRiseGently() {
        val n = 20
        for ((low, high) in listOf(1 to 5, 5 to 12, 12 to 22)) {
            var pts = 0; var plies = 0
            for (i in 1..n) { val r = if (i % 2 == 0) game(i, { SecretRanks.think(it, high) }, { SecretRanks.think(it, low) }) else game(i, { SecretRanks.think(it, low) }, { SecretRanks.think(it, high) }); val highWon = if (i % 2 == 0) r == SecretEnd.SUN else r == SecretEnd.MOON; pts += if (r == SecretEnd.DRAW) 1 else if (highWon) 2 else 0 }
            println("level $high takes $pts of ${2 * n} points from level $low"); assertTrue(pts >= n + 2, "level $high beats level $low")
        }
        val t = System.nanoTime(); repeat(20) { SecretRanks.think(SecretRanks.new(20, it).copy(ready = true), 20) }; println("a move takes ${(System.nanoTime() - t) / 20_000_000} ms")
    }
    @Test fun undoAndSave() {
        var s = SecretRanks.new(1, 3).copy(ready = true); repeat(5) { s = SecretRanks.play(s, SecretRanks.think(s, 4)) }; assertEquals(4, SecretRanks.undo(s).moves.size)
        assertEquals(s, GameSaveJson.decodeFromString(SecretState.serializer(), GameSaveJson.encodeToString(SecretState.serializer(), s)))
        val sw = SecretRanks.swap(s, 60, 99); assertEquals(s.start[60], sw.start[99])
    }
}

class SecretRanksScreenTest {
    private val g = GameCatalog500.byId("chess_bot")!!.copy(id = "secret_ranks", title = "Secret Ranks", subtitle = "Hidden armies, one banner to take")
    private fun json(s: SecretState) = GameSaveJson.encodeToString(SecretState.serializer(), s)
    private fun GameScreen.hit(s: Int, turned: Boolean = false) { val r = duelBoard("Secret Ranks field"); val sp = com.topgames.ui.games.SecretSpace(r.width, turned); val p = sp.mid(s); duelTap(androidx.compose.ui.geometry.Offset(r.left + p.x, r.top + p.y)) }
    private val middle by lazy { (1..60).fold(SecretRanks.new(3, 5).copy(ready = true)) { x, i -> SecretRanks.play(x, SecretRanks.think(x, if (i % 2 == 0) 8 else 14)) } }

    @Test fun setup() = GameScreen("secret", g, level = 1).use { s -> s.wait(900); s.shot("setup"); s.hit(60); s.wait(200); s.hit(95); s.wait(300); s.shot("swapped"); s.duelTapText("Ready"); s.wait(800); s.shot("ready") }
    @Test fun middle() { for (dark in listOf(false, true)) GameScreen("secret", g, dark, level = 3, save = json(middle)).use { s -> s.wait(600); s.shot("middle") } }
    @Test fun fight() {
        val f = SecretRanks.field(middle); val m = f.legal().firstOrNull { f.owner(it / 100) == 1 } ?: f.legal().first()
        GameScreen("secret", g, level = 3, save = json(middle)).use { s -> s.wait(600); s.hit(m % 100); s.wait(200); s.shot("chosen"); s.hit(m / 100); s.wait(450); s.shot("clash"); s.wait(700); s.shot("clash2"); repeat(40) { s.wait(64); Thread.sleep(8) }; s.shot("after") }
    }
    @Test fun friends() = GameScreen("secret", g).use { s -> s.duelTapText("2 players"); s.wait(1200); s.shot("friends_cover"); s.duelTapText("Ready"); s.wait(600); s.shot("friends_sun") }
    @Test fun sizes() {
        val save = json(middle); GameScreen("secret", g, false, 1280, 800, 1f, level = 3, save = save).use { it.wait(600); it.shot("desk") }
        GameScreen("secret", g, true, 2340, 1080, 2.75f, level = 3, save = save).use { it.wait(600); it.shot("side") }; GameScreen("secret", g, false, 720, 1280, 2.1f, level = 3, save = save).use { it.wait(600); it.shot("small") }
    }
    @Test fun guide() = GameScreen("secret", g, guide = true).use { s -> s.wait(1600); s.shot("guide1"); for (i in 2..4) { s.tap(.63f, .741f); s.wait(2400); s.shot("guide$i") } }
    @Test fun cover() = eastCovers("secret", g)
}
