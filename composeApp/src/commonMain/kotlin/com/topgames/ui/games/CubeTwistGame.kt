package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.currentEpochDay
import com.topgames.core.games.CubeTwist
import com.topgames.core.games.CubeTwistState
import com.topgames.core.games.LogicHint
import com.topgames.core.games.levelSeed
import com.topgames.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

// Cube Twist: a glossy colour cube floating over a soft light. Swipe across a row to turn it; drag beside the cube to look round it.

@Composable
internal fun CubeTwistGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) {
        val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val prefs = rememberPuzzlePrefs(store, state)
        val saved = rememberSavedGame<CubeTwistState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.n in 2..4 && it.cells.size == 6 * it.n * it.n }
        PreparePuzzle(session, saved, {
            if (endless) CubeTwist.endless(Random.nextInt(1, Int.MAX_VALUE), prefs.number("size", 1), 0, 0)
            else if (state.dailyModeActive) CubeTwist.new(1, currentEpochDay().toInt() * 43 + 3, n = 3, twists = 8)
            else CubeTwist.new(level, levelSeed(level, 127))
        }) { CubeTwistTable(game, state, store, prefs, endless, it) }
    }
}

/** A layer turned part of the way: [angle] in degrees about the + end of [axis]. */
private class CubeTwistTurn(val axis: Int, val layer: Int, val angle: Float)

@Composable
private fun CubeTwistTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, prefs: PuzzlePrefs, endless: Boolean, first: CubeTwistState) {
    val session = state.gameSessionKey; val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }
    var now by remember(session) { mutableStateOf(first) }
    var finished by remember(session) { mutableStateOf(false) }; var kept by remember(session) { mutableStateOf(true) }
    AutoSaveGame(store, game.id, session, inProgress = kept) { now }
    var hint by remember(session) { mutableStateOf<LogicHint?>(null) }; var thinking by remember(session) { mutableStateOf(false) }
    var options by remember(session) { mutableStateOf(false) }; var method by remember(session) { mutableStateOf(false) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var area by remember(session) { mutableStateOf(0f) }
    var view by remember(session) { mutableStateOf(CubeTwistStartView) }
    // The layer that is turning: by the finger, or easing into place after a turn.
    var live by remember(session) { mutableStateOf<CubeTwistTurn?>(null) }
    val ease = remember(session) { Animatable(0f) }; var easing by remember(session) { mutableStateOf<Pair<Int, Int>?>(null) }
    val rock = remember(session) { Animatable(0f) }; val spin = remember(session) { Animatable(0f) }; val rise = remember(session, now.start) { Animatable(0f) }
    val bestKey = if (endless) "bestE${now.n}" else "best${now.level}"; val best = prefs.number(bestKey, 0)
    LaunchedEffect(session, now.start) { rise.snapTo(0f); rise.animateTo(1f, tween(800, easing = FastOutSlowInEasing)) }
    LaunchedEffect(hint) { if (hint != null) while (true) { rock.animateTo(1f, tween(420, easing = FastOutSlowInEasing)); rock.animateTo(0f, tween(420, easing = FastOutSlowInEasing)); delay(260) } else rock.snapTo(0f) }
    // The clock runs from the first turn; it only shows, it never hurries anyone.
    LaunchedEffect(session, finished, now.twists.isNotEmpty() || now.seconds > 0) { if (!finished && (now.twists.isNotEmpty() || now.seconds > 0)) while (true) { delay(1000); now = now.copy(seconds = now.seconds + 1) } }

    fun finish() {
        if (finished) return
        finished = true; hint = null
        val stars = CubeTwist.stars(now); val newBest = best == 0 || now.seconds < best; if (newBest) prefs.set(bestKey, now.seconds)
        scope.launch {
            delay(380); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            launch { for (k in 0..5) { store.playClip("marimba_win_note.wav", listOf(0, 4, 7, 11, 14, 19)[k], .55f); delay(110) } }
            store.playClip("glass_clink_chime.wav", 7, .4f)
            launch { for (k in 0 until 9) { val a = Random.nextFloat() * 2 * PI.toFloat(); sparks.burst(Offset(area / 2 + cos(a) * area * .3f, area / 2 + sin(a) * area * .3f), CubeTwistColours[k % 6], area * .04f, 8, .8f); delay(80) } }
            spin.snapTo(0f); spin.animateTo(1f, tween(1500, easing = FastOutSlowInEasing))
            val time = cubeTwistClock(now.seconds)
            if (endless) {
                val points = now.points + CubeTwist.score(now); store.updateVaultBestScore(game, points)
                cheer = if (newBest && best > 0) "New best: $time!" else listOf("Every side done!", "Solved!", "Lovely twisting!").random(); delay(1300); cheer = null
                rise.animateTo(0f, tween(260)); spin.snapTo(0f)
                now = withContext(Dispatchers.Default) { CubeTwist.endless(Random.nextInt(1, Int.MAX_VALUE), prefs.number("size", 1), now.done + 1, points) }; finished = false
                store.playClip("dice_cup_shake.wav", gain = .35f)
            } else { delay(150); kept = false; store.recordVaultWin(game, CubeTwist.score(now), if (newBest && best > 0) "New best time!" else if (stars == 3) "Solved in $time!" else "Level ${now.level} done!", stars) }
        }
    }
    LaunchedEffect(session) { if (CubeTwist.solved(now)) { delay(500); finish() } }

    /** Shows [code] easing in from [from] degrees short of its end. The cube has already changed. */
    fun settle(code: Int, from: Float) {
        val (axis, layer, dir) = CubeTwist.split(now.n, code); easing = axis to layer; live = null
        scope.launch { ease.snapTo(from - dir * 90f); ease.animateTo(0f, spring(dampingRatio = .62f, stiffness = 420f)); easing = null }
        store.playClip(listOf("rock_click.wav", "domino_click_2.wav", "domino_click_3.wav")[Random.nextInt(3)], Random.nextInt(-1, 3), .5f)
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }
    fun twist(code: Int, from: Float) {
        if (finished) return
        now = CubeTwist.twist(now, code); hint = null; settle(code, from)
        if (CubeTwist.solved(now)) finish()
    }
    fun undo() { if (finished) return; val c = CubeTwist.lastTwist(now) ?: return; now = CubeTwist.undo(now); hint = null; settle(CubeTwist.inverse(c), 0f) }
    fun redo() { if (finished) return; val c = now.ahead.lastOrNull() ?: return; now = CubeTwist.redo(now); hint = null; settle(c, 0f); if (CubeTwist.solved(now)) finish() }
    fun restart() { if (finished || now.twists.isEmpty()) return; now = CubeTwist.restart(now); hint = null; store.playClip("dice_cup_shake.wav", gain = .3f); scope.launch { rise.snapTo(.6f); rise.animateTo(1f, tween(400)) } }
    fun askHint() {
        if (finished || thinking) return; thinking = true
        val at = now; scope.launch { val h = withContext(Dispatchers.Default) { CubeTwist.hint(at) }; thinking = false; if (now != at && now.cells != at.cells || h == null) return@launch; hint = h; now = now.copy(hints = now.hints + 1); store.playClip("marimba_win_note.wav", -5, .45f) }
    }
    fun follow() { val h = hint ?: return; hint = null; twist(h.put, 0f) }
    fun look(yaw: Float, pitch: Float) { view = cubeMul(cubeRot(1, yaw), cubeMul(cubeRot(0, pitch), view)) }

    PuzzleRoom({ k, e ->
        val cmd = e.isCtrlPressed || e.isMetaPressed
        when {
            options || method -> false
            k == Key.DirectionLeft -> { look(-.25f, 0f); true }; k == Key.DirectionRight -> { look(.25f, 0f); true }
            k == Key.DirectionUp -> { look(0f, -.25f); true }; k == Key.DirectionDown -> { look(0f, .25f); true }
            k == Key.Z && cmd && e.isShiftPressed || k == Key.Y && cmd -> { redo(); true }
            k == Key.Z && cmd || k == Key.U || k == Key.Backspace -> { undo(); true }
            k == Key.R -> { restart(); true }
            k == Key.H -> { askHint(); true }
            k == Key.M -> { method = true; true }
            k == Key.Escape && hint != null -> { hint = null; true }
            else -> false
        }
    }) { low ->
        GameTable(
            ratio = { _ -> 1f }, side = if (low) 290.dp else 300.dp,
            top = { m, _ ->
                PuzzleTop(m, (if (endless) "Endless" + (if (now.done > 0) "  ·  ${now.done} solved" else "") else if (state.dailyModeActive) "Today's cube" else "Level ${now.level}") + "  ·  ${now.n} by ${now.n}" + (if (!endless && now.scramble.size <= 12) "  ·  mixed ${now.scramble.size}" else ""),
                    if (finished) "Solved!" else "${now.twists.size} turn${if (now.twists.size == 1) "" else "s"}  ·  ${cubeTwistClock(now.seconds)}" + (if (best > 0) "  ·  best ${cubeTwistClock(best)}" else ""), CubeTwist.closeness(now), { options = true; store.playTap() })
            },
            tools = { m, wide ->
                HintOver(hint?.words, "Turn it", ::follow, { hint = null }, m) {
                    PuzzleTools(Modifier.fillMaxWidth(), wide, low, if (now.twists.isNotEmpty() && !finished) ({ undo() }) else null, if (now.ahead.isNotEmpty() && !finished) ({ redo() }) else null, buildList {
                        if (endless) add(PuzzleTool(Icons.Rounded.Shuffle, "New mix", ready = !finished) { hint = null; now = CubeTwist.endless(Random.nextInt(1, Int.MAX_VALUE), prefs.number("size", 1), now.done, now.points); store.playClip("dice_cup_shake.wav", gain = .35f) })
                        else add(PuzzleTool(Icons.Rounded.RestartAlt, "Restart", ready = !finished && now.twists.isNotEmpty()) { restart() })
                        add(PuzzleTool(Icons.Rounded.Lightbulb, if (thinking) "Thinking" else "Hint", ready = !finished && !thinking) { askHint() })
                        add(PuzzleTool(Icons.AutoMirrored.Rounded.MenuBook, "Method") { method = true; store.playTap() })
                        if (!state.dailyModeActive) add(endlessTool(store, game.id, endless, !finished))
                    })
                }
            }
        ) { _ ->
            val nowState by rememberUpdatedState(now); val viewNow by rememberUpdatedState(view); val finishedNow by rememberUpdatedState(finished); val twistNow by rememberUpdatedState(::twist)
            val h = hint
            val turn: () -> CubeTwistTurn? = {
                live ?: easing?.let { (a, l) -> CubeTwistTurn(a, l, ease.value) } ?: h?.let { val (a, l, d) = CubeTwist.split(now.n, it.put); CubeTwistTurn(a, l, d * 16f * rock.value) }
            }
            Canvas(Modifier.fillMaxSize().onSizeChanged { area = it.width.toFloat() }.semantics { contentDescription = "Colour cube, ${now.n} by ${now.n}. ${now.twists.size} turns." }
                .pointerInput(session, now.n) {
                    awaitEachGesture {
                        val down = awaitFirstDown(); if (finishedNow) return@awaitEachGesture
                        val w = size.width.toFloat(); val s0 = nowState; val v0 = viewNow; val hit = cubeTwistHit(s0, v0, w, down.position)
                        down.consume(); var last = down.position; var moved = Offset.Zero
                        // A turn: which way the finger goes decides the layer; the angle follows the finger.
                        var axis = -1; var layer = 0; var dirScreen = Offset.Zero; var sign = 1f; var angle = 0f
                        val history = ArrayList<Pair<Long, Float>>()
                        while (true) {
                            val e = awaitPointerEvent(); val c = e.changes.firstOrNull { it.id == down.id } ?: e.changes.first(); if (!c.pressed) break
                            val d = c.position - last; last = c.position; moved += d; c.consume()
                            if (hit == null) { look(d.x * 3.2f / w, d.y * 3.2f / w); continue }
                            if (axis < 0 && moved.getDistance() > 10.dp.toPx()) {
                                val pick = cubeTwistPickLayer(s0, v0, w, hit, moved); axis = pick.axis; layer = pick.layer; dirScreen = pick.screen; sign = pick.sign
                                store.playClip("rock_click.wav", 4, .18f)
                            }
                            if (axis >= 0) {
                                angle = (moved.x * dirScreen.x + moved.y * dirScreen.y) / (w * .34f) * 90f * sign
                                angle = angle.coerceIn(-115f, 115f); live = CubeTwistTurn(axis, layer, angle); history += c.uptimeMillis to angle
                            }
                        }
                        if (axis < 0) { live = null; return@awaitEachGesture }
                        // Use where the finger was a moment before it lifted, so the last twitch does not count.
                        val endAt = history.lastOrNull()?.first ?: 0L; val settled = history.lastOrNull { it.first <= endAt - 120 }?.second ?: history.firstOrNull()?.second ?: angle
                        val fast = history.size > 2 && abs(angle - (history.lastOrNull { it.first <= endAt - 90 }?.second ?: angle)) > 18f
                        val use = if (fast) angle else settled
                        if (abs(use) > 32f || fast && abs(angle) > 14f) { val dir = if ((if (fast) angle else use) > 0f) 1 else -1; twistNow(CubeTwist.code(s0.n, axis, layer, dir), angle) }
                        else { val from = angle; live = null; easing = axis to layer; scope.launch { ease.snapTo(from); ease.animateTo(0f, spring(dampingRatio = .7f, stiffness = 500f)); easing = null } }
                    }
                }) {
                val rk = rise.value; val sp = spin.value
                val v = if (sp > 0f) cubeMul(cubeRot(1, sp * 2f * PI.toFloat()), view) else view
                cubeTwistScene(now.n, now.cells, v, turn(), size.width, rk, h != null)
            }
            SparkLayer(sparks, Modifier.fillMaxSize()); Cheer(cheer)
            if (!finished) Calm3Banner(if (endless) "e${now.done}" to now.start else now.level to now.start, if (endless) "Endless  ·  Cube ${now.done + 1}" else "Level ${now.level}  ·  Make every side one colour",
                "Swipe across a row to turn it. Drag beside the cube to look round.", Icons.Rounded.ViewInAr)
        }
        OptionsSheet(options, "Options", { options = false }) {
            if (endless) ChoiceRow("Which cube?", "Starts a new cube", listOf("2 by 2", "3 by 3", "4 by 4"), prefs.number("size", 1)) {
                prefs.set("size", it); options = false; if (!finished) { hint = null; now = CubeTwist.endless(Random.nextInt(1, Int.MAX_VALUE), it, now.done, now.points) }
            }
            else Text("Swipe across the stickers to turn a row. Drag in the space beside the cube to turn the whole cube and look at its other sides.", color = Look.InkSoft)
            LookButton("Face the front again", Modifier.fillMaxWidth(), quiet = true, height = 46.dp) { view = CubeTwistStartView; options = false }
        }
        CubeTwistMethod(method, now.n) { method = false }
    }
}

private fun cubeTwistClock(s: Int) = "${s / 60}:${(s % 60).toString().padStart(2, '0')}"

// ==================== THE CUBE IN 3D ====================

/** Looking a little from above and from the right, so three sides show. */
private val CubeTwistStartView: FloatArray = cubeMul(cubeRot(0, .52f), cubeRot(1, -.62f))
internal val CubeTwistColours = listOf(Color(0xFFF6F5F0), Color(0xFFFFD23F), Color(0xFF22B35E), Color(0xFF2E6BEA), Color(0xFFFF8A1F), Color(0xFFE5323B))

/** A rotation of [a] radians about axis 0 x, 1 y, 2 z, as 3 by 3 numbers row by row. */
private fun cubeRot(axis: Int, a: Float): FloatArray { val c = cos(a); val s = sin(a); return when (axis) { 0 -> floatArrayOf(1f, 0f, 0f, 0f, c, -s, 0f, s, c); 1 -> floatArrayOf(c, 0f, s, 0f, 1f, 0f, -s, 0f, c); else -> floatArrayOf(c, -s, 0f, s, c, 0f, 0f, 0f, 1f) } }
private fun cubeMul(a: FloatArray, b: FloatArray) = FloatArray(9) { i -> val r = i / 3; val c = i % 3; a[r * 3] * b[c] + a[r * 3 + 1] * b[3 + c] + a[r * 3 + 2] * b[6 + c] }
private fun FloatArray.on(x: Float, y: Float, z: Float) = floatArrayOf(this[0] * x + this[1] * y + this[2] * z, this[3] * x + this[4] * y + this[5] * z, this[6] * x + this[7] * y + this[8] * z)
/** Turns a point about a main axis by [deg] degrees. */
private fun cubeTurnPoint(p: FloatArray, axis: Int, deg: Float): FloatArray {
    if (deg == 0f) return p; val a = deg * PI.toFloat() / 180f; val c = cos(a); val s = sin(a)
    return when (axis) { 0 -> floatArrayOf(p[0], p[1] * c - p[2] * s, p[1] * s + p[2] * c); 1 -> floatArrayOf(p[0] * c + p[2] * s, p[1], -p[0] * s + p[2] * c); else -> floatArrayOf(p[0] * c - p[1] * s, p[0] * s + p[1] * c, p[2]) }
}

/** Screen place of a point given in cube units (the cube spans -1..1), with a gentle perspective. */
private class CubeTwistProj(val view: FloatArray, val w: Float, val lift: Float = 0f) {
    val s = w * .245f; val cx = w / 2; val cy = w * .47f - lift
    fun at(p: FloatArray): Offset { val q = view.on(p[0], p[1], p[2]); val k = 6.5f / (6.5f - q[2]); return Offset(cx + q[0] * s * k, cy - q[1] * s * k) }
    fun depth(p: FloatArray) = view.on(p[0], p[1], p[2])[2]
}

private class CubeTwistFace(val depth: Float, val pts: List<Offset>, val sticker: List<Offset>?, val colour: Color?, val light: Float, val glow: Boolean)

/** Every face that can be seen, the far ones first. */
private fun cubeTwistFaces(n: Int, cells: List<Int>, view: FloatArray, turn: CubeTwistTurn?, w: Float, lift: Float = 0f, glowLayer: Boolean = false): List<CubeTwistFace> {
    val pr = CubeTwistProj(view, w, lift); val sh = CubeTwist.shape(n); val e = n - 1; val out = ArrayList<CubeTwistFace>(); val unit = 1f / n
    val light = floatArrayOf(-.42f, .62f, .66f).let { val l = sqrt(it[0] * it[0] + it[1] * it[1] + it[2] * it[2]); floatArrayOf(it[0] / l, it[1] / l, it[2] / l) }
    val cubies = ArrayList<Triple<IntArray, Float, Boolean>>()
    for (x in -e..e step 2) for (y in -e..e step 2) for (z in -e..e step 2) {
        if (abs(x) != e && abs(y) != e && abs(z) != e) continue
        val c = intArrayOf(x, y, z); val inTurn = turn != null && c[turn.axis] == -e + 2 * turn.layer
        val centre = floatArrayOf(x * unit, y * unit, z * unit).let { if (inTurn) cubeTurnPoint(it, turn!!.axis, turn.angle) else it }
        cubies += Triple(c, pr.depth(centre), inTurn)
    }
    cubies.sortBy { it.second }
    for ((c, _, inTurn) in cubies) {
        val faces = ArrayList<CubeTwistFace>()
        for (f in 0..5) {
            val nv = CubeTwist.Normals[f]; var nf = floatArrayOf(nv[0].toFloat(), nv[1].toFloat(), nv[2].toFloat()); if (inTurn) nf = cubeTurnPoint(nf, turn!!.axis, turn.angle)
            val vn = view.on(nf[0], nf[1], nf[2]); if (vn[2] <= .02f) continue
            val axisN = if (nv[0] != 0) 0 else if (nv[1] != 0) 1 else 2; val ua = (axisN + 1) % 3; val va = (axisN + 2) % 3
            fun point(du: Float, dv: Float, dn: Float = 1f): FloatArray {
                val p = floatArrayOf(c[0].toFloat(), c[1].toFloat(), c[2].toFloat()); p[axisN] += nv[axisN] * dn; p[ua] += du; p[va] += dv
                val q = floatArrayOf(p[0] * unit, p[1] * unit, p[2] * unit); return if (inTurn) cubeTurnPoint(q, turn!!.axis, turn.angle) else q
            }
            val quad = listOf(point(1f, 1f), point(-1f, 1f), point(-1f, -1f), point(1f, -1f)).map { pr.at(it) }
            val lam = .5f + .5f * (vn[0] * light[0] + vn[1] * light[1] + vn[2] * light[2]).coerceAtLeast(0f)
            val outer = c[axisN] == nv[axisN] * e
            val slot = if (outer) sh.slotOf(c[0], c[1], c[2], f) else -1
            var sticker: List<Offset>? = null
            if (slot >= 0) { val st = ArrayList<Offset>(16); val half = PI.toFloat() / 2
                for (corner in 0..3) { val su = if (corner == 0 || corner == 3) 1f else -1f; val sv = if (corner < 2) 1f else -1f
                    for (k in 0..3) { val a = corner * half + k * half / 3f; st += pr.at(point(su * .6f + cos(a) * .27f, sv * .6f + sin(a) * .27f, 1.003f)) } }
                sticker = st }
            faces += CubeTwistFace(0f, quad, sticker, if (slot >= 0) CubeTwistColours[cells[slot]] else null, lam, inTurn && glowLayer)
        }
        out += faces
    }
    return out
}

private fun DrawScope.cubeTwistScene(n: Int, cells: List<Int>, view: FloatArray, turn: CubeTwistTurn?, w: Float, rise: Float = 1f, glowLayer: Boolean = false) {
    val bob = (1f - rise) * w * .3f
    // A soft light behind and a shadow on the floor below.
    drawCircle(SafeBrush.radialGradient(listOf(Color.White.copy(alpha = if (Look.dark) .16f else .42f), Color.Transparent), Offset(w / 2, w * .46f), w * .5f), w * .5f, Offset(w / 2, w * .46f))
    drawOval(SafeBrush.radialGradient(listOf(Color.Black.copy(alpha = .34f * rise), Color.Transparent), Offset(w / 2, w * .9f), w * .3f), Offset(w * .2f, w * .84f), Size(w * .6f, w * .12f))
    val faces = cubeTwistFaces(n, cells, view, turn, w, bob - w * .0f, glowLayer)
    for (f in faces) {
        val body = Path().apply { moveTo(f.pts[0].x, f.pts[0].y); for (p in f.pts.drop(1)) lineTo(p.x, p.y); close() }
        drawPath(body, lerp(Color(0xFF0C0C12), Color(0xFF3A3A48), f.light * .7f), alpha = rise.coerceIn(0f, 1f))
        val st = f.sticker ?: continue; val col = f.colour ?: continue
        val p = Path().apply { moveTo(st[0].x, st[0].y); for (q in st.drop(1)) lineTo(q.x, q.y); close() }
        val x0 = st.minOf { it.x }; val x1 = st.maxOf { it.x }; val y0 = st.minOf { it.y }; val y1 = st.maxOf { it.y }; val a = rise.coerceIn(0f, 1f)
        drawPath(p, Brush.linearGradient(listOf(lerp(lerp(col, Color.White, .2f), Color.Black, (1f - f.light) * .8f), lerp(col, Color.Black, (1f - f.light) * .85f + .07f)), Offset(x0, y0), Offset(x1, y1)), alpha = a)
        // A glossy shine over the upper part of each sticker, and a thin bright lip.
        drawPath(p, Brush.verticalGradient(listOf(Color.White.copy(alpha = .30f * f.light), Color.White.copy(alpha = .06f), Color.Transparent), y0, y0 + (y1 - y0) * .62f), alpha = a)
        drawPath(p, Color.White.copy(alpha = .14f * f.light * a), style = Stroke(w * .0025f))
        if (f.glow) drawPath(p, Color(0xFFFFE08A), style = Stroke(w * .006f))
    }
}

/** The sticker under [p]: (cubie, side), nearest first. */
private class CubeTwistHitAt(val c: IntArray, val face: Int)
private fun cubeTwistHit(s: CubeTwistState, view: FloatArray, w: Float, p: Offset): CubeTwistHitAt? {
    val pr = CubeTwistProj(view, w); val e = s.n - 1; val unit = 1f / s.n; var best: CubeTwistHitAt? = null; var bestZ = -9f
    for (sl in CubeTwist.shape(s.n).slots) {
        val nv = CubeTwist.Normals[sl.face]; if (view.on(nv[0].toFloat(), nv[1].toFloat(), nv[2].toFloat())[2] <= .05f) continue
        val axisN = if (nv[0] != 0) 0 else if (nv[1] != 0) 1 else 2; val ua = (axisN + 1) % 3; val va = (axisN + 2) % 3
        val quad = listOf(1f to 1f, -1f to 1f, -1f to -1f, 1f to -1f).map { (du, dv) -> val q = floatArrayOf(sl.x.toFloat(), sl.y.toFloat(), sl.z.toFloat()); q[axisN] += nv[axisN].toFloat(); q[ua] += du * 1.04f; q[va] += dv * 1.04f; pr.at(floatArrayOf(q[0] * unit, q[1] * unit, q[2] * unit)) }
        if (!cubeInside(quad, p)) continue
        val z = pr.depth(floatArrayOf((sl.x + nv[0]) * unit, (sl.y + nv[1]) * unit, (sl.z + nv[2]) * unit))
        if (z > bestZ) { bestZ = z; best = CubeTwistHitAt(intArrayOf(sl.x, sl.y, sl.z), sl.face) }
    }
    if (best == null && e >= 0) return null
    return best
}
private fun cubeInside(q: List<Offset>, p: Offset): Boolean { var pos = 0; var neg = 0; for (i in q.indices) { val a = q[i]; val b = q[(i + 1) % q.size]; val cr = (b.x - a.x) * (p.y - a.y) - (b.y - a.y) * (p.x - a.x); if (cr > 0) pos++ else if (cr < 0) neg++ }; return pos == 0 || neg == 0 }

private class CubeTwistPick(val axis: Int, val layer: Int, val screen: Offset, val sign: Float)
/** From a swipe across a sticker: the layer it turns, the screen direction that turns it, and which way. */
private fun cubeTwistPickLayer(s: CubeTwistState, view: FloatArray, w: Float, hit: CubeTwistHitAt, drag: Offset): CubeTwistPick {
    val pr = CubeTwistProj(view, w); val unit = 1f / s.n; val nv = CubeTwist.Normals[hit.face]
    val axisN = if (nv[0] != 0) 0 else if (nv[1] != 0) 1 else 2
    val centre = floatArrayOf((hit.c[0] + nv[0]) * unit, (hit.c[1] + nv[1]) * unit, (hit.c[2] + nv[2]) * unit); val o = pr.at(centre)
    var best: CubeTwistPick? = null; var bestFit = -1f
    for (ea in 0..2) {
        if (ea == axisN) continue
        val q = centre.copyOf(); q[ea] += unit; val sd = pr.at(q) - o; val len = sd.getDistance().coerceAtLeast(1e-3f); val dir = sd / len
        val fit = abs(drag.x * dir.x + drag.y * dir.y)
        if (fit > bestFit) {
            bestFit = fit
            // Moving along +e on a side facing n is a turn about n x e.
            val e3 = IntArray(3); e3[ea] = 1; val a = intArrayOf(nv[1] * e3[2] - nv[2] * e3[1], nv[2] * e3[0] - nv[0] * e3[2], nv[0] * e3[1] - nv[1] * e3[0])
            val axis = (0..2).first { a[it] != 0 }; val layer = (hit.c[axis] + s.n - 1) / 2
            best = CubeTwistPick(axis, layer, dir, a[axis].toFloat())
        }
    }
    return best!!
}

// ==================== THE METHOD ====================

/** The beginner's way, step by step, with a small picture of the side each step aims for. */
@Composable
private fun CubeTwistMethod(open: Boolean, n: Int, onClose: () -> Unit) {
    OptionsSheet(open, "The beginner's way", onClose) {
        // Each step: what to aim for, how, and for the harder ones the turns to repeat (R means the right side a quarter turn away from you).
        val steps = listOf(
            Triple("White cross", "Make a white plus on top, each arm matching the centre colour on its side.", ""),
            Triple("White corners", "Put the four white corners in, so the whole first layer is done.", "Corner below its spot: R' D' R D, again until it fits"),
            Triple("Middle layer", "Turn the cube over, white down. Bring each middle edge down into its place.", "To the right: U R U' R' U' F' U F"),
            Triple("Yellow cross", "Make a yellow plus on top. Repeat the same turns until it appears.", "F R U R' U' F'"),
            Triple("Yellow corners", "Move the yellow corners to their places, then twist each one until yellow faces up.", "Places: U R U' L' U R' U' L  ·  Twist: R' D' R D"),
            Triple("Last edges", "Swap the last edges round until every side is one colour.", "R U' R U R U R U' R' U' R R")
        )
        if (n == 2) Text("A 2 by 2 has only corners: do the white corners, then the yellow corners.", color = Look.InkSoft, fontSize = 14.sp)
        if (n == 4) Text("On a 4 by 4, first make each centre one colour and pair up the edges. Then solve it like a 3 by 3.", color = Look.InkSoft, fontSize = 14.sp)
        Text("Letters name a side: R right, L left, U up, D down, F front. R' turns it the other way.", color = Look.InkSoft, fontSize = 13.sp)
        var shown = 0
        steps.forEachIndexed { i, (title, words, turns) ->
            if (n == 2 && i in listOf(0, 2, 3, 5)) return@forEachIndexed
            shown++
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Canvas(Modifier.size(56.dp)) { cubeTwistStepPicture(i) }
                Column(Modifier.weight(1f)) {
                    Text("$shown. $title", fontSize = 16.sp, fontWeight = FontWeight.Black); Text(words, fontSize = 13.sp, lineHeight = 17.sp, color = Look.InkSoft)
                    if (turns.isNotEmpty()) Text(turns, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Look.Plum)
                }
            }
        }
        Text("Stuck at any point? Hint turns one layer at a time.", color = Look.InkSoft, fontSize = 13.sp)
    }
}

/** The top side after step [i]: which of the nine stickers are done. */
private fun DrawScope.cubeTwistStepPicture(i: Int) {
    val done = when (i) { 0 -> setOf(1, 3, 4, 5, 7); 1 -> (0..8).toSet(); 2 -> (0..8).toSet(); 3 -> setOf(1, 3, 4, 5, 7); 4 -> (0..8).toSet(); else -> (0..8).toSet() }
    val col = if (i < 3) CubeTwistColours[0] else CubeTwistColours[1]; val u = size.width / 3.3f
    drawRoundRect(Color(0xFF16161E), Offset.Zero, size, CornerRadius(u * .4f))
    for (k in 0..8) { val x = (k % 3) * u * 1.05f + u * .1f; val y = (k / 3) * u * 1.05f + u * .1f; val c = if (k in done) col else Color(0xFF5A5A66)
        drawRoundRect(Brush.linearGradient(listOf(lerp(c, Color.White, .2f), c), Offset(x, y), Offset(x + u, y + u)), Offset(x, y), Size(u, u), CornerRadius(u * .2f)) }
    if (i == 2) drawRect(CubeTwistColours[2], Offset(u * .1f, size.height - u * .3f), Size(size.width - u * .2f, u * .18f))
}

// ==================== COVER AND GUIDE ====================

private fun cubeTwistMixed(n: Int, vararg codes: Int): List<Int> { var c = CubeTwist.solvedCells(n); for (x in codes) c = CubeTwist.apply(n, c, x); return c }
private fun DrawScope.cubeTwistIn(w: Float, o: Offset, n: Int, cells: List<Int>, view: FloatArray, turn: CubeTwistTurn?) {
    translate(o.x, o.y) { val old = drawContext.size; drawContext.size = Size(w, w); cubeTwistScene(n, cells, view, turn, w); drawContext.size = old }
}

internal val CubeTwistCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    val w = minOf(size.width, size.height) * .92f
    cubeTwistIn(w, Offset((size.width - w) / 2, (size.height - w) / 2), 3, cubeTwistMixed(3, CubeTwist.code(3, 0, 2, 1), CubeTwist.code(3, 2, 0, -1), CubeTwist.code(3, 1, 0, 1)), CubeTwistStartView, CubeTwistTurn(1, 2, 28f))
}

private fun DrawScope.cubeTwistCaption(ink: PuzzleInk, text: String) { val c = Offset(size.width / 2, size.height * .9f); drawRoundRect(Look.Cream, c - Offset(size.width * .34f, size.height * .055f), Size(size.width * .68f, size.height * .11f), CornerRadius(size.height * .055f)); with(ink) { word(text, c, size.height * .05f, Look.Ink, FontWeight.Black) } }
private fun DrawScope.cubeTwistBox(): Pair<Float, Offset> { val w = minOf(size.width * .8f, size.height * .8f); return w to Offset((size.width - w) / 2, size.height * .0f + (size.height * .82f - w) / 2) }

internal val CubeTwistGuide = listOf(
    GuidePage("Swipe to turn a row", "Put a finger on the stickers and swipe across. That row turns with you.", 3.4f) { t, m ->
        val (w, o) = cubeTwistBox(); val k = smooth(t, .5f, 1.5f)
        val base = cubeTwistMixed(3, CubeTwist.code(3, 1, 2, -1))
        cubeTwistIn(w, o, 3, if (k >= 1f) CubeTwist.solvedCells(3) else base, CubeTwistStartView, if (k in .001f..0.999f) CubeTwistTurn(1, 2, 90f * k) else null)
        val pr = CubeTwistProj(CubeTwistStartView, w); val a = o + pr.at(floatArrayOf(.3f, .67f, 1f)); val b = o + pr.at(floatArrayOf(-.6f, .67f, 1f))
        if (t < 1.8f) drawFinger(a + (b - a) * k + Offset(w * .02f, w * .05f), w * .16f, 1f, t in .4f..1.5f)
        cubeTwistCaption(PuzzleInk(m), "swipe across a row")
    },
    GuidePage("Look all round", "Drag in the space beside the cube to turn the whole cube and see its other sides.", 3.6f) { t, m ->
        val (w, o) = cubeTwistBox(); val a = smooth(t, .3f, 2.6f) * 1.4f
        cubeTwistIn(w, o, 3, cubeTwistMixed(3, CubeTwist.code(3, 0, 0, 1), CubeTwist.code(3, 1, 2, 1), CubeTwist.code(3, 2, 2, -1)), cubeMul(cubeRot(1, a), CubeTwistStartView), null)
        drawFinger(Offset(o.x + w * (.86f - .1f * smooth(t, .3f, 2.6f)), o.y + w * .9f), w * .15f, 1f, t in .3f..2.6f)
        cubeTwistCaption(PuzzleInk(m), "drag beside it")
    },
    GuidePage("One colour each side", "Mixed cubes start easy, with just a turn or two to undo. They get harder slowly.", 3f) { t, m ->
        val (w, o) = cubeTwistBox()
        cubeTwistIn(w, o, if (t < 1.5f) 2 else 3, CubeTwist.solvedCells(if (t < 1.5f) 2 else 3), cubeMul(cubeRot(1, t * .5f), CubeTwistStartView), null)
        cubeTwistCaption(PuzzleInk(m), if (t < 1.5f) "2 by 2 first" else "then 3 by 3 and 4 by 4")
    },
    GuidePage("Help when you want it", "Hint rocks the layer to turn next. Method shows the beginner's way, step by step.", 3.2f) { t, m ->
        val (w, o) = cubeTwistBox(); val rk = sin(t * 5f).coerceAtLeast(0f)
        cubeTwistIn(w, o, 3, cubeTwistMixed(3, CubeTwist.code(3, 0, 2, 1)), CubeTwistStartView, CubeTwistTurn(0, 2, -16f * rk))
        cubeTwistCaption(PuzzleInk(m), "hint rocks the next turn")
    },
)
