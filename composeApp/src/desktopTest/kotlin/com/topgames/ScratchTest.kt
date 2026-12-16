package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*

class ScratchTest {
    private val k = Scratch

    @Test fun rules() {
        println("# Scratch Cards pay back ${k.returnToPlayer * 100} in 100, a prize on ${k.winChance * 100} in 100 cards")
        assertTrue(k.returnToPlayer in .96..0.975)
        // Every card has exactly one triple if it won and none if it lost; prizes match the tier.
        var s = k.new(1, true, 5).copy(chips = 10_000_000); var back = 0L; var paid = 0L
        repeat(200_000) {
            s = k.buy(s.copy(design = it % 4)); val c = s.card!!
            val counts = c.symbols.groupingBy { x -> x }.eachCount()
            assertEquals(if (c.tier >= 0) 1 else 0, counts.values.count { n -> n >= 3 }, "card $it")
            assertTrue(counts.values.all { n -> n <= 3 })
            if (c.tier >= 0) { assertEquals(3, counts[c.tier]); assertEquals(c.price * k.Tiers[c.tier], c.prize) }
            assertTrue(k.busy(s)); assertEquals(s, k.buy(s))
            s = k.revealAll(s); back += s.card!!.prize; paid += s.card!!.price
        }
        println("# 200000 cards returned ${back * 100.0 / paid} in 100"); assertTrue(back * 1.0 / paid in .93..1.0)
        // Spots open one at a time; the prize lands when the last one opens.
        var t = k.buy(k.new(1, false, 11)); val before = t.chips
        for (i in 0..7) { t = k.reveal(t, i); assertFalse(t.card!!.done) }
        assertEquals(t, k.reveal(t, 3)); t = k.reveal(t, 8); assertTrue(t.card!!.done); assertEquals(before + t.card!!.prize, t.chips)
        // Out of chips: the house lends; a dear card falls back to one you can pay for.
        val broke = k.buy(k.new(1, false, 2).copy(chips = 3, design = 3)); assertEquals(1, broke.loans); assertEquals(3, broke.design)
        val poor = k.buy(k.new(1, false, 2).copy(chips = 30, design = 3)); assertEquals(1, poor.design); assertEquals(5, poor.chips)
        val mid = k.scratched(t.copy(card = t.card!!.copy(done = false)), "0101")
        assertEquals(mid, GameSaveJson.decodeFromString(ScratchState.serializer(), GameSaveJson.encodeToString(ScratchState.serializer(), mid)))
    }

    @Test fun goals() {
        for (lv in listOf(1, 10, 40, 80)) {
            val res = (1..40).map { seed -> var s = k.new(lv, false, seed * 31L); var n = 0
                while (!k.reached(s) && n < 30000) { val d = k.Prices.indices.last { k.Prices[it] <= maxOf(10, s.chips / 15) }; s = k.revealAll(k.buy(s.copy(design = d))); n++ }
                assertTrue(k.reached(s), "level $lv seed $seed"); n to s.loans }
            println("level $lv goal ${k.goal(lv)}: median ${res.map { it.first }.sorted()[20]} cards, loans ${res.sumOf { it.second } / 40f}")
        }
    }

    private val game = GameCatalog500.byId("golden_scratch_cards")!!
    private fun json(s: ScratchState) = GameSaveJson.encodeToString(ScratchState.serializer(), s)
    private fun won(design: Int, tier: Int): ScratchState { for (seed in 1L..50000L) { val s = k.buy(k.new(1, true, seed).copy(design = design)); if (s.card!!.tier == tier) return s }; error("none") }

    @Test fun pictures() {
        val go = .78f to .867f
        GameScreen("scratch", game, false).use { it.wait(1200); it.shot("start") }
        GameScreen("scratch", game, false, endless = true).use { g -> g.tap(go.first, go.second); g.wait(900); g.shot("fresh") }
        // Partly scratched: three spots open and a scrape across the middle row.
        val part = won(0, 2).let { s -> k.reveal(k.reveal(k.reveal(s, 0), 4), 8) }
        val mask = String(CharArray(Scratch.GRID * Scratch.GRID) { val y = it / Scratch.GRID; val x = it % Scratch.GRID; if (y in 11..14 && x in 3..20) '1' else '0' })
        GameScreen("scratch", game, false, endless = true, save = json(k.scratched(part, mask))).use { g -> g.wait(900); g.shot("scratching") }
        GameScreen("scratch", game, true, endless = true, save = json(won(2, 4))).use { g -> g.tap(go.first, go.second); g.wait(1400); g.shot("win") }
        GameScreen("scratch", game, true, endless = true, save = json(won(3, -1))).use { g -> g.tap(go.first, go.second); g.wait(1400); g.shot("lose") }
        GameScreen("scratch", game, false, endless = true, save = json(won(1, 1))).use { g -> g.tap(.25f, .95f); g.wait(500); g.shot("odds") }
        GameScreen("scratch", game, false, 1280, 800, 1f, endless = true, save = json(part)).use { g -> g.wait(900); g.shot("desk") }
        GameScreen("scratch", game, true, 2340, 1080, 2.75f, endless = true, save = json(part)).use { it.wait(900); it.shot("side") }
        GameScreen("scratch", game, false, 720, 1280, 2.1f, endless = true, save = json(part)).use { it.wait(900); it.shot("small") }
        GameScreen("scratch", game, false, guide = true).use { g -> g.wait(1500); g.shot("guide1"); for (i in 2..4) { g.tap(.65f, .755f); g.wait(2400); g.shot("guide$i") } }
    }
}
