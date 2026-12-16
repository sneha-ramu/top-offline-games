package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.math.abs
import kotlin.math.sin
import kotlin.test.*

class BrickBreakerTest {
    /** A player who runs after the lowest ball, a little off the middle, no faster than a hand can go. */
    private fun play(r: BrickRun, secs: Int, clumsy: Float = 0f): Float { var t = 0f
        while (!r.done && !r.over && t < secs) { if (r.resting) r.launch(); val b = r.balls.filter { it.vy > 0 }.maxByOrNull { it.y } ?: r.balls.first(); val to = b.x + sin(t * .9f) * r.width * (.36f + clumsy); r.move(r.bat + (to - r.bat).coerceIn(-.11f, .11f)); r.step(1f / 120f); t += 1f / 120f
            for (q in r.balls) { assertTrue(q.x in 0f..10f && q.y > 0f && q.x.isFinite(), "ball at ${q.x}, ${q.y}"); if (!q.stuck && q.y < 12.8f) for (k in r.bricks) if (k.hp > 0) assertFalse(q.x > k.x + .02f && q.x < k.x + .98f && q.y > k.y + .02f && q.y < k.y + Bricks.BH - .02f, "ball inside a brick") }
            r.events.clear() }
        return t }

    @Test fun everyPictureCanBeCleared() {
        val line = ArrayList<String>(); for (level in (1..40) + listOf(60, 120)) { val s = Bricks.new(level, false, 0); assertTrue(s.isUsable); val r = BrickRun(s); val t = play(r, 600); assertTrue(r.done, "level $level: ${r.left} bricks left after ${t.toInt()} s"); line += "$level ${Bricks.name(s)} ${r.bricks.size}b ${t.toInt()}s -${r.lost}" }; println(line.joinToString("\n")) }

    @Test fun picturesAreTenWide() { for (level in 1..60) { val w = Bricks.wall(Bricks.new(level, false, 0)); assertTrue(w.size in 25..120, "level $level has ${w.size}"); assertTrue(w.maxOf { it.row } < 13, "level $level too high") } }

    @Test fun endlessGoesOnAndEnds() { var s = Bricks.new(1, true, 44); repeat(12) { val r = BrickRun(s); play(r, 600); if (r.over) { println("the bot lost its last ball in picture ${s.wave}"); return }; assertTrue(r.done); s = Bricks.next(r.toState()) }; println("12 pictures, ${s.points} points"); val r = BrickRun(s); r.launch(); var t = 0; while (!r.over && t++ < 120 * 60) { r.move(if (r.balls[0].x > 5) 0f else 10f); r.step(1f / 120f) }; assertTrue(r.over) }

    @Test fun saveKeepsTheWall() { val r = BrickRun(Bricks.new(5, false, 0)); play(r, 12); val s = r.toState(); assertEquals(s, GameSaveJson.decodeFromString(BrickState.serializer(), GameSaveJson.encodeToString(BrickState.serializer(), s))); val b = BrickRun(s); assertEquals(r.left, b.left); assertTrue(b.resting); assertTrue(b.left < b.bricks.size) }

    @Test fun playOnScreen() {
        val g = GameCatalog500.byId("brick_breaker")!!
        fun after(level: Int, secs: Int, endless: Boolean = false): String { val r = BrickRun(Bricks.new(level, endless, 9)); play(r, secs); return GameSaveJson.encodeToString(BrickState.serializer(), r.toState().copy(bat = 5f)) }
        GameScreen("brick", g, false).use { s -> s.wait(900); s.shot("start"); s.drag(.5f, .7f, .4f, .7f, 300); s.wait(900); s.shot("play"); s.wait(2600); s.shot("later") }
        for (l in listOf(2, 6, 10, 18, 26)) GameScreen("brick$l", g, l == 10, level = l, save = if (l == 6 || l == 26) after(l, 14) else null).use { s -> s.drag(.5f, .7f, .55f, .7f, 300); s.wait(1100); s.shot("play") }
        GameScreen("brick", g, false, 1280, 800, 1f, endless = true, level = 12).use { s -> s.drag(.7f, .6f, .72f, .6f, 200); s.wait(1400); s.shot("desk") }
        GameScreen("brick", g, true, 2340, 1080, 2.75f, level = 11).use { s -> s.drag(.7f, .6f, .72f, .6f, 200); s.wait(1400); s.shot("side") }
        GameScreen("brick", g, false, 720, 1280, 2.1f, level = 15).use { s -> s.drag(.5f, .7f, .55f, .7f, 200); s.wait(1400); s.shot("small") }
        GameScreen("brick", g, false, guide = true).use { s -> s.wait(900); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .74f); s.wait(1300); s.shot("guide$i") } }
    }
}
