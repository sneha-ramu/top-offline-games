package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.random.Random
import kotlin.test.*

class CastleGemsTest {
    private fun play(level: Int, seed: Int, wild: Boolean): CastleGemsState {
        val rng = Random(seed); var s = CastleGems.new(level, seed, false)
        while (!CastleGems.won(s) && s.movesLeft > 0) {
            val at = if (wild && rng.nextFloat() < .35f) s.board.indices.filter { CastleGems.canTap(s.board, it) }.random(rng) else CastleGems.advice(s)
            s = assertNotNull(CastleGems.tap(s, at)).state; assertEquals(72, s.board.size); assertEquals(72, s.board.map { it.uid }.distinct().size)
        }
        return s
    }

    @Test fun levelsCanBeWon() {
        for (level in listOf(1, 2, 3, 4, 5, 6, 7, 9, 12, 14, 18, 24, 31, 44, 60, 100)) {
            val runs = (1..20).map { play(level, it, false) }; val good = runs.count(CastleGems::won); val careless = (1..20).count { CastleGems.won(play(level, it, true)) }
            assertTrue(runs[0].moves <= 46, "level $level gives ${runs[0].moves} moves"); println("level $level: ${runs.map { it.moves }.distinct().sorted()} moves, ${runs[0].asked}, good $good of 20, careless $careless of 20, stars ${runs.filter(CastleGems::won).map(CastleGems::stars).groupingBy { it }.eachCount()}")
            assertTrue(good >= 15, "level $level"); if (level <= 3) assertTrue(careless >= 17, "level $level careless")
        }
    }

    @Test fun endlessNeverSticks() {
        var s = CastleGems.new(1, 5, true); val rng = Random(1)
        repeat(1500) { val can = s.board.indices.filter { CastleGems.canTap(s.board, it) }; assertTrue(can.isNotEmpty(), "stuck at $it"); s = CastleGems.tap(s, can.random(rng))!!.state }
        println("endless score ${s.score}")
    }

    private fun flat(vararg odd: Pair<Int, CastlePiece>) = CastleGemsState(1, List(72) { i -> odd.toMap()[i] ?: CastlePiece(i, (i / 8 + i % 8) % 4) }, movesLeft = 9, moves = 9, goals = mapOf(0 to 50, CastleGems.CRATE to 2), kinds = 4, seed = 4)

    @Test fun groupsPowersAndBlockers() {
        val five = flat(*(8..12).map { it to CastlePiece(500 + it, 4) }.toTypedArray(), 17 to CastlePiece(900, CastleGems.CRATE, 2), 18 to CastlePiece(901, CastleGems.CRATE, 1))
        val m = assertNotNull(CastleGems.tap(five, 10)); assertEquals(5, m.group); assertTrue(m.made!!.kind in 10..11); assertEquals(setOf(17), m.cracked.keys); assertTrue(18 in m.gone); assertEquals(1, m.state.goals[CastleGems.CRATE]); assertEquals(8, m.state.movesLeft)
        val rocket = flat(20 to CastlePiece(700, CastleGems.ROCKET_ROW)); assertEquals((16..23).toSet(), CastleGems.tap(rocket, 20)!!.gone.keys)
        val bomb = flat(28 to CastlePiece(700, CastleGems.BOMB)); assertEquals(9, CastleGems.tap(bomb, 28)!!.gone.size)
        val cross = flat(28 to CastlePiece(700, CastleGems.ROCKET_ROW), 29 to CastlePiece(701, CastleGems.ROCKET_COL)); assertEquals(8 + 9 - 1, CastleGems.tap(cross, 28)!!.gone.size)
        val all = flat(28 to CastlePiece(700, CastleGems.LANTERN, 1), 29 to CastlePiece(701, CastleGems.LANTERN, 2)); assertEquals(72, CastleGems.tap(all, 28)!!.gone.size)
        val lamp = flat(28 to CastlePiece(700, CastleGems.LANTERN, 2)); val l = CastleGems.tap(lamp, 28)!!; assertEquals(lamp.board.count { it.kind == 2 } + 1, l.gone.size)
        val chain = flat(20 to CastlePiece(700, CastleGems.ROCKET_ROW), 23 to CastlePiece(701, CastleGems.BOMB)); assertTrue(CastleGems.tap(chain, 20)!!.booms.containsKey(23))
        assertNull(CastleGems.tap(flat(), 0)); assertEquals(1, CastleGems.hammer(flat(), 0)!!.gone.size)
        var r = CastleRoomState(stars = 100); repeat(12) { r = assertNotNull(CastleGems.restore(r)) }; assertTrue(CastleGems.roomReady(r)); assertNull(CastleGems.restore(r)); println("a room costs ${100 - r.stars} stars")
        assertEquals(five, GameSaveJson.decodeFromString(CastleGemsState.serializer(), GameSaveJson.encodeToString(CastleGemsState.serializer(), five)))
    }

    private fun x(c: Int) = .03f + .94f * (c + .8f) / 8.6f
    @Test fun onScreen() {
        val g = GameCatalog500.byId("royal_kingdom_castle")!!
        for (dark in listOf(false, true)) GameScreen("castle", g, dark, level = if (dark) 12 else 6).use { s -> s.wait(350); s.shot("enter"); s.wait(1400); s.shot("start") }
        val big = CastleGems.new(9, 3, false).let { s -> s.copy(board = s.board.mapIndexed { i, p -> when { i in listOf(26, 27, 28, 35, 36) -> CastlePiece(p.uid, 1); i == 44 -> CastlePiece(p.uid, CastleGems.BOMB); i == 45 -> CastlePiece(p.uid, CastleGems.ROCKET_ROW); i == 49 -> CastlePiece(p.uid, CastleGems.LANTERN, 0); else -> p } }) }
        val json = GameSaveJson.encodeToString(CastleGemsState.serializer(), big)
        GameScreen("castle", g, level = 9, save = json).use { s -> s.wait(700); s.shot("mid"); s.tap(x(3), .50f); s.wait(60); s.shot("gather"); s.wait(160); s.shot("made"); s.wait(700); s.shot("later") }
        GameScreen("castle", g, level = 9, save = json).use { s -> s.wait(700); s.tap(x(4), .60f); s.wait(110); s.shot("boom"); s.wait(130); s.shot("boom2"); s.wait(300); s.shot("fall") }
        GameScreen("castle", g, level = 9).use { s -> s.store.saveGameJson("${g.id}__room", s.store.state.value.gameSessionKey, GameSaveJson.encodeToString(CastleRoomState.serializer(), CastleRoomState(5, 6))); s.store.replayActiveGame(g); s.wait(900); s.tap(.63f, .95f); s.wait(700); s.shot("room"); s.tap(.5f, .845f); s.wait(350); s.shot("mend"); s.wait(900); s.shot("mended") }
        GameScreen("castle", g, true, level = 9).use { s -> s.store.saveGameJson("${g.id}__room", s.store.state.value.gameSessionKey, GameSaveJson.encodeToString(CastleRoomState.serializer(), CastleRoomState(5, 12))); s.store.replayActiveGame(g); s.wait(900); s.tap(.63f, .95f); s.wait(900); s.shot("hall") }
        GameScreen("castle", g, false, 1280, 800, 1f, endless = true).use { it.wait(1500); it.shot("desk") }
        GameScreen("castle", g, true, 2340, 1080, 2.75f, level = 8).use { it.wait(1500); it.shot("side") }
        GameScreen("castle", g, false, 720, 1280, 2.1f, level = 14).use { it.wait(1500); it.shot("small") }
        GameScreen("castle", g, false, guide = true).use { s -> s.wait(1000); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .745f); s.wait(if (i == 4) 3600 else 1300); s.shot("guide$i") } }
    }
}
