package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*

class SnapReflexTest {
    private fun l(s: String) = Cards.list(s)
    private fun total(s: SnapState) = s.piles.sumOf { it.size } + s.centre.size

    @Test fun rules() {
        val s = Snap.deal(Snap.new(1, luck = 3)); assertEquals(2, s.players); assertEquals(listOf(26, 26), s.piles.map { it.size })
        val three = Snap.deal(Snap.new(3, luck = 3)); assertEquals(3, three.players); assertEquals(listOf(18, 17, 17), three.piles.map { it.size }); assertEquals(52, total(three))
        // Flip in turn; a pair opens the snap.
        val t = s.copy(piles = listOf(l("7S 2C 3C"), l("7H 4D 5D")))
        val a = Snap.flip(t); assertEquals(1, a.turn); assertFalse(a.open); val b = Snap.flip(a); assertTrue(b.open); assertEquals(0, b.turn)
        // The first slap takes the pile and flips next.
        val c = Snap.slap(b, 1); assertEquals(4, c.piles[1].size); assertTrue(c.centre.isEmpty()); assertFalse(c.open); assertEquals(1, c.turn); assertEquals(1, c.snaps[1])
        // Too soon: a card goes under the middle pile.
        val d = Snap.slap(a, 0); assertEquals(1, d.piles[0].size); assertEquals(Cards.of("2C"), d.centre.first()); assertEquals(1, d.misses[0]); assertFalse(d.open)
        // A false slap that leaves you without cards puts you out; the last player with cards takes everything.
        val e = Snap.slap(t.copy(piles = listOf(l("2C"), l("7H 4D"))), 0); assertEquals(SnapPhase.OVER, e.phase); assertEquals(1, e.winner); assertEquals(3, e.piles[1].size)
        // An empty pile skips its turn.
        val f = Snap.flip(three.copy(piles = listOf(l("2C"), emptyList(), l("3D 4D 5D 6D 7D")), centre = l("9S 9H 9C"), turn = 0))
        assertEquals(SnapPhase.OVER, f.phase); assertEquals(2, f.winner)
        val g = Snap.flip(three.copy(piles = listOf(l("2C 8C"), emptyList(), l("3D 4D 5D")), turn = 0)); assertEquals(2, g.turn)
        // Out of flips: the biggest pile wins.
        val h = Snap.flip(s.copy(flips = s.limit - 1, piles = listOf(l("2C 3C 4C"), l("5D")))); assertEquals(SnapPhase.OVER, h.phase); assertEquals(0, h.winner)
        // Not when a pair is open: the snap still counts.
        val i = Snap.flip(s.copy(flips = s.limit - 1, piles = listOf(l("2C 3C 4C"), l("5D")), centre = l("2H")))
        assertTrue(i.open); assertEquals(SnapPhase.PLAY, i.phase); assertEquals(SnapPhase.OVER, Snap.slap(i, 1).phase)
    }

    /** A person who slaps after [you] ms, against the computer: who wins how often. */
    private fun match(level: Int, seed: Long, you: Int): SnapState {
        var s = Snap.deal(Snap.new(level, luck = seed)); val r = CardRandom(seed * 31); var k = 0
        while (s.phase == SnapPhase.PLAY && k++ < 5000) {
            if (s.open) {
                val bots = (1 until s.players).map { it to SnapBot.reflex(level, it, false, r) }.minBy { it.second }
                s = Snap.slap(s, if (you + r.next(200) - 100 < bots.second) 0 else bots.first)
            } else {
                val fool = (1 until s.players).firstOrNull { Snap.inGame(s, it) && SnapBot.fooled(level, false, s.centre, r) }
                s = if (fool != null) Snap.slap(s, fool) else Snap.flip(s)
            }
            assertEquals(52, total(s))
        }
        assertEquals(SnapPhase.OVER, s.phase); return s
    }

    @Test fun reflexes() {
        for ((level, you) in listOf(1 to 700, 1 to 450, 4 to 450, 8 to 450, 8 to 350)) {
            val won = (1L..200L).count { Snap.youWon(match(level, it, you)) }
            println("# level $level, slapping after $you ms: you win $won of 200")
        }
        assertTrue((1L..200L).count { Snap.youWon(match(1, it, 450)) } > 150)
        assertTrue((1L..200L).count { Snap.youWon(match(8, it, 700)) } < 100)
    }

    private val g = GameCatalog500.byId("crazy_eights_parlor")!!.copy(id = "snap_reflex", title = "Snap", subtitle = "Slap the pair before anyone else")
    private fun json(s: SnapState) = GameSaveJson.encodeToString(SnapState.serializer(), s)
    private fun later(level: Int, seed: Long, players: Int = 0, people: Int = 1, test: (SnapState) -> Boolean): SnapState {
        for (q in 0..3000) { var s = Snap.new(level, luck = seed + q); if (players > 0) s = Snap.seat(s, players, people); s = Snap.deal(s); val r = CardRandom(q.toLong()); var k = 0
            while (s.phase == SnapPhase.PLAY && k++ < 2000) { if (test(s)) return s; s = if (s.open) Snap.slap(s, r.next(s.players)) else Snap.flip(s) } }
        error("none")
    }

    @Test fun save() { val s = later(3, 4) { it.flips > 20 }; assertEquals(s, GameSaveJson.decodeFromString(SnapState.serializer(), json(s))) }

    @Test fun pictures() {
        GameScreen("snap", g, false).use { s -> s.wait(900); s.shot("setup"); Duel2pScreen(s).tapText("Deal"); s.wait(2600); s.shot("start"); s.wait(2600); s.shot("play") }
        // A pair on the table: tap your pad.
        GameScreen("snap", g, false, level = 3, save = json(later(3, 5) { it.flips > 8 && !it.open && it.centre.size >= 3 && it.piles[it.turn].firstOrNull()?.rank == it.centre.last().rank })).use { s ->
            s.wait(600); Duel2pScreen(s).tapText("Go on"); s.wait(1500); s.shot("pair"); s.tap(.5f, .7f); s.wait(250); s.shot("slap"); s.wait(900); s.shot("slapped") }
        GameScreen("snap", g, true, level = 6, save = json(later(6, 7) { it.flips > 30 && it.centre.size > 4 })).use { s -> s.wait(700); s.shot("four_dark"); Duel2pScreen(s).tapText("Go on"); s.wait(300); s.tap(.5f, .7f); s.wait(300); s.shot("wrong") }
        GameScreen("snap", g, false, keep = false).use { s -> val d = Duel2pScreen(s); d.friends(json(later(4, 9, 4, 4) { it.flips > 12 && it.centre.size > 3 })); s.wait(700); s.shot("friends4") }
        GameScreen("snap", g, false, keep = false).use { s -> val d = Duel2pScreen(s); d.friends(json(later(4, 11, 2, 2) { it.flips > 12 && it.centre.size > 3 })); s.wait(700); s.shot("friends2") }
        GameScreen("snap", g, false, 1280, 800, 1f, level = 5, save = json(later(5, 6) { it.flips > 10 })).use { it.wait(600); it.shot("desk") }
        GameScreen("snap", g, true, 2340, 1080, 2.75f, level = 5, save = json(later(5, 8) { it.flips > 10 })).use { it.wait(600); it.shot("side") }
        GameScreen("snap", g, false, 720, 1280, 2.1f, level = 3, save = json(later(3, 10) { it.flips > 10 })).use { it.wait(900); it.shot("small") }
        GameScreen("snap", g, false, guide = true).use { s -> s.wait(2200); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .755f); s.wait(2600); s.shot("guide$i") } }
    }
}
