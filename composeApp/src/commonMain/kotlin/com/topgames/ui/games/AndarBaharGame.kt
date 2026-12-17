package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.FastForward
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
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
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
import com.topgames.ui.*
import kotlinx.coroutines.launch
import kotlin.math.floor
import kotlin.math.sin
import kotlin.random.Random

@Composable
internal fun AndarBaharGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { AndarBaharTable(game, state, store, endless) }
}

private val AndarGold = Color(0xFFFFD98A)
/** Andar is saffron, Bahar is rose; every place also says its name, so colour is never the only sign. */
private val AndarSides = listOf(Color(0xFFE27D22), Color(0xFFC7417C))
private val AndarCounts = listOf(Color(0xFF2B8C9E), Color(0xFF2E7DB8), Color(0xFF3E64B8), Color(0xFF5A4FB0), Color(0xFF7A43A8), Color(0xFF9A3A8C))

/** Where things lie: the road along the top, the pack and the middle card, the two rows of cards, and the places to bet. */
private class AndarPlan(val size: Size, d: Density) {
    val dp: Float; val road: Rect; val cw: Int; val ch: Float; val pack: Offset; val joker: Offset; val plaque: Rect; val rows: List<Rect>; val labels: List<Rect>; val spots: List<Rect>; val flat: Boolean
    init {
        with(d) {
            dp = 1.dp.toPx(); val pad = 15.dp.toPx(); val w = size.width; val h = size.height; val g = 7.dp.toPx()
            flat = h < w * 1.05f
            road = Rect(pad, pad, w - pad, pad + minOf(44.dp.toPx(), h * .085f))
            // Wide tables put the pack and the middle card in a column at the left, so the two rows get the height.
            val roomy = w >= 480.dp.toPx()
            val spotsH = if (flat && roomy) minOf(maxOf(h * .30f, 112.dp.toPx()), 150.dp.toPx()) else if (flat) minOf(maxOf(h * .36f, 118.dp.toPx()), 170.dp.toPx()) else minOf(maxOf(h * .28f, 164.dp.toPx()), 200.dp.toPx(), h * .36f)
            val spotsTop = h - pad - spotsH
            val stage = Rect(pad, road.bottom + g, w - pad, spotsTop - g)
            val top = stage.top
            if (flat) {
                cw = minOf((stage.height - g) / 2f / CARD_RATIO, stage.width * .12f, 96.dp.toPx()).toInt().coerceAtLeast(22); ch = cw * CARD_RATIO
                pack = Offset(stage.left + cw * .05f, top + ch * .03f)
                joker = Offset(stage.left + cw * 1.25f + g, top + (stage.height - ch) / 2f)
                plaque = Rect(stage.left, pack.y + ch + 22.dp.toPx(), stage.left + cw * 1.15f, minOf(stage.bottom, pack.y + ch + 22.dp.toPx() + maxOf(ch * .6f, 44.dp.toPx())))
                val left = joker.x + cw + 2 * g; val rowGap = minOf(stage.height - 2 * ch, 44.dp.toPx()); val first = top + (stage.height - 2 * ch - rowGap) / 2
                val labelW = minOf(cw * .95f, 70.dp.toPx())
                labels = List(2) { i -> val y = first + i * (ch + rowGap); Rect(left, y + ch * .08f, left + labelW, y + ch * .92f) }
            } else {
                cw = minOf((stage.height - 2 * g) / 3f / CARD_RATIO, stage.width * .17f, 96.dp.toPx()).toInt().coerceAtLeast(22); ch = cw * CARD_RATIO
                joker = Offset(stage.center.x - cw / 2f, top)
                pack = Offset(stage.left + cw * .35f, top + ch * .06f)
                plaque = Rect(joker.x + cw + cw * .55f, top + ch * .14f, stage.right - 2 * dp, top + ch * .86f)
                val rowGap = (stage.height - 3 * ch) / 2f
                val labelW = minOf(cw * 1.05f, 78.dp.toPx())
                labels = List(2) { i -> val y = top + ch + rowGap + i * (ch + rowGap * .55f); Rect(stage.left, y + ch * .08f, stage.left + labelW, y + ch * .92f) }
            }
            rows = List(2) { i -> Rect(labels[i].right + g, labels[i].top - ch * .08f, stage.right, labels[i].top - ch * .08f + ch) }
            val s = Rect(pad, spotsTop, w - pad, h - pad)
            spots = if (flat && roomy) {
                val half = s.width * .44f; val mainW = (half - g) / 2; val cellW = (s.width - half - g - 2 * g) / 3; val cellH = (s.height - g) / 2
                List(2) { Rect(s.left + it * (mainW + g), s.top, s.left + it * (mainW + g) + mainW, s.bottom) } +
                    List(6) { k -> val c = k % 3; val r = k / 3; Rect(s.left + half + g + c * (cellW + g), s.top + r * (cellH + g), s.left + half + g + c * (cellW + g) + cellW, s.top + r * (cellH + g) + cellH) }
            } else {
                val mainH = s.height * .40f; val cellH = (s.height - mainH - 2 * g) / 2; val mainW = (s.width - g) / 2; val cellW = (s.width - 2 * g) / 3
                List(2) { Rect(s.left + it * (mainW + g), s.top, s.left + it * (mainW + g) + mainW, s.top + mainH) } +
                    List(6) { k -> val c = k % 3; val r = k / 3; val y = s.top + mainH + g + r * (cellH + g); Rect(s.left + c * (cellW + g), y, s.left + c * (cellW + g) + cellW, y + cellH) }
            }
        }
    }
    /** Card [i] of [n] in the row of [side]: spread out while there is room, then the oldest gather under the first. */
    fun fan(side: Int, i: Int, n: Int): Offset {
        val r = rows[side]; val room = r.width - cw; val most = cw * .58f; val least = cw * .25f
        val fits = floor(room / least).toInt() + 1; val first = (n - fits).coerceAtLeast(0)
        val step = if (n <= 1) 0f else if (n <= fits) minOf(most, room / (n - 1)) else least
        val k = (i - first).coerceAtLeast(0)
        return Offset(r.left + k * step + (if (i < first) -minOf(first - i, 4) * 1.2f * dp else 0f), r.top)
    }
}

@Composable
private fun AndarBaharTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<AndarBaharState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.chips >= 0 && it.bets.size == AndarBahar.SPOTS && !AndarBahar.reached(it) }
    var now by remember(session) { mutableStateOf(saved ?: AndarBahar.new(level, endless, Random.nextLong())) }
    var view by remember(session) { mutableStateOf(now) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer(160); val sparks = remember(session) { Sparks() }; val motion = remember(session) { CardMotion() }
    var busy by remember(session) { mutableStateOf(false) }; var quick by remember(session) { mutableStateOf(false) }; var hurry by remember(session) { mutableStateOf(false) }
    var shown by remember(session) { mutableStateOf(if (now.dealt) now.cards.size else 0) }; var middle by remember(session) { mutableStateOf(now.dealt) }
    var plan by remember(session) { mutableStateOf<AndarPlan?>(null) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    val glow = remember(session) { Animatable(if (now.dealt) 1f else 0f) }; val goal = AndarBahar.goal(level)

    fun deal() {
        if (busy || finished || !AndarBahar.canDeal(now)) return
        val next = AndarBahar.deal(now); now = next; busy = true; hurry = false; shown = 0; middle = false
        store.playChipClink(); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        scope.launch {
            glow.snapTo(0f); store.playCardRiffle(); tablePause(420)
            middle = true; store.playCardSlide(); tablePause(if (hurry) 120 else 640); store.playCardSnap()
            tablePause(if (hurry) 60 else 260)
            for (i in next.cards.indices) {
                shown = i + 1; store.playCardSlide()
                val last = i == next.cards.lastIndex
                // Lively: the first cards come at a steady pace, then quicker and quicker, as a dealer finds the rhythm.
                val gap = if (hurry) 90L else ((if (quick) 150 else 300) - i * (if (quick) 9 else 16)).coerceAtLeast(if (quick) 70 else 120).toLong()
                tablePause(if (last) 380 else gap)
            }
            store.playCardSnap(); view = next; busy = false
        }
    }
    fun place(spot: Int) {
        if (busy || finished) return
        val lent = now.loans; val next = AndarBahar.place(now, spot)
        if (next.loans > lent) store.showToast("The house lends you ${ChanceBank.LOAN} more chips.")
        if (next.bets != now.bets) { store.playChipClink(); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } else if (next.bets.sum() >= next.chips) store.showToast("All your chips are on the table.")
        if (now.dealt) { shown = 0; middle = false; store.playCardSlide() }
        now = next; view = next
    }
    fun change(next: AndarBaharState) { if (busy || finished) return; if (now.dealt) { shown = 0; middle = false; store.playCardSlide() }; now = next; view = next }

    // The round is shown: the winning row lights, chips are paid, the road grows.
    LaunchedEffect(session, view.round, view.dealt) {
        val s = view; val p = plan ?: return@LaunchedEffect; if (!s.dealt || finished || busy) return@LaunchedEffect
        if (endless) store.updateVaultBestScore(game, s.best)
        launch { glow.animateTo(1f, spring(dampingRatio = .5f, stiffness = 160f)) }
        val home = Offset(p.size.width / 2, p.size.height + 40 * p.dp); val house = p.pack + Offset(p.cw / 2f, p.ch / 2)
        var k = 0
        for (spot in 0 until AndarBahar.SPOTS) { val bet = s.last[spot]; if (bet == 0) continue; val back = AndarBahar.back(spot, bet, s.winner, s.cards.size); val at = p.spots[spot].center
            if (back == 0) croupierStream(sparks, at, house, bet, p.cw * .2f, ink, k * .05f, 2)
            else { croupierStream(sparks, house, at, back - bet, p.cw * .2f, ink, .1f + k * .05f, 3) { store.playChipClink() }; croupierStream(sparks, at, home, back, p.cw * .2f, ink, .75f + k * .05f, 4) }
            k++ }
        val net = s.won - s.staked
        if (net > 0) { haptic.performHapticFeedback(HapticFeedbackType.LongPress); for (step in 0..2) store.playClip("marimba_win_note.wav", 3 + step * 2 + (if (net >= s.staked * 3) 4 else 0), .36f) ; sparks.burst(p.rows[s.winner].center, AndarGold, p.cw * .6f, 14, 1f) }
        else if (s.staked > 0) store.playEffect(FoleyEffect.SOFT_TICK)
        val side = (2 until AndarBahar.SPOTS).firstOrNull { s.last[it] > 0 && s.cards.size in AndarBahar.Ranges[it - 2] }
        if (side != null && AndarBahar.Pays[side].first >= 9) { cheer = "${AndarBahar.RangeWords[side - 2]} cards pays ${AndarBahar.payWords(side)}!"; store.playClip("glass_clink_chime.wav", 0, .5f); sparks.burst(p.spots[side].center, AndarGold, p.cw * .5f, 18, 1.1f); tablePause(1500); cheer = null }
        if (AndarBahar.reached(s)) { tablePause(900); finished = true; store.recordVaultWin(game, s.chips, "${grouped(goal)} chips!", AndarBahar.stars(s)) }
    }

    val onTable = now.bets.sum(); val mine = when { busy -> now.chips - now.won; !now.dealt -> now.chips - onTable; else -> now.chips }
    CardRoom(
        top = { m, wide -> SlimGoal(m, if (endless) "Endless · best ${grouped(view.best)}" else "Level $level · reach ${grouped(goal)}", if (endless) null else ((mine + if (!now.dealt) onTable else 0).toFloat() / goal).coerceIn(0f, 1f), listOf("chips" to grouped(mine), "on the table" to grouped(if (busy) now.staked else onTable)), wide) },
        tools = { m, wide ->
            Column(m, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CroupierChipBar(AndarBahar.Chips, now.chip, ink, wide, if (busy) "Dealing" else "Deal", busy || onTable == 0, { c -> store.playChipClink(); now = AndarBahar.chip(now, c); if (!busy) view = now }) { if (busy) hurry = true else deal() }
                val wipe: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.AutoMirrored.Rounded.Backspace, "Clear", ready = !busy && onTable > 0) { store.playChipClink(); change(AndarBahar.clear(now)) } }
                val again: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.Replay, "Rebet", ready = !busy && AndarBahar.canRebet(now)) { store.playChipClink(); change(AndarBahar.rebet(now)) } }
                val fast: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.FastForward, "Quick", active = quick) { quick = !quick; store.playTap() } }
                val mode: @Composable (Modifier) -> Unit = { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !busy) }
                ToolGrid(Modifier.fillMaxWidth(), wide, wipe, again, fast, mode)
            }
        }
    ) { _ ->
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val area = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat()); val density = LocalDensity.current; val here = remember(area, density) { AndarPlan(area, density) }
            val art = rememberCardArt(here.cw, CardPrint.CLASSIC, CardBack.PETALS); val seen = remember(motion) { arrayOfNulls<Any>(4) }
            // Read while composing, not inside SideEffect: a state read only in an effect does not bring the table back here, so each
            // card of the deal would wait in the pack until the round ended and then all appear at once.
            val dealtSoFar = shown; val middleUp = middle; val table = now
            SideEffect {
                plan = here
                if (seen[0] !== table || seen[1] !== here || seen[2] != dealtSoFar || seen[3] != middleUp) {
                    motion.settle(andarPlaces(here, table, dealtSoFar, middleUp), here.cw.toFloat(), jump = seen[1] !== here); seen[0] = table; seen[1] = here; seen[2] = dealtSoFar; seen[3] = middleUp
                    AndarBaharProbe.seen(here.rows, here.joker, here.cw, here.ch, dealtSoFar, middleUp)
                }
            }
            CroupierFelt(CroupierCloths.Peacock, Modifier.fillMaxSize(), FeltShape.BOX, 12.dp) { r -> andarPrint(here, r) }
            Box(Modifier.fillMaxSize().onGloballyPositioned { AndarBaharProbe.origin = it.positionInRoot() }.semantics { contentDescription = andarWords(view, now, busy) }.pointerInput(here) {
                awaitEachGesture { val down = awaitFirstDown(); if (busy) { hurry = true; return@awaitEachGesture }; val s = here.spots.indexOfFirst { it.inflate(3 * here.dp).contains(down.position) }; if (s >= 0) { down.consume(); place(s) } }
            }) {
                val settled = view === now && now.dealt && !busy
                Canvas(Modifier.fillMaxSize()) {
                    andarRoad(here, view, ink)
                    val match = settled && now.dealt
                    croupierLotus(here.joker + Offset(here.cw / 2f, here.ch / 2), here.ch * .72f, AndarGold.copy(alpha = .30f + .35f * glow.value * if (match) 1f else 0f), 14, fill = false, line = 1.6f * here.dp)
                    if (match) drawWinGlow(here.joker + Offset(here.cw / 2f, here.ch / 2), here.ch * .9f, glow.value)
                    drawSlot(here.joker, art) { }
                    andarPlaque(here, now, if (busy) shown else if (now.dealt) now.cards.size else 0, ink)
                    for (side in 0..1) andarLabel(here, side, now.cards.take(if (busy) shown else if (now.dealt) now.cards.size else 0).filterIndexed { i, _ -> AndarBahar.side(i) == side }.size, if (settled) (if (now.winner == side) glow.value else -1f) else 0f, ink)
                    for (spot in 0 until AndarBahar.SPOTS) {
                        val amount = if (!now.dealt) now.bets[spot] else if (busy || !settled) now.last[spot] else 0
                        val won = settled && (if (spot < 2) spot == now.winner else now.cards.size in AndarBahar.Ranges[spot - 2])
                        val title = if (spot < 2) AndarBahar.Names[spot] else AndarBahar.RangeWords[spot - 2]
                        croupierSpot(here.spots[spot], title, if (spot < 2) "Pays ${AndarBahar.payWords(spot)}" else AndarBahar.payWords(spot), if (spot < 2) AndarSides[spot] else AndarCounts[spot - 2], amount, ink, here.dp,
                            lit = if (won) glow.value else 0f, dim = if (settled && !won) .5f else 0f, titleCap = if (spot < 2) 18f else 15f)
                    }
                }
                CardLayer(motion, art, Modifier.fillMaxSize()) { c, at -> if (settled && c == now.cards.lastOrNull()) drawCardGlow(art, at, glow.value, AndarGold) else if (settled && c == now.joker) drawCardGlow(art, at, glow.value * .8f, AndarGold) }
                if (settled) {
                    val w = now.winner; val n = now.cards.size; val net = now.won - now.staked
                    val money = if (now.staked == 0) "" else "\n" + if (net > 0) "You win ${grouped(net)}" else if (net == 0) "You break even" else "You lose ${grouped(-net)}"
                    TablePill(Offset(here.rows[0].center.x, (here.rows[0].bottom + here.rows[1].top) / 2), "${AndarBahar.Names[w]} wins on card $n$money", density, AndarSides[w], big = net > 0)
                } else if (!now.dealt && !busy && onTable == 0) TablePill(Offset(here.rows[0].center.x, (here.rows[0].bottom + here.rows[1].top) / 2), "Andar or Bahar?", density)
            }
            SparkLayer(sparks, Modifier.fillMaxSize()); Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
        }
    }
}

/** What the table last laid out, read by the tests to check that every dealt card is shown as it comes. */
internal object AndarBaharProbe {
    var rows: List<Rect> = emptyList(); private set
    var joker = Offset.Zero; private set
    var cw = 0; private set
    var ch = 0f; private set
    /** Cards laid out in the rows so far, and whether the middle card is turned up. */
    var shown = 0; private set
    var middle = false; private set
    /** Where the table sits on the screen; [rows] and [joker] are measured from here. */
    var origin = Offset.Zero
    fun reset() { rows = emptyList(); joker = Offset.Zero; shown = 0; middle = false }
    fun seen(rows: List<Rect>, joker: Offset, cw: Int, ch: Float, shown: Int, middle: Boolean) { this.rows = rows; this.joker = joker; this.cw = cw; this.ch = ch; this.shown = shown; this.middle = middle }
}

/** Every card of the pack: the middle card, the two rows, and the rest face down in the pack. */
private fun andarPlaces(p: AndarPlan, s: AndarBaharState, shown: Int, middle: Boolean): List<Placed> = buildList {
    val used = HashSet<Int>()
    if (s.dealt && s.joker != null) {
        val j = s.joker; used += j.id
        add(if (middle) Placed(j, p.joker, true, 400, turnWait = .08f) else Placed(j, p.pack, false, 399))
        val n = shown.coerceAtMost(s.cards.size); val inRow = IntArray(2); for (i in 0 until n) inRow[AndarBahar.side(i)]++
        val k = IntArray(2)
        for (i in 0 until n) { val c = s.cards[i]; used += c.id; val side = AndarBahar.side(i); add(Placed(c, p.fan(side, k[side], inRow[side]), true, 100 + i, turnWait = .03f, bend = if (side == 0) -.06f else .06f)); k[side]++ }
    }
    var z = 0; for (c in Cards.deck()) if (c.id !in used) { add(Placed(c, p.pack + packStep(z, p.cw, 4), false, z)); z++ }
}

/** The printed cloth: a quiet mandala, a lotus where the middle card lies, and a line round each row. */
private fun DrawScope.andarPrint(p: AndarPlan, r: Rect) {
    val ink = AndarGold.copy(alpha = .13f)
    croupierMandala(Offset(r.center.x, (p.rows[0].top + p.rows[1].bottom) / 2), minOf(r.width * .46f, (p.rows[1].bottom - p.rows[0].top) * .7f), ink)
    for (side in 0..1) { val row = p.rows[side]; drawRoundRect(Color.Black.copy(alpha = .12f), Offset(p.labels[side].left - 4 * p.dp, row.top - 5 * p.dp), Size(row.right - p.labels[side].left + 8 * p.dp, row.height + 10 * p.dp), CornerRadius(14 * p.dp))
        drawRoundRect(AndarSides[side].copy(alpha = .35f), Offset(p.labels[side].left - 4 * p.dp, row.top - 5 * p.dp), Size(row.right - p.labels[side].left + 8 * p.dp, row.height + 10 * p.dp), CornerRadius(14 * p.dp), style = Stroke(1.5f * p.dp)) }
}

/** The label at the start of a row: the side's name, its first letter, and how many cards it has. [lit] > 0 glows it, < 0 shades it. */
private fun DrawScope.andarLabel(p: AndarPlan, side: Int, cards: Int, lit: Float, ink: TextMeasurer) {
    val r = p.labels[side]; val colour = AndarSides[side]; val round = CornerRadius(r.width * .22f)
    if (lit > 0f) drawWinGlow(r.center, r.width * 1.3f, lit)
    drawRoundRect(Color.Black.copy(alpha = .3f), r.topLeft + Offset(0f, 2 * p.dp), r.size, round)
    drawRoundRect(Brush.verticalGradient(listOf(lerp(colour, Color.White, .2f), colour, lerp(colour, Color.Black, .3f)), r.top, r.bottom), r.topLeft, r.size, round)
    drawRoundRect(AndarGold, r.topLeft, r.size, round, style = Stroke((1.6f + 1.6f * lit.coerceAtLeast(0f)) * p.dp))
    val cap = minOf(r.width * .20f, 15 * p.dp)
    clothWords(AndarBahar.Names[side], Offset(r.center.x, r.top + r.height * .30f), cap, Color.White, ink, spacing = .5f * p.dp)
    drawCircle(Color.Black.copy(alpha = .25f), r.width * .2f, Offset(r.center.x, r.top + r.height * .66f))
    clothWords(if (cards == 0) AndarBahar.Names[side].take(1) else "$cards", Offset(r.center.x, r.top + r.height * .66f), cap * 1.15f, AndarGold, ink)
    if (lit < 0f) drawRoundRect(Color.Black.copy(alpha = .35f), r.topLeft, r.size, round)
}

/** The dark plate beside the middle card: how many cards have been dealt. */
private fun DrawScope.andarPlaque(p: AndarPlan, s: AndarBaharState, n: Int, ink: TextMeasurer) {
    val r = p.plaque; if (r.width < 40 * p.dp || r.height < 30 * p.dp) return
    drawRoundRect(Color.Black.copy(alpha = .32f), r.topLeft, r.size, CornerRadius(12 * p.dp)); drawRoundRect(AndarGold.copy(alpha = .5f), r.topLeft, r.size, CornerRadius(12 * p.dp), style = Stroke(p.dp))
    clothWords(if (r.width < 100 * p.dp) "Dealt" else "Cards dealt", Offset(r.center.x, r.top + r.height * .27f), minOf(12.5f * p.dp, r.width * (if (r.width < 100 * p.dp) .2f else .13f), r.height * .2f), AndarGold.copy(alpha = .85f), ink, FontWeight.Bold)
    clothWords("$n", Offset(r.center.x, r.top + r.height * .64f), minOf(r.height * .40f, 30 * p.dp), Color.White, ink)
    // The pack's label on the other side.
    clothWords("Pack", Offset(p.pack.x + p.cw / 2f, p.pack.y + p.ch + 9 * p.dp), 12.5f * p.dp, AndarGold.copy(alpha = .7f), ink, FontWeight.Bold)
}

/** The last rounds: which side won (A or B) and on which card. */
private fun DrawScope.andarRoad(p: AndarPlan, s: AndarBaharState, ink: TextMeasurer) {
    val r = p.road; drawRoundRect(Color.Black.copy(alpha = .3f), r.topLeft, r.size, CornerRadius(12 * p.dp)); drawRoundRect(AndarGold.copy(alpha = .45f), r.topLeft, r.size, CornerRadius(12 * p.dp), style = Stroke(p.dp))
    val bead = minOf(r.height * .30f, 11 * p.dp); val cell = bead * 2.5f; val cols = ((r.width - 12 * p.dp) / cell).toInt().coerceAtLeast(1)
    val shownRoad = s.road.takeLast(cols); val counts = s.counts.takeLast(cols)
    if (shownRoad.isEmpty()) { clothWords("Each round adds a bead here", r.center, 12.5f * p.dp, AndarGold.copy(alpha = .75f), ink, FontWeight.Bold); return }
    val left = r.left + 6 * p.dp + cell / 2
    shownRoad.forEachIndexed { i, w -> val c = Offset(left + i * cell, r.top + r.height * .36f); drawBead(c, bead, AndarSides[w], AndarBahar.Names[w].take(1), ink, i == shownRoad.lastIndex)
        clothWords("${counts.getOrElse(i) { 0 }}", Offset(c.x, r.bottom - r.height * .17f), minOf(10.5f * p.dp, r.height * .24f), Color.White.copy(alpha = .8f), ink, FontWeight.Bold) }
}

private fun andarWords(view: AndarBaharState, now: AndarBaharState, busy: Boolean) = buildString {
    append("Andar Bahar. ${view.chips} chips. ")
    if (!now.dealt) append("Bets: Andar ${now.bets[0]}, Bahar ${now.bets[1]}" + (2 until 8).filter { now.bets[it] > 0 }.joinToString("") { ", ${AndarBahar.RangeWords[it - 2]} cards ${now.bets[it]}" } + ". ")
    if (busy) append("Dealing.") else if (view.dealt) append("Middle card ${view.joker?.words}. ${AndarBahar.Names[view.winner]} wins on card ${view.cards.size}.")
}

// ==================== HOW TO PLAY ====================

private fun DrawScope.andarCloth() {
    drawRoundRect(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF1F86A8), Color(0xFF0B3D63)), center, size.maxDimension * .7f), size = size, cornerRadius = CornerRadius(size.minDimension * .08f))
    croupierMandala(center, size.minDimension * .42f, AndarGold.copy(alpha = .12f))
}

internal val AndarBaharGuide = listOf(
    GuidePage("The middle card", "One card is turned face up in the middle. Its rank is the one to find.", 3.2f) { t, ink ->
        andarCloth(); val a = artFor(size.width * .24f, ink, CardPrint.CLASSIC, CardBack.PETALS); val c = Offset(size.width / 2, size.height * .45f)
        croupierLotus(c, a.h * .75f, AndarGold.copy(alpha = .3f + .4f * croupierEase(t, 1f, 1.6f)), 14, line = size.width * .006f)
        drawCard(a, Cards.of("7H"), c - Offset(a.w / 2f, a.h / 2f), croupierEase(t, .5f, 1.1f), .1f)
    },
    GuidePage("Andar, then Bahar", "Cards go to Andar and Bahar in turn, Andar first.", 3.6f) { t, ink ->
        andarCloth(); val a = artFor(size.width * .16f, ink, CardPrint.CLASSIC, CardBack.PETALS); val cards = Cards.list("KS 2D 9C QH 4S JD")
        for (side in 0..1) clothWords(AndarBahar.Names[side], Offset(size.width * .13f, size.height * (.3f + side * .4f)), size.width * .05f, AndarSides[side], ink)
        cards.forEachIndexed { i, c -> val k = croupierEase(t, .3f + i * .4f, .6f + i * .4f); if (k > 0f) { val side = i % 2; val to = Offset(size.width * (.27f + (i / 2) * .13f), size.height * (.3f + side * .4f) - a.h / 2f); drawCard(a, c, Offset(size.width * .9f, -a.h.toFloat()) + (to - Offset(size.width * .9f, -a.h.toFloat())) * k, k, sin(k * 3.14f) * .6f) } }
    },
    GuidePage("The first match wins", "The side that gets a card of the same rank wins. Andar pays 9 to 10, Bahar 1 to 1.", 3.4f) { t, ink ->
        andarCloth(); val a = artFor(size.width * .2f, ink, CardPrint.CLASSIC, CardBack.PETALS); val g = .5f + .5f * sin(t * 4f)
        drawCard(a, Cards.of("7H"), Offset(size.width * .14f, size.height * .3f)); val at = Offset(size.width * .62f, size.height * .3f); drawCardGlow(a, at, if (t > .8f) g else 0f, AndarGold); drawCard(a, Cards.of("7S"), at, croupierEase(t, .3f, .8f))
        clothWords("Bahar wins", Offset(size.width / 2, size.height * .86f), size.width * .06f, AndarSides[1], ink)
    },
    GuidePage("Guess how many cards", "Bet on how many cards it takes, the match included. These pay up to 35 to 1.", 3.2f) { t, ink ->
        andarCloth(); val w = size.width * .28f; val h = size.height * .2f
        for (k in 0..5) { val r = Rect(size.width * .05f + (k % 3) * (w + size.width * .03f), size.height * (.2f + (k / 3) * .32f), size.width * .05f + (k % 3) * (w + size.width * .03f) + w, size.height * (.2f + (k / 3) * .32f) + h)
            croupierSpot(r, AndarBahar.RangeWords[k], AndarBahar.payWords(k + 2), AndarCounts[k], if (k == 3 && t > 1f) 50 else 0, ink, size.width / 320f, lit = if (k == 3 && t > 2f) .5f + .5f * sin(t * 5f) else 0f, titleCap = 15f) }
    }
)

/** The middle card in its lotus, with an Andar and a Bahar card. */
internal fun DrawScope.andarBaharCover(ink: TextMeasurer) {
    val u = minOf(size.width, size.height); val a = artFor(u * .30f, ink, CardPrint.CLASSIC, CardBack.PETALS); val c = Offset(center.x, center.y - u * .02f)
    drawWinGlow(c, u * .5f, .8f, AndarGold); croupierLotus(c, u * .36f, AndarGold.copy(alpha = .75f), 14, line = u * .012f)
    drawCard(a, Cards.of("QS"), Offset(c.x - a.w * 1.25f, c.y - a.h * .42f), 1f, .2f, -12f); drawCard(a, Cards.of("QD"), Offset(c.x + a.w * .25f, c.y - a.h * .42f), 1f, .2f, 12f)
    drawCard(a, Cards.of("QH"), Offset(c.x - a.w / 2f, c.y - a.h * .58f), 1f, .4f)
}
