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
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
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
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private const val DRIFT_OWN = "drift_racer__own"
@Serializable private data class DriftOwn(val slow: Boolean = false)
/** Metres across the view. */
private const val DV_W = 31f
private val DriftTints = listOf(Color(0xFFFF5A3C), Color(0xFF3F8CFF), Color(0xFF3FC98A), Color(0xFFB06CF0))

/** The track drawn once into paths in metres: the tarmac, its edges, kerbs on the bends, the tyre walls. */
private class DriftArt(t: DriftTrack) {
    val trees = ArrayList<Triple<Float, Float, Float>>()
    val centre = Path(); val kerbL = Path(); val kerbR = Path(); val wallL = Path(); val wallR = Path(); val edgeL = Path(); val edgeR = Path(); val map = Path()
    val gravel = Path(); val fenceL = Path(); val fenceR = Path()
    /** Tyres stacked along both walls, x, y and paint (0 black, 1 red, 2 white), about a metre apart. */
    var tyres = FloatArray(0)
    /** Grandstands: centre x, y, the way they face along the track, and which side of it they stand. */
    val stands = ArrayList<FloatArray>()
    /** Floodlight towers beside the track. */
    val lamps = ArrayList<Offset>()
    init {
        fun at(i: Int, off: Float) = Offset(t.xs[i] - sin(t.dir[i]) * off, t.ys[i] + cos(t.dir[i]) * off)
        for (i in 0..t.n) { val j = i % t.n; val c = Offset(t.xs[j], t.ys[j]); if (i == 0) centre.moveTo(c.x, c.y) else centre.lineTo(c.x, c.y)
            for ((p, off) in listOf(edgeL to -Drift.HALF + .3f, edgeR to Drift.HALF - .3f, wallL to -(Drift.HALF + Drift.WALL), wallR to Drift.HALF + Drift.WALL)) { val q = at(j, off); if (i == 0) p.moveTo(q.x, q.y) else p.lineTo(q.x, q.y) } }
        // Kerbs on the outside... and inside of each real bend.
        for (i in 0 until t.n) if (abs(t.bend[i]) > 1f / 40f) { val a = at(i, -Drift.HALF + .5f); val b = at(t.wrap(i + 1), -Drift.HALF + .5f); kerbL.moveTo(a.x, a.y); kerbL.lineTo(b.x, b.y)
            val c = at(i, Drift.HALF - .5f); val d = at(t.wrap(i + 1), Drift.HALF - .5f); kerbR.moveTo(c.x, c.y); kerbR.lineTo(d.x, d.y) }
        centre.close()
        fun clearOf(q: Offset, gap: Float): Boolean { var j = 0; while (j < t.n) { if (hypot(t.xs[j] - q.x, t.ys[j] - q.y) < gap) return false; j += 2 }; return true }
        // Gravel run-off round the bends, and a wire fence behind the tyre walls.
        for (i in 0 until t.n) if (abs(t.bend[i]) > 1f / 40f) for (sd in listOf(-1f, 1f)) { val a = at(i, sd * (Drift.HALF + Drift.WALL * .5f)); val b = at(t.wrap(i + 1), sd * (Drift.HALF + Drift.WALL * .5f)); gravel.moveTo(a.x, a.y); gravel.lineTo(b.x, b.y) }
        for (i in 0..t.n) { val j = i % t.n; for ((p, sd) in listOf(fenceL to -1f, fenceR to 1f)) { val q = at(j, sd * (Drift.HALF + Drift.WALL + 1.1f)); if (i == 0) p.moveTo(q.x, q.y) else p.lineTo(q.x, q.y) } }
        // Tyres along each wall, walked out a metre at a time; every third one painted.
        val ty = ArrayList<Float>()
        for (sd in listOf(-1f, 1f)) { var carry = 0f; var count = 0
            for (i in 0 until t.n) { val a = at(i, sd * (Drift.HALF + Drift.WALL)); val b = at(t.wrap(i + 1), sd * (Drift.HALF + Drift.WALL)); val l = (b - a).getDistance(); var d = carry
                while (d < l) { val q = a + (b - a) * (d / l); ty += q.x; ty += q.y; ty += (if (count % 3 == 0) (if (count % 6 == 0) 1f else 2f) else 0f); count++; d += 1.05f }
                carry = d - l } }
        tyres = ty.toFloatArray()
        // A few grandstands where there is room, the first by the start.
        for (i in listOf(3) + (1..6).map { it * t.n / 7 }) for (sd in listOf(1f, -1f)) { if (stands.size >= 4) break
            val c = at(i, sd * (Drift.HALF + Drift.WALL + 5.2f)); val f = Offset(cos(t.dir[i]), sin(t.dir[i])); val nn = Offset(-sin(t.dir[i]), cos(t.dir[i])) * sd
            if (stands.any { hypot(it[0] - c.x, it[1] - c.y) < 30f }) continue
            if (listOf(c, c + f * 7.5f, c - f * 7.5f, c + f * 7.5f + nn * 2.8f, c - f * 7.5f + nn * 2.8f, c + f * 7.5f - nn * 2.8f, c - f * 7.5f - nn * 2.8f).all { clearOf(it, Drift.HALF + Drift.WALL + 1.6f) }) { stands += floatArrayOf(c.x, c.y, t.dir[i], sd); break } }
        for (i in 0 until t.n step 21) { val sd = if ((i / 21) % 2 == 0) 1f else -1f; val q = at(i, sd * (Drift.HALF + Drift.WALL + 2.2f))
            if (clearOf(q, Drift.HALF + Drift.WALL + 1.8f) && stands.none { hypot(it[0] - q.x, it[1] - q.y) < 10f }) lamps += q }
        // Trees and bushes scattered on the grass, never on or too near any part of the track.
        for (i in 0 until t.n step 4) for (side in listOf(-1f, 1f)) { val k = i * 2 + (if (side > 0) 1 else 0); if (scatter(k, 95) < .35f) continue
            val q = at(i, side * (Drift.HALF + Drift.WALL + 2.5f + 9f * scatter(k, 96))); var clear = true
            var j = 0; while (j < t.n) { if (hypot(t.xs[j] - q.x, t.ys[j] - q.y) < Drift.HALF + Drift.WALL + 2.2f) { clear = false; break }; j += 2 }
            if (clear && stands.none { hypot(it[0] - q.x, it[1] - q.y) < 11f } && lamps.none { hypot(it.x - q.x, it.y - q.y) < 3f }) trees += Triple(q.x, q.y, 1.1f + 1.4f * scatter(k, 97)) }
    }
}

private class DriftView {
    var tilt = 0
    val motes = Motes(300); var time = 0f; var shake = 0f; var go = 0f; var keyL = false; var keyR = false; var touch = 0; var hum = 0f; var squeal = 0f
    val marks = FloatArray(4 * 1400); var markAt = 0; var markCount = 0
    var art: DriftArt? = null; var artFor = -1
    val pops = ArrayList<Triple<Offset, String, Float>>()
    fun mark(x0: Float, y0: Float, x1: Float, y1: Float) { val i = markAt * 4; marks[i] = x0; marks[i + 1] = y0; marks[i + 2] = x1; marks[i + 3] = y1; markAt = (markAt + 1) % (marks.size / 4); markCount = min(markCount + 1, marks.size / 4) }
    fun step(dt: Float) { time += dt; motes.step(dt); shake = max(0f, shake - dt * 3f); go = max(0f, go - dt); for (i in pops.indices) pops[i] = pops[i].copy(third = pops[i].third + dt); pops.removeAll { it.third > 1.3f } }
}

@Composable
internal fun DriftRacerGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { DriftRacerBoard(game, state, store, endless) }
}

@Composable
private fun DriftRacerBoard(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val best = remember(session) { store.statsFor(game).bestScore }
    val saved = rememberSavedGame<DriftState>(store, game.id, session) { it.isUsable && it.endless == endless && (endless || it.level == level) }
    var run by remember(session) { mutableStateOf(DriftRun(saved ?: Drift.new(level, endless, Random.nextInt(1, 1_000_000)))) }
    var own by remember(session) { mutableStateOf(decodeSavedGame(store.loadGameJson(DRIFT_OWN), DriftOwn.serializer()) ?: DriftOwn()) }
    val clock = remember(session) { GameClock() }; val view = remember(session) { DriftView() }; val ink = rememberTextMeasurer()
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val dark = Look.dark
    var finished by remember(session) { mutableStateOf(false) }; var score by remember(session) { mutableIntStateOf(run.state.score) }
    var lap by remember(session) { mutableIntStateOf(run.state.lapsDone) }; var place by remember(session) { mutableIntStateOf(run.myPlace) }; var secs by remember(session) { mutableIntStateOf(run.state.clock.toInt()) }
    var cheer by remember(session) { mutableStateOf<String?>(null) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { score; lap; place; run.toState() }
    fun shout(s: String, ms: Long = 1100) { scope.launch { cheer = s; driftWait(ms); if (cheer == s) cheer = null } }
    fun keep(o: DriftOwn) { own = o; store.saveGameJson(DRIFT_OWN, session, GameSaveJson.encodeToString(DriftOwn.serializer(), o)) }
    fun load(s: DriftState) { run = DriftRun(s); score = s.score; lap = s.lapsDone; place = run.myPlace; secs = s.clock.toInt(); finished = false; view.motes.clear(); view.markCount = 0; view.pops.clear(); clock.pause() }

    fun react() {
        val s = run.state
        for (e in run.events) when (e.event) {
            DriftEvent.COUNT -> store.playClip("drift_beep.wav", 0, .4f)
            DriftEvent.GO -> { view.go = 1.6f; store.playClip("drift_beep.wav", 7, .5f); shout("Go!", 700) }
            DriftEvent.DRIFT_START -> {}
            DriftEvent.DRIFT_END -> { store.playClip("drift_bank.wav", min(7, e.count / 600), .45f); view.pops += Triple(Offset(e.x, e.y), "+${grouped(e.count)}", 0f); if (e.count > 3000) shout(if (e.count > 8000) "Monster drift!" else "Great drift!", 900) }
            DriftEvent.DRIFT_LOST -> { shout("Drift lost", 800) }
            DriftEvent.WALL -> { view.shake = if (state.config.reduceMotion) 0f else min(1f, e.count / 12f); store.playClip("drift_thud.wav", 0, min(.6f, .2f + e.count * .03f)); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
            DriftEvent.BUMP -> store.playClip("drift_thud.wav", 4, .35f)
            DriftEvent.PASS -> { place = e.count; store.playClip("nitro_whoosh.wav", 2, .35f); shout(driftPlace(e.count), 700) }
            DriftEvent.LAP -> { lap = e.count; store.playClip("rock_wave.wav", 0, .4f); if (!s.endless) shout(if (e.count == s.laps - 1) "Last lap!" else "Lap ${e.count + 1}", 1000) }
            DriftEvent.CHECKPOINT -> { store.playClip("nitro_coin.wav", 0, .3f); view.pops += Triple(Offset(s.me.x, s.me.y), "+5 s", 0f) }
            DriftEvent.TRACK -> { view.markCount = 0; view.motes.clear(); store.playEffect(FoleyEffect.SUGAR_SPECIAL); shout("Track ${e.count}", 1300) }
            DriftEvent.FINISH -> { finished = true; store.playEffect(FoleyEffect.SUGAR_SPECIAL); haptic.performHapticFeedback(HapticFeedbackType.LongPress); shout("Finished ${driftPlace(e.count)}!", 1500)
                val st = run.toState(); scope.launch { driftWait(1600); store.recordVaultWin(game, st.score, if (e.count == 1) "You won the race!" else "Finished ${driftPlace(e.count)}!", Drift.stars(e.count)) } }
            DriftEvent.OVER -> { finished = true; val p = run.state.score; store.updateVaultBestScore(game, p); scope.launch { driftWait(900); store.recordVaultLoss(game, if (p > best && best > 0) "A new best!" else "Time's up!", "${grouped(p)} points." + if (best > p) " Your best is ${grouped(best)}." else "") } }
        }
        run.events.clear()
        if (s.score != score) score = s.score; val pl = run.myPlace; if (pl != place) place = pl; if (s.clock.toInt() != secs) secs = s.clock.toInt()
    }
    fun frame(dt: Float) {
        view.step(dt); val s = run.state; val c = s.me; val slip = abs(run.slip); val sp = hypot(c.vx, c.vy)
        if (!finished && s.count <= 0f && s.switching <= 0f) {
            view.hum -= dt; if (view.hum <= 0f) { view.hum = .34f; store.playClip("nitro_engine.wav", ((sp - 14f) / 2.5f).toInt().coerceIn(-8, 8), .09f) }
            if (slip > .2f && sp > 8f) { view.squeal -= dt; if (view.squeal <= 0f) { view.squeal = .3f; store.playClip("drift_squeal.wav", 0, min(.3f, slip * .3f)) }
                // Tyre marks from both back wheels, and smoke.
                val bx = c.x - cos(c.heading) * 1.1f; val by = c.y - sin(c.heading) * 1.1f; val px = before(run).let { it.x - cos(it.heading) * 1.1f }; val py = before(run).let { it.y - sin(it.heading) * 1.1f }
                for (sd in listOf(-.75f, .75f)) { val ox = -sin(c.heading) * sd; val oy = cos(c.heading) * sd; view.mark(px + ox, py + oy, bx + ox, by + oy) }
                // Smoke that billows out and hangs in the air behind the car.
                val r = view.motes.rng; val grassy = abs(run.track.side(c.idx, c.x, c.y)) > Drift.HALF
                if (r.nextFloat() < .55f) for (sd in listOf(-.75f, .75f)) view.motes.add(bx - sin(c.heading) * sd + (r.nextFloat() - .5f) * .6f, by + cos(c.heading) * sd + (r.nextFloat() - .5f) * .6f, c.vx * .06f + (r.nextFloat() - .5f) * 1.6f, c.vy * .06f + (r.nextFloat() - .5f) * 1.6f, .45f + r.nextFloat() * .3f, 2.4f + 1.2f * r.nextFloat(), if (grassy) Color(0xFFB89A6A) else Color.White, 0f, grow = 2.4f, kind = 2) } }
    }
    val canTilt = LocalSteeringSensor.current != null
    var tilt by remember(session) { mutableStateOf(false) }
    fun sync() { run.steer = if (finished) 0 else if (view.touch == 0 && !view.keyL && !view.keyR) view.tilt else ((if (view.keyR || view.touch == 1) 1 else 0) - (if (view.keyL || view.touch == -1) 1 else 0)) }
    clock.pace = if (own.slow) .8f else 1f
    TiltSteering(tilt && !finished && !clock.waiting) { view.tilt = it; sync() }
    RunClock(clock, alive = state.activeOutcome == null, onFrame = { dt -> react(); frame(dt) }, onPause = { view.keyL = false; view.keyR = false; view.touch = 0; sync() }) { sync(); run.step(1f / clock.hz) }
    LaunchedEffect(run, clock.waiting) { if (clock.waiting) clock.still { dt -> view.time += dt; true } }

    GameTable(ratio = { if (it) .9f else .64f },
        top = { m, wide -> if (endless) GoalCard(m, if (wide) "Track ${run.state.track % 1000} · ${secs} s" else "Time attack  ·  Best ${grouped(max(best, score))}", grouped(score), (secs / 40f).coerceIn(0f, 1f), "$secs", "seconds", low = secs < 10)
            else GoalCard(m, if (wide) "Level $level" else "Level $level  ·  Lap ${min(run.state.laps, lap + 1)} of ${run.state.laps}", driftPlace(place) + " place", (run.state.me.prog / (run.n * run.state.laps).toFloat()).coerceIn(0f, 1f), driftShort(score), "drift") },
        tools = { m, wide -> ToolGrid(m, wide,
            { ToolTile(it, Icons.Rounded.Replay, "Start again", ready = !finished) { store.playTap(); load(Drift.new(level, endless, Random.nextInt(1, 1_000_000))) } },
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
            .arcadeKeys { k, d -> when (k) { in LeftKeys -> { if (d) clock.go(); view.keyL = d; sync(); true }; in RightKeys -> { if (d) clock.go(); view.keyR = d; sync(); true }; else -> false } }
            .semantics { contentDescription = "Your race car on a twisting track. Hold the left or right half of the screen to steer; hold a turn at speed to drift. ${driftPlace(place)} place" }
            .pointerInput(session) { awaitPointerEventScope { while (true) { val e = awaitPointerEvent(); var l = false; var r = false
                for (c in e.changes) { if (c.pressed) { if (c.position.x < size.width / 2) l = true else r = true }; if (c.changedToDown() && !finished) clock.go(); c.consume() }
                view.touch = if (l && !r) -1 else if (r && !l) 1 else 0; sync() } } }
        ) {
            Canvas(Modifier.fillMaxSize()) { clock.frame; drawDriftScene(run, view, clock, ink, dark, state.config.reduceMotion) }
            StartCard(clock, if (tilt) "Tap, then tilt" else "Hold left or right", "Hold a turn to drift", show = !finished, at = BiasAlignment(0f, .35f))
        }
        Box(Modifier.align(Alignment.TopCenter).padding(top = 40.dp)) { Cheer(cheer) }
    }
}

private fun before(r: DriftRun) = r.before.me
private fun driftPlace(p: Int) = when (p) { 1 -> "1st"; 2 -> "2nd"; 3 -> "3rd"; else -> "${p}th" }
private fun driftShort(p: Int) = if (p >= 10_000) "${p / 1000}k" else if (p >= 1000) "${p / 1000}.${(p / 100) % 10}k" else "$p"

// ==================== DRAWING ====================

/** A GT race car from above, nose along [heading]: wide tyres (the front ones turned by [steer]), a shaped body in its livery, glass, mirrors, a rear wing and lights. */
private fun DrawScope.drawDriftCar(c: Offset, heading: Float, u: Float, tint: Color, steer: Int, number: Int, braking: Boolean = false, night: Boolean = false) {
    if (number == 1) {
        drawOpenWheel(c, heading, u, tint, steer, night)
        return
    }
    val deg = heading * 180f / PI.toFloat() + 90f; val w = 1.9f * u; val l = 3.9f * u; val top = c.y - l / 2; val bot = c.y + l / 2
    val body = Path(); body.moveTo(c.x - w * .34f, top + u * .3f); body.quadraticTo(c.x, top - u * .08f, c.x + w * .34f, top + u * .3f); body.lineTo(c.x + w * .47f, top + l * .26f); body.lineTo(c.x + w * .5f, bot - u * .45f)
    body.quadraticTo(c.x + w * .5f, bot, c.x + w * .32f, bot); body.lineTo(c.x - w * .32f, bot); body.quadraticTo(c.x - w * .5f, bot, c.x - w * .5f, bot - u * .45f); body.lineTo(c.x - w * .47f, top + l * .26f); body.close()
    // Shadow, cast down and to the right whatever way the car faces.
    translate(u * .35f, u * .5f) { rotate(deg, c) { drawPath(body, Color.Black, alpha = .3f); drawRoundRect(Color.Black, Offset(c.x - w * .62f, top + u * .3f), Size(w * 1.24f, l - u * .5f), CornerRadius(u * .4f), alpha = .12f) } }
    rotate(deg, c) {
        if (night) { val p = Path(); p.moveTo(c.x - w * .3f, top); p.lineTo(c.x - w * 1.3f, top - u * 9f); p.lineTo(c.x + w * 1.3f, top - u * 9f); p.lineTo(c.x + w * .3f, top); p.close()
            drawPath(p, Brush.verticalGradient(listOf(Color(0xFFFFF2C0).copy(alpha = .3f), Color.Transparent), top, top - u * 9f), blendMode = BlendMode.Plus) }
        for ((fx, fy) in listOf(-1f to -1f, 1f to -1f, -1f to 1f, 1f to 1f)) { val wc = Offset(c.x + fx * (w / 2 - u * .02f), c.y + fy * l * .29f)
            rotate(if (fy < 0) steer * 22f else 0f, wc) { drawRoundRect(Color(0xFF17171E), wc - Offset(u * .26f, u * .45f), Size(u * .52f, u * .9f), CornerRadius(u * .16f))
                drawRoundRect(Color(0xFF8A8E9A), wc - Offset(u * .1f, u * .3f), Size(u * .2f, u * .6f), CornerRadius(u * .08f), alpha = .8f) } }
        // Body in a metallic sheen, its outline, a pale livery sweep and twin stripes.
        drawPath(body, Brush.horizontalGradient(listOf(lerp(tint, Color.Black, .35f), tint, lerp(tint, Color.White, .35f), tint, lerp(tint, Color.Black, .35f)), c.x - w / 2, c.x + w / 2))
        val sweep = Path(); sweep.moveTo(c.x - w * .5f, c.y + l * .05f); sweep.lineTo(c.x - w * .2f, c.y - l * .02f); sweep.lineTo(c.x - w * .2f, c.y + l * .18f); sweep.lineTo(c.x - w * .5f, c.y + l * .3f); sweep.close()
        drawPath(sweep, Color.White, alpha = .55f); scale(-1f, 1f, c) { drawPath(sweep, Color.White, alpha = .55f) }
        for (sx in listOf(-1f, 1f)) drawLine(Color.White, Offset(c.x + sx * u * .2f, top + u * .15f), Offset(c.x + sx * u * .2f, bot - u * .25f), u * .14f, alpha = .85f)
        drawPath(body, lerp(tint, Color.Black, .55f), style = Stroke(u * .06f, join = StrokeJoin.Round))
        // Front splitter, bonnet vents and headlights.
        drawRoundRect(Color(0xFF1A1A22), Offset(c.x - w * .36f, top - u * .02f), Size(w * .72f, u * .16f), CornerRadius(u * .08f))
        for (sx in listOf(-1f, 1f)) { drawRoundRect(Color(0xFF1A1A22), Offset(c.x + sx * w * .22f - u * .08f, top + l * .14f), Size(u * .16f, u * .38f), CornerRadius(u * .06f), alpha = .7f)
            drawRoundRect(Color(0xFFFFF6D0), Offset(c.x + sx * w * .3f - u * .17f, top + u * .2f), Size(u * .34f, u * .2f), CornerRadius(u * .08f)) }
        // Mirrors, windscreen with a streak of sky, roof roundel, back window.
        for (sx in listOf(-1f, 1f)) drawOval(lerp(tint, Color.Black, .25f), Offset(c.x + sx * w * .55f - u * .17f, c.y - l * .12f), Size(u * .34f, u * .22f))
        val ws = Path(); ws.moveTo(c.x - w * .36f, c.y - l * .02f); ws.lineTo(c.x - w * .3f, c.y - l * .17f); ws.quadraticTo(c.x, c.y - l * .21f, c.x + w * .3f, c.y - l * .17f); ws.lineTo(c.x + w * .36f, c.y - l * .02f); ws.close()
        drawPath(ws, Brush.verticalGradient(listOf(Color(0xFF5A7AA0), Color(0xFF141A2A)), c.y - l * .2f, c.y))
        drawLine(Color.White, Offset(c.x - w * .2f, c.y - l * .04f), Offset(c.x - w * .05f, c.y - l * .17f), u * .1f, StrokeCap.Round, alpha = .35f)
        drawRoundRect(lerp(tint, Color.White, .2f), Offset(c.x - w * .34f, c.y - l * .01f), Size(w * .68f, l * .24f), CornerRadius(u * .25f))
        drawCircle(Color.White, u * .4f, Offset(c.x, c.y + l * .11f)); drawCircle(lerp(tint, Color.Black, .3f), u * .4f, Offset(c.x, c.y + l * .11f), style = Stroke(u * .07f))
        for (d in 0 until min(number, 4)) drawCircle(lerp(tint, Color.Black, .4f), u * .07f, Offset(c.x + (d - (min(number, 4) - 1) / 2f) * u * .2f, c.y + l * .11f))
        drawRoundRect(Color(0xFF141A2A), Offset(c.x - w * .3f, c.y + l * .24f), Size(w * .6f, l * .07f), CornerRadius(u * .1f))
        // Tail lights, exhaust and the rear wing on its endplates.
        for (sx in listOf(-1f, 1f)) { drawRoundRect(Color(0xFFFF3A3A), Offset(c.x + sx * w * .32f - u * .22f, bot - u * .2f), Size(u * .44f, u * .14f), alpha = if (braking) 1f else .75f)
            if (braking) drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFFF3A3A).copy(alpha = .5f), Color.Transparent), Offset(c.x + sx * w * .32f, bot), u * .9f), u * .9f, Offset(c.x + sx * w * .32f, bot)) }
        drawCircle(Color(0xFF2A2A30), u * .12f, Offset(c.x + w * .15f, bot + u * .02f))
        drawRoundRect(Color(0xFF1A1A22), Offset(c.x - w * .58f, bot - u * .58f), Size(w * 1.16f, u * .3f), CornerRadius(u * .08f))
        drawRoundRect(tint, Offset(c.x - w * .5f, bot - u * .52f), Size(w, u * .1f), alpha = .9f)
        for (sx in listOf(-1f, 1f)) drawRect(Color(0xFF1A1A22), Offset(c.x + sx * w * .58f - (if (sx > 0) u * .1f else 0f), bot - u * .7f), Size(u * .1f, u * .5f))
    }
}

private fun DrawScope.drawDriftScene(r: DriftRun, v: DriftView, clock: GameClock, ink: TextMeasurer, dark: Boolean, reduced: Boolean) {
    val s = r.state; val b = r.before; val k = if (clock.waiting) 1f else clock.blend; val t = v.time; val tr = r.track
    if (v.artFor != s.track) { v.art = DriftArt(tr); v.artFor = s.track }
    val art = v.art!!
    val u = size.width / DV_W
    val me = s.me; val pm = b.me; val same = b.track == s.track
    val mx = if (same) pm.x + (me.x - pm.x) * k else me.x; val my = if (same) pm.y + (me.y - pm.y) * k else me.y
    // The camera leads the car a little in the way it is going.
    // Bound camera lead on fast straights. Keep the cockpit inside the middle half.
    val lead = if (reduced) .18f else .52f
    val cx = mx + (me.vx * lead).coerceIn(-DV_W * .25f, DV_W * .25f)
    val cy = my + (me.vy * lead).coerceIn(-DV_W * .37f, DV_W * .37f)
    val sh = if (v.shake > 0f) Offset(sin(t * 70f), cos(t * 61f)) * (v.shake * u * .3f) else Offset.Zero
    val grass = if (dark) Color(0xFF16352A) else Color(0xFF7BC86A)
    drawRect(grass)
    fun near(x: Float, y: Float, m: Float = 0f) = abs(x - cx) < DV_W * .75f + m && abs(y - cy) < DV_W * 1.2f + m
    translate(size.width / 2 - cx * u + sh.x, size.height * .5f - cy * u + sh.y) { scale(u, u, Offset.Zero) {
        // Mown stripes in the grass, around the visible area.
        val x0 = cx - DV_W; val y0 = cy - DV_W * 1.3f
        var gy = (kotlin.math.floor(y0 / 8f) * 8f); while (gy < cy + DV_W * 1.3f) { if (((gy / 8f).toInt() and 1) == 0) drawRect(Color.White, Offset(x0, gy), Size(DV_W * 2, 8f), alpha = if (dark) .02f else .07f); gy += 8f }
        // Run-off: worn grass along the track and gravel traps on the bends.
        drawPath(art.centre, Color(0xFF5E4A3A), style = Stroke((Drift.HALF + Drift.WALL) * 2f, join = StrokeJoin.Round), alpha = .22f)
        drawPath(art.gravel, if (dark) Color(0xFF6A5E48) else Color(0xFFE2CFA0), style = Stroke(Drift.WALL - .4f, cap = StrokeCap.Round))
        drawPath(art.gravel, if (dark) Color(0xFF4A4030) else Color(0xFFC8B080), style = Stroke(Drift.WALL * .45f, cap = StrokeCap.Round), alpha = .45f)
        drawPath(art.centre, if (dark) Color(0xFF2E3040) else Color(0xFF5A5E6C), style = Stroke(Drift.HALF * 2f + 1.2f, join = StrokeJoin.Round))
        drawPath(art.centre, if (dark) Color(0xFF3A3C4C) else Color(0xFF6A6E7C), style = Stroke(Drift.HALF * 2f - .6f, join = StrokeJoin.Round))
        // The racing line, darkened with rubber.
        drawPath(art.centre, Color.Black, style = Stroke(3.2f, join = StrokeJoin.Round), alpha = .08f)
        drawPath(art.edgeL, Color.White, style = Stroke(.22f), alpha = .8f); drawPath(art.edgeR, Color.White, style = Stroke(.22f), alpha = .8f)
        val dash = PathEffect.dashPathEffect(floatArrayOf(1.6f, 1.6f))
        for (p in listOf(art.kerbL, art.kerbR)) { drawPath(p, Color.White, style = Stroke(1f)); drawPath(p, Color(0xFFE0403A), style = Stroke(1f, pathEffect = dash)) }
        // Start line.
        val h0 = tr.dir[0]; val nx = -sin(h0); val ny = cos(h0)
        for (i in 0 until 10) for (j in 0..1) { val a = -Drift.HALF + i * Drift.HALF * .2f; val p = Offset(tr.xs[0] + nx * a + cos(h0) * j * 1.1f, tr.ys[0] + ny * a + sin(h0) * j * 1.1f)
            rotate(h0 * 180f / PI.toFloat(), p) { drawRect(if ((i + j) % 2 == 0) Color.White else Color(0xFF1E2030), p, Size(1.1f, Drift.HALF * .2f)) } }
        // Tyre marks.
        for (m in 0 until v.markCount) { val i = ((v.markAt - 1 - m + v.marks.size / 4) % (v.marks.size / 4)) * 4; val age = m / (v.marks.size / 4f)
            drawLine(Color(0xFF15151C), Offset(v.marks[i], v.marks[i + 1]), Offset(v.marks[i + 2], v.marks[i + 3]), .32f, StrokeCap.Round, alpha = .45f * (1f - age)) }
        // The fence behind the walls, then grandstands full of fans.
        for (p in listOf(art.fenceL, art.fenceR)) { drawPath(p, Color(0xFF9AA0AE), style = Stroke(.12f), alpha = .8f); drawPath(p, Color(0xFF5A5E6A), style = Stroke(.3f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(.3f, 2.7f)))) }
        for (st in art.stands) { val c = Offset(st[0], st[1]); if (!near(c.x, c.y, 10f)) continue
            rotate(st[2] * 180f / PI.toFloat(), c) { val sd = st[3]; val len = 15f; val dep = 5.6f; val tl = c - Offset(len / 2, dep / 2)
                drawRect(Color.Black, tl + Offset(.6f, .9f), Size(len, dep), alpha = .25f)
                // Rows of steps rising away from the track, each full of people.
                for (row in 0 until 5) { val ry = if (sd > 0) tl.y + row * dep / 5 else tl.y + dep - (row + 1) * dep / 5
                    drawRect(if (row % 2 == 0) Color(0xFFC8CCD6) else Color(0xFFB0B4C0), Offset(tl.x, ry), Size(len, dep / 5))
                    for (col in 0 until 22) { val id = row * 31 + col + (st[0] * 7).toInt(); if (scatter(id, 77) < .12f) continue
                        val hop = if (scatter(id, 79) < .3f) abs(sin(t * 7f + id)) * .12f else 0f; val pc = Offset(tl.x + (col + .5f) * len / 22f, ry + dep / 10f - hop * sd)
                        drawCircle(listOf(Color(0xFFE0403A), Color(0xFF3F8CFF), Color(0xFFFFC23A), Color(0xFF3FC98A), Color(0xFFF2F2F2), Color(0xFFB06CF0), Color(0xFFFF8AB0))[(scatter(id, 78) * 7).toInt()], .3f, pc + Offset(0f, .08f * sd))
                        drawCircle(listOf(Color(0xFF3A2A20), Color(0xFFE8C8A0), Color(0xFF8A5A3A), Color(0xFFF0D8B8))[(scatter(id, 80) * 4).toInt()], .17f, pc - Offset(0f, .05f * sd)) } }
                // A roof along the back with a stripe of colour, and flags on top.
                val back = if (sd > 0) tl.y + dep - .5f else tl.y - .4f
                drawRect(Brush.verticalGradient(listOf(Color(0xFFF2F4F8), Color(0xFFB8BCC8)), back, back + .9f), Offset(tl.x - .3f, back), Size(len + .6f, .9f)); drawRect(Color(0xFFE0403A), Offset(tl.x - .3f, back + (if (sd > 0) .65f else 0f)), Size(len + .6f, .25f))
                for (fl in 0..3) { val fx = tl.x + 1.5f + fl * 4f; val wave = sin(t * 6f + fl) * .3f; val fp = Path(); fp.moveTo(fx, back + .45f); fp.lineTo(fx + 1.3f, back + .45f + wave - .35f); fp.lineTo(fx, back - .25f); fp.close(); drawPath(fp, listOf(Color(0xFFFFC23A), Color(0xFF3F8CFF), Color(0xFF3FC98A), Color(0xFFFF5A3C))[fl]) } } }
        // Trees, lit from the upper left, with soft shadows.
        for ((tx, ty, tr0) in art.trees) { if (!near(tx, ty)) continue; val c = Offset(tx, ty)
            drawCircle(Color.Black, tr0 * 1.05f, c + Offset(.5f, .7f), alpha = .18f)
            val leaf = if (dark) Color(0xFF1F5A3A) else Color(0xFF3E9A4A); drawCircle(lerp(leaf, Color.Black, .15f), tr0, c); drawCircle(leaf, tr0 * .78f, c - Offset(tr0 * .12f, tr0 * .12f)); drawCircle(lerp(leaf, Color.White, .22f), tr0 * .38f, c - Offset(tr0 * .32f, tr0 * .32f)) }
        // Tyre walls: stacks of tyres, every third one painted.
        for (i in 0 until art.tyres.size / 3) { val x = art.tyres[i * 3]; val y = art.tyres[i * 3 + 1]; if (!near(x, y, 2f)) continue; val c = Offset(x, y); val paint = art.tyres[i * 3 + 2]
            drawCircle(Color.Black, .55f, c + Offset(.15f, .22f), alpha = .25f)
            drawCircle(when (paint) { 1f -> Color(0xFFE0403A); 2f -> Color(0xFFF2F2F2); else -> Color(0xFF22222A) }, .52f, c)
            drawCircle(Color(0xFF101014), .22f, c); drawCircle(Color.White, .5f, c, alpha = .18f, style = Stroke(.08f)) }
        // Floodlight towers: a mast and a bank of lamps that shine at night.
        for (q in art.lamps) { if (!near(q.x, q.y, 8f)) continue
            if (dark) drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFFFF0C0).copy(alpha = .26f), Color.Transparent), q, 11f), 11f, q)
            // The tall mast throws a long shadow; the lamp bank sits on top, facing the track.
            drawLine(Color.Black, q, q + Offset(4.5f, 6f), .45f, StrokeCap.Round, alpha = .16f); drawRoundRect(Color.Black, q + Offset(3.4f, 5.6f), Size(2.6f, 1.1f), CornerRadius(.3f), alpha = .14f)
            drawCircle(Color(0xFF8A8E9A), .5f, q); drawLine(Color(0xFF6A6E7A), q, q + Offset(.5f, .7f), .4f, StrokeCap.Round)
            drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF5A5E6A), Color(0xFF2A2C36)), q.y - .6f, q.y + .6f), q - Offset(1.4f, .6f), Size(2.8f, 1.2f), CornerRadius(.25f))
            for (j in 0..3) { val lp = q + Offset((j - 1.5f) * .62f, 0f); drawCircle(if (dark) Color(0xFFFFF6D0) else Color(0xFFF4F7FC), .24f, lp); drawCircle(Color.White, .09f, lp - Offset(.06f, .06f)) } }
        // Cars.
        val olds = b.others
        for ((i, o) in s.others.withIndex()) { val p = olds.getOrNull(i); val x = if (p != null && same) p.x + (o.x - p.x) * k else o.x; val y = if (p != null && same) p.y + (o.y - p.y) * k else o.y
            drawDriftCar(Offset(x, y), o.heading, 1f, DriftTints[o.tint], 0, i + 2, night = dark) }
        drawDriftCar(Offset(mx, my), pm.heading + (me.heading - pm.heading) * k, 1f, DriftTints[0], r.steer, 1, night = dark)
        // Smoke hangs in the air and spreads as it fades.
        v.motes.each { m -> val rr = m.r * (1f + m.grow * m.k); val a = (if (m.kind == 2) .42f else .28f) * (1f - m.k) * min(1f, m.k * 8f + .3f)
            drawCircle(SafeBrush.radialGradient(listOf(m.color.copy(alpha = a), m.color.copy(alpha = a * .6f), Color.Transparent), Offset(m.x, m.y), rr), rr, Offset(m.x, m.y)) }
        // The start gantry over the line: red lights for the count, green for go.
        run { val g0 = Offset(tr.xs[0] - cos(h0) * 1.6f, tr.ys[0] - sin(h0) * 1.6f); val a = g0 + Offset(nx, ny) * (Drift.HALF + Drift.WALL + .4f); val e = g0 - Offset(nx, ny) * (Drift.HALF + Drift.WALL + .4f)
            if (near(g0.x, g0.y, 12f)) { drawLine(Color.Black, a + Offset(1.2f, 1.8f), e + Offset(1.2f, 1.8f), .9f, alpha = .22f)
                drawLine(Color(0xFF3A3D48), a, e, .9f, StrokeCap.Round); drawLine(Color(0xFF7A7E8A), a, e, .3f, alpha = .8f)
                val n = kotlin.math.ceil(s.count / .8f).toInt(); val stage = if (s.count > 0f) (4 - n).coerceIn(1, 3) else 0
                for (j in 0 until 5) { val lp = g0 + Offset(nx, ny) * ((j - 2) * 1.6f); val red = stage > 0 && (j == 0 || j == 4 || stage >= 2 && (j == 1 || j == 3) || stage >= 3 && j == 2); val green = stage == 0 && v.go > 0f
                    drawCircle(Color(0xFF1A1A22), .55f, lp)
                    if (red || green) { val col = if (red) Color(0xFFFF3A3A) else Color(0xFF4AFF8A); drawCircle(SafeBrush.radialGradient(listOf(col.copy(alpha = .6f), Color.Transparent), lp, 1.6f), 1.6f, lp); drawCircle(col, .4f, lp); drawCircle(Color.White, .14f, lp - Offset(.1f, .1f), alpha = .8f) }
                    else drawCircle(Color(0xFF3A1A1A), .38f, lp) } } }
    } }
    // Words over the world: the drift building up and scores banked.
    fun scr(x: Float, y: Float) = Offset(size.width / 2 + (x - cx) * u, size.height * .5f + (y - cy) * u)
    // Show which car to drive while the pack is bunched on the grid.
    if (s.count > 0f || s.time < 4.4f) {
        val point = scr(mx, my) - Offset(0f, 3.2f * u)
        val marker = Path().apply {
            moveTo(point.x, point.y)
            lineTo(point.x - u, point.y - u * 1.35f)
            lineTo(point.x + u, point.y - u * 1.35f)
            close()
        }
        drawPath(marker, Color(0xFFFFD75C))
        drawPath(marker, Color(0xFF2A1C36), style = Stroke(u * .19f, join = StrokeJoin.Round))
    }
    if (s.drifting && s.pending > 10f) {
        val combo = 1 + min(3, (s.driftFor * .6f).toInt())
        val text = "Drift ${grouped(s.pending.toInt())}" + if (combo > 1) "  ×$combo" else ""
        boardWords(ink, text, Offset(size.width * .5f, size.height * .78f), min(17f, size.width / density / 13f),
            Color.White, shadow = true, outline = Color(0xD0160C26))
    }
    for ((p, w, age) in v.pops) { val grow = if (age < .15f) .5f + age / .15f * .65f else 1.15f - kotlin.math.min(.15f, age - .15f); val rise = 1f - (1f - kotlin.math.min(1f, age / 1.3f)).let { it * it }
        boardWords(ink, w, scr(p.x, p.y) - Offset(0f, u * (3f + rise * 3.5f)), 18f * grow, Color(0xFFFFE07A), shadow = true, outline = Color(0xD0160C26), alpha = ((1f - age / 1.3f) * 1.6f).coerceIn(0f, 1f)) }
    if (s.count > 0f) { val n = kotlin.math.ceil(s.count / .8f).toInt(); boardWords(ink, "$n", Offset(size.width / 2, size.height * .3f), 56f, Color.White, shadow = true, outline = Color(0xD0160C26)) }
    if (!reduced && s.switching > 0f) drawRect(Color.White, alpha = (s.switching / 1.4f).coerceIn(0f, 1f) * .8f)
    drawDriftMap(r, u, art.centre)
    for (side in listOf(-1, 1)) {
        val active = r.steer == side
        val at = Offset(if (side < 0) size.width * .12f else size.width * .88f, size.height * .90f)
        val radius = u * 2.65f
        drawCircle(if (active) Color(0xFFFFCE55) else Color(0xBD1D2040), radius, at)
        drawCircle(Color.White.copy(alpha = .8f), radius, at, style = Stroke(.16f * u))
        val tip = at + Offset(.56f * side * u, 0f)
        val colour = if (active) Color(0xFF23213A) else Color.White
        for (dy in listOf(-1f, 1f)) drawLine(colour, tip, tip + Offset(-1.15f * side * u, dy * 1.1f * u),
            u * .48f, StrokeCap.Round)
    }
}

/** A little map of the whole loop with every car on it, in the top corner. */
private fun DrawScope.drawDriftMap(r: DriftRun, u: Float, circuit: Path) {
    val tr = r.track; val box = size.width * .3f; val w = tr.maxX - tr.minX; val h = tr.maxY - tr.minY; val sc = box / max(w, h); val o = Offset(size.width - box - u * 1.2f, u * 1.2f)
    drawRoundRect(Color.Black, o - Offset(u * .6f, u * .6f), Size(w * sc + u * 1.2f, h * sc + u * 1.2f), CornerRadius(u), alpha = .3f)
    // The overview follows the same cached centre path as the track.
    translate(o.x - tr.minX * sc, o.y - tr.minY * sc) {
        scale(sc, sc, Offset.Zero) {
            drawPath(circuit, Color.White, style = Stroke(u * .35f / sc, join = StrokeJoin.Round), alpha = .8f)
        }
    }
    for (c in r.state.others) drawCircle(DriftTints[c.tint], u * .55f, o + Offset((c.x - tr.minX) * sc, (c.y - tr.minY) * sc))
    val me = r.state.me; drawCircle(Color.White, u * .8f, o + Offset((me.x - tr.minX) * sc, (me.y - tr.minY) * sc)); drawCircle(DriftTints[0], u * .55f, o + Offset((me.x - tr.minX) * sc, (me.y - tr.minY) * sc))
}

// ==================== COVER AND GUIDE ====================

/** A bend of track for the guide: a quarter circle of road around the lower left corner. */
private fun DrawScope.driftDemo(block: DrawScope.(u: Float, at: (Float) -> Pair<Offset, Float>) -> Unit) {
    val u = size.width / 34f; val c = Offset(size.width * .5f, size.height * .98f); val rad = min(size.width * .36f, size.height * .74f)
    drawRect(if (Look.dark) Color(0xFF16352A) else Color(0xFF7BC86A))
    drawArc(Color(0xFF6A6E7C), 180f, 180f, false, c - Offset(rad, rad), Size(rad * 2, rad * 2), style = Stroke(Drift.HALF * 2 * u))
    drawArc(Color.White, 180f, 180f, false, c - Offset(rad + Drift.HALF * u, rad + Drift.HALF * u), Size((rad + Drift.HALF * u) * 2, (rad + Drift.HALF * u) * 2), style = Stroke(u))
    drawArc(Color(0xFFE0403A), 180f, 180f, false, c - Offset(rad + Drift.HALF * u, rad + Drift.HALF * u), Size((rad + Drift.HALF * u) * 2, (rad + Drift.HALF * u) * 2), style = Stroke(u, pathEffect = PathEffect.dashPathEffect(floatArrayOf(u * 1.6f, u * 1.6f))))
    block(u) { f -> val a = PI.toFloat() * (1f + f); Offset(c.x + cos(a) * rad, c.y + sin(a) * rad) to (a + PI.toFloat() / 2) }
}

internal val DriftRacerCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    val w = size.width; val h = size.height; val bh = h * .86f; val bw = min(w * .86f, bh * 1.62f); val x0 = (w - bw) / 2; val y0 = (h - bh) / 2
    drawRoundRect(Color.Black, Offset(x0, y0 + h * .03f), Size(bw, bh), CornerRadius(bh * .12f), alpha = .22f)
    clipRect(x0, y0, x0 + bw, y0 + bh) { translate(x0, y0) {
        val u = bh / 12f; drawRect(if (Look.dark) Color(0xFF16352A) else Color(0xFF7BC86A), size = Size(bw, bh))
        val c = Offset(bw * .5f, bh * 1.05f); val rad = bh * .62f
        drawArc(Color(0xFF6A6E7C), 180f, 180f, false, c - Offset(rad, rad), Size(rad * 2, rad * 2), style = Stroke(u * 3.2f))
        drawArc(Color(0xFFE0403A), 180f, 180f, false, c - Offset(rad + u * 1.6f, rad + u * 1.6f), Size((rad + u * 1.6f) * 2, (rad + u * 1.6f) * 2), style = Stroke(u * .5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(u, u))))
        for (i in 0 until 14) { val a = PI.toFloat() * (1.15f + i * .03f); val p = c + Offset(cos(a), sin(a)) * rad; drawCircle(Color(0xFF15151C), u * .2f, p + Offset(cos(a), sin(a)) * (u * .5f), alpha = .5f); drawCircle(Color(0xFF15151C), u * .2f, p - Offset(cos(a), sin(a)) * (u * .5f), alpha = .5f) }
        for (i in 0 until 8) { val a = PI.toFloat() * (1.35f + i * .02f); drawCircle(Color.White, u * (.6f + i * .12f), c + Offset(cos(a), sin(a)) * rad, alpha = .35f - i * .03f) }
        val a = PI.toFloat() * 1.6f; drawDriftCar(c + Offset(cos(a), sin(a)) * rad, a + PI.toFloat() / 2 + .6f, u, DriftTints[0], 1, 1)
    } }
    drawRoundRect(Color.White, Offset(x0, y0), Size(bw, bh), CornerRadius(bh * .12f), style = Stroke(bh * .015f), alpha = .6f)
}

internal val DriftRacerGuide = arcadeGuide(
    GuidePage("Hold to steer", "The car drives itself forward. Hold the left half of the screen to turn left, the right half to turn right.", 3f) { t, _ -> driftDemo { u, at ->
        val f = (t / 3f); val (p, h) = at(f); drawDriftCar(p, h, u, DriftTints[0], 1, 1); drawFinger(Offset(size.width * .85f, size.height * .85f), u * 4f, 1f, true) } },
    GuidePage("Hold a turn to drift", "Keep holding through a bend at speed and the back slides out. Smoke, tyre marks and drift points!", 3f) { t, ink -> driftDemo { u, at ->
        val f = (t / 3f); for (j in 1..12) { val (q, _) = at(max(0f, f - j * .012f)); drawCircle(Color(0xFF15151C), u * .3f, q, alpha = .5f); drawCircle(Color.White, u * (.8f + j * .1f), q, alpha = .2f) }
        val (p, h) = at(f); drawDriftCar(p, h + .7f, u, DriftTints[0], 1, 1); boardWords(ink, "Drift ${grouped((f * 2400).toInt())}", Offset(p.x.coerceIn(size.width * .22f, size.width * .78f), p.y - u * 4f), 16f, Color.White, shadow = true, outline = Color(0xD0160C26)) } },
    GuidePage("Let go to straighten", "Let go and the tyres grip again: the drift points are banked. Hit the wall mid-drift and they are lost.", 3f) { t, _ -> driftDemo { u, at ->
        val f = (t / 3f); val (p, h) = at(f); drawDriftCar(p, h + (if (f < .5f) .6f else .6f * max(0f, 1f - (f - .5f) * 4f)), u, DriftTints[0], if (f < .5f) 1 else 0, 1) } },
    GuidePage("Race or beat the clock", "In a level, race three cars over a few laps. In endless, every quarter lap and every good drift buys time, a little less as the run goes on.", 3f) { t, _ -> driftDemo { u, at ->
        for (i in 0..2) { val (p, h) = at(((t / 3f) + i * .12f) % 1f); drawDriftCar(p, h, u, DriftTints[i + 1], 0, i + 2) }
        val (p, h) = at(((t / 3f) + .4f) % 1f); drawDriftCar(p, h, u, DriftTints[0], 0, 1) } }
)

/** Waits on the screen's own frames rather than a timer thread, so it keeps pace with the game. */
private suspend fun driftWait(ms: Long) { val t0 = withFrameMillis { it }; while (withFrameMillis { it } - t0 < ms) Unit }

/** The player's single-seater. Tyres and wings stay inside the same footprint as the touring cars. */
private fun DrawScope.drawOpenWheel(c: Offset, heading: Float, u: Float, paint: Color, steer: Int, night: Boolean) {
    val carbon = Color(0xFF101827)
    val edge = Color(0xFF647086)
    val bright = paint.lit(.4f)
    val dark = paint.lit(-.46f)
    fun at(x: Float, y: Float) = c + Offset(x, y) * u
    fun rect(x: Float, y: Float, w: Float, h: Float, col: Color, rad: Float = .055f) {
        drawRoundRect(col, at(x, y), Size(w * u, h * u), CornerRadius(rad * u))
    }
    rotate(heading * 180f / PI.toFloat() + 90f, c) {
        rect(-.78f, -1.47f, 1.85f, 3.48f, Color(0x57030A16), .43f)
        rect(-.92f, -1.93f, 1.84f, .32f, carbon)
        rect(-.78f, -1.87f, 1.56f, .095f, bright)
        for (side in listOf(-1f, 1f)) {
            for (axle in listOf(-1.16f, 1.22f)) {
                val x = .76f * side
                for (offset in listOf(-.28f, .28f))
                    drawLine(carbon, at(0f, axle + offset), at(x, axle), .1f * u)
                rotate(if (axle < 0) steer * 19f else 0f, at(x, axle)) {
                    rect(x - .19f, axle - .39f, .38f, .78f, carbon, .11f)
                    rect(x - .115f, axle - .33f, .05f, .57f, edge)
                    rect(x + .16f * side - .022f, axle - .23f, .045f, .46f, Color(0xFFFFCE43))
                }
            }
            rect(side * .84f - .07f, -1.94f, .14f, .42f, paint)
            rect(side * .42f - .22f, -.6f, .44f, 1.32f, dark, .18f)
            rect(side * .42f - .16f, -.52f, .32f, 1.02f, paint, .13f)
            rect(side * .42f - .115f, -.47f, .23f, .21f, carbon)
        }
        val body = Path().apply {
            moveTo(at(-.12f, -1.9f).x, at(0f, -1.9f).y)
            for ((x, y) in listOf(.12f to -1.9f, .34f to -.4f, .37f to .76f, .17f to 1.62f,
                -.17f to 1.62f, -.37f to .76f, -.34f to -.4f)) lineTo(at(x, y).x, at(x, y).y)
            close()
        }
        drawPath(body, Brush.horizontalGradient(listOf(dark, bright, paint, dark), c.x - u * .36f, c.x + u * .36f))
        rect(-.05f, -1.86f, .10f, 1.36f, Color.White)
        rect(-.23f, -.32f, .46f, .79f, carbon, .22f)
        drawCircle(Color(0xFFFFCE2A), .17f * u, at(0f, .13f))
        rect(-.14f, -.02f, .28f, .10f, Color(0xFF173458))
        rect(-.87f, 1.53f, 1.74f, .36f, carbon)
        rect(-.77f, 1.55f, 1.54f, .10f, bright)
        rect(-.16f, 1.8f, .32f, .1f, Color(0xFFFF4528))
        if (night) drawCircle(Color(0x55FF4528), .34f * u, at(0f, 1.85f))
    }
}
