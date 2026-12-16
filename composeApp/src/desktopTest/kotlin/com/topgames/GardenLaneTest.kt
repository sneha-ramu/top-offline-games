package com.topgames

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.core.games.GardenLane.BERRY
import com.topgames.core.games.GardenLane.LILY
import com.topgames.core.games.GardenLane.STUMP
import com.topgames.ui.GameSaveJson
import com.topgames.ui.games.drawGardenHelper
import com.topgames.ui.games.drawGardenHog
import com.topgames.ui.games.drawGardenPest
import kotlin.test.*

class GardenLaneTest {
    /** Somebody who plays sensibly but without hurry: one thing every second and a half, first lilies, then whoever is missing where the visitors come. */
    internal fun play(s: LawnState, most: Float, until: (LawnState) -> Boolean): Float? { var think = 1f; val dt = 1f / 30f; while (!until(s)) { if (s.time > most || s.lost) return null; GardenLane.step(s, dt); s.events.clear(); think -= dt; for (u in s.suns.filter { it.age > 1.2f }) GardenLane.take(s, u); if (think > 0f) continue; think = 1.5f
        val lilies = s.helpers.count { it.kind == LILY }; fun power(l: Int) = s.helpers.filter { it.lane == l && it.kind !in listOf(LILY, STUMP, GardenLane.BOUNCE) }.sumOf { if (it.kind == GardenLane.CORN) 2.0 else 1.0 }
 fun danger(l: Int) = s.pests.filter { it.lane == l }.sumOf { (it.hp / 9.0) * (if (it.pos < 4) 1.6 else 1.0) }
        val need = (0..4).maxByOrNull { danger(it) * 1.2 - power(it) }!!; val urgent = danger(need) > power(need) * 1.6 + .01; val free = { l: Int, r: IntProgression -> r.firstOrNull { GardenLane.at(s, l, it) == null } }
        if (!urgent && lilies < 5 && GardenLane.can(s, LILY)) { val l = (0..4).firstOrNull { GardenLane.at(s, it, 0) == null }; if (l != null) { GardenLane.plant(s, LILY, l, 0); continue } }
        val lane = if (urgent) need else (0..4).minByOrNull { power(it) }!!; val own = GardenLane.owned(s); if (urgent && s.pests.any { it.lane == need && it.pos < 5.5f && it.kind != GardenLane.MOTH } && s.helpers.none { it.lane == need && it.kind == STUMP } && STUMP in own && GardenLane.can(s, STUMP) && power(need) > 0) { val c = (s.pests.filter { it.lane == need }.minOf { it.pos } - 1.1f).toInt().coerceIn(1, 6); if (GardenLane.plant(s, STUMP, need, c)) continue }
        val want = listOf(GardenLane.CORN, GardenLane.HIVE, GardenLane.MINT, GardenLane.CAN, BERRY).filter { it in own && GardenLane.can(s, it) && (it != GardenLane.MINT || s.helpers.none { h -> h.lane == lane && h.kind == it }) && (it != GardenLane.CAN || power(lane) > 1) && (it != GardenLane.HIVE || s.helpers.count { h -> h.kind == it } < 4) }; val pick = (if (urgent && power(lane) < 1) want.lastOrNull() else want.firstOrNull()) ?: continue
        free(lane, if (pick == GardenLane.CAN) 4..5 else 1..5)?.let { GardenLane.plant(s, pick, lane, it) } }; return s.time }
    @Test fun everyLevelCanBeWon() { val sb = StringBuilder(); var lost = 0; for (n in 1..40) for (seed in 1..3) { val s = GardenLane.new(n, seed * 41, false); val t = play(s, 900f) { GardenLane.won(it) }; if (t == null) { lost++; assertTrue(n > 5, "level $n seed $seed is too hard"); assertTrue(s.time < 890f, "level $n never ends") }; if (seed == 1) sb.append(" $n:${s.time.toInt()}s/${if (t == null) "lost" else GardenLane.stars(s)}") }; println("garden: seconds/stars$sb; lost $lost of 120"); assertTrue(lost <= 12) }
    @Test fun endlessGrows() { val w = (1..8).map { k -> val s = GardenLane.new(1, k * 19, true); play(s, 3600f) { it.wave >= 80 }; s.wave }; println("garden endless waves $w"); assertTrue(w.min() >= 6) }
    @Test fun rules() { val s = GardenLane.new(5, 3, false); assertTrue(GardenLane.plant(s, LILY, 2, 0)); assertFalse(GardenLane.plant(s, LILY, 2, 0)); assertFalse(GardenLane.plant(s, GardenLane.CORN, 1, 0), "not open yet"); s.plan.clear(); s.next = 0; s.pests += GardenPest(900, GardenLane.SNAIL, 2, 1.2f, 9f, 9f); s.suns.clear(); repeat(1400) { GardenLane.step(s, 1f / 60) }; assertNull(GardenLane.at(s, 2, 0), "eaten"); assertTrue(s.hogs[2] > 0f || s.pests.isEmpty(), "the hedgehog rolled"); assertFalse(s.lost); assertTrue(s.sun > 100, "sun comes by itself")
        val b = GameSaveJson.decodeFromString(LawnState.serializer(), GameSaveJson.encodeToString(LawnState.serializer(), s)); assertEquals(s, b) }

    @Test fun artSheet() = sheet("garden_art", 2000, 1500) { drawRect(Color(0xFF9ED468)); for (k in 0..7) { drawGardenHelper(Offset(130f + k * 245f, 300f), 230f, k, .1f, false, 9f); drawGardenHelper(Offset(130f + k * 245f, 600f), 230f, k, .6f, k % 2 == 0, .1f) }; for (k in 0..5) { drawGardenPest(Offset(170f + k * 320f, 920f), 240f, k, .1f, false, false); drawGardenPest(Offset(170f + k * 320f, 1230f), 240f, k, .6f, true, k == 3) }; drawGardenHog(Offset(200f, 1440f), 170f, 0f, false); drawGardenHog(Offset(500f, 1440f), 170f, .3f, true) }
    @Test fun playOnScreen() {
        val g = GameCatalog500.byId("garden_lane_defense")!!; fun at(level: Int, endless: Boolean, t: Float, seed: Int = 41, more: (LawnState) -> Unit = {}): String { val s = GardenLane.new(level, seed, endless); play(s, t) { GardenLane.won(it) }; more(s); return GameSaveJson.encodeToString(LawnState.serializer(), s) }
        GameScreen("garden", g, false).use { s -> s.wait(700); s.shot("start"); s.tap(.39f, .865f); s.wait(200); s.shot("pick"); s.tap(.5f, .68f); s.wait(700); s.shot("plant") }
        for ((n, t) in listOf(3 to 60f, 7 to 85f, 12 to 95f, 20 to 110f)) GameScreen("garden", g, n == 7, level = n, save = at(n, false, t)).use { s -> s.wait(900); s.shot("level$n"); s.wait(900); s.shot("level${n}b") }
        GameScreen("garden", g, false, endless = true, save = at(1, true, 330f)).use { s -> s.wait(900); s.shot("endless") }
        GameScreen("garden", g, false, 1280, 800, 1f, level = 13, save = at(13, false, 90f)).use { it.wait(900); it.shot("desk") }
        GameScreen("garden", g, true, 2340, 1080, 2.75f, level = 13, save = at(13, false, 90f)).use { it.wait(900); it.shot("side") }
        GameScreen("garden", g, false, 720, 1280, 2.1f, level = 13, save = at(13, false, 90f)).use { it.wait(900); it.shot("small") }
        GameScreen("garden", g, false, guide = true).use { for (p in 1..4) { it.wait(1900); it.shot("guide$p"); it.tap(.65f, .741f); it.wait(500) } }
    }
}
