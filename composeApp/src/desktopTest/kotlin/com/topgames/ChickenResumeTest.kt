package com.topgames

import com.topgames.core.GameCatalog500
import com.topgames.core.games.ChickenCrossRules
import com.topgames.ui.GameSaveJson
import com.topgames.ui.games.ChickenCrossSave
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class ChickenResumeTest {
    @Test fun aHopAutosavesWithoutLeavingTheGame() {
        val game = GameCatalog500.byId("chicken_road_2p")!!
        for (endless in listOf(false, true)) {
            val solo = ChickenCrossRules.new(1, endless, 0, 1)
            val race = ChickenCrossRules.new(1, endless, 1, 9)
            val codec = ChickenCrossSave.serializer()
            val start = GameSaveJson.encodeToString(codec, ChickenCrossSave(solo, race))
            SportScreen("chicken-auto", game, w = 330, h = 670, density = 1f, endless = endless, save = start).use { v ->
                v.tap(.5f, .55f)
                v.wait(640)
                val json = assertNotNull(v.store.loadGameJson(v.store.saveSlotFor(game.id)))
                val saved = GameSaveJson.decodeFromString(codec, json)
                assertTrue(assertNotNull(saved.solo).birds.single().best > solo.birds.single().best)
                assertEquals(race, saved.race)
            }
        }
    }
}
