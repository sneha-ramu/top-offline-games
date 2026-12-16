package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.ui.Look
import com.topgames.ui.LookButton
import kotlin.math.PI
import kotlin.math.sin

// Shared by the brain games (Brain Riddles, Atlas Trivia, Colour Clash, Memory Grid, Echo Lights, Number Hunt).
//
//  BrainAnswer(...)        one answer to tap: a raised card with a badge, that pops when right and shakes and greys when wrong
//  BrainAnswerMark         what an answer shows: nothing yet, right, or tried and wrong
//  BrainResult(...)        a card over the board at the end of a run: the score, the best, and one or two buttons
//  BrainShake              a short side-to-side shake to play on a wrong touch; read [BrainShake.dx] while drawing
//  drawBrainTick / drawBrainCross   the marks on answers, drawn, not typed

enum class BrainAnswerMark { None, Right, Wrong }

/** The colours of one answer card: [face] its top, [ink] its words, [badge] the little round label. */
internal class BrainAnswerLook(val face: Color, val ink: Color, val badge: Color, val badgeInk: Color = Color.White)

/**
 * One answer to tap. [tag] is a short label in the badge (A, B, C, D) so answers never differ by colour only.
 * [shake] changes each time this answer was tried and found wrong.
 */
@Composable
internal fun BrainAnswer(modifier: Modifier, text: String, tag: String, look: BrainAnswerLook, mark: BrainAnswerMark, dim: Boolean, shake: Int, height: Dp, fontSize: Int = 17, onClick: () -> Unit) {
    val wobble = remember { Animatable(0f) }; val pop = remember { Animatable(0f) }
    LaunchedEffect(shake) { if (shake > 0) { wobble.snapTo(1f); wobble.animateTo(0f, tween(420, easing = LinearEasing)) } }
    LaunchedEffect(mark) { if (mark == BrainAnswerMark.Right) { pop.snapTo(0f); pop.animateTo(1f, spring(dampingRatio = .4f, stiffness = 380f)) } }
    val gone by animateFloatAsState(if (dim || mark == BrainAnswerMark.Wrong) 1f else 0f, tween(260))
    val touch = remember { MutableInteractionSource() }; val down by touch.collectIsPressedAsState()
    val sink by animateFloatAsState(if (down) 1f else 0f, spring(dampingRatio = .6f, stiffness = 900f))
    val green = if (Look.dark) Color(0xFF3FAF7A) else Color(0xFF3BB273); val grey = if (Look.dark) Color(0xFF4A4060) else Color(0xFFE2D9D2)
    Box(modifier.heightIn(min = height).graphicsLayer {
        translationX = sin(wobble.value * 26f) * wobble.value * 9.dp.toPx(); val p = if (mark == BrainAnswerMark.Right) 1f + .07f * sin(pop.value * PI.toFloat()) else 1f; scaleX = p * (1f - .03f * sink); scaleY = scaleX
    }.semantics { contentDescription = "$tag: $text${when (mark) { BrainAnswerMark.Right -> ", right"; BrainAnswerMark.Wrong -> ", tried, not right"; else -> "" }}" }
        .clickable(touch, null) { onClick() }
        .drawBehind {
            val face = when (mark) { BrainAnswerMark.Right -> green; else -> lerp(look.face, grey, gone * .8f) }
            val foot = 4.dp.toPx() * (1f - sink * .6f); val r = CornerRadius(16.dp.toPx())
            drawRoundRect(Color.Black.copy(alpha = if (Look.dark) .32f else .16f), Offset(0f, 4.dp.toPx()), Size(size.width, size.height - 2.dp.toPx()), r)
            drawRoundRect(lerp(face, Color.Black, .26f), Offset(0f, sink * 2.dp.toPx()), Size(size.width, size.height - sink * 2.dp.toPx()), r)
            drawRoundRect(Brush.verticalGradient(listOf(lerp(face, Color.White, .22f), face), 0f, size.height), Offset(0f, sink * 2.dp.toPx()), Size(size.width, size.height - foot - sink * 2.dp.toPx()), r)
            drawRoundRect(Color.White.copy(alpha = .30f), Offset(size.width * .06f, 3.dp.toPx() + sink * 2.dp.toPx()), Size(size.width * .5f, 3.dp.toPx()), CornerRadius(2.dp.toPx()))
        }, contentAlignment = Alignment.CenterStart) {
        Row(Modifier.padding(start = 10.dp, end = 12.dp, top = 6.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(30.dp).drawBehind {
                val c = when (mark) { BrainAnswerMark.Right -> Color.White; BrainAnswerMark.Wrong -> lerp(look.badge, grey, .7f); else -> look.badge }
                drawCircle(c); drawCircle(Color.White.copy(alpha = .35f), size.minDimension * .36f, center + Offset(-size.width * .1f, -size.height * .12f))
                when (mark) { BrainAnswerMark.Right -> drawBrainTick(center, size.minDimension * .26f, green); BrainAnswerMark.Wrong -> drawBrainCross(center, size.minDimension * .2f, Color.White); else -> {} }
            }, contentAlignment = Alignment.Center) { if (mark == BrainAnswerMark.None) Text(tag, color = look.badgeInk, fontSize = 14.sp, fontWeight = FontWeight.Black) }
            Text(text, color = if (mark == BrainAnswerMark.Right) Color.White else look.ink.copy(alpha = 1f - .45f * gone), fontSize = fontSize.sp, lineHeight = (fontSize + 4).sp, fontWeight = FontWeight.Bold)
        }
    }
}

internal fun DrawScope.drawBrainTick(c: Offset, q: Float, color: Color) {
    val a = c + Offset(-q, 0f); val b = c + Offset(-q * .25f, q * .8f); val e = c + Offset(q * 1.15f, -q * .9f)
    drawLine(color, a, b, q * .45f, StrokeCap.Round); drawLine(color, b, e, q * .45f, StrokeCap.Round)
}
internal fun DrawScope.drawBrainCross(c: Offset, q: Float, color: Color) {
    drawLine(color, c + Offset(-q, -q), c + Offset(q, q), q * .5f, StrokeCap.Round); drawLine(color, c + Offset(q, -q), c + Offset(-q, q), q * .5f, StrokeCap.Round)
}

/** A short shake for a wrong touch. Call [hit] and read [dx] (pixels) while drawing. */
@Stable
internal class BrainShake {
    private val k = Animatable(0f)
    suspend fun hit() { k.snapTo(1f); k.animateTo(0f, tween(380, easing = LinearEasing)) }
    fun dx(px: Float) = sin(k.value * 28f) * k.value * px
}

/**
 * A card that lies over the board at the end of a run. [big] is the number that matters, [lines] say a little more
 * ("Best 340"). [main] is the first button, [other] an optional quiet one.
 */
@Composable
internal fun BoxScope.BrainResult(show: Boolean, title: String, big: String, lines: List<String>, main: String, onMain: () -> Unit, other: String? = null, onOther: () -> Unit = {}, newBest: Boolean = false, art: (DrawScope.(Float) -> Unit)? = null) {
    val k by animateFloatAsState(if (show) 1f else 0f, spring(dampingRatio = .7f, stiffness = 360f)); if (k < .01f) return
    var keep by remember { mutableStateOf(Triple(title, big, lines)) }; if (show) keep = Triple(title, big, lines)
    Box(Modifier.matchParentSize().graphicsLayer { alpha = k.coerceIn(0f, 1f) }.drawBehind { drawRoundRect(Color(0xFF1C0F26).copy(alpha = .38f), cornerRadius = CornerRadius(26.dp.toPx())) }
        .clickable(remember { MutableInteractionSource() }, null) { }, contentAlignment = Alignment.Center) {
        Surface(Modifier.padding(18.dp).widthIn(max = 340.dp).fillMaxWidth().graphicsLayer { scaleX = .86f + .14f * k; scaleY = scaleX; translationY = (1f - k) * 40.dp.toPx() }, shape = RoundedCornerShape(28.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 14.dp) {
            Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 18.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (art != null) Canvas(Modifier.size(88.dp, 64.dp)) { art(k) }
                Text(keep.first, fontSize = 19.sp, lineHeight = 24.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
                Text(keep.second, fontSize = 44.sp, lineHeight = 50.sp, fontWeight = FontWeight.Black, color = Look.Accent)
                if (newBest) Surface(shape = CircleShape, color = Look.Honey, contentColor = Color(0xFF5A3410)) { Text("New best!", Modifier.padding(horizontal = 14.dp, vertical = 4.dp), fontSize = 14.sp, fontWeight = FontWeight.Black) }
                for (l in keep.third) Text(l, fontSize = 15.sp, lineHeight = 20.sp, color = Look.InkSoft, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                Spacer(Modifier.height(8.dp))
                LookButton(main, Modifier.fillMaxWidth(), height = 52.dp, onClick = onMain)
                if (other != null) LookButton(other, Modifier.fillMaxWidth().padding(top = 6.dp), quiet = true, height = 46.dp, onClick = onOther)
            }
        }
    }
}

/** Seconds since this screen opened, ticking with the frames, for gentle background motion. */
@Composable
internal fun rememberBrainClock(): State<Float> {
    val t = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) { val start = withFrameNanos { it }; while (true) withFrameNanos { n -> t.floatValue = (n - start) / 1_000_000_000f } }
    return t
}

/** Soft points of light that drift up slowly and breathe, so a board never looks still. */
internal fun DrawScope.drawBrainMotes(t: Float, seed: Int, count: Int, color: Color, radius: Float, rise: Float = 1f) {
    val r = kotlin.random.Random(seed)
    repeat(count) {
        val x0 = r.nextFloat(); val y0 = r.nextFloat(); val speed = .012f + r.nextFloat() * .025f; val phase = r.nextFloat() * 6.28f; val rad = radius * (.5f + r.nextFloat())
        val y = (((y0 - t * speed * rise) % 1f) + 1f) % 1f; val x = x0 + kotlin.math.sin(t * .5f + phase) * .025f
        val a = (kotlin.math.sin(t * 1.1f + phase) * .35f + .65f) * (minOf(y, 1f - y) * 5f).coerceIn(0f, 1f)
        val c = Offset(x * size.width, y * size.height)
        drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(color.copy(alpha = color.alpha * a), Color.Transparent), c, rad * 3f), rad * 3f, c)
        drawCircle(color.copy(alpha = color.alpha * a), rad * .6f, c)
    }
}
