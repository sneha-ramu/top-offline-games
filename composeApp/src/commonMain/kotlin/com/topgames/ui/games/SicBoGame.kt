package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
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
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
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
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

@Composable
internal fun SicBoGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { SicBoTable(game, state, store, endless) }
}

private val SicGold = Color(0xFFFFD36A)
private val SicLit = Color(0xFFFFF0B8)
private val SicRed = Color(0xFFD8364A)
private const val SicShakeMs = 1700

internal val SicBoCloth = ChanceCloth(
    Color(0xFF1F9A74) to Color(0xFF07402F), Color(0xFF156B52) to Color(0xFF031F17), ChanceRim.LEATHER,
    Color(0xFF3A2A26) to Color(0xFF140C0A), Color(0xFF2A1E1C) to Color(0xFF0A0605), Color(0xFFFFD98A), 67
)

/** The dome with its dice on top (or at the left), the history beside it, then the layout in six rows. */
private class SicPlan(val size: Size, d: Density) {
    val dp: Float; val pill: Offset; val dome: Offset; val domeR: Float; val die: Float; val past: Rect; val cells: Map<Int, Rect>; val flat: Boolean
    init {
        with(d) {
            dp = 1.dp.toPx(); val inner = chanceInner(size, 12.dp.toPx()); val pad = 8.dp.toPx(); val g = 4.dp.toPx(); flat = size.height < size.width * .8f
            val a = inner.deflate(pad); val lay: Rect
            if (!flat) {
                val band = minOf(a.height * .27f, a.width * .55f); domeR = minOf(band * .40f, a.width * .25f); dome = Offset(a.left + a.width * .38f, a.top + band * .42f); pill = Offset(dome.x, a.top + band - 20.dp.toPx())
                past = Rect(a.right - minOf(a.width * .28f, 96.dp.toPx()), a.top, a.right, a.top + band); lay = Rect(a.left, a.top + band + g * 2, a.right, a.bottom)
            } else {
                val col = minOf(a.width * .32f, a.height * 1.0f); domeR = minOf(col * .4f, a.height * .27f); dome = Offset(a.left + col / 2, a.top + domeR * 1.15f); pill = Offset(dome.x, dome.y + domeR * 1.2f + 26.dp.toPx())
                past = Rect(a.left, pill.y + 34.dp.toPx(), a.left + col, a.bottom); lay = Rect(a.left + col + g * 2, a.top, a.right, a.bottom)
            }
            die = domeR * .34f
            val shares = listOf(.17f, .13f, .13f, .2f, .25f, .13f); val unit = (lay.height - g * 7) / shares.sum(); var y = lay.top
            val rows = shares.map { s -> Rect(lay.left, y, lay.right, y + s * unit).also { y += s * unit + g } }
            fun split(r: Rect, weights: List<Float>, gap: Float = g): List<Rect> { val total = weights.sum(); val w = r.width - gap * (weights.size - 1); var x = r.left; return weights.map { k -> Rect(x, r.top, x + w * k / total, r.bottom).also { x += w * k / total + gap } } }
            cells = buildMap {
                val top = split(rows[0], listOf(1.35f, 1f, 1.2f, 1f, 1.35f)); listOf(SicBo.SMALL, SicBo.ODD, SicBo.ANY_TRIPLE, SicBo.EVEN, SicBo.BIG).forEachIndexed { i, s -> put(s, top[i]) }
                split(rows[1], List(6) { 1f }).forEachIndexed { i, r -> put(SicBo.DOUBLE + i, r) }
                split(rows[2], List(6) { 1f }).forEachIndexed { i, r -> put(SicBo.TRIPLE + i, r) }
                val th = (rows[3].height - g) / 2; split(Rect(rows[3].left, rows[3].top, rows[3].right, rows[3].top + th), List(7) { 1f }).forEachIndexed { i, r -> put(SicBo.TOTAL + i, r) }
                split(Rect(rows[3].left, rows[3].bottom - th, rows[3].right, rows[3].bottom), List(7) { 1f }).forEachIndexed { i, r -> put(SicBo.TOTAL + 7 + i, r) }
                val ph = (rows[4].height - g) / 2; split(Rect(rows[4].left, rows[4].top, rows[4].right, rows[4].top + ph), List(8) { 1f }).forEachIndexed { i, r -> put(SicBo.PAIR + i, r) }
                split(Rect(rows[4].left, rows[4].bottom - ph, rows[4].right, rows[4].bottom), List(7) { 1f }).forEachIndexed { i, r -> put(SicBo.PAIR + 8 + i, r) }
                split(rows[5], List(6) { 1f }).forEachIndexed { i, r -> put(SicBo.SINGLE + i, r) }
            }
        }
    }
    fun spotAt(p: Offset) = cells.entries.firstOrNull { it.value.inflate(2 * dp).contains(p) }?.key
    fun chipAt(spot: Int) = cells.getValue(spot).let { Offset(it.right - minOf(it.height * .3f, 12 * dp) - 2 * dp, it.bottom - minOf(it.height * .3f, 12 * dp)) }
    fun chipR(spot: Int) = cells.getValue(spot).let { minOf(it.height * .27f, it.width * .2f, 12 * dp) }
    fun rest(i: Int, rounds: Int): Offset { val a = (i * 120f + 30f + (rounds * 47) % 60) * PI.toFloat() / 180f; return dome + Offset(cos(a) * domeR * .36f, sin(a) * domeR * .26f + domeR * .12f) }
}

private fun sicTurn(x: Float, y: Float, z: Float, a: Float): FloatArray { val l = sqrt(x * x + y * y + z * z); val ux = x / l; val uy = y / l; val uz = z / l; val c = cos(a); val s = sin(a); val k = 1 - c; return floatArrayOf(c + ux * ux * k, ux * uy * k - uz * s, ux * uz * k + uy * s, uy * ux * k + uz * s, c + uy * uy * k, uy * uz * k - ux * s, uz * ux * k - uy * s, uz * uy * k + ux * s, c + uz * uz * k) }
private fun sicMul(a: FloatArray, b: FloatArray) = FloatArray(9) { i -> val r = i / 3 * 3; val c = i % 3; a[r] * b[c] + a[r + 1] * b[c + 3] + a[r + 2] * b[c + 6] }

/** Die [i] at [k] 0..1 of a shake: jumping and tumbling under the dome, settling on [face]. */
private fun sicDie(p: SicPlan, i: Int, face: Int, rounds: Int, k: Float): Pair<Offset, DieLook> {
    val rest = p.rest(i, rounds); val still = restingDie(face, .3f + ((rounds * 5 + i * 7) % 9 - 4) * .1f)
    if (k >= 1f) return rest to still
    val left = (1f - k).let { it * it }; val t = k * 9f
    val hop = abs(sin(t * (2.6f + i * .5f) + i * 1.3f)) * 1.25f * left
    val wander = Offset(sin(t * (1.7f + i * .4f) + i) * p.domeR * .22f, cos(t * (1.3f + i * .3f) + i * 2f) * p.domeR * .14f) * left
    val turn = sicMul(sicTurn(1f, .4f * (i - 1), .5f + .2f * i, left * (14f + i * 3f)), sicMul(sicTurn(0f, 1f, 0f, left * (5f - i)), still.turn))
    return (rest + wander) to DieLook(turn, hop)
}

@Composable
private fun SicBoTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<SicBoState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.chips >= 0 && !SicBo.reached(it) }
    var now by remember(session) { mutableStateOf(saved ?: SicBo.new(level, endless, Random.nextLong())) }
    var view by remember(session) { mutableStateOf(now) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer(200); val sparks = remember(session) { Sparks() }
    val shake = remember(session) { Animatable(1f) }; val lit = remember(session) { Animatable(if (now.shown) 1f else 0f) }
    var busy by remember(session) { mutableStateOf(false) }; var plan by remember(session) { mutableStateOf<SicPlan?>(null) }; var shownRounds by remember(session) { mutableStateOf(now.rounds) }
    val goal = SicBo.goal(level)

    fun change(next: SicBoState) { if (next.lent) store.showToast("The house lends you ${SicBo.LOAN} more chips."); if (now.shown && !next.shown) scope.launch { lit.snapTo(0f) }; now = next; view = next }
    fun place(spot: Int) {
        if (busy || finished) return; val next = SicBo.place(now, spot)
        if (SicBo.onTable(next) == SicBo.onTable(now)) { store.showToast("No chips left in hand"); return }
        store.playChipClink(); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); change(next)
    }
    fun go() {
        if (busy || finished) return
        if (!SicBo.canShake(now)) { store.showToast("Put chips on the table first"); return }
        val next = SicBo.shake(now); now = next; busy = true
        scope.launch {
            lit.snapTo(0f); store.playClip("dice_cup_shake.wav", 0, .7f)
            shake.snapTo(0f); launch { shake.animateTo(1f, tween(SicShakeMs, easing = LinearEasing)) }
            tablePause(SicShakeMs * .45f); store.playClip("dice_cup_shake.wav", 2, .45f)
            tablePause(SicShakeMs * .42f); store.playClip("dice_roll_wood_04.wav", 3, .4f)
            tablePause(SicShakeMs * .13f + 60); store.playClip("glass_clink_chime.wav", 0, .35f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            view = next; busy = false
        }
    }

    // The winning places light up, losing chips go to the house, winners come to you.
    LaunchedEffect(session, view.rounds) {
        val s = view; val p = plan ?: return@LaunchedEffect; if (s.rounds <= shownRounds || !s.shown) return@LaunchedEffect; shownRounds = s.rounds
        if (endless) store.updateVaultBestScore(game, s.best)
        launch { lit.animateTo(1f, tween(350)) }
        for (spot in 0 until SicBo.SPOTS) { val a = s.last[spot]; if (a == 0 || SicBo.back(spot, a, s.dice) > 0) continue; sparks.fly(p.chipAt(spot), p.dome, .5f, .05f, .12f) { q, k -> drawChipPile(q, p.chipR(spot) * (1f - .4f * k), a, ink, 3) } }
        tablePause(380); var clinks = 0
        for (spot in 0 until SicBo.SPOTS) { val a = s.last[spot]; val b = SicBo.back(spot, a, s.dice); if (a == 0 || b == 0) continue
            sparks.fly(p.chipAt(spot), Offset(p.size.width / 2, p.size.height + 40 * p.dp), .6f, clinks * .07f, -.15f, { if (clinks++ < 3) store.playChipClink() }) { q, _ -> drawChipPile(q, p.chipR(spot), b, ink, 4) }
            sparks.burst(p.cells.getValue(spot).center, SicGold, p.chipR(spot) * 2.2f, 8, .7f) }
        val net = s.won - s.staked
        if (net > 0) { store.playClip("marimba_win_note.wav", minOf(10, 2 + net / 25), .4f); haptic.performHapticFeedback(HapticFeedbackType.LongPress); sparks.say("+${grouped(net)}", p.dome, SicGold, net >= 100) }
        if (s.dice[0] == s.dice[1] && s.dice[1] == s.dice[2]) for (k in 0..2) sparks.burst(p.dome, SicGold, p.domeR * .6f, 12, 1f)
        if (SicBo.reached(s)) { tablePause(1100); finished = true; store.recordVaultWin(game, s.chips, "${grouped(goal)} chips!", SicBo.stars(s)) }
    }

    CardRoom(
        top = { m, wide -> SlimGoal(m, if (endless) "Endless · best ${grouped(view.best)}" else "Level $level · reach ${grouped(goal)}", if (endless) null else (view.chips.toFloat() / goal).coerceIn(0f, 1f), if (busy) listOf("chips" to grouped(view.chips - SicBo.onTable(view)), "on the table" to grouped(SicBo.onTable(view))) else listOf("chips" to grouped(now.chips - if (now.shown) 0 else SicBo.onTable(now)), "on the table" to grouped(if (now.shown) 0 else SicBo.onTable(now))), wide) },
        tools = { m, wide ->
            Column(m, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(shape = RoundedCornerShape(22.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 6.dp) {
                    val tray: @Composable (Modifier) -> Unit = { t -> ChipTray(SicBo.Chips, now.chip, { it <= maxOf(now.chips, 1) }, ink, t, if (wide) 38.dp else 44.dp) { c -> store.playChipClink(); now = SicBo.chip(now, c); if (!busy) view = now } }
                    val go: @Composable (Modifier) -> Unit = { t -> LookButton(if (busy) "Shaking" else "Shake", t, quiet = busy || !SicBo.canShake(now), height = 50.dp) { go() } }
                    if (wide) Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { tray(Modifier.fillMaxWidth()); go(Modifier.fillMaxWidth()) }
                    else Row(Modifier.height(64.dp).padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) { tray(Modifier.weight(1f)); go(Modifier.width(112.dp)) }
                }
                val wipe: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.Backspace, "Clear", ready = !busy && SicBo.onTable(now) > 0 && !now.shown) { store.playChipClink(); change(SicBo.clear(now)) } }
                val again: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.Replay, "Rebet", ready = !busy && SicBo.canRebet(now)) { store.playChipClink(); change(SicBo.rebet(now)) } }
                val mode: @Composable (Modifier) -> Unit = { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !busy) }
                ToolGrid(Modifier.fillMaxWidth(), false, wipe, again, mode)
            }
        }
    ) { _ ->
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val area = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat()); val density = LocalDensity.current; val here = remember(area, density) { SicPlan(area, density) }
            SideEffect { plan = here }
            ChanceFelt(SicBoCloth, Modifier.fillMaxSize().graphicsLayer())
            Spacer(Modifier.fillMaxSize().graphicsLayer().drawWithCache { onDrawBehind { sicLayout(here, ink) } })
            Box(Modifier.fillMaxSize().semantics { contentDescription = sicWords(view, now) }.arcadeKeys { k, down -> if (down && (k == Key.Spacebar || k == Key.Enter)) { go(); true } else false }
                .pointerInput(here) { detectTapGestures { p -> here.spotAt(p)?.let { place(it) } } }) {
                Canvas(Modifier.fillMaxSize()) {
                    val settled = !busy && view.shown; val win = if (settled) SicBo.winners(view.dice).toSet() else emptySet()
                    for (spot in win) { val r = here.cells.getValue(spot); val round = CornerRadius(minOf(r.height, r.width) * .22f)
                        drawRoundRect(SicLit.copy(alpha = .55f * lit.value), r.topLeft, r.size, round, blendMode = BlendMode.Screen); drawRoundRect(SicGold.copy(alpha = lit.value), r.topLeft, r.size, round, style = Stroke(2.5f * here.dp)) }
                    for (spot in 0 until SicBo.SPOTS) { val a = if (busy) now.last[spot] else if (now.shown) 0 else now.bets[spot]; if (a > 0) drawChipPile(here.chipAt(spot), here.chipR(spot), a, ink, 4) }
                    sicHistory(here, view.history, ink)
                    val k = shake.value; val faces = if (busy) now.dice else view.dice; val rounds = if (busy) now.rounds else view.rounds
                    val jolt = if (k < 1f) Offset(sin(k * 90f) * here.domeR * .03f * (1 - k), cos(k * 77f) * here.domeR * .02f * (1 - k)) else Offset.Zero
                    sicDomeBase(here, jolt)
                    val dice = List(3) { sicDie(here, it, faces[it], rounds, k) }.sortedBy { it.first.y }
                    for ((pos, look) in dice) drawDie(pos + jolt, here.die, look, Color(0xFFFFFDF8), Color(0xFF26202C))
                    sicDomeGlass(here, jolt)
                }
                if (view.shown && !busy) {
                    val d = view.dice; val t = d.sum(); val triple = d[0] == d[1] && d[1] == d[2]; val net = view.won - view.staked
                    val money = if (view.staked == 0) "" else "\n" + if (net > 0) "You win ${grouped(net)}" else if (net == 0) "You break even" else "You lose ${grouped(-net)}"
                    val y = here.pill.y
                    TablePill(Offset(here.dome.x, y), "${d.joinToString(" · ")} = $t, " + (if (triple) "triple" else if (t <= 10) "small" else "big") + money, density, if (net > 0) Color(0xFF2E9E5B) else null, big = net > 0)
                } else if (!busy && SicBo.onTable(now) == 0) TablePill(here.pill, "Bet, then shake", density)
            }
            SparkLayer(sparks, Modifier.fillMaxSize())
        }
    }
}

// ==================== DRAWING ====================

/** A flat die face for the layout: [n] pips, red for one and four as on Asian dice. */
private fun DrawScope.sicFace(c: Offset, s: Float, n: Int) {
    val r = CornerRadius(s * .2f); drawRoundRect(Color.Black.copy(alpha = .3f), c - Offset(s / 2, s / 2) + Offset(0f, s * .06f), Size(s, s), r)
    drawRoundRect(Brush.linearGradient(listOf(Color.White, Color(0xFFE6DED2)), c - Offset(s / 2, s / 2), c + Offset(s / 2, s / 2)), c - Offset(s / 2, s / 2), Size(s, s), r)
    val pip = if (n == 1 || n == 4) SicRed else Color(0xFF26202C); val d = s * .26f; val pr = s * (if (n == 1) .14f else .1f)
    val spots = when (n) { 1 -> listOf(0 to 0); 2 -> listOf(-1 to -1, 1 to 1); 3 -> listOf(-1 to -1, 0 to 0, 1 to 1); 4 -> listOf(-1 to -1, 1 to -1, -1 to 1, 1 to 1); 5 -> listOf(-1 to -1, 1 to -1, 0 to 0, -1 to 1, 1 to 1); else -> listOf(-1 to -1, 1 to -1, -1 to 0, 1 to 0, -1 to 1, 1 to 1) }
    for ((a, b) in spots) drawCircle(pip, pr, c + Offset(a * d, b * d))
}

/** The printed layout, drawn once. */
private fun DrawScope.sicLayout(p: SicPlan, ink: TextMeasurer) {
    val dp = p.dp
    for ((spot, r) in p.cells) {
        val round = CornerRadius(minOf(r.height, r.width) * .22f)
        val tone = when (spot) { SicBo.SMALL, SicBo.BIG -> Color(0xFF0B2A20).copy(alpha = .55f); SicBo.ANY_TRIPLE, in SicBo.TRIPLE until SicBo.TOTAL -> Color(0xFF5A1420).copy(alpha = .5f); else -> Color(0xFF031A12).copy(alpha = .38f) }
        drawRoundRect(tone, r.topLeft, r.size, round); drawRoundRect(SicGold.copy(alpha = .75f), r.topLeft, r.size, round, style = Stroke(1.2f * dp))
        val small = minOf(11.5f * dp, r.height * .24f); val pays = SicBo.pays(spot).removeSuffix(" each")
        fun paysAt(y: Float) = chanceWords(pays, Offset(r.center.x, y), chanceFit(pays, small, r.width * .9f, ink, FontWeight.Bold), SicGold, ink, FontWeight.Bold)
        when (spot) {
            SicBo.SMALL, SicBo.BIG, SicBo.ODD, SicBo.EVEN -> {
                val word = listOf("Small", "Big", "Odd", "Even")[spot]; val cap = chanceFit(word, minOf(r.height * .34f, 26 * dp), r.width * .86f, ink, serif = true)
                chanceWords(word, Offset(r.center.x, r.top + r.height * .36f), cap, Color.White, ink, serif = true)
                val sub = when (spot) { SicBo.SMALL -> "4 to 10 · 1 to 1"; SicBo.BIG -> "11 to 17 · 1 to 1"; else -> "1 to 1" }
                chanceWords(sub, Offset(r.center.x, r.top + r.height * .74f), chanceFit(sub, small, r.width * .9f, ink, FontWeight.Bold), SicGold, ink, FontWeight.Bold)
            }
            SicBo.ANY_TRIPLE -> { val s = minOf(r.height * .3f, r.width * .2f); for (k in 0..2) sicFace(Offset(r.center.x + (k - 1) * s * 1.1f, r.top + r.height * .36f), s, k * 2 + 1); paysAt(r.top + r.height * .78f) }
            in SicBo.DOUBLE until SicBo.TRIPLE -> { val s = minOf(r.height * .42f, r.width * .3f); val f = spot - SicBo.DOUBLE + 1; for (k in 0..1) sicFace(Offset(r.center.x + (k - .5f) * s * 1.15f, r.top + r.height * .36f), s, f); paysAt(r.top + r.height * .82f) }
            in SicBo.TRIPLE until SicBo.TOTAL -> { val s = minOf(r.height * .36f, r.width * .26f); val f = spot - SicBo.TRIPLE + 1; for (k in 0..2) sicFace(Offset(r.center.x + (k - 1) * s * 1.08f, r.top + r.height * .36f), s, f); paysAt(r.top + r.height * .82f) }
            in SicBo.TOTAL until SicBo.PAIR -> { val t = spot - SicBo.TOTAL + 4; chanceWords("$t", Offset(r.center.x, r.top + r.height * .38f), minOf(r.height * .42f, r.width * .5f), Color.White, ink, serif = true); paysAt(r.top + r.height * .8f) }
            in SicBo.PAIR until SicBo.SINGLE -> { val (a, b) = SicBo.Pairs[spot - SicBo.PAIR]; val s = minOf(r.height * .46f, r.width * .36f); sicFace(Offset(r.center.x - s * .56f, r.top + r.height * .36f), s, a); sicFace(Offset(r.center.x + s * .56f, r.top + r.height * .36f), s, b); paysAt(r.top + r.height * .8f) }
            else -> { val s = minOf(r.height * .48f, r.width * .3f); sicFace(Offset(r.center.x - s * .5f, r.center.y), s, spot - SicBo.SINGLE + 1); chanceWords("1 to 1", Offset(r.center.x + s * .75f, r.top + r.height * .38f), chanceFit("1 to 1", small, r.width * .45f, ink, FontWeight.Bold), SicGold, ink, FontWeight.Bold); chanceWords("each", Offset(r.center.x + s * .75f, r.top + r.height * .66f), chanceFit("each", small, r.width * .45f, ink, FontWeight.Bold), SicGold, ink, FontWeight.Bold) }
        }
    }
}

/** The round gold plate the dome stands on. */
private fun DrawScope.sicDomeBase(p: SicPlan, jolt: Offset) {
    val c = p.dome + Offset(0f, p.domeR * .18f) + jolt; val rx = p.domeR * 1.12f; val ry = p.domeR * .52f; val R = p.domeR
    drawOval(Color.Black.copy(alpha = .35f), Offset(c.x - rx * 1.04f, c.y - ry * .8f + R * .12f), Size(rx * 2.08f, ry * 2f))
    drawOval(Brush.linearGradient(listOf(Color(0xFFFFEBB8), Color(0xFFB9822F), Color(0xFFF7D78C), Color(0xFF8F5E1E)), Offset(c.x - rx, c.y - ry), Offset(c.x + rx, c.y + ry)), Offset(c.x - rx, c.y - ry), Size(rx * 2, ry * 2))
    drawOval(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF2B7A62), Color(0xFF0B3528)), c, rx), Offset(c.x - R, c.y - R * .42f), Size(R * 2, R * .84f))
    // The back half of the dome's rim, behind the dice.
    drawArc(Color(0xFF8F5E1E), 180f, 180f, false, Offset(c.x - R, c.y - R * .42f), Size(R * 2, R * .84f), style = Stroke(R * .04f))
}

/** The glass dome over the dice: see-through, with a gold front rim and bright reflections. */
private fun DrawScope.sicDomeGlass(p: SicPlan, jolt: Offset) {
    val c = p.dome + jolt; val R = p.domeR; val base = c.y + R * .18f; val ring = Rect(c.x - R, base - R * .42f, c.x + R, base + R * .42f)
    val shell = Path().apply { moveTo(c.x - R, base); cubicTo(c.x - R, c.y - R * 1.2f, c.x + R, c.y - R * 1.2f, c.x + R, base); arcTo(ring, 0f, 180f, false); close() }
    drawPath(shell, Brush.verticalGradient(listOf(Color.White.copy(alpha = .16f), Color.White.copy(alpha = .04f), Color.White.copy(alpha = .10f)), c.y - R, base + R * .42f))
    drawPath(Path().apply { moveTo(c.x - R, base); cubicTo(c.x - R, c.y - R * 1.2f, c.x + R, c.y - R * 1.2f, c.x + R, base) }, Color.White.copy(alpha = .5f), style = Stroke(R * .025f))
    drawArc(Color.White.copy(alpha = .55f), 200f, 50f, false, Offset(c.x - R * .78f, c.y - R * .76f), Size(R * 1.56f, R * 1.56f), style = Stroke(R * .06f, cap = androidx.compose.ui.graphics.StrokeCap.Round))
    drawOval(Color.White.copy(alpha = .35f), Offset(c.x + R * .25f, c.y - R * .66f), Size(R * .28f, R * .16f))
    drawArc(Brush.linearGradient(listOf(Color(0xFFFFEBB8), Color(0xFFB9822F), Color(0xFFF7D78C)), Offset(c.x - R, base), Offset(c.x + R, base)), 0f, 180f, false, ring.topLeft, ring.size, style = Stroke(R * .06f))
}

/** The last throws: three small faces each, with the total. */
private fun DrawScope.sicHistory(p: SicPlan, history: List<Int>, ink: TextMeasurer) {
    val r = p.past; val dp = p.dp; drawRoundRect(Color.Black.copy(alpha = .28f), r.topLeft, r.size, CornerRadius(12 * dp)); drawRoundRect(SicGold.copy(alpha = .5f), r.topLeft, r.size, CornerRadius(12 * dp), style = Stroke(dp))
    val rowH = minOf(22 * dp, (r.height - 8 * dp) / 7f); val n = ((r.height - 8 * dp) / rowH).toInt(); val s = minOf(rowH * .7f, (r.width - 40 * dp) / 3.6f)
    if (history.isEmpty()) { chanceWords("Last throws", r.center, chanceFit("Last throws", 12 * dp, r.width - 8 * dp, ink, FontWeight.Bold), SicGold.copy(alpha = .7f), ink, FontWeight.Bold); return }
    history.take(n).forEachIndexed { i, h -> val y = r.top + 4 * dp + rowH * (i + .5f); val d = listOf(h / 100, h / 10 % 10, h % 10)
        for (k in 0..2) sicFace(Offset(r.left + 6 * dp + s * (k * 1.12f + .5f), y), s, d[k])
        val t = d.sum(); val tag = if (d[0] == d[1] && d[1] == d[2]) "T" else if (t <= 10) "S" else "B"
        chanceWords("$t$tag", Offset(r.right - 16 * dp, y), minOf(12 * dp, rowH * .6f), if (i == 0) SicGold else Color.White, ink) }
}

private fun sicWords(view: SicBoState, now: SicBoState) = buildString {
    append("Sic Bo table. ${now.chips} chips. ")
    if (view.shown) append("Dice show ${view.dice.joinToString()}, total ${view.dice.sum()}. Paid ${view.won}. ")
    val on = now.bets.withIndex().filter { it.value > 0 }; if (!now.shown && on.isNotEmpty()) append("Bets on ${on.size} places, ${on.sumOf { it.value }} chips.")
}

// ==================== HOW TO PLAY ====================

private fun sicEase(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
private fun DrawScope.sicGuideCloth() { drawRoundRect(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF1F9A74), Color(0xFF07402F)), Offset(size.width * .4f, size.height * .3f), size.maxDimension * .8f), size = size, cornerRadius = CornerRadius(size.minDimension * .08f)) }

internal val SicBoGuide = listOf(
    GuidePage("Three dice, one dome", "Put chips on the layout, then shake. The dice jump under the glass and settle.", 3.4f) { t, _ ->
        sicGuideCloth(); val p = SicPlan(Size(size.width * 1.6f, size.height * 3.2f), Density(size.width / 260f)); val k = ((t - .2f) / 1.8f).coerceIn(0f, 1f)
        translate(size.width / 2 - p.dome.x, size.height * .55f - p.dome.y) { sicDomeBase(p, Offset.Zero); List(3) { sicDie(p, it, listOf(2, 4, 5)[it], 0, k) }.sortedBy { it.first.y }.forEach { (q, l) -> drawDie(q, p.die, l, Color(0xFFFFFDF8), Color(0xFF26202C)) }; sicDomeGlass(p, Offset.Zero) }
    },
    GuidePage("Small or big", "Small is 4 to 10, big is 11 to 17, both pay 1 to 1. A triple loses them.", 3.2f) { t, ink ->
        sicGuideCloth(); val on = (t * 1.2f).toInt() % 2
        for (i in 0..1) { val r = Rect(size.width * (.08f + i * .46f), size.height * .3f, size.width * (.46f + i * .46f), size.height * .62f)
            if (i == on) drawRoundRect(SicLit.copy(alpha = .4f), r.topLeft, r.size, CornerRadius(size.width * .04f)); drawRoundRect(SicGold, r.topLeft, r.size, CornerRadius(size.width * .04f), style = Stroke(size.width * .006f))
            chanceWords(if (i == 0) "Small" else "Big", Offset(r.center.x, r.top + r.height * .38f), size.width * .08f, Color.White, ink, serif = true); chanceWords(if (i == 0) "4 to 10" else "11 to 17", Offset(r.center.x, r.top + r.height * .74f), size.width * .05f, SicGold, ink, FontWeight.Bold) }
    },
    GuidePage("Bigger prizes", "Totals pay up to 60 to 1, a double 10 to 1, a chosen triple 180 to 1.", 3.4f) { t, ink ->
        sicGuideCloth(); val s = size.width * .1f
        listOf(Triple(listOf(4), "60 to 1", 0f), Triple(listOf(3, 3), "10 to 1", .5f), Triple(listOf(6, 6, 6), "180 to 1", 1f)).forEachIndexed { i, (f, w, d) -> val k = sicEase(t, .2f + d, .6f + d); val y = size.height * (.22f + i * .26f)
            if (f.size == 1) chanceWords("4", Offset(size.width * .3f, y), size.width * .1f, Color.White.copy(alpha = k), ink, serif = true) else f.forEachIndexed { j, n -> sicFace(Offset(size.width * .3f + (j - (f.size - 1) / 2f) * s * 1.15f, y), s * k, n) }
            chanceWords(w, Offset(size.width * .7f, y), size.width * .07f, SicGold.copy(alpha = k), ink) }
    },
    GuidePage("Winners light up", "After each shake every winning place glows, and your winning chips come back to you.", 3.2f) { t, ink ->
        sicGuideCloth(); val p = SicPlan(size, Density(size.width / 330f)); sicLayout(p, ink)
        val on = .35f + .35f * sin(t * 4f).coerceAtLeast(0f)
        for (spot in SicBo.winners(listOf(4, 6, 4))) { val r = p.cells.getValue(spot); drawRoundRect(SicLit.copy(alpha = on), r.topLeft, r.size, CornerRadius(minOf(r.width, r.height) * .22f), blendMode = BlendMode.Screen) }
        translate(0f, 0f) { sicDomeBase(p, Offset.Zero); List(3) { sicDie(p, it, listOf(4, 6, 4)[it], 0, 1f) }.sortedBy { it.first.y }.forEach { (q, l) -> drawDie(q, p.die, l, Color(0xFFFFFDF8), Color(0xFF26202C)) }; sicDomeGlass(p, Offset.Zero) }
    }
)

/** Three dice under a glass dome on a gold plate. */
internal fun DrawScope.sicBoCover(ink: TextMeasurer) {
    val u = minOf(size.width, size.height); val c = center + Offset(0f, u * .02f); val R = u * .34f
    drawWinGlow(c, u * .5f, .65f, SicGold)
    val base = c.y + R * .18f; drawOval(Brush.linearGradient(listOf(Color(0xFFFFEBB8), Color(0xFFB9822F), Color(0xFFF7D78C)), Offset(c.x - R, base), Offset(c.x + R, base)), Offset(c.x - R * 1.06f, base - R * .42f), Size(R * 2.12f, R * .95f))
    drawOval(Color(0xFF156B52), Offset(c.x - R * .92f, base - R * .32f), Size(R * 1.84f, R * .72f))
    for (i in 0..2) { val a = (i * 120f + 30f) * PI.toFloat() / 180f; drawDie(c + Offset(cos(a) * R * .38f, sin(a) * R * .22f + R * .12f), R * .36f, restingDie(listOf(6, 6, 6)[i], .3f + i * .4f), Color(0xFFFFFDF8)) }
    val dome = Path().apply { moveTo(c.x - R, base); cubicTo(c.x - R, c.y - R * 1.15f, c.x + R, c.y - R * 1.15f, c.x + R, base); close() }
    drawPath(dome, Color.White.copy(alpha = .12f)); drawPath(dome, Color.White.copy(alpha = .55f), style = Stroke(R * .03f))
    drawArc(Color.White.copy(alpha = .6f), 200f, 50f, false, Offset(c.x - R * .78f, c.y - R * .72f), Size(R * 1.56f, R * 1.56f), style = Stroke(R * .07f, cap = androidx.compose.ui.graphics.StrokeCap.Round))
}
