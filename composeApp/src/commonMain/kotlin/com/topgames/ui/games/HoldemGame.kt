package com.topgames.ui.games

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Remove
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
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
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
import com.topgames.core.FoleyEffect
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.games.*
import com.topgames.core.games.HoldemStreet.*
import com.topgames.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

@Composable
internal fun HoldemGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { HoldemTable(game, state, store, endless) }
}

private val Win = Color(0xFFFFD45E)

/** Places round the oval: you at the bottom, the computer players along the top. */
private class HoldemPlan(val size: Size, d: Density, val seats: Int, val wide: Boolean) {
    val felt: Rect; val c: Offset; val rx: Float; val ry: Float; val r: Float; val cw: Int; val ch: Float; val gap: Float; val mine = 1.4f; val theirs = .52f; val dp: Float
    init {
        with(d) {
            dp = 1.dp.toPx(); r = minOf(size.width, size.height) * (if (wide) .062f else .058f)
            val top = r * 1.45f; val side = if (wide) r * 2.2f else r * 1.1f
            felt = Rect(side, top, size.width - side, size.height - 4.dp.toPx())
            c = Offset(felt.center.x, felt.top + felt.height * (if (wide) .44f else .43f)); rx = felt.width / 2; ry = felt.height / 2
            gap = 4.dp.toPx(); cw = minOf((felt.width * .62f - 4 * gap) / 5, felt.height * .17f / CARD_RATIO, 74.dp.toPx()).toInt().coerceAtLeast(20); ch = cw * CARD_RATIO
        }
    }
    private fun angle(i: Int): Float { val n = seats - 1; return 162f + (i - .5f) * 216f / n }
    /** Where computer player [i] (1..) sits: on the rim. */
    fun seat(i: Int): Offset { if (i == 0) return Offset(c.x, felt.bottom - ch * mine * .5f - 10 * dp); val a = angle(i) * PI.toFloat() / 180f; return Offset(felt.center.x + cos(a) * (rx - r * .2f), felt.center.y + sin(a) * (ry - r * .1f)) }
    private fun inward(i: Int, k: Float) = seat(i) + (c - seat(i)) * k
    fun board(k: Int) = Offset(c.x + (k - 2) * (cw + gap) - cw / 2f, c.y - ch / 2)
    val pile get() = Offset(c.x + cw * 1.6f, c.y - ch * 1.55f)
    fun hole(i: Int, k: Int): Offset {
        if (i == 0) { val w = cw * mine; return Offset(c.x - w * 1.02f + k * w * 1.04f, felt.bottom - cw * mine * CARD_RATIO - 12 * dp) }
        val at = inward(i, .36f) + Offset(0f, r * 1.25f); val w = cw * theirs; return Offset(at.x - w + k * w * .62f, at.y - w * CARD_RATIO / 2)
    }
    fun bet(i: Int) = if (i == 0) Offset(c.x, felt.bottom - cw * mine * CARD_RATIO - 34 * dp) else inward(i, .52f) + Offset(0f, r * .9f)
    fun tag(i: Int) = if (i == 0) Offset(c.x, felt.bottom - 8 * dp) else seat(i) + Offset(0f, r * 1.55f)
    val pot get() = Offset(c.x, c.y + ch / 2 + 22 * dp)
}

@Composable
private fun HoldemTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<HoldemState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && !Holdem.over(it) }
    var now by remember(session) { mutableStateOf(saved ?: Holdem.new(level, endless, Random.nextLong())) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer(160); val motion = remember(session) { CardMotion() }; val sparks = remember(session) { Sparks() }
    var plan by remember(session) { mutableStateOf<HoldemPlan?>(null) }; var gather by remember(session) { mutableStateOf(false) }; var busy by remember(session) { mutableStateOf(false) }
    var tip by remember(session) { mutableStateOf<Pair<Double, Holdem.Move>?>(null) }; var size by remember(session) { mutableStateOf(0) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    LaunchedEffect(motion) { motion.landed = { store.playCardSnap() } }
    val yours = now.toAct == 0 && !busy && !gather

    fun sizes(s: HoldemState): List<Int> { if (!Holdem.canRaise(s)) return emptyList(); val lo = Holdem.minTo(s); val hi = Holdem.maxTo(s); val b = Holdem.big(s); return (listOf(lo) + listOf(.5, .75, 1.0).map { s.current + (s.pot * it / b).roundToInt() * b } + hi).map { it.coerceIn(lo, hi) }.distinct().sorted() }
    fun move(next: HoldemState, sound: Boolean = true) {
        val before = now; now = next; tip = null; size = 0
        if (!sound) return
        val i = before.toAct; val said = next.seats.getOrNull(i)?.said ?: ""
        when { said == "Fold" -> store.playCardSlide(); said == "Check" -> store.playEffect(FoleyEffect.WOOD_THUD); said.isNotEmpty() -> store.playChipClink() }
        if (next.street != before.street && next.board.size > before.board.size) store.playCardSlide()
    }
    fun deal() {
        if (busy || finished || now.street != WAIT || Holdem.over(now)) return
        val lent = now.loans; busy = true; gather = true; store.playCardRiffle()
        scope.launch { tablePause(420); val next = Holdem.deal(now); if (next.loans > lent) store.showToast("The house lends you ${Holdem.LOAN} more chips."); motion.next = Flight(.04f); now = next; gather = false; busy = false; store.playChipClink() }
    }
    fun you(m: Holdem.Move) { if (!yours) return; haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); move(Holdem.play(now, m)) }
    fun help() { if (!yours || busy) return; val s = now; busy = true; store.playTap(); scope.launch { val a = withContext(Dispatchers.Default) { Holdem.advice(s) }; busy = false; if (now === s) { now = now.copy(hints = now.hints + 1); tip = a } } }

    // The computer players take their turns, quicker once you are out of the hand.
    LaunchedEffect(session, now.hand, now.moves, now.street, gather) {
        val s = now; if (gather || s.toAct <= 0) return@LaunchedEffect
        tablePause(if (!s.you.live) 260L else 620L + (s.seed + s.moves).mod(5) * 90L)
        val next = withContext(Dispatchers.Default) { Holdem.bot(s) }
        if (now === s) move(next)
    }
    // The end of a hand: chips go to the winners, faces react, and a tournament may be over.
    LaunchedEffect(session, now.hand, now.street) {
        val s = now; val p = plan; if (s.street != WAIT || s.pots.isEmpty() || p == null) return@LaunchedEffect
        tablePause(350)
        for ((k, pot) in s.pots.withIndex()) for (w in pot.winners) { val to = if (w == 0) p.bet(0) + Offset(0f, 30 * p.dp) else p.seat(w); for (j in 0..3) sparks.fly(p.pot, to, .5f, k * .25f + j * .05f, .15f, { if (j == 0) store.playChipClink() }) { q, _ -> drawChipPile(q, p.cw * .2f, listOf(25, 5, 100, 25)[j], ink, 1) } }
        if (s.pots.any { 0 in it.winners }) { store.playClip("marimba_win_note.wav", 6, .42f); haptic.performHapticFeedback(HapticFeedbackType.LongPress); sparks.burst(p.bet(0), Win, p.cw * .7f, 12, 1f) }
        if (endless) store.updateVaultBestScore(game, s.best)
        if (Holdem.won(s)) { tablePause(900); cheer = "The table is yours!"; store.playEffect(FoleyEffect.SUGAR_WIN); tablePause(1400); cheer = null; finished = true; store.recordVaultWin(game, s.you.chips, "Table won!", Holdem.stars(s)) }
        else if (Holdem.lost(s)) { tablePause(1300); finished = true; val by = s.pots.lastOrNull()?.winners?.firstOrNull()?.let { CasinoRivals[s.seats[it].who].name } ?: "The table"; store.recordVaultLoss(game, "Out of chips", "$by took the last of your chips. Shuffle up and try again.") }
    }

    val sz = sizes(now); val raiseTo = sz.getOrNull(size.coerceAtMost(sz.lastIndex)) ?: 0
    CardRoom(
        top = { m, wide -> SlimGoal(m, if (endless) "Cash table · best ${grouped(now.best)}" else "Level $level · win every chip", if (endless) null else (now.you.chips.toFloat() / (now.seats.size * Holdem.START)).coerceIn(0f, 1f), listOf("chips" to grouped(now.you.chips), "blinds" to "${Holdem.small(now.copy(hand = maxOf(1, now.hand)))}/${Holdem.big(now.copy(hand = maxOf(1, now.hand)))}"), wide) },
        tools = { m, wide ->
            Column(m, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val good = tip?.second?.kind
                if (now.street == WAIT || now.toAct != 0) {
                    val wait = now.street != WAIT
                    LookButton(if (wait) (if (now.you.live) "Waiting for others" else "You folded") else if (now.hand == 0) "Deal the first hand" else "Next hand", Modifier.fillMaxWidth(), quiet = wait, height = 54.dp) { deal() }
                } else {
                    val call = Holdem.toCall(now); val buttons: @Composable ((Float) -> Modifier, Set<Int>) -> Unit = { mod, only ->
                            if (0 in only) LookButton(if (Holdem.canCheck(now)) "Check" else "Fold", mod(1f), quiet = good != 0 && good != null || Holdem.canCheck(now), height = if (wide) 46.dp else 54.dp) { you(Holdem.Move(if (Holdem.canCheck(now)) 1 else 0)) }
                            if (1 in only && !Holdem.canCheck(now)) LookButton(if (call >= now.you.chips) "All in ${grouped(call)}" else "Call ${grouped(call)}", mod(1.1f), quiet = good != null && good != 1, height = if (wide) 46.dp else 54.dp) { you(Holdem.Move(1)) }
                            if (2 in only && raiseTo > 0) LookButton(if (raiseTo >= Holdem.maxTo(now)) "All in" else "${if (now.current == 0) "Bet" else "Raise"} ${grouped(raiseTo)}", mod(1.2f), quiet = good != null && good != 2, height = if (wide) 46.dp else 54.dp) { you(Holdem.Move(2, raiseTo)) }
                    }
                    if (wide && (1 + (if (!Holdem.canCheck(now)) 1 else 0) + (if (raiseTo > 0) 1 else 0)) > 2) Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) { Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) { buttons({ Modifier.weight(it) }, setOf(0, 1)) }; buttons({ Modifier.fillMaxWidth() }, setOf(2)) }
                    else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) { buttons({ Modifier.weight(it) }, setOf(0, 1, 2)) }
                }
                val less: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.Remove, "Less", ready = yours && size > 0) { size--; store.playChipClink() } }
                val more: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.Add, "More", ready = yours && size < sz.lastIndex) { size++; store.playChipClink() } }
                val bulb: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.Lightbulb, "Hint", active = tip != null, ready = yours) { help() } }
                val mode: @Composable (Modifier) -> Unit = { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, now.street == WAIT && !busy) }
                ToolGrid(Modifier.fillMaxWidth(), wide, less, more, bulb, mode)
            }
        }
    ) { wide ->
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val area = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat()); val density = LocalDensity.current
            val here = remember(area, density, wide, now.seats.size) { HoldemPlan(area, density, now.seats.size, wide) }
            val art = rememberCardArt(here.cw, CardPrint.BIG, CardBack.GARNET); val shown = remember(motion) { arrayOfNulls<Any>(3) }
            SideEffect {
                plan = here
                if (shown[0] !== now || shown[1] !== here || shown[2] != gather) {
                    val f = motion.next ?: Flight(.05f); motion.next = null
                    motion.settle(clubPlaces(here, now, gather), here.cw.toFloat(), jump = shown[0] == null || shown[1] !== here); shown[0] = now; shown[1] = here; shown[2] = gather
                }
            }
            val think = if (now.toAct > 0 && !gather) rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(1200, easing = LinearEasing), RepeatMode.Reverse)) else null
            val winners = if (now.street == WAIT) now.pots.flatMap { it.winners }.toSet() else emptySet()
            val five = if (now.street == WAIT) now.pots.firstOrNull { it.shown }?.five.orEmpty().toSet() else emptySet()
            with(density) { Felt(FeltLook.CLUB, Modifier.offset(here.felt.left.toDp(), here.felt.top.toDp()).size(here.felt.width.toDp(), here.felt.height.toDp()), FeltShape.OVAL, 12.dp) }
            Box(Modifier.fillMaxSize().semantics { contentDescription = clubWords(now) }) {
                Canvas(Modifier.fillMaxSize()) {
                    clothWords("Hold'em Club", Offset(here.c.x, here.c.y - here.ch * .5f - 14.dp.toPx()).let { if (it.y < here.pile.y + here.ch + 4.dp.toPx()) Offset(it.x, -999f) else it }, 12.dp.toPx(), Color(0xFFE9C46A).copy(alpha = .45f), ink, spacing = 2.dp.toPx())
                    for (k in 0..4) drawRoundRect(Color.White.copy(alpha = .10f), here.board(k), Size(here.cw.toFloat(), here.ch), CornerRadius(here.cw * .1f), style = Stroke(1.2f.dp.toPx()))
                    for (i in 1 until now.seats.size) rival(here, now, i, if (now.toAct == i) think?.value ?: 0f else 0f, i in winners, ink)
                    for (i in now.seats.indices) { val x = now.seats[i]; if (x.bet > 0) { drawChipPile(here.bet(i), here.cw * .22f, x.bet, ink, 5); betWords(here.bet(i) + Offset(here.cw * .42f, 0f), grouped(x.bet), ink) } }
                    button(here.bet(now.button) + Offset(-here.cw * .55f, here.cw * .15f), here.cw * .17f)
                    yourTag(here, now, ink)
                }
                CardLayer(motion, art, Modifier.fillMaxSize()) { c, at -> if (c in five) drawCardGlow(art, at, .9f, Win) }
                if (now.pot > 0 && now.street != WAIT) TablePill(here.pot, "Pot ${grouped(now.pot)}", density)
                if (now.street == WAIT && now.pots.isNotEmpty()) {
                    val main = now.pots.first(); val w = main.winners.first()
                    TablePill(here.pot + Offset(0f, here.ch * .95f), (if (w == 0) "You win" else "${CasinoRivals[now.seats[w].who].name} wins") + " ${grouped(now.pots.filter { w in it.winners }.sumOf { it.amount / it.winners.size })}" + if (main.shown) " · ${PokerHands.name(main.value)}" else "", density, if (w == 0) Look.Leaf else Color(0xFF3C2A4E), big = w == 0)
                }
                tip?.let { (e, m) -> TablePill(here.bet(0) - Offset(0f, 28.dp.value * density.density), "${when (m.kind) { 0 -> "Fold"; 1 -> if (Holdem.canCheck(now)) "Check" else "Call"; else -> "Raise" }} · ${(e * 100).roundToInt()}% to win", density, Color(0xFF2E6F9E)) }
            }
            SparkLayer(sparks, Modifier.fillMaxSize()); Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
        }
    }
}

/** Every card: the pile, the board, the hands; folded cards go back face down to the pile. */
private fun clubPlaces(p: HoldemPlan, s: HoldemState, gather: Boolean): List<Placed> = buildList {
    val all = Cards.deck()
    if (gather || s.hand == 0) { all.forEachIndexed { k, c -> add(Placed(c, p.pile + packStep(k, p.cw, 6), false, k, size = .8f)) }; return@buildList }
    val onTable = HashSet<Int>(); var z = 200
    s.board.forEachIndexed { k, c -> onTable += c.id; add(Placed(c, p.board(k), true, z++, k * .12f, turnWait = .04f)) }
    val n = s.seats.size; val order = (1..n).map { (s.button + it) % n }
    for (i in s.seats.indices) {
        val x = s.seats[i]; if (x.cards.isEmpty() || x.folded) continue
        x.cards.forEachIndexed { k, c -> onTable += c.id; val up = Holdem.showing(s, i); val deal = (k * n + order.indexOf(i)) * .07f
            add(Placed(c, p.hole(i, k), up, 300 + i * 4 + k, deal, tilt = if (i == 0) (k - .5f) * 6f else (k - .5f) * 10f, size = if (i == 0) p.mine else if (up && s.street == WAIT) .7f else p.theirs, dim = s.street == WAIT && s.pots.none { i in it.winners } && s.pots.any { it.shown })) }
    }
    var k = 0; for (c in all) if (c.id !in onTable) add(Placed(c, p.pile + packStep(k, p.cw, 6), false, k++, size = .8f))
}

private fun DrawScope.betWords(at: Offset, text: String, ink: TextMeasurer) { val m = ink.measure(text, TextStyle(Color.White, fontSize = (13.dp.toPx() / density).sp / fontScale, fontWeight = FontWeight.Black)); drawRoundRect(Color.Black.copy(alpha = .45f), Offset(at.x - 3.dp.toPx(), at.y - m.size.height / 2f - 1.dp.toPx()), Size(m.size.width + 6.dp.toPx(), m.size.height + 2.dp.toPx()), CornerRadius(m.size.height / 2f)); drawText(m, topLeft = Offset(at.x, at.y - m.size.height / 2f)) }

/** The dealer's puck: white with a gold star. */
private fun DrawScope.button(c: Offset, r: Float) {
    drawCircle(Color.Black.copy(alpha = .3f), r, c + Offset(0f, r * .18f)); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White, Color(0xFFE6E0D4)), c - Offset(r * .3f, r * .3f), r * 1.4f), r, c); drawCircle(Win, r * .82f, c, style = Stroke(r * .1f))
    val star = Path(); for (k in 0 until 10) { val a = (-90f + k * 36f) * PI.toFloat() / 180f; val d = if (k % 2 == 0) r * .55f else r * .24f; val q = c + Offset(cos(a) * d, sin(a) * d); if (k == 0) star.moveTo(q.x, q.y) else star.lineTo(q.x, q.y) }; star.close(); drawPath(star, Color(0xFFD9A02A))
}

/** A computer player: figure, name and chips, and what they just did. */
private fun DrawScope.rival(p: HoldemPlan, s: HoldemState, i: Int, think: Float, won: Boolean, ink: TextMeasurer) {
    val x = s.seats[i]; val at = p.seat(i); val who = CasinoRivals[x.who % CasinoRivals.size]
    if (x.out) { drawCircle(Color.Black.copy(alpha = .18f), p.r, at); return }
    val mood = when { won -> 1f; x.folded -> -.3f; s.street == WAIT && s.pots.any { it.shown } && x.live -> -.6f; else -> .15f }
    drawRival(x.who, at, p.r, mood, think, shut = x.folded && s.street != WAIT)
    if (won) drawWinGlow(at, p.r * 2.2f, .7f)
    // Name and chips on a small cream plate.
    val t = p.tag(i); val name = ink.measure(who.name, TextStyle(Look.Ink, fontSize = (13.dp.toPx() / density).sp / fontScale, fontWeight = FontWeight.Black)); val chips = ink.measure(if (x.allIn && s.street != WAIT) "All in" else grouped(x.chips), TextStyle(Look.Plum, fontSize = (13.dp.toPx() / density).sp / fontScale, fontWeight = FontWeight.Bold))
    val w = maxOf(name.size.width, chips.size.width) + 14.dp.toPx(); val h = name.size.height + chips.size.height + 2.dp.toPx()
    drawRoundRect(Color.Black.copy(alpha = .25f), Offset(t.x - w / 2, t.y - h / 2 + 2.dp.toPx()), Size(w, h), CornerRadius(10.dp.toPx()))
    drawRoundRect(if (s.toAct == i) Win else Look.Cream, Offset(t.x - w / 2, t.y - h / 2), Size(w, h), CornerRadius(10.dp.toPx()))
    drawText(name, topLeft = Offset(t.x - name.size.width / 2f, t.y - h / 2 + 1.dp.toPx())); drawText(chips, topLeft = Offset(t.x - chips.size.width / 2f, t.y - h / 2 + name.size.height))
    // A speech bubble for the last move.
    val said = when (x.said) { "Raise", "Bet" -> if (x.bet > 0) "${x.said} ${grouped(x.bet)}" else x.said; "Call" -> "Call"; "Small blind", "Big blind" -> ""; else -> x.said }
    if (said.isNotEmpty()) {
        val m = ink.measure(said, TextStyle(Color(0xFF2B1D24), fontSize = (13.dp.toPx() / density).sp / fontScale, fontWeight = FontWeight.Black)); val bw = m.size.width + 14.dp.toPx(); val bh = m.size.height + 6.dp.toPx()
        val right = at.x < p.c.x; val low = at.y > p.c.y - p.ch
        val bx = if (low) (at.x - bw / 2).coerceIn(2.dp.toPx(), size.width - bw - 2.dp.toPx()) else if (right) at.x + p.r * .7f else at.x - p.r * .7f - bw; val by = if (low) at.y - p.r * 1.45f - bh else at.y - p.r * 1.9f
        val colour = when (x.said) { "Fold" -> Color(0xFFE9E3EE); "Check", "Call" -> Color.White; else -> Color(0xFFFFE7A0) }
        drawRoundRect(Color.Black.copy(alpha = .2f), Offset(bx, by + 2.dp.toPx()), Size(bw, bh), CornerRadius(bh / 2)); drawRoundRect(colour, Offset(bx, by), Size(bw, bh), CornerRadius(bh / 2))
        drawText(m, topLeft = Offset(bx + 7.dp.toPx(), by + 3.dp.toPx()))
    }
}

private fun DrawScope.yourTag(p: HoldemPlan, s: HoldemState, ink: TextMeasurer) {
    val x = s.you; if (x.cards.isEmpty()) return
    val words = when { s.street == WAIT && s.pots.any { 0 in it.winners } -> ""; x.folded -> "You folded"; x.allIn -> "You are all in"; s.toAct == 0 -> "Your turn"; else -> "" }
    if (words.isNotEmpty()) { val m = ink.measure(words, TextStyle(Look.Ink, fontSize = (13.dp.toPx() / density).sp / fontScale, fontWeight = FontWeight.Black)); val w = m.size.width + 16.dp.toPx(); val h = m.size.height + 6.dp.toPx(); val t = Offset(p.c.x + p.cw * p.mine * 1.2f + w / 2, p.hole(0, 0).y + p.ch * p.mine * .5f)
        drawRoundRect(if (s.toAct == 0) Win else Look.Cream, Offset(t.x - w / 2, t.y - h / 2), Size(w, h), CornerRadius(h / 2)); drawText(m, topLeft = Offset(t.x - m.size.width / 2f, t.y - m.size.height / 2f)) }
}

private fun clubWords(s: HoldemState) = buildString {
    append("Hold'em. You have ${s.you.chips} chips. ")
    if (s.you.cards.isNotEmpty()) append("Your cards: ${s.you.cards.joinToString { it.words }}. ")
    if (s.board.isNotEmpty()) append("On the table: ${s.board.joinToString { it.words }}. ")
    if (s.pot > 0) append("Pot ${s.pot}. ")
    if (s.toAct == 0) append("Your turn, ${Holdem.toCall(s)} to call.")
}

// ==================== HOW TO PLAY ====================

private fun ease(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
private fun DrawScope.garnet(w: Float, ink: TextMeasurer) = artFor(w, ink, CardPrint.BIG, CardBack.GARNET)
private fun DrawScope.cloth() { drawRoundRect(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF2E9A68), Color(0xFF0E5434)), center, size.maxDimension * .7f), size = size, cornerRadius = CornerRadius(size.height * .45f)); drawRoundRect(Color(0xFF2B1F22), size = size, cornerRadius = CornerRadius(size.height * .45f), style = Stroke(size.minDimension * .04f)) }

internal val HoldemGuide = listOf(
    GuidePage("Two cards are yours", "You and the computer players each get two cards. Only you can see yours.", 3.2f) { t, ink ->
        cloth(); val a = garnet(size.width * .2f, ink)
        drawCard(a, Cards.of("AH"), Offset(size.width * .3f, size.height * .3f), ease(t, .5f, .9f), 0f, -6f); drawCard(a, Cards.of("KH"), Offset(size.width * .5f, size.height * .3f), ease(t, .8f, 1.2f), 0f, 6f)
        drawRival(1, Offset(size.width * .14f, size.height * .2f), size.width * .07f, .2f); drawRival(2, Offset(size.width * .86f, size.height * .2f), size.width * .07f, .2f, think = .5f + .5f * sin(t * 3f))
    },
    GuidePage("Five cards to share", "Five cards come face up in the middle: three, then one, then one. Everyone uses them.", 3.6f) { t, ink ->
        cloth(); val a = garnet(size.width * .15f, ink); val b = Cards.list("QH JH 4C TH 9S")
        for (k in 0..4) { val at = k < 3 && t > .5f || k == 3 && t > 1.6f || k == 4 && t > 2.5f; val w = if (k < 3) ease(t, .5f + k * .12f, .8f + k * .12f) else if (k == 3) ease(t, 1.6f, 1.9f) else ease(t, 2.5f, 2.8f); drawCard(a, b[k], Offset(size.width * (.11f + k * .16f), size.height * .32f), if (at) w else 0f) }
    },
    GuidePage("Bet, call or fold", "On your turn, check or bet when nothing is owed, otherwise call, raise or fold.", 3.4f) { t, ink ->
        cloth(); val k = ease(t, .6f, 1.4f)
        drawChipPile(Offset(size.width * .5f, size.height * (.78f - .38f * k)), size.width * .06f, 60, ink, 4)
        for ((j, w) in listOf("Fold", "Call 20", "Raise 60").withIndex()) { val c = Offset(size.width * (.2f + j * .3f), size.height * .85f); drawRoundRect(if (j == 2 && t > .4f) Color(0xFF7A3F9E) else Color(0xFFFFF4DF), c - Offset(size.width * .13f, size.height * .07f), Size(size.width * .26f, size.height * .14f), CornerRadius(size.height * .07f)); clothWords(w, c, size.width * .045f, if (j == 2 && t > .4f) Color.White else Color(0xFF3F1B45), ink) }
    },
    GuidePage("Best five cards win", "At the end, the best five of your two and the shared five takes the pot. Win every chip to win the table.", 3.6f) { t, ink ->
        cloth(); val a = garnet(size.width * .14f, ink); val b = Cards.list("QH JH 4C TH 9S"); val glow = .5f + .5f * sin(t * 4f)
        for (k in 0..4) { val at = Offset(size.width * (.13f + k * .155f), size.height * .16f); if (k != 2) drawCardGlow(a, at, glow, Win); drawCard(a, b[k], at, 1f, 0f, 0f, if (k == 2) .5f else 0f) }
        for ((k, c) in Cards.list("AH KH").withIndex()) { val at = Offset(size.width * (.36f + k * .16f), size.height * .55f); drawCardGlow(a, at, glow, Win); drawCard(a, c, at) }
    }
)

/** An ace and king of hearts with chips. */
internal fun DrawScope.holdemCover(ink: TextMeasurer) {
    val u = minOf(size.width, size.height); val a = garnet(u * .34f, ink); val c = Offset(center.x, center.y - u * .03f)
    drawWinGlow(c, u * .5f, .6f, Color(0xFF7FE0A8))
    drawCard(a, Cards.of("AS"), Offset(c.x - a.w * .9f, c.y - a.h / 2), 1f, .2f, -10f); drawCard(a, Cards.of("AH"), Offset(c.x - a.w * .15f, c.y - a.h / 2 - u * .02f), 1f, .3f, 8f)
    drawChipPile(Offset(c.x + u * .32f, c.y + u * .28f), u * .085f, 125, ink, 5); drawChipPile(Offset(c.x - u * .3f, c.y + u * .3f), u * .075f, 30, ink, 4)
}
