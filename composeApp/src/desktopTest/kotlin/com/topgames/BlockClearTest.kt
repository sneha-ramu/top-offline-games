package com.topgames

import com.topgames.core.*
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.topgames.ui.GameSaveJson
import com.topgames.ui.GoalCard
import com.topgames.ui.TopOfflineGamesApp
import com.topgames.ui.decodeSavedGame
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.random.Random
import kotlin.test.*

class BlockClearTest {
    /** A careful but simple player: clears when it can, otherwise keeps the board open. */
    private fun play(s: BlockClearState): BlockLanding? {
        var best: BlockLanding? = null; var top = Int.MIN_VALUE
        s.tray.forEachIndexed { slot, p -> if (p != null) for (at in BlockClear.places(s.board, p.shape)) {
            val hit = BlockClear.place(s, slot, at / 8, at % 8)!!; val b = hit.state.board
            var holes = 0; for (i in 0 until 64) if (b[i] == 0) { val open = listOf(i - 8, i + 8, if (i % 8 > 0) i - 1 else -1, if (i % 8 < 7) i + 1 else -1).count { it in 0..63 && b[it] == 0 }; if (open == 0) holes += 4; if (open == 1) holes += 1 }
            val v = hit.cleared.size * 3 + hit.gems.values.sum() * 4 - holes * 2 - b.count { it != 0 } + (if (BlockClear.fitsAnywhere(b, 12)) 6 else 0)
            if (v > top) { top = v; best = hit }
        } }
        return best
    }

    @Test fun everyDealCanBeLaid() {
        var s = BlockClear.new(1, 9, true); var deals = 0
        repeat(700) {
            if (s.tray.all { it != null }) { deals++; assertTrue(BlockClear.allFit(s.board, s.tray.map { it!!.shape }), "deal $deals") }
            s = play(s)?.state ?: BlockClear.new(1, it, true)
        }
        assertTrue(deals > 150)
    }

    @Test fun levelsCanBeWon() {
        for (level in listOf(1, 2, 3, 4, 7, 10, 15, 20, 30, 45, 60)) {
            val wins = (1..12).count { seed -> var s = BlockClear.new(level, seed, false); var n = 0; while (!BlockClear.won(s) && n++ < 600) { s = play(s)?.state ?: if (s.swaps > 0) BlockClear.swap(s) else break }; BlockClear.won(s) }
            println("level $level won $wins of 12"); assertTrue(wins >= 8, "level $level won only $wins of 12")
        }
    }

    @Test fun linesGemsAndUndoNumbersAddUp() {
        val row = List(64) { if (it in 8..14) 13 else 0 }
        val s = BlockClearState(1, row, listOf(BlockPiece(0, 2, mapOf(0 to 2)), BlockPiece(0, 1), null), goal = mapOf(1 to 9, 2 to 1))
        val hit = assertNotNull(BlockClear.place(s, 0, 1, 7))
        assertEquals((8..15).toSet(), hit.cleared); assertEquals(mapOf(1 to 7, 2 to 1), hit.gems); assertEquals(mapOf(1 to 2, 2 to 0), hit.state.goal)
        assertTrue(hit.swept); assertEquals(1 + 10 + 300, hit.points); assertNull(BlockClear.place(s, 0, 1, 3), "taken cell")
        assertEquals(s, GameSaveJson.decodeFromString(BlockClearState.serializer(), GameSaveJson.encodeToString(BlockClearState.serializer(), s)))
    }

    private fun cellsOf(shape: Int) = BlockClear.Shapes[shape].toSet()

    @Test fun everyTurnIsARealShape() {
        for (shape in BlockClear.Shapes.indices) {
            val cells = BlockClear.Shapes[shape]; val tall = cells.maxOf { it.first } + 1
            val to = BlockClear.turned(shape)
            assertTrue(to in BlockClear.Shapes.indices, "shape $shape")
            assertEquals(cells.map { (r, c) -> c to tall - 1 - r }.toSet(), cellsOf(to), "shape $shape turns clockwise")
            assertEquals(cells.size, BlockClear.Shapes[to].size)
            // Normalised: it touches the top and the left edge, like every shape in the list.
            assertEquals(0, BlockClear.Shapes[to].minOf { it.first }); assertEquals(0, BlockClear.Shapes[to].minOf { it.second })
            assertTrue(BlockClear.turnsOf(shape).size in setOf(1, 2, 4), "shape $shape has ${BlockClear.turnsOf(shape).size} ways")
        }
        assertEquals(listOf(0), BlockClear.turnsOf(0)); assertEquals(listOf(9), BlockClear.turnsOf(9)); assertEquals(listOf(3, 4), BlockClear.turnsOf(3))
    }

    @Test fun fourTurnsGiveTheBlockBack() {
        val rng = Random(5)
        for (shape in BlockClear.Shapes.indices) repeat(4) {
            val gems = BlockClear.Shapes[shape].indices.shuffled(rng).take(1 + rng.nextInt(2)).associateWith { 1 + rng.nextInt(3) }
            val p = BlockPiece(shape, 1 + rng.nextInt(7), gems)
            var q = p; repeat(4) { q = BlockClear.turn(q) }
            assertEquals(p, q, "shape $shape")
            if (BlockClear.turned(shape) != shape) assertNotEquals(p.shape, BlockClear.turn(p).shape)
        }
    }

    @Test fun gemsStayInTheirBlocks() {
        val rng = Random(11)
        for (shape in BlockClear.Shapes.indices) {
            val cells = BlockClear.Shapes[shape]; val tall = cells.maxOf { it.first } + 1
            val gems = cells.indices.filter { rng.nextBoolean() }.associateWith { 1 + it % 3 }
            val p = BlockPiece(shape, 4, gems); val q = BlockClear.turn(p)
            assertEquals(gems.size, q.gems.size); assertEquals(gems.values.sorted(), q.gems.values.sorted())
            // Where each gem sat, turned, is where it sits now.
            val want = gems.map { (i, k) -> cells[i].let { (r, c) -> (c to tall - 1 - r) to k } }.toMap()
            assertEquals(want, q.gems.map { (i, k) -> BlockClear.Shapes[q.shape][i] to k }.toMap(), "shape $shape")
        }
        // Turning on the tray changes only that block, and nothing else: no help used, stars kept, saved with the game.
        val s = BlockClear.new(4, 3, false); val t = BlockClear.turn(s, 1)
        assertEquals(BlockClear.turn(s.tray[1]!!), t.tray[1]); assertEquals(s.tray[0], t.tray[0]); assertEquals(s.tray[2], t.tray[2])
        assertEquals(s.helps, t.helps); assertEquals(BlockClear.stars(s), BlockClear.stars(t)); assertEquals(s.copy(tray = t.tray), t)
        assertEquals(t, GameSaveJson.decodeFromString(BlockClearState.serializer(), GameSaveJson.encodeToString(BlockClearState.serializer(), t)))
        assertEquals(s, BlockClear.turn(s.copy(tray = listOf(null, s.tray[1], s.tray[2])), 0).copy(tray = s.tray), "an empty slot does not turn")
    }

    @Test fun stuckCountsTurnedBlocks() {
        // Only one free column of four: the long block lying down fits nowhere, stood up it fits.
        val board = List(64) { if (it % 8 == 3 && it / 8 < 4) 0 else 1 + it % 7 }
        val lying = BlockPiece(5, 2, mapOf(0 to 1))
        val s = BlockClearState(3, board, listOf(null, lying, null))
        assertFalse(BlockClear.fitsAnywhere(board, 5)); assertTrue(BlockClear.fitsAnyTurn(board, 5))
        assertFalse(BlockClear.stuck(s), "turning it would fit")
        val up = BlockClear.turn(s, 1); assertEquals(6, up.tray[1]!!.shape)
        val hit = assertNotNull(BlockClear.place(up, 1, 0, 3)); assertEquals((0 until 64).toSet(), hit.cleared); assertTrue(hit.swept)
        assertEquals(mapOf(1 to 1), hit.gems, "the gem went along with its block")
        // A shape that looks the same every way round is stuck when it does not fit at all.
        val full = List(64) { if (it == 0) 0 else 1 }
        assertTrue(BlockClear.stuck(BlockClearState(3, full, listOf(BlockPiece(9, 1), BlockPiece(3, 2), null))))
        assertFalse(BlockClear.stuck(BlockClearState(3, full, listOf(BlockPiece(9, 1), BlockPiece(0, 2), null))))
    }

    @Test fun tapTurnsABlockOnScreen() {
        val g = GameCatalog500.byId("block_clear")!!
        // The long block in the middle lies down; one tap stands it up for the gap in the four full rows.
        val board = List(64) { if (it % 8 == 3 && it / 8 < 4) 0 else if (it / 8 < 4) 1 + it % 7 else 0 }
        val start = BlockClearState(6, board, listOf(BlockPiece(0, 3), BlockPiece(5, 5, mapOf(1 to 2)), BlockPiece(0, 6)), target = 2000, score = 120)
        // The game saves a moment after each change; give it real time as well as screen time.
        fun saved(s: GameScreen): BlockClearState { Thread.sleep(400); s.wait(48); return assertNotNull(decodeSavedGame(s.store.loadGameJson(s.store.saveSlotFor(g.id)), BlockClearState.serializer())) }
        GameScreen("blockturn", g, false, level = 6, save = GameSaveJson.encodeToString(BlockClearState.serializer(), start)).use { s ->
            s.wait(800); s.shot("before")
            // Press and lift straight away: a picture in between takes real time and would make it a long hold.
            s.press(.5f, .80f); s.release(.5f, .80f); s.wait(96); s.shot("spinning"); s.wait(400); s.shot("turned")
            val now = saved(s); assertEquals(6, now.tray[1]!!.shape, "the long block stands up"); assertEquals(mapOf(1 to 2), now.tray[1]!!.gems); assertEquals(0, now.helps)
            assertEquals(start.board, now.board, "a tap places nothing")
            // A drag still picks it up and lays it, turned, in the free column.
            s.drag(.5f, .80f, .445f, .54f, 320) { s.shot("aim") }; s.wait(120); s.shot("burst"); s.wait(500); s.shot("after")
            val after = saved(s); assertNull(after.tray[1]); assertTrue(after.score > start.score); assertTrue(after.board.all { it == 0 }, "the four rows cleared")
            // Tapping the single block, which looks the same any way round, only shakes it.
            s.press(.18f, .80f); s.release(.18f, .80f); s.wait(80); s.shot("wiggle"); s.wait(400); assertEquals(saved(s).tray[0], BlockPiece(0, 3))
        }
        // The new guide page, with the block half way round.
        GameScreen("blockturn", g, false, guide = true).use { s -> s.wait(900); s.tap(.63f, .744f); s.wait(1050); s.shot("guide_turn"); s.wait(1400); s.shot("guide_turn2") }
        // The purple badge, at the largest text sizes.
        val two = GameSaveJson.encodeToString(BlockClearState.serializer(), start.copy(helps = 2))
        for (scale in listOf(1f, 1.3f, 2f)) {
            bigText("blockfont", g, two, scale, level = 6)
            bigText("blockfont", g, two, scale, 720, 1280, 2.1f, level = 6, dark = true)
            bigText("blockfont", g, null, scale, 2340, 1080, 2.75f, endless = true)
        }
        // Other games that use the same card.
        for ((id, endless) in listOf("tile_2048" to true, "kids_memory_zoo" to false, "kids_spot_difference" to false))
            for (scale in listOf(1f, 2f)) bigText("other_$id", GameCatalog500.byId(id)!!, null, scale, endless = endless)
    }

    /** Badges the way other games use them too, at bigger and bigger text sizes: the words must stay inside the purple box. */
    @OptIn(ExperimentalComposeUiApi::class)
    @Test fun badgeWordsStayInside() {
        for (scale in listOf(1f, 1.3f, 1.6f, 2f)) {
            val scene = ImageComposeScene(1080, 2200, Density(2.75f, scale)) {
                Column(Modifier.fillMaxSize().background(Color(0xFF6A4FB0)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    GoalCard(Modifier.fillMaxWidth(), "Level 6  ·  Score 490 points", "120", .3f, "2", "helps")
                    GoalCard(Modifier.fillMaxWidth(), "Level 6  ·  Score 490 points", "1,120", .6f, "×12", "combo")
                    GoalCard(Modifier.fillMaxWidth(), "Endless  ·  Biggest 2,048", "12,345", null, "123,456", "best")
                    GoalCard(Modifier.fillMaxWidth(), "Level 3  ·  Find the differences", "2 of 5 found", .4f, "3", "to find")
                    GoalCard(Modifier.fillMaxWidth(), "Level 9  ·  Pop the star picture", "8 popped", .4f, "14", "stars left", low = true)
                    GoalCard(Modifier.fillMaxWidth(), "Level 2  ·  Copy the pattern", "Watch, then copy", badge = null, badgeLabel = "patterns", badgeIcon = Icons.Rounded.Flag)
                    GoalCard(Modifier.fillMaxWidth(), "The old words", "120", .3f, "2", "helps used")
                }
            }
            var t = 0L; repeat(30) { t += 16_000_000L; scene.render(t).close() }
            System.getenv("SHOTS")?.let { File(it, "badges_$scale.png").writeBytes(scene.render(t + 16_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes) }
            scene.close()
        }
    }

    /** The game with the phone's text size turned up, to see that words stay in their boxes. */
    @OptIn(ExperimentalComposeUiApi::class)
    private fun bigText(name: String, g: VaultGame, save: String?, scale: Float, w: Int = 1080, h: Int = 2340, d: Float = 2.75f, level: Int = 1, dark: Boolean = false, endless: Boolean = false) =
        GameScreen(name, g, dark, w, h, d, level = level, endless = endless, save = save).use { s ->
            val scene = ImageComposeScene(w, h, Density(d, scale)) { TopOfflineGamesApp(s.store) }
            var t = 0L; repeat(45) { t += 16_000_000L; scene.render(t).close() }
            System.getenv("SHOTS")?.let { File(it, "${name}_${if (dark) "dark" else "light"}_${w}_$scale.png").writeBytes(scene.render(t + 16_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes) }
            scene.close()
        }

    @Test fun playOnScreen() {
        val g = GameCatalog500.byId("block_clear")!!
        for (dark in listOf(false, true)) GameScreen("block", g, dark, level = if (dark) 9 else 2).use { s ->
            s.wait(700); s.shot("start"); s.drag(.5f, .80f, .5f, .55f) { s.shot("drag") }; s.wait(500); s.shot("laid")
            for (x in listOf(.18f, .82f, .5f, .18f, .82f)) { s.drag(x, .80f, x, .62f, 160); s.wait(200) }; s.shot("later")
        }
        // One move from a clear, to see it burst.
        val near = BlockClearState(5, List(64) { if (it / 8 in 5..6 && it % 8 != 4) (it % 7 + 1) + (if (it % 3 == 0) 10 else 0) else 0 }, listOf(null, BlockPiece(2, 5), BlockPiece(12, 3)), goal = mapOf(1 to 9, 2 to 4), score = 420, combo = 2)
        GameScreen("block", g, false, level = 5, save = GameSaveJson.encodeToString(BlockClearState.serializer(), near)).use { s ->
            s.wait(700); s.shot("near"); s.drag(.5f, .80f, .555f, .705f, 200) { s.shot("aim") }; s.wait(60); s.shot("burst"); s.wait(240); s.shot("burst2")
        }
        GameScreen("block", g, false, 1280, 800, 1f, endless = true).use { it.wait(700); it.shot("desk") }
        GameScreen("block", g, true, 2340, 1080, 2.75f, level = 5).use { it.wait(700); it.shot("side") }
        GameScreen("block", g, false, 720, 1280, 2.1f, level = 9).use { it.wait(700); it.shot("small") }
        GameScreen("block", g, false, guide = true).use { it.wait(1900); it.shot("guide") }
    }
}
