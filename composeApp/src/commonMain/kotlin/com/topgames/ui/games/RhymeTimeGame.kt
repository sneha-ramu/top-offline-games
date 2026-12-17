package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.games.RhymeCard
import com.topgames.core.games.RhymeState
import com.topgames.core.games.RhymeTime
import com.topgames.ui.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

// Rhyme Time: picture cards on a picnic blanket. Tap two that rhyme and they hop together and pair off. A pencil at the
// top is the clock: it wears down as time passes.

@Composable
internal fun RhymeTimeGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { RhymeTable(game, state, store, endless) }
}

/** Where the pencil clock and each card sit. */
private class RhymeSpace(val size: Size, val count: Int, val cols: Int) {
    val rows = ceil(count / cols.toFloat()).toInt().coerceAtLeast(1)
    val pad = min(size.width, size.height) * .035f
    val clock = Rect(pad, pad * .8f, size.width - pad, pad * .8f + size.height * .06f)
    val area = Rect(pad, clock.bottom + pad * .8f, size.width - pad, size.height - pad)
    val gap = min(area.width, area.height) * .025f
    val cw: Float; val ch: Float
    init {
        val w = (area.width - gap * (cols - 1)) / cols; val h = (area.height - gap * (rows - 1)) / rows
        if (w / h > .84f) { ch = h; cw = h * .84f } else { cw = w; ch = w / .84f }
    }
    fun centre(i: Int): Offset {
        val r = i / cols; val c = i % cols; val inRow = if (r == rows - 1) count - r * cols else cols
        val x0 = area.center.x - (inRow * cw + (inRow - 1) * gap) / 2
        val y0 = area.center.y - (rows * ch + (rows - 1) * gap) / 2
        return Offset(x0 + c * (cw + gap) + cw / 2, y0 + r * (ch + gap) + ch / 2)
    }
    fun hit(p: Offset): Int? = (0 until count).firstOrNull { val c = centre(it); kotlin.math.abs(p.x - c.x) < cw / 2 && kotlin.math.abs(p.y - c.y) < ch / 2 }
}

private class RhymeFlight(val a: RhymeCard, val b: RhymeCard, val from: Offset, val to: Offset)

@Composable
private fun RhymeTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }
    val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<RhymeState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.cards.isNotEmpty() && it.cards.all { c -> c.word in RhymeTime.words } && !RhymeTime.over(it) }
    var now by remember(session) { mutableStateOf(saved ?: if (endless) RhymeTime.endless(Random.nextInt(1, Int.MAX_VALUE)) else RhymeTime.new(level, Random.nextInt(1, Int.MAX_VALUE))) }
    var kept by remember(session) { mutableStateOf(true) }
    AutoSaveGame(store, game.id, session, inProgress = kept) { now }
    var finishing by remember(session) { mutableStateOf(false) }; var roundUp by remember(session) { mutableStateOf(false) }; var ready by remember(session) { mutableStateOf(false) }
    var note by remember(session) { mutableStateOf<String?>(null) }; var noteJob by remember(session) { mutableStateOf<Job?>(null) }
    var cheer by remember(session) { mutableStateOf<String?>(null) }
    var hinted by remember(session) { mutableStateOf<Pair<Int, Int>?>(null) }
    var missed by remember(session) { mutableStateOf<Pair<Int, Int>?>(null) }
    var boardPx by remember { mutableStateOf(Size(1f, 1f)) }
    val ink = rememberPuzzleInk(); val measurer = rememberTextMeasurer(0)
    val lift = remember(session) { HashMap<Int, Animatable<Float, AnimationVector1D>>() }
    val born = remember(session) { HashMap<Int, Animatable<Float, AnimationVector1D>>() }
    val flights = remember(session) { mutableStateListOf<RhymeFlight>() }; val fly = remember(session) { Animatable(1f) }
    val shake = remember(session) { Animatable(0f) }; val intro = remember(session) { Animatable(0f) }; val glow = remember(session) { Animatable(0f) }
    val deal = remember(session) { Animatable(0f) }
    LaunchedEffect(session) { while (true) { glow.animateTo(1f, tween(550)); glow.animateTo(0f, tween(550)) } }
    LaunchedEffect(now.seed.takeIf { now.found == 0 && !now.endless } ?: 0, roundUp) {
        if (roundUp || RhymeTime.over(now)) return@LaunchedEffect
        ready = false; deal.snapTo(0f); store.playClip("card_shuffle_riffle.wav", gain = .45f); launch { deal.animateTo(1f, tween(900, easing = FastOutSlowInEasing)) }
        intro.snapTo(0f); intro.animateTo(1f, tween(300)); delay(2000); ready = true; delay(900); intro.animateTo(0f, tween(500))
    }

    fun say(words: String) { note = words; noteJob?.cancel(); noteJob = scope.launch { delay(1600); note = null } }
    fun liftOf(id: Int) = lift.getOrPut(id) { Animatable(0f) }

    fun finish() {
        if (finishing) return
        finishing = true; hinted = null
        scope.launch {
            if (RhymeTime.won(now)) {
                delay(500); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                for (k in 0..4) { store.playClip("marimba_win_note.wav", listOf(0, 4, 7, 12, 16)[k], .55f); delay(110) }
                cheer = RhymeTime.praise(now); delay(1300); kept = false
                store.recordVaultWin(game, RhymeTime.finalScore(now), RhymeTime.praise(now), RhymeTime.stars(now))
            } else {
                store.playClip("pizza_ding.wav", -3, .5f); haptic.performHapticFeedback(HapticFeedbackType.LongPress); say("Time is up!")
                delay(1300)
                if (endless) { store.updateVaultBestScore(game, now.score); roundUp = true }
                else { kept = false; store.recordVaultLoss(game, "Time is up", "You found ${now.found} of ${now.goal} pairs. A new set of cards is waiting.") }
            }
        }
    }
    LaunchedEffect(session) { if (RhymeTime.over(now)) finish() }

    fun tapCard(id: Int) {
        if (finishing || !ready) return
        val before = now
        when (val t = RhymeTime.tap(now, id)) {
            is RhymeTime.Tap.None -> {}
            is RhymeTime.Tap.Picked -> {
                now = t.s; hinted = null; store.playClip("word_card_pick.wav", gain = .5f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                for (c in now.cards) { val on = c.id == now.picked; val a = liftOf(c.id); if ((a.targetValue > .5f) != on) scope.launch { a.animateTo(if (on) 1f else 0f, spring(dampingRatio = .5f, stiffness = 520f)) } }
            }
            is RhymeTime.Tap.Miss -> {
                now = t.s; missed = t.a.id to t.b.id; store.playClip("word_no.wav", gain = .4f)
                scope.launch { liftOf(t.a.id).animateTo(0f, tween(200)) }
                scope.launch { shake.snapTo(1f); shake.animateTo(0f, tween(450, easing = LinearEasing)); missed = null }
            }
            is RhymeTime.Tap.Pair -> {
                val sp = RhymeSpace(boardPx, before.cards.size, before.cols)
                val ia = before.cards.indexOfFirst { it.id == t.a.id }; val ib = before.cards.indexOfFirst { it.id == t.b.id }
                flights.clear(); flights += RhymeFlight(t.a, t.b, sp.centre(ia), sp.centre(ib))
                now = t.s; hinted = null
                for (c in now.cards) if (c.id !in before.cards.map { it.id }) born.getOrPut(c.id) { Animatable(0f) }.let { a -> scope.launch { delay(650); a.animateTo(1f, spring(dampingRatio = .55f, stiffness = 300f)) } }
                scope.launch { fly.snapTo(0f); fly.animateTo(1f, tween(780, easing = FastOutSlowInEasing)); flights.clear() }
                scope.launch {
                    delay(380); val mid = (sp.centre(ia) + sp.centre(ib)) / 2f
                    sparks.burst(mid, Color(0xFFFFD45E), sp.cw * .5f, 10, 1f); sparks.say("${t.a.word.uppercase()} · ${t.b.word.uppercase()}  +${t.points}", mid - Offset(0f, sp.ch * .3f), Color.White, now.combo >= 3)
                }
                store.playClip("memory_pair.wav", gain = .55f); store.playClip("word_found_${(now.combo).coerceIn(1, 3)}.wav", gain = .45f)
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                if (now.combo >= 3) cheer = listOf("Rhyme run!", "On a roll!", "Brilliant!")[now.combo % 3].also { c -> scope.launch { delay(900); if (cheer == c) cheer = null } }
                if (RhymeTime.won(now)) finish()
            }
        }
    }
    fun hint() {
        if (finishing || !ready) return
        val h = RhymeTime.hintPair(now) ?: return
        now = RhymeTime.hint(now); hinted = h; store.playClip("marimba_win_note.wav", -5, .45f)
        scope.launch { delay(2600); if (hinted == h) hinted = null }
    }

    val running = ready && !finishing && !roundUp && !RhymeTime.over(now)
    LaunchedEffect(running) {
        if (!running) return@LaunchedEffect
        var last = withFrameNanos { it }; var sec = 99
        while (true) withFrameNanos { t ->
            val dt = ((t - last) / 1e9f).coerceIn(0f, .1f); last = t
            now = RhymeTime.tick(now, dt)
            val s = now.left.toInt(); if (s < 5 && s != sec) { sec = s; store.playClip("pizza_tick.wav", gain = .35f) } else if (s >= 5) sec = 99
            if (RhymeTime.over(now)) finish()
        }
    }

    PuzzleRoom({ _, _ -> false }) { low -> BoxWithConstraints(Modifier.fillMaxSize()) { val short = !low && maxHeight < 700.dp
        val dark = Look.dark
        val rows = ceil(now.cards.size / now.cols.toFloat()).toInt()
        GameTable(
            ratio = { wide -> ((now.cols * .84f) / (rows + .2f) * (if (wide) 1f else 1f)).coerceIn(.62f, 1.5f) }, side = if (low) 300.dp else 340.dp,
            top = { m, _ ->
                if (endless) GoalCard(m, "Endless  ·  ${now.found} pairs", "Pairs add time", null, badge = "${now.left.toInt()}s", badgeLabel = "left", low = low || now.left < 6f)
                else GoalCard(m, "Level ${now.level}  ·  Find ${now.goal} rhyming pairs", "${now.found} of ${now.goal} pairs", now.found / now.goal.toFloat(), badge = "${now.left.toInt()}s", badgeLabel = "left", low = now.left < 6f)
            },
            tools = { m, _ ->
                val list = listOf(PuzzleTool(Icons.Rounded.Lightbulb, "Hint", ready = running) { hint() }) + if (!state.dailyModeActive) listOf(endlessTool(store, game.id, endless, true)) else emptyList()
                if (low) Row(m, horizontalArrangement = Arrangement.SpaceEvenly) { list.forEach { RoundTool(it) } }
                else Row(m, horizontalArrangement = Arrangement.spacedBy(8.dp)) { list.forEach { t -> ToolTile(Modifier.weight(1f).height(if (short) 56.dp else 66.dp), t.icon, t.label, ready = t.ready, onClick = t.onClick) } }
            }
        ) { _ ->
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize().onSizeChanged { boardPx = Size(it.width.toFloat(), it.height.toFloat()) }
                    .semantics { contentDescription = "Rhyme cards: " + RhymeTime.live(now).joinToString(", ") { it.word } }
                    .pointerInput(session) { detectTapGestures { p -> val sp = RhymeSpace(Size(size.width.toFloat(), size.height.toFloat()), now.cards.size, now.cols); sp.hit(p)?.let { i -> tapCard(now.cards[i].id) } } }) {
                    val sp = RhymeSpace(size, now.cards.size, now.cols)
                    drawRhymeBlanket(sp, dark)
                    drawRhymePencil(sp, (now.left / now.full).coerceIn(0f, 1f), now.left < 5f && glow.value > .5f)
                    val n = now.cards.size; val flying = flights.flatMap { listOf(it.a.id, it.b.id) }.toSet()
                    for ((i, c) in now.cards.withIndex()) {
                        if (c.gone || c.id in flying) continue
                        val k = smooth(deal.value * (1f + n * .06f) - i * .06f, 0f, 1f) * (born[c.id]?.value ?: 1f); if (k <= .01f) continue
                        val miss = missed?.let { c.id == it.first || c.id == it.second } == true
                        val jig = if (miss) sin(shake.value * 30f) * shake.value * sp.cw * .05f else 0f
                        val hint = hinted?.let { c.id == it.first || c.id == it.second } == true
                        val l = lift[c.id]?.value ?: 0f
                        val at = sp.centre(i) + Offset(jig, -sp.ch * .05f * l)
                        scale(k, at) { rotate(if (miss) jig * .4f else (i % 3 - 1) * 1.2f * (1f - l), at) { drawRhymeCard(ink, at, sp.cw, sp.ch, c.word, l, if (hint) .5f + .5f * glow.value else 0f, if (miss) shake.value else 0f) } }
                    }
                    for (f in flights) {
                        val k = fly.value; val mid = (f.from + f.to) / 2f; val hop = sin(k * PI.toFloat()) * sp.ch * .25f
                        val pa = lerpOffset(f.from, mid + Offset(-sp.cw * .28f, 0f), smooth(k, 0f, .5f)) - Offset(0f, hop); val pb = lerpOffset(f.to, mid + Offset(sp.cw * .28f, 0f), smooth(k, 0f, .5f)) - Offset(0f, hop)
                        val sc = 1f - smooth(k, .55f, 1f) * .9f; val al = 1f - smooth(k, .7f, 1f)
                        scale(sc, pa) { rotate(-8f * smooth(k, 0f, .5f), pa) { drawRhymeCard(ink, pa, sp.cw, sp.ch, f.a.word, 1f, 0f, 0f, al, true) } }
                        scale(sc, pb) { rotate(8f * smooth(k, 0f, .5f), pb) { drawRhymeCard(ink, pb, sp.cw, sp.ch, f.b.word, 1f, 0f, 0f, al, true) } }
                    }
                    if (intro.value > 0f) {
                        // A soft band behind the one-line instruction, so it reads clearly over the cards.
                        val line = if (endless) "Pair the rhymes. Each pair adds time" else "Level ${now.level}  ·  Tap two pictures that rhyme"
                        val px = minOf(size.width * .06f, size.height * .05f, size.width * .86f / (line.length * .56f)); val cy = sp.area.top + sp.area.height * .5f
                        drawRoundRect(Color(0xFF3B2A5C).copy(alpha = .82f * intro.value), Offset(size.width * .03f, cy - px * 1.1f), Size(size.width * .94f, px * 2.2f), CornerRadius(px * 1.1f))
                        readableText(measurer, line, Offset(size.width / 2, cy), px, Color.White, FontWeight.Black, intro.value)
                    }
                }
                SparkLayer(sparks, Modifier.fillMaxSize())
                Box(Modifier.align(Alignment.TopCenter).padding(top = 40.dp)) { WordNote(note) }
                Cheer(cheer)
                if (roundUp) RoundCard(true, 2, Mood.HAPPY, "Time is up", "${now.found} rhyming pairs and ${now.score} points.", null, "You" to "Clock", "Play again") {
                    now = RhymeTime.endless(Random.nextInt(1, Int.MAX_VALUE)); born.clear(); lift.clear(); roundUp = false; finishing = false; store.playTap()
                }
            }
        }
    } }
}

private fun lerpOffset(a: Offset, b: Offset, t: Float) = Offset(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)

// ==================== DRAWING ====================

/** A gingham picnic blanket: red and cream by day, deep blue by night. */
private fun DrawScope.drawRhymeBlanket(sp: RhymeSpace, dark: Boolean) {
    val r = CornerRadius(min(size.width, size.height) * .05f)
    val base = if (dark) Color(0xFF1E2747) else Color(0xFFFFF6EA); val stripe = if (dark) Color(0xFF3A4C8A) else Color(0xFFE85A5A)
    drawRoundRect(Color.Black.copy(alpha = .18f), Offset(0f, size.height * .008f), size, r)
    drawRoundRect(base, Offset.Zero, size, r)
    clipRect {
        val step = min(size.width, size.height) / 9f
        var x = 0f; while (x < size.width) { drawRect(stripe.copy(alpha = if (dark) .45f else .28f), Offset(x, 0f), Size(step / 2, size.height)); x += step }
        var y = 0f; while (y < size.height) { drawRect(stripe.copy(alpha = if (dark) .45f else .28f), Offset(0f, y), Size(size.width, step / 2)); y += step }
        // A soft shine and stitched hem.
        drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = if (dark) .05f else .25f), Color.Transparent), 0f, size.height * .4f), Offset.Zero, size)
        val inset = sp.pad * .35f
        drawRoundRect(Color.White.copy(alpha = if (dark) .25f else .7f), Offset(inset, inset), Size(size.width - inset * 2, size.height - inset * 2), CornerRadius(r.x * .8f),
            style = Stroke(sp.pad * .07f, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(sp.pad * .25f, sp.pad * .2f))))
    }
}

/** The clock: a yellow pencil that wears down from the right as time passes. */
private fun DrawScope.drawRhymePencil(sp: RhymeSpace, k: Float, warn: Boolean) {
    val r = sp.clock; val h = r.height * .62f; val y = r.center.y - h / 2; val tip = h * 1.25f
    val len = (r.width - tip - h * .9f) * k + h * .9f
    val x0 = r.left + tip
    // Shavings trail where the pencil has worn away.
    drawRoundRect(Color.Black.copy(alpha = .12f), Offset(r.left, y + h * .25f), Size(r.width, h * .9f), CornerRadius(h * .4f))
    // Point.
    drawPath(Path().apply { moveTo(r.left, r.center.y); lineTo(x0, y); lineTo(x0, y + h); close() }, Color(0xFFF2D2A2))
    drawPath(Path().apply { moveTo(r.left, r.center.y); lineTo(r.left + tip * .35f, r.center.y - h * .18f); lineTo(r.left + tip * .35f, r.center.y + h * .18f); close() }, Color(0xFF3A2E3F))
    // Body, three faces of yellow.
    val bodyEnd = x0 + len - h * .9f
    drawRect(Brush.verticalGradient(listOf(Color(0xFFFFE07A), Color(0xFFFFC42E), Color(0xFFE59A12)), y, y + h), Offset(x0, y), Size(bodyEnd - x0, h))
    drawLine(Color(0xFFFFF2B8), Offset(x0, y + h * .33f), Offset(bodyEnd, y + h * .33f), h * .06f)
    drawLine(Color(0xFFC77F0A), Offset(x0, y + h * .7f), Offset(bodyEnd, y + h * .7f), h * .05f)
    // Metal band and pink eraser.
    drawRect(Brush.verticalGradient(listOf(Color(0xFFE6E9EF), Color(0xFF9CA3B2)), y, y + h), Offset(bodyEnd, y), Size(h * .38f, h))
    drawRoundRect(if (warn) Color(0xFFFF4D6D) else Color(0xFFF59BB0), Offset(bodyEnd + h * .36f, y), Size(h * .55f, h), CornerRadius(h * .25f))
}

private val RhymeInk = Color(0xFF3A2E3F)

/** A picture card: cream face, a coloured border by word family, the picture and its word. */
private fun DrawScope.drawRhymeCard(ink: PuzzleInk, c: Offset, w: Float, h: Float, word: String, lifted: Float, hint: Float, miss: Float, alpha: Float = 1f, matched: Boolean = false) {
    if (alpha <= .01f) return
    val o = c - Offset(w / 2, h / 2); val r = CornerRadius(w * .12f)
    drawRoundRect(Color.Black.copy(alpha = (.18f + .12f * lifted) * alpha), o + Offset(0f, h * (.03f + .04f * lifted)), Size(w, h), r)
    drawRoundRect(lerp(Color(0xFFFFFCF5), Color(0xFFFFE9EC), miss), o, Size(w, h), r, alpha = alpha)
    drawRoundRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = .9f), Color(0xFFF7EEDC).copy(alpha = .0f)), o.y, o.y + h * .5f), o, Size(w, h * .5f), r, alpha = alpha)
    val ring = when { matched -> Color(0xFF3FAE6A); hint > 0f -> Color(0xFF3FAE6A).copy(alpha = hint); lifted > .05f -> Color(0xFFFFB82E); miss > 0f -> Color(0xFFE8546B); else -> Color(0xFFE6D6BD) }
    drawRoundRect(ring.copy(alpha = ring.alpha * alpha), o, Size(w, h), r, style = Stroke(w * (if (lifted > .05f || hint > 0f || matched) .045f else .02f)))
    val pic = min(w * .78f, h * .62f)
    rhymePicture(ink, word, Offset(c.x, o.y + h * .4f), pic, alpha)
    with(ink) { word(word.uppercase(), Offset(c.x, o.y + h * .85f), min(h * .13f, w * .2f), RhymeInk, FontWeight.Black, alpha) }
}

/** Every picture, drawn from simple shapes in a box [s] wide round [c]. */
private fun DrawScope.rhymePicture(ink: PuzzleInk, word: String, c: Offset, s: Float, a: Float) {
    fun p(x: Float, y: Float) = Offset(c.x + x * s, c.y + y * s)
    fun circle(x: Float, y: Float, r: Float, col: Color, line: Boolean = true) { drawCircle(col, r * s, p(x, y), alpha = a); if (line) drawCircle(RhymeInk, r * s, p(x, y), alpha = a, style = Stroke(s * .025f)) }
    fun oval(x: Float, y: Float, w: Float, h: Float, col: Color, line: Boolean = true) { drawOval(col, p(x - w / 2, y - h / 2), Size(w * s, h * s), alpha = a); if (line) drawOval(RhymeInk, p(x - w / 2, y - h / 2), Size(w * s, h * s), alpha = a, style = Stroke(s * .025f)) }
    fun box(x: Float, y: Float, w: Float, h: Float, col: Color, rr: Float = .03f, line: Boolean = true) { drawRoundRect(col, p(x - w / 2, y - h / 2), Size(w * s, h * s), CornerRadius(rr * s), alpha = a); if (line) drawRoundRect(RhymeInk, p(x - w / 2, y - h / 2), Size(w * s, h * s), CornerRadius(rr * s), alpha = a, style = Stroke(s * .025f)) }
    fun shape(col: Color, line: Boolean = true, vararg pts: Pair<Float, Float>) { val path = Path().apply { pts.forEachIndexed { i, (x, y) -> val q = p(x, y); if (i == 0) moveTo(q.x, q.y) else lineTo(q.x, q.y) }; close() }
        drawPath(path, col, alpha = a); if (line) drawPath(path, RhymeInk, alpha = a, style = Stroke(s * .025f, join = StrokeJoin.Round)) }
    fun line(x1: Float, y1: Float, x2: Float, y2: Float, col: Color = RhymeInk, w: Float = .03f) = drawLine(col, p(x1, y1), p(x2, y2), w * s, StrokeCap.Round, alpha = a)
    fun eyes(y: Float, gap: Float, r: Float = .035f, x: Float = 0f) { for (d in listOf(-1f, 1f)) { drawCircle(RhymeInk, r * s, p(x + d * gap, y), alpha = a); drawCircle(Color.White, r * .35f * s, p(x + d * gap + r * .3f, y - r * .3f), alpha = a) } }
    fun smile(x: Float, y: Float, w: Float) = drawArc(RhymeInk, 20f, 140f, false, p(x - w / 2, y - w / 2), Size(w * s, w * s), alpha = a, style = Stroke(s * .025f, cap = StrokeCap.Round))
    val orange = Color(0xFFF59A3C); val brown = Color(0xFFA0683C); val green = Color(0xFF5DBB63); val yellow = Color(0xFFFFD23F); val red = Color(0xFFE8504F); val blue = Color(0xFF4A9BE0); val grey = Color(0xFFA8AEB8); val pink = Color(0xFFF7A1B5); val white = Color(0xFFFDFDFD)
    when (word) {
        "cat" -> { shape(orange, true, -.3f to -.05f, -.28f to -.38f, -.08f to -.2f); shape(orange, true, .3f to -.05f, .28f to -.38f, .08f to -.2f); circle(0f, .05f, .32f, orange); eyes(-.02f, .12f); shape(pink, false, -.04f to .08f, .04f to .08f, 0f to .13f); for (d in listOf(-1f, 1f)) { line(d * .1f, .13f, d * .38f, .08f, w = .015f); line(d * .1f, .16f, d * .38f, .2f, w = .015f) } }
        "hat" -> { oval(0f, .25f, .8f, .16f, Color(0xFF3B3A4A)); box(0f, -.02f, .46f, .52f, Color(0xFF3B3A4A), .04f); box(0f, .14f, .46f, .1f, red, .0f) }
        "bat" -> { shape(Color(0xFF6E58A8), true, -.05f to -.05f, -.45f to -.25f, -.38f to .02f, -.3f to -.04f, -.22f to .1f, -.14f to .02f, -.05f to .12f); shape(Color(0xFF6E58A8), true, .05f to -.05f, .45f to -.25f, .38f to .02f, .3f to -.04f, .22f to .1f, .14f to .02f, .05f to .12f)
            circle(0f, 0f, .15f, Color(0xFF6E58A8)); shape(Color(0xFF6E58A8), false, -.12f to -.08f, -.1f to -.24f, -.03f to -.12f); shape(Color(0xFF6E58A8), false, .12f to -.08f, .1f to -.24f, .03f to -.12f); eyes(-.02f, .055f, .025f) }
        "dog" -> { oval(-.27f, .02f, .16f, .38f, brown); oval(.27f, .02f, .16f, .38f, brown); circle(0f, 0f, .3f, Color(0xFFE0B27A)); oval(0f, .12f, .26f, .18f, Color(0xFFF5DDB8)); eyes(-.06f, .11f); oval(0f, .07f, .1f, .07f, RhymeInk, false); oval(0f, .22f, .07f, .1f, pink) }
        "frog" -> { circle(-.18f, -.18f, .12f, green); circle(.18f, -.18f, .12f, green); oval(0f, .07f, .78f, .5f, green); circle(-.18f, -.2f, .07f, white, false); circle(.18f, -.2f, .07f, white, false); eyes(-.2f, .18f, .035f); smile(0f, .02f, .4f) }
        "log" -> { box(-.05f, .02f, .7f, .34f, brown, .17f); oval(.3f, .02f, .2f, .34f, Color(0xFFE9C38E)); drawCircle(brown, .06f * s, p(.3f, .02f), alpha = a, style = Stroke(s * .02f)); line(-.3f, -.06f, -.05f, -.06f, Color(0xFF7A4A24), .02f); line(-.25f, .1f, .05f, .1f, Color(0xFF7A4A24), .02f) }
        "bee" -> { oval(-.12f, -.22f, .26f, .2f, Color(0xFFCFEFFF)); oval(.1f, -.24f, .26f, .2f, Color(0xFFCFEFFF)); oval(0f, .05f, .66f, .4f, yellow); for (x in listOf(-.1f, .06f)) box(x, .05f, .08f, .38f, RhymeInk, .02f, false); circle(.33f, .0f, .1f, RhymeInk, false); eyes(-.02f, .0f, .02f, .36f); shape(RhymeInk, false, -.33f to .02f, -.42f to .05f, -.33f to .08f) }
        "tree" -> { box(0f, .28f, .14f, .3f, brown, .02f); circle(-.16f, -.02f, .2f, green); circle(.16f, -.02f, .2f, green); circle(0f, -.18f, .22f, green); circle(-.1f, -.2f, .04f, red, false); circle(.14f, .04f, .04f, red, false) }
        "key" -> { drawCircle(Color(0xFFE5B12A), .16f * s, p(-.2f, 0f), alpha = a, style = Stroke(s * .08f)); box(.15f, 0f, .5f, .09f, Color(0xFFE5B12A), .02f); box(.3f, .08f, .06f, .12f, Color(0xFFE5B12A), .01f); box(.18f, .07f, .05f, .09f, Color(0xFFE5B12A), .01f) }
        "sun" -> { for (k in 0 until 10) { val an = k * 2 * PI.toFloat() / 10; line(cos(an) * .3f, sin(an) * .3f, cos(an) * .44f, sin(an) * .44f, Color(0xFFF5A623), .05f) }; circle(0f, 0f, .26f, yellow); eyes(-.04f, .09f, .03f); smile(0f, .02f, .2f) }
        "bun" -> { oval(0f, .1f, .8f, .5f, Color(0xFFE3A85C)); oval(0f, .02f, .7f, .34f, Color(0xFFF0C27A), false); for ((x, y) in listOf(-.2f to -.02f, 0f to -.06f, .18f to 0f, -.06f to .06f, .1f to .08f)) oval(x, y, .05f, .03f, white, false) }
        "star" -> { val pts = (0..9).map { k -> val an = -PI.toFloat() / 2 + k * PI.toFloat() / 5; val rr = if (k % 2 == 0) .44f else .19f; cos(an) * rr to sin(an) * rr + .03f }.toTypedArray(); shape(yellow, true, *pts); eyes(.02f, .07f, .025f); smile(0f, .06f, .12f) }
        "car" -> { shape(red, true, -.42f to .14f, -.42f to -.02f, -.22f to -.04f, -.12f to -.2f, .14f to -.2f, .26f to -.04f, .42f to -.02f, .42f to .14f); shape(Color(0xFFBFE6FF), true, -.08f to -.06f, -.02f to -.16f, .1f to -.16f, .18f to -.06f); circle(-.24f, .16f, .1f, Color(0xFF3B3A4A)); circle(.24f, .16f, .1f, Color(0xFF3B3A4A)); circle(-.24f, .16f, .04f, grey, false); circle(.24f, .16f, .04f, grey, false) }
        "jar" -> { box(0f, .06f, .5f, .58f, Color(0xFFD9F1FF), .1f); box(0f, .14f, .44f, .38f, red, .08f, false); box(0f, -.27f, .54f, .12f, Color(0xFFE5B12A), .03f); box(0f, .1f, .3f, .16f, white, .03f) }
        "moon" -> { circle(0f, 0f, .34f, yellow); drawCircle(Color(0xFFFFFCF5), .3f * s, p(.17f, -.12f), alpha = a); circle(-.18f, .1f, .03f, Color(0xFFE5B12A), false); circle(-.1f, .22f, .02f, Color(0xFFE5B12A), false) }
        "spoon" -> { rotate(-35f, c) { oval(0f, -.2f, .26f, .34f, Color(0xFFD5DAE3)); box(0f, .17f, .07f, .44f, Color(0xFFD5DAE3), .03f); oval(-.04f, -.24f, .07f, .14f, white, false) } }
        "fish" -> { shape(Color(0xFF3F8FD8), true, .2f to 0f, .44f to -.2f, .44f to .2f); oval(-.06f, 0f, .58f, .38f, Color(0xFF5FB0F2)); eyes(-.04f, 0f, .035f, -.2f); line(.02f, -.12f, .02f, .12f, Color(0xFF3F8FD8), .02f) }
        "dish" -> { oval(0f, .08f, .86f, .36f, white); oval(0f, .06f, .6f, .22f, Color(0xFFE9F2FF)); drawOval(blue, p(-.36f, -.06f), Size(.72f * s, .28f * s), alpha = a, style = Stroke(s * .02f)) }
        "cake" -> { box(0f, .16f, .66f, .28f, Color(0xFFF7C8D6), .04f); box(0f, -.05f, .5f, .22f, Color(0xFFFFF0F4), .04f); for (x in listOf(-.2f, 0f, .2f)) circle(x, .02f, .03f, red, false); box(0f, -.25f, .05f, .16f, blue, .01f); oval(0f, -.36f, .06f, .1f, Color(0xFFFFB020), false) }
        "snake" -> { val path = Path().apply { moveTo(p(-.4f, .2f).x, p(-.4f, .2f).y); cubicTo(p(-.2f, -.2f).x, p(-.2f, -.2f).y, p(0f, .4f).x, p(0f, .4f).y, p(.2f, 0f).x, p(.2f, 0f).y) }
            drawPath(path, RhymeInk, alpha = a, style = Stroke(s * .17f, cap = StrokeCap.Round)); drawPath(path, green, alpha = a, style = Stroke(s * .13f, cap = StrokeCap.Round)); circle(.26f, -.06f, .13f, green); eyes(-.1f, .05f, .025f, .27f); line(.38f, -.02f, .46f, .02f, red, .02f) }
        "rake" -> { line(-.3f, .4f, .2f, -.2f, brown, .06f); rotate(40f, p(.24f, -.24f)) { box(0f, -.32f, .44f, .07f, grey, .02f); for (k in 0..4) line(-.18f + k * .09f, -.29f, -.18f + k * .09f, -.16f, grey, .03f) } }
        "bear" -> { circle(-.24f, -.22f, .1f, brown); circle(.24f, -.22f, .1f, brown); circle(0f, 0f, .32f, brown); oval(0f, .12f, .26f, .2f, Color(0xFFE6C29A)); eyes(-.06f, .11f); oval(0f, .07f, .09f, .06f, RhymeInk, false); smile(0f, .1f, .1f) }
        "pear" -> { circle(0f, .14f, .26f, Color(0xFFC8DC4E)); circle(0f, -.08f, .17f, Color(0xFFC8DC4E)); drawCircle(Color(0xFFC8DC4E), .24f * s, p(0f, .14f), alpha = a); line(0f, -.24f, .04f, -.36f, brown, .035f); oval(.12f, -.3f, .16f, .08f, green) }
        "chair" -> { box(-.12f, -.12f, .08f, .62f, brown, .02f); box(-.02f, -.2f, .24f, .06f, brown, .01f); box(.06f, .1f, .44f, .08f, Color(0xFFC98B52), .02f); box(-.12f, .3f, .06f, .3f, brown, .01f); box(.24f, .3f, .06f, .3f, brown, .01f) }
        "boat" -> { shape(red, true, -.4f to .08f, .4f to .08f, .28f to .26f, -.28f to .26f); line(0f, .08f, 0f, -.4f, brown, .04f); shape(white, true, .02f to -.38f, .02f to .02f, .32f to .02f); drawArc(blue, 0f, 180f, false, p(-.45f, .22f), Size(.3f * s, .12f * s), alpha = a, style = Stroke(s * .03f)) }
        "goat" -> { shape(Color(0xFFC9B79C), true, -.14f to -.2f, -.26f to -.42f, -.06f to -.24f); shape(Color(0xFFC9B79C), true, .14f to -.2f, .26f to -.42f, .06f to -.24f); oval(-.28f, -.06f, .22f, .1f, white); oval(.28f, -.06f, .22f, .1f, white); oval(0f, 0f, .38f, .5f, white); shape(white, true, -.06f to .2f, .06f to .2f, 0f to .4f); eyes(-.06f, .09f); oval(0f, .16f, .1f, .05f, pink, false) }
        "coat" -> { shape(blue, true, -.18f to -.36f, -.38f to -.22f, -.42f to .36f, .42f to .36f, .38f to -.22f, .18f to -.36f, 0f to -.2f); line(0f, -.2f, 0f, .36f, RhymeInk, .02f); for (y in listOf(-.08f, .06f, .2f)) circle(.06f, y, .03f, yellow, false); shape(Color(0xFF2F78C0), true, -.18f to -.36f, 0f to -.2f, -.1f to -.08f) }
        "mouse" -> { line(.28f, .16f, .46f, .02f, pink, .03f); oval(.02f, .1f, .6f, .38f, grey); circle(-.12f, -.14f, .14f, grey); circle(-.12f, -.14f, .08f, pink, false); oval(-.24f, .08f, .06f, .05f, pink, false); eyes(.02f, .0f, .03f, -.12f) }
        "house" -> { box(0f, .14f, .6f, .44f, Color(0xFFFFE2A8), .02f); shape(red, true, -.4f to -.06f, 0f to -.4f, .4f to -.06f); box(0f, .25f, .14f, .22f, brown, .02f); box(-.18f, .06f, .12f, .12f, Color(0xFFBFE6FF), .01f); box(.18f, .06f, .12f, .12f, Color(0xFFBFE6FF), .01f) }
        "king" -> { circle(0f, .1f, .27f, Color(0xFFF5CFA3)); shape(Color(0xFFE5B12A), true, -.24f to -.1f, -.26f to -.38f, -.12f to -.24f, 0f to -.4f, .12f to -.24f, .26f to -.38f, .24f to -.1f); circle(0f, -.26f, .03f, red, false); eyes(.06f, .1f, .03f); shape(Color(0xFFB0703A), true, -.2f to .2f, .2f to .2f, 0f to .4f); smile(0f, .12f, .12f) }
        "ring" -> { drawCircle(Color(0xFFE5B12A), .25f * s, p(0f, .1f), alpha = a, style = Stroke(s * .08f)); shape(Color(0xFF9FE3FF), true, -.12f to -.2f, -.06f to -.3f, .06f to -.3f, .12f to -.2f, 0f to -.08f) }
        "swing" -> { line(-.4f, -.4f, .4f, -.4f, brown, .06f); line(-.18f, -.4f, -.14f, .2f, RhymeInk, .02f); line(.18f, -.4f, .22f, .2f, RhymeInk, .02f); box(.04f, .22f, .5f, .08f, red, .02f) }
        "sock" -> { shape(Color(0xFFFF8A65), true, -.16f to -.4f, .14f to -.4f, .14f to .1f, .02f to .32f, -.32f to .32f, -.34f to .16f, -.16f to .08f); box(-.01f, -.36f, .3f, .08f, white, .0f, false); box(-.01f, -.18f, .3f, .06f, white, .0f, false) }
        "clock" -> { circle(0f, .04f, .36f, Color(0xFFFFF7E6)); drawCircle(red, .36f * s, p(0f, .04f), alpha = a, style = Stroke(s * .06f)); line(0f, .04f, 0f, -.18f, RhymeInk, .035f); line(0f, .04f, .14f, .1f, RhymeInk, .035f); for (k in 0 until 12) { val an = k * PI.toFloat() / 6; circle(cos(an) * .27f, .04f + sin(an) * .27f, .015f, RhymeInk, false) } }
        "rock" -> { shape(grey, true, -.38f to .22f, -.3f to -.06f, -.1f to -.22f, .14f to -.18f, .34f to -.02f, .4f to .22f); line(-.1f, -.06f, .06f, .04f, Color(0xFF7D838E), .02f); line(.14f, .1f, .26f, .04f, Color(0xFF7D838E), .02f) }
        "bell" -> { shape(Color(0xFFF2C24B), true, -.32f to .22f, -.22f to .1f, -.2f to -.16f, 0f to -.32f, .2f to -.16f, .22f to .1f, .32f to .22f); circle(0f, .28f, .07f, Color(0xFFE5A21A)); circle(0f, -.34f, .04f, Color(0xFFE5A21A)) }
        "shell" -> { val pts = (0..10).map { k -> val an = PI.toFloat() + k * PI.toFloat() / 10; cos(an) * .4f to sin(an) * .36f + .16f }.toTypedArray(); shape(Color(0xFFFFB3A7), true, *(pts + (0f to .3f))); for (k in 1..9 step 2) { val an = PI.toFloat() + k * PI.toFloat() / 10; line(0f, .3f, cos(an) * .36f, sin(an) * .32f + .16f, Color(0xFFE07B6E), .018f) } }
        "box" -> { box(0f, .1f, .62f, .42f, Color(0xFFD9A066), .02f); shape(Color(0xFFE9B57A), true, -.31f to -.11f, -.42f to -.28f, -.02f to -.28f, 0f to -.11f); shape(Color(0xFFE9B57A), true, .31f to -.11f, .42f to -.28f, .02f to -.28f, 0f to -.11f); box(0f, .1f, .14f, .42f, Color(0xFFC88A4E), .0f, false) }
        "fox" -> { shape(orange, true, -.34f to -.36f, -.12f to -.16f, -.3f to -.02f); shape(orange, true, .34f to -.36f, .12f to -.16f, .3f to -.02f); shape(orange, true, -.38f to -.12f, .38f to -.12f, 0f to .36f); shape(white, false, -.32f to -.02f, 0f to .1f, 0f to .34f, -.12f to .14f); shape(white, false, .32f to -.02f, 0f to .1f, 0f to .34f, .12f to .14f); eyes(-.04f, .12f); circle(0f, .3f, .04f, RhymeInk, false) }
        "snail" -> { oval(.02f, .22f, .76f, .16f, Color(0xFFB8E07C)); line(-.28f, .16f, -.36f, -.06f, RhymeInk, .02f); line(-.22f, .16f, -.24f, -.06f, RhymeInk, .02f); circle(.08f, -.02f, .26f, Color(0xFFD89A5A)); val sp = Path().apply { for (k in 0..30) { val an = k * .55f; val rr = .02f + .2f * k / 30f; val q = p(.08f + cos(an) * rr, -.02f + sin(an) * rr); if (k == 0) moveTo(q.x, q.y) else lineTo(q.x, q.y) } }; drawPath(sp, RhymeInk, alpha = a, style = Stroke(s * .02f)) }
        "whale" -> { shape(Color(0xFF3F7FC8), true, .28f to .06f, .46f to -.16f, .44f to .22f); oval(-.06f, .08f, .72f, .44f, Color(0xFF5A9BE0)); oval(-.08f, .2f, .5f, .16f, Color(0xFFBFE0FF), false); eyes(.0f, 0f, .03f, -.24f); for (d in listOf(-1f, 0f, 1f)) line(-.12f, -.16f, -.12f + d * .1f, -.36f, Color(0xFF7FC4FF), .03f) }
        "pail" -> { shape(Color(0xFF4FC3C9), true, -.3f to -.16f, .3f to -.16f, .22f to .34f, -.22f to .34f); drawArc(RhymeInk, 180f, 180f, false, p(-.3f, -.42f), Size(.6f * s, .52f * s), alpha = a, style = Stroke(s * .025f)); oval(0f, -.16f, .6f, .12f, Color(0xFFF2D28A)) }
        "mug" -> { drawArc(RhymeInk, -90f, 180f, false, p(.12f, -.12f), Size(.26f * s, .3f * s), alpha = a, style = Stroke(s * .06f)); box(-.06f, .08f, .46f, .54f, red, .06f); box(-.06f, .08f, .16f, .16f, white, .08f, false); for (x in listOf(-.14f, .02f)) line(x, -.3f, x + .04f, -.42f, grey, .025f) }
        "bug" -> { circle(.24f, 0f, .14f, RhymeInk, false); oval(-.04f, 0f, .56f, .5f, red); line(-.04f, -.25f, -.04f, .25f, RhymeInk, .025f); for ((x, y) in listOf(-.18f to -.1f, -.16f to .12f, .08f to -.1f, .1f to .12f)) circle(x, y, .05f, RhymeInk, false); line(.3f, -.1f, .38f, -.24f, RhymeInk, .02f) }
        "rug" -> { box(0f, .05f, .74f, .46f, Color(0xFF8E6BE0), .04f); box(0f, .05f, .54f, .28f, Color(0xFFF7C84A), .03f); box(0f, .05f, .3f, .1f, Color(0xFFE8546B), .02f); for (k in 0..6) { line(-.37f, -.14f + k * .06f, -.44f, -.14f + k * .06f, RhymeInk, .015f); line(.37f, -.14f + k * .06f, .44f, -.14f + k * .06f, RhymeInk, .015f) } }
        "rain" -> { for ((x, y) in listOf(-.2f to .2f, 0f to .3f, .2f to .2f, -.1f to .38f, .1f to .4f)) shape(blue, false, x to y - .08f, x + .04f to y, x - .04f to y); circle(-.16f, -.1f, .16f, Color(0xFFE3EAF5)); circle(.1f, -.16f, .2f, Color(0xFFE3EAF5)); oval(0f, .0f, .66f, .2f, Color(0xFFE3EAF5)) }
        "train" -> { box(.06f, .02f, .5f, .3f, red, .03f); box(-.24f, -.08f, .2f, .5f, blue, .03f); box(-.24f, -.2f, .12f, .1f, Color(0xFFBFE6FF), .01f); box(.2f, -.2f, .08f, .16f, Color(0xFF3B3A4A), .01f); for (x in listOf(-.24f, .0f, .22f)) circle(x, .22f, .09f, Color(0xFF3B3A4A)); oval(.26f, -.34f, .12f, .08f, Color(0xFFE3EAF5), false) }
        "chain" -> { for (k in 0..2) { val x = -.28f + k * .28f; drawOval(RhymeInk, p(x - .16f, -.1f), Size(.32f * s, .2f * s), alpha = a, style = Stroke(s * .08f)); drawOval(grey, p(x - .16f, -.1f), Size(.32f * s, .2f * s), alpha = a, style = Stroke(s * .05f)) } }
        "bone" -> { rotate(-25f, c) { box(0f, 0f, .5f, .14f, white, .03f); for ((x, y) in listOf(-.27f to -.07f, -.27f to .07f, .27f to -.07f, .27f to .07f)) circle(x, y, .09f, white); box(0f, 0f, .48f, .12f, white, .03f, false) } }
        "cone" -> { shape(Color(0xFFE8B36A), true, -.2f to -.04f, .2f to -.04f, 0f to .42f); line(-.1f, .02f, .06f, .3f, Color(0xFFB8803A), .015f); line(.1f, .02f, -.06f, .3f, Color(0xFFB8803A), .015f); circle(0f, -.14f, .2f, pink); circle(.02f, -.32f, .05f, red) }
        "phone" -> { box(0f, 0f, .4f, .74f, Color(0xFF3B3A4A), .07f); box(0f, -.03f, .32f, .54f, Color(0xFFBFE6FF), .03f, false); circle(0f, .3f, .03f, grey, false); for (k in 0..2) box(-.06f + k * .06f, -.18f, .04f, .04f, blue, .01f, false) }
        "hen" -> { oval(-.04f, .1f, .62f, .5f, white); circle(.18f, -.16f, .16f, white); shape(red, true, .1f to -.3f, .14f to -.4f, .2f to -.32f, .26f to -.4f, .28f to -.28f); shape(Color(0xFFF5A623), true, .32f to -.18f, .44f to -.14f, .32f to -.1f); eyes(-.18f, .0f, .025f, .2f); line(-.06f, .34f, -.08f, .44f, Color(0xFFF5A623), .025f); line(.08f, .34f, .1f, .44f, Color(0xFFF5A623), .025f) }
        "pen" -> { rotate(-40f, c) { box(0f, -.06f, .14f, .62f, blue, .04f); shape(Color(0xFFF2D2A2), true, -.07f to .25f, .07f to .25f, 0f to .42f); box(0f, -.32f, .14f, .1f, Color(0xFF2F78C0), .03f); line(.07f, -.3f, .07f, -.06f, grey, .02f) } }
        "ten" -> { for (k in 0 until 10) { val x = -.32f + (k % 5) * .16f; val y = -.12f + (k / 5) * .24f; circle(x, y, .065f, listOf(red, orange, yellow, green, blue)[k % 5]) } }
        "rose" -> { line(0f, .05f, 0f, .44f, green, .04f); oval(.1f, .26f, .16f, .08f, green); circle(0f, -.1f, .22f, red); drawArc(Color(0xFFB02A3A), 200f, 260f, false, p(-.12f, -.22f), Size(.24f * s, .24f * s), alpha = a, style = Stroke(s * .025f)); drawArc(Color(0xFFB02A3A), 20f, 200f, false, p(-.06f, -.16f), Size(.12f * s, .12f * s), alpha = a, style = Stroke(s * .02f)) }
        "hose" -> { drawCircle(RhymeInk, .26f * s, p(-.06f, .04f), alpha = a, style = Stroke(s * .12f)); drawCircle(green, .26f * s, p(-.06f, .04f), alpha = a, style = Stroke(s * .09f)); drawCircle(green, .14f * s, p(-.06f, .04f), alpha = a, style = Stroke(s * .07f)); line(.2f, .04f, .38f, -.2f, green, .07f); box(.4f, -.24f, .1f, .12f, yellow, .02f) }
        "pan" -> { line(.2f, 0f, .46f, -.12f, RhymeInk, .07f); circle(-.08f, .04f, .3f, Color(0xFF3B3A4A)); circle(-.08f, .04f, .23f, Color(0xFF55546A), false); oval(-.08f, .06f, .2f, .14f, white, false); circle(-.06f, .06f, .05f, yellow, false) }
        "fan" -> { box(0f, .34f, .32f, .06f, grey, .02f); line(0f, .32f, 0f, .1f, grey, .05f); circle(0f, -.08f, .3f, Color(0xFFE8F4FF)); for (k in 0 until 3) { val an = k * 2 * PI.toFloat() / 3; oval(cos(an) * .14f, -.08f + sin(an) * .14f, .16f, .16f, Color(0xFF7FC4FF), false) }; circle(0f, -.08f, .05f, blue, false); drawCircle(RhymeInk, .3f * s, p(0f, -.08f), alpha = a, style = Stroke(s * .025f)) }
        "van" -> { box(0f, .0f, .82f, .38f, Color(0xFFF2C24B), .06f); box(.27f, -.06f, .18f, .14f, Color(0xFFBFE6FF), .02f); box(-.12f, .0f, .3f, .14f, white, .02f); circle(-.24f, .2f, .1f, Color(0xFF3B3A4A)); circle(.24f, .2f, .1f, Color(0xFF3B3A4A)); circle(-.24f, .2f, .04f, grey, false); circle(.24f, .2f, .04f, grey, false) }
        else -> with(ink) { word(word.first().uppercase(), c, s * .5f, RhymeInk, FontWeight.Black, a) }
    }
}

// ==================== COVER AND GUIDE ====================

private fun rhymeSample(words: List<String>) = words.mapIndexed { i, w -> RhymeCard(i, w, RhymeTime.groups.indexOfFirst { w in it }) }

private fun DrawScope.rhymeMini(ink: PuzzleInk, cards: List<RhymeCard>, cols: Int, picked: Int = -1, hint: Set<Int> = emptySet(), glow: Float = 0f, time: Float = .7f) {
    val rows = ceil(cards.size / cols.toFloat()).toInt(); val ratio = (cols * .84f) / (rows + .2f)
    val h = min(size.height, size.width / ratio); val w = h * ratio
    translate((size.width - w) / 2, (size.height - h) / 2) {
        val sp = RhymeSpace(Size(w, h), cards.size, cols); drawRhymeBlanket(sp, false); drawRhymePencil(sp, time, false)
        for ((i, c) in cards.withIndex()) if (!c.gone) { val l = if (c.id == picked) 1f else 0f; val at = sp.centre(i) - Offset(0f, sp.ch * .05f * l)
            drawRhymeCard(ink, at, sp.cw, sp.ch, c.word, l, if (c.id in hint) .5f + .5f * glow else 0f, 0f) }
    }
}

internal val RhymeTimeCover: DrawScope.(TextMeasurer) -> Unit = { m -> rhymeMini(PuzzleInk(m), rhymeSample(listOf("cat", "moon", "frog", "spoon", "hat", "dog")), 3, picked = 0) }

internal val RhymeTimeGuide = listOf(
    GuidePage("Find two that rhyme", "CAT and HAT rhyme: they end with the same sound. Tap one card, then its rhyme.", 3.6f) { t, m ->
        rhymeMini(PuzzleInk(m), rhymeSample(listOf("cat", "sun", "bee", "tree", "hat", "bun")), 3, picked = if (t > .8f) 0 else -1, hint = if (t > 1.8f) setOf(0, 4) else emptySet(), glow = .8f)
    },
    GuidePage("Pairs hop away", "A right pair hops together and leaves the blanket. Clear every pair to win.", 3.4f) { t, m ->
        val gone = t > 1.2f; val c = rhymeSample(listOf("cat", "sun", "bee", "tree", "hat", "bun")).map { if (gone && it.word in setOf("cat", "hat")) it.copy(gone = true) else it }
        rhymeMini(PuzzleInk(m), c, 3, picked = if (!gone) 4 else -1)
    },
    GuidePage("Beat the pencil", "The pencil at the top is your clock. It wears down while you look.", 3.6f) { t, m ->
        rhymeMini(PuzzleInk(m), rhymeSample(listOf("star", "car", "fish", "dish", "mouse", "house")), 3, time = 1f - (t / 3.6f) * .8f)
    },
    GuidePage("Hints and Endless", "Hint shows one pair. In Endless new pairs keep coming and each pair adds time.", 3.6f) { t, m ->
        rhymeMini(PuzzleInk(m), rhymeSample(listOf("boat", "rain", "goat", "train", "king", "ring", "sock", "clock")), 4, hint = setOf(0, 2), glow = (sin(t * 5f) + 1f) / 2f)
    }
)
