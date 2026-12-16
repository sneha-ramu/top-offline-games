package com.topgames

import com.topgames.core.TopGamesStore
import com.topgames.core.GameCatalog500
import com.topgames.core.DesktopVaultTestControl
import kotlin.test.*

/** The "New game" button ends every game in progress of this kind but keeps its settings and keepsakes. */
class NewGameTest {
    @Test fun newGameClearsProgressKeepsSettings() {
        DesktopVaultTestControl.inMemoryOnlyForTests = true; DesktopVaultTestControl.muteAudioForTests = true; DesktopVaultTestControl.clearMemory()
        val store = TopGamesStore(); store.finishSplash(); store.completeOnboarding()
        val g = GameCatalog500.byId("ludo_race")!!
        store.openVaultGame(g)
        val k = store.state.value.gameSessionKey
        for (s in listOf(g.id, "${g.id}__endless", "${g.id}__friends", "${g.id}__options", "${g.id}__kept", "snakes_ladders")) store.saveGameJson(s, k, "{}")
        store.startNewGame(g)
        assertNull(store.loadGameJson(g.id)); assertNull(store.loadGameJson("${g.id}__endless")); assertNull(store.loadGameJson("${g.id}__friends"))
        assertEquals("{}", store.loadGameJson("${g.id}__options")); assertEquals("{}", store.loadGameJson("${g.id}__kept")); assertEquals("{}", store.loadGameJson("snakes_ladders"))
        assertTrue(store.state.value.gameSessionKey > k)
        assertFalse(store.hasSavedGame(g.id))
        for (s in listOf("${g.id}__options", "${g.id}__kept", "snakes_ladders")) store.clearSavedGame(s)
    }
}
