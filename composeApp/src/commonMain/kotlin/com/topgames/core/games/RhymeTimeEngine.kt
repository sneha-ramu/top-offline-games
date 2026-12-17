package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

// Rhyme Time: picture cards lie face up, each with its word. Tap two that rhyme and they pair off. Find every pair
// before the round clock runs out. In Endless new pairs keep arriving and each pair winds the clock back a little.

@Serializable
data class RhymeCard(val id: Int, val word: String, val group: Int, val gone: Boolean = false)

@Serializable
data class RhymeState(
    val cards: List<RhymeCard>,
    val cols: Int,
    val picked: Int = -1,
    val found: Int = 0,
    val goal: Int = 0,
    val left: Float,
    val full: Float,
    val level: Int = 1,
    val endless: Boolean = false,
    val misses: Int = 0,
    val hints: Int = 0,
    val score: Int = 0,
    val nextId: Int = 100,
    val combo: Int = 0,
    val settled: Boolean = false,
    val seed: Int = 1,
)

object RhymeTime {
    /** Rhyming families. Every word has its own picture. */
    val groups: List<List<String>> = listOf(
        listOf("cat", "hat", "bat"), listOf("dog", "frog", "log"), listOf("bee", "tree", "key"), listOf("sun", "bun"),
        listOf("star", "car", "jar"), listOf("moon", "spoon"), listOf("fish", "dish"), listOf("cake", "snake", "rake"),
        listOf("bear", "pear", "chair"), listOf("boat", "goat", "coat"), listOf("mouse", "house"), listOf("king", "ring", "swing"),
        listOf("sock", "clock", "rock"), listOf("bell", "shell"), listOf("box", "fox"), listOf("snail", "whale", "pail"),
        listOf("mug", "bug", "rug"), listOf("rain", "train", "chain"), listOf("bone", "cone", "phone"), listOf("hen", "pen", "ten"),
        listOf("rose", "hose"), listOf("pan", "fan", "van"),
    )
    val words get() = groups.flatten()

    fun pairsFor(level: Int) = when { level <= 2 -> 3; level <= 5 -> 4; level <= 10 -> 6; level <= 18 -> 8; else -> 10 }
    fun colsFor(cards: Int) = when { cards <= 6 -> 3; cards <= 12 -> 4; cards <= 16 -> 4; else -> 5 }
    /** Seconds for the whole round: generous at first, tighter as the levels climb, never below three seconds a pair. */
    fun timeFor(level: Int, pairs: Int) = pairs * (9f - level * .16f).coerceAtLeast(3.2f) + 12f

    private fun deal(r: Random, pairs: Int, avoid: Set<Int> = emptySet(), firstId: Int = 0): List<RhymeCard> {
        val gs = groups.indices.filter { it !in avoid }.shuffled(r).take(pairs)
        var id = firstId
        return gs.flatMap { g -> groups[g].shuffled(r).take(2).map { RhymeCard(id++, it, g) } }.shuffled(r)
    }
    fun new(level: Int, seed: Int): RhymeState {
        val r = Random(seed); val p = pairsFor(level); val cards = deal(r, p); val t = timeFor(level, p)
        return RhymeState(cards, colsFor(cards.size), goal = p, left = t, full = t, level = level, nextId = cards.size, seed = r.nextInt(1, Int.MAX_VALUE))
    }
    const val EndlessPairs = 6; const val EndlessStart = 45f
    fun endless(seed: Int): RhymeState {
        val r = Random(seed); val cards = deal(r, EndlessPairs)
        return RhymeState(cards, colsFor(cards.size), left = EndlessStart, full = EndlessStart, endless = true, nextId = cards.size, seed = r.nextInt(1, Int.MAX_VALUE))
    }

    fun card(s: RhymeState, id: Int) = s.cards.firstOrNull { it.id == id }
    fun live(s: RhymeState) = s.cards.filter { !it.gone }
    fun rhyme(a: RhymeCard, b: RhymeCard) = a.id != b.id && a.group == b.group
    fun partner(s: RhymeState, id: Int): RhymeCard? { val c = card(s, id) ?: return null; return live(s).firstOrNull { rhyme(it, c) } }
    fun won(s: RhymeState) = !s.endless && s.found >= s.goal
    fun timeUp(s: RhymeState) = s.left <= 0f && !won(s)
    fun over(s: RhymeState) = won(s) || timeUp(s)

    sealed class Tap { object None : Tap(); class Picked(val s: RhymeState) : Tap(); class Pair(val s: RhymeState, val a: RhymeCard, val b: RhymeCard, val points: Int) : Tap(); class Miss(val s: RhymeState, val a: RhymeCard, val b: RhymeCard) : Tap() }

    /** A tap on a card: picks it, puts it back, pairs it with the picked one, or misses. */
    fun tap(s: RhymeState, id: Int): Tap {
        if (over(s)) return Tap.None
        val c = card(s, id)?.takeIf { !it.gone } ?: return Tap.None
        if (s.picked < 0) return Tap.Picked(s.copy(picked = id))
        if (s.picked == id) return Tap.Picked(s.copy(picked = -1))
        val a = card(s, s.picked) ?: return Tap.Picked(s.copy(picked = id))
        if (!rhyme(a, c)) return Tap.Miss(s.copy(picked = -1, misses = s.misses + 1, combo = 0), a, c)
        val combo = s.combo + 1; val pts = 100 + (combo - 1).coerceAtMost(5) * 25
        var t = s.copy(cards = s.cards.map { if (it.id == a.id || it.id == c.id) it.copy(gone = true) else it }, picked = -1, found = s.found + 1, combo = combo, score = s.score + pts)
        if (s.endless) {
            val add = (6f - s.found * .12f).coerceAtLeast(2.5f)
            t = refill(t.copy(left = (t.left + add).coerceAtMost(EndlessStart + 10f), full = maxOf(t.full, (t.left + add).coerceAtMost(EndlessStart + 10f))))
        }
        return Tap.Pair(t, a, c, pts)
    }

    /** Endless: once two places are empty, a new rhyming pair drops into them. */
    fun refill(s: RhymeState): RhymeState {
        val holes = s.cards.indices.filter { s.cards[it].gone }; if (holes.size < 2) return s
        val r = Random(s.seed); val onBoard = live(s).map { it.group }.toSet()
        val g = groups.indices.filter { it !in onBoard }.let { it[r.nextInt(it.size)] }
        val ws = groups[g].shuffled(r).take(2); val places = holes.shuffled(r).take(2)
        val cards = s.cards.toMutableList(); cards[places[0]] = RhymeCard(s.nextId, ws[0], g); cards[places[1]] = RhymeCard(s.nextId + 1, ws[1], g)
        return s.copy(cards = cards, nextId = s.nextId + 2, seed = r.nextInt(1, Int.MAX_VALUE))
    }

    fun tick(s: RhymeState, dt: Float) = if (over(s)) s else s.copy(left = (s.left - dt).coerceAtLeast(0f))

    /** A hint: the picked card's partner, or else one pair. Uses one hint. */
    fun hintPair(s: RhymeState): Pair<Int, Int>? {
        if (over(s)) return null
        val a = card(s, s.picked)?.takeIf { !it.gone } ?: live(s).firstOrNull() ?: return null
        val b = partner(s, a.id) ?: return null
        return a.id to b.id
    }
    fun hint(s: RhymeState) = if (hintPair(s) == null) s else s.copy(hints = s.hints + 1)

    fun stars(s: RhymeState) = when { s.hints == 0 && s.misses <= 1 && s.left >= s.full * .3f -> 3; s.hints <= 1 && s.misses <= 4 -> 2; else -> 1 }
    fun finalScore(s: RhymeState) = (s.score + (s.left * 10).toInt() - s.hints * 40).coerceAtLeast(20)
    fun praise(s: RhymeState) = when (stars(s)) { 3 -> "Rhyme star!"; 2 -> "Super rhymes!"; else -> "All paired!" }
}
