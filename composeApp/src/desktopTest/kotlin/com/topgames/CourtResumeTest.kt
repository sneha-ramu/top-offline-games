package com.topgames

import com.topgames.core.GameCatalog500
import com.topgames.core.games.BadmintonState
import com.topgames.core.games.BeachVolleyState
import com.topgames.ui.GameSaveJson
import com.topgames.ui.games.DuoSave
import kotlin.test.Test
import kotlin.test.assertNotNull

class CourtResumeTest {
    @Test fun badmintonKeepsLocalScore() {
        val match = BadmintonState(1, endless = true, two = true, mine = 3, theirs = 2)
        for (win in listOf(true, false)) {
            val solo = BadmintonState(1, short = true, mine = if (win) 11 else 0, theirs = if (win) 0 else 11)
            checkResume("badminton_smash", "Badminton", win,
                GameSaveJson.encodeToString(DuoSave.serializer(BadmintonState.serializer()), DuoSave(solo, match)))
        }
    }

    @Test fun beachVolleyKeepsLocalScore() {
        val match = BeachVolleyState(1, endless = true, two = true, mine = 3, theirs = 2)
        for (win in listOf(true, false)) {
            val solo = BeachVolleyState(1, mine = if (win) match.target else 0, theirs = if (win) 0 else match.target)
            checkResume("volleyball_beach", "Beach volleyball", win,
                GameSaveJson.encodeToString(DuoSave.serializer(BeachVolleyState.serializer()), DuoSave(solo, match)))
        }
    }

    private fun checkResume(id: String, title: String, win: Boolean, save: String) {
        val game = assertNotNull(GameCatalog500.byId(id), id)
        SportScreen("court-resume-$id-$win", game, w = 360, h = 760, density = 1f, save = save).use { v ->
            v.wait(900)
            assertNotNull(v.store.state.value.activeOutcome, "solo result")
            if (win) v.store.advanceToNextLevel() else v.store.replayActiveGame()
            v.wait(700)
            assertNotNull(v.descriptionCentre("$title. 0 to 0"), "new solo match")
            v.tap(.50f, .96f)
            v.wait(450)
            v.shot("local")
            assertNotNull(v.descriptionCentre("$title. 3 to 2"), "Parked local score lost after win=$win")
        }
    }
}
