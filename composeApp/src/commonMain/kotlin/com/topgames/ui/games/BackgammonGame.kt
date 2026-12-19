package com.topgames.ui.games

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.FoleyEffect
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
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private val BackIvory = Color(0xFFF6E6C6); private val BackNight = Color(0xFF3B2A48)
private val BackNames = "White" to "Black"
private object BackPictures { private val sets = LinkedHashMap<Int, DiscSet>(); fun of(r: Float, d: Density) = sets.getOrPut((r * 2).toInt()) { if (sets.size > 4) sets.remove(sets.keys.first()); DiscSet(r, d, listOf(BackIvory, BackNight), .18f) } }

/** Twelve points above and below, the bar in the middle and the trays for men that are home on the right. */
internal class BackSpace(val w: Float, val h: Float) {
    val edge = w * .030f; val u = (w - edge * 2) / 14.5f; val bar = u * 1.15f; val tray = u * 1.35f; val r = u * .455f; val field = Rect(edge, edge, w - edge - tray, h - edge)
    val long = min(u * 5.5f, (h - edge * 2) * .42f)
    /** The place from the white side's view, for either side's point 1..24. */
    private fun common(side: Int, p: Int) = if (side == 0) p else 25 - p
    private fun col(q: Int) = if (q <= 12) 12 - q else q - 13
    fun x(side: Int, p: Int): Float { val c = col(common(side, p)); return edge + u * (c + .5f) + if (c >= 6) bar else 0f }
    fun low(side: Int, p: Int) = common(side, p) <= 12
    val barX = edge + u * 6 + bar / 2; val trayX = w - edge - tray / 2
    /** Where man number [i] of [n] lies. */
    fun man(side: Int, p: Int, i: Int, n: Int): Offset = when (p) {
        25 -> { val s = min(r * 1.9f, h * .28f / max(1, n)); Offset(barX, if (side == 0) h * .60f + i * s else h * .40f - i * s) }
        0 -> Offset(trayX, (if (side == 0) h - edge - u * .45f - i * r * .56f else edge + u * .45f + i * r * .56f))
        else -> { val s = if (n <= 5) r * 1.96f else r * 1.96f * 4f / (n - 1); Offset(x(side, p), if (low(side, p)) h - edge - r * 1.06f - i * s else edge + r * 1.06f + i * s) }
    }
    /** The part of the board that counts as this place when touched. */
    fun area(side: Int, p: Int): Rect = when (p) { 25 -> Rect(barX - bar / 2, if (side == 0) h * .5f else edge, barX + bar / 2, if (side == 0) h - edge else h * .5f); 0 -> Rect(trayX - tray / 2, if (side == 0) h * .5f else edge, trayX + tray / 2, if (side == 0) h - edge else h * .5f); else -> { val x = x(side, p); if (low(side, p)) Rect(x - u / 2, h - edge - long, x + u / 2, h - edge) else Rect(x - u / 2, edge, x + u / 2, edge + long) } }
    fun gap(side: Int, p: Int, at: Offset): Float { val a = area(side, p); val dx = max(0f, max(a.left - at.x, at.x - a.right)); val dy = max(0f, max(a.top - at.y, at.y - a.bottom)); return kotlin.math.sqrt(dx * dx + dy * dy) + kotlin.math.abs(at.x - a.center.x) * .01f }
    fun dice(side: Int, i: Int): Offset = Offset(edge + u * (if (side == 0) 9f else 3f) + (if (side == 0) bar else 0f) + (i - .5f) * u * 1.75f, h / 2)
    fun cube(owner: Int) = Offset(trayX, if (owner < 0) h / 2 else if (owner == 0) h * .5f + u * 1.25f else h * .5f - u * 1.25f)
}

private class BackShow(val before: BackState, val step: BackStep, val hit: Boolean, val dragged: Offset?)

@Composable
internal fun BackgammonGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) { val mode = boardMode(game.id, state); key(mode) { BackTable(game, state, store, mode) } }

@Composable
private fun BackTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, mode: BoardMode) {
    val session = state.gameSessionKey; val friends = mode == BoardMode.FRIENDS; val endless = mode == BoardMode.ENDLESS; val slot = mode.slot(game.id)
    val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<BackState>(store, slot, session) { it.friend == friends && it.endless == endless && (mode != BoardMode.LEVELS || it.level == level) }
    var now by remember(session) { mutableStateOf(saved ?: Backgammon.new(level, Random.nextInt(1, 1_000_000), mode != BoardMode.LEVELS, endless, friends)) }
    var closed by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, slot, session, inProgress = !closed) { now }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }; val dice = rememberDice(2, session)
    var diceSide by remember(session) { mutableStateOf(now.turn) }
    /** True while something moves; the next thing waits for it. A fresh round begins with the opening throw. */
    var busy by remember(session) { mutableStateOf(saved == null) }; var show by remember(session) { mutableStateOf<BackShow?>(null) }; val run = remember(session) { Animatable(0f) }; val fall = remember(session) { Animatable(0f) }
    var chosen by remember(session) { mutableStateOf<Int?>(null) }; var finger by remember(session) { mutableStateOf<Offset?>(null) }; var aim by remember(session) { mutableStateOf<Int?>(null) }; val lift = remember(session) { Animatable(0f) }
    var hint by remember(session) { mutableStateOf<List<BackStep>?>(null) }; var looking by remember(session) { mutableStateOf(false) }; var thinking by remember(session) { mutableStateOf(false) }; var news by remember(session) { mutableStateOf<Pair<Int, String>?>(null) }; var ready by remember(session) { mutableStateOf(now.winner >= 0) }
    val side = now.turn; val person = friends || side == 0; val legal = remember(now) { Backgammon.legal(now) }; val ways = remember(now, chosen) { chosen?.let { Backgammon.ways(now, it) } ?: emptyMap() }; val strength = if (endless) now.strength else level
    fun who(s: Int) = if (friends) (if (s == 0) "White" else "Black") else if (s == 0) "You" else "The computer"

    fun opening() { scope.launch { busy = true; diceSide = now.turn; dice.show(now.thrown); delay(350); store.playEffect(FoleyEffect.DICE_ROLL); dice.throwTo(now.thrown, 900); news = now.turn to (if (friends || now.turn == 1) "${if (friends) who(now.turn) else "Computer"} begins" else "You begin"); delay(900); news = null; busy = false } }
    LaunchedEffect(session) { if (saved == null) opening() else if (now.thrown.isNotEmpty()) dice.show(now.thrown) }
    fun start(next: BackState) { now = next; show = null; chosen = null; hint = null; ready = false; opening() }
    fun roll() {
        if (busy || now.thrown.isNotEmpty() || now.winner >= 0 || now.offered) return
        busy = true; news = null; diceSide = now.turn; now = Backgammon.roll(now)
        scope.launch { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); store.playEffect(FoleyEffect.DICE_ROLL); dice.throwTo(now.thrown, if (person) 760 else 600, Offset(if (now.turn == 0) 2.2f else -2.2f, if (now.turn == 0) 2.2f else -2.2f)); if (now.thrown[0] == now.thrown[1] && person) { haptic.performHapticFeedback(HapticFeedbackType.LongPress) }; busy = false }
    }
    /** Plays the steps one after the other: the state first, then the picture. */
    fun play(steps: List<BackStep>, dragged: Offset? = null) {
        if (steps.isEmpty()) return
        busy = true; chosen = null; hint = null; finger = null; aim = null
        scope.launch {
            steps.forEachIndexed { i, st ->
                val hit = st.to > 0 && now.men[1 - now.turn][25 - st.to] == 1; val pull = if (i == 0) dragged else null; show = BackShow(now, st, hit, pull); run.snapTo(0f); fall.snapTo(0f); now = Backgammon.step(now, st)
                if (pull == null && i == 0) store.playClip("board_lift.wav", 0, .5f)
                run.animateTo(1f, if (pull != null && steps.size == 1) tween(100) else tween(250 + st.die * 16, easing = FastOutSlowInEasing)); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                store.playClip(if (hit) "board_take.wav" else if (st.to == 0) "board_crown.wav" else "board_place_${1 + (st.to + i) % 3}.wav", 0, if (st.to == 0) .45f else 1f)
                if (hit) { haptic.performHapticFeedback(HapticFeedbackType.LongPress); fall.animateTo(1f, tween(380, easing = FastOutSlowInEasing)); store.playClip("board_place_1.wav", -2) }
                show = null; if (i < steps.lastIndex) delay(90)
            }
            busy = false
        }
    }
    LaunchedEffect(now, busy) {
        if (busy || closed || now.winner >= 0) return@LaunchedEffect
        if (now.offered) { if (friends || now.turn == 1) return@LaunchedEffect; delay(1100); val take = Backgammon.wantsTake(now, strength); news = 1 to (if (take) "Takes the double" else "Gives up"); delay(700); now = Backgammon.answer(now, take); store.playClip(if (take) "board_place_2.wav" else "board_slide.wav"); delay(700); news = null; return@LaunchedEffect }
        if (now.thrown.isEmpty()) { if (!person) { delay(480); if (Backgammon.wantsDouble(now, strength)) { store.playClip("board_check.wav"); now = Backgammon.double(now) } else roll() }; return@LaunchedEffect }
        if (Backgammon.done(now)) {
            if (now.trail.isEmpty()) { news = now.turn to "No move"; delay(1300); news = null; now = Backgammon.finish(now) } else if (!person) { delay(380); now = Backgammon.finish(now) }
            return@LaunchedEffect
        }
        if (!person) {
            thinking = true
            try { val place = now; val clock = kotlin.time.TimeSource.Monotonic.markNow(); val steps = withContext(Dispatchers.Default) { Backgammon.think(place, strength) { !isActive } }; delay((480 - clock.elapsedNow().inWholeMilliseconds).coerceAtLeast(0)); thinking = false; play(steps) } finally { thinking = false }
        }
    }
    LaunchedEffect(now.winner, busy) {
        if (now.winner < 0 || busy) { if (now.winner < 0) ready = false; return@LaunchedEffect }
        if (ready) return@LaunchedEffect
        if (endless && now.winner == 0) store.updateVaultBestScore(game, Backgammon.score(now)); delay(1000)
        if (mode != BoardMode.LEVELS) { ready = true; return@LaunchedEffect }
        closed = true
        if (now.winner == 0) store.recordVaultWin(game, Backgammon.score(now), when (now.kind) { 2 -> "A gammon!"; 3 -> "A backgammon!"; else -> "All men home!" }, Backgammon.stars(now)) else store.recordVaultLoss(game, "The computer is home first", "You had ${15 - now.men[0][0]} men left. The dice will turn.")
    }
    if (looking) LaunchedEffect(Unit) { val place = now; try { val m = withContext(Dispatchers.Default) { Backgammon.hint(place) { !isActive } }; if (now == place) { hint = m; chosen = null; now = now.copy(helps = now.helps + 1) } } finally { looking = false } }

    val mayMove = person && !busy && !now.offered && now.winner < 0 && legal.isNotEmpty(); val mayThrow = person && !busy && !now.offered && now.winner < 0 && now.thrown.isEmpty(); val mayEnd = person && !busy && Backgammon.done(now) && now.trail.isNotEmpty()
    DuelTable(game, state, store, mode, strength, BackNames, true, if (now.winner >= 0) null else if (now.offered) side == 1 else side == 0,
        line = { first -> val s = if (first) 0 else 1; news?.takeIf { it.first == s }?.second ?: if (now.winner >= 0) (if (now.winner == s) "Wins!" else "${15 - now.men[s][0]} men left") else if (now.offered) (if (s == side) "Offers a double" else if (friends || s == 0) "Take it?" else "Thinking it over") else if (s == side && (friends || s == 0)) (if (mayThrow) "Throw the dice" else if (mayEnd) "Tap Done" else if (looking) "Looking for a hint" else "Your turn") else if (s == side) (if (thinking) "Thinking" else "Moving") else if (friends || first) "Waiting" else if (endless) "Strength $strength" else "Level $level" },
        mood = { first -> if (now.winner < 0) Mood.CALM else if ((now.winner == 0) == first) Mood.HAPPY else Mood.SAD }, thinking = thinking, started = now.turns > 0 || now.trail.isNotEmpty(),
        canUndo = person && !busy && !closed && !now.offered && Backgammon.canUndo(now), onUndo = { now = Backgammon.undo(now); chosen = null; hint = null; diceSide = now.turn; if (now.thrown.isNotEmpty()) dice.show(now.thrown); store.playClip("board_slide.wav") },
        canHint = mayMove, hinting = hint != null || looking, onHint = { if (hint == null && !looking) { store.playTap(); looking = true } }, onTurn = null, pickSide = false,
        askLine = if (mode == BoardMode.LEVELS) "This game will be cleared away." else "The doubling cube lets a player who is ahead double what the round is worth.", answers = if (mode == BoardMode.LEVELS) listOf("New game" to false) else listOf("With the doubling cube" to true, "Without the cube" to false),
        onAgain = { cube -> start(Backgammon.new(level, Random.nextInt(1, 1_000_000), cube, endless, friends, now.tally, now.strength)) }, ratio = { wide -> if (wide) 1.20f else .96f },
        right = { first -> val s = if (first) 0 else 1; Column(Modifier.widthIn(min = 40.dp).semantics { contentDescription = "${Backgammon.pips(now, s)} pips to go" }, horizontalAlignment = Alignment.CenterHorizontally) { Text("${Backgammon.pips(now, s)}", color = Look.Ink, fontSize = 17.sp, lineHeight = 20.sp, fontWeight = FontWeight.Black); Text("pips", color = Look.InkSoft, fontSize = 13.sp, lineHeight = 15.sp) } }
    ) { _ ->
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val w = constraints.maxWidth; val h = constraints.maxHeight; val density = LocalDensity.current; val ink = rememberTextMeasurer(); val sp = remember(w, h) { BackSpace(w.toFloat(), h.toFloat()) }
            val art = remember(sp) { boardPicture(w, h, density) { drawBackBoard(sp) } }; val set = remember(sp) { BackPictures.of(sp.r, density) }; val pulse = rememberPulse(hint != null || mayMove && chosen == null)
            val can by rememberUpdatedState(mayMove); val toss by rememberUpdatedState({ if (mayThrow) roll() }); val places by rememberUpdatedState(legal.map { it.from }.distinct()); val targets by rememberUpdatedState(ways); val go by rememberUpdatedState({ steps: List<BackStep>, at: Offset? -> play(steps, at) }); val mover by rememberUpdatedState(side)
            Canvas(Modifier.fillMaxSize().semantics { contentDescription = "Backgammon board. White has ${Backgammon.pips(now, 0)} pips to go and ${now.men[0][0]} men home, black ${Backgammon.pips(now, 1)} pips and ${now.men[1][0]} men home.${if (now.thrown.isNotEmpty()) " The dice show ${now.thrown.joinToString(" and ")}." else ""}" }
                .pointerInput(session, sp) { awaitEachGesture {
                    val down = awaitFirstDown(); down.consume(); if (!can) { toss(); return@awaitEachGesture }
                    val was = chosen; val to = targets.keys.minByOrNull { sp.gap(mover, it, down.position) }?.takeIf { sp.gap(mover, it, down.position) < sp.u * .7f }; val from = places.minByOrNull { sp.gap(mover, it, down.position) }?.takeIf { sp.gap(mover, it, down.position) < sp.u * .7f }
                    if (was != null && to != null && (from == null || from == was || sp.gap(mover, to, down.position) <= sp.gap(mover, from, down.position))) { go(targets.getValue(to), null); return@awaitEachGesture }
                    if (from == null) { if (was != null) { chosen = null; store.playClip("board_slide.wav", 0, .3f) }; return@awaitEachGesture }
                    chosen = from; hint = null; store.playClip("board_lift.wav"); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); scope.launch { lift.snapTo(0f); lift.animateTo(1f, spring(dampingRatio = .6f, stiffness = 900f)) }
                    var moved = false
                    while (true) {
                        val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break; ch.consume(); if (!moved && (ch.position - down.position).getDistance() > 7.dp.toPx()) moved = true
                        if (moved) { finger = ch.position; val near = targets.keys.minByOrNull { sp.gap(mover, it, ch.position) }?.takeIf { sp.gap(mover, it, ch.position) < sp.u * 1.1f }; if (near != aim) { aim = near; if (near != null) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } }
                        if (ch.changedToUp() || !ch.pressed) break
                    }
                    val end = aim; val at = finger; finger = null; aim = null
                    if (moved) { if (end != null && at != null) go(targets.getValue(end), at) else store.playClip("board_place_1.wav", 0, .5f) }
                    else if (was == from) { val only = targets.values.singleOrNull(); if (only != null) go(only, null) else chosen = null }
                } }) {
                drawBoardShadow(Rect(0f, 0f, size.width, size.height), sp.edge, sp.edge * 1.3f); drawImage(art)
                val sh = show; val here = sh?.before ?: now; val c = sp.u; val pick = chosen
                // The triangles a chosen man can reach light up.
                if (pick != null) for ((t, way) in ways) { val on = t == aim; if (t == 0) drawRoundRect(Color(0xFF7DFFB0).copy(alpha = if (on) .75f else .45f), sp.area(side, 0).topLeft, sp.area(side, 0).size, CornerRadius(c * .2f)) else { val x = sp.x(side, t); val low = sp.low(side, t); drawPath(backPoint(sp, x, low), Brush.verticalGradient(listOf(Color(0xFF7DFFB0).copy(alpha = .9f), Color(0xFF4CC47C).copy(alpha = .55f)), if (low) sp.h else 0f, sp.h / 2), alpha = if (on) 1f else if (way.size == 1) .85f else .55f) } }
                val dragging = pick != null && finger != null; val glow = pulse()
                with(set) {
                    for (s in 0..1) for (p in 0..25) {
                        val all = here.men[s][p]; if (all == 0) continue; var n = all
                        if (sh != null && s == here.turn && p == sh.step.from) n--; if (sh != null && sh.hit && s != here.turn && p == 25 - sh.step.to) n--; if (dragging && s == side && p == pick) n--
                        if (p == 0) { for (i in 0 until n) drawHomeMan(sp.man(s, 0, i, all), sp.tray * .40f, sp.r * .25f, if (s == 0) BackIvory else BackNight); continue }
                        for (i in 0 until n) { val top = i == n - 1; val sel = top && pick == p && s == side && !dragging; val at = sp.man(s, p, i, all)
                            if (top && mayMove && pick == null && s == side && legal.any { it.from == p }) drawCircle(Color(0xFFFFE27A).copy(alpha = .50f + .40f * glow), sp.r * (1.14f + .05f * glow), at + Offset(0f, sp.r * .06f)); disc(s, false, at, 1f, 1f, if (sel) .55f * lift.value else 0f); if (sel) drawCircle(Color(0xFF7DFFB0), sp.r * .97f, at - Offset(0f, .55f * lift.value * sp.r * .62f), style = Stroke(sp.r * .12f)) }
                        if (all > 5 && p in 1..24 && n > 0) { val t = ink.measure("$all", TextStyle(if (s == 0) Color(0xFF4A2A1A) else Color.White, fontSize = (sp.r * .95f).toSp(), fontWeight = FontWeight.Black)); drawText(t, topLeft = sp.man(s, p, n - 1, all) - Offset(t.size.width / 2f, t.size.height / 2f)) }
                    }
                    if (sh != null) {
                        val s = here.turn; val st = sh.step; val k = run.value; val foe = 1 - s
                        if (sh.hit) { val from = sp.man(foe, 25 - st.to, 0, 1); val n = here.men[foe][25]; val f = fall.value; disc(foe, false, boardGlide(from, sp.man(foe, 25, n, n + 1), f), 1f, 1f, liftAt(f) * 1.2f) }
                        val a = sh.dragged?.let { it - Offset(0f, c * .4f) } ?: sp.man(s, st.from, here.men[s][st.from] - 1, here.men[s][st.from]); val n = here.men[s][st.to]; val b = sp.man(s, st.to, n, n + 1); val at = a + (b - a) * k
                        if (st.to == 0 && k > .85f) drawHomeMan(b, sp.tray * .40f, sp.r * .25f, if (s == 0) BackIvory else BackNight) else disc(s, false, at, 1f + .06f * liftAt(k), 1f, if (sh.dragged != null) 1f - k else liftAt(k) * 1.1f)
                    }
                }
                // Dice: a played number grows pale.
                if (now.thrown.isNotEmpty() || (dice.rolling)) { val left = now.dice.toMutableList(); for (i in 0..1) { val f = now.thrown.getOrNull(i) ?: 1; val dead = !busy && !dice.rolling && (if (now.thrown[0] == now.thrown[1]) left.size <= (if (i == 0) 0 else 2) else !left.contains(f)); val look = dice.look(i); drawDie(sp.dice(diceSide, i), c * 1.08f, look, if (diceSide == 0) Color(0xFFFFF7E8) else Color(0xFF5B3F74), if (diceSide == 0) Color(0xFF2A1B2E) else Color(0xFFFFF1D8), if (dead) .38f else 1f) } }
                if (now.cube > 0) drawCube(sp.cube(if (now.offered) 1 - side else now.owner), c * (if (now.offered) 1.30f else 1.0f), if (now.offered) now.cube * 2 else if (now.cube == 1) 64 else now.cube, ink)
                if (dragging) with(set) { disc(side, false, finger!! - Offset(0f, c * .4f), 1.12f, 1f, 1f) }
                hint?.let { l -> for (st in l) { val n = now.men[side][st.from].coerceAtLeast(1); val m = now.men[side][st.to]; drawHintWay(sp.man(side, st.from, n - 1, n), sp.man(side, st.to, m, m + 1), c * .95f, glow) } }
            }
            SparkLayer(sparks, Modifier.fillMaxSize())
            // The buttons stand where the dice fall, in the middle of the mover's half.
            // Throw stands where the dice will fall; Double and Done in the other half, so neither is ever squeezed.
            val midOf = { k: Int -> sp.dice(k, 0).x / 2 + sp.dice(k, 1).x / 2 }
            if (mayThrow) { BackAt(midOf(side)) { BackButton("Throw", true) { roll() } }; if (Backgammon.canDouble(now)) BackAt(midOf(1 - side)) { BackButton("Double", false) { store.playClip("board_check.wav"); now = Backgammon.double(now) } } }
            else if (mayEnd) BackAt(midOf(1 - side)) { BackButton("Done", true) { store.playTap(); now = Backgammon.finish(now) } }
            DuelRound(ready && now.winner >= 0 && !closed, mode, strength, BackNames, true, if (now.winner < 0) null else now.winner == 0, Backgammon.points(now).let { p -> (when (now.kind) { 0 -> "The double was refused"; 2 -> "A gammon: no man was home yet"; 3 -> "A backgammon: far from home"; else -> "All fifteen men are home" }) + ". $p ${if (p == 1) "point" else "points"}." }, now.tally) { store.playTap(); start(Backgammon.next(now, Random.nextInt(1, 1_000_000))) }
        }
    }
    if (now.offered && (friends || now.turn == 1) && !busy) AskCard(if (friends) "${who(1 - now.turn)}, will you take the double?" else "The computer doubles", "The round would be worth ${now.cube * 2} points. If you refuse, you lose ${now.cube}.", listOf("Take it" to { store.playTap(); now = Backgammon.answer(now, true) }, "Give up the round" to { store.playTap(); now = Backgammon.answer(now, false) })) { }
}

@Composable
private fun BoxScope.BackAt(x: Float, content: @Composable () -> Unit) = Box(Modifier.align(Alignment.CenterStart).offset { androidx.compose.ui.unit.IntOffset(x.toInt() - 80.dp.roundToPx(), 0) }.width(160.dp), contentAlignment = Alignment.Center) { content() }

@Composable
private fun BackButton(words: String, main: Boolean, onClick: () -> Unit) {
    val t = rememberPulse(main); val touch = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Surface(onClick = onClick, interactionSource = touch, modifier = Modifier.height(44.dp).pressSink(touch).graphicsLayer { val k = if (main) 1f + .03f * t() else 1f; scaleX = k; scaleY = k }, shape = RoundedCornerShape(16.dp), color = if (main) Look.Plum else Look.Cream, contentColor = if (main) Color.White else Look.Ink, shadowElevation = 8.dp) { Box(Modifier.padding(horizontal = 13.dp), contentAlignment = Alignment.Center) { Text(words, fontSize = 15.sp, fontWeight = FontWeight.Black, maxLines = 1) } }
}

/** A man lying on its edge in the tray. */
private fun DrawScope.drawHomeMan(at: Offset, half: Float, t: Float, color: Color) {
    val o = at - Offset(half, t); val s = Size(half * 2, t * 2); val r = CornerRadius(t * .7f); drawRoundRect(Color.Black.copy(alpha = .30f), o + Offset(0f, t * .5f), s, r); drawRoundRect(Brush.horizontalGradient(listOf(lerp(color, Color.Black, .25f), lerp(color, Color.White, .35f), color, lerp(color, Color.Black, .42f)), o.x, o.x + s.width), o, s, r); drawLine(Color.White.copy(alpha = .35f), o + Offset(t, t * .45f), o + Offset(s.width - t, t * .45f), t * .28f, StrokeCap.Round); drawRoundRect(Color.Black.copy(alpha = .35f), o, s, r, style = Stroke(t * .16f))
}
private fun DrawScope.drawCube(c: Offset, s: Float, n: Int, ink: TextMeasurer) {
    val o = c - Offset(s / 2, s / 2); val r = CornerRadius(s * .20f); drawRoundRect(Color.Black.copy(alpha = .35f), o + Offset(s * .05f, s * .12f), Size(s, s), r); drawRoundRect(Color(0xFFB99B6A), o + Offset(0f, s * .08f), Size(s, s), r); drawRoundRect(Brush.linearGradient(listOf(Color.White, Color(0xFFFBEBCB), Color(0xFFE3C793)), o, o + Offset(s, s)), o, Size(s, s), r)
    val t = ink.measure("$n", TextStyle(Color(0xFF7A2436), fontSize = (s / density * .52f).sp / fontScale, fontWeight = FontWeight.Black)); drawText(t, topLeft = c - Offset(t.size.width / 2f, t.size.height / 2f))
}
private fun backPoint(sp: BackSpace, x: Float, low: Boolean) = Path().apply { val y = if (low) sp.h - sp.edge else sp.edge; val tip = if (low) y - sp.long else y + sp.long; moveTo(x - sp.u * .47f, y); lineTo(x, tip); lineTo(x + sp.u * .47f, y); close() }

private fun DrawScope.drawBackBoard(sp: BackSpace) {
    val u = sp.u; val w = size.width; val h = size.height; val felt = listOf(Color(0xFF2B6F66), Color(0xFF1F5850), Color(0xFF17463F))
    drawRect(Color(0xFF2A130A), Offset(sp.edge / 2, sp.edge / 2), Size(w - sp.edge, h - sp.edge))
    fun cloth(r: Rect, seed: Int) { drawRect(Brush.linearGradient(felt, r.topLeft, r.bottomRight), r.topLeft, r.size); val rng = Random(seed); val t = 1.2f * density; repeat((r.width * r.height / (t * t * 30)).toInt().coerceAtMost(5000)) { val p = Offset(r.left + rng.nextFloat() * r.width, r.top + rng.nextFloat() * r.height); val a = rng.nextFloat() * 6.28f; drawLine((if (it % 2 == 0) Color.White else Color.Black).copy(alpha = .04f), p, p + Offset(cos(a) * t * 2, sin(a) * t * 2), t * .5f) } }
    val left = Rect(sp.edge, sp.edge, sp.edge + u * 6, h - sp.edge); val right = Rect(sp.edge + u * 6 + sp.bar, sp.edge, sp.edge + u * 12 + sp.bar, h - sp.edge); cloth(left, 3); cloth(right, 4)
    // Points of light and dark wood let into the cloth, each with a thin golden line.
    for (p in 1..24) { val x = sp.x(0, p); val low = sp.low(0, p); val t = backPoint(sp, x, low); val light = p % 2 == 0; val a = if (light) Color(0xFFE2BE84) else Color(0xFFB65B3A); val y = if (low) h - sp.edge else sp.edge; val tip = if (low) y - sp.long else y + sp.long
        drawPath(Path().apply { addPath(t, Offset(u * .03f, u * .05f)) }, Color.Black.copy(alpha = .28f)); drawPath(t, Brush.linearGradient(listOf(lerp(a, Color.White, .22f), a, lerp(a, Color(0xFF2A1040), .20f)), Offset(x - u * .5f, y), Offset(x + u * .5f, tip)))
        for (i in -2..2) drawLine(Color(0xFF4A200A).copy(alpha = .10f), Offset(x + i * u * .15f, y), Offset(x + i * u * .03f, y + (tip - y) * (.82f - .1f * kotlin.math.abs(i))), u * .025f); drawPath(t, Color(0xFFFFE7A8).copy(alpha = .50f), style = Stroke(u * .028f, join = StrokeJoin.Round)) }
    // The bar and the trays.
    val bar = Rect(left.right, sp.edge, right.left, h - sp.edge); drawWood(bar, Woods.Walnut, 21, false); drawRect(Brush.horizontalGradient(0f to Color.Black.copy(alpha = .30f), .14f to Color.White.copy(alpha = .18f), .5f to Color.White.copy(alpha = .05f), .86f to Color.Black.copy(alpha = .06f), 1f to Color.Black.copy(alpha = .38f), startX = bar.left, endX = bar.right), bar.topLeft, bar.size)
    for (y in listOf(h * .20f, h * .80f)) { val s = Size(sp.bar * .34f, u * .9f); drawRoundRect(Brush.linearGradient(listOf(Color(0xFFFFE7A8), Color(0xFFB9822F), Color(0xFFF3CD7A))), Offset(bar.center.x - s.width / 2, y - s.height / 2), s, CornerRadius(u * .08f)); for (d in listOf(-.28f, .28f)) drawCircle(Color(0xFF7A4A12), u * .05f, Offset(bar.center.x, y + s.height * d)) }
    val side = Rect(right.right, sp.edge, w - sp.edge, h - sp.edge); drawWood(side, Woods.Walnut, 22, false)
    for (low in listOf(false, true)) { val t = Rect(sp.trayX - sp.tray * .42f, if (low) h * .5f + u * 2.1f else sp.edge + u * .14f, sp.trayX + sp.tray * .42f, if (low) h - sp.edge - u * .14f else h * .5f - u * 2.1f); drawRoundRect(Color(0xFF241008), t.topLeft, t.size, CornerRadius(u * .18f)); drawRoundRect(Brush.verticalGradient(0f to Color.Black.copy(alpha = .5f), .12f to Color(0xFF17463F), 1f to Color(0xFF22605A), startY = t.top, endY = t.bottom), t.topLeft, t.size, CornerRadius(u * .18f)); drawRoundRect(Color.White.copy(alpha = .14f), t.topLeft, t.size, CornerRadius(u * .18f), style = Stroke(u * .03f)) }
    for (r in listOf(left, right)) { drawRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = .35f), Color.Transparent), r.top, r.top + u * .35f), r.topLeft, Size(r.width, u * .35f)); drawRect(Brush.horizontalGradient(listOf(Color.Black.copy(alpha = .30f), Color.Transparent), r.left, r.left + u * .30f), r.topLeft, Size(u * .30f, r.height)) }
    drawWoodFrame(Rect(0f, 0f, w, h), sp.edge, Woods.Mahogany)
}

// ==================== COVER AND GUIDE ====================

private fun DrawScope.backPatch(o: Offset, u: Float, n: Int, tall: Float, first: Int = 0) {
    val w = u * n; val e = u * .16f; drawRoundRect(Color.Black.copy(alpha = .22f), o - Offset(e, e - u * .07f), Size(w + e * 2, tall + e * 2), CornerRadius(u * .2f)); drawRoundRect(Brush.linearGradient(listOf(Color(0xFF9A5A3A), Color(0xFF5A2A1A)), o, o + Offset(w, tall)), o - Offset(e, e), Size(w + e * 2, tall + e * 2), CornerRadius(u * .2f)); drawRect(Brush.linearGradient(listOf(Color(0xFF2B6F66), Color(0xFF17463F)), o, o + Offset(w, tall)), o, Size(w, tall))
    for (low in listOf(true, false)) for (i in 0 until n) { val x = o.x + u * (i + .5f); val y = if (low) o.y + tall else o.y; val a = if ((i + first + (if (low) 0 else 1)) % 2 == 0) Color(0xFFE2BE84) else Color(0xFFB65B3A); val p = Path().apply { moveTo(x - u * .46f, y); lineTo(x, y + (if (low) -1 else 1) * tall * .40f); lineTo(x + u * .46f, y); close() }; drawPath(p, Brush.linearGradient(listOf(lerp(a, Color.White, .2f), a), Offset(x - u * .4f, y), Offset(x + u * .4f, y))); drawPath(p, Color(0xFFFFE7A8).copy(alpha = .45f), style = Stroke(u * .028f)) }
}
internal val BackgammonCover: DrawScope.(TextMeasurer) -> Unit = {
    val k = min(size.width, size.height) * .86f; val u = k / 3.1f; val o = center - Offset(u * 1.5f, k * .42f); backPatch(o, u, 3, k * .84f)
    with(BackPictures.of(u * .46f, this)) { for (i in 0..1) disc(0, false, o + Offset(u * .5f, k * .84f - u * (.5f + i * .86f))); for (i in 0..1) disc(1, false, o + Offset(u * 2.5f, u * (.46f + i * .86f))) }
    drawDie(o + Offset(u * 1.62f, k * .60f), u * .78f, restingDie(6, .34f)); drawDie(o + Offset(u * 1.38f, k * .28f), u * .66f, restingDie(5, -.30f))
}
private fun ease(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
private fun DrawScope.backPage(first: Int = 0, draw: DrawScope.(u: Float, low: (Int, Int) -> Offset, high: (Int, Int) -> Offset, set: DiscSet) -> Unit) { val u = min(size.width / 6.8f, size.height / 5.6f); val tall = size.height * .86f; val o = center - Offset(u * 3f, tall / 2); backPatch(o, u, 6, tall, first); draw(u, { x, i -> o + Offset(u * (x + .5f), tall - u * (.48f + i * .88f)) }, { x, i -> o + Offset(u * (x + .5f), u * (.48f + i * .88f)) }, BackPictures.of(u * .44f, this)) }
internal val BackgammonGuide = listOf(
    GuidePage("Two dice, two moves", "Each die moves a man that many points. Your men run towards the lower right. Equal dice count twice.", 4f) { t, _ -> backPage { u, low, high, set ->
        val a = ease(t, 1.0f, 1.5f); val b = ease(t, 1.9f, 2.4f); drawDie(center + Offset(-u * .7f, 0f), u * 1.0f, restingDie(3, .3f), alpha = if (a >= 1f) .4f else 1f); drawDie(center + Offset(u * .7f, 0f), u * 1.0f, restingDie(2, -.2f), alpha = if (b >= 1f) .4f else 1f)
        with(set) { for (i in 0..1) disc(0, false, low(0, i)); disc(0, false, low(3, 0)); for (i in 0..1) disc(1, false, high(4, i)); disc(0, false, boardGlide(boardGlide(low(0, 2), low(3, 1), a), low(5, 0), b), 1f, 1f, (liftAt(a) + liftAt(b)) * 1.1f) } } },
    GuidePage("Hit a single man", "Two men hold a point. A man alone can be hit: it waits on the bar and must come in again first.", 3.8f) { t, _ -> backPage(1) { u, low, high, set ->
        val a = ease(t, .8f, 1.3f); val f = ease(t, 1.35f, 1.9f); with(set) { for (i in 0..1) disc(1, false, low(1, i)); disc(1, false, boardGlide(low(4, 0), center + Offset(0f, -u * .1f), f), 1f, 1f, liftAt(f) * 1.2f); disc(0, false, low(0, 0)); disc(0, false, high(3, 0)); disc(0, false, boardGlide(low(0, 1), low(4, 0), a), 1f, 1f, liftAt(a) * 1.1f) } } },
    GuidePage("Bring them all home", "When all your men are in your last six points, the dice take them off the board.", 3.8f) { t, _ -> backPage { _, low, high, set ->
        with(set) { for ((x, n) in listOf(0 to 2, 2 to 2, 3 to 1, 5 to 2)) for (i in 0 until n) { val late = listOf(5, 3, 2).indexOf(x); val go = late >= 0 && i == n - 1; val k = if (go) ease(t, .7f + late * .55f, 1.2f + late * .55f) else 0f; disc(0, false, boardGlide(low(x, i), Offset(size.width * 1.04f, size.height * .6f), k), 1f, 1f - ease(k, .8f, 1f), liftAt(k) * 1.2f) }; for (i in 0..1) disc(1, false, high(1, i)) } } },
    GuidePage("Play both if you can", "You must use both dice when there is a way. First to bring all fifteen men off wins.", 4f) { t, _ ->
        val n = (t / 4f * 16).toInt(); drawFace(0, Offset(size.width * .22f, size.height * .46f), size.height * .22f, Mood.HAPPY); for (i in 0 until min(15, n)) drawHomeMan(Offset(size.width * .64f, size.height * (.86f - i * .050f)), size.width * .17f, size.height * .022f, BackIvory) }
)
