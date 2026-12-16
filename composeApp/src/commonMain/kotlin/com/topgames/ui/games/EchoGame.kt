package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Replay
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
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.dp
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.games.Echo
import com.topgames.core.games.EchoState
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

// Echo Lights: singing stones round a moonlit pond, and a frog on a lily pad who watches them.

@Composable
internal fun EchoGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) {
        val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
        val saved = rememberSavedGame<EchoState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.pads in listOf(4, 6) && it.length in Echo.Start..60 }
        // A row that was being shown, or answered halfway, is shown again from the start.
        val first = remember(session) { saved?.let { if (it.phase == 1 || it.phase == 0) it.copy(phase = 0, input = 0) else it } ?: if (endless) Echo.endless(Random.nextInt(1, Int.MAX_VALUE)) else Echo.new(level) }
        EchoTable(game, store, session, endless, first)
    }
}

/** Each stone's own light: moon, leaf, star, wave, sun, heart. */
private val EchoColours = listOf(Color(0xFF9DB8FF), Color(0xFF6EE08A), Color(0xFFFFD45E), Color(0xFF4FD6E0), Color(0xFFFF9A4D), Color(0xFFFF7FB0))

@Composable
private fun EchoTable(game: VaultGame, store: TopGamesStore, session: Long, endless: Boolean, first: EchoState) {
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }
    var now by remember(session) { mutableStateOf(first) }
    AutoSaveGame(store, game.id, session, inProgress = !now.settled) { now }
    val glow = remember(session) { List(6) { Animatable(0f) } }
    var lit by remember(session) { mutableStateOf(-1) }
    var mood by remember(session) { mutableStateOf(0) }
    var showEnd by remember(session) { mutableStateOf(endless && now.phase == 2) }
    var boardSize by remember { mutableStateOf(Size(1f, 1f)) }

    fun flash(p: Int, ms: Int) { lit = p; store.playClip("echo_stone_${p + 1}.wav", gain = .55f); scope.launch { glow[p].snapTo(1f); delay(ms.toLong()); glow[p].animateTo(0f, tween(260)) } }

    // Show the row, one stone after another, then hand over.
    LaunchedEffect(now.phase == 0, now.length, now.replays) {
        if (now.phase != 0) return@LaunchedEffect
        mood = 0; delay(650)
        val step = Echo.step(now)
        for (p in Echo.row(now)) { flash(p, (step * .62f).toInt()); delay(step.toLong()) }
        lit = -1; now = Echo.shown(now)
    }
    fun tap(p: Int) {
        if (now.phase != 1 || p !in 0 until now.pads) return
        val before = now; now = Echo.tap(now, p)
        if (now.phase == 2) {
            store.playClip("echo_miss.wav", gain = .55f); haptic.performHapticFeedback(HapticFeedbackType.LongPress); mood = 2
            lit = p; scope.launch { glow[p].snapTo(.6f); glow[p].animateTo(0f, tween(500)) }
            val right = Echo.stone(before, before.input)
            scope.launch { delay(500); repeat(2) { glow[right].animateTo(1f, tween(200)); glow[right].animateTo(.2f, tween(260)) }; glow[right].animateTo(0f, tween(200)) }
            val done = now
            if (endless) { store.updateVaultBestScore(game, done.best); scope.launch { delay(1500); showEnd = true } }
            else scope.launch { now = now.copy(settled = true); delay(1500); store.recordVaultLoss(game, "A row of ${done.length - 1}", "This level needs a row of ${Echo.goal(done.level)}. Hum the notes along with the lights.") }
            return
        }
        flash(p, 220); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        if (now.phase == 3) {
            mood = 1; val c = Offset(boardSize.width / 2, boardSize.height / 2)
            sparks.burst(c, EchoColours[p], boardSize.width / 7f, 14, 1f); sparks.say("+${now.length * 10}", c - Offset(0f, boardSize.height * .12f), Color(0xFFFFF2C4), true)
            if (endless) store.updateVaultBestScore(game, now.best)
            val done = now
            scope.launch {
                delay(900)
                if (Echo.won(done)) { now = now.copy(settled = true); delay(200); store.recordVaultWin(game, done.score, Echo.praise(done), Echo.stars(done)) }
                else now = Echo.next(done)
            }
        }
    }
    fun replay() { if (now.phase == 1 && now.replays > 0) { now = Echo.replay(now); store.playClip("echo_stone_1.wav", gain = .3f) } }

    PuzzleRoom({ k, _ ->
        val d = digitOf(k); when { d != null && d in 1..now.pads -> { tap(d - 1); true }; k == Key.R -> { replay(); true }; else -> false }
    }) { _ ->
        ArcadeTable(tall = .66f..1.0f, wide = 1.1f..1.6f, topHeight = 84.dp,
            top = { m, _ ->
                val s = now
                if (endless) PuzzleTop(m, "Endless  ·  best row ${s.best}", "Row of ${s.length}", null, null)
                else PuzzleTop(m, "Level ${s.level}  ·  reach a row of ${Echo.goal(s.level)}", "Row of ${s.length}", ((s.length - Echo.Start) / (Echo.goal(s.level) - Echo.Start).coerceAtLeast(1).toFloat()).coerceIn(0f, 1f), null)
            },
            tools = { m, wide ->
                ToolGrid(m, wide,
                    { mm -> ToolTile(mm, Icons.Rounded.Replay, if (now.replays > 0) "Show again" else "Used", ready = now.phase == 1 && now.replays > 0, onClick = { replay() }) },
                    { mm -> EndlessTool(mm, store, game.id, endless) })
            }
        ) { _ ->
            Box(Modifier.fillMaxSize()) {
                EchoPond(Modifier.fillMaxSize().onSizeChanged { boardSize = Size(it.width.toFloat(), it.height.toFloat()) }, now, glow.map { it.value }, lit, mood, ::tap)
                SparkLayer(sparks, Modifier.fillMaxSize())
                Box(Modifier.align(Alignment.TopCenter).padding(top = 10.dp)) { WordNote(when (now.phase) { 0 -> "Watch and listen"; 1 -> if (now.input == 0) "Your turn" else null; 3 -> "Well echoed!"; else -> null }) }
                BrainResult(endless && showEnd && now.phase == 2, "The echo slipped", "${now.length - 1}", listOf("Best row: ${now.best}"), "Play again", { showEnd = false; now = Echo.again(now, Random.nextInt(1, Int.MAX_VALUE)) })
            }
        }
    }
}

/** Where the stones lie round the pond, and how big they are. */
private fun echoStones(area: Size, n: Int): Pair<List<Offset>, Float> {
    val c = Offset(area.width / 2, area.height / 2); val m = minOf(area.width, area.height)
    val r = m * (if (n == 4) .14f else .115f)
    // An oval ring that uses a tall or wide board, kept clear of the frog in the middle and of the edges.
    val rx = minOf(area.width / 2 - r * 1.25f, maxOf(m * .34f, area.width * .34f)); val ry = minOf(area.height / 2 - r * 1.4f, maxOf(m * .34f, area.height * .3f))
    return List(n) { i -> val a = -PI / 2 + i * 2 * PI / n; c + Offset(cos(a).toFloat() * rx, sin(a).toFloat() * ry) } to r
}

@Composable
private fun EchoPond(modifier: Modifier, s: EchoState, glow: List<Float>, lit: Int, mood: Int, tap: (Int) -> Unit) {
    val cur by rememberUpdatedState(s)
    val time = rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(8000, easing = LinearEasing), RepeatMode.Restart))
    val moodK by animateFloatAsState(mood.toFloat(), spring(dampingRatio = .6f, stiffness = 200f))
    val echoClock = rememberBrainClock()
    Canvas(modifier.semantics { contentDescription = "${s.pads} stones round a pond: ${Echo.Symbols.take(s.pads).joinToString()}. ${when (s.phase) { 0 -> "Watch the row."; 1 -> "Your turn: ${s.input} of ${s.length} done."; 3 -> "Row matched."; else -> "A wrong stone." }}" }
        .pointerInput(s.pads) {
            detectTapGestures { p ->
                val st = cur; if (st.phase != 1) return@detectTapGestures
                val (spots, r) = echoStones(Size(size.width.toFloat(), size.height.toFloat()), st.pads)
                val near = spots.withIndex().minByOrNull { (it.value - p).getDistance() } ?: return@detectTapGestures
                if ((near.value - p).getDistance() < r * 1.5f) tap(near.index)
            }
        }) {
        drawEchoWater(time.value); drawBrainMotes(echoClock.value, 9, 12, Color(0xFFE9FF9A).copy(alpha = if (Look.dark) .7f else .45f), 2.dp.toPx(), .3f)
        val (spots, r) = echoStones(size, s.pads)
        // The frog looks at the stone that is lit.
        val look = if (lit in spots.indices && glow.getOrElse(lit) { 0f } > .05f) (spots[lit] - center).let { it / it.getDistance().coerceAtLeast(1f) } else Offset.Zero
        drawEchoFrog(center, minOf(size.width, size.height) * .12f, mood, moodK, look, time.value)
        for ((i, p) in spots.withIndex()) drawEchoStone(p, r, i, glow[i], time.value, s.phase == 2 && i == s.wrong)
    }
}

private fun DrawScope.drawEchoWater(t: Float) {
    val r = CornerRadius(26.dp.toPx()); val dark = Look.dark
    drawRoundRect(Color.Black.copy(alpha = .25f), Offset(0f, 6.dp.toPx()), size, r)
    drawRoundRect(if (dark) Color(0xFF2A3B2E) else Color(0xFF5E8F55), size = size, cornerRadius = r)
    val e = 6.dp.toPx(); val inner = Size(size.width - e * 2, size.height - e * 2)
    drawRoundRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF0C1E33), Color(0xFF07131F)) else listOf(Color(0xFF1F4E79), Color(0xFF15365A))), Offset(e, e), inner, CornerRadius(r.x - e))
    drawRoundRect(SafeBrush.radialGradient(listOf(Color(0x55BFD9FF), Color.Transparent), Offset(size.width * .75f, size.height * .12f), size.minDimension * .7f), Offset(e, e), inner, CornerRadius(r.x - e))
    // The moon's reflection and small stars on the water.
    val rnd = Random(11)
    repeat(24) { val p = Offset(e + rnd.nextFloat() * inner.width, e + rnd.nextFloat() * inner.height); val tw = .4f + .6f * sin((t * 6.28f * 2 + it) % 6.28f).coerceAtLeast(0f); drawCircle(Color.White.copy(alpha = .08f + .12f * tw), 1.4.dp.toPx(), p) }
    for (k in 0 until 4) { val y = size.height * (.12f + k * .03f); val w = size.width * (.1f - k * .02f); drawLine(Color(0x66E8F0FF), Offset(size.width * .75f - w, y), Offset(size.width * .75f + w, y), 2.dp.toPx(), StrokeCap.Round) }
    // Reeds at the corners.
    val reed = if (dark) Color(0xFF3E6B3A) else Color(0xFF4F8A45)
    for ((x, s) in listOf(.06f to 1f, .1f to .8f, .92f to .9f, .88f to .7f)) { val b = Offset(size.width * x, size.height - e); drawLine(reed, b, b - Offset(-s * 6.dp.toPx(), size.height * .16f * s), 3.dp.toPx(), StrokeCap.Round); drawOval(Color(0xFF7A4E2A), Offset(b.x + s * 4.dp.toPx(), b.y - size.height * .16f * s), Size(5.dp.toPx(), 16.dp.toPx())) }
}

/** One singing stone. [glow] 0..1; [wrong] marks the stone tapped by mistake. */
private fun DrawScope.drawEchoStone(c: Offset, r: Float, i: Int, glow: Float, t: Float, wrong: Boolean) {
    val col = EchoColours[i]
    if (glow > 0f) {
        drawCircle(SafeBrush.radialGradient(listOf(col.copy(alpha = .55f * glow), Color.Transparent), c, r * 2.1f), r * 2.1f, c)
        for (k in 0 until 2) { val rr = r * (1.1f + (1f - glow) * .9f + k * .25f); drawOval(col.copy(alpha = .5f * glow * (1f - k * .4f)), Offset(c.x - rr, c.y - rr * .45f + r * .35f), Size(rr * 2, rr * .9f), style = Stroke(2.dp.toPx())) }
    }
    drawOval(Color.Black.copy(alpha = .35f), Offset(c.x - r * 1.05f, c.y - r * .2f + r * .35f), Size(r * 2.1f, r * .9f))
    val base = if (Look.dark) Color(0xFF55606E) else Color(0xFF8A96A6)
    val face = lerp(base, lerp(col, Color.White, .3f), glow * .85f)
    val stone = Path().apply { addOval(Rect(c - Offset(r, r * .82f), Size(r * 2, r * 1.64f))) }
    drawPath(stone, lerp(face, Color.Black, .35f))
    drawOval(Brush.verticalGradient(listOf(lerp(face, Color.White, .3f), face), c.y - r * .9f, c.y + r * .6f), c - Offset(r * .96f, r * .9f), Size(r * 1.92f, r * 1.56f))
    drawOval(Color.White.copy(alpha = .18f + .2f * glow), c - Offset(r * .6f, r * .72f), Size(r * .7f, r * .26f))
    val sym = if (glow > .1f) lerp(col, Color.White, .5f * glow) else lerp(base, col, .55f).let { lerp(it, Color.Black, .15f) }
    drawEchoSymbol(i, c - Offset(0f, r * .08f), r * .5f, sym)
    if (wrong) drawBrainCross(c + Offset(r * .7f, -r * .6f), r * .2f, Color(0xFFFF6B6B))
}

private fun DrawScope.drawEchoSymbol(i: Int, c: Offset, q: Float, col: Color) {
    val st = Stroke(q * .16f, cap = StrokeCap.Round)
    when (i) {
        0 -> { val p = Path().apply { addOval(Rect(c, q * .8f)) }; val cut = Path().apply { addOval(Rect(c + Offset(q * .4f, -q * .2f), q * .7f)) }; drawPath(Path.combine(androidx.compose.ui.graphics.PathOperation.Difference, p, cut), col) }
        1 -> { val p = Path().apply { moveTo(c.x - q * .8f, c.y + q * .8f); cubicTo(c.x - q, c.y - q * .5f, c.x + q * .2f, c.y - q, c.x + q * .85f, c.y - q * .85f); cubicTo(c.x + q * .85f, c.y + q * .3f, c.x - q * .1f, c.y + q * .85f, c.x - q * .8f, c.y + q * .8f); close() }; drawPath(p, col); drawLine(lerp(col, Color.Black, .35f), c + Offset(-q * .55f, q * .55f), c + Offset(q * .5f, -q * .5f), q * .1f, StrokeCap.Round) }
        2 -> { val p = Path(); for (k in 0 until 10) { val a = -PI / 2 + k * PI / 5; val rr = if (k % 2 == 0) q else q * .45f; val pt = c + Offset(cos(a).toFloat(), sin(a).toFloat()) * rr; if (k == 0) p.moveTo(pt.x, pt.y) else p.lineTo(pt.x, pt.y) }; p.close(); drawPath(p, col) }
        3 -> for (k in 0 until 2) { val y = c.y - q * .3f + k * q * .6f; val p = Path().apply { moveTo(c.x - q, y); cubicTo(c.x - q * .5f, y - q * .5f, c.x - q * .2f, y + q * .5f, c.x + q * .2f, y); cubicTo(c.x + q * .5f, y - q * .5f, c.x + q * .8f, y + q * .3f, c.x + q, y) }; drawPath(p, col, style = st) }
        4 -> { drawCircle(col, q * .45f, c); for (k in 0 until 8) { val a = k * PI / 4; val d = Offset(cos(a).toFloat(), sin(a).toFloat()); drawLine(col, c + d * (q * .65f), c + d * (q * .95f), q * .14f, StrokeCap.Round) } }
        else -> { val p = Path().apply { moveTo(c.x, c.y + q * .85f); cubicTo(c.x - q * 1.3f, c.y - q * .1f, c.x - q * .6f, c.y - q * 1.1f, c.x, c.y - q * .4f); cubicTo(c.x + q * .6f, c.y - q * 1.1f, c.x + q * 1.3f, c.y - q * .1f, c.x, c.y + q * .85f); close() }; drawPath(p, col) }
    }
}

/** The frog on its lily pad. [mood] 0 watching, 1 pleased, 2 sorry. [look] points where the eyes turn. */
internal fun DrawScope.drawEchoFrog(c: Offset, r: Float, mood: Int, k: Float, look: Offset, t: Float) {
    val pad = Color(0xFF3F8F4A); val padLight = Color(0xFF5FB866)
    val leaf = Path().apply { addOval(Rect(c - Offset(r * 1.6f, r * .55f) + Offset(0f, r * .55f), Size(r * 3.2f, r * 1.3f))) }
    val notch = Path().apply { moveTo(c.x, c.y + r * 1.2f); lineTo(c.x + r * .9f, c.y + r * 1.9f); lineTo(c.x + r * .3f, c.y + r * 2f); close() }
    drawPath(Path.combine(androidx.compose.ui.graphics.PathOperation.Difference, leaf, notch), Brush.verticalGradient(listOf(padLight, pad), c.y, c.y + r * 1.9f))
    val bob = sin(t * 6.28f * 3) * r * .03f + if (mood == 1) -sin((k).coerceIn(0f, 1f) * PI.toFloat()) * r * .25f else 0f
    val body = c + Offset(0f, bob)
    val green = Color(0xFF7CCB5A); val dark = Color(0xFF4E9A3A); val belly = Color(0xFFDDF2B8)
    drawOval(Brush.verticalGradient(listOf(green, dark), body.y - r, body.y + r), body - Offset(r * .95f, r * .55f), Size(r * 1.9f, r * 1.5f))
    drawOval(belly, body - Offset(r * .55f, r * .05f), Size(r * 1.1f, r * .85f))
    for (sx in listOf(-1f, 1f)) drawOval(dark, Offset(body.x + sx * r * .75f - r * .3f, body.y + r * .7f), Size(r * .6f, r * .3f))
    // Eyes on top of the head.
    for (sx in listOf(-1f, 1f)) {
        val e = body + Offset(sx * r * .45f, -r * .6f)
        drawCircle(green, r * .34f, e); drawCircle(Color.White, r * .25f, e)
        if (mood == 2) drawLine(Color(0xFF26331C), e + Offset(-r * .15f, -r * .02f + sx * r * .03f), e + Offset(r * .15f, r * .02f - sx * r * .03f), r * .07f, StrokeCap.Round)
        else if (mood == 1) drawArc(Color(0xFF26331C), 200f, 140f, false, e - Offset(r * .14f, r * .08f), Size(r * .28f, r * .22f), style = Stroke(r * .07f, cap = StrokeCap.Round))
        else { drawCircle(Color(0xFF1C2414), r * .12f, e + look * (r * .09f)); drawCircle(Color.White, r * .04f, e + look * (r * .09f) - Offset(r * .04f, r * .05f)) }
    }
    // Mouth: a smile, a big open grin, or a small wobbly line.
    when (mood) {
        1 -> { drawArc(Color(0xFF8A2E3B), 0f, 180f, true, body + Offset(-r * .4f, -r * .18f), Size(r * .8f, r * .5f)) }
        2 -> drawArc(Color(0xFF26331C), 200f, 140f, false, body + Offset(-r * .3f, -r * .02f), Size(r * .6f, r * .3f), style = Stroke(r * .06f, cap = StrokeCap.Round))
        else -> drawArc(Color(0xFF26331C), 20f, 140f, false, body + Offset(-r * .4f, -r * .3f), Size(r * .8f, r * .3f), style = Stroke(r * .06f, cap = StrokeCap.Round))
    }
    drawCircle(Color(0xFFFF9AA8).copy(alpha = .5f), r * .1f, body + Offset(-r * .55f, -r * .05f)); drawCircle(Color(0xFFFF9AA8).copy(alpha = .5f), r * .1f, body + Offset(r * .55f, -r * .05f))
}

// ==================== COVER AND GUIDE ====================

private fun DrawScope.echoMini(n: Int, lit: Int, glow: Float, mood: Int = 0, wrong: Int = -1, t: Float = 0f) {
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF1F4E79), Color(0xFF15365A))), size = size, cornerRadius = CornerRadius(size.minDimension * .08f))
    val (spots, r) = echoStones(size, n)
    drawEchoFrog(center, size.minDimension * .12f, mood, 1f, if (lit >= 0) (spots[lit] - center).let { it / it.getDistance() } else Offset.Zero, t)
    for ((i, p) in spots.withIndex()) drawEchoStone(p, r, i, if (i == lit) glow else 0f, t, i == wrong)
}

internal val EchoCover: DrawScope.(TextMeasurer) -> Unit = { _ -> echoMini(4, 2, 1f, 1) }

internal val EchoGuide = listOf(
    GuidePage("Watch and listen", "The stones glow and sing one after another. Each has its own note.", 4f) { t, _ -> val step = (t / .8f).toInt(); val order = listOf(0, 2, 1, 3); echoMini(4, order[step % 4], 1f - (t % .8f) / .8f, 0, -1, t / 4f) },
    GuidePage("Echo the row", "Tap the stones in the same order. Each round adds one more.", 4f) { t, _ ->
        val order = listOf(0, 2, 1); val i = (t / 1.1f).toInt().coerceAtMost(2); echoMini(4, order[i], 1f - (t % 1.1f) / 1.1f, if (t > 3.3f) 1 else 0, -1, t / 4f)
        val (spots, _) = echoStones(size, 4); drawFinger(spots[order[i]] + Offset(size.width * .03f, size.height * .05f), size.width * .12f, 1f, (t % 1.1f) < .3f)
    },
    GuidePage("A wrong stone ends it", "Any stone can be tapped, but the wrong one ends the run. Show again replays the row once.", 3.6f) { t, _ -> echoMini(4, 1, if (t > 1f) (sin(t * 8f) * .5f + .5f) else 0f, if (t > .6f) 2 else 0, if (t > .6f) 3 else -1, t / 4f) },
    GuidePage("Six stones later", "From level ten two more stones join, and the rows grow a little quicker.", 3.6f) { t, _ -> echoMini(6, (t / .6f).toInt() % 6, 1f - (t % .6f) / .6f, 0, -1, t / 4f) },
)
