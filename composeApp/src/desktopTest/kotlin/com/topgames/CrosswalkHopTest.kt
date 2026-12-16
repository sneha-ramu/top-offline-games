package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import com.topgames.ui.games.drawHopIcon
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.test.*

class CrosswalkHopTest {
    /** An ordinary player: looks every quarter of a second, hops when the next square will be free for a moment, steps aside when a tree is in the way. */
    private fun play(s: HopState, most: Float, until: (HopState) -> Boolean): Float? {
        var think = 0f; val dt = 1f / 60f; var stuck = 0
        while (!until(s)) { if (s.time > most || s.over) return null; CrosswalkHop.step(s, dt); s.events.clear(); think -= dt; if (s.hop < 1f || s.down > 0f || think > 0f) continue
            val l = CrosswalkHop.lane(s, s.row); val up = CrosswalkHop.lane(s, s.row + 1); val c = s.x.roundToInt()
            // Off the log in good time, otherwise straight on if it is free, otherwise towards the nearest way through.
            fun ok(x: Float): Boolean = x.roundToInt() in 0..8 && when (up.kind) { CrosswalkHop.RIVER -> { val k = CrosswalkHop.log(up, x, s.time + CrosswalkHop.HOP); k >= 0 && CrosswalkHop.place(up, k, s.time).let { a -> if (up.dir > 0) a < 5.5f else a + up.long[k] > 3.5f } }; CrosswalkHop.GRASS, CrosswalkHop.PADS -> CrosswalkHop.calm(s, s.row + 1, x, 0f, 0f); else -> CrosswalkHop.calm(s, s.row + 1, x.roundToInt().toFloat(), 0f, .50f) }
            val still = l.kind == CrosswalkHop.GRASS || l.kind == CrosswalkHop.PADS
            if (ok(if (l.kind == CrosswalkHop.RIVER && up.kind == CrosswalkHop.RIVER) s.x else c.toFloat())) { CrosswalkHop.press(s, CrosswalkHop.UP); think = .22f; stuck = 0; continue }
            if (still && up.kind in listOf(CrosswalkHop.GRASS, CrosswalkHop.PADS)) { val t = (0..8).filter { !up.solid[it] }.sortedBy { abs(it - c) }.firstOrNull { x -> (minOf(x, c)..maxOf(x, c)).all { !l.solid[it] } }; if (t == null) { CrosswalkHop.press(s, CrosswalkHop.DOWN) } else CrosswalkHop.press(s, if (t > c) CrosswalkHop.RIGHT else CrosswalkHop.LEFT); think = .22f; continue }
            // On a road or a log under a tree: step along towards the nearest free square above, when that step is safe.
            if (!still && up.kind == CrosswalkHop.GRASS) { val t = (0..8).filter { !up.solid[it] }.minByOrNull { abs(it - s.x) }; if (t != null && abs(t - s.x) >= .5f) { val w = if (t > s.x) CrosswalkHop.RIGHT else CrosswalkHop.LEFT; val x = s.x + if (w == CrosswalkHop.LEFT) -1 else 1
                if (if (l.kind == CrosswalkHop.RIVER) CrosswalkHop.log(l, x, s.time + CrosswalkHop.HOP) >= 0 && x in -.3f..8.3f else x in 0f..8f && CrosswalkHop.calm(s, s.row, x, 0f, .5f)) { CrosswalkHop.press(s, w); think = .2f; continue } } }
            if (!still) { val risky = l.kind != CrosswalkHop.RIVER && !CrosswalkHop.calm(s, s.row, s.x, 0f, .45f) || l.kind == CrosswalkHop.RIVER && (if (l.dir > 0) s.x > 7.2f else s.x < .8f)
                if (risky) for (w in listOf(CrosswalkHop.LEFT, CrosswalkHop.RIGHT)) { val x = s.x + if (w == CrosswalkHop.LEFT) -1 else 1; if (if (l.kind == CrosswalkHop.RIVER) CrosswalkHop.log(l, x, s.time) >= 0 && x in -.3f..8.3f else x in 0f..8f && CrosswalkHop.calm(s, s.row, x, .1f, .5f)) { CrosswalkHop.press(s, w); think = .2f; break } } }
        }
        return s.time
    }
    @Test fun everyLevelCanBeCrossed() { val bumps = ArrayList<Int>(); val sb = StringBuilder(); for (n in 1..30) for (seed in 1..6) { val s = CrosswalkHop.new(n, seed * 977, false); val t = assertNotNull(play(s, 600f) { it.row >= it.goal }, "level $n seed $seed stuck in row ${s.row} of ${s.goal} at ${s.x}, lane ${CrosswalkHop.lane(s, s.row + 1).kind}"); bumps += s.bumps; if (seed == 1) sb.append(" $n:${t.toInt()}s/${s.bumps}") }
        println("hop: seconds and bumps per level$sb; levels without any bump ${bumps.count { it == 0 }} of ${bumps.size}"); assertTrue(bumps.take(36).average() < 1.5) }
    @Test fun endlessGoesFar() { val far = (1..12).map { seed -> val s = CrosswalkHop.new(1, seed * 31, true); play(s, 900f) { it.best >= 400 }; s.best }; println("hop endless rows $far"); assertTrue(far.max() > 60) }
    @Test fun theWorldIsFair() { for (seed in 1..40) { val s = CrosswalkHop.new(30, seed, true); CrosswalkHop.lane(s, 600); var rest = 0
        s.lanes.forEachIndexed { r, l -> rest = if (l.kind == CrosswalkHop.GRASS) 0 else rest + 1; assertTrue(rest <= 5, "row $r: $rest strips without a rest")
            if (l.kind == CrosswalkHop.ROAD) for (k in l.at.indices) { val next = if (k + 1 < l.at.size) l.at[k + 1] else l.period + l.at[0]; assertTrue((next - l.at[k] - l.long[k] - .6f) / l.speed > .45f, "row $r has a gap too short") }
            if (l.kind == CrosswalkHop.RIVER) assertTrue(l.long.all { it >= 2f }); if (l.kind == CrosswalkHop.GRASS || l.kind == CrosswalkHop.PADS) assertTrue(l.solid.any { !it }, "row $r is closed") } } }
    @Test fun aSavedRunGoesOnInTheSameWorld() { val s = CrosswalkHop.new(1, 77, true); play(s, 60f) { it.best >= 12 }; val b = GameSaveJson.decodeFromString(HopState.serializer(), GameSaveJson.encodeToString(HopState.serializer(), s)); assertEquals(s, b); for (r in 0..80) { val x = CrosswalkHop.lane(s, r); val y = CrosswalkHop.lane(b, r); assertEquals(x.kind, y.kind); assertTrue(x.at.contentEquals(y.at) && x.solid.contentEquals(y.solid) && x.speed == y.speed) } }
    @Test fun aBumpOnlyGoesBackToTheFlag() { val s = CrosswalkHop.new(3, 5, false); s.home = 1; play(s, 100f) { it.best >= 8 }; s.down = .01f; s.how = 1; CrosswalkHop.step(s, .02f); assertEquals(s.home, s.row); assertFalse(s.over) }

    @Test fun animalsSheet() = sheet("hop_animals", 1500, 1500) { drawRect(androidx.compose.ui.graphics.Color(0xFFB4E27C)); for (n in 0..11) for ((f, way) in listOf(2, 1).withIndex()) drawHopIcon(androidx.compose.ui.geometry.Offset(130f + n % 4 * 370f + f * 180f, 250f + n / 4 * 490f), 200f, n, way) }

    @Test fun playOnScreen() {
        val g = GameCatalog500.byId("crosswalk_hop")!!; fun run(level: Int, endless: Boolean, rows: Int, seed: Int = 3) = GameSaveJson.encodeToString(HopState.serializer(), CrosswalkHop.new(level, seed, endless).also { s -> play(s, 200f) { it.best >= rows && it.hop >= 1f }; s.over = false; s.down = 0f })
        GameScreen("hop", g, false).use { s -> s.wait(900); s.shot("start"); s.tap(.5f, .6f); s.wait(120); s.tap(.5f, .6f); s.shot("hop"); s.wait(400); s.tap(.14f, .94f); s.wait(500); s.shot("zoo") }
        GameScreen("hop", g, false, level = 5, save = run(5, false, 10)).use { s -> s.wait(700); s.shot("mid"); s.wait(800); s.shot("mid2") }
        GameScreen("hop", g, true, level = 8, save = run(8, false, 14)).use { it.wait(700); it.shot("night") }
        GameScreen("hop", g, false, level = 2, save = run(2, false, 15)).use { it.wait(700); it.shot("goal") }
        for ((n, r) in listOf(50, 95, 140, 185).withIndex()) GameScreen("hop", g, false, endless = true, save = GameSaveJson.encodeToString(HopState.serializer(), CrosswalkHop.new(1, 9 + n, true).also { s -> CrosswalkHop.lane(s, r + 2); val q = (r..r + 20).first { s.lanes.getOrNull(it)?.kind == CrosswalkHop.GRASS }; s.row = q; s.toRow = q; s.best = q; s.home = q; s.time = 20f; s.x = (0..8).first { !s.lanes[q].solid[it] }.toFloat(); s.toX = s.x })).use { it.wait(700); it.shot("theme$n") }
        GameScreen("hop", g, false, 1280, 800, 1f, level = 6, save = run(6, false, 9)).use { it.wait(700); it.shot("desk") }
        GameScreen("hop", g, true, 2340, 1080, 2.75f, level = 6, save = run(6, false, 9)).use { it.wait(700); it.shot("side") }
        GameScreen("hop", g, false, 720, 1280, 2.1f, level = 6, save = run(6, false, 12)).use { it.wait(700); it.shot("small") }
        GameScreen("hop", g, false, guide = true).use { for (p in 1..4) { it.wait(1900); it.shot("guide$p"); it.tap(.65f, .741f); it.wait(500) } }
    }
}
