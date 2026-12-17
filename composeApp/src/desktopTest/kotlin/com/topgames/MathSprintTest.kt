package com.topgames

import com.topgames.core.*
import com.topgames.core.games.MathSprint
import com.topgames.core.games.SprintNum
import com.topgames.core.games.SprintState
import com.topgames.ui.GameSaveJson
import com.topgames.ui.games.SprintKeep
import kotlin.random.Random
import kotlin.test.*

class MathSprintTest {
    private val game get() = GameCatalog500.byId("penalty_kick")!!.copy(id = "mental_math_sprint", title = "Math Sprint", subtitle = "Beat the clock, sum by sum")

    @Test fun sumsAreRightAndChoicesFair() {
        for (level in 1..40) for (seed in 1..20) {
            var s = MathSprint.new(level, seed, false, false)
            repeat(15) {
                val q = s.sum
                if (q != null) {
                    assertEquals(4, q.choices.size); assertEquals(4, q.choices.toSet().size, "choices differ: $q"); assertTrue(q.answer in q.choices); assertTrue(q.choices.all { it >= 0 }, "no negative answers: $q")
                    val (a, op, b) = Regex("(\\d+) (.) (\\d+)").find(q.text)!!.destructured
                    val v = when (op) { "+" -> a.toInt() + b.toInt(); "−" -> a.toInt() - b.toInt(); "×" -> a.toInt() * b.toInt(); else -> { assertEquals(0, a.toInt() % b.toInt(), q.text); a.toInt() / b.toInt() } }
                    assertEquals(v, q.answer, q.text)
                    s = MathSprint.answer(s, q.answer, 1f)
                } else { val p = s.puzzle!!; assertNotNull(MathSprint.solve(p.start.map { SprintNum(it) }), "make-24 has an answer: ${p.start}"); s = MathSprint.solvedPuzzle(s) }
            }
        }
    }

    @Test fun streakClockAndStars() {
        var s = MathSprint.new(3, 4, false, false); val goal = MathSprint.goal(3)
        val q = s.sum!!; val wrong = q.choices.first { it != q.answer }
        s = MathSprint.answer(s, wrong, 1f); assertEquals(0, s.streak); assertEquals(2f, s.time); assertEquals(0, s.right)
        repeat(goal) { s = MathSprint.answer(s.copy(time = s.time + 1.5f), s.sum!!.answer, 1.5f) }
        assertTrue(MathSprint.done(s)); assertFalse(MathSprint.lost(s)); assertEquals(goal, s.bestStreak); assertTrue(s.score > goal * 10 * 2, "streaks multiply: ${s.score}")
        assertTrue(MathSprint.stars(s) >= 2)
        // Too slow: the clock runs out.
        val slow = MathSprint.new(3, 4, false, false).copy(time = 80f); assertTrue(MathSprint.lost(slow))
        // Practice never runs out, and wrong answers cost no time.
        var p = MathSprint.new(3, 4, false, true).copy(time = 500f); assertFalse(MathSprint.lost(p)); p = MathSprint.answer(p, p.sum!!.choices.first { it != p.sum!!.answer }, 0f); assertEquals(500f, p.time)
        // Endless: every right answer adds time; it climbs into harder sums.
        var e = MathSprint.new(1, 9, true, false); repeat(60) { e = MathSprint.answer(e, e.sum!!.answer, 1f) }
        assertTrue(e.limit > 150f); assertFalse(MathSprint.done(e)); assertTrue(e.sum!!.text.contains("×") || e.sum!!.text.contains("÷") || e.sum!!.text.contains("+") || e.sum!!.text.contains("−"))
        assertEquals(e, GameSaveJson.decodeFromString(SprintState.serializer(), GameSaveJson.encodeToString(SprintState.serializer(), e)))
    }

    @Test fun make24Plays() {
        val r = Random(3)
        repeat(40) {
            var p = MathSprint.puzzle(r, it % 2)
            // Follow the hints all the way: they always lead to 24.
            while (!MathSprint.solved(p)) { val (a, op, b) = MathSprint.hint(p)!!; p = MathSprint.join(p, a, op, b)!! }
            assertTrue(MathSprint.solved(p)); assertEquals(3, p.history.size)
            p = MathSprint.undo(p); assertEquals(2, p.history.size); assertFalse(MathSprint.solved(p))
        }
        val p = MathSprint.puzzle(Random(1), 0).copy(cards = listOf(SprintNum(3), SprintNum(0), SprintNum(8), SprintNum(1)))
        assertNull(MathSprint.join(p, 0, 3, 1), "no sharing by zero")
        assertEquals(SprintNum(3, 8), MathSprint.join(p, 0, 3, 2)!!.cards[2], "fractions stay exact")
    }

    @Test fun playOnScreen() {
        for (dark in listOf(false, true)) GameScreen("sprint", game, dark, level = if (dark) 7 else 2).use { s ->
            s.wait(900); s.shot("start"); s.wait(3200); s.shot("go")
            for (x in listOf(.27f, .73f)) for (y in listOf(.62f, .74f)) { s.tap(x, y); s.wait(350) }
            s.shot("answered"); s.tap(.14f, .93f); s.wait(400); s.shot("hint")
        }
        GameScreen("sprint", game, false, level = 5).use { s -> s.wait(4000); s.shot("make24"); s.tap(.17f, .6f); s.wait(200); s.tap(.38f, .74f); s.wait(200); s.shot("make24pick") }
        GameScreen("sprint", game, false, endless = true).use { it.wait(4000); it.shot("endless") }
        GameScreen("sprint", game, false, 1280, 800, 1f, level = 6).use { it.wait(4000); it.shot("desk") }
        GameScreen("sprint", game, true, 2340, 1080, 2.75f, level = 9).use { it.wait(4000); it.shot("side") }
        GameScreen("sprint", game, false, 720, 1280, 2.1f, level = 1).use { it.wait(4000); it.shot("small") }
        GameScreen("sprint", game, false, level = 3).use { }
        com.topgames.core.LocalVaultStorage().saveSlot("mental_math_sprint__kept", GameSaveJson.encodeToString(SprintKeep.serializer(), SprintKeep(1)))
        GameScreen("sprint", game, false, keep = true).use { s -> s.wait(4000); s.shot("practice") }
        com.topgames.core.LocalVaultStorage().saveSlot("mental_math_sprint__kept", GameSaveJson.encodeToString(SprintKeep.serializer(), SprintKeep(2)))
        GameScreen("sprint", game, false, keep = true).use { s -> s.wait(900); s.shot("duel0"); s.tap(.5f, .56f); s.wait(4000); s.shot("duel1"); s.tap(.3f, .9f); s.tap(.7f, .12f); s.wait(500); s.shot("duel2") }
        GameScreen("sprint", game, false, guide = true).use { s -> for (p in 0 until 4) { s.wait(1700); s.shot("guide$p"); s.tap(.68f, .735f); s.wait(500) } }
    }
}
