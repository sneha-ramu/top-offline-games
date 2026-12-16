package com.topgames.core.games

import kotlinx.serialization.Serializable

enum class TilesPhase { SETUP, PLAY, OVER }

/**
 * Tile rummy: 106 tiles, numbers 1 to 13 in four colours, twice, and two jokers (ids 104 and 105).
 * A tile id is `copy * 52 + colour * 13 + number - 1`. Player 0 is you. [table] is the sets on the table.
 * During your turn you move tiles freely; [startTable] and [startRack] are how the turn began, for Undo and for checking.
 */
@Serializable
data class TilesState(
    val level: Int, val endless: Boolean = false, val luck: Long, val players: Int = 2,
    val racks: List<List<Int>> = emptyList(), val pool: List<Int> = emptyList(), val table: List<List<Int>> = emptyList(), val turn: Int = 0,
    val phase: TilesPhase = TilesPhase.SETUP, val opened: List<Boolean> = emptyList(), val startTable: List<List<Int>> = emptyList(), val startRack: List<Int> = emptyList(),
    val passes: Int = 0, val scores: List<Int> = emptyList(), val gained: List<Int> = emptyList(), val winner: Int = -1, val round: Int = 0,
    val roundsWon: Int = 0, val lastPlayed: List<Int> = emptyList(), val hints: Int = 0, val step: Int = 0
)

object Tiles {
    const val RACK = 14; const val OPENING = 30; const val JOKER_COST = 30
    fun joker(t: Int) = t >= 104
    fun colour(t: Int) = t % 52 / 13
    fun number(t: Int) = t % 13 + 1
    fun rounds(level: Int) = if (level <= 3) 2 else 3
    fun seats(level: Int) = if (level <= 2) 2 else if (level <= 6) 3 else 4

    /** A run of one colour in a row, or a group of one number in different colours; jokers fill in. Returns the value laid, or -1. */
    fun value(set: List<Int>): Int {
        if (set.size < 3) return -1
        val nat = set.filter { !joker(it) }; val j = set.size - nat.size
        if (nat.isEmpty()) return -1
        // Group.
        if (set.size <= 4 && nat.all { number(it) == number(nat[0]) } && nat.map { colour(it) }.toSet().size == nat.size) return number(nat[0]) * set.size
        // Run.
        if (nat.any { colour(it) != colour(nat[0]) }) return -1
        val ns = nat.map { number(it) }.sorted(); if (ns.toSet().size != ns.size) return -1
        val span = ns.last() - ns.first() + 1; if (span > set.size || set.size > 13) return -1
        val gaps = span - ns.size; if (gaps > j) return -1
        // Spare jokers go on the high end of a run when there is room, which is worth the most.
        val start = minOf(ns.first(), 14 - set.size)
        return (start until start + set.size).sum()
    }
    fun valid(set: List<Int>) = value(set) >= 0
    fun isRun(set: List<Int>): Boolean { val nat = set.filter { !joker(it) }; return nat.size >= 2 && nat.map { number(it) }.toSet().size == nat.size && nat.all { colour(it) == colour(nat[0]) } || nat.size < 2 && set.size > 4 }

    /** A set in reading order: a run low to high with jokers in its gaps, a group by colour. */
    fun sortSet(set: List<Int>): List<Int> {
        val nat = set.filter { !joker(it) }; val js = set.filter { joker(it) }.toMutableList()
        if (nat.isEmpty()) return set
        if (valid(set) && isRun(set) && !(set.size <= 4 && nat.all { number(it) == number(nat[0]) })) {
            val byN = nat.associateBy { number(it) }; val ns = byN.keys.sorted(); val start = minOf(ns.first(), 14 - set.size)
            return (start until start + set.size).map { byN[it] ?: js.removeAt(0) }
        }
        if (nat.all { colour(it) == colour(nat[0]) } && nat.map { number(it) }.toSet().size == nat.size) return nat.sortedBy { number(it) } + js
        return nat.sortedWith(compareBy({ number(it) }, { colour(it) })) + js
    }
    fun rackValue(r: List<Int>) = r.sumOf { if (joker(it)) JOKER_COST else number(it) }
    fun sortRack(r: List<Int>, byNumber: Boolean = false) = if (byNumber) r.sortedWith(compareBy({ if (joker(it)) 99 else number(it) }, { colour(it) })) else r.sortedWith(compareBy({ if (joker(it)) 9 else colour(it) }, { number(it) }))

    fun new(level: Int, endless: Boolean = false, luck: Long) = TilesState(level, endless, luck, players = seats(level))
    fun seat(s: TilesState, players: Int) = if (s.phase != TilesPhase.SETUP) s else s.copy(players = players.coerceIn(2, 4))

    fun deal(s: TilesState): TilesState {
        val n = s.players; val fresh = s.phase == TilesPhase.SETUP || matchOver(s) || s.scores.size != n
        val r = CardRandom(s.luck); val all = shuffle(List(106) { it }, r)
        val racks = List(n) { p -> sortRack(all.subList(p * RACK, p * RACK + RACK)) }; val first = if (fresh) 0 else (s.round) % n
        return s.copy(luck = r.state, racks = racks, pool = all.drop(n * RACK), table = emptyList(), turn = first, phase = TilesPhase.PLAY, opened = List(n) { false },
            startTable = emptyList(), startRack = racks[first], passes = 0, scores = if (fresh) List(n) { 0 } else s.scores, gained = List(n) { 0 }, winner = -1,
            round = if (fresh) 1 else s.round + 1, lastPlayed = emptyList(), step = s.step + 1)
    }
    private fun shuffle(list: List<Int>, r: CardRandom): List<Int> { val a = list.toMutableList(); for (i in a.size - 1 downTo 1) { val j = r.next(i + 1); val t = a[i]; a[i] = a[j]; a[j] = t }; return a }

    /** Tiles that left the rack this turn. */
    fun laid(s: TilesState) = s.startRack.filter { it !in s.racks[s.turn] }
    /** Tiles you may pick up from the table: before your first meld, only those you laid this turn. */
    fun movable(s: TilesState, t: Int) = s.opened[s.turn] || t in laid(s) || t in s.racks[s.turn]

    /** Moves tile [t] (from your rack or the table) into set [to] of the table, or a new set when [to] is the number of sets, or back to the rack when [to] is -1. */
    fun move(s: TilesState, t: Int, to: Int): TilesState {
        if (s.phase != TilesPhase.PLAY || !movable(s, t)) return s
        val p = s.turn; val onRack = t in s.racks[p]
        if (to == -1 && (onRack || t !in s.startRack)) return s
        val table = s.table.map { it.toMutableList() }.toMutableList(); val from = table.indexOfFirst { t in it }
        if (from >= 0) table[from].remove(t)
        if (to >= 0) { if (to >= table.size) table += mutableListOf(t) else table[to].add(t) }
        val rack = if (onRack) s.racks[p] - t else if (to == -1) sortRack(s.racks[p] + t) else s.racks[p]
        return s.copy(table = table.filter { it.isNotEmpty() }.map { sortSet(it) }, racks = s.racks.mapIndexed { i, r -> if (i == p) rack else r }, step = s.step + 1)
    }
    fun undo(s: TilesState) = if (s.phase != TilesPhase.PLAY) s else s.copy(table = s.startTable, racks = s.racks.mapIndexed { i, r -> if (i == s.turn) s.startRack else r }, step = s.step + 1)

    /** Why the turn cannot end yet, or null when it can. */
    fun problem(s: TilesState): String? {
        val laid = laid(s)
        if (laid.isEmpty()) return "Lay at least one tile, or draw"
        if (s.table.any { !valid(it) }) return "Each set needs a run or group of 3"
        if (!s.opened[s.turn]) {
            val old = s.startTable.map { it.sorted() }.groupingBy { it }.eachCount(); val now = s.table.map { it.sorted() }.groupingBy { it }.eachCount()
            if (old.any { (k, v) -> (now[k] ?: 0) < v }) return "First sets come from your rack"
            val mine = s.table.filter { set -> set.all { it in laid } }.sumOf { value(it) }
            if (mine < OPENING) return "First sets need $OPENING (now $mine)"
        }
        return null
    }
    fun done(s: TilesState): TilesState {
        if (s.phase != TilesPhase.PLAY || problem(s) != null) return s
        val p = s.turn; val laid = laid(s); val opened = s.opened.mapIndexed { i, o -> o || i == p }
        if (s.racks[p].isEmpty()) return end(s.copy(opened = opened, lastPlayed = laid), p)
        return next(s.copy(opened = opened, passes = 0, lastPlayed = laid))
    }
    /** Takes a tile from the pool and ends the turn; the table goes back to how the turn began. */
    fun draw(s: TilesState): TilesState {
        if (s.phase != TilesPhase.PLAY) return s
        val back = undo(s); val p = s.turn
        if (back.pool.isEmpty()) { val t = next(back.copy(passes = back.passes + 1, lastPlayed = emptyList())); return if (t.passes >= s.players) end(t, (0 until s.players).minBy { rackValue(t.racks[it]) }) else t }
        val tile = back.pool.last()
        return next(back.copy(pool = back.pool.dropLast(1), racks = back.racks.mapIndexed { i, r -> if (i == p) sortRack(r + tile) else r }, passes = 0, lastPlayed = emptyList()))
    }
    private fun next(s: TilesState): TilesState { val q = (s.turn + 1) % s.players; return s.copy(turn = q, startTable = s.table, startRack = s.racks[q], step = s.step + 1) }

    private fun end(s: TilesState, winner: Int): TilesState {
        val left = List(s.players) { rackValue(s.racks[it]) }
        val gained = List(s.players) { if (it == winner) left.sum() - left[it] else -left[it] }
        return s.copy(phase = TilesPhase.OVER, winner = winner, gained = gained, scores = s.scores.mapIndexed { i, v -> v + gained[i] }, roundsWon = s.roundsWon + if (winner == 0) 1 else 0, step = s.step + 1)
    }
    fun matchOver(s: TilesState) = !s.endless && s.phase == TilesPhase.OVER && s.round >= rounds(s.level)
    fun youWon(s: TilesState) = s.scores[0] >= s.scores.max()
    fun stars(s: TilesState): Int { val gap = s.scores[0] - s.scores.drop(1).max(); return if (gap >= 60) 3 else if (gap >= 15) 2 else 1 }
}

/** What a computer player may know: its own rack, the table, whether it has laid its first sets, and how many tiles each holds. */
class TilesView(val mine: List<Int>, val table: List<List<Int>>, val opened: Boolean, val counts: List<Int>, val pool: Int)

object TilesBot {
    fun view(s: TilesState, p: Int = s.turn) = TilesView(s.racks[p], s.table, s.opened[p], s.racks.map { it.size }, s.pool.size)
    fun skill(level: Int) = if (level <= 1) .12f else ((level - 1f) / (level + 4f)).coerceIn(.18f, .96f)

    /** Every set that can be made from [tiles]: groups of 3 or 4 and runs of 3 or more, with jokers. Identical tiles count once. */
    fun sets(tiles: List<Int>): List<List<Int>> {
        val out = ArrayList<List<Int>>(); val js = tiles.filter { Tiles.joker(it) }
        val at = HashMap<Int, Int>(); for (t in tiles) if (!Tiles.joker(t)) at.putIfAbsent(Tiles.colour(t) * 13 + Tiles.number(t) - 1, t)
        fun tile(c: Int, n: Int) = at[c * 13 + n - 1]
        for (n in 1..13) {
            for (mask in 1 until 16) { val pick = (0..3).filter { mask shr it and 1 == 1 }.mapNotNull { tile(it, n) }; if (pick.size != (0..3).count { mask shr it and 1 == 1 }) continue
                for (j in 0..js.size) { val size = pick.size + j; if (size in 3..4 && pick.isNotEmpty()) out += pick + js.take(j) } }
        }
        for (c in 0..3) for (a in 1..13) {
            if (tile(c, a) == null) continue
            var used = 0; val run = ArrayList<Int>()
            for (b in a..13) { val t = tile(c, b); if (t != null) run += t else { if (used == js.size) break; run += js[used++] }; if (run.size >= 3) out += run.toList() }
        }
        return out.distinct()
    }

    /** The most tile value that can be laid from [rack] alone as new sets, searched within [budget] steps. */
    fun fromRack(rack: List<Int>, budget: Int): List<List<Int>> {
        val cand = sets(rack).sortedByDescending { it.size * 100 + Tiles.value(it) }; var best = emptyList<List<Int>>(); var bestScore = -1; var nodes = 0
        fun go(i: Int, left: List<Int>, chosen: List<List<Int>>, score: Int) {
            if (++nodes > budget) return
            if (score > bestScore) { bestScore = score; best = chosen }
            for (k in i until cand.size) { val got = claim(cand[k], left) ?: continue; go(k, left - got.toSet(), chosen + listOf(got), score + got.size * 1000 + Tiles.value(got)) }
        }
        go(0, rack, emptyList(), 0); return best
    }

    /** The tiles of [left] that can stand for [set]: the same colour and number (either copy), or any joker; null if some are missing. */
    private fun claim(set: List<Int>, left: List<Int>): List<Int>? {
        val pool = left.toMutableList(); return set.map { t -> val i = pool.indexOfFirst { if (Tiles.joker(t)) Tiles.joker(it) else !Tiles.joker(it) && it % 52 == t % 52 }; if (i < 0) return null; pool.removeAt(i) }
    }

    /** Splits [tiles] into valid sets, or null; tries at most [budget] steps. */
    fun partition(tiles: List<Int>, budget: Int): List<List<Int>>? {
        val count = Array(4) { IntArray(14) }; val ids = Array(4) { Array(14) { ArrayList<Int>() } }; val jokers = ArrayList<Int>()
        for (t in tiles) if (Tiles.joker(t)) jokers += t else { val c = Tiles.colour(t); val n = Tiles.number(t); count[c][n]++; ids[c][n] += t }
        var nodes = 0; val out = ArrayList<List<Int>>()
        fun take(c: Int, n: Int): Int { count[c][n]--; return ids[c][n][count[c][n]] }
        fun put(c: Int, n: Int) { count[c][n]++ }
        fun go(j: Int): Boolean {
            if (++nodes > budget) return false
            var n0 = -1; var c0 = -1
            loop@ for (n in 1..13) for (c in 0..3) if (count[c][n] > 0) { n0 = n; c0 = c; break@loop }
            if (n0 < 0) return j == 0 || attachJokers(out, jokers.takeLast(j))
            // A group with this tile.
            val others = (0..3).filter { it != c0 && count[it][n0] > 0 }
            for (mask in 0 until (1 shl others.size)) {
                val pick = others.filterIndexed { i, _ -> mask shr i and 1 == 1 }
                for (useJ in 0..minOf(j, 2)) { val size = 1 + pick.size + useJ; if (size !in 3..4) continue
                    val set = ArrayList<Int>(); set += take(c0, n0); for (c in pick) set += take(c, n0); repeat(useJ) { set += jokers[jokers.size - j + it] }
                    out += set; if (go(j - useJ)) return true; out.removeAt(out.size - 1); put(c0, n0); for (c in pick) put(c, n0) }
            }
            // A run of this colour starting here, with up to two jokers in its gaps or at its end.
            for (useJ in 0..minOf(j, 2)) {
                val set = ArrayList<Int>(); val took = ArrayList<Int>(); var jl = useJ; var n = n0 + 1
                set += take(c0, n0); took += n0
                while (true) {
                    if (set.size >= 3 && jl == 0) { out += set.toList(); if (go(j - useJ)) return true; out.removeAt(out.size - 1) }
                    if (n > 13) break
                    if (count[c0][n] > 0) { set += take(c0, n); took += n } else if (jl > 0) { set += jokers[jokers.size - j + (useJ - jl)]; jl-- } else break
                    n++
                }
                for (x in took) put(c0, x)
            }
            return false
        }
        return if (go(jokers.size)) out.map { Tiles.sortSet(it) } else null
    }
    /** Puts leftover jokers into sets that can take them. */
    private fun attachJokers(sets: MutableList<List<Int>>, js: List<Int>): Boolean {
        for (j in js) { val i = sets.indexOfFirst { Tiles.valid(it + j) }; if (i < 0) return false; sets[i] = sets[i] + j }
        return true
    }

    /** One computer turn: the table and rack it ends with, or null to draw. */
    fun turn(v: TilesView, skill: Float, luck: CardRandom): Pair<List<List<Int>>, List<Int>>? {
        val budget = (400 + skill * skill * 30_000).toInt()
        var rack = v.mine; var table = v.table
        var melds = fromRack(rack, budget)
        if (skill < .3f && melds.size > 1 && luck.next(100) < 50) melds = melds.take(1)
        if (!v.opened) {
            if (melds.sumOf { Tiles.value(it) } < Tiles.OPENING) return null
            if (skill < .5f) { var sum = 0; melds = melds.sortedByDescending { Tiles.value(it) }.takeWhile { val go = sum < Tiles.OPENING; sum += Tiles.value(it); go } }
            return (table + melds) to (rack - melds.flatten().toSet())
        }
        table = table + melds; rack = rack - melds.flatten().toSet()
        // Add single tiles to sets on the table.
        if (skill >= .25f) { var moved = true; while (moved) { moved = false; for (t in rack.sortedBy { if (Tiles.joker(it)) 1 else 0 }) { if (Tiles.joker(t) && skill < .7f) continue; val i = table.indexOfFirst { Tiles.valid(it + t) }; if (i >= 0) { table = table.mapIndexed { k, s -> if (k == i) Tiles.sortSet(s + t) else s }; rack = rack - t; moved = true; break } } } }
        // Rearrange the table to fit more tiles in.
        if (skill >= .55f && rack.isNotEmpty()) {
            for (t in rack.sortedByDescending { if (Tiles.joker(it)) 0 else Tiles.number(it) }) {
                if (Tiles.joker(t)) continue
                val near = table.filter { s -> s.any { Tiles.joker(it) || Tiles.number(it) == Tiles.number(t) || Tiles.colour(it) == Tiles.colour(t) && kotlin.math.abs(Tiles.number(it) - Tiles.number(t)) <= 2 } }
                if (near.isEmpty()) continue
                val split = partition(near.flatten() + t, budget / 4) ?: continue
                table = table.filter { it !in near } + split; rack = rack - t
            }
        }
        if (rack.size == v.mine.size) return null
        return table.map { Tiles.sortSet(it) } to rack
    }

    fun act(s: TilesState, skill: Float, luck: CardRandom): TilesState {
        if (s.phase != TilesPhase.PLAY) return s
        val r = turn(view(s), skill, luck) ?: return Tiles.draw(s)
        val t = s.copy(table = r.first, racks = s.racks.mapIndexed { i, x -> if (i == s.turn) Tiles.sortRack(r.second) else x })
        return if (Tiles.problem(t) == null) Tiles.done(t) else Tiles.draw(s)
    }
}
