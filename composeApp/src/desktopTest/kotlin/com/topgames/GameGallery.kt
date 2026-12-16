package com.topgames

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import com.topgames.core.*
import com.topgames.ui.TopOfflineGamesApp
import org.jetbrains.skia.*
import java.io.File
import kotlin.test.*

/**
 * Opens every game for a moment and puts pictures of them on contact sheets, so faults are easy to spot.
 * SHOTS=dir turns it on; GAMES=id,id limits it; DARK=1 uses the dark look.
 */
class GameGallery {
    @Test fun everyGame() {
        val dir = System.getenv("SHOTS") ?: return
        val only = System.getenv("GAMES")?.split(",")?.toSet()
        val tag = System.getenv("TAG") ?: "gallery"
        DesktopVaultTestControl.inMemoryOnlyForTests = true
        DesktopVaultTestControl.muteAudioForTests = true
        DesktopVaultTestControl.fixedHour = System.getenv("HOUR")?.toInt() ?: 13
        val games = GameCatalog500.uniqueGames.filter { only == null || it.id in only }
        val w = 393; val h = 780; val cols = 8; val rows = 2
        games.chunked(cols * rows).forEachIndexed { page, list ->
            val sheet = Surface.makeRasterN32Premul(cols * (w / 1 + 8), rows * (h + 26))
            val c = sheet.canvas; c.clear(Color.WHITE)
            val font = Font(FontMgr.default.matchFamilyStyle("Helvetica", FontStyle.NORMAL), 17f)
            list.forEachIndexed { i, g ->
                DesktopVaultTestControl.clearMemory()
                val s = TopGamesStore().also { it.finishSplash(); it.completeOnboarding(); it.markGuideSeen(g.id); it.setBrightness(if (System.getenv("DARK") == "1") "dark" else "light"); it.openVaultGame(g) }
                val scene = ImageComposeScene(w, h, Density(1f)) { TopOfflineGamesApp(s) }
                var now = 0L
                repeat(70) { now += 16_000_000L; scene.render(now).close(); Thread.sleep(1) }
                val x = (i % cols) * (w + 8f); val y = (i / cols) * (h + 26f)
                val img = scene.render(now + 16_000_000L)
                c.drawImage(img, x, y + 22f)
                c.drawString("${g.id}", x + 4, y + 17f, font, Paint().apply { color = Color.BLACK })
                if (only != null) File(dir, "g_${g.id}.png").writeBytes(img.encodeToData(EncodedImageFormat.PNG)!!.bytes)
                scene.close()
            }
            File(dir, "${tag}_$page.png").writeBytes(sheet.makeImageSnapshot().encodeToData(EncodedImageFormat.PNG)!!.bytes)
        }
        DesktopVaultTestControl.fixedHour = null
    }
}
