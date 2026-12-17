package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.math.PI
import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.*

class CricketTest {
    /** A person: swings [steady] seconds off on average, into the widest gap he sees, and lifts the ball when runs are needed fast. */
    private fun face(s: CricketState, steady: Float, r: Random): CricketState {
        val d = Cricket.nextBall(s); val men = Cricket.fielders(s); val off = (r.nextFloat() + r.nextFloat() + r.nextFloat() - 1.5f) * 2f * steady
        var dir = 0f; var top = -1f; for (a in -100..100 step 10) { val w = a * PI.toFloat() / 180f; val gap = men.drop(2).minOf { abs(kotlin.math.atan2(it.x, it.z) - w) }; if (gap > top) { top = gap; dir = w } }
        val rate = if (s.endless) 1.4f else s.needed / s.ballsLeft.toFloat()
        val hit = Cricket.strike(s, d, d.timeAt(Cricket.MEET) - Cricket.SWING + off, dir, rate > 1.3f && r.nextFloat() < .6f, force = .6f + .4f * r.nextFloat())
        if (hit.speed == null) return Cricket.add(s, if (Cricket.bowled(d)) Cricket.OUT else 0)
        val p = Cricket.play(s, hit); return Cricket.add(s, if (p.ending == Ending.CAUGHT) Cricket.OUT else if (p.chance > .6f) (if (p.extraWorks) p.runs + 1 else Cricket.OUT) else p.runs)
    }
    private fun bowl(s: CricketState, r: Random, good: Boolean): CricketState {
        val style = if (good) r.nextInt(4) else 0; val bz = if (good) (if (r.nextInt(3) > 0) 1.5f else 6f) else 4f + r.nextFloat() * 4
        val d = Cricket.ownBall(s, style, if (good) .05f else .2f, bz, if (r.nextBoolean()) 1f else -1f, if (good) .85f else .5f); val c = Cricket.answer(s, d); val hit = Cricket.strike(s, d, c.swipe, c.dir, c.lofted, .3f, c.force)
        val t = Cricket.remember(s, d); if (hit.speed == null) return Cricket.add(t, if (Cricket.bowled(d)) Cricket.OUT else 0)
        val p = Cricket.play(s, hit); return Cricket.add(t, if (p.ending == Ending.CAUGHT) Cricket.OUT else p.runs)
    }

    @Test fun levelsCanBeWon() {
        var worst = ""
        for (level in listOf(1, 2, 3, 4, 5, 6, 7, 8, 10, 12, 13, 15, 16, 20, 25, 28, 30, 45, 60)) {
            val wins = (1..60).count { seed -> val r = Random(seed); var s = Cricket.new(level, seed, false); while (!Cricket.over(s)) s = if (s.bowling) bowl(s, r, true) else face(s, .035f, r); Cricket.won(s) }
            val s = Cricket.new(level, 1, false); println("level $level ${if (s.bowling) "bowl" else "bat"} overs ${s.overs} target ${s.target}: won $wins of 60")
            worst += if (wins < (if (level <= 3) 45 else 18)) "level $level won only $wins of 60. " else ""
        }
        assertEquals("", worst)
    }

    @Test fun everyBallHasAResultAndAllRunsHappen() {
        val all = HashMap<Int, Int>(); var total = 0
        for (steady in listOf(.02f, .04f, .07f)) { val seen = HashMap<Int, Int>(); var balls = 0; var innings = 0; var runs = 0
        repeat(80) { seed -> val r = Random(seed); var s = Cricket.new(1, seed, true); while (!Cricket.over(s) && s.balls < 60) { s = face(s, steady, r); seen[s.log.last()] = (seen[s.log.last()] ?: 0) + 1; balls++ }; innings++; runs += s.runs }
        println("$balls balls, steady $steady, ${runs / innings} an innings: " + seen.toSortedMap().map { "${it.key}: ${it.value * 100 / balls}%" }); seen.forEach { (k, v) -> all[k] = (all[k] ?: 0) + v }; total += balls }
        for (x in listOf(-1, 0, 1, 2, 4, 6)) assertTrue((all[x] ?: 0) > total / 200, "hardly ever $x")
    }

    @Test fun timingTellsTheTruth() {
        val s = Cricket.new(3, 5, false); val d = Cricket.nextBall(s); val t = d.timeAt(Cricket.MEET) - Cricket.SWING
        assertEquals(Timing.PERFECT, Cricket.strike(s, d, t, 0f, false).timing); assertEquals(Timing.MISS_EARLY, Cricket.strike(s, d, t - .3f, 0f, false).timing); assertEquals(Timing.MISS_LATE, Cricket.strike(s, d, t + .3f, 0f, false).timing)
        assertTrue(Cricket.strike(s, d, t - .12f, 0f, false).speed!!.x < 0, "early goes left"); assertTrue(Cricket.strike(s, d, t + .075f, 0f, false).speed!!.x > 0, "late goes right")
        assertEquals(Cricket.MEET, d.at(d.timeAt(Cricket.MEET)).z, .01f); assertEquals(Cricket.BALL, d.at(d.bounceAt).y, .01f)
        assertEquals(s, GameSaveJson.decodeFromString(CricketState.serializer(), GameSaveJson.encodeToString(CricketState.serializer(), s)))
    }

    private fun json(s: CricketState) = GameSaveJson.encodeToString(CricketState.serializer(), s)
    /** Waits for the ball and swipes at the right moment. [off] seconds late. */
    private fun SportScreen.face(s: CricketState, dx: Float, dy: Float, off: Float = 0f, before: (() -> Unit)? = null) {
        val d = Cricket.nextBall(s); tap(.5f, .5f); val ms = ((2.2f + d.timeAt(Cricket.MEET) - Cricket.SWING + off) * 1000).toInt() - 112 - 64
        val stop = ((2.2f + d.bounceAt * .6f) * 1000).toInt() - 112; wait(stop); before?.invoke(); wait(ms - stop); drag(.5f, .6f, .5f + dx, .6f + dy, 48)
    }

    @Test fun playOnScreen() {
        val g = GameCatalog500.byId("super_over_cricket")!!
        val s = (1..400).map { CricketState(6, it, overs = 2, wicketsAllowed = 4, target = 19, runs = 9, wickets = 1, balls = 6, log = listOf(1, 4, 0, -1, 2, 2)) }.first { x -> val d = Cricket.nextBall(x); val h = Cricket.strike(x, d, d.timeAt(Cricket.MEET) - Cricket.SWING, .3f, true); h.speed != null && Cricket.play(x, h).ending == Ending.SIX }
        SportScreen("cricket", g, false, level = 6, save = json(s)).use { v -> v.wait(500); v.shot("start"); v.shot("wait"); v.tap(.86f, .95f)
        }
        SportScreen("cricket", g, true, level = 6, save = json(s)).use { v -> v.wait(300); v.tap(.2f, .945f); v.face(s, .03f, -.10f) { v.shot("ball") }; v.shot("swing"); v.wait(60); v.shot("hit"); v.wait(350); v.shot("fly1"); v.wait(900); v.shot("fly2"); v.wait(1300); v.shot("fly3"); v.wait(900); v.shot("six") }
        SportScreen("cricket2", g, false, level = 6, save = json(s)).use { v -> v.wait(300); v.face(s, -.12f, -.03f, -.07f); v.wait(1200); v.shot("field1"); v.wait(1000); v.shot("field2"); v.wait(900); v.shot("field3"); v.wait(900); v.shot("field4"); v.wait(900); v.shot("field5") }
        val b = (1..400).map { s.copy(seed = it) }.first { Cricket.bowled(Cricket.nextBall(it)) }
        SportScreen("cricket3", g, false, level = 6, save = json(b)).use { v -> v.wait(300); v.tap(.5f, .5f); v.wait(1700); v.shot("jump"); v.wait(480); v.shot("release"); v.wait((Cricket.nextBall(b).timeAt(0f) * 1000).toInt() + 250); v.shot("bowled"); v.wait(350); v.shot("bowled2") }
        SportScreen("cricket4", g, false, level = 8, save = json(Cricket.new(8, 3, false))).use { v -> v.wait(500); v.shot("aim0"); v.drag(.5f, .7f, .53f, .62f) { v.shot("aim") }; v.wait(400); v.shot("pace"); v.tap(.5f, .5f); v.wait(900); v.shot("run"); v.wait(600); v.shot("bowl"); v.wait(500); v.shot("bowl2"); v.wait(500); v.shot("bowl3"); v.wait(900); v.shot("bowl4") }
        SportScreen("cricket", g, false, 1280, 800, 1f, endless = true).use { it.wait(700); it.shot("desk") }
        SportScreen("cricket", g, true, 2340, 1080, 2.75f, level = 5).use { it.wait(700); it.shot("side") }
        SportScreen("cricket", g, false, 720, 1280, 2.1f, level = 8).use { it.wait(700); it.shot("small") }
        for (i in 0..3) SportScreen("cricket", g, i == 1, guide = true).use { v -> repeat(i) { v.tap(.6f, .74f); v.wait(500) }; v.wait(1500); v.shot("guide$i") }
    }
}
