package com.topgames

import com.topgames.core.GameCatalog500
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*

class FoxHoundsTest {
    @Test fun rules() {
        val p = FoxPlace.start(); assertTrue(p.foxToMove); assertEquals(setOf(51, 53), p.legal().map { FoxHounds.to(it) }.toSet())
        p.make(51 * 64 + 60); val h = p.legal().map { FoxHounds.from(it) to FoxHounds.to(it) }.toSet(); assertEquals(7, h.size, "the edge hound has one step, the others two"); assertTrue(h.all { (a, b) -> b / 8 == a / 8 + 1 })
        // Shut in: fox in the corner with hounds around.
        val shut = FoxPlace(56, intArrayOf(49, 40, 3, 5), true); assertEquals(FoxEnd.HOUNDS, shut.ended())
        // Past every hound: the fox is away.
        assertEquals(FoxEnd.FOX, FoxPlace(26, intArrayOf(28, 30, 42, 44), false).ended())
        // Hounds that cannot move have lost.
        assertEquals(FoxEnd.FOX, FoxPlace(0, intArrayOf(57, 59, 61, 63), false).ended())
    }
    private fun game(seed: Int, fox: (FoxState) -> Int, hounds: (FoxState) -> Int): FoxEnd {
        var s = FoxState(1, seed = seed)
        while (true) { val p = FoxHounds.place(s.moves); p.ended()?.let { return it }; assertTrue(s.moves.size < 80, "a game never ends"); val m = if (p.foxToMove) fox(s) else hounds(s); assertTrue(m in p.legal()); s = FoxHounds.play(s, m) }
    }
    @Test fun goodHoundsAlwaysWin() {
        // The best hounds never let a fox through, however well it plays.
        val wins = (1..6).count { i -> game(i, { FoxHounds.think(it.copy(seed = i), 40) }, { FoxHounds.hint(it) }) == FoxEnd.HOUNDS }; println("best hounds win $wins of 6"); assertEquals(6, wins)
    }
    @Test fun levelsRiseGently() {
        val n = 30
        // Computer hounds: a careful fox gets away less often as the levels rise, but still sometimes.
        val got = listOf(1, 5, 11, 21, 31).associateWith { lv -> (1..n).count { i -> game(i, { FoxHounds.think(it.copy(seed = i * 31), 30) }, { FoxHounds.think(it.copy(seed = i), lv) }) == FoxEnd.FOX } }
        println("a careful fox gets away from hounds of level: $got")
        assertTrue(got.getValue(1) >= got.getValue(11) && got.getValue(11) >= got.getValue(31)); assertTrue(got.getValue(1) > got.getValue(21)); assertTrue(got.getValue(31) >= 2, "the fox can still win at high levels")
        // Computer fox: the higher fox gets away more often from the same middling hounds.
        val fox = listOf(1, 6, 12, 24).associateWith { lv -> (1..n).count { i -> game(i, { FoxHounds.think(it.copy(seed = i), lv) }, { FoxHounds.think(it.copy(seed = i * 17), 6) }) == FoxEnd.FOX } }
        println("a fox of level gets away from level 6 hounds: $fox"); assertTrue(fox.getValue(24) > fox.getValue(6) && fox.getValue(6) >= fox.getValue(1))
        // Higher hounds beat lower hounds against the same fox.
        for ((low, high) in listOf(2 to 6, 6 to 14, 14 to 26)) { val a = (1..n).count { i -> game(i, { FoxHounds.think(it.copy(seed = i), 20) }, { FoxHounds.think(it.copy(seed = i * 7), high) }) == FoxEnd.HOUNDS }; val b = (1..n).count { i -> game(i, { FoxHounds.think(it.copy(seed = i), 20) }, { FoxHounds.think(it.copy(seed = i * 7), low) }) == FoxEnd.HOUNDS }; println("hounds $high catch $a, hounds $low catch $b of $n"); assertTrue(a >= b) }
        for (lv in listOf(1, 30)) { val t = System.nanoTime(); FoxHounds.think(FoxState(lv, listOf(60 + 64 * 51)), lv); FoxHounds.hint(FoxState(lv)); println("level $lv answers in ${(System.nanoTime() - t) / 1_000_000} ms") }
    }
    @Test fun undoAndSave() {
        var s = FoxState(1, seed = 2); repeat(5) { s = FoxHounds.play(s, FoxHounds.think(s, 4)) }; assertEquals(4, FoxHounds.undo(s).moves.size); assertEquals(3, FoxHounds.undo(s.copy(fox = false)).moves.size)
        assertEquals(s, GameSaveJson.decodeFromString(FoxState.serializer(), GameSaveJson.encodeToString(FoxState.serializer(), s)))
    }
}

class FoxHoundsScreenTest {
    private val g = GameCatalog500.byId("chess_bot")!!.copy(id = "fox_hounds", title = "Fox & Hounds", subtitle = "One clever fox, four patient hounds")
    private fun json(s: FoxState) = GameSaveJson.encodeToString(FoxState.serializer(), s)
    private fun GameScreen.hit(s: Int, turned: Boolean = false) { val r = duelBoard("Fox and hounds board"); val sp = com.topgames.ui.games.FoxSpace(r.width, turned); val p = sp.mid(s); duelTap(androidx.compose.ui.geometry.Offset(r.left + p.x, r.top + p.y)) }
    private val middle by lazy { (1..9).fold(FoxState(3, seed = 4)) { x, i -> FoxHounds.play(x, FoxHounds.think(x, if (i % 2 == 0) 3 else 12)) } }

    @Test fun start() = GameScreen("fox", g, level = 1).use { s -> s.wait(300); s.shot("enter"); s.wait(900); s.shot("start"); s.hit(60); s.wait(300); s.shot("chosen"); s.hit(51); s.wait(120); s.shot("slide"); repeat(40) { s.wait(64); Thread.sleep(10) }; s.shot("reply") }
    @Test fun middle() { for (dark in listOf(false, true)) GameScreen("fox", g, dark, level = 3, save = json(middle)).use { s -> s.wait(600); s.shot("middle") } }
    @Test fun hounds() = GameScreen("fox", g, level = 2).use { s -> s.wait(300); repeat(40) { s.wait(64); Thread.sleep(10) }; s.shot("hounds") }
    @Test fun caught() { val st = FoxState(3, listOf(60 + 64 * 51, 1 + 64 * 10, 51 + 64 * 42, 3 + 64 * 12, 42 + 64 * 49, 5 + 64 * 14, 49 + 64 * 56, 7 + 64 * 15), seed = 3); GameScreen("fox", g, level = 3, save = json(st)).use { s -> s.wait(500); s.shot("corner") } }
    @Test fun sizes() {
        val save = json(middle); GameScreen("fox", g, false, 1280, 800, 1f, level = 3, save = save).use { it.wait(600); it.shot("desk") }
        GameScreen("fox", g, true, 2340, 1080, 2.75f, level = 3, save = save).use { it.wait(600); it.shot("side") }; GameScreen("fox", g, false, 720, 1280, 2.1f, level = 3, save = save).use { it.wait(600); it.shot("small") }
    }
    @Test fun guide() = GameScreen("fox", g, guide = true).use { s -> s.wait(1500); s.shot("guide1"); for (i in 2..4) { s.tap(.63f, .741f); s.wait(2200); s.shot("guide$i") } }
    @Test fun cover() = eastCovers("fox", g)
}
