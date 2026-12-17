package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private const val ColourGrabPi = PI.toFloat()
private val ColourGrabPaints = listOf(Color(0xFFE8423C), Color(0xFF2F7DE0), Color(0xFF2FAE62), Color(0xFFF2B01F))
private val ColourGrabFriendNames = listOf("Red", "Blue", "Green", "Gold")
private val ColourGrabBotNames = listOf("You", "Mo", "Ivy", "Rex")
private enum class ColourGrabStage { READY, COUNT, PLAY, OVER }

/** The canvas in the middle and a paint pot for each painter in the corner bands: above and below upright, at the sides lying down. */
private class ColourGrabLayout(val size: Size) {
    val wide = size.width > size.height * 1.05f
    val cell: Float; val grid: Rect; val band: Float
    init {
        if (!wide) { band = size.height * .13f; cell = min(size.width / ColourGrab.W, (size.height - 2 * band) / ColourGrab.H) }
        else { band = size.width * .16f; cell = min((size.width - 2 * band) / ColourGrab.W, size.height / ColourGrab.H) }
        val gw = cell * ColourGrab.W; val gh = cell * ColourGrab.H; grid = Rect(Offset((size.width - gw) / 2, (size.height - gh) / 2), Size(gw, gh))
    }
    fun at(x: Float, y: Float) = Offset(grid.left + x * cell, grid.top + y * cell)
    /** The paint pot each painter taps: in its own corner, off the canvas. */
    fun pad(p: Int): Rect {
        val lower = p == 0 || p == 2; val left = p == 0 || p == 3
        return if (!wide) { val w = size.width / 2; Rect(Offset(if (left) 0f else w, if (lower) size.height - band else 0f), Size(w, band)) }
        else { val h = size.height / 2; Rect(Offset(if (left) 0f else size.width - band, if (lower) h else 0f), Size(band, h)) }
    }
    fun turn(p: Int) = if (p == 1 || p == 3) 180f else 0f
    fun seatAt(q: Offset, seats: Int) = (0 until seats).firstOrNull { pad(it).contains(q) }
}

private class ColourGrabBlob(val p: Int, val fromX: Float, val fromY: Float, val toX: Int, val toY: Int, val at: Float)

private class ColourGrabScene {
    var clock = 0f; var time = 0f; var since = 0f; val motes = Motes(300)
    val paintAt = FloatArray(ColourGrab.W * ColourGrab.H) { -9f }; val dryAt = FloatArray(ColourGrab.W * ColourGrab.H) { -9f }; val was = IntArray(ColourGrab.W * ColourGrab.H) { -1 }
    val pops = PartyPops(); val blobs = ArrayList<ColourGrabBlob>(); val cool = FloatArray(4); val press = FloatArray(4); var lastTick = -1
    var shout = ""; var shoutAt = -9f; var shoutColour = Color.White
    /** Blobs in the air: when each lands, whose it is and what it does. */
    val pending = ArrayList<Triple<Float, Int, ColourGrabSplat>>()
}

@Composable
internal fun ColourGrabGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { ColourGrabStudio(game, state, store, endless) }
}

@Composable
private fun ColourGrabStudio(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    fun fits(s: ColourGrabState) = s.cells.size == ColourGrab.W * ColourGrab.H && s.seats in 2..4 && s.won.size == 4 && !s.over
    val saved = rememberSavedGame<DuoSave<ColourGrabState>>(store, game.id, session) { d -> (d.solo == null || fits(d.solo) && d.solo.endless == endless && (endless || d.solo.level == level)) && (d.duo == null || fits(d.duo) && d.duo.people in 2..d.duo.seats) }
    var solo by remember(session) { mutableStateOf(saved?.solo ?: ColourGrab.start(level, endless, false, 4, 1, Random.nextInt(1, 1_000_000))) }
    var duo by remember(session) { mutableStateOf(saved?.duo ?: ColourGrab.start(1, true, true, 4, 2, Random.nextInt(1, 1_000_000))) }
    var two by remember(session) { mutableStateOf(saved?.two ?: false) }; var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { DuoSave(solo, duo, two) }
    val header = BotSkillLevel.fromId(state.config.botSkillId).ordinal
    key(two) {
        ColourGrabBoard(game, store, if (two) duo else solo, { if (two) duo = it else solo = it }, header, two, endless, finished, state.dailyModeActive, onTwo = { if (it != two) { store.playTap(); two = it } }) { s ->
            val l = s.leader
            if (two || endless || l < 0) { val n = ColourGrab.next(s); if (!two && endless) store.updateVaultBestScore(game, n.won[0] * 100); if (two) duo = n else solo = n }
            else { finished = true; if (l == 0) store.recordVaultWin(game, 100 + level * 12 + s.count(0), "Masterpiece!", ColourGrab.stars(s)) else store.recordVaultLoss(game, "Painted over", "Fire into gaps near your rivals' paint and close loops to take whole patches") }
        }
    }
}

@Composable
private fun ColourGrabBoard(game: VaultGame, store: TopGamesStore, now: ColourGrabState, set: (ColourGrabState) -> Unit, header: Int, two: Boolean, endless: Boolean, finished: Boolean, daily: Boolean, onTwo: (Boolean) -> Unit, onEnd: (ColourGrabState) -> Unit) {
    val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer()
    val scene = remember { ColourGrabScene().also { it.time = now.time; now.cells.forEachIndexed { i, o -> it.was[i] = o } } }; val clock = remember { SportClock(1f / 60f) }
    var stage by remember { mutableStateOf(ColourGrabStage.READY) }; var cheer by remember { mutableStateOf<String?>(null) }
    val latest by rememberUpdatedState(now)
    val seats = now.seats; val people = if (two) now.people.coerceIn(2, seats) else 1
    val strength = now.level + if (endless) now.won[0] else 0
    var bots by remember { mutableStateOf(emptyList<ColourGrabBot?>()) }
    fun human(p: Int) = p < people
    fun name(p: Int) = if (two) (if (p < people) ColourGrabFriendNames[p] else "Computer") else ColourGrabBotNames[p]
    fun shout(t: String, col: Color) { scene.shout = t; scene.shoutAt = scene.clock; scene.shoutColour = col }

    fun begin() {
        val s = latest; scene.since = 0f; scene.time = s.time; stage = ColourGrabStage.COUNT; shout("3", Color.White); store.playClip("bumper_count.wav", 2, .45f)
        bots = List(4) { p -> if (p < s.seats && !human(p)) ColourGrabBot(p, if (two) ColourGrabBot.mix(3, header) else ColourGrabBot.mix(strength, header), s.seed * 11 + p + s.rounds * 7) else null }
    }

    fun fire(p: Int) {
        val c = scene; if (stage != ColourGrabStage.PLAY || c.cool[p] > 0f) return
        val s = latest; val ang = ColourGrab.aim(p, c.time); val (n, sp) = ColourGrab.fire(s.copy(time = c.time), p, ang)
        set(n); c.cool[p] = ColourGrab.COOL; c.press[p] = 1f
        val (ox, oy) = ColourGrab.origin(p); val flight = .1f + .025f * hypot(sp.x + .5f - ox, sp.y + .5f - oy)
        c.blobs += ColourGrabBlob(p, ox, oy, sp.x, sp.y, c.clock); val land = c.clock + flight
        for (i in n.cells.indices) { if (n.cells[i] != s.cells[i]) { if (n.cells[i] == p) c.paintAt[i] = land + hypot((i % ColourGrab.W - sp.x).toFloat(), (i / ColourGrab.W - sp.y).toFloat()) * .025f else { c.dryAt[i] = land; c.was[i] = s.cells[i] } } }
        store.playClip("colour_fire.wav", Random.nextInt(-2, 3), .45f)
        c.pending += Triple(land, p, sp)
        if (human(p)) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    SportLoop(clock, stage != ColourGrabStage.READY && !finished) { dt ->
        val c = scene; c.clock += dt; c.since += dt; c.motes.step(dt); for (i in 0..3) { c.cool[i] = max(0f, c.cool[i] - dt); c.press[i] = max(0f, c.press[i] - dt * 5f) }
        if (stage == ColourGrabStage.COUNT) { val k = (c.since / .6f).toInt()
            if (k >= 3) { stage = ColourGrabStage.PLAY; c.since = 0f; shout("Paint!", Color(0xFFFFE27A)); store.playClip("bumper_go.wav", 3, .4f) }
            else if (c.shout != "${3 - k}") { shout("${3 - k}", Color.White); store.playClip("bumper_count.wav", 2 + k, .45f) } }
        if (stage == ColourGrabStage.PLAY) {
            c.time += dt
            for ((p, b) in bots.withIndex()) if (b != null && b.step(latest, c.time, dt)) fire(p)
            val left = ceil(ColourGrab.ROUND - c.time).toInt()
            if (left <= 5 && left != c.lastTick && left > 0) { c.lastTick = left; store.playClip("colour_tick.wav", if (left <= 2) 2 else 0, .45f) }
            if ((c.time * 1f).toInt() != (latest.time).toInt()) set(ColourGrab.tick(latest, c.time - latest.time))
            if (c.time >= ColourGrab.ROUND) { set(latest.copy(time = ColourGrab.ROUND)); stage = ColourGrabStage.OVER; c.since = 0f; val l = latest.leader
                shout(if (l < 0) "A tie!" else if (two) "${name(l)} wins the round" else if (l == 0) "Your canvas!" else "${name(l)} wins", if (l >= 0) ColourGrabPaints[l].lit(.4f) else Color.White)
                store.playClip("colour_bell.wav", 0, .55f); store.playClip(if (l == 0 || two && l >= 0) "crowd_cheer.wav" else "crowd_ooh.wav", gain = .35f); if (l >= 0 && human(l)) haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
        }
        // Blobs that land splat.
        val landed = c.pending.filter { it.first <= c.clock }
        for ((_, p, sp) in landed) {
            val at = Offset(sp.x + .5f, sp.y + .5f); val rng = c.motes.rng
            repeat(14) { val a = rng.nextFloat() * 2 * ColourGrabPi; val v = 2f + rng.nextFloat() * 5f; c.motes.add(at.x, at.y, cos(a) * v, sin(a) * v, .12f + rng.nextFloat() * .14f, .4f + rng.nextFloat() * .25f, ColourGrabPaints[p].lit(rng.nextFloat() * .3f), kind = 1) }
            store.playClip("colour_splat.wav", Random.nextInt(-2, 3), min(.7f, .35f + sp.taken * .05f))
            if (sp.painted + sp.closed > 0) c.pops.add("+${sp.painted + sp.closed}", at.x, at.y, ColourGrabPaints[p].lit(.55f), c.clock, if (human(p)) 1f else .8f)
            if (sp.closed >= 3) { store.playClip("colour_close.wav", min(6, sp.closed / 6), .5f); repeat(24) { val a = rng.nextFloat() * 2 * ColourGrabPi; c.motes.add(at.x, at.y, cos(a) * 6f, sin(a) * 6f, .1f, .6f, Color.White, kind = 2) }
                if (human(p)) shout(if (sp.closed >= 12) "Big grab!" else "Closed in!", ColourGrabPaints[p].lit(.45f)) }
        }
        c.pending.removeAll(landed.toSet()); c.blobs.removeAll { c.clock - it.at > .6f }
        if (stage == ColourGrabStage.OVER && c.since > 2.6f) {
            val fin = latest; val l = fin.leader
            if (l == 0 || two && l >= 0) store.playEffect(FoleyEffect.SUGAR_WIN)
            stage = ColourGrabStage.READY
            if (two || endless || l < 0) { cheer = if (l < 0) "A tie! Paint again" else if (two) "${name(l)} wins!" else if (l == 0) "You win!" else "${name(l)} wins" }
            onEnd(fin); c.time = 0f; c.lastTick = -1; for (i in c.was.indices) { c.was[i] = -1; c.paintAt[i] = -9f; c.dryAt[i] = -9f }
        }
    }
    LaunchedEffect(cheer) { if (cheer != null) { delay(1800); cheer = null } }

    val idle = stage == ColourGrabStage.READY
    SportTable(
        top = { m, _ -> ColourGrabCard(m, now, two, endless, people, scene, clock) },
        tools = { m, wide ->
            val fresh = idle && now.time == 0f
            val seatsTile: @Composable (Modifier) -> Unit = { mm -> ToolTile(mm, Icons.Rounded.Palette, "${now.seats} paints", ready = fresh) { if (fresh) { store.playTap(); val k = if (now.seats >= 4) 2 else now.seats + 1; set(ColourGrab.start(now.level, now.endless, now.two, k, now.people.coerceAtMost(k), now.seed, now.won, now.rounds)) } } }
            val peopleTile: @Composable (Modifier) -> Unit = { mm -> ToolTile(mm, Icons.Rounded.Groups, "$people people", ready = fresh) { if (fresh) { store.playTap(); set(now.copy(people = if (now.people >= now.seats) 2 else now.people + 1)) } } }
            if (two) PartyTools(m, wide, listOf("Computer", "Friends"), 1, { if (idle) onTwo(it == 1) }, seatsTile, peopleTile, short = listOf("Solo", "Friends"))
            else if (daily) PartyTools(m, wide, listOf("Computer", "Friends"), 0, { if (idle) onTwo(it == 1) }, seatsTile, short = listOf("Solo", "Friends"))
            else PartyTools(m, wide, listOf("Computer", "Friends"), 0, { if (idle) onTwo(it == 1) }, seatsTile, { mm -> EndlessTool(mm, store, game.id, endless, !finished && idle) }, short = listOf("Solo", "Friends"))
        }, slim = .55f, broad = 1.6f
    ) { _ ->
        Box(Modifier.fillMaxSize().sportFrame()) {
            val dark = Look.dark
            Spacer(Modifier.fillMaxSize().drawWithCache { val lay = ColourGrabLayout(size); val pic = bake(size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1)) { drawColourGrabStudio(lay, dark) }; onDrawBehind { drawImage(pic) } })
            Canvas(Modifier.fillMaxSize().semantics { contentDescription = "Colour grab canvas with $seats painters. Tap your paint pot to fire paint where your nozzle points" }
                .arcadeKeys { key, down ->
                    val used = key == Key.Spacebar || key == Key.Enter || key == Key.A || key == Key.L || key == Key.DirectionUp
                    if (!used) return@arcadeKeys false
                    if (down) { if (stage == ColourGrabStage.READY) { if (!finished) { store.playTap(); begin() } } else if (two && key == Key.L) fire(1) else fire(0) }
                    true
                }
                .pointerInput(two, people, seats) {
                    awaitPointerEventScope {
                        while (true) {
                            val e = awaitPointerEvent(); val lay = ColourGrabLayout(Size(size.width.toFloat(), size.height.toFloat()))
                            for (ch in e.changes) if (ch.pressed && !ch.previousPressed) {
                                ch.consume()
                                if (stage == ColourGrabStage.READY) { if (!finished) { store.playTap(); begin() }; continue }
                                val p = lay.seatAt(ch.position, seats)?.takeIf { human(it) } ?: (if (!two) 0 else null) ?: continue
                                fire(p)
                            }
                        }
                    }
                }) {
                clock.frame; val lay = ColourGrabLayout(size)
                drawColourGrabPlay(lay, scene, latest, people, two, stage, ink) { name(it) }
            }
            Cheer(cheer)
            if (stage == ColourGrabStage.READY && !finished && cheer == null) NotePill(if (now.time == 0f) "Paint the most canvas in a minute. Touch to start" else "Touch to go on", BiasAlignment(0f, .1f))
        }
    }
}


/** Each painter's share of the canvas, and the time left. */
@Composable
private fun ColourGrabCard(modifier: Modifier, s: ColourGrabState, two: Boolean, endless: Boolean, people: Int, scene: ColourGrabScene, clock: SportClock) = Surface(modifier, shape = RoundedCornerShape(24.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 8.dp) {
    Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${if (two) "Friends" else if (endless) "Endless" else "Level ${s.level}"}  ·  Round ${s.rounds + 1}", color = Look.InkSoft, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.weight(1f, fill = false))
            Spacer(Modifier.width(8.dp))
            // The time left as a shrinking ring with the seconds in it.
            Box(contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(30.dp)) { clock.frame; val k = (1f - scene.time / ColourGrab.ROUND).coerceIn(0f, 1f); drawCircle(Look.CreamDeep, size.minDimension / 2); drawArc(if (k < .1f) Color(0xFFD8315B) else Color(0xFF7A3E8E), -90f, 360f * k, false, Offset(2.dp.toPx(), 2.dp.toPx()), Size(size.width - 4.dp.toPx(), size.height - 4.dp.toPx()), style = Stroke(3.dp.toPx(), cap = StrokeCap.Round)) }
                ColourGrabSeconds(scene, clock)
            }
        }
        val total = (ColourGrab.W * ColourGrab.H).toFloat()
        BoxWithConstraints { val across = if (maxWidth < 440.dp && s.seats > 2) 2 else s.seats
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) { for (line in (0 until s.seats).chunked(across)) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (i in line) {
                    val col = ColourGrabPaints[i]; val share = s.count(i) / total; val lead = s.leader == i
                    Row(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(if (lead) col.copy(alpha = .25f) else Look.CreamDeep).padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Canvas(Modifier.size(14.dp)) { drawColourGrabSwatch(Rect(Offset.Zero, size), i) }
                        Spacer(Modifier.width(5.dp))
                        Text(if (two) (if (i < people) ColourGrabFriendNames[i] else "Computer") else ColourGrabBotNames[i], Modifier.weight(1f), fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${(share * 100).toInt()}%", fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false)
                        if (two || endless) { Spacer(Modifier.width(4.dp)); Text("★${s.won[i]}", fontSize = 12.sp, color = Look.InkSoft, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
                    }
                }
            } }
        }
    }
}

@Composable
private fun ColourGrabSeconds(scene: ColourGrabScene, clock: SportClock) {
    val left by remember { derivedStateOf { clock.frame; ceil(ColourGrab.ROUND - scene.time).toInt().coerceIn(0, 60) } }
    Text("$left", fontSize = 12.sp, lineHeight = 13.sp, fontWeight = FontWeight.Black, maxLines = 1)
}

// ==================== DRAWING ====================

/** A small square of a painter's paint with its own mark, so painters differ by more than colour. */
private fun DrawScope.drawColourGrabSwatch(r: Rect, p: Int) {
    val col = ColourGrabPaints[p]; drawRoundRect(col, r.topLeft, r.size, CornerRadius(r.width * .3f))
    drawColourGrabMark(r.center, r.width * .36f, p, Color.White.copy(alpha = .85f))
}

/** The painter's mark: a dot, a ring, a cross or a diamond. */
private fun DrawScope.drawColourGrabMark(c: Offset, r: Float, p: Int, col: Color) {
    when (p) {
        0 -> drawCircle(col, r * .45f, c)
        1 -> drawCircle(col, r * .55f, c, style = Stroke(r * .3f))
        2 -> { drawLine(col, c - Offset(r * .55f, r * .55f), c + Offset(r * .55f, r * .55f), r * .3f, StrokeCap.Round); drawLine(col, c + Offset(-r * .55f, r * .55f), c + Offset(r * .55f, -r * .55f), r * .3f, StrokeCap.Round) }
        else -> drawPath(Path().apply { moveTo(c.x, c.y - r * .7f); lineTo(c.x + r * .6f, c.y); lineTo(c.x, c.y + r * .7f); lineTo(c.x - r * .6f, c.y); close() }, col)
    }
}

/** The studio: a wooden easel frame round a canvas of woven linen, and shelves for the paint pots. */
private fun DrawScope.drawColourGrabStudio(lay: ColourGrabLayout, dark: Boolean) {
    drawRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF2A2230), Color(0xFF18131E)) else listOf(Color(0xFFE9DCCB), Color(0xFFD4C2AC))))
    // Floorboards behind, very soft.
    val plank = size.height / 9f; for (k in 0..9) drawLine(Color.Black.copy(alpha = .06f), Offset(0f, k * plank), Offset(size.width, k * plank), 1.5f * density)
    // Splashes of old paint on the floor.
    for (i in 0 until 26) { val p = Offset(size.width * scatter(i, 81), size.height * scatter(i, 82)); val col = ColourGrabPaints[i % 4].copy(alpha = if (dark) .18f else .22f); drawCircle(col, lay.cell * (.12f + .3f * scatter(i, 83)), p) }
    val g = lay.grid; val fw = lay.cell * .42f
    // The frame.
    drawRoundRect(Color.Black.copy(alpha = .3f), Offset(g.left - fw, g.top - fw + 5 * density), Size(g.width + 2 * fw, g.height + 2 * fw), CornerRadius(fw * .5f))
    drawRoundRect(Brush.linearGradient(listOf(Color(0xFFC08A52), Color(0xFF8A5A30), Color(0xFFB07A44)), Offset(g.left, g.top), Offset(g.right, g.bottom)), Offset(g.left - fw, g.top - fw), Size(g.width + 2 * fw, g.height + 2 * fw), CornerRadius(fw * .5f))
    drawRoundRect(Color.White.copy(alpha = .25f), Offset(g.left - fw, g.top - fw), Size(g.width + 2 * fw, g.height + 2 * fw), CornerRadius(fw * .5f), style = Stroke(1.2f * density))
    // The canvas: linen threads, a little uneven.
    drawRect(if (dark) Color(0xFFD9CEBC) else Color(0xFFF7F0E2), g.topLeft, g.size)
    val step = lay.cell / 6f; var x = g.left; var i = 0
    while (x < g.right) { drawLine(Color(0xFF8A7A60).copy(alpha = .07f + .05f * scatter(i, 84)), Offset(x, g.top), Offset(x, g.bottom), 1f); x += step; i++ }
    var y = g.top; i = 0; while (y < g.bottom) { drawLine(Color(0xFF8A7A60).copy(alpha = .07f + .05f * scatter(i, 85)), Offset(g.left, y), Offset(g.right, y), 1f); y += step; i++ }
    // Faint pencil lines of the grid.
    for (cx in 1 until ColourGrab.W) drawLine(Color(0xFF6A5A48).copy(alpha = .08f), lay.at(cx.toFloat(), 0f), lay.at(cx.toFloat(), ColourGrab.H.toFloat()), 1f)
    for (cy in 1 until ColourGrab.H) drawLine(Color(0xFF6A5A48).copy(alpha = .08f), lay.at(0f, cy.toFloat()), lay.at(ColourGrab.W.toFloat(), cy.toFloat()), 1f)
    drawRect(SafeBrush.radialGradient(listOf(Color.Transparent, Color.Black.copy(alpha = if (dark) .3f else .08f)), g.center, max(g.width, g.height) * .75f), g.topLeft, g.size)
}

/** Paint, splats, nozzles, pots and the shout. */
private fun DrawScope.drawColourGrabPlay(lay: ColourGrabLayout, c: ColourGrabScene, s: ColourGrabState, people: Int, two: Boolean, stage: ColourGrabStage, ink: TextMeasurer, name: (Int) -> String) {
    val t = c.clock; val cs = lay.cell; val W = ColourGrab.W
    clipRect(lay.grid.left, lay.grid.top, lay.grid.right, lay.grid.bottom) {
        // Paint drying away to grey where it was cut off.
        for (i in s.cells.indices) { val k = (t - c.dryAt[i]) / .7f; if (k < 0f || k > 1f || c.was[i] < 0) continue
            val p = lay.at((i % W).toFloat(), (i / W).toFloat()); drawRoundRect(lerp(ColourGrabPaints[c.was[i]], Color(0xFF9A948A), k).copy(alpha = 1f - k), p, Size(cs, cs), CornerRadius(cs * .3f)) }
        // Wet paint: soft blobs that run together with their neighbours.
        for (p in 0 until s.seats) { val col = ColourGrabPaints[p]
            for (i in s.cells.indices) { if (s.cells[i] != p) continue
                val k = ((t - c.paintAt[i]) / .22f).coerceIn(0f, 1f); if (t < c.paintAt[i]) { if (c.was[i] >= 0) { val q = lay.at((i % W).toFloat(), (i / W).toFloat()); drawRoundRect(ColourGrabPaints[c.was[i]], q, Size(cs, cs), CornerRadius(cs * .3f)) }; continue }
                val x = i % W; val y = i / W; val m = lay.at(x + .5f, y + .5f); val grow = k + .18f * sin(k * ColourGrabPi)
                val right = x + 1 < W && s.cells[i + 1] == p; val down = y + 1 < ColourGrab.H && s.cells[i + W] == p
                drawCircle(col, cs * .62f * grow, m)
                if (k >= 1f) { if (right) drawRect(col, Offset(m.x, m.y - cs * .5f), Size(cs, cs)); if (down) drawRect(col, Offset(m.x - cs * .5f, m.y), Size(cs, cs)) }
            } }
        // Light on the wet paint and each painter's mark.
        for (i in s.cells.indices) { val p = s.cells[i]; if (p < 0 || t < c.paintAt[i]) continue; val x = i % W; val y = i / W; val m = lay.at(x + .5f, y + .5f)
            val upFree = y == 0 || s.cells[i - W] != p; val leftFree = x == 0 || s.cells[i - 1] != p
            if (upFree) drawLine(Color.White.copy(alpha = .35f), m + Offset(-cs * .3f, -cs * .42f), m + Offset(cs * .3f, -cs * .42f), cs * .1f, StrokeCap.Round)
            if (leftFree) drawLine(Color.White.copy(alpha = .2f), m + Offset(-cs * .42f, -cs * .25f), m + Offset(-cs * .42f, cs * .25f), cs * .08f, StrokeCap.Round)
            if ((x + y) % 3 == 0) drawColourGrabMark(m, cs * .26f, p, Color.White.copy(alpha = .3f))
            val bottomFree = y == ColourGrab.H - 1 || s.cells[i + W] != p; if (bottomFree) drawLine(Color.Black.copy(alpha = .14f), m + Offset(-cs * .35f, cs * .45f), m + Offset(cs * .35f, cs * .45f), cs * .09f, StrokeCap.Round) }
        // Homes: a little star in each corner that can never be painted over.
        for (p in 0 until s.seats) { val (hx, hy) = ColourGrab.home(p).let { h -> (h.sumOf { it.first } / 4f + .5f) to (h.sumOf { it.second } / 4f + .5f) }; val m = lay.at(hx, hy)
            drawCircle(Color.White.copy(alpha = .9f), cs * .55f, m); drawCircle(ColourGrabPaints[p].lit(-.15f), cs * .42f, m); drawColourGrabMark(m, cs * .32f, p, Color.White) }
    }
    // Nozzles at each corner of the canvas, and where their paint would land.
    for (p in 0 until s.seats) {
        val col = ColourGrabPaints[p]; val ang = ColourGrab.aim(p, c.time); val (ox, oy) = ColourGrab.origin(p); val o = lay.at(ox, oy)
        if (stage == ColourGrabStage.PLAY || stage == ColourGrabStage.COUNT) {
            val (lx, ly) = ColourGrab.landing(s, p, ang); val land = lay.at(lx + .5f, ly + .5f)
            drawLine(col.lit(.3f).copy(alpha = .55f), o, land, cs * .08f, StrokeCap.Round, PathEffect.dashPathEffect(floatArrayOf(cs * .2f, cs * .22f), -t * cs * 2f))
            drawCircle(col.copy(alpha = .6f), cs * .5f, land, style = Stroke(cs * .09f))
        }
        val dir = Offset(cos(ang), sin(ang)); val kick = c.press[p]
        drawLine(Color(0xFF3A3F4A), o, o + dir * (cs * (1.15f - .25f * kick)), cs * .42f, StrokeCap.Round); drawLine(col, o, o + dir * (cs * (1.1f - .25f * kick)), cs * .3f, StrokeCap.Round)
        drawCircle(Color(0xFF3A3F4A), cs * .42f, o); drawCircle(col.lit(.2f), cs * .3f, o); drawCircle(Color.White.copy(alpha = .5f), cs * .1f, o - Offset(cs * .1f, cs * .1f))
    }
    // Blobs in the air.
    for (b in c.blobs) { val land = c.pending.firstOrNull { it.second == b.p && it.third.x == b.toX && it.third.y == b.toY }?.first ?: continue
        val k = ((t - b.at) / (land - b.at).coerceAtLeast(.01f)).coerceIn(0f, 1f); val from = lay.at(b.fromX, b.fromY); val to = lay.at(b.toX + .5f, b.toY + .5f); val p = from + (to - from) * k - Offset(0f, sin(k * ColourGrabPi) * cs * 1.2f)
        drawCircle(Color.Black.copy(alpha = .2f), cs * .35f, from + (to - from) * k + Offset(0f, cs * .2f)); drawCircle(SafeBrush.radialGradient(listOf(ColourGrabPaints[b.p].lit(.45f), ColourGrabPaints[b.p]), p - Offset(cs * .12f, cs * .12f), cs * .5f), cs * .4f, p) }
    c.motes.each { m -> val p = lay.at(m.x, m.y); if (m.kind == 1) drawCircle(m.color.copy(alpha = 1f - m.k * m.k), m.r * cs * (1f - m.k * .4f), p) else drawCircle(m.color.copy(alpha = 1f - m.k), m.r * cs, p) }
    // The paint pots: a big button for each painter at the people's corners.
    for (p in 0 until s.seats) { val r = lay.pad(p); val col = ColourGrabPaints[p]; val mine = two && p < people || !two && p == 0
        val label = if (!mine) name(p) else if (stage == ColourGrabStage.PLAY) "Fire!" else if (two) name(p) else "You"
        drawPartyPad(r, col, ink, label, if (mine && stage == ColourGrabStage.PLAY) "tap to splat" else if (!mine) "computer" else "", if (!mine) 0f else lay.turn(p).let { if (lay.wide) (if (p == 0 || p == 3) 90f else -90f) else it }, c.press[p], if (mine && stage == ColourGrabStage.PLAY) .3f + .3f * sin(t * 6f + p) else 0f, dim = !mine)
        // A pot of paint sitting on the button.
        val pot = Offset(if (lay.wide) r.center.x else if (p == 0 || p == 3) r.left + r.height * .5f else r.right - r.height * .5f, if (lay.wide) (if (p == 0 || p == 2) r.bottom - r.width * .38f else r.top + r.width * .38f) else r.center.y); val pr = min(r.width, r.height) * .2f
        if (!lay.wide) { drawRoundRect(Color.Black.copy(alpha = .25f), pot - Offset(pr * .8f, pr * .6f) + Offset(0f, pr * .2f), Size(pr * 1.6f, pr * 1.5f), CornerRadius(pr * .25f))
            drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFFC8CED8), Color(0xFFF2F4F8), Color(0xFF9AA2B0)), pot.x - pr * .8f, pot.x + pr * .8f), pot - Offset(pr * .8f, pr * .6f), Size(pr * 1.6f, pr * 1.4f), CornerRadius(pr * .25f))
            drawOval(col.lit(.15f), pot - Offset(pr * .8f, pr * .8f), Size(pr * 1.6f, pr * .5f)); drawPath(Path().apply { moveTo(pot.x - pr * .5f, pot.y - pr * .4f); quadraticTo(pot.x - pr * .45f, pot.y + pr * .1f, pot.x - pr * .3f, pot.y + pr * .05f); quadraticTo(pot.x - pr * .2f, pot.y - pr * .2f, pot.x - pr * .1f, pot.y - pr * .4f); close() }, col) }
    }
    drawPartyPops(ink, c.pops, t, 18f) { lay.at(it.x, it.y) }
    drawShout(ink, c.shout, t - c.shoutAt, lay.grid.center, min(size.width, size.height) * .14f, c.shoutColour, if (c.shout.length < 3) .62f else 1.4f)
}

// ==================== HOW TO PLAY AND COVER ====================

private fun DrawScope.colourGrabMoment(t: Float, ink: TextMeasurer, s: ColourGrabState, time: Float, stage: ColourGrabStage = ColourGrabStage.PLAY, setUp: (ColourGrabScene) -> Unit = {}) {
    val lay = ColourGrabLayout(size); drawColourGrabStudio(lay, Look.dark); val c = ColourGrabScene(); c.clock = t; c.time = time; setUp(c)
    drawColourGrabPlay(lay, c, s, s.seats, true, stage, ink) { ColourGrabFriendNames[it] }
}

/** A board after some play, made by firing along fixed directions. */
private fun colourGrabSample(seats: Int, shots: Int, seed: Int): ColourGrabState {
    var s = ColourGrab.start(1, false, true, seats, seats, seed); val rng = Random(seed)
    repeat(shots) { k -> val p = k % seats; s = ColourGrab.fire(s, p, ColourGrab.aim(p, rng.nextFloat() * 10f)).first }
    return s
}

internal val ColourGrabGuide = listOf(
    GuidePage("Tap your paint pot", "Your nozzle swings to and fro. Tap your pot to fire paint where it points.", 3f) { t, ink ->
        val base = colourGrabSample(2, 6, 3); val fireAt = 1.2f; val ang = ColourGrab.aim(0, fireAt * 1.3f)
        val after = ColourGrab.fire(base, 0, ang); val s = if (t > fireAt + .25f) after.first else base
        colourGrabMoment(t, ink, s, t * 1.3f) { c -> if (t in fireAt..fireAt + .25f) { val (ox, oy) = ColourGrab.origin(0); c.blobs += ColourGrabBlob(0, ox, oy, after.second.x, after.second.y, fireAt); c.pending += Triple(fireAt + .25f, 0, after.second) }; c.press[0] = (1f - (t - fireAt) * 5f).coerceIn(0f, 1f) }
        val lay = ColourGrabLayout(size); drawFinger(lay.pad(0).center + Offset(0f, lay.band * .1f), lay.band * .5f, 1f, t in fireAt - .1f..fireAt + .2f)
    },
    GuidePage("Paint over theirs", "Paint lands on the first cell that is not yours, even a rival's. Homes stay safe.", 3f) { t, ink ->
        var s = colourGrabSample(2, 18, 8); val ang = ColourGrab.aim(0, 7.3f); if (t > 1.3f) s = ColourGrab.fire(s, 0, ang).first
        colourGrabMoment(t, ink, s, 7.3f)
    },
    GuidePage("Close a loop", "Ground you close in becomes yours. Paint cut off from its home dries away.", 3.2f) { t, ink ->
        val s0 = ColourGrab.start(1, false, true, 2, 2, 1).let { b -> val cells = b.cells.toMutableList(); for (y in 9..15) for (x in 2..7) if (x == 2 || x == 7 || y == 9 || y == 15) cells[y * ColourGrab.W + x] = 0; for (y in 15 until ColourGrab.H) cells[y * ColourGrab.W + 2] = 0; cells[15 * ColourGrab.W + 7] = -1; b.copy(cells = cells) }
        val done = s0.copy(cells = s0.cells.mapIndexed { i, o -> val x = i % ColourGrab.W; val y = i / ColourGrab.W; if (x in 2..7 && y in 9..15) 0 else o })
        colourGrabMoment(t, ink, if (t > 1.2f) done else s0, 3f) { c -> if (t > 1.2f) for (i in done.cells.indices) if (done.cells[i] == 0 && s0.cells[i] != 0) c.paintAt[i] = 1.2f + (i % 7) * .03f }
    },
    GuidePage("Most paint wins", "Rounds last a minute. Play the computer or up to four friends round one phone.", 2.6f) { t, ink ->
        colourGrabMoment(t, ink, colourGrabSample(4, 40 + (t * 6).toInt(), 5), 50f + t)
    }
)

internal fun DrawScope.drawColourGrabCover() {
    val h = min(size.width, size.height) * .88f; val c = center
    drawRoundRect(Color.Black.copy(alpha = .25f), c - Offset(h * .42f, h * .42f) + Offset(0f, h * .02f), Size(h * .84f, h * .84f), CornerRadius(h * .06f))
    drawRoundRect(Brush.linearGradient(listOf(Color(0xFFC08A52), Color(0xFF8A5A30)), c - Offset(h * .42f, h * .42f), c + Offset(h * .42f, h * .42f)), c - Offset(h * .42f, h * .42f), Size(h * .84f, h * .84f), CornerRadius(h * .06f))
    val g = Rect(c - Offset(h * .36f, h * .36f), Size(h * .72f, h * .72f)); drawRect(Color(0xFFF7F0E2), g.topLeft, g.size)
    val n = 8; val cs = g.width / n
    for (y in 0 until n) for (x in 0 until n) { val d = listOf(hypot(x.toFloat(), (n - 1 - y).toFloat()), hypot((n - 1 - x).toFloat(), y.toFloat()), hypot((n - 1 - x).toFloat(), (n - 1 - y).toFloat()), hypot(x.toFloat(), y.toFloat())); val p = d.indices.minBy { d[it] + scatter(x * 9 + y, 3) * 1.6f }
        if (d[p] > 4.6f) continue; val m = Offset(g.left + (x + .5f) * cs, g.top + (y + .5f) * cs); drawCircle(ColourGrabPaints[p], cs * .64f, m); drawLine(Color.White.copy(alpha = .3f), m + Offset(-cs * .25f, -cs * .35f), m + Offset(cs * .25f, -cs * .35f), cs * .1f, StrokeCap.Round) }
    for (k in 0 until 4) { val o = listOf(g.bottomLeft, g.topRight, g.bottomRight, g.topLeft)[k]; drawCircle(Color.White, cs * .5f, o); drawCircle(ColourGrabPaints[k], cs * .38f, o) }
}
