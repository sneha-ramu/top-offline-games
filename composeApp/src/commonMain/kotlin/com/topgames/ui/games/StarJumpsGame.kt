package com.topgames.ui.games

import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** Marble colours by seat. */
private val StarColors = listOf(Color(0xFFE5484D), Color(0xFF3E7BFA), Color(0xFF2FB36B), Color(0xFFF5B82E), Color(0xFF9B5DE5), Color(0xFFFF8A3D))
private val StarNames = listOf("Red", "Blue", "Green", "Yellow", "Purple", "Orange")

/** A glass marble from above: deep colour, a twist of white inside, a bright window of light. */
private fun DrawScope.drawStarMarble(c: Offset, r: Float, color: Color) {
    val deep = lerp(color, Color(0xFF10060C), .55f); val lit = lerp(color, Color.White, .45f)
    drawCircle(SafeBrush.radialGradient(listOf(lit, color, deep), c - Offset(r * .25f, r * .32f), r * 1.35f), r, c)
    // The twist inside the glass.
    for (k in 0..2) { val a = k * 2.1f + .4f; drawArc(Color.White.copy(alpha = .28f), a * 57.3f, 95f, false, c - Offset(r * .62f, r * .62f) + Offset(cos(a) * r * .06f, sin(a) * r * .06f), Size(r * 1.24f, r * 1.24f), style = Stroke(r * .14f, cap = StrokeCap.Round)) }
    drawCircle(SafeBrush.radialGradient(listOf(Color.Transparent, deep.copy(alpha = .55f)), c, r), r, c)
    // Light passes through and pools on the far side.
    drawCircle(SafeBrush.radialGradient(listOf(lit.copy(alpha = .7f), Color.Transparent), c + Offset(r * .32f, r * .38f), r * .5f), r * .5f, c + Offset(r * .32f, r * .38f))
    drawOval(Color.White.copy(alpha = .9f), c - Offset(r * .56f, r * .62f), Size(r * .46f, r * .30f))
    drawCircle(Color.White.copy(alpha = .55f), r * .08f, c + Offset(r * .18f, -r * .5f))
}
private class StarMarbles(val r: Float, density: Density) {
    private val side = (r * 2.3f).toInt() + 2
    private val maps = StarColors.map { col -> boardPicture(side, side, density) { drawStarMarble(Offset(side / 2f, side / 2f), r, col) } }
    fun DrawScope.marble(seat: Int, at: Offset, k: Float = 1f, lift: Float = 0f, alpha: Float = 1f) {
        if (alpha <= 0f) return
        drawContact(at + Offset(r * (.12f + lift * .6f), r * (.30f + lift * .9f)), r * (1.0f + lift * .2f) * k, r * (.85f + lift * .15f) * k, (.48f - lift * .22f) * alpha)
        putPicture(maps[seat % 6], at - Offset(0f, lift * r * 1.2f), side * k * (1f + lift * .08f), alpha = alpha)
    }
}
private object StarPictures { private val sets = LinkedHashMap<Int, StarMarbles>(); fun of(r: Float, d: Density) = sets.getOrPut(r.toInt()) { if (sets.size > 5) sets.remove(sets.keys.first()); StarMarbles(r, d) } }

/** Where every hole sits on a round board [side] wide; the bottom point is seat 0. */
internal class StarSpace(val side: Float) {
    val h = side / 2f / 9.05f; val w = h / .8660254f; val c = Offset(side / 2, side / 2)
    private val at = Array(StarJumps.N) { i -> val (x, _, z) = StarJumps.Holes[i]; c + Offset((x + z / 2f) * w, z * h) }
    fun at(i: Int) = at[i]
    fun near(o: Offset): Int? { var best: Int? = null; var bd = w * .55f; for (i in 0 until StarJumps.N) { val d = (at[i] - o).getDistance(); if (d < bd) { bd = d; best = i } }; return best }
    val marble get() = w * .42f
}

@Composable
internal fun StarJumpsGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) { val mode = boardMode(game.id, state); key(mode) { StarJumpsTable(game, state, store, mode) } }

@Composable
private fun StarJumpsTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, mode: BoardMode) {
    val session = state.gameSessionKey; val friends = mode == BoardMode.FRIENDS; val endless = mode == BoardMode.ENDLESS; val slot = mode.slot(game.id)
    val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<StarState>(store, slot, session) { it.friend == friends && it.endless == endless && it.players in listOf(2, 3, 4, 6) && it.seats.size == it.players && 1 in it.seats && (mode != BoardMode.LEVELS || it.level == level) && !StarJumps.over(it) }
    var now by remember(session) { mutableStateOf(saved ?: StarJumps.new(level, Random.nextInt(1, 1_000_000), if (friends) listOf(1, 1) else listOf(1, 2), endless, friends)) }
    var closed by remember(session) { mutableStateOf(false) }; var asking by remember(session) { mutableStateOf(friends && saved == null) }
    AutoSaveGame(store, slot, session, inProgress = !closed) { now }

    val starJolt = remember(session) { Animatable(0f) }
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; fun jolt() { scope.launch { starJolt.snapTo(1f); starJolt.animateTo(0f, spring(dampingRatio = .2f, stiffness = 650f)) }; haptic.performHapticFeedback(HapticFeedbackType.LongPress) }; val sparks = remember(session) { Sparks() }; val word = remember(session) { RaceWord() }
    val board = remember(now.moves, now.seats) { StarJumps.board(now) }; val winner = remember(now.moves, now.seats) { StarJumps.winner(now, board) }; val over = winner >= 0
    val turn = board.turn; val person = now.seats[turn] == 1 && !over
    val strength = if (endless) now.strength else level

    var pick by remember(session) { mutableStateOf<Int?>(null) }; var hint by remember(session) { mutableStateOf<List<Int>?>(null) }; var thinking by remember(session) { mutableStateOf(false) }
    val hop = remember(session) { Animatable(0f) }; var flying by remember(session) { mutableStateOf<Pair<List<Int>, Int>?>(null) }; var busy by remember(session) { mutableStateOf(false) }
    var ready by remember(session) { mutableStateOf(over) }; var spaceNow by remember { mutableStateOf<StarSpace?>(null) }
    val reach = remember(board, pick) { pick?.let { StarJumps.reach(board.cells, it) } ?: emptyMap() }
    fun name(seat: Int) = when { friends -> StarNames[seat]; seat == 0 -> "You"; else -> if (now.players == 2) "Computer" else "Computer ${StarNames[seat]}" }
    fun face(seat: Int) = if (now.seats[seat] == 2) computerFace(strength + seat) else if (friends) raceFace(seat % 4, 1) else 0
    fun inGoal(seat: Int) = StarJumps.Camp[StarJumps.goal(now, seat)].count { board.cells[it] == seat + 1 }
    fun start(next: StarState) { now = next; pick = null; hint = null; ready = false; flying = null; busy = false }

    fun commit(path: List<Int>) {
        val next = StarJumps.play(now, path); if (next === now) return
        val seat = board.turn; val before = inGoal(seat)
        now = next; pick = null; hint = null; busy = true
        scope.launch {
            flying = path to seat; hop.snapTo(0f); store.playClip("marble_lift.wav", seat % 3 - 1, .6f)
            for (i in 1 until path.size) {
                hop.animateTo(i.toFloat(), tween(if (path.size == 2 && StarJumps.dist(path[0], path[1]) == 1) 240 else 300, easing = LinearEasing))
                store.playClip("marble_click_${1 + i % 3}.wav", (i * 2).coerceAtMost(6) - 2, if (i == path.size - 1) .9f else .6f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            if (path.size > 3) spaceNow?.let { sp -> launch { word.say("${path.size - 1} jumps!", sp.at(path.last()) - Offset(0f, sp.w)) } }
            val g = StarJumps.Camp[StarJumps.goal(now, seat)].count { StarJumps.board(now).cells[it] == seat + 1 }
            if (g > before) spaceNow?.let { sp -> sparks.burst(sp.at(path.last()), StarColors[seat], sp.w * .7f, 8) }
            flying = null; busy = false
        }
    }
    val computerOn = !person && !over && !closed && !asking
    ComputerTurn(now.moves.size, computerOn, { thinking = it }, { busy }, 420, think = { _ -> val place = now; StarJumps.think(place, if (endless) place.strength else place.level) }) { path -> if (path.size >= 2) commit(path) }

    LaunchedEffect(over, busy) {
        if (!over || busy) { if (!over) ready = false; return@LaunchedEffect }
        if (ready) return@LaunchedEffect
        val w = winner; val you = if (friends) null else w == 0
        if (friends || you == true) { store.playClip("pawn_home.wav"); haptic.performHapticFeedback(HapticFeedbackType.LongPress); spaceNow?.let { sp -> repeat(4) { sparks.burst(sp.c + Offset(cos(it * 1.57f) * sp.w * 3, sin(it * 1.57f) * sp.w * 3), StarColors[w], sp.w, 16, 1.4f) } } } else store.playClip("board_check.wav", -5, .6f)
        delay(1200)
        if (mode != BoardMode.LEVELS) { if (!friends) { now = now.copy(tally = if (you == true) now.tally.youWon() else now.tally.theyWon()); if (endless && you == true) store.updateVaultBestScore(game, StarJumps.score(now, now.strength)) }; ready = true; return@LaunchedEffect }
        closed = true
        if (you == true) store.recordVaultWin(game, StarJumps.score(now), "All home first!", StarJumps.stars(now)) else store.recordVaultLoss(game, "${name(w)} got home first", "Build ladders: leave marbles where yours can jump over them.")
    }

    val tools: @Composable (Modifier, Boolean) -> Unit = { m, wide ->
        ToolGrid(m, wide,
            { ToolTile(it, Icons.AutoMirrored.Rounded.Undo, "Undo", ready = StarJumps.canUndo(now) && !thinking && !busy && !closed) { start(StarJumps.undo(now).copy(tally = now.tally)); store.playClip("board_lift.wav") } },
            { ToolTile(it, Icons.Rounded.Lightbulb, "Hint", active = hint != null, ready = person && !thinking && !busy) { store.playTap(); hint = StarJumps.hint(now); now = now.copy(helps = now.helps + 1); pick = hint?.first() } },
            { ToolTile(it, Icons.Rounded.Groups, "Players", ready = !thinking && !busy) { store.playTap(); asking = true } },
            { if (friends) FriendsTool(it, store, game.id, mode) else EndlessTool(it, store, game.id, endless, ready = !thinking) })
    }
    val strip: @Composable (Modifier, Boolean) -> Unit = { m, _ ->
        Row(m, horizontalArrangement = Arrangement.spacedBy(6.dp)) { for (seat in 0 until now.players) StarSeatChip(Modifier.weight(1f), face(seat), if (now.players > 3) (if (seat == 0 && !friends) "You" else StarNames[seat]) else name(seat), inGoal(seat), StarColors[seat], seat == turn && !over, over && winner == seat) }
    }
    val status: @Composable (Modifier, Boolean) -> Unit = { m, wide ->
        val line = when {
            over -> if (friends || winner == 0) "${name(winner)} got every marble home" else "${name(winner)} got home first"
            !person -> "Thinking"
            pick == null -> if (mode == BoardMode.LEVELS) "Level $level · all home first" else "Touch one of your marbles"
            reach.isEmpty() -> "That marble cannot move"
            else -> if (reach.values.any { it.size > 2 || StarJumps.dist(it[0], it[1]) > 1 }) "Glowing paths are jumps" else "Choose where it goes"
        }
        SeatCard(m, face(turn), name(turn), line, !over, if (over) (if (winner == turn) Mood.HAPPY else Mood.CALM) else Mood.CALM, thinking, swatch = { drawStarMarble(center, size.width * .45f, StarColors[turn]) }, face = if (wide) 46.dp else 40.dp)
    }
    BoardTable(strip, status, tools) { _ ->
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val side = constraints.maxWidth; val density = LocalDensity.current; val camps = remember(now.players) { List(6) { k -> StarJumps.layout(now.players).indexOf(k).takeIf { it >= 0 } ?: StarJumps.layout(now.players).indexOf((k + 3) % 6).let { if (it >= 0) -(it + 1) else -99 } } }
            val sp = remember(side) { StarSpace(side.toFloat()) }; SideEffect { spaceNow = sp }
            val art = remember(side, camps) { boardPicture(side, side, density) { drawStarBoard(sp, camps) } }; val set = remember(side) { StarPictures.of(sp.marble, density) }
            val pulse = rememberPulse(true)
            val cellsNow by rememberUpdatedState(board.cells); val turnNow by rememberUpdatedState(turn); val free by rememberUpdatedState(person && !busy && !thinking); val reachNow by rememberUpdatedState(reach)
            val go by rememberUpdatedState({ i: Int ->
                val r = reachNow[i]
                when {
                    r != null -> commit(r)
                    cellsNow[i] == turnNow + 1 -> { pick = if (pick == i) null else i; hint = hint?.takeIf { it.first() == pick }; store.playClip("marble_lift.wav", 0, .45f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                    else -> { store.playClip("board_slide.wav", 0, .3f); if (pick != null) jolt(); if (pick != null) spaceNow?.let { sp2 -> scope.launch { word.say("Not from here", sp2.at(i)) } } }
                }
            })
            var drag by remember { mutableStateOf<Offset?>(null) }
            Canvas(Modifier.fillMaxSize().graphicsLayer { translationX = starJolt.value * 7.dp.toPx() }.semantics { contentDescription = "Star board. " + if (over) "${name(winner)} wins." else "${name(turn)} to play. You have ${inGoal(0)} of 10 home." }
                .pointerInput(session, sp) {
                    awaitEachGesture {
                        val down = awaitFirstDown(); if (!free) return@awaitEachGesture; val i0 = sp.near(down.position) ?: return@awaitEachGesture; down.consume()
                        val own = cellsNow[i0] == turnNow + 1; val was = pick == i0; if (own && !was) go(i0)
                        var moved = false
                        while (true) { val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break; ch.consume(); if (own && (ch.position - down.position).getDistance() > sp.w * .4f) { moved = true; drag = ch.position }; if (ch.changedToUp() || !ch.pressed) break }
                        val end = drag; drag = null
                        if (moved && end != null) { val j = sp.near(end); if (j != null && j != i0) go(j) } else if (!own || was) go(i0)
                    }
                }) {
                drawCircle(Color(0xFF1A0B14).copy(alpha = .16f), side / 2f * .99f, sp.c + Offset(0f, sp.h * .5f)); drawImage(art)
                val q = pulse(); val fly = flying
                // The last turn's way, faintly, so everyone can follow what happened.
                val lastWay = fly?.first ?: now.moves.lastOrNull()
                if (lastWay != null && fly == null) starPath(sp, lastWay, StarColors[(board.turn + now.players - 1) % now.players], .28f)
                // Where the chosen marble can go: steps as dots, jumps as glowing paths.
                if (person && !busy) for ((dest, way) in reach) { val jump = way.size > 2 || StarJumps.dist(way[0], way[1]) > 1; if (jump) starPath(sp, way, StarColors[turn], .30f + .15f * q); drawCircle(Color(0xFFFFF4DC).copy(alpha = .55f + .3f * q), sp.marble * (if (jump) .55f else .45f), sp.at(dest)); drawCircle(StarColors[turn].copy(alpha = .8f), sp.marble * (if (jump) .55f else .45f), sp.at(dest), style = Stroke(sp.w * .05f)) }
                hint?.let { way -> starPath(sp, way, Color(0xFFFFC93C), .6f + .35f * q); drawCircle(Color(0xFFFFC93C), sp.marble * (1.1f + .08f * q), sp.at(way.last()), style = Stroke(sp.w * .08f)) }
                with(set) {
                    for (i in 0 until StarJumps.N) { val who = board.cells[i]; if (who == 0) continue
                        if (fly != null && fly.first.last() == i) continue
                        if (drag != null && pick == i) continue
                        val lifted = pick == i && person
                        if (lifted) drawCircle(SafeBrush.radialGradient(listOf(StarColors[who - 1].copy(alpha = .55f), Color.Transparent), sp.at(i), sp.marble * 1.8f), sp.marble * 1.8f, sp.at(i))
                        marble(who - 1, sp.at(i), lift = if (lifted) .4f + .08f * q else 0f) }
                    if (fly != null) { val (way, seat) = fly; val pts = way.map { sp.at(it) }; val (o, arc) = hopAt(pts, hop.value); val steps = way.size == 2 && StarJumps.dist(way[0], way[1]) == 1
                        starPath(sp, way.take(hop.value.toInt() + 2), StarColors[seat], .55f); marble(seat, o, lift = arc * (if (steps) .35f else 1.1f)) }
                    drag?.let { d -> pick?.let { p -> marble(board.cells[p] - 1, d - Offset(0f, sp.w * .4f), 1.05f, .8f) } }
                }
            }
            SparkLayer(sparks, Modifier.fillMaxSize()); RaceWordLayer(word, Modifier.fillMaxSize())
            RoundCard(ready && over && !closed, face(winner.coerceAtLeast(0)), if (friends || winner == 0) Mood.HAPPY else Mood.CALM,
                if (!friends && winner == 0) "You win!" else "${name(winner.coerceAtLeast(0))} wins!", (0 until now.players).joinToString("   ") { "${StarNames[it]} ${inGoal(it)}/10" },
                if (friends) null else now.tally, "You" to "Computer", "Next game") {
                store.playTap(); start(StarJumps.next(now, if (friends) null else winner == 0, Random.nextInt(1, 1_000_000)))
            }
        }
    }
    if (asking) StarPlayers(now.seats, friends, if (now.moves.isNotEmpty() || !friends) ({ asking = false }) else null) { seats -> store.playTap(); asking = false; start(StarJumps.new(level, Random.nextInt(1, 1_000_000), seats, endless, friends, now.strength).copy(tally = now.tally)) }
}

/** A glowing line through the holes of a turn. */
private fun DrawScope.starPath(sp: StarSpace, way: List<Int>, color: Color, alpha: Float) {
    if (way.size < 2) return
    val p = Path().apply { moveTo(sp.at(way[0]).x, sp.at(way[0]).y); for (i in 1 until way.size) { val a = sp.at(way[i - 1]); val b = sp.at(way[i]); val mid = (a + b) / 2f - Offset(0f, sp.w * .35f); quadraticTo(mid.x, mid.y, b.x, b.y) } }
    drawPath(p, color.copy(alpha = alpha * .45f), style = Stroke(sp.w * .34f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(p, Color.White.copy(alpha = alpha), style = Stroke(sp.w * .09f, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

@Composable
private fun StarSeatChip(modifier: Modifier, who: Int, name: String, home: Int, color: Color, turn: Boolean, won: Boolean) {
    val glow by animateFloatAsState(if (turn) 1f else 0f, spring(stiffness = Spring.StiffnessMediumLow))
    Surface(modifier.height(48.dp).semantics { contentDescription = "$name, $home of 10 home${if (turn) ", playing now" else ""}" }, shape = RoundedCornerShape(16.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = if (turn) 8.dp else 3.dp, border = BorderStroke((1.2f + 1.6f * glow).dp, lerp(Look.Edge, Look.Honey, glow))) {
        Row(Modifier.padding(horizontal = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Canvas(Modifier.size(32.dp)) { if (glow > .01f) drawCircle(SafeBrush.radialGradient(listOf(Look.Honey.copy(alpha = .8f * glow), Color.Transparent), center, size.width * .64f), size.width * .64f); drawFace(who, center, size.width * .44f, if (won) Mood.HAPPY else Mood.CALM); drawStarMarble(Offset(size.width * .84f, size.height * .84f), size.width * .16f, color) }
            Column(Modifier.weight(1f)) {
                Text(name, fontSize = 13.sp, lineHeight = 15.sp, fontWeight = FontWeight.Bold, color = Look.InkSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("$home/10", fontSize = 15.sp, lineHeight = 17.sp, fontWeight = FontWeight.Black, maxLines = 1)
            }
        }
    }
}

/** How many play (2, 3, 4 or 6), and for two people's games, who is a person and who is the computer. */
@Composable
private fun StarPlayers(start: List<Int>, friends: Boolean, onClose: (() -> Unit)?, onStart: (List<Int>) -> Unit) {
    var count by remember { mutableStateOf(start.size) }; var kinds by remember { mutableStateOf(List(6) { start.getOrElse(it) { if (friends) 1 else 2 } }) }
    val seats = kinds.take(count).let { if (friends) it else listOf(1) + List(count - 1) { 2 } }
    androidx.compose.ui.window.Popup(alignment = Alignment.Center, onDismissRequest = { onClose?.invoke() }, properties = androidx.compose.ui.window.PopupProperties(focusable = true)) {
        Surface(Modifier.padding(14.dp).widthIn(max = 360.dp), shape = RoundedCornerShape(28.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 18.dp, border = BorderStroke(1.dp, Look.Edge)) {
            Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text("Who is playing?", fontSize = 20.sp, lineHeight = 25.sp, fontWeight = FontWeight.Black)
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Look.CreamDeep).padding(4.dp)) { for (n in listOf(2, 3, 4, 6)) Box(Modifier.weight(1f).clip(RoundedCornerShape(13.dp)).background(if (count == n) Look.Plum else Color.Transparent).clickable { count = n }.padding(vertical = 9.dp).semantics { contentDescription = "$n players" }, contentAlignment = Alignment.Center) { Text("$n", fontSize = 16.sp, fontWeight = FontWeight.Black, color = if (count == n) Color.White else Look.Ink) } }
                // The star with the points in play coloured.
                Canvas(Modifier.size(96.dp)) { val lay = StarJumps.layout(count); val c = center; for (k in 0..5) { val (a, _, b) = StarJumps.Points[k]; val dir = Offset((a + b / 2f), b * .866f).let { it / it.getDistance() }; val seat = lay.indexOf(k)
                    val tip = c + dir * size.width * .46f; val side = Offset(-dir.y, dir.x) * size.width * .13f; val base = c + dir * size.width * .2f
                    drawPath(Path().apply { moveTo(tip.x, tip.y); lineTo(base.x + side.x, base.y + side.y); lineTo(base.x - side.x, base.y - side.y); close() }, if (seat >= 0) StarColors[seat] else Look.CreamDeep) }
                    drawCircle(Look.CreamDeep, size.width * .22f, c) }
                if (friends) for (row in (0 until count).chunked(3)) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { for (s in row) {
                    val v = kinds[s]
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(Look.CreamDeep).clickable(onClickLabel = "Change") { kinds = kinds.mapIndexed { i, x -> if (i == s) 3 - x else x } }.padding(vertical = 7.dp).semantics { contentDescription = "${StarNames[s]}: ${if (v == 1) "Person" else "Computer"}" }, horizontalAlignment = Alignment.CenterHorizontally) {
                        Canvas(Modifier.size(30.dp)) { drawStarMarble(center, size.width * .45f, StarColors[s]) }
                        Text(StarNames[s], fontSize = 13.sp, fontWeight = FontWeight.Black); Text(if (v == 1) "Person" else "Computer", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Look.Accent)
                    }
                } }
                val fit = 1 in seats
                Text(if (!fit) "At least one person is needed" else if (friends) "Touch a colour to change who plays it." else "You play red at the bottom; the computer takes the rest.", fontSize = 13.sp, color = Look.InkSoft, textAlign = TextAlign.Center)
                LookButton("Start", Modifier.fillMaxWidth(), height = 50.dp) { if (fit) onStart(seats) }
                if (onClose != null) LookButton("Keep playing", Modifier.fillMaxWidth(), quiet = true, height = 44.dp) { onClose() }
            }
        }
    }
}

/**
 * A round board of turned cherry with a maple face. The star is inlaid: the points in play take their players' colours
 * (a seat's own point strongly, its goal softly), the others stay plain. Every hole is a little cup.
 */
private fun DrawScope.drawStarBoard(sp: StarSpace, camps: List<Int>) {
    val c = sp.c; val R = size.width / 2f * .985f
    drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFB2613A), Color(0xFF7A3B1E), Color(0xFF4E2412)), c - Offset(R * .3f, R * .35f), R * 1.4f), R, c)
    for (i in 0..5) drawCircle(Color.Black.copy(alpha = .05f), R * (.93f + i * .01f), c, style = Stroke(R * .004f))
    val face = R * .9f
    drawCircle(Color(0xFFDDB272), face + R * .015f, c)
    starClipCircle(c, face) { drawWood(Rect(c.x - face, c.y - face, c.x + face, c.y + face), Woods.Maple, 77, along = true, fine = .5f, strong = .2f) }
    drawCircle(Color(0xFFC9A24A), face, c, style = Stroke(R * .012f))
    drawCircle(SafeBrush.radialGradient(listOf(Color.White.copy(alpha = .22f), Color.Transparent), c - Offset(face * .35f, face * .4f), face), face, c)
    // The star: six points and the middle.
    val w = sp.w
    for (k in 0..5) { val holes = StarJumps.Camp[k]; val pts = holes.map { sp.at(it) }; val tip = sp.at(StarJumps.Tip[k])
        val far = pts.maxByOrNull { (it - tip).getDistance() } ?: continue
        val corner = pts.filter { (it - tip).getDistance() > (far - tip).getDistance() - w * .2f }
        val a = corner.minByOrNull { it.x * 3 + it.y } ?: continue; val b = corner.maxByOrNull { it.x * 3 + it.y } ?: continue
        val out = (tip - c).let { it / it.getDistance() } * w * .75f; val sideA = (a - b).let { it / it.getDistance() } * w * .62f
        val path = Path().apply { moveTo(tip.x + out.x, tip.y + out.y); lineTo(a.x + sideA.x - out.x * .15f, a.y + sideA.y - out.y * .15f); lineTo(b.x - sideA.x - out.x * .15f, b.y - sideA.y - out.y * .15f); close() }
        val seat = camps[k]; val col = when { seat >= 0 -> StarColors[seat].copy(alpha = .55f); seat > -99 -> StarColors[-seat - 1].copy(alpha = .22f); else -> Color(0xFFB98A52).copy(alpha = .14f) }
        drawPath(path, col); drawPath(path, Color(0xFF6E3A1A).copy(alpha = .35f), style = Stroke(w * .04f, join = StrokeJoin.Round)) }
    // Lines between neighbouring holes, cut lightly.
    for (i in 0 until StarJumps.N) for (d in 0..2) { val j = StarJumps.Near[i][d]; if (j >= 0) drawLine(Color(0xFF6E3A1A).copy(alpha = .18f), sp.at(i), sp.at(j), w * .03f) }
    for (i in 0 until StarJumps.N) { val o = sp.at(i); val r = w * .2f
        drawCircle(SafeBrush.radialGradient(listOf(Color(0xFF2E1406).copy(alpha = .9f), Color(0xFF6A3A16).copy(alpha = .75f)), o - Offset(0f, r * .25f), r * 1.2f), r, o)
        drawArc(Color.White.copy(alpha = .5f), 20f, 140f, false, o - Offset(r, r), Size(r * 2, r * 2), style = Stroke(r * .18f)) }
}
private inline fun DrawScope.starClipCircle(c: Offset, r: Float, block: DrawScope.() -> Unit) = clipPath(Path().apply { addOval(Rect(c, r)) }, block = block)

// ==================== COVER AND GUIDE ====================

private fun starSwell(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
private object StarArtCache { private val maps = HashMap<Pair<Int, List<Int>>, ImageBitmap>(); fun of(s: Int, camps: List<Int>, d: Density, sp: StarSpace) = maps.getOrPut(s to camps) { if (maps.size > 6) maps.clear(); boardPicture(s, s, d) { drawStarBoard(sp, camps) } } }
/** A piece of the board seen close, centred on hole [focus], with marbles [at] (hole to seat). */
private fun DrawScope.starScene(zoom: Float, focus: Int, at: Map<Int, Int>, extra: DrawScope.(StarSpace, StarMarbles) -> Unit = { _, _ -> }) {
    val s = minOf(size.width, size.height) * zoom; val sp = StarSpace(s); val f = sp.at(focus); val o = Offset(size.width / 2 - f.x, size.height / 2 - f.y)
    clipRect { translate(o.x, o.y) {
        drawImage(StarArtCache.of(s.toInt(), listOf(0, -99, -99, -1, -99, -99), this, sp)); val set = StarPictures.of(sp.marble, this)
        with(set) { for ((i, seat) in at) marble(seat, sp.at(i)) }; extra(sp, set)
    } }
}
private fun starHole(x: Int, z: Int) = StarJumps.at(x, -x - z, z)

internal val StarJumpsCover: DrawScope.(TextMeasurer) -> Unit = {
    val holes = StarJumps.Camp[0]; val goal = StarJumps.Camp[3]
    val at = HashMap<Int, Int>(); holes.take(6).forEach { at[it] = 0 }; goal.take(4).forEach { at[it] = 1 }
    at[starHole(0, 2)] = 0; at[starHole(1, 0)] = 1; at[starHole(-1, -1)] = 0; at[starHole(2, -2)] = 2; at[starHole(-2, 3)] = 2
    starScene(1.0f, starHole(0, 0), at) { sp, set -> starPath(sp, listOf(starHole(0, 4), starHole(0, 2), starHole(0, 0), starHole(0, -2)), StarColors[0], .7f) }
}

internal val StarJumpsGuide = listOf(
    GuidePage("Race to the far point", "Move all ten marbles into the point opposite your own.", 4f) { t, _ ->
        val k = starSwell(t, .4f, 3.4f); val at = HashMap<Int, Int>(); StarJumps.Camp[0].forEach { at[it] = 0 }; StarJumps.Camp[3].forEach { at[it] = 1 }
        starScene(.95f, starHole(0, 0), at) { sp, set -> val a = sp.at(StarJumps.Tip[0]); val b = sp.at(StarJumps.Tip[3]); drawLine(Color(0xFFFFC93C).copy(alpha = .7f), a, a + (b - a) * k, sp.w * .2f, StrokeCap.Round) }
    },
    GuidePage("Step to a free hole", "Move one marble to any empty hole next to it.", 3.6f) { t, _ ->
        val k = starSwell(t, 1f, 1.5f)
        starScene(2.4f, starHole(0, 1), mapOf(starHole(0, 2) to 0, starHole(1, 2) to 0, starHole(-1, 0) to 1)) { sp, set ->
            with(set) { marble(0, boardGlide(sp.at(starHole(0, 1)), sp.at(starHole(0, 0)), k), lift = liftAt(k) * .35f) }
            drawFinger(sp.at(starHole(0, if (t < 1.2f) 1 else 0)) + Offset(0f, sp.marble * .8f), sp.marble * 2.4f, 1f - starSwell(t, 1.6f, 2f), pressed = t in .4f..1.4f) }
    },
    GuidePage("Jump, and jump again", "Hop over any marble into the hole behind it. Keep going while you can.", 4.4f) { t, _ ->
        val way = listOf(starHole(0, 3), starHole(0, 1), starHole(0, -1), starHole(2, -3))
        val k = (starSwell(t, .8f, 3.2f) * 3f)
        starScene(1.7f, starHole(0, 0), mapOf(starHole(0, 2) to 1, starHole(0, 0) to 2, starHole(1, -2) to 1)) { sp, set ->
            starPath(sp, way, StarColors[0], .55f); val (o, arc) = hopAt(way.map { sp.at(it) }, k); with(set) { marble(0, o, lift = arc * 1.1f) } }
    },
    GuidePage("Two to six players", "Play the computer, or friends around one screen.", 3.6f) { t, _ ->
        val at = HashMap<Int, Int>(); for ((seat, k) in StarJumps.layout(6).withIndex()) StarJumps.Camp[k].forEach { at[it] = seat }
        starScene(.95f, starHole(0, 0), at) { sp, _ -> val q = .5f + .5f * sin(t * 4f); drawCircle(Color(0xFFFFC93C).copy(alpha = .35f * q), sp.w * 2.2f, sp.at(StarJumps.Tip[0]) + (sp.c - sp.at(StarJumps.Tip[0])) * .2f) }
    }
)
