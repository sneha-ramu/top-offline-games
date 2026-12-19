package com.topgames

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.topgames.ui.SwallowTaps
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * A layer over a game (the win card, a guide, a choice) must not swallow its own buttons' taps. A real finger wobbles a
 * pixel or two between touching and lifting; the old layers took those small moves and so cancelled the tap.
 */
class SwallowTapsTest {
    @Test fun aWobblyTapStillPressesAButtonOnALayer() {
        var button = 0; var under = 0
        val scene = ImageComposeScene(400, 400, Density(1f)) {
            Box(Modifier.fillMaxSize().clickable { under++ }) {
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .5f)).then(SwallowTaps), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(120.dp).background(Color.White).clickable { button++ })
                }
            }
        }
        try {
            var t = 0L
            fun frame() { t += 16_000_000L; scene.render(t) }
            frame()
            // A tap on the button with a little wobble, as a phone finger makes.
            scene.sendPointerEvent(PointerEventType.Press, Offset(200f, 200f)); frame()
            scene.sendPointerEvent(PointerEventType.Move, Offset(202f, 201f)); frame()
            scene.sendPointerEvent(PointerEventType.Move, Offset(203f, 203f)); frame()
            scene.sendPointerEvent(PointerEventType.Release, Offset(203f, 203f)); frame()
            assertEquals(1, button, "one wobbly tap presses the button once")
            // A tap on the layer away from the button reaches nothing underneath.
            scene.sendPointerEvent(PointerEventType.Press, Offset(20f, 20f)); frame()
            scene.sendPointerEvent(PointerEventType.Move, Offset(22f, 21f)); frame()
            scene.sendPointerEvent(PointerEventType.Release, Offset(22f, 21f)); frame()
            assertEquals(1, button); assertEquals(0, under, "the game under the layer is not touched")
        } finally { scene.close() }
    }
}
