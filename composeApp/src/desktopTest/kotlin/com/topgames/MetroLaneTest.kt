package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import com.topgames.ui.games.MetroKids
import com.topgames.ui.games.drawMetroKid
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.test.*

class MetroLaneTest {
    /** Sees as far as a person does, decides about four times a second, never two things at once. */
    internal fun play(s: MetroState, most: Float, until: (MetroState) -> Boolean): Float? {
        var think = 0f; val dt = 1f / 60f; while (!until(s)) { if (s.time > most || s.over) return null; MetroLane.step(s, dt); s.events.clear(); think -= dt; if (s.down > 0f || think > 0f) continue
            val things = MetroLane.near(s, 4f, 50f).flatMap { MetroLane.part(s, it).things }.filter { it.kind < MetroLane.MAGNET }; fun gap(t: MetroThing) = MetroLane.place(s, t) - s.dist
            fun free(l: Int): Float = things.filter { it.lane == l && it.kind != MetroLane.RAMP && gap(it) + it.long > -.4f && (it.kind == MetroLane.TRAIN && s.y < 2f && things.none { r -> r.kind == MetroLane.RAMP && r.lane == l && gap(r) > 0f && gap(r) < gap(it) } || it.kind == MetroLane.CRATE) }.minOfOrNull { gap(it) } ?: 60f
            val ahead = things.filter { it.lane == s.lane && gap(it) > -.2f }.minByOrNull { gap(it) }
            if (ahead != null && s.y <= s.ground + .05f) { val sec = gap(ahead) / s.speed; if (ahead.kind == MetroLane.LOW && sec < .30f) { MetroLane.press(s, 0); think = .25f; continue }; if (ahead.kind == MetroLane.HIGH && sec < .30f) { MetroLane.press(s, 1); think = .25f; continue } }
            val here = free(s.lane); val best = (-1..1).maxByOrNull { free(it) - abs(it - s.lane) * 2f }!!; if (here < s.speed * 2.2f && best != s.lane && free(best) > here + 3f) { val next = if (best > s.lane) s.lane + 1 else s.lane - 1; if (free(next) > 3f) { MetroLane.press(s, if (best > s.lane) 3 else 2); think = .24f } } }
        return s.time
    }
    @Test fun everyLevelCanBeFinished() { val sb = StringBuilder(); val bumps = ArrayList<Int>(); for (n in 1..36) for (seed in 1..4) { val s = MetroLane.new(n, seed * 613, false); val t = assertNotNull(play(s, 600f) { MetroLane.reached(it) }, "level $n seed $seed: ${s.dist.toInt()} m, ${s.coins} of ${s.goal}"); bumps += s.bumps; if (seed == 1) sb.append(" $n:${t.toInt()}s/${s.bumps}${if (s.forCoins) "c" else ""}") }; println("metro: seconds/bumps$sb; no bump in ${bumps.count { it == 0 }} of ${bumps.size}, most ${bumps.max()}"); assertTrue(bumps.average() < 2.0) }
    @Test fun endlessIsFairForALongTime() { val far = (1..12).map { k -> val s = MetroLane.new(1, k * 77, true); play(s, 1200f) { it.dist > 12000f }; s.dist.toInt() }; println("metro endless metres $far"); assertTrue(far.max() > 1500) }
    /** Looks at every stretch on its own: one lane must let a running, jumping, ducking child through. */
    @Test fun thereIsAlwaysAWayThrough() { for (seed in 1..60) { val s = MetroLane.new(1, seed, true); for (k in 0..120) { val p = MetroLane.part(s, k); val cuts = p.things.map { it.z + .1f }; for (z in cuts) assertTrue((-1..1).any { l -> p.things.none { it.lane == l && (it.kind == MetroLane.CRATE || it.kind == MetroLane.TRAIN) && z in it.z..it.z + it.long } }, "seed $seed part $k closed at $z"); for (t in p.things) if (!t.moves && t.kind < MetroLane.MAGNET) assertTrue(t.z >= p.z && t.z + t.long <= p.z + p.long - 1f, "part $k runs into the next: kind ${t.kind} ${t.z - p.z} + ${t.long} of ${p.long}") } } }
    @Test fun savesExactly() { val s = MetroLane.new(1, 44, true); play(s, 40f) { it.dist > 300 }; val b = GameSaveJson.decodeFromString(MetroState.serializer(), GameSaveJson.encodeToString(MetroState.serializer(), s)); assertEquals(s, b); for (k in 0..20) assertEquals(MetroLane.part(s, k).things.map { Triple(it.kind, it.lane, it.z) }, MetroLane.part(b, k).things.map { Triple(it.kind, it.lane, it.z) }) }

    @Test fun kids() = sheet("metro_kids", 1800, 1500) { drawRect(androidx.compose.ui.graphics.Color(0xFFB9A79A)); for (k in 0..5) for (p in 0..5) drawMetroKid(androidx.compose.ui.geometry.Offset(160f + k * 295f, 220f + p * 245f), 200f, MetroKids[k], if (p == 0) k / 6f else .2f, p) }
    @Test fun playOnScreen() {
        val g = GameCatalog500.byId("metro_lane_surfer")!!; fun at(level: Int, endless: Boolean, want: Int, seed: Int = 21, more: (MetroState) -> Unit = {}): String { var sd = seed; while (true) { val s = MetroLane.new(level, sd++, endless); play(s, 200f) { it.dist > want && it.down <= 0f } ?: continue; s.over = false; more(s); return GameSaveJson.encodeToString(MetroState.serializer(), s) } }
        GameScreen("metro", g, false).use { s -> s.wait(700); s.shot("start"); s.tap(.5f, .6f); s.wait(900); s.shot("run"); s.drag(.5f, .7f, .5f, .5f, 60); s.wait(220); s.shot("jump"); s.wait(700); s.drag(.5f, .5f, .5f, .7f, 60); s.wait(180); s.shot("slide"); s.drag(.4f, .6f, .6f, .6f, 60); s.wait(60); s.shot("lane"); s.tap(.14f, .94f); s.wait(500); s.shot("club") }
        for ((n, q) in listOf(2 to 120, 3 to 200, 5 to 260, 8 to 330, 10 to 400).withIndex()) GameScreen("metro", g, n == 3, level = q.first, save = at(q.first, false, q.second, 31 + n)).use { s -> s.wait(400); s.tap(.5f, .6f); s.wait(60); s.shot("level${q.first}"); s.wait(700); s.shot("level${q.first}b") }
        GameScreen("metro", g, false, endless = true, save = at(1, true, 420) { it.board = 14f; it.magnet = 9f; it.twice = 10f; it.safe = 3f }).use { s -> s.wait(300); s.tap(.5f, .6f); s.wait(80); s.shot("board") }
        GameScreen("metro", g, false, 1280, 800, 1f, level = 4, save = at(4, false, 200)).use { it.wait(300); it.tap(.5f, .6f); it.wait(100); it.shot("desk") }
        GameScreen("metro", g, true, 2340, 1080, 2.75f, level = 4, save = at(4, false, 200)).use { it.wait(300); it.tap(.5f, .6f); it.wait(100); it.shot("side") }
        GameScreen("metro", g, false, 720, 1280, 2.1f, level = 4, save = at(4, false, 200)).use { it.wait(300); it.tap(.5f, .6f); it.wait(100); it.shot("small") }
        GameScreen("metro", g, false, guide = true).use { for (p in 1..4) { it.wait(1900); it.shot("guide$p"); it.tap(.65f, .741f); it.wait(500) } }
    }
}
