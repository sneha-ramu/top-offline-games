package com.topgames

import com.topgames.core.GameCatalog500
import com.topgames.ui.CasinoGamesFlag
import com.topgames.ui.Section
import com.topgames.ui.has
import com.topgames.ui.isBettingGame
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The casino feature flag and the one list that holds every casino game. */
class CasinoFlagTest {
    @Test fun everyBettingGameIsInTheCasinoList() {
        assertTrue(CasinoGamesFlag, "desktop builds show the casino games for testing")
        val betting = GameCatalog500.uniqueGames.filter { isBettingGame(it) }
        val casino = GameCatalog500.uniqueGames.filter { Section.CASINO.has(it) }
        assertEquals(betting.map { it.id }.toSet(), casino.map { it.id }.toSet(), "the Casino list and the betting games are the same set")
        for (id in listOf("royal_777_slots", "keno_80_draw", "plinko_prize_drop", "golden_scratch_cards", "lucky_crash_rocket", "andar_bahar", "housie_tambola"))
            assertTrue(casino.any { it.id == id }, "$id is in the Casino list")
        for (id in listOf("klondike_solitaire", "golden_pyramid_stack", "ludo_race", "super_over_cricket"))
            assertTrue(casino.none { it.id == id }, "$id is not a casino game")
        println("@ casino list: ${casino.size} games")
    }
}
