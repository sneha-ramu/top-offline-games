package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.math.abs
import kotlin.test.*

class StarWingTest {
    /** Steers under the nearest critter and slides away from round shots and swooping critters, no faster than a thumb. */
    private fun pilot(r: WingRun, care: Float = 1f) {
        val target = r.boss ?: r.foes.filter { it.alive && it.mode in 1..4 }.minByOrNull { abs(it.x - r.x) - (if (it.mode == 3) 2f else 0f) }
        var want = target?.x ?: 5f
        val danger = r.shots.filter { !it.mine && it.y > r.y - 4.5f * care && it.y < r.y + .6f && abs(it.x - r.x) < 1.3f } .map { it.x } + r.foes.filter { it.alive && it.mode == 3 && it.y > r.y - 4f && it.y < r.y + 1f && abs(it.x - r.x) < 1.6f }.map { it.x }
        if (care > 0f && danger.isNotEmpty()) { val d = danger.average().toFloat(); want = if (d > r.x) r.x - 2.5f else r.x + 2.5f; if (want < 1f) want = r.x + 2.5f; if (want > 9f) want = r.x - 2.5f }
        r.put(r.x + (want - r.x).coerceIn(-.11f, .11f), r.h - 2.2f)
    }
    private fun play(r: WingRun, secs: Int, care: Float = 1f): Float { var t = 0f
        while (!r.done && !r.over && t < secs) { pilot(r, care); r.step(1f / Wing.HZ); t += 1f / Wing.HZ
            for (f in r.foes) if (f.alive && f.mode > 0) assertTrue(f.x in -3f..13f && f.y in -3f..r.h + 3f, "critter lost at ${f.x}, ${f.y} mode ${f.mode}"); r.events.clear() }
        return t }

    @Test fun everyLevelCanBeCleared() {
        val out = ArrayList<String>()
        for (level in (1..35) + listOf(40, 50, 60, 80)) { val r = WingRun(Wing.new(level, false, 0)); val t = play(r, 900); assertTrue(r.done, "level $level: wave ${r.wave} of ${r.total}, ${r.foes.count { it.alive }} left after ${t.toInt()} s"); out += "$level:${r.total}w/${t.toInt()}s/k${r.knocks}/s${r.score}" }
        println("level:waves/seconds/knocks/score " + out.joinToString(" "))
    }

    /** Someone who never dodges still finishes a level: the shield only dazes the ship. */
    @Test fun aLevelIsNeverLost() { for (level in listOf(1, 5, 12, 25)) { val r = WingRun(Wing.new(level, false, 0)); val t = play(r, 1200, care = 0f); assertTrue(r.done, "level $level not cleared without dodging"); println("level $level without dodging: ${t.toInt()} s, ${r.knocks} knocks, ${Wing.stars(r.knocks)} stars") } }

    @Test fun earlyLevelsAreGentle() { for (level in 1..4) { val r = WingRun(Wing.new(level, false, 0)); play(r, 900); assertEquals(0, r.knocks, "level $level") } }

    @Test fun endlessGoesOnThenEnds() {
        for (seed in 1..4) { val r = WingRun(Wing.new(1, true, seed * 13)); play(r, 300); println("endless $seed: wave ${r.wave}, ${r.score} points, over=${r.over}"); assertTrue(r.wave >= 6, "only reached wave ${r.wave}") }
        val r = WingRun(Wing.new(1, true, 3)); var n = 0; while (!r.over && n++ < 120 * 600) { r.put(5f, r.h - 1.2f); r.step(1f / Wing.HZ) }; assertTrue(r.over, "a still ship in Endless is hit in the end")
    }

    @Test fun shieldGrowsBack() {
        val r = WingRun(Wing.new(6, false, 0).copy(shield = 3)); var n = 0
        while (r.shield == 3 && n++ < 120 * 120) { r.put(5f, r.h - 1.2f); r.step(1f / Wing.HZ) }
        assertEquals(2, r.shield); n = 0; while (r.shield < 3 && n++ < 120 * 30) { r.put(if ((n / 240) % 2 == 0) 1f else 9f, r.h - 1f); r.step(1f / Wing.HZ) }
        assertTrue(r.shield >= 2)
    }

    @Test fun bossComesEveryFifthLevel() { assertTrue(Wing.wave(Wing.new(5, false, 0), Wing.waves(Wing.new(5, false, 0)) - 1).single().kind == WingKind.BOSS); assertFalse(Wing.wave(Wing.new(4, false, 0), 0).any { it.kind == WingKind.BOSS }); assertTrue(Wing.wave(Wing.new(1, true, 5), 5).single().kind == WingKind.BOSS) }

    @Test fun saveCarriesOn() {
        val r = WingRun(Wing.new(7, false, 0)); play(r, 40); val s = r.toState(); assertTrue(s.isUsable)
        assertEquals(s, GameSaveJson.decodeFromString(WingState.serializer(), GameSaveJson.encodeToString(WingState.serializer(), s)))
        val b = WingRun(s); assertEquals(r.wave, b.wave); assertEquals(r.power, b.power); play(b, 900); assertTrue(b.done)
    }

    @Test fun playOnScreen() {
        val g = GameCatalog500.byId("star_blaster_wing")!!
        fun after(level: Int, secs: Int, endless: Boolean = false): String { val r = WingRun(Wing.new(level, endless, 9)); play(r, secs); return GameSaveJson.encodeToString(WingState.serializer(), r.toState()) }
        GameScreen("wing", g, false).use { s -> s.wait(500); s.shot("start"); s.drag(.5f, .7f, .3f, .7f, 600); s.wait(1200); s.shot("play"); s.drag(.3f, .7f, .7f, .68f, 1600); s.wait(2500); s.shot("later") }
        for ((l, secs) in listOf(3 to 30, 8 to 40, 14 to 60)) GameScreen("wing$l", g, l == 8, level = l, save = after(l, secs)).use { s -> s.drag(.5f, .75f, .55f, .74f, 300); s.wait(3200); s.shot("play") }
        GameScreen("wing5", g, false, level = 5, save = GameSaveJson.encodeToString(WingState.serializer(), Wing.new(5, false, 0).copy(wave = Wing.waves(Wing.new(5, false, 0)) - 1, power = 3))).use { s -> s.drag(.5f, .75f, .45f, .75f, 300); s.wait(4200); s.shot("boss") }
        GameScreen("wing10", g, true, level = 10, save = GameSaveJson.encodeToString(WingState.serializer(), Wing.new(10, false, 0).copy(wave = Wing.waves(Wing.new(10, false, 0)) - 1, power = 4))).use { s -> s.drag(.5f, .75f, .6f, .75f, 300); s.wait(5200); s.shot("boss") }
        GameScreen("wing", g, true, endless = true, save = after(1, 70, true)).use { s -> s.drag(.5f, .75f, .55f, .74f, 300); s.wait(2600); s.shot("endless") }
        GameScreen("wing", g, false, 1280, 800, 1f, level = 13, save = after(13, 20)).use { s -> s.drag(.5f, .75f, .55f, .74f, 300); s.wait(2600); s.shot("desk") }
        GameScreen("wing", g, true, 2340, 1080, 2.75f, level = 20, save = after(20, 20)).use { s -> s.drag(.5f, .75f, .55f, .74f, 300); s.wait(2600); s.shot("side") }
        GameScreen("wing", g, false, 720, 1280, 2.1f, level = 7, save = after(7, 12)).use { s -> s.drag(.5f, .75f, .55f, .74f, 300); s.wait(2600); s.shot("small") }
        GameScreen("wing", g, false, guide = true).use { s -> s.wait(900); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .74f); s.wait(1300); s.shot("guide$i") } }
    }
}
