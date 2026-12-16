package com.topgames.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.topgames.ui.games.*
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import java.io.File
import kotlin.test.Test

/** Pictures of single drawings, to look at them closely. SHOTS=dir turns it on. */
internal fun artSheet(name: String, w: Int, h: Int, back: Color = Color(0xFFF7DDE4), paint: DrawScope.() -> Unit) {
    val dir = System.getenv("SHOTS") ?: return; val bmp = ImageBitmap(w, h)
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(bmp), Size(w.toFloat(), h.toFloat())) { drawRect(back); paint() }
    File(dir, "$name.png").writeBytes(Image.makeFromBitmap(bmp.asSkiaBitmap()).encodeToData(EncodedImageFormat.PNG)!!.bytes)
}

class MatchArtSheet {
    @Test fun threeTiles() = artSheet("art_three", 1400, 1000) { for (i in 0 until 24) drawThreeTile(Offset(120f + i % 6 * 230f, 120f + i / 6 * 245f), 205f, i) }
    @Test fun castle() {
        artSheet("art_castle", 1400, 640, Color(0xFF2A2147)) { val l = listOf(0 to 0, 1 to 0, 2 to 0, 3 to 0, 4 to 0, 10 to 0, 11 to 0, 12 to 0, 13 to 0, 13 to 2, 20 to 1, 20 to 2, 21 to 3, 21 to 2, 21 to 1); l.forEachIndexed { i, (k, hp) -> drawCastlePiece(k, hp, Offset(110f + i % 7 * 195f, 110f + i / 7 * 205f), 180f) } }
for ((i, d) in listOf(0, 3, 7, 12).withIndex()) artSheet("art_room$i", 640, if (i % 2 == 0) 832 else 480) { drawCastleRoom(if (i == 2) 1 else 0, d, 1f, 1f) }
    }
    @Test fun covers() {
        val dir = System.getenv("SHOTS") ?: return; val l = listOf("three_tiles_zen_match", "royal_kingdom_castle", "liquid_sort", "tile_2048", "link_2248", "gravity_fruit_mix").map { com.topgames.core.GameCatalog500.byId(it)!! }
        val scene = androidx.compose.ui.ImageComposeScene(2400, 420, Density(2f)) { CoverSheet(l) }; File(dir, "art_covers.png").writeBytes(scene.render(16_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes); scene.close()
    }
}
