package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Screw Jam: see-through plates are held to a board by coloured screws. Tap a screw that no plate lies over and it is
 * unscrewed into the open toolbox of its colour, or into a spare slot if no open box wants it. A box with three screws
 * closes and the next box comes in, taking any screws of its colour from the spare slots. A plate with no screws left
 * falls away. If every spare slot is full and no free screw fits an open box, the level is lost.
 * Every level is made from a way to clear it, so it can always be solved.
 * Board: [ScrewJamRules.W] by [ScrewJamRules.H] units, x to the right, y down.
 */
@Serializable data class ScrewJamPlate(val id: Int, val layer: Int, val x: Float, val y: Float, val w: Float, val h: Float, val round: Boolean, val tint: Int) {
    val cx get() = x + w / 2
    val cy get() = y + h / 2
    /** True if this plate lies over the point (with a screw head's room around it). */
    fun over(px: Float, py: Float, pad: Float = ScrewJamRules.HEAD): Boolean =
        if (round) hypot(px - cx, py - cy) < w / 2 + pad else px > x - pad && px < x + w + pad && py > y - pad && py < y + h + pad
    fun overlaps(o: ScrewJamPlate): Boolean = x < o.x + o.w - .05f && o.x < x + w - .05f && y < o.y + o.h - .05f && o.y < y + h - .05f
}

@Serializable data class ScrewJamScrew(val id: Int, val plate: Int, val x: Float, val y: Float, val colour: Int)

@Serializable data class ScrewJamState(
    val level: Int = 1, val endless: Boolean = false, val seed: Int = 1, val round: Int = 1,
    val plates: List<ScrewJamPlate> = emptyList(), val screws: List<ScrewJamScrew> = emptyList(),
    /** Per screw: 0 in its plate, 1 in a spare slot, 2 gone with a closed box, 10 + p in the open box at place p. */
    val at: List<Int> = emptyList(),
    /** The colour of every box, in the order they come. */
    val boxes: List<Int> = emptyList(),
    /** The box standing in each open place, or -1. */
    val open: List<Int> = emptyList(),
    /** Screws in the box at each open place. */
    val fill: List<Int> = emptyList(),
    /** How many boxes have come so far. */
    val next: Int = 0,
    /** Screws in the spare slots, oldest first. */
    val spare: List<Int> = emptyList(),
    val cap: Int = 5,
    val moves: Int = 0, val undos: Int = 0, val hints: Int = 0, val points: Int = 0, val cleared: Int = 0
) {
    val isUsable get() = level >= 1 && plates.isNotEmpty() && screws.size % 3 == 0 && at.size == screws.size && boxes.size * 3 == screws.size &&
        open.size == ScrewJamRules.OPEN && fill.size == open.size && spare.size <= cap && cap in 3..7 && (!ScrewJamRules.done(this) || endless && ScrewJamRules.clear(this)) &&
        screws.all { it.colour in 1..ScrewJamRules.COLOURS && it.plate in plates.indices }
    fun gone(p: Int) = screws.none { it.plate == p && at[it.id] == 0 }
}

enum class ScrewJamEvent { OUT, BLOCKED, FULL, FALL, CLOSE, ARRIVE, HOP, WON, LOST, ROUND }
/** [screw] and [plate] say what moved; [slot] is the open place or the spare slot it went to; [count] a blocker or a total. */
class ScrewJamHappening(val event: ScrewJamEvent, val screw: Int = -1, val plate: Int = -1, val slot: Int = -1, val toBox: Boolean = false, val count: Int = 0)

object ScrewJamRules {
    const val W = 8f; const val H = 10f; const val HEAD = .26f; const val OPEN = 2; const val COLOURS = 6

    class Spec(val plates: Int, val colours: Int, val layers: Int, val cap: Int, val mix: Int, val wide: Int = 0, val reach: Int = 6, val target: Float = 1f)

    /** [target] is how often random tapping may clear the board: lower is harder. */
    fun spec(level: Int): Spec = when {
        level <= 1 -> Spec(3, 2, 2, 5, 0)
        level == 2 -> Spec(4, 3, 2, 5, 2)
        level == 3 -> Spec(5, 3, 3, 5, 4, 1, 8, .9f)
        level <= 5 -> Spec(6, 4, 3, 4, 8, 2, 10, .75f)
        level <= 8 -> Spec(7, 4, 4, 4, 10, 2, 12, .6f)
        level <= 12 -> Spec(8, 5, 4, 4, 14, 3, 15, .5f)
        level <= 18 -> Spec(9, 5, 5, 4, 16, 3, 16, .4f)
        level <= 30 -> Spec(10, 6, 5, 4, 18, 4, 18, .3f)
        else -> Spec(11, 6, 6, 4, 20, 4, 18, .25f)
    }

    fun stars(s: ScrewJamState) = 3 - min(2, s.undos + s.hints)

    /** The plate lying over screw [id], or -1 if it is free to take. */
    fun blocker(s: ScrewJamState, id: Int): Int {
        val sc = s.screws[id]; val mine = s.plates[sc.plate]
        return s.plates.filter { it.layer > mine.layer && !s.gone(it.id) && it.over(sc.x, sc.y) }.maxByOrNull { it.layer }?.id ?: -1
    }
    fun free(s: ScrewJamState, id: Int) = s.at[id] == 0 && blocker(s, id) < 0

    /** The open place whose box takes a screw of [colour], or -1. */
    fun boxFor(s: ScrewJamState, colour: Int): Int = s.open.indices.firstOrNull { s.open[it] >= 0 && s.boxes[s.open[it]] == colour && s.fill[it] < 3 } ?: -1

    fun stuck(s: ScrewJamState): Boolean = s.spare.size >= s.cap && s.screws.none { free(s, it.id) && boxFor(s, it.colour) >= 0 }
    fun clear(s: ScrewJamState) = s.at.all { it != 0 && it != 1 }
    fun done(s: ScrewJamState) = clear(s) || stuck(s)

    /** Unscrews [id] if it can. Gives the new state and what happened. */
    fun tap(s: ScrewJamState, id: Int, out: MutableList<ScrewJamHappening>): ScrewJamState {
        if (id !in s.screws.indices || s.at[id] != 0 || done(s)) return s
        val b = blocker(s, id); if (b >= 0) { out += ScrewJamHappening(ScrewJamEvent.BLOCKED, id, plate = b); return s }
        val sc = s.screws[id]; val box = boxFor(s, sc.colour)
        val at = s.at.toMutableList(); val fill = s.fill.toMutableList(); val spare = s.spare.toMutableList()
        if (box >= 0) { at[id] = 10 + box; fill[box]++; out += ScrewJamHappening(ScrewJamEvent.OUT, id, sc.plate, box, true) }
        else if (spare.size < s.cap) { at[id] = 1; spare += id; out += ScrewJamHappening(ScrewJamEvent.OUT, id, sc.plate, spare.size - 1, false) }
        else { out += ScrewJamHappening(ScrewJamEvent.FULL, id); return s }
        var n = s.copy(at = at, fill = fill, spare = spare, moves = s.moves + 1, points = s.points + 10)
        if (n.gone(sc.plate)) { out += ScrewJamHappening(ScrewJamEvent.FALL, plate = sc.plate); n = n.copy(points = n.points + 30) }
        n = settle(n, out)
        if (clear(n)) {
            if (n.endless) out += ScrewJamHappening(ScrewJamEvent.ROUND, count = n.round)
            else { n = n.copy(points = n.points + 300 + 100 * stars(n)); out += ScrewJamHappening(ScrewJamEvent.WON, count = n.points) }
        } else if (stuck(n)) out += ScrewJamHappening(ScrewJamEvent.LOST, count = n.points)
        return n
    }

    /** Full boxes close and the next ones come in, taking their screws from the spare slots. */
    private fun settle(s0: ScrewJamState, out: MutableList<ScrewJamHappening>): ScrewJamState {
        var s = s0; var again = true
        while (again) {
            again = false
            for (p in s.open.indices) {
                if (s.open[p] >= 0 && s.fill[p] >= 3) {
                    val colour = s.boxes[s.open[p]]; val at = s.at.map { if (it == 10 + p) 2 else it }
                    val open = s.open.toMutableList(); open[p] = -1; val fill = s.fill.toMutableList(); fill[p] = 0
                    s = s.copy(at = at, open = open, fill = fill, cleared = s.cleared + 1, points = s.points + 50); out += ScrewJamHappening(ScrewJamEvent.CLOSE, slot = p, count = colour); again = true
                }
                if (s.open[p] < 0 && s.next < s.boxes.size) {
                    val open = s.open.toMutableList(); open[p] = s.next; s = s.copy(open = open, next = s.next + 1); out += ScrewJamHappening(ScrewJamEvent.ARRIVE, slot = p, count = s.boxes[open[p]])
                    val colour = s.boxes[open[p]]; val spare = s.spare.toMutableList(); val at = s.at.toMutableList(); val fill = s.fill.toMutableList()
                    for (id in s.spare) if (fill[p] < 3 && s.screws[id].colour == colour) { spare.remove(id); at[id] = 10 + p; fill[p]++; out += ScrewJamHappening(ScrewJamEvent.HOP, id, slot = p, toBox = true, count = s.spare.indexOf(id)) }
                    s = s.copy(spare = spare, at = at, fill = fill); again = true
                }
            }
        }
        return s
    }
    // ==================== MAKING A LEVEL ====================

    private val SHAPES = listOf(floatArrayOf(4f, 1.1f), floatArrayOf(5f, 1.1f), floatArrayOf(1.1f, 4f), floatArrayOf(1.1f, 5f), floatArrayOf(2.6f, 2.6f), floatArrayOf(3.2f, 2.2f),
        floatArrayOf(2.2f, 3.2f), floatArrayOf(6f, 1.3f), floatArrayOf(3.6f, 3.6f), floatArrayOf(2.8f, 2.8f), floatArrayOf(4.2f, 2f))

    fun new(level: Int, endless: Boolean, seed: Int, round: Int = 1, points: Int = 0, cleared: Int = 0): ScrewJamState {
        val lv = if (endless) min(40, 2 + round * 2) else level
        val sp = spec(lv); val base = if (endless) seed * 7919 + round * 131 else level * 104_729 + 17
        var best: ScrewJamState? = null; var bestRate = 2f; var tried = 0
        for (attempt in 0 until 400) {
            val rng = Random(base + attempt * 31)
            val made = build(sp, rng) ?: continue
            val (plates, screws0) = made
            val order = witness(plates, screws0, rng, min(.75f, sp.mix / 12f)) ?: continue
            val (colours, boxes) = paint(order.size, sp, rng)
            val screws = screws0.map { sc -> sc.copy(colour = colours[order.indexOf(sc.id)]) }
            val s = ScrewJamState(lv, endless, seed, round, plates, screws, List(screws.size) { 0 }, boxes, List(OPEN) { -1 }, List(OPEN) { 0 }, 0, emptyList(), sp.cap, points = points, cleared = cleared)
            val ready = settle(s, ArrayList())
            // The witness order must fit the spare slots: that proves the board can be cleared.
            if (spareNeed(ready, order) > sp.cap - (if (lv <= 2) 3 else if (lv == 3) 2 else 0)) continue
            if (sp.target >= 1f) return ready.copy(level = level)
            // Then pick boards where hasty, random tapping often runs out of spare slots.
            val rate = randomWins(ready, base + attempt, 12)
            if (rate <= sp.target) return ready.copy(level = level)
            if (rate < bestRate) { best = ready; bestRate = rate }
            if (++tried >= 40) break
        }
        return best?.copy(level = level) ?: error("no screw level for $level")
    }

    /** Endless: the next, slightly busier board after one is cleared. */
    fun nextRound(s: ScrewJamState) = new(s.level, true, s.seed, s.round + 1, s.points + 200, s.cleared).copy(moves = s.moves, undos = s.undos, hints = s.hints)

    /** Lays the plates from the bottom up, each on the plates it overlaps, and drills their screw holes. */
    private fun build(sp: Spec, rng: Random): Pair<List<ScrewJamPlate>, List<ScrewJamScrew>>? {
        val plates = ArrayList<ScrewJamPlate>(); val screws = ArrayList<ScrewJamScrew>()
        var tries = 0
        while (plates.size < sp.plates && tries++ < 600) {
            val sh = SHAPES[rng.nextInt(SHAPES.size)]; val w = sh[0]; val h = sh[1]; val round = w == h && w <= 2.8f && rng.nextBoolean()
            val x = snap(rng.nextFloat() * (W - .4f - w) + .2f); val y = snap(rng.nextFloat() * (H - .4f - h) + .2f)
            val probe = ScrewJamPlate(plates.size, 0, x, y, w, h, round, rng.nextInt(4))
            val under = plates.filter { it.overlaps(probe) }
            if (plates.size >= 2 && under.isEmpty()) continue
            val layer = (under.maxOfOrNull { it.layer } ?: 0) + 1; if (layer > sp.layers) continue
            val plate = probe.copy(layer = layer)
            val holes = holes(plate)
            if (holes.any { (hx, hy) -> screws.any { hypot(it.x - hx, it.y - hy) < .8f } }) continue
            plates += plate; for ((hx, hy) in holes) screws += ScrewJamScrew(screws.size, plate.id, hx, hy, 0)
        }
        if (plates.size < sp.plates) return null
        // Make the count of screws a multiple of three by taking spare corner screws away.
        var extra = screws.size % 3
        while (extra > 0) { val p = plates.shuffled(rng).firstOrNull { pl -> screws.count { it.plate == pl.id } >= 3 } ?: return null
            val drop = screws.filter { it.plate == p.id }.last(); screws.remove(drop); extra-- }
        // Centre the whole pile on the board so a small level does not sit in one corner.
        val dx = snap((W - plates.maxOf { it.x + it.w } - plates.minOf { it.x }) / 2f); val dy = snap((H - plates.maxOf { it.y + it.h } - plates.minOf { it.y }) / 2f)
        return plates.map { it.copy(x = it.x + dx, y = it.y + dy) } to screws.mapIndexed { i, s -> s.copy(id = i, x = s.x + dx, y = s.y + dy) }
    }
    private fun snap(v: Float) = (v * 2).roundToInt() / 2f
    private fun holes(p: ScrewJamPlate): List<Pair<Float, Float>> {
        val i = .5f
        return when {
            p.round -> listOf(p.cx - p.w * .26f to p.cy, p.cx + p.w * .26f to p.cy)
            p.w >= p.h * 2 -> if (p.w >= 5.5f) listOf(p.x + i to p.cy, p.cx to p.cy, p.x + p.w - i to p.cy) else listOf(p.x + i to p.cy, p.x + p.w - i to p.cy)
            p.h >= p.w * 2 -> if (p.h >= 5.5f) listOf(p.cx to p.y + i, p.cx to p.cy, p.cx to p.y + p.h - i) else listOf(p.cx to p.y + i, p.cx to p.y + p.h - i)
            else -> listOf(p.x + i to p.y + i, p.x + p.w - i to p.y + i, p.x + i to p.y + p.h - i, p.x + p.w - i to p.y + p.h - i)
        }
    }

    /** A random order to take every screw out in which each screw is free when its turn comes. */
    private fun witness(plates: List<ScrewJamPlate>, screws: List<ScrewJamScrew>, rng: Random, deep: Float = 0f): List<Int>? {
        val done = BooleanArray(screws.size); val order = ArrayList<Int>()
        fun gone(p: Int) = screws.none { it.plate == p && !done[it.id] }
        fun free(sc: ScrewJamScrew) = !done[sc.id] && plates.none { it.layer > plates[sc.plate].layer && !gone(it.id) && it.over(sc.x, sc.y) }
        while (order.size < screws.size) {
            val ready = screws.filter { free(it) }; if (ready.isEmpty()) return null
            // Mostly finish a plate already started, so plates fall now and then rather than all at the end.
            val started = ready.filter { r -> screws.any { it.plate == r.plate && done[it.id] } }
            // On harder levels it often reaches for the deepest free screw first, so the screws lying on top, the ones a
            // hasty player grabs, belong to boxes that come much later.
            val low = ready.minOf { plates[it.plate].layer }
            val pick = if (rng.nextFloat() < deep) ready.filter { plates[it.plate].layer == low }.let { it[rng.nextInt(it.size)] }
                else if (started.isNotEmpty() && rng.nextFloat() < .55f) started[rng.nextInt(started.size)] else ready[rng.nextInt(ready.size)]
            done[pick.id] = true; order += pick.id
        }
        return order
    }

    /** Colours along the witness order: three at a time for each box, then a little mixing between neighbours. */
    private fun paint(n: Int, sp: Spec, rng: Random): Pair<List<Int>, List<Int>> {
        val boxes = n / 3; val pal = (1..COLOURS).shuffled(rng).take(sp.colours)
        val boxColour = IntArray(boxes) { pal[if (it < pal.size) it else rng.nextInt(pal.size)] }
        val slots = ArrayList<Int>(); for (b in 0 until boxes) repeat(3) { slots += boxColour[b] }
        // Shuffle within each pair of boxes (both are open together), then swap a few across pairs for spice.
        for (w in 0 until boxes step OPEN) { val from = w * 3; val to = min(n, from + 3 * (OPEN + (if (sp.mix >= 4) 1 else 0) + sp.wide)); val part = slots.subList(from, to).shuffled(rng); for (k in part.indices) slots[from + k] = part[k] }
        repeat(sp.mix) { val a = rng.nextInt(n); val b = (a + 3 + rng.nextInt(sp.reach)).coerceAtMost(n - 1); val t = slots[a]; slots[a] = slots[b]; slots[b] = t }
        return slots to boxColour.toList()
    }

    /** How often tapping screws at random clears the board, out of [n] tries. */
    private fun randomWins(s0: ScrewJamState, seed: Int, n: Int): Float {
        var wins = 0
        for (k in 0 until n) { val rng = Random(seed * 13 + k); var s = s0; var guard = 0
            while (!done(s) && guard++ < 2000) { val ok = s.screws.filter { free(s, it.id) }; if (ok.isEmpty()) break; s = tap(s, ok[rng.nextInt(ok.size)].id, ArrayList()) }
            if (clear(s)) wins++ }
        return wins / n.toFloat()
    }

    /** The most spare slots the witness order ever needs. */
    private fun spareNeed(s0: ScrewJamState, order: List<Int>): Int {
        var s = s0.copy(cap = 99); var most = 0
        for (id in order) { s = tap(s, id, ArrayList()); most = max(most, s.spare.size) }
        return if (clear(s)) most else 99
    }

    // ==================== HINT ====================

    /** A screw to take that still lets the whole board be cleared, or a sensible one if none is found in time. */
    fun hint(s: ScrewJamState): Int? {
        val seen = HashSet<List<Int>>(); var budget = 30_000
        fun solve(st: ScrewJamState): Boolean {
            if (clear(st)) return true
            if (stuck(st) || budget-- <= 0) return false
            if (!seen.add(st.at)) return false
            for (id in order(st)) { val n = tap(st, id, ArrayList()); if (n.moves > st.moves && solve(n)) return true }
            return false
        }
        for (id in order(s)) { val n = tap(s, id, ArrayList()); if (n.moves > s.moves && (clear(n) || solve(n))) return id; if (budget <= 0) break }
        return order(s).firstOrNull()
    }
    /** Free screws, those that fit an open box first, then those on plates closest to falling. */
    private fun order(s: ScrewJamState): List<Int> = s.screws.filter { free(s, it.id) }.sortedWith(compareBy({ if (boxFor(s, it.colour) >= 0) 0 else 1 }, { s.screws.count { o -> o.plate == it.plate && s.at[o.id] == 0 } })).map { it.id }

    /** Just for tests: how far apart two numbers are. */
    internal fun near(a: Float, b: Float) = abs(a - b) < .01f
}
