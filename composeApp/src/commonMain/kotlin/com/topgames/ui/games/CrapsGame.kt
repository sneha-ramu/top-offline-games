package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithCache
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
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

@Composable
internal fun CrapsGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { CrapsTable(game, state, store, endless) }
}

private val CrapsGold = Color(0xFFFFD36A)
private val CrapsPrint = Color(0xFFFDF7EC)
private val CrapsWin = Color(0xFF2E9E5B)
private val CrapsLoss = Color(0xFFB8403A)
private const val CrapsThrowMs = 1500

internal val CrapsCloth = ChanceCloth(
    Color(0xFF2F7BCB) to Color(0xFF113E7C), Color(0xFF1F548F) to Color(0xFF07193A), ChanceRim.WALNUT,
    Color(0xFFA0602F) to Color(0xFF4A240E), Color(0xFF66391A) to Color(0xFF22100A), Color(0xFFFFD98A), 41
)

/** Where everything lies on the table: the back wall, the run where the dice land, then the betting layout. */
private class CrapsPlan(val size: Size, d: Density) {
    val dp: Float; val wall: Rect; val run: Rect; val boxes: List<Rect>; val spots: Map<Int, Rect>; val die: Float; val chipR: Float; val puckR: Float; val flat: Boolean
    init {
        with(d) {
            dp = 1.dp.toPx(); val inner = chanceInner(size, 12.dp.toPx()); val pad = 8.dp.toPx(); val g = 5.dp.toPx(); flat = size.height < size.width * .78f
            val w = inner.width - 2 * pad; val left = inner.left + pad
            wall = Rect(inner.left, inner.top, inner.right, inner.top + (size.height * .055f).coerceIn(16.dp.toPx(), 28.dp.toPx()))
            val h = inner.bottom - pad - wall.bottom - pad
            if (!flat) {
                val shares = listOf(.27f, .155f, .115f, .14f, .105f, .125f); val gaps = g * 5; val unit = (h - gaps) / shares.sum()
                var y = wall.bottom + pad; val rows = shares.map { s -> Rect(left, y, left + w, y + s * unit).also { y += s * unit + g } }
                run = rows[0]; val bw = w / 6f
                boxes = List(6) { Rect(left + it * bw, rows[1].top, left + (it + 1) * bw, rows[1].bottom) }
                spots = buildMap {
                    put(Craps.COME, rows[2]); put(Craps.FIELD, rows[3])
                    put(Craps.DONT, Rect(left, rows[4].top, left + w * .58f - g / 2, rows[4].bottom)); put(Craps.ODDS, Rect(left + w * .58f + g / 2, rows[4].top, left + w, rows[4].bottom))
                    put(Craps.PASS, rows[5]); boxes.forEachIndexed { i, r -> put(Craps.PLACE + i, r) }
                }
            } else {
                val shares = listOf(.30f, .24f, .22f, .22f); val unit = (h - g * 3) / shares.sum()
                var y = wall.bottom + pad; val rows = shares.map { s -> Rect(left, y, left + w, y + s * unit).also { y += s * unit + g } }
                run = rows[0]; val bw = w / 6f
                boxes = List(6) { Rect(left + it * bw, rows[1].top, left + (it + 1) * bw, rows[1].bottom) }
                spots = buildMap {
                    put(Craps.COME, Rect(left, rows[2].top, left + w * .44f - g / 2, rows[2].bottom)); put(Craps.FIELD, Rect(left + w * .44f + g / 2, rows[2].top, left + w, rows[2].bottom))
                    put(Craps.PASS, Rect(left, rows[3].top, left + w * .5f - g / 2, rows[3].bottom)); put(Craps.DONT, Rect(left + w * .5f + g / 2, rows[3].top, left + w * .76f - g / 2, rows[3].bottom))
                    put(Craps.ODDS, Rect(left + w * .76f + g / 2, rows[3].top, left + w, rows[3].bottom)); boxes.forEachIndexed { i, r -> put(Craps.PLACE + i, r) }
                }
            }
            die = minOf(run.height * .30f, w * .105f, 46.dp.toPx()); chipR = minOf(boxes[0].width * .2f, boxes[0].height * .16f, 15.dp.toPx()); puckR = minOf(boxes[0].width * .19f, boxes[0].height * .17f, 15.dp.toPx())
        }
    }
    fun spotAt(p: Offset) = spots.entries.firstOrNull { it.value.contains(p) }?.key
    fun chipAt(spot: Int): Offset {
        val r = spots[spot] ?: boxes[(spot - Craps.COMES).coerceIn(0, 5)]
        return when (spot) {
            in Craps.PLACE..Craps.PLACE + 5 -> Offset(r.right - r.width * .27f, r.bottom - chipR * 1.25f)
            in Craps.COMES..Craps.COMES + 5 -> Offset(r.left + r.width * .27f, r.bottom - chipR * 1.25f)
            Craps.FIELD -> Offset(r.left + r.width * (if (flat) .14f else .1f), r.bottom - r.height * .3f)
            Craps.PASS, Craps.COME -> Offset(r.right - chipR * 2.2f, r.center.y + chipR * .4f)
            else -> Offset(r.right - chipR * 1.7f, r.center.y + chipR * .4f)
        }
    }
    fun rest(i: Int, rolls: Int): Offset { val j = ((rolls * 37 + i * 11) % 7 - 3) * .06f; return Offset(run.center.x + (i - .5f) * die * 1.55f + j * die, run.top + run.height * .52f + (if (i == 0) -.1f else .14f) * die + j * die * .5f) }
    val hand get() = Offset(size.width * .66f, size.height + die * 1.5f)
    val house get() = Offset(size.width / 2, wall.center.y)
    val player get() = Offset(size.width / 2, size.height + 40 * dp)
    fun puck(slot: Int): Offset = if (slot < 0) Offset(run.right - puckR * 1.6f, run.top + puckR * 1.3f + 2 * dp) else boxes[slot].let { Offset(it.center.x, it.top - puckR * 1.3f) }
    val beadR get() = minOf(9 * dp, run.height * .075f)
}

// ---------- dice in flight ----------

private fun crapsTurn(x: Float, y: Float, z: Float, a: Float): FloatArray { val l = sqrt(x * x + y * y + z * z); val ux = x / l; val uy = y / l; val uz = z / l; val c = cos(a); val s = sin(a); val k = 1 - c; return floatArrayOf(c + ux * ux * k, ux * uy * k - uz * s, ux * uz * k + uy * s, uy * ux * k + uz * s, c + uy * uy * k, uy * uz * k - ux * s, uz * ux * k - uy * s, uz * uy * k + ux * s, c + uz * uz * k) }
private fun crapsMul(a: FloatArray, b: FloatArray) = FloatArray(9) { i -> val r = i / 3 * 3; val c = i % 3; a[r] * b[c] + a[r + 1] * b[c + 3] + a[r + 2] * b[c + 6] }

/** Die [i] at [k] 0..1 of a throw: thrown from the hand over the layout, off the back wall, then hopping to rest. */
private fun crapsDie(p: CrapsPlan, i: Int, face: Int, rolls: Int, k: Float): Pair<Offset, DieLook> {
    val rest = p.rest(i, rolls); val yaw = .22f + ((rolls * 7 + i * 5) % 9 - 4) * .08f; val still = restingDie(face, yaw)
    if (k >= 1f) return rest to still
    val hand = p.hand + Offset((i - .5f) * p.die * 1.2f, i * p.die * .4f); val wall = Offset(rest.x + (i - .5f) * p.die * .5f + p.die * .4f, p.wall.bottom + p.die * .6f)
    val hit = .38f + i * .025f; val pos: Offset; val lift: Float
    if (k < hit) { val a = k / hit; pos = hand + (wall - hand) * (a * (1.25f - .25f * a)); lift = 2.8f * sin(PI.toFloat() * a) * (1f - .35f * a) + .35f * a }
    else {
        val a = (k - hit) / (1f - hit); val e = 1f - (1f - a) * (1f - a) * (1f - a); pos = wall + (rest - wall) * e
        lift = when { a < .16f -> .35f * (1f - a / .16f); a < .44f -> { val b = (a - .16f) / .28f; .62f * 4 * b * (1 - b) }; a < .66f -> { val b = (a - .44f) / .22f; .22f * 4 * b * (1 - b) }; a < .8f -> { val b = (a - .66f) / .14f; .07f * 4 * b * (1 - b) }; else -> 0f }
    }
    val left = (1f - k); val spin = (10f + i * 2.5f) * left * left
    val turn = crapsMul(crapsTurn(1f, .15f * (i * 2 - 1), .3f + i * .25f, spin), crapsMul(crapsTurn(0f, 1f, 0f, left * (3.2f - i * 1.4f)), still.turn))
    return pos to DieLook(turn, lift)
}

@Composable
private fun CrapsTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<CrapsState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.chips >= 0 && !Craps.reached(it) }
    var now by remember(session) { mutableStateOf(saved ?: Craps.new(level, endless, Random.nextLong())) }
    var view by remember(session) { mutableStateOf(now) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer(160); val sparks = remember(session) { Sparks() }
    val throwK = remember(session) { Animatable(1f) }; val puck = remember(session) { Animatable(1f) }; val glow = remember(session) { Animatable(0f) }
    var puckFrom by remember(session) { mutableStateOf(Craps.Numbers.indexOf(now.point)) }
    var busy by remember(session) { mutableStateOf(false) }; var plan by remember(session) { mutableStateOf<CrapsPlan?>(null) }
    var shownRolls by remember(session) { mutableStateOf(now.rolls) }; var call by remember(session) { mutableStateOf<String?>(null) }; var hidden by remember(session) { mutableStateOf(-1) }
    val goal = Craps.goal(level)

    fun change(next: CrapsState) { if (next.lent) store.showToast("The house lends you ${Craps.LOAN} more chips."); now = next; view = next; call = null }
    fun bet(spot: Int) {
        if (busy || finished) return
        Craps.refusal(now, spot)?.let { store.showToast(it); return }
        val next = Craps.bet(now, spot); if (Craps.onTable(next) == Craps.onTable(now)) { store.showToast("No chips left in hand"); return }
        store.playChipClink(); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); change(next)
    }
    fun roll() {
        if (busy || finished) return
        if (!Craps.canRoll(now)) { store.showToast(if (now.point == 0) "Put chips on the pass line, then roll" else "Put chips on the table, then roll"); return }
        val before = now; val next = Craps.roll(now); now = next; busy = true; call = null
        scope.launch {
            store.playClip("dice_cup_shake.wav", 0, .55f)
            throwK.snapTo(0f); launch { throwK.animateTo(1f, tween(CrapsThrowMs, easing = LinearEasing)) }
            tablePause(CrapsThrowMs * .38f); store.playClip("dice_roll_wood_01.wav", 0, .75f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            tablePause(CrapsThrowMs * .2f); store.playClip("dice_roll_wood_03.wav", 2, .4f)
            tablePause(CrapsThrowMs * .18f); store.playClip("dice_roll_wood_02.wav", 4, .2f)
            tablePause(CrapsThrowMs * .26f)
            call = Craps.call(next.dice, before.point); puckFrom = Craps.Numbers.indexOf(before.point); view = next; busy = false
        }
    }

    // What the roll did: chips swept to the house, come bets travelling, wins paid to you, the puck turning.
    LaunchedEffect(session, view.rolls) {
        val s = view; val p = plan ?: return@LaunchedEffect; if (s.rolls <= shownRolls) return@LaunchedEffect; shownRolls = s.rolls
        if (endless) store.updateVaultBestScore(game, s.best)
        if (s.lent) store.showToast("The house lends you ${Craps.LOAN} more chips.")
        val to = Craps.Numbers.indexOf(s.point); if (to != puckFrom) launch { puck.snapTo(0f); store.playClip("board_place_2.wav", 0, .5f); puck.animateTo(1f, tween(520, easing = FastOutSlowInEasing)); puckFrom = to }
        val gained = Craps.gained(s); val lost = Craps.lost(s)
        if (s.news.any { it.paid > 0 }) launch { glow.snapTo(0f); glow.animateTo(1f, tween(260)); tablePause(900); glow.animateTo(0f, tween(700)) }
        for (n in s.news) {
            val from = p.chipAt(n.spot)
            if (n.to >= 0) { hidden = n.to; sparks.fly(from, p.chipAt(n.to), .45f, 0f, .2f, { hidden = -1; store.playChipClink() }) { q, _ -> drawChipPile(q, p.chipR, n.stake, ink, 3) } }
            else if (n.paid == 0) sparks.fly(from, p.house, .5f, .05f, .12f) { q, k -> drawChipPile(q, p.chipR * (1f - .4f * k), n.stake, ink, 3) }
        }
        tablePause(320)
        var clinks = 0
        for (n in s.news.filter { it.paid > 0 }) { sparks.fly(p.chipAt(n.spot), p.player, .6f, clinks * .07f, -.15f, { if (clinks++ < 3) store.playChipClink() }) { q, _ -> drawChipPile(q, p.chipR, n.paid, ink, 4) }; sparks.burst(p.chipAt(n.spot), CrapsGold, p.chipR * 2.2f, 8, .7f) }
        if (gained > lost) { store.playClip("marimba_win_note.wav", minOf(9, 2 + gained / 25), .4f); haptic.performHapticFeedback(HapticFeedbackType.LongPress); sparks.say("+${grouped(gained - lost)}", p.run.center, CrapsGold, gained - lost >= 100) }
        else if (lost > 0 && gained == 0) store.playClip("card_deal_slide_02.wav", -3, .35f)
        if (Craps.reached(s)) { tablePause(1100); finished = true; store.recordVaultWin(game, Craps.wealth(s), "${grouped(goal)} chips!", Craps.stars(s)) }
    }

    CardRoom(
        top = { m, wide -> SlimGoal(m, if (endless) "Endless · best ${grouped(view.best)}" else "Level $level · reach ${grouped(goal)}", if (endless) null else (Craps.wealth(view).toFloat() / goal).coerceIn(0f, 1f), listOf("in hand" to grouped(now.chips), "on the table" to grouped(Craps.onTable(now))), wide) },
        tools = { m, wide ->
            Column(m, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(shape = RoundedCornerShape(22.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 6.dp) {
                    val tray: @Composable (Modifier) -> Unit = { t -> ChipTray(Craps.Chips, now.chip, { it <= maxOf(now.chips, 1) }, ink, t, if (wide) 38.dp else 44.dp) { c -> store.playChipClink(); now = Craps.chip(now, c); if (!busy) view = now } }
                    val go: @Composable (Modifier) -> Unit = { t -> LookButton(if (busy) "Rolling" else "Roll", t, quiet = busy || !Craps.canRoll(now), height = 50.dp) { roll() } }
                    if (wide) Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { tray(Modifier.fillMaxWidth()); go(Modifier.fillMaxWidth()) }
                    else Row(Modifier.height(64.dp).padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) { tray(Modifier.weight(1f)); go(Modifier.width(112.dp)) }
                }
                val wipe: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.Backspace, "Take back", ready = !busy && Craps.canClear(now)) { if (Craps.canClear(now)) { store.playChipClink(); change(Craps.clear(now)) } } }
                val again: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.Replay, "Rebet", ready = !busy && Craps.canRebet(now)) { store.playChipClink(); change(Craps.rebet(now)) } }
                val mode: @Composable (Modifier) -> Unit = { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !busy) }
                ToolGrid(Modifier.fillMaxWidth(), false, wipe, again, mode)
            }
        }
    ) { _ ->
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val area = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat()); val density = LocalDensity.current; val here = remember(area, density) { CrapsPlan(area, density) }
            SideEffect { plan = here }
            ChanceFelt(CrapsCloth, Modifier.fillMaxSize().graphicsLayer())
            CrapsLayout(here, ink, Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().semantics { contentDescription = crapsWords(view, now) }.arcadeKeys { k, down -> if (down && (k == Key.Spacebar || k == Key.Enter)) { roll(); true } else false }.pointerInput(here) {
                awaitEachGesture {
                    val down = awaitFirstDown(); var last = down.position
                    while (true) { val e = awaitPointerEvent(); val c = e.changes.firstOrNull() ?: break; last = c.position; if (!c.pressed) break }
                    val move = last - down.position
                    if (move.y < -46.dp.toPx() && move.y < -kotlin.math.abs(move.x)) roll()
                    else if (move.getDistance() < 14.dp.toPx()) here.spotAt(down.position)?.let { bet(it) }
                }
            }) {
                Canvas(Modifier.fillMaxSize()) {
                    val s = if (busy) view else now; val settled = !busy
                    crapsBeads(here, view.history, ink)
                    crapsLive(here, s, view.point, ink)
                    if (glow.value > .01f && settled) for (n in view.news) if (n.paid > 0) here.spots[if (n.spot >= Craps.COMES) n.spot - Craps.COMES + Craps.PLACE else n.spot]?.let { r -> drawRoundRect(Color(0xFFFFE9A8).copy(alpha = .55f * glow.value), r.topLeft, r.size, CornerRadius(9 * here.dp), blendMode = BlendMode.Screen); drawRoundRect(CrapsGold.copy(alpha = glow.value), r.topLeft, r.size, CornerRadius(9 * here.dp), style = Stroke(3 * here.dp)) }
                    for (spot in listOf(Craps.PASS, Craps.DONT, Craps.ODDS, Craps.COME, Craps.FIELD) + (0..5).map { Craps.PLACE + it } + (0..5).map { Craps.COMES + it }) {
                        val a = Craps.amountAt(s, spot); if (a > 0 && spot != hidden) drawChipPile(here.chipAt(spot), here.chipR, a, ink, 5)
                    }
                    // The puck: black OFF side resting by the 4, white ON side on the point.
                    val target = Craps.Numbers.indexOf(view.point); val k = puck.value
                    val at = here.puck(puckFrom) + (here.puck(target) - here.puck(puckFrom)) * k; val hop = sin(PI.toFloat() * k) * here.puckR * .9f
                    crapsPuck(at - Offset(0f, hop), here.puckR, if (k < .5f) puckFrom >= 0 else target >= 0, ink, hop / here.puckR)
                    // The dice, the nearer one last.
                    val k2 = throwK.value; val faces = if (busy) now.dice else view.dice; val rolls = if (busy) now.rolls else view.rolls
                    val two = List(2) { crapsDie(here, it, faces[it], rolls, k2) }.sortedBy { it.first.y }
                    for ((pos, look) in two) drawDie(pos, here.die, look)
                }
                val line = call; val p = here
                if (line != null && !busy) {
                    val g = Craps.gained(view); val l = Craps.lost(view)
                    val money = if (g > l) "\nYou win ${grouped(g - l)}" else if (l > g) "\nYou lose ${grouped(l - g)}" else ""
                    TablePill(Offset(if (p.flat) p.run.left + p.run.width * .77f else p.size.width / 2, p.run.bottom - 20 * p.dp - if (money.isEmpty()) 0f else 10 * p.dp), line + money, density, if (g > l) CrapsWin else if (l > g) CrapsLoss else null, big = g > l)
                } else if (!busy) {
                    val hint = when { view.point != 0 -> "The point is ${view.point}"; Craps.onTable(now) == 0 -> "Chips on the pass line, then roll"; else -> "Swipe up or press Roll" }
                    TablePill(Offset(if (p.flat) p.run.left + p.run.width * .77f else p.size.width / 2, p.run.bottom - 20 * p.dp), hint, density)
                }
            }
            SparkLayer(sparks, Modifier.fillMaxSize())
        }
    }
}

// ==================== THE LAYOUT ====================

/** The printed layout: drawn once and kept, as it never changes. */
@Composable
private fun CrapsLayout(p: CrapsPlan, ink: TextMeasurer, modifier: Modifier) {
    Spacer(modifier.graphicsLayer().drawWithCache { onDrawBehind { crapsWall(p); crapsPrint(p, ink) } })
}

/** The back wall: rubber studded with little pyramids, so the dice bounce at random. */
private fun DrawScope.crapsWall(p: CrapsPlan) {
    val r = p.wall; val dp = p.dp
    clipRect(r.left, r.top, r.right, r.bottom) {
        drawRect(Brush.verticalGradient(listOf(Color(0xFF2A2630), Color(0xFF15131A)), r.top, r.bottom), r.topLeft, r.size)
        val s = r.height * .42f; val cols = (r.width / s).toInt() + 2
        for (row in 0..1) for (c in 0..cols) {
            val cx = r.left + c * s + if (row == 1) s / 2 else 0f; val cy = r.top + r.height * (.3f + row * .42f); val h = s * .46f
            val top = Offset(cx, cy - h); val rt = Offset(cx + h, cy); val bt = Offset(cx, cy + h); val lf = Offset(cx - h, cy); val mid = Offset(cx, cy)
            drawPath(Path().apply { moveTo(lf.x, lf.y); lineTo(top.x, top.y); lineTo(mid.x, mid.y); close() }, Color(0xFF6B6474))
            drawPath(Path().apply { moveTo(top.x, top.y); lineTo(rt.x, rt.y); lineTo(mid.x, mid.y); close() }, Color(0xFF4A4552))
            drawPath(Path().apply { moveTo(rt.x, rt.y); lineTo(bt.x, bt.y); lineTo(mid.x, mid.y); close() }, Color(0xFF1B1820))
            drawPath(Path().apply { moveTo(bt.x, bt.y); lineTo(lf.x, lf.y); lineTo(mid.x, mid.y); close() }, Color(0xFF34303B))
        }
    }
    drawLine(Color(0xFFE9C46A), Offset(r.left, r.bottom), Offset(r.right, r.bottom), 2 * dp)
    drawRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = .35f), Color.Transparent), r.bottom, r.bottom + 10 * dp), Offset(r.left, r.bottom), Size(r.width, 10 * dp))
}

private fun DrawScope.crapsBox(r: Rect, dp: Float, fill: Float = .10f) {
    val round = CornerRadius(9 * dp)
    drawRoundRect(Color.White.copy(alpha = fill), r.topLeft, r.size, round)
    drawRoundRect(CrapsPrint.copy(alpha = .8f), r.topLeft, r.size, round, style = Stroke(1.6f * dp))
}

/** Every printed word and line of the layout. */
private fun DrawScope.crapsPrint(p: CrapsPlan, ink: TextMeasurer) {
    val dp = p.dp
    // Place numbers, spelled the classic way.
    p.boxes.forEachIndexed { i, r ->
        crapsBox(r, dp, .06f); val n = Craps.Numbers[i]; val word = when (n) { 6 -> "Six"; 9 -> "Nine"; else -> "$n" }
        val cap = chanceFit(word, minOf(r.height * .34f, 34 * dp), r.width * .86f, ink, serif = true)
        chanceWords(word, Offset(r.center.x, r.top + r.height * .47f), cap, CrapsPrint, ink, FontWeight.Black, serif = true)
        val (a, b) = Craps.placePays(n); val pc = chanceFit("$a to $b", minOf(12.5f * dp, r.height * .17f), r.width * .86f, ink, FontWeight.Bold)
        chanceWords("$a to $b", Offset(r.center.x, r.top + r.height * .15f), pc, CrapsGold, ink, FontWeight.Bold)
    }
    fun big(spot: Int, title: String, sub: String?, colour: Color = CrapsPrint, fill: Float = .10f) {
        val r = p.spots.getValue(spot); crapsBox(r, dp, fill); val room = r.width - p.chipR * 5.2f; val two = sub != null && r.height > 42 * dp
        val cx = r.left + 6 * dp + room / 2
        val cap = chanceFit(title, minOf(r.height * (if (two) .36f else .46f), 34 * dp), room, ink, serif = true)
        chanceWords(title, Offset(cx, r.top + r.height * (if (two) .40f else .5f)), cap, colour, ink, FontWeight.Black, serif = true)
        if (two) chanceWords(sub!!, Offset(cx, r.top + r.height * .77f), chanceFit(sub, minOf(13 * dp, r.height * .2f), room, ink, FontWeight.Bold), CrapsGold, ink, FontWeight.Bold)
    }
    big(Craps.COME, "Come", "Pays 1 to 1 · opens with the point", Color(0xFFFF8A7A))
    big(Craps.PASS, "Pass line", "Pays 1 to 1", fill = .16f)
    big(Craps.DONT, "Don't pass bar", "Pays 1 to 1 · 12 stands off", fill = .02f)
    big(Craps.ODDS, "Odds", null, fill = .14f)
    // The field: numbers in a row, 2 and 12 in gold rings.
    val f = p.spots.getValue(Craps.FIELD); crapsBox(f, dp, .12f)
    val labelW = f.width * (if (p.flat) .26f else .2f); val twoF = f.height > 42 * dp
    chanceWords("Field", Offset(f.left + labelW / 2 + 4 * dp, f.top + f.height * (if (twoF) .36f else .5f)), chanceFit("Field", minOf(f.height * .34f, 30 * dp), labelW * .86f, ink, serif = true), CrapsPrint, ink, FontWeight.Black, serif = true)
    val nums = listOf(2, 3, 4, 9, 10, 11, 12); val left = f.left + labelW; val step = (f.right - 8 * dp - left) / nums.size; val cap = minOf(f.height * .3f, step * .5f, 26 * dp)
    nums.forEachIndexed { i, n ->
        val c = Offset(left + step * (i + .5f), f.top + f.height * (if (twoF) .38f else .5f))
        if (n == 2 || n == 12) drawCircle(CrapsGold, cap * .82f, c, style = Stroke(1.6f * dp))
        chanceWords("$n", c, cap, CrapsGold, ink, FontWeight.Black)
    }
    val fs = "2 pays double · 12 pays triple · others 1 to 1"
    if (twoF) chanceWords(fs, Offset((left + f.right) / 2, f.top + f.height * .78f), chanceFit(fs, minOf(13 * dp, f.height * .19f), f.right - left - 6 * dp, ink, FontWeight.Bold), CrapsPrint.copy(alpha = .9f), ink, FontWeight.Bold)
}

/** Shading over the places that can't take chips right now. */
private fun DrawScope.crapsLive(p: CrapsPlan, s: CrapsState, point: Int, ink: TextMeasurer) {
    for (spot in listOf(Craps.PASS, Craps.DONT, Craps.COME, Craps.ODDS)) {
        val closed = Craps.refusal(s.copy(point = point), spot) != null && Craps.amountAt(s, spot) == 0
        if (closed) p.spots[spot]?.let { r -> drawRoundRect(Color(0xFF061229).copy(alpha = .34f), r.topLeft, r.size, CornerRadius(9 * p.dp)) }
    }
    val r = p.spots.getValue(Craps.ODDS)
    if (r.height > 42 * p.dp) { val (a, b) = Craps.trueOdds(maxOf(point, 4)); val sub = if (point != 0) "Pays $a to $b on $point" else "No house edge"; val room = r.width - p.chipR * 3f
        chanceWords(sub, Offset(r.left + 6 * p.dp + room / 2, r.top + r.height * .77f), chanceFit(sub, minOf(13 * p.dp, r.height * .2f), room, ink, FontWeight.Bold), CrapsGold, ink, FontWeight.Bold) }
}

/** The puck: a thick disc, white ON or black OFF. [lift] 0..1 grows its shadow. */
private fun DrawScope.crapsPuck(c: Offset, r: Float, on: Boolean, ink: TextMeasurer, lift: Float = 0f) {
    drawOval(Color.Black.copy(alpha = .35f / (1f + lift)), Offset(c.x - r * 1.05f + r * .1f, c.y + r * (.2f + lift * .9f)), Size(r * 2.1f, r * 1.1f))
    val face = if (on) Color(0xFFF7F3EA) else Color(0xFF1E1B22); val side = if (on) Color(0xFFBDB6A8) else Color(0xFF0B0A0D)
    drawCircle(side, r, c + Offset(0f, r * .18f))
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(lerp(face, Color.White, .3f), face), c - Offset(r * .3f, r * .35f), r * 1.4f), r, c)
    drawCircle(if (on) Color(0xFF1E1B22).copy(alpha = .5f) else Color.White.copy(alpha = .4f), r * .84f, c, style = Stroke(r * .06f))
    chanceWords(if (on) "On" else "Off", c, r * .72f, if (on) Color(0xFF1E1B22) else Color.White, ink, FontWeight.Black)
}

/** The last rolls as beads under the wall: sevens red, craps dark, the rest blue. Newest first, with a ring. */
private fun DrawScope.crapsBeads(p: CrapsPlan, history: List<Int>, ink: TextMeasurer) {
    val r = p.beadR; val n = ((p.run.width - 16 * p.dp) / (r * 2.4f)).toInt().coerceAtMost(14)
    history.take(n).forEachIndexed { i, t ->
        val c = Offset(p.run.left + 8 * p.dp + r * 1.2f + i * r * 2.4f, p.run.top + r + 5 * p.dp)
        drawBead(c, r, when (t) { 7 -> Color(0xFFD8364A); 2, 3, 12 -> Color(0xFF3A3448); 11 -> Color(0xFF1F9D63); else -> Color(0xFF3E6FB8) }, "$t", ink, i == 0)
    }
}

private fun crapsWords(view: CrapsState, now: CrapsState) = buildString {
    append("Craps table. ${now.chips} chips in hand. ")
    append(if (view.point == 0) "The puck is off: come-out roll. " else "The point is ${view.point}. ")
    if (view.rolls > 0) append("Dice show ${view.dice[0]} and ${view.dice[1]}. ")
    val bets = listOf("pass line" to now.pass, "don't pass" to now.dont, "odds" to now.odds, "come" to now.come, "field" to now.field) + Craps.Numbers.mapIndexed { i, n -> "place $n" to now.place[i] } + Craps.Numbers.mapIndexed { i, n -> "come on $n" to now.comes[i] }
    val on = bets.filter { it.second > 0 }; if (on.isEmpty()) append("No bets.") else append("Bets: " + on.joinToString { "${it.first} ${it.second}" } + ".")
}

// ==================== HOW TO PLAY ====================

private fun crapsEase(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
private fun DrawScope.crapsCloth() { drawRoundRect(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF2F7BCB), Color(0xFF113E7C)), Offset(size.width * .4f, size.height * .3f), size.maxDimension * .8f), size = size, cornerRadius = CornerRadius(size.minDimension * .08f)) }
private fun DrawScope.crapsGuideDice(t: Float, a: Int, b: Int, c: Offset, s: Float, start: Float = .2f) {
    val k = crapsEase(t, start, start + 1.1f)
    for (i in 0..1) { val face = if (i == 0) a else b; val spin = (1 - k) * 9f; val look = if (k >= 1f) restingDie(face, .2f + i * .3f) else DieLook(crapsMul(crapsTurn(1f, .2f, .4f, spin), restingDie(face, .2f + i * .3f).turn), sin(k * PI.toFloat() * 2f).let { kotlin.math.abs(it) } * (1 - k) * 1.6f)
        drawDie(c + Offset((i - .5f) * s * 1.6f + (1 - k) * s * 2f, (1 - k) * s * 2.5f), s, look) }
}

internal val CrapsGuide = listOf(
    GuidePage("The come-out roll", "With the puck off, 7 or 11 wins on the pass line and 2, 3 or 12 loses. Any other number becomes the point.", 3.4f) { t, ink ->
        crapsCloth(); val s = size.width * .13f
        crapsGuideDice(t, 5, 6, Offset(size.width * .5f, size.height * .36f), s)
        val k = crapsEase(t, 1.5f, 1.9f); chanceWords("Yo, eleven!", Offset(size.width * .5f, size.height * .66f), size.width * .08f, CrapsGold.copy(alpha = k), ink, serif = true)
        drawChipPile(Offset(size.width * .5f, size.height * (.92f - .04f * k)), size.width * .05f, 25 + (if (t > 2f) 25 else 0), ink, 4)
    },
    GuidePage("Hit the point again", "The puck turns on. Roll the point again before a 7 and the pass line wins.", 3.6f) { t, ink ->
        crapsCloth(); val box = Rect(size.width * .3f, size.height * .1f, size.width * .7f, size.height * .42f)
        drawRoundRect(CrapsPrint, box.topLeft, box.size, CornerRadius(size.width * .03f), style = Stroke(size.width * .008f)); chanceWords("Six", box.center, size.width * .1f, CrapsPrint, ink, serif = true)
        val k = crapsEase(t, .3f, .9f); crapsPuck(Offset(box.left + size.width * .07f, box.top + size.width * .07f - (1 - k) * size.height * .2f), size.width * .055f, k > .5f, ink, (1 - k))
        crapsGuideDice(t, 2, 4, Offset(size.width * .5f, size.height * .7f), size.width * .11f, 1.3f)
    },
    GuidePage("Odds pay true", "Behind a pass bet, odds pay 2 to 1 on 4 and 10, 3 to 2 on 5 and 9, and 6 to 5 on 6 and 8, with no house edge.", 3.4f) { t, ink ->
        crapsCloth(); val u = size.width
        listOf("4 · 10" to "2 to 1", "5 · 9" to "3 to 2", "6 · 8" to "6 to 5").forEachIndexed { i, (a, b) -> val k = crapsEase(t, .2f + i * .35f, .6f + i * .35f); val y = size.height * (.2f + i * .24f)
            chanceWords(a, Offset(u * .3f, y), u * .07f, CrapsPrint.copy(alpha = k), ink, serif = true); chanceWords(b, Offset(u * .7f, y), u * .07f, CrapsGold.copy(alpha = k), ink) }
    },
    GuidePage("Field and place bets", "The field wins at once on 2, 3, 4, 9, 10, 11 or 12. A place bet wins every time its number comes before a 7.", 3.4f) { t, ink ->
        crapsCloth(); val u = size.width; val nums = listOf(2, 3, 4, 9, 10, 11, 12)
        nums.forEachIndexed { i, n -> val c = Offset(u * (.14f + i * .12f), size.height * .3f); val lit = ((t * 2.2f).toInt() % nums.size) == i
            if (lit) drawWinGlow(c, u * .09f, 1f); if (n == 2 || n == 12) drawCircle(CrapsGold, u * .05f, c, style = Stroke(u * .006f)); chanceWords("$n", c, u * .06f, CrapsGold, ink) }
        drawChipPile(Offset(u * .5f, size.height * .75f), u * .055f, 25, ink, 3); chanceWords("Win, and the bet stays up", Offset(u * .5f, size.height * .9f), u * .045f, CrapsPrint, ink, FontWeight.Bold)
    }
)

/** Two dice in mid-tumble over a puck that says On. */
internal fun DrawScope.crapsCover(ink: TextMeasurer) {
    val u = minOf(size.width, size.height)
    drawWinGlow(center, u * .48f, .7f, CrapsGold)
    crapsPuck(center + Offset(u * .2f, u * .2f), u * .11f, true, ink)
    drawDie(center + Offset(-u * .2f, u * .02f), u * .26f, DieLook(crapsMul(crapsTurn(1f, .3f, .5f, .5f), restingDie(5, .3f).turn), .4f))
    drawDie(center + Offset(u * .12f, -u * .14f), u * .24f, DieLook(crapsMul(crapsTurn(.4f, 1f, .2f, -.6f), restingDie(6, -.3f).turn), .8f))
}
