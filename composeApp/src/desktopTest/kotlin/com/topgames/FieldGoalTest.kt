package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FieldGoalTest {
    @Test fun kicksAreTrue() {
        for (lv in listOf(1, 5, 10, 15)) for (k in 0 until 5) {
            val s = FieldGoalState(lv, 9, kick = k); val (wx, wz) = FieldGoal.wind(s)
            val f = FieldGoal.fly(s.copy(seed = 9), KickInput(0f, 1.02f, 0f)); if (wx == 0f && wz == 0f) assertTrue(f.good, "a pure kick at level $lv misses: ${f.result}")
            assertTrue(!FieldGoal.fly(s, KickInput(0f, .6f, 0f)).good, "a weak kick is good at level $lv"); assertTrue(!FieldGoal.fly(s, KickInput(.2f, 1.05f, 0f)).good, "a wide kick is good")
        }
        val s = FieldGoalState(1, 3); assertEquals(GoalKick.GOOD, FieldGoal.fly(s, KickInput(0f, 1.02f, 0f)).result)
        val ends = (-40..40).map { FieldGoal.fly(s, KickInput(it * .005f, 1.02f, 0f)).result }.toSet(); println("@ across: $ends"); assertTrue(GoalKick.WIDE_LEFT in ends && GoalKick.WIDE_RIGHT in ends && ends.any { it == GoalKick.DOINK_GOOD || it == GoalKick.POST_OUT })
        var e = FieldGoalState(1, 3, endless = true); val good = FieldGoal.fly(e, KickInput(0f, 1.02f, 0f)); e = FieldGoal.after(e, good); assertEquals(1, e.run); assertTrue(FieldGoal.yards(e) > 22)
        e = FieldGoal.after(e, FieldGoal.fly(e, KickInput(.2f, 1f, 0f))); assertEquals(0, e.run); assertEquals(1, e.best)
    }

    /** A person: swipes with some error in line, length and bend, and leans into the wind a little; the screen forgives small errors as it does. */
    @Test fun levelsAreFair() {
        val rates = ArrayList<Int>()
        for (level in listOf(1, 3, 6, 10, 15, 22)) {
            var won = 0; val n = 120
            for (i in 0 until n) {
                var s = FieldGoalState(level, i * 11 + 3); val r = Random(i * 7 + level)
                fun g() = (r.nextFloat() + r.nextFloat() + r.nextFloat() - 1.5f) / .5f
                while (!s.over) {
                    val (wx, _) = FieldGoal.wind(s); val d = FieldGoal.posts(s)
                    var angle = -wx * .0035f * (.6f + .6f * r.nextFloat()) + g() * .022f; var power = 1.02f + g() * .07f + d * .0004f
                    val snap = (.022f - .0012f * level).coerceAtLeast(.008f); if (abs(angle) < snap) angle *= .4f
                    val tol = (.06f - .003f * level).coerceAtLeast(.025f); if (power in 1f - tol..1.14f) power = 1.02f + (power - 1.02f) * .4f
                    s = FieldGoal.after(s, FieldGoal.fly(s, KickInput(angle, power, g() * .1f)))
                }
                if (FieldGoal.won(s)) won++
            }
            rates += won; println("@ level $level (${FieldGoal.yards(FieldGoalState(level, 1))} yards, need ${FieldGoal.need(level)}): won $won of $n")
        }
        assertTrue(rates[0] >= 105, "level 1 too hard"); assertTrue(rates.last() in 10..110, "late levels badly tuned")
    }

    @Test fun playOnScreen() {
        val g = GameCatalog500.byId("american_football_fg")!!
        fun json(s: FieldGoalState) = GameSaveJson.encodeToString(FieldGoalState.serializer(), s)
        SportScreen("fg", g, false, level = 1).use { v -> v.wait(900); v.shot("start"); v.drag(.5f, .85f, .5f, .52f, 240) { v.shot("swipe") }; v.wait(300); v.shot("snap"); v.wait(500); v.shot("kick"); v.wait(700); v.shot("flight"); v.wait(900); v.shot("posts"); v.wait(800); v.shot("after") }
        SportScreen("fg", g, true, level = 11, save = json(FieldGoalState(11, 5, kick = 2, made = 2, results = listOf(true, true)))).use { v -> v.wait(900); v.shot("far") }
        SportScreen("fg", g, false, 1280, 800, 1f, level = 4).use { it.wait(900); it.shot("desk") }
        SportScreen("fg", g, true, 2340, 1080, 2.75f, level = 4).use { it.wait(900); it.shot("side") }
        SportScreen("fg", g, false, 720, 1280, 2.1f, endless = true).use { it.wait(900); it.shot("small") }
        for (i in 0..3) SportScreen("fg", g, i == 1, guide = true).use { v -> repeat(i) { v.tap(.6f, .74f); v.wait(500) }; v.wait(1500); v.shot("guide$i") }
    }
}
