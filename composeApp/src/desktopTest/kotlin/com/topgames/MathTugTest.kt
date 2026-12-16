package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import com.topgames.ui.games.DuoSave
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MathTugTest {
    private val game get() = GameCatalog500.byId("air_hockey_2p")!!.copy(id = "math_tug_2p", title = "Maths Tug", subtitle = "Quick sums pull the rope your way")

    /** Every sum is right, has four different answers and none below nought. */
    @Test fun sumsAreSound() {
        for (kind in MathTugKind.entries) for (n in 0 until 400) {
            val q = MathTug.sum(5, n % 2, n, kind); val parts = q.text.split(" ")
            val a = parts[0].toInt(); val b = parts[2].toInt()
            val real = when (parts[1]) { "+" -> a + b; "−" -> a - b; "×" -> a * b; else -> error(q.text) }
            assertEquals(real, q.answer, q.text); assertEquals(4, q.choices.toSet().size, q.text); assertTrue(q.answer in q.choices && q.choices.all { it >= 0 })
            if (kind == MathTugKind.ADD10) assertTrue(q.answer <= 10, q.text)
        }
        println("@ " + MathTugKind.entries.joinToString { k -> "${k.label}: ${MathTug.sum(3, 0, 1, k).let { "${it.text} = ${it.answer} of ${it.choices}" }}" })
    }

    /** Eight right answers from the middle win a pull; a wrong one slips back. */
    @Test fun ropeAndPulls() {
        var s = MathTugState(1, seed = 9)
        repeat(7) { val q = MathTug.sum(s.seed, 0, s.asked[0], s.kind(0)); s = MathTug.answer(s, 0, q.answer).first }
        assertEquals(-1, MathTug.pulled(s))
        val q = MathTug.sum(s.seed, 0, s.asked[0], s.kind(0)); val (w, ok) = MathTug.answer(s, 0, q.choices.first { it != q.answer }); assertTrue(!ok && w.rope < s.rope)
        s = MathTug.answer(s, 0, q.answer).first; assertEquals(0, MathTug.pulled(s)); s = MathTug.point(s, 0); assertEquals(1, s.mine); assertEquals(0f, s.rope)
        s = MathTug.setKind(s, 1, 9); assertEquals(MathTugKind.entries[9 % MathTugKind.entries.size], s.kind(1))
        val save = DuoSave(s, s.copy(two = true), true); assertEquals(save, GameSaveJson.decodeFromString(DuoSave.serializer(MathTugState.serializer()), GameSaveJson.encodeToString(DuoSave.serializer(MathTugState.serializer()), save)))
    }

    /** A child on "Add to 10" (2.4 s a sum, nine in ten right) against the computer at a few levels. */
    @Test fun levelsAreFair() {
        for (level in listOf(1, 5, 12)) {
            var wins = 0; val n = 200
            for (seed in 1..n) {
                val rng = Random(seed); var s = MathTugState(level, seed = seed); var me = 0f; var it = MathTug.botTime(s.kind(0), level, 1) * (.75f + .5f * rng.nextFloat())
                while (s.winner < 0) {
                    if (me <= it) { val q = MathTug.sum(s.seed, 0, s.asked[0], s.kind(0)); val ok = rng.nextFloat() < .9f; s = MathTug.answer(s, 0, if (ok) q.answer else q.choices.first { c -> c != q.answer }).first; me += 2.4f * (.7f + .6f * rng.nextFloat()) + if (ok) 0f else MathTug.HOLD }
                    else { val q = MathTug.sum(s.seed, 1, s.asked[1], s.kind(1)); val ok = rng.nextFloat() < MathTug.botRight(level, 1); s = MathTug.answer(s, 1, if (ok) q.answer else q.choices.first { c -> c != q.answer }).first; it += MathTug.botTime(s.kind(0), level, 1) * (.75f + .5f * rng.nextFloat()) + if (ok) 0f else MathTug.HOLD }
                    val by = MathTug.pulled(s); if (by >= 0) s = MathTug.point(s, by)
                }
                if (s.winner == 0) wins++
            }
            println("@ level $level: the child wins $wins of $n (computer ${MathTug.botTime(MathTugKind.ADD10, level, 1)} s a sum)")
            if (level == 1) assertTrue(wins > n * 7 / 10, "level 1 too hard"); if (level == 12) assertTrue(wins < n * 6 / 10, "late levels too easy")
        }
    }

    @Test fun playOnScreen() {
        val g = game
        SportScreen("mathtug", g, false, level = 1).use { v ->
            v.wait(600); v.shot("start"); v.tap(.5f, .75f); v.wait(1500); v.shot("play")
            repeat(3) { v.tap(.3f, .78f); v.wait(500) }; v.shot("mid"); v.wait(2500); v.shot("later")
        }
        val near = MathTugState(2, rope = .875f, mine = 1, seed = 11)
        val q = MathTug.sum(11, 0, 0, MathTugKind.ADD10); val i = q.choices.indexOf(q.answer)
        SportScreen("mathtug", g, true, level = 2, save = GameSaveJson.encodeToString(DuoSave.serializer(MathTugState.serializer()), DuoSave(near, null, false))).use { v ->
            v.tap(.5f, .75f); v.wait(1500); v.shot("night"); v.tap(if (i % 2 == 0) .27f else .73f, if (i < 2) .755f else .85f); v.wait(700); v.shot("splash"); v.wait(900); v.shot("splash2")
        }
        SportScreen("mathtug", g, false, save = GameSaveJson.encodeToString(DuoSave.serializer(MathTugState.serializer()), DuoSave(MathTugState(1), MathTugState(1, true, true, kinds = listOf(0, 5), rope = -.25f), true))).use { v -> v.wait(500); v.shot("two"); v.tap(.5f, .75f); v.wait(1500); v.shot("two2") }
        SportScreen("mathtug", g, false, 1280, 800, 1f, level = 4).use { it.wait(800); it.shot("desk") }
        SportScreen("mathtug", g, true, 2340, 1080, 2.75f, level = 4).use { it.wait(800); it.shot("side") }
        SportScreen("mathtug", g, false, 720, 1280, 2.1f, endless = true).use { it.wait(900); it.shot("small") }
        for (n in 0..3) SportScreen("mathtug", g, n == 1, guide = true).use { v -> repeat(n) { v.tap(.6f, .74f); v.wait(500) }; v.wait(2000); v.shot("guide$n") }
    }
}
