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
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

private val GoNames = "Black" to "White"
private val GoKaya = WoodTone(Color(0xFFEFC27E), Color(0xFFDDA45A), Color(0xFFA9692B))

/** A slate stone (0) or a clam-shell stone (1) with its stripes turned by [turn]. Light from the upper left, a soft sheen on the slate. */
private fun DrawScope.drawGoStone(c: Offset, r: Float, color: Int, turn: Float = 0f) {
    if (color == 0) {
        drawCircle(SafeBrush.radialGradient(listOf(Color(0xFF4A4A52), Color(0xFF1E1E24), Color(0xFF09090C)), c - Offset(r * .32f, r * .40f), r * 1.4f), r, c)
        drawCircle(SafeBrush.radialGradient(listOf(Color(0xFF9A9AA8).copy(alpha = .55f), Color.Transparent), c - Offset(r * .36f, r * .44f), r * .62f), r * .62f, c - Offset(r * .36f, r * .44f))
        drawCircle(SafeBrush.radialGradient(listOf(Color.White.copy(alpha = .55f), Color.Transparent), c - Offset(r * .40f, r * .48f), r * .22f), r * .22f, c - Offset(r * .40f, r * .48f))
        drawArc(Color.White.copy(alpha = .10f), 20f, 80f, false, c - Offset(r * .86f, r * .86f), Size(r * 1.72f, r * 1.72f), style = Stroke(r * .06f))
    } else {
        drawCircle(SafeBrush.radialGradient(listOf(Color.White, Color(0xFFF3EEE4), Color(0xFFCFC6B6)), c - Offset(r * .34f, r * .42f), r * 1.45f), r, c)
        // The growth lines of the shell, slightly curved, at the stone's own angle.
        rotate(turn, c) {
            for (i in -5..5) { val y = c.y + i * r * .17f; val half = sqrt((r * r - (y - c.y) * (y - c.y)).coerceAtLeast(0f)) * .94f; if (half < r * .1f) continue
                drawArc(Color(0xFFB5A890).copy(alpha = if (i % 2 == 0) .20f else .12f), 200f, 140f, false, Offset(c.x - half, y - r * .06f), Size(half * 2, r * .5f), style = Stroke(r * .028f)) }
        }
        drawCircle(SafeBrush.radialGradient(listOf(Color.White.copy(alpha = .95f), Color.Transparent), c - Offset(r * .34f, r * .42f), r * .55f), r * .55f, c - Offset(r * .34f, r * .42f))
        drawCircle(Color(0xFF8F8270).copy(alpha = .40f), r * .975f, c, style = Stroke(r * .045f))
    }
}
private class GoStones(val r: Float, density: Density) {
    private val side = (r * 2.2f).toInt() + 2
    private val black = boardPicture(side, side, density) { drawGoStone(Offset(side / 2f, side / 2f), r, 0) }
    private val white = (0 until 4).map { k -> boardPicture(side, side, density) { drawGoStone(Offset(side / 2f, side / 2f), r, 1, k * 45f - 30f) } }
    fun DrawScope.stone(color: Int, at: Offset, k: Float = 1f, lift: Float = 0f, alpha: Float = 1f, which: Int = 0) {
        if (alpha <= 0f) return
        drawContact(at + Offset(r * (.12f + lift * .4f), r * (.18f + lift * .5f)), r * (1.04f + lift * .1f) * k, r * (.98f + lift * .1f) * k, (.50f - lift * .2f) * alpha)
        putPicture(if (color == 0) black else white[which and 3], at - Offset(0f, lift * r * .8f), side * k, alpha = alpha)
    }
}
private object GoPictures { private val sets = LinkedHashMap<Int, GoStones>(); fun of(r: Float, d: Density) = sets.getOrPut(r.toInt()) { if (sets.size > 5) sets.remove(sets.keys.first()); GoStones(r, d) } }

/** The board from above with its thick front edge. Points are where the lines cross. */
internal class GoSpace(val side: Float, val n: Int) {
    val front = side * .03f; val face = side - front; val m = side * (if (n > 9) .052f else .068f); val g = (face - m * 2) / (n - 1)
    fun mid(p: Int) = Offset(m + p % n * g, m + p / n * g) + jitter(p)
    fun exact(p: Int) = Offset(m + p % n * g, m + p / n * g)
    /** Real stones never sit exactly on the point. */
    fun jitter(p: Int): Offset { val h = (p * 2654435761L).toInt(); return Offset(((h and 255) / 255f - .5f) * g * .05f, (((h ushr 8) and 255) / 255f - .5f) * g * .05f) }
    fun at(o: Offset): Int { val x = ((o.x - m) / g + .5f).toInt().coerceIn(0, n - 1); val y = ((o.y - m) / g + .5f).toInt().coerceIn(0, n - 1); return y * n + x }
}

@Composable
internal fun GoGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) { val mode = boardMode(game.id, state); key(mode) { GoTable(game, state, store, mode) } }

@Composable
private fun GoTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, mode: BoardMode) {
    val session = state.gameSessionKey; val friends = mode == BoardMode.FRIENDS; val endless = mode == BoardMode.ENDLESS; val slot = mode.slot(game.id)
    val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<GoState>(store, slot, session) { it.friend == friends && it.endless == endless && (it.size == 9 || it.size == 13) && (mode != BoardMode.LEVELS || it.level == level) }
    var now by remember(session) { mutableStateOf(saved ?: Go.new(level, Random.nextInt(1, 1_000_000), endless = endless, friend = friends)) }
    var closed by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, slot, session, inProgress = !closed) { now }

    val goJolt = remember(session) { Animatable(0f) }
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; fun jolt() { scope.launch { goJolt.snapTo(1f); goJolt.animateTo(0f, spring(dampingRatio = .2f, stiffness = 650f)) }; haptic.performHapticFeedback(HapticFeedbackType.LongPress) }; val sparks = remember(session) { Sparks() }; val word = remember(session) { RaceWord() }
    val board = remember(now.moves, now.handicap, now.size) { Go.board(now) }; val over = now.done
    val turn = board.turn; val mine = (friends || turn == now.you) && !now.marking && !over
    val count = remember(now.dead, now.marking, now.done, now.moves) { if (now.marking || now.done) Go.count(now) else null }
    val winner: Int? = if (over) Go.winner(now) else null
    val strength = if (endless) now.strength else level

    val drop = remember(session) { Animatable(1f) }; val lift = remember(session) { Animatable(1f) }; var busy by remember(session) { mutableStateOf(false) }
    var taken by remember(session) { mutableStateOf<Pair<List<Int>, Int>>(emptyList<Int>() to 0) }
    var press by remember(session) { mutableStateOf<Int?>(null) }; var hint by remember(session) { mutableStateOf<Int?>(null) }; var looking by remember(session) { mutableStateOf(false) }; var thinking by remember(session) { mutableStateOf(false) }
    var ready by remember(session) { mutableStateOf(over) }; var spaceNow by remember { mutableStateOf<GoSpace?>(null) }; var setup by remember(session) { mutableStateOf(false) }; var news by remember(session) { mutableStateOf<String?>(null) }
    fun start(next: GoState) { if (now.moves.isNotEmpty()) store.playClip("go_capture.wav", -6, .5f); now = next; hint = null; press = null; ready = false; news = null; taken = emptyList<Int>() to 0 }

    fun play(p: Int) {
        if (!Go.canPlay(now, p)) { if (p >= 0) { store.playClip("board_slide.wav", 0, .3f); if (board.cells[p] == 0) jolt(); news = if (board.cells[p] != 0) null else if (p == board.ko) "Ko: play elsewhere first" else "No liberties there" } ; return }
        val before = board.cells.copyOf(); val who = board.turn
        val next = Go.play(now, p); val after = Go.board(next)
        val gone = if (p >= 0) (0 until after.size).filter { before[it] != 0 && after.cells[it] == 0 } else emptyList()
        now = next; hint = null; press = null; news = null
        if (p == Go.PASS) { store.playClip("board_slide.wav", -3, .5f); spaceNow?.let { sp -> scope.launch { word.say(if (next.marking) "Both passed" else "${if (who == 1) "Black" else "White"} passes", Offset(sp.side / 2, sp.side / 2)) } }; return }
        busy = true; taken = gone to (3 - who)
        scope.launch {
            drop.snapTo(0f); lift.snapTo(0f)
            launch { delay(140); store.playClip("go_stone_${1 + p % 3}.wav", (p * 7) % 5 - 2, .9f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
            drop.animateTo(1f, tween(240, easing = LinearEasing))
            if (gone.isNotEmpty()) {
                store.playClip("go_capture.wav", (gone.size).coerceAtMost(4), .8f); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                spaceNow?.let { sp -> for (q in gone.take(8)) sparks.burst(sp.mid(q), if (who == 1) Color(0xFFFFF4DC) else Color(0xFF55555F), sp.g * .8f, 5); launch { word.say(if (gone.size == 1) "Captured!" else "${gone.size} captured!", sp.mid(gone[0]) - Offset(0f, sp.g)) } }
                lift.animateTo(1f, tween(420, easing = FastOutSlowInEasing))
            }
            taken = emptyList<Int>() to 0; busy = false
        }
    }
    ComputerTurn(now.moves, !mine && !over && !now.marking && !closed && !friends, { thinking = it }, { busy }, 520, think = { stop -> val place = now; Go.think(place, if (endless) place.strength else place.level, stop) }) { p ->
        if (p == -2) { now = Go.resign(now, turn); store.playClip("board_check.wav", -5, .6f) } else if (p == Go.PASS || board.cells.getOrNull(p) == 0) play(p)
    }
    LaunchedEffect(over) {
        if (!over) { ready = false; return@LaunchedEffect }
        if (ready && mode != BoardMode.LEVELS) return@LaunchedEffect
        while (busy) delay(30)
        val w = Go.winner(now); val person = friends || w == now.you
        if (person) { store.playClip("pawn_home.wav"); haptic.performHapticFeedback(HapticFeedbackType.LongPress); spaceNow?.let { sp -> repeat(3) { sparks.burst(Offset(sp.side * (.3f + .2f * it), sp.side * .45f), Color(0xFFFFD45E), sp.g, 16, 1.4f) } } } else store.playClip("board_check.wav", -5, .6f)
        if (mode != BoardMode.LEVELS) { val you = if (friends) null else w == now.you; if (!friends) { now = now.copy(tally = if (you == true) now.tally.youWon() else now.tally.theyWon()); if (endless && you == true) store.updateVaultBestScore(game, Go.score(now, now.strength)) } }
        delay(1300)
        if (mode != BoardMode.LEVELS) { ready = true; return@LaunchedEffect }
        closed = true
        val c = Go.count(now); val by = if (now.resigned != 0) "" else " by ${goMargin(c.margin)}"
        if (w == now.you) store.recordVaultWin(game, Go.score(now), if (now.resigned != 0) "The computer gives up!" else "You win$by!", Go.stars(now)) else store.recordVaultLoss(game, "The computer wins$by", "Keep your groups connected and make two eyes.")
    }
    if (looking) LaunchedEffect(Unit) { val place = now; try { val m = withContext(Dispatchers.Default) { Go.hint(place) { !isActive } }; if (now == place) { hint = m; now = now.copy(helps = now.helps + 1); if (m == Go.PASS) news = "Passing is fine now" } } finally { looking = false } }

    val free by rememberUpdatedState(mine && !thinking && !busy); val go by rememberUpdatedState({ p: Int -> play(p) }); val cells by rememberUpdatedState(board.cells)
    val markNow by rememberUpdatedState(now.marking && !over); val live by rememberUpdatedState(now)
    fun toggle(p: Int) {
        if (!friends && board.cells[p] != now.you) { spaceNow?.let { sp -> scope.launch { word.say("Play on to take them", sp.mid(p)) } }; return }
        now = Go.toggleDead(now, p); store.playClip("go_stone_${1 + p % 3}.wav", 3, .5f)
    }
    val tog by rememberUpdatedState({ p: Int -> toggle(p) })
    val bottom = if (friends) 1 else now.you

    val card: @Composable (Modifier, Int, Boolean) -> Unit = { m, color, wide ->
        val isBottom = color == bottom; val bot = !friends && color != now.you
        val line = when {
            over -> if (winner == color) (if (now.resigned != 0) "Won" else "Won by ${goMargin(count!!.margin)}") else if (now.resigned == color) "Gave up" else "Good game"
            now.marking -> "Area ${goMargin(if (color == 1) count!!.black else count!!.white)}"
            turn == color -> if (bot) "Thinking" else if (looking) "Looking for a hint" else news ?: if (now.moves.lastOrNull() == Go.PASS) "Other side passed" else "Your turn"
            isBottom && now.moves.size < 2 && !friends -> "You play ${if (now.you == 1) "black" else "white"}${if (now.handicap >= 2 && now.you == 1) ", ${now.handicap} stones" else ""}"
            mode == BoardMode.ENDLESS && bot -> "Strength $strength"; bot -> "Level $level · win on area"; else -> "${board.caught[color]} captured"
        }
        SeatCard(m, if (bot) computerFace(strength) else if (friends && color == 2) 1 else 0, if (bot) "Computer" else if (!friends) "You" else if (color == 1) "Black" else "White", line, turn == color && !over && !now.marking,
            if (winner == null) Mood.CALM else if (winner == color) Mood.HAPPY else Mood.SAD, bot && thinking, face = if (wide) 46.dp else 40.dp) {
            GoBowl(color, board.caught[color])
            if (now.marking && !over) {
                if (isBottom) GoPill("Count", true) { store.playTap(); now = Go.finish(now) } else GoPill("Play on", false) { store.playTap(); now = now.copy(marking = false, dead = emptyList(), moves = now.moves.dropLast(2)) }
            } else if (!over && (if (friends) turn == color else isBottom)) GoPill("Pass", false, enabled = turn == color && !thinking && !busy) { store.playTap(); play(Go.PASS) }
        }
    }
    BoardTable({ m, wide -> card(m, 3 - bottom, wide) }, { m, wide -> card(m, bottom, wide) }, { m, wide ->
        ToolGrid(m, wide,
            { ToolTile(it, Icons.AutoMirrored.Rounded.Undo, "Undo", ready = Go.canUndo(now) && !thinking && !closed && !busy && (!over || !ready)) { now = Go.undo(now); hint = null; news = null; store.playClip("board_lift.wav") } },
            { ToolTile(it, Icons.Rounded.Lightbulb, "Hint", active = hint != null || looking, ready = mine && !thinking && !busy) { store.playTap(); looking = true } },
            { if (!state.dailyModeActive) FriendsTool(it, store, game.id, mode) },
            { ToolTile(it, Icons.Rounded.Replay, "New game", ready = !thinking) { store.playTap(); setup = true } })
    }) { _ ->
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val side = constraints.maxWidth; val density = LocalDensity.current; val n = now.size; val sp = remember(side, n) { GoSpace(side.toFloat(), n) }; SideEffect { spaceNow = sp }
            val wood = remember(side, n) { boardPicture(side, side, density) { drawGoBoard(sp) } }; val set = remember(side, n) { GoPictures.of(sp.g * .485f, density) }
            val pulse = rememberPulse(true)
            Canvas(Modifier.fillMaxSize().graphicsLayer { translationX = goJolt.value * 7.dp.toPx() }.semantics { contentDescription = "Go board, $n by $n. " + when { over -> "${if (winner == 1) "Black" else "White"} wins."; now.marking -> "Counting: black ${goMargin(count!!.black)}, white ${goMargin(count.white)}."; else -> "${if (turn == 1) "Black" else "White"} to play. ${board.caught[1]} and ${board.caught[2]} captured." } }
                .pointerInput(session, sp) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        if (markNow) { down.consume(); val p = sp.at(down.position); if (cells[p] != 0) tog(p); return@awaitEachGesture }
                        if (!free) return@awaitEachGesture; down.consume()
                        fun near(o: Offset) = sp.at(o - Offset(0f, sp.g * .35f)).takeIf { cells[it] == 0 }
                        press = near(down.position); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        while (true) { val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break; ch.consume(); val q = near(ch.position); if (q != press) { press = q; if (q != null) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }; if (ch.changedToUp() || !ch.pressed) break }
                        val p = press; press = null; if (p != null && free) go(p) else store.playClip("board_slide.wav", 0, .3f)
                    }
                }) {
                drawBoardShadow(Rect(0f, 0f, size.width, size.height), sp.m * .3f, sp.m * .5f); drawImage(wood)
                val g = sp.g; val last = now.moves.lastOrNull() ?: -1; val k = drop.value; val dead = now.dead.toHashSet()
                press?.let { p -> val m = sp.exact(p); for ((a, b) in listOf(Offset(sp.m, m.y) to Offset(sp.m + g * (n - 1), m.y), Offset(m.x, sp.m) to Offset(m.x, sp.m + g * (n - 1)))) drawLine(Color(0xFFFFF0B0).copy(alpha = .8f), a, b, g * .06f) }
                with(set) {
                    for (p in 0 until board.size) { val who = board.cells[p]; if (who == 0) continue
                        val a = if (p in dead) .42f else 1f
                        
                        if (p == last && k < 1f) { val f = (k / .6f).coerceIn(0f, 1f); val bounce = if (k < .6f) (1 - f) * (1 - f) * 1.5f else sin((k - .6f) / .4f * 3.14f) * .10f; stone(who - 1, sp.mid(p), 1f + .08f * (1 - f), bounce, (f * 3f).coerceAtMost(1f) * a, p) }
                        else stone(who - 1, sp.mid(p), alpha = a, which = p)
                    }
                    val (gone, col) = taken; if (gone.isNotEmpty()) { val t = lift.value; for (q in gone) stone(col - 1, sp.mid(q) - Offset(0f, g * .6f * t), 1f + .25f * t, t * 1.2f, (1f - t).coerceIn(0f, 1f), q) }
                    press?.let { p -> stone(board.turn - 1, sp.exact(p), 1.03f, .35f, .6f, p) }
                }
                if (count != null) for (p in 0 until board.size) { val o = count.owner[p]; if (o == 0 || (board.cells[p] != 0 && p !in dead)) continue; val m = sp.exact(p); val s = g * .30f
                    drawRect(if (o == 1) Color(0xFF15151A) else Color(0xFFFBF8F0), m - Offset(s / 2, s / 2), Size(s, s)); drawRect(if (o == 1) Color.White.copy(alpha = .35f) else Color(0xFF4A3A2A).copy(alpha = .6f), m - Offset(s / 2, s / 2), Size(s, s), style = Stroke(g * .03f)) }
                if (last >= 0 && board.cells[last] != 0 && k >= 1f && count == null) { val m = sp.mid(last); drawCircle(if (board.cells[last] == 1) Color.White.copy(alpha = .85f) else Color(0xFF1A1A20).copy(alpha = .8f), g * .19f, m, style = Stroke(g * .055f)) }
                if (board.ko >= 0 && count == null) { val m = sp.exact(board.ko); val s = g * .32f; drawRect(Color(0xFF3B220F).copy(alpha = .7f), m - Offset(s / 2, s / 2), Size(s, s), style = Stroke(g * .05f)) }
                hint?.let { p -> if (p >= 0) { val m = sp.exact(p); val q = pulse(); drawCircle(Color(0xFF5A3200).copy(alpha = .55f), g * (.40f + .06f * q), m, style = Stroke(g * .13f)); drawCircle(Color(0xFFFFC93C), g * (.40f + .06f * q), m, style = Stroke(g * .08f)) } }
            }
            SparkLayer(sparks, Modifier.fillMaxSize()); RaceWordLayer(word, Modifier.fillMaxSize())
            val w = winner
            DuelRound(ready && over && !closed, mode, strength, GoNames, friends || now.you == 1, w?.let { it == 1 }, if (now.resigned != 0) "${if (now.resigned == 1) "Black" else "White"} gave up." else "${if (w == 1) "Black" else "White"} wins by ${goMargin(count?.margin ?: 0f)}.", now.tally) {
                store.playTap(); start(if (mode == BoardMode.LEVELS) Go.new(level, Random.nextInt(1, 1_000_000), now.size, now.handicap, you = now.you) else Go.next(now, if (friends) null else w == now.you, Random.nextInt(1, 1_000_000)).copy(you = if (friends) 1 else 3 - now.you))
            }
        }
    }
    if (setup) GoSetup(now.size, now.handicap, now.you, friends, { setup = false }) { size, hc, you -> setup = false; start(Go.new(level, Random.nextInt(1, 1_000_000), size, hc, endless, friends, if (friends) 1 else you, now.strength).copy(tally = now.tally)) }
}

private fun goMargin(v: Float) = if (v % 1f == 0f) "${v.toInt()}" else "${v.toInt()}½"

/** Groups of [who] with one liberty left. */

/** A bowl lid with the stones a player has taken. */
@Composable
private fun GoBowl(color: Int, n: Int) {
    val density = LocalDensity.current; val set = remember(density) { GoPictures.of(with(density) { 6.dp.toPx() }, density) }
    Box(Modifier.size(40.dp).semantics { contentDescription = "$n captured" }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val c = center; val r = size.width * .46f
            drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFD9A15C), Color(0xFF8E5A2A), Color(0xFF5A3418)), c - Offset(r * .3f, r * .4f), r * 1.3f), r, c)
            drawCircle(SafeBrush.radialGradient(listOf(Color(0xFF6E4220), Color(0xFFA8723E)), c, r * .8f), r * .78f, c)
            val shown = n.coerceAtMost(7); with(set) { for (i in 0 until shown) { val a = i * 2.4f; val d = if (i == 0) 0f else r * .42f; stone(2 - color, c + Offset(kotlin.math.cos(a) * d, kotlin.math.sin(a) * d * .8f), .9f, which = i) } }
        }
        if (n > 0) Text("$n", Modifier.align(Alignment.BottomEnd).clip(RoundedCornerShape(8.dp)).background(Look.Plum).padding(horizontal = 4.dp), color = Color.White, fontSize = 13.sp, lineHeight = 14.sp, fontWeight = FontWeight.Black)
    }
}

@Composable
private fun GoPill(label: String, main: Boolean, enabled: Boolean = true, onClick: () -> Unit) =
    Surface(onClick = onClick, enabled = enabled, modifier = Modifier.padding(start = 4.dp).height(40.dp).semantics { contentDescription = label }, shape = RoundedCornerShape(20.dp), color = if (main) Look.Plum else Look.CreamDeep, shadowElevation = if (enabled) 3.dp else 0.dp) {
        Box(Modifier.padding(horizontal = 14.dp), contentAlignment = Alignment.Center) { Text(label, color = if (main) Color.White else if (enabled) Look.Accent else Look.InkSoft, fontSize = 14.sp, fontWeight = FontWeight.Black, maxLines = 1) }
    }

/** A new game: board size, stones given and colour. */
@Composable
private fun GoSetup(size0: Int, hc0: Int, you0: Int, friends: Boolean, onClose: () -> Unit, onStart: (Int, Int, Int) -> Unit) {
    var size by remember { mutableStateOf(size0) }; var hc by remember { mutableStateOf(hc0) }; var you by remember { mutableStateOf(you0) }
    @Composable fun choice(options: List<String>, at: Int, pick: (Int) -> Unit) = Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Look.CreamDeep).padding(4.dp)) {
        for ((i, words) in options.withIndex()) Box(Modifier.weight(1f).clip(RoundedCornerShape(13.dp)).background(if (at == i) Look.Plum else Color.Transparent).clickable { pick(i) }.padding(vertical = 9.dp).semantics { contentDescription = words }, contentAlignment = Alignment.Center) { Text(words, fontSize = 14.sp, fontWeight = FontWeight.Black, color = if (at == i) Color.White else Look.Ink, maxLines = 1) }
    }
    androidx.compose.ui.window.Popup(alignment = Alignment.Center, onDismissRequest = onClose, properties = androidx.compose.ui.window.PopupProperties(focusable = true)) {
        Surface(Modifier.padding(16.dp).widthIn(max = 350.dp), shape = RoundedCornerShape(28.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 18.dp, border = BorderStroke(1.dp, Look.Edge)) {
            Column(Modifier.padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text("New game", fontSize = 20.sp, fontWeight = FontWeight.Black)
                Text("Board", fontSize = 13.sp, color = Look.InkSoft, fontWeight = FontWeight.Bold); choice(listOf("9 × 9", "13 × 13"), if (size == 9) 0 else 1) { size = if (it == 0) 9 else 13 }
                Text("Stones for black", fontSize = 13.sp, color = Look.InkSoft, fontWeight = FontWeight.Bold); choice(listOf("None", "2", "3", "4"), if (hc < 2) 0 else hc - 1) { hc = if (it == 0) 0 else it + 1 }
                if (!friends) { Text("You play", fontSize = 13.sp, color = Look.InkSoft, fontWeight = FontWeight.Bold); choice(listOf("Black", "White"), you - 1) { you = it + 1 } }
                Text(if (hc >= 2) "Black starts with $hc stones; white moves first." else "Black moves first; white gets 6½ points for moving second.", fontSize = 13.sp, color = Look.InkSoft, textAlign = TextAlign.Center)
                LookButton("Start", Modifier.fillMaxWidth(), height = 50.dp) { onStart(size, hc, you) }
                LookButton("Keep playing", Modifier.fillMaxWidth(), quiet = true, height = 44.dp) { onClose() }
            }
        }
    }
}

/** A thick goban of honey-coloured wood with straight grain, black lacquer lines and star points. */
private fun DrawScope.drawGoBoard(sp: GoSpace) {
    val w = size.width; val r = CornerRadius(sp.m * .18f)
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFA86A30), Color(0xFF6E4019)), sp.face - sp.front, w), Offset(0f, sp.front), Size(w, w - sp.front), r)
    drawWood(Rect(0f, 0f, w, sp.face), GoKaya, 57, along = false, fine = .8f, strong = .5f)
    drawRect(Brush.linearGradient(listOf(Color.White.copy(alpha = .18f), Color.Transparent, Color.Black.copy(alpha = .10f)), Offset.Zero, Offset(w, sp.face)), Offset.Zero, Size(w, sp.face))
    drawRoundRect(Brush.linearGradient(listOf(Color.White.copy(alpha = .5f), Color.Transparent, Color.Black.copy(alpha = .3f)), Offset.Zero, Offset(w, sp.face)), Offset(1f, 1f), Size(w - 2f, sp.face - 2f), r, style = Stroke(sp.m * .06f))
    val ink = Color(0xFF231408); val g = sp.g; val n = sp.n; val end = sp.m + g * (n - 1)
    for (i in 0 until n) { val a = sp.m + i * g; val wd = if (i == 0 || i == n - 1) g * .045f else g * .026f
        drawLine(ink.copy(alpha = .82f), Offset(sp.m, a), Offset(end, a), wd); drawLine(ink.copy(alpha = .82f), Offset(a, sp.m), Offset(a, end), wd) }
    for (p in Go.stars(n)) drawCircle(ink, g * .085f, sp.exact(p))
}

// ==================== COVER AND GUIDE ====================

private fun DrawScope.goPiece(o: Offset, g: Float, n: Int, stones: Map<Pair<Int, Int>, Int>, extra: DrawScope.(GoStones, (Int, Int) -> Offset) -> Unit = { _, _ -> }) {
    val s = g * (n - 1); val e = g * .75f
    for (i in 4 downTo 1) drawRoundRect(Color.Black.copy(alpha = .07f), o - Offset(e + i * 2f, e - i * 3f), Size(s + e * 2 + i * 4f, s + e * 2 + i * 2f), CornerRadius(e * .3f))
    drawRoundRect(Color(0xFF7A4A1E), o - Offset(e, e) + Offset(0f, e * .3f), Size(s + e * 2, s + e * 2), CornerRadius(e * .3f))
    drawRoundRect(Brush.linearGradient(listOf(Color(0xFFF2C886), Color(0xFFDDA45A), Color(0xFFC98E46)), o - Offset(e, e), o + Offset(s + e, s + e)), o - Offset(e, e), Size(s + e * 2, s + e * 2), CornerRadius(e * .3f))
    fun m(x: Int, y: Int) = o + Offset(x * g, y * g)
    for (i in 0 until n) { drawLine(Color(0xFF231408).copy(alpha = .75f), m(0, i), m(n - 1, i), g * .04f); drawLine(Color(0xFF231408).copy(alpha = .75f), m(i, 0), m(i, n - 1), g * .04f) }
    val set = GoPictures.of(g * .48f, this); with(set) { for ((p, c) in stones) stone(c, m(p.first, p.second), which = p.first * 3 + p.second) }; extra(set, ::m)
}

internal val GoCover: DrawScope.(TextMeasurer) -> Unit = {
    val g = minOf(size.width, size.height) * .80f / 6.6f; val o = Offset(size.width / 2 - g * 3, size.height / 2 - g * 3)
    val st = mapOf((2 to 2) to 0, (3 to 2) to 1, (2 to 3) to 0, (4 to 3) to 1, (3 to 4) to 0, (4 to 4) to 1, (1 to 4) to 0, (5 to 2) to 1, (3 to 3) to 0, (4 to 1) to 1)
    goPiece(o, g, 7, st)
}

private fun goSwell(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
private fun DrawScope.goPage(stones: Map<Pair<Int, Int>, Int>, extra: DrawScope.(GoStones, (Int, Int) -> Offset) -> Unit) { val g = minOf(size.width, size.height) / 8.0f; goPiece(Offset(size.width / 2 - g * 3, size.height / 2 - g * 3), g, 7, stones, extra) }

internal val GoGuide = listOf(
    GuidePage("Place a stone", "Touch where two lines cross. Black and white take turns.", 3.6f) { t, _ ->
        goPage(mapOf((2 to 2) to 0, (4 to 3) to 1)) { set, m -> val k = goSwell(t, 1.4f, 1.7f); val at = m(3, 4)
            if (t in .5f..1.4f) with(set) { stone(0, at, 1.03f, .35f, .6f) }
            if (t > 1.4f) with(set) { stone(0, at, 1f + .1f * (1 - k), (1 - k) * 1.2f, k) }
            drawFinger(at + Offset(0f, set.r * .9f), set.r * 2.4f, 1f - goSwell(t, 1.5f, 1.9f), pressed = t in .5f..1.4f) }
    },
    GuidePage("Surround to capture", "Stones with no free point beside them are taken off the board.", 4f) { t, _ ->
        val k = goSwell(t, 1.2f, 1.5f); val st = mutableMapOf((3 to 3) to 1, (2 to 3) to 0, (3 to 2) to 0, (4 to 3) to 0)
        if (t > 1.2f) st[3 to 4] = 0
        goPage(st) { set, m -> if (t < 1.2f) { drawCircle(Color(0xFFFF5A5A).copy(alpha = .5f + .3f * sin(t * 8f)), set.r * 1.3f, m(3, 4), style = Stroke(set.r * .15f)) } else if (t < 2.2f) with(set) { val f = goSwell(t, 1.5f, 2.1f); stone(1, m(3, 3) - Offset(0f, set.r * f), 1f + .2f * f, f, 1f - f) } }
    },
    GuidePage("Ko and no suicide", "You may not play where your stones would have no space, nor take back a single stone at once.", 4.2f) { t, _ ->
        goPage(mapOf((2 to 3) to 0, (3 to 2) to 0, (3 to 4) to 0, (4 to 2) to 1, (4 to 4) to 1, (5 to 3) to 1, (4 to 3) to 0)) { set, m ->
            val a = .5f + .5f * sin(t * 6f); val s = set.r * .7f; val c = m(3, 3); drawRect(Color(0xFF3B220F).copy(alpha = .5f + .4f * a), c - Offset(s / 2, s / 2), Size(s, s), style = Stroke(set.r * .14f))
            drawLine(Color(0xFFE5484D), c - Offset(s, s), c + Offset(s, s), set.r * .14f, StrokeCap.Round); drawLine(Color(0xFFE5484D), c + Offset(s, -s), c + Offset(-s, s), set.r * .14f, StrokeCap.Round) }
    },
    GuidePage("Pass, then count", "When both pass, touch groups that cannot live. The side with more area wins.", 4f) { t, _ ->
        val st = HashMap<Pair<Int, Int>, Int>(); for (y in 0..6) { st[3 to y] = 0; st[4 to y] = 1 }; st[1 to 1] = 1
        goPage(st) { set, m -> val k = goSwell(t, .8f, 1.3f)
            for (x in 0..6) for (y in 0..6) { if (st.containsKey(x to y) && !(x == 1 && y == 1)) continue; val o = if (x < 3) 0 else 1; val s = set.r * .55f * k; drawRect(if (o == 0) Color(0xFF15151A) else Color(0xFFFBF8F0), m(x, y) - Offset(s / 2, s / 2), Size(s, s)) }
            if (t > 1.6f) drawCircle(Color(0xFFFFC93C), set.r * 1.2f, m(1, 1), style = Stroke(set.r * .14f)) }
    }
)
