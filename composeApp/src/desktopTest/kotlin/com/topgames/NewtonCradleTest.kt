package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.math.abs
import kotlin.test.*

class NewtonCradleTest {

    /** Lifts [n] balls on the left to [angle] and lets go; returns the rig after [seconds]. */
    private fun swing(count: Int, n: Int, m: CradleMaterial, angle: Float = -.6f, seconds: Float = 1f, onClick: (CradleClick) -> Unit = {}): CradleRig {
        val rig = CradleRig(count, m); rig.grab(n - 1, true)
        val p = rig.pivot(n - 1); rig.drag(p + kotlin.math.sin(angle) * rig.length, kotlin.math.cos(angle) * rig.length, .2f); rig.drag(p + kotlin.math.sin(angle) * rig.length, kotlin.math.cos(angle) * rig.length, .2f); rig.letGo()
        repeat((seconds * 120).toInt()) { rig.step(1f / 120f); rig.clicks.forEach(onClick); rig.clicks.clear() }
        return rig
    }

    @Test fun momentumGoesThroughTheRow() {
        for (n in 1..3) {
            // A quarter of a swing after the knock, the same number of balls should be out on the right.
            val rig = swing(5, n, CradleMaterial.STEEL, seconds = .62f)
            val out = (0 until 5).filter { rig.angle[it] > .15f }; val left = (0 until 5).filter { rig.angle[it] < -.15f }
            println("lift $n -> out on the right ${out}, left ${left}, angles ${rig.angle.joinToString { "%.2f".format(it) }}")
            assertEquals((5 - n until 5).toList(), out, "lifting $n should send $n out")
            assertTrue(left.isEmpty())
        }
    }

    @Test fun materialsDifferAndSettle() {
        val clicks = CradleMaterial.entries.associateWith { m -> var c = 0; swing(5, 1, m, seconds = 12f) { c++ }; c }
        println("clicks in 12 s: $clicks")
        assertTrue(clicks[CradleMaterial.STEEL]!! > clicks[CradleMaterial.WOOD]!!, "steel should keep going longer than wood")
        assertTrue(clicks[CradleMaterial.WOOD]!! >= 3)
        val rig = swing(5, 2, CradleMaterial.WOOD, seconds = 90f); assertTrue(rig.stir < .05f, "wood never settled: ${rig.stir}")
    }

    @Test fun ballsNeverPassEachOther() {
        for (m in CradleMaterial.entries) for (n in 1..4) { val rig = CradleRig(5, m); rig.grab(n - 1, true); rig.drag(-3f, 1.5f, .1f); rig.letGo()
            repeat(120 * 8) { rig.step(1f / 120f); rig.clicks.clear(); for (i in 0 until 4) assertTrue(rig.x(i + 1) - rig.x(i) > rig.radius * 2 - .05f, "balls $i and ${i + 1} overlap with $m") } }
    }

    @Test fun everyLevelIsReached() {
        val out = ArrayList<String>()
        for (level in (1..30) + listOf(99)) {
            var s = Cradle.new(level, seed = level); assertTrue(s.isUsable)
            var turns = 0
            while (!Cradle.won(s) && turns < 60) {
                turns++
                if (s.goal == CradleGoal.MATERIAL && s.material.ordinal != s.need) s = s.copy(material = CradleMaterial.entries[s.need])
                if (s.goal == CradleGoal.SLOW) s = s.copy(slow = true)
                val n = if (s.goal == CradleGoal.LIFT) s.need else 1
                val rig = CradleRig(s.balls, s.material); rig.grab(n - 1, true); rig.drag(rig.pivot(n - 1) - 2.6f, 2f, .2f); rig.drag(rig.pivot(n - 1) - 2.6f, 2f, .2f); rig.letGo()
                var steps = 0
                while (!Cradle.goalDone(s) && steps < 120 * 90) { rig.step(1f / 120f); steps++; for (c in rig.clicks) s = Cradle.click(s, rig.lifted, rig.sinceTouch); rig.clicks.clear() }
                if (Cradle.goalDone(s)) s = Cradle.advance(s)
            }
            assertTrue(Cradle.won(s), "level $level (${Cradle.goalText(Cradle.new(level, seed = level))}) never reached"); out += "$level:${Cradle.goalText(Cradle.new(level, seed = level))}/$turns"
        }
        println(out.joinToString(" | "))
    }

    @Test fun saveCarriesOn() {
        val s = Cradle.click(Cradle.new(4, seed = 2), 1, 1)
        assertEquals(s, GameSaveJson.decodeFromString(CradleState.serializer(), GameSaveJson.encodeToString(CradleState.serializer(), s)))
    }

    @Test fun playOnScreen() {
        val g = GameCatalog500.byId("newton_cradle_3d")!!
        fun at(level: Int, clicks: Int = 0, endless: Boolean = false, m: CradleMaterial = CradleMaterial.STEEL): String { var s = Cradle.new(level, endless, 5).copy(material = m); repeat(clicks) { s = Cradle.click(s, 1, it) }; return GameSaveJson.encodeToString(CradleState.serializer(), s) }
        // The balls hang across the middle of the board; the left ball is a little left of centre.
        GameScreen("cradle", g, false, save = at(1)).use { s -> s.wait(300); s.shot("start")
            s.press(.31f, .545f); s.wait(48); for (k in 1..12) { s.move(.31f - k * .014f, .545f - k * .011f); s.wait(32) }; s.shot("lift"); s.release(.142f, .413f); s.wait(260); s.shot("knock"); s.wait(500); s.shot("out"); s.tap(.2f, .94f); s.wait(500); s.shot("hint") }
        GameScreen("cradle", g, true, level = 2, save = at(2, 3, m = CradleMaterial.GLASS)).use { s -> s.wait(300); s.shot("glass") }
        GameScreen("cradle", g, false, level = 3, save = at(3, 2, m = CradleMaterial.WOOD)).use { s -> s.wait(300); s.shot("wood") }
        GameScreen("cradle", g, false, endless = true, save = at(1, 4, true)).use { s -> s.wait(300); s.shot("endless") }
        GameScreen("cradle", g, false, 1280, 800, 1f, level = 9, save = at(9, 2)).use { s -> s.wait(300); s.shot("desk") }
        GameScreen("cradle", g, true, 2340, 1080, 2.75f, level = 6, save = at(6, 1)).use { s -> s.wait(300); s.shot("side") }
        GameScreen("cradle", g, false, 720, 1280, 2.1f, level = 12, save = at(12, 4)).use { s -> s.wait(300); s.shot("small") }
        GameScreen("cradle", g, false, guide = true).use { s -> s.wait(1500); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .74f); s.wait(1700); s.shot("guide$i") } }
    }
}
