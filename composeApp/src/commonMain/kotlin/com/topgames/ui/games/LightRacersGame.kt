package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Speed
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
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.PointerId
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
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private val LightColours = listOf(Color(0xFFFF4D6D), Color(0xFF34C6FF), Color(0xFF5BE37A), Color(0xFFFFC23A))
private val LightFriendNames = listOf("Rose", "Sky", "Lime", "Gold")
private val LightBotNames = listOf("You", "Volt", "Zip", "Nova")
private const val LightPi = PI.toFloat()
private enum class LightStage { READY, COUNT, PLAY, OVER }

/** The square grid in the middle and each rider's three buttons in its own corner band. */
/** [top]: someone plays from the top band (or the far side lying down); playing alone the grid takes that room. */
private class LightLayout(val size: Size, top: Boolean = true) {
    val wide = size.width > size.height * 1.05f
    val band: Float; val cell: Float; val grid: Rect
    init {
        if (!wide) { band = max(size.height * .12f, 64f); cell = min(size.width / Light.N, (size.height - (if (top) 2 else 1) * band - (if (top) 0f else band * .3f)) / Light.N) }
        else { band = max(size.width * .14f, 64f); cell = min((size.width - 2 * band) / Light.N, size.height / Light.N) }
        val side = cell * Light.N; val room = if (!wide && !top) size.height - band else size.height
        grid = Rect(Offset((size.width - side) / 2, (room - side) / 2), Size(side, side))
    }
    fun at(x: Float, y: Float) = Offset(grid.left + (x + .5f) * cell, grid.top + (y + .5f) * cell)
    /** Each person's pad: with two riders a whole band each, with more a half band. */
    fun pad(seat: Int, seats: Int): Rect {
        val lower = seat == 0 || seat == 2; val left = seat == 0 || seat == 3
        if (!wide) { val h = band; val y = if (lower) size.height - h else 0f
            return if (seats <= 2) Rect(Offset(0f, y), Size(size.width, h)) else Rect(Offset(if (left) 0f else size.width / 2, y), Size(size.width / 2, h)) }
        val w = band; val x = if (left) 0f else size.width - w
        return if (seats <= 2) Rect(Offset(x, 0f), Size(w, size.height)) else Rect(Offset(x, if (lower) size.height / 2 else 0f), Size(w, size.height / 2))
    }
    /** Which way the pad's person faces: 0 upright, 180 upside down, 90 or -90 lying along a side. */
    fun turn(seat: Int) = if (!wide) (if (seat == 1 || seat == 3) 180f else 0f) else (if (seat == 0 || seat == 3) 90f else -90f)
    /** 0..1 along a pad from the person's left hand to their right. */
    fun across(seat: Int, seats: Int, p: Offset): Float { val r = pad(seat, seats)
        return when (turn(seat)) { 0f -> (p.x - r.left) / r.width; 180f -> (r.right - p.x) / r.width; 90f -> (p.y - r.top) / r.height; else -> (r.bottom - p.y) / r.height } }
    fun seatAt(p: Offset, seats: Int, people: Int) = (0 until people).firstOrNull { pad(it, seats).contains(p) }
}

private class LightScene(n: Int, seed: Int) {
    var arena = LightArena(n, seed); var clock = 0f; var since = 0f; val motes = Motes(360); var shake = 0f
    var shout = ""; var shoutAt = -9f; var shoutColour = Color.White; var roundWinner = -1
    /** When each pad button was last pressed: seat x (left, boost, right). */
    val pressed = Array(4) { FloatArray(3) { -9f } }
    /** Swipes on the grid: where each finger came down. */
    val downs = HashMap<PointerId, Offset>()
    val keys = HashSet<Key>()
}

@Composable
internal fun LightRacersGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { LightRacersHall(game, state, store, endless) }
}

@Composable
private fun LightRacersHall(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<DuoSave<LightState>>(store, game.id, session) { d -> (d.solo == null || d.solo.endless == endless && (endless || d.solo.level == level) && d.solo.winner < 0 && d.solo.seats in 2..4) && (d.duo == null || d.duo.seats in 2..4 && d.duo.people in 2..d.duo.seats && d.duo.winner < 0) }
    var solo by remember(session) { mutableStateOf(saved?.solo ?: LightState(level, endless, seats = if (level < 3) 2 else 4, people = 1, seed = Random.nextInt(1, 1_000_000))) }
    var duo by remember(session) { mutableStateOf(saved?.duo ?: LightState(1, true, true, seats = 2, people = 2, seed = Random.nextInt(1, 1_000_000))) }
    var two by remember(session) { mutableStateOf(saved?.two ?: false) }; var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { DuoSave(solo, duo, two) }
    val header = BotSkillLevel.fromId(state.config.botSkillId).ordinal
    key(two) {
        LightRacersGrid(game, store, if (two) duo else solo, { if (two) duo = it else solo = it }, header, two, endless, finished, state.dailyModeActive, onTwo = { if (it != two) { store.playTap(); two = it } }) { s ->
            if (two || endless) { val n = Light.next(s); if (!two) store.updateVaultBestScore(game, n.won * 100); if (two) duo = n else solo = n }
            else { finished = true; if (s.winner == 0) store.recordVaultWin(game, 100 + level * 12 + s.points[0] * 20, "Last light riding!", Light.stars(s)) else store.recordVaultLoss(game, "Lights out", "Keep open space ahead and turn early when the walls close in") }
        }
    }
}

@Composable
private fun LightRacersGrid(game: VaultGame, store: TopGamesStore, now: LightState, set: (LightState) -> Unit, header: Int, two: Boolean, endless: Boolean, finished: Boolean, daily: Boolean, onTwo: (Boolean) -> Unit, onEnd: (LightState) -> Unit) {
    val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer()
    val n = now.seats; val people = if (two) now.people.coerceIn(2, n) else 1
    val scene = remember(n) { LightScene(n, now.seed * 17 + now.round) }; val clock = remember { SportClock(Light.DT) }
    var stage by remember { mutableStateOf(LightStage.READY) }; var cheer by remember { mutableStateOf<String?>(null) }; var over by remember { mutableStateOf(false) }
    val latest by rememberUpdatedState(now)
    val strength = now.level + if (endless) now.won else 0
    var bots by remember { mutableStateOf(emptyList<LightBot>()) }
    LaunchedEffect(Unit) { if (now.winner >= 0) { delay(300); onEnd(now) } }
    fun human(seat: Int) = seat < people
    fun name(seat: Int) = if (two) LightFriendNames[seat] else LightBotNames[seat]
    fun shout(t: String, col: Color) { scene.shout = t; scene.shoutAt = scene.clock; scene.shoutColour = col }

    fun newRound() {
        val s = latest; scene.arena = LightArena(s.seats, s.seed * 17 + s.round); scene.motes.clear(); scene.since = 0f; scene.roundWinner = -1; clock.pace = 1f
        bots = (people until s.seats).map { LightBot(it, if (two) LightBot.mix(3, header) else LightBot.mix(strength, header, s.seats), s.seed * 7 + it + s.round * 13) }
        stage = LightStage.COUNT; shout("3", Color.White); store.playClip("light_count.wav", 0, .5f)
    }
    fun roundOver(w: Int) {
        val s = if (w >= 0) Light.point(latest, w) else Light.draw(latest); set(s); stage = LightStage.OVER; scene.since = 0f; scene.roundWinner = w; clock.pace = 1f
        shout(if (w < 0) "A draw!" else if (two) "${name(w)} takes it" else if (w == 0) "Last one riding!" else "${name(w)} takes it", if (w >= 0) LightColours[w].lit(.35f) else Color.White)
        store.playClip(if (w == 0 || two && w >= 0) "crowd_cheer.wav" else "crowd_ooh.wav", gain = .4f)
        if (w >= 0 && human(w)) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        if (s.winner >= 0) over = true
    }
    fun press(seat: Int, button: Int) {
        val a = scene.arena; if (stage != LightStage.PLAY && stage != LightStage.COUNT) return
        scene.pressed[seat][button] = scene.clock
        when (button) { 0 -> a.turn(seat, -1); 2 -> a.turn(seat, 1); else -> a.boost(seat) { _, _ -> store.playClip("light_boost.wav", 0, .5f) } }
        if (button != 1) store.playClip("light_turn.wav", if (button == 0) 0 else 2, .3f)
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    SportLoop(clock, stage != LightStage.READY && !finished) { dt ->
        val c = scene; val a = c.arena; c.clock += dt; c.since += dt; c.motes.step(dt); c.shake = max(0f, c.shake - dt * 3f)
        if (stage == LightStage.COUNT) {
            val k = (c.since / .6f).toInt()
            if (k >= 3) { stage = LightStage.PLAY; c.since = 0f; shout("Go!", Color(0xFFE8FFFF)); store.playClip("light_go.wav", 0, .55f) }
            else if (c.shout != "${3 - k}") { shout("${3 - k}", Color.White); store.playClip("light_count.wav", k, .5f) }
        }
        if (stage == LightStage.PLAY) {
            bots.forEach { it.drive(a, dt) }
            a.step(dt) { e, who ->
                when (e) {
                    LightEvent.CRASH -> { val r = a.racers[who]; store.playClip("light_crash.wav", Random.nextInt(-2, 2), .65f); c.shake = max(c.shake, .5f)
                        val rng = c.motes.rng; repeat(26) { val an = rng.nextFloat() * 2 * LightPi; val v = 3f + rng.nextFloat() * 9f; c.motes.add(r.x.toFloat(), r.y.toFloat(), cos(an) * v, sin(an) * v, .18f + rng.nextFloat() * .25f, .5f + rng.nextFloat() * .5f, LightColours[who].lit(rng.nextFloat() * .5f), kind = 2, spin = (rng.nextFloat() - .5f) * 900f) }
                        c.motes.add(r.x.toFloat(), r.y.toFloat(), 0f, 0f, 1f, .5f, LightColours[who], grow = 6f, kind = 1)
                        if (human(who)) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        if (!two && who == 0 && a.alive > 1) { clock.pace = 2.5f; shout("Crashed!", LightColours[0].lit(.4f)) } }
                    else -> {}
                }
            }
            if (a.winner != -2) roundOver(a.winner)
        }
        if (stage == LightStage.OVER && c.since > 2.2f && !over) newRound()
    }
    LaunchedEffect(over) {
        if (!over) return@LaunchedEffect
        delay(2300); val fin = latest
        if (fin.winner == 0 || two) store.playEffect(FoleyEffect.SUGAR_WIN)
        if (two || endless) { cheer = if (two) "${name(fin.winner)} wins the match!" else if (fin.winner == 0) "You win the match!" else "${name(fin.winner)} wins the match"; delay(1800); cheer = null; onEnd(fin); over = false; stage = LightStage.READY }
        else onEnd(fin)
    }

    val idle = stage == LightStage.READY
    SportTable(
        top = { m, _ -> LightCard(m, now, two, people, scene.roundWinner, stage == LightStage.OVER, endless) },
        tools = { m, wide ->
            val fresh = idle && now.round == 0
            val seatsTile: @Composable (Modifier) -> Unit = { mm -> ToolTile(mm, Icons.Rounded.Speed, "${now.seats} riders", ready = fresh) { if (fresh) { store.playTap(); val k = if (now.seats >= 4) 2 else now.seats + 1; set(now.copy(seats = k, people = now.people.coerceAtMost(k))) } } }
            val peopleTile: @Composable (Modifier) -> Unit = { mm -> ToolTile(mm, Icons.Rounded.Groups, "$people people", ready = fresh) { if (fresh) { store.playTap(); set(now.copy(people = if (now.people >= now.seats) 2 else now.people + 1)) } } }
            if (two) PartyTools(m, wide, listOf("Computer", "Friends"), 1, { if (idle) onTwo(it == 1) }, seatsTile, peopleTile, short = listOf("Solo", "Friends"))
            else if (daily) PartyTools(m, wide, listOf("Computer", "Friends"), 0, { if (idle) onTwo(it == 1) }, seatsTile, short = listOf("Solo", "Friends"))
            else PartyTools(m, wide, listOf("Computer", "Friends"), 0, { if (idle) onTwo(it == 1) }, seatsTile, { mm -> EndlessTool(mm, store, game.id, endless, !finished && idle) }, short = listOf("Solo", "Friends"))
        }, slim = .56f, broad = 1.75f
    ) { _ ->
        Box(Modifier.fillMaxSize().sportFrame()) {
            val dark = Look.dark
            Spacer(Modifier.fillMaxSize().drawWithCache { val lay = LightLayout(size, people > 1); val pic = bake(size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1)) { drawLightFloor(lay, dark) }; onDrawBehind { drawImage(pic) } })
            Canvas(Modifier.fillMaxSize().semantics { contentDescription = "Light racers grid with $n riders, round ${now.round + 1}. Use your turn buttons or swipe to turn" }
                .arcadeKeys { key, down ->
                    val dirs = mapOf(Key.DirectionUp to 0, Key.DirectionRight to 1, Key.DirectionDown to 2, Key.DirectionLeft to 3)
                    val wasd = mapOf(Key.W to 0, Key.D to 1, Key.S to 2, Key.A to 3)
                    val used = key in dirs || key in wasd || key == Key.Spacebar || key == Key.Enter || key == Key.ShiftLeft || key == Key.ShiftRight
                    if (!used) return@arcadeKeys false
                    if (!down) { scene.keys -= key; return@arcadeKeys true }
                    if (key in scene.keys) return@arcadeKeys true; scene.keys += key
                    if (stage == LightStage.READY) { if (!finished && !over && latest.winner < 0) { store.playTap(); newRound() }; return@arcadeKeys true }
                    if (stage != LightStage.PLAY) return@arcadeKeys true
                    val a = scene.arena
                    // On a computer: arrows for the first rider (or the second in a game for friends), W A S D for the first.
                    dirs[key]?.let { d -> val seat = if (two) 1 else 0; a.head(seat, d); store.playClip("light_turn.wav", 1, .3f) }
                    wasd[key]?.let { d -> a.head(0, d); store.playClip("light_turn.wav", 1, .3f) }
                    if (key == Key.Spacebar || key == Key.ShiftLeft) press(0, 1); if (two && (key == Key.Enter || key == Key.ShiftRight)) press(1, 1)
                    true
                }
                .pointerInput(two, people, n) {
                    awaitPointerEventScope {
                        while (true) {
                            val e = awaitPointerEvent(); val lay = LightLayout(Size(size.width.toFloat(), size.height.toFloat()), people > 1)
                            for (ch in e.changes) {
                                if (ch.pressed && !ch.previousPressed) {
                                    ch.consume()
                                    if (stage == LightStage.READY) { if (!finished && !over && latest.winner < 0) { store.playTap(); newRound() }; continue }
                                    val seat = lay.seatAt(ch.position, n, people)
                                    if (seat != null) { val f = lay.across(seat, n, ch.position); press(seat, if (f < .36f) 0 else if (f > .64f) 2 else 1) }
                                    else if (!two) scene.downs[ch.id] = ch.position
                                } else if (!ch.pressed && ch.previousPressed) {
                                    // A swipe on the grid points the rider that way: the one person playing the computer.
                                    val from = scene.downs.remove(ch.id) ?: continue; val v = ch.position - from
                                    if (hypot(v.x, v.y) > 18.dp.toPx() && stage == LightStage.PLAY) { val d = if (abs(v.x) > abs(v.y)) (if (v.x > 0) 1 else 3) else (if (v.y > 0) 2 else 0); scene.arena.head(0, d); store.playClip("light_turn.wav", 1, .3f) }
                                } else if (ch.pressed) {
                                    val from = scene.downs[ch.id] ?: continue; val v = ch.position - from
                                    if (hypot(v.x, v.y) > 26.dp.toPx() && stage == LightStage.PLAY) { scene.downs[ch.id] = ch.position; val d = if (abs(v.x) > abs(v.y)) (if (v.x > 0) 1 else 3) else (if (v.y > 0) 2 else 0); scene.arena.head(0, d); store.playClip("light_turn.wav", 1, .3f) }
                                }
                            }
                        }
                    }
                }) {
                clock.frame; val lay = LightLayout(size, people > 1)
                val sh = scene.shake; translate(if (sh > 0f) sin(scene.clock * 80f) * sh * lay.cell * .5f else 0f, if (sh > 0f) cos(scene.clock * 61f) * sh * lay.cell * .4f else 0f) { drawLightPlay(lay, scene, people, two, stage, Look.dark, ink) { name(it) } }
            }
            Cheer(cheer)
            if (stage == LightStage.READY && !finished && cheer == null) NotePill(if (now.round == 0) "Be the last rider still riding. Touch to start" else "Touch to go on", BiasAlignment(0f, .1f))
        }
    }
}

@Composable
private fun LightCard(modifier: Modifier, s: LightState, two: Boolean, people: Int, roundWinner: Int, showing: Boolean, endless: Boolean) = Surface(modifier, shape = RoundedCornerShape(24.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 8.dp) {
    Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("${if (two) "Friends" else if (endless) "Endless" else "Level ${s.level}"}  ·  First to ${Light.WINS} rounds", color = Look.InkSoft, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        BoxWithConstraints { val across = if (maxWidth < 330.dp && s.seats > 2) 2 else s.seats
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) { for (line in (0 until s.seats).chunked(across)) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (i in line) { val col = LightColours[i]; val lit = showing && roundWinner == i
                    Row(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(if (lit) col.copy(alpha = .3f) else Look.CreamDeep).padding(start = 5.dp, end = 7.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(5.dp, 18.dp).clip(RoundedCornerShape(3.dp)).background(col)); Spacer(Modifier.width(5.dp))
                        Text(if (two) (if (i < people) LightFriendNames[i] else "Computer") else LightBotNames[i], Modifier.weight(1f), fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${s.points[i]}", fontSize = 18.sp, lineHeight = 20.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false)
                    } }
            } }
        }
    }
}

// ==================== DRAWING ====================

/** The floor: a dark glass grid at night, a pale light table by day; baked once. */
private fun DrawScope.drawLightFloor(lay: LightLayout, dark: Boolean) {
    drawRect(if (dark) Color(0xFF05070F) else Color(0xFFDDE4EE))
    val g = lay.grid; val cs = lay.cell
    // The bands where the pads sit: brushed metal.
    drawRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF141A2A), Color(0xFF0A0E18)) else listOf(Color(0xFFC6CFDC), Color(0xFFAFB9C8))))
    drawRoundRect(Color.Black.copy(alpha = .4f), g.topLeft - Offset(cs * .6f, cs * .6f - 4f), Size(g.width + cs * 1.2f, g.height + cs * 1.2f), CornerRadius(cs))
    drawRoundRect(if (dark) Color(0xFF2A3246) else Color(0xFF8D97A8), g.topLeft - Offset(cs * .6f, cs * .6f), Size(g.width + cs * 1.2f, g.height + cs * 1.2f), CornerRadius(cs))
    drawRect(SafeBrush.radialGradient(if (dark) listOf(Color(0xFF101A33), Color(0xFF060912)) else listOf(Color(0xFFFFFFFF), Color(0xFFE6ECF4)), g.center, max(1f, g.width * .75f)), g.topLeft, g.size)
    // By day the table glows from beneath: a cool wash with a soft light pooled in the middle and a sheen across it.
    if (!dark) { drawRect(Brush.linearGradient(listOf(Color(0x33A8C8FF), Color(0x00FFFFFF), Color(0x2EC9B6FF)), g.topLeft, g.bottomRight), g.topLeft, g.size)
        drawRect(Brush.linearGradient(listOf(Color.Transparent, Color.White.copy(alpha = .45f), Color.Transparent), Offset(g.left, g.top + g.height * .2f), Offset(g.left + g.width * .5f, g.top - g.height * .1f)), g.topLeft, g.size) }
    for (i in 0..Light.N) { val major = i % 4 == 0; val col = if (dark) Color(0xFF3A6EA8).copy(alpha = if (major) .35f else .14f) else Color(0xFF7A8CA8).copy(alpha = if (major) .3f else .12f)
        drawLine(col, Offset(g.left + i * cs, g.top), Offset(g.left + i * cs, g.bottom), if (major) 1.6f else 1f); drawLine(col, Offset(g.left, g.top + i * cs), Offset(g.right, g.top + i * cs), if (major) 1.6f else 1f) }
    if (!dark) drawRect(Color(0xFF7FB2FF).copy(alpha = .35f), g.topLeft - Offset(cs * .25f, cs * .25f), Size(g.width + cs * .5f, g.height + cs * .5f), style = Stroke(cs * .5f))
    drawRect(if (dark) Color(0xFF6FD6FF).copy(alpha = .6f) else Color(0xFF4A5A74), g.topLeft, g.size, style = Stroke(max(2f, cs * .18f)))
}

/** One rider's trail as a ribbon through its corners, the head drawn smoothly between cells. */
private fun DrawScope.drawLightPlay(lay: LightLayout, c: LightScene, people: Int, two: Boolean, stage: LightStage, dark: Boolean, ink: TextMeasurer, name: (Int) -> String) {
    val a = c.arena; val cs = lay.cell; val t = c.clock; val N = Light.N
    // Trails: every lit cell joined to its lit neighbours of the same colour.
    for (seat in 0 until a.n) {
        val col = LightColours[seat]; val r = a.racers[seat]; val fade = if (r.alive) 1f else (1f - (a.time - r.outAt) / .7f).coerceIn(0f, 1f); if (fade <= 0f) continue
        val path = Path()
        for (i in a.grid.indices) { if (a.grid[i] != seat) continue; val x = i % N; val y = i / N; val p = lay.at(x.toFloat(), y.toFloat())
            if (x + 1 < N && a.grid[i + 1] == seat && abs(a.order[i + 1] - a.order[i]) == 1) { path.moveTo(p.x, p.y); path.lineTo(p.x + cs, p.y) }
            if (y + 1 < N && a.grid[i + N] == seat && abs(a.order[i + N] - a.order[i]) == 1) { path.moveTo(p.x, p.y); path.lineTo(p.x, p.y + cs) } }
        val flick = if (!r.alive) (.6f + .4f * sin(t * 50f)) else 1f
        if (dark) { drawPath(path, col.copy(alpha = .18f * fade * flick), style = Stroke(cs * 1.1f, cap = StrokeCap.Round)); drawPath(path, col.copy(alpha = .9f * fade * flick), style = Stroke(cs * .42f, cap = StrokeCap.Round)); drawPath(path, Color.White.copy(alpha = .8f * fade * flick), style = Stroke(cs * .14f, cap = StrokeCap.Round)) }
        else { drawPath(path, col.copy(alpha = .22f * fade * flick), style = Stroke(cs * 1.3f, cap = StrokeCap.Round)); drawPath(path, Color.Black.copy(alpha = .12f * fade), style = Stroke(cs * .62f, cap = StrokeCap.Round)); drawPath(path, col.lit(-.15f).copy(alpha = fade * flick), style = Stroke(cs * .5f, cap = StrokeCap.Round)); drawPath(path, col.lit(.45f).copy(alpha = fade * flick), style = Stroke(cs * .16f, cap = StrokeCap.Round)) }
    }
    // Riders.
    for (r in a.racers) { if (!r.alive) continue
        val k = if (stage == LightStage.PLAY) r.go.coerceIn(0f, 1f) else 0f
        val head = lay.at(r.x + Light.DX[r.dir] * k, r.y + Light.DY[r.dir] * k)
        // The trail runs right up to the bike.
        val from = lay.at(r.x.toFloat(), r.y.toFloat()); val col = LightColours[r.seat]
        if (dark) drawLine(col.copy(alpha = .9f), from, head, cs * .42f, StrokeCap.Round) else drawLine(col.lit(-.15f), from, head, cs * .5f, StrokeCap.Round)
        drawLightBike(head, cs, r.dir, col, r.boost > 0f, t, dark)
    }
    // Sparks and flashes.
    c.motes.each { m -> val p = lay.at(m.x, m.y)
        if (m.kind == 1) drawCircle(m.color.copy(alpha = (1f - m.k) * .7f), cs * (m.r + m.k * 5f), p, style = Stroke(cs * .3f * (1f - m.k)))
        else rotate(m.turn + m.spin * m.age, p) { drawRect(m.color.copy(alpha = 1f - m.k * m.k), p - Offset(m.r * cs, m.r * cs * .4f), Size(m.r * cs * 2, m.r * cs * .8f)) } }
    // The pads: turn left, boost, turn right, each upright for its person.
    for (seat in 0 until people) drawLightPad(lay, seat, a.n, c, ink, if (two) name(seat) else "")
    drawShout(ink, c.shout, t - c.shoutAt, lay.grid.center, min(size.width, size.height) * .14f, c.shoutColour, if (c.shout.length < 3) .62f else 1.4f)
}

private fun DrawScope.drawLightBike(p: Offset, cell: Float, dir: Int, col: Color, boost: Boolean, t: Float, dark: Boolean) {
    val ang = dir * 90f - 90f; val cs = cell * 1.7f
    rotate(ang, p) {
        // Pointing along +x.
        if (boost) for (k in 1..4) drawCircle(col.lit(.4f).copy(alpha = .45f / k), cs * (.5f + .1f * k + .08f * sin(t * 40f + k)), p - Offset(cs * .5f * k, 0f))
        drawCircle(SafeBrush.radialGradient(listOf(col.copy(alpha = if (dark) .55f else .35f), Color.Transparent), p, cs * 2f), cs * 2f, p)
        drawRoundRect(Color.Black.copy(alpha = .3f), p - Offset(cs * .95f, cs * .38f) + Offset(cs * .08f, cs * .14f), Size(cs * 1.9f, cs * .76f), CornerRadius(cs * .38f))
        // Wheels front and back, then the body over them.
        for (wx in listOf(-.62f, .62f)) { drawCircle(Color(0xFF1A1E28), cs * .3f, p + Offset(cs * wx, 0f)); drawCircle(col.lit(.6f), cs * .3f, p + Offset(cs * wx, 0f), style = Stroke(cs * .09f)) }
        drawRoundRect(Brush.verticalGradient(listOf(col.lit(.55f), col, col.lit(-.35f)), p.y - cs * .34f, p.y + cs * .34f), p - Offset(cs * .7f, cs * .34f), Size(cs * 1.5f, cs * .68f), CornerRadius(cs * .34f))
        drawRoundRect(Color.White.copy(alpha = .9f), p - Offset(cs * .7f, cs * .34f), Size(cs * 1.5f, cs * .68f), CornerRadius(cs * .34f), style = Stroke(cs * .07f))
        // The rider's canopy and a bright headlamp.
        drawRoundRect(Color(0xFF151A26), p - Offset(cs * .18f, cs * .2f), Size(cs * .55f, cs * .4f), CornerRadius(cs * .2f))
        drawCircle(Color.White.copy(alpha = .7f), cs * .07f, p + Offset(cs * .22f, -cs * .08f))
        drawCircle(Color.White, cs * .11f, p + Offset(cs * .74f, 0f))
    }
}

private fun DrawScope.drawLightPad(lay: LightLayout, seat: Int, seats: Int, c: LightScene, ink: TextMeasurer, label: String) {
    val r = lay.pad(seat, seats); val col = LightColours[seat]; val turn = lay.turn(seat); val m = 6f * density
    val b = Rect(r.left + m, r.top + m, r.right - m, r.bottom - m)
    drawRoundRect(col.copy(alpha = .16f), b.topLeft, b.size, CornerRadius(18 * density)); drawRoundRect(col.copy(alpha = .7f), b.topLeft, b.size, CornerRadius(18 * density), style = Stroke(2f * density))
    // Work in the person's own frame: their left to right is along "long", the depth along "short".
    val center = b.center; val long = if (turn == 0f || turn == 180f) b.width else b.height; val short = if (turn == 0f || turn == 180f) b.height else b.width
    rotate(turn, center) {
        // With a name on the pad the buttons sit a little lower and smaller, leaving the name its own strip on top.
        val named = label.isNotEmpty(); val rad = min(short * (if (named) .29f else .36f), long * .14f); val down = if (named) short * .11f else 0f
        val boostsLeft = c.arena.racers[seat].boosts
        for (k in 0..2) {
            val x = center.x + (k - 1) * long * .32f; val p = Offset(x, center.y + down); val pressed = (c.clock - c.pressed[seat][k]).let { it in 0f..0.15f }
            drawCircle(Color.Black.copy(alpha = .3f), rad, p + Offset(0f, 3f * density)); drawCircle(if (pressed) col.lit(.3f) else col.copy(alpha = .85f), rad, p + if (pressed) Offset(0f, 2f * density) else Offset.Zero)
            drawCircle(Color.White.copy(alpha = .35f), rad, p, style = Stroke(2f * density))
            val q = p + if (pressed) Offset(0f, 2f * density) else Offset.Zero
            when (k) {
                0, 2 -> { val s = if (k == 0) -1f else 1f; val arc = Path(); arc.moveTo(q.x - s * rad * .4f, q.y + rad * .4f); arc.lineTo(q.x - s * rad * .4f, q.y - rad * .15f); arc.quadraticTo(q.x - s * rad * .4f, q.y - rad * .35f, q.x - s * rad * .15f, q.y - rad * .35f); arc.lineTo(q.x + s * rad * .2f, q.y - rad * .35f)
                    drawPath(arc, Color.White, style = Stroke(rad * .18f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                    drawPath(Path().apply { moveTo(q.x + s * rad * .45f, q.y - rad * .35f); lineTo(q.x + s * rad * .15f, q.y - rad * .6f); lineTo(q.x + s * rad * .15f, q.y - rad * .1f); close() }, Color.White) }
                else -> { val bolt = Path().apply { moveTo(q.x + rad * .1f, q.y - rad * .55f); lineTo(q.x - rad * .3f, q.y + rad * .08f); lineTo(q.x - rad * .02f, q.y + rad * .08f); lineTo(q.x - rad * .12f, q.y + rad * .55f); lineTo(q.x + rad * .32f, q.y - rad * .1f); lineTo(q.x + rad * .04f, q.y - rad * .1f); close() }
                    drawPath(bolt, if (boostsLeft > 0) Color.White else Color.White.copy(alpha = .35f))
                    for (d in 0 until Light.BOOSTS) drawCircle(if (d < boostsLeft) Color.White else Color.White.copy(alpha = .25f), rad * .09f, Offset(q.x + (d - 1) * rad * .3f, q.y + rad * 1.2f)) }
            }
        }
        if (named) boardWords(ink, label, Offset(center.x, center.y - short * .5f + 11 * density), 12f, Color.White, shadow = true)
    }
}

// ==================== HOW TO PLAY AND COVER ====================

/** A round played out by computer riders to a moment, for the guide pages. */
private fun lightSample(n: Int, seed: Int, t: Float, k: Float = .6f, steer: (LightArena, Float) -> Unit = { _, _ -> }): LightArena {
    val a = LightArena(n, seed); val bots = (0 until n).map { LightBot(it, k, seed + it) }; var time = 0f
    while (time < t && a.winner == -2) { steer(a, time); bots.forEach { it.drive(a, Light.DT) }; a.step(Light.DT); time += Light.DT }
    return a
}

private fun DrawScope.lightMoment(t: Float, ink: TextMeasurer, a: LightArena, people: Int = 0) {
    val lay = LightLayout(size); drawLightFloor(lay, Look.dark); val c = LightScene(a.n, 1); c.arena = a; c.clock = t
    drawLightPlay(lay, c, people, true, LightStage.PLAY, Look.dark, ink) { LightFriendNames[it] }
}

internal val LightRacersGuide = listOf(
    GuidePage("Turn with your buttons", "Tap the arrows to turn left or right. Playing alone you can also swipe.", 3f) { t, ink ->
        val a = lightSample(2, 4, 1.2f + t * .9f); lightMoment(t, ink, a, 1)
        val lay = LightLayout(size); val pad = lay.pad(0, 2); drawFinger(Offset(pad.left + pad.width * .18f, pad.center.y), lay.band * .5f, 1f, (t % 1f) < .3f)
    },
    GuidePage("Do not hit a wall", "Riding into any wall or trail puts you out. Last rider wins the round.", 3f) { t, ink ->
        lightMoment(t, ink, lightSample(2, 9, 4f + t * 2f, .1f))
    },
    GuidePage("Boost to cut across", "The middle button is a burst of speed. Three a round.", 3f) { t, ink ->
        lightMoment(t, ink, lightSample(3, 12, 1.5f + t * 1.2f) { a, time -> if (time in 1f..1.05f) a.boost(0) })
    },
    GuidePage("Up to four riders", "Play the computer or friends round one phone, each with a corner.", 3f) { t, ink ->
        lightMoment(t, ink, lightSample(4, 5, 2f + t * 1.4f), 4)
    }
)

internal fun DrawScope.drawLightRacersCover() {
    val h = min(size.width, size.height); val c = center; val r = h * .44f
    drawRoundRect(Color(0xFF070A14), c - Offset(r, r), Size(r * 2, r * 2), CornerRadius(h * .08f))
    for (i in 0..8) { val x = c.x - r + i * r / 4; drawLine(Color(0xFF2A4A7A).copy(alpha = .5f), Offset(x, c.y - r), Offset(x, c.y + r), 1.5f); drawLine(Color(0xFF2A4A7A).copy(alpha = .5f), Offset(c.x - r, c.y - r + i * r / 4), Offset(c.x + r, c.y - r + i * r / 4), 1.5f) }
    val u = r / 4
    for ((col, pts) in listOf(LightColours[0] to listOf(Offset(-3f, 3.4f), Offset(-3f, -1f), Offset(1f, -1f), Offset(1f, -3f)), LightColours[1] to listOf(Offset(3.4f, -3f), Offset(3f, 2f), Offset(-1f, 2f), Offset(-1f, .4f)))) {
        val p = Path(); pts.forEachIndexed { i, o -> val q = c + o * u; if (i == 0) p.moveTo(q.x, q.y) else p.lineTo(q.x, q.y) }
        drawPath(p, col.copy(alpha = .25f), style = Stroke(u * .9f, cap = StrokeCap.Round, join = StrokeJoin.Round)); drawPath(p, col, style = Stroke(u * .34f, cap = StrokeCap.Round, join = StrokeJoin.Round)); drawPath(p, Color.White, style = Stroke(u * .1f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        val end = c + pts.last() * u; val dir = pts.last() - pts[pts.size - 2]; val d = if (abs(dir.x) > abs(dir.y)) (if (dir.x > 0) 1 else 3) else (if (dir.y > 0) 2 else 0)
        drawLightBike(end, u * .9f, d, col, false, 0f, true)
    }
}
