package com.topgames

import com.topgames.core.GameCatalog500
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.random.Random
import kotlin.test.*

class MahjongTest {
    @Test fun layoutsAreSound() {
        for ((i, l) in MahjongTiles.Layouts.withIndex()) {
            val sp = l.second; assertEquals(0, sp.size % 2, "${l.first} has pairs"); assertTrue(sp.size <= 144)
            assertEquals(sp.size, sp.map { Triple(it.x, it.y, it.z) }.toSet().size, "${l.first}: no place twice")
            // Tiles on one layer never overlap; every raised tile stands on something.
            for (a in sp) for (b in sp) if (a !== b && a.z == b.z) assertFalse(kotlin.math.abs(a.x - b.x) < 2 && kotlin.math.abs(a.y - b.y) < 2, "${l.first}: overlap at ${a.x},${a.y},${a.z}")
            for (a in sp) if (a.z > 0) assertTrue(sp.any { it.z == a.z - 1 && kotlin.math.abs(it.x - a.x) < 2 && kotlin.math.abs(it.y - a.y) < 2 }, "${l.first}: floating tile")
            println("${l.first}: ${sp.size} tiles"); assertTrue(MahjongTiles.free(i, BooleanArray(sp.size) { true }).count { it } >= 2)
        }
    }
    private fun clear(s0: MahjongState, rng: Random): Boolean { var s = s0; while (!MahjongTiles.cleared(s)) { val p = MahjongTiles.pairs(s); if (p.isEmpty()) return false; val (a, b) = p[rng.nextInt(p.size)]; s = MahjongTiles.take(s, a, b) }; return true }
    @Test fun everyDealCanBeCleared() {
        for (level in listOf(1, 3, 5, 8, 12, 15, 16, 20)) for (seed in 1..6) {
            val s = MahjongTiles.new(level, seed); val k = MahjongTiles.kinds(s)
            for (g in k.groupBy { MahjongTiles.group(it) }.values) assertEquals(0, g.size % 2)
            // Following the hint all the way clears it.
            var t = s; var n = 0; while (!MahjongTiles.cleared(t)) { val h = MahjongTiles.hint(t); assertNotNull(h, "level $level seed $seed stuck after $n"); t = MahjongTiles.take(t, h.first, h.second); n++ }
        }
    }
    @Test fun shufflingKeepsItClearable() {
        var stuckSeen = 0
        for (seed in 1..30) {
            var s = MahjongTiles.new(16, seed); val rng = Random(seed)
            while (!MahjongTiles.cleared(s)) { val p = MahjongTiles.pairs(s); if (p.isEmpty()) { stuckSeen++; val before = MahjongTiles.left(s); s = MahjongTiles.shuffle(s); assertEquals(before, MahjongTiles.left(s)); assertTrue(MahjongTiles.pairs(s).isNotEmpty(), "a shuffle always gives a pair"); continue }; val (a, b) = p[rng.nextInt(p.size)]; s = MahjongTiles.take(s, a, b) }
        }
        println("random play got stuck $stuckSeen times in 30 heaps and always went on")
        // Undo after a shuffle brings back the old deal.
        val s = MahjongTiles.new(16, 3); val sh = MahjongTiles.shuffle(s); assertEquals(s.deals, MahjongTiles.undo(sh).deals)
    }
    @Test fun rules() {
        val s = MahjongTiles.new(1, 2); val f = MahjongTiles.free(s.layout, MahjongTiles.on(s)); val sp = MahjongTiles.spots(s.layout)
        for (i in sp.indices) { val a = sp[i]; val covered = sp.any { it.z == a.z + 1 && kotlin.math.abs(it.x - a.x) < 2 && kotlin.math.abs(it.y - a.y) < 2 }; if (covered) assertFalse(f[i]) }
        assertTrue(MahjongTiles.alike(34, 37)); assertTrue(MahjongTiles.alike(38, 41)); assertFalse(MahjongTiles.alike(34, 38)); assertFalse(MahjongTiles.alike(3, 4))
        val race = MahjongTiles.new(1, 2, friend = true); val p = MahjongTiles.pairs(race).first(); val t = MahjongTiles.take(race, p.first, p.second); assertEquals(listOf(1, 0), t.points); assertEquals(1, t.turn)
        assertEquals(t, GameSaveJson.decodeFromString(MahjongState.serializer(), GameSaveJson.encodeToString(MahjongState.serializer(), t)))
    }
}

class MahjongScreenTest {
    private val g = GameCatalog500.byId("chess_bot")!!.copy(id = "mahjong_solitaire", title = "Mahjong Tiles", subtitle = "Calm tile matching in the tea house")
    private fun json(s: MahjongState) = GameSaveJson.encodeToString(MahjongState.serializer(), s)
    private val turtle by lazy { var s = MahjongTiles.new(15, 4); repeat(20) { val h = MahjongTiles.hint(s)!!; s = MahjongTiles.take(s, h.first, h.second) }; s }

    @Test fun start() = GameScreen("mahjong", g, level = 1).use { s -> s.wait(500); s.shot("enter"); s.wait(1200); s.shot("start") }
    @Test fun middle() { for (dark in listOf(false, true)) GameScreen("mahjong", g, dark, level = 15, save = json(turtle)).use { s -> s.wait(700); s.shot("turtle") } }
    @Test fun levels() { for (lv in listOf(3, 5, 8, 11)) GameScreen("mahjong", g, level = lv).use { s -> s.wait(1600); s.shot("level$lv") } }
    @Test fun stuck() { var s = MahjongTiles.new(1, 9); val rng = Random(2); while (MahjongTiles.pairs(s).isNotEmpty() && MahjongTiles.left(s) > 2) { val p = MahjongTiles.pairs(s); val (a, b) = p[rng.nextInt(p.size)]; s = MahjongTiles.take(s, a, b) }; GameScreen("mahjong", g, level = 1, save = json(s)).use { it.wait(700); it.shot("stuck") } }
    @Test fun sizes() {
        val save = json(turtle); GameScreen("mahjong", g, false, 1280, 800, 1f, level = 15, save = save).use { it.wait(600); it.shot("desk") }
        GameScreen("mahjong", g, true, 2340, 1080, 2.75f, level = 15, save = save).use { it.wait(600); it.shot("side") }; GameScreen("mahjong", g, false, 720, 1280, 2.1f, level = 15, save = save).use { it.wait(600); it.shot("small") }
    }
    @Test fun guide() = GameScreen("mahjong", g, guide = true).use { s -> s.wait(1600); s.shot("guide1"); for (i in 2..4) { s.tap(.63f, .741f); s.wait(2400); s.shot("guide$i") } }
    @Test fun cover() = eastCovers("mahjong", g)
}
