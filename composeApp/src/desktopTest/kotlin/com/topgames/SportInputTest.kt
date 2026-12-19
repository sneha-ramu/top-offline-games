package com.topgames

import androidx.compose.ui.input.pointer.PointerEventType
import com.topgames.core.GameCatalog500
import com.topgames.core.games.FairwayState
import com.topgames.core.games.WrestleBout
import com.topgames.ui.GameSaveJson
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class SportInputTest {
    @Test fun slapHoldThenDodgePassesTheTurnWithoutScoringTwice() {
        val game = GameCatalog500.byId("slap_hands_2p")!!
        SportScreen("slap-duo", game, w = 360, h = 760, density = 1f).use { v ->
            val touch = Duel2pScreen(v)
            touch.tapText("2 players")
            v.wait(990)
            val red = Triple(2L, .30f, .288f)
            val blue = Triple(1L, .70f, .791f)
            fun play(liftAfter: Int) {
                touch.fingers(PointerEventType.Press, listOf(red))
                v.wait(480)
                touch.fingers(PointerEventType.Press, listOf(red, blue))
                v.wait(liftAfter)
                touch.fingers(PointerEventType.Release, listOf(red, blue), setOf(1L))
                v.wait(32)
                touch.fingers(PointerEventType.Release, listOf(blue), emptySet())
                v.wait(1600)
            }
            play(430)
            assertNotNull(v.descriptionCentre("Hand slap table. Blue slaps. Score 1 to 0"))
            play(184)
            assertNotNull(v.descriptionCentre("Hand slap table. Red slaps. Score 1 to 0"))
        }
    }

    @Test fun golfSecondFingerDoesNotStealASwing() {
        val game = GameCatalog500.byId("fairway_golf_18")!!
        SportScreen("golf-duo", game, w = 360, h = 760, density = 1f).use { v ->
            val touch = Duel2pScreen(v)
            touch.friends()
            v.wait(1504)
            touch.twoDrags(.83f to .818f, .83f to .68f, .431f to .522f, .58f to .344f, 496)
            v.wait(928)
            v.tap(.38f, .48f)
            v.wait(5700)
            v.store.onAppBackgrounded()
            val round = GameSaveJson.decodeFromString(FairwayState.serializer(), assertNotNull(touch.saved()))
            assertEquals(1, round.turn)
            assertEquals(0, round.strokes[1])
        }
    }

    @Test fun armWrestlePowerRingMatchesScoringOnEitherSideOfTheBeat() {
        for (player in 0..1) for ((phase, points) in listOf(.98f to 2, .01f to 2, .4f to 1)) {
            val bout = WrestleBout(goAt = 0f)
            bout.beat[player] = phase
            assertEquals(points == 2, bout.onBeat(player))
            assertEquals(points, bout.tap(player))
            assertEquals(0, bout.tap(player))
        }
    }
}
