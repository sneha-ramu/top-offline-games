package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import com.topgames.ui.games.DuoSave
import kotlin.math.hypot
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertTrue

class HockeyTest {
    @Test fun nothingGoesThroughAnything() {
        val r = Random(4); val t = HockeyTable(); t.serve(-1)
        repeat(240 * 120) { i ->
            if (i % 9 == 0) for (m in t.mallets) { m.tx = r.nextFloat(); m.ty = r.nextFloat() * Hockey.L }
            t.step(Hockey.DT); if (!t.live) t.serve(-1)
            val mouth = t.x in .28f.. .72f
            assertTrue(t.x in Hockey.PUCK - .002f..1f - Hockey.PUCK + .002f, "puck in the side rail: ${t.x}"); assertTrue(mouth || t.y in Hockey.PUCK - .002f..Hockey.L - Hockey.PUCK + .002f, "puck in the end rail: ${t.x} ${t.y}")
            for (m in t.mallets) assertTrue(hypot(t.x - m.x, t.y - m.y) > (Hockey.PUCK + Hockey.MALLET) * .80f, "puck inside a mallet at step $i")
        }
    }

    @Test fun matchesEndAndStrengthCounts() {
        fun match(a: Float, b: Float, seed: Int): Pair<Int, Int> {
            val t = HockeyTable(); var x = HockeyBot(0, a, seed); var y = HockeyBot(1, b, seed + 99); var mine = 0; var theirs = 0; var time = 0f; var last = 0f; var longest = 0f; t.serve(-1)
            while (mine < 5 && theirs < 5 && time < 900f) { x.drive(t, Hockey.DT); y.drive(t, Hockey.DT); t.step(Hockey.DT); time += Hockey.DT; if (t.inGoal >= 0) { if (t.inGoal == 1) mine++ else theirs++; longest = maxOf(longest, time - last); last = time; t.serve(t.inGoal) } }
            println("@ $a against $b: $mine to $theirs in ${time.toInt()} s, longest rally ${longest.toInt()} s"); assertTrue(time < 900f, "the match never ended"); return mine to theirs
        }
        var won = 0; for (i in 0 until 8) { val (m, o) = match(.85f, .15f, i * 7 + 1); if (m > o) won++ }; assertTrue(won >= 7, "strong won only $won of 8"); match(0f, 0f, 3); match(1f, 1f, 5)
    }

    @Test fun playOnScreen() {
        val g = GameCatalog500.byId("air_hockey_2p")!!
        fun json(s: HockeyState, two: Boolean = false) = GameSaveJson.encodeToString(DuoSave.serializer(HockeyState.serializer()), DuoSave(if (two) null else s, if (two) s else null, two))
        SportScreen("hockey", g, false, level = 3, save = json(HockeyState(3, mine = 2, theirs = 1))).use { v ->
            v.wait(400); v.shot("start"); v.press(.5f, .70f); v.wait(64); v.drag(.5f, .70f, .52f, .50f, 160) { v.shot("hit") }; v.wait(120); v.shot("fly")
            for (i in 1..6) { v.wait(700); v.shot("rally$i") }
        }
        // The puck is shot straight at the open goal until somebody scores.
        SportScreen("hockey2", g, true, save = json(HockeyState(1, mine = 1))).use { v -> for (i in 0..40) { v.drag(.5f, .74f, .5f + .02f * (i % 5 - 2), .48f, 96); if (i % 8 == 7) v.shot("goal${i / 8}") } }
        SportScreen("hockey3", g, false, save = json(HockeyState(1, true, true, 3, 4, won = 2, lost = 1), true)).use { it.wait(400); it.shot("two") }
        SportScreen("hockey", g, false, 1280, 800, 1f).use { it.wait(400); it.shot("desk") }
        SportScreen("hockey", g, true, 2340, 1080, 2.75f).use { it.wait(400); it.shot("side") }
        SportScreen("hockey", g, false, 720, 1280, 2.1f, endless = true).use { it.wait(400); it.shot("small") }
        for (i in 0..3) SportScreen("hockey", g, i == 1, guide = true).use { v -> repeat(i) { v.tap(.6f, .74f); v.wait(500) }; v.wait(1500); v.shot("guide$i") }
    }
}
