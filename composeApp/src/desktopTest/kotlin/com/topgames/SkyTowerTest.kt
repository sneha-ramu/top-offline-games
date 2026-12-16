package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.math.abs
import kotlin.test.*

class SkyTowerTest {
    /** Drops when the hanging floor is within [care] of straight over the top. A hand reacts in a tenth of a second, so it judges where the floor will be then. */
    private fun build(r: TowerRun, secs: Int, care: Float = .05f, sloppy: Boolean = false): Float { var t = 0f; var n = 0
        while (!r.done && !r.over && t < secs) {
            if (!r.falling) { val a = r.left(r.built); val b = r.right(r.built); val mid = (a + b) / 2
                val soon = r.x + (r.x - r.px) * Tower.HZ * .0f
                val off = abs(soon - mid); if (if (sloppy) (n++ % 97 == 0) else off < care) r.drop() }
            r.step(1f / Tower.HZ); t += 1f / Tower.HZ; r.events.clear() }
        return t }

    @Test fun everyLevelCanBeBuilt() {
        val out = ArrayList<String>()
        for (level in (1..60) + listOf(100, 300)) { val r = TowerRun(Tower.new(level, false, 0)); val t = build(r, 900); assertTrue(r.done, "level $level stuck at ${r.built} of ${r.goal}"); assertEquals(0, r.misses); out += "$level:${r.goal}f/${t.toInt()}s/p${r.perfects}" }
        println(out.joinToString(" "))
    }

    /** Someone who drops at random still finishes: a miss only costs a star and the next floor comes. */
    @Test fun sloppyDropsStillFinish() { for (level in listOf(1, 5, 20, 40)) { val r = TowerRun(Tower.new(level, false, 0)); build(r, 3000, sloppy = true); assertTrue(r.done, "level $level: ${r.built} of ${r.goal}, ${r.misses} misses"); println("sloppy level $level: ${r.misses} misses, width ${r.width}") } }

    @Test fun overhangIsCutOff() {
        val r = TowerRun(Tower.new(1, false, 0)); val a = r.left(0); val b = r.right(0); while (abs(r.x - ((a + b) / 2 + .8f)) > .05f) r.step(1f / Tower.HZ)
        r.drop(); while (r.falling) r.step(1f / Tower.HZ)
        assertEquals(1, r.built); assertEquals(b - a - .8f, r.width, .08f); assertTrue(r.chips.isNotEmpty(), "no piece fell off")
    }

    @Test fun perfectDropsGrowBack() {
        val r = TowerRun(Tower.new(1, false, 0)); build(r, 6, care = .7f); val narrow = r.width
        var perfect = 0; while (perfect < 4) { val mid = (r.left(r.built) + r.right(r.built)) / 2; if (!r.falling && abs(r.x - mid) < .03f) { r.drop(); perfect++ }; r.step(1f / Tower.HZ) }
        while (r.falling) r.step(1f / Tower.HZ)
        assertTrue(r.width > narrow, "${r.width} not wider than $narrow"); assertTrue(r.streak >= 4)
    }

    @Test fun endlessEndsAtAMiss() { val r = TowerRun(Tower.new(1, true, 3)); build(r, 60, care = .02f); val built = r.built; assertTrue(built >= 25, "only $built")
        // Late drops at the far end of the swing shave the floor down until one misses the tower and the climb ends.
        var steps = 0; while (!r.over && steps++ < 200_000) { if (!r.falling && abs(r.x - 5f) > (Tower.W - r.width) / 2f + .35f) r.drop(); r.step(1f / Tower.HZ) }
        assertTrue(r.over, "never ended: ${r.built} floors, width ${r.width}") }

    @Test fun saveCarriesOn() { val r = TowerRun(Tower.new(7, false, 0)); build(r, 20); val s = r.toState(); assertTrue(s.isUsable); assertEquals(s, GameSaveJson.decodeFromString(TowerState.serializer(), GameSaveJson.encodeToString(TowerState.serializer(), s))); val b = TowerRun(s); assertEquals(r.built, b.built); build(b, 900); assertTrue(b.done) }

    @Test fun playOnScreen() {
        val g = GameCatalog500.byId("sky_tower_stack")!!
        fun after(level: Int, secs: Int, endless: Boolean = false, care: Float = .3f) = GameSaveJson.encodeToString(TowerState.serializer(), TowerRun(Tower.new(level, endless, 5)).also { build(it, secs, care) }.toState())
        GameScreen("tower", g, false).use { s -> s.wait(500); s.shot("start"); s.tap(.5f, .5f); s.wait(900); s.tap(.5f, .5f); s.wait(130); s.shot("drop"); s.wait(500); s.shot("cut") }
        for ((l, secs) in listOf(3 to 12, 8 to 40, 14 to 70)) GameScreen("tower$l", g, l == 8, level = l, save = after(l, secs)).use { s -> s.tap(.5f, .5f); s.wait(700); s.shot("play") }
        GameScreen("tower", g, false, endless = true, save = after(1, 140, true, .1f)).use { s -> s.tap(.5f, .5f); s.wait(600); s.shot("high") }
        GameScreen("tower", g, true, endless = true, save = after(1, 260, true, .08f)).use { s -> s.tap(.5f, .5f); s.wait(600); s.shot("stars") }
        GameScreen("tower", g, false, 1280, 800, 1f, level = 6, save = after(6, 20)).use { s -> s.tap(.5f, .5f); s.wait(600); s.shot("desk") }
        GameScreen("tower", g, true, 2340, 1080, 2.75f, level = 9, save = after(9, 20)).use { s -> s.tap(.5f, .5f); s.wait(600); s.shot("side") }
        GameScreen("tower", g, false, 720, 1280, 2.1f, level = 2, save = after(2, 8)).use { s -> s.tap(.5f, .5f); s.wait(600); s.shot("small") }
        GameScreen("tower", g, false, guide = true).use { s -> s.wait(1500); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .74f); s.wait(1400); s.shot("guide$i") } }
    }
}
