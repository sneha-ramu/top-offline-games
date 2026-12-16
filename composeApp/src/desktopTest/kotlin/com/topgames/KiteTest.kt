package com.topgames

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import com.topgames.ui.games.drawKiteFlyer
import com.topgames.ui.games.drawKitePatang
import kotlin.test.*

class KiteTest {
    /** Kite Fighter is not in the catalogue yet: a hand-made entry, like the penalty game but with its own id and words. */
    private val game get() = GameCatalog500.byId("penalty_kick")!!.copy(id = "kite_fighter", title = "Kite Fighter", subtitle = "Cut the rival kites over the old city")
    /** A simple flyer: hold on, and swing across the nearest rival's string; [lazy] lets go while crossing now and then. */
    internal fun fly(s: KiteState, most: Float = 900f, lazy: Float = .1f): KiteState { val dt = 1f / 30f
        while (!s.over && s.time < most) { val me = s.me; val k = s.rivals.filter { it.rise >= 1f }.minByOrNull { (it.x - me.x) * (it.x - me.x) + (it.y - me.y) * (it.y - me.y) }
            if (k == null) Kite.hold(s, .5f, .45f) else { val mx = (k.ax + k.x) / 2; val my = (k.ay + k.y) / 2; val side = if (me.x < mx) 1f else -1f; if (s.dice.nextFloat() < lazy && k.duel > 0f) Kite.release(s) else if (k.duel > 0f) Kite.hold(s, me.x + kotlin.math.sin(s.time * 9f) * .2f, me.y - .12f) else Kite.hold(s, mx + side * .25f, my - .15f) }
            Kite.step(s, dt); s.events.clear(); if (s.drift.isNotEmpty() && s.dice.nextFloat() < .02f) s.drift.first().let { Kite.catch(s, it.x, it.y) } }
        return s }

    @Test fun everyLevelCanBeWon() { val sb = StringBuilder(); var lost = 0; var early = 0
        for (n in 1..30) for (seed in 1..3) { val s = fly(Kite.new(n, seed * 23, false)); val ok = Kite.won(s); if (!ok) { lost++; if (n <= 4) early++ }; if (seed == 1 || !ok) sb.append(" $n:${s.cuts}/${s.goal}/${s.time.toInt()}s/l${s.lost}") }
        println("kite: $sb; lost $lost of 90, early $early"); assertEquals(0, early, "the first levels are gentle"); assertTrue(lost <= 25, "most levels can be won") }
    @Test fun slackStringsLose() { var cut = 0; var lost = 0; repeat(4) { k -> val s = fly(Kite.new(12, k * 7 + 1, false), 300f, lazy = 1f); cut += s.cuts; lost += s.lost }; println("kite slack: cut $cut, lost $lost"); assertTrue(lost > 0, "letting go while crossing is risky") }
    @Test fun endlessGetsHard() { val w = (1..3).map { k -> val s = fly(Kite.new(1, k * 11, true), 1800f); s.cuts to s.time.toInt() }; println("kite endless $w"); assertTrue(w.all { it.first >= 5 }, "a good run"); assertTrue(w.all { it.second < 1800 }, "but it ends") }
    @Test fun rules() { val s = Kite.new(1, 5, false); assertEquals(3, s.goal); assertEquals(3, s.spares)
        val a = KiteFlyer(1, .2f, 1.4f, .8f, .4f); val b = KiteFlyer(2, .8f, 1.4f, .2f, .4f); assertNotNull(Kite.cross(a, b)); val c = KiteFlyer(3, .9f, 1.4f, .95f, .4f); assertNull(Kite.cross(a, c))
        repeat(60) { Kite.hold(s, .2f, .3f); Kite.step(s, 1f / 30) }; assertTrue(s.me.x < .45f && s.me.y < 1f, "the kite follows the finger: ${s.me.x},${s.me.y}"); assertTrue(s.me.taut > .4f, "holding pulls the string tight")
        s.drift += KiteFlyer(9, .5f, 1.4f, .5f, .6f, falling = true); assertTrue(Kite.catch(s, .52f, .61f)); assertEquals(1, s.caught)
        val q = GameSaveJson.decodeFromString(KiteState.serializer(), GameSaveJson.encodeToString(KiteState.serializer(), s)); assertEquals(s.me, q.me); assertEquals(s.cuts, q.cuts) }

    @Test fun artSheet() = sheet("kite_art", 2000, 800) { drawRect(Color(0xFF9AD4F7)); for (k in 0 until 8) drawKitePatang(Offset(130f + k * 240f, 230f), 200f, (k - 4) * 8f, k, k.toFloat()); for (k in 0..3) drawKiteFlyer(Offset(200f + k * 400f, 720f), 300f, (k - 1.5f) * .3f, k % 2 == 0, k.toFloat()) }
    @Test fun playOnScreen() { val g = game
        fun at(level: Int, t: Float, endless: Boolean = false): String { val s = fly(Kite.new(level, 41, endless), t); s.over = false; if (!endless) s.cuts = minOf(s.cuts, s.goal - 2); return GameSaveJson.encodeToString(KiteState.serializer(), s) }
        GameScreen("kite", g, false).use { s -> s.wait(1500); s.shot("start"); s.drag(.5f, .6f, .3f, .3f, 2200) { s.shot("fly") }; s.wait(800); s.shot("after") }
        for ((n, t) in listOf(3 to 25f, 8 to 40f, 15 to 60f)) GameScreen("kite", g, n == 8, level = n, save = at(n, t)).use { s -> s.wait(1500); s.shot("level$n"); s.drag(.5f, .5f, .7f, .25f, 1500); s.wait(400); s.shot("level${n}b") }
        GameScreen("kite", g, false, endless = true, save = at(1, 90f, true)).use { s -> s.wait(1500); s.shot("endless") }
        GameScreen("kite", g, false, 1280, 800, 1f, level = 6, save = at(6, 40f)).use { it.wait(1500); it.shot("desk") }
        GameScreen("kite", g, true, 2340, 1080, 2.75f, level = 6, save = at(6, 40f)).use { it.wait(1500); it.shot("side") }
        GameScreen("kite", g, false, 720, 1280, 2.1f, level = 6, save = at(6, 40f)).use { it.wait(1500); it.shot("small") }
        GameScreen("kite", g, false, guide = true).use { for (p in 1..4) { it.wait(1900); it.shot("guide$p"); it.tap(.65f, .741f); it.wait(500) } }
    }
}
