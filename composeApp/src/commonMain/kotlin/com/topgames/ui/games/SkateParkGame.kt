package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.SwapHoriz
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
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.rememberTextMeasurer
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private const val SkatePi = PI.toFloat()
private val SkateKit = Kit(Color(0xFF2EB8A8), trousers = Color(0xFF2B3A5A), trim = Color(0xFFFFD23F), skin = Color(0xFFC98B5E), hair = Color(0xFF1C1410), hat = Hat.HELMET, hatColour = Color(0xFFE8322E), shoes = Color(0xFFF2F2F2), socks = Color(0xFFF2F2F2), pads = true, sleeves = false)
private enum class SkateStage { READY, RIDE, DONE }

private class SkateScene(var ride: SkateSession) {
    var clock = 0f; val motes = Motes(200); val say = Duel2pSay()
    var shout = ""; var shoutAt = -9f; var shoutColour = Color.White; var shake = 0f
    var shown = SkatePoses.ride; var camX = 0f; var camY = 0f; var rollAt = 0f; var grindAt = 0f; var crouch = 0f
    var cameraTime = -1f
    val skaterPx = arrayOf(Offset.Zero)
    /** A ring spreading on the ground where the board came down: where (metres) and when. */
    var lift = 0f; var ringX = 0f; var ringY = 0f; var ringAt = -9f; var ringBig = 0f
}

@Composable
internal fun SkateParkGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(state.gameSessionKey, endless) { SkateParkYard(game, state, store, endless) }
}

@Composable
private fun SkateParkYard(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<SkateState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) }
    var now by remember(session) { mutableStateOf(saved ?: SkateState(level, endless, seed = Random.nextInt(1, 1_000_000))) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }
    val mode = if (endless) (if (now.street) SkateMode.STREET else SkateMode.PIPE) else Skate.mode(now.level)
    val goal = if (endless) null else Skate.goal(now.level)
    val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer(); val dens = androidx.compose.ui.platform.LocalDensity.current.density
    val scene = remember(session, mode) { SkateScene(SkateSession(mode, now.level, endless, now.seed)) }; val clock = remember(session, mode) { SportClock(Skate.DT) }
    var stage by remember(session, mode) { mutableStateOf(SkateStage.READY) }; var cheer by remember { mutableStateOf<String?>(null) }; var tick by remember { mutableStateOf(0) }
    fun shout(text: String, col: Color = Color.White) { scene.shout = text; scene.shoutAt = scene.clock; scene.shoutColour = col }
    fun restart() { cheer = null; scene.ride = SkateSession(mode, now.level, endless, now.seed + now.sessions); stage = SkateStage.READY; scene.cameraTime = -1f }

    val handle: (SkateEvent, Float) -> Unit = { e, v ->
        val c = scene; val r = c.ride
        when (e) {
            SkateEvent.PUMP -> { store.playClip("skate_pump.wav", 0, .2f + .3f * v); c.crouch = 1f; if (v > .75f) c.say.say("Pump!", c.skaterPx[0] - Offset(0f, 30f * dens), Color(0xFFB8F5C0)) }
            SkateEvent.POP -> { store.playClip("skate_pop.wav", Random.nextInt(-1, 2), .5f); c.crouch = 1f }
            SkateEvent.LIP -> { store.playClip("skate_pop.wav", -3, .35f) }
            SkateEvent.LAND -> {
                store.playClip("skate_land.wav", Random.nextInt(-1, 2), .5f); c.crouch = 1f
                val (lx, ly) = if (r.mode == SkateMode.PIPE) r.pipePlace().let { it.first to it.second } else r.x to r.y
                c.ringX = lx; c.ringY = ly; c.ringAt = c.clock
                // A landed trick: its name pops up in rimmed letters with its points, and more dust flies.
                val t = if (v >= 1f) SkateTrick.entries[v.toInt() - 1] else null
                c.ringBig = if (t != null) 1f else .5f; skatePuff(c, if (t != null) 16 else 7)
                if (t != null) { c.say.say("${t.title}!", c.skaterPx[0] - Offset(0f, 20f * dens), Color(0xFFB8F5C0), big = true); store.playClip("skate_land.wav", 3, .3f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
            }
            SkateEvent.BAIL -> { store.playClip("skate_bail.wav", 0, .7f); store.playClip("crowd_ooh.wav", gain = .25f); c.shake = 1f; shout("Bail!", Color(0xFFFFB0A0)); haptic.performHapticFeedback(HapticFeedbackType.LongPress); skatePuff(c, 14) }
            SkateEvent.TRICK -> { val t = SkateTrick.entries[v.toInt()]; store.playClip("skate_flip.wav", if (t.flips != 0f) Random.nextInt(0, 3) else Random.nextInt(-3, -1), .45f); c.say.say(t.title, c.skaterPx[0] - Offset(0f, 34f * dens), Color(0xFFFFE27A)) }
            SkateEvent.GRIND_ON -> { store.playClip("skate_grind.wav", 0, .5f); c.grindAt = c.clock + .4f; c.say.say("Grind!", c.skaterPx[0] - Offset(0f, 30f * dens), Color(0xFF9EE7FF), big = true); repeat(14) { skateSpark(c) } }
            SkateEvent.GRIND_OFF -> { store.playClip("skate_land.wav", 2, .3f) }
            SkateEvent.BANK -> { val pts = v.toInt(); store.playClip("crowd_clap.wav", gain = (.15f + pts / 20000f).coerceAtMost(.5f)); if (pts >= 2000) store.playClip("crowd_cheer.wav", gain = .35f); shout("+${skateNum(pts)}", Color(0xFFB8F5C0)) }
            SkateEvent.PUSH -> store.playClip("skate_roll.wav", 2, .35f)
            SkateEvent.CLACK -> {}
        }
    }

    // Resolve once per ride. Starting again during the cheer cancels the old result.
    LaunchedEffect(scene.ride, stage) {
        if (stage != SkateStage.DONE || goal == null || finished) return@LaunchedEffect
        val ride = scene.ride
        if (ride.met(goal)) {
            cheer = "Goal done!"
            store.playEffect(FoleyEffect.SUGAR_WIN)
            delay(1500)
            cheer = null
            finished = true
            store.recordVaultWin(game, 100 + now.level * 12 + ride.score / 50, goal.text() + "!", Skate.stars(ride.score, now.level))
        } else {
            shout("Time!", Color.White)
            delay(1200)
            finished = true
            val tip = when (goal.kind) {
                SkateGoalKind.AIR -> "Tap while rolling down a wall to pump for more air"
                SkateGoalKind.GRIND -> "Ollie early and come down on top of a rail or ledge"
                SkateGoalKind.TRICK, SkateGoalKind.COMBO -> "Swipe right after take-off to finish the trick before landing"
                else -> "Chain tricks before landing to multiply your points"
            }
            store.recordVaultLoss(game, "${skateNum(ride.score)} points, goal not done", tip)
        }
    }

    SportLoop(clock, !finished && stage == SkateStage.RIDE) { dt ->
        val c = scene; val r = c.ride; c.clock += dt; c.motes.step(dt); c.say.step(dt); c.shake = max(0f, c.shake - dt * 3f); c.crouch = max(0f, c.crouch - dt * 3.5f)
        r.step(dt, handle)
        if (!r.air && !r.bailed && r.grind == null && r.speed > 1f && c.clock > c.rollAt) { c.rollAt = c.clock + .45f; store.playClip("skate_roll.wav", ((r.speed - 5f) / 1.5f).toInt().coerceIn(-3, 4), (.08f + r.speed * .012f).coerceAtMost(.2f)) }
        if (r.grind != null) { if (c.clock > c.grindAt) { c.grindAt = c.clock + .42f; store.playClip("skate_grind.wav", Random.nextInt(-1, 2), .35f) }; repeat(2) { skateSpark(c) } }
        c.shown = c.shown.mix(skatePose(r, c), min(1f, dt * 16f))
        if (r.over || (goal != null && r.met(goal))) stage = SkateStage.DONE
        if ((c.clock * 8).toInt() != ((c.clock - dt) * 8).toInt()) tick++
    }

    fun begin() { if (stage == SkateStage.READY && !finished) { stage = SkateStage.RIDE; store.playTap(); shout(if (mode == SkateMode.PIPE) "Drop in!" else "Go!", Color(0xFFFFE27A)) } }
    val r = scene.ride; tick
    SportTable(
        top = { m, _ ->
            val comboLine = if (r.comboTricks.isNotEmpty()) "${skateNum(r.comboPts)} x ${max(1, r.combo)}" else skateNum(r.score)
            if (goal == null) GoalCard(m, "Free session  ·  ${if (mode == SkateMode.PIPE) "Halfpipe" else "Street"}  ·  best ${skateNum(now.best)}", comboLine, badge = "${r.time.toInt() / 60}:${(r.time.toInt() % 60).toString().padStart(2, '0')}", badgeLabel = "time")
            else GoalCard(m, "Level ${now.level}  ·  ${goal.text()}", comboLine, progress = r.progress(goal), badge = "${r.clock.toInt()}", badgeLabel = "seconds", low = r.clock < 10f && stage == SkateStage.RIDE)
        },
        tools = { m, wide -> ToolGrid(m, wide,
            { ToolTile(it, Icons.Rounded.Replay, "Again", ready = stage != SkateStage.READY || r.time > 0f) { store.playTap(); if (endless && r.score > now.best) { now = now.copy(best = r.score, sessions = now.sessions + 1); store.updateVaultBestScore(game, r.score) }; restart() } },
            { if (endless) ToolTile(it, Icons.Rounded.SwapHoriz, if (now.street) "Halfpipe" else "Street") { store.playTap(); if (r.score > now.best) { now = now.copy(best = r.score); store.updateVaultBestScore(game, r.score) }; now = now.copy(street = !now.street, sessions = now.sessions + 1) } },
            { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, true) }) }, slim = .52f, broad = 1.9f
    ) { _ ->
        Box(Modifier.fillMaxSize()) {
            Canvas(Modifier.fillMaxSize().sportFrame().semantics { contentDescription = "Skate park. Tap to " + (if (mode == SkateMode.PIPE) "pump" else "ollie") + "; swipe in the air for tricks" }
                .arcadeKeys { key, down ->
                    if (!down) return@arcadeKeys key in listOf(Key.Spacebar, Key.DirectionUp, Key.DirectionDown, Key.DirectionLeft, Key.DirectionRight, Key.Q, Key.E, Key.Z, Key.C)
                    if (stage == SkateStage.DONE) return@arcadeKeys false
                    begin()
                    when (key) {
                        Key.Spacebar -> scene.ride.tap(handle)
                        Key.DirectionUp -> scene.ride.swipe(0f, -1f, handle)
                        Key.DirectionDown -> scene.ride.swipe(0f, 1f, handle)
                        Key.DirectionLeft -> scene.ride.swipe(-1f, 0f, handle)
                        Key.DirectionRight -> scene.ride.swipe(1f, 0f, handle)
                        Key.Q -> scene.ride.swipe(-1f, -1f, handle)
                        Key.E -> scene.ride.swipe(1f, -1f, handle)
                        Key.Z -> scene.ride.swipe(-1f, 1f, handle)
                        Key.C -> scene.ride.swipe(1f, 1f, handle)
                        else -> return@arcadeKeys false
                    }
                    true
                }
                .pointerInput(session, mode) {
                    awaitPointerEventScope {
                        var from = Offset.Zero; var swiped = false; var started = false
                        while (true) {
                            val e = awaitPointerEvent(); val ch = e.changes.firstOrNull() ?: continue
                            if (stage == SkateStage.DONE) { ch.consume(); continue }
                            if (ch.pressed && !ch.previousPressed) { from = ch.position; swiped = false; started = stage == SkateStage.READY; begin() }
                            else if (ch.pressed && !swiped) { val d = ch.position - from; if (d.getDistance() > 28f * density) { swiped = true; scene.ride.swipe(d.x, d.y, handle) } }
                            else if (!ch.pressed && ch.previousPressed && !swiped && !started) scene.ride.tap(handle)
                            ch.consume()
                        }
                    }
                }) {
                clock.frame; drawSkateScene(scene, ink, true)
            }
            Duel2pSayLayer(scene.say, Modifier.fillMaxSize())
            Cheer(cheer)
            if (stage == SkateStage.READY && !finished && cheer == null) NotePill((goal?.text() ?: "Ride as long as you like") + ". " + (if (mode == SkateMode.PIPE) "Tap rolling down to pump" else "Tap to ollie") + ", swipe in the air. Touch to start", BiasAlignment(0f, .9f))
        }
    }
}

/** A spark off the metal under a grind: bright, quick, thrown back and falling. */
private fun skateSpark(c: SkateScene) { val r = c.ride; val rng = c.motes.rng; c.motes.add(r.x - .3f + rng.nextFloat() * .6f, r.y, -1.5f - rng.nextFloat() * 3f, .8f + rng.nextFloat() * 2.2f, .02f, .25f + rng.nextFloat() * .25f, if (rng.nextBoolean()) Color(0xFFFFE08A) else Color(0xFFFFA040), pull = -9f, kind = 2) }

private fun skatePuff(c: SkateScene, n: Int) { val r = c.ride; val (x, y) = if (r.mode == SkateMode.PIPE) r.pipePlace().let { it.first to it.second } else r.x to r.y; val rng = c.motes.rng; repeat(n) { c.motes.add(x + (rng.nextFloat() - .5f) * .6f, y + .05f, (rng.nextFloat() - .5f) * 2f, rng.nextFloat() * 1.2f, .03f + rng.nextFloat() * .04f, .4f + rng.nextFloat() * .3f, Color(0xFFD8D0C0), pull = -5f, kind = 1) } }

// ==================== POSES ====================

private object SkatePoses {
    private fun v(x: Float, y: Float, z: Float) = V3(x, y, z)
    // The skater faces the camera, feet apart along the board (the figure's own x).
    val ride = Pose(hip = v(0f, .84f, 0f), lean = v(.03f, .48f, .05f), lh = v(-.50f, 1.05f, .05f), rh = v(.46f, .98f, .02f), lf = v(-.24f, .07f, 0f), rf = v(.24f, .07f, 0f), nod = .05f, head = -.6f)
    val low = Pose(hip = v(0f, .62f, -.06f), lean = v(.04f, .44f, .14f), lh = v(-.46f, .80f, .16f), rh = v(.44f, .76f, .14f), lf = v(-.26f, .07f, 0f), rf = v(.26f, .07f, 0f), nod = -.1f, head = -.6f)
    val air = Pose(hip = v(0f, .80f, 0f), lean = v(0f, .46f, .1f), lh = v(-.55f, 1.15f, 0f), rh = v(.52f, 1.12f, 0f), lf = v(-.22f, .22f, 0f), rf = v(.22f, .22f, 0f), nod = .1f, head = -.5f)
    val grab = Pose(hip = v(0f, .72f, -.04f), lean = v(0f, .40f, .22f), lh = v(-.55f, 1.0f, .1f), rh = v(.05f, .32f, .14f), lf = v(-.2f, .32f, 0f), rf = v(.2f, .32f, 0f), nod = -.3f, head = -.3f)
    val flip = Pose(hip = v(0f, .86f, 0f), lean = v(0f, .48f, .04f), lh = v(-.58f, 1.2f, .05f), rh = v(.56f, 1.18f, .05f), lf = v(-.22f, .40f, .08f), rf = v(.22f, .30f, -.06f), nod = -.2f, head = -.2f)
    val fallen = Pose(hip = v(0f, .22f, 0f), lean = v(.35f, .25f, .25f), lh = v(-.45f, .15f, .3f), rh = v(.5f, .25f, .2f), lf = v(-.4f, .2f, -.2f), rf = v(.1f, .35f, -.4f), nod = .4f, roll = .8f)
    val grind = Pose(hip = v(0f, .70f, 0f), lean = v(.05f, .45f, .1f), lh = v(-.62f, 1.02f, .1f), rh = v(.60f, .98f, .0f), lf = v(-.22f, .07f, 0f), rf = v(.22f, .07f, 0f), nod = -.15f, head = -.7f)
    // Pumping: knees deep and arms driving down and forward.
    val pump = Pose(hip = v(0f, .56f, -.08f), lean = v(.02f, .42f, .20f), lh = v(-.34f, .66f, .32f), rh = v(.34f, .62f, .30f), lf = v(-.27f, .07f, 0f), rf = v(.27f, .07f, 0f), nod = -.2f, head = -.6f)
    // Melon: the back hand reaches behind to the heel edge.
    val melon = Pose(hip = v(0f, .72f, -.02f), lean = v(0f, .40f, .18f), lh = v(-.60f, 1.12f, 0f), rh = v(-.08f, .34f, -.16f), lf = v(-.2f, .33f, 0f), rf = v(.2f, .33f, 0f), nod = -.25f, head = -.4f)
    // Method: board pulled up behind, back arched, free arm high.
    val method = Pose(hip = v(0f, .80f, .04f), lean = v(0f, .42f, -.16f), lh = v(-.62f, 1.25f, .06f), rh = v(.08f, .48f, -.30f), lf = v(-.24f, .46f, -.26f), rf = v(.24f, .46f, -.26f), nod = .25f, head = -.5f)
    // A flat spin: feet lifted clear and level so the board can turn under them.
    val spin = Pose(hip = v(0f, .88f, 0f), lean = v(0f, .48f, .06f), lh = v(-.56f, 1.15f, .05f), rh = v(.54f, 1.12f, .05f), lf = v(-.24f, .38f, 0f), rf = v(.24f, .38f, 0f), nod = -.25f, head = -.3f)
}

private fun skatePose(r: SkateSession, c: SkateScene): Pose = when {
    r.bailed -> SkatePoses.fallen
    r.grind != null -> SkatePoses.grind
    r.air -> { val t = r.trick; val on = t != null && r.trickT < t.time
        when { t == null || !on -> SkatePoses.air; t == SkateTrick.GRAB -> SkatePoses.grab; t == SkateTrick.MELON -> SkatePoses.melon; t == SkateTrick.METHOD -> SkatePoses.method; t == SkateTrick.SHOVE -> SkatePoses.spin; else -> SkatePoses.flip } }
    r.time - r.lastPump < .3f && r.pumpQ > 0f -> SkatePoses.pump
    else -> SkatePoses.ride.mix(SkatePoses.low, c.crouch * .9f)
}

// ==================== DRAWING ====================

private class SkateView(val ppm: Float, val ox: Float, val oy: Float) { fun at(x: Float, y: Float) = Offset(ox + x * ppm, oy - y * ppm) }

private fun DrawScope.drawSkateScene(c: SkateScene, ink: TextMeasurer, live: Boolean) {
    val r = c.ride; val night = Look.dark; val aspect = size.width / size.height
    val pipe = r.mode == SkateMode.PIPE
    val (bx, by, bang) = if (pipe) r.pipePlace() else Triple(r.x, r.y, if (r.grind != null) 0f else skateSlope(r))
    // The camera keeps the skater big (about a fifth of the picture tall): the whole halfpipe when it fits across, otherwise a
    // smooth follow that keeps the deck ahead in view; along the street, the skater on the left third looking ahead.
    val ppm = skatePpm(size, pipe); val viewW = size.width / ppm
    val wantX = skateCamGoal(r, viewW, bx)
    val wantY = if (pipe) 0f else r.ground(bx)
    // Follow simulation time. Extra redraws should never move the camera.
    val elapsed = c.clock - c.cameraTime
    fun follow(rate: Float) = if (c.cameraTime < 0f || elapsed < 0f) 1f else 1f - exp(-rate * elapsed)
    c.camX += (wantX - c.camX) * follow(7f)
    c.camX = c.camX.coerceIn(bx - viewW * .31f, bx + viewW * .31f)
    c.camY += (wantY - c.camY) * follow(5f)
    val groundAt = size.height * (if (pipe) .87f else (if (aspect < 1f) .70f else .74f))
    val upLimit = if (pipe) max(0f, (by + 2.1f) * ppm - groundAt * .96f) else 0f
    c.lift += (upLimit - c.lift) * follow(10f)
    c.cameraTime = c.clock
    val v = SkateView(ppm, size.width / 2 - c.camX * ppm, groundAt + c.camY * ppm + c.lift)
    val sh = if (c.shake > 0f) Offset(sin(c.clock * 70f) * c.shake * size.minDimension * .006f, cos(c.clock * 53f) * c.shake * size.minDimension * .005f) else Offset.Zero
    translate(sh.x, sh.y) {
        drawSkateBack(c, v, night, pipe, ink)
        if (pipe) drawSkatePipe(v, night) else drawSkateStreet(c, v, night)
        // The skater on the board, turned with the surface.
        val foot = v.at(bx, by)
        rotate(-bang * 180f / SkatePi, foot) {
            drawSkateBoard(foot, ppm, r, c.clock)
            val zoom = ppm * 8f / size.height; val cam = SportCamera().apply { this.zoom = zoom; mid = .5f; fit(size); look(V3(0f, 1f, -8f), V3(0f, 1f, 0f)) }
            val o = cam.at(V3(0f, 0f, 0f)); val lift = if (r.air) .1f else .14f
            val pose = c.shown; val facing = SkatePi
            translate(foot.x - o.x, foot.y - o.y - lift * ppm) { drawFigure(cam, V3(0f, 0f, 0f), facing, if (r.facing >= 0f) pose else skateMirror(pose), SkateKit, dim = if (night) .12f else 0f) }
        }
        c.skaterPx[0] = v.at(bx, by + 1.8f)
        // The landing ring, then dust and sparks (sparks with a glow).
        val ra = c.clock - c.ringAt; if (ra in 0f..(.45f)) { val k = ra / .45f; val at = v.at(c.ringX, c.ringY); val w = ppm * (.5f + 1.3f * k) * (.6f + .4f * c.ringBig); drawOval(Color.White.copy(alpha = (1f - k) * .55f * (.5f + .5f * c.ringBig)), at - Offset(w, w * .16f), Size(w * 2, w * .32f), style = Stroke(ppm * .05f * (1f - k) + 1f)) }
        c.motes.each { m -> val p = v.at(m.x, m.y); if (m.kind == 2) { drawCircle(m.color.copy(alpha = (1f - m.k) * .35f), 5f * density, p); drawCircle(Color.White.copy(alpha = 1f - m.k), 1.6f * density, p); drawLine(m.color.copy(alpha = 1f - m.k), p, p - Offset(m.vx, -m.vy) * (ppm * .02f), 1.5f * density) } else drawCircle(m.color.copy(alpha = (1f - m.k) * .7f), (m.r * ppm).coerceAtLeast(1f), p) }
    }
    drawRect(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.Transparent, Color.Black.copy(alpha = if (night) .4f else .14f)), center, size.maxDimension * .75f))
    // The combo building up, rimmed so it reads over any wall.
    if (live && r.comboTricks.isNotEmpty()) {
        val names = r.comboTricks.filter { it != SkateTrick.AIR }.map { it.title }.takeLast(4).joinToString(" + ")
        duel2pText(ink, names, Offset(size.width / 2, size.height * .14f), min(size.width, size.height) * .04f, Color.White)
        duel2pText(ink, "${skateNum(r.comboPts)} x ${max(1, r.combo)}", Offset(size.width / 2, size.height * .2f), min(size.width, size.height) * .055f, Color(0xFFFFE27A))
    }
    drawShout(ink, c.shout, c.clock - c.shoutAt, Offset(size.width / 2, size.height * .3f), min(size.width * .14f, size.height * .09f), c.shoutColour, 1.2f)
}

/** Pixels per metre: the skater about a fifth of the picture tall (a little smaller on the street, to see what comes). */
private fun skatePpm(size: Size, pipe: Boolean) = size.height * (if (pipe) .098f else .088f)
/** Where the camera wants its middle: the halfpipe's middle when it all fits, else following the skater; ahead on the street. */
private fun skateCamGoal(r: SkateSession, viewW: Float, bx: Float): Float {
    if (r.mode == SkateMode.STREET) return bx + viewW * .22f
    val span = Skate.FLAT + Skate.R + 2.4f
    if (viewW >= 2 * (Skate.FLAT + Skate.R) + 1.6f) return 0f
    val room = max(0f, span - viewW / 2); return (bx * .92f).coerceIn(-room, room)
}

private fun skateMirror(p: Pose) = Pose(p.f.copyOf().also { f -> for (i in listOf(0, 3, 8, 11, 14, 17)) f[i] = -f[i]; f[20] = -f[20]; val l = floatArrayOf(f[8], f[9], f[10]); f[8] = f[11]; f[9] = f[12]; f[10] = f[13]; f[11] = l[0]; f[12] = l[1]; f[13] = l[2]; val lf = floatArrayOf(f[14], f[15], f[16]); f[14] = f[17]; f[15] = f[18]; f[16] = f[19]; f[17] = lf[0]; f[18] = lf[1]; f[19] = lf[2] })
private fun skateSlope(r: SkateSession): Float { val a = r.ground(r.x - .3f); val b = r.ground(r.x + .3f); return if (r.air) 0f else kotlin.math.atan2(b - a, .6f) }

private fun DrawScope.drawSkateBoard(foot: Offset, ppm: Float, r: SkateSession, t: Float) {
    // Seen from the side: a deck with kicked nose and tail, trucks and four wheels (two show). Flips roll it along its
    // length (its width shows as it turns, grip tape black on top, a painted graphic underneath); spins turn it flat.
    val trick = r.trick; val k = if (trick != null && r.air) (r.trickT / trick.time).coerceIn(0f, 1f) else 1f
    val ease = k * k * (3f - 2f * k)
    val flipA = (trick?.flips ?: 0f) * ease * 2 * SkatePi; val spinA = (trick?.spins ?: 0f) * ease * 2 * SkatePi
    val lift = when { !r.air -> 0f; trick != null && k < 1f && trick.grab -> .26f; trick != null && k < 1f -> .2f + .1f * sin(k * SkatePi); else -> .08f } * ppm
    val len = .86f * ppm * abs(cos(spinA)).coerceAtLeast(.16f); val th = .065f * ppm; val wide = .22f * ppm
    val up = cos(flipA); val side = sin(flipA)
    val c = foot - Offset(0f, lift + .11f * ppm)
    val h = th + wide * abs(side)
    val wheelR = .04f * ppm; val axle = .30f * len / .86f
    // Wheels on the side that faces down (or up, when the board is upside down).
    fun wheels() { for (sx in listOf(-1f, 1f)) { val base = c + Offset(sx * axle, up * (h / 2 + wheelR * .9f)); drawLine(Color(0xFF9AA0A8), c + Offset(sx * axle, up * h * .4f), base, th * .7f); drawCircle(Color(0xFFF4EAD0), wheelR, base); drawCircle(Color(0xFFC0B48C), wheelR * .45f, base); drawCircle(Color.White.copy(alpha = .6f), wheelR * .3f, base - Offset(wheelR * .3f, wheelR * .3f)) } }
    if (up >= 0f) wheels()
    val deck = Path().apply {
        val l = len / 2; val kick = .06f * ppm
        moveTo(-l, -kick - h / 2); quadraticTo(-l * .86f, -h / 2, -l * .7f, -h / 2); lineTo(l * .7f, -h / 2); quadraticTo(l * .86f, -h / 2, l, -kick - h / 2)
        lineTo(l, -kick + h / 2 - th * .3f); quadraticTo(l * .86f, h / 2, l * .7f, h / 2); lineTo(-l * .7f, h / 2); quadraticTo(-l * .86f, h / 2, -l, -kick + h / 2 - th * .3f); close()
    }
    translate(c.x, c.y) {
        drawPath(deck, if (up >= 0f) Color(0xFF8A5A34) else Color(0xFFE8322E))
        // The face toward us as it rolls: grip tape or the graphic.
        if (abs(side) > .15f) clipPath(deck) { if (side * up >= 0f) drawRect(Color(0xFF1C1C22), Offset(-len, -h), Size(len * 2, h * 2)) else { drawRect(Color(0xFFE8322E), Offset(-len, -h), Size(len * 2, h * 2)); drawCircle(Color(0xFFFFD23F), h * .38f, Offset.Zero); drawCircle(Color(0xFF2EC4E8), h * .2f, Offset(len * .25f, 0f)) } }
        else { drawRect(Color(0xFF1C1C22), Offset(-len, -h / 2 - th), Size(len * 2, th * .9f)); drawLine(Color(0xFFFFD23F), Offset(-len * .32f, h * .1f), Offset(len * .32f, h * .1f), max(1f, th * .25f)) }
        drawPath(deck, Color(0xFF14101C).copy(alpha = .8f), style = Stroke(max(1.2f, th * .18f)))
    }
    if (up < 0f) wheels()
}

private fun DrawScope.drawSkateBack(c: SkateScene, v: SkateView, night: Boolean, pipe: Boolean, ink: TextMeasurer) {
    val t = c.clock; val hz = v.oy - 4.4f * v.ppm
    drawRect(Brush.verticalGradient(if (night) listOf(Color(0xFF0A0E24), Color(0xFF241A4A), Color(0xFF4A2A5A)) else listOf(Color(0xFF3F9AE8), Color(0xFF8CCAF2), Color(0xFFFFE6C8)), 0f, max(1f, hz)), size = Size(size.width, max(1f, hz) + 2f))
    if (night) for (i in 0 until 50) drawCircle(Color.White.copy(alpha = .3f + .4f * abs(sin(t * (.5f + scatter(i, 3)) + i))), density * (.6f + scatter(i, 4)), Offset(scatter(i, 1) * size.width, scatter(i, 2) * hz * .7f))
    else { val sun = Offset(size.width * .8f, hz * .25f); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White.copy(alpha = .6f), Color.Transparent), sun, size.minDimension * .2f), size.minDimension * .2f, sun); drawCircle(Color(0xFFFFFBEA), size.minDimension * .035f, sun)
        for (i in 0 until 3) drawPuffCloud(Offset(((scatter(i, 2) + t * .006f) % 1.3f - .15f) * size.width, hz * (.2f + .25f * scatter(i, 3))), size.minDimension * .04f, Color.White.copy(alpha = .9f)) }
    // A city skyline far behind, sliding slowly.
    val slide = -c.camX * v.ppm * .12f
    for (i in -2 until 26) { val bw = size.width * .07f; val x = ((i * bw * 1.05f + slide) % (size.width + bw * 4)) - bw * 2; val h = hz * (.25f + .45f * scatter(i + 40, 2)); val col = if (night) Color(0xFF1A1E3A) else Color(0xFF8AA0BE)
        drawRect(col, Offset(x, hz - h), Size(bw, h + 2f)); for (wy in 0 until (h / (bw * .35f)).toInt()) for (wx in 0..2) if (scatter(i * 31 + wy * 3 + wx, 5) < (if (night) .45f else .25f)) drawRect(if (night) Color(0xFFFFD98A).copy(alpha = .8f) else Color.White.copy(alpha = .35f), Offset(x + bw * (.12f + wx * .3f), hz - h + wy * bw * .35f + bw * .1f), Size(bw * .16f, bw * .14f)) }
    // A painted concrete wall nearer in: panels, big tags in rimmed letters, a chain-link fence on top.
    val slide2 = -c.camX * v.ppm * .45f; val wallTop = hz + (v.oy - hz) * .1f; val wallH = v.oy - wallTop
    drawRect(Brush.verticalGradient(if (night) listOf(Color(0xFF34304A), Color(0xFF221E2C)) else listOf(Color(0xFFE2D6C2), Color(0xFFC0B29C)), wallTop, v.oy), Offset(0f, wallTop), Size(size.width, size.height - wallTop))
    val panel = size.width * .22f
    run { var px = (slide2 % panel) - panel; while (px < size.width) { drawLine(Color.Black.copy(alpha = .10f), Offset(px, wallTop), Offset(px, v.oy), density * 1.5f); px += panel } }
    drawRect(Color.Black.copy(alpha = .12f), Offset(0f, wallTop), Size(size.width, wallH * .05f))
    // The fence: posts and a diamond mesh against the sky.
    val fenceTop = wallTop - wallH * .32f
    run { var fx = ((slide2 * 1.02f) % (panel * .5f)) - panel; while (fx < size.width + panel) { val d = wallH * .08f; var y = fenceTop; while (y < wallTop) { drawLine(Color(0xFF7A8496).copy(alpha = .45f), Offset(fx, y), Offset(fx + d, y + d), density * .8f); drawLine(Color(0xFF7A8496).copy(alpha = .45f), Offset(fx + d, y), Offset(fx, y + d), density * .8f); y += d }; fx += d } }
    run { var px = (slide2 % panel) - panel; while (px < size.width) { drawLine(Color(0xFF5A6070), Offset(px, fenceTop - density * 4), Offset(px, wallTop), density * 2.5f); px += panel }; drawLine(Color(0xFF5A6070), Offset(0f, fenceTop), Offset(size.width, fenceTop), density * 2f) }
    // Pennant bunting strung from post to post, fluttering.
    run { val cols2 = listOf(Color(0xFFFF4E8A), Color(0xFFFFD23F), Color(0xFF2EC4E8), Color(0xFF7CE38B)); val step = panel / 6f; var bx = (slide2 % panel) - panel; var i = 0
        while (bx < size.width + panel) { val sag = sin((((bx - slide2) / panel) % 1f + 1f) % 1f * SkatePi) * wallH * .06f; val top = Offset(bx, fenceTop + wallH * .02f + sag); val flap = sin(t * 5f + i) * step * .12f
            drawPath(Path().apply { moveTo(top.x - step * .4f, top.y); lineTo(top.x + step * .4f, top.y); lineTo(top.x + flap, top.y + step * .9f); close() }, cols2[((i % 4) + 4) % 4].copy(alpha = if (night) .55f else .95f)); bx += step; i++ }
        var lx = (slide2 % panel) - panel; while (lx < size.width + panel) { val path = Path(); for (j in 0..12) { val x = lx + panel * j / 12f; val y = fenceTop + wallH * .02f + sin(j / 12f * SkatePi) * wallH * .06f; if (j == 0) path.moveTo(x, y) else path.lineTo(x, y) }; drawPath(path, Color(0xFF3A3A48).copy(alpha = .6f), style = Stroke(density)); lx += panel } }
    val words = listOf("SK8", "RAD!", "FLOW", "OLLIE", "GRIND", "WOW")
    val cols = listOf(Color(0xFFFF4E8A), Color(0xFF2EC4E8), Color(0xFFFFD23F), Color(0xFF7CE38B), Color(0xFFB57EDC), Color(0xFFFF8A3D))
    val tagW = size.width * .42f
    for (i in -1 until 40) { val x = i * tagW + slide2; if (x < -tagW || x > size.width + tagW) continue
        val wi = ((i % words.size) + words.size) % words.size; val at = Offset(x + tagW * .5f, wallTop + wallH * (.22f + .08f * scatter(i + 50, 3)))
        val col = cols[(wi + 2) % cols.size].copy(alpha = if (night) .7f else 1f)
        // A spray cloud behind each tag, then the letters, tilted a little.
        drawOval(cols[wi].copy(alpha = if (night) .18f else .28f), Offset(at.x - tagW * .36f, at.y - wallH * .16f), Size(tagW * .72f, wallH * .32f))
        rotate(-8f + 16f * scatter(i + 7, 2), at) { duel2pText(ink, words[wi], at, min(wallH * .22f, tagW * .32f), col, rim = Color(0xFF1C1430), alpha = .9f) }
        drawCircle(Color.White.copy(alpha = .6f), wallH * .02f, at + Offset(tagW * .24f, -wallH * .1f)) }
    if (night) for (i in 0 until 3) { val x = size.width * (.15f + i * .35f); val top = Offset(x, hz * .9f); drawLine(Color(0xFF3A3A48), top, Offset(x, v.oy), 4f * density); drawPath(Path().apply { moveTo(top.x - 6f * density, top.y); lineTo(top.x - size.width * .14f, v.oy); lineTo(top.x + size.width * .14f, v.oy); lineTo(top.x + 6f * density, top.y); close() }, Brush.verticalGradient(listOf(Color(0x40FFF2C8), Color(0x08FFF2C8)), top.y, v.oy)); drawCircle(Color(0xFFFFF6D8), 5f * density, top) }
}

private fun DrawScope.drawSkatePipe(v: SkateView, night: Boolean) {
    // Seen from the side: the riding surface as a band between its near and far edges, the near side panel in wood below.
    val reach = Skate.FLAT + Skate.R; val deckW = 2.6f; val floorY = -.3f; val far = .55f
    val n = 56; val near = ArrayList<Offset>(); val back = ArrayList<Offset>()
    for (i in 0..n) { val sv = -Skate.HALF + 2 * Skate.HALF * i / n; val (x, y, _) = Skate.pipe(sv); near += v.at(x, y); back += v.at(x, y + far) }
    val dL = v.at(-(reach + deckW), Skate.LIP_H); val dR = v.at(reach + deckW, Skate.LIP_H)
    // The floor in front and its shadow line.
    drawRect(Brush.verticalGradient(if (night) listOf(Color(0xFF2E2A38), Color(0xFF1A1822)) else listOf(Color(0xFFA09684), Color(0xFF7A7060)), v.at(0f, floorY).y, size.height), Offset(0f, v.at(0f, floorY + .02f).y), Size(size.width, size.height))
    drawRect(Color.Black.copy(alpha = .18f), Offset(dL.x - v.ppm * .2f, v.at(0f, floorY).y), Size(dR.x - dL.x + v.ppm * .4f, v.ppm * .12f))
    // The riding surface: from the far edge to the near edge, lighter where the light catches the curve.
    val surf = Path().apply { moveTo(back[0].x, back[0].y); for (p in back) lineTo(p.x, p.y); for (p in near.asReversed()) lineTo(p.x, p.y); close() }
    drawPath(surf, Brush.verticalGradient(if (night) listOf(Color(0xFF6A7090), Color(0xFF4A5068)) else listOf(Color(0xFFE6EAF0), Color(0xFFB8C0CC)), v.at(0f, Skate.LIP_H).y, v.at(0f, 0f).y))
    for (k in 1..3) { val f = k / 4f; val seam = Path(); for (i in 0..n) { val p = near[i] + (back[i] - near[i]) * f; if (i == 0) seam.moveTo(p.x, p.y) else seam.lineTo(p.x, p.y) }; drawPath(seam, Color.Black.copy(alpha = .06f), style = Stroke(density)) }
    // The decks, as bands too, and the far coping.
    for (sgn in listOf(-1f, 1f)) {
        val a = v.at(sgn * reach, Skate.LIP_H); val b = v.at(sgn * (reach + deckW), Skate.LIP_H); val up = Offset(0f, -far * v.ppm)
        drawPath(Path().apply { moveTo(a.x, a.y); lineTo(b.x, b.y); lineTo(b.x + up.x, b.y + up.y); lineTo(a.x + up.x, a.y + up.y); close() }, if (night) Color(0xFF5A4A40) else Color(0xFFD8B088))
        drawCircle(Color(0xFFB8BEC8), v.ppm * .06f, a + up)
    }
    // The near side panel: deck, down the curve, up to the other deck, then to the floor. Plywood with studs and a stripe.
    val panel = Path().apply { moveTo(dL.x, dL.y); for (p in near) lineTo(p.x, p.y); lineTo(dR.x, dR.y); val fr = v.at(reach + deckW, floorY); val fl = v.at(-(reach + deckW), floorY); lineTo(fr.x, fr.y); lineTo(fl.x, fl.y); close() }
    drawPath(panel, Brush.verticalGradient(if (night) listOf(Color(0xFF4A3A30), Color(0xFF2E241E)) else listOf(Color(0xFFC89464), Color(0xFF9A6E46)), dL.y, v.at(0f, floorY).y))
    clipPath(panel) {
        var x = -(reach + deckW); while (x <= reach + deckW) { drawLine(Color.Black.copy(alpha = .14f), v.at(x, Skate.LIP_H), v.at(x, floorY), density * 1.4f); x += 1.2f }
        drawRect(if (night) Color(0xFF8A2E4A) else Color(0xFFFF4E8A), Offset(dL.x, v.at(0f, .5f).y), Size(dR.x - dL.x, v.ppm * .12f))
        drawRect(if (night) Color(0xFF1E6A7A) else Color(0xFF2EC4E8), Offset(dL.x, v.at(0f, .3f).y), Size(dR.x - dL.x, v.ppm * .08f))
        drawRect(Color.Black.copy(alpha = .22f), Offset(dL.x, v.at(0f, floorY + .12f).y), Size(dR.x - dL.x, v.ppm))
    }
    // The near edge: a bright metal-and-masonite lip line, and the copings.
    val edge = Path().apply { near.forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) } }
    drawPath(edge, if (night) Color(0xFF9AA0B8) else Color(0xFFF4F6FA), style = Stroke(v.ppm * .09f))
    drawPath(edge, Color.Black.copy(alpha = .22f), style = Stroke(v.ppm * .025f))
    for (sgn in listOf(-1f, 1f)) {
        val lip = v.at(sgn * reach, Skate.LIP_H); drawLine(if (night) Color(0xFF6A5040) else Color(0xFFE0B888), lip, v.at(sgn * (reach + deckW), Skate.LIP_H), v.ppm * .1f)
        drawCircle(Color(0xFFD8DCE4), v.ppm * .08f, lip); drawCircle(Color.White.copy(alpha = .7f), v.ppm * .03f, lip - Offset(v.ppm * .02f, v.ppm * .03f))
        // The deck rail.
        val r0 = v.at(sgn * (reach + deckW - .2f), Skate.LIP_H + 1f); val r1 = v.at(sgn * (reach + 1f), Skate.LIP_H + 1f)
        drawLine(Color(0xFF5A6070), v.at(sgn * (reach + deckW - .2f), Skate.LIP_H), r0, v.ppm * .05f); drawLine(Color(0xFF5A6070), v.at(sgn * (reach + 1f), Skate.LIP_H), r1, v.ppm * .05f); drawLine(Color(0xFF7A8090), r0, r1, v.ppm * .06f, StrokeCap.Round)
    }
}

private fun DrawScope.drawSkateStreet(c: SkateScene, v: SkateView, night: Boolean) {
    val r = c.ride; val left = c.camX - size.width / v.ppm; val right = c.camX + size.width / v.ppm
    // The pavement, stepping down at the stairs.
    val ground = Path(); var x = left; var first = true
    while (x <= right) { val p = v.at(x, r.ground(x)); if (first) { ground.moveTo(p.x, p.y); first = false } else ground.lineTo(p.x, p.y); x += .2f }
    ground.lineTo(v.at(right, 0f).x, size.height); ground.lineTo(v.at(left, 0f).x, size.height); ground.close()
    drawPath(ground, Brush.verticalGradient(if (night) listOf(Color(0xFF4A4A56), Color(0xFF24242C)) else listOf(Color(0xFFB8B4AC), Color(0xFF8A867E)), v.at(0f, c.camY).y, size.height))
    var k = (left / 1.5f).toInt() * 1.5f; while (k < right) { val a = v.at(k, r.ground(k)); drawLine(Color.Black.copy(alpha = .15f), a, a + Offset(0f, v.ppm * .4f), density); k += 1.5f }
    // The kerb and the road in front, with a dashed line sliding by: the street feels like a street.
    run { val kerbY = v.at(0f, r.ground(c.camX) - .55f).y; drawRect(if (night) Color(0xFF5A5A66) else Color(0xFFD8D4CC), Offset(0f, kerbY), Size(size.width, v.ppm * .12f))
        drawRect(Brush.verticalGradient(if (night) listOf(Color(0xFF22222A), Color(0xFF15151A)) else listOf(Color(0xFF5A5C64), Color(0xFF44464E)), kerbY + v.ppm * .12f, size.height), Offset(0f, kerbY + v.ppm * .12f), Size(size.width, size.height))
        val dashY = kerbY + v.ppm * .12f + (size.height - kerbY) * .45f; var dx = -((c.camX * v.ppm) % (v.ppm * 3f)); while (dx < size.width) { drawRect(Color(0xFFFFD23F).copy(alpha = if (night) .6f else .9f), Offset(dx, dashY), Size(v.ppm * 1.6f, v.ppm * .1f)); dx += v.ppm * 3f } }
    for (t in r.things) {
        if (t.x > right || t.x + t.len < left) continue
        val g = r.ground(t.x)
        when (t.kind) {
            SkateThingKind.CONE -> { val b = v.at(t.x + t.len / 2, g); val w = t.len * v.ppm; drawPath(Path().apply { moveTo(b.x - w * .7f, b.y); lineTo(b.x + w * .7f, b.y); lineTo(b.x + w * .15f, b.y - t.h * v.ppm); lineTo(b.x - w * .15f, b.y - t.h * v.ppm); close() }, Color(0xFFFF6A1A)); drawLine(Color.White, b - Offset(w * .45f, t.h * v.ppm * .45f), b + Offset(w * .45f, -t.h * v.ppm * .45f), t.h * v.ppm * .14f) }
            SkateThingKind.BOX -> { val tl = v.at(t.x, g + t.h); val br = v.at(t.x + t.len, g); drawRect(if (night) Color(0xFF5A4A6A) else Color(0xFF7A6AB8), tl, Size(br.x - tl.x, br.y - tl.y)); drawLine(Color(0xFFD8DCE4), tl, Offset(br.x, tl.y), v.ppm * .06f); for (i in 0 until 3) drawRect(Color.White.copy(alpha = .15f), Offset(tl.x + (br.x - tl.x) * (.1f + i * .3f), tl.y + (br.y - tl.y) * .3f), Size((br.x - tl.x) * .18f, (br.y - tl.y) * .4f)) }
            SkateThingKind.RAIL -> { val a = v.at(t.x, g + t.h); val b = v.at(t.x + t.len, g + t.h); for (p in listOf(t.x + .2f, t.x + t.len - .2f)) drawLine(Color(0xFF5A6070), v.at(p, g), v.at(p, g + t.h), v.ppm * .05f); drawLine(Color(0xFFE8ECF2), a, b, v.ppm * .07f, StrokeCap.Round); drawLine(Color.White.copy(alpha = .6f), a - Offset(0f, v.ppm * .02f), b - Offset(0f, v.ppm * .02f), v.ppm * .02f) }
            SkateThingKind.KICKER -> { val a = v.at(t.x, g); val b = v.at(t.x + t.len, g); val top = v.at(t.x + t.len, g + t.h); drawPath(Path().apply { moveTo(a.x, a.y); lineTo(top.x, top.y); lineTo(b.x, b.y); close() }, if (night) Color(0xFF6A5040) else Color(0xFFC89A6A)); drawLine(Color(0xFFD8DCE4), a, top, v.ppm * .04f) }
            SkateThingKind.STAIRS -> { val steps = 5; for (i in 0 until steps) { val x0 = t.x + t.len * i / steps; val y0 = g - t.h * i / steps; val p = v.at(x0, y0); drawLine(Color.White.copy(alpha = .25f), p, v.at(x0 + t.len / steps, y0), density * 1.5f); drawLine(Color.Black.copy(alpha = .25f), v.at(x0 + t.len / steps, y0), v.at(x0 + t.len / steps, y0 - t.h / steps), density * 1.5f) }
                drawLine(Color(0xFFD8DCE4), v.at(t.x, g + .9f), v.at(t.x + t.len, g - t.h + .9f), v.ppm * .04f); drawLine(Color(0xFF8A90A0), v.at(t.x, g), v.at(t.x, g + .9f), v.ppm * .03f) }
        }
    }
    // Street lamps passing in front at night.
    if (night) { var lx = (left / 12f).toInt() * 12f; while (lx < right) { val b = v.at(lx, r.ground(lx)); val top = v.at(lx, r.ground(lx) + 4f); drawLine(Color(0xFF2A2A34), b, top, v.ppm * .1f); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0x66FFE6A8), Color.Transparent), top, v.ppm * 3f), v.ppm * 3f, top); drawCircle(Color(0xFFFFF2C8), v.ppm * .15f, top); lx += 12f } }
}

// ==================== HOW TO PLAY AND COVER ====================

private fun DrawScope.skateMoment(t: Float, ink: TextMeasurer, mode: SkateMode, script: (SkateSession, Float) -> Unit) {
    val r = SkateSession(mode, 1, true, 5); val c = SkateScene(r); var k = 0f
    while (k < t) { script(r, k); r.step(Skate.DT); c.shown = c.shown.mix(skatePose(r, c), .2f); c.crouch = max(0f, c.crouch - Skate.DT * 3f); k += Skate.DT
        val viewW = size.width / skatePpm(size, mode == SkateMode.PIPE); val bx = if (mode == SkateMode.PIPE) r.pipePlace().first else r.x
        c.camX = skateCamGoal(r, viewW, bx); if (mode == SkateMode.STREET) c.camY = r.ground(r.x) }
    c.clock = t; drawSkateScene(c, ink, true)
}
/** Pumps at the steepest moment, as a good skater would. */
private fun skatePump(r: SkateSession) { val (_, _, a) = Skate.pipe(r.s); if (!r.air && r.v * kotlin.math.sign(r.s) < 0f && abs(a) > 1.0f) r.tap { _, _ -> } }

internal val SkateParkGuide = listOf(
    GuidePage("Pump for speed", "In the halfpipe tap as you roll down a wall. Each good pump sends you higher.", 3.6f) { t, ink ->
        skateMoment(t + 2f, ink, SkateMode.PIPE) { r, _ -> skatePump(r) }
    },
    GuidePage("Swipe for tricks", "Swipe any of eight ways in the air: upward grabs, sideways flips, downward spins. Finish before you land!", 3.8f) { t, ink ->
        skateMoment(t + 9f, ink, SkateMode.PIPE) { r, k -> skatePump(r); if (r.air && r.trick == null && r.vy > 0f) listOf(-1f to 0f, 1f to -1f, 1f to 1f, -1f to -1f)[(k * 1.3f).toInt() % 4].let { (dx, dy) -> r.swipe(dx, dy) { _, _ -> } } }
        drawFinger(Offset(size.width * (.6f - ((t % 1f) * .2f)), size.height * .6f), size.height * .1f, 1f, true)
    },
    GuidePage("Ollie and grind", "On the street tap to ollie. Come down on top of a rail or ledge to grind it.", 3.6f) { t, ink ->
        skateMoment(t + 1f, ink, SkateMode.STREET) { r, _ -> val next = r.things.firstOrNull { it.x + it.len > r.x }; if (next != null && !r.air && r.grind == null && next.x - r.x in 1.6f..2.0f && next.kind != SkateThingKind.STAIRS && next.kind != SkateThingKind.KICKER) r.tap { _, _ -> } }
    },
    GuidePage("Combos and goals", "Chain tricks before you roll away: the combo multiplies. Each level has a goal and a minute.", 3.0f) { t, ink ->
        skateMoment(t + 12f, ink, SkateMode.PIPE) { r, k -> skatePump(r); if (r.air && r.trick == null && r.vy > 0f) r.swipe(1f, 0f) { _, _ -> } }
    }
)

internal fun DrawScope.drawSkateParkCover() {
    val h = min(size.width, size.height) * .9f; val c = center
    clipPath(Path().apply { addOval(Rect(c, h * .5f)) }) {
        drawRect(Brush.verticalGradient(listOf(Color(0xFF3F9AE8), Color(0xFFFFE6C8)), c.y - h * .5f, c.y + h * .2f), Offset(c.x - h * .5f, c.y - h * .5f), Size(h, h))
        val cols = listOf(Color(0xFFFF4E8A), Color(0xFF2EC4E8), Color(0xFFFFD23F)); for (i in 0 until 3) drawRoundRect(cols[i], Offset(c.x - h * .45f + i * h * .3f, c.y - h * .05f), Size(h * .24f, h * .12f), CornerRadius(h * .04f))
        // A quarter pipe and the skater high above its lip with the board flipping.
        val ramp = Path().apply { moveTo(c.x - h * .5f, c.y + h * .5f); lineTo(c.x - h * .5f, c.y + h * .12f); quadraticTo(c.x - h * .5f, c.y + h * .38f, c.x - h * .05f, c.y + h * .38f); lineTo(c.x + h * .5f, c.y + h * .38f); lineTo(c.x + h * .5f, c.y + h * .5f); close() }
        drawPath(ramp, Brush.verticalGradient(listOf(Color(0xFFC8CCD4), Color(0xFF9EA4B0)), c.y + h * .1f, c.y + h * .5f)); drawCircle(Color(0xFFD8DCE4), h * .02f, Offset(c.x - h * .5f, c.y + h * .12f))
        val cam = SportCamera().apply { zoom = 1.1f; mid = .5f; fit(Size(h, h)); look(V3(0f, 1f, -6f), V3(0f, 1f, 0f)) }
        translate(c.x - h / 2, c.y - h / 2) {
            val foot = cam.at(V3(0f, .1f, 0f))
            rotate(-15f, foot) { drawRoundRect(Color(0xFFE8322E), foot - Offset(h * .09f, h * .035f), Size(h * .18f, h * .05f), CornerRadius(h * .02f)); drawRoundRect(Color(0xFFFFD23F), foot - Offset(h * .04f, h * .015f), Size(h * .08f, h * .02f), CornerRadius(h * .01f)) }
            drawFigure(cam, V3(0f, .1f, 0f), SkatePi, SkatePoses.flip, SkateKit)
        }
        for (i in 0 until 6) drawLine(Color.White.copy(alpha = .6f), Offset(c.x + h * (.1f + i * .04f), c.y + h * (.2f - i * .02f)), Offset(c.x + h * (.2f + i * .04f), c.y + h * (.26f - i * .02f)), 3f)
    }
    drawCircle(Color.White.copy(alpha = .85f), h * .5f, c, style = Stroke(h * .022f))
}
