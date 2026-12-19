package com.topgames.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.changedToUp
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
    onNext: () -> Unit, onAgain: () -> Unit, onShare: (() -> Unit)?, onHome: () -> Unit, onStar: (Int) -> Unit,
    reduceMotion: Boolean = false
) {
    val won = outcome.kind == OutcomeKind.WIN
    var leaving by remember(outcome.id) { mutableStateOf<(() -> Unit)?>(null) }
    val action = leaving
    if (action != null) {
        // Drop the entire overlay before a potentially expensive game reset, keeping the board inert.
        Box(Modifier.fillMaxSize().then(SwallowTaps))
        LaunchedEffect(outcome.id) {
            withFrameNanos { }
            action()
        }
        return
    }
    fun leave(next: () -> Unit) { if (leaving == null) leaving = next }
    var celebrate by remember(outcome.id) { mutableStateOf(won && !reduceMotion) }
    if (celebrate && !reduceMotion) {
        val burst = remember(outcome.id) { Animatable(0f) }
        LaunchedEffect(outcome.id) {
            onStar(0)
            burst.animateTo(1f, tween(3000, easing = LinearEasing))
            celebrate = false
        }
        LaunchedEffect(outcome.id) { delay(950); onStar(1) }
        Box(Modifier.fillMaxSize().background(Color(0x8819072E)).clickable(onClickLabel = "Skip celebration") { celebrate = false },
            contentAlignment = Alignment.Center) {
            PartyPoppers(outcome.id) { burst.value }
            Text(outcome.title, Modifier.padding(28.dp).graphicsLayer {
                val t = (burst.value * 6f).coerceAtMost(1f)
                scaleX = .68f + .32f * t + .19f * sin(t * PI.toFloat())
                scaleY = scaleX
                alpha = (t * 3).coerceAtMost(1f)
            }.clip(androidx.compose.foundation.shape.RoundedCornerShape(24.dp)).background(Color(0xEE321A59)).padding(20.dp),
                color = Color(0xFFFFE397), fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
        }
        return
    }
    val card = remember(outcome.id, reduceMotion) { Animatable(if (reduceMotion) 1f else 0f) }
    val stars = remember(outcome.id, reduceMotion) { List(3) { Animatable(if (reduceMotion && it < outcome.stars) 1f else 0f) } }
    LaunchedEffect(outcome.id, reduceMotion) {
        if (reduceMotion) return@LaunchedEffect
        card.animateTo(1f, spring(dampingRatio = .68f, stiffness = 320f))
        if (won) for (i in 0 until outcome.stars.coerceIn(0, 3)) {
            onStar(i)
            stars[i].animateTo(1f, spring(dampingRatio = .45f, stiffness = 520f, visibilityThreshold = .05f))
            delay(40)
        }
    }

    Box(
        Modifier.fillMaxSize().background(Color(0xFF1C0F26).copy(alpha = .58f * card.value.coerceIn(0f, 1f)))
            // Nothing underneath can be touched while the card is up.
            .then(com.topgames.ui.SwallowTaps),
        contentAlignment = Alignment.Center
    ) {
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
                LookButton(if (won) "Next level" else "Try again", Modifier.fillMaxWidth(), if (won) Icons.AutoMirrored.Rounded.ArrowForward else Icons.Rounded.Replay) { leave(if (won) onNext else onAgain) }
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                    if (won && onShare != null) SmallAction(Icons.Rounded.Share, "Share", onShare)
                    SmallAction(Icons.Rounded.Home, "All games") { leave(onHome) }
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

// Consume the background down/up only. Consuming every movement cancels wobbly taps on child buttons.
internal val SwallowTaps = Modifier.pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) for (change in awaitPointerEvent().changes) {
            if (change.changedToDown() || change.changedToUp()) change.consume()
        }
    }
}

private class Ribbon(val delay: Float, val dx: Float, val dy: Float, val spin: Float, val color: Color)

@Composable
private fun PartyPoppers(seed: Long, progress: () -> Float) {
    val bits = remember(seed) {
        val random = Random(seed)
        val colors = SweetTones.map { it.body } + Look.Honey + Color.White
        List(156) { i ->
            Ribbon(if (i < 78) random.nextFloat() * .11f else .95f + random.nextFloat() * .1f,
                random.nextFloat() * .65f + .02f, 1.32f + random.nextFloat() * .92f,
                random.nextFloat() * 760f - 380f, colors[i % colors.size])
        }
    }
    Canvas(Modifier.fillMaxSize()) {
        val time = progress() * 3f
        val unit = size.minDimension * .106f
        for (side in listOf(-1f, 1f)) {
            val base = Offset(center.x - side * (center.x - unit), size.height - unit * 1.46f)
            val kick = (1f - kotlin.math.abs(if (time < .8f) time else time - .95f) * 5).coerceIn(0f, 1f)
            val mouth = base + Offset(-side, 1f) * (unit * .24f * kick)
            withTransform({ translate(mouth.x, mouth.y); rotate(side * 31f, Offset.Zero) }) {
                val cone = Path().apply { moveTo(-unit * .46f, 0f); lineTo(unit * .46f, 0f); lineTo(0f, unit * 1.45f); close() }
                drawPath(cone, Brush.horizontalGradient(listOf(Color(0xFF862265), Color(0xFFFC5685), Color(0xFFA51260)), -unit * .45f, unit * .45f))
                for (i in 0..2) {
                    val w = unit * (.45f - i * .13f)
                    drawLine(Color(0xFFFFD456), Offset(-w, unit * .43f * i), Offset(w, unit * .43f * i), unit * .12f, StrokeCap.Round)
                }
                drawOval(Color(0xFF551C61), Offset(-unit * .39f, -unit * .09f), Size(unit * .78f, unit * .18f))
            }
        }
        bits.forEachIndexed { i, b ->
            val age = time - b.delay
            if (age <= 0f || age > 2f) return@forEachIndexed
            val side = if (i % 2 == 0) 1f else -1f
            val pos = Offset(center.x + side * (unit - center.x + size.width * b.dx * age + unit * .3f * sin(age * 9f + i)),
                size.height * (1f - b.dy * age + 1.16f * age * age) - unit * 1.46f)
            val length = unit * (if (i % 5 == 0) .57f else .23f)
            val width = unit * (.064f + .075f * kotlin.math.abs(sin(age * 10f + i)))
            rotate(b.spin * age, pos) {
                drawRoundRect(b.color, pos, Size(length, width), androidx.compose.ui.geometry.CornerRadius(width * .25f),
                    alpha = ((3f - time) * 3).coerceIn(0f, 1f))
            }
        }
    }
}
