package com.topgames.core.games

import kotlin.random.Random

internal typealias Shelves = List<List<Int>>

/** All moves are reversible. Each design starts with an empty shelf and one
 * complete shelf per object, then follows the same legal moves as the player. */
internal object ShelfSort {
    const val slots = 3
    fun kinds(level: Long) = when {
        level < 3 -> 3
        level < 7 -> 4
        level < 13 -> 5
        else -> 6
    }

    fun valid(board: Shelves, level: Long): Boolean {
        if (board.size != kinds(level) + 1 || board.any { it.size > slots }) return false
        val counts = board.flatten().groupingBy { it }.eachCount()
        return counts.size == kinds(level) && counts.all { (id, n) -> id in 0..5 && n == slots }
    }

    fun full(row: List<Int>) = row.size == slots && row.all { it == row.first() }
    fun cleared(board: Shelves) = board.isNotEmpty() && board.all { it.isEmpty() || full(it) }

    fun move(board: Shelves, source: Int, target: Int): Shelves {
        if (source == target || source !in board.indices || target !in board.indices ||
            board[source].isEmpty() || board[target].size >= slots) return board
        return board.mapIndexed { i, row ->
            when (i) {
                source -> row.dropLast(1)
                target -> row + board[source].last()
                else -> row
            }
        }
    }

    fun deal(level: Long, trace: ((Int, Int) -> Unit)? = null): Shelves {
        val rng = Random(level xor 0x62BDC418L)
        val ids = (0..5).shuffled(rng).take(kinds(level))
        var board = ids.map { id -> List(slots) { id } } + listOf(emptyList<Int>())
        var last = -1 to -1
        val turns = 3 + level.coerceIn(1L, 26L).toInt() + (ids.size - 3) * 3
        repeat(turns) {
            val options = board.indices.flatMap { a ->
                board.indices.filter { b ->
                    a != b && board[a].isNotEmpty() && board[b].size < slots &&
                        !(last.first == b && last.second == a) && !cleared(move(board, a, b))
                }.map { b -> a to b }
            }
            val mixed = options.filter { (a, b) -> board[b].lastOrNull() != board[a].last() }
            last = mixed.ifEmpty { options }.random(rng)
            board = move(board, last.first, last.second)
            trace?.invoke(last.first, last.second)
        }
        return board
    }
}
