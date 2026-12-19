package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.currentEpochDay
import com.topgames.core.games.ThreePick
import com.topgames.core.games.ThreeTile
import com.topgames.core.games.ThreeTiles
import com.topgames.core.games.ThreeTilesState
import com.topgames.ui.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

private val ThreeTints = listOf(0xFFF2485C, 0xFFE0314A, 0xFFFFD23E, 0xFF9447CF, 0xFFFF6B66, 0xFFB7D84A, 0xFFFF9A22, 0xFFF0608F, 0xFFFFFFFF, 0xFFF590C1, 0xFFFFC21F, 0xFFF0805A, 0xFFD9A468, 0xFFFF8A4A, 0xFFE8602C, 0xFF5CC46A, 0xFF3FA97A, 0xFFE8483E, 0xFFC98A4A, 0xFF4F8CE8, 0xFF5B78DA, 0xFF58B56A, 0xFFE8483E, 0xFF32B4B0).map { Color(it) }

/** Places and sizes: the pile above (or beside) a wooden rack with seven places. */
private class ThreeLayout(val size: Size, val wide: Boolean, across: Int, deep: Int) {
    val slot = if (wide) size.height / 7.5f else size.width / 7.36f
    val rackArea = if (wide) Size(slot * 1.36f, size.height - slot * .12f) else Size(size.width, slot * 1.42f)
    val rackAt = if (wide) Offset(size.width - rackArea.width, 0f) else Offset(0f, size.height - rackArea.height - slot * .12f)
    private val room = if (wide) Size(rackAt.x - slot * .25f, size.height) else Size(size.width, rackAt.y - slot * .22f)
    private val c = across / ThreeTiles.S.toFloat(); private val r = deep / ThreeTiles.S.toFloat()
    val s = minOf(room.width / (c + .12f), room.height / (r + .62f), maxOf(size.width, size.height) * (if (wide) .150f else .160f))
    private val at = Offset((room.width - c * s) / 2, (room.height - r * s) / 2 + s * .10f)
    fun tile(t: ThreeTile) = at + Offset((t.x / ThreeTiles.S.toFloat() + .5f) * s, (t.y / ThreeTiles.S.toFloat() + .5f) * s - t.z * s * .055f)
    fun place(i: Int, n: Int): Offset { val step = if (n > 7) slot * 7 / n else slot; val k = (i + .5f) * step; return if (wide) rackAt + Offset(rackArea.width / 2, slot * .19f + k) else rackAt + Offset(slot * .18f + k, rackArea.height * .455f) }
    val small = slot * .90f
}

/** A tile on its way. It always glides towards where it belongs, so taps never have to wait for each other. */
private class ThreeMote(val tile: ThreeTile) {
    var p = Offset.Zero; var v = Offset.Zero; var s = 1f; var vs = 0f; var to = Offset.Zero; var ts = 1f
    var wait = 0f; var shade = 0f; var shadeTo = 0f; var top = false; var shake = 0f; var press = 0f; var pressed = false; var seen = 1f; var kind = tile.kind; var turn = 0f; var nextKind = tile.kind
    fun step(dt: Float): Boolean {
        if (wait > 0f) { wait -= dt; return true }
        if (seen < 1f) seen = (seen + dt * 6f).coerceAtMost(1f)
        val k = if (top) 210f else 330f; val d = if (top) 24f else 31f
        v += ((to - p) * k - v * d) * dt; p += v * dt; vs += ((ts - s) * k - vs * d) * dt; s += vs * dt
        shade += (shadeTo - shade) * (dt * 9f).coerceAtMost(1f); press += ((if (pressed) 1f else 0f) - press) * (dt * 24f).coerceAtMost(1f)
        if (shake > 0f) shake = (shake - dt * 2.8f).coerceAtLeast(0f)
        if (turn > 0f) { val was = turn; turn = (turn - dt * 3.4f).coerceAtLeast(0f); if (was > .5f && turn <= .5f) kind = nextKind }
        // A relayout may settle the spring before the entrance fade has finished.
        val still = seen >= 1f && (to - p).getDistance() < .4f && v.getDistance() < 8f && abs(ts - s) < .3f && abs(shadeTo - shade) < .01f && shake == 0f && turn == 0f && abs(press - (if (pressed) 1f else 0f)) < .01f
        if (still) { p = to; s = ts; v = Offset.Zero; vs = 0f; shade = shadeTo; top = false }
        return !still
    }
}

private class ThreePop(val ids: List<Int>, val points: Int, val run: Int, var wait: Float)

private fun DrawScope.putThree(sprites: MatchSprites, px: Int, m: ThreeMote, still: Boolean) {
    val w = (px * 1.24f).roundToInt(); val h = (px * 1.36f).roundToInt(); val mid = Offset(px * .58f, px * .56f)
    val light = sprites.get("tile${m.kind}", w, h) { drawThreeTile(mid, px.toFloat(), m.kind, lifted = true) }
    val k = m.s / px * (1f + .06f * m.press); val o = Offset(w / 2f - mid.x, h / 2f - mid.y) * k
    val c = m.p + Offset(sin(m.shake * 22f) * m.shake * m.s * .09f, -m.press * m.s * .07f)
    val flip = if (m.turn > 0f) abs(2 * m.turn - 1f).coerceAtLeast(.03f) else 1f
    fun paint() {
        if (m.shade < .99f) putSprite(light, c + o, w * k * flip, h * k, m.seen)
        if (m.shade > .01f) { val plain = sprites.get("plain${m.kind}", w, h) { drawThreeTile(mid, px.toFloat(), m.kind) }; val dark = sprites.get("dark${m.kind}", w, h) { drawImage(plain, colorFilter = ThreeShade) }; putSprite(dark, c + o, w * k * flip, h * k, m.shade * m.seen) }
    }
    paint()
}

@Composable
internal fun ThreeTilesGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { ThreeTilesBoard(game, state, store, endless) }
}

@Composable
private fun ThreeTilesBoard(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey
    val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<ThreeTilesState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.total > 0 }
    var now by remember(session) { mutableStateOf(saved ?: ThreeTiles.new(level, if (state.dailyModeActive) currentEpochDay().toInt() else Random.nextInt(1, 1_000_000), endless)) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current
    val sparks = remember(session) { Sparks() }; val sprites = remember { MatchSprites() }
    var area by remember(session) { mutableStateOf(IntSize.Zero) }; var wideNow by remember(session) { mutableStateOf(false) }
    val motes = remember(session) { HashMap<Int, ThreeMote>() }; val shelf = remember(session) { ArrayList<Int>() }; val pops = remember(session) { ArrayList<ThreePop>() }
    var moving by remember(session) { mutableStateOf(false) }; var tick by remember(session) { mutableLongStateOf(0L) }
    var cheer by remember(session) { mutableStateOf<String?>(null) }; var cheering by remember(session) { mutableStateOf<Job?>(null) }
    var fresh by remember(session) { mutableStateOf(saved == null) }
    val alarm = remember(session) { Animatable(0f) }
    fun shout(text: String) { cheering?.cancel(); cheering = scope.launch { cheer = text; delay(1000); cheer = null } }
    fun layout() = ThreeLayout(Size(area.width.toFloat(), area.height.toFloat()), wideNow, now.wide, now.high)

    /** Tells every tile on screen where it belongs now. */
    fun aim(jump: Boolean = false) {
        if (area.width == 0) return
        val lay = layout(); val open = ThreeTiles.free(now.board).map { it.id }.toSet()
        for (t in now.board) motes.getOrPut(t.id) { ThreeMote(t) }.let { m -> m.to = lay.tile(t); m.ts = lay.s; m.shadeTo = if (t.id in open) 0f else 1f }
        shelf.forEachIndexed { i, id -> motes[id]?.let { m -> m.to = lay.place(i, shelf.size); m.ts = lay.small; m.shadeTo = 0f } }
        val here = now.board.map { it.id }.toSet() + shelf; motes.keys.retainAll(here)
        if (jump) motes.values.forEach { it.p = it.to; it.s = it.ts; it.v = Offset.Zero; it.vs = 0f; it.shade = it.shadeTo; it.wait = 0f; it.seen = 1f }
        moving = true; tick++
    }
    /** Puts the whole pile on screen; a new one rains down layer by layer. */
    fun lay(rain: Boolean) {
        motes.clear(); shelf.clear(); pops.clear(); now.rack.forEach { shelf += it.id; motes[it.id] = ThreeMote(it) }; aim(jump = true)
        if (rain) { val top = now.board.maxOfOrNull { it.z } ?: 0
            motes.values.forEach { m -> m.p = m.to - Offset(0f, area.height * .55f); m.wait = m.tile.z * .10f + abs(m.tile.x - now.wide / 2) * .0022f + m.tile.y * .0016f; m.seen = 0f; m.shade = 0f }
            scope.launch { for (z in 0..top.coerceAtMost(5)) { delay(if (z == 0) 260 else 105); store.playClip("tile_set.wav", z, .55f) } } }
    }
    LaunchedEffect(area, wideNow, session) { if (area.width > 0) { if (motes.isEmpty()) { lay(fresh); fresh = false } else aim(jump = true) } }

    fun checkEnd() {
        if (finished) return
        if (ThreeTiles.won(now)) {
            if (endless) scope.launch { shout("Pile ${now.pile} cleared!"); store.playClip("castle_build.wav", 4, .6f); delay(650); if (ThreeTiles.won(now)) { now = ThreeTiles.next(now); lay(true) } }
            else { finished = true; scope.launch { delay(620); store.recordVaultWin(game, now.score, "Pile cleared!", ThreeTiles.stars(now)) } }
        } else if (ThreeTiles.lost(now)) { finished = true; scope.launch { delay(900); if (endless) store.updateVaultBestScore(game, now.score); store.recordVaultLoss(game, "The rack is full", if (endless) "You scored ${grouped(now.score)}" else "Keep one or two places open and look for pairs first") } }
        else if (ThreeTiles.full(now)) { store.showToast("The rack is full. Use Undo or Match."); scope.launch { alarm.snapTo(1f); alarm.animateTo(0f, tween(1500)) } }
    }
    LaunchedEffect(session) { delay(900); if (pops.isEmpty()) checkEnd() }

    // Runs only while a tile is on its way.
    LaunchedEffect(session, moving) {
        if (!moving) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (moving) withFrameNanos { t ->
            val dt = ((t - last) / 1e9f).coerceIn(0f, .034f); last = t; var busy = false
            repeat(2) { busy = false; motes.values.forEach { if (it.step(dt / 2)) busy = true } }
            val due = pops.filter { p -> p.wait -= dt; p.wait <= 0f }
            if (due.isNotEmpty()) {
                pops.removeAll(due.toSet())
                for (p in due) {
                    val spots = p.ids.mapNotNull { motes[it] }; val mid = spots.fold(Offset.Zero) { a, m -> a + m.p } / spots.size.coerceAtLeast(1).toFloat()
                    for (m in spots) { sparks.burst(m.p, ThreeTints[m.kind], m.s, 8); sparks.burst(m.p, Color(0xFFFFF1D6), m.s, 4, .8f); val from = m.p; val k = m.kind; val s = m.s; sparks.fly(from, matchMix(from, mid, .7f) - Offset(0f, s * .55f), .26f, bend = 0f) { q, u -> scale(1f + .25f * u, 1f + .25f * u, q) { drawThreeMotif(k, q, s * .74f * (1f - u * u * .9f)) } } }
                    sparks.say("+${p.points}", mid - Offset(0f, layout().slot * .7f), big = p.run >= 3); shelf.removeAll(p.ids.toSet()); p.ids.forEach { motes.remove(it) }
                    store.playClip("tile_trio.wav", (p.run - 1).coerceIn(0, 7)); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    if (p.run == 3) shout("Lovely!") else if (p.run == 5) shout("Wonderful!") else if (p.run > 5 && p.run % 3 == 0) shout("${p.run} in a row!")
                }
                aim(); busy = true; if (pops.isEmpty()) checkEnd()
            }
            tick = t; if (!busy && pops.isEmpty()) moving = false
        }
    }

    fun take(hit: ThreePick, from: List<Int>) {
        now = hit.state
        for (id in from) { val m = motes[id] ?: continue; m.top = true; m.pressed = false; val after = shelf.indexOfLast { o -> motes[o]?.kind == m.kind && pops.none { o in it.ids } }; shelf.add(if (after >= 0) after + 1 else shelf.size, id) }
        if (hit.popped.isNotEmpty()) pops += ThreePop(hit.popped.map { it.id }, hit.points, hit.state.run, if (from.size > 1) .46f else .34f)
        aim(); if (endless) store.updateVaultBestScore(game, now.score)
        if (hit.popped.isEmpty() && ThreeTiles.full(now)) checkEnd()
    }
    fun tap(t: ThreeTile) {
        if (finished) return
        if (!ThreeTiles.isFree(now.board, t)) { motes[t.id]?.shake = 1f; moving = true; store.playClip("tile_set.wav", -4, .5f); return }
        if (ThreeTiles.full(now)) { checkEnd(); return }
        val hit = ThreeTiles.pick(now, t.id) ?: return
        store.playClip("tile_lift.wav", (now.rack.count { it.kind == t.kind }) * 2); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        take(hit, listOf(t.id)); scope.launch { delay(250); if (hit.popped.isEmpty()) store.playClip("tile_set.wav", 0, .6f) }
    }

    val current by rememberUpdatedState(now); val locked by rememberUpdatedState(finished)
    MatchTable(
        slim = .62f, stout = .86f, wide = 1.16f,
        top = { m, _ ->
            if (endless) GoalCard(m, "Endless  ·  Pile ${now.pile}", grouped(now.score), 1f - now.board.size / now.total.toFloat(), grouped(maxOf(store.statsFor(game).bestScore, now.score)), "best")
            else GoalCard(m, "Level $level  ·  Clear the pile", "${now.board.size} ${if (now.board.size == 1) "tile" else "tiles"} left", 1f - now.board.size / now.total.toFloat(), grouped(now.score), "points")
        },
        tools = { m, wide ->
            ToolGrid(m, wide,
                { ToolTile(it, Icons.AutoMirrored.Rounded.Undo, "Undo", now.undos, ready = now.order.isNotEmpty() && !finished && pops.isEmpty()) { val id = now.order.last(); now = ThreeTiles.undo(now); shelf.remove(id); motes[id]?.top = true; store.playClip("clay_slide.wav"); aim() } },
                { ToolTile(it, Icons.Rounded.AutoFixHigh, "Match", now.magnets, ready = now.board.isNotEmpty() && !finished) { ThreeTiles.magnet(now)?.let { hit -> val pulled = hit.popped.map { t -> t.id }.filter { id -> id !in shelf }; store.playClip("tile_lift.wav", 5); take(hit, pulled) } } },
                { ToolTile(it, Icons.Rounded.Shuffle, "Shuffle", now.shuffles, ready = now.board.size > 1 && !finished) {
                    val next = ThreeTiles.shuffle(now)
                    if (next == null) store.showToast("Shuffling would not help now. Use Undo or Match.")
                    else { now = next; store.playClip("clay_slide.wav", 2); next.board.forEachIndexed { i, t -> motes[t.id]?.let { mo -> mo.nextKind = t.kind; mo.turn = 1f + (i % 9) * .05f } }; aim() }
                } },
                { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !finished) })
        }
    ) { wide ->
        LaunchedEffect(wide) { wideNow = wide }
        Canvas(
            Modifier.fillMaxSize().onSizeChanged { area = it }.semantics { contentDescription = "Pile of ${now.board.size} tiles. The rack holds ${now.rack.size} of 7: ${now.rack.joinToString { ThreeTileNames[it.kind] }}" }
                .pointerInput(session) {
                    awaitEachGesture {
                        val down = awaitFirstDown(); if (locked || area.width == 0) return@awaitEachGesture
                        down.consume(); val lay = layout(); val board = current.board
                        fun miss(t: ThreeTile) = (lay.tile(t) - down.position).let { maxOf(abs(it.x), abs(it.y)) / lay.s }
                        val direct = board.filter { miss(it) < .5f }.maxByOrNull { it.z }
                        val t = direct?.takeIf { ThreeTiles.isFree(board, it) } ?: ThreeTiles.free(board).filter { miss(it) < if (direct == null) .85f else .58f }.minByOrNull(::miss) ?: direct ?: return@awaitEachGesture
                        motes[t.id]?.pressed = true; moving = true
                        var inside = true
                        try {
                            while (true) {
                                val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
                                ch.consume()
                                if ((ch.position - down.position).getDistance() >= lay.s * .9f) inside = false
                                if (!ch.pressed) break
                            }
                        } finally {
                            motes[t.id]?.pressed = false
                            moving = true
                        }
                        if (inside) tap(t)
                    }
                }
        ) {
            tick; if (area.width == 0) return@Canvas
            val lay = ThreeLayout(size, wide, now.wide, now.high)
            drawRack(lay, now.rack.size, alarm.value)
            val px = lay.s.roundToInt().coerceAtLeast(8); val order = now.board.sortedWith(compareBy({ it.z }, { it.y }, { it.x }))
            for (t in order) motes[t.id]?.let { if (!it.top) putThree(sprites, px, it, true) }
            for (id in shelf) motes[id]?.let { if (!it.top) putThree(sprites, px, it, true) }
            motes.values.filter { it.top }.sortedBy { it.tile.z }.forEach { putThree(sprites, px, it, false) }
        }
        SparkLayer(sparks, Modifier.fillMaxSize()); Cheer(cheer)
    }
}

private fun DrawScope.drawRack(lay: ThreeLayout, held: Int, alarm: Float) {
    val u = lay.slot
    drawRoundRect(Color(0x33200A28), lay.rackAt + Offset(u * .05f, u * .16f), lay.rackArea, CornerRadius(u * .30f))
    drawWood(lay.rackAt, lay.rackArea, u * .30f, MatchWood.Walnut, 11, upright = lay.wide, foot = u * .10f)
    for (i in 0 until 7) { val c = lay.place(i, 7); val w = u * .90f; drawHollow(c - Offset(w / 2, w / 2 - u * .03f), Size(w, w * 1.06f), u * .18f, MatchWood.Walnut, .46f) }
    val near = if (held >= 6) .75f else if (held == 5) .30f else 0f
    if (near > 0f || alarm > 0f) drawRoundRect(Color(0xFFFF7A4A).copy(alpha = (near * .8f + alarm * abs(sin(alarm * 3f * PI.toFloat()))).coerceIn(0f, 1f)), lay.rackAt, lay.rackArea, CornerRadius(u * .30f), style = Stroke(u * .07f))
}

// ==================== HOW TO PLAY ====================

private fun DrawScope.guideRack(u: Float, y: Float): (Int) -> Offset {
    val x = size.width / 2 - u * 3.5f
    drawWood(Offset(x - u * .18f, y - u * .68f), Size(u * 7.36f, u * 1.42f), u * .3f, MatchWood.Walnut, 11, foot = u * .10f)
    for (i in 0 until 7) drawHollow(Offset(x + (i + .05f) * u, y - u * .42f), Size(u * .9f, u * .95f), u * .18f, MatchWood.Walnut, .46f)
    return { Offset(x + (it + .5f) * u, y) }
}
private fun DrawScope.guideTile(c: Offset, s: Float, kind: Int, dark: Boolean = false, k: Float = 1f) { if (k > .02f) scale(k, k, c) { drawThreeTile(c, s, kind); if (dark) drawRoundRect(Color(0x4A5A2A10), c - Offset(s * .48f, s * .48f), Size(s * .955f, s * .955f + s * THREE_DEPTH), CornerRadius(s * .19f)) } }

internal val ThreeTilesGuide = listOf(
    GuidePage("Tap a tile", "Every tile you tap moves down to the rack. The rack has seven places.", 3.2f) { t, _ ->
        val u = size.width / 8f; val at = guideRack(u, size.height * .83f); val s = size.width * .185f; val top = Offset(size.width / 2, size.height * .30f)
        for (i in -1..1) guideTile(top + Offset(i * s, s * .55f), s, listOf(7, 2, 18)[i + 1], i != 2 && t < 1.2f)
        guideTile(at(0), u * .9f, 1); val k = matchEase(t, .9f, 1.5f); val c = matchMix(top, at(1), k) - Offset(0f, matchBump(k) * u); guideTile(c, matchMix(s, u * .9f, k), 0)
        drawFinger(top + Offset(s * .15f, s * .25f), u * 1.25f, 1f - matchEase(t, 1.2f, 1.6f), pressed = t in .55f..1.1f)
    },
    GuidePage("Three the same vanish", "Equal tiles slide together in the rack. Three of them pop and make room.", 3.2f) { t, _ ->
        val u = size.width / 8f; val at = guideRack(u, size.height * .80f); val k = matchEase(t, .5f, 1.1f); val gone = matchEase(t, 1.4f, 1.75f); val top = Offset(size.width / 2, size.height * .28f)
        val shift = matchEase(t, .7f, 1.1f) * (1f - matchEase(t, 1.7f, 2.1f) * 1f) - matchEase(t, 1.7f, 2.1f) * 2f
        guideTile(at(0), u * .9f, 8, k = 1f - gone); guideTile(at(1), u * .9f, 8, k = 1f - gone); guideTile(at(2) + Offset(u * shift, 0f), u * .9f, 19)
        guideTile(matchMix(top, at(2), k), matchMix(u * 1.7f, u * .9f, k), 8, k = 1f - gone)
        if (gone > 0f && gone < 1f) for (i in 0 until 12) { val a = i * 30f * PI.toFloat() / 180f; drawCircle(Color(0xFFFFE79A).copy(alpha = 1f - gone), u * .09f, at(1) + Offset(kotlin.math.cos(a), sin(a)) * (u * (.4f + gone * 1.4f))) }
    },
    GuidePage("Free the dark tiles", "Dark tiles still lie under others. Take the ones on top and they light up.", 3.4f) { t, _ ->
        val s = size.width * .24f; val m = Offset(size.width / 2, size.height * .56f); val k = matchEase(t, 1.0f, 1.7f); val dark = t < 1.35f
        guideTile(m + Offset(-s * .52f, 0f), s, 10, dark); guideTile(m + Offset(s * .52f, 0f), s, 13, dark)
        if (k < 1f) guideTile(m + Offset(0f, -s * .42f) + Offset(size.width * .55f * k, -size.height * .5f * k), s, 5)
        drawFinger(m + Offset(s * .1f, -s * .15f), s * .8f, 1f - matchEase(t, 1.1f, 1.4f), pressed = t in .6f..1.0f)
    },
    GuidePage("Keep some places open", "If all seven places fill up, use Undo, or Match to pull out a whole trio for you.", 3.6f) { t, _ ->
        val u = size.width / 8f; val at = guideRack(u, size.height * .64f); val kinds = listOf(0, 2, 2, 7, 12, 17, 22); val n = (t / .28f).toInt().coerceAtMost(7); val back = matchEase(t, 2.5f, 2.9f)
        for (i in 0 until n) { val drop = matchEase(t, i * .28f, i * .28f + .22f); val lift = if (i == 6) back else 0f; guideTile(at(i) - Offset(0f, u * (1.6f * (1f - drop) + 2.4f * lift)), u * .9f, kinds[i], k = (.4f + .6f * drop) * (1f - lift * .2f)) }
        if (t in 2.0f..2.6f) drawRoundRect(Color(0xFFFF7A4A).copy(alpha = matchBump((t - 2.0f) / .6f)), Offset(size.width / 2 - u * 3.68f, size.height * .64f - u * .68f), Size(u * 7.36f, u * 1.42f), CornerRadius(u * .3f), style = Stroke(u * .09f))
    }
)

internal val ThreeTilesCover: DrawScope.(androidx.compose.ui.text.TextMeasurer) -> Unit = {
    val u = minOf(size.width, size.height) * .86f; val c = Offset(size.width / 2, size.height / 2); val s = u * .46f
    rotate(-9f, c + Offset(-s * .62f, s * .40f)) { drawThreeTile(c + Offset(-s * .66f, s * .38f), s, 2) }
    rotate(8f, c + Offset(s * .62f, s * .40f)) { drawThreeTile(c + Offset(s * .66f, s * .38f), s, 19) }
    rotate(-2f, c) { drawThreeTile(c + Offset(0f, -s * .40f), s * 1.06f, 0) }
}
