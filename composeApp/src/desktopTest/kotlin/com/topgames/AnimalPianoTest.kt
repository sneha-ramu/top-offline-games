package com.topgames

import androidx.compose.ui.unit.Density
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.*

class AnimalPianoTest {
    private val game get() = GameCatalog500.byId("penalty_kick")!!.copy(id = "kids_animal_piano", title = "Animal Piano", subtitle = "Tap the keys and the animals sing")

    @Test fun songsFitTheKeys() {
        assertEquals(8, TotPiano.Songs.size)
        for (s in TotPiano.Songs) { assertTrue(s.notes.all { it in 0 until TotPiano.KEYS }, s.name); assertEquals(s.notes.size, s.phrases.last()); assertTrue(s.phrases.toList().zipWithNext().all { (a, b) -> b > a }) }
        assertTrue(TotPiano.Songs.map { it.notes.size }.zipWithNext().count { (a, b) -> b >= a } >= 4, "mostly shortest first")
        assertEquals(listOf(2, 1, 0, 2, 1, 0), TotPiano.Songs[0].notes.take(6).toList(), "hot cross buns: E D C")
        for (k in 0 until 8) assertTrue(File("src/commonMain/composeResources/files/audio/tot_key_${TotPiano.Midi[k]}.wav").exists())
    }

    @Test fun aChildPlaysEverySong() {
        for (level in 1..8) {
            var s = TotPiano.new(level); var wrong = 0
            while (!TotPiano.finished(s)) { val want = TotPiano.nextKey(s)
                // A small child taps a wrong key now and then: it sings but the song waits.
                if (s.played % 5 == 3) { val (n, ok) = TotPiano.press(s, (want + 1) % 8); assertFalse(ok); assertEquals(s.at, n.at); s = n; wrong++ }
                val (n, ok) = TotPiano.press(s, want); assertTrue(ok); s = n }
            assertEquals(TotPiano.Songs[s.song].notes.size + wrong, s.played); assertEquals(-1, TotPiano.nextKey(s)); assertNull(TotPiano.hint(s))
        }
    }

    @Test fun freePlayAndEndless() {
        var s = TotPiano.new(3).copy(free = true); repeat(20) { s = TotPiano.press(s, it % 8).first }; assertEquals(0, s.at); assertEquals(20, s.played); assertFalse(TotPiano.finished(s))
        s = s.copy(free = false); assertEquals(TotPiano.Songs[2].notes[0], TotPiano.nextKey(s))
        var e = TotPiano.new(1, true, 8, 0)
        repeat(6) { k -> assertTrue(e.song in TotPiano.songsFor(0)); while (!TotPiano.finished(e)) e = TotPiano.press(e, TotPiano.nextKey(e)).first; val was = e.song; e = TotPiano.next(e, 30 + k); assertNotEquals(was, e.song); assertEquals(k + 1, e.done) }
        e = TotPiano.pick(e, 6); assertEquals(6, e.song); assertEquals(0, e.at)
        e = TotPiano.press(e, TotPiano.nextKey(e)).first.copy(voices = true)
        assertEquals(e, GameSaveJson.decodeFromString(TotPianoState.serializer(), GameSaveJson.encodeToString(TotPianoState.serializer(), e)))
    }

    @Test fun playOnScreen() {
        val g = game
        fun at(level: Int, notes: Int, endless: Boolean = false, free: Boolean = false, voices: Boolean = false): String {
            var s = TotPiano.new(level, endless, 4); repeat(notes) { s = TotPiano.press(s, TotPiano.nextKey(s)).first }
            return GameSaveJson.encodeToString(TotPianoState.serializer(), s.copy(free = free, voices = voices))
        }
        GameScreen("piano", g, false).use { s -> s.wait(500); s.shot("start"); s.tap(.3f, .74f); s.wait(150); s.shot("press"); s.tap(.16f, .74f); s.tap(.42f, .74f); s.wait(200); s.shot("notes") }
        GameScreen("piano3", g, false, level = 3, save = at(3, 9)).use { s -> s.wait(300); s.shot("mid") }
        GameScreen("piano5", g, true, level = 5, save = at(5, 11)).use { s -> s.wait(300); s.shot("dark") }
        // The last note of the song: tap its key (keys sit about a tenth of the screen apart) and see the bow.
        val last = TotPiano.new(1, false, 4).let { var st = it; repeat(16) { st = TotPiano.press(st, TotPiano.nextKey(st)).first }; TotPiano.nextKey(st) }
        GameScreen("piano1", g, false, level = 1, save = at(1, 16)).use { s -> s.wait(300); s.shot("last"); s.tap(.15f + .097f * last, .74f); s.wait(250); s.shot("party"); s.wait(500); s.shot("party2") }
        GameScreen("piano", g, true, level = 2, save = at(2, 0, free = true)).use { s -> s.wait(300); for (x in listOf(.15f, .44f, .34f, .54f, .83f)) s.tap(x, .74f); s.wait(100); s.shot("tune") }
        GameScreen("piano", g, false, endless = true, save = at(1, 4, true)).use { s -> s.wait(300); s.shot("endless") }
        GameScreen("piano", g, false, level = 2, save = at(2, 0, free = true, voices = true)).use { s -> s.wait(300); s.shot("free") }
        GameScreen("piano", g, false, 1280, 800, 1f, level = 7, save = at(7, 5)).use { s -> s.wait(300); s.shot("desk") }
        GameScreen("piano", g, true, 2340, 1080, 2.75f, level = 6, save = at(6, 4)).use { s -> s.wait(300); s.shot("side") }
        GameScreen("piano", g, false, 720, 1280, 2.1f, level = 2, save = at(2, 3)).use { s -> s.wait(300); s.shot("small") }
        GameScreen("piano", g, false, guide = true).use { s -> s.wait(1500); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .74f); s.wait(1700); s.shot("guide$i") } }
        val dir = System.getenv("SHOTS") ?: return
        val scene = androidx.compose.ui.ImageComposeScene(1200, 290, Density(1f)) { com.topgames.ui.CoverSheet(listOf(g)) }
        repeat(4) { scene.render(it * 100_000_000L) }; File(dir, "piano_cover.png").writeBytes(scene.render(500_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes); scene.close()
    }
}
