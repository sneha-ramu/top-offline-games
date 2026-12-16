package com.topgames

import com.topgames.core.games.*
import java.io.File
import java.util.stream.IntStream
import kotlin.random.Random
import kotlin.test.*

/**
 * Makes the lists of deals that can be won, easiest first (KlondikeDeals.kt and others). Runs only with DEALS=<folder>; the normal tests check samples of the result.
 * How easy a deal is, is measured by letting a simple player without any foresight try it many times.
 */
class CardDealsMaker {
    private fun write(file: String, text: String) { val dir = System.getenv("DEALS") ?: return; File(dir, file).writeText(text) }
    private fun <T> many(n: Int, work: (Int) -> T?): List<T> = IntStream.rangeClosed(1, n).parallel().mapToObj { java.util.Optional.ofNullable(work(it)) }.toList().mapNotNull { it.orElse(null) }
    /** Numbers as a Kotlin text of base 36 with spaces, in lines. */
    private fun table(name: String, seeds: List<Int>) = "    val $name = read(\n" + seeds.joinToString(" ") { it.toString(36) }.chunked(180).joinToString(" +\n") { "        \"$it\"" } + "\n    )\n"

    companion object {
        /** Takes any card that fits, uses a wild card when the pack is empty. */
        fun hasty(start: TripeaksState, r: Random): Boolean {
            var s = start
            while (!Tripeaks.won(s)) { val fit = (0..27).filter { Tripeaks.allowed(s, it) }; s = Tripeaks.play(s, if (fit.isNotEmpty()) fit[r.nextInt(fit.size)] else if (s.stock.isNotEmpty()) Tripeaks.TURN else if (s.wilds > 0) Tripeaks.WILD else return false).copy(past = emptyList()) }
            return true
        }
        fun hasty(start: SpiderState, r: Random): Boolean {
            var s = start; val seen = HashSet<Int>()
            repeat(600) {
                while (Spider.ready(s) >= 0) s = Spider.collect(s)
                if (Spider.won(s)) return true
                var m = SpiderHints.guess(s) ?: return false
                if (r.nextInt(9) == 0) { val a = r.nextInt(10); val n = Spider.run(s, a); val b = r.nextInt(10); if (n > 0 && Spider.allowed(s, SpiderMove(a, n, b))) m = SpiderMove(a, n, b) }
                if (!seen.add(s.columns.hashCode())) m = if (Spider.allowed(s, Spider.Deal)) Spider.Deal else return false
                s = Spider.play(s, m).copy(past = emptyList())
            }
            return false
        }

        /** A person in a hurry: sensible moves, now and then a worse one, never looks ahead. */
        fun hasty(start: KlondikeState, r: Random): Boolean {
            var s = start; var idle = 0; var last: KlondikeMove? = null
            repeat(400) {
                if (Klondike.won(s) || Klondike.finishing(s) != null && s.hidden.all { it == 0 }) return true
                var m = KlondikeHints.guess(s) ?: return false
                if (m != Klondike.turn && (r.nextInt(8) == 0 || m.to == last?.from && m.from == last?.to)) m = Klondike.turn
                if (!Klondike.allowed(s, m)) return false
                idle = if (m == Klondike.turn) idle + 1 else 0; if (idle > 3 * (s.stock.size + s.waste.size) / s.draw + 6) return false
                last = m; s = Klondike.play(s, m).copy(past = emptyList())
            }
            return false
        }
    }

    @Test fun tripeaks() {
        if (System.getenv("DEALS") == null) return
        val ok = many(1100) { seed -> val s = Tripeaks.from(Cards.shuffled(Cards.deck(), seed.toLong())); if (TripeaksSolver(600_000).solve(s)) seed to (1..60).count { hasty(s, Random(seed * 100 + it)) } else null }
        println("# tripeaks: ${ok.size} of 1100 without a wild card, hasty wins ${ok.groupingBy { it.second / 6 }.eachCount().toSortedMap()}")
        write("TripeaksDeals.kt", "package com.topgames.core.games\n\n/**\n * Three peaks deals (seeds for [Cards.shuffled]) that can be cleared without any wild card, easiest first. Made by CardDealsMaker in the tests.\n */\nobject TripeaksDeals {\n    private fun read(t: String) = t.split(\" \").map { it.toInt(36) }.toIntArray()\n" + table("all", ok.sortedByDescending { it.second }.map { it.first }) + "}\n")
    }

    @Test fun freecell() {
        if (System.getenv("DEALS") == null) return
        val ok = many(1200) { seed -> val s = Freecell.from(Cards.shuffled(Cards.deck(), seed.toLong())); val k = FreecellSolver(60_000); if (k.solve(s)) Triple(seed, k.tried, k.moves.size) else null }
        println("# freecell: ${ok.size} of 1200, tried ${ok.map { it.second }.sorted().let { l -> listOf(0, l.size / 4, l.size / 2, l.size * 3 / 4, l.lastIndex).map { l[it] } }}, moves ${ok.map { it.third }.average()}")
        write("FreecellDeals.kt", "package com.topgames.core.games\n\n/**\n * FreeCell deals (seeds for [Cards.shuffled]) that a solver has won, easiest first. Made by CardDealsMaker in the tests.\n */\nobject FreecellDeals {\n    private fun read(t: String) = t.split(\" \").map { it.toInt(36) }.toIntArray()\n" + table("all", ok.sortedBy { it.second * (it.third + 40) }.map { it.first }) + "}\n")
    }

    @Test fun spider() {
        if (System.getenv("DEALS") == null) return
        val out = listOf(1 to 420, 2 to 700).map { (suits, n) ->
            val ok = many(n) { seed ->
                val s = Spider.from(Spider.pack(seed.toLong(), suits), suits = suits); val k = SpiderSolver(2500, 30)
                if (!k.solve(s)) null else Triple(seed, (1..20).count { hasty(Spider.twisted(s, it * 31 + seed), Random(seed * 100 + it)) }, k.moves.size)
            }
            println("# suits $suits: ${ok.size} of $n, wins ${ok.groupingBy { it.second }.eachCount().toSortedMap()}")
            ok.sortedWith(compareBy({ -it.second }, { it.third })).map { it.first }
        }
        // Four suits are too hard to solve by looking. But in a won game with two suits, its eight runs can be given four suits; if every step is still allowed,
        // the new deal can be won the same way. The way is kept with the deal, so hints always know it.
        val four = many(3000) { seed ->
            val s = Spider.from(Spider.pack(seed.toLong(), 2), suits = 2); val k = SpiderSolver(2500, 30); if (!k.solve(s)) return@many null
            fun through(p: SpiderState): SpiderState? { var n = p; for (m in k.moves) { while (Spider.ready(n) >= 0) n = Spider.collect(n); if (!Spider.allowed(n, m)) return null; n = Spider.step(n, m) }; while (Spider.ready(n) >= 0) n = Spider.collect(n); return n }
            val end = through(s)!!; val pairs = (0..3).flatMap { a -> (a + 1..3).map { a to it } }; val black = end.done.filter { it[0].suit == 0 }; val red = end.done.filter { it[0].suit == 1 }
            for (x in pairs) for (y in pairs) {
                val now = HashMap<Card, Card>(); for ((runs, pair, base) in listOf(Triple(black, x, 0), Triple(red, y, 1))) { val used = IntArray(2); runs.forEachIndexed { i, run -> val other = if (i == pair.first || i == pair.second) 1 else 0; val pack = used[other]++; run.forEach { now[it] = Cards.of(it.rank, base + other * 2, pack) } } }
                val all = (s.columns.flatten() + s.stock).map { now[it]!! }; val p = Spider.from(all, suits = 4); if (through(p)?.let { Spider.won(it) } == true) return@many all to k.moves
            }
            null
        }.sortedBy { it.second.size }
        println("# suits 4: ${four.size}, moves ${four.map { it.second.size }}")
        fun two(n: Int) = n.toString(36).padStart(2, '0')
        val rows = four.take(90).map { (cards, moves) -> cards.joinToString("") { "${(if (it.id % 52 < 26) 'A' else 'a') + it.id % 26}" } + " " + moves.joinToString("") { m -> if (m == Spider.Deal) "zz" else two((m.from * 10 + m.to) * 12 + m.count - 1) } }
        write("SpiderDeals.kt", "package com.topgames.core.games\n\n/**\n * Spider deals that have been won, easiest first. One and two suits: seeds for [Spider.pack]. Four suits: the 104 cards, then every move. Made by CardDealsMaker in the tests.\n */\nobject SpiderDeals {\n    private fun read(t: String) = t.split(\" \").map { it.toInt(36) }.toIntArray()\n" + table("one", out[0]) + table("two", out[1]) + "    val four = listOf(\n" + rows.joinToString(",\n") { "        \"$it\"" } + "\n    )\n}\n")
    }

    @Test fun klondike() {
        if (System.getenv("DEALS") == null) return
        val out = listOf(1 to 900, 3 to 1100).map { (draw, n) ->
            val ok = many(n) { seed ->
                val s = Klondike.from(Cards.shuffled(Cards.deck(), seed.toLong()), draw = draw); val k = KlondikeSolver(draw, 30_000)
                if (k.solve(s) != KlondikeSolver.Answer.WON) null else Triple(seed, (1..24).count { hasty(s, Random(seed * 100 + it)) }, k.solution.size)
            }
            println("# draw $draw: ${ok.size} of $n, wins ${ok.groupingBy { it.second }.eachCount().toSortedMap()}")
            ok.sortedWith(compareBy({ -it.second }, { it.third })).map { it.first }
        }
        write("KlondikeDeals.kt", "package com.topgames.core.games\n\n/**\n * Klondike deals (seeds for [Cards.shuffled]) that a solver has won, easiest first. Made by CardDealsMaker in the tests.\n */\nobject KlondikeDeals {\n    private fun read(t: String) = t.split(\" \").map { it.toInt(36) }.toIntArray()\n" + table("one", out[0]) + table("three", out[1]) + "}\n")
    }
}
