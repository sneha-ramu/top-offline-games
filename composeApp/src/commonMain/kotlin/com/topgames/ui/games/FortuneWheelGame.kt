package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.FastForward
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
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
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
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.currentEpochDay
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

@Composable
internal fun FortuneWheelGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { FortuneWheelTable(game, state, store, endless) }
}

private val WheelGold = Color(0xFFFFD45E)
private const val WheelStep = 15f

/** A wedge's colour by what it pays. */
private fun wheelColour(kind: Int) = when (kind) {
    FortuneWheel.BONUS -> Color(0xFFFFC234); 0 -> Color(0xFF2E3560); 5 -> Color(0xFF1C9C9A); 10 -> Color(0xFF2E6BE6); 15 -> Color(0xFF8A44D8); 20 -> Color(0xFFE0358A); 30 -> Color(0xFFF2582E); else -> Color(0xFFE8202E)
}

/** Where the wheel and the plaque sit. */
private class WheelPlan(val dp: Float, val c: Offset, val r: Float, val plaque: Rect)

private fun wheelPlanFor(size: Size, d: Density): WheelPlan = with(d) {
    val dp = 1.dp.toPx(); val w = size.width; val h = size.height
    val ph = 50 * dp; val top = 22 * dp
    val r = minOf(w * .44f, (h - ph - top - 22 * dp) / 2f, 300 * dp)
    val c = Offset(w / 2, (h - ph - top - 12 * dp - 2 * r) / 2 + top + r)
    val half = minOf(w * .46f, maxOf(r * 1.15f, 150 * dp), 260 * dp)
    WheelPlan(dp, c, r, Rect(w / 2 - half, c.y + r + 12 * dp, w / 2 + half, c.y + r + 12 * dp + ph))
}

/** The wheel turning: its angle in degrees (clockwise), the flapper's bend 0..1, and how fast it goes. */
@Stable
private class WheelSpinner(start: Float) {
    var angle by mutableFloatStateOf(start); var flap by mutableFloatStateOf(0f); var speed by mutableFloatStateOf(0f)
    var turning by mutableStateOf(false)

    /** Turns from where it is at [v0] degrees a second, slowing evenly, to rest on [target] (mod 360) after at least two turns. */
    suspend fun run(v0: Float, target: Float, quick: Boolean, tick: (Float) -> Unit) {
        turning = true
        val decel0 = if (quick) 520f else 300f
        val d0 = maxOf(v0 * v0 / (2 * decel0), 720f)
        val d = d0 + ((target - (angle + d0)).mod(360f))
        val v = maxOf(v0, sqrt(2 * decel0 * d) * .8f); val a = v * v / (2 * d); val total = v / a
        val a0 = angle; var t = 0f; var last = withFrameNanos { it }; var lastPeg = floor(wheelPointer(angle) / WheelStep)
        while (t < total) withFrameNanos { now ->
            val dt = ((now - last) / 1e9f).coerceIn(0f, .05f); last = now; t = (t + dt).coerceAtMost(total)
            angle = a0 + v * t - a * t * t / 2; speed = v - a * t
            val ph = wheelPointer(angle); val peg = floor(ph / WheelStep)
            if (peg != lastPeg) { lastPeg = peg; tick(speed) }
            // The flapper rides up on each peg as it comes, then snaps back off it.
            val gap = ph - peg * WheelStep; val zone = 4.5f
            flap = if (gap < zone) maxOf(1f - gap / zone, flap * exp(-dt * 16f)) else flap * exp(-dt * 16f)
        }
        angle = a0 + d; speed = 0f
        while (flap > .01f) withFrameNanos { flap *= .8f }
        flap = 0f; turning = false
    }
}

/** The place on the wheel (degrees clockwise from wedge 0's start) under the pointer at the top. */
private fun wheelPointer(angle: Float) = (-angle).mod(360f)
/** The angle that puts [spot] of wedge [w] under the pointer. */
private fun wheelRest(w: Int, spot: Float) = (-(w + spot) * WheelStep).mod(360f)

@Composable
private fun FortuneWheelTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<FortuneWheelState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.chips >= 0 && it.wedge in FortuneWheel.Wedges.indices }
    var now by remember(session) { mutableStateOf(saved ?: FortuneWheel.new(level, endless, Random.nextLong())) }
    var view by remember(session) { mutableStateOf(now) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }
    val today = remember(session) { currentEpochDay() }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer(120); val sparks = remember(session) { Sparks() }
    val wheel = remember(session) { WheelSpinner(wheelRest(now.wedge, now.spot)) }
    val counted = remember(session) { Animatable(if (now.spins > 0) now.win.toFloat() else 0f) }
    val lids = remember(session) { List(3) { Animatable(if (now.picked >= 0) 1f else 0f) } }
    var busy by remember(session) { mutableStateOf(false) }; var quick by remember(session) { mutableStateOf(false) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var party by remember(session) { mutableStateOf(false) }; val first = remember(session) { now.spins }; var picks by remember(session) { mutableStateOf(0) }
    var plan by remember(session) { mutableStateOf<WheelPlan?>(null) }; val goal = FortuneWheel.goal(level)
    val clock by rememberChanceClock(busy || party || wheel.turning)
    var lastTick by remember(session) { mutableStateOf(0L) }

    fun go(next: FortuneWheelState, v0: Float) {
        now = next; busy = true; party = false; cheer = null
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        scope.launch {
            counted.snapTo(0f); lids.forEach { it.snapTo(0f) }
            wheel.run(v0, wheelRest(next.wedge, next.spot), quick) { sp ->
                val t = wheelMillis(); if (t - lastTick > 45) { lastTick = t; store.playClip("chance_flap.wav", ((sp / 120f).toInt() - 4).coerceIn(-4, 4), (.25f + sp / 2400f).coerceAtMost(.55f)) }
            }
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            view = next; busy = false
        }
    }
    fun spin(v0: Float = 900f) {
        if (busy || finished || FortuneWheel.waiting(now)) return
        val lent = now.loans; val next = FortuneWheel.spin(now); if (next.loans > lent) store.showToast("The house lends you ${ChanceBank.LOAN} more chips.")
        store.playClip("chance_lever.wav", 4, .3f); go(next, v0)
    }
    fun daily(v0: Float = 900f) {
        if (busy || finished || !FortuneWheel.freeReady(now, today)) return
        store.playClip("chance_bonus.wav", 5, .4f); go(FortuneWheel.freeSpin(now, today), v0)
    }
    fun pick(k: Int) {
        if (busy || !FortuneWheel.waiting(view)) return
        val next = FortuneWheel.pick(view, k); now = next; busy = true
        store.playClip("chance_cup.wav", 0, .55f); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        scope.launch {
            lids[k].animateTo(1f, spring(dampingRatio = .5f, stiffness = 260f)); tablePause(500)
            for (j in 0..2) if (j != k) launch { lids[j].animateTo(1f, tween(320)) }
            tablePause(200); view = next; picks++; busy = false
        }
    }

    // A result: the wedge glows, the prize counts up; a bonus wedge waits for a chest.
    LaunchedEffect(session, view.spins, picks) {
        val s = view; if (finished) return@LaunchedEffect
        if (endless && (s.spins > first || picks > 0)) store.updateVaultBestScore(game, s.best)
        val fresh = s.spins > first || picks > 0
        if (fresh && FortuneWheel.waiting(s)) { cheer = "Bonus! Pick a chest"; store.playClip("chance_bonus.wav", 0, .55f); party = true; tablePause(1300); cheer = null; party = false; return@LaunchedEffect }
        if (fresh && s.win > 0) {
            val k = s.win.toFloat() / s.base.coerceAtLeast(1); val big = k >= 3f
            party = true
            store.playClip("coins_in.wav", 0, if (big) .6f else .38f)
            plan?.let { p -> sparks.burst(Offset(p.c.x, p.c.y - p.r * .8f), WheelGold, p.r * .18f, if (big) 18 else 8, 1.2f) }
            if (big) { cheer = if (k >= 10f) "Ten times!" else "Big win!"; store.playClip("glass_clink_chime.wav", 0, .5f) }
            val steps = (k * 3).toInt().coerceIn(2, 16)
            launch { repeat(steps) { tablePause(70); store.playClip("marimba_win_note.wav", (it * 12 / steps).coerceAtMost(12), .3f) } }
            counted.animateTo(s.win.toFloat(), tween(steps * 70, easing = LinearEasing))
            tablePause(if (big) 1300 else 700); cheer = null; party = false
        }
        if (FortuneWheel.reached(s)) { tablePause(500); finished = true; store.recordVaultWin(game, s.chips, "${grouped(goal)} chips!", FortuneWheel.stars(s)) }
    }

    val freeReady = FortuneWheel.freeReady(now, today)
    CardRoom(
        top = { m, wide -> SlimGoal(m, if (endless) "Endless · best ${grouped(view.best)}" else "Level $level · reach ${grouped(goal)}", if (endless) null else (wheelShown(now, view, busy, counted.value).toFloat() / goal).coerceIn(0f, 1f), listOf("chips" to grouped(wheelShown(now, view, busy, counted.value)), "best win" to grouped(view.biggest)), wide) },
        tools = { m, wide ->
            Column(m, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val wait = FortuneWheel.waiting(now)
                ChanceBetBar(now.bet, !busy && !wait && now.bet > FortuneWheel.Bets[0], !busy && !wait && FortuneWheel.raise(now) != now, { store.playChipClink(); now = FortuneWheel.lower(now); view = view.copy(bet = now.bet) }, { store.playChipClink(); now = FortuneWheel.raise(now); view = view.copy(bet = now.bet) },
                    if (wait) "Pick one" else "Spin", busy || wait, { spin() }, wide)
                val gift: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.CardGiftcard, if (freeReady) "Free spin" else "Tomorrow", active = freeReady && !busy, ready = freeReady && !busy && !wait) { daily() } }
                val fast: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.FastForward, "Quick", active = quick) { quick = !quick; store.playTap() } }
                val mode: @Composable (Modifier) -> Unit = { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !busy && !wait) }
                ToolGrid(Modifier.fillMaxWidth(), false, gift, fast, mode)
            }
        }
    ) { _ ->
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val area = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat()); val density = LocalDensity.current; val here = remember(area, density) { wheelPlanFor(area, density) }
            SideEffect { plan = here }
            val side = (here.r * 2).roundToInt().coerceAtLeast(8)
            val face = remember(side, density) { ChanceSprites(side, side, density, 1) { wheelFace(it, ink) } }
            val dark = Look.dark
            Canvas(Modifier.fillMaxSize().semantics { contentDescription = wheelWords(view, busy, freeReady) }.pointerInput(here) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val waitNow = FortuneWheel.waiting(view) && !busy
                    if (waitNow) { wheelChestAt(here, down.position)?.let { pick(it) }; return@awaitEachGesture }
                    if (busy || finished || (down.position - here.c).getDistance() > here.r * 1.1f) return@awaitEachGesture
                    // Swipe the wheel round: it follows the finger, and a fling sets it spinning.
                    val start = wheel.angle; var prev = atan2(down.position.y - here.c.y, down.position.x - here.c.x); var turned = 0f
                    val trail = ArrayDeque<Pair<Long, Float>>(); trail.addLast(down.uptimeMillis to 0f)
                    while (true) {
                        val e = awaitPointerEvent(); val ch = e.changes.firstOrNull() ?: break
                        val a = atan2(ch.position.y - here.c.y, ch.position.x - here.c.x); var da = (a - prev) * 180f / PI.toFloat(); if (da > 180) da -= 360; if (da < -180) da += 360
                        prev = a; turned += da; wheel.angle = start + turned; trail.addLast(ch.uptimeMillis to turned); while (trail.size > 6) trail.removeFirst()
                        if (ch.positionChange() != Offset.Zero) ch.consume()
                        if (!ch.pressed) break
                    }
                    val (t0, a0) = trail.first(); val (t1, a1) = trail.last(); val v = if (t1 > t0) (a1 - a0) / ((t1 - t0) / 1000f) else 0f
                    if (abs(v) > 160f) spin(abs(v).coerceIn(500f, 1500f))
                    else if (abs(turned) < 4f && (down.position - here.c).getDistance() < here.r * .25f) spin()
                    else scope.launch { val back = Animatable(wheel.angle); back.animateTo(start, spring(dampingRatio = .6f, stiffness = 200f)) { wheel.angle = value } }
                }
            }) {
                val showWin = !busy && view.spins > first && !FortuneWheel.waiting(view)
                wheelStage(here, dark, clock, wheel.turning || party)
                rotate(wheel.angle, here.c) { chanceImage(face.sharp(0), Rect(here.c.x - here.r, here.c.y - here.r, here.c.x + here.r, here.c.y + here.r)) }
                if (showWin || FortuneWheel.waiting(view)) wheelGlow(here, wheel.angle, view.wedge, clock)
                wheelRimLamps(here, clock, wheel.turning || party)
                wheelHub(here, ink)
                wheelFlapper(here, wheel.flap)
                wheelPlaque(here, wheelMessage(now, view, busy, freeReady, first), ink)
                if (FortuneWheel.waiting(view) || (lids.any { it.value > 0f } && view.chests.isNotEmpty() && !busy && view.picked >= 0 && view.spins > first)) wheelChests(here, view, lids.map { it.value }, ink, clock)
            }
            SparkLayer(sparks, Modifier.fillMaxSize())
            Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
        }
    }

    LaunchedEffect(session) { if (FortuneWheel.reached(now) && !finished && now.spins == first) { finished = true; store.recordVaultWin(game, now.chips, "${grouped(goal)} chips!", FortuneWheel.stars(now)) } }
}

/** A clock for spacing the flapper's ticks. */
private val WheelMark = kotlin.time.TimeSource.Monotonic.markNow()
private fun wheelMillis() = WheelMark.elapsedNow().inWholeMilliseconds

private fun wheelShown(now: FortuneWheelState, view: FortuneWheelState, busy: Boolean, counted: Float) =
    if (busy) now.chips - now.win else view.chips - (view.win - counted.roundToInt()).coerceAtLeast(0)

private fun wheelMessage(now: FortuneWheelState, view: FortuneWheelState, busy: Boolean, freeReady: Boolean, first: Int): String {
    val kind = FortuneWheel.Wedges[view.wedge]
    return when {
        busy && FortuneWheel.waiting(view) -> "Opening the chest"
        busy -> if (now.free) "Free spin: round it goes" else "Round it goes"
        FortuneWheel.waiting(view) -> "Bonus! Pick one of the three chests"
        view.spins == first -> if (freeReady) "Your free spin is ready" else "Swipe the wheel or tap Spin"
        view.picked >= 0 -> "Chest ×${view.chests[view.picked]}: won ${grouped(view.win)}"
        view.free -> "Free spin ×${FortuneWheel.label(kind)}: won ${grouped(view.win)}"
        view.win > 0 -> "×${FortuneWheel.label(kind)}: won ${grouped(view.win)}"
        else -> "×0 this time. Spin again"
    }
}

private fun wheelWords(s: FortuneWheelState, busy: Boolean, free: Boolean) = buildString {
    append("Fortune wheel. ${s.chips} chips, bet ${s.bet}. ")
    if (free) append("A free spin is ready. ")
    if (busy) append("The wheel is turning.") else if (FortuneWheel.waiting(s)) append("Bonus: pick one of three chests.") else if (s.spins > 0) append("It landed on times ${FortuneWheel.label(FortuneWheel.Wedges[s.wedge])}. Won ${s.win}.")
}

// ==================== DRAWING ====================

/** The backdrop: rays of light turning slowly behind the wheel, and a soft spotlight. */
private fun DrawScope.wheelStage(p: WheelPlan, dark: Boolean, t: Float, lively: Boolean) {
    val c = p.c; val far = p.r * 2.6f
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf((if (dark) Color(0xFF4A3AA8) else Color(0xFFFFF1C8)).copy(alpha = .75f), Color.Transparent), c, far), far, c)
    rotate(t * (if (lively) 12f else 3f), c) {
        for (k in 0 until 16) {
            val a = k * 22.5f; val ray = Path().apply { moveTo(c.x, c.y); val p1 = polar(c, a - 5f, far); val p2 = polar(c, a + 5f, far); lineTo(p1.x, p1.y); lineTo(p2.x, p2.y); close() }
            drawPath(ray, com.topgames.ui.SafeBrush.radialGradient(listOf((if (dark) Color(0xFF8A7AFF) else Color.White).copy(alpha = .22f), Color.Transparent), c, far))
        }
    }
    // The stand under the wheel.
    val base = Path().apply { moveTo(c.x - p.r * .2f, c.y + p.r * .6f); lineTo(c.x + p.r * .2f, c.y + p.r * .6f); lineTo(c.x + p.r * .42f, c.y + p.r * 1.1f); lineTo(c.x - p.r * .42f, c.y + p.r * 1.1f); close() }
    drawPath(base, Brush.horizontalGradient(listOf(Color(0xFF7A4A10), Color(0xFFFFD873), Color(0xFFB07818), Color(0xFF5A3208)), c.x - p.r * .42f, c.x + p.r * .42f))
    drawOval(Color.Black.copy(alpha = .22f), Offset(c.x - p.r * .55f, c.y + p.r * 1.06f), Size(p.r * 1.1f, p.r * .1f))
    // A drop shadow beneath the wheel.
    drawCircle(Color.Black.copy(alpha = .28f), p.r * 1.04f, c + Offset(0f, p.r * .05f))
}

/** The wheel itself, painted once: a gold rim, the coloured wedges with their prizes, pegs on every edge. */
private fun DrawScope.wheelFace(@Suppress("UNUSED_PARAMETER") i: Int, ink: TextMeasurer) = wheelFaceAt(center, size.minDimension / 2f, ink)

private fun DrawScope.wheelFaceAt(c: Offset, R: Float, ink: TextMeasurer) {
    val rim = R * .09f; val face = R - rim
    drawCircle(Brush.sweepGradient(listOf(Color(0xFFFFE7A0), Color(0xFFB07818), Color(0xFFFFF4C8), Color(0xFF8A5A10), Color(0xFFFFE7A0)), c), R, c)
    drawCircle(Color(0xFF5A3208), face + R * .012f, c)
    FortuneWheel.Wedges.forEachIndexed { k, kind ->
        val a0 = -90f + k * WheelStep; val col = wheelColour(kind)
        val wedge = Path().apply { moveTo(c.x, c.y); arcTo(Rect(c.x - face, c.y - face, c.x + face, c.y + face), a0, WheelStep, false); close() }
        drawPath(wedge, com.topgames.ui.SafeBrush.radialGradient(listOf(lerp(col, Color.White, .28f), col, lerp(col, Color.Black, .3f)), c, face))
        // A lighter bevel along one edge gives each wedge a little shape.
        val edge = Path().apply { moveTo(c.x, c.y); arcTo(Rect(c.x - face, c.y - face, c.x + face, c.y + face), a0, WheelStep * .18f, false); close() }
        drawPath(edge, Color.White.copy(alpha = .12f))
        drawLine(Color(0xFFFFE7A0).copy(alpha = .9f), c, polar(c, a0, face), R * .008f)
        // The prize, written along the wedge so it reads from the rim towards the middle.
        // The prize runs along the wedge, from the middle out towards the rim.
        val mid = a0 + WheelStep / 2; val at = polar(c, mid, face * .68f)
        rotate(mid, at) {
            if (kind == FortuneWheel.BONUS) {
                wheelStar(Offset(at.x + face * .2f, at.y), face * .065f, Color(0xFFFFFBE0), Color(0xFFB0600A))
                wheelWord("BONUS", Offset(at.x - face * .04f, at.y), face * .085f, Color(0xFF5A2A00), ink)
            } else {
                val txt = if (kind == 0) "0" else "×" + FortuneWheel.label(kind)
                wheelWord(txt, Offset(at.x + face * .04f, at.y), face * .12f, if (kind == 0) Color(0xFFB8C0E8) else Color.White, ink, shadow = true)
            }
        }
    }
    // Pegs on the rim, at every wedge edge.
    for (k in 0 until 24) { val pc = polar(c, -90f + k * WheelStep, face - R * .025f); drawCircle(Color.Black.copy(alpha = .35f), R * .026f, pc + Offset(R * .006f, R * .008f)); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White, Color(0xFFD8DCE4), Color(0xFF6A707A)), pc - Offset(R * .008f, R * .008f), R * .03f), R * .024f, pc) }
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.Transparent, Color.Transparent, Color.Black.copy(alpha = .18f)), c, face), face, c)
    drawCircle(Color.White.copy(alpha = .4f), R - R * .01f, c, style = Stroke(R * .01f))
}

private fun DrawScope.wheelWord(text: String, c: Offset, cap: Float, color: Color, ink: TextMeasurer, shadow: Boolean = false) {
    val style = TextStyle(color, fontSize = (cap / density).sp / fontScale, fontWeight = FontWeight.Black)
    val m = ink.measure(text, style); val at = c - Offset(m.size.width / 2f, m.size.height / 2f)
    if (color.isPale()) { drawReadable(m, at); return } // light words on the wheel get the dark rim
    if (shadow) drawText(ink.measure(text, style.copy(color = Color.Black.copy(alpha = .45f))), topLeft = at + Offset(0f, cap * .07f))
    drawText(m, topLeft = at)
}

private fun DrawScope.wheelStar(c: Offset, r: Float, fill: Color, edge: Color) {
    val path = Path().apply { for (k in 0 until 10) { val a = -PI.toFloat() / 2 + k * PI.toFloat() / 5; val d = if (k % 2 == 0) r else r * .45f; val q = Offset(c.x + cos(a) * d, c.y + sin(a) * d); if (k == 0) moveTo(q.x, q.y) else lineTo(q.x, q.y) }; close() }
    drawPath(path, fill); drawPath(path, edge, style = Stroke(r * .14f, join = StrokeJoin.Round))
}

/** The winning wedge glows. */
private fun DrawScope.wheelGlow(p: WheelPlan, angle: Float, w: Int, t: Float) {
    val face = p.r * .91f; val pulse = .55f + .35f * sin(t * 7f)
    rotate(angle, p.c) {
        val a0 = -90f + w * WheelStep
        val wedge = Path().apply { moveTo(p.c.x, p.c.y); arcTo(Rect(p.c.x - face, p.c.y - face, p.c.x + face, p.c.y + face), a0, WheelStep, false); close() }
        drawPath(wedge, Color.White.copy(alpha = .28f * pulse))
        drawPath(wedge, WheelGold, style = Stroke(p.r * .02f, join = StrokeJoin.Round))
    }
}

/** Lamps round the rim that race while the wheel turns. */
private fun DrawScope.wheelRimLamps(p: WheelPlan, t: Float, chase: Boolean) {
    val n = 24; val step = floor(t * 10f).toInt(); val r = (p.r * .028f).coerceAtLeast(2.5f * p.dp)
    for (k in 0 until n) { val at = polar(p.c, -90f + (k + .5f) * WheelStep, p.r * .955f); chanceLamp(at, r, if (chase) (if ((k + step) % 3 == 0) 1f else .15f) else if (k % 2 == 0) .9f else .3f) }
}

private fun DrawScope.wheelHub(p: WheelPlan, ink: TextMeasurer) {
    val c = p.c; val r = p.r * .2f
    drawCircle(Color.Black.copy(alpha = .3f), r * 1.06f, c + Offset(0f, r * .08f))
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFF4C8), WheelGold, Color(0xFFB07818)), c - Offset(r * .3f, r * .35f), r * 1.3f), r, c)
    drawCircle(Color(0xFF7A4A10), r, c, style = Stroke(r * .06f))
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFE23B5E), Color(0xFF8A0E2C)), c - Offset(r * .2f, r * .2f), r * .8f), r * .72f, c)
    wheelWord("SPIN", c, r * .42f, Color.White, ink, shadow = true)
}

/** The flapper at the top: a red pointer on a pin, knocked aside by each peg. */
private fun DrawScope.wheelFlapper(p: WheelPlan, flap: Float) {
    val pin = Offset(p.c.x, p.c.y - p.r * 1.04f); val len = p.r * .2f; val w = p.r * .075f
    rotate(-flap * 26f, pin) {
        val body = Path().apply { moveTo(pin.x - w, pin.y); quadraticTo(pin.x - w * .9f, pin.y + len * .6f, pin.x, pin.y + len); quadraticTo(pin.x + w * .9f, pin.y + len * .6f, pin.x + w, pin.y); close() }
        drawPath(body, Color.Black.copy(alpha = .3f)); withTransform({ translate(0f, -p.dp * 2) }) {
            drawPath(body, Brush.horizontalGradient(listOf(Color(0xFFFF6A7A), Color(0xFFD0142E), Color(0xFF7A0618)), pin.x - w, pin.x + w))
            drawPath(body, Color.White.copy(alpha = .5f), style = Stroke(p.dp))
        }
    }
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White, Color(0xFFD8DCE4), Color(0xFF6A707A)), pin - Offset(w * .2f, w * .2f), w * .8f), w * .55f, pin)
}

private fun DrawScope.wheelPlaque(p: WheelPlan, text: String, ink: TextMeasurer) {
    val b = p.plaque
    drawRoundRect(Color.Black.copy(alpha = .18f), b.topLeft + Offset(0f, 3 * p.dp), b.size, CornerRadius(b.height / 2))
    drawRoundRect(Look.Cream, b.topLeft, b.size, CornerRadius(b.height / 2))
    drawRoundRect(WheelGold, b.topLeft, b.size, CornerRadius(b.height / 2), style = Stroke(2.5f * p.dp))
    val cap = 16 * p.dp
    val m = ink.measure(text, TextStyle(Look.Ink, fontSize = (cap / density).sp / fontScale, fontWeight = FontWeight.Black))
    val k = minOf(1f, (b.width - 28 * p.dp) / m.size.width.coerceAtLeast(1))
    withTransform({ scale(k, k, b.center) }) { drawText(m, topLeft = b.center - Offset(m.size.width / 2f, m.size.height / 2f)) }
}

/** The three chests, on a tray across the middle of the wheel. */
private fun wheelChestBoxes(p: WheelPlan): List<Rect> {
    val w = p.r * .5f; val h = w * .78f; val gap = p.r * .1f; val y = p.c.y - h * .1f
    return List(3) { val x = p.c.x + (it - 1) * (w + gap); Rect(x - w / 2, y - h / 2, x + w / 2, y + h / 2) }
}
private fun wheelChestAt(p: WheelPlan, at: Offset): Int? = wheelChestBoxes(p).indexOfFirst { it.inflate(p.r * .05f).contains(at) }.takeIf { it >= 0 }

private fun DrawScope.wheelChests(p: WheelPlan, s: FortuneWheelState, lids: List<Float>, ink: TextMeasurer, t: Float) {
    val boxes = wheelChestBoxes(p); val tray = Rect(boxes[0].left - p.r * .08f, boxes[0].top - p.r * .2f, boxes[2].right + p.r * .08f, boxes[0].bottom + p.r * .1f)
    drawRoundRect(Color.Black.copy(alpha = .3f), tray.topLeft + Offset(0f, 4 * p.dp), tray.size, CornerRadius(p.r * .08f))
    drawRoundRect(Color(0xF21A1240), tray.topLeft, tray.size, CornerRadius(p.r * .08f))
    drawRoundRect(WheelGold, tray.topLeft, tray.size, CornerRadius(p.r * .08f), style = Stroke(2 * p.dp))
    boxes.forEachIndexed { k, b ->
        val open = lids[k]; val mine = s.picked == k; val bob = if (FortuneWheel.waiting(s)) sin(t * 5f + k * 1.3f) * p.r * .012f else 0f
        val r = b.translate(0f, bob); val lidH = r.height * .36f
        if (open > .05f && s.chests.isNotEmpty()) {
            drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(WheelGold.copy(alpha = (if (mine) .8f else .35f) * open), Color.Transparent), Offset(r.center.x, r.top + lidH), r.width * .7f), r.width * .7f, Offset(r.center.x, r.top + lidH))
        }
        // The box.
        val body = Rect(r.left, r.top + lidH, r.right, r.bottom)
        drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFB0641C), Color(0xFF6A3608)), body.top, body.bottom), body.topLeft, body.size, CornerRadius(r.width * .06f))
        for (x in listOf(.18f, .82f)) drawRect(Brush.horizontalGradient(listOf(Color(0xFFFFE7A0), Color(0xFFB07818)), r.left + r.width * (x - .05f), r.left + r.width * (x + .05f)), Offset(r.left + r.width * (x - .05f), body.top), Size(r.width * .1f, body.height))
        if (open > .05f && s.chests.isNotEmpty()) {
            val value = "×${s.chests[k]}"
            wheelWord(value, Offset(r.center.x, body.top - lidH * .4f * open), r.width * .26f, if (mine) WheelGold else Color.White.copy(alpha = .75f), ink, shadow = true)
        }
        // The lid swings up and back as it opens.
        val lid = Rect(r.left - r.width * .03f, r.top, r.right + r.width * .03f, r.top + lidH)
        withTransform({ translate(0f, -lidH * 1.1f * open); scale(1f, 1f - .6f * open, Offset(lid.center.x, lid.bottom)) }) {
            drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFD8842C), Color(0xFF8A4A10)), lid.top, lid.bottom), lid.topLeft, lid.size, CornerRadius(r.width * .12f, r.width * .12f))
            drawRect(WheelGold, Offset(lid.left, lid.bottom - lidH * .16f), Size(lid.width, lidH * .16f))
        }
        if (open < .5f) { val lock = Offset(r.center.x, body.top + body.height * .2f); drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFFFF4C8), Color(0xFFB07818)), lock.y - r.width * .08f, lock.y + r.width * .1f), lock - Offset(r.width * .07f, r.width * .08f), Size(r.width * .14f, r.width * .18f), CornerRadius(r.width * .03f)) }
    }
}

// ==================== GUIDE AND COVER ====================

private fun wheelEase(t: Float, a: Float, b: Float): Float { val u = ((t - a) / (b - a)).coerceIn(0f, 1f); return u * u * (3 - 2 * u) }

/** A small wheel for the guide and the cover, drawn directly. */
private fun DrawScope.wheelMini(c: Offset, r: Float, angle: Float, ink: TextMeasurer, glow: Int = -1, flap: Float = 0f) {
    val p = WheelPlan(r / 150f, c, r, Rect.Zero)
    drawCircle(Color.Black.copy(alpha = .25f), r * 1.03f, c + Offset(0f, r * .05f))
    rotate(angle, c) { wheelFaceAt(c, r, ink) }
    if (glow >= 0) wheelGlow(p, angle, glow, 0f)
    wheelRimLamps(p, 0f, false); wheelHub(p, ink); wheelFlapper(p, flap)
}

internal val FortuneWheelGuide = listOf(
    GuidePage("Swipe the wheel", "Choose your bet, then swipe the wheel round or tap Spin. A harder swipe spins it longer.", 3.6f) { t, ink ->
        val u = size.minDimension; val c = Offset(size.width / 2, size.height * .54f); val r = u * .4f
        val turn = if (t < 1f) wheelEase(t, .3f, 1f) * 20f else 20f + (1 - (1 - wheelEase(t, 1f, 3.2f)).let { it * it }) * 700f
        wheelMini(c, r, turn, ink, flap = if (t > 1f && t < 3f) (sin(t * 40f) * .5f + .5f) * (1 - wheelEase(t, 1f, 3f)) else 0f)
        drawFinger(polar(c, -20f + wheelEase(t, .3f, 1f) * 60f, r * .7f), u * .15f, 1f - wheelEase(t, 1f, 1.3f), pressed = t in .25f..1.05f)
    },
    GuidePage("Win what it points at", "The wedge under the pointer pays your bet times its number. A zero takes the bet.", 3.2f) { t, ink ->
        val u = size.minDimension; val c = Offset(size.width / 2, size.height * .54f); val r = u * .4f
        wheelMini(c, r, wheelRest(6, .5f), ink, glow = if (t > .6f) 6 else -1)
    },
    GuidePage("Bonus chests", "Land on Bonus and pick one of three chests. One holds ten times your bet.", 3.6f) { t, ink ->
        val u = size.minDimension; val p = WheelPlan(u * .44f / 150f, Offset(size.width / 2, size.height * .5f), u * .44f, Rect.Zero)
        val open = wheelEase(t, 1.2f, 1.6f); val rest = wheelEase(t, 1.9f, 2.3f)
        val s = FortuneWheel.new(1, false, 1).copy(chests = listOf(2, 10, 1), picked = if (t > 1.2f) 1 else -1, base = 25)
        wheelChests(p, s, listOf(rest, open, rest), ink, t)
        drawFinger(Offset(size.width / 2, size.height * .56f), u * .15f, 1f - wheelEase(t, 1.3f, 1.6f), pressed = t in .8f..1.3f)
    },
    GuidePage("A free spin every day", "Once a day the wheel spins for free. Over time it pays back 96 of every 100 chips.", 3.4f) { t, ink ->
        val u = size.minDimension
        for (i in 0..5) { val k = wheelEase(t, .2f + i * .2f, .6f + i * .2f); drawChipPile(Offset(size.width * (.2f + (i % 3) * .3f), size.height * (.58f + (i / 3) * .22f) - (1f - k) * u * .2f), u * .07f, listOf(100, 25, 10, 50, 100, 25)[i], ink, 3 + i % 3) }
        chanceSign("96 in 100", Offset(size.width / 2, size.height * .24f), u * .13f, ink, Brush.verticalGradient(listOf(Color(0xFFFFFBE0), Color(0xFFFFB02E))), Color(0xFFFF7AA8))
    }
)

/** The cover: the wheel, its ×5 wedge lit under the pointer. */
internal fun DrawScope.fortuneWheelCover(ink: TextMeasurer) {
    val u = minOf(size.width, size.height); val c = Offset(center.x, center.y + u * .03f)
    drawWinGlow(c, u * .55f, .6f, WheelGold)
    wheelMini(c, u * .4f, wheelRest(10, .5f), ink, glow = 10)
}
