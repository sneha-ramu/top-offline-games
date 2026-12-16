package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.random.Random

/** A bone buried in the dig: which part of the dinosaur it is, and the cells of the pit it lies under. */
@Serializable
data class DinoBone(val piece: Int, val col: Int, val row: Int, val w: Int, val h: Int) {
    fun cells(cols: Int): List<Int> = (row until row + h).flatMap { r -> (col until col + w).map { c -> r * cols + c } }
}

@Serializable
data class DinoState(
    val level: Int,
    val endless: Boolean = false,
    val pace: Int = 1,
    val species: Int = 0,
    val bones: List<DinoBone> = emptyList(),
    /** Sand over each cell of the pit, 0 when it is brushed clean. Row by row. */
    val sand: List<Int> = emptyList(),
    /** Rock over each cell, 0 when it is cracked away (or there never was any). */
    val rock: List<Int> = emptyList(),
    val found: List<Boolean> = emptyList(),
    val placed: List<Boolean> = emptyList(),
    /** 0 digging, 1 putting the skeleton together, 2 the dinosaur is alive. */
    val stage: Int = 0,
    val done: Int = 0,
    val hints: Int = 0,
    val seed: Int = 1
) {
    val isUsable get() = species in 0 until Dino.SPECIES && bones.size in 3..7 && sand.size == Dino.COLS * Dino.ROWS && rock.size == sand.size &&
        found.size == bones.size && placed.size == bones.size && stage in 0..2 && pace in 0..2 && sand.all { it in 0..Dino.DEEP } && rock.all { it in 0..Dino.HARD } &&
        bones.all { it.col >= 0 && it.row >= 0 && it.col + it.w <= Dino.COLS && it.row + it.h <= Dino.ROWS } && bones.map { it.piece }.toSet().size == bones.size
}

object Dino {
    const val COLS = 12
    const val ROWS = 9
    const val DEEP = 4
    const val HARD = 3
    const val SPECIES = 8
    /** The parts: 0 skull, 1 neck, 2 back and ribs, 3 tail, 4 front legs, 5 back legs, 6 the special part (horns, plates...). */
    val PieceNames = listOf("skull", "neck", "back", "tail", "front legs", "back legs", "special bone")
    val SpeciesNames = listOf("big-head rex", "long-neck", "three-horn", "plate-back", "swift runner", "club-tail", "sky glider", "crest-head")
    /** The special part of each kind, or none. */
    val Extras = listOf(null, null, "horns and frill", "back plates", null, "tail club", "wings", "crest")
    /** How many cells each part covers in the pit, across and down. */
    private val Foot = listOf(3 to 2, 2 to 2, 4 to 2, 4 to 2, 2 to 2, 2 to 3, 3 to 2)

    private fun pieces(level: Int, species: Int, endless: Boolean, pace: Int): List<Int> {
        val n = if (endless) listOf(4, 5, 7)[pace] else when (level) { 1 -> 3; 2 -> 4; 3 -> 5; 4 -> 6; else -> 7 }
        val order = listOf(0, 2, 3, 5, 4, 1) + (if (Extras[species] != null) listOf(6) else emptyList())
        return order.take(n.coerceAtMost(order.size))
    }

    fun new(level: Int, endless: Boolean = false, seed: Int = 1, pace: Int = 1, done: Int = 0): DinoState {
        val r = Random(seed)
        val species = if (endless) r.nextInt(SPECIES) else if (level <= SPECIES) level - 1 else r.nextInt(SPECIES)
        val ps = pieces(level, species, endless, pace).shuffled(r)
        // Lay the bones in the pit with a cell of room round each, so every bone is dug up on its own.
        var bones: List<DinoBone> = emptyList()
        for (attempt in 0 until 400) {
            val out = ArrayList<DinoBone>(); val used = BooleanArray(COLS * ROWS); var ok = true
            for (p in ps) {
                val (w, h) = Foot[p]; var put: DinoBone? = null
                for (tries in 0 until 60) {
                    val c = r.nextInt(0, COLS - w + 1); val rw = r.nextInt(0, ROWS - h + 1); val b = DinoBone(p, c, rw, w, h)
                    val halo = (rw - 1..rw + h).flatMap { y -> (c - 1..c + w).map { x -> y to x } }.filter { (y, x) -> y in 0 until ROWS && x in 0 until COLS }
                    if (halo.none { (y, x) -> used[y * COLS + x] }) { put = b; break }
                }
                if (put == null) { ok = false; break }
                out += put; put.cells(COLS).forEach { used[it] = true }
            }
            if (ok) { bones = out; break }
        }
        val deep = if (endless) listOf(2, 3, 4)[pace] else when { level <= 2 -> 2; level <= 7 -> 3; else -> 4 }
        // Rock: none at first, then a few stones lying over the pit, more as the levels rise.
        val rocks = if (endless) listOf(0, 2, 4)[pace] else when { level <= 2 -> 0; level <= 4 -> 1; level <= 8 -> 2; else -> minOf(2 + level / 6, 5) }
        val rock = MutableList(COLS * ROWS) { 0 }
        repeat(rocks) {
            val target = bones[r.nextInt(bones.size)]; val cx = target.col + r.nextInt(target.w); val cy = target.row + r.nextInt(target.h)
            for (dy in -1..1) for (dx in -1..1) { val x = cx + dx; val y = cy + dy; if (x in 0 until COLS && y in 0 until ROWS && (abs(dx) + abs(dy) < 2 || r.nextBoolean())) rock[y * COLS + x] = if (level >= 10 || pace == 2) HARD else HARD - 1 }
        }
        return DinoState(level, endless, pace, species, bones, List(COLS * ROWS) { deep }, rock, List(bones.size) { false }, List(bones.size) { false }, 0, done, 0, seed)
    }

    fun clear(s: DinoState, cell: Int) = s.sand[cell] == 0 && s.rock[cell] == 0
    /** A bone is found once nearly all of it is uncovered. */
    fun uncovered(s: DinoState, b: Int): Boolean { val cs = s.bones[b].cells(COLS); return cs.count { clear(s, it) } * 5 >= cs.size * 4 }

    private fun settle(s: DinoState): DinoState {
        if (s.stage != 0) return s
        val f = s.bones.indices.map { s.found[it] || uncovered(s, it) }
        return s.copy(found = f, stage = if (f.all { it }) 1 else 0)
    }

    /** The brush sweeps sand off the cells it passes; it does nothing to rock. */
    fun brush(s: DinoState, cells: Collection<Int>): DinoState {
        if (s.stage != 0) return s
        val sand = s.sand.toMutableList(); var any = false
        for (c in cells) if (c in sand.indices && s.rock[c] == 0 && sand[c] > 0) { sand[c]--; any = true }
        return if (any) settle(s.copy(sand = sand)) else s
    }

    /** The hammer cracks rock where it lands and a little round it, and knocks some sand away too. */
    fun hammer(s: DinoState, cell: Int): DinoState {
        if (s.stage != 0 || cell !in s.sand.indices) return s
        val rock = s.rock.toMutableList(); val sand = s.sand.toMutableList(); val x0 = cell % COLS; val y0 = cell / COLS
        for (dy in -1..1) for (dx in -1..1) { if (abs(dx) + abs(dy) > 1) continue; val x = x0 + dx; val y = y0 + dy; if (x !in 0 until COLS || y !in 0 until ROWS) continue; val c = y * COLS + x
            if (rock[c] > 0) rock[c]-- else if (dx == 0 && dy == 0 && sand[c] > 0) sand[c]-- }
        return settle(s.copy(rock = rock, sand = sand))
    }

    /** Puts bone [bone] in the place [slot] of the skeleton. Only the right bone fits its place. */
    fun place(s: DinoState, bone: Int, slot: Int): DinoState? {
        if (s.stage != 1 || bone !in s.bones.indices || slot !in s.bones.indices || s.placed[slot] || s.bones[bone].piece != s.bones[slot].piece) return null
        val p = s.placed.toMutableList().also { it[slot] = true }
        return s.copy(placed = p, stage = if (p.all { it }) 2 else 1)
    }

    fun foundCount(s: DinoState) = s.found.count { it }
    fun won(s: DinoState) = s.stage == 2
    fun progress(s: DinoState) = ((s.found.count { it } + s.placed.count { it }).toFloat() / (2 * s.bones.size)).coerceIn(0f, 1f)
    fun next(s: DinoState, seed: Int) = new(s.level, true, seed, s.pace, s.done + 1)

    /** The cell to dig next for the hint: on a bone not yet found, the one with the least over it. */
    fun hintCell(s: DinoState): Int? {
        if (s.stage != 0) return null
        val b = s.bones.indices.filter { !s.found[it] }.minByOrNull { i -> s.bones[i].cells(COLS).sumOf { s.sand[it] + 3 * s.rock[it] } } ?: return null
        return s.bones[b].cells(COLS).filter { !clear(s, it) }.minByOrNull { s.sand[it] + 3 * s.rock[it] }
    }

    /** One plain sentence for the next step, and where it is: a cell of the pit, or the bone to put in place. */
    fun hint(s: DinoState): Pair<Int, String>? = when (s.stage) {
        0 -> hintCell(s)?.let { c -> c to if (s.rock[c] > 0) "Choose the hammer and tap the rock to crack it. A bone is hiding under it." else "Choose the brush and rub the sand at the sparkle. A bone is hiding there." }
        1 -> s.bones.indices.firstOrNull { !s.placed[it] }?.let { b -> b to "Drag the ${PieceNames[s.bones[b].piece]} to the place on the dinosaur where it fits." }
        else -> null
    }
}
