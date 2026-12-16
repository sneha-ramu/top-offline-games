package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.random.Random
import kotlin.test.*

class SpiderTest {
    private fun solved(s: SpiderState, part: Float): SpiderState { val way = way(s); var n = s; for (m in way.take((way.size * part).toInt())) { while (Spider.ready(n) >= 0) n = Spider.collect(n); n = Spider.play(n, m) }; return n }
    private fun way(s: SpiderState): List<SpiderMove> { if (s.suits == 4) return Spider.known(s); val k = SpiderSolver(2500, 30); assertTrue(k.solve(s) || SpiderSolver(8000, 120).let { b -> b.solve(s) && return b.moves }, "level ${s.level} deal ${s.deal} suits ${s.suits}"); return k.moves }

    @Test fun rules() {
        fun col(t: String, pack: Int = 0) = Cards.list(t).map { Card(it.id + 52 * pack) }
        val s = SpiderState(1, suits = 2, stock = Cards.deck(1).take(20), columns = listOf(col("KS 9S 8S 7S"), col("TH"), col("TS", 1), col("8H 7H"), emptyList(), col("9H"), col("2S"), col("3H"), col("KH"), col("QS")), hidden = listOf(1, 0, 0, 0, 0, 0, 0, 0, 0, 0))
        assertEquals(3, Spider.run(s, 0)); assertTrue(Spider.allowed(s, SpiderMove(0, 3, 1))); assertTrue(Spider.allowed(s, SpiderMove(0, 3, 2))); assertFalse(Spider.allowed(s, SpiderMove(0, 4, 4)), "face-down card"); assertTrue(Spider.allowed(s, SpiderMove(0, 2, 4)), "anything to a space"); assertFalse(Spider.allowed(s, SpiderMove(3, 1, 0)))
        assertEquals(SpiderMove(0, 3, 2), Spider.best(s, 0, 1), "own suit first"); assertFalse(Spider.allowed(s, Spider.Deal), "no new cards onto an empty column")
        val t = Spider.play(s, SpiderMove(0, 3, 2)); assertEquals(0, t.hidden[0]); assertEquals(s.copy(moves = 2, undos = 1), Spider.undo(t)); assertEquals(t, GameSaveJson.decodeFromString(SpiderState.serializer(), GameSaveJson.encodeToString(SpiderState.serializer(), t)))
        val run = (13 downTo 2).map { Cards.of(it, 0) }; val r = SpiderState(1, stock = emptyList(), columns = listOf(col("4H") + run, listOf(Cards.of(1, 0))) + List(8) { emptyList() }, hidden = listOf(1) + List(9) { 0 })
        assertEquals(-1, Spider.ready(r)); val q = Spider.play(r, SpiderMove(1, 1, 0)); assertEquals(0, Spider.ready(q)); val z = Spider.collect(q); assertEquals(1, z.done.size); assertEquals(0, z.hidden[0], "the card under the run turns over"); assertEquals(r.columns, Spider.undo(z).columns)
        for (suits in listOf(1, 2, 4)) { val p = Spider.new(1, true, suits, 5); val all = p.columns.flatten() + p.stock; assertEquals(104, all.toSet().size); assertEquals(suits, all.map { it.suit }.toSet().size); assertTrue(all.groupBy { it.suit to it.rank }.values.all { it.size == 8 / suits }) }
    }

    @Test fun everyDealCanBeWon() {
        val deals = (1..30).map { Spider.new(it) } + listOf(60, 101, 250, 1000).map { Spider.new(it) } + (1..8).flatMap { d -> listOf(1, 2, 4).map { Spider.new(1, true, it, d * 977) } }
        deals.parallelStream().forEach { s ->
            var n = s; for (m in way(s)) { while (Spider.ready(n) >= 0) n = Spider.collect(n); assertTrue(Spider.allowed(n, m), "$m"); n = Spider.play(n, m) }; while (Spider.ready(n) >= 0) n = Spider.collect(n); assertTrue(Spider.won(n))
        }
        println("# suits by level: " + (1..30).joinToString(" ") { "${Spider.new(it).suits}" })
    }

    @Test fun levelsStartEasy() { var first = 0; for (level in listOf(1, 2, 3, 4, 5, 6, 7, 8, 10, 15, 19)) { val n = (1..30).count { CardDealsMaker.hasty(Spider.new(level), Random(it)) }; println("level $level suits ${Spider.new(level).suits}: a hasty player wins $n of 30"); if (level <= 5) first += n }; assertTrue(first >= 75, "$first of 150 in the first five levels") }

    @Test fun hintsLeadToTheEnd() {
        for (deal in 1..7) {
            var s = Spider.new(1, true, if (deal > 5) 4 else if (deal > 4) 2 else 1, deal * 31); var asked = 0; var line = emptyList<SpiderMove>(); var slow = 0L
            repeat(12) { SpiderHints.guess(s)?.let { m -> s = Spider.play(s, m); while (Spider.ready(s) >= 0) s = Spider.collect(s) } }
            while (!Spider.won(s) && asked++ < 900) {
                if (line.isEmpty()) { val t = System.nanoTime(); val h = SpiderHints.help(s, 4000); slow = maxOf(slow, (System.nanoTime() - t) / 1_000_000); if (h.move == null) { repeat(h.back) { s = Spider.undo(s) }; continue }; line = h.line.ifEmpty { listOf(h.move!!) } }
                s = Spider.play(s, line.first()); line = line.drop(1); while (Spider.ready(s) >= 0) s = Spider.collect(s)
            }
            println("# deal $deal: $asked hints, slowest $slow ms"); assertTrue(Spider.won(s), "deal $deal")
        }
    }

    private val game = GameCatalog500.byId("spider_solitaire")!!
    private fun json(s: SpiderState) = GameSaveJson.encodeToString(SpiderState.serializer(), s)

    @Test fun pictures() {
        GameScreen("spid", game, false).use { it.wait(500); it.shot("deal"); it.wait(2400); it.shot("start"); it.tap(.92f, .2f); it.wait(330); it.shot("row"); it.wait(900); it.shot("row2") }
        val one = Spider.new(3); var s = one; var before: SpiderState? = null
        for (m in way(one)) { while (Spider.ready(s) >= 0) s = Spider.collect(s); s = Spider.play(s, m); if (s.done.size == 2 && Spider.ready(s) >= 0) { before = s; break } }
        GameScreen("spid", game, false, level = 3, save = json(before!!)).use { it.wait(700); it.shot("fly1"); it.wait(250); it.shot("fly2"); it.wait(700); it.shot("fly3") }
        GameScreen("spid", game, false, level = 12, save = json(solved(Spider.new(12), .5f))).use { it.wait(700); it.shot("mid"); it.tap(.37f, .95f); for (i in 1..4) { Thread.sleep(250); it.wait(50); it.shot("hint$i") } }
        GameScreen("spid", game, true, level = 26, save = json(solved(Spider.new(26), .6f))).use { it.wait(700); it.shot("late") }
        GameScreen("spid", game, true, level = 3, save = json(solved(Spider.new(3), 1f))).use { it.wait(2700); it.shot("win1"); it.wait(700); it.shot("win2") }
        GameScreen("spid", game, false, 1280, 800, 1f, endless = true, save = json(solved(Spider.new(1, true, 2, 5), .5f))).use { it.wait(700); it.shot("desk") }
        GameScreen("spid", game, true, 2340, 1080, 2.75f, level = 5, save = json(solved(Spider.new(5), .7f))).use { it.wait(700); it.shot("side") }
        GameScreen("spid", game, false, 720, 1280, 2.1f, endless = true, save = json(solved(Spider.new(1, true, 4, 9), .4f))).use { it.wait(700); it.shot("small") }
        GameScreen("spid", game, false, guide = true).use { g -> g.wait(1500); g.shot("guide1"); for (i in 2..4) { g.tap(.65f, .755f); g.wait(1500); g.shot("guide$i") } }
    }
}
