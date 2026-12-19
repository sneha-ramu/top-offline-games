package com.topgames

import com.topgames.ui.games.followArcadeCamera
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ArcadeCameraTest {
    @Test fun equalElapsedTimeGivesEqualFollowAcrossRefreshRates() {
        for (response in listOf(8f, 9f, 10f)) {
            fun follow(hz: Int): Float {
                var camera = -2f
                repeat(hz / 5) {
                    val next = followArcadeCamera(camera, 12f, 1f / hz, response)
                    assertTrue(next in camera..12f)
                    camera = next
                }
                return camera
            }
            val thirty = follow(30)
            assertTrue(thirty > 0f)
            for (hz in listOf(60, 90, 120)) assertEquals(thirty, follow(hz), .0001f)
            assertEquals(thirty, followArcadeCamera(thirty, 20f, 0f, response))
        }
    }
}
