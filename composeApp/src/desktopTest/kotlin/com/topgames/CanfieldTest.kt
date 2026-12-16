package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import java.io.File
import java.util.stream.IntStream
import kotlin.random.Random
import kotlin.test.*

class CanfieldTest {
    companion object {
        fun hasty(start: CanfieldState, r: Random): Boolean {
            var s = start; var idle = 0; var last: CanfieldMove? = null
            repeat(900) {
                if (Canfield.won(s) || Canfield.canFinish(s)) return true
                var m = CanfieldHints.guess(s, last?.let { CanfieldMove(it.to, it.count, it.from) })
                if (r.nextInt(7) == 0) m = Canfield.Turn
                idle = if (m == Canfield.Turn) idle + 1 else 0; if (idle > (s.stock.size + s.waste.size) / 3 + 3) return false
                last = m; s = Canfield.step(s, m)
            }
            return false
        }
        fun way(s: CanfieldState, budget: Int = 400_000): List<CanfieldMove> { val k = CanfieldSolver(budget); assertTrue(k.solve(s), "level ${s.level} deal ${s.deal} cannot be won"); return k.moves }
        fun later(s0: CanfieldState, part: Float): CanfieldState { val w = way(s0); var s = s0; for (m in w.take((w.size * part).toInt())) s = Canfield.play(s, m); return s }
    }

    @Test fun rules() {
        val d = Canfield.from(Cards.deck()); assertEquals(13, d.reserve.size); assertEquals(34, d.stock.size); assertEquals(1, d.home); assertEquals(List(4) { 1 }, d.columns.map { it.size })
        assertEquals(52, (d.reserve + d.stock + d.columns.flatten()).toSet().size + 1)
        val base = 7
        val s = CanfieldState(1, base = base, homes = listOf(1, 0, 0, 2), columns = listOf(Cards.list("8H"), Cards.list("AS KD"), Cards.list("2C"), Cards.list("QS")), reserve = Cards.list("4C 9S"), stock = Cards.list("3D 5H TC JH KC"), waste = Cards.list("8S"))
        assertEquals(Cards.of("7S"), Canfield.homeTop(s, 0)); assertEquals(Cards.of("8D"), Canfield.homeTop(s, 3))
        assertTrue(Canfield.allowed(s, CanfieldMove(Canfield.WASTE, 1, Canfield.HOME + 0)), "eight on seven of spades")
        assertFalse(Canfield.allowed(s, CanfieldMove(Canfield.COLUMN + 1, 1, Canfield.HOME + 3)), "a king is not next on the diamonds")
        assertFalse(Canfield.allowed(s, CanfieldMove(Canfield.COLUMN + 1, 1, Canfield.COLUMN + 3)), "a king does not go on a queen")
        assertFalse(Canfield.allowed(s, CanfieldMove(Canfield.RESERVE, 1, Canfield.COLUMN + 0)), "a nine goes on a ten, not an eight")
        assertFalse(Canfield.allowed(s, CanfieldMove(Canfield.COLUMN + 0, 1, Canfield.COLUMN + 3)))
        assertFalse(Canfield.allowed(s.copy(columns = s.columns.toMutableList().also { it[3] = Cards.list("AD") }), CanfieldMove(Canfield.COLUMN + 1, 1, Canfield.COLUMN + 3)), "red on red")
        assertTrue(Canfield.allowed(s.copy(columns = s.columns.toMutableList().also { it[3] = Cards.list("AC") }), CanfieldMove(Canfield.COLUMN + 1, 1, Canfield.COLUMN + 3)), "king on ace round the corner")
        assertFalse(Canfield.allowed(s, CanfieldMove(Canfield.COLUMN + 1, 2, Canfield.COLUMN + 2)), "ace on two of clubs is black on black")
        assertFalse(Canfield.allowed(s, CanfieldMove(Canfield.COLUMN + 0, 1, Canfield.HOME + 1)), "hearts start at seven, not eight")
        // A pile that empties fills from the reserve.
        val s2 = s.copy(homes = listOf(1, 1, 0, 2)); val u = Canfield.play(s2, CanfieldMove(Canfield.COLUMN + 0, 1, Canfield.HOME + 1))
        assertEquals(Cards.list("9S"), u.columns[0], "the reserve's top card fills the space"); assertEquals(1, u.reserve.size)
        // Three at a time, and round again.
        var v = Canfield.play(s, Canfield.Turn); assertEquals(Cards.list("8S KC JH TC"), v.waste); assertEquals(Cards.list("3D 5H"), v.stock)
        v = Canfield.play(v, Canfield.Turn); assertEquals(Cards.list("8S KC JH TC 5H 3D"), v.waste); v = Canfield.play(v, Canfield.Turn); assertTrue(v.waste.isEmpty()); assertEquals(1, v.passes)
        v = Canfield.play(v, Canfield.Turn); assertEquals(Cards.list("8S KC JH"), v.waste)
        assertEquals(s.copy(moves = 8, undos = 4), (1..4).fold(v) { x, _ -> Canfield.undo(x) })
        assertEquals(v, GameSaveJson.decodeFromString(CanfieldState.serializer(), GameSaveJson.encodeToString(CanfieldState.serializer(), v)))
    }

    @Test fun everyDealCanBeWon() {
        val deals = (1..50).map { Canfield.new(it) } + listOf(75, 120, 333, 1000).map { Canfield.new(it) } + (1..20).map { Canfield.new(1, true, it * 977) }
        deals.parallelStream().forEach { s -> var now = s; for (m in way(s)) { assertTrue(Canfield.allowed(now, m), "$m"); now = Canfield.play(now, m) }; assertTrue(Canfield.won(now)) }
        assertEquals(50, (1..50).map { Canfield.new(it).reserve }.toSet().size)
    }

    @Test fun levelsStartEasy() {
        for (level in listOf(1, 2, 3, 5, 8, 12, 20, 30, 45, 60, 90)) { val n = (1..40).count { hasty(Canfield.new(level), Random(it)) }; println("# canfield level $level: a hasty player wins $n of 40") }
    }

    @Test fun hintsLeadToTheEnd() {
        for (deal in 1..10) {
            var s = Canfield.new(1, true, deal * 31); var asked = 0; var line = emptyList<CanfieldMove>()
            repeat(20) { s = Canfield.play(s, CanfieldHints.guess(s)) }
            while (!Canfield.won(s) && asked++ < 600) {
                if (line.isNotEmpty()) { s = Canfield.play(s, line.first()); line = line.drop(1); continue }
                val t = System.nanoTime(); val h = CanfieldHints.help(s); val ms = (System.nanoTime() - t) / 1_000_000; if (ms > 700) println("# hint took $ms ms")
                if (h.move != null) { s = Canfield.play(s, h.move!!); line = h.line.drop(1) } else { assertTrue(h.back > 0, "deal $deal"); repeat(h.back) { s = Canfield.undo(s) } }
            }
            assertTrue(Canfield.won(s), "deal $deal")
        }
    }

    /** Makes CanfieldDeals.kt: seeds the solver has won, easiest first. Runs only with DEALS=<folder>. */
    @Test fun makeDeals() {
        val dir = System.getenv("DEALS") ?: return
        val found = IntStream.rangeClosed(1, 1200).parallel().mapToObj { seed ->
            val s = Canfield.from(Cards.shuffled(Cards.deck(), seed.toLong())); val k = CanfieldSolver(120_000)
            if (!k.solve(s)) null else Triple(seed, (1..30).count { hasty(s, Random(seed * 100L + it)) }, k.moves.size)
        }.toList().filterNotNull()
        println("# canfield: ${found.size} of 1200 won; hasty wins ${found.groupingBy { it.second / 5 }.eachCount().toSortedMap()}")
        val seeds = found.sortedWith(compareBy({ -it.second }, { it.third })).map { it.first }
        val table = "    val all = read(\n" + seeds.joinToString(" ") { it.toString(36) }.chunked(180).joinToString(" +\n") { "        \"$it\"" } + "\n    )\n"
        File(dir, "CanfieldDeals.kt").writeText("package com.topgames.core.games\n\n/**\n * Canfield deals (seeds for [Cards.shuffled]) that a solver has won, easiest first. Made by CanfieldTest.makeDeals.\n */\nobject CanfieldDeals {\n    private fun read(t: String) = t.split(\" \").map { it.toInt(36) }.toIntArray()\n$table}\n")
    }

    private val game get() = (GameCatalog500.byId("canfield_solitaire") ?: GameCatalog500.byId("klondike_solitaire")!!).copy(id = "canfield_solitaire", title = "Canfield", subtitle = "Empty the reserve, three at a time")
    private fun json(s: CanfieldState) = GameSaveJson.encodeToString(CanfieldState.serializer(), s)

    @Test fun pictures() {
        GameScreen("can", game, false).use { it.wait(60); it.shot("deal"); it.wait(2600); it.shot("start") }
        GameScreen("can", game, false, level = 12, save = json(later(Canfield.new(12), .4f))).use { it.wait(500); it.shot("mid"); it.tap(.37f, .95f); for (i in 1..4) { Thread.sleep(if (i == 1) 2500 else 250); it.wait(60); it.shot("hint$i") } }
        GameScreen("can", game, true, level = 3, save = json(later(Canfield.new(3), .7f))).use { it.wait(500); it.shot("late") }
        GameScreen("can", game, false, level = 3, save = json(later(Canfield.new(3), 1f))).use { it.wait(900); it.shot("win1"); it.wait(500); it.shot("win2") }
        GameScreen("can", game, false, 1280, 800, 1f, endless = true, save = json(later(Canfield.new(1, true, 77), .4f))).use { it.wait(700); it.shot("desk") }
        GameScreen("can", game, true, 2340, 1080, 2.75f, level = 5, save = json(later(Canfield.new(5), .5f))).use { it.wait(700); it.shot("side") }
        GameScreen("can", game, false, 720, 1280, 2.1f, endless = true, save = json(later(Canfield.new(1, true, 78), .3f))).use { it.wait(700); it.shot("small") }
        GameScreen("can", game, false, guide = true).use { g -> g.wait(1900); g.shot("guide1"); for (i in 2..4) { g.tap(.65f, .755f); g.wait(1900); g.shot("guide$i") } }
    }
}
