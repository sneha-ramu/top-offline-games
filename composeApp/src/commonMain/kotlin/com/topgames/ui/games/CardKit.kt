package com.topgames.ui.games

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.games.Card
import com.topgames.ui.GoalBar
import com.topgames.ui.Look
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/*
 * THE CARD TABLE. Everything a card game needs, in the order you need it.
 *
 * 1. Cards (core/games/Cards.kt): `Cards.deck()`, `Cards.shuffled(deck, seed)`, `Card.rank / suit / red / words`. A Card saves as a number;
 *    `Cards.pack(list)` turns a pile into a short text for undo histories. Every card on the table has its own id, also with several packs.
 * 2. Pictures: `val art = rememberCardArt(widthInPixels, CardPrint.BIG or CLASSIC, CardBack.ROYAL / GARNET / FERN / NIGHT)`. Each face is painted
 *    once and then only copied. BIG shows rank and suit in the top 27 % (solitaires, downward fans); CLASSIC has both corners (hands, blackjack).
 * 3. The table: `Baize(BaizeColour.GREEN, Modifier.fillMaxSize())` behind everything: cloth, wooden rim, light and dark. `BaizeRim` is the rim's width.
 *    `drawSlot(at, art) { glyph }` marks an empty place.
 * 4. Moving cards: keep one `val motion = remember { CardMotion() }`. Say where each card belongs with `motion.settle(list of Placed, cardWidth)`; cards fly
 *    there by themselves (spring, tilt, growing shadow), turn over when `up` changes, and can be caught again in mid-air. `motion.put` jumps without flying.
 *    `wait` in Placed delays a card (dealing: i * .03f), `bend` makes it fly in a bow. `motion.cascade(...)` lets won cards jump off the table.
 *    Put `CardLayer(motion, art, Modifier.fillMaxSize())` over the table. It draws everything and runs frames only while something moves.
 *    For a single card without motion use `drawCard(art, card, at, turn, lift, tilt)`; guides and covers get their cards from `artFor(width, ink)`.
 * 5. Solitaires with piles: describe the piles with [Pile], give them to [PatienceTable], answer four questions (what can be picked up, where may it go, what does
 *    a move do, what does a tap do). Dragging, aiming, springs, mouse and hints are done for you. See KlondikeGame.kt.
 * 6. Page layout: `CardRoom(top, tools) { wide -> table }` gives the table all the room there is, upright, sideways and on computers; `SlimGoal` is a low goal card.
 * 7. Sounds: store.playCardSlide() when a card leaves a pile, playCardSnap() when it lands or turns, playCardRiffle() for a new deal.
 */

@Composable
internal fun rememberCardArt(width: Int, print: CardPrint, back: CardBack): CardArt {
    val ink = rememberTextMeasurer(0); val d = LocalDensity.current
    val art = remember(width, print, back, d) { CardArt(width.coerceAtLeast(8), d, ink, print, back) }
    // The rest of the pack is printed quietly, one face a frame.
    LaunchedEffect(art) { var more = true; while (more) withFrameNanos { more = art.warm() } }
    return art
}

private val Printed = LinkedHashMap<String, CardArt>()

/** Cards for guides and covers, where nothing can be remembered: the last few sizes are kept. */
internal fun DrawScope.artFor(width: Float, ink: TextMeasurer, print: CardPrint = CardPrint.BIG, back: CardBack = CardBack.ROYAL): CardArt {
    val w = width.roundToInt().coerceAtLeast(8); val key = "$w $print $back $density $fontScale"
    Printed.remove(key)?.let { Printed[key] = it; return it }
    while (Printed.size >= 10) Printed.remove(Printed.keys.first())
    return CardArt(w, Density(density, fontScale), ink, print, back).also { Printed[key] = it }
}

// ==================== ONE CARD ====================

private fun DrawScope.image(b: ImageBitmap, w: Float, h: Float, alpha: Float = 1f) = drawImage(b, IntOffset.Zero, IntSize(b.width, b.height), IntOffset((-w / 2).roundToInt(), (-h / 2).roundToInt()), IntSize(w.roundToInt(), h.roundToInt()), alpha)

/**
 * One card with its upper left corner at [at]. [turn] 0 shows the back, 1 the front, between them it really turns in space. [lift] 0..1 raises it off the
 * table: larger, with a wider and softer shadow. [tilt] in degrees. [dim] 0..1 shades a card that can't be used.
 */
internal fun DrawScope.drawCard(art: CardArt, card: Card?, at: Offset, turn: Float = 1f, lift: Float = 0f, tilt: Float = 0f, dim: Float = 0f, scale: Float = 1f, picture: ImageBitmap? = null) {
    val w = art.w.toFloat(); val h = art.h.toFloat(); val still = turn <= 0f || turn >= 1f
    val angle = (1f - turn.coerceIn(0f, 1f)) * PI.toFloat(); val front = angle < PI.toFloat() / 2; val a = if (front) angle else angle - PI.toFloat()
    val up = lift + if (still) 0f else sin(angle) * .55f
    val k = scale * (1f + .055f * up); val cx = at.x + w / 2; val cy = at.y + h / 2 - up * w * .03f
    withTransform({ translate(cx, cy + w * (.018f + .085f * up)); if (tilt != 0f) rotate(tilt, Offset.Zero) }) {
        val soft = w * (.035f + .105f * up) * 2; val kx = if (still) 1f else abs(cos(a)).coerceAtLeast(.05f)
        image(art.shadow, (w * kx + soft) * k, (h + soft) * k, .62f - .22f * up.coerceAtMost(1f))
    }
    val show = picture ?: if (front && card != null) art.face(card) else art.backImage
    withTransform({
        translate(cx, cy); if (tilt != 0f) rotate(tilt, Offset.Zero); if (k != 1f) scale(k, k, Offset.Zero)
        if (!still) transform(Matrix().also { it.values[0] = cos(a); it.values[3] = sin(a) * .62f / w })
    }) {
        image(show, w, h)
        val shade = dim * .42f + if (still) 0f else abs(sin(a)) * .34f
        if (shade > .01f) drawRoundRect(Color(0xFF10131C).copy(alpha = shade), Offset(-w / 2, -h / 2), Size(w, h), CornerRadius(art.round))
    }
}

/** A light frame round a card, for hints and places a card may go. */
internal fun DrawScope.drawCardGlow(art: CardArt, at: Offset, strength: Float, color: Color = Color(0xFFFFE27A), height: Float = art.h.toFloat()) {
    if (strength <= .01f) return
    val w = art.w.toFloat(); for (i in 0..3) { val g = w * (.020f + .030f * i); drawRoundRect(color.copy(alpha = strength * (.95f - i * .27f).coerceAtLeast(.10f)), at - Offset(g, g), Size(w + 2 * g, height + 2 * g), CornerRadius(art.round + g), style = Stroke(w * .036f)) }
}

/** The dent in the cloth where a pile belongs. [glyph] is drawn into it, round its middle. */
internal fun DrawScope.drawSlot(at: Offset, art: CardArt, glyph: DrawScope.(Offset) -> Unit = {}) {
    val w = art.w.toFloat(); val h = art.h.toFloat(); val r = CornerRadius(art.round)
    drawRoundRect(Color.Black.copy(alpha = .17f), at, Size(w, h), r)
    drawRoundRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = .30f), Color.Transparent), at.y, at.y + h * .22f), at, Size(w, h), r)
    drawRoundRect(Color.White.copy(alpha = .34f), at, Size(w, h), r, style = Stroke((w * .022f).coerceAtLeast(1f)))
    glyph(at + Offset(w / 2, h / 2))
}

/** A round arrow: turn the waste over and start again. */
internal fun DrawScope.drawRecycle(c: Offset, r: Float, color: Color = Color.White.copy(alpha = .60f)) {
    drawArc(color, -60f, 290f, false, c - Offset(r, r), Size(r * 2, r * 2), style = Stroke(r * .24f, cap = StrokeCap.Round))
    val a = -60f * PI.toFloat() / 180f; val p = c + Offset(cos(a) * r, sin(a) * r)
    drawPath(Path().apply { moveTo(p.x - r * .52f, p.y - r * .42f); lineTo(p.x + r * .34f, p.y - r * .34f); lineTo(p.x - r * .08f, p.y + r * .42f); close() }, color)
}

// ==================== MOTION ====================

/** Where a card belongs. [size] 2 shows it twice as large round the same middle. Higher [z] lies on top. [wait] seconds before it starts; [bend] -1..1 makes it fly in a bow. */
internal class Placed(val card: Card, val at: Offset, val up: Boolean, val z: Int, val wait: Float = 0f, val bend: Float = 0f, val turnWait: Float = .05f, val tilt: Float = 0f, val dim: Boolean = false, val size: Float = 1f)

/** Delays and bows for one change of the table, see [CardMotion.next]. */
internal class Flight(val bend: Float = 0f, val wait: (Card) -> Float = { 0f })

/** Every card's place, speed, side and height. Positions are upper left corners in pixels. */
@Stable
internal class CardMotion {
    private class One(val card: Card) {
        var x = 0f; var y = 0f; var vx = 0f; var vy = 0f; var tx = 0f; var ty = 0f; var wait = 0f; var bend = 0f
        var turn = 1f; var turnTo = 1f; var turnWait = 0f; var lift = 0f; var z = 0; var nextZ = 0; var flying = false; var held = false
        var rest = 0f; var dim = 0f; var dimTo = 0f; var ball = false; var spin = 0f; var tilt = 0f; var gone = false; var arrive = false; var size = 1f; var sizeTo = 1f
    }
    private val all = LinkedHashMap<Int, One>()
    private var order: List<One> = emptyList(); private var w = 100f
    /** True while anything moves. */
    var on by mutableStateOf(false); private set
    internal var frame by mutableStateOf(0L)
    /** Called when a card that flew reaches its place; once when several arrive together. */
    var landed: (Card) -> Unit = {}
    private var floor = 0f; private var right = 0f
    /** How the next change of the table should fly, such as dealing one by one. Set it just before changing the game; it is used once. */
    var next: Flight? = null
    /** Stiffness of the flight: 1 is brisk, .6 is slow and stately. */
    var pace = 1f

    fun has(card: Card) = card.id in all
    fun at(card: Card): Offset? = all[card.id]?.let { Offset(it.x, it.y) }
    fun clear() { all.clear(); order = emptyList(); wake() }
    private fun wake() { on = true; frame++ }

    /** Puts a card somewhere at once, for example all cards on the stock before dealing. */
    fun put(card: Card, at: Offset, up: Boolean, z: Int = 0) { all.getOrPut(card.id) { One(card) }.apply { x = at.x; y = at.y; tx = at.x; ty = at.y; vx = 0f; vy = 0f; turn = if (up) 1f else 0f; turnTo = turn; wait = 0f; this.z = z; nextZ = z; flying = false; held = false; ball = false; gone = false; lift = 0f; tilt = 0f }; wake() }

    /** Tells every card where it belongs. New cards appear in place; cards no longer named disappear. [jump] moves without flying (first picture, turned phone). */
    fun settle(places: List<Placed>, width: Float, jump: Boolean = false) {
        w = width; val named = HashSet<Int>(places.size * 2)
        for (p in places) {
            named += p.card.id; val fresh = p.card.id !in all; val c = all.getOrPut(p.card.id) { One(p.card) }
            c.sizeTo = p.size; c.rest = p.tilt; c.dimTo = if (p.dim) 1f else 0f; c.gone = false
            if (jump || fresh) { c.x = p.at.x; c.y = p.at.y; c.tx = c.x; c.ty = c.y; c.vx = 0f; c.vy = 0f; c.turn = if (p.up) 1f else 0f; c.turnTo = c.turn; c.z = p.z; c.nextZ = p.z; c.wait = 0f; c.flying = false; c.ball = false; c.held = false; c.tilt = p.tilt; c.lift = 0f; c.dim = c.dimTo; c.size = p.size; continue }
            if (p.up != (c.turnTo > .5f)) { c.turnTo = if (p.up) 1f else 0f; c.turnWait = p.wait + p.turnWait }
            c.ball = false; c.held = false
            val same = abs(c.tx - p.at.x) < .5f && abs(c.ty - p.at.y) < .5f
            if (same && (c.flying || c.wait > 0f)) c.nextZ = p.z // already on its way
            else if (!same || abs(c.x - p.at.x) > .5f || abs(c.y - p.at.y) > .5f) { c.tx = p.at.x; c.ty = p.at.y; c.wait = p.wait; c.bend = p.bend; c.nextZ = p.z; if (p.wait <= 0f) go(c) } else { c.nextZ = p.z; c.z = p.z }
        }
        all.keys.retainAll(named); sort(); wake()
    }
    private fun go(c: One) {
        c.wait = 0f; c.flying = true; c.arrive = (abs(c.tx - c.x) + abs(c.ty - c.y)) > w * .5f
        if (c.bend != 0f) { val dx = c.tx - c.x; val dy = c.ty - c.y; c.vx += -dy * c.bend * 9f; c.vy += dx * c.bend * 9f; c.bend = 0f }
    }
    private fun sort() { order = all.values.sortedBy { if (it.held) it.nextZ + 20_000 else if (it.flying || it.ball) it.nextZ + 10_000 else it.z } }

    /** Takes cards into the hand: they rise at once and then follow [follow]. */
    fun grab(cards: List<Card>) { cards.forEachIndexed { i, k -> all[k.id]?.let { it.held = true; it.flying = false; it.wait = 0f; it.nextZ = i; it.vx = 0f; it.vy = 0f } }; sort(); wake() }
    /** Held cards lie exactly at their resting place plus [by], [gap] under each other. */
    fun follow(cards: List<Card>, from: Offset, gap: Offset) { cards.forEachIndexed { i, k -> all[k.id]?.let { c -> val nx = from.x + gap.x * i; c.vx = c.vx * .6f + (nx - c.x) * 18f; c.x = nx; c.y = from.y + gap.y * i } }; wake() }
    /** Lets go without a new place: they fly home. */
    fun release(cards: List<Card>) { cards.forEach { k -> all[k.id]?.let { it.held = false; it.vx = 0f; it.nextZ = it.z; go(it); it.arrive = false } }; sort(); wake() }
    /** A quick shake of the head: this card can't go anywhere. */
    fun shake(cards: List<Card>) { cards.forEach { k -> all[k.id]?.let { it.vx += w * 9f; it.nextZ = it.z; it.flying = true; it.arrive = false; it.held = false } }; sort(); wake() }

    /** The won game: cards jump off one after the other and bounce away over the table. */
    fun cascade(cards: List<Card>, area: Size, seed: Int = 1) {
        val r = Random(seed); floor = area.height; right = area.width
        cards.forEachIndexed { i, k -> all[k.id]?.let { it.ball = true; it.wait = i * .035f; it.nextZ = i; it.vx = (if (r.nextBoolean()) 1 else -1) * w * (1.6f + r.nextFloat() * 4.2f); it.vy = -w * (3f + r.nextFloat() * 6f); it.spin = (r.nextFloat() - .5f) * 130f } }
        sort(); wake()
    }

    internal fun step(dt: Float) {
        var busy = false; var resort = false; val parts = (dt / .008f).toInt().coerceIn(1, 6); val h = dt / parts
        val om = 17.5f * pace; val k = om * om; val damp = 2f * .80f * om; var hit: Card? = null
        for (c in all.values) {
            if (abs(c.dim - c.dimTo) > .01f) { c.dim += (c.dimTo - c.dim) * (dt * 10f).coerceAtMost(1f); busy = true } else c.dim = c.dimTo
            if (c.turn != c.turnTo) { busy = true; if (c.turnWait > 0f) c.turnWait -= dt else { val s = dt / .28f * pace; c.turn = if (c.turnTo > c.turn) (c.turn + s).coerceAtMost(1f) else (c.turn - s).coerceAtLeast(0f) } }
            if (c.size != c.sizeTo && c.wait <= 0f) { busy = true; c.size = if (abs(c.size - c.sizeTo) < .004f) c.sizeTo else c.size + (c.sizeTo - c.size) * (dt * 11f * pace).coerceAtMost(1f) }
            if (c.held) { c.vx *= .82f; c.lift += (1f - c.lift) * (dt * 16f).coerceAtMost(1f); c.tilt += ((c.vx / w * .55f).coerceIn(-9f, 9f) - c.tilt) * (dt * 14f).coerceAtMost(1f); if (c.lift < .995f || abs(c.vx) > 2f || abs(c.tilt) > .05f) busy = true; continue }
            if (c.wait > 0f) { busy = true; c.wait -= dt; if (c.wait <= 0f && !c.ball) { go(c); resort = true }; continue }
            if (c.ball) {
                if (c.gone) continue
                busy = true; c.vy += w * 34f * dt; c.x += c.vx * dt; c.y += c.vy * dt; c.tilt += c.spin * dt; c.lift = .5f
                if (c.y > floor - w * CARD_RATIO && c.vy > 0f) { c.y = floor - w * CARD_RATIO; c.vy *= -.72f; c.spin *= .8f }
                if (c.x < -w * 1.6f || c.x > right + w * .6f) c.gone = true
                continue
            }
            if (c.flying) {
                busy = true
                repeat(parts) { c.vx += (k * (c.tx - c.x) - damp * c.vx) * h; c.vy += (k * (c.ty - c.y) - damp * c.vy) * h; c.x += c.vx * h; c.y += c.vy * h }
                val far = maxOf(abs(c.tx - c.x), abs(c.ty - c.y)); if (c.arrive && far < w * .10f) { c.arrive = false; hit = c.card }
                c.lift += ((far / (w * .7f)).coerceAtMost(.85f) - c.lift) * (dt * 18f).coerceAtMost(1f); c.tilt += (c.rest + (c.vx / w * .9f).coerceIn(-11f, 11f) - c.tilt) * (dt * 20f).coerceAtMost(1f)
                if (far < .4f && abs(c.vx) + abs(c.vy) < 14f) { c.x = c.tx; c.y = c.ty; c.vx = 0f; c.vy = 0f; c.flying = false; c.z = c.nextZ; resort = true }
            } else { if (abs(c.lift) > .004f || abs(c.tilt - c.rest) > .04f) { busy = true; c.lift += -c.lift * (dt * 18f).coerceAtMost(1f); c.tilt += (c.rest - c.tilt) * (dt * 18f).coerceAtMost(1f) } else { c.lift = 0f; c.tilt = c.rest } }
        }
        if (resort) sort(); hit?.let { landed(it) }
        if (!busy) on = false
    }

    /** Draws all cards; [over] can add to one, for example a glow. */
    internal fun draw(d: DrawScope, art: CardArt, picture: ((Card) -> ImageBitmap)?, big: CardArt?, under: DrawScope.(Card, Offset) -> Unit) = with(d) {
        for ((i, c) in order.withIndex()) {
            if (c.gone) continue
            // In a pack only the top card can be seen; drawing the rest would only pile up shadows.
            if (!c.flying && !c.held && !c.ball && c.turn == c.turnTo) { val n = order.getOrNull(i + 1); if (n != null && !n.flying && !n.held && !n.ball && n.wait <= 0f && n.tilt == c.tilt && abs(n.x - c.x) < 1f && abs(n.y - c.y) < 1f) continue }
            val p = if (c.flying || c.held || c.ball) Offset(c.x, c.y) else Offset(c.x.roundToInt().toFloat(), c.y.roundToInt().toFloat()); under(c.card, p)
            val show = if (c.turn > .5f) picture?.invoke(c.card) ?: if (big != null && c.size > 1.15f) big.face(c.card) else null else if (big != null && c.size > 1.15f) big.backImage else null
            drawCard(art, c.card, p, ease(c.turn), c.lift, c.tilt, c.dim, c.size, show)
        }
    }
    private fun ease(t: Float) = t * t * (3 - 2 * t)
}

/** How a pack of face-down cards shows its thickness: a hair's breadth every few cards. */
internal fun packStep(i: Int, cardW: Int, every: Int = 5): Offset = Offset(-1f, -1f) * ((i / every) * cardW * .018f).roundToInt().toFloat()

/** Draws the cards of [motion] and keeps them moving. [big]: the same cards printed larger, for those shown larger than the others. [picture] swaps in an own face (other games than 52 cards). [under] draws beneath a card, such as a glow. */
@Composable
internal fun CardLayer(motion: CardMotion, art: CardArt, modifier: Modifier = Modifier, picture: ((Card) -> ImageBitmap)? = null, big: CardArt? = null, under: DrawScope.(Card, Offset) -> Unit = { _, _ -> }) {
    LaunchedEffect(motion, motion.on) {
        if (!motion.on) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (motion.on) withFrameNanos { now -> motion.step(((now - last) / 1e9f).coerceIn(0f, .05f)); last = now; motion.frame = now }
    }
    Canvas(modifier) { motion.frame; motion.draw(this, art, picture, big, under) }
}

// ==================== THE TABLE ====================

internal enum class BaizeColour(val day: Pair<Color, Color>, val night: Pair<Color, Color>) {
    GREEN(Color(0xFF35A874) to Color(0xFF15704A), Color(0xFF1C6A4B) to Color(0xFF093324)),
    BLUE(Color(0xFF3F93C6) to Color(0xFF1B5788), Color(0xFF225684) to Color(0xFF0C2642)),
    TEAL(Color(0xFF2FA3A0) to Color(0xFF10605F), Color(0xFF1B6464) to Color(0xFF0A2E33)),
    PLUM(Color(0xFF8E5BB0) to Color(0xFF532A78), Color(0xFF553377) to Color(0xFF231239))
}

internal val BaizeRim = 8.dp

/** Cloth stretched in a wooden frame, lit from the upper left. [mark]: where (0..1) the woven emblem lies, or null for plain cloth. */
@Composable
internal fun Baize(colour: BaizeColour, modifier: Modifier = Modifier, rim: Dp = BaizeRim, mark: Offset? = Offset(.5f, .74f)) {
    val dark = Look.dark
    Spacer(modifier.drawWithCache {
        val r = rim.toPx(); val round = 20.dp.toPx(); val (lit, deep) = if (dark) colour.night else colour.day
        val woodA = if (dark) Color(0xFF7A4A2B) else Color(0xFFC08350); val woodB = if (dark) Color(0xFF3B2013) else Color(0xFF7C4526)
        val rng = Random(3); val n = 96
        // Felt: thousands of tiny light and dark fibres in one small tile.
        val tile = ImageBitmap(n, n).also { b -> val c = Canvas(b); val p = Paint(); repeat(1500) { p.color = (if (it % 2 == 0) Color.White else Color.Black).copy(alpha = .025f + rng.nextFloat() * .045f); p.strokeWidth = 1f; val x = rng.nextFloat() * n; val y = rng.nextFloat() * n; val a = rng.nextFloat() * 3.14f; c.drawLine(Offset(x, y), Offset(x + cos(a) * 2.6f, y + sin(a) * 2.6f), p) } }
        val felt = ShaderBrush(ImageShader(tile, TileMode.Repeated, TileMode.Repeated))
        val grain = List((size.height / 5.dp.toPx()).toInt().coerceIn(8, 160)) { Triple(rng.nextFloat() * size.height, rng.nextFloat(), rng.nextFloat()) }
        val wood = Brush.linearGradient(listOf(woodA, woodB, lerp(woodA, woodB, .35f), woodB), Offset.Zero, Offset(size.width, size.height))
        val cloth = com.topgames.ui.SafeBrush.radialGradient(listOf(lit, lerp(lit, deep, .55f), deep), Offset(size.width * .42f, size.height * .30f), size.maxDimension * .78f)
        onDrawBehind {
            for (i in 0..4) drawRoundRect(Color.Black.copy(alpha = .07f), Offset(-i * 1.dp.toPx(), i * 1.2.dp.toPx()), Size(size.width + 2 * i * 1.dp.toPx(), size.height + i * .8f.dp.toPx()), CornerRadius(round + i * 1.dp.toPx()))
            drawRoundRect(wood, size = size, cornerRadius = CornerRadius(round))
            for ((y, a, b) in grain) { val long = size.height * (.06f + .18f * a); val x = if (b < .5f) b * 2 * r else size.width - (b - .5f) * 2 * r; drawLine(Color.Black.copy(alpha = .05f + .10f * a), Offset(x, (y - long).coerceAtLeast(round * .6f)), Offset(x, (y + long).coerceAtMost(size.height - round * .6f)), 1f) }
            for ((y, a, b) in grain.take(40)) { val x = y / size.height * size.width; val long = size.width * (.08f + .2f * a); val yy = if (b < .5f) b * 2 * r else size.height - (b - .5f) * 2 * r; drawLine(Color.Black.copy(alpha = .05f + .10f * a), Offset((x - long).coerceAtLeast(round * .6f), yy), Offset((x + long).coerceAtMost(size.width - round * .6f), yy), 1f) }
            val fine = 1.dp.toPx(); drawRoundRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = if (dark) .28f else .55f), Color.Transparent, Color.Black.copy(alpha = .25f))), Offset(fine / 2, fine / 2), Size(size.width - fine, size.height - fine), CornerRadius(round), style = Stroke(fine))
            val o = Offset(r, r); val s = Size(size.width - 2 * r, size.height - 2 * r); val inner = CornerRadius(round - r * .55f)
            drawRoundRect(Color(0xFF1B0F08), o - Offset(fine, fine), Size(s.width + 2 * fine, s.height + 2 * fine), inner)
            drawRoundRect(cloth, o, s, inner); drawRoundRect(felt, o, s, inner)
            if (mark != null) emblem(o + Offset(s.width * mark.x, s.height * mark.y), minOf(s.width, s.height) * .17f, if (dark) Color.White.copy(alpha = .055f) else Color(0xFF04301F).copy(alpha = .10f))
            // The rim throws a soft shadow on the cloth, stronger from the lit side.
            for (i in 0..6) drawRoundRect(Color.Black.copy(alpha = .085f - i * .011f), o + Offset(i * fine * .8f, i * fine * .9f), Size(s.width - i * fine * 1.3f, s.height - i * fine * 1.4f), inner, style = Stroke(fine * 1.6f))
            drawRoundRect(Color.White.copy(alpha = if (dark) .07f else .16f), o + Offset(5.dp.toPx(), 5.dp.toPx()), Size(s.width - 10.dp.toPx(), s.height - 10.dp.toPx()), CornerRadius(round - r * .55f - 4.dp.toPx()), style = Stroke(fine))
        }
    })
}

/** The four suits in a ring, woven into the cloth. */
private fun DrawScope.emblem(c: Offset, r: Float, color: Color) {
    val line = Stroke(r * .022f); drawCircle(color, r, c, style = line); drawCircle(color, r * .92f, c, style = line); drawCircle(color, r * .30f, c, style = line)
    for (i in 0..3) withTransform({ rotate(i * 90f, c) }) { drawPath(Path().apply { addPath(SuitShapes[i]); transform(Matrix().also { m -> m.translate(c.x, c.y - r * .60f); m.scale(r * .0042f, r * .0042f) }) }, color) }
    for (i in 0..3) withTransform({ rotate(45f + i * 90f, c) }) { drawOval(color, Offset(c.x - r * .045f, c.y - r * .80f), Size(r * .09f, r * .38f)); drawCircle(color, r * .035f, Offset(c.x, c.y - r * .36f)) }
}

// ==================== PAGE LAYOUT ====================

/** Upright: a low goal card, the table with all the room that is left, the tools. Sideways and on a computer: goal and tools in a narrow column beside the table. */
@Composable
internal fun CardRoom(
    top: @Composable (Modifier, Boolean) -> Unit, tools: @Composable (Modifier, Boolean) -> Unit, side: Dp = 232.dp, most: Float = 1.75f,
    table: @Composable BoxScope.(wide: Boolean) -> Unit
) = BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
    if (maxWidth > 600.dp && maxWidth > maxHeight * 1.05f) {
        val compact = maxHeight < 320.dp && LocalDensity.current.fontScale >= 1.25f
        val column = if (compact) minOf(side + 40.dp, maxWidth * .40f) else minOf(side, maxWidth * .27f)
        val h = (maxHeight - 16.dp).coerceAtMost(900.dp)
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.width(column).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 10.dp)) {
                top(Modifier.fillMaxWidth(), true)
                tools(Modifier.fillMaxWidth(), true)
            }
            Box(Modifier.height(h).weight(1f, fill = false).widthIn(max = h * most).fillMaxWidth(), contentAlignment = Alignment.Center) { table(true) }
        }
    } else Column(Modifier.widthIn(max = 760.dp).fillMaxSize().padding(bottom = 8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        top(Modifier.fillMaxWidth().padding(horizontal = 10.dp), false)
        Box(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 4.dp), contentAlignment = Alignment.Center) { table(false) }
        tools(Modifier.fillMaxWidth().padding(horizontal = 10.dp), false)
    }
}

/** Keep the objective readable when larger text leaves little room beside the counters. */
@Composable
internal fun SlimGoal(modifier: Modifier, title: String, progress: Float?, figures: List<Pair<String, String>>, wide: Boolean, below: (@Composable () -> Unit)? = null) =
    Surface(modifier, shape = RoundedCornerShape(20.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 6.dp) {
        val numbers: @Composable (Modifier) -> Unit = { m -> for ((word, n) in figures) Column(m, horizontalAlignment = Alignment.CenterHorizontally) { Text(n, fontSize = 18.sp, lineHeight = 21.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false); Text(word, fontSize = 12.sp, lineHeight = 14.sp, color = Look.InkSoft, maxLines = 1, softWrap = false) } }
        Column {
            val largeType = LocalDensity.current.fontScale >= 1.25f
            if (wide || (largeType && figures.isNotEmpty())) {
                Column(
                    Modifier.padding(horizontal = 14.dp, vertical = if (wide) 14.dp else 6.dp),
                    verticalArrangement = Arrangement.spacedBy(if (wide) 8.dp else 4.dp)
                ) {
                    Text(title, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Black,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (progress != null) GoalBar(progress)
                    if (figures.isNotEmpty()) Row { numbers(Modifier.weight(1f)) }
                }
            } else Row(
                Modifier.heightIn(min = 50.dp).padding(horizontal = 14.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(title, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Black,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (progress != null) GoalBar(progress)
                }
                numbers(Modifier)
            }
            below?.invoke()
        }
    }

// ==================== SOLITAIRE TABLE ====================

/**
 * One pile on the table. [at] is its first card's upper left corner; card number i lies at `at + step(i)`. [up] tells which cards show their face.
 * [slot] is what the empty place shows. [tall] stretches the area that takes a dropped card downwards.
 */
internal class Pile(val key: Int, val at: Offset, val cards: List<Card>, val up: (Int) -> Boolean = { true }, val slot: (DrawScope.(Offset) -> Unit)? = {}, val tall: Float = 0f, val layer: Int = 0, val tilt: Float = 0f, val dim: (Int) -> Boolean = { false }, val step: (Int) -> Offset = { Offset.Zero })

/** All piles for one size of table. */
internal class CardPlan(val cardW: Int, val piles: List<Pile>) {
    val cardH = (cardW * CARD_RATIO).roundToInt()
    fun spot(p: Pile, i: Int) = p.at + p.step(i)
    fun places(wait: (Card) -> Float = { 0f }, bend: Float = 0f): List<Placed> { var z = 0; return piles.sortedBy { it.layer }.flatMap { p -> p.cards.mapIndexed { i, c -> Placed(c, spot(p, i), p.up(i), z++, wait(c), bend, tilt = p.tilt, dim = p.dim(i)) } } }
    /** The topmost card (or empty pile, index -1) under a finger. */
    fun find(at: Offset, slack: Float): Pair<Pile, Int>? {
        for (grow in listOf(0f, slack)) for (p in piles.sortedByDescending { it.layer }) {
            for (i in p.cards.indices.reversed()) if (Rect(spot(p, i), Size(cardW.toFloat(), cardH.toFloat())).inflate(grow).contains(at)) return p to i
            if (p.cards.isEmpty() && p.slot != null && Rect(p.at, Size(cardW.toFloat(), cardH.toFloat())).inflate(grow).contains(at)) return p to -1
        }
        return null
    }
}

/** A hint on show: cards that glow, and the pile they could go to. */
internal class CardHint(val cards: Set<Card>, val to: Int?)

/**
 * The table for solitaires. [plan] lays out the piles for a table of the given size and is asked again whenever [game] (its whole state) changes.
 * [pick]: how many cards come along when card i of a pile is touched (0: it can't be moved). [drop]: may the cards from there go to pile `to`?
 * [move] and [tap] change the game; the cards then fly to their new places by themselves. [cloth] replaces the green baize with a table of the game's own.
 */
@Composable
internal fun PatienceTable(
    game: Any, plan: (Size, Density) -> CardPlan, motion: CardMotion, print: CardPrint, back: CardBack, baize: BaizeColour, words: String,
    pick: (Pile, Int) -> Int, drop: (Pile, Int, Pile) -> Boolean, move: (Pile, Int, Pile) -> Unit, tap: (Pile, Int) -> Unit,
    hint: CardHint? = null, locked: Boolean = false, touched: () -> Unit = {}, missed: () -> Unit = {}, keys: (Key) -> Boolean = { false },
    entrance: ((CardPlan) -> Unit)? = null, picture: ((CardArt, Card) -> ImageBitmap)? = null, mark: Offset? = Offset(.5f, .74f), paint: DrawScope.(CardPlan, CardArt) -> Unit = { _, _ -> },
    cloth: (@Composable BoxScope.(CardPlan) -> Unit)? = null
) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val area = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat()); val density = LocalDensity.current
    val now = remember(game, area, density) { plan(area, density) }; val art = rememberCardArt(now.cardW, print, back)
    val latest by rememberUpdatedState(now); val off by rememberUpdatedState(locked)
    val onPick by rememberUpdatedState(pick); val onDrop by rememberUpdatedState(drop); val onMove by rememberUpdatedState(move); val onTap by rememberUpdatedState(tap); val onTouch by rememberUpdatedState(touched); val onMiss by rememberUpdatedState(missed)
    val shown = remember(motion) { arrayOfNulls<Any>(2) }; var aim by remember { mutableStateOf<Int?>(null) }
    val focus = remember { FocusRequester() }; val press by rememberUpdatedState(keys)
    // Runs after every change of the game: whatever moved, flies.
    SideEffect {
        if (shown[0] !== now) {
            val first = shown[0] == null; val f = motion.next ?: Flight(); motion.next = null
            if (first || shown[1] != area) { motion.settle(now.places(), now.cardW.toFloat(), jump = true); if (first) entrance?.invoke(now) } else motion.settle(now.places(f.wait, f.bend), now.cardW.toFloat())
            shown[0] = now; shown[1] = area
        }
    }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val glow = if (hint != null) rememberInfiniteTransition().animateFloat(.35f, 1f, infiniteRepeatable(tween(520, easing = LinearEasing), RepeatMode.Reverse)) else null
    if (cloth != null) cloth(now) else Baize(baize, Modifier.fillMaxSize(), mark = mark)
    Box(
        Modifier.fillMaxSize().semantics { contentDescription = words }.focusRequester(focus).onKeyEvent { it.type == KeyEventType.KeyDown && press(it.key) }.focusable()
            .pointerInput(motion) {
                awaitEachGesture {
                    val down = awaitFirstDown(); if (off) return@awaitEachGesture
                    val p0 = latest; val (pile, i) = p0.find(down.position, 10.dp.toPx()) ?: return@awaitEachGesture
                    down.consume(); onTouch()
                    val n = if (i < 0) 0 else onPick(pile, i)
                    val held = if (n > 0) pile.cards.subList(i, i + n).toList() else emptyList(); val home = if (i >= 0) p0.spot(pile, i) else pile.at
                    val gap = if (n > 1) p0.spot(pile, i + 1) - home else Offset.Zero
                    if (n > 0) motion.grab(held)
                    var moved = false; var finger = down.position; var target: Pile? = null; var lost = false
                    while (true) {
                        val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id }; if (ch == null) { lost = true; break }
                        finger = ch.position; ch.consume()
                        if (!moved && (finger - down.position).getDistance() > 7.dp.toPx()) moved = true
                        if (moved && n > 0) {
                            val at = home + (finger - down.position); motion.follow(held, at, gap); val mid = at + Offset(p0.cardW / 2f, p0.cardH * .35f)
                            target = latest.piles.filter { it.key != pile.key && onDrop(pile, i, it) }.map { q -> q to distance(mid, latest, q) }.filter { it.second < p0.cardW * .62f }.minByOrNull { it.second }?.first
                            if (aim != target?.key) aim = target?.key
                        }
                        if (ch.changedToUp() || !ch.pressed) break
                    }
                    aim = null
                    val to = target
                    when {
                        lost -> motion.release(held)
                        n > 0 && moved && to != null -> { motion.release(held); onMove(pile, i, to) }
                        n > 0 && moved -> { motion.release(held); onMiss() }
                        else -> { motion.release(held); if (!moved || n == 0) onTap(pile, i) }
                    }
                }
            }
    ) {
        Canvas(Modifier.fillMaxSize()) {
            for (p in now.piles) p.slot?.let { drawSlot(p.at, art, it) }
            paint(now, art)
            aim?.let { k -> now.piles.firstOrNull { it.key == k }?.let { p -> if (p.cards.isEmpty()) drawCardGlow(art, p.at, .9f, Color.White) } }
            hint?.to?.let { k -> now.piles.firstOrNull { it.key == k }?.let { p -> if (p.cards.isEmpty()) drawCardGlow(art, p.at, glow!!.value) } }
        }
        val top = aim?.let { k -> now.piles.firstOrNull { it.key == k }?.cards?.lastOrNull() }; val goal = hint?.to?.let { k -> now.piles.firstOrNull { it.key == k }?.cards?.lastOrNull() }
        CardLayer(motion, art, Modifier.fillMaxSize(), picture?.let { p -> { c -> p(art, c) } }) { c, at -> if (c == top) drawCardGlow(art, at, .95f, Color.White); if (hint != null && (c in hint.cards || c == goal)) drawCardGlow(art, at, glow!!.value) }
    }
}

private fun distance(p: Offset, plan: CardPlan, q: Pile): Float {
    val top = plan.spot(q, (q.cards.size - 1).coerceAtLeast(0)); val r = Rect(q.at.x.coerceAtMost(top.x), q.at.y.coerceAtMost(top.y), maxOf(q.at.x, top.x) + plan.cardW, maxOf(q.at.y, top.y) + plan.cardH + q.tall)
    val dx = maxOf(r.left - p.x, 0f, p.x - r.right); val dy = maxOf(r.top - p.y, 0f, p.y - r.bottom); return kotlin.math.hypot(dx, dy) + abs(p.x - r.center.x) * .05f
}

