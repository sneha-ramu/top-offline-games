package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*

class PlinkoTest {
    private val p = Plinko

    @Test fun rules() {
        for (risk in 0..2) for (rows in 8..16) {
            val t = p.table(risk, rows); assertEquals(rows + 1, t.size); assertEquals(t, t.reversed(), "symmetric $risk $rows")
            val rtp = p.returnToPlayer(risk, rows); assertTrue(rtp in .962..0.978, "risk $risk rows $rows: $rtp")
        }
        println("# Plinko pays back " + (0..2).joinToString { r -> "%.2f..%.2f".format((8..16).minOf { p.returnToPlayer(r, it) } * 100, (8..16).maxOf { p.returnToPlayer(r, it) } * 100) } + " in 100 (low, medium, high)")
        // A drop takes the bet and pays the slot; the slot is the number of rights; the same seed falls the same way.
        val s = p.drop(p.new(1, false, 4)); val b = s.recent.last()
        assertEquals(b.path.countOneBits(), b.slot); assertEquals(p.table(1, 12)[b.slot], b.tenths); assertEquals(10 * b.tenths / 10, b.pay); assertEquals(500 - 10 + b.pay, s.chips); assertEquals(s, p.drop(p.new(1, false, 4)))
        assertTrue(b.path < (1 shl 12))
        val broke = p.drop(p.new(1, false, 2).copy(chips = 3, bet = 100)); assertEquals(1, broke.loans); assertEquals(100, broke.bet)
        assertEquals(10, p.withRows(p.new(1, false, 1), 10).rows); assertEquals(2, p.withRisk(p.new(1, false, 1), 2).risk)
        var many = p.new(1, false, 1); repeat(40) { many = p.drop(many.copy(chips = 9999)) }; assertEquals(30, many.recent.size); assertEquals(39, many.recent.last().id)
        assertEquals(s, GameSaveJson.decodeFromString(PlinkoState.serializer(), GameSaveJson.encodeToString(PlinkoState.serializer(), s)))
        // Long runs land where the odds say and return what the tables promise.
        for ((risk, rows) in listOf(0 to 8, 1 to 12, 2 to 16)) {
            var t = p.new(1, true, 21).copy(risk = risk, rows = rows, bet = 10); var back = 0L; val n = 300_000; val counts = IntArray(rows + 1)
            repeat(n) { t = p.drop(t.copy(chips = 1_000_000)); back += t.recent.last().pay; counts[t.recent.last().slot]++ }
            val mid = rows / 2; assertEquals(p.chance(rows, mid), counts[mid] / n.toDouble(), .01)
            println("# risk $risk rows $rows: 300000 balls returned ${back * 100.0 / (10L * n)} in 100"); assertTrue(back * 1.0 / (10L * n) in (if (risk == 2) .85..1.1 else .94..1.0))
        }
    }

    @Test fun goals() {
        for (lv in listOf(1, 10, 40, 80)) {
            val r = (1..40).map { seed -> var s = p.new(lv, false, seed * 43L).copy(risk = 2, rows = 16); var n = 0
                while (!p.reached(s) && n < 40000) { s = p.drop(s.copy(bet = p.Bets.lastOrNull { it <= maxOf(5, s.chips / 10) } ?: 5)); n++ }
                assertTrue(p.reached(s), "level $lv seed $seed"); n to s.loans }
            println("level $lv goal ${p.goal(lv)}: median ${r.map { it.first }.sorted()[20]} drops, loans ${r.sumOf { it.second } / 40f}")
        }
    }

    private val game = GameCatalog500.byId("plinko_prize_drop")!!
    private fun json(s: PlinkoState) = GameSaveJson.encodeToString(PlinkoState.serializer(), s)

    @Test fun pictures() {
        val drop = .78f to .867f
        var played = p.new(1, true, 5); repeat(6) { played = p.drop(played) }
        GameScreen("plinko", game, false).use { it.wait(1200); it.shot("start") }
        GameScreen("plinko", game, false, endless = true, save = json(played)).use { g -> repeat(5) { g.tap(drop.first, drop.second); g.wait(260) }; g.wait(500); g.shot("falling"); g.wait(3000); g.shot("landed") }
        GameScreen("plinko", game, true, endless = true, save = json(played.copy(rows = 16, risk = 2))).use { g -> repeat(8) { g.tap(drop.first, drop.second); g.wait(200) }; g.wait(1200); g.shot("high16") }
        GameScreen("plinko", game, false, 1280, 800, 1f, endless = true, save = json(played.copy(rows = 14, risk = 0))).use { g -> g.wait(900); g.shot("desk") }
        GameScreen("plinko", game, true, 2340, 1080, 2.75f, save = json(played.copy(endless = false, level = 1, chips = 500))).use { g -> g.wait(900); g.shot("side") }
        GameScreen("plinko", game, false, 720, 1280, 2.1f, endless = true, save = json(played.copy(rows = 16))).use { g -> g.wait(900); g.shot("small") }
        GameScreen("plinko", game, false, guide = true).use { g -> g.wait(1500); g.shot("guide1"); for (i in 2..4) { g.tap(.65f, .755f); g.wait(2200); g.shot("guide$i") } }
    }
}
