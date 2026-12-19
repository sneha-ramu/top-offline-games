package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private const val PIf = PI.toFloat()
private val LightWood = Color(0xFFF3D9A4); private val DarkWood = Color(0xFF3A2A2E); private val QueenRed = Color(0xFFD9283C)
private val One = Color(0xFF2F8FE8); private val Other = Color(0xFFE5533D)
private fun pieceColour(p: Int) = if (p in 1..9) LightWood else if (p in 10..18) DarkWood else QueenRed

/** The board in the middle with its frame, and a track for the striker under it (and over it for a second player). */
private class CarromLayout(size: Size, density: Float, two: Boolean) {
    private val rail = 54f * density; private val rim = .085f
    val side = min(size.width, size.height - rail * (if (two) 2f else 1f)).coerceAtLeast(10f); val u = side / (1f + rim * 2)
    private val whole = side + rail * (if (two) 2f else 1f); val corner = Offset((size.width - side) / 2, (size.height - whole) * (if (two) .5f else .75f) + if (two) rail else 0f); val o = corner + Offset(rim * u, rim * u)
    fun at(x: Float, y: Float) = Offset(o.x + x * u, o.y + y * u)
    val low = corner.y + side + rail * .54f; val high = corner.y - rail * .54f; val left = at(Carrom.FROM, 0f).x; val right = at(1f - Carrom.FROM, 0f).x; val thumb = rail * .40f
    fun railY(who: Int) = if (who == 0) low else high
}

private class CarromScene(s: CarromState) {
    var table = Carrom.table(s); var rolling = false; var since = 0f; val sunk = HashMap<Int, Float>(); val sunkAt = HashMap<Int, Pair<Float, Float>>()
    fun reset(s: CarromState) { table = Carrom.table(s); sunk.clear(); sunkAt.clear() }
}

@Composable
internal fun CarromGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { CarromRoom(game, state, store, endless) }
}

@Composable
private fun CarromRoom(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<DuoSave<CarromState>>(store, game.id, session) { d -> (d.solo == null || d.solo.endless == endless && (endless || d.solo.level == level)) && (d.solo ?: d.duo)?.xs?.size == 20 }
    fun seed() = Random.nextInt(1, 1_000_000)
    var solo by remember(session) { mutableStateOf(saved?.solo ?: Carrom.new(level, if (state.dailyModeActive) currentEpochDay().toInt() else seed(), endless, false)) }
    var duo by remember(session) { mutableStateOf(saved?.duo ?: Carrom.new(1, seed(), true, true)) }
    var two by remember(session) { mutableStateOf(saved?.two ?: false) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { DuoSave(solo, duo, two) }
    key(two) {
        CarromTable(game, store, if (two) duo else solo, { if (two) duo = it else solo = it }, two, endless, finished, state.dailyModeActive,
            onTwo = { if (it != two) { store.playTap(); two = it } },
            onEnd = { s ->
                val won = s.winner == 0
                if (!two && !endless) { finished = true; if (won) store.recordVaultWin(game, 100 + TableCup(level).bonus + Carrom.points(s) * 25 + level * 10, TableCup(level).win(), Carrom.stars(s)) else store.recordVaultLoss(game, "The computer wins", if (s.left(0) <= 2) "So close. Only ${s.left(0)} of yours left" else "Take the easy pieces near the pockets first") }
                else { val a = s.won + if (won) 1 else 0; val b = s.lost + if (won) 0 else 1; val next = Carrom.new(if (two) 1 else level + a, seed(), true, two, first = 1 - s.winner, from = s.copy(won = a, lost = b)); if (!two) store.updateVaultBestScore(game, a * 100); if (two) duo = next else solo = next }
            })
    }
}

private fun carromWords(r: CarromResult, me: Int, two: Boolean) = when (r.note) {
    CarromNote.FOUL -> if (two || me == 0) "The striker went down. A piece goes back" else "The computer lost its striker"
    CarromNote.QUEEN -> if (two || me == 0) "The queen! Now cover her with one of your own" else "The computer has the queen and must cover her"
    CarromNote.QUEEN_BACK -> "Not covered. The queen goes back"; CarromNote.LAST_BACK -> "The queen goes before the last piece"; else -> ""
}

@Composable
private fun CarromTable(game: VaultGame, store: TopGamesStore, now: CarromState, set: (CarromState) -> Unit, two: Boolean, endless: Boolean, finished: Boolean, daily: Boolean, onTwo: (Boolean) -> Unit, onEnd: (CarromState) -> Unit) {
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember { Sparks() }
    val scene = remember { CarromScene(now) }; val clock = remember { SportClock(Carrom.DT) }
    var shown by remember { mutableStateOf(now) }; var busy by remember { mutableStateOf(false) }; var rolling by remember { mutableStateOf(false) }
    var angle by remember { mutableStateOf(0f) }; var power by remember { mutableStateOf(0f) }; var aiming by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf(if (now.shots == 0 && !two) "Pull back and let go" else "") }; var cheer by remember { mutableStateOf<String?>(null) }
    val show = remember { Animatable(0f) }; val drop = remember { Animatable(1f) }
    LaunchedEffect(Unit) { show.animateTo(1f, tween(450)) }
    val latest by rememberUpdatedState(now)

    fun shoot(shot: CarromShot) {
        if (rolling) return
        busy = true; aiming = false; val before = latest
        scope.launch {
            val done = withContext(Dispatchers.Default) { Carrom.play(before, shot) }
            scene.reset(before); Carrom.strike(scene.table, before, shot); store.playClip("carrom_striker_flick.wav", gain = .4f + .6f * shot.power); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            power = 0f; scene.since = 0f; note = ""; val fresh = done.state; set(fresh); rolling = true
            while (rolling) delay(30)
            delay(130); drop.snapTo(0f); shown = fresh; scene.reset(fresh); note = carromWords(done, before.turn, two)
            if (done.note == CarromNote.FOUL) store.playClip("sugar_no.wav", gain = .5f)
            if (done.note == CarromNote.COVERED && (two || before.turn == 0)) { cheer = "Queen covered!"; store.playEffect(FoleyEffect.SUGAR_WIN) } else if (done.note == CarromNote.POTTED && done.potted.size > 1 && (two || before.turn == 0)) cheer = if (done.potted.size == 2) "Two at once!" else "${done.potted.size} at once!"
            if (cheer != null) scope.launch { delay(1100); cheer = null }
            if (fresh.winner >= 0) {
                val win = fresh.winner == 0 || two; if (win && (endless || two)) { for (i in 0..5) sparks.burst(Offset(200f + i * 90f, 500f), listOf(LightWood, QueenRed, One)[i % 3], 70f, 12); store.playEffect(FoleyEffect.SUGAR_WIN) }
                cheer = if (!endless && !two) null else if (two) "Player ${fresh.winner + 1} wins!" else if (fresh.winner == 0) "You win!" else "The computer wins"; delay(if (endless || two) 1700 else 180); onEnd(fresh)
                if (endless || two) { cheer = null; delay(60); var wait = 0; while (latest.winner >= 0 && wait++ < 60) delay(16); shown = latest; scene.reset(latest); show.snapTo(0f); store.playClip("pool_rack.wav"); show.animateTo(1f, tween(450)) } else return@launch
            }
            launch { drop.animateTo(1f, tween(220)) }; busy = false
        }
    }
    // Opened on a board that was already over (left during the cheer): finish it, and in Endless or for two wait for the next board before going on.
    LaunchedEffect(Unit) { if (now.winner >= 0) { busy = true; delay(400); onEnd(now); if (endless || two) { var wait = 0; while (latest.winner >= 0 && wait++ < 60) delay(16); shown = latest; scene.reset(latest); busy = false } } }

    // Keyed on the turn, not on [shown]: sliding the striker changes [shown], which must not restart the computer's go.
    LaunchedEffect(shown.turn, shown.shots, shown.winner, busy, finished) {
        if (two || busy || finished || shown.turn != 1 || shown.winner >= 0) return@LaunchedEffect
        val s = latest; val shot = withContext(Dispatchers.Default) { Carrom.think(s) }; delay(380)
        val from = s.place; val go = Animatable(0f); if (abs(shot.place - from) > .01f) go.animateTo(1f, tween(260 + (500 * abs(shot.place - from)).toInt(), easing = FastOutSlowInEasing)) { shown = shown.copy(place = from + (shot.place - from) * value) }
        set(s.copy(place = shot.place)); delay(120); angle = shot.angle; aiming = true; go.snapTo(0f); go.animateTo(1f, tween(520, easing = FastOutSlowInEasing)) { power = shot.power * value }; delay(130); shoot(shot)
    }

    SportLoop(clock, rolling || scene.sunk.isNotEmpty()) { dt ->
        if (rolling) {
            scene.table.step(dt) { what, p, _, v ->
                val loud = (v / 2.6f).coerceIn(0f, 1f)
                when (what) {
                    Touch.DISC -> if (v > .04f) store.playClip("carrom_coin_clack_0${1 + (v * 10).toInt() % 3}.wav", gain = .12f + .8f * loud)
                    Touch.WALL -> if (v > .12f) store.playClip("wood_piece_place_heavy.wav", 3, .08f + .45f * loud)
                    Touch.POCKET -> { val i = scene.table.discs.indexOf(p); val h = Carrom.Pockets.minBy { hypot(it.x - p.x, it.y - p.y) }; scene.sunk[i] = 0f; scene.sunkAt[i] = h.x to h.y; store.playClip("pool_pocket_drop.wav", 3, .6f + .4f * loud); haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
                }
            }
            scene.since += dt; clock.pace = if (scene.since > 2.2f && scene.table.discs.maxOf { if (it.live) it.speed else 0f } < .35f) 1.8f else 1.05f
            // The rules already know where everything ends; never let a piece that will not settle hold up the next turn.
            if (scene.table.still && scene.sunk.values.all { it > .35f } || scene.since > 16f) rolling = false
        }
        for (i in scene.sunk.keys.toList()) scene.sunk[i] = scene.sunk.getValue(i) + dt; if (!rolling) scene.sunk.keys.removeAll { scene.sunk.getValue(it) > .5f }
    }

    val free by rememberUpdatedState(!busy && !finished && shown.winner < 0 && (two || shown.turn == 0))
    SportTable(
        top = { m, _ ->
            val s = shown; val names = if (two) "Player 1" to "Player 2" else "You" to "Computer"
            fun tray(who: Int): @Composable () -> Unit = { CoinTray(s, who) }
            DuoCard(m, if (two) "Two players  ·  ${s.won} to ${s.lost}" else if (endless) "Endless  ·  ${s.won} to ${s.lost}" else TableCup(s.level).title,
                Side(names.first, "${s.left(0)}", s.turn == 0 && s.winner < 0, One, tray(0)), Side(names.second, "${s.left(1)}", s.turn == 1 && s.winner < 0, Other, tray(1)))
        },
        tools = { m, wide -> DuoTools(m, wide, two, { if (!rolling) onTwo(it) }, if (daily || two) null else { mm -> EndlessTool(mm, store, game.id, endless, !finished && !rolling) }) },
        slim = if (two) .78f else .79f, broad = 1.2f
    ) { _ ->
        Box(Modifier.fillMaxSize()) {
            Spacer(Modifier.fillMaxSize().drawWithCache { val lay = CarromLayout(size, density, two); val pic = bakeBoard(lay, size, density, if (two || endless) 0 else TableCup(now.level).round); onDrawBehind { drawImage(pic) } })
            Canvas(Modifier.fillMaxSize().semantics { contentDescription = if (two) {
                    val direction = if (shown.turn == 0) "down" else "up"
                    "Player ${shown.turn + 1}. Pull $direction and release. ${shown.left(shown.turn)} pieces left."
                } else "Carrom board. ${if (shown.turn == 0) "Your turn" else "The other player's turn"}. You have ${shown.left(0)} pieces left" }.pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(); down.consume(); if (!free) return@awaitEachGesture
                    val lay = CarromLayout(Size(size.width.toFloat(), size.height.toFloat()), density, two); val p = down.position; val who = latest.turn; val slide = abs(p.y - lay.railY(who)) < 30.dp.toPx() && p.x in lay.left - 40.dp.toPx()..lay.right + 40.dp.toPx()
                    val was = latest.place; var heard = latest.place
                    while (true) {
                        val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break; ch.consume(); val q = ch.position
                        if (slide) {
                            // Pressing next to the thumb moves it there; holding it moves it exactly with the finger.
                            val on = abs(p.x - lay.at(was, 0f).x) < lay.thumb * 1.4f; val x = if (on) was + (q.x - p.x) / lay.u else (q.x - lay.o.x) / lay.u
                            val s = latest.copy(place = Carrom.placeNear(latest, x)); if (s.place != latest.place) { set(s); shown = s; scene.table.discs[0].put(s.place, Carrom.baseY(who)); if (abs(s.place - heard) > .03f) { heard = s.place; store.playClip("wood_piece_lift.wav", 5, .25f) } }
                        } else {
                            val d = q - p; val long = d.getDistance() / lay.u; val back = if (who == 0) d.y else -d.y
                            if (long > .02f && back > long * .04f) { angle = atan2(-d.y, -d.x); power = ((long - .02f) / .40f).coerceIn(0f, 1f); aiming = true } else { power = 0f; aiming = false }
                        }
                        if (!ch.pressed) break
                    }
                    if (!slide && aiming) { if (power > .06f) shoot(CarromShot(latest.place, angle, power)) else { power = 0f; aiming = false } }
                }
            }) {
                clock.frame; val lay = CarromLayout(size, density, two); val s = shown
                drawStrikerTrack(lay, s, 0, s.turn == 0 && free, One); if (two) drawStrikerTrack(lay, s, 1, s.turn == 1 && free, Other)
                val ready = !rolling && s.winner < 0; if (ready && aiming) drawFlick(lay, scene, s, angle, power)
                drawPieces(lay, scene, s, clock.blend, show.value, rolling, drop.value, ready)
                if (ready && free && !aiming) { val c = lay.at(s.place, Carrom.baseY(s.turn)); drawCircle(Color.White.copy(alpha = .85f), lay.u * Carrom.STRIKER * 1.35f, c, style = Stroke(2.dp.toPx())) }
            }
            SparkLayer(sparks, Modifier.fillMaxSize())
            Cheer(cheer)
            if (two && free && !aiming && shown.shots == 0) {
                val direction = if (shown.turn == 0) "down ↓" else "up ↑"
                NotePill("Player ${shown.turn + 1} · Pull $direction",
                    if (shown.turn == 0) androidx.compose.ui.Alignment.TopCenter else androidx.compose.ui.Alignment.BottomCenter)
            } else if (cheer == null) NotePill(note, androidx.compose.ui.Alignment.TopCenter)
        }
    }
}

@Composable
private fun CoinTray(s: CarromState, who: Int) = Canvas(Modifier.fillMaxWidth().height(17.dp)) {
    val r = min(size.height / 2, size.width / 21f) * .96f; val ids = if (who == 0) 1..9 else 10..18
    ids.forEachIndexed { i, p -> val c = Offset(r + i * r * 2.06f, size.height / 2); drawCircle(Look.InkSoft.copy(alpha = .20f), r * .9f, c); if (s.up(p)) { drawCoin(c, r, pieceColour(p)); if (who == 1) drawCircle(Color.White.copy(alpha = .40f), r * .95f, c, style = Stroke(1.dp.toPx())) } }
    if (s.queenBy == who) { val c = Offset(r + 9.2f * r * 2.06f, size.height / 2); drawCoin(c, r, QueenRed); if (!s.covered) drawCircle(Color.White, r * .4f, c, style = Stroke(1.5.dp.toPx())) }
}

// ==================== DRAWING ====================

/** A turned wooden piece: a lit edge, two grooves and a shine. */
internal fun DrawScope.drawCoin(c: Offset, r: Float, col: Color) {
    drawCircle(Brush.linearGradient(listOf(col.lit(.30f), col, col.lit(-.35f)), c - Offset(r, r), c + Offset(r, r)), r, c)
    drawCircle(Brush.linearGradient(listOf(col.lit(-.14f), col.lit(.14f)), c - Offset(r, r) * .8f, c + Offset(r, r) * .8f), r * .80f, c)
    drawCircle(col.lit(-.30f), r * .62f, c, style = Stroke(r * .07f)); drawCircle(col.lit(.28f), r * .56f, c, style = Stroke(r * .05f)); drawCircle(col.lit(-.22f), r * .30f, c, style = Stroke(r * .06f)); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(col.lit(.20f), col.lit(-.04f)), c, r * .28f), r * .27f, c)
    drawArc(Color.White.copy(alpha = .55f), 200f, 70f, false, c - Offset(r * .90f, r * .90f), Size(r * 1.8f, r * 1.8f), style = Stroke(r * .09f, cap = StrokeCap.Round))
}

internal fun DrawScope.drawStriker(c: Offset, r: Float, col: Color, turn: Float = 0f) {
    val ivory = Color(0xFFFFFAEE)
    drawCircle(Brush.linearGradient(listOf(Color.White, ivory, Color(0xFFC9BD9F)), c - Offset(r, r), c + Offset(r, r)), r, c); drawCircle(col, r * .80f, c, style = Stroke(r * .13f)); drawCircle(Color(0xFFE9B949), r * .64f, c, style = Stroke(r * .05f))
    rotate(turn, c) { for (i in 0 until 6) { val a = i * PIf / 3; val d = Offset(cos(a), sin(a)); val n = Offset(-d.y, d.x); drawPath(Path().apply { moveTo(c.x + d.x * r * .56f, c.y + d.y * r * .56f); lineTo(c.x + d.x * r * .30f + n.x * r * .13f, c.y + d.y * r * .30f + n.y * r * .13f); lineTo(c.x + d.x * r * .12f, c.y + d.y * r * .12f); lineTo(c.x + d.x * r * .30f - n.x * r * .13f, c.y + d.y * r * .30f - n.y * r * .13f); close() }, if (i % 2 == 0) col else Color(0xFFE9B949)) } }
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(0f to Color.White.copy(alpha = .55f), 1f to Color.Transparent, center = c - Offset(r * .38f, r * .45f), radius = r * .6f), r * .6f, c - Offset(r * .25f, r * .30f)); drawArc(Color.White, 200f, 70f, false, c - Offset(r * .93f, r * .93f), Size(r * 1.86f, r * 1.86f), style = Stroke(r * .07f, cap = StrokeCap.Round))
}

/** Frame, birch board, nets, base lines, arrows and the flower in the middle. Painted once. */
private fun bakeBoard(lay: CarromLayout, size: Size, density: Float, round: Int): ImageBitmap = bake(size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1)) { drawBoard(lay.corner, lay.side, lay.o, lay.u, density, round) }

private fun DrawScope.drawBoard(c: Offset, side: Float, o: Offset, u: Float, density: Float, round: Int = 0) {
    fun at(x: Float, y: Float) = Offset(o.x + x * u, o.y + y * u)
    val rng = Random(11); val rad = CornerRadius(u * .05f); val line = Color(0xFF3A2320); val red = Color(0xFFC8303A); val w = (u * .0034f).coerceAtLeast(1f)
    for (i in 7 downTo 1) drawRoundRect(Color.Black.copy(alpha = .05f), c + Offset(-i * density, i * 1.1f * density), Size(side + i * 2f * density, side + i * .7f * density), CornerRadius(u * .05f + i * density))
    drawRoundRect(Brush.linearGradient(when (round) {
        1 -> listOf(Color(0xFF784832), Color(0xFF492B24), Color(0xFF281417))
        2 -> listOf(Color(0xFF533C46), Color(0xFF372435), Color(0xFF221426))
        else -> listOf(Color(0xFF8A4A2C), Color(0xFF5B2A18), Color(0xFF3C190E))
    }, c, c + Offset(side, side)), c, Size(side, side), rad)
    repeat(70) { val k = rng.nextFloat(); val top = rng.nextBoolean(); val col = (if (it % 2 == 0) Color(0xFF240D06) else Color(0xFFC07C4C)).copy(alpha = .13f); val e = o.x - c.x; val q = rng.nextFloat() * e; if (top) { val y = if (it % 4 < 2) c.y + q else c.y + side - q; drawLine(col, Offset(c.x + side * k * .7f, y), Offset(c.x + side * (k * .7f + .3f), y + density), density) } else { val x = if (it % 4 < 2) c.x + q else c.x + side - q; drawLine(col, Offset(x, c.y + side * k * .7f), Offset(x + density, c.y + side * (k * .7f + .3f)), density) } }
    drawRoundRect(Brush.linearGradient(listOf(Color(0xFFE0A878).copy(alpha = .8f), Color(0xFF2A0F07).copy(alpha = .7f)), c, c + Offset(side, side)), c + Offset(density, density), Size(side - 2 * density, side - 2 * density), rad, style = Stroke(1.6f * density))
    for ((x, y) in listOf(0f to 0f, 1f to 0f, 0f to 1f, 1f to 1f)) { val m = at(x * 1.085f - .0425f, y * 1.085f - .0425f); val r = u * .011f; drawCircle(Brush.linearGradient(listOf(Color(0xFFFFE9AE), Color(0xFFA97824)), m - Offset(r, r), m + Offset(r, r)), r, m); drawLine(Color(0xFF6D4B12), m - Offset(r * .6f, r * .6f), m + Offset(r * .6f, r * .6f), r * .25f) }
    // The board itself, lower than the frame: grain, varnish, light from the upper left.
    val b = Size(u, u); drawRect(Color(0xFF23100A), o - Offset(u * .006f, u * .006f), Size(u * 1.012f, u * 1.012f)); drawRect(Brush.linearGradient(when (round) {
        1 -> listOf(Color(0xFFFFEBD2), Color(0xFFF6D3AC), Color(0xFFE9BE97))
        2 -> listOf(Color(0xFFFFE9BC), Color(0xFFF1C877), Color(0xFFC89554))
        else -> listOf(Color(0xFFF6DDAE), Color(0xFFEBC88C), Color(0xFFDDB270))
    }, o, o + Offset(u, u)), o, b)
    repeat(150) { val y = rng.nextFloat() * u; val bend = (rng.nextFloat() - .5f) * u * .03f; val a = .03f + .07f * rng.nextFloat(); val p = Path().apply { moveTo(o.x, o.y + y); cubicTo(o.x + u * .3f, (o.y + y + bend).coerceIn(o.y, o.y + u), o.x + u * .6f, (o.y + y - bend).coerceIn(o.y, o.y + u), o.x + u, (o.y + y + bend * .4f).coerceIn(o.y, o.y + u)) }; drawPath(p, (if (it % 3 == 0) Color(0xFFFFF4D6) else Color(0xFFA06A2C)).copy(alpha = a), style = Stroke(density * (.6f + rng.nextFloat()))) }
    drawRect(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White.copy(alpha = .30f), Color.Transparent), at(.30f, .26f), u * .55f), o, b)
    // Base lines with their red ends.
    val half = .0250f; val from = .182f
    for (s in 0 until 4) rotate(s * 90f, at(.5f, .5f)) {
        val y = 1f - Carrom.BASE; drawLine(line, at(from, y - half), at(1 - from, y - half), w * .8f); drawLine(line, at(from, y + half), at(1 - from, y + half), w * 2.1f)
        for (x in listOf(from, 1 - from)) { drawCircle(Color(0xFFF1D29B), u * half, at(x, y)); drawCircle(line, u * half, at(x, y), style = Stroke(w)); drawCircle(red, u * half * .70f, at(x, y)) }
        // The arrow towards the pocket.
        val a = at(.105f, .895f); val z = at(.315f, .685f); drawLine(line, a, z, w); val d = Offset(-.7071f, .7071f); val n = Offset(.7071f, .7071f); val h = u * .020f; drawPath(Path().apply { moveTo(a.x + d.x * h * .9f, a.y + d.y * h * .9f); lineTo(a.x + n.x * h * .5f - d.x * h * .3f, a.y + n.y * h * .5f - d.y * h * .3f); lineTo(a.x - n.x * h * .5f - d.x * h * .3f, a.y - n.y * h * .5f - d.y * h * .3f); close() }, line)
        val k = u * .042f; val e = at(.315f, .685f) + Offset(k * .7071f, -k * .7071f); drawArc(line, 170f, 290f, false, e - Offset(k, k), Size(k * 2, k * 2), style = Stroke(w)); drawCircle(red, u * .006f, z)
    }
    // The middle: two rings and an eight leaf flower.
    val m = at(.5f, .5f); val big = u * .136f; drawCircle(line, big, m, style = Stroke(w * 1.8f)); drawCircle(line, big * .93f, m, style = Stroke(w * .8f))
    for (i in 0 until 8) rotate(i * 45f, m) { val p = Path().apply { moveTo(m.x, m.y - big * .16f); quadraticTo(m.x + big * .30f, m.y - big * .52f, m.x, m.y - big * .90f); quadraticTo(m.x - big * .30f, m.y - big * .52f, m.x, m.y - big * .16f) }; drawPath(p, if (i % 2 == 0) red.copy(alpha = .85f) else Color(0xFF2F7F62).copy(alpha = .80f)); drawPath(p, line, style = Stroke(w * .7f)) }
    drawCircle(red, u * Carrom.COIN, m); drawCircle(line, u * Carrom.COIN, m, style = Stroke(w))
    // The frame throws a shadow on the board.
    val sh = u * .030f; drawRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = .42f), Color.Transparent), o.y, o.y + sh), o, Size(u, sh)); drawRect(Brush.horizontalGradient(listOf(Color.Black.copy(alpha = .34f), Color.Transparent), o.x, o.x + sh * .8f), o, Size(sh * .8f, u)); drawLine(Color(0xFFD79A68).copy(alpha = .7f), at(0f, 1f), at(1f, 1f), 1.5f * density); drawLine(Color(0xFFD79A68).copy(alpha = .5f), at(1f, 0f), at(1f, 1f), 1.5f * density)
    for (p in Carrom.Pockets) {
        val q = at(p.x, p.y); val r = u * p.r; drawCircle(Color(0xFF7A4A22), r * 1.10f, q); drawCircle(com.topgames.ui.SafeBrush.radialGradient(0f to Color(0xFF1B0F0B), .75f to Color(0xFF0C0605), 1f to Color(0xFF3A2016), center = q + Offset(r * .12f, r * .16f), radius = r * 1.05f), r, q)
        for (i in -2..2) { val k = r * .9f; val v = i * r * .36f; val l = kotlin.math.sqrt((k * k - v * v).coerceAtLeast(0f)); drawLine(Color(0xFFD9CDB8).copy(alpha = .20f), q + Offset(v, -l), q + Offset(v + r * .06f, l), density * .9f); drawLine(Color(0xFFD9CDB8).copy(alpha = .20f), q + Offset(-l, v), q + Offset(l, v + r * .06f), density * .9f) }
        drawArc(Color.White.copy(alpha = .25f), 20f, 100f, false, q - Offset(r, r), Size(r * 2, r * 2), style = Stroke(1.4f * density))
    }
}

private fun DrawScope.drawPieces(lay: CarromLayout, scene: CarromScene, s: CarromState, blend: Float, show: Float, rolling: Boolean, drop: Float, striker: Boolean) {
    val ds = scene.table.discs; val off = lay.u * .010f
    fun spot(d: Disc) = if (rolling) lay.at(d.px + (d.x - d.px) * blend, d.py + (d.y - d.py) * blend) else lay.at(d.x, d.y)
    for (i in 1..19) if (ds[i].live) { val r = lay.u * Carrom.COIN; drawCircle(Color.Black.copy(alpha = .34f * show), r * 1.06f, spot(ds[i]) + Offset(off * .8f, off)) }
    for ((i, t) in scene.sunk) { if (t > .34f) continue; val k = t / .34f; val d = ds[i]; val (hx, hy) = scene.sunkAt.getValue(i); val c = lay.at(d.x + (hx - d.x) * k, d.y + (hy - d.y) * k); val r = lay.u * d.r * (1f - .32f * k); if (i == 0) drawStriker(c, r, if (s.turn == 0) One else Other) else drawCoin(c, r, pieceColour(i)); drawCircle(Color.Black.copy(alpha = (k * 1.1f).coerceIn(0f, 1f)), r * 1.03f, c) }
    val grow = show * show * (3 - 2 * show)
    for (i in 1..19) if (ds[i].live) { val c = spot(ds[i]); val m = lay.at(.5f, .5f); drawCoin(if (show < 1f) m + (c - m) * (.2f + .8f * grow) else c, lay.u * Carrom.COIN * (.5f + .5f * grow), pieceColour(i)) }
    if (rolling && ds[0].live || striker) { val c = if (rolling) spot(ds[0]) else lay.at(s.place, Carrom.baseY(s.turn)); val k = if (rolling) 1f else drop; val r = lay.u * Carrom.STRIKER * (1f + .35f * (1f - k)); if (k > 0f) { drawCircle(Color.Black.copy(alpha = .36f * k), r * 1.05f, c + Offset(off * (1f + 2 * (1 - k)), off * (1.25f + 2 * (1 - k)))); drawStriker(c, r, if (s.turn == 0) One else Other, if (rolling) ds[0].x * 220f else s.place * 220f) } }
}

private fun DrawScope.drawFlick(lay: CarromLayout, scene: CarromScene, s: CarromState, angle: Float, power: Float) {
    val y = Carrom.baseY(s.turn); val c = lay.at(s.place, y); val d = Offset(cos(angle), sin(angle)); val r = lay.u * Carrom.STRIKER; val thin = 1.8.dp.toPx(); val ink = Color(0xFF2B1714); val col = lerp(Color(0xFF2FBE6C), lerp(Color(0xFFFFC23D), Color(0xFFF0403A), ((power - .5f) * 2f).coerceIn(0f, 1f)), (power * 2f).coerceIn(0f, 1f))
    // How far it is pulled back, as a glowing tail.
    val back = c - d * (r * 1.1f + lay.u * .24f * power); val n = Offset(-d.y, d.x) * (r * .95f); drawPath(Path().apply { moveTo(c.x + n.x, c.y + n.y); lineTo(back.x, back.y); lineTo(c.x - n.x, c.y - n.y); close() }, Brush.linearGradient(listOf(col.copy(alpha = .85f), col.copy(alpha = .10f)), c, back)); drawCircle(col.copy(alpha = .35f), r * 1.5f, c); drawCircle(col, r * 1.28f, c, style = Stroke(thin * 1.5f))
    scene.table.look(scene.table.discs[0], d.x, d.y, s.place, y)?.let { m ->
        val g = lay.at(m.x, m.y); val long = (g - c).getDistance(); val dash = PathEffect.dashPathEffect(floatArrayOf(thin * 5, thin * 3.4f)); if (long > r * 2) drawLine(ink.copy(alpha = .80f), c + d * (r * 1.3f), g - d * r, thin, StrokeCap.Round, dash)
        drawCircle(Color.White.copy(alpha = .35f), r, g); drawCircle(ink.copy(alpha = .85f), r, g, style = Stroke(thin)); val b = m.disc
        if (b != null) { val full = -(m.nx * d.x + m.ny * d.y); val q = lay.at(b.x, b.y); val w = Offset(-m.nx, -m.ny); drawLine(Color(0xFFD9283C), q + w * (lay.u * Carrom.COIN * 1.1f), q + w * (lay.u * (Carrom.COIN + .02f + .17f * full)), thin * 1.6f, StrokeCap.Round) }
        else { val v = d.x * m.nx + d.y * m.ny; val w = Offset(d.x - 2 * v * m.nx, d.y - 2 * v * m.ny); drawLine(ink.copy(alpha = .5f), g + w * r, g + w * (r * 5), thin, StrokeCap.Round, dash) }
    }
}

private fun DrawScope.drawStrikerTrack(lay: CarromLayout, s: CarromState, who: Int, on: Boolean, col: Color) {
    val y = lay.railY(who); val h = 14.dp.toPx(); val a = Offset(lay.left - h, y - h / 2); val k = if (on) 1f else .45f
    drawRoundRect(Color(0xFF1C1430).copy(alpha = .80f * k + .08f), a, Size(lay.right - lay.left + h * 2, h), CornerRadius(h / 2)); drawRoundRect(Color.White.copy(alpha = .35f * k), a, Size(lay.right - lay.left + h * 2, h), CornerRadius(h / 2), style = Stroke(1.2.dp.toPx()))
    for (i in 1..9) drawCircle(Color.White.copy(alpha = .45f * k), 1.6.dp.toPx(), Offset(lay.left + (lay.right - lay.left) * i / 10f, y))
    val x = if (s.turn == who) lay.at(s.place, 0f).x else (lay.left + lay.right) / 2; val c = Offset(x, y); drawCircle(Color.Black.copy(alpha = .3f * k), lay.thumb * 1.05f, c + Offset(0f, 2.5.dp.toPx())); if (on) drawStriker(c, lay.thumb, col, s.place * 220f) else { drawCircle(Color(0xFFB9B1A4), lay.thumb, c); drawCircle(Color(0xFF8E867A), lay.thumb * .75f, c, style = Stroke(lay.thumb * .12f)) }
    if (on) for (d in listOf(-1f, 1f)) { val q = c + Offset(d * lay.thumb * 1.45f, 0f); val z = lay.thumb * .26f; drawPath(Path().apply { moveTo(q.x - d * z * .5f, q.y - z); lineTo(q.x + d * z * .5f, q.y); lineTo(q.x - d * z * .5f, q.y + z) }, Color.White, style = Stroke(2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)) }
}

// ==================== HOW TO PLAY AND COVER ====================

/** The lower part of a board, filling the picture. Returns how big one board is. */
private fun DrawScope.guideBoard(wide: Float = 1.25f, low: Float = 1.02f): Pair<Offset, Float> {
    val u = size.width / wide; val o = Offset((size.width - u) / 2, size.height - u * low); val rim = u * .085f; drawRect(Color(0xFF5B2A18)); drawBoard(o - Offset(rim, rim), u + rim * 2, o, u, density); return o to u
}

internal val CarromGuide = listOf(
    GuidePage("Slide, then pull back", "Move the striker with the slider. Then pull back on the board and let go. Further is harder.", 3.6f) { t, _ ->
        val (o, u) = guideBoard(1.22f, 1.10f); val x = .42f + .16f * glide(t, .3f, 1.1f); val y = Carrom.baseY(0); fun at(a: Float, b: Float) = o + Offset(a * u, b * u)
        val goal = Offset(.70f, .60f); val d = (goal - Offset(x, y)).let { it / it.getDistance() }; val pull = if (t < 2.4f) glide(t, 1.4f, 2.2f) else 0f; val go = ((t - 2.4f) * 1.6f).coerceAtLeast(0f); val hit = (goal - Offset(x, y)).getDistance() - Carrom.COIN - Carrom.STRIKER
        val r = u * Carrom.STRIKER; val c = at(x, y) + d * (u * min(go, hit)); val q = at(goal.x, goal.y) + d * (u * (go - hit).coerceIn(0f, .5f)); drawCircle(Color.Black.copy(alpha = .3f), r * .75f, q + Offset(r * .2f, r * .3f)); drawCoin(q, u * Carrom.COIN, LightWood)
        if (pull > 0f) { val back = c - d * (u * .24f * pull); val n = Offset(-d.y, d.x) * r; drawPath(Path().apply { moveTo(c.x + n.x, c.y + n.y); lineTo(back.x, back.y); lineTo(c.x - n.x, c.y - n.y); close() }, Color(0xFFFFA23D).copy(alpha = .75f)); drawLine(Color(0xFF2B1714), c + d * r * 1.3f, at(goal.x, goal.y) - d * r * 2f, 2.dp.toPx(), StrokeCap.Round, PathEffect.dashPathEffect(floatArrayOf(14f, 9f))) }
        drawCircle(Color.Black.copy(alpha = .3f), r, c + Offset(r * .2f, r * .35f)); drawStriker(c, r, One); val s = size.height * .17f; if (t < 1.25f) drawFinger(c + Offset(0f, r * .6f), s, 1f - glide(t, 1.1f, 1.25f), true) else if (t < 2.7f) drawFinger(c - d * (u * .24f * pull), s, 1f - glide(t, 2.4f, 2.7f), t < 2.4f)
    },
    GuidePage("Yours are the light ones", "Send your nine light pieces into the four pockets before the computer clears the dark ones.", 3.2f) { t, _ ->
        val (o, u) = guideBoard(1.05f, 1.0f); fun at(a: Float, b: Float) = o + Offset(a * u, b * u)
        val spots = listOf(.36f to .62f, .62f to .70f, .48f to .78f, .74f to .60f); for ((i, p) in spots.withIndex()) { val light = i % 2 == 0; val k = if (light) glide(t, .5f + i * .5f, 1.1f + i * .5f) else 0f; val h = if (i == 0) Offset(HoleAt, 1 - HoleAt) else Offset(1 - HoleAt, 1 - HoleAt); val x = p.first + (h.x - p.first) * k; val y = p.second + (h.y - p.second) * k; val r = u * Carrom.COIN * 1.5f * (1f - .5f * glide(k, .85f, 1f)); if (k < 1f) { drawCircle(Color.Black.copy(alpha = .3f), r, at(x, y) + Offset(r * .2f, r * .35f)); drawCoin(at(x, y), r, if (light) LightWood else DarkWood) } }
    },
    GuidePage("Cover the red queen", "She is worth three points. After you pocket her, pocket one of your own straight away or she goes back.", 3.6f) { t, _ ->
        val (o, u) = guideBoard(1.05f, 1.0f); fun at(a: Float, b: Float) = o + Offset(a * u, b * u)
        fun go(x: Float, y: Float, k: Float, col: Color, z: Float) { if (k < 1f) { val q = at(x + (1 - HoleAt - x) * k, y + (1 - HoleAt - y) * k); val r = u * Carrom.COIN * z * (1f - .5f * glide(k, .85f, 1f)); drawCircle(Color.Black.copy(alpha = .3f), r, q + Offset(r * .2f, r * .35f)); drawCoin(q, r, col) } }
        go(.55f, .70f, glide(t, 1.8f, 2.5f), LightWood, 1.6f); go(.68f, .58f, glide(t, .6f, 1.3f), QueenRed, 1.9f); if (t > 2.5f) drawCircle(Color(0xFFFFE27A).copy(alpha = 1f - glide(t, 2.9f, 3.5f)), u * (.05f + .05f * glide(t, 2.5f, 3.1f)), at(1 - HoleAt, 1 - HoleAt), style = Stroke(4.dp.toPx()))
    },
    GuidePage("Keep your striker out", "If the striker falls into a pocket, one of your pieces goes back on the board and the turn is over.", 3.2f) { t, _ ->
        val (o, u) = guideBoard(1.05f, 1.0f); fun at(a: Float, b: Float) = o + Offset(a * u, b * u)
        val k = glide(t, .4f, 1.2f); val r = u * Carrom.STRIKER * 1.4f * (1f - .5f * glide(k, .85f, 1f)); if (k < 1f) { val c = at(.5f + (1 - HoleAt - .5f) * k, .68f + (1 - HoleAt - .68f) * k); drawCircle(Color.Black.copy(alpha = .3f), r, c + Offset(r * .2f, r * .35f)); drawStriker(c, r, One) }
        val b = glide(t, 1.5f, 2.3f); if (b > 0f) { val c = at(1 - HoleAt + (.5f - 1 + HoleAt) * b, 1 - HoleAt + (.66f - 1 + HoleAt) * b); val rr = u * Carrom.COIN * 1.6f * (1f + .5f * sin(b * PIf)); drawCircle(Color.Black.copy(alpha = .25f), rr, c + Offset(rr * .2f, rr * (.35f + sin(b * PIf)))); drawCoin(c, rr, LightWood) }
    }
)
private const val HoleAt = Carrom.HOLE

internal fun DrawScope.drawCarromCover() {
    val h = min(size.width * .84f, size.height * .84f); val c = center; rotate(-9f, c) {
        val u = h / 1.17f; val o = c - Offset(u / 2, u / 2); drawBoard(c - Offset(h / 2, h / 2), h, o, u, density)
        fun put(x: Float, y: Float, r: Float, col: Color?) { val q = o + Offset(x * u, y * u); drawCircle(Color.Black.copy(alpha = .32f), r * u * 1.04f, q + Offset(u * .014f, u * .02f)); if (col == null) drawStriker(q, r * u, One, 20f) else drawCoin(q, r * u, col) }
        put(.5f, .40f, .068f, QueenRed); for (i in 0 until 6) { val a = i * PIf / 3 + .3f; put(.5f + sin(a) * .139f, .40f - cos(a) * .139f, .066f, if (i % 2 == 0) LightWood else DarkWood) }
        put(.60f, .78f, .098f, null)
    }
}
