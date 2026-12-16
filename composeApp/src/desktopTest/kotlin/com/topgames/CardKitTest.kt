package com.topgames

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import com.topgames.core.games.*
import com.topgames.ui.games.*
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.*

class CardKitTest {
    @OptIn(ExperimentalComposeUiApi::class)
    private fun picture(name: String, w: Int, h: Int, content: @Composable () -> Unit) {
        val dir = System.getenv("SHOTS") ?: return
        val s = ImageComposeScene(w, h, Density(2.75f)) { content() }
        File(dir, "$name.png").writeBytes(s.render(0).encodeToData(EncodedImageFormat.PNG)!!.bytes); s.close()
    }
    private fun sheet(name: String, w: Int, h: Int, draw: DrawScope.(TextMeasurer, Density) -> Unit) = picture(name, w, h) { val ink = rememberTextMeasurer(); Canvas(Modifier.fillMaxSize()) { drawRect(Color(0xFF1F7A55)); draw(ink, Density(density, fontScale)) } }

    @Test fun packsShuffleFairlyAndComeBack() {
        val d = Cards.deck(2); assertEquals(104, d.toSet().size); assertEquals(d.toSet(), Cards.shuffled(d, 7).toSet()); assertEquals(Cards.shuffled(d, 7), Cards.shuffled(d, 7)); assertNotEquals(Cards.shuffled(d, 7), Cards.shuffled(d, 8))
        assertEquals(d, Cards.unpack(Cards.pack(d))); assertEquals("QH", Cards.of("QH").toString()); assertTrue(Cards.of("QH").red); assertEquals(416, Cards.deck(8 * 4, listOf(0)).size)
        val first = IntArray(52); for (s in 0L until 20_000L) first[Cards.shuffled(Cards.deck(), s)[0].id]++
        assertTrue(first.all { it in 300..480 }, first.joinToString())
    }

    /** The pictures of the six card games on the home screen. */
    @Test fun covers() {
        val dir = System.getenv("SHOTS") ?: return; val games = listOf("klondike_solitaire", "spider_solitaire", "freecell_solitaire", "tripeaks_solitaire", "club_21_blackjack", "color_match_4p_classic").map { com.topgames.core.GameCatalog500.byId(it)!! }
        val scene = androidx.compose.ui.ImageComposeScene(1200, 290, androidx.compose.ui.unit.Density(1f)) { com.topgames.ui.CoverSheet(games) }
        repeat(6) { scene.render(it * 16_000_000L).close(); Thread.sleep(60) }; java.io.File(dir, "card_covers.png").writeBytes(scene.render(200_000_000L).encodeToData(org.jetbrains.skia.EncodedImageFormat.PNG)!!.bytes); scene.close()
    }

    @Test fun sheets() {
        sheet("kit_big", 2080, 960) { ink, d -> val a = CardArt(150, d, ink); for (i in 0 until 52) drawImage(a.face(Card(i)), Offset(5f + (i % 13) * 160, 10f + (i / 13) * 235)) }
        sheet("kit_narrow", 2080, 960) { ink, d -> val a = CardArt(150, d, ink, CardPrint.NARROW); for (i in 0 until 52) drawImage(a.face(Card(i)), Offset(5f + (i % 13) * 160, 10f + (i / 13) * 235)) }
        sheet("kit_classic", 2080, 960) { ink, d -> val a = CardArt(150, d, ink, CardPrint.CLASSIC); for (i in 0 until 52) drawImage(a.face(Card(i)), Offset(5f + (i % 13) * 160, 10f + (i / 13) * 235)) }
        sheet("kit_courts", 2000, 1500) { ink, d -> val a = CardArt(480, d, ink); val b = CardArt(480, d, ink, CardPrint.CLASSIC); for (i in 0..3) { drawImage(a.face(Cards.of(listOf(13, 12, 11, 12)[i], i)), Offset(10f + i * 495, 20f)); drawImage(b.face(Cards.of(listOf(13, 12, 11, 1)[i], i)), Offset(10f + i * 495, 750f)) } }
        sheet("kit_backs", 2000, 720) { ink, d -> CardBack.entries.forEachIndexed { i, k -> drawImage(CardArt(470, d, ink, back = k).backImage, Offset(10f + i * 495, 20f)) } }
        sheet("kit_small", 1080, 420) { ink, d -> val a = CardArt(95, d, ink, CardPrint.NARROW); for (i in 0..6) { drawImage(a.face(Cards.of(listOf(13, 12, 11, 10, 9, 1, 7)[i], i % 4)), Offset(10f + i * 150, 10f)); drawImage(a.face(Cards.of(listOf(12, 11, 10, 8, 5, 13, 3)[i], (i + 1) % 4)), Offset(10f + i * 150, 60f)) } }
    }
}
