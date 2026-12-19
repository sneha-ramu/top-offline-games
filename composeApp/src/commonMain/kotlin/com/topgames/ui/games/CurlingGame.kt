package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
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
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/*
 * Curling: an indoor rink under rows of lights. The view starts low behind the hack, follows the stone down the sheet with
 * its sweepers, and rises over the house as it arrives. A small map of the house sits in the corner the whole time.
 */

private const val CurlPi = PI.toFloat()
private val CurlBlue = Color(0xFF2F6FE0)
private val CurlRed = Color(0xFFE0533A)
private val CurlKits = listOf(
    Kit(Color(0xFF2F6FE0), trousers = Color(0xFF1E2433), trim = Color.White, skin = Color(0xFFEDBE98), hair = Color(0xFF6B4423), hat = Hat.NONE, sleeves = true, shoes = Color(0xFF22242A)),
    Kit(Color(0xFFE0533A), trousers = Color(0xFF1E2433), trim = Color(0xFFFFE27A), skin = Color(0xFFB57A52), hair = Color(0xFF15110F), hat = Hat.CAP, hatColour = Color(0xFF26262C), sleeves = true, shoes = Color(0xFF22242A))
)

@Composable
internal fun CurlingGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val mode = boardMode(game.id, state)
    key(mode) { CurlingMatch(game, state, store, mode) }
}

private class CurlScene {
    var sim: CurlSim? = null; var clock = 0f; var started = 0f; var throwAt = -9f; var thrower = 0
    val cam = SportCamera(); val man = CameraMan(V3(0f, 2.4f, -4.5f), V3(0f, .4f, 26f), 1.6f)
    var brushPhase = 0f
    var sweeping = false; var sweepPower = 0f; var lastSweepSound = 0f; var lastSlide = 0f; var hits = 0
    var pullFrom: Offset? = null; var pullNow: Offset? = null; val pull = ArrayList<Pair<Long, Offset>>(); val brooms = ArrayList<Pair<Long, Float>>()
    var shout = ""; var shoutAt = -9f; var shoutColour = Color.White; var call = ""
    var counted: List<CurlStone> = emptyList(); var countedAt = -9f
    val motes = Motes(160)
    var botBroom = 0f; var botBroomAt = -9f; var botFrom = 0f
    /** Stones kept on the sheet while an end's count is shown. */
    var pending: List<CurlStone>? = null
    fun say(text: String, colour: Color, line: String = "") { shout = text; shoutColour = colour; call = line; shoutAt = clock }
}

@Composable
private fun CurlingMatch(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, mode: BoardMode) {
    val endless = mode == BoardMode.ENDLESS; val two = mode == BoardMode.FRIENDS; val slot = mode.slot(game.id)
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<CurlingState>(store, slot, session) { it.two == two && it.endless == (endless && !two) && (two || endless || it.level == level) }
    var now by remember(session) { mutableStateOf(saved ?: Curling.new(level, Random.nextInt(1, 1_000_000), endless && !two, two)) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, slot, session, inProgress = !finished) { now }
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer(); val sparks = remember(session) { Sparks() }
    val scene = remember(session) { CurlScene() }
    val clock = remember(session) { SportClock(1f / 60f) }
    var cheer by remember(session) { mutableStateOf<String?>(null) }
    var busy by remember(session) { mutableStateOf(false) }
    var thinking by remember(session) { mutableStateOf(false) }
    var note by remember(session) { mutableStateOf(0) }
    val header = BotSkillLevel.fromId(state.config.botSkillId).ordinal
    fun name(who: Int) = if (two) (if (who == 0) "Blue" else "Red") else if (who == 0) "You" else "Computer"
    fun skill() = (Curling.skill(now.level + if (endless) now.end / 2 else 0) + (header - 1) * .12f).coerceIn(0f, 1f)
    fun sound(file: String, gain: Float = 1f) = store.playClip(file, 0, gain)
    fun ready() = !thinking && canPlayNow(scene, now, two, finished, cheer, busy)
    val canPlay = ready()
    val goalLine = when {
        two -> "Two players · End ${now.end} of ${now.ends} · Most points wins"
        endless -> "Endless · End ${now.end} · Score in end after end"
        else -> "Level ${now.level} · End ${min(now.end, now.ends)} of ${now.ends} · Outscore the computer"
    }
    val intro = when {
        two -> "Blue and Red take turns · Nearest the middle scores"
        endless -> "Endless · Slide stones nearest the middle"
        else -> "Level ${now.level} · Win over ${now.ends} ends: nearest the middle scores"
    }

    fun matchOver(s: CurlingState) {
        val w = s.winner
        if (two) scope.launch {
            delay(1200); cheer = "${name(w)} wins the match ${s.score[w]}–${s.score[1 - w]}"; store.playEffect(FoleyEffect.SUGAR_WIN)
            for (i in 0..5) sparks.burst(Offset(140f + i * 120f, 420f), listOf(CurlBlue, CurlRed, Color.White)[i % 3], 70f, 12)
            delay(2400); cheer = null; now = Curling.nextMatch(now, Random.nextInt(1, 1_000_000)); busy = false; scene.started = scene.clock
        } else {
            finished = true
            scope.launch {
                delay(1600)
                if (w == 0) store.recordVaultWin(game, 100 + (s.score[0] - s.score[1]) * 40 + level * 10, "Match won ${s.score[0]}–${s.score[1]}", Curling.stars(s))
                else store.recordVaultLoss(game, "Lost ${s.score[0]}–${s.score[1]}", "Draw into the rings with gentle weight, and sweep to carry it on")
            }
        }
    }

    fun settled() {
        val sim = scene.sim ?: return; val before = now; val result = sim.result(); scene.sim = null
        val thrown = sim.stone
        if (thrown != null && !thrown.out && !thrown.touched && thrown.z < Curling.HOG) { scene.say("Short of the line", Color.White, "A stone must pass the far red line"); sound("crowd_ooh.wav", .5f) }
        else if (thrown != null && thrown.out && !thrown.touched) scene.say("Through the house", Color.White, "Too heavy: it slid out of play")
        else if (thrown != null && !thrown.out && Curling.inHouse(CurlStone(thrown.team, thrown.x, thrown.z))) {
            val d = Curling.distance(CurlStone(thrown.team, thrown.x, thrown.z))
            if (d < .35f) { scene.say("On the button!", Color(0xFFFFD45E)); sound("crowd_cheer.wav", .6f) } else if (sim.hits > 0) scene.say("Good hit", Color.White) else scene.say("In the house", Color(0xFFB8E4FF))
        } else if (sim.hits > 0 && sim.outs.any { it.team != (thrown?.team ?: -1) }) { scene.say("Takeout!", Color(0xFFFFD45E)); sound("crowd_clap.wav", .6f) }
        val n = Curling.settle(before, result)
        if (n.end != before.end) {
            // The end is over: show what counted, then clear the sheet.
            val (team, pts) = Curling.count(result)
            scene.counted = result.filter { Curling.inHouse(it) && it.team == team }.sortedBy { Curling.distance(it) }.take(pts); scene.countedAt = scene.clock
            busy = true; scene.pending = result; now = n
            scope.launch {
                delay(900)
                val text = if (pts == 0) "A blank end" else "${name(team)} ${if (two || team == 0) "score" else "scores"} $pts"
                cheer = text; sound(if (team == 0 || two) "crowd_clap.wav" else "crowd_ooh.wav", .7f)
                if (pts > 0 && (team == 0 || two)) for (i in 0..3) sparks.burst(Offset(200f + i * 160f, 380f), if (team == 0) CurlBlue else CurlRed, 60f, 10)
                // The stones stay on the sheet while it is told; then the new end.
                delay(2200); cheer = null; scene.counted = emptyList(); scene.pending = null
                if (endless) store.updateVaultBestScore(game, n.score[0])
                if (n.winner >= 0) matchOver(n) else { busy = false; scene.started = scene.clock }
            }
        } else { now = n; busy = false }
    }

    fun throwStone(team: Int, weight: Float, broom: Float, curl: Int) {
        val s = now; val sim = CurlSim(s.stones); sim.throwStone(team, weight, broom, curl)
        scene.sim = sim; scene.throwAt = scene.clock; scene.thrower = team; scene.hits = 0; scene.sweeping = false; scene.sweepPower = 0f
        sound("curl_release.wav"); sound("curl_slide.wav", .8f); scene.lastSlide = scene.clock; haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    fun shoot(weight: Float) {
        if (!ready()) return
        if (weight < .05f) {
            scene.say("Swipe up", Color.White, "Slide farther, then lift")
            return
        }
        val s = now
        throwStone(s.thrower, weight, s.broom, s.curl)
    }
    fun setBroom(x: Float) { if (ready()) now = now.copy(broom = x.coerceIn(-Curling.HALF + .2f, Curling.HALF - .2f)) }
    fun flip() { if (ready()) { store.playTap(); now = now.copy(curl = -now.curl) } }

    // The computer's turn: think, show the broom, throw.
    LaunchedEffect(now.thrower, now.thrown, now.end, busy, cheer, two, finished) {
        if (two || finished || busy || cheer != null || now.thrower != 1 || scene.sim != null || now.winner >= 0) return@LaunchedEffect
        thinking = true
        try {
            delay(700)
            val s = now; val k = skill(); val plan = withContext(Dispatchers.Default) { CurlBot(1, k, Random.nextInt()).plan(s) }
            scene.botFrom = s.broom; scene.botBroom = plan.broom; scene.botBroomAt = scene.clock
            now = now.copy(broom = plan.broom, curl = plan.curl)
            delay(1100)
            throwStone(1, plan.weight, plan.broom, plan.curl)
        } finally { thinking = false }
    }

    SportLoop(clock, true) { dt ->
        val c = scene; c.clock += dt; c.motes.step(dt)
        val sim = c.sim
        if (sim != null) {
            val mine = two || c.thrower == 0
            val sweep = if (mine && c.sweeping) 1f else 0f
            c.sweepPower += (sweep - c.sweepPower) * min(1f, dt * 8f)
            val sweeping = if (!two && c.thrower == 1) .7f else c.sweepPower
            c.brushPhase = (c.brushPhase + dt * (2.6f + 11f * sweeping)) % (2f * CurlPi)
            repeat(4) { sim.step(dt * Curling.PACE / 4f, c.sweepPower) }
            if (sim.hits > c.hits) { c.hits = sim.hits; sound("curl_clack.wav", (.4f + sim.hardest * .3f).coerceIn(.3f, 1f)); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                sim.bodies.filter { it.touched }.forEach { b -> repeat(4) { val a = c.motes.rng.nextFloat() * 6.28f; c.motes.add(b.x, b.z, cos(a) * .8f, sin(a) * .8f, .04f, .4f, Color.White) } } }
            val st = sim.stone
            if (st != null && st.moving) {
                val sp = hypot(st.vx, st.vz)
                if (c.clock - c.lastSlide > 1.7f && sp > .5f) { sound("curl_slide.wav", (sp / 3f).coerceIn(.25f, .8f)); c.lastSlide = c.clock }
                if (c.sweepPower > .5f && c.clock - c.lastSweepSound > .45f) { sound("curl_sweep.wav", .7f); c.lastSweepSound = c.clock }
                if (c.sweepPower > .3f && c.motes.rng.nextFloat() < .5f) c.motes.add(st.x + (c.motes.rng.nextFloat() - .5f) * .4f, st.z + .5f, (c.motes.rng.nextFloat() - .5f) * .6f, .4f, .025f, .5f, Color.White.copy(alpha = .8f))
            }
            if (!sim.moving && c.clock - c.throwAt > .6f) settled()
        }
        // What the note under the sheet says: 1 sweep, 2 sweeping, 0 nothing.
        val st0 = c.sim?.stone
        val nn = if (st0 != null && (two || c.thrower == 0) && st0.moving && !st0.touched) (if (c.sweeping) 2 else 1) else 0
        if (nn != note) note = nn
        // Camera: behind the hack to aim, after the stone, then up over the house.
        val st = sim?.stone; val tall = c.cam.h > c.cam.w
        if (st != null && !st.out) {
            val k = glide(st.z, 12f, 22f)
            val e = V3(st.x * .4f, 2.3f, st.z - 5.2f).to(V3(0f, 7.5f, Curling.TEE - 6.2f), k)
            val t = V3(st.x * .5f, .2f, st.z + 8f).to(V3(0f, 0f, Curling.TEE - .2f), k)
            c.man.follow(e, t, if (tall) 1.25f + .25f * k else 1.0f + .2f * k, dt, 2.6f)
        } else if (sim == null) {
            c.man.follow(V3(.78f, 3.05f, -8.5f), V3(0f, 0f, Curling.TEE - 6f), if (tall) 1.25f else 1.0f, dt, 2.2f)
        }
    }
    LaunchedEffect(session) { scene.started = scene.clock; scene.man.jump(V3(.78f, 3.05f, -8.5f), V3(0f, 0f, Curling.TEE - 6f), 1.25f) }

    SportTable(
        top = { m, _ ->
            val s = now; val left = s.left
            DuoCard(m, goalLine,
                Side(name(0), "${s.score[0]}", s.thrower == 0 && !s.endDone, CurlBlue) { CurlLeft(left[0], CurlBlue, s.hammer == 0) },
                Side(name(1), "${s.score[1]}", s.thrower == 1 && !s.endDone, CurlRed) { CurlLeft(left[1], CurlRed, s.hammer == 1) })
        },
        tools = { m, wide ->
            if (state.dailyModeActive) Spacer(m.height(1.dp))
            else ToolGrid(m, wide, { EndlessTool(it, store, game.id, endless, !finished && !busy) }, { FriendsTool(it, store, game.id, mode, ready = !finished && !busy) })
        }, slim = .5f, broad = 1.7f
    ) { _ ->
        Box(Modifier.fillMaxSize().sportFrame()) {
            Canvas(Modifier.fillMaxSize().semantics { contentDescription = "Curling. End ${now.end}. ${name(0)} ${now.score[0]}, ${name(1)} ${now.score[1]}. Tap the far end to place the broom, swipe up from the bottom and lift, hold to sweep" }
                .arcadeKeys { key, down ->
                    val keys = setOf(Key.Spacebar, Key.DirectionLeft, Key.DirectionRight, Key.DirectionUp, Key.DirectionDown, Key.T)
                    if (key !in keys) return@arcadeKeys false
                    when (key) {
                        Key.Spacebar -> if (scene.sim != null) scene.sweeping = down else if (down && canPlay) shoot(Curling.weightFor(Curling.TEE))
                        Key.DirectionLeft -> if (down) setBroom(now.broom - .1f)
                        Key.DirectionRight -> if (down) setBroom(now.broom + .1f)
                        Key.T -> if (down) flip()
                        else -> {}
                    }
                    true
                }
                .pointerInput(session) {
                    awaitPointerEventScope {
                        var kind = 0
                        while (true) {
                            val e = awaitPointerEvent(); val ch = e.changes.firstOrNull() ?: continue
                            if (ch.pressed && !ch.previousPressed) {
                                kind = when {
                                    scene.sim != null -> if (two || scene.thrower == 0) { scene.sweeping = true; 3 } else 0
                                    !ready() -> 0
                                    ch.position.y > size.height * .62f -> { scene.pullFrom = ch.position; scene.pullNow = ch.position; scene.pull.clear(); scene.pull += ch.uptimeMillis to ch.position; 2 }
                                    else -> { scene.brooms.clear(); 1 }
                                }
                            }
                            if (kind == 1 && ch.pressed) { val x = curlBroomAt(scene.cam, ch.position.x); scene.brooms += ch.uptimeMillis to x; if (scene.brooms.size > 40) scene.brooms.removeAt(0); setBroom(x) }
                            if (kind == 2 && ch.pressed) { scene.pullNow = ch.position; scene.pull += ch.uptimeMillis to ch.position; if (scene.pull.size > 40) scene.pull.removeAt(1) }
                            if (!ch.pressed && ch.previousPressed) {
                                when (kind) {
                                    1 -> scene.brooms.lastOrNull()?.let { setBroom(it.second) }
                                    2 -> { val from = scene.pullFrom ?: ch.position; val keep = ch.position
                                        val w = curlWeight(keep.y - from.y, size.width.toFloat(), size.height.toFloat()); scene.pullFrom = null; scene.pullNow = null; shoot(w) }
                                    3 -> scene.sweeping = false
                                }
                                kind = 0
                            }
                            ch.consume()
                        }
                    }
                }) {
                clock.frame
                drawCurling(scene, now, scene.pending, clock.blend, ink, two)
                val ct = scene.clock - scene.shoutAt
                drawShout(ink, scene.shout, ct, Offset(size.width / 2, size.height * .32f), min(size.width * .11f, size.height * .075f), scene.shoutColour, 1.8f)
                if (ct in .25f..2.1f && scene.call.isNotEmpty()) readableText(ink, scene.call, Offset(size.width / 2, size.height * .32f + min(size.width * .09f, size.height * .065f)), min(size.width * .048f, 18.dp.toPx()), Color.White, alpha = glide(ct, .25f, .45f) * (1f - glide(ct, 1.8f, 2.1f)))
                if (scene.sim == null) sport5Intro(ink, if (canPlay) "Aim above · Swipe below to throw" else intro, scene.clock - scene.started, .1f)
                if (canPlay && scene.sim == null && scene.pullFrom == null) {
                    val mid = Offset(size.width * .72f, size.height * .89f)
                    val height = min(38.dp.toPx(), size.height * .11f)
                    val width = min(size.width * .5f, 200.dp.toPx())
                    drawRoundRect(Color(0xEE173B65), mid - Offset(width / 2, height / 2), Size(width, height), CornerRadius(height / 2))
                    readableText(ink, "↑  Swipe to throw", mid, min(height * .42f, width * .1f), Color.White)
                }
            }
            if (canPlay) CurlTurnChip(Modifier.align(Alignment.BottomStart).fillMaxWidth(.46f).padding(8.dp), now.curl, canPlay) { flip() }
            SparkLayer(sparks, Modifier.fillMaxSize())
            Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
            if (note > 0) NotePill(if (note == 2) "Sweeping: further and straighter" else "Hold to sweep", Alignment.BottomCenter, 18.dp)
            else if (two && canPlay && cheer == null) NotePill("${name(now.thrower)} to throw", Alignment.TopCenter, 64.dp)
            else if (thinking) NotePill("The computer is reading the ice…", Alignment.TopCenter, 64.dp)
        }
    }
}

private fun canPlayNow(c: CurlScene, s: CurlingState, two: Boolean, finished: Boolean, cheer: String?, busy: Boolean) = c.sim == null && !finished && cheer == null && !busy && (two || s.thrower == 0)

/** The weight from how far the stone was dragged. */
internal fun curlWeight(dy: Float, w: Float, h: Float) = (abs(dy) / (min(w, h) * .44f) * 1.05f).coerceIn(0f, 1.05f)

/** Where across the sheet, at the tee line, a finger at [x] points. */
private fun curlBroomAt(cam: SportCamera, x: Float): Float {
    val a = cam.at(V3(-1f, 0f, Curling.TEE)).x; val b = cam.at(V3(1f, 0f, Curling.TEE)).x
    return if (abs(b - a) < 1f) 0f else (-1f + 2f * (x - a) / (b - a))
}

@Composable
private fun CurlLeft(n: Int, col: Color, hammer: Boolean) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
    Canvas(Modifier.height(12.dp).width(64.dp)) { for (i in 0 until 4) { val c = Offset(size.height * (.55f + i * 1.3f), size.height / 2); drawCircle(if (i < n) Color(0xFF8C8F96) else Color.Black.copy(alpha = .08f), size.height * .48f, c); if (i < n) drawCircle(col, size.height * .26f, c) } }
    if (hammer) Text("Last stone", fontSize = 11.sp, lineHeight = 13.sp, fontWeight = FontWeight.Bold, color = Look.InkSoft, maxLines = 1)
}

/** Which way the stone turns, and so which way it curls. */
@Composable
private fun CurlTurnChip(modifier: Modifier, curl: Int, ready: Boolean, onFlip: () -> Unit) {
    Row(modifier.shadow(8.dp, RoundedCornerShape(20.dp)).clip(RoundedCornerShape(20.dp)).background(Look.Cream).clickable(enabled = ready) { onFlip() }.padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Canvas(Modifier.size(26.dp)) {
            val r = size.width * .38f; val c = center
            drawArc(Look.Accent, if (curl > 0) -200f else -340f, 220f, false, c - Offset(r, r), Size(2 * r, 2 * r), style = Stroke(size.width * .11f, cap = StrokeCap.Round))
            val endA = (if (curl > 0) 20f else -160f) * CurlPi / 180f; val tip = c + Offset(cos(endA) * r, sin(endA) * r); val d = if (curl > 0) 1f else -1f
            drawPath(Path().apply { moveTo(tip.x + d * size.width * .14f, tip.y - size.width * .02f); lineTo(tip.x - d * size.width * .06f, tip.y - size.width * .16f); lineTo(tip.x - d * size.width * .06f, tip.y + size.width * .14f); close() }, Look.Accent)
        }
        Column {
            Text(if (curl > 0) "Curls right" else "Curls left", color = Look.Ink, fontSize = 14.sp, lineHeight = 16.sp, fontWeight = FontWeight.Black, maxLines = 1)
            Text("Tap to turn", color = Look.InkSoft, fontSize = 11.sp, lineHeight = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

// ==================== DRAWING ====================

private val curlPath = Path()
private fun SportCamera.rect(x0: Float, z0: Float, x1: Float, z1: Float) = ground(listOf(V3(x0, 0f, z0), V3(x1, 0f, z0), V3(x1, 0f, z1), V3(x0, 0f, z1)), curlPath)
private fun SportCamera.disc(x: Float, z: Float, r: Float, y: Float = 0f, n: Int = 40) = ground(List(n) { i -> val a = i * 2 * CurlPi / n; V3(x + cos(a) * r, y, z + sin(a) * r) }, curlPath)

private fun DrawScope.drawCurling(c: CurlScene, s: CurlingState, pending: List<CurlStone>?, blend: Float, ink: TextMeasurer, two: Boolean) {
    val cam = c.cam; cam.mid = .42f; c.man.set(cam, size); val night = Look.dark
    // The hall: a dark wall and roof with rows of lights.
    val hz = cam.horizon
    drawRect(Brush.verticalGradient(listOf(Color(0xFF151B2E), Color(0xFF2A3350), Color(0xFF3C4766)), 0f, hz.coerceAtLeast(1f)), size = Size(size.width, hz.coerceIn(0f, size.height) + 2f))
    for (row in 0 until 9) { val z = -4f + row * 6f; for (x in listOf(-6f, 0f, 6f)) { val p = V3(x, 7.5f, z); if (!cam.sees(p, 1f)) continue; val o = cam.at(p); val s0 = cam.scale(p); drawRoundRect(Color(0xFFE8F1FF), o - Offset(s0 * 1.4f, s0 * .18f), Size(s0 * 2.8f, s0 * .36f), CornerRadius(s0 * .1f)); drawCircle(Color.White.copy(alpha = .10f), s0 * 3f, o) } }
    // The far wall with the club's banner.
    cam.ground(listOf(V3(-16f, 0f, 46f), V3(16f, 0f, 46f), V3(16f, 6f, 46f), V3(-16f, 6f, 46f)), curlPath)?.let { drawPath(it, Brush.verticalGradient(listOf(Color(0xFF2C3554), Color(0xFF1C2238)), cam.at(V3(0f, 6f, 46f)).y, cam.at(V3(0f, 0f, 46f)).y)) }
    cam.ground(listOf(V3(-7f, 2.2f, 45.9f), V3(7f, 2.2f, 45.9f), V3(7f, 3.6f, 45.9f), V3(-7f, 3.6f, 45.9f)), curlPath)?.let { drawPath(it, Color(0xFF2F6FE0)) }
    if (cam.sees(V3(0f, 2.9f, 45.8f), 2f)) readableText(ink, "ICE CLUB", cam.at(V3(0f, 2.9f, 45.8f)), cam.scale(V3(0f, 2.9f, 45.8f)) * 1f, Color.White)
    // Ice: neighbouring sheets beyond the dividers, then ours. Lines start just in front of the camera, never behind it.
    val near = max(-10f, cam.eye.z + 1.2f)
    cam.rect(-16f, -12f, 16f, 46f)?.let { drawPath(it, Color(0xFFDCE8F2)) }
    for (k in listOf(-1, 1)) {
        val ox = k * (Curling.HALF * 2 + .4f)
        cam.disc(ox, Curling.TEE, Curling.HOUSE)?.let { drawPath(it, Color(0xFF9EB8DA)) }; cam.disc(ox, Curling.TEE, 1.22f)?.let { drawPath(it, Color(0xFFE9F0F7)) }; cam.disc(ox, Curling.TEE, .61f)?.let { drawPath(it, Color(0xFFE2A3A3)) }
        cam.line(this, V3(ox - Curling.HALF - .2f, .01f, near), V3(ox - Curling.HALF - .2f, .01f, 45f), .05f, Color(0xFF6B7A90))
        cam.line(this, V3(ox - Curling.HALF, .01f, Curling.HOG), V3(ox + Curling.HALF, .01f, Curling.HOG), .1f, Color(0xFFD58A8A))
    }
    cam.rect(-Curling.HALF, -10f, Curling.HALF, 45f)?.let { drawPath(it, Brush.verticalGradient(listOf(Color(0xFFF2F7FB), Color(0xFFE6EEF6)), cam.at(V3(0f, 0f, 40f)).y, size.height)) }
    // Light pools on the ice.
    for (row in 0 until 8) { val p = V3(0f, 0f, -2f + row * 6f); if (!cam.sees(p, 1f)) continue; val o = cam.at(p); val s0 = cam.scale(p); drawOval(Color.White.copy(alpha = .55f), o - Offset(s0 * 1.2f, s0 * .25f), Size(s0 * 2.4f, s0 * .5f)) }
    // Lines and the house.
    val ln = Color(0xFF2A3A55)
    cam.line(this, V3(0f, .005f, max(-8f, near)), V3(0f, .005f, Curling.BACK + 2f), .025f, ln, alpha = .6f)
    cam.line(this, V3(-Curling.HALF, .005f, 0f), V3(Curling.HALF, .005f, 0f), .1f, Color(0xFFD23B3B))
    cam.line(this, V3(-Curling.HALF, .005f, Curling.HOG), V3(Curling.HALF, .005f, Curling.HOG), .1f, Color(0xFFD23B3B))
    cam.disc(0f, Curling.TEE, Curling.HOUSE)?.let { drawPath(it, Color(0xFF2F6FCF)) }
    cam.disc(0f, Curling.TEE, 1.22f)?.let { drawPath(it, Color(0xFFF7FAFD)) }
    cam.disc(0f, Curling.TEE, .61f)?.let { drawPath(it, Color(0xFFD23B3B)) }
    cam.disc(0f, Curling.TEE, .15f)?.let { drawPath(it, Color(0xFFF7FAFD)) }
    cam.line(this, V3(-Curling.HALF, .006f, Curling.TEE), V3(Curling.HALF, .006f, Curling.TEE), .02f, ln, alpha = .7f)
    cam.line(this, V3(-Curling.HALF, .006f, Curling.BACK), V3(Curling.HALF, .006f, Curling.BACK), .03f, ln, alpha = .7f)
    // The hack, behind the start.
    cam.rect(-.35f, -3.4f, .35f, -3.1f)?.let { drawPath(it, Color(0xFF26262C)) }
    // Pebble glints close by.
    run { val r = Random(7); repeat(80) { val p = V3((r.nextFloat() - .5f) * 4.6f, 0f, r.nextFloat() * 40f - 4f); if (cam.sees(p, 1f)) { val k = .5f + .5f * sin(c.clock * 2f + it); drawCircle(Color.White.copy(alpha = .35f * k), max(cam.scale(p) * .012f, .8f), cam.at(p)) } } }

    // Everything standing on the ice, far first.
    val items = ArrayList<Pair<Float, () -> Unit>>()
    val sim = c.sim
    val bodies: List<Triple<Int, V3, Boolean>> = if (sim != null) sim.bodies.filter { !it.out }.map { b -> Triple(b.team, V3(b.px + (b.x - b.px) * blend, 0f, b.pz + (b.z - b.pz) * blend), b.thrown) }
        else (pending ?: s.stones).map { Triple(it.team, V3(it.x, 0f, it.z), false) }
    for ((team, p, _) in bodies) items += cam.far(p) to { drawStone(cam, p, team, c.counted.any { abs(it.x - p.x) < .01f && abs(it.z - p.z) < .01f } && c.clock - c.countedAt < 3.2f, c.clock) }
    // The skip at the far end holds the broom where to aim.
    val skipTeam = if (sim != null) c.thrower else s.thrower
    run {
        val bx = if (c.botBroomAt > 0f && c.clock - c.botBroomAt < 1f) c.botFrom + (s.broom - c.botFrom) * glide(c.clock - c.botBroomAt, 0f, .8f) else s.broom
        val place = V3(bx, 0f, Curling.TEE + 1.25f)
        items += cam.far(place) to { drawFigure(cam, place, CurlPi, CurlSkip, CurlKits[skipTeam], dim = if (night) .06f else 0f); drawBroom(cam, place, CurlPi, CurlSkip, V3(0f, .01f, 1.25f), skipTeam) }
    }
    // Thrower and sweepers.
    val st = sim?.stone
    if (st != null) {
        val t = c.clock - c.throwAt
        val rise = glide(t, .78f, 1.83f)
        val slide = V3(-.1f, 0f, -.78f + 2.78f * (1f - exp(-1.22f * t)))
        val delivery = CurlSlide.mix(Moves.idle(c.clock), rise)
        items += cam.far(slide) to { drawFigure(cam, slide, 0f, delivery, CurlKits[c.thrower], dim = if (night) .06f else 0f) }
        if (!st.out) for (side in listOf(-1f, 1f)) {
            // Alternate inside/outside steps by distance travelled, not elapsed
            // time. Sweeping the brush faster never resets a planted foot.
            val working = if (!two && c.thrower == 1 && st.moving) .7f else c.sweepPower
            val sweep = sin(c.brushPhase + side * 1.3f) * (.18f + .82f * working)
            val stride = st.z / 2.55f + side * .23f
            val stp = V3(st.x + side * .85f, 0f, st.z + .65f + side * .23f)
            val pose = curlSweep(stride, side, sweep, working)
            items += cam.far(stp) to { drawFigure(cam, stp, -side * CurlPi / 2, pose, CurlKits[c.thrower], dim = if (night) .06f else 0f); drawBroom(cam, stp, -side * CurlPi / 2, pose, V3(sweep * .22f, .01f, .73f), c.thrower) }
        }
    } else if (!s.endDone && c.pullFrom != null) {
        // Pulled back: the thrower crouches in the hack.
        val weight = c.pullFrom?.let { from -> c.pullNow?.let { curlWeight(it.y - from.y, size.width, size.height) } } ?: 0f
        val place = V3(-.10f, 0f, -2.38f - weight * 1.2f)
        items += cam.far(place) to { drawFigure(cam, place, 0f, CurlSlide, CurlKits[s.thrower], dim = if (night) .06f else 0f) }
    }
    // The stone waiting at the start.
    if (sim == null && c.pending == null && s.winner < 0) {
        val w = c.pullFrom?.let { f -> c.pullNow?.let { n -> curlWeight(n.y - f.y, size.width, size.height) } } ?: 0f
        val p = V3(0f, 0f, -1.6f - w * 1.2f)
        items += cam.far(p) to { drawStone(cam, p, s.thrower, false, c.clock) }
    }
    items.sortByDescending { it.first }; items.forEach { it.second() }
    c.motes.each { m -> val q = V3(m.x, .03f, m.y); if (cam.sees(q, .5f)) drawCircle(m.color.copy(alpha = (1f - m.k) * m.color.alpha), max(cam.scale(q) * m.r, 1f), cam.at(q)) }
    if (night) drawRect(Color(0xFF0B1230).copy(alpha = .12f))

    // Aim line from the start to the broom, curving the way the stone will.
    if (sim == null && c.pending == null && s.winner < 0) {
        var last: Offset? = null
        for (i in 0..30) { val k = i / 30f; val z = -1f + (Curling.TEE + 1f) * k; val x = s.broom * k; val q = V3(x, .01f, z); if (!cam.sees(q, .8f)) { last = null; continue }; val o = cam.at(q); if (last != null && i % 2 == 0) drawLine(Color(0xFF2F6FE0).copy(alpha = .45f), last, o, max(cam.scale(q) * .035f, 1.5f), StrokeCap.Round); last = o }
        val w = c.pullFrom?.let { f -> c.pullNow?.let { n -> curlWeight(n.y - f.y, size.width, size.height) } }
        if (w != null) drawCurlMeter(w, ink)
    }
    drawHouseMap(c, bodies.map { it.first to it.second }, ink)
}

private val CurlSkip = Pose(hip = V3(0f, .82f, -.05f), lean = V3(0f, .48f, .16f), lh = V3(-.08f, .78f, .42f), rh = V3(.06f, .52f, .52f), lf = V3(-.16f, .07f, 0f), rf = V3(.16f, .07f, .04f), nod = -.1f)
private val CurlSlide = Pose(hip = V3(0f, .42f, -.1f), lean = V3(0f, .36f, .34f), lh = V3(-.55f, .30f, .25f), rh = V3(.10f, .14f, .78f), lf = V3(-.18f, .06f, -.95f), rf = V3(.06f, .07f, .28f), nod = -.3f)
internal fun curlSweep(stride: Float, side: Float, brush: Float, effort: Float): Pose {
    fun step(sign: Float): V3 {
        val raw = stride + if (sign == side) 0f else .5f
        val at = raw - kotlin.math.floor(raw)
        val push = min(1f, at * 2f)
        val lift = max(0f, at * 2f - 1f)
        val shift = .48f * (1f - 2f * push + 2f * lift * lift * (3f - 2f * lift))
        return V3(.15f * sign + side * shift, .074f + .14f * sin(lift * CurlPi), sign * .075f)
    }
    return Pose(hip = V3(.065f * brush, .76f + .028f * cos(stride * 4 * CurlPi) - .08f * effort, -.1f),
        lean = V3(.06f * brush, .37f - .08f * effort, .32f + .04f * effort),
        lh = V3(-.12f + brush * .10f, .88f - .14f * effort, .34f),
        rh = V3(.01f + brush * .18f, .57f - .08f * effort, .5f),
        lf = step(-1f), rf = step(1f), turn = brush * .32f, hipTurn = -.11f * brush, nod = -.43f)
}

/** A broom from the figure's hands to [head] (in the figure's own space). */
private fun DrawScope.drawBroom(cam: SportCamera, place: V3, facing: Float, pose: Pose, head: V3, team: Int) {
    val c = cos(facing); val sn = sin(facing)
    fun world(p: V3) = place + V3(p.x * c + p.z * sn, p.y, -p.x * sn + p.z * c)
    val hand = world(pose.v(8).to(pose.v(11), .5f)); val h = world(head)
    if (!cam.sees(hand, .5f) || !cam.sees(h, .5f)) return
    cam.line(this, hand, h, .03f, Color(0xFF2B2E36))
    val a = world(head + V3(-.17f, 0f, 0f)); val b = world(head + V3(.17f, 0f, 0f))
    cam.line(this, a, b, .09f, if (team == 0) Color(0xFF1E4FAE) else Color(0xFFB2382A), StrokeCap.Round)
}

/** A granite stone with its coloured handle. */
private fun DrawScope.drawStone(cam: SportCamera, p: V3, team: Int, counted: Boolean, time: Float) {
    if (!cam.sees(p, .4f)) return
    val r = Curling.R; val top = .11f
    if (counted) cam.disc(p.x, p.z, r * 1.9f, .002f, 24)?.let { drawPath(it, Color(0xFFFFD45E).copy(alpha = .45f + .3f * sin(time * 6f))) }
    cam.disc(p.x + .03f, p.z + .03f, r * 1.05f, .001f, 20)?.let { drawPath(it, Color.Black.copy(alpha = .18f)) }
    val n = 24
    cam.disc(p.x, p.z, r, .01f, n)?.let { drawPath(it, Color(0xFF55585F)) }
    // Body: from the bottom ring up to the top ring, drawn as a stack of rings.
    for (k in 1..4) cam.disc(p.x, p.z, r * (1f - .02f * k), top * k / 4f, n)?.let { drawPath(it, lerp(Color(0xFF5E6168), Color(0xFF8A8E96), k / 4f)) }
    cam.disc(p.x, p.z, r * .82f, top + .002f, n)?.let { drawPath(it, Color(0xFF9DA1A9)) }
    cam.disc(p.x, p.z, r * .55f, top + .004f, n)?.let { drawPath(it, if (team == 0) CurlBlue else CurlRed) }
    // The handle.
    val h0 = V3(p.x, top + .06f, p.z - r * .35f); val h1 = V3(p.x, top + .06f, p.z + r * .55f)
    cam.line(this, V3(p.x, top, p.z - r * .2f), h0, .02f, (if (team == 0) CurlBlue else CurlRed).lit(-.25f))
    cam.line(this, h0, h1, .035f, if (team == 0) CurlBlue.lit(.1f) else CurlRed.lit(.1f), StrokeCap.Round)
    val shine = cam.at(V3(p.x - r * .3f, top + .005f, p.z - r * .2f)); drawCircle(Color.White.copy(alpha = .35f), max(cam.scale(p) * r * .18f, 1f), shine)
}

/** The weight meter beside the pulled stone: guard, draw and hit bands. */
private fun DrawScope.drawCurlMeter(w: Float, ink: TextMeasurer) {
    val u = density; val x = size.width - 26f * u; val y0 = size.height * .9f; val y1 = size.height * .42f
    fun y(v: Float) = y0 + (y1 - y0) * (v / 1.05f)
    drawRoundRect(Color.Black.copy(alpha = .45f), Offset(x - 11f * u, y1 - 6f * u), Size(22f * u, y0 - y1 + 12f * u), CornerRadius(11f * u))
    val bands = listOf(0f to Curling.weightFor(Curling.HOG + .3f), Curling.weightFor(Curling.HOG + .3f) to Curling.weightFor(Curling.TEE - Curling.HOUSE - .4f), Curling.weightFor(Curling.TEE - Curling.HOUSE - .4f) to Curling.weightFor(Curling.BACK + .6f), Curling.weightFor(Curling.BACK + .6f) to 1.05f)
    val cols = listOf(Color(0xFF7A8090), Color(0xFF7BC0FF), Color(0xFF7BE07B), Color(0xFFFF8A5A))
    bands.forEachIndexed { i, (a, b) -> drawRect(cols[i].copy(alpha = .8f), Offset(x - 7f * u, y(b)), Size(14f * u, y(a) - y(b))) }
    val m = y(w); drawRoundRect(Color.White, Offset(x - 13f * u, m - 3f * u), Size(26f * u, 6f * u), CornerRadius(3f * u))
    readableText(ink, Curling.weightName(w), Offset(x - 58f * u, m), 14f * u, Color.White)
}

/** The house from straight above, top right, with every stone. */
private fun DrawScope.drawHouseMap(c: CurlScene, stones: List<Pair<Int, V3>>, ink: TextMeasurer) {
    val u = density; val r = min(size.width * .17f, 72f * u); val o = Offset(size.width - r - 12f * u, r + 12f * u); val k = r / 2.4f
    drawCircle(Color.Black.copy(alpha = .3f), r + 3f * u, o + Offset(2f * u, 3f * u))
    clipPath(Path().apply { addOval(androidx.compose.ui.geometry.Rect(o, r)) }) {
        drawCircle(Color(0xFFEAF1F7), r, o)
        drawCircle(Color(0xFF2F6FCF), Curling.HOUSE * k, o); drawCircle(Color(0xFFF7FAFD), 1.22f * k, o); drawCircle(Color(0xFFD23B3B), .61f * k, o); drawCircle(Color(0xFFF7FAFD), .15f * k, o)
        drawLine(Color(0xFF2A3A55).copy(alpha = .5f), o - Offset(r, 0f), o + Offset(r, 0f), 1f * u); drawLine(Color(0xFF2A3A55).copy(alpha = .5f), o - Offset(0f, r), o + Offset(0f, r), 1f * u)
        for ((team, p) in stones) {
            // Seen from the hack: further is up.
            val q = o + Offset(p.x * k, -(p.z - Curling.TEE) * k)
            if ((q - o).getDistance() > r + 8f * u) continue
            drawCircle(Color.Black.copy(alpha = .25f), Curling.R * k * 1.1f, q + Offset(1f * u, 1.5f * u))
            drawCircle(Color(0xFF8C8F96), Curling.R * k * 1.15f, q); drawCircle(if (team == 0) CurlBlue else CurlRed, Curling.R * k * .7f, q)
            if (c.counted.any { abs(it.x - p.x) < .01f && abs(it.z - p.z) < .01f }) drawCircle(Color(0xFFFFD45E), Curling.R * k * 1.6f, q, style = Stroke(2f * u))
        }
    }
    drawCircle(Color.White.copy(alpha = .9f), r, o, style = Stroke(2.2f * u))
}

// ==================== GUIDE AND COVER ====================

private fun DrawScope.guideSheet(t: Float) {
    val w = size.width; val h = size.height
    drawRect(Color(0xFFE6EEF6))
    drawLine(Color(0xFFD23B3B), Offset(0f, h * .62f), Offset(w, h * .62f), h * .012f)
    val c = Offset(w / 2, h * .25f)
    drawCircle(Color(0xFF2F6FCF), w * .26f, c); drawCircle(Color(0xFFF7FAFD), w * .17f, c); drawCircle(Color(0xFFD23B3B), w * .085f, c); drawCircle(Color(0xFFF7FAFD), w * .02f, c)
}
private fun DrawScope.guideStone(at: Offset, s: Float, team: Int) { drawCircle(Color.Black.copy(alpha = .2f), s, at + Offset(s * .12f, s * .15f)); drawCircle(Color(0xFF8C8F96), s, at); drawCircle(if (team == 0) CurlBlue else CurlRed, s * .6f, at); drawLine(Color.White.copy(alpha = .6f), at - Offset(0f, s * .3f), at + Offset(0f, s * .4f), s * .2f, StrokeCap.Round) }

internal val CurlingGuide = listOf(
    GuidePage("Swipe up and let go", "Start near the bottom. Swipe up to the Draw mark and lift. A longer swipe sends the stone farther.", 4.2f) { t, _ ->
        guideSheet(t); val w = size.width; val h = size.height; val k = glide(t, .3f, 1.6f) * (1f - glide(t, 1.8f, 1.9f)); val go = glide(t, 1.85f, 3.8f)
        val p = Offset(w / 2 + w * .05f * sin(go * CurlPi), h * (.88f - .12f * k) - h * .63f * (1f - (1f - go) * (1f - go)))
        guideStone(p, w * .06f, 0); if (t < 1.9f) drawFinger(p + Offset(0f, w * .05f), w * .16f, 1f, true)
    },
    GuidePage("Place the broom to aim", "Tap the far end and the skip moves the broom there. The stone sets off straight at it, then curls.", 4f) { t, _ ->
        guideSheet(t); val w = size.width; val h = size.height; val x = w * (.5f + .18f * sin(t * 1.5f)); val b = Offset(x, h * .25f)
        drawLine(Color(0xFF2B2E36), b, b + Offset(0f, -h * .1f), w * .012f); drawLine(Color(0xFF1E4FAE), b - Offset(w * .05f, 0f), b + Offset(w * .05f, 0f), w * .03f, StrokeCap.Round)
        for (i in 0..10) if (i % 2 == 0) drawLine(Color(0xFF2F6FE0).copy(alpha = .5f), Offset(w / 2 + (x - w / 2) * i / 10f, h * (.9f - .65f * i / 10f)), Offset(w / 2 + (x - w / 2) * (i + 1) / 10f, h * (.9f - .65f * (i + 1) / 10f)), 4f, StrokeCap.Round)
        guideStone(Offset(w / 2, h * .9f), w * .06f, 0); drawFinger(b + Offset(0f, w * .06f), w * .16f, 1f, true)
    },
    GuidePage("Hold to sweep", "While your stone slides, hold a finger down: the sweepers brush the ice so it slides further and curls less.", 4f) { t, _ ->
        guideSheet(t); val w = size.width; val h = size.height; val k = glide(t, 0f, 3.6f); val p = Offset(w / 2 + w * .06f * k * k, h * (.9f - .62f * (1f - (1f - k) * (1f - k))))
        guideStone(p, w * .06f, 0)
        for (s in listOf(-1f, 1f)) { val q = p + Offset(s * w * .1f * (1f + .3f * sin(t * 18f)), -w * .1f); drawLine(Color(0xFF1E4FAE), q - Offset(w * .04f, 0f), q + Offset(w * .04f, 0f), w * .025f, StrokeCap.Round) }
        drawFinger(Offset(w * .8f, h * .75f), w * .16f, 1f, true)
    },
    GuidePage("Nearest the middle scores", "After all stones, the side nearest the middle scores one for each stone closer than the other side's best.", 4.4f) { t, ink ->
        guideSheet(t); val w = size.width; val h = size.height; val c = Offset(w / 2, h * .25f)
        guideStone(c + Offset(w * .03f, w * .02f), w * .045f, 0); guideStone(c + Offset(-w * .1f, w * .06f), w * .045f, 0); guideStone(c + Offset(w * .16f, -w * .05f), w * .045f, 1)
        if (t > 1.2f) { drawCircle(Color(0xFFFFD45E), w * .07f, c + Offset(w * .03f, w * .02f), style = Stroke(5f)); drawCircle(Color(0xFFFFD45E), w * .07f, c + Offset(-w * .1f, w * .06f), style = Stroke(5f)) }
        if (t > 2f) readableText(ink, "Blue scores 2", Offset(w / 2, h * .72f), w * .08f, Color.White)
    }
)

internal fun DrawScope.drawCurlingCover() {
    val w = size.width; val h = size.height
    drawRect(Brush.verticalGradient(listOf(Color(0xFF1C2440), Color(0xFF3B4A75), Color(0xFFDCE8F2), Color(0xFFF2F7FB)), 0f, h))
    val c = Offset(w * .5f, h * .42f)
    drawOval(Color(0xFF2F6FCF), Offset(c.x - w * .42f, c.y - h * .12f), Size(w * .84f, h * .24f)); drawOval(Color(0xFFF7FAFD), Offset(c.x - w * .28f, c.y - h * .08f), Size(w * .56f, h * .16f))
    drawOval(Color(0xFFD23B3B), Offset(c.x - w * .14f, c.y - h * .04f), Size(w * .28f, h * .08f)); drawOval(Color(0xFFF7FAFD), Offset(c.x - w * .035f, c.y - h * .01f), Size(w * .07f, h * .02f))
    drawLine(Color(0xFFD23B3B), Offset(0f, h * .75f), Offset(w, h * .73f), h * .012f)
    fun stone(at: Offset, s: Float, col: Color) {
        drawOval(Color.Black.copy(alpha = .22f), Offset(at.x - s * 1.05f, at.y + s * .05f), Size(s * 2.1f, s * .9f))
        drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF8A8E96), Color(0xFF55585F)), at.y - s * .3f, at.y + s * .35f), Offset(at.x - s, at.y - s * .3f), Size(s * 2f, s * .62f), CornerRadius(s * .3f))
        drawOval(Color(0xFF9DA1A9), Offset(at.x - s * .92f, at.y - s * .62f), Size(s * 1.84f, s * .7f)); drawOval(col, Offset(at.x - s * .5f, at.y - s * .48f), Size(s, s * .4f))
        drawRoundRect(col.lit(.1f), Offset(at.x - s * .1f, at.y - s * .72f), Size(s * .9f, s * .18f), CornerRadius(s * .09f))
    }
    stone(Offset(w * .62f, h * .40f), w * .1f, CurlRed); stone(Offset(w * .38f, h * .45f), w * .1f, CurlBlue); stone(Offset(w * .48f, h * .82f), w * .17f, CurlBlue)
    for (i in 0 until 5) drawLine(Color.White.copy(alpha = .6f - i * .1f), Offset(w * .48f, h * (.74f - i * .05f)), Offset(w * (.48f - .01f * i), h * (.70f - i * .05f)), w * .012f, StrokeCap.Round)
}
