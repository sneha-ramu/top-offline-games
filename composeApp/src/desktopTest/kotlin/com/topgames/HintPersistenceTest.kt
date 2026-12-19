package com.topgames

import com.topgames.core.GameCatalog500
import com.topgames.core.games.MahjongState
import com.topgames.ui.GameSaveJson
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class HintPersistenceTest {
    @Test fun doubleTapOnVisiblePairCountsOnce() {
        val game = assertNotNull(GameCatalog500.byId("mahjong_pairs"))
        GameScreen("mahjongHint", game, w = 360, h = 760, density = 1f).use { screen ->
            screen.wait(1568)
            repeat(2) { screen.tap(.375f, .945f) }
            screen.wait(320)
            screen.shot("double")
            val store = screen.store
            store.onAppBackgrounded()
            val json = assertNotNull(store.loadGameJson(store.saveSlotFor(game.id)))
            val saved = GameSaveJson.decodeFromString(MahjongState.serializer(), json)
            assertEquals(1, saved.helps, "One highlighted pair should only cost one hint")
        }
    }
}
