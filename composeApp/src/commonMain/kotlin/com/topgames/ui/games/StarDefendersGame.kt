package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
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
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import kotlinx.serialization.Serializable
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private const val DEF_OWN = "star_defenders__own"
@Serializable private data class DefOwn(val slow: Boolean = false)

/**
 * The three kinds of invader, two poses each, drawn as little blocks: X body, O eye.
 * 0 the blobling (bottom rows), 1 the crabbit with long ears, 2 the blinker with one big eye (top row).
 */
private val DefSprites = listOf(
    listOf(listOf("..XXXX..", ".XXXXXX.", "XOOXXOOX", "XXXXXXXX", "..X..X..", ".X....X."), listOf("..XXXX..", ".XXXXXX.", "XOOXXOOX", "XXXXXXXX", ".X.XX.X.", "X......X")),
    listOf(listOf(".X....X.", ".X....X.", "..XXXX..", ".XOXXOX.", "XXXXXXXX", "X.X..X.X"), listOf("X......X", ".X....X.", "..XXXX..", ".XOXXOX.", "XXXXXXXX", ".X.XX.X.")),
    listOf(listOf("..XXXX..", ".XXXXXX.", "XXOOOOXX", "XXOOOOXX", ".XXXXXX.", "X.X..X.X"), listOf("..XXXX..", ".XXXXXX.", "XXOOOOXX", "XXOOOOXX", ".XXXXXX.", ".X.XX.X."))
)
private val DefKindTint = listOf(Color(0xFF8BE04A), Color(0xFF3FD3E0), Color(0xFFFF5FB8))
private val DefKindDeep = listOf(Color(0xFF3E8A1E), Color(0xFF1A7C9A), Color(0xFFB02A78))
private class DefSprite(val body: Path, val eyes: Path)
private val DefPaths: List<List<DefSprite>> by lazy { DefSprites.map { poses -> poses.map { rows ->
    val b = Path(); val e = Path()
    for ((j, line) in rows.withIndex()) for ((i, ch) in line.withIndex()) { val r = RoundRect(Rect(i + .04f, j + .04f, i + .96f, j + .96f), CornerRadius(.28f)); if (ch == 'X') b.addRoundRect(r) else if (ch == 'O') { b.addRoundRect(r); e.addRoundRect(r) } }
    DefSprite(b, e) } } }

private class DefView {
    val motes = Motes(260); var time = 0f; var shake = 0f; var flash = 0f; var keyX = 0; var keyFire = false; var touchFire = false; val shields = Path(); var shieldsAt = -1
    val pops = ArrayList<Triple<Offset, String, Float>>(); var muzzle = 0f
    fun step(dt: Float) { time += dt; muzzle = max(0f, muzzle - dt); motes.step(dt); shake = max(0f, shake - dt * 2.5f); flash = max(0f, flash - dt * 2.5f); for (i in pops.indices) pops[i] = pops[i].copy(third = pops[i].third + dt); pops.removeAll { it.third > 1.1f } }
}

@Composable
internal fun StarDefendersGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { StarDefendersBoard(game, state, store, endless) }
}

@Composable
private fun StarDefendersBoard(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val best = remember(session) { store.statsFor(game).bestScore }
    val saved = rememberSavedGame<DefState>(store, game.id, session) { it.isUsable && it.endless == endless && (endless || it.level == level) }
    var run by remember(session) { mutableStateOf(DefRun(saved ?: Def.new(level, endless, Random.nextInt(1, 1_000_000)))) }
    var own by remember(session) { mutableStateOf(decodeSavedGame(store.loadGameJson(DEF_OWN), DefOwn.serializer()) ?: DefOwn()) }
    val clock = remember(session) { GameClock() }; val view = remember(session) { DefView() }; val ink = rememberTextMeasurer()
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val dark = Look.dark
    var finished by remember(session) { mutableStateOf(false) }; var score by remember(session) { mutableIntStateOf(run.score) }; var left by remember(session) { mutableIntStateOf(run.left) }
    var lives by remember(session) { mutableIntStateOf(run.lives) }; var fails by remember(session) { mutableIntStateOf(run.fails) }; var wave by remember(session) { mutableIntStateOf(run.wave) }
    var cheer by remember(session) { mutableStateOf<String?>(null) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { score; left; lives; fails; run.toState() }
    fun shout(s: String, ms: Long = 1100) { scope.launch { cheer = s; defWait(ms); if (cheer == s) cheer = null } }
    fun keep(o: DefOwn) { own = o; store.saveGameJson(DEF_OWN, session, GameSaveJson.encodeToString(DefOwn.serializer(), o)) }
    fun blocks(x: Float, y: Float, n: Int, colors: List<Color>, power: Float) { val r = view.motes.rng; repeat(n) { val a = r.nextFloat() * 6.283f; val v = power * (.3f + r.nextFloat()); view.motes.add(x, y, cos(a) * v, sin(a) * v - 1f, .05f + .05f * r.nextFloat(), .45f + .4f * r.nextFloat(), colors[r.nextInt(colors.size)], 6f, kind = 1, spin = (r.nextFloat() - .5f) * 500f) } }
    fun load(s: DefState) { run = DefRun(s); score = s.score; left = run.left; lives = s.lives; fails = s.fails; wave = s.wave; finished = false; view.motes.clear(); view.shieldsAt = -1; clock.pause() }

    fun react() {
        for (e in run.events) when (e.event) {
            DefEvent.SHOT -> { store.playClip("def_shot.wav", 0, .22f); view.muzzle = .14f }
            DefEvent.STEP -> store.playClip("def_step.wav", if (e.count == 0) 0 else -3, .22f)
            DefEvent.ALIEN -> { store.playClip("def_pop.wav", listOf(0, 3, 7)[e.kind], .4f); blocks(e.x, e.y, 12, listOf(DefKindTint[e.kind], Color.White, DefKindDeep[e.kind]), 3f); if (view.pops.size < 10) view.pops += Triple(Offset(e.x, e.y), "+${Def.points(e.kind)}", 0f); if (e.count == 1) shout("One left!", 900) }
            DefEvent.SHIELD -> { if (e.kind != 2 || e.y < Def.H - 1f) store.playClip("def_crumble.wav", 0, .2f); blocks(e.x, e.y, 5, listOf(Color(0xFF9DF5D8), Color.White), 1.6f) }
            DefEvent.BOMB -> store.playClip("def_bomb.wav", 0, .14f)
            DefEvent.HIT -> { view.shake = 1f; view.flash = 1f; store.playClip("rock_boom.wav", -2, .65f); haptic.performHapticFeedback(HapticFeedbackType.LongPress); blocks(e.x, e.y, 28, listOf(Color(0xFFFFE08A), Color(0xFFFF8A3C), Color.White), 4f)
                fails = run.fails; lives = run.lives; if (!endless) shout("Hit! Back in a moment", 1200) else if (run.lives > 0) shout(if (run.lives == 1) "Last cannon, careful!" else "${run.lives} cannons left", 1200) }
            DefEvent.LANDED -> shout(if (endless) "They landed!" else "Pushed back up!", 1300)
            DefEvent.UFO -> store.playClip("def_ufo.wav", 0, .3f)
            DefEvent.UFO_DOWN -> { store.playClip("def_ufo_down.wav", 0, .55f); blocks(e.x, e.y, 22, listOf(Color(0xFFFFD84A), Color(0xFFC59BFF), Color.White), 4f); view.pops += Triple(Offset(e.x, e.y), "+${e.count}", 0f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
            DefEvent.UFO_GONE -> {}
            DefEvent.BACK -> {}
            DefEvent.LIFE -> { lives = run.lives; store.playClip("jet_pickup.wav", 2, .5f); shout("An extra cannon!") }
            DefEvent.WAVE -> { wave = run.wave; store.playClip("rock_wave.wav", 0, .45f); shout("Wave ${run.wave}") }
            DefEvent.CLEAR -> if (!endless) { finished = true; view.flash = .5f; store.playEffect(FoleyEffect.SUGAR_SPECIAL); haptic.performHapticFeedback(HapticFeedbackType.LongPress); shout("Invasion stopped!", 1500)
                val s = run.toState(); scope.launch { defWait(1600); store.recordVaultWin(game, s.score, "Wave stopped!", Def.stars(s.fails)) } } else { store.playEffect(FoleyEffect.SUGAR_SPECIAL); shout("Wave cleared!", 1300) }
            DefEvent.OVER -> { finished = true; val p = run.score; store.updateVaultBestScore(game, p); scope.launch { defWait(900); store.recordVaultLoss(game, if (p > best && best > 0) "A new best!" else "Well defended!", "${grouped(p)} points, wave ${run.wave}." + if (best > p) " Your best is ${grouped(best)}." else "") } }
        }
        run.events.clear()
        if (run.score != score) score = run.score; if (run.left != left) left = run.left
    }
    clock.pace = if (own.slow) .78f else 1f
    RunClock(clock, alive = state.activeOutcome == null, onFrame = { dt -> react(); view.step(dt) }, onPause = { view.keyX = 0; view.keyFire = false; view.touchFire = false; run.moving = 0; run.firing = false }) { run.moving = view.keyX; run.firing = view.keyFire || view.touchFire; run.step(1f / clock.hz) }
    LaunchedEffect(run, clock.waiting) { if (clock.waiting) clock.still { dt -> view.time += dt; true } }

    GameTable(ratio = { Def.W / Def.H },
        top = { m, wide -> if (endless) GoalCard(m, if (wide) "Wave $wave" else "Wave $wave  ·  Best ${grouped(max(best, score))}", grouped(score), if (best > 0) min(1f, score / best.toFloat()) else null, "$lives", if (lives == 1) "cannon" else "cannons", low = lives <= 1)
            else GoalCard(m, if (wide) "Level $level" else "Level $level  ·  Stop the wave", "$left to go", 1f - left / run.all.toFloat(), "$fails", if (fails == 1) "hit" else "hits") },
        tools = { m, wide -> ToolGrid(m, wide,
            { ToolTile(it, Icons.Rounded.Replay, "Start again", ready = !finished) { store.playTap(); load(Def.new(level, endless, Random.nextInt(1, 1_000_000))) } },
            { ToolTile(it, Icons.Rounded.Speed, "Slower", active = own.slow, ready = !finished) { store.playTap(); keep(own.copy(slow = !own.slow)) } },
            { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !finished) }) }
    ) { _ ->
        val shape = RoundedCornerShape(24.dp)
        Box(Modifier.fillMaxSize().clip(shape).border(3.dp, Look.Cream, shape)
            .arcadeKeys { k, d -> when (k) { in LeftKeys -> { if (d) clock.go(); view.keyX = if (d) -1 else if (view.keyX < 0) 0 else view.keyX; true }; in RightKeys -> { if (d) clock.go(); view.keyX = if (d) 1 else if (view.keyX > 0) 0 else view.keyX; true }
                Key.Spacebar, Key.Enter, Key.DirectionUp, Key.W -> { if (d) clock.go(); view.keyFire = d; true }; else -> false } }
            .semantics { contentDescription = "Your cannon under a marching formation. Drag to slide it, hold to fire. $left invaders left" }
            .pointerInput(session) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    val unit = size.width / Def.W
                    if (!finished) { clock.go(); view.touchFire = true }
                    var last = down.position
                    try {
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            if (!finished) run.slide((change.position.x - last.x) / unit * 1.15f)
                            last = change.position
                            change.consume()
                        }
                    } finally {
                        view.touchFire = false
                    }
                }
            }
        ) {
            Canvas(Modifier.fillMaxSize().graphicsLayer {}) { val u = size.width / Def.W; drawDefSky(u, dark) }
            Canvas(Modifier.fillMaxSize()) { clock.frame; val u = size.width / Def.W; drawDefScene(run, view, clock, u, ink, dark) }
            StartCard(clock, "Hold to fire", "Drag to slide the cannon", show = !finished, at = BiasAlignment(0f, .15f))
        }
        Box(Modifier.align(Alignment.TopCenter).padding(top = 40.dp)) { Cheer(cheer) }
    }
}

// ==================== DRAWING ====================

/** The sky over a little hill town: a warm sunset by day, a starry night with a big moon after dark. Drawn once. */
private fun DrawScope.drawDefSky(u: Float, dark: Boolean) {
    drawRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF070B24), Color(0xFF1A1450), Color(0xFF3A2266)) else listOf(Color(0xFF3B4FA8), Color(0xFF9A5CB0), Color(0xFFFF9A7A), Color(0xFFFFD39A))))
    if (dark) { for (i in 0 until 80) { val b = scatter(i, 51); drawCircle(Color.White, u * (.015f + .03f * b), Offset(size.width * scatter(i, 52), size.height * .8f * scatter(i, 53)), alpha = .3f + .6f * b) }
        val m = Offset(size.width * .78f, u * 2.6f); drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFFFF4D0).copy(alpha = .35f), Color.Transparent), m, u * 2.4f), u * 2.4f, m); drawCircle(Color(0xFFFFF4D0), u * .8f, m); drawCircle(Color(0xFFE8DDB8), u * .16f, m + Offset(u * .2f, u * .1f)); drawCircle(Color(0xFFE8DDB8), u * .1f, m - Offset(u * .3f, u * .25f)) }
    else { val sun = Offset(size.width * .3f, size.height * .82f); drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFFFF0B0).copy(alpha = .7f), Color.Transparent), sun, u * 4f), u * 4f, sun)
        for (i in 0 until 5) drawPuffCloud(Offset(size.width * scatter(i, 61), size.height * (.12f + .45f * scatter(i, 62))), u * (.35f + .3f * scatter(i, 63)), Color.White.copy(alpha = .35f)) }
    // Far hills, then the little town on the near hill with lit windows.
    val path = Path()
    drawRidge(0f, size.height * .9f, u * 1.3f, if (dark) Color(0xFF2A2058) else Color(0xFFB86A9A), if (dark) Color(0xFF1A143A) else Color(0xFF8A4A80), path) { x -> .5f + .5f * sin(x / (u * 2.3f)) * cos(x / (u * 1.1f)) }
    val ground = size.height * .955f
    for (i in 0 until 14) { val x = size.width * (i + .3f * scatter(i, 71)) / 14f; val w = u * (.5f + .3f * scatter(i, 72)); val h = u * (.45f + .7f * scatter(i, 73))
        drawRect(if (dark) Color(0xFF241A46) else Color(0xFF6A3A6A), Offset(x, ground - h), Size(w, h)); drawPath(Path().apply { moveTo(x - u * .06f, ground - h); lineTo(x + w / 2, ground - h - u * .3f); lineTo(x + w + u * .06f, ground - h); close() }, if (dark) Color(0xFF2E2258) else Color(0xFF7A4478))
        for (k in 0..1) if (scatter(i * 3 + k, 74) > .3f) drawRect(if (dark) Color(0xFFFFD27A) else Color(0xFFFFE6B0), Offset(x + w * (.2f + .4f * k), ground - h * .7f), Size(w * .2f, h * .22f), alpha = if (dark) .95f else .6f) }
    drawRect(Brush.verticalGradient(listOf(if (dark) Color(0xFF1E3A2E) else Color(0xFF4E9A4A), if (dark) Color(0xFF0E2018) else Color(0xFF2E6A30)), ground, size.height), Offset(0f, ground), Size(size.width, size.height - ground))
}

private fun DrawScope.drawDefAlien(kind: Int, pose: Int, c: Offset, u: Float, alpha: Float = 1f) {
    val sp = DefPaths[kind][pose]; val p = Def.AW * u / 8f
    translate(c.x - p * 4f, c.y - p * 3f) { scale(p, p, Offset.Zero) {
        translate(.15f, .35f) { drawPath(sp.body, Color.Black, alpha = .22f * alpha) }
        drawPath(sp.body, Brush.verticalGradient(listOf(lerp(DefKindTint[kind], Color.White, .35f), DefKindTint[kind], DefKindDeep[kind]), 0f, 6f), alpha = alpha)
        drawPath(sp.eyes, Color.White, alpha = alpha)
    } }
    // Pupils that look down at the town.
    val eyes = when (kind) { 0 -> listOf(1.5f, 5.5f); 1 -> listOf(2.5f, 5.5f); else -> listOf(3.5f) }
    for (ex in eyes) drawCircle(Color(0xFF1E1A3A), p * (if (kind == 2) .8f else .42f), Offset(c.x - p * 4f + ex * p + (if (kind == 2) 0f else p * .5f), c.y - p * 3f + (if (kind == 2) 3.3f else 2.7f) * p), alpha = alpha)
}

private fun DrawScope.drawDefCannon(c: Offset, u: Float, alpha: Float, t: Float) {
    drawOval(Color.Black.copy(alpha = .25f * alpha), Offset(c.x - u * .55f, c.y + u * .28f), Size(u * 1.1f, u * .18f))
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFE8ECF4), Color(0xFF8A94A8)), c.y - u * .5f, c.y - u * .2f), Offset(c.x - u * .07f, c.y - u * .58f), Size(u * .14f, u * .4f), CornerRadius(u * .05f), alpha = alpha)
    drawCircle(Brush.verticalGradient(listOf(Color(0xFFBFF6FF), Color(0xFF3FA8E0)), c.y - u * .4f, c.y), u * .26f, c - Offset(0f, u * .12f), alpha = alpha)
    drawCircle(Color.White, u * .07f, c - Offset(u * .09f, u * .24f), alpha = .8f * alpha)
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFFFC46A), Color(0xFFE0702A)), c.y - u * .15f, c.y + u * .2f), Offset(c.x - u * .48f, c.y - u * .12f), Size(u * .96f, u * .3f), CornerRadius(u * .14f), alpha = alpha)
    drawRoundRect(Color.White, Offset(c.x - u * .4f, c.y - u * .09f), Size(u * .5f, u * .06f), CornerRadius(u * .03f), alpha = .5f * alpha)
    for (s in listOf(-1f, 0f, 1f)) { val w = c + Offset(s * u * .32f, u * .2f); drawCircle(Color(0xFF3A3F4E), u * .11f, w, alpha = alpha); rotate(t * 300f, w) { drawLine(Color(0xFF8A94A8), w - Offset(u * .07f, 0f), w + Offset(u * .07f, 0f), u * .03f, alpha = alpha) } }
}

private fun DrawScope.drawDefUfo(c: Offset, u: Float, t: Float) {
    drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFC59BFF).copy(alpha = .45f), Color.Transparent), c, u * 1.1f), u * 1.1f, c)
    drawArc(Brush.verticalGradient(listOf(Color(0xFFE6FFFF), Color(0xFF7FD3FF)), c.y - u * .35f, c.y), 180f, 180f, true, Offset(c.x - u * .26f, c.y - u * .3f), Size(u * .52f, u * .6f))
    drawOval(Brush.verticalGradient(listOf(Color(0xFFD8B8FF), Color(0xFF7A4AC8)), c.y - u * .1f, c.y + u * .16f), Offset(c.x - u * .62f, c.y - u * .1f), Size(u * 1.24f, u * .28f))
    for (i in 0..4) drawCircle(listOf(Color(0xFFFFE08A), Color(0xFF9DF3FF), Color(0xFFFF8AD8))[(i + (t * 8f).toInt()) % 3], u * .045f, c + Offset((i - 2) * u * .22f, u * .04f))
}

private fun DrawScope.drawDefScene(r: DefRun, v: DefView, clock: GameClock, u: Float, ink: TextMeasurer, dark: Boolean) {
    val k = if (clock.waiting) 1f else clock.blend; val t = v.time
    val sh = if (v.shake > 0f) Offset(sin(t * 70f) * v.shake * u * .1f, cos(t * 63f) * v.shake * u * .08f) else Offset.Zero
    // A living sky: clouds drift slowly across by day, stars twinkle by night.
    if (dark) for (i in 0 until 18) { val tw = .5f + .5f * sin(t * (1.2f + 2f * scatter(i, 81)) + i * 1.7f); drawCircle(Color.White, u * (.03f + .03f * tw), Offset(size.width * scatter(i, 82), size.height * .75f * scatter(i, 83)), alpha = .2f + .7f * tw) }
    else for (i in 0 until 3) { val w = size.width + u * 4f; val x = ((scatter(i, 84) * w + t * u * (.12f + .1f * i)) % w) - u * 2f
        drawPuffCloud(Offset(x, size.height * (.2f + .22f * i)), u * (.3f + .12f * i), Color.White.copy(alpha = .3f)) }
    translate(sh.x, sh.y) {
        // Shields: glassy mint blocks, their picture made again only when one crumbles.
        if (v.shieldsAt != r.shieldsChanged) { v.shieldsAt = r.shieldsChanged; v.shields.rewind()
            for ((i, s) in r.shields.withIndex()) for (j in 0 until Def.SH) for (q in 0 until Def.SW) if (s[j * Def.SW + q]) { val x = Def.shieldX(i) + (q - Def.SW / 2f) * Def.PX; val y = Def.SHIELD_Y + (j - Def.SH / 2f) * Def.PX
                v.shields.addRect(Rect(x * u, y * u, (x + Def.PX) * u + .5f, (y + Def.PX) * u + .5f)) } }
        translate(u * .04f, u * .06f) { drawPath(v.shields, Color.Black, alpha = .25f) }
        drawPath(v.shields, Brush.verticalGradient(listOf(Color(0xFFB8FFE8), Color(0xFF3FD3A8), Color(0xFF1E8A78)), (Def.SHIELD_Y - .5f) * u, (Def.SHIELD_Y + .5f) * u))
        for (i in 0..3) drawLine(Color.White, Offset((Def.shieldX(i) - .5f) * u, (Def.SHIELD_Y - .38f) * u), Offset((Def.shieldX(i) + .3f) * u, (Def.SHIELD_Y - .38f) * u), u * .03f, alpha = .3f)
        // The formation, bobbing on each step.
        for (row in 0 until r.rows) for (col in 0 until r.cols) if (r.aliveAt(row, col)) { val kind = Def.kind(row, r.rows); drawDefAlien(kind, r.frame, Offset(r.alienX(col) * u, (r.alienY(row) + if (r.frame == 1) -.03f else 0f) * u), u) }
        r.ufo?.let { drawDefUfo(Offset(it.x * u, .9f * u), u, t) }
        r.shot?.let { val c = Offset(it.x * u, it.y * u); drawLine(Color(0xFF9DF3FF), c, c + Offset(0f, u * .5f), u * .16f, StrokeCap.Round, alpha = .35f); drawLine(Color.White, c, c + Offset(0f, u * .4f), u * .07f, StrokeCap.Round) }
        for (b in r.bombs) { val c = Offset(b.x * u, b.y * u)
            when (b.kind) {
                0 -> { val p = Path(); for (q in 0..4) { val pt = c + Offset((if (q % 2 == 0) -1 else 1) * u * .07f * (if (sin(t * 20f) > 0) 1 else -1), -u * .3f + q * u * .14f); if (q == 0) p.moveTo(pt.x, pt.y) else p.lineTo(pt.x, pt.y) }
                    drawPath(p, Color(0xFFFFB347), style = Stroke(u * .08f, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
                1 -> rotate(t * 400f, c) { drawLine(Color(0xFFFF6A4A), c - Offset(u * .13f, 0f), c + Offset(u * .13f, 0f), u * .07f, StrokeCap.Round); drawLine(Color(0xFFFF6A4A), c - Offset(0f, u * .13f), c + Offset(0f, u * .13f), u * .07f, StrokeCap.Round) }
                else -> { drawCircle(Color(0xFFFF4F86), u * .11f, c); drawPath(Path().apply { moveTo(c.x - u * .1f, c.y - u * .03f); lineTo(c.x, c.y - u * .28f); lineTo(c.x + u * .1f, c.y - u * .03f); close() }, Color(0xFFFF4F86)); drawCircle(Color.White, u * .035f, c - Offset(u * .03f, u * .03f)) }
            }
            drawCircle(Color(0xFFFFB347), u * .2f, c, alpha = .15f) }
        // The cannon, blinking while it is safe.
        if (r.dead <= 0f) { val x = r.px + (r.x - r.px) * k; val blink = if (r.safe > 0f && sin(t * 30f) < 0f) .35f else 1f; val kick = v.muzzle / .14f; val gun = Offset(x * u, (Def.GUN_Y + .08f * kick) * u); drawDefCannon(gun, u, blink, x)
            // A muzzle flash and a little recoil each time it fires.
            if (kick > 0f) { val m = gun - Offset(0f, u * .62f); drawCircle(Color(0xFF9DF3FF), u * .34f * kick, m, alpha = .35f * kick); drawCircle(Color.White, u * .14f * kick, m, alpha = .9f * kick) } }
        v.motes.each { m -> val c = Offset(m.x * u, m.y * u); rotate(m.turn, c) { drawRect(m.color, c - Offset(m.r * u, m.r * u), Size(m.r * u * 2, m.r * u * 2), alpha = 1f - m.k) } }
        for ((p, w, age) in v.pops) { val grow = if (age < .15f) .5f + age / .15f * .65f else 1.15f - min(.15f, age - .15f); val rise = 1f - (1f - min(1f, age / 1.1f)).let { it * it }
            boardWords(ink, w, Offset(p.x * u, (p.y - .2f - rise * .9f) * u), 15f * grow, Color.White, shadow = true, alpha = ((1f - age / 1.1f) * 1.5f).coerceIn(0f, 1f), outline = Color(0xFF1A1030)) }
        if (r.calm > 0f && r.endless) boardWords(ink, "Wave ${r.wave + 1}", Offset(size.width / 2, size.height * .4f), 26f, Color.White, shadow = true, outline = Color(0xFF1A1030))
    }
    if (v.flash > 0f) drawRect(Color.White, alpha = v.flash * .22f)
}

// ==================== COVER AND GUIDE ====================

private fun DrawScope.defDemo(block: DrawScope.(u: Float) -> Unit) { val u = size.width / 8f; drawDefSky(u, Look.dark); block(u) }

internal val StarDefendersCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    val w = size.width; val h = size.height; val bh = h * .86f; val bw = min(w * .86f, bh * 1.62f); val x0 = (w - bw) / 2; val y0 = (h - bh) / 2
    drawRoundRect(Color.Black, Offset(x0, y0 + h * .03f), Size(bw, bh), CornerRadius(bh * .12f), alpha = .22f)
    clipRect(x0, y0, x0 + bw, y0 + bh) { translate(x0, y0) {
        val u = bh / 4.4f
        drawRect(Brush.verticalGradient(if (Look.dark) listOf(Color(0xFF070B24), Color(0xFF3A2266)) else listOf(Color(0xFF3B4FA8), Color(0xFFFF9A7A))), size = Size(bw, bh))
        for (row in 0..1) for (col in 0..4) drawDefAlien(if (row == 0) 2 else 1, (col + row) % 2, Offset(bw * (.2f + col * .15f), u * (.75f + row * .85f)), u * 1.2f)
        drawDefUfo(Offset(bw * .86f, u * .5f), u * .9f, 0f)
        drawLine(Color.White, Offset(bw * .5f, u * 2.3f), Offset(bw * .5f, u * 2.75f), u * .08f, StrokeCap.Round)
        drawDefCannon(Offset(bw * .5f, bh - u * .55f), u * 1.2f, 1f, 0f)
    } }
    drawRoundRect(Color.White, Offset(x0, y0), Size(bw, bh), CornerRadius(bh * .12f), style = Stroke(bh * .015f), alpha = .6f)
}

internal val StarDefendersGuide = arcadeGuide(
    GuidePage("Drag and fire", "Drag anywhere to slide the cannon. Hold your finger down and it fires, one shot at a time.", 3f) { t, _ -> defDemo { u ->
        val x = size.width * (.5f + .25f * sin(t * 2f)); drawDefCannon(Offset(x, size.height * .86f), u, 1f, x / u)
        for (col in 0..4) drawDefAlien(col % 3, ((t * 2).toInt()) % 2, Offset(size.width * (.2f + col * .15f), size.height * .25f), u)
        val q = (t * 1.6f) % 1f; drawLine(Color.White, Offset(x, size.height * (.8f - q * .5f)), Offset(x, size.height * (.84f - q * .5f)), u * .07f, StrokeCap.Round)
        drawFinger(Offset(x, size.height * .95f), u * 1.1f, 1f, true) } },
    GuidePage("They march and speed up", "The formation steps along and drops at each edge. The fewer are left, the faster they go.", 3f) { t, _ -> defDemo { u ->
        val step = (t * 3f).toInt(); val dx = ((step % 8) - 4) * .22f; for (row in 0..2) for (col in 0..5) drawDefAlien(Def.kind(row, 3), step % 2, Offset((1.3f + dx + col * .95f) * u, (1.2f + row * .8f + (step / 8) * .42f) * u), u) } },
    GuidePage("Shields crumble", "Hide behind the shields. Every hit, yours or theirs, knocks a few blocks away.", 3f) { t, _ -> defDemo { u ->
        val p = Path(); val sh = Def.shield(); val gone = (t / 3f * 30).toInt()
        for (j in 0 until Def.SH) for (q in 0 until Def.SW) if (sh[j * Def.SW + q] == '1' && (scatter(j * 20 + q, 5) * 30 > gone || j > 5)) p.addRect(Rect((size.width / 2 / u + (q - 7) * .22f) * u, (3f + j * .22f) * u, (size.width / 2 / u + (q - 6) * .22f) * u, (3.22f + j * .22f) * u))
        drawPath(p, Brush.verticalGradient(listOf(Color(0xFFB8FFE8), Color(0xFF1E8A78)), 3f * u, 5f * u)); val by = (1f + (t % 1f) * 2f) * u; drawCircle(Color(0xFFFF4F86), u * .12f, Offset(size.width / 2, by)) } },
    GuidePage("Catch the mystery ship", "Now and then a ship crosses the top. Hit it for a surprise of up to 300 points.", 3f) { t, _ -> defDemo { u ->
        drawDefUfo(Offset(size.width * (t / 3f), u * 1.3f), u * 1.2f, t); drawDefCannon(Offset(size.width * .6f, size.height * .86f), u, 1f, 0f) } }
)

/** Waits on the screen's own frames rather than a timer thread, so it keeps pace with the game. */
private suspend fun defWait(ms: Long) { val t0 = withFrameMillis { it }; while (withFrameMillis { it } - t0 < ms) Unit }
