package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

// Word Chain: every word starts with the last letter of the word before it, and no word comes twice. Each turn has
// its own clock; whoever runs out of time (or gives up) breaks the chain. Levels are against the computer, who knows
// more words as the levels go on; Endless is alone against one clock that every word winds back up; two people can
// also play on one phone.

@Serializable
data class ChainLink(val word: String, val who: Int)

@Serializable
data class WordChainState(
    val links: List<ChainLink>,
    /** 0 = you (or Player 1), 1 = the computer (or Player 2). */
    val turn: Int = 0,
    /** Seconds left on the clock of the one whose turn it is, and what it started at. */
    val left: Float,
    val full: Float,
    val draft: String = "",
    val level: Int = 1,
    /** 0 levels, 1 endless, 2 two players. */
    val mode: Int = 0,
    val hints: Int = 0,
    /** Who broke the chain, or -1 while it goes on. */
    val loser: Int = -1,
    val gaveUp: Boolean = false,
    val score: Int = 0,
    val tally: Tally = Tally(),
    val starter: Int = 0,
    val settled: Boolean = false,
    val seed: Int = 1,
)

object WordChain {
    const val LEVELS = 0; const val ENDLESS = 1; const val FRIENDS = 2
    const val Longest = 12

    /** Words the computer and the hints know: everyday ones, three letters or more. */
    fun known(): List<String> = WordCommon.all().filter { it.length in 3..Longest }
    private var byStartCache: Pair<List<String>, Map<Char, List<String>>>? = null
    fun byStart(): Map<Char, List<String>> { val k = known(); byStartCache?.let { if (it.first === k) return it.second }; return k.groupBy { it.first() }.also { byStartCache = k to it } }

    fun need(s: WordChainState): Char = s.links.last().word.last()
    fun used(s: WordChainState, w: String) = s.links.any { it.word == w }
    fun over(s: WordChainState) = s.loser >= 0
    fun youWon(s: WordChainState) = s.mode == LEVELS && s.loser == 1

    /** The clock for one turn: long at first, a little shorter each level and as the chain grows. */
    fun turnFor(level: Int, links: Int) = ((24f - level * .55f).coerceAtLeast(10.5f) - links * .4f).coerceAtLeast((9f - level * .04f).coerceAtLeast(7.5f))
    fun friendsTurn(links: Int) = (20f - links * .3f).coerceAtLeast(9f)
    const val EndlessStart = 30f

    private fun opener(r: Random): String {
        val pool = known().filter { it.length in 4..5 && it.last() in "aeilnorst" && it.first() in "abcdfghlmprstw" }
        return pool[r.nextInt(pool.size)]
    }
    fun new(level: Int, seed: Int): WordChainState {
        val r = Random(seed); val f = turnFor(level, 1)
        return WordChainState(listOf(ChainLink(opener(r), -1)), 0, f, f, level = level, seed = r.nextInt(1, Int.MAX_VALUE))
    }
    fun endless(seed: Int): WordChainState { val r = Random(seed); return WordChainState(listOf(ChainLink(opener(r), -1)), 0, EndlessStart, EndlessStart, mode = ENDLESS, seed = r.nextInt(1, Int.MAX_VALUE)) }
    fun friends(starter: Int, tally: Tally, seed: Int): WordChainState { val r = Random(seed); val f = friendsTurn(1)
        return WordChainState(listOf(ChainLink(opener(r), -1)), starter, f, f, mode = FRIENDS, tally = tally, starter = starter, seed = r.nextInt(1, Int.MAX_VALUE)) }

    /** Why a word cannot go on the chain, in plain words, or null when it can. */
    fun refuse(s: WordChainState, w0: String): String? {
        val w = w0.lowercase()
        return when {
            w.length < 3 -> "Words need three letters or more"
            w.first() != need(s) -> "It must start with ${need(s).uppercaseChar()}"
            used(s, w) -> "${w.uppercase()} is already on the chain"
            !WordBank.isWord(w) -> "${w.uppercase()} is not in the word list"
            else -> null
        }
    }

    fun type(s: WordChainState, c: Char) = if (over(s) || s.draft.length >= Longest) s else s.copy(draft = (if (s.draft.isEmpty()) need(s).toString() else s.draft).let { d -> if (s.draft.isEmpty() && c == need(s)) d else d + c })
    fun back(s: WordChainState) = if (s.draft.length <= 1) s.copy(draft = "") else s.copy(draft = s.draft.dropLast(1))

    /** Adds [w] for whoever's turn it is; the other player's clock starts. */
    fun play(s: WordChainState, w0: String): WordChainState {
        val w = w0.lowercase(); if (over(s) || refuse(s, w) != null) return s
        val links = s.links + ChainLink(w, s.turn); val n = links.size
        return when (s.mode) {
            ENDLESS -> { val add = 2f + w.length * .8f; val l = (s.left + add).coerceAtMost(EndlessStart); s.copy(links = links, left = l, full = maxOf(s.full, l), draft = "", score = s.score + points(w)) }
            FRIENDS -> { val f = friendsTurn(n); s.copy(links = links, turn = 1 - s.turn, left = f, full = f, draft = "") }
            else -> { val f = turnFor(s.level, n); s.copy(links = links, turn = 1 - s.turn, left = f, full = f, draft = "", score = if (s.turn == 0) s.score + points(w) else s.score) }
        }
    }
    fun points(w: String) = w.length * 10 + (if (w.length >= 7) 30 else 0)

    /** Time passes for whoever's turn it is. When it runs out they break the chain. */
    fun tick(s: WordChainState, dt: Float): WordChainState {
        if (over(s)) return s
        val l = s.left - dt
        return if (l > 0f) s.copy(left = l) else s.copy(left = 0f, loser = s.turn)
    }
    fun giveUp(s: WordChainState) = if (over(s)) s else s.copy(loser = s.turn, gaveUp = true)

    /** A word for a hint: a fair everyday word that fits and is not on the chain yet. */
    fun hintWord(s: WordChainState): String? {
        if (over(s)) return null
        val r = Random(s.seed + s.links.size * 7)
        val fit = byStart()[need(s)].orEmpty().filter { !used(s, it) && it.length in 3..7 }
        return if (fit.isEmpty()) null else fit[r.nextInt(minOf(fit.size, 30).coerceAtLeast(1)).coerceAtMost(fit.size - 1)]
    }
    fun hint(s: WordChainState): WordChainState { val w = hintWord(s) ?: return s; return s.copy(draft = w, hints = s.hints + 1) }

    /** How many everyday words the computer knows at this level, from a third of them up to almost all. */
    fun knows(level: Int) = (.30f + level * .04f).coerceAtMost(.92f)
    /** The chance it simply cannot think of one this turn; grows as the chain gets long. */
    fun blank(level: Int, links: Int) = ((.26f - level * .015f).coerceAtLeast(.03f) + links * .006f).coerceAtMost(.35f)

    /** The computer's word, or null when it is stuck. From level 8 it likes to end on letters few words start with. */
    fun computerWord(s: WordChainState, r: Random): String? {
        if (over(s)) return null
        if (r.nextFloat() < blank(s.level, s.links.size)) return null
        val keep = knows(s.level)
        val pool = byStart()[need(s)].orEmpty().filter { w -> !used(s, w) && (w.hashCode() and 0xffff) / 65535f < keep }
        if (pool.isEmpty()) return null
        if (s.level >= 8 && r.nextFloat() < (s.level - 6) * .05f) {
            val starts = byStart(); val hard = pool.filter { it.last() !in "xqz" }.minByOrNull { w -> (starts[w.last()]?.size ?: 0) + r.nextInt(40) }
            if (hard != null) return hard
        }
        return pool[r.nextInt(pool.size)]
    }

    fun settle(s: WordChainState): WordChainState {
        if (s.settled || !over(s)) return s
        return when (s.mode) {
            FRIENDS -> s.copy(settled = true, tally = if (s.loser == 1) s.tally.youWon() else s.tally.theyWon())
            else -> s.copy(settled = true)
        }
    }
    fun yourWords(s: WordChainState) = s.links.count { it.who == 0 }
    fun stars(s: WordChainState) = when { s.hints == 0 && yourWords(s) >= 4 -> 3; s.hints <= 1 -> 2; else -> 1 }
    fun praise(s: WordChainState) = when { s.hints == 0 && s.links.size >= 10 -> "What a chain!"; s.hints == 0 -> "Chain champion!"; else -> "You outlasted it!" }
    fun finalScore(s: WordChainState) = (s.score + 50 - s.hints * 25).coerceAtLeast(20)
}
