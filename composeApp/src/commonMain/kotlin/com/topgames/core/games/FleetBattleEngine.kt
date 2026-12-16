package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

/**
 * Fleet Battle on a 10 by 10 sea. Side 0 is the person at the bottom, side 1 the computer (or a friend).
 * A ship is stored as its first cell * 2 + 1 when it lies down the sea (vertical). Shots alternate; [shots] holds the cells fired at, in order.
 */
@Serializable
data class FleetBattleState(
    val level: Int,
    val seed: Int = 1,
    val fleets: List<List<Int>> = listOf(emptyList(), emptyList()),
    /** Which side is still placing its ships: 0 or 1, or -1 once the battle is on. */
    val placing: Int = 0,
    val first: Int = 0,
    val shots: List<Int> = emptyList(),
    val helps: Int = 0,
    val tally: Tally = Tally(),
    val strength: Int = level,
    val endless: Boolean = false,
    val friend: Boolean = false
)

/** What is known on one side's sea: 0 not fired at, 1 a miss, 2 a hit, 3 part of a sunk ship. */
class FleetBattleSea(val ships: List<Int>) {
    val marks = IntArray(100)
    val sunk = BooleanArray(ships.size)
    val shipAt = IntArray(100) { -1 }.also { a -> ships.forEachIndexed { i, code -> for (c in FleetBattle.cells(i, code)) a[c] = i } }
    /** Fires at [c]: 1 miss, 2 hit, 3 hit and sunk. */
    fun fire(c: Int): Int {
        val i = shipAt[c]; if (i < 0) { marks[c] = 1; return 1 }
        marks[c] = 2; val cells = FleetBattle.cells(i, ships[i])
        if (cells.all { marks[it] >= 2 }) { sunk[i] = true; for (x in cells) marks[x] = 3; return 3 }
        return 2
    }
    val allSunk get() = sunk.all { it }
}

object FleetBattle {
    val SIZES = listOf(5, 4, 3, 3, 2)
    val NAMES = listOf("carrier", "battleship", "cruiser", "submarine", "destroyer")
    fun cells(i: Int, code: Int): List<Int> { val c = code / 2; val v = code % 2 == 1; return (0 until SIZES[i]).map { k -> if (v) c + k * 10 else c + k } }
    fun fits(i: Int, code: Int): Boolean { val c = code / 2; val v = code % 2 == 1; val x = c % 10; val y = c / 10; return c in 0..99 && if (v) y + SIZES[i] <= 10 else x + SIZES[i] <= 10 }
    /** A fleet is good when every ship is on the sea and no two overlap. */
    fun valid(fleet: List<Int>): Boolean { if (fleet.size != SIZES.size) return false; val used = HashSet<Int>(); fleet.forEachIndexed { i, code -> if (!fits(i, code)) return false; for (c in cells(i, code)) if (!used.add(c)) return false }; return true }
    /** Ships placed at random, never touching each other. */
    fun randomFleet(rng: Random): List<Int> {
        while (true) {
            val used = BooleanArray(100); val out = ArrayList<Int>(); var ok = true
            for (i in SIZES.indices) {
                val choices = (0 until 200).filter { code -> fits(i, code) && cells(i, code).all { c -> !used[c] && neighbours8(c).none { used[it] } } }
                if (choices.isEmpty()) { ok = false; break }
                val code = choices[rng.nextInt(choices.size)]; out += code; for (c in cells(i, code)) used[c] = true
            }
            if (ok) return out
        }
    }
    fun neighbours4(c: Int) = buildList { val x = c % 10; val y = c / 10; if (x > 0) add(c - 1); if (x < 9) add(c + 1); if (y > 0) add(c - 10); if (y < 9) add(c + 10) }
    fun neighbours8(c: Int) = buildList { val x = c % 10; val y = c / 10; for (dy in -1..1) for (dx in -1..1) if ((dx != 0 || dy != 0) && x + dx in 0..9 && y + dy in 0..9) add(c + dx + dy * 10) }

    /** Both seas with every shot so far; [turn] is the side to fire next, [winner] -1 while the battle goes on. */
    class Battle(val seas: List<FleetBattleSea>, var turn: Int, var winner: Int, val results: List<Int>)
    fun battle(s: FleetBattleState): Battle {
        val seas = listOf(FleetBattleSea(s.fleets[0]), FleetBattleSea(s.fleets[1])); var turn = s.first; var winner = -1; val results = ArrayList<Int>()
        for (c in s.shots) { val target = seas[1 - turn]; results += target.fire(c); if (target.allSunk) { winner = turn; break }; turn = 1 - turn }
        return Battle(seas, turn, winner, results)
    }
    /** Who fired each shot. */
    fun shooters(s: FleetBattleState) = s.shots.indices.map { if (it % 2 == 0) s.first else 1 - s.first }

    // ==================== THE COMPUTER ====================

    /** How many ways the ships still afloat could lie over each cell, given what the shooter knows. Hits not yet sunk weigh heavily. */
    fun density(sea: FleetBattleSea, hitWeight: Int = 30): IntArray {
        val d = IntArray(100); val open = sea.marks
        for (i in SIZES.indices) { if (sea.sunk[i]) continue
            for (code in 0 until 200) { if (!fits(i, code)) continue; val cs = cells(i, code); if (cs.any { open[it] == 1 || open[it] == 3 }) continue
                val hits = cs.count { open[it] == 2 }; val w = if (hits > 0) hitWeight * hits * hits else 1; for (c in cs) if (open[c] == 0) d[c] += w } }
        return d
    }
    class Plan(val careless: Float, val follow: Float, val parity: Boolean, val density: Boolean, val slack: Float)
    fun plan(level: Int) = Plan(
        careless = rise(level, 1 to .75f, 3 to .5f, 6 to .22f, 9 to .06f, 11 to 0f),
        follow = rise(level, 1 to .45f, 4 to .8f, 7 to 1f),
        parity = level >= 5,
        density = level >= 9,
        slack = rise(level, 9 to .8f, 13 to .6f, 19 to .38f, 25 to .16f, 32 to 0f)
    )
    /** The computer's shot at [sea]. A beginner fires anywhere and sometimes chases a hit; then it hunts on a checkerboard and follows a line of hits; higher up it weighs every way the hidden ships could lie. */
    fun think(sea: FleetBattleSea, strength: Int, salt: Int): Int {
        val p = plan(strength); val rng = Random(salt); val free = (0 until 100).filter { sea.marks[it] == 0 }
        if (free.size <= 1) return free.firstOrNull() ?: 0
        val hits = (0 until 100).filter { sea.marks[it] == 2 }
        if (rng.nextFloat() < p.careless && (hits.isEmpty() || rng.nextFloat() > p.follow)) return free[rng.nextInt(free.size)]
        if (p.density) {
            val d = density(sea); val best = free.maxOf { d[it] }; val slack = if (hits.isEmpty()) p.slack else 0f; val pool = free.filter { d[it] >= best * (1 - slack) && d[it] > 0 }.let { pool -> if (p.parity && hits.isEmpty()) pool.filter { (it % 10 + it / 10) % 2 == 0 }.ifEmpty { pool } else pool }
            return pool.ifEmpty { free }.let { it[rng.nextInt(it.size)] }
        }
        if (hits.isNotEmpty() && rng.nextFloat() < p.follow) {
            // Follow a line of hits if there is one, else try round the hit.
            for (h in hits.shuffled(rng)) { for (dir in listOf(1, 10)) { val line = hits.filter { it == h || (dir == 1 && it / 10 == h / 10) || (dir == 10 && it % 10 == h % 10) }
                if (line.size >= 2) { val lo = line.min(); val hi = line.max(); val ends = listOf(lo - dir, hi + dir).filter { it in 0..99 && sea.marks[it] == 0 && (dir == 10 || it / 10 == h / 10) }; if (ends.isNotEmpty()) return ends[rng.nextInt(ends.size)] } } }
            val around = hits.flatMap { neighbours4(it) }.filter { sea.marks[it] == 0 }; if (around.isNotEmpty()) return around[rng.nextInt(around.size)]
        }
        val pool = if (p.parity) free.filter { (it % 10 + it / 10) % 2 == 0 }.ifEmpty { free } else free
        return pool[rng.nextInt(pool.size)]
    }
    fun think(s: FleetBattleState, strength: Int = s.strength): Int { val b = battle(s); return think(b.seas[1 - b.turn], strength, s.seed * 7919 + s.shots.size * 104729) }
    fun hint(s: FleetBattleState): Int { val b = battle(s); return think(b.seas[1 - b.turn], 40, s.seed + s.shots.size) }

    fun fire(s: FleetBattleState, c: Int) = s.copy(shots = s.shots + c)
    /** Takes back the person's last shot and the reply to it. */
    fun undo(s: FleetBattleState): FleetBattleState {
        if (s.friend) return s
        val who = shooters(s); val i = who.lastIndexOf(0); return if (i < 0) s else s.copy(shots = s.shots.take(i), helps = s.helps + 1)
    }
    fun canUndo(s: FleetBattleState) = !s.friend && s.placing < 0 && shooters(s).contains(0) && battle(s).winner < 0

    fun new(level: Int, seed: Int, endless: Boolean = false, friend: Boolean = false, strength: Int = level): FleetBattleState {
        val rng = Random(seed); val mine = randomFleet(rng); val theirs = randomFleet(rng)
        return FleetBattleState(level, seed, listOf(mine, if (friend) randomFleet(rng) else theirs), placing = 0, first = if (friend) 0 else if (level % 2 == 1 || level == 2) 0 else 1, endless = endless, friend = friend, strength = strength)
    }
    fun stars(s: FleetBattleState) = when { s.helps == 0 -> 3; s.helps <= 2 -> 2; else -> 1 }
    fun score(s: FleetBattleState, level: Int = s.level): Int { val mine = shooters(s).count { it == 0 }; return 120 + level * 40 + (100 - mine).coerceAtLeast(0) * 3 - s.helps.coerceAtMost(8) * 15 }
}
