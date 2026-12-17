package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardDoubleArrowUp
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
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
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

@Composable
internal fun LuckySlotsGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { LuckyMachine(game, state, store, endless) }
}

private val LuckyGold = Color(0xFFFFD45E)
private val LuckyRed = Color(0xFFE0203A)
private val LuckyDrum = Color(0xFFFFF8EC)
private val LuckyBrown = Color(0xFF3A1206)

/** Radians of drum per place on the strip: three places fill the window, the top and bottom ones curving away. */
private const val LuckyArc = .40f

// ==================== WHERE EVERYTHING SITS ====================

/** The machine's parts for one cabinet width. [payCols] 0 means no pay table on the cabinet (the Pays button shows it). */
private class LuckyShape(
    val cab: Rect, val rim: Float, val marquee: Rect, val pay: Rect, val payCols: Int, val frame: Rect, val window: Rect, val reels: List<Rect>,
    val cell: Float, val leds: List<Rect>, val tray: Rect, val lamps: List<Offset>, val lampR: Float, val leverW: Float
)

private fun luckyShape(cabW: Float, mode: Int, left: Float, top: Float, dp: Float): LuckyShape {
    val rim = (cabW * .028f).coerceIn(7 * dp, 11 * dp); val pad = rim + (cabW * .018f).coerceIn(5 * dp, 9 * dp)
    val iw = cabW - 2 * pad; val gap = (iw * .024f).coerceIn(5 * dp, 10 * dp); val f = (iw * .02f).coerceIn(5 * dp, 9 * dp)
    val gutter = (iw * .045f).coerceIn(9 * dp, 18 * dp); val sep = (iw * .018f).coerceIn(3 * dp, 7 * dp); val trayH = (iw * .06f).coerceIn(15 * dp, 26 * dp)
    val l = left + pad; val r = left + cabW - pad; var y = top + pad
    val marquee: Rect; val pay: Rect; val frame: Rect; val leds: Rect; val cols: Int
    fun reelW(w: Float) = (w - 2 * gutter - 2 * f - 2 * sep) / 3
    when (mode) {
        0 -> { // Upright: sign, pay table, reels, meters.
            val mh = (iw * .19f).coerceIn(40 * dp, 86 * dp); val c = reelW(iw) * .8f
            val rowH = (iw * .072f).coerceIn(20 * dp, 42 * dp); val payH = rowH * 5 + 10 * dp; val ledH = (iw * .135f).coerceIn(40 * dp, 62 * dp)
            marquee = Rect(l, y, r, y + mh); y += mh + gap
            pay = Rect(l, y, r, y + payH); y += payH + gap; cols = 2
            frame = Rect(l + gutter, y, r - gutter, y + 3 * c + 2 * f); y = frame.bottom + gap
            leds = Rect(l, y, r, y + ledH); y += ledH + gap * .7f
        }
        1 -> { // Sideways: the pay table in a full-height column beside sign, reels and meters.
            val pw = iw * .32f; val bl = l + pw + gap; val bw = r - bl
            val mh = (bw * .15f).coerceIn(34 * dp, 70 * dp); val c = reelW(bw) * .8f; val ledH = (bw * .12f).coerceIn(36 * dp, 56 * dp)
            marquee = Rect(bl, y, r, y + mh)
            frame = Rect(bl + gutter, y + mh + gap, r - gutter, y + mh + gap + 3 * c + 2 * f); leds = Rect(bl, frame.bottom + gap, r, frame.bottom + gap + ledH)
            pay = Rect(l, y, l + pw, leds.bottom); cols = 1; y = leds.bottom + gap * .7f
        }
        else -> { // Very short screens: sign, reels and meters only.
            val mh = (iw * .15f).coerceIn(34 * dp, 64 * dp); val c = reelW(iw) * .8f; val ledH = (iw * .13f).coerceIn(36 * dp, 54 * dp)
            marquee = Rect(l, y, r, y + mh); y += mh + gap; pay = Rect.Zero; cols = 0
            frame = Rect(l + gutter, y, r - gutter, y + 3 * c + 2 * f); y = frame.bottom + gap
            leds = Rect(l, y, r, y + ledH); y += ledH + gap * .7f
        }
    }
    val tw = (leds.width * .74f); val tray = Rect(leds.center.x - tw / 2, y, leds.center.x + tw / 2, y + trayH); y += trayH
    val cab = Rect(left, top, left + cabW, y + pad)
    val window = frame.deflate(f); val rw = (window.width - 2 * sep) / 3
    val reels = List(3) { Rect(window.left + it * (rw + sep), window.top, window.left + it * (rw + sep) + rw, window.bottom) }
    val k = (leds.width - gap * 2) / 3; val ledBoxes = List(3) { Rect(leds.left + it * (k + gap), leds.top, leds.left + it * (k + gap) + k, leds.bottom) }
    // A column of small lamps down each side of the reels.
    val lampR = (gutter * .2f).coerceIn(2.2f * dp, 3.6f * dp); val n = ((frame.height - 6 * dp) / (lampR * 4.2f)).toInt().coerceAtLeast(3)
    val lamps = buildList { for (sx in listOf(frame.left - gutter / 2, frame.right + gutter / 2)) for (j in 0 until n) add(Offset(sx, frame.top + 3 * dp + (frame.height - 6 * dp) * (j + .5f) / n)) }
    return LuckyShape(cab, rim, marquee, pay, cols, frame, window, reels, window.height / 3, ledBoxes, tray, lamps, lampR, (cabW * .12f).coerceIn(30 * dp, 56 * dp))
}

/** The machine fitted to [size]: whichever arrangement gives the biggest reels with a readable pay table, cabinet and lever centred together. */
private class LuckyPlan(val size: Size, d: Density) {
    val dp = with(d) { 1.dp.toPx() }
    val s: LuckyShape
    init {
        val w = size.width; val h = size.height; val m = 4 * dp
        fun fit(mode: Int): LuckyShape {
            var lo = 60 * dp; var hi = w
            repeat(24) { val mid = (lo + hi) / 2; val sh = luckyShape(mid, mode, 0f, 0f, dp); if (mid + sh.leverW <= w - 2 * m && sh.cab.height <= h - 2 * m) lo = mid else hi = mid }
            val first = luckyShape(lo, mode, 0f, 0f, dp)
            return luckyShape(lo, mode, (w - lo - first.leverW) / 2 + first.leverW * .1f, (h - first.cab.height) / 2, dp)
        }
        val up = fit(0); val wide = fit(1); val short = fit(2)
        val wideOk = wide.pay.height / 10 >= 21 * dp
        var best = if (wideOk && wide.cell > up.cell * 1.05f) wide else up
        if (short.cell > best.cell * 1.3f) best = short
        s = best
    }
    val cab get() = s.cab
    val frame get() = s.frame
    val window get() = s.window
    val reels get() = s.reels
    val cell get() = s.cell
    val pivot get() = Offset(s.cab.right + s.leverW * .42f, s.window.center.y + s.cell * .45f)
    val leverLen get() = minOf(s.cell * 1.75f, pivot.y - s.cab.top - 14 * dp)
    val knob get() = (s.leverW * .3f).coerceIn(8 * dp, 17 * dp)
    /** The knob at pull [a] (0 up .. 1 down): the arm swings towards you, so it shortens and the ball grows. */
    fun knobAt(a: Float): Pair<Offset, Float> { val th = a * 2.0f; return Offset(pivot.x, pivot.y - leverLen * cos(th)) to knob * (1f + .28f * sin(th)) }
    /** Half the height of the middle row as drawn on the curved drum. */
    val midHalf get() = s.window.height / 2 / sin(1.5f * LuckyArc) * sin(LuckyArc / 2)
}

// ==================== COINS ====================

/** Gold coins thrown up from the tray on a win: they spin, fall and fade. */
@Stable
private class LuckyCoins {
    class Coin(var x: Float, var y: Float, var vx: Float, var vy: Float, var a: Float, val spin: Float, val r: Float, val life: Float, val wait: Float, var age: Float = 0f)
    val list = ArrayList<Coin>(); var frame by mutableLongStateOf(0L); var on by mutableStateOf(false)
    private val rng = Random(11)
    /** [n] coins from [from], rising about [rise] pixels, each [r] across. */
    fun fountain(from: Rect, n: Int, r: Float, rise: Float, gravity: Float, spread: Float = 1f) {
        repeat(n) {
            val v = sqrt(2 * gravity * rise * (.55f + rng.nextFloat() * .6f))
            list += Coin(from.left + rng.nextFloat() * from.width, from.center.y, (rng.nextFloat() - .5f) * r * 22 * spread, -v, rng.nextFloat() * 6f, (3f + rng.nextFloat() * 6f) * (if (rng.nextBoolean()) 1 else -1), r * (.8f + rng.nextFloat() * .4f), 1.3f + rng.nextFloat() * .5f, it * .03f)
        }
        on = true
    }
    fun step(dt: Float, g: Float) {
        for (c in list) { c.age += dt; if (c.age < c.wait) continue; c.vy += g * dt; c.x += c.vx * dt; c.y += c.vy * dt; c.a += c.spin * dt }
        list.removeAll { it.age > it.wait + it.life }; if (list.isEmpty()) on = false
    }
    fun draw(d: DrawScope) { for (c in list) if (c.age >= c.wait) { val left = c.wait + c.life - c.age; d.luckyCoin(Offset(c.x, c.y), c.r, cos(c.a), (left / .3f).coerceIn(0f, 1f)) } }
}

/** One gold coin of radius [r], turned so its face is [turn] (-1..1) wide. */
private fun DrawScope.luckyCoin(c: Offset, r: Float, turn: Float, alpha: Float = 1f) {
    val w = r * abs(turn).coerceAtLeast(.14f); val edge = r * .16f * (1f - abs(turn))
    if (edge > .5f) drawOval(Color(0xFF8A5A08), Offset(c.x - w + edge * (if (turn > 0) 1 else -1), c.y - r), Size(w * 2, r * 2), alpha = alpha)
    drawOval(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFF4B0), Color(0xFFFFCB3A), Color(0xFFC07C10)), c - Offset(w * .35f, r * .4f), r * 1.5f), Offset(c.x - w, c.y - r), Size(w * 2, r * 2), alpha = alpha)
    drawOval(Color(0xFF9A6008).copy(alpha = .8f), Offset(c.x - w * .72f, c.y - r * .72f), Size(w * 1.44f, r * 1.44f), style = Stroke(r * .1f), alpha = alpha)
    if (abs(turn) > .45f) withTransform({ scale(abs(turn), 1f, c) }) { drawPath(luckyStarPath(c, r * .42f, .45f), Color(0xFFB0700A).copy(alpha = .75f), alpha = alpha) }
    drawOval(Color.White.copy(alpha = .55f), Offset(c.x - w * .55f, c.y - r * .62f), Size(w * .5f, r * .3f), alpha = alpha)
}

// ==================== THE GAME ====================

@Composable
private fun LuckyMachine(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<LuckySlotsState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.chips >= 0 && it.stops.size == 3 }
    var now by remember(session) { mutableStateOf(saved?.let { LuckySlots.current(it) } ?: LuckySlots.new(level, endless, Random.nextLong())) }
    var view by remember(session) { mutableStateOf(now) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer(220); val sparks = remember(session) { Sparks() }
    val coins = remember(session) { LuckyCoins() }
    val reels = remember(session) { ChanceReels(LuckySlots.Strips.map { it.size }).also { it.place(now.stops) } }
    val lever = remember(session) { Animatable(0f) }; val counted = remember(session) { Animatable(if (now.spins > 0) now.win.toFloat() else 0f) }
    val banner = remember(session) { Animatable(0f) }; val shake = remember(session) { Animatable(0f) }; val pop = remember(session) { Animatable(0f) }; val paysK = remember(session) { Animatable(0f) }
    var busy by remember(session) { mutableStateOf(false) }; var quick by remember(session) { mutableStateOf(false) }; var title by remember(session) { mutableStateOf("") }
    var party by remember(session) { mutableStateOf(false) }; var glint by remember(session) { mutableStateOf(false) }; var teasing by remember(session) { mutableStateOf(false) }
    var pays by remember(session) { mutableStateOf(false) }
    val intro = remember(session) { Animatable(1f) }
    // The goal line greets each level, then steps aside on its own so the bottom row stays clear.
    LaunchedEffect(session) { val from = withFrameNanos { it }; while (withFrameNanos { it } - from < 4_200_000_000L) Unit; if (intro.value > 0f) intro.animateTo(0f, tween(450)) }
    val landed = remember(session) { FloatArray(3) { -9f } }; val first = remember(session) { now.spins }
    var plan by remember(session) { mutableStateOf<LuckyPlan?>(null) }; val goal = LuckySlots.goal(level)
    val clock by rememberChanceClock(busy || party || glint || banner.value > 0f)
    // The lamps breathe slowly while the machine waits, and race while it plays.
    var lampT by remember(session) { mutableFloatStateOf(0f) }
    LaunchedEffect(session) { var last = 0L; while (true) { if (busy || party) withFrameNanos { n -> if (last != 0L) lampT += ((n - last) / 1e9f).coerceIn(0f, .05f); last = n } else { delay(80); lampT += .08f; last = 0L } } }

    fun showPays(on: Boolean) { pays = on; store.playClip("card_flip_snap.wav", 0, .3f); scope.launch { paysK.animateTo(if (on) 1f else 0f, spring(dampingRatio = .78f, stiffness = 420f)) } }

    fun spin(pulled: Boolean) {
        if (busy || finished) return
        if (pays) showPays(false)
        val lent = now.loans; val next = LuckySlots.spin(now); if (next.loans > lent) store.showToast("The house lends you ${ChanceBank.LOAN} more chips.")
        now = next; busy = true; party = false; glint = false; teasing = false
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        if (intro.value > 0f) scope.launch { intro.animateTo(0f, tween(220)) }
        scope.launch {
            counted.snapTo(0f); banner.snapTo(0f)
            store.playClip("chance_lever.wav", 0, if (pulled) .55f else .4f)
            // A tap on Spin pulls the lever for you: down with a little weight, then it springs back as the reels go.
            if (!pulled) lever.animateTo(1f, tween(170, easing = FastOutLinearInEasing))
            launch { lever.animateTo(0f, spring(dampingRatio = .3f, stiffness = 240f)) }
            store.playClip("chance_reels.wav", 0, .42f)
            val tease = LuckySlots.tease(next.stops)
            reels.spin(next.stops, { i -> (if (quick) .34f + i * .16f else .8f + i * .42f) + if (tease && i == 2) (if (quick) .7f else 1.3f) else 0f }) { i ->
                store.playClip("chance_reel_stop.wav", i, .6f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); landed[i] = clock; glint = true
                if (tease && i == 1) { teasing = true; store.playClip("chance_reels.wav", 2, .3f); store.playClip("wheel_tick.wav", 4, .35f) }
                if (i == 2) teasing = false
            }
            view = next; busy = false
            launch { tablePause(520); glint = false }
        }
    }

    // A win: the line lights, coins fly, the meter counts, the lamps race; the level ends once the chips reach the goal.
    LaunchedEffect(session, view.spins) {
        val s = view; if (finished) return@LaunchedEffect
        if (endless && s.spins > first) store.updateVaultBestScore(game, s.best)
        if (s.spins > first && s.win > 0) {
            val k = s.win / s.staked.coerceAtLeast(1); val big = k >= 25; val p = plan
            party = true
            store.playClip("coins_in.wav", 0, if (big) .62f else .4f); store.playClip("chance_cash.wav", 0, .3f)
            if (p != null) {
                for (i in 0..2) if (luckyLit(s, i)) sparks.burst(p.reels[i].center, if (i % 2 == 0) LuckyGold else Color(0xFFFF7A9A), p.cell * .5f, if (big) 16 else 8, 1f)
                coins.fountain(p.s.tray, (6 + k).coerceAtMost(if (big) 60 else 22), p.cell * .15f, p.window.height * (if (big) 1.15f else .7f), 1700 * p.dp, if (big) 1.3f else .8f)
                sparks.say("+${grouped(s.win)}", Offset(p.window.center.x, p.window.top + p.cell * .4f), LuckyGold, big)
            }
            haptic.performHapticFeedback(if (big) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove)
            launch { pop.snapTo(1f); pop.animateTo(0f, tween(420)) }
            if (big) {
                title = if (k >= 100) "Jackpot!" else "Big win!"; store.playClip("glass_clink_chime.wav", 0, .5f)
                launch { shake.snapTo(1f); shake.animateTo(0f, tween(520)) }
                launch { banner.animateTo(1f, spring(dampingRatio = .48f, stiffness = 260f)) }
                if (p != null) launch { repeat(3) { tablePause(380); coins.fountain(p.s.tray, 14, p.cell * .15f, p.window.height * 1.05f, 1700 * p.dp, 1.4f) } }
            }
            val steps = k.coerceIn(2, 16)
            launch { repeat(steps) { tablePause(70); store.playClip("marimba_win_note.wav", (it * 12 / steps).coerceAtMost(12), .3f) } }
            counted.animateTo(s.win.toFloat(), tween(steps * 70 + if (big) 500 else 0, easing = LinearEasing))
            tablePause(if (big) 1300 else 650)
            if (big) banner.animateTo(0f, tween(260))
            party = false
        }
        if (LuckySlots.reached(s)) { tablePause(500); finished = true; store.recordVaultWin(game, s.chips, "${grouped(goal)} chips!", LuckySlots.stars(s)) }
    }

    CardRoom(
        top = { m, wide -> SlimGoal(m, if (endless) "Endless · best ${grouped(view.best)}" else "Level $level · reach ${grouped(goal)}", if (endless) null else (luckyShown(now, view, busy, counted.value).toFloat() / goal).coerceIn(0f, 1f), listOf("chips" to grouped(luckyShown(now, view, busy, counted.value)), "best win" to grouped(view.biggest)), wide) },
        tools = { m, wide ->
            Column(m, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ChanceBetBar(now.bet, !busy && now.bet > ChanceBank.Bets[0], !busy && ChanceBank.raise(now.bet, now.chips) != now.bet, { store.playChipClink(); now = LuckySlots.lower(now); view = view.copy(bet = now.bet) }, { store.playChipClink(); now = LuckySlots.raise(now); view = view.copy(bet = now.bet) },
                    if (busy) "Stop" else "Spin", false, { if (busy) reels.slam() else spin(false) }, wide)
                val most: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.KeyboardDoubleArrowUp, "Max bet", ready = !busy) { store.playChipClink(); now = LuckySlots.most(now); view = view.copy(bet = now.bet) } }
                val fast: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.FastForward, "Quick", active = quick) { quick = !quick; store.playTap() } }
                val table: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.Info, "Pays", active = pays) { showPays(!pays) } }
                val mode: @Composable (Modifier) -> Unit = { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !busy) }
                // Beside the table there is room for three tiles in a row; the pay table is on the cabinet there, so Pays steps aside.
                if (wide && (plan?.s?.payCols ?: 1) > 0) ToolGrid(Modifier.fillMaxWidth(), false, most, fast, mode) else ToolGrid(Modifier.fillMaxWidth(), false, most, fast, table, mode)
            }
        }
    ) { _ ->
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val area = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat()); val density = LocalDensity.current; val here = remember(area, density) { LuckyPlan(area, density) }
            SideEffect { plan = here }
            val sw = minOf(here.reels[0].width * .86f, here.cell * 1.0f).roundToInt().coerceAtLeast(8); val sh = (here.cell * .88f).roundToInt().coerceAtLeast(8)
            val sprites = remember(sw, sh, density) { ChanceSprites(sw, sh, density, LuckySlots.SYMBOLS) { luckySymbol(it, ink) } }
            LaunchedEffect(sprites) { var more = true; while (more) withFrameNanos { more = sprites.warm() } }
            val dark = Look.dark
            Box(Modifier.fillMaxSize().graphicsLayer { translationX = shake.value * sin(shake.value * 46f) * 6 * here.dp; translationY = shake.value * cos(shake.value * 38f) * 3 * here.dp }) {
                // The cabinet itself does not change while playing: painted once.
                Spacer(Modifier.fillMaxSize().drawWithCache { onDrawBehind { luckyCabinet(here, dark) } })
                Canvas(Modifier.fillMaxSize().graphicsLayer()) { luckyLamps(here, lampT, if (busy) 1 else if (party) 2 else 0, teasing) }
                Canvas(Modifier.fillMaxSize().graphicsLayer().semantics { contentDescription = luckyWords(view, busy) }.pointerInput(here) {
                    awaitEachGesture {
                        val down = awaitFirstDown(); val (k, kr) = here.knobAt(lever.value)
                        if (pays) { showPays(false); return@awaitEachGesture }
                        if ((down.position - k).getDistance() < kr * 2.6f && !busy && !finished) {
                            var a = 0f; var fired = false
                            while (true) {
                                val e = awaitPointerEvent(); val c = e.changes.firstOrNull() ?: break
                                if (!c.pressed) break
                                a = ((c.position.y - down.position.y) / (here.leverLen * 1.3f)).coerceIn(0f, 1f); scope.launch { lever.snapTo(a) }
                                if (c.positionChange() != Offset.Zero) c.consume()
                                if (a > .62f && !fired) { fired = true; spin(true) }
                            }
                            if (!fired) { if (a < .05f) spin(false) else scope.launch { lever.animateTo(0f, spring(dampingRatio = .35f, stiffness = 300f)) } }
                        } else if (busy && here.frame.inflate(12 * here.dp).contains(down.position)) reels.slam()
                    }
                }) {
                    reels.frame
                    val t = clock; val still = !busy; val showWin = still && view.win > 0 && view.spins > first
                    luckySign(here, if (party) t else -1f, ink)
                    if (here.s.payCols > 0) luckyPayTable(here, sprites, if (showWin) view.row else -1, party, t, ink)
                    for (i in 0..2) luckyDrum(here, reels, i, sprites, showWin && luckyLit(view, i), if (showWin && party) .3f else if (showWin) .12f else 0f, t, ((t - landed[i]) / .45f).coerceIn(0f, 1f), teasing && i == 2)
                    luckyGlass(here, showWin, party, t, teasing)
                    for (i in 0..2) if (showWin && luckyLit(view, i)) luckyWinFrame(here, i, party, t)
                    val shownChips = luckyShown(now, view, busy, counted.value)
                    val pp = pop.value
                    luckyLed(here.s.leds[0], "Chips", grouped(shownChips), ink, Color(0xFFFFB238), here.dp, 0f)
                    luckyLed(here.s.leds[1], "Bet", grouped(now.bet), ink, Color(0xFFFF8A5B), here.dp, 0f)
                    luckyLed(here.s.leds[2], "Win", grouped(counted.value.roundToInt()), ink, Color(0xFF7CF29A), here.dp, pp)
                    luckyLever(here, lever.value)
                }
                Canvas(Modifier.fillMaxSize().graphicsLayer()) { coins.frame; coins.draw(this) }
                // Over everything: the level's goal before the first spin, the big-win ribbon, the pay card.
                Canvas(Modifier.fillMaxSize().graphicsLayer()) {
                    if (intro.value > .01f) luckyIntro(here, intro.value, if (endless) "Spin as long as you like" else "Reach ${grouped(goal)} chips to clear the level", ink)
                    luckyBanner(here, banner.value, clock, title, counted.value.roundToInt(), ink)
                    if (paysK.value > .01f) luckyPaySheet(here, paysK.value, sprites, now.bet, ink)
                }
                SparkLayer(sparks, Modifier.fillMaxSize())
            }
            LaunchedEffect(coins.on) { if (!coins.on) return@LaunchedEffect; var last = withFrameNanos { it }; while (coins.on) withFrameNanos { n -> coins.step(((n - last) / 1e9f).coerceIn(0f, .04f), 1700 * here.dp); last = n; coins.frame = n } }
        }
    }

    // A level won while away is counted as soon as the game opens again.
    LaunchedEffect(session) { if (LuckySlots.reached(now) && !finished && now.spins == first) { finished = true; store.recordVaultWin(game, now.chips, "${grouped(goal)} chips!", LuckySlots.stars(now)) } }
}

/** The chips on show: the stake is gone while the reels run, and a win is added as the meter counts it. */
private fun luckyShown(now: LuckySlotsState, view: LuckySlotsState, busy: Boolean, counted: Float) = if (busy) now.chips - now.win else view.chips - (view.win - counted.roundToInt()).coerceAtLeast(0)

/** Is reel [i]'s symbol part of the win? Cherry wins light only the cherries. */
private fun luckyLit(s: LuckySlotsState, i: Int): Boolean {
    if (s.row < 0) return false
    val sym = LuckySlots.line(s.stops)[i]; return if (s.row >= 8) sym == LuckySlots.CHERRY else true
}

private fun luckyWords(s: LuckySlotsState, busy: Boolean) = buildString {
    append("Lucky 777 slot machine. ${s.chips} chips, bet ${s.bet}. ")
    if (busy) append("The reels are spinning.") else if (s.spins > 0) { append("The line shows ${LuckySlots.line(s.stops).joinToString { LuckySlots.Names[it] }}. "); append(if (s.win > 0) "You win ${s.win}." else "No win.") }
}

// ==================== THE CABINET ====================

/** Everything that never changes: shadow, lacquered body, chrome, the dark glass of sign and pay table, the window's recess, tray and lever housing. */
private fun DrawScope.luckyCabinet(p: LuckyPlan, dark: Boolean) {
    val s = p.s; val c = s.cab; val round = (c.width * .07f).coerceIn(16 * p.dp, 30 * p.dp); val dp = p.dp
    // A soft shadow on the floor and behind.
    for (i in 1..8) { val g = i * 2.2f * dp; drawRoundRect(Color.Black.copy(alpha = .05f), Offset(c.left - g * .4f, c.top + g * .9f), Size(c.width + g * .8f, c.height), CornerRadius(round + g)) }
    // The lever housing sits behind the body's edge.
    val piv = p.pivot; val hb = Rect(c.right - 10 * dp, piv.y - 19 * dp, piv.x + 11 * dp, piv.y + 19 * dp)
    drawRoundRect(Color.Black.copy(alpha = .25f), hb.topLeft + Offset(2 * dp, 3 * dp), hb.size, CornerRadius(9 * dp))
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFF4F6F9), Color(0xFFA7AFB9), Color(0xFF5A626C), Color(0xFF8C949E)), hb.top, hb.bottom), hb.topLeft, hb.size, CornerRadius(9 * dp))
    drawRoundRect(Color.White.copy(alpha = .6f), hb.topLeft, hb.size, CornerRadius(9 * dp), style = Stroke(dp))
    // The lacquered body: deep cherry red, lighter on the left, with side panels that turn away.
    val paint = if (dark) listOf(Color(0xFFC42540), Color(0xFF7E0C22), Color(0xFF420411)) else listOf(Color(0xFFF2425A), Color(0xFFC8162F), Color(0xFF7C0819))
    val body = Path().apply { addRoundRect(RoundRect(c, CornerRadius(round))) }
    drawPath(body, Brush.linearGradient(paint, c.topLeft, Offset(c.right, c.bottom)))
    clipPath(body) {
        val sideW = c.width * .06f
        drawRect(Brush.horizontalGradient(listOf(Color.White.copy(alpha = .22f), Color.Transparent), c.left, c.left + sideW), Offset(c.left, c.top), Size(sideW, c.height))
        drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .28f)), c.right - sideW, c.right), Offset(c.right - sideW, c.top), Size(sideW, c.height))
        // A long gloss stripe across the lacquer, and fine flakes in the paint.
        val g = Path().apply { moveTo(c.left, c.top + c.height * .18f); lineTo(c.left + c.width * .55f, c.top); lineTo(c.left + c.width * .75f, c.top); lineTo(c.left, c.top + c.height * .34f); close() }
        drawPath(g, Color.White.copy(alpha = if (dark) .05f else .08f))
        val rng = Random(7); repeat(160) { drawCircle(Color.White.copy(alpha = .05f + rng.nextFloat() * .08f), (.5f + rng.nextFloat()) * dp * .6f, Offset(c.left + rng.nextFloat() * c.width, c.top + rng.nextFloat() * c.height)) }
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .22f)), c.bottom - c.height * .2f, c.bottom), Offset(c.left, c.bottom - c.height * .2f), Size(c.width, c.height * .2f))
    }
    chanceChrome(c, round, s.rim)
    // The sign's dark glass and a gold bezel.
    val m = s.marquee; val mr = (m.height * .28f).coerceAtMost(18 * dp)
    drawRoundRect(Color.Black.copy(alpha = .35f), m.topLeft + Offset(0f, 2 * dp), m.size, CornerRadius(mr))
    chanceGlass(m, mr, if (dark) Color(0xFF12082E) else Color(0xFF1E0C48), Color(0xFF4A2A8E), dp)
    drawRoundRect(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFF4FA0).copy(alpha = .38f), Color.Transparent), m.center, m.width * .5f), m.topLeft, m.size, CornerRadius(mr))
    drawRoundRect(Brush.linearGradient(listOf(Color(0xFFFFF0B8), Color(0xFFB8862A), Color(0xFFFFE08A), Color(0xFF8A5A10)), m.topLeft, Offset(m.right, m.bottom)), m.topLeft, m.size, CornerRadius(mr), style = Stroke(2.2f * dp))
    // The pay table's glass.
    if (s.payCols > 0) { val r = s.pay; drawRoundRect(Color.Black.copy(alpha = .35f), r.topLeft + Offset(0f, 2 * dp), r.size, CornerRadius(12 * dp)); chanceGlass(r, 12 * dp, Color(0xFF0B1434), Color(0xFF243A86), dp)
        drawRoundRect(Brush.linearGradient(listOf(Color(0xFFFFF0B8), Color(0xFFB8862A), Color(0xFFFFE08A), Color(0xFF8A5A10)), r.topLeft, Offset(r.right, r.bottom)), r.topLeft, r.size, CornerRadius(12 * dp), style = Stroke(1.6f * dp))
        luckyScrews(r.deflate(5 * dp), dp)
    }
    // The window: a deep recess the drums turn in, its chrome frame, and the lamp columns beside it.
    val f = s.frame; val wr = 12 * dp
    drawRoundRect(Color.Black.copy(alpha = .4f), f.topLeft + Offset(0f, 3 * dp), f.size, CornerRadius(wr))
    chanceChrome(f, wr, f.width * 0 + (f.height - s.window.height) / 2, Color(0xFFF2D9A0))
    drawRect(Color(0xFF0E0508), s.window.topLeft, s.window.size)
    for (k in 0..1) { val x = (s.reels[k].right + s.reels[k + 1].left) / 2; drawLine(Brush.verticalGradient(listOf(Color(0xFF6A5030), Color(0xFFE9C87A), Color(0xFF6A5030)), s.window.top, s.window.bottom), Offset(x, s.window.top), Offset(x, s.window.bottom), 1.2f * dp) }
    for (side in listOf(s.lamps.first().x, s.lamps.last().x)) {
        val strip = Rect(side - s.lampR * 1.9f, f.top, side + s.lampR * 1.9f, f.bottom)
        drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFF2A0610), Color(0xFF4A0A1A), Color(0xFF2A0610)), strip.left, strip.right), strip.topLeft, strip.size, CornerRadius(strip.width / 2))
        drawRoundRect(Color.White.copy(alpha = .18f), strip.topLeft, strip.size, CornerRadius(strip.width / 2), style = Stroke(dp))
    }
    // The coin tray: a chrome lip over a dark well, a few coins already in it.
    val t = s.tray
    drawRoundRect(Color.Black.copy(alpha = .3f), t.topLeft + Offset(0f, 2 * dp), t.size, CornerRadius(t.height / 2))
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF07030A), Color(0xFF2A1420)), t.top, t.bottom), t.topLeft, t.size, CornerRadius(t.height / 2))
    // Coins lying in the well, seen from the front: flat golden ellipses, a few leaning.
    val rng = Random(3); clipRect(t.left + t.height * .4f, t.top, t.right - t.height * .4f, t.bottom) {
        repeat(16) { val x = t.left + t.width * (.08f + .84f * rng.nextFloat()); val r = t.height * (.26f + .08f * rng.nextFloat()); val y = t.bottom - t.height * (.3f + .18f * rng.nextFloat())
            drawOval(Color(0xFF7A4A06), Offset(x - r, y - r * .38f + r * .12f), Size(r * 2, r * .76f))
            drawOval(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFF4B0), Color(0xFFFFC93A), Color(0xFFB07010)), Offset(x - r * .3f, y - r * .2f), r * 1.4f), Offset(x - r, y - r * .38f), Size(r * 2, r * .76f))
            drawOval(Color(0xFF9A6008).copy(alpha = .7f), Offset(x - r * .7f, y - r * .26f), Size(r * 1.4f, r * .52f), style = Stroke(r * .08f)) }
    }
    chanceChrome(t, t.height / 2, (t.height * .22f).coerceAtLeast(2 * dp))
    drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.White.copy(alpha = .12f)), t.top, t.center.y), Offset(t.left + t.height / 2, t.top + t.height * .22f), Size(t.width - t.height, t.height * .2f))
    luckyScrews(Rect(c.left + s.rim + 6 * dp, c.top + s.rim + 6 * dp, c.right - s.rim - 6 * dp, c.bottom - s.rim - 6 * dp), dp)
}

/** Four small chrome screws at the corners of [r]. */
private fun DrawScope.luckyScrews(r: Rect, dp: Float) {
    for (c in listOf(r.topLeft, Offset(r.right, r.top), Offset(r.left, r.bottom), Offset(r.right, r.bottom))) {
        drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White, Color(0xFF9098A2), Color(0xFF4A5058)), c - Offset(dp, dp), 3 * dp), 2.3f * dp, c)
        drawLine(Color(0xFF3A3F46), c - Offset(1.4f * dp, -1.4f * dp), c + Offset(1.4f * dp, -1.4f * dp), .8f * dp)
    }
}

/** The lamps round the sign and down the sides. [mode] 0 waiting (a slow breath), 1 spinning (a race), 2 a win (flashing, changing colour). */
private fun DrawScope.luckyLamps(p: LuckyPlan, t: Float, mode: Int, tease: Boolean) {
    val m = p.s.marquee; val lamp = (m.height * .065f).coerceIn(2.4f * p.dp, 4.6f * p.dp)
    val box = m.deflate(lamp * 1.8f); val n = ((box.width + box.height) * 2 / (lamp * 5.4f)).toInt()
    val places = chanceLampPlaces(box, (m.height * .28f - lamp * 1.8f).coerceAtLeast(lamp), n)
    val pink = Color(0xFFFF7AB8); val gold = Color(0xFFFFD86A)
    fun lit(i: Int, count: Int): Pair<Float, Color> = when (mode) {
        1 -> (if ((i + floor(t * 14f).toInt()) % 3 == 0) 1f else .14f) to gold
        2 -> (if ((i + floor(t * 7f).toInt()) % 2 == 0) 1f else .2f) to (if ((floor(t * 3.5f).toInt() + i / 4) % 2 == 0) gold else pink)
        else -> (.32f + .6f * (.5f + .5f * sin(t * 2.2f - i * 2f * PI.toFloat() / count * 2f))) to gold
    }
    places.forEachIndexed { i, c -> val (a, col) = lit(i, places.size); chanceLamp(c, lamp, a, col) }
    // Side columns run upwards while spinning; on a tease they all flash.
    val side = p.s.lamps; val half = side.size / 2
    side.forEachIndexed { i, c ->
        val j = i % half; val (a, col) = when {
            tease -> (if (floor(t * 10f).toInt() % 2 == 0) 1f else .25f) to pink
            mode == 1 -> (if ((half - j + floor(t * 16f).toInt()) % 4 == 0) 1f else .12f) to Color(0xFF7FE8FF)
            mode == 2 -> (if ((j + floor(t * 8f).toInt()) % 2 == 0) 1f else .2f) to (if (j % 2 == 0) gold else pink)
            else -> (.25f + .5f * (.5f + .5f * sin(t * 1.6f + j * .7f))) to Color(0xFF7FE8FF)
        }
        chanceLamp(c, p.s.lampR, a, col)
    }
}

/** The name on the sign. While [t] runs (a win) a band of light sweeps across it. */
private fun DrawScope.luckySign(p: LuckyPlan, t: Float, ink: TextMeasurer) {
    val m = p.s.marquee; val cap = minOf(m.height * .5f, m.width * .12f)
    val fill = Brush.verticalGradient(listOf(Color(0xFFFFF6C8), Color(0xFFFFD45E), Color(0xFFE58A0F)), m.center.y - cap * .5f, m.center.y + cap * .5f)
    chanceSign("Lucky 777", m.center + Offset(0f, cap * .05f), cap, ink, fill, Color(0xFFFF9A3D).copy(alpha = .8f))
    if (t >= 0f) {
        val x = m.left + ((t * .9f) % 1f) * (m.width * 1.6f) - m.width * .3f
        clipRect(m.left, m.top, m.right, m.bottom) {
            val band = Path().apply { moveTo(x, m.top); lineTo(x + cap * .5f, m.top); lineTo(x + cap * .1f, m.bottom); lineTo(x - cap * .4f, m.bottom); close() }
            drawPath(band, Color.White.copy(alpha = .22f))
        }
    }
}

/** The pay table: ten rows in an even grid (two columns of five, or one of ten). The row just won glows. */
private fun DrawScope.luckyPayTable(p: LuckyPlan, sprites: ChanceSprites, lit: Int, flashing: Boolean, t: Float, ink: TextMeasurer) {
    val r = p.s.pay; val cols = p.s.payCols; val rows = LuckySlots.Table; val per = rows.size / cols
    val inner = r.deflate(5 * p.dp).let { Rect(it.left + 4 * p.dp, it.top, it.right - 4 * p.dp, it.bottom) }; val colW = inner.width / cols; val rowH = inner.height / per
    if (cols == 2) drawLine(Brush.verticalGradient(listOf(Color.Transparent, LuckyGold.copy(alpha = .45f), Color.Transparent), inner.top, inner.bottom), Offset(inner.center.x, inner.top + 4 * p.dp), Offset(inner.center.x, inner.bottom - 4 * p.dp), p.dp)
    rows.forEachIndexed { k, row ->
        val col = k / per; val line = k % per
        val box = Rect(inner.left + col * colW + (if (col == 1) 6 * p.dp else 0f), inner.top + line * rowH, inner.left + (col + 1) * colW - (if (col == 0 && cols == 2) 6 * p.dp else 0f), inner.top + (line + 1) * rowH)
        val on = k == lit
        if (on) {
            val a = if (flashing) (if ((t * 6).toInt() % 2 == 0) 1f else .6f) else .85f
            drawRoundRect(com.topgames.ui.SafeBrush.radialGradient(listOf(LuckyGold.copy(alpha = .5f * a), Color.Transparent), box.center, box.width * .6f), box.topLeft - Offset(4 * p.dp, 4 * p.dp), Size(box.width + 8 * p.dp, box.height + 8 * p.dp), CornerRadius(8 * p.dp))
            drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFFFF0A8), LuckyGold, Color(0xFFE0A020)), box.top, box.bottom), box.topLeft + Offset(0f, 1 * p.dp), Size(box.width, box.height - 2 * p.dp), CornerRadius(6 * p.dp), alpha = a)
        } else if (line > 0) drawLine(Color.White.copy(alpha = .07f), Offset(box.left + 4 * p.dp, box.top), Offset(box.right - 4 * p.dp, box.top), p.dp)
        val fs = (rowH * .58f).coerceAtMost(22 * p.dp); val s = minOf(rowH * .9f, (box.width - fs * 2.3f - 10 * p.dp) / 3.15f)
        for (j in 0..2) {
            val c = Offset(box.left + 2 * p.dp + s * (j + .5f) * 1.06f, box.center.y)
            val sym = row.icons[j]
            if (sym != null) chanceImage(sprites.sharp(sym), Rect(c.x - s / 2 * sprites.w / sprites.h, c.y - s / 2, c.x + s / 2 * sprites.w / sprites.h, c.y + s / 2))
            else drawCircle((if (on) LuckyBrown else Color.White).copy(alpha = .35f), s * .07f, c)
        }
        val m = ink.measure(grouped(row.pays), TextStyle(if (on) Color(0xFF4A1A00) else LuckyGold, fontSize = (fs / density).sp / fontScale, fontWeight = FontWeight.Black, shadow = if (on) null else Shadow(Color.Black.copy(alpha = .8f), Offset(0f, p.dp), 2 * p.dp)))
        drawText(m, topLeft = Offset(box.right - 4 * p.dp - m.size.width, box.center.y - m.size.height / 2f))
    }
}

// ==================== THE REELS ====================

/**
 * One drum seen through the glass: the strip wraps a cylinder, so the rows above and below the line lean away and darken.
 * Running fast, each picture smears along its path; landing, a glint runs down the drum. [lit] lights the middle place.
 */
private fun DrawScope.luckyDrum(p: LuckyPlan, reels: ChanceReels, i: Int, sprites: ChanceSprites, lit: Boolean, dim: Float, t: Float, glint: Float, tease: Boolean) {
    val r = p.reels[i]; val half = r.height / 2; val rad = half / sin(1.5f * LuckyArc); val cy = r.center.y
    val pos = reels.position(i); val b = reels.blur(i); val strip = LuckySlots.Strips[i]; val len = strip.size
    clipRect(r.left, r.top, r.right, r.bottom) {
        drawRect(Brush.horizontalGradient(listOf(lerp(LuckyDrum, Color(0xFFC9B89A), .5f), LuckyDrum, Color.White, LuckyDrum, lerp(LuckyDrum, Color(0xFFC9B89A), .6f)), r.left, r.right), r.topLeft, r.size)
        if (lit) { val pulse = .75f + .25f * sin(t * 8f); drawRect(com.topgames.ui.SafeBrush.radialGradient(listOf(LuckyGold.copy(alpha = .75f * pulse), LuckyGold.copy(alpha = .2f), Color.Transparent), Offset(r.center.x, cy), r.width * .72f), r.topLeft, r.size) }
        val base = floor(pos).toInt()
        for (k in -2..3) {
            val idx = base + k; val d = idx - pos; val th = d * LuckyArc
            if (abs(th) > 1.5f * LuckyArc + LuckyArc * .62f) continue
            val y = cy + rad * sin(th); val sq = cos(th)
            // The seam between two places on the strip.
            val ys = cy + rad * sin(th - LuckyArc / 2); drawLine(Color(0xFF8A6A40).copy(alpha = .16f), Offset(r.left, ys), Offset(r.right, ys), p.dp)
            val sym = strip[idx.mod(len)]; val w = sprites.w.toFloat(); val h = sprites.h.toFloat() * sq * (1f + .9f * b)
            val box = Rect(r.center.x - w / 2, y - h / 2, r.center.x + w / 2, y + h / 2)
            if (b > .03f) { chanceImage(sprites.smear(sym), box, (b * 1.5f).coerceAtMost(1f)); chanceImage(sprites.smear(sym), box.translate(0f, -h * .22f), (b * .55f).coerceAtMost(.55f)); chanceImage(sprites.smear(sym), box.translate(0f, h * .22f), (b * .55f).coerceAtMost(.55f)) }
            if (b < .97f) chanceImage(sprites.sharp(sym), box, (1f - b) * (1f - b))
            val row = (idx - pos).roundToInt()
            if (dim > 0f && b < .05f && (row != 0 || !lit)) drawRect(Color(0xFF1A0610).copy(alpha = dim), Offset(r.left, y - half / 1.5f * sq), Size(r.width, half / .75f * sq))
        }
        // Speed lines while it races.
        if (b > .2f) for (j in 0..4) { val x = r.left + r.width * (.14f + j * .18f); drawLine(Color.White.copy(alpha = .22f * b), Offset(x, r.top), Offset(x, r.bottom), p.dp * (1f + (j % 2))) }
        // The drum curves away at the top and bottom; light falls on its upper half.
        drawRect(Brush.verticalGradient(0f to Color(0xFF12040A).copy(alpha = .78f), .16f to Color(0xFF12040A).copy(alpha = .22f), .34f to Color.Transparent, .66f to Color.Transparent, .84f to Color(0xFF12040A).copy(alpha = .26f), 1f to Color(0xFF12040A).copy(alpha = .84f), startY = r.top, endY = r.bottom), r.topLeft, r.size)
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.White.copy(alpha = .26f), Color.Transparent), r.top + r.height * .1f, r.top + r.height * .36f), r.topLeft, r.size)
        if (glint in .001f..0.999f) { val gy = r.top - r.height * .2f + glint * r.height * 1.4f; drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.White.copy(alpha = .45f * (1f - glint)), Color.Transparent), gy - r.height * .12f, gy + r.height * .12f), Offset(r.left, gy - r.height * .12f), Size(r.width, r.height * .24f)) }
    }
    if (tease) { val a = .55f + .45f * sin(t * 14f); drawRoundRect(Color(0xFFFF7AB8).copy(alpha = .9f * a), r.topLeft - Offset(2 * p.dp, 2 * p.dp), Size(r.width + 4 * p.dp, r.height + 4 * p.dp), CornerRadius(6 * p.dp), style = Stroke(3 * p.dp)) }
}

/** The curved glass over the reels and the line across the middle, gold and glowing on a win. */
private fun DrawScope.luckyGlass(p: LuckyPlan, win: Boolean, party: Boolean, t: Float, tease: Boolean) {
    val w = p.window; val dp = p.dp
    clipRect(w.left, w.top, w.right, w.bottom) {
        val sheen = Path().apply { moveTo(w.left + w.width * .05f, w.top); lineTo(w.left + w.width * .36f, w.top); lineTo(w.left + w.width * .12f, w.bottom); lineTo(w.left - w.width * .2f, w.bottom); close() }
        drawPath(sheen, Brush.horizontalGradient(listOf(Color.Transparent, Color.White.copy(alpha = .10f), Color.Transparent), w.left - w.width * .2f, w.left + w.width * .36f))
        drawLine(Color.White.copy(alpha = .5f), Offset(w.left + 8 * dp, w.top + 4 * dp), Offset(w.right - 8 * dp, w.top + 4 * dp), 1.4f * dp, StrokeCap.Round)
        drawRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = .35f), Color.Transparent), w.top, w.top + 10 * dp), w.topLeft, Size(w.width, 10 * dp))
    }
    val y = w.center.y; val glow = if (win) (if (party) .6f + .4f * sin(t * 9f) else .5f) else 0f
    if (win) drawLine(LuckyGold.copy(alpha = .30f + .3f * glow), Offset(w.left, y), Offset(w.right, y), 10 * dp)
    drawLine(Color.Black.copy(alpha = .35f), Offset(w.left, y + 1.4f * dp), Offset(w.right, y + 1.4f * dp), 2.4f * dp)
    drawLine(if (win) LuckyGold else LuckyRed.copy(alpha = .9f), Offset(w.left, y), Offset(w.right, y), 2.4f * dp)
    val f = p.frame
    for (s in listOf(-1f, 1f)) {
        val x = if (s < 0) f.left + 1 * dp else f.right - 1 * dp; val tab = Path().apply { moveTo(x, y - 10 * dp); lineTo(x - s * 12 * dp, y); lineTo(x, y + 10 * dp); close() }
        drawPath(tab, Color.Black.copy(alpha = .35f)); drawPath(tab, Brush.verticalGradient(if (win || tease) listOf(Color(0xFFFFF0A8), LuckyGold, Color(0xFFB07010)) else listOf(Color(0xFFFF7A86), LuckyRed, Color(0xFF7A0618)), y - 10 * dp, y + 10 * dp))
        drawPath(tab, Color.White.copy(alpha = .55f), style = Stroke(dp))
    }
}

/** The gold frame round a winning symbol: exactly the middle place as the drum draws it. */
private fun DrawScope.luckyWinFrame(p: LuckyPlan, i: Int, party: Boolean, t: Float) {
    val r = p.reels[i]; val h = p.midHalf; val box = Rect(r.left + 3 * p.dp, r.center.y - h + 2 * p.dp, r.right - 3 * p.dp, r.center.y + h - 2 * p.dp)
    val a = if (party) .65f + .35f * sin(t * 10f + i) else .8f
    drawRoundRect(LuckyGold.copy(alpha = .35f * a), box.topLeft - Offset(3 * p.dp, 3 * p.dp), Size(box.width + 6 * p.dp, box.height + 6 * p.dp), CornerRadius(10 * p.dp), style = Stroke(5 * p.dp))
    drawRoundRect(Brush.linearGradient(listOf(Color(0xFFFFF6C8), LuckyGold, Color(0xFFC07C10), LuckyGold), box.topLeft, Offset(box.right, box.bottom)), box.topLeft, box.size, CornerRadius(8 * p.dp), style = Stroke(2.6f * p.dp), alpha = a)
    if (party) for (k in 0..3) { val ang = t * 2.4f + k * PI.toFloat() / 2 + i; val c = Offset(box.center.x + cos(ang) * box.width * .46f, box.center.y + sin(ang) * box.height * .46f); luckyTwinkle(c, 4 * p.dp * (.6f + .4f * sin(t * 9f + k)), .9f) }
}

/** A four-pointed sparkle. */
private fun DrawScope.luckyTwinkle(c: Offset, r: Float, alpha: Float) {
    val s = Path().apply { moveTo(c.x, c.y - r); quadraticTo(c.x, c.y, c.x + r, c.y); quadraticTo(c.x, c.y, c.x, c.y + r); quadraticTo(c.x, c.y, c.x - r, c.y); quadraticTo(c.x, c.y, c.x, c.y - r); close() }
    drawCircle(Color.White.copy(alpha = .3f * alpha), r * .8f, c); drawPath(s, Color.White.copy(alpha = alpha))
}

/** A meter of dark glass with glowing figures; [pop] swells the figures as a win lands. */
private fun DrawScope.luckyLed(box: Rect, label: String, value: String, ink: TextMeasurer, colour: Color, dp: Float, pop: Float) {
    val round = CornerRadius(9 * dp)
    drawRoundRect(Color.Black.copy(alpha = .45f), box.topLeft + Offset(0f, 2 * dp), box.size, round)
    drawRoundRect(Brush.linearGradient(listOf(Color(0xFFE9EEF4), Color(0xFF59616C), Color(0xFFC9D0D8), Color(0xFF3E444C)), box.topLeft, Offset(box.right, box.bottom)), box.topLeft, box.size, round)
    val g = box.deflate(2.2f * dp)
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF1C1018), Color(0xFF06030A)), g.top, g.bottom), g.topLeft, g.size, CornerRadius(7 * dp))
    clipRect(g.left, g.top, g.right, g.bottom) { var y = g.top + 2 * dp; while (y < g.bottom) { drawLine(Color.White.copy(alpha = .025f), Offset(g.left, y), Offset(g.right, y), dp * .6f); y += 2.4f * dp } }
    drawRoundRect(colour.copy(alpha = .10f + .25f * pop), g.topLeft, g.size, CornerRadius(7 * dp))
    val small = (g.height * .24f).coerceIn(9.5f * dp, 13f * dp)
    clothWords(label, Offset(g.center.x, g.top + g.height * .25f), small, colour.copy(alpha = .7f), ink, FontWeight.Bold)
    val big = (g.height * .44f).coerceAtMost(26 * dp)
    val m = ink.measure(value, TextStyle(lerp(colour, Color.White, .25f * pop), fontSize = (big / density).sp / fontScale, fontWeight = FontWeight.Black, shadow = Shadow(colour.copy(alpha = .9f), Offset.Zero, 9 * dp)))
    val w = m.size.width.toFloat(); val k = (if (w > g.width * .9f) g.width * .9f / w else 1f) * (1f + .18f * pop)
    val c = Offset(g.center.x, g.top + g.height * .64f)
    withTransform({ scale(k, k, c) }) { drawText(m, topLeft = c - Offset(w / 2, m.size.height / 2f)) }
    drawRoundRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = .10f), Color.Transparent), g.top, g.center.y), g.topLeft, Size(g.width, g.height / 2), CornerRadius(7 * dp))
}

/** The lever: a chrome arm on a hub, the red ball growing as it swings towards you. */
private fun DrawScope.luckyLever(p: LuckyPlan, a: Float) {
    val (k, r) = p.knobAt(a); val base = p.pivot; val dp = p.dp; val arm = (r * .42f).coerceAtLeast(5 * dp)
    drawLine(Color.Black.copy(alpha = .22f), base + Offset(4 * dp, 4 * dp), k + Offset(4 * dp, 4 * dp), arm, StrokeCap.Round)
    drawLine(Brush.horizontalGradient(listOf(Color(0xFF5A626C), Color(0xFFDDE3EA), Color.White, Color(0xFF9AA3AD), Color(0xFF4A515A)), base.x - arm / 2, base.x + arm / 2), base, k, arm, StrokeCap.Round)
    // The collar under the ball.
    val dir = (base - k).let { it / it.getDistance().coerceAtLeast(1f) }; val collar = k + dir * r * .95f
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White, Color(0xFF8A939E)), collar - Offset(arm * .3f, arm * .3f), arm), arm * .75f, collar)
    // The hub.
    drawCircle(Color.Black.copy(alpha = .3f), 12 * dp, base + Offset(dp, 2 * dp))
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFF4F7FA), Color(0xFF8A939E), Color(0xFF454C55)), base - Offset(4 * dp, 4 * dp), 16 * dp), 11 * dp, base)
    drawCircle(Color(0xFF3A3F46), 3 * dp, base); drawCircle(Color.White.copy(alpha = .6f), 11 * dp, base, style = Stroke(dp))
    // The ball: lacquered red with a bright window highlight and a warm rim light below.
    drawCircle(Color.Black.copy(alpha = .28f), r * 1.04f, k + Offset(r * .14f, r * .24f))
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFF9A9A), LuckyRed, Color(0xFF6A0614)), k - Offset(r * .35f, r * .4f), r * 1.55f), r, k)
    drawArc(Color(0xFFFFB0A0).copy(alpha = .5f), 20f, 120f, false, k - Offset(r * .86f, r * .86f), Size(r * 1.72f, r * 1.72f), style = Stroke(r * .1f, cap = StrokeCap.Round))
    drawOval(Color.White.copy(alpha = .8f), k - Offset(r * .62f, r * .62f), Size(r * .5f, r * .32f))
    drawCircle(Color.White.copy(alpha = .9f), r * .08f, k - Offset(r * .14f, r * .52f))
}

/** A big win: the reels dim, rays turn behind a ribbon, and the amount counts up on it. */
private fun DrawScope.luckyBanner(p: LuckyPlan, k: Float, t: Float, title: String, amount: Int, ink: TextMeasurer) {
    if (k < .01f) return
    val f = p.frame; val c = f.center; val a = k.coerceIn(0f, 1f); val dp = p.dp
    drawRoundRect(Color(0xFF0A0210).copy(alpha = .55f * a), f.topLeft, f.size, CornerRadius(12 * dp))
    clipRect(f.left, f.top, f.right, f.bottom) {
        rotate(t * 22f, c) {
            val reach = f.width
            for (i in 0 until 16) { val a0 = i * 2 * PI.toFloat() / 16; val ray = Path().apply { moveTo(c.x, c.y); lineTo(c.x + cos(a0 - .09f) * reach, c.y + sin(a0 - .09f) * reach); lineTo(c.x + cos(a0 + .09f) * reach, c.y + sin(a0 + .09f) * reach); close() }; drawPath(ray, LuckyGold.copy(alpha = .16f * a)) }
        }
        drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(LuckyGold.copy(alpha = .45f * a), Color.Transparent), c, f.width * .45f), f.width * .45f, c)
    }
    val h = minOf(f.height * .62f, f.width * .36f); val w = f.width * .9f
    withTransform({ scale(k, k, c) }) {
        val rb = Rect(c.x - w / 2, c.y - h / 2, c.x + w / 2, c.y + h / 2)
        drawRoundRect(Color.Black.copy(alpha = .4f), rb.topLeft + Offset(0f, 4 * dp), rb.size, CornerRadius(h * .3f))
        drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF8A1A6E), Color(0xFF4A0A48), Color(0xFF22042A)), rb.top, rb.bottom), rb.topLeft, rb.size, CornerRadius(h * .3f))
        chanceChrome(rb, h * .3f, (h * .07f).coerceAtLeast(3 * dp), Color(0xFFF2D9A0))
        for (j in 0..5) luckyTwinkle(Offset(rb.left + rb.width * (.08f + j * .168f), if (j % 2 == 0) rb.top + h * .14f else rb.bottom - h * .14f), h * .06f * (.7f + .3f * sin(t * 7f + j)), .85f)
        val cap = minOf(h * .34f, w * .8f / (title.length * .58f).coerceAtLeast(1f))
        chanceSign(title, Offset(c.x, c.y - h * .14f), cap, ink, Brush.verticalGradient(listOf(Color(0xFFFFF6C8), Color(0xFFFFD45E), Color(0xFFE58A0F)), c.y - h * .14f - cap / 2, c.y - h * .14f + cap / 2), Color(0xFFFF9A3D))
        luckyOutlined(grouped(amount), Offset(c.x, c.y + h * .24f), h * .24f, Color.White, ink, w * .8f)
    }
}

/** The level's goal in one line on a dark pill over the reels, before the first spin. */
private fun DrawScope.luckyIntro(p: LuckyPlan, k: Float, words: String, ink: TextMeasurer) {
    val w = p.window; val dp = p.dp; val cap = (p.cell * .2f).coerceIn(13 * dp, 18 * dp)
    val y = w.bottom - p.cell * .5f; val pill = Rect(w.left + 8 * dp, y - cap * 1.05f, w.right - 8 * dp, y + cap * 1.05f)
    withTransform({ translate(0f, (1f - k) * 10 * dp) }) {
        drawRoundRect(Color(0xFF14061E).copy(alpha = .82f * k), pill.topLeft, pill.size, CornerRadius(pill.height / 2))
        drawRoundRect(LuckyGold.copy(alpha = .8f * k), pill.topLeft, pill.size, CornerRadius(pill.height / 2), style = Stroke(1.4f * dp))
        luckyOutlined(words, pill.center, cap, Color.White.copy(alpha = k), ink, pill.width - 20 * dp)
    }
}

/** Light words with a dark outline, centred on [c]. */
private fun DrawScope.luckyOutlined(text: String, c: Offset, cap0: Float, colour: Color, ink: TextMeasurer, most: Float = Float.MAX_VALUE) {
    var cap = cap0; var style = TextStyle(fontSize = (cap / density).sp / fontScale, fontWeight = FontWeight.Black)
    var o = ink.measure(text, style.copy(color = LuckyBrown))
    if (o.size.width > most) { cap *= most / o.size.width; style = style.copy(fontSize = (cap / density).sp / fontScale); o = ink.measure(text, style.copy(color = LuckyBrown)) }
    val at = c - Offset(o.size.width / 2f, o.size.height / 2f); val d = cap * .07f
    for ((dx, dy) in listOf(-1f to 0f, 1f to 0f, 0f to -1f, 0f to 1f, -.7f to -.7f, .7f to .7f, -.7f to .7f, .7f to -.7f, 0f to 1.6f)) drawText(o, topLeft = at + Offset(dx * d, dy * d), alpha = colour.alpha)
    drawText(ink.measure(text, style.copy(color = colour)), topLeft = at)
}

/** The whole pay table on a card over the machine, with the chips each row pays at this bet. Tap anywhere to close it. */
private fun DrawScope.luckyPaySheet(p: LuckyPlan, k: Float, sprites: ChanceSprites, bet: Int, ink: TextMeasurer) {
    val c = p.cab; val dp = p.dp; val a = k.coerceIn(0f, 1f)
    drawRoundRect(Color(0xFF0A0210).copy(alpha = .5f * a), c.topLeft, c.size, CornerRadius(24 * dp))
    val w = minOf(c.width - 20 * dp, 460 * dp); val rowH = ((c.height - 40 * dp) / 13f).coerceAtMost(34 * dp); val h = rowH * 13
    val r = Rect(c.center.x - w / 2, c.center.y - h / 2, c.center.x + w / 2, c.center.y + h / 2)
    withTransform({ scale(.86f + .14f * k, .86f + .14f * k, r.center) }) {
        drawRoundRect(Color.Black.copy(alpha = .45f * a), r.topLeft + Offset(0f, 5 * dp), r.size, CornerRadius(18 * dp))
        drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF243A86), Color(0xFF0D1638), Color(0xFF070B20)), r.top, r.bottom), r.topLeft, r.size, CornerRadius(18 * dp), alpha = a)
        drawRoundRect(Brush.linearGradient(listOf(Color(0xFFFFF0B8), Color(0xFFB8862A), Color(0xFFFFE08A), Color(0xFF8A5A10)), r.topLeft, Offset(r.right, r.bottom)), r.topLeft, r.size, CornerRadius(18 * dp), style = Stroke(2 * dp), alpha = a)
        luckyOutlined("Pays at a bet of ${grouped(bet)}", Offset(r.center.x, r.top + rowH * .9f), rowH * .52f, LuckyGold.copy(alpha = a), ink, r.width - 28 * dp)
        val fs = rowH * .5f; val s = rowH * .8f
        LuckySlots.Table.forEachIndexed { i, row ->
            val y = r.top + rowH * (2f + i)
            if (i % 2 == 0) drawRoundRect(Color.White.copy(alpha = .05f * a), Offset(r.left + 10 * dp, y - rowH / 2), Size(r.width - 20 * dp, rowH), CornerRadius(6 * dp))
            for (j in 0..2) { val cx = r.left + 16 * dp + s * (j + .5f) * 1.08f; val sym = row.icons[j]
                if (sym != null) chanceImage(sprites.sharp(sym), Rect(cx - s / 2 * sprites.w / sprites.h, y - s / 2, cx + s / 2 * sprites.w / sprites.h, y + s / 2), a) else drawCircle(Color.White.copy(alpha = .35f * a), s * .07f, Offset(cx, y)) }
            sideWords(row.words, Offset(r.left + 22 * dp + s * 3.3f, y), fs * .9f, Color.White.copy(alpha = .85f * a), ink)
            sideWords(grouped(row.pays * bet), Offset(r.right - 16 * dp, y), fs, LuckyGold.copy(alpha = a), ink, right = true, weight = FontWeight.Black)
        }
        luckyOutlined("About 96 in every 100 chips come back over time", Offset(r.center.x, r.bottom - rowH * .55f), rowH * .36f, Color.White.copy(alpha = .8f * a), ink, r.width - 28 * dp)
    }
}

// ==================== THE SYMBOLS ====================

/** One symbol, filling the drawing area (a little narrower than its height). */
internal fun DrawScope.luckySymbol(sym: Int, ink: TextMeasurer) = luckySymbolAt(sym, center, minOf(size.width, size.height), ink)

internal fun DrawScope.luckySymbolAt(sym: Int, c: Offset, s: Float, ink: TextMeasurer) {
    when (sym) {
        LuckySlots.CHERRY -> luckyCherries(c, s)
        LuckySlots.BELL -> luckyBell(c, s)
        LuckySlots.BAR -> luckyBar(Rect(c.x - s * .42f, c.y - s * .17f, c.x + s * .42f, c.y + s * .17f), s * .2f, ink)
        LuckySlots.BAR3 -> for (k in -1..1) luckyBar(Rect(c.x - s * .36f, c.y + k * s * .25f - s * .105f, c.x + s * .36f, c.y + k * s * .25f + s * .105f), s * .13f, ink)
        LuckySlots.STAR -> luckyStar(c, s * .42f)
        LuckySlots.SEVEN -> luckySeven(c, s)
        LuckySlots.LEMON -> luckyLemon(c, s)
        LuckySlots.PLUM -> luckyPlum(c, s)
        else -> { }
    }
}

internal fun DrawScope.luckyCherries(c: Offset, s: Float) {
    val stem = Color(0xFF4E7A1E)
    val top = c + Offset(s * .06f, -s * .36f)
    for ((x, y) in listOf(-.2f to .16f, .2f to .2f)) {
        val b = c + Offset(x * s, y * s); val path = Path().apply { moveTo(b.x, b.y - s * .12f); quadraticTo(b.x + (top.x - b.x) * .2f, top.y + s * .2f, top.x, top.y) }
        drawPath(path, stem, style = Stroke(s * .045f, cap = StrokeCap.Round))
    }
    // A leaf at the top.
    val leaf = Path().apply { moveTo(top.x, top.y); cubicTo(top.x + s * .12f, top.y - s * .16f, top.x + s * .34f, top.y - s * .1f, top.x + s * .36f, top.y - s * .02f); cubicTo(top.x + s * .26f, top.y + s * .08f, top.x + s * .08f, top.y + s * .06f, top.x, top.y); close() }
    drawPath(leaf, Brush.linearGradient(listOf(Color(0xFF9BD84A), Color(0xFF3E8A1E)), top, top + Offset(s * .36f, 0f)))
    drawLine(Color(0xFF2E6A12), top, top + Offset(s * .3f, -s * .03f), s * .012f)
    for ((x, y) in listOf(-.2f to .16f, .2f to .2f)) {
        val b = c + Offset(x * s, y * s); val r = s * .19f
        drawCircle(Color.Black.copy(alpha = .18f), r, b + Offset(r * .1f, r * .16f))
        drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFF7A86), Color(0xFFE21C38), Color(0xFF7A0618)), b - Offset(r * .35f, r * .4f), r * 1.5f), r, b)
        drawOval(Color.White.copy(alpha = .75f), b - Offset(r * .55f, r * .55f), Size(r * .38f, r * .26f))
    }
}

private fun DrawScope.luckyBell(c: Offset, s: Float) {
    val w = s * .36f; val top = c.y - s * .34f; val foot = c.y + s * .24f
    val bell = Path().apply {
        moveTo(c.x, top); cubicTo(c.x + w * .75f, top, c.x + w * .82f, c.y - s * .05f, c.x + w * .9f, foot - s * .06f)
        quadraticTo(c.x + w * 1.12f, foot, c.x + w * 1.1f, foot + s * .02f); lineTo(c.x - w * 1.1f, foot + s * .02f); quadraticTo(c.x - w * 1.12f, foot, c.x - w * .9f, foot - s * .06f)
        cubicTo(c.x - w * .82f, c.y - s * .05f, c.x - w * .75f, top, c.x, top); close()
    }
    drawPath(bell, Color.Black.copy(alpha = .18f), style = Stroke(s * .02f))
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFE9A0), Color(0xFFC07C10)), c + Offset(0f, foot - c.y + s * .07f), s * .1f), s * .075f, Offset(c.x, foot + s * .075f))
    drawPath(bell, Brush.linearGradient(listOf(Color(0xFFFFF1B0), Color(0xFFF7C437), Color(0xFFD68E12), Color(0xFF8A5206)), Offset(c.x - w, top), Offset(c.x + w, foot)))
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFFFE07A), Color(0xFFB0700A)), foot - s * .02f, foot + s * .05f), Offset(c.x - w * 1.12f, foot - s * .02f), Size(w * 2.24f, s * .06f), CornerRadius(s * .03f))
    drawCircle(Color(0xFFB0700A), s * .045f, Offset(c.x, top - s * .02f), style = Stroke(s * .025f))
    val shine = Path().apply { moveTo(c.x - w * .45f, top + s * .1f); quadraticTo(c.x - w * .6f, c.y, c.x - w * .62f, foot - s * .1f) }
    drawPath(shine, Color.White.copy(alpha = .6f), style = Stroke(s * .05f, cap = StrokeCap.Round))
}

private fun DrawScope.luckyBar(r: Rect, round: Float, ink: TextMeasurer) {
    drawRoundRect(Color.Black.copy(alpha = .2f), r.topLeft + Offset(0f, r.height * .1f), r.size, CornerRadius(round))
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFFFE9A0), Color(0xFFC9871C)), r.top, r.bottom), r.topLeft, r.size, CornerRadius(round))
    val i = r.deflate(r.height * .12f)
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF3A3A48), Color(0xFF101018)), i.top, i.bottom), i.topLeft, i.size, CornerRadius(round * .7f))
    // The word is the symbol itself: heavy white letters.
    val cap = i.height * .9f
    val m = ink.measure("BAR", TextStyle(Color.White, fontSize = (cap / density).sp / fontScale, fontWeight = FontWeight.Black, letterSpacing = (cap * .04f / density).sp / fontScale))
    val k = minOf(1f, i.width * .86f / m.size.width)
    withTransform({ scale(k, k, i.center) }) { drawText(m, topLeft = i.center - Offset(m.size.width / 2f, m.size.height / 2f)) }
    drawRoundRect(Color.White.copy(alpha = .14f), i.topLeft, Size(i.width, i.height * .45f), CornerRadius(round * .7f))
}

private fun luckyStarPath(o: Offset, radius: Float, inner: Float) = Path().apply { for (k in 0 until 10) { val a = -PI.toFloat() / 2 + k * PI.toFloat() / 5; val d = if (k % 2 == 0) radius else radius * inner; val p = o + Offset(cos(a), sin(a)) * d; if (k == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }; close() }

private fun DrawScope.luckyStar(c: Offset, r: Float) {
    drawPath(luckyStarPath(c + Offset(r * .04f, r * .08f), r, .46f), Color.Black.copy(alpha = .2f))
    drawPath(luckyStarPath(c, r, .46f), Brush.linearGradient(listOf(Color(0xFFFFF4B8), Color(0xFFFFC72C), Color(0xFFE8771A)), c - Offset(r, r), c + Offset(r, r)))
    drawPath(luckyStarPath(c - Offset(r * .02f, r * .03f), r * .62f, .46f), Brush.linearGradient(listOf(Color(0xFFFFFBE0), Color(0xFFFFD84E)), c - Offset(r * .6f, r * .6f), c + Offset(r * .6f, r * .6f)))
    drawPath(luckyStarPath(c, r, .46f), Color(0xFFA0450A), style = Stroke(r * .05f))
    drawCircle(Color.White.copy(alpha = .9f), r * .08f, c - Offset(r * .32f, r * .42f))
}

private fun DrawScope.luckySeven(c: Offset, s: Float) {
    val h = s * .78f; val w = s * .62f; val l = c.x - w / 2; val t = c.y - h / 2
    val seven = Path().apply {
        moveTo(l, t); lineTo(l + w, t); lineTo(l + w, t + h * .2f)
        cubicTo(l + w * .72f, t + h * .42f, l + w * .58f, t + h * .7f, l + w * .56f, t + h); lineTo(l + w * .2f, t + h)
        cubicTo(l + w * .24f, t + h * .7f, l + w * .44f, t + h * .42f, l + w * .64f, t + h * .23f); lineTo(l + w * .14f, t + h * .23f); lineTo(l + w * .1f, t + h * .3f); lineTo(l, t + h * .3f); close()
    }
    withTransform({ translate(s * .025f, s * .04f) }) { drawPath(seven, Color.Black.copy(alpha = .22f)) }
    drawPath(seven, Brush.verticalGradient(listOf(Color(0xFFFFF0A8), Color(0xFFFFC93C), Color(0xFFB07010)), t, t + h), style = Stroke(s * .075f))
    drawPath(seven, Brush.verticalGradient(listOf(Color(0xFFFF6A6A), Color(0xFFE0142E), Color(0xFF8A0418)), t, t + h))
    // A bevel: light on the upper left faces, shade on the lower right.
    clipPath(seven) {
        drawPath(seven, Color.White.copy(alpha = .28f), style = Stroke(s * .05f), alpha = 1f)
        drawRect(Brush.linearGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .22f)), Offset(l + w * .4f, t + h * .4f), Offset(l + w, t + h)), Offset(l, t), Size(w, h))
    }
    drawPath(seven, Color(0xFF6A0010), style = Stroke(s * .015f))
    drawLine(Color.White.copy(alpha = .6f), Offset(l + w * .08f, t + h * .07f), Offset(l + w * .88f, t + h * .07f), s * .03f, StrokeCap.Round)
}

private fun DrawScope.luckyLemon(c: Offset, s: Float) {
    val w = s * .78f; val h = s * .56f
    withTransform({ rotate(-18f, c) }) {
        drawOval(Color.Black.copy(alpha = .16f), Offset(c.x - w * .42f, c.y + h * .36f), Size(w * .84f, h * .26f))
        val body = Path().apply {
            moveTo(c.x - w / 2, c.y); cubicTo(c.x - w * .46f, c.y - h * .16f, c.x - w * .36f, c.y - h * .5f, c.x, c.y - h * .5f)
            cubicTo(c.x + w * .36f, c.y - h * .5f, c.x + w * .46f, c.y - h * .16f, c.x + w / 2, c.y)
            cubicTo(c.x + w * .46f, c.y + h * .16f, c.x + w * .36f, c.y + h * .5f, c.x, c.y + h * .5f)
            cubicTo(c.x - w * .36f, c.y + h * .5f, c.x - w * .46f, c.y + h * .16f, c.x - w / 2, c.y); close()
        }
        drawPath(body, com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFFBC8), Color(0xFFFFE03A), Color(0xFFE0A400)), c - Offset(w * .16f, h * .22f), w * .6f))
        clipPath(body) { val rng = Random(9); repeat(26) { drawCircle(Color(0xFFC08A00).copy(alpha = .25f), s * .009f, c + Offset((rng.nextFloat() - .5f) * w * .8f, (rng.nextFloat() - .5f) * h * .8f)) } }
        drawPath(body, Color(0xFF9A6A00).copy(alpha = .55f), style = Stroke(s * .016f))
        for (sx in listOf(-1f, 1f)) drawCircle(Color(0xFFB88A10), s * .022f, Offset(c.x + sx * w * .5f, c.y))
        drawOval(Color.White.copy(alpha = .6f), Offset(c.x - w * .26f, c.y - h * .38f), Size(w * .3f, h * .16f))
    }
    val at = c + Offset(s * .08f, -s * .25f)
    val leaf = Path().apply { moveTo(at.x, at.y); quadraticTo(at.x + s * .14f, at.y - s * .16f, at.x + s * .3f, at.y - s * .1f); quadraticTo(at.x + s * .14f, at.y + s * .02f, at.x, at.y); close() }
    drawPath(leaf, Brush.linearGradient(listOf(Color(0xFF9BD84A), Color(0xFF2E8A2A)), at, at + Offset(s * .3f, 0f)))
    drawLine(Color(0xFF1E6A1A).copy(alpha = .6f), at, at + Offset(s * .26f, -s * .09f), s * .012f)
}

private fun DrawScope.luckyPlum(c: Offset, s: Float) {
    val r = s * .31f; val o = c + Offset(0f, s * .07f)
    drawOval(Color.Black.copy(alpha = .16f), Offset(o.x - r * .8f, o.y + r * .78f), Size(r * 1.6f, r * .36f))
    val body = Path().apply { addOval(Rect(o.x - r, o.y - r * .95f, o.x + r * 1.02f, o.y + r)) }
    drawPath(body, com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFE0A8FF), Color(0xFF9A3ED8), Color(0xFF4A1080), Color(0xFF240640)), o - Offset(r * .38f, r * .42f), r * 1.6f))
    clipPath(body) {
        drawArc(Color(0xFF2A0848).copy(alpha = .5f), -95f, 170f, false, Offset(o.x - r * .25f, o.y - r * .95f), Size(r * .8f, r * 1.95f), style = Stroke(s * .02f, cap = StrokeCap.Round))
        drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFE8D8FF).copy(alpha = .35f), Color.Transparent), o + Offset(r * .3f, r * .35f), r * .7f), r * .7f, o + Offset(r * .3f, r * .35f))
    }
    drawOval(Color.White.copy(alpha = .7f), Offset(o.x - r * .62f, o.y - r * .62f), Size(r * .42f, r * .26f))
    val top = Offset(o.x + r * .05f, o.y - r * .9f)
    drawLine(Color(0xFF5A3A1A), top, top + Offset(s * .05f, -s * .14f), s * .035f, StrokeCap.Round)
    val at = top + Offset(s * .04f, -s * .1f)
    val leaf = Path().apply { moveTo(at.x, at.y); quadraticTo(at.x + s * .12f, at.y - s * .14f, at.x + s * .28f, at.y - s * .06f); quadraticTo(at.x + s * .12f, at.y + s * .04f, at.x, at.y); close() }
    drawPath(leaf, Brush.linearGradient(listOf(Color(0xFF9BD84A), Color(0xFF2E8A2A)), at, at + Offset(s * .28f, 0f)))
}

// ==================== HOW TO PLAY ====================

private fun luckyEase(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

/** A small machine for the guide and the cover: three reels at [syms], [spin] 0..1 blurs them, [lit] lights the line. */
private fun DrawScope.luckyMini(box: Rect, syms: List<Int>, spin: Float, lit: Boolean, lever: Float, ink: TextMeasurer) {
    val u = box.width; val round = u * .08f
    drawRoundRect(Color.Black.copy(alpha = .18f), box.topLeft + Offset(0f, u * .02f), box.size, CornerRadius(round))
    drawRoundRect(Brush.linearGradient(listOf(Color(0xFFF0384F), Color(0xFFC0142E), Color(0xFF7C0819)), box.topLeft, Offset(box.right, box.bottom)), box.topLeft, box.size, CornerRadius(round))
    chanceChrome(box, round, u * .025f)
    val win = Rect(box.left + u * .1f, box.top + box.height * .3f, box.right - u * .1f, box.top + box.height * .3f + u * .42f)
    val sign = Rect(box.left + u * .1f, box.top + box.height * .07f, box.right - u * .1f, box.top + box.height * .22f)
    chanceGlass(sign, u * .04f, Color(0xFF1E0C48), Color(0xFF4A2A8E), u * .004f)
    chanceSign("777", sign.center, sign.height * .7f, ink, Brush.verticalGradient(listOf(Color(0xFFFFF6C8), Color(0xFFFFB02E))), Color(0xFFFF9A3D))
    val cw = win.width / 3; val order = listOf(1, 6, 0, 2, 7, 5, 3, 4, 2)
    for (i in 0..2) {
        val r = Rect(win.left + i * cw + u * .01f, win.top, win.left + (i + 1) * cw - u * .01f, win.bottom); val row = r.height / 3
        drawRect(Brush.verticalGradient(listOf(Color(0xFFD8CCBA), LuckyDrum, Color(0xFFD8CCBA)), r.top, r.bottom), r.topLeft, r.size)
        val blur = if (spin >= 1f) 0f else (spin * 3f - i * .6f).coerceIn(0f, 1f)
        val base = order.indexOf(syms[i]).coerceAtLeast(0)
        clipRect(r.left, r.top, r.right, r.bottom) {
            if (blur > .05f) { val shift = (spin * 40f + i * 1.3f) % 1f
                for (k in -2..2) luckyFaded(order[(i * 3 + k + 9) % 9], Offset(r.center.x, r.center.y + (k + shift) * row), row * .9f, .3f, ink) }
            else for (k in -1..1) luckySymbolAt(if (k == 0) syms[i] else order[(base + k + i * 2 + 9) % 9].let { if (it == syms[i]) order[(base + 4) % 9] else it }, Offset(r.center.x, r.center.y + k * row * .96f), row * .86f * (if (k == 0) 1f else .9f), ink)
        }
        drawRect(Brush.verticalGradient(0f to Color.Black.copy(alpha = .5f), .3f to Color.Transparent, .7f to Color.Transparent, 1f to Color.Black.copy(alpha = .5f), startY = r.top, endY = r.bottom), r.topLeft, r.size)
        if (lit && spin >= 1f) drawRoundRect(LuckyGold, Offset(r.left + u * .008f, r.center.y - row * .5f), Size(r.width - u * .016f, row), CornerRadius(u * .02f), style = Stroke(u * .012f))
    }
    drawLine(if (lit) LuckyGold else LuckyRed, Offset(win.left, win.center.y), Offset(win.right, win.center.y), u * (if (lit) .014f else .007f))
    if (lit) drawRect(LuckyGold.copy(alpha = .22f), Offset(win.left, win.center.y - u * .05f), Size(win.width, u * .1f))
    chanceChrome(win.inflate(u * .015f), u * .02f, u * .015f, Color(0xFFF2D9A0))
    val lamps = chanceLampPlaces(sign.inflate(u * .02f), u * .04f, 18); lamps.forEachIndexed { k, c -> chanceLamp(c, u * .009f, if (lit) (if (k % 2 == 0) 1f else .3f) else .5f) }
    // The lever on the right.
    val piv = Offset(box.right + u * .05f, win.center.y + u * .05f); val th = lever * 2f; val k = Offset(piv.x, piv.y - u * .3f * cos(th)); val kr = u * .04f * (1f + .28f * sin(th))
    drawLine(Color(0xFFC9D0D8), piv, k, u * .016f, StrokeCap.Round); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFF8A8A), LuckyRed, Color(0xFF7A0A18)), k - Offset(kr * .3f, kr * .3f), kr * 1.5f), kr, k)
}

/** A symbol seen through a spinning blur: drawn see-through. */
private fun DrawScope.luckyFaded(sym: Int, c: Offset, s: Float, alpha: Float, ink: TextMeasurer) {
    drawIntoCanvas { it.saveLayer(Rect(c.x - s, c.y - s, c.x + s, c.y + s), Paint().apply { this.alpha = alpha }) }
    luckySymbolAt(sym, c, s, ink); drawIntoCanvas { it.restore() }
}

internal val LuckySlotsGuide = listOf(
    GuidePage("Pull the lever", "Choose your bet, then pull the lever or tap Spin. Tap the reels to stop them sooner.", 3.4f) { t, ink ->
        val u = size.minDimension; val box = Rect(size.width / 2 - u * .38f, size.height * .1f, size.width / 2 + u * .32f, size.height * .88f)
        val pull = if (t < .5f) 0f else if (t < 1f) luckyEase(t, .5f, 1f) else 1f - luckyEase(t, 1f, 1.5f)
        luckyMini(box, listOf(6, 2, 1), if (t > 1f && t < 2.6f) (t - 1f) / 1.6f * .99f else 1f, false, pull, ink)
        val piv = Offset(box.right + box.width * .05f, box.top + box.height * .3f + box.width * .26f)
        drawFinger(Offset(piv.x + u * .01f, piv.y - box.width * .3f * cos(pull * 2f) + u * .03f), u * .16f, 1f - luckyEase(t, 2.8f, 3.2f), pressed = t in .45f..1.1f)
    },
    GuidePage("Three alike on the line", "Three the same on the middle line win. Cherries pay even on their own.", 3.2f) { t, ink ->
        val u = size.minDimension; val box = Rect(size.width / 2 - u * .38f, size.height * .1f, size.width / 2 + u * .32f, size.height * .88f)
        val lit = t > 1.4f; luckyMini(box, listOf(6, 6, 6), if (t < 1.3f) t / 1.3f * .99f else 1f, lit, 0f, ink)
    },
    GuidePage("Read the pay table", "A win pays your bet times the number shown. Three sevens pay 300 times your bet.", 3.6f) { t, ink ->
        val u = size.minDimension; val rows = listOf(0, 1, 3, 9); val r = Rect(size.width * .1f, size.height * .12f, size.width * .9f, size.height * .88f)
        chanceGlass(r, u * .05f, Color(0xFF0D1638), Color(0xFF243A86), u * .004f)
        val h = r.height / rows.size; val lit = ((t / .8f).toInt()) % rows.size
        rows.forEachIndexed { k, idx ->
            val row = LuckySlots.Table[idx]; val box = Rect(r.left + u * .03f, r.top + k * h + u * .015f, r.right - u * .03f, r.top + (k + 1) * h - u * .015f)
            if (k == lit) drawRoundRect(LuckyGold.copy(alpha = .9f), box.topLeft, box.size, CornerRadius(u * .03f))
            for (j in 0..2) { val s = box.height * .8f; val c = Offset(box.left + u * .03f + s * (j + .5f) * 1.08f, box.center.y); val sym = row.icons[j]
                if (sym != null) luckySymbolAt(sym, c, s, ink) else drawCircle(Color.White.copy(alpha = .5f), s * .07f, c) }
            sideWords(grouped(row.pays), Offset(box.right - u * .04f, box.center.y), box.height * .5f, if (k == lit) Color(0xFF4A1A00) else LuckyGold, ink, right = true, weight = FontWeight.Black)
        }
    },
    GuidePage("Fair, and only for fun", "Over time it pays back about 96 of every 100 chips. Run out and the house lends you more.", 3.4f) { t, ink ->
        val u = size.minDimension
        for (i in 0..5) { val k = luckyEase(t, .2f + i * .2f, .6f + i * .2f); drawChipPile(Offset(size.width * (.2f + (i % 3) * .3f), size.height * (.55f + (i / 3) * .25f) - (1f - k) * u * .2f), u * .07f, listOf(100, 25, 5, 500, 25, 100)[i], ink, 3 + i % 3) }
        chanceSign("96 in 100", Offset(size.width / 2, size.height * .22f), u * .13f, ink, Brush.verticalGradient(listOf(Color(0xFFFFF6C8), Color(0xFFFFB02E))), Color(0xFFFF9A3D))
    }
)

/** The cover: the cherry-red machine with three sevens lit. */
internal fun DrawScope.luckySlotsCover(ink: TextMeasurer) {
    val u = minOf(size.width, size.height) * .86f
    val box = Rect(center.x - u * .40f, center.y - u * .46f, center.x + u * .32f, center.y + u * .46f)
    drawWinGlow(center, u * .62f, .6f, LuckyGold)
    luckyMini(box, listOf(6, 6, 6), 1f, true, 0f, ink)
}
