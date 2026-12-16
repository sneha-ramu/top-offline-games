package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

/**
 * Light Beam on a lab table of [w] by [h] squares. [pieces] says what stands on each square (see [Beam.kind] and friends) and never changes;
 * [cells] is how each mirror or splitter is turned now (0 like "/", 1 like "\"). Light runs from the lamps, bounces off mirrors,
 * splits at splitters, fans out by colour in prisms and lights every crystal it passes. A crystal glows when the light through it is
 * exactly its colour. [par] is the fewest turns that light them all from [start], found by trying every way the pieces can stand.
 */
@Serializable
data class BeamState(
    val level: Int, val grade: Int, val endless: Boolean, val w: Int, val h: Int,
    val pieces: List<Int>, val start: List<Int>, val par: Int, val cells: List<Int> = start,
    val turns: Int = 0, val log: GridLog = GridLog(), val hints: Int = 0, val done: Int = 0, val points: Int = 0
)

/** One straight piece of light, in half squares: the centre of square (x, y) is (2x+1, 2y+1). [from] and [to] count half squares from the lamp. */
data class BeamRay(val x0: Int, val y0: Int, val x1: Int, val y1: Int, val colour: Int, val from: Int, val to: Int)

/** All the light on the table: its rays, and the colours that pass through each square. */
class BeamLight(val rays: List<BeamRay>, val through: IntArray, val reach: IntArray)

object Beam {
    const val EMPTY = 0; const val WALL = 1; const val LAMP = 2; const val MIRROR = 3; const val SPLIT = 4; const val PRISM = 5; const val CRYSTAL = 6
    const val RED = 1; const val GREEN = 2; const val BLUE = 4; const val WHITE = 7
    val Grades = listOf("Easy", "Medium", "Hard", "Expert")
    private val DX = intArrayOf(0, 1, 0, -1); private val DY = intArrayOf(-1, 0, 1, 0)

    fun piece(kind: Int, colour: Int = 0, dir: Int = 0, turnable: Boolean = false) = kind or (colour shl 4) or (dir shl 8) or (if (turnable) 1 shl 12 else 0)
    fun kind(p: Int) = p and 15
    fun colour(p: Int) = (p shr 4) and 15
    fun dir(p: Int) = (p shr 8) and 3
    fun turnable(p: Int) = p and (1 shl 12) != 0
    fun colourName(c: Int) = when (c) { RED -> "red"; GREEN -> "green"; BLUE -> "blue"; RED or GREEN -> "yellow"; RED or BLUE -> "purple"; GREEN or BLUE -> "sky blue"; else -> "white" }

    fun crystals(s: BeamState) = s.pieces.indices.filter { kind(s.pieces[it]) == CRYSTAL }
    fun turnables(s: BeamState) = s.pieces.indices.filter { turnable(s.pieces[it]) }
    fun lit(s: BeamState, light: BeamLight = light(s)) = crystals(s).count { light.through[it] == colour(s.pieces[it]) }
    fun solved(s: BeamState, light: BeamLight = light(s)) = crystals(s).all { light.through[it] == colour(s.pieces[it]) }
    fun stars(s: BeamState) = when { s.turns <= s.par -> 3; s.turns <= s.par + maxOf(2, s.par / 2) -> 2; else -> 1 }
    fun score(s: BeamState) = (s.par * 25 + 70 + s.grade * 40 - (s.turns - s.par).coerceAtLeast(0) * 6 - s.hints * 15).coerceAtLeast(30)

    // ==================== LIGHT ====================

    fun light(s: BeamState) = trace(s.w, s.h, s.pieces, s.cells)

    /** Follows every ray from every lamp; a ray that comes back the way it went before stops, so light never runs for ever. */
    fun trace(w: Int, h: Int, pieces: List<Int>, turns: List<Int>): BeamLight {
        val rays = ArrayList<BeamRay>(); val through = IntArray(w * h); val reach = IntArray(w * h) { Int.MAX_VALUE }; val seen = HashSet<Int>()
        // (square, way, colour, half squares so far)
        val todo = ArrayDeque<IntArray>()
        for (i in pieces.indices) if (kind(pieces[i]) == LAMP) { todo += intArrayOf(i, dir(pieces[i]), colour(pieces[i]), 0); reach[i] = 0 }
        while (todo.isNotEmpty()) {
            val (i, d, c, far) = todo.removeFirst()
            if (!seen.add((i * 4 + d) * 8 + c) || rays.size > 600) continue
            val x = i % w; val y = i / w; val nx = x + DX[d]; val ny = y + DY[d]
            if (nx !in 0 until w || ny !in 0 until h) { rays += BeamRay(2 * x + 1, 2 * y + 1, 2 * x + 1 + DX[d], 2 * y + 1 + DY[d], c, far, far + 1); continue }
            val j = ny * w + nx; val p = pieces[j]
            if (kind(p) == WALL || kind(p) == LAMP) { rays += BeamRay(2 * x + 1, 2 * y + 1, 2 * x + 1 + DX[d], 2 * y + 1 + DY[d], c, far, far + 1); continue }
            rays += BeamRay(2 * x + 1, 2 * y + 1, 2 * nx + 1, 2 * ny + 1, c, far, far + 2); through[j] = through[j] or c; reach[j] = minOf(reach[j], far + 2)
            val at = far + 2
            when (kind(p)) {
                MIRROR -> todo += intArrayOf(j, bounce(d, turns[j]), c, at)
                SPLIT -> { todo += intArrayOf(j, d, c, at); todo += intArrayOf(j, bounce(d, turns[j]), c, at) }
                PRISM -> for (b in listOf(RED, GREEN, BLUE)) if (c and b != 0) todo += intArrayOf(j, when (b) { RED -> (d + 3) % 4; GREEN -> d; else -> (d + 1) % 4 }, b, at)
                else -> todo += intArrayOf(j, d, c, at)
            }
        }
        return BeamLight(rays, through, reach)
    }
    /** A mirror turned like "/" (0) or "\" (1) sends light coming in going [d] off this way. */
    fun bounce(d: Int, turn: Int) = if (turn == 0) intArrayOf(1, 0, 3, 2)[d] else intArrayOf(3, 2, 1, 0)[d]

    // ==================== PLAYING ====================

    /** Turns the mirror or splitter on [i] a quarter round. Nothing else can turn. */
    fun turn(s: BeamState, i: Int): BeamState {
        if (i !in s.pieces.indices || !turnable(s.pieces[i])) return s
        val (c, l) = s.log.move(s.cells, mapOf(i to 1 - s.cells[i])); return s.copy(cells = c, log = l, turns = s.turns + 1)
    }
    fun undo(s: BeamState) = s.log.undo(s.cells)?.let { (c, l) -> s.copy(cells = c, log = l, turns = s.turns - 1) } ?: s
    fun redo(s: BeamState) = s.log.redo(s.cells)?.let { (c, l) -> s.copy(cells = c, log = l, turns = s.turns + 1) } ?: s
    fun restart(s: BeamState) = if (s.cells == s.start) s else s.log.move(s.cells, s.start.indices.associateWith { s.start[it] }).let { (c, l) -> s.copy(cells = c, log = l, turns = 0) }

    // ==================== SOLVING ====================

    /** Every way the turnable pieces can stand that lights all crystals, as bit masks over [turnables]; at most [limit] of them. */
    fun answers(s: BeamState, limit: Int = 64): List<Int> {
        val t = turnables(s); val out = ArrayList<Int>(); val now = s.cells.toMutableList()
        for (mask in 0 until (1 shl t.size)) {
            for ((k, i) in t.withIndex()) now[i] = (mask shr k) and 1
            val l = trace(s.w, s.h, s.pieces, now); if (crystals(s).all { l.through[it] == colour(s.pieces[it]) }) { out += mask; if (out.size >= limit) break }
        }
        return out
    }
    private fun maskOf(s: BeamState, cells: List<Int>) = turnables(s).foldIndexed(0) { k, m, i -> m or (cells[i] shl k) }
    /** Fewest turns from the board as it is now to a lit table. */
    fun fewest(s: BeamState, all: List<Int> = answers(s)): Int { val m = maskOf(s, s.cells); return all.minOfOrNull { (it xor m).countOneBits() } ?: -1 }

    // ==================== MAKING ====================

    /** How a level is made: table size, mirrors, splitters, prisms, walls, lamps and their colours, crystals, and the turns it should take. */
    class Plan(val w: Int, val h: Int, val mirrors: Int, val splits: Int, val prisms: Int, val walls: Int, val lamps: List<Int>, val crystals: Int, val least: Int, val decoys: Int, val grade: Int)
    fun plan(level: Int): Plan = when {
        level <= 2 -> Plan(5, 5, 2 + level, 0, 0, 0, listOf(RED), 1 + level / 2, 1 + level, 0, 0)
        level <= 5 -> Plan(5, 6, 4, 0, 0, 1, listOf(RED), 2, 3, 1, 0)
        level <= 9 -> Plan(6, 6, 5, 0, 0, 2, listOf(RED), 3, 4, 1, 0)
        level <= 14 -> Plan(6, 7, 4, 1, 0, 2, listOf(RED), 3, 4, 1, 1)
        level % 7 == 0 -> Plan(6, 6, 5, 0, 0, 2, listOf(RED), 3, 4, 1, 1)
        level <= 22 -> Plan(6, 7, 5, 1, 0, 2, listOf(RED, BLUE), 3, 5, 1, 1)
        level <= 32 -> Plan(7, 7, 6, 1, 0, 3, listOf(RED, BLUE), 4, 5, 2, 2)
        level <= 45 -> Plan(7, 8, 5, 1, 1, 3, listOf(WHITE), 4, 5, 2, 2)
        level % 2 == 0 -> Plan(7, 8, 6, 2, 1, 3, listOf(WHITE, BLUE), 4, 6, 2, 3)
        else -> Plan(8, 8, 7, 1, 1, 4, listOf(RED, BLUE), 5, 6, 2, 3)
    }
    fun gradePlan(g: Int) = when (g) { 0 -> plan(5); 1 -> plan(12); 2 -> plan(30); else -> plan(51) }

    fun new(level: Int, seed: Int, endless: Boolean = false, grade: Int = -1, done: Int = 0, points: Int = 0): BeamState {
        val p = if (grade >= 0) gradePlan(grade) else plan(level); val rng = Random(seed)
        var best: BeamState? = null; var bestScore = -1
        for (attempt in 0 until 300) {
            val made = attempt(p, rng) ?: continue
            val s0 = BeamState(level, p.grade, endless, p.w, p.h, made.first, made.second, 0, done = done, points = points)
            // Only tables whose every answer was counted, so par is the true fewest turns.
            val all = answers(s0, 17); if (all.isEmpty() || all.size > 16) continue
            val par = fewest(s0, all); if (par <= 0) continue
            val score = minOf(par, p.least) * 10 - all.size
            val s = s0.copy(par = par)
            if (par >= p.least && all.size <= 4) return s
            if (score > bestScore) { best = s; bestScore = score }
        }
        return best!!
    }

    /** One try: lamps on the rim, pieces turned the right way along the light, crystals where it shines; then every turnable piece turned at random. */
    private fun attempt(p: Plan, rng: Random): Pair<List<Int>, List<Int>>? {
        val w = p.w; val h = p.h; val n = w * h; val pieces = IntArray(n); val turns = IntArray(n)
        fun free(i: Int) = pieces[i] == EMPTY
        for (c in p.lamps) {
            // A lamp sits on the rim and shines inwards, never right beside another lamp.
            for (tries in 0 until 30) {
                val side = rng.nextInt(4); val along = rng.nextInt(1, (if (side % 2 == 0) w else h) - 1)
                val (i, d) = when (side) { 0 -> along to 2; 1 -> (along * w + w - 1) to 3; 2 -> ((h - 1) * w + along) to 0; else -> (along * w) to 1 }
                if (free(i) && (0 until n).none { kind(pieces[it]) == LAMP && kotlin.math.abs(it % w - i % w) + kotlin.math.abs(it / w - i / w) < 3 }) { pieces[i] = piece(LAMP, c, d); break }
            }
        }
        if (pieces.count { kind(it) == LAMP } < p.lamps.size) return null
        // Walk the light from each lamp, dropping mirrors (and splitters, prisms) as it goes.
        var mirrors = p.mirrors; var splits = p.splits; var prisms = p.prisms
        val lamps = (0 until n).filter { kind(pieces[it]) == LAMP }
        for (lamp in lamps) {
            var i = lamp; var d = dir(pieces[lamp]); var steps = 0; val share = (mirrors + lamps.size - 1) / lamps.size + if (lamp == lamps.last()) mirrors else 0
            var placed = 0
            while (steps++ < 24) {
                val x = i % w + DX[d]; val y = i / w + DY[d]; if (x !in 0 until w || y !in 0 until h) break
                val j = y * w + x; if (!free(j)) { if (kind(pieces[j]) == MIRROR || kind(pieces[j]) == SPLIT) { d = bounce(d, turns[j]); i = j; continue } else if (kind(pieces[j]) == WALL || kind(pieces[j]) == LAMP) break else { i = j; continue } }
                val inside = x in 1 until w - 1 && y in 1 until h - 1
                val roll = rng.nextFloat()
                if (prisms > 0 && inside && roll < .22f && lamps.any { colour(pieces[it]).countOneBits() > 1 } && steps > 1) { pieces[j] = piece(PRISM); prisms--; i = j; break }
                if (splits > 0 && inside && roll < .30f && steps > 1) { pieces[j] = piece(SPLIT, turnable = true); turns[j] = rng.nextInt(2); splits--; i = j; d = bounce(d, turns[j]); continue }
                if (mirrors > 0 && placed < share && (roll < .42f || !inside && rng.nextFloat() < .5f) && steps > 1) { pieces[j] = piece(MIRROR, turnable = true); turns[j] = rng.nextInt(2); mirrors--; placed++; d = bounce(d, turns[j]); i = j; continue }
                i = j
            }
        }
        // Spare mirrors stand elsewhere as decoys; walls make some ways dead ends.
        repeat(p.decoys + mirrors) { val c = (0 until n).filter { free(it) && it % w in 1 until w - 1 && it / w in 1 until h - 1 }; if (c.isNotEmpty()) { val j = c[rng.nextInt(c.size)]; pieces[j] = piece(MIRROR, turnable = true); turns[j] = rng.nextInt(2) } }
        repeat(p.walls) { val c = (0 until n).filter { free(it) }; if (c.isNotEmpty()) pieces[c[rng.nextInt(c.size)]] = piece(WALL) }
        val light = trace(w, h, pieces.toList(), turns.toList())
        // Crystals go where the light shines, far along it, and not on top of each other's square.
        val lit = (0 until n).filter { free(it) && light.through[it] != 0 }.sortedByDescending { light.reach[it] + rng.nextInt(6) }
        if (lit.size < p.crystals) return null
        val chosen = ArrayList<Int>()
        for (c in lit) { if (chosen.size >= p.crystals) break; if (chosen.any { kotlin.math.abs(it % w - c % w) + kotlin.math.abs(it / w - c / w) < 2 }) continue; chosen += c }
        if (chosen.size < p.crystals) return null
        for (c in chosen) pieces[c] = piece(CRYSTAL, light.through[c])
        // Every turnable piece that the light used must matter: scramble them all.
        val t = (0 until n).filter { turnable(pieces[it]) }; if (t.size > 13) return null
        val start = turns.copyOf(); for (i in t) start[i] = rng.nextInt(2)
        return pieces.toList() to start.toList()
    }

    // ==================== HINTS ====================

    /** The nearest way to a lit table, and the piece to turn first: the one the light reaches soonest. */
    fun hint(s: BeamState): LogicHint? {
        val light = light(s); if (solved(s, light)) return null
        val t = turnables(s); val all = answers(s, 1 shl 13); if (all.isEmpty()) return null
        val m = maskOf(s, s.cells); val goal = all.minBy { (it xor m).countOneBits() }; val diff = t.indices.filter { (goal xor m) shr it and 1 == 1 }.map { t[it] }
        val i = diff.minBy { light.reach[it].let { r -> if (r == Int.MAX_VALUE) 9999 else r } }
        val reached = light.reach[i] != Int.MAX_VALUE
        val after = turn(s, i); val l2 = light(after); val gained = lit(after, l2) - lit(s, light)
        val name = if (kind(s.pieces[i]) == SPLIT) "splitter" else "mirror"
        val words = when {
            diff.size == 1 -> "Turn this $name and every crystal lights up."
            !reached -> "Turn this $name now, so it is ready when the light reaches it."
            gained > 0 -> "Turn this $name: the light then reaches ${if (gained == 1) "another crystal" else "$gained more crystals"}."
            else -> "Turn this $name so the light heads the right way. ${diff.size} turns to go."
        }
        val shown = l2.rays.flatMap { listOf((it.y1 / 2).coerceIn(0, s.h - 1) * s.w + (it.x1 / 2).coerceIn(0, s.w - 1)) }.toSet()
        return LogicHint(words, setOf(i), shown, put = 1 - s.cells[i])
    }
    fun follow(s: BeamState, h: LogicHint) = turn(s, h.at.first())
}
