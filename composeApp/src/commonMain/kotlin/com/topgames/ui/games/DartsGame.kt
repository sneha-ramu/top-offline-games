package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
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
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private const val PIf = PI.toFloat()
private val MyFlight = Color(0xFF2F8FE8); private val TheirFlight = Color(0xFFF0703A)
private val Sisal = Color(0xFFF1E2BE); private val Night = Color(0xFF1B1A1E); private val BedRed = Color(0xFFD42D36); private val BedGreen = Color(0xFF178A50)

/** The board hangs in the upper part; the dart waits in the hand below it. [s] is the pixels of one millimetre. */
private class DartsLayout(size: Size) {
    val r = min(size.width * .485f, size.height * .405f); val s = r / Darts.EDGE; val c = Offset(size.width / 2, r + min(size.height * .022f, size.width * .03f) + (size.height * .80f - r * 2).coerceAtLeast(0f) * .42f)
    val hand = Offset(size.width / 2, size.height * .885f); val floor = c.y + r * .99f
    fun at(d: DartAt) = Offset(c.x + d.x * s, c.y - d.y * s)
    fun back(p: Offset) = DartAt((p.x - c.x) / s, (c.y - p.y) / s)
}
private class DartFlight(val to: DartAt, val from: Offset, val mine: Boolean)

@Composable
internal fun DartsGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { DartsRoom(game, state, store, endless) }
}

@Composable
private fun DartsRoom(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<DuoSave<DartsState>>(store, game.id, session) { d -> d.solo == null || d.solo.endless == endless && (endless || d.solo.level == level) }
    fun seed() = Random.nextInt(1, 1_000_000)
    var solo by remember(session) { mutableStateOf(saved?.solo ?: Darts.new(level, if (state.dailyModeActive) currentEpochDay().toInt() else seed(), endless, false)) }
    var duo by remember(session) { mutableStateOf(saved?.duo ?: Darts.new(1, seed(), true, true)) }
    var two by remember(session) { mutableStateOf(saved?.two ?: false) }; var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { DuoSave(solo, duo, two) }
    val header = BotSkillLevel.fromId(state.config.botSkillId).ordinal
    key(two) {
        DartsBoard(game, store, if (two) duo else solo, { if (two) duo = it else solo = it }, header, two, endless, finished, state.dailyModeActive, onTwo = { if (it != two) { store.playTap(); two = it } }) { s ->
            val won = s.winner == 0
            if (!two && !endless) { finished = true; if (won) store.recordVaultWin(game, 100 + (45 - s.thrown).coerceAtLeast(0) * 5 + s.bestVisit, "Leg won!", Darts.stars(s)) else store.recordVaultLoss(game, "The computer wins", if (s.mine <= 50) "You were one finish away" else "You had ${s.mine} left. Aim for the treble 20"); s }
            else { val a = s.won + if (won) 1 else 0; val b = s.lost + if (won) 0 else 1; if (!two) store.updateVaultBestScore(game, a * 100); Darts.new(if (two) 1 else level + a, seed(), true, two, first = 1 - s.winner, from = s.copy(won = a, lost = b)).also { if (two) duo = it else solo = it } }
        }
    }
}

@Composable
private fun DartsBoard(game: VaultGame, store: TopGamesStore, now: DartsState, set: (DartsState) -> Unit, header: Int, two: Boolean, endless: Boolean, finished: Boolean, daily: Boolean, onTwo: (Boolean) -> Unit, onEnd: (DartsState) -> DartsState) {
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer(); val sparks = remember { Sparks() }
    var shown by remember { mutableStateOf(now) }; var ready by remember { mutableStateOf(false) }; var note by remember { mutableStateOf("") }; var cheer by remember { mutableStateOf<String?>(null) }
    var aim by remember { mutableStateOf(Darts.middle(Darts.wish(now.left(now.turn), 3 - now.darts.size.coerceAtMost(2)))) }; var aiming by remember { mutableStateOf(false) }; var held by remember { mutableStateOf<Offset?>(null) }
    var flight by remember { mutableStateOf<DartFlight?>(null) }; val fly = remember { Animatable(0f) }; val shake = remember { Animatable(1f) }; val pull = remember { Animatable(0f) }; val zoom = remember { Animatable(0f) }; var near by remember { mutableStateOf(DartAt(0f, 0f)) }
    var callAt by remember { mutableStateOf(Offset.Zero) }; var call by remember { mutableStateOf("") }; val calling = remember { Animatable(9f) }; var callColour by remember { mutableStateOf(Color.White) }
    val throws = remember { Channel<Pair<DartAt, Offset>>(Channel.CONFLATED) }
    val rng = remember { Random(now.seed + now.thrown) }; val strong by rememberUpdatedState((Darts.skill(now.level) + (header - 1) * .14f).coerceIn(0f, .97f))

    LaunchedEffect(Unit) {
        var s = now; delay(250)
        while (true) {
            if (s.winner >= 0) {
                val mine = s.winner == 0 || two; cheer = if (two) "Player ${s.winner + 1} wins!" else if (mine) "Game shot!" else "The computer wins"; if (mine) { for (i in 0..5) sparks.burst(Offset(200f + i * 90f, 420f), listOf(MyFlight, BedRed, Color(0xFFFFD34D))[i % 3], 70f, 12); store.playClip("crowd_cheer.wav", gain = .7f) }
                delay(if (two || endless) 1900 else 900); cheer = null; s = onEnd(s); if (!two && !endless) return@LaunchedEffect; shown = s; aim = Darts.middle(Bed(20, 3)); continue
            }
            if (Darts.visitOver(s)) {
                delay(750); pull.snapTo(0f); store.playClip("wood_piece_lift.wav", gain = .5f); pull.animateTo(1f, tween(260)); s = Darts.step(s); set(s); shown = s; pull.snapTo(0f); aim = Darts.middle(Darts.wish(s.left(s.turn), 3))
                if (two) note = "Player ${s.turn + 1}, your throw"; continue
            }
            val left = s.left(s.turn); val way = Darts.out(left, 3 - s.darts.size); val human = two || s.turn == 0
            val land: DartAt; val from: Offset
            if (human) {
                if (way != null) { aim = Darts.middle(way.first()); note = "Finish: " + way.joinToString(", ") { it.words.replaceFirstChar { c -> c.lowercase() } } } else if (s.thrown == 0 && s.darts.isEmpty() && !two) note = "Swipe the dart up towards the board" else if (!two || s.darts.isNotEmpty()) note = ""
                ready = true; val (to, o) = throws.receive(); ready = false; land = to; from = o
            } else { note = ""; delay(520); land = Darts.think(s, strong, rng); from = Offset(-1f, -1f) }
            val done = Darts.land(s, land); set(done.state); flight = DartFlight(land, from, s.turn == 0); near = land; store.playClip("dart_throw.wav", gain = .6f); fly.snapTo(0f); fly.animateTo(1f, tween(300, easing = LinearEasing))
            val edge = hypot(land.x, land.y).let { r -> listOf(Darts.T0, Darts.T1, Darts.D0, Darts.D1, Darts.RING).minOf { abs(it - r) } } < 1.1f
            store.playClip("dart_stick.wav", if (done.bed.times == 3) 2 else 0, .9f); if (edge) store.playClip("dart_wire.wav", gain = .5f); haptic.performHapticFeedback(if (done.bed.times > 1 && human) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove)
            flight = null; s = done.state; shown = s; scope.launch { shake.snapTo(0f); shake.animateTo(1f, tween(620, easing = LinearEasing)) }; scope.launch { zoom.animateTo(1f, tween(190)); delay(330); zoom.animateTo(0f, tween(330, easing = FastOutSlowInEasing)) }
            fun say(text: String, col: Color) { call = text; callColour = col; scope.launch { calling.snapTo(0f); calling.animateTo(1.5f, tween(1500, easing = LinearEasing)) } }
            when (done.note) {
                DartNote.BUST -> { say("Bust", Color(0xFFFF8F7E)); note = if (human) "Too many. Back to ${s.left(s.turn)}" else ""; store.playClip("sugar_no.wav", gain = .6f) }
                DartNote.VISIT -> { val v = done.visit; say("$v", if (v >= 100) Color(0xFFFFD34D) else Color.White); if (v >= 100) { store.playClip(if (v >= 140) "crowd_cheer.wav" else "crowd_clap.wav", gain = .8f) } }
                else -> say(if (done.note == DartNote.WON) "Finished!" else done.bed.words, if (done.bed.times == 3 || done.bed.number == 25) Color(0xFFFFD34D) else Color.White)
            }
            delay(if (human) 380 else 480)
        }
    }

    SportTable(
        top = { m, _ ->
            val s = shown; fun visit(who: Int): @Composable () -> Unit = { VisitRow(if (s.turn == who) s.scored else emptyList(), ink) }
            val tally = if (two || endless) "  ·  ${s.won} to ${s.lost}" else ""
            DuoCard(m, note.ifEmpty { (if (two) "Two players" else if (endless) "Endless" else "Level ${s.level}") + tally + "  ·  End on a double" }, Side(if (two) "Player 1" else "You", "${s.mine}", s.turn == 0 && s.winner < 0, MyFlight, visit(0)), Side(if (two) "Player 2" else "Computer", "${s.theirs}", s.turn == 1 && s.winner < 0, TheirFlight, visit(1)))
        },
        tools = { m, wide -> DuoTools(m, wide, two, { if (flight == null) onTwo(it) }, if (daily || two) null else { mm -> EndlessTool(mm, store, game.id, endless, !finished && flight == null) }) }, slim = .69f, broad = 1.25f
    ) { _ ->
        Box(Modifier.fillMaxSize().sportFrame()) {
            val wall = remember(ink) { arrayOfNulls<Pair<Size, ImageBitmap>>(1) }
            Canvas(Modifier.fillMaxSize().semantics { contentDescription = "Dart board. ${shown.left(shown.turn)} left. Aiming at ${Darts.bed(aim.x, aim.y).words}" }.pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(); down.consume(); val lay = DartsLayout(Size(size.width.toFloat(), size.height.toFloat())); val p = down.position; if (!ready) return@awaitEachGesture
                    if (p.y < lay.floor && (p - lay.c).getDistance() < lay.r * 1.08f) {
                        // Finger on the board: the cross goes a little above it, so it can be seen.
                        val up = if (down.type == PointerType.Mouse) 0f else 46.dp.toPx(); var heard = Darts.bed(aim.x, aim.y); aiming = true
                        fun put(q: Offset) { val d = lay.back(q - Offset(0f, up)); val l = hypot(d.x, d.y); val k = if (l > 178f) 178f / l else 1f; aim = DartAt(d.x * k, d.y * k); val b = Darts.bed(aim.x, aim.y); if (b != heard) { heard = b; store.playClip("wheel_tick.wav", gain = .25f) } }
                        put(p); while (true) { val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break; ch.consume(); put(ch.position); if (!ch.pressed) break }; aiming = false; note = ""
                    } else {
                        val path = ArrayList<Pair<Long, Offset>>(); path += down.uptimeMillis to p; held = lay.hand
                        while (true) { val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break; ch.consume(); path += ch.uptimeMillis to ch.position; held = lay.hand + (ch.position - p); if (!ch.pressed) break }
                        val end = path.last(); val way = end.second - p; var fast = 0f; for (i in path.indices) { val j = (i + 1..path.lastIndex).firstOrNull { path[it].first - path[i].first >= 40 } ?: path.lastIndex; if (j > i) fast = maxOf(fast, (path[i].second.y - path[j].second.y) / (path[j].first - path[i].first).coerceAtLeast(24) * 1000f / density) }; val at = held ?: lay.hand; held = null
                        if (way.y < -36.dp.toPx() && fast > 120f) {
                            // A calm straight swipe hits; a slow one drops low, a wild one flies high, a crooked one goes to that side.
                            val goal = lay.at(aim) - lay.hand; val slope = way.x / -way.y; val there = goal.x / -goal.y; val miss = if (slope * there > 0f && abs(slope) <= abs(there)) 0f else if (abs(slope) < abs(slope - there)) slope else slope - there
                            val crook = (if (abs(miss) < .10f) 0f else miss - .10f * (if (miss > 0) 1f else -1f)).coerceIn(-1f, 1f)
                            val pace = if (fast < 520f) (fast - 520f) / 520f else if (fast > 4200f) ((fast - 4200f) / 4200f).coerceAtMost(1f) else 0f
                            throws.trySend(Darts.scatter(DartAt(aim.x + crook * 75f, aim.y + pace * 70f), (abs(crook) * .6f + abs(pace) * .5f).coerceIn(.06f, 1f), rng) to at)
                        }
                    }
                }
            }) {
                val lay = DartsLayout(size); val pic = wall[0]?.takeIf { it.first == size }?.second ?: bake(size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1)) { drawWall(lay.c, lay.r); drawDartBoard(lay.c, lay.r, ink) }.also { wall[0] = size to it }
                val z = 1f + .42f * zoom.value; val s = shown
                withTransform({ scale(z, z, lay.at(near)) }) {
                    drawImage(pic); val human = two || s.turn == 0
                    if (ready && flight == null) drawCross(lay, aim, aiming, ink)
                    s.darts.forEachIndexed { i, d -> val last = i == s.darts.lastIndex; val w = if (last) exp(-5f * shake.value) * sin(shake.value * 46f) * (if (shake.value < 1f) 1f else 0f) else 0f; val out = pull.value; drawStuck(lay.at(d) + Offset(0f, out * lay.r * .5f), lay.s * (1f + out), w, if (s.turn == 0) MyFlight else TheirFlight, 1f - out) }
                    flight?.let { f -> val k = fly.value; val from = if (f.from.x < 0f) Offset(size.width * .80f, size.height * 1.02f) else f.from; val to = lay.at(f.to); val e = 1f - (1f - k) * (1f - k); val p = from + (to - from) * e - Offset(0f, lay.r * .20f * 4 * k * (1 - k) * .6f); val big = 2.9f + (1f - 2.9f) * e; drawCircle(Color.Black.copy(alpha = .25f * k), lay.s * 9f * (2f - k), to + Offset(lay.s * 26f * (1 - k), lay.s * 40f * (1 - k))); drawDart(p, Offset(lay.s * 22f * e, lay.s * (150f - 96f * e)) * big * .80f, lay.s * big, k * 7f, if (f.mine) MyFlight else TheirFlight) }
                    if (human && flight == null && s.winner < 0 && !Darts.visitOver(s)) { val o = held ?: lay.hand; val rest = 2 - s.darts.size; val wait = min(lay.s * 150f, (size.height - lay.floor) * .88f); for (i in 1..rest) drawDart(Offset(size.width * .5f + size.width * (.13f + .085f * i), lay.floor + (size.height - lay.floor) * .26f), Offset(wait * .05f, wait * .72f), wait * .0082f, .6f + i, if (s.turn == 0) MyFlight else TheirFlight); if (held == null) drawDart(Offset(lay.hand.x, lay.floor + (size.height - lay.floor) * .08f), Offset(0f, wait), wait * .0114f, .5f, if (s.turn == 0) MyFlight else TheirFlight) else drawDart(o - Offset(0f, lay.s * 70f), Offset(0f, lay.s * 190f), lay.s * 2.15f, .5f, if (s.turn == 0) MyFlight else TheirFlight)
                        if (ready && held == null && s.thrown < 2) for (i in 0..2) { val y = lay.floor + (size.height - lay.floor) * (.62f - .17f * i); val q = lay.s * 9f; val x = o.x - size.width * .13f; drawPath(Path().apply { moveTo(x - q, y + q * .7f); lineTo(x, y); lineTo(x + q, y + q * .7f) }, Color.White.copy(alpha = .9f - .25f * i), style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)) } }
                }
                drawShout(ink, call, calling.value, Offset(lay.c.x, lay.c.y + lay.r * (if (shown.darts.lastOrNull()?.let { lay.at(it).y < lay.c.y } == true) .50f else -.55f)), lay.r * .26f, callColour, 1.2f)
            }
            SparkLayer(sparks, Modifier.fillMaxSize()); Cheer(cheer); 
        }
    }
}

/** The darts of this visit and what they brought. */
@Composable
private fun VisitRow(scored: List<Int>, ink: TextMeasurer) = Canvas(Modifier.fillMaxWidth().height(19.dp)) {
    val w = min(size.width / 3.2f, 38.dp.toPx()); for (i in 0..2) { val o = Offset(i * w * 1.08f, 0f); drawRoundRect(Look.InkSoft.copy(alpha = if (i < scored.size) .22f else .12f), o, Size(w, size.height), androidx.compose.ui.geometry.CornerRadius(size.height * .35f)); scored.getOrNull(i)?.let { v -> val l = ink.measure("$v", TextStyle(fontSize = 13.sp / fontScale, fontWeight = FontWeight.Black)); drawText(l, Look.Ink, o + Offset((w - l.size.width) / 2, (size.height - l.size.height) / 2)) } }
}

// ==================== DRAWING ====================

/** A dark panelled wall with the light of one lamp on it. */
private fun DrawScope.drawWall(c: Offset, r: Float) {
    val rng = Random(9); val n = 9; val w = size.width / n
    drawRect(Color(0xFF3D2418)); for (i in 0 until n) { val x = i * w; val tone = Color(0xFF6A4129).lit((rng.nextFloat() - .5f) * .16f); drawRect(Brush.horizontalGradient(listOf(tone.lit(.12f), tone, tone.lit(-.22f)), x, x + w), Offset(x, 0f), Size(w, size.height)); repeat(9) { val q = x + w * rng.nextFloat(); val p = Path().apply { moveTo(q, 0f); cubicTo(q + w * .12f, size.height * .3f, q - w * .12f, size.height * .6f, q + w * .05f, size.height) }; drawPath(p, (if (it % 2 == 0) Color(0xFF2A140A) else Color(0xFFC98A58)).copy(alpha = .10f), style = Stroke(density)) }; drawLine(Color(0xFF1E0E07), Offset(x, 0f), Offset(x, size.height), 2.4f * density); drawLine(Color(0xFFC28A5E).copy(alpha = .35f), Offset(x + 2.2f * density, 0f), Offset(x + 2.2f * density, size.height), density) }
    // A shelf line and the darker floor of the room.
    val y = min(size.height * .90f, c.y + r * 1.30f).coerceAtLeast(c.y + r * 1.02f); drawRect(Brush.verticalGradient(listOf(Color(0xFF8B5A38), Color(0xFF4A2A1A)), y, y + 14f * density), Offset(0f, y), Size(size.width, 14f * density)); drawRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = .40f), Color.Transparent), y + 14f * density, y + 40f * density), Offset(0f, y + 14f * density), Size(size.width, 26f * density))
    drawRect(com.topgames.ui.SafeBrush.radialGradient(0f to Color(0xFFFFE3A8).copy(alpha = .55f), .55f to Color(0xFFFFC873).copy(alpha = .14f), 1f to Color(0xFF0C0608).copy(alpha = .66f), center = c - Offset(0f, r * .35f), radius = r * 2.3f))
}

/** A bristle board as it is made: beds, wires with a shine, numbers on the black ring. */
internal fun DrawScope.drawDartBoard(c: Offset, r: Float, ink: TextMeasurer, numbers: Boolean = true) {
    val s = r / Darts.EDGE; for (i in 8 downTo 1) drawCircle(Color.Black.copy(alpha = .075f), r * (1f + .014f * i), c + Offset(r * .03f, r * .055f))
    drawCircle(Brush.linearGradient(listOf(Color(0xFF4A4A52), Color(0xFF19191D), Color(0xFF0B0B0D)), c - Offset(r, r), c + Offset(r, r)), r, c); drawCircle(com.topgames.ui.SafeBrush.radialGradient(0f to Color(0xFF26262B), .9f to Color(0xFF131316), 1f to Color(0xFF2D2D33), center = c, radius = r), r * .975f, c)
    fun wedge(i: Int, r0: Float, r1: Float, col: Color) { val a0 = -99f + i * 18f; val p = Path().apply { arcTo(androidx.compose.ui.geometry.Rect(c - Offset(r1 * s, r1 * s), Size(r1 * s * 2, r1 * s * 2)), a0, 18f, true); arcTo(androidx.compose.ui.geometry.Rect(c - Offset(r0 * s, r0 * s), Size(r0 * s * 2, r0 * s * 2)), a0 + 18f, -18f, false); close() }; drawPath(p, col) }
    for (i in 0 until 20) { val even = i % 2 == 0; wedge(i, Darts.RING, Darts.T0, if (even) Night else Sisal); wedge(i, Darts.T1, Darts.D0, if (even) Night else Sisal); wedge(i, Darts.T0, Darts.T1, if (even) BedRed else BedGreen); wedge(i, Darts.D0, Darts.D1, if (even) BedRed else BedGreen) }
    drawCircle(BedGreen, Darts.RING * s, c); drawCircle(BedRed, Darts.BULL * s, c)
    // Short fibres make it look like bristle.
    val rng = Random(3); repeat(2600) { val a = rng.nextFloat() * 2 * PIf; val q = kotlin.math.sqrt(rng.nextFloat()) * Darts.D1 * s; drawCircle((if (it % 2 == 0) Color.White else Color.Black).copy(alpha = .06f), s * (.5f + rng.nextFloat() * .7f), c + Offset(cos(a) * q, sin(a) * q)) }
    val wire = (s * 1.15f).coerceAtLeast(1f)
    fun ring(q: Float) { drawCircle(Color.Black.copy(alpha = .35f), q * s, c + Offset(wire * .7f, wire * .9f), style = Stroke(wire)); drawCircle(Brush.linearGradient(listOf(Color.White, Color(0xFF9AA0A8), Color(0xFFE8ECEF)), c - Offset(q * s, q * s), c + Offset(q * s, q * s)), q * s, c, style = Stroke(wire)) }
    for (i in 0 until 20) { val a = (-99f + i * 18f) * PIf / 180f; val d = Offset(cos(a), sin(a)); drawLine(Color.Black.copy(alpha = .35f), c + d * (Darts.RING * s) + Offset(wire * .7f, wire * .9f), c + d * (Darts.D1 * s) + Offset(wire * .7f, wire * .9f), wire); drawLine(Color(0xFFD3D8DC), c + d * (Darts.RING * s), c + d * (Darts.D1 * s), wire) }
    for (q in listOf(Darts.BULL, Darts.RING, Darts.T0, Darts.T1, Darts.D0, Darts.D1)) ring(q)
    if (numbers) for (i in 0 until 20) { val a = i * 18f * PIf / 180f; val q = c + Offset(sin(a), -cos(a)) * (196f * s); val l = ink.measure("${Darts.Order[i]}", TextStyle(fontSize = 30.sp, fontWeight = FontWeight.Bold)); val k = 31f * s / l.size.height; withTransform({ translate(q.x - l.size.width * k / 2f, q.y - l.size.height * k / 2f); scale(k, k, Offset.Zero) }) { drawText(l, Color.Black.copy(alpha = .7f), Offset(l.size.height * .05f, l.size.height * .06f)); drawText(l, Color(0xFFEFF1F3)) } }
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(0f to Color.White.copy(alpha = .20f), .5f to Color.Transparent, 1f to Color.Black.copy(alpha = .30f), center = c - Offset(r * .30f, r * .45f), radius = r * 1.5f), r, c); drawArc(Color.White.copy(alpha = .35f), 205f, 80f, false, c - Offset(r * .985f, r * .985f), Size(r * 1.97f, r * 1.97f), style = Stroke(s * 2.2f, cap = StrokeCap.Round))
}

/** A dart from its point [tip] back along [v]. [m] is the pixels of a millimetre here, [roll] turns the wings. */
internal fun DrawScope.drawDart(tip: Offset, v: Offset, m: Float, roll: Float, col: Color, alpha: Float = 1f) {
    val l = v.getDistance().coerceAtLeast(.01f); val d = v / l; val n = Offset(-d.y, d.x); fun at(k: Float) = tip + v * k
    fun tube(a: Float, b: Float, wa: Float, wb: Float, cols: List<Color>) { val p = at(a); val q = at(b); val path = Path().apply { moveTo(p.x + n.x * wa, p.y + n.y * wa); lineTo(q.x + n.x * wb, q.y + n.y * wb); lineTo(q.x - n.x * wb, q.y - n.y * wb); lineTo(p.x - n.x * wa, p.y - n.y * wa); close() }; drawPath(path, Brush.linearGradient(cols, p + n * wb, p - n * wb), alpha) }
    val steel = listOf(Color(0xFF6A7078), Color(0xFFF4F7F9), Color(0xFF7B828B)); val brass = listOf(Color(0xFF5B6068), Color(0xFFE6EAED), Color(0xFF474B52)); val w = m * 3.4f
    tube(0f, .20f, w * .12f, w * .34f, steel); tube(.20f, .25f, w * .5f, w, brass); tube(.25f, .50f, w, w * .95f, brass); for (i in 0..6) { val p = at(.28f + i * .032f); drawLine(Color(0xFF2E3238).copy(alpha = .55f * alpha), p + n * w, p - n * w, (l * .009f).coerceAtLeast(.6f)) }
    tube(.50f, .54f, w * .95f, w * .5f, brass); tube(.54f, .76f, w * .46f, w * .46f, listOf(col.lit(-.5f), col.lit(.1f), col.lit(-.55f)))
    // Four wings round the shaft, the far ones first.
    val fin = m * 17f; for (i in listOf(0, 2, 1, 3)) { val a = roll + i * PIf / 2; val across = n * (cos(a) * fin) + d * (sin(a) * fin * .42f); val light = .16f * cos(a) - .10f * sin(a); val p0 = at(.70f); val p1 = at(.77f) + across; val p2 = at(.95f) + across * 1.02f; val p3 = at(1f); val path = Path().apply { moveTo(p0.x, p0.y); quadraticTo(p1.x - across.x * .25f, p1.y - across.y * .25f, p1.x, p1.y); lineTo(p2.x, p2.y); lineTo(p3.x, p3.y); close() }; drawPath(path, Brush.linearGradient(listOf(col.lit(.30f + light), col.lit(light - .08f)), p1, p3), alpha); drawPath(path, Color.White.copy(alpha = .35f * alpha), style = Stroke((m * .5f).coerceAtLeast(.7f))) }
}

/** A dart sitting in the board, seen a little from above, with its shadow. [shake] -1..1 makes it tremble. */
private fun DrawScope.drawStuck(tip: Offset, s: Float, shake: Float, col: Color, alpha: Float) {
    if (alpha <= 0f) return
    val v = Offset(s * (21f + 9f * shake), s * (53f + 7f * shake)); val sh = Offset(s * 34f, s * 62f); drawLine(Color.Black.copy(alpha = .30f * alpha), tip, tip + sh, s * 5f, StrokeCap.Round); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.Black.copy(alpha = .30f * alpha), Color.Transparent), tip + sh, s * 19f), s * 19f, tip + sh); drawCircle(Color.Black.copy(alpha = .5f * alpha), s * 1.6f, tip); drawDart(tip, v, s, .62f + .2f * shake, col, alpha)
}

private fun DrawScope.drawCross(lay: DartsLayout, aim: DartAt, aiming: Boolean, ink: TextMeasurer) {
    val c = lay.at(aim); val r = lay.s * 13f; val col = Color(0xFF5CF2FF); val b = Darts.bed(aim.x, aim.y)
    drawCircle(Color.Black.copy(alpha = .45f), r, c, style = Stroke(4.5.dp.toPx())); drawCircle(col, r, c, style = Stroke(2.2.dp.toPx())); for (i in 0 until 4) { val a = i * PIf / 2; val d = Offset(cos(a), sin(a)); drawLine(Color.Black.copy(alpha = .45f), c + d * r * .62f, c + d * r * 1.5f, 4.5.dp.toPx(), StrokeCap.Round); drawLine(col, c + d * r * .62f, c + d * r * 1.5f, 2.2.dp.toPx(), StrokeCap.Round) }; drawCircle(Color.White, 1.8.dp.toPx(), c)
    if (aiming) { val l = ink.measure(b.words, TextStyle(fontSize = 16.sp / fontScale, fontWeight = FontWeight.Black)); val w = l.size.width + 20.dp.toPx(); val h = l.size.height + 8.dp.toPx(); val o = Offset((c.x - w / 2).coerceIn(6f, size.width - w - 6f), (c.y - r * 1.8f - h).coerceAtLeast(6f)); drawRoundRect(Color(0xFF14121F).copy(alpha = .88f), o, Size(w, h), androidx.compose.ui.geometry.CornerRadius(h / 2)); drawText(l, Color.White, o + Offset(10.dp.toPx(), 4.dp.toPx())) }
}

// ==================== HOW TO PLAY AND COVER ====================

private fun DrawScope.guideBoardAt(c: Offset, r: Float, ink: TextMeasurer): DartsLayoutLite { drawWall(c, r); drawDartBoard(c, r, ink); return DartsLayoutLite(c, r / Darts.EDGE) }
private class DartsLayoutLite(val c: Offset, val s: Float) { fun at(d: DartAt) = Offset(c.x + d.x * s, c.y - d.y * s) }

internal val DartsGuide = listOf(
    GuidePage("Swipe the dart upwards", "One calm, straight swipe. Too slow drops low, crooked goes to the side.", 2.8f) { t, ink ->
        val r = size.height * .40f; val l = guideBoardAt(Offset(size.width / 2, size.height * .41f), r, ink); val hand = Offset(size.width / 2, size.height * .90f); val k = glide(t, .5f, .85f); val f = ((t - .85f) / .3f).coerceIn(0f, 1f); val e = 1f - (1f - f) * (1f - f); val to = l.at(DartAt(2f, 103f))
        if (f >= 1f) { val w = exp(-5f * (t - 1.15f)) * sin((t - 1.15f) * 46f); drawStuck(to, l.s, w, MyFlight, 1f) } else { val from = hand - Offset(0f, size.height * .14f * k); val p = from + (to - from) * e; val big = 2.6f - 1.6f * e; drawDart(p - Offset(0f, l.s * 60f * (1f - e)), Offset(l.s * 21f * e, l.s * (130f - 77f * e)) * (if (f > 0f) big * .8f else 2.0f), l.s * big, .5f + f * 6f, MyFlight) }
        if (t < 1.3f) drawFinger(hand - Offset(0f, size.height * .20f * k), size.height * .17f, 1f - glide(t, .95f, 1.3f), t > .25f)
    },
    GuidePage("Choose where to aim", "Drag on the board to move the cross. The narrow ring in the middle counts three times, the outer one twice.", 3.4f) { t, ink ->
        val r = size.height * .46f; val l = guideBoardAt(Offset(size.width / 2, size.height * .50f), r, ink); val a = Darts.middle(Bed(20, 3)); val b = Darts.middle(Bed(18, 2)); val k = glide(t, .6f, 1.5f) - glide(t, 2.3f, 3.1f); val p = DartAt(a.x + (b.x - a.x) * k, a.y + (b.y - a.y) * k); val q = l.at(p); val z = l.s * 14f
        drawCircle(Color.White.copy(alpha = .35f + .25f * sin(t * 5f)), Darts.T1 * l.s, l.c, style = Stroke(l.s * 9f)); drawCircle(Color(0xFF5CF2FF), z, q, style = Stroke(3.dp.toPx())); for (i in 0 until 4) { val d = Offset(cos(i * PIf / 2), sin(i * PIf / 2)); drawLine(Color(0xFF5CF2FF), q + d * z * .6f, q + d * z * 1.5f, 3.dp.toPx(), StrokeCap.Round) }; drawFinger(q + Offset(0f, size.height * .14f), size.height * .16f, 1f, true)
    },
    GuidePage("From 301 down to zero", "Three darts each turn. What you hit comes off your score. First to reach exactly zero wins.", 3.6f) { t, ink ->
        val r = size.height * .40f; val l = guideBoardAt(Offset(size.width * .33f, size.height * .50f), r, ink); val hits = listOf(Bed(20, 3), Bed(19, 1), Bed(20, 1)); var left = 301; hits.forEachIndexed { i, b -> if (t > .6f + i * .7f) { left -= b.points; val m = Darts.middle(b); drawStuck(l.at(m), l.s, exp(-5f * (t - .6f - i * .7f)) * sin((t - .6f - i * .7f) * 46f), MyFlight, 1f) } }
        val pop = 1f + .18f * (hits.indices.maxOf { i -> val q = t - .6f - i * .7f; if (q > 0f) exp(-6f * q) else 0f }); val x = ink.measure("$left", TextStyle(fontSize = (size.height * .17f * pop / density).sp / fontScale, fontWeight = FontWeight.Black)); val o = Offset(size.width * .825f - x.size.width / 2f, size.height * .5f - x.size.height / 2f); drawText(x, Color.Black.copy(alpha = .5f), o + Offset(3f, 5f)); drawText(x, Color.White, o)
    },
    GuidePage("The last dart must be a double", "Near the end the game shows you a way to finish. Score too much and the turn does not count.", 3.2f) { t, ink ->
        val r = size.height * .46f; val l = guideBoardAt(Offset(size.width / 2, size.height * .52f), r, ink); val m = Darts.middle(Bed(16, 2)); val q = l.at(m); drawCircle(Color.White.copy(alpha = .35f + .25f * sin(t * 5f)), (Darts.D0 + Darts.D1) / 2 * l.s, l.c, style = Stroke(l.s * 9f)); if (t > 1f) { drawStuck(q, l.s, exp(-5f * (t - 1f)) * sin((t - 1f) * 46f), MyFlight, 1f); drawShout(ink, "Double 16", t - 1f, Offset(size.width / 2, size.height * .30f), size.height * .13f, Color(0xFFFFD34D), 1.9f) } else drawCircle(Color(0xFF5CF2FF), l.s * 14f, q, style = Stroke(3.dp.toPx()))
    }
)

internal fun DrawScope.drawDartsCover(ink: TextMeasurer) {
    val h = min(size.width * .86f, size.height * .86f); val c = center; val r = h / 2; drawDartBoard(c, r, ink); val s = r / Darts.EDGE
    fun hit(x: Float, y: Float, col: Color) = drawStuck(c + Offset(x * r, y * r), s * 1.75f, 0f, col, 1f)
    hit(-.02f, -.46f, TheirFlight); hit(.30f, -.34f, Color(0xFFFFC23D)); hit(-.01f, 0f, MyFlight)
}
