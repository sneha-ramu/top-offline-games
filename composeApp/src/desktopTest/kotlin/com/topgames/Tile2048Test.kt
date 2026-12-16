package com.topgames

import androidx.compose.ui.*
import androidx.compose.ui.input.key.*
import androidx.compose.ui.unit.Density
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.random.Random
import kotlin.test.*

class Tile2048Test {
    private fun tiles(vararg v: Int) = v.withIndex().filter { it.value > 0 }.map { (i, p) -> ClayTile(i + 1, i, p) }
    private fun state(side: Int, vararg v: Int) = Tile2048State(1, tiles(*v), side, 11, nextId = 50)

    @Test fun rowsSlideAndMerge() {
        fun row(way: ClayWay, vararg v: Int): List<Int> { val m = Tile2048.move(state(4, *v, *IntArray(12)), way)!!; return (0..3).map { c -> m.state.tiles.firstOrNull { it.cell == c && it.id != m.born!!.id }?.power ?: 0 } }
        assertEquals(listOf(2, 2, 0, 0), row(ClayWay.LEFT, 1, 1, 1, 1)); assertEquals(listOf(0, 0, 2, 2), row(ClayWay.RIGHT, 1, 1, 1, 1)); assertEquals(listOf(2, 1, 0, 0), row(ClayWay.LEFT, 1, 1, 1, 0)); assertEquals(listOf(0, 0, 1, 2), row(ClayWay.RIGHT, 1, 1, 1, 0)); assertEquals(listOf(3, 1, 0, 0), row(ClayWay.LEFT, 2, 0, 2, 1)); assertEquals(listOf(2, 2, 0, 0), row(ClayWay.LEFT, 0, 1, 1, 2))
        assertNull(Tile2048.move(state(4, 1, 2, 3, 4, *IntArray(12)), ClayWay.LEFT))
        var s = Tile2048.new(1, 4, true); val rng = Random(3); repeat(400) { val before = s; val m = Tile2048.move(s, ClayWay.entries.random(rng)) ?: return@repeat; s = m.state
            assertEquals(s.tiles.size, s.tiles.map { it.cell }.distinct().size); assertEquals(before.tiles.sumOf { it.value } + m.born!!.value, s.tiles.sumOf { it.value }); assertEquals(before.tiles.map { it.id }.toSet(), m.to.keys); assertEquals(before.tiles, Tile2048.undo(s)!!.tiles); if (Tile2048.stuck(s)) s = Tile2048.new(1, 4 + it, true) }
        assertEquals(s, GameSaveJson.decodeFromString(Tile2048State.serializer(), GameSaveJson.encodeToString(Tile2048State.serializer(), s)))
        val full = state(4, 1, 2, 3, 4, 5, 6, 7, 8, 1, 2, 3, 4, 5, 6, 7, 8); assertTrue(Tile2048.stuck(full)); assertFalse(Tile2048.lost(full)); assertFalse(Tile2048.stuck(Tile2048.mix(full)!!)); assertFalse(Tile2048.stuck(Tile2048.smash(full, 0)!!))
    }

    @Test fun levelsCanBeWon() {
        for (level in 1..17) {
            val runs = (1..8).map { seed -> var s = Tile2048.new(level, seed); while (!Tile2048.won(s) && !Tile2048.lost(s)) { val w = Tile2048.advice(s, if (level < 4) 0 else 1); s = if (w != null) Tile2048.move(s, w)!!.state else if (s.mixes > 0) Tile2048.mix(s)!! else if (s.breaks > 0) Tile2048.smash(s, s.tiles.minBy { it.power }.cell)!! else Tile2048.undo(s)!! }; s }
            val won = runs.count(Tile2048::won); println("level $level: make ${Tile2048.plan(level).count} x ${1 shl Tile2048.plan(level).goal} on ${Tile2048.plan(level).side}: $won of 8, moves ${runs.map { it.moves }.average().toInt()}, without help ${runs.count { Tile2048.won(it) && it.helps == 0 }}"); assertTrue(won >= if (level <= 3) 8 else 5, "level $level")
        }
    }

    @OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
    @Test fun arrowKeysMove() {
        val g = GameCatalog500.byId("tile_2048")!!; GameScreen("clay", g).use { s -> s.wait(900)
            // A second window on the same store, because the pretend screen has no keyboard.
            val scene = ImageComposeScene(1280, 800, Density(1f)) { com.topgames.ui.TopOfflineGamesApp(s.store) }; var t = 0L; fun run(ms: Int) = repeat(ms / 16) { t += 16_000_000L; scene.render(t).close(); Thread.sleep(1) }
            run(1500)
            val was = s.store.loadGameJson(g.id); for (k in listOf(Key.DirectionLeft, Key.DirectionDown, Key.DirectionRight, Key.DirectionUp)) { scene.sendKeyEvent(KeyEvent(k, KeyEventType.KeyDown)); run(400) }; run(800); val now = s.store.loadGameJson(g.id); scene.close()
            assertNotNull(now); assertNotEquals(was, now); val moves = GameSaveJson.decodeFromString(Tile2048State.serializer(), now).moves; println("moves by arrow keys: $moves"); assertTrue(moves >= 2)
        }
    }

    @Test fun onScreen() {
        val g = GameCatalog500.byId("tile_2048")!!; fun json(s: Tile2048State) = GameSaveJson.encodeToString(Tile2048State.serializer(), s)
        GameScreen("clay", g).use { s -> s.wait(1200); s.shot("start"); s.drag(.3f, .5f, .7f, .5f, 120); s.wait(500); s.drag(.5f, .4f, .5f, .7f, 120); s.wait(600); s.shot("two") }
        val rich = Tile2048State(13, tiles(10, 9, 8, 7, 4, 5, 6, 6, 3, 3, 2, 1, 0, 1, 0, 0), 4, 11, score = 12840, nextId = 60, top = 10, moves = 700)
        GameScreen("clay", g, level = 13, save = json(rich)).use { s -> s.wait(1000); s.shot("mid"); s.drag(.3f, .5f, .75f, .5f, 100); s.shot("glide"); s.wait(40); s.shot("pop"); s.wait(110); s.shot("pop2"); s.wait(700); s.tap(.36f, .945f); s.wait(300); s.shot("break") }
        val last = Tile2048State(13, tiles(10, 10, 8, 7, 4, 5, 6, 3, 0, 0, 2, 1, 0, 0, 0, 0), 4, 11, score = 19000, nextId = 60, top = 10)
        GameScreen("clay", g, true, level = 13, save = json(last)).use { s -> s.wait(1000); s.shot("start"); s.drag(.7f, .5f, .3f, .5f, 100); s.wait(250); s.shot("win"); s.wait(2600); s.shot("card") }
        GameScreen("clay", g, false, 1280, 800, 1f, endless = true).use { it.wait(1500); it.shot("desk") }
        GameScreen("clay", g, true, 2340, 1080, 2.75f, level = 16).use { it.wait(1500); it.shot("side") }
        GameScreen("clay", g, false, 720, 1280, 2.1f, level = 4).use { it.wait(1500); it.shot("small") }
        GameScreen("clay", g, false, guide = true).use { s -> s.wait(1000); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .745f); s.wait(1500); s.shot("guide$i") } }
    }
}
