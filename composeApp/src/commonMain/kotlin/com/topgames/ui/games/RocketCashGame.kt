package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Tune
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
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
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
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.launch
import kotlin.math.atan2
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

@Composable
internal fun RocketCashGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { RocketCashSky(game, state, store, endless) }
}

private val RocketGreen = Color(0xFF6CF2A0)
private val RocketRed = Color(0xFFFF5A6E)
private val RocketGold = Color(0xFFFFD45E)

/** Stars of the sky: place 0..1, size and depth, fixed for ever. */
private val RocketStars = Random(77).let { r -> List(110) { floatArrayOf(r.nextFloat(), r.nextFloat(), .4f + r.nextFloat() * 1.2f, .2f + r.nextFloat() * .8f) } }

private class RocketPlan(size: Size, d: Density) {
    val dp: Float; val history: Rect; val sky: Rect; val graph: Rect; val pill: Rect
    init {
        with(d) {
            dp = 1.dp.toPx(); val w = size.width; val h = size.height
            history = Rect(w / 2 - minOf(w * .48f, 340 * dp), 4 * dp, w / 2 + minOf(w * .48f, 340 * dp), 36 * dp)
            sky = Rect(4 * dp, history.bottom + 10 * dp, w - 4 * dp, h - 4 * dp)
            val pw = minOf(sky.width * .7f, 250 * dp); val ph = (sky.height * .2f).coerceIn(70 * dp, 104 * dp)
            pill = Rect(sky.center.x - pw / 2, sky.top + 14 * dp, sky.center.x + pw / 2, sky.top + 14 * dp + ph)
            graph = Rect(sky.left + 26 * dp, pill.bottom + 16 * dp, sky.right - 40 * dp, sky.bottom - 30 * dp)
        }
    }
}

@Composable
private fun RocketCashSky(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<RocketCashState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.chips >= 0 && it.crash >= 0 }
    var now by remember(session) { mutableStateOf(saved ?: RocketCash.new(level, endless, Random.nextLong())) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer(120); val sparks = remember(session) { Sparks() }
    var t by remember(session) { mutableFloatStateOf(if (now.flying) RocketCash.timeTo(now.at) else 0f) }
    var shownM by remember(session) { mutableStateOf(if (now.flying) now.at else now.crash.coerceAtLeast(100)) }
    val away = remember(session) { Animatable(if (!now.flying && now.rounds > 0) 1f else 0f) }
    var flying by remember(session) { mutableStateOf(false) }; var ended by remember(session) { mutableStateOf(0) }
    var plan by remember(session) { mutableStateOf<RocketPlan?>(null) }; val goal = RocketCash.goal(level)
    val clock by rememberChanceClock(flying || away.isRunning)
    val first = remember(session) { now.rounds }

    fun cashed(s: RocketCashState) {
        store.playClip("chance_cash.wav", 0, .6f); store.playClip("coins_in.wav", 0, .4f); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        plan?.let { p -> sparks.burst(p.pill.center, RocketGreen, p.pill.height * .3f, 12, 1f); sparks.say("+${grouped(s.win)}", Offset(p.pill.center.x, p.pill.bottom + 44 * p.dp), RocketGreen, s.win >= s.staked * 3) }
    }
    fun fly(from: Float) {
        if (flying) return
        flying = true
        scope.launch {
            away.snapTo(0f); t = from; var last = withFrameNanos { it }; var saved2 = t; var whole = shownM / 100
            while (true) {
                var done = false
                withFrameNanos { ns ->
                    val dt = ((ns - last) / 1e9f).coerceIn(0f, .05f); last = ns; t += dt
                    val m = RocketCash.at(t).coerceAtMost(now.crash); shownM = m
                    if (m / 100 > whole) { whole = m / 100; store.playClip("marimba_win_note.wav", (whole * 2).coerceAtMost(14), .28f) }
                    val was = now.cashed
                    if (t - saved2 > .3f || (now.target > 0 && m >= now.target && now.cashed == 0)) { saved2 = t; now = RocketCash.climb(now, m) }
                    if (was == 0 && now.cashed > 0) cashed(now)
                    if (m >= now.crash) done = true
                }
                if (done) break
            }
            val before = now.cashed
            now = RocketCash.away(now); shownM = now.crash
            if (before == 0 && now.cashed > 0) cashed(now)
            store.playClip("chance_away.wav", 0, .55f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            away.animateTo(1f, tween(900, easing = LinearEasing))
            flying = false; ended++
        }
    }
    fun launch() {
        if (flying || now.flying || finished) return
        val lent = now.loans; now = RocketCash.launch(now); if (now.loans > lent) store.showToast("The house lends you ${ChanceBank.LOAN} more chips.")
        shownM = 100; store.playClip("chance_rocket.wav", 0, .5f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); fly(0f)
    }
    fun cash() {
        if (!now.flying || now.cashed > 0) return
        now = RocketCash.cashOut(now, shownM); if (now.cashed > 0) cashed(now)
    }

    LaunchedEffect(session) { if (now.flying) fly(RocketCash.timeTo(now.at)) }
    LaunchedEffect(session, ended) {
        if (ended == 0 || finished) return@LaunchedEffect
        if (endless) store.updateVaultBestScore(game, now.best)
        if (RocketCash.reached(now)) { tablePause(600); finished = true; store.recordVaultWin(game, now.chips, "${grouped(goal)} chips!", RocketCash.stars(now)) }
    }

    CardRoom(
        top = { m, wide -> SlimGoal(m, if (endless) "Endless · best ${grouped(now.best)}" else "Level $level · reach ${grouped(goal)}", if (endless) null else (now.chips.toFloat() / goal).coerceIn(0f, 1f), listOf("chips" to grouped(now.chips), "best win" to grouped(now.biggest)), wide) },
        tools = { m, wide ->
            Column(m, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val up = now.flying
                ChanceBetBar(now.bet, !up && now.bet > RocketCash.Bets[0], !up && RocketCash.raise(now) != now, { store.playChipClink(); now = RocketCash.lower(now) }, { store.playChipClink(); now = RocketCash.raise(now) },
                    if (!up) "Launch" else if (now.cashed > 0) "Cashed" else "Cash out", up && now.cashed > 0, { if (!up) launch() else cash() }, wide)
                val aim: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.Tune, if (now.target == 0) "Auto off" else "Auto " + rocketShort(now.target), active = now.target > 0, ready = !up || now.cashed == 0) { store.playTap(); now = RocketCash.nextTarget(now) } }
                val mode: @Composable (Modifier) -> Unit = { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !up && !flying) }
                ToolGrid(Modifier.fillMaxWidth(), false, aim, mode)
            }
        }
    ) { _ ->
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val area = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat()); val density = LocalDensity.current; val here = remember(area, density) { RocketPlan(area, density) }
            SideEffect { plan = here }
            val dark = Look.dark
            Canvas(Modifier.fillMaxSize().semantics { contentDescription = rocketWords(now, shownM) }) {
                val up = now.flying || flying
                rocketSkyDraw(here, dark, if (up) t else 0f, clock)
                val tNow = if (up || away.value > 0f) t else 0f
                val (tip, ang) = rocketGraph(here, tNow, shownM, up || away.value > 0f, now.cashed, ink)
                val bob = if (!up && now.rounds == first) sin(clock * 2.4f) * 3 * here.dp else 0f
                if (away.value < 1f) {
                    val k = away.value; val dir = Offset(kotlin.math.cos(ang), kotlin.math.sin(ang))
                    val at = tip + dir * (k * k * here.sky.width * .9f) + Offset(0f, bob)
                    rocketShip(at, (42 * here.dp).coerceAtMost(here.sky.height * .11f) * (1f - .5f * k), if (up || away.value > 0f) ang else -.9f, clock, up && away.value == 0f)
                }
                rocketPill(here, now, shownM, now.flying, away.value, ink)
                rocketHistory(here, now.history, ink)
            }
            SparkLayer(sparks, Modifier.fillMaxSize())
        }
    }

    LaunchedEffect(session) { if (RocketCash.reached(now) && !finished && now.rounds == first) { finished = true; store.recordVaultWin(game, now.chips, "${grouped(goal)} chips!", RocketCash.stars(now)) } }
}

private fun rocketShort(m: Int) = if (m % 100 == 0) "${m / 100}×" else "${m / 100}.${(m % 100 / 10)}×"

private fun rocketWords(s: RocketCashState, m: Int) = buildString {
    append("Rocket cash-out. ${s.chips} chips, bet ${s.bet}. ")
    if (s.target > 0) append("Auto cash-out at ${rocketShort(s.target)}. ")
    if (s.flying) append("Flying at ${RocketCash.label(m)}. ") else if (s.rounds > 0) append("Last rocket flew away at ${RocketCash.label(s.crash)}. ")
    if (s.cashed > 0) append("Cashed out at ${RocketCash.label(s.cashed)} for ${s.win}.")
}

// ==================== DRAWING ====================

private fun DrawScope.rocketSkyDraw(p: RocketPlan, dark: Boolean, t: Float, clock: Float) {
    val s = p.sky; val round = 22 * p.dp
    val colours = if (dark) listOf(Color(0xFF05061A), Color(0xFF14104A), Color(0xFF3A1A6A)) else listOf(Color(0xFF1A2A78), Color(0xFF4A3AA8), Color(0xFFB45AA8))
    drawRoundRect(Color.Black.copy(alpha = .2f), s.topLeft + Offset(0f, 4 * p.dp), s.size, CornerRadius(round))
    drawRoundRect(Brush.verticalGradient(colours, s.top, s.bottom), s.topLeft, s.size, CornerRadius(round))
    clipRect(s.left, s.top, s.right, s.bottom) {
        // Stars drift down as the rocket climbs; nearer ones faster.
        val climb = t * t * .006f + t * .05f
        for (st in RocketStars) {
            val y = ((st[1] + climb * st[3]) % 1f); val c = Offset(s.left + st[0] * s.width, s.top + y * s.height)
            val tw = .55f + .45f * sin(clock * (1.3f + st[3] * 2) + st[0] * 40)
            drawCircle(Color.White.copy(alpha = .35f + .55f * tw * st[3]), st[2] * p.dp, c)
        }
        // A ringed planet below, sinking away as the rocket climbs.
        val sink = (t * .035f).coerceAtMost(1.2f) * s.height
        val pc = Offset(s.left + s.width * .78f, s.bottom + s.height * .12f + sink); val pr = s.width * .32f
        drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFB27A), Color(0xFFE0507A), Color(0xFF5A1A6A)), pc - Offset(pr * .35f, pr * .45f), pr * 1.4f), pr, pc)
        drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFF9AC8).copy(alpha = .35f), Color.Transparent), pc, pr * 1.35f), pr * 1.35f, pc)
        rotate(-12f, pc) { drawOval(Color(0xFFFFE0B0).copy(alpha = .55f), Offset(pc.x - pr * 1.55f, pc.y - pr * .18f), Size(pr * 3.1f, pr * .36f), style = Stroke(pr * .05f)) }
        // A small moon high on the left.
        val mc = Offset(s.left + s.width * .14f, s.top + s.height * .2f + sink * .3f); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFF4F0FF), Color(0xFFB8B0E0)), mc - Offset(6 * p.dp, 6 * p.dp), 26 * p.dp), 15 * p.dp, mc)
    }
    drawRoundRect(Color.White.copy(alpha = .18f), s.topLeft, s.size, CornerRadius(round), style = Stroke(1.5f * p.dp))
}

/** The climb drawn as a glowing curve; returns where the rocket is and which way it points. */
private fun DrawScope.rocketGraph(p: RocketPlan, t: Float, m: Int, show: Boolean, cashed: Int, ink: TextMeasurer): Pair<Offset, Float> {
    val g = p.graph; val tMax = maxOf(10f, t * 1.2f); val mMax = maxOf(250, (m * 1.25f).toInt())
    fun x(tt: Float) = g.left + tt / tMax * g.width
    fun y(mm: Int) = g.bottom - (mm - 100f) / (mMax - 100f) * g.height
    // Guide lines at round numbers, labelled on a small dark tab.
    val step = listOf(50, 100, 200, 500, 1000, 2000, 5000, 10000, 20000).first { (mMax - 100) / it <= 4 }
    var mm = 100 + step
    while (mm < mMax) {
        val yy = y(mm); drawLine(Color.White.copy(alpha = .14f), Offset(g.left, yy), Offset(g.right, yy), p.dp, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6 * p.dp, 6 * p.dp)))
        val label = rocketShort(mm); val st = TextStyle(Color.White.copy(alpha = .75f), fontSize = (13 * p.dp / density).sp / fontScale, fontWeight = FontWeight.Bold)
        val lm = ink.measure(label, st); drawText(lm, topLeft = Offset(g.right + 4 * p.dp, yy - lm.size.height / 2f)); mm += step
    }
    if (!show) return Offset(x(0f) + 10 * p.dp, g.bottom - 6 * p.dp) to -1.1f
    val path = Path(); val n = 48
    for (i in 0..n) { val tt = t * i / n; val px = x(tt); val py = y(RocketCash.at(tt).coerceAtMost(m)); if (i == 0) path.moveTo(px, py) else path.lineTo(px, py) }
    val fill = Path().apply { addPath(path); lineTo(x(t), g.bottom); lineTo(x(0f), g.bottom); close() }
    val col = if (cashed > 0) RocketGreen else RocketGold
    drawPath(fill, Brush.verticalGradient(listOf(col.copy(alpha = .35f), Color.Transparent), y(m), g.bottom))
    drawPath(path, col.copy(alpha = .35f), style = Stroke(9 * p.dp, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(path, col, style = Stroke(3 * p.dp, cap = StrokeCap.Round, join = StrokeJoin.Round))
    if (cashed in 101..m) { val c = Offset(x(RocketCash.timeTo(cashed)), y(cashed)); drawCircle(Color.White, 6 * p.dp, c); drawCircle(RocketGreen, 4 * p.dp, c) }
    val tip = Offset(x(t), y(m)); val back = Offset(x((t - .3f).coerceAtLeast(0f)), y(RocketCash.at((t - .3f).coerceAtLeast(0f))))
    val ang = if (t < .05f) -1.1f else atan2(tip.y - back.y, tip.x - back.x).coerceIn(-1.45f, -.15f)
    return tip to ang
}

/** The rocket, pointing along [ang] (radians, screen), its flame flickering while [burning]. */
private fun DrawScope.rocketShip(c: Offset, len: Float, ang: Float, t: Float, burning: Boolean) {
    rotate(ang * 57.2958f + 90f, c) {
        val w = len * .38f; val top = c.y - len * .55f; val bot = c.y + len * .4f
        if (burning) {
            val fl = len * (.5f + .18f * sin(t * 40f) + .08f * sin(t * 23f))
            val flame = Path().apply { moveTo(c.x - w * .38f, bot); quadraticTo(c.x, bot + fl * 1.3f, c.x + w * .38f, bot); close() }
            drawPath(flame, Brush.verticalGradient(listOf(Color(0xFFFFF6C0), Color(0xFFFFA23A), Color(0x00FF4A2A)), bot, bot + fl * 1.2f))
            drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFC46A).copy(alpha = .5f), Color.Transparent), Offset(c.x, bot + fl * .3f), len * .5f), len * .5f, Offset(c.x, bot + fl * .3f))
        }
        // Fins.
        for (s in listOf(-1f, 1f)) { val fin = Path().apply { moveTo(c.x + s * w * .45f, c.y + len * .05f); lineTo(c.x + s * w * 1.05f, bot + len * .08f); lineTo(c.x + s * w * .45f, bot); close() }; drawPath(fin, Brush.verticalGradient(listOf(Color(0xFFFF6A7A), Color(0xFFB0142E)), c.y, bot)) }
        // The body: a silver capsule with a red nose.
        val body = Path().apply { moveTo(c.x, top); cubicTo(c.x + w * .75f, top + len * .2f, c.x + w * .55f, bot, c.x + w * .4f, bot); lineTo(c.x - w * .4f, bot); cubicTo(c.x - w * .55f, bot, c.x - w * .75f, top + len * .2f, c.x, top); close() }
        drawPath(body, Brush.horizontalGradient(listOf(Color(0xFF8A93A0), Color.White, Color(0xFFD8DEE8), Color(0xFF6A727E)), c.x - w * .6f, c.x + w * .6f))
        val nose = Path().apply { moveTo(c.x, top); cubicTo(c.x + w * .5f, top + len * .1f, c.x + w * .55f, top + len * .2f, c.x + w * .56f, top + len * .24f); lineTo(c.x - w * .56f, top + len * .24f); cubicTo(c.x - w * .55f, top + len * .2f, c.x - w * .5f, top + len * .1f, c.x, top); close() }
        drawPath(nose, Brush.horizontalGradient(listOf(Color(0xFFB0142E), Color(0xFFFF6A7A), Color(0xFF8A0A20)), c.x - w * .6f, c.x + w * .6f))
        val port = Offset(c.x, c.y - len * .05f); drawCircle(Color(0xFF3A4250), w * .3f, port); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFB8F0FF), Color(0xFF2A7AC8)), port - Offset(w * .08f, w * .08f), w * .3f), w * .22f, port)
        drawCircle(Color.White.copy(alpha = .8f), w * .06f, port - Offset(w * .08f, w * .08f))
        drawPath(body, Color(0xFF3A4250).copy(alpha = .5f), style = Stroke(len * .02f))
    }
}

/** The big readout: the multiplier now, what cashing out would pay, and how the round ended. */
private fun DrawScope.rocketPill(p: RocketPlan, s: RocketCashState, m: Int, up: Boolean, away: Float, ink: TextMeasurer) {
    val b = p.pill; val round = 20 * p.dp
    val gone = !up && s.rounds > 0
    val edge = when { s.cashed > 0 -> RocketGreen; gone -> RocketRed; else -> Color.White.copy(alpha = .4f) }
    drawRoundRect(Color.Black.copy(alpha = .25f), b.topLeft + Offset(0f, 3 * p.dp), b.size, CornerRadius(round))
    drawRoundRect(Color(0xE60A0A24), b.topLeft, b.size, CornerRadius(round))
    drawRoundRect(edge, b.topLeft, b.size, CornerRadius(round), style = Stroke(2 * p.dp))
    val big = if (s.rounds == 0 && !up) "Ready" else RocketCash.label(if (up) m else s.crash)
    val bigCol = when { s.cashed > 0 && !up -> RocketGreen; gone -> RocketRed; s.cashed > 0 -> RocketGreen; else -> Color.White }
    val cap = (b.height * .42f).coerceAtMost(44 * p.dp)
    val bm = ink.measure(big, TextStyle(bigCol, fontSize = (cap / density).sp / fontScale, fontWeight = FontWeight.Black))
    val k = minOf(1f, b.width * .9f / bm.size.width); val bc = Offset(b.center.x, b.top + b.height * .4f)
    withTransform({ scale(k, k, bc) }) { drawText(bm, topLeft = bc - Offset(bm.size.width / 2f, bm.size.height / 2f)) }
    val small = when {
        s.rounds == 0 && !up -> "Launch, then cash out in time"
        up && s.cashed == 0 -> "Cash out now for ${grouped(s.staked * m / 100)}"
        up -> "Cashed out at ${RocketCash.label(s.cashed)}: +${grouped(s.win)}"
        s.cashed > 0 -> "Flew away · you took ${grouped(s.win)}"
        else -> "Flew away"
    }
    val sm = ink.measure(small, TextStyle(Color.White.copy(alpha = .85f), fontSize = (14 * p.dp / density).sp / fontScale, fontWeight = FontWeight.Bold))
    val k2 = minOf(1f, b.width * .92f / sm.size.width); val sc = Offset(b.center.x, b.top + b.height * .8f)
    withTransform({ scale(k2, k2, sc) }) { drawText(sm, topLeft = sc - Offset(sm.size.width / 2f, sm.size.height / 2f)) }
}

/** Where the last rockets flew away, newest on the right. */
private fun DrawScope.rocketHistory(p: RocketPlan, history: List<Int>, ink: TextMeasurer) {
    val h = p.history; val w = 58 * p.dp; val gap = 6 * p.dp; val fit = ((h.width + gap) / (w + gap)).toInt()
    val list = history.takeLast(fit)
    if (list.isEmpty()) {
        drawRoundRect(Look.Cream, h.topLeft, h.size, CornerRadius(h.height / 2))
        val m = ink.measure("Past flights show here", TextStyle(Look.Ink, fontSize = (14 * p.dp / density).sp / fontScale, fontWeight = FontWeight.Bold))
        drawText(m, topLeft = h.center - Offset(m.size.width / 2f, m.size.height / 2f)); return
    }
    var x = h.right - list.size * (w + gap) + gap
    for (c in list) {
        val r = Rect(x, h.top, x + w, h.bottom); val col = when { c >= 1000 -> RocketGold; c >= 200 -> RocketGreen; else -> Color(0xFFFF8A9A) }
        drawRoundRect(Color(0xFF14123A), r.topLeft, r.size, CornerRadius(r.height / 2)); drawRoundRect(col, r.topLeft, r.size, CornerRadius(r.height / 2), style = Stroke(1.5f * p.dp))
        val label = if (c >= 10000) "${c / 100}×" else RocketCash.label(c)
        val m = ink.measure(label, TextStyle(col, fontSize = (14 * p.dp / density).sp / fontScale, fontWeight = FontWeight.Black))
        val k = minOf(1f, w * .88f / m.size.width)
        withTransform({ scale(k, k, r.center) }) { drawText(m, topLeft = r.center - Offset(m.size.width / 2f, m.size.height / 2f)) }
        x += w + gap
    }
}

// ==================== GUIDE AND COVER ====================

private fun rocketEase(t: Float, a: Float, b: Float): Float { val u = ((t - a) / (b - a)).coerceIn(0f, 1f); return u * u * (3 - 2 * u) }

/** A small sky for the guide and the cover: the climb up to [t] seconds, cashed at [cashed], gone after [away]. */
private fun DrawScope.rocketMini(t: Float, crash: Int, cashed: Int, away: Float, clock: Float, ink: TextMeasurer) {
    val p = RocketPlan(Size(size.width, size.height + 46 * density), this)
    val lift = 44 * density
    withTransform({ translate(0f, -lift) }) {
        rocketSkyDraw(p, false, t, clock)
        val m = RocketCash.at(t).coerceAtMost(crash)
        val (tip, ang) = rocketGraph(p, t, m, true, if (cashed in 100..m) cashed else 0, ink)
        if (away < 1f) rocketShip(tip + Offset(kotlin.math.cos(ang), kotlin.math.sin(ang)) * (away * away * p.sky.width), 30 * density * (1 - .5f * away), ang, clock, away == 0f)
        val s = RocketCash.new(1, false, 1).copy(rounds = 1, flying = away == 0f, crash = crash, at = m, cashed = if (cashed in 100..m) cashed else 0, staked = 50, win = if (cashed in 100..m) 50 * cashed / 100 else 0)
        rocketPill(p, s, m, away == 0f, away, ink)
    }
}

internal val RocketCashGuide = listOf(
    GuidePage("Launch the rocket", "Choose your bet and tap Launch. The multiplier climbs as the rocket flies.", 3.6f) { t, ink -> rocketMini(t * 2.2f, 100_000, 0, 0f, t, ink) },
    GuidePage("Cash out in time", "Tap Cash out to take your bet times the multiplier. Wait too long and it flies away with it.", 4f) { t, ink ->
        val crashAt = RocketCash.at(5.2f); rocketMini(minOf(t * 2f, 5.2f), crashAt, if (t > 1.6f) RocketCash.at(3.2f) else 0, rocketEase(t, 2.6f, 3.2f), t, ink)
        if (t in 1.1f..1.8f) drawFinger(Offset(size.width * .5f, size.height * .3f), size.minDimension * .15f, 1f - rocketEase(t, 1.6f, 1.8f), pressed = t > 1.5f)
    },
    GuidePage("Set an auto cash-out", "Pick a target and it cashes out for you the moment the rocket gets there.", 3.4f) { t, ink -> rocketMini(minOf(t * 2f, 6f), RocketCash.at(6f), 200, if (t > 3f) rocketEase(t, 3f, 3.4f) else 0f, t, ink) },
    GuidePage("Fair every flight", "Where it flies away is chosen at launch. Over time it pays back 97 of every 100 chips.", 3.4f) { t, ink ->
        val u = size.minDimension
        for (i in 0..5) { val k = rocketEase(t, .2f + i * .2f, .6f + i * .2f); drawChipPile(Offset(size.width * (.2f + (i % 3) * .3f), size.height * (.58f + (i / 3) * .22f) - (1f - k) * u * .2f), u * .07f, listOf(50, 25, 100, 10, 50, 25)[i], ink, 3 + i % 3) }
        chanceSign("97 in 100", Offset(size.width / 2, size.height * .24f), u * .13f, ink, Brush.verticalGradient(listOf(Color(0xFFFFFBE0), Color(0xFFFFB02E))), Color(0xFF6CF2A0))
    }
)

/** The cover: the rocket climbing over the ringed planet, cashed out in green. */
internal fun DrawScope.rocketCashCover(ink: TextMeasurer) = rocketMini(6.4f, 100_000, 250, 0f, .3f, ink)
