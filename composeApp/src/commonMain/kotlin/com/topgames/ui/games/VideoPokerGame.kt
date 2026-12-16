package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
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
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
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
import androidx.compose.ui.unit.sp
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.games.*
import com.topgames.core.games.VideoPokerPhase.*
import com.topgames.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

@Composable
internal fun VideoPokerGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { PokerMachine(game, state, store, endless) }
}

private val Gold = Color(0xFFFFD45E)
private val GoldPale = Color(0xFFFFE9A8)
private val Glass = Color(0xFF16226A)
private val GlassDeep = Color(0xFF060A2A)
private val RedColumn = Color(0xFFC8243E)

/** What the five places show: the hand, or the double's open card and four closed ones. */
private fun slots(s: VideoPokerState): List<Card?> = if (s.phase == DOUBLE || s.phase == DOUBLED) listOf(s.dealer) + s.picks else if (s.hand.isEmpty()) List(5) { null } else s.hand
private fun faceUp(s: VideoPokerState, i: Int) = when (s.phase) { DOUBLE -> i == 0; DOUBLED -> true; else -> s.hand.isNotEmpty() }

/** Places inside the machine. */
private class MachinePlan(val size: Size, d: Density, val wide: Boolean) {
    val rim: Float; val title: Float; val screen: Rect; val table: Rect; val rowH: Float; val cw: Float; val ch: Float; val gap: Float; val cardsTop: Float; val line: Float; val readout: Rect; val tag: Float
    /** The pay table in two halves showing only the coins bet: on wide screens, and wherever the full table would squeeze the cards. */
    val split: Boolean
    init {
        with(d) {
            rim = 12.dp.toPx(); title = minOf(34.dp.toPx(), size.height * .08f); val pad = 8.dp.toPx(); gap = 6.dp.toPx()
            screen = Rect(rim + 4.dp.toPx(), rim + title, size.width - rim - 4.dp.toPx(), size.height - rim - 4.dp.toPx())
            line = 30.dp.toPx(); tag = 22.dp.toPx(); val read = 30.dp.toPx()
            readout = Rect(screen.left + pad, screen.bottom - pad - read, screen.right - pad, screen.bottom - pad)
            val across = minOf((screen.width - 2 * pad - 4 * gap) / 5, (if (wide) 150 else 120).dp.toPx())
            fun rowsFor(n: Int) = (screen.height * (if (n == 5) .30f else .42f) / n).coerceIn(15.dp.toPx(), 28.dp.toPx())
            fun cardFor(n: Int) = minOf(across, (readout.top - 4.dp.toPx() - tag - (screen.top + pad + rowsFor(n) * n + line)) / CARD_RATIO)
            split = wide || cardFor(10) < across * .85f
            val rows = if (split) 5 else 10
            rowH = rowsFor(rows)
            table = Rect(screen.left + pad, screen.top + pad, screen.right - pad, screen.top + pad + rowH * rows)
            val room = readout.top - 4.dp.toPx() - tag - (table.bottom + line)
            cw = cardFor(rows); ch = cw * CARD_RATIO
            cardsTop = table.bottom + line + (room - ch) * .45f
        }
    }
    fun card(i: Int) = Offset(screen.center.x + (i - 2) * (cw + gap) - cw / 2, cardsTop)
    fun cardRect(i: Int) = Rect(card(i), Size(cw, ch + tag))
    val message get() = Offset(screen.center.x, table.bottom + line / 2 + 2f)
}

@Composable
private fun PokerMachine(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<VideoPokerState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.chips >= 0 }
    var now by remember(session) { mutableStateOf(saved ?: VideoPoker.new(level, endless, Random.nextLong())) }
    var view by remember(session) { mutableStateOf(now) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer(160); val sparks = remember(session) { Sparks() }
    val shown = remember(session) { mutableStateListOf(*slots(now).toTypedArray()) }; val up = remember(session) { List(5) { Animatable(if (faceUp(now, it)) 1f else 0f) } }
    var busy by remember(session) { mutableStateOf(false) }; var tip by remember(session) { mutableStateOf<Int?>(null) }; var thinking by remember(session) { mutableStateOf(false) }
    var cheer by remember(session) { mutableStateOf<String?>(null) }; val counted = remember(session) { Animatable(if (now.phase == PAID || now.phase == DOUBLED) now.win.toFloat() else 0f) }
    var plan by remember(session) { mutableStateOf<MachinePlan?>(null) }; val goal = VideoPoker.goal(level)

    /** Turns the cards that change, one after the other, and lets the screen follow afterwards. */
    fun show(next: VideoPokerState, gap: Long = 75L) {
        val before = slots(now); now = next; busy = true; tip = null
        val target = slots(next); val first = if (next.phase == DOUBLED) next.picked + 1 else -1
        scope.launch {
            coroutineScope {
                var k = 0
                for (i in (listOf(first) + (0..4)).filter { it >= 0 }.distinct()) {
                    val change = target[i] != shown[i] || faceUp(next, i) != (up[i].value > .5f) || before[i] != target[i]
                    if (!change) continue
                    val wait = if (first >= 0 && i != first) 520L + k * 90L else k * gap; k++
                    launch {
                        tablePause(wait); if (up[i].value > 0f) { store.playCardSlide(); up[i].animateTo(0f, tween(110)) }
                        shown[i] = target[i]
                        if (faceUp(next, i)) { tablePause(40); up[i].animateTo(1f, tween(170)); store.playCardSnap() }
                    }
                }
            }
            view = next; busy = false
        }
    }
    fun deal() {
        if (busy || finished) return
        if (now.phase == HOLD) { store.playTap(); show(VideoPoker.draw(now), 90L); return }
        if (!VideoPoker.canDeal(now)) return
        val lent = now.loans; val next = VideoPoker.deal(now); if (next.loans > lent) store.showToast("The house lends you ${VideoPoker.LOAN} more chips.")
        store.playChipClink(); scope.launch { counted.snapTo(0f) }; show(next)
    }
    fun hold(i: Int) { if (busy || now.phase != HOLD) return; now = VideoPoker.hold(now, i); view = now; store.playClip("card_flip_snap_02.wav", if (now.held and (1 shl i) != 0) 2 else 0, .45f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
    fun pick(i: Int) { if (busy || now.phase != DOUBLE) return; store.playTap(); show(VideoPoker.pick(now, i)) }
    fun double() { if (busy || !VideoPoker.canDouble(now)) return; store.playChipClink(); show(VideoPoker.double(now)) }
    fun collect() { if (busy) return; if (now.phase == PAID || now.phase == DOUBLED) { now = VideoPoker.collect(now); view = now } }
    fun bet(change: (VideoPokerState) -> VideoPokerState) { if (busy || finished || now.phase == HOLD || now.phase == DOUBLE) return; val next = change(VideoPoker.collect(now)); if (next != now) { store.playChipClink(); now = next; view = now } }
    fun help() {
        if (busy || now.phase != HOLD || thinking) return
        val s = now; thinking = true; store.playTap()
        scope.launch { val mask = withContext(Dispatchers.Default) { VideoPoker.bestHold(s.wild, s.hand, s.coins) }; thinking = false; if (now.hand == s.hand && now.phase == HOLD) { now = now.copy(hints = now.hints + 1); view = now; tip = mask } }
    }

    // A win: the meter counts up, the row lights, the bulbs chase.
    LaunchedEffect(session, view.phase, view.hands, view.doubles) {
        val s = view; if (s.phase != PAID && s.phase != DOUBLED || finished) return@LaunchedEffect
        if (endless) store.updateVaultBestScore(game, s.best)
        if (s.win > 0) {
            val big = s.phase == PAID && s.kind >= (if (s.wild) 5 else 7)
            store.playClip("marimba_win_note.wav", if (s.phase == DOUBLED) 7 else (s.kind * 2).coerceAtMost(12), .45f)
            haptic.performHapticFeedback(if (big) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove)
            plan?.let { p -> if (big || s.phase == DOUBLED && s.win > s.stake) for (i in 0..4) sparks.burst(p.card(i) + Offset(p.cw / 2, p.ch / 2), if (i % 2 == 0) Gold else Color(0xFFFF7A9A), p.cw * .5f, if (big) 16 else 8, 1.1f) }
            if (big) { cheer = VideoPoker.words(s.wild)[s.kind] + "!"; store.playClip("glass_clink_chime.wav", 0, .5f) }
            val start = counted.value; val steps = ((s.win - start) / s.coin.toFloat()).roundToInt().coerceIn(1, 24)
            launch { repeat(steps) { tablePause(55); if (it % 3 == 0) store.playChipClink() } }
            counted.animateTo(s.win.toFloat(), tween((steps * 55).coerceIn(250, 1300), easing = LinearEasing))
            if (big) { tablePause(900); cheer = null }
        } else counted.snapTo(0f)
        if (VideoPoker.reached(s)) { tablePause(700); finished = true; store.recordVaultWin(game, s.chips, "${grouped(goal)} chips!", VideoPoker.stars(s)) }
    }

    val words = VideoPoker.words(view.wild)
    CardRoom(
        top = { m, wide -> SlimGoal(m, if (endless) "Endless · best ${grouped(now.best)}" else "Level $level · reach ${grouped(goal)}", if (endless) null else (view.chips.toFloat() / goal), listOf("chips" to grouped(view.chips), "bet" to grouped(now.bet)), wide) },
        tools = { m, wide ->
            Column(m, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val betting = now.phase != HOLD && now.phase != DOUBLE
                Surface(shape = RoundedCornerShape(22.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 6.dp) {
                    val tray: @Composable (Modifier) -> Unit = { t -> ChipTray(VideoPoker.Coins, now.coin, { betting && it <= now.chips.coerceAtLeast(VideoPoker.Coins[0]) }, ink, t, if (wide) 44.dp else 46.dp) { c -> bet { s -> VideoPoker.coin(s, c) } } }
                    val coins: @Composable (Modifier) -> Unit = { t -> LookButton("Bet ${now.coins}", t, quiet = true, height = 48.dp) { bet { s -> VideoPoker.more(s) } } }
                    val main: @Composable (Modifier) -> Unit = { t -> LookButton(if (now.phase == HOLD) "Draw" else if (now.phase == DOUBLE) "Pick" else "Deal", t, height = 48.dp) { if (now.phase != DOUBLE) deal() } }
                    if (wide) Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { tray(Modifier.fillMaxWidth()); coins(Modifier.fillMaxWidth()); main(Modifier.fillMaxWidth()) }
                    else Row(Modifier.height(64.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) { tray(Modifier.weight(1.1f)); coins(Modifier.weight(1f)); main(Modifier.weight(1f)) }
                }
                val bulb: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.Lightbulb, if (thinking) "Thinking" else "Hint", active = tip != null || thinking, ready = !busy && now.phase == HOLD) { help() } }
                val kind: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.Style, if (now.wild) "Deuces" else "Jacks", ready = !busy && betting) { bet { s -> VideoPoker.wild(s, !s.wild) }; store.showToast(if (now.wild) "Deuces Wild: every two is wild." else "Jacks or Better: a pair of jacks pays.") } }
                val mode: @Composable (Modifier) -> Unit = { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !busy) }
                ToolGrid(Modifier.fillMaxWidth(), wide, bulb, kind, mode)
            }
        }
    ) { wide ->
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val area = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat()); val density = LocalDensity.current; val here = remember(area, density, wide) { MachinePlan(area, density, wide) }
            SideEffect { plan = here }
            val art = rememberCardArt(here.cw.toInt(), CardPrint.CLASSIC, CardBack.NIGHT); val focus = remember { FocusRequester() }
            LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
            val celebrate = (view.phase == PAID || view.phase == DOUBLED) && view.win > 0 && !busy
            val pulse = if (celebrate || tip != null) rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart)) else null
            val lit = if (view.phase == PAID && view.kind > 0) view.kind else if (view.phase == HOLD && view.kind > 0) view.kind else 0
            Cabinet(here, view.wild, ink)
            val onPress by rememberUpdatedState<(Offset) -> Unit>({ p -> val i = (0..4).firstOrNull { here.cardRect(it).inflate(here.gap / 2).contains(p) }; if (i != null) { if (now.phase == HOLD) hold(i) else if (now.phase == DOUBLE && i > 0) pick(i - 1) } })
            Box(Modifier.fillMaxSize().semantics { contentDescription = machineWords(view, now) }.focusRequester(focus).onKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) false else when (e.key) {
                    Key.One, Key.Two, Key.Three, Key.Four, Key.Five -> { val i = listOf(Key.One, Key.Two, Key.Three, Key.Four, Key.Five).indexOf(e.key); if (now.phase == HOLD) hold(i) else if (now.phase == DOUBLE && i > 0) pick(i - 1); true }
                    Key.Enter, Key.Spacebar -> { deal(); true }; Key.H -> { help(); true }; else -> false
                }
            }.focusable().pointerInput(here) { awaitEachGesture { val down = awaitFirstDown(); down.consume(); onPress(down.position) } }) {
                Canvas(Modifier.fillMaxSize()) {
                    val t = pulse?.value ?: 0f
                    bulbs(here, if (celebrate) t else -1f)
                    payTable(here, view.wild, now.coins, lit, if (view.phase == PAID) .65f + .35f * sin(t * 2 * PI.toFloat()) else .45f, ink)
                    // The five places.
                    for (i in 0..4) {
                        val at = here.card(i); val held = now.phase == HOLD && now.held and (1 shl i) != 0; val lift = if (held) 5.dp.toPx() else 0f
                        val glow = tip?.let { if (it and (1 shl i) != 0) .55f + .45f * sin(t * 2 * PI.toFloat()) else 0f } ?: 0f
                        drawRoundRect(Color.Black.copy(alpha = .25f), at, Size(here.cw, here.ch), CornerRadius(art.round))
                        val card = shown[i]; val k = up[i].value
                        val dim = if ((view.phase == PAID || view.phase == BET) && !busy && view.hand.isNotEmpty() && view.kind > 0 && !winning(view, i)) .55f else if (view.phase == BET && view.hand.isNotEmpty()) .35f else if (view.phase == DOUBLED && !busy && i != view.picked + 1 && i != 0) .45f else 0f
                        drawCardGlow(art, at - Offset(0f, lift), glow, Color(0xFF7CFFB0))
                        drawCard(art, card, at - Offset(0f, lift), if (card == null) 0f else k, 0f, 0f, dim)
                        if (!held && glow > 0f) underTag(Rect(at.x, at.y + here.ch + 3.dp.toPx(), at.x + here.cw, at.y + here.ch + here.tag), "Keep", Color(0xFF2E8F5E), ink)
                        if (held) heldTag(Rect(at.x, at.y + here.ch + 3.dp.toPx() - lift * .2f, at.x + here.cw, at.y + here.ch + here.tag), ink)
                        if (now.phase == DOUBLE || view.phase == DOUBLED) if (i == 0) underTag(Rect(at.x, at.y + here.ch + 3.dp.toPx(), at.x + here.cw, at.y + here.ch + here.tag), "Dealer", Color(0xFF6A7CC8), ink)
                    }
                    message(here, view, now, busy, words, ink)
                    readout(here, now, counted.value.roundToInt(), ink)
                }
                if (celebrate && VideoPoker.canDouble(now) && !finished) with(density) {
                    Box(Modifier.offset((here.message.x).toDp() + 40.dp, (here.message.y).toDp() - 18.dp)) { Surface(onClick = { double() }, shape = RoundedCornerShape(16.dp), color = Gold, contentColor = Color(0xFF3F1B45), shadowElevation = 6.dp) { Text("Double up", Modifier.padding(horizontal = 14.dp, vertical = 8.dp), fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.Black, maxLines = 1) } }
                }
            }
            SparkLayer(sparks, Modifier.fillMaxSize()); Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
        }
    }
}

/** Does card [i] belong to the hand that paid? Pairs, threes and fours light only their own cards. */
private fun winning(s: VideoPokerState, i: Int): Boolean {
    if (s.hand.size < 5 || s.kind == 0) return false
    val kind = s.kind; val c = s.hand[i]; val wild = s.wild
    if (wild && c.rank == 2) return true
    val same = s.hand.count { it.rank == c.rank }
    val pairs = if (wild) (kind == 1 || kind == 5 || kind == 7) else (kind == 1 || kind == 2 || kind == 3 || kind == 7)
    return if (!pairs) true else if (!wild && kind == 1) same >= 2 && PokerHands.high(c) >= 11 else same >= 2
}

/** The wooden box with its glass, gold edges and name, cached. */
@Composable
private fun Cabinet(p: MachinePlan, wild: Boolean, ink: TextMeasurer) {
    val dark = Look.dark
    androidx.compose.foundation.layout.Spacer(Modifier.fillMaxSize().drawWithCache {
        val w = size.width; val h = size.height; val round = 24.dp.toPx(); val fine = 1.dp.toPx()
        val lacquer = if (dark) listOf(Color(0xFF6A1E46), Color(0xFF3A0C26), Color(0xFF1E0614)) else listOf(Color(0xFFB13A62), Color(0xFF7A1A40), Color(0xFF4A0C26))
        onDrawBehind {
            for (i in 0..4) drawRoundRect(Color.Black.copy(alpha = .08f), Offset(-i * fine, i * 1.4f * fine), Size(w + 2 * i * fine, h + i * fine), CornerRadius(round + i * fine))
            drawRoundRect(Brush.verticalGradient(lacquer), size = size, cornerRadius = CornerRadius(round))
            drawRoundRect(Brush.linearGradient(listOf(Color.White.copy(alpha = .22f), Color.Transparent, Color.Transparent), Offset.Zero, Offset(w * .45f, h * .35f)), size = size, cornerRadius = CornerRadius(round))
            drawRoundRect(Brush.linearGradient(listOf(GoldPale, Color(0xFFB0782A), Gold, Color(0xFF8A5A1A)), Offset.Zero, Offset(w, h)), Offset(fine * 2, fine * 2), Size(w - 4 * fine, h - 4 * fine), CornerRadius(round - 2 * fine), style = Stroke(2.2f * fine))
            // The name plate.
            clothWords(if (wild) "Deuces Wild" else "Jacks or Better", Offset(w / 2, p.rim + p.title * .46f + fine), (p.title * .52f).coerceAtMost(20.dp.toPx()), GoldPale, ink, spacing = 1.2f * fine)
            // The glass, set into a chrome edge.
            val s = p.screen; val r = CornerRadius(14.dp.toPx())
            drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFE9EEF5), Color(0xFF8A94A6), Color(0xFFDDE3EC))), s.topLeft - Offset(3 * fine, 3 * fine), Size(s.width + 6 * fine, s.height + 6 * fine), CornerRadius(r.x + 3 * fine))
            drawRoundRect(com.topgames.ui.SafeBrush.radialGradient(listOf(lerp(Glass, Color.White, .08f), Glass, GlassDeep), Offset(s.left + s.width * .35f, s.top + s.height * .25f), s.maxDimension * .9f), s.topLeft, s.size, r)
            for (i in 0..5) drawRoundRect(Color.Black.copy(alpha = .10f - i * .015f), s.topLeft + Offset(i * fine, i * fine), Size(s.width - 2 * i * fine, s.height - 2 * i * fine), r, style = Stroke(fine * 1.4f))
            drawPath(androidx.compose.ui.graphics.Path().apply { moveTo(s.left, s.top + s.height * .30f); lineTo(s.left + s.width * .42f, s.top); lineTo(s.left + s.width * .60f, s.top); lineTo(s.left, s.top + s.height * .52f); close() }, Color.White.copy(alpha = .035f))
        }
    })
}

/** Little lamps along the top edge; while [chase] runs (0..1) a light runs along them. */
private fun DrawScope.bulbs(p: MachinePlan, chase: Float) {
    val n = ((size.width - 2 * p.rim) / 16.dp.toPx()).toInt().coerceAtLeast(6); val y = p.rim * .55f; val r = 2.6.dp.toPx()
    for (i in 0 until n) {
        val x = p.rim + (size.width - 2 * p.rim) * (i + .5f) / n
        val on = if (chase < 0f) (i % 2 == 0) else ((i - chase * n * 2).toInt().mod(4) == 0)
        drawCircle(if (on) Color(0xFFFFF2C2) else Color(0xFF8A6A3A), r, Offset(x, y)); if (on) drawCircle(Color(0xFFFFE08A).copy(alpha = .35f), r * 2.4f, Offset(x, y))
    }
}

/** The pay table: hands down the side, coins across. The column of the coins bet is red; the hand that pays shines gold. */
private fun DrawScope.payTable(p: MachinePlan, wild: Boolean, coins: Int, lit: Int, shine: Float, ink: TextMeasurer) {
    val words = VideoPoker.words(wild); val rows = (words.lastIndex downTo 1).toList(); val t = p.table; val rh = p.rowH; val cap = (rh * .56f).coerceAtMost(15.dp.toPx())
    drawRoundRect(Color(0xFF0A1240).copy(alpha = .75f), t.topLeft - Offset(2.dp.toPx(), 2.dp.toPx()), Size(t.width + 4.dp.toPx(), t.height + 4.dp.toPx()), CornerRadius(8.dp.toPx()))
    drawRoundRect(Gold.copy(alpha = .55f), t.topLeft - Offset(2.dp.toPx(), 2.dp.toPx()), Size(t.width + 4.dp.toPx(), t.height + 4.dp.toPx()), CornerRadius(8.dp.toPx()), style = Stroke(1.dp.toPx()))
    if (!p.split) {
        val nameW = t.width * .40f; val colW = (t.width - nameW) / 5
        val cx = t.left + nameW + (coins - 1) * colW; drawRect(RedColumn.copy(alpha = .85f), Offset(cx, t.top), Size(colW, t.height)); drawRect(Gold.copy(alpha = .8f), Offset(cx, t.top), Size(colW, t.height), style = Stroke(1.dp.toPx()))
        rows.forEachIndexed { r, kind ->
            val y = t.top + r * rh; val on = kind == lit
            if (on) drawRoundRect(lerp(Gold, Color.White, .2f).copy(alpha = shine), Offset(t.left + 1, y + 1), Size(t.width - 2, rh - 2), CornerRadius(4.dp.toPx()))
            val ink1 = if (on) Color(0xFF3A1030) else Color(0xFFFFE27A)
            sideWords(words[kind], Offset(t.left + 6.dp.toPx(), y + rh / 2), cap, ink1, ink)
            for (c in 1..5) clothWords("${VideoPoker.pay(wild, kind, c)}", Offset(t.left + nameW + (c - .5f) * colW, y + rh / 2), cap, if (on) Color(0xFF3A1030) else if (c == coins) Color.White else Color(0xFFFFF4D0), ink)
        }
    } else {
        // Two halves, each hand with what it pays at the coins bet.
        val half = (rows.size + 1) / 2; val colW = t.width / 2
        rows.forEachIndexed { r, kind ->
            val x = t.left + (r / half) * colW; val y = t.top + (r % half) * rh; val on = kind == lit
            if (on) drawRoundRect(lerp(Gold, Color.White, .2f).copy(alpha = shine), Offset(x + 2, y + 1), Size(colW - 4, rh - 2), CornerRadius(4.dp.toPx()))
            sideWords(words[kind], Offset(x + 8.dp.toPx(), y + rh / 2), cap, if (on) Color(0xFF3A1030) else Color(0xFFFFE27A), ink)
            sideWords("${VideoPoker.pay(wild, kind, coins)}", Offset(x + colW - 8.dp.toPx(), y + rh / 2), cap, if (on) Color(0xFF3A1030) else Color.White, ink, right = true, weight = FontWeight.Black)
        }
        drawLine(Gold.copy(alpha = .4f), Offset(t.center.x, t.top + 3.dp.toPx()), Offset(t.center.x, t.bottom - 3.dp.toPx()), 1.dp.toPx())
    }
}


private fun DrawScope.heldTag(r: Rect, ink: TextMeasurer) {
    drawRoundRect(Color.Black.copy(alpha = .3f), r.topLeft + Offset(0f, 2.dp.toPx()), r.size, CornerRadius(6.dp.toPx()))
    drawRoundRect(Brush.verticalGradient(listOf(GoldPale, Gold, Color(0xFFD99A2A)), r.top, r.bottom), r.topLeft, r.size, CornerRadius(6.dp.toPx()))
    clothWords("Held", r.center, (r.height * .62f).coerceAtMost(15.dp.toPx()), Color(0xFF3A1030), ink)
}
private fun DrawScope.underTag(r: Rect, text: String, colour: Color, ink: TextMeasurer) { drawRoundRect(colour, r.topLeft, r.size, CornerRadius(6.dp.toPx())); clothWords(text, r.center, (r.height * .58f).coerceAtMost(14.dp.toPx()), Color.White, ink) }

/** One line of words above the cards. */
private fun DrawScope.message(p: MachinePlan, view: VideoPokerState, now: VideoPokerState, busy: Boolean, words: List<String>, ink: TextMeasurer) {
    val text = when {
        now.phase == DOUBLE -> "Pick a card higher than the dealer's"
        busy -> ""
        view.phase == HOLD -> if (view.kind > 0) "${words[view.kind]}! Tap cards to hold" else "Tap the cards to hold"
        view.phase == PAID -> if (view.win > 0) "${words[view.kind]}  ·  ${grouped(view.win)}" else "No win this time"
        view.phase == DOUBLED -> if (view.win > view.stake) "Doubled to ${grouped(view.win)}" else if (view.win > 0) "Same rank: stake back" else "The double is lost"
        else -> "Choose a bet, then deal"
    }
    if (text.isEmpty()) return
    val gold = view.win > 0 && (view.phase == PAID || view.phase == DOUBLED)
    clothWords(text, if (gold && VideoPoker.canDouble(now)) p.message - Offset(60.dp.toPx(), 0f) else p.message, (p.line * .52f).coerceAtMost(17.dp.toPx()), if (gold) Gold else Color.White.copy(alpha = .92f), ink)
}

/** The bottom line of the glass: the bet and what was won. */
private fun DrawScope.readout(p: MachinePlan, s: VideoPokerState, win: Int, ink: TextMeasurer) {
    val r = p.readout; drawRoundRect(Color.Black.copy(alpha = .35f), r.topLeft, r.size, CornerRadius(8.dp.toPx()))
    val cap = (r.height * .5f).coerceAtMost(16.dp.toPx())
    sideWords("Bet ${s.coins} × ${s.coin}", Offset(r.left + 10.dp.toPx(), r.center.y), cap, Color(0xFFB9C6FF), ink)
    sideWords(if (win > 0) "Win ${grouped(win)}" else "Win 0", Offset(r.right - 10.dp.toPx(), r.center.y), cap, if (win > 0) Gold else Color(0xFFB9C6FF), ink, right = true, weight = FontWeight.Black)
}

private fun machineWords(view: VideoPokerState, now: VideoPokerState) = buildString {
    append(if (view.wild) "Deuces Wild. " else "Jacks or Better. "); append("${view.chips} chips, bet ${now.bet}. ")
    if (now.hand.isNotEmpty()) append("Cards: ${now.hand.mapIndexed { i, c -> c.words + if (now.phase == HOLD && now.held and (1 shl i) != 0) ", held" else "" }.joinToString()}. ")
    if (view.phase == PAID) append(if (view.win > 0) "${VideoPoker.words(view.wild)[view.kind]}, won ${view.win}." else "No win.")
}

// ==================== HOW TO PLAY ====================

private fun ease(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
private fun DrawScope.machineCard(w: Float, ink: TextMeasurer) = artFor(w, ink, CardPrint.CLASSIC, CardBack.NIGHT)
private fun DrawScope.glass(r: Rect) { drawRoundRect(Brush.verticalGradient(listOf(Glass, GlassDeep), r.top, r.bottom), r.topLeft, r.size, CornerRadius(r.width * .05f)); drawRoundRect(Gold.copy(alpha = .7f), r.topLeft, r.size, CornerRadius(r.width * .05f), style = Stroke(r.width * .008f)) }
private fun DrawScope.tagAt(c: Offset, w: Float, ink: TextMeasurer) = heldTag(Rect(c.x - w / 2, c.y, c.x + w / 2, c.y + w * .32f), ink)

internal val VideoPokerGuide = listOf(
    GuidePage("Hold the cards you like", "Five cards are dealt. Tap the ones to keep: they say Held.", 3.4f) { t, ink ->
        glass(Rect(size.width * .03f, size.height * .12f, size.width * .97f, size.height * .88f)); val a = machineCard(size.width * .17f, ink); val hand = Cards.list("JH JS 4C 9D KD")
        hand.forEachIndexed { i, c -> val x = size.width * (.07f + .175f * i); val k = ease(t, .1f + i * .1f, .4f + i * .1f); drawCard(a, c, Offset(x, size.height * .26f), k); val held = (i == 0 && t > 1.3f) || (i == 1 && t > 1.9f); if (held) tagAt(Offset(x + a.w / 2, size.height * .26f + a.h + size.height * .03f), a.w.toFloat(), ink) }
    },
    GuidePage("Draw a better hand", "Draw changes the other cards. The pay table shows what your hand is worth.", 3.6f) { t, ink ->
        glass(Rect(size.width * .03f, size.height * .06f, size.width * .97f, size.height * .94f)); val a = machineCard(size.width * .16f, ink); val before = Cards.list("JH JS 4C 9D KD"); val after = Cards.list("JH JS JC 2S JD")
        for (i in 0..4) { val x = size.width * (.08f + .172f * i); val k = if (i < 2) 1f else { val f = ease(t, .7f + i * .15f, .9f + i * .15f); val g = ease(t, .95f + i * .15f, 1.15f + i * .15f); if (f < 1f) 1f - f else g }; val card = if (i < 2 || t < .9f + i * .15f) before[i] else after[i]; drawCard(a, card, Offset(x, size.height * .42f), k) }
        val on = t > 2.1f; val r = Rect(size.width * .14f, size.height * .14f, size.width * .86f, size.height * .30f); if (on) drawRoundRect(Gold.copy(alpha = .7f + .3f * sin(t * 9f)), r.topLeft, r.size, CornerRadius(r.height * .3f))
        clothWords("Four of a kind  ·  125", r.center, r.height * .5f, if (on) Color(0xFF3A1030) else Color(0xFFFFE27A), ink)
    },
    GuidePage("Five coins pay most", "Bet up to five coins. A royal flush with five coins pays four thousand.", 3.2f) { t, ink ->
        glass(Rect(size.width * .05f, size.height * .06f, size.width * .95f, size.height * .94f)); val rows = listOf("Royal flush" to "250 500 750 1000 4000", "Straight flush" to "50 100 150 200 250", "Four of a kind" to "25 50 75 100 125", "Full house" to "9 18 27 36 45", "Flush" to "6 12 18 24 30")
        val col = (t * 1.6f).toInt().coerceAtMost(4); val x0 = size.width * .38f; val cw = size.width * .55f / 5
        drawRect(RedColumn.copy(alpha = .85f), Offset(x0 + col * cw, size.height * .12f), Size(cw, size.height * .76f))
        rows.forEachIndexed { r, (name, pays) -> val y = size.height * (.20f + r * .15f); sideWords(name, Offset(size.width * .08f, y), size.width * .036f, Color(0xFFFFE27A), ink); pays.split(" ").forEachIndexed { c, v -> clothWords(v, Offset(x0 + (c + .5f) * cw, y), size.width * .033f, if (c == col) Color.White else Color(0xFFFFF4D0), ink) } }
    },
    GuidePage("Double or keep it", "After a win, try Double up: pick a card higher than the dealer's. Or just deal again.", 3.6f) { t, ink ->
        glass(Rect(size.width * .03f, size.height * .12f, size.width * .97f, size.height * .88f)); val a = machineCard(size.width * .16f, ink); val cards = Cards.list("7C 4H KS 2D 9C")
        for (i in 0..4) { val x = size.width * (.08f + .172f * i); val k = if (i == 0) 1f else if (i == 2) ease(t, 1.2f, 1.5f) else ease(t, 2.0f + i * .1f, 2.3f + i * .1f); drawCard(a, cards[i], Offset(x, size.height * .28f), k, if (i == 2 && t > 1.0f) .3f else 0f, 0f, if (i != 0 && i != 2 && k > .5f) .45f else 0f) }
        underTag(Rect(size.width * .08f, size.height * .28f + a.h + size.height * .03f, size.width * .08f + a.w, size.height * .28f + a.h + size.height * .1f), "Dealer", Color(0xFF6A7CC8), ink)
        if (t > 1.6f) clothWords("Doubled!", Offset(size.width / 2, size.height * .2f), size.width * .055f, Gold, ink)
    }
)

/** A royal flush fanned out on the machine's glass. */
internal fun DrawScope.videoPokerCover(ink: TextMeasurer) {
    val u = minOf(size.width, size.height); val a = machineCard(u * .30f, ink); val c = Offset(center.x, center.y + u * .04f)
    drawWinGlow(c, u * .55f, .9f)
    Cards.list("TS JS QS KS AS").forEachIndexed { i, card -> val q = i - 2f; drawCard(a, card, Offset(c.x - a.w / 2 + q * a.w * .46f, c.y - a.h / 2 + q * q * a.h * .04f), 1f, .3f, q * 9f) }
}
