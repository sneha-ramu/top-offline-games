package com.topgames

import com.topgames.core.*
import kotlin.test.Test

/** A fresh Carrom board opens on the piece-colour choice; picking one shows the board. */
class CarromPickTest {
    @Test fun freshBoardShowsTheColourChoiceThenTheBoard() {
        val g = GameCatalog500.byId("carrom_flick")!!
        GameScreen("carrompick", g, false, level = 3).use { s ->
            s.wait(1500); s.shot("choice")
            s.tap(.30f, .45f); s.wait(1200); s.shot("picked")
        }
    }
}
