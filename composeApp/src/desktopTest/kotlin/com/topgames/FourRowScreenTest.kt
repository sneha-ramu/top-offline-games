package com.topgames

import androidx.compose.ui.geometry.Offset
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.random.Random
import kotlin.test.*

/** Opens Four in a Row on pretend screens and takes pictures (SHOTS=dir). */
class FourRowScreenTest {
    private val g = GameCatalog500.byId("four_in_row_bot")!!
    private fun json(s: FourRowState) = GameSaveJson.encodeToString(FourRowState.serializer(), s)
    /** The middle of column [col], halfway down the frame. */
    private fun GameScreen.column(col: Int): Offset { val r = duelBoard("Four in a Row frame"); val c = minOf(r.width / 7.64f, r.height / 8.25f); val ox = r.left + (r.width - c * 7.64f) / 2; val oy = r.top + (r.height - c * 8.25f) / 2; return Offset(ox + c * (.82f + col), oy + c * 4.5f) }
    private fun GameScreen.drop(col: Int) = duelTap(column(col))
    /** Red plays at [red], gold anyhow, until [want] is true with red to move. */
    private fun find(red: Int, want: (FourRowState, FourRowBoard) -> Boolean): FourRowState {
        for (seed in 1..400) { var s = FourRowState(1, seed = seed); val rng = Random(seed); while (true) { val b = FourRow.board(s.moves); if (b.over()) break; if (b.redMoves && want(s, b)) return s; s = FourRow.play(s, if (b.redMoves) FourRow.think(s, red) else FourRow.legal(b).random(rng)) } }
        error("no such position")
    }
    private val middle by lazy { find(6) { s, b -> s.moves.size >= 16 && FourRow.legal(b).none { b.winsAt(it) } } }
    private val winning by lazy { find(12) { s, b -> s.moves.size >= 10 && FourRow.legal(b).any { b.winsAt(it) } } }
    private fun last(s: FourRowState) = FourRow.board(s.moves).let { b -> FourRow.legal(b).first { b.winsAt(it) } }

    @Test fun start() = GameScreen("fourrow", g, level = 1).use { s -> s.wait(1500); s.shot("start"); s.drop(3); s.wait(150); s.shot("falling"); s.wait(600); s.shot("landed"); repeat(40) { s.wait(64); Thread.sleep(10) }; s.shot("reply") }
    @Test fun aim() = GameScreen("fourrow", g, level = 1, save = json(middle)).use { s -> s.wait(600); val (w, h) = s.duelSize(); val p = s.column(2); s.press(p.x / w, p.y / h); s.wait(300); s.shot("aim"); s.release(p.x / w, p.y / h); s.wait(900); s.shot("aimed") }
    @Test fun middle() { for (dark in listOf(false, true)) GameScreen("fourrow", g, dark, level = 5, save = json(middle.copy(level = 5))).use { s -> s.wait(500); s.shot("middle") } }
    @Test fun sizes() {
        val save = json(middle.copy(level = 5)); GameScreen("fourrow", g, false, 1280, 800, 1f, level = 5, save = save).use { it.wait(500); it.shot("desk") }
        GameScreen("fourrow", g, true, 2340, 1080, 2.75f, level = 5, save = save).use { it.wait(500); it.shot("side") }; GameScreen("fourrow", g, false, 720, 1280, 2.1f, level = 5, save = save).use { it.wait(500); it.shot("small") }
    }
    @Test fun guide() = GameScreen("fourrow", g, guide = true).use { s -> s.wait(1400); s.shot("guide1"); for (i in 2..4) { s.tap(.63f, .741f); s.wait(1900); s.shot("guide$i") } }
    @Test fun winTheLevel() = GameScreen("fourrow", g, level = 1, save = json(winning)).use { s -> s.wait(400); s.drop(last(winning)); s.wait(1200); s.shot("four"); s.wait(5000); s.shot("won"); assertEquals(2, s.store.statsFor(g).currentLevel) }
    @Test fun endlessRound() = GameScreen("fourrow", g, endless = true, save = json(winning.copy(endless = true))).use { s -> s.wait(400); s.drop(last(winning)); s.wait(6000); s.shot("round") }
    /** Many drops by touch on one screen: each must arrive in the saved game. */
    @Test fun twoPlayers() = GameScreen("fourrow", g).use { s ->
        s.tap(.62f, .948f); s.wait(1800); val rng = Random(3); var moves = emptyList<Int>()
        fun now() = GameSaveJson.decodeFromString(FourRowState.serializer(), s.store.loadGameJson(s.store.saveSlotFor("four_in_row_bot__friends"))!!).moves
        for (i in 0 until 14) { val b = FourRow.board(moves); if (b.over()) break; val m = FourRow.legal(b).filter { c -> val x = b.copy(); x.play(c); !x.won() }.random(rng); s.drop(m); s.wait(1200); moves = moves + m; assertEquals(moves, now(), "move ${i + 1}") }
        s.shot("friends"); s.tap(.14f, .948f); s.wait(400); assertEquals(moves.size - 1, now().size)
    }
}
