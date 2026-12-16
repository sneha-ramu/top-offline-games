package com.topgames.ui.games

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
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
import com.topgames.core.FoleyEffect
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.currentEpochDay
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

@Composable
internal fun GolfSolitaireGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { GolfSolitaireTable(game, state, store, endless) }
}

/** Sizes and places for one table: the seven columns across the fairway, the pack and the green below them, the scorecard along the bottom. */
private class GolfSolitairePlan(size: Size, d: Density, val wide: Boolean) {
    val cw: Int; val ch: Float; val big: Float; val step: Float; val fan: Float; val left: Float; val top: Float
    val stock: Offset; val green: Offset; val card: Rect
    init {
        with(d) {
            val edge = (10.dp + 8.dp).toPx(); val w = size.width - 2 * edge; val h = size.height - 2 * edge; val cardH = 76.dp.toPx()
            if (wide) {
                big = 1.15f; val c = minOf((h - cardH - 10.dp.toPx()) / (CARD_RATIO * 2.3f), w * .66f / 7.3f, 130.dp.toPx()); cw = c.toInt(); ch = cw * CARD_RATIO; step = cw * 1.10f; fan = ch * .32f
                val cols = step * 6 + cw; val side = cw * big * 2.6f; val gap = (w - cols - side).coerceAtLeast(0f) / 3
                left = edge + gap; top = edge + (h - cardH - 10.dp.toPx() - (ch + fan * 4)) * .45f
                val x = left + cols + gap + side / 2; val y = top + (ch + fan * 4) / 2
                stock = Offset(x - cw * big * .70f, y); green = Offset(x + cw * big * .70f, y)
            } else {
                big = 1.32f; val c = minOf(w / 7f * .92f, (h - cardH - 16.dp.toPx()) / (CARD_RATIO * (2.25f + big + .9f)), 108.dp.toPx()); cw = c.toInt(); ch = cw * CARD_RATIO; step = minOf(w / 7f, cw * 1.13f); fan = ch * .31f
                left = size.width / 2 - (step * 6 + cw) / 2
                val spare = h - cardH - 16.dp.toPx() - ch * (2.24f + big); top = edge + spare * .10f
                val y = top + ch + fan * 4 + spare * .45f + ch * big / 2; val gap = cw * big * .86f
                stock = Offset(size.width / 2 - gap, y); green = Offset(size.width / 2 + gap, y)
            }
            val cardW = minOf(w, 520.dp.toPx()); card = Rect(size.width / 2 - cardW / 2, size.height - edge - cardH, size.width / 2 + cardW / 2, size.height - edge)
        }
    }
    fun spot(c: Int, i: Int) = Offset((left + step * c).roundToInt().toFloat(), (top + fan * i).roundToInt().toFloat())
    private fun corner(c: Offset) = Offset((c.x - cw * big / 2f).roundToInt().toFloat(), (c.y - ch * big / 2f).roundToInt().toFloat())
    val stockAt = corner(stock); val greenAt = corner(green)
    fun box(c: Offset) = Rect(c.x - cw * big / 2, c.y - ch * big / 2, c.x + cw * big / 2, c.y + ch * big / 2)
    /** The cards that make up one column on screen, for touches. */
    fun column(c: Int, n: Int) = Rect(spot(c, 0), Size(cw.toFloat(), ch + fan * (n - 1).coerceAtLeast(0)))

    fun places(s: GolfSolitaireState, wait: (Card) -> Float, bend: Float): List<Placed> = buildList {
        for (c in 0..6) s.columns[c].forEachIndexed { i, card -> add(Placed(card, spot(c, i), true, 100 + i, wait(card), bend)) }
        s.stock.forEachIndexed { k, card -> val i = s.stock.size - 1 - k; add(Placed(card, stockAt + packStep(i, (cw * big).toInt(), 4), false, k, wait(card), bend, size = big)) }
        s.waste.forEachIndexed { i, card -> val near = i >= s.waste.size - 6; add(Placed(card, greenAt, true, 200 + i, wait(card), bend, tilt = if (near && i < s.waste.size - 1) ((card.id * 37) % 11 - 5) * 1.3f else 0f, size = big)) }
    }
}

@Composable
private fun GolfSolitaireTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<GolfSolitaireState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.columns.size == 7 && it.left + it.stock.size + it.waste.size == 52 && it.cards.size == it.pars.size }
    var now by remember(session) { mutableStateOf(saved ?: GolfSolitaire.new(level, endless, if (state.dailyModeActive) currentEpochDay().toInt() else if (endless) Random.nextInt(1, 1_000_000) else level)) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val motion = remember(session) { CardMotion() }; val sparks = remember(session) { Sparks() }
    var hint by remember(session) { mutableStateOf<Int?>(null) }; var thinking by remember(session) { mutableStateOf<Job?>(null) }
    var gathered by remember(session) { mutableStateOf(false) }; var asked by remember(session) { mutableStateOf("") }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var plan by remember(session) { mutableStateOf<GolfSolitairePlan?>(null) }; var table by remember(session) { mutableStateOf(Size.Zero) }
    val over = GolfSolitaire.over(now); val busy = gathered || finished
    // The hole's result shows a breath after the last card, so the card can land first.
    var showOver by remember(session) { mutableStateOf(false) }
    LaunchedEffect(motion) { motion.landed = { store.playCardSnap() } }
    LaunchedEffect(over, now.hole) {
        if (!over) { showOver = false; return@LaunchedEffect }
        tablePause(if (GolfSolitaire.cleared(now)) 650 else 420); showOver = true
        val p = plan
        if (GolfSolitaire.cleared(now)) { store.playClip("golf_cup.wav", 0, .8f); if (p != null) sparks.burst(p.box(p.green).center, Color(0xFFFFF4C8), p.cw * 1.1f, 18, 1.1f) } else store.playClip("chime_metal_3.wav", 0, .35f)
        if (now.strokes < now.par) { haptic.performHapticFeedback(HapticFeedbackType.LongPress); if (p != null) sparks.say(GolfSolitaire.name(now.strokes, now.par, GolfSolitaire.cleared(now)), p.box(p.green).center - Offset(0f, p.ch * .8f), Color(0xFFFFF0B8), big = true) }
    }

    fun quiet() { thinking?.cancel(); hint = null; asked = "" }
    fun play(m: Int) {
        if (busy || !GolfSolitaire.allowed(now, m)) return
        val before = now; now = GolfSolitaire.play(now, m)
        if (m == GolfSolitaire.TURN) { store.playCardSlide(); motion.next = Flight(-.10f) }
        else {
            val p = plan; val n = now.streak; motion.next = Flight(.10f)
            store.playCardSlide(); store.playClip("marimba_win_note.wav", (n - 1).coerceAtMost(14), .24f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            if (p != null) { val at = p.box(p.green).center; sparks.burst(at, Color(0xFFFFF4C8), p.cw * .5f, 5 + minOf(n, 8), .8f); if (n >= 3) sparks.say("$n in a row", at - Offset(0f, p.ch * .75f), Color(0xFFFFF0B8)) }
            if (before.columns[m].size == 1 && p != null) sparks.burst(p.spot(m, 0) + Offset(p.cw / 2f, p.ch / 2f), Color.White, p.cw * .45f, 6, .7f)
        }
    }
    fun deal(next: GolfSolitaireState) {
        quiet(); showOver = false; scope.launch {
            gathered = true; store.playCardRiffle(); tablePause(560); now = next; motion.next = golfSolitaireDealing(next); gathered = false; launch { repeat(9) { tablePause(if (it == 0) 60 else 95); store.playCardSlide() } }
        }
    }
    fun undo() { if (busy || now.past.isEmpty()) return; quiet(); now = GolfSolitaire.undo(now); store.playCardSlide() }
    fun again() { quiet(); now = GolfSolitaire.restart(now); store.playCardRiffle() }
    fun sure(what: String, words: String, act: () -> Unit) { if (now.past.isEmpty() && now.cards.isEmpty() || asked == what) act() else { asked = what; store.showToast(words); scope.launch { tablePause(3200); if (asked == what) asked = "" } } }
    /** Writes the hole on the card; after the ninth the round is scored. */
    fun next() {
        if (!GolfSolitaire.over(now) || busy) return
        quiet(); val after = GolfSolitaire.nextHole(now)
        if (!endless && after.cards.size >= GolfSolitaire.HOLES) {
            val done = now.copy(cards = after.cards, pars = after.pars, points = after.points); now = done; finished = true
            scope.launch {
                val under = GolfSolitaire.totalPar(done) - GolfSolitaire.total(done)
                if (under >= 0) { store.playEffect(FoleyEffect.SUGAR_WIN); cheer = if (under == 0) "Round on par!" else "$under under par!"; tablePause(1700); cheer = null; store.recordVaultWin(game, done.points, "Round of ${GolfSolitaire.total(done)}, par ${GolfSolitaire.totalPar(done)}", GolfSolitaire.stars(done)) }
                else { store.playClip("chime_metal_1.wav", 0, .4f); tablePause(900); store.recordVaultLoss(game, "${-under} over par", "Par for the round was ${GolfSolitaire.totalPar(done)}. Plan each hole so the long runs come out together") }
            }
            return
        }
        if (endless) store.updateVaultBestScore(game, after.points)
        deal(after)
    }
    fun help() {
        if (busy || thinking?.isActive == true || GolfSolitaire.over(now)) return
        quiet(); thinking = scope.launch {
            val way = withContext(Dispatchers.Default) { GolfSolitaireSolver().way(now) }
            now = now.copy(hints = now.hints + 1); val m = way.firstOrNull() ?: return@launch
            hint = m; store.playTap(); tablePause(2600); hint = null
        }
    }

    CardRoom(
        top = { m, wide ->
            val round = golfSolitaireRoundToPar(now)
            SlimGoal(m, if (endless) "Endless · hole ${now.played + 1}" else "Level $level · hole ${now.hole + 1} of ${GolfSolitaire.HOLES}", if (endless) (35 - now.left) / 35f else (now.hole + (35 - now.left) / 35f) / GolfSolitaire.HOLES,
                if (endless) listOf("points" to grouped(now.points), "strokes" to "${now.strokes}", "par" to "${now.par}") else listOf("strokes" to "${now.strokes}", "par" to "${now.par}", "round" to golfSolitaireToPar(round)), wide)
        },
        tools = { m, wide ->
            val undo: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.AutoMirrored.Rounded.Undo, "Undo", ready = !busy && now.past.isNotEmpty()) { undo() } }
            val light: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.Lightbulb, "Hint", active = hint != null, ready = !busy && !over) { help() } }
            val swap: @Composable (Modifier) -> Unit = { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !gathered) }
            if (endless) ToolGrid(m, wide, undo, light, { ToolTile(it, Icons.Rounded.Shuffle, "New hole", active = asked == "new", ready = !busy) { sure("new", "Tap again for a new hole") { deal(GolfSolitaire.deal(level, true, Random.nextInt(1, 1_000_000), 0, now.cards, now.pars, now.points, now.played)) } } }, swap)
            else ToolGrid(m, wide, undo, light, { ToolTile(it, Icons.Rounded.Replay, "Replay", active = asked == "again", ready = !busy && now.past.isNotEmpty()) { sure("again", "Tap again to play this hole again") { again() } } }, swap)
        }
    ) { wide ->
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val area = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat()); val density = LocalDensity.current; val here = remember(area, density, wide) { GolfSolitairePlan(area, density, wide) }
            val art = rememberCardArt(here.cw, CardPrint.BIG, CardBack.FERN); val large = rememberCardArt((here.cw * here.big).roundToInt(), CardPrint.BIG, CardBack.FERN)
            val shown = remember(motion) { arrayOfNulls<Any>(3) }; val focus = remember { FocusRequester() }
            SideEffect {
                plan = here; table = area
                if (shown[0] !== now || shown[1] !== here || shown[2] != gathered) {
                    val f = motion.next ?: Flight(); motion.next = null; val w = here.cw.toFloat()
                    if (gathered) motion.settle(Cards.deck().mapIndexed { i, c -> Placed(c, here.stockAt, false, i, (i % 9) * .02f, size = here.big) }, w)
                    else if (shown[0] == null && saved == null) {
                        val d = golfSolitaireDealing(now); var z = 0
                        for (c in now.columns.flatten().sortedByDescending { d.wait(it) }) motion.put(c, here.stockAt, false, 30 + z++); for (c in now.stock + now.waste) motion.put(c, here.stockAt, false, 0)
                        motion.settle(here.places(now, d.wait, d.bend), w); scope.launch { store.playCardRiffle(); repeat(9) { tablePause(95); store.playCardSlide() } }
                    } else motion.settle(here.places(now, f.wait, f.bend), w, jump = shown[0] == null || shown[1] !== here)
                    shown[0] = now; shown[1] = here; shown[2] = gathered
                }
            }
            LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
            GolfSolitaireScene(here)
            val glow = if (hint != null) rememberInfiniteTransition().animateFloat(.35f, 1f, infiniteRepeatable(tween(520, easing = LinearEasing), RepeatMode.Reverse)) else null
            val off by rememberUpdatedState(busy)
            Box(
                Modifier.fillMaxSize().semantics { contentDescription = golfSolitaireWords(now) }.focusRequester(focus)
                    .onKeyEvent { e -> if (e.type != KeyEventType.KeyDown) false else when (e.key) { Key.Z, Key.Backspace -> { undo(); true }; Key.H -> { help(); true }; Key.Spacebar -> { quiet(); play(GolfSolitaire.TURN); true }; Key.Enter, Key.N -> { next(); true }; else -> false } }.focusable()
                    .pointerInput(here) {
                        awaitEachGesture {
                            val down = awaitFirstDown(); if (off) return@awaitEachGesture; down.consume(); val at = down.position; val s0 = now
                            val col = listOf(0f, 6.dp.toPx()).firstNotNullOfOrNull { g -> (0..6).firstOrNull { s0.columns[it].isNotEmpty() && here.column(it, s0.columns[it].size).inflate(g).contains(at) } }
                            quiet()
                            if (col == null) { if (here.box(here.stock).inflate(10.dp.toPx()).contains(at)) { if (GolfSolitaire.allowed(s0, GolfSolitaire.TURN)) play(GolfSolitaire.TURN) else store.playTap() }; return@awaitEachGesture }
                            val card = s0.columns[col].last()
                            if (!GolfSolitaire.allowed(s0, col)) { motion.shake(listOf(card)); store.playTap(); return@awaitEachGesture }
                            // A card can also be dragged down onto the green.
                            val home = motion.at(card) ?: at; var moved = false; motion.grab(listOf(card))
                            var near = false
                            while (true) {
                                val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break; ch.consume()
                                if (!moved && (ch.position - at).getDistance() > 8.dp.toPx()) moved = true
                                if (moved) { val to = home + (ch.position - at); motion.follow(listOf(card), to, Offset.Zero); near = ((to + Offset(here.cw / 2f, here.ch / 2f)) - here.box(here.green).center).getDistance() < here.cw * 1.4f }
                                if (ch.changedToUp() || !ch.pressed) break
                            }
                            motion.release(listOf(card))
                            if (!moved || near) play(col) else store.playCardSlide()
                        }
                    }
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    val g = glow?.value ?: 0f
                    if (now.stock.isEmpty() && !gathered) drawSlot(here.stockAt, large) { m -> drawCircle(Color.White.copy(alpha = .35f), large.w * .12f, m, style = Stroke(large.w * .03f)) }
                    if (hint == GolfSolitaire.TURN && now.stock.isNotEmpty()) drawCardGlow(large, here.stockAt + packStep(now.stock.lastIndex, large.w, 4), g)
                }
                CardLayer(motion, art, Modifier.fillMaxSize(), big = large) { c, at ->
                    val h = hint; if (h != null && h != GolfSolitaire.TURN && now.columns.getOrNull(h)?.lastOrNull() == c) drawCardGlow(art, at, glow?.value ?: 0f, Color(0xFFFFE27A))
                }
                if (!gathered && now.stock.isNotEmpty()) GolfSolitaireCount("${now.stock.size}", here.box(here.stock), density)
                GolfSolitaireCard(now, here, density)
            }
            SparkLayer(sparks, Modifier.fillMaxSize())
            AnimatedVisibility(showOver && over && !finished && !gathered, Modifier.align(Alignment.Center).padding(14.dp), enter = slideInVertically { it / 3 } + fadeIn(), exit = slideOutVertically { it / 3 } + fadeOut()) {
                val last = !endless && now.cards.size == GolfSolitaire.HOLES - 1
                Surface(Modifier.widthIn(max = 400.dp), shape = RoundedCornerShape(24.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 12.dp) {
                    Column(Modifier.padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Hole ${now.hole + 1}", fontSize = 13.sp, color = Look.InkSoft, fontWeight = FontWeight.Bold)
                        Text(GolfSolitaire.name(now.strokes, now.par, GolfSolitaire.cleared(now)), fontWeight = FontWeight.Black, fontSize = 24.sp)
                        Text("${now.strokes} strokes, par ${now.par}." + if (GolfSolitaire.cleared(now)) " Every card cleared!" else " ${now.left} ${if (now.left == 1) "card" else "cards"} left on the course.", fontSize = 14.sp, lineHeight = 18.sp, color = Look.InkSoft, textAlign = TextAlign.Center)
                        if (now.strokes > now.best) Text("The best possible was ${now.best}.", fontSize = 13.sp, color = Look.InkSoft)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            LookButton("Step back", Modifier.weight(1f), quiet = true, height = 48.dp) { undo() }
                            LookButton(if (last) "Finish round" else "Next hole", Modifier.weight(1.2f), height = 48.dp) { next() }
                        }
                    }
                }
            }
            Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
        }
    }
}

private fun golfSolitaireToPar(n: Int) = when { n == 0 -> "even"; n > 0 -> "+$n"; else -> "$n" }

/** A small number on the corner of the pack. */
@Composable
private fun GolfSolitaireCount(text: String, box: Rect, d: Density) = with(d) {
    Surface(Modifier.offset((box.left - 6.dp.toPx()).toDp(), (box.top - 10.dp.toPx()).toDp()).height(24.dp).widthIn(min = 24.dp), shape = CircleShape, color = Look.Cream, contentColor = Look.Ink, shadowElevation = 4.dp) { Box(Modifier.padding(horizontal = 7.dp), contentAlignment = Alignment.Center) { Text(text, fontSize = 13.sp, lineHeight = 15.sp, fontWeight = FontWeight.Black) } }
}

/** The scorecard: nine holes with their par and strokes, birdies ringed and bogeys boxed, the hole being played lit up. */
@Composable
private fun GolfSolitaireCard(s: GolfSolitaireState, p: GolfSolitairePlan, d: Density) = with(d) {
    val r = p.card; val start = if (s.endless) (s.played - s.cards.size) else 0
    Surface(Modifier.offset(r.left.toDp(), r.top.toDp()).size(r.width.toDp(), r.height.toDp()).semantics { contentDescription = "Scorecard: " + s.cards.indices.joinToString { "hole ${start + it + 1}, ${s.cards[it]} strokes, par ${s.pars[it]}" } }, shape = RoundedCornerShape(16.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 6.dp) {
        Row(Modifier.fillMaxSize().padding(horizontal = 6.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.width(34.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("hole", fontSize = 9.sp, lineHeight = 11.sp, color = Look.InkSoft); Text("par", fontSize = 9.sp, lineHeight = 11.sp, color = Look.InkSoft); Spacer(Modifier.height(3.dp)); Text("score", fontSize = 9.sp, lineHeight = 11.sp, color = Look.InkSoft)
            }
            val shown = if (s.endless) (s.cards.takeLast(GolfSolitaire.HOLES - 1).size + 1) else GolfSolitaire.HOLES; val first = if (s.endless) s.cards.size - (shown - 1) else 0
            for (i in 0 until GolfSolitaire.HOLES) {
                val k = first + i; val done = k < s.cards.size; val current = k == s.cards.size && i < shown
                val num = if (s.endless) s.played - s.cards.size + k + 1 else k + 1
                Column(Modifier.weight(1f).fillMaxHeight().padding(horizontal = 1.dp).then(if (current) Modifier.border(1.5.dp, Color(0xFF3E8E41), RoundedCornerShape(8.dp)) else Modifier), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Text(if (i < shown) "$num" else "", fontSize = 10.sp, lineHeight = 11.sp, fontWeight = FontWeight.Bold, color = Look.InkSoft)
                    Text(if (done) "${s.pars[k]}" else if (current) "${s.par}" else "", fontSize = 10.sp, lineHeight = 11.sp, color = Look.InkSoft)
                    Spacer(Modifier.height(2.dp))
                    Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                        if (done) {
                            val diff = s.cards[k] - s.pars[k]
                            Canvas(Modifier.fillMaxSize()) { val c = center; val rr = size.minDimension * .46f; val ink = Look.Ink.copy(alpha = .7f); val sw = 1.2.dp.toPx()
                                if (diff <= -1) drawCircle(Color(0xFFD0453A), rr, c, style = Stroke(sw)); if (diff <= -2) drawCircle(Color(0xFFD0453A), rr * .78f, c, style = Stroke(sw))
                                if (diff >= 1) drawRect(ink, c - Offset(rr, rr), Size(rr * 2, rr * 2), style = Stroke(sw)) }
                            Text("${s.cards[k]}", fontSize = 12.sp, lineHeight = 13.sp, fontWeight = FontWeight.Black, color = if (s.cards[k] < s.pars[k]) Color(0xFFB83228) else Look.Ink)
                        } else if (current) Text("${s.strokes}", fontSize = 12.sp, lineHeight = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFF3E8E41))
                    }
                }
            }
            Column(Modifier.width(44.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("total", fontSize = 9.sp, lineHeight = 11.sp, color = Look.InkSoft)
                val toPar = golfSolitaireRoundToPar(s)
                Text(golfSolitaireToPar(toPar), fontSize = 15.sp, lineHeight = 17.sp, fontWeight = FontWeight.Black, color = if (toPar < 0) Color(0xFFB83228) else Look.Ink)
            }
        }
    }
}

private fun golfSolitaireDealing(s: GolfSolitaireState): Flight { val order = HashMap<Card, Float>(); var n = 0; for (r in 0..4) for (c in 0..6) s.columns[c].getOrNull(r)?.let { order[it] = n++ * .022f }; return Flight(.05f) { order[it] ?: (n * .022f + .1f) } }

private fun golfSolitaireWords(s: GolfSolitaireState) = buildString {
    append("Golf, hole ${s.hole + 1}. ${s.strokes} strokes, par ${s.par}. On the green: ${s.waste.last().words}. Pack ${s.stock.size}. ")
    s.columns.forEachIndexed { i, c -> append("Column ${i + 1}: ${c.lastOrNull()?.words ?: "empty"}. ") }
}

// ==================== THE COURSE ====================

/** A golf course seen from above: mown stripes, a bunker, trees round the edge, and the putting green with its flag where the cards are played. */
@Composable
private fun GolfSolitaireScene(p: GolfSolitairePlan) {
    val dark = Look.dark
    // A breeze: the flag ripples and cloud shadows slide slowly over the course.
    val breeze = rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(40_000, easing = LinearEasing)))
    Felt(FeltLook.FAIRWAY, Modifier.fillMaxSize(), rim = BaizeRim)
    Spacer(Modifier.fillMaxSize().padding(BaizeRim).drawWithCache {
        val round = 22.dp.toPx() - BaizeRim.toPx() * .55f; val edge = Path().apply { addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(round))) }
        val o = Offset(BaizeRim.toPx(), BaizeRim.toPx()); val g = p.box(p.green).center - o; val r = p.cw * p.big * 1.25f
        val rng = Random(31); val trees = List(9) { val side = it % 3; Triple(rng.nextFloat(), rng.nextFloat(), side) }; val stars = List(40) { Offset(rng.nextFloat(), rng.nextFloat()) }
        onDrawBehind {
            clipPath(edge) {
                val w = size.width; val h = size.height
                // Mowing stripes, light and dark, running down the fairway on a slant.
                val band = w / 7f
                rotate(-18f, Offset(w / 2, h / 2)) { for (i in -6..14) if (i % 2 == 0) drawRect(Color.White.copy(alpha = if (dark) .025f else .06f), Offset(-w + i * band, -h), Size(band, h * 3)) }
                // The bunker beside the green.
                val b = g + Offset(r * .95f, r * 1.05f)
                val sand = Path().apply { moveTo(b.x - r * .55f, b.y); cubicTo(b.x - r * .6f, b.y - r * .45f, b.x + r * .2f, b.y - r * .5f, b.x + r * .55f, b.y - r * .1f); cubicTo(b.x + r * .8f, b.y + r * .25f, b.x + r * .1f, b.y + r * .45f, b.x - r * .2f, b.y + r * .32f); cubicTo(b.x - r * .45f, b.y + r * .25f, b.x - r * .5f, b.y + r * .2f, b.x - r * .55f, b.y); close() }
                if (!p.wide) { drawPath(sand, if (dark) Color(0xFF8A7A58).copy(alpha = .45f) else Color(0xFFF0DDA8)); drawPath(sand, Color.Black.copy(alpha = .10f), style = Stroke(2.dp.toPx())) }
                // The putting green: a smooth lighter oval round the open card, with a fringe.
                drawOval(SafeBrush.radialGradient(listOf(Color(0xFFB8E68A).copy(alpha = if (dark) .22f else .55f), Color(0xFF8ED16A).copy(alpha = if (dark) .14f else .35f), Color.Transparent), g, r * 1.25f), g - Offset(r * 1.25f, r), Size(r * 2.5f, r * 2f))
                drawOval(Color.White.copy(alpha = if (dark) .06f else .14f), g - Offset(r * 1.05f, r * .82f), Size(r * 2.1f, r * 1.64f), style = Stroke(1.5.dp.toPx()))
                // The flag stands just off the open card, its pole casting a shadow.
                val f = g + Offset(p.cw * p.big * .78f, -p.ch * p.big * .32f); val pole = p.ch * p.big * .78f
                drawOval(Color.Black.copy(alpha = .35f), f - Offset(p.cw * .10f, p.cw * .05f), Size(p.cw * .2f, p.cw * .1f))
                drawLine(Color.Black.copy(alpha = .16f), f, f + Offset(pole * .45f, -pole * .12f), 2.5.dp.toPx())
                drawLine(Color(0xFFF4F0E6), f, f - Offset(0f, pole), 2.2.dp.toPx())
                val ph = breeze.value * 2 * PI.toFloat(); val flap = sin(ph * 40); val flap2 = sin(ph * 40 + 1.7f)
                val flag = Path().apply { val t = f - Offset(0f, pole); moveTo(t.x, t.y); quadraticTo(t.x + p.cw * .30f, t.y + p.cw * (.05f + .06f * flap), t.x + p.cw * (.55f - .03f * flap2), t.y + p.cw * (.14f + .03f * flap2)); quadraticTo(t.x + p.cw * .28f, t.y + p.cw * (.22f + .06f * flap), t.x, t.y + p.cw * .34f); close() }
                drawPath(flag, Color(0xFFE5484D)); drawPath(flag, Color.Black.copy(alpha = .12f), style = Stroke(1.dp.toPx()))
                // Round trees in clumps along the edges.
                for ((x, y, side) in trees) {
                    val c = when (side) { 0 -> Offset(w * (.02f + x * .06f), h * (.25f + y * .6f)); 1 -> Offset(w * (.92f + x * .06f), h * (.2f + y * .65f)); else -> Offset(w * (.1f + x * .8f), h * (.985f + y * .03f)) }
                    val tr = p.cw * (.42f + .22f * y)
                    drawCircle(Color.Black.copy(alpha = .16f), tr, c + Offset(tr * .25f, tr * .25f))
                    drawCircle(if (dark) Color(0xFF173A22) else Color(0xFF2F7A34), tr, c); drawCircle(if (dark) Color(0xFF235232) else Color(0xFF4E9A44), tr * .66f, c - Offset(tr * .2f, tr * .22f))
                }
                if (dark) for (s in stars) drawCircle(Color.White.copy(alpha = .12f + .2f * s.y), 1.dp.toPx() * (.6f + s.x), Offset(s.x * w, s.y * h * .3f))
                // Cloud shadows by day, drifting across on the breeze.
                if (!dark) for ((k, y, s) in listOf(Triple(0f, .30f, 1f), Triple(.55f, .72f, .75f))) {
                    val cr = minOf(w, h) * .32f * s; val x = ((breeze.value + k) % 1f) * (w + cr * 4) - cr * 2; val c = Offset(x, h * y)
                    drawOval(SafeBrush.radialGradient(listOf(Color(0xFF0E3A1A).copy(alpha = .10f), Color.Transparent), c, cr), c - Offset(cr * 1.4f, cr * .8f), Size(cr * 2.8f, cr * 1.6f))
                }
            }
        }
    })
}

// ==================== HOW TO PLAY ====================

private fun golfSolitaireEase(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
private fun golfSolitaireBetween(a: Offset, b: Offset, k: Float) = a + (b - a) * k
private fun golfSolitaireHump(k: Float) = sin(k * PI.toFloat())

internal val GolfSolitaireGuide = listOf(
    GuidePage("One up or one down", "Play the last card of any column onto the green if it is one higher or one lower. Suits do not matter.", 3.6f) { t, ink ->
        val a = artFor(size.width * .19f, ink); val gx = size.width * .58f; val gy = size.height * .56f; drawCard(a, Cards.of("7S"), Offset(gx, gy))
        val names = listOf("8H", "9C"); val cols = listOf(.14f, .38f)
        names.forEachIndexed { i, n -> val k = golfSolitaireEase(t, .5f + i * 1.0f, 1.1f + i * 1.0f); val from = Offset(size.width * cols[i], size.height * .10f + a.h * .3f); val at = golfSolitaireBetween(from, Offset(gx, gy), k) - Offset(0f, golfSolitaireHump(k) * a.h * .25f)
            drawCard(a, null, Offset(size.width * cols[i], size.height * .10f), 1f); drawCard(a, Cards.of(if (i == 0) "KD" else "2S"), Offset(size.width * cols[i], size.height * .10f), 1f)
            drawCard(a, Cards.of(n), at, 1f, golfSolitaireHump(k) * .8f) }
        drawFinger(Offset(size.width * .14f + a.w * .5f, size.height * .10f + a.h * .7f), a.w * .9f, 1f - golfSolitaireEase(t, .45f, .7f), pressed = t in .25f..0.55f)
    },
    GuidePage("Turn when you are stuck", "Each card turned from the pack costs a stroke. Clear the columns with as few as you can.", 3.4f) { t, ink ->
        val a = artFor(size.width * .21f, ink); val sx = size.width * .18f; val gx = size.width * .58f; val y = size.height * .30f
        drawCard(a, null, Offset(sx, y), 0f); drawCard(a, Cards.of("4D"), Offset(gx, y))
        val k = golfSolitaireEase(t, .7f, 1.4f); drawCard(a, Cards.of("JC"), golfSolitaireBetween(Offset(sx, y), Offset(gx, y), k) - Offset(0f, golfSolitaireHump(k) * a.h * .2f), golfSolitaireEase(t, .9f, 1.3f), golfSolitaireHump(k))
        if (t > 1.4f) { val pop = golfSolitaireEase(t, 1.4f, 1.8f); drawCircle(Color(0xFFE5484D).copy(alpha = pop), a.w * .22f, Offset(sx + a.w * .5f, y + a.h * 1.3f)); drawLine(Color.White.copy(alpha = pop), Offset(sx + a.w * .38f, y + a.h * 1.3f), Offset(sx + a.w * .62f, y + a.h * 1.3f), a.w * .05f); drawLine(Color.White.copy(alpha = pop), Offset(sx + a.w * .5f, y + a.h * 1.18f), Offset(sx + a.w * .5f, y + a.h * 1.42f), a.w * .05f) }
        drawFinger(Offset(sx + a.w * .5f, y + a.h * .5f), a.w * .9f, 1f - golfSolitaireEase(t, .7f, 1.0f), pressed = t in .3f..0.75f)
    },
    GuidePage("No turning the corner", "Kings and aces do not join up: a queen goes on a king, but an ace does not.", 3.0f) { t, ink ->
        val a = artFor(size.width * .21f, ink); val y = size.height * .26f; drawCard(a, Cards.of("KH"), Offset(size.width * .40f, y))
        val k = golfSolitaireEase(t, .6f, 1.2f); val back = golfSolitaireEase(t, 1.7f, 2.2f)
        drawCard(a, Cards.of("AS"), golfSolitaireBetween(Offset(size.width * .12f, size.height * .62f), Offset(size.width * .40f, y + a.h * .2f), k * (1f - back)), 1f, golfSolitaireHump(k))
        if (t > 1.3f && t < 2.4f) { val c = Offset(size.width * .40f + a.w * 1.25f, y + a.h * .5f); drawCircle(Color(0xFFE5484D), a.w * .16f, c); drawLine(Color.White, c - Offset(a.w * .07f, a.w * .07f), c + Offset(a.w * .07f, a.w * .07f), a.w * .04f); drawLine(Color.White, c + Offset(a.w * .07f, -a.w * .07f), c - Offset(a.w * .07f, -a.w * .07f), a.w * .04f) }
    },
    GuidePage("Nine holes, beat par", "Strokes are the cards you turned and the cards left behind. Finish the nine holes at or under par to win the level.", 3.4f) { t, ink ->
        val w = size.width * .86f; val x0 = (size.width - w) / 2; val y = size.height * .38f; val cell = w / 9
        drawRoundRect(Color(0xFFFFF8E6), Offset(x0 - 8f, y - cell * .8f), Size(w + 16f, cell * 2.2f), CornerRadius(cell * .3f))
        val par = listOf(14, 12, 15, 13, 14, 16, 12, 13, 15); val got = listOf(12, 13, 15, 11, 14, 15, 10, 13, 14)
        for (i in 0..8) { val c = Offset(x0 + cell * (i + .5f), y + cell * .3f); val shown = golfSolitaireEase(t, .2f + i * .26f, .4f + i * .26f)
            drawCircle(Color(0xFF3E8E41).copy(alpha = .25f), cell * .07f, c - Offset(0f, cell * .55f))
            if (shown > 0f) { val d = got[i] - par[i]; if (d < 0) drawCircle(Color(0xFFD0453A).copy(alpha = shown), cell * .36f, c, style = Stroke(cell * .05f)) else if (d > 0) drawRect(Color(0xFF3A2E22).copy(alpha = shown), c - Offset(cell * .34f, cell * .34f), Size(cell * .68f, cell * .68f), style = Stroke(cell * .05f))
                drawCircle(Color(0xFF3A2E22).copy(alpha = .8f * shown), cell * .12f, c) } }
    }
)

/** A card leaping from a column onto the green, the flag beside it. */
internal fun DrawScope.golfSolitaireCover(ink: TextMeasurer) {
    val u = minOf(size.width * .86f, size.height * .86f); val a = artFor(u * .34f, ink); val c = center
    clipRect {
        drawOval(Color(0xFFA8DC7E).copy(alpha = .55f), c - Offset(u * .45f, u * .05f), Size(u * .9f, u * .5f))
        val f = c + Offset(u * .30f, u * .05f); drawLine(Color(0xFFF4F0E6), f, f - Offset(0f, u * .5f), u * .018f)
        drawPath(Path().apply { val t = f - Offset(0f, u * .5f); moveTo(t.x, t.y); lineTo(t.x + u * .2f, t.y + u * .06f); lineTo(t.x, t.y + u * .13f); close() }, Color(0xFFE5484D))
        drawCard(a, Cards.of("6H"), c - Offset(a.w * .75f, a.h * .25f), 1f, 0f, -6f)
        drawCard(a, Cards.of("7C"), c - Offset(a.w * .2f, a.h * .55f), 1f, .6f, 8f)
    }
}

/** Strokes against par so far: the holes on the card, and the hole just played once it is over but not yet written down. */
private fun golfSolitaireRoundToPar(s: GolfSolitaireState) =
    GolfSolitaire.total(s) - GolfSolitaire.totalPar(s) + if (GolfSolitaire.over(s) && (s.endless || s.cards.size <= s.hole)) s.strokes - s.par else 0
