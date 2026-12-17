package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Knife Duel: two players face each other, each with their own spinning log, and throw knives into it at the same time.
 * Both logs turn the same way, so it is fair. A knife that lands on a knife already in the log bounces off and loses the
 * round; the first to sink all their knives wins it. First to [KnifeDuelRules.TO_WIN] rounds wins the match.
 * Against the computer, the levels make it sharper; with two players it is just for fun.
 * Angles are in degrees on the log, measured the way the log turns; each player's knife always hits the side facing them.
 */
@Serializable data class KnifeDuelState(
    val level: Int = 1, val mode: Int = 1, val seed: Int = 1, val round: Int = 1,
    val wins: List<Int> = listOf(0, 0), val points: Int = 0, val endless: Boolean = false, val matches: Int = 0
) { val isUsable get() = level >= 1 && mode in 1..2 && wins.size == 2 && wins.all { it in 0 until KnifeDuelRules.TO_WIN } && round >= 1 }

enum class KnifeDuelEvent { THROW, STICK, CLASH, CLEAR, ROUND, MATCH }
class KnifeDuelHappening(val event: KnifeDuelEvent, val who: Int, val angle: Float = 0f, val count: Int = 0)

object KnifeDuelRules {
    const val TO_WIN = 5; const val FLY = .085f; const val GAP = 12.5f; const val BETWEEN = 1.8f
    fun knives(round: Int) = min(10, 6 + (round - 1) / 2)
    fun stars(s: KnifeDuelState) = when (s.wins[1]) { 0, 1 -> 3; 2, 3 -> 2; else -> 1 }
}

/** How one round's log turns: a steady spin with a swing on top, which can make it stop and turn back. */
class KnifeDuelSpin(round: Int, level: Int, seed: Int) {
    private val rng = Random(seed * 131 + round * 17 + level)
    val base: Float; val swing: Float; val freq: Float; val phase: Float; val stuck: List<Float>
    init {
        val hard = min(1f, (round - 1) / 8f + (level - 1) / 20f)
        val dir = if (rng.nextBoolean()) 1f else -1f
        base = dir * (95f + 80f * hard + rng.nextFloat() * 40f)
        val kind = if (round <= 1) 0 else rng.nextInt(3)
        swing = when (kind) { 0 -> 0f; 1 -> 40f + 40f * hard; else -> 150f + 90f * hard }
        freq = .9f + rng.nextFloat() * .9f; phase = rng.nextFloat() * 6.28f
        val n = if (round <= 1) 0 else min(4, rng.nextInt(1 + round / 2) + (if (level > 3) 1 else 0))
        val list = ArrayList<Float>(); var tries = 0
        while (list.size < n && tries++ < 50) { val a = rng.nextFloat() * 360f; if (list.all { KnifeDuelRun.apart(it, a) > 40f }) list += a }
        stuck = list
    }
    /** How far the log has turned at time [t], in degrees. */
    fun angle(t: Float): Float = base * t + swing * sin(freq * t + phase) - swing * sin(phase)
}

/** A round in play: both logs, every knife and the clock. */
class KnifeDuelRun(val s: KnifeDuelState) {
    val spin = KnifeDuelSpin(s.round, s.level, s.seed)
    val knives = KnifeDuelRules.knives(s.round)
    var time = 0f
    /** Knives in each log, as angles on the log; the first few were there from the start. */
    val stuck = List(2) { ArrayList(spin.stuck) }
    /** Knives left to throw. */
    val left = IntArray(2) { knives }
    /** When each player's knife left the hand, or -1. */
    val flying = FloatArray(2) { -1f }
    /** When each player's last knife was thrown, for the wait before the next is ready. */
    val thrown = FloatArray(2) { -9f }
    var winner = -1; var loser = -1; var endAt = -1f
    val over get() = winner >= 0

    /** Where a knife from player [who] would land on the log now. */
    fun landing(who: Int, t: Float): Float { var a = (90f + who * 180f - spin.angle(t)) % 360f; if (a < 0) a += 360f; return a }
    fun ready(who: Int) = !over && flying[who] < 0f && left[who] > 0 && time - thrown[who] > .12f

    fun throwKnife(who: Int, out: MutableList<KnifeDuelHappening>) { if (!ready(who)) return; flying[who] = time; thrown[who] = time; left[who]--; out += KnifeDuelHappening(KnifeDuelEvent.THROW, who) }

    fun step(dt: Float, out: MutableList<KnifeDuelHappening>) {
        time += dt
        if (over) return
        for (who in 0..1) if (flying[who] >= 0f && time - flying[who] >= KnifeDuelRules.FLY) {
            flying[who] = -1f; val a = landing(who, time)
            if (stuck[who].any { apart(it, a) < KnifeDuelRules.GAP }) { out += KnifeDuelHappening(KnifeDuelEvent.CLASH, who, a); end(1 - who, who, out); return }
            stuck[who] += a; out += KnifeDuelHappening(KnifeDuelEvent.STICK, who, a, left[who])
            if (left[who] == 0) { out += KnifeDuelHappening(KnifeDuelEvent.CLEAR, who); end(who, 1 - who, out); return }
        }
    }
    private fun end(win: Int, lose: Int, out: MutableList<KnifeDuelHappening>) { winner = win; loser = lose; endAt = time; out += KnifeDuelHappening(KnifeDuelEvent.ROUND, win) }

    /** The match after this round. */
    fun next(): KnifeDuelState { val w = s.wins.toMutableList(); w[winner]++; return s.copy(round = s.round + 1, wins = w, points = s.points + (if (winner == 0) 100 + 10 * (knives - left[0]) else 0)) }

    companion object { fun apart(a: Float, b: Float): Float { val d = abs(a - b) % 360f; return if (d > 180f) 360f - d else d } }
}

/** The computer's thrower: waits for a gap at the landing point, quicker and surer as [skill] goes up. */
class KnifeDuelBot(val who: Int, val skill: Float, seed: Int) {
    private val rng = Random(seed); private var waitUntil = .6f
    fun step(run: KnifeDuelRun, out: MutableList<KnifeDuelHappening>) {
        if (!run.ready(who) || run.time < waitUntil) return
        val at = run.landing(who, run.time + KnifeDuelRules.FLY + .02f)
        val near = run.stuck[who].minOfOrNull { KnifeDuelRun.apart(it, at) } ?: 999f
        val need = KnifeDuelRules.GAP + 3f + (1f - skill) * 6f
        val slip = rng.nextFloat() < (1f - skill) * .012f
        if (near > need || slip) { run.throwKnife(who, out); waitUntil = run.time + .18f + (1f - skill) * .45f + rng.nextFloat() * (.25f + (1f - skill) * .3f) }
        else waitUntil = run.time + .03f
    }
    companion object { fun skill(level: Int, header: Int) = (.35f + level * .045f + (header - 1) * .1f).coerceIn(.25f, .97f) }
}

