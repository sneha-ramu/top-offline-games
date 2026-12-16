package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backspace
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.TouchApp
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
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.random.Random

@Composable
internal fun BaccaratGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { BaccaratTable(game, state, store, endless) }
}

private val PlayerBlue = Color(0xFF2F6FD6)
private val BankerRed = Color(0xFFD8423A)
private val TieGreen = Color(0xFF2FA36B)
private val SpotColours = listOf(PlayerBlue, BankerRed, TieGreen)
private val Brass2 = Color(0xFFFFE3A0)

/** The six places a hand can use, in dealing order: player, banker, player, banker, player's third, banker's third. */
private val Slot = listOf(0 to 0, 1 to 0, 0 to 1, 1 to 1, 0 to 2, 1 to 2)

private class SalonPlan(val size: Size, d: Density, val wide: Boolean) {
    val flat: Boolean; val road: Rect; val cw: Int; val ch: Float; val cards: Rect; val spots: List<Rect>; val shoe: Offset; val box: Rect; val bead: Float; val dp: Float
    init {
        with(d) {
            dp = 1.dp.toPx(); val pad = 16.dp.toPx(); val w = size.width; val h = size.height
            flat = h < w * 1.05f; bead = minOf(9.dp.toPx(), h * (if (flat) .017f else .022f)).coerceAtLeast(5.dp.toPx())
            val shoeW = minOf(84.dp.toPx(), w * .2f)
            road = Rect(pad, pad, w - pad - shoeW - 8.dp.toPx(), pad + bead * 2 * 6 + 10.dp.toPx())
            box = Rect(road.right + 8.dp.toPx(), road.top + road.height * .12f, w - pad, road.bottom - road.height * .12f)
            val spotH = if (flat) minOf(h * .2f, 76.dp.toPx()) else minOf(maxOf(h * .24f, 120.dp.toPx()), 150.dp.toPx(), h * .3f); val inset = 22.dp.toPx(); val foot = 22.dp.toPx()
            val spotTop = h - foot - spotH
            cards = Rect(pad, road.bottom + 8.dp.toPx(), w - pad, spotTop - 8.dp.toPx())
            cw = (if (flat) minOf(cards.width / 2 * .2f, (cards.height - 30.dp.toPx()) * .58f / CARD_RATIO, 100.dp.toPx()) else minOf(cards.width / 2 * .42f, cards.height * .5f / CARD_RATIO, 100.dp.toPx())).toInt().coerceAtLeast(24); ch = cw * CARD_RATIO
            val half = (w - 2 * inset - 10.dp.toPx()) / 2
            val tieW = minOf(half * .9f, 150.dp.toPx())
            val g = 8.dp.toPx(); spots = if (flat) listOf(Rect(inset, spotTop, w * .38f - g / 2, h - foot), Rect(w * .62f + g / 2, spotTop, w - inset, h - foot), Rect(w * .38f + g / 2, spotTop, w * .62f - g / 2, h - foot)) else listOf(Rect(inset, spotTop + spotH * .42f, inset + half, h - foot), Rect(w - inset - half, spotTop + spotH * .42f, w - inset, h - foot), Rect(w / 2 - tieW / 2, spotTop, w / 2 + tieW / 2, spotTop + spotH * .38f))
            shoe = box.center
        }
    }
    fun side(who: Int) = Offset(if (who == 0) cards.left + cards.width * (if (flat) .3f else .26f) else cards.right - cards.width * (if (flat) .3f else .26f), cards.top + 26 * dp + ch / 2)
    fun card(i: Int): Offset { val (who, k) = Slot[i]; val c = side(who); return if (k < 2) Offset(c.x - cw * 1.04f + k * cw * 1.08f, c.y - ch / 2) else if (flat) Offset(c.x + (if (who == 0) -cw * 1.12f - (ch + cw) / 2f else cw * 1.12f + (ch - cw) / 2f), c.y - ch / 2) else Offset(c.x - cw / 2f, c.y + ch * .5f + 6 * dp + (cw - ch) / 2 + ch * .04f) }
    fun points(who: Int) = if (who == 0) card(0) + Offset(2 * dp, 4 * dp) else card(3) + Offset(cw - 2 * dp, 4 * dp)
}

@Composable
private fun BaccaratTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<BaccaratState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.chips >= 0 && !Baccarat.reached(it) }
    var now by remember(session) { mutableStateOf(saved ?: Baccarat.new(level, endless, Random.nextLong())) }
    var view by remember(session) { mutableStateOf(now) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer(120); val sparks = remember(session) { Sparks() }
    val come = remember(session) { List(6) { Animatable(if (now.dealt && cardsOf(now).getOrNull(it) != null) 1f else 0f) } }; val peel = remember(session) { List(6) { Animatable(if (now.dealt && cardsOf(now).getOrNull(it) != null) 1f else 0f) } }
    var busy by remember(session) { mutableStateOf(false) }; var squeeze by remember(session) { mutableStateOf(false) }; var waiting by remember(session) { mutableStateOf<CompletableDeferred<Unit>?>(null) }
    var plan by remember(session) { mutableStateOf<SalonPlan?>(null) }; var cheer by remember(session) { mutableStateOf<String?>(null) }; val goal = Baccarat.goal(level)

    suspend fun reveal(i: Int, long: Int = 420) { if (peel[i].value < 1f) { store.playCardSnap(); peel[i].animateTo(1f, tween(long, easing = FastOutSlowInEasing)) } }
    fun deal() {
        if (busy || finished || !Baccarat.canDeal(now)) return
        val next = Baccarat.deal(now); now = next; busy = true; store.playChipClink()
        if (next.shuffled) store.playCardRiffle()
        scope.launch {
            for (i in 0..5) { come[i].snapTo(0f); peel[i].snapTo(0f) }
            val dealt = cardsOf(next)
            for (i in 0..3) { store.playCardSlide(); launch { come[i].animateTo(1f, tween(300, easing = FastOutSlowInEasing)) }; tablePause(170) }
            tablePause(250)
            if (squeeze) { val gate = CompletableDeferred<Unit>(); waiting = gate; gate.await(); waiting = null; reveal(0, 200); reveal(2, 200) }
            else { reveal(0, 520); tablePause(120); reveal(2, 520) }
            tablePause(200); reveal(1); tablePause(120); reveal(3)
            for (i in 4..5) { if (dealt[i] == null) continue; tablePause(380); store.playCardSlide(); come[i].animateTo(1f, tween(320, easing = FastOutSlowInEasing)); tablePause(80); reveal(i, if (squeeze) 900 else 600) }
            tablePause(250); view = next; busy = false
        }
    }
    fun place(spot: Int) { if (busy || finished) return; val lent = now.loans; val next = Baccarat.place(now, spot); if (next.loans > lent) store.showToast("The house lends you ${Baccarat.LOAN} more chips."); if (next.bets != now.bets || next.dealt != now.dealt) { store.playChipClink(); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); if (now.dealt) scope.launch { for (i in 0..5) { come[i].snapTo(0f); peel[i].snapTo(0f) } } }; now = next; view = next }
    fun clear() { if (busy) return; if (now.bets.sum() > 0) store.playChipClink(); val was = now.dealt; now = Baccarat.clear(now); view = now; if (was) scope.launch { for (i in 0..5) { come[i].snapTo(0f); peel[i].snapTo(0f) } } }
    fun rebet() { if (busy || !Baccarat.canRebet(now)) return; store.playChipClink(); val was = now.dealt; now = Baccarat.rebet(now); view = now; if (was) scope.launch { for (i in 0..5) { come[i].snapTo(0f); peel[i].snapTo(0f) } } }

    // The hand is settled: the winning spot shines, chips come or go, and the level may be won.
    LaunchedEffect(session, view.hands, view.dealt) {
        val s = view; val p = plan ?: return@LaunchedEffect; if (!s.dealt || finished) return@LaunchedEffect
        if (endless) store.updateVaultBestScore(game, s.best)
        val home = Offset(p.size.width / 2, p.size.height + 40 * p.dp)
        for (spot in 0..2) { val bet = s.last[spot]; if (bet == 0) continue; val back = Baccarat.back(spot, bet, s.winner); val at = p.spots[spot].center
            if (back == 0) for (k in 0..2) sparks.fly(at, p.shoe, .45f, k * .05f, .15f) { q, _ -> drawChipPile(q, p.cw * .2f, bet, ink, 1) }
            else for (k in 0..3) sparks.fly(at, home, .5f, .15f + k * .06f, -.1f, { if (k == 0) store.playChipClink() }) { q, _ -> drawChipPile(q, p.cw * .2f, back, ink, 1) } }
        if (s.won > s.staked) { store.playClip("marimba_win_note.wav", if (s.winner == Baccarat.TIE) 9 else 5, .42f); haptic.performHapticFeedback(HapticFeedbackType.LongPress); sparks.burst(p.spots[s.winner].center, Brass2, p.cw * .7f, 12, 1f) }
        if (s.winner == Baccarat.TIE && s.last[2] > 0) { cheer = "A tie pays eight to one!"; tablePause(1400); cheer = null }
        if (Baccarat.reached(s)) { tablePause(900); finished = true; store.recordVaultWin(game, s.chips, "${grouped(goal)} chips!", Baccarat.stars(s)) }
    }

    CardRoom(
        top = { m, wide -> SlimGoal(m, if (endless) "Endless · best ${grouped(view.best)}" else "Level $level · reach ${grouped(goal)}", if (endless) null else (view.chips.toFloat() / goal).coerceIn(0f, 1f), listOf("chips" to grouped(view.chips - if (now.dealt) 0 else now.bets.sum()), "on the table" to grouped(now.bets.sum())), wide) },
        tools = { m, wide ->
            Column(m, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(shape = RoundedCornerShape(22.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 6.dp) {
                    val tray: @Composable (Modifier) -> Unit = { t -> ChipTray(Baccarat.Chips, now.chip, { true }, ink, t, if (wide) 44.dp else 48.dp) { c -> store.playChipClink(); now = Baccarat.chip(now, c); view = if (busy) view else now } }
                    val label = if (waiting != null) "Turn over" else if (busy) "Dealing" else "Deal"
                    val go: @Composable (Modifier) -> Unit = { t -> LookButton(label, t, quiet = busy || now.bets.sum() == 0, height = 50.dp) { if (waiting != null) waiting?.complete(Unit) else deal() } }
                    if (wide) Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { tray(Modifier.fillMaxWidth()); go(Modifier.fillMaxWidth()) }
                    else Row(Modifier.height(64.dp).padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) { tray(Modifier.weight(1f)); go(Modifier.width(132.dp)) }
                }
                val wipe: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.Backspace, "Clear", ready = !busy && now.bets.sum() > 0) { clear() } }
                val again: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.Replay, "Rebet", ready = !busy && Baccarat.canRebet(now)) { rebet() } }
                val peelTool: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.TouchApp, "Squeeze", active = squeeze, ready = waiting == null) { squeeze = !squeeze; store.playTap(); store.showToast(if (squeeze) "Squeeze on: peel the player's cards yourself." else "Squeeze off: the cards turn by themselves.") } }
                val mode: @Composable (Modifier) -> Unit = { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !busy) }
                ToolGrid(Modifier.fillMaxWidth(), wide, wipe, again, peelTool, mode)
            }
        }
    ) { wide ->
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val area = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat()); val density = LocalDensity.current; val here = remember(area, density, wide) { SalonPlan(area, density, wide) }
            SideEffect { plan = here }
            val art = rememberCardArt(here.cw, CardPrint.CLASSIC, CardBack.GARNET)
            Felt(FeltLook.SALON, Modifier.fillMaxSize(), FeltShape.ARCH, 12.dp)
            val press by rememberUpdatedState<(Offset) -> Int>({ p -> here.spots.indexOfFirst { it.contains(p) } })
            Box(Modifier.fillMaxSize().semantics { contentDescription = salonWords(view, now) }.pointerInput(here) {
                awaitEachGesture {
                    val down = awaitFirstDown(); val gate = waiting
                    val onCard = (if (gate != null) listOf(0, 2) else emptyList()).firstOrNull { i -> Rect(here.card(i), Size(here.cw.toFloat(), here.ch)).inflate(8 * here.dp).contains(down.position) }
                    if (onCard == null) { val s = press(down.position); if (s >= 0) place(s); return@awaitEachGesture }
                    var moved = 0f
                    while (true) {
                        val e = awaitPointerEvent(); val c = e.changes.firstOrNull() ?: break
                        if (!c.pressed) break
                        moved += -c.positionChange().y; c.consume()
                        val k = (moved / here.ch).coerceIn(0f, 1f); scope.launch { peel[onCard].snapTo(k) }
                    }
                    scope.launch { if (moved < here.ch * .35f && abs(moved) > 6 * here.dp) peel[onCard].animateTo(0f, tween(200)) else reveal(onCard, 260); if (peel[0].value >= 1f && peel[2].value >= 1f || peel[0].targetValue >= 1f && peel[2].targetValue >= 1f) gate?.complete(Unit) }
                }
            }) {
                Canvas(Modifier.fillMaxSize()) {
                    road(here, view.road, ink)
                    shoeBox(here, Baccarat.left(now))
                    val cards = cardsOf(now); val settled = !busy && view.dealt
                    for (who in 0..1) clothWords(Baccarat.Names[who], Offset(here.side(who).x, here.cards.top + 10 * here.dp), 15 * here.dp, Brass2.copy(alpha = .9f), ink, spacing = 1.5f * here.dp)
                    for (i in 0..5) {
                        val c = cards.getOrNull(i) ?: continue; val k = come[i].value; if (k <= 0f) continue
                        val to = here.card(i); val at = here.shoe + (to - here.shoe) * k; val side = Slot[i].second == 2
                        val win = settled && (view.winner == Slot[i].first || view.winner == Baccarat.TIE)
                        if (win && !side && peel[i].value >= 1f) drawCardGlow(art, at, .7f, Brass2)
                        peelCard(art, c, at, peel[i].value, if (side) 90f * k else 0f, if (settled && !win) .35f else 0f)
                    }
                    // Points over each hand, counted only from the cards turned so far.
                    if (now.dealt) for (who in 0..1) { val turned = cards.indices.filter { Slot[it].first == who && peel[it].value >= 1f }.mapNotNull { cards[it] }; if (turned.isNotEmpty()) pointsBadge(here.points(who), Baccarat.points(turned), SpotColours[who], settled && view.winner == who, ink) }
                    for (spot in 0..2) betSpot(here, spot, now.bets[spot].takeIf { !now.dealt } ?: if (busy) now.last[spot] else 0, settled && view.winner == spot, ink)
                }
                if (view.dealt && !busy) {
                    val w = view.winner; val words = (if (w == 2) "Tie" else "${Baccarat.Names[w]} wins") + " · ${Baccarat.points(view.player)} to ${Baccarat.points(view.banker)}"
                    val money = if (view.staked == 0) "" else "\n" + if (view.won > view.staked) "You win ${grouped(view.won - view.staked)}" else if (view.won == view.staked) "You break even" else "You lose ${grouped(view.staked - view.won)}"
                    TablePill(Offset(here.size.width / 2, here.cards.bottom - if (money.isEmpty()) 14 * here.dp else 28 * here.dp), words + money, density, SpotColours[w], big = view.won > view.staked)
                } else if (!now.dealt && now.bets.sum() == 0 && !busy) TablePill(Offset(here.size.width / 2, here.cards.center.y), "Tap Player, Banker or Tie to bet", density)
            }
            SparkLayer(sparks, Modifier.fillMaxSize()); Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
        }
    }
}

/** Cards by slot; a slot the hand did not use is empty, so the banker's third card keeps slot six. */
private fun cardsOf(s: BaccaratState): List<Card?> = if (s.player.size < 2 || s.banker.size < 2) emptyList() else listOf(s.player[0], s.banker[0], s.player[1], s.banker[1], s.player.getOrNull(2), s.banker.getOrNull(2))

/** A card that peels open from its lower edge: [k] 0 shows the back, 1 the face. [turn] rotates it, for third cards. */
private fun DrawScope.peelCard(art: CardArt, c: Card, at: Offset, k: Float, turn: Float, dim: Float) {
    val w = art.w.toFloat(); val h = art.h.toFloat(); val mid = at + Offset(w / 2, h / 2)
    rotate(turn, mid) {
        drawRoundRect(Color.Black.copy(alpha = .28f), at + Offset(2f, 4f), Size(w, h), CornerRadius(art.round))
        if (k <= 0f) { drawCard(art, c, at, 0f); return@rotate }
        if (k >= 1f) { drawCard(art, c, at, 1f, 0f, 0f, dim); return@rotate }
        drawCard(art, c, at, 0f)
        val edge = at.y + h * (1f - k)
        clipRect(at.x - 2f, edge, at.x + w + 2f, at.y + h + 2f) { drawCard(art, c, at, 1f) }
        // The bent corner: a pale fold and a shadow just above it.
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .28f)), edge - h * .08f, edge), Offset(at.x, edge - h * .08f), Size(w, h * .08f))
        drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = .9f), Color(0xFFE8DCC8)), edge, edge + h * .05f), Offset(at.x, edge), Size(w, h * .05f))
    }
}

private fun DrawScope.pointsBadge(c: Offset, n: Int, colour: Color, won: Boolean, ink: TextMeasurer) {
    val r = 15.dp.toPx(); if (won) drawWinGlow(c, r * 2.6f, 1f)
    drawCircle(Color.Black.copy(alpha = .3f), r, c + Offset(0f, 2.dp.toPx())); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(lerp(colour, Color.White, .3f), colour), c - Offset(r * .3f, r * .3f), r * 1.4f), r, c)
    drawCircle(if (won) Color(0xFFFFE08A) else Color.White.copy(alpha = .8f), r, c, style = Stroke(2.dp.toPx())); clothWords("$n", c, r * 1.1f, Color.White, ink)
}

/** A betting place printed in the cloth, with the chips on it. */
private fun DrawScope.betSpot(p: SalonPlan, spot: Int, amount: Int, won: Boolean, ink: TextMeasurer) {
    val r = p.spots[spot]; val colour = SpotColours[spot]; val round = CornerRadius(minOf(r.height, r.width) * .45f)
    if (won) drawRoundRect(Brass2.copy(alpha = .35f), r.topLeft - Offset(5 * p.dp, 5 * p.dp), Size(r.width + 10 * p.dp, r.height + 10 * p.dp), CornerRadius(round.x + 5 * p.dp))
    drawRoundRect(colour.copy(alpha = .30f), r.topLeft, r.size, round); drawRoundRect(lerp(colour, Color.White, .45f).copy(alpha = .9f), r.topLeft, r.size, round, style = Stroke(2 * p.dp))
    drawRoundRect(Brass2.copy(alpha = .45f), r.topLeft + Offset(4 * p.dp, 4 * p.dp), Size(r.width - 8 * p.dp, r.height - 8 * p.dp), CornerRadius(round.x - 4 * p.dp), style = Stroke(p.dp))
    val big = r.height > 70 * p.dp
    clothWords(Baccarat.Names[spot], Offset(r.center.x, r.top + r.height * (if (big) .30f else .36f)), (if (big) 17 else 14) * p.dp, Color.White, ink, spacing = p.dp)
    clothWords(listOf("Pays 1 to 1", "Pays 19 to 20", "Pays 8 to 1")[spot], Offset(r.center.x, r.top + r.height * (if (big) .52f else .72f)), 12.5f * p.dp, Brass2, ink, androidx.compose.ui.text.font.FontWeight.Bold)
    if (amount > 0) drawChipPile(if (big) Offset(r.center.x, r.bottom - r.height * .2f) else Offset(r.right - r.height * .45f, r.center.y), minOf(r.height * .2f, 18 * p.dp), amount, ink, 6)
}

/** The bead plate: one bead per hand, down the columns, blue Player, red Banker, green Tie. */
private fun DrawScope.road(p: SalonPlan, road: List<Int>, ink: TextMeasurer) {
    val r = p.road; drawRoundRect(Color.Black.copy(alpha = .28f), r.topLeft, r.size, CornerRadius(10 * p.dp)); drawRoundRect(Brass2.copy(alpha = .5f), r.topLeft, r.size, CornerRadius(10 * p.dp), style = Stroke(p.dp))
    val cell = p.bead * 2; val cols = ((r.width - 10 * p.dp) / cell).toInt(); val left = r.left + (r.width - cols * cell) / 2; val top = r.top + 5 * p.dp
    for (x in 1 until cols) drawLine(Color.White.copy(alpha = .06f), Offset(left + x * cell, top), Offset(left + x * cell, top + 6 * cell), p.dp)
    for (y in 1 until 6) drawLine(Color.White.copy(alpha = .06f), Offset(left, top + y * cell), Offset(left + cols * cell, top + y * cell), p.dp)
    val used = (road.size + 5) / 6; val shown = road.drop(maxOf(0, used - cols) * 6)
    shown.forEachIndexed { i, w -> drawBead(Offset(left + (i / 6 + .5f) * cell, top + (i % 6 + .5f) * cell), p.bead * .82f, SpotColours[w], "", ink, i == shown.lastIndex) }
    if (road.isEmpty()) clothWords("Results show here", r.center, 12.5f * p.dp, Brass2.copy(alpha = .7f), ink, androidx.compose.ui.text.font.FontWeight.Bold)
}

/** The wooden shoe the cards slide from. */
private fun DrawScope.shoeBox(p: SalonPlan, left: Int) {
    val w = p.box.width; val h = minOf(p.box.height, w * .8f); val at = Offset(p.box.left, p.box.center.y - h / 2)
    drawRoundRect(Color.Black.copy(alpha = .3f), at + Offset(3f, 5f), Size(w, h), CornerRadius(8 * p.dp))
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF7A4A2A), Color(0xFF3E2414)), at.y, at.y + h), at, Size(w, h), CornerRadius(8 * p.dp))
    val fill = (left / (Baccarat.PACKS * 52f)).coerceIn(0f, 1f)
    drawRoundRect(Color(0xFFF2E6CF), at + Offset(w * .12f, h * .18f), Size(w * .76f * (.25f + .75f * fill), h * .22f), CornerRadius(3 * p.dp))
    drawRoundRect(Color(0xFFB0302A), at + Offset(w * .12f, h * .55f), Size(w * .76f, h * .3f), CornerRadius(4 * p.dp))
    drawRoundRect(Brass2.copy(alpha = .7f), at, Size(w, h), CornerRadius(8 * p.dp), style = Stroke(1.2f * p.dp))
}

private fun salonWords(view: BaccaratState, now: BaccaratState) = buildString {
    append("Baccarat. ${view.chips} chips. ")
    if (!now.dealt) append("Bets: player ${now.bets[0]}, banker ${now.bets[1]}, tie ${now.bets[2]}. ")
    if (view.dealt) append("Player ${Baccarat.points(view.player)}, banker ${Baccarat.points(view.banker)}: ${if (view.winner == 2) "tie" else Baccarat.Names[view.winner] + " wins"}.")
}

// ==================== HOW TO PLAY ====================

private fun ease(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
private fun DrawScope.salonArt(w: Float, ink: TextMeasurer) = artFor(w, ink, CardPrint.CLASSIC, CardBack.GARNET)
private fun DrawScope.salonCloth() { drawRoundRect(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFB3324A), Color(0xFF5E0F22)), center, size.maxDimension * .7f), size = size, cornerRadius = CornerRadius(size.minDimension * .08f)) }

internal val BaccaratGuide = listOf(
    GuidePage("Back a side", "Bet on Player, on Banker, or on a tie between them.", 3f) { t, ink ->
        salonCloth(); val k = ease(t, .6f, 1.2f)
        for ((i, c) in SpotColours.withIndex()) { val r = Rect(size.width * (.06f + i * .31f), size.height * .3f, size.width * (.31f + i * .31f), size.height * .7f); drawRoundRect(c.copy(alpha = .35f), r.topLeft, r.size, CornerRadius(r.width * .3f)); drawRoundRect(Color.White.copy(alpha = .8f), r.topLeft, r.size, CornerRadius(r.width * .3f), style = Stroke(size.width * .006f)); clothWords(Baccarat.Names[i], Offset(r.center.x, r.top + r.height * .25f), size.width * .045f, Color.White, ink) }
        drawChipPile(Offset(size.width * .185f, size.height * (1.1f - .52f * k)), size.width * .06f, 25, ink, 3)
    },
    GuidePage("Closest to nine wins", "Tens and pictures count nothing, aces one. Only the last figure of the total counts.", 3.4f) { t, ink ->
        salonCloth(); val a = salonArt(size.width * .17f, ink)
        drawCard(a, Cards.of("7H"), Offset(size.width * .1f, size.height * .2f), ease(t, .3f, .7f)); drawCard(a, Cards.of("KS"), Offset(size.width * .29f, size.height * .2f), ease(t, .6f, 1f))
        drawCard(a, Cards.of("8C"), Offset(size.width * .54f, size.height * .2f), ease(t, .9f, 1.3f)); drawCard(a, Cards.of("6D"), Offset(size.width * .73f, size.height * .2f), ease(t, 1.2f, 1.6f))
        if (t > 1.8f) { pointsBadge(Offset(size.width * .27f, size.height * .82f), 7, PlayerBlue, true, ink); pointsBadge(Offset(size.width * .71f, size.height * .82f), 4, BankerRed, false, ink) }
    },
    GuidePage("Third cards follow rules", "Sometimes a third card is drawn. The rules decide; you never need to choose.", 3.2f) { t, ink ->
        salonCloth(); val a = salonArt(size.width * .17f, ink)
        drawCard(a, Cards.of("2H"), Offset(size.width * .22f, size.height * .12f)); drawCard(a, Cards.of("QC"), Offset(size.width * .42f, size.height * .12f))
        val k = ease(t, .8f, 1.5f); rotate(90f * k, Offset(size.width * .5f, size.height * .72f)) { drawCard(a, Cards.of("5S"), Offset(size.width * .5f - a.w / 2f, size.height * .72f - a.h / 2f), ease(t, 1.4f, 1.9f)) }
    },
    GuidePage("Squeeze for suspense", "Turn on Squeeze and drag the player's cards up to peel them open, slowly.", 3.6f) { t, ink ->
        salonCloth(); val a = salonArt(size.width * .26f, ink); val k = ease(t, .5f, 2.6f)
        peelCard(a, Cards.of("9D"), Offset(size.width * .37f, size.height * .1f), k, 0f, 0f)
        val f = Offset(size.width * .66f, size.height * (.85f - .5f * k)); drawCircle(Color.White.copy(alpha = .85f), size.width * .04f, f); drawCircle(Color.Black.copy(alpha = .2f), size.width * .04f, f, style = Stroke(size.width * .006f))
    }
)

/** Two cards making nine, with a player and banker bead. */
internal fun DrawScope.baccaratCover(ink: TextMeasurer) {
    val u = minOf(size.width, size.height); val a = salonArt(u * .32f, ink); val c = Offset(center.x, center.y - u * .02f)
    drawWinGlow(c, u * .5f, .8f)
    drawCard(a, Cards.of("KS"), Offset(c.x - a.w * .95f, c.y - a.h / 2), 1f, .2f, -9f); drawCard(a, Cards.of("9H"), Offset(c.x - a.w * .1f, c.y - a.h / 2 - u * .02f), 1f, .3f, 7f)
    drawBead(Offset(c.x - u * .3f, c.y + u * .34f), u * .06f, PlayerBlue, "", ink); drawBead(Offset(c.x, c.y + u * .36f), u * .06f, BankerRed, "", ink, true); drawBead(Offset(c.x + u * .3f, c.y + u * .34f), u * .06f, TieGreen, "", ink)
}
