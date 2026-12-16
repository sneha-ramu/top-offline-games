package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

/**
 * Atlas Trivia: rounds of ten questions about the world. Six right answers move a level on.
 * [picked] is the answer chosen for the question at [at], or -1 while it waits.
 * [marks] holds, for every question answered so far, 1 when right and 0 when wrong.
 */
@Serializable
data class AtlasState(
    val level: Int = 1,
    val endless: Boolean = false,
    val topic: Int = -1,
    val items: List<Int> = emptyList(),
    val at: Int = 0,
    val picked: Int = -1,
    val cut: List<Int> = emptyList(),
    val marks: List<Int> = emptyList(),
    val score: Int = 0,
    val streak: Int = 0,
    val bestStreak: Int = 0,
    val count: Int = 0,
    val recent: List<Int> = emptyList(),
    val attempt: Int = 0,
    val seed: Int = 1,
    val reviewing: Boolean = false,
    val settled: Boolean = false,
)

/** One question. [topic] 0 geography, 1 nature, 2 science, 3 history. [spot] is a place on the globe (latitude, longitude) shown once answered. */
data class AtlasQuestion(val id: Int, val topic: Int, val tier: Int, val text: String, val choices: List<String>, val answer: Int, val fact: String, val spot: Pair<Float, Float>? = null)

object Atlas {
    const val RoundSize = 10
    const val Goal = 6
    val Topics = listOf("Geography", "Nature", "Science", "History")
    val Continents = listOf("Europe", "Asia", "Africa", "North America", "South America", "Oceania")

    private class Raw(val topic: Int, val tier: Int, val text: String, val choices: List<String>, val fact: String, val spot: Pair<Float, Float>? = null)
    private class Country(val name: String, val capital: String, val continent: Int, val tier: Int, val spot: Pair<Float, Float>)

    private val countries: List<Country> by lazy {
        AtlasCapitals.lines().filter { it.isNotBlank() }.map { l -> val f = l.split('|'); Country(f[0].trim(), f[1].trim(), Continents.indexOf(f[2].trim()), f[3].trim().toInt(), f[4].trim().toFloat() to f[5].trim().toFloat()) }
    }

    private val raws: List<Raw> by lazy {
        val out = ArrayList<Raw>()
        for (block in listOf(AtlasGeography, AtlasNature, AtlasScience, AtlasHistory)) for (l in block.lines()) {
            val f = l.split('|'); if (f.size != 5) continue
            out += Raw("GNSH".indexOf(f[0].trim()), f[1].trim().toInt(), f[2].trim(), f[3].split(';').map { it.trim() }, f[4].trim())
        }
        // Capitals both ways, and which continent a country is on. Wrong answers come from the same part of the world, so they are fair.
        for ((i, c) in countries.withIndex()) {
            val near = countries.filter { it !== c && (it.continent == c.continent || c.continent < 0) }.ifEmpty { countries.filter { it !== c } }
            val r = Random(i * 13 + 5)
            val caps = near.map { it.capital }.distinct().shuffled(r).take(3)
            val names = near.map { it.name }.distinct().shuffled(r).take(3)
            val place = c.spot
            out += Raw(0, c.tier, "What is the capital of ${c.name}?", listOf(c.capital) + caps, "${c.capital} is the capital of ${c.name}.", place)
            out += Raw(0, minOf(3, c.tier + 1), "${c.capital} is the capital of which country?", listOf(c.name) + names, "${c.capital} is the capital city of ${c.name}.", place)
            if (c.continent >= 0 && c.tier <= 2) {
                val others = Continents.indices.filter { it != c.continent }.shuffled(r).take(3).map { Continents[it] }
                out += Raw(0, c.tier, "On which continent is ${c.name}?", listOf(Continents[c.continent]) + others, "${c.name} is in ${Continents[c.continent]}.", place)
            }
        }
        val elements = AtlasElements.lines().filter { it.isNotBlank() }.map { it.split('|').map(String::trim) }
        for ((i, e) in elements.withIndex()) {
            val r = Random(i * 29 + 3); val others = elements.filter { it !== e }.shuffled(r)
            out += Raw(2, e[2].toInt(), "Which chemical element has the symbol ${e[1]}?", listOf(e[0]) + others.take(3).map { it[0] }, "${e[1]} is the symbol for ${e[0].lowercase()}.")
            out += Raw(2, minOf(3, e[2].toInt() + 1), "What is the chemical symbol for ${e[0].lowercase()}?", listOf(e[1]) + others.take(3).map { it[1] }, "The symbol for ${e[0].lowercase()} is ${e[1]}.")
        }
        out
    }

    val size get() = raws.size
    fun valid(id: Int) = id in raws.indices

    fun question(id: Int): AtlasQuestion {
        val r = raws[id.coerceIn(0, raws.lastIndex)]; val order = r.choices.indices.shuffled(Random(id * 31 + 11))
        return AtlasQuestion(id, r.topic, r.tier, r.text, order.map { r.choices[it] }, order.indexOf(0), r.fact, r.spot)
    }

    /** All questions of one tier and topic (-1 for every topic), in one fixed mixed order. */
    private val decks = HashMap<Int, List<Int>>()
    private fun deck(tier: Int, topic: Int): List<Int> = decks.getOrPut(tier * 10 + topic + 1) {
        raws.indices.filter { raws[it].tier == tier && (topic < 0 || raws[it].topic == topic) }.shuffled(Random(700 + tier * 10 + topic))
    }

    /** How many easy, medium and hard questions a round at [level] holds. Gentle at first, harder slowly. */
    fun mix(level: Int): IntArray = when {
        level <= 3 -> intArrayOf(8, 2, 0)
        level <= 8 -> intArrayOf(5, 4, 1)
        level <= 15 -> intArrayOf(3, 5, 2)
        level <= 25 -> intArrayOf(2, 5, 3)
        else -> intArrayOf(1, 4, 5)
    }
    fun band(level: Int) = when { level <= 3 -> "Easy"; level <= 15 -> "Medium"; else -> "Hard" }

    /** The ten questions of a level. Levels walk through each deck in turn, so questions do not come back until a deck is used up; a retry takes the next ones. */
    fun levelItems(level: Int, attempt: Int = 0): List<Int> {
        val out = ArrayList<Int>()
        for (tier in 1..3) {
            val n = mix(level)[tier - 1]; if (n == 0) continue
            val d = deck(tier, -1); val before = (1 until level).sumOf { mix(it)[tier - 1] } + attempt * n
            for (k in 0 until n) { var id = d[(before + k) % d.size]; var j = 0; while (id in out && j < d.size) { id = d[(before + k + ++j) % d.size] }; out += id }
        }
        // Easy ones first in the round, then the rest mixed, with topics spread out.
        val r = Random(level * 7 + attempt)
        return out.sortedBy { raws[it].tier * 10 + r.nextInt(10) }
    }

    fun new(level: Int, attempt: Int = 0) = AtlasState(level = level, items = levelItems(level, attempt), attempt = attempt, seed = levelSeed(level, 503 + attempt))

    /** Endless: questions keep coming, slowly harder, never one from the last two hundred. */
    fun endless(seed: Int, topic: Int = -1): AtlasState { val r = Random(seed); return AtlasState(endless = true, topic = topic, items = listOf(pick(r, 0, topic, emptyList())), seed = seed) }

    private fun pick(r: Random, count: Int, topic: Int, recent: List<Int>): Int {
        val roll = r.nextInt(100); val hard = minOf(60, count * 2); val mid = minOf(45, 20 + count)
        val tier = when { roll < hard / 2 -> 3; roll < hard / 2 + mid -> 2; else -> 1 }
        val d = deck(tier, topic).ifEmpty { deck(1, topic) }.ifEmpty { deck(tier, -1) }
        var id = d[r.nextInt(d.size)]; var k = 0; while (id in recent && k++ < 60) id = d[r.nextInt(d.size)]; return id
    }

    fun current(s: AtlasState) = question(s.items[s.at.coerceIn(0, s.items.lastIndex)])
    fun right(s: AtlasState) = s.marks.count { it == 1 }

    /** Points for a right answer: 100, plus a little for a run of right answers. */
    fun points(streak: Int) = 100 + minOf(streak, 5) * 20

    /** Chooses an answer. Any answer can be chosen; a second tap on the same question does nothing. */
    fun choose(s: AtlasState, choice: Int): AtlasState {
        if (s.picked >= 0 || s.settled || s.reviewing || choice in s.cut) return s
        val q = current(s); val ok = choice == q.answer
        val streak = if (ok) s.streak + 1 else 0
        return s.copy(picked = choice, marks = s.marks + (if (ok) 1 else 0), score = s.score + if (ok) points(s.streak) / (if (s.cut.isEmpty()) 1 else 2) else 0, streak = streak, bestStreak = maxOf(s.bestStreak, streak), count = s.count + 1)
    }

    /** The fifty-fifty hint: takes away two wrong answers. The question then earns half points. */
    fun cutTwo(s: AtlasState): AtlasState {
        if (s.picked >= 0 || s.cut.isNotEmpty() || s.settled) return s
        val q = current(s); val wrong = q.choices.indices.filter { it != q.answer }.shuffled(Random(q.id * 3 + s.count))
        return s.copy(cut = wrong.take(2))
    }

    /** True once the tenth answer of a level round is in. */
    fun roundDone(s: AtlasState) = !s.endless && s.picked >= 0 && s.at >= s.items.lastIndex

    fun next(s: AtlasState): AtlasState {
        if (s.picked < 0) return s
        if (!s.endless) return if (s.at >= s.items.lastIndex) s.copy(reviewing = true) else s.copy(at = s.at + 1, picked = -1, cut = emptyList())
        val recent = (s.recent + s.items[s.at]).takeLast(200); val r = Random(s.seed * 31 + s.count * 7919)
        return s.copy(items = listOf(pick(r, s.count, s.topic, recent)), at = 0, picked = -1, cut = emptyList(), recent = recent)
    }

    /** The questions of this round that were missed, with the right answer. */
    fun missed(s: AtlasState): List<AtlasQuestion> = s.marks.withIndex().filter { it.value == 0 }.mapNotNull { s.items.getOrNull(it.index) }.map(::question)

    fun won(s: AtlasState) = right(s) >= Goal
    fun stars(s: AtlasState) = when (right(s)) { 10 -> 3; in 8..9 -> 2; else -> 1 }
    fun praise(s: AtlasState) = when (right(s)) { 10 -> "A perfect round!"; in 8..9 -> "World traveller!"; else -> "Round passed!" }
}
