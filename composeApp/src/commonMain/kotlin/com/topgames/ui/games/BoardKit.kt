package com.topgames.ui.games

import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.games.Tally
import com.topgames.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

// What board games share. The rules-side helpers (fair dice, tallies, clocks) are in core/games/BoardTools.kt.
//
// How to use
//   Wood       drawWood(rect, Woods.Walnut, seed)                     real grain in any rectangle. Heavy: put it in a picture once, see below.
//              drawWoodFrame(outer, thick, tone)                      a bevelled frame with mitred corners round a board
//   Pictures   boardPicture(w, h, density) { draw things }            draws once into an ImageBitmap; then drawImage every frame is cheap
//              remember(side) { boardPicture(side, side, density) { .. } }    is the usual way inside a game
//   Turned     drawTurned(foot, unit, TurnedShape, Turned.Ivory)      any round, lathe-turned thing (pawns, chess men) with light from the upper left
//   Discs      drawDisc(centre, r, colour, crown = true)              a draughts or backgammon piece, seen a little from above
//              DiscSet(r, density, colours)                           the same as ready pictures; with(set) { disc(0, crown, at, lift = .5f) }
//   Dice       val dice = rememberDice(2); dice.throwTo(listOf(3, 5), onKnock = { store.playEffect(FoleyEffect.DICE_ROLL) })
//              DiceBox(dice, Modifier.size(..))                       or drawDie(centre, size, dice.look(i)) inside your own Canvas
//   Faces      drawFace(who, centre, r, mood)                         0..5 people, 10..15 animals (the computer at rising strength: computerFace(level))
//   Cards      SeatCard(...)                                          a player with face, name, one line and a glow when it is their turn
//   Modes      val mode = boardMode(game.id, state)                   levels, endless or two players; each has its own save: mode.slot(game.id)
//              FriendsTool(..) and EndlessTool(..)                    the two tiles that switch between them
//   Layout     BoardTable(above, below, tools) { board }              player cards hug the board when upright, stand beside it when sideways
//   Duels      DuelTable(...) { board }                               cards, undo, hint, modes and "start again" for any game of two sides
//              ComputerTurn(key, on, ..)                              lets the computer think off the screen's thread, never faster than is nice
//              DuelRound(...)                                         the round card for endless, two players and draws
//   Round end  RoundCard(...)                                         for endless rounds, two players and draws (a level uses recordVaultWin / recordVaultLoss)
//              AskCard(...)                                           a question with two or three answers
//   Ways       boardGlide(a, b, k), hopAt(path, k), liftAt(k)         where a piece is at part k of its way, and how high
//   Races      RaceKit.kt                                             pawns in four colours, the tile with the die, who plays (2 to 4), cards above and below

// ==================== PICTURES DRAWN ONCE ====================

internal fun boardPicture(w: Int, h: Int, density: Density, draw: DrawScope.() -> Unit): ImageBitmap {
    val map = ImageBitmap(w.coerceAtLeast(1), h.coerceAtLeast(1))
    CanvasDrawScope().draw(density, LayoutDirection.Ltr, Canvas(map), Size(w.toFloat(), h.toFloat()), draw)
    return map
}

/** A picture with its middle at [at], [w] wide. */
internal fun DrawScope.putPicture(map: ImageBitmap, at: Offset, w: Float, h: Float = w * map.height / map.width, alpha: Float = 1f, tint: ColorFilter? = null) =
    drawImage(map, dstOffset = IntOffset((at.x - w / 2).roundToInt(), (at.y - h / 2).roundToInt()), dstSize = IntSize(w.roundToInt().coerceAtLeast(1), h.roundToInt().coerceAtLeast(1)), alpha = alpha, colorFilter = tint, filterQuality = FilterQuality.Medium)

// ==================== WOOD ====================

internal class WoodTone(val light: Color, val mid: Color, val dark: Color)
internal object Woods {
    val Maple = WoodTone(Color(0xFFF7E3BC), Color(0xFFEDCF9C), Color(0xFFC99A5F))
    val Oak = WoodTone(Color(0xFFE3B57A), Color(0xFFCE9655), Color(0xFF945D2B))
    val Cherry = WoodTone(Color(0xFFC77A4B), Color(0xFFAB5A33), Color(0xFF6E2F1A))
    val Walnut = WoodTone(Color(0xFF9A6843), Color(0xFF7B4B2C), Color(0xFF452414))
    val Mahogany = WoodTone(Color(0xFF8E4429), Color(0xFF6E2C1B), Color(0xFF3C130D))
    val Ebony = WoodTone(Color(0xFF5A453B), Color(0xFF3D2D27), Color(0xFF1C1311))
}

/** Grain that runs along the longer side (or as [along] says): bands, fine strands that share one slow bend, and pores. The grain is fine, long and quiet on purpose, so that pieces stand out first; keep [strong] near its default on any surface pieces stand on. */
internal fun DrawScope.drawWood(r: Rect, tone: WoodTone, seed: Int, along: Boolean = r.width >= r.height, fine: Float = .7f, strong: Float = .25f) {
    if (r.width < 1f || r.height < 1f) return
    if (!along) { withTurn(r) { box -> drawWood(box, tone, seed, true, fine, strong) }; return }
    val rng = Random(seed * 977 + 13); val w = r.width; val h = r.height; val u = 3.2f * fine * density.coerceAtLeast(1f) / 2.75f; val long = max(w, h)
    clipRect(r.left, r.top, r.right, r.bottom) {
        drawRect(Brush.verticalGradient(listOf(lerp(tone.mid, tone.light, .42f), lerp(tone.mid, tone.light, .16f), lerp(tone.mid, tone.light, .32f)), r.top, r.bottom), r.topLeft, r.size)
        // Slow waves shared by every strand, and strands that part round a heart line: the long pointed arches of real boards.
        val heart = r.top + h * (rng.nextFloat() * 1.4f - .2f); val f1 = (1.0f + rng.nextFloat() * .9f) * PI.toFloat() / long; val p1 = rng.nextFloat() * 6f; val f2 = f1 * 2.3f; val p2 = rng.nextFloat() * 6f
        val amp = min(h * .06f, u * 5f); val peak = r.left + w * (rng.nextFloat() * 1.2f - .1f); val room = h * .30f + u * 7
        fun bend(x: Float, y: Float): Float { val t = (y - heart) / room; val arch = (x - peak) / long; return sin(x * f1 + p1) * amp * .6f + sin(x * f2 + p2 + (y - r.top) / h * 1.4f) * amp * .22f + t / (1 + t * t) * arch * arch * room * .6f }
        var y = r.top - h * .4f; var tide = rng.nextFloat() * 9f; val n = 10
        while (y < r.bottom + h * .4f) {
            tide += .30f; val band = sin(tide) * .5f + sin(tide * 2.3f + 1f) * .3f + (rng.nextFloat() - .5f) * .7f
            val p = Path(); var before = 0f
            for (i in 0..n) { val x = r.left + w * i / n; val yy = y + bend(x, y); if (i == 0) p.moveTo(x, yy) else { val px = r.left + w * (i - .5f) / n; p.quadraticTo(px, (y + bend(px, y)) * 2 - (yy + before) / 2, x, yy) }; before = yy }
            if (band > 0) drawPath(p, tone.dark.copy(alpha = (band * .34f * strong).coerceIn(0f, .42f)), style = Stroke(u * (.5f + band * 1.1f))) else drawPath(p, tone.light.copy(alpha = (-band * .5f * strong).coerceIn(0f, .45f)), style = Stroke(u * (.8f - band)))
            y += u * (.9f + rng.nextFloat() * .9f)
        }
        repeat((w * h / (u * u * 46)).toInt().coerceAtMost(260)) { val x = r.left + rng.nextFloat() * w; val yy = r.top + rng.nextFloat() * h; val l = u * (2f + rng.nextFloat() * 6f); drawLine(tone.dark.copy(alpha = (.16f + rng.nextFloat() * .18f) * strong), Offset(x, yy), Offset(x + l, yy + (rng.nextFloat() - .5f) * u * .4f), u * .28f, StrokeCap.Round) }
    }
}
private fun DrawScope.withTurn(r: Rect, draw: DrawScope.(Rect) -> Unit) { val c = r.center; rotate(90f, c) { draw(Rect(c.x - r.height / 2, c.y - r.width / 2, c.x + r.height / 2, c.y + r.width / 2)) } }

private fun quad(a: Offset, b: Offset, c: Offset, d: Offset) = Path().apply { moveTo(a.x, a.y); lineTo(b.x, b.y); lineTo(c.x, c.y); lineTo(d.x, d.y); close() }

/** A soft shadow under a whole board. */
internal fun DrawScope.drawBoardShadow(r: Rect, radius: Float, deep: Float) { for (i in 7 downTo 1) { val g = deep * i / 7f; drawRoundRect(Color(0xFF1A0B14).copy(alpha = .055f), Offset(r.left - g * .35f, r.top + deep * .35f - g * .2f), Size(r.width + g * .7f, r.height + g * .9f), CornerRadius(radius + g * .5f)) } }

/**
 * A wooden frame around a board: four mitred pieces, light on the upper and left edge, a brass line and a shadow that falls into the board.
 * Draw the playing surface inside `outer.deflate(thick)` first, then this.
 */
internal fun DrawScope.drawWoodFrame(o: Rect, thick: Float, tone: WoodTone, radius: Float = thick * .55f, brass: Boolean = true) {
    val i = o.deflate(thick); val tl = o.topLeft; val tr = Offset(o.right, o.top); val bl = Offset(o.left, o.bottom); val br = o.bottomRight
    val whole = Path().apply { fillType = PathFillType.EvenOdd; addRoundRect(androidx.compose.ui.geometry.RoundRect(o, CornerRadius(radius))); addRect(i) }
    clipPath(whole) {
        val sides = listOf(quad(tl, tr, i.topRight, i.topLeft) to Rect(o.left, o.top, o.right, i.top), quad(bl, br, i.bottomRight, i.bottomLeft) to Rect(o.left, i.bottom, o.right, o.bottom), quad(tl, bl, i.bottomLeft, i.topLeft) to Rect(o.left, o.top, i.left, o.bottom), quad(tr, br, i.bottomRight, i.topRight) to Rect(i.right, o.top, o.right, o.bottom))
        sides.forEachIndexed { k, (shape, r) -> clipPath(shape) {
            drawWood(r, tone, 40 + k, k < 2)
            // Each side is slightly rounded: light on the side that looks to the light, darker on the one that looks away.
            val b = when (k) {
                0 -> Brush.verticalGradient(0f to Color.White.copy(alpha = .34f), .22f to Color.White.copy(alpha = .10f), .7f to Color.Transparent, 1f to Color.Black.copy(alpha = .30f), startY = r.top, endY = r.bottom)
                1 -> Brush.verticalGradient(0f to Color.White.copy(alpha = .26f), .2f to Color.Transparent, .65f to Color.Black.copy(alpha = .10f), 1f to Color.Black.copy(alpha = .42f), startY = r.top, endY = r.bottom)
                2 -> Brush.horizontalGradient(0f to Color.White.copy(alpha = .28f), .22f to Color.White.copy(alpha = .08f), .7f to Color.Transparent, 1f to Color.Black.copy(alpha = .28f), startX = r.left, endX = r.right)
                else -> Brush.horizontalGradient(0f to Color.White.copy(alpha = .22f), .2f to Color.Transparent, .65f to Color.Black.copy(alpha = .10f), 1f to Color.Black.copy(alpha = .38f), startX = r.left, endX = r.right)
            }
            drawRect(b, r.topLeft, r.size)
        } }
        val seam = thick * .035f
        for ((a, b) in listOf(tl to i.topLeft, tr to i.topRight, bl to i.bottomLeft, br to i.bottomRight)) { drawLine(Color.Black.copy(alpha = .40f), a, b, seam); drawLine(Color.White.copy(alpha = .16f), a + Offset(0f, seam), b + Offset(0f, seam), seam * .7f) }
    }
    if (brass) { val t = thick * .07f; val b = i.inflate(t * 1.6f); drawRect(Brush.linearGradient(listOf(Color(0xFFFFE7A8), Color(0xFFB9822F), Color(0xFFF3CD7A), Color(0xFF8F5E1E)), b.topLeft, b.bottomRight), b.topLeft, b.size, style = Stroke(t)) }
    // The frame stands a little higher than the board.
    val d = thick * .34f
    drawRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = .42f), Color.Transparent), i.top, i.top + d), i.topLeft, Size(i.width, d))
    drawRect(Brush.horizontalGradient(listOf(Color.Black.copy(alpha = .34f), Color.Transparent), i.left, i.left + d), i.topLeft, Size(d, i.height))
    drawRect(Color.Black.copy(alpha = .55f), i.topLeft, i.size, style = Stroke(thick * .03f))
}

// ==================== TURNED THINGS ====================

/** What a turned piece is made of: dark side, its own colour, lit side, and how much it shines (0..1). */
internal class Turned(val dark: Color, val mid: Color, val light: Color, val shine: Float) {
    fun at(lit: Float, spark: Float): Color { val k = lit.coerceIn(0f, 1f); val c = if (k < .5f) lerp(dark, mid, k * 2) else lerp(mid, light, k * 2 - 1); return lerp(c, Color.White, (spark * shine).coerceIn(0f, .92f)) }
    companion object {
        val Ivory = Turned(Color(0xFF8A5F38), Color(0xFFEBCF9E), Color(0xFFFFF8E4), .75f)
        val Ebony = Turned(Color(0xFF0D0909), Color(0xFF43322C), Color(0xFF8C7263), .85f)
        fun paint(c: Color) = Turned(lerp(c, Color(0xFF1A0A28), .62f), c, lerp(c, Color.White, .45f), .9f)
        val Gold = Turned(Color(0xFF7A4A12), Color(0xFFE5B24A), Color(0xFFFFF0BE), .9f)
    }
}

/** The outline of a turned thing from foot to top: (radius, height) pairs in the thing's own unit. Built with [line], [curve] and [ball]. */
internal class TurnedShape(build: TurnedShape.() -> Unit) {
    val r = ArrayList<Float>(); val h = ArrayList<Float>()
    fun start(r0: Float, h0: Float) { r += r0; h += h0 }
    fun line(r1: Float, h1: Float) { val r0 = r.last(); val h0 = h.last(); val n = (max(abs(r1 - r0), abs(h1 - h0)) / .006f).toInt().coerceAtLeast(1); for (i in 1..n) { r += r0 + (r1 - r0) * i / n; h += h0 + (h1 - h0) * i / n } }
    /** A curve pulled towards (rc, hc). */
    fun curve(rc: Float, hc: Float, r1: Float, h1: Float) { val r0 = r.last(); val h0 = h.last(); val n = ((abs(r1 - r0) + abs(h1 - h0)) / .006f).toInt().coerceAtLeast(4); for (i in 1..n) { val t = i / n.toFloat(); val a = (1 - t) * (1 - t); val b = 2 * t * (1 - t); r += a * r0 + b * rc + t * t * r1; h += a * h0 + b * hc + t * t * h1 } }
    /** A bead: goes out and back in between here and [top], as round as [out]. */
    fun bead(out: Float, top: Float, r1: Float = r.last()) { val r0 = r.last(); val h0 = h.last(); val n = ((top - h0 + abs(out - r0) * 2) / .006f).toInt().coerceAtLeast(6); for (i in 1..n) { val a = PI.toFloat() * i / n; val b = r0 + (r1 - r0) * i / n; r += b + (out - b) * sin(a); h += h0 + (top - h0) * (1 - cos(a)) / 2 } }
    /** Closes with a ball whose middle is at height [mid]. */
    fun ball(size: Float, mid: Float) { val from = h.last(); val a0 = asin(((from - mid) / size).coerceIn(-1f, 1f)); val n = 34; for (i in 1..n) { val a = a0 + (PI.toFloat() / 2 - a0) * i / n; r += size * cos(a); h += mid + size * sin(a) } }
    init { build() }
}

private val lightX = -.50f; private val lightY = .66f; private val lightZ = .56f
private val halfX: Float; private val halfY: Float; private val halfZ: Float
private val nothing = run { val vy = .30f; val vz = .954f; val x = lightX; val y = lightY + vy; val z = lightZ + vz; val l = sqrt(x * x + y * y + z * z); floatArrayOf(x / l, y / l, z / l) }.also { halfX = it[0]; halfY = it[1]; halfZ = it[2] }
private val across = floatArrayOf(-1f, -.86f, -.64f, -.40f, -.15f, .15f, .45f, .74f, .92f, 1f)

/** Draws a turned thing ring by ring, each ring lit for real, standing on [foot] and [unit] pixels per unit high. [tilt]: how much from above. */
internal fun DrawScope.drawTurned(foot: Offset, unit: Float, shape: TurnedShape, m: Turned, tilt: Float = .24f, upTo: Float = 9f) {
    if (upTo > .12f && unit > 0f) {
        // Contact shadow and a soft penumbra below the lathed foot.
        val width = unit * shape.r.maxOrNull().let { it ?: 0f }
        if (width > 0f) {
            drawOval(Color.Black.copy(alpha = .09f), foot - Offset(.84f * width, .24f * width), Size(2.05f * width, .64f * width))
            drawOval(Color.Black.copy(alpha = .19f), foot - Offset(.77f * width, .18f * width), Size(1.54f * width, .39f * width))
        }
    }
    val n = shape.r.size; val up = sqrt(1 - tilt * tilt); val step = max(1f, .55f / (unit * .006f)); var f = 0f
    // Where something wider sits above, less light gets in.
    while (f < n) {
        val i = f.toInt(); f += step
        val r = shape.r[i]; val h = shape.h[i]; if (h > upTo) break
        val a = max(0, i - 2); val b = min(n - 1, i + 2); val dr = shape.r[b] - shape.r[a]; val dh = shape.h[b] - shape.h[a]; val l = sqrt(dr * dr + dh * dh).coerceAtLeast(1e-5f); val nr = dh / l; val ny = -dr / l
        var over = 0f; var k = i + 2; while (k < n && shape.h[k] < h + .13f) { over = max(over, shape.r[k] - r - (shape.h[k] - h) * .5f); k += 3 }
        var under = 0f; k = i - 2; while (k >= 0 && shape.h[k] > h - .05f) { under = max(under, shape.r[k] - r - (h - shape.h[k]) * .8f); k -= 3 }
        val shade = 1f - (over * 4.2f).coerceAtMost(.50f) - (under * 2.2f).coerceAtMost(.18f)
        val stops = Array(across.size) { j ->
            val x = across[j]; val z = sqrt((1 - x * x).coerceAtLeast(0f)); val nx = nr * x; val nz = nr * z
            val lit = (nx * lightX + ny * lightY + nz * lightZ).coerceAtLeast(0f); val s = (nx * halfX + ny * halfY + nz * halfZ).coerceAtLeast(0f); val s2 = s * s; val s4 = s2 * s2; val s8 = s4 * s4; val s16 = s8 * s8; val back = (nx * .75f + nz * -.1f).coerceAtLeast(0f)
            (x + 1) / 2 to m.at((.10f + lit * .92f) * shade + back * .10f, s16 * s8 * shade)
        }
        val rx = r * unit; if (rx < .2f) continue; val ry = max(rx * tilt, unit * .006f * step * 1.5f); val y = foot.y - h * unit * up
        drawOval(Brush.horizontalGradient(*stops, startX = foot.x - rx, endX = foot.x + rx), Offset(foot.x - rx, y - ry), Size(rx * 2, ry * 2))
    }
}

/** The soft dark patch where something stands. */
internal fun DrawScope.drawContact(at: Offset, rx: Float, ry: Float, alpha: Float = .42f) = scale(1f, ry / rx, at) { drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF140A06).copy(alpha = alpha), Color(0xFF140A06).copy(alpha = alpha * .62f), Color.Transparent), at, rx), rx, at) }

/** A little pawn for race games. */
internal val RacePawn = TurnedShape { start(.30f, 0f); bead(.335f, .09f, .27f); curve(.24f, .12f, .20f, .20f); curve(.115f, .36f, .105f, .50f); line(.15f, .515f); bead(.185f, .565f, .12f); line(.105f, .575f); ball(.185f, .73f) }

// ==================== DISCS ====================

/** A turned wooden disc seen a little from above: rim, two rings, and a gold crown when it is a king. [thick] is its height in parts of [r]. */
internal fun DrawScope.drawDisc(c: Offset, r: Float, color: Color, crown: Boolean = false, thick: Float = .26f, shadow: Boolean = true, gloss: Float = 1f) {
    if (shadow) drawContact(c + Offset(r * .08f, r * (thick + .10f)), r * 1.12f, r * 1.08f, .50f)
    val deep = lerp(color, Color(0xFF12060A), .58f); val lit = lerp(color, Color.White, .34f); val t = r * thick
    // The side.
    for (i in 4 downTo 1) drawCircle(lerp(deep, color, .10f * (4 - i)), r, c + Offset(0f, t * i / 4f))
    drawArc(Color.White.copy(alpha = .16f * gloss), 95f, 60f, false, c + Offset(-r * .985f, t * .5f - r * .985f), Size(r * 1.97f, r * 1.97f), style = Stroke(r * .035f, cap = StrokeCap.Round))
    val top = Brush.linearGradient(listOf(lit, color, lerp(color, deep, .34f)), c - Offset(r * .72f, r * .72f), c + Offset(r * .75f, r * .75f))
    drawCircle(top, r, c)
    fun ring(k: Float, w: Float, out: Boolean) { // light catches one side of a ridge and leaves the other dark
        val a = if (out) Color.White.copy(alpha = .46f * gloss) else Color.Black.copy(alpha = .40f); val b = if (out) Color.Black.copy(alpha = .36f) else Color.White.copy(alpha = .30f * gloss)
        drawCircle(Brush.linearGradient(listOf(a, Color.Transparent, b), c - Offset(r * k * .72f, r * k * .72f), c + Offset(r * k * .72f, r * k * .72f)), r * k, c, style = Stroke(r * w))
    }
    ring(.965f, .06f, true); ring(.80f, .05f, false); ring(.73f, .045f, true); if (!crown) { ring(.52f, .05f, false); ring(.455f, .04f, true) }
    drawCircle(Brush.linearGradient(listOf(lerp(color, deep, .26f), color, lerp(color, Color.White, .16f)), c - Offset(r * .5f, r * .5f), c + Offset(r * .5f, r * .5f)), r * (if (crown) .70f else .43f), c)
    drawOval(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White.copy(alpha = .42f * gloss), Color.Transparent), c - Offset(r * .40f, r * .52f), r * .5f), c - Offset(r * .86f, r * .90f), Size(r * .95f, r * .70f))
    if (crown) drawCrown(c + Offset(0f, -r * .02f), r * .58f)
}

/** Discs as ready pictures: one plain and one crowned for each colour. Use inside `with(set) { disc(..) }`. [lift] 0..1 raises one off the board. */
internal class DiscSet(val r: Float, density: Density, colors: List<Color>, private val thick: Float = .22f, gloss: Float = 1f) {
    private val side = (r * 2.2f).toInt() + 2
    private val maps = colors.flatMap { c -> listOf(false, true).map { k -> boardPicture(side, (side + r * thick).toInt() + 1, density) { drawDisc(Offset(side / 2f, side / 2f), r, c, k, thick, shadow = false, gloss = gloss) } } }
    fun DrawScope.disc(color: Int, crown: Boolean, at: Offset, k: Float = 1f, alpha: Float = 1f, lift: Float = 0f) {
        if (alpha <= 0f) return
        drawContact(at + Offset(r * (.08f + lift * .30f), r * (thick + .10f + lift * .42f)), r * (1.14f + lift * .12f) * k, r * (1.10f + lift * .12f) * k, (.52f - lift * .18f) * alpha)
        val m = maps[color * 2 + if (crown) 1 else 0]; putPicture(m, at + Offset(0f, (m.height - side) / 2f * k - lift * r * .62f), side * k, m.height * k, alpha)
    }
}

/** A golden crown lying on a piece; [r] is half its width. */
internal fun DrawScope.drawCrown(c: Offset, r: Float) {
    fun shape(o: Offset, k: Float) = Path().apply {
        val b = c.y + r * .62f * k + o.y; moveTo(c.x - r * .80f * k + o.x, b); lineTo(c.x - r * k + o.x, c.y - r * .36f * k + o.y); lineTo(c.x - r * .48f * k + o.x, c.y + r * .10f * k + o.y); lineTo(c.x + o.x, c.y - r * .72f * k + o.y); lineTo(c.x + r * .48f * k + o.x, c.y + r * .10f * k + o.y); lineTo(c.x + r * k + o.x, c.y - r * .36f * k + o.y); lineTo(c.x + r * .80f * k + o.x, b); close()
    }
    val join = Stroke(r * .16f, join = StrokeJoin.Round); val gold = Brush.linearGradient(listOf(Color(0xFFFFF1B8), Color(0xFFF2B93B), Color(0xFFC07F1B)), c - Offset(r, r), c + Offset(r, r))
    drawPath(shape(Offset(r * .06f, r * .12f), 1f), Color.Black.copy(alpha = .40f)); drawPath(shape(Offset(r * .06f, r * .12f), 1f), Color.Black.copy(alpha = .40f), style = join)
    drawPath(shape(Offset.Zero, 1f), Color(0xFF8A5512), style = join); drawPath(shape(Offset.Zero, 1f), gold); drawPath(shape(Offset.Zero, 1f), gold, style = Stroke(r * .08f, join = StrokeJoin.Round))
    for ((x, y) in listOf(-1f to -.42f, 0f to -.80f, 1f to -.42f)) { val p = c + Offset(x * r, y * r); drawCircle(Color(0xFF8A5512), r * .165f, p); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFFBE0), Color(0xFFF2B93B)), p - Offset(r * .04f, r * .05f), r * .14f), r * .13f, p) }
    drawLine(Color(0xFF8A5512).copy(alpha = .75f), c + Offset(-r * .74f, r * .40f), c + Offset(r * .74f, r * .40f), r * .07f, StrokeCap.Round)
    drawCircle(Color(0xFFE23B57), r * .10f, c + Offset(0f, r * .16f)); drawCircle(Color.White.copy(alpha = .8f), r * .035f, c + Offset(-r * .03f, r * .12f))
}

// ==================== DICE ====================

/** A 3 by 3 turn, row by row. World: x right, y up towards you, z down the screen. */
private fun turnAbout(x: Float, y: Float, z: Float, a: Float): FloatArray { val c = cos(a); val s = sin(a); val k = 1 - c; return floatArrayOf(c + x * x * k, x * y * k - z * s, x * z * k + y * s, y * x * k + z * s, c + y * y * k, y * z * k - x * s, z * x * k - y * s, z * y * k + x * s, c + z * z * k) }
private fun mul(a: FloatArray, b: FloatArray) = FloatArray(9) { i -> val r = i / 3 * 3; val c = i % 3; a[r] * b[c] + a[r + 1] * b[c + 3] + a[r + 2] * b[c + 6] }

/** One die as it is seen now: how it is turned, how high it is (in its own sizes) and how far from its resting place. */
internal class DieLook(val turn: FloatArray, val lift: Float = 0f, val off: Offset = Offset.Zero)

internal fun restingDie(face: Int, yaw: Float = .28f): DieLook {
    val q = PI.toFloat() / 2
    val up = when (face) { 1 -> turnAbout(1f, 0f, 0f, 0f); 6 -> turnAbout(1f, 0f, 0f, 2 * q); 2 -> turnAbout(1f, 0f, 0f, -q); 5 -> turnAbout(1f, 0f, 0f, q); 3 -> turnAbout(0f, 0f, 1f, q); else -> turnAbout(0f, 0f, 1f, -q) }
    return DieLook(mul(turnAbout(0f, 1f, 0f, yaw), up))
}

/** Dice that tumble in and come to rest on faces the rules have already chosen. */
@Stable
internal class BoardDice(val count: Int) {
    var faces by mutableStateOf(List(count) { 1 + it * 2 % 6 }); private set
    /** True once something was thrown; before that the dice wait. */
    var rolling by mutableStateOf(false); private set
    private val t = Animatable(1f); private var turns = 0
    private var from = Offset(1.8f, 2.6f)
    fun show(f: List<Int>) { faces = f }
    suspend fun throwTo(f: List<Int>, ms: Int = 780, from: Offset = Offset(1.8f, 2.6f), onKnock: () -> Unit = {}) {
        this.from = from; faces = f; turns++; rolling = true
        try { onKnock(); t.snapTo(0f); t.animateTo(1f, tween(ms, easing = LinearEasing)) } finally { rolling = false }
    }
    fun look(i: Int): DieLook {
        val k = t.value; val rest = restingDie(faces[i.coerceAtMost(faces.lastIndex)], .22f + ((turns * 7 + i * 5) % 9 - 4) * .07f)
        if (k >= 1f) return rest
        val out = (1 - k) * (1 - k) * (1 - k * .25f); val way = Offset(from.x * (1f + i * .25f), from.y * (1f - i * .18f)); val l = way.getDistance().coerceAtLeast(.01f)
        val spin = -(6.6f + i * 1.3f) * out * 1.5f
        // Rolls the way it travels, with a little wobble.
        val roll = mul(turnAbout(way.y / l, 0f, -way.x / l, -spin), turnAbout(0f, 1f, 0f, out * (2.4f - i * 1.1f)))
        val hop = when { k < .34f -> { val a = k / .34f; 1.5f * (1 - a * a) }; k < .66f -> { val a = (k - .34f) / .32f; .62f * 4 * a * (1 - a) }; k < .86f -> { val a = (k - .66f) / .20f; .18f * 4 * a * (1 - a) }; else -> 0f }
        return DieLook(mul(roll, rest.turn), hop, way * out)
    }
}
@Composable internal fun rememberDice(count: Int, key: Any? = null) = remember(key) { BoardDice(count) }

private val pipsOf = listOf(listOf(), listOf(0f to 0f), listOf(-1f to -1f, 1f to 1f), listOf(-1f to -1f, 0f to 0f, 1f to 1f), listOf(-1f to -1f, 1f to -1f, -1f to 1f, 1f to 1f), listOf(-1f to -1f, 1f to -1f, 0f to 0f, -1f to 1f, 1f to 1f), listOf(-1f to -1f, 1f to -1f, -1f to 0f, 1f to 0f, -1f to 1f, 1f to 1f))
// Face number, its outward axis and the two axes lying in it.
private val dieFaces = listOf(Triple(1, floatArrayOf(0f, 1f, 0f), 0 to 2), Triple(6, floatArrayOf(0f, -1f, 0f), 0 to 2), Triple(2, floatArrayOf(0f, 0f, 1f), 0 to 1), Triple(5, floatArrayOf(0f, 0f, -1f), 0 to 1), Triple(3, floatArrayOf(1f, 0f, 0f), 2 to 1), Triple(4, floatArrayOf(-1f, 0f, 0f), 2 to 1))
private const val dieSin = .90f; private const val dieCos = .436f

/** A rounded die with [s] as its edge, seen from above and a little from the front. Pips are hollows with their own light. */
internal fun DrawScope.drawDie(at: Offset, s: Float, look: DieLook, body: Color = Color(0xFFFFF7E8), pip: Color = Color(0xFF2A1B2E), alpha: Float = 1f) {
    val m = look.turn; val half = s / 2; val rr = s * .15f; val inn = half - rr; val ground = at + look.off * s
    fun flat(x: Float, y: Float, z: Float) = Offset(ground.x + x, ground.y + z * dieSin - (y + look.lift * s) * dieCos)
    fun world(v: FloatArray) = floatArrayOf(m[0] * v[0] + m[1] * v[1] + m[2] * v[2], m[3] * v[0] + m[4] * v[1] + m[5] * v[2], m[6] * v[0] + m[7] * v[1] + m[8] * v[2])
    val far = 1f + look.lift * .35f; val sh = Offset(ground.x + s * (.10f + look.lift * .22f), ground.y + half * dieCos + s * (.06f + look.lift * .30f))
    drawContact(sh, s * .80f * far, s * .62f * far, .50f * alpha / (1f + look.lift * .9f))
    val corners = ArrayList<Offset>(8); for (i in 0..7) { val w = world(floatArrayOf(if (i and 1 == 0) -inn else inn, if (i and 2 == 0) -inn else inn, if (i and 4 == 0) -inn else inn)); corners += flat(w[0], w[1], w[2]) }
    val hull = hullOf(corners); val shape = Path().apply { hull.forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }; close() }
    val deep = lerp(body, Color(0xFF3A1E3C), .46f); val top = hull.minOf { it.y }; val low = hull.maxOf { it.y }
    val skin = Brush.linearGradient(listOf(lerp(body, Color.White, .55f), lerp(body, deep, .45f), deep), Offset(hull.minOf { it.x }, top), Offset(hull.maxOf { it.x }, low))
    drawPath(shape, skin, alpha = alpha); drawPath(shape, skin, alpha = alpha, style = Stroke(rr * 2, join = StrokeJoin.Round))
    for ((number, axis, uv) in dieFaces) {
        val n = world(axis); val facing = n[1] * dieSin + n[2] * dieCos; if (facing <= .03f) continue
        val ua = world(FloatArray(3) { if (it == uv.first) 1f else 0f }); val va = world(FloatArray(3) { if (it == uv.second) 1f else 0f })
        fun on(a: Float, b: Float) = flat(n[0] * half + ua[0] * a + va[0] * b, n[1] * half + ua[1] * a + va[1] * b, n[2] * half + ua[2] * a + va[2] * b)
        val lit = (n[0] * -.42f + n[1] * .84f + n[2] * .34f).coerceIn(0f, 1f); val tone = lerp(deep, lerp(body, Color.White, .35f), .28f + lit * .80f); val k = inn * .98f
        val face = quad(on(-k, -k), on(k, -k), on(k, k), on(-k, k)); val join = Stroke(rr * .9f, join = StrokeJoin.Round)
        val fill = Brush.linearGradient(listOf(lerp(tone, Color.White, .30f), tone, lerp(tone, deep, .12f)), on(-k, -k).let { a -> listOf(a, on(k, -k), on(k, k), on(-k, k)).minBy { it.x + it.y } }, listOf(on(-k, -k), on(k, -k), on(k, k), on(-k, k)).maxBy { it.x + it.y })
        drawPath(face, fill, alpha = alpha); drawPath(face, fill, alpha = alpha, style = join)
        for ((a, b) in pipsOf[number]) {
            val d = s * .235f; val pr = s * (if (number == 1) .125f else .092f)
            fun dot(k1: Float, dx: Float, dy: Float) = Path().apply { for (i in 0 until 16) { val g = i * PI.toFloat() / 8; val q = on(a * d + cos(g) * pr * k1, b * d + sin(g) * pr * k1) + Offset(dx, dy); if (i == 0) moveTo(q.x, q.y) else lineTo(q.x, q.y) }; close() }
            drawPath(dot(1.12f, s * .010f, s * .013f), Color.White, alpha = .75f * alpha); drawPath(dot(1f, 0f, 0f), if (number == 1) lerp(pip, Color(0xFFD8315B), .75f) else pip, alpha = alpha); drawPath(dot(.52f, s * .018f, s * .020f), Color.White, alpha = .20f * alpha)
        }
    }
}
private fun hullOf(p: List<Offset>): List<Offset> {
    val s = p.sortedWith(compareBy({ it.x }, { it.y })); fun turn(o: Offset, a: Offset, b: Offset) = (a.x - o.x) * (b.y - o.y) - (a.y - o.y) * (b.x - o.x)
    fun chain(l: List<Offset>): List<Offset> { val h = ArrayList<Offset>(); for (q in l) { while (h.size >= 2 && turn(h[h.size - 2], h.last(), q) <= 0) h.removeAt(h.lastIndex); h += q }; return h.dropLast(1) }
    return chain(s) + chain(s.reversed())
}

/** A place for dice in the layout: they tumble in from the side they are thrown from. */
@Composable
internal fun DiceBox(dice: BoardDice, modifier: Modifier, body: Color = Color(0xFFFFF7E8), pip: Color = Color(0xFF2A1B2E)) = Canvas(modifier) {
    val s = min(size.height * .62f, size.width / (dice.count * 1.5f)); for (i in 0 until dice.count) drawDie(Offset(size.width / 2 + (i - (dice.count - 1) / 2f) * s * 1.5f, size.height * .53f), s, dice.look(i), body, pip)
}

// ==================== FACES ====================

internal enum class Mood { CALM, THINK, HAPPY, SAD }

/** The computer's face grows with its strength: chick, rabbit, bear, fox, owl, lion. */
internal fun computerFace(level: Int) = 10 + when { level <= 3 -> 0; level <= 7 -> 1; level <= 12 -> 2; level <= 18 -> 3; level <= 26 -> 4; else -> 5 }

/** Friendly round faces. 0..5 are people, 10..15 animals. [blink] closes the eyes, 0..1. */
internal fun DrawScope.drawFace(who: Int, c: Offset, r: Float, mood: Mood = Mood.CALM, blink: Float = 0f) {
    val back = listOf(Color(0xFFFFD9A8), Color(0xFFBFE3F7), Color(0xFFD9F0B8), Color(0xFFF9C6D3), Color(0xFFD9CFF7), Color(0xFFC6F0E4), Color(0xFFBFE8FF), Color(0xFFD8F3C9), Color(0xFFFFE3B3), Color(0xFFC9E9D8), Color(0xFF8E86C9), Color(0xFFFFD98A))
    val b = back[(if (who >= 10) who - 4 else who).coerceIn(0, 11)]; val dark = Color(0xFF2B1A2E)
    drawCircle(Brush.linearGradient(listOf(lerp(b, Color.White, .45f), b, lerp(b, Color(0xFF5A3A6A), .12f)), c - Offset(r, r), c + Offset(r, r)), r, c)
    val round = Path().apply { addOval(Rect(c, r)) }
    fun p(x: Float, y: Float) = Offset(c.x + x * r, c.y + y * r)
    fun soft(col: Color) = Brush.linearGradient(listOf(lerp(col, Color.White, .28f), col, lerp(col, Color(0xFF3A1430), .22f)), p(-.6f, -.7f), p(.6f, .8f))
    fun eyes(y: Float, gap: Float, s: Float, col: Color = dark) { for (d in listOf(-1f, 1f)) {
        val e = p(d * gap, y)
        when {
            mood == Mood.HAPPY -> drawArc(col, 200f, 140f, false, e - Offset(s * r * 1.15f, s * r * .7f), Size(s * r * 2.3f, s * r * 2.1f), style = Stroke(s * r * .62f, cap = StrokeCap.Round))
            blink > .6f -> drawLine(col, e - Offset(s * r, 0f), e + Offset(s * r, 0f), s * r * .5f, StrokeCap.Round)
            else -> { val o = if (mood == Mood.THINK) Offset(s * r * .30f, -s * r * .42f) else Offset.Zero; drawOval(col, e + o - Offset(s * r, s * r * 1.25f), Size(s * r * 2, s * r * 2.5f)); drawCircle(Color.White, s * r * .40f, e + o - Offset(s * r * .28f, s * r * .52f)) }
        }
        if (mood == Mood.SAD) drawLine(col, e + Offset(-d * s * r * 1.5f, -s * r * 2.6f), e + Offset(d * s * r * 1.1f, -s * r * 1.8f), s * r * .42f, StrokeCap.Round)
    } }
    fun mouth(y: Float, w: Float, col: Color = Color(0xFF7A2436)) { val m = p(0f, y); when (mood) {
        Mood.HAPPY -> { val q = Path().apply { moveTo(m.x - w * r * 1.15f, m.y - r * .02f); quadraticTo(m.x, m.y + w * r * .34f, m.x + w * r * 1.15f, m.y - r * .02f); quadraticTo(m.x, m.y + w * r * 2.0f, m.x - w * r * 1.15f, m.y - r * .02f); close() }; drawPath(q, col); clipPath(q) { drawCircle(Color(0xFFFF8A8A), w * r * .6f, m + Offset(0f, w * r * 1.05f)) } }
        Mood.THINK -> drawLine(col, m + Offset(-w * r * .1f, r * .03f), m + Offset(w * r * .6f, -r * .01f), r * .055f, StrokeCap.Round)
        Mood.SAD -> drawArc(col, 205f, 130f, false, m + Offset(-w * r, r * .02f), Size(w * r * 2, w * r * 1.5f), style = Stroke(r * .055f, cap = StrokeCap.Round))
        Mood.CALM -> drawArc(col, 20f, 140f, false, m - Offset(w * r, w * r * .95f), Size(w * r * 2, w * r * 1.6f), style = Stroke(r * .06f, cap = StrokeCap.Round))
    } }
    fun cheeks(y: Float, x: Float, col: Color = Color(0xFFFF7F7F)) { for (d in listOf(-1f, 1f)) drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(col.copy(alpha = .50f), col.copy(alpha = 0f)), p(d * x, y), r * .20f), r * .20f, p(d * x, y)) }
    fun blob(x: Float, y: Float, rx: Float, ry: Float, col: Color) = drawOval(soft(col), p(x - rx, y - ry), Size(rx * 2 * r, ry * 2 * r))
    clipPath(round) {
        if (who < 10) {
            val skin = listOf(Color(0xFFFFD5B2), Color(0xFFC98A5E), Color(0xFFF6C49A), Color(0xFF8D5A3B), Color(0xFFFFDCC4), Color(0xFFE3AC7C))[who]
            val hair = listOf(Color(0xFF7A3F20), Color(0xFF2A1A18), Color(0xFFE39A3C), Color(0xFF1F1418), Color(0xFFDCDCE6), Color(0xFF4A2A1E))[who]
            val shirt = listOf(Color(0xFFE8546B), Color(0xFF2E9BD6), Color(0xFF3FAE6A), Color(0xFFF2A72E), Color(0xFF7A5BC0), Color(0xFF1FA6A0))[who]
            if (who == 0 || who == 3) { blob(0f, .10f, .66f, .74f, hair); if (who == 0) blob(0f, -.80f, .26f, .22f, hair) }
            blob(0f, 1.02f, .72f, .46f, shirt); drawRoundRect(soft(lerp(skin, Color(0xFF7A3A2A), .12f)), p(-.15f, .42f), Size(.30f * r, .34f * r), CornerRadius(.14f * r))
            for (d in listOf(-1f, 1f)) blob(d * .50f, .06f, .11f, .14f, skin)
            blob(0f, .03f, .50f, .56f, skin)
            when (who) {
                0 -> { val q = Path().apply { moveTo(p(-.54f, .06f).x, p(0f, .06f).y); quadraticTo(p(-.56f, -.62f).x, p(0f, -.62f).y, p(.02f, -.62f).x, p(0f, -.62f).y); quadraticTo(p(.56f, -.60f).x, p(0f, -.60f).y, p(.54f, .06f).x, p(0f, .06f).y); quadraticTo(p(.42f, -.24f).x, p(0f, -.24f).y, p(.06f, -.34f).x, p(0f, -.34f).y); quadraticTo(p(-.30f, -.26f).x, p(0f, -.26f).y, p(-.54f, .06f).x, p(0f, .06f).y); close() }; drawPath(q, soft(hair)) }
                1 -> { for ((x, y) in listOf(-.42f to -.22f, -.34f to -.42f, -.14f to -.54f, .10f to -.56f, .32f to -.44f, .43f to -.22f, 0f to -.40f)) blob(x, y, .18f, .18f, hair) }
                2 -> { val q = Path().apply { moveTo(p(-.52f, -.04f).x, p(0f, -.04f).y); quadraticTo(p(-.60f, -.66f).x, p(0f, -.66f).y, p(.10f, -.66f).x, p(0f, -.66f).y); quadraticTo(p(.60f, -.62f).x, p(0f, -.62f).y, p(.52f, -.04f).x, p(0f, -.04f).y); lineTo(p(.40f, -.22f).x, p(0f, -.22f).y); lineTo(p(.20f, -.34f).x, p(0f, -.34f).y); lineTo(p(.04f, -.20f).x, p(0f, -.20f).y); lineTo(p(-.14f, -.34f).x, p(0f, -.34f).y); lineTo(p(-.34f, -.20f).x, p(0f, -.20f).y); close() }; drawPath(q, soft(hair)) }
                3 -> { val q = Path().apply { moveTo(p(-.54f, .16f).x, p(0f, .16f).y); quadraticTo(p(-.60f, -.62f).x, p(0f, -.62f).y, p(0f, -.62f).x, p(0f, -.62f).y); quadraticTo(p(.60f, -.62f).x, p(0f, -.62f).y, p(.54f, .16f).x, p(0f, .16f).y); quadraticTo(p(.46f, -.20f).x, p(0f, -.20f).y, p(0f, -.36f).x, p(0f, -.36f).y); quadraticTo(p(-.46f, -.20f).x, p(0f, -.20f).y, p(-.54f, .16f).x, p(0f, .16f).y); close() }; drawPath(q, soft(hair)); drawCircle(Color(0xFFFFC94A), r * .09f, p(.40f, -.36f)) }
                4 -> { for (d in listOf(-1f, 1f)) blob(d * .48f, -.14f, .13f, .20f, hair); blob(-.15f, .28f, .20f, .08f, hair); blob(.15f, .28f, .20f, .08f, hair) }
                else -> { drawArc(soft(Color(0xFFE8546B)), 180f, 180f, true, p(-.54f, -.70f), Size(1.08f * r, .94f * r)); drawRoundRect(soft(Color(0xFFC03A55)), p(-.10f, -.30f), Size(.80f * r, .14f * r), CornerRadius(.07f * r)); blob(-.02f, -.69f, .07f, .05f, Color(0xFFFFE0A0)) }
            }
            cheeks(.18f, .32f); eyes(.02f, .19f, .062f); drawArc(lerp(skin, Color(0xFF8A3A2A), .40f), 20f, 140f, false, p(-.06f, .06f), Size(.12f * r, .10f * r), style = Stroke(r * .035f, cap = StrokeCap.Round))
            if (who == 4) { for (d in listOf(-1f, 1f)) drawCircle(Color(0xFF5A4A7A), r * .155f, p(d * .19f, .02f), style = Stroke(r * .035f)); drawLine(Color(0xFF5A4A7A), p(-.04f, .01f), p(.04f, .01f), r * .035f) }
            mouth(if (who == 4) .40f else .32f, .14f)
        } else when (who) {
            10 -> { val y = Color(0xFFFFD23F); blob(0f, .24f, .68f, .72f, y); for ((x, a) in listOf(-.10f to -20f, 0f to 0f, .10f to 22f)) rotate(a, p(0f, -.42f)) { blob(x * .4f, -.60f, .05f, .16f, Color(0xFFF2A51E)) }
                eyes(.06f, .27f, .085f); cheeks(.28f, .46f, Color(0xFFFF8A3A)); val open = if (mood == Mood.HAPPY) .13f else .05f
                val up = Path().apply { moveTo(p(-.17f, .20f).x, p(0f, .22f).y); quadraticTo(c.x, p(0f, .04f).y, p(.17f, .20f).x, p(0f, .22f).y); quadraticTo(c.x, p(0f, .36f).y, p(-.17f, .20f).x, p(0f, .22f).y); close() }; if (open > .1f) { val q = Path().apply { moveTo(p(-.13f, .24f).x, p(0f, .24f).y); quadraticTo(c.x, p(0f, .62f).y, p(.13f, .24f).x, p(0f, .24f).y); close() }; drawPath(q, Color(0xFFC0562A)) }; drawPath(up, soft(Color(0xFFFF8F2B))) }
            11 -> { val g = Color(0xFFE9E2E6); for (d in listOf(-1f, 1f)) rotate(d * 12f, p(d * .2f, 0f)) { blob(d * .24f, -.58f, .16f, .46f, g); blob(d * .24f, -.56f, .08f, .34f, Color(0xFFF9A9B8)) }
                blob(0f, .26f, .60f, .56f, g); cheeks(.34f, .40f); eyes(.14f, .24f, .080f); blob(0f, .31f, .08f, .055f, Color(0xFFEF6F8A)); mouth(.42f, .10f); if (mood != Mood.SAD) drawRoundRect(Color.White, p(-.055f, .455f), Size(.11f * r, .10f * r), CornerRadius(.02f * r)) }
            12 -> { val f = Color(0xFFA9683A); for (d in listOf(-1f, 1f)) { blob(d * .48f, -.40f, .22f, .22f, f); blob(d * .48f, -.38f, .11f, .11f, Color(0xFFE3B182)) }
                blob(0f, .14f, .66f, .62f, f); blob(0f, .36f, .32f, .25f, Color(0xFFF2D2AA)); eyes(.04f, .25f, .072f); blob(0f, .24f, .11f, .08f, Color(0xFF3A2020)); mouth(.40f, .11f) }
            13 -> { val o = Color(0xFFF07A2C); for (d in listOf(-1f, 1f)) { val q = quad(p(d * .16f, -.36f), p(d * .62f, -.86f), p(d * .66f, -.10f), p(d * .4f, 0f)); drawPath(q, soft(o)); drawPath(quad(p(d * .32f, -.36f), p(d * .56f, -.64f), p(d * .57f, -.22f), p(d * .45f, -.16f)), Color(0xFF4A2430)) }
                val h = Path().apply { moveTo(p(-.68f, -.08f).x, p(0f, -.08f).y); quadraticTo(p(0f, -.74f).x, p(0f, -.74f).y, p(.68f, -.08f).x, p(0f, -.08f).y); quadraticTo(p(.50f, .46f).x, p(0f, .46f).y, p(0f, .78f).x, p(0f, .78f).y); quadraticTo(p(-.50f, .46f).x, p(0f, .46f).y, p(-.68f, -.08f).x, p(0f, -.08f).y); close() }; drawPath(h, soft(o))
                clipPath(h) { for (d in listOf(-1f, 1f)) blob(d * .50f, .38f, .42f, .34f, Color(0xFFFFF3E4)) }; eyes(.06f, .26f, .070f); blob(0f, .62f, .10f, .08f, Color(0xFF2B1A2E)); mouth(.44f, .09f) }
            14 -> { val w = Color(0xFF8A5A3C); for (d in listOf(-1f, 1f)) drawPath(quad(p(d * .20f, -.46f), p(d * .62f, -.84f), p(d * .62f, -.20f), p(d * .3f, -.2f)), soft(w)); blob(0f, .22f, .68f, .76f, w); for (d in listOf(-1f, 1f)) { blob(d * .27f, 0f, .31f, .31f, Color(0xFFF6E0BC)); drawCircle(Color(0xFFFFB92E), r * .20f, p(d * .27f, 0f)) }
                eyes(0f, .27f, .095f); drawPath(quad(p(-.10f, .14f), p(0f, .07f), p(.10f, .14f), p(0f, .40f)), soft(Color(0xFFF59A2E))); for (i in -2..2) for (j in 0..1) drawArc(Color(0xFFF6E0BC), 20f, 140f, false, p(i * .18f - .08f + j * .09f, .48f + j * .18f), Size(.16f * r, .12f * r), style = Stroke(r * .035f, cap = StrokeCap.Round)) }
            else -> { val mane = Color(0xFFC05A1E); for (i in 0 until 14) { val a = i * PI.toFloat() / 7; blob(cos(a) * .58f, .08f + sin(a) * .56f, .22f, .22f, mane) }; val f = Color(0xFFF9BE54); for (d in listOf(-1f, 1f)) blob(d * .38f, -.34f, .13f, .13f, f); blob(0f, .10f, .50f, .50f, f); blob(0f, .30f, .25f, .19f, Color(0xFFFFE9C4)); eyes(.02f, .21f, .066f); blob(0f, .20f, .10f, .07f, Color(0xFF5A2A20)); mouth(.34f, .10f) }
        }
        drawOval(Brush.verticalGradient(listOf(Color.White.copy(alpha = .30f), Color.Transparent), c.y - r, c.y - r * .2f), p(-.72f, -.97f), Size(r * 1.44f, r * .8f))
    }
    drawCircle(Color.White.copy(alpha = .85f), r * .97f, c, style = Stroke(r * .06f))
}

// ==================== CARDS AROUND THE BOARD ====================

/**
 * One player: face, name, one line of news, whatever belongs to them on the right (pieces taken, a number), and a warm glow on their turn.
 * The face blinks now and then, looks up while it thinks, and shows how the game went.
 */
@Composable
internal fun SeatCard(
    modifier: Modifier, who: Int, name: String, line: String, turn: Boolean, mood: Mood = Mood.CALM, thinking: Boolean = false,
    swatch: (DrawScope.() -> Unit)? = null, face: androidx.compose.ui.unit.Dp = 44.dp, right: @Composable RowScope.() -> Unit = {}
) {
    // Reserve room for the name and turn instruction when two seats share a row.
    val textScale = androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceAtLeast(1f)
    val compact = face <= 40.dp
    val avatar = if (compact && textScale > 1.2f) 32.dp else face
    val labelScale = if (compact) (textScale / 1.12f).coerceAtLeast(1f) else 1f
    val glow by animateFloatAsState(if (turn) 1f else 0f, spring(stiffness = Spring.StiffnessMediumLow)); var blink by remember { mutableStateOf(0f) }
    LaunchedEffect(who) { val rng = Random(who * 31 + name.length); while (true) { delay(2600L + rng.nextInt(3800)); blink = 1f; delay(130); blink = 0f } }
    Surface(modifier, shape = RoundedCornerShape(20.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = if (turn) 9.dp else 4.dp, border = BorderStroke((1.2f + 1.6f * glow).dp, lerp(Look.Edge, Look.Honey, glow))) {
        Row(Modifier.padding(start = 8.dp, end = if (face < 44.dp) 9.dp else 12.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (face < 44.dp) 8.dp else 10.dp)) {
            Box(Modifier.size(avatar), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    if (glow > .01f) drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Look.Honey.copy(alpha = .85f * glow), Look.Honey.copy(alpha = 0f)), center, size.width * .66f), size.width * .66f)
                    drawFace(who, center, size.width * .47f, if (thinking) Mood.THINK else mood, blink)
                }
                if (swatch != null) Canvas(Modifier.align(Alignment.BottomEnd).size(avatar * .42f).offset(3.dp, 2.dp)) { swatch() }
            }
            Column(Modifier.weight(1f)) {
                Text(name, fontSize = 15.sp / labelScale, lineHeight = 18.sp / labelScale, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically) { Text(line, Modifier.weight(1f, fill = false), color = if (turn) Look.Accent else Look.InkSoft, fontSize = 13.sp / labelScale, lineHeight = 17.sp / labelScale, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis); if (thinking) ThinkingDots() }
            }
            right()
        }
    }
}

@Composable
private fun ThinkingDots() {
    val t by rememberInfiniteTransition().animateFloat(0f, 3f, infiniteRepeatable(tween(1100, easing = LinearEasing)))
    Canvas(Modifier.padding(start = 6.dp).size(24.dp, 12.dp)) { for (i in 0..2) { val k = ((t - i * .45f + 3f) % 3f).let { if (it < 1f) sin(it * PI.toFloat()) else 0f }; drawCircle(Look.Accent, size.height * .19f, Offset(size.width * (.2f + .3f * i), size.height * (.62f - .26f * k)), alpha = .45f + .55f * k) } }
}

// ==================== WAYS TO PLAY ====================

/** Levels against the computer, round after round against it, or two people on one phone. Every way keeps its own saved game. */
internal enum class BoardMode {
    LEVELS, ENDLESS, FRIENDS;
    fun slot(gameId: String) = if (this == FRIENDS) friendSlot(gameId) else gameId
}
private fun friendSlot(gameId: String) = "${gameId}__friends"
internal fun boardMode(gameId: String, s: TopGamesUiState) = if (s.dailyModeActive) BoardMode.LEVELS else if (friendSlot(gameId) in s.config.endlessGames) BoardMode.FRIENDS else if (gameId in s.config.endlessGames) BoardMode.ENDLESS else BoardMode.LEVELS
internal fun TopGamesStore.setFriends(gameId: String, on: Boolean) = setEndless(friendSlot(gameId), on)

/** Switches between the computer and people. Nothing is lost: the other game waits. */
@Composable
internal fun FriendsTool(modifier: Modifier, store: TopGamesStore, gameId: String, mode: BoardMode, label: String = "2 players", ready: Boolean = true) {
    val friends = mode == BoardMode.FRIENDS
    ToolTile(modifier, if (friends) Icons.Rounded.SmartToy else Icons.Rounded.Group, if (friends) "Computer" else label, ready = ready) { store.playTap(); store.setFriends(gameId, !friends) }
}

// ==================== ROUND END AND QUESTIONS ====================

/** The end of a round that is not a level: who won, the running tally, and on to the next. Put it over the board. */
@Composable
internal fun RoundCard(show: Boolean, who: Int, mood: Mood, title: String, line: String, tally: Tally?, names: Pair<String, String>, button: String = "Next round", onNext: () -> Unit) {
    val k by animateFloatAsState(if (show) 1f else 0f, spring(dampingRatio = .62f, stiffness = 360f)); if (k < .01f) return
    Surface(Modifier.padding(12.dp).widthIn(max = 320.dp).graphicsLayer { scaleX = .8f + .2f * k; scaleY = scaleX; alpha = k.coerceIn(0f, 1f) }, shape = RoundedCornerShape(28.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 16.dp, border = BorderStroke(1.dp, Look.Edge)) {
        Column(Modifier.padding(horizontal = 22.dp, vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Canvas(Modifier.size(64.dp)) { drawFace(who, center, size.width * .48f, mood) }
            Text(title, fontSize = 22.sp, lineHeight = 26.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
            Text(line, fontSize = 14.sp, lineHeight = 19.sp, color = Look.InkSoft, textAlign = TextAlign.Center)
            if (tally != null && tally.rounds > 0) Row(Modifier.padding(vertical = 4.dp).clip(CircleShape).background(Look.CreamDeep).padding(horizontal = 16.dp, vertical = 7.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${names.first} ${tally.you}", fontSize = 14.sp, fontWeight = FontWeight.Black); Text("·", color = Look.InkSoft); Text("${names.second} ${tally.they}", fontSize = 14.sp, fontWeight = FontWeight.Black)
                if (tally.draws > 0) { Text("·", color = Look.InkSoft); Text("Drawn ${tally.draws}", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Look.InkSoft) }
            }
            LookButton(button, Modifier.fillMaxWidth().padding(top = 4.dp), height = 48.dp, onClick = onNext)
        }
    }
}

/** A question over the board with a few answers; the first is the main one. Touching beside it closes it. */
@Composable
internal fun AskCard(title: String, line: String?, answers: List<Pair<String, () -> Unit>>, onClose: () -> Unit) {
    val k = remember { Animatable(0f) }; LaunchedEffect(Unit) { k.animateTo(1f, spring(dampingRatio = .7f, stiffness = 420f)) }
    androidx.compose.ui.window.Popup(alignment = Alignment.Center, onDismissRequest = onClose, properties = androidx.compose.ui.window.PopupProperties(focusable = true)) {
        Surface(Modifier.padding(20.dp).widthIn(max = 330.dp).graphicsLayer { scaleX = .85f + .15f * k.value; scaleY = scaleX; alpha = k.value.coerceIn(0f, 1f) }, shape = RoundedCornerShape(28.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 18.dp, border = BorderStroke(1.dp, Look.Edge)) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(title, fontSize = 20.sp, lineHeight = 25.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
                if (line != null) Text(line, fontSize = 14.sp, lineHeight = 20.sp, color = Look.InkSoft, textAlign = TextAlign.Center)
                answers.forEachIndexed { i, (words, act) -> LookButton(words, Modifier.fillMaxWidth().semantics { contentDescription = words }, quiet = i > 0, height = 48.dp, onClick = act) }
            }
        }
    }
}

// ==================== LAYOUT AND DUELS ====================

/**
 * Upright: [above], the board and [below] stay together in the middle, the tools at the bottom. Sideways: everything in a column beside the board.
 * [ratio] is the board's width divided by its height.
 */
@Composable
internal fun BoardTable(
    above: @Composable (Modifier, wide: Boolean) -> Unit, below: @Composable (Modifier, wide: Boolean) -> Unit, tools: @Composable (Modifier, wide: Boolean) -> Unit,
    ratio: (wide: Boolean) -> Float = { 1f }, side: androidx.compose.ui.unit.Dp = 280.dp, board: @Composable BoxScope.(wide: Boolean) -> Unit
) = BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
    val wide = maxWidth > 600.dp && maxWidth > maxHeight * 1.05f
    if (wide) GameTable(ratio, top = { m, _ -> Column(m, verticalArrangement = Arrangement.spacedBy(if (maxHeight < 420.dp) 8.dp else 14.dp)) { above(Modifier.fillMaxWidth(), true); below(Modifier.fillMaxWidth(), true) } }, tools = tools, side = side, board = board)
    else Column(Modifier.widthIn(max = 620.dp).fillMaxSize().padding(horizontal = 12.dp, vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.fillMaxWidth().weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically)) {
            above(Modifier.fillMaxWidth(), false); Box(Modifier.weight(1f, fill = false).aspectRatio(ratio(false)), contentAlignment = Alignment.Center) { board(false) }; below(Modifier.fillMaxWidth(), false)
        }
        tools(Modifier.fillMaxWidth(), false)
    }
}

/** Lets the computer choose its move away from the screen's thread. Waits until [busy] is over, and is never faster than [least] ms, so every move can be followed. */
@Composable
internal fun <T> ComputerTurn(key: Any?, on: Boolean, onThinking: (Boolean) -> Unit, busy: () -> Boolean, least: Int = 620, think: (stop: () -> Boolean) -> T, act: (T) -> Unit) = LaunchedEffect(key, on) {
    if (!on) return@LaunchedEffect
    val clock = kotlin.time.TimeSource.Monotonic.markNow(); onThinking(true)
    try {
        val choice = withContext(Dispatchers.Default) { think { !isActive } }
        delay((least + Random.nextInt(320) - clock.elapsedNow().inWholeMilliseconds).coerceAtLeast(0)); while (busy()) delay(16)
        onThinking(false); act(choice)
    } finally { onThinking(false) }
}

/** The line on a player's card in a game of two sides. Give [special] for anything the game wants to say itself. */
internal fun duelLine(special: String?, mode: BoardMode, bottom: Boolean, theirTurn: Boolean, looking: Boolean, opening: String?, level: Int, strength: Int) = special ?: when {
    theirTurn -> if (mode != BoardMode.FRIENDS && !bottom) "Thinking" else if (looking) "Looking for a hint" else "Your turn"
    mode == BoardMode.FRIENDS -> "Waiting"; bottom -> opening ?: "Waiting"; mode == BoardMode.ENDLESS -> "Strength $strength"; else -> "Level $level"
}

/**
 * Cards, tools and questions round any board for two sides. Side "first" moves first; [bottomFirst] says whether it sits at the bottom, which is you when the computer plays.
 * The game gives the words, what stands on the right of each card, and the board. [onAgain] gets the colour picked (true: the first), or with [pickSide] off the value of the answer.
 */
@Composable
internal fun DuelTable(
    game: com.topgames.core.VaultGame, state: TopGamesUiState, store: TopGamesStore, mode: BoardMode, strength: Int, names: Pair<String, String>, bottomFirst: Boolean,
    turnFirst: Boolean?, line: (first: Boolean) -> String, mood: (first: Boolean) -> Mood, thinking: Boolean, started: Boolean,
    canUndo: Boolean, onUndo: () -> Unit, canHint: Boolean, hinting: Boolean, onHint: () -> Unit, onTurn: (() -> Unit)?, pickSide: Boolean = true, askLine: String = "This game will be cleared away.", answers: List<Pair<String, Boolean>> = listOf("New game" to true), onAgain: (Boolean) -> Unit,
    ratio: (wide: Boolean) -> Float = { 1f }, swatch: ((first: Boolean) -> (DrawScope.() -> Unit))? = null, right: @Composable RowScope.(first: Boolean) -> Unit = {}, board: @Composable BoxScope.(wide: Boolean) -> Unit
) {
    val friends = mode == BoardMode.FRIENDS; var again by remember { mutableStateOf(false) }
    val card: @Composable (Modifier, Boolean, Boolean) -> Unit = { m, first, wide ->
        val bottom = first == bottomFirst; val bot = !friends && !bottom
        SeatCard(m, if (bot) computerFace(strength) else if (!friends || first) 0 else 1, if (bot) "Computer" else if (!friends) "You" else if (first) names.first else names.second, line(first), turnFirst == first, mood(first), bot && thinking, swatch?.invoke(first), face = if (wide) 46.dp else 40.dp) {
            right(first); if (bottom && !friends) LookIcon(Icons.Rounded.Replay, "Start again", plain = true, size = 40.dp, on = started) { store.playTap(); again = true }
        }
    }
    BoardTable({ m, wide -> card(m, !bottomFirst, wide) }, { m, wide -> card(m, bottomFirst, wide) }, { m, wide ->
        ToolGrid(m, wide,
            { ToolTile(it, Icons.AutoMirrored.Rounded.Undo, "Undo", ready = canUndo, onClick = onUndo) },
            { if (onTurn != null && friends) ToolTile(it, Icons.Rounded.SwapVert, "Turn", onClick = onTurn) else ToolTile(it, Icons.Rounded.Lightbulb, "Hint", active = hinting, ready = canHint, onClick = onHint) },
            { if (!state.dailyModeActive) FriendsTool(it, store, game.id, mode) },
            { if (friends) ToolTile(it, Icons.Rounded.Replay, "New game", ready = started) { store.playTap(); again = true } else if (!state.dailyModeActive) EndlessTool(it, store, game.id, mode == BoardMode.ENDLESS) })
    }, ratio, board = board)
    if (again) {
        val go = { first: Boolean -> again = false; onAgain(first) }
        if (friends || !pickSide) AskCard("Start a new game?", askLine, answers.map { (words, v) -> words to { go(v) } } + ("Keep playing" to { again = false })) { again = false }
        else AskCard("Start again?", "Which colour would you like? ${names.first} moves first.", listOf("Play ${names.first.lowercase()}" to { go(true) }, "Play ${names.second.lowercase()}" to { go(false) }, "Keep playing" to { again = false })) { again = false }
    }
}

/** The end of a round for a game of two sides. [winnerFirst] is null for a draw. */
@Composable
internal fun DuelRound(show: Boolean, mode: BoardMode, strength: Int, names: Pair<String, String>, bottomFirst: Boolean, winnerFirst: Boolean?, line: String, tally: Tally, onNext: () -> Unit) {
    val friends = mode == BoardMode.FRIENDS; val you = winnerFirst == bottomFirst
    RoundCard(show, if (friends) (if (winnerFirst == false) 1 else 0) else if (winnerFirst != null && !you) computerFace(strength) else 0, Mood.HAPPY,
        when { winnerFirst == null -> "A draw"; friends -> "${if (winnerFirst) names.first else names.second} wins!"; you -> "You win!"; else -> "The computer wins" }, line,
        if (mode == BoardMode.LEVELS) null else tally, if (friends) (if (bottomFirst) names else names.second to names.first) else "You" to "Computer", if (mode == BoardMode.LEVELS) "Play again" else "Next round", onNext)
}

// ==================== MOVING ====================

/** Where a piece is on its way from [a] to [b], and how high it is lifted (0..1): up, across, down. */
internal fun liftAt(k: Float) = sin(k.coerceIn(0f, 1f) * PI.toFloat()).let { it * (2 - it) }
internal fun boardGlide(a: Offset, b: Offset, k: Float): Offset { val t = k.coerceIn(0f, 1f); return a + (b - a) * (t * t * (3 - 2 * t)) }
/** Hops along a path of places: [k] runs from 0 to path.size - 1. Gives the place and the height of the hop, 0..1. */
internal fun hopAt(path: List<Offset>, k: Float): Pair<Offset, Float> { if (path.size < 2) return (path.firstOrNull() ?: Offset.Zero) to 0f; val i = k.toInt().coerceIn(0, path.size - 2); val f = (k - i).coerceIn(0f, 1f); return boardGlide(path[i], path[i + 1], f) to 4 * f * (1 - f) }
