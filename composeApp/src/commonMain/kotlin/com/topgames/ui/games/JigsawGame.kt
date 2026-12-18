package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.Canvas as JigsawCanvas
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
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
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

// ==================== SHAPES ====================

/** One side of a piece from [a] to [b], bulging out ([dir] 1), in (-1) or straight (0). [n] points away from the piece. */
private fun Path.jigsawSide(a: Offset, b: Offset, dir: Int, n: Offset) {
    if (dir == 0) { lineTo(b.x, b.y); return }
    val t = b - a; val L = t.getDistance(); val nn = n * (dir.toFloat() * L)
    fun p(u: Float, v: Float) = a + t * u + nn * v
    val q1 = p(.36f, 0f); lineTo(q1.x, q1.y)
    val c1 = p(.42f, 0f); val c2 = p(.44f, .05f); val e1 = p(.40f, .11f); cubicTo(c1.x, c1.y, c2.x, c2.y, e1.x, e1.y)
    val c3 = p(.33f, .21f); val c4 = p(.40f, .27f); val e2 = p(.50f, .27f); cubicTo(c3.x, c3.y, c4.x, c4.y, e2.x, e2.y)
    val c5 = p(.60f, .27f); val c6 = p(.67f, .21f); val e3 = p(.60f, .11f); cubicTo(c5.x, c5.y, c6.x, c6.y, e3.x, e3.y)
    val c7 = p(.56f, .05f); val c8 = p(.58f, 0f); val e4 = p(.64f, 0f); cubicTo(c7.x, c7.y, c8.x, c8.y, e4.x, e4.y)
    lineTo(b.x, b.y)
}

/** A piece's outline with its cell's top left at [o], [w] × [h] big. */
private fun jigsawPiecePath(e: IntArray, o: Offset, w: Float, h: Float) = Path().apply {
    val tl = o; val tr = o + Offset(w, 0f); val br = o + Offset(w, h); val bl = o + Offset(0f, h)
    moveTo(tl.x, tl.y)
    jigsawSide(tl, tr, e[0], Offset(0f, -1f) * (h / w))
    jigsawSide(tr, br, e[1], Offset(1f, 0f) * (w / h))
    jigsawSide(br, bl, e[2], Offset(0f, 1f) * (h / w))
    jigsawSide(bl, tl, e[3], Offset(-1f, 0f) * (w / h))
    close()
}

/** Where things are on the table, in pixels: the picture frame, the tray and each piece's size. */
private class JigsawLay(val size: Size, s: JigsawState, wide: Boolean) {
    val frame: Rect; val tray: Rect
    init {
        val w = size.width; val h = size.height; val g = min(w, h) * .03f
        if (wide) { val fh = min(h - 2 * g, (w * .64f) * .75f); val fw = fh / .75f; frame = Rect(Offset(g, (h - fh) / 2), Size(fw, fh)); tray = Rect(frame.right + g, g, w - g, h - g) }
        else { val fw = w - 2 * g; val fh = fw * .75f; frame = Rect(Offset(g, g), Size(fw, fh)); tray = Rect(g, frame.bottom + g, w - g, h - g) }
    }
    val pw = frame.width / s.cols; val ph = frame.height / s.rows; val unit = min(pw, ph)
    val margin = max(pw, ph) * .3f
    private val grid = Jigsaw.trayGrid(s.size, tray.width / tray.height)
    val cellW = tray.width / grid.first; val cellH = tray.height / grid.second
    /** How small a piece is while it waits in the tray. */
    val small = min(1f, min(cellW / (pw * 1.72f), cellH / (ph * 1.72f)))
    fun home(i: Int, s: JigsawState) = Offset(frame.left + (i % s.cols + .5f) * pw, frame.top + (i / s.cols + .5f) * ph)
    fun slot(k: Int) = Offset(tray.left + (k % grid.first + .5f) * cellW, tray.top + (k / grid.first + .5f) * cellH)
    /** Where a loose piece's middle is now, kept on the table. */
    fun loose(p: JigsawPiece): Offset {
        val c = if (p.free) Offset(tray.left + p.fx / 1000f * tray.width, tray.top + p.fy / 1000f * tray.height) else slot(p.slot)
        return Offset(c.x.coerceIn(pw * .3f, size.width - pw * .3f), c.y.coerceIn(ph * .3f, size.height - ph * .3f))
    }
    fun scaleAt(c: Offset) = if (frame.inflate(unit * .2f).contains(c)) 1f else small
    fun toTray(c: Offset) = Offset((c.x - tray.left) / tray.width, (c.y - tray.top) / tray.height)
}

/** Each piece drawn once as a picture: the scene cut by its outline, with a bevel catching the light. */
private class JigsawCut {
    var key = ""; var picture: ImageBitmap? = null; val pieces = ArrayList<ImageBitmap>(); val paths = ArrayList<Path>()
    fun ensure(s: JigsawState, lay: JigsawLay) {
        val k = "${s.picture}/${s.cols}x${s.rows}/${s.tabs}/${lay.frame.width.toInt()}x${lay.frame.height.toInt()}"
        if (k == key) return; key = k; pieces.clear(); paths.clear()
        val fw = lay.frame.width.toInt().coerceAtLeast(4); val fh = lay.frame.height.toInt().coerceAtLeast(3)
        val pic = ImageBitmap(fw, fh).also { CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, JigsawCanvas(it), Size(fw.toFloat(), fh.toFloat())) { drawJigsawPicture(s.picture) } }
        picture = pic; val m = lay.margin; val pw = lay.pw; val ph = lay.ph
        for (i in 0 until s.size) {
            val path = jigsawPiecePath(Jigsaw.edges(s, i), Offset(m, m), pw, ph); paths += path
            val bw = (pw + 2 * m).toInt().coerceAtLeast(2); val bh = (ph + 2 * m).toInt().coerceAtLeast(2)
            pieces += ImageBitmap(bw, bh).also { img -> CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, JigsawCanvas(img), Size(bw.toFloat(), bh.toFloat())) {
                clipPath(path) { drawImage(pic, Offset(m - (i % s.cols) * pw, m - (i / s.cols) * ph)) }
                val e = lay.unit * .025f
                clipPath(path) { translate(e, e) { drawPath(path, Color.White.copy(alpha = .55f), style = Stroke(e * 2.2f)) }; translate(-e, -e) { drawPath(path, Color.Black.copy(alpha = .32f), style = Stroke(e * 2.2f)) } }
                drawPath(path, Color(0xFF3A2A40).copy(alpha = .35f), style = Stroke(e * .8f))
            } }
        }
    }
}

private class JigsawSnap(val index: Int, val from: Offset, var born: Long = 0L)

// ==================== SCREEN ====================

@Composable
internal fun JigsawGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { JigsawBoard(game, state, store, endless) }
}

@Composable
private fun JigsawBoard(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<JigsawState>(store, game.id, session) { it.isUsable && it.endless == endless && (endless || it.level == level && !Jigsaw.won(it)) }
    var now by remember(session) { mutableStateOf(saved?.let { if (Jigsaw.won(it)) Jigsaw.next(it, Random.nextInt(1, 1_000_000)) else it } ?: Jigsaw.new(level, endless, Random.nextInt(1, 1_000_000))) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }
    val cut = remember(session) { JigsawCut() }; val rng = remember(session) { Random(3) }
    var held by remember(session) { mutableIntStateOf(-1) }; var heldAt by remember(session) { mutableStateOf(Offset.Zero) }; var grab by remember(session) { mutableStateOf(Offset.Zero) }
    val lift = remember(session) { Animatable(0f) }
    val snaps = remember(session) { mutableStateListOf<JigsawSnap>() }
    var frame by remember(session) { mutableLongStateOf(0L) }; var ticking by remember(session) { mutableStateOf(false) }
    var hint by remember(session) { mutableStateOf<Pair<Int, String>?>(null) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var grown by remember(session) { mutableStateOf(false) }
    val alive = remember(session) { Animatable(0f) }; var aliveSince by remember(session) { mutableLongStateOf(0L) }
    val enter = remember(session) { Animatable(if (saved == null) 0f else 1f) }
    var order by remember(session) { mutableStateOf(listOf<Int>()) }  // loose pieces put down last are drawn on top
    LaunchedEffect(now.seed) { if (enter.value < 1f) { store.playClip("tot_tumble.wav", 0, .7f); enter.animateTo(1f, tween(700, easing = FastOutSlowInEasing)) } }
    LaunchedEffect(hint) { if (hint != null) { ticking = true; totFrameDelay(9000); hint = null } }
    LaunchedEffect(ticking) { if (!ticking) return@LaunchedEffect; while (true) { val t = withFrameNanos { it }; frame = t
        for (s in snaps) if (s.born == 0L) s.born = t; snaps.removeAll { t - it.born > 600_000_000L && it.born > 0 }
        if (aliveSince == 0L && alive.value > 0f) aliveSince = t
        if (snaps.isEmpty() && hint == null && held < 0 && alive.value == 0f) { ticking = false; break } } }
    fun shout(s: String) { scope.launch { cheer = s; delay(1500); if (cheer == s) cheer = null } }
    val won = Jigsaw.won(now)

    fun completed(lay: JigsawLay) {
        hint = null; store.playClip("tot_tada.wav", 0, .8f); haptic.performHapticFeedback(HapticFeedbackType.LongPress); ticking = true; aliveSince = 0L
        scope.launch { alive.snapTo(0f); alive.animateTo(1f, tween(500)) }
        for (k in 0 until 8) sparks.totConfetti(Offset(lay.frame.left + lay.frame.width * (k + .5f) / 8f, lay.frame.top + lay.frame.height * (.2f + .6f * (k % 2))), lay.unit * .25f, 2)
        shout(listOf("You did it!", "Hooray!", "Super puzzling!")[now.picture % 3])
        scope.launch { delay(700); store.playClip(totAnimalVoice(listOf(2, 13, 10, 0, 1, 7, 15, 13, 4, 6)[now.picture % 10]), 0, .7f) }
        if (endless) { store.updateVaultBestScore(game, now.done + 1); val s = now
            scope.launch { delay(3200); if (now === s) { now = Jigsaw.next(s, Random.nextInt(1, 1_000_000)); order = emptyList(); alive.snapTo(0f); enter.snapTo(0f); enter.animateTo(1f, tween(700)) } } }
        else if (!finished) { finished = true; val s = now; scope.launch { delay(2600); store.recordVaultWin(game, s.size * 10, "Puzzle done!", Jigsaw.stars(s)) } }
    }

    val current by rememberUpdatedState(now); val locked by rememberUpdatedState(finished)
    GameTable(
        ratio = { wide -> if (wide) 1.62f else .74f },
        top = { m, _ ->
            val got = Jigsaw.placedCount(now)
            if (endless) GoalCard(m, "Endless  ·  Puzzle ${now.done + 1}  ·  ${now.size} pieces", "$got of ${now.size} pieces in", Jigsaw.progress(now), "${now.done + if (won) 1 else 0}", "done")
            else GoalCard(m, "Level $level  ·  ${Jigsaw.PictureNames[now.picture].removePrefix("the ").replaceFirstChar { it.uppercase() }} puzzle", "$got of ${now.size} pieces in", Jigsaw.progress(now), "${now.size}", "pieces")
        },
        tools = { m, wide ->
            ToolGrid(m, wide,
                { ToolTile(it, Icons.Rounded.Lightbulb, "Hint", ready = !won) { store.playTap(); hint = Jigsaw.hint(now); if (!endless && hint != null) now = now.copy(hints = now.hints + 1) } },
                { ToolTile(it, Icons.Rounded.Dashboard, "Tidy", ready = !won && now.pieces.any { !it.placed && it.free }) { store.playClip("tot_tumble.wav", 0, .5f); now = Jigsaw.tidy(now); order = emptyList() } },
                { TotLockTile(it) { grown = true } })
        }
    ) { wide ->
        Box(Modifier.fillMaxSize()) {
            Canvas(
                Modifier.fillMaxSize().semantics { contentDescription = "A jigsaw of ${Jigsaw.PictureNames[now.picture]}: ${Jigsaw.placedCount(now)} of ${now.size} pieces in. Drag a piece onto the picture and it snaps into place." }
                    .pointerInput(session, wide) {
                        awaitPointerEventScope {
                            // Lets go of the piece in the hand at [c]: home if it is close enough, else down on the table.
                            fun land(c: Offset, lay: JigsawLay, s: JigsawState): Boolean {
                                val i = held; val home = lay.home(i, s); val pulled = jigsawPull(c, home, lay)
                                if (Jigsaw.snaps((pulled.x - home.x) / lay.pw, (pulled.y - home.y) / lay.ph)) {
                                    held = -1; now = Jigsaw.place(s, i) ?: s; snaps += JigsawSnap(i, pulled); hint = null; ticking = true
                                    val got = Jigsaw.placedCount(now)
                                    store.playClip("tot_snap_${rng.nextInt(1, 4)}.wav", (got - 1) % 8, .8f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    sparks.burst(home, Color(0xFFFFE08A), lay.unit * .35f, 8, .8f)
                                    if (Jigsaw.won(now)) completed(lay) else if (got == now.size / 2 && now.size >= 9) shout("Half way!")
                                    return true
                                }
                                return false
                            }
                            while (true) {
                                val e = awaitPointerEvent(); val ch = e.changes.firstOrNull() ?: continue
                                val s = current; val lay = JigsawLay(Size(size.width.toFloat(), size.height.toFloat()), s, wide)
                                if (ch.changedToDown()) {
                                    if (locked || held >= 0) continue
                                    // The topmost loose piece under the finger, forgiving a near miss.
                                    val loose = s.pieces.indices.filter { !s.pieces[it].placed }.sortedBy { order.indexOf(it) }
                                    var best = -1; var bd = Float.MAX_VALUE
                                    for (i in loose.reversed()) { val c = lay.loose(s.pieces[i]); val k = lay.scaleAt(c); val d = hypot((ch.position.x - c.x) / (lay.pw * k), (ch.position.y - c.y) / (lay.ph * k))
                                        if (d < .75f && d < bd - .25f) { best = i; bd = d } }
                                    if (best >= 0) {
                                        val c = lay.loose(s.pieces[best]); val k = lay.scaleAt(c)
                                        held = best; grab = (c - ch.position) / k; heldAt = ch.position; ticking = true
                                        scope.launch { lift.snapTo(k); lift.animateTo(1f, tween(160)) }
                                        store.playClip("tot_lift.wav", rng.nextInt(-2, 3), .7f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); if (hint?.first != best) hint = null
                                    }
                                    ch.consume()
                                } else if (ch.pressed && held >= 0) {
                                    heldAt = ch.position; ch.consume()
                                    // Held right over its place, the piece clicks in without being let go.
                                    val home = lay.home(held, s); val c = heldAt + grab
                                    if (hypot((c.x - home.x) / lay.pw, (c.y - home.y) / lay.ph) < .2f) land(c, lay, s)
                                } else if (!ch.pressed && held >= 0) {
                                    val i = held; val c = ch.position + grab
                                    if (!land(c, lay, s)) {
                                        held = -1; val t = lay.toTray(c); now = Jigsaw.drop(s, i, t.x, t.y); order = order.filter { it != i } + i
                                        store.playClip("tot_pat.wav", rng.nextInt(-2, 3), .7f)
                                    }
                                    ch.consume()
                                }
                            }
                        }
                    }
            ) {
                frame; val s = now; val lay = JigsawLay(size, s, wide); cut.ensure(s, lay); val dark = Look.dark
                val t = if (aliveSince > 0L) (frame - aliveSince) / 1e9f else 0f; val k = enter.value
                // The table and the tray cloth.
                drawTotWood(Offset.Zero, size, lay.unit * .25f, dark, Color(0xFFD9A066))
                drawRoundRect(if (dark) Color(0xFF1F4A52) else Color(0xFF9BDCCB), lay.tray.topLeft, lay.tray.size, CornerRadius(lay.unit * .2f))
                drawRoundRect(Color.White.copy(alpha = if (dark) .14f else .45f), lay.tray.topLeft + Offset(lay.unit * .07f, lay.unit * .07f), Size(lay.tray.size.width - lay.unit * .14f, lay.tray.size.height - lay.unit * .14f), CornerRadius(lay.unit * .15f),
                    style = Stroke(lay.unit * .025f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(lay.unit * .09f, lay.unit * .07f))))
                // The frame: a sunken board with the picture showing faintly where the pieces go.
                val f = lay.frame; val cr = CornerRadius(lay.unit * .08f)
                drawRoundRect(Color.Black.copy(alpha = .3f), f.topLeft - Offset(lay.unit * .06f, lay.unit * .04f), Size(f.size.width + lay.unit * .12f, f.size.height + lay.unit * .14f), CornerRadius(lay.unit * .12f))
                drawRoundRect(if (dark) Color(0xFF3B2E4A) else Color(0xFFF7EEDF), f.topLeft, f.size, cr)
                cut.picture?.let { drawImage(it, f.topLeft, alpha = .26f) }
                drawRoundRect(if (dark) Color(0xFF3B2E4A).copy(alpha = .35f) else Color.White.copy(alpha = .25f), f.topLeft, f.size, cr)
                for (i in 0 until s.size) if (!s.pieces[i].placed) translate(f.left + (i % s.cols) * lay.pw - lay.margin, f.top + (i / s.cols) * lay.ph - lay.margin) { drawPath(cut.paths[i], Color.White.copy(alpha = if (dark) .22f else .55f), style = Stroke(lay.unit * .02f)) }
                drawRoundRect(Color.Black.copy(alpha = .18f), f.topLeft, f.size, cr, style = Stroke(lay.unit * .05f))
                // Placed pieces lie flat; their seams fade away when the picture is whole.
                val seam = 1f - alive.value
                if (alive.value > 0f) clipRect(f.left, f.top, f.right, f.bottom) { translate(f.left, f.top) { drawIntoJigsawArea(f.size) { drawJigsawPicture(s.picture, t, true) } } }
                if (seam > 0f) for (i in 0 until s.size) { val p = s.pieces[i]; if (!p.placed || snaps.any { it.index == i } || i == held) continue
                    putSprite(cut.pieces[i], lay.home(i, s), lay.pw + 2 * lay.margin, lay.ph + 2 * lay.margin, seam) }
                // Hint: the spot glows and the piece pulses.
                val pulse = .5f + .5f * sin(frame / 1e9f * 5f)
                hint?.let { (i, _) -> if (i in s.pieces.indices && !s.pieces[i].placed) { translate(f.left + (i % s.cols) * lay.pw - lay.margin, f.top + (i / s.cols) * lay.ph - lay.margin) {
                    drawPath(cut.paths[i], Look.Honey.copy(alpha = .25f + .25f * pulse)); drawPath(cut.paths[i], Look.Honey, style = Stroke(lay.unit * (.04f + .03f * pulse))) } } }
                // Loose pieces with their card edge and a soft shadow, then the snapping ones, then the one in the hand.
                fun piece(i: Int, c: Offset, sc: Float, up: Float, glow: Boolean) {
                    val w = (lay.pw + 2 * lay.margin) * sc; val h = (lay.ph + 2 * lay.margin) * sc; val tl = c - Offset(w / 2, h / 2)
                    translate(tl.x + lay.unit * (.04f + .1f * up), tl.y + lay.unit * (.07f + .16f * up)) { scale(sc, sc, Offset.Zero) { drawPath(cut.paths[i], Color.Black.copy(alpha = .22f + .1f * up)) } }
                    translate(tl.x, tl.y + lay.unit * .035f * sc) { scale(sc, sc, Offset.Zero) { drawPath(cut.paths[i], Color(0xFFB98B5E)) } }
                    putSprite(cut.pieces[i], c, w, h)
                    if (glow) translate(tl.x, tl.y) { scale(sc, sc, Offset.Zero) { drawPath(cut.paths[i], Look.Honey, style = Stroke(lay.unit * (.04f + .04f * pulse) / sc)) } }
                }
                val loose = s.pieces.indices.filter { !s.pieces[it].placed && it != held }.sortedBy { order.indexOf(it) }
                for ((n, i) in loose.withIndex()) { val p = s.pieces[i]; val c0 = lay.loose(p)
                    val drop = calmEase(k, n * .02f, n * .02f + .5f); val c = c0 + Offset(0f, (1f - drop) * -lay.unit * 1.5f)
                    if (drop > 0f) piece(i, c, lay.scaleAt(c0) * (.6f + .4f * drop), 0f, hint?.first == i) }
                for (sn in snaps) { val p = if (sn.born == 0L) 0f else ((frame - sn.born) / 2.4e8f).coerceIn(0f, 1f); val home = lay.home(sn.index, s)
                    val back = p - 1f; val ease = 1f + 2.2f * back * back * back + 1.2f * back * back
                    val c = sn.from + (home - sn.from) * ease
                    if (p < 1f) piece(sn.index, c, 1f, 1f - p, false) else putSprite(cut.pieces[sn.index], home, lay.pw + 2 * lay.margin, lay.ph + 2 * lay.margin, seam)
                    if (p > .6f) { val r = (p - .6f) / .4f; drawCircle(Color.White.copy(alpha = .6f * (1f - r)), lay.unit * (.4f + .5f * r), home, style = Stroke(lay.unit * .06f * (1f - r))) } }
                if (held >= 0 && held in s.pieces.indices) { val c = jigsawPull(heldAt + grab * lift.value, lay.home(held, s), lay); piece(held, c, lift.value * 1.06f, 1f, false) }
            }
            SparkLayer(sparks, Modifier.fillMaxSize())
            Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
            CalmHintCard(hint?.second, !wide) { hint = null }
        }
    }
    TotGrownUps(grown, store, game, endless, state.dailyModeActive, now.pace, onPace = { p -> now = Jigsaw.new(1, true, Random.nextInt(1, 1_000_000), p, done = now.done); order = emptyList(); grown = false; hint = null }, onClose = { grown = false }) {
        if (endless) LookButton("New puzzle", Modifier.fillMaxWidth(), quiet = true) { grown = false; now = Jigsaw.new(1, true, Random.nextInt(1, 1_000_000), now.pace, done = now.done); order = emptyList(); hint = null }
    }
}

/** The pull of home on a piece that comes close: nothing far away, then stronger and stronger. */
private fun jigsawPull(c: Offset, home: Offset, lay: JigsawLay): Offset {
    val d = hypot((c.x - home.x) / lay.pw, (c.y - home.y) / lay.ph); if (d >= Jigsaw.PULL) return c
    val k = (1f - d / Jigsaw.PULL).let { it * it } * .55f
    return c + (home - c) * k
}

private inline fun DrawScope.drawIntoJigsawArea(area: Size, crossinline paint: DrawScope.() -> Unit) { val keep = drawContext.size; drawContext.size = area; paint(); drawContext.size = keep }

// ==================== COVER AND GUIDE ====================

private fun DrawScope.jigsawDemo(pic: Int, cols: Int, rows: Int, placed: (Int) -> Boolean, moving: Int = -1, at: Offset = Offset.Zero, t: Float = 0f): Pair<Rect, Size> {
    val s = Jigsaw.new(1, true, 9).copy(cols = cols, rows = rows, picture = pic, tabs = String(CharArray(Jigsaw.tabCount(cols, rows)) { i -> if (i % 3 == 0) '0' else '1' }), pieces = List(cols * rows) { JigsawPiece(it) })
    val fw = min(size.width * .92f, size.height * .92f / .75f); val fh = fw * .75f; val f = Rect(Offset((size.width - fw) / 2, (size.height - fh) / 2), Size(fw, fh))
    val pw = fw / cols; val ph = fh / rows; val m = max(pw, ph) * .3f
    drawTotWood(f.topLeft - Offset(fw * .04f, fw * .04f), Size(f.size.width + fw * .08f, f.size.height + fw * .08f), fw * .04f, Look.dark, Color(0xFFD9A066))
    drawRoundRect(Color(0xFFF7EEDF), f.topLeft, f.size)
    translate(f.left, f.top) { drawIntoJigsawArea(f.size) { drawJigsawPicture(pic, t) } }
    drawRect(Color(0xFFF7EEDF).copy(alpha = .72f), f.topLeft, f.size)
    for (i in 0 until s.size) {
        val path = jigsawPiecePath(Jigsaw.edges(s, i), Offset(f.left + (i % cols) * pw, f.top + (i / cols) * ph), pw, ph)
        if (placed(i) || i == moving) {
            val shift = if (i == moving) at else Offset.Zero
            translate(shift.x, shift.y) {
                if (i == moving) translate(fw * .01f, fw * .02f) { drawPath(path, Color.Black.copy(alpha = .25f)) }
                clipPath(path) { translate(f.left, f.top) { drawIntoJigsawArea(f.size) { drawJigsawPicture(pic, t) } } }
                drawPath(path, Color(0xFF3A2A40).copy(alpha = .4f), style = Stroke(fw * .004f))
            }
        } else drawPath(path, Color.White.copy(alpha = .8f), style = Stroke(fw * .005f))
    }
    return f to Size(pw, ph)
}

internal val JigsawCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    jigsawDemo(0, 3, 2, { it != 4 }, 4, Offset(size.minDimension * .1f, size.minDimension * .12f))
}

internal val JigsawGuide = arcadeGuide(
    GuidePage("Drag a piece", "Pick up a piece with your finger and drag it onto the picture.", 3f) { t, _ ->
        val k = calmEase(t, .4f, 2f); val (f, p) = jigsawDemo(0, 2, 2, { it < 3 }, 3, Offset(f0(size) * (1f - k), size.height * .25f * (1f - k)))
        drawFinger(Offset(f.left + p.width * 1.5f + f0(size) * (1f - k), f.top + p.height * 1.6f + size.height * .25f * (1f - k)), p.height * .5f, 1f - calmEase(t, 2.3f, 2.7f), true)
    },
    GuidePage("It snaps in", "Close is good enough. The piece feels the pull of its place and clicks home.", 3f) { t, _ ->
        val k = calmEase(t, .3f, 1.3f); val snap = calmEase(t, 1.3f, 1.6f)
        jigsawDemo(3, 3, 2, { it != 1 || snap >= 1f }, if (snap < 1f) 1 else -1, Offset(size.width * .12f * (1f - k) * (1f - snap), size.height * .1f * (1f - k) * (1f - snap)))
    },
    GuidePage("Bigger puzzles", "Puzzles start with four big pieces and slowly grow to twenty-four.", 3f) { t, _ ->
        val g = Jigsaw.Grids[((t / 3f) * 7).toInt().coerceIn(0, 6)]; jigsawDemo(7, g.first, g.second, { true })
    },
    GuidePage("The picture comes alive", "Finish a puzzle and the animals cheer. Grown-ups can hold the lock for Endless.", 3f) { t, _ -> jigsawDemoAlive(t) }
)

private fun f0(s: Size) = s.width * .3f

private fun DrawScope.jigsawDemoAlive(t: Float) {
    val fw = min(size.width * .92f, size.height * .92f / .75f); val fh = fw * .75f; val f = Rect(Offset((size.width - fw) / 2, (size.height - fh) / 2), Size(fw, fh))
    drawTotWood(f.topLeft - Offset(fw * .04f, fw * .04f), Size(f.size.width + fw * .08f, f.size.height + fw * .08f), fw * .04f, Look.dark, Color(0xFFD9A066))
    translate(f.left, f.top) { drawIntoJigsawArea(f.size) { drawJigsawPicture(5, t, true) } }
}
