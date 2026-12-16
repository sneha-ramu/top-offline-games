package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.random.Random

/** A topping on the pizza: its kind and where it lies, -1..1 across the pizza. */
@Serializable
data class PizzaTop(val kind: Int, val x: Float, val y: Float, val turn: Float = 0f)

@Serializable
data class PizzaState(
    val level: Int,
    val endless: Boolean = false,
    val pace: Int = 1,
    /** The animal at the counter. */
    val customer: Int = 0,
    /** How many of each topping the customer asks for. */
    val order: List<Int> = List(Pizza.KINDS) { 0 },
    val wantsCheese: Boolean = true,
    /** 0 rolling, 1 sauce, 2 cheese, 3 toppings, 4 baking, 5 slicing, 6 eating. */
    val stage: Int = 0,
    val roll: Float = 0f,
    /** The sauce and cheese, as cells of a grid over the pizza that have been spread. */
    val sauce: List<Int> = emptyList(),
    val cheese: List<Int> = emptyList(),
    val tops: List<PizzaTop> = emptyList(),
    /** How long it has baked, 0..1 (1 is just right; the oven stops itself there). */
    val bake: Float = 0f,
    val inOven: Boolean = false,
    /** Cuts, as angles in degrees through the middle. */
    val cuts: List<Float> = emptyList(),
    /** Customers served this level, and how happy each was (1..3). */
    val served: List<Int> = emptyList(),
    val need: Int = 2,
    val done: Int = 0,
    val hints: Int = 0,
    val seed: Int = 1
) {
    val isUsable get() = order.size == Pizza.KINDS && stage in 0..6 && roll in 0f..1f && bake in 0f..1f && pace in 0..2 && need in 1..5 && served.size <= need &&
        sauce.all { it in Pizza.inside } && cheese.all { it in Pizza.inside } && tops.size <= Pizza.MAX_TOPS && customer in 0..15
}

object Pizza {
    const val KINDS = 8
    const val GRID = 10
    const val MAX_TOPS = 40
    const val MAX_CUTS = 4
    val Names = listOf("pepperoni", "mushroom", "olive", "green pepper", "tomato", "pineapple", "basil leaf", "sweetcorn")
    val Plural = listOf("pepperoni slices", "mushrooms", "olives", "green peppers", "tomato slices", "pineapple pieces", "basil leaves", "sweetcorn bits")
    /** The cells of the grid that lie on the pizza. */
    val inside: Set<Int> = (0 until GRID * GRID).filter { val (x, y) = cellXY(it); hypot(x, y) < .92f }.toSet()
    fun cellXY(i: Int): Pair<Float, Float> = ((i % GRID + .5f) / GRID * 2f - 1f) to ((i / GRID + .5f) / GRID * 2f - 1f)

    private fun makeOrder(r: Random, kinds: Int, most: Int, cheeseCanGo: Boolean): Pair<List<Int>, Boolean> {
        val o = MutableList(KINDS) { 0 }; for (k in (0 until KINDS).shuffled(r).take(kinds)) o[k] = r.nextInt(1, most + 1)
        return o to (!cheeseCanGo || r.nextInt(4) > 0)
    }

    private fun customerFor(r: Random, s: PizzaState?): Int { var c: Int; do c = r.nextInt(16) while (s != null && c == s.customer); return c }

    private fun shape(level: Int, endless: Boolean, pace: Int): Triple<Int, Int, Boolean> =
        if (endless) listOf(Triple(1, 3, false), Triple(2, 4, true), Triple(3, 5, true))[pace]
        else when (level) { 1 -> Triple(1, 2, false); 2 -> Triple(1, 3, false); 3 -> Triple(2, 3, false); 4 -> Triple(2, 4, true); else -> Triple(minOf(2 + level / 6, 3), minOf(3 + level / 5, 5), true) }

    fun new(level: Int, endless: Boolean = false, seed: Int = 1, pace: Int = 1, done: Int = 0): PizzaState {
        val r = Random(seed); val (k, m, c) = shape(level, endless, pace); val (o, ch) = makeOrder(r, k, m, c)
        return PizzaState(level, endless, pace, customerFor(r, null), o, ch, need = if (endless) 1 else if (level <= 2) 2 else 3, done = done, seed = seed)
    }

    // ---------- the steps ----------

    /** Rolling the pin over the dough flattens it a little; once it is round and flat the sauce comes next. */
    fun rollBy(s: PizzaState, amount: Float): PizzaState {
        if (s.stage != 0) return s
        val r = (s.roll + amount.coerceAtLeast(0f)).coerceAtMost(1f)
        return s.copy(roll = r, stage = if (r >= 1f) 1 else 0)
    }

    fun spread(s: PizzaState, cells: Collection<Int>): PizzaState = when (s.stage) {
        1 -> s.copy(sauce = (s.sauce + cells.filter { it in inside }).distinct().sorted())
        2 -> s.copy(cheese = (s.cheese + cells.filter { it in inside }).distinct().sorted())
        else -> s
    }
    fun sauceCover(s: PizzaState) = s.sauce.size / inside.size.toFloat()
    fun cheeseCover(s: PizzaState) = s.cheese.size / inside.size.toFloat()

    /** Drops a topping where the finger let go. Anything may go on, as many as fit. */
    fun drop(s: PizzaState, kind: Int, x: Float, y: Float, turn: Float = 0f): PizzaState {
        if (s.stage != 3 || kind !in 0 until KINDS || hypot(x, y) > .86f || s.tops.size >= MAX_TOPS) return s
        return s.copy(tops = s.tops + PizzaTop(kind, x, y, turn))
    }
    /** Takes a topping back off. */
    fun lift(s: PizzaState, i: Int): PizzaState = if (s.stage != 3 || i !in s.tops.indices) s else s.copy(tops = s.tops.filterIndexed { j, _ -> j != i })

    /** Into the oven, or out of it. Out early is allowed: the pizza is just paler. */
    fun oven(s: PizzaState): PizzaState = when {
        s.stage != 4 -> s
        !s.inOven && s.bake < 1f -> s.copy(inOven = true)
        s.inOven -> s.copy(inOven = false)
        else -> s
    }
    /** Time in the oven; it stops by itself when the pizza is just right, so it never burns. */
    fun baking(s: PizzaState, seconds: Float): PizzaState {
        if (s.stage != 4 || !s.inOven) return s
        val b = (s.bake + seconds / BAKE_SECONDS).coerceAtMost(1f)
        return s.copy(bake = b, inOven = b < 1f)
    }
    const val BAKE_SECONDS = 6f

    /** A cut through the middle at [angle] degrees. Cuts that nearly match one already made are the same cut. */
    fun cut(s: PizzaState, angle: Float): PizzaState {
        if (s.stage != 5 || s.cuts.size >= MAX_CUTS) return s
        val a = ((angle % 180f) + 180f) % 180f
        if (s.cuts.any { val d = abs(it - a); minOf(d, 180f - d) < 14f }) return s
        return s.copy(cuts = s.cuts + a)
    }

    /** Whether the arrow to the next step may be pressed now. */
    fun canGoOn(s: PizzaState) = when (s.stage) { 0 -> false; 1 -> sauceCover(s) >= .12f; 2, 3, 5 -> true; 4 -> s.bake > 0f && !s.inOven; else -> false }
    fun goOn(s: PizzaState): PizzaState = if (canGoOn(s)) s.copy(stage = s.stage + 1, inOven = false) else s

    fun counts(s: PizzaState): List<Int> = (0 until KINDS).map { k -> s.tops.count { it.kind == k } }

    /** How happy the customer is: 3 when the pizza is just what they asked for, less when it is not quite. Always happy, never sad. */
    fun happiness(s: PizzaState): Int {
        val off = counts(s).zip(s.order).sumOf { (a, b) -> abs(a - b) } + (if ((cheeseCover(s) > .2f) != s.wantsCheese) 2 else 0) + (if (s.bake < .7f) 1 else 0) + (if (sauceCover(s) < .4f) 1 else 0)
        return when { off == 0 -> 3; off <= 2 -> 2; else -> 1 }
    }

    /** The customer eats; the next one comes in, or the level is done. */
    fun serve(s: PizzaState, seed: Int): PizzaState {
        if (s.stage != 6) return s
        val served = s.served + happiness(s)
        if (served.size >= s.need && !s.endless) return s.copy(served = served)
        val r = Random(seed); val (k, m, c) = shape(s.level, s.endless, s.pace); val (o, ch) = makeOrder(r, k, m, c)
        return PizzaState(s.level, s.endless, s.pace, customerFor(r, s), o, ch, served = if (s.endless) emptyList() else served, need = s.need, done = if (s.endless) s.done + 1 else s.done, hints = s.hints, seed = seed)
    }

    fun won(s: PizzaState) = !s.endless && s.served.size >= s.need
    fun stars(s: PizzaState) = if (s.served.isEmpty()) 1 else (s.served.sum().toFloat() / s.served.size).let { if (it >= 2.7f) 3 else if (it >= 1.8f) 2 else 1 }
    fun progress(s: PizzaState) = ((s.served.size + s.stage / 7f) / s.need).coerceIn(0f, 1f)

    fun hint(s: PizzaState): String? = when (s.stage) {
        0 -> "Rub the rolling pin back and forth over the dough to make it flat and round."
        1 -> "Rub the spoon all over the pizza to spread the red sauce."
        2 -> if (s.wantsCheese) "Rub the cheese all over the pizza. This customer likes cheese." else "This customer asked for no cheese. Press the green arrow to go on."
        3 -> { val c = counts(s); val k = (0 until KINDS).firstOrNull { c[it] != s.order[it] }
            if (k == null) "That is just what they asked for. Press the green arrow to bake it."
            else if (c[k] < s.order[k]) "The order wants ${s.order[k]} ${if (s.order[k] == 1) Names[k] else Plural[k]}. Drag ${s.order[k] - c[k]} more from the bowl onto the pizza."
            else "There are more ${Plural[k]} than the order wants. Drag one off the pizza." }
        4 -> if (s.inOven) "The pizza is baking. Wait for the bell, or tap the oven to take it out." else if (s.bake == 0f) "Tap the oven to put the pizza in." else "Press the green arrow to slice the pizza."
        5 -> "Swipe across the pizza to cut it into slices, then press the green arrow."
        else -> null
    }
}
