package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import com.topgames.ui.decodeSavedGame
import com.topgames.ui.games.DuoSave
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CarromTest {
    private fun state(pieces: Map<Int, Pair<Float, Float>>, turn: Int = 0) = CarromState(3, 5, xs = List(20) { pieces[it]?.first ?: .5f }, ys = List(20) { pieces[it]?.second ?: if (it == 0) Carrom.baseY(turn) else .5f }, down = (1..19).filter { it !in pieces }, turn = turn)
    private val down = (PI / 4).toFloat()

    @Test fun startIsRight() {
        val s = Carrom.new(1, 7, false, false); assertEquals(9, s.left(0)); assertEquals(9, s.left(1))
        for (a in 1..19) for (b in a + 1..19) assertTrue(hypot(s.xs[a] - s.xs[b], s.ys[a] - s.ys[b]) > Carrom.COIN * 2 - .0002f, "$a and $b lie inside each other")
    }

    @Test fun rulesAreRight() {
        val corner = .90f
        // Straight into the far right pocket from a piece on the diagonal.
        fun shot(x: Float, y: Float): CarromShot { val g = 1f - Carrom.HOLE; val ux = (g - x); val uy = (Carrom.HOLE - y); val l = hypot(ux, uy); val gx = x - ux / l * (Carrom.COIN + Carrom.STRIKER); val gy = y - uy / l * (Carrom.COIN + Carrom.STRIKER); val px = gx - ux / uy * (gy - Carrom.baseY(0)); return CarromShot(px, kotlin.math.atan2(gy - Carrom.baseY(0), gx - px), .46f) }
        val own = state(mapOf(1 to (corner - .08f to .25f), 2 to (.2f to .3f), 10 to (.3f to .2f), 19 to (.5f to .5f))); val s = shot(corner - .08f, .25f)
        val r = Carrom.play(own, s); assertEquals(CarromNote.POTTED, r.note, "potted ${r.potted}"); assertEquals(0, r.state.turn)
        val queen = state(mapOf(19 to (corner - .08f to .25f), 2 to (.2f to .3f), 10 to (.3f to .2f))); val q = Carrom.play(queen, s); assertEquals(CarromNote.QUEEN, q.note); assertEquals(0, q.state.turn)
        // Not covered: she goes back to the middle.
        val miss = Carrom.play(q.state, CarromShot(.5f, (-PI / 2).toFloat(), .1f)); assertEquals(CarromNote.QUEEN_BACK, miss.note); assertTrue(miss.state.up(19)); assertEquals(1, miss.state.turn)
        // The last piece before the queen goes back.
        val last = Carrom.play(state(mapOf(1 to (corner - .08f to .25f), 10 to (.3f to .2f), 19 to (.5f to .5f))), s); assertEquals(CarromNote.LAST_BACK, last.note); assertEquals(1, last.state.left(0))
        // With the queen covered it wins.
        val win = Carrom.play(state(mapOf(1 to (corner - .08f to .25f), 10 to (.3f to .2f))).copy(queenBy = 0, covered = true), s); assertEquals(0, win.state.winner); assertEquals(4, Carrom.points(win.state))
        // Striker in the pocket: a piece comes back.
        val foul = Carrom.play(state(mapOf(1 to (.2f to .3f), 10 to (.3f to .2f), 19 to (.25f to .45f))), CarromShot(Carrom.FROM, kotlin.math.atan2(Carrom.HOLE - Carrom.baseY(0), 1f - Carrom.HOLE - Carrom.FROM), .8f)); assertEquals(CarromNote.FOUL, foul.note); assertEquals(2, foul.state.left(0)); assertEquals(1, foul.state.turn)
    }

    @Test fun boardsAlwaysEndAndStrengthCounts() {
        var won = 0; val n = 12
        for (i in 0 until n) {
            var s = Carrom.new(1, 100 + i, false, false, first = i % 2); var shots = 0
            while (s.winner < 0 && shots++ < 300) { s = Carrom.play(s, Carrom.think(s, if (s.turn == 0) .9f else 0f, Random(i * 1000 + shots))).state
                for (b in 1..19) if (s.up(b)) { assertTrue(s.xs[b] in 0f..1f && s.ys[b] in 0f..1f, "piece $b left the board"); for (c in b + 1..19) if (s.up(c)) assertTrue(hypot(s.xs[b] - s.xs[c], s.ys[b] - s.ys[c]) > Carrom.COIN * 1.9f, "$b and $c lie inside each other") } }
            println("@ board $i: $shots shots, winner ${s.winner}, points ${Carrom.points(s)}"); assertTrue(s.winner >= 0, "board $i never ended"); if (s.winner == 0) won++
        }
        println("@ strong against weak: $won of $n"); assertTrue(won >= n * 2 / 3)
    }

    /** The owner saw the computer never take its turn. Play on the real screen and make sure it always does, by itself. */
    @Test fun computerPlaysItsTurnsOnScreen() {
        val g = GameCatalog500.byId("carrom_flick")!!
        fun json(s: CarromState, two: Boolean = false) = GameSaveJson.encodeToString(DuoSave.serializer(CarromState.serializer()), DuoSave(if (two) null else s, if (two) s else null, two))
        fun now(v: SportScreen): CarromState { val d = decodeSavedGame(v.store.loadGameJson(v.store.saveSlotFor(g.id)), DuoSave.serializer(CarromState.serializer()))!!; return (if (d.two) d.duo else d.solo)!! }
        // A board after a few shots where it is the computer's go and its striker must slide a long way first.
        var s = Carrom.new(3, 77, false, false, first = 0); var n = 0
        while (n++ < 60 && (s.shots < 3 || s.turn != 1 || s.winner >= 0)) s = Carrom.play(s, Carrom.think(s, .5f)).state
        assertEquals(1, s.turn); val want = Carrom.think(s).place; s = s.copy(place = Carrom.placeNear(s, if (want < .5f) .78f else .22f))
        assertTrue(kotlin.math.abs(Carrom.think(s).place - s.place) > .2f, "the striker has to slide")
        run { var worst = 0L; var m = Carrom.new(9, 5, false, false); repeat(12) { val t0 = System.nanoTime(); val shot = Carrom.think(m, .9f); worst = maxOf(worst, System.nanoTime() - t0); m = Carrom.play(m, shot).state; if (m.winner >= 0) m = Carrom.new(9, 6, false, false) }; println("@ the computer thinks at most ${worst / 1_000_000} ms") }
        SportScreen("carrom", g, false, level = 3, save = json(s)).use { v ->
            var turns = 0; var mine = 0; var slid = false
            while (turns < 4 && mine < 12) {
                val a = now(v); if (a.winner >= 0) break
                if (a.turn == 1) {
                    // Nobody touches the screen: the computer must slide, aim and shoot within a few seconds.
                    var t = 0; while (now(v).shots == a.shots && t++ < 600) v.wait(32)
                    val b = now(v); assertTrue(b.shots > a.shots, "the computer did not take its turn (shot ${a.shots})"); if (a.shots == s.shots) slid = true
                    turns++; if (turns == 1) v.shot("computer")
                    var r = 0; while (now(v).let { it.turn == 1 && it.shots == b.shots && it.winner < 0 } && r++ < 40) v.wait(32)
                    v.wait(2500)
                } else {
                    // The player's go: a soft pull, so the turn usually passes back.
                    mine++; v.drag(.5f, .55f, .5f, .62f, 200); var t = 0; while (now(v).shots == a.shots && t++ < 300) v.wait(32); v.wait(5000)
                }
            }
            println("@ the computer took $turns turns by itself, the player $mine; slid $slid"); assertTrue(turns >= 3, "the computer took only $turns turns"); assertTrue(slid, "the computer never slid its striker")
        }
        // Two players: nobody plays for the second player.
        SportScreen("carrom2", g, false, level = 3, save = json(s.copy(two = true, endless = true), true)).use { v ->
            v.wait(4000); assertEquals(s.shots, now(v).shots, "someone played for player 2")
            v.drag(.5f, .50f, .5f, .40f, 220); var t = 0; while (now(v).shots == s.shots && t++ < 300) v.wait(32); assertEquals(s.shots + 1, now(v).shots, "player 2 could not shoot")
        }
    }

    @Test fun playOnScreen() {
        val g = GameCatalog500.byId("carrom_flick")!!
        fun json(s: CarromState, two: Boolean = false) = GameSaveJson.encodeToString(DuoSave.serializer(CarromState.serializer()), DuoSave(if (two) null else s, if (two) s else null, two))
        SportScreen("carrom", g, false, level = 3).use { v -> v.wait(800); v.shot("start"); v.drag(.5f, .62f, .51f, .80f, 260) { v.shot("pull") }; v.wait(250); v.shot("break"); v.wait(5000); v.shot("after"); v.wait(1600); v.shot("rival") }
        var mid = Carrom.new(4, 12, false, false); var n = 0
        while (n++ < 200 && (mid.down.size < 7 || mid.turn != 0 || mid.winner >= 0)) { if (mid.winner >= 0) mid = Carrom.new(4, 40 + n, false, false); mid = Carrom.play(mid, Carrom.think(mid, .6f)).state }
        SportScreen("carrom", g, true, level = 4, save = json(mid)).use { v -> v.wait(700); v.shot("mid"); v.drag(.5f, .60f, .40f, .70f, 260) { v.shot("pull") } }
        SportScreen("carrom2", g, false, level = 4, save = json(mid.copy(two = true, endless = true, won = 2, lost = 1, turn = 1, place = .4f), true)).use { v -> v.wait(700); v.shot("two") }
        SportScreen("carrom", g, false, 1280, 800, 1f, level = 4, save = json(mid)).use { it.wait(700); it.shot("desk") }
        SportScreen("carrom", g, true, 2340, 1080, 2.75f, level = 4, save = json(mid)).use { it.wait(700); it.shot("side") }
        SportScreen("carrom", g, false, 720, 1280, 2.1f, endless = true).use { it.wait(700); it.shot("small") }
        for (i in 0..3) SportScreen("carrom", g, i == 1, guide = true).use { v -> repeat(i) { v.tap(.6f, .74f); v.wait(500) }; v.wait(1500); v.shot("guide$i") }
    }
}
