package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Info
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

@Composable
internal fun ScratchGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { ScratchTable(game, state, store, endless) }
}

private val ScratchGold = Color(0xFFFFD45E)
/** Each design's symbols, lowest prize first, as picture numbers (see [scratchSymbolAt]). */
private val ScratchSets = listOf(listOf(0, 8, 13, 14, 12, 9), listOf(1, 2, 3, 0, 8, 9), listOf(14, 4, 5, 6, 11, 7), listOf(0, 14, 12, 10, 11, 9))
/** Each design's colours: light and deep. */
private val ScratchPaint = listOf(Color(0xFF2EC27A) to Color(0xFF0A5A34), Color(0xFFF2405A) to Color(0xFF7A0A22), Color(0xFF3A6AF0) to Color(0xFF101C66), Color(0xFF9A4AF0) to Color(0xFF2A0A5E))

private class ScratchPlan(size: Size, d: Density) {
    val dp: Float; val card: Rect; val title: Rect; val legend: Rect; val play: Rect; val footer: Rect
    init {
        with(d) {
            dp = 1.dp.toPx(); val w = size.width; val h = size.height
            val cw = minOf(w * .94f, (h - 8 * dp) * .7f, 430 * dp); val ch = cw / .7f
            card = Rect(w / 2 - cw / 2, (h - ch) / 2, w / 2 + cw / 2, (h + ch) / 2)
            title = Rect(card.left, card.top, card.right, card.top + ch * .14f)
            legend = Rect(card.left + cw * .06f, title.bottom, card.right - cw * .06f, title.bottom + ch * .2f)
            val ps = cw * .86f; play = Rect(card.center.x - ps / 2, legend.bottom + ch * .02f, card.center.x + ps / 2, legend.bottom + ch * .02f + minOf(ps, ch * .52f))
            footer = Rect(card.left, play.bottom, card.right, card.bottom)
        }
    }
    fun spot(i: Int): Rect { val g = play.width * .035f; val cw = (play.width - 2 * g) / 3; val chh = (play.height - 2 * g) / 3; val x = play.left + (i % 3) * (cw + g); val y = play.top + (i / 3) * (chh + g); return Rect(x, y, x + cw, y + chh) }
}

@Composable
private fun ScratchTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<ScratchState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.chips >= 0 && it.design in 0..3 && (it.card == null || it.card.symbols.size == 9) }
    var now by remember(session) { mutableStateOf(saved ?: Scratch.new(level, endless, Random.nextLong())) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer(160); val sparks = remember(session) { Sparks() }
    val g = Scratch.GRID
    val mask = remember(session) { BooleanArray(g * g).also { m -> now.card?.mask?.forEachIndexed { i, ch -> if (i < m.size) m[i] = ch == '1' } } }
    var maskTick by remember(session) { mutableStateOf(0) }
    val fade = remember(session) { Animatable(1f) }; val deal = remember(session) { Animatable(1f) }
    var odds by remember(session) { mutableStateOf(false) }; var cheer by remember(session) { mutableStateOf<String?>(null) }; var party by remember(session) { mutableStateOf(false) }
    var plan by remember(session) { mutableStateOf<ScratchPlan?>(null) }; val goal = Scratch.goal(level)
    val clock by rememberChanceClock(party || fade.isRunning || deal.isRunning)
    var lastSound by remember(session) { mutableStateOf(0L) }; var lastDust by remember(session) { mutableStateOf(0L) }
    val first = remember(session) { now.cards }; val doneAtOpen = remember(session) { now.card?.done != false }

    fun buy() {
        if (Scratch.busy(now) || finished) return
        val lent = now.loans; val next = Scratch.buy(now); if (next.loans > lent) store.showToast("The house lends you ${ChanceBank.LOAN} more chips.")
        mask.fill(false); maskTick++; now = next; odds = false; party = false; cheer = null
        store.playCardRiffle(); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        scope.launch { fade.snapTo(1f); deal.snapTo(0f); deal.animateTo(1f, tween(420)) }
    }
    fun revealAll() {
        if (!Scratch.busy(now)) return
        store.playClip("chance_scratch_2.wav", 0, .5f)
        scope.launch { fade.animateTo(0f, tween(450)); now = Scratch.revealAll(now); mask.fill(true); maskTick++; fade.snapTo(1f) }
    }
    /** Scratches round [at]: clears the foil under the coin and opens a spot once most of it is gone. */
    fun scratch(at: Offset, p: ScratchPlan) {
        val c = now.card ?: return; if (c.done) return
        val sq = p.play.width / g; val r = p.play.width / 3 * .2f; var any = false
        val x0 = ((at.x - r - p.play.left) / sq).toInt().coerceIn(0, g - 1); val x1 = ((at.x + r - p.play.left) / sq).toInt().coerceIn(0, g - 1)
        val y0 = ((at.y - r - p.play.top) / (p.play.height / g)).toInt().coerceIn(0, g - 1); val y1 = ((at.y + r - p.play.top) / (p.play.height / g)).toInt().coerceIn(0, g - 1)
        for (y in y0..y1) for (x in x0..x1) { val cx = p.play.left + (x + .5f) * sq; val cy = p.play.top + (y + .5f) * p.play.height / g; if ((Offset(cx, cy) - at).getDistance() <= r && !mask[y * g + x]) { mask[y * g + x] = true; any = true } }
        if (!any) return
        maskTick++
        val ms = ScratchMark.elapsedNow().inWholeMilliseconds
        if (ms - lastSound > 110) { lastSound = ms; store.playClip("chance_scratch_${(ms / 110 % 3) + 1}.wav", 0, .32f) }
        if (ms - lastDust > 45) { lastDust = ms; sparks.burst(at, Color(0xFFD8DCE4), sq * 1.6f, 3, .35f) }
        // A spot opens once more than half its foil is off.
        var s = now
        for (i in 0..8) if (!c.open[i]) {
            val box = p.spot(i); var n = 0; var off = 0
            for (y in 0 until g) for (x in 0 until g) { val cx = p.play.left + (x + .5f) * sq; val cy = p.play.top + (y + .5f) * p.play.height / g; if (box.contains(Offset(cx, cy))) { n++; if (mask[y * g + x]) off++ } }
            if (n > 0 && off * 100 / n >= 55) {
                s = Scratch.reveal(s, i)
                for (y in 0 until g) for (x in 0 until g) { val cx = p.play.left + (x + .5f) * sq; val cy = p.play.top + (y + .5f) * p.play.height / g; if (box.contains(Offset(cx, cy))) mask[y * g + x] = true }
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
        }
        if (s !== now) now = s
    }

    // A finished card: three alike light up and pay; otherwise a gentle shrug. The level ends once the chips reach the goal.
    val done = now.card?.done == true
    LaunchedEffect(session, now.cards, done) {
        // Only a card finished on this visit celebrates; one that was already done when the game opened stays quiet.
        val c = now.card ?: return@LaunchedEffect
        if (!done || finished || (now.cards == first && doneAtOpen)) return@LaunchedEffect
        if (endless) store.updateVaultBestScore(game, now.best)
        if (c.prize > 0) {
            party = true; val big = c.tier >= 3
            store.playClip("coins_in.wav", 0, if (big) .6f else .4f); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            plan?.let { p -> Scratch.winners(c).forEach { sparks.burst(p.spot(it).center, ScratchGold, p.spot(it).width * .25f, if (big) 14 else 7, 1f) } }
            cheer = if (big) "Big win! ${grouped(c.prize)}" else "You won ${grouped(c.prize)}"
            if (big) store.playClip("glass_clink_chime.wav", 0, .5f)
            repeat(3) { tablePause(90); store.playClip("marimba_win_note.wav", it * 4, .3f) }
            tablePause(1500); cheer = null; tablePause(600); party = false
        } else { store.playClip("marimba_win_note.wav", -5, .2f); cheer = "No match this time"; tablePause(1200); cheer = null }
        if (Scratch.reached(now)) { tablePause(400); finished = true; store.recordVaultWin(game, now.chips, "${grouped(goal)} chips!", Scratch.stars(now)) }
    }

    val busy = Scratch.busy(now)
    CardRoom(
        top = { m, wide -> SlimGoal(m, if (endless) "Endless · best ${grouped(now.best)}" else "Level $level · reach ${grouped(goal)}", if (endless) null else (now.chips.toFloat() / goal).coerceIn(0f, 1f), listOf("chips" to grouped(now.chips), "best win" to grouped(now.biggest)), wide) },
        tools = { m, wide ->
            Column(m, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ChanceBetBar(Scratch.Prices[now.design], !busy && now.design > 0, !busy && now.design < 3, { store.playChipClink(); now = Scratch.pick(now, now.design - 1); odds = false }, { store.playChipClink(); now = Scratch.pick(now, now.design + 1); odds = false },
                    if (busy) "Reveal all" else "Buy card", finished, { if (busy) revealAll() else buy() }, wide, label = "Card")
                val info: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.Info, "Odds", active = odds) { odds = !odds; store.playTap() } }
                val mode: @Composable (Modifier) -> Unit = { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !busy) }
                ToolGrid(Modifier.fillMaxWidth(), false, info, mode)
            }
        }
    ) { _ ->
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val area = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat()); val density = LocalDensity.current; val here = remember(area, density) { ScratchPlan(area, density) }
            SideEffect { plan = here }
            val icon = (here.spot(0).height * .8f).roundToInt().coerceAtLeast(8)
            val sprites = remember(icon, density) { ChanceSprites(icon, icon, density, 15) { scratchSymbolAt(it, center, size.minDimension, ink) } }
            LaunchedEffect(sprites) { var more = true; while (more) withFrameNanos { more = sprites.warm() } }
            val card = now.card; val design = card?.design ?: now.design
            // The card and what is printed under the foil.
            Canvas(Modifier.fillMaxSize().semantics { contentDescription = scratchWords(now) }) {
                val k = deal.value
                withTransform({ translate(0f, (1 - k) * here.card.height * .25f); scale(.9f + .1f * k, .9f + .1f * k, here.card.center) }) {
                    scratchCardFace(here, design, ink, sprites)
                    if (card != null) {
                        val win = if (card.done) Scratch.winners(card).toSet() else emptySet()
                        for (i in 0..8) { val r = here.spot(i); scratchSpot(r, here.dp, i in win, clock); chanceImage(sprites.sharp(ScratchSets[card.design][card.symbols[i]]), Rect(r.center.x - icon / 2f, r.center.y - icon / 2f, r.center.x + icon / 2f, r.center.y + icon / 2f)) }
                    } else for (i in 0..8) scratchSpot(here.spot(i), here.dp, false, 0f)
                }
            }
            // The foil, in a layer of its own so scratching can rub holes through it.
            Canvas(Modifier.fillMaxSize().graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen).pointerInput(here) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    if (odds) { odds = false; return@awaitEachGesture }
                    if (!Scratch.busy(now) || !here.play.inflate(8 * here.dp).contains(down.position)) return@awaitEachGesture
                    var last = down.position; scratch(last, here)
                    while (true) {
                        val e = awaitPointerEvent(); val ch = e.changes.firstOrNull() ?: break
                        if (!ch.pressed) break
                        val to = ch.position; val steps = ((to - last).getDistance() / (here.play.width / 30f)).toInt().coerceIn(1, 20)
                        for (s in 1..steps) scratch(last + (to - last) * (s / steps.toFloat()), here)
                        last = to; if (ch.positionChange() != Offset.Zero) ch.consume()
                    }
                    now = Scratch.scratched(now, String(CharArray(g * g) { if (mask[it]) '1' else '0' }))
                }
            }) {
                maskTick
                val c = now.card
                val k = deal.value
                withTransform({ translate(0f, (1 - k) * here.card.height * .25f); scale(.9f + .1f * k, .9f + .1f * k, here.card.center) }) {
                    if (c == null || !c.done) {
                        for (i in 0..8) if (c == null || !c.open[i]) scratchFoil(here.spot(i), design, here.dp, fade.value, ink)
                        val sq = here.play.width / g; val sh = here.play.height / g
                        for (y in 0 until g) for (x in 0 until g) if (mask[y * g + x]) drawCircle(Color.Black, sq * .78f, Offset(here.play.left + (x + .5f) * sq, here.play.top + (y + .5f) * sh), blendMode = BlendMode.Clear)
                    }
                }
                if (odds) scratchOdds(here, now.design, ink)
            }
            SparkLayer(sparks, Modifier.fillMaxSize())
            Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
        }
    }

    LaunchedEffect(session) { if (Scratch.reached(now) && !finished && now.cards == first) { finished = true; store.recordVaultWin(game, now.chips, "${grouped(goal)} chips!", Scratch.stars(now)) } }
}

private val ScratchMark = kotlin.time.TimeSource.Monotonic.markNow()

private fun scratchWords(s: ScratchState) = buildString {
    append("Scratch cards. ${s.chips} chips. ${Scratch.Names[s.design]} card, ${Scratch.Prices[s.design]} chips. ")
    val c = s.card ?: return@buildString
    if (!c.done) append("${c.open.count { it }} of 9 spots uncovered.") else append(if (c.prize > 0) "Three alike: won ${c.prize}." else "No match.")
}

// ==================== THE CARD ====================

private fun DrawScope.scratchCardFace(p: ScratchPlan, design: Int, ink: TextMeasurer, sprites: ChanceSprites) {
    val c = p.card; val round = c.width * .05f; val (light, deep) = ScratchPaint[design]
    drawRoundRect(Color.Black.copy(alpha = .25f), c.topLeft + Offset(0f, 6 * p.dp), c.size, CornerRadius(round))
    drawRoundRect(Brush.linearGradient(listOf(lerp(light, Color.White, .15f), light, deep), c.topLeft, Offset(c.right, c.bottom)), c.topLeft, c.size, CornerRadius(round))
    clipRect(c.left, c.top, c.right, c.bottom) { scratchPattern(c, design, p.dp) }
    // A printed gold border, with a perforated tear-off edge at the top.
    drawRoundRect(ScratchGold, c.topLeft + Offset(6 * p.dp, 6 * p.dp), Size(c.width - 12 * p.dp, c.height - 12 * p.dp), CornerRadius(round * .8f), style = Stroke(2.5f * p.dp))
    var x = c.left + round; while (x < c.right - round) { drawCircle(Color.Black.copy(alpha = .18f), 1.8f * p.dp, Offset(x, c.top + 3.5f * p.dp)); x += 8 * p.dp }
    val t = p.title; val cap = minOf(t.height * .46f, t.width * .9f / (Scratch.Names[design].length * .6f))
    chanceSign(Scratch.Names[design], Offset(t.center.x, t.center.y + t.height * .08f), cap, ink, Brush.verticalGradient(listOf(Color(0xFFFFFBE0), ScratchGold, Color(0xFFE5900F)), t.center.y - cap / 2, t.center.y + cap / 2), lerp(light, Color.White, .4f))
    // The prize table: six symbols and what three of each pay.
    val l = p.legend; val price = Scratch.Prices[design]
    drawRoundRect(Color.Black.copy(alpha = .22f), l.topLeft, l.size, CornerRadius(12 * p.dp))
    val cw = l.width / 3; val chh = l.height / 2
    for (k in 0..5) {
        val box = Rect(l.left + (k % 3) * cw, l.top + (k / 3) * chh, l.left + (k % 3 + 1) * cw, l.top + (k / 3 + 1) * chh).deflate(3 * p.dp)
        drawRoundRect(Look.Cream.copy(alpha = .95f), box.topLeft, box.size, CornerRadius(9 * p.dp))
        val s = minOf(box.height * .78f, box.width * .36f)
        chanceImage(sprites.sharp(ScratchSets[design][k]), Rect(box.left + 4 * p.dp, box.center.y - s / 2, box.left + 4 * p.dp + s, box.center.y + s / 2))
        val txt = grouped(price * Scratch.Tiers[k]); val fs = (box.height * .4f).coerceIn(13 * p.dp, 18 * p.dp)
        val m = ink.measure(txt, TextStyle(Look.Ink, fontSize = (fs / density).sp / fontScale, fontWeight = FontWeight.Black))
        val room = box.right - (box.left + s + 8 * p.dp) - 4 * p.dp; val f = minOf(1f, room / m.size.width); val at = Offset(box.right - 6 * p.dp - m.size.width * f, box.center.y - m.size.height * f / 2)
        withTransform({ scale(f, f, at) }) { drawText(m, topLeft = at) }
    }
    // The play area's bed.
    drawRoundRect(Color.Black.copy(alpha = .28f), p.play.topLeft - Offset(5 * p.dp, 5 * p.dp), Size(p.play.width + 10 * p.dp, p.play.height + 10 * p.dp), CornerRadius(14 * p.dp))
    val f = p.footer; val fm = ink.measure("Match three to win", TextStyle(Color.White, fontSize = ((f.height * .32f).coerceIn(13 * p.dp, 18 * p.dp) / density).sp / fontScale, fontWeight = FontWeight.Black))
    drawText(fm, topLeft = Offset(f.center.x - fm.size.width / 2f, (f.top + f.bottom - 8 * p.dp) / 2f - fm.size.height / 2f + 2 * p.dp))
}

private fun DrawScope.scratchPattern(c: Rect, design: Int, dp: Float) {
    val tint = Color.White.copy(alpha = .08f)
    when (design) {
        0 -> { var k = 0; var y = c.top; while (y < c.bottom) { var x = c.left + (if (k % 2 == 0) 0f else 22 * dp); while (x < c.right) { scratchClover(Offset(x, y), 14 * dp, tint); x += 44 * dp }; y += 34 * dp; k++ } }
        1 -> { var x = c.left - c.height; while (x < c.right) { drawLine(tint, Offset(x, c.bottom), Offset(x + c.height, c.top), 10 * dp); x += 30 * dp } }
        2 -> { var y = c.top; var k = 0; while (y < c.bottom) { var x = c.left + (k % 2) * 20 * dp; while (x < c.right) { val t = Path().apply { moveTo(x, y); lineTo(x + 20 * dp, y + 34 * dp); lineTo(x - 20 * dp, y + 34 * dp); close() }; drawPath(t, tint, style = Stroke(dp)); x += 40 * dp }; y += 34 * dp; k++ } }
        else -> { val r = Random(design); repeat(70) { val at = Offset(c.left + r.nextFloat() * c.width, c.top + r.nextFloat() * c.height); drawCircle(Color.White.copy(alpha = .1f + r.nextFloat() * .25f), (1 + r.nextFloat() * 2) * dp, at) } }
    }
}

/** A spot's paper bed; it glows gold if it is one of the three that won. */
private fun DrawScope.scratchSpot(r: Rect, dp: Float, won: Boolean, t: Float) {
    val round = r.width * .12f
    if (won) drawRoundRect(com.topgames.ui.SafeBrush.radialGradient(listOf(ScratchGold.copy(alpha = .8f), Color.Transparent), r.center, r.width * .8f), r.topLeft - Offset(r.width * .15f, r.height * .15f), Size(r.width * 1.3f, r.height * 1.3f), CornerRadius(round))
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFFFFDF4), Color(0xFFF0E8D4)), r.top, r.bottom), r.topLeft, r.size, CornerRadius(round))
    if (won) drawRoundRect(ScratchGold, r.topLeft, r.size, CornerRadius(round), style = Stroke((3.5f + 1.5f * sin(t * 7f)) * dp))
}

/** The silver foil over one spot, stamped with a little design. */
private fun DrawScope.scratchFoil(r: Rect, design: Int, dp: Float, alpha: Float, ink: TextMeasurer) {
    val round = r.width * .12f
    drawRoundRect(Brush.linearGradient(listOf(Color(0xFFE8ECF2), Color(0xFFA8B0BC), Color(0xFFF4F6FA), Color(0xFF8E96A2), Color(0xFFD8DCE4)), r.topLeft, Offset(r.right, r.bottom)), r.topLeft, r.size, CornerRadius(round), alpha = alpha)
    // Fine diagonal grain, then a stamp in the middle.
    clipRect(r.left, r.top, r.right, r.bottom) { var x = r.left - r.height; while (x < r.right) { drawLine(Color.White.copy(alpha = .22f * alpha), Offset(x, r.bottom), Offset(x + r.height, r.top), dp * .8f); x += 5 * dp } }
    val c = r.center; val s = r.width * .24f; val stamp = Color(0xFF7A828E).copy(alpha = .5f * alpha)
    when (design) { 0 -> scratchClover(c, s, stamp); 1 -> drawCircle(stamp, s * .7f, c, style = Stroke(s * .2f)); 2 -> rotate(45f, c) { drawRect(stamp, c - Offset(s * .6f, s * .6f), Size(s * 1.2f, s * 1.2f), style = Stroke(s * .2f)) }; else -> scratchStarShape(c, s, stamp) }
    drawRoundRect(Color.White.copy(alpha = .6f * alpha), r.topLeft, r.size, CornerRadius(round), style = Stroke(dp))
}

/** The odds, over the card: one line for each prize, and the return. */
private fun DrawScope.scratchOdds(p: ScratchPlan, design: Int, ink: TextMeasurer) {
    val r = p.card.deflate(p.card.width * .06f).let { Rect(it.left, p.legend.top, it.right, p.footer.bottom - 10 * p.dp) }
    drawRoundRect(Color.Black.copy(alpha = .3f), r.topLeft + Offset(0f, 4 * p.dp), r.size, CornerRadius(16 * p.dp))
    drawRoundRect(Look.Cream, r.topLeft, r.size, CornerRadius(16 * p.dp))
    val price = Scratch.Prices[design]; val rows = 9; val h = r.height / rows; val cap = (h * .38f).coerceIn(13 * p.dp, 17 * p.dp)
    fun line(i: Int, left: String, right: String, bold: Boolean = false) {
        val y = r.top + (i + .5f) * h; val w = if (bold) FontWeight.Black else FontWeight.Bold
        sideWords(left, Offset(r.left + 16 * p.dp, y), cap, Look.Ink, ink, weight = w); sideWords(right, Offset(r.right - 16 * p.dp, y), cap, Look.Ink, ink, right = true, weight = w)
    }
    line(0, "Three alike pay", "Chance", true)
    for (k in 5 downTo 0) { val n = 3000.0 / Scratch.Odds[k]; line(6 - k, grouped(price * Scratch.Tiers[k]) + " chips", "1 in " + (if (n >= 10) "${n.roundToInt()}" else "${(n * 10).roundToInt() / 10.0}")) }
    line(7, "Any prize", "1 in ${(10 / Scratch.winChance).roundToInt() / 10.0}", true)
    line(8, "Pays back", "97 in 100", true)
}

// ==================== SYMBOLS ====================

/** Picture [id]: fruit and gems shared with the slot machines, and a clover, a horseshoe and a coin of its own. */
internal fun DrawScope.scratchSymbolAt(id: Int, c: Offset, s: Float, ink: TextMeasurer) {
    when (id) {
        0 -> luckyCherries(c, s * .9f)
        1 -> fiveSymbolAt(FiveReel.LEMON, c, s, ink); 2 -> fiveSymbolAt(FiveReel.PLUM, c, s, ink); 3 -> fiveSymbolAt(FiveReel.MELON, c, s, ink)
        4 -> fiveSymbolAt(FiveReel.EMERALD, c, s, ink); 5 -> fiveSymbolAt(FiveReel.SAPPHIRE, c, s, ink); 6 -> fiveSymbolAt(FiveReel.RUBY, c, s, ink); 7 -> fiveSymbolAt(FiveReel.DIAMOND, c, s, ink)
        8 -> luckySymbolAt(LuckySlots.BELL, c, s, ink); 9 -> luckySymbolAt(LuckySlots.SEVEN, c, s, ink); 10 -> luckySymbolAt(LuckySlots.STAR, c, s, ink)
        11 -> fiveSymbolAt(FiveReel.STAR, c, s, ink)
        12 -> { drawOval(Color.Black.copy(alpha = .15f), Offset(c.x - s * .25f, c.y + s * .36f), Size(s * .5f, s * .08f)); scratchClover(c, s * .4f, null) }
        13 -> scratchHorseshoe(c, s)
        else -> scratchCoin(c, s)
    }
}

/** A four-leaf clover [s] across each leaf pair; [flat] draws it in one colour (for patterns and stamps). */
private fun DrawScope.scratchClover(c: Offset, s: Float, flat: Color?) {
    if (flat == null) drawLine(Color(0xFF2E7A2A), c, c + Offset(s * .35f, s * 1.05f), s * .12f, StrokeCap.Round) else drawLine(flat, c, c + Offset(s * .3f, s * .9f), s * .12f, StrokeCap.Round)
    for (k in 0 until 4) {
        val a = k * 90f + 45f; val lc = polar(c, a, s * .45f)
        rotate(a + 90f, lc) {
            val leaf = Path().apply { moveTo(lc.x, lc.y + s * .42f); cubicTo(lc.x - s * .62f, lc.y - s * .05f, lc.x - s * .28f, lc.y - s * .55f, lc.x, lc.y - s * .2f); cubicTo(lc.x + s * .28f, lc.y - s * .55f, lc.x + s * .62f, lc.y - s * .05f, lc.x, lc.y + s * .42f); close() }
            if (flat != null) drawPath(leaf, flat) else {
                drawPath(leaf, com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF9CF27A), Color(0xFF3AB04A), Color(0xFF16702A)), lc - Offset(0f, s * .15f), s * .7f))
                drawLine(Color(0xFFCFFFB8).copy(alpha = .6f), lc + Offset(0f, s * .35f), lc - Offset(0f, s * .1f), s * .04f, StrokeCap.Round)
            }
        }
    }
    if (flat == null) drawCircle(Color(0xFF16702A), s * .1f, c)
}

private fun DrawScope.scratchHorseshoe(c: Offset, s: Float) {
    val r = s * .3f; val o = c + Offset(0f, -s * .02f); val w = s * .13f
    drawOval(Color.Black.copy(alpha = .15f), Offset(o.x - s * .3f, o.y + s * .38f), Size(s * .6f, s * .08f))
    val shoe = Path().apply { arcTo(Rect(o.x - r, o.y - r, o.x + r, o.y + r), 118f, 304f, false) }
    drawPath(shoe, Color(0xFF6A4A10), style = Stroke(w * 1.25f, cap = StrokeCap.Round))
    drawPath(shoe, Brush.linearGradient(listOf(Color(0xFFFFF1A8), Color(0xFFE0A020), Color(0xFFFFE27A), Color(0xFFB07010)), o - Offset(r, r), o + Offset(r, r)), style = Stroke(w, cap = StrokeCap.Round))
    for (k in 0 until 6) { val a = 150f + k * 48f; drawCircle(Color(0xFF6A4A10), w * .16f, polar(o, a, r)) }
    for (x in listOf(-1f, 1f)) drawRoundRect(Color(0xFFB07010), Offset(o.x + x * r * .47f - w * .6f, o.y + r * .86f), Size(w * 1.2f, w * .45f), CornerRadius(w * .2f))
}

private fun DrawScope.scratchCoin(c: Offset, s: Float) {
    val r = s * .36f
    drawOval(Color.Black.copy(alpha = .15f), Offset(c.x - r * .9f, c.y + r * .95f), Size(r * 1.8f, r * .25f))
    drawCircle(Color(0xFF9A6A08), r, c + Offset(0f, r * .08f))
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFF4B8), Color(0xFFFFC83A), Color(0xFFC88A10)), c - Offset(r * .35f, r * .4f), r * 1.4f), r, c)
    drawCircle(Color(0xFFB07810), r * .8f, c, style = Stroke(r * .07f))
    scratchStarShape(c, r * .5f, Color(0xFFD8960E))
    drawArc(Color.White.copy(alpha = .55f), 200f, 60f, false, c - Offset(r * .7f, r * .7f), Size(r * 1.4f, r * 1.4f), style = Stroke(r * .08f, cap = StrokeCap.Round))
}

private fun DrawScope.scratchStarShape(c: Offset, r: Float, colour: Color) {
    val path = Path().apply { for (k in 0 until 10) { val a = -PI.toFloat() / 2 + k * PI.toFloat() / 5; val d = if (k % 2 == 0) r else r * .45f; val q = Offset(c.x + cos(a) * d, c.y + sin(a) * d); if (k == 0) moveTo(q.x, q.y) else lineTo(q.x, q.y) }; close() }
    drawPath(path, colour)
}

// ==================== GUIDE AND COVER ====================

private fun scratchEase(t: Float, a: Float, b: Float): Float { val u = ((t - a) / (b - a)).coerceIn(0f, 1f); return u * u * (3 - 2 * u) }

/** A small card drawn directly: [cover] says how much foil is left on each spot (0 gone .. 1 whole). */
private fun DrawScope.scratchMini(box: Rect, design: Int, symbols: List<Int>, cover: (Int) -> Float, win: Set<Int>, ink: TextMeasurer, t: Float) {
    val round = box.width * .06f; val (light, deep) = ScratchPaint[design]
    drawRoundRect(Color.Black.copy(alpha = .25f), box.topLeft + Offset(0f, box.width * .02f), box.size, CornerRadius(round))
    drawRoundRect(Brush.linearGradient(listOf(lerp(light, Color.White, .15f), light, deep), box.topLeft, Offset(box.right, box.bottom)), box.topLeft, box.size, CornerRadius(round))
    clipRect(box.left, box.top, box.right, box.bottom) { scratchPattern(box, design, box.width / 300f) }
    drawRoundRect(ScratchGold, box.topLeft + Offset(box.width * .03f, box.width * .03f), Size(box.width * .94f, box.height - box.width * .06f), CornerRadius(round * .8f), style = Stroke(box.width * .01f))
    val th = box.height * .16f; val cap = minOf(th * .5f, box.width * .9f / (Scratch.Names[design].length * .6f))
    chanceSign(Scratch.Names[design], Offset(box.center.x, box.top + th * .6f), cap, ink, Brush.verticalGradient(listOf(Color(0xFFFFFBE0), ScratchGold)), lerp(light, Color.White, .4f))
    val play = Rect(box.left + box.width * .08f, box.top + th + box.height * .04f, box.right - box.width * .08f, box.bottom - box.height * .08f)
    val g = play.width * .04f; val cw = (play.width - 2 * g) / 3; val chh = (play.height - 2 * g) / 3
    for (i in 0..8) {
        val x = play.left + (i % 3) * (cw + g); val y = play.top + (i / 3) * (chh + g); val r = Rect(x, y, x + cw, y + chh)
        scratchSpot(r, box.width / 300f, i in win, t)
        scratchSymbolAt(ScratchSets[design][symbols[i]], r.center, minOf(r.width, r.height) * .82f, ink)
        val left = cover(i); if (left > .01f) scratchFoil(r, design, box.width / 300f, left, ink)
    }
}

private val ScratchGuideCard = listOf(4, 1, 2, 4, 0, 3, 5, 4, 1)

internal val ScratchGuide = listOf(
    GuidePage("Pick a card", "Four designs from 10 to 100 chips. Dearer cards pay more.", 3.2f) { t, ink ->
        val u = size.minDimension; val w = u * .34f; val h = w * 1.4f
        for (d in 0..3) { val k = scratchEase(t, .2f + d * .25f, .6f + d * .25f); val a = (d - 1.5f) * 12f * k; val c = Offset(size.width / 2 + (d - 1.5f) * w * .55f * k, size.height * .55f + kotlin.math.abs(d - 1.5f) * u * .03f)
            rotate(a, c) { scratchMini(Rect(c.x - w / 2, c.y - h / 2, c.x + w / 2, c.y + h / 2), d, ScratchGuideCard, { 1f }, emptySet(), ink, t) } }
    },
    GuidePage("Scratch the foil", "Rub the silver off with your finger, or tap Reveal all to see it at once.", 3.6f) { t, ink ->
        val u = size.minDimension; val w = u * .5f; val box = Rect(size.width / 2 - w / 2, size.height * .08f, size.width / 2 + w / 2, size.height * .08f + w * 1.4f)
        scratchMini(box, 0, ScratchGuideCard, { i -> 1f - scratchEase(t, .3f + i * .3f, .6f + i * .3f) }, emptySet(), ink, t)
        val i = ((t - .3f) / .3f).toInt().coerceIn(0, 8); val cx = box.left + box.width * (.2f + (i % 3) * .3f); val cy = box.top + box.height * (.36f + (i / 3) * .2f)
        drawFinger(Offset(cx + sin(t * 18f) * u * .03f, cy), u * .14f, 1f - scratchEase(t, 3f, 3.3f), pressed = true)
    },
    GuidePage("Three alike win", "Find three of one symbol and win the prize shown for it at the top of the card.", 3.2f) { t, ink ->
        val u = size.minDimension; val w = u * .5f; val box = Rect(size.width / 2 - w / 2, size.height * .08f, size.width / 2 + w / 2, size.height * .08f + w * 1.4f)
        scratchMini(box, 0, ScratchGuideCard, { 0f }, if (t > .8f) setOf(0, 3, 7) else emptySet(), ink, t)
    },
    GuidePage("Fair odds", "About one card in three wins something. Over time they pay back 97 of every 100 chips.", 3.4f) { t, ink ->
        val u = size.minDimension
        for (i in 0..5) { val k = scratchEase(t, .2f + i * .2f, .6f + i * .2f); drawChipPile(Offset(size.width * (.2f + (i % 3) * .3f), size.height * (.58f + (i / 3) * .22f) - (1f - k) * u * .2f), u * .07f, listOf(10, 25, 100, 50, 25, 10)[i], ink, 3 + i % 3) }
        chanceSign("97 in 100", Offset(size.width / 2, size.height * .24f), u * .13f, ink, Brush.verticalGradient(listOf(Color(0xFFFFFBE0), Color(0xFFFFB02E))), Color(0xFF6CE0A0))
    }
)

/** The cover: a clover card half scratched, three clovers showing. */
internal fun DrawScope.scratchCover(ink: TextMeasurer) {
    val u = minOf(size.width, size.height); val w = u * .6f; val h = w * 1.4f
    drawWinGlow(center, u * .55f, .5f, ScratchGold)
    rotate(-6f, center) { scratchMini(Rect(center.x - w / 2, center.y - h / 2, center.x + w / 2, center.y + h / 2), 0, ScratchGuideCard, { i -> if (i in setOf(0, 3, 7, 1)) 0f else 1f }, setOf(0, 3, 7), ink, .2f) }
}
