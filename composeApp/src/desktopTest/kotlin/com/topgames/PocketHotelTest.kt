package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.math.hypot
import kotlin.test.*

class PocketHotelTest {
    /** Goes to whatever needs doing most, a little lazily. Returns the seconds it took, or null if the level never ended. */
    internal fun play(s: HotelState, most: Int, until: (HotelState) -> Boolean = PocketHotel::done): Float? {
        var f = PocketHotel.floor(s); var time = 0f; var think = 0f; val dt = 1f / 60f
        while (!until(s)) { if (time > most) return null; time += dt; think -= dt
            if (think <= 0f) { think = .5f; val m = PocketHotel.boss(s); PocketHotel.wish(s)?.let { (_, x, y) -> if (hypot(m.x - x, m.y - y) > .4f) PocketHotel.send(s, f, x, y) } }
            if (PocketHotel.step(s, f, dt)) f = PocketHotel.floor(s); s.events.clear()
            assertTrue(s.coins >= 0); assertTrue(s.pads.size <= 2); assertTrue(s.guests.size < 22)
            for (g in s.guests) { assertTrue(g.x in -.1f..13.1f && g.y in -.1f..15.6f, "a guest left the hotel: $g"); if (g.act == PocketHotel.SLEEP) assertEquals(1, s.rooms[g.room].mess) }
        }
        return time
    }

    @Test fun everyHotelCanBeFinished() {
        for (seed in 1..3) println("seed $seed seconds " + (1..24).joinToString(" ") { n -> val s = PocketHotel.new(n, seed, false); val t = assertNotNull(play(s, 1500), "hotel $n seed $seed stuck: open ${s.opened}/${s.wantOpen} guests ${s.happy}/${s.wantGuests} coins ${s.coins} pads ${s.pads} wish ${PocketHotel.wish(s)}"); "$n:${t.toInt()}(${PocketHotel.stars(s)})" })
    }
    @Test fun endlessGoesOnToNewHotels() { val s = PocketHotel.new(1, 5, true); val t = assertNotNull(play(s, 9000) { it.hotel >= 3 }, "stuck in hotel ${s.hotel}, pads ${s.pads}, coins ${s.coins}"); println("endless: third hotel after ${(t / 60).toInt()} minutes, ${s.happy} guests, ${s.earned} earned") }

    /** Somebody who only stands behind the desk and never tidies up must still never lose anything. */
    @Test fun doingNothingIsNeverPunished() { val s = PocketHotel.new(2, 3, false); var f = PocketHotel.floor(s); repeat(60 * 240) { if (PocketHotel.step(s, f, 1f / 60)) f = PocketHotel.floor(s) }; assertTrue(s.coins >= 0); assertTrue(s.guests.count { it.act == PocketHotel.WAIT } in 1..3, "the queue waits kindly"); assertNotNull(play(s, 1500)) }

    @Test fun waysLeadEverywhere() { val s = PocketHotel.new(1, 1, false); s.rooms.forEach { it.open = true }; s.cafe = true; s.pool = true; val f = PocketHotel.floor(s)
        val spots = (0..5).map { PocketHotel.middle(it) } + PocketHotel.Seats + PocketHotel.Beds + listOf(6.75f to 5.5f, 1.75f to 1.4f, 11f to 4.6f, 7f to 15f) + listOf("room0", "room4", "desk", "cafe", "pool", "cleaner", "waiter", "next").map { PocketHotel.padAt(it) }
        for ((x, y) in spots) { val w = PocketHotel.way(f, 7f, 12f, x, y); assertTrue(w.size >= 2 && hypot(w[w.size - 2] - x, w.last() - y) < .01f, "no way to $x $y") }
        assertEquals(s, GameSaveJson.decodeFromString(HotelState.serializer(), GameSaveJson.encodeToString(HotelState.serializer(), s))) }

    private fun busy(n: Int, theme: Int): HotelState { val s = PocketHotel.new(n, 7, false); s.theme = theme; s.rooms.forEachIndexed { k, r -> if (k != 5) r.open = true; r.stars = 1 + k % 4 }; s.cafe = true; s.pool = true; s.plan.clear(); s.pads = mutableListOf(HotelPad("room5", 95), HotelPad("waiter", 110)); if (s.workers.none { it.job == 1 }) s.workers += HotelWorker(1, 6.75f, 5.4f); s.workers += HotelWorker(2, 4.8f, 6.4f); s.coins = 60; s.opened = 2
        var f = PocketHotel.floor(s); repeat(60 * 70) { PocketHotel.step(s, f, 1f / 60) }; s.events.clear(); s.coins = 64; return s }

    @Test fun playOnScreen() {
        val g = GameCatalog500.byId("pocket_hotel_tycoon")!!; val json = { s: HotelState -> GameSaveJson.encodeToString(HotelState.serializer(), PocketHotel.copy(s)) }
        GameScreen("hotel", g, false).use { s -> s.wait(2500); s.shot("start"); repeat(3) { s.tap(.14f, .94f); s.wait(2500) }; s.shot("early"); s.press(.5f, .6f); s.wait(40); s.drag(.5f, .6f, .62f, .55f, 400) { s.shot("walk") } }
        GameScreen("hotel", g, false, level = 9, save = json(busy(9, 0))).use { s -> s.wait(1500); s.shot("sea"); s.tap(.14f, .94f); s.wait(1800); s.shot("sea2") }
        for ((n, w) in listOf("mountain", "city", "desert", "snow", "forest").withIndex()) GameScreen("hotel", g, n % 2 == 1, level = 10, save = json(busy(10, n + 1))).use { it.wait(1100); it.shot(w) }
        GameScreen("hotel", g, false, 1280, 800, 1f, level = 9, save = json(busy(9, 2))).use { it.wait(900); it.shot("desk") }
        GameScreen("hotel", g, true, 2340, 1080, 2.75f, level = 9, save = json(busy(9, 0))).use { it.wait(900); it.shot("side") }
        GameScreen("hotel", g, false, 720, 1280, 2.1f, level = 9, save = json(busy(9, 3))).use { it.wait(900); it.shot("small") }
        GameScreen("hotel", g, false, endless = true).use { it.wait(900); it.shot("free") }
        GameScreen("hotel", g, false, guide = true).use { for (p in 1..4) { it.wait(1900); it.shot("guide$p"); it.tap(.65f, .741f); it.wait(500) } }
    }
}
