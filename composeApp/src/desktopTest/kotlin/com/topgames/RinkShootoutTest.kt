package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import com.topgames.ui.games.setFriends
import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RinkShootoutTest {
    private val game get() = GameCatalog500.byId("table_tennis_rally")!!.copy(id = "ice_hockey_shootout", title = "Hockey Shootout", subtitle = "Shoot, then save")

    private fun run(s: RinkShot, keeper: (RinkShot) -> Unit, shooter: (RinkShot) -> Unit): RinkEnd { var n = 0; while (s.end == null && n++ < 120 * 12) { shooter(s); keeper(s); s.step(1f / 120f) }; return s.end ?: RinkEnd.WIDE }

    @Test fun scoringAndTurns() {
        var s = Rink.new(1, 4); assertEquals(3, s.shots); assertEquals(0, s.shooter)
        s = Rink.record(s, true); assertEquals(1, s.shooter); s = Rink.record(s, false); s = Rink.record(s, true); s = Rink.record(s, false)
        assertEquals(0, s.winner, "2-0 with one shot left each is decided"); s = Rink.next(s, 5); assertEquals(listOf(1, 0), s.wins); assertEquals(listOf(0, 0), s.goals)
        var t = Rink.new(1, 4); repeat(6) { t = Rink.record(t, true) }; assertEquals(-1, t.winner); assertTrue(t.sudden)
        t = Rink.record(t, true); t = Rink.record(t, false); assertEquals(0, t.winner)
        val json = GameSaveJson.encodeToString(RinkState.serializer(), t); assertEquals(t, GameSaveJson.decodeFromString(RinkState.serializer(), json))
    }

    @Test fun puckFlies() {
        // An empty net: a shot at the middle goes in; past the post is wide; over the bar is over; at the post rings off it.
        fun at(x: Float, y: Float): RinkEnd { val s = RinkShot(1); return run(s, { it.reach(-1.5f, 1.45f) }) { if (it.sz > 15f) it.shoot(x, y, 24f) } }
        assertEquals(RinkEnd.GOAL, at(0f, .5f)); assertEquals(RinkEnd.WIDE, at(1.4f, .3f)); assertEquals(RinkEnd.OVER, at(0f, 1.6f)); assertEquals(RinkEnd.POST, at(Rink.POST, .5f))
        // A goalie square in the middle stops a shot at his body.
        val s = RinkShot(2); assertEquals(RinkEnd.SAVE, run(s, { it.reach(0f, .5f) }) { if (it.sz > 15f) it.shoot(0f, .5f, 24f) })
        // Not shooting: the goalie smothers it.
        assertEquals(RinkEnd.POKE, run(RinkShot(3), {}) {})
    }

    /** A child shooting anywhere at the net, and keeping with a slow, rough glove, against each level's computer. */
    @Test fun levelsAreFair() {
        for (level in listOf(1, 3, 6, 10, 20)) {
            val k = Rink.skill(level); var kidGoals = 0; var goodGoals = 0; var kidSaves = 0; val n = 60
            for (g in 1..n) {
                val r = Random(g * 13 + level)
                val sx = (r.nextFloat() - .5f) * 1.4f; val sy = .15f + r.nextFloat() * .9f; val at = 12f + r.nextFloat() * 8f
                val bot = RinkGoalieBot(k, g)
                if (run(RinkShot(g), { bot.drive(it) }) { if (it.sz > at) it.shoot(sx, sy, 20f) } == RinkEnd.GOAL) kidGoals++
                val bot2 = RinkGoalieBot(k, g + 99); val cx = (if (r.nextBoolean()) 1f else -1f) * .72f
                if (run(RinkShot(g + 7), { bot2.drive(it) }) { if (it.sz > 17f) it.shoot(cx, .95f, 28f) } == RinkEnd.GOAL) goodGoals++
                // Keeping: reacts after 0.3 s with a rough reach toward the crossing.
                val sb = RinkShooterBot(k, g + 5); val err = (r.nextFloat() - .5f) * .3f
                val end = run(RinkShot(g + 3), { s -> s.reachSpeed = 9f; if (s.shot && s.t - s.shotAt > .3f) s.crossing()?.let { c -> s.reach(c.first + err, c.second + err * .5f) } }) { sb.drive(it) }
                if (end != RinkEnd.GOAL) kidSaves++
            }
            println("@ level $level: a child scores $kidGoals of $n, corner shots $goodGoals of $n, a child stops $kidSaves of $n")
            if (level == 1) { assertTrue(kidGoals >= n * .45f, "level 1 too hard to score"); assertTrue(kidSaves >= n * .3f, "level 1 too hard to save") }
            assertTrue(goodGoals >= n * .25f, "level $level corners never go in")
        }
    }

    @Test fun playOnScreen() {
        val g = game
        SportScreen("rink", g, false, level = 1).use { v ->
            v.wait(900); v.shot("start"); v.wait(1200)
            v.press(.8f, .36f); v.wait(400); v.shot("aim"); v.wait(300); v.release(.8f, .36f); v.wait(250); v.shot("shot"); v.wait(900); v.shot("end"); v.wait(2200); v.shot("keep")
            v.press(.4f, .4f); v.wait(1500); v.shot("keep2"); v.release(.4f, .4f); v.wait(3000); v.shot("after")
        }
        SportScreen("rink", g, true, level = 6).use { v -> v.wait(2600); v.press(.3f, .33f); v.wait(500); v.shot("night"); v.release(.3f, .33f) }
        SportScreen("rink", g, false, level = 1).use { v -> v.store.setFriends(g.id, true); v.wait(2400); v.shot("two") }
        SportScreen("rink", g, false, 1280, 800, 1f, level = 4).use { it.wait(2200); it.shot("desk") }
        SportScreen("rink", g, true, 2340, 1080, 2.75f, level = 5).use { it.wait(2200); it.shot("side") }
        SportScreen("rink", g, false, 720, 1280, 2.1f, endless = true).use { it.wait(2200); it.shot("small") }
        for (i in 0..3) SportScreen("rink", g, i == 1, guide = true).use { v -> repeat(i) { v.tap(.6f, .74f); v.wait(500) }; v.wait(2100); v.shot("guide$i") }
    }
}
