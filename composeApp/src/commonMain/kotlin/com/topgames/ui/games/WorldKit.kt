package com.topgames.ui.games

import androidx.compose.foundation.background
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.key.*
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.TopGamesStore
import com.topgames.ui.*
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

// The parts that games with a little world share. How to use them:
//
//  TIME      val clock = rememberWorldClock(session)
//            WorldLoop(clock, running = !finished) { dt -> /* always 1/60 s */ }
//            Canvas { clock.frame; /* draw your world */ }          reading clock.frame redraws on every frame
//            The clock stops by itself while the app is hidden or the guide is open, and then shows WorldPauseCard(clock) until
//            the player taps. For the guide to be noticed, wrap the pages:  internal val MyGuide = pausing(listOf(GuidePage(...)))
//  LAYOUT    WorldTable(top, tools) { wide -> world }                the world takes all the room that is left, with round corners
//  HINT      WorldHint("Tap to hop", Modifier.align(Alignment.BottomCenter))     touches go straight through it
//  SPRITES   val book = rememberSpriteBook()
//            book.draw(this, "oak", at, w, h) { /* drawn once, then stamped */ }     hundreds of stamps cost next to nothing
//  ISO       val iso = Iso(u, origin); isoBox(iso, x, y, z, w, d, h, colour); isoGable(...); onFace(iso.left(...)) { window, door }
//            u is half the width of one tile. x runs down to the right, y down to the left, z up. Light comes from the upper left.
//  FOLK      drawPerson(feet, height, Folk[i], walk, back, left), drawHen, drawCow, drawSheep, drawDog, drawDuck: feet at the given place.
//  KEYS      val keys = remember { WorldKeys() };  Modifier.worldKeys(keys) { dx, dy -> /* once for each press */ }     keys.x, keys.y: held now
//  LATER     rememberKeepsake(store, "id", default)                  something that outlives levels: coins, chosen animal, a town

// ==================== COLOUR ====================

/** Shade leans to plum and light to warm cream, like real daylight. */
internal fun Color.dim(k: Float) = lerp(this, Color(0xFF2A1650).copy(alpha = alpha), k)
internal fun Color.warm(k: Float) = lerp(this, Color(0xFFFFF6D0).copy(alpha = alpha), k)
internal fun wave(t: Float) = sin(t * 2 * PI.toFloat())
/** 0..1, slow at both ends. */
internal fun soft(t: Float, a: Float = 0f, b: Float = 1f) = ((t - a) / (b - a)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

// ==================== TIME ====================

/** Drawn pages of an open guide leave their mark here, so a game behind it can wait. */
private object WorldGuideWatch { var seen = 0 }

internal fun pausing(pages: List<GuidePage>): List<GuidePage> = pages.map { p -> GuidePage(p.title, p.text, p.loop) { t, ink -> WorldGuideWatch.seen++; p.draw(this, t, ink) } }

@Stable
internal class WorldClock {
    /** Goes up with every picture. Read it inside a draw block. */
    var frame by mutableStateOf(0L); internal set
    /** Seconds of play, for anything that sways or bobs. */
    var time = 0f; internal set
    /** Waiting for the player: shows the pause card. */
    var paused by mutableStateOf(false)
}

@Composable
internal fun rememberWorldClock(key: Any?): WorldClock = remember(key) { WorldClock() }

/** Calls [step] in even steps of 1/60 second however fast the screen is. [calm] worlds go straight on after a pause instead of showing a card. */
@Composable
internal fun WorldLoop(clock: WorldClock, running: Boolean, calm: Boolean = false, step: (Float) -> Unit) {
    val go by rememberUpdatedState(step); val run by rememberUpdatedState(running)
    LaunchedEffect(clock) {
        val dt = 1f / 60f; var last = withFrameNanos { it }; var owed = 0f; var guide = WorldGuideWatch.seen; var quiet = 9
        while (true) withFrameNanos { now ->
            val gap = (now - last) / 1e9f; last = now
            if (WorldGuideWatch.seen != guide) { guide = WorldGuideWatch.seen; quiet = 0 } else quiet++
            val reading = quiet < 4
            if (!calm && run && clock.time > .3f && (reading || gap > .9f)) clock.paused = true
            if (run && !clock.paused && !reading) {
                owed = (owed + gap.coerceAtMost(.07f)).coerceAtMost(.07f)
                while (owed >= dt * .98f) { owed = (owed - dt).coerceAtLeast(0f); clock.time += dt; go(dt) }
            }
            clock.frame++
        }
    }
}

/** Put it last in the world's box. One tap anywhere goes on. */
@Composable
internal fun BoxScope.WorldPauseCard(clock: WorldClock, words: String = "Paused", more: String = "Tap to go on") {
    if (!clock.paused) return
    Surface(onClick = { clock.paused = false }, modifier = Modifier.matchParentSize().semantics { contentDescription = "$words. $more" }, color = Color(0xFF1C0F26).copy(alpha = .38f)) {
        Box(contentAlignment = Alignment.Center) {
            Surface(shape = RoundedCornerShape(30.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 12.dp) {
                Column(Modifier.padding(horizontal = 34.dp, vertical = 22.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(shape = CircleShape, color = Look.Plum) { Icon(Icons.Rounded.PlayArrow, null, Modifier.padding(12.dp).size(38.dp), tint = Color.White) }
                    Text(words, fontSize = 22.sp, lineHeight = 26.sp, fontWeight = FontWeight.Black)
                    Text(more, fontSize = 14.sp, color = Look.InkSoft, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

/** A small round pause button for a corner of the world. */
@Composable
internal fun WorldPauseButton(clock: WorldClock, modifier: Modifier = Modifier) = LookIcon(Icons.Rounded.Pause, "Pause", modifier) { clock.paused = true }

// ==================== KEYS ====================

/** Arrow keys and W A S D for players at a computer. [x] and [y] are -1, 0 or 1 while held. */
@Stable
internal class WorldKeys { private val down = HashSet<Int>(); var x = 0; private set; var y = 0; private set
    internal fun set(way: Int, on: Boolean): Boolean { val fresh = if (on) down.add(way) else { down.remove(way); false }; x = (if (1 in down) 1 else 0) - (if (0 in down) 1 else 0); y = (if (3 in down) 1 else 0) - (if (2 in down) 1 else 0); return fresh }
}

/** [onPress] gets one call for each press: left -1 0, right 1 0, up 0 -1, down 0 1, and 0 0 for space or enter. */
@Composable
internal fun Modifier.worldKeys(keys: WorldKeys, onPress: (Int, Int) -> Unit = { _, _ -> }): Modifier {
    val focus = remember { FocusRequester() }; val act by rememberUpdatedState(onPress); LaunchedEffect(keys) { runCatching { focus.requestFocus() } }
    return focusRequester(focus).onKeyEvent { e ->
        val way = when (e.key) { Key.DirectionLeft, Key.A -> 0; Key.DirectionRight, Key.D -> 1; Key.DirectionUp, Key.W -> 2; Key.DirectionDown, Key.S -> 3; Key.Spacebar, Key.Enter -> 4; else -> return@onKeyEvent false }
        if (keys.set(way, e.type == KeyEventType.KeyDown)) when (way) { 0 -> act(-1, 0); 1 -> act(1, 0); 2 -> act(0, -1); 3 -> act(0, 1); else -> act(0, 0) }
        true
    }.focusable()
}

// ==================== LAYOUT ====================

/** Like GameTable, but the world fills everything that is left over. */
@Composable
internal fun WorldTable(
    top: @Composable (modifier: Modifier, wide: Boolean) -> Unit,
    tools: @Composable (modifier: Modifier, wide: Boolean) -> Unit,
    side: Dp = 270.dp, most: Dp = 700.dp,
    world: @Composable BoxScope.(wide: Boolean) -> Unit
) = BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
    val wide = maxWidth > 600.dp && maxWidth > maxHeight * 1.05f
    val frame = Modifier.clip(RoundedCornerShape(28.dp)).drawWithContent { drawContent(); drawRoundRect(Color.White.copy(alpha = .55f), style = Stroke(2.dp.toPx()), cornerRadius = CornerRadius(27.dp.toPx())) }
    if (wide) Row(Modifier.fillMaxSize().widthIn(max = 1300.dp).padding(horizontal = 20.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.width(minOf(side, this@BoxWithConstraints.maxWidth * .36f)), verticalArrangement = Arrangement.spacedBy(12.dp)) { top(Modifier.fillMaxWidth(), true); tools(Modifier.fillMaxWidth(), true) }
        Box(Modifier.weight(1f).fillMaxHeight().then(frame), contentAlignment = Alignment.Center) { world(true) }
    } else Column(Modifier.widthIn(max = most).fillMaxSize().padding(horizontal = 10.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
        top(Modifier.fillMaxWidth(), false)
        Box(Modifier.fillMaxWidth().weight(1f).then(frame), contentAlignment = Alignment.Center) { world(false) }
        tools(Modifier.fillMaxWidth(), false)
    }
}

/** A short line of help lying on the world. It never gets in the way of a finger. */
@Composable
internal fun WorldHint(words: String, modifier: Modifier = Modifier) = Box(modifier.shadow(6.dp, CircleShape).background(Look.Cream, CircleShape).padding(horizontal = 18.dp, vertical = 10.dp)) { Text(words, color = Look.Ink, fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.Bold) }

// ==================== KEEPSAKES ====================

/** One saved thing that stays when a level ends. [put] writes it at once. */
@Stable
internal class Keepsake(private val store: TopGamesStore, private val slot: String, private val session: Long) {
    fun read(): String? = store.loadGameJson(slot)
    fun put(json: String) = store.saveGameJson(slot, session, json)
}

@Composable
internal fun rememberKeepsake(store: TopGamesStore, id: String, session: Long) = remember(id, session) { Keepsake(store, "${id}__kept", session) }

// ==================== SPRITES ====================

/** Pictures drawn once and stamped many times. Give the same key only to the same picture at the same size. */
@Stable
internal class SpriteBook {
    private val pages = LinkedHashMap<Any, ImageBitmap>(); private var dots = 0L
    private val brush = CanvasDrawScope()

    fun get(d: Density, key: Any, w: Float, h: Float, paint: DrawScope.() -> Unit): ImageBitmap {
        pages[key]?.let { return it }
        val wide = ceil(w).toInt().coerceIn(1, 2048); val tall = ceil(h).toInt().coerceIn(1, 2048)
        if (dots > 14_000_000L) { pages.clear(); dots = 0 }
        val image = ImageBitmap(wide, tall)
        brush.draw(d, LayoutDirection.Ltr, Canvas(image), Size(wide.toFloat(), tall.toFloat()), paint)
        pages[key] = image; dots += wide.toLong() * tall
        return image
    }

    /** Stamps it with its top left corner at [at]. [times] makes it larger or smaller than it was painted. */
    fun draw(d: DrawScope, key: Any, at: Offset, w: Float, h: Float, times: Float = 1f, alpha: Float = 1f, tint: ColorFilter? = null, paint: DrawScope.() -> Unit) {
        val image = get(d, key, w, h, paint)
        if (times == 1f) d.drawImage(image, at, alpha, colorFilter = tint)
        else d.withTransform({ translate(at.x, at.y); scale(times, times, Offset.Zero) }) { drawImage(image, Offset.Zero, alpha, colorFilter = tint) }
    }
    fun clear() { pages.clear(); dots = 0 }
}

@Composable
internal fun rememberSpriteBook(vararg keys: Any?): SpriteBook = remember(*keys) { SpriteBook() }

// ==================== SHAPES ====================

private val scratch = Path()

/** A four-sided patch. The hair-thin rim closes the gap to its neighbour. */
internal fun DrawScope.patch(a: Offset, b: Offset, c: Offset, d: Offset, brush: Brush, seam: Float = .7f) {
    scratch.rewind(); scratch.moveTo(a.x, a.y); scratch.lineTo(b.x, b.y); scratch.lineTo(c.x, c.y); scratch.lineTo(d.x, d.y); scratch.close()
    drawPath(scratch, brush); if (seam > 0f) drawPath(scratch, brush, style = Stroke(seam, join = StrokeJoin.Round))
}
internal fun DrawScope.patch(a: Offset, b: Offset, c: Offset, d: Offset, color: Color, seam: Float = .7f) {
    scratch.rewind(); scratch.moveTo(a.x, a.y); scratch.lineTo(b.x, b.y); scratch.lineTo(c.x, c.y); scratch.lineTo(d.x, d.y); scratch.close()
    drawPath(scratch, color); if (seam > 0f && color.alpha > .99f) drawPath(scratch, color, style = Stroke(seam, join = StrokeJoin.Round))
}
private val None = Offset(Float.MAX_VALUE, Float.MAX_VALUE)
private fun corners(a: Offset, b: Offset, c: Offset, d: Offset, e: Offset, f: Offset): Path {
    scratch.rewind(); scratch.moveTo(a.x, a.y); scratch.lineTo(b.x, b.y); scratch.lineTo(c.x, c.y)
    if (d != None) scratch.lineTo(d.x, d.y); if (e != None) scratch.lineTo(e.x, e.y); if (f != None) scratch.lineTo(f.x, f.y)
    scratch.close(); return scratch
}
/** A flat shape with three to six corners. */
internal fun DrawScope.poly(color: Color, a: Offset, b: Offset, c: Offset, d: Offset = None, e: Offset = None, f: Offset = None) = drawPath(corners(a, b, c, d, e, f), color)
internal fun DrawScope.poly(brush: Brush, a: Offset, b: Offset, c: Offset, d: Offset = None, e: Offset = None, f: Offset = None) = drawPath(corners(a, b, c, d, e, f), brush)

/** A soft round ball lit from the upper left. */
internal fun DrawScope.ball(c: Offset, r: Float, color: Color, alpha: Float = 1f) =
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(color.warm(.42f), color, color.dim(.26f)), c - Offset(r * .35f, r * .42f), r * 1.5f), r, c, alpha)
internal fun DrawScope.egg(c: Offset, rx: Float, ry: Float, color: Color, alpha: Float = 1f) =
    drawOval(com.topgames.ui.SafeBrush.radialGradient(listOf(color.warm(.42f), color, color.dim(.26f)), c - Offset(rx * .35f, ry * .42f), maxOf(rx, ry) * 1.5f), c - Offset(rx, ry), Size(rx * 2, ry * 2), alpha)
internal fun DrawScope.shade(c: Offset, rx: Float, ry: Float = rx * .42f, alpha: Float = .24f) = drawOval(Color(0xFF1E0F3C), c - Offset(rx, ry), Size(rx * 2, ry * 2), alpha)
/** A rounded stick: arms, legs, posts. */
internal fun DrawScope.stick(a: Offset, b: Offset, w: Float, color: Color) = drawLine(color, a, b, w, StrokeCap.Round)

internal fun DrawScope.drawCoin(c: Offset, r: Float, turn: Float = 1f) {
    val k = abs(turn).coerceAtLeast(.12f)
    drawOval(Color(0xFFB4700E), c - Offset(r * k, r), Size(r * 2 * k, r * 2)); val q = r * .93f
    drawOval(Brush.linearGradient(listOf(Color(0xFFFFF1A6), Color(0xFFFFC72E), Color(0xFFF09A12)), c - Offset(r, r), c + Offset(r, r)), c - Offset(q * k, q), Size(q * 2 * k, q * 2))
    drawOval(Color(0xFFCB8413), c - Offset(r * .64f * k, r * .64f), Size(r * 1.28f * k, r * 1.28f), style = Stroke(r * .11f))
    if (k > .3f) withTransform({ scale(k, 1f, c) }) { star(c, r * .42f, Color(0xFFCB8413)); star(c - Offset(r * .03f, r * .05f), r * .40f, Color(0xFFFFF0A8)) }
}
internal fun DrawScope.star(c: Offset, r: Float, color: Color, inner: Float = .50f) {
    scratch.rewind(); for (i in 0 until 10) { val a = (-90f + i * 36f) * PI.toFloat() / 180f; val d = if (i % 2 == 0) r else r * inner; val x = c.x + cos(a) * d; val y = c.y + sin(a) * d; if (i == 0) scratch.moveTo(x, y) else scratch.lineTo(x, y) }
    scratch.close(); drawPath(scratch, color)
}

/** Words inside a drawing. [s] is their height in pixels, so the player's text size cannot break the picture. */
internal fun DrawScope.worldText(ink: TextMeasurer, text: String, c: Offset, s: Float, color: Color = Color.White, rim: Color? = Color(0xFF3A1B4A), alpha: Float = 1f) {
    val size = (s / density / fontScale).sp
    if (rim != null) { val m = ink.measure(text, TextStyle(rim, fontSize = size, fontWeight = FontWeight.Black, drawStyle = Stroke(s * .24f, join = StrokeJoin.Round))); drawText(m, topLeft = c - Offset(m.size.width / 2f, m.size.height / 2f), alpha = alpha) }
    val m = ink.measure(text, TextStyle(color, fontSize = size, fontWeight = FontWeight.Black)); drawText(m, topLeft = c - Offset(m.size.width / 2f, m.size.height / 2f), alpha = alpha)
}

/** A white bubble with a tail, to hold a little picture over something in the world. */
internal fun DrawScope.bubble(c: Offset, r: Float, fill: Color = Color.White) {
    poly(Color(0xFF3A1B4A).copy(alpha = .22f), c + Offset(-r * .34f, r * .80f), c + Offset(r * .34f, r * .80f), c + Offset(0f, r * 1.50f)); drawCircle(Color(0xFF3A1B4A), r * 1.06f, c + Offset(0f, r * .08f), .22f)
    poly(fill, c + Offset(-r * .32f, r * .80f), c + Offset(r * .32f, r * .80f), c + Offset(0f, r * 1.38f)); drawCircle(fill, r, c)
}

internal fun DrawScope.puffyCloud(c: Offset, r: Float, alpha: Float = .9f) { for ((x, y, k) in listOf(Triple(-1.1f, .18f, .62f), Triple(1.1f, .16f, .66f), Triple(-.35f, -.12f, .86f), Triple(.45f, .0f, .74f))) drawCircle(Color.White, r * k, c + Offset(x * r, y * r), alpha) }

// ==================== ISOMETRIC ====================

/** Looks at the ground from the front corner. [u] is half a tile's width on screen. */
internal class Iso(val u: Float, val o: Offset = Offset.Zero) {
    fun p(x: Float, y: Float, z: Float = 0f) = Offset(o.x + (x - y) * u, o.y + (x + y) * u * .5f - z * u * RISE)
    /** The ground place under a point on screen. */
    fun ground(at: Offset): Offset { val a = (at.x - o.x) / u; val b = (at.y - o.y) / u * 2f; return Offset((a + b) / 2f, (b - a) / 2f) }
    /** The wall that faces down to the left, from x to x + long, standing on y. Measured along and up. */
    fun left(x: Float, y: Float, z: Float = 0f) = IsoWall(p(x, y, z), Offset(u, u * .5f), Offset(0f, -u * RISE))
    /** The wall that faces down to the right, standing on x; its start is the corner nearest to us, [y] is that corner. */
    fun right(x: Float, y: Float, z: Float = 0f) = IsoWall(p(x, y, z), Offset(u, -u * .5f), Offset(0f, -u * RISE))
    companion object { const val RISE = 1.16f }
}
internal class IsoWall(val o: Offset, val along: Offset, val up: Offset) { fun at(s: Float, t: Float) = o + along * s + up * t }

/** Draws flat pictures onto a wall: across to the right, down as usual; (0, 0) is the foot of the wall's start, so up is negative. */
internal inline fun DrawScope.onWall(w: IsoWall, crossinline paint: DrawScope.() -> Unit) {
    val m = Matrix(); m.values[0] = w.along.x; m.values[1] = w.along.y; m.values[4] = -w.up.x; m.values[5] = -w.up.y; m.values[12] = w.o.x; m.values[13] = w.o.y
    withTransform({ transform(m) }) { paint() }
}

/** A box with its three sides in view. Its near edges catch a little light. */
internal fun DrawScope.isoBox(i: Iso, x: Float, y: Float, z: Float, w: Float, d: Float, h: Float, color: Color, top: Color = color.warm(.26f), right: Color = color.dim(.24f), edge: Boolean = true) {
    val a = i.p(x, y + d, z); val b = i.p(x + w, y + d, z); val c = i.p(x + w, y, z); val at = i.p(x, y + d, z + h); val bt = i.p(x + w, y + d, z + h); val ct = i.p(x + w, y, z + h); val dt = i.p(x, y, z + h)
    patch(a, b, bt, at, Brush.verticalGradient(listOf(color.warm(.08f), color.dim(.10f)), at.y, b.y)); patch(b, c, ct, bt, Brush.verticalGradient(listOf(right, right.dim(.14f)), ct.y, b.y))
    patch(at, bt, ct, dt, Brush.linearGradient(listOf(top.warm(.12f), top), dt, bt))
    if (edge) { val s = i.u * .035f; drawLine(Color.White, at, bt, s, alpha = .38f); drawLine(Color.White, bt, ct, s, alpha = .26f) }
}

/** A roof with two slopes over the box x..x+w, y..y+d at height z. [alongX]: the ridge runs along x. */
internal fun DrawScope.isoGable(i: Iso, x: Float, y: Float, z: Float, w: Float, d: Float, rise: Float, roof: Color, wall: Color, alongX: Boolean = true, over: Float = .14f, rows: Int = 5) {
    val lit = roof.warm(.14f); val dark = roof.dim(.26f); val s = i.u * .05f; val drop = over * rise / (if (alongX) d else w) * 2
    if (alongX) {
        val m = y + d / 2; val e0 = i.p(x - over, y + d + over, z - drop); val e1 = i.p(x + w + over, y + d + over, z - drop); val r0 = i.p(x - over, m, z + rise); val r1 = i.p(x + w + over, m, z + rise)
        val b0 = i.p(x - over, y - over, z - drop); val b1 = i.p(x + w + over, y - over, z - drop)
        patch(b0, b1, r1, r0, dark); poly(wall.dim(.24f), i.p(x + w, y + d, z), i.p(x + w, y, z), i.p(x + w, m, z + rise * .97f))
        poly(Color(0xFF2A1650).copy(alpha = .22f), i.p(x + w, y + d, z), i.p(x + w, m, z + rise * .97f), i.p(x + w, y, z), i.p(x + w, y + d * .12f, z), i.p(x + w, m, z + rise * .78f), i.p(x + w, y + d * .88f, z))
        patch(e0, e1, r1, r0, Brush.linearGradient(listOf(lit.warm(.16f), lit, roof.dim(.10f)), r0, e1)); for (k in 1 until rows) { val t = k / rows.toFloat(); drawLine(roof.dim(.34f), r0 + (e0 - r0) * t, r1 + (e1 - r1) * t, s * .55f, alpha = .55f) }
        drawLine(roof.dim(.42f), e0, e1, s * 1.4f, StrokeCap.Round); drawLine(roof.warm(.25f), e1, r1, s * 1.6f, StrokeCap.Round); drawLine(roof.dim(.2f), r1, b1, s * 1.6f, StrokeCap.Round); drawLine(roof.warm(.5f), r0, r1, s * 1.5f, StrokeCap.Round)
    } else {
        val m = x + w / 2; val e0 = i.p(x + w + over, y + d + over, z - drop); val e1 = i.p(x + w + over, y - over, z - drop); val r0 = i.p(m, y + d + over, z + rise); val r1 = i.p(m, y - over, z + rise)
        val b0 = i.p(x - over, y + d + over, z - drop); val b1 = i.p(x - over, y - over, z - drop)
        patch(b0, b1, r1, r0, lit); poly(wall.warm(.05f), i.p(x, y + d, z), i.p(x + w, y + d, z), i.p(m, y + d, z + rise * .97f))
        poly(Color(0xFF2A1650).copy(alpha = .16f), i.p(x, y + d, z), i.p(m, y + d, z + rise * .97f), i.p(x + w, y + d, z), i.p(x + w * .88f, y + d, z), i.p(m, y + d, z + rise * .78f), i.p(x + w * .12f, y + d, z))
        patch(e0, e1, r1, r0, Brush.linearGradient(listOf(roof.dim(.10f), dark), r0, e1)); for (k in 1 until rows) { val t = k / rows.toFloat(); drawLine(roof.dim(.50f), r0 + (e0 - r0) * t, r1 + (e1 - r1) * t, s * .55f, alpha = .5f) }
        drawLine(roof.dim(.5f), e0, e1, s * 1.4f, StrokeCap.Round); drawLine(roof.warm(.35f), b0, r0, s * 1.6f, StrokeCap.Round); drawLine(roof.warm(.10f), r0, e0, s * 1.6f, StrokeCap.Round); drawLine(roof.warm(.5f), r0, r1, s * 1.5f, StrokeCap.Round)
    }
}

/** A pyramid roof. */
internal fun DrawScope.isoHip(i: Iso, x: Float, y: Float, z: Float, w: Float, d: Float, rise: Float, roof: Color, over: Float = .12f) {
    val t = i.p(x + w / 2, y + d / 2, z + rise); val a = i.p(x - over, y + d + over, z); val b = i.p(x + w + over, y + d + over, z); val c = i.p(x + w + over, y - over, z); val e = i.p(x - over, y - over, z)
    poly(roof.warm(.2f), a, e, t); poly(roof.dim(.2f), e, c, t)
    poly(Brush.linearGradient(listOf(roof.warm(.30f), roof.warm(.04f)), t, b), a, b, t); poly(Brush.linearGradient(listOf(roof.dim(.14f), roof.dim(.32f)), t, c), b, c, t)
    val s = i.u * .06f; drawLine(roof.dim(.45f), a, b, s, StrokeCap.Round); drawLine(roof.dim(.5f), b, c, s, StrokeCap.Round); drawLine(roof.warm(.5f), b, t, s * .9f, StrokeCap.Round)
}

/** A window with a sill and cross bars; [lit] fills it with warm lamp light. Measured in tiles on the wall. */
internal fun DrawScope.isoWindow(w: IsoWall, s: Float, t: Float, wide: Float, tall: Float, lit: Boolean, frame: Color = Color.White, bars: Boolean = true) = onWall(w) {
    drawRect(frame, Offset(s - .035f, -t - tall - .035f), Size(wide + .07f, tall + .07f))
    drawRect(Brush.linearGradient(if (lit) listOf(Color(0xFFFFF3B4), Color(0xFFFFC85A)) else listOf(Color(0xFFBDEBFF), Color(0xFF5FA9DC)), Offset(s, -t - tall), Offset(s + wide, -t)), Offset(s, -t - tall), Size(wide, tall))
    if (!lit) drawRect(Color.White.copy(alpha = .35f), Offset(s + wide * .10f, -t - tall * .94f), Size(wide * .20f, tall * .88f))
    if (bars) { drawRect(frame, Offset(s + wide / 2 - .014f, -t - tall), Size(.028f, tall)); drawRect(frame, Offset(s, -t - tall * .55f), Size(wide, .028f)) }
    drawRect(frame.dim(.16f), Offset(s - .06f, -t), Size(wide + .12f, .05f))
}
internal fun DrawScope.isoDoor(w: IsoWall, s: Float, wide: Float, tall: Float, color: Color, frame: Color = Color.White) = onWall(w) {
    drawRect(frame, Offset(s - .04f, -tall - .04f), Size(wide + .08f, tall + .04f)); drawRect(Brush.verticalGradient(listOf(color.warm(.15f), color.dim(.12f)), -tall, 0f), Offset(s, -tall), Size(wide, tall))
    drawRect(color.dim(.25f), Offset(s + wide * .16f, -tall * .88f), Size(wide * .68f, tall * .32f), style = Stroke(.02f)); drawRect(color.dim(.25f), Offset(s + wide * .16f, -tall * .44f), Size(wide * .68f, tall * .32f), style = Stroke(.02f)); drawCircle(Color(0xFFFFD66B), .03f, Offset(s + wide * .84f, -tall * .46f))
}
/** A striped awning over a shop window. */
internal fun DrawScope.isoAwning(w: IsoWall, s: Float, t: Float, wide: Float, out: Offset, a: Color, b: Color = Color.White) {
    val n = (wide / .16f).toInt().coerceAtLeast(3); val drop = w.up * -.16f
    for (k in 0 until n) { val x0 = s + wide * k / n; val x1 = s + wide * (k + 1) / n; val c = if (k % 2 == 0) a else b; val e0 = w.at(x0, t) + out + drop; val e1 = w.at(x1, t) + out + drop
        patch(w.at(x0, t), w.at(x1, t), e1, e0, Brush.linearGradient(listOf(c.warm(.1f), c.dim(.12f)), w.at(x0, t), e0)); drawCircle(c.dim(.10f), (e1 - e0).getDistance() * .46f, (e0 + e1) / 2f) }
}

/** Contact shadow on the ground beside a building, falling to the right. */
internal fun DrawScope.isoShade(i: Iso, x: Float, y: Float, w: Float, d: Float, h: Float, alpha: Float = .20f) {
    val l = h * .55f; poly(Color(0xFF1E0F3C).copy(alpha = alpha), i.p(x, y + d), i.p(x + w, y + d), i.p(x + w + l, y + d - l * .25f), i.p(x + w + l, y - l * .25f), i.p(x + w, y))
}

/** Leaves in soft layers on a short trunk. [kind] 0 round, 1 pine, 2 apple, 3 blossom, 4 autumn. Feet at [at]; [s] is about its height. */
internal fun DrawScope.drawTree(at: Offset, s: Float, kind: Int = 0) {
    shade(at + Offset(s * .10f, 0f), s * .34f, s * .13f); val trunk = Color(0xFF9A6239)
    drawRoundRect(Brush.horizontalGradient(listOf(trunk.warm(.2f), trunk.dim(.3f)), at.x - s * .06f, at.x + s * .06f), at - Offset(s * .055f, s * .34f), Size(s * .11f, s * .36f), CornerRadius(s * .04f))
    if (kind == 1) { val g = Color(0xFF2F8F62)
        for (k in 0..2) { val y = at.y - s * (.20f + k * .23f); val r = s * (.31f - k * .065f); val tip = Offset(at.x, y - s * .42f); val lo = Offset(at.x, y + s * .06f)
            poly(Brush.horizontalGradient(listOf(g.warm(.28f), g, g.dim(.34f)), at.x - r, at.x + r), Offset(at.x - r, y), Offset(at.x - r * .5f, y + s * .035f), lo, Offset(at.x + r * .5f, y + s * .035f), Offset(at.x + r, y), tip) }
        return
    }
    val g = when (kind) { 3 -> Color(0xFFF7A3C0); 4 -> Color(0xFFE98A3C); 2 -> Color(0xFF55AE4E); else -> Color(0xFF4FA858) }; val c = at - Offset(0f, s * .62f)
    for ((x, y, r) in listOf(Triple(.17f, .10f, .20f), Triple(-.18f, .10f, .20f), Triple(0f, .13f, .22f))) drawCircle(g.dim(.24f), s * r, c + Offset(x, y) * s)
    for ((x, y, r) in listOf(Triple(-.14f, -.02f, .21f), Triple(.15f, -.03f, .20f), Triple(0f, -.14f, .23f))) drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(g.warm(.38f), g, g.dim(.12f)), c + Offset(x - .08f, y - .12f) * s, s * r * 1.6f), s * r, c + Offset(x, y) * s)
    drawCircle(Color.White, s * .05f, c + Offset(-.10f, -.23f) * s, .22f); drawCircle(Color.White, s * .03f, c + Offset(-.20f, -.10f) * s, .20f)
    if (kind == 2) for ((x, y) in listOf(-.18f to .02f, .05f to -.10f, .19f to .05f, -.04f to .14f, .10f to -.22f)) { val a = c + Offset(x, y) * s; ball(a, s * .042f, Color(0xFFE23B3B)) }
    if (kind == 3) for ((x, y) in listOf(-.18f to -.08f, .05f to -.22f, .19f to .02f, -.04f to .06f, .12f to -.14f, -.25f to .08f)) drawCircle(Color.White, s * .022f, c + Offset(x, y) * s, .85f)
}
internal fun DrawScope.drawBush(at: Offset, s: Float, color: Color = Color(0xFF4FA858), berries: Color? = null) {
    shade(at + Offset(s * .08f, 0f), s * .46f, s * .15f); for ((x, y, r) in listOf(Triple(-.24f, -.16f, .24f), Triple(.24f, -.15f, .24f), Triple(0f, -.26f, .30f))) ball(at + Offset(x, y) * s, s * r, color)
    if (berries != null) for ((x, y) in listOf(-.26f to -.20f, .02f to -.36f, .24f to -.18f, .06f to -.12f, -.10f to -.26f)) drawCircle(berries, s * .05f, at + Offset(x, y) * s)
}
internal fun DrawScope.drawRock(at: Offset, s: Float, color: Color = Color(0xFFA9A6B8)) {
    shade(at + Offset(s * .08f, 0f), s * .46f, s * .16f)
    poly(color.dim(.22f), at + Offset(-.44f, 0f) * s, at + Offset(-.30f, -.36f) * s, at + Offset(.04f, -.50f) * s, at + Offset(.38f, -.28f) * s, at + Offset(.46f, .02f) * s, at + Offset(0f, .12f) * s)
    poly(color.warm(.16f), at + Offset(-.44f, 0f) * s, at + Offset(-.30f, -.36f) * s, at + Offset(.04f, -.50f) * s, at + Offset(.02f, -.14f) * s, at + Offset(-.06f, .10f) * s); poly(color, at + Offset(.04f, -.50f) * s, at + Offset(.38f, -.28f) * s, at + Offset(.02f, -.14f) * s)
}

// ==================== FOLK ====================

/** How one person looks. [hairdo] 0 short, 1 long, 2 bun, 3 curls, 4 bald with beard. [hat] 0 none, 1 straw hat, 2 cap, 3 cook's hat, 4 bellhop cap. */
internal class Person(val skin: Color, val hair: Color, val top: Color, val legs: Color, val hairdo: Int, val hat: Int = 0, val hatColor: Color = Color(0xFFF2CF73))

internal val Folk = listOf(
    Person(Color(0xFFFFD9B8), Color(0xFF6B3A22), Color(0xFFE8504F), Color(0xFF3E5FA8), 0), Person(Color(0xFFB9784C), Color(0xFF2A1A1C), Color(0xFFFFC43D), Color(0xFF6A4A8F), 3),
    Person(Color(0xFFFFE2CC), Color(0xFFF0B648), Color(0xFF3FA9DE), Color(0xFF45506E), 1), Person(Color(0xFF8A5232), Color(0xFF1F1418), Color(0xFF4DB974), Color(0xFFF2E3CC), 2),
    Person(Color(0xFFF3C39A), Color(0xFF221A22), Color(0xFFF58CB2), Color(0xFF5B4B8A), 1), Person(Color(0xFFFFD3AE), Color(0xFFC9C3CB), Color(0xFF7D6BD6), Color(0xFF4A4458), 4),
    Person(Color(0xFFE3A878), Color(0xFF4A2A1E), Color(0xFFFFF1DC), Color(0xFFB2543E), 2), Person(Color(0xFFFFDDC2), Color(0xFFD9622B), Color(0xFF2FA59A), Color(0xFF39406B), 3),
    Person(Color(0xFF6E3F28), Color(0xFF17101A), Color(0xFFF0803C), Color(0xFF2F4B78), 0), Person(Color(0xFFFFE0C4), Color(0xFF7A4A34), Color(0xFFB65CC9), Color(0xFFE9D9C5), 1)
)

/**
 * Round and friendly, two and a half heads tall. [walk] counts steps, standing still when [moving] is false. [back]: seen from behind. [left]: looks left.
 * [hands] 0 swinging, 1 held up front (carrying), 2 waving, 3 both up (hooray).
 */
internal fun DrawScope.drawPerson(feet: Offset, h: Float, p: Person, walk: Float = 0f, moving: Boolean = false, back: Boolean = false, left: Boolean = false, hands: Int = 0, blink: Boolean = false, floor: Boolean = true) {
    if (floor) shade(feet + Offset(h * .04f, 0f), h * .21f, h * .075f)
    withTransform({ if (left) scale(-1f, 1f, feet) }) {
        val swing = if (moving) wave(walk) else 0f; val bob = if (moving) abs(wave(walk * 1f)) * h * .035f else 0f; val hip = feet - Offset(0f, h * .24f + bob); val neck = feet - Offset(0f, h * .53f + bob); val head = feet - Offset(0f, h * .73f + bob)
        val near = feet + Offset(swing * h * .11f, -maxOf(0f, swing) * h * .05f); val far = feet + Offset(-swing * h * .11f, -maxOf(0f, -swing) * h * .05f)
        fun arm(side: Int, front: Boolean) {
            val sh = neck + Offset(side * h * .125f, h * .055f); val sw = if (front) -swing else swing
            val hand = when (hands) { 1 -> neck + Offset(h * .15f + side * h * .04f, h * .13f); 2 -> if (side > 0) sh + Offset(h * .11f, -h * (.16f + .03f * wave(walk * 3f))) else sh + Offset(side * h * .03f, h * .19f); 3 -> sh + Offset(side * h * .07f, -h * .19f); else -> sh + Offset(side * h * .03f + sw * h * .09f, h * .18f) }
            stick(sh, hand, h * .085f, if (front) p.top.dim(.05f) else p.top.dim(.24f)); drawCircle(if (front) p.skin else p.skin.dim(.12f), h * .047f, hand)
        }
        stick(hip - Offset(h * .055f, 0f), far - Offset(h * .05f, h * .03f), h * .105f, p.legs.dim(.26f)); drawOval(Color(0xFF4B3440), far + Offset(-h * .115f, -h * .05f), Size(h * .15f, h * .075f))
        stick(hip + Offset(h * .055f, 0f), near + Offset(h * .05f, -h * .03f), h * .105f, p.legs); drawOval(Color(0xFF5C4150), near + Offset(-h * .01f, -h * .05f), Size(h * .155f, h * .078f))
        arm(if (back) 1 else -1, false)
        if (p.hairdo == 1 && !back) drawRoundRect(p.hair.dim(.22f), head + Offset(-h * .205f, -h * .06f), Size(h * .41f, h * .33f), CornerRadius(h * .12f))
        drawRoundRect(Brush.linearGradient(listOf(p.top.warm(.26f), p.top, p.top.dim(.22f)), neck - Offset(h * .15f, 0f), hip + Offset(h * .15f, 0f)), neck - Offset(h * .15f, h * .015f), Size(h * .30f, h * .345f), CornerRadius(h * .115f))
        val r = h * .205f; ball(head, r, p.skin)
        if (back) { ball(head - Offset(0f, h * .012f), r * 1.04f, p.hair); if (p.hairdo == 1) drawRoundRect(Brush.verticalGradient(listOf(p.hair, p.hair.dim(.2f)), head.y, head.y + h * .26f), head + Offset(-h * .18f, -h * .02f), Size(h * .36f, h * .27f), CornerRadius(h * .11f)); if (p.hairdo == 2) ball(head - Offset(0f, r * 1.12f), h * .085f, p.hair); if (p.hairdo == 4) ball(head - Offset(0f, h * .02f), r, p.skin) }
        else {
            val ear = head + Offset(-r * .86f, r * .12f); if (p.hairdo != 1) drawCircle(p.skin.dim(.10f), r * .20f, ear)
            if (p.hairdo == 4) { scratch.rewind(); scratch.moveTo(head.x - r * .95f, head.y + r * .15f); scratch.cubicTo(head.x - r * .8f, head.y + r * 1.35f, head.x + r * 1.0f, head.y + r * 1.35f, head.x + r * 1.0f, head.y + r * .15f); scratch.cubicTo(head.x + r * .7f, head.y + r * .55f, head.x - r * .5f, head.y + r * .55f, head.x - r * .95f, head.y + r * .15f); drawPath(scratch, p.hair) }
            else {
                scratch.rewind(); scratch.moveTo(head.x - r * 1.06f, head.y + r * .18f); scratch.cubicTo(head.x - r * 1.25f, head.y - r * 1.25f, head.x + r * 1.05f, head.y - r * 1.45f, head.x + r * 1.04f, head.y - r * .12f); scratch.cubicTo(head.x + r * .6f, head.y - r * .25f, head.x + r * .30f, head.y - r * .70f, head.x + r * .05f, head.y - r * .62f); scratch.cubicTo(head.x - r * .35f, head.y - r * .30f, head.x - r * .75f, head.y - r * .35f, head.x - r * 1.06f, head.y + r * .18f); scratch.close()
                drawPath(scratch, Brush.linearGradient(listOf(p.hair.warm(.25f), p.hair), head - Offset(r, r), head + Offset(r, 0f)))
                if (p.hairdo == 2) ball(head - Offset(r * .25f, r * 1.16f), h * .085f, p.hair); if (p.hairdo == 3) for ((x, y) in listOf(-.95f to -.2f, -.75f to -.72f, -.2f to -.98f, .42f to -.88f, .86f to -.45f)) ball(head + Offset(x, y) * r, r * .34f, p.hair)
            }
            for (k in intArrayOf(-1, 1)) { val e = head + Offset(r * (.20f + k * .36f), r * .14f); if (blink) drawLine(Color(0xFF3B2230), e - Offset(r * .12f, 0f), e + Offset(r * .12f, 0f), r * .09f, StrokeCap.Round) else { drawOval(Color(0xFF3B2230), e - Offset(r * .105f, r * .155f), Size(r * .21f, r * .31f)); drawCircle(Color.White, r * .055f, e - Offset(r * .03f, r * .07f)) } }
            for (k in intArrayOf(-1, 1)) drawCircle(Color(0xFFFF7F7F), r * .17f, head + Offset(r * (.20f + k * .58f), r * .44f), .34f)
            drawArc(Color(0xFF8C3B40), 20f, 140f, false, head + Offset(r * .04f, r * .28f), Size(r * .34f, r * .28f), style = Stroke(r * .09f, cap = StrokeCap.Round))
        }
        val cap = head - Offset(0f, r * .50f)
        when (p.hat) {
            1 -> { drawOval(p.hatColor.dim(.14f), cap - Offset(r * 1.65f, r * .26f), Size(r * 3.3f, r * .74f)); drawOval(p.hatColor, cap - Offset(r * 1.65f, r * .32f), Size(r * 3.3f, r * .70f)); drawRoundRect(Brush.horizontalGradient(listOf(p.hatColor.warm(.3f), p.hatColor.dim(.16f)), cap.x - r, cap.x + r), cap - Offset(r * .88f, r * .86f), Size(r * 1.76f, r * .98f), CornerRadius(r * .5f)); drawRoundRect(Color(0xFFD8484F), cap - Offset(r * .88f, r * .20f), Size(r * 1.76f, r * .24f), CornerRadius(r * .1f)) }
            2 -> { drawArc(Brush.horizontalGradient(listOf(p.hatColor.warm(.25f), p.hatColor.dim(.15f)), cap.x - r, cap.x + r), 180f, 180f, true, cap - Offset(r * 1.05f, r * .75f), Size(r * 2.1f, r * 1.7f)); if (!back) drawRoundRect(p.hatColor.dim(.2f), cap + Offset(r * .1f, -r * .02f), Size(r * 1.35f, r * .22f), CornerRadius(r * .1f)) }
            3 -> { drawRoundRect(Color(0xFFF1ECE6), cap - Offset(r * .78f, r * .50f), Size(r * 1.56f, r * .62f), CornerRadius(r * .1f)); for ((x, y, k) in listOf(Triple(-.5f, -.72f, .48f), Triple(.5f, -.72f, .48f), Triple(0f, -.92f, .56f))) ball(cap + Offset(x, y) * r, r * k, Color(0xFFFCFAF7)) }
            4 -> { drawRoundRect(Brush.horizontalGradient(listOf(p.hatColor.warm(.25f), p.hatColor.dim(.2f)), cap.x - r * .7f, cap.x + r * .7f), cap - Offset(r * .70f, r * .72f), Size(r * 1.4f, r * .80f), CornerRadius(r * .16f)); drawRect(Color(0xFFFFD66B), cap - Offset(r * .70f, r * .10f), Size(r * 1.4f, r * .13f)); drawCircle(Color(0xFFFFD66B), r * .12f, cap - Offset(0f, r * .76f)) }
        }
        arm(if (back) -1 else 1, true)
    }
}

// ==================== ANIMALS ====================

private fun DrawScope.eye(c: Offset, r: Float) { drawCircle(Color(0xFF2E1A28), r, c); drawCircle(Color.White, r * .38f, c - Offset(r * .28f, r * .34f)) }

/** [peck] 0..1 bends down to the ground. */
internal fun DrawScope.drawHen(feet: Offset, s: Float, walk: Float = 0f, left: Boolean = false, peck: Float = 0f, color: Color = Color(0xFFFFFBF2)) {
    shade(feet, s * .32f, s * .10f)
    withTransform({ if (left) scale(-1f, 1f, feet) }) {
        val b = feet - Offset(0f, s * .34f); for (k in intArrayOf(-1, 1)) stick(b + Offset(k * s * .07f, s * .18f), feet + Offset(k * s * .07f + wave(walk + k * .25f) * s * .06f, 0f), s * .045f, Color(0xFFF09A2A))
        for (k in 0..2) egg(b + Offset(-s * (.24f + k * .035f), -s * (.06f + k * .075f)), s * .12f, s * .08f, color.dim(.06f * (2 - k)))
        egg(b, s * .30f, s * .23f, color); egg(b + Offset(-s * .05f, s * .01f), s * .15f, s * .10f, color.dim(.10f))
        val n = b + Offset(s * .22f + peck * s * .10f, -s * .18f + peck * s * .34f); stick(b + Offset(s * .14f, -s * .06f), n, s * .19f, color)
        for (k in -1..1) drawCircle(Color(0xFFE23B3B), s * .055f, n + Offset(k * s * .055f, -s * .12f + abs(k) * s * .02f)); ball(n, s * .125f, color)
        poly(Color(0xFFF7A32C), n + Offset(s * .10f, -s * .03f), n + Offset(s * .23f, s * .01f), n + Offset(s * .10f, s * .05f)); drawCircle(Color(0xFFE23B3B), s * .04f, n + Offset(s * .09f, s * .09f)); eye(n + Offset(s * .045f, -s * .025f), s * .026f)
    }
}
internal fun DrawScope.drawCow(feet: Offset, s: Float, walk: Float = 0f, left: Boolean = false, graze: Float = 0f) {
    shade(feet, s * .52f, s * .15f); val c = Color(0xFFFFFAF4); val spot = Color(0xFF5B4350)
    withTransform({ if (left) scale(-1f, 1f, feet) }) {
        val b = feet - Offset(0f, s * .46f); for ((k, x) in listOf(-.28f, .24f, -.16f, .34f).withIndex()) { val f = feet + Offset(x * s + wave(walk + k * .25f) * s * .05f, if (k < 2) -s * .03f else 0f); stick(b + Offset(x * s, s * .12f), f - Offset(0f, s * .05f), s * .12f, if (k < 2) c.dim(.18f) else c); stick(f - Offset(0f, s * .05f), f - Offset(0f, s * .02f), s * .12f, spot) }
        drawLine(c.dim(.1f), b + Offset(-s * .42f, -s * .10f), b + Offset(-s * .50f, s * .16f + wave(walk * .3f) * s * .02f), s * .035f, StrokeCap.Round); drawCircle(spot, s * .05f, b + Offset(-s * .50f, s * .19f))
        drawRoundRect(Brush.verticalGradient(listOf(c.warm(.2f), c, c.dim(.18f)), b.y - s * .24f, b.y + s * .24f), b - Offset(s * .45f, s * .24f), Size(s * .90f, s * .46f), CornerRadius(s * .21f))
        egg(b + Offset(-s * .20f, -s * .08f), s * .15f, s * .12f, spot); egg(b + Offset(s * .12f, s * .05f), s * .12f, s * .09f, spot); egg(b + Offset(-s * .06f, s * .21f), s * .10f, s * .06f, Color(0xFFFFB7B7))
        val n = b + Offset(s * .48f, -s * .20f + graze * s * .42f); stick(b + Offset(s * .32f, -s * .06f), n, s * .22f, c.dim(.04f))
        for (k in intArrayOf(-1, 1)) { egg(n + Offset(-s * .02f + k * s * .16f, -s * .09f), s * .085f, s * .05f, if (k < 0) spot else c.dim(.08f)); stick(n + Offset(k * s * .07f, -s * .15f), n + Offset(k * s * .10f, -s * .22f), s * .045f, Color(0xFFE9D6A8)) }
        egg(n, s * .16f, s * .17f, c); egg(n + Offset(-s * .07f, -s * .05f), s * .075f, s * .085f, spot); egg(n + Offset(s * .03f, s * .11f), s * .135f, s * .085f, Color(0xFFFFBFB5)); for (k in intArrayOf(-1, 1)) { drawCircle(Color(0xFFB86A6A), s * .018f, n + Offset(s * .03f + k * s * .05f, s * .10f)); eye(n + Offset(s * .025f + k * s * .075f, -s * .03f), s * .028f) }
    }
}
internal fun DrawScope.drawSheep(feet: Offset, s: Float, walk: Float = 0f, left: Boolean = false, graze: Float = 0f) {
    shade(feet, s * .42f, s * .13f); val wool = Color(0xFFFFFAF0); val face = Color(0xFF5A4658)
    withTransform({ if (left) scale(-1f, 1f, feet) }) {
        val b = feet - Offset(0f, s * .40f); for ((k, x) in listOf(-.20f, .18f, -.10f, .26f).withIndex()) stick(b + Offset(x * s, s * .12f), feet + Offset(x * s + wave(walk + k * .25f) * s * .05f, -s * .02f), s * .08f, if (k < 2) face.dim(.2f) else face)
        for ((x, y, r) in listOf(Triple(-.30f, .05f, .16f), Triple(.26f, .06f, .16f), Triple(0f, .10f, .20f), Triple(-.20f, -.10f, .19f), Triple(.18f, -.11f, .18f), Triple(0f, -.16f, .20f), Triple(0f, -.02f, .24f))) ball(b + Offset(x, y) * s, s * r, wool)
        val n = b + Offset(s * .38f, -s * .08f + graze * s * .32f); for (k in intArrayOf(-1, 1)) egg(n + Offset(k * s * .12f, -s * .03f), s * .07f, s * .04f, face); egg(n, s * .11f, s * .14f, face); ball(n - Offset(s * .01f, s * .12f), s * .09f, wool); for (k in intArrayOf(-1, 1)) { drawCircle(Color.White, s * .030f, n + Offset(s * .015f + k * s * .045f, -s * .01f)); drawCircle(Color(0xFF2E1A28), s * .016f, n + Offset(s * .022f + k * s * .045f, -s * .005f)) }
    }
}
internal fun DrawScope.drawDog(feet: Offset, s: Float, walk: Float = 0f, left: Boolean = false, color: Color = Color(0xFFD9904C), happy: Float = 0f) {
    shade(feet, s * .36f, s * .11f)
    withTransform({ if (left) scale(-1f, 1f, feet) }) {
        val b = feet - Offset(0f, s * .34f); for ((k, x) in listOf(-.20f, .14f, -.12f, .22f).withIndex()) stick(b + Offset(x * s, s * .06f), feet + Offset(x * s + wave(walk + k * .25f) * s * .08f, -s * .02f), s * .09f, if (k < 2) color.dim(.25f) else color)
        stick(b + Offset(-s * .26f, -s * .06f), b + Offset(-s * .40f, -s * (.24f + .05f * wave(happy * 6f))), s * .07f, color); drawRoundRect(Brush.verticalGradient(listOf(color.warm(.2f), color, color.dim(.2f)), b.y - s * .15f, b.y + s * .15f), b - Offset(s * .29f, s * .15f), Size(s * .56f, s * .29f), CornerRadius(s * .14f))
        val n = b + Offset(s * .28f, -s * .24f); ball(n, s * .19f, color); egg(n + Offset(s * .11f, s * .06f), s * .11f, s * .085f, Color(0xFFFFF0DC)); drawCircle(Color(0xFF2E1A28), s * .038f, n + Offset(s * .19f, s * .02f)); egg(n + Offset(-s * .13f, s * .02f), s * .065f, s * .13f, color.dim(.35f)); eye(n + Offset(s * .045f, -s * .04f), s * .032f)
    }
}
internal fun DrawScope.drawDuck(at: Offset, s: Float, left: Boolean = false, color: Color = Color(0xFFFFFDF4), water: Boolean = true) {
    if (water) for (k in 0..1) drawOval(Color.White, at - Offset(s * (.42f + k * .14f), s * (.06f + k * .04f)), Size(s * (.84f + k * .28f), s * (.14f + k * .08f)), .45f - k * .2f, Stroke(s * .03f)) else shade(at, s * .3f, s * .1f)
    withTransform({ if (left) scale(-1f, 1f, at) }) { val b = at - Offset(0f, s * .14f); poly(color.dim(.08f), b + Offset(-s * .24f, -s * .05f), b + Offset(-s * .46f, -s * .18f), b + Offset(-s * .20f, s * .10f)); egg(b, s * .32f, s * .18f, color); egg(b + Offset(-s * .06f, -s * .02f), s * .17f, s * .09f, color.dim(.10f)); val n = b + Offset(s * .22f, -s * .26f); stick(b + Offset(s * .18f, -s * .04f), n, s * .13f, color); ball(n, s * .13f, color); egg(n + Offset(s * .16f, s * .02f), s * .09f, s * .038f, Color(0xFFFFA52C)); eye(n + Offset(s * .05f, -s * .03f), s * .024f) }
}

/** A thin dark veil for worlds at night, with lamps shining through. Draw the world by day, then this, then the glows. */
internal fun DrawScope.nightVeil() { drawRect(Color(0xFF8380CC), blendMode = BlendMode.Multiply); drawRect(Color(0xFF1A1346).copy(alpha = .12f)) }
internal fun DrawScope.lampGlow(c: Offset, r: Float, alpha: Float = .55f, color: Color = Color(0xFFFFC766)) = drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(color.copy(alpha = alpha), color.copy(alpha = alpha * .35f), Color.Transparent), c, r), r, c, blendMode = BlendMode.Screen)
