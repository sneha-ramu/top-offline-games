package com.topgames.core.games

import kotlin.random.Random

/**
 * Start with the teaching order, then deal each motif once per practice cycle.
 * Split the first and last choices into disjoint pools so cycle boundaries cannot
 * repeat. Derive the whole deal from the cycle, even when a save jumps ahead.
 */
internal fun practiceIndex(level: Int, count: Int, salt: Int): Int {
    require(count > 0)
    val zero = level.coerceAtLeast(1) - 1
    if (zero < count || count < 3) return zero % count
    val cycle = zero / count
    val rng = Random(cycle * 7919L + salt)
    val cards = IntArray(count) { it }
    val split = (count+1)/2
    fun swap(i: Int, j: Int) {
        val tmp = cards[i]
        cards[i] = cards[j]
        cards[j] = tmp
    }
    // Start the first review at the beginning of the alphabet / first motif.
    if (cycle > 1) swap(0, rng.nextInt(split))
    swap(count - 1, rng.nextInt(split, count))
    for (i in count - 2 downTo 2) swap(i, rng.nextInt(1, i + 1))
    return cards[zero % count]
}
