package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import com.topgames.ui.games.DuoSave
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class CastleSiegeTest {
    private val game get() = GameCatalog500.byId("air_hockey_2p")!!.copy(id = "cannon_siege_2p", title = "Castle Siege", subtitle = "Topple your rival's crown with cannon fire")

    @Test fun rules() {
        for (level in listOf(1, 5, 12, 20)) { val s = Siege.start(level, false, false, level * 3)
            assertNotNull(Siege.crown(s, 0)); assertNotNull(Siege.crown(s, 1)); assertEquals(Siege.columns, s.ground.size)
            // Nothing falls before the first shot.
            val w = SiegeWorld(s); repeat(120) { w.step(Siege.DT) }; assertTrue(!w.busy, "castle $level not steady") }
        val calm = Siege.start(2, false, false, 11).copy(wind = 0f)
        // A shot worked out to land on the crown cracks it; a second one on it takes it.
        val (a, p, miss) = SiegeRules.bestAim(calm, 0, 0f); println("@ best aim $a, $p misses by $miss")
        val once = SiegeRules.shoot(calm, a, p, SiegeShot.STONE); assertEquals(-1, once.winner); assertEquals(1, Siege.crown(once, 1)!!.hp)
        val (a2, p2, _) = SiegeRules.bestAim(once.copy(turn = 0), 0, 0f)
        val hit = SiegeRules.shoot(once.copy(turn = 0, wind = 0f), a2, p2, SiegeShot.STONE); assertEquals(0, hit.winner); assertEquals(2, hit.shots)
        // Any shot is allowed, even one that lands at the cannon's feet; then it is the other side's turn.
        val silly = SiegeRules.shoot(calm, 85f, .02f, SiegeShot.STONE); assertEquals(-1, silly.winner); assertEquals(1, silly.turn); assertEquals(85f, silly.angle[0])
        // A bomb is used up; with none left a stone is fired instead.
        val b = SiegeRules.shoot(calm, 40f, .5f, SiegeShot.BOMB); assertEquals(1, b.bombs[0])
        val none = SiegeRules.shoot(calm.copy(bombs = listOf(0, 2)), 40f, .5f, SiegeShot.BOMB); assertEquals(0, none.bombs[0])
        // Knocking out the whole tower under the crown brings it down to the ground, where it breaks.
        val keep = Siege.crown(calm, 1)!!; val under = calm.copy(blocks = calm.blocks.filterNot { it.side == 1 && abs(it.x - keep.x) < .5f && it.kind != 2 })
        val w = SiegeWorld(under); w.settle(); assertTrue(w.bricks.none { it.side == 1 && it.kind == 2 }, "a crown left hanging fell")
        // A battle always ends.
        var s = calm; var n = 0; val rng = Random(1); while (s.winner < 0 && n < 200) { s = SiegeRules.shoot(s, 10f + rng.nextFloat() * 20f, .05f + rng.nextFloat() * .1f, SiegeShot.STONE); n++ }
        assertTrue(s.winner >= 0 && n <= Siege.MOST)
        val save = DuoSave(hit, Siege.next(hit, 4).copy(two = true), true); assertEquals(save, GameSaveJson.decodeFromString(DuoSave.serializer(SiegeState.serializer()), GameSaveJson.encodeToString(DuoSave.serializer(SiegeState.serializer()), save)))
    }

    /** A plain person: a first guess from the distance, then more or less power from where the last ball came down; the wind only partly allowed for. */
    private class Person(seed: Int) { val rng = Random(seed); var angle = 40f + Random(seed).nextFloat() * 15f; var power = -1f; var lastWind = 0f
        fun aim(s: SiegeState): Pair<Float, Float> {
            val crown = Siege.crown(s, 1) ?: s.blocks.filter { it.side == 1 }.maxBy { it.y }
            if (power < 0f) { val d = crown.x - Siege.cannonX(0); power = ((sqrt(d * Siege.G) - 4f) / 12f * (1f + (rng.nextFloat() - .5f) * .35f)).coerceIn(.1f, 1f) }
            power = (power + (s.wind - lastWind) * .012f * rng.nextFloat()).coerceIn(.05f, 1f); lastWind = s.wind
            return angle to power }
        fun saw(s: SiegeState, landX: Float) { val crown = Siege.crown(s, 1) ?: return; val dx = landX - (crown.x + .5f)
            power = (power - dx * .018f * (.6f + rng.nextFloat() * .8f)).coerceIn(.05f, 1f) }
    }

    private fun battle(level: Int, seed: Int): SiegeState {
        var s = Siege.start(level, false, false, seed); val me = Person(seed); val bot = SiegeBot(SiegeBot.mix(level, 1), seed * 5)
        while (s.winner < 0) {
            s = if (s.turn == 0) { val (a, p) = me.aim(s); val w = SiegeWorld(s); w.fire(0, a, p, SiegeShot.STONE); w.settle(); me.saw(s, w.bursts.firstOrNull()?.first ?: 99f); w.result(0, a, p, SiegeShot.STONE) }
            else { val (a, p, k) = bot.aim(s); SiegeRules.shoot(s, a, p, k) }
        }
        return s
    }

    @Test fun levelsAreFair() {
        for (level in listOf(1, 6, 14)) {
            val n = 24; var wins = 0; var shots = 0
            for (seed in 1..n) { val s = battle(level, seed); if (s.winner == 0) wins++; shots += s.shots }
            println("@ level $level: a plain person wins $wins of $n, ${shots / n} shots a battle")
            if (level == 1) assertTrue(wins > n * 55 / 100, "level 1 too hard")
            if (level == 14) assertTrue(wins in 1 until n * 85 / 100, "level 14 not right")
        }
    }

    @Test fun playOnScreen() {
        val g = game
        fun json(solo: SiegeState, duo: SiegeState = Siege.start(3, true, true, 9), two: Boolean = false) = GameSaveJson.encodeToString(DuoSave.serializer(SiegeState.serializer()), DuoSave(solo, duo, two))
        SportScreen("siege", g, false, level = 1).use { v ->
            v.wait(600); v.shot("start")
            v.drag(.5f, .5f, .35f, .62f, 400) { v.shot("aim") }; v.wait(700); v.shot("fly"); v.wait(1600); v.shot("burst"); v.wait(2500); v.shot("bot"); v.wait(3000); v.shot("later")
        }
        // A battle well on, with both castles knocked about.
        var mid = Siege.start(6, false, false, 21); val rng = Random(2)
        repeat(8) { val (a, p, _) = SiegeRules.bestAim(mid, mid.turn, mid.wind); mid = SiegeRules.shoot(mid, a + (rng.nextFloat() - .5f) * 10f, p, if (it == 2) SiegeShot.BOMB else SiegeShot.STONE); if (mid.winner >= 0) return@repeat }
        if (mid.winner < 0) SportScreen("siege", g, true, level = 6, save = json(mid.copy(turn = 0))).use { v -> v.wait(600); v.shot("night"); v.drag(.5f, .5f, .3f, .6f, 400); v.wait(900); v.shot("night2") }
        SportScreen("siege", g, false, save = json(Siege.start(1, false, false, 2), Siege.start(4, true, true, 8).copy(turn = 1), true)).use { v -> v.wait(600); v.drag(.5f, .5f, .7f, .6f, 400) { v.shot("twoaim") }; v.wait(1200); v.shot("two") }
        SportScreen("siege", g, false, 1280, 800, 1f, level = 4).use { v -> v.wait(600); v.drag(.6f, .5f, .45f, .6f, 400); v.wait(1500); v.shot("desk") }
        SportScreen("siege", g, true, 2340, 1080, 2.75f, level = 9).use { v -> v.wait(600); v.drag(.6f, .5f, .45f, .6f, 400); v.wait(1500); v.shot("side") }
        SportScreen("siege", g, false, 720, 1280, 2.1f, endless = true).use { v -> v.wait(600); v.shot("small") }
        for (i in 0..3) SportScreen("siege", g, i == 1, guide = true).use { v -> repeat(i) { v.tap(.6f, .74f); v.wait(500) }; v.wait(2600); v.shot("guide$i") }
    }
}
