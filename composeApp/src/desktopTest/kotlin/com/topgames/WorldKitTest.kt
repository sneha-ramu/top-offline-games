package com.topgames

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.topgames.ui.games.*
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.*

/** Paints anything onto one picture (SHOTS=dir), to look at drawings without opening a game. */
internal fun sheet(name: String, w: Int, h: Int, paint: DrawScope.() -> Unit) {
    val image = ImageBitmap(w, h); CanvasDrawScope().draw(Density(2.75f), LayoutDirection.Ltr, Canvas(image), Size(w.toFloat(), h.toFloat()), paint)
    val dir = System.getenv("SHOTS") ?: return
    File(dir, "$name.png").writeBytes(org.jetbrains.skia.Image.makeFromBitmap(image.asSkiaBitmap()).encodeToData(EncodedImageFormat.PNG)!!.bytes)
}

class WorldKitTest {
    @Test fun groundAndScreenAgree() {
        val iso = Iso(40f, Offset(300f, 120f))
        for ((x, y) in listOf(0f to 0f, 3.25f to 7.5f, -2f to 4f)) { val g = iso.ground(iso.p(x, y)); assertEquals(x, g.x, .001f); assertEquals(y, g.y, .001f) }
    }

    @Test fun folkSheet() = sheet("kit_folk", 2000, 1300) {
        drawRect(Color(0xFF8CCB74))
        Folk.forEachIndexed { i, p -> drawPerson(Offset(110f + i * 195f, 330f), 270f, p, i * .13f, i % 2 == 1, hands = i % 4); drawPerson(Offset(110f + i * 195f, 620f), 230f, p, .25f, true, back = i % 2 == 0, left = i > 4) }
        Folk.take(5).forEachIndexed { i, p -> drawPerson(Offset(1100f + i * 180f, 930f), 260f, Person(p.skin, p.hair, p.top, p.legs, p.hairdo, i.coerceAtLeast(1), if (i == 1) Color(0xFFF2CF73) else Color(0xFFD8484F))) }
        drawHen(Offset(120f, 900f), 200f); drawHen(Offset(300f, 900f), 200f, .2f, true, 1f); drawCow(Offset(520f, 900f), 260f, .2f); drawSheep(Offset(830f, 900f), 240f)
        drawDog(Offset(150f, 1150f), 230f); drawDuck(Offset(400f, 1130f), 200f); for (k in 0..4) drawTree(Offset(620f + k * 190f, 1230f), 250f, k); drawBush(Offset(1600f, 1200f), 160f, berries = Color(0xFFE23B3B)); drawRock(Offset(1800f, 1200f), 160f); drawCoin(Offset(1900f, 1060f), 60f)
    }

    /** The six pictures for the list, over the sky of the app. */
    @OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
    @Test fun covers() { val dir = System.getenv("SHOTS") ?: return
        val scene = androidx.compose.ui.ImageComposeScene(1500, 1000, Density(2.75f)) { val ink = androidx.compose.ui.text.rememberTextMeasurer()
            androidx.compose.foundation.Canvas(androidx.compose.ui.Modifier.fillMaxSize()) { listOf("township_farm_city", "pocket_hotel_tycoon", "crosswalk_hop", "crowd_gate_rush", "metro_lane_surfer", "garden_lane_defense").forEachIndexed { i, id ->
                inset(i % 3 * 500f, i / 3 * 500f, size.width - (i % 3 + 1) * 500f, size.height - (i / 3 + 1) * 500f) { clipRect { drawRect(Brush.verticalGradient(listOf(Color(0xFFA9D5F5), Color(0xFFE9F0F4)))); ActionGames.getValue(id).cover(this, ink) } } } } }
        scene.render(0).close(); File(dir, "covers.png").writeBytes(scene.render(32_000_000).encodeToData(EncodedImageFormat.PNG)!!.bytes); scene.close() }
}
