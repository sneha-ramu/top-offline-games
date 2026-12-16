package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*

/** Opens chess on pretend screens and takes pictures (SHOTS=dir). */
class ChessScreenTest {
    private val g = GameCatalog500.byId("chess_bot")!!
    private fun line(text: String) = text.split(" ").map { m -> (m[0] - 'a') + (m[1] - '1') * 8 + ((m[2] - 'a') + (m[3] - '1') * 8) * 64 }
    private fun json(s: ChessState) = GameSaveJson.encodeToString(ChessState.serializer(), s)
    private val middle = "e2e4 e7e5 g1f3 b8c6 f1c4 g8f6 f3g5 d7d5 e4d5 f6d5 g5f7 e8f7 d1f3 f7e6 b1c3 c6b4 a2a3 b4c2 e1d1 c2a1 c4d5 e6d6"

    @Test fun start() = GameScreen("chess", g, level = 1).use { s -> s.wait(300); s.shot("enter"); s.wait(1200); s.shot("start") }
    @Test fun midGame() { for (dark in listOf(false, true)) GameScreen("chess", g, dark, level = 5, save = json(ChessState(5, line(middle)))).use { s -> s.wait(500); s.shot("middle") } }
    @Test fun black() = GameScreen("chess", g, level = 4, save = json(ChessState(4, line("e2e4 e7e5 g1f3"), white = false))).use { s -> s.wait(500); s.shot("black") }
    @Test fun sizes() {
        GameScreen("chess", g, false, 1280, 800, 1f, level = 5, save = json(ChessState(5, line(middle)))).use { it.wait(500); it.shot("desk") }
        GameScreen("chess", g, true, 2340, 1080, 2.75f, level = 5, save = json(ChessState(5, line(middle)))).use { it.wait(500); it.shot("side") }
        GameScreen("chess", g, false, 720, 1280, 2.1f, level = 5, save = json(ChessState(5, line(middle)))).use { it.wait(500); it.shot("small") }
    }
    @Test fun guide() = GameScreen("chess", g, guide = true).use { s -> s.wait(800); s.shot("guide1"); for (i in 2..4) { s.tap(.63f, .741f); s.wait(1600); s.shot("guide$i") } }

    /** The middle of a square on the tall phone, white at the bottom. */
    private fun GameScreen.sq(n: String) = (33 + 58.8f + 111.9f * (n[0] - 'a' + .5f)) / 1080f to (660 + 58.8f + 111.9f * ('8' - n[1] + .5f)) / 2340f
    private fun GameScreen.move(a: String, b: String) { val (x, y) = sq(a); val (p, q) = sq(b); tap(x, y); wait(200); tap(p, q) }
    /** Lets the computer answer: it thinks in real time. */
    private fun GameScreen.until(ms: Int = 20_000, ok: () -> Boolean) { var t = 0; while (!ok() && t < ms) { wait(64); Thread.sleep(8); t += 64 } }

    @Test fun dragAndReply() = GameScreen("chess", g).use { s ->
        s.wait(1500); val (x, y) = s.sq("e2"); val (p, q) = s.sq("e4"); s.drag(x, y, p, q + .006f) { s.shot("drag") }; s.wait(60); s.shot("thinks"); repeat(60) { s.wait(64); Thread.sleep(10) }; s.shot("reply")
        s.tap(.38f, .948f); repeat(25) { s.wait(64); Thread.sleep(40) }; s.shot("hint")
    }
    @Test fun promotion() = GameScreen("chess", g, level = 3, save = json(ChessState(3, line("a2a4 b7b5 a4b5 a7a6 b5a6 h7h5 a6a7 h5h4")))).use { s -> s.wait(400); s.move("a7", "b8"); s.wait(500); s.shot("promote") }
    private val nearMate = "e2e4 e7e5 f1c4 b8c6 d1h5 g8f6"
    @Test fun mateWinsTheLevel() = GameScreen("chess", g, level = 2, save = json(ChessState(2, line(nearMate)))).use { s -> s.wait(400); s.move("h5", "f7"); s.wait(1200); s.shot("mate"); s.wait(2500); s.shot("won"); assertEquals(3, s.store.statsFor(g).currentLevel) }
    @Test fun endlessRound() = GameScreen("chess", g, endless = true, save = json(ChessState(1, line(nearMate), endless = true, strength = 4))).use { s -> s.wait(400); s.move("h5", "f7"); s.wait(3500); s.shot("round") }
    /** Many moves one after the other on one screen, taps and drags in turn: each must arrive in the saved game. */
    @Test fun twoPlayers() = GameScreen("chess", g).use { s ->
        s.tap(.62f, .948f); s.wait(1500); val way = "e2e4 d7d5 e4d5 d8d5 b1c3 d5e5 f1e2 c8g4 d2d4 g4e2".split(" ")
        way.forEachIndexed { i, m -> val (x, y) = s.sq(m.take(2)); val (p, q) = s.sq(m.drop(2)); if (i % 3 == 2) s.drag(x, y, p, q) else { s.tap(x, y); s.wait(120); s.tap(p, q) }; s.wait(600); assertEquals(line(way.take(i + 1).joinToString(" ")), GameSaveJson.decodeFromString(ChessState.serializer(), s.store.loadGameJson(s.store.saveSlotFor("chess_bot__friends"))!!).moves, "after $m") }
        s.shot("friends")
    }
}
