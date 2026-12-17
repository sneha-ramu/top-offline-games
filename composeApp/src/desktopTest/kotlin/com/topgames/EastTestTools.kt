package com.topgames

import androidx.compose.ui.unit.Density
import com.topgames.core.VaultGame
import org.jetbrains.skia.EncodedImageFormat
import java.io.File

/** Draws the covers of [games] in a row, light and dark (SHOTS=dir). */
fun eastCovers(name: String, vararg games: VaultGame) {
    val dir = System.getenv("SHOTS") ?: return
    for (dark in listOf(false, true)) {
        com.topgames.core.DesktopVaultTestControl.fixedHour = if (dark) 22 else 13
        val scene = androidx.compose.ui.ImageComposeScene(1200, 290, Density(1f)) { com.topgames.ui.CoverSheet(games.toList()) }
        repeat(4) { scene.render(it * 100_000_000L) }; File(dir, "${name}_cover_${if (dark) "dark" else "light"}.png").writeBytes(scene.render(500_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes); scene.close()
    }
    com.topgames.core.DesktopVaultTestControl.fixedHour = null
}
