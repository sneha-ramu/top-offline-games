package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import com.topgames.ui.games.DuoSave
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SlapTest {
    private val game get() = GameCatalog500.byId("air_hockey_2p")!!.copy(id = "slap_hands_2p", title = "Hand Slap", subtitle = "Slap, fake, dodge: quickest hands win")

    /** A fake looks exactly like a slap at first, then stops short; the windows are measured, not guessed. */
    @Test fun movesAreFair() {
        val slap = SlapMove(SlapKind.SLAP, 1f, Slap.TRAVEL); val fake = SlapMove(SlapKind.FAKE, 1f, Slap.TRAVEL)
        var t = 1f; while (t < 1f + Slap.SAME) { assertEquals(slap.reach(t), fake.reach(t), 1e-5f); t += .005f }
        assertTrue(fake.reach(1.3f) < .5f && slap.reach(1f + Slap.TRAVEL) == 1f)
        assertEquals(SlapOutcome.DODGE, slap.judge(1.3f)); assertEquals(SlapOutcome.HIT, slap.judge(1.35f)); assertEquals(SlapOutcome.HIT, slap.judge(null))
        assertEquals(SlapOutcome.FLINCH, fake.judge(1.2f)); assertEquals(SlapOutcome.CALM, fake.judge(null)); assertEquals(SlapOutcome.CALM, fake.judge(1.5f))
        var s = SlapState(1); s = Slap.score(s, SlapOutcome.HIT); assertEquals(1, s.mine); s = Slap.score(s, SlapOutcome.DODGE); assertEquals(1, s.slapper)
        s = Slap.score(s, SlapOutcome.FLINCH); assertEquals(1, s.theirs); assertEquals(s, Slap.score(s, SlapOutcome.CALM))
        val save = DuoSave(s, s.copy(two = true), true); assertEquals(save, GameSaveJson.decodeFromString(DuoSave.serializer(SlapState.serializer()), GameSaveJson.encodeToString(DuoSave.serializer(SlapState.serializer()), save)))
        println("@ computer slap ${Slap.botTravel(1, 1)} s at level 1, ${Slap.botTravel(12, 1)} s at 12; its dodge ${Slap.botReact(1, 1)} s to ${Slap.botReact(12, 1)} s")
    }

    /** A plain person (reacts in about a quarter of a second, flinches at one fake in six) against the computer. */
    @Test fun levelsAreFair() {
        for (level in listOf(1, 5, 12)) {
            var wins = 0; val n = 200; var moves = 0
            for (seed in 1..n) {
                val rng = Random(seed); var s = SlapState(level, slapper = seed % 2); val dodge = SlapDodgeBot(Slap.botReact(level, 1), Slap.botFlinch(level, 1), seed); val strike = SlapStrikeBot(seed, Slap.skill(level)); var fakes = 0
                while (s.winner < 0 && moves < 1_000_000) {
                    moves++
                    if (s.slapper == 0) {
                        val m = SlapMove(if (rng.nextFloat() < .25f) SlapKind.FAKE else SlapKind.SLAP, 0f, Slap.TRAVEL); s = Slap.score(s, m.judge(dodge.liftFor(m)))
                    } else {
                        val (_, kind) = strike.plan(fakes); val m = SlapMove(kind, 0f, Slap.botTravel(level, 1)); fakes = if (kind == SlapKind.FAKE) fakes + 1 else 0
                        val react = .28f + (rng.nextFloat() - .5f) * .16f
                        val lift = if (kind == SlapKind.SLAP) react else if (rng.nextFloat() < 1f / 6f) react * .9f else null
                        s = Slap.score(s, m.judge(lift))
                    }
                }
                if (s.winner == 0) wins++
            }
            println("@ level $level: a plain person wins $wins of $n matches")
            if (level == 1) assertTrue(wins > n * 6 / 10, "level 1 too hard"); if (level == 12) assertTrue(wins < n * 6 / 10, "late levels too easy")
        }
    }

    @Test fun playOnScreen() {
        val g = game
        SportScreen("slap", g, false, level = 1).use { v ->
            v.wait(1200); v.shot("start"); v.press(.72f, .82f); v.wait(130); v.shot("slapping"); v.release(.72f, .82f); v.wait(250); v.shot("landed"); v.wait(900); v.shot("after")
            v.press(.2f, .82f); v.wait(90); v.release(.2f, .82f); v.wait(60); v.shot("fake"); v.wait(2500)
        }
        // As the dodger: hold the end, then see a slap come.
        val dodging = GameSaveJson.encodeToString(DuoSave.serializer(SlapState.serializer()), DuoSave(SlapState(3, slapper = 1, mine = 2, theirs = 1), null, false))
        SportScreen("slap", g, true, level = 3, save = dodging).use { v -> v.press(.5f, .82f); v.wait(300); v.shot("night"); v.wait(4500); v.shot("night2"); v.release(.5f, .82f); v.wait(300) }
        val twoSave = GameSaveJson.encodeToString(DuoSave.serializer(SlapState.serializer()), DuoSave(SlapState(1), SlapState(1, true, true, mine = 1, theirs = 2), true))
        SportScreen("slap", g, false, save = twoSave).use { v -> v.press(.5f, .2f); v.wait(400); v.shot("two"); v.release(.5f, .2f) }
        SportScreen("slap", g, false, 1280, 800, 1f, level = 4).use { it.wait(800); it.shot("desk") }
        SportScreen("slap", g, true, 2340, 1080, 2.75f, level = 4).use { it.wait(800); it.shot("side") }
        SportScreen("slap", g, false, 720, 1280, 2.1f, endless = true).use { it.wait(900); it.shot("small") }
        for (i in 0..3) SportScreen("slap", g, i == 1, guide = true).use { v -> repeat(i) { v.tap(.6f, .74f); v.wait(500) }; v.wait(1500); v.shot("guide$i") }
    }
}
