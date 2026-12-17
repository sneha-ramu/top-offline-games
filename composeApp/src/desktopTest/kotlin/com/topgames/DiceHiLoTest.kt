package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*

class DiceHiLoTest {
    @Test fun odds() {
        assertEquals(36, DiceHiLo.Ways.values.sum())
        assertEquals(0.0, DiceHiLo.pays(12, 1)); assertEquals(0.0, DiceHiLo.pays(2, -1))
        assertEquals(1.36, DiceHiLo.pays(5, 1)); assertEquals(5.91, DiceHiLo.pays(5, -1))
        // Every guess returns less than it costs.
        for (t in 2..12) for (way in listOf(1, -1)) { val p = DiceHiLo.chance(t, way); if (p > 0) assertTrue(p * DiceHiLo.pays(t, way) < 1.0, "$t $way") }
    }

    @Test fun rules() {
        var s = DiceHiLo.start(DiceHiLo.new(1, seed = 3)); assertEquals(DiceHiLoStep.RUN, s.step); assertEquals(475, s.chips); assertEquals(25, s.pot)
        assertFalse(DiceHiLo.canCash(s))
        repeat(200) { if (s.step == DiceHiLoStep.RUN) { val way = if (DiceHiLo.chance(s.total, 1) >= DiceHiLo.chance(s.total, -1)) 1 else -1; val before = s.total; val n = DiceHiLo.guess(s, way)
            val right = if (way > 0) n.total > before else n.total < before; assertEquals(right, n.step == DiceHiLoStep.RUN); s = if (n.step == DiceHiLoStep.RUN && n.streak >= 2) DiceHiLo.cash(n) else n } else s = DiceHiLo.start(s) }
        // Out of chips: the house lends 500.
        val broke = DiceHiLo.start(DiceHiLo.new(1, seed = 1).copy(chipsBy = listOf(0))); assertEquals(1, broke.loans); assertTrue(broke.chips > 0)
        // Friends: each has their own chips and the dice pass on.
        val f = DiceHiLo.new(1, seed = 2, people = 3); val g1 = DiceHiLo.start(f); assertEquals(475, g1.chipsBy[0]); assertEquals(500, g1.chipsBy[1])
        val lost = generateSequence(g1) { if (it.step == DiceHiLoStep.RUN) DiceHiLo.guess(it, if (DiceHiLo.canGuess(it, 1)) 1 else -1) else null }.last(); assertEquals(1, DiceHiLo.pass(lost).seat)
    }

    /** Long simulated play: what comes back for each chip staked, for several ways of playing. */
    @Test fun returns() {
        for ((name, cashAt) in listOf("cash after 1" to 1, "cash after 2" to 2, "cash after 4" to 4)) {
            var staked = 0L; var back = 0L; var s = DiceHiLo.new(1, true, seed = 99).copy(chipsBy = listOf(1_000_000_000))
            repeat(200_000) {
                s = DiceHiLo.start(s.copy(stake = 25)); staked += s.stake
                while (s.step == DiceHiLoStep.RUN) { if (s.streak >= cashAt) { back += s.pot; s = DiceHiLo.cash(s); break }; val way = if (DiceHiLo.chance(s.total, 1) >= DiceHiLo.chance(s.total, -1)) 1 else -1; s = DiceHiLo.guess(s, way) }
            }
            val rtp = back.toDouble() / staked; println("# dice hi-lo, $name: returns ${"%.4f".format(rtp)}"); assertTrue(rtp in .90..0.99, "$name $rtp")
        }
    }

    private val g = GameCatalog500.byId("crazy_eights_parlor")!!.copy(id = "dice_hilo_wheel", title = "Dice Hi-Lo", subtitle = "Higher or lower on two dice")
    private fun json(s: DiceHiLoState) = GameSaveJson.encodeToString(DiceHiLoState.serializer(), s)

    @Test fun save() { val s = DiceHiLo.start(DiceHiLo.new(2, seed = 5)); assertEquals(s, GameSaveJson.decodeFromString(DiceHiLoState.serializer(), json(s))) }

    @Test fun pictures() {
        GameScreen("dice", g, false).use { s -> s.wait(900); s.shot("start"); Duel2pScreen(s).tapText("Roll"); s.wait(2200); s.shot("rolled") }
        var run = DiceHiLo.start(DiceHiLo.new(3, seed = 11)); while (run.total < 5 || run.total > 9) run = DiceHiLo.start(run.copy(step = DiceHiLoStep.CASHED))
        GameScreen("dice", g, false, level = 3, save = json(run)).use { s -> s.wait(700); s.shot("run"); Duel2pScreen(s).tapText("Hint"); s.wait(300); s.shot("hint"); Duel2pScreen(s).tapText("Higher"); s.wait(400); s.shot("spinning"); s.wait(2000); s.shot("after") }
        GameScreen("dice", g, true, level = 3, save = json(run.copy(streak = 3, mult = 2.6, pot = 65))).use { s -> s.wait(700); s.shot("dark") }
        GameScreen("dice", g, false, keep = false).use { s -> val d = Duel2pScreen(s); d.friends(json(DiceHiLo.new(1, seed = 4, people = 3).copy(chipsBy = listOf(540, 380, 500)))); s.wait(700); s.shot("friends") }
        GameScreen("dice", g, false, 1280, 800, 1f, level = 3, save = json(run)).use { it.wait(700); it.shot("desk") }
        GameScreen("dice", g, true, 2340, 1080, 2.75f, level = 3, save = json(run)).use { it.wait(700); it.shot("side") }
        GameScreen("dice", g, false, 720, 1280, 2.1f, level = 3, save = json(run)).use { it.wait(700); it.shot("small") }
        GameScreen("dice", g, false, guide = true).use { s -> s.wait(2400); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .755f); s.wait(2800); s.shot("guide$i") } }
    }
}
