package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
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

/** Bubble colours. Each also carries its own little sea sign, so no two are told apart by colour alone. */
private val BubbleCannonInks = listOf(Color(0xFFFF4F68), Color(0xFFFFC53A), Color(0xFF2FCB86), Color(0xFF3B86FF), Color(0xFFAE5CF2), Color(0xFFFF8A2A))
private val BubbleCannonNames = listOf("red starfish", "yellow shell", "green leaf", "blue fish", "purple pearl", "orange snail")
private fun bubbleCannonInk(c: Int) = if (c == BubbleCannonRules.ROCK) Color(0xFF8E8A80) else BubbleCannonInks[(c - 1).coerceIn(0, 5)]
private fun bubbleCannonName(c: Int) = BubbleCannonNames[(c - 1).coerceIn(0, 5)]
private val BubbleCannonGold = Color(0xFFFFD45E)

private class BubbleCannonGhost(var x: Float, var y: Float, var vx: Float, var vy: Float, val colour: Int, var wait: Float, val pop: Boolean) { var age = 0f; var spin = 0f; var burst = false }

private class BubbleCannonView(n: Int) {
    val dust = Motes(360); var time = 0f
    var shown = IntArray(n); var parity = 0; var drop = 0; var made = 0
    /** Rows the cluster still has to slide down to reach its place. */
    var slide = 0f
    var fly: FloatArray? = null; var flyColour = 1; var flyAt = 0f; var flyLen = 0f; var flyWall = 0
    val pending = ArrayList<BubbleCannonHappening>()
    val jig = FloatArray(n); val jx = FloatArray(n); val jy = FloatArray(n)
    /** The bubble that just landed squashes against the cluster and springs back. */
    var squashAt = -1; var squash = 0f; var squashX = 0f; var squashY = -1f
    val ghosts = ArrayList<BubbleCannonGhost>()
    var recoil = 0f; var angle = PI.toFloat() / 2; var want = PI.toFloat() / 2; var shake = 0f; var lastPop = 0f; var swap = 0f
    var aim: Offset? = null; var queued = -1f; var misses = 0; var u = 1f; var ox = 0f; var oy = 0f; var keyTurn = 0; var keyAim = false; var dockFlash = 0f
    var gloom = 0f; var party = 0f; var bubbleTimer = 0f
    val trail = ArrayList<Float>(16)
    fun load(r: BubbleCannonRun) { misses = r.misses; queued = -1f; shown = r.cells.copyOf(); parity = r.parity; drop = r.drop; made = r.made; slide = 0f; fly = null; pending.clear(); ghosts.clear(); dust.clear(); squashAt = -1; gloom = 0f; party = 0f }
    val busy get() = fly != null
}

/** Where the next bubble waits (a porthole on the submarine) and the cannon's pivot, in field units. */
private val BubbleCannonNextAt = Offset(BubbleCannonRules.CX - 2.05f, BubbleCannonRules.CY + .62f)
private val BubbleCannonPivot = Offset(BubbleCannonRules.CX, BubbleCannonRules.CY)

@Composable
internal fun BubbleCannonGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { BubbleCannonBoard(game, state, store, endless) }
}

/** True when no bubble lies past the line, so a saved game can carry on. */
private fun bubbleCannonSafe(s: BubbleCannonState): Boolean {
    for (i in s.cells.indices) if (s.cells[i] != 0 && BubbleCannonRules.y(i / BubbleCannonRules.COLS, s.drop) + .45f > BubbleCannonRules.DANGER) return false
    return true
}

@Composable
private fun BubbleCannonBoard(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val best = remember(session) { store.statsFor(game).bestScore }
    val saved = rememberSavedGame<BubbleCannonState>(store, game.id, session) { it.isUsable && bubbleCannonSafe(it) && it.endless == endless && (endless || it.level == level) }
    var run by remember(session) { mutableStateOf(BubbleCannonRun(saved ?: BubbleCannonRules.new(level, endless, kotlin.random.Random.nextInt(1, 1_000_000)))) }
    val clock = remember(session) { GameClock() }; val view = remember(session) { BubbleCannonView(BubbleCannonRules.COLS * BubbleCannonRules.ROWS).also { it.load(run) } }
    val sprites = remember { MatchSprites() }; val sparks = remember(session) { Sparks() }
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val dark = Look.dark
    var finished by remember(session) { mutableStateOf(false) }; var points by remember(session) { mutableIntStateOf(run.points) }; var left by remember(session) { mutableIntStateOf(run.left) }
    var misses by remember(session) { mutableIntStateOf(run.misses) }; var load by remember(session) { mutableIntStateOf(run.load) }; var next by remember(session) { mutableIntStateOf(run.next) }
    var cheer by remember(session) { mutableStateOf<String?>(null) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { points; misses; load; left; run.toState() }
    fun shout(s: String, ms: Long = 1000) { scope.launch { cheer = s; bubbleCannonWait(ms); if (cheer == s) cheer = null } }
    fun restart(s: BubbleCannonState) { run = BubbleCannonRun(s); view.load(run); points = s.points; misses = s.misses; load = s.load; next = s.next; left = run.left; finished = false; cheer = null; clock.pause() }

    /** What happens when the bubble arrives: the squash, pops, falls, the dock. */
    fun land() {
        val old = view.drop + view.made
        var pops = 0; var falls = 0; var stuck = -1; var stuckColour = 0; var rocks = 0
        for (e in view.pending) when (e.event) {
            BubbleCannonEvent.STICK -> { stuck = e.count; stuckColour = e.colour; store.playClip("bubble_stick.wav", 0, .6f) }
            BubbleCannonEvent.POP -> { pops++; view.ghosts += BubbleCannonGhost(e.x, e.y, 0f, 0f, e.colour, .05f + e.order * .045f, true) }
            BubbleCannonEvent.FALL -> { if (e.colour == BubbleCannonRules.ROCK) rocks++ else falls++; val r = view.dust.rng; view.ghosts += BubbleCannonGhost(e.x, e.y, (r.nextFloat() - .5f) * 3.4f, -1.2f - r.nextFloat() * 2.6f, e.colour, .12f + pops * .045f + e.order * .018f, false) }
            BubbleCannonEvent.CEILING -> { view.dockFlash = 1f; view.shake = max(view.shake, .55f); store.playClip("bubble_dock.wav", 0, .7f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                val r = view.dust.rng; repeat(26) { view.dust.add(r.nextFloat() * BubbleCannonRules.COLS, run.rail + .1f, (r.nextFloat() - .5f) * 1.2f, .6f + r.nextFloat() * 1.6f, .035f + r.nextFloat() * .05f, 1.2f + r.nextFloat(), Color(0xFFE8D2A0), 1.5f, kind = 3) }
                if (!run.start.endless) shout("The dock comes down", 1100) }
            BubbleCannonEvent.WON -> { finished = true; view.party = 2.2f; store.playClip("bubble_win.wav", 0, .7f); haptic.performHapticFeedback(HapticFeedbackType.LongPress); shout("Lagoon clear!", 1500)
                val s = run.toState(); scope.launch { bubbleCannonWait(1900); store.recordVaultWin(game, s.points, "Lagoon clear!", BubbleCannonRules.stars(s.drop)) } }
            BubbleCannonEvent.LOST -> { finished = true; view.shake = 1f; store.playClip("bubble_lose.wav", 0, .7f); haptic.performHapticFeedback(HapticFeedbackType.LongPress); shout("The bubbles reached you", 1500)
                scope.launch { bubbleCannonWait(1700); store.recordVaultLoss(game, "The bubbles got too low", "Pop bigger groups and cut bubbles loose to keep the dock up.") } }
            BubbleCannonEvent.OVER -> { finished = true; view.shake = 1f; val n = run.points; store.updateVaultBestScore(game, n); store.playClip("bubble_lose.wav", 0, .65f)
                scope.launch { bubbleCannonWait(1500); store.recordVaultLoss(game, if (n > best && best > 0) "A new best!" else "The bubbles reached you", "You scored $n with ${run.popped} bubbles." + if (best > n) " Your best is $best." else "") } }
            else -> {}
        }
        view.pending.clear()
        if (stuck >= 0) {
            val sx = BubbleCannonRules.x(stuck / BubbleCannonRules.COLS, stuck % BubbleCannonRules.COLS, view.parity); val sy = BubbleCannonRules.y(stuck / BubbleCannonRules.COLS, view.drop)
            // The bubble squashes along the way it came and a soft wobble runs through its neighbours.
            val p = run.path; if (p.size >= 4) { val dx = p[p.size - 2] - p[p.size - 4]; val dy = p[p.size - 1] - p[p.size - 3]; val d = hypot(dx, dy).coerceAtLeast(.001f); view.squashX = dx / d; view.squashY = dy / d }
            view.squashAt = stuck; view.squash = 1f
            for (i in view.shown.indices) if (view.shown[i] != 0 && i != stuck) { val x = BubbleCannonRules.x(i / BubbleCannonRules.COLS, i % BubbleCannonRules.COLS, view.parity); val y = BubbleCannonRules.y(i / BubbleCannonRules.COLS, view.drop); val d = hypot(x - sx, y - sy)
                if (d < 2.8f) { view.jig[i] = 1f - d / 2.8f; view.jx[i] = (x - sx) / d.coerceAtLeast(.01f); view.jy[i] = (y - sy) / d.coerceAtLeast(.01f) } }
            val r = view.dust.rng; repeat(5) { val a = -PI.toFloat() / 2 + (r.nextFloat() - .5f) * 2.4f; view.dust.add(sx + cos(a) * .45f, sy + sin(a) * .45f, cos(a) * 1.3f, sin(a) * 1.3f - .6f, .05f + r.nextFloat() * .05f, .5f, Color.White, -1.5f, kind = 1) }
        }
        view.shown = run.cells.copyOf(); if (stuck >= 0 && pops == 0 && view.shown[stuck] == 0 && !run.won) view.shown[stuck] = stuckColour
        view.parity = run.parity; view.drop = run.drop; view.made = run.made
        view.slide += (view.drop + view.made - old).toFloat()
        val gain = run.points - points; val popGain = pops * 10; val fallGain = gain - popGain
        if (popGain > 0 && stuck >= 0) sparks.say("+$popGain", Offset(view.ox + BubbleCannonRules.x(stuck / BubbleCannonRules.COLS, stuck % BubbleCannonRules.COLS, view.parity) * view.u, view.oy + BubbleCannonRules.y(stuck / BubbleCannonRules.COLS, view.drop) * view.u), Color.White, popGain >= 80)
        if (fallGain > 0 && falls + rocks > 0) scope.launch { bubbleCannonWait(620); sparks.say("+$fallGain", Offset(view.ox + BubbleCannonRules.COLS * view.u / 2, view.oy + (BubbleCannonRules.DANGER - 1.2f) * view.u), BubbleCannonGold, true) }
        points = run.points; misses = run.misses; view.misses = run.misses; load = run.load; next = run.next; left = run.left
        if (!finished) { if (falls >= 8) shout("What a drop!") else if (pops >= 7) shout("Splendid!") else if (pops + falls >= 5) shout("Lovely!", 700) }
        if (falls + rocks > 0) scope.launch { bubbleCannonWait(420); store.playClip("bubble_drop.wav", 0, min(.8f, .4f + (falls + rocks) * .04f)) }
        if (pops + falls >= 3) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    fun react() {
        for (e in run.events) when (e.event) {
            BubbleCannonEvent.FIRE -> { view.fly = run.path.copyOf(); view.flyColour = e.colour; view.flyAt = 0f; view.flyWall = 1; view.recoil = 1f
                var len = 0f; val p = run.path; for (j in 2 until p.size step 2) len += hypot(p[j] - p[j - 2], p[j + 1] - p[j - 1]); view.flyLen = len
                val r = view.dust.rng; val a = view.angle; repeat(6) { val s = a + (r.nextFloat() - .5f) * .9f; val v = 1.5f + r.nextFloat() * 2f
                    view.dust.add(BubbleCannonRules.CX + cos(a) * 1.9f, BubbleCannonRules.CY - sin(a) * 1.9f, cos(s) * v, -sin(s) * v, .05f + r.nextFloat() * .06f, .55f, Color.White, -2f, kind = 1) }
                store.playClip("bubble_fire.wav", 0, .6f) }
            BubbleCannonEvent.SWAP -> { view.swap = 1f; load = run.load; next = run.next; store.playClip("bubble_swap.wav", 0, .55f) }
            else -> view.pending += e
        }
        run.events.clear()
        if (view.fly == null && view.pending.isNotEmpty()) land()
    }

    fun stepView(dt: Float) {
        view.time += dt; view.dust.step(dt)
        view.recoil = max(0f, view.recoil - dt * 4f); view.shake = max(0f, view.shake - dt * 2.4f); view.swap = max(0f, view.swap - dt * 4.5f); view.dockFlash = max(0f, view.dockFlash - dt * 1.8f)
        if (view.squash > 0f) view.squash = max(0f, view.squash - dt * 2.6f)
        if (run.lost && view.fly == null) view.gloom = min(1f, view.gloom + dt * 1.2f)
        if (view.slide != 0f) { val s = (abs(view.slide) * 4f + 1.6f) * dt; view.slide = if (view.slide > 0f) max(0f, view.slide - s) else min(0f, view.slide + s) }
        for (i in view.jig.indices) if (view.jig[i] > 0f) view.jig[i] = max(0f, view.jig[i] - dt * 2.4f)
        if (view.keyTurn != 0) { view.want = (view.want - view.keyTurn * dt * 1.5f).coerceIn(BubbleCannonRules.LOW, PI.toFloat() - BubbleCannonRules.LOW); view.keyAim = true }
        view.aim?.let { a -> if (hypot(a.x - BubbleCannonPivot.x, a.y - BubbleCannonPivot.y) > 1f) view.want = run.aim(a.x, a.y) }
        view.angle += (view.want - view.angle) * min(1f, dt * 20f)
        val r = view.dust.rng
        // Little bubbles rise from the sand and the weed now and then, and many more when the lagoon is clear.
        view.bubbleTimer -= dt
        if (view.bubbleTimer <= 0f) { view.bubbleTimer = .35f + r.nextFloat() * .5f; val x = if (r.nextBoolean()) r.nextFloat() * 1.2f else BubbleCannonRules.COLS - r.nextFloat() * 1.2f
            view.dust.add(x, BubbleCannonRules.H - .6f, (r.nextFloat() - .5f) * .3f, -1.1f - r.nextFloat() * .8f, .04f + r.nextFloat() * .06f, 4f + r.nextFloat() * 2f, Color.White, 0f, kind = 1) }
        if (view.party > 0f) { view.party -= dt; repeat(3) { view.dust.add(r.nextFloat() * BubbleCannonRules.COLS, BubbleCannonRules.H - .3f, (r.nextFloat() - .5f) * 1.5f, -4f - r.nextFloat() * 5f, .08f + r.nextFloat() * .16f, 2.5f + r.nextFloat(), if (r.nextInt(3) == 0) BubbleCannonInks[r.nextInt(6)] else Color.White, .6f, kind = 1) } }
        // The bubble in flight, a wake of tiny bubbles, and a soft tick at each wall.
        view.fly?.let { p -> view.flyAt += dt * 27f
            var rest = view.flyAt; var j = 2; var wall = 0
            while (j < p.size) { val d = hypot(p[j] - p[j - 2], p[j + 1] - p[j - 1]); if (rest <= d) break; rest -= d; j += 2; wall++ }
            if (wall >= view.flyWall && j < p.size) { view.flyWall = wall + 1; store.playClip("bubble_wall.wav", 0, .4f); val wx = p[j - 2]; val wy = p[j - 1]
                view.dust.add(wx, wy, 0f, 0f, .2f, .3f, Color.White, 0f, 2.6f, kind = 2); repeat(4) { view.dust.add(wx, wy, (if (wx < 2f) 1f else -1f) * (.8f + r.nextFloat()), (r.nextFloat() - .7f) * 2f, .05f, .5f, Color.White, -1f, kind = 1) } }
            if (r.nextFloat() < .6f) { val (fx, fy) = bubbleCannonAlong(p, view.flyAt); view.dust.add(fx + (r.nextFloat() - .5f) * .3f, fy + (r.nextFloat() - .5f) * .3f, 0f, -.4f, .03f + r.nextFloat() * .04f, .45f, Color.White, -.5f, kind = 1) }
            if (view.flyAt >= view.flyLen) { view.fly = null; land() } }
        if (view.queued >= 0f && view.fly == null && !finished) { val a = view.queued; view.queued = -1f; if (run.fire(a)) react() }
        // Pops and falls.
        val gi = view.ghosts.iterator()
        while (gi.hasNext()) { val g = gi.next()
            if (g.wait > 0f) { g.wait -= dt; continue }
            g.age += dt
            if (g.pop) {
                if (!g.burst && g.age > .06f) { g.burst = true; val c = bubbleCannonInk(g.colour)
                    repeat(10) { val a = r.nextFloat() * 6.283f; val v = 2.2f + r.nextFloat() * 3.6f; view.dust.add(g.x + cos(a) * .32f, g.y + sin(a) * .32f, cos(a) * v, sin(a) * v - 1f, .05f + .07f * r.nextFloat(), .4f + .3f * r.nextFloat(), if (it % 3 == 0) Color.White else c, 8f) }
                    repeat(3) { view.dust.add(g.x + (r.nextFloat() - .5f) * .5f, g.y, (r.nextFloat() - .5f) * .8f, -1.4f - r.nextFloat(), .06f + r.nextFloat() * .05f, .9f, Color.White, -1f, kind = 1) }
                    view.dust.add(g.x, g.y, 0f, 0f, .4f, .32f, lerp(c, Color.White, .5f), 0f, 4.2f, kind = 2)
                    if (view.time - view.lastPop > .03f) { view.lastPop = view.time; store.playClip("bubble_pop.wav", min(14, view.ghosts.count { it.pop && it.burst } - 1), .5f) } }
                if (g.age > .16f) gi.remove()
            } else {
                g.vy += 30f * dt; g.x += g.vx * dt; g.y += g.vy * dt; g.spin += g.vx * dt * 50f
                if (g.x < .5f) { g.x = .5f; g.vx = abs(g.vx) * .6f }; if (g.x > BubbleCannonRules.COLS - .5f) { g.x = BubbleCannonRules.COLS - .5f; g.vx = -abs(g.vx) * .6f }
                if (g.y > BubbleCannonRules.H - .7f) { gi.remove(); val c = bubbleCannonInk(g.colour)
                    view.dust.add(g.x, BubbleCannonRules.H - .7f, 0f, 0f, .25f, .35f, lerp(c, Color.White, .4f), 0f, 3f, kind = 2)
                    repeat(6) { val a = PI.toFloat() + r.nextFloat() * PI.toFloat(); val v = 1.5f + r.nextFloat() * 2.5f; view.dust.add(g.x, BubbleCannonRules.H - .75f, cos(a) * v, sin(a) * v, .04f + r.nextFloat() * .05f, .45f, if (g.colour == BubbleCannonRules.ROCK) Color(0xFFD8C090) else if (it % 2 == 0) c else Color.White, 9f) } }
            }
        }
    }
    RunClock(clock, alive = state.activeOutcome == null, onFrame = { dt -> react(); stepView(dt) }) { }

    fun fire(angle: Float) { if (finished || run.finished) return; if (view.busy) { view.queued = angle; return }; if (run.fire(angle)) react() }
    fun swap() { if (finished || view.busy || run.finished) return; if (run.swap()) react() }

    val every = run.every; val shotsLeft = every - misses
    ArcadeTable(tall = .5f..0.62f, wide = .5f..0.66f,
        top = { m, wide -> if (endless) GoalCard(m, if (wide) "Score" else "Score  ·  Best ${max(best, points)}", "$points", if (best > 0) min(1f, points / best.toFloat()) else null, "$shotsLeft", if (shotsLeft == 1) "shot" else "shots", low = shotsLeft <= 1)
            else GoalCard(m, "Level $level  ·  ${BubbleCannonRules.shapeNames[BubbleCannonRules.shapeOf(level)]}", if (left == 1) "1 bubble left" else "$left bubbles left", if (run.total > 0) 1f - left / run.total.toFloat() else null, "$shotsLeft", if (shotsLeft == 1) "shot" else "shots", low = shotsLeft <= 1) },
        tools = { m, wide -> ToolGrid(m, wide,
            { ToolTile(it, Icons.Rounded.SwapHoriz, "Swap", ready = !finished && load != next) { swap() } },
            { ToolTile(it, Icons.Rounded.Replay, "New game") { store.playTap(); restart(if (endless) BubbleCannonRules.new(1, true, kotlin.random.Random.nextInt(1, 1_000_000)) else BubbleCannonRules.new(level, false, 0)) } },
            { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, true) }) }
    ) { wideBoard ->
        val shape = RoundedCornerShape(28.dp)
        Box(Modifier.fillMaxSize().clip(shape).border(3.dp, Look.Cream, shape)
            .arcadeKeys { k, d -> when {
                k in LeftKeys -> { view.keyTurn = if (d) -1 else 0; true }
                k in RightKeys -> { view.keyTurn = if (d) 1 else 0; true }
                k == Key.Spacebar || k == Key.Enter || k in UpKeys -> { if (d) { if (clock.waiting) clock.go(); fire(view.want) }; true }
                k in DownKeys -> { if (d) swap(); true }
                else -> false } }
            .semantics { contentDescription = "Bubble cannon. Loaded: ${bubbleCannonName(load)} bubble, next ${bubbleCannonName(next)}. $left bubbles left. Drag anywhere to aim, let go to fire. Tap the submarine or the bubble in its window to swap." }
            .pointerInput(session) { awaitEachGesture {
                val d = awaitFirstDown(); d.consume()
                val u = min(size.width / BubbleCannonRules.COLS.toFloat(), size.height / BubbleCannonRules.H); val ox = (size.width - u * BubbleCannonRules.COLS) / 2; val oy = size.height - u * BubbleCannonRules.H
                fun field(p: Offset) = Offset((p.x - ox) / u, (p.y - oy) / u)
                clock.go(); if (finished) return@awaitEachGesture
                val f = field(d.position)
                val onNext = hypot(f.x - BubbleCannonNextAt.x, f.y - BubbleCannonNextAt.y) < 1.05f
                val onCannon = hypot(f.x - BubbleCannonPivot.x, f.y - BubbleCannonPivot.y) < 1f
                if (onNext) { swap(); while (true) { val e = awaitPointerEvent(); val c = e.changes.firstOrNull() ?: break; c.consume(); if (!c.pressed) break }; return@awaitEachGesture }
                var moved = false; view.keyAim = false; view.aim = if (onCannon) null else f
                while (true) { val e = awaitPointerEvent(); val c = e.changes.firstOrNull() ?: break
                    if (!c.pressed) { val a = view.aim; view.aim = null
                        if (a == null || hypot(a.x - BubbleCannonPivot.x, a.y - BubbleCannonPivot.y) <= 1f) { if (onCannon && !moved) swap() } else fire(run.aim(a.x, a.y))
                        break }
                    if ((c.position - d.position).getDistance() > 10.dp.toPx()) moved = true
                    if (moved || !onCannon) view.aim = field(c.position); c.consume() }
            } }
        ) {
            Canvas(Modifier.fillMaxSize()) { clock.frame; drawBubbleCannonField(run, view, sprites, dark, clock.waiting) }
            SparkLayer(sparks, Modifier.fillMaxSize())
            StartCard(clock, "Drag to aim", if (wideBoard) "" else "Let go to fire", show = !finished && !clock.ran, at = BiasAlignment(0f, .2f))
        }
        Box(Modifier.align(Alignment.TopCenter).padding(top = 70.dp)) { Cheer(cheer) }
    }
}

/** Where along a flight path, [at] units from its start. */
private fun bubbleCannonAlong(p: FloatArray, at: Float): Pair<Float, Float> {
    var rest = at; var j = 2
    while (j < p.size) { val d = hypot(p[j] - p[j - 2], p[j + 1] - p[j - 1]); if (rest <= d || j + 2 >= p.size) { val k = if (d > 0f) (rest / d).coerceIn(0f, 1f) else 1f; return (p[j - 2] + (p[j] - p[j - 2]) * k) to (p[j - 1] + (p[j + 1] - p[j - 1]) * k) }; rest -= d; j += 2 }
    return p[0] to p[1]
}

// ==================== DRAWING ====================

private fun DrawScope.drawBubbleCannonField(r: BubbleCannonRun, v: BubbleCannonView, sprites: MatchSprites, dark: Boolean, waiting: Boolean) {
    val u = min(size.width / BubbleCannonRules.COLS, size.height / BubbleCannonRules.H); val ox = (size.width - u * BubbleCannonRules.COLS) / 2; val oy = size.height - u * BubbleCannonRules.H
    val t = v.time; v.u = u; v.ox = ox; v.oy = oy
    fun at(x: Float, y: Float) = Offset(ox + x * u, oy + y * u)
    val sh = if (v.shake > 0f) sin(t * 46f) * v.shake * u * .11f else 0f
    drawBubbleCannonLagoon(sprites, dark, t, u, ox, oy)
    translate(sh, 0f) {
        val slideY = -v.slide * BubbleCannonRules.ROWH
        val px = (u * 1.04f).toInt().coerceAtLeast(4)
        val near = r.danger
        for (i in v.shown.indices) { val value = v.shown[i]; if (value == 0) continue
            val row = i / BubbleCannonRules.COLS; val col = i % BubbleCannonRules.COLS
            val j = v.jig[i]; val wob = if (j > 0f) sin((1f - j) * 17f) * j * .1f else 0f
            var c = at(BubbleCannonRules.x(row, col, v.parity) + v.jx[i] * wob, BubbleCannonRules.y(row, v.drop) + slideY + v.jy[i] * wob)
            // Bubbles near the line tremble a little.
            val low = BubbleCannonRules.y(row, v.drop) > BubbleCannonRules.DANGER - 2.2f
            if (low && near > .5f && !r.finished) c += Offset(sin(t * 31f + i) * u * .025f * near, 0f)
            if (i == v.squashAt && v.squash > 0f) {
                val k = v.squash; val s = exp(-(1f - k) * 5f) * cos((1f - k) * 16f) * k
                val ang = kotlin.math.atan2(v.squashY, v.squashX) * 180f / PI.toFloat()
                rotate(ang, c) { scale(1f - .22f * s, 1f + .16f * s, c) { drawBubbleCannonSprite(sprites, value, c, px, u, dark, v.gloom) } }
            } else drawBubbleCannonSprite(sprites, value, c, px, u, dark, v.gloom * (if (low) 1f else .6f))
        }
        drawBubbleCannonDock(r, v, dark, u, at(0f, r.rail + slideY).y, t)
        drawBubbleCannonLine(u, ::at, near, t)
        // The aim: bright dots along the way, through one bounce off a wall.
        val aiming = (v.aim != null || v.keyAim) && !v.busy && !r.finished && !waiting
        if (aiming) {
            val pts = v.trail; pts.clear(); r.trace(v.want) { x, y -> pts += x; pts += y }
            val ink = bubbleCannonInk(r.load)
            var acc = 0f; var j = 2; val segs = min(pts.size, 6)
            while (j < segs) { val x0 = pts[j - 2]; val y0 = pts[j - 1]; val x1 = pts[j]; val y1 = pts[j + 1]; val d = hypot(x1 - x0, y1 - y0); var s = .5f - (acc - t * 1.4f).mod(.5f)
                while (s < d) { val q = at(x0 + (x1 - x0) * s / d, y0 + (y1 - y0) * s / d); val k = acc + s; val fade = (1f - k / 24f).coerceIn(.35f, 1f); val rad = u * (.12f - min(k, 16f) * .002f)
                    drawCircle(Color.Black, rad * 1.15f, q + Offset(u * .02f, u * .03f), alpha = .2f * fade); drawCircle(ink, rad, q, alpha = fade); drawCircle(Color.White, rad * .45f, q - Offset(rad * .25f, rad * .25f), alpha = .85f * fade); s += .5f }
                acc += d; j += 2 }
            if (pts.size <= 6) { val e = at(pts[pts.size - 2], pts[pts.size - 1]); drawCircle(ink, u * .5f, e, style = Stroke(u * .055f), alpha = .5f + .25f * sin(t * 7f)); drawCircle(Color.White, u * .5f, e, alpha = .1f) }
        }
        // Bubbles that pop and fall.
        for (g in v.ghosts) { val c = at(g.x, g.y)
            if (g.pop) { if (g.wait > 0f || g.age < .06f) { val k = (g.age / .06f).coerceIn(0f, 1f); drawBubbleCannonSprite(sprites, g.colour, c, px, u * (1f + .22f * k), dark, 0f) }
                else { val k = ((g.age - .06f) / .1f).coerceIn(0f, 1f); drawCircle(lerp(bubbleCannonInk(g.colour), Color.White, .5f), u * .5f * (1.2f + .5f * k), c, style = Stroke(u * .08f * (1f - k)), alpha = 1f - k) } }
            else if (g.wait > 0f) drawBubbleCannonSprite(sprites, g.colour, c, px, u, dark, 0f) else rotate(g.spin, c) { drawBubbleCannonSprite(sprites, g.colour, c, px, u, dark, 0f) } }
        drawBubbleCannonSub(r, v, sprites, dark, u, ::at, t, px)
        // The bubble in flight: stretched a little along its way, with a soft trail.
        v.fly?.let { p -> val (x, y) = bubbleCannonAlong(p, v.flyAt); val (bx, by) = bubbleCannonAlong(p, max(0f, v.flyAt - .3f)); val dx = x - bx; val dy = y - by; val d = hypot(dx, dy).coerceAtLeast(.001f)
            val c = at(x, y); val ink = bubbleCannonInk(v.flyColour)
            for (q in 1..6) { val (tx, ty) = bubbleCannonAlong(p, max(0f, v.flyAt - q * .28f)); drawCircle(ink, u * (.44f - q * .055f), at(tx, ty), alpha = .32f - q * .045f) }
            drawCircle(SafeBrush.radialGradient(listOf(lerp(ink, Color.White, .5f).copy(alpha = .5f), Color.Transparent), c, u * 1.1f), u * 1.1f, c)
            rotate(kotlin.math.atan2(dy, dx) * 180f / PI.toFloat(), c) { scale(1.12f, .9f, c) { drawBubbleCannonSprite(sprites, v.flyColour, c, px, u, dark, 0f) } } }
        v.dust.each { m -> val c = at(m.x, m.y); val a = 1f - m.k
            when (m.kind) {
                1 -> { val rr = m.r * u; val wob = Offset(sin(m.age * 9f + m.turn) * u * .05f, 0f); drawCircle(Color.White, rr, c + wob, style = Stroke(max(1f, rr * .28f)), alpha = a * .75f); drawCircle(Color.White, rr * .35f, c + wob - Offset(rr * .35f, rr * .35f), alpha = a * .8f) }
                2 -> drawCircle(m.color, m.r * u, c, style = Stroke(u * .07f * a), alpha = a * .85f)
                3 -> drawCircle(m.color, m.r * u, c, alpha = a * .8f)
                else -> drawCircle(m.color, m.r * u, c, alpha = a)
            } }
    }
}

/** The lagoon behind everything: sunlit water at the top, deep blue below, a far reef, sand, rays, weed and fish. */
private fun DrawScope.drawBubbleCannonLagoon(sprites: MatchSprites, dark: Boolean, t: Float, u: Float, ox: Float, oy: Float) {
    val w = size.width; val h = size.height; val sandY = oy + (BubbleCannonRules.H - 1.1f) * u
    val back = sprites.get("lagoon/$dark/${(u * 10).toInt()}/${(ox).toInt()}", w.toInt().coerceAtLeast(1), h.toInt().coerceAtLeast(1)) {
        drawRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF1A4F78), Color(0xFF0E3158), Color(0xFF081C3C), Color(0xFF06132C)) else listOf(Color(0xFF6FE0EC), Color(0xFF2AA9D6), Color(0xFF1774B4), Color(0xFF0F4E8C))))
        // A soft glow of light under the surface.
        drawCircle(SafeBrush.radialGradient(listOf(Color.White.copy(alpha = if (dark) .10f else .28f), Color.Transparent), Offset(w * .3f, 0f), w * .9f), w * .9f, Offset(w * .3f, 0f))
        // Far reef: two layers of rounded rocks and fans, paler with distance.
        val far = Path(); val ridge = Path()
        for (layer in 0..1) {
            val base = sandY - u * (if (layer == 0) 2.6f else 1.2f); val tint = if (dark) (if (layer == 0) Color(0xFF123A63) else Color(0xFF0D2B4E)) else (if (layer == 0) Color(0xFF3E9CCB) else Color(0xFF2F7FB4))
            ridge.rewind(); ridge.moveTo(0f, h); var x = -u
            while (x < w + u) { val k = scatter((x / u).toInt() + layer * 50, 9); ridge.lineTo(x, base - u * (.6f + 1.6f * k)); x += u * .9f }
            ridge.lineTo(w + u, h); ridge.close(); drawPath(ridge, Brush.verticalGradient(listOf(tint, lerp(tint, Color.Black, .25f)), base - u * 2.4f, h))
            for (i in 0 until 4) { val fx = w * (.08f + .27f * i + .1f * scatter(i, 30 + layer)); val fy = base - u * (.4f + scatter(i, 33) * 1.2f); val fr = u * (1.1f + scatter(i, 34 + layer) * .9f) * (if (layer == 0) .8f else 1f)
                far.rewind(); far.moveTo(fx, fy + fr * .5f); far.cubicTo(fx - fr * 1.1f, fy - fr * .2f, fx - fr * .6f, fy - fr * 1.2f, fx, fy - fr); far.cubicTo(fx + fr * .6f, fy - fr * 1.2f, fx + fr * 1.1f, fy - fr * .2f, fx, fy + fr * .5f); far.close()
                drawPath(far, lerp(tint, if (layer == 0) Color(0xFF7A5AA8) else Color(0xFFB0507A), if (dark) .15f else .3f))
                for (b in -3..3) drawLine(lerp(tint, Color.Black, .2f), Offset(fx, fy + fr * .4f), Offset(fx + b * fr * .22f, fy - fr * (.75f - abs(b) * .07f)), u * .05f, alpha = .5f) }
        }
        // Sand, with ripples and a few shells and pebbles.
        val sand = Path().apply { moveTo(0f, sandY + u * .35f); cubicTo(w * .3f, sandY - u * .25f, w * .7f, sandY + u * .3f, w, sandY - u * .1f); lineTo(w, h); lineTo(0f, h); close() }
        drawPath(sand, Brush.verticalGradient(if (dark) listOf(Color(0xFF4C5A7A), Color(0xFF2E3654)) else listOf(Color(0xFFF6DFA6), Color(0xFFD8AE68)), sandY - u * .3f, h))
        for (i in 0 until 7) { val y = sandY + u * (.3f + i * .24f); drawLine(if (dark) Color(0xFF1E2440) else Color(0xFFB98A48), Offset(0f, y), Offset(w, y + u * .1f * sin(i * 1.9f)), u * .03f, alpha = .25f) }
        for (i in 0 until 14) { val p = Offset(w * scatter(i, 41), sandY + u * (.35f + scatter(i, 42) * 1.3f)); val s = u * (.06f + .08f * scatter(i, 43))
            drawOval(if (dark) Color(0xFF6A7898) else Color(0xFFFFF4DC), p, Size(s * 1.6f, s), alpha = .7f); drawOval(Color.Black, p + Offset(s * .2f, s * .6f), Size(s * 1.6f, s * .4f), alpha = .12f) }
        // Side walls of coral rock when the field is narrower than the board.
        if (ox > u * .15f) for (side in 0..1) { val x0 = if (side == 0) 0f else ox + u * BubbleCannonRules.COLS; val x1 = if (side == 0) ox else w
            drawRect(Brush.horizontalGradient(if (dark) (if (side == 0) listOf(Color(0xFF0E2440), Color(0xFF16345A)) else listOf(Color(0xFF16345A), Color(0xFF0E2440))) else (if (side == 0) listOf(Color(0xFF1D5E82), Color(0xFF2C7AA2)) else listOf(Color(0xFF2C7AA2), Color(0xFF1D5E82))), x0, x1), Offset(x0, 0f), Size(x1 - x0, h))
            for (i in 0 until 26) { val p = Offset(x0 + (x1 - x0) * scatter(i, 50 + side), h * scatter(i, 52 + side)); val rr = u * (.2f + .35f * scatter(i, 54))
                drawCircle(if (dark) Color(0xFF214A72) else Color(0xFF3E92B8), rr, p, alpha = .55f); drawCircle(Color.White, rr * .35f, p - Offset(rr * .3f, rr * .3f), alpha = .08f) }
            val edge = if (side == 0) x1 else x0; drawLine(Color.White, Offset(edge, 0f), Offset(edge, h), u * .05f, alpha = .35f) }
    }
    drawImage(back)
    // Rays of light from the surface sway slowly.
    val ray = Path()
    for (i in 0 until 5) { val x = w * (.08f + i * .22f) + sin(t * .35f + i * 1.7f) * u * .9f; val top = x - u * .3f; val wd = u * (.7f + .5f * scatter(i, 61))
        ray.rewind(); ray.moveTo(top, 0f); ray.lineTo(top + wd, 0f); ray.lineTo(x + wd * 2.4f + u * 2.2f, h * .92f); ray.lineTo(x + u * 2.2f - wd * .4f, h * .92f); ray.close()
        drawPath(ray, Brush.verticalGradient(listOf(Color.White.copy(alpha = (if (dark) .05f else .13f) * (.6f + .4f * sin(t * .7f + i))), Color.Transparent), 0f, h * .92f)) }
    // Light dancing on the sand.
    // (sandY as above)
    for (i in 0 until 9) { val cx = w * scatter(i, 70) + sin(t * .6f + i) * u * .4f; val cy = sandY + u * (.45f + scatter(i, 71) * .9f); val rr = u * (.35f + .3f * scatter(i, 72))
        drawOval(Color.White, Offset(cx - rr, cy - rr * .3f), Size(rr * 2f, rr * .6f), style = Stroke(u * .04f), alpha = (if (dark) .07f else .22f) * (.5f + .5f * sin(t * 1.3f + i * 2f))) }
    // Fish far away, crossing slowly.
    for (i in 0 until 3) { val dir = if (i % 2 == 0) 1f else -1f; val span = w + u * 4f; val x = ((t * u * (.5f + .25f * i) + span * scatter(i, 80)) % span) - u * 2f; val fx = if (dir > 0) x else w - x
        val fy = oy + u * (5.5f + i * 2.4f) + sin(t * .9f + i) * u * .3f; val s = u * (.32f + .08f * i)
        drawBubbleCannonFish(Offset(fx, fy), s, dir, if (dark) Color(0xFF3A6E9A) else Color(0xFF0E5C93), if (dark) .45f else .3f, t * 7f + i) }
    // Weed at the sides, swaying from the sand.
    for (k in 0 until 4) { val baseX = if (k < 2) ox + u * (.25f + k * .55f) else ox + u * (BubbleCannonRules.COLS - .25f - (k - 2) * .55f); val tall = u * (3.4f + 1.2f * scatter(k, 90))
        drawBubbleCannonWeed(Offset(baseX, sandY + u * .4f), tall, u, t + k * 1.3f, if (dark) Color(0xFF1C5E52) else Color(0xFF2E9E6A), k % 2 == 0) }
    if (dark) for (i in 0 until 24) { val p = Offset(w * scatter(i, 95) + sin(t * .3f + i) * u * .5f, h * scatter(i, 96) - (t * u * .15f * (1f + scatter(i, 97))) % h); val q = Offset(p.x, if (p.y < 0f) p.y + h else p.y)
        drawCircle(Color(0xFF9FF4FF), u * .05f, q, alpha = .35f + .3f * sin(t * 2f + i)) }
}

private fun DrawScope.drawBubbleCannonFish(c: Offset, s: Float, dir: Float, ink: Color, alpha: Float, flap: Float) {
    val p = Path(); val tail = sin(flap) * s * .25f
    p.moveTo(c.x + dir * s * 1.1f, c.y); p.cubicTo(c.x + dir * s * .5f, c.y - s * .62f, c.x - dir * s * .6f, c.y - s * .5f, c.x - dir * s * .85f, c.y)
    p.cubicTo(c.x - dir * s * .6f, c.y + s * .5f, c.x + dir * s * .5f, c.y + s * .62f, c.x + dir * s * 1.1f, c.y); p.close()
    p.moveTo(c.x - dir * s * .75f, c.y); p.lineTo(c.x - dir * s * 1.45f, c.y - s * .45f + tail); p.lineTo(c.x - dir * s * 1.3f, c.y + tail * .3f); p.lineTo(c.x - dir * s * 1.45f, c.y + s * .45f + tail); p.close()
    drawPath(p, ink, alpha = alpha)
}

private fun DrawScope.drawBubbleCannonWeed(base: Offset, tall: Float, u: Float, t: Float, ink: Color, flip: Boolean) {
    val n = 9; var prev = base; val s = if (flip) 1f else -1f
    for (i in 1..n) { val k = i / n.toFloat(); val p = Offset(base.x + sin(t * .9f + k * 3f) * u * .35f * k + s * k * u * .2f, base.y - tall * k)
        drawLine(lerp(ink, Color.Black, .2f * (1 - k)), prev, p, u * (.22f - .13f * k), StrokeCap.Round)
        if (i % 2 == 0 && i < n) { val side = if (i % 4 == 0) 1f else -1f; val leaf = Path().apply { moveTo(p.x, p.y); quadraticTo(p.x + side * u * .55f, p.y - u * .1f, p.x + side * u * .62f, p.y - u * .45f); quadraticTo(p.x + side * u * .2f, p.y - u * .3f, p.x, p.y); close() }
            drawPath(leaf, lerp(ink, Color.White, .12f)) }
        prev = p }
}

/** The wooden dock the cluster clings to: planks seen from below, a thick beam with bolts, weed hanging off it, and its lamps. */
private fun DrawScope.drawBubbleCannonDock(r: BubbleCannonRun, v: BubbleCannonView, dark: Boolean, u: Float, railY: Float, t: Float) {
    val w = size.width
    val plankH = u * .62f; val n = (railY / plankH).toInt() + 2
    for (i in 0 until n) { val y1 = railY - u * .38f - i * plankH; val y0 = y1 - plankH; if (y1 < 0f) break
        val tone = if (dark) (if (i % 2 == 0) Color(0xFF4A3A33) else Color(0xFF41322C)) else (if (i % 2 == 0) Color(0xFF9C6B45) else Color(0xFF8C5F3D))
        drawRect(Brush.verticalGradient(listOf(lerp(tone, Color.White, .1f), tone, lerp(tone, Color.Black, .25f)), y0, y1), Offset(0f, y0), Size(w, plankH))
        for (g in 0 until 3) { val gy = y0 + plankH * (.25f + g * .25f); drawLine(Color.Black, Offset(0f, gy), Offset(w, gy + u * .04f * sin(i * 2.3f + g)), u * .015f, alpha = .13f) }
        for (k in 0 until 3) { val x = w * scatter(i * 3 + k, 101); drawOval(Color.Black, Offset(x, y0 + plankH * .35f), Size(u * .22f, plankH * .28f), alpha = .14f) }
        drawLine(Color.Black, Offset(0f, y0), Offset(w, y0), u * .05f, alpha = .4f)
        val seam = w * (.2f + .6f * scatter(i, 103)); drawLine(Color.Black, Offset(seam, y0), Offset(seam, y1), u * .04f, alpha = .35f) }
    // The beam.
    val top = railY - u * .44f; val bh = u * .48f
    drawRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF6E5444), Color(0xFF4A372D), Color(0xFF2A1E18)) else listOf(Color(0xFFD29A62), Color(0xFFA66E40), Color(0xFF5E3A20)), top, top + bh), Offset(0f, top), Size(w, bh))
    drawLine(Color.White, Offset(0f, top + bh * .12f), Offset(w, top + bh * .12f), u * .035f, alpha = .35f)
    for (i in 0..12) { val x = u * .35f + i * (w - u * .7f) / 12f; drawCircle(Color(0xFF2E2E36), u * .07f, Offset(x, top + bh * .5f)); drawCircle(Color.White, u * .025f, Offset(x - u * .02f, top + bh * .42f), alpha = .5f) }
    // Weed hanging from the beam, swaying.
    for (i in 0 until 16) { val x = w * scatter(i, 110); val len = u * (.18f + .28f * scatter(i, 111)); val sway = sin(t * 1.3f + i) * u * .06f
        drawLine(if (dark) Color(0xFF2E6B54) else Color(0xFF3E8E5A), Offset(x, railY - u * .02f), Offset(x + sway, railY + len), u * .07f, StrokeCap.Round, alpha = .85f) }
    // Lamps: one lights for each shot that pops nothing; when all are lit the dock comes down a row.
    val n2 = r.every; val lit = v.misses.coerceAtMost(n2); val gap = u * .52f; val x0 = w / 2 - gap * (n2 - 1) / 2; val ly = top + bh * .5f
    drawRoundRect(Color(0xFF2A1C14), Offset(x0 - u * .36f, ly - u * .22f), Size(gap * (n2 - 1) + u * .72f, u * .44f), CornerRadius(u * .22f))
    drawRoundRect(Color.White.copy(alpha = .15f), Offset(x0 - u * .36f, ly - u * .22f), Size(gap * (n2 - 1) + u * .72f, u * .44f), CornerRadius(u * .22f), style = Stroke(u * .025f))
    for (i in 0 until n2) { val c = Offset(x0 + gap * i, ly); val on = i < lit; val warn = lit >= n2 - 1
        val glow = if (warn) Color(0xFFFF5A4A) else Color(0xFF7CF0FF)
        if (on) drawCircle(SafeBrush.radialGradient(listOf(glow.copy(alpha = .75f), Color.Transparent), c, u * .45f), u * .45f, c)
        drawCircle(if (on) glow else Color(0xFF4A3A30), u * .13f, c); drawCircle(Color.White, u * .05f, c - Offset(u * .04f, u * .04f), alpha = if (on) .9f else .25f) }
    if (v.dockFlash > 0f) drawRect(Color.White, Offset(0f, top), Size(w, bh), alpha = v.dockFlash * .55f)
    drawRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = .28f), Color.Transparent), railY, railY + u * .5f), Offset(0f, railY), Size(w, u * .5f))
}

/** The line not to cross: a dotted rope, red and pulsing when bubbles get close. */
private fun DrawScope.drawBubbleCannonLine(u: Float, at: (Float, Float) -> Offset, danger: Float, t: Float) {
    val y = BubbleCannonRules.DANGER; val hot = danger > .55f
    drawLine(if (hot) Color(0xFFFF5A6A) else Color.White, at(.25f, y), at(BubbleCannonRules.COLS - .25f, y), u * .06f, StrokeCap.Round, alpha = if (hot) .55f + .35f * sin(t * 7f) else .3f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(u * .22f, u * .22f)))
    for (x in listOf(.25f, BubbleCannonRules.COLS - .25f)) { val c = at(x, y); drawCircle(if (hot) Color(0xFFFF6A5A) else Color(0xFFFFF0D8), u * .14f, c); drawCircle(Color.White, u * .05f, c - Offset(u * .04f, u * .04f), alpha = .8f) }
}

/** The submarine at the foot: hull, porthole with the next bubble, the turret that turns to the aim, and the loaded bubble. */
private fun DrawScope.drawBubbleCannonSub(r: BubbleCannonRun, v: BubbleCannonView, sprites: MatchSprites, dark: Boolean, u: Float, at: (Float, Float) -> Offset, t: Float, px: Int) {
    val bob = sin(t * 1.6f) * u * .05f
    val hc = at(BubbleCannonRules.CX, BubbleCannonRules.CY + .62f) + Offset(0f, bob); val hw = u * 2.75f; val hh = u * .78f
    drawOval(Color.Black, Offset(hc.x - hw * .95f, hc.y + hh * .62f - bob), Size(hw * 1.9f, hh * .55f), alpha = .3f)
    // Tail fins and the propeller at the back (right).
    val tail = hc + Offset(hw * .92f, 0f)
    val fin = Path().apply { moveTo(tail.x - u * .3f, tail.y - u * .1f); lineTo(tail.x + u * .55f, tail.y - u * .75f); lineTo(tail.x + u * .55f, tail.y + u * .75f); lineTo(tail.x - u * .3f, tail.y + u * .1f); close() }
    drawPath(fin, Brush.verticalGradient(listOf(Color(0xFF3FC3C0), Color(0xFF1C7C86)), tail.y - u * .75f, tail.y + u * .75f))
    val spin = t * 9f; for (k in 0 until 3) { val a = spin + k * 2.094f; drawOval(Color(0xFFE8C062), Offset(tail.x + u * .62f - u * .09f, tail.y - u * .5f * abs(cos(a)) ), Size(u * .18f, u * .5f * abs(cos(a)) * 2f).let { Size(it.width, it.height.coerceAtLeast(1f)) }, alpha = .85f) }
    drawCircle(Color(0xFFB88A2A), u * .1f, tail + Offset(u * .62f, 0f))
    // Hull.
    val body = RoundRect(hc.x - hw, hc.y - hh, hc.x + hw, hc.y + hh, CornerRadius(hh, hh))
    val hull = Path().apply { addRoundRect(body) }
    drawPath(hull, Brush.verticalGradient(listOf(Color(0xFFFFB08A), Color(0xFFFF7A4E), Color(0xFFE0502F), Color(0xFF9A2E1C)), hc.y - hh, hc.y + hh))
    // A teal band with rivets.
    drawRect(Brush.verticalGradient(listOf(Color(0xFF5ADBD2), Color(0xFF1F8C92)), hc.y + hh * .05f, hc.y + hh * .42f), Offset(hc.x - hw + hh * .35f, hc.y + hh * .05f), Size(hw * 2f - hh * .7f, hh * .37f))
    for (i in 0 until 11) { val x = hc.x - hw + hh * .6f + i * (hw * 2f - hh * 1.2f) / 10f; drawCircle(Color(0xFF0E4E55), u * .05f, Offset(x, hc.y + hh * .24f)); drawCircle(Color.White, u * .02f, Offset(x - u * .015f, hc.y + hh * .2f), alpha = .6f) }
    drawPath(hull, Color(0xFF5A1A10), style = Stroke(u * .05f), alpha = .5f)
    drawLine(Color.White, Offset(hc.x - hw * .78f, hc.y - hh * .62f), Offset(hc.x + hw * .55f, hc.y - hh * .62f), u * .1f, StrokeCap.Round, alpha = .4f)
    // Two small portholes at the back.
    for (k in 0..1) { val p = hc + Offset(hw * (.42f + k * .26f), -hh * .18f); drawCircle(Color(0xFFE8B84A), u * .24f, p); drawCircle(SafeBrush.radialGradient(listOf(Color(0xFF9FF0FF), Color(0xFF1E6A9A)), p - Offset(u * .06f, u * .06f), u * .22f), u * .17f, p); drawCircle(Color.White, u * .05f, p - Offset(u * .06f, u * .06f), alpha = .8f) }
    // The turret: a brass collar, the barrel turning to the aim, and a glass dome over the loaded bubble.
    val c = at(BubbleCannonPivot.x, BubbleCannonPivot.y) + Offset(0f, bob); val a = v.angle; val dir = Offset(cos(a), -sin(a)); val back = v.recoil * v.recoil * u * .35f
    drawBubbleCannonBarrel(c - dir * back, dir, u)
    drawOval(Brush.verticalGradient(listOf(Color(0xFFFFE6A0), Color(0xFFC08A2A), Color(0xFF7A5210)), c.y - u * .1f, c.y + u * .5f), Offset(c.x - u * 1.0f, c.y - u * .05f), Size(u * 2f, u * .55f))
    drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFBFF6FF).copy(alpha = .55f), Color(0xFF2B7FA8).copy(alpha = .55f)), c - Offset(u * .25f, u * .3f), u * 1.1f), u * .72f, c)
    if (!r.finished) {
        val sw = v.swap; val nc = at(BubbleCannonNextAt.x, BubbleCannonNextAt.y) + Offset(0f, bob)
        if (!v.busy) drawBubbleCannonSprite(sprites, r.load, c + (nc - c) * sw, px, u * (1f - .2f * sw), dark, 0f)
    }
    drawArc(Color.White, 200f, 70f, false, c - Offset(u * .6f, u * .6f), Size(u * 1.2f, u * 1.2f), style = Stroke(u * .07f, cap = StrokeCap.Round), alpha = .55f)
    drawCircle(Color(0xFF7A5210), u * .72f, c, style = Stroke(u * .05f), alpha = .6f)
    // The next bubble, in a big porthole at the front: tap it to swap.
    val nc = at(BubbleCannonNextAt.x, BubbleCannonNextAt.y) + Offset(0f, bob)
    drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFFFF0B8), Color(0xFFD9A23A), Color(0xFF8A5E14)), nc - Offset(u * .2f, u * .2f), u * .75f), u * .6f, nc)
    for (k in 0 until 8) { val q = nc + Offset(cos(k * .785f), sin(k * .785f)) * (u * .52f); drawCircle(Color(0xFF6A4410), u * .035f, q) }
    drawCircle(SafeBrush.radialGradient(listOf(Color(0xFF7FD8F0), Color(0xFF14507A)), nc - Offset(u * .1f, u * .1f), u * .5f), u * .45f, nc)
    if (!r.finished) drawBubbleCannonSprite(sprites, r.next, nc + (c - nc) * v.swap, px, u * (.74f + .26f * v.swap), dark, 0f)
    drawArc(Color.White, 205f, 55f, false, nc - Offset(u * .38f, u * .38f), Size(u * .76f, u * .76f), style = Stroke(u * .05f, cap = StrokeCap.Round), alpha = .6f)
    // A little curved arrow from the window to the turret says they swap.
    val from = nc + Offset(u * .15f, -u * .68f); val to = c + Offset(-u * .78f, u * .05f); val bend = Offset((from.x + to.x) / 2 - u * .35f, min(from.y, to.y) - u * .45f)
    drawPath(Path().apply { moveTo(from.x, from.y); quadraticTo(bend.x, bend.y, to.x, to.y) }, Color.White, style = Stroke(u * .06f, cap = StrokeCap.Round), alpha = .65f)
    val tip = (to - bend).let { it / it.getDistance().coerceAtLeast(.01f) }; val sd = Offset(-tip.y, tip.x)
    drawLine(Color.White, to, to - tip * (u * .2f) + sd * (u * .13f), u * .06f, StrokeCap.Round, alpha = .65f); drawLine(Color.White, to, to - tip * (u * .2f) - sd * (u * .13f), u * .06f, StrokeCap.Round, alpha = .65f)
}

/** A teal barrel with brass bands and a flared brass mouth, from [base] along [dir]. */
private fun DrawScope.drawBubbleCannonBarrel(base: Offset, dir: Offset, u: Float) {
    val side = Offset(-dir.y, dir.x); val len = u * 1.95f; val tip = base + dir * len
    fun quad(a: Offset, b: Offset, wa: Float, wb: Float) = Path().apply { val p1 = a + side * wa; val p2 = b + side * wb; val p3 = b - side * wb; val p4 = a - side * wa; moveTo(p1.x, p1.y); lineTo(p2.x, p2.y); lineTo(p3.x, p3.y); lineTo(p4.x, p4.y); close() }
    drawPath(quad(base + dir * (u * .1f) + Offset(u * .08f, u * .12f), tip + Offset(u * .08f, u * .12f), u * .44f, u * .4f), Color.Black, alpha = .22f)
    drawPath(quad(base, tip - dir * (u * .28f), u * .42f, u * .36f), Brush.linearGradient(listOf(Color(0xFF9EF3EA), Color(0xFF34B8B6), Color(0xFF136870), Color(0xFF1E8A8E)), base + side * (u * .42f), base - side * (u * .42f)))
    val gold = Brush.linearGradient(listOf(Color(0xFFFFF3C0), Color(0xFFE2A93E), Color(0xFF8A5A12)), base + side * (u * .5f), base - side * (u * .5f))
    drawPath(quad(tip - dir * (u * .32f), tip, u * .42f, u * .52f), gold)
    drawLine(Color(0xFF3A2208), tip - side * (u * .49f), tip + side * (u * .49f), u * .06f, alpha = .45f)
    for (k in listOf(.42f, .66f)) { val p = base + dir * (len * k); val wdt = u * (.45f - k * .1f); drawPath(quad(p - dir * (u * .06f), p + dir * (u * .06f), wdt, wdt), gold) }
    drawLine(Color.White, base + side * (u * .22f) + dir * (u * .35f), tip + side * (u * .2f) - dir * (u * .42f), u * .07f, StrokeCap.Round, alpha = .45f)
}

// ==================== BUBBLES ====================

private fun DrawScope.drawBubbleCannonSprite(sprites: MatchSprites, value: Int, c: Offset, px: Int, size: Float, dark: Boolean, gloom: Float, alpha: Float = 1f) {
    val img = sprites.get("bcb$value", px * 2, px * 2) { drawBubbleCannonBubble(Offset(this.size.width / 2, this.size.height / 2), this.size.width / 4.1f, value) }
    putSprite(img, c, size * 2f, size * 2f, alpha)
    if (gloom > 0f) drawCircle(Color(0xFF101828), size * .5f, c, alpha = gloom * .55f * alpha)
}

/** One glossy bubble of radius [r], lit from the upper left, with a soapy sheen, its own sea sign and a soft shadow. */
private fun DrawScope.drawBubbleCannonBubble(c: Offset, r: Float, colour: Int) {
    drawCircle(Color.Black, r * 1.0f, c + Offset(r * .07f, r * .13f), alpha = .26f)
    if (colour == BubbleCannonRules.ROCK) {
        drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFD6D2C6), Color(0xFF8E8A80), Color(0xFF4E4A44)), c - Offset(r * .35f, r * .4f), r * 1.5f), r, c)
        for (k in 0 until 7) { val a = k * 2.4f; val p = c + Offset(cos(a), sin(a)) * (r * (.3f + .45f * ((k * 37) % 10) / 10f)); drawCircle(Color(0xFF3A3630), r * .09f, p, alpha = .5f); drawCircle(Color.White, r * .05f, p - Offset(r * .03f, r * .03f), alpha = .4f) }
        // Barnacles.
        for (k in 0 until 3) { val p = c + Offset(cos(k * 2.1f + .6f), sin(k * 2.1f + .6f)) * (r * .55f); drawCircle(Color(0xFFF4EEDD), r * .16f, p); drawCircle(Color(0xFF6A6458), r * .07f, p) }
        drawLine(Color(0xFF2E2A26), c + Offset(-r * .2f, -r * .6f), c + Offset(r * .05f, -r * .1f), r * .06f, alpha = .6f); drawLine(Color(0xFF2E2A26), c + Offset(r * .05f, -r * .1f), c + Offset(-r * .1f, r * .3f), r * .05f, alpha = .6f)
        drawCircle(Color.Black, r, c, style = Stroke(r * .05f), alpha = .3f)
        return
    }
    val ink = bubbleCannonInk(colour)
    drawCircle(SafeBrush.radialGradient(listOf(lerp(ink, Color.White, .62f), lerp(ink, Color.White, .12f), ink, lerp(ink, Color.Black, .42f)), c - Offset(r * .34f, r * .4f), r * 1.55f), r, c)
    // A thin soapy sheen that shifts round the edge.
    drawCircle(Brush.sweepGradient(listOf(Color(0x3300FFFF), Color(0x33FF66CC), Color(0x33FFFF66), Color(0x3366FF99), Color(0x3300FFFF)), c), r * .96f, c, style = Stroke(r * .14f))
    // Light passing through gathers at the lower right.
    drawArc(lerp(ink, Color.White, .55f), 10f, 85f, false, c - Offset(r * .74f, r * .74f), Size(r * 1.48f, r * 1.48f), style = Stroke(r * .13f, cap = StrokeCap.Round), alpha = .65f)
    drawBubbleCannonSign(colour, c + Offset(r * .03f, r * .1f), r * .4f, lerp(ink, Color.Black, .45f), .45f)
    drawBubbleCannonSign(colour, c + Offset(0f, r * .06f), r * .4f, Color.White, .7f)
    drawCircle(lerp(ink, Color.Black, .5f), r, c, style = Stroke(r * .05f), alpha = .45f)
    rotate(-35f, c - Offset(r * .36f, r * .46f)) { drawOval(Brush.verticalGradient(listOf(Color.White.copy(alpha = .95f), Color.White.copy(alpha = .35f)), c.y - r * .62f, c.y - r * .28f), Offset(c.x - r * .7f, c.y - r * .62f), Size(r * .66f, r * .34f)) }
    drawCircle(Color.White, r * .08f, c + Offset(r * .34f, -r * .5f), alpha = .75f)
}

/** The sign inside a bubble, about 2 [s] across. */
private fun DrawScope.drawBubbleCannonSign(colour: Int, c: Offset, s: Float, ink: Color, alpha: Float) {
    val p = Path()
    when (colour) {
        1 -> { for (k in 0 until 10) { val a = k * PI.toFloat() / 5 - PI.toFloat() / 2; val rr = if (k % 2 == 0) s * 1.0f else s * .42f; val q = c + Offset(cos(a), sin(a)) * rr; if (k == 0) p.moveTo(q.x, q.y) else p.lineTo(q.x, q.y) }; p.close(); drawPath(p, ink, alpha = alpha) }
        2 -> { p.moveTo(c.x, c.y + s * .85f); p.lineTo(c.x - s * .95f, c.y - s * .15f); p.cubicTo(c.x - s * .8f, c.y - s * 1.05f, c.x + s * .8f, c.y - s * 1.05f, c.x + s * .95f, c.y - s * .15f); p.close(); drawPath(p, ink, alpha = alpha)
            if (ink != Color.White) Unit else for (k in -2..2) drawLine(Color.Black, Offset(c.x, c.y + s * .7f), Offset(c.x + k * s * .36f, c.y - s * (.72f - abs(k) * .1f)), s * .09f, alpha = .18f) }
        3 -> { p.moveTo(c.x - s * .8f, c.y + s * .8f); p.cubicTo(c.x - s * .95f, c.y - s * .3f, c.x - s * .1f, c.y - s * .95f, c.x + s * .85f, c.y - s * .9f); p.cubicTo(c.x + s * .95f, c.y + s * .05f, c.x + s * .3f, c.y + s * .85f, c.x - s * .8f, c.y + s * .8f); p.close(); drawPath(p, ink, alpha = alpha)
            if (ink == Color.White) drawLine(Color.Black, c + Offset(-s * .6f, s * .6f), c + Offset(s * .55f, -s * .55f), s * .1f, alpha = .16f) }
        4 -> { p.moveTo(c.x + s * .9f, c.y); p.cubicTo(c.x + s * .45f, c.y - s * .62f, c.x - s * .35f, c.y - s * .55f, c.x - s * .55f, c.y); p.cubicTo(c.x - s * .35f, c.y + s * .55f, c.x + s * .45f, c.y + s * .62f, c.x + s * .9f, c.y); p.close()
            p.moveTo(c.x - s * .45f, c.y); p.lineTo(c.x - s * 1.0f, c.y - s * .5f); p.lineTo(c.x - s * 1.0f, c.y + s * .5f); p.close(); drawPath(p, ink, alpha = alpha)
            if (ink == Color.White) drawCircle(Color.Black, s * .12f, c + Offset(s * .45f, -s * .1f), alpha = .4f) }
        5 -> { drawCircle(ink, s * .5f, c, alpha = alpha); drawCircle(ink, s * .9f, c, style = Stroke(s * .16f), alpha = alpha) }
        else -> { val q = Path(); var first = true; var a = 0f
            while (a < 4.2f * PI.toFloat()) { val rr = s * (.95f - a / (4.2f * PI.toFloat()) * .85f); val pt = c + Offset(cos(a), sin(a)) * rr; if (first) { q.moveTo(pt.x, pt.y); first = false } else q.lineTo(pt.x, pt.y); a += .18f }
            drawPath(q, ink, style = Stroke(s * .24f, cap = StrokeCap.Round, join = StrokeJoin.Round), alpha = alpha) }
    }
}

// ==================== COVER AND GUIDE ====================

internal val BubbleCannonCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    val w = size.width; val h = size.height; val u = min(w * .86f / 7.2f, h * .86f / 5f); val ox = w / 2 - u * 3.6f; val oy = h / 2 - u * 2.5f
    val rows = listOf(listOf(1, 1, 4, 4, 2, 2, 3), listOf(3, 1, 4, 2, 5, 5), listOf(3, 3, 6, 6, 5, 0, 0))
    for ((r, line) in rows.withIndex()) for ((c, v) in line.withIndex()) if (v != 0) drawBubbleCannonBubble(Offset(ox + (c + .5f + if (r % 2 == 1) .5f else 0f) * u, oy + (r * .87f + .5f) * u), u * .5f, v)
    val c = Offset(w / 2, oy + u * 4.5f); val dir = Offset(.4f, -.916f)
    for (j in 1..6) drawCircle(bubbleCannonInk(4), u * (.13f - j * .01f), c + dir * (u * (1.6f + j * .42f)), alpha = 1f - j / 8f)
    val hull = RoundRect(c.x - u * 1.9f, c.y - u * .05f, c.x + u * 1.9f, c.y + u * .95f, CornerRadius(u * .5f))
    drawBubbleCannonBarrel(c, dir, u * .82f)
    drawPath(Path().apply { addRoundRect(hull) }, Brush.verticalGradient(listOf(Color(0xFFFFB08A), Color(0xFFFF7A4E), Color(0xFF9A2E1C)), hull.top, hull.bottom))
    drawRect(Color(0xFF2FA9AC), Offset(c.x - u * 1.6f, c.y + u * .45f), Size(u * 3.2f, u * .22f))
    drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFBFF6FF), Color(0xFF2B7FA8)), c - Offset(u * .15f, u * .2f), u * .7f), u * .55f, c, alpha = .8f)
    drawBubbleCannonBubble(c, u * .4f, 4)
}

private fun DrawScope.bubbleCannonDemo(t: Float): Pair<Float, Offset> {
    val u = min(size.width / BubbleCannonRules.COLS, size.height / 7.6f); val ox = (size.width - u * BubbleCannonRules.COLS) / 2
    drawRect(Brush.verticalGradient(if (Look.dark) listOf(Color(0xFF1A4F78), Color(0xFF081C3C)) else listOf(Color(0xFF6FE0EC), Color(0xFF1774B4))))
    for (i in 0 until 3) { val x = size.width * (.15f + i * .33f) + sin(t * .4f + i) * u * .5f; drawPath(Path().apply { moveTo(x, 0f); lineTo(x + u * .8f, 0f); lineTo(x + u * 2.6f, size.height); lineTo(x + u * 1.6f, size.height); close() }, Color.White.copy(alpha = .1f)) }
    drawPath(Path().apply { moveTo(0f, size.height - u * .55f); cubicTo(size.width * .3f, size.height - u * .9f, size.width * .7f, size.height - u * .35f, size.width, size.height - u * .7f); lineTo(size.width, size.height); lineTo(0f, size.height); close() }, Brush.verticalGradient(if (Look.dark) listOf(Color(0xFF4C5A7A), Color(0xFF2E3654)) else listOf(Color(0xFFF6DFA6), Color(0xFFD8AE68)), size.height - u, size.height))
    drawBubbleCannonWeed(Offset(u * .4f, size.height - u * .4f), u * 2.6f, u, t, if (Look.dark) Color(0xFF1C5E52) else Color(0xFF2E9E6A), true)
    drawBubbleCannonWeed(Offset(size.width - u * .4f, size.height - u * .4f), u * 2.2f, u, t + 1f, if (Look.dark) Color(0xFF1C5E52) else Color(0xFF2E9E6A), false)
    drawRect(Brush.verticalGradient(listOf(Color(0xFFB27848), Color(0xFF6A3E20))), Offset.Zero, Size(size.width, u * .5f))
    return u to Offset(ox, u * .5f)
}

private fun DrawScope.bubbleCannonDemoSub(c: Offset, u: Float, angle: Float, load: Int) {
    val dir = Offset(cos(angle), -sin(angle)); drawBubbleCannonBarrel(c, dir, u * .9f)
    val hull = RoundRect(c.x - u * 2f, c.y - u * .05f, c.x + u * 2f, c.y + u * 1.1f, CornerRadius(u * .55f))
    drawPath(Path().apply { addRoundRect(hull) }, Brush.verticalGradient(listOf(Color(0xFFFFB08A), Color(0xFFFF7A4E), Color(0xFF9A2E1C)), hull.top, hull.bottom))
    drawRect(Color(0xFF2FA9AC), Offset(c.x - u * 1.7f, c.y + u * .5f), Size(u * 3.4f, u * .24f))
    drawCircle(Color(0xFF7FD8F0), u * .62f, c, alpha = .6f); drawBubbleCannonBubble(c, u * .45f, load)
}

internal val BubbleCannonGuide = arcadeGuide(
    GuidePage("Drag to aim", "Drag anywhere. The dotted line shows the way, off a wall too. Let go to fire.", 3.2f) { t, _ ->
        val (u, o) = bubbleCannonDemo(t); for (c in 0 until 10) drawBubbleCannonBubble(o + Offset((c + .5f) * u, u * .5f), u * .5f, 1 + (c / 3) % 3)
        val cn = Offset(size.width / 2, size.height - u * 1.25f); val a = 1.12f + .32f * sin(t * 1.5f); var p = cn; var d = Offset(cos(a), -sin(a))
        for (j in 1..16) { p += d * (u * .55f); if (p.x < o.x + u * .5f || p.x > o.x + u * 9.5f) d = Offset(-d.x, d.y); if (p.y < o.y + u * 1.3f) break; drawCircle(bubbleCannonInk(2), u * .11f, p, alpha = 1f - j / 18f); drawCircle(Color.White, u * .045f, p, alpha = 1f - j / 18f) }
        bubbleCannonDemoSub(cn, u, a, 2)
        drawFinger(cn + Offset(cos(a), -sin(a)) * (u * 3.4f), u * 1.1f, 1f, true)
    },
    GuidePage("Three or more pop", "Land a bubble on two or more of its colour and they burst. Each colour has its own sign.", 3f) { t, _ ->
        val (u, o) = bubbleCannonDemo(t); val y = o.y + u * 2.6f
        val popped = t > 1.3f
        for (c in 0 until 2) if (!popped) drawBubbleCannonBubble(o + Offset((3.5f + c) * u, y), u * .5f, 4) else { val k = ((t - 1.3f) / .35f).coerceIn(0f, 1f); if (k < 1f) drawCircle(lerp(bubbleCannonInk(4), Color.White, .5f), u * (.5f + k * .6f), o + Offset((3.5f + c) * u, y), style = Stroke(u * .09f * (1 - k))) }
        for (c in listOf(1, 2, 7, 8)) drawBubbleCannonBubble(o + Offset((c + .5f) * u, y), u * .5f, if (c < 4) 1 else 3)
        if (!popped) { val k = (t / 1.3f).coerceIn(0f, 1f); drawBubbleCannonBubble(o + Offset(5.5f * u, y + (1f - k) * u * 4.2f), u * .5f, 4) }
    },
    GuidePage("Cut them loose", "Bubbles that no longer hang from the dock fall away, for extra points. Clear them all to win.", 3.2f) { t, _ ->
        val (u, o) = bubbleCannonDemo(t)
        if (t < 1.2f) drawBubbleCannonBubble(o + Offset(5f * u, u * .5f), u * .5f, 2)
        val fall = if (t > 1.2f) (t - 1.2f) * (t - 1.2f) * 9f else 0f
        for (j in 0..3) drawBubbleCannonBubble(o + Offset((4.5f + (j % 2)) * u, u * (1.37f + j * .87f) + fall * u), u * .5f, if (j % 2 == 0) 5 else 6)
    },
    GuidePage("Mind the dock", "A shot that pops nothing lights a lamp. When all are lit the dock comes down. Keep bubbles above the line.", 3.2f) { t, _ ->
        val (u, o) = bubbleCannonDemo(t); val n = min(7, (t * 2.6f).toInt()); val down = if (n >= 7) min(1f, (t - 2.7f) * 4f) * u * .87f else 0f
        drawRect(Brush.verticalGradient(listOf(Color(0xFFD29A62), Color(0xFF5E3A20))), Offset.Zero, Size(size.width, u * 1.1f + down))
        for (i in 0 until 7) drawCircle(if (i < n) (if (n >= 6) Color(0xFFFF5A4A) else Color(0xFF7CF0FF)) else Color(0xFF4A3A30), u * .15f, Offset(size.width / 2 + (i - 3f) * u * .55f, u * .7f + down))
        for (c in 0 until 10) drawBubbleCannonBubble(o + Offset((c + .5f) * u, u * 1.1f + down), u * .5f, 1 + c % 5)
        drawLine(Color(0xFFFF5A6A), Offset(o.x, size.height - u * 1.4f), Offset(o.x + u * 10f, size.height - u * 1.4f), u * .07f, alpha = .7f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(u * .22f, u * .22f)))
    }
)

/** Waits on the screen's own frames rather than a timer thread, so it keeps pace with the game and never races drawing. */
private suspend fun bubbleCannonWait(ms: Long) { val t0 = withFrameMillis { it }; while (withFrameMillis { it } - t0 < ms) Unit }
