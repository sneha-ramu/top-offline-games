package com.topgames

import com.topgames.core.*
import com.topgames.core.games.BloomState
import com.topgames.core.games.BloomSwap
import com.topgames.ui.GameSaveJson
import com.topgames.ui.games.RoomKeep
import kotlin.random.Random
import kotlin.test.*

/** Garden Bloom and Room Makeover share one swap-three engine; each with its own blockers and look. */
class BloomMatchTest {
    private val garden get() = GameCatalog500.byId("penalty_kick")!!.copy(id = "garden_swap_match", title = "Garden Bloom", subtitle = "Match three, bring the garden back")
    private val room get() = GameCatalog500.byId("penalty_kick")!!.copy(id = "room_makeover_match", title = "Room Makeover", subtitle = "Match three, choose every style")

    /** A fair player: looks one move ahead, prefers goal progress, then points; picks among the best with a little chance. */
    private fun play(start: BloomState, seed: Int, smart: Boolean = true): BloomState {
        var s = start; val r = Random(seed)
        repeat(80) {
            if (BloomSwap.done(s) || BloomSwap.lost(s)) return s
            val moves = BloomSwap.allMoves(s); assertTrue(moves.isNotEmpty(), "a board always has a move (level ${s.level})")
            val pick = if (!smart) moves[r.nextInt(moves.size)] else moves.map { (a, b) -> val m = BloomSwap.swap(s, a, b)!!
                val gain = m.state.goals.sumOf { minOf(it.got, it.need) } - s.goals.sumOf { minOf(it.got, it.need) }
                Triple(a to b, gain * 1000 + (m.state.score - s.score), m) }.sortedByDescending { it.second }.take(2).let { it[r.nextInt(it.size)].first }
            val m = BloomSwap.swap(s, pick.first, pick.second)!!; assertTrue(m.ok, "a listed move works"); s = m.state
            assertTrue(s.cells.none { !it.hole && it.block == 0 && it.tile < 0 }, "no empty cells after a move")
        }
        return s
    }

    @Test fun movesWorkAndBadSwapsBounce() {
        for (look in 0..1) {
            val s = BloomSwap.new(4, 11, false, look); val (a, b) = BloomSwap.hint(s)!!
            val m = BloomSwap.swap(s, a, b)!!; assertTrue(m.ok); assertEquals(s.moves - 1, m.state.moves); assertTrue(m.steps.isNotEmpty()); assertTrue(m.state.score > s.score)
            val bad = (0 until s.w * s.h).flatMap { i -> listOf(i to i + 1, i to i + s.w) }.filter { (x, y) -> y < s.w * s.h && BloomSwap.near(s, x, y) && (x to y) !in BloomSwap.allMoves(s) && (y to x) !in BloomSwap.allMoves(s) }
                .firstOrNull { (x, y) -> s.cells[x].free && s.cells[y].free && s.cells[x].power == 0 && s.cells[y].power == 0 }
            if (bad != null) { val n = BloomSwap.swap(s, bad.first, bad.second); assertTrue(n == null || !n.ok, "a swap that makes no line bounces back"); if (n != null) assertEquals(s.moves, n.state.moves) }
            val after = play(s, 3); assertEquals(after, GameSaveJson.decodeFromString(BloomState.serializer(), GameSaveJson.encodeToString(BloomState.serializer(), after)))
        }
    }

    @Test fun levelsCanBeWonButNotByChance() {
        val weak = ArrayList<String>()
        for (look in 0..1) for (level in listOf(1, 2, 3, 5, 8, 12, 20, 35, 60)) {
            var wins = 0; var lucky = 0
            for (seed in 1..10) { if (BloomSwap.done(play(BloomSwap.new(level, seed, false, look), seed))) wins++; if (BloomSwap.done(play(BloomSwap.new(level, seed, false, look), seed, smart = false))) lucky++ }
            println("look $look level $level: smart $wins/10, random $lucky/10")
            if (wins < (if (level <= 3) 9 else 6)) weak += "look $look level $level: $wins/10"
        }
        assertTrue(weak.isEmpty(), "levels a fair player should win: $weak")
    }

    @Test fun endlessKeepsGoing() {
        for (look in 0..1) { var s = BloomSwap.new(1, 7, true, look); s = play(s, 7); assertFalse(BloomSwap.lost(s)); assertTrue(s.stage >= 1, "endless climbs stages: ${s.stage}") }
    }

    @Test fun playOnScreen() {
        for ((name, g) in listOf("garden" to garden, "room" to room)) {
            for (dark in listOf(false, true)) GameScreen(name, g, dark, level = if (dark) 7 else 2).use { s ->
                s.wait(900); s.shot("start"); s.wait(2600); s.shot("board")
                s.tap(.18f, .93f); s.wait(500); s.shot("hint")
                s.drag(.3f, .5f, .38f, .5f, 200); s.wait(220); s.shot("swap"); s.wait(1400); s.shot("after")
            }
            GameScreen(name, g, false, endless = true).use { it.wait(3400); it.shot("endless") }
            GameScreen(name, g, false, 1280, 800, 1f, level = 5).use { it.wait(3400); it.shot("desk") }
            GameScreen(name, g, true, 2340, 1080, 2.75f, level = 9).use { it.wait(3400); it.shot("side") }
            GameScreen(name, g, false, 720, 1280, 2.1f, level = 4).use { it.wait(3400); it.shot("small") }
            GameScreen(name, g, false, guide = true).use { s -> for (p in 0 until 4) { s.wait(1700); s.shot("guide$p"); s.tap(.68f, .735f); s.wait(500) } }
        }
        // The pages between levels: a garden part restored, and the choice of three styles.
        GameScreen("garden", garden, false, level = 6).use { }
        com.topgames.core.LocalVaultStorage().saveSlot("garden_swap_match__kept", """{"restored":5,"shown":4}""")
        GameScreen("garden", garden, false, keep = true).use { s -> s.wait(500); s.shot("reveal0"); s.wait(1400); s.shot("reveal1") }
        GameScreen("room", room, false, level = 6).use { }
        com.topgames.core.LocalVaultStorage().saveSlot("room_makeover_match__kept", GameSaveJson.encodeToString(RoomKeep.serializer(), RoomKeep(1, listOf(1, 2, 0))))
        GameScreen("room", room, false, keep = true).use { s -> s.wait(900); s.shot("choose"); s.tap(.5f, .64f); s.wait(150); s.tap(.5f, .67f); s.wait(450); s.shot("chose"); s.wait(1400); s.shot("chosen") }
        GameScreen("room", room, true, level = 6).use { }
        com.topgames.core.LocalVaultStorage().saveSlot("room_makeover_match__kept", GameSaveJson.encodeToString(RoomKeep.serializer(), RoomKeep(1, listOf(2, 1, 1, 2, 2, 1, 0, 2))))
        GameScreen("room", room, true, keep = true).use { s -> s.wait(900); s.shot("choose2") }
    }
}
