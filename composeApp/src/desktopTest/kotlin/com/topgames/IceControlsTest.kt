package com.topgames

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.topgames.core.GameCatalog500
import com.topgames.core.games.CurlingState
import com.topgames.core.games.Rink
import com.topgames.core.games.RinkState
import com.topgames.ui.GameSaveJson
import com.topgames.ui.games.rinkPadPoint
import com.topgames.ui.games.setFriends
import kotlin.test.*

class IceControlsTest {
    @Test fun padReachesBothHighAndLowCornersAtEveryDensity() {
        for (density in listOf(1f, 2.75f, 4f)) {
            val pad = Rect(40f * density, 550f * density, 320f * density, 596f * density)
            val middle = rinkPadPoint(pad, pad.center)
            assertEquals(0f, middle.x, .001f)
            assertEquals(Rink.BAR / 2, middle.y, .001f)
            val left = rinkPadPoint(pad, pad.topLeft)
            val right = rinkPadPoint(pad, pad.bottomRight + Offset(30f, 30f))
            assertEquals(-Rink.POST, left.x, .001f)
            assertEquals(Rink.POST, right.x, .001f)
            assertTrue(left.y > Rink.BAR * .9f && right.y < Rink.BAR * .1f)
        }
    }

    @Test fun shooterThenGoalieThenShooter() {
        val game = GameCatalog500.fromId("ice_hockey_shootout")
        SportScreen("ice-turn", game, w = 360, h = 760, density = 1f).use { v ->
            fun turn(label: String, shots: List<Int>) {
                repeat(50) {
                    if (v.descriptionCentre("Hockey Shootout. $label.") != null) {
                        v.store.onAppBackgrounded()
                        val json = assertNotNull(v.store.loadGameJson(game.id))
                        v.store.onAppForegrounded()
                        assertEquals(shots, GameSaveJson.decodeFromString(RinkState.serializer(), json).taken)
                        return
                    }
                    v.wait(160)
                }
                fail("Missing $label after $shots")
            }
            v.shot("ready")
            v.drag(.48f,.80f,.75f,.74f,640) { v.shot("aim") }
            turn("Keep goal", listOf(1,0))
            v.shot("keep")
            v.drag(.6f,.79f,.35f,.77f,960) { v.shot("glove") }
            turn("Shoot", listOf(1,1))
            v.shot("next")
        }
    }

    @Test fun aTapDoesNotSpendAStoneAndBothPlayersCanThrow() {
        val game = GameCatalog500.fromId("curling_stones")
        SportScreen("ice-stones", game, w = 360, h = 760, density = 1f).use { v ->
            v.store.setFriends(game.id, true)
            v.wait(500)
            fun state(): CurlingState {
                v.store.onAppBackgrounded()
                val json = assertNotNull(v.store.loadGameJson(v.store.saveSlotFor(game.id + "__friends")))
                v.store.onAppForegrounded()
                return GameSaveJson.decodeFromString(CurlingState.serializer(), json)
            }
            v.shot("ready")
            v.tap(.66f,.78f)
            v.wait(350)
            v.shot("tap")
            assertEquals(0, state().thrown)
            repeat(2) { i ->
                v.tap(.49f,.40f)
                v.drag(.68f,.79f,.68f,.702f,448) { v.shot("weight$i") }
                v.wait(300)
                v.shot("slide$i")
                v.press(.5f,.54f)
                v.wait(850)
                v.shot("sweep$i")
                v.release(.5f,.54f)
                v.wait(9100)
                assertEquals(i + 1, state().thrown)
                v.shot("settled$i")
            }
        }
    }
}
