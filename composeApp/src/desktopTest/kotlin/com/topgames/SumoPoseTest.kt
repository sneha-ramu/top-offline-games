package com.topgames

import com.topgames.core.games.*
import kotlin.math.cos
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SumoPoseTest {
    @Test fun wrestlersFaceEachOtherBeforeFirstTouch() {
        val bout = SumoBout()
        assertTrue(cos(bout.w[0].face) > .99f)
        assertTrue(cos(bout.w[1].face) < -.99f)
    }

    @Test fun stanceAndHandsBlendThroughRelease() {
        val bout = SumoBout()
        val body = bout.w[0]
        body.hold = true
        repeat(86) { bout.step(Sumo.DT) }
        assertTrue(body.stance > .2f)
        val reach = body.reach
        body.hold = false
        bout.step(Sumo.DT)
        assertTrue(body.reach > reach && body.reach - reach < .16f)
        assertEquals(SumoMove.CHARGE, body.move)
        assertTrue(body.travel > 0f)
    }
}
