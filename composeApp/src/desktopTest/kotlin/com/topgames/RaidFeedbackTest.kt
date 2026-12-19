package com.topgames

import androidx.compose.ui.geometry.Offset
import com.topgames.core.games.Kabaddi
import com.topgames.ui.games.raidKnob
import kotlin.test.*

class RaidFeedbackTest {
    @Test fun thumbCentreAndRadiusScaleWithDensity() {
        val origin = Offset(130f, 210f)
        for (density in listOf(1f, 2f, 2.75f, 4f)) {
            assertEquals(origin, raidKnob(origin, Offset.Zero, density))
            assertEquals(origin, raidKnob(origin, Offset(3f, 2f) * density, density))
            val edge = raidKnob(origin, Offset(60f, 80f) * density, density)
            assertEquals(56f * density, (edge - origin).getDistance(), .001f)
        }
    }

    @Test fun tackleCueAgreesWithTheActualDive() {
        val s = Kabaddi.duel(33)
        s.phase = 1
        val guard = s.men.first { it.team == 1 }
        val r = Kabaddi.raider(s)
        assertFalse(Kabaddi.canTackle(s, 1))
        guard.x = r.x
        guard.y = r.y - .16f
        assertFalse(Kabaddi.canTackle(s, 0))
        assertTrue(Kabaddi.canTackle(s, 1))
        assertTrue(Kabaddi.tackle(s, 1))
        assertFalse(Kabaddi.canTackle(s, 1), "The same guard cannot dive twice")
    }

    @Test fun defenderReleasesAfterEscape() {
        for (local in listOf(false, true)) {
            val s = if (local) Kabaddi.duel(16) else Kabaddi.new(1, 16, false)
            s.phase = 1
            val guard = s.men.first { it.team != s.turn }
            val r = Kabaddi.raider(s)
            guard.x = r.x
            guard.y = Kabaddi.MID - .04f
            r.y = guard.y
            Kabaddi.step(s, .016f)
            assertTrue(guard.hold)
            r.x = .9f
            Kabaddi.step(s, .016f)
            assertFalse(guard.hold, "A separated defender should recover their stance")
        }
    }

    @Test fun aScorelessReturnHasNoCelebratingSide() {
        val s = Kabaddi.new(1, 6, false)
        s.phase = 1
        s.entered = true
        Kabaddi.step(s, .016f)
        assertEquals(2, s.phase)
        assertEquals(0, s.us + s.them)
        assertEquals(-1, s.scored)
        assertEquals("Empty raid", s.said)
    }

    @Test fun aDrawAlsoSwitchesTheOpeningTeam() {
        val first = Kabaddi.duel(11)
        val next = Kabaddi.duel(19, first.copy(us = 4, them = 4, over = true))
        assertEquals(1, next.turn)
        assertEquals(0, next.p1 + next.p2)
    }
}
