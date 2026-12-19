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
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.sp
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
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private const val DerbyPi = PI.toFloat()
private val DerbyNavy = Color(0xFF1C3A80)
private val DerbyRed = Color(0xFFCC3A36)
private val DerbyGold = Color(0xFFFFC93C)
private val DerbyWords = listOf("Play ball", "Swing away", "Go deep", "Big hit", "Home run", "Night game")
private val DerbyBatter = Kit(Color(0xFFF5F3EE), trousers = Color(0xFFF5F3EE), trim = DerbyNavy, hat = Hat.HELMET, hatColour = DerbyNavy, number = 27, shoes = Color(0xFF1B1B1F), socks = DerbyNavy, gloves = Color(0xFF22252E))
private val DerbyPitcher = Kit(Color(0xFFB9BDC6), trousers = Color(0xFFB9BDC6), trim = DerbyRed, hat = Hat.CAP, hatColour = DerbyRed, number = 45, shoes = Color(0xFF1B1B1F), socks = DerbyRed, skin = Color(0xFFE2AE86))
private val DerbyCatcher = Kit(Color(0xFFB9BDC6), trousers = Color(0xFFB9BDC6), trim = DerbyRed, hat = Hat.HELMET, hatColour = Color(0xFF2B2E36), pads = true, shoes = Color(0xFF1B1B1F), gloves = Color(0xFF8A4A22), skin = Color(0xFF9A6440))
private val DerbyFielders = listOf(V3(14f, 0f, 25f), V3(6.5f, 0f, 36f), V3(-7f, 0f, 35f), V3(-14.5f, 0f, 25f), V3(-38f, 0f, 78f), V3(0f, 0f, 96f), V3(38f, 0f, 78f))
private val DerbyFieldKits = DerbyFielders.indices.map { Kit(Color(0xFFB9BDC6), trousers = Color(0xFFB9BDC6), trim = DerbyRed, hat = Hat.CAP, hatColour = DerbyRed, number = listOf(3, 4, 6, 5, 7, 8, 9)[it], shoes = Color(0xFF1B1B1F), socks = DerbyRed, skin = listOf(Color(0xFFC98B5E), Color(0xFF9A6440), Color(0xFFEDBE98), Color(0xFF7A4B32))[it % 4], gloves = Color(0xFF8A4A22)) }
private val DerbyBatterAt = V3(-.78f, 0f, .32f)
private val DerbyMound = V3(0f, 0f, 18.44f)
private const val DerbyWind = 1.15f

private enum class DerbyStage { WAIT, PITCH, HIT, DONE }

/** A streamer of paper that falls after a home run, in parts of the picture. */
private class DerbyRibbon(var x: Float, var y: Float, val vx: Float, val vy: Float, val phase: Float, val colour: Color, val long: Float)

private class DerbyScene(var s: DerbyState) {
    val cam = SportCamera(); val man = CameraMan(V3(.5f, 2.3f, -5.6f), V3(-.1f, 1.2f, 18f), 1.2f); var home = true
    var clock = 0f; var stage = DerbyStage.WAIT; var wait = 1.3f
    val coaching get() = s.level <= 2 && !s.endless && stage == DerbyStage.PITCH && swungAt == null && t >= 0f
    val lead get() = ball.timeAt(Derby.MEET) - Derby.SWING - t
    var ready by mutableStateOf(false)
    var ball = Derby.pitch(s); var t = -9f
    /** When the swing began, in seconds of the pitch; and whether it is the big swing. */
    var swungAt: Float? = null; var power = false; var met = false
    var hit: DerbyHit? = null; var missed = false; var ht = 0f; var revealed = false; var revealAt = -9f
    var joy = 0f; var joyGoal = 0f
    var shout = ""; var sub = ""; var shoutAt = -9f; var shoutColour = Color.White
    var timing: Float? = null; var timingAt = -9f; var lastPitch: DerbyBall? = null
    val ribbons = ArrayList<DerbyRibbon>()
    fun yell(text: String, small: String, col: Color) { shout = text; sub = small; shoutAt = clock; shoutColour = col }
    val contactT get() = (swungAt ?: 0f) + Derby.SWING
    /** Where the ball is now, or null while it is still in the pitcher's hand. */
    fun ballNow(): V3? {
        val h = hit
        if (h != null) return h.path[(ht / Derby.DT).toInt().coerceIn(0, h.path.lastIndex)]
        if (stage != DerbyStage.PITCH && stage != DerbyStage.DONE || t < 0f) return null
        val end = ball.time + .02f
        if (t <= end) return ball.at(t)
        // Into the catcher's glove, which waits a little behind the plate.
        return ball.at(end).let { it.copy(z = max(-.55f, it.z - (t - end) * ball.speed)) }
    }
}

@Composable
internal fun DerbyGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { DerbyPark(game, state, store, endless) }
}

@Composable
private fun DerbyPark(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<DerbyState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && !it.over }
    var now by remember(session) { mutableStateOf(saved ?: DerbyState(level, if (state.dailyModeActive) currentEpochDay().toInt() else Random.nextInt(1, 1_000_000), endless)) }
    var shown by remember(session) { mutableStateOf(now) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer(); val sparks = remember(session) { Sparks() }
    val scene = remember(session) { DerbyScene(now) }; val clock = remember(session) { SportClock() }
    val arena = remember(session) { Arena(ovalBays(Derby.FENCE_R, Derby.FENCE_MID, 120), listOf(V3(-82f, 0f, 14f), V3(82f, 0f, 14f), V3(-66f, 0f, 104f), V3(66f, 0f, 104f), V3(-24f, 0f, 132f), V3(24f, 0f, 132f)), listOf(DerbyNavy, DerbyRed), DerbyWords, ink, 44f) }
    var note by remember(session) { mutableStateOf(if (now.pitch == 0) "Tap as the ball reaches the plate" else "") }
    var cheer by remember(session) { mutableStateOf<String?>(null) }

    fun pitchNext() { val c = scene; c.s = now; c.ball = Derby.pitch(now); c.t = -DerbyWind; c.stage = DerbyStage.PITCH; c.swungAt = null; c.power = false; c.met = false; c.hit = null; c.missed = false; c.ht = 0f; c.revealed = false; c.home = false }

    /** After the result has been seen: the next pitch, the end of a derby, or the end of the level. */
    fun settle(pause: Long) {
        scope.launch {
            delay(pause); val c = scene; shown = now
            if (!endless && now.over) {
                finished = true; c.stage = DerbyStage.DONE; delay(350)
                if (Derby.won(now)) { cheer = null; store.recordVaultWin(game, 100 + now.homers * 20 + now.longest / 5 + level * 10, "Derby won!", Derby.stars(now)) }
                else store.recordVaultLoss(game, "${now.homers} of ${Derby.need(level)} home runs", "Wait for the ball to come close, then tap. Let wild ones go by")
                return@launch
            }
            c.stage = DerbyStage.WAIT; c.wait = .85f; c.hit = null; c.ht = 0f
        }
    }

    fun reveal(c: DerbyScene, h: DerbyHit?) {
        if (c.revealed) return; c.revealed = true; c.revealAt = c.clock
        val endedDerby = endless && now.derbies > c.s.derbies
        if (h == null) { c.yell("Strike", if (c.missed) "Swing and a miss" else "", Color(0xFFFF9C8C)); store.playClip("crowd_ooh.wav", gain = .35f) }
        else when (h.result) {
            DerbyResult.HOME_RUN -> {
                c.yell("Home run!", "${h.feet} ft", DerbyGold); c.joyGoal = 1f; store.playClip("crowd_cheer.wav", gain = .6f); store.playClip("derby_organ.wav", 0, .55f); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                val r = Random(h.feet); repeat(46) { c.ribbons += DerbyRibbon(r.nextFloat(), -.05f - r.nextFloat() * .35f, (r.nextFloat() - .5f) * .12f, .22f + r.nextFloat() * .16f, r.nextFloat() * 6f, listOf(DerbyGold, Color.White, DerbyRed, Color(0xFF5DA9FF))[it % 4], .035f + r.nextFloat() * .03f) }
            }
            DerbyResult.FOUL -> { c.yell("Foul", "Out", Color(0xFFFFD08C)); store.playClip("crowd_ooh.wav", gain = .3f) }
            DerbyResult.OFF_WALL -> { c.yell("Off the wall", "So close. Out", Color(0xFFFFD08C)); store.playClip("crowd_ooh.wav", gain = .55f) }
            DerbyResult.FLY_OUT -> { c.yell("Caught", "${h.feet} ft", Color(0xFFFF9C8C)); store.playClip("glove_catch.wav", 0, .5f); store.playClip("crowd_ooh.wav", gain = .3f) }
            else -> { c.yell("Out", "On the ground", Color(0xFFFF9C8C)); store.playClip("glove_catch.wav", 0, .45f) }
        }
        if (endless) store.updateVaultBestScore(game, now.best)
        if (endedDerby) scope.launch { delay(900); cheer = "Derby done: ${c.s.homers + (if (h?.homer == true) 1 else 0)} home runs"; delay(1800); cheer = null }
        else if (h != null && h.homer && !endless) { val left = Derby.need(level) - now.homers; if (left > 0) note = if (left == 1) "One more home run" else "$left more home runs" }
        settle(if (h?.homer == true) 2700L else if (endedDerby) 3000L else 1500L)
    }

    fun swing(power: Boolean) {
        val c = scene; if (finished || c.stage != DerbyStage.PITCH) return
        if (c.swungAt == null) { if (c.t < -.35f || c.t > c.ball.time + .1f) return; c.swungAt = c.t; c.power = power; note = ""; store.playClip("derby_whiff.wav", if (power) -2 else 0, .45f) }
        else if (power && !c.met && c.t < c.contactT) c.power = true
    }

    SportLoop(clock, !finished) { dt ->
        val c = scene; c.clock += dt; c.joy += (c.joyGoal - c.joy) * dt * 2.5f; if (c.joyGoal > 0f && c.stage == DerbyStage.WAIT) c.joyGoal = 0f
        for (r in c.ribbons) { r.x += r.vx * dt + sin(c.clock * 3f + r.phase) * .02f * dt; r.y += r.vy * dt }; c.ribbons.removeAll { it.y > 1.15f }
        when (c.stage) {
            DerbyStage.WAIT -> if (!finished) { c.wait -= dt; if (c.wait <= 0f) pitchNext() }
            DerbyStage.PITCH -> {
                val before = c.t; c.t += dt
                if (before < 0f && c.t >= 0f) store.playClip("derby_pitch.wav", 0, .35f)
                val sw = c.swungAt
                if (sw != null && !c.met && c.t >= c.contactT) {
                    c.met = true; val off = c.contactT - c.ball.timeAt(Derby.MEET); val h = Derby.swing(now, c.ball, off, c.power)
                    c.s = now; now = Derby.after(now, h, true); c.timing = off / Derby.window(c.s, c.power); c.timingAt = c.clock; c.lastPitch = c.ball
                    if (h != null) { c.hit = h; c.ht = 0f; c.stage = DerbyStage.HIT; store.playClip("derby_crack.wav", if (h.quality > .8f) 0 else -3, .55f + .45f * h.quality); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); if (h.homer || h.quality > .8f) c.joyGoal = .45f }
                    else c.missed = true
                }
                if (c.t > c.ball.time + .02f && c.t - dt <= c.ball.time + .02f) store.playClip("glove_catch.wav", 0, .55f)
                if (c.t > c.ball.time + .55f && c.stage == DerbyStage.PITCH) {
                    if (c.swungAt == null) { c.s = now; now = Derby.after(now, null, false); c.lastPitch = c.ball; c.stage = DerbyStage.WAIT; c.wait = .6f; shown = now; if (now.pitch <= 2) note = if (c.ball.inZone) "Tap as the ball reaches the plate" else "Wild one. Let it go" }
                    else { c.stage = DerbyStage.DONE; reveal(c, null) }
                }
            }
            DerbyStage.HIT -> {
                val h = c.hit!!; c.ht += dt
                val cross = derbyCross(h); val due = if (h.homer && cross >= 0) cross * Derby.DT else if (h.result == DerbyResult.GROUND_OUT) min(h.seconds, 1.4f) else h.seconds
                if (!c.revealed && c.ht >= due) reveal(c, h)
                if (h.result == DerbyResult.OFF_WALL && cross >= 0 && c.ht - dt < cross * Derby.DT && c.ht >= cross * Derby.DT) store.playClip("hoop_board.wav", -5, .5f)
            }
            DerbyStage.DONE -> c.t += dt
        }
        c.ready = c.coaching && c.ball.inZone && abs(c.lead) <= .045f
        derbyFilm(c, dt)
    }

    SportTable(
        top = { m, _ ->
            val s = shown
            if (endless) GoalCard(m, "Endless  ·  ${Derby.OUTS - s.outs} outs left  ·  best ${s.best}", if (s.homers == 1) "1 home run" else "${s.homers} home runs", badge = "${Derby.OUTS - s.outs}", badgeLabel = "outs", low = Derby.OUTS - s.outs <= 2)
            else GoalCard(m, "Level ${s.level}  ·  ${Derby.need(s.level)} homers", if (s.longest > 0) "Longest ${s.longest} ft" else "${Derby.OUTS} outs to do it", badge = "${Derby.OUTS - s.outs}", badgeLabel = "outs", low = Derby.OUTS - s.outs <= 2, middle = { DerbyRibbons(s.homers, Derby.need(s.level)) })
        },
        tools = { m, wide -> ToolGrid(m, wide, { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !finished) }) }, slim = .52f, broad = 1.6f
    ) { _ ->
        Box(Modifier.fillMaxSize().sportFrame().clipToBounds()) {
            Canvas(Modifier.fillMaxSize().semantics { contentDescription = (if (scene.ready) "Swing now. " else "") + "Home run derby. ${shown.homers} home runs, ${Derby.OUTS - shown.outs} outs left. Tap to swing, swipe up for a big swing" }
                .arcadeKeys { key, down -> if (down && (key == Key.Spacebar || key == Key.Enter)) { swing(false); true } else if (down && (key == Key.DirectionUp || key == Key.W)) { swing(true); true } else false }
                .pointerInput(session) {
                    awaitEachGesture {
                        val down = awaitFirstDown(); down.consume(); swing(false); val h = size.height.toFloat()
                        while (true) { val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break; ch.consume(); if (down.position.y - ch.position.y > h * .035f) swing(true); if (!ch.pressed) break }
                    }
                }) {
                clock.frame; val c = scene; if (c.home) { c.home = false; val (e, t, z) = derbyView(size); c.man.jump(e, t, z) }; c.man.set(c.cam, size)
                drawDerbyPark(c, arena, ink)
                drawDerbyOverlay(c, ink)
            }
            SparkLayer(sparks, Modifier.fillMaxSize()); Cheer(cheer); if (cheer == null) NotePill(note, Alignment.BottomCenter)
        }
    }
}

/** One ribbon per home run needed: gold when hit, a dashed ring while still to come. */
@Composable
private fun DerbyRibbons(have: Int, need: Int) = Canvas(Modifier.fillMaxWidth().height(18.dp)) {
    val r = size.height * .42f; val gap = min(r * 2.9f, size.width / need.coerceAtLeast(1))
    for (i in 0 until need) { val c = Offset(r * 1.1f + i * gap, size.height / 2); if (i < have) drawDerbyRosette(c, r) else drawCircle(Look.InkSoft.copy(alpha = .35f), r * .78f, c, style = Stroke(r * .2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(r * .35f, r * .3f)))) }
}

/** A prize rosette: a gold disc with two tails. */
private fun DrawScope.drawDerbyRosette(c: Offset, r: Float) {
    for (s in listOf(-1f, 1f)) { val p = Path().apply { moveTo(c.x + s * r * .15f, c.y); lineTo(c.x + s * r * .75f, c.y + r * 1.15f); lineTo(c.x + s * r * .45f, c.y + r * .95f); lineTo(c.x + s * r * .25f, c.y + r * 1.25f); close() }; drawPath(p, DerbyRed) }
    for (i in 0 until 10) { val a = i * DerbyPi / 5; drawCircle(DerbyGold.lit(-.15f), r * .32f, c + Offset(cos(a), sin(a)) * (r * .62f)) }
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(DerbyGold.lit(.45f), DerbyGold, DerbyGold.lit(-.3f)), c - Offset(r * .3f, r * .3f), r * 1.2f), r * .72f, c); drawCircle(Color.White.copy(alpha = .9f), r * .25f, c)
}

private fun derbyCross(h: DerbyHit): Int { val w = Derby.fence(h.spray.coerceIn(-.78f, .78f)); return h.path.indexOfFirst { hypot(it.x, it.z) >= w } }

// ==================== FILMING ====================

private fun derbyView(size: Size): Triple<V3, V3, Float> = if (size.height > size.width) Triple(V3(.45f, 2.35f, -5.4f), V3(-.15f, 1.35f, 18f), 1.06f) else Triple(V3(.55f, 2.0f, -5.8f), V3(-.15f, 1.15f, 18f), 1.28f)

private fun derbyFilm(c: DerbyScene, dt: Float) {
    val (e, t, z) = derbyView(Size(c.cam.w, c.cam.h)); val h = c.hit
    if (h == null || c.ht < .12f) { val near = if (c.stage == DerbyStage.PITCH && c.t > -.3f) .3f else 0f; c.man.follow(e + V3(0f, -.15f * near, near), t, z * (1f + .06f * near), dt, 3f); return }
    val b = c.ballNow() ?: return; val far = hypot(b.x, b.z)
    val k = glide(c.ht, .12f, .9f)
    val eye = e.to(V3(b.x * .10f, 3.2f + min(far * .05f, 6f), -7f - far * .03f), k)
    c.man.follow(eye, t.to(V3(b.x, b.y * .85f + .5f, b.z), k), (1.15f + far * .022f).coerceAtMost(3.6f) * (if (c.cam.h > c.cam.w) .9f else 1f), dt, 3.6f)
}

// ==================== DRAWING ====================

private val derbyPath = Path()
private fun derbyCircle(cx: Float, cz: Float, r: Float, n: Int = 40, a0: Float = 0f, a1: Float = 2 * DerbyPi) = List(n + 1) { val a = a0 + (a1 - a0) * it / n; V3(cx + sin(a) * r, 0f, cz + cos(a) * r) }
private val DerbyPole = 71.9f * DerbyPi / 180f
private val DerbyGrass = listOf(V3(-170f, 0f, -40f), V3(170f, 0f, -40f), V3(170f, 0f, 200f), V3(-170f, 0f, 200f))
private val DerbyMow = (-14..14).flatMap { k -> listOf(1f, -1f).map { dir -> val w = 7.5f; val c0 = k * 2 * w; val c1 = c0 + w; val l = 170f; listOf(c0 to -l, c1 to -l, c1 to l, c0 to l).map { (c, d) -> if (dir > 0) V3((c + d) / 2, 0f, (c - d) / 2 + 60f) else V3((d - c) / 2, 0f, (c + d) / 2 + 60f) } } }
private val DerbyTrack = derbyCircle(0f, Derby.FENCE_MID, Derby.FENCE_R - .25f, 90) + derbyCircle(0f, Derby.FENCE_MID, Derby.FENCE_R - 5f, 90).reversed()
private val DerbyDirt = listOf(V3(0f, 0f, 0f)) + derbyCircle(0f, 18.44f, 29f, 30, -1.25f, 1.25f)
private val DerbyInfield = listOf(V3(0f, 0f, 3.2f), V3(17.4f, 0f, 19.4f), V3(0f, 0f, 36.2f), V3(-17.4f, 0f, 19.4f))
private val DerbyHomeDirt = derbyCircle(0f, .15f, 4.1f, 36)
private val DerbyMoundShape = derbyCircle(0f, 18.44f, 2.74f, 30)
private val DerbyPlate = listOf(V3(-.216f, 0f, .43f), V3(.216f, 0f, .43f), V3(.216f, 0f, .216f), V3(0f, 0f, 0f), V3(-.216f, 0f, .216f))
private fun derbyBase(x: Float, z: Float) = listOf(V3(x, 0f, z - .27f), V3(x + .27f, 0f, z), V3(x, 0f, z + .27f), V3(x - .27f, 0f, z))
private val DerbyBases = listOf(derbyBase(18.9f, 19.1f), derbyBase(0f, 38.6f), derbyBase(-18.9f, 19.1f))
private val DerbyMarks = listOf(-DerbyPole, -.72f, -.38f, 0f, .38f, .72f, DerbyPole).map { a -> V3(sin(a) * Derby.FENCE_R, 0f, Derby.FENCE_MID + cos(a) * Derby.FENCE_R) }

private fun DrawScope.drawDerbyGround(cam: SportCamera, time: Float) {
    val hz = cam.horizon.coerceIn(-10f, size.height)
    cam.ground(DerbyGrass, derbyPath)?.let { drawPath(it, Brush.verticalGradient(listOf(Color(0xFF1F6B33), Color(0xFF2F8A40)), hz, size.height)) }
    // Mown in a diamond pattern, the way grounds keepers love.
    for (m in DerbyMow) cam.ground(m, derbyPath)?.let { drawPath(it, Color.White.copy(alpha = .045f)) }
    cam.ground(DerbyTrack, derbyPath)?.let { drawPath(it, Color(0xFFA9714A)) }
    // Light falls from the masts onto the middle of the field.
    cam.ground(DerbyGrass, derbyPath)?.let { drawPath(it, Brush.verticalGradient(0f to Color(0xFF071A2E).copy(alpha = .40f), .3f to Color(0xFF071A2E).copy(alpha = .10f), 1f to Color.Transparent, startY = hz, endY = size.height)) }
    cam.ground(DerbyDirt, derbyPath)?.let { drawPath(it, Brush.verticalGradient(listOf(Color(0xFFB0744B), Color(0xFFC88A5B)), hz, size.height)) }
    cam.ground(DerbyInfield, derbyPath)?.let { drawPath(it, Color(0xFF36923F)) }
    cam.ground(DerbyHomeDirt, derbyPath)?.let { drawPath(it, Color(0xFFC0835A)) }
    cam.ground(DerbyMoundShape, derbyPath)?.let { drawPath(it, com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFD69A69), Color(0xFFB37148)), cam.at(V3(-.6f, 0f, 18.0f)), cam.scale(DerbyMound) * 3.2f)) }
    cam.line(this, V3(-.30f, .02f, 18.44f), V3(.30f, .02f, 18.44f), .15f, Color.White)
    // Chalk: the foul lines to the poles, the boxes round the plate.
    val chalk = Color.White.copy(alpha = .92f); val pole = Derby.fence(.785f) * .707f
    for (s in listOf(-1f, 1f)) cam.line(this, V3(s * .25f, .01f, .25f), V3(s * pole, .01f, pole), .10f, chalk)
    for (s in listOf(-1f, 1f)) { val x0 = s * .36f; val x1 = s * 1.58f; for ((a, b) in listOf(V3(x0, .01f, -.6f) to V3(x1, .01f, -.6f), V3(x1, .01f, -.6f) to V3(x1, .01f, 1.25f), V3(x1, .01f, 1.25f) to V3(x0, .01f, 1.25f), V3(x0, .01f, 1.25f) to V3(x0, .01f, -.6f))) cam.line(this, a, b, .07f, chalk.copy(alpha = .7f)) }
    cam.ground(DerbyPlate, derbyPath)?.let { drawPath(it, Color.White) }
    for (b in DerbyBases) cam.ground(b, derbyPath)?.let { drawPath(it, Color.White) }
}

/** The padded wall with its distances, and the yellow poles at each end. */
private fun DrawScope.drawDerbyWall(cam: SportCamera, ink: TextMeasurer) {
    val n = 120; val r = Derby.FENCE_R - .3f; val top = Derby.WALL
    for (i in 0 until n) {
        val a0 = -1.95f + 3.9f * i / n; val a1 = -1.95f + 3.9f * (i + 1) / n
        val p0 = V3(sin(a0) * r, 0f, Derby.FENCE_MID + cos(a0) * r); val p1 = V3(sin(a1) * r, 0f, Derby.FENCE_MID + cos(a1) * r)
        if (cam.far(p0) < 2f || cam.far(p1) < 2f) continue
        val fair = abs(a0) < DerbyPole
        val q = listOf(p0, p1, p1.copy(y = top), p0.copy(y = top)); cam.ground(q, derbyPath)?.let { drawPath(it, if (fair) Color(0xFF1E4A36) else Color(0xFF243B4E)) }
        cam.line(this, p0.copy(y = top - .05f), p1.copy(y = top - .05f), .20f, if (fair) DerbyGold else Color(0xFF8FA4C0))
        if (i % 2 == 0) cam.line(this, p0.copy(y = .05f), p0.copy(y = top - .25f), .03f, Color.Black.copy(alpha = .25f))
    }
    for (p in DerbyMarks) { if (!cam.sees(p, 4f)) continue; val ft = (hypot(p.x, p.z) * 3.281f / 5).toInt() * 5; val o = cam.at(p.copy(y = top * .52f)); val s = cam.scale(p) * 1.3f; if (s > 6f) boardWords(ink, "$ft", o, s / density, Color.White.copy(alpha = .92f)) }
    for (sx in listOf(-1f, 1f)) { val p = V3(sx * sin(DerbyPole) * Derby.FENCE_R, 0f, Derby.FENCE_MID + cos(DerbyPole) * Derby.FENCE_R); if (!cam.sees(p, 4f)) continue
        cam.line(this, p, p.copy(y = 16f), .35f, Color(0xFFFFD21F)); cam.ground(listOf(p.copy(y = 4f), p.copy(y = 15.5f), (p + V3(-sx * 1.4f, 0f, -1.4f)).copy(y = 15.5f), (p + V3(-sx * 1.4f, 0f, -1.4f)).copy(y = 4f)), derbyPath)?.let { drawPath(it, Color(0xFFFFD21F).copy(alpha = .35f)) } }
}

private class DerbyThing(val far: Float, val draw: () -> Unit)

private fun DrawScope.drawDerbyPark(c: DerbyScene, arena: Arena, ink: TextMeasurer) {
    val cam = c.cam; val time = c.clock
    arena.draw(this, cam, time, c.joy); drawDerbyGround(cam, time); drawDerbyWall(cam, ink)
    val all = ArrayList<DerbyThing>(16)
    fun person(at: V3, face: Float, pose: Pose, kit: Kit, ball: Color? = null) { if (cam.sees(at, .9f)) all += DerbyThing(cam.far(at)) { drawFigure(cam, at, face, pose, kit, ball = ball, ink = ink) } }
    fun towards(a: V3, b: V3) = atan2(b.x - a.x, b.z - a.z)
    val b = c.ballNow(); val h = c.hit; val leather = Color(0xFFF7F4EC)

    // The fielders: one runs for the ball, the others turn to watch it.
    val chase = h?.let { hh -> val land = hh.path.last().copy(y = 0f); DerbyFielders.indices.minByOrNull { (DerbyFielders[it] - land).flat } }
    DerbyFielders.forEachIndexed { i, home ->
        val kit = DerbyFieldKits[i]
        if (h == null || i != chase) { val look = b ?: DerbyBatterAt; person(home, towards(home, look), if (c.stage == DerbyStage.PITCH && c.t > -.3f) Moves.ready(time + i) else if (h?.homer == true && c.revealed) Moves.idle(time + i).with(nod = -.3f) else Moves.idle(time + i * 1.3f), kit); return@forEachIndexed }
        val land = h.path.last().copy(y = 0f); val goal = if (h.homer) V3(land.x, 0f, land.z).let { val w = Derby.fence(h.spray.coerceIn(-.78f, .78f)) - 1.2f; val d = it.flat.coerceAtLeast(1f); V3(it.x / d * w, 0f, it.z / d * w) } else land
        val way = goal - home; val far = way.length; val go = ((c.ht - .25f) * 7.2f).coerceIn(0f, far); val at = if (far > .01f) home + way * (go / far) else home
        val moving = go > 0f && go < far
        val pose = when { h.result == DerbyResult.FLY_OUT && c.ht > h.seconds - .35f -> Moves.catchIt.at(c.ht - h.seconds); h.homer && c.revealed -> Moves.sad; moving -> Moves.run(go / 2.4f, .9f); else -> Moves.ready(time) }
        person(at, if (moving) towards(home, goal) else towards(at, b ?: DerbyBatterAt), pose, kit, if (h.result == DerbyResult.FLY_OUT && c.revealed) leather else null)
    }
    // The pitcher.
    run {
        val u = if (c.stage == DerbyStage.PITCH || c.stage == DerbyStage.DONE) c.t else 9f
        val pose = when { c.stage == DerbyStage.WAIT || c.stage == DerbyStage.HIT && c.revealed -> Moves.idle(time); u < 9f -> DerbyThrow.at(u); else -> Moves.ready(time) }
        person(DerbyMound + V3(0f, .18f, -.2f), DerbyPi, pose, DerbyPitcher, if (c.stage == DerbyStage.WAIT || u < -.01f) leather else null)
    }
    // The catcher, crouched, his glove waiting where the pitch will come.
    run {
        val at = V3(0f, 0f, -1.05f); val aim = c.ball.at(c.ball.time); val k = if (c.stage == DerbyStage.PITCH) glide(c.t, -.4f, .1f) else 0f
        val glove = V3(-.18f + (aim.x + .18f) * k, .72f + (aim.y - .72f) * k, .55f)
        val pose = if (h != null && c.ht > .3f) Moves.idle(time).with(nod = .25f) else Pose(hip = V3(0f, .50f, -.02f), lean = V3(0f, .44f, .20f), lh = glove, rh = V3(.22f, .58f, .28f), lf = V3(-.32f, .07f, .12f), rf = V3(.32f, .07f, .05f), nod = .05f)
        person(at, 0f, pose, DerbyCatcher)
    }
    // The batter and his bat.
    run {
        val sw = c.swungAt
        val timeInSwing = if (sw != null) ((if (c.stage == DerbyStage.PITCH || c.stage == DerbyStage.DONE) c.t else c.contactT + c.ht) - sw).coerceAtLeast(0f) else 0f
        val load = if (c.stage == DerbyStage.PITCH || sw != null) glide(c.t, -.48f, .04f) * (1f - glide(timeInSwing, 0f, .095f)) else 0f
        val base = if (sw != null) DerbySwing.at(timeInSwing) else derbyStance(time)
        // Coil towards the catcher while the pitch is in flight. The stride
        // finishes before the original impact frame, preserving the timing window.
        // Keep both grips on the same shaft throughout the interpolated swing.
        val centre = base.v(8).to(base.v(11), .5f)
        val grip = base.v(22).unit() * .044f
        val pose = base.with(
            lh = centre - grip, rh = centre + grip,
            hip = base.v(0) + V3(.075f * load, -.042f * load, 0f),
            lf = base.v(14) + V3(.085f * load, .14f * load, .04f * load),
            turn = base.f[7] + .21f * load, hipTurn = base.f[6] + .12f * load,
            head = base.f[20] - .10f * load, nod = base.f[21] - .08f * load)
        val face = DerbyPi / 2
        all += DerbyThing(cam.far(DerbyBatterAt)) { drawFigure(cam, DerbyBatterAt, face, pose, DerbyBatter, ink = ink); drawDerbyBat(cam, DerbyBatterAt, face, pose) }
    }
    if (b != null) {
        val ground = b.copy(y = 0f)
        all += DerbyThing(cam.far(b) - .05f) {
            if (cam.sees(ground, .3f)) { val g = cam.at(ground); val gs = cam.scale(ground); val r = max(gs * .06f, 2.dp.toPx()); drawOval(Color.Black.copy(alpha = .35f / (1f + b.y * .25f)), g - Offset(r * 1.4f, r * .5f), Size(r * 2.8f, r)) }
            drawDerbyBallAt(c, cam, b)
        }
    }
    for (th in all.sortedByDescending { it.far }) th.draw()
}

/** A white ball with red stitches, turning as it flies; a short streak behind it shows its speed. */
private fun DrawScope.drawDerbyBallAt(c: DerbyScene, cam: SportCamera, b: V3) {
    if (!cam.sees(b, .3f)) return
    val h = c.hit; val o = cam.at(b); val r = max(cam.scale(b) * Derby.BALL * 1.5f, 3.6.dp.toPx())
    val pitchLive = h == null && c.t in 0f..(c.ball.time + .02f)
    val trailCol = if (h != null) Color.White else when (c.ball.kind) { DerbyPitch.FASTBALL -> Color.White; DerbyPitch.CURVE -> Color(0xFF8CD8FF); DerbyPitch.CHANGE -> Color(0xFFB8FF9C) }
    // The streak: points a moment ago.
    val back = if (h != null) (0..8).map { h.path[((c.ht / Derby.DT).toInt() - it * 2).coerceIn(0, h.path.lastIndex)] } else if (pitchLive) (0..8).map { c.ball.at((c.t - it * .012f).coerceAtLeast(0f)) } else emptyList()
    for (i in 1 until back.size) { val a = back[i - 1]; val q = back[i]; if (cam.sees(a, .3f) && cam.sees(q, .3f)) drawLine(trailCol.copy(alpha = .55f * (1f - i / back.size.toFloat())), cam.at(a), cam.at(q), r * 1.6f * (1f - i / 10f), StrokeCap.Round) }
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White.copy(alpha = .45f), Color.Transparent), o, r * 3f), r * 3f, o)
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(0f to Color.White, .7f to Color(0xFFF1ECE2), 1f to Color(0xFFC9C1B2), center = o - Offset(r * .3f, r * .35f), radius = r * 1.4f), r, o)
    val spin = if (h != null) c.ht * 30f else c.t * c.ball.spin * (if (c.ball.kind == DerbyPitch.CURVE) -1f else 1f)
    rotate(spin * 57.3f, o) { for (s in listOf(-1f, 1f)) drawArc(Color(0xFFD23A33), if (s < 0) -60f else 120f, 120f, false, o + Offset(s * r * .55f - r * .7f, -r * .7f), Size(r * 1.4f, r * 1.4f), style = Stroke(max(1f, r * .16f))) }
}

private fun derbyStance(t: Float) = Pose(hip = V3(0f, .84f, -.02f), lean = V3(.04f, .47f, .10f), hipTurn = .15f, turn = .45f, lh = V3(.12f, 1.36f, .16f), rh = V3(.17f, 1.42f, .12f), lf = V3(-.34f, .07f, .04f), rf = V3(.30f, .07f, 0f), head = -1.35f, nod = -.1f, bat = V3(.20f + .07f * sin(t * 2.2f), .82f, -.50f))

/** From the tap: stride, the bat through the zone at [Derby.SWING], round and over the shoulder. */
private val DerbySwing = Track(
    0f to derbyStance(0f),
    .07f to Pose(hip = V3(-.03f, .82f, -.02f), lean = V3(.02f, .46f, .12f), hipTurn = -.05f, turn = .35f, lh = V3(.10f, 1.26f, .26f), rh = V3(.16f, 1.30f, .22f), lf = V3(-.44f, .09f, .05f), rf = V3(.30f, .07f, 0f), head = -1.3f, nod = -.1f, bat = V3(.55f, .55f, -.40f)),
    Derby.SWING to Pose(hip = V3(-.06f, .84f, 0f), lean = V3(-.04f, .47f, .10f), hipTurn = -.55f, turn = -.35f, lh = V3(-.08f, 1.0f, .48f), rh = V3(0f, 1.02f, .44f), lf = V3(-.46f, .07f, .06f), rf = V3(.28f, .10f, 0f), head = -1.25f, nod = -.15f, bat = V3(-.30f, -.06f, .95f), rt = -.3f),
    .24f to Pose(hip = V3(-.08f, .85f, 0f), lean = V3(-.06f, .47f, .06f), hipTurn = -.85f, turn = -.95f, lh = V3(-.30f, 1.15f, .40f), rh = V3(-.22f, 1.18f, .42f), lf = V3(-.46f, .07f, .06f), rf = V3(.24f, .12f, .02f), head = -.9f, bat = V3(-.85f, .25f, .45f), rt = -.6f),
    .38f to Pose(hip = V3(-.08f, .86f, 0f), lean = V3(-.06f, .48f, .02f), hipTurn = -1.0f, turn = -1.5f, lh = V3(-.32f, 1.48f, -.02f), rh = V3(-.24f, 1.52f, .02f), lf = V3(-.46f, .07f, .06f), rf = V3(.18f, .14f, .10f), head = -.6f, nod = .15f, bat = V3(.30f, .30f, -.90f), rt = -.9f),
    .80f to Pose(hip = V3(-.08f, .86f, 0f), lean = V3(-.05f, .48f, .02f), hipTurn = -1.0f, turn = -1.45f, lh = V3(-.30f, 1.44f, -.02f), rh = V3(-.22f, 1.48f, .02f), lf = V3(-.46f, .07f, .06f), rf = V3(.18f, .14f, .10f), head = -.5f, nod = .2f, bat = V3(.32f, .20f, -.92f), rt = -.9f)
)

/** Set, the leg kicks, the stride and the throw; the ball leaves the hand at 0. */
private val DerbyThrow = Track(
    -1.15f to Pose(hip = V3(0f, .90f, 0f), lean = V3(0f, .50f, .03f), lh = V3(-.06f, 1.18f, .26f), rh = V3(.06f, 1.18f, .26f), lf = V3(-.13f, .07f, .06f), rf = V3(.13f, .07f, -.05f), nod = -.1f),
    -.80f to Pose(hip = V3(0f, .92f, 0f), lean = V3(0f, .50f, -.02f), hipTurn = .9f, turn = .95f, lh = V3(-.04f, 1.32f, .18f), rh = V3(.04f, 1.34f, .16f), lf = V3(-.06f, .78f, .26f), rf = V3(.10f, .07f, -.05f), head = -.9f, lt = .6f),
    -.42f to Pose(hip = V3(0f, .86f, .10f), lean = V3(.04f, .48f, -.10f), hipTurn = .7f, turn = 1.0f, lh = V3(-.30f, 1.30f, .48f), rh = V3(.38f, 1.20f, -.46f), lf = V3(-.10f, .30f, .62f), rf = V3(.12f, .07f, -.10f), head = -.8f),
    -.18f to Pose(hip = V3(0f, .82f, .40f), lean = V3(.02f, .47f, -.05f), hipTurn = .3f, turn = .6f, lh = V3(-.34f, 1.10f, .70f), rh = V3(.42f, 1.62f, -.02f), lf = V3(-.10f, .07f, 1.05f), rf = V3(.12f, .10f, -.10f), head = -.4f),
    0f to Pose(hip = V3(0f, .78f, .62f), lean = V3(-.04f, .44f, .22f), turn = -.1f, lh = V3(-.34f, .92f, .60f), rh = V3(.16f, 1.72f, 1.08f), lf = V3(-.10f, .07f, 1.05f), rf = V3(.12f, .18f, -.06f), rt = -.5f),
    .18f to Pose(hip = V3(0f, .74f, .80f), lean = V3(-.04f, .38f, .34f), turn = -.8f, lh = V3(-.30f, .84f, .50f), rh = V3(-.18f, .80f, 1.20f), lf = V3(-.10f, .07f, 1.05f), rf = V3(.16f, .40f, .30f), head = .4f, rt = -.8f),
    .55f to Pose(hip = V3(0f, .72f, .78f), lean = V3(0f, .40f, .30f), lh = V3(-.24f, .66f, 1.05f), rh = V3(.24f, .66f, 1.05f), lf = V3(-.26f, .07f, .95f), rf = V3(.26f, .07f, .70f), nod = -.25f)
)

/** A round wooden bat held in both hands: dark grip, pale maple barrel, a shine along its length. */
private fun DrawScope.drawDerbyBat(cam: SportCamera, place: V3, facing: Float, pose: Pose) {
    val c = cos(facing); val sn = sin(facing)
    fun world(p: V3) = place + V3(p.x * c + p.z * sn, p.y, -p.x * sn + p.z * c)
    val hands = pose.v(8).to(pose.v(11), .5f); val d = pose.v(22).unit()
    val knob = world(hands - d * .116f); val tip = world(hands + d * .82f); if (!cam.sees(knob, .4f) || !cam.sees(tip, .4f)) return
    val a = cam.at(knob); val b = cam.at(tip); val way = b - a; val len = way.getDistance(); if (len < 1f) return
    val n = Offset(-way.y / len, way.x / len); val s0 = cam.scale(knob); val s1 = cam.scale(tip)
    val r = listOf(.016f * s0, .015f * s0, .022f * (s0 + s1) / 2, .034f * s1, .033f * s1); val at = listOf(0f, .30f, .55f, .90f, 1f)
    val p = Path(); at.forEachIndexed { i, k -> val q = a + way * k + n * r[i]; if (i == 0) p.moveTo(q.x, q.y) else p.lineTo(q.x, q.y) }; for (i in at.indices.reversed()) { val q = a + way * at[i] - n * r[i]; p.lineTo(q.x, q.y) }; p.close()
    drawPath(p, Brush.linearGradient(listOf(Color(0xFF2A1F1A), Color(0xFF2A1F1A), Color(0xFFD9B27A), Color(0xFFE9C893)), a, b))
    drawLine(Color.White.copy(alpha = .45f), a + way * .4f + n * r[2] * .4f, a + way * .96f + n * r[4] * .45f, max(1f, r[3] * .35f), StrokeCap.Round)
    drawCircle(Color(0xFF2A1F1A), r[0] * 1.5f, a)
    val axis = way / len
    for (joint in 8..11 step 3) {
        val point = world(pose.v(joint))
        val hand = cam.at(point)
        val radius = cam.scale(point) * .044f
        drawCircle(Color(0xFF354664), radius, hand)
        for (finger in -1..1) {
            val mid = hand + axis * (finger * radius * .51f)
            val edge = n * radius * (if (finger == 0) .75f else .56f)
            drawLine(Color(0xFFF4F7FF), mid - edge, mid + edge, radius * .43f, StrokeCap.Round)
        }
    }
}

private fun DrawScope.drawDerbyOverlay(c: DerbyScene, ink: TextMeasurer) {
    val w = size.width; val hgt = size.height; val pad = 12.dp.toPx()
    // The last pitch, as the scoreboard shows it.
    val p = if (c.stage == DerbyStage.PITCH && c.t > 0f) c.ball else c.lastPitch
    if (p != null) {
        val name = when (p.kind) { DerbyPitch.FASTBALL -> "Fastball"; DerbyPitch.CURVE -> "Curve"; DerbyPitch.CHANGE -> "Change-up" }
        derbyPill(ink, "$name  ${p.mph} mph", Offset(pad, pad), when (p.kind) { DerbyPitch.FASTBALL -> Color.White; DerbyPitch.CURVE -> Color(0xFF8CD8FF); DerbyPitch.CHANGE -> Color(0xFFB8FF9C) })
    }
    val h = c.hit
    if (h != null) {
        derbyPill(ink, "${(h.exit * 2.237f).toInt()} mph  ·  ${h.launch.toInt()}°", Offset(pad, pad + 34.dp.toPx()), DerbyGold)
        val b = c.ballNow()
        if (b != null && !c.revealed && c.ht > .3f && c.cam.sees(b, .3f)) { val o = c.cam.at(b); val ft = (hypot(b.x, b.z) * 3.281f).toInt(); derbyPill(ink, "$ft ft", Offset((o.x + 14.dp.toPx()).coerceIn(pad, w - 90.dp.toPx()), (o.y - 30.dp.toPx()).coerceIn(pad + 70.dp.toPx(), hgt - 60.dp.toPx())), Color.White, small = true) }
    }
    if (c.coaching && c.lead >= -.045f) {
        val cue = Offset(w * .5f, hgt - 85.dp.toPx())
        val label = when {
            !c.ball.inZone -> "Let it go"
            c.ready -> "Swing now"
            else -> "Get ready"
        }
        drawRoundRect(Color(0xEE101B36), cue - Offset(66.dp.toPx(), 20.dp.toPx()),
            Size(132.dp.toPx(), 40.dp.toPx()), CornerRadius(18.dp.toPx()))
        boardWords(ink, label, cue - Offset(0f, 4.dp.toPx()), 14f, Color.White)
        if (c.ball.inZone) {
            val span = 46.dp.toPx() * (1f - c.lead.coerceIn(0f, .55f) / .55f)
            val line = cue + Offset(0f, 10.dp.toPx())
            drawLine(if (c.ready) Color(0xFF65F995) else DerbyGold,
                line - Offset(span, 0f), line + Offset(span, 0f), 4.dp.toPx(), StrokeCap.Round)
        }
    }
    // Early, just right or late: a bar under the batter.
    val tm = c.timing; val since = c.clock - c.timingAt
    if (tm != null && since < 1.8f) {
        val a = 1f - glide(since, 1.4f, 1.8f); val bw = min(w * .62f, 260.dp.toPx()); val bh = 10.dp.toPx(); val o = Offset((w - bw) / 2, hgt - 86.dp.toPx())
        drawRoundRect(Color(0xFF0D1530).copy(alpha = .75f * a), o - Offset(10.dp.toPx(), 26.dp.toPx()), Size(bw + 20.dp.toPx(), bh + 36.dp.toPx()), CornerRadius(14.dp.toPx()))
        drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFFE0566B), Color(0xFFFFC14A), Color(0xFF55D27A), Color(0xFFFFC14A), Color(0xFFE0566B)), o.x, o.x + bw), o, Size(bw, bh), CornerRadius(bh / 2), alpha = a)
        val x = o.x + bw * (.5f + tm.coerceIn(-1.25f, 1.25f) * .4f); drawCircle(Color.White, bh * .9f, Offset(x, o.y + bh / 2), alpha = a); drawCircle(Color(0xFF0D1530), bh * .9f, Offset(x, o.y + bh / 2), alpha = a, style = Stroke(2.dp.toPx()))
        val word = if (abs(tm) < .25f) "Perfect" else if (abs(tm) > 1f) (if (tm < 0) "Too early" else "Too late") else if (tm < 0) "Early" else "Late"
        boardWords(ink, word, Offset(w / 2, o.y - 12.dp.toPx()), 14f, Color.White, alpha = a)
    }
    for (r in c.ribbons) { val x = r.x * w; val y = r.y * hgt; val l = r.long * hgt; val pth = Path(); pth.moveTo(x, y); for (i in 1..6) { val k = i / 6f; pth.lineTo(x + sin(c.clock * 7f + r.phase + k * 4f) * l * .25f, y + l * k) }; drawPath(pth, r.colour, style = Stroke(5.dp.toPx(), cap = StrokeCap.Round)) }
    val since2 = c.clock - c.shoutAt; val big = min(w * .15f, hgt * .085f)
    drawShout(ink, c.shout, since2, Offset(w / 2, hgt * .24f), big, c.shoutColour, 2.2f)
    if (c.sub.isNotEmpty() && since2 in .15f..2.2f) drawShout(ink, c.sub, since2 - .15f, Offset(w / 2, hgt * .24f + big * 1.05f), big * .55f, Color.White, 2.05f)
}

private fun DrawScope.derbyPill(ink: TextMeasurer, text: String, at: Offset, dot: Color, small: Boolean = false) {
    val m = ink.measure(text, TextStyle(Color.White, fontSize = (if (small) 13f else 14f).sp / fontScale, fontWeight = FontWeight.Black))
    val pad = 9.dp.toPx(); val box = Size(m.size.width + pad * 3.2f, m.size.height + pad * .9f)
    drawRoundRect(Color(0xFF0D1530).copy(alpha = .74f), at, box, CornerRadius(box.height / 2)); drawCircle(dot, 4.dp.toPx(), at + Offset(pad * 1.1f, box.height / 2))
    drawText(m, topLeft = at + Offset(pad * 2f, pad * .45f))
}

// ==================== HOW TO PLAY AND COVER ====================

private object DerbyGuideArena { private var a: Arena? = null; fun get(ink: TextMeasurer) = a ?: Arena(ovalBays(Derby.FENCE_R, Derby.FENCE_MID, 120), listOf(V3(-66f, 0f, 104f), V3(66f, 0f, 104f)), listOf(DerbyNavy, DerbyRed), DerbyWords, ink, 44f).also { a = it } }

/** A still or moving moment of the game for the guide. [swing] is the time of the tap, in seconds of the pitch. */
private fun DrawScope.derbyMoment(t: Float, ink: TextMeasurer, kind: DerbyPitch, swing: Float?, power: Boolean, eye: V3? = null, to: V3? = null, zoom: Float? = null) {
    val s = DerbyState(4, 11); val c = DerbyScene(s); c.clock = t
    c.ball = (0..60).map { Derby.pitch(s, it) }.first { it.kind == kind && it.inZone }; c.stage = DerbyStage.PITCH; c.t = t - DerbyWind
    if (swing != null && c.t > swing) { c.swungAt = swing; c.power = power
        if (c.t > c.contactT) { val h = Derby.swing(s, c.ball, c.contactT - c.ball.timeAt(Derby.MEET), power, Random(3)); if (h != null) { c.hit = h; c.stage = DerbyStage.HIT; c.ht = c.t - c.contactT } }
    }
    val (e, tt, z) = derbyView(size); c.cam.zoom = zoom ?: z; c.cam.fit(size)
    val hh = c.hit; if (eye == null && hh != null && c.ht > .1f) { val b = c.ballNow()!!; val k = glide(c.ht, .1f, .8f); c.cam.zoom = z + k * hypot(b.x, b.z) * .02f; c.cam.look(e.to(V3(0f, 4f, -8f), k), tt.to(b, k)) } else c.cam.look(eye ?: e, to ?: tt)
    drawRect(Brush.verticalGradient(listOf(Color(0xFF0A1130), Color(0xFF26407E)))); drawDerbyPark(c, DerbyGuideArena.get(ink), ink)
}

internal val DerbyGuide = listOf(
    GuidePage("Tap to swing", "Tap as the ball reaches the plate. Early pulls it left, late sends it right.", 3.6f) { t, ink ->
        derbyMoment(t, ink, DerbyPitch.FASTBALL, .30f, false)
        val tap = DerbyWind + .30f; if (t > tap - .3f && t < tap + .5f) drawFinger(Offset(size.width * .62f, size.height * .78f), size.height * .15f, 1f - glide(t, tap + .2f, tap + .5f), t > tap)
    },
    GuidePage("Swipe up for power", "A swipe up swings harder and lifts the ball. It needs better timing.", 3.6f) { t, ink ->
        derbyMoment(t, ink, DerbyPitch.FASTBALL, .32f, true)
        val tap = DerbyWind + .32f; val k = glide(t, tap - .05f, tap + .2f); if (t > tap - .3f && t < tap + .6f) { val a = Offset(size.width * .62f, size.height * .84f); val p = a - Offset(0f, size.height * .12f * k); drawLine(Color.White.copy(alpha = .7f), a, p, 6.dp.toPx(), StrokeCap.Round); drawFinger(p, size.height * .15f, 1f - glide(t, tap + .3f, tap + .6f), true) }
    },
    GuidePage("Read the pitch", "Fastballs come quick. Curves drop late and change-ups float in slower.", 3.0f) { t, ink ->
        derbyMoment(t, ink, DerbyPitch.CURVE, null, false)
        val c = DerbyScene(DerbyState(4, 11)); c.lastPitch = (0..60).map { Derby.pitch(DerbyState(4, 11), it) }.first { it.kind == DerbyPitch.CURVE }; drawDerbyOverlay(c, ink)
    },
    GuidePage("Ten outs a derby", "Every swing that is not a home run is an out. Let wild pitches go by: they cost nothing.", 3.0f) { t, ink ->
        derbyMoment(t + 1.6f, ink, DerbyPitch.CHANGE, .36f, true)
    }
)

internal fun DrawScope.drawDerbyCover() {
    val h = min(size.width, size.height) * .9f; val c = center
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF2E58B8), Color(0xFF0E1A44)), c - Offset(0f, h * .25f), h * .7f), h * .5f, c)
    // Floodlight glow and a slice of green field.
    for (sx in listOf(-1f, 1f)) drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White.copy(alpha = .55f), Color.Transparent), c + Offset(sx * h * .3f, -h * .3f), h * .18f), h * .18f, c + Offset(sx * h * .3f, -h * .3f))
    val field = Path().apply { moveTo(c.x - h * .45f, c.y + h * .18f); quadraticTo(c.x, c.y + h * .05f, c.x + h * .45f, c.y + h * .18f); lineTo(c.x + h * .45f, c.y + h * .5f); lineTo(c.x - h * .45f, c.y + h * .5f); close() }
    drawPath(field, Brush.verticalGradient(listOf(Color(0xFF2F8A40), Color(0xFF1F6B33)), c.y + h * .1f, c.y + h * .5f))
    val dirt = Path().apply { moveTo(c.x, c.y + h * .46f); lineTo(c.x - h * .22f, c.y + h * .32f); lineTo(c.x, c.y + h * .2f); lineTo(c.x + h * .22f, c.y + h * .32f); close() }; drawPath(dirt, Color(0xFFC88A5B))
    // The bat, swung through, and the ball flying off it.
    rotate(-38f, c + Offset(-h * .08f, h * .1f)) {
        val a = c + Offset(-h * .08f, h * .1f); drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFF2A1F1A), Color(0xFF2A1F1A), Color(0xFFD9B27A), Color(0xFFF0D3A0)), a.x - h * .30f, a.x + h * .30f), Offset(a.x - h * .30f, a.y - h * .035f), Size(h * .60f, h * .07f), CornerRadius(h * .035f))
        drawCircle(Color(0xFF2A1F1A), h * .045f, Offset(a.x - h * .30f, a.y))
    }
    val b = c + Offset(h * .22f, -h * .16f)
    for (i in 1..5) drawCircle(Color.White.copy(alpha = .32f - i * .055f), h * (.07f - i * .008f), b + Offset(-h * .07f * i, h * .05f * i))
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White, Color(0xFFE6DFD2)), b - Offset(h * .02f, h * .02f), h * .1f), h * .075f, b)
    for (s in listOf(-1f, 1f)) drawArc(Color(0xFFD23A33), if (s < 0) -60f else 120f, 120f, false, b + Offset(s * h * .04f - h * .05f, -h * .05f), Size(h * .1f, h * .1f), style = Stroke(h * .01f))
    drawCircle(Color.White.copy(alpha = .85f), h * .5f, c, style = Stroke(h * .022f))
}
