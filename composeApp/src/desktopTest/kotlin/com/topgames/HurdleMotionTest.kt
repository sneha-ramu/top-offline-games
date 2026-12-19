package com.topgames

import androidx.compose.ui.geometry.Size
import com.topgames.ui.games.SportCamera
import com.topgames.core.games.V3
import com.topgames.ui.games.trackLead
import com.topgames.ui.games.hurdleHeight
import com.topgames.ui.games.hurdleTakeoff
import com.topgames.ui.games.hurdlePoseWeight
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class HurdleMotionTest {
    @Test fun runnerHasRoomForTheNextHurdle() {
        for (aspect in listOf(.50f, .65f, 1f, 1.6f)) {
            val camera = SportCamera()
            camera.zoom = if (aspect < 1f) 1.05f else 1.25f
            camera.fit(Size(500f * aspect, 500f))
            for (speed in listOf(0f, 3f, 8f, 12f)) {
                val lead = trackLead(aspect, speed)
                val far = if (aspect < 1f) 8.2f else 9.5f
                camera.look(V3(lead - 1.2f, 2.4f, -far), V3(lead, .95f, 1.5f))
                val centre = camera.at(V3(0f, 1f, 0f)).x / camera.w
                assertTrue(centre in 0.20f..0.50f, "Runner at $centre on aspect $aspect")
            }
        }
    }

    @Test fun cueIsOnlyActiveOnApproachAtRunningSpeed() {
        for (speed in listOf(3f, 6f, 11f)) {
            assertTrue(hurdleTakeoff(.25f * speed, speed))
            assertTrue(!hurdleTakeoff(.6f * speed, speed))
            assertTrue(!hurdleTakeoff(.04f * speed, speed))
            assertTrue(!hurdleTakeoff(-1f, speed))
        }
        assertTrue(!hurdleTakeoff(.1f, 0f))
    }

    @Test fun smoothTakeoffAndLanding() {
        assertEquals(0f, hurdleHeight(-2f))
        assertEquals(0f, hurdleHeight(1.55f))
        assertEquals(0f, hurdlePoseWeight(0f))
        assertEquals(1f, hurdlePoseWeight(hurdleHeight(0f)))
        var last = 0f
        for (i in 155 downTo 0) {
            val x = i / 100f
            val y = hurdleHeight(x)
            assertEquals(y, hurdleHeight(-x))
            val weight = hurdlePoseWeight(y)
            assertTrue(weight in last..1f && weight - last < .04f)
            last = weight
        }
    }
}
