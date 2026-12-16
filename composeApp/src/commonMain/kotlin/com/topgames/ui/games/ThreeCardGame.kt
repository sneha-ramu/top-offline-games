package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.runtime.*
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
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
import com.topgames.core.FoleyEffect
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.games.*
import com.topgames.core.games.ThreeCardPhase.*
import com.topgames.ui.*
import kotlinx.coroutines.launch
import kotlin.math.sin
import kotlin.random.Random

@Composable
internal fun ThreeCardGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { ThreeCardTable(game, state, store, endless) }
}

private val ThreeGold = Color(0xFFFFE6A8)
private val ThreeWin = Color(0xFFFFD45E)

/** The dealer's three cards along the top, the pay tables in the middle, your three cards and the three circles below. */
private class ThreePlan(val size: Size, d: Density) {
    val dp: Float; val cw: Int; val ch: Float; val big: Float; val dealer: Offset; val you: Offset; val circles: List<Offset>; val r: Float; val shoe: Offset; val pairTable: Rect; val bonusTable: Rect; val flat: Boolean; val gap: Float; val motto: Offset
    init {
        with(d) {
            dp = 1.dp.toPx(); val w = size.width; val h = size.height; val pad = 16.dp.toPx(); flat = h < w * 1.05f && w >= 480.dp.toPx(); gap = 6.dp.toPx(); big = 1.18f
            r = minOf(w * .10f, h * (if (flat) .085f else .058f), 38.dp.toPx())
            val circleY = h - pad - r * 1.12f - 22.dp.toPx()
            cw = (if (flat) minOf(w * .11f, (h - pad * 2 - 22.dp.toPx() - 60.dp.toPx()) / (1f + big) / CARD_RATIO, 96.dp.toPx()) else minOf(w * .2f, (h - pad * 2 - r * 2.3f - 22.dp.toPx() - 90.dp.toPx()) / (1f + big) / CARD_RATIO, 96.dp.toPx())).toInt().coerceAtLeast(22); ch = cw * CARD_RATIO
            dealer = Offset(w / 2 - (3 * cw + 2 * gap) / 2, pad + 22.dp.toPx())
            val yw = 3 * cw * big + 2 * gap
            var deck = Offset(w - pad - cw * 1.05f, pad + 4.dp.toPx())
            if (flat) {
                // Your three cards and the three circles share the bottom row; the pay tables sit either side of the dealer.
                val span = 2 * r * 2.9f + 2 * r * 1.2f; val group = yw + 20.dp.toPx() + span; val start = (w - group) / 2
                you = Offset(start, h - pad - ch * big - 4.dp.toPx())
                circles = List(3) { Offset(start + yw + 20.dp.toPx() + r * 1.2f + it * r * 2.9f, h - pad - ch * big * .5f - 8.dp.toPx()) }
                val room = (w - (3 * cw + 2 * gap)) / 2 - pad - 2 * gap; val shoeRoom = room - cw * 1.1f >= 120.dp.toPx()
                if (!shoeRoom) deck = Offset(w + 6.dp.toPx(), pad)
                val th = minOf(you.y - 34.dp.toPx() - dealer.y, 160.dp.toPx())
                val tw = minOf(w * .25f, 200.dp.toPx(), room); val tr = minOf(tw, if (shoeRoom) room - cw * 1.1f - gap else room)
                pairTable = Rect(pad + gap, dealer.y, pad + gap + tw, dealer.y + th); bonusTable = Rect(w - pad - gap - (if (shoeRoom) cw * 1.1f + gap else 0f) - tr, dealer.y, w - pad - gap - (if (shoeRoom) cw * 1.1f + gap else 0f), dealer.y + th)
            } else {
                circles = List(3) { Offset(w / 2 + (it - 1) * minOf(r * 3.2f, w * .3f), circleY) }
                you = Offset(w / 2 - yw / 2, circleY - r * 1.12f - 12.dp.toPx() - ch * big)
                val top = dealer.y + ch + 40.dp.toPx(); val bottom = you.y - 34.dp.toPx(); val tw = (w - 2 * pad - 3 * gap) / 2
                val th = minOf(bottom - top, 150.dp.toPx()).coerceAtLeast(0f); val y = top + (bottom - top - th) / 2
                pairTable = Rect(pad + gap, y, pad + gap + tw, y + th); bonusTable = Rect(w - pad - gap - tw, y, w - pad - gap, y + th)
            }
            // Off to the side when it would cover the dealer's third card; the cards then come in from the edge.
            shoe = if (!flat && w / 2 + 1.5f * cw + gap + 8.dp.toPx() > deck.x) Offset(w + 6.dp.toPx(), pad) else deck
            motto = Offset(w / 2, dealer.y + ch + 20.dp.toPx())
        }
    }
    fun dealerCard(k: Int) = Offset(dealer.x + k * (cw + gap), dealer.y)
    fun yourCard(k: Int) = Offset(you.x + k * (cw * big + gap) + cw * (big - 1) / 2, you.y + ch * (big - 1) / 2)
}

@Composable
private fun ThreeCardTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<ThreeCardState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.chips >= 0 && !ThreeCard.reached(it) }
    var now by remember(session) { mutableStateOf(saved ?: ThreeCard.new(level, endless, Random.nextLong()).let { ThreeCard.place(it, false) }) }
    var view by remember(session) { mutableStateOf(now) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer(160); val sparks = remember(session) { Sparks() }; val motion = remember(session) { CardMotion() }
    var busy by remember(session) { mutableStateOf(false) }; var tip by remember(session) { mutableStateOf<Boolean?>(null) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var plan by remember(session) { mutableStateOf<ThreePlan?>(null) }; val glow = remember(session) { Animatable(if (now.phase == PAID) 1f else 0f) }; val goal = ThreeCard.goal(level)
    LaunchedEffect(motion) { motion.landed = { store.playCardSnap() } }

    fun deal(again: Boolean) {
        if (busy || finished) return
        var s = now; if (again) { if (!ThreeCard.canRebet(s)) return; val lent = s.loans; s = ThreeCard.rebet(s); if (s.loans > lent) store.showToast("The house lends you ${ChanceBank.LOAN} more chips.") }
        if (!ThreeCard.canDeal(s)) { if (s.ante + s.pair == 0) store.showToast("Put chips on the ante first.") else store.showToast("Keep enough chips back to play: twice the ante."); now = s; view = s; return }
        val next = ThreeCard.deal(s); busy = true; tip = null; store.playCardRiffle(); store.playChipClink()
        scope.launch {
            glow.snapTo(0f)
            if (now.phase == PAID || now.you.isNotEmpty()) { now = ThreeCard.open(now); tablePause(330) }
            val order = (0..2).flatMap { listOf(next.you[it], next.dealer[it]) }
            motion.next = Flight(.05f) { order.indexOf(it).coerceAtLeast(0) * .13f }; now = next
            repeat(6) { store.playCardSlide(); tablePause(130) }
            tablePause(if (next.phase == PAID) 700 else 260); view = next; busy = false
        }
    }
    fun decide(play: Boolean) {
        if (busy || finished || now.phase != DECIDE) return
        val next = if (play) ThreeCard.play(now) else ThreeCard.fold(now); busy = true; tip = null; haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        if (play) store.playChipClink() else store.playCardSlide()
        motion.next = Flight(-.04f) { c -> next.dealer.indexOf(c).let { if (it < 0) 0f else .2f + it * .32f } }; now = next
        scope.launch { tablePause(1500); view = next; busy = false }
    }
    fun place(pairPlus: Boolean) {
        if (busy || finished) return
        val lent = now.loans; val next = ThreeCard.place(now, pairPlus)
        if (next.loans > lent) store.showToast("The house lends you ${ChanceBank.LOAN} more chips.")
        if (next.ante != now.ante || next.pair != now.pair) { store.playChipClink(); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } else if (next.phase == BET) store.showToast("Keep enough chips back to play: twice the ante.")
        now = next; view = next
    }

    // A hand ends: chips are paid from the rack or taken, and a big hand gets a cheer.
    LaunchedEffect(session, view.round, view.phase) {
        val s = view; val p = plan ?: return@LaunchedEffect; if (s.phase != PAID || finished || busy) return@LaunchedEffect
        if (endless) store.updateVaultBestScore(game, s.best)
        launch { glow.animateTo(1f, spring(dampingRatio = .5f, stiffness = 160f)) }
        val home = Offset(p.size.width / 2, p.size.height + 40 * p.dp); val rack = p.shoe + Offset(p.cw / 2f, p.ch / 2)
        val bets = listOf(s.lastPair to s.pairBack, s.lastAnte to s.anteBack + s.bonusBack, (if (s.played) s.lastAnte else 0) to s.playBack)
        bets.forEachIndexed { i, (bet, back) -> if (bet == 0) return@forEachIndexed; val at = p.circles[i]
            if (back == 0) croupierStream(sparks, at, rack, bet, p.r * .45f, ink, i * .06f, 2)
            else { if (back > bet) croupierStream(sparks, rack, at, back - bet, p.r * .45f, ink, .1f + i * .06f, 3) { store.playChipClink() }; croupierStream(sparks, at, home, back, p.r * .45f, ink, .8f + i * .06f, 4) } }
        val net = s.won - s.staked; val k = ThreeCard.kind(ThreeCard.value(s.you))
        if (net > 0) { haptic.performHapticFeedback(HapticFeedbackType.LongPress); store.playClip("marimba_win_note.wav", 4 + k, .4f) } else if (net < 0) store.playEffect(FoleyEffect.SOFT_TICK)
        if (k >= ThreeCard.STRAIGHT && (s.played || s.pairBack > 0)) { cheer = ThreeCard.Kinds[k] + "!"; store.playClip("glass_clink_chime.wav", k, .5f); sparks.burst(p.yourCard(1) + Offset(p.cw * p.big / 2, p.ch * p.big / 2), ThreeWin, p.cw * .7f, 22, 1.1f); tablePause(1500); cheer = null }
        if (ThreeCard.reached(s)) { tablePause(900); finished = true; store.recordVaultWin(game, s.chips, "${grouped(goal)} chips!", ThreeCard.stars(s)) }
    }

    val betting = now.phase != DECIDE; val onTable = if (now.phase == BET) now.ante + now.pair else 0
    val mine = when { now.phase == BET -> now.chips - onTable; busy && now.phase == PAID -> now.chips - now.won; else -> now.chips }
    val canAgain = now.phase == PAID && ThreeCard.canRebet(now)
    CardRoom(
        top = { m, wide -> SlimGoal(m, if (endless) "Endless · best ${grouped(view.best)}" else "Level $level · reach ${grouped(goal)}", if (endless) null else ((mine + onTable).toFloat() / goal).coerceIn(0f, 1f), listOf("chips" to grouped(mine), "ante" to grouped(if (now.phase == BET) now.ante else now.lastAnte)), wide) },
        tools = { m, wide ->
            Column(m, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (betting) CroupierChipBar(ThreeCard.Chips, now.chip, ink, wide, if (canAgain && !busy) "Deal again" else "Deal", busy || (now.phase == BET && !ThreeCard.canDeal(now)), { c -> store.playChipClink(); now = ThreeCard.chip(now, c); if (!busy) view = now }) { deal(now.phase == PAID) }
                else {
                    val fold: @Composable (Modifier) -> Unit = { LookButton("Fold", it, quiet = true, height = 56.dp) { decide(false) } }
                    val play: @Composable (Modifier) -> Unit = { LookButton("Play ${grouped(now.ante)}", it, quiet = tip == false, height = 56.dp) { decide(true) } }
                    if (wide) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { play(Modifier.fillMaxWidth()); fold(Modifier.fillMaxWidth()) }
                    else Row(Modifier.fillMaxWidth().height(64.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { fold(Modifier.weight(1f)); play(Modifier.weight(1.3f)) }
                }
                val wipe: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.AutoMirrored.Rounded.Backspace, "Clear", ready = !busy && now.phase == BET && onTable > 0) { store.playChipClink(); now = ThreeCard.clear(now); view = now } }
                val again: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.Replay, "Rebet", ready = !busy && ThreeCard.canRebet(now) && now.phase != DECIDE) { store.playChipClink(); now = ThreeCard.rebet(now); view = now } }
                val bulb: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.Lightbulb, "Hint", active = tip != null, ready = !busy && now.phase == DECIDE) { tip = ThreeCard.shouldPlay(now.you); now = now.copy(hints = now.hints + 1); store.playTap() } }
                val mode: @Composable (Modifier) -> Unit = { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !busy && now.phase != DECIDE) }
                ToolGrid(Modifier.fillMaxWidth(), wide, wipe, again, bulb, mode)
            }
        }
    ) { _ ->
        BoxWithConstraints(Modifier.fillMaxSize().clipToBounds()) {
            val area = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat()); val density = LocalDensity.current; val here = remember(area, density) { ThreePlan(area, density) }
            val art = rememberCardArt(here.cw, CardPrint.CLASSIC, CardBack.ROYAL); val bigArt = rememberCardArt((here.cw * here.big).toInt(), CardPrint.CLASSIC, CardBack.ROYAL); val seen = remember(motion) { arrayOfNulls<Any>(2) }
            SideEffect {
                plan = here
                if (seen[0] !== now || seen[1] !== here) { val f = motion.next ?: Flight(.05f); motion.next = null; motion.settle(threePlaces(here, now, f.wait), here.cw.toFloat(), jump = seen[1] !== here); seen[0] = now; seen[1] = here }
            }
            CroupierFelt(CroupierCloths.Royal, Modifier.fillMaxSize(), FeltShape.ARCH, 12.dp) { r -> threePrint(here, r, ink) }
            val settled = view === now && now.phase == PAID && !busy
            val yourValue = if (now.you.isNotEmpty()) ThreeCard.value(now.you) else -1
            Box(Modifier.fillMaxSize().semantics { contentDescription = threeWords(view) }.pointerInput(here) {
                awaitEachGesture { val down = awaitFirstDown(); val i = here.circles.indexOfFirst { (it - down.position).getDistance() < here.r * 1.35f }; if (i == 0 || i == 1) { down.consume(); place(i == 0) } }
            }) {
                Canvas(Modifier.fillMaxSize()) {
                    val k = if (settled) ThreeCard.kind(yourValue) else -1
                    croupierPays(here.pairTable, "Pair plus", (5 downTo 1).map { ThreeCard.Kinds[it].replace("Three of a kind", "Three alike") to "${ThreeCard.PairPlus[it]} to 1" }, ink, here.dp, ThreeGold, lit = if (k >= 1 && now.pairBack > 0) 5 - k else -1)
                    croupierPays(here.bonusTable, "Ante bonus", listOf(5, 4, 3).map { ThreeCard.Kinds[it].replace("Three of a kind", "Three alike") to "${ThreeCard.AnteBonus[it]} to 1" } + listOf("Dealer needs" to "Q high"), ink, here.dp, ThreeGold, lit = if (k >= 3 && now.bonusBack > 0) 5 - k else -1)
                    if (now.you.isEmpty()) { for (i in 0..2) { drawSlot(here.dealerCard(i), art); drawSlot(here.yourCard(i), bigArt) } }
                    val ph = now.phase; val bet = ph == BET
                    val amounts = if (bet) listOf(now.pair, now.ante, 0) else if (!settled) listOf(now.lastPair, now.lastAnte, if (now.played) now.lastAnte else 0) else listOf(0, 0, 0)
                    val back = listOf(now.pairBack, now.anteBack + now.bonusBack, now.playBack); val staked = listOf(now.lastPair, now.lastAnte, if (now.played) now.lastAnte else 0)
                    for (i in 0..2) croupierCircle(here.circles[i], here.r, listOf("Pair plus", "Ante", "Play")[i], amounts[i], ink, here.dp, ThreeGold, diamond = i == 0,
                        lit = if (settled && back[i] > staked[i]) glow.value else 0f, dim = if (settled && staked[i] > 0 && back[i] == 0) glow.value else 0f, ready = bet && i < 2)
                }
                CardLayer(motion, art, Modifier.fillMaxSize(), big = bigArt) { c, at -> if (settled && now.result > 0 && c in now.you && now.played) drawCardGlow(art, at, glow.value * .8f, ThreeWin) }
                val hand = now.you.isNotEmpty() && (view === now || now.phase != DECIDE)
                if (hand && view.you.isNotEmpty()) TablePill(Offset(here.you.x + (3 * here.cw * here.big + 2 * here.gap) / 2, here.you.y - 16 * here.dp), ThreeCard.name(ThreeCard.value(view.you)) + if (settled) threeOutcome(now) else "", density, if (settled && now.won > now.staked) Look.Leaf else null, big = settled && now.won > now.staked)
                if (settled && now.played || settled && now.folded) { val dv = ThreeCard.value(now.dealer); TablePill(Offset(here.size.width / 2, here.dealer.y + here.ch + 16 * here.dp), "Dealer: ${ThreeCard.name(dv)}" + if (!now.qualifies) " · no queen" else "", density, Color(0xFF2C2A5A)) }
                if (!settled && now.phase == BET && !busy && now.you.isEmpty()) TablePill(Offset(here.you.x + (3 * here.cw * here.big + 2 * here.gap) / 2, here.you.y + here.ch * here.big / 2), if (now.ante == 0) "Tap the ante to bet" else "Deal when you are ready", density)
                tip?.let { play -> if (now.phase == DECIDE) TablePill(Offset(here.size.width / 2, here.dealer.y + here.ch + 16 * here.dp), if (play) "Play: queen, six, four or better" else "Fold: below queen, six, four", density, Color(0xFF2E6F9E)) }
            }
            SparkLayer(sparks, Modifier.fillMaxSize()); Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
        }
    }
}

private fun threeOutcome(s: ThreeCardState): String { val net = s.won - s.staked; return when { s.folded -> " · folded"; net > 0 -> " · +${grouped(net)}"; net == 0 -> " · even"; else -> " · -${grouped(-net)}" } }

/** All 52 cards: the hands where they lie, the rest in the shoe. The dealer's cards turn up once you play or fold. */
private fun threePlaces(p: ThreePlan, s: ThreeCardState, wait: (Card) -> Float): List<Placed> = buildList {
    val used = HashSet<Int>(); val open = s.phase == ThreeCardPhase.PAID
    s.dealer.forEachIndexed { k, c -> used += c.id; add(Placed(c, p.dealerCard(k), open, 200 + k, wait(c), turnWait = .06f)) }
    s.you.forEachIndexed { k, c -> used += c.id; add(Placed(c, p.yourCard(k), !s.folded, 300 + k, wait(c), turnWait = .1f, tilt = (k - 1) * 3f, dim = s.folded, size = p.big)) }
    var z = 0; for (c in Cards.deck()) if (c.id !in used) { add(Placed(c, p.shoe + packStep(z, p.cw, 6), false, z)); z++ }
}

/** Printed once on the cloth: the dealer's line and the name of the game. */
private fun DrawScope.threePrint(p: ThreePlan, r: Rect, ink: TextMeasurer) {
    clothWords("Dealer", Offset(p.size.width / 2, p.dealer.y - 11 * p.dp), 13 * p.dp, ThreeGold.copy(alpha = .8f), ink, spacing = 2 * p.dp)
    clothWords("Three Card Poker", p.motto, minOf(17 * p.dp, p.size.width * .05f), ThreeGold.copy(alpha = .30f), ink, spacing = 2 * p.dp)
    for (s in listOf(-1f, 1f)) croupierLotus(Offset(p.size.width / 2 + s * p.size.width * .36f, p.motto.y), 9 * p.dp, ThreeGold.copy(alpha = .25f), 8)
}

private fun threeWords(s: ThreeCardState) = buildString {
    append("Three Card Poker. ${s.chips} chips. ")
    when (s.phase) {
        ThreeCardPhase.BET -> append("Ante ${s.ante}, pair plus ${s.pair}.")
        ThreeCardPhase.DECIDE -> append("Your cards: ${s.you.joinToString { it.words }}, ${ThreeCard.name(ThreeCard.value(s.you))}. Play or fold.")
        ThreeCardPhase.PAID -> append("You: ${ThreeCard.name(ThreeCard.value(s.you))}. Dealer: ${ThreeCard.name(ThreeCard.value(s.dealer))}. ${if (s.won > s.staked) "You win ${s.won - s.staked}." else if (s.won == s.staked) "Even." else "You lose ${s.staked - s.won}."}")
    }
}

// ==================== HOW TO PLAY ====================

private fun DrawScope.threeCloth() { drawRoundRect(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF3E63C9), Color(0xFF16267A)), center, size.maxDimension * .7f), size = size, cornerRadius = CornerRadius(size.minDimension * .08f)) }

internal val ThreeCardGuide = listOf(
    GuidePage("Ante, then three cards", "Put chips on the ante. You and the dealer each get three cards.", 3.2f) { t, ink ->
        threeCloth(); val a = artFor(size.width * .2f, ink, CardPrint.CLASSIC, CardBack.ROYAL); val cards = Cards.list("KH QH JH")
        for (k in 0..2) { drawCard(a, null, Offset(size.width * (.2f + k * .22f), size.height * .08f), 0f); drawCard(a, cards[k], Offset(size.width * (.2f + k * .22f), size.height * .5f), croupierEase(t, .6f + k * .2f, .9f + k * .2f)) }
        croupierCircle(Offset(size.width * .5f, size.height * .93f), size.width * .06f, "", if (t > .3f) 25 else 0, ink, size.width / 360f)
    },
    GuidePage("Play or fold", "Like your cards? Play with a bet as large as the ante. A good rule: play queen, six, four or better.", 3.4f) { t, ink ->
        threeCloth(); val a = artFor(size.width * .2f, ink, CardPrint.CLASSIC, CardBack.ROYAL)
        Cards.list("QS 6D 4C").forEachIndexed { k, c -> drawCard(a, c, Offset(size.width * (.2f + k * .22f), size.height * .2f)) }
        for (j in 0..1) { val c = Offset(size.width * (.32f + j * .36f), size.height * .82f); croupierCircle(c, size.width * .07f, if (j == 0) "Ante" else "Play", if (j == 0 || t > 1.4f) 25 else 0, ink, size.width / 360f, lit = if (j == 1 && t > 1.6f) .6f else 0f) }
    },
    GuidePage("Queen high to qualify", "If the dealer has less than queen high, your ante wins and the play bet comes back.", 3.4f) { t, ink ->
        threeCloth(); val a = artFor(size.width * .2f, ink, CardPrint.CLASSIC, CardBack.ROYAL)
        Cards.list("JC 8H 3S").forEachIndexed { k, c -> drawCard(a, c, Offset(size.width * (.2f + k * .22f), size.height * .18f), croupierEase(t, .4f + k * .25f, .7f + k * .25f)) }
        if (t > 1.5f) clothWords("Jack high: no game", Offset(size.width / 2, size.height * .72f), size.width * .055f, ThreeGold, ink)
    },
    GuidePage("Pair plus pays big", "The pair plus bet pays on a pair or better, up to 40 to 1, whatever the dealer has.", 3.2f) { t, ink ->
        threeCloth(); val a = artFor(size.width * .2f, ink, CardPrint.CLASSIC, CardBack.ROYAL); val g = .5f + .5f * sin(t * 4f)
        Cards.list("9S 9H 9D").forEachIndexed { k, c -> val at = Offset(size.width * (.2f + k * .22f), size.height * .14f); drawCardGlow(a, at, if (t > 1f) g else 0f, ThreeWin); drawCard(a, c, at) }
        croupierCircle(Offset(size.width * .5f, size.height * .78f), size.width * .08f, "Pair plus", 25, ink, size.width / 360f, diamond = true, lit = if (t > 1.2f) g else 0f)
    }
)

/** Three kings fanned over a betting circle. */
internal fun DrawScope.threeCardCover(ink: TextMeasurer) {
    val u = minOf(size.width, size.height); val a = artFor(u * .3f, ink, CardPrint.CLASSIC, CardBack.ROYAL); val c = Offset(center.x, center.y - u * .04f)
    drawWinGlow(c, u * .5f, .7f, Color(0xFF8FB0FF))
    Cards.list("KS KH KD").forEachIndexed { k, card -> drawCard(a, card, Offset(c.x - a.w / 2f + (k - 1) * a.w * .62f, c.y - a.h / 2f + (if (k == 1) -u * .03f else 0f)), 1f, .25f, (k - 1) * 12f) }
    drawChipPile(Offset(c.x, c.y + u * .36f), u * .08f, 125, ink, 4)
}
