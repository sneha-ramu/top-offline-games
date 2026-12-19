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
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import kotlinx.serialization.Serializable
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round
import kotlin.math.sin
import kotlin.random.Random

private const val MUNCH_OWN = "maze_muncher__own"
@Serializable private data class MunchOwn(val slow: Boolean = false)
private const val MUNCH_RIM = .45f

/** One look of the maze: the tube colour and the board under it, by day and by night. */
private class MunchTheme(val tube: Color, val night: Color)
private val MunchThemes = listOf(
    MunchTheme(Color(0xFFFF6F91), Color(0xFFFF7FB0)), MunchTheme(Color(0xFF22B8A8), Color(0xFF3DF2DC)), MunchTheme(Color(0xFF8E6CF0), Color(0xFFB59BFF)),
    MunchTheme(Color(0xFFFF9338), Color(0xFFFFB65C)), MunchTheme(Color(0xFF3E9BFF), Color(0xFF6EC3FF))
)
private val MunchPuffColors = listOf(Color(0xFFFF5A5F), Color(0xFFB57BFF), Color(0xFF2FCFAE), Color(0xFFFFA62B))
private val MunchBlue = Color(0xFF6F86FF)
private val MunchMe = Color(0xFF9BE15D)

private class MunchPop(val x: Float, val y: Float, val words: String, var age: Float = 0f)
private class MunchView {
    val motes = Motes(200); val pops = ArrayList<MunchPop>(); val path = Path(); var time = 0f; var chomp = 0f; var won = 0f; var shake = 0f; var flash = 0f; var hop = 0f
    fun step(dt: Float) { time += dt; motes.step(dt); pops.forEach { it.age += dt }; pops.removeAll { it.age > 1.1f }; if (won > 0f) won += dt; shake = max(0f, shake - dt * 3f); flash = max(0f, flash - dt * 2.5f); hop = max(0f, hop - dt) }
}

@Composable
internal fun MazeMuncherGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { MazeMuncherBoard(game, state, store, endless) }
}

@Composable
private fun MazeMuncherBoard(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val best = remember(session) { store.statsFor(game).bestScore }
    val saved = rememberSavedGame<MunchState>(store, game.id, session) { it.isUsable && it.endless == endless && (endless || it.level == level) }
    var run by remember(session) { mutableStateOf(MunchRun(saved ?: Munch.new(level, endless, Random.nextInt(1, 1_000_000)))) }
    var own by remember(session) { mutableStateOf(decodeSavedGame(store.loadGameJson(MUNCH_OWN), MunchOwn.serializer()) ?: MunchOwn()) }
    val clock = remember(session) { GameClock() }; val view = remember(session) { MunchView() }
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val dark = Look.dark; val ink = rememberTextMeasurer()
    var finished by remember(session) { mutableStateOf(false) }; var score by remember(session) { mutableIntStateOf(run.score) }; var left by remember(session) { mutableIntStateOf(run.left) }
    var lives by remember(session) { mutableIntStateOf(run.lives) }; var caught by remember(session) { mutableIntStateOf(run.caught) }; var maze by remember(session) { mutableIntStateOf(run.mazeSeed) }
    var cheer by remember(session) { mutableStateOf<String?>(null) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { score; left; caught; lives; run.toState() }
    fun shout(s: String, ms: Long = 1100) { scope.launch { cheer = s; munchWait(ms); if (cheer == s) cheer = null } }
    fun keep(o: MunchOwn) { own = o; store.saveGameJson(MUNCH_OWN, session, GameSaveJson.encodeToString(MunchOwn.serializer(), o)) }
    fun spray(x: Float, y: Float, n: Int, colors: List<Color>, power: Float) { val r = view.motes.rng; repeat(n) { val a = r.nextFloat() * 6.283f; val v = power * (.3f + r.nextFloat()); view.motes.add(x, y, cos(a) * v, sin(a) * v, .05f + .08f * r.nextFloat(), .35f + .35f * r.nextFloat(), colors[r.nextInt(colors.size)], 0f, kind = it % 2) } }
    fun load(s: MunchState) { run = MunchRun(s); score = s.score; left = run.left; lives = s.lives; caught = s.caught; maze = run.mazeSeed; finished = false; view.motes.clear(); view.pops.clear(); view.won = 0f; clock.pause() }

    fun react() {
        var dots = 0
        for (e in run.events) when (e.event) {
            MunchEvent.DOT -> { dots++; view.chomp = 1f }
            MunchEvent.TURN -> {}
            MunchEvent.BERRY -> { store.playClip("munch_berry.wav", 0, .55f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); spray(e.x, e.y, 14, listOf(Color(0xFFFF4F86), Color.White, Color(0xFFFFC2D6)), 3.5f); view.chomp = 1f }
            MunchEvent.GHOST -> { store.playClip("munch_puff.wav", when (e.count) { 200 -> 0; 400 -> 2; 800 -> 4; else -> 7 }, .6f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                view.pops += MunchPop(e.x, e.y, "${e.count}"); spray(e.x, e.y, 16, listOf(MunchBlue, Color.White, Color(0xFFBFD0FF)), 4f) }
            MunchEvent.FRUIT_SHOW -> store.playClip("munch_fruit.wav", -5, .3f)
            MunchEvent.FRUIT -> { store.playClip("munch_fruit.wav", 0, .55f); view.pops += MunchPop(e.x, e.y, grouped(e.count)); spray(e.x, e.y, 16, listOf(Color(0xFFFFD84A), Color.White, Color(0xFFFF8A5C)), 4f) }
            MunchEvent.CAUGHT -> { caught = run.caught; lives = run.lives; view.shake = 1f; store.playClip("munch_caught.wav", 0, .6f); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                if (!endless) shout("Caught! Off you go again", 1500) else if (run.lives > 0) shout(if (run.lives == 1) "Last life, careful!" else "${run.lives} lives left", 1500) }
            MunchEvent.READY -> store.playClip("munch_ready.wav", 0, .45f)
            MunchEvent.CALM -> {}
            MunchEvent.LIFE -> { lives = run.lives; store.playClip("munch_fruit.wav", 7, .5f); shout("Extra life!") }
            MunchEvent.MAZE -> { maze = run.mazeSeed; view.flash = 1f; store.playEffect(FoleyEffect.SUGAR_SPECIAL); haptic.performHapticFeedback(HapticFeedbackType.LongPress); shout("Maze ${run.maze}!", 1500) }
            MunchEvent.CLEAR -> { finished = true; view.won = .001f; view.flash = 1f; store.playEffect(FoleyEffect.SUGAR_SPECIAL); haptic.performHapticFeedback(HapticFeedbackType.LongPress); shout("Every dot eaten!", 1500)
                val s = run.toState(); scope.launch { munchWait(1700); store.recordVaultWin(game, s.score, "Maze cleared!", Munch.stars(s.caught)) } }
            MunchEvent.OVER -> { finished = true; val p = run.score; store.updateVaultBestScore(game, p); scope.launch { munchWait(900); store.recordVaultLoss(game, if (p > best && best > 0) "A new best!" else "Well munched!", "${grouped(p)} points in ${run.maze} " + (if (run.maze == 1) "maze" else "mazes") + "." + if (best > p) " Your best is ${grouped(best)}." else "") } }
        }
        if (dots > 0) { store.playClip("munch_dot.wav", if (run.eaten % 2 == 0) 0 else 3, .28f); val p = run.toState(); spray(round(p.x), round(p.y), 2, listOf(Color(0xFFFFE6A0)), 1.4f) }
        run.events.clear(); if (run.score != score) score = run.score; if (run.left != left) left = run.left
    }
    clock.pace = if (own.slow) .78f else 1f
    RunClock(clock, alive = state.activeOutcome == null, onFrame = { dt -> react(); view.step(dt); view.chomp = max(0f, view.chomp - dt * 2.2f) }) { run.step(1f / clock.hz) }
    LaunchedEffect(run, clock.waiting) { if (clock.waiting) clock.still { dt -> view.step(dt); true } }
    fun steer(d: Int) { if (finished) return; clock.go(); run.steer(d) }

    GameTable(ratio = { (Munch.COLS + MUNCH_RIM * 2) / (Munch.ROWS + MUNCH_RIM * 2) },
        top = { m, wide -> if (endless) GoalCard(m, if (wide) "Maze ${run.maze}" else "Maze ${run.maze}  ·  Best ${grouped(max(best, score))}", grouped(score), if (best > 0) min(1f, score / best.toFloat()) else null, "$lives", if (lives == 1) "life" else "lives", low = lives <= 1)
            else GoalCard(m, if (wide) "Level $level" else "Level $level  ·  Eat every dot", "$left dots left", 1f - left / run.total.toFloat(), "$caught", "caught") },
        tools = { m, wide -> ToolGrid(m, wide,
            { ToolTile(it, Icons.Rounded.Replay, "Start again", ready = !finished) { store.playTap(); load(Munch.new(level, endless, Random.nextInt(1, 1_000_000))) } },
            { ToolTile(it, Icons.Rounded.Speed, "Slower", active = own.slow, ready = !finished) { store.playTap(); keep(own.copy(slow = !own.slow)) } },
            { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !finished) }) }
    ) { _ ->
        val shape = RoundedCornerShape(26.dp)
        Box(Modifier.fillMaxSize().clip(shape).border(3.dp, Look.Cream, shape)
            .arcadeKeys { k, d -> val t = when (k) { in UpKeys -> 0; in RightKeys -> 1; in DownKeys -> 2; in LeftKeys -> 3; else -> -1 }; if (t >= 0) { if (d) steer(t); true } else if (k == Key.Spacebar) { if (d) { if (clock.waiting) clock.go() else clock.pause() }; true } else false }
            .semantics { contentDescription = "A maze with your muncher and four puffs. $left dots left. Swipe to steer" }
            .pointerInput(session) {
                val threshold = 14.dp.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var from = down.position
                    if (!finished) clock.go()
                    down.consume()
                    // A second finger must not redirect a turn queued for the next junction.
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        val d = change.position - from
                        if (max(abs(d.x), abs(d.y)) > threshold) {
                            from = change.position
                            val horizontal = abs(d.x) > abs(d.y)
                            steer(if (horizontal) (if (d.x > 0) 1 else 3) else (if (d.y > 0) 2 else 0))
                        }
                        change.consume()
                        if (!change.pressed) break
                    }
                }
            }
        ) {
            val seed = maze; val theme = MunchThemes[(if (endless) run.maze - 1 else level - 1).mod(MunchThemes.size)]
            Canvas(Modifier.fillMaxSize().graphicsLayer {}) { val u = size.width / (Munch.COLS + MUNCH_RIM * 2); drawMunchBoard(Munch.walls(seed), theme, dark, u, Offset(MUNCH_RIM * u, MUNCH_RIM * u), view.path) }
            Canvas(Modifier.fillMaxSize()) { clock.frame; val u = size.width / (Munch.COLS + MUNCH_RIM * 2); drawMunchScene(run, view, clock, theme, dark, u, Offset(MUNCH_RIM * u, MUNCH_RIM * u), ink) }
            StartCard(clock, "Swipe to start", "Mind the four puffs", show = !finished, at = BiasAlignment(0f, .28f))
        }
        Box(Modifier.align(Alignment.TopCenter).padding(top = 40.dp)) { Cheer(cheer) }
    }
}

// ==================== DRAWING ====================

/** The board and its walls, drawn once for each maze: rounded tubes of candy by day, glowing tubes by night. */
private fun DrawScope.drawMunchBoard(walls: BooleanArray, th: MunchTheme, dark: Boolean, u: Float, o: Offset, path: Path, cols: Int = Munch.COLS, rows: Int = Munch.ROWS) {
    val tint = if (dark) th.night else th.tube
    drawRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF161C40), Color(0xFF0A0E24)) else listOf(lerp(Color(0xFFFFF4E4), tint, .06f), lerp(Color(0xFFEFF4EC), tint, .1f))))
    // A soft weave in the board.
    for (i in 0 until 26) { val c = Offset(size.width * scatter(i, 3), size.height * scatter(i, 4)); drawCircle(SafeBrush.radialGradient(listOf(tint.copy(alpha = if (dark) .10f else .07f), Color.Transparent), c, u * 3f), u * 3f, c) }
    // The floor: a tile under every open square in two soft tones like a biscuit checkerboard, each with a lit top edge and a shaded foot;
    // the squares under the walls sink a shade deeper, so the walls read as raised blocks.
    val tA = if (dark) lerp(Color(0xFF1E2552), tint, .07f) else lerp(Color(0xFFFFFCF6), tint, .05f); val tB = if (dark) lerp(Color(0xFF181E48), tint, .12f) else lerp(Color(0xFFFFF0DE), tint, .12f)
    for (y in 0 until rows) for (x in 0 until cols) { val tl = o + Offset((x - .5f) * u, (y - .5f) * u)
        if (walls[y * cols + x]) { drawRect(lerp(if (dark) Color(0xFF0C1030) else Color(0xFFF2E4D4), tint, if (dark) .08f else .16f), tl, Size(u, u), alpha = if (dark) .7f else .55f); continue }
        drawRoundRect(if ((x + y) % 2 == 0) tA else tB, tl + Offset(u * .05f, u * .05f), Size(u * .9f, u * .9f), CornerRadius(u * .2f))
        drawLine(Color.White, tl + Offset(u * .2f, u * .09f), tl + Offset(u * .8f, u * .09f), u * .05f, StrokeCap.Round, alpha = if (dark) .07f else .7f)
        drawLine(Color.Black, tl + Offset(u * .2f, u * .93f), tl + Offset(u * .8f, u * .93f), u * .05f, StrokeCap.Round, alpha = if (dark) .25f else .05f) }
    // Sprinkles round the rim, outside the maze.
    for (i in 0 until 60) { val side = i % 4; val f = scatter(i, 5); val d = scatter(i, 6) * u * .28f + u * .08f
        val c = when (side) { 0 -> Offset(size.width * f, d); 1 -> Offset(size.width - d, size.height * f); 2 -> Offset(size.width * f, size.height - d); else -> Offset(d, size.height * f) }; val a = scatter(i, 7) * 6.283f
        drawLine(listOf(Color(0xFFFF6F91), Color(0xFF3E9BFF), Color(0xFFFFC23A), Color(0xFF2FCFAE), Color(0xFFB57BFF), Color.White)[i % 6], c - Offset(cos(a), sin(a)) * (u * .1f), c + Offset(cos(a), sin(a)) * (u * .1f), u * .07f, StrokeCap.Round, alpha = if (dark) .55f else .85f) }
    // The corridors are worn a little paler (by night, lit a little) so the way through reads at a glance.
    path.rewind(); for (y in 0 until rows) for (x in 0 until cols) { if (walls[y * cols + x]) continue; val a = o + Offset(x * u, y * u)
        if (x + 1 < cols && !walls[y * cols + x + 1]) { path.moveTo(a.x, a.y); path.lineTo(a.x + u, a.y) }
        if (y + 1 < rows && !walls[(y + 1) * cols + x]) { path.moveTo(a.x, a.y); path.lineTo(a.x, a.y + u) } }
    drawPath(path, if (dark) tint.copy(alpha = .06f) else Color.White.copy(alpha = .3f), style = Stroke(u * .82f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(path, tint.copy(alpha = if (dark) .05f else .04f), style = Stroke(u * .36f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    // Glowing doorways where the tunnel runs off each side.
    if (cols == Munch.COLS) for (y in 0 until rows) if (!walls[y * cols] && !walls[y * cols + cols - 1]) for (x in listOf(-.55f, cols - .45f)) { val c = o + Offset(x * u, y * u)
        drawOval(SafeBrush.radialGradient(listOf(tint.copy(alpha = .55f), tint.copy(alpha = .15f), Color.Transparent), c, u * .7f), c - Offset(u * .3f, u * .55f), Size(u * .6f, u * 1.1f)) }
    munchWallPath(walls, u, o, path, cols, rows)
    val tube = if (dark) th.night else th.tube; val w = u * .5f
    if (dark) { drawPath(path, tube, alpha = .16f, style = Stroke(w * 2.3f, cap = StrokeCap.Round, join = StrokeJoin.Round)); drawPath(path, tube, alpha = .3f, style = Stroke(w * 1.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
    else translate(u * .05f, u * .12f) { drawPath(path, Color(0xFF3A2A40), alpha = .18f, style = Stroke(w * 1.08f, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
    drawPath(path, lerp(tube, Color.Black, if (dark) .15f else .22f), style = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(path, tube, style = Stroke(w * .72f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    // Candy stripes round the tubes.
    if (!dark) drawPath(path, Color.White, alpha = .16f, style = Stroke(w * .5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(u * .1f, u * .32f))))
    translate(-u * .04f, -u * .06f) { drawPath(path, Color.White, alpha = if (dark) .75f else .55f, style = Stroke(w * .2f, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
    // A soft vignette pulls the eye to the middle.
    drawRect(SafeBrush.radialGradient(listOf(Color.Transparent, Color.Transparent, Color.Black.copy(alpha = if (dark) .3f else .07f)), Offset(size.width / 2, size.height / 2), max(size.width, size.height) * .72f))
    if (cols != Munch.COLS) return
    // The den: a rounded pen with a gap in its roof, a soft floor and a gate the muncher cannot pass.
    path.rewind(); fun p(x: Float, y: Float) = o + Offset(x * u, y * u)
    p(6.3f, 8f).let { path.moveTo(it.x, it.y) }; p(4.5f, 8f).let { path.lineTo(it.x, it.y) }; val c1 = p(4f, 8f); val e1 = p(4f, 8.5f); path.quadraticTo(c1.x, c1.y, e1.x, e1.y)
    p(4f, 9.5f).let { path.lineTo(it.x, it.y) }; val c2 = p(4f, 10f); val e2 = p(4.5f, 10f); path.quadraticTo(c2.x, c2.y, e2.x, e2.y); p(9.5f, 10f).let { path.lineTo(it.x, it.y) }
    val c3 = p(10f, 10f); val e3 = p(10f, 9.5f); path.quadraticTo(c3.x, c3.y, e3.x, e3.y); p(10f, 8.5f).let { path.lineTo(it.x, it.y) }; val c4 = p(10f, 8f); val e4 = p(9.5f, 8f); path.quadraticTo(c4.x, c4.y, e4.x, e4.y); p(7.7f, 8f).let { path.lineTo(it.x, it.y) }
    if (dark) drawPath(path, tube, alpha = .25f, style = Stroke(w * 1.6f, cap = StrokeCap.Round, join = StrokeJoin.Round)) else translate(u * .05f, u * .12f) { drawPath(path, Color(0xFF3A2A40), alpha = .18f, style = Stroke(w * 1.08f, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
    drawPath(path, lerp(tube, Color.Black, if (dark) .15f else .22f), style = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round)); drawPath(path, tube, style = Stroke(w * .72f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    translate(-u * .04f, -u * .06f) { drawPath(path, Color.White, alpha = if (dark) .75f else .55f, style = Stroke(w * .2f, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
    val den = o + Offset((Munch.MID - 1.45f) * u, (Munch.DEN_Y - .42f) * u)
    drawRoundRect(if (dark) Color(0xFF05071A) else Color(0xFFDCCFE6), den, Size(u * 2.9f, u * .84f), CornerRadius(u * .42f), alpha = .8f)
    val gy = o.y + Munch.GATE_Y * u
    drawLine(Color(0xFFFFD6E6), Offset(o.x + (Munch.MID - .55f) * u, gy), Offset(o.x + (Munch.MID + .55f) * u, gy), u * .16f, StrokeCap.Round)
    drawLine(Color.White, Offset(o.x + (Munch.MID - .5f) * u, gy - u * .03f), Offset(o.x + (Munch.MID + .5f) * u, gy - u * .03f), u * .05f, StrokeCap.Round, alpha = .8f)
}

/** One line through the middles of every two walls side by side; the den gate is left out. */
private fun munchWallPath(walls: BooleanArray, u: Float, o: Offset, path: Path, cols: Int = Munch.COLS, rows: Int = Munch.ROWS) {
    path.rewind(); fun wall(x: Int, y: Int) = x in 0 until cols && y in 0 until rows && walls[y * cols + x] && !(cols == Munch.COLS && x in 4..10 && y in 8..10)
    fun at(x: Int, y: Int) = o + Offset(x * u, y * u)
    for (y in 0 until rows) for (x in 0 until cols) { if (!wall(x, y)) continue
        val r = wall(x + 1, y); val d = wall(x, y + 1); val a = at(x, y)
        if (r) { path.moveTo(a.x, a.y); val b = at(x + 1, y); path.lineTo(b.x, b.y) }
        if (d) { path.moveTo(a.x, a.y); val b = at(x, y + 1); path.lineTo(b.x, b.y) }
        if (!r && !d && !wall(x - 1, y) && !wall(x, y - 1)) { path.moveTo(a.x, a.y); path.lineTo(a.x + .01f, a.y) } }
}

private fun DrawScope.drawMunchScene(r: MunchRun, v: MunchView, clock: GameClock, th: MunchTheme, dark: Boolean, u: Float, o0: Offset, ink: TextMeasurer) {
    val k = if (clock.waiting) 1f else clock.blend; val t = v.time
    val o = o0 + if (v.shake > 0f) Offset(sin(t * 70f) * v.shake * u * .1f, cos(t * 61f) * v.shake * u * .08f) else Offset.Zero
    fun at(x: Float, y: Float) = o + Offset(x * u, y * u)
    // Little motes of light drifting slowly over the board.
    for (i in 0 until 14) { val sx = ((scatter(i, 51) * Munch.COLS + t * (.12f + .1f * scatter(i, 52))) % Munch.COLS) - .5f; val sy = ((scatter(i, 53) * Munch.ROWS - t * (.08f + .08f * scatter(i, 54))) % Munch.ROWS + Munch.ROWS) % Munch.ROWS - .5f
        val tw = .5f + .5f * sin(t * (1.3f + scatter(i, 55)) + i * 2f); val c = at(sx, sy); val col = if (dark) Color(0xFFFFF2C0) else th.tube
        drawCircle(SafeBrush.radialGradient(listOf(col.copy(alpha = (if (dark) .35f else .22f) * tw), Color.Transparent), c, u * .5f), u * .5f, c); drawCircle(Color.White, u * .04f, c, alpha = .7f * tw) }
    // Dots and berries.
    for (y in 0 until Munch.ROWS) for (x in 0 until Munch.COLS) when (r.dotAt(x, y)) {
        '.' -> drawMunchDot(at(x.toFloat(), y.toFloat()), u, dark)
        'o' -> drawMunchBerry(at(x.toFloat(), y.toFloat()), u * (1f + .1f * sin(t * 6f + x)), dark)
    }
    if (r.fruit > 0f && (r.fruit > 2f || sin(t * 16f) > -.3f)) drawMunchFruit(r.fruitKind, at(Munch.FRUIT_X.toFloat(), Munch.FRUIT_Y.toFloat() + sin(t * 3f) * .05f), u * .9f)
    clipRect(o.x - u * .5f, o.y - u * .5f, o.x + (Munch.COLS - .5f) * u, o.y + (Munch.ROWS - .5f) * u) {
        // The puffs, then the muncher on top.
        for ((i, g) in r.ghosts.withIndex()) { val gx = g.drawX(k); val gy = g.drawY(k) + if (g.mode == Munch.HOME) sin(t * 5f + i * 2f) * .18f else 0f
            val flash = g.blue && r.scared < 1.8f && sin(t * 14f) > 0f
            for (w in munchCopies(gx)) drawMunchPuff(i, at(w, gy), u, g.dir, if (g.mode == Munch.EYES || g.mode == Munch.ENTER) 2 else if (g.blue) (if (flash) 3 else 1) else 0, t + i * .7f) }
        val dying = r.dying > 0f; val won = v.won > 0f
        val mx = r.me.drawX(k); val my = r.me.drawY(k) - if (won) abs(sin(v.won * 7f)) * .35f else 0f
        for (w in munchCopies(mx)) drawMuncher(at(w, my), u, r.me.dir, if (dying) 2 else if (won) 1 else 0, if (r.me.moving && !clock.waiting && !dying) (sin(t * 22f) * .5f + .5f) else .35f + .4f * v.chomp, t, if (dying) 1f - r.dying / 1.4f else 0f)
    }
    v.motes.each { m -> drawCircle(m.color, m.r * u * (1f - .4f * m.k), at(m.x, m.y), alpha = 1f - m.k) }
    // Points pop out with a little overshoot, then float up and fade.
    for (p in v.pops) { val a = p.age; val grow = if (a < .18f) .5f + a / .18f * .7f else 1.2f - min(.2f, (a - .18f) * 1.5f); val rise = 1f - (1f - min(1f, a / 1.1f)).let { it * it }
        boardWords(ink, p.words, at(p.x, p.y - .3f - rise * 1.1f), u * .62f * grow / density, Color.White, shadow = true, alpha = ((1f - p.age / 1.1f) * 1.4f).coerceIn(0f, 1f), outline = Color(0xFF2A1A3A)) }
    if (v.flash > 0f) { munchWallPath(r.walls, u, o, v.path); drawPath(v.path, Color.White, alpha = v.flash * (.5f + .5f * sin(t * 20f)), style = Stroke(u * .45f, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
}

/** Where a thing near the tunnel must also be drawn, so it slides out on one side and in on the other. */
private fun munchCopies(x: Float): List<Float> = when { x < .6f -> listOf(x, x + Munch.COLS); x > Munch.COLS - 1.6f -> listOf(x, x - Munch.COLS); else -> listOf(x) }

private fun DrawScope.drawMunchDot(c: Offset, u: Float, dark: Boolean) {
    if (dark) drawCircle(Color(0xFFFFE6A0), u * .22f, c, alpha = .16f)
    drawCircle(if (dark) Color(0xFFFFE9B0) else Color(0xFFE9A93A), u * .11f, c)
    drawCircle(Color.White, u * .04f, c - Offset(u * .035f, u * .035f), alpha = .85f)
}

/** A power berry: a round cluster of shiny drupelets with a leaf. */
private fun DrawScope.drawMunchBerry(c: Offset, u: Float, dark: Boolean) {
    if (dark) drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFFF4F86).copy(alpha = .45f), Color.Transparent), c, u * .8f), u * .8f, c)
    drawOval(Color.Black.copy(alpha = .16f), c + Offset(-u * .3f, u * .24f), Size(u * .6f, u * .16f))
    val s = u * .12f
    for ((dx, dy) in listOf(0f to -1.4f, -1.2f to -.7f, 1.2f to -.7f, -1.2f to .7f, 1.2f to .7f, 0f to 1.4f, 0f to 0f)) { val p = c + Offset(dx * s, dy * s)
        drawCircle(Color(0xFFB0164A), s * 1.05f, p); drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFFF8AAE), Color(0xFFE8336B)), p - Offset(s * .3f, s * .3f), s * 1.2f), s * .9f, p); drawCircle(Color.White, s * .28f, p - Offset(s * .35f, s * .35f), alpha = .75f) }
    val leaf = Path().apply { moveTo(c.x, c.y - s * 2.2f); quadraticTo(c.x + s * 2.2f, c.y - s * 3.4f, c.x + s * 2.6f, c.y - s * 2.1f); quadraticTo(c.x + s * 1.2f, c.y - s * 1.6f, c.x, c.y - s * 2.2f); close() }
    drawPath(leaf, Color(0xFF4CB86A)); drawLine(Color(0xFF2E7A44), Offset(c.x, c.y - s * 2.3f), Offset(c.x - s * .2f, c.y - s * 1.4f), s * .3f, StrokeCap.Round)
}

/** The fruit of each maze, with its own shape: pear, plum, melon slice, star fruit, grapes, peach, lemon, kiwi. */
private fun DrawScope.drawMunchFruit(kind: Int, c: Offset, s: Float) {
    drawOval(Color.Black.copy(alpha = .16f), c + Offset(-s * .4f, s * .34f), Size(s * .8f, s * .2f))
    fun ball(p: Offset, r: Float, a: Color, b: Color) { drawCircle(lerp(b, Color.Black, .25f), r, p + Offset(r * .06f, r * .08f)); drawCircle(SafeBrush.radialGradient(listOf(a, b), p - Offset(r * .35f, r * .4f), r * 1.4f), r, p); drawCircle(Color.White, r * .22f, p - Offset(r * .38f, r * .4f), alpha = .7f) }
    fun leaf(p: Offset) { drawPath(Path().apply { moveTo(p.x, p.y); quadraticTo(p.x + s * .35f, p.y - s * .32f, p.x + s * .45f, p.y - s * .1f); quadraticTo(p.x + s * .2f, p.y + s * .02f, p.x, p.y); close() }, Color(0xFF4CB86A)) }
    when (kind) {
        0 -> { ball(c + Offset(0f, s * .1f), s * .36f, Color(0xFFE8F57A), Color(0xFF9CC234)); ball(c - Offset(0f, s * .22f), s * .22f, Color(0xFFE8F57A), Color(0xFF9CC234)); drawLine(Color(0xFF7A4A2A), c - Offset(0f, s * .42f), c - Offset(-s * .06f, s * .58f), s * .07f, StrokeCap.Round); leaf(c - Offset(0f, s * .5f)) }
        1 -> { ball(c, s * .38f, Color(0xFFC98CFF), Color(0xFF6A2FA0)); drawLine(Color(0xFF7A4A2A), c - Offset(0f, s * .34f), c - Offset(-s * .08f, s * .52f), s * .07f, StrokeCap.Round); leaf(c - Offset(0f, s * .44f)) }
        2 -> { val p = Path().apply { moveTo(c.x - s * .5f, c.y - s * .1f); quadraticTo(c.x, c.y + s * .75f, c.x + s * .5f, c.y - s * .1f); close() }
            drawPath(p, Color(0xFF3F9A4A)); scale(.86f, .8f, Offset(c.x, c.y - s * .1f)) { drawPath(p, Color(0xFFFF6B7A)) }
            for (i in -1..1) drawOval(Color(0xFF2A1A20), Offset(c.x + i * s * .16f - s * .03f, c.y + s * .06f + abs(i) * -s * .05f), Size(s * .06f, s * .1f)) }
        3 -> { val p = Path(); for (i in 0 until 10) { val a = -PI.toFloat() / 2 + i * PI.toFloat() / 5; val rr = if (i % 2 == 0) s * .46f else s * .22f; val q = c + Offset(cos(a) * rr, sin(a) * rr); if (i == 0) p.moveTo(q.x, q.y) else p.lineTo(q.x, q.y) }; p.close()
            translate(s * .03f, s * .05f) { drawPath(p, Color(0xFFC98A10)) }; drawPath(p, Brush.linearGradient(listOf(Color(0xFFFFF09A), Color(0xFFFFC21A)), c - Offset(s * .4f, s * .4f), c + Offset(s * .4f, s * .4f))); drawCircle(Color.White, s * .07f, c - Offset(s * .1f, s * .12f), alpha = .7f) }
        4 -> { for ((dx, dy) in listOf(-.2f to -.2f, .2f to -.2f, 0f to -.22f, -.12f to .08f, .12f to .08f, 0f to .32f)) ball(c + Offset(dx * s, dy * s + s * .05f), s * .17f, Color(0xFFB08CFF), Color(0xFF5A2FA0)); leaf(c - Offset(0f, s * .42f)) }
        5 -> { ball(c, s * .38f, Color(0xFFFFD6A0), Color(0xFFFF8A5C)); drawCircle(Color(0xFFFF5A6A), s * .16f, c + Offset(s * .12f, s * .06f), alpha = .35f); leaf(c - Offset(0f, s * .36f)) }
        6 -> { scale(1.25f, .9f, c) { ball(c, s * .34f, Color(0xFFFFF6A0), Color(0xFFF2C81A)) }; drawCircle(Color(0xFFF2C81A), s * .07f, c + Offset(s * .44f, 0f)); leaf(c - Offset(0f, s * .3f)) }
        else -> { ball(c, s * .38f, Color(0xFFC79A6A), Color(0xFF7A5030)); drawCircle(Color(0xFF8ED45A), s * .3f, c); drawCircle(Color(0xFFE8F5C8), s * .1f, c); for (i in 0 until 8) { val a = i * PI.toFloat() / 4; drawCircle(Color(0xFF2A1A10), s * .025f, c + Offset(cos(a), sin(a)) * (s * .19f)) } }
    }
}

/**
 * A puff: a fluffy ball with big eyes and its own little mark on top (horns, a bow, a feeler, a crown).
 * [look]: 0 hunting, 1 blue, 2 only eyes going home, 3 blue and flashing.
 */
private fun DrawScope.drawMunchPuff(i: Int, c: Offset, u: Float, dir: Int, look: Int, t: Float) {
    val r = u * .48f; val ex = Munch.DX[dir].toFloat(); val ey = Munch.DY[dir].toFloat()
    if (look != 2) {
        val body = when (look) { 1 -> MunchBlue; 3 -> Color(0xFFF0F2FF); else -> MunchPuffColors[i] }
        drawOval(Color.Black.copy(alpha = .18f), c + Offset(-r * .8f, r * .82f), Size(r * 1.6f, r * .34f))
        val deep = lerp(body, Color.Black, .28f); val wob = sin(t * 9f) * .06f
        // The mark on top, behind the fluff.
        if (look == 0) when (i) {
            0 -> for (s in listOf(-1f, 1f)) drawPath(Path().apply { moveTo(c.x + s * r * .55f, c.y - r * .7f); lineTo(c.x + s * r * .85f, c.y - r * 1.35f); lineTo(c.x + s * r * .2f, c.y - r * .9f); close() }, lerp(body, Color(0xFF7A1020), .35f))
            1 -> { for (s in listOf(-1f, 1f)) drawPath(Path().apply { moveTo(c.x + s * r * .45f, c.y - r * .92f); lineTo(c.x + s * r * 1.05f, c.y - r * 1.3f); lineTo(c.x + s * r * 1.0f, c.y - r * .6f); close() }, Color(0xFFFF7AC8)); drawCircle(Color(0xFFFF4FA8), r * .2f, c + Offset(r * .72f, -r * .92f)) }
            2 -> { drawLine(deep, c - Offset(0f, r * .8f), c + Offset(sin(t * 4f) * r * .3f, -r * 1.45f), r * .12f, StrokeCap.Round); drawCircle(Color(0xFFFFF27A), r * .2f, c + Offset(sin(t * 4f) * r * .3f, -r * 1.5f)) }
            else -> for (s in -1..1) drawPath(Path().apply { moveTo(c.x + s * r * .42f - r * .2f, c.y - r * .78f); lineTo(c.x + s * r * .42f, c.y - r * (1.3f - abs(s) * .12f)); lineTo(c.x + s * r * .42f + r * .2f, c.y - r * .78f); close() }, Color(0xFFFFE066))
        }
        // Fluff round the edge, then the round body with light from the upper left.
        for (q in 0 until 9) { val a = q * 2 * PI.toFloat() / 9 + t * .6f; drawCircle(deep, r * .34f, c + Offset(cos(a), sin(a)) * (r * (.82f + wob))) }
        for (q in 0 until 9) { val a = q * 2 * PI.toFloat() / 9 + t * .6f; drawCircle(body, r * .3f, c + Offset(cos(a), sin(a)) * (r * (.8f + wob))) }
        drawCircle(SafeBrush.radialGradient(listOf(lerp(body, Color.White, .45f), body, deep), c - Offset(r * .35f, r * .4f), r * 1.5f), r * .9f, c)
        drawCircle(Color.White, r * .16f, c - Offset(r * .45f, r * .5f), alpha = .55f)
        if (look == 1 || look == 3) {
            // Scared: small dot eyes and a wobbly mouth.
            val face = if (look == 3) Color(0xFFE0364A) else Color(0xFFF4F0FF)
            for (s in listOf(-1f, 1f)) drawCircle(face, r * .13f, c + Offset(s * r * .3f, -r * .15f))
            val m = Path(); for (q in 0..6) { val x = c.x - r * .45f + q * r * .15f; val y = c.y + r * .3f + (if (q % 2 == 0) -1 else 1) * r * .07f; if (q == 0) m.moveTo(x, y) else m.lineTo(x, y) }
            drawPath(m, face, style = Stroke(r * .08f, cap = StrokeCap.Round, join = StrokeJoin.Round)); return
        }
    }
    // Eyes that look where it goes.
    for (s in listOf(-1f, 1f)) { val e = c + Offset(s * r * .34f, -r * .12f); drawOval(Color.White, e - Offset(r * .22f, r * .28f), Size(r * .44f, r * .56f))
        drawCircle(Color(0xFF1E1A3A), r * .13f, e + Offset(ex * r * .1f, ey * r * .13f)); drawCircle(Color.White, r * .04f, e + Offset(ex * r * .1f - r * .04f, ey * r * .13f - r * .05f)) }
}

/**
 * The muncher: a round lime fellow seen from the front, with eyes that look ahead and a mouth that opens as it eats.
 * [mood]: 0 eating, 1 cheering, 2 caught and spinning ([gone] 0..1).
 */
private fun DrawScope.drawMuncher(c: Offset, u: Float, dir: Int, mood: Int, mouth: Float, t: Float, gone: Float) {
    val r = u * .54f * (1f - gone * .5f); val ex = Munch.DX[dir].toFloat(); val ey = Munch.DY[dir].toFloat()
    drawOval(Color.Black.copy(alpha = .2f), c + Offset(-r * .85f, r * .78f), Size(r * 1.7f, r * .36f))
    rotate(if (mood == 2) gone * 720f else 0f, c) {
        // Little feet that patter.
        val step = if (mood == 0) sin(t * 22f) * r * .12f else 0f
        for (s in listOf(-1f, 1f)) drawOval(Color(0xFF4E9A2A), Offset(c.x + s * r * .45f - r * .22f, c.y + r * .7f + s * step), Size(r * .44f, r * .26f))
        drawCircle(Color(0xFF4E9A2A), r * 1.04f, c + Offset(0f, r * .04f))
        drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFE6FFB0), MunchMe, Color(0xFF5DAA2E)), c - Offset(r * .35f, r * .42f), r * 1.55f), r, c)
        drawCircle(Color.White, r * .17f, c - Offset(r * .5f, r * .52f), alpha = .6f)
        val look = Offset(ex, ey) * (r * .22f)
        if (mood == 1) { for (s in listOf(-1f, 1f)) drawArc(Color(0xFF1E2A12), 200f, 140f, false, c + Offset(s * r * .36f - r * .18f, -r * .42f), Size(r * .36f, r * .3f), style = Stroke(r * .1f, cap = StrokeCap.Round)) }
        else if (mood == 2) { for (s in listOf(-1f, 1f)) { val e = c + Offset(s * r * .36f, -r * .25f); drawLine(Color(0xFF1E2A12), e - Offset(r * .12f, r * .12f), e + Offset(r * .12f, r * .12f), r * .09f, StrokeCap.Round); drawLine(Color(0xFF1E2A12), e + Offset(-r * .12f, r * .12f), e + Offset(r * .12f, -r * .12f), r * .09f, StrokeCap.Round) } }
        else for (s in listOf(-1f, 1f)) { val e = c + Offset(s * r * .36f, -r * .3f) + look * .5f; drawOval(Color.White, e - Offset(r * .2f, r * .25f), Size(r * .4f, r * .5f)); drawCircle(Color(0xFF1E2A12), r * .12f, e + look * .5f); drawCircle(Color.White, r * .045f, e + look * .5f - Offset(r * .04f, r * .05f)) }
        for (s in listOf(-1f, 1f)) drawOval(Color(0xFFFF7A8A), Offset(c.x + s * r * .62f - r * .14f, c.y + r * .02f), Size(r * .28f, r * .16f), alpha = .55f)
        // The mouth opens wide and shuts as it eats.
        val m = if (mood == 2) .3f else mouth.coerceIn(0f, 1f); val mc = c + Offset(0f, r * .38f) + look * .4f
        drawOval(Color(0xFF3A1420), mc - Offset(r * (.22f + .1f * m), r * (.05f + .2f * m)), Size(r * (.44f + .2f * m), r * (.1f + .4f * m)))
        if (m > .3f) drawOval(Color(0xFFFF6B7A), mc + Offset(-r * .15f, r * (.02f + .08f * m)), Size(r * .3f, r * .12f * m))
    }
}

// ==================== COVER AND GUIDE ====================

/** A little maze for the guide: corridors along rows 1 and 3, joined at columns 1, 5 and 7. */
private val MunchDemoGrid = listOf("#########", "#.......#", "#.###.#.#", "#.......#", "#.#.###.#", "#########")
private val MunchDemoWalls = BooleanArray(9 * 6) { MunchDemoGrid[it / 9][it % 9] == '#' }

private fun DrawScope.munchDemo(block: DrawScope.(u: Float, at: (Float, Float) -> Offset) -> Unit) {
    val u = min(size.width / 9.4f, size.height / 6.4f); val o = Offset((size.width - 8f * u) / 2f, (size.height - 5f * u) / 2f)
    drawRect(Brush.verticalGradient(if (Look.dark) listOf(Color(0xFF161C40), Color(0xFF0A0E24)) else listOf(Color(0xFFFFF8EC), Color(0xFFEAF4EE))))
    drawMunchBoard(MunchDemoWalls, MunchThemes[1], Look.dark, u, o, Path(), 9, 6)
    block(u) { x, y -> o + Offset(x * u, y * u) }
}

internal val MazeMuncherCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    val w = size.width; val h = size.height; val bh = h * .86f; val bw = min(w * .86f, bh * 1.62f); val x0 = (w - bw) / 2; val y0 = (h - bh) / 2; val u = bh / 4.2f
    val th = MunchThemes[0]; val dark = Look.dark
    drawRoundRect(Color.Black, Offset(x0, y0 + h * .03f), Size(bw, bh), CornerRadius(u * .5f), alpha = .22f)
    clipRect(x0, y0, x0 + bw, y0 + bh) {
        drawRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF161C40), Color(0xFF0A0E24)) else listOf(Color(0xFFFFF8EC), Color(0xFFEAF4EE))), Offset(x0, y0), Size(bw, bh))
        val p = Path(); val tube = if (dark) th.night else th.tube
        p.moveTo(x0 - u, y0 + u * .45f); p.lineTo(x0 + bw + u, y0 + u * .45f); p.moveTo(x0 - u, y0 + bh - u * .45f); p.lineTo(x0 + bw * .55f, y0 + bh - u * .45f); p.lineTo(x0 + bw * .55f, y0 + bh - u * 1.3f)
        p.moveTo(x0 + bw * .7f, y0 + bh + u); p.lineTo(x0 + bw * .7f, y0 + bh - u * 1.3f); p.lineTo(x0 + bw + u, y0 + bh - u * 1.3f)
        if (dark) drawPath(p, tube, alpha = .25f, style = Stroke(u * .9f, cap = StrokeCap.Round))
        drawPath(p, lerp(tube, Color.Black, .2f), style = Stroke(u * .42f, cap = StrokeCap.Round, join = StrokeJoin.Round)); drawPath(p, tube, style = Stroke(u * .3f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        translate(-u * .03f, -u * .05f) { drawPath(p, Color.White, alpha = .55f, style = Stroke(u * .08f, cap = StrokeCap.Round)) }
        val y = y0 + bh * .47f
        for (i in 0 until 5) drawMunchDot(Offset(x0 + bw * (.52f + i * .1f), y), u, dark)
        drawMunchBerry(Offset(x0 + bw * .93f, y), u * 1.1f, dark)
        drawMuncher(Offset(x0 + bw * .4f, y), u * 1.25f, 1, 0, .8f, .4f, 0f)
        drawMunchPuff(0, Offset(x0 + bw * .14f, y - u * .1f), u * 1.15f, 1, 0, 0f)
        drawMunchPuff(2, Offset(x0 + bw * .62f, y0 + bh * .82f), u * .9f, 3, 1, 1f)
    }
    drawRoundRect(Color.White, Offset(x0, y0), Size(bw, bh), CornerRadius(u * .5f), style = Stroke(u * .06f), alpha = .6f)
}

internal val MazeMuncherGuide = arcadeGuide(
    GuidePage("Swipe to steer", "Swipe the way you want to go. A turn waits for the next corner, so swipe early.", 3.2f) { t, _ -> munchDemo { u, at ->
        val d = (t / 3.2f) * 6.5f; val p = if (d < 4f) Offset(1f + d, 3f) else Offset(5f, 3f - min(2f, d - 4f)); val dir = if (d < 4f) 1 else 0
        for (x in 1..7) if (x > p.x + .3f || p.y < 2.9f && x != 5) drawMunchDot(at(x.toFloat(), 3f), u, Look.dark)
        drawMuncher(at(p.x, p.y), u, dir, 0, sin(t * 20f) * .5f + .5f, t, 0f)
        drawFinger(Offset(size.width * .78f, size.height * (.86f - .3f * easeIn(t, 1.1f, 1.6f))), u * 1.2f, 1f, t in 1.0f..1.7f) } },
    GuidePage("Eat every dot", "Clear the maze of dots to win. Fruit shows up twice in each maze for extra points.", 3f) { t, _ -> munchDemo { u, at ->
        val x = 1f + (t / 3f) * 7f; for (i in 1..7) if (i > x + .3f) drawMunchDot(at(i.toFloat(), 3f), u, Look.dark)
        for (i in 1..7) drawMunchDot(at(i.toFloat(), 1f), u, Look.dark)
        if (x < 6.6f) drawMunchFruit(2, at(6f, 3f), u * .9f)
        drawMuncher(at(x, 3f), u, 1, 0, sin(t * 20f) * .5f + .5f, t, 0f) } },
    GuidePage("Berries turn them blue", "After a berry the puffs run from you. Catch them while they are blue.", 3.2f) { t, _ -> munchDemo { u, at ->
        val ate = t > .9f; if (!ate) drawMunchBerry(at(2f, 3f), u * (1f + .1f * sin(t * 6f)), Look.dark)
        val mx = 1f + t * 1.6f; val px = if (ate) 6.5f - (t - .9f) * .55f else 6.5f
        if (mx < px - .4f) drawMunchPuff(1, at(px, 3f), u, if (ate) 1 else 3, if (ate) (if (t > 2.4f && sin(t * 14f) > 0f) 3 else 1) else 0, t)
        else drawMunchPuff(1, at(px, 3f - (mx - px + .4f) * 2f), u, 0, 2, t)
        drawMuncher(at(mx, 3f), u, 1, 0, sin(t * 20f) * .5f + .5f, t, 0f) } },
    GuidePage("Four puffs, four ways", "Ember chases you, Lilac heads you off, Mint stays back and Amber guards the berries.", 3f) { t, ink -> munchDemo { u, at ->
        for (i in 0..3) { val p = at(1.4f + i * 1.75f, 3f + sin(t * 3f + i) * .08f); drawMunchPuff(i, p - Offset(0f, u * .45f), u * 1.05f, 2, 0, t + i)
            drawRoundRect(Look.Cream, p + Offset(-u * .78f, u * .3f), Size(u * 1.56f, u * .56f), CornerRadius(u * .28f)); boardWords(ink, Munch.NAMES[i], p + Offset(0f, u * .58f), u * .3f / density, Look.Ink) } } }
)

/** Waits on the screen's own frames rather than a timer thread, so it keeps pace with the game. */
private suspend fun munchWait(ms: Long) { val t0 = withFrameMillis { it }; while (withFrameMillis { it } - t0 < ms) Unit }
