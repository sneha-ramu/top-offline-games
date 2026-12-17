package com.topgames

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.text.drawText
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import com.topgames.ui.games.drawPicRiddlePicture
import com.topgames.ui.games.picRiddleKnows
import kotlin.random.Random
import kotlin.test.*

class PicRiddleTest {
    private val game get() = GameCatalog500.byId("number_grid_sprint")!!.copy(id = "emoji_riddle_quiz", title = "Picture Riddles", subtitle = "Read the pictures, spell the word")

    /** Spells the answer with the tiles, as a player would. */
    private fun solve(s0: PicRiddleState): PicRiddleState {
        var s = s0
        for (c in s.r.letters) { val t = s.tiles.indices.first { s.tiles[it] == c && it !in s.slots }; s = PicRiddle.put(s, t) }
        return PicRiddle.check(s)
    }

    @Test fun theBookIsSound() {
        val all = PicRiddle.Riddles; assertTrue(all.size >= 200, "${all.size} riddles")
        assertEquals(all.size, all.map { it.answer }.toSet().size, "answers are unique")
        for (r in all) {
            assertTrue(r.answer.matches(Regex("[A-Z]+( [A-Z]+)*")), r.answer); assertTrue(r.letters.length in 4..16, r.answer)
            assertTrue(r.pictures.size in 1..4, r.answer); for (p in r.pictures) assertTrue(picRiddleKnows(p.substringBefore(':')), "${r.answer}: $p")
        }
        assertEquals(PicRiddle.Kinds.values.toSet(), all.map { it.kind }.toSet(), "every kind is used")
        assertTrue(all.count { it.kind == "Film-style title" } >= 25)
    }

    @Test fun everyRiddleCanBeSolved() {
        for (level in 1..PicRiddle.Riddles.size + 5) {
            val s = PicRiddle.new(level, seed = level); assertTrue(s.isUsable, "level $level")
            assertTrue(s.tiles.size >= s.r.letters.length + 2 && s.tiles.size <= 20, "${s.r.answer}: ${s.tiles.size} tiles")
            val done = solve(s); assertTrue(done.done, s.r.answer); assertEquals(3, PicRiddle.stars(done))
        }
        assertEquals(PicRiddle.riddleFor(1), PicRiddle.riddleFor(PicRiddle.Riddles.size + 1), "the riddles go round forever")
    }

    @Test fun lettersCanGoAnywhereAndComeBack() {
        var s = PicRiddle.new(1, seed = 3) // SUNFLOWER
        val wrongTile = s.tiles.indices.first { s.tiles[it] != 'S' }
        s = PicRiddle.put(s, wrongTile); assertEquals(wrongTile, s.slots[0], "any letter may go in any gap")
        s = PicRiddle.takeBack(s, 0); assertEquals(-1, s.slots[0])
        // Fill every gap wrongly: it counts a try and leaves the letters in place for the player.
        var w = s; for (g in w.slots.indices) { val t = w.tiles.indices.first { it !in w.slots && (w.tiles[it] != w.r.letters[g]) }.let { it }; w = PicRiddle.put(w, t) }
        val checked = PicRiddle.check(w); assertFalse(checked.done); assertEquals(1, checked.tries); assertEquals(w.slots, checked.slots)
        assertTrue(PicRiddle.clear(checked).slots.all { it == -1 })
    }

    @Test fun hintsWriteRightLetters() {
        var s = PicRiddle.new(11, seed = 4) // TIME FLIES
        s = PicRiddle.put(s, s.tiles.indices.first { s.tiles[it] != 'T' })
        s = PicRiddle.hint(s); assertEquals('T', s.tiles[s.slots[0]]); assertEquals(listOf(0), s.given); assertEquals(1, s.hints)
        assertEquals(s, PicRiddle.takeBack(s, 0), "a hinted letter stays")
        repeat(30) { s = PicRiddle.hint(s) }
        assertTrue(PicRiddle.isRight(s), s.spelled); assertEquals(1, PicRiddle.stars(PicRiddle.check(s)))
        // Shuffle keeps every placed letter where it was.
        var q = PicRiddle.new(20, seed = 2); q = PicRiddle.put(q, 3); q = PicRiddle.put(q, 5)
        val sh = PicRiddle.shuffle(q); assertEquals(q.spelled, sh.spelled); assertEquals(q.tiles.sorted(), sh.tiles.sorted())
    }

    @Test fun endlessAndSave() {
        var s = PicRiddle.new(1, true, 5); var seen = HashSet<Int>()
        repeat(40) { val d = solve(s); assertTrue(d.done); seen += d.riddle; s = PicRiddle.new(1, true, it + 9, d.solved, d.streak, d.riddle); assertNotEquals(d.riddle, s.riddle) }
        assertEquals(40, s.solved); assertTrue(seen.size > 20)
        val m = PicRiddle.hint(PicRiddle.put(PicRiddle.new(7, seed = 1), 2))
        assertEquals(m, GameSaveJson.decodeFromString(PicRiddleState.serializer(), GameSaveJson.encodeToString(PicRiddleState.serializer(), m)))
    }

    @Test fun playOnScreen() {
        val g = game
        fun at(level: Int, endless: Boolean = false, put: Int = 0, hint: Int = 0, wrong: Boolean = false): String {
            var s = PicRiddle.new(level, endless, 21)
            repeat(hint) { s = PicRiddle.hint(s) }
            repeat(put) { k -> val c = s.r.letters.getOrNull(s.slots.indexOf(-1)) ?: return@repeat; val t = s.tiles.indices.firstOrNull { s.tiles[it] == c && it !in s.slots } ?: return@repeat; s = PicRiddle.put(s, t) }
            if (wrong) { while (!s.full) s = PicRiddle.put(s, s.tiles.indices.first { it !in s.slots }); s = PicRiddle.check(s) }
            return GameSaveJson.encodeToString(PicRiddleState.serializer(), s)
        }
        GameScreen("pic", g, false, save = at(1)).use { s -> s.wait(1500); s.shot("start"); s.wait(3500); s.shot("riddle") }
        GameScreen("pic", g, false, level = 11, save = at(11, put = 4, hint = 1)).use { s -> s.wait(4500); s.shot("half") }
        GameScreen("pic", g, true, level = 30, save = at(30, put = 3)).use { s -> s.wait(4500); s.shot("dark") }
        GameScreen("pic", g, false, level = 5, save = at(5, wrong = true)).use { s -> s.wait(4500); s.shot("wrong") }
        GameScreen("pic", g, false, level = 2, save = at(2, put = 6)).use { s -> s.wait(4500); s.tap(.5f, .9f); s.wait(80); s.shot("solve_tap"); s.wait(900); s.shot("solved") }
        GameScreen("pic", g, false, endless = true, save = at(1, true, put = 2)).use { s -> s.wait(4500); s.shot("endless") }
        GameScreen("pic", g, false, 1280, 800, 1f, level = 70, save = at(70, put = 5)).use { s -> s.wait(4500); s.shot("desk") }
        GameScreen("pic", g, true, 2340, 1080, 2.75f, level = 170, save = at(170, put = 2)).use { s -> s.wait(4500); s.shot("side") }
        GameScreen("pic", g, false, 720, 1280, 2.1f, level = 165, save = at(165)).use { s -> s.wait(1200); s.shot("small") }
        GameScreen("pic", g, false, guide = true).use { s -> s.wait(2200); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .74f); s.wait(2200); s.shot("guide$i") } }
    }

    /** Every picture on one sheet with its name, to look over by eye. */
    @Test fun allPicturesSheet() {
        val dir = System.getenv("SHOTS") ?: return
        val names = PicRiddle.Riddles.flatMap { it.pictures }.toSortedSet().toList()
        val cols = 12; val w = 110; val rows = (names.size + cols - 1) / cols
        val scene = androidx.compose.ui.ImageComposeScene(cols * w, rows * w, androidx.compose.ui.unit.Density(1f)) {
            val ink = androidx.compose.ui.text.rememberTextMeasurer()
            androidx.compose.foundation.Canvas(androidx.compose.ui.Modifier.fillMaxSize()) {
                drawRect(androidx.compose.ui.graphics.Color(0xFFFFF8EE))
                for ((i, n) in names.withIndex()) { val x = (i % cols) * w.toFloat(); val y = (i / cols) * w.toFloat()
                    drawPicRiddlePicture(n.substringBefore(':'), n.substringAfter(':', "").ifEmpty { null }, androidx.compose.ui.geometry.Rect(x + 15f, y + 4f, x + 95f, y + 84f), ink)
                    drawText(ink.measure(n, androidx.compose.ui.text.TextStyle(fontSize = androidx.compose.ui.unit.TextUnit(11f, androidx.compose.ui.unit.TextUnitType.Sp))), topLeft = androidx.compose.ui.geometry.Offset(x + 8f, y + 88f)) }
            }
        }
        java.io.File(dir, "pic_all.png").writeBytes(scene.render().encodeToData(org.jetbrains.skia.EncodedImageFormat.PNG)!!.bytes); scene.close()
    }
}
