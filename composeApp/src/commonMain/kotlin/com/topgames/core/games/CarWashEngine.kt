package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.hypot
import kotlin.random.Random

/** A sticker on the vehicle, in the vehicle's own box (0..1 across and down). */
@Serializable
data class WashSticker(val kind: Int, val x: Float, val y: Float, val turn: Float = 0f)

/**
 * One vehicle at the car wash. The body is a grid of [CarWash.COLS] x [CarWash.ROWS] cells; each cell keeps how muddy,
 * soapy, wet and shiny it is (0..100). Any tool works at any time; the wash is done when the vehicle is clean, rinsed,
 * dry and shiny, and then stickers go on until the child drives it away.
 */
@Serializable
data class CarWashState(
    val level: Int = 1,
    val endless: Boolean = false,
    val vehicle: Int = 0,
    val paint: Int = 0,
    val mud: List<Int> = emptyList(),
    val foam: List<Int> = emptyList(),
    val wet: List<Int> = emptyList(),
    val shine: List<Int> = emptyList(),
    val stickers: List<WashSticker> = emptyList(),
    /** 0 washing, 1 stickers, 2 driven away. */
    val stage: Int = 0,
    val washed: Int = 0,
    val hints: Int = 0,
    val seed: Int = 1
) {
    val isUsable get() = vehicle in 0 until CarWash.VEHICLES && listOf(mud, foam, wet, shine).all { it.size == CarWash.CELLS && it.all { v -> v in 0..100 } } &&
        stage in 0..2 && stickers.size <= CarWash.MOST_STICKERS && level >= 1
}

object CarWash {
    const val COLS = 16; const val ROWS = 8; const val CELLS = COLS * ROWS
    const val SOAP = 0; const val BRUSH = 1; const val HOSE = 2; const val DRY = 3; const val POLISH = 4
    const val TOOLS = 5
    const val VEHICLES = 6
    const val STICKERS = 8
    const val MOST_STICKERS = 24
    val VehicleNames = listOf("little car", "pickup truck", "tractor", "bus", "camper van", "race car")
    val StepNames = listOf("Soap it up", "Scrub the mud", "Rinse it off", "Dry it", "Polish it", "Add stickers", "Off it goes")

    /** The body of each vehicle, as boxes (left, top, right, bottom) in its own 0..1 box. Cells inside count. */
    val Shapes: List<List<FloatArray>> = listOf(
        listOf(floatArrayOf(.04f, .42f, .96f, .86f), floatArrayOf(.22f, .1f, .74f, .46f)),                              // little car
        listOf(floatArrayOf(.03f, .4f, .97f, .84f), floatArrayOf(.08f, .06f, .44f, .44f)),                              // pickup: cab on the left
        listOf(floatArrayOf(.04f, .44f, .66f, .8f), floatArrayOf(.38f, .04f, .78f, .5f), floatArrayOf(.6f, .3f, .97f, .78f)), // tractor
        listOf(floatArrayOf(.02f, .06f, .98f, .84f)),                                                                   // bus
        listOf(floatArrayOf(.03f, .14f, .97f, .84f), floatArrayOf(.7f, .3f, .99f, .84f)),                               // camper van
        listOf(floatArrayOf(.02f, .5f, .98f, .86f), floatArrayOf(.3f, .26f, .66f, .54f))                                // race car
    )
    fun onBody(vehicle: Int, i: Int): Boolean { val x = (i % COLS + .5f) / COLS; val y = (i / COLS + .5f) / ROWS; return Shapes[vehicle].any { x >= it[0] && x <= it[2] && y >= it[1] && y <= it[3] } }
    fun body(vehicle: Int): List<Int> = (0 until CELLS).filter { onBody(vehicle, it) }

    fun vehicleFor(level: Int) = practiceIndex(level, VEHICLES, 89)
    /** How much of the body starts muddy: a little at first, most of it later. */
    fun muddy(level: Int) = (.3f + .06f * (level - 1)).coerceAtMost(.85f)

    fun new(level: Int, endless: Boolean, seed: Int, washed: Int = 0): CarWashState {
        val r = Random(seed); val vehicle = if (endless) r.nextInt(VEHICLES) else vehicleFor(level)
        val paint = if (endless) r.nextInt(8) else ((level - 1) / VEHICLES + level) % 8
        val body = body(vehicle); val mud = IntArray(CELLS)
        val want = (body.size * (if (endless) .3f + r.nextFloat() * .5f else muddy(level))).toInt().coerceAtLeast(4)
        var guard = 0
        while (body.count { mud[it] > 0 } < want && guard++ < 60) { // round splashes of mud, thick in the middle
            val c = body[r.nextInt(body.size)]; val cx = c % COLS; val cy = c / COLS; val rad = 1.5f + r.nextFloat() * 2.5f
            for (i in body) { val d = hypot((i % COLS - cx).toFloat(), (i / COLS - cy) * 1.4f); if (d <= rad) mud[i] = maxOf(mud[i], (100 - 30 * d / rad).toInt()) }
        }
        return CarWashState(level, endless, vehicle, paint, mud.toList(), List(CELLS) { 0 }, List(CELLS) { 0 }, List(CELLS) { 0 }, washed = washed, seed = seed)
    }

    private fun share(s: CarWashState, ok: (Int) -> Boolean): Float { val b = body(s.vehicle); return b.count(ok) / b.size.toFloat() }
    fun soaped(s: CarWashState) = share(s) { s.mud[it] <= 10 || s.foam[it] >= 40 } >= .9f
    fun scrubbed(s: CarWashState) = share(s) { s.mud[it] <= 10 } >= .95f
    fun rinsed(s: CarWashState) = scrubbed(s) && share(s) { s.foam[it] <= 10 } >= .95f
    fun dried(s: CarWashState) = rinsed(s) && share(s) { s.wet[it] <= 10 } >= .95f
    fun polished(s: CarWashState) = dried(s) && share(s) { s.shine[it] >= 80 } >= .92f
    /** The step the wash is on, 0..4, then 5 for stickers and 6 when it has gone. */
    fun step(s: CarWashState): Int = when { s.stage == 2 -> 6; s.stage == 1 -> 5; !soaped(s) && !scrubbed(s) -> SOAP; !scrubbed(s) -> BRUSH; !rinsed(s) -> HOSE; !dried(s) -> DRY; else -> POLISH }
    fun progress(s: CarWashState): Float {
        if (s.stage >= 1) return 1f
        val b = body(s.vehicle); val n = b.size.toFloat()
        val mud0 = b.count { s.mud[it] <= 10 } / n; val foam0 = b.count { s.foam[it] <= 10 } / n; val dry = b.count { s.wet[it] <= 10 } / n; val shine = b.count { s.shine[it] >= 80 } / n
        return ((mud0 * 2f + (if (scrubbed(s)) foam0 else 0f) + (if (rinsed(s)) dry else 0f) + (if (dried(s)) shine else 0f)) / 5f).coerceIn(0f, 1f)
    }

    /**
     * A tool passes over [cells]. Soap makes foam; the brush takes mud off where there is foam (and a little where there is
     * none, making foam as it goes); the hose rinses foam away and makes the body wet; drying takes the wet off; polish
     * makes a clean, dry body shine. When a step is nearly done, the last bits finish by themselves.
     */
    fun use(s: CarWashState, tool: Int, cells: Collection<Int>, power: Int = 34): CarWashState {
        if (s.stage != 0 || cells.isEmpty()) return s
        val mud = s.mud.toIntArray(); val foam = s.foam.toIntArray(); val wet = s.wet.toIntArray(); val shine = s.shine.toIntArray()
        for (i in cells) { if (i !in 0 until CELLS || !onBody(s.vehicle, i)) continue
            when (tool) {
                SOAP -> foam[i] = (foam[i] + power).coerceAtMost(100)
                BRUSH -> if (foam[i] > 0) { mud[i] = (mud[i] - power * 6 / 5).coerceAtLeast(0); foam[i] = maxOf(foam[i], 50) } else { mud[i] = (mud[i] - power / 3).coerceAtLeast(0); foam[i] = (foam[i] + power / 2).coerceAtMost(100) }
                HOSE -> { foam[i] = (foam[i] - power * 3 / 2).coerceAtLeast(0); mud[i] = (mud[i] - power / 4).coerceAtLeast(0); wet[i] = 100; shine[i] = 0 }
                DRY -> wet[i] = (wet[i] - power * 3 / 2).coerceAtLeast(0)
                POLISH -> if (mud[i] <= 10 && foam[i] <= 10 && wet[i] <= 20) shine[i] = (shine[i] + power * 3 / 2).coerceAtMost(100)
            }
        }
        var n = s.copy(mud = mud.toList(), foam = foam.toList(), wet = wet.toList(), shine = shine.toList())
        // Nearly done counts as done: the last specks tidy themselves away.
        if (scrubbed(n)) n = n.copy(mud = List(CELLS) { 0 })
        if (rinsed(n)) n = n.copy(foam = List(CELLS) { 0 })
        if (dried(n)) n = n.copy(wet = List(CELLS) { 0 })
        if (polished(n)) n = n.copy(shine = List(CELLS) { if (onBody(s.vehicle, it)) 100 else 0 }, stage = 1)
        return n
    }

    fun stick(s: CarWashState, kind: Int, x: Float, y: Float, turn: Float = 0f): CarWashState =
        if (s.stage != 1 || kind !in 0 until STICKERS) s else s.copy(stickers = (s.stickers + WashSticker(kind, x.coerceIn(0f, 1f), y.coerceIn(0f, 1f), turn)).takeLast(MOST_STICKERS))
    fun unstick(s: CarWashState, index: Int): CarWashState = if (s.stage != 1 || index !in s.stickers.indices) s else s.copy(stickers = s.stickers.filterIndexed { i, _ -> i != index })
    fun moveSticker(s: CarWashState, index: Int, x: Float, y: Float): CarWashState = if (s.stage != 1 || index !in s.stickers.indices) s
        else s.copy(stickers = s.stickers.mapIndexed { i, k -> if (i == index) k.copy(x = x.coerceIn(0f, 1f), y = y.coerceIn(0f, 1f)) else k })

    /** Off it goes. In levels that wins; in endless the next vehicle rolls in. */
    fun drive(s: CarWashState, seed: Int): CarWashState = when {
        s.stage != 1 -> s
        s.endless -> new(s.level, true, seed, s.washed + 1)
        else -> s.copy(stage = 2, washed = s.washed + 1)
    }
    fun won(s: CarWashState) = !s.endless && s.stage == 2
    fun stars(s: CarWashState) = if (s.hints == 0) 3 else if (s.hints <= 2) 2 else 1

    fun hint(s: CarWashState): String = when (step(s)) {
        SOAP -> "Pick the sponge and rub it over the mud to make lots of bubbles."
        BRUSH -> "Now the brush: scrub the soapy mud away."
        HOSE -> "Spray the water to rinse all the bubbles off."
        DRY -> "Pick the dryer and blow the water away."
        POLISH -> "Rub the cloth all over to make it shine."
        5 -> "Drag stickers onto it, then tap the flag to drive away."
        else -> "Here comes the next one!"
    }
}
