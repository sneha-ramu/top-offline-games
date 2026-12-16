package com.topgames

import androidx.compose.foundation.layout.*
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.topgames.core.GameCatalog500
import com.topgames.ui.*
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.Test

/** The six grid-shading and loop logic covers (Shade Out to Pearl Loop) as wide, square and tall cards, by day and by night. Pictures only when SHOTS names a folder. */
class LogicCoversHitoriMasyu {
    @Test fun logicCoversHitoriMasyu() {
        val dir = System.getenv("SHOTS") ?: return
        val base = GameCatalog500.byId("sudoku_classic")!!
        val games = listOf("hitori_shade" to "Shade Out", "nurikabe_islands" to "Sea Islands", "star_battle" to "Star Battle", "tents_trees" to "Tents & Trees", "akari_light_up" to "Light Up", "masyu_pearls" to "Pearl Loop")
            .map { (id, title) -> GameCatalog500.byId(id) ?: base.copy(id = id, title = title) }
        for (dark in listOf(false, true)) {
            Look.dark = dark
            val scene = ImageComposeScene(2100, 900, Density(2f)) {
                TopOfflineGamesTheme { Column { Row { games.forEach { GameCover(it, Modifier.padding(4.dp).width(167.dp).height(96.dp)) } }; Row { games.forEach { GameCover(it, Modifier.padding(4.dp).size(167.dp)) } }; Row { games.forEach { GameCover(it, Modifier.padding(4.dp).width(110.dp).height(130.dp)) } } } }
            }
            scene.render(0L); File(dir, "covers_logic_hitori_masyu_${if (dark) "dark" else "light"}.png").writeBytes(scene.render(16_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes); scene.close()
        }
        Look.dark = false
    }
}
