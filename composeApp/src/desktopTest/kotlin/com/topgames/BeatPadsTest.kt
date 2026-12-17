package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*

class BeatPadsTest {
    private val game get() = GameCatalog500.byId("bamboo_chimes_zen")!!.copy(id = "beat_maker_pads", title = "Beat Pads", subtitle = "Sixteen pads, a looping beat and grooves to learn")

    /** Copies a lesson step by step as a player would; hidden parts are found with Hint, one step at a time. */
    private fun copy(s0: BeatPadsState): BeatPadsState {
        var s = s0; var guard = 0
        while (!BeatPads.matches(s) && guard++ < 400) {
            val miss = BeatPads.wrongStep(s) ?: break
            if (miss.first in s.hidden) s = BeatPads.hint(s).first
            s = BeatPads.toggle(s, miss.first, miss.second)
        }
        return s
    }

    @Test fun everyLessonCanBeLearned() {
        for (level in (1..80) + listOf(150, 999, 5000)) {
            val s0 = BeatPads.new(level, seed = level); assertTrue(s0.isUsable, "level $level")
            assertTrue(s0.tracks.isNotEmpty() && s0.tracks.all { s0.target[it] != 0 }, "level $level has a real groove: ${s0.name}")
            assertTrue(0 !in s0.hidden, "the kick is never hidden"); assertTrue(s0.hidden.size * 2 <= s0.tracks.size)
            assertFalse(BeatPads.matches(s0)); assertEquals(0, BeatPads.progress(s0).first)
            val s = copy(s0); assertTrue(BeatPads.matches(s), "level $level (${s0.name}) not learned")
            assertTrue(s.tracks.all { BeatPads.on(s.target[it], 0) || s.target[it] != 0 })
        }
        assertEquals(16, BeatPads.handLessons)
        assertEquals(0, BeatPads.new(5).hidden.size); assertTrue(BeatPads.new(14).hidden.isNotEmpty())
        // Written lessons start gently: one or two parts, and grow to a whole band.
        assertEquals(1, BeatPads.new(1).tracks.size); assertTrue(BeatPads.new(16).tracks.size >= 6)
        assertEquals(setOf(0, 1, 2), (17..60).map { BeatPads.new(it).kit }.toSet(), "made lessons use every kit")
    }

    @Test fun playingIsFree() {
        var s = BeatPads.new(2)
        // Wrong steps are allowed and just count against, never blocked or undone.
        s = BeatPads.toggle(s, 0, 1); assertTrue(BeatPads.on(s.pattern[0], 1)); assertEquals(0, BeatPads.progress(s).first)
        s = BeatPads.toggle(s, 0, 0); s = BeatPads.toggle(s, 0, 8); assertEquals(1, BeatPads.progress(s).first)
        s = BeatPads.toggle(s, 0, 1); assertEquals(2, BeatPads.progress(s).first)
        // Pads off the lesson can be used too and never spoil it.
        s = BeatPads.toggle(s, 14, 3); s = BeatPads.toggle(s, 1, 4); s = BeatPads.toggle(s, 1, 12); assertTrue(BeatPads.matches(s))
        // Recording never takes a step away.
        val r = BeatPads.record(s, 0, 0); assertEquals(s, r)
        assertEquals(BeatPads.SLOWEST, BeatPads.tempo(s, -500).bpm); assertEquals(BeatPads.FASTEST, BeatPads.tempo(s, 500).bpm)
    }

    @Test fun hintsRevealOnlyOnTap() {
        var s = BeatPads.new(20); assertTrue(s.hidden.isNotEmpty()); val h = s.hidden.first()
        assertEquals(0, s.shown[h]); assertEquals(0, s.hints)
        // Get every written part right, then Hint shows one step of the hidden part.
        for (t in s.tracks - s.hidden.toSet()) s = s.copy(pattern = s.pattern.toMutableList().also { it[t] = s.target[t] })
        val (n, miss) = BeatPads.hint(s); assertNotNull(miss); assertEquals(1, n.hints); assertTrue(miss.first in s.hidden)
        assertEquals(1, (n.shown[miss.first]).countOneBits()); assertEquals(s.pattern, n.pattern, "hint never plays for you")
        assertEquals(3, BeatPads.stars(s)); assertEquals(1, BeatPads.stars(s.copy(hints = 9)))
    }

    @Test fun endlessAndSave() {
        val e = BeatPads.new(1, true, 4); assertTrue(e.isUsable); assertFalse(BeatPads.matches(e)); assertTrue(e.pattern.any { it != 0 })
        val s = BeatPads.toggle(BeatPads.new(14, seed = 3), 3, 5).copy(kit = 2, bpm = 120, selected = 9)
        assertEquals(s, GameSaveJson.decodeFromString(BeatPadsState.serializer(), GameSaveJson.encodeToString(BeatPadsState.serializer(), s)))
        val b = BeatPadsSaved("Beat 1", 1, 100, e.pattern)
        assertEquals(b, GameSaveJson.decodeFromString(BeatPadsSaved.serializer(), GameSaveJson.encodeToString(BeatPadsSaved.serializer(), b)))
        for (k in 0..2) for (p in 0 until 16) assertTrue(java.io.File("src/commonMain/composeResources/files/audio/" + BeatPads.file(k, p)).exists(), BeatPads.file(k, p))
    }

    @Test fun playOnScreen() {
        val g = game
        fun at(level: Int, endless: Boolean = false, steps: Int = 0, sel: Int = -1): String {
            var s = BeatPads.new(level, endless, 7); var n = 0
            while (n < steps) { val m = BeatPads.wrongStep(s) ?: break; if (m.first in s.hidden) break; s = BeatPads.toggle(s, m.first, m.second); n++ }
            if (sel >= 0) s = s.copy(selected = sel)
            return GameSaveJson.encodeToString(BeatPadsState.serializer(), s)
        }
        GameScreen("beat", g, false, save = at(2)).use { s -> s.wait(1500); s.shot("start"); s.wait(3500); s.shot("lesson") }
        GameScreen("beat", g, false, level = 3, save = at(3, steps = 7, sel = 3)).use { s -> s.wait(4500); s.tap(.3f, .5f); s.wait(90); s.shot("hit"); s.tap(.5f, .89f); s.wait(200); s.shot("step") }
        GameScreen("beat", g, true, level = 16, save = at(16, steps = 12, sel = 8)).use { s -> s.wait(4500); s.shot("band_dark") }
        GameScreen("beat", g, false, level = 20, save = at(20, steps = 30, sel = 1)).use { s -> s.wait(4500); s.shot("by_ear") }
        GameScreen("beat", g, false, endless = true, save = at(1, true)).use { s -> s.wait(4500); s.tap(.6f, .55f); s.wait(60); s.tap(.35f, .45f); s.wait(60); s.shot("jam") }
        GameScreen("beat", g, false, 1280, 800, 1f, level = 6, save = at(6, steps = 6)).use { s -> s.wait(4500); s.shot("desk") }
        GameScreen("beat", g, true, 2340, 1080, 2.75f, level = 9, save = at(9, steps = 9, sel = 9)).use { s -> s.wait(4500); s.shot("side") }
        GameScreen("beat", g, false, 720, 1280, 2.1f, level = 12, save = at(12, steps = 10)).use { s -> s.wait(1200); s.shot("small") }
        GameScreen("beat", g, false, guide = true).use { s -> s.wait(2000); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .74f); s.wait(2000); s.shot("guide$i") } }
    }
}
