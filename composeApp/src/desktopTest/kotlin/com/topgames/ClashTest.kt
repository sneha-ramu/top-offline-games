package com.topgames

import androidx.compose.ui.input.key.Key
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.random.Random
import kotlin.test.*

class ClashTest {
    private val game get() = GameCatalog500.byId("stroop_brain_flash")!!
    private fun json(s: ClashState) = GameSaveJson.encodeToString(ClashState.serializer(), s)

    @Test fun tappingTheStartPromptStartsTheClockWithoutAnswering() {
        SportScreen("clash-start", game, w = 360, h = 760, density = 1f).use { screen ->
            screen.wait(640)
            val prompt = assertNotNull(screen.textCentre("Tap to start"))
            screen.tap(prompt.x / 360f, prompt.y / 760f)
            screen.wait(640)
            assertNull(screen.textCentre("Tap to start"), "The prompt must accept a direct tap")
            screen.store.onAppBackgrounded()
            val json = assertNotNull(screen.store.loadGameJson(screen.store.saveSlotFor(game.id)))
            val saved = GameSaveJson.decodeFromString(ClashState.serializer(), json)
            assertTrue(saved.left in 1 until Clash.Sprint)
            assertEquals(0, saved.index)
        }
    }

    @Test fun cardsAreFair() {
        val kinds = IntArray(4)
        for (level in listOf(1, 2, 3, 5, 8, 12, 30)) for (i in 0 until 400) {
            val c = Clash.card(level, false, 77, i); kinds[c.kind]++
            assertEquals(4, c.options.size); assertTrue(c.answer in 0..3)
            assertTrue(c.kind in Clash.kinds(level))
            when (c.kind) {
                0, 1 -> { assertNotEquals(c.word, c.ink, "word and ink always differ"); val cols = c.options.map { it.colour }; assertEquals(4, cols.toSet().size)
                    assertTrue(c.word in cols && c.ink in cols); assertEquals(if (c.kind == 0) c.ink else c.word, cols[c.answer]); assertTrue(cols.all { it < Clash.colours(level) }) }
                2 -> { val nums = c.options.map { it.number!! }; assertEquals(4, nums.toSet().size)
                    val (a, op, b) = c.sum.split(' '); val want = when (op) { "+" -> a.toInt() + b.toInt(); "−" -> a.toInt() - b.toInt(); else -> a.toInt() * b.toInt() }; assertEquals(want, nums[c.answer]) }
                else -> { val odd = c.options[c.answer]; val rest = c.options.filterIndexed { k, _ -> k != c.answer }
                    assertEquals(1, rest.toSet().size, "the other three match"); assertNotEquals(rest[0], odd) }
            }
        }
        println("    kinds dealt: ${kinds.toList()}")
        assertEquals(Clash.card(4, false, 5, 9), Clash.card(4, false, 5, 9))
    }

    /** A steady player: about one card a second, right nine times in ten. */
    @Test fun sprintsCanBeWon() {
        for (level in listOf(1, 5, 10, 20, 30)) {
            var s = Clash.new(level); val r = Random(level)
            while (!Clash.over(s)) { s = Clash.tick(s, 950 + r.nextInt(300)); if (Clash.over(s)) break; val c = Clash.card(s); s = Clash.tap(s, if (r.nextInt(10) < 9) c.answer else (c.answer + 1) % 4) }
            println("    level $level: ${s.score} of ${Clash.target(level)}, ${s.right} right, ${s.missed} missed, stars ${Clash.stars(s)}")
            assertTrue(Clash.won(s), "level $level should be within reach")
        }
        // A slip only steps the combo down by one, and taps after the time is up do nothing.
        var s = Clash.new(3); repeat(12) { s = Clash.tap(s, Clash.card(s).answer) }; assertEquals(3, s.combo)
        s = Clash.tap(s, (Clash.card(s).answer + 1) % 4); assertEquals(2, s.combo); assertEquals(0, s.run)
        val done = s.copy(left = 0); assertSame(done, Clash.tap(done, 0))
        assertEquals(s, GameSaveJson.decodeFromString(ClashState.serializer(), json(s)))
        assertTrue((1..40).map(Clash::target).zipWithNext().all { (a, b) -> b >= a })
    }

    @Test fun clashOnScreen() {
        val keys = listOf(Key.One, Key.Two, Key.Three, Key.Four)
        for (dark in listOf(false, true)) StepScreen("clash", game, dark, level = if (dark) 9 else 1).use { s ->
            s.wait(1200); s.shot("start")
            s.key(Key.Spacebar); s.wait(500)
            var st = Clash.new(if (dark) 9 else 1)
            repeat(9) { val c = Clash.card(st); val pick = if (it == 6) (c.answer + 1) % 4 else c.answer; s.key(keys[pick]); st = Clash.tap(st, pick); s.wait(300) }
            s.shot("mid"); s.wait(80); s.key(keys[(Clash.card(st).answer + 1) % 4]); s.wait(120); s.shot("miss")
        }
        // Each kind of card.
        for ((k, level) in listOf(2, 3, 9).withIndex()) {
            val idx = (0 until 200).first { Clash.card(level, false, 99, it).kind == listOf(2, 3, 1)[k] }
            StepScreen("clash", game, k == 1, level = level, save = json(ClashState(level = level, seed = 99, index = idx, left = 41_000, score = 120))).use { s -> s.wait(900); s.key(Key.Spacebar); s.wait(700); s.shot("kind${listOf(2, 3, 1)[k]}") }
        }
        // The last seconds, then time up with the target reached.
        StepScreen("clash", game, false, level = 4, save = json(ClashState(level = 4, seed = 3, index = 30, left = 2_400, score = Clash.target(4) + 40, combo = 3))).use { s ->
            s.wait(900); s.key(Key.Spacebar); s.wait(900); s.shot("ending"); s.wait(4000); s.shot("won")
            assertEquals(5, s.store.statsFor(game).currentLevel)
        }
        StepScreen("clash", game, false, level = 1, endless = true).use { s -> s.wait(1200); s.key(Key.One); s.wait(400); s.shot("endless") }
        StepScreen("clash", game, false, 1280, 800, 1f, level = 6).use { it.wait(1400); it.shot("desk") }
        StepScreen("clash", game, true, 2340, 1080, 2.75f, level = 6).use { it.wait(1400); it.shot("side") }
        StepScreen("clash", game, false, 720, 1280, 2.1f, level = 6).use { it.wait(1400); it.shot("small") }
        StepScreen("clash", game, false, guide = true).use { s -> for (p in 0..3) { s.wait(2600); s.shot("guide$p"); s.tap(.68f, .735f); s.wait(500) } }
    }
}
