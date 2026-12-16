package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*

// Two players on one device for cricket, penalties, five-a-side, kabaddi, kites and gin rummy: the rules, then pictures.

class Duel2pCricketTest {
    private val g get() = GameCatalog500.byId("super_over_cricket")!!

    @Test fun superOverForTwo() {
        var s = Cricket.duel(7)
        assertTrue(s.two); assertEquals(0, s.batter); assertEquals(0, s.innings); assertFalse(Cricket.won(s)); assertFalse(Cricket.lost(s))
        for (r in listOf(4, 0, 6, 1, 0)) s = Cricket.add(s, r)
        assertFalse(Cricket.over(s), "five balls: the innings goes on"); s = Cricket.add(s, Cricket.OUT)
        assertTrue(Cricket.inningsOver(s)); assertTrue(Cricket.over(s)); assertFalse(Cricket.duelOver(s), "only the first innings is done")
        s = Cricket.swap(s)
        assertEquals(1, s.batter, "Player 2 bats now"); assertEquals(11, s.firstRuns); assertEquals(12, s.target); assertEquals(0, s.runs); assertEquals(11, Cricket.runsOf(s, 0)); assertEquals(0, Cricket.runsOf(s, 1))
        s = Cricket.add(Cricket.add(s, 6), 4); assertFalse(Cricket.duelOver(s)); s = Cricket.add(s, 2)
        assertTrue(Cricket.duelOver(s), "the chase is done at once"); assertEquals(1, Cricket.duelWinner(s))
        val next = Cricket.rematch(s, 9); assertEquals(listOf(0, 1, 0), next.tally); assertEquals(1, next.batter, "the other player bats first next time"); assertEquals(0, next.innings)
        // Two wickets end an innings; a tie when the chase falls one short.
        var t = Cricket.swap(Cricket.add(Cricket.add(Cricket.duel(3), 6), 2)); assertEquals(9, t.target)
        t = Cricket.add(Cricket.add(Cricket.add(t, 4), 4), Cricket.OUT); assertFalse(Cricket.duelOver(t)); t = Cricket.add(t, Cricket.OUT)
        assertTrue(Cricket.duelOver(t)); assertEquals(-1, Cricket.duelWinner(t)); assertEquals(listOf(0, 0, 1), Cricket.rematch(t, 4).tally)
        // Losing the chase.
        val u = Cricket.add(Cricket.add(Cricket.swap(Cricket.add(Cricket.duel(5), 6)), Cricket.OUT), Cricket.OUT); assertEquals(0, Cricket.duelWinner(u))
        assertEquals(s, GameSaveJson.decodeFromString(CricketState.serializer(), GameSaveJson.encodeToString(CricketState.serializer(), s)))
    }

    @Test fun pictures() {
        fun json(s: CricketState) = GameSaveJson.encodeToString(CricketState.serializer(), s)
        SportScreen("duel2p_cricket", g, false, level = 3).use { v -> val d = Duel2pScreen(v); d.friends(); v.shot("start"); assertNotNull(d.textAt("Super over")); d.tapText("Play", exact = true); v.wait(900); v.shot("aim")
            v.drag(.5f, .7f, .53f, .62f); v.wait(400); v.shot("pace"); v.tap(.5f, .5f); v.wait(1600); v.shot("face"); assertNotNull(d.textAt("bats")); v.tap(.5f, .5f); v.wait(1500); v.shot("ball"); v.wait(2500); v.shot("after")
            assertTrue(d.saved()!!.contains("\"two\":true")) }
        var first = Cricket.duel(11); for (r in listOf(1, 4, 0, 6, 2, Cricket.OUT)) first = Cricket.add(first, r)
        SportScreen("duel2p_cricket", g, true, level = 3).use { v -> val d = Duel2pScreen(v); d.friends(json(first)); v.shot("break"); assertNotNull(d.textAt("Innings break")); d.tapText("Player 2 bats"); v.wait(900); v.shot("second") }
        var done = Cricket.swap(first); for (r in listOf(6, 6, 2)) done = Cricket.add(done, r)
        SportScreen("duel2p_cricket", g, false, 720, 1280, 2.1f).use { v -> val d = Duel2pScreen(v); d.friends(json(done)); v.shot("small_won"); assertNotNull(d.textAt("Player 2 wins!")) }
        SportScreen("duel2p_cricket", g, true, 2340, 1080, 2.75f).use { v -> val d = Duel2pScreen(v); d.friends(json(Cricket.add(Cricket.add(Cricket.swap(first), 4), 1))); v.shot("side") }
        SportScreen("duel2p_cricket", g, false, 1280, 800, 1f).use { v -> val d = Duel2pScreen(v); d.friends(json(Cricket.add(Cricket.add(Cricket.duel(4), 6), 1))); v.shot("desk") }
    }
}

class Duel2pPenaltyTest {
    private val g get() = GameCatalog500.byId("penalty_kick")!!

    @Test fun shootOutForTwo() {
        var s = Penalty.duel(5)
        assertTrue(s.two); assertEquals(0, s.first); assertEquals(0, s.shooter, "Player 1 kicks first")
        s = Penalty.add(s, true); assertEquals(1, s.shooter, "then Player 2 kicks and Player 1 keeps"); s = Penalty.add(s, false)
        assertEquals(listOf(1), s.kicksOf(0)); assertEquals(listOf(0), s.kicksOf(1))
        repeat(4) { s = Penalty.add(Penalty.add(s, true), true) }
        assertEquals(5, s.mine.size); assertEquals(5, s.theirs.size); assertEquals(0, Penalty.duelWinner(s), "5 to 4 after five each")
        // Sudden death after a level five each.
        var t = Penalty.duel(6); repeat(5) { t = Penalty.add(Penalty.add(t, true), true) }; assertEquals(-1, Penalty.duelWinner(t))
        t = Penalty.add(t, false); assertEquals(-1, Penalty.duelWinner(t)); t = Penalty.add(t, true); assertEquals(1, Penalty.duelWinner(t), "Player 2 wins in sudden death")
        val next = Penalty.duel(7, t); assertEquals(1, next.first, "the other player kicks first next time"); assertEquals(0, next.won); assertEquals(1, next.lost, "Player 2 has one shoot-out")
        var u = next; repeat(3) { u = Penalty.add(Penalty.add(u, true), false) }; assertEquals(1, Penalty.duelWinner(u), "Player 2 kicked first and is 3 to 0 up with two left each")
        assertEquals(2, Penalty.duel(8, u).lost, "the tally grows for the winner")
    }

    @Test fun pictures() {
        fun json(s: PenaltyState) = GameSaveJson.encodeToString(PenaltyState.serializer(), s)
        SportScreen("duel2p_penalty", g, false, level = 2).use { v -> val d = Duel2pScreen(v); d.friends(); v.shot("start"); d.tapText("Play", exact = true); v.wait(700); v.shot("kicker")
            v.drag(.41f, .70f, .72f, .54f, 220); v.wait(500); v.shot("pass"); assertNotNull(d.textAt("Pass to Player 2")); d.tapText("I am in goal"); v.wait(600); v.shot("keeper1"); v.wait(500); v.shot("keeper2")
            v.tap(.62f, .5f); v.wait(400); v.shot("dive"); v.wait(1500); v.shot("after"); v.wait(1500); v.shot("next") }
        var won = Penalty.duel(3); repeat(4) { won = Penalty.add(Penalty.add(won, true), false) }
        SportScreen("duel2p_penalty", g, true, 2340, 1080, 2.75f).use { v -> Duel2pScreen(v).friends(json(won)); v.shot("side") }
        SportScreen("duel2p_penalty", g, false, 720, 1280, 2.1f).use { v -> Duel2pScreen(v).friends(json(Penalty.add(Penalty.add(Penalty.duel(9), true), false))); v.shot("small") }
        SportScreen("duel2p_penalty", g, false, 1280, 800, 1f).use { v -> Duel2pScreen(v).friends(json(Penalty.add(Penalty.duel(9), true))); v.shot("desk") }
    }
}

class Duel2pFutsalTest {
    private val g get() = GameCatalog500.byId("penalty_kick")!!.copy(id = "five_a_side_football", title = "Five-a-side", subtitle = "Pass, dribble and score on a small pitch")

    @Test fun matchForTwo() {
        val s = Futsal.duel(3); assertTrue(s.two); assertEquals(5, s.target); s.pause = 0f
        val a2 = Futsal.activeOf(s, 1); assertEquals(1, s.men[a2].team, "Player 2 runs a man of the other team")
        val y0 = s.men[a2].y; repeat(40) { Futsal.steer(s, 0f, 1f, 1); Futsal.step(s, 1f / 60) }; assertTrue(s.men[a2].y > y0 + .05f, "Player 2's man runs where Player 2 drags")
        val a1 = Futsal.activeOf(s, 0); assertEquals(0, s.men[a1].team)
        // Nobody touches anything: the match still ends, at full time or after golden goal time.
        val t = Futsal.duel(8); var n = 0; while (!t.over && n < 60 * 400) { Futsal.step(t, 1f / 60); t.events.clear(); n++ }
        assertTrue(t.over); assertTrue(t.us < 5 || t.them < 5); assertEquals(if (t.us > t.them) 0 else if (t.them > t.us) 1 else -1, Futsal.duelWinner(t))
        // Both play: each steers at the ball and shoots at the other goal; first to five or the most at full time.
        val p = Futsal.duel(12); n = 0
        while (!p.over && n < 60 * 400) { for (team in 0..1) { val m = p.men[Futsal.activeOf(p, team)]; val up = if (team == 0) -1f else 1f
            val goalY = if (team == 0) 0f else Futsal.L
            if (p.owner == Futsal.activeOf(p, team)) { if (kotlin.math.abs(m.y - goalY) > .32f) Futsal.steer(p, (.5f - m.x) * 2f, up, team) else Futsal.swipe(p, (.5f + (if (n % 2 == 0) .1f else -.1f) - m.x), goalY - m.y, .85f, team) }
            else Futsal.steer(p, p.bx - m.x, p.by - m.y, team) }
            Futsal.step(p, 1f / 60); p.events.clear(); n++ }
        println("futsal for two: ${p.us}-${p.them} in ${p.time.toInt()} s"); assertTrue(p.over); assertTrue(p.us + p.them > 0, "goals happen")
        if (maxOf(p.us, p.them) >= 5) assertTrue(p.time < p.length + 60f)
        val next = Futsal.duel(13, p.also { it.wins = 1 }); assertEquals(1, next.wins); assertTrue(next.two)
    }

    @Test fun pictures() {
        fun json(s: FutsalState) = GameSaveJson.encodeToString(FutsalState.serializer(), s)
        fun at(t: Float) = Futsal.duel(41).also { s -> while (s.time < t && !s.over) { Futsal.step(s, 1f / 60); s.events.clear() } }
        GameScreen("duel2p_futsal", g, false).use { v -> val d = Duel2pScreen(v); d.friends(); v.wait(1500); v.shot("start")
            d.twoDrags(.5f to .8f, .5f to .65f, .5f to .2f, .45f to .35f, 1200) { v.shot("both") }; v.wait(500); v.shot("after"); assertTrue(d.saved()!!.contains("\"two\":true")) }
        GameScreen("duel2p_futsal", g, true, 2340, 1080, 2.75f).use { v -> Duel2pScreen(v).friends(json(at(50f))); v.wait(900); v.shot("side") }
        GameScreen("duel2p_futsal", g, false, 720, 1280, 2.1f).use { v -> Duel2pScreen(v).friends(json(at(70f))); v.wait(900); v.shot("small") }
        GameScreen("duel2p_futsal", g, false, 1280, 800, 1f).use { v -> Duel2pScreen(v).friends(json(at(30f))); v.wait(900); v.shot("desk") }
        // Half a second before full time with Player 1 ahead: the match ends and the result card shows.
        val end = at(30f).also { it.us = 2; it.them = 1; it.time = it.length - .5f }
        GameScreen("duel2p_futsal", g, true).use { v -> val d = Duel2pScreen(v); d.friends(json(end)); v.wait(3000); v.shot("won"); assertNotNull(d.textAt("Player 1 wins")) }
    }
}

class Duel2pKabaddiTest {
    private val g get() = GameCatalog500.byId("penalty_kick")!!.copy(id = "kabaddi_raid", title = "Kabaddi Raid", subtitle = "Touch, run home, tackle together")

    @Test fun matchForTwo() {
        val s = Kabaddi.duel(4); assertTrue(s.two); assertEquals(0, s.turn, "Player 1 raids first")
        var n = 0; while (s.phase != 1 && n < 600) { Kabaddi.step(s, 1f / 60); n++ }; assertEquals(1, s.phase)
        assertFalse(Kabaddi.tackle(s, 0), "the raider's side cannot tackle"); val r = s.men[s.raider]; val y0 = r.y
        repeat(40) { Kabaddi.steer(s, 0f, -1f, 0); Kabaddi.step(s, 1f / 60) }; assertTrue(s.phase != 1 || kotlin.math.abs(s.men[s.raider].y - y0) > .03f, "Player 1 steers the raider")
        // A whole match where both raid towards the others and tackle when close: it ends and has a winner or a draw.
        val p = Kabaddi.duel(9); n = 0
        while (!p.over && n < 60 * 900) { if (p.phase == 1) { val rd = p.men[p.raider]; val foe = p.men.filter { it.team != p.turn && !it.out }.minByOrNull { (it.x - rd.x) * (it.x - rd.x) + (it.y - rd.y) * (it.y - rd.y) }
            if (foe != null && p.tags == 0) Kabaddi.steer(p, foe.x - rd.x, foe.y - rd.y, p.turn) else Kabaddi.steer(p, 0f, if (p.turn == 0) 1f else -1f, p.turn)
            if (foe != null && (foe.x - rd.x) * (foe.x - rd.x) + (foe.y - rd.y) * (foe.y - rd.y) < .01f && n % 20 == 0) Kabaddi.tackle(p, 1 - p.turn) }
            Kabaddi.step(p, 1f / 60); p.events.clear(); n++ }
        println("kabaddi for two: ${p.us}-${p.them} in ${p.time.toInt()} s"); assertTrue(p.over); assertTrue(p.us + p.them > 0)
        val next = Kabaddi.duel(10, p.also { it.p1 = 1 }); assertEquals(1, next.turn, "the other side raids first next time"); assertTrue(next.two)
    }

    @Test fun pictures() {
        fun json(s: KabaddiState) = GameSaveJson.encodeToString(KabaddiState.serializer(), s)
        fun at(t: Float, turn: Int) = Kabaddi.duel(41).also { s -> var n = 0; while ((n < t * 60 || s.turn != turn || s.phase != 1 || s.time < 2.5f) && !s.over && n < 60 * 600) { Kabaddi.step(s, 1f / 60); s.events.clear(); n++ } }
        GameScreen("duel2p_kabaddi", g, false).use { v -> val d = Duel2pScreen(v); d.friends(); v.wait(1800); v.shot("start")
            d.twoDrags(.5f to .8f, .55f to .6f, .5f to .2f, .5f to .3f, 1500) { v.shot("both") }; v.wait(600); v.shot("after") }
        GameScreen("duel2p_kabaddi", g, true, 2340, 1080, 2.75f).use { v -> Duel2pScreen(v).friends(json(at(30f, 1))); v.wait(1500); v.shot("side") }
        GameScreen("duel2p_kabaddi", g, false, 720, 1280, 2.1f).use { v -> Duel2pScreen(v).friends(json(at(40f, 0))); v.wait(1500); v.shot("small") }
        GameScreen("duel2p_kabaddi", g, false, 1280, 800, 1f).use { v -> Duel2pScreen(v).friends(json(at(20f, 1))); v.wait(1500); v.shot("desk") }
    }
}

class Duel2pKiteTest {
    private val g get() = GameCatalog500.byId("penalty_kick")!!.copy(id = "kite_fighter", title = "Kite Fighter", subtitle = "Cut the rival kites over the old city")

    @Test fun fightForTwo() {
        val s = Kite.duel(4); assertTrue(s.two); assertNotNull(s.foe); assertTrue(s.me.x < .5f && s.foe!!.x > .5f, "one kite each side")
        repeat(90) { Kite.hold(s, .3f, .4f); Kite.hold2(s, .7f, .3f); Kite.step(s, 1f / 30) }
        assertTrue(s.me.x < .45f, "Player 1's kite follows Player 1"); assertTrue(s.foe!!.x > .55f && s.foe!!.y < .6f, "Player 2's kite follows Player 2: ${s.foe!!.x},${s.foe!!.y}")
        // Player 1 sweeps a tight string across the other kite; Player 2 lets the string go slack: Player 1 cuts all three.
        val p = Kite.duel(6); var t = 0f; var cuts = 0
        while (!p.over && t < 600f) { val f = p.foe!!; Kite.hold(p, f.x + .05f * kotlin.math.sin(t * 3f), (f.y + .08f).coerceAtMost(.9f)); Kite.release2(p); Kite.step(p, 1f / 30); cuts += p.events.count { it.kind == "duelcut" }; p.events.clear(); t += 1f / 30 }
        println("kite for two: over ${p.over} after ${t.toInt()} s, P1 lost ${p.lost}, P2 lost ${p.lost2}")
        assertTrue(p.over); assertEquals(3, p.lost2); assertEquals(0, Kite.duelWinner(p)); assertEquals(1, p.p1); assertEquals(cuts, p.lost + p.lost2)
        val next = Kite.duel(7, p); assertEquals(1, next.p1); assertFalse(next.over)
    }

    @Test fun pictures() {
        fun json(s: KiteState) = GameSaveJson.encodeToString(KiteState.serializer(), s)
        fun at(t: Float) = Kite.duel(41).also { s -> var k = 0f; while (k < t) { Kite.hold(s, .35f, .45f); Kite.hold2(s, .65f, .4f); Kite.step(s, 1f / 30); s.events.clear(); k += 1f / 30 } }
        GameScreen("duel2p_kite", g, false).use { v -> val d = Duel2pScreen(v); d.friends(); v.wait(1500); v.shot("start")
            d.twoDrags(.2f to .6f, .4f to .35f, .8f to .6f, .6f to .3f, 1800) { v.shot("both") }; v.wait(600); v.shot("after") }
        GameScreen("duel2p_kite", g, true, 2340, 1080, 2.75f).use { v -> Duel2pScreen(v).friends(json(at(8f))); v.wait(1500); v.shot("side") }
        GameScreen("duel2p_kite", g, false, 720, 1280, 2.1f).use { v -> Duel2pScreen(v).friends(json(at(8f))); v.wait(1500); v.shot("small") }
        GameScreen("duel2p_kite", g, false, 1280, 800, 1f).use { v -> Duel2pScreen(v).friends(json(at(8f))); v.wait(1500); v.shot("desk") }
    }
}

class Duel2pGinTest {
    private val g get() = GameCatalog500.byId("gin_rummy_classic")!!
    private fun json(s: GinState) = GameSaveJson.encodeToString(GinState.serializer(), s)

    @Test fun passAndPlay() {
        var s = Gin.deal(Gin.new(1, false, 77).copy(two = true)); assertTrue(s.two)
        val first = s.turn; s = Gin.draw(s, false); assertEquals(first, s.turn); s = Gin.discard(s, s.hands[first].first { Gin.mayDiscard(s, it) })
        assertEquals(1 - first, s.turn, "then the other player"); assertEquals(s, GameSaveJson.decodeFromString(GinState.serializer(), json(s)))
    }

    @Test fun pictures() {
        val start = Gin.deal(Gin.new(1, false, 31).copy(two = true))
        GameScreen("duel2p_gin", g, false).use { v -> val d = Duel2pScreen(v); d.friends(json(start)); v.wait(2400); v.shot("cover")
            assertNotNull(d.textAt("starts")); d.tapText("Show my cards"); v.wait(900); v.shot("hand"); v.tap(.62f, .44f); v.wait(900); v.shot("drew")
            // Knock with no card chosen: nothing happens, the game says how to knock.
            v.tap(.16f, .955f); v.wait(500); v.shot("knock_unchosen")
            val now = GameSaveJson.decodeFromString(GinState.serializer(), d.saved()!!); assertEquals(GinPhase.DISCARD, now.phase, "no card was picked for the player")
            // Throw a card: the cover asks to pass the phone.
            val t = now.turn; v.tap(.5f, .81f); v.wait(300); v.tap(.5f, .81f); v.wait(1200); v.shot("pass")
            val after = GameSaveJson.decodeFromString(GinState.serializer(), d.saved()!!); assertNotEquals(t, after.turn, "a card was thrown"); assertNotNull(d.textAt("Pass to ${if (after.turn == 0) "Player 1" else "Player 2"}")); d.tapText("Show my cards"); v.wait(900); v.shot("player2") }
        GameScreen("duel2p_gin", g, true, 2340, 1080, 2.75f).use { v -> val d = Duel2pScreen(v); d.friends(json(start)); v.wait(2400); d.tapText("Show my cards"); v.wait(900); v.shot("side") }
        GameScreen("duel2p_gin", g, false, 720, 1280, 2.1f).use { v -> val d = Duel2pScreen(v); d.friends(json(start)); v.wait(2400); v.shot("small_cover") }
        GameScreen("duel2p_gin", g, false, 1280, 800, 1f).use { v -> val d = Duel2pScreen(v); d.friends(json(start)); v.wait(2400); d.tapText("Show my cards"); v.wait(900); v.shot("desk") }
    }
}
