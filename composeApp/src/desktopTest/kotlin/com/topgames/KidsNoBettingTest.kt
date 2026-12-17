package com.topgames

import com.topgames.core.GameCatalog500
import com.topgames.core.GameCatalog500.isBetting
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class KidsNoBettingTest {
    @Test fun kidsModeHasNoBettingGames() {
        val bad = GameCatalog500.uniqueKidsSafeGames.filter { it.isBetting }.map { it.id }
        assertEquals(emptyList(), bad, "betting games in kids mode")
        assertTrue(GameCatalog500.uniqueKidsSafeGames.any { it.id == "golden_pyramid_stack" }, "plain card games stay for kids")
    }
}
