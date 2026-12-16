package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

// ==================== VIEW ====================

/** The table seen from the front and a little above: [k] is how tall things look. */
private class CascadeView(val size: Size) {
    val u = min(size.width / (Cascade.SIDE + .3f), size.height / (Cascade.SIDE * .86f + 1.05f))
    val left = (size.width - u * Cascade.SIDE) / 2f; val top = size.height - u * Cascade.SIDE * .86f - u * .3f
    val sy = .86f; val k = .74f
    fun at(x: Float, y: Float, z: Float = 0f) = Offset(left + x * u, top + (y * sy - z * k) * u)
    fun world(p: Offset) = Offset((p.x - left) / u, (p.y - top) / u / sy)
    /** Which way the camera looks, for deciding which faces show. */
    val seeY = k / sy; val seeZ = 1f
}

private val CascadeColours = listOf(Color(0xFFFF5A6E), Color(0xFFFF9A3C), Color(0xFFFFD23F), Color(0xFF5BD46A), Color(0xFF3FA7FF), Color(0xFF8A6CFF), Color(0xFFFF7EC4))
private val CascadeIvory = Color(0xFFFFF6E4)

/** A box (domino or block) tipped over by [phi] towards ([dx],[dy]), drawn with the faces the camera can see. */
private fun DrawScope.drawCascadeBox(v: CascadeView, x: Float, y: Float, dx: Float, dy: Float, phi: Float, t: Float, w: Float, h: Float, col: Color, pips: Color?, dim: Float = 0f) {
    val nx = -dy; val ny = dx; val c = cos(phi); val s = sin(phi); val t0 = t / 2f
    fun p(tt: Float, nn: Float, zz: Float): Offset { val ta = t0 + (tt - t0) * c + zz * s; val za = -(tt - t0) * s + zz * c; return v.at(x + dx * ta + nx * nn, y + dy * ta + ny * nn, za) }
    // Corners: front/back (along the fall), left/right, bottom/top.
    val fb = listOf(t0, -t0); val lr = listOf(-w / 2, w / 2); val bt = listOf(0f, h)
    fun q(i: Int, j: Int, l: Int) = p(fb[i], lr[j], bt[l])
    class Face(val pts: List<Offset>, val nX: Float, val nY: Float, val nZ: Float, val big: Boolean, val front: Boolean)
    val faces = listOf(
        Face(listOf(q(0, 0, 0), q(0, 1, 0), q(0, 1, 1), q(0, 0, 1)), dx * c, dy * c, -s, true, true),
        Face(listOf(q(1, 0, 0), q(1, 1, 0), q(1, 1, 1), q(1, 0, 1)), -dx * c, -dy * c, s, true, false),
        Face(listOf(q(0, 0, 1), q(0, 1, 1), q(1, 1, 1), q(1, 0, 1)), dx * s, dy * s, c, false, false),
        Face(listOf(q(0, 0, 0), q(1, 0, 0), q(1, 0, 1), q(0, 0, 1)), -nx, -ny, 0f, false, false),
        Face(listOf(q(0, 1, 0), q(1, 1, 0), q(1, 1, 1), q(0, 1, 1)), nx, ny, 0f, false, false)
    )
    // A soft shadow under it.
    val sh = Path().apply { val a = v.at(x + dx * (t0 + h * s) + nx * w * .6f, y + dy * (t0 + h * s) + ny * w * .6f); val b = v.at(x + dx * (t0 + h * s) - nx * w * .6f, y + dy * (t0 + h * s) - ny * w * .6f)
        val cc = v.at(x - dx * t0 * 1.6f - nx * w * .6f, y - dy * t0 * 1.6f - ny * w * .6f); val d = v.at(x - dx * t0 * 1.6f + nx * w * .6f, y - dy * t0 * 1.6f + ny * w * .6f)
        moveTo(a.x, a.y); lineTo(b.x, b.y); lineTo(cc.x, cc.y); lineTo(d.x, d.y); close() }
    drawPath(sh, Color.Black.copy(alpha = .14f + .08f * s))
    for (f in faces) {
        if (f.nY * v.seeY + f.nZ * v.seeZ <= .001f) continue
        val light = (.6f + .4f * ((-.35f * f.nX - .45f * f.nY + .8f * f.nZ).coerceIn(-1f, 1f))).coerceIn(.35f, 1.08f)
        val fc = if (light > 1f) lerp(col, Color.White, light - 1f) else lerp(col, Color.Black, (1f - light) * .9f)
        val path = Path().apply { moveTo(f.pts[0].x, f.pts[0].y); for (pt in f.pts.drop(1)) lineTo(pt.x, pt.y); close() }
        drawPath(path, lerp(fc, Color(0xFF2A1A40), dim))
        drawPath(path, Color.Black.copy(alpha = .12f), style = Stroke(v.u * .018f, join = StrokeJoin.Round))
        if (f.big && pips != null) {
            val tt = if (f.front) t0 else -t0
            drawLine(pips.copy(alpha = .75f), p(tt, -w * .32f, h * .5f), p(tt, w * .32f, h * .5f), v.u * .035f, StrokeCap.Round)
            for (zz in listOf(h * .26f, h * .74f)) drawCircle(pips, v.u * w * .11f, p(tt, 0f, zz))
        }
        if (!f.big && f.nZ > .9f) drawPath(path, Color.White.copy(alpha = .18f))
    }
}

private fun DrawScope.drawCascadeBell(v: CascadeView, b: CascadeBell, rung: Boolean, swing: Float, dark: Boolean) {
    val scale = if (b.big) 1.5f else 1f; val base = v.at(b.x, b.y); val hgt = 1.35f * scale
    drawOval(Color.Black.copy(alpha = .16f), Offset(base.x - v.u * .55f * scale, base.y - v.u * .15f), Size(v.u * 1.1f * scale, v.u * .3f))
    // A little wooden frame.
    val l = v.at(b.x - .42f * scale, b.y); val r = v.at(b.x + .42f * scale, b.y); val lt = v.at(b.x - .42f * scale, b.y, hgt); val rt = v.at(b.x + .42f * scale, b.y, hgt)
    for ((a, c) in listOf(l to lt, r to rt)) drawLine(Color(0xFF9A6A3E), a, c, v.u * .09f, StrokeCap.Round)
    drawLine(Color(0xFFB8804A), lt - Offset(v.u * .06f, 0f), rt + Offset(v.u * .06f, 0f), v.u * .11f, StrokeCap.Round)
    val hang = v.at(b.x, b.y, hgt - .05f); val gold = if (rung) Color(0xFFFFD84A) else Color(0xFFF2C14E)
    if (rung) drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFF2B0).copy(alpha = .55f), Color.Transparent), hang + Offset(0f, v.u * .5f * scale), v.u * 1.2f * scale), v.u * 1.2f * scale, hang + Offset(0f, v.u * .5f * scale))
    rotate(swing * 22f, hang) {
        if (b.big) { val c = hang + Offset(0f, v.u * .55f)
            drawCircle(lerp(gold, Color(0xFFB07A20), .35f), v.u * .58f, c); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFF2B0), gold, Color(0xFFC88A20)), c - Offset(v.u * .15f, v.u * .2f), v.u * .7f), v.u * .5f, c)
            for (k in 1..3) drawCircle(Color(0xFFB07A20).copy(alpha = .35f), v.u * .12f * k, c, style = Stroke(v.u * .025f))
            drawLine(Color(0xFF6A4A2A), hang, c - Offset(0f, v.u * .55f), v.u * .03f) }
        else {
            val bell = Path().apply { moveTo(hang.x - v.u * .1f, hang.y + v.u * .05f); cubicTo(hang.x - v.u * .3f, hang.y + v.u * .1f, hang.x - v.u * .28f, hang.y + v.u * .5f, hang.x - v.u * .42f, hang.y + v.u * .72f)
                lineTo(hang.x + v.u * .42f, hang.y + v.u * .72f); cubicTo(hang.x + v.u * .28f, hang.y + v.u * .5f, hang.x + v.u * .3f, hang.y + v.u * .1f, hang.x + v.u * .1f, hang.y + v.u * .05f); close() }
            drawCircle(Color(0xFF6A4A2A), v.u * .08f, hang + Offset(-swing * v.u * .1f, v.u * .78f))
            drawPath(bell, Brush.horizontalGradient(listOf(Color(0xFFC88A20), gold, Color(0xFFFFF2B0), gold, Color(0xFFB07A20)), hang.x - v.u * .42f, hang.x + v.u * .42f))
            drawOval(Color(0xFFB07A20), Offset(hang.x - v.u * .42f, hang.y + v.u * .66f), Size(v.u * .84f, v.u * .12f))
        }
    }
    if (dark && !rung) drawCircle(Color(0xFFFFF2B0).copy(alpha = .12f), v.u * .9f * scale, hang + Offset(0f, v.u * .45f * scale))
}

private fun DrawScope.drawCascadeBlock(v: CascadeView, b: CascadeBlock) {
    val col = listOf(Color(0xFF3FA7FF), Color(0xFFFF7EC4), Color(0xFF5BD46A))[b.kind % 3]
    when (b.kind % 3) {
        1 -> { // A plant pot.
            val base = v.at(b.x, b.y); val r = b.r * v.u
            drawOval(Color.Black.copy(alpha = .16f), Offset(base.x - r * 1.1f, base.y - r * .3f), Size(r * 2.2f, r * .7f))
            val top = v.at(b.x, b.y, b.r * 1.5f)
            drawPath(Path().apply { moveTo(base.x - r * .7f, base.y); lineTo(top.x - r, top.y); lineTo(top.x + r, top.y); lineTo(base.x + r * .7f, base.y); close() }, Brush.horizontalGradient(listOf(Color(0xFFC0603A), Color(0xFFE88A5A), Color(0xFFB0502A)), base.x - r, base.x + r))
            drawOval(Color(0xFF8A3A2A), Offset(top.x - r, top.y - r * .25f), Size(r * 2f, r * .5f))
            for (k in 0 until 5) { val a = -PI.toFloat() / 2 + (k - 2) * .45f; val tip = top + Offset(cos(a), sin(a)) * (r * 1.3f)
                drawPath(Path().apply { moveTo(top.x, top.y); quadraticTo(top.x + (tip.x - top.x) * .3f - r * .25f, (top.y + tip.y) / 2, tip.x, tip.y); quadraticTo(top.x + (tip.x - top.x) * .3f + r * .25f, (top.y + tip.y) / 2, top.x, top.y); close() }, if (k % 2 == 0) Color(0xFF3FA05A) else Color(0xFF6CCB5F)) } }
        else -> drawCascadeBox(v, b.x, b.y - b.r * .5f, 0f, 1f, 0f, b.r * 1.4f, b.r * 1.4f, b.r * 1.4f, col, null)
    }
}

private fun DrawScope.drawCascadeTable(v: CascadeView, dark: Boolean) {
    // A wooden play table with a soft felt mat.
    drawRect(if (dark) Color(0xFF231A3C) else Color(0xFFFFF1E0))
    val tl = v.at(0f, 0f); val br = v.at(Cascade.SIDE, Cascade.SIDE)
    drawRoundRect(Color.Black.copy(alpha = .18f), tl + Offset(0f, v.u * .3f), Size(br.x - tl.x, br.y - tl.y), CornerRadius(v.u * .5f))
    drawTotWood(tl - Offset(v.u * .2f, v.u * .2f), Size(br.x - tl.x + v.u * .4f, br.y - tl.y + v.u * .45f), v.u * .5f, dark)
    val felt = if (dark) Color(0xFF2E5A4E) else Color(0xFF7CC9A0)
    drawRoundRect(Brush.verticalGradient(listOf(lerp(felt, Color.White, .12f), felt), tl.y, br.y), tl + Offset(v.u * .25f, v.u * .2f), Size(br.x - tl.x - v.u * .5f, br.y - tl.y - v.u * .4f), CornerRadius(v.u * .35f))
    val n = Cascade.SIDE.toInt()
    for (k in 1 until n) { val a = v.at(k.toFloat(), .3f); val b = v.at(k.toFloat(), Cascade.SIDE - .3f); drawLine(Color.White.copy(alpha = .07f), a, b, v.u * .025f) }
    for (k in 1 until n) { val a = v.at(.3f, k.toFloat()); val b = v.at(Cascade.SIDE - .3f, k.toFloat()); drawLine(Color.White.copy(alpha = .07f), a, b, v.u * .025f) }
    // Soft light in the middle of the mat, a little darker at its edges.
    val mid = v.at(Cascade.SIDE / 2, Cascade.SIDE / 2); val rr = (br.x - tl.x) * .75f
    drawRoundRect(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White.copy(alpha = if (dark) .05f else .14f), Color.Transparent, Color.Black.copy(alpha = .08f)), mid, rr), tl + Offset(v.u * .25f, v.u * .2f), Size(br.x - tl.x - v.u * .5f, br.y - tl.y - v.u * .4f), CornerRadius(v.u * .35f))
}

private enum class CascadeTool { Line, Split, Stairs, Erase }

private fun DrawScope.drawCascadeToolPicture(tool: CascadeTool, on: Boolean) {
    val c = center; val s = size.minDimension; val ink = if (on) Color.White else Color(0xFF7A3E8E)
    fun dom(x: Float, y: Float, a: Float, k: Float = 1f, col: Color = CascadeColours[((x * 7 + y * 3) / s * 3).toInt().mod(7)]) = rotate(a, Offset(x, y)) {
        drawRoundRect(col, Offset(x - s * .05f * k, y - s * .13f * k), Size(s * .1f * k, s * .26f * k), CornerRadius(s * .03f)); drawRoundRect(Color.Black.copy(alpha = .2f), Offset(x - s * .05f * k, y - s * .13f * k), Size(s * .1f * k, s * .26f * k), CornerRadius(s * .03f), style = Stroke(s * .015f)) }
    when (tool) {
        CascadeTool.Line -> for (k in 0 until 4) { val f = k / 3f; val x = c.x - s * .33f + f * s * .66f; val y = c.y + s * .12f - sin(f * PI.toFloat()) * s * .2f; dom(x, y, -cos(f * PI.toFloat()) * 35f + 90f) }
        CascadeTool.Split -> { dom(c.x - s * .3f, c.y, 0f); dom(c.x - s * .1f, c.y, 0f); for (sd in listOf(-1f, 1f)) { dom(c.x + s * .1f, c.y + sd * s * .14f, sd * 25f); dom(c.x + s * .3f, c.y + sd * s * .26f, sd * 35f) } }
        CascadeTool.Stairs -> for ((k, z) in listOf(.6f, .8f, 1.05f, 1.35f).withIndex()) dom(c.x - s * .32f + k * s * .2f, c.y + s * .12f - s * .13f * z, 0f, z)
        CascadeTool.Erase -> { rotate(-30f, c) { drawRoundRect(Color(0xFFFF8FB1), Offset(c.x - s * .28f, c.y - s * .14f), Size(s * .56f, s * .28f), CornerRadius(s * .06f)); drawRect(Color(0xFF3FA7FF), Offset(c.x + s * .05f, c.y - s * .14f), Size(s * .23f, s * .28f)) }
            drawLine(ink.copy(alpha = .3f), Offset(c.x - s * .35f, c.y + s * .3f), Offset(c.x + s * .3f, c.y + s * .3f), s * .03f, StrokeCap.Round) }
    }
}

// ==================== SCREEN ====================

@Composable
internal fun CascadeGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { CascadeBoard(game, state, store, endless) }
}

@Composable
private fun CascadeBoard(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<CascadeState>(store, game.id, session) { it.isUsable && it.endless == endless && (endless || it.level == level && !Cascade.won(it)) }
    var now by remember(session) { mutableStateOf(saved?.let { if (Cascade.tableDone(it)) Cascade.next(it, Random.nextInt(1, 1_000_000)) else it } ?: Cascade.new(level, endless, Random.nextInt(1, 1_000_000))) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }; val sprites = remember(session) { MatchSprites() }
    var frame by remember(session) { mutableLongStateOf(0L) }
    val fall = remember(session) { mutableStateListOf<CascadeFall>().also { l -> repeat(now.pieces.size) { l += CascadeFall() } } }
    var clock by remember(session) { mutableStateOf(0f) }
    val swings = remember(session) { HashMap<Int, Long>() }
    var tool by remember(session) { mutableStateOf(CascadeTool.Line) }
    var ghost by remember(session) { mutableStateOf<Pair<Offset, Offset>?>(null) }
    val standK = remember(session) { Animatable(0f) }; val fade = remember(session) { Animatable(1f) }
    var hint by remember(session) { mutableStateOf<String?>(null) }; var hintPath by remember(session) { mutableStateOf<Pair<Offset, Offset>?>(null) }
    var cheer by remember(session) { mutableStateOf<String?>(null) }; var grown by remember(session) { mutableStateOf(false) }
    val rng = remember(session) { Random(calmNanos().toInt()) }; val clicks = remember(session) { CalmVoice(store, 24_000_000L) }; val placing = remember(session) { CalmVoice(store, 45_000_000L) }
    var winning by remember(session) { mutableStateOf(false) }; var board by remember(session) { mutableStateOf(Size.Zero) }
    fun shout(s: String) { scope.launch { cheer = s; delay(1300); if (cheer == s) cheer = null } }
    fun running() = fall.any { it.falling }
    fun anyDown() = fall.any { it.phi > 0f }
    fun syncFall() { while (fall.size < now.pieces.size) fall += CascadeFall(); while (fall.size > now.pieces.size) fall.removeAt(fall.size - 1) }
    fun standUp(then: (() -> Unit)? = null) {
        if (standK.isRunning) return
        scope.launch {
            if (anyDown()) { store.playClip("cascade_stand.wav", 0, .5f); standK.snapTo(0f); standK.animateTo(1f, tween(380)) }
            fall.clear(); repeat(now.pieces.size) { fall += CascadeFall() }; standK.snapTo(0f); then?.invoke()
        }
    }
    fun go(i: Int = Cascade.start(now)) {
        if (now.pieces.isEmpty()) return
        val start = { syncFall(); Cascade.tip(fall, i); now = now.copy(runs = now.runs + 1); store.playClip("cascade_tip.wav", 0, .5f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); hint = null; hintPath = null }
        if (anyDown() && !running()) standUp(start) else if (!running()) start()
    }

    LaunchedEffect(session) {
        var last = withFrameNanos { it }
        while (true) {
            val t = withFrameNanos { it }; val dt = ((t - last) / 1e9f).coerceIn(0f, .05f); last = t; frame = t
            if (fall.any { it.falling } && fall.size == now.pieces.size) {
                val rung = BooleanArray(now.bells.size) { now.rung[it] }
                var left = dt; val events = ArrayList<Cascade.Event>()
                while (left > 0f) { val h = min(left, 1f / 120f); events += Cascade.step(now, fall, h, clock, rung); clock += h; left -= h }
                for (e in events) {
                    if (e.hit >= 0) clicks.play("cascade_click_${1 + rng.nextInt(4)}.wav", if (e.size > 1.5f) -5 else if (e.size > 1.1f) -2 else rng.nextInt(-1, 2), .55f)
                    if (e.bell >= 0) {
                        val b = now.bells[e.bell]; now = Cascade.ring(now, e.bell); swings[e.bell] = t
                        store.playClip(if (b.big) "cascade_gong.wav" else "cascade_bell.wav", 0, .65f); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        if (board != Size.Zero) { val v = CascadeView(board); sparks.totConfetti(v.at(b.x, b.y, 1f), v.u * .35f, 3) }
                        if (Cascade.tableDone(now) && !winning) {
                            winning = true; store.playClip("tot_tada.wav", 0, .6f); shout(listOf("Ding ding!", "You did it!", "What a chain!")[now.seed.mod(3)])
                            scope.launch {
                                delay(2000)
                                if (!endless) { finished = true; store.recordVaultWin(game, 60 + now.pieces.size, "Every bell rang!", Cascade.stars(now)) }
                                else { store.updateVaultBestScore(game, now.done + 1); fade.animateTo(0f, tween(300)); now = Cascade.next(now, Random.nextInt(1, 1_000_000)); fall.clear(); repeat(now.pieces.size) { fall += CascadeFall() }; swings.clear(); winning = false; fade.animateTo(1f, tween(350)) }
                            }
                        } else shout(listOf("Ding!", "Ring ring!", "Bong!")[if (b.big) 2 else rng.nextInt(2)])
                    }
                }
            }
        }
    }
    LaunchedEffect(hint) { if (hint != null) { totFrameDelay(10000); hint = null; hintPath = null } }

    GameTable(
        ratio = { _ -> (Cascade.SIDE + .3f) / (Cascade.SIDE * .86f + 1.05f) },
        top = { m, _ ->
            val s = now
            when {
                s.free -> GoalCard(m, "Free build", "${s.pieces.size} dominoes", null, null)
                endless -> GoalCard(m, "Endless  ·  Table ${s.done + 1}", "Ring ${if (s.bells.size == 1) "the bell" else "the ${s.bells.size} bells"}", Cascade.progress(s), "${s.rung.count { !it }}", "to ring")
                else -> GoalCard(m, "Level $level  ·  Ring ${if (s.bells.size == 1) "the bell" else "every bell"}", "${s.rung.count { it }} of ${s.bells.size} rung", Cascade.progress(s), "${s.rung.count { !it }}", "to ring")
            }
        },
        tools = { m, wide ->
            Column(m, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (t in CascadeTool.entries) TotPictureButton(listOf("Draw dominoes", "Split", "Stairs", "Rubber")[t.ordinal], Modifier.weight(1f).height(if (wide) 58.dp else 54.dp), on = tool == t, onClick = { store.playTap(); tool = t }) { on -> drawCascadeToolPicture(t, on) }
                }
                ToolGrid(Modifier.fillMaxWidth(), wide,
                    { ToolTile(it, Icons.Rounded.PlayArrow, "Go") { go() } },
                    { ToolTile(it, Icons.Rounded.Refresh, "Stand up", ready = anyDown()) { standUp() } },
                    { ToolTile(it, Icons.Rounded.Lightbulb, "Hint") { store.playTap(); hint = Cascade.hint(now); if (hint != null && !now.free) now = now.copy(hints = now.hints + 1)
                        Cascade.hintTarget(now)?.let { (from, b) -> val p = now.pieces.getOrNull(from); if (p != null) hintPath = Offset(p.x, p.y) to Offset(now.bells[b].x, now.bells[b].y) } } },
                    { TotLockTile(it) { grown = true } })
            }
        }
    ) { _ ->
        Box(Modifier.fillMaxSize().calmBoard(28.dp).onSizeChanged { board = Size(it.width.toFloat(), it.height.toFloat()) }) {
            val dark = Look.dark
            Canvas(
                Modifier.fillMaxSize().semantics { contentDescription = "A domino table. ${now.pieces.size} dominoes. ${now.rung.count { !it }} bells to ring." }
                    .pointerInput(session) {
                        awaitPointerEventScope {
                            var down: Offset? = null; var last: Offset? = null; var drawing = false; var moved = 0f
                            while (true) {
                                val e = awaitPointerEvent(); val ch = e.changes.firstOrNull() ?: continue
                                val v = CascadeView(Size(size.width.toFloat(), size.height.toFloat())); val w = v.world(ch.position)
                                if (ch.changedToDown()) {
                                    down = w; last = w; drawing = false; moved = 0f
                                    // Starting next to a domino carries its line on, nicely spaced.
                                    if (tool == CascadeTool.Line) now.pieces.minByOrNull { hypot(it.x - w.x, it.y - w.y) }?.let { p -> if (hypot(p.x - w.x, p.y - w.y) < .6f) { last = Offset(p.x, p.y) } }
                                    if (tool == CascadeTool.Erase) { if (running() || anyDown()) standUp(); val s2 = Cascade.erase(now, w.x, w.y); if (s2 !== now) { now = s2; syncFall(); placing.play("cascade_erase.wav", 0, .45f) } }
                                    ch.consume(); continue
                                }
                                val d0 = down ?: continue
                                if (ch.pressed) {
                                    moved = maxOf(moved, hypot(w.x - d0.x, w.y - d0.y))
                                    when (tool) {
                                        CascadeTool.Line -> {
                                            if (moved > .25f) drawing = true
                                            val l = last!!
                                            if (drawing) { var from = l; var dist = hypot(w.x - from.x, w.y - from.y)
                                                // A first domino right where the line starts.
                                                if (from == d0 && now.pieces.none { hypot(it.x - d0.x, it.y - d0.y) < .3f }) { val a = atan2(w.y - d0.y, w.x - d0.x); val s2 = Cascade.place(now, d0.x, d0.y, a); if (s2 !== now) { now = s2; syncFall() } }
                                                while (dist >= Cascade.STEP) { val a = atan2(w.y - from.y, w.x - from.x); val nx = from.x + cos(a) * Cascade.STEP; val ny = from.y + sin(a) * Cascade.STEP
                                                    val s2 = Cascade.place(now, nx, ny, a); if (s2 !== now) { now = s2; syncFall(); placing.play("cascade_place.wav", rng.nextInt(-2, 3), .4f); hint = null; hintPath = null }
                                                    from = Offset(nx, ny); dist = hypot(w.x - from.x, w.y - from.y) }
                                                last = from }
                                        }
                                        CascadeTool.Split, CascadeTool.Stairs -> ghost = d0 to w
                                        CascadeTool.Erase -> { val s2 = Cascade.erase(now, w.x, w.y); if (s2 !== now) { now = s2; syncFall(); placing.play("cascade_erase.wav", 0, .45f) } }
                                    }
                                    ch.consume()
                                } else {
                                    when (tool) {
                                        CascadeTool.Line -> if (!drawing) {
                                            // A tap on a standing domino knocks it over.
                                            val i = now.pieces.indices.filter { fall.getOrNull(it)?.phi == 0f }.minByOrNull { hypot(now.pieces[it].x - w.x, now.pieces[it].y - w.y) }
                                            if (i != null && hypot(now.pieces[i].x - w.x, now.pieces[i].y - w.y) < .6f * now.pieces[i].size) { syncFall(); Cascade.tip(fall, i); now = now.copy(runs = now.runs + 1); store.playClip("cascade_tip.wav", 0, .5f) }
                                        }
                                        CascadeTool.Split, CascadeTool.Stairs -> {
                                            val a = if (moved > .3f) atan2(w.y - d0.y, w.x - d0.x) else (now.pieces.minByOrNull { hypot(it.x - d0.x, it.y - d0.y) }?.a ?: 0f)
                                            if (anyDown() && !running()) standUp()
                                            val s2 = if (tool == CascadeTool.Split) Cascade.split(now, d0.x, d0.y, a) else Cascade.stairs(now, d0.x, d0.y, a)
                                            if (s2 !== now) { now = s2; syncFall(); store.playClip("cascade_stamp.wav", 0, .5f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); hint = null; hintPath = null }
                                            ghost = null
                                        }
                                        else -> Unit
                                    }
                                    down = null; last = null; ch.consume()
                                }
                            }
                        }
                    }
            ) {
                val tn = frame; val s = now; val v = CascadeView(size); val t = tn / 1e9f; val sk = 1f - standK.value
                val bg = sprites.get("table$dark", size.width.toInt(), size.height.toInt()) { drawCascadeTable(CascadeView(size), dark) }; putSprite(bg, center, size.width, size.height)
                // Everything on the table, back to front.
                class Thing(val depth: Float, val draw: DrawScope.() -> Unit)
                val things = ArrayList<Thing>(s.pieces.size + s.bells.size + s.blocks.size)
                for ((i, p) in s.pieces.withIndex()) { val f = fall.getOrNull(i); val phi = (f?.phi ?: 0f) * sk; val sign = f?.sign ?: 1f; val (dx, dy) = Cascade.dir(p, sign)
                    val col = when { i == Cascade.start(s) -> Color(0xFF4CC764); p.given -> CascadeIvory; else -> CascadeColours[p.colour.mod(CascadeColours.size)] }
                    val pips = if (p.given && i != Cascade.start(s)) Color(0xFF3F1B45) else Color.White
                    things += Thing(p.y + dy * Cascade.H * p.size * sin(phi) * .5f) { drawCascadeBox(v, p.x, p.y, dx, dy, phi, Cascade.T * p.size, Cascade.W * p.size, Cascade.H * p.size, col, pips, 0f)
                        if (i == Cascade.start(s) && phi == 0f) { val top = v.at(p.x, p.y, Cascade.H * p.size + .25f + .06f * sin(t * 4f)); drawPath(toyShapePath(3, top, v.u * .18f), Color(0xFFFFD23F)); drawPath(toyShapePath(3, top, v.u * .18f), Color(0xFFB07A20), style = Stroke(v.u * .025f)) } } }
                for ((i, b) in s.bells.withIndex()) { val sw = swings[i]?.let { val k = (tn - it) / 1e9f; if (k < 2.5f) sin(k * 14f) * (1f - k / 2.5f) else 0f } ?: 0f
                    things += Thing(b.y) { drawCascadeBell(v, b, s.rung.getOrElse(i) { false }, sw, dark) } }
                for (b in s.blocks) things += Thing(b.y) { drawCascadeBlock(v, b) }
                things.sortBy { it.depth }
                for (th in things) th.draw(this)
                // The rings of sound from a bell.
                for ((i, at) in swings) { val k = (tn - at) / 1e9f; if (k < 1.4f) { val b = s.bells[i]; val c = v.at(b.x, b.y, 1.0f); for (r in 0..1) { val kk = (k - r * .3f).coerceAtLeast(0f) / 1.1f; if (kk in 0f..1f) drawCircle(Color(0xFFFFE680).copy(alpha = .7f * (1f - kk)), v.u * (.6f + 1.6f * kk), c, style = Stroke(v.u * .08f * (1f - kk))) } } }
                ghost?.let { (a, b) -> val ang = if (hypot(b.x - a.x, b.y - a.y) > .3f) atan2(b.y - a.y, b.x - a.x) else 0f
                    val preview = if (tool == CascadeTool.Split) Cascade.split(s.copy(pieces = emptyList()), a.x, a.y, ang) else Cascade.stairs(s.copy(pieces = emptyList()), a.x, a.y, ang)
                    for (p in preview.pieces) { val (dx, dy) = Cascade.dir(p); drawCascadeBox(v, p.x, p.y, dx, dy, 0f, Cascade.T * p.size, Cascade.W * p.size, Cascade.H * p.size, Color.White.copy(alpha = .55f), null) } }
                hintPath?.let { (a, b) -> val pa = v.at(a.x, a.y); val pb = v.at(b.x, b.y); val len = hypot(pb.x - pa.x, pb.y - pa.y)
                    if (len > 1f) drawLine(Color(0xFFFFE680), pa, pb, v.u * .12f, StrokeCap.Round, PathEffect.dashPathEffect(floatArrayOf(v.u * .25f, v.u * .2f), -t * v.u * 1.5f))
                    val k = (t % 1.8f) / 1.8f; val e = calmEase(k, .1f, .8f); drawFinger(pa + (pb - pa) * e + Offset(0f, v.u * .3f), v.u * 1.4f, 1f - calmEase(k, .85f, 1f), true) }
                if (fade.value < 1f) drawRect(if (dark) Color(0xFF231A3C).copy(alpha = 1f - fade.value) else Color(0xFFFFF1E0).copy(alpha = 1f - fade.value))
            }
            SparkLayer(sparks, Modifier.fillMaxSize())
            Box(Modifier.align(Alignment.Center)) { ToyCheer(cheer) }
            CalmHintCard(hint, false) { hint = null; hintPath = null }
        }
    }
    TotGrownUps(grown, store, game, endless, state.dailyModeActive, now.pace,
        onPace = { p -> now = Cascade.new(1, true, Random.nextInt(1, 1_000_000), p, now.done); fall.clear(); repeat(now.pieces.size) { fall += CascadeFall() }; grown = false; hint = null; hintPath = null },
        onClose = { grown = false }) {
        if (endless) {
            androidx.compose.material3.Text("Table", color = Look.InkSoft, fontSize = 13.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
            B5ModePills(listOf("Bells", "Free build"), if (now.free) 1 else 0) { i -> store.playTap(); now = Cascade.new(1, true, Random.nextInt(1, 1_000_000), now.pace, now.done, free = i == 1); fall.clear(); repeat(now.pieces.size) { fall += CascadeFall() }; grown = false }
        }
    }
}

// ==================== COVER AND GUIDE ====================

private fun cascadeDemoTable(): CascadeState {
    var s = CascadeState(1, pieces = listOf(CascadePiece(1.3f, 6.4f, -.3f, given = true)), bells = listOf(CascadeBell(7.5f, 2.6f)), rung = listOf(false))
    for (k in 1..11) { val a = -.3f - k * .035f; val p = s.pieces.last(); s = Cascade.place(s, p.x + cos(a) * Cascade.STEP, p.y + sin(a) * Cascade.STEP, a) }
    return s
}

private fun DrawScope.cascadeDemo(s: CascadeState, phis: (Int) -> Float, ring: Float = 0f) {
    val v = CascadeView(size); drawCascadeTable(v, false)
    val items = s.pieces.indices.sortedBy { s.pieces[it].y }
    for (b in s.bells) if (b.y < (s.pieces.minOfOrNull { it.y } ?: 0f)) drawCascadeBell(v, b, ring > 0f, sin(ring * 14f) * (1f - ring).coerceAtLeast(0f), false)
    for (i in items) { val p = s.pieces[i]; val (dx, dy) = Cascade.dir(p); drawCascadeBox(v, p.x, p.y, dx, dy, phis(i), Cascade.T * p.size, Cascade.W * p.size, Cascade.H * p.size, if (i == 0) Color(0xFF4CC764) else CascadeColours[p.colour.mod(7)], Color.White) }
    for (b in s.bells) if (b.y >= (s.pieces.minOfOrNull { it.y } ?: 0f)) drawCascadeBell(v, b, ring > 0f, sin(ring * 14f) * (1f - ring).coerceAtLeast(0f), false)
}

private val CascadeDemo by lazy { cascadeDemoTable() }

internal val CascadeCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    cascadeDemo(CascadeDemo, { i -> if (i < 5) Cascade.FLAT else if (i == 5) .7f else 0f })
}

internal val CascadeGuide = arcadeGuide(
    GuidePage("Draw a line", "Slide your finger on the table to stand dominoes in a row.", 3f) { t, _ ->
        val s = CascadeDemo; val n = (t / 2.4f * s.pieces.size).toInt().coerceIn(1, s.pieces.size); val part = s.copy(pieces = s.pieces.take(n))
        cascadeDemo(part, { 0f }); val v = CascadeView(size); val p = s.pieces[n - 1]; drawFinger(v.at(p.x, p.y) + Offset(0f, v.u * .4f), v.u * 1.6f, 1f - calmEase(t, 2.5f, 2.9f), true)
    },
    GuidePage("Tip the first one", "Press Go, or tap a domino. Click, click, click, all the way!", 3f) { t, _ ->
        val s = CascadeDemo; cascadeDemo(s, { i -> (((t - .4f) * 7f - i) * 1.4f).coerceIn(0f, Cascade.FLAT) }, ring = ((t - .4f) * 7f - s.pieces.size).coerceAtLeast(0f) / 6f)
    },
    GuidePage("Ring the bell", "Make the last domino fall onto the bell. Ding!", 3f) { t, _ ->
        val s = CascadeDemo; cascadeDemo(s, { Cascade.FLAT }, ring = (t % 1.5f) / 1.5f)
    },
    GuidePage("Splits and stairs", "Use the split to make two lines, and stairs to reach the big gong.", 3f) { t, _ ->
        var s = CascadeState(1, pieces = emptyList(), bells = listOf(CascadeBell(7.6f, 3.4f, true)), rung = listOf(false)); s = Cascade.split(s, 1f, 2.6f, 0f); s = Cascade.stairs(s, 3.6f, 6.6f, -.35f)
        cascadeDemo(s, { 0f }, ring = if (t > 2f) (t - 2f) else 0f)
    }
)
