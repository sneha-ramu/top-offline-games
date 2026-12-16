package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import java.io.File
import java.util.stream.IntStream
import kotlin.random.Random
import kotlin.test.*

class PyramidTest {
    companion object {
        /** Takes any pair or king it sees, else turns the pack, like somebody in a hurry. */
        fun hasty(start: PyramidState, r: Random): Boolean {
            var s = start
            while (!Pyramid.won(s)) { val m = Pyramid.moves(s); s = Pyramid.play(s, if (m.isNotEmpty()) m[r.nextInt(m.size)] else if (Pyramid.canTurn(s)) Pyramid.Turn else return false).copy(past = emptyList()) }
            return true
        }
        fun way(s: PyramidState): List<PyramidMove> { val k = PyramidSolver(3_000_000); assertTrue(k.solve(s), "level ${s.level} deal ${s.deal} rounds ${s.rounds} cannot be won"); return k.moves }
        fun solved(s: PyramidState, part: Float): PyramidState { val w = way(s); var n = s; for (m in w.take((w.size * part).toInt())) n = Pyramid.play(n, m); return n }
    }

    @Test fun rules() {
        val s = Pyramid.from(Cards.deck())
        assertEquals((21..27).toList(), (0..27).filter { Pyramid.free(s, it) }, "only the bottom row lies free")
        assertEquals(0b11 shl 1, Pyramid.Over[0], "the top card lies under the two of the second row")
        assertEquals(listOf(1, 2), listOf(Pyramid.Row[1], Pyramid.Row[3])); assertEquals(listOf(0, 1, 2), listOf(Pyramid.Col[3], Pyramid.Col[4], Pyramid.Col[5]))
        // Two free cards that make 13 go together; a king goes alone; other pairs do not.
        val t = PyramidState(1, pyramid = Cards.list("KS 2H 3H 4H 5H 6H 7H 8H 9H TH JH QH KH AS 2S 3S 4S 5S 6S 7S 8S 7C 8C 5C 9C 2D QC AH"), talon = Cards.list("JD QD KD AD"), passes = 1, rounds = 2)
        assertTrue(Pyramid.allowed(t, PyramidMove(22, 23)), "8 and 5"); assertFalse(Pyramid.allowed(t, PyramidMove(21, 22)), "7 and 8")
        assertTrue(Pyramid.allowed(t, PyramidMove(26, 27)), "queen and ace"); assertFalse(Pyramid.allowed(t, PyramidMove(20, 27)), "covered card")
        var u = Pyramid.play(t, Pyramid.Turn); assertEquals("JD", u.waste.last().toString()); assertTrue(Pyramid.allowed(u, PyramidMove(Pyramid.WASTE, 25)), "jack from the pack with the two")
        u = Pyramid.play(u, PyramidMove(Pyramid.WASTE, 25)); assertEquals(0, u.at); assertEquals(3, u.talon.size); assertEquals(Cards.list("JD 2D"), u.out)
        u = Pyramid.play(Pyramid.play(u, Pyramid.Turn), Pyramid.Turn); assertTrue(Pyramid.allowed(u, PyramidMove(Pyramid.WASTE)), "a king from the pack")
        u = Pyramid.play(u, Pyramid.Turn); assertTrue(Pyramid.canTurn(u)); u = Pyramid.play(u, Pyramid.Turn); assertEquals(0, u.at); assertEquals(0, u.passes); assertFalse(Pyramid.canTurn(Pyramid.play(Pyramid.play(Pyramid.play(u, Pyramid.Turn), Pyramid.Turn), Pyramid.Turn)))
        // Undo gives everything back, also after a whole game, and the state saves.
        val d = Pyramid.new(1); var n = d; for (m in way(d)) { val b = n; n = Pyramid.play(n, m); assertEquals(b.copy(undos = b.undos + 1), Pyramid.undo(n)) }
        assertTrue(Pyramid.won(n)); assertEquals(52, (n.out + n.talon).toSet().size); assertTrue(n.score > 500)
        assertEquals(n, GameSaveJson.decodeFromString(PyramidState.serializer(), GameSaveJson.encodeToString(PyramidState.serializer(), n)))
        assertEquals(d.talon, Pyramid.restart(n).talon)
    }

    @Test fun everyDealCanBeWon() {
        val deals = (1..90).map { Pyramid.new(it) } + listOf(120, 333, 1000, 4321).map { Pyramid.new(it) } + (1..30).map { Pyramid.new(1, true, it * 613) }
        deals.parallelStream().forEach { s -> var n = s; for (m in way(s)) { assertTrue(Pyramid.allowed(n, m), "level ${s.level}: $m"); n = Pyramid.play(n, m) }; assertTrue(Pyramid.won(n)) }
        assertEquals(90, (1..90).map { Pyramid.new(it).pyramid }.toSet().size, "every level looks new")
    }

    @Test fun levelsStartEasy() {
        for (level in listOf(1, 2, 3, 5, 8, 12, 13, 20, 30, 33, 45, 60, 90)) { val s = Pyramid.new(level); val n = (1..60).count { hasty(s, Random(it)) }; println("level $level, ${s.rounds} passes: a hasty player wins $n of 60"); if (level < 4) assertTrue(n >= 20, "level $level") }
    }

    @Test fun hintsLeadToTheEnd() {
        for (deal in 1..16) {
            var s = Pyramid.new(1, true, deal * 31); val r = Random(deal); var asked = 0
            repeat(12) { val m = Pyramid.moves(s); if (m.isNotEmpty() && r.nextInt(3) > 0) s = Pyramid.play(s, m[r.nextInt(m.size)]) else if (Pyramid.canTurn(s)) s = Pyramid.play(s, Pyramid.Turn) }
            var line = emptyList<PyramidMove>()
            while (!Pyramid.won(s) && asked++ < 200) {
                if (line.isEmpty()) { val h = PyramidHints.help(s); if (h.line.isEmpty()) { assertTrue(h.back > 0, "deal $deal"); repeat(h.back) { s = Pyramid.undo(s) }; continue }; line = h.line }
                assertTrue(Pyramid.allowed(s, line.first())); s = Pyramid.play(s, line.first()); line = line.drop(1)
            }
            assertTrue(Pyramid.won(s), "deal $deal after $asked hints")
        }
    }

    /** Makes PyramidDeals.kt: seeds that can be cleared with one, two or three passes, easiest first. Runs only with DEALS=<folder>. */
    @Test fun makeDeals() {
        val dir = System.getenv("DEALS") ?: return
        val found = IntStream.rangeClosed(1, 1600).parallel().mapToObj { seed ->
            val pack = Cards.shuffled(Cards.deck(), seed.toLong())
            val need = (1..3).firstOrNull { k -> val p = Pyramid.from(pack, rounds = k); val sv = PyramidSolver(150_000); sv.solve(p) }
            if (need == null) null else Triple(seed, need, (1..40).count { hasty(Pyramid.from(pack, rounds = 3), Random(seed * 100L + it)) } * 100 + (1..40).count { hasty(Pyramid.from(pack, rounds = need), Random(seed * 77L + it)) })
        }.toList().filterNotNull()
        println("# pyramid: ${found.size} of 1600 can be won (of 1600); by passes ${found.groupingBy { it.second }.eachCount().toSortedMap()}")
        fun list(k: Int) = found.filter { it.second <= k }.sortedByDescending { if (k == 3) it.third / 100 else it.third % 100 }.map { it.first }
        fun table(name: String, seeds: List<Int>) = "    val $name = read(\n" + seeds.joinToString(" ") { it.toString(36) }.chunked(180).joinToString(" +\n") { "        \"$it\"" } + "\n    )\n"
        File(dir, "PyramidDeals.kt").writeText("package com.topgames.core.games\n\n/**\n * Pyramid deals (seeds for [Cards.shuffled]) that a solver has cleared, easiest first: with three, two and one pass through the pack. Made by PyramidTest.makeDeals.\n */\nobject PyramidDeals {\n    private fun read(t: String) = t.split(\" \").map { it.toInt(36) }.toIntArray()\n" + table("three", list(3)) + table("two", list(2)) + table("one", list(1)) + "}\n")
    }

    private val game get() = (GameCatalog500.byId("golden_pyramid_stack") ?: GameCatalog500.byId("tripeaks_solitaire")!!).copy(id = "golden_pyramid_stack", title = "Pyramid", subtitle = "Pair the cards that make 13")
    private fun json(s: PyramidState) = GameSaveJson.encodeToString(PyramidState.serializer(), s)

    @Test fun pictures() {
        GameScreen("pyr", game, false).use { it.wait(400); it.shot("deal"); it.wait(2600); it.shot("start"); it.tap(.5f, .50f); it.wait(300); it.shot("picked") }
        GameScreen("pyr", game, false, level = 5, save = json(solved(Pyramid.new(5), .45f))).use { it.wait(800); it.shot("mid"); it.tap(.37f, .95f); for (i in 1..4) { Thread.sleep(250); it.wait(60); it.shot("hint$i") } }
        GameScreen("pyr", game, true, level = 8, save = json(solved(Pyramid.new(8), .75f))).use { it.wait(800); it.shot("late") }
        var e = Pyramid.new(4); for (lv in 4..60) { e = Pyramid.new(lv); var n = 0; while (!Pyramid.stuck(e) && !Pyramid.won(e) && n++ < 2000) e = Pyramid.play(e, Pyramid.moves(e).lastOrNull() ?: Pyramid.Turn); if (Pyramid.stuck(e)) break }; GameScreen("pyr", game, false, level = e.level, save = json(e)).use { it.wait(2200); it.shot("stuck") }
        GameScreen("pyr", game, true, level = 3, save = json(solved(Pyramid.new(3), .999f))).use { it.wait(900); it.shot("nearwin") }
        GameScreen("pyr", game, false, level = 3, save = json(solved(Pyramid.new(3), 1f))).use { it.wait(700); it.shot("win1"); it.wait(900); it.shot("win2") }
        GameScreen("pyr", game, false, 1280, 800, 1f, endless = true, save = json(solved(Pyramid.new(1, true, 5), .4f))).use { it.wait(800); it.shot("desk") }
        GameScreen("pyr", game, true, 2340, 1080, 2.75f, level = 5, save = json(solved(Pyramid.new(5), .4f))).use { it.wait(800); it.shot("side") }
        GameScreen("pyr", game, false, 720, 1280, 2.1f, endless = true, save = json(solved(Pyramid.new(1, true, 9), .3f))).use { it.wait(800); it.shot("small") }
        GameScreen("pyr", game, false, guide = true).use { g -> g.wait(1500); g.shot("guide1"); for (i in 2..4) { g.tap(.65f, .755f); g.wait(1500); g.shot("guide$i") } }
    }
}
