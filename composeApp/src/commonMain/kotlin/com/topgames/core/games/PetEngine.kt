package com.topgames.core.games

import kotlin.math.sqrt
import kotlin.random.Random
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

/** One care goal of a level: do [kind] [need] times (or reach [need] points in a mini-game). */
@Serializable data class PetTask(val kind: Int, val need: Int, var have: Int = 0)

/** Something falling in Catch, or floating up in Bubbles. */
@Serializable data class PetThing(var x: Float, var y: Float, var v: Float, val kind: Int, var gone: Float = -1f)

/** A mini-game being played: [kind] Pet.CATCH or Pet.BUBBLES. */
@Serializable data class PetPlay(val kind: Int, var time: Float = 0f, var score: Int = 0, var at: Float = .5f, var spawn: Float = 0f, val things: MutableList<PetThing> = mutableListOf(), var miss: Int = 0)

/** The pet, kept for good between levels and visits. Needs run 0..100, 100 being best. */
@Serializable data class PetState(
    val seed: Int, var hunger: Float = 80f, var clean: Float = 80f, var joy: Float = 80f, var rest: Float = 80f, var seen: Long = 0L,
    var coins: Int = 10, var hats: MutableList<Int> = mutableListOf(), var hat: Int = -1, var room: Int = 0, var asleep: Boolean = false, var soap: Float = 0f,
    var level: Int = 1, var endless: Boolean = false, var tasks: MutableList<PetTask> = mutableListOf(), var love: Int = 0, var days: Int = 0, var play: PetPlay? = null,
    var flies: MutableList<Float> = mutableListOf(), var flyWait: Float = 0f, var age: Float = 0f, var fed: Int = 0
) { @Transient val events = ArrayList<String>(); @Transient var dice = Random(seed + 7); @Transient var tickled = 0f; @Transient var munch = 0f }

object Pet {
    const val KITCHEN = 0; const val BATH = 1; const val PLAYROOM = 2; const val BEDROOM = 3; const val GARDEN = 4
    const val FEED = 0; const val WASH = 1; const val GAMES = 2; const val SLEEP = 3; const val TICKLE = 4; const val CATCH = 5; const val BUBBLES = 6; const val HAPPY = 7; const val HAT = 8; const val FLIES = 9
    val RoomNames = listOf("Kitchen", "Bathroom", "Play room", "Bedroom", "Garden")
    val Foods = listOf("Apple", "Carrot soup", "Cookie", "Milk", "Cake"); val FoodCost = intArrayOf(0, 2, 2, 1, 5)
    private val FoodFill = floatArrayOf(18f, 32f, 12f, 14f, 22f); private val FoodJoy = floatArrayOf(2f, 3f, 10f, 3f, 16f); private val FoodRest = floatArrayOf(0f, 2f, 0f, 8f, 0f)
    val HatNames = listOf("Bow", "Cap", "Flower crown", "Party hat", "Woolly hat", "Pirate hat", "Wizard hat", "Crown"); val HatCost = intArrayOf(8, 12, 16, 20, 25, 32, 40, 60)
    const val GAME_TIME = 30f
    /** Per hour, when awake. Slow on purpose: the pet is fine if you look in twice a day. */
    private const val HUNGER_H = 7f; private const val CLEAN_H = 4f; private const val JOY_H = 6f; private const val REST_H = 4f
    /** Time away never takes a need below this. */
    const val FLOOR = 35f

    fun new(seed: Int, now: Long) = PetState(seed, seen = now).also { plan(it, 1, false) }
    fun roomOpen(s: PetState, room: Int) = room != GARDEN || s.endless || s.level >= 4
    fun hatOpen(s: PetState, hat: Int) = s.endless || s.level >= 2 + hat
    fun mood(s: PetState) = (s.hunger + s.clean + s.joy + s.rest) / 4f
    /** What the pet would ask for first, or -1 when all is well. */
    fun wish(s: PetState): Int { val low = listOf(s.hunger to FEED, s.clean to WASH, s.joy to GAMES, s.rest to SLEEP).minBy { it.first }; return if (low.first < 55f) low.second else -1 }

    /** Sets the care goals for a level; the same level always asks for the same things. */
    fun plan(s: PetState, level: Int, endless: Boolean) { s.level = level; s.endless = endless; s.play = null; s.tasks = if (endless) mutableListOf() else tasks(level).toMutableList() }
    fun tasks(level: Int): List<PetTask> { val r = Random(level * 977 + 3); val n = level
        val first = when (n) { 1 -> listOf(PetTask(FEED, 1), PetTask(TICKLE, 3)); 2 -> listOf(PetTask(WASH, 1), PetTask(FEED, 2)); 3 -> listOf(PetTask(GAMES, 1), PetTask(TICKLE, 5)); 4 -> listOf(PetTask(SLEEP, 1), PetTask(FLIES, 3)); 5 -> listOf(PetTask(CATCH, 8), PetTask(FEED, 2)); 6 -> listOf(PetTask(BUBBLES, 10), PetTask(HAT, 1)); else -> null }
        if (first != null) return first
        val pool = mutableListOf(FEED, WASH, GAMES, TICKLE, CATCH, BUBBLES, FLIES, SLEEP, HAPPY, HAT).shuffled(r); val k = if (n < 15) 3 else 4; val step = (n - 6) / 4
        return pool.take(k).map { when (it) { FEED -> PetTask(it, 2 + minOf(step, 3)); WASH -> PetTask(it, 1 + minOf(step / 2, 1)); GAMES -> PetTask(it, 1 + minOf(step / 2, 2)); TICKLE -> PetTask(it, 5 + minOf(step, 5)); CATCH -> PetTask(it, minOf(10 + step * 2, 26)); BUBBLES -> PetTask(it, minOf(12 + step * 2, 30)); FLIES -> PetTask(it, minOf(3 + step, 8)); else -> PetTask(it, 1) } } }
    fun done(s: PetState) = !s.endless && s.tasks.isNotEmpty() && s.tasks.all { it.have >= it.need }
    fun stars(s: PetState) = if (mood(s) >= 75f) 3 else if (mood(s) >= 55f) 2 else 1
    private fun count(s: PetState, kind: Int, n: Int = 1, set: Boolean = false) { for (t in s.tasks) if (t.kind == kind && t.have < t.need) { t.have = if (set) maxOf(t.have, n) else t.have + n; if (t.have >= t.need) s.events += "task" } }
    private fun cared(s: PetState, n: Int) { s.love += n; if (s.endless && s.love / 100 > s.days) { s.days = s.love / 100; s.coins += 5; s.events += "friend" } }

    /** Coming back after time away. Needs fall with real time, but never below [FLOOR], and a long sleep does the pet good. Returns hours away. */
    fun wake(s: PetState, now: Long): Float { val h = ((now - s.seen).coerceAtLeast(0L) / 3_600_000.0).toFloat().coerceAtMost(24f * 60); s.seen = now; if (h < .02f) return h
        fun down(v: Float, rate: Float) = if (v <= FLOOR) v else maxOf(FLOOR, v - rate * h)
        s.hunger = down(s.hunger, HUNGER_H); s.clean = down(s.clean, CLEAN_H); s.joy = down(s.joy, JOY_H); s.rest = if (s.asleep) minOf(100f, s.rest + 30f * h) else down(s.rest, REST_H)
        if (h > 6f) s.asleep = false; s.play = null; s.soap = 0f; if (h > 1f) { s.joy = minOf(100f, s.joy + 6f); s.events += "missed" }; return h }

    /** In play. [dt] seconds; needs drift at the hourly rate, a sleeping pet rests quickly, the garden cheers it up. */
    fun step(s: PetState, dt: Float, now: Long) { s.seen = now; s.age += dt; if (s.tickled > 0f) s.tickled -= dt; if (s.munch > 0f) s.munch -= dt; val h = dt / 3600f
        if (s.asleep) { s.rest = minOf(100f, s.rest + dt * 4.5f); if (s.rest >= 100f) { s.asleep = false; s.events += "awake"; count(s, SLEEP); cared(s, 10) } }
        else { s.rest = maxOf(0f, s.rest - REST_H * h) }
        s.hunger = maxOf(0f, s.hunger - HUNGER_H * h); s.clean = maxOf(0f, s.clean - CLEAN_H * h); s.joy = maxOf(0f, s.joy - JOY_H * h)
        if (s.room == GARDEN && !s.asleep) { s.joy = minOf(100f, s.joy + dt * .25f); s.flyWait -= dt; if (s.flyWait <= 0f && s.flies.size < 3) { s.flyWait = 2.5f; s.flies += s.dice.nextFloat() } }
        if (!s.endless) { val happy = s.hunger >= 70f && s.clean >= 70f && s.joy >= 70f && s.rest >= 70f; if (happy) count(s, HAPPY) }
        s.play?.let { game(s, it, dt) } }

    // A pet can arrive full from the previous level. Give it a short play break
    // without granting any food credit or making an endless source of rewards.
    fun canFetch(s: PetState) = s.room == KITCHEN && !s.endless && !s.asleep && s.play == null &&
        s.hunger >= 96f && s.tasks.any { it.kind == FEED && it.have < it.need }

    fun fetch(s: PetState): Boolean {
        if (!canFetch(s)) return false
        s.hunger -= 20f
        s.joy = minOf(100f, s.joy + 4f)
        return true
    }

    fun feed(s: PetState, food: Int): Boolean { if (s.asleep || s.play != null) return false; if (s.hunger >= 96f) { s.events += "full"; return false }; if (s.coins < FoodCost[food]) { s.events += "poor"; return false }
        s.coins -= FoodCost[food]; s.hunger = minOf(100f, s.hunger + FoodFill[food]); s.joy = minOf(100f, s.joy + FoodJoy[food]); s.rest = minOf(100f, s.rest + FoodRest[food]); s.clean = maxOf(0f, s.clean - 2f); s.munch = 1.1f; s.fed++
        s.events += "munch"; count(s, FEED); cared(s, 4); return true }
    /** Rubbing with the sponge: [far] is how far it moved, in pet heights. Once the pet is all soapy, the shower rinses it clean. */
    fun scrub(s: PetState, far: Float): Boolean { if (s.asleep || s.play != null || s.soap >= 100f) return false; s.soap = minOf(100f, s.soap + far * 26f); if (s.soap >= 100f) { s.events += "soapy" }; return true }
    fun rinse(s: PetState): Boolean { if (s.soap < 100f) return false; s.soap = 0f; s.clean = 100f; s.joy = minOf(100f, s.joy + 6f); s.events += "rinse"; count(s, WASH); cared(s, 8); return true }
    fun tickle(s: PetState): Boolean { if (s.play != null) return false; if (s.asleep) { s.events += "snore"; return false }; if (s.tickled > 0f) return false; s.tickled = .45f; s.joy = minOf(100f, s.joy + 2.5f); s.events += "giggle"; count(s, TICKLE); cared(s, 1); return true }
    fun bed(s: PetState): Boolean { if (s.play != null) return false; if (s.asleep) { s.asleep = false; s.events += "awake"; return true }; if (s.rest >= 97f) { s.events += "notsleepy"; return false }; s.asleep = true; s.events += "sleep"; return true }
    fun catchFly(s: PetState, i: Int): Boolean { if (i !in s.flies.indices || s.asleep) return false; s.flies.removeAt(i); s.coins += 1; s.joy = minOf(100f, s.joy + 3f); s.events += "fly"; count(s, FLIES); cared(s, 2); return true }
    fun buy(s: PetState, hat: Int): Boolean { if (hat in s.hats) { s.hat = if (s.hat == hat) -1 else hat; s.events += "wear"; if (s.hat >= 0) count(s, HAT); return true }; if (!hatOpen(s, hat) || s.coins < HatCost[hat]) { s.events += "poor"; return false }
        s.coins -= HatCost[hat]; s.hats += hat; s.hat = hat; s.events += "hat"; count(s, HAT); cared(s, 6); return true }
    fun go(s: PetState, room: Int): Boolean { if (!roomOpen(s, room) || s.play != null) return false; if (s.asleep && room != BEDROOM) s.asleep = false; s.room = room; s.soap = 0f; return true }

    // ==================== MINI-GAMES ====================

    fun start(s: PetState, kind: Int): Boolean { if (s.asleep || s.play != null) return false; if (s.rest < 12f) { s.events += "tired"; return false }; s.play = PetPlay(kind); s.events += "start"; return true }
    /** Catch: where the pet stands, 0..1 across. */
    fun move(s: PetState, x: Float) { s.play?.let { if (it.kind == CATCH) it.at = x.coerceIn(.08f, .92f) } }
    /** Bubbles: a tap at x, y (0..1 of the play area). */
    fun pop(s: PetState, x: Float, y: Float): Boolean { val p = s.play ?: return false; if (p.kind != BUBBLES) return false
        val b = p.things.filter { it.gone < 0f }.minByOrNull { (it.x - x) * (it.x - x) + (it.y - y) * (it.y - y) } ?: return false; val r = if (b.kind == 1) .11f else .085f
        if (sqrt((b.x - x) * (b.x - x) + (b.y - y) * (b.y - y)) > r) return false; b.gone = 0f; p.score += if (b.kind == 1) 3 else 1; s.events += if (b.kind == 1) "gold" else "pop"; return true }
    private fun game(s: PetState, p: PetPlay, dt: Float) { val r = s.dice; p.time += dt; val late = p.time / GAME_TIME
        for (t in p.things) if (t.gone >= 0f) t.gone += dt; p.things.removeAll { it.gone > .5f }
        if (p.time >= GAME_TIME) { finish(s, p); return }
        p.spawn -= dt
        if (p.kind == CATCH) { if (p.spawn <= 0f) { p.spawn = 1.0f - late * .45f; val k = if (r.nextFloat() < .12f) 1 else if (r.nextFloat() < .12f + late * .1f) 2 else 0; p.things += PetThing(.1f + r.nextFloat() * .8f, -.05f, .32f + late * .25f + r.nextFloat() * .08f, k) }
            for (t in p.things) { if (t.gone >= 0f) continue; t.y += t.v * dt
                if (t.y > .80f && t.y < .90f && kotlin.math.abs(t.x - p.at) < .11f) { t.gone = 0f; if (t.kind == 2) { p.score = maxOf(0, p.score - 1); s.events += "yuck" } else { p.score += if (t.kind == 1) 3 else 1; s.events += if (t.kind == 1) "gold" else "catch" } }
                else if (t.y > 1.05f) { t.gone = .5f; if (t.kind != 2) p.miss++ } } }
        else { if (p.spawn <= 0f) { p.spawn = .55f - late * .2f; p.things += PetThing(.1f + r.nextFloat() * .8f, 1.08f, .16f + late * .12f + r.nextFloat() * .05f, if (r.nextFloat() < .1f) 1 else 0) }
            for (t in p.things) { if (t.gone >= 0f) continue; t.y -= t.v * dt; t.x += kotlin.math.sin((p.time + t.v * 40f) * 2.2f) * dt * .04f; if (t.y < -.08f) t.gone = .5f } } }
    private fun finish(s: PetState, p: PetPlay) { s.play = null; val coins = 2 + p.score / 2; s.coins += coins; s.joy = minOf(100f, s.joy + 22f); s.rest = maxOf(0f, s.rest - 8f); s.hunger = maxOf(0f, s.hunger - 6f); s.clean = maxOf(0f, s.clean - 5f)
        count(s, GAMES); count(s, p.kind, p.score, set = true); cared(s, 6 + p.score / 2); s.events += "end:${p.score}:$coins" }
    fun copy(s: PetState) = s.copy(hats = s.hats.toMutableList(), tasks = s.tasks.map { it.copy() }.toMutableList(), flies = s.flies.toMutableList(), play = s.play?.let { p -> p.copy(things = p.things.map { it.copy() }.toMutableList()) })
}
