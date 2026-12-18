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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.currentEpochDay
import com.topgames.core.games.LogicHint
import com.topgames.core.games.RingTower
import com.topgames.core.games.RingTowerState
import com.topgames.core.games.levelSeed
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

// Ring Tower: painted wooden rings on three turned posts. Lift the top ring of a post and set it on another; a bigger ring never goes on a smaller one.

@Composable
internal fun RingTowerGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) {
        val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val prefs = rememberPuzzlePrefs(store, state)
        val saved = rememberSavedGame<RingTowerState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.n in 3..10 && it.cells.size == it.n && it.cells.all { p -> p in 0..2 } }
        PreparePuzzle(session, saved, {
            if (endless) RingTower.endless(Random.nextInt(1, Int.MAX_VALUE), prefs.number("rings", 0), 0, 0)
            else if (state.dailyModeActive) RingTower.new(1, currentEpochDay().toInt() * 41 + 7, rings = 6 + currentEpochDay().toInt() % 3, scattered = true, goal = 2)
            else RingTower.new(level, levelSeed(level, 113))
        }) { RingTowerTable(game, state, store, prefs, endless, it) }
    }
}

@Composable
private fun RingTowerTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, prefs: PuzzlePrefs, endless: Boolean, first: RingTowerState) {
    val session = state.gameSessionKey; val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }
    var now by remember(session) { mutableStateOf(first) }; val n = now.n
    var finished by remember(session) { mutableStateOf(false) }; var kept by remember(session) { mutableStateOf(true) }
    AutoSaveGame(store, game.id, session, inProgress = kept) { now }
    var hint by remember(session) { mutableStateOf<LogicHint?>(null) }
    var options by remember(session) { mutableStateOf(false) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var area by remember(session) { mutableStateOf(IntSize.Zero) }
    /** The post whose top ring is up in the air, or -1. */
    var held by remember(session) { mutableStateOf(-1) }
    val bestKey = if (endless) "bestE$n" else "best${now.level}"; val best = prefs.number(bestKey, 0)
    val key0 = now.start to now.goal
    // Where each ring is drawn, in board fractions: the middle of its foot.
    val rx = remember(session, key0) { List(n) { r -> Animatable(RingTowerGeo.postX(now.cells[r])) } }
    val ry = remember(session, key0) { List(n) { r -> Animatable(RingTowerGeo.restY(now.cells, r, n)) } }
    val squash = remember(session, key0) { List(n) { Animatable(0f) } }
    val glow = remember(session) { Animatable(0f) }; val rise = remember(session, key0) { Animatable(0f) }; val win = remember(session, key0) { Animatable(0f) }
    val wobble = remember(session) { Animatable(0f) }
    LaunchedEffect(session, key0) { rise.snapTo(0f); rise.animateTo(1f, tween(800, easing = FastOutSlowInEasing)) }
    LaunchedEffect(hint) { if (hint != null) while (true) { glow.animateTo(1f, tween(520)); glow.animateTo(.2f, tween(520)) } else glow.snapTo(0f) }

    /** Lifts, carries and sets one ring down, with a bounce and a knock of wood. */
    suspend fun travel(r: Int, cells: List<Int>) {
        val tx = RingTowerGeo.postX(cells[r]); val ty = RingTowerGeo.restY(cells, r, n)
        if (abs(rx[r].value - tx) > .001f) {
            ry[r].animateTo(RingTowerGeo.LIFT, tween(150, easing = FastOutSlowInEasing))
            rx[r].animateTo(tx, tween(230, easing = FastOutSlowInEasing))
        }
        ry[r].animateTo(ty, tween((120 + (ty - ry[r].value).coerceAtLeast(0f) * 260).toInt(), easing = androidx.compose.animation.core.FastOutLinearInEasing))
        store.playClip(RingTowerKnock[r % RingTowerKnock.size], 4 - r * 8 / n, .5f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        scope.launch { squash[r].snapTo(1f); squash[r].animateTo(0f, spring(dampingRatio = .3f, stiffness = 650f)) }
        ry[r].animateTo(ty - .035f, tween(70)); ry[r].animateTo(ty, spring(dampingRatio = .5f, stiffness = 900f))
    }
    // Whenever the rings change, every ring goes to its place.
    LaunchedEffect(now.cells, rx) { for (r in 0 until n) { val p = now.cells[r]; if (held == p && RingTower.top(now, p) == r) continue; if (abs(rx[r].targetValue - RingTowerGeo.postX(p)) > .001f || abs(ry[r].targetValue - RingTowerGeo.restY(now.cells, r, n)) > .001f) launch { travel(r, now.cells) } } }

    fun finish() {
        if (finished) return
        finished = true; hint = null; held = -1
        val stars = RingTower.stars(now); val newBest = best == 0 || now.moves < best; if (newBest) prefs.set(bestKey, now.moves)
        scope.launch {
            delay(700); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            launch { for (k in 0..4) { store.playClip("marimba_win_note.wav", listOf(0, 4, 7, 11, 14)[k], .55f); delay(120) } }
            store.playClip("chime_bamboo_5.wav", 0, .4f)
            val w = area.width.toFloat(); val h = area.height.toFloat()
            launch { for (k in 0 until n) { sparks.burst(Offset(RingTowerGeo.postX(now.goal) * w, RingTowerGeo.restY(now.cells, k, n) * h), RingTowerColours[k * 10 / n], h * .05f, 7, .7f); delay(70) } }
            win.animateTo(1f, tween(1500, easing = LinearEasing))
            if (endless) {
                val points = now.points + RingTower.score(now); store.updateVaultBestScore(game, points)
                cheer = if (now.moves <= now.best) "Fewest moves!" else listOf("Tower moved!", "All stacked!", "Neatly done!").random(); delay(1300); cheer = null
                rise.animateTo(0f, tween(260)); now = RingTower.endless(Random.nextInt(1, Int.MAX_VALUE), prefs.number("rings", 0), now.done + 1, points); finished = false
                store.playClip("paper_swipe_brush.wav", gain = .45f)
            } else { delay(150); kept = false; store.recordVaultWin(game, RingTower.score(now), if (now.moves <= now.best) "Fewest moves!" else if (stars >= 2) "Tower moved!" else "Level ${now.level} done!", stars) }
        }
    }
    LaunchedEffect(session) { if (RingTower.won(now)) { delay(500); finish() } }

    fun lift(p: Int) {
        val r = RingTower.top(now, p); if (r < 0) { store.playClip("wood_capture_thock.wav", -6, .18f); return }
        held = p; hint = if (hint?.at?.firstOrNull() == p) hint else null
        scope.launch { ry[r].animateTo(RingTowerGeo.LIFT, spring(dampingRatio = .6f, stiffness = 520f)) }
        store.playClip("wood_piece_lift.wav", 3, .35f)
    }
    fun drop(to: Int) {
        val from = held; if (from < 0 || finished) return
        if (from == to) { held = -1; val r = RingTower.top(now, from); scope.launch { travel(r, now.cells) }; return }
        if (!RingTower.canMove(now, from, to)) {
            // Too big for that post: the ring shakes its head and stays up.
            store.playClip("wood_capture_thock.wav", -5, .3f); scope.launch { wobble.snapTo(1f); wobble.animateTo(0f, tween(420)) }; return
        }
        held = -1; hint = null; now = RingTower.move(now, from, to)
        if (RingTower.won(now)) finish()
    }
    fun press(p: Int) { if (finished) return; if (held < 0) lift(p) else drop(p) }
    fun change(to: RingTowerState) { if (finished || to == now) return; held = -1; now = to; hint = null; store.playClip("sand_brush_soft.wav", gain = .4f) }
    fun askHint() { if (finished) return; val h = RingTower.hint(now) ?: return; if (held >= 0) { val r = RingTower.top(now, held); held = -1; scope.launch { travel(r, now.cells) } }; hint = h; now = now.copy(hints = now.hints + 1); store.playClip("marimba_win_note.wav", -5, .45f) }
    fun follow() { val h = hint ?: return; hint = null; scope.launch { lift(h.at.first()); delay(220); drop(h.put) } }

    PuzzleRoom({ k, e ->
        val cmd = e.isCtrlPressed || e.isMetaPressed; val d = digitOf(k)
        when {
            options -> false
            d != null && d in 1..3 -> { press(d - 1); true }
            k == Key.DirectionLeft -> { press(0); true }; k == Key.DirectionDown -> { press(1); true }; k == Key.DirectionRight -> { press(2); true }
            k == Key.Z && cmd && e.isShiftPressed || k == Key.Y && cmd -> { change(RingTower.redo(now)); true }
            k == Key.Z && cmd || k == Key.U || k == Key.Backspace -> { change(RingTower.undo(now)); true }
            k == Key.R -> { change(RingTower.restart(now)); true }
            k == Key.H -> { askHint(); true }
            k == Key.Escape -> { if (hint != null) hint = null else if (held >= 0) drop(held); true }
            else -> false
        }
    }) { low ->
        val there = now.cells.count { it == now.goal }
        GameTable(
            ratio = { wide -> if (wide) 1.3f else 1.12f }, side = if (low) 290.dp else 300.dp,
            top = { m, _ ->
                PuzzleTop(m, (if (endless) "Endless" + (if (now.done > 0) "  ·  ${now.done} done" else "") else if (state.dailyModeActive) "Today's tower" else "Level ${now.level}") + "  ·  $n rings",
                    if (finished) "Tower moved!" else "$there of $n on the ${RingTower.PostNames[now.goal]} post", there / n.toFloat(), { options = true; store.playTap() })
            },
            tools = { m, wide ->
                HintOver(hint?.words, "Show me", ::follow, { hint = null }, m) {
                    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        RingTowerStrip(now.moves, now.best, best, if (low) 46.dp else 54.dp)
                        PuzzleTools(Modifier.fillMaxWidth(), wide, low, if (now.log.canUndo && !finished) ({ change(RingTower.undo(now)) }) else null, if (now.log.canRedo && !finished) ({ change(RingTower.redo(now)) }) else null, buildList {
                            add(PuzzleTool(Icons.Rounded.RestartAlt, "Restart", ready = !finished && now.cells != now.start) { change(RingTower.restart(now)) })
                            add(PuzzleTool(Icons.Rounded.Lightbulb, "Hint", ready = !finished) { askHint() }); if (!state.dailyModeActive) add(endlessTool(store, game.id, endless, !finished))
                        })
                    }
                }
            }
        ) { _ ->
            val pressNow by rememberUpdatedState(::press); val heldNow by rememberUpdatedState(held); val nowState by rememberUpdatedState(now); val dropNow by rememberUpdatedState(::drop)
            RingTowerBoard(RingTowerView(now, rx, ry, squash, held, hint, { glow.value }, { rise.value }, { win.value }, { wobble.value }),
                Modifier.fillMaxSize().onSizeChanged { area = it }.semantics { contentDescription = "Ring posts. $there of $n rings on the ${RingTower.PostNames[now.goal]} post. ${now.moves} moves, best ${now.best}." }
                    .pointerInput(session, n) {
                        awaitEachGesture {
                            val down = awaitFirstDown(); val w = size.width.toFloat(); val h = size.height.toFloat()
                            val post = RingTowerGeo.postAt(down.position.x / w)
                            if (heldNow >= 0) { pressNow(post); return@awaitEachGesture }
                            val r = RingTower.top(nowState, post); if (r < 0) { pressNow(post); return@awaitEachGesture }
                            pressNow(post); down.consume()
                            var moved = false; var last = down.position
                            while (true) {
                                val ev = awaitPointerEvent(); val c = ev.changes.first(); if (!c.pressed) break
                                last = c.position; if (!moved && (c.position - down.position).getDistance() > 14.dp.toPx()) moved = true
                                if (moved) scope.launch { rx[r].snapTo(last.x / w); ry[r].snapTo((last.y / h + .06f).coerceIn(.08f, .9f)) }
                                c.consume()
                            }
                            if (moved) {
                                val to = RingTowerGeo.postAt(last.x / w)
                                if (RingTower.canMove(nowState, post, to) || to == post) dropNow(to) else { dropNow(to); scope.launch { rx[r].animateTo(RingTowerGeo.postX(post), spring(dampingRatio = .7f, stiffness = 500f)) }; scope.launch { ry[r].animateTo(RingTowerGeo.LIFT, spring(dampingRatio = .7f, stiffness = 500f)) } }
                            }
                        }
                    })
            SparkLayer(sparks, Modifier.fillMaxSize()); Cheer(cheer)
            if (!finished) Calm3Banner(if (endless) "e${now.done}" to now.start else now.level to now.start, (if (endless) "Endless  ·  Tower ${now.done + 1}" else "Level ${now.level}  ·  Move the tower to the ${RingTower.PostNames[now.goal]} post"),
                "Never put a big ring on a smaller one", Icons.Rounded.Layers)
        }
        OptionsSheet(options, "Options", { options = false }) {
            if (endless) ChoiceRow("How many rings?", "Starts a new tower", listOf("Growing", "3", "4", "5", "6", "7", "8", "9", "10"), prefs.number("rings", 0).let { if (it in 3..10) it - 2 else 0 }) {
                prefs.set("rings", if (it == 0) 0 else it + 2); options = false
                if (!finished) { held = -1; hint = null; now = RingTower.endless(Random.nextInt(1, Int.MAX_VALUE), prefs.number("rings", 0), now.done, now.points) }
            }
            else Text("Tap a post to lift its top ring, then tap where it should go. Or drag it there. The fewest moves earn three stars.", color = Look.InkSoft)
        }
    }
}

/** Moves against the fewest possible, and the best so far. */
@Composable
private fun RingTowerStrip(moves: Int, fewest: Int, best: Int, height: Dp) {
    val ink = rememberPuzzleInk(); val stars = when { moves <= fewest -> 3; moves <= fewest + fewest / 4 + 2 -> 2; else -> 1 }
    Surface(Modifier.fillMaxWidth().height(height).semantics { contentDescription = "$moves moves, fewest $fewest" + (if (best > 0) ", best $best" else "") }, shape = RoundedCornerShape(22.dp), color = Look.Cream, shadowElevation = 6.dp) {
        Canvas(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
            val y = size.height / 2; val r = size.height * .2f
            ringTowerRing(Offset(r * 1.3f, y + r * .7f), r * 1.3f, r * .7f, 0, 10, 1f)
            with(ink) {
                word("$moves", Offset(r * 4.6f, y), size.height * .38f, Look.Ink, FontWeight.Black)
                // The words sit between the count and the stars, smaller on a narrow strip so they never run into the stars.
                val left = r * 4.6f + size.height * .32f + "$moves".length * size.height * .12f; val right = size.width - r * 6.9f; val label = "moves · fewest $fewest"
                val px = minOf(size.height * .22f, (right - left) / (label.length * .56f)); val mid = (left + right) / 2
                word(label, Offset(mid, y - (if (best > 0) size.height * .13f else 0f)), px, Look.InkSoft, FontWeight.Bold)
                if (best > 0) word("best $best", Offset(mid, y + size.height * .17f), minOf(size.height * .2f, px * 1.05f), Color(0xFFB9781F), FontWeight.Black)
            }
            for (i in 0..2) ringTowerStar(Offset(size.width - r * (1.1f + 2.3f * (2 - i)), y), r, i < stars)
        }
    }
}
private fun DrawScope.ringTowerStar(c: Offset, r: Float, on: Boolean) {
    val p = Path(); for (i in 0 until 10) { val a = -PI / 2 + i * PI / 5; val q = if (i % 2 == 0) r else r * .46f; val x = c.x + (q * kotlin.math.cos(a)).toFloat(); val y = c.y + (q * kotlin.math.sin(a)).toFloat(); if (i == 0) p.moveTo(x, y) else p.lineTo(x, y) }; p.close()
    if (on) { drawPath(p, Color(0xFFB9781F)); translate(0f, -r * .08f) { drawPath(p, Brush.verticalGradient(listOf(Color(0xFFFFE58A), Color(0xFFFFB531)), c.y - r, c.y + r)) } } else drawPath(p, Look.InkSoft.copy(alpha = .28f))
}

// ==================== THE POSTS ====================

/** Everything in fractions of the board: x of the width, y of the height. */
private object RingTowerGeo {
    const val BASE = .86f; const val TOP = .2f; const val LIFT = .12f
    fun postX(p: Int) = .18f + p * .32f
    fun postAt(x: Float) = when { x < .34f -> 0; x < .66f -> 1; else -> 2 }
    /** How tall one ring is for [n] rings. */
    fun thick(n: Int) = minOf(.075f, (BASE - TOP - .04f) / n)
    /** Half the width of ring [r] of [n], as a fraction of the width. */
    fun half(r: Int, n: Int) = .045f + (.135f - .045f) * (if (n <= 1) 1f else r / (n - 1f))
    /** Where the foot of ring [r] rests. */
    fun restY(cells: List<Int>, r: Int, n: Int): Float { val p = cells[r]; var below = 0; for (j in r + 1 until n) if (cells[j] == p) below++; return BASE - below * thick(n) }
}

internal val RingTowerColours = listOf(Color(0xFF9B5DE8), Color(0xFF5B6CF0), Color(0xFF2C9BEB), Color(0xFF17B3A4), Color(0xFF3DBA4E), Color(0xFF9CCB2E), Color(0xFFF7C631), Color(0xFFFA9A2B), Color(0xFFF2603A), Color(0xFFE23D5E))
private val RingTowerKnock = listOf("cradle_wood_1.wav", "cradle_wood_2.wav", "cradle_wood_3.wav")

/** One painted ring seen a little from above: [c] is the middle of its foot, [a] half its width, [t] its height. [k] picks the colour, 0..9. */
private fun DrawScope.ringTowerRing(c: Offset, a: Float, t: Float, k: Int, of: Int, alpha: Float, squash: Float = 0f, glow: Float = 0f) {
    if (a <= 0f || alpha <= .01f) return
    val col = RingTowerColours[(k * 10 / of.coerceAtLeast(1)).coerceIn(0, 9)]; val b = a * .2f
    scale(1f + squash * .08f, 1f - squash * .12f, c) {
        val top = c.y - t
        // The side: a band shaded like a rounded edge, with a darker foot.
        val side = Path().apply { moveTo(c.x - a, top); lineTo(c.x - a, c.y); arcTo(Rect(c.x - a, c.y - b, c.x + a, c.y + b), 180f, -180f, false); lineTo(c.x + a, top); close() }
        drawPath(side, Brush.horizontalGradient(listOf(lerp(col, Color.Black, .45f), lerp(col, Color.White, .25f), col, lerp(col, Color.Black, .3f), lerp(col, Color.Black, .5f)), c.x - a, c.x + a), alpha = alpha)
        drawPath(side, Brush.verticalGradient(listOf(Color.White.copy(alpha = .28f), Color.Transparent, Color.Black.copy(alpha = .22f)), top, c.y + b), alpha = alpha)
        // The top face, with the hole the post goes through.
        drawOval(Brush.verticalGradient(listOf(lerp(col, Color.White, .45f), lerp(col, Color.White, .15f)), top - b, top + b), Offset(c.x - a, top - b), Size(a * 2, b * 2), alpha = alpha)
        drawOval(Color.White.copy(alpha = .35f * alpha), Offset(c.x - a * .82f, top - b * .78f), Size(a * .9f, b * .5f))
        val ha = a * .2f + t * .1f; drawOval(lerp(col, Color.Black, .6f), Offset(c.x - ha, top - ha * .2f), Size(ha * 2, ha * .4f), alpha = alpha)
        drawLine(Color.White.copy(alpha = .5f * alpha), Offset(c.x - a * .75f, top + t * .28f), Offset(c.x - a * .25f, top + t * .28f), t * .09f, StrokeCap.Round)
        if (glow > 0f) drawPath(side, Color(0xFFFFE08A).copy(alpha = glow), style = Stroke(t * .14f))
    }
}

/** The plank and the three posts. Drawn once and kept. */
private fun DrawScope.ringTowerBase(n: Int, goal: Int) {
    val w = size.width; val h = size.height; val dark = Look.dark
    val plank = Rect(w * .02f, h * (RingTowerGeo.BASE - .02f), w * .98f, h * (RingTowerGeo.BASE + .085f))
    for (k in 4 downTo 1) drawRoundRect(Color.Black.copy(alpha = .07f), plank.topLeft + Offset(w * .004f * k, h * .012f * k), plank.size, CornerRadius(h * .03f))
    // Front of the plank and its top, in warm maple.
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFB57A45), Color(0xFF7C4A24)), plank.top, plank.bottom), plank.topLeft, plank.size, CornerRadius(h * .03f))
    val topFace = Rect(plank.left, plank.top - h * .05f, plank.right, plank.top + h * .03f)
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFE7B57A), Color(0xFFC98E55)), topFace.top, topFace.bottom), topFace.topLeft, topFace.size, CornerRadius(h * .035f))
    val rnd = Random(3); clipPath(Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(topFace, CornerRadius(h * .035f))) }) {
        repeat(12) { val y = topFace.top + rnd.nextFloat() * topFace.height; drawLine(Color(0xFF8A5530).copy(alpha = .12f + rnd.nextFloat() * .1f), Offset(topFace.left, y), Offset(topFace.right, y + (rnd.nextFloat() - .5f) * h * .02f), h * .004f) }
    }
    drawLine(Color.White.copy(alpha = .45f), Offset(topFace.left + h * .03f, topFace.top + h * .006f), Offset(topFace.right - h * .03f, topFace.top + h * .006f), h * .006f, StrokeCap.Round)
    drawLine(Color(0xFF5A3216).copy(alpha = .7f), Offset(plank.left + h * .02f, plank.bottom - h * .004f), Offset(plank.right - h * .02f, plank.bottom - h * .004f), h * .008f, StrokeCap.Round)
    // A brass plate on the front under the goal post.
    val gx = RingTowerGeo.postX(goal) * w; val plate = Rect(gx - w * .05f, plank.top + h * .03f, gx + w * .05f, plank.bottom - h * .02f)
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFFFE6A0), Color(0xFFD6A440), Color(0xFF9C6E1C)), plate.top, plate.bottom), plate.topLeft, plate.size, CornerRadius(h * .012f))
    drawRoundRect(Color.White.copy(alpha = .5f), plate.topLeft, plate.size, CornerRadius(h * .012f), style = Stroke(h * .003f))
    val st = plate.center; val sr = plate.height * .32f
    val star = Path(); for (i in 0 until 10) { val a = -PI / 2 + i * PI / 5; val q = if (i % 2 == 0) sr else sr * .45f; val x = st.x + (q * kotlin.math.cos(a)).toFloat(); val y = st.y + (q * kotlin.math.sin(a)).toFloat(); if (i == 0) star.moveTo(x, y) else star.lineTo(x, y) }; star.close()
    drawPath(star, Color(0xFF7A4E12))
    // The posts: turned wood with a round knob on top.
    for (p in 0..2) {
        val x = RingTowerGeo.postX(p) * w; val pw = w * .016f; val top = h * RingTowerGeo.TOP
        drawOval(Color.Black.copy(alpha = if (dark) .45f else .3f), Offset(x - pw * 2.2f, h * RingTowerGeo.BASE - h * .012f), Size(pw * 4.4f, h * .03f))
        drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFF6B3E1C), Color(0xFFE8B886), Color(0xFFC08850), Color(0xFF6B3E1C)), x - pw, x + pw), Offset(x - pw, top), Size(pw * 2, h * RingTowerGeo.BASE - top), CornerRadius(pw))
        drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFF6D3A6), Color(0xFFB57A45), Color(0xFF6B3E1C)), Offset(x - pw * .6f, top - pw * .6f), pw * 2.4f), pw * 1.7f, Offset(x, top))
    }
}

private class RingTowerView(
    val s: RingTowerState, val x: List<Animatable<Float, *>>, val y: List<Animatable<Float, *>>, val squash: List<Animatable<Float, *>>, val held: Int, val hint: LogicHint?,
    val glow: () -> Float, val rise: () -> Float, val win: () -> Float, val wobble: () -> Float
)

@Composable
private fun RingTowerBoard(v: RingTowerView, modifier: Modifier) {
    val s = v.s; val dark = Look.dark
    key(dark, s.goal) { Canvas(Modifier.fillMaxSize().drawWithCache { onDrawBehind { ringTowerBase(s.n, s.goal) } }) { } }
    Canvas(modifier) {
        val w = size.width; val h = size.height; val n = s.n; val t = RingTowerGeo.thick(n) * h; val rise = v.rise(); val win = v.win()
        val heldRing = if (v.held >= 0) RingTower.top(s, v.held) else -1
        // The goal post wears a soft halo while the tower is being moved.
        val hint = v.hint
        if (hint != null) {
            val tx = RingTowerGeo.postX(hint.put) * w; val g = v.glow()
            drawRoundRect(Color(0xFFFFE08A).copy(alpha = .25f + .35f * g), Offset(tx - w * .15f, h * .1f), Size(w * .3f, h * (RingTowerGeo.BASE - .06f)), CornerRadius(w * .05f), style = Stroke(h * .008f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(h * .03f, h * .02f))))
        }
        // Rings from the bottom of each stack up, the one in the air last.
        val order = (0 until n).sortedWith(compareBy({ it == heldRing || v.y[it].value < RingTowerGeo.BASE - (n - 0.5f) * RingTowerGeo.thick(n) - .02f }, { -it }))
        for (r in order) {
            val k = smooth(rise, (n - 1 - r) * .04f, .45f + (n - 1 - r) * .04f); if (k <= 0f) continue
            val hop = if (win > 0f) { val q = ((win * 1.6f - (n - 1 - r) * .06f)).coerceIn(0f, 1f); sin(q * PI.toFloat()) * h * .05f } else 0f
            val wob = if (r == heldRing) sin(v.wobble() * PI.toFloat() * 6f) * v.wobble() * w * .02f else 0f
            val c = Offset(v.x[r].value * w + wob, v.y[r].value * h - (1f - k) * h * .5f - hop)
            if (r == heldRing) drawOval(Color.Black.copy(alpha = .16f), Offset(c.x - RingTowerGeo.half(r, n) * w * .9f, h * RingTowerGeo.BASE - h * .012f - stackTop(s, v.held) * t), Size(RingTowerGeo.half(r, n) * w * 1.8f, h * .025f))
            val hg = if (hint != null && hint.at.first() == s.cells[r] && RingTower.top(s, s.cells[r]) == r) .5f + .5f * v.glow() else 0f
            ringTowerRing(c, RingTowerGeo.half(r, n) * w, t * .92f, r, n, k, v.squash[r].value, hg)
        }
        if (win > 0f) { val sw = smooth(win, .2f, .9f); if (sw in .01f..0.99f) { val x = (sw * 1.6f - .3f) * w; drawRect(Brush.linearGradient(listOf(Color.Transparent, Color.White.copy(alpha = .2f), Color.Transparent), Offset(x - w * .1f, 0f), Offset(x + w * .1f, h * .2f)), Offset.Zero, size) } }
    }
}
/** How many rings sit on [post], not counting its top ring. */
private fun stackTop(s: RingTowerState, post: Int) = (s.cells.count { it == post } - 1).coerceAtLeast(0)

// ==================== COVER AND GUIDE ====================

private fun DrawScope.ringTowerMini(n: Int, cells: List<Int>, w: Float, h: Float, o: Offset, goal: Int = 2, lifted: Int = -1, liftK: Float = 0f, to: Int = -1, finger: Int = -1, pressed: Boolean = false, glowRing: Int = -1) = translate(o.x, o.y) {
    val old = drawContext.size; drawContext.size = Size(w, h); ringTowerBase(n, goal); drawContext.size = old
    val t = RingTowerGeo.thick(n) * h
    for (r in (0 until n).reversed()) {
        var x = RingTowerGeo.postX(cells[r]); var y = RingTowerGeo.restY(cells, r, n)
        if (r == lifted) { val up = smooth(liftK, 0f, .35f); val across = smooth(liftK, .35f, .7f); val down = smooth(liftK, .7f, 1f); val endY = if (to >= 0) RingTowerGeo.restY(cells.toMutableList().also { it[r] = to }, r, n) else y
            y = y + (RingTowerGeo.LIFT - y) * up; if (to >= 0) { x += (RingTowerGeo.postX(to) - x) * across; y += (endY - RingTowerGeo.LIFT) * down } }
        ringTowerRing(Offset(x * w, y * h), RingTowerGeo.half(r, n) * w, t * .92f, r, n, 1f, glow = if (r == glowRing) .8f else 0f)
    }
    if (finger >= 0) drawFinger(Offset(RingTowerGeo.postX(finger) * w + w * .03f, h * .5f), h * .22f, 1f, pressed)
}
private fun DrawScope.ringTowerCaption(ink: PuzzleInk, text: String) { val c = Offset(size.width / 2, size.height * .9f); drawRoundRect(Look.Cream, c - Offset(size.width * .32f, size.height * .055f), Size(size.width * .64f, size.height * .11f), CornerRadius(size.height * .055f)); with(ink) { word(text, c, size.height * .05f, Look.Ink, FontWeight.Black) } }
private fun DrawScope.ringTowerBox(): Pair<Size, Offset> { val w = minOf(size.width * .9f, size.height * .95f); val h = w / 1.25f; return Size(w, h) to Offset((size.width - w) / 2, size.height * .02f) }

internal val RingTowerCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    val w = minOf(size.width, size.height * 1.2f) * .86f; val h = w / 1.2f
    ringTowerMini(5, listOf(2, 1, 0, 0, 0), w, h, Offset((size.width - w) / 2, (size.height - h) / 2), lifted = 0, liftK = .3f)
}

internal val RingTowerGuide = listOf(
    GuidePage("Lift and set down", "Tap a post to lift its top ring, then tap the post where it goes.", 3.4f) { t, m ->
        val (sz, o) = ringTowerBox(); val k = smooth(t, .6f, 2.0f)
        ringTowerMini(3, if (k >= 1f) listOf(2, 0, 0) else listOf(0, 0, 0), sz.width, sz.height, o, lifted = if (k < 1f) 0 else -1, liftK = k, to = 2, finger = if (t < .6f) 0 else if (t < 2.2f) 2 else -1, pressed = t in .2f..0.6f || t in 1.6f..2.0f)
        ringTowerCaption(PuzzleInk(m), "one ring at a time")
    },
    GuidePage("Small on big", "A ring may only rest on a bigger ring or on an empty post.", 3.2f) { t, m ->
        val (sz, o) = ringTowerBox(); val shake = if (t in .8f..1.6f) sin(t * 40f) * .015f else 0f
        translate(sz.width * shake, 0f) { ringTowerMini(3, listOf(0, 2, 0), sz.width, sz.height, o, lifted = 2, liftK = .34f, glowRing = 2) }
        ringTowerCaption(PuzzleInk(m), "never big on small")
    },
    GuidePage("Move the whole tower", "Bring every ring across to the post with the star.", 3.4f) { t, m ->
        val (sz, o) = ringTowerBox(); val stage = (t / .55f).toInt().coerceIn(0, 5)
        val steps = listOf(listOf(0, 0, 0), listOf(2, 0, 0), listOf(2, 1, 0), listOf(1, 1, 0), listOf(1, 1, 2), listOf(0, 1, 2))
        ringTowerMini(3, steps[stage], sz.width, sz.height, o)
        ringTowerCaption(PuzzleInk(m), "to the star post")
    },
    GuidePage("Fewest moves", "Every tower has a fewest number of moves. Match it for three stars.", 3f) { t, m ->
        val (sz, o) = ringTowerBox(); ringTowerMini(3, listOf(2, 2, 2), sz.width, sz.height, o)
        val c = Offset(size.width / 2, size.height * .9f); drawRoundRect(Look.Cream, c - Offset(size.width * .22f, size.height * .055f), Size(size.width * .44f, size.height * .11f), CornerRadius(size.height * .055f))
        val lit = (smooth(t, .4f, 2.2f) * 3.4f).toInt(); for (i in 0..2) ringTowerStar(Offset(size.width * (.38f + .12f * i), c.y), size.height * .045f, i < lit)
    },
)
