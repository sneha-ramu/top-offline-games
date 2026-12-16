package com.topgames

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.topgames.core.*
import com.topgames.ui.GameCover
import java.io.File
import kotlin.test.Test

/** The six covers side by side, as a wide card and as a small square. Only with SHOTS=dir. */
class SportCoversTest {
    @Test fun covers() {
        val dir = System.getenv("SHOTS") ?: return; DesktopVaultTestControl.inMemoryOnlyForTests = true; DesktopVaultTestControl.muteAudioForTests = true
        val games = listOf("super_over_cricket", "pool_8_ball", "carrom_flick", "air_hockey_2p", "pro_darts", "penalty_kick").map { GameCatalog500.byId(it)!! }
        val scene = ImageComposeScene(1380, 760, Density(2f)) { Column(Modifier.fillMaxSize().background(Color(0xFFDDE4F0)).padding(6.dp)) {
            games.chunked(3).forEach { r -> Row { r.forEach { GameCover(it, Modifier.padding(4.dp).width(214.dp).height(122.dp)) } } }
            Row { games.forEach { GameCover(it, Modifier.padding(4.dp).size(92.dp)) } }
        } }
        var now = 0L; repeat(30) { now += 16_000_000L; scene.render(now).close() }
        File(dir, "sport_covers.png").writeBytes(scene.render(now).encodeToData(org.jetbrains.skia.EncodedImageFormat.PNG)!!.bytes); scene.close()
    }
}
