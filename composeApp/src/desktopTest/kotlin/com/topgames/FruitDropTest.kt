package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.math.*
import kotlin.random.Random
import kotlin.test.*

class FruitDropTest {
    private fun settle(w: FruitWorld, melting: Boolean = true, most: Int = 60 * 12): Int { var n = 0; while (!w.asleep && n < most) { w.step(melting); n++ }; return n }
    private fun check(w: FruitWorld, where: String) {
        for (b in w.bodies) { assertTrue(b.x.isFinite() && b.y.isFinite(), where); assertTrue(b.x - b.r > -.006f && b.x + b.r < 1.006f && b.y + b.r < FruitDrop.DEEP + .006f, "$where: fruit ${b.kind} left the box at ${b.x}, ${b.y}") }
        for (i in w.bodies.indices) for (j in i + 1 until w.bodies.size) { val a = w.bodies[i]; val b = w.bodies[j]; val pen = a.r + b.r - hypot(a.x - b.x, a.y - b.y); assertTrue(pen < .02f, "$where: ${a.kind} and ${b.kind} overlap by $pen") }
    }

    @Test fun theBoxIsCalm() {
        // Fruit that may not melt, piled high: it has to come to rest, stay inside and not sink into each other.
        for (seed in 1..24) { val rng = Random(seed); val w = FruitWorld(emptyList()); var worst = 0
            repeat(22) { i -> val k = rng.nextInt(0, 8); w.add(FruitBody(i + 1, k, FruitDrop.clampX(rng.nextFloat(), k), FruitDrop.dropY(k), vy = .55f, age = 0f)); repeat(26) { w.step(false) } }; worst = settle(w, false); check(w, "pile $seed"); assertTrue(w.asleep, "pile $seed never rests")
            val before = w.list(); w.wake(); repeat(120) { w.step(false) }; val moved = before.maxOf { a -> w.bodies.first { it.id == a.id }.let { hypot(it.x - a.x, it.y - a.y) } }; println("pile $seed: rests after $worst steps, creeps ${"%.5f".format(moved)} in 2 s"); assertTrue(moved < .03f, "pile $seed creeps") }
        // Nothing hangs in the air: a fruit let go without any speed falls to the floor.
        val air = FruitWorld(listOf(FruitBody(1, 3, .5f, .3f))); settle(air); assertTrue(abs(air.bodies[0].y + air.bodies[0].r - FruitDrop.DEEP) < .004f, "hangs at ${air.bodies[0].y}")
        // A fast small fruit must not pass through a wall, the floor or a big fruit.
        for (v in listOf(3f, 6f, 12f)) { val w = FruitWorld(listOf(FruitBody(1, 10, .5f, FruitDrop.DEEP - .255f), FruitBody(2, 0, .5f, .1f, vy = v), FruitBody(3, 0, .1f, .3f, vx = -v), FruitBody(4, 0, .9f, .5f, vy = v))); settle(w, false); check(w, "speed $v"); assertTrue(w.bodies.size == 4) }
        // A ball set down on the floor with a push rolls without sliding for ever.
        val roll = FruitWorld(listOf(FruitBody(1, 6, .2f, FruitDrop.DEEP - .137f, vx = .4f))); repeat(20) { roll.step() }; val b = roll.bodies[0]; println("rolling: speed ${b.vx}, skin ${b.spin * b.r}"); assertTrue(abs(b.vx - b.spin * b.r) < .05f)
    }

    private fun aim(s: FruitDropState, w: FruitWorld, rng: Random): Float {
        val k = s.held; val r = FruitDrop.R[k]; fun top(x: Float): Pair<Float, FruitWorld.Body?> { var y = FruitDrop.DEEP - r; var on: FruitWorld.Body? = null; for (b in w.bodies) { val dx = abs(b.x - x); val d = b.r + r; if (dx < d) { val t = b.y - sqrt(d * d - dx * dx); if (t < y) { y = t; on = b } } }; return y to on }
        return (0..24).map { FruitDrop.clampX(it / 24f, k) }.distinct().maxBy { x -> val (y, on) = top(x); y * 1.2f + (if (on?.kind == k) 2f else if (on?.kind == k + 1) .35f else if (on != null && on.kind < k) -.5f else 0f) + (if (on != null && on.kind > k) (10 - on.kind) * .01f else 0f) - x * .15f + rng.nextFloat() * .05f }
    }
    private fun play(level: Int, seed: Int, endless: Boolean = false): FruitDropState {
        var s = FruitDrop.new(level, seed, endless); val w = FruitWorld(s.fruits); val rng = Random(seed); check(w, "start of $level")
        while (!FruitDrop.won(s) && !w.full && s.drops < 700) { s = FruitDrop.drop(s, w.list(), aim(s, w, rng)); w.add(s.fruits.last()); var n = 0; while (n < 45 || n < 240 && w.warning > 0f) { w.step(); w.melts.forEach { s = FruitDrop.melted(s, it.kind) }; n++; if (w.full) break } }
        val end = s.copy(fruits = w.list()); settle(w); check(w, "end of $level"); assertTrue(w.asleep, "level $level never rests"); return end
    }
    @Test fun levelsCanBeWon() {
        for (level in listOf(1, 4, 10, 17, 25, 31)) { val runs = (1..10).map { play(level, it) }; val won = runs.count(FruitDrop::won); val p = FruitDrop.plan(level); println("level $level: ${p.count} x ${p.goal}, start ${p.start}: won $won of 10, par ${runs[0].par}, drops ${runs.map { it.drops }}, stars ${runs.filter(FruitDrop::won).map(FruitDrop::stars)}"); if (level <= 3) assertTrue(won >= 9, "level $level") else assertTrue(won >= 3, "level $level") }
        println("endless scores ${(1..8).map { play(1, it, true).let { s -> "${s.score}/${s.top}" } }}")
    }
    @Test fun undoSaveAndSpeed() {
        var s = FruitDrop.new(8, 3); val a = s; s = FruitDrop.drop(s, s.fruits, .4f); val u = FruitDrop.undo(s)!!; assertEquals(a.held, u.held); assertEquals(a.next, u.next); assertEquals(a.fruits.map { it.id }, u.fruits.map { it.id })
        assertEquals(s, GameSaveJson.decodeFromString(FruitDropState.serializer(), GameSaveJson.encodeToString(FruitDropState.serializer(), s)))
        val w = FruitWorld(List(70) { FruitBody(it + 1, it % 5, (.1f + .8f * (it * .37f % 1f)), 1.1f - it * .02f) }); val t = System.nanoTime(); repeat(300) { w.wake(); w.step(false) }; println("70 fruits: ${(System.nanoTime() - t) / 300_000} us a frame")
    }

    @Test fun onScreen() {
        val g = GameCatalog500.byId("gravity_fruit_mix")!!; fun json(s: FruitDropState) = GameSaveJson.encodeToString(FruitDropState.serializer(), s)
        for (dark in listOf(false, true)) GameScreen("fruit", g, dark, level = if (dark) 8 else 1).use { s -> s.wait(900); s.shot("start"); for (x in listOf(.3f, .7f, .5f, .35f)) { s.tap(x, .5f); s.wait(if (x == .7f) 150 else 700); if (x == .7f) { s.shot("falling"); s.wait(600) } }; s.shot("few") }
        // A well filled box, played by the bot.
        var s0 = FruitDrop.new(10, 2); val w = FruitWorld(s0.fruits); val rng = Random(2); while (s0.drops < 62 && !FruitDrop.won(s0)) { s0 = FruitDrop.drop(s0, w.list(), aim(s0, w, rng)); w.add(s0.fruits.last()); repeat(60) { w.step(); w.melts.forEach { s0 = FruitDrop.melted(s0, it.kind) } } }; settle(w); s0 = s0.copy(fruits = w.list())
        GameScreen("fruit", g, level = 10, save = json(s0)).use { s -> s.wait(1200); s.shot("mid"); s.press(.6f, .5f); s.wait(300); s.shot("aim"); s.release(.6f, .5f); s.wait(900); s.tap(.36f, .945f); s.wait(200); s.shot("pick") }
        val two = FruitDropState(6, listOf(FruitBody(1, 6, .3f, 1.0f), FruitBody(2, 4, .72f, 1.07f), FruitBody(3, 8, .55f, .70f), FruitBody(4, 2, .93f, 1.1f), FruitBody(5, 6, .30f, .2f, vy = 1f, age = .5f)), 2, 1, 7, 2, made = 0, score = 260, nextId = 9, par = 40, top = 8)
        GameScreen("fruit", g, level = 6, save = json(two)).use { s -> s.wait(1); for (i in 1..6) { s.shot("melt$i"); s.wait(70) }; s.wait(900); s.shot("melted") }
        val full = s0.copy(fruits = s0.fruits + List(9) { FruitBody(900 + it, 5 + it % 3, .15f + .35f * (it % 3), .35f - .16f * (it / 3), age = 2f) })
        GameScreen("fruit", g, true, level = 10, save = json(full)).use { s -> s.wait(2200); s.shot("full"); s.wait(3500); s.shot("lost") }
        GameScreen("fruit", g, false, 1280, 800, 1f, endless = true, save = json(s0.copy(endless = true, goal = 0))).use { it.wait(1200); it.shot("desk") }
        GameScreen("fruit", g, true, 2340, 1080, 2.75f, level = 9).use { it.wait(1500); it.shot("side") }
        GameScreen("fruit", g, false, 720, 1280, 2.1f, level = 10, save = json(s0)).use { it.wait(1500); it.shot("small") }
        GameScreen("fruit", g, false, guide = true).use { s -> s.wait(700); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .745f); s.wait(if (i == 2) 1100 else 1250); s.shot("guide$i") } }
    }
}
