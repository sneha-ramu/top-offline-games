package com.topgames

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import com.topgames.core.*
import com.topgames.ui.*
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.Test

/** The covers of the second set of quick arcade games, the size they have in the list. */
class ArcadeCovers2Test {
    @Test fun covers() {
        val dir = System.getenv("SHOTS") ?: return
        val ids = listOf("flappy_glide", "star_blaster_wing", "fruit_slice", "sky_tower_stack", "ballz_volley_bounce", "one_net_fish_reef", "save_the_doggy_bees")
        val games = ids.mapNotNull { GameCatalog500.byId(it) }.filter { it.id in com.topgames.ui.games.Rebuilts }
        for (dark in listOf(false, true)) { Look.dark = dark; val s = ImageComposeScene(1800, 400 + 200 * ((games.size - 1) / 3), Density(1.5f)) { ArcadeCoverRow(games) }; File(dir, "covers2_${if (dark) "dark" else "light"}.png").writeBytes(s.render(0).encodeToData(EncodedImageFormat.PNG)!!.bytes); s.close() }
        Look.dark = false
    }
}
