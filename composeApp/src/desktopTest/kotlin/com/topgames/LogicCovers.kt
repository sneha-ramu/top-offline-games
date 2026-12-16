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

/** The six logic covers as wide and as square cards, by day and by night. Pictures only when SHOTS names a folder. */
class LogicCovers {
    @Test fun logicCovers() {
        val dir = System.getenv("SHOTS") ?: return
        val games = listOf("sudoku_classic", "mini_sudoku_6x6", "minesweeper", "nonogram_picross", "color_flow", "crown_queens").mapNotNull { GameCatalog500.byId(it) }
        for (dark in listOf(false, true)) {
            Look.dark = dark
            val scene = ImageComposeScene(2100, 900, Density(2f)) {
                TopOfflineGamesTheme { Column { Row { games.forEach { GameCover(it, Modifier.padding(4.dp).width(167.dp).height(96.dp)) } }; Row { games.forEach { GameCover(it, Modifier.padding(4.dp).size(167.dp)) } }; Row { games.forEach { GameCover(it, Modifier.padding(4.dp).width(110.dp).height(130.dp)) } } } }
            }
            scene.render(0L); File(dir, "covers_logic_${if (dark) "dark" else "light"}.png").writeBytes(scene.render(16_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes); scene.close()
        }
        Look.dark = false
    }
}
