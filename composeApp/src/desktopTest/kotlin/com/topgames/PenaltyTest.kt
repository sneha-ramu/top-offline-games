package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PenaltyTest {
    @Test fun flightIsTrue() {
        for (x in listOf(-3f, 0f, 2.5f)) for (y in listOf(.2f, 1.2f, 2.2f)) for (b in listOf(-1f, 0f, 1.2f)) { val k = Kick(x, y, .6f, b); val e = k.at(.6f); assertTrue(abs(e.x - x) < .01f && abs(e.y - y) < .02f && abs(e.z - Penalty.SPOT) < .01f, "$k ends at $e"); assertTrue(abs(k.at(0f).x) < .001f) }
    }

    @Test fun countingIsRight() {
        fun s(a: List<Int>, b: List<Int>) = Penalty.winner(PenaltyState(1, 1, mine = a, theirs = b))
        assertEquals(-1, s(listOf(1, 1), listOf(0, 0))); assertEquals(0, s(listOf(1, 1, 1), listOf(0, 0, 0))); assertEquals(1, s(listOf(0, 0, 0), listOf(1, 1, 1))); assertEquals(-1, s(listOf(1, 1, 1, 1, 1), listOf(1, 1, 1, 1)))
        assertEquals(0, s(listOf(1, 1, 1, 1, 1), listOf(1, 1, 1, 1, 0))); assertEquals(-1, s(listOf(1, 1, 1, 1, 1), listOf(1, 1, 1, 1, 1))); assertEquals(-1, s(listOf(1, 1, 1, 1, 1, 0), listOf(1, 1, 1, 1, 1))); assertEquals(1, s(listOf(1, 1, 1, 1, 1, 0), listOf(1, 1, 1, 1, 1, 1))); assertEquals(0, s(listOf(1, 1, 1, 1, 1, 1), listOf(1, 1, 1, 1, 1, 0)))
    }

    /** A person: aims at a corner with some error, and in goal touches near the ring [late] seconds after it shows. */
    @Test fun levelsAreFair() {
        val rates = ArrayList<Int>()
        for (level in listOf(1, 3, 6, 10, 20, 40, 80)) {
            var won = 0; var kicks = 0; var goals = 0; var faced = 0; var held = 0; val ends = IntArray(4)
            for (i in 0 until 200) {
                var s = Penalty.new(level, i * 13 + 1, false); val r = Random(i * 31 + level)
                while (Penalty.winner(s) < 0 && s.mine.size < 60) {
                    if (s.kicking) { val side = if (r.nextBoolean()) 1f else -1f; fun e(k: Float) = (r.nextFloat() + r.nextFloat() - 1f) * k
                    val k = Penalty.kick(side * 2.6f + e(1.1f), 1.2f + e(1.1f), .35f + .4f * r.nextFloat(), if (r.nextFloat() < .4f) e(1.4f) else 0f, r); val q = Penalty.shoot(s, k); ends[q.end.ordinal]++; kicks++; if (q.end == KickEnd.GOAL) goals++; s = Penalty.add(s, q.end == KickEnd.GOAL) }
                    else { val k = Penalty.theirKick(s); fun e(v: Float) = (r.nextFloat() + r.nextFloat() - 1f) * v
                    val t = Penalty.shows(s, k) + .27f + .10f * r.nextFloat(); val q = if (t < k.time) Penalty.save(s, k, k.x + e(.75f), k.y + e(.75f), t) else Penalty.still(k); faced++; if (q.end != KickEnd.GOAL) held++; s = Penalty.add(s, q.end == KickEnd.GOAL) }
                }
                assertTrue(Penalty.winner(s) >= 0, "never decided"); if (Penalty.winner(s) == 0) won++
            }
            rates += won; println("level $level won $won of 200, scored ${goals * 100 / kicks}%, saved ${held * 100 / faced}%, goal/saved/post/wide ${ends.toList()}")
        }
        assertTrue(rates[0] >= 170, "level 1 too hard"); assertTrue(rates.last() >= 50, "late levels cannot be won"); assertTrue(rates.last() <= 170, "late levels too easy")
    }

    @Test fun playOnScreen() {
        val g = GameCatalog500.byId("penalty_kick")!!
        fun json(s: PenaltyState) = GameSaveJson.encodeToString(PenaltyState.serializer(), s)
        SportScreen("penalty", g, false, level = 2).use { v -> v.wait(500); v.shot("start"); v.drag(.41f, .70f, .72f, .54f, 220) { v.shot("swipe") }; v.wait(650); v.shot("run"); v.wait(250); v.shot("kick"); v.wait(300); v.shot("fly"); v.wait(300); v.shot("end"); v.wait(350); v.shot("end2"); v.wait(1500); v.shot("goal0"); v.tap(.5f, .5f); v.wait(1500); v.shot("their1"); v.wait(500); v.shot("their2"); v.wait(330); v.tap(.36f, .60f); v.shot("dive1"); v.wait(220); v.shot("dive2"); v.wait(350); v.shot("dive3") }
        SportScreen("penalty", g, true, level = 9, save = json(PenaltyState(9, 5, mine = listOf(1, 0, 1), theirs = listOf(1, 1, 0)))).use { v -> v.wait(500); v.drag(.41f, .70f, .24f, .52f, 160); v.wait(1250); v.shot("fly"); v.wait(350); v.shot("end"); v.wait(400); v.shot("end2") }
        SportScreen("penalty", g, false, 1280, 800, 1f, level = 3).use { it.wait(700); it.shot("desk") }
        SportScreen("penalty", g, true, 2340, 1080, 2.75f, level = 3, save = json(PenaltyState(3, 5, mine = listOf(1, 0, 1), theirs = listOf(1, 1)))).use { it.wait(700); it.shot("side") }
        SportScreen("penalty", g, false, 720, 1280, 2.1f, endless = true).use { it.wait(700); it.shot("small") }
        for (i in 0..3) SportScreen("penalty", g, i == 1, guide = true).use { v -> repeat(i) { v.tap(.6f, .74f); v.wait(500) }; v.wait(1500); v.shot("guide$i") }
    }
}
