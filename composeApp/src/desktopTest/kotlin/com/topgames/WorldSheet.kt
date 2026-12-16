package com.topgames

import androidx.compose.foundation.layout.*
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.topgames.ui.*
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.Test

/** All the animated backgrounds side by side, by day and by night (SHOTS=dir). */
class WorldSheet {
    @Test fun sheet() {
        val dir = System.getenv("SHOTS") ?: return
        for (wide in listOf(false, true)) {
            val w = if (wide) 360 else 200; val h = if (wide) 210 else 400
            val scene = ImageComposeScene(w * 7, h * 4, Density(1f)) {
                Column { for (row in World.entries.chunked(7)) for (dark in listOf(false, true)) Row { for (world in row) Box(Modifier.size(w.dp, h.dp)) { WorldStage(Scene(world, dark, 777), true) {} } } }
            }
            var now = 0L; repeat(120) { now += 16_000_000L; scene.render(now).close() }
            File(dir, "worlds_${if (wide) "wide" else "phone"}.png").writeBytes(scene.render(now).encodeToData(EncodedImageFormat.PNG)!!.bytes); scene.close()
        }
    }
}
