package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ConfirmationNumber
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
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
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

@Composable
internal fun BingoHallGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { BingoHallTable(game, state, store, endless) }
}

private val BingGold = Color(0xFFFFD36A)
private val BingInk = Color(0xFF2B1A14)
private val BingDauber = Color(0xFFE8336F)
/** B I N G O: red, orange, green, blue, purple. */
private val BingColours = listOf(Color(0xFFE5413E), Color(0xFFF08A24), Color(0xFF34A853), Color(0xFF3E6FD8), Color(0xFF8A55D6))
private fun bingColour(n: Int) = BingColours[((n - 1) / 15).coerceIn(0, 4)]

/** The caller's old nicknames for some numbers. */
private val BingCalls = mapOf(1 to "Kelly's eye", 2 to "One little duck", 3 to "Cup of tea", 4 to "Knock at the door", 5 to "Man alive", 7 to "Lucky seven", 8 to "Garden gate", 9 to "Doctor's orders",
    10 to "Cock and hen", 11 to "Legs eleven", 12 to "One dozen", 13 to "Unlucky for some", 16 to "Sweet sixteen", 21 to "Key of the door", 22 to "Two little ducks", 26 to "Pick and mix",
    33 to "All the threes", 44 to "Droopy drawers", 45 to "Halfway there", 50 to "Half a century", 55 to "Snakes alive", 59 to "Brighton line", 66 to "Clickety click", 69 to "Any way up",
    71 to "Bang on the drum", 73 to "Queen bee", 75 to "Strive and strive")
private fun bingSay(n: Int) = "${BingoHall.letter(n)} $n" + (BingCalls[n]?.let { ", $it" } ?: "")

internal val BingoHallCloth = ChanceCloth(
    Color(0xFFB0303C) to Color(0xFF4E0E18), Color(0xFF7A1E2A) to Color(0xFF22050A), ChanceRim.WALNUT,
    Color(0xFF8A5A34) to Color(0xFF3A2010), Color(0xFF5A3A22) to Color(0xFF1A0E06), Color(0xFFFFE3A0), 113
)

/** The caller (ball, words, last balls, pot) and the hall race on top or at the left; the cards fill the rest. */
private class BingPlan(val size: Size, d: Density, val n: Int) {
    val dp: Float; val caller: Rect; val ball: Offset; val ballR: Float; val words: Rect; val recent: Rect; val hall: Rect; val cards: List<Rect>; val flat: Boolean
    init {
        with(d) {
            dp = 1.dp.toPx(); val a = chanceInner(size, 12.dp.toPx()).deflate(10.dp.toPx()); val g = 8.dp.toPx(); flat = size.height < size.width * .85f
            val area: Rect
            if (!flat) {
                val band = minOf(a.height * .22f, 132.dp.toPx()); caller = Rect(a.left, a.top, a.right, a.top + band)
                hall = Rect(a.left, caller.bottom + g * .7f, a.right, caller.bottom + g * .7f + 30.dp.toPx()); area = Rect(a.left, hall.bottom + g, a.right, a.bottom)
            } else {
                val col = minOf(a.width * .36f, 280.dp.toPx()); caller = Rect(a.left, a.top, a.left + col, a.top + minOf(a.height * .62f, col * .9f))
                hall = Rect(a.left, caller.bottom + g, a.left + col, minOf(a.bottom, caller.bottom + g + 3 * 30.dp.toPx())); area = Rect(a.left + col + g * 1.4f, a.top, a.right, a.bottom)
            }
            val pad = 8.dp.toPx(); ballR = minOf(caller.height * .3f, caller.width * .16f)
            ball = Offset(caller.left + pad + ballR * 1.1f, caller.top + pad + ballR * 1.1f)
            words = Rect(ball.x + ballR * 1.3f, caller.top + pad, caller.right - pad, ball.y + ballR * 1.1f)
            recent = Rect(caller.left + pad, ball.y + ballR * 1.25f, caller.right - pad, caller.bottom - pad * .6f)
            // The cards: pick the columns that make them biggest (a card is 5 wide by 6 tall with its header).
            var best = 0f; var cols = 1
            for (c in 1..n) { val r = ceil(n / c.toFloat()).toInt(); val w = minOf((area.width - g * (c - 1)) / c, (area.height - g * (r - 1)) / r * 5f / 6f); if (w > best) { best = w; cols = c } }
            val rowsN = ceil(n / cols.toFloat()).toInt(); val w = best; val h = w * 6f / 5f; val totalW = cols * w + (cols - 1) * g; val totalH = rowsN * h + (rowsN - 1) * g
            val left = area.center.x - totalW / 2; val top = area.top + (area.height - totalH) / 2
            cards = List(n) { i -> val c = i % cols; val r = i / cols; val cx = if (r == rowsN - 1 && n % cols != 0) area.center.x - ((n % cols) * w + (n % cols - 1) * g) / 2 + c * (w + g) else left + c * (w + g); Rect(cx, top + r * (h + g), cx + w, top + r * (h + g) + h) }
        }
    }
    val middle get() = Offset((cards.minOf { it.left } + cards.maxOf { it.right }) / 2, (cards.minOf { it.top } + cards.maxOf { it.bottom }) / 2)
    fun cell(card: Int, i: Int): Rect { val r = cards[card]; val s = r.width / 5f; val top = r.top + s * 1f; return Rect(r.left + (i % 5) * s, top + (i / 5) * s, r.left + (i % 5 + 1) * s, top + (i / 5 + 1) * s) }
    fun hit(p: Offset): Pair<Int, Int>? { for (k in cards.indices) for (i in 0 until 25) if (cell(k, i).contains(p)) return k to i; return null }
}

@Composable
private fun BingoHallTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<BingoHallState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.chips >= 0 && !BingoHall.reached(it) && it.daubs.size == it.cards.size }
    var now by remember(session) { mutableStateOf(saved ?: BingoHall.new(level, endless, Random.nextLong())) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer(260); val sparks = remember(session) { Sparks() }
    val drop = remember(session) { Animatable(1f) }; val glow = remember(session) { Animatable(0f) }
    var plan by remember(session) { mutableStateOf<BingPlan?>(null) }; val goal = BingoHall.goal(level)

    suspend fun settled(s: BingoHallState) {
        val p = plan; if (endless) store.updateVaultBestScore(game, s.best)
        if (s.winner == 1 || s.winner == 3) {
            store.playClip("crowd_cheer.wav", 0, .4f); store.playClip("marimba_win_note.wav", 7, .45f); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            scope.launch { glow.snapTo(0f); glow.animateTo(1f, tween(500)) }
            if (p != null) { for (k in s.winCards) { val r = p.cards.getOrNull(k) ?: continue; for (j in 0..2) sparks.burst(r.center + Offset((j - 1) * r.width * .3f, 0f), BingGold, r.width * .25f, 12, 1f) }
                sparks.say("Bingo!", p.cards[s.winCards.firstOrNull() ?: 0].center, BingGold, true)
                for (k in 0..3) sparks.fly(p.caller.center, Offset(p.size.width / 2, p.size.height + 40 * p.dp), .6f, k * .08f, -.15f, { if (k < 2) store.playChipClink() }) { q, _ -> drawChipPile(q, 14 * p.dp, s.won, ink, 4) } }
        } else { store.playClip("crowd_clap.wav", 0, .3f); store.showToast("${s.winners.joinToString(" and ")} called bingo") }
        if (BingoHall.reached(s)) { tablePause(1400); finished = true; store.recordVaultWin(game, s.chips, "${grouped(goal)} chips!", BingoHall.stars(s)) }
    }
    fun play() {
        if (now.live || finished) return
        val next = BingoHall.start(now); if (next.lent) store.showToast("The house lends you ${BingoHall.LOAN} more chips.")
        if (next.cards.size < now.want) store.showToast("Chips for ${next.cards.size} card" + if (next.cards.size == 1) "" else "s")
        now = next; store.playChipClink(); store.playClip("card_deal_slide_01.wav", 0, .5f)
    }
    fun claim() {
        if (!BingoHall.canClaim(now)) { if (now.live) store.showToast("No bingo yet: daub the called numbers"); return }
        val next = BingoHall.claim(now); now = next; scope.launch { settled(next) }
    }

    // The caller: a ball every couple of seconds while a round is on. A bit longer when one of your cards could call bingo.
    LaunchedEffect(session, now.live) {
        while (now.live && !finished) {
            val s = now; val ready = !s.auto && s.cards.indices.any { BingoHall.makes(BingoHall.calledMask(s.cards[it], s.deck, s.called), s.pattern) }
            tablePause(if (s.called == 0) 900f else if (s.auto) 1500f else if (ready) 3600f else 2300f)
            if (!now.live) break
            val next = BingoHall.call(now); now = next; val n = next.deck[next.called - 1]
            store.playClip("pool_ball_clack_hard.wav", 0, .25f); store.playClip("bead_note.wav", ((n - 1) / 15) * 2 - 4, .35f)
            scope.launch { drop.snapTo(0f); drop.animateTo(1f, tween(420, easing = FastOutSlowInEasing)) }
            if (next.auto && next.cards.any { it.contains(n) }) { store.playClip("sugar_pop_${1 + n % 8}.wav", 0, .35f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
            if (!next.live) { tablePause(450); settled(next) }
        }
    }

    val live = now.live; val canClaim = BingoHall.canClaim(now)
    CardRoom(
        top = { m, wide -> SlimGoal(m, if (endless) "Endless · best ${grouped(now.best)}" else "Level $level · reach ${grouped(goal)}", if (endless) null else (now.chips.toFloat() / goal).coerceIn(0f, 1f), listOf("chips" to grouped(now.chips), "pattern" to BingoHall.Patterns[now.pattern]), wide) },
        tools = { m, wide ->
            Column(m, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(shape = RoundedCornerShape(22.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 6.dp) {
                    val tray: @Composable (Modifier) -> Unit = { t -> ChipTray(BingoHall.Chips, now.bet, { it <= maxOf(now.chips, 1) || live }, ink, t, if (wide) 38.dp else 44.dp) { c -> if (!live) { store.playChipClink(); now = BingoHall.bet(now, c) } } }
                    val label = when { canClaim -> "Bingo!"; live -> "Calling"; else -> "Play ${grouped(BingoHall.price(now))}" }
                    val go: @Composable (Modifier) -> Unit = { t -> LookButton(label, t, quiet = live && !canClaim, height = 50.dp) { if (live) claim() else play() } }
                    if (wide) Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { tray(Modifier.fillMaxWidth()); go(Modifier.fillMaxWidth()) }
                    else Row(Modifier.height(64.dp).padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) { tray(Modifier.weight(1f)); go(Modifier.width(124.dp)) }
                }
                val cards: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.ConfirmationNumber, "${now.want} card" + if (now.want == 1) "" else "s", ready = !live) { now = BingoHall.setCards(now, now.want % 4 + 1); store.playClip("card_deal_slide_02.wav", 0, .5f) } }
                val shape: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.GridOn, BingoHall.Patterns[now.pattern], ready = !live) { now = BingoHall.setPattern(now, (now.pattern + 1) % BingoHall.Patterns.size); store.playClip("board_place_1.wav", 0, .5f) } }
                val dauber: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.AutoAwesome, "Auto", active = now.auto) { store.playTap(); now = BingoHall.setAuto(now, !now.auto) } }
                val mode: @Composable (Modifier) -> Unit = { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !live) }
                ToolGrid(Modifier.fillMaxWidth(), false, cards, shape, dauber, mode)
            }
        }
    ) { _ ->
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val area = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat()); val density = LocalDensity.current
            val count = if (now.cards.isNotEmpty()) now.cards.size else now.want
            val here = remember(area, density, count) { BingPlan(area, density, count) }
            SideEffect { plan = here }
            ChanceFelt(BingoHallCloth, Modifier.fillMaxSize().graphicsLayer())
            Spacer(Modifier.fillMaxSize().graphicsLayer().drawWithCache { onDrawBehind { bingStill(here) } })
            Box(Modifier.fillMaxSize().semantics { contentDescription = bingWords(now) }.arcadeKeys { k, down -> if (down && (k == Key.Spacebar || k == Key.Enter)) { if (now.live) claim() else play(); true } else false }
                .pointerInput(here) { detectTapGestures { p -> here.hit(p)?.let { (k, i) -> if (BingoHall.canDaub(now, k, i)) { now = BingoHall.daub(now, k, i); store.playClip("sugar_pop_${1 + i % 8}.wav", 0, .45f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                    else if (now.live && !now.auto && i != BingoHall.FREE && now.daubs.getOrNull(k)?.let { it shr i and 1 == 0 } == true) store.playClip("wheel_tick.wav", -6, .3f) } } }) {
                Canvas(Modifier.fillMaxSize()) {
                    val s = now; val out = s.deck.take(s.called).toHashSet()
                    bingCaller(here, s, drop.value, ink)
                    bingHall(here, s, ink)
                    if (s.cards.isEmpty()) for (k in 0 until s.want) bingCard(here, k, BingoHall.cardFor(s.seed, s.rounds + 1, k), 1 shl BingoHall.FREE, emptySet(), s.pattern, false, 0f, true, ink)
                    else s.cards.forEachIndexed { k, card -> bingCard(here, k, card, s.daubs[k], if (s.auto) emptySet() else out, s.pattern, k in s.winCards, glow.value, false, ink) }
                }
                if (!live && now.winner == 0 && now.cards.isEmpty()) TablePill(here.middle, "Pick your cards, then Play", density)
                else if (!live && now.winner != 0) {
                    val s = now; val t = when (s.winner) { 1 -> "Bingo! You win ${grouped(s.won)}"; 3 -> "Shared bingo · you win ${grouped(s.won)}"; else -> "${s.winners.joinToString(" and ")} won the pot" }
                    TablePill(Offset(here.middle.x, here.cards.maxOf { it.bottom } - 26 * here.dp), t, density, if (s.winner != 2) Color(0xFF2E9E5B) else null, big = s.winner != 2)
                }
            }
            SparkLayer(sparks, Modifier.fillMaxSize())
        }
    }
}

// ==================== DRAWING ====================

private fun DrawScope.bingStill(p: BingPlan) {
    val dp = p.dp
    for (r in listOf(p.caller)) { drawRoundRect(Color.Black.copy(alpha = .3f), r.topLeft + Offset(0f, 3 * dp), r.size, CornerRadius(16 * dp)); drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF2A1416), Color(0xFF140708)), r.top, r.bottom), r.topLeft, r.size, CornerRadius(16 * dp)); drawRoundRect(BingGold.copy(alpha = .55f), r.topLeft, r.size, CornerRadius(16 * dp), style = Stroke(1.2f * dp)) }
    // The ball's cup.
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF050203), Color(0xFF3A2224)), p.ball, p.ballR * 1.12f), p.ballR * 1.12f, p.ball)
    drawCircle(BingGold.copy(alpha = .6f), p.ballR * 1.12f, p.ball, style = Stroke(1.5f * dp))
}

/** The ball just called (rolling in on [drop]), the caller's words, the count and pot, and the last few balls. */
private fun DrawScope.bingCaller(p: BingPlan, s: BingoHallState, drop: Float, ink: TextMeasurer) {
    val dp = p.dp; val n = if (s.called > 0) s.deck[s.called - 1] else 0; val w = p.words
    if (n > 0) { val k = drop; val from = p.ball + Offset(p.ballR * 3f, -p.ballR * 1.6f); val at = from + (p.ball - from) * k + Offset(0f, -sin(k * PI.toFloat()) * p.ballR * .5f)
        drawChanceBall(at, p.ballR * (.7f + .3f * k), bingColour(n), n, ink, spin = 1f - k) }
    else chanceWords("Ready", p.ball, p.ballR * .5f, Color.White.copy(alpha = .6f), ink)
    val line1 = if (n > 0) "${BingoHall.letter(n)} $n" else if (s.live) "Eyes down" else "Bingo Hall"
    val line2 = if (n > 0) BingCalls[n] ?: "${s.called} of 75 called" else if (s.live) "First ball coming" else "75 balls · pot is 95% of all cards"
    chanceWords(line1, Offset(w.left + w.width / 2, w.top + w.height * .26f), chanceFit(line1, minOf(w.height * .3f, 30 * dp), w.width, ink, serif = true), if (n > 0) Color(0xFFFFF1D6) else BingGold, ink, serif = true)
    chanceWords(line2, Offset(w.left + w.width / 2, w.top + w.height * .55f), chanceFit(line2, minOf(w.height * .17f, 14 * dp), w.width, ink, FontWeight.Bold, serif = true), BingGold, ink, FontWeight.Bold, italic = BingCalls[n] != null && n > 0)
    val line3 = if (s.pot > 0) "Pot ${grouped(s.pot)} · ${s.called} of 75" else "Pattern: ${BingoHall.Patterns[s.pattern]}"
    chanceWords(line3, Offset(w.left + w.width / 2, w.top + w.height * .82f), chanceFit(line3, minOf(w.height * .15f, 13 * dp), w.width, ink, FontWeight.Bold), Color.White.copy(alpha = .85f), ink, FontWeight.Bold)
    // The last balls before this one.
    val r = p.recent; val br = minOf(r.height * .42f, 13 * dp); val most = ((r.width - br * 4) / (br * 2.3f)).toInt().coerceIn(0, 9)
    val prev = (1 until minOf(s.called, most + 1)).map { s.deck[s.called - 1 - it] }
    prev.forEachIndexed { i, b -> drawChanceBall(Offset(r.left + br * 1.1f + i * br * 2.3f, r.center.y), br, bingColour(b), b, ink, shadow = false, alpha = 1f - i * .06f) }
    bingShape(Rect(r.right - br * 2.6f, r.center.y - br * 1.2f, r.right, r.center.y + br * 1.2f), s.pattern)
}

/** A tiny 5 by 5 picture of the pattern. */
private fun DrawScope.bingShape(r: Rect, pattern: Int) {
    val s = minOf(r.width, r.height) / 5f; val o = Offset(r.center.x - s * 2.5f, r.center.y - s * 2.5f); val on = BingoHall.Shapes[pattern][if (pattern == 0) 2 else 0]
    for (i in 0 until 25) drawRoundRect(if (on shr i and 1 == 1) BingGold else Color.White.copy(alpha = .18f), o + Offset((i % 5) * s + s * .1f, (i / 5) * s + s * .1f), Size(s * .8f, s * .8f), CornerRadius(s * .15f))
}

/** The hall players and how close each is. */
private fun DrawScope.bingHall(p: BingPlan, s: BingoHallState, ink: TextMeasurer) {
    val r = p.hall; val dp = p.dp; val n = BingoHall.Names.size
    val boxes = if (!p.flat) { val w = (r.width - 2 * 6 * dp) / n; List(n) { Rect(r.left + it * (w + 6 * dp), r.top, r.left + it * (w + 6 * dp) + w, r.bottom) } }
        else { val h = minOf(30 * dp, (r.height - 2 * 6 * dp) / n); List(n) { Rect(r.left, r.top + it * (h + 6 * dp), r.right, r.top + it * (h + 6 * dp) + h) } }
    BingoHall.Names.forEachIndexed { i, name ->
        val b = boxes[i]; val go = if (s.live || s.winner != 0) BingoHall.hallToGo(s, i) else -1; val won = name in s.winners && !s.live
        val close = go in 1..2
        drawRoundRect(if (won) BingGold else Color.Black.copy(alpha = if (close) .5f else .32f), b.topLeft, b.size, CornerRadius(b.height / 2))
        if (close) drawRoundRect(Color(0xFFFF8A7A), b.topLeft, b.size, CornerRadius(b.height / 2), style = Stroke(1.4f * dp))
        val text = when { won -> "$name: bingo"; go < 0 -> name; go == 0 -> "$name: bingo"; else -> "$name · $go to go" }
        chanceWords(text, b.center, chanceFit(text, minOf(12.5f * dp, b.height * .45f), b.width - 12 * dp, ink, FontWeight.Bold), if (won) BingInk else Color.White, ink, FontWeight.Bold)
    }
}

/** One card: a cream ticket with the BINGO header, numbers, ink daubs, called numbers glowing (when daubing by hand). */
private fun DrawScope.bingCard(p: BingPlan, k: Int, card: List<Int>, daubs: Int, out: Set<Int>, pattern: Int, won: Boolean, glow: Float, ghost: Boolean, ink: TextMeasurer) {
    val r = p.cards.getOrNull(k) ?: return; val s = r.width / 5f; val dp = p.dp; val round = CornerRadius(s * .22f)
    drawRoundRect(Color.Black.copy(alpha = .35f), r.topLeft + Offset(0f, 4 * dp), r.size, round)
    drawRoundRect(Color(0xFFFFF8EA).copy(alpha = if (ghost) .75f else 1f), r.topLeft, r.size, round)
    // Header.
    for (c in 0..4) { val h = Rect(r.left + c * s, r.top, r.left + (c + 1) * s, r.top + s); drawRoundRect(BingColours[c], h.topLeft + Offset(s * .06f, s * .08f), Size(s * .88f, s * .84f), CornerRadius(s * .2f))
        chanceWords("BINGO"[c].toString(), h.center, s * .5f, Color.White, ink, serif = true) }
    val shape = BingoHall.Shapes[pattern]; val near = shape.minByOrNull { (it and daubs.inv()).countOneBits() } ?: 0
    for (i in 0 until 25) {
        val cell = p.cell(k, i); val v = card[i]; val daubed = daubs shr i and 1 == 1; val inShape = pattern != 0 && near shr i and 1 == 1
        if (inShape) drawRoundRect(BingGold.copy(alpha = .25f), cell.topLeft + Offset(s * .04f, s * .04f), Size(s * .92f, s * .92f), CornerRadius(s * .14f))
        drawLine(Color(0xFFE0D2BA), Offset(cell.left, cell.bottom), Offset(cell.right, cell.bottom), dp)
        if (i % 5 != 4) drawLine(Color(0xFFE0D2BA), Offset(cell.right, cell.top), Offset(cell.right, cell.bottom), dp)
        if (i == BingoHall.FREE) { bingStar(cell.center, s * .32f, BingGold); chanceWords("FREE", cell.center + Offset(0f, s * .3f), s * .16f, BingInk, ink) }
        else {
            if (v in out && !daubed) drawCircle(BingGold.copy(alpha = .55f), s * .42f, cell.center)
            chanceWords("$v", cell.center, s * .42f, BingInk, ink)
        }
        if (daubed && i != BingoHall.FREE) bingDaub(cell.center, s * .38f, i + k * 25)
    }
    if (won) drawRoundRect(BingGold.copy(alpha = glow), r.topLeft, r.size, round, style = Stroke(4 * dp))
}

/** A dauber blot: a soft round of pink ink, a little uneven, see-through so the number shows. */
private fun DrawScope.bingDaub(c: Offset, r: Float, seed: Int) {
    val path = Path(); for (i in 0..16) { val a = i / 16f * 2 * PI.toFloat(); val wob = 1f + .06f * sin(a * 3 + seed) + .04f * cos(a * 5 + seed * .7f); val q = c + Offset(cos(a) * r * wob, sin(a) * r * wob); if (i == 0) path.moveTo(q.x, q.y) else path.lineTo(q.x, q.y) }
    path.close(); drawPath(path, BingDauber.copy(alpha = .55f)); drawCircle(Color.White.copy(alpha = .25f), r * .3f, c + Offset(-r * .3f, -r * .35f))
}

private fun DrawScope.bingStar(c: Offset, r: Float, colour: Color) {
    val path = Path().apply { for (i in 0 until 10) { val a = -PI.toFloat() / 2 + i * PI.toFloat() / 5; val d = if (i % 2 == 0) r else r * .45f; val q = c + Offset(cos(a) * d, sin(a) * d); if (i == 0) moveTo(q.x, q.y) else lineTo(q.x, q.y) }; close() }
    drawPath(path, colour); drawPath(path, Color(0xFF8A5A00).copy(alpha = .5f), style = Stroke(r * .1f))
}

private fun bingWords(s: BingoHallState) = buildString {
    append("Bingo hall. ${s.chips} chips. Pattern ${BingoHall.Patterns[s.pattern]}. ")
    if (s.called > 0) append("Last ball ${bingSay(s.deck[s.called - 1])}. ${s.called} called. ")
    if (s.live) s.cards.forEachIndexed { k, c -> append("Card ${k + 1}: ${BingoHall.toGo(s.daubs[k], s.pattern)} to go. ") }
}

// ==================== HOW TO PLAY ====================

private fun DrawScope.bingGuideCloth() { drawRoundRect(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFB0303C), Color(0xFF4E0E18)), Offset(size.width * .4f, size.height * .3f), size.maxDimension * .8f), size = size, cornerRadius = CornerRadius(size.minDimension * .08f)) }
private fun DrawScope.bingGuideCard(t: Float, cells: List<Int>, pattern: Int, ink: TextMeasurer) {
    val p = BingPlan(size, Density(size.width / 320f), 1); val card = BingoHall.cardFor(4, 0, 0); var d = 1 shl BingoHall.FREE
    cells.forEachIndexed { i, c -> if (t > .3f + i * .35f) d = d or (1 shl c) }
    val r = p.cards[0]; val k = size.height * .86f / r.height
    translate(size.width / 2 - r.center.x, size.height / 2 - r.center.y) { scale(k, r.center) { bingCard(p, 0, card, d, emptySet(), pattern, BingoHall.makes(d, pattern), 1f, false, ink) } }
}

internal val BingoHallGuide = listOf(
    GuidePage("Buy your cards", "Pick 1 to 4 cards and the pattern to play for. Every card's price goes into the pot.", 3f) { t, ink ->
        bingGuideCloth(); bingGuideCard(t, emptyList(), 0, ink)
    },
    GuidePage("Daub the called numbers", "The caller draws balls one by one. Tap the numbers on your cards, or turn on Auto to daub for you.", 3.6f) { t, ink ->
        bingGuideCloth(); bingGuideCard(t, listOf(0, 6, 18, 24), 0, ink)
    },
    GuidePage("Make the pattern", "A line, four corners, an X, the frame or a full house. Complete it, then press Bingo!", 3.6f) { t, ink ->
        bingGuideCloth(); bingGuideCard(t, listOf(0, 4, 20, 24), 1, ink)
    },
    GuidePage("Race the hall", "Maggie, Raj and Tom play too. The first bingo takes the pot; a tie shares it.", 3f) { t, ink ->
        bingGuideCloth(); val names = BingoHall.Names; names.forEachIndexed { i, n -> val y = size.height * (.3f + i * .2f); val go = maxOf(0, 4 - i - (t * 1.2f).toInt())
            val r = Rect(size.width * .12f, y - size.height * .07f, size.width * .88f, y + size.height * .07f); drawRoundRect(if (go == 0) BingGold else Color.Black.copy(alpha = .35f), r.topLeft, r.size, CornerRadius(r.height / 2))
            chanceWords(if (go == 0) "$n: bingo" else "$n · $go to go", r.center, size.width * .055f, if (go == 0) BingInk else Color.White, ink, FontWeight.Bold) }
    }
)

/** A bingo card corner with daubs and a ball. */
internal fun DrawScope.bingoHallCover(ink: TextMeasurer) {
    val u = minOf(size.width, size.height); drawWinGlow(center, u * .5f, .55f, BingGold)
    val card = Rect(center.x - u * .34f, center.y - u * .3f, center.x + u * .26f, center.y + u * .42f); val s = card.width / 5f
    drawRoundRect(Color.Black.copy(alpha = .3f), card.topLeft + Offset(0f, u * .02f), card.size, CornerRadius(s * .3f)); drawRoundRect(Color(0xFFFFF8EA), card.topLeft, card.size, CornerRadius(s * .3f))
    for (c in 0..4) drawRoundRect(BingColours[c], Offset(card.left + c * s + s * .08f, card.top + s * .08f), Size(s * .84f, s * .84f), CornerRadius(s * .2f))
    for (i in listOf(0, 6, 12, 18, 24)) bingDaub(Offset(card.left + (i % 5 + .5f) * s, card.top + s * 1.1f + (i / 5 + .5f) * s * .95f), s * .38f, i)
    drawChanceBall(Offset(center.x + u * .26f, center.y - u * .22f), u * .16f, BingColours[0], 7, ink)
}
