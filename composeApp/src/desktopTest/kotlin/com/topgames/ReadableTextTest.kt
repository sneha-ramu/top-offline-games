package com.topgames

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import com.topgames.ui.games.*
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.*

/** Light words over light pictures: every shout and label keeps a dark rim, so it never turns into a pale blur. */
class ReadableTextTest {
    @OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
    @Test fun lightWordsOnLightPictures() {
        val backs = listOf(Color.White, Color(0xFFDDEFFF), Color(0xFFF4E3C1), Color(0xFF8FD18A), Color(0xFF241B3A))
        val w = 1500; val row = 300
        val scene = androidx.compose.ui.ImageComposeScene(w, row * backs.size, Density(2.75f)) { val ink = androidx.compose.ui.text.rememberTextMeasurer()
            androidx.compose.foundation.Canvas(androidx.compose.ui.Modifier.fillMaxSize()) {
                backs.forEachIndexed { i, b ->
                    val top = i * row.toFloat(); drawRect(b, Offset(0f, top), androidx.compose.ui.geometry.Size(size.width, row.toFloat()))
                    drawShout(ink, "Bout 1", .6f, Offset(260f, top + row / 2f), 120f, Color.White)
                    drawShout(ink, "SIX!", .6f, Offset(690f, top + row / 2f), 130f, Color(0xFFFFD34D))
                    worldText(ink, "+25", Offset(1000f, top + row / 2f), 90f)
                    val m = ink.measure("You win 89", TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Black)); drawWords(m, Offset(1120f, top + row / 2f - m.size.height / 2f), Color.White)
                }
            }
        }
        scene.render(0).close(); val img = scene.render(32_000_000); scene.close()
        val bmp = org.jetbrains.skia.Bitmap.makeFromImage(img)
        // On the white row, the shout must have dark ink round its letters.
        var dark = 0
        for (x in 60 until 460 step 2) for (y in 60 until 240 step 2) { val c = Color(bmp.getColor(x, y)); if (c.luminance() < .12f) dark++ }
        assertTrue(dark > 200, "the white shout on white has no dark rim ($dark dark points)")
        System.getenv("SHOTS")?.let { File(it, "readable_sheet.png").writeBytes(img.encodeToData(EncodedImageFormat.PNG)!!.bytes) }
    }
}
