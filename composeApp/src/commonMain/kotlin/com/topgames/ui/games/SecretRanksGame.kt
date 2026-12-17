package com.topgames.ui.games

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Shield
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
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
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
import androidx.compose.ui.unit.IntOffset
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

internal val SecretNames = "Sun" to "Moon"
private val SunGold = Color(0xFFE9A72E); private val SunDeep = Color(0xFF9C5A12); private val MoonBlue = Color(0xFF4058B0); private val MoonDeep = Color(0xFF1E2A66)

// ==================== PIECES ====================

/** The mark for each rank, drawn in [ink] in a box of size [u] round [c]. */
internal fun DrawScope.drawSecretMark(rank: Int, c: Offset, u: Float, ink: Color) {
    val w = u * .10f; val st = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round)
    when (rank) {
        1 -> { val eye = Path().apply { moveTo(c.x - u * .42f, c.y); quadraticTo(c.x, c.y - u * .40f, c.x + u * .42f, c.y); quadraticTo(c.x, c.y + u * .40f, c.x - u * .42f, c.y); close() }; drawPath(eye, ink, style = st); drawCircle(ink, u * .13f, c); val hood = Path().apply { moveTo(c.x - u * .44f, c.y - u * .12f); quadraticTo(c.x, c.y - u * .62f, c.x + u * .44f, c.y - u * .12f) }; drawPath(hood, ink, style = st) }
        2 -> for (i in 0..1) { val x = c.x - u * .22f + i * u * .26f; val p = Path().apply { moveTo(x - u * .14f, c.y - u * .30f); lineTo(x + u * .14f, c.y); lineTo(x - u * .14f, c.y + u * .30f) }; drawPath(p, ink, style = Stroke(w * 1.2f, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
        3 -> { drawLine(ink, c + Offset(-u * .26f, u * .34f), c + Offset(u * .18f, -u * .22f), w * 1.2f, StrokeCap.Round); val head = Path().apply { moveTo(c.x - u * .12f, c.y - u * .40f); quadraticTo(c.x + u * .26f, c.y - u * .36f, c.x + u * .40f, c.y - u * .02f) }; drawPath(head, ink, style = Stroke(w * 1.3f, cap = StrokeCap.Round)) }
        4 -> { drawArc(ink, -70f, 140f, false, c - Offset(u * .58f, u * .36f), Size(u * .72f, u * .72f), style = st); drawLine(ink, c + Offset(-u * .10f, -u * .32f), c + Offset(-u * .10f, u * .32f), w * .6f); drawLine(ink, c + Offset(-u * .34f, 0f), c + Offset(u * .36f, 0f), w, StrokeCap.Round); val tip = Path().apply { moveTo(c.x + u * .40f, c.y); lineTo(c.x + u * .26f, c.y - u * .09f); lineTo(c.x + u * .26f, c.y + u * .09f); close() }; drawPath(tip, ink) }
        5 -> { drawLine(ink, c + Offset(0f, -u * .40f), c + Offset(0f, u * .14f), w * 1.4f, StrokeCap.Round); drawLine(ink, c + Offset(-u * .20f, u * .14f), c + Offset(u * .20f, u * .14f), w, StrokeCap.Round); drawLine(ink, c + Offset(0f, u * .16f), c + Offset(0f, u * .36f), w * 1.1f, StrokeCap.Round); drawCircle(ink, w * .9f, c + Offset(0f, u * .40f)) }
        6 -> { val sh = Path().apply { moveTo(c.x - u * .32f, c.y - u * .36f); lineTo(c.x + u * .32f, c.y - u * .36f); lineTo(c.x + u * .30f, c.y + u * .02f); quadraticTo(c.x + u * .20f, c.y + u * .30f, c.x, c.y + u * .42f); quadraticTo(c.x - u * .20f, c.y + u * .30f, c.x - u * .30f, c.y + u * .02f); close() }; drawPath(sh, ink, style = st); drawLine(ink, c + Offset(0f, -u * .26f), c + Offset(0f, u * .28f), w * .8f); drawLine(ink, c + Offset(-u * .22f, -u * .06f), c + Offset(u * .22f, -u * .06f), w * .8f) }
        7 -> { drawLine(ink, c + Offset(-u * .30f, u * .40f), c + Offset(u * .24f, -u * .34f), w, StrokeCap.Round); val tip = Path().apply { moveTo(c.x + u * .34f, c.y - u * .46f); lineTo(c.x + u * .14f, c.y - u * .34f); lineTo(c.x + u * .26f, c.y - u * .22f); close() }; drawPath(tip, ink); val flag = Path().apply { moveTo(c.x + u * .12f, c.y - u * .18f); lineTo(c.x + u * .40f, c.y - u * .04f); lineTo(c.x + u * .04f, c.y - u * .06f); close() }; drawPath(flag, ink) }
        8 -> { val helm = Path().apply { moveTo(c.x - u * .30f, c.y + u * .34f); lineTo(c.x - u * .30f, c.y - u * .08f); quadraticTo(c.x - u * .30f, c.y - u * .42f, c.x, c.y - u * .42f); quadraticTo(c.x + u * .30f, c.y - u * .42f, c.x + u * .30f, c.y - u * .08f); lineTo(c.x + u * .30f, c.y + u * .34f); close() }; drawPath(helm, ink, style = st); drawLine(ink, c + Offset(-u * .22f, -u * .04f), c + Offset(u * .22f, -u * .04f), w * 1.2f, StrokeCap.Round); drawLine(ink, c + Offset(0f, u * .02f), c + Offset(0f, u * .30f), w * .7f) }
        9 -> { val hat = Path().apply { moveTo(c.x - u * .38f, c.y + u * .30f); quadraticTo(c.x - u * .05f, c.y + u * .14f, c.x + u * .06f, c.y - u * .44f); quadraticTo(c.x + u * .12f, c.y + u * .10f, c.x + u * .38f, c.y + u * .30f); close() }; drawPath(hat, ink, style = st); drawLine(ink, c + Offset(-u * .44f, u * .32f), c + Offset(u * .44f, u * .32f), w * 1.2f, StrokeCap.Round); val p = Path(); raceStar(p, c + Offset(-u * .02f, u * .02f), u * .11f); drawPath(p, ink) }
        10 -> { val wing = Path().apply { moveTo(c.x - u * .44f, c.y + u * .18f); quadraticTo(c.x - u * .30f, c.y - u * .40f, c.x + u * .40f, c.y - u * .40f); quadraticTo(c.x + u * .26f, c.y - u * .16f, c.x + u * .38f, c.y - u * .02f); quadraticTo(c.x + u * .16f, c.y - u * .04f, c.x + u * .20f, c.y + u * .14f); quadraticTo(c.x, c.y + u * .06f, c.x - u * .02f, c.y + u * .24f); quadraticTo(c.x - u * .22f, c.y + u * .10f, c.x - u * .44f, c.y + u * .18f); close() }; drawPath(wing, ink); drawLine(ink, c + Offset(-u * .44f, u * .18f), c + Offset(-u * .10f, u * .42f), w, StrokeCap.Round) }
        11 -> { drawCircle(ink, u * .22f, c, style = st); for (i in 0 until 8) { val a = i * PI.toFloat() / 4; val d = Offset(cos(a), sin(a)); drawLine(ink, c + d * (u * .22f), c + d * (u * .42f), w, StrokeCap.Round) }; drawCircle(ink, u * .07f, c) }
        12 -> { drawLine(ink, c + Offset(-u * .24f, -u * .42f), c + Offset(-u * .24f, u * .42f), w * 1.1f, StrokeCap.Round); val f = Path().apply { moveTo(c.x - u * .22f, c.y - u * .40f); quadraticTo(c.x + u * .05f, c.y - u * .50f, c.x + u * .40f, c.y - u * .30f); lineTo(c.x + u * .40f, c.y + u * .02f); quadraticTo(c.x + u * .05f, c.y - u * .18f, c.x - u * .22f, c.y - u * .08f); close() }; drawPath(f, ink) }
    }
}

/** The emblem on the back of each side's pieces: a sun or a moon. */
internal fun DrawScope.drawSecretEmblem(side: Int, c: Offset, u: Float, ink: Color) {
    if (side == 0) { drawCircle(ink, u * .20f, c); for (i in 0 until 10) { val a = i * PI.toFloat() / 5; val d = Offset(cos(a), sin(a)); drawLine(ink, c + d * (u * .28f), c + d * (u * .40f), u * .06f, StrokeCap.Round) } }
    else { val m = Path().apply { addOval(Rect(c, u * .32f)) }; val cut = Path().apply { addOval(Rect(c + Offset(u * .16f, -u * .10f), u * .30f)) }; drawPath(Path().apply { op(m, cut, PathOperation.Difference) }, ink); for ((dx, dy, r) in listOf(Triple(.28f, .22f, .06f), Triple(.36f, -.02f, .04f))) { val p = Path(); raceStar(p, c + Offset(u * dx, u * dy), u * r * 1.8f, 4, .4f); drawPath(p, ink) } }
}

/** A standing wooden block: [face] shows the rank to its owner, otherwise the back with the emblem. */
internal fun DrawScope.drawSecretPiece(side: Int, rank: Int, face: Boolean, c: Offset, w: Float, ink: TextMeasurer?, mine: Boolean = true) {
    val h = w * .92f; val depth = w * .14f; val o = c - Offset(w / 2, h / 2); val r = CornerRadius(w * .16f)
    val body = if (side == 0) SunGold else MoonBlue; val deep = if (side == 0) SunDeep else MoonDeep
    drawRoundRect(deep, o + Offset(0f, depth), Size(w, h), r)
    drawRoundRect(Brush.verticalGradient(listOf(lerp(body, Color.White, .22f), body, lerp(body, deep, .25f)), o.y, o.y + h), o, Size(w, h), r)
    drawRoundRect(Color.White.copy(alpha = .30f), o + Offset(w * .05f, h * .04f), Size(w * .90f, h * .12f), CornerRadius(w * .1f))
    if (!face) { drawSecretEmblem(side, c + Offset(0f, h * .02f), w * .78f, lerp(body, Color.White, .78f).copy(alpha = .92f)); drawRoundRect(deep.copy(alpha = .5f), o, Size(w, h), r, style = Stroke(w * .03f)); return }
    val plate = Rect(o + Offset(w * .10f, h * .10f), Size(w * .80f, h * .80f)); drawRoundRect(Color(0xFFFFF7E8), plate.topLeft, plate.size, CornerRadius(w * .10f))
    val markInk = if (rank >= 11) Color(0xFF4A2A18) else if (side == 0) Color(0xFF7A3E06) else Color(0xFF1F2E78)
    drawSecretMark(rank, plate.center - Offset(if (rank <= 10) plate.width * .08f else 0f, plate.height * (if (rank <= 10) .08f else 0f)), plate.width * (if (rank <= 10) .86f else 1f), markInk)
    if (ink != null && rank <= 10) { val m = ink.measure("$rank", TextStyle(markInk, fontSize = (w * .30f / density).sp, fontWeight = FontWeight.Black)); drawText(m, topLeft = Offset(plate.right - m.size.width - plate.width * .02f, plate.bottom - m.size.height * .88f)) }
    if (!mine) drawRoundRect(Color.White.copy(alpha = .9f), o, Size(w, h), r, style = Stroke(w * .05f)) else drawRoundRect(deep.copy(alpha = .5f), o, Size(w, h), r, style = Stroke(w * .03f))
}

private class SecretSet(val w: Float, density: Density, ink: TextMeasurer) {
    private val s = (w * 1.25f).toInt()
    private val pics = Array(2) { side -> Array(14) { k -> boardPicture(s, s, density) { when (k) { 0 -> drawSecretPiece(side, 0, false, Offset(s / 2f, s / 2f - w * .06f), w, null); 13 -> drawSecretPiece(side, 0, false, Offset(s / 2f, s / 2f - w * .06f), w, null); else -> drawSecretPiece(side, k, true, Offset(s / 2f, s / 2f - w * .06f), w, ink, mine = true) } } } }
    private val seen = Array(2) { side -> Array(13) { k -> if (k == 0) null else boardPicture(s, s, density) { drawSecretPiece(side, k, true, Offset(s / 2f, s / 2f - w * .06f), w, ink, mine = false) } } }
    /** [face] false draws the back; [theirs] marks a face the other side has shown. */
    fun DrawScope.piece(side: Int, rank: Int, face: Boolean, c: Offset, scale: Float = 1f, alpha: Float = 1f, lift: Float = 0f, theirs: Boolean = false) {
        if (alpha <= 0f) return
        drawContact(c + Offset(w * .05f * (1 + lift), w * (.40f + .10f * lift)), w * .62f * scale * (1 + .2f * lift), w * .30f * scale, .45f * alpha * (1 - .4f * lift))
        val img = if (!face) pics[side][0] else if (theirs) seen[side][rank]!! else pics[side][rank]
        putPicture(img, c - Offset(0f, w * .45f * lift), s * scale, s * scale, alpha)
    }
}
private object SecretPictures { private val sets = LinkedHashMap<Int, SecretSet>(); fun of(w: Float, d: Density, ink: TextMeasurer) = sets.getOrPut(w.toInt()) { if (sets.size > 5) sets.remove(sets.keys.first()); SecretSet(w, d, ink) } }

// ==================== FIELD ====================

internal class SecretSpace(val width: Float, val turned: Boolean) {
    val edge = width * .035f; val c = (width - edge * 2) / 10
    fun mid(s: Int): Offset { val r = s / 10; val col = s % 10; val vr = if (turned) 9 - r else r; val vc = if (turned) 9 - col else col; return Offset(edge + (vc + .5f) * c, edge + (vr + .5f) * c) }
    fun at(p: Offset): Int? { if (p.x < edge || p.y < edge) return null; val x = ((p.x - edge) / c).toInt(); val y = ((p.y - edge) / c).toInt(); if (x !in 0..9 || y !in 0..9) return null; val r = if (turned) 9 - y else y; val col = if (turned) 9 - x else x; return r * 10 + col }
}

/** A meadow of soft green squares in a wooden frame, with two lakes, reeds and ripples. */
private fun DrawScope.drawSecretField(sp: SecretSpace) {
    val w = size.width; val c = sp.c; drawWoodFrame(Rect(0f, 0f, w, w), sp.edge, Woods.Walnut, brass = false)
    for (r in 0..9) for (col in 0..9) {
        val o = Offset(sp.edge + col * c, sp.edge + r * c); val k = (r * 7 + col * 13) % 5
        val g = if ((r + col) % 2 == 0) Color(0xFF8DBE6A) else Color(0xFF82B460); drawRect(lerp(g, Color(0xFF6FA24E), k * .04f), o, Size(c, c))
        for (i in 0..2) { val p = o + Offset(c * ((k * 31 + i * 47) % 100) / 100f, c * ((k * 17 + i * 61 + r * 13) % 100) / 100f); drawLine(Color(0xFF5D8F3E).copy(alpha = .35f), p, p + Offset(c * .03f, -c * .09f), c * .02f, StrokeCap.Round) }
    }
    for (i in 1..9) { drawLine(Color(0xFF4F7F32).copy(alpha = .45f), Offset(sp.edge + i * c, sp.edge), Offset(sp.edge + i * c, sp.edge + 10 * c), c * .02f); drawLine(Color(0xFF4F7F32).copy(alpha = .45f), Offset(sp.edge, sp.edge + i * c), Offset(sp.edge + 10 * c, sp.edge + i * c), c * .02f) }
    for (x0 in listOf(2, 6)) {
        val o = Offset(sp.edge + x0 * c, sp.edge + 4 * c); val lake = Rect(o + Offset(c * .06f, c * .06f), Size(c * 1.88f, c * 1.88f))
        drawRoundRect(Color(0xFF3F6B2A).copy(alpha = .5f), lake.topLeft + Offset(0f, c * .04f), lake.size, CornerRadius(c * .6f))
        drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF7FC4E8), Color(0xFF3D8FC2), Color(0xFF2A6FA3)), lake.top, lake.bottom), lake.topLeft, lake.size, CornerRadius(c * .6f))
        for (i in 0..3) { val y = lake.top + lake.height * (.25f + i * .17f); drawArc(Color.White.copy(alpha = .35f), 200f, 140f, false, Offset(lake.left + lake.width * (.2f + (i % 2) * .25f), y), Size(lake.width * .35f, c * .2f), style = Stroke(c * .03f, cap = StrokeCap.Round)) }
        for (i in 0..4) { val b = Offset(lake.left + lake.width * (.06f + i * .05f), lake.bottom - c * .04f); drawLine(Color(0xFF4E7A2E), b, b + Offset(c * (i - 2) * .03f, -c * (.22f + (i % 2) * .1f)), c * .03f, StrokeCap.Round) }
        drawRoundRect(Color(0xFF2A5A86).copy(alpha = .6f), lake.topLeft, lake.size, CornerRadius(c * .6f), style = Stroke(c * .03f))
    }
}

// ==================== SCREEN ====================

private class SecretShow(val step: SecretStep, val before: IntArray, val shownBefore: BooleanArray)

@Composable
internal fun SecretRanksGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) { val mode = boardMode(game.id, state); key(mode) { SecretRanksTable(game, state, store, mode) } }

@Composable
private fun SecretRanksTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, mode: BoardMode) {
    val session = state.gameSessionKey; val friends = mode == BoardMode.FRIENDS; val endless = mode == BoardMode.ENDLESS; val slot = mode.slot(game.id)
    val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<SecretState>(store, slot, session) { it.friend == friends && it.endless == endless && (mode != BoardMode.LEVELS || it.level == level) && it.start.size == 100 }
    var now by remember(session) { mutableStateOf(saved ?: SecretRanks.new(level, Random.nextInt(1, 1_000_000), endless, friends)) }
    var closed by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, slot, session, inProgress = !closed) { now }
    val opts = rememberEastOptions(store, state)

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }; val fx = rememberEastFx(session); val word = remember(session) { RaceWord() }
    val field = remember(now.moves, now.start) { SecretRanks.field(now) }; val legal = remember(field) { if (now.ready) field.legal().toList() else emptyList() }
    val end = remember(field, now.ready) { if (now.ready) field.ended() else null }
    val sunMoves = field.side == 0
    /** Who is arranging: Sun first, then Moon with friends; you alone against the computer. */
    val arranging: Int? = if (now.ready) null else if (friends) (if (now.sunReady) 1 else 0) else (if (now.sun) 0 else 1)
    var seen by remember(session) { mutableStateOf(-1) }
    val turnSide = arranging ?: (if (sunMoves) 0 else 1)
    val me = if (!friends) (if (now.sun) 0 else 1) else if (end != null) seen.coerceIn(0, 1) else turnSide
    val covered = friends && end == null && turnSide != seen
    val mine = friends || (sunMoves == now.sun)

    var chosen by remember(session) { mutableStateOf<Int?>(null) }
    var show by remember(session) { mutableStateOf<SecretShow?>(null) }; val run = remember(session) { Animatable(1f) }; val clash = remember(session) { Animatable(1f) }; val lift = remember(session) { Animatable(0f) }
    var hint by remember(session) { mutableStateOf<Int?>(null) }; var thinking by remember(session) { mutableStateOf(false) }
    var ready by remember(session) { mutableStateOf(end != null) }; var ranksOpen by remember { mutableStateOf(false) }
    var spaceNow by remember { mutableStateOf<SecretSpace?>(null) }
    val busy = show != null

    fun start(next: SecretState) { now = next; chosen = null; hint = null; show = null; ready = false; seen = -1 }
    fun play(m: Int) {
        val before = field.sq.copyOf(); val shownBefore = field.shown.copyOf()
        val f = SecretRanks.field(now); val step = f.make(m); var next = SecretRanks.play(now, m); val over = f.ended()
        if (over != null && mode != BoardMode.LEVELS) {
            val bottomWon = if (over == SecretEnd.DRAW) null else (over == SecretEnd.SUN) == (if (friends) true else now.sun)
            next = next.copy(tally = when (bottomWon) { true -> next.tally.youWon(); false -> next.tally.theyWon(); null -> next.tally.drawn() })
            if (endless && bottomWon == true) store.updateVaultBestScore(game, SecretRanks.score(next, next.strength))
        }
        show = SecretShow(step, before, shownBefore); now = next; chosen = null; hint = null
        fx.job = {
            run.snapTo(0f); clash.snapTo(if (step.result == 2) 1f else 0f); store.playClip("board_lift.wav", 0, .45f)
            val far = kotlin.math.abs(step.from / 10 - step.to / 10) + kotlin.math.abs(step.from % 10 - step.to % 10)
            run.animateTo(1f, tween((200 + 40 * far).coerceAtMost(520), easing = FastOutSlowInEasing))
            if (step.result != 2) {
                store.playClip("wood_capture_thock.wav"); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                val a = step.mover and 15; val d = step.foe and 15; val sp = spaceNow
                val words = when { d == SecretRank.BANNER -> "The banner is taken!"; d == SecretRank.TRAP && a == SecretRank.DIGGER -> "Digger clears the trap"; d == SecretRank.TRAP -> "${SecretRank.Names[a]} hits a trap"; a == SecretRank.SHADOW && d == SecretRank.DRAGON -> "Shadow fells the Dragon!"; step.result == 1 -> "${SecretRank.Names[a]} beats ${SecretRank.Names[d]}"; step.result == 0 -> "${SecretRank.Names[a]} and ${SecretRank.Names[d]} both fall"; else -> "${SecretRank.Names[d]} holds against ${SecretRank.Names[a]}" }
                if (sp != null) { scope.launch { word.say(words, sp.mid(step.to) - Offset(0f, sp.c * 1.3f)) }; sparks.burst(sp.mid(step.to), if (step.result == 1) (if (step.mover shr 4 == 0) SunGold else MoonBlue) else (if (step.foe shr 4 == 0) SunGold else MoonBlue), sp.c, 10) }
                clash.animateTo(1f, tween(1500, easing = LinearEasing))
                if (d == SecretRank.BANNER) store.playClip("board_crown.wav")
            } else store.playClip("board_place_${1 + next.moves.size % 3}.wav", 0, .8f)
            show = null; haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    ComputerTurn(now.moves.size, !friends && now.ready && !mine && end == null && !closed, { thinking = it }, { busy }, 520, think = { _ -> val s = now; SecretRanks.think(s, if (endless) s.strength else s.level) }) { m -> if (m != 0 && m in legal) play(m) }
    LaunchedEffect(end) {
        if (end == null) { ready = false; return@LaunchedEffect }
        if (ready && mode != BoardMode.LEVELS) return@LaunchedEffect
        while (show != null) delay(30); delay(900)
        if (mode != BoardMode.LEVELS || end == SecretEnd.DRAW) { ready = true; return@LaunchedEffect }
        closed = true
        val won = (end == SecretEnd.SUN) == now.sun
        if (won) store.recordVaultWin(game, SecretRanks.score(now), "You took the banner!", SecretRanks.stars(now))
        else store.recordVaultLoss(game, "Your banner is taken", "Guard the banner with traps, and keep your Dragon safe from the Shadow. You can undo a move.")
    }

    val strength = if (endless) now.strength else level; val winner: Boolean? = when (end) { SecretEnd.SUN -> true; SecretEnd.MOON -> false; else -> null }
    val bottomSun = if (friends) me == 0 else now.sun
    val free by rememberUpdatedState(now.ready && mine && end == null && !thinking && !busy && !covered); val moves by rememberUpdatedState(legal); val live by rememberUpdatedState(field)
    val arrange by rememberUpdatedState(arranging != null && !covered); val meNow by rememberUpdatedState(me)

    DuelTable(game, state, store, mode, strength, SecretNames, bottomSun, if (end == null && now.ready) sunMoves else null,
        line = { first -> val side = if (first) 0 else 1
            if (arranging != null) (if (arranging == side) "Arranging" else if (friends && side == 0) "Army set" else if (!friends && side != me) "Army set" else "Waiting")
            else duelLine(if (winner != null) (if (winner == first) "Took the banner" else "Banner lost") else if (end != null) "A draw" else null, mode, first == bottomSun, first == sunMoves, false, null, level, strength) },
        mood = { first -> if (winner == null) Mood.CALM else if (winner == first) Mood.HAPPY else Mood.SAD }, thinking = thinking, started = now.moves.isNotEmpty() || now.ready,
        canUndo = !friends && SecretRanks.canUndo(now) && !thinking && !closed && !busy && (end == null || !ready), onUndo = { now = SecretRanks.undo(now); chosen = null; hint = null; store.playClip("board_slide.wav") },
        canHint = free, hinting = hint != null, onHint = { store.playTap(); val m = SecretRanks.hint(now); if (m != 0) { hint = m; chosen = null; now = now.copy(helps = now.helps + 1) } }, onTurn = null,
        pickSide = false, askLine = "Each side gets a fresh army. Sun moves first.", answers = if (friends) listOf("New game" to true) else listOf("Play Sun" to true, "Play Moon" to false),
        onAgain = { sun -> start(SecretRanks.new(level, Random.nextInt(1, 1_000_000), endless, friends).copy(sun = sun || friends, tally = now.tally, strength = now.strength)) },
        swatch = { first -> { drawCircle(if (first) SunGold else MoonBlue, size.minDimension / 2); drawSecretEmblem(if (first) 0 else 1, center, size.minDimension * .9f, Color.White) } },
        right = { first -> if (first == bottomSun) { LookIcon(Icons.Rounded.Shield, "Ranks", plain = true, size = 40.dp) { store.playTap(); ranksOpen = true }; EastOptionsButton(opts, store) } }
    ) { _ ->
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val density = LocalDensity.current; val ink = rememberTextMeasurer(); val side = minOf(constraints.maxWidth, constraints.maxHeight).toFloat()
            val turned = me == 1; val sp = remember(side, turned) { SecretSpace(side, turned) }; SideEffect { spaceNow = sp }
            val grass = remember(side) { boardPicture(side.toInt(), side.toInt(), density) { drawSecretField(SecretSpace(side, false)) } }
            val set = remember(sp) { SecretPictures.of(sp.c * .80f, density, ink) }; val pulse = rememberPulse(hint != null || arranging != null); val showMoves = opts.showMoves
            val drift by rememberInfiniteTransition(label = "drift").animateFloat(0f, 1f, infiniteRepeatable(tween(18000, easing = LinearEasing), RepeatMode.Reverse), label = "drift")
            Box(Modifier.size(with(density) { side.toDp() })) {
                Canvas(Modifier.fillMaxSize().semantics { contentDescription = "Secret Ranks field. " + (if (arranging != null) "Arrange your army: touch two of your pieces to swap them." else "${if (sunMoves) "Sun" else "Moon"} to move.") }
                    .pointerInput(sp) {
                        awaitEachGesture {
                            val down = awaitFirstDown(); val s = sp.at(down.position) ?: run { chosen = null; return@awaitEachGesture }
                            if (arrange) {
                                down.consume(); val mySide = meNow; if (live.owner(s) != mySide) { chosen = null; return@awaitEachGesture }
                                val was = chosen; if (was == null || was == s) { chosen = if (was == s) null else s; store.playClip("board_lift.wav", 0, .5f); scope.launch { lift.snapTo(0f); lift.animateTo(1f, spring(dampingRatio = .6f, stiffness = 900f)) } }
                                else { now = SecretRanks.swap(now, was, s); chosen = null; store.playClip("board_place_${1 + s % 3}.wav", 0, .7f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                                return@awaitEachGesture
                            }
                            if (!free) return@awaitEachGesture; down.consume()
                            val f = live; val was = chosen; val own = f.owner(s) == f.side && SecretRank.moves(f.rank(s))
                            if (!own) { if (was != null) { val m = moves.firstOrNull { it == was + 100 * s }; if (m != null) play(m) else { chosen = null; store.playClip("board_slide.wav", 0, .4f) } }; return@awaitEachGesture }
                            chosen = if (was == s) null else s; hint = null; store.playClip("board_lift.wav", 0, .6f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); scope.launch { lift.snapTo(0f); lift.animateTo(1f, spring(dampingRatio = .6f, stiffness = 900f)) }
                        }
                    }) {
                    val c = sp.c; val showing = show; val k = run.value
                    drawBoardShadow(Rect(0f, 0f, size.width, size.height), sp.edge * .4f, sp.edge * .6f); drawImage(grass)
                    // Cloud shadows and sun patches drift slowly over the meadow.
                    run { val tau = 2 * PI.toFloat(); for (k in 0..2) { val ph = drift * tau + k * 2.1f; val at = Offset(size.width * (.2f + .3f * k) + cos(ph) * sp.c * 1.2f, size.height * (if (k == 1) .25f else .7f) + sin(ph * .8f) * sp.c * .8f); val r = sp.c * 2.6f
                        drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf((if (Look.dark) Color(0xFFBFD4FF).copy(alpha = .08f) else if (k == 1) Color.Black.copy(alpha = .07f) else Color(0xFFFFF4C8).copy(alpha = .16f)), Color.Transparent), at, r), r, at) } }
                    if (arranging != null && !covered) { for (s in 0 until 100) if (if (me == 0) s >= 60 else s < 40) { val p = sp.mid(s); drawRect(Color.White.copy(alpha = .10f + .06f * pulse()), p - Offset(c / 2, c / 2), Size(c, c)) } }
                    if (!covered) now.moves.lastOrNull()?.let { m -> for ((s, a) in listOf(m % 100 to .35f, m / 100 to .6f)) { val p = sp.mid(s); drawRoundRect(Color(0xFFFFD23F).copy(alpha = a), p - Offset(c * .47f, c * .47f), Size(c * .94f, c * .94f), CornerRadius(c * .12f), style = Stroke(c * .05f)) } }
                    chosen?.let { val p = sp.mid(it); drawRoundRect(Color(0xFFFFF3B0).copy(alpha = .65f), p - Offset(c * .49f, c * .49f), Size(c * .98f, c * .98f), CornerRadius(c * .14f)) }
                    if (showMoves && !covered && arranging == null) chosen?.let { s -> for (m in legal) if (m % 100 == s) { val p = sp.mid(m / 100); if (field.sq[m / 100] == 0) { drawCircle(Color.Black.copy(alpha = .22f), c * .14f, p + Offset(0f, c * .02f)); drawCircle(Color(0xFFFFF6D8), c * .13f, p) } else drawRoundRect(Color(0xFFE5484D), p - Offset(c * .45f, c * .45f), Size(c * .9f, c * .9f), CornerRadius(c * .12f), style = Stroke(c * .06f)) } }
                    with(set) {
                        val sq = showing?.before ?: field.sq; val shownNow = showing?.shownBefore ?: field.shown
                        for (s in (0 until 100).sortedBy { sp.mid(it).y }) {
                            val p = sq[s]; if (p == 0) continue; if (showing != null && (s == showing.step.from || s == showing.step.to)) continue
                            val owner = p shr 4; val rank = p and 15; val face = !covered && (owner == me || shownNow[s] || end != null)
                            val up = s == chosen; piece(owner, rank, face, sp.mid(s), if (up) 1.06f else 1f, 1f, if (up) .4f * lift.value else 0f, theirs = owner != me && face)
                        }
                        if (showing != null) {
                            val st = showing.step; val a = sp.mid(st.from); val b = sp.mid(st.to); val mo = st.mover shr 4; val fo = st.foe shr 4
                            val fight = st.result != 2; val cl = clash.value
                            if (fight) {
                                val reveal = cl > 0f || k >= 1f; val foePlace = b + Offset(0f, 0f)
                                val foeAlpha = if (st.result == 1 || st.result == 0) 1f - ((cl - .55f) / .3f).coerceIn(0f, 1f) else 1f
                                piece(fo, st.foe and 15, reveal || fo == me, foePlace, 1f + .12f * (if (reveal) sin(cl.coerceIn(0f, .4f) / .4f * PI.toFloat()) else 0f), foeAlpha, 0f, theirs = fo != me)
                                val moverAlpha = if (st.result == -1 || st.result == 0) 1f - ((cl - .55f) / .3f).coerceIn(0f, 1f) else 1f
                                val at = if (k < 1f) boardGlide(a, b - (b - a) * .35f, k) else b - (b - a) * (.35f * (1f - ((cl - .55f) / .3f).coerceIn(0f, 1f) * (if (st.result == 1) 1f else 0f)))
                                piece(mo, st.mover and 15, !covered && (mo == me || reveal), at, 1.08f, moverAlpha, if (k < 1f) liftAt(k) * .6f else .15f, theirs = mo != me)
                            } else piece(mo, st.mover and 15, !covered && (mo == me || field.shown[st.to]), boardGlide(a, b, k), 1f + .05f * liftAt(k), 1f, liftAt(k) * .7f, theirs = mo != me)
                        }
                    }
                    hint?.let { m -> drawHintWay(sp.mid(m % 100), sp.mid(m / 100), c, pulse()) }
                    if (covered) drawRect(Color(0xFF1E2A16).copy(alpha = .35f))
                }
                SparkLayer(sparks, Modifier.fillMaxSize()); RaceWordLayer(word, Modifier.fillMaxSize())
                EastGoalBanner(now.moves.isEmpty(), "Arrange your hidden army, then take the rival banner.")
                if (arranging != null && !covered && (friends || arranging == me)) Row(Modifier.align(Alignment.TopCenter).padding(top = with(density) { (sp.edge + sp.c * 1.1f).toDp() }).fillMaxWidth(.84f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LookButton("Shuffle", Modifier.weight(1f), quiet = true, height = 48.dp) { store.playClip("board_slide.wav", 2, .6f); chosen = null; now = SecretRanks.shuffle(now, me, Random.nextInt()) }
                    LookButton("Ready", Modifier.weight(1f), height = 48.dp) { store.playTap(); chosen = null; now = if (friends && arranging == 0) now.copy(sunReady = true) else now.copy(ready = true); store.playClip("board_crown.wav", -4, .5f) }
                }
            }
            if (covered && !busy) AskCard("Pass the phone", if (arranging != null) "${if (turnSide == 0) "Sun" else "Moon"}, arrange your army where your rival cannot see." else "${if (turnSide == 0) "Sun" else "Moon"}, it is your move. Your rival looks away.", listOf("Ready" to { store.playTap(); seen = turnSide })) { }
            DuelRound(ready && end != null && !closed, mode, strength, SecretNames, bottomSun, winner, when (end) { SecretEnd.DRAW -> "Nobody could win"; else -> "The banner fell after ${(now.moves.size + 1) / 2} moves" }, now.tally) {
                store.playTap(); start(if (mode == BoardMode.LEVELS) SecretRanks.new(level, Random.nextInt(1, 1_000_000)) else SecretRanks.next(now, winner?.let { it == now.sun }, Random.nextInt(1, 1_000_000)))
            }
        }
    }
    if (ranksOpen) SecretRanksCard(field, me) { ranksOpen = false }
}

/** Every rank, what it does, and how many the other side still has. */
@Composable
private fun SecretRanksCard(f: SecretField, me: Int, onClose: () -> Unit) {
    val rules = listOf("", "Fells the Dragon if it attacks first", "Runs any distance in a straight line", "Clears traps", "", "", "", "", "", "", "The strongest piece", "Never moves. Fells all but Diggers", "Never moves. Take it to win")
    EastOptionsCard(onClose, "The ranks") {
        Text("Higher beats lower; equal ranks both fall. Numbers left are your rival's.", fontSize = 14.sp, color = Look.InkSoft, modifier = Modifier.padding(horizontal = 4.dp))
        Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            for (k in listOf(10, 9, 8, 7, 6, 5, 4, 3, 2, 1, 11, 12)) Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Canvas(Modifier.size(34.dp)) { drawSecretPiece(me, k, true, center, size.width * .9f, null) }
                Column(Modifier.weight(1f).padding(start = 10.dp)) { Text(if (k <= 10) "$k  ${SecretRank.Names[k]}" else SecretRank.Names[k], fontSize = 16.sp, fontWeight = FontWeight.Black); if (rules[k].isNotEmpty()) Text(rules[k], fontSize = 13.sp, color = Look.InkSoft, lineHeight = 16.sp) }
                Text("${SecretRank.Count[k] - f.fallen[me xor 1][k]} left", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Look.Plum)
            }
        }
    }
}

// ==================== COVER AND GUIDE ====================

internal val SecretRanksCover: DrawScope.(TextMeasurer) -> Unit = { ink ->
    val u = minOf(size.width, size.height); val w = u * .30f
    val sp = SecretPictures.of(w, this, ink)
    rotate(-8f, center) { with(sp) { piece(1, 0, false, center + Offset(-w * .95f, -w * .25f)); piece(0, 10, true, center + Offset(w * .05f, w * .05f), 1.1f); piece(0, 12, true, center + Offset(w * 1.05f, -w * .30f), .9f) } }
}

private fun srEase(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
private class SecretPage(d: DrawScope) { val c = minOf(d.size.width / 6f, d.size.height / 4.4f); val o = Offset(d.size.width / 2 - c * 2.5f, d.size.height / 2 - c * 1.5f); fun m(x: Int, y: Int) = o + Offset((x + .5f) * c, (y + .5f) * c) }
private fun DrawScope.secretMeadow(g: SecretPage, cols: Int, rows: Int, lake: Pair<Int, Int>? = null) {
    for (y in 0 until rows) for (x in 0 until cols) drawRect(if ((x + y) % 2 == 0) Color(0xFF8DBE6A) else Color(0xFF82B460), g.o + Offset(x * g.c, y * g.c), Size(g.c, g.c))
    lake?.let { (x, y) -> drawRoundRect(Color(0xFF3D8FC2), g.o + Offset(x * g.c + g.c * .06f, y * g.c + g.c * .06f), Size(g.c * .88f, g.c * .88f), CornerRadius(g.c * .3f)) }
    drawRect(Color(0xFF4F7F32), g.o, Size(cols * g.c, rows * g.c), style = Stroke(g.c * .04f))
}

internal val SecretRanksGuide = listOf(
    GuidePage("Your army is hidden", "Arrange your 40 pieces: touch two to swap them. Your rival sees only the backs, and you see only theirs.", 4.4f) { t, ink ->
        val g = SecretPage(this); secretMeadow(g, 5, 3); val sp = SecretPictures.of(g.c * .8f, this, ink); val k = srEase(t, 1f, 1.8f)
        with(sp) { for (x in 0..4) piece(1, 0, false, g.m(x, 0)); piece(0, 12, true, g.m(0, 2)); piece(0, 11, true, g.m(1, 2)); piece(0, 4, true, g.m(4, 2)); piece(0, 2, true, boardGlide(g.m(2, 2), g.m(3, 2), k), 1f, 1f, liftAt(k) * .6f); piece(0, 8, true, boardGlide(g.m(3, 2), g.m(2, 2), k), 1f, 1f, liftAt(k) * .6f) }
    },
    GuidePage("Step and attack", "Move one piece one square each turn. Moving onto a rival starts a fight: both show, the higher rank wins.", 4.6f) { t, ink ->
        val g = SecretPage(this); secretMeadow(g, 5, 3, 1 to 1); val sp = SecretPictures.of(g.c * .8f, this, ink); val k = srEase(t, .6f, 1.3f); val show = srEase(t, 1.4f, 1.8f); val gone = srEase(t, 2.6f, 3.2f)
        with(sp) { piece(1, 4, show > 0f, g.m(3, 0), 1f + .1f * show, 1f - gone, theirs = true); piece(0, 8, true, boardGlide(g.m(3, 2), g.m(3, 1), k) - Offset(0f, 0f), 1.05f, 1f, liftAt(k) * .5f); piece(1, 0, false, g.m(0, 0)) }
    },
    GuidePage("Special pieces", "Runners dash in straight lines. Diggers clear traps. The Shadow fells the Dragon, but only when it attacks.", 4.6f) { t, ink ->
        val g = SecretPage(this); secretMeadow(g, 5, 3); val sp = SecretPictures.of(g.c * .8f, this, ink); val k = srEase(t, .5f, 1.4f); val k2 = srEase(t, 2.2f, 2.8f)
        with(sp) { piece(0, 2, true, boardGlide(g.m(0, 2), g.m(4, 2), k), 1f, 1f, liftAt(k) * .3f); piece(1, 11, true, g.m(2, 0), 1f, 1f - srEase(t, 3f, 3.4f), theirs = true); piece(0, 3, true, boardGlide(g.m(2, 1), g.m(2, 0), k2), 1f, 1f, liftAt(k2) * .5f) }
    },
    GuidePage("Take the banner", "Win by taking the rival banner, or when they cannot move. Play the computer, or a friend, passing the phone.", 4f) { t, ink ->
        val g = SecretPage(this); secretMeadow(g, 5, 3); val sp = SecretPictures.of(g.c * .8f, this, ink); val k = srEase(t, .6f, 1.3f); val gone = srEase(t, 1.6f, 2.2f)
        with(sp) { piece(1, 11, true, g.m(1, 0), theirs = true); piece(1, 11, true, g.m(3, 0), theirs = true); piece(1, 12, true, g.m(2, 0), 1f + .2f * gone, 1f - gone, theirs = true); piece(0, 7, true, boardGlide(g.m(2, 1), g.m(2, 0), k), 1.05f, 1f, liftAt(k) * .5f) }
        if (gone > .5f) for (i in 0..5) { val a = i * PI.toFloat() / 3 + t; drawCircle(SunGold, g.c * .06f, g.m(2, 0) + Offset(cos(a), sin(a)) * (g.c * .7f * gone)) }
    }
)
