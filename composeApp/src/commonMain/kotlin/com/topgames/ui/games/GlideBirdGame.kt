package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private const val GLIDE_OWN = "flappy_glide__own"
@Serializable private data class GlideOwn(val slow: Boolean = false)

/** One landscape: sky, far hills, near hills, stone of the pillars, their tops, a flower or berry colour. */
private class GlideLand(val name: String, val skyTop: Color, val skyLow: Color, val far: Color, val hill: Color, val near: Color, val stone: Color, val stoneDark: Color, val cap: Color, val capDark: Color, val bloom: Color, val leaf: Color, val pine: Boolean = false)
private val GlideLands = listOf(
    GlideLand("Meadow", Color(0xFF7FCBF0), Color(0xFFE6F6EE), Color(0xFFA9C3E6), Color(0xFF9AD27F), Color(0xFF6DB765), Color(0xFFEBD1A4), Color(0xFFB4865C), Color(0xFF7CC55B), Color(0xFF3F8E3A), Color(0xFFFF7FA8), Color(0xFF5DB04E)),
    GlideLand("Blossom", Color(0xFFF3B8D4), Color(0xFFFFF0E6), Color(0xFFD3B5E2), Color(0xFFB7DC97), Color(0xFF8CC576), Color(0xFFE1D6EC), Color(0xFF9A8AB6), Color(0xFFFFB7D0), Color(0xFFDB6E98), Color(0xFFFFFFFF), Color(0xFFFF9DC0)),
    GlideLand("Autumn", Color(0xFFFFBF85), Color(0xFFFFF0D2), Color(0xFFE2A27E), Color(0xFFE7B566), Color(0xFFCB8C45), Color(0xFFDDB48C), Color(0xFF9A6842), Color(0xFFF3913E), Color(0xFFBE561E), Color(0xFFFFD54A), Color(0xFFE8742C)),
    GlideLand("Snow", Color(0xFFA9D4F5), Color(0xFFF0F7FF), Color(0xFFC3D3EE), Color(0xFFE6EFF9), Color(0xFFC9D8EA), Color(0xFFB9C6D8), Color(0xFF6F83A2), Color(0xFFFFFFFF), Color(0xFFC7D7EC), Color(0xFFFF5B6B), Color(0xFF3F8F6A), pine = true)
)
private val GlideNight = Color(0xFF15183F)
private fun GlideLand.at(c: Color, dark: Boolean, k: Float = .58f) = if (dark) lerp(c, GlideNight, k) else c

private class GlideView {
    val dust = Motes(140); val path = Path(); val path2 = Path(); var time = 0f; var flash = 0f; var home = 0f; var blink = 0f; var pulse = 0f; var note = 0
    var eatAt = Offset.Zero; var eat = 9f
    fun step(dt: Float, r: GlideRun) { time += dt; flash = max(0f, flash - dt * 2.2f); pulse = max(0f, pulse - dt * 2f); eat += dt; dust.step(dt); if (r.done) home = min(1f, home + dt * 1.25f) }
}

@Composable
internal fun GlideBirdGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { GlideBirdBoard(game, state, store, endless) }
}

@Composable
private fun GlideBirdBoard(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val best = remember(session) { store.statsFor(game).bestScore }
    val saved = rememberSavedGame<GlideState>(store, game.id, session) { it.isUsable && it.endless == endless && (endless || it.level == level && it.passed < Glide.gates(it)) }
    var run by remember(session) { mutableStateOf(GlideRun(saved ?: Glide.new(level, endless, Random.nextInt(1, 1_000_000)))) }
    var own by remember(session) { mutableStateOf(decodeSavedGame(store.loadGameJson(GLIDE_OWN), GlideOwn.serializer()) ?: GlideOwn()) }
    val clock = remember(session) { GameClock(Glide.HZ) }; val view = remember(session) { GlideView() }
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val dark = Look.dark
    var finished by remember(session) { mutableStateOf(false) }; var passed by remember(session) { mutableIntStateOf(run.passed) }; var berries by remember(session) { mutableIntStateOf(run.berries) }; var flags by remember(session) { mutableIntStateOf(run.flag) }
    var cheer by remember(session) { mutableStateOf<String?>(null) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { passed; berries; flags; run.toState() }
    fun shout(s: String) { scope.launch { cheer = s; delay(1100); if (cheer == s) cheer = null } }
    fun keep(o: GlideOwn) { own = o; store.saveGameJson(GLIDE_OWN, session, GameSaveJson.encodeToString(GlideOwn.serializer(), o)) }
    fun load(s: GlideState) { run = GlideRun(s); passed = s.passed; berries = s.berries; flags = s.flag; finished = false; view.home = 0f; view.dust.clear(); clock.pause() }
    fun sparkle(x: Float, y: Float, n: Int, colors: List<Color>, power: Float = 4f) = repeat(n) { val r = view.dust.rng; val a = r.nextFloat() * 6.283f; val v = power * (.4f + r.nextFloat()); view.dust.add(x, y, cos(a) * v, sin(a) * v - 1f, .06f + .08f * r.nextFloat(), .5f + .4f * r.nextFloat(), colors[r.nextInt(colors.size)], 4f, -.05f, kind = 2, spin = 300f) }

    fun react() {
        for (e in run.events) when (e) {
            GlideEvent.FLAP -> { store.playClip("glide_flap.wav", if (view.note % 2 == 0) 0 else 1, .55f); view.note++; val r = view.dust.rng; if (r.nextInt(3) == 0) view.dust.add(run.x - .5f, run.y + .1f, -1.2f - r.nextFloat(), .4f, .16f, 1.1f, Color(0xFFFFB08A), 1.6f, 0f, kind = 1, spin = 160f) }
            GlideEvent.GATE -> { passed = run.passed; view.pulse = 1f; store.playClip("marimba_win_note.wav", listOf(0, 2, 4, 7, 9, 12)[(run.passed - 1 - (run.passed - 1) / Glide.EVERY * Glide.EVERY).coerceIn(0, 5)], .5f)
                if (endless && run.passed % 10 == 0) { shout("${run.passed} gates!"); store.playClip("glide_chirp.wav", 0, .6f) } }
            GlideEvent.FLAG -> { flags = run.flag; view.flash = .6f; store.playClip("arcade_flag.wav", 0, .7f); store.playClip("arcade_gem.wav", 0, .5f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); run.gate(run.flag - 1)?.let { g -> sparkle(g.x + Glide.W / 2, g.bottom - 1.2f, 18, listOf(Color(0xFFFFD84A), Color.White, Color(0xFFFF9DC0))) }; if (!endless) shout("Flag reached!") }
            GlideEvent.BERRY -> { berries = run.berries; view.eat = 0f; view.eatAt = Offset(run.x, run.y); store.playClip("glide_berry.wav", (run.berries % 4) * 2, .7f); sparkle(run.x + .3f, run.y, 8, listOf(Color(0xFFE8305A), Color(0xFFFF8FB0), Color.White), 3f) }
            GlideEvent.BUMP -> { store.playClip("glide_bonk.wav", 0, .8f); haptic.performHapticFeedback(HapticFeedbackType.LongPress); repeat(10) { val r = view.dust.rng; view.dust.add(run.x, run.y, (r.nextFloat() - .5f) * 5f, -r.nextFloat() * 4f, .15f + .06f * r.nextFloat(), 1.3f, if (it % 2 == 0) Color(0xFFFF8A5B) else Color(0xFFFFE3C4), 3f, 0f, kind = 1, spin = 260f) } }
            GlideEvent.BACK -> { passed = run.passed; clock.pause(); store.playClip("glide_chirp.wav", -2, .5f); shout(if (run.flag == 0) "Off we go again" else "Back at the flag") }
            GlideEvent.WON -> { finished = true; store.playClip("glide_chirp.wav", 0, .8f); store.playEffect(FoleyEffect.SUGAR_SPECIAL); haptic.performHapticFeedback(HapticFeedbackType.LongPress); shout("Home to the nest!"); sparkle(run.nestX, run.nestY - .6f, 30, listOf(Color(0xFFFFD84A), Color.White, Color(0xFFFF9DC0), Color(0xFF8CF5FF)), 6f)
                val s = run.toState(); scope.launch { delay(1300); store.recordVaultWin(game, s.points, "Level $level flown!", Glide.stars(s.bumps)) } }
            GlideEvent.OVER -> { finished = true; val n = run.passed; store.updateVaultBestScore(game, n); scope.launch { delay(1100); store.recordVaultLoss(game, if (n > best && best > 0) "A new best flight!" else "What a flight!", "$n " + (if (n == 1) "gate" else "gates") + " and ${run.berries} " + (if (run.berries == 1) "berry." else "berries.") + if (best > n) " Your best is $best." else "") } }
        }
        run.events.clear()
    }
    clock.pace = if (own.slow) .8f else 1f
    RunClock(clock, alive = state.activeOutcome == null, onFrame = { dt -> react(); view.step(dt, run) }) { run.step(1f / Glide.HZ) }
    // The bird hovers on the spot until the first tap.
    LaunchedEffect(run, clock.waiting) { if (clock.waiting) clock.still { dt -> view.time += dt; view.dust.step(dt); true } }

    fun flap() { if (finished) return; clock.go(); run.flap(); react() }
    val land = GlideLands[Glide.land(run.start, passed)]
    ArcadeTable(
        top = { m, wide -> if (endless) GoalCard(m, if (wide) "Gates" else "Gates  ·  Best ${max(best, passed)}", "$passed", if (best > 0) passed / best.toFloat() else null, "$berries", "berries")
            else GoalCard(m, if (wide) "Level $level  ·  gate" else "Level $level  ·  ${land.name}", if (wide) "${min(passed + 1, run.total)} of ${run.total}" else "Gate ${min(passed + 1, run.total)} of ${run.total}", run.progress, "$berries", "berries") },
        tools = { m, wide -> ToolGrid(m, wide,
            { ToolTile(it, Icons.Rounded.Replay, "Start again", ready = !finished) { store.playTap(); load(if (endless) Glide.new(1, true, Random.nextInt(1, 1_000_000)) else Glide.new(level, false, 0)) } },
            { ToolTile(it, Icons.Rounded.Speed, "Slower", active = own.slow, ready = !finished) { store.playTap(); keep(own.copy(slow = !own.slow)) } },
            { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !finished) }) }
    ) { wide ->
        val shape = RoundedCornerShape(28.dp)
        Box(Modifier.fillMaxSize().clip(shape).border(3.dp, Look.Cream, shape)
            .arcadeKeys { k, d -> if (k == Key.Spacebar || k in UpKeys || k == Key.Enter) { if (d) flap(); true } else false }
            .semantics { contentDescription = "A little bird flying on by itself. Tap to flap and glide through the gaps between the pillars" }
            .pointerInput(session) { awaitEachGesture { val d = awaitFirstDown(); d.consume(); flap() } }
        ) {
            Canvas(Modifier.fillMaxSize()) { clock.frame; drawGlideWorld(run, view, clock, dark, wide) }
            StartCard(clock, "Tap to fly", "Each tap is one soft flap", show = !finished, at = BiasAlignment(0f, .55f))
        }
        Box(Modifier.align(Alignment.TopCenter).padding(top = 56.dp)) { Cheer(cheer) }
    }
}

// ==================== DRAWING ====================

private fun DrawScope.drawGlideWorld(r: GlideRun, v: GlideView, clock: GameClock, dark: Boolean, wide: Boolean) {
    val u = size.height / Glide.H; val k = if (clock.waiting) 1f else clock.blend
    val bx = r.px + (r.x - r.px) * k; val hover = if (clock.waiting && !r.done && r.down < 0f) sin(v.time * 3.2f) * .25f else 0f; val by = r.py + (r.y - r.py) * k + hover
    val eye = size.width * (if (wide) .28f else .30f); val cam = bx
    fun sx(x: Float) = eye + (x - cam) * u
    val land = GlideLands[Glide.land(r.start, r.passed)]; val t = v.time
    drawGlideBack(land, dark, cam * u, u, t, v.path)
    // The nest at the end of a level.
    if (!r.start.endless) { val nx = sx(r.nestX); if (nx < size.width + u * 6) drawGlideNest(Offset(nx, r.nestY * u), u, land, dark, t, v.path) }
    for (i in r.passed - 2..r.passed + (size.width / u / 5f).toInt() + 2) {
        val g = r.gate(i) ?: continue; val x = sx(g.x); if (x > size.width + u || x + Glide.W * u < -u * 2) continue
        drawGlidePillar(x, Glide.W * u, 0f, g.top * u, true, land, dark, u, t, g.i, v.path)
        drawGlidePillar(x, Glide.W * u, g.bottom * u, Glide.GROUND * u, false, land, dark, u, t, g.i, v.path)
        if (g.flag) drawGlideFlag(Offset(x + Glide.W * u * .72f, g.bottom * u - u * .55f), u, g.i < r.flag, t, v.path)
        val b = g.berry; if (b != null && g.i >= r.eaten) drawGlideBerry(Offset(sx(Glide.berryX(g, r.gate(g.i - 1))), (b + sin(t * 2.6f + g.i) * .12f) * u), u, land, t)
    }
    drawGlideGround(land, dark, cam * u, u, t)
    // A soft shadow on the grass under the bird.
    val high = ((Glide.GROUND - by) / Glide.GROUND).coerceIn(0f, 1f); val shadowX = if (r.done) sx(r.nestX) else eye
    if (!r.done) drawOval(Color.Black, Offset(shadowX - u * (.55f - .25f * high), Glide.GROUND * u + u * .05f), Size(u * (1.1f - .5f * high), u * .26f), alpha = .22f * (1f - high * .7f))
    // The bird, flying, tumbling or settling in its nest.
    val home = easeIn(v.home, 0f, 1f); val c = if (r.done) Offset(lerpF(eye, sx(r.nestX), home), lerpF(by, r.nestY - .55f, home) * u) else Offset(eye, by * u)
    val angle = if (r.down >= 0f) r.down * 520f else if (r.done) (1f - home) * 10f else (r.vy * 5.2f).coerceIn(-22f, 48f)
    val beat = if (clock.waiting && !r.done) (sin(t * 9f) + 1f) / 2f else if (r.since < .32f) .5f + .5f * cos(r.since / .32f * 6.283f * 1.5f) else if (r.done) (if (home < 1f) (sin(t * 14f) + 1f) / 2f else .15f) else .62f + .06f * sin(t * 3f)
    val mood = if (r.down >= 0f) 2 else if (v.eat < .35f || r.done) 1 else 0
    drawGlideBird(c, Glide.R * u, angle, beat, mood, (t % 3.3f) > 3.15f, v.path)
    if (v.eat < .3f) { val q = v.eat / .3f; drawCircle(Color.White, u * (.4f + 1.2f * q), c + Offset(u * .4f, 0f), style = Stroke(u * .08f * (1 - q)), alpha = .8f * (1 - q)) }
    v.dust.each { m -> val o = Offset(sx(m.x), m.y * u); when (m.kind) {
        1 -> rotate(m.turn, o) { drawOval(m.color, o - Offset(m.r * u, m.r * u * .38f), Size(m.r * 2 * u, m.r * u * .76f), alpha = 1f - m.k); drawLine(lerp(m.color, Color.Black, .25f), o - Offset(m.r * u, 0f), o + Offset(m.r * u * .9f, 0f), u * .02f, alpha = 1f - m.k) }
        2 -> glideStar(o, m.r * u * (1.2f - .4f * m.k), m.turn, m.color, 1f - m.k, v.path2)
        else -> drawCircle(m.color, m.r * u, o, alpha = 1f - m.k) } }
    if (dark) for (i in 0 until 9) { val fx = (scatter(i, 81) * size.width + t * u * (.2f + .3f * scatter(i, 82)) - cam * u * .6f).mod(size.width + u) - u * .5f; val fy = size.height * (.62f + .28f * scatter(i, 83)) + sin(t * (1f + scatter(i, 84)) + i) * u * .5f; val a = .5f + .5f * sin(t * 2.3f + i * 1.7f)
        drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFF59A).copy(alpha = .55f * a), Color.Transparent), Offset(fx, fy), u * .5f), u * .5f, Offset(fx, fy)); drawCircle(Color(0xFFFFFBD0), u * .06f, Offset(fx, fy), alpha = a) }
    if (v.flash > 0f) drawRect(Color.White, alpha = v.flash * .25f)
}

private fun lerpF(a: Float, b: Float, k: Float) = a + (b - a) * k

private fun DrawScope.glideStar(c: Offset, r: Float, turn: Float, color: Color, alpha: Float, p: Path) {
    p.rewind(); for (i in 0 until 8) { val a = (turn + i * 45f) * .01745f; val d = if (i % 2 == 0) r else r * .42f; val q = c + Offset(cos(a) * d, sin(a) * d); if (i == 0) p.moveTo(q.x, q.y) else p.lineTo(q.x, q.y) }; p.close(); drawPath(p, color, alpha = alpha.coerceIn(0f, 1f))
}

/** Sky, sun or moon, clouds, far hills and near hills with trees, all sliding slower the further they are. */
private fun DrawScope.drawGlideBack(land: GlideLand, dark: Boolean, cam: Float, u: Float, t: Float, path: Path) {
    val w = size.width; val h = size.height; val ground = Glide.GROUND * u
    drawRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF0F1236), Color(0xFF2B2C66), lerp(land.skyTop, Color(0xFF3A3577), .72f)) else listOf(land.skyTop, lerp(land.skyTop, land.skyLow, .55f), land.skyLow), 0f, ground))
    if (dark) {
        for (i in 0 until 46) { val sx = (scatter(i, 3) * w * 1.3f - cam * .02f).mod(w); val sy = scatter(i, 4) * h * .55f; val a = .35f + .65f * (.5f + .5f * sin(t * (1.2f + scatter(i, 5) * 2f) + i)); drawCircle(Color.White, u * (.03f + .05f * scatter(i, 6)), Offset(sx, sy), alpha = a * .8f) }
        val m = Offset(w * .78f, h * .13f); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFF4D0).copy(alpha = .35f), Color.Transparent), m, u * 3f), u * 3f, m); drawCircle(Color(0xFFFFF4D6), u * 1.05f, m); drawCircle(Color(0xFFE9DDB8), u * .22f, m + Offset(-u * .3f, u * .18f)); drawCircle(Color(0xFFE9DDB8), u * .14f, m + Offset(u * .35f, -u * .3f))
    } else { val s = Offset(w * .8f, h * .12f); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFFBE0).copy(alpha = .8f), Color(0xFFFFF2B0).copy(alpha = .25f), Color.Transparent), s, u * 3.6f), u * 3.6f, s); drawCircle(Color(0xFFFFFBEA), u * 1.1f, s) }
    for (i in -1..4) { val gap = w * .62f + u * 4f; val x = (i * gap + scatter(i.mod(7), 9) * u * 3f - (cam * .06f + t * u * .25f)).mod(gap * 5f) - gap * .6f; val y = h * (.10f + .22f * scatter(i.mod(7), 10)); drawPuffCloud(Offset(x, y), u * (.8f + .5f * scatter(i.mod(7), 11)), if (dark) Color(0xFF6B6AA8).copy(alpha = .55f) else Color.White.copy(alpha = .92f)) }
    drawRidge(cam * .12f, ground - u * 2.6f, u * 4.4f, land.at(land.far, dark, .62f), land.at(lerp(land.far, land.skyLow, .5f), dark, .62f), path) { p -> val x = p / u; .55f + .30f * sin(x * .31f) + .15f * sin(x * .83f + 1.3f) }
    val hillBase = ground - u * .6f; val tall = u * 2.6f; fun hill(p: Float): Float { val x = p / u; return .5f + .32f * sin(x * .42f + 2f) + .18f * sin(x * 1.1f) }
    drawRidge(cam * .32f, hillBase, tall, land.at(land.hill, dark), land.at(land.near, dark), path, 40) { hill(it) }
    // Trees along the near hills.
    val slide = cam * .32f; val step = u * 3.4f; val first = kotlin.math.floor(slide / step).toInt()
    for (n in first - 1..first + (w / step).toInt() + 2) { if (scatter(n, 21) < .35f) continue; val x = n * step + scatter(n, 22) * step * .6f - slide; val y = hillBase - tall * hill(x + slide) + u * .15f; val s = u * (.75f + .45f * scatter(n, 23)); drawGlideTree(Offset(x, y), s, land, dark, t + n, n) }
}

private fun DrawScope.drawGlideTree(base: Offset, s: Float, land: GlideLand, dark: Boolean, t: Float, seed: Int = 0) {
    val leaf = land.at(land.leaf, dark); val trunk = land.at(Color(0xFF8A5A3A), dark)
    drawRoundRect(trunk, base - Offset(s * .09f, s * 1.0f), Size(s * .18f, s * 1.05f), CornerRadius(s * .05f))
    if (land.pine) { for (j in 0..2) { val y = base.y - s * (.6f + .55f * j); val wd = s * (1.0f - .25f * j); val p = Path(); p.moveTo(base.x, y - s * .75f); p.lineTo(base.x + wd * .6f, y); p.lineTo(base.x - wd * .6f, y); p.close(); drawPath(p, Brush.horizontalGradient(listOf(lerp(leaf, Color.White, .2f), lerp(leaf, Color.Black, .25f)), base.x - wd * .6f, base.x + wd * .6f)); drawPath(Path().apply { moveTo(base.x, y - s * .75f); lineTo(base.x + wd * .25f, y - s * .42f); lineTo(base.x - wd * .3f, y - s * .38f); close() }, land.at(Color.White, dark), alpha = .9f) }; return }
    val sway = sin(t * .8f) * s * .03f; val c = base - Offset(-sway, s * 1.35f)
    for ((dx, dy, rr) in listOf(Triple(-.38f, .18f, .5f), Triple(.38f, .16f, .52f), Triple(0f, -.18f, .66f))) { val o = c + Offset(dx * s, dy * s); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(lerp(leaf, Color.White, .28f), leaf, lerp(leaf, Color.Black, .28f)), o - Offset(s * .2f, s * .25f), s * rr * 1.5f), s * rr, o) }
    if (land.name == "Blossom" || land.name == "Meadow") for (j in 0..3) drawCircle(land.at(if (land.name == "Meadow") Color(0xFFE8305A) else Color.White, dark), s * .07f, c + Offset((scatter(j + seed * 5, 31) - .5f) * s * .9f, (scatter(j + seed * 5, 32) - .6f) * s * .7f), alpha = .9f)
}

/** A stone pillar: layered rock lit from the left, a grassy, blossomy, leafy or snowy top, vines hanging under the ones from above. */
private fun DrawScope.drawGlidePillar(x: Float, w: Float, top: Float, bottom: Float, hanging: Boolean, land: GlideLand, dark: Boolean, u: Float, t: Float, seed: Int, path: Path) {
    if (bottom - top < 1f) return
    val stone = land.at(land.stone, dark, .5f); val deep = land.at(land.stoneDark, dark, .5f); val cap = land.at(land.cap, dark, .45f); val capDeep = land.at(land.capDark, dark, .45f)
    val r = CornerRadius(w * .16f)
    drawRoundRect(Color.Black, Offset(x + w * .05f, top), Size(w, bottom - top), r, alpha = .08f)
    drawRoundRect(Brush.horizontalGradient(listOf(lerp(stone, Color.White, .3f), stone, lerp(stone, deep, .55f), deep), x, x + w), Offset(x, top), Size(w, bottom - top), r)
    // Layers in the rock.
    val gap = u * 1.15f; var y = if (hanging) bottom - u * 1.3f else top + u * 1.4f
    while (if (hanging) y > top + u * .3f else y < bottom - u * .2f) { path.rewind(); path.moveTo(x + w * .06f, y); path.cubicTo(x + w * .35f, y + u * .14f * (scatter(seed, (y / u).toInt()) - .5f), x + w * .65f, y - u * .1f, x + w * .94f, y + u * .05f); drawPath(path, deep, style = Stroke(u * .07f, cap = StrokeCap.Round), alpha = .35f); drawPath(path, Color.White, style = Stroke(u * .03f), alpha = .14f); y += if (hanging) -gap else gap }
    for (j in 0..2) { val py = top + (bottom - top) * scatter(seed * 3 + j, 41); if (py > top + u && py < bottom - u) drawOval(deep, Offset(x + w * (.2f + .55f * scatter(seed * 3 + j, 42)), py), Size(w * .14f, u * .09f), alpha = .35f) }
    drawRect(Color.White, Offset(x + w * .08f, top + u * .2f), Size(w * .06f, bottom - top - u * .4f), alpha = .22f)
    // The cap.
    val ch = u * .72f; val cy = if (hanging) bottom - ch * .55f else top - ch * .45f; val cx = x - w * .12f; val cw = w * 1.24f
    drawRoundRect(Color.Black, Offset(cx + u * .1f, cy + ch * .2f), Size(cw, ch), CornerRadius(ch * .5f), alpha = .18f)
    drawRoundRect(Brush.verticalGradient(listOf(lerp(cap, Color.White, .3f), cap, capDeep), cy, cy + ch), Offset(cx, cy), Size(cw, ch), CornerRadius(ch * .5f))
    drawRoundRect(Color.White, Offset(cx + ch * .4f, cy + ch * .13f), Size(cw - ch * .8f, ch * .2f), CornerRadius(ch * .1f), alpha = .35f)
    if (!hanging) {
        // Tufts on top, and a flower now and then.
        for (j in 0..6) { val gx = cx + cw * (.08f + .14f * j); val hgt = u * (.18f + .16f * scatter(seed * 7 + j, 43)); path.rewind(); path.moveTo(gx - u * .08f, cy + ch * .2f); path.quadraticTo(gx + sin(t * 1.6f + j) * u * .05f, cy - hgt, gx + u * .1f, cy + ch * .2f); drawPath(path, if (land.pine) land.at(Color.White, dark) else cap) }
        if (scatter(seed, 44) > .4f && !land.pine) { val fx = cx + cw * (.25f + .5f * scatter(seed, 45)); val fy = cy - u * .08f; for (j in 0 until 5) { val a = j * 1.2566f + t * .2f; drawCircle(land.at(land.bloom, dark, .35f), u * .1f, Offset(fx + cos(a) * u * .12f, fy + sin(a) * u * .12f)) }; drawCircle(land.at(Color(0xFFFFD34A), dark, .35f), u * .07f, Offset(fx, fy)) }
        if (land.pine) for (j in 0..2) drawOval(land.at(Color.White, dark, .35f), Offset(cx + cw * (.15f + .3f * j), cy + ch * .65f), Size(u * .2f, u * .34f))
    } else {
        // Vines swaying under it.
        for (j in 0..1) { val vx = x + w * (.25f + .5f * j); val long = u * (1.0f + 1.1f * scatter(seed * 5 + j, 46)); val sway = sin(t * 1.3f + j + seed) * u * .14f
            path.rewind(); path.moveTo(vx, cy + ch * .8f); path.quadraticTo(vx + sway, cy + ch + long * .5f, vx + sway * 1.6f, cy + ch + long); drawPath(path, land.at(land.leaf, dark), style = Stroke(u * .07f, cap = StrokeCap.Round))
            for (q in 1..3) { val k = q / 3.4f; val lp = Offset(vx + sway * 1.6f * k * k, cy + ch + long * k); drawOval(land.at(if (land.pine) Color(0xFFDDE8F5) else land.leaf, dark), lp - Offset(if (q % 2 == 0) 0f else u * .22f, u * .07f), Size(u * .22f, u * .14f)) } }
    }
}

private fun DrawScope.drawGlideFlag(foot: Offset, u: Float, up: Boolean, t: Float, path: Path) {
    val top = foot - Offset(0f, u * 1.6f); drawLine(Color(0xFF6B4A33), foot, top, u * .09f, StrokeCap.Round); drawCircle(Color(0xFFFFD84A), u * .1f, top)
    val c = if (up) Color(0xFFFFC43A) else Color(0xFFFF6B8A); path.rewind(); path.moveTo(top.x, top.y + u * .08f)
    val wav = sin(t * 5f) * u * .1f; path.quadraticTo(top.x + u * .5f, top.y + u * .02f + wav, top.x + u * .95f, top.y + u * .32f + wav); path.quadraticTo(top.x + u * .5f, top.y + u * .48f - wav, top.x, top.y + u * .66f); path.close()
    drawPath(path, Brush.verticalGradient(listOf(lerp(c, Color.White, .3f), lerp(c, Color.Black, .15f)), top.y, top.y + u * .66f))
    if (up) glideStar(top + Offset(u * .42f, u * .32f), u * .17f, t * 40f, Color.White, .9f, Path())
}

private fun DrawScope.drawGlideBerry(c: Offset, u: Float, land: GlideLand, t: Float) {
    val glow = .5f + .5f * sin(t * 3f); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFE2EC).copy(alpha = .55f * glow), Color.Transparent), c, u * .9f), u * .9f, c)
    drawLine(Color(0xFF5A7A2E), c + Offset(0f, -u * .1f), c + Offset(u * .05f, -u * .5f), u * .05f, StrokeCap.Round); drawOval(Color(0xFF6DB04E), c + Offset(u * .03f, -u * .56f), Size(u * .32f, u * .16f))
    for ((dx, dy) in listOf(-.17f to .06f, .17f to .06f, 0f to -.12f)) { val o = c + Offset(dx * u, dy * u); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFF8FAE), Color(0xFFE02350), Color(0xFF8E0F33)), o - Offset(u * .07f, u * .08f), u * .26f), u * .19f, o); drawCircle(Color.White, u * .05f, o - Offset(u * .06f, u * .07f), alpha = .85f) }
}

private fun DrawScope.drawGlideGround(land: GlideLand, dark: Boolean, cam: Float, u: Float, t: Float) {
    val g = Glide.GROUND * u; val w = size.width; val grass = land.at(if (land.pine) Color(0xFFF3F7FC) else land.cap, dark, .5f); val soil = land.at(if (land.pine) Color(0xFF9FB0C8) else Color(0xFFB7845A), dark, .5f)
    drawRect(Brush.verticalGradient(listOf(soil, lerp(soil, Color.Black, .3f)), g, size.height), Offset(0f, g), Size(w, size.height - g))
    val step = u * .9f; val off = cam.mod(step * 2f)
    var x = -off; var n = 0; while (x < w + step) { drawLine(lerp(soil, Color.Black, .14f), Offset(x, g + u * .5f), Offset(x + u * .5f, size.height), u * .22f, alpha = .5f); x += step; n++ }
    val p = Path(); p.moveTo(0f, g + u * .38f); val bump = u * .9f; val bOff = cam.mod(bump); var bx = -bOff; p.lineTo(bx, g + u * .38f); while (bx < w + bump) { p.quadraticTo(bx + bump / 2, g + u * .62f, bx + bump, g + u * .38f); bx += bump }; p.lineTo(w, g - u * .1f); p.lineTo(0f, g - u * .1f); p.close()
    drawPath(p, Brush.verticalGradient(listOf(lerp(grass, Color.White, .25f), grass, lerp(grass, Color.Black, .2f)), g - u * .1f, g + u * .6f))
    val tuft = u * 1.7f; val tOff = cam.mod(tuft); var tx = -tOff; var i = kotlin.math.floor(cam / tuft).toInt()
    while (tx < w + tuft) { val hh = u * (.2f + .2f * scatter(i, 51)); val sw = sin(t * 1.8f + i) * u * .05f; for (j in -1..1) drawLine(lerp(grass, Color.Black, .1f), Offset(tx + j * u * .1f, g), Offset(tx + j * u * .16f + sw, g - hh), u * .06f, StrokeCap.Round); if (scatter(i, 52) > .7f && !land.pine) drawCircle(land.at(land.bloom, dark, .35f), u * .09f, Offset(tx + u * .3f, g - u * .12f)); tx += tuft; i++ }
    drawLine(Color.White, Offset(0f, g - u * .08f), Offset(w, g - u * .08f), u * .04f, alpha = .25f)
}

private fun DrawScope.drawGlideNest(c: Offset, u: Float, land: GlideLand, dark: Boolean, t: Float, path: Path) {
    val ground = Glide.GROUND * u; val bark = land.at(Color(0xFF8A5A3A), dark, .5f)
    drawRoundRect(Brush.horizontalGradient(listOf(lerp(bark, Color.White, .2f), bark, lerp(bark, Color.Black, .35f)), c.x - u * .55f, c.x + u * .55f), Offset(c.x - u * .55f, c.y + u * .2f), Size(u * 1.1f, ground - c.y), CornerRadius(u * .3f))
    for (s in listOf(-1f, 1f)) { path.rewind(); path.moveTo(c.x, c.y + u * 1.4f); path.quadraticTo(c.x + s * u * 1.0f, c.y + u * .9f, c.x + s * u * 1.8f, c.y + u * .2f); drawPath(path, bark, style = Stroke(u * .22f, cap = StrokeCap.Round)); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(lerp(land.at(land.leaf, dark), Color.White, .25f), land.at(land.leaf, dark)), c + Offset(s * u * 1.9f - u * .2f, -u * .1f), u * 1.1f), u * .85f, c + Offset(s * u * 1.9f, 0f)) }
    drawOval(Color.Black, Offset(c.x - u * 1.25f, c.y + u * .05f), Size(u * 2.5f, u * .7f), alpha = .2f)
    drawOval(Brush.verticalGradient(listOf(Color(0xFFC79A5E), Color(0xFF7C5230)), c.y - u * .3f, c.y + u * .45f), Offset(c.x - u * 1.2f, c.y - u * .3f), Size(u * 2.4f, u * .75f))
    for (j in 0..8) { val a = c.x - u * 1.1f + j * u * .27f; drawLine(Color(0xFFE6C38C), Offset(a, c.y - u * .2f), Offset(a + u * .35f, c.y + u * .3f), u * .05f, StrokeCap.Round, alpha = .7f); drawLine(Color(0xFF5E3C20), Offset(a + u * .3f, c.y - u * .22f), Offset(a, c.y + u * .32f), u * .04f, StrokeCap.Round, alpha = .6f) }
    drawOval(Color(0xFF5E3C20), Offset(c.x - u * .95f, c.y - u * .32f), Size(u * 1.9f, u * .3f))
    drawOval(Color(0xFFDDEEFF), Offset(c.x + u * .35f, c.y - u * .5f), Size(u * .36f, u * .44f))
}

/** The bird: round and soft, lit from the upper left. [beat] 0 wing down, 1 wing up. mood: 0 calm, 1 happy, 2 dizzy. */
internal fun DrawScope.drawGlideBird(c: Offset, r: Float, angle: Float, beat: Float, mood: Int, blink: Boolean, path: Path) = rotate(angle, c) {
    val body = Color(0xFFFF8A5B); val deep = Color(0xFFD9502F)
    // Tail feathers.
    for (j in -1..1) rotate(170f + j * 18f, c) { drawOval(Brush.horizontalGradient(listOf(Color(0xFFE2603B), Color(0xFFB8402A)), c.x + r * .6f, c.x + r * 1.4f), Offset(c.x + r * .55f, c.y - r * .17f), Size(r * .85f, r * .34f)) }
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFC7A1), body, deep), c - Offset(r * .35f, r * .4f), r * 1.5f), r, c)
    drawOval(Brush.verticalGradient(listOf(Color(0xFFFFF4E0), Color(0xFFFFDDB4)), c.y, c.y + r), Offset(c.x - r * .62f, c.y - r * .05f), Size(r * 1.15f, r * .95f))
    // Head tuft.
    for (j in 0..1) rotate(-80f - j * 25f, c) { drawOval(Color(0xFFE9643F), Offset(c.x + r * .82f, c.y - r * .1f), Size(r * .5f, r * .2f)) }
    // Eye.
    val e = c + Offset(r * .38f, -r * .22f)
    when { mood == 2 -> for (s in listOf(-1f, 1f)) drawLine(Color(0xFF3A1A20), e + Offset(-r * .14f, -r * .14f * s), e + Offset(r * .14f, r * .14f * s), r * .09f, StrokeCap.Round)
        blink -> drawLine(Color(0xFF3A1A20), e - Offset(r * .15f, 0f), e + Offset(r * .15f, 0f), r * .08f, StrokeCap.Round)
        mood == 1 -> drawArc(Color(0xFF3A1A20), 200f, 140f, false, e - Offset(r * .17f, r * .06f), Size(r * .34f, r * .26f), style = Stroke(r * .09f, cap = StrokeCap.Round))
        else -> { drawCircle(Color.White, r * .25f, e); drawCircle(Color(0xFF2B1620), r * .15f, e + Offset(r * .05f, r * .02f)); drawCircle(Color.White, r * .055f, e + Offset(0f, -r * .05f)) } }
    drawOval(Color(0xFFFF6F7F), Offset(c.x + r * .12f, c.y + r * .08f), Size(r * .3f, r * .17f), alpha = .6f)
    // Beak.
    path.rewind(); path.moveTo(c.x + r * .78f, c.y - r * .12f); path.lineTo(c.x + r * 1.32f, c.y + r * .02f); path.lineTo(c.x + r * .78f, c.y + r * .2f); path.close(); drawPath(path, Brush.verticalGradient(listOf(Color(0xFFFFD45C), Color(0xFFF29A1E)), c.y - r * .12f, c.y + r * .2f))
    drawLine(Color(0xFFB8641A), Offset(c.x + r * .8f, c.y + r * .04f), Offset(c.x + r * 1.25f, c.y + r * .03f), r * .04f)
    // Wing, from up to down.
    val wa = -55f + 95f * (1f - beat)
    rotate(wa, c + Offset(-r * .15f, -r * .05f)) {
        val o = c + Offset(-r * .15f, -r * .05f); path.rewind(); path.moveTo(o.x, o.y); path.cubicTo(o.x - r * .3f, o.y - r * .55f, o.x - r * 1.15f, o.y - r * .45f, o.x - r * 1.25f, o.y - r * .05f); path.cubicTo(o.x - r * .95f, o.y + r * .12f, o.x - r * .4f, o.y + r * .25f, o.x, o.y); path.close()
        drawPath(path, Brush.verticalGradient(listOf(Color(0xFFFFA77A), Color(0xFFD9502F)), o.y - r * .5f, o.y + r * .25f)); drawPath(path, Color(0xFFA83A22), style = Stroke(r * .05f), alpha = .5f)
        for (j in 1..2) drawLine(Color(0xFFB8402A), Offset(o.x - r * (.35f + .28f * j), o.y - r * .2f), Offset(o.x - r * (.5f + .3f * j), o.y + r * .08f), r * .04f, StrokeCap.Round, alpha = .6f)
    }
    drawCircle(Color.White, r * .16f, c - Offset(r * .42f, r * .5f), alpha = .45f)
}

// ==================== COVER AND GUIDE ====================

internal val GlideBirdCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    val w = size.width; val h = size.height; val u = min(w * .86f, h * .86f) / 6.2f; val path = Path(); val land = GlideLands[0]; val top = h * .07f; val bottom = h * .93f; val cx = w / 2
    drawGlidePillar(cx + u * 1.9f, u * 1.5f, top, h * .30f, true, land, false, u, 0f, 3, path); drawGlidePillar(cx + u * 1.9f, u * 1.5f, h * .70f, bottom, false, land, false, u, .5f, 4, path)
    drawGlidePillar(cx - u * 3.4f, u * 1.5f, top, h * .18f, true, land, false, u, 0f, 5, path); drawGlidePillar(cx - u * 3.4f, u * 1.5f, h * .60f, bottom, false, land, false, u, 0f, 6, path)
    drawGlideBerry(Offset(cx + u * .9f, h * .44f), u * 1.1f, land, 1f)
    for (i in 1..4) drawCircle(Color.White, u * (.18f - .03f * i), Offset(cx - u * (.6f + .55f * i), h * (.52f + .025f * i * i)), alpha = .55f - .1f * i)
    drawGlideBird(Offset(cx - u * .25f, h * .48f), u * .95f, -14f, 1f, 1, false, path)
}

private fun DrawScope.glideDemo(t: Float, land: Int = 0, scroll: Float = 0f): Float { val u = size.height / Glide.H; drawGlideBack(GlideLands[land], Look.dark, scroll * u, u, t, Path()); return u }

internal val GlideBirdGuide = arcadeGuide(
    GuidePage("Tap to flap", "Each tap gives one soft flap. Let go and the bird glides gently down.", 3f) { t, _ ->
        val u = glideDemo(t, 0, t * 2f); drawGlideGround(GlideLands[0], Look.dark, t * 2f * u, u, t); val q = (t % 1.5f); val y = 8.5f - 3.2f * (q * (1.5f - q) / .5625f) * .9f; drawGlideBird(Offset(size.width * .4f, y * u), Glide.R * u * 1.3f, if (q < .6f) -18f else 18f, if (q < .3f) (q / .3f) else .6f, 0, false, Path())
        drawFinger(Offset(size.width * .72f, size.height * .7f), size.width * .16f, 1f, q < .25f)
    },
    GuidePage("Glide through the gaps", "Fly between the pillars. Every gate passed plays a note, and berries are a treat.", 3.4f) { t, _ ->
        val s = t * 3.2f; val u = glideDemo(t, 1, s); val land = GlideLands[1]; val path = Path(); fun sx(x: Float) = size.width * .3f + (x - s) * u
        for ((gx, mid) in listOf(5.5f to 7.4f, 12.5f to 6.2f)) { drawGlidePillar(sx(gx), Glide.W * u, 0f, (mid - 2.9f) * u, true, land, Look.dark, u, t, gx.toInt(), path); drawGlidePillar(sx(gx), Glide.W * u, (mid + 2.9f) * u, Glide.GROUND * u, false, land, Look.dark, u, t, gx.toInt() + 1, path) }
        if (s < 9.2f) drawGlideBerry(Offset(sx(9.4f), 6.9f * u), u, land, t); drawGlideGround(land, Look.dark, s * u, u, t)
        val y = 7.6f + sin(t * 4f) * .5f - (s / 10f); drawGlideBird(Offset(size.width * .3f, y * u), Glide.R * u, sin(t * 4f) * 14f, (sin(t * 8f) + 1) / 2, if (s in 9.2f..10.5f) 1 else 0, false, path)
    },
    GuidePage("Flags keep your place", "A bump is no trouble: the bird starts again from the last flag it passed.", 3.2f) { t, _ ->
        val u = glideDemo(t, 2, 4f); val land = GlideLands[2]; val path = Path(); val fx = size.width * .2f; drawGlidePillar(fx - u, Glide.W * u, 9.6f * u, Glide.GROUND * u, false, land, Look.dark, u, t, 3, path); drawGlideFlag(Offset(fx + u * .5f, 9.0f * u), u, true, t, path)
        drawGlidePillar(size.width * .72f, Glide.W * u, 0f, 6.2f * u, true, land, Look.dark, u, t, 4, path); drawGlidePillar(size.width * .72f, Glide.W * u, 11.2f * u, Glide.GROUND * u, false, land, Look.dark, u, t, 5, path); drawGlideGround(land, Look.dark, 4f * u, u, t)
        if (t < 1.4f) drawGlideBird(Offset(lerpF(fx + u * 2f, size.width * .72f - u * .6f, t / 1.4f), lerpF(7.5f, 4.6f, t / 1.4f) * u), Glide.R * u, -10f, (sin(t * 10f) + 1) / 2, 0, false, path)
        else if (t < 2.1f) { val k = (t - 1.4f) / .7f; drawGlideBird(Offset(size.width * .72f - u * .7f, (4.6f + k * 7f) * u), Glide.R * u, k * 600f, .5f, 2, false, path) }
        else drawGlideBird(Offset(fx + u * 2f, (7.5f + sin(t * 3f) * .2f) * u), Glide.R * u, 0f, (sin(t * 9f) + 1) / 2, 1, false, path)
    },
    GuidePage("Fly home to the nest", "Each level ends at a nest. In Endless the gates go on for ever: how far can you glide?", 3f) { t, _ ->
        val u = glideDemo(t, 3, 2f); val land = GlideLands[3]; drawGlideGround(land, Look.dark, 2f * u, u, t); val nest = Offset(size.width * .66f, 8.6f * u); drawGlideNest(nest, u, land, Look.dark, t, Path())
        val k = easeIn(t, .2f, 1.8f); drawGlideBird(Offset(lerpF(size.width * .15f, nest.x, k), lerpF(5f, 8.05f, k) * u), Glide.R * u, (1 - k) * 10f, if (k < 1f) (sin(t * 12f) + 1) / 2 else .15f, if (k >= 1f) 1 else 0, false, Path())
    }
)
