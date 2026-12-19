package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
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
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** A town's colours: grass, pavement, road, and its roofs. */
private class HoleTown(val grass: Color, val walk: Color, val road: Color, val roofs: List<Color>, val walls: List<Color>, val name: String)
private val HoleTowns = listOf(
    HoleTown(Color(0xFF9ED98A), Color(0xFFE9E4DA), Color(0xFF6E7480), listOf(Color(0xFFE2574C), Color(0xFF3F8FD8), Color(0xFFF2A93B), Color(0xFF5FB87A), Color(0xFF9C6ADE), Color(0xFFEB7FA8)), listOf(Color(0xFFFFF4E2), Color(0xFFF3E1C7), Color(0xFFE5EEF7)), "Green Town"),
    HoleTown(Color(0xFFF2DCA0), Color(0xFFF7EEDC), Color(0xFF7A6E68), listOf(Color(0xFFD9653B), Color(0xFF2FA3A8), Color(0xFFE8B84A), Color(0xFFC0475A), Color(0xFF6A8CD8), Color(0xFF8BBF5A)), listOf(Color(0xFFFFF2DE), Color(0xFFF7DCC0), Color(0xFFFCE9D8)), "Sun Bay"),
    HoleTown(Color(0xFFEAF2F8), Color(0xFFD4DCE6), Color(0xFF5E6878), listOf(Color(0xFFB8435A), Color(0xFF3B6FB6), Color(0xFF7A5BB0), Color(0xFF2E8A7A), Color(0xFFD08A3A), Color(0xFF4A4E66)), listOf(Color(0xFFFFFFFF), Color(0xFFF0EEF6), Color(0xFFE6EEF6)), "Snow Hill"),
    HoleTown(Color(0xFFB8E28E), Color(0xFFEDE6F0), Color(0xFF6A6478), listOf(Color(0xFFFF8A65), Color(0xFF4DB6AC), Color(0xFFFFD54F), Color(0xFFBA68C8), Color(0xFF64B5F6), Color(0xFFE57373)), listOf(Color(0xFFFFF8F0), Color(0xFFF6EAF4), Color(0xFFEAF4F0)), "Blossom End")
)
private val HoleRims = listOf(Color(0xFF4FC3F7), Color(0xFFFF7043), Color(0xFFAB47BC), Color(0xFFFFCA28))

private class HoleFall(val thing: Int, val who: Int, val x: Float, val y: Float) { var age = 0f }
private class HoleView {
    val motes = Motes(200); var time = 0f; var camX = HoleRules.W / 2; var camY = HoleRules.H * .62f; var zoom = 8.5f; var pulse = 0f; var grew = 0f
    val falls = ArrayList<HoleFall>(); var stick: Offset? = null; var stickNow: Offset? = null; var order: List<Int> = emptyList(); var orderTown = -1
}

@Composable
internal fun HoleGobbleGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { HoleGobbleBoard(game, state, store, endless) }
}

@Composable
private fun HoleGobbleBoard(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val best = remember(session) { store.statsFor(game).bestScore }
    val saved = rememberSavedGame<HoleState>(store, game.id, session) { it.isUsable && it.endless == endless && (endless || it.level == level) }
    var run by remember(session) { mutableStateOf(HoleRun(saved ?: HoleRules.new(level, endless, Random.nextInt(1, 1_000_000)))) }
    val clock = remember(session) { GameClock() }; val view = remember(session) { HoleView().also { it.camX = run.state.me.x; it.camY = run.state.me.y; it.zoom = holeZoom(run.state.me.r) } }; val ink = rememberTextMeasurer()
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val dark = Look.dark
    var finished by remember(session) { mutableStateOf(false) }; var points by remember(session) { mutableIntStateOf(run.state.points) }; var share by remember(session) { mutableFloatStateOf(run.share) }
    var secs by remember(session) { mutableIntStateOf(run.left.toInt()) }; var town by remember(session) { mutableIntStateOf(run.state.town) }
    var cheer by remember(session) { mutableStateOf<String?>(null) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { points; secs; town; run.toState() }
    fun shout(s: String, ms: Long = 1000) { scope.launch { cheer = s; holeWait(ms); if (cheer == s) cheer = null } }
    val goal = HoleRules.goal(level)
    var lastTick by remember(session) { mutableIntStateOf(99) }

    fun react() {
        var bites = 0
        for (e in run.events) when (e.event) {
            HoleEvent.EAT -> { bites++; val t = run.things[e.thing]; view.falls += HoleFall(e.thing, 0, run.state.me.x, run.state.me.y); view.pulse = 1f
                if (bites <= 2) store.playClip(if (t.size > .8f) "hole_big.wav" else "hole_gulp.wav", min(9, (t.size * 8f).toInt()), if (t.size > .8f) .6f else .4f)
                if (t.size > .8f) haptic.performHapticFeedback(HapticFeedbackType.LongPress) else if (bites == 1) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
            HoleEvent.RIVAL_EAT -> view.falls += HoleFall(e.thing, e.who, run.state.rivals[e.who - 1].x, run.state.rivals[e.who - 1].y)
            HoleEvent.GROW -> { view.grew = 1f; store.playClip("hole_grow.wav", 0, .5f); shout(holeGrowWords(e.count), 1100) }
            HoleEvent.SWALLOW -> { store.playClip("hole_big.wav", 0, .7f); haptic.performHapticFeedback(HapticFeedbackType.LongPress); shout("Gobbled a rival!", 1100) }
            HoleEvent.TOWN -> { town = run.state.town; view.falls.clear(); view.orderTown = -1; store.playEffect(FoleyEffect.SUGAR_SPECIAL); store.updateVaultBestScore(game, run.state.points); shout("On to ${HoleTowns[(run.state.town - 1) % HoleTowns.size].name}!", 1600) }
            HoleEvent.GOAL -> { finished = true; store.playEffect(FoleyEffect.SUGAR_SPECIAL); haptic.performHapticFeedback(HapticFeedbackType.LongPress); shout("Town gobbled!", 1500); val s = run.toState(); val stars = run.stars(); scope.launch { holeWait(1600); store.recordVaultWin(game, s.points, "Level $level gobbled!", stars) } }
            HoleEvent.TIME -> { finished = true; store.playClip("hole_time.wav", 0, .55f); val pc = (run.share * 100).toInt(); scope.launch { holeWait(1200); store.recordVaultLoss(game, "Time is up", "You gobbled $pc% of the town; ${(goal * 100).toInt()}% wins it. Try again and go for the big things sooner.") } }
        }
        run.events.clear(); points = run.state.points; share = run.share
    }

    fun stepView(dt: Float) {
        view.time += dt; view.motes.step(dt); view.pulse = max(0f, view.pulse - dt * 5f); view.grew = max(0f, view.grew - dt * 1.5f)
        val me = run.state.me; view.camX += (me.x - view.camX) * min(1f, dt * 6f); view.camY += (me.y - view.camY) * min(1f, dt * 6f); view.zoom += (holeZoom(me.r) - view.zoom) * min(1f, dt * 2f)
        for (f in view.falls) f.age += dt; view.falls.removeAll { it.age > .5f }
        val left = run.left.toInt(); if (left != secs) { secs = left; if (!endless && left in 1..10 && left < lastTick && !finished) { lastTick = left; store.playClip("hole_tick.wav", 0, .35f) } }
    }
    RunClock(clock, alive = state.activeOutcome == null, onFrame = { dt -> stepView(dt) }) { if (!finished) { run.step(1f / clock.hz); if (run.events.isNotEmpty()) react() } }

    ArcadeTable(tall = .5f..0.8f, wide = .5f..0.7f,
        top = { m, wide -> if (endless) GoalCard(m, if (wide) "Score" else "Score  ·  Best ${max(best, points)}", "$points", min(1f, share / .8f), "${(share * 100).toInt()}%", "town")
            else GoalCard(m, "Level $level  ·  Gobble ${(goal * 100).toInt()}%", "${(share * 100).toInt()}%", min(1f, share / goal), "${secs / 60}:${(secs % 60).toString().padStart(2, '0')}", "left", low = secs <= 10) },
        tools = { m, wide -> ToolGrid(m, wide,
            { ToolTile(it, Icons.Rounded.Replay, "Start again", ready = !finished) { store.playTap(); run = HoleRun(HoleRules.new(level, endless, Random.nextInt(1, 1_000_000))); view.falls.clear(); view.orderTown = -1; view.camX = run.state.me.x; view.camY = run.state.me.y; points = 0; share = 0f; lastTick = 99; town = 1; clock.pause() } },
            { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !finished) }) }
    ) { _ ->
        val shape = RoundedCornerShape(28.dp)
        val keys = remember { HashSet<Int>() }
        fun keyDir() { run.dirX = (if (3 in keys) 1f else 0f) - (if (2 in keys) 1f else 0f); run.dirY = (if (1 in keys) 1f else 0f) - (if (0 in keys) 1f else 0f) }
        Box(Modifier.fillMaxSize().clip(shape).border(3.dp, Look.Cream, shape)
            .arcadeKeys { k, d -> val i = when (k) { in UpKeys -> 0; in DownKeys -> 1; in LeftKeys -> 2; in RightKeys -> 3; else -> -1 }; if (i < 0) false else { if (d) { keys += i; clock.go() } else keys -= i; keyDir(); true } }
            .semantics { contentDescription = "Hole gobble. Drag anywhere to steer the hole round the town; things small enough fall in and the hole grows. ${(share * 100).toInt()} percent of the town gobbled." }
            .pointerInput(session) { awaitEachGesture {
                val d = awaitFirstDown(); d.consume(); clock.go(); view.stick = d.position; view.stickNow = d.position
                val reach = size.width * .14f
                val deadZone = 4.dp.toPx()
                try {
                    while (true) {
                        val finger = awaitPointerEvent().changes.firstOrNull { it.id == d.id } ?: break
                        if (!finger.pressed || finger.isConsumed) break
                        view.stickNow = finger.position
                        val delta = finger.position - d.position
                        val length = delta.getDistance()
                        // Returning to the centre must stop the hole even before lift.
                        val gain = if (length > deadZone) 1f / max(reach, length) else 0f
                        run.dirX = delta.x * gain
                        run.dirY = delta.y * gain
                        finger.consume()
                    }
                } finally {
                    view.stick = null
                    view.stickNow = null
                    keyDir()
                }
            } }
        ) {
            Canvas(Modifier.fillMaxSize()) { clock.frame; drawHoleScene(run, view, dark, ink, endless) }
            StartCard(clock, "Drag to steer", "Eat smaller things", show = !finished && !clock.ran, at = BiasAlignment(0f, -.5f))
        }
        Box(Modifier.align(Alignment.TopCenter).padding(top = 64.dp)) { Cheer(cheer) }
    }
}

private fun holeZoom(r: Float) = (6.5f + r * 5.2f).coerceIn(7f, 21f)
private fun holeGrowWords(top: Int) = when (HoleKind.entries[top]) {
    HoleKind.BENCH, HoleKind.BIKE, HoleKind.LAMP -> "Bikes and benches!"; HoleKind.BUSH, HoleKind.TREE -> "Trees now!"; HoleKind.CAR, HoleKind.STALL -> "Cars fit!"; HoleKind.VAN -> "Vans too!"
    HoleKind.BUS -> "Buses!"; HoleKind.HOUSE, HoleKind.FOUNTAIN -> "Houses fit!"; HoleKind.SHOP -> "Shops!"; HoleKind.BLOCK -> "Big blocks!"; HoleKind.TOWER -> "Towers! Eat it all!"; else -> "Bigger!" }

// ==================== DRAWING ====================

private fun DrawScope.drawHoleScene(r: HoleRun, v: HoleView, dark: Boolean, ink: TextMeasurer, endless: Boolean) {
    val s = r.state; val town = HoleTowns[(s.town - 1 + if (endless) 0 else s.level - 1) % HoleTowns.size]
    val u = size.width / v.zoom
    // Keep the camera inside the town where it can.
    val halfW = size.width / u / 2; val halfH = size.height / u / 2
    val cx = if (HoleRules.W > halfW * 2) v.camX.coerceIn(halfW, HoleRules.W - halfW) else HoleRules.W / 2
    val cy = if (HoleRules.H > halfH * 2) (v.camY + halfH * .12f).coerceIn(halfH, HoleRules.H - halfH) else HoleRules.H / 2
    fun at(x: Float, y: Float) = Offset(size.width / 2 + (x - cx) * u, size.height / 2 + (y - cy) * u)
    drawHoleGround(town, dark, u, ::at)
    if (v.orderTown != s.town || v.order.size != r.things.size) { v.order = r.things.indices.sortedBy { r.things[it].y }; v.orderTown = s.town }
    val x0 = cx - halfW - 3f; val x1 = cx + halfW + 3f; val y0 = cy - halfH - 3f; val y1 = cy + halfH + 3f
    val holes = listOf(s.me) + s.rivals
    // The holes sit in the ground, below everything standing.
    for ((k, h) in holes.withIndex()) if (h.x in x0..x1 && h.y in y0..y1) drawHoleMouth(at(h.x, h.y), h.r * u, HoleRims[k % HoleRims.size], k == 0, v, r, ::at, u, town, dark)
    for (i in v.order) { if (r.isGone(i)) continue; val t = r.things[i]; if (t.x !in x0..x1 || t.y !in y0..y1) continue
        // Things too big to fit wobble on the rim.
        var wob = 0f; for (h in holes) { val d = hypot(t.x - h.x, t.y - h.y); if (d < h.r + t.size * .5f && t.size > h.r * HoleRules.FIT) wob = sin(v.time * 22f + i) * 5f * (1f - d / (h.r + t.size)) }
        drawHoleThing(t, at(t.x, t.y), u, town, dark, wob, i) }
    // Night: lamps glow.
    if (dark) for (i in v.order) { if (r.isGone(i)) continue; val t = r.things[i]; if (t.kind != HoleKind.LAMP || t.x !in x0..x1 || t.y !in y0..y1) continue; val c = at(t.x, t.y) - Offset(0f, u * .5f); drawCircle(SafeBrush.radialGradient(listOf(Color(0x55FFE08A), Color.Transparent), c, u * 1.4f), u * 1.4f, c) }
    // The size ring round my hole: how close it is to fitting the next kind of thing.
    val me = s.me; val c = at(me.x, me.y); val next = HoleKind.entries.filter { it.size > me.r * HoleRules.FIT }.minByOrNull { it.size }
    if (next != null) { val prev = HoleKind.entries.filter { it.size <= me.r * HoleRules.FIT }.maxOfOrNull { it.size } ?: (HoleRules.START * HoleRules.FIT)
        val k = ((me.r * HoleRules.FIT - prev) / (next.size - prev)).coerceIn(0f, 1f); val rr = me.r * u + u * .14f
        drawArc(Color.White.copy(alpha = .35f), -90f, 360f, false, c - Offset(rr, rr), Size(rr * 2, rr * 2), style = Stroke(u * .07f))
        drawArc(HoleRims[0], -90f, 360f * k, false, c - Offset(rr, rr), Size(rr * 2, rr * 2), style = Stroke(u * .07f, cap = StrokeCap.Round)) }
    if (v.grew > 0f) drawCircle(Color.White, me.r * u * (1f + (1f - v.grew) * .8f), c, style = Stroke(u * .1f * v.grew), alpha = v.grew)
    // The steering stick under the finger.
    v.stick?.let { st -> val now = v.stickNow ?: st; drawCircle(Color.White, size.width * .14f, st, alpha = .14f); drawCircle(Color.White, size.width * .14f, st, style = Stroke(3f), alpha = .4f)
        val d = now - st; val len = d.getDistance(); val k = if (len > size.width * .14f) size.width * .14f / len else 1f; drawCircle(Color.White, size.width * .055f, st + d * k, alpha = .6f) }
    drawHoleBar(r, v, ink, endless, u)
}

private fun DrawScope.drawHoleGround(town: HoleTown, dark: Boolean, u: Float, at: (Float, Float) -> Offset) {
    val night = { c: Color -> if (dark) lerp(c, Color(0xFF101830), .62f) else c }
    drawRect(night(lerp(town.grass, Color(0xFF2E7D5A), .5f)))
    val tl = at(0f, 0f); val br = at(HoleRules.W, HoleRules.H)
    drawRect(night(town.grass), tl, Size(br.x - tl.x, br.y - tl.y))
    // Little tufts in the grass.
    for (i in 0 until 160) { val p = at(HoleRules.W * scatter(i, 61), HoleRules.H * scatter(i, 62)); drawCircle(night(lerp(town.grass, Color.Black, .1f)), u * .06f, p) }
    val road = night(town.road); val walk = night(town.walk); val w = HoleRules.WALK; val rd = HoleRules.ROAD
    for (sx in HoleRules.streetsX) { drawRect(walk, at(sx - w - .1f, 0f), Size((w * 2 + .2f) * u, HoleRules.H * u)) }
    for (sy in HoleRules.streetsY) { drawRect(walk, at(0f, sy - w - .1f), Size(HoleRules.W * u, (w * 2 + .2f) * u)) }
    for (sx in HoleRules.streetsX) { drawRect(road, at(sx - rd, 0f), Size(rd * 2 * u, HoleRules.H * u)) }
    for (sy in HoleRules.streetsY) { drawRect(road, at(0f, sy - rd), Size(HoleRules.W * u, rd * 2 * u)) }
    // Lane dashes, and zebra crossings by each corner.
    val dash = Color.White.copy(alpha = if (dark) .35f else .75f)
    for (sx in HoleRules.streetsX) { var y = .3f; while (y < HoleRules.H) { if (HoleRules.streetsY.none { abs(it - y - .3f) < 1.3f }) drawRect(dash, at(sx - .04f, y), Size(.08f * u, .6f * u)); y += 1.1f } }
    for (sy in HoleRules.streetsY) { var x = .3f; while (x < HoleRules.W) { if (HoleRules.streetsX.none { abs(it - x - .3f) < 1.3f }) drawRect(dash, at(x, sy - .04f), Size(.6f * u, .08f * u)); x += 1.1f } }
    for (sx in HoleRules.streetsX) for (sy in HoleRules.streetsY) for (side in listOf(-1, 1)) { for (q in 0 until 5) { drawRect(dash, at(sx - rd + .1f + q * .36f, sy + side * 1.2f - .2f), Size(.2f * u, .4f * u)); drawRect(dash, at(sx + side * 1.2f - .2f, sy - rd + .1f + q * .36f), Size(.4f * u, .2f * u)) } }
    drawRect(night(Color(0xFF8A7560)), tl, Size(br.x - tl.x, br.y - tl.y), style = Stroke(u * .2f))
}

/** A hole: a dark mouth with a lit inner wall and a coloured rim; things falling in are clipped to it. */
private fun DrawScope.drawHoleMouth(c: Offset, rr: Float, rim: Color, mine: Boolean, v: HoleView, r: HoleRun, at: (Float, Float) -> Offset, u: Float, town: HoleTown, dark: Boolean) {
    val pr = rr * (1f + (if (mine) v.pulse * .04f else 0f))
    drawCircle(Color.Black.copy(alpha = .18f), pr * 1.12f, c + Offset(0f, pr * .05f))
    drawCircle(SafeBrush.radialGradient(listOf(Color(0xFF05060A), Color(0xFF0B0E16), Color(0xFF252B3A)), c + Offset(0f, pr * .25f), pr * 1.05f), pr, c)
    // The inner wall, lit from above: a crescent at the top of the mouth.
    val wall = Path().apply { addOval(androidx.compose.ui.geometry.Rect(c - Offset(pr, pr), Size(pr * 2, pr * 2))) }
    clipPath(wall) {
        drawOval(Color(0xFF3A4256), c - Offset(pr, pr), Size(pr * 2, pr * 1.0f), alpha = .55f)
        drawCircle(Color(0xFF05060A), pr * .96f, c + Offset(0f, pr * .22f))
        val who = if (mine) 0 else HoleRims.indexOf(rim)
        for (f in v.falls) { if (f.who != who) continue; val t = r.things[f.thing]; val k = (f.age / .5f).coerceIn(0f, 1f)
            val p = Offset(t.x + (f.x - t.x) * k, t.y + (f.y - t.y) * k + k * k * .6f); val pc = at(p.x, p.y)
            translate(0f, 0f) { scale(1f - k * .75f, pc) { rotate(k * 70f * (if (f.thing % 2 == 0) 1 else -1), pc) { drawHoleThing(t, pc, u, town, dark, 0f, f.thing, dim = k) } } } }
    }
    drawCircle(rim, pr, c, style = Stroke(max(2f, pr * .07f)), alpha = .9f)
    drawCircle(Color.White, pr * 1.0f, c, style = Stroke(max(1f, pr * .02f)), alpha = .5f)
}

/** Each thing, drawn from just above in warm toy colours; [dim] darkens it as it falls. */
private fun DrawScope.drawHoleThing(t: HoleThing, c: Offset, u: Float, town: HoleTown, dark: Boolean, wob: Float, seed: Int, dim: Float = 0f) {
    val s = t.size * u
    fun col(x: Color) = lerp(if (dark) lerp(x, Color(0xFF151A30), .35f) else x, Color.Black, dim * .7f)
    val roof = col(town.roofs[t.tint % town.roofs.size]); val wall = col(town.walls[t.tint % town.walls.size])
    rotate(wob, c + Offset(0f, s * .4f)) {
        when (t.kind) {
            HoleKind.PERSON -> { drawOval(Color.Black.copy(alpha = .2f), c + Offset(-s * .6f, s * .45f), Size(s * 1.4f, s * .5f)); drawRoundRect(col(listOf(Color(0xFFE53935), Color(0xFF1E88E5), Color(0xFF43A047), Color(0xFFFFB300), Color(0xFF8E24AA), Color(0xFFFF7043))[t.tint]), c + Offset(-s * .55f, -s * .5f), Size(s * 1.1f, s * 1.2f), CornerRadius(s * .5f)); drawCircle(col(Color(0xFFFFD3A8)), s * .45f, c + Offset(0f, -s * .85f)) }
            HoleKind.CONE -> { val p = Path().apply { moveTo(c.x, c.y - s * 1.4f); lineTo(c.x + s * .8f, c.y + s * .5f); lineTo(c.x - s * .8f, c.y + s * .5f); close() }; drawPath(p, col(Color(0xFFFF7A1A))); drawRect(col(Color.White), c + Offset(-s * .45f, -s * .45f), Size(s * .9f, s * .3f)) }
            HoleKind.HYDRANT -> { drawRoundRect(col(Color(0xFFE53935)), c + Offset(-s * .6f, -s * 1.1f), Size(s * 1.2f, s * 1.6f), CornerRadius(s * .4f)); drawCircle(col(Color(0xFFFF8A80)), s * .45f, c + Offset(0f, -s * 1.05f)) }
            HoleKind.BIN -> { drawRoundRect(col(Color(0xFF4E8F5A)), c + Offset(-s * .7f, -s * 1.1f), Size(s * 1.4f, s * 1.6f), CornerRadius(s * .25f)); drawRoundRect(col(Color(0xFF2F6B3C)), c + Offset(-s * .8f, -s * 1.25f), Size(s * 1.6f, s * .4f), CornerRadius(s * .2f)) }
            HoleKind.FLOWERS -> { drawCircle(col(Color(0xFF6D4C41)), s * .7f, c); for (q in 0 until 5) drawCircle(col(listOf(Color(0xFFFF6F91), Color(0xFFFFD54F), Color(0xFFBA68C8))[(q + seed) % 3]), s * .32f, c + Offset(cos(q * 1.26f) * s * .5f, sin(q * 1.26f) * s * .5f - s * .2f)) }
            HoleKind.LAMP -> { drawLine(col(Color(0xFF555A66)), c, c - Offset(0f, s * 4f), s * .35f); drawCircle(col(if (dark) Color(0xFFFFE9A8) else Color(0xFFE8E2C8)), s * .7f, c - Offset(0f, s * 4f)) }
            HoleKind.BENCH, HoleKind.BIKE, HoleKind.CAR, HoleKind.VAN, HoleKind.BUS, HoleKind.STALL -> rotate(t.turn, c) { drawHoleVehicle(t, c, s, ::col, roof) }
            HoleKind.BUSH -> { drawCircle(Color.Black.copy(alpha = .18f), s, c + Offset(s * .2f, s * .3f)); for (q in 0 until 4) drawCircle(col(lerp(Color(0xFF4CAF50), Color(0xFF2E7D32), q / 3f)), s * .62f, c + Offset(cos(q * 1.6f + seed) * s * .35f, sin(q * 1.6f + seed) * s * .35f - s * .2f)) }
            HoleKind.TREE -> { drawOval(Color.Black.copy(alpha = .2f), c + Offset(-s * .6f, s * .1f), Size(s * 1.8f, s * .8f)); drawRect(col(Color(0xFF7B5236)), c + Offset(-s * .12f, -s * .5f), Size(s * .24f, s * .6f))
                val leaf = if (town.name == "Snow Hill") Color(0xFF2E7D5A) else if (town.name == "Blossom End" && seed % 3 == 0) Color(0xFFF48FB1) else Color(0xFF43A047)
                drawCircle(col(lerp(leaf, Color.Black, .15f)), s * .85f, c + Offset(0f, -s * .9f)); drawCircle(col(leaf), s * .7f, c + Offset(-s * .15f, -s * 1.1f)); drawCircle(col(lerp(leaf, Color.White, .25f)), s * .3f, c + Offset(-s * .35f, -s * 1.35f))
                if (town.name == "Snow Hill") drawCircle(col(Color.White), s * .4f, c + Offset(-s * .1f, -s * 1.4f), alpha = .9f) }
            HoleKind.FOUNTAIN -> { drawCircle(Color.Black.copy(alpha = .15f), s, c + Offset(s * .1f, s * .15f)); drawCircle(col(Color(0xFFCFC6B8)), s, c); drawCircle(col(Color(0xFF4FC3F7)), s * .8f, c); drawCircle(col(Color(0xFFCFC6B8)), s * .25f, c - Offset(0f, s * .1f)); drawCircle(col(Color.White), s * .14f, c - Offset(0f, s * .5f), alpha = .8f) }
            HoleKind.HOUSE, HoleKind.SHOP, HoleKind.BLOCK, HoleKind.TOWER -> drawHoleBuilding(t, c, s, roof, wall, ::col, dark, seed)
        }
    }
}

private fun DrawScope.drawHoleVehicle(t: HoleThing, c: Offset, s: Float, col: (Color) -> Color, roof: Color) {
    when (t.kind) {
        HoleKind.BENCH -> { drawRoundRect(col(Color(0xFF8D6E63)), c - Offset(s, s * .35f), Size(s * 2, s * .7f), CornerRadius(s * .1f)); for (q in 0..2) drawLine(col(Color(0xFF5D4037)), c + Offset(-s, -s * .35f + q * s * .33f), c + Offset(s, -s * .35f + q * s * .33f), s * .06f) }
        HoleKind.BIKE -> { drawCircle(col(Color(0xFF333844)), s * .45f, c - Offset(s * .6f, 0f), style = Stroke(s * .12f)); drawCircle(col(Color(0xFF333844)), s * .45f, c + Offset(s * .6f, 0f), style = Stroke(s * .12f)); drawLine(col(roof), c - Offset(s * .6f, 0f), c + Offset(s * .2f, -s * .4f), s * .14f); drawLine(col(roof), c + Offset(s * .2f, -s * .4f), c + Offset(s * .6f, 0f), s * .14f) }
        HoleKind.STALL -> { drawRect(col(Color(0xFFFFF3E0)), c - Offset(s, s * .55f), Size(s * 2, s * 1.1f)); for (q in 0 until 5) drawRect(col(if (q % 2 == 0) roof else Color.White), c + Offset(-s + q * s * .4f, -s * .75f), Size(s * .4f, s * .5f)) }
        else -> {
            val len = s * 1.9f; val wid = s * (if (t.kind == HoleKind.BUS) .9f else 1f)
            drawRoundRect(Color.Black.copy(alpha = .2f), c - Offset(len / 2 - s * .1f, wid / 2 - s * .15f), Size(len, wid), CornerRadius(s * .3f))
            val body = if (t.kind == HoleKind.BUS) col(Color(0xFFFFC107)) else roof
            drawRoundRect(body, c - Offset(len / 2, wid / 2), Size(len, wid), CornerRadius(s * .3f))
            if (t.kind == HoleKind.BUS) { for (q in 0 until 5) drawRoundRect(col(Color(0xFF90CAF9)), c + Offset(-len / 2 + s * .2f + q * len * .18f, -wid * .32f), Size(len * .13f, wid * .64f), CornerRadius(s * .06f)) }
            else { drawRoundRect(col(Color(0xFFBBDEFB)), c + Offset(-len * .2f, -wid * .38f), Size(len * .45f, wid * .76f), CornerRadius(s * .15f)); drawRoundRect(lerp(body, Color.White, .2f), c + Offset(-len * .1f, -wid * .3f), Size(len * .25f, wid * .6f), CornerRadius(s * .1f))
                if (t.kind == HoleKind.VAN) drawRoundRect(lerp(body, Color.White, .3f), c + Offset(-len * .5f + s * .1f, -wid * .4f), Size(len * .3f, wid * .8f), CornerRadius(s * .1f)) }
            drawRect(col(Color(0xFFFFF59D)), c + Offset(len / 2 - s * .12f, -wid * .4f), Size(s * .1f, wid * .2f)); drawRect(col(Color(0xFFFFF59D)), c + Offset(len / 2 - s * .12f, wid * .2f), Size(s * .1f, wid * .2f))
        }
    }
}

/** A building seen from just above and in front: its front wall with windows, then its roof lifted by its height. */
private fun DrawScope.drawHoleBuilding(t: HoleThing, c: Offset, s: Float, roof: Color, wall: Color, col: (Color) -> Color, dark: Boolean, seed: Int) {
    val w = s * 1.5f; val tall = s * when (t.kind) { HoleKind.HOUSE -> .7f; HoleKind.SHOP -> .8f; HoleKind.BLOCK -> 1.4f; else -> 2.2f }
    val left = c.x - w / 2; val top = c.y - w / 2
    drawRect(Color.Black.copy(alpha = .22f), Offset(left + s * .25f, top + s * .3f), Size(w, w))
    // Front wall.
    val glass = t.kind == HoleKind.TOWER
    val wallCol = if (glass) col(Color(0xFF8FB8D8)) else wall
    drawRect(lerp(wallCol, Color.Black, .12f), Offset(left, c.y + w / 2 - tall), Size(w, tall))
    val rows = (tall / (s * .32f)).toInt().coerceAtLeast(1); val cols = if (t.kind == HoleKind.HOUSE) 2 else 3
    for (rr in 0 until rows) for (cc in 0 until cols) { val lit = dark && scatter(seed * 7 + rr * 3 + cc, 5) > .4f
        drawRect(if (lit) Color(0xFFFFE08A) else col(Color(0xFF6A8CAF)), Offset(left + w * (.12f + cc * .8f / cols), c.y + w / 2 - tall + tall * (.15f + rr * .8f / rows)), Size(w * .5f / cols, tall * .45f / rows)) }
    if (t.kind == HoleKind.SHOP) for (q in 0 until 6) drawRect(if (q % 2 == 0) roof else Color.White, Offset(left + q * w / 6, c.y + w / 2 - tall * .42f), Size(w / 6, tall * .16f))
    // Roof.
    val ry = c.y + w / 2 - tall - w
    when (t.kind) {
        HoleKind.HOUSE -> { drawRect(roof, Offset(left, ry), Size(w, w)); drawRect(lerp(roof, Color.Black, .18f), Offset(left, ry + w / 2), Size(w, w / 2)); drawLine(lerp(roof, Color.White, .3f), Offset(left, ry + w / 2), Offset(left + w, ry + w / 2), s * .06f)
            drawRect(col(Color(0xFF8D6E63)), Offset(left + w * .68f, ry + w * .12f), Size(w * .14f, w * .22f)) }
        HoleKind.SHOP -> { drawRect(lerp(wall, Color.Gray, .25f), Offset(left, ry), Size(w, w)); drawRect(roof, Offset(left + w * .1f, ry + w * .1f), Size(w * .8f, w * .2f)) }
        HoleKind.BLOCK -> { drawRect(lerp(wall, Color.Gray, .35f), Offset(left, ry), Size(w, w)); drawRect(lerp(wall, Color.Gray, .5f), Offset(left + w * .15f, ry + w * .2f), Size(w * .25f, w * .2f)); drawRect(lerp(wall, Color.Gray, .5f), Offset(left + w * .55f, ry + w * .55f), Size(w * .3f, w * .25f)); drawRect(roof, Offset(left, ry), Size(w, w * .08f)) }
        else -> { drawRect(col(Color(0xFF5F8FB8)), Offset(left, ry), Size(w, w)); drawRect(col(Color(0xFFB8D8F0)), Offset(left + w * .1f, ry + w * .1f), Size(w * .35f, w * .8f), alpha = .6f); drawCircle(col(Color(0xFFEFF4F8)), s * .11f, Offset(c.x + w * .2f, ry + w * .55f), style = Stroke(s * .025f)); drawCircle(col(Color(0xFFE53935)), s * .035f, Offset(c.x + w * .2f, ry + w * .55f)) }
    }
    drawRect(Color.Black, Offset(left, ry), Size(w, w), style = Stroke(s * .03f), alpha = .15f)
}

/** In a level: the share gobbled towards the goal, as a bar with a flag; rivals' sizes as dots. */
private fun DrawScope.drawHoleBar(r: HoleRun, v: HoleView, ink: TextMeasurer, endless: Boolean, u: Float) {
    if (endless) return
    val k = min(size.width, size.height * .5f) / 10f; val w = size.width * .6f; val x0 = size.width / 2 - w / 2; val y = k * .7f
    val goal = HoleRules.goal(r.state.level); val share = r.share / goal
    drawRoundRect(Color.Black.copy(alpha = .25f), Offset(x0, y - k * .16f), Size(w, k * .32f), CornerRadius(k * .16f))
    drawRoundRect(HoleRims[0], Offset(x0, y - k * .16f), Size(w * share.coerceIn(0f, 1f), k * .32f), CornerRadius(k * .16f))
    for ((i, rv) in r.state.rivals.withIndex()) { val by = r.state.by.indices.filter { r.state.by[it] == i + 1 }.sumOf { HoleRules.mass(r.things[r.state.gone[it]]).toDouble() }.toFloat() / r.total / goal
        drawCircle(HoleRims[(i + 1) % HoleRims.size], k * .13f, Offset(x0 + w * by.coerceIn(0f, 1f), y + k * .32f)) }
    val f = Offset(x0 + w, y); drawLine(Color.White, f, f - Offset(0f, k * .6f), k * .05f); drawRect(Color(0xFFFFCA28), f - Offset(0f, k * .6f), Size(k * .35f, k * .25f))
}

// ==================== COVER AND GUIDE ====================

private fun DrawScope.drawHoleDemo(t: Float, holeX: Float, holeY: Float, r: Float, things: List<HoleThing>, gone: Set<Int>, town: Int = 0, zoom: Float = 7f) {
    val tw = HoleTowns[town]; val u = size.width / zoom; val cx = HoleRules.W / 2; val cy = 9.2f
    fun at(x: Float, y: Float) = Offset(size.width / 2 + (x - cx) * u, size.height / 2 + (y - cy) * u)
    drawHoleGround(tw, Look.dark, u, ::at)
    val c = at(holeX, holeY); val pr = r * u
    drawCircle(SafeBrush.radialGradient(listOf(Color(0xFF05060A), Color(0xFF252B3A)), c + Offset(0f, pr * .25f), pr * 1.05f), pr, c); drawCircle(HoleRims[0], pr, c, style = Stroke(pr * .07f))
    for ((i, th) in things.withIndex().sortedBy { it.value.y }) if (i !in gone) drawHoleThing(th, at(th.x, th.y), u, tw, Look.dark, 0f, i)
}
private val HoleDemoThings = listOf(HoleThing(HoleKind.PERSON, 10f, 7.6f, .12f, 0f, 0), HoleThing(HoleKind.PERSON, 12f, 8.4f, .12f, 0f, 2), HoleThing(HoleKind.CONE, 11.5f, 10f, .1f, 0f, 0), HoleThing(HoleKind.TREE, 8.4f, 10.6f, .46f, 0f, 0), HoleThing(HoleKind.CAR, 11f + .45f, 11.8f, .5f, 90f, 1), HoleThing(HoleKind.HOUSE, 13.8f, 8.6f, .8f, 0f, 2), HoleThing(HoleKind.BENCH, 9.6f, 9f, .26f, 0f, 0), HoleThing(HoleKind.HYDRANT, 12.6f, 10.6f, .11f, 0f, 0))

internal val HoleGobbleCover: DrawScope.(TextMeasurer) -> Unit = { _ -> drawHoleDemo(0f, 10.6f, 9.4f, 1.1f, HoleDemoThings, setOf(1, 2)) }

internal val HoleGobbleGuide = arcadeGuide(
    GuidePage("Drag to steer", "Drag anywhere and the hole slides that way. Let go and it stops.", 3f) { t, _ ->
        val k = (sin(t * 2.1f) + 1f) / 2f; drawHoleDemo(t, 9.5f + k * 3f, 9.6f, .5f, HoleDemoThings, emptySet(), 1)
        drawFinger(Offset(size.width * (.35f + .3f * k), size.height * .8f), size.width * .16f, 1f, true)
    },
    GuidePage("Small things fall in", "Anything small enough drops in, and every bite makes the hole a little bigger.", 3f) { t, _ ->
        val k = (t % 3f) / 3f; drawHoleDemo(t, 10f + k * 2.2f, 7.8f + k * .7f, .4f + k * .2f, HoleDemoThings, (0..1).filter { k > .25f + it * .4f }.toSet(), 0)
    },
    GuidePage("Grow, then go big", "A bigger hole fits trees, cars, then houses and towers. A ring round it shows the next size.", 3f) { t, _ ->
        val k = (t % 3f) / 3f; drawHoleDemo(t, 11f, 10f, .6f + k * .9f, HoleDemoThings, (0 until 8).filter { HoleDemoThings[it].size < (.6f + k * .9f) * .9f && hypot(HoleDemoThings[it].x - 11f, HoleDemoThings[it].y - 10f) < .6f + k * 1.4f }.toSet(), 3)
    },
    GuidePage("Beat the clock", "Gobble the share of the town shown before time runs out. Later towns have other holes eating too.", 3f) { t, _ ->
        drawHoleDemo(t, 10.4f, 9.6f, .9f, HoleDemoThings, setOf(0, 2, 7), 2)
        val c = Offset(size.width * .78f, size.height * .26f); val rr = size.width * .1f; drawCircle(Color.White, rr, c); drawArc(Color(0xFFFF7043), -90f, 360f * ((t % 3f) / 3f), true, c - Offset(rr * .85f, rr * .85f), Size(rr * 1.7f, rr * 1.7f))
    }
)

/** Waits on the screen's own frames rather than a timer thread, so it keeps pace with the game and never races drawing. */
private suspend fun holeWait(ms: Long) { val t0 = withFrameMillis { it }; while (withFrameMillis { it } - t0 < ms) Unit }
