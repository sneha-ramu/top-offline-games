package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

// ==================== LOOK ====================

/** One colour of sheet: the paper under it by day and by night, and the ink of the printed picture. */
private class WrapTint(val day: Color, val night: Color, val ink: Color)
private val WrapTints = listOf(
    WrapTint(Color(0xFFDCEEF7), Color(0xFF26507E), Color(0xFFFF6F7D)),
    WrapTint(Color(0xFFFBDDE3), Color(0xFF6A3160), Color(0xFF1BA89A)),
    WrapTint(Color(0xFFD6F2E2), Color(0xFF1F5E54), Color(0xFFE2457A)),
    WrapTint(Color(0xFFE8DFF8), Color(0xFF443A86), Color(0xFFF4A21E)),
    WrapTint(Color(0xFFFCEBCB), Color(0xFF7A5424), Color(0xFF8E6CF0)),
    WrapTint(Color(0xFFD4E7FB), Color(0xFF284A8E), Color(0xFFFF8A3D))
)
private fun wrapPaper(tint: Int, dark: Boolean) = WrapTints[tint.coerceIn(0, WrapTints.lastIndex)].let { if (dark) it.night else it.day }

/** A full glossy bubble: soft shadow on the film, a clear dome darker at its rim where light bends, a caustic and a highlight. */
private fun DrawScope.drawWrapDome(c: Offset, r: Float, paper: Color, dark: Boolean, ink: Color? = null) {
    val glass = ink ?: lerp(paper, Color.White, if (dark) .40f else .20f)
    val deep = lerp(ink ?: paper, Color(0xFF0A1428), if (dark) .42f else .48f)
    val sh = c + Offset(r * .18f, r * .24f)
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.Black.copy(alpha = if (dark) .42f else .20f), Color.Transparent), sh, r * 1.12f), r * 1.12f, sh)
    drawCircle(deep.copy(alpha = if (dark) .45f else .22f), r * 1.01f, c, style = Stroke(r * .07f))
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(0f to glass.copy(alpha = if (ink != null) .62f else if (dark) .18f else .12f), .62f to glass.copy(alpha = if (ink != null) .78f else if (dark) .30f else .26f),
        1f to deep.copy(alpha = if (dark) .62f else .46f), center = c - Offset(r * .14f, r * .18f), radius = r * 1.1f), r, c)
    val glow = c - Offset(r * .36f, r * .40f)
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White.copy(alpha = if (dark) .42f else .62f), Color.White.copy(alpha = 0f)), glow, r * .78f), r * .78f, glow)
    drawArc(Color.White.copy(alpha = if (dark) .22f else .34f), 20f, 70f, false, c - Offset(r * .80f, r * .80f), Size(r * 1.6f, r * 1.6f), style = Stroke(r * .07f, cap = StrokeCap.Round))
    drawArc(Color.White.copy(alpha = if (dark) .55f else .80f), 198f, 62f, false, c - Offset(r * .95f, r * .95f), Size(r * 1.9f, r * 1.9f), style = Stroke(r * .05f, cap = StrokeCap.Round))
    rotate(-38f, glow) { drawOval(Color.White.copy(alpha = .92f), glow - Offset(r * .25f, r * .11f), Size(r * .50f, r * .22f)) }
    drawCircle(Color.White.copy(alpha = .9f), r * .07f, c - Offset(r * .20f, r * .52f))
    if (ink != null) drawCircle(Color.White.copy(alpha = .22f), r * .5f, c + Offset(r * .08f, r * .12f))
}

/** A popped bubble: a flat, crumpled skin with creases catching the light and a small tear. */
private fun DrawScope.drawWrapFlat(c: Offset, r: Float, paper: Color, dark: Boolean, variant: Int, ink: Color? = null) {
    val rng = Random(variant * 7919 + 3); val deep = lerp(ink ?: paper, Color(0xFF0B1730), if (dark) .45f else .30f)
    val edge = Path().apply { for (k in 0..18) { val a = k / 18f * 2 * PI.toFloat(); val d = r * (.86f + rng.nextFloat() * .12f); val p = c + Offset(cos(a) * d, sin(a) * d); if (k == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }; close() }
    drawPath(edge, ink?.copy(alpha = .30f) ?: lerp(paper, Color(0xFF0B1730), if (dark) .25f else .10f).copy(alpha = .55f))
    drawPath(edge, deep.copy(alpha = if (dark) .55f else .32f), style = Stroke(r * .05f, join = StrokeJoin.Round))
    val mid = c + Offset((rng.nextFloat() - .5f) * r * .3f, (rng.nextFloat() - .5f) * r * .3f)
    repeat(7 + rng.nextInt(4)) {
        val a = rng.nextFloat() * 2 * PI.toFloat(); val l = r * (.45f + rng.nextFloat() * .4f); val b = a + (rng.nextFloat() - .5f) * .9f
        val p1 = mid + Offset(cos(a) * l * .45f, sin(a) * l * .45f); val p2 = mid + Offset(cos(b) * l, sin(b) * l)
        val crease = Path().apply { moveTo(mid.x, mid.y); lineTo(p1.x, p1.y); lineTo(p2.x, p2.y) }
        drawPath(crease, deep.copy(alpha = if (dark) .60f else .40f), style = Stroke(r * .045f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        translate(-r * .035f, -r * .035f) { drawPath(crease, Color.White.copy(alpha = if (dark) .30f else .65f), style = Stroke(r * .03f, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
    }
    val ta = rng.nextFloat() * 360f
    drawArc(deep.copy(alpha = .5f), ta, 70f, false, mid - Offset(r * .22f, r * .22f), Size(r * .44f, r * .44f), style = Stroke(r * .06f, cap = StrokeCap.Round))
    drawCircle(Color.White.copy(alpha = if (dark) .25f else .5f), r * .08f, c - Offset(r * .45f, r * .4f))
}

/** The film between bubbles: a soft sheen across the sheet and the faint pressed seams. */
private fun DrawScope.drawWrapFilm(tl: Offset, area: Size, unit: Float, paper: Color, dark: Boolean) {
    val rr = CornerRadius(unit * .32f)
    drawRoundRect(Color.Black.copy(alpha = if (dark) .35f else .16f), tl + Offset(unit * .06f, unit * .14f), area, rr)
    drawRoundRect(Brush.verticalGradient(listOf(lerp(paper, Color.White, if (dark) .06f else .35f), paper, lerp(paper, Color.Black, if (dark) .12f else .05f)), tl.y, tl.y + area.height), tl, area, rr)
    // Two wide bands of sheen run across the film, as if a window is reflected in it.
    clipPath(Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(tl.x, tl.y, tl.x + area.width, tl.y + area.height, rr)) }) {
        for ((k, a) in listOf(.18f to .10f, .62f to .06f)) {
            val p = Path().apply { val x = tl.x + area.width * k; moveTo(x, tl.y); lineTo(x + area.width * .22f, tl.y); lineTo(x - area.width * .18f, tl.y + area.height); lineTo(x - area.width * .40f, tl.y + area.height); close() }
            drawPath(p, Color.White.copy(alpha = if (dark) a * .6f else a * 1.6f))
        }
    }
    drawRoundRect(Color.White.copy(alpha = if (dark) .16f else .70f), tl, area, rr, style = Stroke(unit * .035f))
    // Perforated tear lines at the top and bottom of the sheet.
    for (y in listOf(tl.y + unit * .12f, tl.y + area.height - unit * .12f)) { var x = tl.x + unit * .3f; while (x < tl.x + area.width - unit * .3f) { drawLine(lerp(paper, Color(0xFF0B1730), if (dark) .2f else .22f), Offset(x, y), Offset(x + unit * .12f, y), unit * .03f, StrokeCap.Round); x += unit * .24f } }
}

/** Where the sheet and its bubbles go inside the board. */
private class WrapLay(size: Size, cols: Int, rows: Int) {
    val w = cols + .5f; val h = (rows - 1) * .87f + 1f; val m = .34f
    val d = min(size.width / (w + m * 2), size.height / (h + m * 2))
    val tl = Offset((size.width - w * d) / 2, (size.height - h * d) / 2)
    val sheetTl = tl - Offset(m * d, m * d); val sheet = Size((w + 2 * m) * d, (h + 2 * m) * d)
    val r = d * .43f
    fun centre(s: WrapState, i: Int) = BubbleWrap.at(s, i).let { (x, y) -> tl + Offset(x * d, y * d) }
    fun near(s: WrapState, p: Offset): Int? {
        val y = ((p.y - tl.y) / d - .5f) / .87f; val r0 = kotlin.math.round(y).toInt()
        var best: Int? = null; var bd = d * .58f
        for (rr in r0 - 1..r0 + 1) { if (rr !in 0 until s.rows) continue; val x = (p.x - tl.x) / d - .5f - if (rr % 2 == 1) .5f else 0f; val c0 = kotlin.math.round(x).toInt()
            for (cc in c0 - 1..c0 + 1) { if (cc !in 0 until s.cols) continue; val i = rr * s.cols + cc; val dd = (centre(s, i) - p).getDistance(); if (dd < bd) { bd = dd; best = i } } }
        return best
    }
}

private fun wrapRatio(s: WrapState) = (s.cols + .5f + .68f) / ((s.rows - 1) * .87f + 1f + .68f)

// ==================== SCREEN ====================

@Composable
internal fun BubbleWrapGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { BubbleWrapBoard(game, state, store, endless) }
}

@Composable
private fun BubbleWrapBoard(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val best = remember(session) { store.statsFor(game).bestScore }
    val saved = rememberSavedGame<WrapState>(store, game.id, session) { it.isUsable && it.endless == endless && (endless || it.level == level && !BubbleWrap.won(it)) }
    var now by remember(session) { mutableStateOf(saved ?: BubbleWrap.new(level, endless, Random.nextInt(1, 1_000_000))) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }
    val voice = remember(session) { CalmVoice(store, 24_000_000L) }; val rng = remember(session) { Random(7) }; val sprites = remember(session) { MatchSprites() }
    val dark = Look.dark

    // Only what moves on the screen; none of it is saved.
    val pops = remember(session) { HashMap<Int, Long>() }
    var frame by remember(session) { mutableLongStateOf(0L) }; var ticking by remember(session) { mutableStateOf(false) }
    var leaving by remember(session) { mutableStateOf<WrapState?>(null) }; val slide = remember(session) { Animatable(1f) }
    var hint by remember(session) { mutableStateOf<WrapHint?>(null) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    val enter = remember(session) { Animatable(if (saved == null) 0f else 1f) }
    LaunchedEffect(session) { if (enter.value < 1f) enter.animateTo(1f, tween(650, easing = FastOutSlowInEasing)) }
    LaunchedEffect(ticking) { if (!ticking) return@LaunchedEffect; while (true) { val t = withFrameNanos { it }; frame = t; for (en in pops.entries) if (en.value == Long.MIN_VALUE) en.setValue(t); pops.entries.removeAll { t - it.value > 420_000_000L }; if (pops.isEmpty() && hint == null) { ticking = false; break } } }
    fun shout(s: String) { scope.launch { cheer = s; delay(1100); if (cheer == s) cheer = null } }
    LaunchedEffect(hint) { if (hint != null) { delay(9000); hint = null } }

    fun turnSheet(old: WrapState) { leaving = old; voice.play("bwrap_sheet.wav", 0, .8f, force = true); scope.launch { slide.snapTo(0f); slide.animateTo(1f, tween(620, easing = FastOutSlowInEasing)); leaving = null } }
    fun reached() {
        if (finished) return; finished = true; hint = null
        store.playClip("calm_win.wav", 0, .8f); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        shout(if (now.goal == WrapGoal.SHAPE) "Picture popped!" else "Lovely popping!")
        val s = now; scope.launch { delay(950); store.recordVaultWin(game, s.total, "Level $level done!", BubbleWrap.stars(s)) }
    }

    fun popAt(i: Int, inStroke: Int, at: Offset, lay: WrapLay, t: Long): Boolean {
        val before = now; val n = BubbleWrap.pop(before, i, inStroke) ?: return false
        now = n; pops[i] = Long.MIN_VALUE; ticking = true  // the frame clock fills in the start time
        val w = BubbleWrap.wobble(before, i)
        if (voice.play(voice.pick("bwrap_pop", 6, rng), (w * 2.4f).toInt(), .62f + .3f * rng.nextFloat(), t)) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        sparks.burst(at, if (before.shape.getOrNull(i) == '1') WrapTints[before.tint].ink else Color.White, lay.d * .55f, 3, .6f)
        if (hint != null && i in hint!!.cells) hint = BubbleWrap.hint(n).takeIf { BubbleWrap.left(n) > 0 }
        if (n.total % 100 == 0) shout("${grouped(n.total)} pops!") else if (n.total % 25 == 0) sparks.say("${n.total}", at)
        if (n.sheets > before.sheets) { turnSheet(before); if (endless) { store.updateVaultBestScore(game, n.total); store.playClip("calm_goal.wav", 0, .55f); shout("Sheet ${n.sheets} done") } }
        else if (before.goal == WrapGoal.ROWS && n.progress > before.progress && !BubbleWrap.won(n)) store.playClip("calm_goal.wav", 2, .35f)
        if (endless && n.total > best && n.total % 20 == 0) store.updateVaultBestScore(game, n.total)
        if (BubbleWrap.won(n)) reached()
        return true
    }

    val current by rememberUpdatedState(now); val locked by rememberUpdatedState(finished)
    key(now.cols, now.rows) {
        GameTable(
            ratio = { wrapRatio(now) },
            top = { m, _ ->
                if (endless) GoalCard(m, "Endless  ·  Sheet ${now.sheets + 1}", "${grouped(now.total)} popped", null, grouped(max(best, now.total)), "best") {
                    CalmPacePills(now.pace) { p -> store.playTap(); now = BubbleWrap.new(1, true, Random.nextInt(1, 1_000_000), p).copy(total = now.total, sheets = now.sheets); hint = null }
                }
                else GoalCard(m, "Level $level  ·  ${BubbleWrap.goalText(now)}", when (now.goal) {
                    WrapGoal.CLEAR -> "${BubbleWrap.left(now)} left" + if (now.target > 1) "  ·  sheet ${now.progress + 1} of ${now.target}" else ""
                    WrapGoal.SWEEP -> "Best swipe ${now.progress} of ${now.target}"
                    else -> "${now.progress} of ${now.target}"
                }, when (now.goal) { WrapGoal.CLEAR -> (now.progress + 1f - BubbleWrap.left(now) / now.size.toFloat()) / now.target; else -> now.progress / now.target.toFloat() }, grouped(now.total), "popped")
            },
            tools = { m, wide ->
                ToolGrid(m, wide,
                    { ToolTile(it, Icons.Rounded.Lightbulb, "Hint", ready = !finished) { store.playTap(); val h = BubbleWrap.hint(now); hint = h; if (!endless) now = now.copy(hints = now.hints + 1); ticking = true } },
                    { ToolTile(it, Icons.Rounded.Layers, "New sheet", ready = !finished) { val old = now; now = BubbleWrap.fresh(now); hint = null; turnSheet(old) } },
                    { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !finished) })
            }
        ) { _ ->
            Box(Modifier.fillMaxSize()) {
                Canvas(
                    Modifier.fillMaxSize().semantics { contentDescription = "A sheet of bubble wrap, ${BubbleWrap.left(now)} of ${now.size} bubbles still full. Touch or swipe to pop them." }
                        .pointerInput(session) {
                            awaitPointerEventScope {
                                val last = HashMap<PointerId, Offset>(); val strokes = HashMap<PointerId, Int>()
                                while (true) {
                                    val e = awaitPointerEvent(); val t = calmNanos()
                                    for (ch in e.changes) {
                                        if (!ch.pressed) { last.remove(ch.id); strokes.remove(ch.id); continue }
                                        if (locked) continue
                                        val s = current; val lay = WrapLay(Size(size.width.toFloat(), size.height.toFloat()), s.cols, s.rows)
                                        val from = if (ch.changedToDown()) ch.position else last[ch.id] ?: ch.position
                                        if (ch.changedToDown()) { strokes[ch.id] = 0; lay.near(s, ch.position)?.let { i -> if (BubbleWrap.isPopped(s, i)) voice.play(voice.pick("bwrap_crinkle", 2, rng), rng.nextInt(-2, 3), .7f, t) } }
                                        // Walk the finger's path in small steps, so a fast swipe pops every bubble it crosses.
                                        val way = ch.position - from; val steps = max(1, (way.getDistance() / (lay.d * .3f)).toInt())
                                        for (k in 1..steps) { val p = if (steps == 1 && ch.changedToDown()) ch.position else from + way * (k / steps.toFloat()); val i = lay.near(current, p) ?: continue
                                            if (!BubbleWrap.isPopped(current, i)) { val n = (strokes[ch.id] ?: 0) + 1; if (popAt(i, n, lay.centre(current, i), lay, t)) strokes[ch.id] = n } }
                                        last[ch.id] = ch.position; ch.consume()
                                    }
                                }
                            }
                        }
                ) {
                    frame; val t = frame; val s = now
                    val k = slide.value; val e = enter.value
                    leaving?.let { old -> if (k < 1f) { val l = WrapLay(size, old.cols, old.rows); translate(-size.width * 1.1f * calmEase(k, 0f, 1f), -l.d * .4f * calmBump(k)) { rotate(-6f * k, center) { drawWrapSheet(old, l, dark, sprites, emptyMap(), 0L, null, 1f) } } } }
                    val lay = WrapLay(size, s.cols, s.rows)
                    val inX = if (leaving != null) size.width * 1.1f * (1f - calmEase(k, .15f, 1f)) else 0f
                    translate(inX, (1f - e) * lay.d * 1.5f) { drawWrapSheet(s, lay, dark, sprites, pops, t, hint, e) }
                }
                SparkLayer(sparks, Modifier.fillMaxSize())
                Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
                val low = hint?.let { h -> h.cells.isNotEmpty() && h.cells.map { it / now.cols }.average() < now.rows / 2.0 } ?: false
                CalmHintCard(hint?.text, low) { hint = null }
            }
        }
    }
}

/** The whole sheet: film, then each bubble from a kept picture, popping ones drawn live. */
private fun DrawScope.drawWrapSheet(s: WrapState, lay: WrapLay, dark: Boolean, sprites: MatchSprites, pops: Map<Int, Long>, t: Long, hint: WrapHint?, enter: Float) {
    val paper = wrapPaper(s.tint, dark); val ink = WrapTints[s.tint].ink; val d = lay.d; val r = lay.r
    drawWrapFilm(lay.sheetTl, lay.sheet, d, paper, dark)
    val px = (r * 2.6f).toInt().coerceAtLeast(4)
    val full = sprites.get("wrapfull${s.tint}$dark", px) { drawWrapDome(Offset(px / 2f, px / 2f), px / 2.6f, paper, dark) }
    val fullInk = if (s.shape.isNotEmpty()) sprites.get("wrapink${s.tint}$dark", px) { drawWrapDome(Offset(px / 2f, px / 2f), px / 2.6f, paper, dark, ink) } else null
    val pulse = if (hint != null) .5f + .5f * sin(t / 1e9f * 6f) else 0f
    for (i in 0 until s.size) {
        val c = lay.centre(s, i); val inked = s.shape.getOrNull(i) == '1'; val w = BubbleWrap.wobble(s, i)
        val drop = if (enter < 1f) (1f - calmEase(enter, (i / s.cols) * .04f, (i / s.cols) * .04f + .45f)) else 0f
        if (drop >= 1f) continue
        val size = px * (1f + w * .04f) * (1f - drop * .4f)
        val popT = pops[i]?.let { if (it == Long.MIN_VALUE) 0f else ((t - it) / 2.6e8f).coerceIn(0f, 1f) } ?: 1f
        if (s.popped[i] == '1') {
            if (popT < 1f) {
                // The dome swells a touch, then gives way; a ring of air puffs out.
                val swell = if (popT < .25f) 1f + popT * .5f else 1.12f * (1f - calmEase(popT, .25f, .7f))
                val flat = sprites.get("wrapflat${s.tint}$dark${i % 5}${if (inked) "i" else ""}", px) { drawWrapFlat(Offset(px / 2f, px / 2f), px / 2.6f, paper, dark, i % 5, if (inked) ink else null) }
                putSprite(flat, c, size, size, calmEase(popT, .2f, .6f))
                if (swell > .02f) putSprite(if (inked) fullInk!! else full, c, size * swell, size * swell, 1f - calmEase(popT, .35f, .7f))
                drawCircle(Color.White, r * (1f + popT * .7f), c, alpha = (1f - popT) * .55f, style = Stroke(r * .12f * (1f - popT)))
            } else putSprite(sprites.get("wrapflat${s.tint}$dark${i % 5}${if (inked) "i" else ""}", px) { drawWrapFlat(Offset(px / 2f, px / 2f), px / 2.6f, paper, dark, i % 5, if (inked) ink else null) }, c, size, size)
        } else {
            putSprite(if (inked) fullInk!! else full, c, size, size, 1f - drop)
            if (hint != null && i in hint.cells) drawCircle(Look.Honey, r * (1.08f + .08f * pulse), c, alpha = .55f + .35f * pulse, style = Stroke(r * .14f))
        }
    }
}

// ==================== COVER AND GUIDE ====================

internal val BubbleWrapCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    val u = min(size.width * .86f, size.height * .86f); val c = center
    rotate(-8f, c) {
        val tl = c - Offset(u * .62f, u * .42f); val area = Size(u * 1.24f, u * .84f); val d = u * .2f
        drawWrapFilm(tl, area, d, WrapTints[0].day, false)
        for (row in 0..3) for (col in 0..5) {
            val p = tl + Offset(d * (.85f + col + if (row % 2 == 1) .5f else 0f), d * (.75f + row * .87f)); if (p.x > tl.x + area.width - d * .4f) continue
            val flat = (row * 6 + col) in setOf(7, 8, 14, 15, 16, 21)
            if (flat) drawWrapFlat(p, d * .43f, WrapTints[0].day, false, row + col) else drawWrapDome(p, d * .43f, WrapTints[0].day, false, if ((row == 1 && col == 4) || (row == 2 && col == 4)) WrapTints[0].ink else null)
        }
    }
    drawFinger(c + Offset(u * .02f, u * .08f), u * .30f, 1f, true)
}

private fun DrawScope.wrapGuideSheet(cols: Int, rows: Int, popped: (Int) -> Float, inked: (Int) -> Boolean = { false }, tint: Int = 0): WrapLay {
    val s = WrapState(1, false, 1, cols, rows, "0".repeat(cols * rows), tint = tint)
    val lay = WrapLay(Size(size.width, size.height * .92f), cols, rows); val paper = wrapPaper(tint, Look.dark)
    drawWrapFilm(lay.sheetTl, lay.sheet, lay.d, paper, Look.dark)
    for (i in 0 until s.size) { val c = lay.centre(s, i); val p = popped(i); val ink = if (inked(i)) WrapTints[tint].ink else null
        if (p >= 1f) drawWrapFlat(c, lay.r, paper, Look.dark, i % 5, ink) else { if (p > 0f) drawWrapFlat(c, lay.r, paper, Look.dark, i % 5, ink); drawWrapDome(c, lay.r * (1f + p * .2f), paper, Look.dark, ink) } }
    return lay
}

internal val BubbleWrapGuide = listOf(
    GuidePage("Touch to pop", "Every bubble pops under your finger with its own little sound. Flat ones stay crinkled.", 3f) { t, _ ->
        val order = listOf(9, 10, 16); val lay = wrapGuideSheet(6, 4, { i -> val k = order.indexOf(i); if (k < 0) 0f else calmEase(t, .5f + k * .7f, .62f + k * .7f) })
        val k = (((t - .3f) / .7f).toInt()).coerceIn(0, 2); val s = WrapState(1, false, 1, 6, 4, "0".repeat(24)); val p = lay.centre(s, order[k])
        drawFinger(p + Offset(lay.d * .1f, lay.d * .2f), lay.d * 1.3f, 1f, ((t - .3f) % .7f) < .3f)
    },
    GuidePage("Swipe to pop a row", "Keep your finger down and sweep across. Every bubble you cross pops.", 3f) { t, _ ->
        val k = calmEase(t, .4f, 1.8f); val s = WrapState(1, false, 1, 6, 4, "0".repeat(24))
        val lay = wrapGuideSheet(6, 4, { i -> if (i / 6 == 1 && (i % 6 + 1) / 6.5f <= k + .02f) 1f else 0f })
        val p = lay.centre(s, 6) + (lay.centre(s, 11) - lay.centre(s, 6)) * k
        drawFinger(p + Offset(lay.d * .1f, lay.d * .2f), lay.d * 1.3f, 1f - calmEase(t, 2.2f, 2.6f), true)
    },
    GuidePage("Small calm goals", "Each level asks for something gentle: a number of pops, whole rows, or the tinted picture.", 3.2f) { t, _ ->
        val heart = BubbleWrap.shapeMask(6, 6, 0); val n = (t / 3.2f * heart.count { it == '1' } * 1.3f).toInt(); val idx = heart.indices.filter { heart[it] == '1' }
        wrapGuideSheet(6, 6, { i -> if (idx.indexOf(i) in 0 until n) 1f else 0f }, { heart[it] == '1' }, 0)
    },
    GuidePage("Endless sheets", "Pop as long as you like. Each full sheet slides away and a new one in a new colour comes in.", 3f) { t, _ ->
        val k = calmEase(t, 1.2f, 2.2f)
        translate(-size.width * 1.1f * k, 0f) { wrapGuideSheet(5, 4, { 1f }, tint = 2) }
        translate(size.width * 1.1f * (1f - k), 0f) { wrapGuideSheet(5, 4, { 0f }, tint = 3) }
    }
)
