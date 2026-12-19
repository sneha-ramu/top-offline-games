package com.topgames

import com.topgames.core.GameCatalog500
import com.topgames.core.games.CrosswalkHop
import com.topgames.core.games.HopState
import com.topgames.ui.GameSaveJson
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class CrosswalkScoreTest {
    @Test fun previousEndlessRecordSurvivesALevelWin() {
        val game = GameCatalog500.byId("crosswalk_hop")!!
        SportScreen("river-record", game, w = 340, h = 710, density = 1f).use { v ->
            v.store.updateVaultBestScore(game, 27)
            v.store.setEndless(game.id, true)
            v.wait(600)
            assertNotNull(v.textCentre("Best 27"))
            v.store.setEndless(game.id, false)
            v.wait(500)
            v.store.recordVaultWin(game, 325)
            v.store.advanceToNextLevel()
            v.wait(500)
            v.store.setEndless(game.id, true)
            v.wait(500)
            v.shot("kept")
            assertNotNull(v.textCentre("Best 27"))
        }
    }

    @Test fun levelPointsAreNeverDisplayedAsRows() {
        val game = GameCatalog500.byId("crosswalk_hop")!!
        val save = CrosswalkHop.new(1, 12, true).apply { best = 9 }
        val json = GameSaveJson.encodeToString(HopState.serializer(), save)
        SportScreen("river-rows", game, w = 340, h = 710, density = 1f, endless = true, save = json).use { v ->
            assertNotNull(v.textCentre("9 rows"))
            v.store.setEndless(game.id, false)
            v.wait(450)
            v.store.recordVaultWin(game, 325)
            v.store.advanceToNextLevel()
            v.wait(500)
            v.store.setEndless(game.id, true)
            v.wait(500)
            v.store.replayActiveGame()
            v.wait(650)
            v.shot("reset")
            assertNull(v.textCentre("Best 325"), "Level points must never count as rows")
            assertNotNull(v.textCentre("1 row"))
        }
    }
}
