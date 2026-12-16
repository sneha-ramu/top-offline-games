package com.topgames

import androidx.compose.ui.input.key.Key
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*

class EchoTest {
    private val game get() = GameCatalog500.byId("color_cannon_blast")!!.copy(id = "echo_lights", title = "Echo Lights", subtitle = "Repeat the singing stones")
    private fun json(s: EchoState) = GameSaveJson.encodeToString(EchoState.serializer(), s)

    @Test fun rulesHold() {
        val s = Echo.new(3)
        // The row only grows: earlier stones never change, and no stone comes three times running.
        val long = s.copy(length = 40); val row = Echo.row(long)
        assertEquals(row.take(5), Echo.row(s.copy(length = 5)))
        assertTrue(row.windowed(3).none { it.toSet().size == 1 }); assertTrue(row.toSet().size == 4)
        assertEquals(6, Echo.new(10).pads); assertTrue(Echo.row(Echo.new(10).copy(length = 40)).toSet().size == 6)
        // A perfect player passes every level; speed rises gently and never below 300 ms.
        for (level in listOf(1, 4, 9, 10, 20, 31)) {
            var e = Echo.new(level); var rounds = 0
            while (!Echo.won(e)) { e = Echo.shown(e); for (p in Echo.row(e)) e = Echo.tap(e, p); assertEquals(3, e.phase); if (!Echo.won(e)) e = Echo.next(e); rounds++ }
            assertEquals(Echo.goal(level), e.length); assertEquals(3, Echo.stars(e)); assertTrue(Echo.step(e) >= 300)
        }
        assertTrue(Echo.step(Echo.new(1)) > Echo.step(Echo.new(20)))
        // A wrong stone is allowed and ends the run; taps while the row is shown do nothing.
        var w = Echo.new(1); assertSame(w, Echo.tap(w, 0)); w = Echo.shown(w)
        val bad = (Echo.stone(w, 0) + 1) % w.pads; w = Echo.tap(w, bad); assertTrue(Echo.lost(w)); assertEquals(bad, w.wrong)
        // Show again replays the row once, from the start.
        var r = Echo.shown(Echo.new(2)); r = Echo.tap(r, Echo.stone(r, 0)); r = Echo.replay(r); assertEquals(0, r.phase); assertEquals(0, r.input); assertEquals(0, r.replays); val again = Echo.shown(r); assertSame(again, Echo.replay(again))
        assertEquals(w, GameSaveJson.decodeFromString(EchoState.serializer(), json(w)))
        // Endless gives a replay back every five rounds and keeps the best.
        var e = Echo.endless(5); repeat(12) { e = Echo.shown(e); for (p in Echo.row(e)) e = Echo.tap(e, p); e = Echo.next(e) }
        assertEquals(14, e.length); assertEquals(2, e.replays); assertEquals(13, Echo.again(e, 9).best)
    }

    @Test fun echoOnScreen() {
        val g = game
        StepScreen("echo", g, false, level = 1).use { s -> s.wait(700); s.shot("showing"); s.wait(2600); s.shot("yourturn") }
        for (dark in listOf(false, true)) {
            val st = Echo.shown(Echo.new(if (dark) 12 else 3)).let { it.copy(length = 4) }
            StepScreen("echo", g, dark, level = if (dark) 12 else 3, save = json(st.copy(phase = 3, input = 4))).use { s -> s.wait(300); s.shot("matched") }
        }
        // Playing a row by keys: the stones answer, then the row grows.
        val st = Echo.new(1)
        StepScreen("echo", g, false, level = 1, save = json(st)).use { s ->
            s.wait(650 + Echo.step(st) * st.length + 400)
            for (p in Echo.row(st)) { s.key(listOf(Key.One, Key.Two, Key.Three, Key.Four)[p]); s.wait(150) }
            s.wait(200); s.shot("played"); s.wait(1200); s.shot("longer")
        }
        // A wrong stone in a level, then the run ends.
        StepScreen("echo", g, false, level = 2, save = json(Echo.new(2))).use { s ->
            val e = Echo.new(2); s.wait(650 + Echo.step(e) * e.length + 400); s.key(listOf(Key.One, Key.Two, Key.Three, Key.Four)[(Echo.stone(e, 0) + 1) % 4]); s.wait(900); s.shot("wrong"); s.wait(1800); s.shot("lost")
        }
        StepScreen("echo", g, true, level = 1, endless = true, save = json(Echo.endless(4).copy(length = 7, phase = 2, wrong = 3, best = 9))).use { s -> s.wait(2200); s.shot("endlessover") }
        StepScreen("echo", g, false, 1280, 800, 1f, level = 10).use { it.wait(1200); it.shot("desk") }
        StepScreen("echo", g, true, 2340, 1080, 2.75f, level = 10).use { it.wait(1200); it.shot("side") }
        StepScreen("echo", g, false, 720, 1280, 2.1f, level = 10).use { it.wait(1200); it.shot("small") }
        StepScreen("echo", g, false, guide = true).use { s -> for (p in 0..3) { s.wait(2600); s.shot("guide$p"); s.tap(.68f, .735f); s.wait(500) } }
    }
}
