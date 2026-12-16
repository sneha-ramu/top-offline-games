package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.math.abs
import kotlin.test.*

class CrowdGateTest {
    /** Aims at the gate that gives most, with a slow hand, and lets the champion go when he is ready. [lazy]: only points straight ahead. */
    internal fun play(s: CrowdState, most: Float, lazy: Boolean = false, until: (CrowdState) -> Boolean): Float { var aim = 0f; var think = 0f; while (!until(s) && s.time < most) { think -= 1f / 60; if (think <= 0f) { think = .4f; val d = s.doors.filter { it.kind == 0 || it.wait <= 0f }.maxByOrNull { (if (it.kind == 0) it.n * 2f else 3f) - it.y * .1f - abs(it.move) * .15f }; aim = if (lazy || d == null) 0f else CrowdGate.doorX(d, s.time + (d.y - .6f) / CrowdGate.PACE).coerceIn(-4.2f, 4.2f) }
        s.aim += (aim - s.aim) * .08f; CrowdGate.step(s, 1f / 60, true); CrowdGate.champion(s); s.events.clear(); assertTrue(s.mine.n <= 620 && s.theirs.n <= 420); for (k in 0 until s.mine.n) assertTrue(abs(s.mine.x[k]) < 4.8f && s.mine.y[k] in 0f..23f) }; return s.time }
    @Test fun castlesFall() { val out = StringBuilder(); var lost = 0; for (n in 1..40) for (seed in 1..3) { val s = CrowdGate.new(n, seed * 91, false); val t = play(s, 400f) { it.castle <= 0f || it.base <= 0f }; if (s.castle > 0f) { lost++; assertTrue(n > 6, "castle $n must be easy: base ${s.base} castle ${s.castle} time $t") }; if (seed == 1) out.append(" $n:${t.toInt()}s/${s.base.toInt()}") }; println("crowd: seconds/home left$out; lost $lost of 120"); assertTrue(lost <= 8) }
    @Test fun evenAPoorAimWinsTheFirstOnes() { for (n in 1..3) { val s = CrowdGate.new(n, 5, false); play(s, 400f, true) { it.castle <= 0f || it.base <= 0f }; println("lazy $n: ${s.time.toInt()}s home ${s.base.toInt()} castle ${s.castle.toInt()}"); assertTrue(s.castle <= 0f) } }
    @Test fun endlessEndsSomewhere() { val s = CrowdGate.new(1, 8, true); play(s, 4000f) { it.base <= 0f || it.fort >= 60 }; println("crowd endless: castle ${s.fort} after ${(s.time / 60).toInt()} minutes, score ${s.score}"); assertTrue(s.fort > 8) }
    @Test fun gatesCountRight() { val s = CrowdGate.new(1, 1, false); s.doors = mutableListOf(CrowdDoor(0, 3, 0f, 5f, 9f), CrowdDoor(1, 10, 0f, 8f, 9f)); s.blocks.clear(); s.wave = 999f; s.mine.add(0f, 4f); repeat(20) { CrowdGate.step(s, 1f / 60, false) }; assertEquals(3, s.mine.n); repeat(60) { CrowdGate.step(s, 1f / 60, false) }; assertEquals(13, s.mine.n, "ten once, not ten for each")
        val b = GameSaveJson.decodeFromString(CrowdState.serializer(), GameSaveJson.encodeToString(CrowdState.serializer(), s)); assertEquals(s, b) }
    @Test fun aFullFieldIsCheap() { val s = CrowdGate.new(30, 2, false); while (s.mine.n < 600) s.mine.add((s.mine.n % 80) * .1f - 4f, 2f + s.mine.n / 80); while (s.theirs.n < 400) s.theirs.add((s.theirs.n % 80) * .1f - 4f, 13f + s.theirs.n / 80); val t = System.nanoTime(); repeat(120) { CrowdGate.step(s, 1f / 60, true); s.events.clear() }; println("crowd step ${(System.nanoTime() - t) / 120 / 1000} microseconds with a thousand runners") }

    @Test fun playOnScreen() {
        val g = GameCatalog500.byId("crowd_gate_rush")!!; fun save(n: Int, seed: Int = 4) = GameSaveJson.encodeToString(CrowdState.serializer(), CrowdGate.new(n, seed, false).also { it.castle *= .6f; it.base = 84f; it.charge = 88f; it.wave = 1.5f })
        GameScreen("crowd", g, false).use { s -> s.wait(700); s.shot("start"); s.press(.34f, .78f); s.wait(5200); s.shot("stream"); s.wait(4000); s.shot("stream2"); s.release(.34f, .78f) }
        for ((k, n) in listOf(3, 6, 8, 9).withIndex()) GameScreen("crowd", g, k % 2 == 1, level = n, save = save(n)).use { s -> s.wait(500); s.press(.5f, .78f); s.wait(5000); s.tap(.14f, .94f); s.press(.35f + k * .1f, .78f); s.wait(2600); s.shot("level$n") }
        GameScreen("crowd", g, false, level = 2, save = GameSaveJson.encodeToString(CrowdState.serializer(), CrowdGate.new(2, 4, false).also { it.castle = 4f })).use { s -> s.wait(500); s.press(.5f, .78f); repeat(40) { s.wait(160) }; s.shot("fall"); s.wait(400); s.shot("fall2") }
        GameScreen("crowd", g, false, 1280, 800, 1f, level = 5, save = save(5)).use { s -> s.wait(300); s.press(.6f, .7f); s.wait(6000); s.shot("desk") }
        GameScreen("crowd", g, true, 2340, 1080, 2.75f, level = 5, save = save(5)).use { s -> s.wait(300); s.press(.6f, .7f); s.wait(6000); s.shot("side") }
        GameScreen("crowd", g, false, 720, 1280, 2.1f, level = 5, save = save(5)).use { s -> s.wait(300); s.press(.6f, .7f); s.wait(6000); s.shot("small") }
        GameScreen("crowd", g, false, guide = true).use { for (p in 1..4) { it.wait(1900); it.shot("guide$p"); it.tap(.65f, .741f); it.wait(500) } }
    }
}
