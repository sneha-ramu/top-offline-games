package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import com.topgames.ui.games.setFriends
import kotlin.random.Random
import kotlin.test.*

class PenaltyDuelTest {
    private val game get() = GameCatalog500.byId("penalty_kick")!!.copy(id = "penalty_duel_2p", title = "Penalty Duel", subtitle = "Pick a dive in secret, then take your kick")
    private fun k(end: Int) = DuelKick(0f, 1f, .7f, 0, end, 0f, 1f)
    private val G = PenaltyDuel.GOAL; private val M = PenaltyDuel.SAVED

    @Test fun countingIsRight() {
        fun s(a: List<Int>, b: List<Int>, first: Int = 0) = PenaltyDuel.winner(PenaltyDuelState(1, 1, firstKicks = a.map(::k), secondKicks = b.map(::k), first = first))
        assertEquals(-1, s(listOf(G, G), listOf(M, M)))
        assertEquals(0, s(listOf(G, G, G), listOf(M, M, M)), "three up with two left each is decided")
        assertEquals(-1, s(listOf(G, G, G), listOf(M, M)), "the second side still has three to come")
        assertEquals(1, s(listOf(M, M, M), listOf(G, G, G)))
        assertEquals(0, s(listOf(M, M, M), listOf(G, G, G), first = 1), "first = 1: the first list is the computer's, so you win")
        assertEquals(-1, s(listOf(G, G, G, G, G), listOf(G, G, G, G, G)), "level after five: sudden death")
        assertEquals(0, s(listOf(G, G, G, G, G), listOf(G, G, G, G, M)))
        assertEquals(-1, s(listOf(G, G, G, G, G, M), listOf(G, G, G, G, G)), "sudden death waits for the reply")
        assertEquals(1, s(listOf(G, G, G, G, G, M), listOf(G, G, G, G, G, G)))
        assertEquals(-1, s(listOf(G, G, G, G, G, G), listOf(G, G, G, G, G, G)))
        assertTrue(PenaltyDuel.suddenDeath(PenaltyDuelState(1, 1, firstKicks = List(5) { k(G) }, secondKicks = List(5) { k(G) })))
        // Turns: the first side kicks, then the other; the keeper is always the other side.
        var st = PenaltyDuel.new(1, 3, false, true); assertEquals(0, st.striker); st = PenaltyDuel.add(st, k(G)); assertEquals(1, st.striker); assertEquals(0, st.keeper)
        st = PenaltyDuel.new(1, 3, false, true, first = 1); assertEquals(1, st.striker)
        val json = GameSaveJson.encodeToString(PenaltyDuelState.serializer(), st); assertEquals(st, GameSaveJson.decodeFromString(PenaltyDuelState.serializer(), json))
    }

    @Test fun kicksBehave() {
        val r = Random(4)
        // Far outside the posts or high over the bar never counts.
        repeat(50) { assertEquals(PenaltyDuel.WIDE, PenaltyDuel.kick(4.6f, 1f, .7f, 0, 0f, r).end) }
        repeat(50) { assertEquals(PenaltyDuel.OVER, PenaltyDuel.kick(0f, 3.1f, .7f, 0, 0f, r).end) }
        // The right dive saves a kick near the middle of its reach; the wrong one does not.
        var saved = 0; var scored = 0
        repeat(200) { if (PenaltyDuel.kick(-2.3f, .6f, .7f, 0, 0f, r).end == M) saved++; if (PenaltyDuel.kick(-2.3f, .6f, .7f, 2, 0f, r).end == G) scored++ }
        assertTrue(saved > 180, "right dive saved $saved of 200"); assertTrue(scored > 180, "wrong dive let in $scored of 200")
        // A top corner can beat even the right dive; stopping the bar too hard sends more over.
        var corner = 0; var over = 0; var overSweet = 0
        repeat(400) { if (PenaltyDuel.kick(-3.15f, 2.05f, .7f, 3, 0f, r).end == G) corner++; if (PenaltyDuel.kick(1.8f, 1.9f, .99f, 0, 0f, r).end == PenaltyDuel.OVER) over++; if (PenaltyDuel.kick(1.8f, 1.9f, .7f, 0, 0f, r).end == PenaltyDuel.OVER) overSweet++ }
        println("top corner past the right dive $corner/400, over when too hard $over/400 vs $overSweet/400 in the band")
        assertTrue(corner > 120); assertTrue(over > overSweet + 60)
    }

    /** A fair person against the computer: random dives, random corners, the bar stopped near the band. */
    @Test fun levelsAreFair() {
        val rates = ArrayList<Int>()
        for (level in listOf(1, 5, 12, 30, 80)) {
            var won = 0; var goals = 0; var kicks = 0
            for (i in 0 until 300) {
                var s = PenaltyDuel.new(level, i * 17 + 3, false, false); val r = Random(i * 29 + level); var n = 0
                while (PenaltyDuel.winner(s) < 0 && n++ < 80) {
                    if (s.striker == 0) { val dive = PenaltyDuel.computerDive(s); val side = if (r.nextBoolean()) 1f else -1f
                        val kick = PenaltyDuel.kick(side * (1.6f + 1.6f * r.nextFloat()), .3f + 1.8f * r.nextFloat(), .45f + .5f * r.nextFloat(), dive, PenaltyDuel.reach(s), r); s = PenaltyDuel.add(s, kick); kicks++; if (kick.end == G) goals++ }
                    else { val (x, y, p) = PenaltyDuel.computerKick(s); s = PenaltyDuel.add(s, PenaltyDuel.kick(x, y, p, r.nextInt(6), PenaltyDuel.reach(s), r)) }
                }
                assertTrue(PenaltyDuel.winner(s) >= 0, "never decided"); if (PenaltyDuel.winner(s) == 0) won++
            }
            rates += won; println("level $level: won $won of 300, scored ${goals * 100 / kicks}%")
        }
        assertTrue(rates[0] >= 150, "level 1 too hard"); assertTrue(rates.last() in 50..200, "late levels out of balance")
        assertTrue(rates.first() > rates.last(), "levels do not get harder")
    }

    @Test fun playOnScreen() {
        val g = game
        fun json(s: PenaltyDuelState) = GameSaveJson.encodeToString(PenaltyDuelState.serializer(), s)
        // You kick first: aim, stop the bar, watch it fly, see the replay.
        SportScreen("duel", g, false, level = 2).use { v -> v.wait(1600); v.shot("aim"); v.drag(.5f, .45f, .30f, .36f, 300); v.wait(600); v.shot("aimed"); v.wait(400); v.tap(.86f, .86f); v.wait(900); v.shot("run"); v.wait(500); v.shot("fly"); v.wait(500); v.shot("result"); v.wait(2200); v.shot("next") }
        // You keep goal: pick a dive, then the computer kicks.
        val mid = PenaltyDuelState(4, 9, firstKicks = listOf(k(G), k(M)), secondKicks = listOf(k(G)))
        SportScreen("duel", g, true, level = 4, save = json(mid)).use { v -> v.wait(1600); v.shot("pick"); v.tap(.25f, .5f); v.wait(500); v.shot("picked"); v.wait(1300); v.shot("keepfly"); v.wait(700); v.shot("keepend"); v.wait(2600); v.shot("replay") }
        SportScreen("duel", g, false, 1280, 800, 1f, level = 4, save = json(mid)).use { it.wait(1600); it.shot("desk") }
        SportScreen("duel", g, true, 2340, 1080, 2.75f, level = 4, save = json(mid.copy(secondKicks = listOf(k(G), k(G))))).use { it.wait(1600); it.shot("side") }
        SportScreen("duel", g, false, 720, 1280, 2.1f, endless = true).use { it.wait(1600); it.shot("small") }
        // Two players: the keeper's cover, the secret pick, the striker's cover.
        SportScreen("duel", g, false, level = 2).use { v -> v.store.setFriends(g.id, true); v.wait(1600); v.shot("two_cover"); v.tap(.5f, .56f); v.wait(900); v.shot("two_pick"); v.tap(.75f, .42f); v.wait(1300); v.shot("two_striker") }
        for (i in 0..3) SportScreen("duel", g, i == 1, guide = true).use { v -> repeat(i) { v.tap(.6f, .74f); v.wait(500) }; v.wait(2000); v.shot("guide$i") }
    }
}
