package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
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
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.games.Clash
import com.topgames.core.games.ClashCard
import com.topgames.core.games.ClashOption
import com.topgames.core.games.ClashState
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

// Colour Clash: a painter's studio. Words are painted on a canvas on the easel; the answers are paint pots.

@Composable
internal fun ClashGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    val prefs = rememberPuzzlePrefs(store, state)
    key(endless) {
        val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
        val saved = rememberSavedGame<ClashState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.left in 1..Clash.Sprint }
        val first = remember(session) { saved ?: if (endless) Clash.endless(Random.nextInt(1, Int.MAX_VALUE)) else Clash.new(level) }
        ClashTable(game, store, session, endless, first, prefs)
    }
}

/** Paint colours, the same by day and by night: the canvas is always light. */
internal val ClashPaints = listOf(Color(0xFFE23A3F), Color(0xFF2D6BD9), Color(0xFF26A04A), Color(0xFFEDB100), Color(0xFF8E44C9), Color(0xFFF07A16))

@Composable
private fun ClashTable(game: VaultGame, store: TopGamesStore, session: Long, endless: Boolean, first: ClashState, prefs: PuzzlePrefs) {
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }
    var now by remember(session) { mutableStateOf(first) }
    val clock = remember(session) { GameClock() }
    AutoSaveGame(store, game.id, session, inProgress = !now.settled) { now }
    val card = remember(now.index, now.seed) { Clash.card(now) }
    val enter = remember(session) { Animatable(1f) }; val wobble = remember(session) { Animatable(0f) }
    var splash by remember(session) { mutableStateOf<Pair<Int, Color>?>(null) }; val splashK = remember(session) { Animatable(1f) }
    var boardSize by remember { mutableStateOf(Size(1f, 1f)) }
    var lastTick by remember(session) { mutableStateOf(-1) }
    val playing = endless || !clock.waiting
    LaunchedEffect(now.index) { enter.snapTo(0f); enter.animateTo(1f, spring(dampingRatio = .72f, stiffness = 520f)) }

    fun finish() {
        if (now.settled || endless) return
        now = now.copy(settled = true, left = 0); val done = now; clock.pause()
        store.playClip("clash_end.wav", gain = .6f)
        scope.launch {
            delay(700)
            if (Clash.won(done)) store.recordVaultWin(game, done.score, Clash.praise(done), Clash.stars(done))
            else store.recordVaultLoss(game, "${done.score} of ${Clash.target(done.level)}", "So close. Each sprint gets quicker as your eyes learn the trick.")
        }
    }
    RunClock(clock, !endless && !now.settled, onFrame = { dt ->
        now = Clash.tick(now, (dt * 1000).toInt())
        val sec = (now.left + 999) / 1000
        if (sec != lastTick) { lastTick = sec; if (sec in 1..5) store.playClip("clash_tick.wav", gain = .35f) }
        if (Clash.over(now)) finish()
    }) {}

    fun startSprint() {
        if (endless || now.settled || !clock.waiting) return
        clock.go()
        store.playClip("clash_go.wav", gain = .5f)
    }

    fun tap(i: Int) {
        if (now.settled) return
        if (!endless && clock.waiting) { startSprint(); return }
        val before = now; now = Clash.tap(now, i); val ok = now.right > before.right
        if (ok) {
            val paint = when (card.kind) { 0 -> ClashPaints[card.ink]; 1 -> ClashPaints[card.word]; else -> Look.Leaf }
            store.playClip("clash_good.wav", before.combo.coerceIn(0, 3) * 2 + (before.toward % 4).coerceAtMost(1), .5f)
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            splash = i to paint; scope.launch { splashK.snapTo(0f); splashK.animateTo(1f, tween(380)) }
            sparks.say("+${now.score - before.score}", Offset(boardSize.width / 2, boardSize.height * .66f), Color(0xFFFFF4D6), true)
            if (now.combo > before.combo) { sparks.say("×${now.combo + 1}", Offset(boardSize.width * .2f, boardSize.height * .12f), Color(0xFFFFD45E), false); sparks.burst(Offset(boardSize.width * .2f, boardSize.height * .1f), Color(0xFFFFD45E), boardSize.width / 12f, 10, 1f) }
            if (endless && now.run > prefs.number("bestRun", 0)) prefs.set("bestRun", now.run)
            if (endless) store.updateVaultBestScore(game, now.score)
        } else {
            store.playClip("clash_miss.wav", gain = .45f); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            scope.launch { wobble.snapTo(1f); wobble.animateTo(0f, tween(380, easing = LinearEasing)) }
        }
    }

    PuzzleRoom({ k, _ ->
        val d = digitOf(k); if (d != null && d in 1..4) { tap(d - 1); true } else if (k == Key.Spacebar || k == Key.Enter) { if (clock.waiting && !endless) { startSprint(); true } else false } else false
    }) { low ->
        ArcadeTable(tall = .56f..1.0f, wide = 1.15f..1.8f, topHeight = 84.dp,
            top = { m, _ ->
                val s = now
                if (endless) PuzzleTop(m, "Endless  ·  no clock  ·  best run ${maxOf(prefs.number("bestRun", 0), s.bestRun)}", "${s.score} points", null, null)
                else PuzzleTop(m, "Level ${s.level}  ·  reach ${Clash.target(s.level)} points", "${s.score} points", (s.score / Clash.target(s.level).toFloat()).coerceIn(0f, 1f), null)
            },
            tools = { m, wide -> ToolGrid(m, wide, { mm -> EndlessTool(mm, store, game.id, endless) }) }
        ) { wide ->
            val flat = wide || boardSize.width > boardSize.height * 1.15f
            val clashClock = rememberBrainClock()
            Box(Modifier.fillMaxSize().onSizeChanged { boardSize = Size(it.width.toFloat(), it.height.toFloat()) }.drawBehind { drawClashStudio(); drawBrainMotes(clashClock.value, 3, 14, Color(0xFFFFD9A0).copy(alpha = .45f), 1.8.dp.toPx(), .4f) }) {
                val pad = if (low) 10.dp else 14.dp
                // The canvas words are drawn with the puzzle ink.
                val ink = rememberPuzzleInk()
                val easelInk: @Composable (Modifier) -> Unit = { m ->
                    Canvas(m.semantics { contentDescription = clashWords(card) }.graphicsLayer {
                        translationX = (1f - enter.value) * 60.dp.toPx() + sin(wobble.value * 30f) * wobble.value * 10.dp.toPx(); rotationZ = (1f - enter.value) * 4f; alpha = enter.value.coerceIn(0f, 1f) * if (playing) 1f else .85f
                    }) { drawClashEasel(card, ink) }
                }
                val pots: @Composable (Modifier) -> Unit = { m ->
                    val h = if (low) 64.dp else 84.dp
                    Column(m, verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.Bottom)) {
                        for (row in card.options.indices.chunked(if (flat) 2 else 2)) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            for (i in row) ClashPot(Modifier.weight(1f), card.options[i], i, h, false, if (splash?.first == i) splashK.value else 1f, splash?.second) { tap(i) }
                        }
                    }
                }
                if (flat) Row(Modifier.fillMaxSize().padding(pad), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Box(Modifier.weight(1.1f).fillMaxHeight()) { easelInk(Modifier.fillMaxSize()); ClashGauges(Modifier.fillMaxSize(), now, endless) }
                    pots(Modifier.weight(1f).fillMaxHeight())
                } else Column(Modifier.fillMaxSize().padding(pad), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.weight(1f).fillMaxWidth()) { easelInk(Modifier.fillMaxSize()); ClashGauges(Modifier.fillMaxSize(), now, endless) }
                    pots(Modifier.fillMaxWidth())
                }
                SparkLayer(sparks, Modifier.fillMaxSize())
                if (!endless) StartCard(
                    clock, "Tap to start", "Sixty seconds. Say the ink, not the word.",
                    show = !now.settled,
                    modifier = Modifier.clickable(onClick = ::startSprint)
                )
            }
        }
    }
}

private fun clashWords(c: ClashCard) = when (c.kind) {
    0 -> "The word ${Clash.Names[c.word]}, painted in ${Clash.Names[c.ink].lowercase()}. Tap the ink colour."
    1 -> "The word ${Clash.Names[c.word]}, painted in ${Clash.Names[c.ink].lowercase()}. Tap the colour the word says."
    2 -> "Quick sum: ${c.sum.replace("−", "minus").replace("×", "times")}"
    else -> "Odd one out: tap the pot that is not like the others."
}

/** The timer ring and the combo badge, in the corners of the easel. */
@Composable
private fun ClashGauges(modifier: Modifier, s: ClashState, endless: Boolean) {
    val ink = rememberPuzzleInk()
    val combo by animateFloatAsState(s.combo.toFloat(), spring(dampingRatio = .5f, stiffness = 300f))
    Canvas(modifier) {
        val r = minOf(size.minDimension * .1f, 30.dp.toPx())
        // Combo: a paint splat with the multiplier and four dots that fill toward the next step.
        val cc = Offset(r * 1.4f, r * 1.4f); val col = lerp(Color(0xFF9B8C7C), Color(0xFFFF8A1E), (combo / 3f).coerceIn(0f, 1f))
        drawClashSplat(cc, r * (1f + .08f * combo), col, 5)
        with(ink) { word("×${s.combo + 1}", cc, r * .95f, Color.White, FontWeight.Black) }
        for (k in 0 until 4) drawCircle(if (k < s.toward || s.combo == 3) col else Color.White.copy(alpha = .5f), r * .12f, cc + Offset((k - 1.5f) * r * .34f, r * 1.25f))
        if (!endless) {
            val tc = Offset(size.width - r * 1.4f, r * 1.4f); val f = s.left / Clash.Sprint.toFloat(); val low = s.left < 10_000
            drawCircle(Color.White, r * 1.05f, tc); drawCircle(Color.Black.copy(alpha = .12f), r * 1.05f, tc, style = Stroke(r * .06f))
            drawArc(if (low) Color(0xFFE23A3F) else Color(0xFF26A04A), -90f, 360f * f, false, tc - Offset(r * .82f, r * .82f), Size(r * 1.64f, r * 1.64f), style = Stroke(r * .2f, cap = StrokeCap.Round))
            with(ink) { word("${(s.left + 999) / 1000}", tc, r * .78f, Color(0xFF2B2230), FontWeight.Black) }
        }
    }
}

/** One paint pot to tap. It shows a colour with its name, a number, or a shape. */
@Composable
private fun ClashPot(modifier: Modifier, o: ClashOption, i: Int, height: Dp, wrong: Boolean, splash: Float, splashColour: Color?, onClick: () -> Unit) {
    val ink = rememberPuzzleInk(); val touch = remember { MutableInteractionSource() }; val down by touch.collectIsPressedAsState()
    val sink by animateFloatAsState(if (down) 1f else 0f, spring(dampingRatio = .6f, stiffness = 900f))
    val words = when { o.number != null -> "${o.number}"; o.shape >= 0 -> "${Clash.Names[o.colour.coerceAtLeast(0)].lowercase()} ${listOf("circle", "square", "triangle", "star", "heart")[o.shape]}${if (o.turn != 0) ", turned" else ""}"; else -> Clash.Names[o.colour] }
    Canvas(modifier.height(height).semantics { contentDescription = "Pot ${i + 1}: $words" }.clickable(touch, null) { onClick() }) {
        drawClashPot(o, ink, sink, if (splashColour != null && splash < 1f) splash else 1f, splashColour)
    }
}

// ==================== DRAWING ====================

private fun DrawScope.drawClashStudio() {
    val r = CornerRadius(26.dp.toPx()); val dark = Look.dark
    drawRoundRect(Color.Black.copy(alpha = .22f), Offset(0f, 6.dp.toPx()), size, r)
    val wall = if (dark) listOf(Color(0xFF3A2E3F), Color(0xFF2A2030)) else listOf(Color(0xFFF6E3CF), Color(0xFFEACBB0))
    drawRoundRect(Brush.verticalGradient(wall), size = size, cornerRadius = r)
    clipPath(Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(Rect(Offset.Zero, size), r)) }) { drawClashRoom(dark) }
    drawRoundRect(Color.White.copy(alpha = .12f), size = size, cornerRadius = r, style = Stroke(1.5.dp.toPx()))
}

private fun DrawScope.drawClashRoom(dark: Boolean) {
    // Floorboards at the foot and drips of old paint on the wall.
    val floor = size.height * .80f
    drawRoundRect(if (dark) Color(0xFF4A3426) else Color(0xFFC58F5E), Offset(0f, floor), Size(size.width, size.height - floor), CornerRadius(0f, 0f))
    for (k in 1 until 6) drawLine(Color.Black.copy(alpha = .10f), Offset(size.width * k / 6f, floor), Offset(size.width * k / 6f, size.height), 1.5.dp.toPx())
    val rnd = Random(5)
    repeat(7) { val c = Offset(rnd.nextFloat() * size.width, rnd.nextFloat() * floor * .9f); drawClashSplat(c, size.minDimension * (.02f + rnd.nextFloat() * .03f), ClashPaints[it % 6].copy(alpha = if (dark) .18f else .22f), 3 + it % 3) }
}

internal fun DrawScope.drawClashSplat(c: Offset, r: Float, colour: Color, seed: Int) {
    val rnd = Random(seed); val p = Path(); val n = 14
    for (k in 0..n) { val a = k * 2 * PI / n; val rr = r * (if (k % 2 == 0) 1f else .78f + rnd.nextFloat() * .12f); val pt = c + Offset(cos(a).toFloat(), sin(a).toFloat()) * rr; if (k == 0) p.moveTo(pt.x, pt.y) else p.lineTo(pt.x, pt.y) }
    p.close(); drawPath(p, colour)
    repeat(4) { val a = rnd.nextFloat() * 6.28f; drawCircle(colour, r * (.08f + rnd.nextFloat() * .1f), c + Offset(cos(a), sin(a)) * (r * (1.25f + rnd.nextFloat() * .3f))) }
}

/** The easel and its canvas, with the card painted on it. */
private fun DrawScope.drawClashEasel(card: ClashCard, ink: PuzzleInk?) {
    if (ink == null) return
    val w = size.width; val h = size.height; val wood = Color(0xFFA0683A); val woodDark = Color(0xFF6E4423)
    // Legs behind the canvas.
    drawLine(woodDark, Offset(w * .3f, h * .3f), Offset(w * .18f, h), w * .025f, StrokeCap.Round)
    drawLine(woodDark, Offset(w * .7f, h * .3f), Offset(w * .82f, h), w * .025f, StrokeCap.Round)
    drawLine(wood, Offset(w * .5f, h * .02f), Offset(w * .5f, h * .96f), w * .03f, StrokeCap.Round)
    val top = minOf(maxOf(h * .1f, 78.dp.toPx()), h * .26f); val cw = minOf(w * .84f, h * 1.25f); val ch = minOf(h * .86f - top, cw * .74f); val cv = Rect(Offset((w - cw) / 2, top), Size(cw, ch))
    drawRect(Color.Black.copy(alpha = .22f), cv.topLeft + Offset(6f, 10f), cv.size)
    val chalk = card.kind == 1
    drawRect(if (chalk) Color(0xFF2E3A35) else Color(0xFFF4EEE3), cv.topLeft, cv.size)
    drawRect(if (chalk) Color(0xFF5D4630) else Color(0xFFD9CDBB), cv.topLeft, cv.size, style = Stroke(cw * .018f))
    // The shelf that holds the canvas.
    drawRoundRect(wood, Offset(cv.left - cw * .04f, cv.bottom), Size(cw * 1.08f, ch * .07f), CornerRadius(4f))
    val title = when (card.kind) { 0 -> "Tap the INK colour"; 1 -> "Tap what the WORD says"; 2 -> "Quick sum"; else -> "Tap the odd one out" }
    val tagCol = if (chalk) Color(0xFFF2E9D8) else Color(0xFF6B5A4A)
    with(ink) { word(title, Offset(cv.center.x, cv.top + ch * .14f), ch * .1f, tagCol, FontWeight.Black) }
    val mid = Offset(cv.center.x, cv.top + ch * .58f)
    when (card.kind) {
        0, 1 -> {
            val name = Clash.Names[card.word].uppercase(); val px = minOf(ch * .36f, cw * 1.1f / name.length)
            with(ink) { word(name, mid + Offset(px * .03f, px * .05f), px, Color.Black.copy(alpha = .10f), FontWeight.Black); word(name, mid, px, ClashPaints[card.ink], FontWeight.Black) }
        }
        2 -> { val t = "${card.sum} = ?"; with(ink) { word(t, mid, minOf(ch * .3f, cw * .9f / (t.length * .62f)), Color(0xFF2B2230), FontWeight.Black) } }
        else -> {
            val s = minOf(cw / 5.2f, ch * .42f)
            for ((i, o) in card.options.withIndex()) drawClashShape(o, Offset(cv.left + cw * (i + .5f) / 4f, mid.y), s * .8f)
        }
    }
}

/** A coloured shape: circle, square, triangle, star or heart. [o.turn] tips it a little. */
internal fun DrawScope.drawClashShape(o: ClashOption, c: Offset, s: Float) {
    val col = ClashPaints[o.colour.coerceIn(0, 5)]; val q = s / 2
    rotate(if (o.turn != 0) 35f else 0f, c) {
        val p = Path()
        when (o.shape) {
            0 -> p.addOval(Rect(c, q * .9f))
            1 -> p.addRoundRect(androidx.compose.ui.geometry.RoundRect(Rect(c, q * .82f), CornerRadius(q * .12f)))
            2 -> { p.moveTo(c.x, c.y - q); p.lineTo(c.x + q * .95f, c.y + q * .75f); p.lineTo(c.x - q * .95f, c.y + q * .75f); p.close() }
            3 -> for (k in 0 until 10) { val a = -PI / 2 + k * PI / 5; val rr = if (k % 2 == 0) q else q * .45f; val pt = c + Offset(cos(a).toFloat(), sin(a).toFloat()) * rr; if (k == 0) p.moveTo(pt.x, pt.y) else p.lineTo(pt.x, pt.y) }
            else -> { p.moveTo(c.x, c.y + q * .85f); p.cubicTo(c.x - q * 1.3f, c.y - q * .1f, c.x - q * .6f, c.y - q * 1.1f, c.x, c.y - q * .4f); p.cubicTo(c.x + q * .6f, c.y - q * 1.1f, c.x + q * 1.3f, c.y - q * .1f, c.x, c.y + q * .85f); p.close() }
        }
        translate(q * .06f, q * .1f) { drawPath(p, Color.Black.copy(alpha = .15f)) }
        drawPath(p, Brush.verticalGradient(listOf(lerp(col, Color.White, .25f), col), c.y - q, c.y + q)); drawPath(p, lerp(col, Color.Black, .3f), style = Stroke(q * .06f))
    }
}

/** A paint pot seen from the front: the tin, the open lid of paint, and a label with the answer. */
private fun DrawScope.drawClashPot(o: ClashOption, ink: PuzzleInk, sink: Float, splash: Float, splashColour: Color?) {
    val w = size.width; val h = size.height; val down = sink * h * .04f
    val tin = Rect(Offset(w * .06f, h * .2f + down), Size(w * .88f, h * .76f - down))
    val metal = if (Look.dark) listOf(Color(0xFF8D96A3), Color(0xFF5B6470)) else listOf(Color(0xFFE3E7EC), Color(0xFFA5AEB9))
    drawRoundRect(Color.Black.copy(alpha = .2f), tin.topLeft + Offset(0f, h * .05f), tin.size, CornerRadius(w * .08f))
    drawRoundRect(Brush.horizontalGradient(listOf(metal[1], metal[0], metal[1]), tin.left, tin.right), tin.topLeft, tin.size, CornerRadius(w * .08f))
    // The paint at the top: the pot's own colour, or plain white paint for numbers and shapes.
    val paint = if (o.colour >= 0 && o.shape < 0) ClashPaints[o.colour] else Color(0xFFF7F3EC)
    drawOval(lerp(metal[1], Color.Black, .2f), Offset(tin.left, tin.top - h * .1f), Size(tin.width, h * .22f))
    drawOval(paint, Offset(tin.left + w * .03f, tin.top - h * .085f), Size(tin.width - w * .06f, h * .18f))
    drawOval(Color.White.copy(alpha = .3f), Offset(tin.left + w * .12f, tin.top - h * .07f), Size(tin.width * .3f, h * .05f))
    if (o.colour >= 0 && o.shape < 0) { val drip = Path().apply { moveTo(tin.left + w * .2f, tin.top); lineTo(tin.left + w * .3f, tin.top); cubicTo(tin.left + w * .3f, tin.top + h * .16f, tin.left + w * .2f, tin.top + h * .16f, tin.left + w * .2f, tin.top) }; drawPath(drip, paint) }
    // The label.
    val label = Rect(Offset(tin.left + w * .08f, tin.top + h * .16f), Size(tin.width - w * .16f, tin.height * .62f))
    drawRoundRect(Color(0xFFFFFBF2), label.topLeft, label.size, CornerRadius(w * .05f))
    val text = Color(0xFF2B2230); val lh = label.height
    when {
        o.number != null -> with(ink) { word("${o.number}", label.center, lh * .62f, text, FontWeight.Black) }
        o.shape >= 0 -> drawClashShape(o, label.center, minOf(lh * .78f, label.width * .4f))
        else -> {
            drawCircle(ClashPaints[o.colour], lh * .2f, Offset(label.left + lh * .34f, label.center.y))
            with(ink) { word(Clash.Names[o.colour], Offset(label.center.x + lh * .2f, label.center.y), minOf(lh * .44f, label.width / (Clash.Names[o.colour].length * .62f + 1.4f)), text, FontWeight.Black) }
        }
    }
    if (splashColour != null && splash < 1f) drawClashSplat(Offset(w / 2, h * .3f), w * .3f * (.4f + splash), splashColour.copy(alpha = 1f - splash), 9)
}

// ==================== COVER AND GUIDE ====================

internal val ClashCover: DrawScope.(TextMeasurer) -> Unit = { m ->
    val ink = PuzzleInk(m); val w = size.width; val h = size.height
    drawClashSplat(Offset(w * .2f, h * .25f), h * .12f, ClashPaints[3].copy(alpha = .8f), 2)
    drawClashSplat(Offset(w * .82f, h * .78f), h * .1f, ClashPaints[1].copy(alpha = .8f), 4)
    val cw = w * .7f; val ch = h * .5f; val tl = Offset((w - cw) / 2, h * .22f)
    rotate(-4f, Offset(w / 2, h / 2)) {
        drawRect(Color.Black.copy(alpha = .2f), tl + Offset(5f, 8f), Size(cw, ch)); drawRect(Color(0xFFF4EEE3), tl, Size(cw, ch)); drawRect(Color(0xFFD9CDBB), tl, Size(cw, ch), style = Stroke(cw * .02f))
        with(ink) { word("BLUE", tl + Offset(cw / 2, ch * .52f), ch * .42f, ClashPaints[0], FontWeight.Black) }
    }
}

internal val ClashGuide = listOf(
    GuidePage("Say the ink colour", "The word says one colour but is painted in another. Tap the pot of the paint you see.", 4f) { t, m ->
        val ink = PuzzleInk(m); val card = ClashCard(0, 1, 0, "", listOf(ClashOption(colour = 1), ClashOption(colour = 0), ClashOption(colour = 2), ClashOption(colour = 3)), 1)
        clashGuideScene(ink, card, if (t > 1.8f) 1 else -1, t)
    },
    GuidePage("Quick sums too", "Some cards are sums. Tap the pot with the answer.", 3.6f) { t, m ->
        val ink = PuzzleInk(m); val card = ClashCard(2, -1, -1, "7 + 5", listOf(ClashOption(number = 13), ClashOption(number = 11), ClashOption(number = 12), ClashOption(number = 2)), 2)
        clashGuideScene(ink, card, if (t > 1.8f) 2 else -1, t)
    },
    GuidePage("Spot the odd one", "Three shapes match. Tap the one that is different.", 3.6f) { t, m ->
        val ink = PuzzleInk(m); val same = ClashOption(colour = 1, shape = 3)
        val card = ClashCard(3, -1, -1, "", listOf(same, same, ClashOption(colour = 1, shape = 4), same), 2)
        clashGuideScene(ink, card, if (t > 1.8f) 2 else -1, t)
    },
    GuidePage("Sixty-second sprints", "Right answers in a row raise the multiplier up to four. A slip steps it down by one.", 3.6f) { t, m ->
        val ink = PuzzleInk(m); val c = Offset(size.width / 2, size.height * .45f); val r = size.minDimension * .2f
        val k = (t / 3.6f).coerceIn(0f, 1f); val step = (k * 4).toInt().coerceAtMost(3)
        drawClashSplat(c, r * (1f + step * .08f), lerp(Color(0xFF9B8C7C), Color(0xFFFF8A1E), step / 3f), 5)
        with(ink) { word("×${step + 1}", c, r * .9f, Color.White, FontWeight.Black) }
    },
)

private fun DrawScope.clashGuideScene(ink: PuzzleInk, card: ClashCard, picked: Int, t: Float) {
    val w = size.width; val h = size.height
    translate(w * .1f, 0f) { val inner = Size(w * .8f, h * .5f); drawContextSized(inner) { drawClashEasel(card, ink) } }
    for (i in 0 until 4) {
        val pw = w * .2f; val o = Offset(w * .08f + i * pw * 1.07f, h * .62f)
        translate(o.x, o.y) { drawContextSized(Size(pw, h * .3f)) { drawClashPot(card.options[i], ink, if (i == picked) 1f else 0f, 1f, null) } }
        if (i == picked) drawClashSplat(o + Offset(pw / 2, h * .05f), pw * .3f, Color(0xFFFFD45E).copy(alpha = .7f), 3)
    }
    val target = Offset(w * .08f + card.answer * w * .2f * 1.07f + w * .1f, h * .8f)
    drawFinger(target, w * .12f, smooth(t, .4f, .9f) * (1f - smooth(t, 2.6f, 3f)), t in 1.4f..1.9f)
}

/** Runs [block] with the drawing area seen as [area], from the current origin. */
private fun DrawScope.drawContextSized(area: Size, block: DrawScope.() -> Unit) {
    val full = size
    drawContext.transform.inset(0f, 0f, full.width - area.width, full.height - area.height)
    try { block() } finally { drawContext.transform.inset(0f, 0f, -(full.width - area.width), -(full.height - area.height)) }
}
