package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Museum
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
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.dp
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** A dinosaur on the museum shelf. */
@Serializable
internal data class DinoFound(val kind: Int, val tint: Int = 0)

// ==================== LAYOUT ====================

private class DinoLay(val size: Size, val wide: Boolean, val n: Int) {
    val w = size.width; val h = size.height
    // The dig: a strip of found bones along the top, the pit, and the tools.
    val strip = Rect(w * .03f, h * .015f, w * (if (wide) .78f else .97f), h * (if (wide) .14f else .115f))
    private val pitArea = if (wide) Rect(w * .03f, strip.bottom + h * .03f, w * .78f, h * .97f) else Rect(w * .03f, strip.bottom + h * .025f, w * .97f, h * .845f)
    val cell = min(pitArea.width / Dino.COLS, pitArea.height / Dino.ROWS)
    val pit = Rect(pitArea.center.x - cell * Dino.COLS / 2f, pitArea.center.y - cell * Dino.ROWS / 2f, pitArea.center.x + cell * Dino.COLS / 2f, pitArea.center.y + cell * Dino.ROWS / 2f)
    fun cellAt(i: Int) = Offset(pit.left + (i % Dino.COLS + .5f) * cell, pit.top + (i / Dino.COLS + .5f) * cell)
    fun cellOf(p: Offset): Int { val c = ((p.x - pit.left) / cell).toInt(); val r = ((p.y - pit.top) / cell).toInt(); return if (p.x < pit.left || p.y < pit.top || c >= Dino.COLS || r >= Dino.ROWS) -1 else r * Dino.COLS + c }
    fun boneAt(b: DinoBone) = Offset(pit.left + (b.col + b.w / 2f) * cell, pit.top + (b.row + b.h / 2f) * cell)
    fun slot(i: Int) = Offset(strip.left + strip.width * (i + .5f) / n, strip.center.y)
    val slotSize = min(strip.width / n * .8f, strip.height * .82f)

    // The museum: the skeleton's box, and the tray of loose bones.
    val u = if (wide) min(w * .62f, h * .9f / .75f) else min(w * .94f, h * .6f / .75f)
    val dino = if (wide) Offset(w * .02f + (w * .64f - u) / 2f, (h - u * .75f) / 2f) else Offset((w - u) / 2f, h * .03f)
    val tray = if (wide) Rect(w * .67f, h * .06f, w * .97f, h * .94f) else Rect(w * .04f, h * .66f, w * .96f, h * .97f)
    private val tc = if (wide) 2 else 4
    fun loose(i: Int): Offset { val rows = (n + tc - 1) / tc; val r = i / tc; val inRow = min(tc, n - r * tc); val k = i % tc
        return Offset(tray.left + tray.width * (k + .5f + (tc - inRow) / 2f) / tc, tray.top + tray.height * (r + .5f) / rows) }
    val looseSize get() = min(tray.width / tc, tray.height / ((n + tc - 1) / tc)) * .82f
}

// ==================== THE PIT ====================

private val DinoSand = Color(0xFFF1CD8C); private val DinoSandDeep = Color(0xFFD9A75E); private val DinoEarth = Color(0xFF9C6B45)

private fun DrawScope.drawDinoPit(s: DinoState, lay: DinoLay, dark: Boolean, t: Float, hintCell: Int, flying: Set<Int>) {
    val p = lay.pit; val c = lay.cell
    // A wooden frame round the pit, and packed earth at the bottom of it.
    drawTotWood(p.topLeft - Offset(c * .35f, c * .35f), Size(p.width + c * .7f, p.height + c * .7f), c * .45f, dark, Color(0xFFC98E58))
    drawRoundRect(Brush.verticalGradient(listOf(lerp(DinoEarth, Color.Black, .25f), DinoEarth), p.top, p.bottom), p.topLeft, p.size, CornerRadius(c * .2f))
    for (i in 0 until 40) { val q = Offset(p.left + p.width * dinoJitter(i, 3), p.top + p.height * dinoJitter(i, 5)); drawCircle(lerp(DinoEarth, Color.Black, .2f + .2f * dinoJitter(i, 7)), c * (.04f + .05f * dinoJitter(i, 9)), q) }
    clipRect(p.left, p.top, p.right, p.bottom) {
        // The bones lying in the earth.
        for ((i, b) in s.bones.withIndex()) if (!s.found[i] && i !in flying) drawDinoPiece(s.species, b.piece, lay.boneAt(b), max(b.w, b.h) * c * .98f, 1f, ((b.piece * 37 + s.seed) % 24 - 12).toFloat())
        // Sand: soft overlapping heaps, thinner as they are brushed; rock: grey stones that crack.
        for (i in s.sand.indices) {
            val sd = s.sand[i]; if (sd == 0 || s.rock[i] > 0) continue
            val q = lay.cellAt(i) + Offset((dinoJitter(i, 11) - .5f) * c * .18f, (dinoJitter(i, 13) - .5f) * c * .18f); val k = sd / Dino.DEEP.toFloat()
            val col = lerp(DinoSand, DinoSandDeep, .2f + .5f * dinoJitter(i, 17)).let { if (dark) lerp(it, Color(0xFF3A2A40), .25f) else it }
            // Two layers or more hide what is under them; the last thin layer lets a bone show through a little.
            val cover = if (sd >= 2) 1f else .55f
            drawCircle(lerp(col, Color.Black, .12f).copy(alpha = .8f * cover), c * (.56f + .22f * k), q + Offset(0f, c * .06f))
            drawCircle(col.copy(alpha = cover), c * (.54f + .22f * k), q)
            drawCircle(lerp(col, Color.White, .3f).copy(alpha = .5f * k), c * (.22f + .12f * k), q - Offset(c * .14f, c * .16f))
            for (g in 0..2) drawCircle(lerp(col, Color.Black, .3f).copy(alpha = .4f * k), c * .035f, q + Offset((dinoJitter(i * 3 + g, 19) - .5f) * c * .7f, (dinoJitter(i * 3 + g, 23) - .5f) * c * .7f))
        }
        for (i in s.rock.indices) {
            val rk = s.rock[i]; if (rk == 0) continue
            val q = lay.cellAt(i); val stone = if (dark) Color(0xFF8C8A9E) else Color(0xFFB6B2BE)
            val pts = (0 until 7).map { k -> val a = k * 2f * PI.toFloat() / 7f + dinoJitter(i, 29) * 3f; val d = c * (.56f + .14f * dinoJitter(i * 7 + k, 31)); q + Offset(kotlin.math.cos(a) * d, sin(a) * d) }
            val path = toyRounded(pts, .3f)
            drawPath(path, Color.Black.copy(alpha = .22f), style = Stroke(c * .1f)); drawPath(path, com.topgames.ui.SafeBrush.radialGradient(listOf(lerp(stone, Color.White, .35f), stone, lerp(stone, Color.Black, .25f)), q - Offset(c * .2f, c * .25f), c * .9f))
            // Cracks show how close it is to breaking.
            val cracks = Dino.HARD - rk
            for (k in 0 until cracks) { val a = (dinoJitter(i * 5 + k, 37) * 6.28f); val e = q + Offset(kotlin.math.cos(a), sin(a)) * (c * .5f)
                drawPath(Path().apply { moveTo(q.x, q.y); lineTo((q.x + e.x) / 2f + c * .08f, (q.y + e.y) / 2f - c * .05f); lineTo(e.x, e.y) }, Color(0xFF4A4452), style = Stroke(c * .045f, cap = StrokeCap.Round)) }
        }
    }
    drawRoundRect(Color.Black.copy(alpha = .25f), p.topLeft, p.size, CornerRadius(c * .2f), style = Stroke(c * .06f))
    if (hintCell >= 0) { val q = lay.cellAt(hintCell); val k = .5f + .5f * sin(t * 6f)
        drawCircle(Look.Honey.copy(alpha = .35f + .3f * k), c * (.75f + .1f * k), q, style = Stroke(c * .1f)); drawDinoSparkle(q, c * (.35f + .1f * k), 1f, t * 60f) }
}

/** The strip of found bones: a shelf with a place for each, filled as they come out of the sand. */
private fun DrawScope.drawDinoStrip(s: DinoState, lay: DinoLay, dark: Boolean, flying: Set<Int>) {
    val r = lay.strip
    drawTotWood(r.topLeft, r.size, r.height * .3f, dark, Color(0xFFE9B97A))
    for (i in s.bones.indices) { val c = lay.slot(i); val z = lay.slotSize
        drawRoundRect(Color.Black.copy(alpha = .14f), c - Offset(z / 2f, z / 2f), Size(z, z), CornerRadius(z * .25f))
        drawRoundRect(Color.White.copy(alpha = .5f), c - Offset(z / 2f, z / 2f), Size(z, z), CornerRadius(z * .25f), style = Stroke(z * .04f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(z * .1f, z * .07f))))
        if (s.found[i] && i !in flying) drawDinoPiece(s.species, s.bones[i].piece, c, z * .86f) }
}

// ==================== THE MUSEUM ====================

private fun DrawScope.drawDinoMuseum(dark: Boolean, lay: DinoLay, alive: Float, t: Float) {
    val w = size.width; val h = size.height
    // A calm museum wall with a wooden rail; it melts into the dinosaur's own world when it comes alive.
    drawRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF3B2F52), Color(0xFF4E3D63)) else listOf(Color(0xFFF6E8D2), Color(0xFFEBD4B4)), 0f, h))
    for (i in 0 until 9) drawRect(Color.White.copy(alpha = if (dark) .03f else .18f), Offset(w * i / 9f, 0f), Size(w / 18f, h))
    val floorY = lay.dino.y + lay.u * .72f
    if (alive < 1f) {
        // A museum spotlight: a lamp on the ceiling, a soft cone of light and a warm pool on the wall behind the skeleton.
        val mid = Offset(lay.dino.x + lay.u * .5f, lay.dino.y + lay.u * .35f); val lamp = Offset(mid.x, h * .02f); val a = 1f - alive
        drawRect(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFF4C8).copy(alpha = (if (dark) .22f else .5f) * a), Color.Transparent), mid, lay.u * .62f))
        drawPath(Path().apply { moveTo(lamp.x - lay.u * .04f, lamp.y + lay.u * .04f); lineTo(lamp.x + lay.u * .04f, lamp.y + lay.u * .04f); lineTo(mid.x + lay.u * .5f, floorY); lineTo(mid.x - lay.u * .5f, floorY); close() },
            Brush.verticalGradient(listOf(Color(0xFFFFF4C8).copy(alpha = (if (dark) .16f else .28f) * a), Color.Transparent), lamp.y, floorY))
        drawRoundRect(if (dark) Color(0xFF221A33) else Color(0xFF5A4636), Offset(lamp.x - lay.u * .06f, lamp.y - lay.u * .02f), Size(lay.u * .12f, lay.u * .06f), CornerRadius(lay.u * .02f))
        drawCircle(Color(0xFFFFF0B0).copy(alpha = a), lay.u * .025f, lamp + Offset(0f, lay.u * .045f))
        drawRect(if (dark) Color(0xFF2C2340) else Color(0xFFB98A5E), Offset(0f, floorY), Size(w, h - floorY))
        drawRect(Color.Black.copy(alpha = .15f), Offset(0f, floorY), Size(w, h * .01f))
        // A plinth under the skeleton.
        drawRoundRect(if (dark) Color(0xFF5A4A72) else Color(0xFFFFF3E0), Offset(lay.dino.x + lay.u * .06f, floorY - lay.u * .01f), Size(lay.u * .88f, lay.u * .045f), CornerRadius(lay.u * .01f))
    }
    if (alive > 0f) {
        // The world of the dinosaurs: a warm sky, a sleepy volcano with a puff of smoke, ferns and a little pond.
        val a = alive.coerceIn(0f, 1f)
        drawRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF2A2458), Color(0xFF6A3F72)) else listOf(Color(0xFFFFE3A8), Color(0xFFFFC48A), Color(0xFFB6E3A0)), 0f, floorY), alpha = a)
        val v = Offset(w * .78f, floorY); val vw = lay.u * .45f
        drawPath(Path().apply { moveTo(v.x - vw, v.y); lineTo(v.x - vw * .18f, v.y - vw * .62f); lineTo(v.x + vw * .18f, v.y - vw * .62f); lineTo(v.x + vw, v.y); close() }, if (dark) Color(0xFF4A3A5E) else Color(0xFFB07A5A), alpha = a)
        drawPath(Path().apply { moveTo(v.x - vw * .18f, v.y - vw * .62f); lineTo(v.x - vw * .05f, v.y - vw * .5f); lineTo(v.x + vw * .06f, v.y - vw * .56f); lineTo(v.x + vw * .18f, v.y - vw * .62f); close() }, Color(0xFFFF8A3D), alpha = a)
        for (k in 0..2) { val pk = ((t * .15f + k / 3f) % 1f); drawCircle(Color.White.copy(alpha = a * .55f * (1f - pk)), vw * (.08f + .1f * pk), v + Offset(sin(pk * 4f) * vw * .1f, -vw * (.7f + .6f * pk))) }
        drawRect(if (dark) Color(0xFF26514A) else Color(0xFF7CCB62), Offset(0f, floorY), Size(w, h - floorY), alpha = a)
        drawOval(if (dark) Color(0xFF2A5A8A) else Color(0xFF7FCBFA), Offset(w * .05f, floorY + (h - floorY) * .25f), Size(w * .3f, (h - floorY) * .25f), alpha = a * .8f)
        for (k in 0 until 5) { val fx = w * (.04f + .23f * k); val fy = floorY + lay.u * .01f; val fs = lay.u * (.08f + .03f * (k % 2))
            for (j in -2..2) rotate(j * 22f + sin(t * 1.2f + k) * 3f, Offset(fx, fy)) { drawOval((if (dark) Color(0xFF2E6A4E) else Color(0xFF3FA05A)).copy(alpha = a), Offset(fx - fs * .12f, fy - fs), Size(fs * .24f, fs)) } }
    }
}

private fun DrawScope.drawDinoTray(lay: DinoLay, dark: Boolean) {
    val r = lay.tray
    drawTotWood(r.topLeft, r.size, min(r.width, r.height) * .08f, dark, Color(0xFFD9A36A))
    drawRoundRect(Color.Black.copy(alpha = .18f), r.topLeft + Offset(r.width * .03f, r.height * .05f), Size(r.width * .94f, r.height * .9f), CornerRadius(min(r.width, r.height) * .06f))
    drawRoundRect(if (dark) Color(0xFF6B5A4A) else Color(0xFFF1CD8C), r.topLeft + Offset(r.width * .03f, r.height * .05f), Size(r.width * .94f, r.height * .88f), CornerRadius(min(r.width, r.height) * .06f))
}

// ==================== TOOLS ====================

private fun DrawScope.drawDinoBrush(c: Offset, s: Float, turn: Float = -30f) {
    rotate(turn, c) {
        drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFFC98E58), Color(0xFF8A5A32)), c.x - s * .07f, c.x + s * .07f), Offset(c.x - s * .07f, c.y - s * .5f), Size(s * .14f, s * .55f), CornerRadius(s * .07f))
        drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFD8DCE4), Color(0xFF9AA0AE)), c.y + s * .02f, c.y + s * .14f), Offset(c.x - s * .16f, c.y + s * .02f), Size(s * .32f, s * .12f), CornerRadius(s * .03f))
        for (k in 0 until 9) { val x = c.x - s * .15f + k * s * .0375f; drawLine(Color(0xFF6B4A2A), Offset(x, c.y + s * .14f), Offset(x + (k - 4) * s * .008f, c.y + s * .42f), s * .03f, StrokeCap.Round) }
        drawRoundRect(Color(0xFFFFD84A), Offset(c.x - s * .17f, c.y + s * .38f), Size(s * .34f, s * .06f), CornerRadius(s * .03f), alpha = .0f)
    }
}

private fun DrawScope.drawDinoHammer(c: Offset, s: Float, turn: Float = -30f) {
    rotate(turn, c) {
        drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFFE0A86E), Color(0xFF9A6A3E)), c.x - s * .06f, c.x + s * .06f), Offset(c.x - s * .06f, c.y - s * .3f), Size(s * .12f, s * .75f), CornerRadius(s * .06f))
        drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFE6E9F0), Color(0xFF8C93A3)), c.y - s * .44f, c.y - s * .22f), Offset(c.x - s * .3f, c.y - s * .44f), Size(s * .6f, s * .22f), CornerRadius(s * .06f))
        drawRoundRect(Color.White.copy(alpha = .5f), Offset(c.x - s * .26f, c.y - s * .41f), Size(s * .4f, s * .05f), CornerRadius(s * .025f))
    }
}

// ==================== SCREEN ====================

@Composable
internal fun DinoGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { DinoBoard(game, state, store, endless) }
}

private class DinoDrag(val bone: Int, var at: Offset, val grab: Offset)
private class DinoHop(val bone: Int, val from: Offset, val home: Boolean, var born: Long = 0L)

@Composable
private fun DinoBoard(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<DinoState>(store, game.id, session) { it.isUsable && it.endless == endless && (endless || it.level == level && !Dino.won(it)) }
    var now by remember(session) { mutableStateOf(saved?.let { if (Dino.won(it)) Dino.next(it, Random.nextInt(1, 1_000_000)) else it } ?: Dino.new(level, endless, Random.nextInt(1, 1_000_000))) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }
    val shelf = remember(session) { CalmShelf(store, "kids_dino_dig__shelf", DinoFound.serializer(), 40) }
    var frame by remember(session) { mutableLongStateOf(0L) }; val start = remember(session) { calmNanos() }
    var tool by remember(session) { mutableIntStateOf(0) }
    val flying = remember(session) { mutableStateListOf<Int>() }
    val museum = remember(session) { Animatable(if (now.stage >= 1) 1f else 0f) }; val alive = remember(session) { Animatable(if (now.stage == 2) 1f else 0f) }
    var drag by remember(session) { mutableStateOf<DinoDrag?>(null) }; val hops = remember(session) { mutableStateListOf<DinoHop>() }
    var finger by remember(session) { mutableStateOf<Offset?>(null) }; val swing = remember(session) { Animatable(0f) }
    var hint by remember(session) { mutableStateOf<Pair<Int, String>?>(null) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var grown by remember(session) { mutableStateOf(false) }; var showShelf by remember(session) { mutableStateOf(false) }
    var roar by remember(session) { mutableStateOf(0f) }
    val rng = remember(session) { Random(calmNanos().toInt()) }; val voice = remember(session) { CalmVoice(store, 70_000_000L) }
    val lastBrush = remember(session) { LongArray(Dino.COLS * Dino.ROWS) }
    LaunchedEffect(session) { while (true) { val t = withFrameNanos { it }; frame = t; for (h in hops) if (h.born == 0L) h.born = t; hops.removeAll { it.born > 0 && t - it.born > 380_000_000L } } }
    LaunchedEffect(hint) { if (hint != null) { totFrameDelay(9000); hint = null } }
    fun shout(s: String) { scope.launch { cheer = s; delay(1400); if (cheer == s) cheer = null } }

    fun comeAlive(s: DinoState) {
        hint = null; haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        if (!endless) finished = true
        scope.launch {
            delay(350); store.playClip("tot_tada.wav", 0, .6f)
            alive.animateTo(1f, tween(1500, easing = FastOutSlowInEasing))
            store.playClip(if (s.species in listOf(0, 2, 5)) "dino_roar_big.wav" else "dino_roar_small.wav", 0, .75f)
            val r = Animatable(0f); launch { r.animateTo(1f, tween(260)); delay(500); r.animateTo(0f, tween(300)) }
            repeat(40) { roar = r.value; delay(16) }; roar = 0f
            shelf.keep(session, DinoFound(s.species)); shout(listOf("Roar!", "It's alive!", "Hello, dino!")[s.species % 3])
            if (endless) store.updateVaultBestScore(game, s.done + 1)
            else { delay(1700); store.recordVaultWin(game, s.bones.size * 20, "Dinosaur found!", if (s.hints == 0) 3 else 2) }
        }
    }

    fun nextDig() { if (!endless || !Dino.won(now)) return; store.playTap(); now = Dino.next(now, Random.nextInt(1, 1_000_000)); scope.launch { museum.snapTo(0f); alive.snapTo(0f) }; flying.clear(); hint = null }

    fun found(before: DinoState, after: DinoState, lay: DinoLay) {
        for (i in after.bones.indices) if (after.found[i] && !before.found[i]) {
            flying += i; val from = lay.boneAt(after.bones[i]); val to = lay.slot(i); val b = after.bones[i]
            store.playClip("tot_star.wav", Dino.foundCount(after) - 1, .55f); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            sparks.totConfetti(from, lay.cell * .5f, 2)
            sparks.fly(from, to, .75f, .15f, .3f, done = { flying.remove(i); store.playClip("tot_snap_${1 + i % 3}.wav", 0, .5f) }) { p, k -> drawDinoPiece(after.species, b.piece, p, (max(b.w, b.h) * lay.cell * .98f) * (1f - k) + lay.slotSize * .86f * k, 1f, sin(k * PI.toFloat()) * 20f) }
        }
        if (after.stage == 1 && before.stage == 0) { hint = null; shout("All the bones!"); scope.launch { delay(1300); store.playClip("tot_page.wav", 0, .5f); museum.animateTo(1f, tween(700, easing = FastOutSlowInEasing)) } }
    }

    GameTable(
        ratio = { wide -> if (wide) 1.5f else .8f },
        top = { m, _ ->
            val f = Dino.foundCount(now); val p = now.placed.count { it }; val n = now.bones.size
            val line = when (now.stage) { 0 -> "$f of $n bones found"; 1 -> "$p of $n bones in place"; else -> "It's alive!" }
            if (endless) GoalCard(m, "Endless  ·  Dig ${now.done + 1}", line, Dino.progress(now), "${now.done + if (Dino.won(now)) 1 else 0}", "dinos")
            else GoalCard(m, "Level $level  ·  Dig up a dinosaur", line, Dino.progress(now), "$n", "bones")
        },
        tools = { m, wide ->
            ToolGrid(m, wide,
                { ToolTile(it, Icons.Rounded.Lightbulb, "Hint", ready = hint == null && !Dino.won(now)) { store.playTap(); hint = Dino.hint(now); if (!endless && hint != null) now = now.copy(hints = now.hints + 1) } },
                { ToolTile(it, Icons.Rounded.Museum, "Shelf") { store.playTap(); showShelf = true } },
                { TotLockTile(it) { grown = true } })
        }
    ) { wide ->
        Box(Modifier.fillMaxSize().calmBoard(28.dp)) {
            Canvas(
                Modifier.fillMaxSize().semantics { contentDescription = when (now.stage) { 0 -> "A dig with ${now.bones.size} bones hidden in the sand. Choose the brush or the hammer and dig."; 1 -> "The bones of a ${Dino.SpeciesNames[now.species]}. Drag each bone to its place."; else -> "A ${Dino.SpeciesNames[now.species]} is alive." } }
                    .pointerInput(session, wide) {
                        awaitPointerEventScope {
                            var last: Offset? = null
                            while (true) {
                                val e = awaitPointerEvent(); val ch = e.changes.firstOrNull() ?: continue
                                val lay = DinoLay(Size(size.width.toFloat(), size.height.toFloat()), wide, now.bones.size); val s = now
                                if (s.stage == 0 && museum.value < .5f) {
                                    val p = ch.position
                                    if (ch.changedToDown()) {
                                        last = p; finger = p
                                        if (tool == 1) {
                                            val c = lay.cellOf(p)
                                            if (c >= 0) { val s2 = Dino.hammer(s, c); val hitRock = s.rock[c] > 0 || listOf(-1, 1, -Dino.COLS, Dino.COLS).any { d -> (c + d) in s.rock.indices && s.rock[c + d] > 0 }
                                                now = s2; scope.launch { swing.snapTo(1f); swing.animateTo(0f, tween(220)) }
                                                store.playClip(if (hitRock) "dino_chip.wav" else "dino_thud.wav", rng.nextInt(-1, 2), .7f)
                                                if (s2.rock.count { it == 0 } > s.rock.count { it == 0 }) { scope.launch { delay(60); store.playClip("dino_crumble.wav", rng.nextInt(-1, 2), .6f) } }
                                                sparks.burst(lay.cellAt(c), if (hitRock) Color(0xFFB6B2BE) else DinoSand, lay.cell * .45f, 9, .6f)
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); if (hint != null && Dino.hintCell(s2) != hint?.first) hint = null; found(s, s2, lay) }
                                        }
                                        ch.consume()
                                    }
                                    if (ch.pressed) {
                                        finger = p
                                        if (tool == 0) {
                                            // Sweep every cell the brush passes over, each one no faster than a stroke at a time.
                                            val a = last ?: p; val tNow = calmNanos(); val cells = HashSet<Int>()
                                            val steps = ((p - a).getDistance() / (lay.cell * .25f)).toInt().coerceIn(1, 30)
                                            for (k in 0..steps) { val q = a + (p - a) * (k / steps.toFloat())
                                                for (dy in -1..1) for (dx in -1..1) { val c = lay.cellOf(q + Offset(dx * lay.cell * .6f, dy * lay.cell * .6f)); if (c >= 0 && (lay.cellAt(c) - q).getDistance() < lay.cell * .85f && tNow - lastBrush[c] > 110_000_000L) cells += c } }
                                            if (cells.isNotEmpty() && (p - a).getDistance() > 1f) {
                                                cells.forEach { lastBrush[it] = tNow }; val s2 = Dino.brush(s, cells)
                                                if (s2 !== s) { now = s2; voice.play(voice.pick("dino_brush", 3, rng), rng.nextInt(-1, 2), .5f); if (rng.nextInt(3) == 0) sparks.burst(p, DinoSand, lay.cell * .35f, 3, .45f); found(s, s2, lay)
                                                    if (hint != null && Dino.hintCell(s2) != hint?.first) hint = null }
                                                else if (cells.any { s.rock[it] > 0 }) voice.play("dino_scrape.wav", 0, .35f)
                                            }
                                        }
                                        last = p; ch.consume()
                                    } else { last = null; finger = null }
                                } else if (s.stage == 1) {
                                    val p = ch.position
                                    if (ch.changedToDown()) {
                                        val pick = s.bones.indices.filter { !s.placed[it] && hops.none { h -> h.bone == it } }.minByOrNull { (lay.loose(it) - p).getDistance() }
                                        if (pick != null && (lay.loose(pick) - p).getDistance() < lay.looseSize * .6f) { drag = DinoDrag(pick, p, lay.loose(pick) - p); store.playClip("tot_lift.wav", 0, .7f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); if (hint?.first != pick) hint = null }
                                        ch.consume()
                                    } else if (ch.pressed) { drag?.let { it.at = p; ch.consume() } }
                                    else drag?.let { d ->
                                        drag = null; val c = d.at + d.grab
                                        val near = s.bones.indices.filter { !s.placed[it] }.minByOrNull { (dinoPieceCentre(s.species, s.bones[it].piece, lay.dino, lay.u) - c).getDistance() }
                                        val close = near != null && (dinoPieceCentre(s.species, s.bones[near].piece, lay.dino, lay.u) - c).getDistance() < max(lay.u * .1f, lay.looseSize * .45f)
                                        val s2 = if (close) Dino.place(s, d.bone, near!!) else null
                                        if (s2 != null) {
                                            now = s2; hint = null; store.playClip("tot_snap_${1 + rng.nextInt(3)}.wav", s2.placed.count { it } - 1, .7f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            sparks.burst(dinoPieceCentre(s.species, s.bones[d.bone].piece, lay.dino, lay.u), DinoBone, lay.u * .03f, 10, .7f)
                                            if (Dino.won(s2)) comeAlive(s2)
                                        } else { hops += DinoHop(d.bone, c, false); store.playClip(if (close) "tot_boing.wav" else "tot_pat.wav", 0, .6f) }
                                        ch.consume()
                                    }
                                }
                            }
                        }
                    }
            ) {
                val tn = frame; val t = (tn - start).coerceAtLeast(0L) / 1e9f; val s = now; val dark = Look.dark; val lay = DinoLay(size, wide, s.bones.size)
                val mk = museum.value
                if (mk < 1f) {
                    // The dig.
                    drawRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF2E3A2A), Color(0xFF41503A)) else listOf(Color(0xFFB9E39A), Color(0xFF8FCB70)), 0f, size.height))
                    for (k in 0 until 18) { val q = Offset(size.width * dinoJitter(k, 41), size.height * dinoJitter(k, 43)); drawCircle(Color.White.copy(alpha = if (dark) .03f else .12f), lay.cell * (.2f + .3f * dinoJitter(k, 47)), q) }
                    drawDinoPit(s, lay, dark, t, if (hint != null && s.stage == 0) hint!!.first else -1, flying.toSet())
                    drawDinoStrip(s, lay, dark, flying.toSet())
                    finger?.let { f -> if (tool == 0) drawDinoBrush(f + Offset(lay.cell * .3f, -lay.cell * .2f), lay.cell * 1.6f, -30f + sin(t * 30f) * 8f)
                        else drawDinoHammer(f + Offset(lay.cell * .5f, -lay.cell * .3f), lay.cell * 1.6f, -10f - 40f * swing.value) }
                    if (hint != null && s.stage == 0 && finger == null) { val q = lay.cellAt(hint!!.first); val k = (t % 1.4f) / 1.4f; drawFinger(q + Offset(lay.cell * .2f, lay.cell * (.3f + .3f * sin(k * PI.toFloat() * 2f))), lay.cell * 1.2f, 1f, k > .5f) }
                    if (mk > 0f) drawRect(Color.White, alpha = mk)
                }
                if (mk > 0f) {
                    translate(0f, (1f - mk) * size.height * .1f) {
                        val ak = alive.value
                        drawDinoMuseum(dark, lay, ak, t)
                        if (ak < 1f) {
                            drawDinoBones(s.species, lay.dino, lay.u, s.bones.indices.filter { !s.placed[it] }.map { s.bones[it].piece }, ghost = true)
                            // Bones this dig did not have are already standing in the museum, so the skeleton never floats in pieces.
                            val ownPieces = s.bones.map { it.piece }.toSet(); val standing = (0..6).filter { it !in ownPieces && (it < 6 || Dino.Extras[s.species] != null) }
                            drawDinoBones(s.species, lay.dino, lay.u, standing + s.bones.indices.filter { s.placed[it] }.map { s.bones[it].piece }, alpha = 1f - ak)
                        }
                        if (ak > 0f) {
                            val bob = sin(t * 3f) * lay.u * .006f; val blink = (t % 3.3f) > 3.12f
                            drawContext.canvas.saveLayer(Rect(Offset.Zero, size), Paint().apply { alpha = ak })
                            drawDinoAlive(s.species, lay.dino + Offset(0f, bob), lay.u, blink, roar, sin(t * 2f) * 6f)
                            drawContext.canvas.restore()
                            if (ak < 1f) for (k in 0 until 6) drawDinoSparkle(lay.dino + Offset(lay.u * (.2f + .12f * k), lay.u * (.2f + .07f * (k % 3))), lay.u * .04f * calmBump(ak), 1f, t * 90f)
                        }
                        if (s.stage == 1) {
                            drawDinoTray(lay, dark)
                            for (i in s.bones.indices) { if (s.placed[i] || drag?.bone == i || hops.any { it.bone == i }) continue
                                val c = lay.loose(i); val sz = min(dinoPieceSpan(s.species, s.bones[i].piece) * lay.u, lay.looseSize)
                                drawDinoPiece(s.species, s.bones[i].piece, c, sz)
                                if (hint?.first == i) drawCircle(Look.Honey.copy(alpha = .5f + .4f * sin(t * 6f)), lay.looseSize * .55f, c, style = Stroke(lay.looseSize * .05f)) }
                            for (h in hops) { val k = if (h.born == 0L) 0f else ((tn - h.born) / 3.8e8f).coerceIn(0f, 1f); val to = lay.loose(h.bone); val e = calmEase(k, 0f, 1f)
                                drawDinoPiece(s.species, s.bones[h.bone].piece, h.from + (to - h.from) * e - Offset(0f, sin(k * PI.toFloat()) * lay.looseSize * .4f), min(dinoPieceSpan(s.species, s.bones[h.bone].piece) * lay.u, lay.looseSize)) }
                            drag?.let { d -> drawDinoPiece(s.species, s.bones[d.bone].piece, d.at + d.grab, dinoPieceSpan(s.species, s.bones[d.bone].piece) * lay.u * 1.05f) }
                            hint?.let { (b, _) -> if (drag == null && b in s.bones.indices && !s.placed[b]) { val k = (t % 2f) / 2f; val e = calmEase(k, .15f, .75f); val from = lay.loose(b); val to = dinoPieceCentre(s.species, s.bones[b].piece, lay.dino, lay.u)
                                drawFinger(from + (to - from) * e + Offset(0f, lay.looseSize * .25f), lay.looseSize * .8f, 1f - calmEase(k, .85f, 1f), e > 0f && e < 1f) } }
                        }
                    }
                }
            }
            if (now.stage == 0 && museum.value < .5f) {
                // The two tools, big enough for small hands.
                val pick: @Composable (Modifier) -> Unit = { m ->
                    TotPictureButton("Brush", m, on = tool == 0, onClick = { tool = 0; store.playClip("dino_brush_1.wav", 0, .5f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }) { drawDinoBrush(center, size.minDimension * .9f, -35f) }
                    TotPictureButton("Hammer", m, on = tool == 1, onClick = { tool = 1; store.playClip("dino_chip.wav", 0, .5f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }) { drawDinoHammer(center + Offset(0f, size.minDimension * .05f), size.minDimension * .85f, -25f) }
                }
                if (wide) Column(Modifier.align(Alignment.CenterEnd).padding(end = 14.dp).width(86.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) { pick(Modifier.size(86.dp)) }
                else Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(18.dp)) { pick(Modifier.size(78.dp)) }
            }
            if (endless && Dino.won(now) && alive.value > .99f) {
                TotPictureButton("Dig another", Modifier.align(Alignment.BottomEnd).padding(14.dp).size(76.dp), onClick = { nextDig() }) {
                    val c = center; val r = size.minDimension * .34f
                    drawPath(toyRounded(listOf(c + Offset(-r * .7f, -r * .8f), c + Offset(r * .9f, 0f), c + Offset(-r * .7f, r * .8f)), .25f), Color(0xFF4CC764))
                }
            }
            SparkLayer(sparks, Modifier.fillMaxSize())
            Box(Modifier.align(Alignment.Center)) { ToyCheer(cheer) }
            CalmHintCard(hint?.second, now.stage == 0) { hint = null }
        }
    }
    if (showShelf) CalmGallery("Museum shelf", shelf.items, "No dinosaurs yet. Dig one up and it will wait here.", onClose = { showShelf = false }, onDelete = { shelf.drop(session, it) }, onOpen = { store.playClip("dino_roar_small.wav", 0, .6f) }) { f ->
        drawRect(Brush.verticalGradient(listOf(Color(0xFFFFE3A8), Color(0xFFB6E3A0))))
        drawRect(Color(0xFF7CCB62), Offset(0f, size.height * .78f), Size(size.width, size.height * .22f))
        val u = size.width * .95f; drawDinoAlive(f.kind, Offset(size.width * .02f, size.height * .78f - u * .72f), u)
    }
    TotGrownUps(grown, store, game, endless, state.dailyModeActive, now.pace, onPace = { p -> now = Dino.new(1, true, Random.nextInt(1, 1_000_000), p, now.done); scope.launch { museum.snapTo(0f); alive.snapTo(0f) }; flying.clear(); grown = false; hint = null }, onClose = { grown = false })
}

// ==================== COVER AND GUIDE ====================

private fun dinoDemoState(stage: Int, placed: Int = 0): DinoState {
    val bones = listOf(DinoBone(0, 1, 1, 3, 2), DinoBone(2, 6, 1, 4, 2), DinoBone(3, 1, 5, 4, 2), DinoBone(5, 7, 5, 2, 3))
    val sand = List(Dino.COLS * Dino.ROWS) { i -> val c = i % Dino.COLS; val r = i / Dino.COLS; if (stage == 0 && c in 0..4 && r in 0..3) (if (c in 1..3 && r in 1..2) 0 else 1) else if (stage == 0) 3 else 0 }
    return DinoState(1, species = 0, bones = bones, sand = sand, rock = List(Dino.COLS * Dino.ROWS) { i -> if (stage == 0 && i % Dino.COLS in 7..8 && i / Dino.COLS in 5..6) 2 else 0 },
        found = List(4) { stage > 0 || it == 0 }, placed = List(4) { it < placed || stage == 2 }, stage = stage)
}

internal val DinoCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    val s = min(size.width, size.height) * .9f; val o = Offset((size.width - s) / 2f, (size.height - s) / 2f)
    clipRect(o.x, o.y, o.x + s, o.y + s) { translate(o.x, o.y) {
        val lay = DinoLay(Size(s, s), false, 4); val keep = drawContext.size; drawContext.size = Size(s, s)
        drawRect(Color(0xFF8FCB70)); drawDinoPit(dinoDemoState(0), lay, false, 0f, -1, emptySet())
        drawDinoAlive(0, Offset(s * .3f, s * .02f), s * .75f, roar = .7f)
        drawDinoBrush(Offset(s * .2f, s * .78f), s * .3f, -35f)
        drawContext.size = keep } }
}

internal val DinoGuide = arcadeGuide(
    GuidePage("Brush the sand", "Choose the brush and rub the sand away. Bones are hiding underneath.", 3f) { t, _ ->
        val lay = DinoLay(size, false, 4); drawRect(Color(0xFF8FCB70)); val s = dinoDemoState(0)
        val k = calmEase(t, .2f, 2.6f); val sand = s.sand.mapIndexed { i, v -> val c = i % Dino.COLS; val r = i / Dino.COLS; if (c in 6..9 && r in 1..2 && (c - 6) / 4f < k) 0 else v }
        drawDinoPit(s.copy(sand = sand), lay, false, t, -1, emptySet()); drawDinoStrip(s, lay, false, emptySet())
        val p = lay.cellAt(Dino.COLS + 6) + (lay.cellAt(2 * Dino.COLS + 9) - lay.cellAt(Dino.COLS + 6)) * k + Offset(0f, sin(t * 14f) * lay.cell * .4f)
        drawDinoBrush(p + Offset(lay.cell * .3f, -lay.cell * .2f), lay.cell * 1.6f, -30f + sin(t * 30f) * 8f)
    },
    GuidePage("Crack the rocks", "Some bones are under rock. Choose the hammer and tap the rock to break it.", 3f) { t, _ ->
        val lay = DinoLay(size, false, 4); drawRect(Color(0xFF8FCB70)); val hits = (t / .8f).toInt().coerceAtMost(3); val s = dinoDemoState(0)
        drawDinoPit(s.copy(rock = s.rock.map { (it - hits).coerceAtLeast(0) }), lay, false, t, -1, emptySet()); drawDinoStrip(s, lay, false, emptySet())
        val k = (t % .8f) / .8f; drawDinoHammer(lay.cellAt(5 * Dino.COLS + 8) + Offset(lay.cell * .5f, -lay.cell * .3f), lay.cell * 1.6f, -10f - 40f * (1f - calmEase(k, 0f, .3f)))
    },
    GuidePage("Build the skeleton", "When every bone is found, drag each one to its place on the dinosaur.", 3f) { t, _ ->
        val lay = DinoLay(size, false, 4); val s = dinoDemoState(1, 2); drawDinoMuseum(false, lay, 0f, t)
        drawDinoBones(0, lay.dino, lay.u, listOf(3, 5), ghost = true); drawDinoBones(0, lay.dino, lay.u, listOf(0, 2)); drawDinoTray(lay, false)
        val e = calmEase(t, .3f, 2.2f); val from = lay.loose(2); val to = dinoPieceCentre(0, 3, lay.dino, lay.u); val c = from + (to - from) * e
        drawDinoPiece(0, 5, lay.loose(3), min(dinoPieceSpan(0, 5) * lay.u, lay.looseSize)); drawDinoPiece(0, 3, c, dinoPieceSpan(0, 3) * lay.u)
        drawFinger(c + Offset(0f, lay.looseSize * .25f), lay.looseSize * .8f, 1f, e > 0f && e < 1f)
    },
    GuidePage("It comes alive!", "The dinosaur wakes up and goes to your museum shelf. Grown-ups hold the lock for Endless.", 3f) { t, _ ->
        val lay = DinoLay(size, false, 4); val a = calmEase(t, .2f, 1.4f); drawDinoMuseum(false, lay, a, t)
        drawDinoBones(0, lay.dino, lay.u, listOf(0, 2, 3, 5), alpha = 1f - a)
        drawDinoAlive(0, lay.dino + Offset(0f, sin(t * 3f) * lay.u * .006f), lay.u, false, if (t > 1.6f) calmBump((t - 1.6f) / 1f) else 0f, sin(t * 2f) * 6f)
    }
)
