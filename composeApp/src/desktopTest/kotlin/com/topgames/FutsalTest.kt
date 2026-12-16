package com.topgames

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import com.topgames.ui.games.drawFutsalBall
import com.topgames.ui.games.drawFutsalPlayer
import kotlin.test.*

class FutsalTest {
    /** Five-a-side is not in the catalogue yet: a hand-made entry, like the penalty game but with its own id and words. */
    private val game get() = GameCatalog500.byId("penalty_kick")!!.copy(id = "five_a_side_football", title = "Five-a-side", subtitle = "Pass, dribble and score on a small pitch")
    /** Plays a whole match with nobody touching the screen: the computer moves your players too, at [Futsal.MATES]. */
    internal fun play(s: FutsalState): FutsalState { val dt = 1f / 60f; var n = 0; while (!s.over && n < 60 * 600) { Futsal.step(s, dt); s.events.clear(); n++ }; return s }

    @Test fun matchesAreFairAndEnd() { val sb = StringBuilder(); var won = 0; var lostEarly = 0
        for (n in 1..30) for (seed in 1..3) { val s = play(Futsal.new(n, seed * 17, false)); assertTrue(s.over, "level $n ends"); if (Futsal.won(s)) won++ else if (n <= 5) lostEarly++; sb.append(" $n:${s.us}-${s.them}${if (s.golden) "g" else ""}") }
        println("futsal: $sb; won $won of 90, lost early $lostEarly"); assertTrue(lostEarly <= 3, "the first teams are gentle"); assertTrue(won in 25..85, "stronger teams win sometimes") }
    @Test fun goalsAndFlow() { var goals = 0; var shots = 0; var fouls = 0; repeat(6) { k -> val s = play(Futsal.new(10, k * 5 + 1, false)); goals += s.us + s.them; shots += s.shots; fouls += s.fouls }
        println("futsal: 6 matches, $goals goals, $shots shots, $fouls fouls"); assertTrue(goals in 12..120, "goals happen but not too many"); assertTrue(shots > goals) }
    @Test fun controls() { val s = Futsal.new(1, 3, false); s.pause = 0f; assertEquals(3, s.owner); val before = s.men[3].y; Futsal.steer(s, 0f, -1f); repeat(30) { Futsal.step(s, 1f / 60) }; assertTrue(s.men[3].y < before - .05f, "drag moves the player up")
        val mate = s.men[4]; assertTrue(Futsal.tap(s, mate.x, mate.y)); assertEquals(-1, s.owner, "the ball is passed"); assertEquals(4, s.aim, "aimed at the mate"); var got = -1; repeat(90) { Futsal.step(s, 1f / 60); if (got < 0 && s.owner >= 0) got = s.owner }; println("futsal after pass: first owner $got"); assertTrue(got == 4 || got == -1 || got in 5..9, "the pass arrives or is cut out")
        val q = Futsal.new(1, 4, false); q.pause = 0f; q.men[3].y = .35f; q.men[3].x = .5f; q.bx = .5f; q.by = .33f; repeat(3) { Futsal.step(q, 1f / 60) }; val us = q.us; Futsal.swipe(q, 0f, -1f, 1f); repeat(200) { Futsal.step(q, 1f / 60); if (q.us > us) return@repeat }; println("futsal shot test: ${q.us}-${q.them}, ball ${q.bx},${q.by}")
        val b = GameSaveJson.decodeFromString(FutsalState.serializer(), GameSaveJson.encodeToString(FutsalState.serializer(), s)); assertEquals(s, b) }
    @Test fun endlessLeague() { var s = Futsal.new(1, 9, true); var wins = 0; while (true) { play(s); if (!Futsal.won(s)) break; wins++; s = Futsal.nextMatch(s); if (wins > 30) break }; println("futsal league: $wins wins in a row"); assertTrue(wins >= 1) }

    @Test fun artSheet() = sheet("futsal_art", 2000, 900) { drawRect(Color(0xFF52AC50)); val dirs = listOf(0f to -1f, 0f to 1f, 1f to 0f, -1f to 0f, .7f to -.7f)
        for ((k, d) in dirs.withIndex()) { drawFutsalPlayer(Offset(150f + k * 260f, 400f), 300f, Color(0xFF2F6FE0), false, d.first, d.second, k * 1.3f, false, k + 2, false); drawFutsalPlayer(Offset(150f + k * 260f, 820f), 300f, Color(0xFFE8423A), k == 4, d.first, d.second, k * .7f + .5f, k == 2, k + 6, k == 3) }
        for (k in 0..2) drawFutsalBall(Offset(1500f + k * 160f, 300f), 60f, k * 1.5f) }
    @Test fun playOnScreen() { val g = game
        fun at(level: Int, t: Float, endless: Boolean = false): String { val s = Futsal.new(level, 41, endless); val dt = 1f / 60f; while (s.time < t && !s.over) { Futsal.step(s, dt); s.events.clear() }; return GameSaveJson.encodeToString(FutsalState.serializer(), s) }
        GameScreen("futsal", g, false).use { s -> s.wait(1500); s.shot("start"); s.drag(.5f, .6f, .5f, .45f, 1400) { s.shot("drag") }; s.wait(600); s.shot("run"); s.tap(.7f, .45f); s.wait(500); s.shot("pass"); s.drag(.5f, .7f, .52f, .4f, 120); s.wait(400); s.shot("shoot") }
        for ((n, t) in listOf(3 to 40f, 8 to 75f, 15 to 110f)) GameScreen("futsal", g, n == 8, level = n, save = at(n, t)).use { s -> s.wait(1200); s.shot("level$n"); s.wait(1500); s.shot("level${n}b") }
        GameScreen("futsal", g, false, endless = true, save = at(1, 60f, true)).use { s -> s.wait(900); s.shot("endless") }
        GameScreen("futsal", g, false, 1280, 800, 1f, level = 6, save = at(6, 60f)).use { it.wait(900); it.shot("desk") }
        GameScreen("futsal", g, true, 2340, 1080, 2.75f, level = 6, save = at(6, 60f)).use { it.wait(900); it.shot("side") }
        GameScreen("futsal", g, false, 720, 1280, 2.1f, level = 6, save = at(6, 60f)).use { it.wait(900); it.shot("small") }
        GameScreen("futsal", g, false, guide = true).use { for (p in 1..4) { it.wait(1900); it.shot("guide$p"); it.tap(.65f, .741f); it.wait(500) } }
    }
}
