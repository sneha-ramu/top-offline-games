package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.dp
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.currentEpochDay
import com.topgames.core.games.NutMove
import com.topgames.core.games.NutSort
import com.topgames.core.games.NutSortState
import com.topgames.ui.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

// ==================== LOOK ====================

/** Anodised metal colours, each with its own stamped mark so no colour is told by colour alone. */
private val NutInks = listOf(
    Color(0xFFE5484D), Color(0xFFF2892B), Color(0xFFF2C21B), Color(0xFF3DB35A), Color(0xFF17AFA4),
    Color(0xFF3B7DF0), Color(0xFF8A5CF0), Color(0xFFE94A9A), Color(0xFFB27A42), Color(0xFFC9D2DD)
)
private val NutNames = listOf("red", "orange", "yellow", "green", "teal", "blue", "violet", "pink", "bronze", "silver")
private const val NUT_H = .36f
private const val NUT_TILT = .26f

/** Where the bolts stand: one or two rows, whatever makes the nuts largest. */
private class NutLayout(val size: Size, val n: Int, val cap: Int) {
    val w: Float; val rows: Int; private val spots: List<Offset>; val planks: List<Triple<Float, Float, Float>>
    val h get() = w * NUT_H
    val rod get() = cap * h + w * .52f
    private val band get() = rod + w * (.30f + .14f) + h * 1.15f + w * .30f
    init {
        fun across(r: Int) = (n + r - 1) / r
        fun bandOf(wv: Float) = cap * wv * NUT_H + wv * .52f + wv * .44f + wv * NUT_H * 1.15f + wv * .30f
        fun fit(r: Int): Float { val c = across(r); val wv = min(size.width / (c * GAP + .25f), size.height / (r * (bandOf(1f)) + .35f)); return min(wv, min(size.width, size.height) * .21f) }
        rows = (1..3).maxBy { fit(it) * if (it == 1) 1.04f else 1f }; w = fit(rows)
        val total = rows * band; val top = (size.height - total) / 2; val list = ArrayList<Offset>(); val pl = ArrayList<Triple<Float, Float, Float>>(); var left = n
        for (r in 0 until rows) { val c = min(across(rows), (left + (rows - r) - 1) / (rows - r)); left -= c; val x0 = (size.width - c * GAP * w) / 2; val base = top + (r + 1) * band - w * .30f
            for (i in 0 until c) list += Offset(x0 + (i + .5f) * GAP * w, base); pl += Triple(x0 - w * .10f, x0 + c * GAP * w + w * .10f, base) }
        spots = list; planks = pl
    }
    fun base(i: Int) = spots[i.coerceIn(spots.indices)]
    /** The bottom middle of the [k]-th nut on bolt [i]. */
    fun slot(i: Int, k: Int) = base(i) - Offset(0f, w * .14f + k * h)
    fun tip(i: Int) = base(i).y - w * .14f - rod
    /** Where a lifted nut hangs, [j] counted from the lowest one lifted. */
    fun hover(i: Int, j: Int) = Offset(base(i).x, tip(i) - w * .16f - j * h)
    fun hit(p: Offset): Int? = spots.indices.filter { abs(p.x - spots[it].x) < w * GAP / 2 && p.y in tip(it) - h * 2.2f - w * .3f..spots[it].y + w * .45f }.minByOrNull { abs(p.x - spots[it].x) }
    companion object { const val GAP = 1.36f }
}

private fun nutRest(b: Int, k: Int) = ((b * 37 + k * 23 + 11) % 60) * (PI.toFloat() / 180f)

/** A nut that is on its way: up the thread, across, and spun down onto its new bolt. */
private class NutFlight(val colour: Int, val from: Int, val fromSlot: Int, val j: Int, val to: Int, val toSlot: Int, val lifted: Boolean, val startSpin: Float, val wait: Float) {
    var t = -wait; var landed = false
    val rise = if (lifted) 0f else .20f; val travel = .30f; val down = .34f; val long = rise + travel + down
}

private class NutBoltView { var shake = 0f; var cap = 0f; var capV = 0f; var capped = false; var glow = 0f; var glowTo = 0f; var shine = -1f; var squash = 0f }

@Composable
internal fun NutSortGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { NutSortBoard(game, state, store, endless) }
}

@Composable
private fun NutSortBoard(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val dark = Look.dark
    val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<NutSortState>(store, game.id, session) { it.isUsable && it.endless == endless && (endless || it.level == level) }
    var now by remember(session) { mutableStateOf(saved ?: NutSort.new(level, if (state.dailyModeActive) currentEpochDay().toInt() else Random.nextInt(1, 1_000_000), endless)) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }
    val views = remember(session) { ArrayList(now.bolts.map { b -> NutBoltView().also { v -> if (NutSort.full(b, now.cap)) { v.capped = true; v.cap = 1f } } }) }
    val flights = remember(session) { ArrayList<NutFlight>() }
    var lifted by remember(session) { mutableIntStateOf(-1) }; var liftN by remember(session) { mutableIntStateOf(0) }; var liftK by remember(session) { mutableFloatStateOf(0f) }; var liftV by remember { mutableFloatStateOf(0f) }
    var hintTo by remember(session) { mutableIntStateOf(-1) }
    var tick by remember(session) { mutableLongStateOf(0L) }; var enter by remember(session) { mutableFloatStateOf(if (saved == null) 0f else 1f) }; var leave by remember(session) { mutableStateOf(false) }
    var area by remember(session) { mutableStateOf(Size.Zero) }; var cheer by remember(session) { mutableStateOf<String?>(null) }; var cheering by remember(session) { mutableStateOf<Job?>(null) }
    var touched by remember(session) { mutableStateOf(false) }; var puzzleKey by remember(session) { mutableIntStateOf(0) }
    val lay = remember(area, now.bolts.size, now.cap) { if (area.width > 0f) NutLayout(area, now.bolts.size, now.cap) else null }
    fun shout(text: String) { cheering?.cancel(); cheering = scope.launch { cheer = text; delay(1100); cheer = null } }
    fun clearHint() { if (hintTo >= 0) views.getOrNull(hintTo)?.glowTo = 0f; if (lifted >= 0) views.getOrNull(lifted)?.glowTo = 0f; hintTo = -1 }

    fun settle() {
        if (finished || leave || flights.isNotEmpty()) return
        if (!NutSort.won(now)) { if (!NutSort.canGoOn(now)) store.showToast(if (now.extra > 0) "No nut can move. Undo, or add a bolt." else "No nut can move. Undo a few moves."); return }
        val l = lay
        if (endless) { leave = true; val gain = NutSort.points(now); val total = now.score + gain; store.updateVaultBestScore(game, total)
            scope.launch {
                shout("Puzzle ${now.solved + 1} done!"); if (l != null) sparks.say("+$gain", Offset(area.width / 2, area.height * .32f), Color(0xFFFFD45E), big = true)
                for (i in now.bolts.indices) if (now.bolts[i].isNotEmpty()) { views[i].shine = 0f; delay(45) }
                delay(1100); val next = NutSort.new(1, Random.nextInt(1, 1_000_000), true, now.solved + 1, total).copy(hints = min(5, now.hints + 1))
                now = next; views.clear(); next.bolts.forEach { views += NutBoltView() }; enter = 0f; leave = false; puzzleKey++; touched = false; store.playClip("tube_set.wav", 2, .5f)
            }
        } else { finished = true
            scope.launch {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                for (i in now.bolts.indices) if (now.bolts[i].isNotEmpty()) { views[i].shine = 0f; l?.let { sparks.burst(Offset(it.base(i).x, it.tip(i)), NutInks[now.bolts[i][0]], it.w, 10, 1.2f) }; delay(70) }
                delay(700); store.recordVaultWin(game, NutSort.points(now), "All sorted!", NutSort.stars(now))
            }
        }
    }

    /** Lands every nut still in the air at once, so a new touch never meets a half-finished picture. */
    fun land(f: NutFlight) {
        if (f.landed) return; f.landed = true
        val v = views.getOrNull(f.to) ?: return; v.squash = 1f
        val b = now.bolts.getOrNull(f.to) ?: return
        if (flights.none { it !== f && it.to == f.to && !it.landed } && NutSort.full(b, now.cap) && !v.capped) {
            v.capped = true; v.capV = 0f; v.shine = 0f
            lay?.let { l -> val c = Offset(l.base(f.to).x, l.tip(f.to)); sparks.burst(c, NutInks[f.colour], l.w, 18, 1.4f); sparks.burst(c, Color(0xFFFFF1B0), l.w, 10, 1f) }
            store.playClip("tube_full.wav", now.bolts.count { NutSort.full(it, now.cap) } - 1, .7f); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        } else if (f.j == 0) { store.playClip("cradle_steel_${1 + (f.to + f.toSlot) % 3}.wav", f.toSlot, .45f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
    }
    // A tap can land the last nut early. Run the same win check as the frame loop
    // before Undo, Hint or another tap can modify a completed puzzle.
    fun snap(): Boolean {
        flights.forEach { land(it) }
        flights.clear()
        if (NutSort.won(now)) settle()
        return !finished && !leave
    }

    LaunchedEffect(session) {
        var last = withFrameNanos { it }
        while (true) withFrameNanos { time ->
            val dt = ((time - last) / 1e9f).coerceIn(0f, .034f); last = time
            if (enter < 1f) { val was = enter; enter = (enter + dt / 1.05f).coerceAtMost(1f); if (was < .3f && enter >= .3f) store.playClip("cradle_steel_2.wav", 3, .3f) }
            liftV += (((if (lifted >= 0) 1f else 0f) - liftK) * 360f - liftV * 24f) * dt; liftK += liftV * dt
            for (v in views) { v.shake = max(0f, v.shake - dt * 3f); v.glow += (v.glowTo - v.glow) * min(1f, dt * 8f); v.squash = max(0f, v.squash - dt * 5f)
                if (v.shine >= 0f) { v.shine += dt / .7f; if (v.shine > 1f) v.shine = -1f }
                v.capV += (((if (v.capped) 1f else 0f) - v.cap) * 300f - v.capV * 16f) * dt; v.cap = (v.cap + v.capV * dt).coerceIn(-.2f, 1.3f) }
            var landedAny = false
            for (f in flights) { f.t += dt; if (!f.landed && f.t >= f.long) { land(f); landedAny = true } }
            if (flights.isNotEmpty() && flights.all { it.landed }) { flights.clear(); settle() } else if (landedAny) flights.removeAll { it.landed && flights.filter { o -> o.to == it.to }.all { o -> o.landed } }
            tick = time
        }
    }
    LaunchedEffect(session) { delay(1300); settle() }

    fun drop(to: Int) {
        val from = lifted; val n = NutSort.fits(now.bolts, now.cap, from, to); val next = NutSort.move(now, from, to) ?: return
        val colour = now.bolts[from].last(); val have = now.bolts[to].size; val spin = liftK * 2.6f + (tick / 1e9f) * 1.6f
        for (j in 0 until n) flights += NutFlight(colour, from, -1, j, to, have + j, true, spin, j * .03f)
        // Anything of that colour that did not fit stays lifted? No: it screws back down at once.
        clearHint(); now = next; lifted = -1; liftN = 0; store.playClip("nut_whirr.wav", Random.nextInt(3), .5f)
    }
    fun tap(i: Int) {
        if (finished || leave || enter < .6f) return
        touched = true
        if (flights.any { it.to == i || it.from == i } && !snap()) return
        val b = now.bolts[i]
        if (lifted < 0) {
            if (b.isEmpty() || NutSort.full(b, now.cap)) { views[i].shake = 1f; store.playClip("cradle_steel_1.wav", -6, .25f); return }
            lifted = i; liftN = NutSort.run(b); store.playClip("nut_whirr.wav", 0, .55f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        } else if (lifted == i) { clearHint(); lifted = -1; liftN = 0; store.playClip("nut_whirr.wav", -3, .45f) }
        else if (NutSort.fits(now.bolts, now.cap, lifted, i) > 0) drop(i)
        else if (b.isNotEmpty() && !NutSort.full(b, now.cap)) { clearHint(); lifted = i; liftN = NutSort.run(b); store.playClip("nut_whirr.wav", 1, .5f) }
        else { views[i].shake = 1f; store.playClip("cradle_steel_1.wav", -6, .3f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
    }
    val tapNow by rememberUpdatedState(::tap)

    fun undo() {
        if (finished || leave || !snap()) return; clearHint(); if (lifted >= 0) { lifted = -1; liftN = 0 }
        val m = now.past.lastOrNull() ?: return; val back = NutSort.undo(now) ?: return; val colour = now.bolts[m.to].last(); val have = now.bolts[m.from].size; val top = now.bolts[m.to].size
        if (views[m.to].capped) { views[m.to].capped = false }
        for (j in 0 until m.count) flights += NutFlight(colour, m.to, top - m.count + j, j, m.from, have + j, false, nutRest(m.to, top - m.count + j), 0f)
        now = back; store.playClip("nut_whirr.wav", -2, .45f)
    }

    MatchTable(
        slim = .66f, stout = 1.0f, wide = 1.45f,
        top = { m, _ -> val done = now.bolts.count { NutSort.full(it, now.cap) }
            if (endless) GoalCard(m, "Endless  ·  Puzzle ${now.solved + 1}  ·  $done of ${now.colours} bolts", "${grouped(now.score)} points", done / now.colours.toFloat(), grouped(max(store.statsFor(game).bestScore, now.score)), "best")
            else GoalCard(m, "Level $level  ·  One colour per bolt", "$done of ${now.colours} bolts done", done / now.colours.toFloat(), "${now.moves}", if (now.moves == 1) "move" else "moves") },
        tools = { m, wide ->
            ToolGrid(m, wide,
                { ToolTile(it, Icons.AutoMirrored.Rounded.Undo, "Undo", ready = now.past.isNotEmpty() && !finished && !leave) { undo() } },
                { ToolTile(it, Icons.Rounded.Lightbulb, "Hint", now.hints, ready = !finished && !leave) {
                    if (!snap()) return@ToolTile
                    val h = NutSort.hint(now)
                    if (h == null) store.showToast(if (now.past.isNotEmpty()) "This way cannot be finished. Undo a few moves." else "Add a bolt to make room.")
                    else { clearHint(); now = now.copy(hints = now.hints - 1, helps = now.helps + 1); lifted = h.from; liftN = NutSort.run(now.bolts[h.from]); hintTo = h.to; views[h.to].glowTo = 1f; views[h.from].glowTo = 1f; store.playClip("bead_note.wav", 4, .6f) } } },
                { ToolTile(it, Icons.Rounded.AddCircle, "Add bolt", now.extra, ready = !finished && !leave) { if (!snap()) return@ToolTile; NutSort.addBolt(now)?.let { n -> now = n; views += NutBoltView(); store.playClip("cradle_steel_3.wav", -4, .5f); shout("A spare bolt") } } },
                { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !finished && !leave && !NutSort.won(now)) })
        }
    ) { _ ->
        Box(Modifier.fillMaxSize()) {
            Canvas(Modifier.fillMaxSize().onSizeChanged { area = Size(it.width.toFloat(), it.height.toFloat()) }
                .semantics {
                    customActions = now.bolts.mapIndexedNotNull { i, bolt ->
                        val action = when {
                            finished || leave -> null
                            i == lifted -> "Put nuts back"
                            lifted >= 0 && NutSort.fits(now.bolts, now.cap, lifted, i) > 0 -> "Move to bolt ${i + 1}"
                            bolt.isNotEmpty() && !NutSort.full(bolt, now.cap) -> "Lift ${NutNames[bolt.last()]} from bolt ${i + 1}"
                            else -> null
                        }
                        action?.let { CustomAccessibilityAction(it) { tapNow(i); true } }
                    }
                    contentDescription = "Bolts from the bottom nut up: " + now.bolts.mapIndexed { i, b -> "${i + 1} " + if (b.isEmpty()) "empty" else b.joinToString(" ") { NutNames[it] } }.joinToString(", ") }
                .pointerInput(session) { awaitEachGesture { val d = awaitFirstDown(); d.consume(); NutLayout(Size(size.width.toFloat(), size.height.toFloat()), now.bolts.size, now.cap).hit(d.position)?.let { tapNow(it) }; waitForUpOrCancellation() } }
            ) {
                tick; val l = lay ?: return@Canvas; val time = (tick % 1_000_000_000_000L) / 1e9f
                drawNutWorkshop(dark, time, l.w)
                for ((a, b, y) in l.planks) drawNutPlank(a, b, y, l.w, dark)
                val path = Path()
                for (i in now.bolts.indices) {
                    val v = views.getOrNull(i) ?: continue; val sx = sin(v.shake * 26f) * v.shake * l.w * .06f; val base = l.base(i) + Offset(sx, 0f)
                    if (v.glow > .01f) drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFFFE27A).copy(alpha = .55f * v.glow), Color.Transparent), Offset(base.x, (base.y + l.tip(i)) / 2), l.rod * .9f), l.rod * .9f, Offset(base.x, (base.y + l.tip(i)) / 2))
                    val fits = lifted >= 0 && lifted != i && NutSort.fits(now.bolts, now.cap, lifted, i) > 0
                    if (fits || lifted == i) {
                        val tint = if (fits) Color(0xFFB1FFB6) else Color(0xFFFFDA65)
                        val left = base - Offset(l.w * .577f, l.rod + l.w * .42f)
                        val span = Size(l.w * 1.154f, l.rod + l.w * .67f)
                        drawRoundRect(tint.copy(alpha = .20f), left, span, CornerRadius(l.w * .24f))
                        drawRoundRect(tint, left, span, CornerRadius(l.w * .24f), style = Stroke(l.w * .043f))
                        if (fits) {
                            val dot = base + Offset(0f, l.w * .63f)
                            drawCircle(Color(0xFF105752), .22f * l.w, dot)
                            for (side in listOf(-1f, 1f)) drawLine(tint, dot + Offset(side * .09f, -.05f) * l.w, dot + Offset(0f, .04f) * l.w, .05f * l.w, StrokeCap.Round)
                        }
                    }
                    drawNutBolt(base, l.w, l.rod, dark)
                    val b = now.bolts[i]; val incoming = flights.count { it.to == i && !it.landed }; val upN = if (i == lifted) liftN else 0
                    val shown = (b.size - incoming - upN).coerceAtLeast(0)
                    for (k in 0 until shown) {
                        val delayK = i * .035f + k * .075f; val p = ((enter * 1.05f - delayK) / .45f).coerceIn(0f, 1f); if (p <= 0f) continue
                        val e = 1f - (1f - p) * (1f - p) * (1f - p); val drop = (1f - e) * (l.rod + l.w * 1.2f)
                        val sq = if (k == shown - 1 && v.squash > 0f) v.squash else 0f
                        drawNut(l.slot(i, k) + Offset(sx, -drop), l.w, b[k], nutRest(i, k) + (1f - e) * 7f, dark, top = k == shown - 1 && upN == 0, path = path, squash = sq, alpha = min(1f, p * 3f))
                    }
                    if (v.cap > .02f && b.isNotEmpty()) drawNutCap(Offset(base.x, l.slot(i, now.cap).y - (1f - v.cap.coerceAtMost(1f)) * l.w * .9f), l.w, NutInks[b[0]], v.cap.coerceIn(0f, 1f), path)
                    if (v.shine >= 0f) drawNutShine(base, l, i, v.shine)
                }
                // Lifted nuts hang above their bolt, turning slowly.
                if (lifted >= 0 && liftN > 0) { val b = now.bolts[lifted]; val bob = sin(time * 3.2f) * l.w * .025f * liftK.coerceIn(0f, 1f)
                    for (j in 0 until liftN) { val k = b.size - liftN + j; val from = l.slot(lifted, k); val to = l.hover(lifted, j) + Offset(0f, bob); val pos = from + (to - from) * liftK
                        drawNutShadowGlow(pos, l.w, liftK); drawNut(pos, l.w, b[k], nutRest(lifted, k) + liftK * 2.6f + time * 1.6f * liftK.coerceIn(0f, 1f), dark, top = j == liftN - 1, path = path, hole = true) } }
                for (f in flights) { if (f.landed || f.t < 0f) continue
                    val (pos, spin) = nutFlightAt(f, l); drawNut(pos, l.w, f.colour, spin, dark, top = true, path = path, hole = true) }
            }
            SparkLayer(sparks, Modifier.fillMaxSize())
            LevelGoalRibbon(if (endless) "Puzzle ${now.solved + 1}: one colour on each bolt" else "Sort the nuts: one colour on each bolt", "$level/$endless/$puzzleKey", gone = touched)
            Box(Modifier.align(Alignment.Center).padding(bottom = 40.dp)) { Cheer(cheer) }
        }
    }
}

private fun nutFlightAt(f: NutFlight, l: NutLayout): Pair<Offset, Float> {
    val t = f.t
    val hoverFrom = l.hover(f.from, f.j); val hoverTo = l.hover(f.to, f.j); val land = l.slot(f.to, f.toSlot); val rest = nutRest(f.to, f.toSlot)
    return when {
        t < f.rise -> { val k = matchEase(t, 0f, f.rise); val s = l.slot(f.from, f.fromSlot); (s + (hoverFrom - s) * k) to (f.startSpin + k * 2.6f) }
        t < f.rise + f.travel -> { val k = matchEase(t, f.rise, f.rise + f.travel); val p = hoverFrom + (hoverTo - hoverFrom) * k - Offset(0f, matchBump(k) * l.w * .75f)
            p to (f.startSpin + (if (f.lifted) 0f else 2.6f) + k * 2.2f) }
        else -> { val k = ((t - f.rise - f.travel) / f.down).coerceIn(0f, 1f); val e = k * k * (3 - 2 * k); val left = (land.y - hoverTo.y) * (1f - e)
            // A small settle at the end, as the nut seats on the one below.
            val settle = if (k > .82f) sin((k - .82f) / .18f * PI.toFloat()) * l.w * .025f else 0f
            Offset(land.x, land.y - left - settle) to (rest + left / l.h * 1.9f) }
    }
}

// ==================== DRAWING ====================

/** A painted pegboard in a warm workshop, with a lamp whose light drifts a little. */
private fun DrawScope.drawNutWorkshop(dark: Boolean, t: Float, u: Float) {
    val w = size.width; val h = size.height; val r = CornerRadius(min(w, h) * .05f)
    val top = if (dark) Color(0xFF233049) else Color(0xFF8FC7C9); val low = if (dark) Color(0xFF151D2E) else Color(0xFF5FA2A8)
    drawRoundRect(Brush.verticalGradient(listOf(top, low)), Offset.Zero, size, r)
    // Holes of the pegboard: each a little dark well with a lit lower lip.
    val gap = max(u * .42f, 14f); val holeR = gap * .10f; var y = gap * .7f; var row = 0
    while (y < h - gap * .4f) { var x = gap * (if (row % 2 == 0) .6f else 1.1f); while (x < w - gap * .4f) { drawCircle(Color.Black.copy(alpha = if (dark) .45f else .28f), holeR, Offset(x, y)); drawCircle(Color.White.copy(alpha = if (dark) .06f else .22f), holeR, Offset(x, y + holeR * .55f), style = Stroke(holeR * .35f)); x += gap }; y += gap; row++ }
    // A wrench and a screwdriver hang in the far corners.
    drawNutWrench(Offset(w * .10f, h * .06f), u * .9f, dark); drawNutDriver(Offset(w * .90f, h * .05f), u * .9f, dark)
    // The lamp: warm light from the upper left that breathes slowly.
    val lamp = Offset(w * (.22f + .03f * sin(t * .23f)), -h * .05f); val reach = max(w, h) * (.95f + .04f * sin(t * .5f))
    drawRoundRect(SafeBrush.radialGradient(listOf(Color(0xFFFFE6B0).copy(alpha = if (dark) .30f else .38f), Color(0xFFFFE6B0).copy(alpha = 0f)), lamp, reach), Offset.Zero, size, r)
    drawRoundRect(SafeBrush.radialGradient(listOf(Color.Transparent, Color.Black.copy(alpha = if (dark) .45f else .18f)), Offset(w / 2, h * .45f), max(w, h) * .78f), Offset.Zero, size, r)
    drawRoundRect(Color.White.copy(alpha = if (dark) .12f else .35f), Offset.Zero, size, r, style = Stroke(2.dp.toPx()))
}

private fun DrawScope.drawNutWrench(c: Offset, s: Float, dark: Boolean) {
    val steel = if (dark) Color(0xFF55637A) else Color(0xFFB8C6CC); val a = if (dark) .55f else .5f
    drawLine(Color.Black.copy(alpha = .18f), c + Offset(s * .06f, s * .1f), c + Offset(s * .06f, s * 1.9f), s * .24f, StrokeCap.Round)
    drawLine(steel, c, c + Offset(0f, s * 1.8f), s * .22f, StrokeCap.Round, alpha = a)
    drawCircle(steel, s * .26f, c, alpha = a); drawCircle(if (dark) Color(0xFF233049) else Color(0xFF8FC7C9), s * .12f, c - Offset(0f, s * .08f))
    drawCircle(steel, s * .22f, c + Offset(0f, s * 1.9f), alpha = a)
}

private fun DrawScope.drawNutDriver(c: Offset, s: Float, dark: Boolean) {
    val grip = if (dark) Color(0xFF8A4A4A) else Color(0xFFE07A5F)
    drawLine(Color.Black.copy(alpha = .18f), c + Offset(s * .06f, s * .1f), c + Offset(s * .06f, s * 1.8f), s * .2f, StrokeCap.Round)
    drawRoundRect(Brush.horizontalGradient(listOf(lerp(grip, Color.White, .3f), grip, lerp(grip, Color.Black, .3f)), c.x - s * .16f, c.x + s * .16f), c - Offset(s * .16f, 0f), Size(s * .32f, s * .8f), CornerRadius(s * .12f), alpha = .75f)
    drawLine(if (dark) Color(0xFF8C97A8) else Color(0xFFD5DEE2), c + Offset(0f, s * .8f), c + Offset(0f, s * 1.7f), s * .07f, StrokeCap.Round, alpha = .8f)
}

/** A thick shelf the bolts are screwed into. */
private fun DrawScope.drawNutPlank(l: Float, r: Float, y: Float, u: Float, dark: Boolean) {
    val wood = if (dark) MatchWood.Walnut else MatchWood.Maple; val hgt = u * .30f
    drawRoundRect(Color.Black.copy(alpha = .22f), Offset(l + u * .04f, y + u * .10f), Size(r - l, hgt), CornerRadius(u * .12f))
    drawWood(Offset(l, y - u * .02f), Size(r - l, hgt), u * .10f, wood, (l * 7).toInt())
}

/** A steel bolt: a hex foot on the shelf and a threaded rod with a rounded tip. */
private fun DrawScope.drawNutBolt(base: Offset, u: Float, rod: Float, dark: Boolean) {
    val rw = u * .30f; val foot = base.y - u * .14f; val tip = foot - rod; val x = base.x
    drawOval(Color.Black.copy(alpha = .28f), Offset(x - u * .55f, base.y - u * .06f), Size(u * 1.1f, u * .16f))
    // The rod with its thread.
    val dk = if (dark) Color(0xFF4C5566) else Color(0xFF6E7A86); val lt = if (dark) Color(0xFFC9D3E0) else Color(0xFFF4F7FA)
    drawRect(Brush.horizontalGradient(listOf(lerp(dk, Color.Black, .25f), lt, lerp(dk, lt, .45f), dk), x - rw / 2, x + rw / 2), Offset(x - rw / 2, tip + rw * .3f), Size(rw, foot - tip - rw * .3f))
    var y = tip + rw * .55f; val pitch = u * .085f
    while (y < foot) { drawLine(Color.Black.copy(alpha = .30f), Offset(x - rw / 2, y + pitch * .35f), Offset(x + rw / 2, y), u * .018f); drawLine(Color.White.copy(alpha = .30f), Offset(x - rw / 2, y + pitch * .35f + u * .02f), Offset(x + rw * .1f, y + pitch * .2f + u * .02f), u * .012f); y += pitch }
    drawRoundRect(Brush.horizontalGradient(listOf(lerp(dk, Color.Black, .2f), lt, dk), x - rw / 2, x + rw / 2), Offset(x - rw / 2, tip), Size(rw, rw * .7f), CornerRadius(rw * .45f))
    drawOval(Color.White.copy(alpha = .55f), Offset(x - rw * .28f, tip + rw * .08f), Size(rw * .3f, rw * .16f))
    // The hex foot.
    drawNutPrism(Offset(x, base.y), u * 1.02f, u * .15f, if (dark) Color(0xFF7D8899) else Color(0xFFB9C3CE), PI.toFloat() / 6f, Path(), steel = true)
}

/** The six-sided body of a nut or a bolt foot seen a little from above, light from the upper left. */
private fun DrawScope.drawNutPrism(c: Offset, u: Float, hgt: Float, ink: Color, phi: Float, p: Path, steel: Boolean = false, alpha: Float = 1f, mark: Int = -1, dark: Boolean = false): Float {
    val rr = u * .5f; val e = NUT_TILT; val third = PI.toFloat() / 3f
    val xs = FloatArray(6) { c.x + rr * sin(phi + it * third) }; val zs = FloatArray(6) { cos(phi + it * third) }
    val bottom = c.y; val top = c.y - hgt
    var bestFace = -1; var bestCos = -1f
    for (k in 0 until 6) {
        val n = phi + k * third + third / 2; val facing = cos(n); if (facing <= 0.02f) continue
        val k2 = (k + 1) % 6; val light = (-sin(n) * .55f + facing * .83f).coerceIn(0f, 1f); val b = .30f + .70f * light
        val hi = lerp(ink, Color.White, if (steel) .45f * b else .32f * b); val lo = lerp(ink, Color.Black, (if (steel) .30f else .42f) * (1.1f - b))
        p.rewind(); p.moveTo(xs[k], top + e * rr * zs[k]); p.lineTo(xs[k2], top + e * rr * zs[k2]); p.lineTo(xs[k2], bottom + e * rr * zs[k2]); p.lineTo(xs[k], bottom + e * rr * zs[k]); p.close()
        drawPath(p, Brush.verticalGradient(listOf(hi, lerp(hi, lo, .55f), lo), top - e * rr, bottom + e * rr), alpha = alpha)
        // A polished bevel on the left edge of each face and a soft crease on the right.
        drawLine(Color.White.copy(alpha = .38f * b * alpha), Offset(xs[k] + u * .012f, top + e * rr * zs[k] + hgt * .12f), Offset(xs[k] + u * .012f, bottom + e * rr * zs[k] - hgt * .12f), u * .016f)
        if (facing > bestCos) { bestCos = facing; bestFace = k }
    }
    // The top face with its chamfered ring.
    p.rewind(); for (k in 0 until 6) { val px = xs[k]; val py = top + e * rr * zs[k]; if (k == 0) p.moveTo(px, py) else p.lineTo(px, py) }; p.close()
    drawPath(p, Brush.verticalGradient(listOf(lerp(ink, Color.White, if (steel) .55f else .45f), lerp(ink, Color.White, .12f)), top - e * rr, top + e * rr), alpha = alpha)
    p.rewind(); for (k in 0 until 6) { val px = c.x + (xs[k] - c.x) * .80f; val py = top + e * rr * zs[k] * .80f; if (k == 0) p.moveTo(px, py) else p.lineTo(px, py) }; p.close()
    drawPath(p, lerp(ink, Color.White, if (steel) .30f else .22f), alpha = alpha)
    // The stamped mark on the face that looks at us most.
    if (mark >= 0 && bestFace >= 0 && bestCos > .25f) {
        val k = bestFace; val k2 = (k + 1) % 6; val mx = (xs[k] + xs[k2]) / 2; val my = (top + bottom) / 2 + e * rr * (zs[k] + zs[k2]) / 2; val s = min(abs(xs[k2] - xs[k]), hgt) * .42f
        drawNutMark(mark, Offset(mx, my), s, lerp(ink, Color.Black, .45f), lerp(ink, Color.White, .55f), alpha * ((bestCos - .25f) / .5f).coerceIn(0f, 1f))
    }
    return top
}

/** Pressed marks: the deep part dark, a lit lower lip. */
private fun DrawScope.drawNutMark(kind: Int, c: Offset, s: Float, deep: Color, lip: Color, a: Float) {
    if (a <= .02f) return
    fun shape(o: Offset, color: Color) { val q = c + o
        when (kind % 10) {
            0 -> drawCircle(color, s * .45f, q, alpha = a)
            1 -> drawRoundRect(color, q - Offset(s * .75f, s * .2f), Size(s * 1.5f, s * .4f), CornerRadius(s * .2f), alpha = a)
            2 -> drawPath(Path().apply { moveTo(q.x, q.y - s * .6f); lineTo(q.x + s * .62f, q.y + s * .45f); lineTo(q.x - s * .62f, q.y + s * .45f); close() }, color, alpha = a)
            3 -> { drawRect(color, q - Offset(s * .6f, s * .16f), Size(s * 1.2f, s * .32f), alpha = a); drawRect(color, q - Offset(s * .16f, s * .6f), Size(s * .32f, s * 1.2f), alpha = a) }
            4 -> drawCircle(color, s * .48f, q, style = Stroke(s * .2f), alpha = a)
            5 -> drawPath(Path().apply { moveTo(q.x, q.y - s * .65f); lineTo(q.x + s * .5f, q.y); lineTo(q.x, q.y + s * .65f); lineTo(q.x - s * .5f, q.y); close() }, color, alpha = a)
            6 -> { drawCircle(color, s * .27f, q - Offset(s * .42f, 0f), alpha = a); drawCircle(color, s * .27f, q + Offset(s * .42f, 0f), alpha = a) }
            7 -> drawPath(Path().apply { for (i in 0 until 10) { val ang = -PI.toFloat() / 2 + i * PI.toFloat() / 5; val r = if (i % 2 == 0) s * .7f else s * .3f; val x = q.x + cos(ang) * r; val y = q.y + sin(ang) * r; if (i == 0) moveTo(x, y) else lineTo(x, y) }; close() }, color, alpha = a)
            8 -> drawRect(color, q - Offset(s * .42f, s * .42f), Size(s * .84f, s * .84f), alpha = a)
            else -> drawPath(Path().apply { moveTo(q.x - s * .6f, q.y - s * .25f); lineTo(q.x, q.y + s * .35f); lineTo(q.x + s * .6f, q.y - s * .25f) }, color, style = Stroke(s * .26f, cap = StrokeCap.Round, join = StrokeJoin.Round), alpha = a)
        } }
    shape(Offset(0f, s * .09f), lip); shape(Offset.Zero, deep)
}

/** One nut: an anodised six-sided ring, its mark, and the bolt hole on top when nothing sits on it. */
private fun DrawScope.drawNut(c: Offset, u: Float, colour: Int, phi: Float, dark: Boolean, top: Boolean, path: Path, squash: Float = 0f, alpha: Float = 1f, hole: Boolean = false) {
    val ink = NutInks[colour % NutInks.size]; val hgt = u * NUT_H * (1f - .10f * squash); val ww = u * (1f + .05f * squash)
    drawOval(Color.Black.copy(alpha = .22f * alpha), Offset(c.x - ww * .52f, c.y - u * .03f), Size(ww * 1.04f, u * .16f))
    val t = drawNutPrism(c, ww, hgt, ink, phi, path, alpha = alpha, mark = colour, dark = dark)
    if (top) {
        val hr = u * .17f; val e = NUT_TILT
        drawOval(Brush.verticalGradient(listOf(Color(0xFF1A1E26), lerp(ink, Color.Black, .55f)), t - hr * e, t + hr * e), Offset(c.x - hr, t - hr * e), Size(hr * 2, hr * 2 * e), alpha = alpha)
        if (!hole) { val rw = u * .30f; drawRect(Brush.horizontalGradient(listOf(Color(0xFF59606C), Color(0xFFE9EEF3), Color(0xFF7E8894)), c.x - rw / 2, c.x + rw / 2), Offset(c.x - rw / 2, t - u * .02f), Size(rw, u * .02f + hr * e * .2f), alpha = alpha) }
        drawOval(Color.White.copy(alpha = .30f * alpha), Offset(c.x - hr * 1.25f, t - hr * e * 1.4f), Size(hr * 2.5f, hr * 2.8f * e), style = Stroke(u * .012f))
    }
    // A bright glint across the front.
    drawOval(Color.White.copy(alpha = .20f * alpha), Offset(c.x - ww * .32f, c.y - hgt * .82f), Size(ww * .22f, hgt * .52f))
}

/** A polished dome that screws onto a finished bolt. */
private fun DrawScope.drawNutCap(c: Offset, u: Float, ink: Color, k: Float, p: Path) {
    val gold = Color(0xFFF2C14E)
    val t = drawNutPrism(c, u * .62f, u * .20f, gold, k * 4f, p, steel = true)
    val r = u * .25f
    drawArc(Brush.verticalGradient(listOf(Color(0xFFFFF3C4), gold, Color(0xFFB27A1E)), t - r, t), 180f, 180f, true, Offset(c.x - r, t - r), Size(r * 2, r * 2))
    drawCircle(Color.White.copy(alpha = .7f), r * .22f, Offset(c.x - r * .35f, t - r * .55f))
    drawCircle(ink, r * .18f, Offset(c.x, t - r * .2f)); drawCircle(Color.White.copy(alpha = .6f), r * .07f, Offset(c.x - r * .05f, t - r * .27f))
}

/** A gleam that runs up a finished bolt. */
private fun DrawScope.drawNutShine(base: Offset, l: NutLayout, i: Int, k: Float) {
    val y = base.y - (base.y - l.tip(i) + l.w * .4f) * k; val a = sin(k * PI.toFloat()) * .75f
    drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0f), Color.White.copy(alpha = a), Color.White.copy(alpha = 0f)), y - l.w * .3f, y + l.w * .3f), Offset(base.x - l.w * .56f, y - l.w * .3f), Size(l.w * 1.12f, l.w * .6f))
}

private fun DrawScope.drawNutShadowGlow(c: Offset, u: Float, k: Float) {
    val a = k.coerceIn(0f, 1f); if (a < .02f) return
    drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFFFF2B8).copy(alpha = .35f * a), Color.Transparent), c - Offset(0f, u * .18f), u * .85f), u * .85f, c - Offset(0f, u * .18f))
}

// ==================== COVER AND GUIDE ====================

internal val NutSortCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    val s = min(size.width, size.height); val u = s * .19f; val y = size.height * .80f; val p = Path()
    drawNutPlank(size.width / 2 - u * 2.2f, size.width / 2 + u * 2.2f, y, u, false)
    val stacks = listOf(listOf(0, 5, 0), listOf(5, 5, 5, 5), listOf(2, 0))
    stacks.forEachIndexed { i, st -> val x = size.width / 2 + (i - 1) * u * 1.4f; drawNutBolt(Offset(x, y), u, 4 * u * NUT_H + u * .52f, false)
        st.forEachIndexed { k, c -> drawNut(Offset(x, y - u * .14f - k * u * NUT_H), u, c, nutRest(i, k), false, k == st.size - 1, p) }
        if (i == 1) drawNutCap(Offset(x, y - u * .14f - 4 * u * NUT_H), u, NutInks[5], 1f, p) }
    drawNut(Offset(size.width / 2 + u * 1.4f, y - u * .14f - 4.6f * u * NUT_H - u * .4f), u, 2, .4f, false, true, p, hole = true)
}

private fun DrawScope.nutGuideScene(t: Float, stacks: List<List<Int>>, cap: Int = 4): NutLayout {
    drawNutWorkshop(Look.dark, t, min(size.width, size.height) * .14f)
    val l = NutLayout(Size(size.width, size.height * .96f), stacks.size, cap)
    for ((a, b, y) in l.planks) drawNutPlank(a, b, y, l.w, Look.dark)
    for (i in stacks.indices) drawNutBolt(l.base(i), l.w, l.rod, Look.dark)
    return l
}

private fun DrawScope.nutGuideStack(l: NutLayout, i: Int, st: List<Int>, skipTop: Int = 0) { val p = Path(); for (k in 0 until st.size - skipTop) drawNut(l.slot(i, k), l.w, st[k], nutRest(i, k), Look.dark, k == st.size - 1 - skipTop, p) }

internal val NutSortGuide = listOf(
    GuidePage("Lift the top nut", "Tap a bolt. Its top nut spins up off the thread, with any of the same colour under it.", 3f) { t, _ ->
        val st = listOf(listOf(1, 3, 0, 0), listOf(3, 1), listOf<Int>()); val l = nutGuideScene(t, st)
        nutGuideStack(l, 1, st[1]); nutGuideStack(l, 2, st[2]); val k = matchEase(t, .7f, 1.2f)
        nutGuideStack(l, 0, st[0], 2); val p = Path(); for (j in 0..1) { val from = l.slot(0, 2 + j); val to = l.hover(0, j); drawNut(from + (to - from) * k, l.w, 0, nutRest(0, 2 + j) + k * 3f + t, Look.dark, j == 1, p, hole = true) }
        if (t < 1.4f) drawFinger(Offset(l.base(0).x + l.w * .1f, l.tip(0) + l.rod * .5f), l.w * 1.1f, (1f - matchEase(t, 1.1f, 1.4f)), t in .5f..1.1f)
    },
    GuidePage("Drop it on its colour", "Tap a bolt whose top nut matches, or an empty bolt. The nut screws itself on.", 3f) { t, _ ->
        val st = listOf(listOf(1, 3, 0, 0), listOf(3, 0), listOf<Int>()); val l = nutGuideScene(t, st)
        nutGuideStack(l, 0, st[0], 2); nutGuideStack(l, 2, st[2]); val k = matchEase(t, .5f, 1.1f); val d = matchEase(t, 1.1f, 1.6f)
        nutGuideStack(l, 1, st[1]); val p = Path()
        for (j in 0..1) { val a = l.hover(0, j); val b = l.hover(1, j); val e = l.slot(1, 2 + j); val q = if (d <= 0f) a + (b - a) * k - Offset(0f, matchBump(k) * l.w * .7f) else b + (e - b) * d; drawNut(q, l.w, 0, nutRest(1, 2 + j) + (1f - d) * 4f, Look.dark, j == 1, p, hole = d < 1f) }
        if (t < .9f) drawFinger(Offset(l.base(1).x + l.w * .1f, l.tip(1) + l.rod * .5f), l.w * 1.1f, 1f - matchEase(t, .7f, .9f), t in .2f..0.6f)
    },
    GuidePage("One colour on each bolt", "A full bolt of one colour gets its golden cap. Cap them all to win.", 3f) { t, _ ->
        val st = listOf(listOf(0, 0, 0, 0), listOf(5, 5, 5, 5), listOf<Int>()); val l = nutGuideScene(t, st); val p = Path()
        for (i in 0..1) { nutGuideStack(l, i, st[i]); val k = matchEase(t, .4f + i * .5f, .9f + i * .5f); if (k > 0f) drawNutCap(Offset(l.base(i).x, l.slot(i, 4).y - (1f - k) * l.w), l.w, NutInks[st[i][0]], k, p) }
    },
    GuidePage("Stuck? Undo or add a bolt", "Undo takes moves back. Each level also gives one spare bolt, and Hint shows a move.", 3f) { t, _ ->
        val st = listOf(listOf(1, 3, 0, 2), listOf(3, 2, 1, 0), listOf<Int>(), listOf<Int>()); val l = nutGuideScene(t, st)
        nutGuideStack(l, 0, st[0]); nutGuideStack(l, 1, st[1]); val k = matchEase(t, .6f, 1.1f)
        drawNutShine(l.base(3), l, 3, (t / 1.5f) % 1f)
    }
)
