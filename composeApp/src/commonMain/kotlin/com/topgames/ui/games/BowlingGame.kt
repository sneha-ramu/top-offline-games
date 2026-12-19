package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

private const val BPI = PI.toFloat()
private val BowlYou = Color(0xFF7B4DE0)
private val BowlRival = Color(0xFFE0457B)
private val LaneMaple = Color(0xFFE2B47A)

private class BowlScene {
    val cam = SportCamera(); val man = CameraMan(V3(0f, 1.45f, -2.7f), V3(0f, .1f, 9f), 1.7f); var home = true
    var clock = 0f; var run: BowlRun? = null; var t = 0f; var heardHit = false; var standing: List<Boolean> = List(10) { true }
    var hand = 0f; var preview: List<Pair<Float, Float>> = emptyList(); var finger: List<Offset> = emptyList()
    var sweep = -9f; var shout = ""; var shoutAt = -9f; var shoutColour = Color.White; var joy = 0f
    fun index() = run?.let { (t * 120f).toInt().coerceIn(0, it.ball.lastIndex) } ?: 0
}

@Composable
internal fun BowlingGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { BowlingAlley(game, state, store, endless) }
}

@Composable
private fun BowlingAlley(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<DuoSave<BowlState>>(store, game.id, session) { d -> (d.solo == null || d.solo.endless == endless && (endless || d.solo.level == level) && !d.solo.over) && (d.duo == null || !d.duo.over) }
    fun seed() = Random.nextInt(1, 1_000_000)
    var solo by remember(session) { mutableStateOf(saved?.solo ?: Bowling.new(level, if (state.dailyModeActive) currentEpochDay().toInt() else seed(), endless, false)) }
    var duo by remember(session) { mutableStateOf(saved?.duo ?: Bowling.new(1, seed(), false, true)) }
    var two by remember(session) { mutableStateOf(saved?.two ?: false) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { DuoSave(solo, duo, two) }
    key(two) {
        BowlingLane(game, store, if (two) duo else solo, { if (two) duo = it else solo = it }, two, endless, finished, state.dailyModeActive,
            onTwo = { if (it != two) { store.playTap(); two = it } },
            onEnd = { s ->
                if (!two && !endless) {
                    finished = true
                    if (s.challenge) { if (s.winner == 0) store.recordVaultWin(game, 100 + s.cleared * 40 + level * 10, "${s.cleared} spares picked up!", if (s.cleared == s.rack) 3 else if (s.cleared > Bowling.needFor(level)) 2 else 1) else store.recordVaultLoss(game, "${s.cleared} of ${Bowling.racksFor(level)} spares", "You needed ${Bowling.needFor(level)}. Aim at the middle of what is left") }
                    else if (s.winner == 0) store.recordVaultWin(game, 100 + s.score(0) + level * 10, "${s.score(0)} wins it!", if (s.score(0) >= 180) 3 else if (s.score(0) >= 130) 2 else 1)
                    else if (s.winner == 2) store.recordVaultLoss(game, "A tie", "${s.score(0)} each. Bowl it again")
                    else store.recordVaultLoss(game, "The computer wins", "${s.score(0)} to ${s.score(1)}. Aim for the pocket between the 1 and 3 pins")
                } else {
                    if (!two) store.updateVaultBestScore(game, s.best)
                    val next = Bowling.new(level, seed(), endless, two, from = s, first = if (two) (s.games % 2) else 0); if (two) duo = next else solo = next
                }
            })
    }
}

@Composable
private fun BowlingLane(game: VaultGame, store: TopGamesStore, now: BowlState, set: (BowlState) -> Unit, two: Boolean, endless: Boolean, finished: Boolean, daily: Boolean, onTwo: (Boolean) -> Unit, onEnd: (BowlState) -> Unit) {
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer(); val sparks = remember { Sparks() }
    val scene = remember { BowlScene().also { it.standing = now.standing } }; val clock = remember { SportClock() }
    var shown by remember { mutableStateOf(now) }; var busy by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf(if (now.rolls[0].isEmpty() && now.rack == 0) "Swipe the ball up the lane. Curve your swipe to hook it" else "") }
    var cheer by remember { mutableStateOf<String?>(null) }
    val arena = remember { Arena(boxBays(9f, -6f, 24f), listOf(V3(-6f, 0f, 22f), V3(6f, 0f, 22f), V3(-6f, 0f, -4f), V3(6f, 0f, -4f)), listOf(Color(0xFFB14DFF), Color(0xFF24D3E0)), listOf("Strike", "Alley", "Neon bowl", "Spare me"), ink, 7f) }
    val helps = !endless && !two && now.level <= 3
    val mine = two || now.turn == 0 || now.challenge || endless

    fun throwIt(t: BowlThrow) {
        if (busy || finished || now.over) return; busy = true; note = ""; scene.preview = emptyList(); val before = now
        val r = Bowling.play(before, t); scene.run = r.run; scene.t = 0f; scene.heardHit = false; scene.standing = before.standing; scene.home = false
        store.playClip("bowl_roll.wav", 0, .7f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        scope.launch {
            val long = r.run.ball.size / 120f; delay((long * 1000).toLong().coerceAtMost(5200))
            val (word, col) = when { r.run.gutter -> "Gutter" to Color(0xFFFF9C8C); r.strike -> "Strike!" to Color(0xFFFFD34D); r.spare -> "Spare!" to Color(0xFF8CF0B0); r.knocked == 0 -> "Missed" to Color(0xFFFF9C8C); else -> "${r.knocked} pins" to Color.White }
            scene.shout = word; scene.shoutAt = scene.clock; scene.shoutColour = col
            if (r.strike || r.spare) { store.playClip("crowd_cheer.wav", gain = if (r.strike) .5f else .35f); scene.joy = 1f; haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
            delay(1100); scene.sweep = scene.clock; delay(450)
            set(r.state); shown = r.state; scene.run = null; scene.standing = r.state.standing; scene.home = true; scene.joy = 0f; busy = false
            if (r.state.over) { delay(500)
                val s = r.state; cheer = when { s.challenge -> if (s.winner == 0) "Challenge done" else "Not this time"; s.players == 1 -> "Game: ${s.score(0)}"; s.winner == 2 -> "A tie"; two -> "Player ${s.winner + 1} wins"; s.winner == 0 -> "You win!"; else -> "The computer wins" }
                if (s.winner == 0 && !two) store.playEffect(FoleyEffect.SUGAR_WIN); delay(1600); cheer = null; onEnd(s) }
        }
    }
    // The computer bowls on its own turns.
    LaunchedEffect(now, busy) {
        if (busy || two || endless || now.challenge || now.turn != 1 || now.over || finished) return@LaunchedEffect
        delay(900); val t = withContext(Dispatchers.Default) { Bowling.think(now) }; delay(300); throwIt(t)
    }
    SportLoop(clock, true) { dt ->
        val c = scene; c.clock += dt; c.hand = (c.hand + dt * 2f) % (2 * BPI)
        val r = c.run
        if (r != null) { c.t += dt; val i = c.index()
            if (!c.heardHit && r.hitAt in 0..i) { c.heardHit = true; val n = r.fell.size; store.playClip(if (n >= 4) "bowl_strike.wav" else "bowl_pin.wav", 0, (.35f + n * .07f).coerceAtMost(1f)); if (n >= 7) haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
        }
        filmBowl(c, dt)
    }

    SportTable(
        top = { m, _ ->
            val s = shown
            if (s.challenge) GoalCard(m, "Level ${s.level}  ·  Spare challenge", "Picked up ${s.cleared} of ${Bowling.needFor(s.level)}", progress = s.cleared / Bowling.needFor(s.level).toFloat(), badge = "${min(s.rack + 1, Bowling.racksFor(s.level))}/${Bowling.racksFor(s.level)}", badgeLabel = "rack")
            else BowlCard(m, s, two, endless)
        },
        tools = { m, wide ->
            val more: (@Composable (Modifier) -> Unit)? = if (daily || two) null else { mm -> EndlessTool(mm, store, game.id, endless, !busy && !finished) }
            if (endless) ToolGrid(m, wide, { more?.invoke(it) }) else DuoTools(m, wide, two, { if (!busy) onTwo(it) }, more)
        }, slim = .50f, broad = 1.5f
    ) { _ ->
        Box(Modifier.fillMaxSize().sportFrame().clipToBounds()) {
            Canvas(Modifier.fillMaxSize().semantics { contentDescription = "Bowling lane. ${scene.standing.count { it }} pins standing. Swipe up to bowl" }.pointerInput(now) {
                awaitEachGesture {
                    val down = awaitFirstDown(); down.consume(); if (busy || finished || !(two || now.turn == 0 || now.challenge || endless) || now.over) return@awaitEachGesture
                    val track = VelocityTracker(); track.addPosition(down.uptimeMillis, down.position); val path = arrayListOf(down.position); val h = size.height.toFloat()
                    while (true) {
                        val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break; ch.consume(); track.addPosition(ch.uptimeMillis, ch.position)
                        if ((ch.position - path.last()).getDistance() > 3f) path += ch.position; scene.finger = path.toList()
                        if (helps) scene.preview = bowlThrowFrom(scene, path, track.calculateVelocity().y.let { -it } / h, size.width.toFloat(), h)?.let { Bowling.roll(List(10) { false }, it).ball.filterIndexed { i, _ -> i % 8 == 0 } } ?: emptyList()
                        if (!ch.pressed) break
                    }
                    scene.finger = emptyList(); scene.preview = emptyList()
                    val v = -track.calculateVelocity().y / h; val t = bowlThrowFrom(scene, path, v, size.width.toFloat(), h)
                    if (t != null) throwIt(t) else note = "Swipe up towards the pins"
                }
            }) {
                clock.frame; val c = scene; if (c.home) { c.home = false; c.man.jump(V3(0f, 1.45f, -2.7f), V3(0f, .1f, 9f), bowlZoom(size)) }; c.man.set(c.cam, size)
                drawBowlAlley(c, arena, shown)
                drawShout(ink, c.shout, c.clock - c.shoutAt, Offset(size.width / 2, size.height * .2f), min(size.width * .15f, size.height * .10f), c.shoutColour)
            }
            SparkLayer(sparks, Modifier.fillMaxSize()); Cheer(cheer); if (cheer == null) NotePill(note, Alignment.TopCenter)
        }
    }
}

private fun bowlZoom(size: Size) = (1.75f * (size.width / size.height / .62f).coerceIn(.7f, 1.0f)).coerceAtLeast(1.25f)

/** A swipe as a throw: where it starts is where you stand, its lean is the aim, its speed the pace and its bend the hook. */
private fun bowlThrowFrom(c: BowlScene, path: List<Offset>, v: Float, w: Float, h: Float): BowlThrow? {
    if (path.size < 3) return null; val a = path.first(); val b = path.last(); val dy = a.y - b.y; if (dy < h * .08f) return null
    val left = c.cam.at(V3(-Bowling.HALF, 0f, 0f)); val right = c.cam.at(V3(Bowling.HALF, 0f, 0f))
    val x = ((a.x - (left.x + right.x) / 2) / ((right.x - left.x).coerceAtLeast(1f)) * 2 * Bowling.HALF).coerceIn(-.42f, .42f)
    val angle = atan((b.x - a.x) / dy * .075f).coerceIn(-.035f, .035f)
    var bend = 0f; val len = (b - a).getDistance(); for (p in path) { val d = ((p.x - a.x) * (b.y - a.y) - (p.y - a.y) * (b.x - a.x)) / len; if (abs(d) > abs(bend)) bend = d }
    val spin = (-bend / len * 5f).coerceIn(-1f, 1f)
    val speed = (5.8f + 2.0f * ((v - .6f) / 1.6f).coerceIn(0f, 1f) + 1.6f * ((v - 2.2f) / 2f).coerceIn(0f, 1f)).coerceIn(5.8f, 9.4f)
    return BowlThrow(x, angle, speed, spin)
}

private fun filmBowl(c: BowlScene, dt: Float) {
    val r = c.run
    if (r == null) { c.man.follow(V3(0f, 1.45f, -2.7f), V3(0f, .1f, 9f), bowlZoom(Size(c.cam.w, c.cam.h)), dt, 3f); return }
    val (bx, by) = r.ball[c.index()]; val z = by.coerceAtMost(Bowling.LEN - 3.2f)
    c.man.follow(V3(bx * .3f, 1.15f - .25f * (z / Bowling.LEN), z - 2.6f), V3(bx * .2f, .15f, max(by + 6f, Bowling.LEN + .3f)), bowlZoom(Size(c.cam.w, c.cam.h)) * (1f + .25f * (by / Bowling.LEN)), dt, 2.6f)
}

/** The score sheet: ten frames for each player, marks and running totals. */
@Composable
private fun BowlCard(m: Modifier, s: BowlState, two: Boolean, endless: Boolean) = Surface(m, shape = RoundedCornerShape(24.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 8.dp) {
    Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(if (endless) "Endless  ·  Best ${s.best}  ·  Games ${s.games}" else if (two) "Two players  ·  ${s.won} to ${s.lost}" else "Level ${s.level}  ·  Beat the computer", color = Look.InkSoft, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.align(Alignment.CenterHorizontally))
        for (p in 0 until s.players) BowlRow(s, p, if (two) "P${p + 1}" else if (p == 0) "You" else "Comp", if (p == 0) BowlYou else BowlRival)
    }
}

@Composable
private fun BowlRow(s: BowlState, p: Int, name: String, col: Color) {
    val fr = Bowling.frames(s.rolls[p]); val on = s.turn == p && !s.over; val cur = Bowling.frameIndex(s.rolls[p])
    val large = androidx.compose.ui.platform.LocalDensity.current.fontScale >= 1.25f
    val total = Bowling.soFar(s.rolls[p])
    val frame = cur.coerceAtMost(9)
    val last = fr.getOrNull(frame)?.let { Bowling.marks(it, frame == 9).joinToString(" ") }.orEmpty()
    Row(Modifier.fillMaxWidth().height(38.dp).clip(RoundedCornerShape(12.dp)).background(if (on) col.copy(alpha = .14f) else Color.Transparent).border(if (on) 2.dp else 0.dp, if (on) col else Color.Transparent, RoundedCornerShape(12.dp)).padding(horizontal = 4.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        if (large) {
            Text(if (name == "Comp") "CPU" else name, Modifier.width(52.dp), color = col, fontSize = 12.sp, fontWeight = FontWeight.Black, maxLines = 1)
            Text("Frame ${frame + 1}", Modifier.weight(1f), color = Look.Ink, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(last, color = Look.InkSoft, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text("$total", Modifier.width(62.dp), fontSize = 15.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.End, maxLines = 1)
            return@Row
        }
        Text(name, Modifier.width(40.dp), color = col, fontSize = 11.sp, fontWeight = FontWeight.Black, maxLines = 1)
        for (i in 0 until 10) {
            val f = fr.getOrNull(i); val marks = f?.let { Bowling.marks(it, i == 9) } ?: emptyList()
            Column(Modifier.weight(if (i == 9) 1.35f else 1f).fillMaxHeight().padding(horizontal = 1.dp).clip(RoundedCornerShape(5.dp)).background(if (on && i == cur) Color.White else Look.CreamDeep.copy(alpha = .55f)), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceBetween) {
                Text(marks.joinToString(" "), fontSize = 10.sp, lineHeight = 12.sp, fontWeight = FontWeight.Bold, color = Look.InkSoft, maxLines = 1, textAlign = TextAlign.Center)
                Text(f?.total?.toString() ?: "", fontSize = 11.sp, lineHeight = 13.sp, fontWeight = FontWeight.Black, maxLines = 1)
            }
        }
        Text("${Bowling.soFar(s.rolls[p])}", Modifier.width(34.dp), fontSize = 15.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.End, maxLines = 1)
    }
}

// ==================== DRAWING ====================

private val bowlPath = Path()

private fun DrawScope.drawBowlAlley(c: BowlScene, arena: Arena?, s: BowlState) {
    val cam = c.cam; arena?.draw(this, cam, c.clock, c.joy); val L = Bowling.LEN; val H = Bowling.HALF
    // Neighbouring lanes, dimmer, so the alley goes on to both sides.
    for (k in listOf(-2, -1, 1, 2)) { val o = k * (2 * H + .52f); cam.ground(listOf(V3(o - H, 0f, -3f), V3(o + H, 0f, -3f), V3(o + H, 0f, L + 1f), V3(o - H, 0f, L + 1f)), bowlPath)?.let { drawPath(it, LaneMaple.lit(-.35f - .1f * abs(k))) }
        cam.ground(listOf(V3(o - H - .26f, 0f, -3f), V3(o - H, 0f, -3f), V3(o - H, 0f, L + 1f), V3(o - H - .26f, 0f, L + 1f)), bowlPath)?.let { drawPath(it, Color(0xFF2A2440)) } }
    // Approach and lane: long maple boards, glossy with the lamps in them.
    cam.ground(listOf(V3(-H, 0f, -4f), V3(H, 0f, -4f), V3(H, 0f, 0f), V3(-H, 0f, 0f)), bowlPath)?.let { drawPath(it, LaneMaple.lit(-.12f)) }
    val near = cam.at(V3(0f, 0f, 0f)); val far = cam.at(V3(0f, 0f, L))
    cam.ground(listOf(V3(-H, 0f, 0f), V3(H, 0f, 0f), V3(H, 0f, L + .9f), V3(-H, 0f, L + .9f)), bowlPath)?.let { drawPath(it, Brush.verticalGradient(listOf(LaneMaple.lit(.10f), LaneMaple, LaneMaple.lit(-.06f)), far.y, near.y)) }
    for (b in 1 until 39) { val x = -H + b * 2 * H / 39f; cam.line(this, V3(x, 0f, -4f), V3(x, 0f, L + .9f), .0018f, Color(0xFF8A5A2E).copy(alpha = if (b % 3 == 0) .35f else .16f)) }
    for (z in listOf(5f, 10f, 15f)) cam.ground(listOf(V3(-H * .6f, 0f, z - 1.5f), V3(H * .6f, 0f, z - 1.5f), V3(H * .6f, 0f, z + 1.5f), V3(-H * .6f, 0f, z + 1.5f)), bowlPath)?.let { drawPath(it, Color.White.copy(alpha = .06f)) }
    cam.line(this, V3(-H, .001f, 0f), V3(H, .001f, 0f), .012f, Color(0xFFD8312E))
    // Dots and the seven arrows.
    for (i in -3..3) { val x = i * 5 * 2 * H / 39f; cam.ground(listOf(V3(x, 0f, 4.4f), V3(x + .025f, 0f, 4.9f), V3(x - .025f, 0f, 4.9f)), bowlPath)?.let { drawPath(it, Color(0xFF6A3E1E)) }; for (j in listOf(2.1f)) { val p = V3(x, 0f, j); drawCircle(Color(0xFF6A3E1E), max(1f, cam.scale(p) * .009f), cam.at(p)) } }
    // Pin deck, a shade lighter, and the dark pit behind.
    cam.ground(listOf(V3(-H, 0f, L - .3f), V3(H, 0f, L - .3f), V3(H, 0f, L + .9f), V3(-H, 0f, L + .9f)), bowlPath)?.let { drawPath(it, Color(0xFFF2CF9A).copy(alpha = .55f)) }
    cam.ground(listOf(V3(-H - .3f, 0f, L + .9f), V3(H + .3f, 0f, L + .9f), V3(H + .3f, 0f, L + 1.6f), V3(-H - .3f, 0f, L + 1.6f)), bowlPath)?.let { drawPath(it, Color(0xFF0B0814)) }
    // The masking unit over the pit, lit in neon.
    cam.ground(listOf(V3(-H - 6f, .55f, L + 1.1f), V3(H + 6f, .55f, L + 1.1f), V3(H + 6f, 1.4f, L + 1.1f), V3(-H - 6f, 1.4f, L + 1.1f)), bowlPath)?.let { drawPath(it, Brush.horizontalGradient(listOf(Color(0xFF3A1670), Color(0xFF14104A), Color(0xFF3A1670)), cam.at(V3(-H - 6f, 1f, L + 1.1f)).x, cam.at(V3(H + 6f, 1f, L + 1.1f)).x)) }
    for ((i, colr) in listOf(Color(0xFFFF4FD8), Color(0xFF27E1F0), Color(0xFFFFD34D)).withIndex()) { val y = .74f + i * .2f; cam.line(this, V3(-H - 5.8f, y, L + 1.09f), V3(H + 5.8f, y, L + 1.09f), .02f, colr.copy(alpha = .8f), StrokeCap.Round); cam.line(this, V3(-H - 5.8f, y, L + 1.09f), V3(H + 5.8f, y, L + 1.09f), .06f, colr.copy(alpha = .15f), StrokeCap.Round) }
    // Gutters: rounded channels both sides, then the capping.
    for (side in listOf(-1f, 1f)) {
        val a = side * H; val b = side * (H + .235f)
        cam.ground(listOf(V3(a, 0f, -.2f), V3(b, 0f, -.2f), V3(b, 0f, L + .9f), V3(a, 0f, L + .9f)), bowlPath)?.let { drawPath(it, Brush.horizontalGradient(listOf(Color(0xFF3B3A4A), Color(0xFF8A8AA0), Color(0xFF3B3A4A)), cam.at(V3(a, 0f, 3f)).x, cam.at(V3(b, 0f, 3f)).x)) }
        cam.ground(listOf(V3(b, 0f, -4f), V3(b + side * .12f, 0f, -4f), V3(b + side * .12f, 0f, L + 1f), V3(b, 0f, L + 1f)), bowlPath)?.let { drawPath(it, Color(0xFF231C3A)) }
        cam.line(this, V3(b, .004f, -4f), V3(b, .004f, L + 1f), .012f, Color(0xFF27E1F0).copy(alpha = .6f))
    }
    // The aim line while swiping (early levels).
    if (c.preview.size > 1) for ((i, p) in c.preview.withIndex()) { val q = V3(p.first, .005f, p.second); drawCircle(Color.White.copy(alpha = .6f * (1f - i / c.preview.size.toFloat())), max(2f, cam.scale(q) * .02f), cam.at(q)) }
    // Pins and ball, back to front.
    val r = c.run; val i = c.index(); val sweep = c.clock - c.sweep
    class Thing(val far: Float, val draw: () -> Unit)
    val things = ArrayList<Thing>()
    for (k in 0 until 10) {
        if (!c.standing[k]) continue
        val px: Float; val py: Float; var tilt = 0f; var way = 0f
        if (r != null) { val q = r.pins[i]; px = q[k * 2]; py = q[k * 2 + 1]; if (r.fallAt[k] in 0..i) { tilt = ((i - r.fallAt[k]) / 26f).coerceIn(0f, 1f); way = r.fallWay[k] } } else { px = Bowling.Spots[k].first; py = Bowling.Spots[k].second }
        if (r != null && k in r.fell && sweep in 0f..1f) continue
        val p = V3(px, 0f, py); things += Thing(cam.far(p)) { drawPin(cam, p, tilt, way) }
    }
    val ball = if (r != null) r.ball[i].let { V3(it.first, if (r.gutter && abs(it.first) > Bowling.HALF) Bowling.BALL - .06f else Bowling.BALL, it.second) } else V3(0f, Bowling.BALL + .45f + .02f * sin(c.hand), -.35f)
    val roll = if (r != null) (r.ball[i].second / Bowling.BALL) else c.hand * .2f
    if (r == null || r.ball[i].second < Bowling.LEN + 1.1f) things += Thing(cam.far(ball)) { drawBowlingBall(cam, ball, roll, r == null) }
    for (t in things.sortedByDescending { it.far }) t.draw()
    // The sweep bar comes down and clears the fallen pins.
    if (sweep in 0f..1f) { val y = .35f * (1f - sin(sweep * BPI)) + .05f; cam.line(this, V3(-H - .1f, y, L + .6f - .8f * sin(sweep * BPI)), V3(H + .1f, y, L + .6f - .8f * sin(sweep * BPI)), .05f, Color(0xFF2A2440)) }
}

/** A white maple pin with two red stripes on its neck, standing or falling over towards [way]. */
private fun DrawScope.drawPin(cam: SportCamera, base: V3, tilt: Float, way: Float) {
    if (!cam.sees(base, .3f)) return
    val a = tilt * BPI / 2 * .96f; val dir = V3(cos(way), 0f, sin(way)); val axis = V3(dir.x * sin(a), cos(a), dir.z * sin(a))
    val b = cam.at(base); val top = cam.at(base + axis * .38f); val s = cam.scale(base + axis * .19f)
    val ax = top - b; val len = ax.getDistance().coerceAtLeast(1f); val u = ax / len; val side = Offset(-u.y, u.x)
    // The pin's outline as widths along its height (metres).
    val prof = listOf(0f to .026f, .03f to .046f, .09f to .060f, .15f to .055f, .21f to .036f, .25f to .023f, .29f to .026f, .33f to .031f, .36f to .026f, .38f to .0f)
    val scaleLen = len / .38f
    fun pt(h: Float, w: Float, sgn: Float) = b + u * (h * scaleLen) + side * (w * s * sgn)
    drawOval(Color.Black.copy(alpha = .28f), b - Offset(s * .07f, s * .02f) + (if (tilt > 0f) (cam.at(base + dir * (.38f * sin(a))) - b) * .5f else Offset.Zero), Size(s * .14f + abs(ax.x) * tilt * .8f, s * .045f))
    bowlPath.reset(); bowlPath.moveTo(pt(0f, .026f, 1f).x, pt(0f, .026f, 1f).y)
    for (k in 1 until prof.size) { val (h, w) = prof[k]; val (h0, w0) = prof[k - 1]; val m = pt((h + h0) / 2, (w + w0) / 2 * 1.04f, 1f); val e = pt(h, w, 1f); bowlPath.quadraticTo(m.x, m.y, e.x, e.y) }
    for (k in prof.size - 2 downTo 0) { val (h, w) = prof[k]; val (h0, w0) = prof[k + 1]; val m = pt((h + h0) / 2, (w + w0) / 2 * 1.04f, -1f); val e = pt(h, w, -1f); bowlPath.quadraticTo(m.x, m.y, e.x, e.y) }
    bowlPath.close()
    drawPath(bowlPath, Brush.linearGradient(listOf(Color(0xFFFFFFFF), Color(0xFFF1EEE6), Color(0xFFB9B4AA)), b + side * (s * .06f), b - side * (s * .06f)))
    for (h in listOf(.245f, .275f)) drawLine(Color(0xFFD8312E), pt(h, .025f, 1f), pt(h, .025f, -1f), max(1f, s * .008f))
    drawPath(bowlPath, Color.Black.copy(alpha = .18f), style = Stroke(max(.8f, s * .002f)))
}

private fun DrawScope.drawBowlingBall(cam: SportCamera, p: V3, roll: Float, held: Boolean) {
    if (!cam.sees(p, .2f)) return
    val c = cam.at(p); val r = cam.scale(p) * Bowling.BALL; val g = cam.at(p.copy(y = 0f))
    drawOval(Color.Black.copy(alpha = if (held) .18f else .38f), g - Offset(r * 1.1f, r * .25f), Size(r * 2.2f, r * .5f))
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(0f to Color(0xFFB98CFF), .5f to Color(0xFF5B2BC4), 1f to Color(0xFF1C0B4A), center = c - Offset(r * .35f, r * .4f), radius = r * 1.5f), r, c)
    // A swirl in the cover, and the three holes turning as it rolls towards the pins.
    for (k in 0..2) { val a = roll * .7f + k * 2.1f; drawArc(Color(0xFF27E1F0).copy(alpha = .22f), a * 57f, 70f, false, c - Offset(r * .7f, r * .7f), Size(r * 1.4f, r * 1.4f), style = Stroke(r * .12f)) }
    val sp = -roll; val y = sin(sp); val z = cos(sp)
    if (z > -.1f) for ((dx, dy) in listOf(-.18f to 0f, .18f to 0f, 0f to .32f)) { val o = c + Offset(dx * r, -(y * .45f + dy * z) * r); drawCircle(Color(0xFF0A0418).copy(alpha = z.coerceIn(0f, 1f)), r * .10f * (.5f + .5f * z), o) }
    drawOval(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White.copy(alpha = .8f), Color.Transparent), c - Offset(r * .38f, r * .45f), r * .35f), c - Offset(r * .72f, r * .74f), Size(r * .7f, r * .55f))
}

// ==================== HOW TO PLAY AND COVER ====================

private fun DrawScope.guideLane(c: BowlScene, eye: V3, to: V3, zoom: Float) {
    c.cam.zoom = zoom; c.cam.fit(size); c.cam.look(eye, to)
    drawRect(Brush.verticalGradient(listOf(Color(0xFF14104A), Color(0xFF2A1450))))
    drawBowlAlley(c, null, BowlState(1, 1))
}
private val guideStrike: BowlRun by lazy { Bowling.roll(List(10) { true }, Bowling.plan(List(10) { true })) }

internal val BowlingGuide = listOf(
    GuidePage("Swipe up to bowl", "Start your swipe where you want to stand, then flick up the lane. A faster swipe rolls faster.", 3.2f) { t, _ ->
        val c = BowlScene(); val k = glide(t, .2f, .9f); guideLane(c, V3(0f, 1.3f, -2.5f), V3(0f, .1f, 9f), 1.6f)
        val a = Offset(size.width * .5f, size.height * .92f); val p = a + Offset(-size.width * .03f, -size.height * .45f) * k
        if (t < 1.2f) { drawLine(Color.White.copy(alpha = .7f), a, p, 6.dp.toPx(), StrokeCap.Round); drawFinger(p, size.height * .16f, 1f - glide(t, 1f, 1.2f), true) }
    },
    GuidePage("Curve it to hook", "Bend your swipe and the ball spins: it runs straight on the oil, then hooks late into the pins.", 3.0f) { t, _ ->
        val c = BowlScene(); guideLane(c, V3(0f, 1.3f, -2.5f), V3(0f, .1f, 9f), 1.6f)
        val run = Bowling.roll(List(10) { false }, BowlThrow(.25f, -.01f, 7.5f, .8f)); val n = (run.ball.size * (t / 2.6f).coerceAtMost(1f)).toInt()
        for (j in 0 until n step 6) { val q = V3(run.ball[j].first, .005f, run.ball[j].second); drawCircle(Color(0xFFFFE27A), max(2f, c.cam.scale(q) * .025f), c.cam.at(q)) }
    },
    GuidePage("Hit the pocket", "Aim between the head pin and the one behind it. That is where strikes come from.", 3.0f) { t, _ ->
        val c = BowlScene(); c.run = guideStrike; val start = guideStrike.ball.indexOfFirst { it.second > Bowling.LEN - 1.6f }.coerceAtLeast(0); c.t = start / 120f + (t - .4f).coerceAtLeast(0f) * .7f
        guideLane(c, V3(.3f, .75f, Bowling.LEN - 2.4f), V3(0f, .1f, Bowling.LEN + .5f), 1.5f)
    },
    GuidePage("Ten frames, strikes count more", "A strike scores ten plus your next two balls; a spare ten plus the next one. Beat the computer's total.", 3.4f) { t, ink ->
        drawRect(Brush.verticalGradient(listOf(Color(0xFF221A52), Color(0xFF120E30))))
        val marks = listOf("X", "7 /", "9 -", "X", "X", "8 1", "X", "6 /", "X", "X X 9"); val totals = listOf(20, 39, 48, 76, 95, 104, 124, 144, 174, 203)
        val w = size.width * .17f; val h = w * 1.05f; val gap = size.width * .012f; val left = (size.width - 5 * w - 4 * gap) / 2
        for (i in 0 until 10) {
            val row = i / 5; val x = left + (i % 5) * (w + gap); val y = size.height * (.18f + row * .38f); val k = glide(t, .15f + i * .22f, .35f + i * .22f)
            drawRoundRect(Color(0xFFFFF6E6).copy(alpha = .25f + .75f * k), Offset(x, y), Size(w, h), CornerRadius(w * .12f))
            drawText(ink, "${i + 1}", Offset(x + w * .1f, y + h * .06f), TextStyle(Color(0xFF8A7AB8), fontSize = (w * .14f).toSp(), fontWeight = FontWeight.Bold))
            if (k > 0f) {
                val strike = marks[i].startsWith("X"); val m = ink.measure(marks[i], TextStyle(if (strike) Color(0xFFE0566B) else Color(0xFF3A2F6B), fontSize = (w * .22f).toSp(), fontWeight = FontWeight.Black))
                drawText(m, topLeft = Offset(x + w - m.size.width - w * .1f, y + h * .06f), alpha = k)
                val tt = ink.measure("${totals[i]}", TextStyle(Color(0xFF2A1F5C), fontSize = (w * .30f).toSp(), fontWeight = FontWeight.Black))
                drawText(tt, topLeft = Offset(x + (w - tt.size.width) / 2, y + h * .48f), alpha = glide(t, .3f + i * .22f, .5f + i * .22f))
            }
        }
    }
)

internal fun DrawScope.drawBowlingCover() {
    val h = min(size.width, size.height) * .9f; val c = center
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF5B2BC4), Color(0xFF14104A)), c - Offset(0f, h * .2f), h * .7f), h * .5f, c)
    val sc = BowlScene(); sc.cam.zoom = h / size.height * 2.2f; sc.cam.fit(size); sc.cam.look(V3(-.15f, .55f, Bowling.LEN - 1.7f), V3(0f, .22f, Bowling.LEN + .35f))
    val pins = Bowling.Spots.map { V3(it.first, 0f, it.second) }.sortedByDescending { sc.cam.far(it) }
    for ((i, p) in pins.withIndex()) drawPin(sc.cam, p, if (i % 4 == 1) .35f else 0f, if (i % 2 == 0) .4f else 2.6f)
    drawBowlingBall(sc.cam, V3(-.12f, Bowling.BALL, Bowling.LEN - .55f), 1.3f, false)
    drawCircle(Color.White.copy(alpha = .85f), h * .5f, c, style = Stroke(h * .022f))
}
