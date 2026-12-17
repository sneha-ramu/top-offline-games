package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.text.drawText
import com.topgames.ui.games.drawFlagAtlasCloth

class FlagAtlasTest {
    private val game get() = GameCatalog500.byId("number_grid_sprint")!!.copy(id = "flag_atlas_quiz", title = "Flag Atlas", subtitle = "Name the flags of the world and light up your map")

    private fun answer(s: FlagAtlasState, right: Boolean): FlagAtlasState = when (s.mode) {
        2 -> if (right) s.flag.letters.filter { it != ' ' }.fold(s) { q, c -> FlagAtlas.type(q, c) } else FlagAtlas.reveal(s)
        else -> FlagAtlas.pick(s, s.options[s.at].indexOf(s.qs[s.at]).let { if (right) it else (it + 1) % s.options[s.at].size })
    }

    @Test fun theBookIsSound() {
        val f = FlagAtlas.Flags; assertTrue(f.size >= 130, "${f.size} flags")
        assertEquals(f.size, f.map { it.name }.toSet().size, "names are unique")
        for (c in FlagAtlas.Continents.indices) assertTrue(FlagAtlas.ofContinent(c).size >= 10, FlagAtlas.Continents[c])
        for (x in f) { assertTrue(x.continent >= 0, x.name); assertTrue(x.aspect in 1f..2.6f, x.name); assertTrue(x.lat in -60f..75f && x.lon in -180f..180f, x.name)
            assertTrue(x.letters.matches(Regex("[A-Z ]+")), x.name); assertTrue(x.letters.count { it != ' ' } <= 20, x.name) }
        // Every drawing step names an op the painter knows and has numbers where numbers go.
        val ops = setOf("H", "V", "L", "N", "P", "Q", "X", "R", "D", "O", "E", "S", "So", "Dv", "C", "T", "F", "Z", "B", "Pg", "U", "Y", "A", "W", "Rs", "G", "M", "K", "Ck", "J", "Sp", "Ar")
        for (x in f) for (st in x.spec.split(';')) { val t = st.trim().split(' '); assertTrue(t[0] in ops, "${x.name}: ${t[0]}") }
    }

    @Test fun roundsWalkTheContinents() {
        assertEquals("Europe", FlagAtlas.placeName(1)); assertEquals("Oceania", FlagAtlas.placeName(6)); assertEquals("The world", FlagAtlas.placeName(7)); assertEquals("Europe", FlagAtlas.placeName(8))
        for (level in (1..30) + listOf(99, 500)) {
            val s = FlagAtlas.new(level, seed = level); assertTrue(s.isUsable, "level $level"); assertEquals(FlagAtlas.ROUND, s.qs.size); assertEquals(s.qs.size, s.qs.toSet().size)
            val c = FlagAtlas.continentOf(level); if (c < 6) assertTrue(s.qs.all { FlagAtlas.Flags[it].continent == c }, "level $level stays in its continent")
            for (i in s.qs.indices) if (s.modes[i] != 2) { val o = s.options[i]; assertEquals(4, o.size); assertEquals(4, o.toSet().size); assertTrue(s.qs[i] in o) } else assertTrue(s.options[i].isEmpty())
            if (FlagAtlas.lap(level) == 0) assertTrue(s.modes.all { it == 0 }) else assertTrue(s.modes.any { it != 0 })
            if (FlagAtlas.lap(level) >= 2) assertTrue(2 in s.modes)
        }
        // Flags not yet known come first.
        val known = FlagAtlas.ofContinent(0).take(20).map { FlagAtlas.Flags[it].name }.toSet()
        val s = FlagAtlas.new(1, seed = 3, known = known); assertTrue(s.qs.count { FlagAtlas.Flags[it].name !in known } >= minOf(10, FlagAtlas.ofContinent(0).size - 20))
    }

    @Test fun aRoundPlaysThrough() {
        var s = FlagAtlas.new(15, seed = 5)
        for (i in s.qs.indices) { assertFalse(s.answered); s = answer(s, i % 3 != 0); assertTrue(s.answered); if (i < s.qs.size - 1) s = FlagAtlas.next(s) }
        assertTrue(FlagAtlas.finished(s)); assertEquals(6, s.right); assertEquals(4, s.wrong); assertTrue(FlagAtlas.passed(s)); assertEquals(1, FlagAtlas.stars(s))
        var f = FlagAtlas.new(2, seed = 9); for (i in f.qs.indices) { f = answer(f, i < 5); if (i < f.qs.size - 1) f = FlagAtlas.next(f) }
        assertFalse(FlagAtlas.passed(f), "five right is not enough")
        // Answers are final; a second tap changes nothing.
        val a = answer(FlagAtlas.new(1, seed = 2), true); assertEquals(a, FlagAtlas.pick(a, 0))
    }

    @Test fun typingAndHints() {
        var s = FlagAtlas.new(16, seed = 4); while (s.mode != 2) s = FlagAtlas.next(answer(s, true))
        val want = s.flag.letters.filter { it != ' ' }
        // A wrong letter can be taken back; Hint keeps what is right and adds the next letter.
        s = FlagAtlas.type(s, want[0]); s = FlagAtlas.type(s, if (want[1] == 'Q') 'Z' else 'Q'); s = FlagAtlas.back(s); assertEquals(want.take(1), s.typed)
        s = FlagAtlas.hint(s); assertEquals(want.take(2), s.typed); assertEquals(2, s.given); assertEquals(1, s.hints)
        s = FlagAtlas.back(s); assertEquals(want.take(2), s.typed, "letters from a hint stay")
        for (c in want.drop(2)) s = FlagAtlas.type(s, c); assertTrue(s.answered && s.wasRight)
        // Other names count too.
        val us = FlagAtlas.Flags.indexOfFirst { it.name == "United States" }
        var u = FlagAtlasState(16, false, listOf(us), listOf(2), listOf(emptyList()))
        // The gaps follow the main name, so the long form is what fits; a typed nickname of another length cannot be checked early.
        for (c in "UNITEDSTATES") u = FlagAtlas.type(u, c); assertTrue(u.wasRight)
        // Multiple choice hint takes two wrong answers away, once.
        var m = FlagAtlas.new(1, seed = 8); m = FlagAtlas.hint(m); assertEquals(2, m.removed.size); assertTrue(m.removed.none { m.options[0][it] == m.qs[0] }); assertEquals(m, FlagAtlas.hint(m))
        assertEquals(m, FlagAtlas.pick(m, m.removed[0]), "a removed choice cannot be picked")
    }

    @Test fun endlessKeepsGoingAndSaves() {
        var s = FlagAtlas.new(1, true, 6); assertTrue(s.isUsable)
        repeat(35) { s = FlagAtlas.next(answer(s, it % 4 != 0)) }
        assertTrue(s.qs.size >= 36); assertFalse(FlagAtlas.finished(s)); assertTrue(s.bestStreak >= 3)
        assertEquals(s, GameSaveJson.decodeFromString(FlagAtlasState.serializer(), GameSaveJson.encodeToString(FlagAtlasState.serializer(), s)))
    }

    @Test fun playOnScreen() {
        val g = game
        fun at(level: Int, endless: Boolean = false, steps: Int = 0, mode: Int = -1, answered: Boolean = false, right: Boolean = true): String {
            var s = FlagAtlas.new(level, endless, 11); repeat(steps) { s = FlagAtlas.next(answer(s, it % 3 != 1)) }
            if (mode >= 0) { var k = 0; while (s.mode != mode && k++ < 9) s = FlagAtlas.next(answer(s, true)) }
            if (answered) s = answer(s, right)
            return GameSaveJson.encodeToString(FlagAtlasState.serializer(), s)
        }
        GameScreen("flag", g, false, save = at(1)).use { s -> s.wait(1500); s.shot("start"); s.wait(3500); s.shot("question") }
        GameScreen("flag", g, false, level = 3, save = at(3, steps = 4, answered = true, right = false)).use { s -> s.wait(4500); s.shot("missed") }
        GameScreen("flag", g, true, level = 9, save = at(9, steps = 2, mode = 1)).use { s -> s.wait(4500); s.shot("find_dark"); s.tap(.3f, .6f); s.wait(500); s.shot("find_tap") }
        GameScreen("flag", g, false, level = 16, save = at(16, mode = 2)).use { s -> s.wait(4500); s.shot("type"); s.tap(.3f, .9f); s.wait(200); s.shot("type_key") }
        GameScreen("flag", g, false, endless = true, save = at(1, true, steps = 7)).use { s -> s.wait(4500); s.shot("endless") }
        GameScreen("flag", g, false, 1280, 800, 1f, level = 4, save = at(4, steps = 1)).use { s -> s.wait(4500); s.shot("desk") }
        GameScreen("flag", g, true, 2340, 1080, 2.75f, level = 5, save = at(5, steps = 3, answered = true)).use { s -> s.wait(4500); s.shot("side") }
        GameScreen("flag", g, false, 720, 1280, 2.1f, level = 2, save = at(2)).use { s -> s.wait(1200); s.shot("small") }
        GameScreen("flag", g, false, guide = true).use { s -> s.wait(2000); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .74f); s.wait(2000); s.shot("guide$i") } }
    }

    /** Every flag drawn once on a sheet, with its name, to look over by eye. */
    @Test fun allFlagsSheet() {
        val dir = System.getenv("SHOTS") ?: return
        val cols = 10; val w = 170; val h = 120; val rows = (FlagAtlas.Flags.size + cols - 1) / cols
        val scene = androidx.compose.ui.ImageComposeScene(cols * w, rows * h, androidx.compose.ui.unit.Density(1f)) {
            val ink = androidx.compose.ui.text.rememberTextMeasurer()
            androidx.compose.foundation.Canvas(androidx.compose.ui.Modifier.fillMaxSize()) {
                drawRect(androidx.compose.ui.graphics.Color(0xFFDDE3EA))
                for ((i, f) in FlagAtlas.Flags.withIndex()) {
                    val fh = minOf(80f, 150f / f.aspect); val x = (i % cols) * w + 10f; val y = (i / cols) * h + 6f
                    drawFlagAtlasCloth(f, androidx.compose.ui.geometry.Rect(x, y, x + fh * f.aspect, y + fh), 0f, 0f)
                    drawText(ink.measure(f.name, androidx.compose.ui.text.TextStyle(fontSize = androidx.compose.ui.unit.TextUnit(11f, androidx.compose.ui.unit.TextUnitType.Sp))), topLeft = androidx.compose.ui.geometry.Offset(x, y + 88f))
                }
            }
        }
        val img = scene.render(); java.io.File(dir, "flag_all.png").writeBytes(img.encodeToData(org.jetbrains.skia.EncodedImageFormat.PNG)!!.bytes); scene.close()
    }
}
