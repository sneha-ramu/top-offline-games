package com.topgames.ui.games

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallSplit
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.KeyboardDoubleArrowUp
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.PanTool
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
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
import com.topgames.core.games.Club21.Move
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

@Composable
internal fun Club21Game(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { Club21Table(game, state, store, endless) }
}

private val Cloth = Color(0xFFF6E3A6)

/** Places on one table. */
private class ClubPlan(val size: Size, d: Density) {
    val cw: Int; val ch: Float; val r: Float; val rack: Float; val dealer: Offset; val you: Float; val ring: Float; val shoe: Offset; val tray: Offset; val arc: Float; private val edge: Float
    init {
        with(d) {
            edge = BaizeRim.toPx() + 6.dp.toPx(); val w = size.width; val h = size.height; cw = minOf(w * .225f, h * .285f / CARD_RATIO, 112.dp.toPx()).toInt().coerceAtLeast(20); ch = cw * CARD_RATIO; r = minOf(cw * .42f, h * .085f); rack = edge + minOf(24.dp.toPx(), h * .06f)
            val spare = (h - rack - edge - 2 * ch - 2 * r - 22.dp.toPx()).coerceAtLeast(0f)
            dealer = Offset(w / 2, rack + 6.dp.toPx() + ch / 2 + spare * .12f); ring = h - edge - r - 4.dp.toPx() - spare * .04f; you = ring - r - 12.dp.toPx() - ch / 2 - spare * .10f
            arc = (dealer.y + ch / 2 + you - ch / 2) / 2; shoe = Offset(w - edge - cw * .42f, rack + cw * .34f); tray = Offset(edge + cw * .30f, -ch)
        }
    }
    fun handX(i: Int, n: Int) = size.width * (2 * i + 1) / (2 * n)
    fun handSize(n: Int) = when (n) { 1 -> 1f; 2 -> minOf(1f, size.width / 2 / (cw * 1.9f)); else -> minOf(1f, size.width / 3 / (cw * 1.7f)) }
    /** Middle of card [i] of [count], fanned round [c] within [room]. */
    fun fan(c: Offset, i: Int, count: Int, room: Float, k: Float): Offset { val step = minOf(cw * k * (if (count == 2) .56f else .40f), (room - cw * k) / (count - 1).coerceAtLeast(1)); return Offset(c.x + (i - (count - 1) / 2f) * step, c.y - i * cw * k * .03f) }
    private fun corner(c: Offset) = Offset((c.x - cw / 2f).roundToInt().toFloat(), (c.y - ch / 2f).roundToInt().toFloat())
    fun places(s: Club21State, wait: (Card) -> Float, swept: Boolean): List<Placed> = buildList {
        val wide = this@ClubPlan.size.width; var z = 0; val open = s.phase == Club21Phase.HOUSE || s.phase == Club21Phase.PAID
        s.dealer.forEachIndexed { i, c -> add(if (swept) Placed(c, corner(tray), false, z++, i * .03f) else Placed(c, corner(fan(dealer, i, s.dealer.size, wide * .60f, 1f)), i != 1 || open, z++, wait(c), -.04f, turnWait = .10f)) }
        s.hands.forEachIndexed { h, hand -> val n = s.hands.size; val k = handSize(n); hand.cards.forEachIndexed { i, c -> add(if (swept) Placed(c, corner(tray), false, z++, .05f + i * .03f) else Placed(c, corner(fan(Offset(handX(h, n), you), i, hand.cards.size, wide / n * .92f, k)), true, z++, wait(c), .06f, turnWait = .10f, dim = n > 1 && s.phase == Club21Phase.PLAY && h != s.active, size = k)) } }
    }
    val shoeAt get() = corner(shoe)
}

@Composable
private fun Club21Table(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<Club21State>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.chips >= 0 }
    var now by remember(session) { mutableStateOf(saved ?: Club21.new(level, endless, Random.nextLong()).let { Club21.put(it, 25) }) }
    // What the numbers on the table show: follows [now] once the cards have landed.
    var view by remember(session) { mutableStateOf(now) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer(128); val motion = remember(session) { CardMotion() }; val sparks = remember(session) { Sparks() }
    var plan by remember(session) { mutableStateOf<ClubPlan?>(null) }; var tip by remember(session) { mutableStateOf<Move?>(null) }; var swept by remember(session) { mutableStateOf(false) }; var chipsGone by remember(session) { mutableStateOf(false) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    val calm = view === now && !swept && !finished; val goal = Club21.goal(level)
    LaunchedEffect(motion) { motion.landed = { store.playCardSnap() } }

    fun chipDown(amount: Int, i: Int) { val p = plan ?: return; val to = Offset(p.size.width / 2, p.ring - i * p.r * .16f); sparks.fly(Offset(p.size.width * (.16f + .17f * Club21.Chips.indexOf(amount)), p.size.height + p.r * 1.5f), to, .34f, bend = .12f) { at, _ -> drawChip(at, p.r * .9f, amount, ink) } }
    fun bet(chip: Int) {
        if (!calm || !Club21.canBet(now, chip)) { if (now.phase == Club21Phase.BET) store.showToast("You have ${grouped(now.chips)} chips."); return }
        store.playChipClink(); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); val i = now.chipsDown.size; chipDown(chip, i.coerceAtMost(7)); val next = Club21.put(now, chip); now = next; scope.launch { delay(300); view = now }
    }
    fun act(m: Move) {
        if (!calm) return
        val next = when (m) { Move.HIT -> Club21.hit(now); Move.STAND -> Club21.stand(now); Move.DOUBLE -> Club21.double(now); Move.SPLIT -> Club21.split(now) }; if (next === now) return
        tip = null; if (m != Move.STAND) store.playCardSlide() else store.playTap(); if (m == Move.DOUBLE || m == Move.SPLIT) store.playChipClink(); if (m == Move.HIT || m == Move.DOUBLE) motion.next = Flight(.05f)
        if (m == Move.SPLIT) { val known = now.hands.flatMap { it.cards }.toSet(); motion.next = Flight(.05f) { c -> if (c in known) 0f else .34f } }
        now = next
    }
    fun deal() {
        if (!calm) return
        if (now.phase == Club21Phase.PAID) { scope.launch { swept = true; store.playCardSlide(); delay(340); val lent = now.loans; now = Club21.again(now); view = now; swept = false; chipsGone = false; if (now.loans > lent) store.showToast("The house lends you ${Club21.LOAN} more chips."); store.playChipClink() }; return }
        if (now.bet < Club21.LEAST) { store.showToast("Put some chips in the ring first."); return }
        val next = Club21.deal(now); if (next === now) return
        if (next.seed != now.seed) store.playCardRiffle()
        val order = listOf(next.hands[0].cards[0], next.dealer[0], next.hands[0].cards[1], next.dealer[1]); motion.next = Flight(.05f) { order.indexOf(it).coerceAtLeast(0) * .19f }; scope.launch { repeat(4) { store.playCardSlide(); delay(190) } }
        now = next
    }
    // The numbers follow when the cards lie on the table.
    LaunchedEffect(now) { if (view !== now) { delay(if (now.hands.size == 1 && now.hands[0].cards.size == 2 && view.hands.isEmpty()) 1000L else if (now.phase == Club21Phase.BET) 0L else if (now.hands.size != view.hands.size) 760L else 430L); view = now } }
    // The dealer plays, one card after the other.
    LaunchedEffect(session, view) {
        if (view !== now || now.phase != Club21Phase.HOUSE) return@LaunchedEffect
        delay(if (now.dealer.size == 2) 520 else 380); store.playCardSlide(); motion.next = Flight(-.05f); now = if (Club21.mustDraw(now)) Club21.draw(now) else Club21.settle(now)
    }
    // Paying out: what is won comes from the rack, what is lost goes there, the rest comes home.
    LaunchedEffect(session, view.phase) {
        if (view.phase != Club21Phase.PAID || finished) return@LaunchedEffect
        val p = plan ?: return@LaunchedEffect; val s = now; val net = Club21.net(s); val n = s.hands.size; val bank = Offset(p.size.width / 2, p.rack * .7f); val home = Offset(p.size.width * .2f, p.size.height + p.r)
        val natural = s.hands.any { Club21.natural(it) && it.back > it.bet }
        if (natural) { cheer = "Blackjack!"; store.playEffect(FoleyEffect.SUGAR_WIN); sparks.burst(Offset(p.size.width / 2, p.you), Color(0xFFFFE08A), p.cw * .8f, 26, 1.2f); haptic.performHapticFeedback(HapticFeedbackType.LongPress) } else if (net > 0) { store.playClip("marimba_win_note.wav", 6, .4f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
        delay(560); chipsGone = true
        s.hands.forEachIndexed { i, h ->
            val at = Offset(p.handX(i, n), p.ring); val chips = Club21.stack(h.bet).take(8)
            if (h.back == 0) chips.forEachIndexed { k, c -> sparks.fly(at - Offset(0f, k * p.r * .16f), bank, .42f, k * .03f, .10f) { q, _ -> drawChip(q, p.r * .9f, c, ink) } }
            else { val win = Club21.stack(h.back - h.bet).take(8); win.forEachIndexed { k, c -> sparks.fly(bank, at + Offset(p.r * 1.5f, -k * p.r * .16f), .38f, k * .04f, -.12f, { store.playChipClink() }) { q, _ -> drawChip(q, p.r * .9f, c, ink) }; sparks.fly(at + Offset(p.r * 1.5f, -k * p.r * .16f), home, .42f, .40f + k * .04f + .25f, .10f) { q, _ -> drawChip(q, p.r * .9f, c, ink) } }
                chips.forEachIndexed { k, c -> sparks.fly(at - Offset(0f, k * p.r * .16f), home, .42f, .65f + k * .03f, .10f) { q, _ -> drawChip(q, p.r * .9f, c, ink) } } }
        }
        store.playChipClink(); if (endless) store.updateVaultBestScore(game, s.best); delay(700); cheer = null
        if (Club21.reached(s)) { delay(500); finished = true; store.recordVaultWin(game, s.chips, "${grouped(goal)} chips!", Club21.stars(s)) }
    }
    fun help() { val a = Club21.advice(now) ?: return; if (!calm) return; now = now.copy(hints = now.hints + 1); view = now; tip = a; store.playTap(); scope.launch { delay(3000); tip = null } }

    val stakes = if (view.phase == Club21Phase.BET) now.bet else view.hands.sumOf { it.bet } + view.insured; val mine = if (now.phase == Club21Phase.BET) now.chips - now.bet else if (view.phase == Club21Phase.PAID) view.chips else now.chips
    CardRoom(
        top = { m, wide -> SlimGoal(m, if (endless) "Endless · best ${grouped(now.best)}" else "Level $level · reach ${grouped(goal)}", if (endless) null else (if (view.phase == Club21Phase.PAID) view.chips else mine + stakes) / goal.toFloat(), listOf("chips" to grouped(mine), "bet" to grouped(if (chipsGone) 0 else stakes)), wide) },
        tools = { m, wide ->
            Column(m, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AnimatedContent(when { view.phase == Club21Phase.HOUSE -> Club21Phase.PLAY; else -> view.phase }, Modifier.fillMaxWidth(), { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) }) { phase ->
                    when (phase) {
                        Club21Phase.BET -> Surface(shape = RoundedCornerShape(22.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 6.dp) {
                            val tray: @Composable (Modifier) -> Unit = { t -> Row(t, horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) { for (c in Club21.Chips) { val can = Club21.canBet(now, c); Canvas(Modifier.size(if (wide) 44.dp else 52.dp).graphicsLayer { alpha = if (can) 1f else .35f }.clip(CircleShape).clickable(onClickLabel = "Bet $c") { bet(c) }.semantics { contentDescription = "Chip of $c" }) { drawChip(center, size.width * .45f, c, ink) } } } }
                            if (wide) Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { tray(Modifier.fillMaxWidth()); LookButton("Deal", Modifier.fillMaxWidth(), height = 48.dp) { deal() } }
                            else Row(Modifier.height(64.dp).padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) { tray(Modifier.weight(1f)); LookButton("Deal", Modifier.width(104.dp), height = 48.dp) { deal() } }
                        }
                        Club21Phase.INSURE -> Surface(shape = RoundedCornerShape(22.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 6.dp) {
                            val half = now.hands.firstOrNull()?.let { it.bet / 2 } ?: 0
                            Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("The dealer shows an ace. Insure against blackjack?", Modifier.padding(horizontal = 4.dp), fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { LookButton("No", Modifier.weight(1f), height = 46.dp) { if (calm) { store.playTap(); now = Club21.insure(now, false) } }; LookButton("For $half", Modifier.weight(1f), quiet = true, height = 46.dp) { if (calm) { store.playChipClink(); now = Club21.insure(now, true) } } }
                            }
                        }
                        Club21Phase.PAID -> Box(Modifier.fillMaxWidth().height(64.dp), contentAlignment = Alignment.Center) { if (!Club21.reached(now)) LookButton("Next hand", Modifier.fillMaxWidth().height(58.dp), height = 58.dp) { deal() } }
                        else -> {
                            val on = calm && now.phase == Club21Phase.PLAY
                            val hit: @Composable (Modifier) -> Unit = { ActTile(it, Icons.Rounded.Add, "Hit", Color(0xFF2E9E63), on, tip == Move.HIT, tip != null && tip != Move.HIT, wide) { act(Move.HIT) } }; val stand: @Composable (Modifier) -> Unit = { ActTile(it, Icons.Rounded.PanTool, "Stand", Color(0xFFD2473F), on, tip == Move.STAND, tip != null && tip != Move.STAND, wide) { act(Move.STAND) } }
                            val double: @Composable (Modifier) -> Unit = { ActTile(it, Icons.Rounded.KeyboardDoubleArrowUp, "Double", Color(0xFF3A78C9), on && Club21.canDouble(now), tip == Move.DOUBLE, tip != null && tip != Move.DOUBLE, wide) { act(Move.DOUBLE) } }; val split: @Composable (Modifier) -> Unit = { ActTile(it, Icons.AutoMirrored.Rounded.CallSplit, "Split", Color(0xFF8A55B8), on && Club21.canSplit(now), tip == Move.SPLIT, tip != null && tip != Move.SPLIT, wide) { act(Move.SPLIT) } }
                            ToolGrid(Modifier.fillMaxWidth(), wide, hit, stand, double, split)
                        }
                    }
                }
                val back: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.AutoMirrored.Rounded.Undo, "Take back", ready = calm && now.phase == Club21Phase.BET && now.chipsDown.isNotEmpty()) { now = Club21.take(now); view = now; store.playChipClink() } }
                val bulb: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.Lightbulb, "Hint", active = tip != null, ready = calm && now.phase == Club21Phase.PLAY) { help() } }
                val mode: @Composable (Modifier) -> Unit = { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, calm) }
                if (!wide) ToolGrid(Modifier.fillMaxWidth(), false, back, bulb, mode) else if (view.phase == Club21Phase.BET) ToolGrid(Modifier.fillMaxWidth(), true, back, mode) else ToolGrid(Modifier.fillMaxWidth(), true, bulb, mode)
            }
        }
    ) { _ ->
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val area = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat()); val density = LocalDensity.current; val here = remember(area, density) { ClubPlan(area, density) }; val art = rememberCardArt(here.cw, CardPrint.CLASSIC, CardBack.GARNET); val shown = remember(motion) { arrayOfNulls<Any>(3) }; val focus = remember { FocusRequester() }
            SideEffect {
                plan = here
                if (shown[0] !== now || shown[1] !== here || shown[2] != swept) {
                    val f = motion.next ?: Flight(.05f); motion.next = null; val places = here.places(now, f.wait, swept)
                    if (shown[0] == null || shown[1] !== here) motion.settle(places, here.cw.toFloat(), jump = true)
                    else { for (p in places) if (!motion.has(p.card)) motion.put(p.card, here.shoeAt, false, 0); motion.settle(places, here.cw.toFloat()) }
                    shown[0] = now; shown[1] = here; shown[2] = swept
                }
            }
            LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
            Baize(BaizeColour.GREEN, Modifier.fillMaxSize(), mark = null); ClubCloth(here, view.hands.size.coerceAtLeast(1), ink, Club21.full(now))
            Box(Modifier.fillMaxSize().semantics { contentDescription = clubWords(view) }.focusRequester(focus).onKeyEvent { e -> if (e.type != KeyEventType.KeyDown) false else when (e.key) { Key.H -> { act(Move.HIT); true }; Key.S -> { act(Move.STAND); true }; Key.D -> { act(Move.DOUBLE); true }; Key.P -> { act(Move.SPLIT); true }; Key.Enter, Key.Spacebar -> { if (now.phase == Club21Phase.BET || now.phase == Club21Phase.PAID) deal(); true }; else -> false } }.focusable()) {
                val pulse = if (view.hands.size > 1 && view.phase == Club21Phase.PLAY) rememberInfiniteTransition().animateFloat(.35f, 1f, infiniteRepeatable(tween(700, easing = LinearEasing), RepeatMode.Reverse)) else null
                Canvas(Modifier.fillMaxSize()) {
                    // Where the cards will lie.
                    if (now.hands.isEmpty()) for (y in listOf(here.dealer.y, here.you)) for (q in 0..1) drawRoundRect(Cloth.copy(alpha = .22f), Offset(area.width / 2 + (q - .5f) * here.cw * .56f - here.cw / 2f, y - here.ch / 2), Size(here.cw.toFloat(), here.ch), CornerRadius(here.cw * .08f), style = Stroke(1.5.dp.toPx()))
                    // Chips in the ring.
                    if (!chipsGone) { if (view.phase == Club21Phase.BET) pile(Offset(area.width / 2, here.ring), here.r, if (view.chipsDown.size <= 8) view.chipsDown else Club21.stack(view.bet).take(8), ink) else view.hands.forEachIndexed { i, h -> pile(Offset(here.handX(i, view.hands.size), here.ring), here.r, Club21.stack(h.bet).take(8), ink) }
                        if (view.insured > 0) pile(Offset(area.width * .5f - here.cw * 1.5f, here.arc), here.r * .8f, Club21.stack(view.insured).take(5), ink) }
                    pulse?.let { k -> val x = here.handX(view.active, view.hands.size); drawOval(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFF0B0).copy(alpha = .35f * k.value + .1f), Color.Transparent), Offset(x, here.you), here.cw * 1.1f), Offset(x - here.cw * 1.1f, here.you - here.cw * 1.1f), Size(here.cw * 2.2f, here.cw * 2.2f)) }
                }
                CardLayer(motion, art, Modifier.fillMaxSize())
                if (!chipsGone) { if (view.phase == Club21Phase.BET) { if (view.bet > 0) Total(Offset(area.width / 2 + here.r * 2.0f, here.ring), grouped(view.bet), null, density) } else view.hands.forEachIndexed { i, h -> val alone = view.hands.size == 1; Total(Offset(here.handX(i, view.hands.size) + if (alone) here.r * 2.0f else 0f, here.ring + if (alone) 0f else here.r * .80f), grouped(h.bet), null, density) } }
                if (!swept && view.dealer.isNotEmpty()) { val all = view.phase == Club21Phase.HOUSE || view.phase == Club21Phase.PAID; val cards = if (all) view.dealer else view.dealer.take(1); val t = Club21.total(cards); Total(Offset(here.dealer.x, here.dealer.y + here.ch / 2), if (all && Club21.natural(Club21Hand(cards, 0))) "Blackjack" else "${t.first}", if (t.first > 21) Color(0xFFD2473F) else null, density) }
                if (!swept) view.hands.forEachIndexed { i, h ->
                    val t = Club21.total(h.cards); val won = h.back > h.bet
                    val words = when { h.back < 0 -> if (Club21.natural(h)) "Blackjack" else if (t.first > 21) "${t.first}: too many" else if (t.second && t.first != 21 && !h.stood) "${t.first - 10} or ${t.first}" else "${t.first}"; won -> "+${grouped(h.back - h.bet)}"; h.back == h.bet -> "Even"; t.first > 21 -> "${t.first}: too many"; else -> "${t.first}" }
                    Total(Offset(here.handX(i, view.hands.size), here.you + here.ch / 2 * here.handSize(view.hands.size)), words, if (won) Color(0xFF2A8F58) else if (t.first > 21) Color(0xFFD2473F) else null, density, won)
                }
            }
            SparkLayer(sparks, Modifier.fillMaxSize()); Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
        }
    }
}

/** A total on a small card, centred on the lower edge of the hand. */
@Composable
private fun Total(at: Offset, text: String, colour: Color?, d: Density, big: Boolean = false) = with(d) {
    Box(Modifier.offset(at.x.toDp() - 80.dp, at.y.toDp() - 14.dp).width(160.dp), contentAlignment = Alignment.Center) {
        Surface(shape = CircleShape, color = colour ?: Look.Cream, contentColor = if (colour != null) Color.White else Look.Ink, shadowElevation = 5.dp) { Text(text, Modifier.padding(horizontal = 12.dp, vertical = 3.dp), fontSize = if (big) 18.sp else 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.Black, maxLines = 1) }
    }
}

@Composable
private fun ActTile(modifier: Modifier, icon: ImageVector, label: String, colour: Color, ready: Boolean, tip: Boolean, others: Boolean, low: Boolean, onClick: () -> Unit) {
    val touch = remember { MutableInteractionSource() }; val k by animateFloatAsState(if (tip) 1.06f else 1f, spring(dampingRatio = .4f, stiffness = 300f)); val on by animateFloatAsState(if (!ready) 0f else if (others) .28f else 1f, tween(160))
    Surface(onClick = onClick, enabled = ready, interactionSource = touch, modifier = modifier.height(if (low) 54.dp else 64.dp).graphicsLayer { scaleX = k; scaleY = k }.pressSink(touch), shape = RoundedCornerShape(20.dp), color = lerp(Look.CreamDeep, colour, on), contentColor = lerp(Look.InkSoft, Color.White, on), shadowElevation = if (ready) 6.dp else 1.dp, border = if (tip) BorderStroke(4.dp, Color(0xFFFFD45E)) else null) {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) { Icon(icon, null, Modifier.size(24.dp)); Text(label, fontSize = 14.sp, lineHeight = 17.sp, fontWeight = FontWeight.Black, maxLines = 1) }
    }
}

private fun DrawScope.pile(at: Offset, r: Float, chips: List<Int>, ink: TextMeasurer) = chips.forEachIndexed { i, c -> drawChip(at - Offset(0f, i * r * .16f), r * .9f, c, ink, i == chips.lastIndex) }

/** What is printed on the cloth, the chip rack and the shoe. */
@Composable
private fun ClubCloth(p: ClubPlan, hands: Int, ink: TextMeasurer, full: Float) {
    Spacer(Modifier.fillMaxSize().drawWithCache {
        val w = size.width; val gold = Cloth; val room = p.you - p.dealer.y - p.ch; val line = (w * .0035f).coerceAtLeast(1f)
        val cap = minOf(w * .052f, room * .22f, p.cw * .30f)
        onDrawBehind {
            // Letters along a bow.
            fun bow(text: String, y: Float, s: Float, color: Color) { val radius = w * 1.05f; val c = Offset(w / 2, y - radius); val parts = text.map { ink.measure(it.toString(), TextStyle(color, fontSize = (s / density).sp / fontScale, fontWeight = FontWeight.Black)) }; val wide = parts.sumOf { it.size.width.toDouble() }.toFloat() * 1.06f; var x = -wide / 2; for (t in parts) { val q = t.size.width * 1.06f; val a = -(x + q / 2) / radius; rotate(a * 180f / PI.toFloat(), c) { drawText(t, topLeft = Offset(w / 2 - t.size.width / 2f, y - t.size.height / 2f)) }; x += q } }
            if (cap > 11.dp.toPx() && room > cap * 1.6f) { bow("Blackjack pays 3 to 2", p.arc - cap * (if (room > cap * 4f) .55f else 0f), cap, gold.copy(alpha = .80f)); if (room > cap * 4f) { bow("Dealer stands on 17", p.arc + cap * .95f, cap * .66f, Color.White.copy(alpha = .60f)); for (dy in listOf(-cap * 1.75f, cap * 1.95f)) { val r = w * 1.05f; val y = p.arc + dy; drawArc(gold.copy(alpha = .55f), 90f - 21f, 42f, false, Offset(w / 2 - r, y - 2 * r), Size(2 * r, 2 * r), style = Stroke(line)) } } }
            for (i in 0 until hands) { val c = Offset(p.handX(i, hands), p.ring); drawCircle(Color.Black.copy(alpha = .10f), p.r * 1.16f, c); drawCircle(gold.copy(alpha = .75f), p.r * 1.16f, c, style = Stroke(line * 1.6f)); drawCircle(gold.copy(alpha = .35f), p.r * 1.02f, c, style = Stroke(line)); if (i == 0 && hands == 1) for (q in 0..3) drawPip(q, c + Offset(cos(q * PI.toFloat() / 2 + PI.toFloat() / 4), sin(q * PI.toFloat() / 2 + PI.toFloat() / 4)) * p.r * .52f, p.r * .34f, gold, alpha = .4f) }
            rack(p); shoe(p, full)
        }
    })
}

/** The bank's chips, standing on edge in a wooden rack. */
private fun DrawScope.rack(p: ClubPlan) {
    val top = BaizeRim.toPx() - 2.dp.toPx(); val h = p.rack - top; val w = minOf(size.width * .46f, p.cw * 2.6f); val x0 = size.width / 2 - w / 2
    drawRoundRect(Color.Black.copy(alpha = .30f), Offset(x0 - h * .08f, top + h * .10f), Size(w + h * .16f, h), CornerRadius(h * .22f)); drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF8A5530), Color(0xFF4E2A15)), top, top + h), Offset(x0, top), Size(w, h), CornerRadius(h * .22f))
    val n = 5; val cell = w * .94f / n; val tones = listOf(Color(0xFFD8364A), Color(0xFF1F9D63), Color(0xFF23242E), Color(0xFF7B45B8), Color(0xFFD8364A))
    for (i in 0 until n) { val x = x0 + w * .03f + i * cell; val m = cell * .06f; drawRoundRect(Color.Black.copy(alpha = .45f), Offset(x + m, top + h * .16f), Size(cell - 2 * m, h * .68f), CornerRadius(h * .12f)); val k = 13; val s = (cell - 4 * m) / k; for (j in 0 until k - (i * 2) % 3) { val cx = x + 2 * m + j * s; drawRoundRect(Brush.verticalGradient(listOf(lerp(tones[i], Color.White, .30f), tones[i], lerp(tones[i], Color.Black, .35f)), top + h * .2f, top + h * .8f), Offset(cx, top + h * .20f), Size(s * .82f, h * .60f), CornerRadius(s * .3f)); drawRect(Color.White.copy(alpha = .85f), Offset(cx, top + h * (.40f + .06f * (j % 2))), Size(s * .82f, h * .14f)) } }
}

/** The box the cards come from. */
private fun DrawScope.shoe(p: ClubPlan, full: Float) {
    val w = p.cw * .86f; val h = w * .74f; val x = p.shoe.x - w / 2; val y = p.shoe.y - h / 2
    drawRoundRect(Color.Black.copy(alpha = .30f), Offset(x - w * .02f, y + h * .10f), Size(w * 1.06f, h), CornerRadius(w * .10f)); drawRoundRect(Brush.linearGradient(listOf(Color(0xFF5A3A6E), Color(0xFF2B1838)), Offset(x, y), Offset(x + w, y + h)), Offset(x, y), Size(w, h), CornerRadius(w * .10f))
    val deep = h * .46f * full.coerceIn(.2f, 1f); for (i in 0..5) drawRoundRect(if (i % 2 == 0) Color(0xFFF6EEDC) else Color(0xFFD9CDB4), Offset(x + w * .12f, y + h * .12f + deep * i / 6f), Size(w * .76f, deep / 5f), CornerRadius(w * .02f))
    drawRoundRect(Color(0xFF8E2540), Offset(x + w * .10f, y + h * .12f + deep), Size(w * .80f, h * .30f), CornerRadius(w * .05f)); drawRoundRect(Color(0xFFF6EEDC), Offset(x + w * .10f, y + h * .12f + deep), Size(w * .80f, h * .30f), CornerRadius(w * .05f), style = Stroke(w * .025f)); drawRoundRect(Color.White.copy(alpha = .28f), Offset(x + w * .03f, y + h * .04f), Size(w * .94f, h * .92f), CornerRadius(w * .08f), style = Stroke(w * .018f))
}

private fun clubWords(s: Club21State) = buildString {
    append("Club 21. "); when (s.phase) { Club21Phase.BET -> append("Your bet is ${s.bet}. "); else -> { val all = s.phase == Club21Phase.HOUSE || s.phase == Club21Phase.PAID; append("Dealer: ${(if (all) s.dealer else s.dealer.take(1)).joinToString { it.words }}${if (all) ", total ${Club21.total(s.dealer).first}" else " and a hidden card"}. "); s.hands.forEachIndexed { i, h -> append("Your hand${if (s.hands.size > 1) " ${i + 1}" else ""}: ${h.cards.joinToString { it.words }}, total ${Club21.total(h.cards).first}. ") } } }
    append("${s.chips} chips.")
}

// ==================== HOW TO PLAY ====================

private fun ease(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
private fun between(a: Offset, b: Offset, k: Float) = a + (b - a) * k
private fun hump(k: Float) = sin(k * PI.toFloat())
private fun DrawScope.cardFor(w: Float, ink: TextMeasurer) = artFor(w, ink, CardPrint.CLASSIC, CardBack.GARNET)
private fun DrawScope.tag(c: Offset, text: String, s: Float, ink: TextMeasurer, color: Color = Color(0xFF4A2A63)) { val t = ink.measure(text, TextStyle(Color.White, fontSize = (s / density).sp / fontScale, fontWeight = FontWeight.Black)); val w = t.size.width + s * 1.1f; val h = t.size.height + s * .25f; drawRoundRect(Color.Black.copy(alpha = .2f), c - Offset(w / 2, h / 2 - s * .12f), Size(w, h), CornerRadius(h / 2)); drawRoundRect(color, c - Offset(w / 2, h / 2), Size(w, h), CornerRadius(h / 2)); drawText(t, topLeft = c - Offset(t.size.width / 2f, t.size.height / 2f)) }

internal val Club21Guide = listOf(
    GuidePage("Get closer to 21", "Beat the dealer without going over. Pictures count ten, an ace counts one or eleven.", 3.6f) { t, ink ->
        val a = cardFor(size.width * .23f, ink); val y = size.height * .24f; val x = size.width * .20f; val from = Offset(size.width * .95f, -a.h * .4f)
        drawCard(a, Cards.of("KS"), Offset(x, y), 1f, 0f, -3f); drawCard(a, Cards.of("5H"), Offset(x + a.w * .60f, y), 1f, 0f, 0f); val k = ease(t, .9f, 1.5f); if (k > 0f) drawCard(a, Cards.of("6D"), between(from, Offset(x + a.w * 1.20f, y), k), k, hump(k), 3f * k)
        tag(Offset(x + a.w * 1.1f, y + a.h * 1.14f), if (k < 1f) "15" else "21", size.width * .062f, ink, if (k < 1f) Color(0xFF4A2A63) else Color(0xFF2A8F58))
    },
    GuidePage("Hit or stand", "Hit takes one more card. Stand keeps what you have, then the dealer draws up to 17.", 3.8f) { t, ink ->
        val a = cardFor(size.width * .19f, ink); val x = size.width * .24f; val y = size.height * .08f; val turn = ease(t, .8f, 1.2f); val k = ease(t, 1.6f, 2.1f); drawCard(a, Cards.of("QD"), Offset(x, y)); drawCard(a, Cards.of("6C"), Offset(x + a.w * .62f, y), turn); if (k > 0f) drawCard(a, Cards.of("9S"), between(Offset(size.width, -a.h.toFloat()), Offset(x + a.w * 1.24f, y), k), k, hump(k))
        tag(Offset(size.width * .84f, y + a.h * .5f), if (turn < .5f) "10" else if (k < 1f) "16" else "25", size.width * .055f, ink, if (k < 1f) Color(0xFF4A2A63) else Color(0xFFD2473F)); val b = size.height * .52f; drawCard(a, Cards.of("TH"), Offset(x, b)); drawCard(a, Cards.of("8S"), Offset(x + a.w * .62f, b)); tag(Offset(size.width * .84f, b + a.h * .5f), "18", size.width * .055f, ink, if (k < 1f) Color(0xFF4A2A63) else Color(0xFF2A8F58))
    },
    GuidePage("Double and split", "Double your bet for exactly one more card. Split a pair into two hands.", 3.4f) { t, ink ->
        val a = cardFor(size.width * .22f, ink); val y = size.height * .16f; val k = ease(t, .8f, 1.4f); val c = size.width / 2 - a.w / 2; val r = size.width * .065f
        for (q in listOf(-1f, 1f)) { val x = c + q * a.w * (.28f + .72f * k); drawCard(a, Cards.of(if (q < 0) "8S" else "8H"), Offset(x, y)); val m = ease(t, 1.6f + q * .15f, 2.1f + q * .15f); if (m > 0f) drawCard(a, Cards.of(if (q < 0) "3D" else "TC"), between(Offset(size.width, -a.h.toFloat()), Offset(x + a.w * .42f, y + a.h * .05f), m), m, hump(m)); drawChip(Offset(size.width / 2 + q * a.w * 1.1f * k, size.height * .78f), r, 25, ink) }
    },
    GuidePage("Win chips", "Ace and ten is blackjack and pays 3 to 2. Run out, and the house lends you more.", 3.2f) { t, ink ->
        val a = cardFor(size.width * .24f, ink); val y = size.height * .12f; val x = size.width * .30f; drawCard(a, Cards.of("AS"), Offset(x, y), 1f, .2f, -7f); drawCard(a, Cards.of("KH"), Offset(x + a.w * .66f, y), ease(t, .3f, .8f), .2f, 7f); val r = size.width * .065f; val at = Offset(size.width * .5f, size.height * .84f)
        for (i in 0..1) drawChip(at - Offset(r * 1.3f, i * r * .2f), r, 100, ink, i == 1); for (i in 0..2) { val k = ease(t, 1.0f + i * .14f, 1.5f + i * .14f); if (k > 0f) drawChip(between(Offset(size.width * .9f, -r * 2), at + Offset(r * 1.3f, -i * r * .2f), k), r, if (i < 2) 100 else 25, ink) }
    }
)

/** Ace and king with a pile of chips. */
internal fun DrawScope.club21Cover(ink: TextMeasurer) {
    val u = minOf(size.width, size.height); val a = cardFor(u * .42f, ink); val c = Offset(center.x, center.y - u * .04f)
    drawCard(a, Cards.of("AS"), Offset(c.x - a.w * .86f, c.y - a.h / 2), 1f, .3f, -11f); drawCard(a, Cards.of("KH"), Offset(c.x - a.w * .14f, c.y - a.h / 2), 1f, .3f, 9f)
    val r = u * .115f; for ((i, v) in listOf(500, 100, 25).withIndex()) { val x = c.x + (i - 1) * r * 1.75f; val y = c.y + u * .36f + (if (i == 1) r * .25f else 0f); for (k in 0..(2 - i % 2)) drawChip(Offset(x, y - k * r * .22f), r, v, ink, k == 2 - i % 2) }
}
