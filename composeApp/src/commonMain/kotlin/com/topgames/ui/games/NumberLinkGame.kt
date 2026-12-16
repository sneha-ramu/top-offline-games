package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntSize
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.currentEpochDay
import com.topgames.core.games.LinkBead
import com.topgames.core.games.LinkMove
import com.topgames.core.games.NumberLink
import com.topgames.core.games.NumberLinkState
import com.topgames.ui.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

private val LinkInks = listOf(0xFFF2557A, 0xFFFF8A2B, 0xFFF6B80C, 0xFF56B43C, 0xFF12A594, 0xFF2A8BE8, 0xFF5560E6, 0xFF9247DB, 0xFFD53FB0, 0xFFD9322F, 0xFF8A5A2E, 0xFF2E3F6E).map { Color(it) }
internal fun linkInk(power: Int) = LinkInks[(power - 1).mod(LinkInks.size)]
internal fun linkWord(power: Int): String = when { power < 14 -> "${1 shl power}"; power < 20 -> "${1 shl (power - 10)}K"; power < 30 -> "${1 shl (power - 20)}M"; else -> "${1 shl (power - 30).coerceAtMost(30)}B" }

/** A glass marble with its number. From 1024 on it carries a golden ring. */
internal fun DrawScope.drawLinkBead(c: Offset, r: Float, power: Int, ink: TextMeasurer, shadow: Boolean = true) {
    val body = linkInk(power); if (shadow) drawOval(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0x88200C04), Color.Transparent), c + Offset(r * .10f, r * .82f), r * 1.02f), c + Offset(-r * .92f, r * .46f), Size(r * 2.04f, r * .74f))
    drawCircle(lerp(body, Color.Black, .42f), r, c); drawCircle(com.topgames.ui.SafeBrush.radialGradient(0f to lerp(body, Color.White, .52f), .42f to lerp(body, Color.White, .08f), .80f to lerp(body, Color.Black, .12f), 1f to lerp(body, Color.Black, .34f), center = c + Offset(-r * .34f, -r * .42f), radius = r * 1.62f), r * .965f, c)
    // Light gathers at the far side, as it does in glass.
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(lerp(body, Color.White, .62f).copy(alpha = .70f), Color.Transparent), c + Offset(r * .34f, r * .58f), r * .62f), r * .60f, c + Offset(r * .24f, r * .36f))
    if (power >= 10) { drawCircle(Color(0xFF8A5206), r * .90f, c, style = Stroke(r * .13f)); drawCircle(Brush.linearGradient(listOf(Color(0xFFFFF6C4), Color(0xFFF3BB34), Color(0xFFB97A10)), c - Offset(r, r), c + Offset(r, r)), r * .90f, c, style = Stroke(r * .09f)) }
    val t = linkWord(power); val px = r * when (t.length) { 1 -> 1.12f; 2 -> 1.0f; 3 -> .80f; else -> .62f }
    matchText(ink, t, c + Offset(0f, r * .06f), px, lerp(body, Color.Black, .55f), .85f); matchText(ink, t, c + Offset(0f, r * .02f), px, Color.White)
    val gloss = Path().apply { moveTo(c.x - r * .72f, c.y - r * .28f); cubicTo(c.x - r * .60f, c.y - r * .98f, c.x + r * .60f, c.y - r * .98f, c.x + r * .72f, c.y - r * .28f); cubicTo(c.x + r * .40f, c.y - r * .60f, c.x - r * .40f, c.y - r * .60f, c.x - r * .72f, c.y - r * .28f); close() }
    drawPath(gloss, Brush.verticalGradient(listOf(Color.White.copy(alpha = .82f), Color.White.copy(alpha = .12f)), c.y - r * .9f, c.y - r * .3f))
}

private class LinkLayout(size: Size, val cols: Int, val rows: Int) {
    val u = minOf(size.width / (cols + .50f), size.height / (rows + .58f)); val box = Size(u * (cols + .46f), u * (rows + .46f)); val at = Offset((size.width - box.width) / 2, (size.height - box.height) / 2 - u * .03f); val r = u * .435f
    fun cell(i: Int) = at + Offset(u * (.23f + i % cols + .5f), u * (.23f + i / cols + .5f))
            fun spot(c: Int, row: Float) = at + Offset(u * (.23f + c + .5f), u * (.23f + row + .5f))
    fun hit(p: Offset, reach: Float = .44f): Int? { val q = (p - at) / u - Offset(.23f, .23f); val x = kotlin.math.floor(q.x).toInt(); val y = kotlin.math.floor(q.y).toInt(); if (x !in 0 until cols || y !in 0 until rows) return null; val i = y * cols + x; return if ((p - cell(i)).getDistance() <= u * reach) i else null }
}
private fun DrawScope.drawLinkTray(l: LinkLayout) {
    drawOval(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0x55101408), Color.Transparent), l.at + Offset(l.box.width / 2, l.box.height), l.box.width * .56f), l.at + Offset(-l.u * .1f, l.box.height - l.u * .2f), Size(l.box.width + l.u * .2f, l.u * .6f))
    drawWood(l.at, l.box, l.u * .34f, MatchWood.Maple, 9, upright = true, foot = l.u * .12f); drawRoundRect(MatchWood.Maple.deep.copy(alpha = .35f), l.at + Offset(l.u * .12f, l.u * .12f), Size(l.box.width - l.u * .24f, l.box.height - l.u * .24f), CornerRadius(l.u * .26f), style = Stroke(l.u * .025f))
    for (i in 0 until l.cols * l.rows) { val c = l.cell(i); drawCircle(Color.White.copy(alpha = .55f), l.u * .40f, c + Offset(0f, l.u * .025f)); drawCircle(Color(0xFF8E5C30), l.u * .40f, c); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFC58D55), Color(0xFF7D4C26)), c + Offset(l.u * .06f, l.u * .16f), l.u * .46f), l.u * .39f, c + Offset(0f, l.u * .012f)) }
}
/** A glowing cord from marble to marble. */
private fun DrawScope.drawCord(points: List<Offset>, u: Float, ink: Color, loose: Offset? = null) {
    if (points.isEmpty()) return; val p = Path().apply { points.forEachIndexed { i, o -> if (i == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y) }; loose?.let { lineTo(it.x, it.y) } }
    for ((w, a) in listOf(.62f to .16f, .44f to .26f)) drawPath(p, lerp(ink, Color.White, .35f).copy(alpha = a), style = Stroke(u * w, cap = StrokeCap.Round, join = StrokeJoin.Round)); drawPath(p, lerp(ink, Color.White, .25f), style = Stroke(u * .34f, cap = StrokeCap.Round, join = StrokeJoin.Round)); drawPath(p, Color.White.copy(alpha = .92f), style = Stroke(u * .16f, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

private class LinkShow(val before: List<LinkBead>, val move: LinkMove, cols: Int) {
    val hop = minOf(62f, 400f / move.chain.size); val join = hop * (move.chain.size - 1) + 70f; val fall = move.from.maxOfOrNull { (id, r) -> FALL * sqrt((move.state.board.indexOfFirst { it.id == id } / cols - r).coerceAtLeast(0).toFloat()) } ?: 0f; val end = join + maxOf(fall, 120f) + BOUNCE
    companion object { const val FALL = 108f; const val BOUNCE = 190f }
}

@Composable
internal fun NumberLinkGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { NumberLinkBoard(game, state, store, endless) }
}

@Composable
private fun NumberLinkBoard(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey
    val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<NumberLinkState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.board.size == it.cols * it.rows && it.board.isNotEmpty() }
    var now by remember(session) { mutableStateOf(saved ?: NumberLink.new(level, if (state.dailyModeActive) currentEpochDay().toInt() else Random.nextInt(1, 1_000_000), endless)) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }; val sprites = remember { MatchSprites() }; val ink = rememberTextMeasurer()
    var chain by remember(session) { mutableStateOf<List<Int>>(emptyList()) }; var finger by remember(session) { mutableStateOf(Offset.Zero) }; val swell = remember(session) { Animatable(0f) }; val bubble = remember(session) { Animatable(0f) }; val enter = remember(session) { Animatable(if (saved == null) 0f else 1f) }
    var show by remember(session) { mutableStateOf<LinkShow?>(null) }; var clock by remember(session) { mutableFloatStateOf(0f) }; var playing by remember(session) { mutableStateOf<Job?>(null) }; var hint by remember(session) { mutableStateOf<List<Int>>(emptyList()) }; var mixing by remember(session) { mutableStateOf<List<LinkBead>?>(null) }; val mixAt = remember(session) { Animatable(1f) }
    var area by remember(session) { mutableStateOf(IntSize.Zero) }; var cheer by remember(session) { mutableStateOf<String?>(null) }; var cheering by remember(session) { mutableStateOf<Job?>(null) }
    fun shout(text: String) { cheering?.cancel(); cheering = scope.launch { cheer = text; delay(1000); cheer = null } }
    fun layout() = LinkLayout(Size(area.width.toFloat(), area.height.toFloat()), now.cols, now.rows)
    LaunchedEffect(session) { if (enter.value < 1f) { launch { delay(420); store.playClip("fruit_land.wav", 5, .5f) }; enter.animateTo(1f, spring(dampingRatio = .82f, stiffness = 80f)) } }

    fun checkEnd() {
        if (finished || !NumberLink.won(now)) return; finished = true; val l = layout()
        now.board.forEachIndexed { i, b -> if (b.power >= now.goal) { sparks.burst(l.cell(i), linkInk(b.power), l.u, 24, 1.5f); sparks.burst(l.cell(i), Color(0xFFFFE9A0), l.u, 14, 1.2f) } }; store.playClip("tile_trio.wav", 5); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        scope.launch { delay(800); store.recordVaultWin(game, NumberLink.points(now), if (now.count > 1) "All ${now.count} made!" else "You made ${linkWord(now.goal)}!", NumberLink.stars(now)) }
    }
    LaunchedEffect(session) { delay(900); checkEnd() }

    fun run(m: LinkMove, before: List<LinkBead>) {
        val s = LinkShow(before, m, now.cols); show = s; clock = 0f; playing?.cancel()
        playing = scope.launch {
            var last = withFrameNanos { it }; var step = 0; var met = false; var down = false; val l = layout()
            while (clock < s.end) withFrameNanos { t ->
                clock += ((t - last) / 1e6f).coerceIn(0f, 34f); last = t
                while (step < m.chain.size - 1 && clock >= (step + 1) * s.hop) { sparks.burst(l.cell(m.chain[step]), linkInk(before[m.chain[step]].power), l.u, 4, .8f); step++ }
                if (!met && clock >= s.join) { met = true; store.playClip("bead_join.wav", (m.made.power - 3).coerceIn(0, 10)); haptic.performHapticFeedback(HapticFeedbackType.LongPress); val c = l.cell(m.madeAt); sparks.burst(c, linkInk(m.made.power), l.u, (6 + m.chain.size * 2).coerceAtMost(28), 1.2f); sparks.say("+${grouped(m.points)}", c - Offset(0f, l.u * .6f), big = m.chain.size >= 6)
                    if (m.raised) shout("Bigger numbers!") else if (m.chain.size >= 12) shout("Incredible!") else if (m.chain.size >= 8) shout("What a chain!") else if (m.state.top > m.made.power - 1 && m.state.top == m.made.power && before.none { it.power >= m.made.power } && m.made.power >= 8) shout("${linkWord(m.made.power)}!") }
                if (!down && clock >= s.join + s.fall * .9f) { down = true; store.playClip("fruit_land.wav", 6, .45f) }
            }
            show = null; checkEnd()
        }
    }
    fun begin(p: Offset) {
        if (finished || mixAt.value < 1f || enter.value < .9f) return; val s = show; if (s != null) { if (clock < s.join + s.fall * .5f) return; playing?.cancel(); show = null }
        hint = emptyList(); val i = layout().hit(p, .5f) ?: return; chain = listOf(i); finger = p; store.playClip("bead_note.wav", 0, .7f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); scope.launch { swell.snapTo(0f); swell.animateTo(1f, spring(dampingRatio = .45f, stiffness = 700f)) }
    }
    fun pull(to: Offset) {
        if (chain.isEmpty()) return; val l = layout(); val from = finger; finger = to; val n = ((to - from).getDistance() / (l.u * .18f)).toInt().coerceIn(1, 40)
        for (k in 1..n) { val i = l.hit(from + (to - from) * (k / n.toFloat()), .40f) ?: continue
            if (chain.size >= 2 && i == chain[chain.size - 2]) { chain = chain.dropLast(1); store.playClip("bead_note.wav", chain.size - 2, .5f); if (chain.size < 2) scope.launch { bubble.animateTo(0f, spring(stiffness = 900f)) } }
            else if (NumberLink.fits(now, chain, i)) { chain = chain + i; store.playClip("bead_note.wav", (chain.size - 1).coerceAtMost(19), .85f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); scope.launch { swell.snapTo(0f); swell.animateTo(1f, spring(dampingRatio = .45f, stiffness = 700f)) }; if (chain.size == 2) scope.launch { bubble.animateTo(1f, spring(dampingRatio = .6f, stiffness = 600f)) } } }
    }
    fun drop(keep: Boolean) {
        val c = chain; chain = emptyList(); scope.launch { bubble.animateTo(0f, spring(stiffness = 900f)) }; if (!keep || c.size < 2 || finished) return
        val before = now.board; val m = NumberLink.link(now, c) ?: return; now = m.state; if (endless) store.updateVaultBestScore(game, now.score); run(m, before)
    }
    val onBegin by rememberUpdatedState(::begin); val onPull by rememberUpdatedState(::pull); val onDrop by rememberUpdatedState(::drop)
    val glow by produceState(0f, hint) { value = 0f; if (hint.isNotEmpty()) { val t0 = withFrameNanos { it }; while (true) withFrameNanos { value = (it - t0) / 1e9f } } }

    MatchTable(
        slim = (now.cols + .50f) / (now.rows + .58f), stout = (now.cols + .50f) / (now.rows + .58f), wide = (now.cols + .50f) / (now.rows + .58f),
        top = { m, _ ->
            if (endless) GoalCard(m, "Endless  ·  Biggest ${linkWord(now.top)}", grouped(now.score), badge = grouped(maxOf(store.statsFor(game).bestScore, now.score)), badgeLabel = "best")
            else { val have = now.board.count { it.power >= now.goal }; val big = now.board.filter { it.power < now.goal }.maxOfOrNull { it.power } ?: now.low; val part = ((have + ((big - now.low).toFloat() / (now.goal - now.low)).coerceIn(0f, .95f)) / now.count).coerceIn(0f, 1f); GoalCard(m, "Link numbers to make", if (now.count > 1) "${now.count} × ${linkWord(now.goal)}" else linkWord(now.goal), part, "${now.moves}", if (now.moves == 1) "move" else "moves") }
        },
        tools = { m, wide ->
            ToolGrid(m, wide,
                { ToolTile(it, Icons.AutoMirrored.Rounded.Undo, "Undo", now.undos, ready = now.past.isNotEmpty() && !finished && chain.isEmpty()) { NumberLink.undo(now)?.let { b -> playing?.cancel(); show = null; hint = emptyList(); now = b; store.playClip("tile_lift.wav", -2) } } },
                { ToolTile(it, Icons.Rounded.Lightbulb, "Hint", now.hints, ready = !finished) { if (hint.isEmpty() && show == null) { hint = NumberLink.best(now); now = now.copy(hints = now.hints - 1, helps = now.helps + 1); store.playClip("bead_note.wav", 7) } } },
                { ToolTile(it, Icons.Rounded.Shuffle, "Shuffle", now.mixes, ready = !finished) { if (show == null && chain.isEmpty()) NumberLink.mix(now)?.let { b -> hint = emptyList(); mixing = now.board; now = b; store.playClip("tile_lift.wav"); scope.launch { mixAt.snapTo(0f); mixAt.animateTo(1f, spring(dampingRatio = .82f, stiffness = 130f)); mixing = null; store.playClip("tile_set.wav") } } } },
                { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !finished) })
        }
    ) { _ ->
        Canvas(Modifier.fillMaxSize()) { drawLinkTray(LinkLayout(size, now.cols, now.rows)) }
        Canvas(Modifier.fillMaxSize().onSizeChanged { area = it }
            .semantics { contentDescription = "Marbles, row by row: " + now.board.chunked(now.cols).joinToString("; ") { r -> r.joinToString(" ") { linkWord(it.power) } } }
            .pointerInput(session) { awaitEachGesture { val d = awaitFirstDown(); d.consume(); onBegin(d.position); var ok = true
                while (true) { val e = awaitPointerEvent(); val ch = e.changes.firstOrNull { it.id == d.id }; if (ch == null) { ok = false; break }; onPull(ch.position); ch.consume(); if (!ch.pressed) break }; onDrop(ok) } }
        ) {
            val l = LinkLayout(size, now.cols, now.rows); val u = l.u; val s = show; val px = u.roundToInt().coerceAtLeast(8); val box = (px * 1.16f).roundToInt()
            fun bead(power: Int, c: Offset, k: Float = 1f, ky: Float = k, seen: Float = 1f) = putSprite(sprites.get("bead$power", box) { drawLinkBead(Offset(box / 2f, box / 2f), px * .435f, power, ink) }, c, box * k * u / px, box * ky * u / px, seen)
            fun cord(list: List<Int>, tip: Offset?) { if (list.isNotEmpty()) { val i = linkInk(now.board[list.last()].power); drawCord(list.map(l::cell), u, i, tip) } }
            if (s == null) {
                val picked = chain; val lit = picked.ifEmpty { hint }; val may = if (picked.isNotEmpty()) now.board.indices.filter { NumberLink.fits(now, picked, it) }.toSet() else emptySet(); val mx = mixing
                if (picked.isNotEmpty()) { val tip = l.cell(picked.last()).let { c -> val v = finger - c; val d = v.getDistance(); if (d > u * .5f) c + v * (minOf(d, u * .95f) / d) else null }; for (i in picked) drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White.copy(alpha = .9f), linkInk(now.board[i].power).copy(alpha = .55f), Color.Transparent), l.cell(i), u * .70f), u * .70f, l.cell(i)); cord(picked, tip) }
                now.board.forEachIndexed { i, b ->
                    val e = (enter.value * 1.8f - (now.rows - 1 - i / now.cols) * .09f - (i % now.cols) * .02f).coerceIn(0f, 1.05f); var c = l.cell(i) - Offset(0f, (1f - e).let { if (it > 0) it * it else 0f } * u * (now.rows + 1)); if (mx != null) { val was = mx.indexOfFirst { it.id == b.id }; if (was >= 0) c = matchMix(l.cell(was), c, mixAt.value) }
                    val on = i in lit; val k = when { i == picked.lastOrNull() -> 1.05f + .12f * swell.value; on && picked.isNotEmpty() -> 1.06f; on -> 1.04f + .05f * sin(glow * 5f - hint.indexOf(i) * .5f); else -> 1f }
                    if (on && picked.isEmpty()) drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White.copy(alpha = .9f), linkInk(b.power).copy(alpha = .55f), Color.Transparent), c, u * .66f), u * .66f, c) else if (i in may) drawCircle(Color.White.copy(alpha = .75f), u * .475f, c, style = Stroke(u * .05f))
                    bead(b.power, c, k, seen = if (picked.isNotEmpty() && !on && i !in may) .62f else 1f); if (on && picked.isNotEmpty()) drawCircle(Color.White, u * .425f * k, c, style = Stroke(u * .055f))
                }
                if (hint.isNotEmpty() && picked.isEmpty()) { val p = hint.map(l::cell); val run = (glow * 3.2f) % (p.size + 1.5f); val seg = run.toInt(); if (seg < p.size - 1) drawFinger(matchMix(p[seg], p[seg + 1], run - seg) + Offset(u * .05f, u * .12f), u * .9f, 1f, true) }
                // The sum floats above the finger.
                val b = bubble.value; if (b > .02f && picked.size >= 2) { val res = NumberLink.result(now, picked); val big = u * .62f * b; val high = l.at.y - u * .30f; val up = finger.y - u * 1.75f
                    // On the top row there is no room above the finger, so the bubble moves to its side.
                    val aside = ((high - up) / u).coerceIn(0f, 1f) * u * 1.15f * (if (finger.x > l.at.x + l.box.width / 2) -1f else 1f); val c = Offset((finger.x + aside).coerceIn(l.at.x + u * .7f, l.at.x + l.box.width - u * .7f), maxOf(up, high)); drawCircle(Color(0x55200C04), big * 1.18f, c + Offset(0f, u * .08f)); drawCircle(Color.White, big * 1.16f, c); drawLinkBead(c, big, res, ink, false) }
            } else if (clock < s.join) {
                // One marble after the other runs along the cord into the last.
                val m = s.move; val head = (clock / s.hop).coerceIn(0f, m.chain.size - 1f); val seg = head.toInt().coerceAtMost(m.chain.size - 2); val at = matchMix(l.cell(m.chain[seg]), l.cell(m.chain[seg + 1]), (head - seg).coerceIn(0f, 1f))
                s.before.forEachIndexed { i, b -> val n = m.chain.indexOf(i); if (n < 0) bead(b.power, l.cell(i)) }; drawCord(listOf(at) + m.chain.drop(seg + 1).map(l::cell), u, linkInk(s.before[m.chain.last()].power))
                for (n in m.chain.indices.reversed()) if (n > head) bead(s.before[m.chain[n]].power, l.cell(m.chain[n]), 1.06f); bead(s.before[m.chain[seg]].power, at, 1.10f + .12f * head / m.chain.size)
            } else {
                val m = s.move; val t = clock - s.join
                clipRect(0f, l.at.y - u * .02f, size.width, size.height) { now.board.forEachIndexed { i, b ->
                    val from = m.from[b.id]; val c = l.cell(i); val pop = if (b.id == m.made.id) { val q = (t / 260f).coerceIn(0f, 1f); .30f * sin(q * PI.toFloat()) * (1f - q * .4f) } else 0f
                    if (from == null) bead(b.power, c, 1f + pop) else { val far = (i / now.cols - from).toFloat(); val long = LinkShow.FALL * sqrt(far); val q = (t - long) / LinkShow.BOUNCE
                        if (q < 0f) bead(b.power, c - Offset(0f, far * u * (1f - (t / long) * (t / long))), 1f + pop) else { val h = sin(q.coerceIn(0f, 1f) * PI.toFloat()) * (1f - q.coerceIn(0f, 1f) * .4f); bead(b.power, c - Offset(0f, h * u * .06f), 1f + .04f * h + pop, 1f - .05f * h + pop) } }
                } }
            }
        }
        SparkLayer(sparks, Modifier.fillMaxSize()); Cheer(cheer)
    }
}

// ==================== HOW TO PLAY ====================

private fun DrawScope.guideLinks(cols: Int, rows: Int, powers: List<Int>, ink: TextMeasurer, chain: List<Int>, head: Float, joined: Float, made: Int, finger: Boolean = true): LinkLayout {
    val l = LinkLayout(Size(size.width, size.height * .96f), cols, rows); drawLinkTray(l); val lit = chain.take(head.toInt() + 1); val at = if (head >= chain.size - 1) l.cell(chain.last()) else matchMix(l.cell(chain[head.toInt()]), l.cell(chain[head.toInt() + 1]), head - head.toInt())
    if (joined <= 0f && head > 0f) drawCord(lit.map(l::cell), l.u, linkInk(powers[chain.last()]), at)
    powers.forEachIndexed { i, p -> if (i !in chain) drawLinkBead(l.cell(i), l.r, p, ink) else if (joined <= 0f) drawLinkBead(l.cell(i), l.r * if (i in lit && head > 0f) 1.07f else 1f, p, ink) else if (joined < 1f) drawLinkBead(matchMix(l.cell(i), l.cell(chain.last()), joined), l.r, p, ink) }
    if (joined >= 1f) drawLinkBead(l.cell(chain.last()), l.r * (1f + .22f * matchBump((joined - 1f) * 3f)), made, ink); if (finger) drawFinger(at + Offset(l.u * .05f, l.u * .14f), l.u * 1.0f, 1f - matchEase(joined, 0f, .8f), joined <= 0f); return l
}
internal val NumberLinkGuide = listOf(
    GuidePage("Link equal numbers", "Drag from one marble to the next, also across corners. The first two must be equal.", 3.2f) { t, ink -> val j = matchEase(t, 1.7f, 2f) + (t - 2f).coerceAtLeast(0f); guideLinks(4, 3, listOf(3, 1, 4, 2, 2, 1, 3, 5, 4, 2, 1, 3), ink, listOf(1, 5, 10), (t - .4f).coerceAtLeast(0f).div(.5f).coerceAtMost(2f), j, 3) },
    GuidePage("Then go on doubling", "After the first pair, each marble may be equal or twice as big. Long chains make big numbers.", 3.8f) { t, ink -> val j = matchEase(t, 2.5f, 2.8f) + (t - 2.8f).coerceAtLeast(0f); guideLinks(4, 3, listOf(1, 1, 5, 2, 4, 2, 3, 5, 5, 1, 4, 3), ink, listOf(0, 1, 5, 6, 10), (t - .4f).coerceAtLeast(0f).div(.45f).coerceAtMost(4f), j, 5) },
    GuidePage("Watch the sum", "The bubble shows what your chain will become. Slide back to change your mind.", 3.6f) { t, ink -> val c = listOf(4, 5, 6, 10); val h = if (t < 1.9f) ((t - .3f) / .45f).coerceIn(0f, 3f) else 3f - matchEase(t, 2.2f, 2.8f); val l = guideLinks(4, 3, listOf(1, 3, 1, 1, 2, 2, 2, 4, 1, 3, 3, 2), ink, c, h, 0f, 4); val n = h.toInt() + 1; if (n >= 2) { val p = matchMix(l.cell(c[h.toInt()]), l.cell(c[(h.toInt() + 1).coerceAtMost(3)]), h - h.toInt()) + Offset(-l.u * .95f, -l.u * .95f); drawCircle(Color.White, l.u * .50f, p); drawLinkBead(p, l.u * .43f, if (n == 4) 5 else if (n == 3) 4 else 3, ink, false) } },
    GuidePage("Make the number", "There is always a pair to link, so you can never get stuck. Fewer moves earn more stars.", 3f) { t, ink -> val j = matchEase(t, 1.2f, 1.5f) + (t - 1.5f).coerceAtLeast(0f); val l = guideLinks(4, 3, listOf(2, 5, 1, 3, 8, 8, 4, 2, 1, 3, 2, 5), ink, listOf(4, 5), (t - .4f).coerceAtLeast(0f).div(.5f).coerceAtMost(1f), j, 9); val k = matchEase(t, 1.6f, 2.2f); if (k > 0f) for (i in 0..9) { val a = i * .628f; drawCircle(Color(0xFFFFE08A).copy(alpha = 1f - k), l.u * .06f, l.cell(5) + Offset(cos(a), sin(a)) * l.u * (.5f + .5f * k)) } }
)

internal val NumberLinkCover: DrawScope.(TextMeasurer) -> Unit = { ink ->
    val u = minOf(size.width, size.height); val c = Offset(size.width / 2, size.height / 2); val p = listOf(Offset(-.62f, .22f), Offset(-.16f, -.20f), Offset(.40f, .10f)).map { c + it * u }
    drawCord(p, u * .42f, linkInk(6)); drawLinkBead(p[0], u * .21f, 5, ink); drawLinkBead(p[1], u * .24f, 5, ink); drawLinkBead(p[2], u * .31f, 10, ink)
}
