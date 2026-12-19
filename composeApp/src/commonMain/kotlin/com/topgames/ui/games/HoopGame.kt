package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

private const val PIf = PI.toFloat()
private val HoopOrange = Color(0xFFE8742A)
private val HoopWords = listOf("Nothing but net", "Hoop Shot", "City finals", "Shoot your shot", "Swish city", "Game night")

/** What is moving now. Not saved: the state already holds the result. */
private class HoopScene(var s: HoopState) {
    val cam = SportCamera(); val man = CameraMan(V3(0f, 1.6f, -1.3f), V3(0f, 2.4f, 4f), 1.4f); var home = true
    var clock = 0f; var flight: HoopFlight? = null; var t = 0f; var swish = -9f; var swishAt = V3.Zero; var joy = 0f; var joyGoal = 0f
    var shout = ""; var shoutAt = -9f; var shoutColour = Color.White; var finger: List<Offset> = emptyList(); var preview: List<V3> = emptyList()
    var held = 0f; var spin = 0f; val trail = ArrayList<V3>(); var heard = 0
    /** The hoop's own clock (it swings by it) and the seconds left in the round. */
    var time = s.time; var left = s.left
    fun yell(text: String, col: Color) { shout = text; shoutAt = clock; shoutColour = col }
    fun ball(): V3 { val f = flight ?: return V3(0f, Hoop.HAND - .06f * (1f - held) + .015f * sin(clock * 2.2f), 0f); val i = (t / Hoop.DT).toInt(); return if (i < f.samples.size) f.samples[i.coerceAtLeast(0)] else f.samples.last() }
}

@Composable
internal fun HoopGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { HoopCourt(game, state, store, endless) }
}

@Composable
private fun HoopCourt(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<HoopState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && !it.over }
    var now by remember(session) { mutableStateOf(saved ?: HoopState(level, if (state.dailyModeActive) currentEpochDay().toInt() else Random.nextInt(1, 1_000_000), endless)) }
    var finished by remember(session) { mutableStateOf(false) }
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer(); val sparks = remember(session) { Sparks() }
    var shown by remember(session) { mutableStateOf(now) }
    val scene = remember(session) { HoopScene(now) }; val clock = remember(session) { SportClock() }
    // The clock runs in the picture; it is written into the state with every throw and when you leave.
    var secs by remember(session) { mutableStateOf(kotlin.math.ceil(now.left).toInt()) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now.copy(left = scene.left, time = scene.time) }
    val arena = remember(session) { Arena(boxBays(15f, -9f, 22f), listOf(V3(-18f, 0f, 24f), V3(18f, 0f, 24f), V3(-18f, 0f, -12f), V3(18f, 0f, -12f)), listOf(HoopOrange, Color(0xFF2F5BD8)), HoopWords, ink, 26f) }
    var started by remember(session) { mutableStateOf(now.shots > 0 || endless) }
    var note by remember(session) { mutableStateOf(if (now.shots == 0) "Swipe the ball up into the hoop" else "") }
    var cheer by remember(session) { mutableStateOf<String?>(null) }
    val helps = !endless && level <= 3

    fun end() {
        if (finished || endless) return; finished = true; val s = now.copy(left = 0f, over = true); now = s; shown = s
        scope.launch { store.playClip("ref_whistle.wav", gain = .45f); delay(700)
            if (s.score >= s.goal) { cheer = "Time! ${s.score} points"; store.playEffect(FoleyEffect.SUGAR_WIN); for (i in 0..5) sparks.burst(Offset(200f + i * 90f, 420f), listOf(HoopOrange, Color(0xFFFFD34D), Color.White)[i % 3], 70f, 12); delay(500); store.recordVaultWin(game, 100 + s.score * 4 + level * 10, "${s.score} points!", Hoop.stars(s)) }
            else store.recordVaultLoss(game, "Time is up", "${s.score} of ${s.goal} points. Swish shots count three") }
    }

    fun throwIt(th: HoopThrow) {
        val c = scene; if (c.flight != null || finished) return
        val f = Hoop.fly(now, th, c.time); c.flight = f; c.t = 0f; c.trail.clear(); c.heard = 0; c.preview = emptyList()
        val before = now; now = Hoop.after(now, f).copy(left = c.left, time = c.time); started = true; note = ""
        store.playClip("dart_throw.wav", -7, .55f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        scope.launch {
            val land = (if (f.made >= 0) f.made else (f.samples.size * .55f).toInt()) * Hoop.DT
            delay((land * 1000).toLong() + 40)
            val pts = Hoop.points(before, f.end)
            when (f.end) {
                HoopEnd.SWISH -> { c.yell(if (before.fire) "+$pts" else "Swish!", Color(0xFFFFD34D)); c.joyGoal = 1f }
                HoopEnd.IN, HoopEnd.BANK -> { c.yell("+$pts", Color(0xFF8CF0B0)); c.joyGoal = .7f }
                HoopEnd.RIM_OUT -> { c.yell("So close", Color(0xFFFF9C8C)); c.joyGoal = .15f; store.playClip("crowd_ooh.wav", gain = .5f) }
                HoopEnd.MISS -> { c.joyGoal = 0f }
            }
            shown = now
            if (f.made >= 0) { store.playClip("crowd_cheer.wav", gain = if (f.end == HoopEnd.SWISH) .55f else .35f); haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
            if (now.fire && !before.fire) { cheer = "On fire!"; store.playClip("hoop_fire.wav", gain = .6f); scope.launch { delay(1100); cheer = null } }
            else if (before.fire && f.made < 0) note = "The fire is out"
            if (endless && f.made < 0 && before.score > 0) note = "Run over at ${before.score}. Best ${now.best}"
            if (endless) store.updateVaultBestScore(game, now.best)
            delay(((f.samples.size * Hoop.DT - land).coerceAtLeast(.25f) * 1000 * .6f).toLong().coerceAtMost(900))
            c.flight = null; c.held = 0f; c.joyGoal = 0f; c.home = true
            if (!endless && c.left <= 0f) end()
        }
    }

    SportLoop(clock, true) { dt ->
        val c = scene; c.clock += dt; c.joy += (c.joyGoal - c.joy) * dt * 3f; c.held = (c.held + dt * 3f).coerceAtMost(1f)
        c.time += dt
        if (started && !finished && !endless) { c.left = (c.left - dt).coerceAtLeast(0f); val k = kotlin.math.ceil(c.left).toInt(); if (k != secs) secs = k; if (c.left <= 0f && c.flight == null) end() }
        val f = c.flight
        if (f != null) {
            c.t += dt; c.spin += dt * 9f; val i = (c.t / Hoop.DT).toInt()
            while (c.heard < i) { c.heard++; val k = c.heard
                if (k in f.rimHits) { store.playClip("hoop_rim.wav", 0, .7f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                if (k in f.boardHits) store.playClip("hoop_board.wav", 0, .7f)
                if (k == f.netAt) { c.swish = c.clock; c.swishAt = Hoop.rim(c.s, f.start + k * Hoop.DT); store.playClip("hoop_swish.wav", gain = if (f.end == HoopEnd.SWISH) .9f else .6f) }
                if (k > 2 && k < f.samples.size && f.samples[k - 1].y > Hoop.BALL + .002f && f.samples[k].y <= Hoop.BALL + .002f) store.playClip("hoop_bounce.wav", 0, (abs(f.samples[k - 2].y - f.samples[k].y) * 40f).coerceIn(.15f, .8f))
            }
            val b = c.ball(); if (c.trail.isEmpty() || (c.trail.last() - b).length > .10f) { c.trail += b; if (c.trail.size > 18) c.trail.removeAt(0) }
        } else if (c.trail.isNotEmpty()) c.trail.removeAt(0)
        if (c.flight == null) c.s = now; filmHoop(c, dt)
    }

    SportTable(
        top = { m, _ ->
            val s = shown
            if (endless) GoalCard(m, "Endless  ·  A miss ends the run", "Run ${s.score}", badge = "${s.best}", badgeLabel = "best", middle = { HoopFlames(s.streak) })
            else GoalCard(m, "Level ${s.level}  ·  ${s.goal} to win", "${s.score} of ${s.goal}", progress = s.score / s.goal.toFloat(), badge = "$secs", badgeLabel = if (started) "seconds" else "ready", low = started && secs < 8)
        },
        tools = { m, wide -> ToolGrid(m, wide, { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !finished && scene.flight == null) }) }, slim = .56f, broad = 1.40f
    ) { _ ->
        Box(Modifier.fillMaxSize().sportFrame()) {
            Canvas(Modifier.fillMaxSize().semantics { contentDescription = "Basketball hoop. ${shown.score} points. Swipe up to throw" }.pointerInput(session) {
                awaitEachGesture {
                    val down = awaitFirstDown(); down.consume(); val c = scene; if (c.flight != null || finished) return@awaitEachGesture
                    val p = down.position; val path = ArrayList<Offset>(); path += p
                    while (true) {
                        val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break; ch.consume(); if ((ch.position - path.last()).getDistance() > 2.dp.toPx()) path += ch.position; c.finger = path.toList()
                        if (helps) c.preview = hoopThrowFrom(c, p, ch.position, size.height.toFloat(), level)?.let { th -> Hoop.fly(now, th, c.time).samples.let { all -> all.take((all.size * .42f).toInt()).filterIndexed { i, _ -> i % 9 == 0 } } } ?: emptyList()
                        if (!ch.pressed) break
                    }
                    c.finger = emptyList(); c.preview = emptyList(); val e = path.last()
                    val th = hoopThrowFrom(c, p, e, size.height.toFloat(), level)
                    if (th != null) throwIt(th) else if ((e - p).getDistance() > 8.dp.toPx() || path.size == 1) note = "Swipe up, towards the hoop"
                }
            }) {
                clock.frame; val c = scene; if (c.home) { c.home = false; val (e, t, z) = hoopView(c, size); c.man.jump(e, t, z) }; c.man.set(c.cam, size)
                drawHoopCourt(c, arena, size)
                if (c.preview.size > 1) for ((i, q) in c.preview.withIndex()) drawCircle(Color.White.copy(alpha = .55f * (1f - i / c.preview.size.toFloat())), max(3.dp.toPx(), c.cam.scale(q) * .025f), c.cam.at(q))
                if (c.finger.size > 1) { val f = c.finger; for (i in 1 until f.size) drawLine(Color.White.copy(alpha = .20f + .5f * i / f.size), f[i - 1], f[i], (3f + 6f * i / f.size).dp.toPx(), StrokeCap.Round) }
                drawShout(ink, c.shout, c.clock - c.shoutAt, Offset(size.width / 2, size.height * .17f), min(size.width * .16f, size.height * .11f), c.shoutColour)
            }
            SparkLayer(sparks, Modifier.fillMaxSize()); Cheer(cheer); if (cheer == null) NotePill(note, Alignment.BottomCenter)
        }
    }
}

/** A row of small flames: three in a row lights the ball. */
@Composable
private fun HoopFlames(streak: Int) = Canvas(Modifier.fillMaxWidth().height(16.dp)) {
    val r = size.height * .45f
    for (i in 0 until 3) { val c = Offset(r + i * r * 2.6f, size.height / 2); val lit = streak > i; if (lit) drawFlame(c, r, 1f) else drawCircle(Look.InkSoft.copy(alpha = .3f), r * .7f, c, style = Stroke(1.5.dp.toPx())) }
}
private fun DrawScope.drawFlame(c: Offset, r: Float, k: Float) {
    val p = Path().apply { moveTo(c.x, c.y - r * 1.25f); cubicTo(c.x + r * .9f, c.y - r * .3f, c.x + r * .95f, c.y + r * .9f, c.x, c.y + r); cubicTo(c.x - r * .95f, c.y + r * .9f, c.x - r * .9f, c.y - r * .3f, c.x, c.y - r * 1.25f); close() }
    drawPath(p, Brush.verticalGradient(listOf(Color(0xFFFFE07A), Color(0xFFFF7A1A), Color(0xFFD8321E)), c.y - r * 1.2f, c.y + r), alpha = k)
    drawCircle(Color(0xFFFFF4C4).copy(alpha = .9f * k), r * .35f, c + Offset(0f, r * .35f))
}

/** Reads a swipe: its direction says where across, its length how hard. Null when it was not a throw. */
private fun hoopThrowFrom(c: HoopScene, a: Offset, b: Offset, high: Float, level: Int): HoopThrow? {
    val dy = a.y - b.y; if (dy < high * .06f) return null
    val base = Hoop.base(c.s)
    val ballAt = c.cam.at(V3(0f, Hoop.HAND, 0f)); val rimAt = c.cam.at(base); val reach = (ballAt.y - rimAt.y).coerceAtLeast(10f)
    val x = ballAt.x + (b.x - a.x) / dy * reach; var aim = (x - rimAt.x) / c.cam.scale(base)
    val now = Hoop.rim(c.s, c.time + Hoop.airTime(c.s)).x - base.x; val snap = if (c.s.endless) .09f else (.16f - .005f * level).coerceAtLeast(.08f)
    if (abs(aim - now) < snap) aim = now + (aim - now) * .35f
    val len = dy / high; var power = 1f + (len - .30f) * .6f; val tol = if (c.s.endless) .05f else (.10f - .003f * level).coerceAtLeast(.05f)
    if (abs(power - 1f) < tol) power = 1f + (power - 1f) * .2f
    return HoopThrow(aim, power.coerceIn(.62f, 1.4f))
}

private fun hoopView(c: HoopScene, size: Size): Triple<V3, V3, Float> {
    val base = Hoop.base(c.s); val d = base.flat; val dir = V3(base.x / d, 0f, base.z / d)
    val eye = V3(-dir.x * 1.25f, 1.62f, -dir.z * 1.25f); val up = atan2(Hoop.RIM_Y + 1.45f - eye.y, d + 1.25f); val low = atan2(eye.y - Hoop.HAND + .3f, 1.25f)
    val mid = (up - low) / 2; val look = eye + V3(dir.x * cos(mid), sin(mid), dir.z * cos(mid)); val shape = size.width / size.height
    val zoom = (.5f / kotlin.math.tan((up + low) / 2 + .06f)).coerceIn(.7f, 2.6f) * (if (shape > 1f) 1f else 1f)
    return Triple(eye, look, zoom)
}

private fun V3.flat3() = V3(x, 0f, z)
private fun filmHoop(c: HoopScene, dt: Float) {
    val (e, t, z) = hoopView(c, Size(c.cam.w, c.cam.h)); val f = c.flight
    if (f == null) { c.man.follow(e, t, z, dt, 3.5f); return }
    val b = c.ball(); val k = glide(c.t, .05f, .5f); c.man.follow(e + V3(0f, .25f * k, .3f * k), t + V3(0f, .25f * k + (b.y - 4.2f).coerceAtLeast(0f) * .45f * k, 0f) + (b - t).flat3() * (.10f * k), z * (1f - .04f * k), dt, 3f)
}

// ==================== DRAWING ====================

private val hoopPath = Path()
private fun DrawScope.drawHoopCourt(c: HoopScene, arena: Arena, size: Size) {
    val cam = c.cam; arena.draw(this, cam, c.clock, c.joy)
    val base = Hoop.base(c.s); val bx = base.x; val bz = base.z; val line = bz + 1.575f
    val hz = cam.horizon.coerceIn(-10f, size.height)
    // Hardwood: long maple boards running towards the hoop, lit by the lamps, with the key painted in.
    cam.ground(listOf(V3(-15f, 0f, -9f), V3(15f, 0f, -9f), V3(15f, 0f, 22f), V3(-15f, 0f, 22f)), hoopPath)?.let { drawPath(it, Brush.verticalGradient(listOf(Color(0xFF8A5A2E), Color(0xFFC98E52), Color(0xFFDDA766)), hz, size.height)) }
    for (i in -14..13) { val x = i * 1.0f + bx % 1f; cam.ground(listOf(V3(x, 0f, -9f), V3(x + .5f, 0f, -9f), V3(x + .5f, 0f, 22f), V3(x, 0f, 22f)), hoopPath)?.let { drawPath(it, Color(0xFFFFE2B0).copy(alpha = if (i % 3 == 0) .07f else .03f)) } }
    for (i in -28..28) { val x = i * .5f + bx % 1f; cam.line(this, V3(x, 0f, -8f), V3(x, 0f, line + 1.2f), .006f, Color(0xFF5A3518).copy(alpha = .25f)) }
    cam.ground(listOf(V3(bx - 2.45f, 0f, line - 5.8f), V3(bx + 2.45f, 0f, line - 5.8f), V3(bx + 2.45f, 0f, line), V3(bx - 2.45f, 0f, line)), hoopPath)?.let { drawPath(it, Color(0xFF1E4FB8).copy(alpha = .78f)) }
    // Lamps mirrored in the varnish.
    for (lx in listOf(-6f, 0f, 6f)) { val o = cam.at(V3(bx + lx, 0f, bz - 2f)); val r = cam.scale(V3(bx + lx, 0f, bz - 2f)) * 2.4f; if (r > 2f) drawOval(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White.copy(alpha = .22f), Color.Transparent), o, r), o - Offset(r, r * .45f), Size(r * 2, r * .9f)) }
    val white = Color.White.copy(alpha = .92f); fun l(x0: Float, z0: Float, x1: Float, z1: Float) { val n = 8; for (i in 0 until n) cam.line(this, V3(x0 + (x1 - x0) * i / n, 0f, z0 + (z1 - z0) * i / n), V3(x0 + (x1 - x0) * (i + 1) / n, 0f, z0 + (z1 - z0) * (i + 1) / n), .05f, white) }
    l(bx - 15f, line, bx + 15f, line); l(bx - 2.45f, line, bx - 2.45f, line - 5.8f); l(bx + 2.45f, line, bx + 2.45f, line - 5.8f); l(bx - 2.45f, line - 5.8f, bx + 2.45f, line - 5.8f)
    var last: V3? = null; for (i in 0..48) { val a = -PIf / 2 + PIf * i / 48f; val p = V3(bx + sin(a) * 1.8f, 0f, line - 5.8f - cos(a) * 1.8f); if (last != null) cam.line(this, last, p, .05f, white); last = p }
    last = null; for (i in 0..80) { val a = -1.37f + 2.74f * i / 80f; val p = V3(bx + sin(a) * 6.75f, 0f, bz - cos(a) * 6.75f); if (last != null) cam.line(this, last, p, .05f, white); last = p }
    l(bx - 6.6f, line, bx - 6.6f, bz - 1.3f); l(bx + 6.6f, line, bx + 6.6f, bz - 1.3f)
    // Where you stand.
    cam.ground(List(24) { val a = it * 2 * PIf / 24; V3(sin(a) * .45f, 0f, cos(a) * .45f * .8f) }, hoopPath)?.let { drawPath(it, Color.White.copy(alpha = .10f)) }
    drawHoopAndBall(c)
}

private fun DrawScope.drawHoopAndBall(c: HoopScene) {
    val cam = c.cam; val f = c.flight; val rim = Hoop.rim(c.s, if (f != null) f.start + c.t else c.time); val b = c.ball(); val boardZ = rim.z + Hoop.BACK
    // The stand behind the board: a padded post and an arm.
    val post = V3(rim.x, 0f, boardZ + 1.25f)
    cam.ground(List(16) { val a = it * 2 * PIf / 16; post + V3(sin(a) * .5f, 0f, cos(a) * .35f) }, hoopPath)?.let { drawPath(it, Color.Black.copy(alpha = .25f)) }
    cam.line(this, post, post.copy(y = 3.4f), .22f, Color(0xFF1B2438)); cam.line(this, post + V3(-.06f, 0f, -.08f), post.copy(y = 3.4f) + V3(-.06f, 0f, -.08f), .07f, Color(0xFF3B4A6E))
    cam.line(this, post.copy(y = 1.9f), post.copy(y = 0f), .34f, Color(0xFF1E4FB8)); cam.line(this, post.copy(y = 3.4f), V3(rim.x, 3.4f, boardZ + .05f), .16f, Color(0xFF1B2438))
    // The glass board with its white frame and the small square above the rim.
    val bw = Hoop.BOARD_W / 2; val lo = Hoop.BOARD_LOW; val hi = Hoop.BOARD_HIGH
    fun quad(x0: Float, y0: Float, x1: Float, y1: Float, z: Float) = listOf(V3(rim.x + x0, y0, z), V3(rim.x + x1, y0, z), V3(rim.x + x1, y1, z), V3(rim.x + x0, y1, z))
    cam.ground(quad(-bw, lo, bw, hi, boardZ), hoopPath)?.let { drawPath(it, Brush.linearGradient(listOf(Color(0xFFDDEBFF).copy(alpha = .40f), Color(0xFF9EB8E8).copy(alpha = .22f), Color(0xFFFFFFFF).copy(alpha = .34f)), cam.at(V3(rim.x - bw, hi, boardZ)), cam.at(V3(rim.x + bw, lo, boardZ)))) }
    val frame = Color.White; for ((a, bb) in listOf(V3(-bw, lo, 0f) to V3(bw, lo, 0f), V3(bw, lo, 0f) to V3(bw, hi, 0f), V3(bw, hi, 0f) to V3(-bw, hi, 0f), V3(-bw, hi, 0f) to V3(-bw, lo, 0f))) cam.line(this, V3(rim.x + a.x, a.y, boardZ), V3(rim.x + bb.x, bb.y, boardZ), .05f, frame, StrokeCap.Round)
    for ((a, bb) in listOf(V3(-.295f, 3.05f, 0f) to V3(.295f, 3.05f, 0f), V3(.295f, 3.05f, 0f) to V3(.295f, 3.50f, 0f), V3(.295f, 3.50f, 0f) to V3(-.295f, 3.50f, 0f), V3(-.295f, 3.50f, 0f) to V3(-.295f, 3.05f, 0f))) cam.line(this, V3(rim.x + a.x, a.y, boardZ - .005f), V3(rim.x + bb.x, bb.y, boardZ - .005f), .04f, Color(0xFFFF6A3D), StrokeCap.Round)
    cam.line(this, V3(rim.x, 3.0f, boardZ), V3(rim.x, 3.0f, rim.z + Hoop.RIM_R), .05f, Color(0xFFB8480F))
    // Rim and net in two halves, so the ball can pass between them.
    val since = c.clock - c.swish; val wave = if (since in 0f..1.2f) exp(-since * 3.2f) else 0f
    fun ring(k: Float, depth: Float, i: Int, n: Int): V3 { val a = i * 2 * PIf / n; val r = Hoop.RIM_R * (1f - .38f * k) * (1f + .25f * wave * sin(since * 16f - k * 3f) * k); val sway = wave * .10f * k * sin(since * 11f); return V3(rim.x + sin(a) * r, Hoop.RIM_Y - depth - wave * .08f * k * k, rim.z + cos(a) * r + sway) }
    val n = 16; val rows = 5
    fun net(front: Boolean) {
        val col = Color.White.copy(alpha = .88f); val w = max(1f, cam.scale(rim) * .006f)
        for (j in 0 until rows) { val k0 = j / rows.toFloat(); val k1 = (j + 1) / rows.toFloat(); for (i in 0 until n) {
            val p = ring(k0, .42f * k0, i, n); val q = ring(k1, .42f * k1, i + (if (j % 2 == 0) 1 else -1), n)
            val near = (p.z + q.z) / 2 < rim.z; if (near != front) continue
            drawLine(col, cam.at(p), cam.at(q), w); val q2 = ring(k1, .42f * k1, i - (if (j % 2 == 0) 1 else -1) + 0, n); drawLine(col.copy(alpha = .7f), cam.at(p), cam.at(q2), w)
        } }
    }
    fun rimHalf(front: Boolean) { var last: Offset? = null; for (i in 0..32) { val a = i * 2 * PIf / 32; val p = V3(rim.x + sin(a) * Hoop.RIM_R, Hoop.RIM_Y, rim.z + cos(a) * Hoop.RIM_R); val near = cos(a) < 0f; val o = cam.at(p); if (near == front && last != null) { val w = cam.scale(p) * Hoop.TUBE * 2.6f; drawLine(Color(0xFF9A3A0C), last, o, w * 1.25f, StrokeCap.Round); drawLine(Color(0xFFF26A1F), last, o, w, StrokeCap.Round); drawLine(Color(0xFFFFB37A), last + Offset(0f, -w * .25f), o + Offset(0f, -w * .25f), w * .3f, StrokeCap.Round) }; last = if (near == front) o else null } }
    val inside = kotlin.math.hypot(b.x - rim.x, b.z - rim.z) < Hoop.RIM_R + Hoop.BALL && b.y > Hoop.RIM_Y - .55f && b.y < Hoop.RIM_Y + .35f
    val behind = cam.far(b) > cam.far(rim) + Hoop.RIM_R && !inside
    if (behind) drawHoopBall(c, b)
    net(false); rimHalf(false)
    if (inside) drawHoopBall(c, b)
    net(true); rimHalf(true)
    if (!behind && !inside) drawHoopBall(c, b)
}

private fun DrawScope.drawHoopBall(c: HoopScene, b: V3) {
    val cam = c.cam; if (!cam.sees(b, .35f)) return
    val g = cam.at(b.copy(y = 0f)); val gs = cam.scale(b.copy(y = 0f)); val lift = b.y; drawOval(Color.Black.copy(alpha = (.38f / (1f + lift * .6f))), g - Offset(gs * .16f, gs * .05f), Size(gs * .32f, gs * .10f))
    if (c.s.fire || c.flight != null && c.s.streak >= 3) { val n = c.trail.size; for (i in 0 until n) { val q = c.trail[i]; val k = i / n.toFloat(); val r = cam.scale(q) * Hoop.BALL * (.5f + .7f * k); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFE07A).copy(alpha = .7f * k), Color(0xFFFF5A1A).copy(alpha = .35f * k), Color.Transparent), cam.at(q), r * 1.4f), r * 1.4f, cam.at(q), blendMode = BlendMode.Plus) } }
    else { val n = c.trail.size; for (i in 0 until n) { val q = c.trail[i]; val k = i / n.toFloat(); drawCircle(Color.White.copy(alpha = .10f * k), cam.scale(q) * Hoop.BALL * (.4f + .5f * k), cam.at(q)) } }
    drawBasketball(cam.at(b), cam.scale(b) * Hoop.BALL, c.spin)
    if (c.s.fire && c.flight == null) { val o = cam.at(b); val r = cam.scale(b) * Hoop.BALL; for (i in 0 until 6) { val a = c.clock * 3f + i; drawFlame(o + Offset(sin(a) * r * .6f, -r * (.9f + .2f * sin(c.clock * 7f + i))), r * .32f, .65f) } }
}

/** An orange ball with its black seams, turning backwards as it flies. */
internal fun DrawScope.drawBasketball(c: Offset, r: Float, spin: Float) {
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(0f to Color(0xFFFFB066), .45f to Color(0xFFE8742A), 1f to Color(0xFF8A3A10), center = c - Offset(r * .35f, r * .42f), radius = r * 1.6f), r, c)
    val cs = cos(spin); val sn = sin(spin); val w = max(1f, r * .045f); val seam = Color(0xFF2A1408)
    fun put(x: Float, y: Float, z: Float): Pair<Offset, Float> { val y2 = y * cs - z * sn; val z2 = y * sn + z * cs; return Offset(c.x + x * r, c.y - y2 * r) to z2 }
    fun curve(f: (Float) -> V3) { var last: Offset? = null; for (i in 0..40) { val v = f(i / 40f * 2 * PIf); val (o, z) = put(v.x, v.y, v.z); if (z > -.05f) { last?.let { drawLine(seam, it, o, w, StrokeCap.Round) }; last = o } else last = null } }
    curve { a -> V3(0f, sin(a), cos(a)) }; curve { a -> V3(sin(a), 0f, cos(a)) }
    val k = .62f; val q = sqrt(1 - k * k); for (s in listOf(-1f, 1f)) curve { a -> V3(s * k, sin(a) * q, cos(a) * q) }
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(0f to Color.White.copy(alpha = .30f), .4f to Color.Transparent, 1f to Color.Black.copy(alpha = .25f), center = c - Offset(r * .38f, r * .45f), radius = r * 1.5f), r, c)
}

// ==================== HOW TO PLAY AND COVER ====================

private fun DrawScope.guideCourt(cam: SportCamera) {
    val hz = cam.horizon.coerceIn(0f, size.height); drawRect(Brush.verticalGradient(listOf(Color(0xFF0A1130), Color(0xFF26407E)), 0f, hz.coerceAtLeast(1f)), size = Size(size.width, hz + 1f))
    val rows = 6; val top = hz - size.height * .26f; val rh = (hz - top) / rows; val n = 30
    for (r in 0 until rows) for (i in 0..n) drawCircle(listOf(HoopOrange, Color(0xFF2F5BD8), Color(0xFFE8E4DA), Color(0xFFF0B63C))[(i * 7 + r * 3) % 4].lit(-.40f + .04f * r), rh * .48f, Offset(size.width * (i + (r % 2) * .5f) / n, top + r * rh + rh * .5f))
    cam.ground(listOf(V3(-9f, 0f, -3f), V3(9f, 0f, -3f), V3(9f, 0f, 14f), V3(-9f, 0f, 14f)), hoopPath)?.let { drawPath(it, Brush.verticalGradient(listOf(Color(0xFF8A5A2E), Color(0xFFDDA766)), hz, size.height)) }
    cam.ground(listOf(V3(-2.45f, 0f, 0f), V3(2.45f, 0f, 0f), V3(2.45f, 0f, 5.8f), V3(-2.45f, 0f, 5.8f)), hoopPath)?.let { drawPath(it, Color(0xFF1E4FB8).copy(alpha = .78f)) }
}

private fun guideScene(s: HoopState): HoopScene = HoopScene(s)

internal val HoopGuide = listOf(
    GuidePage("Swipe up to shoot", "Swipe from the ball towards the hoop. A longer swipe throws further.", 3.0f) { t, _ ->
        val st = HoopState(1, 4); val c = guideScene(st); c.cam.zoom = 1.25f; c.cam.fit(size); c.cam.look(V3(0f, 1.62f, -1.25f), V3(0f, 2.25f, 4f)); guideCourt(c.cam)
        val f = Hoop.fly(st, HoopThrow(0f, 1f), 0f); val go = t - 1.0f; c.flight = if (go > 0f) f else null; c.t = go.coerceAtLeast(0f); c.spin = go * 9f; if (go > 0f && f.netAt >= 0 && c.t > f.netAt * Hoop.DT) { c.swish = 1.0f + f.netAt * Hoop.DT; c.clock = t }
        c.clock = t; drawHoopAndBall(c)
        val a = c.cam.at(V3(0f, Hoop.HAND, 0f)) + Offset(0f, size.height * .06f); val q = glide(t, .2f, .8f); if (t < 1.4f) { val p = a - Offset(0f, size.height * .30f * q); drawLine(Color.White.copy(alpha = .7f), a, p, 5.dp.toPx(), StrokeCap.Round); drawFinger(p, size.height * .16f, 1f - glide(t, 1.0f, 1.4f), t < 1f) }
    },
    GuidePage("Swish counts three", "A basket that touches nothing but the net is three points. Off the rim or the board, two.", 3.2f) { t, _ ->
        val st = HoopState(1, 4); val c = guideScene(st); c.cam.zoom = 2.6f; c.cam.fit(size); c.cam.look(V3(0f, 2.4f, 1.6f), V3(0f, 3.0f, 3.2f)); guideCourt(c.cam)
        val f = Hoop.fly(st, HoopThrow(0f, 1f), 0f); val go = (t * .8f + .35f); c.flight = f; c.t = go; c.spin = go * 9f; if (f.netAt >= 0 && go > f.netAt * Hoop.DT) c.swish = t - (go - f.netAt * Hoop.DT) / .8f; c.clock = t; drawHoopAndBall(c)
    },
    GuidePage("Three in a row: fire", "Make three baskets in a row and the ball catches fire. Every basket then counts double.", 3.0f) { t, _ ->
        val st = HoopState(1, 4, streak = 3); val c = guideScene(st); c.cam.zoom = 1.6f; c.cam.fit(size); c.cam.look(V3(0f, 1.62f, -1.25f), V3(0f, 1.9f, 3f)); guideCourt(c.cam); c.clock = t; c.held = 1f
        drawHoopBall(c, V3(0f, Hoop.HAND + .1f, .3f)); for (i in 0 until 3) drawFlame(Offset(size.width * (.35f + i * .15f), size.height * .16f), size.height * .05f * glide(t, .3f + i * .3f, .5f + i * .3f), 1f)
    },
    GuidePage("Beat the clock", "Reach the points before the time runs out. The clock starts with your first throw.", 3.0f) { t, _ ->
        val st = HoopState(1, 4); val c = guideScene(st); c.cam.zoom = 1.25f; c.cam.fit(size); c.cam.look(V3(0f, 1.62f, -1.25f), V3(0f, 2.25f, 4f)); guideCourt(c.cam); c.clock = t; drawHoopAndBall(c)
        val o = Offset(size.width * .5f, size.height * .22f); val r = size.height * .12f; drawCircle(Color(0xFF101A3C).copy(alpha = .85f), r * 1.15f, o); drawCircle(Color.White, r, o, style = Stroke(r * .12f)); val a = -PIf / 2 + t / 3f * 2 * PIf; drawLine(Color(0xFFFF7A3D), o, o + Offset(cos(a), sin(a)) * r * .8f, r * .12f, StrokeCap.Round); drawCircle(Color.White, r * .1f, o)
    }
)

internal fun DrawScope.drawHoopCover() {
    val h = min(size.width * .86f, size.height * .86f); val c = center
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(0f to Color(0xFF3E66C8), 1f to Color(0xFF12204C), center = c - Offset(0f, h * .2f), radius = h * .7f), h * .5f, c); drawCircle(Color.White.copy(alpha = .85f), h * .5f, c, style = Stroke(h * .022f))
    val sc = HoopScene(HoopState(1, 4)); sc.cam.zoom = h / size.height * 2.5f; sc.cam.fit(size); sc.cam.look(V3(-.2f, 2.6f, 1.9f), V3(0f, 3.1f, 4.2f)); sc.clock = .6f; sc.swish = .2f; drawHoopAndBall(sc)
    drawBasketball(c + Offset(h * .20f, h * .16f), h * .19f, .6f); for (i in 1..4) drawCircle(Color.White.copy(alpha = .22f - i * .04f), h * (.17f - i * .02f), c + Offset(h * .20f + i * h * .05f, h * .16f + i * h * .055f))
}
