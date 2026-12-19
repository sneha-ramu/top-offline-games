package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private const val FPI = PI.toFloat()
private val Home = Color(0xFF1F4FA8)
private val Away = Color(0xFFC8352E)
private val PostYellow = Color(0xFFFFD21F)
private val FgWords = listOf("Kick it", "Game day", "Three points", "Field goal", "Go long")
private val KickerKit = Kit(Home, trousers = Color.White, hat = Hat.HELMET, hatColour = Home, number = 3, shoes = Color(0xFF111111), socks = Home)
private val LineKit = Kit(Home, trousers = Color.White, hat = Hat.HELMET, hatColour = Home, pads = true, tall = 1.05f, shoes = Color(0xFF111111))
private val RushKit = Kit(Away, trousers = Color(0xFFF2E6C8), hat = Hat.HELMET, hatColour = Away, pads = true, tall = 1.05f, shoes = Color(0xFF111111))
private val RefKit = Kit(Color(0xFFF2F2F2), trousers = Color.White, hat = Hat.CAP, hatColour = Color.White, shoes = Color(0xFF111111))

private class FgScene(var s: FieldGoalState) {
    val cam = SportCamera(); val man = CameraMan(V3(0f, 2.4f, -8f), V3(0f, 3f, 30f), 1.5f); var home = true; var caught = false
    var clock = 0f; var flight: KickFlight? = null; var t = -9f; var joy = 0f; var joyGoal = 0f; var heard = 0; var done = 0
    var shout = ""; var shoutAt = -9f; var shoutColour = Color.White; var finger: List<Offset> = emptyList(); var preview: List<V3> = emptyList()
    fun ball(): V3 {
        val hx = FieldGoal.hash(s); val f = flight
        if (f == null || t < 0f) return V3(hx, .3f, 6.4f)
        if (t < .45f) { val k = t / .45f; return V3(hx, .3f, 6.4f).to(V3(hx + .18f, .75f, -.05f), k) + V3(0f, .7f * k * (1 - k), 0f) }
        if (t < .75f) { val k = glide(t, .45f, .62f); return V3(hx + .18f, .75f, -.05f).to(V3(hx, FieldGoal.BALL + .06f, 0f), k) }
        val i = ((t - .75f) / FieldGoal.DT).toInt(); return f.samples[i.coerceIn(0, f.samples.lastIndex)]
    }
}

@Composable
internal fun FieldGoalGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { FieldGoalStadium(game, state, store, endless) }
}

@Composable
private fun FieldGoalStadium(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<FieldGoalState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && !it.over }
    var now by remember(session) { mutableStateOf(saved ?: FieldGoalState(level, if (state.dailyModeActive) currentEpochDay().toInt() else Random.nextInt(1, 1_000_000), endless)) }
    var shown by remember(session) { mutableStateOf(now) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer(); val sparks = remember(session) { Sparks() }
    val scene = remember(session) { FgScene(now) }; val clock = remember(session) { SportClock() }
    val arena = remember(session) { Arena(ovalBays(62f, 40f), listOf(V3(-50f, 0f, 90f), V3(50f, 0f, 90f), V3(-50f, 0f, -10f), V3(50f, 0f, -10f)), listOf(Home, Away), FgWords, ink, 38f) }
    var note by remember(session) { mutableStateOf(if (now.kick == 0) "Swipe up to kick" else "") }
    var cheer by remember(session) { mutableStateOf<String?>(null) }
    var busy by remember(session) { mutableStateOf(false) }
    val reduced = state.config.reduceMotion
    val helps = !endless && level <= 3

    fun kick(k: KickInput) {
        val c = scene; if (busy || finished) return; busy = true; note = ""; c.preview = emptyList()
        val f = FieldGoal.fly(now, k)
        c.caught = false
        c.flight = f; c.t = 0f; c.heard = 0; c.done = 0; c.joyGoal = .3f
        store.playClip("ref_whistle.wav", 4, .25f)
    }

    // Keep the ruling and the crowd on the same clock as the ball, even on a slow device.
    fun resolve(c: FgScene, f: KickFlight) {
        val before = shown
        val after = FieldGoal.after(before, f)
        now = after
        scope.launch {
            val (word, col) = when (f.result) { GoalKick.GOOD -> "Good!" to Color(0xFF8CF0B0); GoalKick.DOINK_GOOD -> "Doink, good!" to Color(0xFFFFD34D); GoalKick.WIDE_LEFT -> "Wide left" to Color(0xFFFF9C8C); GoalKick.WIDE_RIGHT -> "Wide right" to Color(0xFFFF9C8C); GoalKick.SHORT -> "Short" to Color(0xFFFF9C8C); else -> "Off the post" to Color(0xFFFF9C8C) }
            c.shout = word; c.shoutAt = c.clock; c.shoutColour = col
            if (f.good) { c.joyGoal = 1f; store.playClip("crowd_cheer.wav", gain = .55f); haptic.performHapticFeedback(HapticFeedbackType.LongPress) } else { c.joyGoal = .1f; store.playClip("crowd_ooh.wav", gain = .55f) }
            if (endless) { store.updateVaultBestScore(game, after.best); if (!f.good && before.run > 0) note = "Run over at ${before.run}. Best ${after.best}" }
            delay(1400)
            if (!endless && after.over) { finished = true; shown = after; delay(300)
                if (FieldGoal.won(after)) { cheer = "${after.made} of ${after.results.size}"; store.playEffect(FoleyEffect.SUGAR_WIN); delay(500); store.recordVaultWin(game, 100 + after.made * 30 + after.longest * 2 + level * 10, "${after.made} kicks good!", FieldGoal.stars(after)) }
                else store.recordVaultLoss(game, "${after.made} of ${FieldGoal.need(after.level)}", "Kick into the wind a little, and swipe up the middle")
                return@launch }
            c.flight = null; c.t = -9f; c.joyGoal = 0f; c.done = 0; shown = after; c.s = after; c.home = true; busy = false
        }
    }

    SportLoop(clock, true) { dt ->
        val c = scene; c.clock += dt; c.joy += (c.joyGoal - c.joy) * dt * 3f
        val f = c.flight
        if (f != null) { c.t += dt
            if (c.t >= .75f && c.heard == 0) { c.heard = 1; store.playClip("football_kick.wav", 0, .9f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
            if (c.heard == 1 && f.touchAt >= 0 && c.t >= .75f + f.touchAt * FieldGoal.DT) { c.heard = 2; store.playClip(if (f.result == GoalKick.DOINK_GOOD || f.result == GoalKick.POST_OUT || f.result == GoalKick.BAR_OUT) "goal_post.wav" else "ball_kick.wav", if (f.result == GoalKick.SHORT) -6 else 0, .5f) }
            if (!c.caught && c.t >= .45f) {
                c.caught = true
                store.playClip("glove_catch.wav", 0, .35f)
            }
            if (c.done == 0 && c.t >= .75f + max(f.crossAt, 0) * FieldGoal.DT) {
                c.done = if (f.good) 1 else -1
                resolve(c, f)
            }
        }
        c.s = shown; filmFieldGoal(c, dt, reduced)
    }

    SportTable(
        top = { m, _ ->
            val s = shown
            if (endless) GoalCard(m, "Endless  ·  A miss ends the run", "Run ${s.run}  ·  ${FieldGoal.yards(s)} yards", badge = "${s.best}", badgeLabel = "best")
            else GoalCard(m, "Level ${s.level}  ·  Make ${FieldGoal.need(s.level)} of ${FieldGoal.KICKS}", "${FieldGoal.yards(s)} yd · ${s.made} made", badge = "${FieldGoal.KICKS - s.results.size}", badgeLabel = "kicks", middle = { KickRow(s) })
        },
        tools = { m, wide -> ToolGrid(m, wide, { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !busy) }) }, slim = .52f, broad = 1.6f
    ) { _ ->
        Box(Modifier.fillMaxSize().sportFrame().clipToBounds()) {
            Canvas(Modifier.fillMaxSize().semantics { contentDescription = "Field goal from ${FieldGoal.yards(shown)} yards. Swipe up to kick. ${shown.made} made" }
                .arcadeKeys { key, down ->
                    if (key != Key.Spacebar && key != Key.Enter) return@arcadeKeys false
                    if (down) kick(KickInput(0f, 1.02f, 0f))
                    true
                }.pointerInput(session) {
                awaitEachGesture {
                    val down = awaitFirstDown(); down.consume(); val c = scene; if (busy || finished) return@awaitEachGesture
                    val path = arrayListOf(down.position); val h = size.height.toFloat()
                    while (true) {
                        val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break; ch.consume(); if ((ch.position - path.last()).getDistance() > 2.dp.toPx()) path += ch.position
                        c.finger = path
                        if (helps) c.preview = kickFrom(c, path, h, level)?.let { k -> FieldGoal.fly(now, k).let { f -> f.samples.take((max(f.crossAt, 1) * .9f).toInt()).filterIndexed { i, _ -> i % 14 == 0 } } } ?: emptyList()
                        if (!ch.pressed) break
                    }
                    c.finger = emptyList(); c.preview = emptyList(); val k = kickFrom(c, path, h, level)
                    if (k != null) kick(k) else note = "Swipe further up"
                }
            }) {
                clock.frame; val c = scene; if (c.home) { c.home = false; val (e, t, z) = fgView(c, size); c.man.jump(e, t, z) }; c.man.set(c.cam, size)
                drawStadium(c, arena, ink)
                if (c.finger.size > 1) { val f = c.finger; for (i in 1 until f.size) drawLine(Color.White.copy(alpha = .2f + .5f * i / f.size), f[i - 1], f[i], (3f + 6f * i / f.size).dp.toPx(), StrokeCap.Round) }
                drawShout(ink, c.shout, c.clock - c.shoutAt, Offset(size.width / 2, size.height * .2f), min(size.width * .14f, size.height * .10f), c.shoutColour)
            }
            SparkLayer(sparks, Modifier.fillMaxSize()); Cheer(cheer); if (cheer == null) NotePill(note, Alignment.BottomCenter, 5.dp)
        }
    }
}

@Composable
private fun KickRow(s: FieldGoalState) = Row(Modifier.fillMaxWidth().height(14.dp), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
    for (i in 0 until FieldGoal.KICKS) { val r = s.results.getOrNull(i); Box(Modifier.size(13.dp).clip(CircleShape).background(when (r) { null -> Look.InkSoft.copy(alpha = .18f); true -> Color(0xFF3FA34D); false -> Color(0xFFE0566B) })) }
}

/** A swipe as a kick: its lean is the line, its length the power, its bend a hook. Small errors are forgiven at early levels. */
private fun kickFrom(c: FgScene, path: List<Offset>, h: Float, level: Int): KickInput? {
    if (path.size < 2) return null; val a = path.first(); val b = path.last(); val dy = a.y - b.y; if (dy < h * .07f) return null
    var angle = atan((b.x - a.x) / dy) * .16f; val snap = if (c.s.endless) .010f else (.022f - .0012f * level).coerceAtLeast(.008f); if (abs(angle) < snap) angle *= .4f
    val len = dy / h; var power = .78f + (len - .25f) * .9f; val tol = if (c.s.endless) .03f else (.06f - .003f * level).coerceAtLeast(.025f); if (power in 1f - tol..1.14f) power = 1.02f + (power - 1.02f) * .4f
    var bend = 0f; val l = (b - a).getDistance(); for (p in path) { val d = ((p.x - a.x) * (b.y - a.y) - (p.y - a.y) * (b.x - a.x)) / l; if (abs(d) > abs(bend)) bend = d }
    return KickInput(angle.coerceIn(-.2f, .2f), power.coerceIn(.55f, 1.35f), (-bend / l * 3f).coerceIn(-1f, 1f))
}

private fun fgView(c: FgScene, size: Size): Triple<V3, V3, Float> {
    // Keep the run-up, planted foot and posts in frame even on the far hash.
    val d = FieldGoal.posts(c.s)
    val x = FieldGoal.hash(c.s)
    val narrow = size.width < size.height
    val eye = V3(x - .65f, 2.35f, -11f)
    val target = V3(x * .25f, 3.1f, d)
    return Triple(eye, target, if (narrow) 1.04f else 1.17f)
}

private fun filmFieldGoal(c: FgScene, dt: Float, reduced: Boolean) {
    val (e, t, z) = fgView(c, Size(c.cam.w, c.cam.h)); val f = c.flight
    if (f == null || c.t < .9f || reduced) { c.man.follow(e, t, z, dt, 3f); return }
    val b = c.ball(); val d = FieldGoal.posts(c.s); val k = glide(c.t, .9f, 1.6f) * ((d - 22f) / 12f).coerceIn(0f, 1f)
    val up = glide(c.t, .9f, 1.6f)
    c.man.follow(e.to(V3(b.x * .5f, 2.8f, (b.z - 11f).coerceIn(-7.5f, d - 16f)), k * .85f), t.to(V3(b.x * .3f, max(3.5f, b.y * .8f), d), up), z * (1f + .22f * up), dt, 2.4f)
}

// ==================== DRAWING ====================

private val fgPath = Path()

private fun DrawScope.drawStadium(c: FgScene, arena: Arena, ink: TextMeasurer) {
    val cam = c.cam; arena.draw(this, cam, c.clock, c.joy); val d = FieldGoal.posts(c.s); val goalLine = d - 10 * FieldGoal.YARD; val hz = cam.horizon.coerceIn(-10f, size.height)
    val far = goalLine + 10 * FieldGoal.YARD; val W = 24.4f
    // Turf in five-yard stripes, white lines, hash marks, a painted end zone.
    cam.ground(listOf(V3(-W - 4f, 0f, -20f), V3(W + 4f, 0f, -20f), V3(W + 4f, 0f, far + 6f), V3(-W - 4f, 0f, far + 6f)), fgPath)?.let { drawPath(it, Brush.verticalGradient(listOf(Color(0xFF2F7A35), Color(0xFF3E9443)), hz, size.height)) }
    var z = goalLine; var k = 0
    while (z > -20f) { val z0 = z - 5 * FieldGoal.YARD; if (k % 2 == 0) cam.ground(listOf(V3(-W, 0f, z0), V3(W, 0f, z0), V3(W, 0f, z), V3(-W, 0f, z)), fgPath)?.let { drawPath(it, Color.White.copy(alpha = .05f)) }; cam.line(this, V3(-W, .01f, z), V3(W, .01f, z), .10f, Color.White.copy(alpha = .9f)); for (sx in listOf(-2.82f, 2.82f, -W + .5f, W - .5f)) for (j in 1..4) { val hz2 = z - j * FieldGoal.YARD; cam.line(this, V3(sx - .3f, .01f, hz2), V3(sx + .3f, .01f, hz2), .08f, Color.White.copy(alpha = .8f)) }; z = z0; k++ }
    cam.ground(listOf(V3(-W, 0f, goalLine), V3(W, 0f, goalLine), V3(W, 0f, far), V3(-W, 0f, far)), fgPath)?.let { drawPath(it, Home.copy(alpha = .85f)) }
    for (i in -10..10) cam.line(this, V3(i * 2.4f, .012f, goalLine + .6f), V3(i * 2.4f + 3f, .012f, far - .6f), .35f, Color.White.copy(alpha = .10f))
    for (zz in listOf(goalLine, far)) cam.line(this, V3(-W, .015f, zz), V3(W, .015f, zz), .12f, Color.White)
    for (sx in listOf(-W, W)) cam.line(this, V3(sx, .015f, -20f), V3(sx, .015f, far), .12f, Color.White)
    // The line of scrimmage, blue, seven yards in front of the ball.
    val hx = FieldGoal.hash(c.s); cam.line(this, V3(-W, .02f, 6.4f), V3(W, .02f, 6.4f), .10f, Color(0xFF4FB8FF).copy(alpha = .8f)); cam.line(this, V3(-W, .02f, d - 10 * FieldGoal.YARD - 0f), V3(-W, .02f, d - 10 * FieldGoal.YARD), .1f, Color.Transparent)
    if (c.preview.size > 1) for ((i, p) in c.preview.withIndex()) drawCircle(Color.White.copy(alpha = .6f * (1f - i / c.preview.size.toFloat())), max(3f, cam.scale(p) * .06f), cam.at(p))
    // Everyone, far to near: referees under the posts, the posts, rushers, the line, holder, kicker, ball.
    class Thing(val far: Float, val draw: () -> Unit)
    val all = ArrayList<Thing>(); val t = c.t; val time = c.clock
    all += Thing(cam.far(V3(0f, 0f, d)) + .01f) { drawGoalPosts(cam, d, FieldGoal.wind(c.s).first, time) }
    for (sx in listOf(-3.6f, 3.6f)) { val p = V3(sx, 0f, d + 1.5f); val pose = when { c.done > 0 -> Pose(lh = V3(-.18f, 1.95f, .05f), rh = V3(.18f, 1.95f, .05f)); c.done < 0 -> Moves.idle(time).with(lh = V3(-.7f, 1.2f, .1f + .15f * sin(time * 8f)), rh = V3(.7f, 1.2f, .1f - .15f * sin(time * 8f))); else -> Moves.idle(time) }; all += Thing(cam.far(p)) { drawFigure(cam, p, FPI, pose, RefKit, ink = ink) } }
    // Stagger each rush from the snap. Feet drive before contact, then brace.
    for (i in -3..3) {
        val phase = time + i * .37f
        val dt = t - abs(i) * .027f
        val contact = glide(dt, 0f, .51f)
        val edge = abs(i) == 3
        val rise = if (edge) sin(glide(dt, .42f, 1.04f) * FPI) else 0f
        if (i != 0) {
            val p = V3(hx + i * (.95f + contact * .025f), .32f * rise, 7.6f - contact * .51f)
            val rush = Moves.ready(phase).mix(Moves.run(phase, .5f), .63f * sin(contact * FPI))
                .mix(Pose(lh = V3(-.30f, 1.32f + rise * .62f, .38f), rh = V3(.3f, 1.32f + rise * .62f, .38f)), contact)
            all += Thing(cam.far(p)) { drawFigure(cam, p, FPI, rush, RushKit, ink = ink) }
        }
        val p = V3(hx + i * (.9f + .048f * contact), 0f, 6.1f + contact * .32f)
        val pose = if (i == 0 && t in 0f..(.3f)) Moves.ready(0f).with(lh = V3(-.1f, .5f, -.2f), rh = V3(.1f, .5f, -.2f))
            else Moves.ready(phase).mix(Pose(hip = V3(0f, .77f, -.13f), lean = V3(0f, .4f, .25f),
                lh = V3(-.28f, 1.12f, .54f), rh = V3(.28f, 1.14f, .52f),
                lf = V3(-.23f, .07f, .23f), rf = V3(.27f, .07f, -.25f)), contact)
        val kit = if (i == 0) Kit(Home, trousers = Color.White, hat = Hat.HELMET, hatColour = Home, number = 55, tall = 1.05f, shoes = Color(0xFF111111)) else LineKit
        all += Thing(cam.far(p)) { drawFigure(cam, p, 0f, pose, kit, ink = ink) }
    }
    // The holder kneels at the spot, facing the line; the kicker runs in from the left and kicks.
    val holder = V3(hx + .55f, 0f, -.05f); val catchK = if (t < 0f) 0f else glide(t, .3f, .45f); val placeK = glide(t, .45f, .62f)
    val hp = Pose(hip = V3(0f, .48f, 0f), lean = V3(-.05f, .46f, .12f), lh = V3(-.30f + .1f * placeK, .78f - .55f * placeK, .40f - .25f * catchK), rh = V3(-.22f, .80f - .45f * placeK, .45f), lf = V3(-.14f, .07f, .32f), rf = V3(.14f, .10f, -.30f), nod = -.2f - .3f * placeK)
    all += Thing(cam.far(holder)) { drawFigure(cam, holder, -FPI / 2 + .25f, hp, Kit(Home, trousers = Color.White, hat = Hat.HELMET, hatColour = Home, number = 12, shoes = Color(0xFF111111)), ink = ink) }
    val kStart = V3(hx - 1.7f, 0f, -2.6f); val kEnd = V3(hx - .15f, 0f, -.46f); val kt = t - .75f
    val kicker = when { t < .41f -> Thing(cam.far(kStart)) { drawFigure(cam, kStart, .55f, if (t < 0f) Moves.idle(time) else Moves.ready(time), KickerKit, ink = ink) }
        kt < .6f -> { val q = glide(t, .41f, .75f); val p = kStart.to(kEnd, q); Thing(cam.far(p)) { drawFigure(cam, p, .55f * (1f - q) + .1f * q, Moves.kick.at(kt), KickerKit, ink = ink) } }
        else -> { val p = kEnd + V3(0f, 0f, .6f); Thing(cam.far(p)) { drawFigure(cam, p, .1f, if (c.done > 0) Moves.cheer(time) else if (c.done < 0) Moves.sad else Moves.stand, KickerKit, ink = ink) } } }
    all += kicker
    val b = c.ball(); val fl = c.flight
    if (fl != null && t > .75f) all += Thing(cam.far(b) - .04f) { val i = ((t - .75f) / FieldGoal.DT).toInt().coerceAtMost(fl.samples.lastIndex); for (j in 1..10) { val a = fl.samples[(i - j * 6).coerceAtLeast(0)]; val q = fl.samples[(i - j * 6 + 6).coerceIn(0, fl.samples.lastIndex)]; if (cam.sees(a, .2f) && cam.sees(q, .2f)) drawLine(Color.White.copy(alpha = .45f * (1f - j / 10f)), cam.at(a), cam.at(q), max(2.dp.toPx(), cam.scale(q) * .12f) * (1f - j / 12f), StrokeCap.Round) } }
    all += Thing(cam.far(b) - .05f) { drawFootball(cam, b, if (t > .75f) (t - .75f) * 11f else if (t > 0f) t * 20f else 0f, t > .75f) }
    for (th in all.sortedByDescending { it.far }) th.draw()
    drawFgWind(ink, FieldGoal.wind(c.s))
}

/** Yellow posts: the gooseneck, the bar and the two uprights with wind ribbons on top. */
private fun DrawScope.drawGoalPosts(cam: SportCamera, d: Float, wind: Float, t: Float) {
    val back = d + 1.8f; val y = PostYellow; val H = FieldGoal.HALF; val B = FieldGoal.BAR; val top = B + FieldGoal.UP
    cam.ground(List(12) { val a = it * 2 * FPI / 12; V3(cos(a) * .5f, 0f, back + sin(a) * .5f) }, fgPath)?.let { drawPath(it, Color.Black.copy(alpha = .25f)) }
    cam.line(this, V3(0f, 0f, back), V3(0f, B - .6f, back), .20f, y.lit(-.15f)); cam.line(this, V3(0f, B - .6f, back), V3(0f, B, d), .16f, y.lit(-.1f))
    cam.line(this, V3(0f, 0f, back), V3(0f, 2f, back), .26f, Color(0xFF1F4FA8))
    cam.line(this, V3(-H, B, d), V3(H, B, d), .11f, y, StrokeCap.Round); cam.line(this, V3(-H, B, d), V3(-H, top, d), .10f, y, StrokeCap.Round); cam.line(this, V3(H, B, d), V3(H, top, d), .10f, y, StrokeCap.Round)
    cam.line(this, V3(-H + .03f, B + .02f, d - .03f), V3(-H + .03f, top, d - .03f), .025f, Color.White.copy(alpha = .5f)); cam.line(this, V3(H - .06f, B + .02f, d - .03f), V3(H - .06f, top, d - .03f), .025f, Color.White.copy(alpha = .4f))
    for (sx in listOf(-H, H)) { val a = cam.at(V3(sx, top, d)); val s = cam.scale(V3(sx, top, d)); val k = (abs(wind) / 7f).coerceIn(.1f, 1f); val dx = if (wind >= 0f) 1f else -1f; val wv = sin(t * (5f + 8f * k) + sx) * s * .1f
        fgPath.reset(); fgPath.moveTo(a.x, a.y); fgPath.quadraticTo(a.x + dx * s * .6f * k, a.y + s * .4f * (1f - k) + wv, a.x + dx * s * 1.2f * k, a.y + s * (1.2f - k) + wv * 1.5f); drawPath(fgPath, Color(0xFFFF6A2A), style = Stroke(max(1.5f, s * .08f), cap = StrokeCap.Round)) }
}

/** A brown leather ball with white laces, tumbling end over end once kicked. */
private fun DrawScope.drawFootball(cam: SportCamera, p: V3, spin: Float, flying: Boolean) {
    if (!cam.sees(p, .2f)) return
    val c = cam.at(p); val s = cam.scale(p); val g = cam.at(p.copy(y = 0f)); val gs = cam.scale(p.copy(y = 0f))
    drawOval(Color.Black.copy(alpha = .35f / (1f + p.y * .3f)), g - Offset(gs * .16f, gs * .05f), Size(gs * .32f, gs * .1f))
    val len = max(s * .30f, 13.dp.toPx()); val wid = len * .6f; val squash = if (flying) abs(cos(spin)) * .75f + .25f else 1f
    rotate(if (flying) 90f else -60f, c) {
        drawOval(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFB4683A), Color(0xFF7A3E1C), Color(0xFF4A2410)), c - Offset(len * .2f, wid * .3f), len * .7f), c - Offset(len / 2 * squash, wid / 2), Size(len * squash, wid))
        if (squash > .4f) { drawLine(Color.White, c - Offset(len * .16f * squash, wid * .1f), c + Offset(len * .16f * squash, -wid * .1f), max(1f, s * .012f)); for (j in -2..2) drawLine(Color.White, c + Offset(j * len * .06f * squash, -wid * .2f), c + Offset(j * len * .06f * squash, 0f), max(1f, s * .01f)) }
    }
}

private fun DrawScope.drawFgWind(ink: TextMeasurer, w: Pair<Float, Float>) {
    val sp = kotlin.math.hypot(w.first, w.second); val text = if (sp < .05f) "No wind" else "${(sp * 10).toInt() / 10f} m/s"
    val m = ink.measure(text, TextStyle(Color.White, fontSize = 14.sp, fontWeight = FontWeight.Black)); val pad = 10.dp.toPx(); val arrow = 22.dp.toPx()
    val box = Size(m.size.width + pad * 3 + arrow, m.size.height + pad); val o = Offset(12.dp.toPx(), 12.dp.toPx())
    drawRoundRect(Color(0xFF101A3C).copy(alpha = .72f), o, box, CornerRadius(box.height / 2)); val c = o + Offset(pad + arrow / 2, box.height / 2)
    if (sp >= .05f) { val a = atan2(-w.second, w.first); val d = Offset(cos(a), sin(a)); val side = Offset(-d.y, d.x); val tip = c + d * (arrow * .45f); drawLine(Color(0xFFFFB04A), c - d * (arrow * .45f), tip, 3.dp.toPx(), StrokeCap.Round); drawLine(Color(0xFFFFB04A), tip, tip - d * (arrow * .3f) + side * (arrow * .25f), 3.dp.toPx(), StrokeCap.Round); drawLine(Color(0xFFFFB04A), tip, tip - d * (arrow * .3f) - side * (arrow * .25f), 3.dp.toPx(), StrokeCap.Round) }
    else drawCircle(Color(0xFF7CFFB2), 4.dp.toPx(), c)
    drawText(m, topLeft = o + Offset(pad * 2 + arrow, pad / 2))
}

// ==================== HOW TO PLAY AND COVER ====================

private fun DrawScope.guideField(s: FieldGoalState, t: Float, kickAt: Float, k: KickInput?, ink: TextMeasurer, eye: V3? = null, to: V3? = null, zoom: Float? = null) {
    val c = FgScene(s); c.clock = t; if (k != null && t > kickAt) { c.flight = FieldGoal.fly(s, k); c.t = t - kickAt; if (c.t > .75f + c.flight!!.crossAt * FieldGoal.DT) c.done = if (c.flight!!.good) 1 else -1 }
    val (e, tt, z) = fgView(c, size); c.cam.zoom = zoom ?: z; c.cam.fit(size); c.cam.look(eye ?: e, to ?: tt)
    drawRect(Brush.verticalGradient(listOf(Color(0xFF0A1130), Color(0xFF26407E)))); drawStadium(c, GuideArena.get(ink), ink)
}
private object GuideArena { private var a: Arena? = null; fun get(ink: TextMeasurer) = a ?: Arena(ovalBays(62f, 40f), listOf(V3(-50f, 0f, 90f), V3(50f, 0f, 90f)), listOf(Home, Away), FgWords, ink, 38f).also { a = it } }

internal val FieldGoalGuide = listOf(
    GuidePage("Swipe up to kick", "Swipe up anywhere on the field. A longer swipe kicks further.", 3.4f) { t, ink ->
        guideField(FieldGoalState(1, 3), t, 1.1f, KickInput(0f, 1.02f, 0f), ink)
        val a = Offset(size.width * .5f, size.height * .88f); val q = glide(t, .2f, .9f); if (t < 1.2f) { val p = a - Offset(0f, size.height * .32f * q); drawLine(Color.White.copy(alpha = .7f), a, p, 6.dp.toPx(), StrokeCap.Round); drawFinger(p, size.height * .16f, 1f - glide(t, .9f, 1.2f), true) }
    },
    GuidePage("Between and over", "The ball must pass between the uprights and over the bar. Off the post can still go in.", 3.4f) { t, ink ->
        guideField(FieldGoalState(1, 3), t, .2f, KickInput(0f, 1.02f, 0f), ink, V3(-9f, 5f, -5f), V3(0f, 4f, 16f), 1.5f)
    },
    GuidePage("Read the wind", "The ribbons on the posts and the arrow on top show the wind. Aim a little into it.", 3.0f) { t, ink ->
        guideField(FieldGoalState(8, 5), t, 9f, null, ink)
    },
    GuidePage("Further every level", "Make the kicks you need from each level's distance. In endless, one miss ends the run.", 3.0f) { t, ink ->
        guideField(FieldGoalState(12, 4), t, .3f, KickInput(-.01f, 1.03f, 0f), ink)
    }
)

internal fun DrawScope.drawFieldGoalCover() {
    val h = min(size.width, size.height) * .9f; val c = center
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF3E66C8), Color(0xFF12204C)), c - Offset(0f, h * .2f), h * .7f), h * .5f, c)
    drawRect(Color(0xFF3E9443), Offset(c.x - h * .45f, c.y + h * .18f), Size(h * .9f, h * .2f))
    val bar = c.y + h * .02f; drawLine(PostYellow, Offset(c.x, c.y + h * .36f), Offset(c.x, bar), h * .035f); drawLine(PostYellow, Offset(c.x - h * .22f, bar), Offset(c.x + h * .22f, bar), h * .035f, StrokeCap.Round)
    for (sx in listOf(-1f, 1f)) drawLine(PostYellow, Offset(c.x + sx * h * .22f, bar), Offset(c.x + sx * h * .22f, c.y - h * .34f), h * .03f, StrokeCap.Round)
    val b = c + Offset(h * .02f, -h * .17f); rotate(-35f, b) { drawOval(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFB4683A), Color(0xFF6A3418)), b - Offset(h * .03f, h * .02f), h * .12f), b - Offset(h * .11f, h * .065f), Size(h * .22f, h * .13f)); drawLine(Color.White, b - Offset(h * .04f, 0f), b + Offset(h * .04f, 0f), h * .012f) }
    for (i in 1..3) drawCircle(Color.White.copy(alpha = .3f - i * .07f), h * (.05f - i * .008f), b + Offset(-h * .03f * i, h * .09f * i))
    drawCircle(Color.White.copy(alpha = .85f), h * .5f, c, style = Stroke(h * .022f))
}
