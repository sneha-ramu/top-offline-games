package com.topgames.ui.games

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Train
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.games.TrainSet
import com.topgames.core.games.TrainState
import com.topgames.ui.*
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

// Train Builder, ages 2 to 8: draw track with a finger from station to station. Straight pieces and curves lay
// themselves; over water they become bridges and through hills they become tunnels. When one track joins every
// station, the toy train toots and sets off, and the animals waiting at the stations hop on. Tap the train any time
// to take it for a ride. Each level is a new route; endless is free building with four stations.

// ==================== LAYOUT ====================

private class TtLay(val size: Size, val wide: Boolean, val cols: Int, val rows: Int) {
    val w = size.width; val h = size.height
    val tile = min(w * .94f / cols, h * .9f / rows)
    val grid = Rect(w / 2 - tile * cols / 2, h * .52f - tile * rows / 2, w / 2 + tile * cols / 2, h * .52f + tile * rows / 2)
    fun centre(i: Int) = Offset(grid.left + (i % cols + .5f) * tile, grid.top + (i / cols + .5f) * tile)
    fun tileAt(p: Offset): Int { val x = ((p.x - grid.left) / tile).toInt(); val y = ((p.y - grid.top) / tile).toInt(); return if (p.x >= grid.left && p.y >= grid.top && x in 0 until cols && y in 0 until rows) y * cols + x else -1 }
}

private fun ttVec(d: Int) = when (d) { TrainSet.N -> Offset(0f, -1f); TrainSet.E -> Offset(1f, 0f); TrainSet.S -> Offset(0f, 1f); TrainSet.W -> Offset(-1f, 0f); else -> Offset.Zero }

/** A point [u] (0..1) of the way across one step of the route, and how long that step is in tiles. */
private fun ttPoint(l: TtLay, step: Triple<Int, Int, Int>, u: Float): Offset {
    val (i, a, b) = step; val c = l.centre(i); val half = l.tile / 2
    return when {
        a == 0 && b == 0 -> c
        a == 0 -> c + ttVec(b) * (half * u)
        b == 0 -> c + ttVec(a) * (half * (1f - u))
        a == TrainSet.opposite(b) -> c + ttVec(a) * (half * (1f - 2f * u))
        else -> { val corner = c + (ttVec(a) + ttVec(b)) * half; val p0 = c + ttVec(a) * half - corner; val p1 = c + ttVec(b) * half - corner
            val a0 = atan2(p0.y, p0.x); var a1 = atan2(p1.y, p1.x); var d = a1 - a0; if (d > PI) d -= (2 * PI).toFloat(); if (d < -PI) d += (2 * PI).toFloat(); a1 = a0 + d
            val ang = a0 + d * u; corner + Offset(cos(ang), sin(ang)) * half }
    }
}
private fun ttLength(step: Triple<Int, Int, Int>): Float { val (_, a, b) = step; return when { a == 0 && b == 0 -> .01f; a == 0 || b == 0 -> .5f; a == TrainSet.opposite(b) -> 1f; else -> (PI / 4).toFloat() } }

/** Where along a route (in tiles from the start) is a place and a heading. */
private fun ttAlong(l: TtLay, route: List<Triple<Int, Int, Int>>, dist: Float): Pair<Offset, Float> {
    var left = dist.coerceAtLeast(0f)
    for ((k, st) in route.withIndex()) { val len = ttLength(st)
        if (left <= len || k == route.size - 1) { val u = (left / len).coerceIn(0f, 1f); val p = ttPoint(l, st, u); val q = ttPoint(l, st, (u + .02f).coerceAtMost(1f)); val p2 = if (q == p) ttPoint(l, st, (u - .02f).coerceAtLeast(0f)) else p
            val dir = if (q != p) q - p else p - p2; return p to (atan2(dir.y, dir.x) * 180f / PI.toFloat()) }
        left -= len }
    return l.centre(route.firstOrNull()?.first ?: 0) to 0f
}

private class TtView {
    var t by mutableFloatStateOf(0f)
    var running by mutableStateOf(false); var route: List<Triple<Int, Int, Int>> = emptyList(); var dist = 0f; var startAt = 0f; var lastChuff = 0f
    /** After a ride the train rests where it stopped; [parked] is that tile, and the next ride sets off from there. */
    var resting = false; var parked = -1
    /** Stations whose animal is on board, in the order they got on. */
    val aboard = ArrayList<Int>()
    var rubber by mutableStateOf(false)
    var hintOn by mutableStateOf(false)
    val laidAt = HashMap<Int, Float>()
    var tootAt = -9f
}

private const val TtSpeed = 1.7f

/** The tile the train stands on when it is not moving. */
private fun ttTrainTile(s: TrainState, v: TtView): Int = if (v.resting && v.route.isNotEmpty()) v.route.last().first else TrainSet.route(s, v.parked).first().first

// ==================== THE GAME ====================

@Composable
internal fun TrainTrackGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { TrainTrackBoard(game, state, store, endless) }
}

@Composable
private fun TrainTrackBoard(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<TrainState>(store, game.id, session) { it.isUsable && it.endless == endless && (endless || it.level == level && !TrainSet.won(it)) }
    var now by remember(session) { mutableStateOf(saved ?: TrainSet.new(level, endless, Random.nextInt(1, 1_000_000))) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }
    val sprites = remember(session) { MatchSprites() }; val view = remember(session) { TtView() }
    val rng = remember(session) { Random(calmNanos().toInt()) }
    var hint by remember(session) { mutableStateOf<String?>(null) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var grown by remember(session) { mutableStateOf(false) }; var lay by remember { mutableStateOf<TtLay?>(null) }
    fun shout(s: String) { scope.launch { cheer = s; totFrameDelay(1400); if (cheer == s) cheer = null } }

    /** The train sets off along the track as it is now. */
    fun ride() {
        if (view.running) return
        val r = TrainSet.route(now, view.parked); if (r.size < 2) { view.tootAt = view.t; store.playClip("train_whistle.wav", 2, .45f); return }
        view.route = r; view.dist = 0f; view.running = true; view.resting = false; view.startAt = view.t; view.aboard.clear(); view.hintOn = false; hint = null
        store.playClip("train_whistle.wav", 0, .6f); view.tootAt = view.t; haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    LaunchedEffect(session) {
        store.playClip("train_chuff.wav", 0, .5f)
        var last = 0L
        while (true) withFrameNanos { n -> val dt = if (last == 0L) 0f else ((n - last) / 1e9f).coerceAtMost(.05f); last = n; view.t += dt
            if (view.running) {
                val l = lay; val total = view.route.sumOf { ttLength(it).toDouble() }.toFloat()
                view.dist += dt * TtSpeed
                if (view.t - view.lastChuff > .3f) { view.lastChuff = view.t; store.playClip("train_chuff.wav", 0, .35f) }
                // Animals hop on as the engine passes their station.
                var d = 0f
                for (st in view.route) { val mid = d + ttLength(st) / 2; if (mid <= view.dist) { val k = now.stations.indexOf(st.first); if (k > 0 && k !in view.aboard) { view.aboard += k; store.playClip(totAnimalVoice(now.riders[k]), 0, .6f); store.playClip("tot_yay.wav", 3, .35f); l?.let { sparks.totConfetti(it.centre(st.first), it.tile * .14f, 1) } } }; d += ttLength(st) }
                if (view.dist >= total) {
                    view.running = false; view.resting = true; view.dist = total; view.parked = view.route.last().first
                    val s = now
                    if (TrainSet.joined(s)) {
                        val next = TrainSet.arrive(s, Random.nextInt(1, 1_000_000))
                        store.playClip("train_whistle.wav", 3, .55f); l?.let { sparks.totConfetti(it.grid.center, it.tile * .3f, 4) }
                        shout(listOf("All aboard!", "Toot toot!", "Everyone's here!")[rng.nextInt(3)])
                        if (TrainSet.won(next)) { now = next; finished = true; scope.launch { totFrameDelay(900); store.playClip("tot_tada.wav", 0, .7f); totFrameDelay(500); store.recordVaultWin(game, 50 + 10 * s.stations.size, "All aboard!", TrainSet.stars(next)) } }
                        else { now = next; store.updateVaultBestScore(game, next.trips); scope.launch { totFrameDelay(1200); view.aboard.clear() } }
                    } else scope.launch { totFrameDelay(600); view.aboard.clear(); store.playClip("tot_boing.wav", 0, .4f) }
                }
            }
        }
    }
    LaunchedEffect(hint) { if (hint != null) { totFrameDelay(9000); hint = null; view.hintOn = false } }

    fun laid(a: Int, b: Int) {
        val s = now; val joinedBefore = TrainSet.joined(s)
        val next = TrainSet.lay(s, a, b); if (next === s) return
        now = next; view.laidAt[a] = view.t; view.laidAt[b] = view.t; if (!view.running) { view.resting = false; view.aboard.clear() }
        store.playClip("train_click.wav", rng.nextInt(-2, 3), .55f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        val l = lay; if (l != null) { val land = next.land[b]; if (land == 1) store.playClip("bubble_pop_soft.wav", 0, .35f); sparks.burst(l.centre(b), Color(0xFFFFF2C0), l.tile * .2f, 3, .5f) }
        if (!joinedBefore && TrainSet.joined(next)) scope.launch { hint = null; view.hintOn = false; totFrameDelay(450); shout("Joined!"); store.playClip("tot_yay.wav", 0, .5f); totFrameDelay(500); ride() }
    }
    fun lifted(i: Int) { val s = now; val next = TrainSet.lift(s, i); if (next === s) return; now = next; if (!view.running) { view.resting = false; view.aboard.clear() }; store.playClip("tot_pat.wav", rng.nextInt(-1, 2), .5f); lay?.let { sparks.burst(it.centre(i), Color(0xFFC8A070), it.tile * .25f, 5, .6f) } }

    GameTable(
        ratio = { wide -> if (wide) 1.62f else .8f },
        top = { m, _ ->
            val s = now; val got = TrainSet.reached(s).size
            if (endless) GoalCard(m, "Free building  ·  ${s.trips} trips", "Build any track you like", null, "${TrainSet.pieces(s)}", "pieces")
            else GoalCard(m, "Level $level  ·  Join the stations", if (got >= s.stations.size) "All joined!" else "${got} of ${s.stations.size} stations joined", TrainSet.progress(s), "${TrainSet.pieces(s)}", "pieces")
        },
        tools = { m, wide ->
            ToolGrid(m, wide,
                { ToolTile(it, Icons.Rounded.Timeline, "Track", active = !view.rubber) { store.playTap(); view.rubber = false } },
                { ToolTile(it, Icons.Rounded.CleaningServices, "Rubber", active = view.rubber) { store.playTap(); view.rubber = true } },
                { ToolTile(it, Icons.Rounded.Lightbulb, "Hint", ready = !finished) { store.playTap(); view.rubber = false; view.hintOn = true
                    hint = if (TrainSet.joined(now)) "All joined! Tap the train for a ride." else "Draw track with your finger from the train to the next station."; if (!endless) now = now.copy(hints = now.hints + 1) } },
                { TotLockTile(it) { grown = true } })
        }
    ) { wide ->
        Box(Modifier.fillMaxSize().calmBoard(28.dp)) {
            val dark = Look.dark
            Canvas(Modifier.fillMaxSize()) { val s = now; val img = sprites.get("ttland$dark$wide/${s.seed}/${s.cols}x${s.rows}/${s.land.hashCode()}", size.width.toInt(), size.height.toInt()) { drawTtLand(TtLay(size, wide, s.cols, s.rows), s, dark) }; putSprite(img, center, size.width, size.height) }
            Canvas(
                Modifier.fillMaxSize().semantics { val s = now; contentDescription = "A toy train set with ${s.stations.size} stations, ${TrainSet.reached(s).size} joined by track. Draw track with your finger between the stations; tap the train to ride." }
                    .pointerInput(session, wide) {
                        awaitEachGesture {
                            val down = awaitFirstDown(); val l = lay ?: return@awaitEachGesture; val p0 = down.position
                            if (finished) return@awaitEachGesture
                            val s0 = now; val trainTile = if (view.running) -1 else ttTrainTile(s0, view)
                            val start = l.tileAt(p0); down.consume()
                            var prev = start; var moved = false
                            if (view.rubber && start >= 0 && !view.running) lifted(start)
                            while (true) {
                                val e = awaitPointerEvent(); val ch = e.changes.firstOrNull { it.id == down.id } ?: break
                                if (!ch.pressed) break
                                ch.consume(); if (view.running) continue
                                val cur = l.tileAt(ch.position)
                                if (cur >= 0 && cur != prev && prev >= 0) {
                                    moved = true
                                    // A quick finger can skip tiles: walk there one tile at a time.
                                    var a = prev; var guard = 0
                                    while (a != cur && guard++ < 20) { val dx = cur % s0.cols - a % s0.cols; val dy = cur / s0.cols - a / s0.cols
                                        val b = if (abs(dx) >= abs(dy)) a + (if (dx > 0) 1 else -1) else a + (if (dy > 0) s0.cols else -s0.cols)
                                        if (view.rubber) lifted(b) else laid(a, b); a = b }
                                    prev = cur
                                } else if (cur >= 0 && prev < 0) prev = cur
                            }
                            if (!moved && !view.rubber && start >= 0) {
                                if (start == trainTile || start == s0.stations[0]) ride()
                                else { val k = s0.stations.indexOf(start); if (k > 0) { store.playClip(totAnimalVoice(s0.riders[k]), rng.nextInt(-1, 2), .55f); sparks.burst(l.centre(start), Color(0xFFFF7A9A), l.tile * .2f, 4, .5f) } else store.playClip("tot_pat.wav", 2, .35f) }
                            }
                        }
                    }
            ) {
                val s = now; val l = TtLay(size, wide, s.cols, s.rows).also { if (lay?.size != it.size || lay?.wide != it.wide || lay?.cols != it.cols) lay = it }
                val t = view.t
                if (view.hintOn && !TrainSet.joined(s)) { val path = TrainSet.hintPath(s)
                    for (k in 0 until path.size - 1) drawLine(Color.White.copy(alpha = .5f + .3f * sin(t * 4f)), l.centre(path[k]), l.centre(path[k + 1]), l.tile * .12f, StrokeCap.Round, PathEffect.dashPathEffect(floatArrayOf(l.tile * .15f, l.tile * .15f), -t * l.tile))
                    val e = (t % 2.4f) / 2.4f; val n = path.size - 1; if (n > 0) { val f = e * n; val k = f.toInt().coerceAtMost(n - 1); val p = l.centre(path[k]) + (l.centre(path[k + 1]) - l.centre(path[k])) * (f - k); drawFinger(p, l.tile * .55f, 1f, true) } }
                for ((k, st) in s.stations.withIndex()) drawTtPlatform(l, st, k)
                for (i in 0 until s.cols * s.rows) if (s.track[i] != 0) drawTtTrack(l, i, s.track[i], s.land[i], t - (view.laidAt[i] ?: -9f))
                for ((k, st) in s.stations.withIndex()) drawTtStation(l, st, k, if (k > 0 && k !in view.aboard) s.riders[k] else -1, sprites, t, s.track[st] != 0)
                drawTtTrain(l, s, view, sprites)
                for (i in 0 until s.cols * s.rows) if (s.land[i] == 2) drawTtHill(l, i, s.track[i], dark)
                if (!view.running && !finished) { val c = l.centre(ttTrainTile(s, view)); val k = (t % 2.6f); if (k < .5f && TrainSet.joined(s)) drawCircle(Color.White.copy(alpha = .5f * (1f - k / .5f)), l.tile * (.5f + k), c, style = Stroke(l.tile * .05f)) }
            }
            SparkLayer(sparks, Modifier.fillMaxSize())
            Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
            Calm3Banner(session, if (endless) "Free building  ·  Toot toot!" else "Level $level  ·  Join ${now.stations.size} stations", "Draw track from the train to each station", Icons.Rounded.Train, below = true)
            CalmHintCard(hint, true) { hint = null; view.hintOn = false }
        }
    }
    TtGrownUps(grown, store, game, endless, state.dailyModeActive, onClose = { grown = false }, onClear = { grown = false; view.running = false; now = TrainSet.clear(now); store.playClip("tot_page.wav", 0, .6f) })
}

// ==================== THE LAND ====================

private fun DrawScope.drawTtLand(l: TtLay, s: TrainState, dark: Boolean) {
    val w = size.width; val h = size.height; val g = l.grid; val tl = l.tile
    drawRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF2E5A3E), Color(0xFF244A32)) else listOf(Color(0xFF9ED67A), Color(0xFF7CC45A)), 0f, h), Offset.Zero, size)
    // Little fields, bushes and flowers round the edge.
    for (k in 0 until 40) { val p = Offset(w * scatter(k, 3), h * scatter(k, 5)); if (Rect(g.left - tl * .3f, g.top - tl * .3f, g.right + tl * .3f, g.bottom + tl * .3f).contains(p)) continue
        if (k % 3 == 0) drawCircle((if (dark) Color(0xFF3A7A4A) else Color(0xFF4FAE4A)), tl * (.18f + .1f * scatter(k, 7)), p) else drawCircle(listOf(Color(0xFFFF8FB0), Color.White, Color(0xFFFFE27A))[k % 3].copy(alpha = .9f), tl * .04f, p) }
    // The play mat: a soft board with a tile pattern.
    drawRoundRect(Color.Black.copy(alpha = .12f), g.topLeft + Offset(0f, tl * .08f), g.size, CornerRadius(tl * .25f))
    drawRoundRect(if (dark) Color(0xFF3E7A50) else Color(0xFFB8E68E), g.topLeft, g.size, CornerRadius(tl * .25f))
    for (i in 0 until s.cols * s.rows) { val c = l.centre(i); val tlft = c - Offset(tl / 2, tl / 2)
        if ((i % s.cols + i / s.cols) % 2 == 0) drawRect(Color.White.copy(alpha = if (dark) .04f else .12f), tlft, Size(tl, tl))
        if (s.land[i] != 1) for (k in 0 until 3) { val p = c + Offset((scatter(i * 5 + k, 41) - .5f) * tl * .8f, (scatter(i * 5 + k, 43) - .5f) * tl * .8f); val g = if (dark) Color(0xFF5A9A6A) else Color(0xFF8CC86A)
            for (bl in -1..1) drawLine(g, p, p + Offset(bl * tl * .035f, -tl * (.07f + .025f * (bl + 1))), tl * .018f, StrokeCap.Round) }
        when (s.land[i]) {
            1 -> { drawRect(Brush.verticalGradient(listOf(Color(0xFF6FC8F5), Color(0xFF3FA0E0)), tlft.y, tlft.y + tl), tlft, Size(tl, tl))
                for (k in 0 until 3) drawArc(Color.White.copy(alpha = .5f), 200f, 140f, false, c + Offset((k - 1) * tl * .28f - tl * .1f, (k % 2) * tl * .2f - tl * .15f), Size(tl * .22f, tl * .1f), style = Stroke(tl * .025f)) }
            3 -> for (k in 0 until 3) { val p = c + Offset((scatter(i * 3 + k, 11) - .5f) * tl * .7f, (scatter(i * 3 + k, 13) - .5f) * tl * .7f)
                for (pp in 0 until 5) { val a = pp * 1.2566f; drawCircle(listOf(Color(0xFFFF8FB0), Color.White, Color(0xFFFFE27A))[k % 3], tl * .035f, p + Offset(cos(a), sin(a)) * (tl * .035f)) }
                drawCircle(Color(0xFFFFB13B), tl * .025f, p) }
            else -> {}
        }
    }
    // River banks.
    for (i in 0 until s.cols * s.rows) if (s.land[i] == 1) for (d in TrainSet.Dirs) { val j = TrainSet.step(s, i, d); if (j >= 0 && s.land[j] != 1) { val c = l.centre(i); val e = c + ttVec(d) * (tl / 2)
        val along = Offset(ttVec(d).y, ttVec(d).x) * (tl / 2); drawLine(Color(0xFFE8D29A), e - along, e + along, tl * .06f) } }
    drawRoundRect(if (dark) Color(0xFF6A5A3A) else Color(0xFFC8A070), g.topLeft, g.size, CornerRadius(tl * .25f), style = Stroke(tl * .08f))
}

/** One tile of track: sleepers and two rails, a bridge deck over water, a buffer at an end. */
private fun DrawScope.drawTtTrack(l: TtLay, i: Int, mask: Int, land: Int, age: Float) {
    val c = l.centre(i); val tl = l.tile; val half = tl / 2
    val pop = if (age in 0f..0.3f) 1f + .15f * sin(age / .3f * PI.toFloat()) else 1f
    val dirs = TrainSet.Dirs.filter { mask and it != 0 }
    val gauge = tl * .17f; val wood = Color(0xFFA8703F); val woodDark = Color(0xFF7A4A28)
    val bridge = land == 1
    // The bed under the track: grey gravel on land, a plank deck with rails along its sides over water.
    val bed = if (bridge) Color(0xFFB8844F) else Color(0xFFD9CBB4); val bedW = if (bridge) gauge * 4.4f else gauge * 3.2f
    val curve = dirs.size == 2 && dirs[0] != TrainSet.opposite(dirs[1])
    val corner = if (curve) c + (ttVec(dirs[0]) + ttVec(dirs[1])) * half else c
    val startAng = if (!curve) 0f else when (dirs[0] or dirs[1]) { TrainSet.N or TrainSet.E -> 90f; TrainSet.E or TrainSet.S -> 180f; TrainSet.S or TrainSet.W -> 270f; else -> 0f }
    fun band(col: Color, width: Float, cap: StrokeCap = StrokeCap.Butt) {
        if (curve) drawArc(col, startAng, 90f, false, corner - Offset(half, half), Size(tl, tl), style = Stroke(width, cap = cap))
        else for (d in dirs) { val v = ttVec(d); drawLine(col, (if (dirs.size == 1) c - v * (tl * .12f) else c - v * (width * .0f)), c + v * half, width, cap) }
    }
    scale(pop, pop, c) {
        if (bridge) { band(Color.Black.copy(alpha = .18f), bedW * 1.08f); band(bed, bedW); band(Color(0xFF8A5A30), bedW, StrokeCap.Butt)
            band(bed, bedW * .86f) }
        else band(bed, bedW, StrokeCap.Round)
        // Sleepers.
        if (curve) for (k in 0 until 4) { val ang = (startAng + 11.25f + k * 22.5f) * PI.toFloat() / 180f; val dir = Offset(cos(ang), sin(ang)); drawLine(wood, corner + dir * (half - gauge * 1.55f), corner + dir * (half + gauge * 1.55f), tl * .085f, StrokeCap.Round) }
        else for (d in dirs) { val v = ttVec(d); val across = Offset(v.y, v.x); for (k in 0 until 2) { val p = c + v * (half * (.25f + .5f * k)); drawLine(wood, p - across * (gauge * 1.55f), p + across * (gauge * 1.55f), tl * .085f, StrokeCap.Round); drawLine(woodDark.copy(alpha = .4f), p - across * (gauge * 1.5f) + v * (tl * .025f), p + across * (gauge * 1.5f) + v * (tl * .025f), tl * .02f) } }
        // Rails: a dark rail with a bright top.
        for ((col, w) in listOf(Color(0xFF5A6070) to tl * .05f, Color(0xFFC8D0DC) to tl * .018f)) {
            if (curve) for (r in listOf(half - gauge, half + gauge)) drawArc(col, startAng, 90f, false, corner - Offset(r, r), Size(r * 2, r * 2), style = Stroke(w))
            else for (d in dirs) { val v = ttVec(d); val across = Offset(v.y, v.x); val from = if (dirs.size == 1) c - v * (tl * .1f) else c
                for (sd in listOf(-1f, 1f)) drawLine(col, from + across * (gauge * sd), c + v * half + across * (gauge * sd), w) }
        }
        if (dirs.size == 1) { val v = ttVec(dirs[0]); val across = Offset(v.y, v.x); val bp = c - v * (tl * .12f)
            drawLine(Color(0xFFE8434F), bp - across * (gauge * 1.9f), bp + across * (gauge * 1.9f), tl * .1f, StrokeCap.Round); drawCircle(Color(0xFFFFE27A), tl * .04f, bp - across * (gauge * 1.2f)); drawCircle(Color(0xFFFFE27A), tl * .04f, bp + across * (gauge * 1.2f)) }
        // Bridge posts along the deck edges.
        if (bridge && !curve) for (d in dirs) { val v = ttVec(d); val across = Offset(v.y, v.x); for (k in 0 until 2) for (sd in listOf(-1f, 1f)) drawCircle(Color(0xFF6A4020), tl * .035f, c + v * (half * (.3f + .6f * k)) + across * (bedW * .46f * sd)) }
    }
}

/** A hill: a grassy mound, with tunnel mouths where the track goes in. Drawn over the train, so it goes through. */
private fun DrawScope.drawTtHill(l: TtLay, i: Int, mask: Int, dark: Boolean) {
    val c = l.centre(i); val tl = l.tile
    val hill = Path().apply { moveTo(c.x - tl * .5f, c.y + tl * .32f); cubicTo(c.x - tl * .45f, c.y - tl * .2f, c.x - tl * .25f, c.y - tl * .5f, c.x - tl * .02f, c.y - tl * .46f)
        cubicTo(c.x + tl * .2f, c.y - tl * .44f, c.x + tl * .42f, c.y - tl * .2f, c.x + tl * .5f, c.y + tl * .32f); close() }
    drawPath(hill, Color.Black.copy(alpha = .15f), style = Stroke(tl * .08f))
    drawPath(hill, Brush.verticalGradient(if (dark) listOf(Color(0xFF5AA048), Color(0xFF2E6A2E)) else listOf(Color(0xFF9EE07A), Color(0xFF4F9A3A)), c.y - tl * .5f, c.y + tl * .32f))
    drawOval(Color.White.copy(alpha = .3f), Offset(c.x - tl * .3f, c.y - tl * .38f), Size(tl * .3f, tl * .14f))
    for (k in 0 until 3) { val p = c + Offset((k - 1) * tl * .22f, -tl * (.05f + .08f * (k % 2))); drawCircle(Color(0xFF3F8A3A), tl * .07f, p); drawCircle(Color(0xFF5AAE4A), tl * .05f, p - Offset(tl * .015f, tl * .015f)) }
    drawCircle(Color(0xFFFF8FB0), tl * .03f, c + Offset(tl * .25f, tl * .15f)); drawCircle(Color.White, tl * .03f, c + Offset(-tl * .3f, tl * .18f))
    // Tunnel mouths: a stone arch where the track goes in.
    for (d in TrainSet.Dirs) if (mask and d != 0) { val v = ttVec(d); val m = c + v * (tl * .4f) + Offset(0f, if (d == TrainSet.N) tl * .05f else 0f)
        drawCircle(Color(0xFFB8B0A8), tl * .2f, m); for (k in 0 until 6) { val a = k * PI.toFloat() / 3; drawCircle(Color(0xFF9A928A), tl * .045f, m + Offset(cos(a), sin(a)) * (tl * .165f)) }
        drawCircle(Color(0xFF2A2030), tl * .14f, m) }
}

private val TtStationColours = listOf(Color(0xFFE8434F), Color(0xFF3FA7E0), Color(0xFFFFB13B), Color(0xFF9B6CF0), Color(0xFF4CB04A))

/** The platform, drawn under the track: a paved square edged in the station's colour. */
private fun DrawScope.drawTtPlatform(l: TtLay, i: Int, k: Int) {
    val c = l.centre(i); val tl = l.tile; val col = TtStationColours[k % TtStationColours.size]
    drawRoundRect(Color(0xFFEDE2CE), c - Offset(tl * .46f, tl * .46f), Size(tl * .92f, tl * .92f), CornerRadius(tl * .14f))
    for (x in 0 until 3) for (y in 0 until 3) if ((x + y) % 2 == 0) drawRect(Color(0xFFDCCDB4), c - Offset(tl * .42f, tl * .42f) + Offset(x * tl * .28f, y * tl * .28f), Size(tl * .28f, tl * .28f))
    drawRoundRect(col, c - Offset(tl * .46f, tl * .46f), Size(tl * .92f, tl * .92f), CornerRadius(tl * .14f), style = Stroke(tl * .05f))
}

/** The station house, its flag and the animal waiting, drawn over the track. */
private fun DrawScope.drawTtStation(l: TtLay, i: Int, k: Int, rider: Int, sprites: MatchSprites, t: Float, hasTrack: Boolean) {
    val c = l.centre(i); val tl = l.tile; val col = TtStationColours[k % TtStationColours.size]
    val house = c + Offset(-tl * .27f, -tl * .26f)
    drawRoundRect(Color.Black.copy(alpha = .15f), house - Offset(tl * .17f, tl * .06f) + Offset(tl * .02f, tl * .03f), Size(tl * .34f, tl * .27f), CornerRadius(tl * .03f))
    drawRoundRect(Color(0xFFFFF4E0), house - Offset(tl * .17f, tl * .06f), Size(tl * .34f, tl * .27f), CornerRadius(tl * .03f))
    drawPath(Path().apply { moveTo(house.x - tl * .23f, house.y - tl * .04f); lineTo(house.x, house.y - tl * .25f); lineTo(house.x + tl * .23f, house.y - tl * .04f); close() }, col)
    drawRoundRect(Color(0xFF8A5A3A), house + Offset(-tl * .05f, tl * .06f), Size(tl * .1f, tl * .15f), CornerRadius(tl * .04f))
    drawRect(Color(0xFFBFE6FF), house + Offset(tl * .07f, tl * .02f), Size(tl * .07f, tl * .07f))
    if (k == 0) { val ck = house - Offset(0f, tl * .12f); drawCircle(Color.White, tl * .055f, ck); drawCircle(Color(0xFF2A1830), tl * .055f, ck, style = Stroke(tl * .01f)); drawLine(Color(0xFF2A1830), ck, ck - Offset(0f, tl * .035f), tl * .012f); drawLine(Color(0xFF2A1830), ck, ck + Offset(tl * .025f, 0f), tl * .012f) }
    // A flag that flutters.
    val pole = c + Offset(tl * .36f, -tl * .4f); drawLine(Color(0xFF6A5A70), pole, pole + Offset(0f, tl * .36f), tl * .025f)
    drawPath(Path().apply { moveTo(pole.x, pole.y); quadraticTo(pole.x - tl * .1f, pole.y + tl * .04f + sin(t * 6f + k) * tl * .025f, pole.x - tl * .2f, pole.y + tl * .02f); lineTo(pole.x - tl * .2f, pole.y + tl * .12f); lineTo(pole.x, pole.y + tl * .12f); close() }, col)
    if (rider >= 0) { val hop = abs(sin(t * 2.2f + k)) * tl * .05f; putTotAnimal(sprites, rider, c + Offset(tl * .2f, tl * .14f - hop), tl * .6f, if ((t + k) % 3f < .2f) 2 else 0) }
}

private val TtCarColours = listOf(Color(0xFF3FA7E0), Color(0xFFFFB13B), Color(0xFF4CB04A), Color(0xFF9B6CF0), Color(0xFFFF6FB0))

private fun DrawScope.drawTtTrain(l: TtLay, s: TrainState, v: TtView, sprites: MatchSprites) {
    val tl = l.tile; val t = v.t
    val moving = v.running || v.resting
    val route = if (moving) v.route else TrainSet.route(s, v.parked).let { r -> if (r.size == 1) listOf(Triple(r[0].first, 0, TrainSet.E)) else r }
    val dist = if (moving) v.dist else .01f
    // Carriages first, each a little way behind the one in front.
    for ((n, st) in v.aboard.withIndex().reversed()) {
        val (p, ang) = ttAlong(l, route, (dist - .78f * (n + 1)).coerceAtLeast(0f))
        rotate(ang, p) { scale(1.3f, 1.3f, p) {
            for (wx in listOf(-.16f, .16f)) for (wy in listOf(-.19f, .19f)) drawRoundRect(Color(0xFF2A2440), p + Offset(tl * wx - tl * .06f, tl * wy - tl * .035f), Size(tl * .12f, tl * .07f), CornerRadius(tl * .03f))
            drawRoundRect(Color.Black.copy(alpha = .18f), p - Offset(tl * .26f, tl * .17f) + Offset(0f, tl * .04f), Size(tl * .52f, tl * .34f), CornerRadius(tl * .08f))
            drawRoundRect(TtCarColours[n % TtCarColours.size], p - Offset(tl * .26f, tl * .17f), Size(tl * .52f, tl * .34f), CornerRadius(tl * .08f))
            drawRoundRect(Color.White.copy(alpha = .35f), p - Offset(tl * .22f, tl * .14f), Size(tl * .44f, tl * .06f), CornerRadius(tl * .03f))
        } }
        putTotAnimal(sprites, s.riders[st], p - Offset(0f, tl * .16f), tl * .52f, if (v.running) 1 else 0)
    }
    val (p, ang) = ttAlong(l, route, dist)
    val bump = if (v.running) sin(t * 18f) * tl * .008f else 0f
    rotate(ang, p) { scale(1.3f, 1.3f, p) {
        val q = p + Offset(0f, bump)
        for (wx in listOf(-.2f, .02f, .2f)) for (wy in listOf(-.2f, .2f)) drawRoundRect(Color(0xFF2A2440), q + Offset(tl * wx - tl * .06f, tl * wy - tl * .035f), Size(tl * .12f, tl * .07f), CornerRadius(tl * .03f))
        drawRoundRect(Color.Black.copy(alpha = .2f), q - Offset(tl * .3f, tl * .18f) + Offset(0f, tl * .05f), Size(tl * .62f, tl * .36f), CornerRadius(tl * .1f))
        drawRoundRect(Color(0xFFE8434F), q - Offset(tl * .32f, tl * .18f), Size(tl * .36f, tl * .36f), CornerRadius(tl * .08f))                 // the cab
        drawRoundRect(Color(0xFF2A2440), q - Offset(tl * .3f, tl * .16f), Size(tl * .14f, tl * .32f), CornerRadius(tl * .05f))
        drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF5A9AE8), Color(0xFF2E6AC0)), q.y - tl * .14f, q.y + tl * .14f), q - Offset(tl * .02f, tl * .14f), Size(tl * .32f, tl * .28f), CornerRadius(tl * .14f)) // the boiler
        drawCircle(Color(0xFFFFC93C), tl * .05f, q + Offset(tl * .29f, 0f))
        drawCircle(Color(0xFF2A2440), tl * .065f, q + Offset(tl * .17f, 0f)); drawCircle(Color(0xFF5A5470), tl * .04f, q + Offset(tl * .17f, 0f))
        drawRoundRect(Color(0xFFFFC93C), q - Offset(tl * .33f, tl * .19f), Size(tl * .1f, tl * .38f), CornerRadius(tl * .04f)) // the cab roof edge
    } }
    // Steam puffs rise from the chimney while it runs, and a big one when it toots.
    val chimney = p + Offset(cos(ang * PI.toFloat() / 180f), sin(ang * PI.toFloat() / 180f)) * (tl * .22f)
    val puffs = if (v.running) 4 else if (t - v.tootAt < 1f) 2 else 0
    for (k in 0 until puffs) { val a = ((t * 1.6f + k / 4f) % 1f); drawCircle(Color.White.copy(alpha = .75f * (1f - a)), tl * (.06f + .12f * a), chimney - Offset(-a * tl * .1f, a * tl * .5f)) }
}

// ==================== GROWN-UPS ====================

@Composable
private fun TtGrownUps(open: Boolean, store: TopGamesStore, game: VaultGame, endless: Boolean, daily: Boolean, onClose: () -> Unit, onClear: () -> Unit) {
    if (!open) return
    Box(Modifier.fillMaxSize().background(Color(0xFF140A1E).copy(alpha = .55f)).pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } }, contentAlignment = Alignment.Center) {
        Surface(Modifier.safeDrawingPadding().padding(18.dp).widthIn(max = 460.dp).fillMaxWidth(), shape = RoundedCornerShape(30.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 12.dp, border = BorderStroke(1.dp, Look.Edge)) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("For grown-ups", fontSize = 22.sp, lineHeight = 26.sp, fontWeight = FontWeight.Black)
                        Text("Each level is a new route to join. Endless is free building with four stations.", color = Look.InkSoft, fontSize = 14.sp, lineHeight = 18.sp)
                    }
                    Surface(onClick = onClose, modifier = Modifier.size(44.dp).semantics { contentDescription = "Close" }, shape = CircleShape, color = Look.CreamDeep) { Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Close, null, Modifier.size(22.dp), tint = Look.Accent) } }
                }
                if (!daily) {
                    Text("Play", color = Look.InkSoft, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    B5ModePills(listOf("Routes", "Free building"), if (endless) 1 else 0) { i -> if ((i == 1) != endless) { store.playTap(); store.setEndless(game.id, i == 1); onClose() } }
                }
                LookButton("Lift all the track", Modifier.fillMaxWidth(), quiet = true) { onClear() }
            }
        }
    }
}

// ==================== GUIDE AND COVER ====================

private fun ttBuilt(level: Int, seed: Int, steps: Int): TrainState {
    var s = TrainSet.new(level, false, seed); var guard = 0
    while (!TrainSet.joined(s) && guard++ < steps) { val p = TrainSet.hintPath(s); if (p.size < 2) break; for (k in 0 until p.size - 1) s = TrainSet.lay(s, p[k], p[k + 1]) }
    return s
}

private fun DrawScope.ttDemo(s: TrainState, t: Float, v: TtView = TtView()) {
    val l = TtLay(size, false, s.cols, s.rows); v.t = t; val sprites = MatchSprites()
    drawTtLand(l, s, false)
    for ((k, st) in s.stations.withIndex()) drawTtPlatform(l, st, k)
    for (i in 0 until s.cols * s.rows) if (s.track[i] != 0) drawTtTrack(l, i, s.track[i], s.land[i], 9f)
    for ((k, st) in s.stations.withIndex()) drawTtStation(l, st, k, if (k > 0 && k !in v.aboard) s.riders[k] else -1, sprites, t, s.track[st] != 0)
    drawTtTrain(l, s, v, sprites)
    for (i in 0 until s.cols * s.rows) if (s.land[i] == 2) drawTtHill(l, i, s.track[i], false)
}

internal val TrainTrackGuide = arcadeGuide(
    GuidePage("Draw the track", "Draw with your finger from the train to the station. The track lays itself.", 3.4f) { t, _ ->
        val s0 = TrainSet.new(1, false, 1); val path = (0 until s0.cols).map { 2 * s0.cols + it }
        val n = ((t - .3f) / .45f).toInt().coerceIn(0, path.size - 1); var s = s0; for (k in 0 until n) s = TrainSet.lay(s, path[k], path[k + 1])
        ttDemo(s, t); val l = TtLay(size, false, s.cols, s.rows); drawFinger(l.centre(path[n]), l.tile * .6f, 1f - soft(t, 3f, 3.3f), true)
    },
    GuidePage("All aboard!", "When the stations are joined, the train sets off and the animals hop on.", 3.4f) { t, _ ->
        val s = ttBuilt(2, 2, 3); val v = TtView(); val r = TrainSet.route(s); v.route = r; v.running = true; v.dist = (t * TtSpeed).coerceAtMost(r.sumOf { ttLength(it).toDouble() }.toFloat())
        var d = 0f; for (st in r) { if (d + ttLength(st) / 2 <= v.dist) { val k = s.stations.indexOf(st.first); if (k > 0 && k !in v.aboard) v.aboard += k }; d += ttLength(st) }
        ttDemo(s, t, v)
    },
    GuidePage("Bridges and tunnels", "Track over water becomes a bridge. Track into a hill goes through a tunnel.", 3f) { t, _ ->
        ttDemo(ttBuilt(5, 7, 4), t)
    },
    GuidePage("Rubber", "Pick the rubber to lift track you do not want. Tap the train for a ride any time.", 3f) { t, _ ->
        val s = ttBuilt(3, 3, 4); val l = TtLay(size, false, s.cols, s.rows); val tiles = (0 until s.cols * s.rows).filter { s.track[it] != 0 && it !in s.stations }
        val gone = if (t > 1.3f && tiles.isNotEmpty()) TrainSet.lift(s, tiles[tiles.size / 2]) else s
        ttDemo(gone, t); if (tiles.isNotEmpty()) drawFinger(l.centre(tiles[tiles.size / 2]), l.tile * .6f, 1f, (t % 1.3f) < .4f)
    }
)

internal val TrainTrackCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    val w = size.width; val h = size.height; val m = min(w, h)
    clipRect(0f, 0f, w, h) {
        // A side view: sky, hills, and the toy train puffing along its track with friends on board.
        drawRect(Brush.verticalGradient(listOf(Color(0xFF8ED6FF), Color(0xFFDDF4FF)), 0f, h * .7f), Offset.Zero, size)
        drawCircle(Color(0xFF7CC45A), w * .45f, Offset(w * .2f, h * 1.05f)); drawCircle(Color(0xFF9ED67A), w * .5f, Offset(w * .85f, h * 1.15f))
        drawPuffCloud(Offset(w * .2f, h * .2f), m * .09f, Color.White); drawPuffCloud(Offset(w * .78f, h * .14f), m * .07f, Color.White)
        val ty = h * .8f; val u = m * .3f
        drawRect(Color(0xFF6AB84A), Offset(0f, ty), Size(w, h - ty))
        var x = -u * .2f; while (x < w) { drawRoundRect(Color(0xFFA8703F), Offset(x, ty - u * .04f), Size(u * .3f, u * .12f), CornerRadius(u * .03f)); x += u * .42f }
        drawLine(Color(0xFF5A6070), Offset(0f, ty - u * .05f), Offset(w, ty - u * .05f), u * .07f)
        fun wheel(c: Offset, r: Float) { drawCircle(Color(0xFF2A2440), r, c); drawCircle(Color(0xFFFFC93C), r * .45f, c) }
        // Carriages.
        val cars = listOf(10, 2, 13)
        for ((n, a) in cars.withIndex()) { val cx = w * .5f - u * 1.05f * (n + 1); val body = Rect(cx - u * .45f, ty - u * .62f, cx + u * .45f, ty - u * .18f)
            drawTotAnimal(a, Offset(cx, body.top - u * .02f), u * .7f, 1)
            drawRoundRect(TtCarColours[n], body.topLeft, body.size, CornerRadius(u * .1f)); drawRoundRect(Color.White.copy(alpha = .35f), body.topLeft + Offset(u * .06f, u * .06f), Size(body.width - u * .12f, u * .06f), CornerRadius(u * .03f))
            wheel(Offset(cx - u * .25f, ty - u * .16f), u * .13f); wheel(Offset(cx + u * .25f, ty - u * .16f), u * .13f)
            drawLine(Color(0xFF2A2440), Offset(body.right, ty - u * .3f), Offset(body.right + u * .15f, ty - u * .3f), u * .05f) }
        // The engine.
        val ex = w * .5f + u * .2f
        drawRoundRect(Color(0xFFE8434F), Offset(ex - u * .55f, ty - u * 1.05f), Size(u * .5f, u * .85f), CornerRadius(u * .08f))
        drawRoundRect(Color(0xFFBFE6FF), Offset(ex - u * .47f, ty - u * .95f), Size(u * .34f, u * .26f), CornerRadius(u * .06f))
        drawRoundRect(Color(0xFFFFC93C), Offset(ex - u * .62f, ty - u * 1.12f), Size(u * .64f, u * .1f), CornerRadius(u * .04f))
        drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF6AAAF0), Color(0xFF2E6AC0)), ty - u * .72f, ty - u * .2f), Offset(ex - u * .08f, ty - u * .72f), Size(u * .82f, u * .52f), CornerRadius(u * .26f))
        drawRoundRect(Color(0xFF2A2440), Offset(ex + u * .42f, ty - u * 1.02f), Size(u * .16f, u * .34f), CornerRadius(u * .04f))
        drawCircle(Color(0xFFFFF2A0), u * .08f, Offset(ex + u * .74f, ty - u * .46f))
        wheel(Offset(ex - u * .3f, ty - u * .2f), u * .2f); wheel(Offset(ex + u * .18f, ty - u * .16f), u * .15f); wheel(Offset(ex + u * .52f, ty - u * .16f), u * .15f)
        for (k in 0 until 4) { val a = k / 4f; drawCircle(Color.White.copy(alpha = .95f - a * .4f), u * (.12f + .12f * a), Offset(ex + u * (.5f - .5f * a), ty - u * (1.15f + .4f * a))) }
    }
}
