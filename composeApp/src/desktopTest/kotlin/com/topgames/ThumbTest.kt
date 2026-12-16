package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import com.topgames.ui.games.DuoSave
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ThumbTest {
    private val game get() = GameCatalog500.byId("air_hockey_2p")!!.copy(id = "thumb_wrestling_2p", title = "Thumb War", subtitle = "Dodge, pin and count to three")

    private fun put(a: ThumbHand, x: Float, y: Float) { a.x = x; a.y = y; a.tx = x; a.ty = y; a.px = x; a.py = y }

    /** Landing on the other thumb pins it, and three counts win the bout. */
    @Test fun pinAndCount() {
        val b = ThumbBout(); put(b.h[0], 0f, .1f); put(b.h[1], .05f, 0f); val heard = mutableListOf<ThumbEvent>()
        b.press(0); b.release(0) { e, _ -> heard += e }
        var t = 0f; while (b.winner < 0 && t < 5f) { b.step(Thumb.DT) { e, _ -> heard += e }; t += Thumb.DT }
        println("@ pinned and won in $t s: $heard")
        assertEquals(0, b.winner); assertTrue(t > Thumb.STRIKE + Thumb.COUNT - .05f && t < Thumb.STRIKE + Thumb.COUNT + .1f)
        assertEquals(listOf(ThumbEvent.STRIKE, ThumbEvent.LAND, ThumbEvent.PIN, ThumbEvent.COUNT, ThumbEvent.COUNT, ThumbEvent.WIN), heard)
    }

    /** A thumb that moves away while the other rears up is missed; the striker lies on the mat a moment. */
    @Test fun dodgeAndMiss() {
        val b = ThumbBout(); put(b.h[0], 0f, .1f); put(b.h[1], .05f, 0f)
        b.release(0); b.press(1); var t = 0f
        while (t < .2f) { b.slide(1, .02f, 0f); b.step(Thumb.DT); t += Thumb.DT }
        while (b.h[0].mode == ThumbMode.STRIKE) { b.step(Thumb.DT); t += Thumb.DT }
        assertEquals(ThumbMode.DOWN, b.h[0].mode); assertEquals(ThumbMode.UP, b.h[1].mode)
        // While it lies there it can be pinned.
        b.release(1); while (b.h[1].mode == ThumbMode.STRIKE) b.step(Thumb.DT)
        println("@ after the miss: ${b.h[0].mode}, ${b.h[1].mode}; tips ${b.h[0].x},${b.h[0].y} and ${b.h[1].x},${b.h[1].y}")
    }

    /** A pinned thumb that wriggles hard gets free before the count of three. */
    @Test fun wriggleFree() {
        val b = ThumbBout(); put(b.h[0], 0f, .1f); put(b.h[1], .05f, 0f); b.release(0); var t = 0f
        while (b.h[1].mode != ThumbMode.PINNED) { b.step(Thumb.DT); t += Thumb.DT }
        var freed = false
        while (b.winner < 0 && !freed && t < 6f) { b.slide(1, if ((t * 20).toInt() % 2 == 0) .045f else -.045f, 0f); b.step(Thumb.DT) { e, _ -> if (e == ThumbEvent.ESCAPE) freed = true }; t += Thumb.DT }
        println("@ wriggled free: $freed at $t s"); assertTrue(freed && b.winner < 0)
        // Wriggling slowly is not enough.
        val c = ThumbBout(); put(c.h[0], 0f, .1f); put(c.h[1], .05f, 0f); c.release(0); t = 0f
        while (c.winner < 0 && t < 6f) { c.slide(1, .004f, 0f); c.step(Thumb.DT); t += Thumb.DT }
        assertEquals(0, c.winner)
    }

    /** A plain person against the computer at a few levels; every bout ends. */
    @Test fun levelsAreFair() {
        for (level in listOf(1, 5, 12)) {
            var wins = 0; var long = 0f; val n = 30
            for (seed in 1..n) {
                val b = ThumbBout(); val me = ThumbBot(0, .3f, seed); val it = ThumbBot(1, ThumbBot.mix(level, 1), seed * 7 + 1); var t = 0f
                while (b.winner < 0 && t < 120f) { me.drive(b, Thumb.DT); it.drive(b, Thumb.DT); b.step(Thumb.DT); t += Thumb.DT }
                assertTrue(b.winner >= 0, "a bout went on for ever"); if (b.winner == 0) wins++; long += t
            }
            println("@ level $level: a plain person wins $wins of $n bouts, ${long / n} s a bout")
            if (level == 1) assertTrue(wins >= n * 6 / 10, "level 1 too hard"); if (level == 12) assertTrue(wins <= n * 6 / 10, "late levels too easy")
        }
        val s = Thumb.point(Thumb.point(ThumbState(1), 0), 0); assertEquals(0, s.winner); assertEquals(3, Thumb.stars(s))
        val save = DuoSave(s, Thumb.next(s).copy(two = true), true); val json = GameSaveJson.encodeToString(DuoSave.serializer(ThumbState.serializer()), save)
        assertEquals(save, GameSaveJson.decodeFromString(DuoSave.serializer(ThumbState.serializer()), json))
    }

    @Test fun playOnScreen() {
        val g = game
        SportScreen("thumb", g, false, level = 1).use { v ->
            v.wait(400); v.shot("start"); v.tap(.5f, .7f); v.wait(500); v.shot("bow"); v.wait(1600)
            v.drag(.5f, .8f, .56f, .66f, 600) { v.shot("aim") }; v.wait(150); v.shot("strike"); v.wait(400); v.shot("landed"); v.wait(900); v.shot("later"); v.wait(2500); v.shot("end")
        }
        SportScreen("thumb", g, true, level = 3).use { v -> v.tap(.5f, .7f); v.wait(2200); v.drag(.5f, .8f, .5f, .64f, 500) { v.shot("night") } }
        SportScreen("thumb", g, false, save = GameSaveJson.encodeToString(DuoSave.serializer(ThumbState.serializer()), DuoSave(ThumbState(1), ThumbState(1, true, true, mine = 1), true))).use { v ->
            v.tap(.5f, .7f); v.wait(2200); v.drag(.5f, .3f, .4f, .4f, 400) { v.shot("two") }
        }
        SportScreen("thumb", g, false, 1280, 800, 1f, level = 4).use { it.wait(600); it.shot("desk") }
        SportScreen("thumb", g, true, 2340, 1080, 2.75f, level = 4).use { it.wait(600); it.shot("side") }
        SportScreen("thumb", g, false, 720, 1280, 2.1f, endless = true).use { it.wait(900); it.shot("small") }
        for (i in 0..3) SportScreen("thumb", g, i == 1, guide = true).use { v -> repeat(i) { v.tap(.6f, .74f); v.wait(500) }; v.wait(2000); v.shot("guide$i") }
    }
}
