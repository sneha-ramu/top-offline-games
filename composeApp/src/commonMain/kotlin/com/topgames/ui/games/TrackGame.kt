package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.PointerId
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/*
 * Track Meet: a side view down the home straight of a full stadium. Tap left, right, left, right to run; press, hold and let go
 * to jump or throw. Rivals run beside you in their lanes, and their best jumps and throws stand as flags to beat.
 */

private const val TrackPi = PI.toFloat()
private val TrackBlue = Color(0xFF2F6FE0)
private val TrackRed = Color(0xFFE0533A)
private val TrackGold = Color(0xFFF2C230)
private val TrackSilver = Color(0xFFC9D1DA)
private val TrackBronze = Color(0xFFD08A4E)
private const val LANE = 1.22f
private val TrackKits = listOf(
    Kit(TrackBlue, trousers = Color(0xFF1C2B55), trim = Color.White, skin = Color(0xFFEDBE98), hair = Color(0xFF3A2416), hat = Hat.NONE, shorts = true, shoes = Color(0xFFFF7A3D), number = 1),
    Kit(TrackRed, trousers = Color(0xFF3A1714), trim = Color(0xFFFFE27A), skin = Color(0xFFB57A52), hair = Color(0xFF15110F), hat = Hat.NONE, shorts = true, shoes = Color(0xFF39D17A), number = 2)
)
private val TrackRivalKits = listOf(
    Kit(Color(0xFF2BAE66), trousers = Color(0xFF15402A), skin = Color(0xFF9A6440), hat = Hat.NONE, shorts = true, shoes = Color.White, number = 3),
    Kit(Color(0xFF8E5BD6), trousers = Color(0xFF2C1A4A), skin = Color(0xFFF0C39B), hair = Color(0xFFD9A441), hat = Hat.NONE, shorts = true, shoes = Color(0xFF222222), number = 4),
    Kit(Color(0xFFF2A33A), trousers = Color(0xFF4A2A0C), skin = Color(0xFF6F4530), hat = Hat.NONE, shorts = true, shoes = Color.White, number = 5)
)
private val TrackWords = listOf("Track Meet", "Personal best", "Lane 4", "Fair play", "Go for gold", "Photo finish")

@Composable
internal fun TrackGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val mode = boardMode(game.id, state)
    key(mode) { TrackMeet(game, state, store, mode) }
}

private var trackStandsCache: Pair<TextMeasurer, Sport5Stadium>? = null
private fun trackStands(ink: TextMeasurer): Sport5Stadium = trackStandsCache?.takeIf { it.first === ink }?.second
    ?: run {
        val bays = List(20) { i -> val a = -60f + i * 11f; Bay(a, 17f, a + 11f, 17f) }
        Sport5Stadium(bays, listOf(V3(-20f, 0f, 30f), V3(40f, 0f, 30f), V3(100f, 0f, 30f), V3(150f, 0f, 30f)), listOf(TrackBlue, TrackRed, Color(0xFFF3F0E8)), TrackWords, ink, 32f, .85f)
    }.also { trackStandsCache = ink to it }

private class TrackScene(ink: TextMeasurer) {
    var run: TrackRun? = null; var clock = 0f; var started = 0f; var runAt = 0f; var snap = true
    val cam = SportCamera(); val man = CameraMan(V3(0f, 2.8f, -10f), V3(4f, 1f, 4f), 1.3f)
    val stands = trackStands(ink)
    var shout = ""; var shoutAt = -9f; var shoutColour = Color.White; var call = ""
    val motes = Motes(140)
    var feet = BooleanArray(2); var footAt = FloatArray(2) { -9f }; var action = false
    var lastEvents = 0; var said = 0
    fun say(text: String, colour: Color, line: String = "") { shout = text; shoutColour = colour; call = line; shoutAt = clock }
}

@Composable
private fun TrackMeet(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, mode: BoardMode) {
    val endless = mode == BoardMode.ENDLESS; val two = mode == BoardMode.FRIENDS; val slot = mode.slot(game.id)
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<TrackState>(store, slot, session) { it.two == two && it.endless == (endless && !two) && (two || endless || it.level == level) }
    var now by remember(session) { mutableStateOf(saved ?: Athletics.new(level, Random.nextInt(1, 1_000_000), endless && !two, two)) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, slot, session, inProgress = !finished) { now }
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer(); val sparks = remember(session) { Sparks() }
    val scene = remember(session) { TrackScene(ink) }
    val clock = remember(session) { SportClock(1f / 120f) }
    var cheer by remember(session) { mutableStateOf<String?>(null) }
    var waiting by remember(session) { mutableStateOf(false) }
    val latest by rememberUpdatedState(now)
    fun name(who: Int) = if (two) (if (who == 0) "Blue" else "Red") else "You"
    val event = now.event
    val rivals = remember(now.event, now.round, now.level, now.seed, two) { if (two) emptyList() else Athletics.rivals(now.event, Athletics.strength(now), now.seed) }
    val rivalNames = remember(now.round, now.level) { val r = Random(now.level * 7 + now.round); Athletics.RivalNames.shuffled(r).take(3) }
    fun sound(file: String, gain: Float = 1f) = store.playClip(file, 0, gain)
    val goalLine = when {
        two -> "Two players · ${event.title} · Best mark wins"
        endless -> "Endless · ${event.title} · Event ${now.round + 1}"
        else -> "Level ${now.level} · ${event.title} · Win a medal"
    }
    val intro = when (event) {
        TrackEvent.SPRINT -> "Tap left, right, left, right to run"
        TrackEvent.HURDLES -> "Alternate feet · Jump when the ring appears"
        TrackEvent.LONG_JUMP -> "Run up, hold Jump · Let go before the board"
        TrackEvent.JAVELIN -> "Run up, hold Throw · Let go before the line"
    }.let { if (two) "${name(now.turn)}: $it" else "Level ${now.level} · $it".takeIf { !endless } ?: it }

    fun newRun() { val e = latest.event; scene.run = TrackRun(e, if (e.run) 2.6f + Random.nextFloat() * .7f else .4f); scene.runAt = scene.clock; scene.lastEvents = 0; scene.said = 0; scene.started = scene.clock; scene.snap = true; waiting = false }
    LaunchedEffect(session) { if (latest.done) { now = Athletics.next(latest, Random.nextInt(1, 1_000_000)) }; newRun() }

    fun eventOver(s: TrackState) {
        if (two) {
            val a = s.best(0); val b = s.best(1); val w = when { a == null && b == null -> -1; b == null -> 0; a == null -> 1; a == b -> -1; Athletics.better(s.event, a, b) -> 0; else -> 1 }
            scope.launch {
                delay(1500); cheer = if (w < 0) "A tie in the ${s.event.title}" else "${name(w)} wins the ${s.event.title}!"; store.playEffect(FoleyEffect.SUGAR_WIN)
                for (i in 0..5) sparks.burst(Offset(140f + i * 120f, 420f), listOf(TrackGold, if (w == 1) TrackRed else TrackBlue, Color.White)[i % 3], 70f, 12)
                delay(2300); cheer = null; now = Athletics.next(latest, Random.nextInt(1, 1_000_000)); newRun()
            }
            return
        }
        val place = Athletics.place(s.event, s.best(0), rivals)
        val word = when (place) { 1 -> "Gold!"; 2 -> "Silver!"; 3 -> "Bronze!"; else -> "Fourth place" }
        if (endless) scope.launch {
            delay(1500); cheer = "$word ${s.event.title}"; if (place <= 3) { store.playEffect(FoleyEffect.SUGAR_WIN); for (i in 0..5) sparks.burst(Offset(140f + i * 120f, 420f), listOf(TrackGold, TrackSilver, TrackBronze)[min(place - 1, 2)], 70f, 12) }
            delay(2300); cheer = null; val n = Athletics.next(latest, Random.nextInt(1, 1_000_000)); store.updateVaultBestScore(game, n.medals[0] * 3 + n.medals[1] * 2 + n.medals[2]); now = n; newRun()
        } else {
            finished = true
            scope.launch {
                delay(1700)
                if (place <= 3) store.recordVaultWin(game, 100 + (4 - place) * 60 + level * 10, "$word ${s.event.title}", Athletics.stars(place))
                else store.recordVaultLoss(game, "Fourth place", when (s.event) { TrackEvent.SPRINT -> "Tap left and right in turn, quick and even"; TrackEvent.HURDLES -> "Jump a stride before each hurdle"; TrackEvent.LONG_JUMP -> "Hold Jump a little before the board and let go at a low angle"; TrackEvent.JAVELIN -> "Run fast, hold Throw and let go before the line, near 38°" })
            }
        }
    }

    fun runDone(r: TrackRun) {
        waiting = true
        val m = r.mark ?: -1f; val s = latest
        val e = s.event
        when {
            m < 0f -> { scene.say("Foul", Color(0xFFFF9A8A), if (e == TrackEvent.LONG_JUMP) "Take off before the board's end" else "Throw before the white line"); sound("crowd_ooh.wav", .7f) }
            else -> {
                val rec = s.records[e.ordinal]; val pb = !two && (rec == 0f || Athletics.better(e, m, rec))
                val place = if (two) 0 else Athletics.place(e, m, rivals)
                val word = if (two) Athletics.show(e, m) else when (place) { 1 -> "Gold pace!"; 2 -> "Silver pace"; 3 -> "Bronze pace"; else -> Athletics.show(e, m) }
                scene.say(if (two) Athletics.show(e, m) else Athletics.show(e, m), if (place == 1) TrackGold else Color.White, if (pb && rec > 0f) "New personal best!" else if (!two) word else "")
                sound(if (place in 1..2 || pb) "crowd_cheer.wav" else "crowd_clap.wav", .7f)
                if (pb && rec > 0f) for (i in 0..3) sparks.burst(Offset(220f + i * 140f, 360f), TrackGold, 60f, 10)
            }
        }
        scope.launch {
            delay(2000)
            val n = Athletics.mark(latest, m); now = n
            if (n.done) eventOver(n) else newRun()
        }
    }

    fun tap(foot: Int) {
        val r = scene.run ?: return; if (waiting || finished || cheer != null) return
        scene.feet[foot] = true; scene.footAt[foot] = scene.clock
        if (!r.tap(foot)) {
            scene.say("False start!", Color(0xFFFF9A8A), "Wait for the clap"); sound("ref_whistle.wav", .6f); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            waiting = true; scope.launch { delay(1600); newRun() }
        } else if (r.t >= r.clapAt) sound("track_step.wav", .35f)
    }
    fun press() { val r = scene.run ?: return; if (waiting || finished || cheer != null) return; scene.action = true; r.press() }
    fun release() { val r = scene.run ?: return; scene.action = false; val was = r.thrown; r.release(); if (r.thrown && !was) sound("javelin_throw.wav") }

    SportLoop(clock, true) { dt ->
        val c = scene; c.clock += dt; c.motes.step(dt)
        val r = c.run ?: return@SportLoop
        val before = r.t; val wasAir = r.air; val wasFin = r.finished
        val previousX = r.x
        r.step(dt)
        // Move with the runner. The spring now smooths only changes in framing, so it
        // cannot trail a fast sprinter by several metres on narrow screens.
        if (r.event.run && !c.snap) {
            val stride = V3(r.x - previousX, 0f, 0f)
            c.man.eye += stride
            c.man.to += stride
        }
        if (r.event.run && before < r.clapAt && r.t >= r.clapAt) { sound("track_clap.wav"); sound("crowd_go.wav", .5f); c.say("Go!", Color.White) }
        if (!r.event.run && before < r.clapAt && r.t >= r.clapAt) c.say("Go when ready", Color.White)
        if (r.events > c.lastEvents) { c.lastEvents = r.events; sound("track_hurdle.wav"); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
        if (wasAir && !r.air && r.event == TrackEvent.LONG_JUMP) { sound("beach_sand.wav"); repeat(18) { val a = c.motes.rng.nextFloat() * TrackPi; c.motes.add(r.x, .1f, cos(a) * 2.2f, sin(a) * 2.6f, .05f, .7f, Color(0xFFE9D29A), pull = -8f) } }
        if (r.event == TrackEvent.JAVELIN && r.thrown && r.mark != null && !wasFin) { sound("javelin_land.wav"); val (jx, _, _) = r.javelin(); repeat(10) { val a = c.motes.rng.nextFloat() * TrackPi; c.motes.add(jx, .1f, cos(a) * 1.5f, sin(a) * 2f, .05f, .6f, Color(0xFF6FA845), pull = -8f) } }
        if (!wasFin && r.finished) runDone(r)
        // Camera alongside the athlete; out wide for the javelin's flight.
        val tall = c.cam.h > c.cam.w; val lz = trackLaneZ(r.event)
        val follow = if (r.event == TrackEvent.JAVELIN && r.thrown) r.javelin().first else r.x
        val far = if (r.event == TrackEvent.JAVELIN && r.thrown) 19f else if (tall) 8.2f else 9.5f
        val lead = when {
            r.event.run -> trackLead(c.cam.w / c.cam.h, r.v)
            r.event == TrackEvent.JAVELIN && r.thrown -> 2f
            else -> (if (tall) 2.6f else 4.4f) * (.35f + .65f * (r.v / 6f).coerceIn(0f, 1f))
        }
        val eye = V3(follow + lead - 1.2f, if (r.event == TrackEvent.JAVELIN && r.thrown) 4.5f else 2.4f, lz - far); val to = V3(follow + lead, .95f, lz + 1.5f)
        // A new attempt starts with the camera already by the athlete, not flying back from the last throw.
        if (c.snap) { c.snap = false; c.man.jump(eye, to, if (tall) 1.05f else 1.25f) } else c.man.follow(eye, to, if (tall) 1.05f else 1.25f, dt, 4f)
    }

    SportTable(
        top = { m, _ ->
            val s = now
            if (two) DuoCard(m, goalLine,
                Side(name(0), Athletics.show(s.event, s.best(0)), s.turn == 0 && !s.done, TrackBlue) { TrackTries(s.marks[0], s.tries, s.event) },
                Side(name(1), Athletics.show(s.event, s.best(1)), s.turn == 1 && !s.done, TrackRed) { TrackTries(s.marks[1], s.tries, s.event) })
            else TrackBoard(m, goalLine, s, rivals, rivalNames)
        },
        tools = { m, wide ->
            if (state.dailyModeActive) Spacer(m.height(1.dp))
            else ToolGrid(m, wide, { EndlessTool(it, store, game.id, endless, !finished && cheer == null) }, { FriendsTool(it, store, game.id, mode, ready = !finished && cheer == null) })
        }, slim = .5f, broad = 1.8f
    ) { _ ->
        Box(Modifier.fillMaxSize().sportFrame()) {
            Canvas(Modifier.fillMaxSize().semantics { contentDescription = "Track Meet, ${event.title}. ${if (event == TrackEvent.HURDLES) "Alternate the left and right pads. Use the centre Jump pad just before each hurdle." else if (event.run) "Tap the left and right pads in turn to run" else "Run up, then hold the middle button and let go"}" }
                .arcadeKeys { key, down ->
                    when (key) {
                        Key.DirectionLeft, Key.Z -> { if (down) tap(0) else scene.feet[0] = false; true }
                        Key.DirectionRight, Key.X -> { if (down) tap(1) else scene.feet[1] = false; true }
                        Key.Spacebar, Key.DirectionUp -> { if (down) press() else release(); true }
                        else -> false
                    }
                }
                .pointerInput(session) {
                    awaitPointerEventScope {
                        val owner = HashMap<PointerId, Int>()
                        while (true) {
                            val e = awaitPointerEvent()
                            for (ch in e.changes) {
                                if (ch.pressed && !ch.previousPressed) {
                                    val pads = trackPads(size.width.toFloat(), size.height.toFloat(), density, latest.event)
                                    val k = if (pads.third != null && (ch.position - pads.third!!.first).getDistance() < pads.third!!.second * 1.25f) 2 else if (ch.position.x < size.width / 2f) 0 else 1
                                    owner[ch.id] = k; if (k == 2) press() else tap(k)
                                }
                                if (!ch.pressed && ch.previousPressed) { when (owner.remove(ch.id)) { 2 -> release(); 0 -> scene.feet[0] = false; 1 -> scene.feet[1] = false; else -> {} } }
                                ch.consume()
                            }
                        }
                    }
                }) {
                clock.frame
                val r = scene.run
                if (r != null) drawTrack(scene, r, latest, rivals, rivalNames, two, ink, clock.step * clock.blend)
                val ct = scene.clock - scene.shoutAt
                drawShout(ink, scene.shout, ct, Offset(size.width / 2, size.height * .30f), min(size.width * .12f, size.height * .08f), scene.shoutColour, 1.8f)
                if (ct in .25f..2.1f && scene.call.isNotEmpty()) readableText(ink, scene.call, Offset(size.width / 2, size.height * .30f + min(size.width * .10f, size.height * .07f)), min(size.width * .05f, 19.dp.toPx()), Color.White, alpha = glide(ct, .25f, .45f) * (1f - glide(ct, 1.8f, 2.1f)))
                sport5Intro(ink, intro, scene.clock - scene.started, .2f)
            }
            SparkLayer(sparks, Modifier.fillMaxSize())
            Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
        }
    }
}

private fun trackLaneZ(e: TrackEvent) = if (e.run) 3.5f * LANE else 2f

/** Left pad, right pad and, for jumps and throws, the middle button: centre and radius. */
private fun trackPads(w: Float, h: Float, density: Float, e: TrackEvent): Triple<Pair<Offset, Float>, Pair<Offset, Float>, Pair<Offset, Float>?> {
    val r = min(min(w, h) * .14f, 58f * density); val y = h - r - 16f * density
    val left = Offset(r + 16f * density, y) to r; val right = Offset(w - r - 16f * density, y) to r
    val mid = if (e == TrackEvent.SPRINT) null else Offset(w / 2, y - r * .1f) to r * .95f
    return Triple(left, right, mid)
}

@Composable
private fun TrackTries(marks: List<Float>, tries: Int, e: TrackEvent) = Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
    for (i in 0 until tries) { val m = marks.getOrNull(i); Text(if (m == null) "·" else if (m < 0f) "Foul" else Athletics.show(e, m).substringBefore(' '), Modifier.clip(CircleShape).background(Look.Ink.copy(alpha = .1f)).padding(horizontal = 7.dp, vertical = 1.dp), fontSize = 12.sp, lineHeight = 14.sp, fontWeight = FontWeight.Black, maxLines = 1) }
}

/** The leaderboard: you and three rivals, best first, with medal colours. */
@Composable
private fun TrackBoard(modifier: Modifier, title: String, s: TrackState, rivals: List<Float>, names: List<String>) = Surface(modifier, shape = RoundedCornerShape(24.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 8.dp) {
    Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, color = Look.InkSoft, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        val mine = s.best(0)
        val all = (rivals.mapIndexed { i, v -> Triple(names[i], v, false) } + Triple("You", mine ?: Float.NaN, true)).sortedWith(compareBy { if (it.second.isNaN()) Float.MAX_VALUE else if (s.event.run) it.second else -it.second })
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            all.forEachIndexed { i, (n, v, me) ->
                val medal = if (v.isNaN()) Look.CreamDeep else when (i) { 0 -> TrackGold; 1 -> TrackSilver; 2 -> TrackBronze; else -> Look.CreamDeep }
                Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(if (me) TrackBlue.copy(alpha = .16f) else Look.CreamDeep).padding(horizontal = 6.dp, vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(Modifier.size(10.dp).clip(CircleShape).background(medal))
                        Text(n, fontSize = 12.sp, lineHeight = 14.sp, fontWeight = if (me) FontWeight.Black else FontWeight.Bold, maxLines = 1)
                    }
                    Text(if (v.isNaN()) (if (s.tries > 1) "${s.marks[0].size}/${s.tries}" else "–") else Athletics.show(s.event, v), fontSize = 14.sp, lineHeight = 17.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

// ==================== DRAWING ====================

private val trackPath = Path()
private fun SportCamera.flatT(x0: Float, z0: Float, x1: Float, z1: Float, y: Float = 0f) = ground(listOf(V3(x0, y, z0), V3(x1, y, z0), V3(x1, y, z1), V3(x0, y, z1)), trackPath)

private val TrackCrouch = Pose(hip = V3(0f, .62f, -.25f), lean = V3(0f, .30f, .40f), lh = V3(-.22f, .05f, .42f), rh = V3(.22f, .05f, .42f), lf = V3(-.12f, .07f, -.55f), rf = V3(.12f, .1f, .05f), nod = -.5f)
private val TrackSet = Pose(hip = V3(0f, .86f, -.3f), lean = V3(0f, .22f, .48f), lh = V3(-.22f, .05f, .45f), rh = V3(.22f, .05f, .45f), lf = V3(-.12f, .07f, -.6f), rf = V3(.12f, .1f, .05f), nod = -.3f)
internal fun trackLead(aspect: Float, speed: Float): Float =
    .4f + 1.36f * aspect.coerceIn(.5f, 1.6f) * (.35f + .65f * (speed / 6f).coerceIn(0f, 1f))

// Rivals follow a distance-based arc centred on the hurdle. The player's height comes from TrackRun.
internal fun hurdleHeight(offset: Float): Float {
    val phase = offset / 1.55f
    return .295f * (1f - phase * phase).coerceAtLeast(0f)
}

internal fun hurdlePoseWeight(height: Float) = glide(height, 0f, .21f)

// Time to the bar, so the cue moves closer when a runner is getting back up to speed.
internal fun hurdleTakeoff(distance: Float, speed: Float): Boolean =
    speed > .5f && distance / speed in 0.13f..0.4f

private val TrackHurdle = Pose(hip = V3(0f, .98f, 0f), lean = V3(0f, .40f, .30f), lh = V3(-.3f, .95f, -.1f), rh = V3(.25f, 1.0f, .55f), lf = V3(-.35f, .55f, -.45f), rf = V3(.05f, .75f, .75f), nod = -.2f)
private val TrackFly = Pose(hip = V3(0f, .95f, 0f), lean = V3(0f, .48f, -.08f), lh = V3(-.35f, 1.65f, .2f), rh = V3(.35f, 1.65f, .2f), lf = V3(-.1f, .65f, .55f), rf = V3(.1f, .7f, .6f), nod = .2f)
private val TrackSit = Pose(hip = V3(0f, .3f, -.1f), lean = V3(0f, .45f, .2f), lh = V3(-.3f, .55f, .55f), rh = V3(.3f, .55f, .55f), lf = V3(-.12f, .08f, .65f), rf = V3(.12f, .08f, .65f), nod = .1f)
private val TrackCarry = Pose(hip = V3(0f, .9f, 0f), lean = V3(0f, .5f, .08f), lh = V3(-.25f, 1.05f, .35f), rh = V3(.24f, 1.62f, -.35f), lf = V3(-.11f, .07f, 0f), rf = V3(.11f, .07f, 0f))
private val TrackDraw = Pose(hip = V3(0f, .86f, -.1f), lean = V3(0f, .48f, -.12f), hipTurn = .5f, turn = .9f, lh = V3(-.2f, 1.25f, .55f), rh = V3(.3f, 1.55f, -.75f), lf = V3(-.2f, .07f, .45f), rf = V3(.15f, .07f, -.45f))
private val TrackThrow = Pose(hip = V3(0f, .88f, .1f), lean = V3(0f, .45f, .25f), turn = -.4f, lh = V3(-.35f, .9f, -.1f), rh = V3(.2f, 1.2f, .7f), lf = V3(-.1f, .07f, .5f), rf = V3(.2f, .3f, -.4f), nod = -.1f)

private fun DrawScope.drawTrack(c: TrackScene, r: TrackRun, s: TrackState, rivals: List<Float>, names: List<String>, two: Boolean, ink: TextMeasurer, frac: Float) {
    val cam = c.cam; c.man.set(cam, size); val night = Look.dark; val e = r.event
    c.stands.sky(this, cam, c.clock, night)
    c.stands.draw(this, cam, c.clock, if (r.finished && (r.mark ?: -1f) > 0f) .8f else .1f, night)
    // Ground: grass everywhere, the red track in front of the stands.
    cam.flatT(-80f, -40f, 200f, 16f)?.let { drawPath(it, if (night) Color(0xFF2F6B36) else Color(0xFF4E9A3F)) }
    for (i in -8..20) cam.flatT(i * 10f, 10.5f, i * 10f + 5f, 16f)?.let { drawPath(it, Color.White.copy(alpha = .05f)) }
    val trackCol = if (night) Color(0xFFA9452F) else Color(0xFFC75B3D)
    cam.flatT(-60f, -.4f, 180f, 8f * LANE + .4f)?.let { drawPath(it, trackCol) }
    // Lane lines.
    for (l in 0..8) cam.line(this, V3(-60f, .005f, l * LANE), V3(180f, .005f, l * LANE), .05f, Color.White.copy(alpha = .9f))
    if (e.run) {
        // Start and finish.
        val start = if (e == TrackEvent.HURDLES) -10f else 0f
        cam.line(this, V3(start, .006f, 0f), V3(start, .006f, 8 * LANE), .06f, Color.White)
        cam.flatT(Athletics.FINISH, 0f, Athletics.FINISH + .12f, 8 * LANE)?.let { drawPath(it, Color.White) }
        for (i in 0 until 16) cam.flatT(Athletics.FINISH + .12f + (i % 2) * .3f, i * LANE * .5f, Athletics.FINISH + .42f + (i % 2) * .3f, (i + 1) * LANE * .5f)?.let { drawPath(it, Color(0xFF1A1A1A)) }
        for (side in listOf(-.6f, 8 * LANE + .6f)) { val b = V3(Athletics.FINISH, 0f, side); cam.line(this, b, V3(Athletics.FINISH, 2.4f, side), .12f, Color(0xFF2A2F3A)) }
        cam.line(this, V3(Athletics.FINISH, 2.4f, -.6f), V3(Athletics.FINISH, 2.4f, 8 * LANE + .6f), .14f, Color(0xFF2A2F3A))
        if (cam.sees(V3(Athletics.FINISH, 2.6f, 4f), 2f)) readableText(ink, "FINISH", cam.at(V3(Athletics.FINISH, 2.8f, 4f)), cam.scale(V3(Athletics.FINISH, 2.8f, 4f)) * .45f, Color.White)
        // Distance boards every 10 m.
        for (d in 10..90 step 10) { val p = V3(d.toFloat(), .006f, -.25f); if (cam.sees(p, 2f)) readableText(ink, "$d", cam.at(V3(d.toFloat(), .01f, 8 * LANE + .9f)), max(cam.scale(p) * .28f, 6f), Color.White, alpha = .8f) }
    } else if (e == TrackEvent.LONG_JUMP) {
        cam.flatT(-30f, 1.4f, Athletics.BOARD, 2.6f)?.let { drawPath(it, trackCol.lit(.06f)) }
        cam.flatT(Athletics.BOARD - .2f, 1.4f, Athletics.BOARD, 2.6f)?.let { drawPath(it, Color.White) }
        cam.flatT(Athletics.BOARD, 1.4f, Athletics.BOARD + .1f, 2.6f)?.let { drawPath(it, Color(0xFF8FBF6A)) }
        cam.flatT(Athletics.BOARD + 1f, .6f, Athletics.BOARD + 10f, 3.4f)?.let { drawPath(it, Color(0xFF8A6A3A)) }
        cam.flatT(Athletics.BOARD + 1.1f, .7f, Athletics.BOARD + 9.9f, 3.3f)?.let { drawPath(it, Brush.horizontalGradient(listOf(Color(0xFFE9D29A), Color(0xFFF2DFAE), Color(0xFFE2C88C)), cam.at(V3(Athletics.BOARD + 1f, 0f, 2f)).x, cam.at(V3(Athletics.BOARD + 10f, 0f, 2f)).x)) }
        for (m in 4..9) { val p = V3(Athletics.BOARD + m, .01f, .4f); if (cam.sees(p, 1f)) { cam.line(this, V3(Athletics.BOARD + m, .01f, .55f), V3(Athletics.BOARD + m, .01f, .2f), .04f, Color.White); readableText(ink, "${m} m", cam.at(V3(Athletics.BOARD + m, .02f, 0f)), max(cam.scale(p) * .2f, 6f), Color.White) } }
    } else {
        cam.flatT(-30f, 1.0f, Athletics.LINE, 3.0f)?.let { drawPath(it, trackCol.lit(.06f)) }
        cam.flatT(Athletics.LINE, 1.0f, Athletics.LINE + .08f, 3.0f)?.let { drawPath(it, Color.White) }
        for (m in 20..90 step 10) { val x = Athletics.LINE + m; cam.line(this, V3(x, .006f, -6f), V3(x, .006f, 10f), .06f, Color.White.copy(alpha = .8f)); val p = V3(x, .01f, -1.5f); if (cam.sees(p, 2f)) readableText(ink, "$m", cam.at(p), max(cam.scale(p) * 1.2f, 7f), Color.White, alpha = .85f) }
    }
    // Rivals' best jumps and throws stand as flags.
    if (!e.run && !two) rivals.forEachIndexed { i, m -> val x = (if (e == TrackEvent.LONG_JUMP) Athletics.BOARD else Athletics.LINE) + m; trackFlag(cam, V3(x, 0f, if (e == TrackEvent.LONG_JUMP) .45f else .6f + i * .9f), TrackRivalKits[i].shirt, names[i], ink) }
    val best = s.best(s.turn); if (!e.run && best != null) trackFlag(cam, V3((if (e == TrackEvent.LONG_JUMP) Athletics.BOARD else Athletics.LINE) + best, 0f, if (e == TrackEvent.LONG_JUMP) 3.55f else 3.6f), if (s.turn == 0) TrackBlue else TrackRed, if (two) "Best" else "Your best", ink)

    // Hurdles in every lane.
    val items = ArrayList<Pair<Float, () -> Unit>>()
    val lz = trackLaneZ(e); val tSince = r.t - r.clapAt
    if (e == TrackEvent.HURDLES) for (l in 0 until 8) for ((i, hx) in Athletics.Hurdles.withIndex()) {
        val z = (l + .5f) * LANE; val p = V3(hx, 0f, z); if (!cam.sees(p, 1f) || hx < r.x - 12f || hx > r.x + 40f) continue
        val down = (l == 3 && r.down[i])
        items += cam.far(p) to { drawHurdle(cam, hx, z, down) }
    }
    // The rivals in their lanes.
    if (e.run && !two) rivals.forEachIndexed { i, t ->
        val x = Athletics.rivalX(e, t, tSince); val lane = listOf(1, 2, 4)[i]; val z = (lane + .5f) * LANE; val place = V3(x, 0f, z)
        val v = if (tSince <= 0f) 0f else 1f; val ph = (x - (if (e == TrackEvent.HURDLES) -10f else 0f)) / 4.4f
        var y = 0f
        if (e == TrackEvent.HURDLES) {
            for (h in Athletics.Hurdles) y = max(y, hurdleHeight(x - h))
        }
        val pose = when {
            tSince < 0f -> TrackCrouch.mix(TrackSet, glide(tSince, -1.4f, -.95f))
            x > Athletics.FINISH + 2f -> Moves.run(ph, .3f)
            else -> TrackSet.mix(Moves.run(ph, .9f * v), glide(tSince, 0f, .33f))
                .mix(TrackHurdle, hurdlePoseWeight(y))
        }
        items += cam.far(place) to { drawFigure(cam, V3(x, y, z), TrackPi / 2, pose, TrackRivalKits[i], ink = ink, dim = if (night) .06f else 0f) }
    }
    // Our athlete.
    run {
        val kit = TrackKits[if (two) s.turn else 0]; val place = V3(r.x, r.y, lz)
        val power = (r.v / r.top).coerceIn(0f, 1f)
        val pose = when {
            tSince < 0f && e.run -> TrackCrouch.mix(TrackSet, glide(r.t, 1.1f, 1.55f))
            e.run && tSince < .33f -> TrackSet.mix(Moves.run(r.phase, power), glide(tSince, 0f, .33f))
            e == TrackEvent.HURDLES && r.air -> Moves.run(r.phase, power).mix(TrackHurdle, hurdlePoseWeight(r.y))
            e == TrackEvent.LONG_JUMP && r.air -> TrackFly
            e == TrackEvent.LONG_JUMP && r.finished && r.mark != null && r.mark!! > 0f -> TrackSit
            e == TrackEvent.JAVELIN && r.holding -> TrackDraw
            e == TrackEvent.JAVELIN && r.thrown -> if (r.jT < .5f) TrackThrow else Moves.stand
            e == TrackEvent.JAVELIN && power < .05f -> TrackCarry
            e == TrackEvent.JAVELIN -> Moves.run(r.phase, power).with(rh = V3(.24f, 1.62f, -.35f))
            r.finished && e.run -> Moves.cheer(c.clock).mix(Moves.run(r.phase, .3f), (1f - glide(c.clock - r.finishTime - c.runAt, 0f, .5f)))
            power < .03f -> Moves.ready(c.clock)
            else -> Moves.run(r.phase, power)
        }
        items += cam.far(place) to {
            drawFigure(cam, place, TrackPi / 2, pose, kit, ink = ink, dim = if (night) .06f else 0f)
            if (e == TrackEvent.JAVELIN && !r.thrown) { val hand = place + V3(pose.v(11).z, pose.v(11).y, -pose.v(11).x); val tilt = if (r.holding) r.angle * TrackPi / 180f else .2f; drawJavelin(cam, hand + V3(.4f * cos(tilt), .4f * sin(tilt), 0f), tilt) }
        }
    }
    if (e == TrackEvent.JAVELIN && r.thrown) { val (jx, jy, ang) = r.javelin(); items += cam.far(V3(jx, jy, lz)) to { drawJavelin(cam, V3(jx, jy, lz), ang * TrackPi / 180f, stuck = r.mark != null) } }
    items.sortByDescending { it.first }; items.forEach { it.second() }
    c.motes.each { m -> val q = V3(m.x, m.y, lz); if (cam.sees(q, .5f)) drawCircle(m.color.copy(alpha = 1f - m.k), max(cam.scale(q) * m.r, 1.2f), cam.at(q)) }
    if (night) drawRect(SafeBrush.radialGradient(listOf(Color.Transparent, Color(0xFF0B1230).copy(alpha = .35f)), Offset(size.width / 2, size.height * .6f), max(size.width, size.height) * .8f))

    // Heads-up: the clock or the attempt, speed, angle and the pads.
    val u = density
    if (e.run && !two && !r.finished) {
        val top = cam.at(V3(r.x, r.y + (if (tSince < 0f) 1.53f else 2.12f), lz))
        val marker = Path().apply {
            moveTo(top.x - 7f * u, top.y - 9f * u)
            lineTo(top.x + 7f * u, top.y - 9f * u)
            lineTo(top.x, top.y)
            close()
        }
        drawPath(marker, Color(0xFFFFD45E))
        drawPath(marker, Color(0xFF15233A), style = Stroke(1.5f * u))
    }
    val big = if (e.run) Athletics.show(e, max(0f, (if (r.finished) r.finishTime else r.t) - r.clapAt)).substringBefore(' ') else "Attempt ${min(s.marks[s.turn].size + 1, s.tries)} of ${s.tries}"
    drawRoundRect(Color(0xFF101828).copy(alpha = .75f), Offset(size.width / 2 - 70f * u, 12f * u), Size(140f * u, 36f * u), CornerRadius(18f * u))
    readableText(ink, big, Offset(size.width / 2, 30f * u), if (e.run) 22f * u else 15f * u, Color.White)
    if (r.t < r.clapAt && e.run) readableText(ink, if (r.t < 1.3f) "On your marks" else "Set…", Offset(size.width / 2, size.height * .38f), 24f * u, Color.White)
    val power = (r.v / r.top).coerceIn(0f, 1f)
    val bw = min(size.width * .5f, 220f * u); val by = size.height - 150f * u
    drawRoundRect(Color.Black.copy(alpha = .4f), Offset(size.width / 2 - bw / 2, by), Size(bw, 10f * u), CornerRadius(5f * u))
    drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFF7BE07B), Color(0xFFFFD45E), Color(0xFFFF6B4A)), size.width / 2 - bw / 2, size.width / 2 + bw / 2), Offset(size.width / 2 - bw / 2, by), Size(bw * power, 10f * u), CornerRadius(5f * u))
    if (r.holding) {
        val o = cam.at(V3(r.x + .3f, 1.2f, lz)); val rr = 46f * u
        drawArc(Color.White.copy(alpha = .3f), -90f, 90f, true, o - Offset(0f, rr), Size(rr * 2, rr * 2), style = Stroke(3f * u))
        val best = if (e == TrackEvent.LONG_JUMP) 21f else 38f
        drawArc(Color(0xFF7BE07B).copy(alpha = .45f), -best - 6f, 12f, true, o - Offset(rr, rr), Size(rr * 2, rr * 2))
        val a = -r.angle * TrackPi / 180f; drawLine(Color.White, o, o + Offset(cos(a) * rr, sin(a) * rr), 3.5f * u, StrokeCap.Round)
        readableText(ink, "${r.angle.roundToInt()}°", o + Offset(rr * .6f, -rr - 10f * u), 14f * u, Color.White)
    }
    val pads = trackPads(size.width, size.height, u, e)
    for ((k, pad) in listOf(pads.first, pads.second).withIndex()) {
        val lit = (c.clock - c.footAt[k]) < .12f
        drawCircle(Color.Black.copy(alpha = .25f), pad.second, pad.first + Offset(0f, 3f * u))
        drawCircle(if (lit) Color(0xFFFFD45E) else Color(0xFF15233A).copy(alpha = .78f), pad.second * (if (lit) .94f else 1f), pad.first)
        drawCircle(Color.White.copy(alpha = .8f), pad.second, pad.first, style = Stroke(2f * u))
        drawFoot(pad.first, pad.second * .5f, k == 0, if (lit) Color(0xFF15233A) else Color.White)
    }
    pads.third?.let { (o, rr) ->
        val lit = c.action
        val cue = e == TrackEvent.HURDLES && !r.air && !r.finished &&
            Athletics.Hurdles.any { hurdleTakeoff(it - r.x, r.v) }
        if (cue) drawCircle(Color(0xFF172A48), rr + 5f * u, o, style = Stroke(5f * u))
        drawCircle(Color.Black.copy(alpha = .25f), rr, o + Offset(0f, 3f * u))
        drawCircle(if (cue) Color(0xFFFFD45E) else if (lit) Color(0xFF7BE07B) else Color(0xFF2E9E4F), rr * (if (lit) .94f else 1f), o)
        drawCircle(Color.White.copy(alpha = .85f), rr, o, style = Stroke(2f * u))
        val label = if (cue) "Now!" else if (e == TrackEvent.JAVELIN) "Throw" else "Jump"
        readableText(ink, label, o, rr * .38f, if (cue) Color(0xFF15233A) else Color.White)
    }
}

private fun DrawScope.drawFoot(c: Offset, s: Float, left: Boolean, col: Color) {
    val m = if (left) -1f else 1f
    drawOval(col, Offset(c.x - s * .32f + m * s * .05f, c.y - s * .45f), Size(s * .64f, s * 1.0f))
    for (i in 0 until 4) drawCircle(col, s * (.13f - i * .018f), Offset(c.x + m * (-s * .18f + i * s * .15f) * -1f, c.y - s * .62f + abs(i - 1.2f) * s * .04f))
}

private fun DrawScope.drawHurdle(cam: SportCamera, x: Float, z: Float, down: Boolean) {
    val w = LANE * .42f; val h = if (down) .1f else .84f
    if (down) { cam.line(this, V3(x + .3f, .05f, z - w), V3(x + .3f, .05f, z + w), .08f, Color.White); cam.line(this, V3(x + .3f, .07f, z - w * .8f), V3(x + .3f, .07f, z + w * .8f), .03f, Color(0xFF1A1A1A)); return }
    for (s in listOf(-1f, 1f)) { cam.line(this, V3(x, 0f, z + s * w), V3(x, h, z + s * w), .035f, Color(0xFF8A8F98)); cam.line(this, V3(x - .3f, .01f, z + s * w), V3(x + .05f, .01f, z + s * w), .04f, Color(0xFF8A8F98)) }
    cam.line(this, V3(x, h, z - w), V3(x, h, z + w), .1f, Color.White)
    for (k in 0 until 4) cam.line(this, V3(x, h - .03f, z - w + (k * 2 + .5f) * w / 4f), V3(x, h - .03f, z - w + (k * 2 + 1.5f) * w / 4f), .06f, Color(0xFF1A1A1A))
}

private fun DrawScope.drawJavelin(cam: SportCamera, mid: V3, tilt: Float, stuck: Boolean = false) {
    val half = 1.3f; val d = V3(cos(tilt) * half, sin(tilt) * half, 0f)
    val tail = mid - d; val tip = mid + d
    if (!cam.sees(tail, .5f) || !cam.sees(tip, .5f)) return
    if (!stuck) cam.line(this, V3(tail.x, .01f, tail.z), V3(tip.x, .01f, tip.z), .05f, Color.Black.copy(alpha = .18f))
    cam.line(this, tail, tip, .035f, Color(0xFFD9DEE5), StrokeCap.Round)
    cam.line(this, mid - d * .08f, mid + d * .12f, .055f, Color(0xFF2A2F3A))
    cam.line(this, tip - d * .12f, tip, .03f, Color(0xFF8A8F98), StrokeCap.Round)
}

private fun DrawScope.trackFlag(cam: SportCamera, foot: V3, col: Color, name: String, ink: TextMeasurer) {
    if (!cam.sees(foot, 1f)) return
    val top = foot + V3(0f, 1.3f, 0f); cam.line(this, foot, top, .03f, Color.White)
    val a = cam.at(top); val s = cam.scale(top)
    drawPath(Path().apply { moveTo(a.x, a.y); lineTo(a.x + s * .55f, a.y + s * .15f); lineTo(a.x, a.y + s * .32f); close() }, col)
    if (s > 9f) readableText(ink, name, a + Offset(0f, -s * .3f), (s * .28f).coerceIn(8f, 40f), Color.White)
}

// ==================== GUIDE AND COVER ====================

private fun DrawScope.guideTrack() {
    val w = size.width; val h = size.height
    drawRect(Brush.verticalGradient(listOf(Color(0xFF8CC4EE), Color(0xFFDCEFFA)), 0f, h * .45f), size = Size(w, h * .45f))
    drawRect(Color(0xFF4E9A3F), Offset(0f, h * .45f), Size(w, h * .1f))
    drawRect(Color(0xFFC75B3D), Offset(0f, h * .55f), Size(w, h * .45f))
    for (i in 0..4) drawLine(Color.White, Offset(0f, h * (.6f + i * .09f)), Offset(w, h * (.6f + i * .09f)), 3f)
}
private fun DrawScope.guideRunner(at: Offset, s: Float, t: Float, col: Color) {
    val k = sin(t * 14f)
    drawLine(Color(0xFF3A2416), at, at + Offset(s * .3f * k, s * .9f), s * .14f, StrokeCap.Round); drawLine(Color(0xFF3A2416), at, at + Offset(-s * .3f * k, s * .9f), s * .14f, StrokeCap.Round)
    drawLine(col, at, at + Offset(s * .15f, -s * .9f), s * .3f, StrokeCap.Round)
    drawLine(Color(0xFFEDBE98), at + Offset(s * .1f, -s * .7f), at + Offset(s * .45f * k, -s * .3f), s * .12f, StrokeCap.Round)
    drawCircle(Color(0xFFEDBE98), s * .22f, at + Offset(s * .22f, -s * 1.2f))
}

internal val TrackGuide = listOf(
    GuidePage("Tap left, right, left, right", "Your runner takes a step with each tap. Swap feet every time and keep the beat quick and even.", 4f) { t, _ ->
        guideTrack(); val w = size.width; val h = size.height; guideRunner(Offset(w * (.2f + .5f * glide(t, 0f, 3.8f)), h * .7f), w * .12f, t, TrackBlue)
        val left = (t * 6f).toInt() % 2 == 0
        drawCircle(if (left) Color(0xFFFFD45E) else Color(0xFF15233A), w * .1f, Offset(w * .18f, h * .88f)); drawCircle(if (!left) Color(0xFFFFD45E) else Color(0xFF15233A), w * .1f, Offset(w * .82f, h * .88f))
        drawFinger(Offset(if (left) w * .18f else w * .82f, h * .9f), w * .16f, 1f, true)
    },
    GuidePage("Wait for the clap", "Stay still on Set. Tapping before the clap is a false start and the race begins again.", 3.6f) { t, ink ->
        guideTrack(); val w = size.width; val h = size.height
        readableText(ink, if (t < 1.4f) "Set…" else "Go!", Offset(w / 2, h * .3f), w * .1f, Color.White)
        guideRunner(Offset(w * (.2f + .3f * glide(t, 1.4f, 3.4f)), h * .72f), w * .12f, if (t < 1.4f) 0f else t, TrackBlue)
    },
    GuidePage("Jump the hurdles", "Tap Jump when its ring appears. Hitting a hurdle knocks it down and slows you.", 4f) { t, _ ->
        guideTrack(); val w = size.width; val h = size.height; val x = w * (.1f + .8f * glide(t, 0f, 3.8f)); val hx = w * .55f
        drawLine(Color.White, Offset(hx, h * .72f), Offset(hx, h * .6f), w * .02f); drawLine(Color(0xFF8A8F98), Offset(hx - w * .04f, h * .72f), Offset(hx - w * .04f, h * .6f), w * .01f)
        val lift = if (abs(x - hx) < w * .12f) (1f - abs(x - hx) / (w * .12f)) * h * .12f else 0f
        guideRunner(Offset(x, h * .7f - lift), w * .12f, t, TrackBlue)
        drawCircle(Color(0xFF2E9E4F), w * .1f, Offset(w / 2, h * .88f)); if (abs(x - hx) < w * .16f) drawFinger(Offset(w / 2, h * .9f), w * .16f, 1f, true)
    },
    GuidePage("Hold, then let go", "For jumps and throws, hold the button as you near the line: the angle rises. Let go before the line.", 4.2f) { t, _ ->
        guideTrack(); val w = size.width; val h = size.height; val o = Offset(w * .4f, h * .62f); val a = min(t * 30f, 40f) * TrackPi / 180f; val rr = w * .22f
        drawArc(Color.White.copy(alpha = .4f), -90f, 90f, true, o - Offset(0f, rr), Size(rr * 2, rr * 2), style = Stroke(4f))
        drawLine(Color.White, o, o + Offset(cos(-a) * rr, sin(-a) * rr), 6f, StrokeCap.Round)
        if (t > 1.5f) { val u = glide(t, 1.5f, 4f); drawLine(Color(0xFFD9DEE5), Offset(w * (.45f + .45f * u), h * (.5f - .3f * sin(u * TrackPi))), Offset(w * (.45f + .45f * u) + w * .1f, h * (.5f - .3f * sin(u * TrackPi)) - w * .03f * (1f - 2f * u)), 5f, StrokeCap.Round) }
        drawCircle(Color(0xFF2E9E4F), w * .1f, Offset(w / 2, h * .88f)); if (t < 1.5f) drawFinger(Offset(w / 2, h * .9f), w * .16f, 1f, true)
    }
)

internal fun DrawScope.drawTrackCover() {
    val w = size.width; val h = size.height
    drawRect(Brush.verticalGradient(listOf(Color(0xFF3E8DDB), Color(0xFF8CC4EE), Color(0xFFDCEFFA)), 0f, h * .42f), size = Size(w, h * .42f))
    for (i in 0 until 12) drawRoundRect(listOf(TrackBlue, TrackRed, Color(0xFFF3F0E8))[i % 3].copy(alpha = .8f), Offset(i * w / 12f, h * .3f), Size(w / 12f - 3f, h * .12f), CornerRadius(4f))
    drawRect(Color(0xFF4E9A3F), Offset(0f, h * .42f), Size(w, h * .06f))
    drawPath(Path().apply { moveTo(0f, h * .48f); lineTo(w, h * .48f); lineTo(w, h); lineTo(0f, h); close() }, Color(0xFFC75B3D))
    for (i in 0..5) drawLine(Color.White, Offset(0f, h * (.5f + i * .1f)), Offset(w, h * (.5f + i * .1f)), w * .008f)
    drawLine(Color.White, Offset(w * .8f, h * .48f), Offset(w * .86f, h), w * .02f)
    val at = Offset(w * .42f, h * .7f); val s = w * .22f
    drawLine(Color(0xFF1C2B55), at, at + Offset(s * .5f, s * .75f), s * .16f, StrokeCap.Round); drawLine(Color(0xFF1C2B55), at, at + Offset(-s * .45f, s * .55f), s * .16f, StrokeCap.Round)
    drawLine(TrackBlue, at, at + Offset(s * .25f, -s * .8f), s * .34f, StrokeCap.Round)
    drawLine(Color(0xFFEDBE98), at + Offset(s * .2f, -s * .6f), at + Offset(s * .7f, -s * .55f), s * .12f, StrokeCap.Round); drawLine(Color(0xFFEDBE98), at + Offset(s * .15f, -s * .6f), at + Offset(-s * .35f, -s * .2f), s * .12f, StrokeCap.Round)
    drawCircle(Color(0xFFEDBE98), s * .2f, at + Offset(s * .38f, -s * 1.1f)); drawCircle(Color(0xFF3A2416), s * .2f, at + Offset(s * .34f, -s * 1.16f))
    for (i in 0 until 4) drawLine(Color.White.copy(alpha = .6f - i * .12f), at + Offset(-s * (.7f + i * .25f), -s * (.6f - i * .2f)), at + Offset(-s * (1.1f + i * .25f), -s * (.6f - i * .2f)), w * .012f, StrokeCap.Round)
    drawCircle(TrackGold, w * .1f, Offset(w * .82f, h * .16f)); drawCircle(TrackGold.lit(.3f), w * .07f, Offset(w * .82f, h * .16f)); drawLine(TrackBlue, Offset(w * .76f, 0f), Offset(w * .8f, h * .08f), w * .03f); drawLine(TrackRed, Offset(w * .88f, 0f), Offset(w * .84f, h * .08f), w * .03f)
}
