package com.topgames.ui.games

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Density
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import java.io.File
import kotlin.test.*

/** Puts the shared board drawings on sheets to look at (SHOTS=dir). */
class BoardArtTest {
    private fun sheet(name: String, w: Int, h: Int, draw: DrawScope.() -> Unit) {
        val t = System.nanoTime(); val map: ImageBitmap = boardPicture(w, h, Density(2.75f), draw); println("$name drawn in ${(System.nanoTime() - t) / 1_000_000} ms")
        val dir = System.getenv("SHOTS") ?: return
        File(dir, "$name.png").writeBytes(Image.makeFromBitmap(map.asSkiaBitmap()).encodeToData(EncodedImageFormat.PNG)!!.bytes)
    }

    @Test fun chessMen() = sheet("art_men", 1500, 620) {
        for (row in 0..1) for (i in 1..6) { val u = 250f; val o = Offset((i - 1) * u, row * u * 1.2f); drawWood(Rect(o, Size(u, u * 1.2f)), if ((i + row) % 2 == 0) Woods.Maple else Woods.Walnut, i + row * 7, true); drawContact(o + Offset(u * .56f, u * 1.07f), u * .38f, u * .12f, .6f); drawChessMan(i, row == 0, o + Offset(u / 2, u * 1.08f), u) }
    }
    @Test fun smallMen() { var set: ChessSet? = null; sheet("art_men_small", 984, 492) {
        set = ChessSet(123f, Density(2.75f)); for (r in 0..3) for (i in 0..7) { val o = Offset(i * 123f, r * 123f); drawWood(Rect(o, Size(123f, 123f)), if ((i + r) % 2 == 0) Woods.Maple else Woods.Walnut, i + r * 8, true); val back = listOf(4, 2, 3, 5, 6, 3, 2, 4); val p = when (r) { 0 -> back[i] + 8; 1 -> 9; 2 -> 1; else -> back[i] }; with(set!!) { man(p, o + Offset(61.5f, 61.5f)) } }
    } }
    @Test fun dice() = sheet("art_dice", 1300, 620) {
        drawRect(Color(0xFF2E7D5B))
        for (f in 1..6) drawDie(Offset(110f + (f - 1) * 210f, 130f), 120f, restingDie(f, .25f - f * .07f), if (f % 2 == 0) Color(0xFFD8364A) else Color(0xFFFFF7E8), if (f % 2 == 0) Color.White else Color(0xFF2A1B2E))
        val d = BoardDice(1); d.show(listOf(5)); for (i in 0..5) drawDie(Offset(110f + i * 210f, 400f), 120f, DieLook(restingDie(i + 1, i * .9f).turn.let { m -> FloatArray(9) { k -> val a = i * .55f; val c = kotlin.math.cos(a); val s = kotlin.math.sin(a); val r = floatArrayOf(1f, 0f, 0f, 0f, c, -s, 0f, s, c); (0..2).sumOf { q -> (r[k / 3 * 3 + q] * m[q * 3 + k % 3]).toDouble() }.toFloat() } }, i * .25f))
    }
    @Test fun faces() = sheet("art_faces", 1480, 1000) {
        drawRect(Color(0xFFFFF6E9)); val all = (0..5) + (10..15)
        for ((i, w) in all.withIndex()) for (m in Mood.entries) drawFace(w, Offset(70f + i * 121f, 75f + m.ordinal * 121f), 54f, m)
        for ((i, w) in all.withIndex()) drawFace(w, Offset(120f + i * 120f, 720f), 118f.coerceAtMost(56f), Mood.HAPPY); drawFace(0, Offset(140f, 860f), 130f); drawFace(13, Offset(420f, 860f), 130f); drawFace(14, Offset(700f, 860f), 130f); drawFace(4, Offset(980f, 860f), 130f, Mood.THINK); drawFace(11, Offset(1260f, 860f), 130f, Mood.SAD)
    }
    @Test fun discsAndFrame() = sheet("art_frame", 1000, 1000) {
        drawRect(Color(0xFFBFDDEE)); val o = Rect(30f, 20f, 970f, 960f); drawBoardShadow(o, 40f, 30f); drawWood(o.deflate(60f), Woods.Cherry, 3); drawWoodFrame(o, 62f, Woods.Walnut)
        for ((i, c) in listOf(Color(0xFFF2E2C2), Color(0xFF33262A), Color(0xFFC53A3F), Color(0xFF2C5B8C)).withIndex()) { drawDisc(Offset(190f + i * 200f, 220f), 78f, c); drawDisc(Offset(190f + i * 200f, 440f), 78f, c, crown = true) }
        for ((i, c) in listOf(Color(0xFFE23B4A), Color(0xFF2FA85A), Color(0xFFF4B728), Color(0xFF2E7FD6), Color(0xFF8E4FD0)).withIndex()) { drawContact(Offset(170f + i * 165f, 795f), 70f, 26f); drawTurned(Offset(160f + i * 165f, 790f), 210f, RacePawn, Turned.paint(c)) }
    }
}

/** The covers of the board games, large. */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
class BoardCoverTest {
    @Test fun covers() {
        val dir = System.getenv("SHOTS") ?: return; val games = BoardGames.keys.mapNotNull { com.topgames.core.GameCatalog500.byId(it) }
        val scene = androidx.compose.ui.ImageComposeScene(1500, 1000, Density(2.5f)) { com.topgames.ui.CoverSheet(games.take(3)); }
        repeat(6) { scene.render(it * 100_000_000L); Thread.sleep(30) }; File(dir, "covers1.png").writeBytes(scene.render(900_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes); scene.close()
        if (games.size > 3) { val two = androidx.compose.ui.ImageComposeScene(1500, 1000, Density(2.5f)) { com.topgames.ui.CoverSheet(games.drop(3)) }; repeat(6) { two.render(it * 100_000_000L); Thread.sleep(30) }; File(dir, "covers2.png").writeBytes(two.render(900_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes); two.close() }
    }
}
