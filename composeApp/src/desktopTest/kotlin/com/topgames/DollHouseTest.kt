package com.topgames

import com.topgames.core.*
import com.topgames.core.games.DollHouse
import com.topgames.core.games.DollHouseState
import com.topgames.ui.GameSaveJson
import kotlin.test.*

class DollHouseTest {
    private val game get() = GameCatalog500.byId("penalty_kick")!!.copy(id = "kids_dollhouse_play", title = "Dolls House", subtitle = "Play in every room")

    @Test fun thingsSettleWhereTheyAreLetGo() {
        val s = DollHouse.new(1, false); val girl = s.things.first { it.kind == DollHouse.GIRL }
        // Near a kitchen chair: she sits on it.
        val sat = DollHouse.drop(s, girl.id, 4.7f, 7.2f).things.first { it.id == girl.id }
        assertEquals(DollHouse.SIT, sat.pose); assertEquals(4.55f, sat.x)
        // A second doll cannot take the same seat; she stands nearby instead.
        val mum = s.things.first { it.kind == DollHouse.MUM }
        val s2 = DollHouse.drop(DollHouse.drop(s, girl.id, 4.7f, 7.2f), mum.id, 4.6f, 7.1f)
        assertEquals(-1, s2.things.first { it.id == mum.id }.seat)
        // On the floor she keeps the depth she was let go at; in mid-air she lands on the table or the floor.
        assertEquals(9.4f, DollHouse.drop(s, girl.id, 3f, 9.4f).things.first { it.id == girl.id }.y)
        assertEquals(6.35f, DollHouse.drop(s, s.things.first { it.kind == DollHouse.CAKE }.id, 6.5f, 5.0f).things.first { it.kind == DollHouse.CAKE }.y)
        assertEquals(DollHouse.FLOOR, DollHouse.drop(s, girl.id, 10.5f, 2.0f).things.first { it.id == girl.id }.y)
        // A toy never sits on a chair.
        val ball = s.things.first { it.kind == DollHouse.BALL && it.room == 1 }; assertEquals(-1, DollHouse.drop(s.copy(room = 0), ball.id, 4.55f, 7.05f, 0).things.first { it.id == ball.id }.seat)
        // Into bed, into the bath.
        assertEquals(DollHouse.LIE, DollHouse.drop(s, girl.id, 2.9f, 6.6f, 1).things.first { it.id == girl.id }.pose)
        assertEquals(DollHouse.BATH, DollHouse.drop(s, girl.id, 3.5f, 7.0f, 2).things.first { it.id == girl.id }.pose)
        // Carried to another room through its button.
        val moved = DollHouse.carry(s, girl.id, 3).things.first { it.id == girl.id }; assertEquals(3, moved.room); assertEquals(DollHouse.STAND, moved.pose)
    }

    @Test fun playingOpensRoomsAndPresents() {
        var s = DollHouse.new(1, false); assertEquals(2, DollHouse.open(s))
        repeat(DollHouse.need(1) - 1) { s = DollHouse.touch(s) }; assertFalse(DollHouse.levelDone(s)); s = DollHouse.touch(s); assertTrue(DollHouse.levelDone(s))
        s = DollHouse.atLevel(s, 2); assertEquals(3, DollHouse.open(s)); assertFalse(DollHouse.levelDone(s))
        for (lv in 3..9) s = DollHouse.atLevel(s, lv)
        assertEquals(DollHouse.ROOMS, DollHouse.open(s)); assertEquals(4, s.gifts, "a present at each level once every room is open")
        assertTrue(DollHouse.need(40) <= 70, "levels never need too long")
        assertEquals(DollHouse.ROOMS, DollHouse.open(DollHouse.new(1, true)), "free play opens every room")
        // Tidy puts this room's own things back and leaves visitors alone.
        val girl = s.things.first { it.kind == DollHouse.GIRL }; val cat = s.things.first { it.kind == DollHouse.CAT }
        val messy = DollHouse.drop(DollHouse.carry(s, girl.id, 1), cat.id, 3f, 9.5f, 0)
        val tidy = DollHouse.tidy(messy, 0); assertEquals(10.4f, tidy.things.first { it.id == cat.id }.x); assertEquals(1, tidy.things.first { it.id == girl.id }.room)
        // Saved exactly as left.
        val back = GameSaveJson.decodeFromString(DollHouseState.serializer(), GameSaveJson.encodeToString(DollHouseState.serializer(), messy)); assertEquals(messy, back)
    }

    @Test fun longPlayKeepsSurpriseSlotsBounded() {
        val start = DollHouse.new(1, false)
        val later = DollHouse.atLevel(start, 1_000_000)
        assertEquals(999_995, later.gifts)
        assertEquals(start.things.size + 2 * DollHouse.ROOMS, later.things.size)
        assertEquals(later.things.size, later.things.map { it.id }.distinct().size)
        assertEquals(start.things, later.things.take(start.things.size))
        val again = DollHouse.atLevel(later, 1_000_001)
        assertEquals(later.things.size, again.things.size)
        assertEquals(1, again.things.zip(later.things).count { it.first.kind != it.second.kind })
        assertEquals(70, DollHouse.need(Int.MAX_VALUE))
        assertEquals(DollHouse.ROOMS, DollHouse.open(again.copy(level = Int.MAX_VALUE)))
        val mum = start.things.first { it.kind == DollHouse.MUM }
        val edge = DollHouse.drop(start, mum.id, -.5f, 9f).things.first { it.id == mum.id }
        assertTrue(edge.x >= DollHouse.width(mum.kind) / 2)
    }

    @Test fun playOnScreen() {
        // Where things are on a 1080 x 2340 phone, with the roof above the room.
        GameScreen("doll", game, false).use { s ->
            s.wait(1200); s.shot("start")
            s.tap(.85f, .59f); s.wait(300); s.tap(.835f, .73f); s.wait(300); s.shot("fridge")
            s.drag(.207f, .705f, .386f, .675f, 500); s.wait(700); s.shot("sit")
            s.drag(.549f, .694f, .3f, .75f, 600, hold = { s.shot("held") }); s.wait(500)
            s.tap(.376f, .472f); s.wait(300); s.tap(.249f, .596f); s.wait(300); s.tap(.78f, .333f); s.wait(200); s.tap(.147f, .352f); s.wait(400); s.shot("tap")
            s.tap(.265f, .806f); s.wait(900); s.shot("bedroom")
        }
        GameScreen("doll", game, true, level = 6).use { s ->
            s.wait(1200); s.shot("night")
            for ((i, x) in listOf(.265f, .42f, .577f, .733f, .89f).withIndex()) { s.tap(x, .806f); s.wait(900); s.shot("room${i + 1}"); s.tap(.5f, .55f); s.wait(500); s.shot("room${i + 1}tap") }
        }
        GameScreen("doll", game, false, endless = true).use { it.wait(1200); it.shot("endless") }
        GameScreen("doll", game, false, 1280, 800, 1f, level = 3).use { it.wait(1200); it.shot("desk") }
        GameScreen("doll", game, true, 2340, 1080, 2.75f, level = 4).use { it.wait(1200); it.shot("side") }
        GameScreen("doll", game, false, 720, 1280, 2.1f).use { it.wait(1200); it.shot("small") }
        GameScreen("doll", game, false, guide = true).use { s -> for (p in 0 until 4) { s.wait(1700); s.shot("guide$p"); s.tap(.68f, .735f); s.wait(500) } }
    }
}
