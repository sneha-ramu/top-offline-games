package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import com.topgames.ui.games.CricketPlay
import com.topgames.ui.games.cricketPlay
import com.topgames.ui.games.cricketSlot
import com.topgames.ui.games.setCricketPlay
import com.topgames.ui.games.setFriends
import kotlin.math.PI
import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.*

class CricketTest {
    /** A person: swings [steady] seconds off on average, into the widest gap he sees, and lifts the ball when runs are needed fast. */
    private fun face(s: CricketState, steady: Float, r: Random, bold: Float = 1.4f): CricketState {
        val d = Cricket.nextBall(s); val men = Cricket.fielders(s); val off = (r.nextFloat() + r.nextFloat() + r.nextFloat() - 1.5f) * 2f * steady
        var dir = 0f; var top = -1f; for (a in -100..100 step 10) { val w = a * PI.toFloat() / 180f; val gap = men.drop(2).minOf { abs(kotlin.math.atan2(it.x, it.z) - w) }; if (gap > top) { top = gap; dir = w } }
        val rate = if (s.endless || s.match > 0 && s.innings == 0) bold else s.needed / s.ballsLeft.toFloat()
        val hit = Cricket.strike(s, d, d.timeAt(Cricket.MEET) - Cricket.SWING + off, dir, rate > 1.3f && r.nextFloat() < .6f, force = .6f + .4f * r.nextFloat())
        if (hit.speed == null) return Cricket.add(s, if (Cricket.bowled(d)) Cricket.OUT else 0)
        val p = Cricket.play(s, hit); return Cricket.add(s, if (p.ending == Ending.CAUGHT) Cricket.OUT else if (p.chance > .6f) (if (p.extraWorks) p.runs + 1 else Cricket.OUT) else p.runs)
    }
    private fun bowl(s: CricketState, r: Random, good: Boolean, sharp: Float? = null): CricketState {
        val style = if (good) r.nextInt(4) else 0; val bz = if (good) (if (r.nextInt(3) > 0) 1.5f else 6f) else 4f + r.nextFloat() * 4
        val d = Cricket.ownBall(s, style, if (good) .05f else .2f, bz, if (r.nextBoolean()) 1f else -1f, if (good) .85f else .5f); val c = if (sharp == null) Cricket.answer(s, d) else Cricket.answer(s, d, sharp); val hit = Cricket.strike(s, d, c.swipe, c.dir, c.lofted, .3f, c.force)
        val t = Cricket.remember(s, d); if (hit.speed == null) return Cricket.add(t, if (Cricket.bowled(d)) Cricket.OUT else 0)
        val p = Cricket.play(s, hit); return Cricket.add(t, if (p.ending == Ending.CAUGHT) Cricket.OUT else p.runs)
    }

    @Test fun levelsCanBeWon() {
        var worst = ""
        for (level in listOf(1, 2, 3, 4, 5, 6, 7, 8, 10, 12, 13, 15, 16, 20, 25, 28, 30, 45, 60)) {
            val wins = (1..60).count { seed -> val r = Random(seed); var s = Cricket.new(level, seed, false); while (!Cricket.over(s)) s = if (s.bowling) bowl(s, r, true) else face(s, .035f, r); Cricket.won(s) }
            val s = Cricket.new(level, 1, false); println("level $level ${if (s.bowling) "bowl" else "bat"} overs ${s.overs} target ${s.target}: won $wins of 60")
            worst += if (wins < (if (level <= 3) 45 else 18)) "level $level won only $wins of 60. " else ""
        }
        assertEquals("", worst)
    }

    @Test fun everyBallHasAResultAndAllRunsHappen() {
        val all = HashMap<Int, Int>(); var total = 0
        for (steady in listOf(.02f, .04f, .07f)) { val seen = HashMap<Int, Int>(); var balls = 0; var innings = 0; var runs = 0
        repeat(80) { seed -> val r = Random(seed); var s = Cricket.new(1, seed, true); while (!Cricket.over(s) && s.balls < 60) { s = face(s, steady, r); seen[s.log.last()] = (seen[s.log.last()] ?: 0) + 1; balls++ }; innings++; runs += s.runs }
        println("$balls balls, steady $steady, ${runs / innings} an innings: " + seen.toSortedMap().map { "${it.key}: ${it.value * 100 / balls}%" }); seen.forEach { (k, v) -> all[k] = (all[k] ?: 0) + v }; total += balls }
        for (x in listOf(-1, 0, 1, 2, 4, 6)) assertTrue((all[x] ?: 0) > total / 200, "hardly ever $x")
    }

    @Test fun timingTellsTheTruth() {
        val s = Cricket.new(3, 5, false); val d = Cricket.nextBall(s); val t = d.timeAt(Cricket.MEET) - Cricket.SWING
        assertEquals(Timing.PERFECT, Cricket.strike(s, d, t, 0f, false).timing); assertEquals(Timing.MISS_EARLY, Cricket.strike(s, d, t - .3f, 0f, false).timing); assertEquals(Timing.MISS_LATE, Cricket.strike(s, d, t + .3f, 0f, false).timing)
        assertTrue(Cricket.strike(s, d, t - .12f, 0f, false).speed!!.x < 0, "early goes left"); assertTrue(Cricket.strike(s, d, t + .075f, 0f, false).speed!!.x > 0, "late goes right")
        assertEquals(Cricket.MEET, d.at(d.timeAt(Cricket.MEET)).z, .01f); assertEquals(Cricket.BALL, d.at(d.bounceAt).y, .01f)
        assertEquals(s, GameSaveJson.decodeFromString(CricketState.serializer(), GameSaveJson.encodeToString(CricketState.serializer(), s)))
    }

    private fun json(s: CricketState) = GameSaveJson.encodeToString(CricketState.serializer(), s)
    /** Waits for the ball and swipes at the right moment. [off] seconds late. */
    private fun SportScreen.face(s: CricketState, dx: Float, dy: Float, off: Float = 0f, before: (() -> Unit)? = null) {
        val d = Cricket.nextBall(s); tap(.5f, .5f); val ms = ((2.2f + d.timeAt(Cricket.MEET) - Cricket.SWING + off) * 1000).toInt() - 112 - 64
        val stop = ((2.2f + d.bounceAt * .6f) * 1000).toInt() - 112; wait(stop); before?.invoke(); wait(ms - stop); drag(.5f, .6f, .5f + dx, .6f + dy, 48)
    }

    @Test fun playOnScreen() {
        val g = GameCatalog500.byId("super_over_cricket")!!
        val s = (1..400).map { CricketState(6, it, overs = 2, wicketsAllowed = 4, target = 19, runs = 9, wickets = 1, balls = 6, log = listOf(1, 4, 0, -1, 2, 2)) }.first { x -> val d = Cricket.nextBall(x); val h = Cricket.strike(x, d, d.timeAt(Cricket.MEET) - Cricket.SWING, .3f, true); h.speed != null && Cricket.play(x, h).ending == Ending.SIX }
        SportScreen("cricket", g, false, level = 6, save = json(s)).use { v -> v.wait(500); v.shot("start"); v.shot("wait"); v.tap(.86f, .95f)
        }
        SportScreen("cricket", g, true, level = 6, save = json(s)).use { v -> v.wait(300); v.tap(.2f, .945f); v.face(s, .03f, -.10f) { v.shot("ball") }; v.shot("swing"); v.wait(60); v.shot("hit"); v.wait(350); v.shot("fly1"); v.wait(900); v.shot("fly2"); v.wait(1300); v.shot("fly3"); v.wait(900); v.shot("six") }
        SportScreen("cricket2", g, false, level = 6, save = json(s)).use { v -> v.wait(300); v.face(s, -.12f, -.03f, -.07f); v.wait(1200); v.shot("field1"); v.wait(1000); v.shot("field2"); v.wait(900); v.shot("field3"); v.wait(900); v.shot("field4"); v.wait(900); v.shot("field5") }
        val b = (1..400).map { s.copy(seed = it) }.first { Cricket.bowled(Cricket.nextBall(it)) }
        SportScreen("cricket3", g, false, level = 6, save = json(b)).use { v -> v.wait(300); v.tap(.5f, .5f); v.wait(1700); v.shot("jump"); v.wait(480); v.shot("release"); v.wait((Cricket.nextBall(b).timeAt(0f) * 1000).toInt() + 250); v.shot("bowled"); v.wait(350); v.shot("bowled2") }
        SportScreen("cricket4", g, false, level = 8, save = json(Cricket.new(8, 3, false))).use { v -> v.wait(500); v.shot("aim0"); v.drag(.5f, .7f, .53f, .62f) { v.shot("aim") }; v.wait(400); v.shot("pace"); v.tap(.5f, .5f); v.wait(900); v.shot("run"); v.wait(600); v.shot("bowl"); v.wait(500); v.shot("bowl2"); v.wait(500); v.shot("bowl3"); v.wait(900); v.shot("bowl4") }
        SportScreen("cricket", g, false, 1280, 800, 1f, endless = true).use { it.wait(700); it.shot("desk") }
        SportScreen("cricket", g, true, 2340, 1080, 2.75f, level = 5).use { it.wait(700); it.shot("side") }
        SportScreen("cricket", g, false, 720, 1280, 2.1f, level = 8).use { it.wait(700); it.shot("small") }
        for (i in 0..3) SportScreen("cricket", g, i == 1, guide = true).use { v -> repeat(i) { v.tap(.6f, .74f); v.wait(500) }; v.wait(1500); v.shot("guide$i") }
    }

    // ==================== A MATCH AGAINST THE COMPUTER ====================

    /** A whole match played by the person above: bat, bowl, and super overs while the scores stay level. */
    /** A match from first ball to result. The default player is a fair one: a little off with the timing and only sometimes going over the top. */
    private fun playMatch(level: Int, seed: Int, kind: Int, steady: Float = .05f, sharp: Float? = null, bold: Float = 1.2f): CricketState {
        val r = Random(seed); var s = if (kind == Cricket.MATCH) Cricket.match(level, seed) else Cricket.superOver(level, seed); var parts = 0
        while (true) {
            var balls = 0; while (!Cricket.over(s)) { s = if (s.bowling) bowl(s, r, true, sharp) else face(s, steady, r, bold); assertTrue(++balls <= 12, "an innings has at most 12 balls") }
            when (Cricket.result(s)) { null -> s = Cricket.chase(s); 0 -> s = Cricket.breakTie(s); else -> return s }
            assertTrue(++parts < 40, "a match always ends")
        }
    }

    @Test fun teamMatchFromFirstBallToResult() {
        var s = Cricket.match(5, 42)
        assertEquals(Cricket.MATCH, s.match); assertEquals(2, s.overs); assertEquals(3, s.wicketsAllowed); assertFalse(s.bowling); assertEquals(0, s.innings); assertFalse(Cricket.over(s)); assertNull(Cricket.result(s))
        for (r in listOf(4, 1, 0, 6, Cricket.OUT, 2, 1, 1, 0, 4, 2)) s = Cricket.add(s, r)
        assertFalse(Cricket.over(s), "eleven balls: the innings goes on"); assertFalse(Cricket.won(s)); assertFalse(Cricket.lost(s), "a match is never a level")
        s = Cricket.add(s, 1); assertTrue(Cricket.over(s), "two overs bowled"); assertNull(Cricket.result(s), "only your innings is done"); assertEquals(22, s.runs)
        s = Cricket.chase(s)
        assertTrue(s.bowling, "now you bowl"); assertEquals(1, s.innings); assertEquals(23, s.target); assertEquals(22, s.firstRuns); assertEquals(1, s.firstWickets); assertEquals(12, s.firstBalls)
        assertEquals(0, s.runs); assertEquals(0, s.balls); assertTrue(s.log.isEmpty()); assertEquals(12, s.ballsLeft); assertEquals(115, Cricket.rateTenths(s), "23 from 12 balls is 11.5 an over")
        for (r in listOf(6, 0, 1, Cricket.OUT, 4, 0, 2, Cricket.OUT, 1, 0, 2)) s = Cricket.add(s, r)
        assertFalse(Cricket.over(s)); assertEquals(16, s.runs); assertEquals(7, s.needed)
        s = Cricket.add(s, 4); assertTrue(Cricket.over(s)); assertEquals(1, Cricket.result(s), "20 is short of 23"); assertEquals("by 2 runs", Cricket.margin(s))
        assertEquals(listOf(1, 0), Cricket.tallyAfter(s))
        val next = Cricket.rematch(s, 77)
        assertEquals(Cricket.MATCH, next.match); assertEquals(0, next.innings); assertFalse(next.bowling); assertEquals(0, next.runs); assertEquals(listOf(1, 0), next.tally); assertTrue(next.tied.isEmpty())

        // The computer gets there with balls to spare: the chase stops at once.
        var t = Cricket.chase(Cricket.add(Cricket.add(Cricket.match(2, 3), 6), Cricket.OUT).let { var x = it; while (!Cricket.over(x)) x = Cricket.add(x, 0); x })
        assertEquals(7, t.target); t = Cricket.add(Cricket.add(t, 4), Cricket.OUT); assertFalse(Cricket.over(t)); t = Cricket.add(t, 4)
        assertTrue(Cricket.over(t)); assertEquals(-1, Cricket.result(t)); assertEquals("with 2 wickets left", Cricket.margin(t)); assertEquals(listOf(0, 1), Cricket.tallyAfter(t))
        // Bowled out before the end also ends it.
        var u = Cricket.chase(Cricket.add(Cricket.match(2, 4), 1)); repeat(3) { u = Cricket.add(u, Cricket.OUT) }; assertTrue(Cricket.over(u)); assertEquals(1, Cricket.result(u), "all out for 0, one short of 1"); assertEquals("by 1 run", Cricket.margin(u))
    }

    @Test fun aTieGoesToASuperOver() {
        var s = Cricket.match(3, 7); repeat(12) { s = Cricket.add(s, 1) }; s = Cricket.chase(s); assertEquals(13, s.target)
        repeat(11) { s = Cricket.add(s, 1) }; assertFalse(Cricket.over(s)); s = Cricket.add(s, 1)
        assertTrue(Cricket.over(s)); assertEquals(0, Cricket.result(s), "12 all"); assertEquals("", Cricket.margin(s)); assertEquals(listOf(0, 0), Cricket.tallyAfter(s))
        s = Cricket.breakTie(s)
        assertTrue(Cricket.isSuperOver(s)); assertEquals(1, s.overs); assertEquals(2, s.wicketsAllowed); assertEquals(0, s.innings); assertFalse(s.bowling); assertEquals(0, s.runs); assertEquals(6, s.ballsLeft)
        assertEquals(listOf(listOf(12, 0, 12, 12, 0, 12)), s.tied); assertNull(Cricket.result(s))
        for (r in listOf(6, Cricket.OUT, 4)) s = Cricket.add(s, r); assertFalse(Cricket.over(s)); s = Cricket.add(s, Cricket.OUT)
        assertTrue(Cricket.over(s), "two wickets end a super over"); assertEquals(10, s.runs)
        s = Cricket.chase(s); assertEquals(11, s.target); assertTrue(s.bowling); assertEquals(6, s.ballsLeft)
        for (r in listOf(2, 2, Cricket.OUT, 1, 0)) s = Cricket.add(s, r); s = Cricket.add(s, Cricket.OUT)
        assertEquals(1, Cricket.result(s)); assertEquals("by 5 runs", Cricket.margin(s)); assertEquals(listOf(1, 0), Cricket.tallyAfter(s))
        // Level again in the super over: another one.
        var t = Cricket.chase(Cricket.add(Cricket.breakTie(Cricket.chase(Cricket.match(1, 1)).let { var x = it; repeat(12) { x = Cricket.add(x, 0) }; x }), 4))
        assertEquals(1, t.tied.size); repeat(5) { t = Cricket.add(t, 0) }; t = Cricket.add(t, 4); assertTrue(Cricket.over(t))
        // The computer needed 5 and made 4: level again.
        assertEquals(0, Cricket.result(t)); t = Cricket.breakTie(t); assertEquals(2, t.tied.size); assertTrue(Cricket.isSuperOver(t))
        // A super over on its own works the same way.
        var q = Cricket.superOver(4, 9); assertTrue(Cricket.isSuperOver(q)); assertEquals(Cricket.SUPER, q.match); assertEquals(1, q.overs); assertEquals(2, q.wicketsAllowed)
        repeat(6) { q = Cricket.add(q, 2) }; q = Cricket.chase(q); assertEquals(13, q.target); q = Cricket.add(q, Cricket.OUT); q = Cricket.add(q, Cricket.OUT)
        assertEquals(1, Cricket.result(q)); assertEquals(Cricket.SUPER, Cricket.rematch(q, 5).match); assertEquals(listOf(1, 0), Cricket.rematch(q, 5).tally)
    }

    @Test fun matchesAreFairAndAlwaysEnd() {
        var bad = ""; val rate = mutableMapOf<Int, Int>()
        for (level in listOf(1, 3, 6, 10, 15, 25, 40)) {
            val results = (1..80).map { playMatch(level, it, Cricket.MATCH) }; val wins = results.count { Cricket.result(it) == 1 }; val supers = results.count { it.tied.isNotEmpty() }
            val firsts = results.map { if (it.tied.isEmpty()) it.firstRuns else it.tied[0][0] }.average(); val theirs = results.map { if (it.tied.isEmpty()) it.runs else it.tied[0][3] }.average()
            println("match level $level (computer ${Cricket.teamSkill(level)}): you won $wins of 80, $supers went to a super over, you made ${firsts.toInt()} and they made ${theirs.toInt()} on average")
            rate[level] = wins; if (wins < (if (level <= 3) 40 else 16) || wins > 78) bad += "level $level won $wins of 80. "
        }
        if (rate.getValue(40) > rate.getValue(1) - 6) bad += "the computer is not stronger at level 40 (${rate[40]}) than at level 1 (${rate[1]}). "
        for (level in listOf(1, 10, 30)) { val wins = (1..80).count { Cricket.result(playMatch(level, it, Cricket.SUPER)) == 1 }; println("super over level $level: you won $wins of 80"); if (wins < 16 || wins > 78) bad += "super over level $level won $wins of 80. " }
        assertEquals("", bad)
    }

    @Test fun aMatchIsSavedAndResumedMidway() {
        var s = Cricket.match(6, 11); for (r in listOf(4, 6, 1, Cricket.OUT, 2, 0, 1, 1, 0, 4, 6, 1)) s = Cricket.add(s, r)
        s = Cricket.chase(s); for (r in listOf(6, 6, 4, 4, 2, Cricket.OUT, 1, 0, 1, 1, 0, 1)) s = Cricket.add(s, r); assertEquals(0, Cricket.result(s))
        s = Cricket.chase(Cricket.add(Cricket.add(Cricket.breakTie(s), 4), Cricket.OUT)); s = Cricket.add(s, 2); s = s.copy(tally = listOf(3, 2))
        assertEquals(1, s.innings); assertEquals(1, s.tied.size); assertEquals(2, s.runs)
        assertEquals(s, GameSaveJson.decodeFromString(CricketState.serializer(), GameSaveJson.encodeToString(CricketState.serializer(), s)))
        // A save from before matches existed still opens as a level.
        val old = GameSaveJson.decodeFromString(CricketState.serializer(), """{"level":3,"seed":5,"overs":1,"wicketsAllowed":2,"target":9,"runs":4,"balls":2,"two":false,"batter":0,"tally":[0,0,0]}""")
        assertEquals(0, old.match); assertEquals(4, old.runs); assertFalse(Cricket.over(old))
    }

    private fun SportScreen.play(p: CricketPlay, s: CricketState? = null) {
        if (s != null) LocalVaultStorage().saveSlot(cricketSlot(game.id, p), json(s))
        store.setCricketPlay(game.id, p); wait(900)
    }
    private fun SportScreen.savedIn(p: CricketPlay) = store.loadGameJson(cricketSlot(game.id, p))?.let { GameSaveJson.decodeFromString(CricketState.serializer(), it) }

    @Test fun noGameForTwoInCricket() {
        val g = GameCatalog500.byId("super_over_cricket")!!
        SportScreen("cricket_modes", g, false, level = 3).use { v -> val d = Duel2pScreen(v)
            assertNull(d.textAt("2 players"), "no button for two players"); assertNotNull(d.textAt("Levels", exact = true), "the button that chooses how to play")
            // Even with the old switch for two players on, cricket stays against the computer.
            v.store.setFriends(g.id, true); v.wait(900)
            assertEquals(CricketPlay.LEVELS, cricketPlay(g.id, v.store.state.value)); assertNull(d.textAt("2 players")); assertNull(d.textAt("Player 1")); assertNull(d.textAt("Pass the phone"))
            d.tapText("Levels", exact = true); v.wait(500); v.shot("menu")
            for (w in listOf("Team match", "Super over", "Endless")) assertNotNull(d.textAt(w, exact = true), "the menu offers $w")
            assertNull(d.textAt("Friends on this phone")); assertNull(d.textAt("2 players"))
            d.tapText("Team match", exact = true); v.wait(900)
            assertEquals(CricketPlay.MATCH, cricketPlay(g.id, v.store.state.value), "chosen from the menu"); v.shot("match_first")
            assertNotNull(d.textAt("Yet to bat")); assertNotNull(d.textAt("Match", exact = true), "the button shows the way chosen")
        }
    }

    @Test fun matchOnScreen() {
        val g = GameCatalog500.byId("super_over_cricket")!!
        // Batting first, a few balls in.
        var bat = Cricket.match(5, 21); for (r in listOf(1, 4, 0, 6, Cricket.OUT, 2, 1)) bat = Cricket.add(bat, r)
        var first = bat; while (!Cricket.over(first)) first = Cricket.add(first, 1)
        val chase = Cricket.chase(first).let { var x = it; for (r in listOf(2, 6, 0, Cricket.OUT, 1)) x = Cricket.add(x, r); x }
        val won = chase.let { var x = it; while (!Cricket.over(x)) x = Cricket.add(x, 0); x }
        val lost = chase.let { var x = it; while (!Cricket.over(x)) x = Cricket.add(x, 6); x }
        val tie = Cricket.chase(first).let { var x = it; for (r in listOf(6, 6, 4, 1, 1, 1, 0, 0, 0, 0, 0, 0)) x = Cricket.add(x, r); x }
        assertEquals(0, Cricket.result(tie))
        val superBat = Cricket.breakTie(tie).let { var x = it; for (r in listOf(4, 1, Cricket.OUT)) x = Cricket.add(x, r); x }
        val superBreak = superBat.let { var x = it; while (!Cricket.over(x)) x = Cricket.add(x, 2); x }
        val superWon = Cricket.chase(superBreak).let { var x = it; while (!Cricket.over(x)) x = Cricket.add(x, Cricket.OUT); x }
        for (dark in listOf(false, true)) {
            SportScreen("cricket_match", g, dark, level = 5).use { v -> val d = Duel2pScreen(v); v.play(CricketPlay.MATCH, bat); v.wait(400); v.shot("bat")
                assertNotNull(d.textAt("Team match", exact = false)); assertNotNull(d.textAt("Yet to bat")); assertNotNull(d.textAt("${bat.runs}/${bat.wickets}")) }
            SportScreen("cricket_match", g, dark, level = 5).use { v -> val d = Duel2pScreen(v); v.play(CricketPlay.MATCH, first); v.wait(500); v.shot("break")
                assertNotNull(d.textAt("Innings break")); d.tapText("Bowl", exact = true); v.wait(1400); v.shot("bowl")
                assertNotNull(d.textAt("Target ${first.runs + 1}")); assertEquals(1, v.savedIn(CricketPlay.MATCH)!!.innings, "the chase is saved at once") }
            SportScreen("cricket_match", g, dark, level = 5).use { v -> v.play(CricketPlay.MATCH, chase); v.wait(2600); v.shot("chase") }
            SportScreen("cricket_match", g, dark, level = 5).use { v -> val d = Duel2pScreen(v); v.play(CricketPlay.MATCH, won); v.wait(500); v.shot("won")
                assertNotNull(d.textAt("You win!")); assertNotNull(d.textAt("Won 1")); d.tapText("Play again"); v.wait(1200); v.shot("again")
                val next = v.savedIn(CricketPlay.MATCH)!!; assertEquals(0, next.innings); assertEquals(0, next.balls); assertEquals(listOf(1, 0), next.tally) }
            SportScreen("cricket_match", g, dark, level = 5).use { v -> val d = Duel2pScreen(v); v.play(CricketPlay.MATCH, tie); v.wait(500); v.shot("tie")
                assertNotNull(d.textAt("It's a tie!")); d.tapText("Play the super over"); v.wait(1200); v.shot("super")
                val sup = v.savedIn(CricketPlay.MATCH)!!; assertTrue(Cricket.isSuperOver(sup)); assertEquals(0, sup.innings); assertNotNull(d.textAt("Super over", exact = false)) }
            SportScreen("cricket_match", g, dark, level = 5).use { v -> val d = Duel2pScreen(v); v.play(CricketPlay.MATCH, superBreak); v.wait(500); v.shot("super_break"); assertNotNull(d.textAt("Super over break")) }
            SportScreen("cricket_match", g, dark, level = 5).use { v -> val d = Duel2pScreen(v); v.play(CricketPlay.MATCH, superWon); v.wait(500); v.shot("super_won"); assertNotNull(d.textAt("You win!")); assertNotNull(d.textAt("Super over", exact = true)) }
        }
        SportScreen("cricket_match", g, false, level = 5).use { v -> val d = Duel2pScreen(v); v.play(CricketPlay.MATCH, lost); v.wait(500); v.shot("lost"); assertNotNull(d.textAt("The computer wins")) }
        SportScreen("cricket_match", g, false, level = 5).use { v -> v.play(CricketPlay.SUPER); v.wait(600); v.shot("super_mode") }
        SportScreen("cricket_match", g, false, 720, 1280, 2.1f, level = 5).use { v -> v.play(CricketPlay.MATCH, chase); v.wait(2600); v.shot("small_chase") }
        SportScreen("cricket_match", g, false, 720, 1280, 2.1f, level = 5).use { v -> v.play(CricketPlay.MATCH, superWon); v.wait(500); v.shot("small_won") }
        SportScreen("cricket_match", g, true, 2340, 1080, 2.75f, level = 5).use { v -> v.play(CricketPlay.MATCH, chase); v.wait(2600); v.shot("side") }
        SportScreen("cricket_match", g, false, 2340, 1080, 2.75f, level = 5).use { v -> v.play(CricketPlay.MATCH, first); v.wait(500); v.shot("side_break") }
        SportScreen("cricket_match", g, false, 1280, 800, 1f, level = 5).use { v -> v.play(CricketPlay.MATCH, bat); v.wait(500); v.shot("desk") }
        // Each level opens with its goal in one line.
        SportScreen("cricket_goal", g, false, level = 6).use { v -> v.wait(700); v.shot("level") }
        SportScreen("cricket_goal", g, true, level = 8).use { v -> v.wait(700); v.shot("bowl_level") }
    }

    @Test fun aMatchIsPlayedSavedResumedAndStartedAfresh() {
        val g = GameCatalog500.byId("super_over_cricket")!!
        var s = Cricket.match(5, 31); for (r in listOf(1, 4, 0, 6, 2, 1)) s = Cricket.add(s, r)
        SportScreen("cricket_resume", g, false, level = 5).use { v -> v.play(CricketPlay.MATCH, s); v.face(s, .03f, -.10f); v.wait(5000); v.shot("after")
            val after = v.savedIn(CricketPlay.MATCH)!!; assertEquals(Cricket.MATCH, after.match); assertEquals(7, after.balls, "the ball is saved"); assertEquals(0, after.innings) }
        // Leave and come back: the match is where it was.
        SportScreen("cricket_resume", g, false, level = 5, keep = true).use { v -> val d = Duel2pScreen(v); v.wait(600); v.shot("back")
            val back = v.savedIn(CricketPlay.MATCH)!!; assertEquals(CricketPlay.MATCH, cricketPlay(g.id, v.store.state.value)); assertEquals(7, back.balls)
            assertNotNull(d.textAt("${back.runs}/${back.wickets}"), "the scoreboard shows the saved score")
            // New game: a fresh match.
            v.store.startNewGame(g); v.wait(900); v.shot("fresh")
            val fresh = v.savedIn(CricketPlay.MATCH); assertTrue(fresh == null || fresh.balls == 0 && fresh.innings == 0 && fresh.runs == 0, "New game starts afresh: $fresh") }
    }
}
