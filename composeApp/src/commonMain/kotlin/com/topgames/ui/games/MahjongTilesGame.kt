package com.topgames.ui.games

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private val TileJade = Color(0xFF2F8A6A); private val JadeDeep = Color(0xFF175443); private val Ivory = Color(0xFFFFF8EA); private val TileRed = Color(0xFFC8372D); private val TileBlue = Color(0xFF2C5DA8); private val TileGreen = Color(0xFF2E8B4E)

// ==================== TILE FACES ====================

/** The picture on a tile of [kind], in the face [r]. */
internal fun DrawScope.drawMahjongFace(kind: Int, r: Rect, ink: TextMeasurer) {
    val w = r.width; val h = r.height; val c = r.center
    fun dot(p: Offset, rr: Float, col: Color) { drawCircle(col, rr, p); drawCircle(Ivory, rr * .62f, p); drawCircle(col, rr * .36f, p); drawCircle(Color.White.copy(alpha = .5f), rr * .14f, p - Offset(rr * .2f, rr * .2f)) }
    fun stick(p: Offset, len: Float, col: Color) { val sw = w * .085f; drawRoundRect(col, p - Offset(sw / 2, len / 2), Size(sw, len), CornerRadius(sw / 2)); drawLine(lerp(col, Color.White, .45f), p - Offset(sw * .15f, len * .42f), p - Offset(sw * .15f, -len * .42f), sw * .18f); drawLine(lerp(col, Color.Black, .3f), p - Offset(sw * .55f, 0f), p + Offset(sw * .55f, 0f), sw * .22f) }
    fun grid(n: Int): List<Offset> = when (n) {
        1 -> listOf(Offset(.5f, .5f)); 2 -> listOf(Offset(.5f, .28f), Offset(.5f, .72f)); 3 -> listOf(Offset(.25f, .22f), Offset(.5f, .5f), Offset(.75f, .78f))
        4 -> listOf(Offset(.3f, .28f), Offset(.7f, .28f), Offset(.3f, .72f), Offset(.7f, .72f)); 5 -> listOf(Offset(.28f, .24f), Offset(.72f, .24f), Offset(.5f, .5f), Offset(.28f, .76f), Offset(.72f, .76f))
        6 -> listOf(Offset(.3f, .2f), Offset(.7f, .2f), Offset(.3f, .5f), Offset(.7f, .5f), Offset(.3f, .8f), Offset(.7f, .8f)); 7 -> listOf(Offset(.22f, .16f), Offset(.5f, .26f), Offset(.78f, .36f), Offset(.3f, .62f), Offset(.7f, .62f), Offset(.3f, .86f), Offset(.7f, .86f))
        8 -> listOf(Offset(.3f, .14f), Offset(.7f, .14f), Offset(.3f, .38f), Offset(.7f, .38f), Offset(.3f, .62f), Offset(.7f, .62f), Offset(.3f, .86f), Offset(.7f, .86f))
        else -> (0 until 9).map { Offset(.2f + (it % 3) * .3f, .18f + (it / 3) * .32f) }
    }
    fun at(o: Offset) = Offset(r.left + w * .08f + o.x * w * .84f, r.top + h * .06f + o.y * h * .88f)
    when {
        kind < 9 -> { val n = kind + 1; val cols = listOf(TileBlue, TileGreen, TileRed); val rr = when { n == 1 -> w * .34f; n <= 4 -> w * .17f; n <= 6 -> w * .14f; else -> w * .11f }; grid(n).forEachIndexed { i, o -> dot(at(o), rr, if (n == 1) TileRed else cols[(i + n) % 3]) } }
        kind < 18 -> { val n = kind - 8; if (n == 1) { stick(c + Offset(0f, h * .05f), h * .62f, TileGreen); for (s in listOf(-1f, 1f)) { val leaf = Path().apply { moveTo(c.x, c.y - h * .14f); quadraticTo(c.x + s * w * .34f, c.y - h * .32f, c.x + s * w * .40f, c.y - h * .08f); quadraticTo(c.x + s * w * .16f, c.y - h * .10f, c.x, c.y - h * .14f); close() }; drawPath(leaf, TileGreen) } }
            else grid(n).forEachIndexed { i, o -> stick(at(o), h * (if (n <= 3) .34f else if (n <= 6) .24f else .19f), if (n >= 5 && i == n / 2) TileRed else TileGreen) } }
        kind < 27 -> { val n = kind - 17; val m = ink.measure("$n", TextStyle(TileRed, fontSize = (h * .44f / density).sp, fontWeight = FontWeight.Black)); drawText(m, topLeft = Offset(c.x - m.size.width / 2f, r.top + h * .06f))
            // A small blue knot under the number, the mark of this suit.
            val k = Offset(c.x, r.top + h * .76f); val u = w * .16f; drawCircle(TileBlue, u * .55f, k, style = Stroke(u * .22f)); drawLine(TileBlue, k - Offset(u * 1.3f, 0f), k + Offset(u * 1.3f, 0f), u * .22f, StrokeCap.Round); drawLine(TileBlue, k - Offset(0f, u * 1.0f), k + Offset(0f, u * 1.0f), u * .22f, StrokeCap.Round) }
        kind < 31 -> { val d = kind - 27; val u = w * .40f; drawCircle(Color(0xFF3B2A1A), u * 1.02f, c, style = Stroke(w * .03f)); for (i in 0..3) { val a = i * PI.toFloat() / 2 - PI.toFloat() / 2; val dir = Offset(cos(a), sin(a)); val on = i == d; val tip = c + dir * (u * (if (on) .98f else .62f)); val n = Offset(-dir.y, dir.x) * (u * (if (on) .26f else .16f)); drawPath(Path().apply { moveTo(tip.x, tip.y); lineTo(c.x + n.x, c.y + n.y); lineTo(c.x - n.x, c.y - n.y); close() }, if (on) TileRed else Color(0xFF3B2A1A).copy(alpha = .55f)) }; drawCircle(Color(0xFF3B2A1A), u * .12f, c)
            val m = ink.measure(listOf("N", "E", "S", "W")[d], TextStyle(TileBlue, fontSize = (h * .16f / density).sp, fontWeight = FontWeight.Black)); drawText(m, topLeft = Offset(r.right - m.size.width - w * .06f, r.bottom - m.size.height - h * .02f)) }
        kind == 31 -> { val body = Rect(c - Offset(w * .26f, h * .20f), Size(w * .52f, h * .40f)); drawLine(Color(0xFF3B2A1A), Offset(c.x, r.top + h * .08f), Offset(c.x, body.top), w * .03f); drawRoundRect(TileRed, body.topLeft, body.size, CornerRadius(w * .22f)); for (i in 1..3) drawLine(lerp(TileRed, Color.Black, .3f), Offset(body.left + body.width * i / 4, body.top + h * .03f), Offset(body.left + body.width * i / 4, body.bottom - h * .03f), w * .02f); drawRect(Color(0xFFE2A93B), Offset(c.x - w * .14f, body.top - h * .03f), Size(w * .28f, h * .04f)); drawRect(Color(0xFFE2A93B), Offset(c.x - w * .14f, body.bottom - h * .01f), Size(w * .28f, h * .04f)); for (i in -1..1) drawLine(Color(0xFFE2A93B), Offset(c.x + i * w * .06f, body.bottom + h * .03f), Offset(c.x + i * w * .06f, body.bottom + h * .14f), w * .02f) }
        kind == 32 -> { val leaf = Path().apply { moveTo(c.x, r.top + h * .12f); cubicTo(c.x + w * .50f, c.y - h * .20f, c.x + w * .30f, c.y + h * .30f, c.x, r.bottom - h * .12f); cubicTo(c.x - w * .30f, c.y + h * .30f, c.x - w * .50f, c.y - h * .20f, c.x, r.top + h * .12f); close() }; drawPath(leaf, Brush.verticalGradient(listOf(Color(0xFF5CC08A), TileJade), r.top, r.bottom)); drawLine(JadeDeep, Offset(c.x, r.top + h * .18f), Offset(c.x, r.bottom - h * .14f), w * .03f); for (i in 1..3) { val y = r.top + h * (.28f + i * .14f); drawLine(JadeDeep, Offset(c.x, y), Offset(c.x - w * .2f, y - h * .06f), w * .02f); drawLine(JadeDeep, Offset(c.x, y), Offset(c.x + w * .2f, y - h * .06f), w * .02f) } }
        kind == 33 -> { val fr = Rect(r.left + w * .14f, r.top + h * .12f, r.right - w * .14f, r.bottom - h * .12f); drawRoundRect(TileBlue, fr.topLeft, fr.size, CornerRadius(w * .08f), style = Stroke(w * .05f)); drawRoundRect(TileBlue.copy(alpha = .5f), fr.topLeft + Offset(w * .08f, w * .08f), Size(fr.width - w * .16f, fr.height - w * .16f), CornerRadius(w * .05f), style = Stroke(w * .025f)); for (i in 0..2) drawArc(TileBlue, 180f, 180f, false, Offset(fr.left + w * .12f + i * w * .14f, c.y - h * .06f), Size(w * .2f, w * .2f), style = Stroke(w * .03f, cap = StrokeCap.Round)) }
        kind < 38 -> { val f = kind - 34; val cols = listOf(Color(0xFFE77FA8), Color(0xFF9A6BD3), Color(0xFFE8B42E), Color(0xFFEF8F9F))
            drawLine(TileGreen, Offset(c.x, c.y), Offset(c.x - w * .08f, r.bottom - h * .1f), w * .04f, StrokeCap.Round)
            val fc = c - Offset(0f, h * .1f); val petals = listOf(5, 3, 12, 6)[f]; val pr = w * (if (f == 2) .12f else .17f)
            for (i in 0 until petals) { val a = i * 2 * PI.toFloat() / petals; drawCircle(cols[f], pr, fc + Offset(cos(a), sin(a)) * (w * (if (f == 2) .24f else .18f))) }
            drawCircle(Color(0xFFFFD34D), w * .09f, fc); drawCircle(TileRed, w * .035f, fc)
            val m = ink.measure("${f + 1}", TextStyle(TileGreen, fontSize = (h * .15f / density).sp, fontWeight = FontWeight.Black)); drawText(m, topLeft = Offset(r.left + w * .07f, r.top + h * .03f)) }
        else -> { val s = kind - 38; val u = w * .34f
            when (s) {
                0 -> { drawLine(TileGreen, c + Offset(0f, u), c - Offset(0f, u * .4f), w * .05f, StrokeCap.Round); for (sd in listOf(-1f, 1f)) { val leaf = Path().apply { moveTo(c.x, c.y - u * .1f); quadraticTo(c.x + sd * u * .9f, c.y - u * .9f, c.x + sd * u * .2f, c.y - u * .9f); quadraticTo(c.x + sd * u * .1f, c.y - u * .4f, c.x, c.y - u * .1f); close() }; drawPath(leaf, Color(0xFF6CC06A)) } }
                1 -> { drawCircle(Color(0xFFF3A12E), u * .52f, c); for (i in 0 until 12) { val a = i * PI.toFloat() / 6; val d = Offset(cos(a), sin(a)); drawLine(Color(0xFFF3A12E), c + d * (u * .68f), c + d * u, w * .04f, StrokeCap.Round) } }
                2 -> { val p = Path(); for (i in 0 until 10) { val a = i * PI.toFloat() / 5 - PI.toFloat() / 2; val q = if (i % 2 == 0) u else u * .48f; val x = c.x + cos(a) * q; val y = c.y + sin(a) * q; if (i == 0) p.moveTo(x, y) else p.lineTo(x, y) }; p.close(); drawPath(p, Color(0xFFD9541E)); drawLine(Color(0xFF8A3A14), c, c + Offset(0f, u * 1.1f), w * .03f) }
                else -> for (i in 0 until 6) { val a = i * PI.toFloat() / 3; val d = Offset(cos(a), sin(a)); drawLine(TileBlue, c, c + d * u, w * .04f, StrokeCap.Round); val n = Offset(-d.y, d.x); drawLine(TileBlue, c + d * (u * .6f), c + d * (u * .82f) + n * (u * .2f), w * .03f, StrokeCap.Round); drawLine(TileBlue, c + d * (u * .6f), c + d * (u * .82f) - n * (u * .2f), w * .03f, StrokeCap.Round) }
            }
            val m = ink.measure("${s + 1}", TextStyle(TileBlue, fontSize = (h * .15f / density).sp, fontWeight = FontWeight.Black)); drawText(m, topLeft = Offset(r.left + w * .07f, r.top + h * .03f)) }
    }
}

/** A whole tile: jade back seen at the edge, ivory face, and its picture. */
private fun DrawScope.drawMahjongTile(kind: Int, o: Offset, tw: Float, th: Float, depth: Float, ink: TextMeasurer?) {
    val r = CornerRadius(tw * .12f)
    drawRoundRect(JadeDeep, o + Offset(depth * .55f, depth), Size(tw, th), r)
    drawRoundRect(Brush.verticalGradient(listOf(TileJade, JadeDeep), o.y, o.y + th + depth), o + Offset(depth * .35f, depth * .6f), Size(tw, th), r)
    drawRoundRect(Color(0xFFEFE2C6), o + Offset(depth * .12f, depth * .22f), Size(tw, th), r)
    drawRoundRect(Brush.linearGradient(listOf(Color.White, Ivory, Color(0xFFF3E6CC)), o, o + Offset(tw, th)), o, Size(tw, th), r)
    drawRoundRect(Color.White.copy(alpha = .7f), o + Offset(tw * .04f, th * .03f), Size(tw * .92f, th * .06f), CornerRadius(tw * .05f))
    if (ink != null) drawMahjongFace(kind, Rect(o + Offset(tw * .08f, th * .07f), Size(tw * .84f, th * .86f)), ink)
    drawRoundRect(Color(0xFFB59A6A).copy(alpha = .6f), o, Size(tw, th), r, style = Stroke(tw * .02f))
}

private class MahjongSet(val tw: Float, val th: Float, density: Density, ink: TextMeasurer) {
    val depth = tw * .14f; private val pw = (tw + depth * 1.2f).toInt() + 2; private val ph = (th + depth * 1.2f).toInt() + 2
    private val pics = Array(42) { k -> boardPicture(pw, ph, density) { drawMahjongTile(k, Offset(1f, 1f), tw, th, depth, ink) } }
    fun DrawScope.tile(kind: Int, o: Offset, scale: Float = 1f, alpha: Float = 1f, tint: ColorFilter? = null) = putPicture(pics[kind], o + Offset(pw * scale / 2 - 1f, ph * scale / 2 - 1f), pw * scale, ph * scale, alpha, tint)
}
private object MahjongPictures { private val sets = LinkedHashMap<Int, MahjongSet>(); fun of(tw: Float, d: Density, ink: TextMeasurer) = sets.getOrPut(tw.toInt()) { if (sets.size > 3) sets.remove(sets.keys.first()); MahjongSet(tw, tw * 1.3f, d, ink) } }

// ==================== SPACE ====================

/** Where each place of a layout is drawn in a box of [w] by [h]. */
private class MahjongSpace(val layout: Int, val w: Float, val h: Float) {
    val sp = MahjongTiles.spots(layout)
    val minX = sp.minOf { it.x }; val minY = sp.minOf { it.y }; val cols = sp.maxOf { it.x } + 2 - minX; val rows = sp.maxOf { it.y } + 2 - minY; val top = sp.maxOf { it.z }
    val tw = minOf(w / (cols / 2f + top * LX + .4f), h / ((rows / 2f) * 1.3f + top * LY + .5f)); val th = tw * 1.3f
    val ox = (w - (cols / 2f) * tw - top * tw * LX) / 2 + top * tw * LX; val oy = (h - (rows / 2f) * th - top * tw * LY) / 2 + top * tw * LY
    fun corner(i: Int): Offset { val s = sp[i]; return Offset(ox + (s.x - minX) / 2f * tw - s.z * tw * LX, oy + (s.y - minY) / 2f * th - s.z * tw * LY) }
    fun rect(i: Int) = Rect(corner(i), Size(tw, th))
    /** The top tile under a touch. */
    fun at(p: Offset, on: BooleanArray): Int? = sp.indices.filter { on[it] && rect(it).inflate(tw * .04f).contains(p) }.maxByOrNull { sp[it].z * 1000 + sp[it].y * 10 + sp[it].x }
    companion object { const val LX = .13f; const val LY = .12f; fun ratio(layout: Int): Float { val s = MahjongTiles.spots(layout); val cols = s.maxOf { it.x } + 2 - s.minOf { it.x }; val rows = s.maxOf { it.y } + 2 - s.minOf { it.y }; val top = s.maxOf { it.z }; return (cols / 2f + top * LX + .4f) / ((rows / 2f) * 1.3f + top * LY + .5f) } }
}

/** The tea house table: a bamboo mat on dark wood. */
private fun DrawScope.drawTeaTable() {
    val w = size.width; val h = size.height; val r = CornerRadius(minOf(w, h) * .04f)
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF5B3A24), Color(0xFF3E2516)), 0f, h), Offset.Zero, size, r)
    val m = minOf(w, h) * .025f; val mat = Rect(m, m, w - m, h - m)
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFD9C08A), Color(0xFFC9AC70)), mat.top, mat.bottom), mat.topLeft, mat.size, CornerRadius(r.x * .7f))
    val slat = minOf(w, h) * .028f; var y = mat.top; var i = 0
    while (y < mat.bottom) { drawLine(Color(0xFF9C7C44).copy(alpha = if (i % 2 == 0) .35f else .18f), Offset(mat.left + slat * .3f, y), Offset(mat.right - slat * .3f, y), slat * .08f); y += slat; i++ }
    for (x in listOf(.33f, .66f)) drawLine(Color(0xFF7A5A2C).copy(alpha = .45f), Offset(mat.left + mat.width * x, mat.top), Offset(mat.left + mat.width * x, mat.bottom), slat * .12f)
    drawRoundRect(Color(0xFF7A5A2C).copy(alpha = .6f), mat.topLeft, mat.size, CornerRadius(r.x * .7f), style = Stroke(slat * .15f))
}

// ==================== SCREEN ====================

private class MahjongFly(val a: Int, val b: Int, val ka: Int, val kb: Int)

@Composable
internal fun MahjongGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) { val mode = boardMode(game.id, state); key(mode) { MahjongTable(game, state, store, mode) } }

@Composable
private fun MahjongTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, mode: BoardMode) {
    val session = state.gameSessionKey; val friends = mode == BoardMode.FRIENDS; val endless = mode == BoardMode.ENDLESS; val slot = mode.slot(game.id)
    val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<MahjongState>(store, slot, session) { it.friend == friends && it.endless == endless && (mode != BoardMode.LEVELS || it.level == level) && it.layout in MahjongTiles.Layouts.indices }
    var now by remember(session) { mutableStateOf(saved ?: MahjongTiles.new(level, Random.nextInt(1, 1_000_000), endless, friends)) }
    var closed by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, slot, session, inProgress = !closed) { now }
    val opts = rememberEastOptions(store, state)

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }
    val on = remember(now) { MahjongTiles.on(now) }; val free = remember(now) { MahjongTiles.free(now.layout, on) }; val kinds = MahjongTiles.kinds(now)
    val pairs = remember(now) { MahjongTiles.pairs(now, on) }; val left = on.count { it }; val total = on.size
    val done = left == 0; val stuck = !done && pairs.isEmpty()
    var chosen by remember(session) { mutableStateOf<Int?>(null) }; var hint by remember(session) { mutableStateOf<Pair<Int, Int>?>(null) }
    var fly by remember(session) { mutableStateOf<MahjongFly?>(null) }; val flight = remember(session) { Animatable(1f) }; val nudge = remember(session) { Animatable(0f) }; var nudged by remember(session) { mutableStateOf(-1) }
    val shuffleRun = remember(session) { Animatable(1f) }; val enter = remember(session) { Animatable(if (now.steps.isEmpty()) 0f else 1f) }
    var ready by remember(session) { mutableStateOf(done) }; var spaceNow by remember { mutableStateOf<MahjongSpace?>(null) }
    LaunchedEffect(session) { if (enter.value < 1f) enter.animateTo(1f, tween(1100, easing = LinearEasing)) }

    fun start(next: MahjongState) { now = next; chosen = null; hint = null; fly = null; ready = false; scope.launch { enter.snapTo(0f); enter.animateTo(1f, tween(1100, easing = LinearEasing)) } }
    fun take(a: Int, b: Int) {
        val f = MahjongFly(a, b, kinds[a], kinds[b]); now = MahjongTiles.take(now, a, b); chosen = null; hint = null; fly = f
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); store.playClip("tile_set.wav", 0, .8f)
        scope.launch {
            flight.snapTo(0f); flight.animateTo(1f, tween(560, easing = FastOutSlowInEasing)); store.playClip("chime_bamboo_${1 + now.steps.size % 8}.wav", 0, .45f)
            spaceNow?.let { sp -> val m = (sp.rect(f.a).center + sp.rect(f.b).center) / 2f; sparks.burst(m, Color(0xFFFFD86B), sp.tw * .8f, 10) }
            fly = null
        }
    }
    fun shuffle() { val next = MahjongTiles.shuffle(now); if (next === now) return; now = next; chosen = null; hint = null; store.playClip("dice_cup_shake.wav", 0, .55f); scope.launch { shuffleRun.snapTo(0f); shuffleRun.animateTo(1f, tween(900, easing = FastOutSlowInEasing)); store.playClip("tile_trio.wav", 0, .6f) } }

    LaunchedEffect(done, fly) {
        if (!done || fly != null) { if (!done) ready = false; return@LaunchedEffect }
        if (ready) return@LaunchedEffect
        spaceNow?.let { sp -> repeat(5) { sparks.burst(Offset(sp.w * (.2f + it * .15f), sp.h * .45f), listOf(Color(0xFFFFD86B), TileJade, TileRed, Color(0xFFE77FA8), TileBlue)[it], sp.tw, 14, 1.5f) } }
        store.playClip("board_crown.wav"); delay(900)
        if (mode != BoardMode.LEVELS) { if (endless) store.updateVaultBestScore(game, MahjongTiles.score(now)); ready = true; return@LaunchedEffect }
        closed = true; store.recordVaultWin(game, MahjongTiles.score(now), "Every tile cleared!", MahjongTiles.stars(now))
    }

    val layoutName = MahjongTiles.Layouts[now.layout].first
    GameTable(ratio = { MahjongSpace.ratio(now.layout) }, side = 300.dp,
        top = { m, _ ->
            if (friends) GoalCard(m, "Take turns, a point a pair", "Player ${now.turn + 1} to play", badge = "${now.points[0]}:${now.points[1]}", badgeLabel = "points")
            else GoalCard(m, layoutName, "$left tiles left", progress = 1f - left / total.toFloat(), middle = { Row(verticalAlignment = Alignment.CenterVertically) { Text(if (pairs.size == 1) "1 pair free" else "${pairs.size} pairs free", Modifier.weight(1f), fontSize = 13.sp, color = Look.InkSoft); EastOptionsButton(opts, store, size = 34.dp, about = "Dim the tiles that cannot be taken yet") } })
        },
        tools = { m, wide ->
            ToolGrid(m, wide,
                { ToolTile(it, Icons.AutoMirrored.Rounded.Undo, "Undo", ready = MahjongTiles.canUndo(now) && fly == null && !closed) { now = MahjongTiles.undo(now); chosen = null; hint = null; store.playClip("tile_lift.wav", 0, .6f) } },
                { ToolTile(it, Icons.Rounded.Lightbulb, "Hint", active = hint != null, ready = !done && !stuck && fly == null) {
                    if (hint == null) {
                        store.playTap()
                        hint = MahjongTiles.hint(now)
                        chosen = null
                        if (hint != null && !friends) now = now.copy(helps = now.helps + 1)
                    }
                } },
                { if (!state.dailyModeActive) FriendsTool(it, store, game.id, mode) },
                { if (friends) ToolTile(it, Icons.Rounded.Shuffle, "New", ready = now.steps.isNotEmpty()) { store.playTap(); start(MahjongTiles.new(level, Random.nextInt(1, 1_000_000), false, true)) } else if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless) })
        }
    ) { _ ->
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val density = LocalDensity.current; val ink = rememberTextMeasurer(); val W = constraints.maxWidth.toFloat(); val H = constraints.maxHeight.toFloat()
            val sp = remember(now.layout, W, H) { MahjongSpace(now.layout, W * .96f, H * .94f) }; SideEffect { spaceNow = sp }
            val set = remember(sp.tw) { MahjongPictures.of(sp.tw, density, ink) }; val pulse = rememberPulse(hint != null || chosen != null); val dim = opts.showMoves
            val table = remember(W, H) { boardPicture(W.toInt().coerceAtLeast(1), H.toInt().coerceAtLeast(1), density) { drawTeaTable() } }
            val liveOn by rememberUpdatedState(on); val liveFree by rememberUpdatedState(free); val liveKinds by rememberUpdatedState(kinds); val busy by rememberUpdatedState(fly != null || done || closed)
            val dim0 = Offset(W * .02f, H * .03f)
            Canvas(Modifier.fillMaxSize().semantics { contentDescription = "Mahjong tiles. $left tiles left, ${pairs.size} free pairs." }.pointerInput(sp) {
                awaitEachGesture {
                    val down = awaitFirstDown(); if (busy) return@awaitEachGesture; down.consume()
                    val i = sp.at(down.position - dim0, liveOn) ?: run { chosen = null; return@awaitEachGesture }
                    if (!liveFree[i]) {
                        if (level <= 2) store.showToast("Choose an uncovered tile with a free left or right edge.")
                        nudged = i; store.playClip("tile_lift.wav", -6, .25f); scope.launch { nudge.snapTo(1f); nudge.animateTo(0f, tween(320)) }; return@awaitEachGesture }
                    val was = chosen
                    when {
                        was == null || was == i -> { chosen = if (was == i) null else i; hint = null; store.playClip("tile_lift.wav", 0, .7f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                        MahjongTiles.alike(liveKinds[was], liveKinds[i]) -> take(was, i)
                        else -> { chosen = i; hint = null; store.playClip("tile_lift.wav", 2, .6f) }
                    }
                }
            }) {
                drawImage(table)
                translate(dim0.x, dim0.y) {
                    val order = sp.sp.indices.sortedWith(compareBy({ sp.sp[it].z }, { sp.sp[it].y }, { sp.sp[it].x }))
                    val e = enter.value; val sh = shuffleRun.value
                    with(set) {
                        for (i in order) {
                            if (!on[i]) continue; val s = sp.sp[i]; var o = sp.corner(i)
                            if (e < 1f) { val late = s.z * .12f + (s.x - sp.minX) / sp.cols.toFloat() * .3f; val t = ((e - late) / .4f).coerceIn(0f, 1f); if (t <= 0f) continue; o -= Offset(0f, (1 - t) * (1 - t) * sp.th * 1.4f); tile(kinds[i], o, 1f, t); continue }
                            if (sh < 1f) { val k = sin(sh * PI.toFloat()); o += Offset(cos(i * 1.7f) * sp.tw * .3f * k, sin(i * 2.3f) * sp.th * .2f * k) }
                            if (i == nudged && nudge.value > 0f) o += Offset(sin(nudge.value * 18f) * sp.tw * .05f * nudge.value, 0f)
                            val lifted = i == chosen || (hint?.let { it.first == i || it.second == i } == true)
                            if (lifted) o -= Offset(0f, sp.tw * .08f)
                            if (s.z > 0) for (q in 1..3) drawRoundRect(Color(0xFF2A1A0C).copy(alpha = .10f), o + Offset(sp.tw * (.05f + q * .04f), sp.tw * (.06f + q * .04f)), Size(sp.tw, sp.th), CornerRadius(sp.tw * .14f))
                            tile(kinds[i], o, 1f, 1f, if (dim && !free[i]) ColorFilter.tint(Color(0xFF3B2A1A).copy(alpha = .30f), BlendMode.SrcAtop) else null)
                            if (i == chosen) drawRoundRect(Color(0xFFFFC93C).copy(alpha = .55f + .35f * pulse()), o, Size(sp.tw, sp.th), CornerRadius(sp.tw * .12f), style = Stroke(sp.tw * .07f))
                            else if (lifted) drawRoundRect(Color(0xFF4FD08A).copy(alpha = .5f + .4f * pulse()), o, Size(sp.tw, sp.th), CornerRadius(sp.tw * .12f), style = Stroke(sp.tw * .07f))
                        }
                        fly?.let { f -> val k = flight.value; val a = sp.corner(f.a); val b = sp.corner(f.b); val m = (a + b) / 2f - Offset(0f, sp.th * .6f)
                            val t = (k / .45f).coerceIn(0f, 1f); val fade = ((k - .55f) / .45f).coerceIn(0f, 1f)
                            tile(f.ka, boardGlide(a, m - Offset(sp.tw * .55f, 0f), t), 1f + .1f * t, 1f - fade); tile(f.kb, boardGlide(b, m + Offset(sp.tw * .55f, 0f), t), 1f + .1f * t, 1f - fade) }
                    }
                }
            }
            SparkLayer(sparks, Modifier.fillMaxSize())
            EastGoalBanner(now.steps.isEmpty(), if (friends) "Take turns. Each pair you take scores a point." else "Clear every tile, two alike at a time.")
            if (stuck && fly == null && !closed) AskCard("No pairs left", "Shuffle the tiles that are left? They can still all be cleared.", listOf("Shuffle" to { shuffle() }) + (if (MahjongTiles.canUndo(now)) listOf("Undo" to { now = MahjongTiles.undo(now) }) else emptyList())) { }
            if (ready && done && !closed) {
                val p = now.points; val title = if (!friends) "All clear!" else if (p[0] == p[1]) "A draw!" else "Player ${if (p[0] > p[1]) 1 else 2} wins!"
                RoundCard(true, 0, Mood.HAPPY, title, if (friends) "Pairs: ${p[0]} to ${p[1]}" else "$layoutName cleared", null, "" to "", "Next heap") { store.playTap(); start(MahjongTiles.new(level, Random.nextInt(1, 1_000_000), endless, friends)) }
            }
        }
    }
}

// ==================== COVER AND GUIDE ====================

internal val MahjongCover: DrawScope.(TextMeasurer) -> Unit = { ink ->
    val tw = minOf(size.width, size.height) * .30f; val th = tw * 1.3f; val d = tw * .14f; val c = center
    rotate(-6f, c) { drawMahjongTile(32, c + Offset(-tw * 1.25f, -th * .42f), tw, th, d, ink); drawMahjongTile(34, c + Offset(tw * .25f, -th * .42f), tw, th, d, ink); drawMahjongTile(4, c + Offset(-tw * .5f, -th * .62f), tw, th, d, ink) }
}

private fun mjEase(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

internal val MahjongGuide = listOf(
    GuidePage("Take two alike", "Touch two matching tiles to take them away. Clear the whole heap to win.", 4.2f) { t, ink ->
        val tw = size.minDimension * .2f; val th = tw * 1.3f; val d = tw * .14f; val k = mjEase(t, 1.6f, 2.4f)
        val a = Offset(size.width * .2f, size.height * .4f); val b = Offset(size.width * .62f, size.height * .4f); val m = Offset(size.width / 2 - tw / 2, size.height * .12f)
        drawMahjongTile(13, Offset(size.width * .41f, size.height * .4f), tw, th, d, ink)
        for ((o, kind) in listOf(a to 31, b to 31)) { val p = boardGlide(o, m, k); drawMahjongTile(kind, p - Offset(0f, if (t > .6f && k == 0f) tw * .08f else 0f), tw, th, d, ink); if (k < .1f && t > .6f) drawRoundRect(Color(0xFFFFC93C), p - Offset(0f, tw * .08f), Size(tw, th), CornerRadius(tw * .12f), style = Stroke(tw * .06f), alpha = 1f - k * 10f) }
        finger(this, if (t < 1.1f) a + Offset(tw * .6f, th * .7f) else b + Offset(tw * .6f, th * .7f), t)
    },
    GuidePage("Only free tiles", "A tile is free when nothing lies on it and its left or right side is open.", 4.4f) { t, ink ->
        val tw = size.minDimension * .17f; val th = tw * 1.3f; val d = tw * .14f; val y = size.height * .36f; val x0 = size.width / 2 - tw * 1.5f
        for (i in 0..2) drawMahjongTile(listOf(2, 20, 11)[i], Offset(x0 + i * tw, y), tw, th, d, ink)
        drawMahjongTile(38, Offset(x0 + tw * .5f - tw * .12f, y - tw * .1f), tw, th, d, ink)
        val pulse = .5f + .5f * sin(t * 4f); drawRoundRect(Color(0xFF4FD08A).copy(alpha = pulse), Offset(x0 + tw * 2, y), Size(tw, th), CornerRadius(tw * .12f), style = Stroke(tw * .06f)); drawRoundRect(Color(0xFF4FD08A).copy(alpha = pulse), Offset(x0 + tw * .38f, y - tw * .1f), Size(tw, th), CornerRadius(tw * .12f), style = Stroke(tw * .06f))
    },
    GuidePage("Flowers and seasons", "Any flower goes with any flower, and any season with any season. Every other tile needs its twin.", 4.2f) { t, ink ->
        val tw = size.minDimension * .17f; val th = tw * 1.3f; val d = tw * .14f; val n = ((t / 4.2f) * 4).toInt().coerceIn(0, 3)
        for (i in 0..3) drawMahjongTile(34 + i, Offset(size.width * (.1f + i * .21f), size.height * (.18f - if (i == n) .02f else 0f)), tw, th, d, ink)
        for (i in 0..3) drawMahjongTile(38 + i, Offset(size.width * (.1f + i * .21f), size.height * (.55f - if (i == (n + 2) % 4) .02f else 0f)), tw, th, d, ink)
    },
    GuidePage("Never stuck", "Every heap can be cleared. Stuck? Shuffle the rest, undo, or ask for a hint. Two can race for pairs.", 4f) { t, ink ->
        val tw = size.minDimension * .17f; val th = tw * 1.3f; val d = tw * .14f; val k = sin((t / 4f) * 2 * PI.toFloat())
        for (i in 0..4) drawMahjongTile(listOf(0, 9, 18, 27, 33)[(i + (t * .8f).toInt()) % 5], Offset(size.width / 2 - tw * 2.5f + i * tw + cos(i * 1.7f) * tw * .25f * k, size.height * .38f + sin(i * 2.3f) * th * .18f * k), tw, th, d, ink)
    }
)

private fun finger(d: DrawScope, at: Offset, t: Float) = with(d) { drawFinger(at, size.minDimension * .12f, 1f, (t % 1.1f) < .3f) }
