package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.abs

/**
 * Something in the house that can be picked up: a doll, a pet or a toy. [x] is its middle and [y] its feet, in room units
 * (a room is [DollHouse.W] wide and [DollHouse.H] tall). [seat] is the seat it sits on, or -1.
 */
@Serializable
data class DollThing(val id: Int, val kind: Int, val room: Int, val x: Float, val y: Float, val pose: Int = 0, val seat: Int = -1, val flip: Boolean = false)

@Serializable
data class DollHouseState(
    val things: List<DollThing>,
    /** The room on screen. */
    val room: Int = 0,
    /** Touches that did something, since the house was new. */
    val play: Int = 0,
    /** Touches when this level began: a new room opens after [DollHouse.need] more. */
    val playAtLevel: Int = 0,
    val level: Int = 1,
    /** Lamps, curtains and doors that stay as they were left: "room/fixture". */
    val on: Set<String> = emptySet(),
    /** Presents given so far, after every room is open. */
    val gifts: Int = 0,
    val nextId: Int = 100,
    val endless: Boolean = false
) { val isUsable get() = things.isNotEmpty() && room in 0 until DollHouse.ROOMS }

/** A place where a doll can sit, lie, bathe or swing. */
data class DollSeat(val id: Int, val x: Float, val y: Float, val pose: Int, val reach: Float = 1.2f)
/** A surface things can stand on: a floor, a table top, a shelf. */
data class DollShelf(val y: Float, val x0: Float, val x1: Float)

object DollHouse {
    const val W = 12f
    const val H = 10f
    const val FLOOR = 9.15f
    /** Where the slide ends in the playroom. */
    const val SLIDE_FOOT = 6.3f
    const val ROOMS = 6
    val RoomNames = listOf("Kitchen", "Bedroom", "Bathroom", "Garden", "Playroom", "Music attic")

    // Kinds: people 0..4, pets 10..11, toys and things 20 and up.
    const val GIRL = 0; const val BOY = 1; const val MUM = 2; const val GRANDPA = 3; const val BABY = 4
    const val CAT = 10; const val PUPPY = 11
    const val TEDDY = 20; const val BALL = 21; const val PLANT = 22; const val CAKE = 23; const val DUCKY = 24; const val BOOK = 25
    const val APPLE = 26; const val VASE = 27; const val BLOCKS = 28; const val GUITAR = 29; const val TRAIN = 30; const val ROBOT = 31
    const val KITE = 32; const val DRUM = 33; const val TEAPOT = 34; const val SHIP = 35
    val Gifts = listOf(TRAIN, ROBOT, KITE, DRUM, TEAPOT, SHIP, TEDDY, BALL, GUITAR, BLOCKS)

    // Poses.
    const val STAND = 0; const val SIT = 1; const val LIE = 2; const val BATH = 3; const val SWING = 4; const val SLIDE = 5

    fun isPerson(kind: Int) = kind < 10
    fun isPet(kind: Int) = kind in 10..19
    fun alive(kind: Int) = kind < 20
    /** How tall a thing stands, in room units. */
    fun height(kind: Int) = when (kind) { GIRL, BOY -> 2.5f; MUM, GRANDPA -> 3.25f; BABY -> 1.6f; CAT -> 1.05f; PUPPY -> 1.2f; PLANT, VASE -> 1.3f; GUITAR -> 1.7f; TEDDY -> 1.1f; KITE -> 1.6f; else -> .85f }
    fun width(kind: Int) = when (kind) { MUM, GRANDPA -> 1.35f; GIRL, BOY -> 1.15f; BABY -> .9f; CAT, PUPPY -> 1.25f; CAKE, TRAIN, SHIP, BLOCKS -> 1.2f; GUITAR -> .8f; KITE -> 1.2f; else -> .85f }

    fun seats(room: Int): List<DollSeat> = when (room) {
        0 -> listOf(DollSeat(1, 4.55f, 7.05f, SIT), DollSeat(2, 8.95f, 7.05f, SIT))
        1 -> listOf(DollSeat(1, 2.65f, 6.8f, LIE, 1.8f), DollSeat(2, 5.55f, 6.8f, SIT, 1.0f), DollSeat(3, 9.5f, 7.25f, SIT))
        2 -> listOf(DollSeat(1, 3.4f, 7.35f, BATH, 1.6f), DollSeat(2, 5.2f, 7.35f, BATH, 1.2f))
        3 -> listOf(DollSeat(1, 8.75f, 6.7f, SWING, 1.4f), DollSeat(2, 3.05f, 7.95f, SIT))
        4 -> listOf(DollSeat(1, 3.0f, 4.4f, SLIDE, 1.4f), DollSeat(2, 8.35f, 7.4f, SIT))
        else -> listOf(DollSeat(1, 2.65f, 7.4f, SIT), DollSeat(2, 9.05f, 7.9f, SIT))
    }

    fun shelves(room: Int): List<DollShelf> = listOf(DollShelf(FLOOR, .2f, W - .2f)) + when (room) {
        0 -> listOf(DollShelf(5.95f, .55f, 3.35f), DollShelf(6.35f, 5.6f, 7.9f), DollShelf(3.35f, 5.2f, 8.2f))
        1 -> listOf(DollShelf(6.55f, 6.85f, 8.25f), DollShelf(3.6f, 8.9f, 11.3f))
        2 -> listOf(DollShelf(5.75f, 8.0f, 10.6f), DollShelf(3.4f, .9f, 2.9f))
        3 -> listOf(DollShelf(7.55f, 4.9f, 6.9f))
        4 -> listOf(DollShelf(3.5f, 7.4f, 11.2f), DollShelf(6.1f, 7.4f, 11.2f))
        else -> listOf(DollShelf(5.65f, 5.9f, 8.0f), DollShelf(3.45f, .6f, 3.0f))
    }

    /** Touches a level asks for before a new room opens: quick at first, a little more each time. */
    fun need(level: Int) = (18 + level.coerceIn(1, 7) * 8).coerceAtMost(70)
    /** Rooms open at this level. */
    fun open(s: DollHouseState) = if (s.endless) ROOMS else s.level.coerceIn(1, ROOMS - 1) + 1

    fun new(level: Int, endless: Boolean): DollHouseState {
        var id = 1
        fun t(kind: Int, room: Int, x: Float, y: Float = FLOOR, flip: Boolean = false) = DollThing(id++, kind, room, x, y, flip = flip)
        val things = listOf(
            t(GIRL, 0, 2.2f), t(MUM, 0, 6.7f, flip = true), t(CAKE, 0, 6.7f, 6.35f), t(APPLE, 0, 7.5f, 3.35f), t(TEAPOT, 0, 5.9f, 3.35f), t(CAT, 0, 10.4f),
            t(BOY, 1, 7.6f), t(TEDDY, 1, 7.5f, 6.55f), t(BOOK, 1, 9.6f, 3.6f), t(BALL, 1, 10.6f), t(GRANDPA, 1, 2.4f),
            t(BABY, 2, 7.0f), t(DUCKY, 2, 1.8f, 3.4f), t(PLANT, 2, 10.9f),
            t(PUPPY, 3, 3.9f), t(VASE, 3, 5.9f, 7.55f), t(BALL, 3, 6.9f),
            t(BLOCKS, 4, 5.4f), t(ROBOT, 4, 8.5f, 3.5f), t(TRAIN, 4, 9.6f, 6.1f),
            t(GUITAR, 5, 6.9f, 5.65f), t(DRUM, 5, 10.1f)
        )
        return DollHouseState(things, level = level, nextId = id, endless = endless, on = setOf("1/lamp", "0/curtain", "1/curtain"))
    }

    fun nearbySeat(s: DollHouseState, g: DollThing, x: Float, y: Float, room: Int = s.room): DollSeat? {
        if (!alive(g.kind)) return null
        return seats(room).filter { st ->
            abs(st.x - x) < st.reach && abs(st.y - y) < st.reach * 1.3f &&
                (st.pose != SWING && st.pose != SLIDE || isPerson(g.kind)) &&
                s.things.none { it.id != g.id && it.room == room && it.seat == st.id }
        }.minByOrNull { abs(it.x - x) + abs(it.y - y) }
    }

    /** Where something comes to rest when let go at ([x], [y]): a free seat close by, else the surface below. */
    fun drop(s: DollHouseState, id: Int, x: Float, y: Float, room: Int = s.room): DollHouseState {
        val g = s.things.firstOrNull { it.id == id } ?: return s
        val edge = maxOf(.5f, width(g.kind) * .5f + .06f)
        val cx = x.coerceIn(edge, W - edge)
        val seat = nearbySeat(s, g, cx, y, room)
        val moved = if (seat != null) g.copy(room = room, x = seat.x, y = seat.y, seat = seat.id, pose = seat.pose)
        else g.copy(room = room, x = cx, y = restY(room, cx, y), seat = -1, pose = STAND, flip = if (abs(cx - g.x) > .3f) cx < g.x else g.flip)
        return s.copy(things = s.things.map { if (it.id == id) moved else it })
    }

    /** Where a thing let go at ([x], [y]) comes to rest: on the floor it stays at that depth, higher up it lands on the
     *  first surface below, or falls to the floor. */
    fun restY(room: Int, x: Float, y: Float): Float =
        if (y >= BACK - .1f) y.coerceIn(FLOOR - .4f, FLOOR + .6f)
        else shelves(room).filter { it.y < BACK && x in it.x0..it.x1 && it.y >= y - .35f }.minOfOrNull { it.y } ?: FLOOR
    /** Where the back wall meets the floor. */
    const val BACK = 8.4f

    /** Carries something to another room, where it lands on the floor near the middle. */
    fun carry(s: DollHouseState, id: Int, room: Int): DollHouseState {
        val n = s.things.count { it.room == room }; val x = 6f + ((n % 5) - 2) * 1.2f
        return s.copy(things = s.things.map { if (it.id == id) it.copy(room = room, x = x, y = FLOOR, seat = -1, pose = STAND) else it })
    }

    /** One touch that did something. Says if it opened a level's worth of new play. */
    fun touch(s: DollHouseState): DollHouseState = s.copy(play = s.play + 1)
    fun levelDone(s: DollHouseState) = !s.endless && s.play - s.playAtLevel >= need(s.level)
    fun progress(s: DollHouseState) = if (s.endless) 1f else ((s.play - s.playAtLevel) / need(s.level).toFloat()).coerceIn(0f, 1f)

    fun toggle(s: DollHouseState, key: String) = s.copy(on = if (key in s.on) s.on - key else s.on + key)

    /** The house as it stands, moved on to a new level: after all rooms are open, each level brings a present. */
    fun atLevel(s: DollHouseState, level: Int): DollHouseState {
        if (s.endless || level <= s.level) return s.copy(level = maxOf(level, s.level))
        var next = s.copy(level = level, playAtLevel = s.play)
        val giftsDue = (level - (ROOMS - 1)).coerceAtLeast(0)
        // Two rotating surprise spaces per room. Keep old saves and toys that
        // children moved, and bound the work even when many levels are skipped.
        if (giftsDue <= next.gifts) return next
        val slots = ROOMS * 2
        val existing = minOf(slots, next.gifts)
        val firstId = next.nextId - existing
        val toys = next.things.toMutableList()
        var nextId = next.nextId
        for (slot in 0 until minOf(slots, giftsDue)) {
            val ordinal = slot + (giftsDue - 1 - slot) / slots * slots
            if (ordinal < next.gifts) continue
            val kind = Gifts[ordinal % Gifts.size]
            if (slot < existing) {
                val at = toys.indexOfFirst { it.id == firstId + slot }
                if (at >= 0) toys[at] = toys[at].copy(kind = kind)
            } else {
                toys += DollThing(nextId++, kind, slot % ROOMS, if (slot < ROOMS) 4.4f else 7.6f, FLOOR)
            }
        }
        next = next.copy(things = toys, gifts = giftsDue, nextId = nextId)
        return next
    }

    /** Everything that began in this room goes back to its place; visitors from other rooms stay where they are. */
    fun tidy(s: DollHouseState, room: Int): DollHouseState {
        val home = new(s.level, s.endless).things.filter { it.room == room }.associateBy { it.id }
        // Only what is in this room now: its own things go back to their places, visitors and things carried away stay.
        return s.copy(things = s.things.map { if (it.room == room) home[it.id] ?: it else it })
    }
}
