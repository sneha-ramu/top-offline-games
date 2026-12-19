package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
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
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

// ==================== LOOK ====================

private val BusJamInks = listOf(Color(0xFFF2434F), Color(0xFF2F7DF0), Color(0xFF27B865), Color(0xFFFFC21F), Color(0xFF9B59E8), Color(0xFFFF8A1F))
private val BusJamNames = listOf("red", "blue", "green", "yellow", "purple", "orange")
private val BusJamSigns = listOf("circle", "square", "triangle", "star", "diamond", "heart")
private fun busJamInk(c: Int) = BusJamInks[(c - 1).coerceIn(0, 5)]
private val BusJamSkins = listOf(Color(0xFFFFD5B0), Color(0xFFE8B48A), Color(0xFFC68A5E), Color(0xFF8D5A3B), Color(0xFFF3C9A0))
private val BusJamHair = listOf(Color(0xFF3A2618), Color(0xFF7A4A22), Color(0xFF1E1A18), Color(0xFFD9A441), Color(0xFFB0502A))

/** Sizes of the stop above the car park, in cells. */
private const val BusJamQueueH = 2.1f
private const val BusJamBayH = 2.75f
private const val BusJamSpacing = .5f

/** Where everything lies on the board, in cells. */
private class BusJamLayout(s: BusJamState) {
    val w = max(s.w, 5) + 2.4f
    val lotX = (w - s.w) / 2f
    val lotY = BusJamQueueH + BusJamBayH + 1f
    val h = lotY + s.h + 1.35f
    val bays = max(5, s.bays.size)
    val bayW = min(1.55f, (w - .5f) / bays)
    fun bayX(b: Int) = w / 2 + (b - (bays - 1) / 2f) * bayW
    val bayY = BusJamQueueH + BusJamBayH * .52f
    val roadTop = lotY - .5f
    val perRow = floor((w - .9f) / BusJamSpacing).toInt() + 1
    /** The place of the k-th person in the line, 0 at the front: along the kerb from the left, then back along a second row. */
    fun slot(k: Float): Offset {
        val n = perRow.toFloat()
        return if (k <= n - 1) Offset(.45f + k * BusJamSpacing, BusJamQueueH - .55f)
        else if (k <= n) { val f = k - (n - 1); Offset(.45f + (n - 1) * BusJamSpacing + .25f * sin(f * PI.toFloat()), BusJamQueueH - .55f - .75f * f) }
        else Offset(.45f + (n - 1) * BusJamSpacing - (k - n) * BusJamSpacing, BusJamQueueH - 1.3f)
    }
}

private class BusJamDrive(val xs: FloatArray, val ys: FloatArray, val start: Float, val dur: Float, val revUntil: Float = 0f) {
    val lens = FloatArray(xs.size).also { for (i in 1 until xs.size) it[i] = it[i - 1] + hypot(xs[i] - xs[i - 1], ys[i] - ys[i - 1]) }
    val total get() = lens.last()
    fun at(d: Float): Offset { val dd = d.coerceIn(0f, total); var i = 1; while (i < xs.size - 1 && lens[i] < dd) i++; val seg = (lens[i] - lens[i - 1]).coerceAtLeast(.0001f); val k = ((dd - lens[i - 1]) / seg).coerceIn(0f, 1f); return Offset(xs[i - 1] + (xs[i] - xs[i - 1]) * k, ys[i - 1] + (ys[i] - ys[i - 1]) * k) }
}

private class BusJamBoarding(val person: Int, val car: Int, val colour: Int, var at: Float) { var done = false }

private class BusJamView(n: Int) {
    var time = 0f
    var queueTime = 0f
    /** 0 in the car park, 1 on its way, 2 parked, 3 leaving, 4 gone. */
    val where = IntArray(n); val drive = arrayOfNulls<BusJamDrive>(n); val bayOf = IntArray(n) { -1 }; val seats = IntArray(n)
    val bumpAt = FloatArray(n) { -9f }; val bumpBy = FloatArray(n); val shakeAt = FloatArray(n) { -9f }; val tapAt = FloatArray(n) { -9f }; val popAt = FloatArray(n) { -9f }
    val arrive = FloatArray(n); val leaveAt = FloatArray(n) { -1f }
    val bayFree = FloatArray(8)
    val boardings = ArrayList<BusJamBoarding>()
    var shownServed = 0f; var lastBoard = 0f
    var hint = -1; var hintAt = -9f
    val dust = Motes(120)
    var u = 1f; var ox = 0f; var oy = 0f
    // Publish scalar counts on the game clock. Snapshot observers must never
    // iterate the mutable animation lists while a frame is being drawn.
    var pending by mutableIntStateOf(0)
        private set
    var available by mutableIntStateOf(0)
        private set

    fun updateCounts(s: BusJamState) {
        pending = boardings.count { !it.done }
        available = s.bays.indices.count(::bayOpen)
    }

    fun reset(s: BusJamState) {
        for (i in 0 until where.size) { where[i] = if (i < s.place.size) when (s.place[i]) { 0 -> 0; 1 -> 2; else -> 4 } else 4; drive[i] = null; bayOf[i] = if (i < s.cars.size) s.bays.indexOf(i) else -1; seats[i] = if (i < s.aboard.size) s.aboard[i] else 0
            bumpAt[i] = -9f; shakeAt[i] = -9f; tapAt[i] = -9f; popAt[i] = -9f; leaveAt[i] = -1f }
        lastBoard = time; queueTime = time; arrive.fill(time); boardings.clear(); shownServed = s.served.toFloat(); hint = -1; bayFree.fill(0f); dust.clear()
        updateCounts(s)
    }
    fun bayOpen(b: Int) = where.indices.none {
        bayOf[it] == b && (where[it] == 1 || where[it] == 2 || (where[it] == 3 && time < leaveAt[it] + .5f))
    }
    val busy get() = boardings.any { !it.done } || where.any { it == 1 || it == 3 }
}

@Composable
internal fun BusJamGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { BusJamBoard(game, state, store, endless) }
}

@Composable
private fun BusJamBoard(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val best = remember(session) { store.statsFor(game).bestScore }
    val saved = rememberSavedGame<BusJamState>(store, game.id, session) { it.isUsable && it.endless == endless && (endless || it.level == level) }
    var st by remember(session) { mutableStateOf((saved ?: BusJamRules.new(level, endless, kotlin.random.Random.nextInt(1, 1_000_000))).let { if (it.endless && it.served >= it.queue.size) BusJamRules.nextRound(it) else it }) }
    val view = remember(session) { BusJamView(32).also { it.reset(st) } }
    val history = remember(session) { BusJamRules.undoHistory(st).toMutableStateList() }
    val sparks = remember(session) { Sparks() }; val sprites = remember { MatchSprites() }; val ink = rememberTextMeasurer()
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val dark = Look.dark
    var finished by remember(session) { mutableStateOf(false) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var frame by remember(session) { mutableLongStateOf(0L) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { st }
    fun shout(s: String, ms: Long = 1100) { scope.launch { cheer = s; busJamWait(ms); if (cheer == s) cheer = null } }
    fun restart(s: BusJamState) { st = s; history.clear(); view.reset(s); finished = false; cheer = null }

    // Speed up a long convoy smoothly so quick taps do not leave a long
    // wait for the last passenger. Individual moves play at normal speed.
    LaunchedEffect(session) {
        var last = withFrameNanos { it }
        var speed = 1f
        while (true) withFrameNanos { now ->
            val elapsed = ((now - last) / 1e9f).coerceIn(0f, .15f)
            last = now
            val backlog = (view.lastBoard - view.time - 2f).coerceAtLeast(0f)
            val target = 1f + (backlog * .28f).coerceAtMost(1.25f)
            speed += (target - speed) * min(1f, elapsed * 4f)
            val dt = (elapsed * speed).coerceAtMost(.16f)
            view.time += dt
            view.dust.step(dt)
            view.updateCounts(st)
            frame = now
        }
    }

    /** Plans the moves on screen for what the rules just did. */
    fun react(before: BusJamState, after: BusJamState, events: List<BusJamHappening>) {
        val lay = BusJamLayout(after); val now = view.time
        var roundOver = false; var won = false; var lost = false
        for (e in events) when (e.event) {
            BusJamEvent.BUMP -> { view.bumpAt[e.car] = now; view.bumpBy[e.car] = e.at + .18f; view.shakeAt[e.count] = now + .12f + e.at * .05f; store.playClip("bus_bump.wav", 0, .6f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
            BusJamEvent.MOVE -> { val c = after.cars[e.car]; val path = busJamPath(lay, after, c, e.bay)
                val len = path.first.let { xs -> var d = 0f; for (i in 1 until xs.size) d += hypot(xs[i] - xs[i - 1], path.second[i] - path.second[i - 1]); d }
                val dur = .32f + len / 12f
                // Space successive departures so a following bus cannot arrive first.
                val previousArrival = view.arrive.maxOrNull() ?: now
                val start = maxOf(now, view.bayFree[e.bay] - dur + .35f, previousArrival + .45f - dur)
                view.drive[e.car] = BusJamDrive(path.first, path.second, start, dur); view.where[e.car] = 1; view.bayOf[e.car] = e.bay; view.arrive[e.car] = start + dur; view.tapAt[e.car] = now
                store.playClip("bus_go.wav", 0, .55f) }
            BusJamEvent.BOARD -> { val at = max(view.lastBoard + .125f, max(now, view.arrive[e.car] + .05f)); view.lastBoard = at; view.boardings += BusJamBoarding(e.at, e.car, after.cars[e.car].colour, at) }
            BusJamEvent.LEAVE -> { val at = max(now, view.lastBoard + .45f); view.leaveAt[e.car] = at; view.bayFree[e.bay] = at + .97f }
            BusJamEvent.WON -> won = true
            BusJamEvent.LOST -> lost = true
            BusJamEvent.ROUND -> roundOver = true
        }
        view.updateCounts(after)
        val settle = max(view.lastBoard + .5f, (0 until after.cars.size).maxOfOrNull { if (view.leaveAt[it] > 0f) view.leaveAt[it] + 1.5f else 0f } ?: 0f) - now
        // The scene may run slower than wall time. Never cover the final bus
        // with the result while passengers are still walking towards it.
        val settledAt = now + settle.coerceAtLeast(.3f)
        suspend fun awaitDepartures() {
            while (view.time < settledAt || view.busy) withFrameNanos { }
        }
        if (won) { finished = true; scope.launch { awaitDepartures(); store.playClip("bus_win.wav", 0, .7f); haptic.performHapticFeedback(HapticFeedbackType.LongPress); shout("Everyone is on board!", 1500); busJamWait(1300); store.recordVaultWin(game, after.points, "Car park clear!", BusJamRules.stars(after)) } }
        if (lost) { finished = true; scope.launch { awaitDepartures(); store.playClip("bus_lose.wav", 0, .65f); haptic.performHapticFeedback(HapticFeedbackType.LongPress); shout("No room at the stop", 1500); busJamWait(1300)
            if (after.endless) { store.updateVaultBestScore(game, after.points); store.recordVaultLoss(game, if (after.points > best && best > 0) "A new best!" else "No room at the stop", "You cleared ${after.round - 1} car parks for ${after.points} points.") }
            else {
                val needed = after.queue[after.served] - 1
                store.recordVaultLoss(game, "No room at the stop",
                    "All bays filled up. Leave room for the ${BusJamNames[needed]} bus with the ${BusJamSigns[needed]}.")
            } } }
        if (roundOver) { finished = true; scope.launch { awaitDepartures(); store.playClip("bus_win.wav", 0, .6f); shout("Car park ${after.round} clear!", 1300); busJamWait(900); restart(BusJamRules.nextRound(st)) } }
    }

    fun tap(id: Int) {
        if (finished || BusJamRules.done(st)) return
        val out = ArrayList<BusJamHappening>(); val before = st; val after = BusJamRules.tap(st, id, out)
        if (after !== before) { history += before; if (history.size > 60) history.removeAt(0); st = after }
        view.hint = -1
        react(before, after, out)
    }
    fun undo() {
        if (finished || history.isEmpty()) return
        val prev = history.removeAt(history.size - 1)
        st = prev.copy(undos = st.undos + 1, hints = st.hints); view.reset(st); store.playClip("bus_undo.wav", 0, .5f)
    }
    fun hint() {
        if (finished) return
        val h = BusJamRules.hint(st) ?: return
        st = st.copy(hints = st.hints + 1); view.hint = h; view.hintAt = view.time; store.playTap()
    }

    val waiting = st.queue.size - st.served + view.pending
    val nextColour = st.queue.getOrNull(st.served)?.let { BusJamNames.getOrNull(it - 1) }
    val line = when {
        nextColour == null -> if (waiting > 0) "Level $level  ·  Boarding" else "Level $level"
        waiting > st.queue.size - st.served -> "Level $level  ·  $nextColour next"
        else -> "Level $level  ·  $nextColour first"
    }
    val free = view.available
    ArcadeTable(tall = .52f..0.66f, wide = .55f..0.72f,
        top = { m, wide -> if (endless) GoalCard(m, if (wide) "Car park ${st.round}" else "Car park ${st.round}  ·  Best ${max(best, st.points)}", "${st.points}", if (best > 0) min(1f, st.points / best.toFloat()) else null, "$free", if (free == 1) "bay free" else "bays free", low = free <= 1)
            else GoalCard(m, line, if (waiting == 1) "1 person waiting" else "$waiting people waiting", (st.queue.size - waiting) / st.queue.size.toFloat(), "$free", if (free == 1) "bay free" else "bays free", low = free <= 1) },
        tools = { m, wide -> ToolGrid(m, wide,
            { ToolTile(it, Icons.Rounded.Undo, "Undo", ready = !finished && history.isNotEmpty()) { undo() } },
            { ToolTile(it, Icons.Rounded.Lightbulb, "Hint", ready = !finished) { hint() } },
            { ToolTile(it, Icons.Rounded.Replay, "New game", ready = !finished) { store.playTap(); restart(if (endless) BusJamRules.new(1, true, kotlin.random.Random.nextInt(1, 1_000_000)) else BusJamRules.new(level, false, 0)) } },
            { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !finished) }) }
    ) { _ ->
        val shape = RoundedCornerShape(28.dp)
        Box(Modifier.fillMaxSize().clip(shape).border(3.dp, Look.Cream, shape)
            .semantics { contentDescription = "Bus jam car park. $waiting people waiting, ${nextColour?.let { "Next bus is $it." } ?: "All rides assigned."} $free bays free. Tap a vehicle to drive it out." }
            .pointerInput(session) { awaitEachGesture {
                val d = awaitFirstDown(); d.consume()
                val lay = BusJamLayout(st); val u = min(size.width / lay.w, size.height / lay.h); val ox = (size.width - u * lay.w) / 2; val oy = (size.height - u * lay.h) / 2
                val gx = (d.position.x - ox) / u - lay.lotX; val gy = (d.position.y - oy) / u - lay.lotY
                var pick = -1; var bestD = .75f
                for (c in st.cars) if (st.place[c.id] == 0 && view.where[c.id] == 0) for (k in 0 until c.len) { val dd = hypot(c.x + c.dx * k + .5f - gx, c.y + c.dy * k + .5f - gy); if (dd < bestD) { bestD = dd; pick = c.id } }
                if (pick >= 0) tap(pick)
                else if (abs(gy + lay.lotY - lay.bayY) < BusJamBayH / 2) {
                    val b = (0 until lay.bays).minByOrNull { abs(gx + lay.lotX - lay.bayX(it)) }
                    if (b != null && b >= st.bays.size) store.showToast("Opens at " + (if (endless) "car park " else "level ") + if (b == 3) "3" else "6")
                }
            } }
        ) {
            Canvas(Modifier.fillMaxSize()) { frame; drawBusJam(st, view, sprites, ink, dark, store) }
            SparkLayer(sparks, Modifier.fillMaxSize())
        }
        Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
    }
}

/** The way a vehicle drives: straight out of the car park, round the road to the top, and up into its bay. */
private fun busJamPath(lay: BusJamLayout, s: BusJamState, c: BusJamCar, bay: Int): Pair<FloatArray, FloatArray> {
    val xs = ArrayList<Float>(); val ys = ArrayList<Float>()
    fun go(x: Float, y: Float) { xs += x; ys += y }
    val cx = lay.lotX + c.x + c.dx * (c.len - 1) / 2f + .5f; val cy = lay.lotY + c.y + c.dy * (c.len - 1) / 2f + .5f
    go(cx, cy)
    val l = lay.lotX - .5f; val r = lay.lotX + s.w + .5f; val t = lay.roadTop; val b = lay.lotY + s.h + .5f; val bx = lay.bayX(bay)
    when (c.dir) {
        0 -> go(cx, t)
        1 -> { go(r, cy); go(r, t) }
        3 -> { go(l, cy); go(l, t) }
        else -> { go(cx, b); if (abs(l - cx) + abs(l - bx) < abs(r - cx) + abs(r - bx)) { go(l, b); go(l, t) } else { go(r, b); go(r, t) } }
    }
    go(bx, t); go(bx, lay.bayY)
    // Round the street corners, leaving the starting point and parking bay exact.
    val path = ArrayList<Offset>()
    path += Offset(xs.first(), ys.first())
    for (i in 1 until xs.lastIndex) {
        val at = Offset(xs[i], ys[i])
        val incoming = Offset(xs[i - 1], ys[i - 1]) - at
        val outgoing = Offset(xs[i + 1], ys[i + 1]) - at
        val radius = minOf(.68f, incoming.getDistance() * .44f, outgoing.getDistance() * .44f)
        if (radius < .001f) { path += at; continue }
        val start = at + incoming * (radius / incoming.getDistance())
        val end = at + outgoing * (radius / outgoing.getDistance())
        for (j in 0..6) {
            val t = j / 6f
            path += start * ((1 - t) * (1 - t)) + at * (2 * t * (1 - t)) + end * (t * t)
        }
    }
    path += Offset(xs.last(), ys.last())
    return FloatArray(path.size) { path[it].x } to FloatArray(path.size) { path[it].y }
}

// ==================== DRAWING ====================

private fun DrawScope.drawBusJam(s: BusJamState, v: BusJamView, sprites: MatchSprites, ink: TextMeasurer, dark: Boolean, store: TopGamesStore) {
    val lay = BusJamLayout(s); val u = min(size.width / lay.w, size.height / lay.h); val ox = (size.width - u * lay.w) / 2; val oy = (size.height - u * lay.h) / 2
    v.u = u; v.ox = ox; v.oy = oy; val t = v.time
    fun at(x: Float, y: Float) = Offset(ox + x * u, oy + y * u)
    drawBusJamGround(lay, s, sprites, dark, u, ox, oy, t)
    // Bays: painted frames, a glow on the free ones.
    for (b in 0 until lay.bays) { val c = at(lay.bayX(b), lay.bayY); val bw = lay.bayW * u * .86f; val bh = BusJamBayH * u * .86f; val tl = c - Offset(bw / 2, bh / 2)
        if (b >= s.bays.size) {
            val gold = Color(0xFFFFD277)
            drawRoundRect(Color(0xFF333D55), tl, Size(bw, bh), CornerRadius(u * .16f))
            val shackle = c - Offset(0f, u * .30f)
            drawArc(gold, 180f, 180f, false, shackle - Offset(.15f * u, .21f * u),
                Size(.3f * u, .43f * u), style = Stroke(.08f * u))
            drawRoundRect(gold, shackle - Offset(.26f * u, .02f * u), Size(.52f * u, .4f * u), CornerRadius(.08f * u))
            drawCircle(Color(0xFF59452D), .05f * u, shackle + Offset(0f, .16f * u))
            boardWords(ink, (if (s.endless) "R" else "L") + if (b == 3) "3" else "6",
                c + Offset(0f, .53f * u), .43f * u / density, Color.White)
            continue
        }
        val freeNow = v.bayOpen(b)
        drawRoundRect(if (dark) Color(0xFF23283A) else Color(0xFF5B6274), tl, Size(bw, bh), CornerRadius(u * .16f))
        if (freeNow) drawRoundRect(Color(0xFF7CF0B8), tl, Size(bw, bh), CornerRadius(u * .16f), alpha = .12f + .08f * sin(t * 3f + b))
        val line = Path().apply { moveTo(tl.x, tl.y + bh); lineTo(tl.x, tl.y); lineTo(tl.x + bw, tl.y); lineTo(tl.x + bw, tl.y + bh) }
        drawPath(line, Color.White, style = Stroke(u * .06f, cap = StrokeCap.Round), alpha = .75f)
        drawCircle(Color.White, u * .2f, Offset(c.x, tl.y + bh - u * .3f), alpha = .14f) }
    // The vehicles still in the car park, by row so the near ones overlap the far ones.
    val order = s.cars.indices.filter { v.where[it] == 0 }.sortedBy { s.cars[it].y + s.cars[it].dy * (s.cars[it].len - 1) / 2f }
    for (id in order) { val c = s.cars[id]; var cx = lay.lotX + c.x + c.dx * (c.len - 1) / 2f + .5f; var cy = lay.lotY + c.y + c.dy * (c.len - 1) / 2f + .5f
        val bt = t - v.bumpAt[id]; if (bt in 0f..0.5f) { val k = if (bt < .22f) busJamEase(bt / .22f) else 1f - busJamEase((bt - .22f) / .28f); cx += c.dx * v.bumpBy[id] * k; cy += c.dy * v.bumpBy[id] * k }
        val sh = t - v.shakeAt[id]; val wob = if (sh in 0f..0.4f) sin(sh * 40f) * (1f - sh / .4f) * 4f else 0f
        val pop = t - v.tapAt[id]; val sq = if (pop in 0f..0.15f) 1f - .08f * sin(pop / .15f * PI.toFloat()) else 1f
        val hinted = v.hint == id && t - v.hintAt < 4f
        if (s.queue.getOrNull(s.served) == c.colour && BusJamRules.canGo(s, id)) {
            val p = at(cx, cy)
            val dx = u * (if (c.dx == 0) .54f else c.len * .5f)
            val dy = u * (if (c.dy == 0) .54f else c.len * .5f)
            drawRoundRect(Color(0xFFFFE586), p - Offset(dx, dy), Size(dx * 2, dy * 2), CornerRadius(u * .28f),
                style = Stroke(u * .095f))
        }
        if (hinted) { val p = at(cx, cy); drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFFFF0A0).copy(alpha = .6f), Color.Transparent), p, u * c.len * .8f), u * c.len * .8f, p, alpha = .6f + .4f * sin(t * 6f)) }
        drawBusJamVehicle(sprites, c, at(cx, cy), c.dir * 90f - 90f + wob, u, sq, 0, dark, false)
        if (hinted) { val tip = at(cx, cy) - Offset(0f, u * (.9f + .2f * sin(t * 6f))); drawBusJamArrow(tip, u) } }
    // Vehicles at the stop, on their way and leaving.
    for (id in s.cars.indices) { val w = v.where[id]; if (w == 0 || w == 4) continue; val c = s.cars[id]
        var pos: Offset; var ang: Float; var fill = v.seats[id]
        if (w == 1) { val d = v.drive[id]!!; val k = ((t - d.start) / d.dur).coerceIn(0f, 1f); val e = busJamEase(k) * d.total; pos = d.at(e); val a = d.at(e - .3f); val b = d.at(e + .3f); ang = atan2(b.y - a.y, b.x - a.x) * 180f / PI.toFloat()
            if (k <= 0f) { ang = c.dir * 90f - 90f; pos = Offset(d.xs[0], d.ys[0]) }
            if (k >= 1f) { v.where[id] = 2; store.playClip("bus_park.wav", 0, .45f); v.popAt[id] = t; pos = Offset(lay.bayX(v.bayOf[id]), lay.bayY); ang = -90f } }
        else if (w == 2) { pos = Offset(lay.bayX(v.bayOf[id]), lay.bayY); ang = -90f
            if (v.leaveAt[id] in 0f..t) { v.where[id] = 3; store.playClip("bus_full.wav", 0, .6f); val bx = lay.bayX(v.bayOf[id])
                v.drive[id] = BusJamDrive(floatArrayOf(bx, bx, bx + .6f, lay.w + 3f), floatArrayOf(lay.bayY, lay.roadTop - .05f, lay.roadTop, lay.roadTop), t + .25f, 1.25f, lay.roadTop - lay.bayY - .05f) } }
        else { val d = v.drive[id]!!; val k = ((t - d.start) / d.dur).coerceIn(0f, 1f); val e = busJamEaseIn(k) * d.total; pos = d.at(e)
            if (e < d.revUntil) ang = -90f else { val a = d.at(e - .3f); val b = d.at(e + .3f); ang = atan2(b.y - a.y, b.x - a.x) * 180f / PI.toFloat(); if (e < d.revUntil + .6f) ang = -90f + (ang + 90f) * busJamEase((e - d.revUntil) / .6f) }
            if (k >= 1f) v.where[id] = 4
            if (t < d.start) { val honk = (d.start - t) / .25f; pos = Offset(pos.x, pos.y - .06f * sin(honk * PI.toFloat())) } }
        val pk = t - v.popAt[id]; val sq = if (pk in 0f..0.25f) 1f + .07f * sin(pk / .25f * PI.toFloat()) else 1f
        drawBusJamVehicle(sprites, c, at(pos.x, pos.y), ang, u, sq, fill, dark, w == 1 || w == 3)
        if (w == 1 && t < v.drive[id]!!.start) {
            // Mark accepted taps even when a bus is still waiting for its bay.
            val badge = at(pos.x, pos.y)
            drawCircle(Color.White, u * .27f, badge)
            drawCircle(Color(0xFF126657), u * .225f, badge)
            val tick = badge + Offset(-.035f, .085f) * u
            drawLine(Color.White, badge + Offset(-.12f, 0f) * u, tick, u * .055f, StrokeCap.Round)
            drawLine(Color.White, tick, badge + Offset(.13f, -.09f) * u, u * .055f, StrokeCap.Round)
        }
    }
    // The queue.
    val served = s.served
    // A person vacates the front spot as soon as they start walking.
    // Advance the line in board time, independent of the display refresh rate.
    val target = (v.boardings.firstOrNull { it.at > t }?.person ?: served).toFloat()
    v.shownServed += (target - v.shownServed).coerceIn(0f, (t - v.queueTime) * 10f)
    v.queueTime = t
    val first = floor(v.shownServed).toInt(); val visible = lay.perRow * 2 - 2
    for (i in (first + visible - 1).coerceAtMost(s.queue.size - 1) downTo max(first, 0)) {
        if (v.boardings.any { it.person == i && (it.done || t >= it.at) }) continue
        val k = i - v.shownServed; if (k < -.01f) continue
        val p = lay.slot(k); val hop = abs(sin((v.shownServed - floor(v.shownServed)) * PI.toFloat())) * .1f * (if (v.shownServed != floor(v.shownServed)) 1f else 0f)
        drawBusJamPerson(at(p.x, p.y - hop - .02f * sin(t * 3f + i)), u * .46f, s.queue[i], i, t, dark)
    }
    val more = s.queue.size - (first + visible); if (more > 0) { val p = at(max(.75f, lay.slot(visible + .6f).x), BusJamQueueH - 1.3f); drawRoundRect(Look.Cream, p - Offset(u * .5f, u * .22f), Size(u * 1f, u * .44f), CornerRadius(u * .22f)); boardWords(ink, "+$more", p, u * .26f / density, Look.Ink) }
    // People on their way into a vehicle.
    for (b in v.boardings) { if (b.done || t < b.at) continue; val k = ((t - b.at) / .34f).coerceIn(0f, 1f)
        val from = lay.slot(0f); val bay = v.bayOf[b.car].coerceAtLeast(0); val to = Offset(lay.bayX(bay), BusJamQueueH + .35f)
        val p = Offset(from.x + (to.x - from.x) * busJamEase(k), from.y + (to.y - from.y) * k - sin(k * PI.toFloat()) * .7f)
        drawBusJamPerson(at(p.x, p.y), u * .46f * (1f - .35f * k), b.colour, b.person, t, dark)
        if (k >= 1f) { b.done = true; v.seats[b.car]++; v.popAt[b.car] = t; store.playClip("bus_board.wav", min(10, v.seats[b.car]), .45f)
            repeat(5) { val a = it * 1.256f; v.dust.add(to.x, to.y, cos(a) * 1.6f, sin(a) * 1.6f - 1f, .05f, .4f, busJamInk(b.colour), 4f) } } }
    v.boardings.removeAll { it.done && t - it.at > 2f }
    v.dust.each { m -> drawCircle(m.color, m.r * u, at(m.x, m.y), alpha = 1f - m.k) }
    if (dark) drawBusJamLamps(lay, s, u, ::at, t)
}

private fun busJamEase(k: Float) = k.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
private fun busJamEaseIn(k: Float) = k.coerceIn(0f, 1f).let { it * it * (2f - it) * .9f + it * .1f }

/** Grass, the stop's pavement and shelter, the ring road and the car park itself. Drawn once and kept. */
private fun DrawScope.drawBusJamGround(lay: BusJamLayout, s: BusJamState, sprites: MatchSprites, dark: Boolean, u: Float, ox: Float, oy: Float, t: Float) {
    val img = sprites.get("busground/$dark/${s.w}x${s.h}/${s.bays.size}/${(u * 10).toInt()}", size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1)) {
        fun at(x: Float, y: Float) = Offset(ox + x * u, oy + y * u)
        drawRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF1C3328), Color(0xFF12241C)) else listOf(Color(0xFF8BD06A), Color(0xFF5DAE4A))))
        for (i in 0 until 160) { val p = Offset(size.width * scatter(i, 1), size.height * scatter(i, 2)); drawLine(if (dark) Color(0xFF2C4A38) else Color(0xFF4E9A3C), p, p + Offset(u * .04f, -u * .12f), u * .03f, alpha = .6f) }
        // The pavement of the stop.
        val top = at(0f, 0f); val pav = at(lay.w, BusJamQueueH)
        drawRect(if (dark) Color(0xFF4A4658) else Color(0xFFE6DCCB), top, Size(pav.x - top.x, pav.y - top.y))
        for (i in 0..(lay.w / .6f).toInt()) for (j in 0..4) { val p = at(i * .6f + (j % 2) * .3f, j * .5f); drawRect(Color.Black, p, Size(u * .58f, u * .48f), style = Stroke(u * .015f), alpha = .08f) }
        // A long shelter roof over the queue.
        val roof = at(.15f, .1f); drawRoundRect(Color.Black, roof + Offset(u * .08f, u * .14f), Size(u * (lay.w - .3f), u * .55f), CornerRadius(u * .2f), alpha = .18f)
        drawRoundRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF3E6E8A), Color(0xFF26465E)) else listOf(Color(0xFF7FD3F2), Color(0xFF3E9AC8)), roof.y, roof.y + u * .55f), roof, Size(u * (lay.w - .3f), u * .55f), CornerRadius(u * .2f))
        drawLine(Color.White, roof + Offset(u * .3f, u * .12f), roof + Offset(u * (lay.w - .6f), u * .12f), u * .06f, StrokeCap.Round, alpha = .45f)
        // Kerb between the pavement and the bays.
        drawRect(if (dark) Color(0xFF8A8494) else Color(0xFFF7F2E8), at(0f, BusJamQueueH - .08f), Size(lay.w * u, u * .16f))
        // Asphalt for the bays and the road.
        val asph = if (dark) Color(0xFF2E3140) else Color(0xFF4D5262)
        drawRect(asph, at(0f, BusJamQueueH + .08f), Size(lay.w * u, (BusJamBayH + .92f) * u))
        val road = RoundRect(ox + (lay.lotX - 1f) * u, oy + (lay.lotY - 1f) * u, ox + (lay.lotX + s.w + 1f) * u, oy + (lay.lotY + s.h + 1f) * u, CornerRadius(u * .9f))
        drawPath(Path().apply { addRoundRect(road) }, asph)
        drawRect(asph, at(lay.lotX - 1f, lay.lotY - 1f), Size((s.w + 2f) * u, u))
        // Specks in the asphalt.
        for (i in 0 until 260) { val p = Offset(road.left + road.width * scatter(i, 5), oy + u * BusJamQueueH + (road.bottom - oy - u * BusJamQueueH) * scatter(i, 6)); drawCircle(Color.White, u * .02f, p, alpha = .06f) }
        // The car park: a lighter surface with painted spaces.
        val lot = RoundRect(ox + lay.lotX * u, oy + lay.lotY * u, ox + (lay.lotX + s.w) * u, oy + (lay.lotY + s.h) * u, CornerRadius(u * .3f))
        drawPath(Path().apply { addRoundRect(lot) }, Brush.verticalGradient(if (dark) listOf(Color(0xFF3A3E50), Color(0xFF32364A)) else listOf(Color(0xFF6A7084), Color(0xFF5E6478)), lot.top, lot.bottom))
        for (x in 1 until s.w) drawLine(Color.White, at(lay.lotX + x, lay.lotY + .12f), at(lay.lotX + x, lay.lotY + s.h - .12f), u * .03f, alpha = .16f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(u * .35f, u * .15f)))
        for (y in 1 until s.h) drawLine(Color.White, at(lay.lotX + .12f, lay.lotY + y), at(lay.lotX + s.w - .12f, lay.lotY + y), u * .03f, alpha = .16f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(u * .35f, u * .15f)))
        drawPath(Path().apply { addRoundRect(lot) }, Color.White, style = Stroke(u * .06f), alpha = .55f)
        // Dashed middle of the road.
        val mid = RoundRect(ox + (lay.lotX - .5f) * u, oy + (lay.lotY - .5f) * u, ox + (lay.lotX + s.w + .5f) * u, oy + (lay.lotY + s.h + .5f) * u, CornerRadius(u * .45f))
        drawPath(Path().apply { addRoundRect(mid) }, Color(0xFFFFD45A), style = Stroke(u * .05f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(u * .3f, u * .25f))), alpha = .7f)
        // Trees and bushes at the corners of the grass.
        val spots = listOf(Offset(lay.lotX - 1.35f, lay.lotY + s.h + .9f), Offset(lay.lotX + s.w + 1.35f, lay.lotY + s.h + .9f), Offset(lay.lotX - 1.45f, lay.lotY + s.h * .45f), Offset(lay.lotX + s.w + 1.45f, lay.lotY + s.h * .6f))
        for ((i, p) in spots.withIndex()) { val c = at(p.x, p.y); val r = u * (.55f + .15f * scatter(i, 9)); if (c.x < -r * .5f || c.x > size.width + r * .5f) continue
            drawCircle(Color.Black, r, c + Offset(r * .25f, r * .3f), alpha = .25f)
            drawCircle(SafeBrush.radialGradient(if (dark) listOf(Color(0xFF3E7A4E), Color(0xFF1E4A2C)) else listOf(Color(0xFF9EE06E), Color(0xFF3E9A3A), Color(0xFF2A7030)), c - Offset(r * .3f, r * .3f), r * 1.3f), r, c)
            for (k in 0 until 5) { val q = c + Offset(cos(k * 1.3f), sin(k * 1.3f)) * (r * .55f); drawCircle(Color.White, r * .22f, q - Offset(r * .05f, r * .05f), alpha = .08f) } }
    }
    drawImage(img)
}

/** Street lamps light the car park at night. */
private fun DrawScope.drawBusJamLamps(lay: BusJamLayout, s: BusJamState, u: Float, at: (Float, Float) -> Offset, t: Float) {
    for (p in listOf(Offset(lay.lotX - .5f, lay.lotY - .5f), Offset(lay.lotX + s.w + .5f, lay.lotY - .5f), Offset(lay.lotX - .5f, lay.lotY + s.h + .5f), Offset(lay.lotX + s.w + .5f, lay.lotY + s.h + .5f), Offset(lay.w / 2, BusJamQueueH * .45f))) {
        val c = at(p.x, p.y); drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFFFE9A8).copy(alpha = .22f), Color.Transparent), c, u * 3f), u * 3f, c)
        drawCircle(Color(0xFFFFF4C8), u * .12f, c) }
}

private fun DrawScope.drawBusJamArrow(tip: Offset, u: Float) {
    val p = Path().apply { moveTo(tip.x, tip.y); lineTo(tip.x - u * .3f, tip.y - u * .35f); lineTo(tip.x - u * .12f, tip.y - u * .35f); lineTo(tip.x - u * .12f, tip.y - u * .7f); lineTo(tip.x + u * .12f, tip.y - u * .7f); lineTo(tip.x + u * .12f, tip.y - u * .35f); lineTo(tip.x + u * .3f, tip.y - u * .35f); close() }
    drawPath(p, Color(0xFFFFD84A)); drawPath(p, Color(0xFF7A4A00), style = Stroke(u * .04f))
}

/** One vehicle seen from above, drawn facing up once and kept, then turned to [angle] (0 faces right). */
private fun DrawScope.drawBusJamVehicle(sprites: MatchSprites, c: BusJamCar, at: Offset, angle: Float, u: Float, squash: Float, fill: Int, dark: Boolean, lit: Boolean) {
    val pw = (u * 1.1f).toInt().coerceAtLeast(6); val ph = (u * (c.len + .1f)).toInt().coerceAtLeast(8)
    val img = sprites.get("bus${c.colour}/${c.len}", pw * 2, ph * 2) { drawBusJamBody(c.colour, c.len, Size(this.size.width, this.size.height)) }
    rotate(angle + 90f, at) {
        drawRoundRect(Color.Black, at + Offset(-u * .38f + u * .1f, -u * (c.len - .12f) / 2 + u * .14f), Size(u * .78f, u * (c.len - .12f)), CornerRadius(u * .22f), alpha = .3f)
        if (lit && dark) { val front = at - Offset(0f, u * c.len / 2f); drawPath(Path().apply { moveTo(front.x - u * .3f, front.y); lineTo(front.x - u * .7f, front.y - u * 1.8f); lineTo(front.x + u * .7f, front.y - u * 1.8f); lineTo(front.x + u * .3f, front.y); close() }, Brush.verticalGradient(listOf(Color(0xFFFFF2C0).copy(alpha = .35f), Color.Transparent), front.y, front.y - u * 1.8f)) }
        scale(squash, 2f - squash, at) { putSprite(img, at, u * 1.1f, u * (c.len + .1f)) }
        // Seats: a dot for each, filled as people get on.
        if (fill > 0 || lit) { val n = c.seats; val cols = 2; val rows = n / cols
            for (k in 0 until n) { val col = k % cols; val row = k / cols; val p = at + Offset((col - .5f) * u * .3f, (row - (rows - 1) / 2f) * u * .32f + u * .12f)
                drawCircle(Color.Black, u * .085f, p, alpha = .35f); if (k < fill) { drawCircle(Color.White, u * .07f, p); drawCircle(busJamInk(c.colour), u * .04f, p) } } }
    }
}

/** The body of a vehicle facing up, filling [area] with a small margin: wheels, paint, glass, lights, the roof sign and an arrow. */
private fun DrawScope.drawBusJamBody(colour: Int, len: Int, area: Size) {
    val m = area.width * .07f; val w = area.width - 2 * m; val h = area.height - 2 * m; val x0 = m; val y0 = m
    val ink = busJamInk(colour); val r = w * .24f
    // Wheels peek out at the sides.
    for (fy in listOf(.2f, .8f)) for (side in listOf(-1f, 1f)) drawRoundRect(Color(0xFF1C1C22), Offset(area.width / 2 + side * w * .46f - w * .09f, y0 + h * fy - w * .17f), Size(w * .18f, w * .34f), CornerRadius(w * .06f))
    drawRoundRect(Brush.horizontalGradient(listOf(lerp(ink, Color.White, .28f), ink, lerp(ink, Color.Black, .3f)), x0, x0 + w), Offset(x0, y0), Size(w, h), CornerRadius(r))
    drawRoundRect(lerp(ink, Color.Black, .45f), Offset(x0, y0), Size(w, h), CornerRadius(r), style = Stroke(w * .035f))
    val glass = Color(0xFF1E2A3A)
    if (len >= 3) {
        // A bus: windscreen, a row of windows down each side, a light roof with a cooler box, and a back window.
        drawRoundRect(glass, Offset(x0 + w * .1f, y0 + h * .035f), Size(w * .8f, h * .09f), CornerRadius(w * .12f))
        drawLine(Color.White, Offset(x0 + w * .2f, y0 + h * .06f), Offset(x0 + w * .45f, y0 + h * .06f), w * .04f, StrokeCap.Round, alpha = .5f)
        for (k in 0 until 6) { val y = y0 + h * (.16f + k * .12f); for (side in listOf(0f, 1f)) drawRoundRect(glass, Offset(x0 + w * (.04f + side * .82f), y), Size(w * .1f, h * .095f), CornerRadius(w * .03f), alpha = .9f) }
        drawRoundRect(Brush.horizontalGradient(listOf(lerp(ink, Color.White, .55f), lerp(ink, Color.White, .25f)), x0 + w * .18f, x0 + w * .82f), Offset(x0 + w * .18f, y0 + h * .15f), Size(w * .64f, h * .72f), CornerRadius(w * .14f))
        drawRoundRect(Color(0xFFE8ECF2), Offset(x0 + w * .3f, y0 + h * .7f), Size(w * .4f, h * .12f), CornerRadius(w * .06f))
        for (k in 0 until 3) drawLine(Color(0xFF8A94A6), Offset(x0 + w * .34f, y0 + h * (.73f + k * .03f)), Offset(x0 + w * .66f, y0 + h * (.73f + k * .03f)), w * .02f)
        drawRoundRect(glass, Offset(x0 + w * .18f, y0 + h * .9f), Size(w * .64f, h * .06f), CornerRadius(w * .08f))
    } else {
        // A car: bonnet, windscreen, a light roof, the back window and the boot.
        drawRoundRect(glass, Offset(x0 + w * .12f, y0 + h * .2f), Size(w * .76f, h * .16f), CornerRadius(w * .14f))
        drawLine(Color.White, Offset(x0 + w * .22f, y0 + h * .25f), Offset(x0 + w * .48f, y0 + h * .25f), w * .045f, StrokeCap.Round, alpha = .5f)
        drawRoundRect(Brush.horizontalGradient(listOf(lerp(ink, Color.White, .5f), lerp(ink, Color.White, .2f)), x0 + w * .14f, x0 + w * .86f), Offset(x0 + w * .14f, y0 + h * .37f), Size(w * .72f, h * .36f), CornerRadius(w * .16f))
        drawRoundRect(glass, Offset(x0 + w * .16f, y0 + h * .74f), Size(w * .68f, h * .1f), CornerRadius(w * .12f))
        drawLine(lerp(ink, Color.Black, .3f), Offset(x0 + w * .3f, y0 + h * .05f), Offset(x0 + w * .3f, y0 + h * .18f), w * .025f, alpha = .4f); drawLine(lerp(ink, Color.Black, .3f), Offset(x0 + w * .7f, y0 + h * .05f), Offset(x0 + w * .7f, y0 + h * .18f), w * .025f, alpha = .4f)
    }
    // Lights.
    for (side in listOf(-1f, 1f)) { drawOval(Color(0xFFFFF7D0), Offset(area.width / 2 + side * w * .33f - w * .1f, y0 + h * .005f), Size(w * .2f, h * .03f + w * .04f)); drawOval(Color(0xFFFF3A3A), Offset(area.width / 2 + side * w * .34f - w * .08f, y0 + h * .975f - w * .03f), Size(w * .16f, w * .06f)) }
    // The colour's sign on the roof, and an arrow for the way it faces.
    val sc = Offset(area.width / 2, y0 + h * (if (len >= 3) .42f else .55f))
    drawCircle(Color.White, w * .2f, sc); drawCircle(lerp(ink, Color.Black, .25f), w * .2f, sc, style = Stroke(w * .03f))
    drawBusJamSign(colour, sc, w * .12f, ink)
    val ay = y0 + h * (if (len >= 3) .2f else .1f) + (if (len >= 3) h * .02f else 0f); val aw = w * .2f
    val arrow = Path().apply { moveTo(area.width / 2, ay); lineTo(area.width / 2 + aw, ay + aw); lineTo(area.width / 2 + aw * .45f, ay + aw); lineTo(area.width / 2 + aw * .45f, ay + aw * 1.7f); lineTo(area.width / 2 - aw * .45f, ay + aw * 1.7f); lineTo(area.width / 2 - aw * .45f, ay + aw); lineTo(area.width / 2 - aw, ay + aw); close() }
    if (len < 3) drawPath(arrow, Color.White, alpha = .9f) else drawPath(arrow, Color.White, alpha = .95f)
    drawPath(arrow, Color.Black, style = Stroke(w * .02f), alpha = .25f)
    drawRoundRect(Color.White, Offset(x0 + w * .08f, y0 + h * .03f), Size(w * .2f, h * .5f), CornerRadius(w * .1f), alpha = .12f)
}

/** A small sign so colours are never told apart by colour alone. */
private fun DrawScope.drawBusJamSign(colour: Int, c: Offset, s: Float, ink: Color) {
    val p = Path()
    when (colour) {
        1 -> drawCircle(ink, s * .8f, c)
        2 -> drawRect(ink, c - Offset(s * .72f, s * .72f), Size(s * 1.44f, s * 1.44f))
        3 -> { p.moveTo(c.x, c.y - s * .9f); p.lineTo(c.x + s * .85f, c.y + s * .65f); p.lineTo(c.x - s * .85f, c.y + s * .65f); p.close(); drawPath(p, ink) }
        4 -> { for (k in 0 until 10) { val a = k * PI.toFloat() / 5 - PI.toFloat() / 2; val rr = if (k % 2 == 0) s else s * .45f; val q = c + Offset(cos(a), sin(a)) * rr; if (k == 0) p.moveTo(q.x, q.y) else p.lineTo(q.x, q.y) }; p.close(); drawPath(p, ink) }
        5 -> { p.moveTo(c.x, c.y - s); p.lineTo(c.x + s * .75f, c.y); p.lineTo(c.x, c.y + s); p.lineTo(c.x - s * .75f, c.y); p.close(); drawPath(p, ink) }
        else -> { p.moveTo(c.x, c.y + s * .85f); p.cubicTo(c.x - s * 1.3f, c.y - s * .1f, c.x - s * .7f, c.y - s * 1.1f, c.x, c.y - s * .4f); p.cubicTo(c.x + s * .7f, c.y - s * 1.1f, c.x + s * 1.3f, c.y - s * .1f, c.x, c.y + s * .85f); p.close(); drawPath(p, ink) }
    }
}

/** A little round person in a shirt of their colour with its sign, seen from the front. */
private fun DrawScope.drawBusJamPerson(c: Offset, s: Float, colour: Int, who: Int, t: Float, dark: Boolean) {
    val ink = busJamInk(colour); val skin = BusJamSkins[who % BusJamSkins.size]; val hair = BusJamHair[(who / 3) % BusJamHair.size]
    drawOval(Color.Black, Offset(c.x - s * .42f, c.y + s * .5f), Size(s * .84f, s * .24f), alpha = .28f)
    // Legs and body.
    drawRoundRect(Color(0xFF2E3448), Offset(c.x - s * .26f, c.y + s * .2f), Size(s * .2f, s * .4f), CornerRadius(s * .08f)); drawRoundRect(Color(0xFF2E3448), Offset(c.x + s * .06f, c.y + s * .2f), Size(s * .2f, s * .4f), CornerRadius(s * .08f))
    drawRoundRect(Brush.horizontalGradient(listOf(lerp(ink, Color.White, .3f), ink, lerp(ink, Color.Black, .25f)), c.x - s * .38f, c.x + s * .38f), Offset(c.x - s * .38f, c.y - s * .22f), Size(s * .76f, s * .56f), CornerRadius(s * .26f))
    drawBusJamSign(colour, c + Offset(0f, s * .06f), s * .15f, Color.White)
    // Head with hair and eyes.
    val hc = c - Offset(0f, s * .5f)
    drawCircle(skin, s * .3f, hc)
    drawArc(hair, 180f, 180f, true, hc - Offset(s * .31f, s * .33f), Size(s * .62f, s * .52f))
    val blink = if (((t * .7f + who * .37f) % 4f) < .12f) .2f else 1f
    for (e in listOf(-1f, 1f)) drawOval(Color(0xFF2A1A12), Offset(hc.x + e * s * .11f - s * .04f, hc.y - s * .02f), Size(s * .08f, s * .1f * blink))
    drawArc(Color(0xFF8A3A2A), 20f, 140f, false, hc - Offset(s * .09f, -s * .04f), Size(s * .18f, s * .1f), style = Stroke(s * .035f))
    if (dark) drawCircle(Color(0xFFFFE9A8), s * .55f, c, alpha = .06f)
}

// ==================== COVER AND GUIDE ====================

internal val BusJamCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    val w = size.width; val h = size.height; val u = min(w * .86f / 6f, h * .86f / 4.2f); val ox = w / 2 - u * 3f; val oy = h / 2 - u * 2.1f
    drawRoundRect(Color(0xFF5E6478), Offset(ox, oy + u * 1.2f), Size(u * 6f, u * 3f), CornerRadius(u * .3f))
    val sprites = MatchSprites()
    val cars = listOf(BusJamCar(0, 1, 0, 0, 3, 1), BusJamCar(1, 2, 4, 2, 2, 0), BusJamCar(2, 3, 3, 1, 2, 2), BusJamCar(3, 4, 0, 2, 3, 1), BusJamCar(4, 5, 5, 2, 2, 0))
    for (c in cars) { val cx = ox + (c.x + c.dx * (c.len - 1) / 2f + .5f) * u; val cy = oy + u * 1.2f + (c.y + c.dy * (c.len - 1) / 2f + .5f) * u; drawBusJamVehicle(sprites, c, Offset(cx, cy), c.dir * 90f - 90f, u, 1f, 0, false, false) }
    for (i in 0 until 9) drawBusJamPerson(Offset(ox + u * (.4f + i * .62f), oy + u * .55f), u * .5f, 1 + (i * 7 / 3) % 5, i, 0f, false)
}

private fun DrawScope.busJamDemo(): Float { val u = min(size.width / 6.5f, size.height / 5.5f); drawRect(if (Look.dark) Color(0xFF2E3140) else Color(0xFF4D5262)); return u }

internal val BusJamGuide = listOf(
    GuidePage("Tap to drive out", "Tap a vehicle. If nothing is in front of it, it drives out to a bay at the stop.", 3f) { t, _ ->
        val u = busJamDemo(); val sprites = MatchSprites(); val k = ((t - .8f) / 1.2f).coerceIn(0f, 1f); val e = k * k * (3 - 2 * k)
        val car = BusJamCar(0, 2, 2, 2, 3, 0); drawBusJamVehicle(sprites, car, Offset(size.width / 2, size.height * .62f - e * size.height * .55f), -90f, u, 1f, 0, Look.dark, k > 0f)
        drawBusJamVehicle(sprites, BusJamCar(1, 1, 0, 0, 2, 1), Offset(size.width / 2 - u * 1.8f, size.height * .7f), 0f, u, 1f, 0, Look.dark, false)
        if (t < .9f) drawFinger(Offset(size.width / 2 + u * .2f, size.height * .66f), u * 1.2f, 1f, t > .5f)
    },
    GuidePage("Mind the way out", "A vehicle with something in front of it bumps and stays. Free its way first.", 3f) { t, _ ->
        val u = busJamDemo(); val sprites = MatchSprites(); val k = (t % 1.5f) / 1.5f; val b = if (k < .3f) k / .3f else max(0f, 1f - (k - .3f) / .3f)
        drawBusJamVehicle(sprites, BusJamCar(0, 4, 0, 0, 2, 1), Offset(size.width / 2 - u * 1.2f + b * u * .3f, size.height / 2), 0f, u, 1f, 0, Look.dark, false)
        drawBusJamVehicle(sprites, BusJamCar(1, 3, 0, 0, 3, 0), Offset(size.width / 2 + u * .55f, size.height / 2), -90f + if (k in .3f..0.5f) sin(k * 80f) * 4f else 0f, u, 1f, 0, Look.dark, false)
    },
    GuidePage("Everyone in their colour", "People get on the first parked vehicle of their colour. A full one drives away.", 3.2f) { t, _ ->
        val u = busJamDemo(); val sprites = MatchSprites(); val n = min(4, (t / .6f).toInt())
        drawBusJamVehicle(sprites, BusJamCar(0, 1, 0, 0, 2, 0), Offset(size.width / 2, size.height * .66f), -90f, u, 1f, n, Look.dark, false)
        for (i in n until 4) drawBusJamPerson(Offset(size.width / 2 - u * 1.6f + (i - n) * u * .55f, size.height * .25f), u * .5f, 1, i, t, Look.dark)
        drawBusJamPerson(Offset(size.width / 2 - u * 1.6f + (4 - n) * u * .55f, size.height * .25f), u * .5f, 2, 9, t, Look.dark)
    },
    GuidePage("Keep a bay free", "If every bay is full and nobody can get on, the level is lost. Plan the order. Undo and Hint can help.", 3f) { t, _ ->
        val u = busJamDemo(); val sprites = MatchSprites()
        for (b in 0 until 4) { val x = size.width / 2 + (b - 1.5f) * u * 1.4f; drawRoundRect(Color.White, Offset(x - u * .6f, size.height * .3f), Size(u * 1.2f, u * 2.6f), CornerRadius(u * .15f), style = Stroke(u * .05f), alpha = .7f)
            if (b < 3 || t > 1.5f) drawBusJamVehicle(sprites, BusJamCar(b, 1 + b, 0, 0, 2, 0), Offset(x, size.height * .3f + u * 1.3f), -90f, u, 1f, 0, Look.dark, false) }
    }
)

/** Waits on the screen's own frames, so it keeps pace with drawing. */
private suspend fun busJamWait(ms: Long) { val t0 = withFrameMillis { it }; while (withFrameMillis { it } - t0 < ms) Unit }
