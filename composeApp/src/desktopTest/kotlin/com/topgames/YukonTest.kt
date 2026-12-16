package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import java.io.File
import java.util.stream.IntStream
import kotlin.random.Random
import kotlin.test.*

class YukonTest {
    companion object {
        /** A person in a hurry: sensible moves, now and then a random one, never looks ahead. */
        fun hasty(start: YukonState, r: Random): Boolean {
            var s = start; val seen = HashSet<String>(); var last: YukonMove? = null
            repeat(500) {
                if (Yukon.won(s) || s.hidden.all { it == 0 } && Yukon.finishing(s) != null) return true
                var m = YukonHints.guess(s, last?.let { YukonMove(it.to, it.count, it.from) }) ?: return false
                if (r.nextInt(6) == 0) { val all = (4..10).flatMap { a -> s.columns[a - 4].indices.map { i -> YukonMove(a, s.columns[a - 4].size - i, -1) } }.flatMap { x -> (4..10).map { YukonMove(x.from, x.count, it) } }.filter { Yukon.allowed(s, it) }; if (all.isNotEmpty()) m = all[r.nextInt(all.size)] }
                if (!seen.add(s.columns.toString() + s.homes)) return false
                last = m; s = Yukon.step(s, m)
            }
            return false
        }
        fun way(s: YukonState, budget: Int = 400_000): List<YukonMove> { val k = YukonSolver(budget); assertTrue(k.solve(s), "level ${s.level} deal ${s.deal} cannot be won"); return k.moves }
        fun later(s0: YukonState, part: Float): YukonState { val w = way(s0); var s = s0; for (m in w.take((w.size * part).toInt())) s = Yukon.play(s, m); return s }
    }

    @Test fun rules() {
        val d = Yukon.from(Cards.deck()); assertEquals(Yukon.Sizes, d.columns.map { it.size }); assertEquals((0..6).toList(), d.hidden); assertEquals(52, d.columns.flatten().toSet().size)
        val s = YukonState(1, homes = listOf(1, 0, 0, 0), columns = listOf(Cards.list("KD QS 3H"), Cards.list("5C TC"), emptyList(), Cards.list("4D 2S"), Cards.list("JH 7S 2C"), Cards.list("KS"), Cards.list("9H")), hidden = listOf(0, 1, 0, 1, 0, 0, 0))
        assertTrue(Yukon.allowed(s, YukonMove(Yukon.COLUMN + 4, 3, Yukon.COLUMN + 0).copy(count = 3)).not(), "the jack must go on the queen, not on the three")
        assertTrue(Yukon.allowed(s, YukonMove(Yukon.COLUMN + 4, 3, Yukon.COLUMN + 1)).not(), "red jack does not go on a black ten")
        assertEquals(3, Yukon.pick(s, Yukon.COLUMN + 4, 0), "the jack takes everything on it")
        assertTrue(Yukon.allowed(s.copy(columns = s.columns.toMutableList().also { it[0] = Cards.list("KD QS") }), YukonMove(Yukon.COLUMN + 4, 3, Yukon.COLUMN + 0)), "a group out of order moves on its first card")
        assertTrue(Yukon.allowed(s, YukonMove(Yukon.COLUMN + 0, 3, Yukon.COLUMN + 2)), "king to a space with its group"); assertFalse(Yukon.allowed(s, YukonMove(Yukon.COLUMN + 1, 1, Yukon.COLUMN + 2)), "ten to a space")
        assertFalse(Yukon.allowed(s, YukonMove(Yukon.COLUMN + 1, 2, Yukon.COLUMN + 6)), "face-down card"); assertTrue(Yukon.allowed(s, YukonMove(Yukon.COLUMN + 3, 1, Yukon.HOME)), "two on ace")
        val t = Yukon.play(s, YukonMove(Yukon.COLUMN + 3, 1, Yukon.HOME)); assertEquals(0, t.hidden[3], "the card under it turns over"); assertEquals(2, t.homes[0])
        assertEquals(s.copy(moves = 2, undos = 1), Yukon.undo(t))
        assertEquals(t, GameSaveJson.decodeFromString(YukonState.serializer(), GameSaveJson.encodeToString(YukonState.serializer(), t)))
        val back = Yukon.restart(Yukon.play(t, YukonMove(Yukon.COLUMN + 5, 1, Yukon.COLUMN + 2))); assertEquals(s.columns, back.columns)
    }

    @Test fun everyDealCanBeWon() {
        val deals = (1..60).map { Yukon.new(it) } + listOf(75, 120, 333, 1000, 4321).map { Yukon.new(it) } + (1..25).map { Yukon.new(1, true, it * 977) }
        deals.parallelStream().forEach { s ->
            var now = s; for (m in way(s)) { assertTrue(Yukon.allowed(now, m), "$m"); now = Yukon.play(now, m) }; assertTrue(Yukon.won(now))
            var u = now; while (u.past.isNotEmpty()) u = Yukon.undo(u); assertEquals(s.columns, u.columns)
        }
        assertEquals(60, (1..60).map { Yukon.new(it).columns }.toSet().size)
    }

    @Test fun levelsStartEasy() {
        for (level in listOf(1, 2, 3, 5, 8, 12, 20, 30, 45, 60, 90)) { val n = (1..40).count { hasty(Yukon.new(level), Random(it)) }; println("level $level: a hasty player wins $n of 40"); if (level < 4) assertTrue(n >= 12, "level $level") }
    }

    @Test fun hintsLeadToTheEnd() {
        for (deal in 1..12) {
            var s = Yukon.new(1, true, deal * 31); val r = Random(deal); var asked = 0; var line = emptyList<YukonMove>()
            repeat(25) { val m = YukonHints.guess(s); if (m != null) s = Yukon.play(s, m) }
            while (!Yukon.won(s) && asked++ < 400) {
                if (line.isNotEmpty()) { s = Yukon.play(s, line.first()); line = line.drop(1); continue }
                val t = System.nanoTime(); val h = YukonHints.help(s); val ms = (System.nanoTime() - t) / 1_000_000; if (ms > 700) println("# hint took $ms ms")
                if (h.move != null) { s = Yukon.play(s, h.move!!); line = h.line.drop(1) } else { assertTrue(h.back > 0, "deal $deal"); repeat(h.back) { s = Yukon.undo(s) } }
            }
            assertTrue(Yukon.won(s), "deal $deal after $asked hints")
        }
    }

    /** Makes YukonDeals.kt: seeds a solver has won, easiest first. Runs only with DEALS=<folder>. */
    @Test fun makeDeals() {
        val dir = System.getenv("DEALS") ?: return
        val found = IntStream.rangeClosed(1, 1000).parallel().mapToObj { seed ->
            val s = Yukon.from(Cards.shuffled(Cards.deck(), seed.toLong())); val k = YukonSolver(120_000)
            if (!k.solve(s)) null else Triple(seed, (1..30).count { hasty(s, Random(seed * 100L + it)) }, k.moves.size)
        }.toList().filterNotNull()
        println("# yukon: ${found.size} of 1000 won; hasty wins ${found.groupingBy { it.second / 5 }.eachCount().toSortedMap()}")
        val seeds = found.sortedWith(compareBy({ -it.second }, { it.third })).map { it.first }
        val table = "    val all = read(\n" + seeds.joinToString(" ") { it.toString(36) }.chunked(180).joinToString(" +\n") { "        \"$it\"" } + "\n    )\n"
        File(dir, "YukonDeals.kt").writeText("package com.topgames.core.games\n\n/**\n * Yukon deals (seeds for [Cards.shuffled]) that a solver has won, easiest first. Made by YukonTest.makeDeals.\n */\nobject YukonDeals {\n    private fun read(t: String) = t.split(\" \").map { it.toInt(36) }.toIntArray()\n$table}\n")
    }

    private val game get() = (GameCatalog500.byId("yukon_solitaire") ?: GameCatalog500.byId("klondike_solitaire")!!).copy(id = "yukon_solitaire", title = "Yukon", subtitle = "Move any open group, no stock to turn")
    private fun json(s: YukonState) = GameSaveJson.encodeToString(YukonState.serializer(), s)

    @Test fun pictures() {
        GameScreen("yuk", game, false).use { it.wait(60); it.shot("deal"); it.wait(2600); it.shot("start") }
        GameScreen("yuk", game, false, level = 12, save = json(later(Yukon.new(12), .45f))).use { it.wait(500); it.shot("mid"); it.drag(.30f, .62f, .55f, .50f, 200) { it.shot("drag") }; it.wait(600); it.tap(.37f, .95f); for (i in 1..4) { Thread.sleep(if (i == 1) 2500 else 250); it.wait(60); it.shot("hint$i") } }
        GameScreen("yuk", game, true, level = 3, save = json(later(Yukon.new(3), .7f))).use { it.wait(500); it.shot("late") }
        GameScreen("yuk", game, false, level = 3, save = json(later(Yukon.new(3), 1f))).use { it.wait(900); it.shot("win1"); it.wait(500); it.shot("win2") }
        GameScreen("yuk", game, false, 1280, 800, 1f, endless = true, save = json(later(Yukon.new(1, true, 77), .4f))).use { it.wait(700); it.shot("desk") }
        GameScreen("yuk", game, true, 2340, 1080, 2.75f, level = 5, save = json(later(Yukon.new(5), .5f))).use { it.wait(700); it.shot("side") }
        GameScreen("yuk", game, false, 720, 1280, 2.1f, endless = true, save = json(later(Yukon.new(1, true, 78), .3f))).use { it.wait(700); it.shot("small") }
        GameScreen("yuk", game, false, guide = true).use { g -> g.wait(1900); g.shot("guide1"); for (i in 2..4) { g.tap(.65f, .755f); g.wait(1900); g.shot("guide$i") } }
    }
}
