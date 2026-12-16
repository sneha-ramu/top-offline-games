package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backspace
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

@Composable
internal fun DragonTigerGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { DuelTable(game, state, store, endless) }
}

private val Jade = Color(0xFF2FB38A)
private val Amber = Color(0xFFF08A24)
private val Gold3 = Color(0xFFFFD36A)
private val DuelColours = listOf(Color(0xFF1F9C78), Color(0xFFE07A1F), Color(0xFF7B5BD6))

private class DuelPlan(val size: Size, d: Density, val wide: Boolean) {
    val road: Rect; val beast: Float; val cw: Int; val ch: Float; val spots: List<Rect>; val shoe: Offset; val bead: Float; val dp: Float; val stage: Rect
    init {
        with(d) {
            dp = 1.dp.toPx(); val pad = 16.dp.toPx(); val w = size.width; val h = size.height
            bead = minOf(8.dp.toPx(), h * .02f).coerceAtLeast(5.5f.dp.toPx())
            road = Rect(pad, pad, w - pad, pad + bead * 12 + 10.dp.toPx())
            val flat = h < w * 1.05f; val spotH = if (flat) minOf(h * .2f, 76.dp.toPx()) else minOf(maxOf(h * .22f, 118.dp.toPx()), 140.dp.toPx(), h * .3f); val spotTop = h - pad - spotH
            stage = Rect(pad, road.bottom + 6.dp.toPx(), w - pad, spotTop - 6.dp.toPx())
            beast = minOf(stage.width * .13f, stage.height * .2f)
            cw = minOf(stage.width * .17f, stage.height * .40f / CARD_RATIO, 100.dp.toPx()).toInt().coerceAtLeast(24); ch = cw * CARD_RATIO
            val half = (w - 2 * pad - 10.dp.toPx()) / 2; val tieW = minOf(half * .8f, 140.dp.toPx())
            val g = 8.dp.toPx(); spots = if (flat) listOf(Rect(pad, spotTop, w * .38f - g / 2, h - pad), Rect(w * .62f + g / 2, spotTop, w - pad, h - pad), Rect(w * .38f + g / 2, spotTop, w * .62f - g / 2, h - pad))
            else listOf(Rect(pad, spotTop + spotH * .40f, pad + half, h - pad), Rect(w - pad - half, spotTop + spotH * .40f, w - pad, h - pad), Rect(w / 2 - tieW / 2, spotTop, w / 2 + tieW / 2, spotTop + spotH * .36f))
            shoe = Offset(w / 2, stage.top + 4.dp.toPx())
        }
    }
    fun beastAt(who: Int) = Offset(if (who == 0) stage.left + stage.width * .25f else stage.right - stage.width * .25f, stage.top + beast * 1.5f)
    fun card(who: Int) = Offset((if (who == 0) stage.left + stage.width * .19f else stage.right - stage.width * .19f) - cw / 2f, stage.bottom - ch - 4 * dp)
}

@Composable
private fun DuelTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<DragonTigerState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.chips >= 0 && !DragonTiger.reached(it) }
    var now by remember(session) { mutableStateOf(saved ?: DragonTiger.new(level, endless, Random.nextLong())) }
    var view by remember(session) { mutableStateOf(now) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer(120); val sparks = remember(session) { Sparks() }
    val come = remember(session) { List(2) { Animatable(if (now.dealt) 1f else 0f) } }; val turn = remember(session) { List(2) { Animatable(if (now.dealt) 1f else 0f) } }
    val roar = remember(session) { List(2) { i -> Animatable(if (!now.dealt) 0f else if (now.winner == i || now.winner == DragonTiger.TIE) 1f else -1f) } }
    var busy by remember(session) { mutableStateOf(false) }; var plan by remember(session) { mutableStateOf<DuelPlan?>(null) }; val goal = DragonTiger.goal(level)

    fun reset() { scope.launch { for (i in 0..1) { come[i].snapTo(0f); turn[i].snapTo(0f); roar[i].snapTo(0f) } } }
    fun deal() {
        if (busy || finished || !DragonTiger.canDeal(now)) return
        val next = DragonTiger.deal(now); now = next; busy = true; store.playChipClink(); if (next.shuffled) store.playCardRiffle()
        scope.launch {
            for (i in 0..1) { come[i].snapTo(0f); turn[i].snapTo(0f); roar[i].snapTo(0f) }
            for (i in 0..1) { store.playCardSlide(); launch { come[i].animateTo(1f, tween(320, easing = FastOutSlowInEasing)) }; tablePause(200) }
            tablePause(300)
            for (i in 0..1) { store.playCardSnap(); turn[i].animateTo(1f, tween(300)); tablePause(260) }
            tablePause(150); view = next; busy = false
        }
    }
    fun place(spot: Int) { if (busy || finished) return; val lent = now.loans; val next = DragonTiger.place(now, spot); if (next.loans > lent) store.showToast("The house lends you ${DragonTiger.LOAN} more chips."); if (next.bets != now.bets) { store.playChipClink(); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }; if (now.dealt) reset(); now = next; view = next }

    LaunchedEffect(session, view.hands, view.dealt) {
        val s = view; val p = plan ?: return@LaunchedEffect; if (!s.dealt || finished) return@LaunchedEffect
        if (endless) store.updateVaultBestScore(game, s.best)
        // The winner roars; on a tie both do.
        for (i in 0..1) if (s.winner == i || s.winner == DragonTiger.TIE) launch { roar[i].animateTo(1f, spring(dampingRatio = .45f, stiffness = 220f)) } else launch { roar[i].animateTo(-1f, tween(400)) }
        store.playClip("marimba_win_note.wav", if (s.winner == DragonTiger.TIE) 9 else 3 + s.winner * 2, if (s.won > s.staked) .45f else .25f)
        val home = Offset(p.size.width / 2, p.size.height + 40 * p.dp)
        for (spot in 0..2) { val bet = s.last[spot]; if (bet == 0) continue; val back = DragonTiger.back(spot, bet, s.winner); val at = p.spots[spot].center
            if (back == 0) for (k in 0..2) sparks.fly(at, p.shoe, .45f, k * .05f, .15f) { q, _ -> drawChipPile(q, p.cw * .2f, bet, ink, 1) }
            else for (k in 0..3) sparks.fly(at, home, .5f, .15f + k * .06f, -.1f, { if (k == 0) store.playChipClink() }) { q, _ -> drawChipPile(q, p.cw * .2f, back, ink, 1) } }
        if (s.won > s.staked) { haptic.performHapticFeedback(HapticFeedbackType.LongPress); sparks.burst(p.spots[s.winner].center, Gold3, p.cw * .7f, 12, 1f) }
        if (s.winner < 2) sparks.burst(p.beastAt(s.winner), Gold3, p.beast * 1.3f, 10, .8f)
        if (DragonTiger.reached(s)) { tablePause(900); finished = true; store.recordVaultWin(game, s.chips, "${grouped(goal)} chips!", DragonTiger.stars(s)) }
    }

    CardRoom(
        top = { m, wide -> SlimGoal(m, if (endless) "Endless · best ${grouped(view.best)}" else "Level $level · reach ${grouped(goal)}", if (endless) null else (view.chips.toFloat() / goal).coerceIn(0f, 1f), listOf("chips" to grouped(view.chips - if (now.dealt) 0 else now.bets.sum()), "on the table" to grouped(now.bets.sum())), wide) },
        tools = { m, wide ->
            Column(m, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(shape = RoundedCornerShape(22.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 6.dp) {
                    val tray: @Composable (Modifier) -> Unit = { t -> ChipTray(DragonTiger.Chips, now.chip, { true }, ink, t, if (wide) 44.dp else 48.dp) { c -> store.playChipClink(); now = DragonTiger.chip(now, c); if (!busy) view = now } }
                    val go: @Composable (Modifier) -> Unit = { t -> LookButton(if (busy) "Dealing" else "Deal", t, quiet = busy || now.bets.sum() == 0, height = 50.dp) { deal() } }
                    if (wide) Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { tray(Modifier.fillMaxWidth()); go(Modifier.fillMaxWidth()) }
                    else Row(Modifier.height(64.dp).padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) { tray(Modifier.weight(1f)); go(Modifier.width(132.dp)) }
                }
                val wipe: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.Backspace, "Clear", ready = !busy && now.bets.sum() > 0) { if (now.bets.sum() > 0) store.playChipClink(); if (now.dealt) reset(); now = DragonTiger.clear(now); view = now } }
                val again: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.Replay, "Rebet", ready = !busy && DragonTiger.canRebet(now)) { store.playChipClink(); if (now.dealt) reset(); now = DragonTiger.rebet(now); view = now } }
                val mode: @Composable (Modifier) -> Unit = { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !busy) }
                ToolGrid(Modifier.fillMaxWidth(), wide, wipe, again, mode)
            }
        }
    ) { wide ->
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val area = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat()); val density = LocalDensity.current; val here = remember(area, density, wide) { DuelPlan(area, density, wide) }
            SideEffect { plan = here }
            val art = rememberCardArt(here.cw, CardPrint.BIG, CardBack.NIGHT)
            Felt(FeltLook.LANTERN, Modifier.fillMaxSize(), FeltShape.BOX, 12.dp)
            Box(Modifier.fillMaxSize().semantics { contentDescription = duelWords(view, now) }.pointerInput(here) { detectTapGestures { p -> val s = here.spots.indexOfFirst { it.contains(p) }; if (s >= 0) place(s) } }) {
                Canvas(Modifier.fillMaxSize()) {
                    duelRoad(here, view.road, ink)
                    clouds(here)
                    val settled = view.dealt && !busy
                    drawDragon(here.beastAt(0), here.beast, roar[0].value)
                    drawTiger(here.beastAt(1), here.beast, roar[1].value)
                    for (who in 0..1) {
                        val c = if (who == 0) now.dragon else now.tiger; val slot = here.card(who)
                        drawRoundRect(Gold3.copy(alpha = .45f), slot - Offset(4 * here.dp, 4 * here.dp), Size(here.cw + 8 * here.dp, here.ch + 8 * here.dp), CornerRadius(here.cw * .14f), style = Stroke(1.5f * here.dp))
                        if (c != null && come[who].value > 0f) { val at = here.shoe + (slot - here.shoe) * come[who].value; val win = settled && (view.winner == who || view.winner == 2); if (win) drawCardGlow(art, at, .8f, Gold3)
                            drawCard(art, c, at, turn[who].value, 0f, 0f, if (settled && !win) .35f else 0f) }
                    }
                    for (spot in 0..2) duelSpot(here, spot, if (!now.dealt) now.bets[spot] else if (busy) now.last[spot] else 0, settled && view.winner == spot, ink)
                }
                if (view.dealt && !busy) {
                    val w = view.winner
                    val money = if (view.staked == 0) "" else "\n" + if (view.won > view.staked) "You win ${grouped(view.won - view.staked)}" else if (view.won == view.staked) "You break even" else "You lose ${grouped(view.staked - view.won)}"
                    TablePill(Offset(here.size.width / 2, here.stage.bottom - here.ch * .5f - if (money.isEmpty()) 0f else 12 * here.dp), (if (w == 2) "Tie" else "${DragonTiger.Names[w]} wins") + money, density, DuelColours[w], big = view.won > view.staked)
                    
                } else if (!now.dealt && now.bets.sum() == 0 && !busy) TablePill(Offset(here.size.width / 2, here.stage.bottom - here.ch * .5f), "Dragon, Tiger or Tie?", density)
            }
            SparkLayer(sparks, Modifier.fillMaxSize())
        }
    }
}

/** Soft gold cloud swirls printed in the cloth behind the beasts. */
private fun DrawScope.clouds(p: DuelPlan) {
    val c = Gold3.copy(alpha = .16f)
    for ((x, y, s) in listOf(Triple(.5f, .32f, 1.2f), Triple(.12f, .62f, .8f), Triple(.88f, .58f, .8f))) {
        val o = Offset(p.stage.left + p.stage.width * x, p.stage.top + p.stage.height * y); val r = p.beast * .5f * s
        for (k in 0..2) drawArc(c, 180f, 270f, false, o + Offset((k - 1) * r * 1.3f, if (k == 1) -r * .4f else 0f) - Offset(r, r), Size(r * 2, r * 2), style = Stroke(r * .18f, cap = StrokeCap.Round))
    }
}

/**
 * A friendly jade dragon, head [r] across. [pose] 0 is calm, 1 is a happy roar (head up, mouth open, sparks of fire), -1 is glum.
 */
internal fun DrawScope.drawDragon(c0: Offset, r: Float, pose: Float) {
    val up = pose.coerceAtLeast(0f); val down = (-pose).coerceAtLeast(0f); val c = c0 + Offset(0f, -r * .18f * up + r * .1f * down)
    val body = lerp(Jade, Color.White, .05f); val belly = Color(0xFFFFE6A0); val line = Color(0xFF14453A); val mane = Color(0xFFE5483B)
    // The coiled body behind the head.
    val coil = Path().apply { moveTo(c.x + r * .2f, c.y + r * .6f); cubicTo(c.x + r * 1.6f, c.y + r * 1.0f, c.x + r * 1.4f, c.y + r * 2.0f, c.x + r * .2f, c.y + r * 1.9f); cubicTo(c.x - r * 1.1f, c.y + r * 1.8f, c.x - r * 1.5f, c.y + r * 2.6f, c.x - r * .4f, c.y + r * 2.8f) }
    drawPath(coil, line.copy(alpha = .35f), style = Stroke(r * .78f, cap = StrokeCap.Round)); drawPath(coil, body, style = Stroke(r * .66f, cap = StrokeCap.Round)); drawPath(coil, belly.copy(alpha = .8f), style = Stroke(r * .22f, cap = StrokeCap.Round))
    for (k in 0..5) { val t = k / 5f; drawCircle(mane, r * .1f, Offset(c.x + r * (1.2f - t * 2.2f).coerceIn(-1.1f, 1.3f) * .9f, c.y + r * (1.0f + t * 1.6f) - r * .32f)) }
    // Mane spikes round the head.
    for (k in 0..6) { val a = (200f + k * 24f) * PI.toFloat() / 180f; val tip = c + Offset(cos(a) * r * 1.35f, sin(a) * r * 1.2f); val l = c + Offset(cos(a - .2f) * r * .8f, sin(a - .2f) * r * .75f); val rr = c + Offset(cos(a + .2f) * r * .8f, sin(a + .2f) * r * .75f); drawPath(Path().apply { moveTo(l.x, l.y); lineTo(tip.x, tip.y); lineTo(rr.x, rr.y); close() }, mane) }
    // Antlers.
    for (s in listOf(-1f, 1f)) { val base = c + Offset(s * r * .45f, -r * .7f); val tip = base + Offset(s * r * .35f, -r * .75f); drawLine(Color(0xFFE9C46A), base, tip, r * .16f, StrokeCap.Round); drawLine(Color(0xFFE9C46A), base + (tip - base) * .5f, base + (tip - base) * .5f + Offset(s * r * .3f, -r * .05f), r * .12f, StrokeCap.Round) }
    // Head and snout.
    drawOval(line.copy(alpha = .3f), c - Offset(r * .95f, r * .82f) + Offset(0f, r * .06f), Size(r * 1.9f, r * 1.6f))
    drawOval(com.topgames.ui.SafeBrush.radialGradient(listOf(lerp(body, Color.White, .3f), body, lerp(body, Color.Black, .2f)), c - Offset(r * .3f, r * .4f), r * 1.6f), c - Offset(r * .95f, r * .85f), Size(r * 1.9f, r * 1.6f))
    val snout = Rect(c.x - r * .62f, c.y + r * .05f, c.x + r * .62f, c.y + r * .75f + r * .2f * up)
    drawRoundRect(lerp(body, belly, .35f), snout.topLeft, snout.size, CornerRadius(r * .4f))
    for (s in listOf(-1f, 1f)) drawCircle(line, r * .07f, Offset(c.x + s * r * .2f, snout.top + r * .2f))
    if (up > .3f) { val m = Rect(c.x - r * .35f, snout.bottom - r * .38f * up, c.x + r * .35f, snout.bottom - r * .04f); drawRoundRect(Color(0xFF8E2A32), m.topLeft, m.size, CornerRadius(r * .2f)); drawOval(Color(0xFFE36A7A), Offset(m.left + m.width * .25f, m.bottom - m.height * .45f), Size(m.width * .5f, m.height * .4f))
        // Little puffs of fire.
        for (k in 0..2) { val f = Offset(c.x + (k - 1) * r * .35f, snout.bottom + r * (.25f + .2f * k % 2) * up); drawCircle(Color(0xFFFFB347).copy(alpha = .8f * up), r * .14f * up, f); drawCircle(Color(0xFFFFE08A).copy(alpha = .9f * up), r * .07f * up, f) } }
    else drawArc(line, 20f, 140f, false, Offset(c.x - r * .3f, snout.bottom - r * .4f + r * .1f * down), Size(r * .6f, r * .3f - r * .4f * down), style = Stroke(r * .07f, cap = StrokeCap.Round))
    // Eyes: big and kind; half shut when glum.
    for (s in listOf(-1f, 1f)) { val e = c + Offset(s * r * .38f, -r * .2f)
        drawCircle(Color.White, r * .24f, e); drawCircle(line, r * .24f, e, style = Stroke(r * .05f))
        if (down > .4f) drawRect(body, e - Offset(r * .26f, r * .27f), Size(r * .52f, r * .25f)) else { drawCircle(Color(0xFF2B1D24), r * .13f, e + Offset(s * -r * .03f, r * .02f)); drawCircle(Color.White, r * .05f, e + Offset(-r * .04f, -r * .04f)) } }
    // Long whiskers.
    for (s in listOf(-1f, 1f)) { val w = Path().apply { val a = Offset(c.x + s * r * .55f, snout.top + r * .25f); moveTo(a.x, a.y); cubicTo(a.x + s * r * .6f, a.y - r * .2f + r * .5f * down, a.x + s * r * .9f, a.y + r * .5f, a.x + s * r * 1.25f, a.y + r * (.1f - .5f * up + .7f * down)) }; drawPath(w, Color(0xFFE9C46A), style = Stroke(r * .06f, cap = StrokeCap.Round)) }
}

/** A round, cheerful tiger, head [r] across. [pose] 1 roars with a paw up, -1 droops its ears. */
internal fun DrawScope.drawTiger(c0: Offset, r: Float, pose: Float) {
    val up = pose.coerceAtLeast(0f); val down = (-pose).coerceAtLeast(0f); val c = c0 + Offset(0f, -r * .15f * up + r * .1f * down)
    val fur = Amber; val white = Color(0xFFFFF4E4); val stripe = Color(0xFF3A2216); val line = Color(0xFF3A2216)
    // Body and paws.
    drawOval(Brush.verticalGradient(listOf(lerp(fur, Color.White, .1f), lerp(fur, Color.Black, .15f)), c.y + r * .6f, c.y + r * 2.6f), Offset(c.x - r * 1.05f, c.y + r * .55f), Size(r * 2.1f, r * 2.1f))
    drawOval(white, Offset(c.x - r * .5f, c.y + r * .9f), Size(r * 1.0f, r * 1.5f))
    for (k in 0..2) drawLine(stripe, Offset(c.x - r * 1.0f, c.y + r * (1.1f + k * .4f)), Offset(c.x - r * .65f, c.y + r * (1.2f + k * .4f)), r * .12f, StrokeCap.Round)
    for (k in 0..2) drawLine(stripe, Offset(c.x + r * 1.0f, c.y + r * (1.1f + k * .4f)), Offset(c.x + r * .65f, c.y + r * (1.2f + k * .4f)), r * .12f, StrokeCap.Round)
    val paw = Offset(c.x + r * .75f, c.y + r * (2.1f - 1.3f * up)); drawCircle(fur, r * .3f, paw); drawCircle(white, r * .2f, paw + Offset(0f, r * .06f)); for (k in -1..1) drawCircle(Color(0xFFF2A0A8), r * .05f, paw + Offset(k * r * .09f, -r * .02f))
    drawCircle(fur, r * .3f, Offset(c.x - r * .75f, c.y + r * 2.1f)); drawCircle(white, r * .2f, Offset(c.x - r * .75f, c.y + r * 2.16f))
    // Ears: up and round, flat when glum.
    for (s in listOf(-1f, 1f)) { val e = c + Offset(s * r * (.7f + .15f * down), -r * (.75f - .3f * down)); drawCircle(fur, r * .32f, e); drawCircle(Color(0xFFF2A0A8), r * .17f, e + Offset(0f, r * .04f)); drawCircle(line, r * .32f, e, style = Stroke(r * .04f)) }
    // Head.
    drawCircle(line.copy(alpha = .25f), r * 1.02f, c + Offset(0f, r * .06f))
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(lerp(fur, Color.White, .3f), fur, lerp(fur, Color.Black, .15f)), c - Offset(r * .3f, r * .35f), r * 1.5f), r, c)
    for (s in listOf(-1f, 1f)) { drawLine(stripe, c + Offset(s * r * .98f, -r * .1f), c + Offset(s * r * .62f, -r * .02f), r * .11f, StrokeCap.Round); drawLine(stripe, c + Offset(s * r * .95f, r * .2f), c + Offset(s * r * .62f, r * .22f), r * .1f, StrokeCap.Round) }
    for (k in -1..1) drawLine(stripe, c + Offset(k * r * .18f, -r * .95f), c + Offset(k * r * .12f, -r * (.62f + if (k == 0) .1f else 0f)), r * .1f, StrokeCap.Round)
    // Muzzle, nose and mouth.
    drawOval(white, Offset(c.x - r * .52f, c.y + r * .05f), Size(r * 1.04f, r * .78f))
    drawPath(Path().apply { moveTo(c.x - r * .14f, c.y + r * .16f); lineTo(c.x + r * .14f, c.y + r * .16f); lineTo(c.x, c.y + r * .32f); close() }, Color(0xFFE3707E))
    if (up > .3f) { val m = Rect(c.x - r * .26f, c.y + r * .36f, c.x + r * .26f, c.y + r * (.42f + .36f * up)); drawRoundRect(Color(0xFF8E2A32), m.topLeft, m.size, CornerRadius(r * .2f)); for (s in listOf(-1f, 1f)) drawPath(Path().apply { moveTo(m.center.x + s * r * .2f, m.top); lineTo(m.center.x + s * r * .12f, m.top); lineTo(m.center.x + s * r * .16f, m.top + r * .1f); close() }, Color.White) }
    else { val y = c.y + r * .42f; for (s in listOf(-1f, 1f)) drawArc(line, if (down > .3f) 200f else 0f, 140f, false, Offset(c.x + (if (s < 0) -r * .26f else 0f), y - r * .1f + if (down > .3f) r * .12f else 0f), Size(r * .26f, r * .18f), style = Stroke(r * .06f, cap = StrokeCap.Round)) }
    for (s in listOf(-1f, 1f)) for (k in 0..1) drawLine(line.copy(alpha = .6f), c + Offset(s * r * .45f, r * (.35f + k * .12f)), c + Offset(s * r * 1.05f, r * (.25f + k * .2f + .2f * down)), r * .03f)
    // Eyes.
    for (s in listOf(-1f, 1f)) { val e = c + Offset(s * r * .36f, -r * .2f)
        if (down > .4f) drawArc(line, 200f, 140f, false, e - Offset(r * .15f, r * .02f), Size(r * .3f, r * .18f), style = Stroke(r * .07f, cap = StrokeCap.Round))
        else if (up > .6f) drawArc(line, 200f, 140f, false, e - Offset(r * .15f, r * .1f), Size(r * .3f, r * .22f), style = Stroke(r * .08f, cap = StrokeCap.Round))
        else { drawOval(Color.White, e - Offset(r * .16f, r * .18f), Size(r * .32f, r * .36f)); drawCircle(Color(0xFF3A6E2A), r * .12f, e + Offset(0f, r * .02f)); drawCircle(Color(0xFF14100C), r * .07f, e + Offset(0f, r * .02f)); drawCircle(Color.White, r * .04f, e + Offset(-r * .04f, -r * .04f)) } }
}

private fun DrawScope.duelSpot(p: DuelPlan, spot: Int, amount: Int, won: Boolean, ink: TextMeasurer) {
    val r = p.spots[spot]; val colour = DuelColours[spot]; val round = CornerRadius(minOf(r.height, r.width) * .3f)
    if (won) drawRoundRect(Gold3.copy(alpha = .4f), r.topLeft - Offset(5 * p.dp, 5 * p.dp), Size(r.width + 10 * p.dp, r.height + 10 * p.dp), CornerRadius(round.x + 5 * p.dp))
    drawRoundRect(Brush.verticalGradient(listOf(lerp(colour, Color.Black, .1f).copy(alpha = .6f), lerp(colour, Color.Black, .4f).copy(alpha = .6f)), r.top, r.bottom), r.topLeft, r.size, round)
    drawRoundRect(Gold3, r.topLeft, r.size, round, style = Stroke(2 * p.dp))
    val big = r.height > 66 * p.dp
    clothWords(DragonTiger.Names[spot], Offset(r.center.x, r.top + r.height * (if (big) .28f else .34f)), (if (big) 17 else 14) * p.dp, Color.White, ink, spacing = p.dp)
    clothWords(if (spot == 2) "Pays 8 to 1" else "Pays 1 to 1", Offset(r.center.x, r.top + r.height * (if (big) .50f else .72f)), 12.5f * p.dp, Gold3, ink, FontWeight.Bold)
    if (amount > 0) drawChipPile(if (big) Offset(r.center.x, r.bottom - r.height * .2f) else Offset(r.right - r.height * .45f, r.center.y), minOf(r.height * .2f, 18 * p.dp), amount, ink, 6)
}

private fun DrawScope.duelRoad(p: DuelPlan, road: List<Int>, ink: TextMeasurer) {
    val r = p.road; drawRoundRect(Color.Black.copy(alpha = .3f), r.topLeft, r.size, CornerRadius(10 * p.dp)); drawRoundRect(Gold3.copy(alpha = .5f), r.topLeft, r.size, CornerRadius(10 * p.dp), style = Stroke(p.dp))
    val cell = p.bead * 2; val cols = ((r.width - 10 * p.dp) / cell).toInt(); val left = r.left + (r.width - cols * cell) / 2; val top = r.top + 5 * p.dp
    for (x in 1 until cols) drawLine(Color.White.copy(alpha = .06f), Offset(left + x * cell, top), Offset(left + x * cell, top + 6 * cell), p.dp)
    val used = (road.size + 5) / 6; val shown = road.drop(maxOf(0, used - cols) * 6)
    shown.forEachIndexed { i, w -> drawBead(Offset(left + (i / 6 + .5f) * cell, top + (i % 6 + .5f) * cell), p.bead * .82f, DuelColours[w], "", ink, i == shown.lastIndex) }
    if (road.isEmpty()) clothWords("Each round adds a bead here", r.center, 12.5f * p.dp, Gold3.copy(alpha = .7f), ink, FontWeight.Bold)
}

private fun duelWords(view: DragonTigerState, now: DragonTigerState) = buildString {
    append("Dragon Tiger. ${view.chips} chips. ")
    if (!now.dealt) append("Bets: dragon ${now.bets[0]}, tiger ${now.bets[1]}, tie ${now.bets[2]}. ")
    if (view.dealt) append("Dragon ${view.dragon?.words}, tiger ${view.tiger?.words}: ${if (view.winner == 2) "tie" else DragonTiger.Names[view.winner] + " wins"}.")
}

// ==================== HOW TO PLAY ====================

private fun ease(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
private fun DrawScope.lanternCloth() { drawRoundRect(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFD23A2F), Color(0xFF7A1010)), center, size.maxDimension * .7f), size = size, cornerRadius = CornerRadius(size.minDimension * .08f)) }

internal val DragonTigerGuide = listOf(
    GuidePage("One card each", "The Dragon gets one card and the Tiger gets one. The higher card wins.", 3.4f) { t, ink ->
        lanternCloth(); val a = artFor(size.width * .18f, ink, CardPrint.BIG, CardBack.NIGHT); val k = ease(t, 1.4f, 2.0f)
        drawDragon(Offset(size.width * .25f, size.height * .26f), size.width * .09f, if (t > 2.2f) 1f else 0f); drawTiger(Offset(size.width * .75f, size.height * .26f), size.width * .09f, if (t > 2.2f) -1f else 0f)
        drawCard(a, Cards.of("QH"), Offset(size.width * .16f, size.height * .58f), k); drawCard(a, Cards.of("7S"), Offset(size.width * .66f, size.height * .58f), k)
    },
    GuidePage("Kings high, aces low", "Kings are highest and aces lowest. Suits do not matter.", 3f) { t, ink ->
        lanternCloth(); val a = artFor(size.width * .15f, ink, CardPrint.BIG, CardBack.NIGHT)
        Cards.list("AH 2C 5D 9S JH QC KS").forEachIndexed { i, c -> drawCard(a, c, Offset(size.width * (.04f + i * .13f), size.height * (.42f - i * .04f)), ease(t, .2f + i * .12f, .5f + i * .12f)) }
    },
    GuidePage("A tie pays eight to one", "Back Dragon, Tiger or Tie. On a tie, Dragon and Tiger bets get half back.", 3.2f) { t, ink ->
        lanternCloth(); val r = size.width * .08f
        drawDragon(Offset(size.width * .25f, size.height * .4f), r, sin(t * 3f).coerceAtLeast(0f)); drawTiger(Offset(size.width * .75f, size.height * .4f), r, sin(t * 3f + 1f).coerceAtLeast(0f))
        drawChipPile(Offset(size.width * .5f, size.height * (.95f - .25f * ease(t, .5f, 1.2f))), size.width * .06f, 100, ink, 4)
    },
    GuidePage("Read the road", "Every round adds a bead: green for Dragon, orange for Tiger, purple for a tie.", 3.4f) { t, ink ->
        lanternCloth(); val n = (t * 6).toInt().coerceAtMost(17); val road = listOf(0, 1, 1, 0, 2, 0, 1, 1, 1, 0, 0, 1, 0, 2, 1, 0, 0, 1)
        for (i in 0..n) drawBead(Offset(size.width * (.2f + (i / 6) * .12f), size.height * (.18f + (i % 6) * .13f)), size.width * .045f, DuelColours[road[i]], "", ink, i == n)
    }
)

/** The dragon and the tiger face to face. */
internal fun DrawScope.dragonTigerCover(ink: TextMeasurer) {
    val u = minOf(size.width, size.height)
    drawWinGlow(center, u * .5f, .7f, Gold3)
    drawDragon(Offset(center.x - u * .22f, center.y - u * .1f), u * .15f, 1f); drawTiger(Offset(center.x + u * .22f, center.y - u * .1f), u * .15f, .8f)
}
