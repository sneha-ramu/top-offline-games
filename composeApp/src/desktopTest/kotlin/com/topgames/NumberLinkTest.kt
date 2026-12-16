package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.random.Random
import kotlin.test.*

class NumberLinkTest {
    @Test fun chainsFollowTheRules() {
        val s = NumberLinkState(1, List(35) { LinkBead(it + 1, if (it < 5) listOf(1, 1, 2, 4, 3)[it] else 8 + it % 5 + 5 * (it / 5 % 2)) }, goal = 20, nextId = 100)
        assertNull(NumberLink.link(s, listOf(0))); assertNull(NumberLink.link(s, listOf(1, 2))); assertNull(NumberLink.link(s, listOf(0, 1, 3))); assertNull(NumberLink.link(s, listOf(0, 1, 0)))
        val m = assertNotNull(NumberLink.link(s, listOf(0, 1, 2))); assertEquals(3, m.made.power); assertEquals(8, m.points); assertEquals(m.made.id, m.state.board[2].id)
        assertEquals(s.board, NumberLink.undo(m.state)!!.board)
        assertEquals(m.state, GameSaveJson.decodeFromString(NumberLinkState.serializer(), GameSaveJson.encodeToString(NumberLinkState.serializer(), m.state)))
    }

    @Test fun thereIsAlwaysAPair() {
        for (seed in 1..6) { var s = NumberLink.new(1, seed, true); val rng = Random(seed); var raised = 0
            repeat(if (seed == 1) 900 else 300) { assertTrue(NumberLink.hasPair(s.board, s.cols), "no pair"); assertEquals(s.board.size, s.board.map { it.id }.distinct().size)
                val chain = if (seed % 2 == 1) NumberLink.best(s, 400) else { val i = s.board.indices.filter { a -> s.board.indices.any { NumberLink.fits(s, listOf(a), it) } }.random(rng); listOf(i, s.board.indices.filter { NumberLink.fits(s, listOf(i), it) }.random(rng)) }
                val m = assertNotNull(NumberLink.link(s, chain)); if (m.raised) raised++; s = m.state }
            println("endless $seed: score ${s.score}, biggest 2^${s.top}, raised $raised times"); assertTrue(NumberLink.hasPair(NumberLink.mix(s)!!.board, s.cols)) }
    }

    @Test fun levelsAreFair() {
        for (level in (1..16) + listOf(25, 40, 60, 90, 150)) { val p = NumberLink.plan(level)
            val t = System.nanoTime(); val runs = (1..6).map { seed -> val rng = Random(seed); var s = NumberLink.new(level, seed); while (!NumberLink.won(s) && s.moves < 300) s = NumberLink.link(s, if (rng.nextFloat() < .4f) NumberLink.best(s, 60) else NumberLink.best(s, 1500))!!.state; s }
            println("level $level: ${p.count} x 2^${p.goal}, ${p.cols}x${p.rows}, par ${runs.map { it.par }}, moves ${runs.map { it.moves }}, stars ${runs.map(NumberLink::stars)}, ${(System.nanoTime() - t) / 6_000_000} ms each"); assertTrue(runs.all(NumberLink::won), "level $level") }
    }

    @Test fun onScreen() {
        val g = GameCatalog500.byId("link_2248")!!; fun json(s: NumberLinkState) = GameSaveJson.encodeToString(NumberLinkState.serializer(), s)
        for (dark in listOf(false, true)) GameScreen("link", g, dark, level = if (dark) 12 else 1).use { s -> s.wait(450); s.shot("enter"); s.wait(1200); s.shot("start") }
        val b = listOf(4, 2, 7, 3, 5, 1, 1, 2, 9, 4, 3, 6, 3, 3, 10, 8, 2, 5, 4, 1, 2, 11, 1, 4, 5, 6, 3, 2, 6, 5, 1, 4, 12, 2, 6); val st = NumberLinkState(15, b.mapIndexed { i, p -> LinkBead(i + 1, p) }, goal = 13, high = 5, nextId = 99, par = 20, moves = 8, top = 12, score = 9000)
        // The middle of cell (c, r) on a 1080 x 2340 screen is found from the board's picture: 5.5 cells wide between the margins.
        GameScreen("link", g, level = 15, save = json(st)).use { s -> s.wait(900); s.shot("mid"); val u = .9333f / 5.5f; fun x(c: Int) = .5f + (c - 2) * u
            fun y(r: Int) = .5335f + (r - 3) * u * 1080 / 2340
            s.press(x(0), y(1)); s.wait(60); val way = listOf(1 to 1, 2 to 1, 3 to 2, 4 to 1); var last = 0 to 1; for (w in way) { for (k in 1..6) { s.move(x(last.first) + (x(w.first) - x(last.first)) * k / 6, y(last.second) + (y(w.second) - y(last.second)) * k / 6); s.wait(16) }; last = w }; s.wait(200); s.shot("chain"); s.release(x(4), y(1)); s.wait(130); s.shot("run"); s.wait(190); s.shot("join"); s.wait(150); s.shot("fall"); s.wait(900); s.tap(.36f, .945f); s.wait(900); s.shot("hint") }
        GameScreen("link", g, false, 1280, 800, 1f, endless = true).use { it.wait(1500); it.shot("desk") }
        GameScreen("link", g, true, 2340, 1080, 2.75f, level = 11).use { it.wait(1500); it.shot("side") }
        GameScreen("link", g, false, 720, 1280, 2.1f, level = 14).use { it.wait(1500); it.shot("small") }
        GameScreen("link", g, false, guide = true).use { s -> s.wait(1500); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .745f); s.wait(if (i == 2) 2100 else 1700); s.shot("guide$i") } }
    }
}

/** Moves a pressed finger: a drag in small steps that stays down. */
private fun GameScreen.move(x: Float, y: Float) { val f = GameScreen::class.java.getDeclaredField("scene").apply { isAccessible = true }.get(this) as androidx.compose.ui.ImageComposeScene; val w = GameScreen::class.java.getDeclaredField("w").apply { isAccessible = true }.getInt(this); val h = GameScreen::class.java.getDeclaredField("h").apply { isAccessible = true }.getInt(this); f.sendPointerEvent(androidx.compose.ui.input.pointer.PointerEventType.Move, androidx.compose.ui.geometry.Offset(x * w, y * h)) }
