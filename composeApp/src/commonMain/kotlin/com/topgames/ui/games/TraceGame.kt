package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Replay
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
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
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
import kotlin.math.atan2
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

// ==================== DRAWING ====================

/** Colour of stroke [k]: each line of a letter gets its own chalk. */
private fun traceChalk(k: Int) = TotRainbow[(k * 2 + 1) % TotRainbow.size]

private fun traceStrokePath(sm: FloatArray, upTo: Int, o: Offset, u: Float) = Path().apply {
    val n = (upTo + 1).coerceAtMost(sm.size / 2); if (n < 1) return@apply
    moveTo(o.x + sm[0] * u, o.y + sm[1] * u); for (k in 1 until n) lineTo(o.x + sm[k * 2] * u, o.y + sm[k * 2 + 1] * u)
}

/** A thick line of soft chalk: colour, a brighter middle and a few dusty gaps. */
private fun DrawScope.traceChalkLine(path: Path, colour: Color, w: Float, glow: Float = 0f) {
    if (glow > 0f) drawPath(path, colour.copy(alpha = .35f * glow), style = Stroke(w * 2.0f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(path, lerp(colour, Color.Black, .18f), style = Stroke(w * 1.08f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(path, colour, style = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(path, lerp(colour, Color.White, .45f).copy(alpha = .8f), style = Stroke(w * .38f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(path, Color.White.copy(alpha = .22f), style = Stroke(w * .9f, cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(w * .12f, w * .5f))))
}

/** The slate in its wooden frame, with smudges of old chalk. */
private fun DrawScope.drawTraceSlate(tl: Offset, area: Size, dark: Boolean) {
    val r = min(area.width, area.height) * .05f; val rim = min(area.width, area.height) * .045f
    drawTotWood(tl, area, r, dark, Color(0xFFD9A066))
    val inTl = tl + Offset(rim, rim); val inSz = Size(area.width - rim * 2, area.height - rim * 2)
    drawRoundRect(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF3F7A64), Color(0xFF2C5A4A), Color(0xFF1F4437)), inTl + Offset(inSz.width * .4f, inSz.height * .35f), inSz.maxDimension * .8f), inTl, inSz, CornerRadius(r * .6f))
    for (k in 0 until 6) { val x = inTl.x + inSz.width * scatter(k, 3); val y = inTl.y + inSz.height * scatter(k, 7)
        drawOval(Color.White.copy(alpha = .035f), Offset(x - inSz.width * .14f, y - inSz.height * .04f), Size(inSz.width * .28f, inSz.height * .08f)) }
    drawRoundRect(Color.Black.copy(alpha = .25f), inTl, inSz, CornerRadius(r * .6f), style = Stroke(rim * .25f))
    // A chalk ledge at the bottom with two sticks of chalk.
    val ly = tl.y + area.height - rim * .9f
    for ((k, x) in listOf(.18f, .26f).withIndex()) { val c = tl.x + area.width * x
        drawRoundRect(if (k == 0) Color(0xFFFFF6E8) else Color(0xFFFF9EC4), Offset(c, ly - rim * .32f), Size(area.width * .06f, rim * .3f), CornerRadius(rim * .15f)) }
}

/** The whole letter: the soft groove, the dots still to trace, the lines already drawn, the green start dot and arrows. */
private fun DrawScope.drawTraceLetter(s: TraceState, o: Offset, side: Float, t: Float, ink: TextMeasurer?, cheer: Float = 0f) {
    val g = TraceBook.Glyphs[s.glyph]; val u = side / 100f; val w = 11f * u
    for (sm in g.samples) drawPath(traceStrokePath(sm, sm.size, o, u), Color.White.copy(alpha = .09f), style = Stroke(w * 2.1f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    for ((k, sm) in g.samples.withIndex()) {
        if (k < s.stroke) continue
        val from = if (k == s.stroke) s.along else 0; var i = from + 3
        while (i < sm.size / 2) { drawCircle(Color.White.copy(alpha = if (k == s.stroke) .9f else .45f), u * 1.5f, o + Offset(sm[i * 2] * u, sm[i * 2 + 1] * u)); i += 3 }
    }
    for ((k, sm) in g.samples.withIndex()) {
        if (k < s.stroke) traceChalkLine(traceStrokePath(sm, sm.size, o, u), traceChalk(k), w, cheer)
        else if (k == s.stroke && s.along > 0) traceChalkLine(traceStrokePath(sm, s.along, o, u), traceChalk(k), w)
    }
    if (TraceBook.finished(s)) return
    val sm = g.samples[s.stroke]; val n = sm.size / 2
    // Arrows run along the next stretch of the path, showing which way to go.
    val pulse = (t * .9f) % 1f
    for (a in 0 until 3) { val k = (s.along + 4 + ((a + pulse) * 5f).toInt()).coerceAtMost(n - 2); val k2 = (k + 1).coerceAtMost(n - 1)
        val p = o + Offset(sm[k * 2] * u, sm[k * 2 + 1] * u); val q = o + Offset(sm[k2 * 2] * u, sm[k2 * 2 + 1] * u)
        val ang = atan2(q.y - p.y, q.x - p.x) * 180f / PI.toFloat(); val alpha = (1f - kotlin.math.abs((a + pulse) / 3f - .5f) * 2f).coerceIn(0f, 1f)
        rotate(ang, p) { drawPath(Path().apply { moveTo(p.x - u * 2.6f, p.y - u * 3.2f); lineTo(p.x + u * 1.6f, p.y); lineTo(p.x - u * 2.6f, p.y + u * 3.2f) }, Look.Honey.copy(alpha = alpha), style = Stroke(u * 1.6f, cap = StrokeCap.Round, join = StrokeJoin.Round)) } }
    // The pen point: a big green dot with the line's number at the start, a smaller one once under way.
    val k = s.along.coerceAtMost(n - 1); val pen = o + Offset(sm[k * 2] * u, sm[k * 2 + 1] * u); val beat = .5f + .5f * sin(t * 5f)
    val r = (if (s.along == 0) 6.8f else 5f) * u
    drawCircle(Color(0xFF7CF08A).copy(alpha = .25f + .2f * beat), r * (1.35f + .2f * beat), pen)
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFB6FFB0), Color(0xFF44C45A), Color(0xFF2A8A3E)), pen - Offset(r * .3f, r * .3f), r * 1.4f), r, pen)
    drawCircle(Color.White.copy(alpha = .9f), r, pen, style = Stroke(u * .8f))
    if (s.along == 0 && ink != null && TraceBook.strokes(s) > 1) boardWords(ink, "${s.stroke + 1}", pen, r * 1.15f / density, Color.White, shadow = true)
    // Little stars for lines finished in this letter, at each line's end.
    for (j in 0 until s.stroke) { val e = g.samples[j]; drawTotStar(o + Offset(e[e.size - 2] * u, e[e.size - 1] * u), 4.2f * u, 1f, t * 30f + j * 40f) }
}

// ==================== SCREEN ====================

private class TraceLay(val size: Size, val wide: Boolean) {
    val slateTl: Offset; val slate: Size; val side: Float; val o: Offset
    init {
        val g = min(size.width, size.height) * .02f
        slateTl = Offset(g, g); slate = Size(size.width - 2 * g, size.height - 2 * g)
        side = min(slate.width, slate.height) * (if (wide) .74f else .7f)
        o = Offset(slateTl.x + (slate.width - side) / 2f, slateTl.y + (slate.height - side) / 2f - side * .02f)
    }
    val u get() = side / 100f
    fun toBox(p: Offset) = Offset((p.x - o.x) / u, (p.y - o.y) / u)
    /** Where the animal friend pops up: below the letter, or beside it on a wide screen. */
    val friend get() = if (wide) Offset(slateTl.x + slate.width - (slate.width - side) / 4f, o.y + side * .72f) else Offset(slateTl.x + slate.width * .82f, slateTl.y + slate.height * .86f)
    val starsAt get() = Offset(slateTl.x + slate.width / 2f, slateTl.y + slate.height * .05f + side * .02f)
}

@Composable
internal fun TraceGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { TraceBoard(game, state, store, endless) }
}

@Composable
private fun TraceBoard(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<TraceState>(store, game.id, session) { it.isUsable && it.endless == endless && (endless || it.level == level && !TraceBook.finished(it)) }
    var now by remember(session) { mutableStateOf(saved?.let { if (TraceBook.finished(it)) TraceBook.next(it, Random.nextInt(1, 1_000_000)) else it } ?: TraceBook.new(level, endless, Random.nextInt(1, 1_000_000))) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }
    val voice = remember(session) { CalmVoice(store, 170_000_000L) }; val rng = remember(session) { Random(11) }
    var frame by remember(session) { mutableLongStateOf(0L) }; val start = remember(session) { calmNanos() }
    var tracing by remember(session) { mutableStateOf(false) }; var finger by remember(session) { mutableStateOf<Offset?>(null) }
    val trail = remember(session) { mutableStateListOf<Offset>() }
    val demo = remember(session) { Animatable(0f) }; var demoOn by remember(session) { mutableStateOf(false) }
    val friend = remember(session) { Animatable(0f) }; val appear = remember(session) { Animatable(if (saved == null) 0f else 1f) }
    var hint by remember(session) { mutableStateOf<String?>(null) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var grown by remember(session) { mutableStateOf(false) }
    val ink = androidx.compose.ui.text.rememberTextMeasurer()
    // The board keeps a gentle beat for the arrows and the green dot.
    LaunchedEffect(session) { while (true) { frame = withFrameNanos { it } } }
    fun showDemo() { scope.launch { demoOn = true; demo.snapTo(0f); demo.animateTo(1f, tween(1700, easing = LinearEasing)); delay(250); demoOn = false } }
    // A new letter grows onto the slate. The finger that shows the way only comes when "Show me" is tapped.
    LaunchedEffect(now.glyph, now.done) { if (now.stroke == 0 && now.along == 0) { appear.snapTo(0f); appear.animateTo(1f, tween(500, easing = FastOutSlowInEasing)) } }
    LaunchedEffect(hint) { if (hint != null) { totFrameDelay(8000); hint = null } }
    fun shout(s: String) { scope.launch { cheer = s; delay(1500); if (cheer == s) cheer = null } }

    fun letterDone(lay: TraceLay) {
        tracing = false; hint = null; val s = now
        store.playClip("tot_yay.wav", 0, .75f); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        sparks.totConfetti(lay.o + Offset(lay.side / 2, lay.side / 2), lay.u * 3f, 3)
        shout(listOf("Well done!", "Brilliant!", "You did it!", "Super tracing!")[s.glyph % 4])
        scope.launch { friend.snapTo(0f); delay(350); store.playClip(totAnimalVoice(s.glyph), 0, .75f); friend.animateTo(1f, tween(650, easing = FastOutSlowInEasing)) }
        if (endless) { store.updateVaultBestScore(game, s.done + 1)
            scope.launch { delay(2900); if (now === s) { friend.animateTo(0f, tween(300)); now = TraceBook.next(s, Random.nextInt(1, 1_000_000)) } } }
        else if (!finished) { finished = true; scope.launch { delay(2600); store.recordVaultWin(game, TraceBook.strokes(s) * 10, "Letter traced!", 3) } }
    }

    fun move(p: Offset, lay: TraceLay) {
        val b = lay.toBox(p); val before = now; val (next, strokeDone) = TraceBook.follow(before, b.x, b.y)
        if (next.along > before.along) voice.play("tot_crayon_${rng.nextInt(1, 4)}.wav", rng.nextInt(-1, 2), .4f)
        now = next
        if (strokeDone) {
            val e = TraceBook.Glyphs[before.glyph].samples[before.stroke]; val at = lay.o + Offset(e[e.size - 2] * lay.u, e[e.size - 1] * lay.u)
            store.playClip("tot_star.wav", before.stroke * 2, .8f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            sparks.burst(at, Look.Honey, lay.u * 4f, 9, 1f); trail.clear()
            if (TraceBook.finished(now)) letterDone(lay)
            // Keep going only when the next line starts right where the finger is.
            else tracing = TraceBook.canStart(now, b.x, b.y)
        }
    }

    val current by rememberUpdatedState(now); val locked by rememberUpdatedState(finished)
    val g = TraceBook.Glyphs[now.glyph]; val isNumber = g.char.isDigit()
    GameTable(
        ratio = { wide -> if (wide) 1.55f else .86f },
        top = { m, _ ->
            val title = if (isNumber) "Number ${g.char}" else "Letter ${g.char}"
            val lines = TraceBook.strokes(now); val got = now.stroke.coerceAtMost(lines)
            if (endless) GoalCard(m, "Endless  ·  $title", if (lines == 1) "One line to trace" else "$got of $lines lines traced", TraceBook.progress(now), "${now.done + if (TraceBook.finished(now)) 1 else 0}", "traced")
            else GoalCard(m, "Level $level  ·  $title", if (lines == 1) "One line to trace" else "$got of $lines lines traced", TraceBook.progress(now), "${g.char}", if (isNumber) "number" else "letter")
        },
        tools = { m, wide ->
            ToolGrid(m, wide,
                { ToolTile(it, Icons.Rounded.Lightbulb, "Show me", ready = !TraceBook.finished(now)) { store.playTap(); hint = TraceBook.hint(now); showDemo(); if (!endless) now = now.copy(hints = now.hints + 1) } },
                { ToolTile(it, Icons.Rounded.Replay, "Again", ready = !TraceBook.finished(now) && (now.stroke > 0 || now.along > 0)) { store.playClip("tot_unflip.wav", 0, .6f); now = now.copy(stroke = 0, along = 0); trail.clear() } },
                { TotLockTile(it) { grown = true } })
        }
    ) { wide ->
        Box(Modifier.fillMaxSize()) {
            Canvas(
                Modifier.fillMaxSize().semantics { contentDescription = "Tracing ${if (isNumber) "the number" else "the letter"} ${g.char}: start at the green dot and follow the arrows along the dots." }
                    .pointerInput(session, wide) {
                        awaitPointerEventScope {
                            while (true) {
                                val e = awaitPointerEvent(); val ch = e.changes.firstOrNull() ?: continue
                                val lay = TraceLay(Size(size.width.toFloat(), size.height.toFloat()), wide)
                                if (ch.changedToDown()) {
                                    if (locked || TraceBook.finished(current)) continue
                                    finger = ch.position; trail.clear(); trail += ch.position; demoOn = false
                                    val b = lay.toBox(ch.position)
                                    if (TraceBook.canStart(current, b.x, b.y)) { tracing = true; store.playClip("tot_pick.wav", 0, .5f); move(ch.position, lay) }
                                    else store.playClip("tot_pat.wav", 0, .5f)
                                    ch.consume()
                                } else if (ch.pressed && finger != null) {
                                    finger = ch.position; trail += ch.position; if (trail.size > 40) trail.removeAt(0)
                                    if (tracing) move(ch.position, lay)
                                    else { val b = lay.toBox(ch.position); if (!TraceBook.finished(current) && TraceBook.canStart(current, b.x, b.y)) { tracing = true; move(ch.position, lay) } }
                                    ch.consume()
                                } else if (!ch.pressed && finger != null) { finger = null; tracing = false; trail.clear(); ch.consume() }
                            }
                        }
                    }
            ) {
                val t = (frame - start).coerceAtLeast(0L) / 1e9f; val lay = TraceLay(size, wide); val s = now
                drawTraceSlate(lay.slateTl, lay.slate, Look.dark)
                val k = appear.value; val side = lay.side * (.7f + .3f * k); val o = lay.o + Offset((lay.side - side) / 2, (lay.side - side) / 2)
                val done = TraceBook.finished(s)
                if (k > 0f) drawTraceLetter(s, o, side, t, ink, if (done) .6f + .4f * sin(t * 6f) else 0f)
                // A stroke of chalk dust follows the finger when it wanders off the path.
                if (!tracing && trail.size > 1) drawPath(Path().apply { moveTo(trail[0].x, trail[0].y); for (p in trail) lineTo(p.x, p.y) }, Color.White.copy(alpha = .3f), style = Stroke(lay.u * 3f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                // Stars in a row at the top, one for each line of the letter.
                val lines = TraceBook.strokes(s); val sr = lay.u * 4.6f
                for (j in 0 until lines) drawTotStar(lay.starsAt + Offset((j - (lines - 1) / 2f) * sr * 2.6f, 0f), sr, if (j < s.stroke) 1f else 0f)
                // The finger that shows the way.
                if (demoOn && !done) { val sm = TraceBook.Glyphs[s.glyph].samples[s.stroke]; val n = sm.size / 2
                    val kk = (s.along + ((n - 1 - s.along) * demo.value).toInt()).coerceIn(0, n - 1); val p = o + Offset(sm[kk * 2] * side / 100f, sm[kk * 2 + 1] * side / 100f)
                    drawFinger(p, side * .09f, (demo.value * 6f).coerceAtMost(1f) * ((1f - demo.value) * 8f).coerceAtMost(1f), true) }
                // The animal friend pops up to cheer.
                if (friend.value > 0f) { val f = friend.value; val sz = lay.side * (if (wide) .34f else .26f)
                    val bounce = 1f + .18f * sin(f * PI.toFloat()) ; val c = lay.friend + Offset(0f, (1f - f) * sz * .6f - kotlin.math.abs(sin(t * 5f)) * sz * .05f)
                    drawTotAnimal(s.glyph % TotAnimalNames.size, c, sz * bounce, 1) }
            }
            SparkLayer(sparks, Modifier.fillMaxSize())
            Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
            CalmHintCard(hint, !wide) { hint = null }
        }
    }
    TotGrownUps(grown, store, game, endless, state.dailyModeActive, now.pace, onPace = { p -> now = now.copy(pace = p); grown = false }, onClose = { grown = false }) {
        if (endless) LookButton("Next letter", Modifier.fillMaxWidth(), quiet = true) { grown = false; now = TraceBook.next(now.copy(done = now.done - 1), Random.nextInt(1, 1_000_000)) }
    }
}

// ==================== COVER AND GUIDE ====================

private fun DrawScope.traceDemo(glyph: Int, stroke: Int, along: Int, t: Float, ink: TextMeasurer?, slate: Boolean = true): Pair<Offset, Float> {
    val side = min(size.width, size.height) * .74f; val o = Offset((size.width - side) / 2f, (size.height - side) / 2f)
    if (slate) drawTraceSlate(o - Offset(side * .16f, side * .14f), Size(side * 1.32f, side * 1.28f), false)
    drawTraceLetter(TraceState(1, glyph = glyph, stroke = stroke, along = along), o, side, t, ink)
    return o to side
}

internal val TraceCover: DrawScope.(TextMeasurer) -> Unit = { ink ->
    val (o, side) = traceDemo(0, 2, 0, .3f, ink)
    drawTotAnimal(15, o + Offset(side * .98f, side * .9f), side * .3f, 1)
}

internal val TraceGuide = arcadeGuide(
    GuidePage("Start at the green dot", "Put your finger on the green dot. The arrows show which way to go.", 3f) { t, ink ->
        val (o, side) = traceDemo(11, 0, 0, t, ink); val e = TraceBook.Glyphs[11].samples[0]
        drawFinger(o + Offset(e[0] * side / 100f, e[1] * side / 100f), side * .1f, calmEase(t, .2f, .7f), t > 1f)
    },
    GuidePage("Follow the dots", "Slide along the dots and the chalk follows your finger.", 3f) { t, ink ->
        val sm = TraceBook.Glyphs[11].samples[0]; val n = sm.size / 2; val k = ((n - 1) * calmEase(t, .3f, 2.4f)).toInt()
        val (o, side) = traceDemo(11, if (k >= n - 2) 1 else 0, if (k >= n - 2) 0 else k, t, ink)
        drawFinger(o + Offset(sm[k * 2] * side / 100f, sm[k * 2 + 1] * side / 100f), side * .1f, 1f - calmEase(t, 2.6f, 2.9f), true)
    },
    GuidePage("A star for every line", "Each line you finish earns a star. Little hands are forgiven a wobble.", 3f) { t, ink ->
        val n = TraceBook.strokes(TraceState(1, glyph = 7)); traceDemo(7, (t / 3f * (n + 1)).toInt().coerceAtMost(n), 0, t, ink)
    },
    GuidePage("Meet an animal friend", "Finish a letter or number and a friend pops up to cheer. Grown-ups hold the lock for Endless.", 3f) { t, ink ->
        val (o, side) = traceDemo(1, 2, 0, t, ink); val k = calmEase(t, .2f, .9f)
        drawTotAnimal(11, o + Offset(side * .95f, side * (1.05f - .15f * k)), side * .34f * k.coerceAtLeast(.01f), 1)
    }
)
