package com.topgames.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AllInclusive
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.BlockClear
import com.topgames.core.BlockClearState
import com.topgames.core.BlockPiece
import com.topgames.core.FoleyEffect
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.currentEpochDay
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

private const val N = BlockClear.N
private val Blocks = listOf(Color(0xFFF0435C), Color(0xFFFF9433), Color(0xFFFFC928), Color(0xFF3CC46B), Color(0xFF2FB4E8), Color(0xFF5C74F2), Color(0xFFB45CF0))
private val Gems = listOf(Color(0xFFFFF3B0), Color(0xFFB9F4FF), Color(0xFFFFC2DC))
private val GemNames = listOf("stars", "diamonds", "hearts")
private fun blockColour(v: Int) = Blocks[(v % 10 - 1).coerceIn(0, 6)]

/** Sizes of the one canvas that holds the board and the blocks below (or beside) it. */
private class BlockLayout(size: Size, val wide: Boolean) {
    val u = if (wide) size.height / (N + .5f) else size.width / (N + .5f)
    val pad = u * .25f
    val board = Offset(pad, pad)
    fun slot(i: Int) = if (wide) Offset(u * (N + .72f) + (size0.width - u * (N + .72f)) / 2, size0.height * (i * 2 + 1) / 6) else Offset(size0.width * (i * 2 + 1) / 6, u * (N + .72f) + (size0.height - u * (N + .72f)) / 2)
    private val size0 = size
    val small = .56f
    fun cell(i: Int) = board + Offset((i % N + .5f) * u, (i / N + .5f) * u)
}

private fun centreOf(shape: Int): Offset { val s = BlockClear.Shapes[shape]; return Offset((s.maxOf { it.second } + 1) / 2f, (s.maxOf { it.first } + 1) / 2f) }

@Composable
fun BlockClearGame(state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && state.activeVaultGame.id in state.config.endlessGames
    key(endless) { BlockClearBoard(state, store, endless) }
}

@Composable
private fun BlockClearBoard(state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val game = state.activeVaultGame
    val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<BlockClearState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.board.size == N * N }
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }

    var now by remember(session) { mutableStateOf(saved ?: BlockClear.new(level, if (state.dailyModeActive) currentEpochDay().toInt() else Random.nextInt(1, 1_000_000), endless)) }
    val start = remember(session) { BlockClear.new(level, 1, endless).goal }
    var back by remember(session) { mutableStateOf<BlockClearState?>(null) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }

    // Only what is on screen right now; none of it is saved.
    var held by remember(session) { mutableStateOf<Int?>(null) }
    var finger by remember(session) { mutableStateOf(Offset.Zero) }
    var aim by remember(session) { mutableStateOf<Int?>(null) }
    var glow by remember(session) { mutableStateOf<Set<Int>>(emptySet()) }
    val lift = remember(session) { Animatable(0f) }
    var homing by remember(session) { mutableStateOf<Pair<Int, Offset>?>(null) }
    val home = remember(session) { Animatable(1f) }
    var fresh by remember(session) { mutableStateOf<Set<Int>>(emptySet()) }
    val settle = remember(session) { Animatable(1f) }
    var leaving by remember(session) { mutableStateOf<Map<Int, Int>>(emptyMap()) }
    var heart by remember(session) { mutableStateOf(0) }
    val sweep = remember(session) { Animatable(1f) }
    val deal = remember(session) { Animatable(if (saved == null) 0f else 1f) }
    val grey = remember(session) { Animatable(0f) }
    var cheer by remember(session) { mutableStateOf<String?>(null) }
    var cheering by remember(session) { mutableStateOf<Job?>(null) }
    // A held block waits where it is until the finger moves or stays down a moment; a quick tap turns it instead.
    var rising by remember(session) { mutableStateOf(false) }
    val press = remember(session) { Animatable(0f) }; var touched by remember(session) { mutableStateOf(-1) }
    val spins = remember(session) { List(3) { Animatable(0f) } }
    val wiggles = remember(session) { List(3) { Animatable(1f) } }
    LaunchedEffect(session) { if (deal.value < 1f) deal.animateTo(1f, tween(620)) }

    fun shout(text: String) { cheering?.cancel(); cheering = scope.launch { cheer = text; delay(1000); cheer = null } }
    fun checkEnd() {
        if (finished) return
        if (BlockClear.won(now)) { finished = true; scope.launch { delay(650); store.recordVaultWin(game, now.score, "Level $level done!", BlockClear.stars(now)) } }
        else if (BlockClear.stuck(now)) {
            if (now.swaps > 0 || (now.undos > 0 && back != null)) store.showToast("Nothing fits. Try New blocks or Undo.")
            else { finished = true; scope.launch { grey.animateTo(1f, tween(900, easing = LinearEasing)); delay(250); if (endless) store.updateVaultBestScore(game, now.score); store.recordVaultLoss(game, "No more room", if (endless) "You scored ${grouped(now.score)}" else "Leave space for the big blocks") } }
        }
    }
    LaunchedEffect(session) { delay(700); checkEnd() }

    fun drop(slot: Int, at: Int, lay: BlockLayout) {
        val piece = now.tray[slot] ?: return; val before = now
        val hit = BlockClear.place(now, slot, at / N, at % N) ?: return
        back = before; val cells = BlockClear.Shapes[piece.shape].mapIndexed { i, (y, x) -> (at / N + y) * N + at % N + x to piece.color + 10 * (piece.gems[i] ?: 0) }.toMap()
        val newTray = hit.state.tray.none { it == null } && before.tray.count { it != null } == 1
        now = hit.state; store.playEffect(FoleyEffect.MARBLE_STONE); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        fresh = cells.keys - hit.cleared
        scope.launch { settle.snapTo(0f); settle.animateTo(1f, spring(dampingRatio = .42f, stiffness = 520f)) }
        if (newTray) scope.launch { deal.snapTo(0f); deal.animateTo(1f, tween(460)) }
        if (hit.cleared.isNotEmpty()) {
            val full = (before.board.mapIndexed { i, v -> i to v }.toMap() + cells).filterKeys { it in hit.cleared }
            leaving = full; heart = cells.keys.sorted()[cells.size / 2]; val n = hit.rows.size + hit.cols.size
            scope.launch { sweep.snapTo(0f); sweep.animateTo(1f, tween(430, easing = LinearEasing)); leaving = emptyMap() }
            for ((i, v) in full) { sparks.burst(lay.cell(i), blockColour(v), lay.u, if (full.size > 20) 4 else 6); if (v >= 10) { val k = v / 10; sparks.fly(lay.cell(i), Offset(lay.u * (1.2f + k), -lay.u * 1.2f), .6f, .08f) { p, t -> drawGem(k, p, lay.u * (.30f + .14f * sin(t * PI.toFloat()))) } } }
            store.playCandyPops(n, now.combo)
            sparks.say("+${hit.points}", lay.cell(heart), big = n > 1)
            if (hit.swept) shout("All clear!  +300") else if (n >= 3) shout(if (n >= 4) "Fantastic!" else "Wonderful!") else if (now.combo >= 3 && before.combo > 0) shout("Combo ×${now.combo}")
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
        if (endless) store.updateVaultBestScore(game, now.score)
        checkEnd()
    }

    /** A quarter turn clockwise, free and as often as you like. A block that looks the same turned just gives a little shake. */
    fun turn(slot: Int) {
        val piece = now.tray[slot] ?: return; val next = BlockClear.turn(piece)
        if (next == piece) {
            store.playClip("domino_click_1.wav", -3, .3f)
            scope.launch { wiggles[slot].snapTo(0f); wiggles[slot].animateTo(1f, tween(380, easing = LinearEasing)) }
            return
        }
        now = BlockClear.turn(now, slot)
        // Undo brings back the board as it was, with this block still turned the new way.
        back?.let { b -> if (b.tray.getOrNull(slot) == piece) back = BlockClear.turn(b, slot) }
        store.playClip("domino_click_2.wav", 0, .5f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        // The new shape is drawn turned back by the angle still to go, so quick taps run on smoothly.
        scope.launch { spins[slot].snapTo(spins[slot].value - 90f); spins[slot].animateTo(0f, tween(300, easing = BlockTurnEasing)) }
    }

    val locked by rememberUpdatedState(finished); val current by rememberUpdatedState(now)
    GameTable(
        ratio = { wide -> if (wide) (N + .5f + 3.2f) / (N + .5f) else (N + .5f) / (N + .5f + 3f) },
        top = { m, _ ->
            if (endless) GoalCard(m, "Endless  ·  Gift in ${grouped(BlockClear.GIFT_EVERY - now.score % BlockClear.GIFT_EVERY)}", grouped(now.score), now.score % BlockClear.GIFT_EVERY / BlockClear.GIFT_EVERY.toFloat(), grouped(maxOf(store.statsFor(game).bestScore, now.score)), "best")
            else if (now.target > 0) GoalCard(m, "Level $level  ·  Score ${grouped(now.target)} points", grouped(now.score), now.score / now.target.toFloat(), if (now.combo > 1) "×${now.combo}" else "${now.helps}", if (now.combo > 1) "combo" else "helps")
            else GoalCard(m, if (level == 1 && now.score == 0) "Clear lines for stars" else "Level $level  ·  Collect", badge = if (now.combo > 1) "×${now.combo}" else grouped(now.score), badgeLabel = if (now.combo > 1) "combo" else "points") {
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    now.goal.forEach { (k, left) -> Row(Modifier.semantics { contentDescription = "$left ${GemNames[k - 1]} to collect" }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Canvas(Modifier.size(34.dp)) { drawJewelBlock(Offset.Zero, size.width, Color(0xFF8B6BD9)); drawGem(k, center, size.width * .34f) }
                        Text(if (left > 0) "$left" else "✓", color = if (left > 0) Look.Ink else Look.Leaf, fontSize = 21.sp, fontWeight = FontWeight.Black)
                    } }
                }
            }
        },
        tools = { m, wide ->
            ToolGrid(m, wide,
                { ToolTile(it, Icons.AutoMirrored.Rounded.Undo, "Undo", now.undos, ready = back != null && !finished) { back?.let { b -> now = b.copy(undos = now.undos - 1, swaps = now.swaps, helps = now.helps + 1); back = null; store.playEffect(FoleyEffect.SUGAR_SWAP) } } },
                { ToolTile(it, Icons.Rounded.Autorenew, "New blocks", now.swaps, ready = !finished) { back = null; now = BlockClear.swap(now); store.playEffect(FoleyEffect.SUGAR_SWAP); scope.launch { deal.snapTo(0f); deal.animateTo(1f, tween(460)) }; checkEnd() } },
                { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !finished) })
        }
    ) { wide ->
        Canvas(
            Modifier.fillMaxSize().semantics { contentDescription = "Board, ${now.board.count { it != 0 }} of 64 cells filled. Score ${now.score}. Tap a block to turn it" }
                .pointerInput(session, wide) {
                    awaitEachGesture {
                        val down = awaitFirstDown(); if (locked) return@awaitEachGesture
                        val lay = BlockLayout(Size(size.width.toFloat(), size.height.toFloat()), wide)
                        val slot = (0..2).minBy { (lay.slot(it) - down.position).getDistance() }
                        val piece = current.tray[slot]; if (piece == null || (lay.slot(slot) - down.position).getDistance() > lay.u * 1.75f) return@awaitEachGesture
                        down.consume(); held = slot; finger = down.position; aim = null; rising = false; touched = slot; store.playTap()
                        scope.launch { press.snapTo(0f); press.animateTo(1f, spring(dampingRatio = .55f, stiffness = 900f)) }
                        fun pickUp() { if (rising) return; rising = true; scope.launch { lift.snapTo(0f); lift.animateTo(1f, spring(dampingRatio = .72f, stiffness = 700f)) }; scope.launch { press.animateTo(0f, tween(160)) } }
                        val wait = scope.launch { delay(230); pickUp() }
                        val mid = centreOf(piece.shape); var moved = false; var upAt = down.uptimeMillis
                        while (true) {
                            val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            finger = ch.position; ch.consume(); upAt = ch.uptimeMillis
                            if (!moved && (finger - down.position).getDistance() > viewConfiguration.touchSlop) { moved = true; wait.cancel(); pickUp() }
                            if (!rising) { if (ch.changedToUp() || !ch.pressed) break else continue }
                            // The block floats above the finger so it is never hidden by it.
                            val corner = finger - Offset(mid.x, mid.y * 2 + 1.1f) * lay.u - lay.board
                            val c = corner.x / lay.u; val r = corner.y / lay.u
                            val near = BlockClear.places(current.board, piece.shape).minByOrNull { abs(it % N - c) + abs(it / N - r) }?.takeIf { abs(it % N - c) < .85f && abs(it / N - r) < .85f }
                            if (near != aim) { aim = near; glow = near?.let { BlockClear.wouldClear(current.board, piece, it / N, it % N) } ?: emptySet(); if (near != null) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                            if (ch.changedToUp() || !ch.pressed) break
                        }
                        wait.cancel(); scope.launch { press.animateTo(0f, spring(dampingRatio = .6f, stiffness = 700f)) }
                        val to = aim; val wasUp = rising; held = null; aim = null; glow = emptySet(); rising = false
                        if (to != null) drop(slot, to, lay)
                        else {
                            if (wasUp) { homing = slot to finger; scope.launch { home.snapTo(0f); home.animateTo(1f, spring(dampingRatio = .78f, stiffness = 480f)); homing = null } }
                            if (!moved && upAt - down.uptimeMillis < 320) turn(slot)
                        }
                    }
                }
        ) {
            val lay = BlockLayout(size, wide); val u = lay.u
            drawBoardGlass(u * .42f, Offset.Zero, Size(u * (N + .5f), u * (N + .5f)))
            // The shelf the three blocks wait on.
            val shelf = if (wide) Offset(u * (N + .72f), 0f) to Size(size.width - u * (N + .72f), size.height) else Offset(0f, u * (N + .72f)) to Size(size.width, size.height - u * (N + .72f))
            drawRoundRect(Color(0xFF2A1844).copy(alpha = .42f), shelf.first, shelf.second, CornerRadius(u * .42f))
            for (i in 0 until N * N) drawRoundRect(Color.White.copy(alpha = if ((i / N + i % N) % 2 == 0) .095f else .055f), lay.board + Offset(i % N * u + u * .035f, i / N * u + u * .035f), Size(u * .93f, u * .93f), CornerRadius(u * .18f))
            val g = grey.value
            now.board.forEachIndexed { i, v ->
                if (v != 0) {
                    val enter = if (fresh.isEmpty() && deal.value < 1f && back == null) (deal.value * 1.7f - (i / N + i % N) * .05f).coerceIn(0f, 1f) else 1f
                    val k = (if (i in fresh) .72f + .28f * settle.value else 1f) * enter
                    val dim = (g * 9f - (N - i / N)).coerceIn(0f, 1f); val col = lerp(blockColour(v), Color(0xFF8E8698), dim * .85f)
                    val lit = i in glow
                    if (k > .01f) scale(k, k, lay.cell(i)) { drawJewelBlock(lay.cell(i) - Offset(u / 2, u / 2), u, if (lit) lerp(col, Color.White, .35f) else col); if (v >= 10) drawGem(v / 10, lay.cell(i), u * .31f) }
                }
            }
            // Finished lines shrink away from the last block outwards.
            for ((i, v) in leaving) {
                val far = (abs(i % N - heart % N) + abs(i / N - heart / N)) / 14f; val t = ((sweep.value - far * .45f) / .55f).coerceIn(0f, 1f)
                val k = if (t < .25f) 1f + t * .6f else 1.15f * (1f - (t - .25f) / .75f)
                if (k > .01f) scale(k, k, lay.cell(i)) { drawJewelBlock(lay.cell(i) - Offset(u / 2, u / 2), u, lerp(blockColour(v), Color.White, (1f - t) * .6f)) }
            }
            val drag = held?.let { now.tray[it] }
            aim?.let { a -> drag?.let { p ->
                for ((y, x) in BlockClear.Shapes[p.shape]) { val o = lay.board + Offset((a % N + x) * u, (a / N + y) * u); drawRoundRect(Blocks[p.color - 1].copy(alpha = .45f), o + Offset(u * .04f, u * .04f), Size(u * .92f, u * .92f), CornerRadius(u * .18f)); drawRoundRect(Color.White.copy(alpha = .75f), o + Offset(u * .06f, u * .06f), Size(u * .88f, u * .88f), CornerRadius(u * .17f), style = Stroke(u * .045f)) }
                for (i in glow) if (now.board[i] == 0) drawRoundRect(Color.White.copy(alpha = .20f), lay.cell(i) - Offset(u * .46f, u * .46f), Size(u * .92f, u * .92f), CornerRadius(u * .18f))
            } }
            now.tray.forEachIndexed { i, p ->
                if (p == null) return@forEachIndexed
                val rest = lay.slot(i); val mid = centreOf(p.shape); val fit = BlockClear.fitsAnyTurn(now.board, p.shape)
                val come = (deal.value * 1.6f - i * .3f).coerceIn(0f, 1f).let { it * (2 - it) }
                val (from, t) = when { held == i -> finger to (if (rising) lift.value else 0f); homing?.first == i -> homing!!.second to 1f - home.value; else -> rest to 0f }
                val pressed = if (touched == i) 1f + .08f * press.value else 1f
                val k = (lay.small * come + (.97f - lay.small * come) * t) * pressed
                val up = from - Offset(0f, (mid.y + 1.1f) * u); val c = rest + (up - rest) * t + Offset(0f, (1f - come) * u * .8f)
                val w = wiggles[i].value; val angle = spins[i].value + if (w < 1f) 11f * sin(w * 3f * PI.toFloat()) * (1f - w) else 0f
                rotate(angle, c) {
                    if (t > .05f) for ((y, x) in BlockClear.Shapes[p.shape]) drawRoundRect(Color.Black.copy(alpha = .22f * t), c + (Offset(x.toFloat(), y.toFloat()) - mid) * (u * k) + Offset(0f, u * .28f * t), Size(u * k, u * k), CornerRadius(u * .2f))
                    drawPiece(p, c, u * k, if (fit || finished) 1f else .42f)
                }
            }
        }
        if (level <= 2 && !endless && held == null && now.score == 0 && now.board.all { it == 0 }) {
            Box(Modifier.fillMaxSize(), contentAlignment = if (wide) Alignment.CenterStart else Alignment.TopCenter) {
                Text("Tap to turn · Drag to place",
                    Modifier.padding(top = if (wide) 0.dp else 40.dp, start = if (wide) 12.dp else 0.dp)
                        .background(Color(0xEB231D3C), androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
        }
        SparkLayer(sparks, Modifier.fillMaxSize())
        Cheer(cheer)
    }
}

/** A quick turn that runs a touch past square and settles back. */
private val BlockTurnEasing = CubicBezierEasing(.34f, 1.45f, .64f, 1f)

/** One short climbing run of soft pops: more lines, more notes; a running combo starts higher. */
private fun TopGamesStore.playCandyPops(lines: Int, combo: Int) { playEffect(FoleyEffect.SUGAR_POP, (combo - 1).coerceIn(0, 7)); if (lines >= 2) playEffect(FoleyEffect.SUGAR_BURST); if (lines >= 3) playEffect(FoleyEffect.SUGAR_SPECIAL) }

private fun DrawScope.drawPiece(p: BlockPiece, centre: Offset, u: Float, alpha: Float = 1f) {
    val mid = centreOf(p.shape)
    BlockClear.Shapes[p.shape].forEachIndexed { i, (y, x) ->
        val o = centre + (Offset(x.toFloat(), y.toFloat()) - mid) * u
        drawJewelBlock(o, u, Blocks[p.color - 1], alpha); p.gems[i]?.let { drawGem(it, o + Offset(u / 2, u / 2), u * .31f, alpha) }
    }
}

/** 1 star, 2 diamond, 3 heart: told apart by shape, not only by colour. */
internal fun DrawScope.drawGem(kind: Int, c: Offset, r: Float, alpha: Float = 1f) {
    val p = Path()
    when (kind) {
        1 -> for (i in 0 until 10) { val a = (-90f + i * 36f) * PI.toFloat() / 180f; val d = if (i % 2 == 0) r * 1.12f else r * .55f; val q = c + Offset(cos(a) * d, sin(a) * d); if (i == 0) p.moveTo(q.x, q.y) else p.lineTo(q.x, q.y) }
        2 -> { p.moveTo(c.x, c.y - r * 1.1f); p.lineTo(c.x + r * .88f, c.y); p.lineTo(c.x, c.y + r * 1.1f); p.lineTo(c.x - r * .88f, c.y) }
        else -> { p.moveTo(c.x, c.y + r); p.cubicTo(c.x - r * 1.5f, c.y - r * .05f, c.x - r * .75f, c.y - r * 1.25f, c.x, c.y - r * .42f); p.cubicTo(c.x + r * .75f, c.y - r * 1.25f, c.x + r * 1.5f, c.y - r * .05f, c.x, c.y + r) }
    }
    p.close()
    drawPath(p, Color.Black.copy(alpha = .30f), alpha = alpha, style = Stroke(r * .34f, join = androidx.compose.ui.graphics.StrokeJoin.Round))
    drawPath(p, Gems[kind - 1], alpha = alpha); drawCircle(Color.White, r * .16f, c - Offset(r * .22f, r * .28f), alpha = alpha * .9f)
}

// ==================== HOW TO PLAY ====================

private fun ease(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

/** A 5 × 4 corner of the board, big enough to read. */
private fun DrawScope.guideBoard(filled: Map<Pair<Int, Int>, Int>, out: Float = 0f, outRow: Int = -1): Pair<Offset, Float> {
    val u = minOf(size.width / 6.4f, size.height / 6.6f); val o = Offset(size.width / 2 - u * 3f, size.height * .07f)
    drawBoardGlass(u * .35f, o - Offset(u * .2f, u * .2f), Size(u * 6.4f, u * 3.4f))
    for (r in 0..2) for (c in 0..5) {
        val at = o + Offset(c * u, r * u); drawRoundRect(Color.White.copy(alpha = .08f), at + Offset(u * .04f, u * .04f), Size(u * .92f, u * .92f), CornerRadius(u * .18f))
        filled[r to c]?.let { v -> val k = if (r == outRow) 1f - out else 1f; if (k > .01f) scale(k, k, at + Offset(u / 2, u / 2)) { drawJewelBlock(at, u, if (r == outRow && out > 0f) lerp(blockColour(v), Color.White, .4f) else blockColour(v)); if (v >= 10) drawGem(v / 10, at + Offset(u / 2, u / 2), u * .31f) } }
    }
    return o to u
}

internal val BlockClearGuide = listOf(
    GuidePage("Drag blocks onto the board", "Pick up a block and let go where it fits. Use all three to get three new ones.", 3.4f) { t, _ ->
        val k = ease(t, .5f, 1.5f); val down = t > 1.7f; val p = BlockPiece(9, 5)
        val base = mapOf((2 to 0) to 1, (2 to 1) to 1, (1 to 0) to 1); val (o, u) = guideBoard(if (down) base + listOf(1 to 3, 1 to 4, 2 to 3, 2 to 4).associateWith { 5 } else base)
        val rest = Offset(size.width * .5f, size.height * .80f); val to = o + Offset(u * 4f, u * 2f)
        drawPiece(BlockPiece(3, 3), Offset(size.width * .22f, size.height * .80f), u * .55f); drawPiece(BlockPiece(13, 7), Offset(size.width * .78f, size.height * .80f), u * .55f)
        val c = rest + (to - rest) * k; if (!down) drawPiece(p, c, u * (.55f + .45f * ease(t, .4f, .8f)))
        drawFinger(c + Offset(u * .2f, u * 1.1f), u * 1.1f, 1f - ease(t, 2f, 2.5f), pressed = t in .4f..1.75f)
    },
    GuidePage("Tap a piece to turn it", "A quick tap gives a block a quarter turn. Turn it as often as you like, then drag it on.", 3.8f) { t, _ ->
        // Lying down it fits nowhere; stood up it drops into the gap and finishes the bottom row.
        val gap = (0..2).flatMap { r -> (0..5).filter { c -> c != 4 && !(r == 0 && c == 5) && !(r == 1 && c == 0) }.map { c -> r to c } }
        val filled = gap.associateWith { (r, c) -> 1 + (r * 3 + c * 2) % 7 }
        val down = t > 2.25f; val gone = ease(t, 2.45f, 2.95f)
        val (o, u) = guideBoard(if (down) filled + listOf(0 to 4, 1 to 4, 2 to 4).associateWith { 5 } else filled, gone, 2)
        val rest = Offset(size.width * .5f, size.height * .80f); val to = o + Offset(u * 4.5f, u * 1.5f)
        drawPiece(BlockPiece(9, 2), Offset(size.width * .2f, size.height * .80f), u * .55f); drawPiece(BlockPiece(38, 6), Offset(size.width * .8f, size.height * .80f), u * .55f)
        val spin = ease(t, .55f, .95f); val k = ease(t, 1.25f, 2.15f); val c = rest + (to - rest) * k
        if (!down) rotate(-90f * (1f - spin), c) { drawPiece(BlockPiece(4, 5, mapOf(1 to 2)), c, u * (.55f + .45f * k)) }
        val tip = c + Offset(u * .2f, u * .6f) + Offset(u * 1.6f, u * 1.4f) * (1f - ease(t, 0f, .4f))
        drawFinger(tip, u * 1.1f, 1f - ease(t, 2.3f, 2.7f), pressed = t in .4f..0.55f || t in 1.15f..2.2f)
    },
    GuidePage("Fill a line to clear it", "A full row or a full column disappears and makes room. Two lines at once score much more.", 3.2f) { t, _ ->
        val lie = ease(t, .4f, 1.2f); val gone = ease(t, 1.5f, 2.0f); val row = (0..3).associate { (1 to it) to (if (it < 2) 4 else 2) }
        val (o, u) = guideBoard(row + mapOf((2 to 0) to 6, (2 to 1) to 6, (2 to 5) to 3) + if (lie >= 1f) mapOf((1 to 4) to 1, (1 to 5) to 1) else emptyMap(), gone, 1)
        val to = o + Offset(u * 5f, u * 1.5f); val from = Offset(size.width * .5f, size.height * .80f); if (lie < 1f) drawPiece(BlockPiece(1, 1), from + (to - from) * lie, u * (.6f + .4f * lie))
    },
    GuidePage("Collect the gems", "Clear a line with a gem in it to collect it. The card at the top shows how many you need.", 3.2f) { t, _ ->
        val gone = ease(t, 1.0f, 1.5f); val (o, u) = guideBoard((0..5).associate { (1 to it) to (if (it % 2 == 0) 15 + (if (it == 2) 10 else 0) else 4) } + mapOf((2 to 2) to 3, (2 to 3) to 3), gone, 1)
        for ((i, c) in listOf(0, 2, 4).withIndex()) { val k = ease(t, 1.1f + i * .12f, 1.8f + i * .12f); if (k > 0f) { val a = o + Offset((c + .5f) * u, 1.5f * u); val b = Offset(size.width * (.38f + .12f * i), size.height * .80f); drawGem(if (c == 2) 2 else 1, a + (b - a) * k - Offset(0f, sin(k * PI.toFloat()) * u), u * .42f) } }
    },
    GuidePage("Never stuck by bad luck", "Three new blocks can always all be placed. If you run out of room, use Undo or New blocks.", 3f) { t, _ ->
        val u = minOf(size.width, size.height) / 6f; val turn = (t / 3f * 3).toInt(); val k = ease(t % 1f, 0f, .35f)
        val sets = listOf(listOf(10, 14, 3), listOf(9, 5, 33), listOf(17, 1, 30))
        sets[turn.coerceIn(0, 2)].forEachIndexed { i, s -> drawPiece(BlockPiece(s, 1 + (turn * 3 + i * 2) % 7), Offset(size.width * (.2f + .3f * i), size.height * .5f + (1 - k) * u * .6f), u * .82f, k) }
    }
)
