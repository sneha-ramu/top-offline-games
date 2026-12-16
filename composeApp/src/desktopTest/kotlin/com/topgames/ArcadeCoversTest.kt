package com.topgames

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import com.topgames.core.*
import com.topgames.ui.*
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.Test

class ArcadeCoversTest {
    @Test fun covers() {
        val dir = System.getenv("SHOTS") ?: return
        val games = listOf("hill_climb_buggy", "neon_cube_jump", "slingshot_fortress", "piano_tiles_rhythm", "brick_breaker", "classic_snake").map { GameCatalog500.byId(it)!! }
        for (dark in listOf(false, true)) { Look.dark = dark; val s = ImageComposeScene(1800, 400, Density(1.5f)) { ArcadeCoverRow(games) }; File(dir, "covers_${if (dark) "dark" else "light"}.png").writeBytes(s.render(0).encodeToData(EncodedImageFormat.PNG)!!.bytes); s.close() }
        Look.dark = false
    }
}
