package com.topgames

import com.topgames.ui.pondCue
import com.topgames.ui.pondScale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PondMotionTest {
    @Test fun cueBoundaries() {
        assertEquals("Breathe in · 4", pondCue(0))
        assertEquals("Hold · 7", pondCue(4))
        assertEquals("Breathe out · 8", pondCue(11))
        assertEquals("Breathe out · 1", pondCue(18))
        assertEquals(pondCue(0), pondCue(19))
    }

    @Test fun smoothCycle() {
        val frames = (0..1900).map { pondScale(it * 10_000_000L) }
        assertEquals(.55f, frames.first())
        assertEquals(frames.first(), frames.last())
        assertTrue(frames.take(401).zipWithNext().all { (a, b) -> b > a && b - a < .002f })
        assertTrue(frames.slice(400..1100).all { it == 1f })
        assertTrue(frames.drop(1100).zipWithNext().all { (a, b) -> a > b && a - b < .001f })
    }
}
