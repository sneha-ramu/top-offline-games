package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import com.topgames.ui.games.DuoSave
import kotlin.test.*

class KnifeDuelTest {
    private val game get() = GameCatalog500.byId("color_cannon_blast")!!.copy(id = "knife_duel_2p", title = "Knife Duel", subtitle = "Throw faster than your rival, never hit a knife")

    private fun round(s: KnifeDuelState, a: Float, b: Float, seed: Int): KnifeDuelRun {
        val run = KnifeDuelRun(s); val bots = listOf(KnifeDuelBot(0, a, seed), KnifeDuelBot(1, b, seed + 99)); val out = ArrayList<KnifeDuelHappening>()
        while (!run.over && run.time < 120f) { out.clear(); run.step(1f / 120f, out); for (bot in bots) bot.step(run, out) }
        return run
    }

    @Test fun bothPlayersFaceTheSameLog() {
        val run = KnifeDuelRun(KnifeDuelState(3, 2, 7, round = 4))
        for (k in 0 until 50) { val t = k * .37f; assertEquals(180f, KnifeDuelRun.apart(run.landing(0, t), run.landing(1, t)), .01f) }
        assertEquals(run.stuck[0], run.stuck[1], "the same knives start in both logs")
    }

    @Test fun aClashLosesTheRound() {
        val run = KnifeDuelRun(KnifeDuelState(1, 2, 3)); val out = ArrayList<KnifeDuelHappening>()
        while (!run.ready(0)) run.step(1f / 240f, out)
        run.stuck[0] += run.landing(0, run.time + KnifeDuelRules.FLY + 1f / 240f)
        run.throwKnife(0, out); repeat(40) { run.step(1f / 240f, out) }
        assertTrue(out.any { it.event == KnifeDuelEvent.CLASH && it.who == 0 }); assertEquals(1, run.winner); assertEquals(1, run.next().wins[1])
    }

    @Test fun theFirstToFillTheirLogWins() {
        val run = KnifeDuelRun(KnifeDuelState(1, 2, 5)); val out = ArrayList<KnifeDuelHappening>()
        while (!run.over && run.time < 30f) { if (run.ready(0)) { val a = run.landing(0, run.time + KnifeDuelRules.FLY); if (run.stuck[0].all { KnifeDuelRun.apart(it, a) > 30f }) run.throwKnife(0, out) }; run.step(1f / 240f, out) }
        assertEquals(0, run.winner); assertTrue(out.any { it.event == KnifeDuelEvent.CLEAR }); assertEquals(run.knives, run.stuck[0].size)
    }

    @Test fun sharperComputersWinMore() {
        var strong = 0; var n = 0
        for (r in 1..8) for (seed in 1..5) { val run = round(KnifeDuelState(2, 1, seed * 13, round = r), .3f, .95f, seed); assertTrue(run.over, "round $r seed $seed ended"); n++; if (run.winner == 1) strong++ }
        println("strong won $strong of $n"); assertTrue(strong * 10 >= n * 6)
        var even = 0; for (seed in 1..20) if (round(KnifeDuelState(1, 1, seed), .6f, .6f, seed).winner == 0) even++
        println("even match: $even of 20"); assertTrue(even in 3..17)
    }

    @Test fun aMatchGoesToFive() {
        var s = KnifeDuelState(1, 2, 9); var guard = 0
        while (s.wins.all { it < KnifeDuelRules.TO_WIN } && guard++ < 20) { val run = round(s, .7f, .7f, s.round); s = run.next() }
        assertTrue(s.wins.any { it == KnifeDuelRules.TO_WIN }); assertFalse(s.isUsable, "a finished match is not carried on")
        val mid = KnifeDuelState(4, 1, 2, round = 3, wins = listOf(1, 1)); assertEquals(mid, GameSaveJson.decodeFromString(KnifeDuelState.serializer(), GameSaveJson.encodeToString(KnifeDuelState.serializer(), mid)))
    }

    @Test fun playOnScreen() {
        val g = game
        fun save(d: DuoSave<KnifeDuelState>) = GameSaveJson.encodeToString(DuoSave.serializer(KnifeDuelState.serializer()), d)
        GameScreen("knife", g, false).use { s -> s.wait(400); s.shot("start"); s.tap(.5f, .7f); s.wait(900); s.tap(.5f, .7f); s.wait(40); s.shot("throw"); s.wait(500); s.tap(.5f, .7f); s.wait(600); s.tap(.5f, .7f); s.wait(700); s.shot("mid") }
        GameScreen("knife", g, true, level = 6, save = save(DuoSave(solo = KnifeDuelState(6, 1, 4, round = 5, wins = listOf(2, 2))))).use { s -> s.wait(300); s.tap(.5f, .7f); s.wait(1800); s.shot("night") }
        GameScreen("knife2p", g, false, save = save(DuoSave(duo = KnifeDuelState(1, 2, 4, round = 3, wins = listOf(1, 1)), two = true))).use { s -> s.wait(300); s.shot("ready"); s.tap(.5f, .7f); s.wait(900); s.tap(.5f, .3f); s.wait(300); s.tap(.5f, .7f); s.wait(250); s.tap(.5f, .3f); s.wait(500); s.shot("play") }
        GameScreen("knife2p", g, true, 2340, 1080, 2.75f, save = save(DuoSave(duo = KnifeDuelState(1, 2, 4), two = true))).use { s -> s.wait(400); s.shot("side") }
        GameScreen("knife", g, false, 1280, 800, 1f, level = 9).use { s -> s.wait(400); s.shot("desk") }
        GameScreen("knife", g, false, 720, 1280, 2.1f, level = 3).use { s -> s.wait(400); s.shot("small") }
        GameScreen("knife", g, false, guide = true).use { s -> s.wait(1500); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .74f); s.wait(1400); s.shot("guide$i") } }
    }
}
