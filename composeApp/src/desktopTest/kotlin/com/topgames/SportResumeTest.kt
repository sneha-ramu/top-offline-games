package com.topgames

import com.topgames.core.GameCatalog500
import com.topgames.core.games.FairwayState
import com.topgames.core.games.FieldGoalState
import com.topgames.core.games.Golf
import com.topgames.ui.GameSaveJson
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class SportResumeTest {
    @Test fun oneMoveFlickKicksButATapDoesNot() {
        val game = GameCatalog500.byId("american_football_fg")!!
        SportScreen("quick-kick", game, w = 360, h = 760, density = 1f).use { v ->
            v.tap(.5f, .8f)
            v.wait(640)
            v.drag(.5f, .81f, .5f, .46f, 16)
            v.wait(5600)
            v.store.onAppBackgrounded()
            val json = assertNotNull(v.store.loadGameJson(game.id))
            val state = GameSaveJson.decodeFromString(FieldGoalState.serializer(), json)
            assertEquals(listOf(true), state.results)
        }
    }

    @Test fun holeSavedDuringLastStrokeReturnsToResult() {
        val game = GameCatalog500.byId("fairway_golf_18")!!
        val holed = Golf.new(1, 5).copy(strokes = listOf(3, 0), holed = listOf(true, false))
        val json = GameSaveJson.encodeToString(FairwayState.serializer(), holed)
        SportScreen("last-putt", game, w = 360, h = 760, density = 1f, save = json).use { v ->
            v.wait(3000)
            assertNotNull(v.store.state.value.activeOutcome)
        }
    }

    @Test fun endlessResumesOnNextTeeAfterHole() {
        val game = GameCatalog500.byId("fairway_golf_18")!!
        val holed = Golf.new(1, 5, true).copy(strokes = listOf(3, 0), holed = listOf(true, false))
        val json = GameSaveJson.encodeToString(FairwayState.serializer(), holed)
        SportScreen("next-tee", game, w = 360, h = 760, density = 1f, endless = true, save = json).use { v ->
            v.wait(4800)
            assertNull(v.store.state.value.activeOutcome)
            v.store.onAppBackgrounded()
            val resumed = assertNotNull(v.store.loadGameJson(game.id + "__endless"))
            assertEquals(2, GameSaveJson.decodeFromString(FairwayState.serializer(), resumed).hole)
        }
    }
}
