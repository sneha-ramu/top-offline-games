package com.topgames

import com.topgames.core.GameCatalog500
import com.topgames.core.games.HockeyState
import com.topgames.ui.GameSaveJson
import com.topgames.ui.games.DuoSave
import kotlin.test.Test
import kotlin.test.assertNotNull

class HockeyResumeTest {
    @Test fun localScoreSurvivesSoloResults() {
        val game = GameCatalog500.byId("air_hockey_2p")!!
        val local = HockeyState(1, endless = true, two = true, mine = 3, theirs = 2, goals = 5)
        for (win in listOf(true, false)) {
            val solo = HockeyState(1, mine = if (win) 5 else 0, theirs = if (win) 0 else 5, goals = 5)
            val save = GameSaveJson.encodeToString(DuoSave.serializer(HockeyState.serializer()), DuoSave(solo, local))
            SportScreen("river-resume-$win", game, w = 360, h = 760, density = 1f, save = save).use { v ->
                v.wait(900)
                assertNotNull(v.store.state.value.activeOutcome)
                if (win) v.store.advanceToNextLevel() else v.store.replayActiveGame()
                v.wait(700)
                assertNotNull(v.descriptionCentre("Air hockey table. 0 to 0"))
                v.tap(.50f, .96f)
                v.wait(400)
                v.shot("local")
                assertNotNull(v.descriptionCentre("Air hockey table. 3 to 2"), "Suspended local match must survive")
            }
        }
    }
}
