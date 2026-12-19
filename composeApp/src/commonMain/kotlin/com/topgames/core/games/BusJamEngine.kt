package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.min
import kotlin.random.Random

/**
 * Bus Jam: a car park packed with coloured cars and buses, and a queue of people at the top, each waiting for a ride in
 * their own colour. Tap a vehicle: if nothing stands in front of it, it drives out of the car park and parks in a free
 * bay at the stop. People at the front of the queue get on the first parked vehicle of their colour; a full vehicle
 * drives away and frees its bay. If every bay is taken and the person at the front has no ride, the level is lost.
 * Every level is made backwards from a way to clear it, so it can always be solved.
 * Grid: [BusJamState.w] by [BusJamState.h] cells, x to the right, y down. A vehicle's (x, y) is its rearmost cell and it
 * reaches [BusJamCar.len] cells along its [BusJamCar.dir] (0 up, 1 right, 2 down, 3 left).
 */
@Serializable data class BusJamCar(val id: Int, val colour: Int, val x: Int, val y: Int, val len: Int, val dir: Int) {
    val dx get() = BusJamRules.DX[dir]
    val dy get() = BusJamRules.DY[dir]
    val seats get() = len * 2
    fun covers(cx: Int, cy: Int): Boolean { for (k in 0 until len) if (x + dx * k == cx && y + dy * k == cy) return true; return false }
}

@Serializable data class BusJamState(
    val level: Int = 1, val endless: Boolean = false, val seed: Int = 1, val round: Int = 1,
    val w: Int = 4, val h: Int = 5, val cars: List<BusJamCar> = emptyList(),
    /** Per vehicle: 0 in the car park, 1 parked at the stop, 2 gone. */
    val place: List<Int> = emptyList(),
    /** Per vehicle: the order it reached the stop (people fill the earliest first). */
    val entered: List<Int> = emptyList(),
    /** Per vehicle: people on board. */
    val aboard: List<Int> = emptyList(),
    /** Which vehicle stands in each bay, or -1. */
    val bays: List<Int> = emptyList(),
    /** The colour of every person in the queue, front first. */
    val queue: List<Int> = emptyList(),
    /** How many people from the front have got on. */
    val served: Int = 0,
    val moves: Int = 0, val undos: Int = 0, val hints: Int = 0, val points: Int = 0, val cleared: Int = 0
) {
    val isUsable get() = level >= 1 && w in 3..9 && h in 3..11 && cars.isNotEmpty() && place.size == cars.size && entered.size == cars.size && aboard.size == cars.size &&
        bays.size in 3..7 && served in 0..queue.size && (endless || served < queue.size) && queue.size == cars.sumOf { it.seats } && !BusJamRules.stuck(this)
}

enum class BusJamEvent { MOVE, BUMP, BOARD, LEAVE, WON, LOST, ROUND }
class BusJamHappening(val event: BusJamEvent, val car: Int = -1, val bay: Int = -1, val at: Int = 0, val count: Int = 0)

object BusJamRules {
    val DX = intArrayOf(0, 1, 0, -1); val DY = intArrayOf(-1, 0, 1, 0)
    const val COLOURS = 6

    class Spec(val w: Int, val h: Int, val cars: Int, val colours: Int, val bays: Int, val cap: Int, val longs: Float)

    fun spec(level: Int): Spec = when {
        level <= 1 -> Spec(4, 5, 5, 3, 5, 2, .2f)
        level == 2 -> Spec(5, 5, 7, 3, 5, 2, .25f)
        level == 3 -> Spec(5, 6, 9, 4, 5, 3, .3f)
        level <= 6 -> Spec(6, 7, 9 + level, 4, 5, 3, .35f)
        level <= 12 -> Spec(6, 8, 10 + level / 2 + 2, 5, 5, 4, .4f)
        level <= 24 -> Spec(7, 8, 17 + (level - 12) / 4, 5, 5, 4, .45f)
        else -> Spec(7, 9, min(24, 19 + (level - 24) / 6), 6, 5, 4, .45f)
    }

    fun stars(s: BusJamState) = 3 - min(2, s.undos + s.hints)

    /** The first vehicle in [c]'s way to the edge, and how many free cells lie before it (or -1 if the way is clear). */
    fun blocker(s: BusJamState, c: BusJamCar): Pair<Int, Int> {
        var fx = c.x + c.dx * (c.len - 1); var fy = c.y + c.dy * (c.len - 1); var free = 0
        while (true) { fx += c.dx; fy += c.dy; if (fx !in 0 until s.w || fy !in 0 until s.h) return -1 to free
            for (o in s.cars) if (o.id != c.id && s.place[o.id] == 0 && o.covers(fx, fy)) return o.id to free
            free++ }
    }

    fun canGo(s: BusJamState, id: Int) = s.place[id] == 0 && blocker(s, s.cars[id]).first < 0

    /** Every bay taken and the person at the front has no ride: nothing can happen any more. */
    fun stuck(s: BusJamState): Boolean {
        if (s.served >= s.queue.size || s.bays.any { it < 0 }) return false
        val want = s.queue[s.served]; return s.bays.none { b -> b >= 0 && s.cars[b].colour == want && s.aboard[b] < s.cars[b].seats }
    }

    fun new(level: Int, endless: Boolean, seed: Int, round: Int = 1, points: Int = 0, cleared: Int = 0): BusJamState {
        val stage = if (endless) round else level
        val usable = when { stage <= 2 -> 3; stage <= 5 -> 4; else -> 5 }
        val layout = if (endless) spec(min(30, 2 + round * 2)) else spec(level)
        val sp = Spec(layout.w, layout.h, layout.cars, layout.colours, usable, min(layout.cap, usable), layout.longs)
        val rng = Random(if (endless) seed * 7919L + round * 104729L else level * 7919L + 13)
        var best: List<BusJamCar> = emptyList()
        // Prefer a mix of orientations, with at least one meaningful blocking decision.
        // Keep the construction order intact, since the passenger queue depends on it.
        fun quality(cars: List<BusJamCar>): Int {
            val directions = cars.map { it.dir }.distinct().size
            val blockers = cars.count { a -> cars.any { b ->
                b.id != a.id && (a.len until maxOf(sp.w, sp.h)).any { step ->
                    b.covers(a.x + a.dx * step, a.y + a.dy * step)
                }
            } }
            return cars.size * 100 + directions * 4 + min(blockers, 3)
        }
        var score = -1
        for (t in 0 until 30) {
            val cars = lay(sp, rng)
            val q = quality(cars)
            if (q > score) { best = cars; score = q }
            if (score >= sp.cars * 100 + 17) break
        }
        // Colours: every colour at least once, the rest at random.
        val set = (1..COLOURS).shuffled(rng).take(sp.colours)
        val colours = best.indices.map { if (it < set.size) set[it] else set[rng.nextInt(set.size)] }.shuffled(rng)
        val cars = best.mapIndexed { i, c -> c.copy(id = i, colour = colours[i]) }
        // Vehicles leave in the reverse of the order they were laid, so that order always works; the queue is made from it.
        val order = cars.indices.reversed().toList()
        val queue = ArrayList<Int>(); val active = ArrayList<IntArray>(); var k = 0
        while (k < order.size || active.isNotEmpty()) {
            if (k < order.size && active.size < sp.cap && (active.isEmpty() || rng.nextFloat() < .42f)) { val c = cars[order[k++]]; active += intArrayOf(c.id, c.seats) }
            else { val pick = active[rng.nextInt(active.size)]; val colour = cars[pick[0]].colour; val first = active.first { cars[it[0]].colour == colour }
                queue += colour; first[1]--; if (first[1] == 0) active.remove(first) }
        }
        return BusJamState(level, endless, seed, round, sp.w, sp.h, cars, List(cars.size) { 0 }, List(cars.size) { -1 }, List(cars.size) { 0 }, List(sp.bays) { -1 }, queue, 0, points = points, cleared = cleared)
    }

    /** Lays vehicles one by one; each new one must have a clear way out past the ones already there. */
    private fun lay(sp: Spec, rng: Random): List<BusJamCar> {
        val cars = ArrayList<BusJamCar>(); val taken = Array(sp.h) { BooleanArray(sp.w) }
        var tries = 0
        while (cars.size < sp.cars && tries++ < 6000) {
            val len = if (rng.nextFloat() < sp.longs) 3 else 2; val dir = rng.nextInt(4); val dx = DX[dir]; val dy = DY[dir]
            val x = rng.nextInt(sp.w); val y = rng.nextInt(sp.h)
            var ok = true
            for (j in 0 until len) { val cx = x + dx * j; val cy = y + dy * j; if (cx !in 0 until sp.w || cy !in 0 until sp.h || taken[cy][cx]) { ok = false; break } }
            if (!ok) continue
            var fx = x + dx * (len - 1) + dx; var fy = y + dy * (len - 1) + dy
            while (fx in 0 until sp.w && fy in 0 until sp.h) { if (taken[fy][fx]) { ok = false; break }; fx += dx; fy += dy }
            if (!ok) continue
            // A vehicle that faces the edge right beside it is too easy; let most of them have a little way to go.
            if (cars.size > 2 && rng.nextFloat() < .5f && (x + dx * len !in 0 until sp.w || y + dy * len !in 0 until sp.h)) continue
            for (j in 0 until len) taken[y + dy * j][x + dx * j] = true
            cars += BusJamCar(cars.size, 1, x, y, len, dir)
        }
        return cars
    }

    private const val PERSON_POINTS = 10
    private const val BUS_POINTS = 50

    /** Reconstruct the current park only, in the original departure order.
     * No history is needed in the save file. Prior Endless parks keep their points. */
    fun undoHistory(s: BusJamState): List<BusJamState> {
        val moves = s.cars.indices.filter { s.place[it] != 0 }.sortedBy { s.entered[it] }
        if (moves.isEmpty() || moves.size > s.moves) return emptyList()
        val gone = s.place.count { it == 2 }
        var board = s.copy(
            place = List(s.cars.size) { 0 }, entered = List(s.cars.size) { -1 },
            aboard = List(s.cars.size) { 0 }, bays = List(s.bays.size) { -1 }, served = 0,
            moves = s.moves - moves.size, points = s.points - s.served * PERSON_POINTS - gone * BUS_POINTS,
            cleared = s.cleared - gone
        )
        val history = ArrayList<BusJamState>(moves.size)
        for (id in moves) {
            history += board
            board = tap(board, id, ArrayList())
        }
        return if (board == s) history else emptyList()
    }

    /** Drives vehicle [id] to the stop if it can. Gives the new state and what happened. */
    fun tap(s: BusJamState, id: Int, out: MutableList<BusJamHappening>): BusJamState {
        if (id !in s.cars.indices || s.place[id] != 0 || done(s)) return s
        val (block, free) = blocker(s, s.cars[id])
        if (block >= 0) { out += BusJamHappening(BusJamEvent.BUMP, id, at = free, count = block); return s }
        val bay = s.bays.indexOf(-1); if (bay < 0) return s
        val place = s.place.toMutableList(); place[id] = 1
        val entered = s.entered.toMutableList(); entered[id] = s.moves
        val bays = s.bays.toMutableList(); bays[bay] = id
        out += BusJamHappening(BusJamEvent.MOVE, id, bay)
        return board(s.copy(place = place, entered = entered, bays = bays, moves = s.moves + 1), out)
    }

    /** People at the front get on while their ride is parked; full vehicles leave. */
    fun board(s0: BusJamState, out: MutableList<BusJamHappening>): BusJamState {
        val place = s0.place.toMutableList(); val aboard = s0.aboard.toMutableList(); val bays = s0.bays.toMutableList()
        var served = s0.served; var points = s0.points; var cleared = s0.cleared
        while (served < s0.queue.size) {
            val want = s0.queue[served]
            val ride = bays.filter { it >= 0 && s0.cars[it].colour == want && aboard[it] < s0.cars[it].seats }.minByOrNull { s0.entered[it] } ?: break
            aboard[ride]++; out += BusJamHappening(BusJamEvent.BOARD, ride, bays.indexOf(ride), served, aboard[ride]); served++; points += PERSON_POINTS
            if (aboard[ride] == s0.cars[ride].seats) { val b = bays.indexOf(ride); bays[b] = -1; place[ride] = 2; cleared++; points += BUS_POINTS; out += BusJamHappening(BusJamEvent.LEAVE, ride, b) }
        }
        var s = s0.copy(place = place, aboard = aboard, bays = bays, served = served, points = points, cleared = cleared)
        if (served >= s.queue.size) {
            if (s.endless) out += BusJamHappening(BusJamEvent.ROUND, count = s.round)
            else { s = s.copy(points = s.points + 300 + 100 * stars(s)); out += BusJamHappening(BusJamEvent.WON, count = s.points) }
        } else if (stuck(s)) out += BusJamHappening(BusJamEvent.LOST, count = s.points)
        return s
    }

    /** Endless: the next, slightly fuller car park after one is cleared. */
    fun nextRound(s: BusJamState) = new(s.level, true, s.seed, s.round + 1, s.points + 200, s.cleared).copy(moves = s.moves, undos = s.undos, hints = s.hints)

    fun done(s: BusJamState) = s.served >= s.queue.size || stuck(s)

    /** A vehicle to tap that still lets the whole car park be cleared, or any vehicle that can move if none is found in time. */
    fun hint(s: BusJamState): Int? {
        val seen = HashSet<String>(); var budget = 40_000
        fun solve(st: BusJamState): Boolean {
            if (st.served >= st.queue.size) return true
            if (stuck(st) || budget-- <= 0) return false
            if (!seen.add(st.place.toString() + st.aboard.toString())) return false
            for (id in order(st)) { val n = tap(st, id, ArrayList()); if (n !== st && n.moves > st.moves && solve(n)) return true }
            return false
        }
        for (id in order(s)) { val n = tap(s, id, ArrayList()); if (n.moves > s.moves && (n.served >= n.queue.size || solve(n))) return id; if (budget <= 0) break }
        return order(s).firstOrNull()
    }

    /** Vehicles that can drive out now, the ones wanted soonest first. */
    private fun order(s: BusJamState): List<Int> {
        val soon = HashMap<Int, Int>(); for (i in s.served until s.queue.size) soon.getOrPut(s.queue[i]) { i }
        return s.cars.indices.filter { canGo(s, it) }.sortedBy { soon[s.cars[it].colour] ?: Int.MAX_VALUE }
    }
}
