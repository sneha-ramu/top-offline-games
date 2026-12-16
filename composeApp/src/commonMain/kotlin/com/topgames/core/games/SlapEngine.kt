package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/*
 * Hand slap. The slapper holds their hands palms up; the dodger rests theirs on top, palms down. The slapper may slap,
 * or fake. A real slap takes [SlapMove.travel] seconds to land: the dodger who lifts before then has dodged, and the two
 * swap places. A fake starts exactly like a slap for [Slap.SAME] seconds and then stops short: lifting during a fake is a
 * flinch. A hit or a flinch is a point to the slapper. First to [Slap.WINS]. Slaps only count against resting hands.
 */

@Serializable
data class SlapState(val level: Int, val endless: Boolean = false, val two: Boolean = false, val mine: Int = 0, val theirs: Int = 0, val slapper: Int = 0, val rounds: Int = 0, val won: Int = 0, val lost: Int = 0, val seed: Int = 1) {
    val winner get() = if (mine >= Slap.WINS) 0 else if (theirs >= Slap.WINS) 1 else -1
}

enum class SlapKind { SLAP, FAKE }
enum class SlapOutcome { HIT, DODGE, FLINCH, CALM }

/** One move of the slapper's hands, begun at [start] seconds. */
data class SlapMove(val kind: SlapKind, val start: Float, val travel: Float) {
    /** How far the slapper's hands have gone towards the other hands at time [t], 0 resting, 1 landed. */
    fun reach(t: Float): Float {
        val k = t - start; if (k < 0f) return 0f
        return when (kind) {
            SlapKind.SLAP -> if (k < travel) (k / travel).let { it * it * (1.4f - .4f * it) } else if (k < travel + .22f) 1f else max(0f, 1f - (k - travel - .22f) / .25f)
            SlapKind.FAKE -> { val same = SlapMove(SlapKind.SLAP, 0f, travel).reach(min(k, Slap.SAME)); val top = same + .1f
                when { k < Slap.SAME -> same; k < Slap.SAME + .08f -> same + (top - same) * ((k - Slap.SAME) / .08f); else -> max(0f, top * (1f - (k - Slap.SAME - .08f) / .22f)) } }
        }
    }
    val over get() = start + if (kind == SlapKind.SLAP) travel + .47f else Slap.SAME + .3f
    /** What a lift at time [lift] (or none, null) makes of this move. */
    fun judge(lift: Float?): SlapOutcome = when (kind) {
        SlapKind.SLAP -> if (lift != null && lift < start + travel) SlapOutcome.DODGE else SlapOutcome.HIT
        SlapKind.FAKE -> if (lift != null && lift >= start - .02f && lift < start + Slap.FLINCH) SlapOutcome.FLINCH else SlapOutcome.CALM
    }
}

object Slap {
    const val WINS = 5
    /** A fair slap between two people: about a third of a second. */
    const val TRAVEL = .34f
    /** How long a fake looks just like a slap. */
    const val SAME = .07f
    /** A lift this soon after a fake begins is a flinch. */
    const val FLINCH = .42f
    fun skill(level: Int) = 1f - exp(-(level - 1) / 12f)
    /** The computer's slap gets quicker with the level: easy to dodge at first, very hard later. */
    fun botTravel(level: Int, header: Int) = (.46f - .2f * skill(level) - (header - 1) * .03f).coerceIn(.27f, .52f)
    /** The computer's own reaction to a slap, before a small wobble: slow at first. */
    fun botReact(level: Int, header: Int) = (.42f - .2f * skill(level) - (header - 1) * .025f).coerceIn(.21f, .44f)
    fun botFlinch(level: Int, header: Int) = (.34f - .26f * skill(level) - (header - 1) * .05f).coerceIn(.04f, .4f)

    /** Scores a finished move: who slaps next and the new score. */
    fun score(s: SlapState, out: SlapOutcome): SlapState = when (out) {
        SlapOutcome.HIT, SlapOutcome.FLINCH -> if (s.slapper == 0) s.copy(mine = s.mine + 1, rounds = s.rounds + 1) else s.copy(theirs = s.theirs + 1, rounds = s.rounds + 1)
        SlapOutcome.DODGE -> s.copy(slapper = 1 - s.slapper, rounds = s.rounds + 1)
        SlapOutcome.CALM -> s
    }
    fun next(s: SlapState) = s.copy(mine = 0, theirs = 0, slapper = if (s.winner == 0) 1 else 0, rounds = 0, won = s.won + if (s.winner == 0) 1 else 0, lost = s.lost + if (s.winner == 1) 1 else 0)
    fun stars(s: SlapState) = when { s.theirs <= 1 -> 3; s.theirs <= 3 -> 2; else -> 1 }
}

/** The computer as dodger: sees a move after its reaction time and lifts; now and then it flinches at a fake or lifts too soon at a slap. */
class SlapDodgeBot(private val react: Float, private val flinch: Float, seed: Int) {
    private val rng = Random(seed)
    /** When the computer lifts for [m], or null to stay still. */
    fun liftFor(m: SlapMove): Float? {
        val r = react * (.85f + .3f * rng.nextFloat())
        return when (m.kind) {
            SlapKind.SLAP -> m.start + r
            SlapKind.FAKE -> if (rng.nextFloat() < flinch) m.start + r * (.8f + .3f * rng.nextFloat()) else null
        }
    }
}

/** The computer as slapper: waits a while, sometimes fakes first, then slaps. */
class SlapStrikeBot(seed: Int, private val k: Float) {
    private val rng = Random(seed)
    /** Seconds to wait after the hands rest, then the kind of move. */
    fun plan(fakesSoFar: Int): Pair<Float, SlapKind> {
        val wait = .7f + rng.nextFloat() * (2.4f + 1.2f * k)
        val fake = fakesSoFar < 2 && rng.nextFloat() < .2f + .25f * k
        return wait to if (fake) SlapKind.FAKE else SlapKind.SLAP
    }
}
