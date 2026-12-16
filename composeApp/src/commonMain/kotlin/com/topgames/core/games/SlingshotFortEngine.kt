package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Slingshot Fortress: pull back a round critter, let go, and knock the grumpy imps out of their fort. Metres, y grows down,
 * the ground lies at 0 and the sling stands at x = 0. There is no end of critters, so a fort can always be finished;
 * stars are given for using few. Every fort is first left awake for five seconds to see that it stands by itself.
 */
@Serializable data class FortPiece(val kind: Int, val x: Float, val y: Float, val a: Float = 0f, val w: Float = 1f, val h: Float = 1f, val form: Int = 0, val hp: Float = 1f)
@Serializable data class FortState(
    val level: Int = 1, val endless: Boolean = false, val seed: Int = 1, val fort: Int = 0, val shots: Int = 0, val points: Int = 0, val bank: Int = 0, val pieces: List<FortPiece> = emptyList(), val imps: Int = 1
) { val isUsable get() = level >= 1 && shots >= 0 && pieces.size in 1..120 && pieces.any { it.kind == Fort.IMP } && pieces.all { it.x.isFinite() && it.y.isFinite() } }

enum class FortCritter { PIP, TRIO, BOOM }
enum class FortEvent { THROW, KNOCK, POWER, BREAK, IMP, POOF, NEXT, WON }

object Fort {
    const val GLASS = 0; const val WOOD = 1; const val STONE = 2; const val IMP = 3; const val ROCK = 4
    const val STEP = 1f / 120f; const val SLING_Y = -1.95f; const val PULL = 1.9f; const val FAST = 15f; const val G = 10f
    val Points = intArrayOf(20, 30, 60, 300, 0); private val Weight = floatArrayOf(.9f, .65f, 1.7f, .9f, 0f); private val Tough = floatArrayOf(2.8f, 9f, 22f, 4f, 1e9f)

    fun hard(level: Int, endless: Boolean, fort: Int) = if (endless) min(1f, fort * .04f) else min(1f, (level - 1) * .03f)
    /** The critters come in this order, again and again. */
    fun critter(s: FortState, n: Int): FortCritter { val know = if (s.endless) 1 + s.fort / 2 else s.level; if (know == 4 && n == 0) return FortCritter.TRIO; if (know == 7 && n == 0) return FortCritter.BOOM
        val r = Random(s.seed * 31 + s.fort * 7 + n).nextInt(10); return if (know >= 7 && r >= 7) FortCritter.BOOM else if (know >= 4 && r >= 4) FortCritter.TRIO else FortCritter.PIP }
    /** So many critters still earn three stars. */
    fun par(s: FortState) = 2 + s.imps / 2 + if (hard(s.level, s.endless, s.fort) > .5f) 1 else 0
    fun stars(s: FortState) = if (s.shots <= par(s)) 3 else if (s.shots <= par(s) + 3) 2 else 1

    fun new(level: Int, endless: Boolean, seed: Int): FortState = build(FortState(level, endless, if (endless) seed else level * 6007 + 5))
    fun next(s: FortState): FortState = build(s.copy(fort = s.fort + 1, shots = 0, bank = s.bank + s.points + bonus(s), points = 0))
    /** Points for the critters that were not needed. */
    fun bonus(s: FortState) = max(0, par(s) + 1 - s.shots) * 200

    private fun build(s: FortState): FortState {
        for (t in 0 until 30) { val p = plan(Random(s.seed * 131L + s.fort * 9973L + t * 50021L), hard(s.level, s.endless, s.fort) * (1f - t * .02f)); settle(p)?.takeIf { settle(it, .03f) != null }?.let { return s.copy(pieces = it, imps = it.count { q -> q.kind == IMP }) } }
        return s.copy(pieces = listOf(piece(WOOD, 6f, 0f, .4f, 1.3f), piece(WOOD, 7.4f, 0f, .4f, 1.3f), piece(WOOD, 6.7f, -1.3f, 2f, .3f), piece(IMP, 6.7f, 0f, .84f, .84f)), imps = 1)
    }

    /** Lets the fort stand for five seconds with everything awake; null when anything slides. Done twice: the second time it starts the way the player gets it. */
    private fun settle(p: List<FortPiece>, play: Float = .06f): List<FortPiece>? {
        val w = world(); val b = p.map { w.add(body(it)) }; repeat(600) { w.step(STEP) }
        if (b.indices.any { abs(b[it].x - p[it].x) > play || abs(b[it].y - p[it].y) > play + .02f || abs(b[it].angle) > .05f || hypot(b[it].vx, b[it].vy) > .04f }) return null
        return p.indices.map { p[it].copy(x = b[it].x, y = b[it].y, a = b[it].angle) }
    }
    fun world() = PhysicsWorld(G).also { it.ground = { 0f }; it.groundFriction = .9f; it.iterations = 12; it.groundStep = 1f }

    fun piece(kind: Int, x: Float, bottom: Float, w: Float, h: Float, form: Int = 0): FortPiece { val mid = if (form == 1) h / 3f else h / 2f; return FortPiece(kind, x, bottom - mid, 0f, w, h, form, Tough[kind] * (if (kind == IMP || kind == ROCK) 1f else (.55f + w * h).coerceIn(.7f, 1.5f))) }
    fun body(p: FortPiece): Body {
        val d = Weight[p.kind]; val rub = if (p.kind == GLASS) .5f else .72f
        val b = when { p.kind == IMP -> { val r = p.w / 2 / cos(PI.toFloat() / 8); Body.shape(FloatArray(8) { r * cos((it + .5f) * PI.toFloat() / 4 - PI.toFloat()) }, FloatArray(8) { r * sin((it + .5f) * PI.toFloat() / 4 - PI.toFloat()) }, p.x, p.y, p.a, d, .8f) }
            p.form == 1 -> Body.shape(floatArrayOf(0f, p.w / 2, -p.w / 2), floatArrayOf(-p.h * 2 / 3, p.h / 3, p.h / 3), p.x, p.y, p.a, d, rub)
            else -> Body.box(p.w, p.h, p.x, p.y, p.a, d, rub) }
        b.tag = p.kind; b.health = p.hp; return b
    }

    // ---------- Building ----------

    private fun plan(r: Random, hard: Float): List<FortPiece> {
        val out = ArrayList<FortPiece>(); fun mat(heavy: Boolean): Int { val q = r.nextFloat(); return if (q < .10f + .42f * hard * (if (heavy) 1.2f else .8f)) STONE else if (q < .72f) WOOD else GLASS }
        val want = 1 + (hard * 4.2f + r.nextFloat() * .9f).toInt().coerceAtMost(4); var imps = 0; val towers = if (hard < .08f) 1 else if (hard < .45f) 2 else 2 + r.nextInt(2)
        val widths = List(towers) { if (towers == 1) 2.2f + r.nextInt(0, 3) * .4f else if (towers == 2) 1.7f + r.nextInt(0, 3) * .4f else 1.5f + r.nextInt(0, 2) * .4f }
        var x = 9.75f - widths.sum() - (towers - 1) * .7f; x = max(3.2f, x - r.nextFloat() * .8f)
        for (t in 0 until towers) {
            val w = widths[t]; val c = x + w / 2; var y = 0f
            if (hard > .1f && r.nextFloat() < .35f) { val h = .6f + r.nextInt(0, 3) * .4f; out += piece(ROCK, c, 0f, w + .5f, h); y = -h }
            val floors = 1 + (hard * 2.6f + .25f + r.nextFloat() * 1.6f).toInt().coerceAtMost(3); val pm = mat(true); val lm = mat(false)
            for (f in 0 until floors) {
                val kind = r.nextInt(0, 5); val roomy = imps < want && (r.nextFloat() < .75f || t == towers - 1 && f == floors - 1 || t == 0 && f == 0)
                when {
                    kind == 4 && f > 0 && !roomy -> { val n = max(2, (w / .72f).toInt()); for (i in 0 until n) out += piece(lm, c + (i - (n - 1) / 2f) * (w / n), y, w / n - .02f, .62f); y -= .62f }
                    kind == 3 && w >= 2.1f -> { val h = 1.15f; for (i in -1..1) out += piece(if (i == 0) pm else lm, c + i * (w / 2 - .18f), y, .34f, h); for (i in 0..1) out += piece(lm, c + (i - .5f) * (w / 2 + .10f), y - h, w / 2 + .08f, .28f); if (roomy) { out += piece(IMP, c - w / 4 + .02f, y, .72f, .72f); imps++ }; y -= h + .28f }
                    else -> { val h = 1.1f + .15f * r.nextInt(0, 4); for (i in listOf(-1, 1)) out += piece(pm, c + i * (w / 2 - .18f), y, .36f, h); out += piece(lm, c, y - h, w + .24f, .28f); if (roomy) { out += piece(IMP, c, y, .78f, .78f); imps++ } else if (r.nextFloat() < .3f) out += piece(GLASS, c, y, .55f, .55f); y -= h + .28f }
                }
            }
            when { imps < want && (t == towers - 1 || r.nextFloat() < .6f) -> { out += piece(IMP, c, y, .78f, .78f); imps++ }; r.nextFloat() < .55f -> out += piece(if (lm == STONE) WOOD else lm, c, y, w * .9f, .85f, 1); r.nextFloat() < .6f -> { out += piece(WOOD, c, y, .6f, .6f); if (r.nextBoolean()) out += piece(GLASS, c, y - .6f, .45f, .45f) } }
            x += w + .7f
        }
        return out
    }
}

/** One fort being played. Call [step] for each step of the clock, read and clear [events]. */
class FortRun(state: FortState) {
    class Thing(val piece: FortPiece, val body: Body) { var crack = 0f }
    class Flyer(val kind: FortCritter, val body: Body) { var age = 0f; var slow = 0f; var used = false; var struck = false; var small = false }
    /** What happened and where, for pieces of wood, dust and sound. */
    class Happening(val event: FortEvent, val x: Float, val y: Float, val power: Float = 1f, val thing: Thing? = null, val critter: FortCritter? = null)

    var state = state; private set
    val world = Fort.world(); val things = ArrayList<Thing>(); val flyers = ArrayList<Flyer>(); val events = ArrayList<Happening>()
    var shots = state.shots; private set
    var points = state.points; private set
    var won = false; private set
    private var calm = 0f; private var since = 99f
    init { for (p in state.pieces) { val b = world.add(Fort.body(p)); b.asleep = true; things += Thing(p, b) } }

    val critter get() = Fort.critter(state, shots)
    fun ahead(n: Int) = Fort.critter(state, shots + n)
    val ready get() = flyers.isEmpty() && !won
    val impsLeft get() = things.count { it.body.tag == Fort.IMP }
    val busy get() = flyers.isNotEmpty() || !world.quiet

    /** Where a critter flies from and how fast, when it is pulled back by [dx], [dy] metres. */
    fun aim(dx: Float, dy: Float): FloatArray { val d = hypot(dx, dy); val k = if (d > Fort.PULL) Fort.PULL / d else 1f; val px = dx * k; val py = min(dy * k, -Fort.SLING_Y - .5f); val v = Fort.FAST / Fort.PULL * (if (critter == FortCritter.BOOM) .94f else 1f); return floatArrayOf(px, Fort.SLING_Y + py, -px * v, -py * v) }
    fun size(c: FortCritter, small: Boolean = false) = when (c) { FortCritter.PIP -> .40f; FortCritter.TRIO -> if (small) .27f else .36f; FortCritter.BOOM -> .52f }

    fun fire(dx: Float, dy: Float): Boolean {
        if (!ready || hypot(dx, dy) < .35f || dx > -.1f) return false
        val a = aim(dx, dy); val c = critter; launch(c, a[0], a[1], a[2], a[3], false); shots++; since = 0f; events += Happening(FortEvent.THROW, a[0], a[1], hypot(a[2], a[3]) / Fort.FAST, critter = c); return true
    }
    private fun launch(c: FortCritter, x: Float, y: Float, vx: Float, vy: Float, small: Boolean): Flyer { val b = Body.ball(size(c, small), x, y, when (c) { FortCritter.PIP -> 1.7f; FortCritter.TRIO -> 2.1f; FortCritter.BOOM -> 2.0f }, .5f, .22f); b.vx = vx; b.vy = vy; b.tag = 9; b.group = 7; world.add(b); return Flyer(c, b).also { it.small = small; flyers += it } }

    /** The tap in the air. */
    fun power(): Boolean {
        val f = flyers.firstOrNull { !it.used && !it.struck } ?: flyers.firstOrNull { !it.used && it.kind == FortCritter.BOOM && it.age < 4f } ?: return false; f.used = true; val b = f.body
        when (f.kind) {
            FortCritter.PIP -> { val v = max(.1f, b.speed); val w = max(15f, v * 1.65f); b.vx *= w / v; b.vy *= w / v }
            FortCritter.TRIO -> { world.remove(b); flyers.remove(f); for (i in -1..1) { val c = cos(i * .17f); val s = sin(i * .17f); launch(f.kind, b.x, b.y + i * .1f, b.vx * c - b.vy * s, b.vx * s + b.vy * c, true).also { it.used = true; it.age = f.age } } }
            FortCritter.BOOM -> { for (t in things) { val q = t.body; if (q.mass == 0f) continue; val dx = q.x - b.x; val dy = q.y - b.y; val d = max(.3f, hypot(dx, dy)); if (d > 3f) continue; val k = (1f - d / 3f); q.wake(); val v = 9f * k; q.vx += dx / d * v; q.vy += dy / d * v - 1.5f * k; q.health -= 9f * k }; f.slow = 9f }
        }
        events += Happening(FortEvent.POWER, b.x, b.y, critter = f.kind); return true
    }

    fun step() {
        world.step(Fort.STEP); since += Fort.STEP
        for (f in flyers) { val b = f.body; f.age += Fort.STEP; if (b.touching) { b.spin *= .985f; b.vx *= .994f }
            if (b.hitSpeed > 1.5f) { if (!f.struck || b.hitSpeed > 4f) events += Happening(FortEvent.KNOCK, b.x, b.y, min(1f, b.hitSpeed / 12f)); if (b.hitSpeed > 1.5f) f.struck = true }
            f.slow = if (f.slow >= 9f) f.slow else if (b.speed < .5f && b.touching) f.slow + Fort.STEP else 0f }
        for (f in flyers.filter { it.slow > .35f || it.age > 7f || it.body.x > 22f || it.body.x < -9f }) { world.remove(f.body); flyers.remove(f); events += Happening(FortEvent.POOF, f.body.x, f.body.y, if (f.body.x in -9f..22f) 1f else 0f, critter = f.kind); if (flyers.isEmpty() && !won) events += Happening(FortEvent.NEXT, 0f, 0f) }
        for (t in things) { val b = t.body; if (b.mass == 0f || b.asleep && b.health > 0f) continue
            if (b.hitSpeed > 2f) { val by = b.hitBy; val weight = if (by == null || by.mass == 0f) b.mass else by.mass; b.health -= (b.hitSpeed - 2f) * min(1.8f, .25f + weight / .62f) }
            t.crack = (1f - b.health / t.piece.hp).coerceIn(0f, 1f) }
        for (t in things.filter { it.body.health <= 0f || it.body.x > 24f || it.body.x < -10f }) { world.remove(t.body); things.remove(t); points += Fort.Points[t.piece.kind]; events += Happening(if (t.piece.kind == Fort.IMP) FortEvent.IMP else FortEvent.BREAK, t.body.x, t.body.y, 1f, t) }
        if (!won && impsLeft == 0) { won = true; events += Happening(FortEvent.WON, 0f, 0f) }
    }

    /** The fort as it lies now. While something flies, the picture from before the throw is kept instead, see the screen. */
    fun toState() = state.copy(shots = shots, points = points, pieces = things.map { t -> val b = t.body; t.piece.copy(x = b.x, y = b.y, a = b.angle, hp = b.health) }).let { if (won) it.copy(pieces = it.pieces) else it }
}
