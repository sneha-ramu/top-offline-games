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
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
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
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.currentEpochDay
import com.topgames.core.games.LogicHint
import com.topgames.core.games.Tangram
import com.topgames.core.games.TangramState
import com.topgames.core.games.levelSeed
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

// Tangram: seven lacquered wooden pieces on a table. Lay them all into the dark shadow until the picture is whole.

@Composable
internal fun TangramGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) {
        val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val prefs = rememberPuzzlePrefs(store, state)
        val saved = rememberSavedGame<TangramState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.cells.size == 28 && it.figure in -1 until Tangram.Pictures }
        PreparePuzzle(session, saved, {
            if (endless) Tangram.endless(Random.nextInt(1, Int.MAX_VALUE), prefs.number("kind", 2), 0, 0)
            else if (state.dailyModeActive) currentEpochDay().toInt().let { d -> Tangram.new(1, d * 41 + 9, figure = if (d % 3 == 0) -1 else 3 + d % (Tangram.Pictures - 3), mirror = d % 2 == 0) }
            else Tangram.new(level, levelSeed(level, 131))
        }) { TangramTable(game, state, store, prefs, endless, it) }
    }
}

/** How a piece is shown just now: where its middle is in table steps, its turn in radians and how far it is flipped. */
private class TangramShown(x: Float, y: Float, a: Float, f: Float) { val x = Animatable(x); val y = Animatable(y); val a = Animatable(a); val f = Animatable(f) }

internal val TangramColours = listOf(Color(0xFFE8473E), Color(0xFF2F7BE0), Color(0xFFF6B92B), Color(0xFF27B36A), Color(0xFFF27A2A), Color(0xFF9B5BD3), Color(0xFF17AFC0))

@Composable
private fun TangramTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, prefs: PuzzlePrefs, endless: Boolean, first: TangramState) {
    val session = state.gameSessionKey; val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }
    var now by remember(session) { mutableStateOf(first) }
    var finished by remember(session) { mutableStateOf(false) }; var kept by remember(session) { mutableStateOf(true) }
    AutoSaveGame(store, game.id, session, inProgress = kept) { now }
    var hint by remember(session) { mutableStateOf<LogicHint?>(null) }; var options by remember(session) { mutableStateOf(false) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var w by remember(session) { mutableStateOf(0f) }
    var picked by remember(session) { mutableStateOf(-1) }; var held by remember(session) { mutableStateOf(-1) }
    var order by remember(session, now.start) { mutableStateOf(now.use.toList()) }
    val shown = remember(session, now.start) { List(7) { p -> val q = Tangram.pose(now, p); TangramShown(q[0] / 1000f, q[1] / 1000f, q[2] * PI.toFloat() / 4f, if (q[3] == 1) -1f else 1f) } }
    val lift = remember(session) { Animatable(0f) }; val glow = remember(session) { Animatable(0f) }; val rise = remember(session, now.start) { Animatable(0f) }; val win = remember(session, now.start) { Animatable(0f) }
    val lines = prefs.number("lines", 0) == 1
    LaunchedEffect(session, now.start) { rise.snapTo(0f); rise.animateTo(1f, tween(700, easing = FastOutSlowInEasing)) }
    LaunchedEffect(hint) { if (hint != null) while (true) { glow.animateTo(1f, tween(520)); glow.animateTo(.25f, tween(520)) } else glow.snapTo(0f) }
    LaunchedEffect(held) { if (held >= 0) lift.animateTo(1f, spring(dampingRatio = .55f, stiffness = 520f)) else lift.animateTo(0f, spring(dampingRatio = .75f, stiffness = 520f)) }
    // Every piece glides to where the rules say it is; the one under the finger follows the finger instead.
    LaunchedEffect(now.cells) {
        for (p in now.use) {
            if (p == held) continue
            val q = Tangram.pose(now, p); val sh = shown[p]; val tx = q[0] / 1000f; val ty = q[1] / 1000f; val tf = if (q[3] == 1) -1f else 1f
            var ta = q[2] * PI.toFloat() / 4f; val tau = 2 * PI.toFloat(); while (ta - sh.a.value > PI) ta -= tau; while (sh.a.value - ta > PI) ta += tau
            if (sh.x.value != tx || sh.y.value != ty) { launch { sh.x.animateTo(tx, spring(dampingRatio = .7f, stiffness = 420f)) }; launch { sh.y.animateTo(ty, spring(dampingRatio = .7f, stiffness = 420f)) } }
            if (sh.a.value != ta) launch { sh.a.animateTo(ta, spring(dampingRatio = .58f, stiffness = 380f)) }
            if (sh.f.value != tf) launch { sh.f.animateTo(tf, tween(320, easing = FastOutSlowInEasing)) }
        }
    }
    val placed = remember(now.cells, now.start) { Tangram.placed(now) }
    val cover = remember(now.cells, now.start) { Tangram.cover(now).first }

    fun finish() {
        if (finished) return
        finished = true; hint = null; picked = -1
        val stars = Tangram.stars(now); val name = if (now.figure >= 0) Tangram.Figures[now.figure].name else null
        scope.launch {
            delay(380); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            launch { for (k in 0..4) { store.playClip("marimba_win_note.wav", listOf(0, 4, 7, 12, 16)[k], .55f); delay(115) } }
            store.playClip("glass_clink_chime.wav", 7, .4f)
            val u = w / Tangram.W
            launch { for (p in now.use) { val sh = shown[p]; sparks.burst(Offset(sh.x.value * u, sh.y.value * u), TangramColours[p], u * .5f, 7, .7f); delay(80) } }
            win.animateTo(1f, tween(1600, easing = LinearEasing))
            if (endless) {
                val points = now.points + Tangram.score(now); store.updateVaultBestScore(game, points)
                cheer = name?.let { "It's ${it}!" } ?: listOf("Shape filled!", "Perfect fit!", "All seven in!").random(); delay(1100); cheer = null
                rise.animateTo(0f, tween(260)); now = Tangram.endless(Random.nextInt(1, Int.MAX_VALUE), prefs.number("kind", 2), now.done + 1, points); finished = false
                store.playClip("paper_swipe_brush.wav", gain = .45f)
            } else { delay(150); kept = false; store.recordVaultWin(game, Tangram.score(now), name?.let { "You made ${it}!" } ?: if (stars == 3) "Perfect fit!" else "Level ${now.level} done!", stars) }
        }
    }
    LaunchedEffect(session) { if (Tangram.solved(now)) { delay(500); finish() } }

    fun front(p: Int) { order = order.filter { it != p } + p }
    /** Puts piece [p] down with a pose; the cube of rules changes at once and the picture follows. */
    fun lay(p: Int, x: Float, y: Float, turn: Int, flip: Boolean, sound: Boolean = true) {
        if (finished) return
        val cx = x.coerceIn(.35f, Tangram.W - .35f); val cy = y.coerceIn(.35f, Tangram.H - .35f)
        now = Tangram.move(now, p, cx, cy, turn, flip); hint = null; front(p)
        val u = w / Tangram.W
        if (sound) {
            if (Tangram.inPlace(now, p)) { store.playClip("tile_set.wav", Random.nextInt(0, 3), .55f); store.playClip("chime_bamboo_${1 + Random.nextInt(8)}.wav", gain = .22f); sparks.burst(Offset(cx * u, cy * u), TangramColours[p].copy(alpha = .9f), u * .35f, 5, .4f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
            else store.playClip("wood_piece_place_heavy.wav", Random.nextInt(-1, 3), .35f)
        }
        if (Tangram.solved(now)) finish()
    }
    fun turn(p: Int, by: Int) { if (finished || p < 0) return; val q = Tangram.pose(now, p); val (x, y) = Tangram.snap(now, p, q[0] / 1000f, q[1] / 1000f, q[2] + by, q[3] == 1, .2f); lay(p, x, y, q[2] + by, q[3] == 1, false); store.playClip("domino_slide.wav", Random.nextInt(2, 5), .28f) }
    fun flip(p: Int) { if (finished || p < 0) return; val q = Tangram.pose(now, p); lay(p, q[0] / 1000f, q[1] / 1000f, (8 - q[2]) % 8, q[3] != 1, false); store.playClip("card_flip_snap.wav", gain = .35f) }
    fun change(to: TangramState) { if (finished || to == now) return; now = to; hint = null; store.playClip("sand_brush_soft.wav", gain = .4f); if (Tangram.solved(now)) finish() }
    fun askHint() { if (finished) return; val h = Tangram.hint(now) ?: return; hint = h; picked = h.at.firstOrNull() ?: -1; if (!h.wrong) now = now.copy(hints = now.hints + 1); store.playClip("marimba_win_note.wav", -5, .45f) }
    fun follow() {
        val h = hint ?: return; hint = null
        if (h.wrong) { change(Tangram.undo(now)); return }
        val p = h.at.first(); val part = Tangram.target(now)[h.put]; val q = Tangram.poseFor(Tangram.Kind[p], part); lay(p, q[0] / 1000f, q[1] / 1000f, q[2], q[3] == 1)
    }

    PuzzleRoom({ k, e ->
        val cmd = e.isCtrlPressed || e.isMetaPressed
        when {
            options -> false
            k == Key.Z && cmd && e.isShiftPressed || k == Key.Y && cmd -> { change(Tangram.redo(now)); true }
            k == Key.Z && cmd || k == Key.U || k == Key.Backspace -> { change(Tangram.undo(now)); true }
            k == Key.T || k == Key.Spacebar || k == Key.E -> { turn(picked, 1); true }
            k == Key.Q -> { turn(picked, -1); true }
            k == Key.F -> { flip(picked); true }
            k == Key.R -> { change(Tangram.restart(now)); true }
            k == Key.H -> { askHint(); true }
            k == Key.Tab -> { picked = now.use[(now.use.indexOf(picked) + 1) % now.use.size]; true }
            k == Key.Escape -> { if (hint != null) hint = null else picked = -1; true }
            else -> arrowOf(k)?.let { (dx, dy) -> if (picked >= 0) { val q = Tangram.pose(now, picked); lay(picked, q[0] / 1000f + dx * .5f, q[1] / 1000f + dy * .5f, q[2], q[3] == 1) }; true } ?: false
        }
    }) { low ->
        val name = if (now.figure >= 0) Tangram.Figures[now.figure].name else null
        GameTable(
            ratio = { _ -> Tangram.W / Tangram.H }, side = if (low) 280.dp else 300.dp,
            top = { m, _ ->
                PuzzleTop(m, (if (endless) "Endless" + (if (now.done > 0) "  ·  ${now.done} made" else "") else if (state.dailyModeActive) "Today's shape" else "Level ${now.level}") + "  ·  " + (name?.replaceFirstChar { it.uppercase() } ?: "A new shape"),
                    if (finished) "All in!" else "$placed of ${now.use.size} in place", cover, { options = true; store.playTap() })
            },
            tools = { m, wide ->
                HintOver(hint?.words, if (hint?.wrong == true) "Undo one" else "Show me", ::follow, { hint = null }, m) {
                    PuzzleTools(Modifier.fillMaxWidth(), wide, low, if (now.log.canUndo && !finished) ({ change(Tangram.undo(now)) }) else null, if (now.log.canRedo && !finished) ({ change(Tangram.redo(now)) }) else null, buildList {
                        add(PuzzleTool(Icons.Rounded.RotateRight, "Turn", ready = !finished && picked >= 0) { turn(picked, 1) })
                        add(PuzzleTool(Icons.Rounded.Flip, "Flip", ready = !finished && picked >= 0) { flip(picked) })
                        add(PuzzleTool(Icons.Rounded.Lightbulb, "Hint", ready = !finished) { askHint() })
                        if (!state.dailyModeActive) add(endlessTool(store, game.id, endless, !finished))
                    })
                }
            }
        ) { _ ->
            val nowState by rememberUpdatedState(now); val finishedNow by rememberUpdatedState(finished); val orderNow by rememberUpdatedState(order)
            val layNow by rememberUpdatedState(::lay); val turnNow by rememberUpdatedState(::turn)
            val ink = rememberTextMeasurer(4)
            Canvas(Modifier.fillMaxSize().onSizeChanged { w = it.width.toFloat() }.semantics { contentDescription = "Tangram table, ${name ?: "a new shape"}. $placed of ${now.use.size} pieces in place." }
                .pointerInput(session, now.start) {
                    awaitEachGesture {
                        val down = awaitFirstDown(); if (finishedNow) return@awaitEachGesture
                        val u = size.width / Tangram.W; val s = nowState
                        // The piece on top under the finger, with a little room round small pieces.
                        val at = Offset(down.position.x / u, down.position.y / u)
                        val p = orderNow.asReversed().firstOrNull { tangramInside(Tangram.corners(s, it), at.x, at.y, .12f) } ?: run { picked = -1; return@awaitEachGesture }
                        down.consume(); picked = p; held = p; front(p); hint = null
                        val sh = shown[p]; val grab = Offset(sh.x.value, sh.y.value) - at
                        store.playClip("wood_piece_lift.wav", 3, .28f)
                        var moved = 0f; var last = down.position; val history = ArrayList<Pair<Long, Offset>>()
                        while (true) {
                            val e = awaitPointerEvent(); val c = e.changes.firstOrNull { it.id == down.id } ?: e.changes.first(); if (!c.pressed) break
                            moved += (c.position - last).getDistance(); last = c.position; c.consume()
                            if (moved > u * .12f) { val to = Offset(c.position.x / u, c.position.y / u) + grab; scope.launch { sh.x.snapTo(to.x); sh.y.snapTo(to.y) }; history += c.uptimeMillis to to }
                        }
                        held = -1
                        val q = Tangram.pose(nowState, p)
                        if (history.isEmpty()) { turnNow(p, 1); return@awaitEachGesture }
                        // Drop where the piece was a moment before the finger lifted, so a twitch on lifting does not move it.
                        val end = history.last().first; val spot = history.lastOrNull { it.first <= end - 110 }?.second ?: history.first().second
                        val use = if ((history.last().second - spot).getDistance() < .6f) spot else history.last().second
                        val (x, y) = Tangram.snap(nowState, p, use.x, use.y, q[2], q[3] == 1)
                        layNow(p, x, y, q[2], q[3] == 1, true)
                    }
                }) {
                val u = size.width / Tangram.W
                tangramTable(now, u, lines && !finished, rise.value, win.value)
                // The hint's outline, where its piece goes.
                hint?.takeIf { !it.wrong }?.let { h -> val part = Tangram.target(now)[h.put]; val path = tangramPath(part.pts, u, u * .06f)
                    drawPath(path, Color(0xFFFFE08A).copy(alpha = .25f + .35f * glow.value)); drawPath(path, Color(0xFFFFD04A), style = Stroke(u * .06f, join = StrokeJoin.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(u * .2f, u * .12f), glow.value * u))) }
                for (p in order) {
                    val sh = shown[p]; val up = if (p == held) lift.value else 0f
                    val hop = if (win.value > 0f) sin(((win.value * 2.2f - order.indexOf(p) * .1f).coerceIn(0f, 1f)) * PI.toFloat()) * .35f else 0f
                    tangramPiece(Tangram.Kind[p], sh.x.value, sh.y.value - hop, sh.a.value, sh.f.value, u, TangramColours[p], up, p == picked && !finished, if (hint?.at?.contains(p) == true) glow.value else 0f, rise.value)
                }
                if (win.value > 0f && name != null) {
                    val k = smooth(win.value, .15f, .45f)
                    readableText(ink, name.replaceFirstChar { it.uppercase() } + "!", Offset(size.width / 2, u * (Tangram.TRAY - .55f)), u * .62f * (.8f + .2f * k), Color.White, alpha = k)
                }
            }
            SparkLayer(sparks, Modifier.fillMaxSize()); Cheer(cheer)
            if (!finished) Calm3Banner(if (endless) "e${now.done}" to now.start else now.level to now.start, (if (endless) "Endless  ·  Shape ${now.done + 1}" else "Level ${now.level}") + "  ·  " + (name?.let { "Make $it" } ?: "Fill the shape"),
                "Drag the pieces onto the shadow. Tap one to turn it.", Icons.Rounded.Category)
        }
        OptionsSheet(options, "Options", { options = false }) {
            SwitchRow("Show the pieces' lines", "Faint lines on the shadow show where each piece goes", lines) { prefs.set("lines", if (it) 1 else 0) }
            if (endless) ChoiceRow("What to fill?", "Starts a new shape", listOf("Pictures", "Made-up shapes", "Both"), prefs.number("kind", 2)) {
                prefs.set("kind", it); options = false; if (!finished) { hint = null; now = Tangram.endless(Random.nextInt(1, Int.MAX_VALUE), it, now.done, now.points) }
            }
            else Text("Drag a piece to move it. Tap it to turn it an eighth of a turn. Flip turns the chosen piece over.", color = Look.InkSoft)
            LookButton("Put every piece back", Modifier.fillMaxWidth(), quiet = true, height = 48.dp) { options = false; if (!finished && now.cells != now.start) change(Tangram.restart(now)) }
        }
    }
}

// ==================== DRAWING ====================

/** True when (x, y) lies in the piece, or within [grow] steps of its middle-ward edge. */
private fun tangramInside(pts: List<Pair<Float, Float>>, x: Float, y: Float, grow: Float): Boolean {
    val cx = pts.map { it.first }.average().toFloat(); val cy = pts.map { it.second }.average().toFloat()
    // Test against the piece grown a little from its middle.
    val big = pts.map { (px, py) -> val dx = px - cx; val dy = py - cy; val l = kotlin.math.sqrt(dx * dx + dy * dy).coerceAtLeast(.01f); (px + dx / l * grow) to (py + dy / l * grow) }
    var pos = 0; var neg = 0
    for (i in big.indices) { val (ax, ay) = big[i]; val (bx, by) = big[(i + 1) % big.size]; val c = (bx - ax) * (y - ay) - (by - ay) * (x - ax); if (c > 0) pos++ else if (c < 0) neg++ }
    return pos == 0 || neg == 0
}

/** A polygon with softly rounded corners, in pixels. */
private fun tangramPath(pts: List<Pair<Float, Float>>, u: Float, round: Float, shift: Offset = Offset.Zero): Path {
    val p = Path(); val n = pts.size; val o = pts.map { Offset(it.first * u, it.second * u) + shift }
    for (i in 0 until n) {
        val a = o[(i + n - 1) % n]; val b = o[i]; val c = o[(i + 1) % n]
        val ab = (a - b); val cb = (c - b); val r1 = minOf(round, ab.getDistance() * .4f); val r2 = minOf(round, cb.getDistance() * .4f)
        val p1 = b + ab / ab.getDistance() * r1; val p2 = b + cb / cb.getDistance() * r2
        if (i == 0) p.moveTo(p1.x, p1.y) else p.lineTo(p1.x, p1.y); p.quadraticTo(b.x, b.y, p2.x, p2.y)
    }
    p.close(); return p
}

/** The table: a wooden top, a paper card with the shadow on it, and a tray below. */
private fun DrawScope.tangramTable(s: TangramState, u: Float, lines: Boolean, rise: Float, win: Float) {
    val dark = Look.dark
    drawWoodFrame(u * .55f, u * .5f)
    val cardTL = Offset(u * .42f, u * .42f); val card = Size(size.width - u * .84f, u * (Tangram.TRAY - .3f) - u * .42f)
    drawRoundRect(Color.Black.copy(alpha = .18f), cardTL + Offset(0f, u * .08f), card, CornerRadius(u * .4f))
    drawRoundRect(Brush.verticalGradient(listOf(if (dark) Color(0xFF3A3150) else Color(0xFFFFFBF2), if (dark) Color(0xFF2C2540) else Color(0xFFF6EBDA)), cardTL.y, cardTL.y + card.height), cardTL, card, CornerRadius(u * .4f))
    drawInnerShade(cardTL, card, u * .4f, u * .3f)
    // Faint dotted grid on the card, as on squared paper.
    val dot = if (dark) Color.White.copy(alpha = .07f) else Color(0xFF7A5A40).copy(alpha = .10f)
    var gy = 1f; while (gy < Tangram.TRAY - .4f) { var gx = 1f; while (gx < Tangram.W - .5f) { drawCircle(dot, u * .035f, Offset(gx * u, gy * u)); gx += 1f }; gy += 1f }
    val trayTL = Offset(u * .42f, u * (Tangram.TRAY + .05f)); val tray = Size(size.width - u * .84f, size.height - trayTL.y - u * .42f)
    drawRoundRect(if (dark) Color(0xFF2A1A12) else Color(0xFF8E5A33), trayTL, tray, CornerRadius(u * .35f))
    drawRoundRect(Brush.verticalGradient(listOf(if (dark) Color(0xFF3A2519) else Color(0xFFA9703F), if (dark) Color(0xFF4A3020) else Color(0xFFBF8550)), trayTL.y, trayTL.y + tray.height), trayTL + Offset(u * .05f, u * .05f), Size(tray.width - u * .1f, tray.height - u * .1f), CornerRadius(u * .3f))
    drawInnerShade(trayTL, tray, u * .35f, u * .35f)
    // The shadow to fill, fading away once the picture is whole.
    val parts = Tangram.target(s); val a = rise * (1f - smooth(win, .1f, .5f) * .7f)
    val ink = if (dark) Color(0xFF15111F) else Color(0xFF3B3450)
    for (part in parts) { val path = tangramPath(part.pts, u, 0f); drawPath(path, ink, alpha = a); drawPath(path, ink, alpha = a, style = Stroke(u * .02f)) }
    if (lines) for (part in parts) drawPath(tangramPath(part.pts, u, 0f), Color.White.copy(alpha = .22f * a), style = Stroke(u * .025f, join = StrokeJoin.Round))
}

/** One lacquered wooden piece with a bevel and a shadow. */
private fun DrawScope.tangramPiece(kind: Int, x: Float, y: Float, angle: Float, flipX: Float, u: Float, colour: Color, up: Float, chosen: Boolean, glow: Float, alpha: Float) {
    val pts = Tangram.cornersAt(kind, x, y, angle, flipX); val r = u * .07f
    val lift = up * u * .12f
    val body = tangramPath(pts, u, r, Offset(0f, -lift))
    drawPath(tangramPath(pts, u, r, Offset(u * (.05f + up * .1f), u * (.09f + up * .22f))), Color.Black.copy(alpha = (.26f - up * .06f) * alpha))
    if (glow > 0f) drawPath(body, Color(0xFFFFE08A).copy(alpha = .8f * glow), style = Stroke(u * (.12f + .1f * glow), join = StrokeJoin.Round))
    val xs = pts.map { it.first * u }; val ys = pts.map { it.second * u }; val tl = Offset(xs.min(), ys.min() - lift); val br = Offset(xs.max(), ys.max() - lift)
    val faceUp = flipX > 0f
    drawPath(body, Brush.linearGradient(listOf(lerp(colour, Color.White, if (faceUp) .18f else .05f), colour, lerp(colour, Color.Black, if (faceUp) .22f else .32f)), tl, br), alpha = alpha)
    // Grain, and a soft sheen across the top.
    clipPath(body) {
        val span = (br - tl).getDistance()
        for (i in 0..5) { val t = i / 5f; val a = tl + Offset(-span * .2f, (br.y - tl.y) * t); drawLine(Color.Black.copy(alpha = .05f), a, a + Offset(span * 1.4f, span * .18f), u * .03f) }
        drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = .26f), Color.Transparent), tl.y, tl.y + (br.y - tl.y) * .55f), tl, Size(br.x - tl.x, br.y - tl.y))
    }
    drawPath(body, lerp(colour, Color.Black, .35f).copy(alpha = alpha), style = Stroke(u * .035f, join = StrokeJoin.Round))
    val cx = pts.map { it.first }.average().toFloat(); val cy = pts.map { it.second }.average().toFloat()
    val inner = pts.map { (px, py) -> (cx + (px - cx) * .8f) to (cy + (py - cy) * .8f) }
    drawPath(tangramPath(inner, u, r * .7f, Offset(0f, -lift)), Color.White.copy(alpha = .22f * alpha), style = Stroke(u * .025f, join = StrokeJoin.Round))
    if (chosen) drawPath(body, Color.White.copy(alpha = .9f), style = Stroke(u * .05f, join = StrokeJoin.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(u * .16f, u * .1f))))
}

// ==================== COVER AND GUIDE ====================

/** Draws [s] into a box of [area] at [o]: the table, then every piece where it lies. */
private fun DrawScope.tangramMini(s: TangramState, o: Offset, wide: Float, poses: (Int) -> List<Float>? = { null }, chosen: Int = -1, table: Boolean = true, glowPart: Int = -1) {
    val u = wide / Tangram.W
    translate(o.x, o.y) {
        val old = drawContext.size; drawContext.size = Size(wide, wide * Tangram.H / Tangram.W)
        if (table) tangramTable(s, u, false, 1f, 0f)
        if (glowPart >= 0) drawPath(tangramPath(Tangram.target(s)[glowPart].pts, u, u * .06f), Color(0xFFFFD04A), style = Stroke(u * .07f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(u * .2f, u * .12f))))
        for (p in s.use) { val q = poses(p) ?: Tangram.pose(s, p).let { listOf(it[0] / 1000f, it[1] / 1000f, it[2] * PI.toFloat() / 4f, if (it[3] == 1) -1f else 1f) }
            tangramPiece(Tangram.Kind[p], q[0], q[1], q[2], q[3], u, TangramColours[p], 0f, p == chosen, 0f, 1f) }
        drawContext.size = old
    }
}
private fun tangramSolvedPoses(s: TangramState): Map<Int, List<Float>> = Tangram.answer(s).mapValues { (p, part) -> Tangram.poseFor(Tangram.Kind[p], part).let { listOf(it[0] / 1000f, it[1] / 1000f, it[2] * PI.toFloat() / 4f, if (it[3] == 1) -1f else 1f) } }

private val TangramCat by lazy { Tangram.new(1, 5, figure = Tangram.Figures.indexOfFirst { it.name == "a cat" }) }
private val TangramHouse by lazy { Tangram.new(1, 7, figure = Tangram.Figures.indexOfFirst { it.name == "a house" }) }

internal val TangramCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    val s = TangramCat; val done = tangramSolvedPoses(s)
    // The cat made of bright pieces, with two pieces still lying beside it.
    val wide = minOf(size.width, size.height * Tangram.W / (Tangram.TRAY + .2f)) * 1.25f; val u = wide / Tangram.W
    val o = Offset((size.width - wide) / 2, (size.height - u * Tangram.TRAY) / 2 + u * .1f)
    drawRect(Brush.verticalGradient(listOf(Color(0xFFFFF4E0), Color(0xFFF7DDBA))), Offset.Zero, size)
    translate(o.x, o.y) {
        val parts = Tangram.target(s); for (part in parts) drawPath(tangramPath(part.pts, u, 0f), Color(0xFF3B3450).copy(alpha = .18f))
        for (p in s.use) { val q = done.getValue(p); val away = p == 6 || p == 5; tangramPiece(Tangram.Kind[p], q[0] + if (away) 2.1f else 0f, q[1] + if (away) .9f else 0f, q[2] + if (away) .5f else 0f, q[3], u, TangramColours[p], if (away) .5f else 0f, false, 0f, 1f) }
    }
}

private fun DrawScope.tangramCaption(m: TextMeasurer, text: String) { val ink = PuzzleInk(m); val c = Offset(size.width / 2, size.height * .9f); drawRoundRect(Look.Cream, c - Offset(size.width * .34f, size.height * .055f), Size(size.width * .68f, size.height * .11f), CornerRadius(size.height * .055f)); with(ink) { word(text, c, size.height * .05f, Look.Ink, FontWeight.Black) } }
private fun DrawScope.tangramBox(): Pair<Float, Offset> { val wide = minOf(size.width * .78f, size.height * .8f * Tangram.W / Tangram.H); return wide to Offset((size.width - wide) / 2, (size.height * .82f - wide * Tangram.H / Tangram.W) / 2) }

internal val TangramGuide = listOf(
    GuidePage("Fill the shadow", "Drag the coloured pieces onto the dark shadow until it is all covered.", 3.4f) { t, m ->
        val s = TangramHouse; val (wide, o) = tangramBox(); val done = tangramSolvedPoses(s); val k = smooth(t, .4f, 1.6f)
        val p = done.keys.first { Tangram.Kind[it] == 0 }; val start = Tangram.pose(s, p).let { listOf(it[0] / 1000f, it[1] / 1000f) }; val end = done.getValue(p)
        val x = start[0] + (end[0] - start[0]) * k; val y = start[1] + (end[1] - start[1]) * k
        tangramMini(s, o, wide, { q -> when { q == p -> listOf(x, y, end[2], end[3]); else -> null } })
        val u = wide / Tangram.W; drawFinger(o + Offset(x * u, y * u + u * .3f), u * 1.4f, 1f, t in .3f..1.7f)
        tangramCaption(m, "drag a piece onto it")
    },
    GuidePage("Tap to turn", "Tap a piece to turn it an eighth of a turn. Keep tapping until it fits.", 3.2f) { t, m ->
        val s = TangramHouse; val (wide, o) = tangramBox(); val p = s.use.first { Tangram.Kind[it] == 1 }; val q = Tangram.pose(s, p)
        val steps = (t / .8f).toInt().coerceAtMost(3); val part = (t / .8f - steps).coerceIn(0f, 1f); val a = q[2] * PI.toFloat() / 4f + (steps + smooth(part, 0f, .35f)) * PI.toFloat() / 4f
        tangramMini(s, o, wide, { it2 -> if (it2 == p) listOf(q[0] / 1000f, q[1] / 1000f, a, 1f) else null }, chosen = p)
        val u = wide / Tangram.W; drawFinger(o + Offset(q[0] / 1000f * u, q[1] / 1000f * u + u * .2f), u * 1.4f, 1f, part < .25f)
        tangramCaption(m, "tap to turn")
    },
    GuidePage("Flip it over", "Some shapes need the slanted piece the other way round. Choose it, then press Flip.", 3f) { t, m ->
        val s = TangramHouse; val (wide, o) = tangramBox(); val p = 6; val q = Tangram.pose(s, p); val f = 1f - 2f * smooth(t, .8f, 1.4f)
        tangramMini(s, o, wide, { it2 -> if (it2 == p) listOf(q[0] / 1000f, q[1] / 1000f, q[2] * PI.toFloat() / 4f, f) else null }, chosen = p)
        tangramCaption(m, "Flip turns it over")
    },
    GuidePage("A hint when you want one", "Hint lights up one piece and the place it goes. Show me puts it there.", 3f) { t, m ->
        val s = TangramHouse; val (wide, o) = tangramBox(); val h = Tangram.hint(s)!!
        tangramMini(s, o, wide, glowPart = if (sin(t * 6f) > -.3f) h.put else -1)
        tangramCaption(m, "the outline shows where")
    },
)

