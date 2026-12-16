package com.topgames

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import com.topgames.core.*
import com.topgames.ui.*
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

/** The covers of the six brain games, the size they have in the list. The three new ids are built by hand, as the catalogue does not hold them yet. */
class BrainCoversTest {
    @Test fun covers() {
        val base = GameCatalog500.byId("color_cannon_blast")!!
        val games = listOf("tricky_brain_riddles", "world_atlas_trivia", "stroop_brain_flash").map { GameCatalog500.byId(it)!! } + listOf(
            base.copy(id = "memory_matrix", title = "Memory Grid", subtitle = "Remember the glowing tiles"),
            base.copy(id = "echo_lights", title = "Echo Lights", subtitle = "Repeat the singing stones"),
            base.copy(id = "number_grid_sprint", title = "Number Hunt", subtitle = "Find the numbers in order. Make 24"),
        )
        assertEquals(6, games.count { it.id in com.topgames.ui.games.Rebuilts })
        val dir = System.getenv("SHOTS") ?: return
        for (dark in listOf(false, true)) { Look.dark = dark; val s = ImageComposeScene(1800, 600, Density(1.5f)) { ArcadeCoverRow(games) }; File(dir, "braincovers_${if (dark) "dark" else "light"}.png").writeBytes(s.render(0).encodeToData(EncodedImageFormat.PNG)!!.bytes); s.close() }
        Look.dark = false
    }
}
