package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import com.topgames.ui.games.ChickenCrossSave
import kotlin.test.*

class ChickenCrossTest {
    private val game get() = GameCatalog500.byId("color_cannon_blast")!!.copy(id = "chicken_road_2p", title = "Chicken Cross", subtitle = "Hop across roads and rivers, race a friend")

    /** Plays a whole run with computer chickens in every seat. Gives the run and how many seconds it took. */
    private fun botRun(s: ChickenCrossState, skill: Float, limit: Float = 400f): ChickenCrossRun {
        val run = ChickenCrossRun(s); run.started = true; val bots = run.birds.indices.map { ChickenCrossBot(it, skill, s.seed + it) }; val out = ArrayList<ChickenCrossHappening>()
        while (!run.over && run.time < limit) { out.clear(); run.step(1f / 120f, out); for (b in bots) b.step(run, 1f / 120f, out); if (s.mode == 0 && run.birds[0].dead >= 0) break }
        return run
    }

    @Test fun worldIsMadeTheSameEveryTime() {
        val a = ChickenCrossWorld(7, 3, false, 40); val b = ChickenCrossWorld(7, 3, false, 40)
        for (r in 0 until 120) { val la = a.lane(r); val lb = b.lane(r); assertEquals(la.kind, lb.kind); assertEquals(la.speed, lb.speed); assertContentEquals(la.items, lb.items); assertEquals(la.blocks, lb.blocks) }
        val kinds = (0 until 200).map { ChickenCrossWorld(11, 1, true, -1).lane(it).kind }.toSet(); assertEquals(4, kinds.size, "endless has every kind of row")
        val w = ChickenCrossWorld(3, 6, false, 58)
        for (r in 0 until 80) { val l = w.lane(r)
            if (l.kind == ChickenCrossKind.GRASS) assertTrue(l.blocks.size <= ChickenCrossRules.COLS - 4, "row $r too full of trees")
            if (l.kind == ChickenCrossKind.RIVER && l.speed > 0f) for (i in 0 until l.count) { val next = (i + 1) % l.count; val gap = (l.items[next * 2] - (l.items[i * 2] + l.len(i)) + l.period) % l.period; assertTrue(gap < 3.2f, "row $r gap $gap") }
            if (r >= 58) assertEquals(ChickenCrossKind.GRASS, l.kind, "past the finish is grass") }
        println((0 until 40).joinToString("") { when (w.lane(it).kind) { ChickenCrossKind.GRASS -> "g"; ChickenCrossKind.ROAD -> "r"; ChickenCrossKind.RIVER -> "~"; ChickenCrossKind.RAIL -> "#" } })
    }

    @Test fun aCarefulChickenCrossesTheLevels() {
        val out = ArrayList<String>(); var made = 0; var tries = 0
        for (level in listOf(1, 2, 4, 7, 10, 14)) for (seed in 1..3) { tries++
            val run = botRun(ChickenCrossRules.new(level, false, 0, seed), .97f); val b = run.birds[0]
            if (run.winner == 0) made++; out += "L$level/$seed:${if (run.winner == 0) "made it" else "${b.why} at ${b.best}/${run.finish}"} ${run.time.toInt()}s" }
        println(out.joinToString("\n")); assertTrue(made * 10 >= tries * 6, "a careful chicken made it only $made of $tries times")
    }

    @Test fun theHawkTakesADawdler() {
        val run = ChickenCrossRun(ChickenCrossRules.new(1, false, 0, 4)); val out = ArrayList<ChickenCrossHappening>()
        run.hop(0, 0, out); var t = 0
        while (!run.over && t++ < 120 * 60) run.step(1f / 120f, out)
        assertTrue(run.over); assertTrue(out.any { it.event == ChickenCrossEvent.LOST }); assertEquals(ChickenCrossEvent.HAWK, run.birds[0].why)
    }

    @Test fun treesBlockAndWaterSinks() {
        val run = ChickenCrossRun(ChickenCrossRules.new(5, false, 0, 9)); val out = ArrayList<ChickenCrossHappening>()
        // Find a grass row with a tree and stand under it.
        val row = (3 until 80).first { r -> run.world.lane(r).kind == ChickenCrossKind.GRASS && run.world.lane(r).blocks.isNotEmpty() && run.world.lane(r - 1).kind == ChickenCrossKind.GRASS }
        val col = run.world.lane(row).blocks.first(); val b = run.birds[0]; b.row = row - 1; b.x = col + .5f; b.cam = row - 4f
        run.hop(0, 0, out); assertEquals(ChickenCrossEvent.BUMP, out.last().event); assertEquals(row - 1, b.row)
        // And a river row: hop in where no log is.
        val river = (3 until 200).first { r -> run.world.lane(r).kind == ChickenCrossKind.RIVER && run.world.lane(r).speed > 0f }
        val lane = run.world.lane(river); var t = run.time; while (run.logUnder(lane, 4.5f, t + ChickenCrossRules.HOP) != null) t += .01f
        run.time = t; b.row = river - 1; b.x = 4.5f; b.cam = river - 4f; b.dead = -1f; out.clear()
        if (run.world.lane(river - 1).kind == ChickenCrossKind.GRASS && 4 in run.world.lane(river - 1).blocks) return
        run.hop(0, 0, out); repeat(30) { run.step(1f / 120f, out) }
        assertTrue(out.any { it.event == ChickenCrossEvent.SPLASH }, "hopping into open water sinks")
    }

    @Test fun racersComeBackAfterAFall() {
        val run = ChickenCrossRun(ChickenCrossRules.new(1, false, 2, 5)); run.started = true; val out = ArrayList<ChickenCrossHappening>()
        val b = run.birds[1]; val river = (3 until 200).first { r -> run.world.lane(r).kind == ChickenCrossKind.RIVER && run.world.lane(r).speed > 0f }
        val lane = run.world.lane(river); while (run.logUnder(lane, 4.5f, run.time) != null) run.time += .01f
        val field = (river - 1 downTo 0).first { run.world.lane(it).kind == ChickenCrossKind.GRASS }
        b.row = river; b.x = 4.5f; b.check = field; b.cam = river - 3f
        run.step(1f / 120f, out); assertTrue(out.any { it.event == ChickenCrossEvent.SPLASH && it.who == 1 }); assertFalse(run.over, "a race goes on")
        repeat((ChickenCrossRules.WAIT * 120).toInt() + 5) { run.step(1f / 120f, out) }
        assertTrue(out.any { it.event == ChickenCrossEvent.BACK && it.who == 1 }); assertEquals(field, b.row); assertTrue(b.dead < 0f)
    }

    @Test fun aRaceHasAWinner() {
        var wins = IntArray(2)
        for (seed in 1..4) { val run = botRun(ChickenCrossRules.new(1, false, 1, seed), .9f, 600f); assertTrue(run.over, "race $seed ended"); wins[run.winner]++ }
        println("race wins ${wins.toList()}")
        val strong = botRun(ChickenCrossRules.new(1, false, 1, 21).let { it }, .95f)
        assertTrue(strong.over)
    }

    @Test fun saveCarriesOn() {
        val run = ChickenCrossRun(ChickenCrossRules.new(3, false, 0, 8)); val out = ArrayList<ChickenCrossHappening>(); run.hop(0, 0, out); repeat(40) { run.step(1f / 120f, out) }
        val s = run.state(); val back = GameSaveJson.decodeFromString(ChickenCrossState.serializer(), GameSaveJson.encodeToString(ChickenCrossState.serializer(), s)); assertEquals(s, back); assertTrue(back.isUsable)
        val again = ChickenCrossRun(back); assertEquals(run.birds[0].row, again.birds[0].row); assertEquals(run.time, again.time)
    }

    @Test fun playOnScreen() {
        val g = game
        fun save(c: ChickenCrossSave) = GameSaveJson.encodeToString(ChickenCrossSave.serializer(), c)
        GameScreen("chick", g, false).use { s -> s.wait(400); s.shot("start"); s.tap(.5f, .5f); s.wait(500); s.tap(.5f, .5f); s.wait(350); s.tap(.5f, .5f); s.wait(120); s.shot("hop"); s.wait(1200); s.shot("road") }
        val mid = ChickenCrossRules.new(6, false, 0, 3).let { st -> val run = ChickenCrossRun(st); run.started = true; val bot = ChickenCrossBot(0, .97f, 3); val out = ArrayList<ChickenCrossHappening>(); while (run.birds[0].best < 14 && run.time < 60f && run.birds[0].dead < 0) { run.step(1f / 120f, out); bot.step(run, 1f / 120f, out) }; run.state() }
        GameScreen("chick6", g, false, level = 6, save = save(ChickenCrossSave(solo = mid))).use { s -> s.wait(300); s.shot("mid"); s.tap(.5f, .5f); s.wait(900); s.shot("go") }
        GameScreen("chick6", g, true, level = 6, save = save(ChickenCrossSave(solo = mid))).use { s -> s.wait(300); s.shot("night") }
        GameScreen("chick", g, true, endless = true).use { s -> s.wait(400); s.tap(.5f, .5f); s.wait(2500); s.shot("endless") }
        GameScreen("chickcpu", g, false, save = save(ChickenCrossSave(race = ChickenCrossRules.new(1, false, 1, 4), mode = 1))).use { s -> s.wait(400); s.shot("ready"); s.tap(.5f, .5f); s.wait(1500); s.shot("count"); s.wait(2600); s.tap(.5f, .5f); s.wait(200); s.tap(.5f, .5f); s.wait(1500); s.shot("race") }
        GameScreen("chick2p", g, false, save = save(ChickenCrossSave(race = ChickenCrossRules.new(1, false, 2, 4), mode = 2))).use { s -> s.wait(400); s.shot("ready"); s.tap(.5f, .6f); s.wait(3300); s.tap(.5f, .6f); s.wait(200); s.tap(.5f, .3f); s.wait(300); s.tap(.5f, .6f); s.wait(800); s.shot("race") }
        GameScreen("chick2p", g, true, 2340, 1080, 2.75f, save = save(ChickenCrossSave(race = ChickenCrossRules.new(1, false, 2, 4), mode = 2))).use { s -> s.wait(400); s.shot("side") }
        GameScreen("chick", g, false, 1280, 800, 1f, level = 9).use { s -> s.wait(400); s.shot("desk") }
        GameScreen("chick", g, false, 720, 1280, 2.1f, level = 3).use { s -> s.wait(400); s.shot("small") }
        GameScreen("chick", g, false, guide = true).use { s -> s.wait(1500); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .74f); s.wait(1400); s.shot("guide$i") } }
    }
}
