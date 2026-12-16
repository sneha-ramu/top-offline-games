package com.topgames.ui.games

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.ui.*
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

// Parts shared by the games that two people can play on one phone: words that read on any picture,
// the card that hides the screen while the phone is passed, and words that float up over the scene.

/** The rim drawn round light words: dark, a little purple, like the rest of the app. */
internal val Duel2pRim = Color(0xFF1E1030)

/**
 * Light words that stay readable on grass, sky or a bright crowd: the same words drawn in a dark colour at eight small offsets
 * under the bold fill. (Outlining with a stroke style does not show on every phone.) [c] is the middle, [s] the letter size in pixels.
 */
internal fun DrawScope.duel2pText(ink: TextMeasurer, text: String, c: Offset, s: Float, color: Color = Color.White, rim: Color = Duel2pRim, alpha: Float = 1f, weight: FontWeight = FontWeight.Black) {
    if (text.isEmpty() || alpha <= .01f) return
    val m = ink.measure(text, TextStyle(fontSize = (s / density / fontScale).sp, fontWeight = weight))
    duel2pRimmed(m, c - Offset(m.size.width / 2f, m.size.height / 2f), color, rim, max(1.2f, s * .075f), alpha)
}

/** Draws measured words at [topLeft] with the dark rim of [duel2pText]. [r] is how far the rim reaches, in pixels. */
internal fun DrawScope.duel2pRimmed(m: TextLayoutResult, topLeft: Offset, color: Color, rim: Color = Duel2pRim, r: Float = 1.5f.dp.toPx(), alpha: Float = 1f) {
    for (k in 0 until 8) { val a = k * PI.toFloat() / 4f; drawText(m, rim, topLeft + Offset(cos(a) * r, sin(a) * r), alpha = alpha * .92f) }
    drawText(m, rim.copy(alpha = .45f), topLeft + Offset(0f, r * 1.6f), alpha = alpha)
    drawText(m, color, topLeft, alpha = alpha)
}

/** Words that pop up over the scene and float away, each with a dark rim. Use it instead of [Sparks.say] where the words must read on anything. */
internal class Duel2pSay {
    private class Word(val text: String, val at: Offset, val color: Color, val big: Boolean) { var age = 0f }
    private val words = ArrayList<Word>()
    var on by mutableStateOf(false); private set
    fun say(text: String, at: Offset, color: Color = Color.White, big: Boolean = false) { words += Word(text, at, color, big); on = true }
    fun step(dt: Float) { words.forEach { it.age += dt }; words.removeAll { it.age > 1.1f }; if (words.isEmpty()) on = false }
    fun draw(d: DrawScope, ink: TextMeasurer) = with(d) {
        for (w in words) {
            val k = if (w.age < .13f) .5f + w.age / .13f * .65f else 1.15f - ((w.age - .13f) * .9f).coerceAtMost(.15f); val a = ((1.1f - w.age) / .35f).coerceIn(0f, 1f)
            val m = ink.measure(w.text, TextStyle(fontSize = if (w.big) 30.sp else 22.sp, fontWeight = FontWeight.Black))
            val x = w.at.x.coerceIn(m.size.width * .55f, (size.width - m.size.width * .55f).coerceAtLeast(m.size.width * .55f)); val p = Offset(x, w.at.y - w.age * 40.dp.toPx())
            scale(k, k, p) { duel2pRimmed(m, p - Offset(m.size.width / 2f, m.size.height / 2f), w.color, alpha = a, r = 1.7f.dp.toPx()) }
        }
    }
}

/** Draws [say]'s words, running frames only while there are some. */
@Composable
internal fun Duel2pSayLayer(say: Duel2pSay, modifier: Modifier = Modifier) {
    val ink = rememberTextMeasurer(); var frame by remember { mutableStateOf(0L) }
    if (say.on) LaunchedEffect(say) { var last = -1L; while (say.on) androidx.compose.runtime.withFrameNanos { n -> if (last > 0) say.step(((n - last) / 1e9f).coerceAtMost(.05f)); last = n; frame = n } }
    Canvas(modifier) { frame; if (say.on) say.draw(this, ink) }
}

/** The two people at one phone. Player 1 has the blue side, Player 2 the other. */
internal fun duel2pName(who: Int) = if (who == 0) "Player 1" else "Player 2"

/**
 * Covers the whole board while the phone goes to the other player, so nothing secret can be seen.
 * [who] (0 or 1) is the player it is for: their face, then [title], [line] and a button that hands over the screen.
 */
@Composable
internal fun BoxScope.Duel2pCover(show: Boolean, who: Int, title: String, line: String, button: String, onGo: () -> Unit) {
    val k by animateFloatAsState(if (show) 1f else 0f, spring(dampingRatio = .8f, stiffness = 420f)); if (k < .01f) return
    Box(Modifier.matchParentSize().graphicsLayer { alpha = k.coerceIn(0f, 1f) }.background(Brush.verticalGradient(listOf(Color(0xFF2A1640), Color(0xFF3D2160), Color(0xFF2A1640))), RoundedCornerShape(24.dp))
        .pointerInput(show) { awaitEachGesture { val d = awaitFirstDown(); d.consume(); while (true) { val e = awaitPointerEvent(); e.changes.forEach { it.consume() }; if (e.changes.none { it.pressed }) break } } }
        .semantics { contentDescription = "$title. $line" }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            // Soft rings behind the card, like light on a table.
            for (i in 0..5) drawCircle(Color.White.copy(alpha = .035f), size.minDimension * (.18f + i * .11f), center)
        }
        Surface(Modifier.padding(18.dp).widthIn(max = 330.dp).graphicsLayer { scaleX = .86f + .14f * k; scaleY = scaleX }, shape = RoundedCornerShape(28.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 18.dp, border = BorderStroke(1.dp, Look.Edge)) {
            Column(Modifier.padding(horizontal = 22.dp, vertical = 18.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Canvas(Modifier.size(66.dp)) { drawFace(who, center, size.width * .48f, Mood.HAPPY) }
                Text(title, fontSize = 22.sp, lineHeight = 26.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
                Text(line, fontSize = 14.sp, lineHeight = 19.sp, color = Look.InkSoft, textAlign = TextAlign.Center)
                LookButton(button, Modifier.fillMaxWidth().padding(top = 6.dp).semantics { contentDescription = button }, height = 50.dp, onClick = onGo)
            }
        }
    }
}

/** A small card in a corner of the board saying whose turn it is and what to do; [who] 0 or 1 picks the face. */
@Composable
internal fun BoxScope.Duel2pTurn(who: Int, text: String, align: Alignment = Alignment.TopStart) {
    if (text.isEmpty()) return
    Row(Modifier.align(align).padding(10.dp).background(Look.Cream, RoundedCornerShape(18.dp)).padding(start = 6.dp, end = 12.dp, top = 5.dp, bottom = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Canvas(Modifier.size(26.dp)) { drawFace(who, center, size.width * .48f) }
        Text(text, color = Look.Ink, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Black, maxLines = 1)
    }
}
