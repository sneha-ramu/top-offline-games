package com.topgames.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.GameOutcomeBanner
import com.topgames.core.OutcomeKind
import com.topgames.core.VaultGame
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** What you see when a round ends. Shows only things that really happened: stars, score, best score. */
@Composable
internal fun ResultCard(
    game: VaultGame, outcome: GameOutcomeBanner, best: Int,
    onNext: () -> Unit, onAgain: () -> Unit, onShare: () -> Unit, onHome: () -> Unit, onStar: (Int) -> Unit
) {
    val won = outcome.kind == OutcomeKind.WIN
    val card = remember(outcome.id) { Animatable(0f) }
    val stars = remember(outcome.id) { List(3) { Animatable(0f) } }
    val confetti = remember(outcome.id) { Animatable(0f) }
    LaunchedEffect(outcome.id) {
        card.animateTo(1f, spring(dampingRatio = .68f, stiffness = 320f))
        if (won) for (i in 0 until outcome.stars) {
            onStar(i)
            stars[i].animateTo(1f, spring(dampingRatio = .45f, stiffness = 520f, visibilityThreshold = .05f))
            delay(40)
        }
    }
    LaunchedEffect(outcome.id) { if (won) confetti.animateTo(1f, tween(3200, easing = LinearEasing)) }

    Box(
        Modifier.fillMaxSize().background(Color(0xFF1C0F26).copy(alpha = .58f * card.value.coerceIn(0f, 1f)))
            // Nothing underneath can be touched while the card is up.
            .pointerInput(outcome.id) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } },
        contentAlignment = Alignment.Center
    ) {
        if (won) ConfettiRain(outcome.id) { confetti.value }
        LookCard(
            Modifier.padding(20.dp).widthIn(max = 400.dp).fillMaxWidth().graphicsLayer {
                val k = card.value; scaleX = .86f + .14f * k; scaleY = scaleX; alpha = k.coerceIn(0f, 1f); translationY = (1f - k) * 60.dp.toPx()
            }, radius = 32.dp
        ) {
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(24.dp).fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (won) {
                    Canvas(Modifier.fillMaxWidth().height(104.dp).semantics { contentDescription = "${outcome.stars} of 3 stars" }) {
                        for (i in 0..2) {
                            val r = if (i == 1) 42.dp.toPx() else 32.dp.toPx()
                            val c = Offset(size.width / 2 + (i - 1) * 84.dp.toPx(), if (i == 1) 48.dp.toPx() else 60.dp.toPx())
                            drawCookieStar(c, r, (i - 1) * 8f, lit = false)
                            val k = stars[i].value
                            if (k > 0f) drawCookieStar(c, r * k, (1f - k) * -40f + (i - 1) * 8f, lit = true)
                        }
                    }
                }
                Text(outcome.title, fontSize = 26.sp, lineHeight = 31.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
                if (won) {
                    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(36.dp)) {
                        Figure("Score", outcome.scoreEarned)
                        Figure("Your best", maxOf(best, outcome.scoreEarned))
                    }
                } else Text(outcome.subtitle, fontSize = 16.sp, lineHeight = 22.sp, color = Look.InkSoft, textAlign = TextAlign.Center)
                Spacer(Modifier.height(12.dp))
                LookButton(if (won) "Next level" else "Try again", Modifier.fillMaxWidth(), if (won) Icons.AutoMirrored.Rounded.ArrowForward else Icons.Rounded.Replay) { if (won) onNext() else onAgain() }
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                    if (won) SmallAction(Icons.Rounded.Share, "Share", onShare)
                    SmallAction(Icons.Rounded.Home, "All games", onHome)
                }
            }
        }
    }
}

@Composable
private fun Figure(label: String, value: Int) = Column(horizontalAlignment = Alignment.CenterHorizontally) {
    Text(grouped(value), fontSize = 24.sp, lineHeight = 28.sp, fontWeight = FontWeight.Black, color = Look.Accent)
    Text(label, fontSize = 13.sp, color = Look.InkSoft)
}

@Composable
private fun SmallAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) =
    androidx.compose.material3.TextButton(onClick, Modifier.heightIn(min = 48.dp)) {
        androidx.compose.material3.Icon(icon, null, Modifier.size(19.dp), tint = Look.Accent); Spacer(Modifier.width(7.dp))
        Text(label, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Look.Accent)
    }

internal fun grouped(n: Int): String = n.toString().reversed().chunked(3).joinToString(",").reversed()

/** A plump rounded star. Unlit ones are a soft dent in the card. */
internal fun DrawScope.drawCookieStar(c: Offset, r: Float, turn: Float, lit: Boolean) = rotate(turn, c) {
    val p = Path().apply {
        for (i in 0 until 10) {
            val a = -PI / 2 + i * PI / 5; val q = if (i % 2 == 0) r * .86f else r * .46f
            val x = c.x + (cos(a) * q).toFloat(); val y = c.y + (sin(a) * q).toFloat()
            if (i == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }
    val round = Stroke(r * .30f, join = StrokeJoin.Round)
    if (!lit) { drawPath(p, Look.CreamDeep); drawPath(p, Look.CreamDeep, style = round); return@rotate }
    translateBy(0f, r * .08f) { drawPath(p, Color(0xFFC97A12)); drawPath(p, Color(0xFFC97A12), style = round) }
    val fill = Brush.verticalGradient(listOf(Color(0xFFFFE68A), Color(0xFFFFB52E)), c.y - r, c.y + r)
    drawPath(p, fill); drawPath(p, fill, style = round)
    drawOval(Color.White.copy(alpha = .60f), Offset(c.x - r * .34f, c.y - r * .62f), Size(r * .34f, r * .20f))
}

private inline fun DrawScope.translateBy(x: Float, y: Float, block: DrawScope.() -> Unit) {
    drawContext.transform.translate(x, y); block(); drawContext.transform.translate(-x, -y)
}

@Composable
private fun ConfettiRain(seed: Long, progress: () -> Float) {
    class Bit(val x: Float, val delay: Float, val speed: Float, val sway: Float, val spin: Float, val color: Color, val size: Float)
    val bits = remember(seed) {
        val r = Random(seed * 31 + 7)
        val colors = SweetTones.map { it.body } + Look.Honey + Color.White
        List(70) { Bit(r.nextFloat(), r.nextFloat() * .45f, .9f + r.nextFloat() * .7f, r.nextFloat() * 6.28f, r.nextFloat() * 900f - 450f, colors[it % colors.size], 5f + r.nextFloat() * 5f) }
    }
    Canvas(Modifier.fillMaxSize()) {
        val t = progress()
        if (t <= 0f || t >= 1f) return@Canvas
        for (b in bits) {
            val k = ((t - b.delay) * b.speed / .55f); if (k <= 0f || k > 1.1f) continue
            val p = Offset((b.x + .025f * sin(b.sway + t * 14f)) * size.width, (k * 1.12f - .06f) * size.height); val s = b.size.dp.toPx()
            rotate(b.spin * t, p) { drawRect(b.color, Offset(p.x - s / 2, p.y - s / 4), Size(s, s * .55f), alpha = (1.2f - k).coerceIn(0f, 1f)) }
        }
    }
}
