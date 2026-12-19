package com.topgames

import com.topgames.core.games.Nitro
import com.topgames.core.games.NitroCar
import com.topgames.core.games.NitroRun
import kotlin.math.abs
import kotlin.test.*

class NitroTrafficTest {
    @Test fun eachVehicleAppearsJustOnce() {
        val run = NitroRun(Nitro.new(2, false, 3))
        repeat(1200) {
            run.step(1f / 120)
            val ids = run.state.cars.map { it.id }
            assertEquals(ids.distinct(), ids, "Duplicate traffic at frame $it")
        }
    }

    @Test fun olderTrafficSavesResumeWithoutDuplicateCars() {
        val bus = NitroCar(1, 1.7f, 30f, 15f, 3, 0, spin = -12f)
        val run = NitroRun(Nitro.new(2, false, 3).copy(cars = listOf(bus, bus.copy(y = 31f)), nextId = 2))
        assertEquals(31f, run.state.cars.single().y)
        assertTrue(abs(run.state.cars.single().spin) <= 1f)
        assertEquals(run.state, run.before)
    }

    @Test fun bumpedBusStraightensBeforeProtectionEnds() {
        val base = Nitro.new(2, false, 3)
        val bus = NitroCar(1, base.x, 2f, 15f, 3, 0)
        val run = NitroRun(base.copy(cars = listOf(bus), nextId = 2, nextCar = 900f))
        run.step(1f / 120)
        assertEquals(1, run.state.crashes)
        assertTrue(abs(run.state.cars.single().spin) > 0f)
        repeat(240) { run.step(1f / 120) }
        assertEquals(0f, run.state.cars.single().spin)
    }

    @Test fun brakingTakesPriorityWithoutSpendingNitro() {
        val run = NitroRun(Nitro.new(1, false, 5))
        run.boosting = true
        run.braking = true
        repeat(48) { run.step(1f / 120) }
        assertFalse(run.boostOn)
        assertTrue(run.state.nitro >= .3f)
    }
}
