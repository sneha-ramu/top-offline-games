package com.topgames.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AllInclusive
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.TopGamesStore
import com.topgames.ui.games.ReadableInk
import com.topgames.ui.games.drawReadable
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

// The pieces every rebuilt game is made of. See docs/HOW_TO_BUILD_A_GAME.md.

// ==================== SPARKS ====================

/**
 * Crumbs, floating points and things that fly across the board. Put one [SparkLayer] over the board and call
 * [burst], [say] and [fly] with places in pixels of that layer. Runs frames only while something is moving.
 */
@Stable
internal class Sparks {
    private class Bit(var x: Float, var y: Float, var vx: Float, var vy: Float, val color: Color, val r: Float, val long: Float, var age: Float = 0f)
    private class Word(val text: String, val at: Offset, val color: Color, val big: Boolean, var age: Float = 0f)
    private class Flyer(val from: Offset, val to: Offset, val wait: Float, val long: Float, val bend: Float, val done: () -> Unit, val draw: DrawScope.(Offset, Float) -> Unit, var age: Float = 0f)

    private val bits = ArrayList<Bit>(); private val words = ArrayList<Word>(); private val flyers = ArrayList<Flyer>()
    private val rng = Random(5)
    internal var on by mutableStateOf(false)
    internal var frame by mutableStateOf(0L)

    /** [size] is about one board cell in pixels; everything else follows from it. */
    fun burst(at: Offset, color: Color, size: Float, n: Int = 7, push: Float = 1f) {
        if (bits.size > 260) return
        repeat(n) { val a = rng.nextFloat() * 2 * PI.toFloat(); val v = size * (2.2f + rng.nextFloat() * 4.4f) * push; bits += Bit(at.x, at.y, cos(a) * v, sin(a) * v - size * 2.6f * push, if (it % 3 == 0) lerp(color, Color.White, .45f) else color, size * (.05f + rng.nextFloat() * .09f), .45f + rng.nextFloat() * .35f) }
        on = true
    }
    fun say(text: String, at: Offset, color: Color = Color.White, big: Boolean = false) { words += Word(text, at, color, big); on = true }
    /** Sends a drawing from one place to another along a bow. [draw] gets the place now and how far it is, 0..1. */
    fun fly(from: Offset, to: Offset, seconds: Float = .55f, wait: Float = 0f, bend: Float = .25f, done: () -> Unit = {}, draw: DrawScope.(Offset, Float) -> Unit) { flyers += Flyer(from, to, wait, seconds, bend, done, draw); on = true }

    internal fun step(dt: Float, gravity: Float) {
        for (b in bits) { b.age += dt; b.vy += gravity * dt; b.x += b.vx * dt; b.y += b.vy * dt }
        bits.removeAll { it.age >= it.long }
        words.forEach { it.age += dt }; words.removeAll { it.age > 1.05f }
        flyers.forEach { it.age += dt }
        flyers.filter { it.age >= it.wait + it.long }.let { over -> flyers.removeAll(over.toSet()); over.forEach { it.done() } }
        if (bits.isEmpty() && words.isEmpty() && flyers.isEmpty()) on = false
    }

    internal fun draw(d: DrawScope, ink: TextMeasurer) = with(d) {
        for (b in bits) { val k = 1f - b.age / b.long; drawCircle(b.color, b.r * (.4f + .6f * k), Offset(b.x, b.y), alpha = k.coerceIn(0f, 1f)) }
        for (f in flyers) { val t = ((f.age - f.wait) / f.long).coerceIn(0f, 1f); val k = t * t * (3 - 2 * t); val way = f.to - f.from; val side = Offset(-way.y, way.x) * (sin(k * PI.toFloat()) * f.bend); f.draw(this, f.from + way * k + side, k) }
        for (w in words) {
            val k = if (w.age < .13f) .5f + w.age / .13f * .65f else 1.15f - ((w.age - .13f) * .9f).coerceAtMost(.15f); val a = ((1.05f - w.age) / .35f).coerceIn(0f, 1f)
            val m = ink.measure(w.text, TextStyle(w.color, fontSize = if (w.big) 30.sp else 21.sp, fontWeight = FontWeight.Black))
            val x = w.at.x.coerceIn(m.size.width * .55f, (size.width - m.size.width * .55f).coerceAtLeast(m.size.width * .55f)); val p = Offset(x, w.at.y - w.age * 40.dp.toPx())
            // Floating points sit right on the picture: a dark rim keeps them readable on every board and world.
            scale(k, k, p) { drawReadable(m, p - Offset(m.size.width / 2f, m.size.height / 2f), alpha = a, rim = if (w.color.luminance() > .52f) ReadableInk else Color.White) }
        }
    }
}

@Composable
internal fun SparkLayer(sparks: Sparks, modifier: Modifier = Modifier) {
    val ink = rememberTextMeasurer(); var gravity by remember { mutableStateOf(1800f) }
    LaunchedEffect(sparks.on) {
        if (!sparks.on) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (sparks.on) withFrameNanos { now -> sparks.step(((now - last) / 1e9f).coerceIn(0f, .04f), gravity); last = now; sparks.frame = now }
    }
    Canvas(modifier) { gravity = 620.dp.toPx(); sparks.frame; sparks.draw(this, ink) }
}

// ==================== LAYOUT ====================

/**
 * Where everything goes. Upright: goal card, board, tools under each other. Sideways and on a computer: cards and tools
 * in a column beside the board. [ratio] is the board's width divided by its height for each case.
 */
@Composable
internal fun GameTable(
    ratio: (wide: Boolean) -> Float,
    top: @Composable (modifier: Modifier, wide: Boolean) -> Unit,
    tools: @Composable (modifier: Modifier, wide: Boolean) -> Unit,
    side: Dp = 280.dp, most: Dp = 760.dp,
    board: @Composable BoxScope.(wide: Boolean) -> Unit
) = BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
    val wide = maxWidth > 600.dp && maxWidth > maxHeight * 1.05f
    val r = ratio(wide)
    if (wide) {
        val compact = maxHeight < 320.dp && LocalDensity.current.fontScale >= 1.25f
        val column = if (compact) minOf(side + 54.dp, maxWidth * .45f) else minOf(side, maxWidth * .36f)
        val h = minOf(maxHeight - 24.dp, (maxWidth - column - 70.dp) / r, most)
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.width(column), verticalArrangement = Arrangement.spacedBy(14.dp)) { top(Modifier.fillMaxWidth(), true); tools(Modifier.fillMaxWidth(), true) }
            Box(Modifier.size(h * r, h), contentAlignment = Alignment.Center) { board(true) }
        }
    } else Column(Modifier.widthIn(max = 620.dp).fillMaxSize().padding(horizontal = 12.dp, vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        top(Modifier.fillMaxWidth(), false)
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) { val w = minOf(maxWidth, maxHeight * r); Box(Modifier.size(w, w / r), contentAlignment = Alignment.Center) { board(false) } }
        tools(Modifier.fillMaxWidth(), false)
    }
}

/** Tools in one row, or two by two in the side column. */
@Composable
internal fun ToolGrid(modifier: Modifier, wide: Boolean, vararg tools: @Composable (Modifier) -> Unit) {
    if (!wide) {
        Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            tools.forEach { it(Modifier.weight(1f)) }
        }
        return
    }
    BoxWithConstraints(modifier) {
        // With large text the goal can use most of a short landscape column.
        // Reflow the tools before the last row loses its touch area.
        val rows = (tools.size + 1) / 2
        val short = maxHeight < (rows * 64 + (rows - 1) * 10).dp
        val oneRow = short && maxWidth >= (tools.size * 48 + (tools.size - 1) * 4).dp
        if (oneRow) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                tools.forEach { it(Modifier.weight(1f)) }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                tools.toList().chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        pair.forEach { it(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

// ==================== CARDS AND TOOLS ====================

/** What to reach and how far you are. [badge] is the one number that matters most, such as moves left. */
@Composable
internal fun GoalCard(
    modifier: Modifier, title: String, value: String? = null, progress: Float? = null,
    badge: String? = null, badgeLabel: String = "", badgeIcon: ImageVector? = null, low: Boolean = false, middle: (@Composable () -> Unit)? = null
) = Surface(modifier, shape = RoundedCornerShape(24.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 8.dp) {
    Row(Modifier.padding(start = 18.dp, end = if (badge != null || badgeIcon != null) 10.dp else 18.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            val largeText = LocalDensity.current.fontScale >= 1.25f
            Text(title, color = Look.InkSoft, fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.Bold,
                maxLines = if (largeText) 2 else 1, overflow = TextOverflow.Ellipsis)
            if (value != null) {
                // At large text sizes, let the goal wrap before shrinking it.
                var size by remember(value, largeText) { mutableStateOf(if (largeText) 19f else 25f) }
                Text(value, fontSize = size.sp, lineHeight = (size + 3).sp, fontWeight = FontWeight.Black,
                    maxLines = if (largeText) 2 else 1, softWrap = largeText, overflow = TextOverflow.Ellipsis,
                    onTextLayout = { if (it.hasVisualOverflow && size > 17f) size -= 1f })
            }
            middle?.invoke()
            if (progress != null) GoalBar(progress)
        }
        if (badge != null || badgeIcon != null) GoalBadge(badge, badgeLabel, badgeIcon, low)
    }
}

/**
 * The purple box on the goal card. Its number and word always stay inside it, at any text size the phone is set to:
 * each shrinks just enough to fit (down to a readable smallest size) and only past that is it clipped at the box's edge.
 */
@Composable
private fun GoalBadge(badge: String?, label: String, icon: ImageVector?, low: Boolean) {
    val ink = rememberTextMeasurer(); val density = LocalDensity.current; val base = LocalTextStyle.current
    BoxWithConstraints(Modifier.size(68.dp).clip(RoundedCornerShape(18.dp)).background(if (low) Color(0xFFD8315B) else Look.Plum).padding(horizontal = 4.dp, vertical = 3.dp), contentAlignment = Alignment.Center) {
        val wide = constraints.maxWidth; val tall = constraints.maxHeight
        val big = badge?.let { if (it.length > 4) 17f else if (it.length > 3) 21f else 27f } ?: 0f
        val iconTall = with(density) { 28.dp.roundToPx() }
        val (fv, fl) = remember(badge, label, icon != null, wide, tall, density, base) {
            fun top(f: Float) = ink.measure(badge ?: "", base.merge(TextStyle(fontSize = (big * f).sp, lineHeight = (30 * f).sp, fontWeight = FontWeight.Black)), softWrap = false, maxLines = 1, density = density).size
            fun under(f: Float) = if (label.isEmpty()) IntSize.Zero else ink.measure(label, base.merge(TextStyle(fontSize = (12 * f).sp, lineHeight = (13 * f).sp, fontWeight = FontWeight.Bold)), softWrap = false, maxLines = 1, density = density).size
            // Never smaller than about 12 dp for the number and 9 dp for the word, whatever the text size setting.
            val vMin = if (icon != null || badge.isNullOrEmpty()) 1f else (12f / (big * density.fontScale)).coerceAtMost(1f)
            val lMin = (9f / (12f * density.fontScale)).coerceAtMost(1f)
            var fv = 1f; var fl = 1f
            if (icon == null) while (fv > vMin && top(fv).width > wide) fv = maxOf(vMin, fv - .04f)
            while (fl > lMin && under(fl).width > wide) fl = maxOf(lMin, fl - .04f)
            while ((if (icon != null) iconTall else top(fv).height) + under(fl).height > tall && (fv > vMin || fl > lMin)) { fv = maxOf(vMin, fv * .94f); fl = maxOf(lMin, fl * .94f) }
            // The word never outgrows its number: at most its usual size, or three quarters of the number when that is bigger.
            if (icon == null && !badge.isNullOrEmpty()) fl = maxOf(lMin, minOf(fl, maxOf(12f, .75f * big * fv * density.fontScale) / (12f * density.fontScale)))
            fv to fl
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            if (icon != null) Icon(icon, null, Modifier.size(28.dp), tint = Color.White)
            else Text(badge!!, Modifier.wrapContentWidth(unbounded = true), color = Color.White, fontSize = (big * fv).sp, lineHeight = (30 * fv).sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false)
            if (label.isNotEmpty()) Text(label, Modifier.wrapContentWidth(unbounded = true), color = Color.White.copy(alpha = .88f), fontSize = (12 * fl).sp, lineHeight = (13 * fl).sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
        }
    }
}

@Composable
internal fun GoalBar(value: Float, modifier: Modifier = Modifier) {
    val shown by animateFloatAsState(value.coerceIn(0f, 1f), spring(stiffness = Spring.StiffnessLow))
    Box(modifier.fillMaxWidth().height(10.dp).clip(CircleShape).background(Look.CreamDeep)) {
        if (shown > .004f) Box(Modifier.fillMaxHeight().fillMaxWidth(shown.coerceAtLeast(.04f)).clip(CircleShape).background(Brush.horizontalGradient(listOf(Color(0xFFF2385F), Color(0xFFFF9A3D)))))
    }
}

/** Keep the complete action name on narrow boards, including with accessibility text enabled. */
@Composable
internal fun ToolLabel(label: String, tint: Color, size: Int = 13) {
    val ink = rememberTextMeasurer()
    val density = LocalDensity.current
    val base = LocalTextStyle.current
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 2.dp), contentAlignment = Alignment.Center) {
        val width = constraints.maxWidth
        val fitted = remember(label, width, base, density, size) {
            // Hinting rounds glyph widths independently. A scaled estimate can still
            // lose the final letters, so verify it at the size we actually draw.
            val scale = density.fontScale.coerceAtLeast(1f)
            val floor = minOf(size.toFloat(), 9.5f / scale)
            val ceiling = minOf(size.toFloat(), 20f / scale)
            fun measured(sp: Float) = ink.measure(
                label, base.merge(TextStyle(fontSize = sp.sp, fontWeight = FontWeight.Black)),
                softWrap = false, maxLines = 1, density = density
            ).size.width.coerceAtLeast(1)
            val available = (width - 2).coerceAtLeast(1)
            val natural = measured(ceiling)
            if (natural <= available) ceiling else {
                var candidate = (ceiling * available / natural).coerceIn(floor, ceiling)
                while (candidate > floor && measured(candidate) > available) {
                    candidate = (candidate - .5f / scale).coerceAtLeast(floor)
                }
                candidate
            }
        }
        Text(label, color = tint, fontSize = fitted.sp, lineHeight = (fitted * 1.25f).sp,
            fontWeight = FontWeight.Black, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
    }
}

/** A tall tool with its picture on top. [left] counts how often it can still be used. */
@Composable
internal fun ToolTile(modifier: Modifier, icon: ImageVector, label: String, left: Int? = null, active: Boolean = false, ready: Boolean = true, onClick: () -> Unit) {
    val touch = remember { MutableInteractionSource() }; val usable = ready && (left == null || left > 0)
    Surface(
        onClick = onClick, enabled = usable, interactionSource = touch, modifier = modifier.height(64.dp).pressSink(touch), shape = RoundedCornerShape(20.dp),
        color = if (active) Color(0xFFFFD45E) else Look.Cream.copy(alpha = if (left == 0) .45f else 1f), shadowElevation = if (usable) 6.dp else 0.dp, border = if (active) BorderStroke(2.dp, Color.White) else null
    ) {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Box(Modifier.width(64.dp), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = if (active) Color(0xFF7A3E8E) else if (usable) Look.Accent else Look.InkSoft, modifier = Modifier.size(25.dp))
                if (left != null) Text("$left", color = Color.White, fontSize = 13.sp, lineHeight = 15.sp, fontWeight = FontWeight.Black, maxLines = 1, modifier = Modifier.align(Alignment.TopEnd).clip(CircleShape).background(Look.Plum).padding(horizontal = 6.dp, vertical = 1.dp))
            }
            ToolLabel(label, if (active) Color(0xFF3F1B45) else Look.Ink)
        }
    }
}

/** Switches between levels and playing for ever. Both games wait for you, so nothing is lost. */
@Composable
internal fun EndlessTool(modifier: Modifier, store: TopGamesStore, gameId: String, endless: Boolean, ready: Boolean = true) =
    ToolTile(modifier, if (endless) Icons.Rounded.Flag else Icons.Rounded.AllInclusive, if (endless) "Levels" else "Endless", ready = ready) { store.playTap(); store.setEndless(gameId, !endless) }

/** A short cheer in the middle of the board. Give it a new [text] to show it again. */
@Composable
internal fun Cheer(text: String?) {
    val k by animateFloatAsState(if (text != null) 1f else 0f, spring(dampingRatio = .5f, stiffness = 420f)); var words by remember { mutableStateOf("") }
    if (text != null) words = text
    if (k > .02f) Surface(Modifier.graphicsLayer { scaleX = .5f + .5f * k; scaleY = scaleX; alpha = k.coerceIn(0f, 1f) }, shape = CircleShape, color = Look.Cream, contentColor = Look.Ink, shadowElevation = 10.dp) {
        Text(words, Modifier.padding(horizontal = 22.dp, vertical = 11.dp), fontWeight = FontWeight.Black, fontSize = 18.sp, maxLines = 1)
    }
}

// ==================== DRAWING ====================

/** The dark glass board pieces lie on, with a light edge. Reads well on every world, by day and night. */
internal fun DrawScope.drawBoardGlass(radius: Float, topLeft: Offset = Offset.Zero, area: Size = size) {
    drawRoundRect(Color(0xFF2A1844).copy(alpha = .90f), topLeft, area, CornerRadius(radius))
    drawRoundRect(Color.White.copy(alpha = .30f), topLeft, area, CornerRadius(radius), style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx()))
}

/** A glossy block: light from above, darker foot, soft shine. */
internal fun DrawScope.drawJewelBlock(at: Offset, s: Float, color: Color, alpha: Float = 1f) {
    val g = s * .035f; val o = at + Offset(g, g); val w = s - 2 * g; val r = CornerRadius(w * .20f)
    drawRoundRect(lerp(color, Color.Black, .34f), o, Size(w, w), r, alpha = alpha)
    drawRoundRect(Brush.verticalGradient(listOf(lerp(color, Color.White, .42f), color), o.y, o.y + w * .7f), o, Size(w, w * .91f), r, alpha = alpha)
    drawRoundRect(Brush.verticalGradient(listOf(lerp(color, Color.White, .16f), lerp(color, Color.Black, .06f)), o.y + w * .1f, o.y + w * .8f), o + Offset(w * .11f, w * .11f), Size(w * .78f, w * .69f), CornerRadius(w * .13f), alpha = alpha)
    drawRoundRect(Color.White.copy(alpha = .42f), o + Offset(w * .17f, w * .15f), Size(w * .40f, w * .10f), CornerRadius(w * .05f), alpha = alpha)
}
