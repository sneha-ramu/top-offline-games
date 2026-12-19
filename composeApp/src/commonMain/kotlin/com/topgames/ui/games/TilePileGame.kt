package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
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
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** Colours of the twelve carved signs. */
internal val TilePileInks = listOf(Color(0xFFF08A24), Color(0xFF3D6FD6), Color(0xFF3E9F4A), Color(0xFFE2559A), Color(0xFF1C9AA0), Color(0xFF2B86C9),
    Color(0xFF7B55C7), Color(0xFFE0A800), Color(0xFFC07A12), Color(0xFFD33F3F), Color(0xFF5AA9E6), Color(0xFFE0446A))
internal val TilePileSigns = listOf("sun", "moon", "leaf", "blossom", "fish", "wave", "peak", "star", "bell", "lantern", "cloud", "heart")

private const val PILE_TH = .46f
private const val PILE_HALF = .47f

/** The camera: turn around the pile, tilt, and scale to fit. */
private class PileCam(var yaw: Float, var pitch: Float, var cx: Float, var cy: Float, var s: Float) {
    fun x(wx: Float, wy: Float) = cx + (wx * cos(yaw) - wy * sin(yaw)) * s
    fun y(wx: Float, wy: Float, wz: Float) = cy + (wx * sin(yaw) + wy * cos(yaw)) * s * sin(pitch) - wz * s * cos(pitch)
    fun at(wx: Float, wy: Float, wz: Float) = Offset(x(wx, wy), y(wx, wy, wz))
    fun depth(wx: Float, wy: Float, wz: Float) = (wx * sin(yaw) + wy * cos(yaw)) * cos(pitch) + wz * sin(pitch)
}

private class PileView {
    var now = 0f; var yaw = -.5f; var pitch = .98f; var spin = 0f; var turnTo: Float? = null
    val appear = HashMap<Int, Float>()
    val rackX = HashMap<Int, Float>()
    val arriving = HashMap<Int, Pair<Float, Offset>>()
    val clearing = HashMap<Int, Float>()
    var hintId = -1; var shake = 0f; var lastCam: PileCam? = null
    val dust = Motes(120)
}

@Composable
internal fun TilePileGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { TilePileBoard(game, state, store, endless) }
}

@Composable
private fun TilePileBoard(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val best = remember(session) { store.statsFor(game).bestScore }
    val saved = rememberSavedGame<TilePileState>(store, game.id, session) { it.isUsable && it.endless == endless && (endless || it.level == level) }
    var st by remember(session) { mutableStateOf(saved ?: TilePile.new(level, endless, Random.nextInt(1, 1_000_000))) }
    val rack = remember(session) { mutableStateListOf<PileTile>().also { it.addAll(st.tray) } }
    val view = remember(session) { PileView() }; val sparks = remember(session) { Sparks() }
    var frame by remember { mutableLongStateOf(0L) }
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val dark = Look.dark
    var finished by remember(session) { mutableStateOf(false) }; var busy by remember(session) { mutableIntStateOf(0) }; var cheer by remember(session) { mutableStateOf<String?>(null) }; var touched by remember(session) { mutableStateOf(false) }
    var board by remember { mutableStateOf(Size.Zero) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { st }
    fun shout(s: String) { scope.launch { cheer = s; delay(1200); if (cheer == s) cheer = null } }
    fun dropIn(s: TilePileState) { val r = Random(s.seed); for (t in s.tiles) view.appear[t.id] = view.now + .15f + t.z * .16f + r.nextFloat() * .25f }
    LaunchedEffect(session) { dropIn(st); var last = withFrameNanos { it }
        while (true) withFrameNanos { time -> val dt = ((time - last) / 1e9f).coerceIn(0f, .05f); last = time; view.now += dt; view.dust.step(dt); view.shake = max(0f, view.shake - dt * 3f)
            view.turnTo?.let { target -> view.yaw += (target - view.yaw) * min(1f, dt * 9f); if (abs(target - view.yaw) < .002f) { view.yaw = target; view.turnTo = null } }
            if (view.turnTo == null && abs(view.spin) > .01f) { view.yaw += view.spin * dt; view.spin *= (1f - min(1f, dt * 4f)) }
            frame = time } }

    fun checkEnd() {
        if (finished) return
        if (TilePile.won(st) && rack.isEmpty()) {
            if (endless) { val next = TilePile.nextPile(st); store.updateVaultBestScore(game, next.piles); shout("Pile cleared! Here comes the next"); store.playEffect(FoleyEffect.SUGAR_WIN); scope.launch { delay(1500); st = next; rack.clear(); view.rackX.clear(); dropIn(next) } }
            else { finished = true; store.playEffect(FoleyEffect.SUGAR_WIN); val stars = TilePile.stars(st); shout(if (stars == 3) "Perfect pile!" else "Pile cleared!"); scope.launch { delay(1400); store.recordVaultWin(game, 200 + st.score, "Pile cleared!", stars) } }
        } else if (TilePile.lost(st)) { finished = true; view.shake = 1f; store.playClip("arcade_bump.wav", -4, .5f); shout("The tray is full")
            scope.launch { delay(1500); if (endless) { val n = st.piles; store.updateVaultBestScore(game, n); store.recordVaultLoss(game, if (n > best && best > 0) "A new best!" else "The tray is full", "You cleared $n " + (if (n == 1) "pile" else "piles") + "." + if (best > n) " Your best is $best." else "") }
                else store.recordVaultLoss(game, "The tray is full", "Seven tiles and no three alike. Pick tiles that finish a set first.") } }
    }

    fun tapTile(id: Int, from: Offset) {
        if (finished) return
        val t = st.tiles.firstOrNull { it.id == id } ?: return
        if (!TilePile.free(st.tiles, t)) { view.shake = .35f; store.playClip("jade_clack_2.wav", -6, .25f); return }
        val hit = TilePile.take(st, id) ?: return
        st = hit.state; view.hintId = -1; touched = true
        rack.add(hit.slot.coerceAtMost(rack.size), hit.tile); view.arriving[id] = view.now to from
        store.playClip("jade_clack_${1 + Random.nextInt(2)}.wav", rack.count { it.kind == t.kind } * 2, .6f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        busy++
        scope.launch {
            delay(300); store.playClip("tile_set.wav", 0, .25f)
            if (hit.trio.isNotEmpty()) { for (x in hit.trio) view.clearing[x.id] = view.now; delay(130); store.playClip("jade_trio.wav", min(6, st.cleared / 9), .6f); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                delay(300); val cam = view.lastCam
                for (x in hit.trio) { rack.removeAll { it.id == x.id }; view.clearing.remove(x.id) }
                val c = Offset(board.width / 2, board.height * .9f); sparks.burst(c, TilePileInks[t.kind], board.width * .05f, 16, 1.3f); sparks.say("+${hit.points}", c - Offset(0f, board.height * .08f), Color(0xFFFFE27A))
                if (st.cleared % 9 == 0 && st.tiles.isNotEmpty()) shout(listOf("Lovely!", "Nice set!", "Keep going!")[Random.nextInt(3)])
                }
            busy--; checkEnd()
        }
    }

    ArcadeTable(tall = .62f..0.8f, wide = .62f..1.0f,
        top = { m, _ -> GoalCard(m, if (endless) "Pile ${st.piles + 1}  ·  Best ${max(best, st.piles)}" else "Level $level  ·  ${st.score} points", "${st.tiles.size} " + (if (st.tiles.size == 1) "tile" else "tiles") + (if (androidx.compose.ui.platform.LocalDensity.current.fontScale >= 1.25f) " left" else " on the pile"), 1f - (st.tiles.size + rack.size).toFloat() / st.total, "${rack.size}/7", "tray", low = rack.size >= 5) },
        tools = { m, wide -> ToolGrid(m, wide,
            { ToolTile(it, Icons.AutoMirrored.Rounded.Undo, "Undo", left = st.undos, ready = !finished && busy == 0 && st.undos > 0 && st.past.isNotEmpty()) { TilePile.undo(st)?.let { n -> val back = st.past.last(); rack.removeAll { it.id == back }; view.arriving.remove(back); view.appear[back] = view.now; st = n; store.playClip("tile_lift.wav", -3, .4f) } } },
            { ToolTile(it, Icons.Rounded.Lightbulb, "Hint", left = st.hints, ready = !finished && busy == 0 && st.hints > 0) { TilePile.hint(st)?.let { id -> view.hintId = id; st = st.copy(hints = st.hints - 1, helps = st.helps + 1); store.playClip("bead_note.wav", 4, .4f)
                } } },
            { ToolTile(it, Icons.Rounded.Shuffle, if (androidx.compose.ui.platform.LocalDensity.current.fontScale >= 1.25f) "Mix" else "Shuffle", left = st.shuffles, ready = !finished && busy == 0 && st.shuffles > 0) { TilePile.shuffle(st, Random.nextInt())?.let { n -> st = n; view.hintId = -1; store.playClip("paper_swipe_brush.wav", 0, .4f); for (t in n.tiles) view.appear[t.id] = view.now + Random.nextFloat() * .2f - .25f } } },
            { ToolTile(it, Icons.Rounded.Autorenew, "Turn", ready = !finished) { view.turnTo = (view.turnTo ?: view.yaw) + PI.toFloat() / 2; store.playClip("board_slide.wav", 2, .3f) } },
            { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !finished) }) }
    ) { _ ->
        val box = RoundedCornerShape(28.dp)
        Box(Modifier.fillMaxSize().clip(box).border(3.dp, Look.Cream, box)
            .semantics { contentDescription = "A pile of ${st.tiles.size} carved tiles and a tray holding ${rack.size} of 7. Tap a free tile to move it to the tray; three alike clear. Drag to turn the pile" }
            .pointerInput(session) { awaitEachGesture {
                val d = awaitFirstDown(); var moved = 0f; var last = d.position; var vel = 0f; view.spin = 0f
                while (true) { val e = awaitPointerEvent(); val ch = e.changes.firstOrNull() ?: break; if (!ch.pressed) break; val dv = ch.position - last; last = ch.position; moved += abs(dv.x) + abs(dv.y)
                    if (moved > 12.dp.toPx()) { view.turnTo = null; val k = dv.x / size.width * PI.toFloat() * 1.3f; view.yaw += k; vel = k * 60f; view.pitch = (view.pitch + dv.y / size.height * .9f).coerceIn(.72f, 1.22f); touched = true }
                    ch.consume() }
                if (moved > 12.dp.toPx()) { view.spin = vel.coerceIn(-6f, 6f); return@awaitEachGesture }
                val cam = view.lastCam ?: return@awaitEachGesture
                pileHit(st.tiles, cam, d.position)?.let { (id, at) -> tapTile(id, at) }
            } }
        ) {
            Canvas(Modifier.fillMaxSize()) { board = size; frame; view.lastCam = drawPileScene(st, rack, view, dark) }
            SparkLayer(sparks, Modifier.fillMaxSize())
            LevelGoalRibbon(if (endless) "Pile ${st.piles + 1}: clear every tile" else "Tap free tiles. Three alike clear away", "$level/$endless/${st.piles}", gone = touched, icon = Icons.Rounded.ViewInAr)
            Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
        }
    }
}

// ==================== 3D ====================

private fun tileWorld(t: PileTile) = Triple(t.gx * .5f, t.gy * .5f, t.z * PILE_TH)

/** The eight corners of a tile on screen. */
private fun pileCorners(t: PileTile, cam: PileCam, lift: Float = 0f): List<Offset> { val (x, y, z) = tileWorld(t); val out = ArrayList<Offset>(8)
    for (h in listOf(z + lift, z + lift + PILE_TH)) for ((dx, dy) in listOf(-1f to -1f, 1f to -1f, 1f to 1f, -1f to 1f)) out += cam.at(x + dx * PILE_HALF, y + dy * PILE_HALF, h); return out }

private fun hull(p: List<Offset>): List<Offset> { val s = p.sortedWith(compareBy({ it.x }, { it.y })); if (s.size < 3) return s
    fun cross(o: Offset, a: Offset, b: Offset) = (a.x - o.x) * (b.y - o.y) - (a.y - o.y) * (b.x - o.x)
    val lo = ArrayList<Offset>(); for (q in s) { while (lo.size >= 2 && cross(lo[lo.size - 2], lo.last(), q) <= 0) lo.removeAt(lo.size - 1); lo += q }
    val up = ArrayList<Offset>(); for (q in s.asReversed()) { while (up.size >= 2 && cross(up[up.size - 2], up.last(), q) <= 0) up.removeAt(up.size - 1); up += q }
    return lo.dropLast(1) + up.dropLast(1) }

private fun insideHull(h: List<Offset>, p: Offset): Boolean { if (h.size < 3) return false; for (i in h.indices) { val a = h[i]; val b = h[(i + 1) % h.size]; if ((b.x - a.x) * (p.y - a.y) - (b.y - a.y) * (p.x - a.x) < 0) return false }; return true }

/** The tile under a finger: the nearest one to the eye whose outline holds the point. */
private fun pileHit(tiles: List<PileTile>, cam: PileCam, p: Offset): Pair<Int, Offset>? {
    val order = tiles.sortedByDescending { val (x, y, z) = tileWorld(it); cam.depth(x, y, z + PILE_TH / 2) }
    for (t in order) { val c = pileCorners(t, cam); if (insideHull(hull(c), p)) { val (x, y, z) = tileWorld(t); return t.id to cam.at(x, y, z + PILE_TH) } }
    return null
}

private fun DrawScope.drawPileScene(st: TilePileState, rack: List<PileTile>, v: PileView, dark: Boolean): PileCam {
    val w = size.width; val h = size.height; val trayH = min(h * .2f, w * .2f)
    // Fit the pile in the space above the tray, for any turn.
    var reach = 1.5f; var top = 0; for (t in st.tiles) { val (x, y, _) = tileWorld(t); reach = max(reach, sqrt(x * x + y * y) + .75f); top = max(top, t.z) }
    val room = h - trayH - h * .1f
    val s = min(w * .92f / (2 * reach), room / (2 * reach * sin(v.pitch) + (top + 1) * PILE_TH * cos(v.pitch) + 1f)).coerceAtMost(w * .17f)
    val sh = if (v.shake > 0f) sin(v.now * 50f) * v.shake * s * .06f else 0f
    val cam = PileCam(v.yaw, v.pitch, w / 2 + sh, h * .06f + room / 2 + (top + 1) * PILE_TH * cos(v.pitch) * s * .5f + h * .03f, s)
    drawPileGarden(cam, reach, dark, v.now)
    // Tiles far to near.
    val shown = st.tiles.filter { v.appear[it.id]?.let { a -> v.now >= a - .5f } ?: true }
    val sorted = shown.sortedBy { val (x, y, z) = tileWorld(it); cam.depth(x, y, z + PILE_TH / 2) }
    for (t in sorted) { val a = v.appear[t.id]; val k = if (a == null) 1f else ((v.now - a + .5f) / .5f).coerceIn(0f, 1f); val fall = (1f - k).let { it * it } * 4f
        val bounce = if (k >= 1f && a != null && v.now - a < .25f) sin((v.now - a) / .25f * PI.toFloat()) * .06f else 0f
        drawPileTile(t, cam, fall + bounce, TilePile.free(st.tiles, t), t.id == v.hintId, v.now, dark, if (k < 1f) k else 1f) }
    drawPileTray(rack, v, cam, w, h, trayH, dark)
    v.dust.each { m -> drawCircle(m.color, m.r, Offset(m.x, m.y), alpha = 1f - m.k) }
    return cam
}

/** A raked-sand garden: rings around the pile that turn with it, a stone or two and a lantern's glow at night. */
private fun DrawScope.drawPileGarden(cam: PileCam, reach: Float, dark: Boolean, t: Float) {
    val w = size.width; val h = size.height
    drawRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF232A3A), Color(0xFF2E3446), Color(0xFF3A3A48)) else listOf(Color(0xFFF4ECD8), Color(0xFFEADDC2), Color(0xFFDCCBA8))))
    // Rake lines: rings in the sand, drawn on the ground plane.
    for (k in 1..9) { val r = reach * .35f + k * .55f; val p = Path(); for (i in 0..48) { val a = i / 48f * 2 * PI.toFloat(); val q = cam.at(cos(a) * r, sin(a) * r, -.02f); if (i == 0) p.moveTo(q.x, q.y) else p.lineTo(q.x, q.y) }
        drawPath(p, if (dark) Color(0xFF4A5068) else Color(0xFFC9B48A), style = Stroke(cam.s * .05f), alpha = (1f - k / 10f) * .8f); drawPath(p, Color.White, style = Stroke(cam.s * .02f), alpha = if (dark) .06f else .35f) }
    // Two garden stones that turn with the pile.
    for ((i, at) in listOf(reach + 1.3f to .6f, reach + 1.6f to 3.6f).withIndex()) { val q = cam.at(cos(at.second) * at.first, sin(at.second) * at.first, 0f); val r = cam.s * (.55f + i * .2f)
        drawOval(Color.Black.copy(alpha = .2f), Offset(q.x - r * 1.1f, q.y - r * .15f), Size(r * 2.2f, r * .7f))
        drawOval(Brush.verticalGradient(if (dark) listOf(Color(0xFF6A7088), Color(0xFF3A3F52)) else listOf(Color(0xFFA8A4A0), Color(0xFF6E6A66)), q.y - r, q.y + r * .3f), Offset(q.x - r, q.y - r * .9f), Size(r * 2f, r * 1.2f))
        drawOval(Color(0xFF7FA35A).copy(alpha = .7f), Offset(q.x - r * .6f, q.y - r * .95f), Size(r * 1.1f, r * .35f)) }
    // The stone base the pile stands on.
    val bp = Path(); for (i in 0..48) { val a = i / 48f * 2 * PI.toFloat(); val q = cam.at(cos(a) * (reach - .2f), sin(a) * (reach - .2f), -.08f); if (i == 0) bp.moveTo(q.x, q.y) else bp.lineTo(q.x, q.y) }; bp.close()
    drawPath(bp, Color.Black.copy(alpha = .18f))
    if (dark) { val g = Offset(w * .85f, h * .12f); drawCircle(SafeBrush.radialGradient(listOf(Color(0x66FFC46A), Color.Transparent), g, w * .5f), w * .5f, g); drawRoundRect(Color(0xFFE5533D), g - Offset(w * .03f, w * .05f), Size(w * .06f, w * .09f), CornerRadius(w * .02f)); drawCircle(Color(0xFFFFE8A0), w * .015f, g) }
    else for (i in 0 until 5) { val p = Offset(w * (.05f + .9f * scatter(i, 81)), h * (.03f + .08f * scatter(i, 82))); rotate(40f + i * 30f + sin(t + i) * 8f, p) { drawOval(Color(0xFF8DBE6A).copy(alpha = .8f), p - Offset(w * .03f, w * .01f), Size(w * .06f, w * .02f)) } }
    drawRect(SafeBrush.radialGradient(listOf(Color.Transparent, Color.Black.copy(alpha = if (dark) .4f else .14f)), Offset(w / 2, h * .45f), max(w, h) * .75f))
}

/** One thick tile: a jade back under an ivory face, the sign carved on top. Covered tiles sit in shade. */
private fun DrawScope.drawPileTile(t: PileTile, cam: PileCam, lift: Float, free: Boolean, hinted: Boolean, now: Float, dark: Boolean, alpha: Float) {
    val c = pileCorners(t, cam, lift); val bot = c.subList(0, 4); val topQ = c.subList(4, 8)
    val (x, y, z) = tileWorld(t); val mid = (z + lift) + PILE_TH * .42f
    val midQ = listOf(-1f to -1f, 1f to -1f, 1f to 1f, -1f to 1f).map { (dx, dy) -> cam.at(x + dx * PILE_HALF, y + dy * PILE_HALF, mid) }
    val ivory = if (dark) Color(0xFFE8E0CC) else Color(0xFFFFF8E6); val jade = Color(0xFF1F8A6A)
    val shade = if (free) 0f else .22f
    drawPath(Path().apply { val q = hull(c); q.forEachIndexed { i, p -> if (i == 0) moveTo(p.x + cam.s * .06f, p.y + cam.s * .1f) else lineTo(p.x + cam.s * .06f, p.y + cam.s * .1f) }; close() }, Color.Black, alpha = .18f * alpha)
    // Side faces that look toward us.
    for (i in 0 until 4) { val j = (i + 1) % 4; val nx = listOf(0f, 1f, 0f, -1f)[i]; val ny = listOf(-1f, 0f, 1f, 0f)[i]
        val facing = nx * sin(cam.yaw) + ny * cos(cam.yaw); if (facing <= 0.001f) continue
        val light = .75f + .25f * (nx * cos(cam.yaw) - ny * sin(cam.yaw)).coerceIn(-1f, 1f)
        val low = Path().apply { moveTo(bot[i].x, bot[i].y); lineTo(bot[j].x, bot[j].y); lineTo(midQ[j].x, midQ[j].y); lineTo(midQ[i].x, midQ[i].y); close() }
        val high = Path().apply { moveTo(midQ[i].x, midQ[i].y); lineTo(midQ[j].x, midQ[j].y); lineTo(topQ[j].x, topQ[j].y); lineTo(topQ[i].x, topQ[i].y); close() }
        drawPath(low, lerp(lerp(jade, Color.Black, 1f - light), Color.Black, shade), alpha = alpha); drawPath(high, lerp(lerp(ivory, Color(0xFF9A8E74), (1f - light) * 1.6f), Color.Black, shade), alpha = alpha)
        drawLine(Color.White.copy(alpha = .25f * alpha), midQ[i], midQ[j], cam.s * .015f) }
    // The face.
    val face = Path().apply { topQ.forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }; close() }
    val fc = (topQ[0] + topQ[2]) / 2f
    drawPath(face, Brush.linearGradient(listOf(lerp(Color.White, ivory, .4f), ivory, lerp(ivory, Color(0xFFD8CBA8), .5f)), topQ[0], topQ[2]), alpha = alpha)
    drawPath(face, lerp(ivory, Color(0xFF8A7A5A), .5f), style = Stroke(cam.s * .025f, join = StrokeJoin.Round), alpha = alpha)
    withTransform({ translate(fc.x, fc.y); scale(1f, sin(cam.pitch), Offset.Zero); rotate(cam.yaw * 180f / PI.toFloat(), Offset.Zero) }) { drawPileSign(t.kind, cam.s * .34f, alpha) }
    if (shade > 0f) drawPath(face, Color(0xFF2A2A3A), alpha = shade * alpha)
    if (hinted) { val k = .5f + .5f * sin(now * 7f); drawPath(face, Color(0xFFFFD54A), style = Stroke(cam.s * (.06f + .04f * k), join = StrokeJoin.Round)); drawPath(face, Color(0xFFFFE27A), alpha = .18f * k) }
}

/** The twelve carved signs, centred on 0,0 and [r] across. */
internal fun DrawScope.drawPileSign(kind: Int, r: Float, alpha: Float = 1f) {
    val col = TilePileInks[kind % TilePileInks.size]; val deep = lerp(col, Color.Black, .35f); val o = Offset.Zero
    fun star(n: Int, ro: Float, ri: Float, rot: Float = -PI.toFloat() / 2) = Path().apply { for (i in 0 until n * 2) { val a = rot + i * PI.toFloat() / n; val rr = if (i % 2 == 0) ro else ri; if (i == 0) moveTo(cos(a) * rr, sin(a) * rr) else lineTo(cos(a) * rr, sin(a) * rr) }; close() }
    when (kind % 12) {
        0 -> { drawPath(star(10, r, r * .7f), col, alpha = alpha); drawCircle(lerp(col, Color(0xFFFFE08A), .5f), r * .55f, o, alpha = alpha); drawCircle(deep, r * .55f, o, style = Stroke(r * .08f), alpha = alpha) }
        1 -> { val p = Path().apply { addOval(androidx.compose.ui.geometry.Rect(-r * .8f, -r * .8f, r * .8f, r * .8f)) }; val cut = Path().apply { addOval(androidx.compose.ui.geometry.Rect(-r * .45f, -r * 1f, r * 1.05f, r * .55f)) }
            drawPath(Path.combine(PathOperation.Difference, p, cut), col, alpha = alpha); drawCircle(deep, r * .08f, Offset(r * .35f, r * .45f), alpha = alpha) }
        2 -> { val p = Path().apply { moveTo(0f, -r * .95f); cubicTo(r * .9f, -r * .5f, r * .7f, r * .5f, 0f, r * .9f); cubicTo(-r * .7f, r * .5f, -r * .9f, -r * .5f, 0f, -r * .95f); close() }; drawPath(p, col, alpha = alpha); drawLine(deep, Offset(0f, -r * .8f), Offset(0f, r * .85f), r * .08f, alpha = alpha); for (k in -1..1) drawLine(deep, Offset(0f, k * r * .3f), Offset(r * .35f, k * r * .3f - r * .2f), r * .06f, alpha = alpha) }
        3 -> { for (k in 0 until 5) { val a = k * 2 * PI.toFloat() / 5 - PI.toFloat() / 2; drawCircle(col, r * .38f, Offset(cos(a) * r * .5f, sin(a) * r * .5f), alpha = alpha) }; drawCircle(Color(0xFFFFD54A), r * .3f, o, alpha = alpha); drawCircle(deep, r * .3f, o, style = Stroke(r * .06f), alpha = alpha) }
        4 -> { val p = Path().apply { moveTo(-r * .7f, 0f); quadraticTo(-r * .1f, -r * .75f, r * .55f, 0f); quadraticTo(-r * .1f, r * .75f, -r * .7f, 0f); close(); moveTo(r * .4f, 0f); lineTo(r * .95f, -r * .45f); lineTo(r * .95f, r * .45f); close() }; drawPath(p, col, alpha = alpha); drawCircle(Color.White, r * .12f, Offset(-r * .35f, -r * .1f), alpha = alpha); drawCircle(deep, r * .06f, Offset(-r * .35f, -r * .1f), alpha = alpha) }
        5 -> for (k in 0..2) { val y = (k - 1) * r * .5f; val p = Path().apply { moveTo(-r * .9f, y); cubicTo(-r * .45f, y - r * .4f, -r * .15f, y + r * .3f, 0f, y); cubicTo(r * .15f, y - r * .3f, r * .45f, y + r * .4f, r * .9f, y) }; drawPath(p, col, style = Stroke(r * .2f, cap = StrokeCap.Round), alpha = alpha) }
        6 -> { val p = Path().apply { moveTo(-r * .95f, r * .7f); lineTo(-r * .2f, -r * .75f); lineTo(r * .2f, -r * .1f); lineTo(r * .45f, -r * .45f); lineTo(r * .95f, r * .7f); close() }; drawPath(p, col, alpha = alpha); drawPath(Path().apply { moveTo(-r * .2f, -r * .75f); lineTo(-r * .45f, -r * .25f); lineTo(-r * .2f, -r * .35f); lineTo(0f, -r * .3f); close() }, Color.White, alpha = alpha) }
        7 -> { drawPath(star(5, r, r * .42f), col, alpha = alpha); drawPath(star(5, r, r * .42f), deep, style = Stroke(r * .08f, join = StrokeJoin.Round), alpha = alpha) }
        8 -> { val p = Path().apply { moveTo(-r * .75f, r * .5f); cubicTo(-r * .6f, r * .2f, -r * .6f, -r * .8f, 0f, -r * .8f); cubicTo(r * .6f, -r * .8f, r * .6f, r * .2f, r * .75f, r * .5f); close() }; drawPath(p, col, alpha = alpha); drawCircle(deep, r * .18f, Offset(0f, r * .62f), alpha = alpha); drawLine(Color.White.copy(alpha = .6f), Offset(-r * .3f, -r * .45f), Offset(-r * .4f, r * .2f), r * .08f, StrokeCap.Round, alpha = alpha) }
        9 -> { drawRoundRect(col, Offset(-r * .55f, -r * .65f), Size(r * 1.1f, r * 1.3f), CornerRadius(r * .5f), alpha = alpha); drawRect(deep, Offset(-r * .35f, -r * .85f), Size(r * .7f, r * .2f), alpha = alpha); drawRect(deep, Offset(-r * .35f, r * .65f), Size(r * .7f, r * .2f), alpha = alpha); for (k in -1..1) drawLine(deep, Offset(k * r * .25f, -r * .6f), Offset(k * r * .25f, r * .6f), r * .05f, alpha = alpha) }
        10 -> { for ((dx, dy, rr) in listOf(Triple(-.4f, .15f, .38f), Triple(0f, -.15f, .5f), Triple(.42f, .12f, .38f))) drawCircle(col, r * rr, Offset(dx * r, dy * r), alpha = alpha); drawRoundRect(col, Offset(-r * .78f, r * .05f), Size(r * 1.56f, r * .45f), CornerRadius(r * .22f), alpha = alpha) }
        else -> { val p = Path().apply { moveTo(0f, r * .85f); cubicTo(-r * 1.2f, -r * .1f, -r * .55f, -r * 1.05f, 0f, -r * .4f); cubicTo(r * .55f, -r * 1.05f, r * 1.2f, -r * .1f, 0f, r * .85f); close() }; drawPath(p, col, alpha = alpha); drawCircle(Color.White.copy(alpha = .6f), r * .12f, Offset(-r * .35f, -r * .35f), alpha = alpha) }
    }
}

/** The tray: a wooden rack with seven seats; tiles fly in, slide to their seat and three alike pop away. */
private fun DrawScope.drawPileTray(rack: List<PileTile>, v: PileView, cam: PileCam, w: Float, h: Float, trayH: Float, dark: Boolean) {
    val pad = w * .04f; val top = h - trayH - pad * .4f; val area = androidx.compose.ui.geometry.Rect(pad, top, w - pad, h - pad * .6f)
    drawRoundRect(Color.Black.copy(alpha = .25f), Offset(area.left + 4f, area.top + 8f), area.size, CornerRadius(trayH * .22f))
    drawWood(Offset(area.left, area.top), area.size, trayH * .22f, MatchWood.Walnut, 17)
    val slotW = (area.width - pad) / TilePile.TRAY; val tileW = slotW * .86f; val tileH = min(tileW * 1.2f, area.height * .78f)
    fun slotX(i: Int) = area.left + pad / 2 + slotW * (i + .5f)
    val cy = area.top + area.height / 2
    for (i in 0 until TilePile.TRAY) drawRoundRect(Color.Black.copy(alpha = .28f), Offset(slotX(i) - tileW / 2, cy - tileH / 2), Size(tileW, tileH), CornerRadius(tileW * .16f))
    if (rack.size >= 5) drawRoundRect(Color(0xFFE5533D), Offset(area.left, area.top), area.size, CornerRadius(trayH * .22f), style = Stroke(trayH * .04f), alpha = .4f + .3f * sin(v.now * 8f))
    for ((i, t) in rack.withIndex()) {
        val target = slotX(i); val cur = v.rackX[t.id] ?: target; val nx = cur + (target - cur) * .25f; v.rackX[t.id] = nx
        var p = Offset(nx, cy); var scale = 1f
        v.arriving[t.id]?.let { (start, from) -> val k = ((v.now - start) / .3f).coerceIn(0f, 1f); if (k >= 1f) v.arriving.remove(t.id) else { val e = matchEase(k, 0f, 1f); p = matchMix(from, Offset(target, cy), e) - Offset(0f, sin(k * PI.toFloat()) * trayH * .9f); scale = 1.15f - .15f * e; v.rackX[t.id] = target } }
        var alpha = 1f
        v.clearing[t.id]?.let { start -> val k = ((v.now - start) / .42f).coerceIn(0f, 1f); scale *= 1f + .25f * sin(k * PI.toFloat()) - .9f * matchEase(k, .55f, 1f); alpha = 1f - matchEase(k, .7f, 1f); p -= Offset(0f, tileH * .25f * sin(k * PI.toFloat())) }
        scale(scale, scale, p) { drawPileTrayTile(t, p, tileW, tileH, dark, alpha) }
    }
}

private fun DrawScope.drawPileTrayTile(t: PileTile, c: Offset, tw: Float, th: Float, dark: Boolean, alpha: Float) {
    val ivory = if (dark) Color(0xFFE8E0CC) else Color(0xFFFFF8E6)
    drawRoundRect(Color(0xFF1F8A6A), Offset(c.x - tw / 2, c.y - th / 2 + th * .1f), Size(tw, th), CornerRadius(tw * .16f), alpha = alpha)
    drawRoundRect(Brush.verticalGradient(listOf(Color.White, ivory, lerp(ivory, Color(0xFFD8CBA8), .5f)), c.y - th / 2, c.y + th / 2), Offset(c.x - tw / 2, c.y - th / 2), Size(tw, th * .94f), CornerRadius(tw * .16f), alpha = alpha)
    drawRoundRect(lerp(ivory, Color(0xFF8A7A5A), .5f), Offset(c.x - tw / 2, c.y - th / 2), Size(tw, th * .94f), CornerRadius(tw * .16f), style = Stroke(tw * .03f), alpha = alpha)
    translate(c.x, c.y - th * .03f) { drawPileSign(t.kind, tw * .36f, alpha) }
}

// ==================== COVER AND GUIDE ====================

private fun demoPile(): List<PileTile> = listOf(PileTile(0, -2, 0, 0, 0), PileTile(1, 0, 0, 0, 3), PileTile(2, 2, 0, 0, 7), PileTile(3, -2, 2, 0, 3), PileTile(4, 0, 2, 0, 0), PileTile(5, 2, 2, 0, 7),
    PileTile(6, -2, -2, 0, 11), PileTile(7, 0, -2, 0, 0), PileTile(8, 2, -2, 0, 7), PileTile(9, -1, -1, 1, 3), PileTile(10, 1, -1, 1, 11), PileTile(11, -1, 1, 1, 0), PileTile(12, 1, 1, 1, 11), PileTile(13, 0, 0, 2, 3))

private fun DrawScope.drawDemoPile(tiles: List<PileTile>, yaw: Float, cx: Float, cy: Float, s: Float, hint: Int = -1, t: Float = 0f, garden: Boolean = true): PileCam {
    val cam = PileCam(yaw, .98f, cx, cy, s); if (garden) drawPileGarden(cam, 2.2f, Look.dark, t)
    for (x in tiles.sortedBy { val (a, b, c) = tileWorld(it); cam.depth(a, b, c + PILE_TH / 2) }) drawPileTile(x, cam, 0f, TilePile.free(tiles, x), x.id == hint, t, Look.dark, 1f); return cam
}

internal val TilePileCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    drawDemoPile(demoPile(), -.55f, size.width / 2, size.height * .56f, min(size.width, size.height) * .14f, garden = true)
}

internal val TilePileGuide = arcadeGuide(
    GuidePage("Tap a free tile", "A tile is free when nothing lies on it. Tap it to send it to the tray.", 3f) { t, _ ->
        val tiles = demoPile().let { if (t > 1.2f) it.filter { x -> x.id != 13 } else it }; val cam = drawDemoPile(tiles, -.55f + t * .05f, size.width / 2, size.height * .45f, min(size.width, size.height) * .13f, t = t)
        if (t < 1.2f) drawFinger(cam.at(0f, 0f, 3 * PILE_TH), size.width * .16f, 1f, t > .8f)
    },
    GuidePage("Three alike clear", "Three of the same sign in the tray vanish. Keep the tray from filling up.", 3f) { t, _ ->
        val u = size.width / 9f; val c = Offset(size.width / 2, size.height * .5f); drawPileGarden(PileCam(0f, .98f, c.x, c.y, u), 2f, Look.dark, t)
        val k = matchEase(t, .6f, 1.4f)
        for (i in 0 until 3) { val p = Offset(c.x + (i - 1) * u * 1.1f, c.y); scale(1f + .25f * sin(k * PI.toFloat()) - .9f * matchEase(k, .55f, 1f), p) { drawPileTrayTile(PileTile(i, 0, 0, 0, 7), p, u, u * 1.2f, Look.dark, 1f - matchEase(k, .7f, 1f)) } }
        for (i in 0 until 2) { val slot = (i + 2) - 3f * matchEase(t, 1.5f, 1.9f); drawPileTrayTile(PileTile(9 + i, 0, 0, 0, 2 + i), Offset(c.x + (slot - 1) * u * 1.1f, c.y), u, u * 1.2f, Look.dark, 1f) }
    },
    GuidePage("Turn the pile", "Drag to turn the pile and look round the back. Tilt it by dragging up and down.", 3f) { t, _ ->
        drawDemoPile(demoPile(), -.55f + sin(t * 2f) * 1.2f, size.width / 2, size.height * .45f, min(size.width, size.height) * .13f, t = t)
        drawFinger(Offset(size.width * (.35f + .3f * (.5f + .5f * sin(t * 2f))), size.height * .8f), size.width * .16f, 1f, true)
    },
    GuidePage("Help when you need it", "Undo takes a tile back, Hint shows a good tile and Shuffle deals the signs again. Fewer helps, more stars.", 3f) { t, _ ->
        drawDemoPile(demoPile(), -.55f, size.width / 2, size.height * .45f, min(size.width, size.height) * .13f, hint = 13, t = t)
    }
)
