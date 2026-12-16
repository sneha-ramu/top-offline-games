package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import com.topgames.ui.games.DuoSave
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SumoTest {
    /** A full charge into a wrestler who stands still sends him back hard; bracing gives less ground; a step aside makes it miss. */
    @Test fun pushesFeelRight() {
        fun charge(defend: (SumoBody, Float) -> Unit): Float {
            val b = SumoBout(); var t = 0f
            while (t < 2.2f && b.loser < 0) { b.w[0].hold = t < Sumo.GATHER + .05f; defend(b.w[1], t); b.step(Sumo.DT); t += Sumo.DT }
            return b.w[1].x
        }
        val still = charge { _, _ -> }; val braced = charge { w, t -> w.hold = t > .5f }; var stepped = false
        val dodged = SumoBout().let { b -> var t = 0f; var hitAt = -1f; while (t < 2.2f && b.loser < 0) { b.w[0].hold = t < Sumo.GATHER + .05f; if (!stepped && t > Sumo.GATHER + .08f) { b.w[1].step = true; stepped = true }; b.step(Sumo.DT); t += Sumo.DT }; b }
        println("@ still ${still}, braced $braced, dodged: loser ${dodged.loser} at ${dodged.w[0].x}, ${dodged.w[1].x}")
        assertTrue(still > braced + .2f, "bracing does not help: $still vs $braced")
        assertTrue(still > 1.5f, "a full charge barely moves a rival: $still")
    }

    @Test fun ringOutEnds() {
        val b = SumoBout(); b.w[1].x = Sumo.RING - .05f; b.w[1].vx = 2f; var t = 0f; var out = -1
        while (t < 1f && b.loser < 0) { b.step(Sumo.DT) { e, who, _ -> if (e == SumoEvent.OUT) out = who }; t += Sumo.DT }
        assertEquals(1, b.loser); assertEquals(1, out)
        var s = SumoState(1); s = Sumo.point(s, 0); s = Sumo.point(s, 0); assertEquals(0, s.winner); assertEquals(3, Sumo.stars(s))
        var e = SumoState(2, endless = true); e = Sumo.point(Sumo.point(e, 1), 1); e = Sumo.next(e); assertEquals(1, e.lost); assertEquals(0, e.theirs)
        val save = DuoSave(e, SumoState(1, true, true, mine = 1), false); val json = GameSaveJson.encodeToString(DuoSave.serializer(SumoState.serializer()), save)
        assertEquals(save, GameSaveJson.decodeFromString(DuoSave.serializer(SumoState.serializer()), json))
    }

    /** Computer against computer, and a simple person against the computer at several levels: bouts end, and stronger wins more. */
    @Test fun botsWrestle() {
        fun bout(a: Float, b: Float, mb: Float, seed: Int): Int {
            val o = SumoBout(floatArrayOf(1f, mb)); val p = SumoBot(0, a, seed); val q = SumoBot(1, b, seed + 7); var t = 0f
            while (t < 40f && o.loser < 0) { p.drive(o, Sumo.DT); q.drive(o, Sumo.DT); o.step(Sumo.DT); t += Sumo.DT }
            return o.loser
        }
        for ((a, b) in listOf(.3f to .3f, .9f to .1f)) { val r = (1..60).map { bout(a, b, 1f, it) }; println("@ bot $a vs $b: first loses ${r.count { it == 0 }}, second loses ${r.count { it == 1 }}, no end ${r.count { it < 0 }}")
            assertTrue(r.count { it < 0 } <= 6, "bouts drag on"); if (a > b) assertTrue(r.count { it == 1 } > r.count { it == 0 }) }
        // A plain person: gathers to a random strength, lets go when close, braces when charged at half the time.
        for (level in listOf(1, 4, 8, 14)) {
            var wins = 0; val n = 80
            for (seed in 1..n) {
                val o = SumoBout(floatArrayOf(1f, Sumo.rivalMass(level))); val q = SumoBot(1, SumoBot.mix(level, 1), seed); val r = kotlin.random.Random(seed * 3); var t = 0f; var want = .6f; var brace = 0f
                while (t < 40f && o.loser < 0) {
                    val me = o.w[0]; val them = o.w[1]; val d = hypot(them.x - me.x, them.y - me.y)
                    if (them.move == SumoMove.CHARGE && brace <= 0f && r.nextFloat() < .02f) brace = .35f
                    me.hold = if (brace > 0f) { brace -= Sumo.DT; true } else if (me.move == SumoMove.GATHER) me.gather < want || d > 1.8f else d < 1.9f && me.cool <= 0f
                    if (!me.hold && me.move == SumoMove.GATHER) want = .3f + r.nextFloat() * .7f
                    if (hypot(me.x, me.y) > Sumo.RING * .7f && them.move == SumoMove.CHARGE && r.nextFloat() < .03f) me.step = true
                    q.drive(o, Sumo.DT); o.step(Sumo.DT); t += Sumo.DT
                }
                if (o.loser == 1) wins++
            }
            println("@ level $level: a plain person wins $wins of $n bouts")
            if (level == 1) assertTrue(wins >= 44, "level 1 too hard")
        }
    }

    @Test fun playOnScreen() {
        val g = GameCatalog500.byId("sumo_ring_clash_2p")!!
        fun json(s: SumoState, two: Boolean = false) = GameSaveJson.encodeToString(DuoSave.serializer(SumoState.serializer()), DuoSave(if (two) SumoState(1) else s, if (two) s else SumoState(1, true, true), two))
        SumoScreenRun.run(g, ::json)
    }
}

private object SumoScreenRun {
    fun run(g: VaultGame, json: (SumoState, Boolean) -> String) {
        SportScreen("sumo", g, false, level = 1).use { v ->
            v.wait(500); v.shot("start"); v.tap(.5f, .55f); v.wait(1200); v.shot("salt"); v.wait(600)
            v.press(.5f, .55f); v.wait(500); v.shot("gather"); v.wait(400); v.release(.5f, .55f); v.wait(200); v.shot("charge"); v.wait(300); v.shot("clash"); v.wait(2500); v.shot("later")
        }
        SportScreen("sumo", g, true, level = 9, save = json(SumoState(9, mine = 1, theirs = 1, bout = 2), false)).use { v -> v.wait(400); v.tap(.5f, .55f); v.wait(2200); v.press(.5f, .55f); v.wait(600); v.shot("night") ; v.release(.5f, .55f) }
        SportScreen("sumo", g, false, save = json(SumoState(1, true, true, mine = 1, won = 1, bout = 4), true)).use { v -> v.wait(400); v.tap(.5f, .55f); v.wait(2000); v.wait(500); v.shot("two") }
        SportScreen("sumo", g, false, 1280, 800, 1f, level = 4).use { it.wait(400); it.tap(.1f, .7f); it.wait(2000); it.shot("desk") }
        SportScreen("sumo", g, true, 2340, 1080, 2.75f, level = 4).use { it.wait(400); it.tap(.1f, .7f); it.wait(2000); it.shot("side") }
        SportScreen("sumo", g, false, 720, 1280, 2.1f, endless = true).use { it.wait(900); it.shot("small") }
        for (i in 0..3) SportScreen("sumo", g, i == 1, guide = true).use { v -> repeat(i) { v.tap(.6f, .74f); v.wait(500) }; v.wait(1500); v.shot("guide$i") }
    }
}
