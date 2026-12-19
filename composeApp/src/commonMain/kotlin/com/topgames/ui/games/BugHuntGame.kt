package com.topgames.ui.games

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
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
import com.topgames.core.games.BugCover
import com.topgames.core.games.BugHunt
import com.topgames.core.games.BugHuntState
import com.topgames.ui.*
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

// Bug Hunt, ages 2 to 8: a garden full of leaves, stones, flowers, logs and flower pots. Tap one (or push it aside)
// to look under it. Friendly bugs hide there; each one found hops into the bug book at the top, which shows with dots
// how many of each bug to find. The magnifying glass lies in the garden: drag it over things to see through them.
// Nothing can go wrong: every cover can be lifted, and a lifted one can be put back.

// ==================== LAYOUT ====================

private const val BhZoom = 1.5f
private class BhLay(val size: Size, val wide: Boolean) {
    val w = size.width; val h = size.height
    val book = if (wide) Rect(w * .015f, h * .03f, w * .2f, h * .97f) else Rect(w * .03f, h * .015f, w * .97f, h * .155f)
    val garden = if (wide) Rect(w * .22f, h * .02f, w * .985f, h * .98f) else Rect(w * .02f, h * .175f, w * .98f, h * .985f)
    val unit = min(garden.width, garden.height) * (if (wide) .17f else .15f)
    fun at(c: BugCover) = Offset(garden.left + c.x * garden.width, garden.top + c.y * garden.height)
    fun norm(p: Offset) = Offset((p.x - garden.left) / garden.width, (p.y - garden.top) / garden.height)
    // Match what the player sees. The garden is rectangular and the lens
    // enlarges the scene around its centre, including each touch target.
    fun hit(s: BugHuntState, point: Offset, lens: Offset? = null): Int {
        val p = if (lens == null) point else lens + (point - lens) / BhZoom
        return s.covers.indices.reversed()
            .filter { !s.covers[it].lifted && (at(s.covers[it]) - p).getDistance() <= unit * .64f * s.covers[it].size }
            .minByOrNull { (at(s.covers[it]) - p).getDistanceSquared() } ?: -1
    }
    /** The slot in the book for the n-th wanted bug of [count]. */
    fun slot(n: Int, count: Int): Rect = if (wide) { val sh = book.height / count.coerceAtLeast(3); Rect(book.left, book.top + n * sh, book.right, book.top + (n + 1) * sh) }
        else { val sw = book.width / count.coerceAtLeast(3); val x0 = book.left + (book.width - sw * count) / 2; Rect(x0 + n * sw, book.top, x0 + (n + 1) * sw, book.bottom) }
    fun bugIcon(r: Rect) = if (wide) Offset(r.left + r.width * .5f, r.top + r.height * .36f) else Offset(r.left + r.width * .5f, r.top + r.height * .4f)
}

/** A bug on its way from the garden to the book. */
private class BhFlyer(val kind: Int, val from: Offset, val at: Float, val slot: Int)

private class BhView {
    var t by mutableFloatStateOf(0f)
    val liftAt = HashMap<Int, Float>(); val lowerAt = HashMap<Int, Float>()
    val flyers = ArrayList<BhFlyer>()
    var parked by mutableStateOf(true)
    var lens by mutableStateOf(Offset(.918f, .082f)); var lensHeld by mutableStateOf(false); var lensAt = -9f
    var hintCover by mutableStateOf(-1)
    val bookPop = HashMap<Int, Float>()
    var danceAt = -9f
}

private const val BhFly = .95f

// ==================== THE GAME ====================

@Composable
internal fun BugHuntGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { BugHuntBoard(game, state, store, endless) }
}

@Composable
private fun BugHuntBoard(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<BugHuntState>(store, game.id, session) { it.isUsable && it.endless == endless && (endless || it.level == level && !BugHunt.won(it)) }
    var now by remember(session) { mutableStateOf(saved ?: BugHunt.new(level, endless, Random.nextInt(1, 1_000_000))) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }
    val sprites = remember(session) { MatchSprites() }; val view = remember(session) { BhView() }
    val rng = remember(session) { Random(calmNanos().toInt()) }
    var hint by remember(session) { mutableStateOf<String?>(null) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var grown by remember(session) { mutableStateOf(false) }; var lay by remember { mutableStateOf<BhLay?>(null) }
    fun shout(s: String) { scope.launch { cheer = s; totFrameDelay(1400); if (cheer == s) cheer = null } }

    LaunchedEffect(session) {
        // A player can leave after the last tap but before the celebration
        // advances the garden. Resume the completed round exactly once.
        if (endless && saved != null && BugHunt.done(saved)) {
            store.updateVaultBestScore(game, saved.gardens + 1)
            now = BugHunt.nextGarden(saved, Random.nextInt(1, 1_000_000))
        }
        store.playClip("pond_bird.wav", 0, .35f)
        var last = 0L
        while (true) withFrameNanos { n -> val dt = if (last == 0L) 0f else ((n - last) / 1e9f).coerceAtMost(.05f); last = n; view.t += dt
            // Bugs that reach the book pop into their slot.
            val l = lay; val landed = view.flyers.filter { view.t - it.at >= BhFly }
            if (landed.isNotEmpty()) { view.flyers.removeAll(landed.toSet())
                for (f in landed) { view.bookPop[f.kind] = view.t; store.playClip("tot_pick.wav", 2, .45f); if (l != null) { val w = BugHunt.wanted(now); val k = w.indexOf(f.kind); if (k >= 0) sparks.burst(l.bugIcon(l.slot(k, w.size)), Color(0xFFFFE27A), l.unit * .3f, 6, .7f) } } }
        }
    }
    LaunchedEffect(hint) { if (hint != null) { totFrameDelay(9000); hint = null; view.hintCover = -1 } }

    fun complete(s: BugHuntState) {
        val l = lay; view.danceAt = view.t + .9f
        scope.launch {
            totFrameDelay(1100); store.playClip("tot_tada.wav", 0, .7f); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            l?.let { for (k in 0 until 5) sparks.totConfetti(Offset(it.garden.left + it.garden.width * (.15f + .175f * k), it.garden.top + it.garden.height * .3f), it.unit * .4f, 2) }
            shout(listOf("Bug book full!", "You found them all!", "Hello, bugs!")[rng.nextInt(3)])
            if (endless) { store.updateVaultBestScore(game, s.gardens + 1); totFrameDelay(2200); view.liftAt.clear(); view.lowerAt.clear(); now = BugHunt.nextGarden(now, Random.nextInt(1, 1_000_000)); store.playClip("kite_wind.wav", 0, .4f) }
            else { totFrameDelay(900); store.recordVaultWin(game, 40 + 10 * s.want.sum(), "Bug book full!", BugHunt.stars(s)) }
        }
    }

    fun lifted(i: Int) {
        val s = now; val c = s.covers.getOrNull(i) ?: return; if (c.lifted || finished || BugHunt.done(s)) return
        val next = BugHunt.lift(s, i); now = next; view.liftAt[i] = view.t; view.lowerAt.remove(i); if (view.hintCover == i) { view.hintCover = -1; hint = null }
        store.playClip(when (c.kind) { 1 -> "tot_pat.wav"; 3 -> "tot_pat.wav"; 4 -> "pizza_plop_1.wav"; else -> "doll_rustle.wav" }, rng.nextInt(-2, 2), .55f)
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        val l = lay ?: return
        if (c.bug >= 0) {
            val wantIt = s.want[c.bug] > 0 && s.found[c.bug] < s.want[c.bug]
            scope.launch { totFrameDelay(160); store.playClip("bug_found.wav", rng.nextInt(-1, 3), .6f); totFrameDelay(250); store.playClip("doll_giggle_${rng.nextInt(3)}.wav", 0, .35f) }
            sparks.burst(l.at(c), Color(0xFFFFE27A), l.unit * .35f, 8, .8f)
            if (wantIt) { scope.launch { totFrameDelay(700); store.playClip("bug_flutter.wav", 0, .5f) }; view.flyers += BhFlyer(c.bug, l.at(c), view.t + .7f, BugHunt.wanted(s).indexOf(c.bug)) }
            else sparks.say("Hello!", l.at(c) - Offset(0f, l.unit * .5f), Color(0xFF4CB04A), false)
            if (!finished && BugHunt.done(next)) { finished = !endless; complete(next) }
        } else sparks.burst(l.at(c), Color.White, l.unit * .2f, 4, .5f)
    }
    fun lowered(i: Int) { val s = now; if (finished || BugHunt.done(s)) return; val next = BugHunt.lower(s, i); if (next === s) return; now = next; view.lowerAt[i] = view.t; view.liftAt.remove(i); store.playClip("tot_pat.wav", 1, .45f) }

    GameTable(
        ratio = { wide -> if (wide) 1.62f else .8f },
        top = { m, _ ->
            val s = now; val got = BugHunt.wanted(s).sumOf { BugHunt.got(s, it) }
            if (endless) GoalCard(m, "Endless  ·  garden ${s.gardens + 1}", "Find the bugs", BugHunt.progress(s), "$got/${s.want.sum()}", "bugs")
            else GoalCard(m, "Level $level  ·  find ${s.want.sum()} bugs", "Tap to explore", BugHunt.progress(s), "$got/${s.want.sum()}", "bugs")
        },
        tools = { m, wide ->
            ToolGrid(m, wide,
                { ToolTile(it, Icons.Rounded.Search, "Magnifier") { store.playTap(); hint = null; view.hintCover = -1; view.parked = false; view.lens = Offset(.5f, .55f); view.lensAt = view.t; store.playClip("tot_boing.wav", 2, .45f) } },
                { ToolTile(it, Icons.Rounded.Lightbulb, "Hint", ready = !finished) { store.playTap(); val k = BugHunt.hint(now); view.hintCover = k
                    hint = if (k >= 0) "Tap the wiggling ${BugHunt.CoverNames[now.covers[k].kind]}!" else "Tap leaves and stones to look under them."; if (k >= 0) now = now.copy(hints = now.hints + 1) } },
                { TotLockTile(it) { grown = true } })
        }
    ) { wide ->
        Box(Modifier.fillMaxSize().calmBoard(28.dp)) {
            val dark = Look.dark
            Canvas(
                Modifier.fillMaxSize().semantics { val s = now; contentDescription = "A garden with ${s.covers.count { !it.lifted }} things to look under. The bug book wants ${BugHunt.wanted(s).joinToString { "${s.want[it]} ${BugHunt.BugNames[it]}" }}; found ${BugHunt.wanted(s).sumOf { BugHunt.got(s, it) }}." }
                    .pointerInput(session, wide) {
                        awaitEachGesture {
                            val down = awaitFirstDown(); val l = lay ?: return@awaitEachGesture; val p0 = down.position; down.consume()
                            val lensC = Offset(l.garden.left + view.lens.x * l.garden.width, l.garden.top + view.lens.y * l.garden.height)
                            val wasParked = view.parked
                            val lensRadius = l.unit * (if (wasParked) .53f else .85f)
                            val onLens = view.hintCover < 0 && (p0 - lensC).getDistance() < lensRadius
                            val s0 = now
                            val hit = if (onLens) -1 else l.hit(s0, p0)
                            val liftedHit = if (onLens || hit >= 0) -1 else s0.covers.indices.lastOrNull { i -> val c = s0.covers[i]; c.lifted && hypot(p0.x - bhAside(l, c, i).x, p0.y - bhAside(l, c, i).y) < l.unit * .5f * c.size }
                            val bookHit = BugHunt.wanted(s0).withIndex().firstOrNull { (k, _) -> l.slot(k, BugHunt.wanted(s0).size).contains(p0) }?.value
                            if (onLens) { view.lensHeld = true; store.playClip("tot_pick.wav", 0, .45f) }
                            var moved = 0f; var done = false
                            while (true) {
                                val e = awaitPointerEvent(); val ch = e.changes.firstOrNull { it.id == down.id } ?: break
                                if (!ch.pressed) break
                                moved += ch.positionChange().getDistance(); ch.consume()
                                if (view.lensHeld && moved > 5.dp.toPx()) { view.parked = false; val q = l.norm(ch.position)
                                    val dx = l.unit * .84f / l.garden.width
                                    val dy = l.unit * .84f / l.garden.height
                                    view.lens = Offset(q.x.coerceIn(dx, 1f - dx), q.y.coerceIn(dy, 1f - dy)) }
                                else if (hit >= 0 && !done && moved > l.unit * .3f) { done = true; lifted(hit) } // pushing a cover aside lifts it too
                            }
                            if (view.lensHeld) { view.lensHeld = false
                                // A tap on the glass lifts whatever lies under it.
                                val under = if (moved < 15.dp.toPx()) l.hit(now, p0, if (wasParked) null else lensC) else -1
                                if (under >= 0) lifted(under) else store.playClip("tot_pat.wav", 0, .35f); return@awaitEachGesture }
                            if (moved < 15.dp.toPx()) when {
                                hit >= 0 && !done -> lifted(hit)
                                liftedHit != null -> lowered(liftedHit)
                                bookHit != null -> { view.bookPop[bookHit] = view.t; store.playClip("bug_found.wav", 1, .5f) }
                                l.garden.contains(p0) -> { sparks.burst(p0, Color(0xFFFFF2A0), l.unit * .15f, 3, .4f); store.playClip("tot_star.wav", rng.nextInt(-2, 4), .3f) }
                            }
                        }
                    }
            ) {
                val l = BhLay(size, wide).also { if (lay?.size != it.size || lay?.wide != it.wide) lay = it }
                val s = now; val t = view.t
                val bg = sprites.get("bhgarden/$dark/$wide/${s.seed}", size.width.toInt().coerceAtLeast(8), size.height.toInt().coerceAtLeast(8)) { drawBhGarden(BhLay(size, wide), s.seed, dark) }
                putSprite(bg, center, size.width, size.height)
                drawBhAmbient(l, t, dark)
                drawBhCovers(l, s, view, sprites, false)
                if (view.hintCover < 0) drawBhLens(l, s, view, sprites, dark)
                drawBhBook(l, s, view, sprites, dark)
                for (f in view.flyers) { val k = ((t - f.at) / BhFly).coerceIn(0f, 1f); if (t < f.at) continue
                    val w = BugHunt.wanted(s); val to = l.bugIcon(l.slot(f.slot.coerceAtLeast(0), w.size)); val e = calmEase(k, 0f, 1f)
                    val p = f.from + (to - f.from) * e - Offset(0f, sin(e * PI.toFloat()) * l.unit * 1.2f)
                    drawBhBug(f.kind, p, l.unit * (.42f - .12f * e), t, true) }
                if (view.hintCover >= 0) s.covers.getOrNull(view.hintCover)?.let { c -> if (!c.lifted) { val p = l.at(c); val k = t % 1.4f
                    drawCircle(Color(0xFFFFF8A7), l.unit * (.69f + sin(t * 5f) * .06f), p, style = Stroke(l.unit * .075f))
                     drawFinger(p + Offset(l.unit * .25f, l.unit * .3f), l.unit * .7f, 1f, k < .4f) } }
            }
            SparkLayer(sparks, Modifier.fillMaxSize())
            Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
            CalmHintCard(hint, below = (now.covers.getOrNull(view.hintCover)?.y ?: 1f) < .5f) { hint = null; view.hintCover = -1 }
        }
    }
    BhGrownUps(grown, store, game, endless, state.dailyModeActive, onClose = { grown = false })
}

// ==================== THE GARDEN ====================

private fun DrawScope.drawBhGarden(l: BhLay, seed: Int, dark: Boolean) {
    val g = l.garden; val u = l.unit; val r = Random(seed)
    drawRoundRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF1E3A2E), Color(0xFF2A5A3A)) else listOf(Color(0xFFB8E68E), Color(0xFF7CC45A)), g.top, g.bottom), g.topLeft, g.size, CornerRadius(u * .35f))
    clipPath(Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(g, CornerRadius(u * .35f))) }) {
        // Only actual tappable covers should look like stones.
        for (k in 0 until 6) { val c = Offset(g.left + g.width * r.nextFloat(), g.top + g.height * r.nextFloat()); drawOval((if (dark) Color(0xFF3A3020) else Color(0xFFB89A6A)).copy(alpha = .35f), Offset(c.x - u * .9f, c.y - u * .45f), Size(u * 1.8f, u * .9f)) }
        for (k in 0 until 90) { val p = Offset(g.left + g.width * scatter(k, seed + 3), g.top + g.height * scatter(k, seed + 7)); val col = if (dark) Color(0xFF4A8A5A) else Color(0xFF5AA048)
            for (b in -1..1) drawLine(col, p, p + Offset(b * u * .05f, -u * (.12f + .04f * (b + 1))), u * .025f, StrokeCap.Round) }
        for (k in 0 until 26) { val p = Offset(g.left + g.width * scatter(k, seed + 11), g.top + g.height * scatter(k, seed + 13)); val col = listOf(Color(0xFFFF8FB0), Color.White, Color(0xFFFFE27A), Color(0xFFB98BFF))[k % 4]
            for (pp in 0 until 5) { val a = pp * 1.2566f; drawCircle(col.copy(alpha = if (dark) .6f else 1f), u * .04f, p + Offset(cos(a), sin(a)) * (u * .045f)) }; drawCircle(Color(0xFFFFB13B), u * .03f, p) }
        // A wooden fence along the top edge.
        for (k in 0 until 12) { val x = g.left + g.width * (k + .5f) / 12f; drawRoundRect(if (dark) Color(0xFF6A5A48) else Color(0xFFE8D2B0), Offset(x - u * .08f, g.top - u * .1f), Size(u * .16f, u * .42f), CornerRadius(u * .06f)) }
    }
    drawRoundRect(if (dark) Color(0xFF4A3A2A) else Color(0xFFC8A070), g.topLeft, g.size, CornerRadius(u * .35f), style = Stroke(u * .06f))
}

/** Butterflies in the day, fireflies at night. */
private fun DrawScope.drawBhAmbient(l: BhLay, t: Float, dark: Boolean) {
    val g = l.garden; val u = l.unit
    if (dark) for (k in 0 until 9) { val p = Offset(g.left + g.width * ((scatter(k, 5) + .05f * sin(t * .5f + k)) % 1f), g.top + g.height * (scatter(k, 9) + .04f * cos(t * .7f + k * 2))); val a = .5f + .5f * sin(t * 2.5f + k * 1.3f)
        drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFFFF27A).copy(alpha = .7f * a), Color.Transparent), p, u * .25f), u * .25f, p); drawCircle(Color(0xFFFFFFC0).copy(alpha = a), u * .03f, p) }
    else for (k in 0 until 5) { val x = g.left + g.width * ((t * .025f + scatter(k, 21)) % 1f); val y = g.top + g.height * (.1f + .8f * scatter(k, 23)) + sin(t * 1.1f + k) * u * .3f // dandelion fluff drifting by
        for (a in 0 until 8) { val an = a * PI.toFloat() / 4 + t * .3f; drawLine(Color.White.copy(alpha = .75f), Offset(x, y), Offset(x, y) + Offset(cos(an), sin(an)) * (u * .07f), u * .008f) }; drawCircle(Color(0xFFF2EEE0), u * .015f, Offset(x, y)) }
}

/** Where a lifted cover rests: tipped over to one side of the spot it hid. */
private fun bhAside(l: BhLay, c: BugCover, i: Int): Offset {
    val p = l.at(c)
    val side = when {
        c.x < .35f -> 1f
        c.x > .65f -> -1f
        i % 2 == 0 -> 1f
        else -> -1f
    }
    val pad = l.unit * .52f * c.size
    return Offset((p.x + side * l.unit * .74f * c.size).coerceIn(l.garden.left + pad, l.garden.right - pad),
        (p.y - l.unit * .10f).coerceIn(l.garden.top + pad, l.garden.bottom - pad))
}

private fun DrawScope.drawBhCovers(l: BhLay, s: BugHuntState, v: BhView, sprites: MatchSprites, seeThrough: Boolean) {
    val t = v.t; val u = l.unit
    // First what lies on the ground: the bugs and their little hollows.
    for ((i, c) in s.covers.withIndex()) {
        val p = l.at(c); val k = v.liftAt[i]?.let { soft((t - it) / .4f) } ?: (if (c.lifted) 1f else 0f)
        if (c.lifted || seeThrough) {
            drawOval(Color(0xFF6A4A2A).copy(alpha = .3f), Offset(p.x - u * .42f * c.size, p.y - u * .2f * c.size), Size(u * .84f * c.size, u * .45f * c.size))
            val flying = v.flyers.any { it.from == p } || (c.lifted && c.bug >= 0 && s.want[c.bug] > 0 && v.liftAt[i]?.let { t - it < .75f } == true)
            val gone = c.lifted && c.bug >= 0 && s.want[c.bug] > 0 && v.liftAt[i].let { it == null || t - it >= .7f }
            if (c.bug >= 0 && !gone) { val hop = if (c.lifted) abs(sin((t - (v.liftAt[i] ?: 0f)) * 9f)) * u * .1f * (1f - k * .3f) else 0f
                drawBhBug(c.bug, p - Offset(0f, hop), u * .4f, t + i, flying) }
            if (c.lifted && c.bug >= 0 && s.want[c.bug] == 0) drawBhBug(c.bug, p, u * .4f, t + i, false) // a friend who stays to say hello
        }
    }
    // Resting covers stay behind the ones a child still needs to find.
    for (layer in 0..1) for ((i, c) in s.covers.withIndex()) {
        if (c.lifted != (layer == 0)) continue
        val p0 = l.at(c); val k = v.liftAt[i]?.let { soft((t - it) / .4f) } ?: (if (c.lifted) 1f else 0f)
        val down = v.lowerAt[i]?.let { (t - it).let { e -> if (e in 0f..0.35f) 1f - soft(e / .35f) else 0f } } ?: 0f
        val lift = if (c.lifted) k else down
        val aside = bhAside(l, c, i); val p = p0 + (aside - p0) * lift - Offset(0f, sin(lift * PI.toFloat()) * u * .5f)
        val wig = when {
            v.hintCover == i -> sin(t * 18f) * 9f
            !c.lifted && c.bug >= 0 && ((t + i * 2.3f) % 8f) < .35f -> sin(t * 30f) * 4f // now and then something underneath moves
            else -> 0f
        }
        val alpha = if (seeThrough && !c.lifted) .28f else if (c.lifted) .65f else 1f
        val scaleK = if (c.lifted) .82f else 1f
        run {
            drawOval(Color.Black.copy(alpha = .14f * alpha), Offset(p.x - u * .46f * c.size, p.y - u * .12f * c.size + u * .12f * (1f + lift)), Size(u * .92f * c.size, u * .5f * c.size))
            rotate(c.turn + wig + lift * (if (i % 2 == 0) 35f else -35f), p) { scale(scaleK, scaleK, p) { val img = sprites.get("bhcover/${c.kind}", (u * 1.6f).toInt().coerceAtLeast(8)) { drawBhCover(c.kind, center, size.width / 1.6f) }; putSprite(img, p, u * 1.42f * c.size, u * 1.42f * c.size, alpha) } }
        }
        // A curious antenna sometimes peeks out from under a cover.
        if (!c.lifted && !seeThrough && c.bug >= 0 && ((t * .7f + i * 1.7f) % 9f) in 4f..5.2f) { val e = ((t * .7f + i * 1.7f) % 9f) - 4f; val out = sin(e / 1.2f * PI.toFloat()) * u * .22f
            val base = p0 + Offset(u * .4f * c.size, u * .15f); drawLine(Color(0xFF2A1830), base, base + Offset(out, -out * .6f), u * .025f, StrokeCap.Round); drawCircle(Color(0xFF2A1830), u * .035f, base + Offset(out, -out * .6f)) }
    }
}

/** The magnifying glass: everything under it is bigger, and the covers turn see-through. */
private fun DrawScope.drawBhLens(l: BhLay, s: BugHuntState, v: BhView, sprites: MatchSprites, dark: Boolean) {
    val u = l.unit; val bounce = (v.t - v.lensAt).let { if (it in 0f..0.5f) 1f + .25f * sin(it / .5f * PI.toFloat()) else 1f }
    val c = Offset(l.garden.left + v.lens.x * l.garden.width, l.garden.top + v.lens.y * l.garden.height); val r = if (v.parked && !v.lensHeld) u * .49f else u * .85f * bounce * (if (v.lensHeld) 1.08f else 1f)
    if (v.parked && !v.lensHeld) {
        // Rest against the fence without covering the top-right hiding place.
        drawLine(Color(0xFF8A4A2A), c - Offset(r, 0f), c - Offset(r * 2.2f, 0f), u * .16f, StrokeCap.Round)
        drawCircle(Color(0x66B6EEFF), r, c)
        drawCircle(Color.White.copy(alpha = .84f), r * .19f, c - Offset(r * .32f, r * .32f))
        drawCircle(Color(0xFF343C4B), r, c, style = Stroke(u * .075f))
        return
    }
    // Turn the handle inward near edges, keeping it out of the rounded corner.
    val dx = if (c.x + 1.9f * r > l.garden.right) -1f else 1f
    val dy = if (c.y + 1.9f * r > l.garden.bottom) -1f else 1f
    fun grip(x: Float, y: Float) = c + Offset(r * dx * x, r * dy * y)
    drawLine(Color.Black.copy(alpha = .15f), grip(.75f, .85f), grip(1.65f, 1.75f), u * .2f, StrokeCap.Round)
    drawLine(Color(0xFF8A4A2A), grip(.7f, .7f), grip(1.6f, 1.6f), u * .18f, StrokeCap.Round)
    drawLine(Color(0xFFB86A3A), grip(.72f, .66f), grip(1.55f, 1.5f), u * .06f, StrokeCap.Round)
    clipPath(Path().apply { addOval(Rect(c.x - r, c.y - r, c.x + r, c.y + r)) }) {
        scale(BhZoom, BhZoom, c) {
            val bg = sprites.get("bhgarden/$dark/${l.wide}/${s.seed}", size.width.toInt().coerceAtLeast(8), size.height.toInt().coerceAtLeast(8)) { drawBhGarden(BhLay(size, l.wide), s.seed, dark) }
            putSprite(bg, center, size.width, size.height)
            drawBhCovers(l, s, v, sprites, true)
        }
        drawCircle(Color.White.copy(alpha = .18f), r * .4f, c - Offset(r * .4f, r * .4f))
    }
    drawCircle(Color(0xFF3A3A48), r, c, style = Stroke(u * .1f)); drawCircle(Color(0xFFDDE4EE), r - u * .03f, c, style = Stroke(u * .03f))
}

private fun DrawScope.drawBhBook(l: BhLay, s: BugHuntState, v: BhView, sprites: MatchSprites, dark: Boolean) {
    val b = l.book; val u = l.unit; val wanted = BugHunt.wanted(s)
    drawRoundRect(Color.Black.copy(alpha = .14f), b.topLeft + Offset(0f, u * .06f), b.size, CornerRadius(u * .3f))
    drawRoundRect(if (dark) Color(0xFF3A3458) else Color(0xFFFFF7EC), b.topLeft, b.size, CornerRadius(u * .3f))
    if (!l.wide) drawLine((if (dark) Color(0xFF5A5478) else Color(0xFFE8D8C0)), Offset(b.center.x, b.top + u * .1f), Offset(b.center.x, b.bottom - u * .1f), u * .02f)
    for ((n, k) in wanted.withIndex()) {
        val r = l.slot(n, wanted.size); val c = l.bugIcon(r); val got = BugHunt.got(s, k); val full = got >= s.want[k]
        val pop = v.bookPop[k]?.let { (v.t - it).let { e -> if (e in 0f..0.4f) 1f + .3f * sin(e / .4f * PI.toFloat()) else 1f } } ?: 1f
        val dance = (v.t - v.danceAt - n * .15f).let { if (it in 0f..1.2f) sin(it * 14f) * 10f else 0f }
        drawCircle(if (full) Color(0xFFBFF0B0) else (if (dark) Color(0xFF4A4468) else Color(0xFFF2E6D4)), min(r.width, r.height) * .38f * pop, c)
        rotate(dance, c) { scale(pop, pop, c) { if (got == 0) drawBhBugShadow(k, c, min(r.width, r.height) * .33f) else drawBhBug(k, c, min(r.width, r.height) * .33f, v.t + n, false) } }
        // Dots: one for each bug to find, filled in as they arrive.
        val need = s.want[k]; val dotR = min(r.width / (need * 2.6f + 1f), r.height * .085f).coerceAtMost(u * .11f); val y = if (l.wide) r.top + r.height * .8f else r.bottom - r.height * .16f
        for (d in 0 until need) { val x = r.center.x + (d - (need - 1) / 2f) * dotR * 2.6f
            if (d < got) { drawCircle(Color(0xFF4CB04A), dotR, Offset(x, y)); drawCircle(Color.White.copy(alpha = .5f), dotR * .35f, Offset(x - dotR * .3f, y - dotR * .3f)) }
            else drawCircle(if (dark) Color(0xFF8A84A8) else Color(0xFFC8B8A0), dotR, Offset(x, y), style = Stroke(dotR * .35f)) }
        if (full) { val tk = c + Offset(min(r.width, r.height) * .26f, -min(r.width, r.height) * .22f); drawCircle(Color(0xFF4CB04A), u * .1f, tk)
            drawPath(Path().apply { moveTo(tk.x - u * .05f, tk.y); lineTo(tk.x - u * .01f, tk.y + u * .04f); lineTo(tk.x + u * .05f, tk.y - u * .04f) }, Color.White, style = Stroke(u * .03f, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
    }
}

// ==================== COVERS AND BUGS ====================

private fun DrawScope.drawBhCover(kind: Int, c: Offset, r: Float) {
    when (kind) {
        0 -> { val leaf = Path().apply { moveTo(c.x - r * .75f, c.y + r * .1f); cubicTo(c.x - r * .4f, c.y - r * .6f, c.x + r * .5f, c.y - r * .55f, c.x + r * .75f, c.y - r * .05f); cubicTo(c.x + r * .4f, c.y + r * .5f, c.x - r * .4f, c.y + r * .55f, c.x - r * .75f, c.y + r * .1f); close() }
            drawPath(leaf, Brush.linearGradient(listOf(Color(0xFF8ED66A), Color(0xFF3F9A3A)), c - Offset(r, r), c + Offset(r, r)))
            drawLine(Color(0xFF2E7A2E), c + Offset(-r * .85f, r * .14f), c + Offset(r * .7f, -r * .05f), r * .05f, StrokeCap.Round)
            for (k in 0 until 4) { val x = c.x - r * .45f + k * r * .32f; drawLine(Color(0xFF2E7A2E).copy(alpha = .6f), Offset(x, c.y + r * .08f - k * r * .03f), Offset(x + r * .18f, c.y - r * .28f), r * .03f, StrokeCap.Round); drawLine(Color(0xFF2E7A2E).copy(alpha = .6f), Offset(x, c.y + r * .08f - k * r * .03f), Offset(x + r * .16f, c.y + r * .32f), r * .03f, StrokeCap.Round) } }
        1 -> { drawOval(Brush.verticalGradient(listOf(Color(0xFFC8C4D0), Color(0xFF8A8694)), c.y - r * .5f, c.y + r * .5f), Offset(c.x - r * .7f, c.y - r * .48f), Size(r * 1.4f, r * .96f))
            drawOval(Color.White.copy(alpha = .35f), Offset(c.x - r * .45f, c.y - r * .38f), Size(r * .5f, r * .2f)); drawCircle(Color(0xFF7CB85A).copy(alpha = .7f), r * .12f, c + Offset(r * .35f, r * .25f)); drawCircle(Color(0xFF7CB85A).copy(alpha = .6f), r * .08f, c + Offset(r * .5f, r * .15f)) }
        2 -> { for (k in 0 until 8) { val a = k * PI.toFloat() / 4; val pc = c + Offset(cos(a), sin(a)) * (r * .42f); rotate(k * 45f, pc) { drawOval(Color.White, Offset(pc.x - r * .3f, pc.y - r * .16f), Size(r * .6f, r * .32f)) } }
            drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFFFE27A), Color(0xFFFFA62A)), c - Offset(r * .08f, r * .08f), r * .35f), r * .28f, c)
            for (k in 0 until 6) drawCircle(Color(0xFFE8902A), r * .03f, c + Offset(cos(k * 1.05f), sin(k * 1.05f)) * (r * .15f)) }
        3 -> { drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFA87A4A), Color(0xFF6A4A2A)), c.y - r * .32f, c.y + r * .32f), Offset(c.x - r * .8f, c.y - r * .32f), Size(r * 1.6f, r * .64f), CornerRadius(r * .3f))
            for (k in 0 until 3) drawLine(Color(0xFF5A3A1A).copy(alpha = .5f), Offset(c.x - r * .55f + k * r * .4f, c.y - r * .22f), Offset(c.x - r * .35f + k * r * .4f, c.y + r * .2f), r * .03f)
            drawOval(Color(0xFFE8C898), Offset(c.x + r * .62f, c.y - r * .3f), Size(r * .3f, r * .6f)); drawOval(Color(0xFFB88A5A), Offset(c.x + r * .68f, c.y - r * .17f), Size(r * .16f, r * .34f), style = Stroke(r * .025f))
            drawCircle(Color(0xFF7CB85A), r * .1f, c + Offset(-r * .3f, -r * .3f)) }
        else -> { val pot = Path().apply { moveTo(c.x - r * .55f, c.y + r * .45f); lineTo(c.x - r * .38f, c.y - r * .35f); lineTo(c.x + r * .38f, c.y - r * .35f); lineTo(c.x + r * .55f, c.y + r * .45f); close() }
            drawPath(pot, Brush.horizontalGradient(listOf(Color(0xFFE8885A), Color(0xFFC85A2A)), c.x - r * .55f, c.x + r * .55f))
            drawRoundRect(Color(0xFFD86A3A), Offset(c.x - r * .62f, c.y + r * .3f), Size(r * 1.24f, r * .22f), CornerRadius(r * .06f))
            drawCircle(Color(0xFF6A3A1A), r * .07f, c + Offset(0f, -r * .2f)); drawLine(Color.White.copy(alpha = .3f), c + Offset(-r * .3f, -r * .25f), c + Offset(-r * .42f, r * .25f), r * .05f, StrokeCap.Round) }
    }
}

private val BhInk = Color(0xFF2A1830)
private fun DrawScope.bhEyes(c: Offset, r: Float) { for (sd in listOf(-1f, 1f)) { drawCircle(Color.White, r * .3f, c + Offset(sd * r * .32f, 0f)); drawCircle(BhInk, r * .17f, c + Offset(sd * r * .32f, r * .04f)); drawCircle(Color.White, r * .06f, c + Offset(sd * r * .28f, -r * .03f)) } }
private fun DrawScope.bhSmile(c: Offset, r: Float) = drawArc(BhInk, 20f, 140f, false, c - Offset(r * .25f, r * .1f), Size(r * .5f, r * .35f), style = Stroke(r * .08f, cap = StrokeCap.Round))

/** One friendly bug, about [r] in radius, looking up at you. [flap] makes wings beat. */
internal fun DrawScope.drawBhBug(kind: Int, c: Offset, r: Float, t: Float, flap: Boolean) {
    val beat = if (flap) .55f + .45f * abs(sin(t * 22f)) else 1f
    when (kind) {
        0 -> { drawOval(BhInk, Offset(c.x - r * .38f, c.y - r * .85f), Size(r * .76f, r * .55f)); drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFFF6A5A), Color(0xFFD82A2A)), c - Offset(r * .25f, r * .3f), r * 1.2f), r * .78f, c + Offset(0f, r * .1f))
            drawLine(BhInk, c + Offset(0f, -r * .6f), c + Offset(0f, r * .86f), r * .05f); for ((dx, dy) in listOf(-.4f to -.1f, .4f to -.1f, -.35f to .45f, .35f to .45f, -.15f to .2f, .15f to .2f)) drawCircle(BhInk, r * .13f, c + Offset(dx * r, dy * r))
            bhEyes(c + Offset(0f, -r * .62f), r * .5f) }
        1 -> { for (sd in listOf(-1f, 1f)) drawOval(Color(0xFFDDF2FF).copy(alpha = .85f), Offset(c.x + sd * r * .1f - (if (sd < 0) r * .7f else 0f), c.y - r * .95f * beat), Size(r * .7f, r * .75f * beat))
            val body = Path().apply { addOval(Rect(c.x - r * .62f, c.y - r * .5f, c.x + r * .62f, c.y + r * .6f)) }
            drawPath(body, Color(0xFFFFC93C)); clipPath(body) { for (k in 0 until 2) drawRect(BhInk, Offset(c.x - r, c.y + r * (.0f + .3f * k)), Size(r * 2, r * .14f)) }
            drawLine(BhInk, c + Offset(-r * .15f, -r * .45f), c + Offset(-r * .3f, -r * .75f), r * .05f, StrokeCap.Round); drawLine(BhInk, c + Offset(r * .15f, -r * .45f), c + Offset(r * .3f, -r * .75f), r * .05f, StrokeCap.Round)
            bhEyes(c + Offset(0f, -r * .2f), r * .5f); bhSmile(c + Offset(0f, -r * .05f), r * .4f) }
        2 -> { for (sd in listOf(-1f, 1f)) { scale(beat, 1f, c) { drawCircle(Color(0xFFB98BFF), r * .55f, c + Offset(sd * r * .52f, -r * .25f)); drawCircle(Color(0xFFFF8FB0), r * .4f, c + Offset(sd * r * .42f, r * .45f)); drawCircle(Color(0xFFFFE27A), r * .17f, c + Offset(sd * r * .58f, -r * .3f)) } }
            drawRoundRect(BhInk, Offset(c.x - r * .12f, c.y - r * .55f), Size(r * .24f, r * 1.2f), CornerRadius(r * .12f))
            drawLine(BhInk, c + Offset(-r * .05f, -r * .5f), c + Offset(-r * .3f, -r * .95f), r * .04f, StrokeCap.Round); drawLine(BhInk, c + Offset(r * .05f, -r * .5f), c + Offset(r * .3f, -r * .95f), r * .04f, StrokeCap.Round)
            drawCircle(Color.White, r * .07f, c + Offset(-r * .06f, -r * .42f)); drawCircle(Color.White, r * .07f, c + Offset(r * .06f, -r * .42f)) }
        3 -> { drawRoundRect(Color(0xFFB8E08A), Offset(c.x - r * .9f, c.y + r * .2f), Size(r * 1.7f, r * .42f), CornerRadius(r * .2f))
            drawLine(Color(0xFFB8E08A), c + Offset(-r * .7f, r * .25f), c + Offset(-r * .85f, -r * .35f), r * .06f, StrokeCap.Round); drawLine(Color(0xFFB8E08A), c + Offset(-r * .55f, r * .25f), c + Offset(-r * .55f, -r * .35f), r * .06f, StrokeCap.Round)
            drawCircle(BhInk, r * .07f, c + Offset(-r * .85f, -r * .38f)); drawCircle(BhInk, r * .07f, c + Offset(-r * .55f, -r * .38f))
            val sh = c + Offset(r * .2f, -r * .05f); drawCircle(Brush.linearGradient(listOf(Color(0xFFE8B87A), Color(0xFFB8783A)), sh - Offset(r * .6f, r * .6f), sh + Offset(r * .6f, r * .6f)), r * .58f, sh)
            val sp = Path(); for (k in 0..40) { val a = k / 40f * 4.2f * PI.toFloat(); val rr = r * .5f * (1f - k / 44f); val p = sh + Offset(cos(a), sin(a)) * rr; if (k == 0) sp.moveTo(p.x, p.y) else sp.lineTo(p.x, p.y) }
            drawPath(sp, Color(0xFF8A5A2A), style = Stroke(r * .06f, cap = StrokeCap.Round)); bhSmile(c + Offset(-r * .7f, r * .38f), r * .3f) }
        4 -> { for (k in 4 downTo 0) { val p = c + Offset(-r * .7f + k * r * .35f, sin(t * 4f + k) * r * .08f + (if (k == 4) -r * .15f else 0f)); drawCircle(if (k % 2 == 0) Color(0xFF7CD65A) else Color(0xFF5AB84A), r * (if (k == 4) .38f else .3f), p) }
            val h = c + Offset(r * .7f, -r * .15f); drawLine(BhInk, h + Offset(-r * .1f, -r * .3f), h + Offset(-r * .2f, -r * .55f), r * .04f); drawLine(BhInk, h + Offset(r * .1f, -r * .3f), h + Offset(r * .2f, -r * .55f), r * .04f)
            bhEyes(h + Offset(0f, -r * .05f), r * .38f); bhSmile(h + Offset(0f, r * .06f), r * .3f) }
        5 -> { for (k in 0 until 3) for (sd in listOf(-1f, 1f)) drawLine(BhInk, c + Offset((k - 1) * r * .3f, r * .1f), c + Offset((k - 1) * r * .4f + sd * 0f, r * .1f) + Offset(sd * r * .1f, r * .5f), r * .05f, StrokeCap.Round)
            drawCircle(Color(0xFF8A3A2A), r * .3f, c + Offset(-r * .45f, r * .05f)); drawCircle(Color(0xFF9A4A3A), r * .22f, c + Offset(0f, 0f)); val h = c + Offset(r * .45f, -r * .1f); drawCircle(Color(0xFFA85A4A), r * .32f, h)
            drawLine(BhInk, h + Offset(0f, -r * .25f), h + Offset(r * .2f, -r * .6f), r * .04f, StrokeCap.Round); drawLine(BhInk, h + Offset(-r * .1f, -r * .25f), h + Offset(-r * .15f, -r * .6f), r * .04f, StrokeCap.Round); bhEyes(h, r * .4f) }
        6 -> { drawOval(Brush.linearGradient(listOf(Color(0xFF3AC8B0), Color(0xFF2A6AC8)), c - Offset(r * .6f, r * .6f), c + Offset(r * .6f, r * .6f)), Offset(c.x - r * .58f, c.y - r * .5f), Size(r * 1.16f, r * 1.3f))
            drawLine(Color(0xFF1A3A6A), c + Offset(0f, -r * .4f), c + Offset(0f, r * .8f), r * .04f); drawOval(Color.White.copy(alpha = .4f), Offset(c.x - r * .4f, c.y - r * .3f), Size(r * .25f, r * .5f))
            drawCircle(Color(0xFF1A3A6A), r * .32f, c + Offset(0f, -r * .55f)); bhEyes(c + Offset(0f, -r * .6f), r * .45f) }
        7 -> { drawLine(Color(0xFF4A9A2A), c + Offset(-r * .1f, r * .1f), c + Offset(-r * .7f, -r * .35f), r * .08f, StrokeCap.Round); drawLine(Color(0xFF4A9A2A), c + Offset(-r * .7f, -r * .35f), c + Offset(-r * .9f, r * .5f), r * .06f, StrokeCap.Round)
            drawOval(Color(0xFF8ED66A), Offset(c.x - r * .75f, c.y - r * .25f), Size(r * 1.4f, r * .55f)); drawOval(Color(0xFF6AB84A), Offset(c.x - r * .5f, c.y - r * .32f), Size(r * .9f, r * .3f))
            val h = c + Offset(r * .62f, -r * .15f); drawCircle(Color(0xFF8ED66A), r * .3f, h); drawLine(Color(0xFF4A9A2A), h + Offset(0f, -r * .2f), h + Offset(r * .2f, -r * .8f), r * .03f); bhEyes(h + Offset(0f, -r * .05f), r * .38f) }
        8 -> { for (sd in listOf(-1f, 1f)) for (k in 0 until 2) { val y = c.y - r * .25f + k * r * .3f; drawOval(Color(0xFFBFE6FF).copy(alpha = .8f), Offset(if (sd < 0) c.x - r * .95f * beat else c.x + r * .08f, y - r * .12f), Size(r * .88f * beat, r * .26f)) }
            drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF3AA8E0), Color(0xFF2A6AC8)), c.y - r * .4f, c.y + r), Offset(c.x - r * .1f, c.y - r * .3f), Size(r * .2f, r * 1.25f), CornerRadius(r * .1f))
            drawCircle(Color(0xFF3AA8E0), r * .26f, c + Offset(0f, -r * .45f)); bhEyes(c + Offset(0f, -r * .48f), r * .45f) }
        else -> { val wp = Path(); for (k in 0..20) { val x = c.x - r * .8f + k * r * .08f; val y = c.y + r * .2f + sin(t * 3f + k * .5f) * r * .12f; if (k == 0) wp.moveTo(x, y) else wp.lineTo(x, y) }
            drawPath(wp, Color(0xFFFF9AB0), style = Stroke(r * .34f, cap = StrokeCap.Round)); drawPath(wp, Color(0xFFFFC0D0).copy(alpha = .6f), style = Stroke(r * .1f, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(r * .05f, r * .15f))))
            val h = Offset(c.x + r * .8f, c.y + r * .2f + sin(t * 3f + 10f) * r * .12f); drawCircle(Color(0xFFFF9AB0), r * .24f, h); bhEyes(h + Offset(0f, -r * .05f), r * .36f) }
    }
}

/** A bug not found yet: a soft grey outline to look for. */
private fun DrawScope.drawBhBugShadow(kind: Int, c: Offset, r: Float) {
    val box = Rect(c.x - r * 1.3f, c.y - r * 1.3f, c.x + r * 1.3f, c.y + r * 1.3f)
    drawContext.canvas.saveLayer(box, Paint()); drawBhBug(kind, c, r, 0f, false); drawRect(Color(0xFF9A8AA8).copy(alpha = .55f), box.topLeft, box.size, blendMode = BlendMode.SrcIn); drawContext.canvas.restore()
}

// ==================== GROWN-UPS ====================

@Composable
private fun BhGrownUps(open: Boolean, store: TopGamesStore, game: VaultGame, endless: Boolean, daily: Boolean, onClose: () -> Unit) {
    if (!open) return
    Box(Modifier.fillMaxSize().background(Color(0xFF140A1E).copy(alpha = .55f)).then(com.topgames.ui.SwallowTaps), contentAlignment = Alignment.Center) {
        Surface(Modifier.safeDrawingPadding().padding(18.dp).widthIn(max = 460.dp).fillMaxWidth(), shape = RoundedCornerShape(30.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 12.dp, border = BorderStroke(1.dp, Look.Edge)) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("For grown-ups", fontSize = 22.sp, lineHeight = 26.sp, fontWeight = FontWeight.Black)
                        Text("The bug book shows with dots how many of each bug to find. Nothing can go wrong; any cover can be lifted or put back.", color = Look.InkSoft, fontSize = 14.sp, lineHeight = 18.sp)
                    }
                    Surface(onClick = onClose, modifier = Modifier.size(44.dp).semantics { contentDescription = "Close" }, shape = CircleShape, color = Look.CreamDeep) { Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Close, null, Modifier.size(22.dp), tint = Look.Accent) } }
                }
                if (!daily) {
                    Text("Play", color = Look.InkSoft, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    B5ModePills(listOf("Levels", "Endless gardens"), if (endless) 1 else 0) { i -> if ((i == 1) != endless) { store.playTap(); store.setEndless(game.id, i == 1); onClose() } }
                }
            }
        }
    }
}

// ==================== GUIDE AND COVER ====================

private fun DrawScope.bhDemo(s: BugHuntState, t: Float, v: BhView = BhView()) {
    val l = BhLay(size, false); v.t = t; val sprites = MatchSprites()
    drawBhGarden(l, s.seed, false); drawBhCovers(l, s, v, sprites, false); drawBhLens(l, s, v, sprites, false); drawBhBook(l, s, v, sprites, false)
}
private val BhGuideGarden by lazy { BugHunt.new(2, false, 21) }

internal val BugHuntGuide = arcadeGuide(
    GuidePage("Look under things", "Tap a leaf, a stone or a flower pot to look under it.", 3f) { t, _ ->
        val s0 = BhGuideGarden; val i = s0.covers.indexOfFirst { it.bug >= 0 }.coerceAtLeast(0); val v = BhView()
        val s = if (t > 1.1f) BugHunt.lift(s0, i) else s0; if (t > 1.1f) v.liftAt[i] = 1.1f
        bhDemo(s, t, v); val l = BhLay(size, false); drawFinger(l.at(s0.covers[i]) + Offset(l.unit * .2f, l.unit * .3f), l.unit * .7f, 1f - soft(t, 2.4f, 2.9f), (t % 1.1f) > .8f && t < 1.2f)
    },
    GuidePage("Fill the bug book", "Each bug you find hops into the book. The dots show how many to find.", 3f) { t, _ ->
        var s = BhGuideGarden; val idx = s.covers.indices.filter { s.covers[it].bug >= 0 && s.want[s.covers[it].bug] > 0 }; val v = BhView()
        val n = (t / .9f).toInt().coerceAtMost(idx.size); for (k in 0 until n) { s = BugHunt.lift(s, idx[k]); v.liftAt[idx[k]] = -5f }; v.bookPop[s.covers[idx[(n - 1).coerceAtLeast(0)]].bug] = n * .9f
        bhDemo(s, t, v)
    },
    GuidePage("The magnifying glass", "Drag the magnifying glass over the garden to see what hides underneath.", 3.2f) { t, _ ->
        val v = BhView(); val e = calmEase((t % 3.2f) / 3.2f, .1f, .9f); v.lens = Offset(.2f + .6f * e, .3f + .35f * sin(e * PI.toFloat())); v.lensHeld = true
        bhDemo(BhGuideGarden, t, v); val l = BhLay(size, false); val c = Offset(l.garden.left + v.lens.x * l.garden.width, l.garden.top + v.lens.y * l.garden.height); drawFinger(c + Offset(l.unit * .1f, l.unit * .2f), l.unit * .7f, 1f, true)
    },
    GuidePage("Put it back", "Tap a lifted leaf or stone to put it back. Nothing can go wrong!", 3f) { t, _ ->
        val s0 = BhGuideGarden; val i = s0.covers.indexOfFirst { it.bug < 0 }.coerceAtLeast(0); val v = BhView()
        val s = if (t < 1.4f) BugHunt.lift(s0, i) else BugHunt.lower(BugHunt.lift(s0, i), i); if (t >= 1.4f) v.lowerAt[i] = 1.4f
        bhDemo(s, t, v); val l = BhLay(size, false); drawFinger(bhAside(l, s0.covers[i], i), l.unit * .7f, 1f, t in 1.1f..1.4f)
    }
)

internal val BugHuntCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    val w = size.width; val h = size.height; val m = min(w, h)
    clipRect(0f, 0f, w, h) {
        drawRect(Brush.verticalGradient(listOf(Color(0xFFB8E68E), Color(0xFF7CC45A)), 0f, h), Offset.Zero, size)
        for (k in 0 until 30) { val p = Offset(w * scatter(k, 3), h * scatter(k, 5)); for (b in -1..1) drawLine(Color(0xFF5AA048), p, p + Offset(b * m * .03f, -m * .08f), m * .012f, StrokeCap.Round) }
        drawBhCover(0, Offset(w * .22f, h * .62f), m * .4f)
        rotate(-30f, Offset(w * .82f, h * .4f)) { drawBhCover(1, Offset(w * .82f, h * .4f), m * .3f) }
        drawBhBug(3, Offset(w * .8f, h * .78f), m * .18f, 0f, false)
        drawBhBug(2, Offset(w * .38f, h * .2f), m * .16f, 0f, false)
        val c = Offset(w * .55f, h * .52f); val r = m * .3f
        drawLine(Color(0xFF8A4A2A), c + Offset(r * .7f, r * .7f), c + Offset(r * 1.35f, r * 1.35f), m * .08f, StrokeCap.Round)
        drawCircle(Color(0xFFEAF6FF).copy(alpha = .5f), r, c); drawBhBug(0, c, m * .2f, 0f, false); drawCircle(Color(0xFF3A3A48), r, c, style = Stroke(m * .045f))
    }
}
