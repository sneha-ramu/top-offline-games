package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.exp
import kotlin.random.Random

/*
 * Quick draw at noon. Two cowboys wait in the street; after a hidden wait the bell rings and the first to draw wins the
 * round. Drawing before the bell is a false start and gives the round away. Crows, tumbleweed and the wind come and go
 * during the wait: none of them is the signal. First to [Noon.WINS] rounds (best of five).
 */

@Serializable
data class NoonState(val level: Int, val endless: Boolean = false, val two: Boolean = false, val mine: Int = 0, val theirs: Int = 0, val rounds: Int = 0, val won: Int = 0, val lost: Int = 0, val best: Float = 0f, val seed: Int = 1) {
    val winner get() = if (mine >= Noon.WINS) 0 else if (theirs >= Noon.WINS) 1 else -1
}

enum class NoonThing { CROW, TUMBLEWEED, WIND, DOOR }
data class NoonCue(val at: Float, val thing: NoonThing)
/** One round: when the bell rings and what happens before it. */
data class NoonRound(val bell: Float, val cues: List<NoonCue>)
enum class NoonEnd { DRAW, EARLY, LATE }
/** How a round went: who took it, why, and each side's time after the bell (negative = before it). */
data class NoonVerdict(val winner: Int, val end: NoonEnd, val times: List<Float?>)

object Noon {
    const val WINS = 3
    const val MIN = 2.4f
    const val MAX = 6.2f
    /** After the bell with no draw at all, the round is called off. */
    const val GIVE_UP = 3f
    fun skill(level: Int) = 1f - exp(-(level - 1) / 9f)
    /** The computer's draw after the bell, before a little wobble: slow at first, a real gunslinger later. */
    fun botDraw(level: Int, header: Int) = (.56f - .34f * skill(level) - (header - 1) * .035f).coerceIn(.22f, .62f)

    fun round(seed: Int, n: Int): NoonRound {
        val rng = Random(seed * 7919 + n * 104729)
        val bell = MIN + rng.nextFloat() * (MAX - MIN)
        // One to three false alarms, never within a third of a second of the bell.
        val cues = mutableListOf<NoonCue>(); val count = 1 + rng.nextInt(3)
        repeat(count) { val at = .7f + rng.nextFloat() * (bell - 1f); if (at < bell - .35f) cues += NoonCue(at, NoonThing.entries[rng.nextInt(NoonThing.entries.size)]) }
        return NoonRound(bell, cues.sortedBy { it.at })
    }

    /** The computer's draw time for round [n], counted from the start of the wait. */
    fun botTime(r: NoonRound, level: Int, header: Int, seed: Int, n: Int): Float {
        val rng = Random(seed * 31 + n * 17 + 5); val base = botDraw(level, header)
        return r.bell + base * (.88f + .24f * rng.nextFloat())
    }

    /** Judges a round from each side's tap time from the start of the wait (null: no tap yet). */
    fun judge(r: NoonRound, taps: List<Float?>): NoonVerdict? {
        val times = taps.map { it?.minus(r.bell) }
        val early = times.withIndex().filter { (_, t) -> t != null && t < 0f }.minByOrNull { it.value!! }
        if (early != null) return NoonVerdict(1 - early.index, NoonEnd.EARLY, times)
        val first = times.withIndex().filter { it.value != null }.minByOrNull { it.value!! } ?: return null
        return NoonVerdict(first.index, NoonEnd.DRAW, times)
    }

    fun score(s: NoonState, v: NoonVerdict): NoonState {
        val mine = v.times[0]?.takeIf { v.winner == 0 && v.end == NoonEnd.DRAW }
        return s.copy(mine = s.mine + if (v.winner == 0) 1 else 0, theirs = s.theirs + if (v.winner == 1) 1 else 0, rounds = s.rounds + 1, best = if (mine != null && (s.best == 0f || mine < s.best)) mine else s.best)
    }
    fun next(s: NoonState) = s.copy(mine = 0, theirs = 0, rounds = 0, won = s.won + if (s.winner == 0) 1 else 0, lost = s.lost + if (s.winner == 1) 1 else 0)
    fun stars(s: NoonState) = when (s.theirs) { 0 -> 3; 1 -> 2; else -> 1 }
}
