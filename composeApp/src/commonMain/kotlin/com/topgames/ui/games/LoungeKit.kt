package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.text.drawText
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.TopGamesStore
import com.topgames.ui.LookButton
import com.topgames.ui.Look
import com.topgames.ui.ToolTile
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/*
 * THE LOUNGE: what Call Break, Cribbage, Euchre, President, Old Maid and Go Fish share, on top of CardKit.kt, CasinoKit.kt and ParlourKit.kt.
 * 1. `LoungeFelt(LoungeLook.X, Modifier, shape, markAt) { c, r, colour -> emblem }`: a table with its own cloth and rim, by day and by night.
 * 2. Ways to play come from BoardKit: `boardMode(game.id, state)` gives LEVELS, ENDLESS or FRIENDS, and every way keeps its own save (`mode.slot(game.id)`).
 *    `LoungeTableTool(...)` is the one tool that switches between them (and starts a new game with friends).
 * 3. `LoungePass(name, line) { ready }`: the cover over the table between two people's turns, so nobody sees another hand.
 * 4. `LoungeMovesTool(...)`: the "Show moves" switch. It is off at first: then no card is ever greyed out.
 * 5. `loungeSpot(player, viewer, players)`: the place at the table (0 foot, 1 left, 2 across, 3 right) where a player sits for whoever holds the phone.
 * 6. `loungePersonName(i)`, `loungeTenths(t)`: names for people on one phone, and scores kept in tenths (3.2).
 */

internal enum class LoungeRim { CARVED, RAIL, VELVET, PAINTED }

/** Cloth by day and by night (lit, deep), the rim, the rim's colours and the colour of the fine line and studs. */
internal enum class LoungeLook(val day: Pair<Color, Color>, val night: Pair<Color, Color>, val rim: LoungeRim, val rimDay: Pair<Color, Color>, val rimNight: Pair<Color, Color>, val inlay: Color) {
    /** Call Break: jade cloth in a carved teak rim with brass studs. */
    JADE(Color(0xFF2FA58A) to Color(0xFF0B5546), Color(0xFF1C6B5B) to Color(0xFF052622), LoungeRim.CARVED, Color(0xFFC4884A) to Color(0xFF6A3A18), Color(0xFF7A4A26) to Color(0xFF2C160A), Color(0xFFFFD27A)),
    /** Euchre: cranberry cloth in a dark tavern rim with a brass rail. */
    TAVERN(Color(0xFFB84A4A) to Color(0xFF5C1620), Color(0xFF7A2A30) to Color(0xFF2A080E), LoungeRim.RAIL, Color(0xFF5A3A26) to Color(0xFF22140C), Color(0xFF3E2618) to Color(0xFF140A06), Color(0xFFF3D27A)),
    /** President: royal blue velvet with gold piping. */
    THRONE(Color(0xFF4A5FC8) to Color(0xFF1C2470), Color(0xFF2C3A86) to Color(0xFF0A0F36), LoungeRim.VELVET, Color(0xFF8A2440) to Color(0xFF3E0A1C), Color(0xFF5E1830) to Color(0xFF22060E), Color(0xFFFFD45E)),
    /** Old Maid: a soft mint play mat in a painted pink frame. */
    NURSERY(Color(0xFFA6E3C8) to Color(0xFF5DB596), Color(0xFF3F7F6E) to Color(0xFF1A3A33), LoungeRim.PAINTED, Color(0xFFFFB8C8) to Color(0xFFE07A98), Color(0xFF9A4E66) to Color(0xFF4A1C2C), Color(0xFFFFFFFF))
}

private val LoungeFibres = HashMap<Int, ImageBitmap>()
private fun loungeFibres(seed: Int, velvet: Boolean): ImageBitmap = LoungeFibres.getOrPut(seed * 2 + if (velvet) 1 else 0) {
    val rng = Random(seed); val n = 96
    ImageBitmap(n, n).also { b ->
        val c = Canvas(b); val p = Paint()
        if (velvet) repeat(1100) { p.color = (if (it % 2 == 0) Color.White else Color.Black).copy(alpha = .015f + rng.nextFloat() * .035f); c.drawCircle(Offset(rng.nextFloat() * n, rng.nextFloat() * n), .5f + rng.nextFloat() * 1.2f, p) }
        else repeat(1500) { p.color = (if (it % 2 == 0) Color.White else Color.Black).copy(alpha = .025f + rng.nextFloat() * .045f); p.strokeWidth = 1f; val x = rng.nextFloat() * n; val y = rng.nextFloat() * n; val a = rng.nextFloat() * 3.14f; c.drawLine(Offset(x, y), Offset(x + cos(a) * 2.6f, y + sin(a) * 2.6f), p) }
    }
}

/** A table: soft shadow, a rim of its own material, cloth with fibres, light from the upper left. [mark] draws a faint emblem at [markAt] (0..1 of the cloth). */
@Composable
internal fun LoungeFelt(look: LoungeLook, modifier: Modifier = Modifier, shape: FeltShape = FeltShape.BOX, rim: Dp = 12.dp, markAt: Offset = Offset(.5f, .5f), mark: (DrawScope.(Offset, Float, Color) -> Unit)? = null) {
    val dark = Look.dark
    // A soft lamp glow drifts slowly over the cloth, so the table feels lit and alive. Read only while drawing: no recomposition.
    val sway = androidx.compose.animation.core.rememberInfiniteTransition().animateFloat(0f, 1f, androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(18000, easing = androidx.compose.animation.core.LinearEasing)))
    Spacer(modifier.drawWithCache {
        val w = rim.toPx(); val round = 24.dp.toPx(); val (lit, deep) = if (dark) look.night else look.day; val (ra, rb) = if (dark) look.rimNight else look.rimDay
        val outer = Rect(Offset.Zero, size); val inner = Rect(w, w, size.width - w, size.height - w)
        val outerPath = feltPath(shape, outer, round); val innerRound = (round - w * .55f).coerceAtLeast(4f); val innerPath = feltPath(shape, inner, innerRound)
        val clothBrush = com.topgames.ui.SafeBrush.radialGradient(listOf(lerp(lit, Color.White, .08f), lerp(lit, deep, .5f), deep), Offset(size.width * .40f, size.height * .28f), size.maxDimension * .82f)
        val fibres = ShaderBrush(ImageShader(loungeFibres(look.ordinal + 21, look.rim == LoungeRim.VELVET), TileMode.Repeated, TileMode.Repeated))
        val fine = 1.dp.toPx(); val rng = Random(look.ordinal * 17 + 3); val grain = List(90) { Triple(rng.nextFloat(), rng.nextFloat(), rng.nextFloat()) }
        val markColour = if (dark) Color.White.copy(alpha = .07f) else lerp(deep, Color.Black, .35f).copy(alpha = .17f)
        val mid = feltPath(shape, Rect(w * .5f, w * .5f, size.width - w * .5f, size.height - w * .5f), round - w * .3f)
        // Studs along the middle of a carved rim.
        val studs = if (look.rim != LoungeRim.CARVED) emptyList() else {
            val pm = androidx.compose.ui.graphics.PathMeasure().apply { setPath(mid, true) }; val gap = 34.dp.toPx(); val n = (pm.length / gap).toInt().coerceAtLeast(4)
            List(n) { pm.getPosition(pm.length * it / n) }
        }
        onDrawBehind {
            for (i in 0..4) withTransform({ translate(0f, i * 1.3f * fine) }) { drawPath(outerPath, Color.Black.copy(alpha = .07f)) }
            when (look.rim) {
                LoungeRim.CARVED -> {
                    drawPath(outerPath, Brush.linearGradient(listOf(lerp(ra, Color.White, .10f), rb, lerp(ra, rb, .3f), rb), Offset.Zero, Offset(size.width, size.height)))
                    clipPath(outerPath) {
                        for ((a, b, c) in grain) { val y = a * size.height; drawLine(Color.Black.copy(alpha = .05f + .10f * c), Offset(0f, y), Offset(size.width, y + (b - .5f) * w * 4), fine * (.8f + c)) }
                        for ((a, b, c) in grain.take(30)) { val x = a * size.width; drawLine(Color.Black.copy(alpha = .04f + .08f * c), Offset(x, 0f), Offset(x + (b - .5f) * w * 4, size.height), fine * (.6f + c)) }
                    }
                    // A carved groove and round brass studs, each with its own spark of light.
                    drawPath(mid, Color.Black.copy(alpha = .28f), style = Stroke(fine * 2.2f)); drawPath(mid, Color.White.copy(alpha = .12f), style = Stroke(fine * .8f))
                    val sr = w * .19f
                    for (p in studs) { drawCircle(Color.Black.copy(alpha = .35f), sr, p + Offset(fine * .6f, fine)); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFF1C0), look.inlay, Color(0xFF8A5A14)), p - Offset(sr * .35f, sr * .4f), sr * 1.6f), sr, p) }
                }
                LoungeRim.RAIL -> {
                    drawPath(outerPath, Brush.verticalGradient(listOf(lerp(ra, Color.White, .12f), ra, rb)))
                    clipPath(outerPath) { for ((a, b, c) in grain) { val y = a * size.height; drawLine(Color.Black.copy(alpha = .05f + .08f * c), Offset(0f, y), Offset(size.width, y + (b - .5f) * w * 3), fine * (.8f + c)) } }
                    // A brass rail runs round the middle of the rim.
                    drawPath(mid, Color.Black.copy(alpha = .35f), style = Stroke(w * .36f)); drawPath(mid, Brush.linearGradient(listOf(Color(0xFFFFF0B8), look.inlay, Color(0xFF8A5E1A), look.inlay), Offset.Zero, Offset(size.width * .5f, size.height)), style = Stroke(w * .26f))
                    drawPath(mid, Color.White.copy(alpha = .45f), style = Stroke(w * .06f))
                }
                LoungeRim.VELVET -> {
                    drawPath(outerPath, Brush.verticalGradient(listOf(lerp(ra, Color.White, .18f), ra, rb)))
                    drawPath(outerPath, Brush.verticalGradient(listOf(Color.White.copy(alpha = .26f), Color.Transparent), 0f, w * 1.4f), style = Stroke(w * .55f))
                    // Gold piping on both edges of the padding.
                    drawPath(feltPath(shape, Rect(w * .18f, w * .18f, size.width - w * .18f, size.height - w * .18f), round - w * .1f), look.inlay.copy(alpha = .75f), style = Stroke(fine * 1.6f))
                    drawPath(mid, look.inlay.copy(alpha = .35f), style = Stroke(fine, pathEffect = PathEffect.dashPathEffect(floatArrayOf(fine * 3, fine * 3))))
                }
                LoungeRim.PAINTED -> {
                    drawPath(outerPath, Brush.verticalGradient(listOf(lerp(ra, Color.White, .25f), ra, rb)))
                    clipPath(outerPath) { drawRect(Brush.linearGradient(listOf(Color.White.copy(alpha = .30f), Color.Transparent, Color.Transparent), Offset.Zero, Offset(size.width * .5f, size.height * .5f))) }
                    // Little painted dots, like a toy box.
                    val pm = androidx.compose.ui.graphics.PathMeasure().apply { setPath(mid, true) }; val gap = 22.dp.toPx(); val n = (pm.length / gap).toInt().coerceAtLeast(4)
                    for (i in 0 until n) drawCircle(if (i % 2 == 0) Color.White.copy(alpha = if (dark) .35f else .75f) else Color(0xFFFFE08A).copy(alpha = if (dark) .4f else .9f), w * .13f, pm.getPosition(pm.length * i / n))
                }
            }
            drawPath(outerPath, Brush.verticalGradient(listOf(Color.White.copy(alpha = if (dark) .25f else .5f), Color.Transparent, Color.Black.copy(alpha = .3f))), style = Stroke(fine))
            drawPath(feltPath(shape, inner.inflate(fine), innerRound + fine), if (look.rim == LoungeRim.PAINTED) lerp(rb, Color.Black, .45f) else Color(0xFF140A06))
            drawPath(innerPath, clothBrush); drawPath(innerPath, fibres)
            clipPath(innerPath) {
                val a = sway.value * 2 * PI.toFloat(); val lamp = Offset(inner.center.x + cos(a) * inner.width * .22f, inner.top + inner.height * (.34f + .10f * sin(a * 2)))
                drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White.copy(alpha = if (dark) .07f else .11f), Color.White.copy(alpha = 0f)), lamp, maxOf(inner.width, inner.height) * .42f + 1f), maxOf(inner.width, inner.height) * .42f + 1f, lamp)
                mark?.invoke(this, Offset(inner.left + inner.width * markAt.x, inner.top + inner.height * markAt.y), minOf(inner.width, inner.height) * .26f, markColour)
                for (i in 0..6) drawPath(feltPath(shape, Rect(inner.left + i * fine * .8f, inner.top + i * fine * .9f, inner.right - i * fine * .5f, inner.bottom - i * fine * .5f), innerRound), Color.Black.copy(alpha = .085f - i * .011f), style = Stroke(fine * 1.6f))
            }
            drawPath(feltPath(shape, inner.deflate(6.dp.toPx()), (innerRound - 5.dp.toPx()).coerceAtLeast(3f)), look.inlay.copy(alpha = if (dark) .22f else .40f), style = Stroke(fine * 1.2f))
        }
    })
}

// ==================== WAYS TO PLAY ====================

/** People playing on one phone are called this. */
internal fun loungePersonName(i: Int) = "Player ${i + 1}"

/** Where player [p] sits for the one holding the phone ([viewer] at the foot): 0 foot, 1 left, 2 across, 3 right. Two play across; three use foot, left and right. */
internal fun loungeSpot(p: Int, viewer: Int, players: Int): Int {
    val k = ((p - viewer) % players + players) % players
    return when (players) { 2 -> listOf(0, 2)[k]; 3 -> listOf(0, 1, 3)[k]; else -> k }
}

/** Scores kept in tenths, written as Call Break writes them: 3.2, -4, 0.1. */
internal fun loungeTenths(t: Int): String { val a = kotlin.math.abs(t); val s = if (t < 0) "-" else ""; return if (a % 10 == 0) "$s${a / 10}" else "$s${a / 10}.${a % 10}" }

/**
 * The one tool that changes how the game is played: levels against the computer, endless, or friends on one phone. In daily play only levels.
 * [newGame] adds "New game" to the question (for friends, who have no levels).
 */
@Composable
internal fun LoungeTableTool(modifier: Modifier, store: TopGamesStore, gameId: String, mode: BoardMode, daily: Boolean, ready: Boolean = true, newGame: (() -> Unit)? = null) {
    var asking by remember { mutableStateOf(false) }
    ToolTile(modifier, Icons.Rounded.Groups, when (mode) { BoardMode.FRIENDS -> "Friends"; BoardMode.ENDLESS -> "Endless"; else -> "Players" }, ready = ready && !daily) { store.playTap(); asking = true }
    if (asking) AskCard("How would you like to play?", "Each way keeps its own game, so nothing is lost.", buildList {
        if (newGame != null) add("New game" to { asking = false; newGame() })
        if (mode != BoardMode.LEVELS) add("Levels against the computer" to { asking = false; store.playTap(); store.setFriends(gameId, false); store.setEndless(gameId, false) })
        if (mode != BoardMode.ENDLESS) add("Endless against the computer" to { asking = false; store.playTap(); store.setFriends(gameId, false); store.setEndless(gameId, true) })
        if (mode != BoardMode.FRIENDS) add("Friends on this phone" to { asking = false; store.playTap(); store.setFriends(gameId, true) })
        add("Keep playing" to { asking = false })
    }) { asking = false }
}

/** "Show moves": when on, cards that may not be played now are shaded. Off at first. */
@Composable
internal fun LoungeMovesTool(modifier: Modifier, on: Boolean, ready: Boolean = true, flip: () -> Unit) =
    ToolTile(modifier, if (on) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff, if (on) "Moves on" else "Moves", active = on, ready = ready, onClick = flip)

/** A row of choices for how many people play, for the setup card. */
@Composable
internal fun LoungePeoplePicker(people: Int, range: IntRange, caption: String = "How many players?", label: (Int) -> String = { "$it" }, pick: (Int) -> Unit) =
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        androidx.compose.material3.Text(caption, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Look.Ink.copy(alpha = .75f))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) { for (n in range) com.topgames.ui.LookChip(label(n), people == n, Modifier.weight(1f)) { pick(n) } }
    }

/**
 * The cover between two people's turns: the table is hidden under a dark veil and a cream card asks the next person to take the phone.
 * It catches every touch, so nothing underneath can be pressed by mistake.
 */
@Composable
internal fun LoungePass(name: String, line: String, button: String = "Show my cards", ready: () -> Unit) {
    val k = remember { Animatable(0f) }; LaunchedEffect(Unit) { k.animateTo(1f, spring(dampingRatio = .72f, stiffness = 380f)) }
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = k.value.coerceIn(0f, 1f) }.background(Color(0xFF0E0A18).copy(alpha = .62f)).pointerInput(Unit) { awaitEachGesture { awaitFirstDown().consume() } }, contentAlignment = Alignment.Center) {
        Surface(Modifier.padding(18.dp).widthIn(max = 320.dp).graphicsLayer { scaleX = .85f + .15f * k.value; scaleY = scaleX }, shape = RoundedCornerShape(28.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 18.dp, border = BorderStroke(1.dp, Look.Edge)) {
            Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Canvas(Modifier.size(width = 86.dp, height = 64.dp)) { loungeCoverPicture() }
                Text("Pass the phone to $name", fontSize = 20.sp, lineHeight = 25.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
                Text(line, fontSize = 14.sp, lineHeight = 20.sp, color = Look.InkSoft, textAlign = TextAlign.Center)
                LookButton(button, Modifier.fillMaxWidth().semantics { contentDescription = button }, height = 50.dp, onClick = ready)
            }
        }
    }
}

/** Two card backs in a hand, turned away: the picture on the cover card. */
private fun DrawScope.loungeCoverPicture() {
    val w = size.height * .62f; val h = size.height * .86f
    for ((i, tilt) in listOf(-12f, 10f).withIndex()) withTransform({ rotate(tilt, Offset(size.width / 2 + (i - .5f) * w * .55f, size.height * .95f)) }) {
        val at = Offset(size.width / 2 - w / 2 + (i - .5f) * w * .55f, size.height * .08f)
        drawRoundRect(Color.Black.copy(alpha = .22f), at + Offset(2f, 3f), Size(w, h), CornerRadius(w * .12f))
        drawRoundRect(Brush.linearGradient(listOf(Color(0xFF8E4FB0), Color(0xFF4A1E6A)), at, at + Offset(w, h)), at, Size(w, h), CornerRadius(w * .12f))
        drawRoundRect(Color.White.copy(alpha = .85f), at + Offset(w * .1f, w * .1f), Size(w * .8f, h - w * .2f), CornerRadius(w * .08f), style = Stroke(w * .05f))
        val c = at + Offset(w / 2, h / 2); for (k in 0..5) { val a = k * PI.toFloat() / 3; drawCircle(Color(0xFFFFD45E), w * .07f, c + Offset(cos(a), sin(a)) * w * .2f) }
        drawCircle(Color(0xFFFFD45E), w * .1f, c)
    }
}

/** Where the tricks a seat has taken are stacked on an oval table: like ParlourFourPlan.taken, but the seat across keeps its pile inside the curve of the rim. */
internal fun loungeTaken(p: ParlourFourPlan, spot: Int): Offset =
    if (spot == 2) p.seats[2] + Offset(p.r * 1.85f, p.r * .5f) - Offset(p.cw / 2f, p.ch / 2) else p.taken(spot)

// ==================== SCORE POP-UPS ====================

/** One floating word or number, such as "+2" or "Book!", that pops up where something happened and drifts away. */
internal class LoungePop(val text: String, val at: Offset, val color: Color, val big: Boolean, val born: Long)

/**
 * Floating score words for a card table. Call [add] when something scores; draw them with [loungePops] in a Canvas above the cards.
 * They spring in with a little overshoot, rise, and fade, and are forgotten after about a second.
 */
@Stable
internal class LoungePops {
    val items = mutableStateListOf<LoungePop>()
    var now by mutableStateOf(0L)
    fun add(text: String, at: Offset, color: Color = Color(0xFFFFD54A), big: Boolean = false) { items += LoungePop(text, at, color, big, now) }
}

internal const val LOUNGE_POP_LIFE = 1_150_000_000L

@Composable
internal fun rememberLoungePops(): LoungePops {
    val pops = remember { LoungePops() }
    LaunchedEffect(pops) {
        while (true) {
            androidx.compose.runtime.withFrameNanos { t -> pops.now = t }
            if (pops.items.isNotEmpty()) pops.items.removeAll { pops.now - it.born > LOUNGE_POP_LIFE && it.born != 0L }
            // A pop added before the first frame was stamped 0: give it a real birth time.
            if (pops.items.any { it.born == 0L }) { val fixed = pops.items.map { if (it.born == 0L) LoungePop(it.text, it.at, it.color, it.big, pops.now) else it }; pops.items.clear(); pops.items.addAll(fixed) }
        }
    }
    return pops
}

/** Draws the pop-ups: a springy scale-in, a soft rise, a dark outline so they read on any cloth, and a fade at the end. */
internal fun DrawScope.loungePops(pops: LoungePops, ink: androidx.compose.ui.text.TextMeasurer) {
    val dp = density
    for (p in pops.items) {
        val k = ((pops.now - p.born).coerceAtLeast(0L) / LOUNGE_POP_LIFE.toFloat()).coerceIn(0f, 1f)
        val grow = if (k < .18f) { val t = k / .18f; 1.25f * (1 - (1 - t) * (1 - t)) } else 1.25f - .25f * ((k - .18f) / .22f).coerceIn(0f, 1f)
        val rise = (1 - (1 - k) * (1 - k)) * 46 * dp
        val alpha = if (k < .7f) 1f else 1 - (k - .7f) / .3f
        val cap = (if (p.big) 30f else 22f) * dp * grow
        val style = androidx.compose.ui.text.TextStyle(fontSize = (cap / density).sp / fontScale, fontWeight = FontWeight.Black)
        val m = ink.measure(p.text, style)
        val tl = p.at - Offset(m.size.width / 2f, m.size.height / 2f + rise)
        val shade = Color(0xFF1C1020).copy(alpha = .82f * alpha); val o = 1.6f * dp
        drawCircle(p.color.copy(alpha = .22f * alpha * (1 - k)), m.size.width * .55f + 6 * dp, tl + Offset(m.size.width / 2f, m.size.height / 2f))
        for ((dx, dy) in listOf(-o to 0f, o to 0f, 0f to -o, 0f to o, -o to -o, o to o, -o to o, o to -o)) drawText(m, color = shade, topLeft = tl + Offset(dx, dy + o * .6f))
        drawText(m, color = p.color.copy(alpha = alpha), topLeft = tl)
    }
}

/** Just above a seat's face (or above your own hand), where a pop-up for that seat should start. */
internal fun loungeAbove(p: ParlourFourPlan, spot: Int): Offset =
    if (spot == 0) Offset(p.size.width / 2f, p.handY - p.ch * .8f) else p.seats[spot] - Offset(0f, p.r * 1.35f)

/**
 * A speech bubble that always fits: long words are broken onto more lines before [parlourBubble] draws them,
 * because a one-line bubble wider than the table cannot be placed (and would stop the game).
 */
internal fun DrawScope.loungeBubble(text: String, at: Offset, from: Offset, k: Float, ink: androidx.compose.ui.text.TextMeasurer) {
    val style = androidx.compose.ui.text.TextStyle(fontSize = (14.dp.toPx() / density).sp / fontScale, fontWeight = FontWeight.Black)
    val room = (size.width - 40.dp.toPx()).coerceAtLeast(40.dp.toPx())
    fun wide(t: String) = ink.measure(t, style).size.width.toFloat()
    var lines = listOf(text)
    if (wide(text) > room) {
        val out = mutableListOf<String>(); var line = ""
        for (word in text.split(' ')) { val tryLine = if (line.isEmpty()) word else "$line $word"; if (line.isNotEmpty() && wide(tryLine) > room) { out += line; line = word } else line = tryLine }
        if (line.isNotEmpty()) out += line; lines = out
    }
    // A single word still too wide (very small screens) is cut short rather than overflowing.
    lines = lines.map { l -> var t = l; while (t.length > 3 && wide(t) > room) t = t.dropLast(2) + "…".takeIf { !t.endsWith("…") }.orEmpty(); t }
    if (size.width < 30.dp.toPx() || size.height < 30.dp.toPx()) return
    parlourBubble(lines.joinToString("\n"), at, from, k, ink)
}
