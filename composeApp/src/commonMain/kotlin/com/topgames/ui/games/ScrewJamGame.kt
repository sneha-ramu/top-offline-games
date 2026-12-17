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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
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
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

// ==================== LOOK ====================

private val ScrewJamInks = listOf(Color(0xFFF03E4E), Color(0xFF2F80F0), Color(0xFF22B45E), Color(0xFFFFC21A), Color(0xFF9A55E6), Color(0xFFFF8424))
private val ScrewJamNames = listOf("red", "blue", "green", "yellow", "purple", "orange")
private fun screwJamInk(c: Int) = ScrewJamInks[(c - 1).coerceIn(0, 5)]
private val ScrewJamTints = listOf(Color(0xFF8ED6FF), Color(0xFFFFC49A), Color(0xFFA8EBC0), Color(0xFFD9C2FF))
private val ScrewJamTintsDark = listOf(Color(0xFF4FA6D8), Color(0xFFD9946A), Color(0xFF5FBF88), Color(0xFFA88AE0))

/** Where everything lies on the screen, in board units. */
private object ScrewJamLay {
    const val W = 8.6f; const val H = 13.75f
    const val BOX_Y = 1.2f; const val BOX_W = 3.15f; const val BOX_H = 1.55f
    const val TRAY_Y = 2.72f; const val TRAY_GAP = .92f
    const val BOARD_X = .3f; const val BOARD_Y = 3.45f
    fun placeX(p: Int) = W / 2 - .2f + (p - .5f) * (BOX_W + .3f)
    fun hole(p: Int, k: Int) = Offset(placeX(p) + (k - 1) * .82f, BOX_Y - .26f)
    fun slot(i: Int, cap: Int) = Offset(W / 2 + (i - (cap - 1) / 2f) * TRAY_GAP, TRAY_Y)
    fun board(x: Float, y: Float) = Offset(BOARD_X + x, BOARD_Y + y)
}

private class ScrewJamFlight(val from: Offset, val to: Offset, val start: Float, val end: Float, val twist: Boolean) { var landed = false }
private class ScrewJamLeaving(val place: Int, val box: Int, val colour: Int, val screws: List<Int>, val at: Float)

private class ScrewJamView(n: Int, plates: Int) {
    var time = 0f
    val fly = arrayOfNulls<ScrewJamFlight>(n); val holeOf = IntArray(n) { -1 }; val pos = Array(n) { Offset.Zero }; val jiggle = FloatArray(n) { -9f }
    val fallAt = FloatArray(plates) { -1f }; val spin = FloatArray(plates); val swingAt = FloatArray(plates) { -9f }; val flash = FloatArray(plates) { -9f }
    val count = IntArray(2); val ready = FloatArray(2); val arriveAt = FloatArray(2) { -9f }; val shown = IntArray(2) { -1 }
    val inPlace = Array(2) { ArrayList<Int>() }; val leaving = ArrayList<ScrewJamLeaving>()
    var arrived = 0; var trayShake = -9f; var hint = -1; var hintAt = -9f
    val dust = Motes(140)
    fun reset(s: ScrewJamState) {
        fly.fill(null); holeOf.fill(-1); jiggle.fill(-9f); fallAt.fill(-1f); swingAt.fill(-9f); flash.fill(-9f); leaving.clear(); dust.clear(); hint = -1
        for (p in 0 until 2) { count[p] = 0; ready[p] = 0f; arriveAt[p] = -9f; shown[p] = s.open.getOrElse(p) { -1 }; inPlace[p].clear() }
        for (sc in s.screws) { val a = s.at[sc.id]; if (a >= 10) { val p = a - 10; holeOf[sc.id] = count[p]++; inPlace[p] += sc.id } }
        for (pl in s.plates) if (s.gone(pl.id)) fallAt[pl.id] = -100f
        arrived = s.next
        for (sc in s.screws) pos[sc.id] = home(s, sc.id)
    }
    fun home(s: ScrewJamState, id: Int): Offset { val a = s.at[id]; val sc = s.screws[id]
        return when { a == 0 -> ScrewJamLay.board(sc.x, sc.y); a == 1 -> ScrewJamLay.slot(s.spare.indexOf(id).coerceAtLeast(0), s.cap); a >= 10 -> ScrewJamLay.hole(a - 10, holeOf[id].coerceIn(0, 2)); else -> pos[id] } }
    val busy get() = fly.any { it != null && it.end > time } || leaving.any { time < it.at + .7f } || arriveAt.any { time < it + .4f }
}

@Composable
internal fun ScrewJamGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { ScrewJamBoard(game, state, store, endless) }
}

@Composable
private fun ScrewJamBoard(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val best = remember(session) { store.statsFor(game).bestScore }
    val saved = rememberSavedGame<ScrewJamState>(store, game.id, session) { it.isUsable && it.endless == endless && (endless || it.level == level) }
    var st by remember(session) { mutableStateOf((saved ?: ScrewJamRules.new(level, endless, kotlin.random.Random.nextInt(1, 1_000_000))).let { if (it.endless && ScrewJamRules.clear(it)) ScrewJamRules.nextRound(it) else it }) }
    var view by remember(session) { mutableStateOf(ScrewJamView(st.screws.size, st.plates.size).also { it.reset(st) }) }
    val history = remember(session) { ArrayList<ScrewJamState>() }
    val sparks = remember(session) { Sparks() }; val sprites = remember { MatchSprites() }; val ink = rememberTextMeasurer()
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val dark = Look.dark
    var finished by remember(session) { mutableStateOf(false) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var frame by remember(session) { mutableLongStateOf(0L) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { st }
    fun shout(s: String, ms: Long = 1100) { scope.launch { cheer = s; screwJamWait(ms); if (cheer == s) cheer = null } }
    fun restart(s: ScrewJamState) { st = s; history.clear(); view = ScrewJamView(s.screws.size, s.plates.size).also { it.reset(s) }; finished = false; cheer = null }

    LaunchedEffect(session) { var last = withFrameNanos { it }; while (true) withFrameNanos { now -> val dt = ((now - last) / 1e9f).coerceIn(0f, .05f); last = now; view.time += dt; view.dust.step(dt); frame = now } }

    /** Plans the moves on screen for what the rules just did. */
    fun react(before: ScrewJamState, after: ScrewJamState, events: List<ScrewJamHappening>) {
        val v = view; val now = v.time; var end = now + .3f; var won = false; var lost = false; var round = false
        for (e in events) when (e.event) {
            ScrewJamEvent.BLOCKED -> { v.jiggle[e.screw] = now; v.flash[e.plate] = now; store.playClip("screw_blocked.wav", 0, .55f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
            ScrewJamEvent.FULL -> { v.jiggle[e.screw] = now; v.trayShake = now; store.playClip("screw_full.wav", 0, .55f) }
            ScrewJamEvent.OUT -> { val from = ScrewJamLay.board(after.screws[e.screw].x, after.screws[e.screw].y)
                val to = if (e.toBox) { v.holeOf[e.screw] = v.count[e.slot]++; v.inPlace[e.slot] += e.screw; ScrewJamLay.hole(e.slot, v.holeOf[e.screw]) } else ScrewJamLay.slot(e.slot, after.cap)
                val start = if (e.toBox) max(now, v.arriveAt[e.slot] + .35f - .25f) else now
                v.fly[e.screw] = ScrewJamFlight(from, to, start, start + .62f, true); if (e.toBox) v.ready[e.slot] = max(v.ready[e.slot], start + .62f); end = max(end, start + .62f)
                store.playClip("screw_out.wav", 0, .6f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                val pl = after.screws[e.screw].plate; if (after.screws.count { it.plate == pl && after.at[it.id] == 0 } == 1) v.swingAt[pl] = now + .25f }
            ScrewJamEvent.FALL -> { v.fallAt[e.plate] = now + .24f; scope.launch { screwJamWait(240); store.playClip("screw_plate.wav", 0, .55f) }; v.spin[e.plate] = if ((e.plate * 7 + after.moves) % 2 == 0) 1f else -1f }
            ScrewJamEvent.CLOSE -> { val p = e.slot; val at = max(v.ready[p], now) + .08f
                v.leaving += ScrewJamLeaving(p, v.shown[p], e.count, v.inPlace[p].toList(), at); v.inPlace[p].clear(); v.count[p] = 0; v.ready[p] = at + .55f; v.shown[p] = -1; end = max(end, at + .6f) }
            ScrewJamEvent.ARRIVE -> { val p = e.slot; v.shown[p] = v.arrived++; v.arriveAt[p] = max(v.ready[p], now); v.ready[p] = v.arriveAt[p] + .4f; end = max(end, v.ready[p]) }
            ScrewJamEvent.HOP -> { val p = e.slot; v.holeOf[e.screw] = v.count[p]++; v.inPlace[p] += e.screw
                val start = v.ready[p] + .02f; v.fly[e.screw] = ScrewJamFlight(ScrewJamLay.slot(e.count.coerceAtLeast(0), after.cap), ScrewJamLay.hole(p, v.holeOf[e.screw]), start, start + .42f, false); v.ready[p] = start + .14f; end = max(end, start + .42f) }
            ScrewJamEvent.WON -> won = true
            ScrewJamEvent.LOST -> lost = true
            ScrewJamEvent.ROUND -> round = true
        }
        val wait = ((end - now) * 1000).toLong().coerceIn(200, 5000)
        if (won) { finished = true; scope.launch { screwJamWait(wait + 250); store.playClip("screw_win.wav", 0, .7f); haptic.performHapticFeedback(HapticFeedbackType.LongPress); shout("Board clear!", 1500); busyParty(view); screwJamWait(1400); store.recordVaultWin(game, after.points, "Every screw sorted!", ScrewJamRules.stars(after)) } }
        if (lost) { finished = true; scope.launch { screwJamWait(wait); view.trayShake = view.time; store.playClip("screw_lose.wav", 0, .65f); haptic.performHapticFeedback(HapticFeedbackType.LongPress); shout("No spare slots left", 1500); screwJamWait(1300)
            if (after.endless) { store.updateVaultBestScore(game, after.points); store.recordVaultLoss(game, if (after.points > best && best > 0) "A new best!" else "No spare slots left", "You cleared ${after.round - 1} boards for ${after.points} points.") }
            else store.recordVaultLoss(game, "No spare slots left", "Every spare slot was full and no free screw fitted a box. Take screws for the open boxes first.") } }
        if (round) scope.launch { screwJamWait(wait + 200); store.playClip("screw_win.wav", 0, .6f); shout("Board ${after.round} clear!", 1300); screwJamWait(900); val n = ScrewJamRules.nextRound(st); restart(n) }
    }

    fun tap(id: Int) {
        if (finished || ScrewJamRules.done(st)) return
        val out = ArrayList<ScrewJamHappening>(); val before = st; val after = ScrewJamRules.tap(st, id, out)
        if (after !== before) { history += before; if (history.size > 80) history.removeAt(0); st = after }
        view.hint = -1
        react(before, after, out)
    }
    fun undo() {
        if (finished || history.isEmpty() || view.busy) return
        val prev = history.removeAt(history.size - 1); val s = prev.copy(undos = st.undos + 1, hints = st.hints)
        st = s; view = ScrewJamView(s.screws.size, s.plates.size).also { it.reset(s) }; store.playClip("screw_undo.wav", 0, .5f)
    }
    fun hint() {
        if (finished || view.busy) return
        val h = ScrewJamRules.hint(st) ?: return
        st = st.copy(hints = st.hints + 1); view.hint = h; view.hintAt = view.time; store.playTap()
    }

    val left = st.at.count { it == 0 }; val free = st.cap - st.spare.size
    ArcadeTable(tall = .55f..0.66f, wide = .55f..0.72f,
        top = { m, wide -> if (endless) GoalCard(m, if (wide) "Board ${st.round}" else "Board ${st.round}  ·  Best ${max(best, st.points)}", "${st.points}", if (best > 0) min(1f, st.points / best.toFloat()) else null, "$free", if (free == 1) "slot free" else "slots free", low = free <= 1)
            else GoalCard(m, "Level $level", if (left == 1) "1 screw left" else "$left screws left", 1f - left / st.screws.size.toFloat(), "$free", if (free == 1) "slot free" else "slots free", low = free <= 1) },
        tools = { m, wide -> ToolGrid(m, wide,
            { ToolTile(it, Icons.Rounded.Undo, "Undo", ready = !finished && history.isNotEmpty()) { undo() } },
            { ToolTile(it, Icons.Rounded.Lightbulb, "Hint", ready = !finished) { hint() } },
            { ToolTile(it, Icons.Rounded.Replay, "New game") { store.playTap(); restart(if (endless) ScrewJamRules.new(1, true, kotlin.random.Random.nextInt(1, 1_000_000)) else ScrewJamRules.new(level, false, 0)) } },
            { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, true) }) }
    ) { _ ->
        val shape = RoundedCornerShape(28.dp)
        Box(Modifier.fillMaxSize().clip(shape).border(3.dp, Look.Cream, shape)
            .semantics { contentDescription = "Screw jam board. $left screws left, $free spare slots free. Open boxes want ${st.open.filter { it >= 0 }.joinToString(" and ") { ScrewJamNames[st.boxes[it] - 1] }}. Tap a screw to take it out." }
            .pointerInput(session) { awaitEachGesture {
                val d = awaitFirstDown(); d.consume()
                val u = min(size.width / ScrewJamLay.W, size.height / ScrewJamLay.H); val ox = (size.width - u * ScrewJamLay.W) / 2; val oy = (size.height - u * ScrewJamLay.H) / 2
                val gx = (d.position.x - ox) / u - ScrewJamLay.BOARD_X; val gy = (d.position.y - oy) / u - ScrewJamLay.BOARD_Y
                // The topmost screw under the finger, so a screw over another is the one taken.
                var pick = -1; var bestKey = -1f
                for (sc in st.screws) if (st.at[sc.id] == 0) { val dd = hypot(sc.x - gx, sc.y - gy); if (dd < .55f) { val key = st.plates[sc.plate].layer * 10f - dd; if (key > bestKey) { bestKey = key; pick = sc.id } } }
                if (pick >= 0) tap(pick)
            } }
        ) {
            Canvas(Modifier.fillMaxSize()) { frame; drawScrewJam(st, view, sprites, dark, store) }
            SparkLayer(sparks, Modifier.fillMaxSize())
        }
        Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
    }
}

/** A shower of washers and sparkles when the board is clear. */
private fun busyParty(v: ScrewJamView) {
    val r = v.dust.rng
    repeat(60) { v.dust.add(ScrewJamLay.W / 2 + (r.nextFloat() - .5f) * 6f, ScrewJamLay.BOARD_Y + 4f + r.nextFloat() * 4f, (r.nextFloat() - .5f) * 6f, -4f - r.nextFloat() * 6f, .08f + r.nextFloat() * .1f, 1.6f, ScrewJamInks[r.nextInt(6)], 9f, 0f, r.nextInt(2), (r.nextFloat() - .5f) * 600f) }
}

// ==================== DRAWING ====================

private fun DrawScope.drawScrewJam(s: ScrewJamState, v: ScrewJamView, sprites: MatchSprites, dark: Boolean, store: TopGamesStore) {
    val u = min(size.width / ScrewJamLay.W, size.height / ScrewJamLay.H); val ox = (size.width - u * ScrewJamLay.W) / 2; val oy = (size.height - u * ScrewJamLay.H) / 2; val t = v.time
    fun at(p: Offset) = Offset(ox + p.x * u, oy + p.y * u)
    drawScrewJamWorkshop(s, sprites, dark, u, ox, oy)
    // The plates, bottom layer first, each with its own screws, so upper plates lie over lower screws.
    val order = s.plates.sortedBy { it.layer }
    for (pl in order) {
        val fall = v.fallAt[pl.id]; if (fall < -50f) continue
        val left = s.screws.filter { it.plate == pl.id && s.at[it.id] == 0 }
        var dy = 0f; var ang = 0f; var sc = 1f; var alpha = 1f; var pivot = at(ScrewJamLay.board(pl.cx, pl.cy))
        if (fall >= 0f && t >= fall) { val k = t - fall; dy = 14f * k * k + 1.2f * k; ang = v.spin[pl.id] * (40f * k * k + 30f * k); sc = 1f - .12f * min(1f, k * 1.5f); alpha = (1f - (k - .7f) / .5f).coerceIn(0f, 1f); if (alpha <= 0f) { v.fallAt[pl.id] = -100f; continue } }
        else if (left.size == 1) { val k = (t - v.swingAt[pl.id]).coerceAtLeast(0f); val one = left[0]; pivot = at(ScrewJamLay.board(one.x, one.y)); ang = (1.4f + 5f * exp(-k * 1.6f)) * sin(k * 3.2f + pl.id) }
        val fl = t - v.flash[pl.id]
        translate(0f, dy * u) { rotate(ang, pivot) { scale(sc, sc, pivot) {
            drawScrewJamPlate(s, pl, u, ox, oy, dark, alpha, if (fl in 0f..0.6f) (1f - fl / .6f) else 0f)
            for (scw in s.screws) if (scw.plate == pl.id && s.at[scw.id] == 0) {
                val j = t - v.jiggle[scw.id]; val wob = if (j in 0f..0.35f) sin(j * 60f) * 18f * (1f - j / .35f) else 0f
                val p = at(ScrewJamLay.board(scw.x, scw.y))
                if (v.hint == scw.id && t - v.hintAt < 5f) { val pulse = .5f + .5f * sin((t - v.hintAt) * 7f); drawCircle(Color(0xFFFFF2A0), u * (.5f + .08f * pulse), p, alpha = .35f + .3f * pulse); drawCircle(Color(0xFFFFD23A), u * (.46f + .08f * pulse), p, style = Stroke(u * .06f)) }
                drawScrewJamHead(scw.colour, p, u * ScrewJamRules.HEAD, scw.id * 37f + wob, 1f, alpha)
            }
        } } }
    }
    // Boxes leaving, boxes in place, and the next boxes waiting.
    for (lv in v.leaving) { val k = t - lv.at; if (k > .75f) continue
        val lid = if (k < 0f) 0f else min(1f, k / .16f); val slide = if (k < .22f) 0f else screwJamEaseIn((k - .22f) / .5f)
        val c = Offset(ScrewJamLay.placeX(lv.place), ScrewJamLay.BOX_Y) + Offset(0f, -slide * 3.2f)
        val pop = if (k in 0.1f..0.3f) 1f + .08f * sin((k - .1f) / .2f * PI.toFloat()) else 1f
        drawScrewJamBox(lv.colour, at(c), u, lid, pop, (1f - slide * 1.2f).coerceIn(0f, 1f)) { hole -> lv.screws.forEach { id -> val f = v.fly[id]; if (lid < .5f && (f == null || t >= f.end)) drawScrewJamHead(lv.colour, at(ScrewJamLay.hole(lv.place, v.holeOf[id].coerceIn(0, 2)) + Offset(0f, -slide * 3.2f)), u * ScrewJamRules.HEAD * .92f, id * 37f, 1f, 1f) } }
        if (k in 0f..0.05f && lv.screws.isNotEmpty()) { repeat(10) { val a = it * .628f; v.dust.add(c.x, c.y - .4f, cos(a) * 3f, sin(a) * 3f - 2f, .07f, .5f, Color(0xFFFFE68A), 6f) }; store.playClip("screw_box.wav", 0, .6f) } }
    v.leaving.removeAll { t - it.at > .8f }
    for (p in 0 until 2) { val b = v.shown[p]; if (b < 0) continue; val k = t - v.arriveAt[p]; if (k < 0f) continue
        val slide = if (k < .4f) 1f - screwJamEase(k / .4f) else 0f; val c = Offset(ScrewJamLay.placeX(p) + slide * 6f, ScrewJamLay.BOX_Y)
        drawScrewJamBox(s.boxes[b], at(c), u, 0f, 1f + (if (k in .4f..0.6f) .05f * sin((k - .4f) / .2f * PI.toFloat()) else 0f), 1f) {} }
    // The next boxes, small, at the side of the shelf.
    for (i in 0 until 3) { val b = v.arrived + i; if (b >= s.boxes.size) break; val c = at(Offset(ScrewJamLay.W - .32f, .55f + i * .52f)); val ink = screwJamInk(s.boxes[b])
        drawRoundRect(Color.Black, c - Offset(u * .2f, u * .16f) + Offset(u * .03f, u * .05f), Size(u * .4f, u * .34f), CornerRadius(u * .08f), alpha = .25f)
        drawRoundRect(ink, c - Offset(u * .2f, u * .16f), Size(u * .4f, u * .34f), CornerRadius(u * .08f), alpha = 1f - i * .22f)
        drawScrewJamDrive(s.boxes[b], c, u * .09f, Color.White, 0f) }
    // Screws on the move, in the spare slots and in the boxes.
    for (scw in s.screws) { val id = scw.id; val a = s.at[id]; val f = v.fly[id]
        if (f != null && t >= f.end && !f.landed) { f.landed = true; store.playClip("screw_drop.wav", id % 5, .45f); val q = f.to; repeat(5) { val an = it * 1.26f; v.dust.add(q.x, q.y, cos(an) * 1.4f, sin(an) * 1.4f - .6f, .04f, .3f, Color.White, 3f) } }
        if (f != null && t < f.end) {
            if (t < f.start) { if (!f.twist) drawScrewJamLying(scw.colour, at(f.from), u, id); continue }
            val k = (t - f.start) / (f.end - f.start)
            if (f.twist && k < .33f) { val q = k / .33f; val lift = screwJamEase(q); drawScrewJamShaft(at(f.from), u, lift); drawScrewJamHead(scw.colour, at(f.from) - Offset(0f, u * .18f * lift), u * ScrewJamRules.HEAD * (1f + .3f * lift), id * 37f + q * 720f, 1f + .25f * lift, 1f)
                if (q > .9f && v.pos[id] != f.to) { v.pos[id] = f.to; repeat(4) { val an = it * 1.57f + .4f; v.dust.add(f.from.x, f.from.y, cos(an) * 1.5f, sin(an) * 1.5f, .05f, .35f, Color(0xFFDCC8A0), 2f) } } }
            else { val q = if (f.twist) (k - .33f) / .67f else k; val e = screwJamEase(q); val p = f.from + (f.to - f.from) * e - Offset(0f, sin(q * PI.toFloat()) * (if (f.twist) 1.4f else .8f)) - (if (f.twist) Offset(0f, .18f * (1f - e)) else Offset.Zero)
                drawScrewJamHead(scw.colour, at(p), u * ScrewJamRules.HEAD * (1.3f - .38f * e), id * 37f + 720f + q * 360f, 1.25f - .3f * e, 1f) }
            continue }
        if (a == 1) { val target = ScrewJamLay.slot(s.spare.indexOf(id), s.cap); v.pos[id] = v.pos[id] + (target - v.pos[id]) * .25f; val sh = t - v.trayShake; val wob = if (sh in 0f..0.5f) sin(sh * 50f) * .08f * (1f - sh / .5f) else 0f; drawScrewJamLying(scw.colour, at(v.pos[id] + Offset(wob, 0f)), u, id) }
        else if (a >= 10) { val p = a - 10; val k = t - v.arriveAt[p]; if (v.shown[p] < 0 || k < 0f) continue; val slide = if (k < .4f) 1f - screwJamEase(k / .4f) else 0f
            drawScrewJamHead(scw.colour, at(ScrewJamLay.hole(p, v.holeOf[id].coerceIn(0, 2)) + Offset(slide * 6f, 0f)), u * ScrewJamRules.HEAD * .92f, id * 37f, 1f, 1f) } }
    v.dust.each { m -> val p = at(Offset(m.x, m.y)); if (m.kind == 1) rotate(m.turn, p) { drawRect(m.color, p - Offset(m.r * u, m.r * u * .5f), Size(m.r * u * 2, m.r * u), alpha = 1f - m.k) } else drawCircle(m.color, m.r * u, p, alpha = 1f - m.k) }
}

private fun screwJamEase(k: Float) = k.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
private fun screwJamEaseIn(k: Float) = k.coerceIn(0f, 1f).let { it * it }

/** The workshop wall, the shelf for the boxes, the spare tray and the pegboard. Drawn once and kept. */
private fun DrawScope.drawScrewJamWorkshop(s: ScrewJamState, sprites: MatchSprites, dark: Boolean, u: Float, ox: Float, oy: Float) {
    val img = sprites.get("screwshop/$dark/${s.cap}/${(u * 10).toInt()}/${(ox * 10).toInt()}/${(oy * 10).toInt()}", size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1)) {
        fun at(x: Float, y: Float) = Offset(ox + x * u, oy + y * u)
        drawRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF1C2238), Color(0xFF141A2C)) else listOf(Color(0xFFBFE3F2), Color(0xFF93C9E0))))
        // Wall boards behind everything.
        for (i in 0..(size.width / (u * 1.2f)).toInt()) drawLine(Color.Black, Offset(i * u * 1.2f, 0f), Offset(i * u * 1.2f, size.height), u * .02f, alpha = .06f)
        // The shelf for the boxes.
        val shelf = at(0f, ScrewJamLay.BOX_Y + ScrewJamLay.BOX_H / 2 - .05f)
        drawRect(Color.Black, Offset(0f, shelf.y + u * .26f), Size(size.width, u * .14f), alpha = .18f)
        drawRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF6A4A34), Color(0xFF3E2A1E)) else listOf(Color(0xFFC98F55), Color(0xFF9A6434)), shelf.y, shelf.y + u * .28f), Offset(0f, shelf.y), Size(size.width, u * .28f))
        drawLine(Color.White, Offset(0f, shelf.y + u * .03f), Offset(size.width, shelf.y + u * .03f), u * .03f, alpha = .25f)
        // The spare tray: a steel strip with a hollow for each spare screw.
        val a = at(ScrewJamLay.W / 2 - (s.cap / 2f) * ScrewJamLay.TRAY_GAP - .1f, ScrewJamLay.TRAY_Y - .42f); val tw = (s.cap * ScrewJamLay.TRAY_GAP + .2f) * u
        drawRoundRect(Color.Black, a + Offset(u * .05f, u * .1f), Size(tw, u * .84f), CornerRadius(u * .42f), alpha = .22f)
        drawRoundRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF6C7488), Color(0xFF3C4254)) else listOf(Color(0xFFE6EBF2), Color(0xFF9AA4B4)), a.y, a.y + u * .84f), a, Size(tw, u * .84f), CornerRadius(u * .42f))
        drawRoundRect(Color.White, a + Offset(u * .2f, u * .07f), Size(tw - u * .4f, u * .1f), CornerRadius(u * .05f), alpha = .4f)
        for (i in 0 until s.cap) { val c = at(ScrewJamLay.slot(i, s.cap).x, ScrewJamLay.slot(i, s.cap).y)
            drawCircle(Brush.verticalGradient(listOf(Color(0xFF2A2E3A), Color(0xFF5A6070)), c.y - u * .3f, c.y + u * .3f), u * .3f, c)
            drawCircle(Color.White, u * .3f, c, style = Stroke(u * .025f), alpha = .25f) }
        // The pegboard.
        val b0 = at(ScrewJamLay.BOARD_X - .1f, ScrewJamLay.BOARD_Y - .1f); val bw = (ScrewJamRules.W + .2f) * u; val bh = (ScrewJamRules.H + .2f) * u
        drawRoundRect(Color.Black, b0 + Offset(u * .1f, u * .16f), Size(bw, bh), CornerRadius(u * .35f), alpha = .28f)
        drawRoundRect(Brush.linearGradient(if (dark) listOf(Color(0xFF5A4030), Color(0xFF3A2A20)) else listOf(Color(0xFFF2D3A2), Color(0xFFD9AE76)), b0, b0 + Offset(bw, bh)), b0, Size(bw, bh), CornerRadius(u * .35f))
        for (i in 0 until 34) { val y = b0.y + bh * scatter(i, 21); drawLine(if (dark) Color(0xFF2A1E16) else Color(0xFFB98A55), Offset(b0.x + u * .2f, y), Offset(b0.x + bw - u * .2f, y + u * (scatter(i, 22) - .5f) * .3f), u * .02f, alpha = .25f) }
        var gy = .5f; while (gy < ScrewJamRules.H) { var gx = .5f; while (gx < ScrewJamRules.W) { val c = at(ScrewJamLay.BOARD_X + gx, ScrewJamLay.BOARD_Y + gy); drawCircle(Color.Black, u * .07f, c, alpha = if (dark) .35f else .18f); drawCircle(Color.White, u * .07f, c + Offset(0f, u * .02f), alpha = .12f, style = Stroke(u * .015f)); gx += 1f }; gy += 1f }
        drawRoundRect(Color.White, b0, Size(bw, bh), CornerRadius(u * .35f), style = Stroke(u * .05f), alpha = .3f)
        for (c in listOf(b0 + Offset(u * .25f, u * .25f), b0 + Offset(bw - u * .25f, u * .25f), b0 + Offset(u * .25f, bh - u * .25f), b0 + Offset(bw - u * .25f, bh - u * .25f))) { drawCircle(Color(0xFF9AA0AA), u * .11f, c); drawLine(Color(0xFF4A4E58), c - Offset(u * .07f, 0f), c + Offset(u * .07f, 0f), u * .03f) }
    }
    drawImage(img)
}

/** One see-through plate with its drilled holes; [flash] glows its edge when it stopped a screw. */
private fun DrawScope.drawScrewJamPlate(s: ScrewJamState, pl: ScrewJamPlate, u: Float, ox: Float, oy: Float, dark: Boolean, alpha: Float, flash: Float) {
    val tl = Offset(ox + (ScrewJamLay.BOARD_X + pl.x) * u, oy + (ScrewJamLay.BOARD_Y + pl.y) * u); val sz = Size(pl.w * u, pl.h * u); val tint = (if (dark) ScrewJamTintsDark else ScrewJamTints)[pl.tint % 4]
    val r = if (pl.round) sz.width / 2 else u * .42f
    val path = Path().apply { if (pl.round) addOval(androidx.compose.ui.geometry.Rect(tl, sz)) else addRoundRect(androidx.compose.ui.geometry.RoundRect(tl.x, tl.y, tl.x + sz.width, tl.y + sz.height, CornerRadius(r))) }
    translate(u * .1f, u * .16f) { drawPath(path, Color.Black, alpha = .2f * alpha) }
    drawPath(path, Brush.linearGradient(listOf(lerp(tint, Color.White, .35f), tint, lerp(tint, Color.Black, .12f)), tl, tl + Offset(sz.width, sz.height)), alpha = .72f * alpha)
    // A bright edge and a long shine across the top.
    drawPath(path, lerp(tint, Color.White, .6f), style = Stroke(u * .07f), alpha = .95f * alpha)
    drawPath(path, lerp(tint, Color.Black, .35f), style = Stroke(u * .025f), alpha = .6f * alpha)
    if (!pl.round) drawLine(Color.White, tl + Offset(r, u * .14f), tl + Offset(sz.width - r, u * .14f), u * .06f, StrokeCap.Round, alpha = .55f * alpha)
    else drawArc(Color.White, 200f, 80f, false, tl + Offset(u * .14f, u * .14f), Size(sz.width - u * .28f, sz.height - u * .28f), style = Stroke(u * .06f, cap = StrokeCap.Round), alpha = .55f * alpha)
    // Holes for every screw this plate ever had.
    for (sc in s.screws) if (sc.plate == pl.id) { val c = Offset(ox + (ScrewJamLay.BOARD_X + sc.x) * u, oy + (ScrewJamLay.BOARD_Y + sc.y) * u)
        drawCircle(lerp(tint, Color.Black, .45f), u * .3f, c, alpha = .55f * alpha); drawCircle(Color.White, u * .3f, c, style = Stroke(u * .03f), alpha = .4f * alpha) }
    if (flash > 0f) drawPath(path, Color(0xFFFF5A5A), style = Stroke(u * .1f), alpha = flash * alpha)
}

/** A screw head seen from above: domed metal in its colour, with its own drive shape so colours never rely on colour alone. */
private fun DrawScope.drawScrewJamHead(colour: Int, c: Offset, r: Float, turn: Float, lift: Float, alpha: Float) {
    val ink = screwJamInk(colour)
    drawCircle(Color.Black, r * 1.02f, c + Offset(r * .18f * lift, r * .3f * lift), alpha = .32f * alpha)
    drawCircle(SafeBrush.radialGradient(listOf(lerp(ink, Color.White, .55f), ink, lerp(ink, Color.Black, .35f)), c - Offset(r * .35f, r * .4f), r * 1.5f), r, c, alpha = alpha)
    drawCircle(lerp(ink, Color.Black, .45f), r, c, style = Stroke(r * .1f), alpha = alpha)
    drawScrewJamDrive(colour, c, r * .55f, lerp(ink, Color.Black, .55f), turn, alpha)
    drawCircle(Color.White, r * .22f, c - Offset(r * .42f, r * .45f), alpha = .6f * alpha)
}

/** The thread of a screw coming out of its hole. */
private fun DrawScope.drawScrewJamShaft(c: Offset, u: Float, lift: Float) {
    if (lift <= .05f) return
    val top = c - Offset(0f, u * .18f * lift); drawRect(Brush.horizontalGradient(listOf(Color(0xFF8A8F99), Color(0xFFE2E6EC), Color(0xFF7A7F88)), c.x - u * .08f, c.x + u * .08f), Offset(c.x - u * .08f, top.y), Size(u * .16f, c.y - top.y + u * .05f))
    var y = top.y + u * .05f; while (y < c.y) { drawLine(Color(0xFF5A5F68), Offset(c.x - u * .08f, y), Offset(c.x + u * .08f, y + u * .03f), u * .015f); y += u * .05f }
}

/** A screw lying in the spare tray on its side. */
private fun DrawScope.drawScrewJamLying(colour: Int, c: Offset, u: Float, id: Int) {
    val ink = screwJamInk(colour); val a = -22f + (id % 3) * 14f
    rotate(a, c) {
        drawRect(Brush.verticalGradient(listOf(Color(0xFFE2E6EC), Color(0xFF7A7F88)), c.y - u * .07f, c.y + u * .07f), Offset(c.x - u * .05f, c.y - u * .07f), Size(u * .36f, u * .14f))
        var x = c.x; while (x < c.x + u * .3f) { drawLine(Color(0xFF5A5F68), Offset(x, c.y - u * .07f), Offset(x + u * .03f, c.y + u * .07f), u * .015f); x += u * .05f }
        drawRoundRect(Brush.verticalGradient(listOf(lerp(ink, Color.White, .45f), ink, lerp(ink, Color.Black, .35f)), c.y - u * .2f, c.y + u * .2f), Offset(c.x - u * .2f, c.y - u * .21f), Size(u * .16f, u * .42f), CornerRadius(u * .06f))
    }
}

/** The drive shape cut into a screw head: a cross, a square, a triangle, a star, a hexagon or a single slot. */
private fun DrawScope.drawScrewJamDrive(colour: Int, c: Offset, s: Float, ink: Color, turn: Float, alpha: Float = 1f) {
    if (s <= 0f) return
    rotate(turn, c) {
        val p = Path()
        when (colour) {
            1 -> { drawLine(ink, c - Offset(s, 0f), c + Offset(s, 0f), s * .38f, StrokeCap.Round, alpha = alpha); drawLine(ink, c - Offset(0f, s), c + Offset(0f, s), s * .38f, StrokeCap.Round, alpha = alpha) }
            2 -> drawRect(ink, c - Offset(s * .6f, s * .6f), Size(s * 1.2f, s * 1.2f), alpha = alpha)
            3 -> { p.moveTo(c.x, c.y - s * .85f); p.lineTo(c.x + s * .8f, c.y + s * .55f); p.lineTo(c.x - s * .8f, c.y + s * .55f); p.close(); drawPath(p, ink, alpha = alpha) }
            4 -> { for (k in 0 until 12) { val a = k * PI.toFloat() / 6; val rr = if (k % 2 == 0) s else s * .5f; val q = c + Offset(cos(a), sin(a)) * rr; if (k == 0) p.moveTo(q.x, q.y) else p.lineTo(q.x, q.y) }; p.close(); drawPath(p, ink, alpha = alpha) }
            5 -> { for (k in 0 until 6) { val a = k * PI.toFloat() / 3; val q = c + Offset(cos(a), sin(a)) * (s * .75f); if (k == 0) p.moveTo(q.x, q.y) else p.lineTo(q.x, q.y) }; p.close(); drawPath(p, ink, alpha = alpha) }
            else -> drawLine(ink, c - Offset(s, 0f), c + Offset(s, 0f), s * .42f, StrokeCap.Round, alpha = alpha)
        }
    }
}

/** A toolbox in a screw colour with three holes in its lid; [lid] 0 open to 1 shut. */
private fun DrawScope.drawScrewJamBox(colour: Int, c: Offset, u: Float, lid: Float, pop: Float, alpha: Float, inside: DrawScope.(Int) -> Unit) {
    if (alpha <= 0f) return
    val ink = screwJamInk(colour); val w = ScrewJamLay.BOX_W * u; val h = ScrewJamLay.BOX_H * u
    scale(pop, pop, c) {
        val tl = c - Offset(w / 2, h / 2)
        drawRoundRect(Color.Black, tl + Offset(u * .06f, u * .12f), Size(w, h), CornerRadius(u * .22f), alpha = .25f * alpha)
        // Handle.
        drawArc(lerp(ink, Color.Black, .4f), 180f, 180f, false, Offset(c.x - u * .55f, tl.y - u * .32f), Size(u * 1.1f, u * .7f), style = Stroke(u * .14f, cap = StrokeCap.Round), alpha = alpha)
        // Body and front.
        drawRoundRect(Brush.verticalGradient(listOf(lerp(ink, Color.White, .2f), ink, lerp(ink, Color.Black, .28f)), tl.y, tl.y + h), tl, Size(w, h), CornerRadius(u * .22f), alpha = alpha)
        drawRoundRect(lerp(ink, Color.Black, .4f), tl, Size(w, h), CornerRadius(u * .22f), style = Stroke(u * .05f), alpha = alpha)
        // The top tray with its three holes.
        val top = Offset(tl.x + u * .14f, tl.y + u * .14f); val tw = w - u * .28f; val th = u * .78f
        drawRoundRect(lerp(ink, Color.Black, .5f), top, Size(tw, th), CornerRadius(u * .16f), alpha = alpha)
        for (k in 0 until 3) { val hc = Offset(c.x + (k - 1) * .82f * u, c.y - .26f * u); drawCircle(Color(0xFF1A1A22), u * .27f, hc, alpha = alpha); drawCircle(Color.White, u * .27f, hc, style = Stroke(u * .03f), alpha = .3f * alpha) }
        inside(0)
        if (lid > 0f) { val lh = th * lid; drawRoundRect(Brush.verticalGradient(listOf(lerp(ink, Color.White, .35f), ink), top.y, top.y + lh), top, Size(tw, lh), CornerRadius(u * .16f), alpha = alpha)
            drawLine(Color.White, top + Offset(u * .2f, u * .08f), top + Offset(tw - u * .2f, u * .08f), u * .05f, StrokeCap.Round, alpha = .45f * alpha * lid) }
        // Label with the drive shape.
        val lc = Offset(c.x, tl.y + h - u * .32f)
        drawRoundRect(Color.White, lc - Offset(u * .5f, u * .18f), Size(u * 1f, u * .36f), CornerRadius(u * .18f), alpha = .92f * alpha)
        drawScrewJamDrive(colour, lc, u * .12f, lerp(ink, Color.Black, .2f), 0f, alpha)
        drawLine(Color.White, tl + Offset(u * .3f, u * .06f), tl + Offset(w - u * .3f, u * .06f), u * .04f, StrokeCap.Round, alpha = .4f * alpha)
    }
}

// ==================== COVER AND GUIDE ====================

internal val ScrewJamCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    val u = min(size.width / 8.6f, size.height / 7f); val ox = (size.width - u * 8.6f) / 2; val oy = (size.height - u * 7f) / 2
    drawRect(Brush.verticalGradient(listOf(Color(0xFFF2D3A2), Color(0xFFD9AE76))))
    val plates = listOf(ScrewJamPlate(0, 1, .8f, 2.6f, 5.4f, 1.3f, false, 0), ScrewJamPlate(1, 2, 3.4f, 1.0f, 2.8f, 2.8f, true, 1), ScrewJamPlate(2, 3, 1.4f, 3.6f, 3.2f, 2.2f, false, 2))
    val screws = listOf(ScrewJamScrew(0, 0, 1.3f, 3.25f, 1), ScrewJamScrew(1, 0, 5.7f, 3.25f, 2), ScrewJamScrew(2, 1, 4.1f, 2.4f, 4), ScrewJamScrew(3, 1, 5.5f, 2.4f, 3), ScrewJamScrew(4, 2, 1.9f, 4.1f, 2), ScrewJamScrew(5, 2, 4.1f, 5.3f, 1))
    val s = ScrewJamState(plates = plates, screws = screws, at = List(6) { 0 })
    for (pl in plates) { drawScrewJamPlate(s, pl, u, ox - ScrewJamLay.BOARD_X * u, oy - ScrewJamLay.BOARD_Y * u, false, 1f, 0f)
        for (sc in screws) if (sc.plate == pl.id) drawScrewJamHead(sc.colour, Offset(ox + sc.x * u, oy + sc.y * u), u * .3f, sc.id * 40f, 1f, 1f) }
    drawScrewJamBox(1, Offset(ox + 6.9f * u, oy + 5.6f * u), u * .8f, 0f, 1f, 1f) {}
}

private fun DrawScope.screwJamDemo(): Float { val u = min(size.width / 6.5f, size.height / 5.5f); drawRect(Brush.verticalGradient(if (Look.dark) listOf(Color(0xFF5A4030), Color(0xFF3A2A20)) else listOf(Color(0xFFF2D3A2), Color(0xFFD9AE76)))); return u }

internal val ScrewJamGuide = listOf(
    GuidePage("Tap a screw", "Tap a screw with no plate over it. It spins out and goes to the box of its colour.", 3f) { t, _ ->
        val u = screwJamDemo(); val k = ((t - .7f) / .9f).coerceIn(0f, 1f); val e = screwJamEase(k)
        val box = Offset(size.width / 2 + u * 1.6f, size.height * .25f); drawScrewJamBox(2, box, u * .8f, 0f, 1f, 1f) {}
        val s = ScrewJamState(plates = listOf(ScrewJamPlate(0, 1, 0f, 0f, 4f, 1.2f, false, 0)), screws = listOf(ScrewJamScrew(0, 0, .5f, .6f, 2), ScrewJamScrew(1, 0, 3.5f, .6f, 3)), at = listOf(0, 0))
        val ox = size.width / 2 - u * 2f - ScrewJamLay.BOARD_X * u; val oy = size.height * .62f - ScrewJamLay.BOARD_Y * u
        drawScrewJamPlate(s, s.plates[0], u, ox, oy, Look.dark, 1f, 0f)
        val from = Offset(size.width / 2 - u * 1.5f, size.height * .62f + u * .6f); val to = box + Offset(-u * .66f, -u * .2f)
        drawScrewJamHead(3, Offset(size.width / 2 + u * 1.5f, size.height * .62f + u * .6f), u * .26f, 20f, 1f, 1f)
        val p = from + (to - from) * e - Offset(0f, sin(k * PI.toFloat()) * u * 1.2f); drawScrewJamHead(2, p, u * .26f * (1f + .3f * sin(k * PI.toFloat())), t * 400f, 1f, 1f)
        if (t < .8f) drawFinger(from + Offset(u * .1f, u * .1f), u * 1.1f, 1f, t > .45f)
    },
    GuidePage("Top plates first", "A screw under another plate cannot come out yet. Free the plate above it first.", 3f) { t, _ ->
        val u = screwJamDemo(); val ox = size.width / 2 - u * 2f - ScrewJamLay.BOARD_X * u; val oy = size.height * .35f - ScrewJamLay.BOARD_Y * u
        val plates = listOf(ScrewJamPlate(0, 1, 0f, .8f, 4f, 1.2f, false, 1), ScrewJamPlate(1, 2, 2.6f, 0f, 1.2f, 3.4f, false, 0))
        val s = ScrewJamState(plates = plates, screws = listOf(ScrewJamScrew(0, 0, .5f, 1.4f, 1), ScrewJamScrew(1, 0, 3.2f, 1.4f, 4), ScrewJamScrew(2, 1, 3.2f, .5f, 2), ScrewJamScrew(3, 1, 3.2f, 2.9f, 2)), at = List(4) { 0 })
        val k = t % 1.5f; val flash = if (k in .3f..0.9f) 1f - (k - .3f) / .6f else 0f
        drawScrewJamPlate(s, plates[0], u, ox, oy, Look.dark, 1f, 0f); for (sc in s.screws.take(2)) drawScrewJamHead(sc.colour, Offset(ox + (ScrewJamLay.BOARD_X + sc.x) * u, oy + (ScrewJamLay.BOARD_Y + sc.y) * u), u * .26f, (if (sc.id == 1 && k in .3f..0.6f) sin(k * 60f) * 15f else 0f), 1f, 1f)
        drawScrewJamPlate(s, plates[1], u, ox, oy, Look.dark, 1f, flash); for (sc in s.screws.drop(2)) drawScrewJamHead(sc.colour, Offset(ox + (ScrewJamLay.BOARD_X + sc.x) * u, oy + (ScrewJamLay.BOARD_Y + sc.y) * u), u * .26f, 0f, 1f, 1f)
        if (k < .5f) drawFinger(Offset(ox + (ScrewJamLay.BOARD_X + 3.3f) * u, oy + (ScrewJamLay.BOARD_Y + 1.5f) * u), u * 1.1f, 1f, k > .25f)
    },
    GuidePage("Plates fall away", "Take every screw from a plate and it drops off the board, freeing what lay under it.", 3f) { t, _ ->
        val u = screwJamDemo(); val k = ((t - .6f) / 1.2f).coerceIn(0f, 1f); val ox = size.width / 2 - u * 2f - ScrewJamLay.BOARD_X * u; val oy = size.height * .3f - ScrewJamLay.BOARD_Y * u
        val pl = ScrewJamPlate(0, 1, 0f, 0f, 4f, 1.2f, false, 2); val s = ScrewJamState(plates = listOf(pl), screws = listOf(ScrewJamScrew(0, 0, .5f, .6f, 5)), at = listOf(if (k > 0f) 1 else 0))
        translate(0f, k * k * size.height * .7f) { rotate(k * 50f, Offset(size.width / 2, size.height * .3f)) { drawScrewJamPlate(s, pl, u, ox, oy, Look.dark, 1f - k * .6f, 0f) } }
        if (k <= 0f) drawScrewJamHead(5, Offset(ox + (ScrewJamLay.BOARD_X + .5f) * u, oy + (ScrewJamLay.BOARD_Y + .6f) * u), u * .26f, 0f, 1f, 1f)
    },
    GuidePage("Mind the spare slots", "A screw no open box wants waits in a spare slot. Fill every slot with nowhere to go and the level is lost. Undo and Hint can help.", 3f) { t, _ ->
        val u = screwJamDemo(); val n = min(5, (t / .5f).toInt() + 1)
        for (i in 0 until 5) { val c = Offset(size.width / 2 + (i - 2) * u * .95f, size.height / 2); drawCircle(Color(0xFF2A2E3A), u * .32f, c); if (i < n) drawScrewJamLying(1 + (i * 2) % 6, c, u, i) }
        if (n == 5) drawRoundRect(Color(0xFFFF5A5A), Offset(size.width / 2 - u * 2.5f, size.height / 2 - u * .45f), Size(u * 5f, u * .9f), CornerRadius(u * .45f), style = Stroke(u * .08f), alpha = .5f + .5f * sin(t * 8f))
    }
)

/** Waits on the screen's own frames, so it keeps pace with drawing. */
private suspend fun screwJamWait(ms: Long) { val t0 = withFrameMillis { it }; while (withFrameMillis { it } - t0 < ms) Unit }
