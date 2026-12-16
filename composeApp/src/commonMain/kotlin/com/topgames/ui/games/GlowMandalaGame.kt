package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Collections
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

// ==================== LOOK ====================

private val GlowInks = listOf(Color(0xFF52F2FF), Color(0xFFFF5FD2), Color(0xFFFFD23F), Color(0xFF7CFF6B), Color(0xFFB07CFF), Color(0xFFFF8A4C), Color(0xFF6B9BFF))
private val GlowBrushNames = listOf("Glow", "Dots", "Ribbon", "Sparkle")

/** The colour at point [k] of [n] along a stroke: one ink, or the rainbow flowing along it. */
/** A small, bold picture of each brush for the brush picker: a soft wave, dots, a wide ribbon, sparkles. */
private fun DrawScope.glowBrushIcon(brush: Int, ink: Color) {
    val r = size.minDimension / 2f
    drawCircle(Color(0xFF1B1440), r); drawCircle(ink.copy(alpha = .18f), r * .95f, style = Stroke(r * .08f))
    val pts = List(9) { k -> center + Offset((-.62f + k * .155f) * r, .32f * r * sin(k * .85f)) }
    when (brush) {
        0 -> for (w in listOf(.34f to .25f, .16f to 1f)) for (k in 1 until pts.size) drawLine(if (w.second < 1f) ink.copy(alpha = w.second) else Color.White.copy(alpha = .9f), pts[k - 1], pts[k], r * w.first, StrokeCap.Round)
        1 -> pts.forEachIndexed { k, p -> if (k % 2 == 0) { drawCircle(ink.copy(alpha = .35f), r * .2f, p); drawCircle(ink, r * .11f, p) } }
        2 -> { for (k in 1 until pts.size) drawLine(ink.copy(alpha = .85f), pts[k - 1], pts[k], r * .36f, StrokeCap.Round); for (k in 1 until pts.size) drawLine(Color.White.copy(alpha = .55f), pts[k - 1], pts[k], r * .08f, StrokeCap.Round) }
        else -> for ((k, p) in listOf(pts[1], pts[4], pts[7]).withIndex()) { val a = r * (if (k == 1) .34f else .22f); drawLine(ink, p - Offset(a, 0f), p + Offset(a, 0f), r * .09f, StrokeCap.Round); drawLine(ink, p - Offset(0f, a), p + Offset(0f, a), r * .09f, StrokeCap.Round); drawCircle(Color.White, r * .08f, p) }
    }
}

private fun glowInk(colour: Int, k: Int, n: Int): Color = if (colour < GlowInks.size) GlowInks[colour] else Color.hsv(((k * 360f / 40f) % 360f + 360f) % 360f, .7f, 1f)

/** A packed point on a canvas of radius [rad] centred at [c]. */
private fun glowAt(p: Int, c: Offset, rad: Float) = Offset(c.x + GlowMandala.ux(p) * rad, c.y + GlowMandala.uy(p) * rad)

/** Draws [block] once for each slice, and again mirrored, so one line becomes the whole mandala. */
private inline fun DrawScope.glowEverySlice(pic: GlowPicture, c: Offset, block: DrawScope.() -> Unit) {
    val seg = 360f / pic.segments
    for (k in 0 until pic.segments) { rotate(k * seg, c) { block(); if (pic.mirror) scale(1f, -1f, c) { block() } } }
}

/** One stroke of light in a single slice. Every brush leaves a soft halo, a bright colour body and a white hot core. */
private fun DrawScope.drawGlowStroke(st: GlowStroke, c: Offset, rad: Float, alpha: Float = 1f) {
    val pts = st.pts; if (pts.size < 2) return; val w = rad * .012f; val n = pts.size
    when (st.brush) {
        0, 2 -> {
            if (st.colour < GlowInks.size) {
                val path = Path().apply { pts.forEachIndexed { i, p -> val o = glowAt(p, c, rad); if (i == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y) } }
                val ink = GlowInks[st.colour]
                if (st.brush == 0) {
                    drawPath(path, ink, alpha = .10f * alpha, style = Stroke(w * 6f, cap = StrokeCap.Round, join = StrokeJoin.Round), blendMode = BlendMode.Plus)
                    drawPath(path, ink, alpha = .28f * alpha, style = Stroke(w * 2.6f, cap = StrokeCap.Round, join = StrokeJoin.Round), blendMode = BlendMode.Plus)
                    drawPath(path, ink, alpha = .9f * alpha, style = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round))
                    drawPath(path, Color.White, alpha = .85f * alpha, style = Stroke(w * .35f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                } else {
                    drawPath(path, ink, alpha = .16f * alpha, style = Stroke(w * 4.5f, cap = StrokeCap.Round, join = StrokeJoin.Round), blendMode = BlendMode.Plus)
                    drawPath(path, ink, alpha = .35f * alpha, style = Stroke(w * 3f, cap = StrokeCap.Butt, join = StrokeJoin.Round))
                    drawPath(path, lerp(ink, Color.White, .5f), alpha = .9f * alpha, style = Stroke(w * .3f, cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(w * 2f, w * 1.2f))))
                }
            } else for (i in 0 until n - 1) { val a = glowAt(pts[i], c, rad); val b = glowAt(pts[i + 1], c, rad); val ink = glowInk(st.colour, i, n)
                drawLine(ink, a, b, w * (if (st.brush == 0) 6f else 4.5f), StrokeCap.Round, alpha = .10f * alpha, blendMode = BlendMode.Plus)
                drawLine(ink, a, b, w * (if (st.brush == 0) 1f else 3f), StrokeCap.Round, alpha = (if (st.brush == 0) .9f else .4f) * alpha)
                drawLine(Color.White, a, b, w * .3f, StrokeCap.Round, alpha = .8f * alpha) }
        }
        1 -> { var carry = 0f; var last = glowAt(pts[0], c, rad)
            for (i in 0 until n) { val o = glowAt(pts[i], c, rad); carry += (o - last).getDistance(); last = o
                if (i == 0 || carry > w * 3.2f) { carry = 0f; val ink = glowInk(st.colour, i, n)
                    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(ink.copy(alpha = .5f * alpha), Color.Transparent), o, w * 3f), w * 3f, o, blendMode = BlendMode.Plus)
                    drawCircle(ink, w * 1.1f, o, alpha = alpha); drawCircle(Color.White, w * .45f, o, alpha = .9f * alpha) } } }
        else -> { var carry = 0f; var last = glowAt(pts[0], c, rad)
            for (i in 0 until n) { val o = glowAt(pts[i], c, rad); carry += (o - last).getDistance(); last = o
                if (carry > w * 2.4f) { carry = 0f; val ink = glowInk(st.colour, i, n); val s = w * (1.2f + 1.3f * ((i * 7919 % 13) / 13f)); val j = Offset(((i * 31 % 11) - 5) * w * .4f, ((i * 17 % 11) - 5) * w * .4f)
                    val q = o + j
                    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(ink.copy(alpha = .45f * alpha), Color.Transparent), q, s * 2.2f), s * 2.2f, q, blendMode = BlendMode.Plus)
                    drawLine(Color.White, q - Offset(s, 0f), q + Offset(s, 0f), w * .3f, StrokeCap.Round, alpha = alpha); drawLine(Color.White, q - Offset(0f, s), q + Offset(0f, s), w * .3f, StrokeCap.Round, alpha = alpha)
                    drawCircle(ink, w * .45f, q, alpha = alpha) } } }
    }
}

/** The night canvas: a deep round field with a soft centre glow, faint stars, and thin guides between the slices. */
private fun DrawScope.drawGlowCanvas(pic: GlowPicture, c: Offset, rad: Float, dark: Boolean) {
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF2A1E5C), Color(0xFF140E33), Color(0xFF07051A)), c, rad), rad, c)
    val r = Random(3); repeat(70) { val a = r.nextFloat() * 2 * PI.toFloat(); val d = sqrtF(r.nextFloat()) * rad * .97f; drawCircle(Color.White, rad * (.002f + r.nextFloat() * .003f), c + Offset(cos(a) * d, sin(a) * d), alpha = .15f + r.nextFloat() * .35f) }
    val seg = 2 * PI.toFloat() / pic.segments
    for (k in 0 until pic.segments) { val a = k * seg; drawLine(Color(0xFF8C7CFF).copy(alpha = .12f), c, c + Offset(cos(a) * rad, sin(a) * rad), rad * .003f) }
    for (rr in listOf(.33f, .66f)) drawCircle(Color(0xFF8C7CFF).copy(alpha = .07f), rad * rr, c, style = Stroke(rad * .003f))
    drawCircle(Color(0xFFB9A8FF).copy(alpha = if (dark) .35f else .55f), rad, c, style = Stroke(rad * .012f))
}
private fun sqrtF(x: Float) = kotlin.math.sqrt(x)

/** The kept picture: canvas and finished strokes, redrawn only when the drawing changes. */
private class GlowSheet {
    var img: ImageBitmap? = null; var w = 0; var h = 0; var key: Any? = null; var drawn: List<GlowStroke> = emptyList()
    fun ensure(scope: DrawScope, pic: GlowPicture, dark: Boolean, c: Offset, rad: Float) {
        val w = scope.size.width.toInt().coerceAtLeast(1); val h = scope.size.height.toInt().coerceAtLeast(1); val k = listOf(w, h, dark, pic.segments, pic.mirror)
        val grows = img != null && key == k && pic.strokes.size >= drawn.size && (drawn.isEmpty() || pic.strokes.getOrNull(drawn.size - 1) === drawn.last())
        if (!grows) { img = ImageBitmap(w, h); this.w = w; this.h = h; key = k; paint(scope) { drawGlowCanvas(pic, c, rad, dark); clipCircle(c, rad) { for (s in pic.strokes) glowEverySlice(pic, c) { drawGlowStroke(s, c, rad) } } } }
        else if (pic.strokes.size > drawn.size) paint(scope) { clipCircle(c, rad) { for (s in pic.strokes.subList(drawn.size, pic.strokes.size)) glowEverySlice(pic, c) { drawGlowStroke(s, c, rad) } } }
        drawn = pic.strokes
    }
    private fun paint(scope: DrawScope, block: DrawScope.() -> Unit) = CanvasDrawScope().draw(scope, LayoutDirection.Ltr, Canvas(img!!), scope.size, block)
}
private inline fun DrawScope.clipCircle(c: Offset, rad: Float, block: DrawScope.() -> Unit) = clipPath(Path().apply { addOval(androidx.compose.ui.geometry.Rect(c, rad)) }) { block() }

/** A whole mandala, for the gallery and the cover. */
internal fun DrawScope.drawGlowPicture(p: GlowPicture) {
    val c = center; val rad = size.minDimension / 2f
    drawGlowCanvas(p, c, rad, true); clipCircle(c, rad) { for (s in p.strokes) glowEverySlice(p, c) { drawGlowStroke(s, c, rad) } }
}

// ==================== SCREEN ====================

@Composable
internal fun GlowMandalaGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { GlowMandalaBoard(game, state, store, endless) }
}

private class GlowFading(val stroke: GlowStroke, val born: Long)

@Composable
private fun GlowMandalaBoard(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<GlowState>(store, game.id, session) { it.isUsable && it.endless == endless && (endless || it.level == level && !GlowMandala.won(it)) }
    var now by remember(session) { mutableStateOf(saved ?: GlowMandala.new(level, endless, Random.nextInt(1, 1_000_000))) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val dark = Look.dark
    val voice = remember(session) { CalmVoice(store, 110_000_000L) }
    val shelf = remember(session) { CalmShelf(store, "${game.id}_gallery", GlowPicture.serializer(), 24) }
    val sheet = remember(session) { GlowSheet() }; val sparks = remember(session) { Sparks() }
    val live = remember(session) { mutableStateListOf<Int>() }; val fading = remember(session) { mutableStateListOf<GlowFading>() }
    var frame by remember(session) { mutableLongStateOf(0L) }; var ticking by remember(session) { mutableStateOf(true) }
    var hint by remember(session) { mutableStateOf<Triple<Int, Int, String>?>(null) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var gallery by remember(session) { mutableStateOf(false) }
    val bloom = remember(session) { Animatable(0f) }
    LaunchedEffect(hint) { if (hint != null) { ticking = true; delay(9000); hint = null } }
    LaunchedEffect(ticking) { if (!ticking) return@LaunchedEffect; while (true) { val t = withFrameNanos { it }; frame = t
        fading.removeAll { t - it.born > 5_000_000_000L && it.born > 0 }; fading.forEachIndexed { i, f -> if (f.born == 0L) fading[i] = GlowFading(f.stroke, t) }
        if (fading.isEmpty() && hint == null && live.isEmpty()) { ticking = false; break } } }
    fun shout(s: String) { scope.launch { cheer = s; delay(1400); if (cheer == s) cheer = null } }

    fun patternDone() {
        hint = null; store.playClip("calm_goal.wav", 0, .6f); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        scope.launch { bloom.snapTo(1f); bloom.animateTo(0f, tween(1400)) }
        val s = GlowMandala.advance(now)
        if (GlowMandala.won(s)) { now = s; finished = true; shout("A glowing mandala!"); scope.launch { delay(1300); store.playClip("calm_win.wav", 0, .7f); delay(500); store.recordVaultWin(game, now.picture.strokes.size, "Level $level done!", GlowMandala.stars(s)) } }
        else { store.updateVaultBestScore(game, s.done); shout("${s.done} drawn  ·  next: ${GlowMandala.PatternNames[s.pattern]}"); scope.launch { delay(1600); now = s } }
    }
    fun commit() {
        if (live.size >= 2) { val pts = live.toList(); val before = now
            now = GlowMandala.stroke(now, pts, keep = !now.fade)
            if (now.fade) { fading += GlowFading(GlowStroke(now.brush, now.colour, pts), 0L); ticking = true }
            if (hint != null && now.covered != before.covered) hint = null
            if (!finished && GlowMandala.patternDone(now) && !GlowMandala.patternDone(before)) patternDone() }
        live.clear()
    }

    GameTable(
        ratio = { wide -> if (wide) .82f else .74f },
        top = { m, _ ->
            val pct = (GlowMandala.progress(now) * 100).toInt()
            if (endless) GoalCard(m, "Endless  ·  Trace ${GlowMandala.PatternNames[now.pattern]}", "$pct% traced", GlowMandala.progress(now) / .9f, "${now.done}", "drawn") { CalmPacePills(now.pace) { p -> store.playTap(); now = GlowMandala.new(1, true, Random.nextInt(1, 1_000_000), p, now.picture.segments).copy(done = now.done, brush = now.brush, colour = now.colour, fade = now.fade); hint = null } }
            else GoalCard(m, "Level $level  ·  Trace ${GlowMandala.PatternNames[now.pattern]}", "$pct% traced", (GlowMandala.progress(now) / .9f).coerceAtMost(1f), "${now.picture.segments}", "slices")
        },
        tools = { m, wide ->
            // The slices tile only matters in endless play, where the drawing is free; levels set their own slices.
            val tiles: List<@Composable (Modifier) -> Unit> = listOfNotNull(
                { ToolTile(it, Icons.Rounded.Lightbulb, "Hint", ready = !finished) { store.playTap(); hint = GlowMandala.hint(now); if (!endless && hint != null) now = now.copy(hints = now.hints + 1) } },
                { ToolTile(it, Icons.AutoMirrored.Rounded.Undo, "Undo", ready = now.picture.strokes.isNotEmpty() && !finished) { store.playTap(); now = GlowMandala.undo(now) } },
                { ToolTile(it, Icons.Rounded.DeleteSweep, "Clear", ready = now.picture.strokes.isNotEmpty() && !finished) { store.playClip("mandala_note_1.wav", -12, .5f); now = GlowMandala.clear(now); fading.clear() } },
                if (!endless) null else @Composable { m2: Modifier -> ToolTile(m2, Icons.Rounded.Star, "Slices", ready = !finished) { store.playTap(); val i = GlowMandala.Segments.indexOf(now.picture.segments); now = GlowMandala.reshape(now, GlowMandala.Segments[(i + 1) % GlowMandala.Segments.size], true) } },
                { ToolTile(it, Icons.Rounded.Collections, "Gallery") { store.playTap(); gallery = true } },
                { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !finished) })
            ToolGrid(m, wide, *tiles.toTypedArray())
        }
    ) { _ ->
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.weight(1f).fillMaxWidth().calmBoard(28.dp)) {
                Canvas(
                    Modifier.fillMaxSize().semantics { contentDescription = "A round glowing canvas cut into ${now.picture.segments} mirrored slices. Draw with your finger and every slice copies the line." }
                        .pointerInput(session) {
                            awaitPointerEventScope {
                                var walked = 0f; var lx = 0f; var ly = 0f
                                while (true) {
                                    val e = awaitPointerEvent(); val ch = e.changes.firstOrNull() ?: continue
                                    val c = Offset(size.width / 2f, size.height / 2f); val rad = min(size.width, size.height) / 2f * .96f
                                    val x = ((ch.position.x - c.x) / rad).coerceIn(-1f, 1f); val y = ((ch.position.y - c.y) / rad).coerceIn(-1f, 1f)
                                    if (ch.changedToDown()) { if (!finished) { live.clear(); live += GlowMandala.pack(x, y); lx = x; ly = y; walked = 0f; ticking = true }; ch.consume() }
                                    else if (ch.pressed && live.isNotEmpty()) {
                                        val d = hypot(x - lx, y - ly)
                                        if (d > .006f) { live += GlowMandala.pack(x, y); walked += d; lx = x; ly = y
                                            if (walked > .14f) { walked = 0f; val note = (hypot(x, y) * 7.99f).toInt().coerceIn(0, 7); if (voice.play("mandala_note_${note + 1}.wav", 0, .45f)) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                                            if (live.size > 700) { commit(); live += GlowMandala.pack(x, y) } }
                                        ch.consume()
                                    } else if (!ch.pressed) commit()
                                }
                            }
                        }
                ) {
                    frame; val c = center; val rad = size.minDimension / 2f * .96f; val pic = now.picture
                    drawRect(if (dark) Color(0xFF0B0820) else Color(0xFF231A4E))
                    sheet.ensure(this, pic, dark, c, rad); drawImage(sheet.img!!)
                    clipCircle(c, rad) {
                        for (f in fading) { val a = if (f.born == 0L) 1f else (1f - (frame - f.born) / 5e9f).coerceIn(0f, 1f); glowEverySlice(pic, c) { drawGlowStroke(f.stroke, c, rad, a) } }
                        if (live.size >= 2) { val st = GlowStroke(now.brush, now.colour, live.toList()); glowEverySlice(pic, c) { drawGlowStroke(st, c, rad) } }
                        // The pattern to trace, as faint dots in every slice; the hinted stretch glows.
                        val pulse = .5f + .5f * sin(frame / 1e9f * 5f)
                        for ((i, g) in now.guide.withIndex()) if (now.covered[i] == '0') { val hi = hint?.let { i in it.first..it.second } ?: false
                            for ((gx, gy) in GlowMandala.images(pic, GlowMandala.ux(g), GlowMandala.uy(g))) drawCircle(if (hi) Look.Honey else Color.White, rad * (if (hi) .009f else .006f), Offset(c.x + gx * rad, c.y + gy * rad), alpha = if (hi) .5f + .5f * pulse else .35f) }
                        hint?.let { (a, _, _) -> val g = now.guide[a]; val o = Offset(c.x + GlowMandala.ux(g) * rad, c.y + GlowMandala.uy(g) * rad)
                            drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Look.Honey.copy(alpha = .8f), Color.Transparent), o, rad * .07f), rad * .07f, o); drawCircle(Color.White, rad * (.014f + .005f * pulse), o) }
                        if (bloom.value > 0f) drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White.copy(alpha = .5f * bloom.value), Color.Transparent), c, rad * (1.2f - bloom.value * .4f)), rad, c, blendMode = BlendMode.Plus)
                    }
                }
                SparkLayer(sparks, Modifier.fillMaxSize())
                Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
                CalmHintCard(hint?.third, hint?.let { GlowMandala.uy(now.guide[it.first]) < 0f } ?: false) { hint = null }
            }
            Spacer(Modifier.height(8.dp))
            GlowInkRow(now.colour, now.fade, onPick = { i -> store.playTap(); now = now.copy(colour = i) }, onFade = { store.playTap(); now = now.copy(fade = !now.fade) })
            Spacer(Modifier.height(6.dp))
            CalmPicker(GlowBrushNames, now.brush, Modifier.widthIn(max = 420.dp).fillMaxWidth(), onPick = { i -> store.playTap(); now = now.copy(brush = i) }) { i, _ ->
                glowBrushIcon(i, glowInk(now.colour, 8, 40))
            }
        }
    }
    if (gallery) CalmGallery("Your mandalas", shelf.items, "No mandalas kept yet. Draw something you love, then keep it here.", onClose = { gallery = false }, onDelete = { i -> shelf.drop(session, i) },
        onOpen = { i -> gallery = false; val p = shelf.items[i]; now = GlowMandala.recount(GlowMandala.reshape(now, p.segments, p.mirror).copy(picture = p)); store.playClip("mandala_keep.wav", 0, .6f) }
    ) { p -> drawGlowPicture(p) }
    if (gallery) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        LookButton("Keep this mandala", Modifier.padding(bottom = 28.dp).widthIn(max = 360.dp).fillMaxWidth(.8f)) {
            if (now.picture.strokes.isEmpty()) { store.showToast("Draw something first"); return@LookButton }
            shelf.keep(session, now.picture); store.playClip("mandala_keep.wav", 0, .8f); haptic.performHapticFeedback(HapticFeedbackType.LongPress); store.showToast("Mandala kept")
        }
    }
}

/** The inks as small glowing drops, and a pill that makes new lines fade away. */
@Composable
private fun GlowInkRow(colour: Int, fade: Boolean, onPick: (Int) -> Unit, onFade: () -> Unit) {
    Row(Modifier.widthIn(max = 420.dp).fillMaxWidth().height(44.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        for (i in 0 until GlowMandala.COLOURS) {
            val on = i == colour
            Surface(onClick = { onPick(i) }, modifier = Modifier.weight(1f).fillMaxHeight().semantics { contentDescription = (if (i < GlowInks.size) "Colour ${i + 1}" else "Rainbow") + if (on) ", chosen" else "" }, shape = CircleShape, color = Color.Transparent) {
                Canvas(Modifier.fillMaxSize()) { val r = min(size.width, size.height) * (if (on) .42f else .32f); val ink = if (i < GlowInks.size) GlowInks[i] else Color.White
                    if (on) drawCircle(Look.Plum, r * 1.22f, center)
                    if (i < GlowInks.size) drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White, ink, lerp(ink, Color.Black, .35f)), center - Offset(r * .3f, r * .3f), r * 1.4f), r, center)
                    else drawCircle(Brush.sweepGradient(GlowInks + GlowInks[0], center), r, center)
                    drawCircle(Color.White.copy(alpha = .7f), r * .25f, center - Offset(r * .35f, r * .35f)) }
            }
        }
        Surface(onClick = onFade, modifier = Modifier.width(72.dp).fillMaxHeight().semantics { contentDescription = if (fade) "Fade on: new lines fade away" else "Fade off" }, shape = RoundedCornerShape(22.dp), color = if (fade) Look.Plum else Look.Cream, contentColor = if (fade) Color.White else Look.Ink) {
            Box(contentAlignment = Alignment.Center) { Text("Fade", fontSize = 14.sp, fontWeight = FontWeight.Bold) }
        }
    }
}

// ==================== COVER AND GUIDE ====================

private fun glowDemoStroke(brush: Int, colour: Int, upTo: Float = 1f, f: (Float) -> Pair<Float, Float>): GlowStroke {
    val pts = ArrayList<Int>(); var t = 0f; while (t <= upTo + 1e-4f) { val (x, y) = f(t); pts += GlowMandala.pack(x, y); t += .025f }; if (pts.size < 2) pts += pts.last(); return GlowStroke(brush, colour, pts)
}

private fun DrawScope.glowDemo(pic: GlowPicture, extra: List<GlowStroke> = emptyList(), guide: List<Pair<Float, Float>> = emptyList()) {
    val c = center; val rad = size.minDimension / 2f * .92f
    drawGlowCanvas(pic, c, rad, true)
    clipCircle(c, rad) { for (s in pic.strokes + extra) glowEverySlice(pic, c) { drawGlowStroke(s, c, rad) }
        for ((x, y) in guide) for ((gx, gy) in GlowMandala.images(pic, x, y)) drawCircle(Color.White, rad * .008f, Offset(c.x + gx * rad, c.y + gy * rad), alpha = .4f) }
}

internal val GlowMandalaCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    val pic = GlowPicture(8, true, listOf(
        glowDemoStroke(0, 0) { t -> val a = t * .39f; (cos(a) * (.25f + .5f * kotlin.math.sin(t * PI.toFloat()))) to (sin(a) * (.25f + .5f * kotlin.math.sin(t * PI.toFloat()))) },
        glowDemoStroke(1, 2) { t -> (cos(t * .39f) * .82f) to (sin(t * .39f) * .82f) },
        glowDemoStroke(0, 1) { t -> (.1f + .35f * t) to (.12f * t) }))
    drawGlowPicture(pic)
}

internal val GlowMandalaGuide = arcadeGuide(
    GuidePage("Draw, and it repeats", "Every line you draw is copied round the circle and mirrored, like a kaleidoscope.", 3.2f) { t, _ ->
        val k = calmEase(t, .2f, 2.4f); val f = { q: Float -> (.15f + .6f * q) to (.25f * kotlin.math.sin(q * PI.toFloat())) }
        glowDemo(GlowPicture(8, true), listOf(glowDemoStroke(0, 1, k, f)))
        val (x, y) = f(k); val rad = size.minDimension / 2f * .92f; drawFinger(center + Offset(x * rad, y * rad), rad * .3f, 1f - calmEase(t, 2.6f, 3.1f), true)
    },
    GuidePage("Trace the dots", "Each level shows a faint pattern of dots. Draw over them until they are all lit.", 3.2f) { t, _ ->
        val k = calmEase(t, .3f, 2.4f); val f = { q: Float -> (cos(q * .39f) * .55f) to (sin(q * .39f) * .55f) }
        glowDemo(GlowPicture(8, true), listOf(glowDemoStroke(0, 2, k, f)), (0..8).map { f(it / 8f) }.filter { hypot(it.first, it.second) > 0f && kotlin.math.atan2(it.second, it.first) > k * .39f + .02f })
    },
    GuidePage("Brushes and colours", "Pick a glowing line, dots, a ribbon or sparkles, and any colour or the rainbow.", 3f) { t, _ ->
        val b = (t / .75f).toInt().coerceIn(0, 3); glowDemo(GlowPicture(6, true), listOf(glowDemoStroke(b, if (b == 3) 7 else b * 2) { q -> (.2f + .65f * q) to (.2f * kotlin.math.sin(q * 6f)) }))
    },
    GuidePage("Keep your favourites", "Turn on Fade for lines that drift away, or keep a mandala in your gallery.", 3f) { t, _ ->
        glowDemo(GlowPicture(12, true, listOf(glowDemoStroke(0, 4) { q -> (.3f + .5f * q) to (.2f * q) }, glowDemoStroke(1, 0) { q -> (cos(q * .26f) * .7f) to (sin(q * .26f) * .7f) })))
    }
)
