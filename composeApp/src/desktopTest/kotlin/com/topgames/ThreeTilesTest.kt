package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.random.Random
import kotlin.test.*

class ThreeTilesTest {
    private val id = "three_tiles_zen_match"

    /** A plain player: finish a trio if one can be seen, build pairs that can be finished, otherwise take what opens the most. */
    private fun choose(s: ThreeTilesState, rng: Random): Int {
        val free = ThreeTiles.free(s.board); val held = s.rack.groupingBy { it.kind }.eachCount(); val open = free.groupingBy { it.kind }.eachCount()
        return free.maxBy { t -> val h = held[t.kind] ?: 0; val o = open[t.kind] ?: 0; (if (h == 2) 100 else if (h + o >= 3) 60 + h * 5 else if (h == 1) 25 else 0) + (ThreeTiles.free(s.board - t).size - free.size) * 4 + rng.nextInt(3) }.id
    }
    private fun play(level: Int, seed: Int, tools: Boolean): ThreeTilesState {
        val rng = Random(seed); var s = ThreeTiles.new(level, seed, false); var n = 0
        while (!ThreeTiles.won(s) && n++ < 600) {
            if (tools && s.rack.size >= 6 && s.magnets > 0) { s = ThreeTiles.magnet(s)!!.state; continue }
            if (ThreeTiles.full(s)) { if (tools && s.undos > 0) { s = ThreeTiles.undo(s); continue } else break }
            s = ThreeTiles.pick(s, choose(s, rng))!!.state
        }
        return s
    }

    @Test fun pilesAreSound() {
        for (level in (1..60) + listOf(100, 250)) for (seed in 1..3) {
            val s = ThreeTiles.new(level, seed, false)
            assertEquals(0, s.board.size % 3); assertTrue(s.board.groupBy { it.kind }.values.all { it.size % 3 == 0 }, "kinds at $level")
            assertTrue(s.wide <= 48 && s.high <= 70, "size of $level: ${s.wide} ${s.high}"); assertTrue(s.board.size >= 15)
            assertEquals(s.board.size, s.board.map { Triple(it.x, it.y, it.z) }.distinct().size, "two tiles in one place at $level")
        }
        println("tiles " + (1..40).joinToString { "${ThreeTiles.new(it, 1, false).board.size}/${ThreeTiles.new(it, 1, false).board.map { t -> t.kind }.distinct().size}" })
    }

    @Test fun thereIsARealChoice() {
        val start = ArrayList<Int>(); val way = ArrayList<Int>()
        for (level in 1..60) for (seed in 1..4) {
            var s = ThreeTiles.new(level, seed, false); val free = ThreeTiles.free(s.board); val kinds = free.map { it.kind }.distinct().size; start += kinds
            assertTrue(free.size >= 5, "level $level opens with ${free.size} free tiles"); assertTrue(kinds >= if (level <= 2) 2 else 3, "level $level opens with $kinds different pictures")
            val rng = Random(seed); while (s.board.size > 12 && !ThreeTiles.full(s)) { s = ThreeTiles.pick(s, choose(s, rng))!!.state; way += ThreeTiles.free(s.board).map { it.kind }.distinct().size }
        }
        println("different free pictures at the start ${start.groupingBy { it }.eachCount().toSortedMap()}, on the way ${way.groupingBy { it }.eachCount().toSortedMap()}"); assertTrue(start.count { it >= 4 } >= start.size * 8 / 10); assertTrue(way.count { it >= 3 } >= way.size * 8 / 10)
        println("level 18: " + ThreeTiles.new(18, 1, false).let { s -> "shape ${s.shape}, ${s.board.size} tiles, free ${ThreeTiles.free(s.board).map { it.kind }}" })
    }

    @Test fun everyPileCanBeCleared() {
        // Every deal comes with one order that clears it: play exactly that, without any help.
        for (level in (1..80) + listOf(120, 300)) for (seed in 1..3) {
            val (start, way) = ThreeTiles.dealt(level, seed, false); var s = start; var most = 0
            for (id in way) { s = assertNotNull(ThreeTiles.pick(s, id), "level $level seed $seed: tile $id").state; most = maxOf(most, s.rack.size) }
            assertTrue(ThreeTiles.won(s), "level $level seed $seed"); assertTrue(most <= 6, "level $level fills the rack to $most")
        }
    }

    @Test fun levelsCanBeWon() {
        for (level in listOf(1, 2, 3, 4, 6, 9, 12, 15, 20, 30, 50, 90)) {
            val bare = (1..20).count { ThreeTiles.won(play(level, it, false)) }; val helped = (1..20).count { ThreeTiles.won(play(level, it, true)) }
            println("level $level: $bare of 20 without help, $helped of 20 with the tools"); assertTrue(helped >= 14, "level $level")
            if (level <= 3) assertTrue(bare >= 16, "level $level bare")
        }
    }

    @Test fun undoMatchAndShuffle() {
        val s = ThreeTiles.new(6, 4, false); val a = ThreeTiles.pick(s, ThreeTiles.free(s.board).first().id)!!.state; val b = ThreeTiles.undo(a)
        assertEquals(s.board, b.board); assertTrue(b.rack.isEmpty()); assertEquals(4, b.undos)
        assertNull(ThreeTiles.pick(s, s.board.first { !ThreeTiles.isFree(s.board, it) }.id), "a covered tile stays")
        val m = assertNotNull(ThreeTiles.magnet(a)); assertEquals(3, m.popped.size); assertEquals(s.board.size - 3, m.state.board.size); assertEquals(0, m.state.rack.size)
        val sh = assertNotNull(ThreeTiles.shuffle(a)); assertEquals(a.board.map { it.kind }.sorted(), sh.board.map { it.kind }.sorted())
        var e = ThreeTiles.new(1, 3, true); repeat(12) { while (!ThreeTiles.won(e)) e = ThreeTiles.magnet(e.copy(magnets = 3))!!.state; e = ThreeTiles.next(e); assertTrue(e.board.isNotEmpty()) }
        assertEquals(s, GameSaveJson.decodeFromString(ThreeTilesState.serializer(), GameSaveJson.encodeToString(ThreeTilesState.serializer(), s)))
    }

    @Test fun openingPileIsVisibleBeforeFirstTouch() {
        // The first layout can change size while the entrance animation is in progress.
        // A settled spring once left the tiles almost transparent until the first tap.
        SportScreen("threeOpen", GameCatalog500.byId(id)!!, w = 360, h = 760, density = 1f).use { screen ->
            screen.wait(1800)
            screen.inspectFrame { frame ->
                var ink = 0
                // Exclude the header, tools and rack. Count coloured motifs and their shadows.
                for (y in 230 until 510 step 2) for (x in 54 until 306 step 2) {
                    val c = frame.getColor(x, y)
                    if (minOf((c ushr 16) and 255, (c ushr 8) and 255, c and 255) < 130) ink++
                }
                assertTrue(ink > 350, "The opening pile lacks contrast ($ink visible samples)")
            }
        }
    }

    @Test fun onScreen() {
        val g = GameCatalog500.byId(id)!!
        GameScreen("three", g, level = 1).use { s -> s.wait(300); s.shot("rain"); s.wait(1200); s.shot("start"); s.tap(.5f, .42f); s.shot("tap"); s.wait(500); s.shot("laid") }
        val near = run { var s = ThreeTiles.new(14, 5, false); val rng = Random(2); while (s.rack.groupBy { it.kind }.none { it.value.size == 2 } || s.rack.size < 4) s = ThreeTiles.pick(s, choose(s, rng).let { c -> if (s.rack.size < 4) ThreeTiles.free(s.board).random(rng).id else c })!!.state; s }
        for (dark in listOf(false, true)) GameScreen("three", g, dark, level = 14, save = GameSaveJson.encodeToString(ThreeTilesState.serializer(), near)).use { s ->
            s.wait(900); s.shot("mid"); s.tap(.375f, .93f); s.wait(160); s.shot("match"); s.wait(260); s.shot("pop"); s.wait(700); s.shot("after") }
        fun keep(s: ThreeTilesState) = GameSaveJson.encodeToString(ThreeTilesState.serializer(), s)
        fun last(endless: Boolean): ThreeTilesState { val (start, way) = ThreeTiles.dealt(5, 3, endless); var s = start; for (id in way.dropLast(1)) s = ThreeTiles.pick(s, id)!!.state; return s }
        GameScreen("three", g, false, level = 5, save = keep(last(false))).use { s -> s.wait(900); s.tap(.375f, .93f); s.wait(2600); s.shot("win") }
        GameScreen("three", g, false, endless = true, save = keep(last(true))).use { s -> s.wait(900); s.tap(.375f, .93f); s.wait(2800); s.shot("next") }
        val full = run { var s = ThreeTiles.new(14, 5, false); while (!ThreeTiles.full(s)) s = ThreeTiles.pick(s, ThreeTiles.free(s.board).minBy { t -> s.rack.count { it.kind == t.kind } }.id)!!.state; s }
        GameScreen("three", g, false, level = 14, save = keep(full)).use { s -> s.wait(2400); s.shot("full") }
        for (l in listOf(7, 9, 18, 33)) GameScreen("three$l", g, level = l).use { it.wait(1700); it.shot("start") }
        GameScreen("three", g, false, 1280, 800, 1f, endless = true).use { it.wait(1700); it.shot("desk") }
        GameScreen("three", g, true, 2340, 1080, 2.75f, level = 11).use { it.wait(1700); it.shot("side") }
        GameScreen("three", g, false, 720, 1280, 2.1f, level = 24).use { it.wait(1700); it.shot("small") }
        GameScreen("three", g, false, guide = true).use { s -> s.wait(1200); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .745f); s.wait(1900); s.shot("guide$i") } }
    }
}
