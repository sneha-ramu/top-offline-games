package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.math.abs
import kotlin.test.*

class PianoRhythmTest {
    @Test fun songsAreReadable() {
        for ((i, s) in Piano.Songs.withIndex()) for (hands in listOf(false, true)) {
            val n = Piano.notes(s, hands); val bass = s.bass.split(" ").sumOf { it.substringAfter('-', "${s.bar}").toInt() }
            assertTrue(n.all { it.lane in 0..3 && it.pitch in Piano.LOW..Piano.HIGH + 2 }, s.name); assertTrue(n.zipWithNext().all { (a, b) -> b.at >= a.at })
            for (q in n.groupBy { it.at }.values) assertEquals(q.size, q.map { it.lane }.toSet().size, "${s.name}: two keys in one place at ${q[0].at}")
            for (l in 0..3) for ((a, b) in n.filter { it.lane == l }.zipWithNext()) assertTrue(b.at - a.at >= (if (a.long) a.len - .01f else minOf(a.len, s.beat.toFloat())), "${s.name}: keys lie over each other at ${a.at}")
            if (!hands) println("$i ${s.name}: ${n.size} notes, ${Piano.long(s).toInt()} steps (bass $bass), ${(Piano.long(s) / s.rate).toInt()} s, lanes ${(0..3).map { l -> n.count { it.lane == l } }}, long ${n.count { it.long }}")
        }
    }

    private fun perform(s: PianoState, late: Float, skip: Int = 0): PianoRun { val r = PianoRun(s); var t = 0; var idle = 0
        while (!r.done && t++ < 120 * 600) { r.step(1f / 120f); val n = r.notes.getOrNull(r.next); if (n != null && r.pos >= n.at + late * r.rate) { if (skip > 0 && n.id % skip == 0 && !r.waiting) { } else if (!r.waiting || ++idle > 60) { idle = 0; assertNotNull(r.tap(n.lane)) } } }; return r }

    @Test fun songsCanBePlayed() {
        for (level in 1..Piano.Songs.size * 2) { val r = perform(Piano.new(level, false, 0), 0f); assertTrue(r.done, "level $level"); assertEquals(0, r.waits); assertEquals(3, Piano.stars(r.toState(), r.notes.size)); assertTrue(r.perfect > r.notes.size * .9f, "level $level: ${r.perfect} of ${r.notes.size}") }
        val lazy = perform(Piano.new(3, false, 0), .12f, 4); assertTrue(lazy.done && lazy.waits > 3); println("a sleepy player: ${lazy.waits} waits, ${Piano.stars(lazy.toState(), lazy.notes.size)} stars")
        var s = Piano.new(1, true, 9); val seen = HashSet<Int>(); repeat(Piano.Songs.size) { seen += s.song; s = Piano.next(perform(s, 0f).toState()) }; assertEquals(Piano.Songs.size, seen.size)
    }

    @Test fun timingDoesNotDrift() { val r = PianoRun(Piano.new(1, false, 0)); val hit = ArrayList<Pair<Float, Float>>(); var t = 0f; while (!r.done) { r.step(1f / 120f); t += 1f / 120f; val n = r.notes.getOrNull(r.next); if (n != null && r.pos >= n.at) { hit += n.at to t; r.tap(n.lane) } }
        val gaps = hit.zipWithNext { a, b -> (b.second - a.second) / (b.first - a.first) }; assertTrue(gaps.max() - gaps.min() < .03f, "steps last ${gaps.min()}..${gaps.max()} s") }

    @Test fun savesInTheMiddle() { val r = PianoRun(Piano.new(4, false, 0)); while (r.next < 9) { r.step(1f / 120f); val n = r.notes[r.next]; if (r.pos >= n.at) r.tap(n.lane) }; val s = r.toState(); assertEquals(s, GameSaveJson.decodeFromString(PianoState.serializer(), GameSaveJson.encodeToString(PianoState.serializer(), s))); val b = PianoRun(s); assertEquals(9, b.next); assertTrue(b.pos < b.notes[9].at - b.song.beat * 3); assertNull(b.tap(0)); assertEquals(r.combo, b.combo) }

    @Test fun playOnScreen() {
        val g = GameCatalog500.byId("piano_tiles_rhythm")!!
        fun at(level: Int, n: Int, endless: Boolean = false) = GameSaveJson.encodeToString(PianoState.serializer(), Piano.new(level, endless, 5).copy(played = n, perfect = n, points = n * 4, combo = n))
        /** Plays along on the screen, reading the same notes. */
        fun GameScreen.play(s: PianoState, ms: Int, x: (Int) -> Float, y: Float) { val r = PianoRun(s); tap(x(0), y); var t = 0; var down = -1; while (t < ms) { r.step(.016f); wait(16); t += 16; if (down >= 0) { release(x(down), y); down = -1 }; val n = r.notes.getOrNull(r.next) ?: return; if (r.pos >= n.at) { r.tap(n.lane); press(x(n.lane), y); if (!n.long) down = n.lane } } }
        val up = { l: Int -> .14f + .24f * l }
        GameScreen("piano", g, false).use { s -> s.shot("start"); s.play(Piano.new(1, false, 0), 3300, up, .6f); s.shot("play"); s.wait(2600); s.shot("waits") }
        for ((l, n, d) in listOf(Triple(5, 2, false), Triple(16, 30, true), Triple(14, 20, false), Triple(26, 12, true))) GameScreen("piano$l", g, d, level = l, save = at(l, n)).use { s -> s.play(Piano.new(l, false, 5).copy(played = n), 2500, up, .6f); s.shot("play") }
        GameScreen("piano", g, false, level = 9).use { s -> s.tap(.2f, .94f); s.wait(500); s.shot("songs") }
        GameScreen("piano", g, false, 1280, 800, 1f, endless = true, level = 12).use { s -> s.tap(.6f, .5f); s.wait(1500); s.shot("desk") }
        GameScreen("piano", g, true, 2340, 1080, 2.75f, level = 8).use { s -> s.tap(.6f, .5f); s.wait(1300); s.shot("side") }
        GameScreen("piano", g, false, 720, 1280, 2.1f, level = 15).use { s -> s.tap(.5f, .5f); s.wait(1500); s.shot("small") }
        GameScreen("piano", g, false, guide = true).use { s -> s.wait(900); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .74f); s.wait(1400); s.shot("guide$i") } }
    }
}
