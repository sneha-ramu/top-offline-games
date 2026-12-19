package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random

private const val OWN = "neon_cube_jump__own"
@Serializable private data class CubeOwn(val skin: Int = 0, val slow: Boolean = false)

/** The tune: each jump plays its next note, so a clean run is a little melody over the beat. */
private val CubeTune = listOf(0, 4, 7, 4, 9, 7, 4, 2, 0, 4, 7, 12, 9, 7, 4, 7, 2, 5, 9, 5, 7, 4, 2, -3)

private class CubeView {
    var hue = Float.NaN; var camY = 0f; var beat = 0f; var squash = 1f; var squashV = 0f; var flash = 0f; var note = 0; var lastHalf = Int.MIN_VALUE; var y = 0f
    val dust = Motes(140); val path = Path(); val trail = FloatArray(48); var trailAt = 0f; var flagUp = 0f
    fun reset() { dust.clear(); trail.fill(-99f); camY = 0f; squash = 1f; squashV = 0f }
    fun step(r: CubeRun, dt: Float) {
        val want = r.now.hue; if (hue.isNaN()) hue = want; var d = (want - hue) % 360f; if (d > 180) d -= 360f; if (d < -180) d += 360f; hue += d * (1 - exp(-2.2f * dt))
        val lift = if (r.mode == CubeMode.CUBE) max(0f, r.body.y - 2.6f) else 0f; camY += (lift - camY) * (1 - exp(-4.5f * dt)); beat *= exp(-5.5f * dt); flash *= exp(-5f * dt); flagUp = (flagUp + dt * 3f).coerceAtMost(1f)
        squashV += ((1f - squash) * 420f - squashV * 22f) * dt; squash = (squash + squashV * dt).coerceIn(.66f, 1.25f)
        trailAt += dt * 60f; while (trailAt >= 1f) { trailAt -= 1f; for (i in trail.size - 1 downTo 1) trail[i] = trail[i - 1]; trail[0] = if (r.downFor >= 0f) -99f else r.body.y }
        if (r.mode == CubeMode.CUBE && r.body.ground && r.downFor < 0f && dust.rng.nextFloat() < dt * 26f) dust.add(r.place - .45f, r.body.y + .06f, -1.5f * dust.rng.nextFloat(), 1.2f * dust.rng.nextFloat(), .05f + .05f * dust.rng.nextFloat(), .4f, Color.White, -2f)
        dust.step(dt)
    }
}

@Composable
internal fun CubeJumpGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { CubeJumpBoard(game, state, store, endless) }
}

@Composable
private fun CubeJumpBoard(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val best = remember(session) { store.statsFor(game).bestScore }
    val saved = rememberSavedGame<CubeState>(store, game.id, session) { it.isUsable && it.endless == endless && (endless || it.level == level && it.part < Cube.parts(level)) }
    val run = remember(session) { CubeRun(saved ?: Cube.new(level, endless, Random.nextInt(1, 1_000_000))) }
    var own by remember(session) { mutableStateOf(decodeSavedGame(store.loadGameJson(OWN), CubeOwn.serializer())?.takeIf { it.skin in CubeSkins.indices } ?: CubeOwn()) }
    val clock = remember(session) { GameClock(Cube.HZ) }; val view = remember(session) { CubeView().also { it.reset() } }
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val dark = Look.dark; val path = view.path
    var finished by remember(session) { mutableStateOf(false) }; var metres by remember(session) { mutableIntStateOf(run.metres) }; var gems by remember(session) { mutableIntStateOf(run.gems.size) }; var part by remember(session) { mutableIntStateOf(run.n) }; var progress by remember(session) { mutableFloatStateOf(run.progress) }
    var cheer by remember(session) { mutableStateOf<String?>(null) }; var hold by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { part; gems; run.toState() }
    fun shout(s: String) { scope.launch { cheer = s; delay(1000); if (cheer == s) cheer = null } }
    fun keep(o: CubeOwn) { own = o; store.saveGameJson(OWN, session, GameSaveJson.encodeToString(CubeOwn.serializer(), o)) }
    fun burst(n: Int, x: Float, y: Float, power: Float, c: List<Color>) = repeat(n) { val r = view.dust.rng; val a = r.nextFloat() * 6.283f; val v = power * (.35f + r.nextFloat()); view.dust.add(x, y, kotlin.math.cos(a) * v, sin(a) * v, .07f + .13f * r.nextFloat(), .45f + .4f * r.nextFloat(), c[r.nextInt(c.size)], -9f, -.08f, kind = 1, spin = 400f) }

    fun react() {
        val skin = CubeSkins[own.skin]
        for (e in run.events) when (e) {
            CubeEvent.JUMP, CubeEvent.ORB, CubeEvent.FLIP, CubeEvent.PAD -> { store.playClip(if (e == CubeEvent.PAD) "arcade_hop.wav" else "marimba_win_note.wav", CubeTune[view.note++ % CubeTune.size], if (e == CubeEvent.PAD) .8f else .62f); view.squashV = 3.2f
                if (e == CubeEvent.ORB) burst(10, run.place, run.body.y + .5f, 5f, listOf(Color(0xFFFFD84A), Color.White)); if (e != CubeEvent.JUMP) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
            CubeEvent.LAND -> { view.squashV = -4.2f; if (run.mode == CubeMode.CUBE) for (i in 0..4) view.dust.add(run.place, run.body.y + .05f, (i - 2) * 1.3f, 1.1f, .07f, .35f, Color.White, -3f) }
            CubeEvent.GEM -> { gems = run.gems.size; store.playClip("arcade_gem.wav", listOf(0, 2, 4, 7, 9)[gems % 5], .7f); run.lastGem?.let { burst(9, run.from(run.n) + it.x, it.y, 4f, listOf(Color(0xFF8CF5FF), Color.White)) } }
            CubeEvent.FLAG -> { part = run.n; view.flagUp = 0f; store.playClip("arcade_flag.wav", 0, .6f); if (endless && run.n % 5 == 0) shout("${run.metres} metres!") }
            CubeEvent.GATE -> { view.flash = 1f; view.trail.fill(-99f); store.playClip("arcade_hop.wav", 3, .7f); burst(16, run.place, run.body.y + .5f, 6f, listOf(Color.White, skin.a)); if (run.mode == CubeMode.SHIP) shout("Hold to fly up") else if (run.mode == CubeMode.BALL) shout("Tap to switch sides") }
            CubeEvent.BUMP -> { store.playClip("arcade_poof.wav", 0, .8f); haptic.performHapticFeedback(HapticFeedbackType.LongPress); burst(30, run.place, run.body.y + .5f, 9f, listOf(skin.a, skin.b, Color.White)); part = run.n; if (!endless && run.bumps % 6 == 0) shout("Take it slower?") }
            CubeEvent.BACK -> { view.reset(); run.letGo() }
            CubeEvent.GOAL -> { finished = true; shout("You did it!"); store.playEffect(FoleyEffect.SUGAR_SPECIAL); haptic.performHapticFeedback(HapticFeedbackType.LongPress); repeat(3) { burst(18, run.place + it, 2f + it, 8f, listOf(skin.a, Color(0xFF8CF5FF), Color(0xFFFF8AD8))) }
                scope.launch { delay(900); store.recordVaultWin(game, max(50, 400 - run.bumps * 20) + run.gems.size * 10, "Level $level done!", Cube.stars(run.bumps)) } }
            CubeEvent.OVER -> { finished = true; val m = run.metres; store.updateVaultBestScore(game, m); scope.launch { delay(350); store.recordVaultLoss(game, if (m > best && best > 0) "A new best run!" else "What a run!", "$m metres and ${run.gems.size} gems." + if (best > m) " Your best is $best." else "") } }
        }
        run.events.clear()
    }
    clock.pace = Cube.pace(level, endless, part) * if (own.slow) .82f else 1f
    RunClock(clock, alive = state.activeOutcome == null && (!finished || run.downFor >= 0f || run.done), onFrame = { dt ->
        react()
        // The beat belongs to the place, not to the watch, so jumps and music always agree.
        if (run.downFor < 0f && !run.done) { val half = kotlin.math.floor((run.x - Cube.HURDLE) / 2f).toInt(); if (half != view.lastHalf) { view.lastHalf = half; if (half % 2 == 0) { view.beat = 1f; store.playClip(if (half % 4 == 0) "arcade_kick.wav" else "arcade_snare.wav", 0, if (half % 4 == 0) .7f else .34f) } else store.playClip("arcade_hat.wav", 0, .28f) } }
        view.step(run, dt); if (run.metres / 5 != metres / 5) metres = run.metres; if (abs(run.progress - progress) > .01f) progress = run.progress
    }, onPause = { hold = false; run.letGo() }) { if (!run.done) run.step(hold) }

    fun down() { if (finished) return; clock.go(); run.press(); hold = true }
    fun up() { hold = false; run.letGo() }
    ArcadeTable(
        top = { m, wide -> if (endless) GoalCard(m, if (wide) "Distance" else "Distance  ·  Best ${grouped(max(best, metres))} m", "${grouped(metres)} m", if (best > 0) metres / best.toFloat() else null, "$gems", "gems") else GoalCard(m, "Level $level", "Part ${part + 1} of ${run.total}", progress, "$gems", "gems") },
        tools = { m, wide -> ToolGrid(m, wide,
            { ToolTile(it, Icons.Rounded.Speed, "Slower", active = own.slow, ready = !finished) { keep(own.copy(slow = !own.slow)); store.playTap() } },
            { ToolTile(it, Icons.Rounded.Face, CubeSkins[own.skin].name, ready = !finished) { val open = CubeSkins.indices.filter { CubeSkins[it].openAt <= level }; keep(own.copy(skin = open.firstOrNull { it > own.skin } ?: 0)); store.playEffect(FoleyEffect.SUGAR_SWAP); if (open.size == 1) store.showToast("Your next cube opens at level ${CubeSkins[1].openAt}") } },
            { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !finished) }) }
    ) { wide ->
        val shape = RoundedCornerShape(28.dp)
        Box(Modifier.fillMaxSize().clip(shape).border(3.dp, Look.Cream, shape)
            .arcadeKeys { k, d -> if (k == Key.Spacebar || k in UpKeys || k in RightKeys || k == Key.Enter) { if (d) { if (!hold) down() } else up(); true } else false }
            .semantics { contentDescription = "A cube running by itself. Tap to jump over the spikes" }
            .pointerInput(session) { awaitEachGesture { val d = awaitFirstDown(); d.consume(); down()
                try {
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == d.id } ?: break
                        change.consume()
                        if (!change.pressed) break
                    }
                } finally {
                    up()
                }
            } }
        ) {
            Canvas(Modifier.fillMaxSize()) { clock.frame; drawCubeRun(run, view, clock, CubeSkins[own.skin], dark, wide, hold, path) }
            StartCard(clock, "Tap to start", "Tap to jump over the spikes", show = !finished, at = Alignment.TopCenter)
        }
        Box(Modifier.align(Alignment.TopCenter).padding(top = 60.dp)) { Cheer(cheer) }
    }
}

private fun DrawScope.drawCubeRun(r: CubeRun, v: CubeView, clock: GameClock, skin: CubeSkin, dark: Boolean, wide: Boolean, hold: Boolean, path: Path) {
    if (v.hue.isNaN()) v.hue = r.now.hue; val w = size.width; val h = size.height; val u = minOf(w / (if (wide) 17f else 10.6f), h / 11.5f); val t = clock.time; val b = v.beat; val hue = v.hue
    val px = w * (if (wide) .28f else .25f); val place = r.place - (1f - clock.blend) * (if (r.downFor < 0f && !clock.waiting) Cube.DX else 0f); val floor = h - max(u * 2.2f, h * (if (wide) .24f else .30f)) + v.camY * u
    fun sx(x: Float) = px + (x - place) * u
    fun sy(y: Float) = floor - y * u
    drawCubeWorld(hue, dark, place, u, floor, t, b, v.camY * u)
    // The room for the ship and the ball has a ceiling that comes and goes with its part.
    for (i in r.n - 1..r.n + 2) { val p = r.part(i) ?: continue; if (p.mode == CubeMode.CUBE || r.from(i) < -1e5f) continue; val a = sx(r.from(i)).coerceAtLeast(0f); val z = sx(r.from(i) + p.length).coerceAtMost(w); if (z <= 0f || a >= w) continue; val top = if (p.mode == CubeMode.SHIP) Cube.SHIP_TOP else Cube.BALL_TOP
        drawContext.canvas.save(); drawContext.canvas.clipRect(a, 0f, z, sy(top) + u * .4f); drawCubeFloor(hue, place, u, sy(top), b, flip = true); drawContext.canvas.restore() }
    drawCubeFloor(hue, place, u, floor, b)
    for (i in r.n - 1..r.n + 2) { val p = r.part(i) ?: continue; val f = r.from(i); if (f < -1e5f || sx(f) > w + u * 3 || sx(f + p.length) < -u * 3) continue
        val old = r.part(i - 1)?.mode ?: CubeMode.CUBE; if (i > 0) { if (p.mode != old) drawCubeGate(Offset(sx(f), sy(if (p.mode == CubeMode.SHIP) Cube.SHIP_TOP / 2 else if (old == CubeMode.SHIP) 2.2f else 2f)), u, p.mode, t, false) else drawCubeFlag(Offset(sx(f), floor), u, if (i < r.n) 1f else if (i == r.n) v.flagUp else 0f, t, path) }
        for (q in p.things) { val x = sx(f + q.from); if (x > w + u || sx(f + q.to) < -u) continue; if (q.kind == CubeKind.GEM && i * 1000 + q.id in r.gems) continue; val near = if (q.kind == CubeKind.ORB && i == r.n) (1f - abs(q.x - r.x) / 1.6f).coerceIn(0f, 1f) else 0f; drawCubeThing(q, Offset(sx(f + q.x), sy(q.y)), u, hue, t, b, near, path) }
    }
    if (!r.start.endless) { val end = r.from(r.total - 1) + (r.part(r.total - 1)?.length ?: 0); val x = sx(end + 1.4f); if (x < w + u * 4) { drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color.White.copy(alpha = .75f)), x - u * 3f, x + u * 2f), Offset(x - u * 3f, 0f), Size(w, floor)); for (k in 0..9) for (j in 0..1) drawRect(if ((k + j) % 2 == 0) Color.White else Color(0xFF2B1740), Offset(x + j * u * .5f, floor - (k + 1) * u * .5f), Size(u * .5f, u * .5f)) } }
    val y = r.lastY + (r.body.y - r.lastY) * (if (clock.waiting) 1f else clock.blend); val c = Offset(px, sy(y + .5f))
    if (r.downFor < 0f) {
        // The light it leaves behind.
        val long = if (r.mode == CubeMode.CUBE) 16 else v.trail.size - 1; for (i in long downTo 1) { val q = v.trail[i - 1]; if (q < -50f) continue; val k = 1f - i / long.toFloat(); val e = Offset(px - i * Cube.DX * 2f * clock.pace * u, sy(q + .5f)); if (e.x < -u) continue; drawCircle(skin.a, u * (.10f + .28f * k), e, alpha = .05f + .20f * k * k) }
        val mood = if (!r.body.ground) 1 else 0; if (r.mode == CubeMode.CUBE) drawOval(Color.Black, Offset(px - u * .5f, floor - u * .06f), Size(u, u * .16f), alpha = .30f / (1f + y)); drawCubeHero(skin, r.mode, c, u, if (r.mode == CubeMode.CUBE) r.turn % 360f else r.turn, v.squash, mood, t, hold, path)
    }
    for (i in r.n..r.n + 1) { val p = r.part(i) ?: continue; val old = r.part(i - 1)?.mode ?: CubeMode.CUBE; if (i > 0 && p.mode != old && r.from(i) > -1e5f) { val x = sx(r.from(i)); if (x > -u * 3 && x < w + u * 3) drawCubeGate(Offset(x, sy(if (p.mode == CubeMode.SHIP) Cube.SHIP_TOP / 2 else if (old == CubeMode.SHIP) 2.2f else 2f)), u, p.mode, t, true) } }
    v.dust.each { m -> if (m.r <= 0f) return@each; val o = Offset(sx(m.x), sy(m.y)); if (m.kind == 1) { drawContext.canvas.save(); drawContext.transform.rotate(m.turn, o); drawRoundRect(m.color, o - Offset(m.r * u, m.r * u), Size(m.r * 2 * u, m.r * 2 * u), CornerRadius(m.r * u * .4f), alpha = 1f - m.k); drawContext.canvas.restore() } else drawCircle(m.color, m.r * u, o, alpha = .5f * (1f - m.k)) }
    if (v.flash > .02f) drawRect(Color.White, alpha = v.flash * .35f)

}

// ==================== COVER AND GUIDE ====================

internal val CubeJumpCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    val w = size.width; val h = size.height; val u = h / 3.9f; val floor = h * .78f; val path = Path(); drawCubeFloor(262f, .4f, u, floor, .6f)
    for (i in 0..1) drawCubeThing(CubeThing(CubeKind.SPIKE, 0f, 0f), Offset(w * .47f + i * u * .92f, floor), u, 262f, 0f, .6f, 0f, path)
    drawCubeThing(CubeThing(CubeKind.BLOCK, 0f, 0f, 1f, 1f), Offset(w * .82f, floor), u, 262f, 0f, .6f, 0f, path)
    for (i in 1..4) drawCircle(CubeSkins[0].a, u * (.40f - .07f * i), Offset(w * (.36f - .075f * i), floor - u * (1.75f - .10f * i * i)), alpha = .34f - .06f * i)
    drawCubeHero(CubeSkins[0], CubeMode.CUBE, Offset(w * .43f, floor - u * 1.85f), u * 1.16f, 14f, 1f, 1, 1f, false, path); drawCubeThing(CubeThing(CubeKind.GEM, 0f, 0f, .36f, id = 1), Offset(w * .74f, floor - u * 1.9f), u, 262f, 0f, .6f, 0f, path)
}

private class CubeDemo(val t: Float, val u: Float, val floor: Float, val place: Float, val path: Path)
private fun DrawScope.cubeDemo(t: Float, hue: Float, speed: Float, up: Float = .78f): CubeDemo { val u = size.width / 8.5f; val floor = size.height * up; val beat = exp(-((t * 2f) % 1f) * 4f); drawCubeWorld(hue, Look.dark, t * speed, u, floor, t, beat, 0f); drawCubeFloor(hue, t * speed, u, floor, beat); return CubeDemo(t, u, floor, t * speed, Path()) }
private fun hop(x: Float, at: Float, long: Float = 3.6f, tall: Float = 2.1f): Float { val k = (x - at) / long; return if (k in 0f..1f) 4 * tall * k * (1 - k) else 0f }

internal val CubeJumpGuide = arcadeGuide(
    GuidePage("Tap to jump", "The cube runs by itself. Tap anywhere to hop over the spikes, right on the beat.", 3.2f) { t, _ ->
        val d = cubeDemo(t, 262f, 4.2f); val x = d.place + 2.4f; val spikes = listOf(6.2f, 11.2f, 12.2f); for (s in spikes) drawCubeThing(CubeThing(CubeKind.SPIKE, s, 0f), Offset((s - d.place) * d.u, d.floor), d.u, 262f, t, 0f, 0f, d.path)
        val y = hop(x, 4.9f) + hop(x, 9.9f); val turn = (if (x > 4.9f) ((x - 4.9f) / 3.6f).coerceAtMost(1f) else 0f) * 180f + (if (x > 9.9f) ((x - 9.9f) / 3.6f).coerceAtMost(1f) else 0f) * 180f; drawCubeHero(CubeSkins[0], CubeMode.CUBE, Offset(2.4f * d.u, d.floor - (y + .5f) * d.u), d.u, turn, 1f, if (y > 0) 1 else 0, t, false, d.path)
        val press = x in 4.7f..5.9f || x in 9.7f..10.9f; drawFinger(Offset(size.width * .82f, size.height * .80f), size.width * .13f, 1f, press)
    },
    GuidePage("Rings give a second jump", "Tap again when you touch a yellow ring. Pink springs throw you up by themselves.", 3f) { t, _ ->
        val d = cubeDemo(t, 300f, 4.2f); val x = d.place + 2.4f; for (i in 0..3) drawCubeThing(CubeThing(CubeKind.SPIKE, 0f, 0f), Offset((6.1f + i - d.place) * d.u, d.floor), d.u, 300f, t, 0f, 0f, d.path); drawCubeThing(CubeThing(CubeKind.ORB, 0f, 0f, .62f), Offset((7.6f - d.place) * d.u, d.floor - 1.9f * d.u), d.u, 300f, t, 0f, (1f - abs(x - 7.6f)).coerceIn(0f, 1f), d.path)
        val y = if (x < 7.5f) hop(x, 4.7f) else { val k = x - 7.5f; max(0f, hop(7.5f, 4.7f) + 2.2f * k - .64f * k * k) }; drawCubeHero(CubeSkins[0], CubeMode.CUBE, Offset(2.4f * d.u, d.floor - (y + .5f) * d.u), d.u, if (y > 0) (x - 4.7f) * 50f else if (x > 10f) 360f else 0f, 1f, if (y > 0) 1 else 0, t, false, d.path)
        drawFinger(Offset(size.width * .82f, size.height * .80f), size.width * .13f, 1f, x in 4.5f..5.4f || x in 7.3f..8.4f)
    },
    GuidePage("Fly and roll", "As a rocket, hold to rise and let go to sink. As a ball, tap to switch between floor and ceiling.", 4f) { t, _ ->
        val d = cubeDemo(t, 200f, 3f, .84f); val fly = t < 2f; val y = 2.4f + 1.5f * sin(t * 3.14f - 1.2f)
        if (fly) { for (k in 0..1) { val x = (5f + k * 4.2f - d.place) * d.u; val c = 2.4f + 1.5f * sin((5f + k * 4.2f - 1.6f) / 3f * 3.14f - 1.2f) + .5f; drawCubeThing(CubeThing(CubeKind.BLOCK, 0f, 0f, 1.4f, c - 1.5f), Offset(x, d.floor), d.u, 200f, t, 0f, 0f, d.path); val top = (c + 1.5f); drawCubeThing(CubeThing(CubeKind.BLOCK, 0f, 0f, 1.4f, 3f), Offset(x, d.floor - top * d.u), d.u, 200f, t, 0f, 0f, d.path) }; drawCubeHero(CubeSkins[0], CubeMode.SHIP, Offset(2.4f * d.u, d.floor - (y + .5f) * d.u), d.u, -kotlin.math.cos(t * 3.14f - 1.2f) * 22f, 1f, 0, t, kotlin.math.cos(t * 3.14f - 1.2f) > 0, d.path); drawFinger(Offset(size.width * .82f, size.height * .82f), size.width * .13f, 1f, kotlin.math.cos(t * 3.14f - .7f) > 0) }
        else { val q = t - 2f; val lid = d.floor - 4.2f * d.u; drawCubeFloor(200f, d.place, d.u, lid, 0f, true); for (i in 0..1) { drawCubeThing(CubeThing(CubeKind.SPIKE, 0f, 0f), Offset((9.6f + i - d.place) * d.u, d.floor), d.u, 200f, t, 0f, 0f, d.path); drawCubeThing(CubeThing(CubeKind.HANG, 0f, 0f), Offset((12f + i - d.place) * d.u, lid + d.u), d.u, 200f, t, 0f, 0f, d.path) }; val top = easeIn(q, .15f, .45f) - easeIn(q, 1.0f, 1.3f); drawCubeHero(CubeSkins[0], CubeMode.BALL, Offset(2.4f * d.u, d.floor - (.5f + 3.2f * top) * d.u), d.u, t * 300f * (if (top > .5f) -1 else 1), 1f, 0, t, false, d.path); drawFinger(Offset(size.width * .82f, size.height * .82f), size.width * .13f, 1f, q in .1f..0.4f || q in .95f..1.25f) }
    },
    GuidePage("Carry on from the flag", "A bump only takes you back to the last flag. Turn on Slower whenever you like.", 3f) { t, _ ->
        val u = size.width / 8.5f; val floor = size.height * .78f; val path = Path(); drawCubeWorld(262f, Look.dark, 2f, u, floor, t, .3f, 0f); drawCubeFloor(262f, 2f, u, floor, .3f); drawCubeFlag(Offset(u * 1.6f, floor), u, easeIn(t, .2f, .6f), t, path); drawCubeThing(CubeThing(CubeKind.SPIKE, 0f, 0f), Offset(u * 5.6f, floor), u, 262f, t, 0f, 0f, path)
        if (t < 1.2f) drawCubeHero(CubeSkins[0], CubeMode.CUBE, Offset(u * (.6f + t * 4.1f), floor - u * .5f), u, 0f, 1f, 0, t, false, path) else if (t < 1.7f) { val k = (t - 1.2f) / .5f; for (i in 0 until 14) { val a = i * .45f; drawCircle(if (i % 2 == 0) CubeSkins[0].a else CubeSkins[0].b, u * .16f * (1 - k), Offset(u * 5.5f + kotlin.math.cos(a) * u * 1.6f * k, floor - u * .5f - abs(sin(a)) * u * 1.6f * k)) } }
        else { val k = t - 1.7f; val x = 1.6f + k * 4.1f; val y = hop(x, 4.0f); drawCubeHero(CubeSkins[0], CubeMode.CUBE, Offset(u * x, floor - u * (.5f + y)), u, ((x - 4f) / 3.6f).coerceIn(0f, 1f) * 180f, 1f, if (y > 0) 1 else 0, t, false, path) }
    }
)
