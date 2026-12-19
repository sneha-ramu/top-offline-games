package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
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
import androidx.compose.ui.geometry.Rect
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
import androidx.compose.ui.input.pointer.PointerId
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
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

// ==================== LOOK ====================

private val ChickenCrossCars = listOf(Color(0xFFFF5A5F), Color(0xFF3E8BFF), Color(0xFFFFC93C), Color(0xFF7C5CFF), Color(0xFF2EC27E), Color(0xFFFF8A3D), Color(0xFF1FB5C9), Color(0xFFEDEDF2))
private val ChickenCrossWho = listOf("Blue", "Gold")
private val ChickenCrossTint = listOf(Color(0xFF3E8BFF), Color(0xFFFFB020))

/** Both runs side by side in one save, so switching between solo and a race never loses either. */
@Serializable internal data class ChickenCrossSave(val solo: ChickenCrossState? = null, val race: ChickenCrossState? = null, val mode: Int = 0)

private class ChickenCrossScene(initial: ChickenCrossRun) {
    var run by mutableStateOf(initial)
    val cam = FloatArray(2) { run.birds.getOrNull(it)?.cam ?: 0f }; val land = FloatArray(2) { -9f }; val motes = Motes(220)
    var bot: ChickenCrossBot? = null; var countFrom = -1f; var gate = run.mode != 0; var shake = 0f; var lastCoin = -9f
    var blockedAt = -10f
    val keys = HashSet<Key>(); val popups = ArrayList<Triple<Offset, Float, String>>()
    fun reset(r: ChickenCrossRun) { run = r; for (i in 0 until 2) { cam[i] = r.birds.getOrNull(i)?.cam ?: 0f; land[i] = -9f }; motes.clear(); countFrom = -1f; gate = r.mode != 0; blockedAt = -10f; popups.clear() }
}

@Composable
internal fun ChickenCrossGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { ChickenCrossField(game, state, store, endless) }
}

@Composable
private fun ChickenCrossField(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val best = remember(session) { store.statsFor(game).bestScore }
    val saved = rememberSavedGame<ChickenCrossSave>(store, game.id, session) { d -> (d.solo == null || d.solo.isUsable && d.solo.endless == endless && (endless || d.solo.level == level)) && (d.race == null || d.race.isUsable) }
    var mode by remember(session) { mutableIntStateOf(if (state.dailyModeActive) 0 else saved?.mode ?: 0) }
    fun fresh(m: Int) = ChickenCrossRules.new(level, endless, m, kotlin.random.Random.nextInt(1, 1_000_000))
    var solo by remember(session) { mutableStateOf(saved?.solo ?: fresh(0)) }
    var race by remember(session) { mutableStateOf(saved?.race?.takeIf { it.mode == (if (mode == 0) 1 else mode) } ?: fresh(if (mode == 2) 2 else 1)) }
    val scene = remember(session) { ChickenCrossScene(ChickenCrossRun(if (mode == 0) solo else race)) }
    val clock = remember(session) { GameClock() }
    val sparks = remember(session) { Sparks() }; val sprites = remember { MatchSprites() }; val ink = rememberTextMeasurer()
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val dark = Look.dark
    var finished by remember(session) { mutableStateOf(false) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var raceOver by remember(session) { mutableIntStateOf(-1) }; var hud by remember(session) { mutableIntStateOf(0) }
    val skill = BotSkillLevel.fromId(state.config.botSkillId).ordinal
    fun keep() { val s = scene.run.state(); if (scene.run.mode == 0) solo = s else race = s }
    // snapshotFlow evaluates this in a read-only snapshot. Observe the score for
    // periodic saves, then sample the active run without mutating either mode.
    AutoSaveGame(store, game.id, session, inProgress = !finished) {
        hud.let {
            val active = scene.run.state()
            if (active.mode == 0) ChickenCrossSave(active, race, mode)
            else ChickenCrossSave(solo, active, mode)
        }
    }
    fun shout(s: String, ms: Long = 1100) { scope.launch { cheer = s; chickenCrossWait(ms); if (cheer == s) cheer = null } }
    fun begin(s: ChickenCrossState) {
        val r = ChickenCrossRun(s); scene.reset(r); finished = false; raceOver = -1; cheer = null; clock.pause(); clock.ran = s.started
        scene.bot = if (s.mode == 1) ChickenCrossBot(1, (.45f + .12f * skill + min(.25f, s.level * .02f)).coerceIn(.3f, .95f), s.seed) else null
        if (s.mode == 0) solo = s else race = s
    }
    LaunchedEffect(session) { begin(if (mode == 0) solo else race) }
    fun pickMode(m: Int) { if (m == mode) return; store.playTap(); keep(); mode = m; begin(if (m == 0) solo else if (race.mode == m && raceOver < 0) race else fresh(m)) }
    fun newGame() { store.playTap(); begin(fresh(mode)) }

    fun react(out: List<ChickenCrossHappening>) {
        val r = scene.run; val t = r.time
        for (e in out) when (e.event) {
            ChickenCrossEvent.HOP -> { store.playClip("chick_hop.wav", e.who * 2 + (e.row % 3), .38f) }
            ChickenCrossEvent.BUMP -> { if (r.mode == 0) scene.blockedAt = t; store.playClip("chick_bump.wav", 0, .4f) }
            ChickenCrossEvent.COIN -> { store.playClip("chick_coin.wav", 0, .55f); scene.popups += Triple(Offset(e.x, e.row.toFloat()), t, "+1"); repeat(10) { val a = it * .628f; scene.motes.add(e.x, e.row + .5f, cos(a) * 2f, sin(a) * 2f, .07f, .5f, Color(0xFFFFD84A), 0f, 0f, 1) } }
            ChickenCrossEvent.SQUASH, ChickenCrossEvent.TRAIN -> { store.playClip(if (e.event == ChickenCrossEvent.TRAIN) "chick_train.wav" else "chick_honk.wav", 0, .6f); store.playClip("chick_squawk.wav", 0, .5f); scene.shake = .35f
                repeat(16) { val a = it * .39f; scene.motes.add(e.x, e.row + .4f, cos(a) * (2f + it % 3), sin(a) * 2.5f + 1.5f, .09f, .9f, if (e.who == 0) Color.White else Color(0xFFFFD27A), -5f, 0f, 2, 400f) }; haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
            ChickenCrossEvent.SPLASH, ChickenCrossEvent.SWEPT -> { store.playClip("chick_splash.wav", 0, .6f); repeat(14) { val a = it * .45f; scene.motes.add(e.x, e.row + .5f, cos(a) * 1.8f, sin(a) * 1.2f + 2.4f, .08f, .7f, Color(0xFFBFEFFF), -9f) }; haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
            ChickenCrossEvent.HAWK -> { store.playClip("chick_hawk.wav", 0, .6f); store.playClip("chick_squawk.wav", 0, .45f) }
            ChickenCrossEvent.BACK -> { store.playClip("chick_back.wav", 0, .4f) }
            ChickenCrossEvent.FINISH -> {}
            ChickenCrossEvent.BELL -> {}
            ChickenCrossEvent.WON -> {
                if (r.mode == 0) scope.launch { store.playClip("chick_win.wav", 0, .7f); shout("Made it across!", 1500); chickenCrossWait(1500); if (scene.run !== r) return@launch; finished = true; store.recordVaultWin(game, r.points, "Made it across!", ChickenCrossRules.stars(r.birds[0].coins, r.offered())) }
                else { raceOver = e.who; store.playClip("chick_win.wav", 0, .7f); shout(if (r.mode == 1) (if (e.who == 0) "You win the race!" else "The computer wins") else "${ChickenCrossWho[e.who]} wins!", 2200) } }
            ChickenCrossEvent.LOST -> { scope.launch { chickenCrossWait(690); if (scene.run !== r) return@launch; store.playClip("chick_lose.wav", 0, .6f); chickenCrossWait(450); if (scene.run !== r) return@launch; finished = true
                store.recordVaultLoss(game, chickenCrossWhy(r.birds[0].why), "Wait for a gap, ride the logs, and keep moving so the hawk stays away.") } }
            ChickenCrossEvent.OVER -> { scope.launch { chickenCrossWait(690); if (scene.run !== r) return@launch; store.playClip("chick_lose.wav", 0, .6f); store.updateVaultBestScore(game, r.points); chickenCrossWait(450); if (scene.run !== r) return@launch; finished = true
                store.recordVaultLoss(game, if (r.points > best && best > 0) "A new best!" else chickenCrossWhy(r.birds[0].why), "You hopped ${r.birds[0].best} rows and took ${r.birds[0].coins} coins for ${r.points} points.") } }
        }
    }

    fun hop(who: Int, dir: Int) {
        if (finished || raceOver >= 0) return
        if (clock.waiting) { clock.go(); if (scene.run.mode != 0) { if (scene.countFrom < 0f) scene.countFrom = scene.run.time }; if (scene.gate) return }
        if (scene.gate) return
        val out = ArrayList<ChickenCrossHappening>(); scene.run.hop(who, dir, out); react(out)
    }

    RunClock(clock, alive = state.activeOutcome == null && !finished && raceOver < 0, onFrame = { dt ->
        val r = scene.run; scene.motes.step(dt); scene.shake = max(0f, scene.shake - dt)
        for (i in r.birds.indices) { val want = r.birds[i].cam; scene.cam[i] += (want - scene.cam[i]) * min(1f, dt * 8f) }
        scene.popups.removeAll { r.time - it.second > .8f }
        hud = (r.birds[0].best * 100 + r.birds[0].coins + (r.birds.getOrNull(1)?.best ?: 0) * 10000)
    }) {
        val r = scene.run; val dt = 1f / clock.hz
        if (scene.gate) { if (scene.countFrom >= 0f) { val k = r.time - scene.countFrom; val before = floor(k).toInt(); r.time += dt; if (floor(r.time - scene.countFrom).toInt() != before && before < 3) store.playClip(if (before == 2) "chick_go.wav" else "chick_tick.wav", 0, .5f); if (r.time - scene.countFrom >= 3f) { scene.gate = false; r.started = true } } else r.time += dt; return@RunClock }
        val out = ArrayList<ChickenCrossHappening>()
        // Keys: arrows for the bottom chicken, the letters for the top one in a game for two.
        r.step(dt, out); scene.bot?.step(r, dt, out)
        if (out.isNotEmpty()) react(out)
    }

    val r = scene.run; val b0 = r.birds[0]
    ArcadeTable(tall = .5f..0.7f, wide = .55f..1.2f,
        top = { m, wide -> hud.let { _ ->
            if (r.mode == 0) { if (endless) GoalCard(m, if (wide) "Endless" else "Endless  ·  Best ${max(best, r.points)}", "${r.points}", if (best > 0) min(1f, r.points / best.toFloat()) else null, "${b0.coins}", "coins")
                else GoalCard(m, "Level $level", if (r.finish - b0.best <= 1) "1 row to go" else "${max(0, r.finish - b0.best)} rows to go", b0.best / r.finish.toFloat(), "${b0.coins}", "coins") }
            else { val b1 = r.birds[1]; DuoCard(m, "Race to row ${r.finish}", Side(if (r.mode == 1) "You" else "Blue", "${b0.best}", b0.best >= b1.best, ChickenCrossTint[0]), Side(if (r.mode == 1) "Computer" else "Gold", "${b1.best}", b1.best > b0.best, ChickenCrossTint[1])) } } },
        tools = { m, wide -> Column(m, verticalArrangement = Arrangement.spacedBy(if (wide) 10.dp else 8.dp)) {
            if (!state.dailyModeActive) B5ModePills(listOf("Solo", "Computer", "Two players"), mode) { pickMode(it) }
            ToolGrid(Modifier.fillMaxWidth(), wide, { ToolTile(it, Icons.Rounded.Replay, if (mode == 0) "New game" else "New race") { newGame() } },
                { if (mode == 0 && !state.dailyModeActive) EndlessTool(it, store, game.id, endless, true) }) } }
    ) { wideBoard ->
        val shape = RoundedCornerShape(28.dp)
        val split = r.mode == 2
        Box(Modifier.fillMaxSize().clip(shape).border(3.dp, Look.Cream, shape)
            .semantics { contentDescription = if (r.mode == 0) "Chicken crossing. Row ${b0.row} of ${if (r.finish > 0) r.finish else "endless"}. Tap to hop forward, swipe to step aside or back." else "Chicken race. Blue on row ${b0.row}, ${if (r.mode == 1) "computer" else "gold"} on row ${r.birds[1].row}." }
            .arcadeKeys { k, d -> if (d) { val who = if (split && (k == Key.W || k == Key.A || k == Key.S || k == Key.D)) 1 else 0
                val dir = when (k) { Key.DirectionUp, Key.W, Key.Spacebar -> 0; Key.DirectionRight, Key.D -> 1; Key.DirectionDown, Key.S -> 2; Key.DirectionLeft, Key.A -> 3; else -> -1 }
                if (dir >= 0) { hop(who, dir); true } else false } else k in listOf(Key.DirectionUp, Key.DirectionDown, Key.DirectionLeft, Key.DirectionRight, Key.W, Key.A, Key.S, Key.D, Key.Spacebar) }
            .pointerInput(session, split, wideBoard) { awaitPointerEventScope {
                val starts = HashMap<PointerId, Offset>()
                while (true) { val ev = awaitPointerEvent()
                    for (c in ev.changes) {
                        if (c.pressed && !c.previousPressed) starts[c.id] = c.position
                        if (!c.pressed && c.previousPressed) { val s0 = starts.remove(c.id) ?: continue; val d = c.position - s0
                            val sideBySide = size.width > size.height
                            val who = if (!split) 0 else if (sideBySide) (if (s0.x < size.width / 2) 0 else 1) else (if (s0.y > size.height / 2) 0 else 1)
                            var dir = if (d.getDistance() < 22.dp.toPx()) 0 else if (abs(d.x) > abs(d.y)) (if (d.x > 0) 1 else 3) else (if (d.y < 0) 0 else 2)
                            if (split && !sideBySide && who == 1 && d.getDistance() >= 22.dp.toPx()) dir = (dir + 2) % 4
                            hop(who, dir) }
                        c.consume() } }
            } }
        ) {
            Canvas(Modifier.fillMaxSize()) { clock.frame
                val sh = if (scene.shake > 0f) sin(scene.shake * 70f) * scene.shake * 14f else 0f
                translate(sh, 0f) {
                    if (!split) drawChickenCrossView(scene, 0, Rect(Offset.Zero, size), false, sprites, ink, dark)
                    else if (size.width > size.height) { drawChickenCrossView(scene, 0, Rect(0f, 0f, size.width / 2, size.height), false, sprites, ink, dark); drawChickenCrossView(scene, 1, Rect(size.width / 2, 0f, size.width, size.height), false, sprites, ink, dark)
                        chickenCrossDivider(Offset(size.width / 2, 0f), Offset(size.width / 2, size.height), 10.dp.toPx()) }
                    else { drawChickenCrossView(scene, 0, Rect(0f, size.height / 2, size.width, size.height), false, sprites, ink, dark); drawChickenCrossView(scene, 1, Rect(0f, 0f, size.width, size.height / 2), true, sprites, ink, dark)
                        chickenCrossDivider(Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 10.dp.toPx()) }
                }
                if (!split && r.time - scene.blockedAt < 1.15f && !r.over) {
                    readableText(ink, "Swipe sideways to go around", Offset(size.width / 2, size.height * .14f),
                        min(16f * density, size.width * .048f), Color.White)
                }
                if (scene.gate && scene.countFrom >= 0f) { val k = r.time - scene.countFrom; val n = 3 - floor(k).toInt(); val f = k - floor(k)
                    val word = if (n > 0) "$n" else "Go!"; val big = min(size.width, size.height) * .17f / density * (1.3f - .3f * f)
                    val disc = min(size.width, size.height) * .2f * (1.1f - .1f * f)
                    for (c in if (split && size.height > size.width) listOf(Offset(size.width / 2, size.height * .75f), Offset(size.width / 2, size.height * .25f)) else listOf(Offset(size.width / 2, size.height * .45f))) {
                        drawCircle(Color(0xFF2A1F45), disc, c, alpha = .55f * (1f - f * .4f)); drawCircle(if (n > 0) Color(0xFFFFD84A) else Color(0xFF6BE38A), disc, c, style = Stroke(disc * .08f), alpha = 1f - f * .5f) }
                    if (split && size.height > size.width) { boardWords(ink, word, Offset(size.width / 2, size.height * .75f), big, Color.White, shadow = true, alpha = 1f - f * .5f); rotate(180f, Offset(size.width / 2, size.height * .25f)) { boardWords(ink, word, Offset(size.width / 2, size.height * .25f), big, Color.White, shadow = true, alpha = 1f - f * .5f) } }
                    else boardWords(ink, word, Offset(size.width / 2, size.height * .45f), big, Color.White, shadow = true, alpha = 1f - f * .5f) }
            }
            SparkLayer(sparks, Modifier.fillMaxSize())
            if (raceOver < 0) StartCard(clock, if (r.mode == 0) "Tap to hop" else if (r.mode == 1) "Tap to race" else "Tap to start the race", if (r.mode == 0) "Swipe to step aside" else "First over row ${r.finish} wins", show = !finished, at = BiasAlignment(0f, if (split && !wideBoard) 0f else .35f))
            if (raceOver >= 0) Box(Modifier.align(Alignment.Center).padding(24.dp)) { ChickenCrossRaceCard(if (r.mode == 1) (if (raceOver == 0) "You win the race!" else "The computer wins") else "${ChickenCrossWho[raceOver]} wins!", "${r.birds[0].best} rows to ${r.birds[1].best}") { newGame() } }
        }
        Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
    }
}

@Composable
private fun ChickenCrossRaceCard(title: String, line: String, again: () -> Unit) = androidx.compose.material3.Surface(shape = RoundedCornerShape(28.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 12.dp) {
    Column(Modifier.padding(horizontal = 26.dp, vertical = 20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        androidx.compose.material3.Text(title, fontSize = 24.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Black)
        androidx.compose.material3.Text(line, color = Look.InkSoft, fontSize = 15.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
        androidx.compose.material3.Button(onClick = again, colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = Look.Plum, contentColor = Color.White)) {
            androidx.compose.material3.Icon(Icons.Rounded.Replay, null); Spacer(Modifier.width(8.dp)); androidx.compose.material3.Text("Race again", fontSize = 17.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold) }
    }
}
private val Int.sp get() = androidx.compose.ui.unit.TextUnit(this.toFloat(), androidx.compose.ui.unit.TextUnitType.Sp)

private fun chickenCrossWhy(e: ChickenCrossEvent) = when (e) { ChickenCrossEvent.SPLASH -> "Splash!"; ChickenCrossEvent.SWEPT -> "Swept away"; ChickenCrossEvent.TRAIN -> "Hit by the train"; ChickenCrossEvent.HAWK -> "The hawk got you"; else -> "Knocked over" }

// ==================== DRAWING ====================

/** One player's view of the world in [area]; [turned] draws it upside down for the player across the table. */
private fun DrawScope.drawChickenCrossView(scene: ChickenCrossScene, who: Int, area: Rect, turned: Boolean, sprites: MatchSprites, ink: TextMeasurer, dark: Boolean) {
    clipRect(area.left, area.top, area.right, area.bottom) {
        if (turned) rotate(180f, area.center) { chickenCrossWorld(scene, who, area, sprites, ink, dark) } else chickenCrossWorld(scene, who, area, sprites, ink, dark)
    }
}

private class ChickenCrossCam(val area: Rect, cam: Float) {
    val cell = min(area.width / (ChickenCrossRules.COLS + .7f), area.height / (11.5f * .84f)); val rowH = cell * .84f; val lift = cell * .62f
    val left = area.left + (area.width - cell * ChickenCrossRules.COLS) / 2; val bottom = area.bottom - rowH * .35f; val cam = cam
    /** The near edge of row [r] on screen. */
    fun near(r: Float) = bottom - (r - cam) * rowH
    fun x(c: Float) = left + c * cell
    val rows get() = (area.height / rowH).toInt() + 3
}

private fun DrawScope.chickenCrossWorld(scene: ChickenCrossScene, who: Int, area: Rect, sprites: MatchSprites, ink: TextMeasurer, dark: Boolean) {
    val run = scene.run; val t = run.time; val v = ChickenCrossCam(area, scene.cam[who])
    drawRect(if (dark) Color(0xFF1B2A22) else Color(0xFF8BD35C), area.topLeft, area.size)
    val first = floor(v.cam).toInt() - 1; val last = first + v.rows
    // Ground first, far rows to near, then everything standing on each row from far to near.
    for (r in last downTo first) chickenCrossGround(run, run.world.lane(r), r, v, t, dark)
    for (r in last downTo first) {
        val lane = run.world.lane(r)
        chickenCrossThings(run, lane, r, v, t, dark, sprites)
        for ((i, b) in run.birds.withIndex()) { val shown = if (b.flying) b.fromRow + (b.row - b.fromRow) * b.hop else b.row.toFloat(); if (floor(shown + .5f).toInt() == r || (b.dead >= 0 && b.row == r)) chickenCrossBird(scene, i, b, v, t, if (i == who || run.mode == 0) 1f else .6f, dark) }
    }
    // On a wide board the strips beside the nine columns are shaded, like the edges of the world.
    val edgeL = v.x(0f); val edgeR = v.x(ChickenCrossRules.COLS.toFloat())
    if (edgeL - area.left > 2f) { drawRect(Color(0xFF14102A), area.topLeft, Size(edgeL - area.left, area.height), alpha = .42f); drawRect(Color(0xFF14102A), Offset(edgeR, area.top), Size(area.right - edgeR, area.height), alpha = .42f)
        drawLine(Color.White, Offset(edgeL, area.top), Offset(edgeL, area.bottom), 1.5f, alpha = .25f); drawLine(Color.White, Offset(edgeR, area.top), Offset(edgeR, area.bottom), 1.5f, alpha = .25f) }
    // Coins taken, feathers, splashes.
    scene.motes.each { m -> val p = Offset(v.x(m.x), v.near(m.y) - v.lift * .5f); when (m.kind) {
        1 -> drawCircle(m.color, m.r * v.cell, p, alpha = 1f - m.k)
        2 -> rotate(m.turn, p) { drawOval(m.color, p - Offset(m.r * v.cell, m.r * v.cell * .45f), Size(m.r * v.cell * 2, m.r * v.cell * .9f), alpha = 1f - m.k) }
        else -> drawCircle(m.color, m.r * v.cell, p, alpha = (1f - m.k) * .9f) } }
    for ((at, t0, word) in scene.popups) { val k = (t - t0) / .8f; boardWords(ink, word, Offset(v.x(at.x), v.near(at.y) - v.lift * (1.3f + k)), v.cell * .32f / density, Color(0xFFFFE066), shadow = true, alpha = 1f - k) }
    // The hawk, diving for a chicken that stayed too long at the bottom.
    for (b in run.birds) if (b.dead >= 0 && b.why == ChickenCrossEvent.HAWK) { val k = ((t - b.dead) / 1.2f).coerceIn(0f, 1f); val y = if (k < .4f) area.top + (v.near(b.row.toFloat()) - area.top) * (k / .4f) else v.near(b.row.toFloat()) - (k - .4f) / .6f * area.height
        chickenCrossHawk(Offset(v.x(b.x) + sin(k * 6f) * v.cell * .3f, y - v.lift), v.cell, t) }
    // Rows to go, at the side.
    if (run.finish > 0) { val h = area.height * .5f; val top = area.top + area.height * .22f; val x = area.right - v.cell * .22f
        drawRoundRect(Color.Black, Offset(x - v.cell * .07f, top), Size(v.cell * .14f, h), CornerRadius(v.cell * .07f), alpha = .3f)
        for ((i, b) in run.birds.withIndex()) { val k = (b.best / run.finish.toFloat()).coerceIn(0f, 1f); val p = Offset(x, top + h * (1f - k)); drawCircle(Color.White, v.cell * .14f, p); drawCircle(if (run.mode == 0) Color(0xFFFF6B4A) else ChickenCrossTint[i], v.cell * .1f, p) }
        drawLine(Color.White, Offset(x - v.cell * .12f, top), Offset(x + v.cell * .12f, top), v.cell * .05f) }
    if (run.mode != 0) { val b = run.birds[who]; val label = (if (run.mode == 1 && who == 0) "You" else ChickenCrossWho[who]) + "  ${b.best}/${run.finish}"
        boardWords(ink, label, Offset(area.left + v.cell * .3f, area.top + v.cell * .45f), v.cell * .28f / density, Color.White, shadow = true, align = 0f)
        if (b.dead >= 0) { val k = ((t - b.dead) / ChickenCrossRules.WAIT).coerceIn(0f, 1f); boardWords(ink, "Back in a moment…", Offset(area.center.x, area.top + area.height * .3f), v.cell * .3f / density, Color.White, shadow = true, alpha = 1f - k * .3f) } }
    if (dark) drawRect(Brush.verticalGradient(listOf(Color(0xFF0A1020).copy(alpha = .5f), Color.Transparent), area.top, area.top + area.height * .35f), area.topLeft, Size(area.width, area.height * .35f))
}

private fun DrawScope.chickenCrossGround(run: ChickenCrossRun, lane: ChickenCrossLane, r: Int, v: ChickenCrossCam, t: Float, dark: Boolean) {
    val y0 = v.near(r + 1f); val y1 = v.near(r.toFloat())
    val l = v.area.left; val wd = v.area.width
    when (lane.kind) {
        ChickenCrossKind.GRASS -> {
            val c = if (dark) (if (r % 2 == 0) Color(0xFF2E5A3A) else Color(0xFF2A5435)) else (if (r % 2 == 0) Color(0xFF94DE62) else Color(0xFF88D457))
            drawRect(c, Offset(l, y0), Size(wd, y1 - y0 + 1f))
            for (k in 0 until 7) { val sx = v.x(scatter(r * 7 + k, 3) * ChickenCrossRules.COLS); val sy = y0 + (y1 - y0) * scatter(r * 7 + k, 4); drawLine(if (dark) Color(0xFF3C7048) else Color(0xFF6FC044), Offset(sx, sy), Offset(sx + v.cell * .05f, sy - v.cell * .14f), v.cell * .04f) }
            if (scatter(r, 9) < .5f) { val fx = v.x(scatter(r, 10) * ChickenCrossRules.COLS); drawCircle(if (scatter(r, 11) < .5f) Color(0xFFFFF27A) else Color(0xFFFFFFFF), v.cell * .06f, Offset(fx, (y0 + y1) / 2)) }
            if (run.finish > 0 && r == run.finish) { val n = 18; val cw = wd / n; for (i in 0 until n) for (j in 0 until 2) if ((i + j) % 2 == 0) drawRect(Color.White, Offset(l + i * cw, y0 + j * (y1 - y0) / 2), Size(cw, (y1 - y0) / 2), alpha = .85f) else drawRect(Color(0xFF22222A), Offset(l + i * cw, y0 + j * (y1 - y0) / 2), Size(cw, (y1 - y0) / 2), alpha = .85f) }
        }
        ChickenCrossKind.ROAD -> {
            drawRect(if (dark) Color(0xFF2A2E3A) else Color(0xFF545A6A), Offset(l, y0), Size(wd, y1 - y0 + 1f))
            val above = run.world.lane(r + 1).kind == ChickenCrossKind.ROAD
            if (above) { var x = l + v.cell * .2f; while (x < l + wd) { drawLine(Color.White, Offset(x, y0), Offset(x + v.cell * .5f, y0), v.cell * .05f, alpha = .6f); x += v.cell } }
            else drawRect(if (dark) Color(0xFF5A5E6C) else Color(0xFFB9BCC6), Offset(l, y0 - v.cell * .05f), Size(wd, v.cell * .1f))
            if (run.world.lane(r - 1).kind != ChickenCrossKind.ROAD) drawRect(if (dark) Color(0xFF4A4E5A) else Color(0xFF9EA2AE), Offset(l, y1 - v.cell * .08f), Size(wd, v.cell * .08f))
            if (lane.coin >= 0) chickenCrossCoin(run, lane, r, v, t)
        }
        ChickenCrossKind.RIVER -> {
            drawRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF173E66), Color(0xFF1E4D7A)) else listOf(Color(0xFF3FB4F0), Color(0xFF5BC8F5)), y0, y1), Offset(l, y0), Size(wd, y1 - y0 + 1f))
            for (k in 0 until 6) { val ph = (t * (.3f + lane.speed * .25f) * lane.dir + scatter(r * 6 + k, 7) * 9f) % 9f; val px = v.x(if (ph < 0) ph + 9f else ph); val py = y0 + (y1 - y0) * (.25f + .5f * scatter(r * 6 + k, 8)); drawLine(Color.White, Offset(px, py), Offset(px + v.cell * .35f, py), v.cell * .04f, StrokeCap.Round, alpha = .35f) }
            if (run.world.lane(r + 1).kind != ChickenCrossKind.RIVER) drawRect(Color.Black, Offset(l, y0), Size(wd, v.cell * .14f), alpha = .18f)
        }
        ChickenCrossKind.RAIL -> {
            drawRect(if (dark) Color(0xFF3E3A40) else Color(0xFF9C9187), Offset(l, y0), Size(wd, y1 - y0 + 1f))
            var x = l + v.cell * .1f; while (x < l + wd) { drawRect(if (dark) Color(0xFF4A3424) else Color(0xFF7A5234), Offset(x, y0 + (y1 - y0) * .18f), Size(v.cell * .22f, (y1 - y0) * .64f)); x += v.cell * .55f }
            for (f in listOf(.32f, .68f)) { drawRect(Color(0xFFDDE2EA), Offset(l, y0 + (y1 - y0) * f - v.cell * .04f), Size(wd, v.cell * .08f)); drawRect(Color.Black, Offset(l, y0 + (y1 - y0) * f + v.cell * .04f), Size(wd, v.cell * .03f), alpha = .3f) }
        }
    }
    if (dark) drawRect(Color.Black, Offset(l, y0), Size(wd, y1 - y0 + 1f), alpha = .08f)
}

/** An upright box on the ground, seen from the front and above: [x0]..[x1] across, standing [h] cells tall in row [r]. */
private fun DrawScope.chickenCrossBox(v: ChickenCrossCam, x0: Float, x1: Float, r: Float, d0: Float, d1: Float, h: Float, top: Color, front: Color, rise: Float = 0f) {
    val yN = v.near(r) - (d0 * v.rowH); val yF = v.near(r) - (d1 * v.rowH); val up = h * v.lift + rise * v.lift
    val xa = v.x(x0); val xb = v.x(x1)
    drawRect(front, Offset(xa, yN - up), Size(xb - xa, up - rise * v.lift))
    drawRect(top, Offset(xa, yF - up), Size(xb - xa, yN - yF))
}

private fun DrawScope.chickenCrossThings(run: ChickenCrossRun, lane: ChickenCrossLane, r: Int, v: ChickenCrossCam, t: Float, dark: Boolean, sprites: MatchSprites) {
    val rf = r.toFloat()
    when (lane.kind) {
        ChickenCrossKind.GRASS -> {
            for (c in lane.blocks.sorted()) { val big = scatter(r * 11 + c, 2) < .65f; val cx = c.toFloat()
                // A shadow, then a tree of stacked leafy blocks or a rock.
                drawOval(Color.Black, Offset(v.x(cx + .1f), v.near(rf) - v.rowH * .55f), Size(v.cell * .95f, v.rowH * .45f), alpha = .18f)
                if (big) { chickenCrossBox(v, cx + .38f, cx + .62f, rf, .38f, .62f, .5f, Color(0xFF9A6A3E), Color(0xFF7A4E2A))
                    val g = if (dark) listOf(Color(0xFF3F8A4E), Color(0xFF2C6A3A)) else listOf(Color(0xFF63C25A), Color(0xFF3E9A40)); val tall = 1f + scatter(r * 11 + c, 5) * .7f
                    chickenCrossBox(v, cx + .12f, cx + .88f, rf, .14f, .86f, tall, g[0], g[1], .45f)
                    chickenCrossBox(v, cx + .24f, cx + .76f, rf, .26f, .74f, .32f, lerp(g[0], Color.White, .12f), g[1], .45f + tall)
                    drawRect(Color.White, Offset(v.x(cx + .16f), v.near(rf) - v.rowH * .86f - (tall + .45f) * v.lift), Size(v.cell * .3f, v.cell * .07f), alpha = .2f) }
                else chickenCrossBox(v, cx + .16f, cx + .84f, rf, .2f, .8f, .45f, if (dark) Color(0xFF8A8E9A) else Color(0xFFC3C7D0), if (dark) Color(0xFF5E626E) else Color(0xFF8F94A0)) }
            if (lane.coin >= 0) chickenCrossCoin(run, lane, r, v, t)
            if (run.finish > 0 && r == run.finish) for (side in listOf(.2f, ChickenCrossRules.COLS - .2f)) { val p = Offset(v.x(side), v.near(rf + .5f)); drawLine(Color(0xFFEDEDED), p, p - Offset(0f, v.lift * 2.4f), v.cell * .06f)
                val wave = sin(t * 5f + side) * v.cell * .08f; drawPath(Path().apply { moveTo(p.x, p.y - v.lift * 2.4f); lineTo(p.x + (if (side < 1f) 1 else -1) * v.cell * .7f, p.y - v.lift * 2.15f + wave); lineTo(p.x, p.y - v.lift * 1.9f); close() }, Color(0xFFFF4A5A)) }
        }
        ChickenCrossKind.ROAD -> for (i in 0 until lane.count) { val a = lane.itemX(i, t); val len = lane.len(i); if (a > ChickenCrossRules.COLS + 1 || a + len < -1) continue
            chickenCrossCar(v, a, len, rf, lane.dir, ChickenCrossCars[(lane.style + i) % ChickenCrossCars.size], dark) }
        ChickenCrossKind.RIVER -> for (i in 0 until lane.count) { val a = lane.itemX(i, t); val len = lane.len(i); if (a > ChickenCrossRules.COLS + 1 || a + len < -1) continue
            if (lane.speed == 0f) { val c = Offset(v.x(a + .5f), v.near(rf + .5f)); drawOval(Color(0xFF2E8A3E), Offset(c.x - v.cell * .42f, c.y - v.rowH * .34f), Size(v.cell * .84f, v.rowH * .68f)); drawOval(Color(0xFF4FC25A), Offset(c.x - v.cell * .38f, c.y - v.rowH * .36f), Size(v.cell * .76f, v.rowH * .62f))
                drawPath(Path().apply { moveTo(c.x, c.y); lineTo(c.x + v.cell * .4f, c.y - v.rowH * .12f); lineTo(c.x + v.cell * .4f, c.y + v.rowH * .1f); close() }, if (Look.dark) Color(0xFF1E4D7A) else Color(0xFF4CC0F3)) }
            else { val bob = sin(t * 2.4f + i + r) * .03f
                chickenCrossBox(v, a + .04f, a + len - .04f, rf, .16f, .84f, .22f, Color(0xFFB07A48), Color(0xFF8A5A30), bob)
                for (k in 1 until len.toInt()) drawLine(Color(0xFF7A4A24), Offset(v.x(a + k), v.near(rf) - v.rowH * .84f - (.22f + bob) * v.lift), Offset(v.x(a + k), v.near(rf) - v.rowH * .16f - (.22f + bob) * v.lift), v.cell * .03f, alpha = .5f)
                for (e in listOf(a + .04f, a + len - .04f)) { val c = Offset(v.x(e), v.near(rf) - v.rowH * .16f - (.11f + bob) * v.lift); drawOval(Color(0xFFD8A870), Offset(c.x - v.cell * .1f, c.y - v.lift * .13f), Size(v.cell * .2f, v.lift * .26f)) } } }
        ChickenCrossKind.RAIL -> {
            val wait = lane.trainIn(t); val warn = wait in 0.01f..1.6f || wait == 0f; val p = Offset(v.x(lane.dir.let { if (it > 0) .35f else ChickenCrossRules.COLS - .35f }), v.near(rf + .15f))
            drawLine(Color(0xFF3A3E48), p, p - Offset(0f, v.lift * 1.6f), v.cell * .07f); drawRoundRect(Color(0xFF22252E), p - Offset(v.cell * .16f, v.lift * 1.9f), Size(v.cell * .32f, v.lift * .5f), CornerRadius(v.cell * .08f))
            val on = warn && ((t * 4f).toInt() % 2 == 0); drawCircle(if (on) Color(0xFFFF3B3B) else Color(0xFF5A2A2A), v.cell * .09f, p - Offset(0f, v.lift * 1.65f))
            if (on) drawCircle(Color(0xFFFF3B3B), v.cell * .5f, p - Offset(0f, v.lift * 1.65f), alpha = .25f)
            lane.train(t)?.let { (h, tail) -> val lo = min(h, tail); val hi = max(h, tail); val cars = ((hi - lo) / 3f).toInt()
                for (k in 0 until cars) { val x0 = lo + k * 3f + .08f; val x1 = x0 + 2.84f; val head = (lane.dir > 0 && k == cars - 1) || (lane.dir < 0 && k == 0)
                    chickenCrossBox(v, x0, x1, rf, .1f, .9f, 1.05f, if (head) Color(0xFFFF5A4A) else Color(0xFF3E6BD8), if (head) Color(0xFFC23A30) else Color(0xFF2A4CA0))
                    for (wi in 0 until 4) drawRect(Color(0xFFBFE6FF), Offset(v.x(x0 + .3f + wi * .65f), v.near(rf) - v.rowH * .1f - v.lift * .85f), Size(v.cell * .4f, v.lift * .3f)) } }
        }
    }
}

private fun DrawScope.chickenCrossCoin(run: ChickenCrossRun, lane: ChickenCrossLane, r: Int, v: ChickenCrossCam, t: Float) {
    if (r * 16 + lane.coin in run.taken) return
    val c = Offset(v.x(lane.coin + .5f), v.near(r + .5f) - v.lift * (.45f + .08f * sin(t * 3f + r))); val sx = abs(cos(t * 2.6f + r))
    drawOval(Color.Black, Offset(c.x - v.cell * .2f, v.near(r + .5f) - v.rowH * .08f), Size(v.cell * .4f, v.rowH * .16f), alpha = .2f)
    drawOval(Color(0xFFB8860B), Offset(c.x - v.cell * .22f * sx - v.cell * .03f, c.y - v.cell * .22f), Size(v.cell * .44f * sx + v.cell * .06f, v.cell * .44f))
    drawOval(Color(0xFFFFD84A), Offset(c.x - v.cell * .2f * sx, c.y - v.cell * .2f), Size(v.cell * .4f * sx + .1f, v.cell * .4f))
    if (sx > .4f) drawRect(Color(0xFFB8860B), Offset(c.x - v.cell * .03f * sx, c.y - v.cell * .1f), Size(v.cell * .06f * sx, v.cell * .2f))
}

private fun DrawScope.chickenCrossCar(v: ChickenCrossCam, a: Float, len: Float, r: Float, dir: Int, paint: Color, dark: Boolean) {
    val x0 = a + .06f; val x1 = a + len - .06f
    drawOval(Color.Black, Offset(v.x(x0), v.near(r) - v.rowH * .78f), Size((x1 - x0) * v.cell, v.rowH * .6f), alpha = .22f)
    // Wheels, body, cabin and glass.
    for (wx in listOf(x0 + .18f, x1 - .3f)) drawRect(Color(0xFF1E1E24), Offset(v.x(wx), v.near(r) - v.rowH * .2f - v.lift * .16f), Size(v.cell * .14f, v.lift * .16f))
    chickenCrossBox(v, x0, x1, r, .16f, .84f, .42f, lerp(paint, Color.White, .15f), lerp(paint, Color.Black, .22f), .12f)
    val front = if (dir > 0) x1 else x0
    if (len >= 2f) { val cab = if (dir > 0) (x1 - .7f to x1 - .05f) else (x0 + .05f to x0 + .7f); chickenCrossBox(v, cab.first, cab.second, r, .2f, .8f, .42f, lerp(paint, Color.White, .3f), lerp(paint, Color.Black, .15f), .54f)
        val box = if (dir > 0) (x0 + .05f to x1 - .78f) else (x0 + .78f to x1 - .05f); chickenCrossBox(v, box.first, box.second, r, .18f, .82f, .58f, Color(0xFFF2F2F2), Color(0xFFC9CCD4), .54f) }
    else { chickenCrossBox(v, x0 + .2f, x1 - .2f, r, .24f, .76f, .3f, lerp(paint, Color.White, .3f), Color(0xFF243044), .54f)
        drawRect(Color(0xFFAEE3FF), Offset(v.x(x0 + .26f), v.near(r) - v.rowH * .24f - v.lift * .8f), Size((x1 - x0 - .52f) * v.cell, v.lift * .18f), alpha = .9f) }
    // Headlights at the front.
    val hl = Offset(v.x(front) - dir * v.cell * .05f, v.near(r) - v.rowH * .16f - v.lift * .36f); drawCircle(Color(0xFFFFF4C2), v.cell * .06f, hl)
    if (dark) drawPath(Path().apply { moveTo(hl.x, hl.y - v.cell * .05f); lineTo(hl.x + dir * v.cell * 1.6f, hl.y - v.cell * .35f); lineTo(hl.x + dir * v.cell * 1.6f, hl.y + v.cell * .3f); close() }, Color(0xFFFFF4C2), alpha = .18f)
}

/** A blocky chicken: white for the first player, gold for the second. */
private fun DrawScope.chickenCrossBird(scene: ChickenCrossScene, i: Int, b: ChickenCrossBird, v: ChickenCrossCam, t: Float, alpha: Float, dark: Boolean) {
    val run = scene.run
    var x = b.x; var row = b.row.toFloat(); var up = 0f; var sx = 1f; var sy = 1f; var a = alpha
    if (b.flying) { val k = b.hop; x = b.fromX + (b.x - b.fromX) * k; row = b.fromRow + (b.row - b.fromRow) * k; up = sin(k * PI.toFloat()) * .55f; sy = 1f + .15f * sin(k * PI.toFloat()); sx = 1f / sy }
    else { val since = t - (b.dead.takeIf { it >= 0 } ?: -9f); if (b.dead < 0) { val bk = t - b.bump; if (bk in 0f..0.2f) { x += (if (b.face == 1) .12f else if (b.face == 3) -.12f else 0f) * sin(bk / .2f * PI.toFloat()); row += (if (b.face == 0) .12f else if (b.face == 2) -.12f else 0f) * sin(bk / .2f * PI.toFloat()) } }
        if (b.dead >= 0) when (b.why) {
            ChickenCrossEvent.SQUASH -> { sy = .18f; sx = 1.35f }
            ChickenCrossEvent.TRAIN -> { val k = min(1f, since / .8f); x += k * 4f; up = sin(k * PI.toFloat()) * 1.5f; a *= 1f - k }
            ChickenCrossEvent.SPLASH, ChickenCrossEvent.SWEPT -> { up = -min(1f, since / .6f) * .6f; a *= (1f - since / .7f).coerceIn(0f, 1f) }
            ChickenCrossEvent.HAWK -> { val k = ((since - .48f) / .72f).coerceIn(0f, 1f); up = k * 9f; if (since < .48f) Unit }
            else -> {}
        } }
    if (a <= 0f) return
    val body = if (i == 0) Color(0xFFFAFAF7) else Color(0xFFFFC94A); val side = if (i == 0) Color(0xFFD9D9D2) else Color(0xFFE3A52C)
    val baseX = v.x(x); val ground = v.near(row + .5f)
    drawOval(Color.Black, Offset(baseX - v.cell * .42f, ground - v.rowH * .2f), Size(v.cell * .84f, v.rowH * .4f), alpha = .25f * a * (1f - min(.8f, up * .6f)))
    val lift = up * v.lift
    scale(sx * 1.45f, sy * 1.45f, Offset(baseX, ground)) {
        val w0 = x - .27f; val w1 = x + .27f
        // Legs, body, wing, head, comb, beak and eyes.
        drawRect(Color(0xFFFF9A2E), Offset(v.x(x - .14f), ground - v.lift * .22f - lift), Size(v.cell * .06f, v.lift * .22f), alpha = a); drawRect(Color(0xFFFF9A2E), Offset(v.x(x + .08f), ground - v.lift * .22f - lift), Size(v.cell * .06f, v.lift * .22f), alpha = a)
        val by = ground - v.rowH * .1f - lift; val top = by - v.lift * .7f
        drawRect(side, Offset(v.x(w0), top + v.rowH * .36f), Size((w1 - w0) * v.cell, by - top - v.rowH * .36f), alpha = a)
        drawRect(body, Offset(v.x(w0), top), Size((w1 - w0) * v.cell, v.rowH * .36f), alpha = a)
        drawRect(Color.White, Offset(v.x(w0 + .04f), top + v.rowH * .03f), Size(v.cell * .16f, v.rowH * .06f), alpha = .6f * a)
        val wingX = if (b.face == 3) w1 - .1f else w0 - .05f; drawRect(lerp(side, Color.Black, .08f), Offset(v.x(wingX), by - v.lift * .42f), Size(v.cell * .14f, v.lift * .26f), alpha = a)
        drawRect(Color(0xFFFF4A4A), Offset(v.x(x - .07f), top - v.lift * .14f), Size(v.cell * .14f, v.lift * .16f), alpha = a)
        val face = b.face; val beak = when (face) { 1 -> Offset(v.x(w1), by - v.lift * .5f); 3 -> Offset(v.x(w0) - v.cell * .14f, by - v.lift * .5f); 2 -> Offset(v.x(x - .07f), by - v.lift * .32f); else -> Offset(v.x(x - .07f), top - v.lift * .02f) }
        drawRect(Color(0xFFFF9A2E), beak, Size(v.cell * .14f, v.lift * .12f), alpha = a)
        if (face != 0) { val ex = when (face) { 1 -> listOf(x + .14f); 3 -> listOf(x - .2f); else -> listOf(x - .14f, x + .08f) }; for (e in ex) drawRect(Color(0xFF1A1A1A), Offset(v.x(e), by - v.lift * .62f), Size(v.cell * .06f, v.lift * .09f), alpha = a) }
        if (run.mode != 0) drawRect(ChickenCrossTint[i], Offset(v.x(w0), by - v.lift * .3f), Size((w1 - w0) * v.cell, v.lift * .07f), alpha = a)
    }
    if (dark) drawCircle(Color(0xFFFFF4C8), v.cell * .7f, Offset(baseX, ground - v.lift * .6f), alpha = .06f)
}

private fun DrawScope.chickenCrossHawk(c: Offset, cell: Float, t: Float) {
    val flap = sin(t * 14f) * cell * .3f
    val p = Path().apply { moveTo(c.x, c.y); quadraticBezierTo(c.x - cell * .8f, c.y - cell * .3f - flap, c.x - cell * 1.5f, c.y + flap * .3f); quadraticBezierTo(c.x - cell * .7f, c.y + cell * .05f, c.x, c.y + cell * .25f)
        quadraticBezierTo(c.x + cell * .7f, c.y + cell * .05f, c.x + cell * 1.5f, c.y + flap * .3f); quadraticBezierTo(c.x + cell * .8f, c.y - cell * .3f - flap, c.x, c.y); close() }
    drawPath(p, Color(0xFF4A3426)); drawCircle(Color(0xFFF2EEE6), cell * .16f, c - Offset(0f, cell * .1f)); drawRect(Color(0xFFFFB02E), c + Offset(-cell * .05f, -cell * .02f), Size(cell * .1f, cell * .1f))
}

// ==================== COVER AND GUIDE ====================

internal val ChickenCrossCover: DrawScope.(TextMeasurer) -> Unit = { ink ->
    val run = ChickenCrossRun(ChickenCrossRules.new(4, false, 0, 7).copy(time = 3.4f)); val scene = ChickenCrossScene(run); scene.cam[0] = 0.2f
    run.birds[0].row = 2; run.birds[0].x = 4.5f
    chickenCrossWorld(scene, 0, Rect(Offset.Zero, size), MatchSprites(), ink, false)
}

private fun guideRun(t: Float, setup: (ChickenCrossRun) -> Unit): ChickenCrossScene { val run = ChickenCrossRun(ChickenCrossRules.new(4, false, 0, 11).copy(time = t)); setup(run); return ChickenCrossScene(run).also { it.cam[0] = run.birds[0].row - 1.5f } }

internal val ChickenCrossGuide = listOf(
    GuidePage("Tap to hop", "Tap anywhere and your chicken hops one row forward. Wait for a gap in the traffic.", 3f) { t, ink ->
        val sc = guideRun(1f + t) { r -> r.birds[0].row = 1 + min(2, (t / .9f).toInt()); r.birds[0].x = 4.5f; val k = (t / .9f) % 1f; if (k < .15f && t < 2.7f && t > .9f) { r.birds[0].fromRow = r.birds[0].row - 1; r.birds[0].fromX = 4.5f; r.birds[0].hop = k / .15f } }
        chickenCrossWorld(sc, 0, Rect(Offset.Zero, size), MatchSprites(), ink, Look.dark); if ((t / .9f) % 1f < .25f) drawFinger(Offset(size.width * .7f, size.height * .8f), size.width * .12f, 1f, true)
    },
    GuidePage("Swipe to step aside", "Swipe left or right to step sideways, or down to step back.", 3f) { t, ink ->
        val sc = guideRun(2f + t) { r -> r.birds[0].row = 2; r.birds[0].x = 4.5f + (if (t > 1f) 1f else 0f) + (if (t > 2f) 1f else 0f) }
        chickenCrossWorld(sc, 0, Rect(Offset.Zero, size), MatchSprites(), ink, Look.dark); val k = (t % 1f); drawFinger(Offset(size.width * (.45f + .25f * k), size.height * .82f), size.width * .12f, 1f, true)
    },
    GuidePage("Ride the logs", "Water sinks a chicken. Hop on logs and lily pads, and get off before they carry you away.", 3f) { t, ink ->
        val sc = guideRun(5f + t) { r -> var row = 2; for (k in 0 until 60) if (r.world.lane(k).kind == ChickenCrossKind.RIVER && r.world.lane(k).speed > 0f) { row = k; break }
            val lane = r.world.lane(row); r.birds[0].row = row; r.birds[0].x = (lane.itemX(0, r.time) + lane.len(0) / 2).coerceIn(.5f, 8.5f) }
        chickenCrossWorld(sc, 0, Rect(Offset.Zero, size), MatchSprites(), ink, Look.dark)
    },
    GuidePage("Keep moving", "Trains come when the red light flashes. Dawdle at the bottom and the hawk swoops. Grab the coins!", 3f) { t, ink ->
        val sc = guideRun(t) { r -> r.birds[0].row = 3; r.birds[0].x = 4.5f }
        chickenCrossWorld(sc, 0, Rect(Offset.Zero, size), MatchSprites(), ink, Look.dark); chickenCrossHawk(Offset(size.width * (.2f + .6f * ((t / 3f) % 1f)), size.height * .2f), size.width / 9.7f, t)
    }
)

/** Waits on the screen's own frames, so it keeps pace with drawing. */
private suspend fun chickenCrossWait(ms: Long) { val t0 = withFrameMillis { it }; while (withFrameMillis { it } - t0 < ms) Unit }

/** The band between the two players' halves: a dark strip edged in each player's colour. */
private fun DrawScope.chickenCrossDivider(a: Offset, b: Offset, w: Float) {
    val across = if (a.x == b.x) Offset(1f, 0f) else Offset(0f, 1f)
    drawLine(Color(0xFF2A1F45), a, b, w)
    drawLine(ChickenCrossTint[1], a - across * (w * .5f), b - across * (w * .5f), w * .22f)
    drawLine(ChickenCrossTint[0], a + across * (w * .5f), b + across * (w * .5f), w * .22f)
    val mid = Offset((a.x + b.x) / 2, (a.y + b.y) / 2); drawCircle(Color(0xFF2A1F45), w * 1.6f, mid); drawCircle(Color.White, w * 1.6f, mid, style = Stroke(w * .2f))
    drawLine(Color.White, mid - Offset(w * .6f, w * .6f), mid + Offset(w * .6f, w * .6f), w * .22f); drawLine(Color.White, mid + Offset(-w * .6f, w * .6f), mid + Offset(w * .6f, -w * .6f), w * .22f)
}
