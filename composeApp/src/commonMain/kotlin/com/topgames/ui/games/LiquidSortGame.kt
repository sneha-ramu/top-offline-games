package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Science
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.currentEpochDay
import com.topgames.core.games.LiquidPour
import com.topgames.core.games.LiquidSort
import com.topgames.core.games.LiquidSortState
import com.topgames.ui.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

/** Where the tubes stand: one, two or three rows, whatever makes them largest. */
private class LiquidLayout(size: Size, val n: Int) {
    val w: Float; private val rows: Int; private val across: Int; private val spots: List<Offset>; private val shelves: List<Triple<Float, Float, Float>>
    init {
        fun fit(r: Int): Float { val c = (n + r - 1) / r; return minOf(size.width / (c * GAP + .34f), size.height / (r * ROW + .45f), minOf(size.width, size.height) * .215f) }
        rows = (1..3).maxBy { fit(it) * if (it == 1) 1f else 1.02f }; across = (n + rows - 1) / rows; w = fit(rows)
        val top = (size.height - (rows * ROW + .45f) * w) / 2 + w * .85f; val list = ArrayList<Offset>(); val s = ArrayList<Triple<Float, Float, Float>>(); var left = n
        for (r in 0 until rows) { val c = minOf(across, (left + (rows - r) - 1) / (rows - r)); left -= c; val x0 = (size.width - c * GAP * w) / 2; for (i in 0 until c) list += Offset(x0 + (i + .5f) * GAP * w, top + r * ROW * w); s += Triple(x0 - w * .12f, x0 + c * GAP * w + w * .12f, top + r * ROW * w + (LiquidGlass.LONG + .07f) * w) }
        spots = list; shelves = s
    }
    fun mouth(i: Int) = spots[i.coerceIn(spots.indices)]
    fun hit(p: Offset) = spots.indices.filter { abs(p.x - spots[it].x) < w * GAP / 2 && p.y in spots[it].y - w * .8f..spots[it].y + w * (LiquidGlass.LONG + .5f) }.minByOrNull { abs(p.x - spots[it].x) }
    fun DrawScope.shelves() { for ((l, r, y) in shelves) drawTubeShelf(l, r, y, w, spots.filter { abs(it.y + (LiquidGlass.LONG + .07f) * w - y) < 1f }.map { it.x }) }
    companion object { const val GAP = 1.32f; const val ROW = 4.72f }
}

/** A tube as it looks right now. [layers] follows the pours on screen, the game itself is always ahead of it. */
private class LiquidVial(var layers: List<Int>) {
    var lift = 0f; var vl = 0f; var up = false; var sway = 0f; var vs = 0f; var ripple = 0f; var cork = if (LiquidSort.full(layers)) 1f else 0f; var vc = 0f; var corked = LiquidSort.full(layers); var glow = 0f; var glowTo = 0f; var shake = 0f
    fun kick(v: Float) { vs += v }
    fun step(dt: Float): Boolean {
        vl += (((if (up) 1f else 0f) - lift) * 420f - vl * 27f) * dt; lift += vl * dt; vs += (-sway * 190f - vs * 4.6f) * dt; sway = (sway + vs * dt).coerceIn(-.34f, .34f); ripple = (ripple - dt * 1.5f).coerceAtLeast(0f)
        vc += (((if (corked) 1f else 0f) - cork) * 260f - vc * 20f) * dt; cork += vc * dt; glow += (glowTo - glow) * (dt * 8f).coerceAtMost(1f); if (shake > 0f) shake = (shake - dt * 3f).coerceAtLeast(0f)
        return abs((if (up) 1f else 0f) - lift) > .004f || abs(vl) > .02f || abs(sway) > .004f || abs(vs) > .03f || ripple > 0f || abs((if (corked) 1f else 0f) - cork) > .004f || abs(vc) > .02f || abs(glowTo - glow) > .01f || shake > 0f
    }
}

private class LiquidAct(val pour: LiquidPour, val colour: Int, val back: Boolean) {
    var t = -1f; var dir = 1f; var sounded = false; /** Sideways push that keeps a tilted tube on the screen; the stream bends to make up for it. */ var nudge = 0f; val go = if (back) .22f else .34f; val flow = if (back) .0f else .16f + .23f * pour.count; val home = if (back) .22f else .34f
    val begun get() = t >= 0f; val over get() = t >= go + flow + home
}

@Composable
internal fun LiquidSortGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { LiquidSortBoard(game, state, store, endless) }
}

@Composable
private fun LiquidSortBoard(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val dark = Look.dark
    val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<LiquidSortState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.tubes.isNotEmpty() }
    var now by remember(session) { mutableStateOf(saved ?: LiquidSort.new(level, if (state.dailyModeActive) currentEpochDay().toInt() else Random.nextInt(1, 1_000_000), endless)) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }
    val vials = remember(session) { ArrayList(now.tubes.map { LiquidVial(it) }) }; val acts = remember(session) { ArrayList<LiquidAct>() }
    var picked by remember(session) { mutableStateOf(-1) }; var hint by remember(session) { mutableStateOf<LiquidPour?>(null) }
    var moving by remember(session) { mutableStateOf(true) }; var tick by remember(session) { mutableLongStateOf(0L) }; var enter by remember(session) { mutableFloatStateOf(if (saved == null) 0f else 1f) }; var leave by remember(session) { mutableStateOf(false) }
    var area by remember(session) { mutableStateOf(Size.Zero) }; var cheer by remember(session) { mutableStateOf<String?>(null) }; var cheering by remember(session) { mutableStateOf<Job?>(null) }
    val lay = remember(area, now.tubes.size) { if (area.width > 0f) LiquidLayout(area, now.tubes.size) else null }
    fun shout(text: String) { cheering?.cancel(); cheering = scope.launch { cheer = text; delay(1000); cheer = null } }
    fun wake() { moving = true; tick++ }
    fun unhint() { hint?.let { h -> vials.getOrNull(h.to)?.glowTo = 0f; vials.getOrNull(h.from)?.glowTo = 0f }; hint = null }

    /** Called when the last pour on screen has come home. */
    fun settle() {
        if (finished || leave) return
        if (LiquidSort.won(now)) {
            if (endless) { leave = true; val gain = LiquidSort.points(now); val next = now.copy(score = now.score + gain); store.updateVaultBestScore(game, next.score)
                scope.launch { shout("Puzzle ${now.solved + 1} solved!"); lay?.let { sparks.say("+$gain", Offset(area.width / 2, area.height * .30f), big = true) }; delay(1250); now = LiquidSort.new(level, Random.nextInt(1, 1_000_000), true, now.solved + 1, next.score).copy(hints = minOf(5, now.hints + 1)); vials.clear(); now.tubes.forEach { vials += LiquidVial(it) }; picked = -1; enter = 0f; leave = false; store.playClip("tube_set.wav"); wake() }
            } else { finished = true; scope.launch { lay?.let { l -> now.tubes.forEachIndexed { i, t -> if (t.isNotEmpty()) { vials[i].glowTo = 1f; wake(); sparks.burst(l.mouth(i), LiquidInks[t[0]], l.w, 10, 1.3f); delay(60) } } }; delay(650); store.recordVaultWin(game, LiquidSort.points(now), "All sorted!", LiquidSort.stars(now)) } }
        } else if (!LiquidSort.canGoOn(now)) store.showToast(if (now.extra > 0) "Nothing fits any more. Undo, or add a tube." else "Nothing fits any more. Undo a few pours.")
    }

    LaunchedEffect(session, moving) {
        if (!moving) return@LaunchedEffect; var last = withFrameNanos { it }
        while (moving) withFrameNanos { time ->
            val dt = ((time - last) / 1e9f).coerceIn(0f, .034f); last = time; var busy = false
            if (enter < 1f) { enter = (enter + dt / .85f).coerceAtMost(1f); busy = true; if (enter > .5f) vials.forEachIndexed { i, v -> if (v.ripple == 0f && v.layers.isNotEmpty() && enter < .56f) { v.ripple = .5f; v.kick(if (i % 2 == 0) 1.2f else -1.2f) } } }
            repeat(2) { vials.forEach { if (it.step(dt / 2)) busy = true } }
            val l = lay
            for ((k, a) in acts.withIndex()) {
                if (!a.begun) { if (acts.take(k).any { o -> o.pour.from in listOf(a.pour.from, a.pour.to) || o.pour.to in listOf(a.pour.from, a.pour.to) }) continue; a.t = 0f; vials[a.pour.from].let { it.up = false; it.kick(if (a.dir > 0) -3f else 3f) }
                    if (l != null) { val f = l.mouth(a.pour.from).x; val t = l.mouth(a.pour.to).x; val long = LiquidGlass.LONG * l.w * .8f; val prefer = if (abs(f - t) < 1f) (if (t > area.width / 2) 1f else -1f) else if (f < t) 1f else -1f; val room = if (prefer > 0) t else area.width - t; a.dir = if (room >= long || room >= area.width / 2) prefer else -prefer } }
                a.t += dt; busy = true
                if (!a.sounded && a.t >= a.go) { a.sounded = true; if (!a.back) { store.playClip("tube_pour_${a.pour.count.coerceIn(1, 4)}.wav"); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } }
                if (!a.back && a.t in a.go + .10f..a.go + a.flow + .08f) vials[a.pour.to].let { it.ripple = 1f; if (Random.nextInt(6) == 0) it.kick((Random.nextFloat() - .5f) * 2f) }
            }
            val done = acts.filter { it.over }
            if (done.isNotEmpty()) {
                for (a in done) { val f = vials[a.pour.from]; val t = vials[a.pour.to]; f.layers = f.layers.dropLast(a.pour.count); t.layers = t.layers + List(a.pour.count) { a.colour }; f.kick(a.dir * 2.4f); f.corked = LiquidSort.full(f.layers)
                    if (LiquidSort.full(t.layers) && !t.corked) { t.corked = true; l?.let { val m = it.mouth(a.pour.to); sparks.burst(m, LiquidInks[a.colour], it.w, 16, 1.3f); sparks.burst(m, Color(0xFFFFE9A0), it.w, 10, 1f) }; store.playClip("tube_full.wav", now.tubes.count { x -> LiquidSort.full(x) } - 1); haptic.performHapticFeedback(HapticFeedbackType.LongPress) } }
                acts.removeAll(done.toSet()); if (acts.isEmpty()) settle()
            }
            tick = time; if (!busy && acts.isEmpty()) moving = false
        }
    }
    LaunchedEffect(session) { delay(1000); if (acts.isEmpty()) settle() }

    fun pour(p: LiquidPour) { val c = now.tubes[p.from].last(); now = LiquidSort.pour(now, p.from, p.to) ?: return; acts += LiquidAct(LiquidPour(p.from, p.to, now.past.last().count), c, false); wake() }
    fun tap(i: Int) {
        if (finished || leave || enter < .7f) return; unhint(); val t = now.tubes[i]
        if (picked < 0) {
            if (t.isEmpty() || LiquidSort.full(t)) { vials[i].shake = 1f; store.playClip("tube_set.wav", 4, .4f); wake(); return }
            picked = i; vials[i].up = true; vials[i].kick(if (i % 2 == 0) 2f else -2f); store.playClip("tube_lift.wav"); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        } else if (picked == i) { vials[i].up = false; vials[i].kick(1.6f); picked = -1; store.playClip("tube_set.wav") }
        else if (LiquidSort.fits(now.tubes, picked, i) > 0) { val from = picked; picked = -1; pour(LiquidPour(from, i, 0)) }
        else { // Does not fit: the new tube is meant instead.
            vials[picked].up = false; if (t.isEmpty() || LiquidSort.full(t)) { vials[i].shake = 1f; picked = -1; store.playClip("tube_set.wav", 4, .4f) } else { picked = i; vials[i].up = true; vials[i].kick(-2f); store.playClip("tube_lift.wav", 1) } }
        wake()
    }
    val tapNow by rememberUpdatedState(::tap)
    val dragNow by rememberUpdatedState({ from: Int, to: Int ->
        if (!finished && !leave && enter >= .7f && LiquidSort.fits(now.tubes, from, to) > 0) {
            unhint()
            if (picked >= 0) vials[picked].up = false
            picked = -1
            pour(LiquidPour(from, to, 0))
        } else if (!finished && !leave && enter >= .7f) {
            vials[to].shake = 1f
            store.playClip("tube_set.wav", 4, .4f)
            wake()
        }
    })

    MatchTable(
        slim = .70f, stout = 1.02f, wide = 1.50f,
        top = { m, _ -> val done = now.tubes.count { LiquidSort.full(it) }
            if (endless) GoalCard(m, "Endless  ·  Puzzle ${now.solved + 1}", grouped(now.score), done / now.colours.toFloat(), grouped(maxOf(store.statsFor(game).bestScore, now.score)), "best")
            else GoalCard(m, when {
                hint != null -> "Pour ${hint!!.from + 1} into ${hint!!.to + 1}"
                picked >= 0 -> "Pick a tube"
                level <= 2 && now.moves == 0 -> "Tap or drag"
                else -> "Level $level  ·  Sort by colour"
            }, "$done of ${now.colours} sorted", done / now.colours.toFloat(), "${now.moves}", if (now.moves == 1) "pour" else "pours") },
        tools = { m, wide ->
            ToolGrid(m, wide,
                { ToolTile(it, Icons.AutoMirrored.Rounded.Undo, "Undo", null, ready = now.past.isNotEmpty() && !finished && !leave) { if (acts.isNotEmpty()) return@ToolTile; LiquidSort.undo(now)?.let { b -> val p = now.past.last(); val c = now.tubes[p.to].last(); unhint(); if (picked >= 0) { vials[picked].up = false; picked = -1 }; vials[p.to].corked = false; now = b; acts += LiquidAct(LiquidPour(p.to, p.from, p.count), c, true); store.playClip("tube_lift.wav", -2); wake() } } },
                { ToolTile(it, Icons.Rounded.Lightbulb, "Hint", now.hints, ready = !finished && !leave) {
                    if (acts.isNotEmpty() || hint != null) return@ToolTile; val found = LiquidSort.planned(now); val h = found?.plan?.first()
                    if (found == null || h == null) store.showToast(if (now.past.isNotEmpty()) "This way leads nowhere. Undo a few pours." else "Try another tube first.") else { now = found.copy(hints = now.hints - 1, helps = now.helps + 1); if (picked >= 0) vials[picked].up = false; picked = h.from; vials[h.from].up = true; vials[h.from].glowTo = 1f; vials[h.to].glowTo = 1f; hint = h; store.playClip("bead_note.wav", 4); wake() } } },
                { ToolTile(it, Icons.Rounded.Science, "Add tube", now.extra, ready = !finished && !leave) { if (acts.isEmpty()) LiquidSort.addTube(now)?.let { n -> now = n; vials += LiquidVial(emptyList()); store.playClip("tube_set.wav"); wake() } } },
                { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !finished) })
        }
    ) { _ ->
        Canvas(Modifier.fillMaxSize().onSizeChanged { area = Size(it.width.toFloat(), it.height.toFloat()); wake() }
            .semantics { contentDescription = "Tubes from the bottom up: " + now.tubes.mapIndexed { i, t -> "${i + 1} " + if (t.isEmpty()) "empty" else t.joinToString(" ") { LiquidNames[it] } }.joinToString(", ") }
            .pointerInput(session, now.tubes.size) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    val layout = LiquidLayout(Size(size.width.toFloat(), size.height.toFloat()), now.tubes.size)
                    val from = layout.hit(down.position) ?: return@awaitEachGesture
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        change.consume()
                        if (!change.pressed) {
                            val to = layout.hit(change.position)
                            if (to == from) tapNow(from)
                            else if (to != null) dragNow(from, to)
                            break
                        }
                    }
                }
            }
        ) {
            tick; val l = lay ?: return@Canvas; val w = l.w; val time = (tick % 1_000_000_000_000L) / 1e9f; with(l) { shelves() }
            fun part(i: Int) = ((enter * 1.7f - i * .05f).coerceIn(0f, 1f)).let { it * it * (3 - 2 * it) }
            val flying = acts.filter { it.begun }
            for (pass in 0..1) vials.forEachIndexed { i, v ->
                val from = flying.firstOrNull { it.pour.from == i }; val into = flying.firstOrNull { it.pour.to == i }; val over = from != null || v.lift > .02f; if ((pass == 1) != over) return@forEachIndexed
                val home = l.mouth(i) + Offset(sin(v.shake * 22f) * v.shake * w * .07f, -v.lift * w * .42f)
                fun mixed(gone: Float): List<Pair<Int, Float>> { var g = gone; val out = ArrayList<Pair<Int, Float>>(); for (c in v.layers.reversed()) { val a = (1f - g).coerceIn(0f, 1f); g = (g - 1f).coerceAtLeast(0f); if (a > 0f) out += c to a }; return out.reversed() }
                if (from != null) {
                    val a = from; val n = a.pour.count; val e = matchEase(a.t, 0f, a.go); val h = matchEase(a.t, a.go + a.flow, a.go + a.flow + a.home)
                    val poured = if (a.back) n * matchEase(a.t, .06f, .36f) else n * ((a.t - a.go) / a.flow).coerceIn(0f, 1f); val have = v.layers.size.toFloat()
                    val target = l.mouth(a.pour.to) + Offset(-a.dir * w * .10f, -w * .34f); val lip = Offset(a.dir * LiquidGlass.HALF * w, 0f); val start = home + lip
                    val full = LiquidGlass.lip(have); val turn = if (a.back) 0f else when { a.t < a.go -> full * .96f * matchEase(a.t, a.go * .25f, a.go); h == 0f -> LiquidGlass.lip(have - poured) + .03f * (1f - matchEase(a.t, a.go, a.go + .1f) * 0f); else -> LiquidGlass.lip(have - n) * (1f - matchEase(a.t, a.go + a.flow, a.go + a.flow + a.home * .8f)) }
                    val k = e * (1f - h); val pivot = if (a.back) start + Offset(0f, -w * .25f * k) else matchMix(start, target, k) - Offset(0f, matchBump(k) * w * .7f)
                    val signed = turn * a.dir; val c = kotlin.math.cos(signed); val s = sin(signed); val mouth = pivot - Offset(lip.x * c, lip.x * s)
                    // A long tube lying almost flat would reach past the edge of the board: slide it in and let the stream bend.
                    val corners = listOf(-1f, 1f).flatMap { side -> listOf(0f, LiquidGlass.LONG).map { down -> side * LiquidGlass.HALF * w * c - down * w * s } }
                    val edge = w * .12f; val lowX = mouth.x + corners.min(); val highX = mouth.x + corners.max()
                    val push = when { lowX < edge -> edge - lowX; highX > size.width - edge -> size.width - edge - highX; else -> 0f }; a.nudge = push
                    drawLiquidTube(LiquidLook(mouth + Offset(push, 0f), w, signed, v.sway, if (h == 0f && e == 1f) .6f else 0f, time), mixed(poured), v.glow, 0f, dark)
                } else if (into != null) {
                    val a = into; val n = a.pour.count; val run = a.t - a.go; val got = if (a.back) n * matchEase(a.t, .06f, .36f) else n * ((run - .10f) / a.flow).coerceIn(0f, 1f); val ink = LiquidInks[a.colour]
                    drawLiquidTube(LiquidLook(home, w, 0f, v.sway, v.ripple, time), v.layers.map { it to 1f } + (if (got > 0f) buildList { var g = got; while (g > 0f) { add(a.colour to minOf(1f, g)); g -= 1f } } else emptyList()), v.glow, v.cork, dark) { y ->
                        if (!a.back && run > 0f) drawStream(l.mouth(a.pour.to) + Offset(-a.dir * w * .10f + a.nudge, -w * .34f), Offset(home.x, y), ink, w, (run / .12f).let { it * it }.coerceAtMost(1f), ((run - a.flow) / .12f).coerceAtLeast(0f).let { it * it }, time)
                        if (!a.back && run in .1f..a.flow + .2f) for (b in 0..3) { val f = (time * 2.2f + b * .27f) % 1f; drawCircle(lerp(ink, Color.White, .55f).copy(alpha = .8f * (1f - f)), w * (.030f + .012f * (b % 3)), Offset(home.x + sin(b * 2.4f + time) * w * .24f, y + w * .34f * (1f - f))) }
                    }
                } else { val p = part(i); drawLiquidTube(LiquidLook(home, w, 0f, v.sway, v.ripple, time, p > .98f), if (p >= 1f) v.layers.map { it to 1f } else { val have = v.layers.size * p; v.layers.mapIndexedNotNull { k, c -> (have - k).coerceIn(0f, 1f).let { if (it > 0f) c to it else null } } }, v.glow * (.75f + .25f * sin(time * 5f)), v.cork, dark) }
            }
        }
        SparkLayer(sparks, Modifier.fillMaxSize()); Cheer(cheer)
    }
}

// ==================== HOW TO PLAY ====================

private fun DrawScope.guideTubes(stuff: List<List<Int>>, w: Float, lift: Int = -1, up: Float = 0f, cork: Set<Int> = emptySet(), corkAt: Float = 1f, skip: Set<Int> = emptySet()): List<Offset> {
    val gap = w * 1.5f; val y = size.height / 2 - w * 1.55f; val spots = stuff.indices.map { Offset(size.width / 2 + (it - (stuff.size - 1) / 2f) * gap, y) }
    drawTubeShelf(spots.first().x - w * .85f, spots.last().x + w * .85f, y + (LiquidGlass.LONG + .07f) * w, w, spots.map { it.x }); stuff.forEachIndexed { i, t -> if (i !in skip) drawLiquidTube(LiquidLook(spots[i] - Offset(0f, if (i == lift) up * w * .42f else 0f), w), t.map { it to 1f }, cork = if (i in cork) corkAt else 0f) }; return spots
}
private fun DrawScope.guidePour(spots: List<Offset>, w: Float, from: Int, to: Int, a: List<Int>, b: List<Int>, n: Int, t: Float) {
    val go = matchEase(t, 0f, .45f); val f = ((t - .45f) / .8f).coerceIn(0f, 1f); val h = matchEase(t, 1.25f, 1.7f); val c = a.last(); val dir = if (from < to) 1f else -1f; val k = go * (1f - h)
    val got = n * ((t - .55f) / .8f).coerceIn(0f, 1f); val run = t - .45f
    drawLiquidTube(LiquidLook(spots[to], w, 0f, sin(t * 14f) * .05f * matchBump(run / 1.6f), matchBump(run / 1.1f), t), b.map { it to 1f } + buildList { var g = got; while (g > 0f) { add(c to minOf(1f, g)); g -= 1f } }) { y -> if (run in 0f..1f) drawStream(spots[to] + Offset(-dir * w * .10f, -w * .34f), Offset(spots[to].x, y), LiquidInks[c], w, (run / .12f).let { it * it }.coerceAtMost(1f), ((run - .8f) / .12f).coerceAtLeast(0f).let { it * it }, t) }
    val turn = dir * (if (f == 0f) LiquidGlass.lip(a.size.toFloat()) * .96f * go else LiquidGlass.lip(a.size - n * f) * (1f - h)); val lip = Offset(dir * LiquidGlass.HALF * w, 0f); val pivot = matchMix(spots[from] + lip - Offset(0f, w * .42f * (1f - h)), spots[to] + Offset(-dir * w * .10f, -w * .34f), k)
    var gone = n * f; val left = a.reversed().mapNotNull { x -> val v = (1f - gone).coerceIn(0f, 1f); gone = (gone - 1f).coerceAtLeast(0f); if (v > 0f) x to v else null }.reversed()
    drawLiquidTube(LiquidLook(pivot - Offset(lip.x * kotlin.math.cos(turn), lip.x * sin(turn)), w, turn, 0f, if (f in .01f..0.99f) .6f else 0f, t), left)
}
private fun DrawScope.guideW() = minOf(size.height / 5.6f, size.width / 6f)

internal val LiquidSortGuide = listOf(
    GuidePage("Tap one, then another", "Tap a tube to pick it up, then tap the tube you want to pour into.", 3.6f) { t, _ ->
        val w = guideW(); val a = listOf(1, 0, 0); val b = listOf(2, 0); val pouring = t >= 1.3f; val s = guideTubes(listOf(a, b), w, 0, matchEase(t, .4f, .6f), skip = if (pouring) setOf(0, 1) else emptySet()); if (pouring) guidePour(s, w, 0, 1, a, b, 2, t - 1.3f)
        val first = t < .8f; drawFinger(if (first) s[0] + Offset(w * .2f, w * 1.7f) else s[1] + Offset(w * .2f, w * 2.1f), w * 1.25f, 1f - matchEase(t, 1.5f, 1.8f), pressed = t in .3f..0.55f || t in 1.05f..1.35f)
    },
    GuidePage("Same colour only", "Liquid goes onto its own colour or into an empty tube, as long as there is room.", 3.4f) { t, _ ->
        val w = guideW(); val s = guideTubes(listOf(listOf(3, 4), listOf(1, 3, 2), emptyList()), w, skip = if (t > .6f) setOf(0, 2) else emptySet()); if (t > .6f) guidePour(s, w, 0, 2, listOf(3, 4), emptyList(), 1, t - .6f); val k = matchBump((t - .05f) / .7f); if (k > 0f) { val c = s[1] + Offset(0f, -w * .75f); sheet(c, w * .8f * k) { line("M24 24L76 76M76 24L24 76", Color.White, 26f); line("M24 24L76 76M76 24L24 76", Color(0xFFE5394B), 15f) } }
    },
    GuidePage("One colour per tube", "A tube with four equal layers gets its cork. Sort every colour to clear the level.", 3f) { t, _ ->
        val w = guideW(); val on = matchEase(t, 1.75f, 2.1f); val a = listOf(5, 6, 6); val b = listOf(6, 6); val full = listOf(6, 6, 6, 6); val s = guideTubes(listOf(listOf(1, 1, 1, 1), if (t > 1.7f) full else b, if (t > 1.7f) listOf(5) else a), w, cork = setOf(0, 1).filter { it == 0 || t > 1.7f }.toSet(), corkAt = if (t > 1.7f) on else 1f, skip = if (t <= 1.7f) setOf(1, 2) else emptySet()); if (t <= 1.7f) guidePour(s, w, 2, 1, a, b, 2, t)
        if (on > 0f) for (i in 0..7) { val r = w * (.5f + on * .9f); val an = i * .785f; drawCircle(Color(0xFFFFD463).copy(alpha = 1f - matchEase(t, 2.2f, 2.7f)), w * .07f, s[1] + Offset(kotlin.math.cos(an) * r, sin(an) * r - w * .2f)) }
    },
    GuidePage("Never stuck", "Undo as often as you like, ask for a hint, or add one more empty tube.", 3f) { t, _ ->
        val w = guideW() * .92f; val k = matchEase(t, .7f, 1.1f); val all = listOf(listOf(0, 2, 1, 0), listOf(2, 1, 0, 2), listOf(1, 0, 2, 1)); if (k <= 0f) guideTubes(all, w) else { val s = guideTubes(all + listOf(emptyList()), w, skip = setOf(3)); drawLiquidTube(LiquidLook(s[3] - Offset(0f, (1f - k) * w * 2f), w), emptyList(), glow = 1f - matchEase(t, 1.6f, 2.4f)) }
    }
)

internal val LiquidSortCover: DrawScope.(androidx.compose.ui.text.TextMeasurer) -> Unit = {
    val u = minOf(size.width, size.height); val w = u * .192f; val c = Offset(size.width / 2, size.height / 2)
    val y = c.y - u * .365f; drawLiquidTube(LiquidLook(Offset(c.x - w * 1.28f, y + w * .25f), w), listOf(2, 2, 4).map { it to 1f }); drawLiquidTube(LiquidLook(Offset(c.x + w * 1.28f, y + w * .25f), w), listOf(3, 1, 1, 1).map { it to 1f }); drawLiquidTube(LiquidLook(Offset(c.x, y), w * 1.06f), listOf(0, 0, 0, 0).map { it to 1f }, cork = 1f)
}
