package com.topgames

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import com.topgames.ui.games.drawBladeFoe
import com.topgames.ui.games.drawBladeGem
import com.topgames.ui.games.drawBladeHero
import com.topgames.ui.games.drawBladeIcon
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.*

class BladeTest {
    /** A plain player: runs in a wide slow circle, steps away from the closest crowd, and takes the first weapon offered, else the first thing. */
    internal fun play(s: BladeState, most: Float, until: (BladeState) -> Boolean): Float? { val dt = 1f / 30f
        while (!until(s)) { if (s.time > most || s.lost) return null
            if (s.offer.isNotEmpty()) { val i = s.offer.indexOfFirst { it <= Blade.BOMB }.coerceAtLeast(0); Blade.pick(s, i); continue }
            val a = s.time * .45f; var ix = -sin(a); var iy = cos(a); var px = 0f; var py = 0f; val f = s.foes
            for (k in 0 until f.n) { val dx = s.x - f.x[k]; val dy = s.y - f.y[k]; val dd = dx * dx + dy * dy; if (dd < 4f) { px += dx / (dd + .2f); py += dy / (dd + .2f) } }
            ix += px * .6f; iy += py * .6f; val g = s.gems; var best = -1; var bd = 9f; for (k in 0 until g.n) { val dx = g.x[k] - s.x; val dy = g.y[k] - s.y; val dd = dx * dx + dy * dy; if (dd < bd) { bd = dd; best = k } }; if (best >= 0 && px * px + py * py < .5f) { ix += (g.x[best] - s.x) * .5f; iy += (g.y[best] - s.y) * .5f }; val l = sqrt(ix * ix + iy * iy).coerceAtLeast(.01f); Blade.step(s, dt, ix / l, iy / l); s.events.clear() }
        return s.time }

    @Test fun everyLevelCanBeSurvived() { val sb = StringBuilder(); var lost = 0
        for (n in 1..30) for (seed in 1..2) { val s = Blade.new(n, seed * 31, false); val t = play(s, 400f) { Blade.won(it) }; if (t == null) { lost++; assertTrue(n > 5, "level $n seed $seed is too hard (${s.time.toInt()}s)") }; if (seed == 1) sb.append(" $n:${s.time.toInt()}s/${s.kills}k/r${s.rank}/${if (t == null) "lost" else Blade.stars(s).toString() + "*"}") }
        println("blade: $sb; lost $lost of 60"); assertTrue(lost <= 10) }
    @Test fun endlessGetsHard() { val w = (1..4).map { k -> val s = Blade.new(1, k * 13, true); play(s, 1500f) { false }; s.time.toInt() }; println("blade endless seconds $w"); assertTrue(w.min() >= 150, "lasts a while"); assertTrue(w.max() < 1500, "but not for ever") }
    @Test fun crowdStaysCheap() { val s = Blade.new(30, 5, false); val t0 = System.nanoTime(); play(s, 240f) { it.time > 230f }; val ms = (System.nanoTime() - t0) / 1e6; println("blade: ${s.foes.n} on the field, ${"%.2f".format(ms / (s.time * 30))} ms a step"); assertTrue(s.foes.n >= 120, "a real swarm") }
    @Test fun rules() { val s = Blade.new(3, 7, false); assertEquals(Blade.KNIFE, s.gear.single().kind); s.xp = Blade.need(s) - 1; s.gems.add(s.x + .2f, s.y, 1); Blade.step(s, 1f / 60, 0f, 0f); assertEquals(2, s.rank); assertEquals(3, s.offer.size)
        val time = s.time; Blade.step(s, 1f / 60, 1f, 0f); assertEquals(time, s.time, "nothing moves while choosing"); val k = s.offer[0]; assertTrue(Blade.pick(s, 0)); assertNotNull(Blade.gear(s, k)); assertTrue(s.offer.isEmpty())
        s.hp = 0.5f; s.foes.add(Blade.GOLEM, s.x, s.y, 999f, 1); repeat(30) { Blade.step(s, 1f / 60, 0f, 0f) }; assertFalse(s.lost, "the first fall is forgiven"); assertFalse(s.spare); assertEquals(s.top, s.hp, 5f)
        val b = GameSaveJson.decodeFromString(BladeState.serializer(), GameSaveJson.encodeToString(BladeState.serializer(), s)); assertEquals(s.copy(), b.copy()); assertEquals(0, b.foes.n, "creatures are not saved") }

    @Test fun artSheet() = sheet("blade_art", 2000, 1400) { drawRect(Color(0xFF8FCB6A)); for (k in 0..3) { drawBladeHero(Offset(150f + k * 300f, 360f), 300f, k * .25f, k > 0, k == 2, k * .3f, cheer = k == 3) }
        for (k in 0..5) { drawBladeFoe(Offset(170f + k * 310f, 800f), 260f, k, .1f, false); drawBladeFoe(Offset(170f + k * 310f, 1100f), 260f, k, .6f, true) }
        for (k in 0..9) drawBladeIcon(Offset(1350f + (k % 3) * 200f, 140f + (k / 3) * 180f), 150f, k); for (w in listOf(1, 2, 5)) drawBladeGem(Offset(1300f + w * 100f, 1300f), 90f, w, 0f) }
    @Test fun playOnScreen() {
        val g = GameCatalog500.byId("shadow_blade_survival")!!; fun at(level: Int, endless: Boolean, t: Float, seed: Int = 41, more: (BladeState) -> Unit = {}): String { val s = Blade.new(level, seed, endless); play(s, t + 1f) { it.time >= t }; more(s); return GameSaveJson.encodeToString(BladeState.serializer(), s) }
        GameScreen("blade", g, false).use { s -> s.wait(700); s.shot("start"); s.drag(.5f, .6f, .62f, .5f, 900) { s.shot("drag") }; s.wait(900); s.shot("after") }
        for ((n, t) in listOf(2 to 40f, 6 to 80f, 12 to 120f)) GameScreen("blade", g, n == 6, level = n, save = at(n, false, t)).use { s -> s.drag(.5f, .55f, .4f, .62f, 2400); s.wait(400); s.shot("level$n") }
        GameScreen("blade", g, false, level = 4, save = at(4, false, 30f) { it.xp = Blade.need(it) - 1; it.gems.add(it.x + .1f, it.y, 1) }).use { s -> s.wait(900); s.shot("choose"); s.tap(.5f, .5f); s.wait(900); s.shot("chosen") }
        GameScreen("blade", g, false, endless = true, save = at(1, true, 200f)).use { s -> s.drag(.5f, .55f, .6f, .5f, 1500); s.shot("endless") }
        GameScreen("blade", g, false, 1280, 800, 1f, level = 8, save = at(8, false, 90f)).use { it.wait(1200); it.shot("desk") }
        GameScreen("blade", g, true, 2340, 1080, 2.75f, level = 8, save = at(8, false, 90f)).use { it.wait(1200); it.shot("side") }
        GameScreen("blade", g, false, 720, 1280, 2.1f, level = 8, save = at(8, false, 90f)).use { it.wait(1200); it.shot("small") }
        GameScreen("blade", g, false, guide = true).use { for (p in 1..4) { it.wait(1900); it.shot("guide$p"); it.tap(.65f, .741f); it.wait(500) } }
    }
}
