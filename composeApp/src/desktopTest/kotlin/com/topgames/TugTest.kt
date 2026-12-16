package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import com.topgames.ui.games.DuoSave
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TugTest {
    /** Pulls per second for a way of tapping, alone against nobody. */
    private fun pace(taps: (TugPull, Float) -> Boolean): Float {
        val p = TugPull(); var t = 0f
        while (t < 6f) { if (taps(p, t)) p.tap(1); p.step(Tug.DT); t += Tug.DT; if (p.winner >= 0) break }
        return p.at / t
    }

    @Test fun rhythmBeatsMashing() {
        var next = 0f
        val mash = pace { _, t -> if (t >= next) { next += 1f / 9f; true } else false }
        next = 0f; val steady = pace { p, t -> if (t >= next) { next += Tug.BEAT / 2; true } else false }
        next = 0f; val slow = pace { _, t -> if (t >= next) { next += .6f; true } else false }
        println("@ mash $mash, steady $steady, slow $slow")
        assertTrue(steady > mash, "a steady rhythm should beat mashing"); assertTrue(mash > slow)
    }

    @Test fun roundsEnd() {
        val p = TugPull(); var t = 0f; var won = -1
        while (t < 30f && p.winner < 0) { if ((t * 60).toInt() % 9 == 0) p.tap(0); p.step(Tug.DT) { e, w -> if (e == TugEvent.WIN) won = w }; t += Tug.DT }
        assertEquals(0, won); assertTrue(p.at <= -Tug.LINE)
        val q = TugPull(); t = 0f; while (q.winner < 0) { q.step(Tug.DT); t += Tug.DT }; assertEquals(2, q.winner); assertTrue(t >= Tug.ROUND - .01f)
        var s = TugState(1); s = Tug.point(s, -1); assertEquals(0, s.mine + s.theirs); s = Tug.point(Tug.point(s, 0), 0); assertEquals(0, s.winner)
        val save = DuoSave(s, TugState(1, true, true, won = 3), true); val json = GameSaveJson.encodeToString(DuoSave.serializer(TugState.serializer()), save)
        assertEquals(save, GameSaveJson.decodeFromString(DuoSave.serializer(TugState.serializer()), json))
    }

    /** A person who taps about five times a second, keeping to the beat now and then, against the computer at each level. */
    @Test fun levelsAreFair() {
        for (level in listOf(1, 3, 6, 10, 15)) {
            var wins = 0; val n = 60
            for (seed in 1..n) {
                val r = Random(seed); val p = TugPull(seed); val bot = TugBot(1, Tug.botRate(level), Tug.botRhythm(level), seed * 5); var t = 0f; var next = .2f
                while (p.winner < 0) { if (t >= next) { p.tap(0); next += (1f / 4.6f) * (.7f + r.nextFloat() * .6f) }; bot.drive(p); p.step(Tug.DT); t += Tug.DT }
                if (p.winner == 0) wins++
            }
            println("@ level $level: a person wins $wins of $n pulls")
            if (level == 1) assertTrue(wins >= 48, "level 1 too hard"); if (level == 15) assertTrue(wins <= 45, "late levels too easy")
        }
    }

    @Test fun playOnScreen() {
        val g = GameCatalog500.byId("party_tug_of_war")!!
        fun json(s: TugState, two: Boolean = false) = GameSaveJson.encodeToString(DuoSave.serializer(TugState.serializer()), DuoSave(if (two) TugState(1) else s, if (two) s else TugState(1, true, true), two))
        SportScreen("tug", g, false, level = 1).use { v ->
            v.wait(500); v.shot("start"); v.tap(.5f, .55f); v.wait(1500); v.shot("count"); v.wait(1600)
            repeat(14) { v.tap(.5f, .55f); v.wait(110) }; v.shot("pull"); repeat(40) { v.tap(.5f, .55f); v.wait(100) }; v.shot("later"); v.wait(900); v.shot("end")
        }
        SportScreen("tug", g, true, level = 8, save = json(TugState(8, mine = 1, theirs = 1, round = 2))).use { v -> v.wait(400); v.tap(.5f, .55f); v.wait(3400); repeat(10) { v.tap(.5f, .55f); v.wait(120) }; v.shot("night") }
        SportScreen("tug", g, false, save = json(TugState(1, true, true, mine = 1, won = 1, round = 4), true)).use { v -> v.wait(400); v.tap(.5f, .9f); v.wait(3400); v.shot("two") }
        SportScreen("tug", g, false, 1280, 800, 1f, level = 4).use { it.wait(400); it.tap(.5f, .5f); it.wait(3500); it.shot("desk") }
        SportScreen("tug", g, true, 2340, 1080, 2.75f, level = 4).use { it.wait(400); it.tap(.5f, .5f); it.wait(3500); it.shot("side") }
        SportScreen("tug", g, false, 720, 1280, 2.1f, endless = true).use { it.wait(900); it.shot("small") }
        for (i in 0..3) SportScreen("tug", g, i == 1, guide = true).use { v -> repeat(i) { v.tap(.6f, .74f); v.wait(500) }; v.wait(1800); v.shot("guide$i") }
    }
}
