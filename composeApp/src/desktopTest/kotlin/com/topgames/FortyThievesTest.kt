package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import java.io.File
import java.util.stream.IntStream
import kotlin.random.Random
import kotlin.test.*

class FortyThievesTest {
    companion object {
        fun hasty(start: FortyState, r: Random): Boolean {
            var s = start; var last: FortyMove? = null
            repeat(1500) {
                if (Forty.won(s) || Forty.canFinish(s)) return true
                var m = FortyHints.guess(s, last?.let { FortyMove(it.to, it.from) }) ?: return false
                if (r.nextInt(8) == 0 && Forty.canTurn(s)) m = Forty.Turn
                last = m; s = Forty.step(s, m)
            }
            return false
        }
        fun way(s: FortyState, budget: Int = 400_000): List<FortyMove> { val k = FortySolver(budget); assertTrue(k.solve(s), "level ${s.level} deal ${s.deal} cannot be won"); return k.moves }
        fun later(s0: FortyState, part: Float): FortyState { val w = way(s0); var s = s0; for (m in w.take((w.size * part).toInt())) s = Forty.play(s, m); return s }
    }

    @Test fun rules() {
        val d = Forty.from(Cards.deck(2)); assertEquals(List(10) { 4 }, d.columns.map { it.size }); assertEquals(64, d.stock.size); assertEquals(104, (d.columns.flatten() + d.stock).toSet().size)
        val h = MutableList(8) { emptyList<Card>() }; h[1] = Cards.list("AH 2H"); h[5] = listOf(Cards.of(1, 1, 1))
        val s = FortyState(1, homes = h, columns = listOf(Cards.list("KS 3H"), Cards.list("4H"), emptyList(), Cards.list("9C 8C"), Cards.list("9D"), Cards.list("TD"), Cards.list("JS"), Cards.list("5C"), Cards.list("QH"), Cards.list("2S")), stock = Cards.list("7D AS"), waste = Cards.list("8D"), rounds = 2)
        assertTrue(Forty.allowed(s, FortyMove(Forty.COLUMN + 0, Forty.HOME + 1)), "three of hearts on two"); assertFalse(Forty.allowed(s, FortyMove(Forty.COLUMN + 0, Forty.HOME + 5)), "the other hearts foundation has only the ace")
        assertEquals(Forty.HOME + 1, Forty.best(s, Forty.COLUMN + 0)?.to)
        assertTrue(Forty.allowed(s, FortyMove(Forty.WASTE, Forty.COLUMN + 4)), "eight of diamonds on nine of diamonds"); assertFalse(Forty.allowed(s, FortyMove(Forty.COLUMN + 4, Forty.COLUMN + 3)), "nine of diamonds on eight of clubs")
        assertTrue(Forty.allowed(s, FortyMove(Forty.COLUMN + 4, Forty.COLUMN + 5)), "nine on ten of diamonds"); assertFalse(Forty.allowed(s, FortyMove(Forty.COLUMN + 3, Forty.COLUMN + 4)), "clubs on diamonds")
        assertTrue(Forty.allowed(s, FortyMove(Forty.COLUMN + 3, Forty.COLUMN + 2)), "any card into a space"); assertTrue(Forty.allowed(s, FortyMove(Forty.COLUMN + 1, Forty.COLUMN + 2)), "a lone card may move into a space too, pointless as it is")
        var t = Forty.play(s, Forty.Turn); assertEquals(Cards.list("8D AS"), t.waste); t = Forty.play(t, Forty.Turn); assertTrue(t.stock.isEmpty()); assertTrue(Forty.canTurn(t))
        t = Forty.play(t, Forty.Turn); assertEquals(1, t.passes); assertEquals(Cards.list("7D AS 8D"), t.stock); assertTrue(t.waste.isEmpty())
        t = Forty.play(t, Forty.Turn); t = Forty.play(t, Forty.Turn); t = Forty.play(t, Forty.Turn); assertFalse(Forty.canTurn(t), "only two passes")
        assertEquals(s.copy(moves = 12, undos = 6), (1..6).fold(t) { x, _ -> Forty.undo(x) })
        assertEquals(t, GameSaveJson.decodeFromString(FortyState.serializer(), GameSaveJson.encodeToString(FortyState.serializer(), t)))
        assertEquals(s.columns, Forty.restart(t).columns)
    }

    @Test fun everyDealCanBeWon() {
        val deals = (1..40).map { Forty.new(it) } + listOf(75, 120, 333).map { Forty.new(it) } + (1..12).map { Forty.new(1, true, it * 977) }
        deals.parallelStream().forEach { s -> var now = s; for (m in way(s)) { assertTrue(Forty.allowed(now, m), "$m"); now = Forty.play(now, m) }; assertTrue(Forty.won(now)) }
        assertEquals(40, (1..40).map { Forty.new(it).columns }.toSet().size)
    }

    @Test fun levelsStartEasy() {
        for (level in listOf(1, 2, 3, 5, 10, 20, 21, 30, 60)) { val n = (1..30).count { hasty(Forty.new(level), Random(it)) }; println("# forty level $level: a hasty player wins $n of 30") }
    }

    @Test fun hintsLeadToTheEnd() {
        for (deal in 1..6) {
            var s = Forty.new(1, true, deal * 31); var asked = 0; var line = emptyList<FortyMove>()
            repeat(25) { FortyHints.guess(s)?.let { s = Forty.play(s, it) } }
            while (!Forty.won(s) && asked++ < 900) {
                if (line.isNotEmpty()) { s = Forty.play(s, line.first()); line = line.drop(1); continue }
                val t = System.nanoTime(); val h = FortyHints.help(s); val ms = (System.nanoTime() - t) / 1_000_000; if (ms > 900) println("# hint took $ms ms")
                if (h.move != null) { s = Forty.play(s, h.move!!); line = h.line.drop(1) } else { assertTrue(h.back > 0, "deal $deal"); repeat(h.back) { s = Forty.undo(s) } }
            }
            assertTrue(Forty.won(s), "deal $deal")
        }
    }

    /** Makes FortyThievesDeals.kt: seeds the solver has won with two passes and with one, easiest first. Runs only with DEALS=<folder>. */
    @Test fun makeDeals() {
        val dir = System.getenv("DEALS") ?: return
        val found = IntStream.rangeClosed(1, 700).parallel().mapToObj { seed ->
            val pack = Cards.shuffled(Cards.deck(2), seed.toLong())
            val need = (1..2).firstOrNull { k -> FortySolver(120_000).solve(Forty.from(pack, rounds = k)) }
            if (need == null) null else Triple(seed, need, (1..20).count { hasty(Forty.from(pack, rounds = 2), Random(seed * 100L + it)) })
        }.toList().filterNotNull()
        println("# forty: ${found.size} of 700 won; by passes ${found.groupingBy { it.second }.eachCount().toSortedMap()}")
        fun list(k: Int) = found.filter { it.second <= k }.sortedByDescending { it.third }.map { it.first }
        fun table(name: String, seeds: List<Int>) = "    val $name = read(\n" + seeds.joinToString(" ") { it.toString(36) }.chunked(180).joinToString(" +\n") { "        \"$it\"" } + "\n    )\n"
        File(dir, "FortyThievesDeals.kt").writeText("package com.topgames.core.games\n\n/**\n * Forty Thieves deals (seeds for [Cards.shuffled] of two packs) that a solver has won, easiest first: with two passes through the pack, and with one. Made by FortyThievesTest.makeDeals.\n */\nobject FortyDeals {\n    private fun read(t: String) = t.split(\" \").map { it.toInt(36) }.toIntArray()\n" + table("two", list(2)) + table("one", list(1)) + "}\n")
    }

    private val game get() = (GameCatalog500.byId("forty_thieves") ?: GameCatalog500.byId("spider_solitaire")!!).copy(id = "forty_thieves", title = "Forty Thieves", subtitle = "Two packs, ten piles, down in suit")
    private fun json(s: FortyState) = GameSaveJson.encodeToString(FortyState.serializer(), s)

    @Test fun pictures() {
        GameScreen("ft", game, false).use { it.wait(60); it.shot("deal"); it.wait(2800); it.shot("start") }
        GameScreen("ft", game, false, level = 12, save = json(later(Forty.new(12), .4f))).use { it.wait(500); it.shot("mid"); it.tap(.37f, .95f); for (i in 1..4) { Thread.sleep(300); it.wait(60); it.shot("hint$i") } }
        GameScreen("ft", game, true, level = 3, save = json(later(Forty.new(3), .75f))).use { it.wait(500); it.shot("late") }
        GameScreen("ft", game, false, level = 3, save = json(later(Forty.new(3), 1f))).use { it.wait(900); it.shot("win1"); it.wait(600); it.shot("win2") }
        var e = Forty.new(25); var n = 0; while (!Forty.stuck(e) && n++ < 3000) e = Forty.play(e, FortyHints.guess(e) ?: break); GameScreen("ft", game, false, level = 25, save = json(e)).use { it.wait(1500); it.shot("stuck") }
        GameScreen("ft", game, false, 1280, 800, 1f, endless = true, save = json(later(Forty.new(1, true, 77), .4f))).use { it.wait(700); it.shot("desk") }
        GameScreen("ft", game, true, 2340, 1080, 2.75f, level = 5, save = json(later(Forty.new(5), .5f))).use { it.wait(700); it.shot("side") }
        GameScreen("ft", game, false, 720, 1280, 2.1f, endless = true, save = json(later(Forty.new(1, true, 78), .3f))).use { it.wait(700); it.shot("small") }
        GameScreen("ft", game, false, guide = true).use { g -> g.wait(1900); g.shot("guide1"); for (i in 2..4) { g.tap(.65f, .755f); g.wait(1900); g.shot("guide$i") } }
    }
}
