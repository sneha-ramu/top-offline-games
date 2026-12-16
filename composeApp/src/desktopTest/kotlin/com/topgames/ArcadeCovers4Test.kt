package com.topgames

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import com.topgames.core.*
import com.topgames.ui.*
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.Test

/** The covers of the fourth set of quick arcade games, the size they have in the list. Their entries are made by hand here. */
class ArcadeCovers4Test {
    @Test fun covers() {
        val dir = System.getenv("SHOTS") ?: return
        val base = GameCatalog500.byId("color_cannon_blast")!!
        val games = listOf("maze_muncher" to "Maze Muncher", "rock_blaster" to "Rock Blaster", "star_defenders" to "Star Defenders", "pinball_neon" to "Neon Pinball", "highway_nitro" to "Highway Nitro", "drift_racer" to "Drift Racer")
            .map { (id, title) -> base.copy(id = id, title = title) }.filter { it.id in com.topgames.ui.games.Rebuilts }
        for (dark in listOf(false, true)) { Look.dark = dark; val s = ImageComposeScene(1800, 400 + 200 * ((games.size - 1) / 3), Density(1.5f)) { ArcadeCoverRow(games) }; File(dir, "covers4_${if (dark) "dark" else "light"}.png").writeBytes(s.render(0).encodeToData(EncodedImageFormat.PNG)!!.bytes); s.close() }
        Look.dark = false
    }
}
