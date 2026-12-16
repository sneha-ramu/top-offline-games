package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import com.topgames.ui.games.DuoSave
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SnookerTest {
    /** A table with only the given balls up. */
    private fun state(balls: Map<Int, Pair<Float, Float>>, onColour: Boolean = false, scores: List<Int> = listOf(0, 0)) =
        SnookerState(3, 5, xs = List(22) { balls[it]?.first ?: 0f }, ys = List(22) { balls[it]?.second ?: 0f }, down = (1..21).filter { it !in balls }, onColour = onColour, inHand = false, breakOff = false, scores = scores)

    /** Aims the white straight through [b] into the top left pocket from a little way off. */
    private fun potLeftTop(b: Int, extra: Map<Int, Pair<Float, Float>>, onColour: Boolean = false, scores: List<Int> = listOf(0, 0)): SnookerResult {
        val bx = .30f; val by = .30f; val d = .7071f
        val s = state(mapOf(0 to (bx + .35f * d to by + .35f * d), b to (bx to by)) + extra, onColour, scores)
        return Snooker.play(s, SnookerShot(atan2(-d, -d), .30f, 0f, -.5f))
    }

    @Test fun packIsTightAndSpotsAreFree() {
        for (lv in listOf(1, 7, 13)) { val s = Snooker.new(lv, 7, false, false); val up = (0..21).filter { s.up(it) }
            assertEquals(Snooker.redsFor(lv), s.redsLeft)
            for (a in up) for (b in up) if (a < b) assertTrue(hypot(s.xs[a] - s.xs[b], s.ys[a] - s.ys[b]) > Snooker.R * 2 - .0002f, "$a and $b lie inside each other") }
        val c = Snooker.new(9, 3, false, false); assertTrue(c.challenge); assertEquals(Snooker.targetFor(9), c.target)
        for (a in 0..21) for (b in a + 1..21) if (c.up(a) && c.up(b)) assertTrue(hypot(c.xs[a] - c.xs[b], c.ys[a] - c.ys[b]) > Snooker.R * 2, "line-up: $a and $b touch")
    }

    @Test fun rulesAreRight() {
        val far = mapOf(21 to Snooker.Spots[5], 20 to Snooker.Spots[4], 19 to Snooker.Spots[3], 16 to Snooker.Spots[0], 17 to Snooker.Spots[1], 18 to Snooker.Spots[2], 5 to (1.3f to 2.2f))
        // A red down: one point, the same player goes on and is now on a colour.
        val red = potLeftTop(1, far); assertEquals(SnookerNote.POTTED, red.note); assertEquals(1, red.state.scores[0]); assertEquals(0, red.state.turn); assertTrue(red.state.onColour); assertFalse(red.state.up(1))
        // A colour while on a red: a foul worth its value, at least four, and it comes back on its spot.
        val black = potLeftTop(21, far - 21 + (2 to (1.3f to 2.4f)))
        assertEquals(SnookerNote.FOUL, black.note); assertEquals(7, black.state.scores[1]); assertEquals(1, black.state.turn); assertTrue(black.state.up(21))
        assertEquals(Snooker.Spots[5].first, black.state.xs[21], .001f); assertEquals(Snooker.Spots[5].second, black.state.ys[21], .001f)
        // On a colour: the blue scores five and goes back.
        val blue = potLeftTop(19, far - 19, onColour = true); assertEquals(5, blue.state.scores[0]); assertTrue(blue.state.up(19)); assertFalse(blue.state.onColour); assertEquals(0, blue.state.turn)
        // Nothing touched while on a red: four away.
        val miss = Snooker.play(state(mapOf(0 to (1.5f to 3.2f), 1 to (1.5f to .4f)) + far - 5), SnookerShot(Math.PI.toFloat() / 2, .05f)); assertEquals(SnookerNote.FOUL, miss.note); assertEquals(4, miss.state.scores[1])
        // The end: yellow first; the yellow goes down for good.
        val colours = mapOf(16 to (.30f to .30f), 17 to Snooker.Spots[1], 18 to Snooker.Spots[2], 19 to Snooker.Spots[3], 20 to Snooker.Spots[4], 21 to Snooker.Spots[5])
        val y = potLeftTop(16, colours - 16); assertEquals(2, y.state.scores[0]); assertFalse(y.state.up(16)); assertEquals(17, y.state.colourOn)
        // Green out of turn: foul worth the green... the ball on is the yellow (2), the green is worth 3, so 4.
        val g = potLeftTop(17, colours - 16 - 17 + (16 to (1.4f to 2.9f))); assertTrue(g.note == SnookerNote.FOUL || g.note == SnookerNote.FREE_BALL); assertEquals(4, g.state.scores[1]); assertTrue(g.state.up(17))
        // Last black decides the frame.
        val last = potLeftTop(21, emptyMap(), scores = listOf(30, 33)); assertEquals(SnookerNote.WON, last.note); assertEquals(0, last.state.winner)
        val tie = potLeftTop(21, emptyMap(), scores = listOf(30, 37)); assertEquals(SnookerNote.RESPOT_BLACK, tie.note); assertTrue(tie.state.up(21)); assertEquals(1, tie.state.turn); assertTrue(tie.state.inHand)
        // The white down: four away and the other plays from the D.
        val inOff = Snooker.play(state(mapOf(0 to (.30f + .30f * .7071f to .30f + .30f * .7071f), 3 to (1.4f to 2.6f)) + far - 5), SnookerShot(atan2(-.7071f, -.7071f), .35f)); assertEquals(SnookerNote.FOUL, inOff.note); assertTrue(inOff.state.inHand); assertTrue(Snooker.inD(inOff.state.xs[0], inOff.state.ys[0]))
        // Far behind with too little left: the frame is over.
        val gone = potLeftTop(16, colours - 16, scores = listOf(10, 50)); assertEquals(1, gone.state.winner)
    }

    @Test fun snookeredGivesAFreeBall() {
        // The only red hides behind the blue, and the other player fouls by missing everything.
        val s = state(mapOf(0 to (.889f to 2.4f), 19 to (.889f to 1.6f), 1 to (.889f to 1.3f), 21 to Snooker.Spots[5]))
        assertTrue(Snooker.snookered(s))
        val r = Snooker.judge(s.copy(turn = 1), s.xs, s.ys, -1, emptyList()); assertEquals(SnookerNote.FREE_BALL, r.note); assertTrue(r.state.freeBall)
    }

    @Test fun framesAlwaysEndAndStrengthCounts() {
        fun frames(ka: Float, kb: Float, n: Int, level: Int): Int {
            var won = 0
            for (i in 0 until n) {
                var s = Snooker.new(level, 100 + i, false, false, first = i % 2); var shots = 0
                while (s.winner < 0 && shots++ < 400) {
                    val idea = Snooker.think(s, if (s.turn == 0) ka else kb, Random(i * 1000 + shots)); if (s.inHand) s = Snooker.place(s, idea.x, idea.y); s = Snooker.play(s, idea.shot).state
                    for (b in 0..21) if (s.up(b)) assertTrue(s.xs[b] in -.01f..Snooker.W + .01f && s.ys[b] in -.01f..Snooker.L + .01f, "ball $b left the table")
                }
                assertTrue(s.winner >= 0, "frame $i never ended after $shots shots: ${s.scores} reds ${s.redsLeft}"); if (s.winner == 0) won++
                if (i < 3) println("@ frame $i: $shots shots, ${s.scores}, best break ${s.best}")
            }
            return won
        }
        val strong = frames(.9f, .05f, 6, 1); println("@ strong against weak: $strong of 6"); assertTrue(strong >= 5)
    }

    /** A careful player (the strongest computer, from your side) makes the early line-ups nearly always and later ones often. */
    @Test fun lineUpsCanBeMade() {
        for (lv in listOf(3, 6, 15, 30)) {
            var made = 0; val n = 10
            for (i in 0 until n) { var s = Snooker.new(lv, 50 + i, false, false); var k = 0
                while (s.winner < 0 && k++ < 80) { val idea = Snooker.think(s, 1f, Random(i * 77 + k)); val r = Snooker.play(s, idea.shot); if (i < 2 && lv == 3) println("@   ${idea.ball} ease ${idea.ease} -> ${r.note} brk ${r.state.brk} pot ${r.potted}"); s = r.state }
                if (s.winner == 0) made++ }
            println("@ line-up level $lv (make ${Snooker.targetFor(lv)}): $made of $n"); if (lv <= 6) assertTrue(made >= 4, "level $lv too hard") else assertTrue(made >= 1, "level $lv cannot be made")
        }
    }

    @Test fun playOnScreen() {
        val g = GameCatalog500.byId("pub_snooker_147")!!
        fun json(s: SnookerState, two: Boolean = false) = GameSaveJson.encodeToString(DuoSave.serializer(SnookerState.serializer()), DuoSave(if (two) null else s, if (two) s else null, two))
        SportScreen("snooker", g, false, level = 1).use { v -> v.wait(800); v.shot("start"); v.drag(.91f, .45f, .91f, .66f, 260) { v.shot("pull") }; v.wait(400); v.shot("break"); v.wait(1500); v.shot("break2"); v.wait(7000); v.shot("after"); v.wait(3000); v.shot("rival") }
        var mid = Snooker.new(13, 12, false, false); var n = 0
        while (n++ < 90 && (mid.redsLeft > 9 || mid.turn != 0 || mid.winner >= 0)) { if (mid.winner >= 0) mid = Snooker.new(13, 40 + n, false, false); val i = Snooker.think(mid, .6f); if (mid.inHand) mid = Snooker.place(mid, i.x, i.y); mid = Snooker.play(mid, i.shot).state }
        SportScreen("snooker", g, true, level = 13, save = json(mid)).use { v -> v.wait(700); v.shot("mid"); v.drag(.91f, .30f, .93f, .28f, 300) { v.shot("spin") } }
        SportScreen("snooker", g, false, level = 6, save = json(Snooker.new(6, 4, false, false))).use { v -> v.wait(700); v.shot("lineup") }
        SportScreen("snooker2", g, false, level = 4, save = json(mid.copy(two = true, endless = true, won = 2, lost = 1), true)).use { v -> v.wait(700); v.shot("two") }
        SportScreen("snooker", g, false, 1280, 800, 1f, level = 13, save = json(mid)).use { it.wait(700); it.shot("desk") }
        SportScreen("snooker", g, true, 2340, 1080, 2.75f, level = 13, save = json(mid)).use { it.wait(700); it.shot("side") }
        SportScreen("snooker", g, false, 720, 1280, 2.1f, endless = true).use { it.wait(700); it.shot("small") }
        for (i in 0..3) SportScreen("snooker", g, i == 1, guide = true).use { v -> repeat(i) { v.tap(.6f, .74f); v.wait(500) }; v.wait(1500); v.shot("guide$i") }
    }
}
