package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Speed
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
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private const val NITRO_OWN = "highway_nitro__own"
@Serializable private data class NitroOwn(val slow: Boolean = false)
/** The view: [NV_W] metres across, the road part [NV_ROAD] metres tall with the car [NV_CAR] metres from the top, then the pedal strip. */
private const val NV_W = 25.5f; private const val NV_ROAD = 39f; private const val NV_CAR = 30f; private const val NV_STRIP = 5f
private val NitroTints = listOf(Color(0xFF4F8CFF), Color(0xFFFFC23A), Color(0xFF3FC98A), Color(0xFFF2F2F2), Color(0xFFE0533A), Color(0xFF8A5CF0), Color(0xFF2E3550), Color(0xFF7FD3E8))
private val NitroPlayer = Color(0xFFFF3D8A)

private class NitroView {
    var tilt = 0
    val motes = Motes(240); var time = 0f; var shake = 0f; var flash = 0f; var hum = 0f
    var keyL = false; var keyR = false; var keyBrake = false; var keyBoost = false; var padBrake = false; var padBoost = false
    val pops = ArrayList<Triple<Offset, String, Float>>()
    /** Skid marks on the road: x0, y0, x1, y1 and age. */
    val skids = ArrayList<FloatArray>(); var lastX = Float.NaN; var lastY = 0f
    var boomX = 0f; var boomY = 0f; var boomAge = 9f; var smoke = 0f
    fun step(dt: Float) { time += dt; motes.step(dt); shake = max(0f, shake - dt * 2.2f); flash = max(0f, flash - dt * 2f); boomAge += dt; for (i in pops.indices) pops[i] = pops[i].copy(third = pops[i].third + dt); pops.removeAll { it.third > 1.1f }
        for (q in skids) q[4] += dt; skids.removeAll { it[4] > 6f }; while (skids.size > 220) skids.removeAt(0) }
}

@Composable
internal fun HighwayNitroGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { HighwayNitroBoard(game, state, store, endless) }
}

@Composable
private fun HighwayNitroBoard(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val best = remember(session) { store.statsFor(game).bestScore }
    val saved = rememberSavedGame<NitroState>(store, game.id, session) { it.isUsable && it.endless == endless && (endless || it.level == level) }
    var run by remember(session) { mutableStateOf(NitroRun(saved ?: Nitro.new(level, endless, Random.nextInt(1, 1_000_000)))) }
    var own by remember(session) { mutableStateOf(decodeSavedGame(store.loadGameJson(NITRO_OWN), NitroOwn.serializer()) ?: NitroOwn()) }
    val clock = remember(session) { GameClock() }; val view = remember(session) { NitroView() }; val ink = rememberTextMeasurer()
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val dark = Look.dark
    var finished by remember(session) { mutableStateOf(false) }; var score by remember(session) { mutableIntStateOf(run.state.score) }; var metres by remember(session) { mutableIntStateOf(run.state.y.toInt()) }
    var crashes by remember(session) { mutableIntStateOf(run.state.crashes) }; var hearts by remember(session) { mutableIntStateOf(run.state.hearts) }
    var cheer by remember(session) { mutableStateOf<String?>(null) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { score; crashes; hearts; metres / 100; run.toState() }
    fun shout(s: String, ms: Long = 1100) { scope.launch { cheer = s; nitroWait(ms); if (cheer == s) cheer = null } }
    fun keep(o: NitroOwn) { own = o; store.saveGameJson(NITRO_OWN, session, GameSaveJson.encodeToString(NitroOwn.serializer(), o)) }
    fun sparks(x: Float, y: Float, n: Int, colors: List<Color>, power: Float) { val r = view.motes.rng; repeat(n) { val a = r.nextFloat() * 6.283f; val v = power * (.3f + r.nextFloat()); view.motes.add(x, y, cos(a) * v, sin(a) * v, .1f + .12f * r.nextFloat(), .35f + .4f * r.nextFloat(), colors[r.nextInt(colors.size)], 0f) } }
    fun load(s: NitroState) { run = NitroRun(s); score = s.score; metres = s.y.toInt(); crashes = s.crashes; hearts = s.hearts; finished = false; view.motes.clear(); view.pops.clear(); clock.pause() }

    fun react() {
        val s = run.state
        for (e in run.events) when (e.event) {
            NitroEvent.COIN -> { store.playClip("nitro_coin.wav", (e.count % 4) * 2, .3f); sparks(e.x, e.y, 5, listOf(Color(0xFFFFE07A), Color.White), 6f) }
            NitroEvent.CLOSE -> { store.playClip("nitro_whoosh.wav", min(7, e.count - 1), .5f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); view.pops += Triple(Offset(e.x, e.y), if (e.count > 1) "Close ×${e.count}" else "Close!", 0f) }
            NitroEvent.CRASH -> { view.shake = if (state.config.reduceMotion) 0f else 1.3f; view.flash = if (state.config.reduceMotion) 0f else .6f; view.boomX = e.x; view.boomY = e.y; view.boomAge = 0f; store.playClip("nitro_crash.wav", 0, .7f); haptic.performHapticFeedback(HapticFeedbackType.LongPress); sparks(e.x, e.y, 10, listOf(Color(0xFFFFE08A), Color(0xFFFF8A3C), Color.White), 9f)
                val rr = view.motes.rng; val sp = s.speed
                repeat(28) { val a = rr.nextFloat() * 6.283f; val vv = 7f + 12f * rr.nextFloat(); view.motes.add(e.x, e.y, cos(a) * vv, sin(a) * vv + sp * .8f, .1f + .08f * rr.nextFloat(), .25f + .35f * rr.nextFloat(), listOf(Color(0xFFFFF2B0), Color(0xFFFFB347), Color.White)[rr.nextInt(3)], 0f, kind = 1) }
                repeat(12) { view.motes.add(e.x + (rr.nextFloat() - .5f) * 1.5f, e.y + (rr.nextFloat() - .5f) * 1.5f, (rr.nextFloat() - .5f) * 3f, sp * .5f + rr.nextFloat() * 3f, .6f + .5f * rr.nextFloat(), 1.2f + .9f * rr.nextFloat(), listOf(Color(0xFF8A8E9A), Color(0xFF5A5E6A), Color(0xFFB8BCC6))[rr.nextInt(3)], 0f, grow = 1.8f, kind = 2) }
                repeat(10) { val a = rr.nextFloat() * 6.283f; val vv = 4f + 7f * rr.nextFloat(); view.motes.add(e.x, e.y, cos(a) * vv, sin(a) * vv + sp * .6f, .12f + .12f * rr.nextFloat(), .7f + .5f * rr.nextFloat(), listOf(NitroPlayer, Color(0xFF2A2C38), Color(0xFFCFE0F0), Color(0xFFFFC23A))[rr.nextInt(4)], 0f, kind = 3, spin = (rr.nextFloat() - .5f) * 900f) }
                crashes = s.crashes; hearts = s.hearts; if (endless) shout(if (s.hearts <= 0) "Wrecked!" else if (s.hearts == 1) "Last life, careful!" else "Crash! ${s.hearts} lives left", 1300) else shout("Bump! Back up to speed", 1200) }
            NitroEvent.BACK -> {}
            NitroEvent.NITRO_ON -> store.playClip("nitro_boost.wav", 0, .5f)
            NitroEvent.NITRO_OFF -> {}
            NitroEvent.BLINK -> {}
            NitroEvent.KM -> { store.playClip("rock_wave.wav", 2, .3f); if (endless) shout("${e.count} km", 900) }
            NitroEvent.WEATHER -> shout(when (e.count) { 1 -> "Rain ahead"; 2 -> "Fog ahead"; else -> "Clear skies" }, 1200)
            NitroEvent.FINISH -> { finished = true; view.flash = if (state.config.reduceMotion) 0f else .5f; store.playEffect(FoleyEffect.SUGAR_SPECIAL); haptic.performHapticFeedback(HapticFeedbackType.LongPress); shout("Finish!", 1500)
                val st = run.toState(); scope.launch { nitroWait(1600); store.recordVaultWin(game, st.score, "Made it!", Nitro.stars(st.crashes)) } }
            NitroEvent.OVER -> { finished = true; val p = s.score; store.updateVaultBestScore(game, p); scope.launch { nitroWait(900); store.recordVaultLoss(game, if (p > best && best > 0) "A new best!" else "End of the road", "${grouped(p)} points, ${nitroDistance(s.y)}." + if (best > p) " Your best is ${grouped(best)}." else "") } }
        }
        run.events.clear()
        if (s.score != score) score = s.score; if (s.y.toInt() / 10 != metres / 10) metres = s.y.toInt()
    }
    val canTilt = LocalSteeringSensor.current != null
    var tilt by remember(session) { mutableStateOf(false) }
    fun sync() { run.steer = if (!view.keyL && !view.keyR) view.tilt else (if (view.keyL) -1 else 0) + (if (view.keyR) 1 else 0); run.braking = (view.keyBrake || view.padBrake) && !finished; run.boosting = (view.keyBoost || view.padBoost) && !finished }
    clock.pace = if (own.slow) .8f else 1f
    TiltSteering(tilt && !finished && !clock.waiting) { view.tilt = it; sync() }
    RunClock(clock, alive = state.activeOutcome == null, onFrame = { dt -> react(); view.step(dt)
        if (!finished) { view.hum -= dt; if (view.hum <= 0f) { view.hum = .34f; store.playClip("nitro_engine.wav", ((run.state.speed - 20f) / 3f).toInt().coerceIn(-6, 8), .08f) } }
        // Skid marks while braking hard or crashing, and smoke from a crashed car.
        run.state.let { s -> if (!view.lastX.isNaN() && (s.crash > 0f || run.braking && s.speed > 14f) && s.y - view.lastY < 3f) for (sd in listOf(-.62f, .62f)) view.skids += floatArrayOf(view.lastX + sd, view.lastY - 1.5f, s.x + sd, s.y - 1.5f, 0f)
            view.lastX = s.x; view.lastY = s.y
            if (s.crash > 0f || s.safe > 2.2f) { view.smoke -= dt; if (view.smoke <= 0f) { view.smoke = .06f; val rr = view.motes.rng; view.motes.add(s.x + (rr.nextFloat() - .5f) * .8f, s.y + Nitro.CAR_L / 2 - .6f, (rr.nextFloat() - .5f) * 1.5f, s.speed * .55f, .35f, .9f, Color(0xFF6A6E7A), 0f, grow = 2.2f, kind = 2) } } }
        if (run.boostOn) { val s = run.state; val r = view.motes.rng; for (sx in listOf(-.45f, .45f)) view.motes.add(s.x + sx, s.y - Nitro.CAR_L / 2, (r.nextFloat() - .5f) * 2f, -8f + s.speed - r.nextFloat() * 6f, .18f + .12f * r.nextFloat(), .25f, listOf(Color(0xFF7DF9FF), Color(0xFFB08CFF), Color.White)[r.nextInt(3)], 0f, grow = -.4f) } },
        onPause = { view.keyL = false; view.keyR = false; view.keyBrake = false; view.keyBoost = false; view.padBrake = false; view.padBoost = false; sync() }) { sync(); run.step(1f / clock.hz) }
    LaunchedEffect(run, clock.waiting) { if (clock.waiting) clock.still { dt -> view.time += dt; true } }

    GameTable(ratio = { NV_W / (NV_ROAD + NV_STRIP) },
        top = { m, wide -> if (endless) GoalCard(m, if (wide) nitroDistance(metres.toFloat()) else "${nitroDistance(metres.toFloat())}  ·  Best ${grouped(max(best, score))}", grouped(score), if (best > 0) min(1f, score / best.toFloat()) else null, "$hearts", if (hearts == 1) "life" else "lives", low = hearts <= 1)
            else GoalCard(m, if (wide) "Level $level" else "Level $level  ·  Drive ${nitroDistance(run.state.goal)}", nitroDistance(metres.toFloat()), min(1f, metres / run.state.goal), "$crashes", if (crashes == 1) "bump" else "bumps") },
        tools = { m, wide -> ToolGrid(m, wide,
            { ToolTile(it, Icons.Rounded.Replay, "Start again", ready = !finished) { store.playTap(); load(Nitro.new(level, endless, Random.nextInt(1, 1_000_000))) } },
            { ToolTile(it, Icons.Rounded.Speed, "Slower", active = own.slow, ready = !finished) { store.playTap(); keep(own.copy(slow = !own.slow)) } },
            { if (canTilt) ToolTile(it, Icons.Rounded.ScreenRotation, "Tilt", active = tilt, ready = !finished) {
                tilt = !tilt
                store.playTap()
                store.showToast(if (tilt) "Tilt left or right to steer" else "Touch steering")
            } },
            { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !finished) }) }
    ) { _ ->
        val shape = RoundedCornerShape(24.dp)
        Box(Modifier.fillMaxSize().clip(shape).border(3.dp, Look.Cream, shape)
            .arcadeKeys { k, d -> when (k) {
                in LeftKeys -> { if (d) clock.go(); view.keyL = d; sync(); true }
                in RightKeys -> { if (d) clock.go(); view.keyR = d; sync(); true }
                in DownKeys -> { if (d) clock.go(); view.keyBrake = d; sync(); true }
                in UpKeys, Key.Spacebar -> { if (d) clock.go(); view.keyBoost = d; sync(); true }
                else -> false } }
            .semantics { contentDescription = "Your car on a busy highway. Drag to slide across the lanes. Brake bottom left, nitro bottom right. ${nitroDistance(metres.toFloat())} driven" }
            .pointerInput(session) {
                // A steering drag stays on the road. A thumb on the strip can switch pedals.
                val roadTouches = HashMap<PointerId, Float>()
                try {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            val unit = size.width / NV_W
                            var brake = false
                            var boost = false
                            for (c in event.changes) {
                                if (c.changedToDown() && !finished) {
                                    clock.go()
                                    if (c.position.y < NV_ROAD * unit) roadTouches[c.id] = c.position.x
                                }
                                val previous = roadTouches[c.id]
                                when {
                                    !c.pressed -> roadTouches.remove(c.id)
                                    previous != null -> {
                                        if (!finished) run.slide((c.position.x - previous) / unit * 1.25f)
                                        roadTouches[c.id] = c.position.x
                                    }
                                    c.position.x < size.width * .5f -> brake = true
                                    else -> boost = true
                                }
                                c.consume()
                            }
                            view.padBrake = brake
                            view.padBoost = boost
                            sync()
                        }
                    }
                } finally {
                    view.padBrake = false
                    view.padBoost = false
                    sync()
                }
            }
        ) {
            Canvas(Modifier.fillMaxSize()) { clock.frame; val u = size.width / NV_W; drawNitroScene(run, view, clock, u, ink, dark, state.config.reduceMotion) }
            StartCard(clock, if (tilt) "Tap, then tilt" else "Drag to steer", "Pass close for nitro", show = !finished, at = BiasAlignment(0f, -.3f))
        }
        Box(Modifier.align(Alignment.TopCenter).padding(top = 40.dp)) { Cheer(cheer) }
    }
}

private fun nitroDistance(m: Float): String {
    val metres = m.toInt()
    return if (metres < 10_000) "${grouped(metres)} m"
    else "${grouped(metres / 1000)}.${metres / 100 % 10} km"
}

// ==================== DRAWING ====================

/** How dark it is, 0 at noon to 1 at night, and how golden the light, both from the hour along the road. */
private fun nitroDark(hour: Float): Float { val light = .5f + .5f * cos(hour * 2f * PI.toFloat()); return ((.55f - light) / .4f).coerceIn(0f, 1f) }
private fun nitroGold(hour: Float): Float { val light = .5f + .5f * cos(hour * 2f * PI.toFloat()); return (1f - abs(light - .45f) / .25f).coerceIn(0f, 1f) }

/** How strongly the road shrinks into the distance: a slight perspective, as from a camera above and behind the car. */
private const val NV_T = .011f

/** One car seen from above and a little behind, nose up, centred on [c]: wheels, a rear face with its lights, glass, mirrors and shine. */
private fun DrawScope.drawNitroCar(c: Offset, w: Float, l: Float, kind: Int, body: Color, u: Float, night: Float, braking: Boolean = false, blink: Int = 0, t: Float = 0f, player: Boolean = false) {
    val tl = c - Offset(w / 2 * u, l / 2 * u); val sz = Size(w * u, l * u); val rear = u * (if (kind >= 3) .6f else .45f); val box = if (kind == 3) Color(0xFFF1EEE6) else body
    // A soft shadow under the car.
    drawRoundRect(Color.Black, tl + Offset(-u * .05f, u * .25f), Size(w * u + u * .4f, l * u + rear + u * .25f), CornerRadius(u * .8f), alpha = .12f)
    drawRoundRect(Color.Black, tl + Offset(u * .15f, u * .4f), Size(w * u, l * u + rear), CornerRadius(u * .5f), alpha = .18f)
    // Wheels peeking out at the sides.
    val wheels = when (kind) { 3 -> listOf(.9f, l - 2.6f, l - 1.3f); 4 -> listOf(1.6f, l - 2.2f); else -> listOf(l * .2f, l * .7f) }
    for (wy in wheels) for (sd in listOf(-1f, 1f)) drawRoundRect(Color(0xFF15161C), Offset(c.x + sd * w / 2 * u - (if (sd < 0) u * .12f else u * .22f), tl.y + (wy - .4f) * u), Size(u * .34f, u * .8f), CornerRadius(u * .14f))
    // The rear face, seen from behind: a darker band below the body with the bumper, the plate and the tail lights.
    val rt = tl.y + l * u - u * .4f; val face = lerp(if (kind >= 3) box else body, Color.Black, .42f)
    drawRoundRect(face, Offset(tl.x + u * .04f, rt), Size(w * u - u * .08f, rear + u * .4f), CornerRadius(u * .3f))
    drawRoundRect(Color(0xFF22232C), Offset(tl.x + u * .1f, rt + rear + u * .18f), Size(w * u - u * .2f, u * .18f), CornerRadius(u * .08f))
    drawRect(Color(0xFFF4F0DC), Offset(c.x - u * .3f, rt + u * .4f + rear * .3f), Size(u * .6f, rear * .4f))
    val tail = if (braking) 1f else .6f + .4f * night
    for (sd in listOf(-1f, 1f)) { val hx = c.x + sd * (w / 2 - .36f) * u
        drawRoundRect(Color(0xFFFF2E3A), Offset(hx - u * .26f, rt + u * .4f + rear * .2f), Size(u * .52f, rear * .5f), CornerRadius(u * .1f), alpha = tail)
        if (braking || night > .2f) { val g = Offset(hx, rt + u * .4f + rear * .45f); val gr = u * (if (braking) 1.3f else .8f); drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFFF2E3A).copy(alpha = if (braking) .55f else .3f * night), Color.Transparent), g, gr), gr, g) } }
    if (kind >= 3) {
        // A lorry or a bus: a long box with a ribbed roof, and a cab in front for the lorry.
        val cab = if (kind == 3) 2.4f else 0f
        drawRoundRect(Brush.horizontalGradient(listOf(lerp(box, Color.Black, .12f), box, lerp(box, Color.White, .2f), box, lerp(box, Color.Black, .12f)), tl.x, tl.x + w * u), tl + Offset(0f, cab * u), Size(w * u, (l - cab) * u), CornerRadius(u * .25f))
        drawRoundRect(Color.Black, tl + Offset(0f, cab * u), Size(w * u, (l - cab) * u), CornerRadius(u * .25f), alpha = .12f, style = Stroke(u * .08f))
        if (kind == 3) { var y = cab + .6f; while (y < l - .4f) { drawLine(Color.Black, Offset(tl.x + u * .2f, tl.y + y * u), Offset(tl.x + (w - .2f) * u, tl.y + y * u), u * .05f, alpha = .08f); y += .7f }
            drawRect(body, tl + Offset(u * .1f, (cab + 1f) * u), Size(w * u - u * .2f, u * .5f), alpha = .85f)
            drawRoundRect(Brush.horizontalGradient(listOf(lerp(body, Color.Black, .25f), body, lerp(body, Color.White, .25f), body, lerp(body, Color.Black, .25f)), tl.x, tl.x + w * u), tl, Size(w * u, (cab - .15f) * u), CornerRadius(u * .45f))
            drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF3A5070), Color(0xFF141C2C)), tl.y + u * .3f, tl.y + u * .9f), tl + Offset(u * .2f, u * .3f), Size((w - .4f) * u, .6f * u), CornerRadius(u * .2f))
            for (sd in listOf(-1f, 1f)) drawRoundRect(Color(0xFF2A2C36), Offset(c.x + sd * (w / 2 + .12f) * u - u * .12f, tl.y + u * .7f), Size(u * .24f, u * .45f), CornerRadius(u * .08f)) }
        else { for (sd in listOf(0f, w - .45f)) for (i in 0 until 6) drawRoundRect(Color(0xFF1E2840), tl + Offset(u * (.15f + sd), (1f + i * 1.6f) * u), Size(u * .3f, u * 1.1f), CornerRadius(u * .1f), alpha = .85f)
            drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF3A5070), Color(0xFF141C2C)), tl.y + u * .2f, tl.y + u * .7f), tl + Offset(u * .25f, u * .2f), Size((w - .5f) * u, .5f * u), CornerRadius(u * .2f))
            for (i in 0..1) drawRoundRect(Color(0xFFD8DCE4), Offset(c.x - u * .5f, tl.y + (3f + i * 4f) * u), Size(u, u * 1.4f), CornerRadius(u * .15f))
            for (sd in listOf(-1f, 1f)) drawRoundRect(Color(0xFF2A2C36), Offset(c.x + sd * (w / 2 + .12f) * u - u * .12f, tl.y + u * .3f), Size(u * .24f, u * .45f), CornerRadius(u * .08f)) }
    } else {
        // Mirrors, then the body with a metallic sheen.
        for (sd in listOf(-1f, 1f)) drawOval(lerp(body, Color.Black, .2f), Offset(c.x + sd * (w / 2 + .1f) * u - u * .18f, tl.y + l * .24f * u), Size(u * .36f, u * .26f))
        drawRoundRect(Brush.horizontalGradient(listOf(lerp(body, Color.Black, .3f), body, lerp(body, Color.White, .28f), body, lerp(body, Color.Black, .3f)), tl.x, tl.x + w * u), tl, sz, CornerRadius(u * (if (kind == 2) .35f else .6f)))
        drawRoundRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = .28f), Color.Transparent), tl.y, tl.y + l * .25f * u), tl + Offset(u * .12f, u * .05f), Size((w - .24f) * u, l * .2f * u), CornerRadius(u * .5f))
        val wf = if (kind == 2) .9f else 1.2f; val wy = tl.y + l * .2f * u
        for (sd in listOf(-1f, 1f)) drawLine(Color.Black, Offset(c.x + sd * w * .2f * u, tl.y + u * .3f), Offset(c.x + sd * w * .17f * u, wy - u * .05f), u * .05f, StrokeCap.Round, alpha = .14f)
        // Windscreen with a streak of sky in it, the roof, and the back window.
        drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF4A6488), Color(0xFF151C2E)), wy, wy + wf * u * .75f), Offset(tl.x + u * .2f, wy), Size((w - .4f) * u, wf * u * .75f), CornerRadius(u * .25f))
        val st = Path(); st.moveTo(tl.x + u * .45f, wy + wf * u * .7f); st.lineTo(tl.x + u * .8f, wy + u * .05f); st.lineTo(tl.x + u * 1.05f, wy + u * .05f); st.lineTo(tl.x + u * .7f, wy + wf * u * .7f); st.close(); drawPath(st, Color.White, alpha = .22f)
        val roofTop = wy + (wf * .75f + .05f) * u; val roofH = l * (if (kind == 2) .55f else .32f) * u
        drawRoundRect(Brush.linearGradient(listOf(lerp(body, Color.White, .3f), lerp(body, Color.White, .08f)), Offset(tl.x, roofTop), Offset(tl.x + w * u, roofTop + roofH)), Offset(tl.x + u * .25f, roofTop), Size((w - .5f) * u, roofH), CornerRadius(u * .2f))
        if (kind == 2) for (i in 0..2) drawLine(Color.Black, Offset(tl.x + u * .4f, roofTop + roofH * (.25f + i * .25f)), Offset(tl.x + (w - .4f) * u, roofTop + roofH * (.25f + i * .25f)), u * .06f, alpha = .12f)
        if (kind != 2) drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF151C2E), Color(0xFF3A5070)), tl.y + l * .72f * u, tl.y + (l * .72f + .5f) * u), Offset(tl.x + u * .28f, tl.y + l * .72f * u), Size((w - .56f) * u, .5f * u), CornerRadius(u * .2f))
        if (player) { for (sx in listOf(-.22f, .22f)) drawLine(Color.White, Offset(c.x + sx * u, tl.y + u * .15f), Offset(c.x + sx * u, wy), u * .16f, alpha = .9f)
            for (sx in listOf(-.22f, .22f)) drawLine(Color.White, Offset(c.x + sx * u, roofTop + roofH), Offset(c.x + sx * u, tl.y + (l - .45f) * u), u * .16f, alpha = .9f)
            drawRoundRect(lerp(body, Color.Black, .45f), tl + Offset(-u * .12f, (l - .38f) * u), Size((w + .24f) * u, .32f * u), CornerRadius(u * .1f)) }
    }
    // Headlights in front, indicators when signalling.
    for (sd in listOf(-1f, 1f)) { val hx = c.x + sd * (w / 2 - .32f) * u
        drawRoundRect(Color(0xFF2A2C36), Offset(hx - u * .24f, tl.y + u * .06f), Size(u * .48f, u * .26f), CornerRadius(u * .1f), alpha = .7f)
        drawRoundRect(Color(0xFFFFF6D0), Offset(hx - u * .19f, tl.y + u * .09f), Size(u * .38f, u * .18f), CornerRadius(u * .08f), alpha = .7f + .3f * night)
        if (blink.toFloat() == sd && sin(t * 14f) > 0f) { for (yy in listOf(tl.y + u * .3f, rt + u * .55f)) { val o = Offset(c.x + sd * w / 2 * u, yy); drawCircle(Color(0xFFFFB020), u * .2f, o); drawCircle(Color(0xFFFFB020), u * .55f, o, alpha = .3f) } } }
}

private fun DrawScope.drawNitroScene(r: NitroRun, v: NitroView, clock: GameClock, u: Float, ink: TextMeasurer, dark: Boolean, reduced: Boolean) {
    val s = r.state; val b = r.before; val k = if (clock.waiting) 1f else clock.blend; val t = v.time
    val py = b.y + (s.y - b.y) * k; val px = b.x + (s.x - b.x) * k
    val roadW = Nitro.width(s.lanes); val road = NV_ROAD * u; val mid = size.width / 2
    // Slight perspective: further up the road things are smaller and closer together.
    fun sc(y: Float) = 1f / max(.3f, 1f + (y - py) * NV_T)
    fun sy(y: Float) = (NV_CAR - ln(max(.3f, 1f + (y - py) * NV_T)) / NV_T) * u
    fun sx(x: Float, y: Float) = mid + (x - roadW / 2) * u * sc(y)
    fun at(x: Float, y: Float) = Offset(sx(x, y), sy(y))
    val far = py + 40f; val near = py - 11f
    /** The ground between [x0] and [x1] from [y0] to [y1], following the perspective. */
    fun strip(x0: Float, x1: Float, y0: Float = near, y1: Float = far, n: Int = 10): Path { val p = Path()
        for (i in 0..n) { val q = at(x0, y0 + (y1 - y0) * i / n); if (i == 0) p.moveTo(q.x, q.y) else p.lineTo(q.x, q.y) }
        for (i in n downTo 0) { val q = at(x1, y0 + (y1 - y0) * i / n); p.lineTo(q.x, q.y) }; p.close(); return p }
    val hour = Nitro.hour(s.level, s.endless, py); val night = max(nitroDark(hour), if (dark) .15f else 0f); val gold = nitroGold(hour); val weather = Nitro.weather(s.level, s.endless, s.seed, py)
    val biome = ((py / 1500f).toInt() + (s.seed % 3)) % 3
    val shake = if (v.shake > 0f) Offset(sin(t * 71f), cos(t * 57f)) * (v.shake * v.shake * u * .55f) else Offset.Zero
    val lights = ArrayList<FloatArray>()
    clipRect(0f, 0f, size.width, road) { translate(shake.x, shake.y) { rotate(if (v.shake > 0f) sin(t * 43f) * v.shake * 1.4f else 0f, Offset(mid, road * .7f)) {
        // Verges: meadow, seaside or town.
        val grass = when (biome) { 0 -> Color(0xFF6CC35A); 1 -> Color(0xFFF1D9A0); else -> Color(0xFFB8BCC8) }
        drawRect(grass, Offset(-2 * u, -2 * u), Size(size.width + 4 * u, road + 4 * u))
        run { val band = 8f; var q = floor((py - 12f) / band) * band
            while (q < py + 42f) { val i = (q / band).toInt()
                when (biome) {
                    0 -> { if (i % 2 == 0) drawRect(Color.Black, Offset(-2 * u, sy(q + band)), Size(size.width + 4 * u, sy(q) - sy(q + band)), alpha = .05f)
                        for (j in 0 until 6) { val fx = scatter(i * 6 + j, 91); val fyy = q + band * scatter(i * 6 + j, 92); val side = if (j % 2 == 0) -1f - fx * 8f else roadW + 1f + fx * 8f
                            if (j < 4) drawCircle(listOf(Color(0xFFFFF3A0), Color.White, Color(0xFFFFB0D0))[j % 3], u * .17f * sc(fyy), at(side, fyy), alpha = .9f)
                            else { val o = at(side, fyy); for (g in -1..1) drawLine(Color(0xFF3E9A40), o, o + Offset(g * u * .18f, -u * .45f) * sc(fyy), u * .08f * sc(fyy), StrokeCap.Round) } } }
                    1 -> for (j in 0 until 3) { val yy = q + band * (j + .5f) / 3f; drawLine(Color(0xFFD8B878), at(-9f, yy), at(-1.2f, yy + .3f), u * .08f * sc(yy), StrokeCap.Round, alpha = .45f) }
                    else -> {}
                }
                q += band } }
        if (biome == 1) { drawPath(strip(roadW + 2.4f, roadW + 60f), Brush.horizontalGradient(listOf(Color(0xFF7FD8F0), Color(0xFF3FB8E0), Color(0xFF2A9AD0)), sx(roadW + 2.4f, py), size.width))
            drawPath(strip(roadW + 2.2f, roadW + 2.7f), Color.White, alpha = .55f)
            for (i in 0 until 12) { val y = floor(py / 9f) * 9f + i * 9f - 18f + (t * 2f) % 9f; drawLine(Color.White, at(roadW + 3.2f, y), at(roadW + 40f, y + 1f), u * .12f * sc(y), StrokeCap.Round, alpha = .4f) } }
        // In town a pale pavement with a kerb runs along both sides of the road.
        if (biome == 2) for (e in listOf(-2.2f, roadW + .6f)) { drawPath(strip(e, e + 1.6f), Color(0xFFD8DAE2)); drawPath(strip(if (e < 0) e + 1.45f else e, if (e < 0) e + 1.6f else e + .15f), Color(0xFF9A9CA8))
            var q = floor((py - 12f) / 2f) * 2f; while (q < py + 42f) { drawLine(Color(0xFFB8BAC4), at(e, q), at(e + 1.6f, q), u * .06f * sc(q)); q += 2f } }
        // Scenery, far rows first so nearer ones overlap them.
        val slot = 7f; val first = floor((py - 14f) / slot).toInt(); val lastSlot = floor((py + 40f) / slot).toInt()
        for (n in lastSlot downTo first) for (side in 0..1) {
            val h = scatter(n * 2 + side, 41); val wy = n * slot + scatter(n, 42) * 3f; val out = if (biome == 2) 3.8f else 1.4f
            val wx = if (side == 0) -out - 3f * scatter(n * 2 + side, 43) else roadW + out + 3f * scatter(n * 2 + side, 43)
            val o = at(wx, wy); val uu = u * sc(wy); val x = o.x; val y = o.y
            if (y < -4 * uu || y > road + 4 * uu) continue
            if (biome == 1 && side == 1) { if (h < .3f) { drawOval(Color.Black, Offset(x - uu * .6f, y - uu * .1f), Size(uu * 2f, uu * .6f), alpha = .18f)
                drawLine(Color(0xFF8A6A40), Offset(x, y), Offset(x + uu * .5f, y - uu * 2.2f), uu * .28f, StrokeCap.Round)
                for (a in 0 until 6) { val an = a * 1.05f; drawLine(if (a % 2 == 0) Color(0xFF3FA050) else Color(0xFF2E8A40), Offset(x + uu * .5f, y - uu * 2.2f), Offset(x + uu * .5f + cos(an) * uu * 1.4f, y - uu * 2.2f + sin(an) * uu * 1.0f), uu * .35f, StrokeCap.Round) } }; continue }
            when {
                h < .5f && (biome != 2 || h < .22f) -> { val tr = uu * (.9f + .6f * scatter(n, 44)); val leaf = when (biome) { 0 -> Color(0xFF2E8A3E); 1 -> Color(0xFF6A9A3A); else -> Color(0xFF4FA060) }
                    drawOval(Color.Black, Offset(x - tr * .9f, y - tr * .15f), Size(tr * 2.2f, tr * .7f), alpha = .2f)
                    drawLine(Color(0xFF6A4A30), Offset(x, y), Offset(x, y - tr * .9f), uu * .3f, StrokeCap.Round)
                    val cc = Offset(x, y - tr * 1.3f); drawCircle(lerp(leaf, Color.Black, .15f), tr, cc); drawCircle(leaf, tr * .78f, cc - Offset(tr * .12f, tr * .15f)); drawCircle(lerp(leaf, Color.White, .22f), tr * .42f, cc - Offset(tr * .32f, tr * .35f)) }
                h < .75f || biome == 2 -> { val bw = uu * (2.4f + scatter(n, 45)); val bh = uu * (2.2f + 1.4f * scatter(n, 46)); val wall = uu * (1.1f + .5f * scatter(n, 48))
                    val roof = listOf(Color(0xFFE0604A), Color(0xFF4A7ACF), Color(0xFFF0B040), Color(0xFF7A5AC8))[(h * 37).toInt() % 4]; val paint = listOf(Color(0xFFF6EEDC), Color(0xFFE8F0F6), Color(0xFFF8E2D2))[(h * 53).toInt() % 3]
                    val top = y - bh / 2 - wall
                    drawRect(Color.Black, Offset(x - bw / 2 + uu * .3f, top + uu * .5f), Size(bw, bh + wall), alpha = .18f)
                    // The front wall, facing us: windows that glow at night and a door.
                    drawRect(paint, Offset(x - bw / 2, top + bh), Size(bw, wall)); drawRect(Color.Black, Offset(x - bw / 2, top + bh), Size(bw, wall * .12f), alpha = .15f)
                    for (wi in 0..1) drawRect(if (night > .3f) Color(0xFFFFD27A) else Color(0xFF5A7898), Offset(x - bw * (.36f - wi * .5f), top + bh + wall * .3f), Size(bw * .2f, wall * .38f))
                    drawRect(lerp(roof, Color.Black, .35f), Offset(x - bw * .06f, top + bh + wall * .35f), Size(bw * .14f, wall * .65f))
                    // A pitched roof: a sunlit slope, a shaded slope, the ridge and a chimney.
                    drawRect(lerp(roof, Color.White, .14f), Offset(x - bw / 2, top), Size(bw, bh / 2)); drawRect(lerp(roof, Color.Black, .12f), Offset(x - bw / 2, top + bh / 2), Size(bw, bh / 2))
                    drawLine(lerp(roof, Color.Black, .3f), Offset(x - bw / 2 + uu * .2f, top + bh / 2), Offset(x + bw / 2 - uu * .2f, top + bh / 2), uu * .14f, StrokeCap.Round)
                    val cx = x + bw * (scatter(n, 47) - .5f) * .6f; drawRect(Color(0xFF6A5A58), Offset(cx - uu * .22f, top + bh * .18f - uu * .3f), Size(uu * .44f, uu * .7f)); drawRect(Color(0xFF3A3030), Offset(cx - uu * .12f, top + bh * .18f - uu * .25f), Size(uu * .24f, uu * .2f))
                    if (night > .3f) drawCircle(Color(0xFFFFD27A), uu * 1.2f, Offset(x, top + bh + wall * .5f), alpha = .22f * night) }
                else -> {}
            }
        }
        // The road: shoulders, asphalt with worn wheel tracks and tar seams, edge lines and dashed lanes.
        drawPath(strip(-.6f, roadW + .6f), Color(0xFF4A4E5A))
        drawPath(strip(0f, roadW), Brush.verticalGradient(listOf(Color(0xFF4A4D5C), Color(0xFF3A3D48), Color(0xFF34374A)), 0f, road))
        for (i in 0 until s.lanes) for (o in listOf(-.62f, .62f)) { val cx = Nitro.laneX(i) + o; drawPath(strip(cx - .3f, cx + .3f), Color.Black, alpha = .09f) }
        run { var q = floor((py - 12f) / 23f) * 23f; while (q < py + 42f) { val j = (q / 23f).toInt(); val a = scatter(j, 71) * roadW; drawLine(Color(0xFF26282F), at(a, q), at(min(roadW, a + 2.5f + 3f * scatter(j, 72)), q + 4f * scatter(j, 73)), u * .07f * sc(q), StrokeCap.Round, alpha = .6f); q += 23f } }
        if (weather == 1) drawPath(strip(0f, roadW), Brush.horizontalGradient(listOf(Color.White.copy(alpha = 0f), Color.White.copy(alpha = .1f), Color.White.copy(alpha = 0f)), sx(0f, py), sx(roadW, py)))
        for (e in listOf(.15f, roadW - .15f)) { var q = near; while (q < far) { drawLine(Color.White, at(e, q), at(e, q + 4f), u * .16f * sc(q), alpha = .9f); q += 4f } }
        val dash = 6f; val d0 = floor((py - 12f) / dash) * dash
        for (i in 1 until s.lanes) { val x = i * Nitro.LANE; var y = d0; while (y < py + 42f) { drawLine(Color.White, at(x, y), at(x, y + 3f), u * .14f * sc(y), alpha = .85f); y += dash } }
        // Skid marks laid down while braking hard or crashing.
        for (sk in v.skids) drawLine(Color(0xFF14151C), at(sk[0], sk[1]), at(sk[2], sk[3]), u * .32f * sc(sk[1]), StrokeCap.Round, alpha = .55f * (1f - sk[4] / 6f))
        // Street lamps cast pools of light on the road at night.
        val lampGap = 28f; val l0 = floor((py - 12f) / lampGap) * lampGap
        if (night > .2f) { var ly = l0; while (ly < py + 42f) { for (side in listOf(.8f, roadW - .8f)) { val lc = at(side, ly); val rr = u * 4.5f * sc(ly); drawOval(SafeBrush.radialGradient(listOf(Color(0xFFFFE6A0).copy(alpha = .4f * night), Color.Transparent), lc, rr), lc - Offset(rr, rr * .7f), Size(rr * 2, rr * 1.4f)) }; ly += lampGap } }
        // Coins.
        for (c in s.coins) { val o = at(c.x, c.y); if (o.y < -u || o.y > road + u) continue; val uu = u * sc(c.y); val sq = abs(cos(t * 4f + c.y))
            drawOval(Color.Black, o + Offset(-uu * .45f * sq, uu * .3f), Size(uu * .9f * sq, uu * .3f), alpha = .2f); drawOval(Color(0xFFE0A020), o - Offset(uu * .5f * sq, uu * .5f), Size(uu * sq, uu))
            drawOval(Color(0xFFFFC23A), o - Offset(uu * .44f * sq, uu * .5f), Size(uu * .88f * sq, uu * .92f)); drawOval(Color(0xFFFFE89A), o - Offset(uu * .3f * sq, uu * .34f), Size(uu * .6f * sq, uu * .6f)) }
        // Traffic, far cars first; the player's car goes in among them by distance.
        val old = HashMap<Int, NitroCar>(b.cars.size * 2); for (c in b.cars) old[c.id] = c
        val crashSpin = if (!reduced && s.crash > 0f) sin(s.crash * 9f) * 22f else 0f
        val pc = at(px, py); val ghost = if (s.safe > 0f && s.crash <= 0f) (if (reduced) .78f else .78f + .19f * sin(t * 8f)) else 1f
        fun drawPlayer() {
            if (r.boostOn) { for (sxo in listOf(-.45f, .45f)) { val f = Offset(pc.x + sxo * u, pc.y + Nitro.CAR_L / 2 * u + u * .45f); val fl = u * (1.6f + .5f * sin(t * 47f + sxo * 9f))
                    drawCircle(SafeBrush.radialGradient(listOf(Color(0xFF7DF9FF).copy(alpha = .6f), Color.Transparent), f + Offset(0f, fl * .4f), u * 1.3f), u * 1.3f, f + Offset(0f, fl * .4f))
                    for ((wd, len, col) in listOf(Triple(.32f, 1f, Color(0xFFB08CFF)), Triple(.22f, .75f, Color(0xFF7DF9FF)), Triple(.1f, .45f, Color.White))) { val p = Path(); p.moveTo(f.x - u * wd, f.y); p.quadraticTo(f.x - u * wd * .7f, f.y + fl * len * .6f, f.x, f.y + fl * len); p.quadraticTo(f.x + u * wd * .7f, f.y + fl * len * .6f, f.x + u * wd, f.y); p.close(); drawPath(p, col) } } }
            rotate(crashSpin + (s.aim - s.x).coerceIn(-1f, 1f) * 6f, pc) {
                if (ghost < 1f) drawContext.canvas.saveLayer(androidx.compose.ui.geometry.Rect(0f, 0f, size.width, size.height), Paint().apply { alpha = ghost })
                drawNitroCar(pc, Nitro.CAR_W, Nitro.CAR_L, 1, NitroPlayer, u, night, braking = r.braking, player = true)
                // Rear diffuser, carbon wing, running lights and the centre brake strip.
                val spoiler = pc + Offset(0f, u * 1.87f)
                drawRoundRect(Color(0xFF141A2B), spoiler - Offset(u, u * .16f), Size(2f * u, u * .32f), CornerRadius(u * .07f))
                drawLine(if (r.braking) Color(0xFFFFF4DC) else Color(0xFFFF324C),
                    spoiler - Offset(.73f * u, 0f), spoiler + Offset(.73f * u, 0f), u * .095f, StrokeCap.Round)
                for (side in listOf(-1f, 1f)) {
                    val lamp = pc + Offset(side * .53f, -1.86f) * u
                    drawLine(Color(0xFFCAFFFF), lamp, lamp + Offset(side * .21f, .19f) * u, u * .12f, StrokeCap.Round)
                    if (r.braking) {
                        val tail = spoiler + Offset(side * .64f, .13f) * u
                        drawCircle(SafeBrush.radialGradient(listOf(Color(0xE9FF353A), Color.Transparent), tail, .79f * u), .79f * u, tail)
                    }
                }
                if (ghost < 1f) drawContext.canvas.restore() }
            if (night > .2f) drawNitroBeams(pc, Nitro.CAR_L, u, night) }
        var playerDrawn = false
        for (c in s.cars.sortedByDescending { it.y }) { val p = old[c.id]; val x = if (p != null) p.x + (c.x - p.x) * k else c.x; val y = if (p != null) p.y + (c.y - p.y) * k else c.y; val (w, l) = Nitro.SIZE[c.kind]
            if (!playerDrawn && y < py) { drawPlayer(); playerDrawn = true }
            val o = at(x, y); val uu = u * sc(y); if (o.y < -l * uu || o.y > road + l * uu) continue; if (abs(c.spin) < .01f) lights += floatArrayOf(o.x, o.y, uu, w, l)
            val blink = if (c.blink > 0f || abs(c.toX - c.x) > .05f) (if (c.toX > c.x) 1 else -1) else 0
            rotate(if (reduced) 0f else c.spin * (if (c.kind >= 3) 7f else 14f), o) { drawNitroCar(o, w, l, c.kind, NitroTints[c.tint], uu, night, braking = c.speed < 10f, blink = blink, t = t) }
            if (night > .2f) drawNitroBeams(o, l, uu, night) }
        if (!playerDrawn) drawPlayer()
        // Lamp posts stand over the road.
        run { var ly = l0; while (ly < py + 42f) { for (side in listOf(-1.1f, roadW + 1.1f)) { val base = at(side, ly); val uu = u * sc(ly); val arm = at(if (side < 0) .8f else roadW - .8f, ly); val hgt = Offset(0f, -uu * 3.2f)
                drawOval(Color.Black, Offset(base.x - uu * .5f, base.y - uu * .15f), Size(uu, uu * .3f), alpha = .2f)
                drawLine(Color(0xFF5A5E6A), base, base + hgt, uu * .22f, StrokeCap.Round); drawLine(Color(0xFF5A5E6A), base + hgt, arm + hgt, uu * .16f, StrokeCap.Round)
                drawRoundRect(Color(0xFF3A3D48), arm + hgt - Offset(uu * .45f, uu * .12f), Size(uu * .9f, uu * .3f), CornerRadius(uu * .12f))
                drawRoundRect(if (night > .2f) Color(0xFFFFF0C0) else Color(0xFFCFD6E0), arm + hgt - Offset(uu * .35f, -uu * .1f), Size(uu * .7f, uu * .12f), CornerRadius(uu * .06f)) }; ly += lampGap } }
        // Bits in the air: sparks and coin glints, streaks, smoke and flying debris.
        v.motes.each { m -> val o = at(m.x, m.y); val uu = u * sc(m.y)
            when (m.kind) {
                1 -> drawLine(m.color, o, at(m.x - m.vx * .035f, m.y - (m.vy - s.speed) * .035f), uu * m.r, StrokeCap.Round, alpha = 1f - m.k)
                2 -> { val rr = m.r * uu * (1f + m.grow * m.k); drawCircle(SafeBrush.radialGradient(listOf(m.color.copy(alpha = .45f * (1f - m.k)), m.color.copy(alpha = .2f * (1f - m.k)), Color.Transparent), o, rr), rr, o) }
                3 -> rotate(m.turn, o) { drawRect(m.color, o - Offset(m.r * uu, m.r * uu * .6f), Size(m.r * uu * 2f, m.r * uu * 1.2f), alpha = 1f - m.k * m.k) }
                else -> drawCircle(m.color, m.r * uu * (1f + m.grow * m.k), o, alpha = 1f - m.k) } }
        // The crash itself: a white flash, a burst of rays and a ring.
        if (!reduced && v.boomAge < .5f) { val q = v.boomAge / .5f; val o = at(v.boomX, v.boomY); val rr = u * (1.5f + 4f * q)
            drawCircle(SafeBrush.radialGradient(listOf(Color.White.copy(alpha = 1f - q), Color(0xFFFFD27A).copy(alpha = .7f * (1f - q)), Color.Transparent), o, rr), rr, o)
            for (i in 0 until 10) { val a = i * .628f + .3f; val d = Offset(cos(a), sin(a)); drawLine(Color(0xFFFFF2C0), o + d * (u * (.6f + 2f * q)), o + d * (u * (1.4f + 4.5f * q)), u * .14f * (1f - q), StrokeCap.Round, alpha = 1f - q) }
            drawCircle(Color.White, u * (1f + 6f * q), o, alpha = .7f * (1f - q), style = Stroke(u * .2f * (1f - q))) }
        for ((p, w, age) in v.pops) { val grow = if (age < .15f) .5f + age / .15f * .65f else 1.15f - kotlin.math.min(.15f, age - .15f); val rise = 1f - (1f - kotlin.math.min(1f, age / 1.1f)).let { it * it }
            boardWords(ink, w, at(p.x, p.y) - Offset(0f, u * (1f + rise * 3f)), 15f * grow, Color.White, shadow = true, outline = Color(0xD0160C26), alpha = ((1f - age / 1.1f) * 1.6f).coerceIn(0f, 1f)) }
        // Finish line ahead in a level.
        if (!s.endless && sy(s.goal) > -u && sy(s.goal) < road + u) { val n = (roadW / .8f).toInt(); for (i in 0 until n) for (j in 0..1) drawPath(strip(i * roadW / n, (i + 1) * roadW / n, s.goal + j * .8f, s.goal + (j + 1) * .8f, 1), if ((i + j) % 2 == 0) Color.White else Color(0xFF1E2030)) }
        // Haze in the distance.
        val haze = lerp(when (biome) { 1 -> Color(0xFFE2F2FA); 2 -> Color(0xFFE4E6EE); else -> Color(0xFFE6F2E0) }, Color(0xFF141A3A), night)
        drawRect(Brush.verticalGradient(listOf(haze, haze.copy(alpha = .6f), haze.copy(alpha = 0f)), -2 * u, road * .2f), Offset(-2 * u, -2 * u), Size(size.width + 4 * u, road * .2f + 2 * u))
    } } }
    // Light: golden hour, night, rain and fog over the whole road.
    if (gold > 0f) drawRect(Color(0xFFFF9A4A), size = Size(size.width, road), alpha = .14f * gold, blendMode = BlendMode.Multiply)
    if (night > 0f) drawRect(Color(0xFF0A1040), size = Size(size.width, road), alpha = .55f * night)
    if (night > .2f) translate(shake.x, shake.y) { for (lt in lights) { val o = Offset(lt[0], lt[1]); val uu = lt[2]; val w = lt[3]; val l = lt[4]; for (sxo in listOf(-1f, 1f)) { val hx = o.x + sxo * (w / 2 - .32f) * uu
            drawCircle(Color(0xFFFFF6D0), uu * .2f, Offset(hx, o.y - l / 2 * uu + uu * .18f), alpha = night); drawCircle(Color(0xFFFF3A3A), uu * .2f, Offset(hx, o.y + l / 2 * uu + uu * .2f), alpha = night) } }
        if (s.crash <= 0f) for (sxo in listOf(-.58f, .58f)) drawCircle(Color(0xFFFFF6D0), u * .22f, Offset(sx(px, py) + sxo * u, sy(py) - Nitro.CAR_L / 2 * u + u * .18f), alpha = night) }
    if (weather == 1) { drawRect(Color(0xFF2A3A5A), size = Size(size.width, road), alpha = .18f); for (i in 0 until 70) { val x = size.width * scatter(i, 61); val y = ((scatter(i, 62) + t * (1.6f + scatter(i, 63))) % 1f) * road; drawLine(Color.White, Offset(x, y), Offset(x - u * .25f, y + u * 1.2f), u * .05f, alpha = .35f) } }
    if (weather == 2) drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = .85f), Color.White.copy(alpha = .35f), Color.White.copy(alpha = 0f)), 0f, road * .7f), size = Size(size.width, road))
    if (v.flash > 0f) drawRect(Color.White, size = Size(size.width, road), alpha = v.flash * .35f)
    drawNitroStrip(r, u, road, ink)
}

/** Headlight beams thrown up the road ahead of a car at night. */
private fun DrawScope.drawNitroBeams(c: Offset, l: Float, u: Float, night: Float) {
    val front = c.y - l / 2 * u; val p = Path(); p.moveTo(c.x - u * .8f, front); p.lineTo(c.x - u * 2.4f, front - u * 9f); p.lineTo(c.x + u * 2.4f, front - u * 9f); p.lineTo(c.x + u * .8f, front); p.close()
    drawPath(p, Brush.verticalGradient(listOf(Color(0xFFFFF2C0).copy(alpha = .35f * night), Color.Transparent), front, front - u * 9f), blendMode = BlendMode.Plus)
}

/** The pedal strip: brake on the left, nitro on the right, the nitro meter and the speed in between. */
private fun DrawScope.drawNitroStrip(r: NitroRun, u: Float, top: Float, ink: TextMeasurer) {
    val s = r.state
    drawRect(Brush.verticalGradient(listOf(Color(0xFF1C1E2E), Color(0xFF0E0F1A)), top, size.height), Offset(0f, top), Size(size.width, size.height - top))
    val cy = top + (size.height - top) / 2
    fun pad(cx: Float, label: String, on: Boolean, tint: Color, ready: Boolean) { val w = u * 7f; val h = u * 3.4f; val tl = Offset(cx - w / 2, cy - h / 2)
        drawRoundRect(Color.Black, tl + Offset(0f, u * .2f), Size(w, h), CornerRadius(u * 1f), alpha = .4f)
        drawRoundRect(Brush.verticalGradient(listOf(tint.copy(alpha = if (on) .9f else .35f), tint.copy(alpha = if (on) .55f else .12f)), tl.y, tl.y + h), tl, Size(w, h), CornerRadius(u * 1f))
        drawRoundRect(tint, tl, Size(w, h), CornerRadius(u * 1f), style = Stroke(u * .15f), alpha = if (ready) 1f else .4f)
        boardWords(ink, label, Offset(cx, cy), min(17f, u * 2f / density), Color.White.copy(alpha = if (ready) 1f else .5f)) }
    pad(u * 4.6f, "Brake", r.braking, Color(0xFFFF6A5A), true); pad(size.width - u * 4.6f, "Nitro", r.boostOn, Color(0xFF7DF9FF), s.nitro > .02f)
    val mw = size.width - u * 19.4f; val ml = Offset(size.width / 2 - mw / 2, cy + u * .55f)
    drawRoundRect(Color.White, ml, Size(mw, u * .7f), CornerRadius(u * .35f), alpha = .15f)
    drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFF7DF9FF), Color(0xFFB08CFF), Color(0xFFFF3D8A)), ml.x, ml.x + mw), ml, Size(mw * s.nitro.coerceIn(0f, 1f), u * .7f), CornerRadius(u * .35f))
    boardWords(ink, "${(s.speed * 3.6f).toInt()} km/h", Offset(size.width / 2, cy - u * .7f), min(16f, u * 1.34f / density), Color.White)
}

// ==================== COVER AND GUIDE ====================

/** A short stretch of road for the guide pages, [lanes] wide, scrolled to [y]. */
private fun DrawScope.nitroDemo(lanes: Int, y: Float, block: DrawScope.(u: Float, sx: (Float) -> Float, sy: (Float) -> Float) -> Unit) {
    val roadW = Nitro.width(lanes); val u = size.width / (roadW + 6f); val verge = 3f
    val sx = { x: Float -> (verge + x) * u }; val sy = { wy: Float -> size.height * .7f - (wy - y) * u }
    drawRect(Color(0xFF6CC35A)); drawRect(Color(0xFF3A3D48), Offset(sx(0f), 0f), Size(roadW * u, size.height))
    for (e in listOf(.15f, roadW - .15f)) drawLine(Color.White, Offset(sx(e), 0f), Offset(sx(e), size.height), u * .16f)
    for (i in 1 until lanes) { var d = floor((y - 30f) / 6f) * 6f; while (d < y + 40f) { drawLine(Color.White, Offset(sx(i * Nitro.LANE), sy(d)), Offset(sx(i * Nitro.LANE), sy(d + 3f)), u * .14f); d += 6f } }
    for (i in 0 until 8) { val c = Offset(sx(if (i % 2 == 0) -1.6f else roadW + 1.6f), sy(floor(y / 9f) * 9f + (i / 2) * 9f - 9f)); drawCircle(Color(0xFF2E8A3E), u * 1.1f, c); drawCircle(Color(0xFF4AA85A), u * .6f, c - Offset(u * .3f, u * .3f)) }
    block(u, sx, sy)
}

internal val HighwayNitroCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    val w = size.width; val h = size.height; val bh = h * .86f; val bw = min(w * .86f, bh * 1.62f); val x0 = (w - bw) / 2; val y0 = (h - bh) / 2
    drawRoundRect(Color.Black, Offset(x0, y0 + h * .03f), Size(bw, bh), CornerRadius(bh * .12f), alpha = .22f)
    clipRect(x0, y0, x0 + bw, y0 + bh) { translate(x0, y0) {
        val u = bh / 11f; val sky = if (Look.dark) Color(0xFF0E1640) else Color(0xFF6CC35A)
        drawRect(sky, size = Size(bw, bh)); val rl = bw / 2 - u * 5f
        drawRect(Color(0xFF3A3D48), Offset(rl, 0f), Size(u * 10f, bh)); for (e in listOf(0f, 10f)) drawLine(Color.White, Offset(rl + e * u, 0f), Offset(rl + e * u, bh), u * .2f)
        for (i in 1..2) for (j in 0..3) drawLine(Color.White, Offset(rl + i * 10f / 3f * u, j * 3f * u), Offset(rl + i * 10f / 3f * u, (j * 3f + 1.5f) * u), u * .15f)
        drawNitroCar(Offset(rl + 1.67f * u, bh * .3f), 1.85f, 4.4f, 1, NitroTints[0], u, if (Look.dark) .8f else 0f)
        drawNitroCar(Offset(rl + 8.33f * u, bh * .45f), 2.45f, 9.5f, 3, NitroTints[1], u, if (Look.dark) .8f else 0f)
        val pc = Offset(rl + 4.6f * u, bh * .68f)
        for (sxo in listOf(-.45f, .45f)) for (j in 0..3) drawCircle(Color(0xFF7DF9FF), u * (.55f - j * .1f), pc + Offset(sxo * u, (2.4f + j * .7f) * u), alpha = .6f - j * .12f)
        drawNitroCar(pc, 1.85f, 4.4f, 1, NitroPlayer, u, if (Look.dark) .8f else 0f, player = true)
        for (i in 0..2) drawLine(Color.White, Offset(pc.x + u * 1.3f, pc.y - u * (1f - i)), Offset(pc.x + u * 1.3f, pc.y + u * (1.2f + i)), u * .1f, StrokeCap.Round, alpha = .6f)
    } }
    drawRoundRect(Color.White, Offset(x0, y0), Size(bw, bh), CornerRadius(bh * .12f), style = Stroke(bh * .015f), alpha = .6f)
}

internal val HighwayNitroGuide = arcadeGuide(
    GuidePage("Drag to steer", "Slide your finger left and right anywhere on the road and the car follows across the lanes.", 3f) { t, _ -> nitroDemo(3, t * 20f) { u, sx, sy ->
        val x = Nitro.laneX(1) + sin(t * 2f) * 3f; drawNitroCar(Offset(sx(x), sy(t * 20f)), 1.85f, 4.4f, 1, NitroPlayer, u, 0f, player = true)
        drawFinger(Offset(sx(x), size.height * .9f), u * 2.2f, 1f, true) } },
    GuidePage("Pass close", "Slip past a car with only a whisker to spare for a bonus and a splash of nitro. Close passes in a row add up.", 3f) { t, ink -> nitroDemo(3, t * 20f) { u, sx, sy ->
        val cy = 8f + t * 12f; drawNitroCar(Offset(sx(Nitro.laneX(1)), sy(cy)), 1.85f, 4.4f, 1, NitroTints[1], u, 0f)
        drawNitroCar(Offset(sx(Nitro.laneX(1) + 2.1f), sy(t * 20f)), 1.85f, 4.4f, 1, NitroPlayer, u, 0f, player = true)
        if (t > 1.7f) boardWords(ink, "Close!", Offset(sx(Nitro.laneX(1) + 1f), sy(t * 20f) - u * (3f + (t - 1.7f) * 3f)), 18f, Color.White, shadow = true, outline = Color(0xD0160C26)) } },
    GuidePage("Nitro", "Hold Nitro to burn the meter and fly. Brake on the left when the road ahead fills up.", 3f) { t, _ -> nitroDemo(3, t * 40f) { u, sx, sy ->
        val pc = Offset(sx(Nitro.laneX(1)), sy(t * 40f)); for (sxo in listOf(-.45f, .45f)) for (j in 0..3) drawCircle(Color(0xFF7DF9FF), u * (.55f - j * .1f), pc + Offset(sxo * u, (2.4f + j * .7f) * u), alpha = .6f - j * .12f)
        drawNitroCar(pc, 1.85f, 4.4f, 1, NitroPlayer, u, 0f, player = true) } },
    GuidePage("Day, night and weather", "The sun goes down and the rain comes in as you drive. Watch for cars signalling, they really do move over.", 3f) { t, _ -> nitroDemo(3, t * 20f) { u, sx, sy ->
        drawNitroCar(Offset(sx(Nitro.laneX(0)), sy(t * 20f + 12f)), 1.85f, 4.4f, 1, NitroTints[4], u, .8f, blink = 1, t = t)
        drawNitroCar(Offset(sx(Nitro.laneX(1)), sy(t * 20f)), 1.85f, 4.4f, 1, NitroPlayer, u, .8f, player = true)
        drawRect(Color(0xFF0A1040), alpha = .45f * ((sin(t * 2f) + 1f) / 2f)); for (i in 0 until 40) { val x = size.width * scatter(i, 61); val y = ((scatter(i, 62) + t * 1.8f) % 1f) * size.height; drawLine(Color.White, Offset(x, y), Offset(x - u * .25f, y + u * 1.2f), u * .06f, alpha = .4f) } } }
)

/** Waits on the screen's own frames rather than a timer thread, so it keeps pace with the game. */
private suspend fun nitroWait(ms: Long) { val t0 = withFrameMillis { it }; while (withFrameMillis { it } - t0 < ms) Unit }
