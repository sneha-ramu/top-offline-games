package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.core.games.Bastion.ARROW
import com.topgames.core.games.Bastion.CANNON
import com.topgames.ui.GameSaveJson
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import com.topgames.ui.games.drawBastionFoe
import com.topgames.ui.games.drawBastionTower
import kotlin.test.*

class BastionTest {
    /** A simple player: one decision a second. Builds the next tower of a fixed rotation on the free place that sees most road, else upgrades the cheapest. Uses the hero where most creatures are. */
    internal fun play(s: BastionState, most: Float, until: (BastionState) -> Boolean): Float? {
        val m = Bastion.map(s); val dt = 1f / 30f; var think = 0f; var turn = 0; val order = listOf(ARROW, CANNON, ARROW, Bastion.FROST, Bastion.BOLT, Bastion.MORTAR, ARROW, CANNON)
        fun sees(pad: Int, kind: Int): Int { val p = m.pads[pad]; val r = Bastion.range(kind, 1); var n = 0; var d = 0f; while (d < m.long) { val q = m.at(d); val dx = q.first - p.first; val dy = q.second - p.second; if (dx * dx + dy * dy < r * r && (kind != Bastion.MORTAR || dx * dx + dy * dy > 1f)) n++; d += .25f }; return n }
        Bastion.call(s)
        while (!until(s)) { if (s.time > most || s.lost) return null; Bastion.step(s, dt); s.events.clear(); think -= dt; if (think > 0f) continue; think = 1f
            if (Bastion.heroReady(s) && s.foes.size >= 3) { val f = s.foes.maxByOrNull { a -> s.foes.count { b -> kotlin.math.abs(a.d - b.d) < 1.2f } }!!; val p = Bastion.place(s, f); Bastion.strike(s, p.first, p.second) }
            val own = Bastion.owned(s); val want = order.filter { it in own }[turn % order.count { it in own }]
            val free = m.pads.indices.filter { Bastion.towerAt(s, it) == null }
            if (free.isNotEmpty()) { if (s.gold >= Bastion.cost(want)) { val pad = free.maxByOrNull { sees(it, want) }!!; if (Bastion.build(s, pad, want)) turn++ } }
            else s.towers.filter { it.level < 3 }.minByOrNull { Bastion.upCost(it) }?.let { if (s.gold >= Bastion.upCost(it)) Bastion.upgrade(s, it.pad) }
        }
        return s.time
    }

    @Test fun mapsAreSound() {
        for ((i, m) in Bastion.Maps.withIndex()) { assertEquals(7, m.w, "map $i"); assertEquals(11, m.h); assertTrue(m.rows.all { it.length == 7 }, "map $i rows")
            val roadCells = m.rows.sumOf { r -> r.count { it == '#' || it == 'S' || it == 'G' } }; assertEquals(roadCells + 2, m.road.size, "map $i: the road goes through every road cell once")
            assertEquals(10.5f, m.gate.second, "map $i ends at the bottom"); assertTrue(m.pads.size >= 8, "map $i has room to build")
            for (p in m.pads) assertTrue((0 until m.road.size).any { val q = m.road[it]; kotlin.math.abs(q.first - p.first) <= 1.01f && kotlin.math.abs(q.second - p.second) <= 1.01f }, "map $i: every place is beside the road") }
    }
    @Test fun everyLevelCanBeWon() { val sb = StringBuilder(); var lost = 0
        for (n in 1..40) for (seed in 1..3) { val s = Bastion.new(n, seed * 37, false); val t = play(s, 1500f) { Bastion.won(it) }; if (t == null) { lost++; assertTrue(n > 6, "level $n seed $seed is too hard (wave ${s.wave}/${s.waves})") }; if (seed == 1) sb.append(" $n:${s.time.toInt()}s/${s.hearts}h") }
        println("bastion: seconds/hearts$sb; lost $lost of 120"); assertTrue(lost <= 12) }
    @Test fun endlessGrows() { val w = (1..5).map { k -> val s = Bastion.new(1, k * 19, true); play(s, 5000f) { it.wave >= 60 }; s.wave }; println("bastion endless waves $w"); assertTrue(w.min() >= 10) }
    @Test fun rules() { val s = Bastion.new(4, 3, false); val gold = s.gold; assertTrue(Bastion.build(s, 0, ARROW)); assertFalse(Bastion.build(s, 0, CANNON), "taken"); assertEquals(gold - Bastion.cost(ARROW), s.gold)
        assertTrue(Bastion.upgrade(s, 0)); assertEquals(2, Bastion.towerAt(s, 0)!!.level); val t = Bastion.towerAt(s, 0)!!; val back = Bastion.refund(t); val before = s.gold; assertTrue(Bastion.sell(s, 0)); assertEquals(before + back, s.gold)
        assertFalse(Bastion.build(Bastion.new(1, 1, false), 0, Bastion.MORTAR), "not open yet")
        val q = Bastion.new(6, 9, false); Bastion.call(q); repeat(60 * 40) { Bastion.step(q, 1f / 60) }; assertTrue(q.hearts < Bastion.HEARTS, "with no towers they reach the gate"); assertFalse(q.foes.any { it.d > Bastion.map(q).long })
        val b = GameSaveJson.decodeFromString(BastionState.serializer(), GameSaveJson.encodeToString(BastionState.serializer(), q)); assertEquals(q, b) }

    @Test fun artSheet() = sheet("bastion_art", 2000, 1500) { drawRect(Color(0xFF8CCB5E)); for (k in 0..4) for (l in 1..3) drawBastionTower(Offset(200f + k * 390f, 160f + l * 260f), 230f, k, l, 30f * l, if (l == 2) .05f else 9f, l * .4f)
        for (k in 0..6) { drawBastionFoe(Offset(150f + k * 280f, 1180f), if (k == 6) 260f else 170f, k, .1f, false); drawBastionFoe(Offset(150f + k * 280f, 1450f), if (k == 6) 260f else 170f, k, .6f, true) } }
    @Test fun playOnScreen() {
        val g = GameCatalog500.byId("bastion_tower_defense")!!; fun at(level: Int, endless: Boolean, t: Float, seed: Int = 37, more: (BastionState) -> Unit = {}): String { val s = Bastion.new(level, seed, endless); play(s, t + 1f) { it.time >= t }; more(s); return GameSaveJson.encodeToString(BastionState.serializer(), s) }
        GameScreen("bastion", g, false).use { s -> s.wait(700); s.shot("start"); for (y in listOf(.3f, .4f, .5f)) for (x in listOf(.2f, .5f, .8f)) { s.tap(x, y); s.wait(150) }; s.shot("menu") }
        for ((n, t) in listOf(1 to 50f, 4 to 120f, 9 to 200f, 15 to 260f, 26 to 300f)) GameScreen("bastion", g, n == 9, level = n, save = at(n, false, t)).use { s -> s.wait(900); s.shot("level$n"); s.wait(700); s.shot("level${n}b") }
        GameScreen("bastion", g, false, level = 5, save = at(5, false, 230f)).use { s -> s.wait(500); s.shot("boss") }
        GameScreen("bastion", g, false, endless = true, save = at(1, true, 500f)).use { s -> s.wait(900); s.shot("endless") }
        GameScreen("bastion", g, false, 1280, 800, 1f, level = 9, save = at(9, false, 200f)).use { it.wait(900); it.shot("desk") }
        GameScreen("bastion", g, true, 2340, 1080, 2.75f, level = 9, save = at(9, false, 200f)).use { it.wait(900); it.shot("side") }
        GameScreen("bastion", g, false, 720, 1280, 2.1f, level = 9, save = at(9, false, 200f)).use { it.wait(900); it.shot("small") }
        GameScreen("bastion", g, false, guide = true).use { for (p in 1..4) { it.wait(1900); it.shot("guide$p"); it.tap(.65f, .741f); it.wait(500) } }
    }
}
