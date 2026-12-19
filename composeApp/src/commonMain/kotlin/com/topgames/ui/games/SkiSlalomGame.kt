package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.runtime.*
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private const val SkiPi = PI.toFloat()
/** How steep the slope is: down one metre for every this many along. */
private const val SkiFall = .30f
private val SkiKit = Kit(Color(0xFFE8322E), trousers = Color(0xFF1D2433), trim = Color(0xFFFFD23F), skin = Color(0xFFF0C39B), hair = Color(0xFF3A2416), hat = Hat.HELMET, hatColour = Color(0xFFF7F7FA), shoes = Color(0xFF1D2433), gloves = Color(0xFF1D2433), sleeves = true)
private enum class SkiStage { READY, COUNT, RUN, DONE }

private class SkiScene(var run: SkiRun) {
    val cam = SportCamera(); val man = CameraMan(V3(0f, 3f, -7f), V3(0f, 0f, 8f), 1f); var clock = 0f; var camT = 0f
    val motes = Motes(260); val say = Duel2pSay()
    var shout = ""; var shoutAt = -9f; var shoutColour = Color.White; var shake = 0f
    var shown = SkiPoses.tuck; var lean = 0f
    /** The two tracks the skis leave, left and right, as points on the snow. */
    val tracks = ArrayList<V3>(); var trackAt = 0f
    var carveAt = 0f; var count = 0f; var bellAt = 4f
    val skierPx = arrayOf(Offset.Zero)
}

private fun skiGround(z: Float) = -z * SkiFall
private fun skiAt(x: Float, z: Float, up: Float = 0f) = V3(x, skiGround(z) + up, z)
private fun skiTime(t: Float): String { val s = max(0f, t); val m = (s / 60).toInt(); val r = s - m * 60; val tenth = ((r - r.toInt()) * 10).toInt(); return "$m:${r.toInt().toString().padStart(2, '0')}.$tenth" }

@Composable
internal fun SkiSlalomGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { SkiSlalomHill(game, state, store, endless) }
}

@Composable
private fun SkiSlalomHill(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<SkiState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) }
    var now by remember(session) { mutableStateOf(saved ?: SkiState(level, endless, seed = Random.nextInt(1, 1_000_000))) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer()
    val scene = remember { SkiScene(SkiRun(now.level, endless, now.seed)) }; val clock = remember { SportClock(Ski.DT) }
    var stage by remember { mutableStateOf(SkiStage.READY) }; var cheer by remember { mutableStateOf<String?>(null) }
    var tick by remember { mutableStateOf(0) }
    fun shout(text: String, col: Color = Color.White) { scene.shout = text; scene.shoutAt = scene.clock; scene.shoutColour = col }

    fun newRun() { scene.run = SkiRun(now.level, endless, now.seed); scene.tracks.clear(); scene.motes.step(10f); stage = SkiStage.READY; scene.shown = SkiPoses.tuck; scene.shout = "" }
    fun go() {
        if (stage != SkiStage.READY || finished) return
        stage = SkiStage.COUNT; scene.count = 3f; store.playTap()
        scope.launch {
            for (i in 3 downTo 1) { shout("$i", Color.White); store.playClip("ski_start.wav", if (i == 1) 3 else 0, .5f); delay(650) }
            shout("Go!", Color(0xFFFFE27A)); store.playClip("ski_start.wav", 7, .6f); store.playClip("crowd_go.wav", gain = .3f); scene.run.start(); stage = SkiStage.RUN
        }
    }
    fun ended(r: SkiRun) {
        stage = SkiStage.DONE
        scope.launch {
            if (endless) {
                shout("Time!", Color(0xFFFFB0A0)); store.playClip("ski_bell.wav", gain = .5f); delay(900)
                val best = max(now.bestGates, r.passed); if (r.passed > now.bestGates && now.runs > 0) { cheer = "New best: ${r.passed} gates"; store.playEffect(FoleyEffect.SUGAR_WIN) } else cheer = "${r.passed} gates"
                store.updateVaultBestScore(game, best * 10); delay(1800); cheer = null
                now = Ski.next(now, r.total, r.passed); newRun()
            } else {
                val ok = r.total <= r.target
                shout(skiTime(r.total), if (ok) Color(0xFFB8F5C0) else Color(0xFFFFB0A0)); store.playClip("crowd_cheer.wav", gain = if (ok) .55f else .25f); store.playClip("ski_bell.wav", gain = .5f)
                haptic.performHapticFeedback(HapticFeedbackType.LongPress); delay(1200)
                finished = true
                if (ok) { store.playEffect(FoleyEffect.SUGAR_WIN); store.recordVaultWin(game, 120 + level * 12 + ((r.target - r.total) * 6).toInt().coerceAtLeast(0) - r.missed * 10, "${skiTime(r.total)}!", Ski.stars(r.total, r.target)) }
                else store.recordVaultLoss(game, "${skiTime(r.total)}, needed ${skiTime(r.target)}", if (r.missed > 0) "Every missed gate costs two seconds: turn early, so the skis are already pointing through the next gate" else "Keep the skis pointing down the hill between gates, and turn early and gently")
            }
        }
    }

    SportLoop(clock, !finished) { dt ->
        val c = scene; val r = c.run; c.clock += dt; c.motes.step(dt); c.say.step(dt); c.shake = max(0f, c.shake - dt * 3f)
        r.step(dt) { e, v ->
            val p = skiAt(r.x, r.z, .2f)
            when (e) {
                SkiEvent.GATE -> { store.playClip("ski_gate.wav", min(7, v.toInt() / 3), .45f); if (v >= 5f && v.toInt() % 5 == 0) c.say.say("${v.toInt()} in a row!", c.skierPx[0] - Offset(0f, 90f), Color(0xFFFFE27A), big = true) }
                SkiEvent.MISS -> { store.playClip("ski_miss.wav", 0, .5f); c.say.say(if (endless) "Missed" else "+2 s", c.skierPx[0] - Offset(0f, 80f), Color(0xFFFF9C8A), big = true); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                SkiEvent.CRASH -> { store.playClip("ski_crash.wav", 0, .7f); store.playClip("crowd_ooh.wav", gain = .25f); c.shake = 1f; skiPuff(c, p, 34, 3f); haptic.performHapticFeedback(HapticFeedbackType.LongPress); c.say.say("Ouch!", c.skierPx[0] - Offset(0f, 90f), Color.White, big = true) }
                SkiEvent.BUMP -> { store.playClip("ski_land.wav", 3, .25f); skiPuff(c, p, 6, 1f) }
                SkiEvent.JUMP -> { store.playClip("ski_jump.wav", 0, .55f); skiPuff(c, p, 10, 1.5f) }
                SkiEvent.LAND_CLEAN -> { store.playClip("ski_land.wav", 0, .55f); skiPuff(c, p, 22, 2f); c.say.say("Clean landing!", c.skierPx[0] - Offset(0f, 90f), Color(0xFFB8F5C0), big = true); c.shake = .3f }
                SkiEvent.LAND_ROUGH -> { store.playClip("ski_land.wav", -4, .6f); skiPuff(c, p, 30, 2.5f); c.say.say("Wobbly!", c.skierPx[0] - Offset(0f, 90f), Color(0xFFFFB0A0)); c.shake = .7f }
                SkiEvent.FENCE -> { store.playClip("ski_crash.wav", 4, .35f); c.shake = .5f }
                SkiEvent.CARVE -> if (c.clock > c.carveAt) { c.carveAt = c.clock + .38f; store.playClip("ski_carve.wav", Random.nextInt(-1, 2), (.18f + .2f * v).coerceAtMost(.45f)) }
                SkiEvent.FINISH, SkiEvent.OUT_OF_TIME -> ended(r)
                SkiEvent.START -> {}
            }
        }
        // Tracks in the snow, and spray thrown out of a hard carve.
        if (r.started && !r.air && !r.down && r.speed > 1f && c.clock > c.trackAt) { c.trackAt = c.clock + .05f; c.tracks += V3(r.x, r.heading, r.z); if (c.tracks.size > 240) c.tracks.removeAt(0) }
        if (r.started && !r.air && !r.down && abs(r.turnRate) > .25f && r.speed > 6f) {
            val side = if (r.turnRate > 0f) -1f else 1f; val rng = c.motes.rng
            repeat((abs(r.turnRate) * r.speed * .12f).toInt().coerceIn(1, 5)) { c.motes.add(r.x + side * .3f * cos(r.heading), .05f, side * (1.5f + rng.nextFloat() * 2.5f) + sin(r.heading) * r.speed * .2f, 1.2f + rng.nextFloat() * 2f, .03f + rng.nextFloat() * .05f, .45f + rng.nextFloat() * .3f, Color.White, pull = -7f, kind = 1, spin = r.z - .3f) }
        }
        // The pose: a low tuck going straight, a lean into the turn, arms out in the air, tumbling when down.
        val want = when { r.down -> SkiPoses.fallen; r.air -> SkiPoses.air(r.airTime); !r.started -> SkiPoses.stand(c.clock); r.finished -> SkiPoses.stand(c.clock); else -> SkiPoses.tuck.mix(SkiPoses.carve, (abs(r.turnRate) * .8f).coerceIn(0f, 1f)) }
        c.shown = c.shown.mix(want, min(1f, dt * 10f)); c.lean += ((-r.turnRate * .32f).coerceIn(-.5f, .5f) - c.lean) * min(1f, dt * 8f)
        if (r.started && c.clock > c.bellAt) { c.bellAt = c.clock + 5f + c.motes.rng.nextFloat() * 5f; store.playClip("ski_bell.wav", Random.nextInt(-2, 3), .12f) }
        if ((c.clock * 8).toInt() != ((c.clock - dt) * 8).toInt()) tick++
    }

    val r = scene.run; tick
    SportTable(
        top = { m, _ ->
            if (endless) GoalCard(m, "Endless downhill  ·  best ${now.bestGates} gates", "${r.passed} gates", badge = "${r.clock.toInt()}", badgeLabel = "seconds", low = r.started && r.clock < 5f)
            else GoalCard(m, "Level ${now.level}  ·  beat ${skiTime(r.target)}", skiTime(r.total) + if (r.penalty > 0f) "  (+${r.penalty.toInt()} s)" else "", progress = if (r.finishZ > 0f) (r.z / r.finishZ).coerceIn(0f, 1f) else 0f, badge = "${r.gates.size - r.nextGateIndex}", badgeLabel = "gates")
        },
        tools = { m, wide -> ToolGrid(m, wide, { ToolTile(it, Icons.Rounded.Replay, "Restart", ready = stage == SkiStage.RUN || stage == SkiStage.READY && r.started) { store.playTap(); newRun() } }, { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, stage != SkiStage.COUNT) }) }, slim = .52f, broad = 1.8f
    ) { _ ->
        Box(Modifier.fillMaxSize()) {
            Canvas(Modifier.fillMaxSize().sportFrame().semantics { contentDescription = "Ski slalom. Drag left and right to carve through the gates" }
                .arcadeKeys { key, down ->
                    when (key) {
                        Key.DirectionLeft, Key.A -> { scene.run.steer = if (down) -1f else 0f; if (down) go(); true }
                        Key.DirectionRight, Key.D -> { scene.run.steer = if (down) 1f else 0f; if (down) go(); true }
                        Key.Spacebar, Key.Enter -> { if (down) go(); true }
                        else -> false
                    }
                }
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        var from = 0f; var base = 0f
                        while (true) {
                            val e = awaitPointerEvent(); val ch = e.changes.firstOrNull() ?: continue
                            if (ch.pressed && !ch.previousPressed) { from = ch.position.x; base = scene.run.steer; go() }
                            if (ch.pressed) { val span = size.width * .32f; scene.run.steer = (base + (ch.position.x - from) / span).coerceIn(-1f, 1f) }
                            else if (ch.previousPressed) scene.run.steer = 0f
                            ch.consume()
                        }
                    }
                }) {
                clock.frame; drawSkiScene(scene, ink, true)
            }
            Duel2pSayLayer(scene.say, Modifier.fillMaxSize())
            Cheer(cheer)
            if (stage == SkiStage.READY && !finished && cheer == null) NotePill(if (endless) "Each gate adds time. Drag to carve. Touch to start" else "Pass every gate, finish under ${skiTime(r.target)}. Touch to start", BiasAlignment(0f, .5f))
        }
    }
}

private fun skiPuff(c: SkiScene, p: V3, n: Int, power: Float) { val r = c.motes.rng; repeat(n) { val a = r.nextFloat() * SkiPi; c.motes.add(p.x + (r.nextFloat() - .5f) * .5f, .1f, cos(a) * power * (.5f + r.nextFloat()), sin(a) * power * (.6f + r.nextFloat()), .04f + r.nextFloat() * .07f, .6f + r.nextFloat() * .5f, Color.White, pull = -6f, kind = 1, spin = p.z + (r.nextFloat() - .5f) * .6f) } }

// ==================== POSES ====================

private object SkiPoses {
    private fun v(x: Float, y: Float, z: Float) = V3(x, y, z)
    val tuck = Pose(hip = v(0f, .62f, -.18f), lean = v(0f, .36f, .34f), lh = v(-.17f, .72f, .42f), rh = v(.17f, .72f, .42f), lf = v(-.13f, .07f, .02f), rf = v(.13f, .07f, .02f), nod = -.15f)
    val carve = Pose(hip = v(0f, .70f, -.12f), lean = v(0f, .44f, .20f), lh = v(-.38f, .80f, .30f), rh = v(.38f, .80f, .30f), lf = v(-.15f, .07f, .06f), rf = v(.15f, .07f, -.04f), nod = -.05f)
    fun stand(t: Float) = Pose(hip = v(0f, .86f, -.04f), lean = v(0f, .48f, .07f), lh = v(-.34f, .82f, .16f), rh = v(.34f, .82f, .16f), lf = v(-.13f, .07f, 0f), rf = v(.13f, .07f, 0f), nod = .02f * sin(t))
    fun air(t: Float) = Pose(hip = v(0f, .74f, -.08f), lean = v(0f, .44f, .18f), lh = v(-.48f, 1.0f + .08f * sin(t * 6f), .12f), rh = v(.48f, 1.0f - .08f * sin(t * 6f), .12f), lf = v(-.13f, .22f, .08f), rf = v(.13f, .22f, .08f), nod = .1f)
    val fallen = Pose(hip = v(0f, .25f, 0f), lean = v(.15f, .30f, .40f), lh = v(-.50f, .20f, .40f), rh = v(.55f, .25f, .30f), lf = v(-.30f, .12f, -.50f), rf = v(.25f, .3f, -.60f), nod = .3f, roll = .9f)
}

// ==================== DRAWING ====================

private fun DrawScope.drawSkiScene(c: SkiScene, ink: TextMeasurer, live: Boolean) {
    val r = c.run; val cam = c.cam; val night = Look.dark
    val aspect = size.width / size.height; val wide = aspect > 1.1f
    val back = if (wide) 6.0f else 7.2f; val up = if (wide) 2.8f else 3.5f
    val lookH = r.heading * .45f
    val eyeGoal = skiAt(r.x - sin(lookH) * back, r.z - cos(lookH) * back, up + (if (r.air) r.y * .5f else 0f))
    val toGoal = skiAt(r.x + sin(lookH) * 9f, r.z + cos(lookH) * 9f, .2f + r.y * .4f)
    val zoom = if (wide) 1.05f else 1.0f
    val frameDt = (c.clock - c.camT).coerceIn(0f, .05f); c.camT = c.clock
    if (frameDt <= 0f || !r.started && r.time == 0f && c.man.eye.z > r.z) c.man.jump(eyeGoal, toGoal, zoom) else c.man.follow(eyeGoal, toGoal, zoom, frameDt, 4.5f)
    cam.mid = .40f; c.man.set(cam, size)
    val sh = if (c.shake > 0f) Offset(sin(c.clock * 70f) * c.shake * size.minDimension * .007f, cos(c.clock * 53f) * c.shake * size.minDimension * .006f) else Offset.Zero
    translate(sh.x, sh.y) {
        drawSkiSky(c, cam, night)
        drawSkiSlope(c, cam, night)
        // Everything standing on the snow, the farthest first.
        val list = ArrayList<Pair<Float, () -> Unit>>()
        for (g in r.gates) { if (g.z < r.z - 8f || g.z > r.z + 150f) continue; list += g.z to { drawSkiGate(cam, g, night) } }
        for (t in r.things) { if (t.z < r.z - 8f || t.z > r.z + 150f) continue; list += t.z to { drawSkiThing(cam, t, night, c.clock) } }
        list += (r.z + .01f) to { drawSkiSkier(c, cam, night) }
        list.sortedByDescending { it.first }.forEach { it.second() }
        c.motes.each { m -> val p = V3(m.x, skiGround(m.spin) + m.y, m.spin); if (cam.sees(p)) { val s = cam.scale(p); drawCircle(Color.White.copy(alpha = (1f - m.k) * .85f), (m.r * s).coerceIn(.8f, 18f), cam.at(p)) } }
        if (night) drawSkiFloodlights(c, cam)
    }
    // Speed: streaks at the sides of the picture once fast.
    val fast = ((r.speed - 14f) / 10f).coerceIn(0f, 1f)
    if (fast > 0f && !r.down) for (i in 0 until 14) { val k = (c.clock * 1.8f + scatter(i, 3)) % 1f; val side = if (i % 2 == 0) -1f else 1f; val y = size.height * (.2f + .7f * scatter(i, 5)); val x = size.width / 2 + side * size.width * (.32f + .28f * k)
        drawLine(Color.White.copy(alpha = fast * .35f * (1f - k)), Offset(x, y), Offset(x + side * size.width * .06f * k, y + size.height * .03f * k), 1.5f * density) }
    drawRect(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.Transparent, Color.Black.copy(alpha = if (night) .45f else .18f)), center, size.maxDimension * .75f))
    // Speed in the corner, rimmed so it reads on white snow.
    if (live && r.started) duel2pText(ink, "${(r.speed * 3.6f).toInt()} km/h", Offset(size.width * .17f, size.height * .93f), min(size.width, size.height) * .045f, Color.White)
    if (live && r.started && r.streak >= 3) duel2pText(ink, "${r.streak} in a row", Offset(size.width * .80f, size.height * .93f), min(size.width, size.height) * .04f, Color(0xFFFFE27A))
    drawShout(ink, c.shout, c.clock - c.shoutAt, Offset(size.width / 2, size.height * .26f), min(size.width * .16f, size.height * .1f), c.shoutColour, 1.1f)
}

private fun DrawScope.drawSkiSky(c: SkiScene, cam: SportCamera, night: Boolean) {
    // The mountains stand on the far end of the slope, which falls away below the flat horizon.
    val hz = cam.at(skiAt(c.run.x, c.run.z + 400f)).y.coerceIn(size.height * .12f, size.height * .6f)
    drawRect(Brush.verticalGradient(if (night) listOf(Color(0xFF070B1E), Color(0xFF16204A), Color(0xFF2C3A6E)) else listOf(Color(0xFF2F7FD6), Color(0xFF79B6EE), Color(0xFFD6ECFA)), 0f, hz + 4f), size = Size(size.width, hz + 4f))
    if (night) { for (i in 0 until 70) { val x = scatter(i, 1) * size.width; val y = scatter(i, 2) * hz * .9f; drawCircle(Color.White.copy(alpha = .3f + .5f * abs(sin(c.clock * (.5f + scatter(i, 3)) + i))), (.6f + scatter(i, 4) * 1.2f) * density, Offset(x, y)) }
        val moon = Offset(size.width * .8f, hz * .35f); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0x55BFD4FF), Color.Transparent), moon, size.minDimension * .2f), size.minDimension * .2f, moon); drawCircle(Color(0xFFF4F1E4), size.minDimension * .035f, moon) }
    else { val sun = Offset(size.width * .22f, hz * .3f); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White.copy(alpha = .7f), Color.Transparent), sun, size.minDimension * .25f), size.minDimension * .25f, sun); drawCircle(Color(0xFFFFFDF0), size.minDimension * .035f, sun)
        for (i in 0 until 4) { val x = ((scatter(i, 2) * 1.4f + c.clock * .004f) % 1.4f - .2f) * size.width; drawPuffCloud(Offset(x, hz * (.2f + .3f * scatter(i, 3))), size.minDimension * (.04f + .03f * scatter(i, 5)), Color.White.copy(alpha = .9f)) } }
    // Mountains far away, sliding a little as the skier crosses the slope.
    val slide = -c.run.x * 3f * density; val path = Path()
    drawRidge(slide * .3f, hz + 2f, hz * .55f, if (night) Color(0xFF3B4A7A) else Color(0xFF9DB4D6), if (night) Color(0xFF2A3560) else Color(0xFFC6D6EA), path) { x -> .55f + .45f * abs(sin(x * 2.1f + 1f)) * (.6f + .4f * sin(x * 5.3f)) }
    drawRidge(slide * .3f, hz + 2f, hz * .55f, Color.White.copy(alpha = if (night) .25f else .75f), Color.Transparent, path) { x -> (.55f + .45f * abs(sin(x * 2.1f + 1f)) * (.6f + .4f * sin(x * 5.3f))).let { if (it > .78f) it else 0f } }
    drawRidge(slide * .6f, hz + 2f, hz * .32f, if (night) Color(0xFF1C2647) else Color(0xFF6C86AE), if (night) Color(0xFF151D38) else Color(0xFF8BA3C6), path) { x -> .5f + .5f * abs(sin(x * 3.3f + 2f)) }
    // A row of far firs on the last ridge.
    for (i in 0 until 40) { val x = ((i / 40f) * size.width + slide * .6f) % size.width; val xx = if (x < 0) x + size.width else x; val h = hz * (.05f + .04f * scatter(i, 8)); drawPath(Path().apply { moveTo(xx, hz + 2f - h); lineTo(xx + h * .35f, hz + 2f); lineTo(xx - h * .35f, hz + 2f); close() }, if (night) Color(0xFF0F1830) else Color(0xFF3E5A4A)) }
}

private fun DrawScope.drawSkiSlope(c: SkiScene, cam: SportCamera, night: Boolean) {
    val r = c.run; val z0 = r.z - 12f; val z1 = r.z + 400f
    val slope = cam.ground(listOf(skiAt(-80f, z0), skiAt(80f, z0), skiAt(80f, z1), skiAt(-80f, z1))) ?: return
    val top = cam.at(skiAt(0f, z1)).y
    drawPath(slope, Brush.verticalGradient(if (night) listOf(Color(0xFF6C7BB0), Color(0xFF9DAAD8), Color(0xFFC4CDEE)) else listOf(Color(0xFFDDE8F4), Color(0xFFF4F8FC), Color(0xFFFFFFFF)), top, size.height))
    // The groomed run is a touch brighter, with corduroy lines down it; the rough snow outside it is bluer.
    for (side in listOf(-1f, 1f)) { val q = cam.ground(listOf(skiAt(side * (Ski.EDGE + .5f), z0), skiAt(side * 80f, z0), skiAt(side * 80f, z1), skiAt(side * (Ski.EDGE + .5f), z1))); if (q != null) drawPath(q, if (night) Color(0x332A3466) else Color(0x22597BB0)) }
    val step = 1.6f; var x = -Ski.EDGE
    while (x <= Ski.EDGE) { cam.line(this, skiAt(x, max(z0, r.z - 6f)), skiAt(x, r.z + 60f), .025f, if (night) Color(0x22FFFFFF) else Color(0x1A6E8CB8)); x += step }
    // Shading across the slope: soft waves of shadow.
    for (i in 0 until 10) { val z = (r.z / 30f).toInt() * 30f + i * 30f + 10f; val q = cam.ground(listOf(skiAt(-Ski.EDGE, z), skiAt(Ski.EDGE, z), skiAt(Ski.EDGE, z + 6f), skiAt(-Ski.EDGE, z + 6f))); if (q != null) drawPath(q, Color(0xFF5A78B0).copy(alpha = .05f)) }
    // The tracks: two thin grooves per ski line.
    val tr = c.tracks; for (i in 1 until tr.size) { val a = tr[i - 1]; val b = tr[i]; if (b.z - a.z > 3f || b.z < r.z - 12f) continue
        for (k in listOf(-.13f, .13f)) { val pa = skiAt(a.x + k * cos(a.y), a.z - k * sin(a.y)); val pb = skiAt(b.x + k * cos(b.y), b.z - k * sin(b.y)); cam.line(this, pa, pb, .05f, if (night) Color(0x55303A70) else Color(0x40809ABF)) } }
    // Fences of orange net at both edges.
    val n0 = ((r.z - 8f) / 4f).toInt(); for (i in n0 until n0 + 38) { val z = i * 4f; for (side in listOf(-1f, 1f)) { val ex = side * (Ski.EDGE + .5f); val a = skiAt(ex, z); val b = skiAt(ex, z, 1.1f); if (!cam.sees(a)) continue
        cam.line(this, a, b, .05f, Color(0xFF6A5A4A)); cam.line(this, skiAt(ex, z, 1.0f), skiAt(ex, z + 4f, 1.0f), .04f, Color(0xFFFF7A1A).copy(alpha = .9f)); cam.line(this, skiAt(ex, z, .55f), skiAt(ex, z + 4f, .55f), .03f, Color(0xFFFF7A1A).copy(alpha = .6f)) } }
    // The finish: a banner across the run.
    if (!r.endless && r.finishZ - r.z < 160f) { val z = r.finishZ; val l = skiAt(-6f, z); val rr = skiAt(6f, z)
        cam.line(this, l, skiAt(-6f, z, 4f), .2f, Color(0xFF2A3A5A)); cam.line(this, rr, skiAt(6f, z, 4f), .2f, Color(0xFF2A3A5A))
        val tl = cam.at(skiAt(-6f, z, 4f)); val br = cam.at(skiAt(6f, z, 3.0f)); if (br.x > tl.x) { drawRect(Color(0xFFE8322E), tl, Size(br.x - tl.x, br.y - tl.y)); val n = 12; val w = (br.x - tl.x) / n; for (i in 0 until n) for (j in 0..1) if ((i + j) % 2 == 0) drawRect(Color.White, Offset(tl.x + i * w, tl.y + (br.y - tl.y) * (.15f + j * .35f)), Size(w, (br.y - tl.y) * .35f)) } }
}

private fun DrawScope.drawSkiGate(cam: SportCamera, g: SkiGate, night: Boolean) {
    val col = if (g.red) Color(0xFFE8322E) else Color(0xFF1F5FD8); val done = g.state == 1; val miss = g.state == 2
    for (side in listOf(-1f, 1f)) {
        val x = g.x + side * g.w / 2; val foot = skiAt(x, g.z); if (!cam.sees(foot, .8f)) continue
        val s = cam.scale(foot); val top = cam.at(skiAt(x, g.z, 1.8f)); val b = cam.at(foot)
        drawOval(Color(0xFF3A5A90).copy(alpha = .18f), b - Offset(s * .25f, s * .06f), Size(s * .5f, s * .12f))
        drawLine(Color(0xFF26262E), b, top, (s * .05f).coerceAtLeast(1f), StrokeCap.Round)
        // The panel hangs between pole and the inner side, a bright square of cloth with a stripe.
        val inner = cam.at(skiAt(x - side * .75f, g.z, 1.75f)); val inLow = cam.at(skiAt(x - side * .75f, g.z, 1.05f)); val low = cam.at(skiAt(x, g.z, 1.05f))
        val flap = Path().apply { moveTo(top.x, top.y); lineTo(inner.x, inner.y); lineTo(inLow.x, inLow.y); lineTo(low.x, low.y); close() }
        drawPath(flap, col.copy(alpha = if (miss) .45f else 1f).lit(if (night) -.1f else 0f))
        drawPath(flap, Color.White.copy(alpha = .25f), style = Stroke((s * .02f).coerceAtLeast(1f)))
        if (done) drawCircle(Color(0xFF7CE38B), (s * .09f).coerceAtLeast(2f), top - Offset(0f, s * .14f))
    }
}

private fun DrawScope.drawSkiThing(cam: SportCamera, t: SkiThing, night: Boolean, clock: Float) {
    val foot = skiAt(t.x, t.z); if (!cam.sees(foot, .8f)) return
    val s = cam.scale(foot); val b = cam.at(foot)
    when (t.kind) {
        SkiThingKind.TREE -> {
            val h = 4.2f * t.tall; drawOval(Color(0xFF2E4A78).copy(alpha = .22f), b - Offset(s * 1.1f, s * .2f), Size(s * 2.2f, s * .4f))
            drawLine(Color(0xFF4A3020), b, cam.at(skiAt(t.x, t.z, .7f)), s * .2f)
            val green = if (night) Color(0xFF13281E) else Color(0xFF1F4D34); val light = if (night) Color(0xFF1E3A2C) else Color(0xFF2F6E48)
            for (k in 0 until 4) { val y0 = .5f + k * h * .2f; val w = (1.3f - k * .25f) * t.tall; val p0 = cam.at(skiAt(t.x, t.z, y0)); val p1 = cam.at(skiAt(t.x, t.z, y0 + h * .38f))
                val path = Path().apply { moveTo(p1.x, p1.y); lineTo(p0.x + w * s, p0.y); lineTo(p0.x - w * s, p0.y); close() }
                drawPath(path, green); drawPath(Path().apply { moveTo(p1.x, p1.y); lineTo(p0.x - w * s, p0.y); lineTo(p0.x - w * s * .2f, p0.y); close() }, light)
                drawPath(Path().apply { moveTo(p1.x, p1.y); lineTo(p1.x + (p0.x + w * s - p1.x) * .45f, p1.y + (p0.y - p1.y) * .45f); lineTo(p1.x - (p1.x - p0.x + w * s) * .45f, p1.y + (p0.y - p1.y) * .45f); close() }, Color.White.copy(alpha = if (night) .55f else .9f)) }
        }
        SkiThingKind.MOGUL -> {
            val w = t.r * s; drawOval(Brush.verticalGradient(listOf(Color.White, if (night) Color(0xFF8E9BD0) else Color(0xFFC9D8EC)), b.y - w * .45f, b.y + w * .15f), b - Offset(w, w * .45f), Size(w * 2f, w * .6f))
            drawArc(Color.White.copy(alpha = .9f), 190f, 120f, false, b - Offset(w * .8f, w * .45f), Size(w * 1.6f, w * .5f), style = Stroke(w * .06f))
        }
        SkiThingKind.RAMP -> {
            val half = t.r; val a = cam.at(skiAt(t.x - half, t.z - 2f)); val bb = cam.at(skiAt(t.x + half, t.z - 2f)); val c2 = cam.at(skiAt(t.x + half, t.z, 1.0f)); val d = cam.at(skiAt(t.x - half, t.z, 1.0f))
            drawPath(Path().apply { moveTo(a.x, a.y); lineTo(bb.x, bb.y); lineTo(c2.x, c2.y); lineTo(d.x, d.y); close() }, Brush.verticalGradient(listOf(Color.White, if (night) Color(0xFF9AA6D6) else Color(0xFFD4E0F0)), d.y, a.y))
            drawLine(Color(0xFFFF7A1A), d, c2, (s * .08f).coerceAtLeast(2f), StrokeCap.Round)
            for (side in listOf(-1f, 1f)) { val f = cam.at(skiAt(t.x + side * (half + .4f), t.z - .5f)); val top = cam.at(skiAt(t.x + side * (half + .4f), t.z - .5f, 1.4f)); drawLine(Color(0xFF2A3A5A), f, top, s * .05f); drawCircle(Color(0xFFFFD23F), s * .12f, top) }
        }
        SkiThingKind.FLAG -> {}
    }
}

private fun DrawScope.drawSkiSkier(c: SkiScene, cam: SportCamera, night: Boolean) {
    val r = c.run; val h = r.heading; val place = skiAt(r.x, r.z, r.y); if (!cam.sees(place, .5f)) return
    val ground = skiAt(r.x, r.z); val s = cam.scale(ground)
    // Shadow on the snow, smaller and softer in the air.
    val sh = 1f / (1f + r.y * .5f); drawOval(Color(0xFF2E4A78).copy(alpha = .25f * sh), cam.at(ground) - Offset(s * .5f * sh, s * .14f * sh), Size(s * 1f * sh, s * .28f * sh))
    // Ski bindings and pole grips follow the same pose as the rider, even in the air.
    val pose = Pose(c.shown.f.copyOf().also { it[27] += c.lean })
    val ch = cos(h)
    val sn = sin(h)
    fun world(p: V3) = place + V3(p.x * ch + p.z * sn, p.y, p.z * ch - p.x * sn)
    for (side in -1..1 step 2) {
        val foot = pose.v(if (side < 0) 14 else 17)
        val binding = foot - V3(0f, .045f, 0f)
        val tip = world(binding + V3(if (r.down) side * .54f else 0f, .08f, .95f))
        val tail = world(binding - V3(0f, 0f, .85f))
        cam.line(this, tail, tip, .07f, Color(0xFF16181F), StrokeCap.Round)
        cam.line(this, tail.to(tip, .1f), tip, .045f, Color(0xFFFFD23F), StrokeCap.Round)
        if (!r.down) {
            val hand = pose.v(if (side < 0) 8 else 11)
            val back = V3(side * .14f, -.72f, -.74f).unit() * 1.05f
            val grip = world(hand)
            val end = world(hand + back)
            cam.line(this, grip, end, .03f, Color(0xFF78879D))
            cam.line(this, world(hand - back * .04f), grip.to(end, .12f), .048f, Color(0xFF29334A))
            drawCircle(Color(0xFF16181F), (s * .05f).coerceAtLeast(1.2f), cam.at(grip.to(end, .9f)))
        }
    }
    drawFigure(cam, place, h, pose, SkiKit, shadow = false, dim = if (night) .12f else 0f)
    c.skierPx[0] = cam.at(skiAt(r.x, r.z, 1.6f + r.y))
}

private fun DrawScope.drawSkiFloodlights(c: SkiScene, cam: SportCamera) {
    val r = c.run; val n0 = (r.z / 40f).toInt()
    for (i in n0 until n0 + 6) { val z = i * 40f + 20f; for (side in listOf(-1f, 1f)) { val x = side * (Ski.EDGE + 3f); val foot = skiAt(x, z); if (!cam.sees(foot, 1f)) continue
        val top = skiAt(x, z, 9f); val s = cam.scale(top); cam.line(this, foot, top, .12f, Color(0xFF2A2E40)); val tp = cam.at(top)
        drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0x66FFF3C8), Color.Transparent), tp, (s * 3f).coerceAtLeast(2f)), (s * 3f).coerceAtLeast(2f), tp); drawCircle(Color(0xFFFFF8E0), (s * .35f).coerceAtLeast(1.5f), tp)
        val pool = cam.at(skiAt(x - side * 6f, z)); val ps = cam.scale(skiAt(x - side * 6f, z)) * 7f; drawOval(Color(0x22FFF3C8), pool - Offset(ps, ps * .25f), Size(ps * 2f, ps * .5f)) } }
}

// ==================== HOW TO PLAY AND COVER ====================

private fun DrawScope.skiMoment(t: Float, ink: TextMeasurer, level: Int = 3, steer: (SkiRun, Float) -> Float) {
    val r = SkiRun(level, false, 11); val c = SkiScene(r); r.start(); var k = 0f; var tr = 0f
    while (k < t) { r.steer = steer(r, k); r.step(Ski.DT); c.shown = c.shown.mix(if (r.down) SkiPoses.fallen else if (r.air) SkiPoses.air(r.airTime) else SkiPoses.tuck.mix(SkiPoses.carve, (abs(r.turnRate) * .8f).coerceIn(0f, 1f)), .1f); c.lean += ((-r.turnRate * .32f).coerceIn(-.5f, .5f) - c.lean) * .1f
        if (k > tr) { tr = k + .05f; c.tracks += V3(r.x, r.heading, r.z) }; k += Ski.DT }
    c.clock = t; c.camT = t; drawSkiScene(c, ink, false)
}

/** A steering that heads for the middle of the next gate, as a good skier would. */
private fun skiAim(r: SkiRun): Float { val g = r.gates.getOrNull(r.nextGateIndex) ?: return 0f; val dx = g.x - r.x; val dz = (g.z - r.z).coerceAtLeast(2f); return ((kotlin.math.atan2(dx, dz) - r.heading * .3f) * 1.4f).coerceIn(-1f, 1f) }

internal val SkiSlalomGuide = listOf(
    GuidePage("Drag to carve", "Drag left or right: the further you drag, the harder you turn. Let go to point straight down.", 3.4f) { t, ink ->
        skiMoment(t + 2f, ink) { _, k -> sin(k * 1.6f) }
        val sw = sin((t + 2f) * 1.6f); drawFinger(Offset(size.width * (.5f + .18f * sw), size.height * .78f), size.height * .1f, 1f, true)
    },
    GuidePage("Through every gate", "Pass between the two flags of each gate. A missed gate adds two seconds to your time.", 3.6f) { t, ink ->
        skiMoment(t + 3f, ink) { r, _ -> skiAim(r) }
    },
    GuidePage("Trees, bumps and jumps", "Trees knock you over. Over a jump keep the skis pointing down the hill to land clean.", 3.6f) { t, ink ->
        skiMoment(t + 6f, ink, 9) { r, _ -> skiAim(r) }
    },
    GuidePage("Levels and endless", "Beat each course's time to go on. In Endless every gate adds seconds: how far can you go?", 3.0f) { t, ink ->
        skiMoment(t + 9f, ink, 14) { r, _ -> skiAim(r) }
    }
)

internal fun DrawScope.drawSkiSlalomCover() {
    val h = min(size.width, size.height) * .9f; val c = center
    clipPath(Path().apply { addOval(Rect(c, h * .5f)) }) {
        drawRect(Brush.verticalGradient(listOf(Color(0xFF2F7FD6), Color(0xFFD6ECFA)), c.y - h * .5f, c.y), Offset(c.x - h * .5f, c.y - h * .5f), Size(h, h * .5f))
        val ridge = Path().apply { moveTo(c.x - h * .5f, c.y - h * .02f); lineTo(c.x - h * .25f, c.y - h * .26f); lineTo(c.x - h * .1f, c.y - h * .12f); lineTo(c.x + h * .12f, c.y - h * .32f); lineTo(c.x + h * .5f, c.y - h * .04f); lineTo(c.x + h * .5f, c.y + h * .5f); lineTo(c.x - h * .5f, c.y + h * .5f); close() }
        drawPath(ridge, Color(0xFF9DB4D6))
        drawPath(Path().apply { moveTo(c.x - h * .1f, c.y - h * .12f); lineTo(c.x + h * .12f, c.y - h * .32f); lineTo(c.x + h * .22f, c.y - h * .23f); lineTo(c.x + h * .12f, c.y - h * .2f); close() }, Color.White)
        drawPath(Path().apply { moveTo(c.x - h * .5f, c.y + h * .02f); quadraticTo(c.x, c.y - h * .1f, c.x + h * .5f, c.y + h * .06f); lineTo(c.x + h * .5f, c.y + h * .5f); lineTo(c.x - h * .5f, c.y + h * .5f); close() }, Brush.verticalGradient(listOf(Color(0xFFE6EEF8), Color.White), c.y - h * .05f, c.y + h * .5f))
        // A carved line in the snow, a gate, spray and the skier leaning into the turn.
        drawPath(Path().apply { moveTo(c.x - h * .35f, c.y + h * .5f); cubicTo(c.x - h * .3f, c.y + h * .2f, c.x + h * .2f, c.y + h * .25f, c.x + h * .05f, c.y + h * .02f) }, Color(0x40809ABF), style = Stroke(h * .02f))
        for ((i, col) in listOf(Color(0xFFE8322E), Color(0xFF1F5FD8)).withIndex()) { val x = c.x + (if (i == 0) h * .24f else -h * .28f); val y = c.y + (if (i == 0) -h * .02f else h * .06f); drawLine(Color(0xFF26262E), Offset(x, y + h * .12f), Offset(x, y - h * .05f), h * .012f); drawRect(col, Offset(x - (if (i == 0) h * .07f else 0f), y - h * .045f), Size(h * .07f, h * .06f)) }
        val cam = SportCamera().apply { zoom = 1.0f; mid = .45f; fit(Size(h, h)); look(V3(-.6f, 1.6f, -4.6f), V3(0f, .7f, 0f)) }
        translate(c.x - h / 2, c.y - h / 2) {
            val hd = .7f; fun w(lx: Float, lz: Float) = V3(lx * cos(hd) + lz * sin(hd), .03f, -lx * sin(hd) + lz * cos(hd))
            for (k in listOf(-1f, 1f)) cam.line(this, w(k * .13f, -.85f), w(k * .13f, .95f), .07f, Color(0xFF16181F), StrokeCap.Round)
            drawFigure(cam, V3(0f, 0f, 0f), hd, Pose(SkiPoses.carve.f.copyOf().also { it[27] = -.4f }), SkiKit)
            for (i in 0 until 30) { val a = scatter(i, 3) * SkiPi; val p = cam.at(V3(-.6f - scatter(i, 5) * 1.2f, .1f + scatter(i, 6) * .9f, -.3f + scatter(i, 7) * .6f)); drawCircle(Color.White, h * (.004f + .008f * scatter(i, 8)), p); if (a > 9f) Unit }
        }
    }
    drawCircle(Color.White.copy(alpha = .85f), h * .5f, c, style = Stroke(h * .022f))
}
