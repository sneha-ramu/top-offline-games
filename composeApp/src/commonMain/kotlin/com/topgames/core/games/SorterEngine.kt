package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

/** One chunky block, and the hole it fits: a shape, a colour and a size. */
@Serializable
data class SorterBlock(val shape: Int, val colour: Int, val big: Boolean = true)

@Serializable
data class SorterState(
    val level: Int,
    val endless: Boolean = false,
    val pace: Int = 1,
    /** The holes in the truck's box, left to right and top row first. */
    val holes: List<SorterBlock> = emptyList(),
    /** The blocks on the grass, in their places. */
    val blocks: List<SorterBlock> = emptyList(),
    /** For each block, the hole it sits in, or -1 while it waits on the grass. */
    val inHole: List<Int> = emptyList(),
    /** Whether colours matter: holes are ringed in a colour and only that colour fits. */
    val colours: Boolean = false,
    val done: Int = 0,
    val hints: Int = 0,
    val seed: Int = 1
) {
    val isUsable get() = holes.size in 1..Sorter.MAX && blocks.size == holes.size && inHole.size == blocks.size && blocks.sortedBy { it.hashCode() } == holes.sortedBy { it.hashCode() } && inHole.all { it in -1 until holes.size } && pace in 0..2
}

object Sorter {
    const val MAX = 6
    val ShapeNames = listOf("circle", "square", "triangle", "star", "heart", "hexagon", "moon", "diamond", "cross")
    val ColourNames = listOf("red", "yellow", "blue", "green", "purple", "orange")

    /** How each level is made: how many holes, from which shapes, and whether colours or sizes count. */
    private data class Plan(val n: Int, val shapes: Int, val colours: Boolean, val sizes: Boolean)
    private fun plan(level: Int): Plan = when (level) {
        1 -> Plan(2, 2, false, false); 2 -> Plan(3, 3, false, false); 3 -> Plan(3, 5, false, false); 4 -> Plan(4, 6, false, false)
        5 -> Plan(4, 9, false, false); 6 -> Plan(3, 3, true, false); 7 -> Plan(4, 5, true, false); 8 -> Plan(4, 4, false, true)
        9 -> Plan(5, 9, false, false); 10 -> Plan(5, 6, true, false); 11 -> Plan(5, 6, false, true)
        else -> Plan(if (level % 2 == 0) 6 else 5, 9, level % 3 != 0, level % 3 == 0)
    }
    private fun planFor(pace: Int, r: Random) = when (pace) { 0 -> Plan(r.nextInt(2, 4), 5, false, false); 1 -> Plan(r.nextInt(3, 5), 9, r.nextBoolean(), false); else -> Plan(r.nextInt(5, 7), 9, r.nextBoolean(), r.nextInt(3) == 0) }

    fun new(level: Int, endless: Boolean = false, seed: Int = 1, pace: Int = 1, done: Int = 0): SorterState {
        val r = Random(seed); val p = if (endless) planFor(pace, r) else plan(level)
        val holes = make(p, r)
        return SorterState(level, endless, pace, holes, holes.shuffled(r).let { if (it == holes && holes.size > 1) it.reversed() else it }, List(holes.size) { -1 }, p.colours, done, 0, seed)
    }

    private fun make(p: Plan, r: Random): List<SorterBlock> {
        val out = ArrayList<SorterBlock>(); val shapes = (0 until p.shapes).shuffled(r); var guard = 0
        while (out.size < p.n && guard++ < 500) {
            val b = when {
                // Colours: the same shape may come twice in two colours, so the colour is what tells them apart.
                p.colours -> SorterBlock(shapes[r.nextInt(minOf(shapes.size, (p.n + 1) / 2 + 1))], r.nextInt(ColourNames.size))
                // Sizes: a big and a small one of the same shape.
                p.sizes -> SorterBlock(shapes[r.nextInt(minOf(shapes.size, (p.n + 1) / 2 + 1))], 0, r.nextBoolean())
                else -> SorterBlock(shapes[out.size % shapes.size], 0)
            }
            if (out.any { it == b }) continue
            if (p.colours && out.any { it.colour == b.colour && it.shape != b.shape } && r.nextInt(3) > 0) continue
            out += b
        }
        // Without colours each block gets a bright colour of its own, just to look nice.
        return if (p.colours) out else out.mapIndexed { i, b -> b.copy(colour = (i * 2 + r.nextInt(2)) % ColourNames.size) }
    }

    fun fits(s: SorterState, block: Int, hole: Int): Boolean {
        val b = s.blocks.getOrNull(block) ?: return false; val h = s.holes.getOrNull(hole) ?: return false
        if (s.inHole.contains(hole)) return false
        return b.shape == h.shape && b.big == h.big && (!s.colours || b.colour == h.colour)
    }
    /** The hole a block belongs in that is still empty. */
    fun homeOf(s: SorterState, block: Int): Int = s.holes.indices.firstOrNull { fits(s, block, it) } ?: -1

    fun put(s: SorterState, block: Int, hole: Int): SorterState? {
        if (!fits(s, block, hole) || s.inHole[block] >= 0) return null
        return s.copy(inHole = s.inHole.toMutableList().also { it[block] = hole })
    }

    fun filled(s: SorterState) = s.inHole.count { it >= 0 }
    fun won(s: SorterState) = s.inHole.all { it >= 0 }

    fun hint(s: SorterState): Pair<Int, String>? = s.blocks.indices.firstOrNull { s.inHole[it] < 0 }?.let { hintFor(s, it) }
    fun hintFor(s: SorterState, block: Int): Pair<Int, String> {
        val bl = s.blocks[block]
        val what = (if (s.colours) "${ColourNames[bl.colour]} " else "") + (if (s.holes.any { it.shape == bl.shape && it.big != bl.big }) (if (bl.big) "big " else "small ") else "") + ShapeNames[bl.shape]
        return block to "Drag the $what into the hole that has the same shape" + (if (s.colours) " and colour." else ".")
    }

    fun next(s: SorterState, seed: Int) = new(s.level, true, seed, s.pace, s.done + 1)
    fun describe(b: SorterBlock, colours: Boolean) = (if (!b.big) "small " else "") + (if (colours) ColourNames[b.colour] + " " else "") + ShapeNames[b.shape]
}
