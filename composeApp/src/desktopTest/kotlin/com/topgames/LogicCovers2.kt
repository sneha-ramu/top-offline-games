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

/** The six newer logic covers as wide and as square cards, by day and by night. Pictures only when SHOTS names a folder. */
class LogicCovers2 {
    @Test fun logicCovers2() {
        val dir = System.getenv("SHOTS") ?: return
        val games = listOf("calcudoku_math_grid", "kakuro_sums", "sun_moon_binary", "path_zip", "slitherlink_loop", "island_bridges_hashi").mapNotNull { GameCatalog500.byId(it) }
        for (dark in listOf(false, true)) {
            Look.dark = dark
            val scene = ImageComposeScene(2100, 900, Density(2f)) {
                TopOfflineGamesTheme { Column { Row { games.forEach { GameCover(it, Modifier.padding(4.dp).width(167.dp).height(96.dp)) } }; Row { games.forEach { GameCover(it, Modifier.padding(4.dp).size(167.dp)) } }; Row { games.forEach { GameCover(it, Modifier.padding(4.dp).width(110.dp).height(130.dp)) } } } }
            }
            scene.render(0L); File(dir, "covers_logic2_${if (dark) "dark" else "light"}.png").writeBytes(scene.render(16_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes); scene.close()
        }
        Look.dark = false
    }
}
