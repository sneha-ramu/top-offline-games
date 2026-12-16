package com.topgames

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import com.topgames.ui.games.drawKabaddiPlayer
import kotlin.test.*

class KabaddiTest {
    /** Kabaddi Raid is not in the catalogue yet: a hand-made entry, like the penalty game but with its own id and words. */
    private val game get() = GameCatalog500.byId("penalty_kick")!!.copy(id = "kabaddi_raid", title = "Kabaddi Raid", subtitle = "Touch, run home, tackle together")
    /** A whole match with nobody touching the screen: your raider runs himself after a moment, and your defenders dive now and then. */
    internal fun play(s: KabaddiState, tackle: Boolean = true): KabaddiState { val dt = 1f / 60f; var n = 0
        while (!s.over && n < 60 * 900) { Kabaddi.step(s, dt); s.events.clear(); n++
            if (tackle && s.turn == 1 && s.phase == 1 && n % 6 == 0) { val r = s.men[s.raider]; val near = s.men.count { it.team == 0 && !it.out && (it.x - r.x) * (it.x - r.x) + (it.y - r.y) * (it.y - r.y) < .1f * .1f }; if (near >= 2 && s.dice.nextFloat() < .4f) Kabaddi.tackle(s) } }
        return s }

    @Test fun matchesAreFairAndEnd() { val sb = StringBuilder(); var won = 0; var lostEarly = 0
        for (n in 1..30) for (seed in 1..3) { val s = play(Kabaddi.new(n, seed * 19, false)); assertTrue(s.over, "level $n ends"); if (Kabaddi.won(s)) won++ else if (n <= 5) lostEarly++; if (seed == 1) sb.append(" $n:${s.us}-${s.them}") }
        println("kabaddi: $sb; won $won of 90, lost early $lostEarly"); assertTrue(lostEarly <= 4, "the first teams are gentle"); assertTrue(won in 25..85, "stronger teams win sometimes") }
    @Test fun raidRules() { val s = Kabaddi.new(1, 3, false); assertEquals(0, s.turn); repeat(80) { Kabaddi.step(s, 1f / 60) }; assertEquals(1, s.phase)
        var n = 0; var touched = false; while (n < 60 * 120 && !touched) { if (s.turn == 0 && s.phase == 1) { val r = s.men[s.raider]; val t = s.men.filter { it.team == 1 && !it.out }.minBy { (it.x - r.x) * (it.x - r.x) + (it.y - r.y) * (it.y - r.y) }; Kabaddi.steer(s, (t.x - r.x) * 8f, (t.y - r.y) * 8f) }; Kabaddi.step(s, 1f / 60); n++; touched = s.turn == 0 && s.phase == 1 && s.tags > 0 }
        assertTrue(touched, "a defender can be touched"); n = 0; while (s.phase == 1 && n < 900) { Kabaddi.steer(s, 0f, 1f); Kabaddi.step(s, 1f / 60); n++ }
        println("kabaddi raid: ${s.said} ${s.us}-${s.them}"); assertEquals(2, s.phase)
        val b = GameSaveJson.decodeFromString(KabaddiState.serializer(), GameSaveJson.encodeToString(KabaddiState.serializer(), s)); assertEquals(Kabaddi.copy(s).copy(men = mutableListOf()), b.copy(men = mutableListOf())); assertEquals(s.men, b.men) }
    @Test fun defenceRules() { val s = play(Kabaddi.new(1, 5, false), tackle = false); val q = Kabaddi.new(3, 8, false); var n = 0; while (q.turn == 0 && n < 6000) { Kabaddi.step(q, 1f / 60); n++ }; assertEquals(1, q.turn, "then they raid")
        while (q.phase != 1 && n < 9000) { Kabaddi.step(q, 1f / 60); n++ }; val a = q.active; assertTrue(a >= 0); val m = q.men[a]; val y0 = m.y; repeat(20) { Kabaddi.steer(q, 0f, -1f); Kabaddi.step(q, 1f / 60) }; assertTrue(q.men[a].y < y0, "your ringed defender moves")
        assertTrue(s.over) }
    @Test fun endlessLeague() { var s = Kabaddi.new(1, 9, true); var wins = 0; while (true) { play(s); if (!Kabaddi.won(s)) break; wins++; s = Kabaddi.nextMatch(s); if (wins > 30) break }; println("kabaddi league: $wins wins in a row"); assertTrue(wins >= 1) }

    @Test fun artSheet() = sheet("kabaddi_art", 2200, 900) { drawRect(Color(0xFFF08A3A)); val dirs = listOf(0f to -1f, 0f to 1f, 1f to 0f, -1f to 0f)
        for (p in 0..6) { val d = dirs[p % 4]; drawKabaddiPlayer(Offset(150f + p * 300f, 400f), 300f, Color(0xFF2F6FE0), d.first, d.second, p * 1.3f, p, p + 1, touched = p == 6); drawKabaddiPlayer(Offset(150f + p * 300f, 820f), 300f, Color(0xFFE8423A), dirs[(p + 1) % 4].first, dirs[(p + 1) % 4].second, p * .7f + .5f, p, p + 2) } }
    @Test fun playOnScreen() { val g = game
        fun at(level: Int, t: Float, turn: Int, endless: Boolean = false): String { val s = Kabaddi.new(level, 41, endless); val dt = 1f / 60f; var n = 0; while ((n < t * 60 || s.turn != turn || s.phase != 1 || s.time < 2.5f) && !s.over && n < 60 * 600) { Kabaddi.step(s, dt); s.events.clear(); n++ }; return GameSaveJson.encodeToString(KabaddiState.serializer(), s) }
        GameScreen("kabaddi", g, false).use { s -> s.wait(1500); s.shot("start"); s.drag(.5f, .7f, .55f, .5f, 1800) { s.shot("raid") }; s.wait(600); s.shot("raid2"); s.wait(3000); s.shot("after") }
        for ((n, t) in listOf(3 to 40f, 8 to 75f, 15 to 110f)) GameScreen("kabaddi", g, n == 8, level = n, save = at(n, t, if (n == 3) 1 else 0)).use { s -> s.wait(1600); s.shot("level$n"); s.tap(.5f, .5f); s.wait(900); s.shot("level${n}b") }
        GameScreen("kabaddi", g, false, endless = true, save = at(1, 60f, 1, true)).use { s -> s.wait(1500); s.shot("endless") }
        GameScreen("kabaddi", g, false, 1280, 800, 1f, level = 6, save = at(6, 60f, 0)).use { it.wait(1500); it.shot("desk") }
        GameScreen("kabaddi", g, true, 2340, 1080, 2.75f, level = 6, save = at(6, 60f, 1)).use { it.wait(1500); it.shot("side") }
        GameScreen("kabaddi", g, false, 720, 1280, 2.1f, level = 6, save = at(6, 60f, 0)).use { it.wait(1500); it.shot("small") }
        GameScreen("kabaddi", g, false, guide = true).use { for (p in 1..4) { it.wait(1900); it.shot("guide$p"); it.tap(.65f, .741f); it.wait(500) } }
    }
}
