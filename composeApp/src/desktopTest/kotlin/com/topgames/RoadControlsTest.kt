package com.topgames

import com.topgames.core.GameCatalog500
import com.topgames.core.games.HillState
import com.topgames.core.games.Nitro
import com.topgames.core.games.NitroState
import com.topgames.ui.GameSaveJson
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class RoadControlsTest {
    @Test fun slideFromGasToBrakeWithoutLifting() {
        val g = assertNotNull(GameCatalog500.byId("hill_climb_buggy"))
        SportScreen("road-pedal", g, w = 360, h = 740, density = 1f).use { screen ->
            screen.drag(.8f, .7f, .18f, .7f, 1408) {
                screen.wait(1856)
                screen.shot("braking")
            }
            screen.store.onAppBackgrounded()
            val json = assertNotNull(screen.store.loadGameJson(g.id))
            val saved = GameSaveJson.decodeFromString(HillState.serializer(), json)
            assertTrue(saved.far in 4.1f..12f, "Sliding to brake should stop acceleration, got ${saved.far} m")
        }
    }

    @Test fun highwayShowsExactGoalBeforeStarting() {
        val g = assertNotNull(GameCatalog500.byId("highway_nitro"))
        SportScreen("road-target", g, w = 390, h = 825, density = 1f, level = 2).use { screen ->
            screen.shot("start")
            assertNotNull(screen.textCentre("Level 2  ·  Drive 1,760 m"), "Distance must match the finish line")
        }
    }

    @Test fun slideBetweenHighwayPedals() {
        val g = assertNotNull(GameCatalog500.byId("highway_nitro"))
        val initial = Nitro.new(1, false, 1).copy(nitro = 1f, nextCar = 10000f)
        val save = GameSaveJson.encodeToString(NitroState.serializer(), initial)
        SportScreen("road-switch", g, w = 360, h = 740, density = 1f, save = save).use { screen ->
            screen.drag(.35f, .84f, .65f, .84f, 448) {
                screen.wait(1104)
                screen.shot("nitro")
            }
            screen.store.onAppBackgrounded()
            val json = assertNotNull(screen.store.loadGameJson(g.id))
            val saved = GameSaveJson.decodeFromString(NitroState.serializer(), json)
            assertTrue(saved.nitro < .95f, "Nitro remained at ${saved.nitro}")
        }
    }
}
