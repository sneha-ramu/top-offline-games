package com.topgames.ui.games

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

@Composable
internal fun TripeaksGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { TripeaksTable(game, state, store, endless) }
}

/** Sizes and places for one table. [big] is how much larger the cards at the bottom are. */
private class PeaksPlan(size: Size, d: Density, val wide: Boolean) {
    val cw: Int; val ch: Float; val big: Float; val top: Float; val foot: Float; val stock: Offset; val waste: Offset; val wild: Offset
    private val left: Float; private val step: Float; private val row: Float
    init {
        with(d) {
            val edge = (BaizeRim + 6.dp).toPx(); val w = size.width - 2 * edge
            if (wide) { ch = minOf(size.height / 4.55f, w / 10.1f * CARD_RATIO); cw = (ch / CARD_RATIO).toInt(); step = cw * 1.06f; row = ch * .52f; big = 1.12f; top = size.height * .055f + ch * .22f }
            else { step = w / 10f; cw = minOf(step * .955f, 76.dp.toPx()).toInt(); ch = cw * CARD_RATIO; row = ch * .74f; big = minOf(2.15f, (size.height * .24f) / ch); top = (size.height - ch * 3.22f - ch * big) * .30f }
            left = size.width / 2 - step * 4.5f - cw / 2f; foot = top + row * 3 + ch
            val y = if (wide) foot + (size.height - edge - foot) * .5f else foot + (size.height - foot) * .44f; val gap = cw * big * (if (wide) 1.55f else 1.30f)
            // Sideways the streak lies in the left corner: the packs make room for it.
            val mid = if (wide) maxOf(size.width / 2, edge + 206.dp.toPx() + gap + cw * big / 2) else size.width / 2
            waste = Offset(mid, y); stock = Offset(mid - gap, y); wild = Offset(mid + gap, y)
        }
    }
    fun peak(i: Int) = Offset((left + Tripeaks.Half[i] * step / 2).roundToInt().toFloat(), (top + Tripeaks.Row[i] * row).roundToInt().toFloat())
    private fun corner(c: Offset) = Offset((c.x - cw / 2f).roundToInt().toFloat(), (c.y - ch / 2f).roundToInt().toFloat())
    val stockAt = corner(stock); val wasteAt = corner(waste); val wildAt = corner(wild)
    fun wildSpot(i: Int) = wildAt + Offset(cw * big * .13f * i, -cw * big * .05f * i)
    fun box(c: Offset) = Rect(c.x - cw * big / 2, c.y - ch * big / 2, c.x + cw * big / 2, c.y + ch * big / 2)
    /** Where the mountains end, just above the top cards. */
    val summits = List(3) { i -> peak(i) + Offset(cw / 2f, -ch * (if (wide) .16f else .46f)) }

    fun places(s: TripeaksState, wait: (Card) -> Float, bend: Float): List<Placed> = buildList {
        for (i in 0..27) if (s.gone shr i and 1 == 0) { val c = s.peaks[i]; add(Placed(c, peak(i), Tripeaks.Over[i] and s.gone.inv() == 0, 100 + i, wait(c), bend, turnWait = .12f)) }
        s.stock.forEachIndexed { i, c -> add(Placed(c, stockAt + packStep(i, (cw * big).toInt(), 3), false, i, wait(c), bend, size = big)) }
        val n = s.waste.size; for (i in maxOf(0, n - 6) until n) { val c = s.waste[i]; add(Placed(c, wasteAt, true, 200 + i, wait(c), bend, tilt = if (i == 0) 0f else ((c.id * 37) % 7 - 3) * .8f, size = big)) }
        for (i in 0 until s.wilds) add(Placed(Card(SPARE + i), wildSpot(i), true, 60 + i, 0f, 0f, size = big))
    }
}
private const val SPARE = Tripeaks.WILD_ID + 520

@Composable
private fun TripeaksTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<TripeaksState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.peaks.size == 28 && it.waste.isNotEmpty() }
    var now by remember(session) { mutableStateOf(saved ?: Tripeaks.new(level, endless, if (state.dailyModeActive) currentEpochDay().toInt() else if (endless) Random.nextInt(1, 1_000_000) else level)) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val motion = remember(session) { CardMotion() }; val sparks = remember(session) { Sparks() }
    var hint by remember(session) { mutableStateOf<Int?>(null) }; var thinking by remember(session) { mutableStateOf<Job?>(null) }; var goBack by remember(session) { mutableStateOf(0) }; var line by remember(session) { mutableStateOf<List<Int>>(emptyList()) }
    var gathered by remember(session) { mutableStateOf(false) }; var asked by remember(session) { mutableStateOf("") }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var plan by remember(session) { mutableStateOf<PeaksPlan?>(null) }; var table by remember(session) { mutableStateOf(Size.Zero) }
    val won = Tripeaks.won(now); val busy = gathered || won || finished; val stuck = Tripeaks.stuck(now) && !busy
    LaunchedEffect(motion) { motion.landed = { store.playCardSnap() } }

    fun quiet() { thinking?.cancel(); hint = null; goBack = 0; asked = "" }
    fun play(m: Int) {
        if (!Tripeaks.allowed(now, m)) return
        val p = plan ?: return; line = if (line.firstOrNull() == m) line.drop(1) else emptyList(); val before = now; val next = Tripeaks.play(now, m)
        store.playCardSlide()
        when (m) {
            Tripeaks.WILD -> { motion.put(next.waste.last(), p.wildSpot(before.wilds - 1), true, 900); store.playEffect(FoleyEffect.SUGAR_WIN) }
            Tripeaks.EXTRA -> { var i = 0; val order = next.stock.associateWith { i++ * .06f }; motion.next = Flight(.12f) { order[it] ?: 0f }; next.stock.forEach { if (!motion.has(it)) motion.put(it, p.wasteAt, true, 0) }; store.playCardRiffle() }
            Tripeaks.TURN -> motion.next = Flight(-.04f)
            else -> {
                val at = p.peak(m) + Offset(p.cw / 2f, p.ch / 2f); val n = next.streak; motion.next = Flight(.06f)
                sparks.say("+${Tripeaks.worth(n)}", at, Color(0xFFFFF0B8)); sparks.burst(at, Color(0xFFFFE9A8), p.cw * .5f, 5, .7f)
                store.playClip("marimba_win_note.wav", (n - 1).coerceAtMost(14), .28f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                if (m < 3) { sparks.burst(p.summits[m], Color.White, p.cw * .8f, 16, 1f); sparks.say("+100", p.summits[m], big = true); store.playEffect(FoleyEffect.SUGAR_WIN) }
                if (next.wilds > before.wilds) { motion.put(Card(SPARE + before.wilds), p.peak(m), true, 950); scope.launch { cheer = "Wild card!"; delay(1100); if (cheer == "Wild card!") cheer = null } }
            }
        }
        now = next
    }
    fun deal(next: TripeaksState) {
        quiet(); line = emptyList(); scope.launch {
            gathered = true; store.playCardRiffle(); delay(560); now = next; motion.next = peaksDealing(next); gathered = false; launch { repeat(8) { delay(if (it == 0) 60 else 110); store.playCardSlide() } }
        }
    }
    LaunchedEffect(session, won) {
        if (!won) return@LaunchedEffect
        quiet(); delay(700); val p = plan
        if (now.stock.isNotEmpty() && p != null) { sparks.say("+${50 * now.stock.size}", p.stock, big = true); store.playChipClink() }
        haptic.performHapticFeedback(HapticFeedbackType.LongPress); motion.cascade(now.waste.takeLast(6).reversed() + now.stock.reversed(), table, now.deal); launch { repeat(6) { store.playCardSlide(); delay(170) } }
        if (endless) {
            val wins = now.wins + 1; val total = now.total + now.score; store.updateVaultBestScore(game, now.score); cheer = if (wins == 1) "All three peaks!" else "$wins deals cleared!"; store.playEffect(FoleyEffect.SUGAR_WIN); delay(2300); cheer = null
            deal(Tripeaks.new(level, true, Random.nextInt(1, 1_000_000), wins, total))
        } else { delay(1500); finished = true; store.recordVaultWin(game, now.score, "Level $level done!", Tripeaks.stars(now)) }
    }
    fun sure(what: String, words: String, act: () -> Unit) { if (now.past.isEmpty() || asked == what) act() else { asked = what; store.showToast(words); scope.launch { delay(3200); if (asked == what) asked = "" } } }
    fun undo() { if (busy || now.past.isEmpty()) return; val left = goBack - 1; quiet(); line = emptyList(); goBack = left.coerceAtLeast(0); now = Tripeaks.undo(now); store.playCardSlide() }
    fun help() {
        if (busy || thinking?.isActive == true) return
        quiet(); thinking = scope.launch {
            val h = if (line.isNotEmpty()) TripeaksHelp(line) else withContext(Dispatchers.Default) { TripeaksHints.help(now) }
            now = now.copy(hints = now.hints + 1); line = h.line; val m = h.line.firstOrNull()
            if (m == null) { goBack = h.back; store.showToast(if (h.back > 0) "No way to the top from here. Go back ${h.back} ${if (h.back == 1) "step" else "steps"}." else "Take five more cards when the pack is empty."); return@launch }
            hint = m; store.playTap(); delay(2800); hint = null
        }
    }

    CardRoom(
        top = { m, wide -> SlimGoal(m, if (endless) "Endless" else "Level $level", (28 - now.left) / 28f, if (endless) listOf("score" to grouped(now.score), "cleared" to "${now.wins}") else listOf("score" to grouped(now.score), "cards left" to "${now.left}"), wide) },
        tools = { m, wide ->
            val undo: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.AutoMirrored.Rounded.Undo, "Undo", active = goBack > 0, ready = !busy && now.past.isNotEmpty()) { undo() } }
            val light: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.Lightbulb, "Hint", active = hint != null, ready = !busy) { help() } }
            val swap: @Composable (Modifier) -> Unit = { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !gathered) }
            if (endless) ToolGrid(m, wide, undo, light, { ToolTile(it, Icons.Rounded.Shuffle, "New deal", active = asked == "new", ready = !busy) { sure("new", "Tap again for a new deal") { deal(Tripeaks.new(level, true, Random.nextInt(1, 1_000_000), now.wins, now.total)) } } }, swap)
            else ToolGrid(m, wide, undo, light, { ToolTile(it, Icons.Rounded.Replay, "Start over", active = asked == "again", ready = !busy && now.past.isNotEmpty()) { sure("again", "Tap again to start this deal over") { quiet(); line = emptyList(); now = Tripeaks.restart(now); store.playCardRiffle() } } }, swap)
        }
    ) { wide ->
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val area = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat()); val density = LocalDensity.current; val here = remember(area, density, wide) { PeaksPlan(area, density, wide) }
            val art = rememberCardArt(here.cw, CardPrint.NARROW, CardBack.ROYAL); val large = rememberCardArt((here.cw * here.big).roundToInt(), CardPrint.BIG, CardBack.ROYAL)
            val shown = remember(motion) { arrayOfNulls<Any>(3) }; val focus = remember { FocusRequester() }
            SideEffect {
                plan = here; table = area
                if (shown[0] !== now || shown[1] !== here || shown[2] != gathered) {
                    val f = motion.next ?: Flight(); motion.next = null; val w = here.cw.toFloat()
                    if (gathered) motion.settle((now.peaks + now.stock + now.waste.filterNot { Tripeaks.isWild(it) }).distinct().mapIndexed { i, c -> Placed(c, here.stockAt, false, i, (i % 9) * .02f, size = here.big) }, w)
                    else if (shown[0] == null && saved == null) { val d = peaksDealing(now); var z = 0; for (c in (now.peaks + now.waste).sortedByDescending { d.wait(it) }) motion.put(c, here.stockAt, false, 30 + z++); for (c in now.stock) motion.put(c, here.stockAt, false, 0); motion.settle(here.places(now, d.wait, d.bend), w); scope.launch { store.playCardRiffle(); repeat(8) { delay(110); store.playCardSlide() } } }
                    else motion.settle(here.places(now, f.wait, f.bend), w, jump = shown[0] == null || shown[1] !== here)
                    shown[0] = now; shown[1] = here; shown[2] = gathered
                }
            }
            LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
            PeaksScene(here, now.gone)
            val nudge = hint == Tripeaks.WILD || !busy && now.stock.isEmpty() && now.wilds > 0 && (0..27).none { Tripeaks.allowed(now, it) }
            val glow = if (hint != null || nudge) rememberInfiniteTransition().animateFloat(.35f, 1f, infiniteRepeatable(tween(520, easing = LinearEasing), RepeatMode.Reverse)) else null
            fun wantsWild() { if (Tripeaks.allowed(now, Tripeaks.WILD)) play(Tripeaks.WILD) else { store.showToast(if (now.wilds == 0) "Take six cards in a row to earn a wild card." else "Any card fits now."); store.playTap() } }
            val off by rememberUpdatedState(busy)
            Box(
                Modifier.fillMaxSize().semantics { contentDescription = peaksWords(now) }.focusRequester(focus)
                    .onKeyEvent { e -> if (e.type != KeyEventType.KeyDown) false else when (e.key) { Key.Z, Key.Backspace -> { undo(); true }; Key.H -> { help(); true }; Key.Spacebar -> { if (!busy) { quiet(); play(Tripeaks.TURN) }; true }; Key.W -> { if (!busy) { quiet(); wantsWild() }; true }; else -> false } }.focusable()
                    .pointerInput(here) {
                        awaitEachGesture {
                            val down = awaitFirstDown(); if (off) return@awaitEachGesture; down.consume(); val at = down.position
                            val i = listOf(0f, 7.dp.toPx()).firstNotNullOfOrNull { grow -> (27 downTo 0).firstOrNull { now.gone shr it and 1 == 0 && Rect(here.peak(it), Size(here.cw.toFloat(), here.ch)).inflate(grow).contains(at) } }
                            when {
                                i != null -> { quiet(); if (Tripeaks.allowed(now, i)) play(i) else { if (Tripeaks.open(now, i)) {
                                    motion.shake(listOf(now.peaks[i]))
                                    if (level <= 2) store.showToast("Pick a card one higher or lower, or turn the pack.")
                                } else if (level <= 2) store.showToast("Clear the cards covering this one first.")
                                store.playTap() } }
                                here.box(here.stock).inflate(10.dp.toPx()).contains(at) -> { quiet(); if (now.stock.isNotEmpty()) play(Tripeaks.TURN) else store.playTap() }
                                here.box(here.wild).inflate(10.dp.toPx()).contains(at) -> { quiet(); wantsWild() }
                            }
                        }
                    }
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    val g = glow?.value ?: 0f; val slots = listOf(here.stock to (now.stock.isEmpty()), here.wild to (now.wilds == 0))
                    for ((c, empty) in slots) if (empty) { val b = here.box(c); drawSlot(b.topLeft, large) { m -> if (c == here.wild) drawWildStar(m, large.w * .30f, .45f) } }
                    if (hint == Tripeaks.TURN) drawCardGlow(large, here.box(here.stock).topLeft + packStep(now.stock.lastIndex.coerceAtLeast(0), large.w, 3), g)
                }
                CardLayer(motion, art, Modifier.fillMaxSize(), { c -> if (Tripeaks.isWild(c)) large.own("wild") { wildFace() } else (if (c in now.waste) large else art).face(c) }, large) { c, at ->
                    if (hint != null && hint!! >= 0 && now.peaks[hint!!] == c) drawCardGlow(art, at, glow!!.value)
                    if (nudge && c.id == SPARE + now.wilds - 1) drawCardGlow(large, here.box(here.wild).topLeft + here.wildSpot(now.wilds - 1) - here.wildAt, glow!!.value)
                }
                if (now.stock.isNotEmpty() && !gathered) Count("${now.stock.size}", here.box(here.stock), density)
                if (now.wilds > 1 && !gathered) Count("${now.wilds}", here.box(here.wild).translate(Offset(0f, 0f)), density)
            }
            StreakBar(now.streak, Modifier.align(if (wide) Alignment.BottomStart else Alignment.BottomCenter).padding(if (wide) 18.dp else 20.dp), wide)
            SparkLayer(sparks, Modifier.fillMaxSize())
            AnimatedVisibility(stuck, Modifier.align(Alignment.BottomCenter).padding(14.dp), enter = slideInVertically { it / 2 } + fadeIn(), exit = slideOutVertically { it / 2 } + fadeOut()) {
                Surface(Modifier.widthIn(max = 420.dp), shape = RoundedCornerShape(24.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 10.dp) {
                    Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("No card fits any more", fontWeight = FontWeight.Black, fontSize = 17.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { LookButton("Step back", Modifier.weight(1f), quiet = true, height = 48.dp) { undo() }; LookButton("Five more", Modifier.weight(1f), height = 48.dp) { quiet(); play(Tripeaks.EXTRA) } }
                    }
                }
            }
            Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
        }
    }
}

/** A small number on the corner of a pack. */
@Composable
private fun Count(text: String, box: Rect, d: Density) = with(d) {
    Surface(Modifier.offset((box.left - 6.dp.toPx()).toDp(), (box.top - 10.dp.toPx()).toDp()).height(24.dp).widthIn(min = 24.dp), shape = CircleShape, color = Look.Cream, contentColor = Look.Ink, shadowElevation = 4.dp) { Box(Modifier.padding(horizontal = 7.dp), contentAlignment = Alignment.Center) { Text(text, fontSize = 13.sp, lineHeight = 15.sp, fontWeight = FontWeight.Black) } }
}

/** Six stars: the cards taken in a row. The sixth earns a wild card. */
@Composable
private fun StreakBar(streak: Int, modifier: Modifier, wide: Boolean) {
    val lit = if (streak > 0 && streak % Tripeaks.EARN == 0) Tripeaks.EARN else streak % Tripeaks.EARN; val k by animateFloatAsState(lit.toFloat(), spring(dampingRatio = .6f, stiffness = 320f))
    Surface(modifier, shape = RoundedCornerShape(18.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 5.dp) {
        val stars: @Composable () -> Unit = { Canvas(Modifier.size(132.dp, 22.dp).semantics { contentDescription = "$streak in a row" }) { val r = size.height * .46f; for (i in 0 until Tripeaks.EARN) { val on = (k - i).coerceIn(0f, 1.3f); drawCookieStar(Offset(r + i * (size.width - 2 * r) / (Tripeaks.EARN - 1), size.height / 2), r * (.80f + .20f * on), 0f, on > .5f) } } }
        if (wide) Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) { Text(if (streak > 0) "$streak in a row" else "Six in a row: wild card", fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1); stars() }
        else Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { Text(if (streak > 0) "$streak in a row" else "Six in a row: wild card", fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1); stars() }
    }
}

private fun peaksDealing(s: TripeaksState): Flight {
    val order = HashMap<Card, Float>(); for (i in 0..27) order[s.peaks[i]] = (if (Tripeaks.Row[i] == 3) i - 18 + 18 else i) * .030f; order[s.waste.last()] = 28 * .030f + .05f
    return Flight(.05f) { order[it] ?: 0f }
}

private fun peaksWords(s: TripeaksState) = buildString {
    append("Three peaks. Open card: ${s.waste.last().let { if (Tripeaks.isWild(it)) "wild card" else it.words }}. ${s.left} cards left. Pack ${s.stock.size}. Wild cards ${s.wilds}. Free cards: ")
    append((0..27).filter { Tripeaks.open(s, it) }.joinToString { s.peaks[it].words })
}

// ==================== THE MOUNTAINS ====================

@Composable
private fun PeaksScene(p: PeaksPlan, gone: Int) {
    val dark = Look.dark; val flags = List(3) { i -> animateFloatAsState(if (gone shr i and 1 == 1) 1f else 0f, spring(dampingRatio = .55f, stiffness = 160f)) }
    Baize(BaizeColour.BLUE, Modifier.fillMaxSize(), mark = null)
    Spacer(Modifier.fillMaxSize().padding(BaizeRim).drawWithCache {
        val o = BaizeRim.toPx(); val round = 20.dp.toPx() - o * .55f; val edge = Path().apply { addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(round))) }; val tops = p.summits.map { it - Offset(o, o) }; val foot = p.foot - o
        val image = androidx.compose.ui.graphics.ImageBitmap(size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1))
        androidx.compose.ui.graphics.drawscope.CanvasDrawScope().draw(this, layoutDirection, androidx.compose.ui.graphics.Canvas(image), size) { clipPath(edge) { landscape(tops, foot, dark, p.ch) }; for (i in 0..6) drawPath(edge, Color.Black.copy(alpha = .08f - i * .011f), style = Stroke((2 + i * 2.4f) * 1.dp.toPx())) }
        onDrawBehind { drawImage(image); for (i in 0..2) flags[i].value.let { k -> if (k > .01f) flag(tops[i], p.ch * .42f, k, i) } }
    })
}

private fun DrawScope.flag(at: Offset, h: Float, k: Float, i: Int) {
    val top = at.y - h * k; drawLine(Color(0xFF5B3A25), Offset(at.x, at.y + h * .12f), Offset(at.x, top), h * .07f); val c = listOf(Color(0xFFE64545), Color(0xFFF2B632), Color(0xFF8A4FC0))[i]
    val f = Path().apply { moveTo(at.x, top); quadraticTo(at.x + h * .28f, top - h * .08f, at.x + h * .34f, top + h * .10f); quadraticTo(at.x + h * .50f, top + h * .24f, at.x + h * .66f, top + h * .16f); quadraticTo(at.x + h * .48f, top + h * .40f, at.x, top + h * .42f); close() }
    drawPath(f, Brush.horizontalGradient(listOf(lerp(c, Color.White, .25f), c, lerp(c, Color.Black, .18f)), at.x, at.x + h * .66f))
}

private val LeftEdge = listOf(0f to 0f, -.10f to .13f, -.21f to .22f, -.27f to .36f, -.44f to .50f, -.53f to .66f, -.76f to .80f, -1f to 1f)
private val RightEdge = listOf(0f to 0f, .12f to .10f, .18f to .24f, .36f to .38f, .45f to .55f, .66f to .67f, .80f to .86f, 1f to 1f)
private val Ridge = listOf(0f to 0f, .05f to .15f, -.05f to .30f, .08f to .46f, -.03f to .62f, .10f to .80f, .03f to 1f)
private val SnowFoot = listOf(.205f to .27f, .14f to .33f, .10f to .25f, .03f to .37f, -.03f to .28f, -.09f to .39f, -.14f to .29f, -.20f to .36f, -.235f to .29f)

/** One mountain with its light side on the left and snow on top. */
private fun DrawScope.mountain(top: Offset, half: Float, base: Float, night: Boolean, far: Float = 0f) {
    val high = base - top.y; fun at(p: Pair<Float, Float>) = Offset(top.x + p.first * half, top.y + p.second * high)
    fun shape(points: List<Pair<Float, Float>>) = Path().apply { points.forEachIndexed { i, p -> val q = at(p); if (i == 0) moveTo(q.x, q.y) else lineTo(q.x, q.y) }; close() }
    val haze = if (night) Color(0xFF24375C) else Color(0xFFBFE0EF); fun tint(c: Color) = lerp(c, haze, far)
    val lit = tint(if (night) Color(0xFF51658F) else Color(0xFF93A9C6)); val shade = tint(if (night) Color(0xFF32456C) else Color(0xFF647EA3)); val low = tint(if (night) Color(0xFF203352) else Color(0xFF6E93A0))
    drawPath(shape(LeftEdge + Ridge.reversed()), Brush.verticalGradient(listOf(lit, lerp(lit, low, .7f)), top.y, base)); drawPath(shape(RightEdge + Ridge.reversed()), Brush.verticalGradient(listOf(shade, lerp(shade, low, .7f)), top.y, base))
    // Folds in the rock.
    for ((a, b, c) in listOf(Triple(-.27f to .42f, -.20f to .58f, -.36f to .80f), Triple(-.12f to .50f, -.16f to .72f, -.05f to .92f), Triple(-.50f to .70f, -.44f to .84f, -.60f to .97f))) drawPath(shape(listOf(a, b, c, (b.first - .07f) to (b.second + .04f))), shade.copy(alpha = .55f))
    for ((a, b, c) in listOf(Triple(.22f to .40f, .30f to .58f, .24f to .78f), Triple(.45f to .62f, .52f to .78f, .46f to .95f))) drawPath(shape(listOf(a, b, c, (b.first - .06f) to (b.second + .02f))), lit.copy(alpha = .45f))
    val snow = tint(if (night) Color(0xFFD5E0F5) else Color.White); val blue = tint(if (night) Color(0xFF93A7D0) else Color(0xFFC3D8EC))
    drawPath(shape(listOf(0f to 0f, .12f to .10f, .18f to .24f) + SnowFoot + listOf(-.21f to .22f, -.10f to .13f)), snow)
    drawPath(shape(listOf(0f to 0f, .12f to .10f, .18f to .24f, .205f to .27f, .14f to .33f, .10f to .25f, .03f to .37f, -.02f to .30f, -.05f to .30f, .05f to .15f)), blue)
}

private fun DrawScope.pine(c: Offset, h: Float, color: Color) {
    drawRect(lerp(color, Color(0xFF3B2413), .6f), Offset(c.x - h * .035f, c.y - h * .12f), Size(h * .07f, h * .14f))
    for (i in 0..2) { val y = c.y - h * (.10f + i * .26f); val r = h * (.27f - i * .065f); drawPath(Path().apply { moveTo(c.x - r, y); quadraticTo(c.x, y + h * .05f, c.x + r, y); lineTo(c.x, y - h * .40f); close() }, lerp(color, Color.White, i * .05f)); drawPath(Path().apply { moveTo(c.x + r * .15f, y + h * .02f); lineTo(c.x + r, y); lineTo(c.x, y - h * .40f); close() }, Color.Black.copy(alpha = .12f)) }
}

/** Sky, three snowy peaks over [tops], a wood and a meadow from [foot] down. */
private fun DrawScope.landscape(tops: List<Offset>, foot: Float, night: Boolean, u: Float) {
    val w = size.width; val h = size.height; val r = Random(5)
    drawRect(Brush.verticalGradient(if (night) listOf(Color(0xFF0B1434), Color(0xFF233A6B), Color(0xFF4A5F93)) else listOf(Color(0xFF58AEE6), Color(0xFFA4D9F3), Color(0xFFEAF6F2)), 0f, foot))
    val sun = Offset(w * .86f, (tops[0].y * .45f).coerceAtLeast(u * .22f)); val sr = (u * .42f).coerceAtMost(w * .05f + u * .1f)
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf((if (night) Color(0xFFDCE6FF) else Color(0xFFFFF4C4)).copy(alpha = .75f), Color.Transparent), sun, sr * 3.4f), sr * 3.4f, sun); drawCircle(if (night) Color(0xFFF1F3FF) else Color(0xFFFFF2B0), sr, sun)
    if (night) { drawCircle(Color(0xFFCBD2EA), sr * .20f, sun + Offset(-sr * .3f, sr * .2f)); drawCircle(Color(0xFFCBD2EA), sr * .13f, sun + Offset(sr * .35f, -sr * .25f)); repeat(60) { drawCircle(Color.White.copy(alpha = .25f + r.nextFloat() * .65f), u * (.008f + r.nextFloat() * .014f), Offset(r.nextFloat() * w, r.nextFloat() * foot * .55f)) } }
    else for ((x, y, s) in listOf(Triple(.16f, .30f, 1f), Triple(.44f, .16f, .75f), Triple(.66f, .46f, .85f))) { val c = Offset(w * x, (tops[0].y * y * 1.1f).coerceAtLeast(u * .15f)); for ((dx, dy, q) in listOf(Triple(-.50f, .08f, .20f), Triple(-.18f, -.06f, .30f), Triple(.18f, -.02f, .25f), Triple(.48f, .09f, .17f))) drawCircle(Color.White.copy(alpha = .85f), u * q * s * .9f, c + Offset(dx * u * s, dy * u * s)); drawRoundRect(Color.White.copy(alpha = .85f), c + Offset(-.62f * u * s, .05f * u * s), Size(1.22f * u * s, .20f * u * s), CornerRadius(u * .1f * s)) }
    val base = foot + u * .10f; val gap = tops[1].x - tops[0].x
    for (x in listOf(-.02f, .33f, .68f, 1.02f)) mountain(Offset(w * x, tops[0].y + (base - tops[0].y) * .34f), gap * .62f, base, night, .62f)
    mountain(tops[0], gap * .70f, base, night); mountain(tops[2], gap * .70f, base, night); mountain(tops[1], gap * .74f, base, night)
    drawRect(Brush.verticalGradient(listOf(Color.Transparent, (if (night) Color(0xFF5E77A8) else Color.White).copy(alpha = if (night) .35f else .55f)), foot - u * 1.6f, foot), Offset(0f, foot - u * 1.6f), Size(w, u * 1.6f))
    val g1 = if (night) Color(0xFF1F4A43) else Color(0xFF7CC26A); val g2 = if (night) Color(0xFF0E2B2B) else Color(0xFF2F8A4C)
    val hill = Path().apply { moveTo(0f, foot - u * .12f); cubicTo(w * .25f, foot - u * .42f, w * .45f, foot + u * .10f, w * .62f, foot - u * .10f); cubicTo(w * .80f, foot - u * .30f, w * .92f, foot - u * .16f, w, foot - u * .28f); lineTo(w, h); lineTo(0f, h); close() }
    val wood = if (night) Color(0xFF17393A) else Color(0xFF3F8560); repeat((w / (u * .26f)).toInt()) { val x = it * u * .26f + r.nextFloat() * u * .1f; pine(Offset(x, foot + u * .04f), u * (.36f + r.nextFloat() * .26f), lerp(wood, if (night) Color(0xFF24506B) else Color(0xFF8CC3B4), r.nextFloat() * .35f)) }
    drawPath(hill, Brush.verticalGradient(listOf(g1, g2), foot - u * .4f, h)); val near = Path().apply { val y = foot + (h - foot) * .46f; moveTo(0f, y); cubicTo(w * .3f, y - u * .34f, w * .6f, y + u * .42f, w, y - u * .06f); lineTo(w, h); lineTo(0f, h); close() }; drawPath(near, Brush.verticalGradient(listOf(lerp(g1, g2, .35f), lerp(g2, Color.Black, .14f)), foot, h))
    repeat(70) { val x = r.nextFloat() * w; val y = foot + u * .15f + r.nextFloat() * (h - foot); val q = .5f + .8f * (y - foot) / (h - foot); if (it % 3 == 0) { val c = listOf(Color.White, Color(0xFFFFE27A), Color(0xFFF7A8C4))[r.nextInt(3)]; for (k in 0..4) { val a = k * 1.257f; drawCircle(c.copy(alpha = if (night) .4f else .95f), u * .022f * q, Offset(x + cos(a) * u * .03f * q, y + sin(a) * u * .03f * q)) }; drawCircle(Color(0xFFE9A22B), u * .016f * q, Offset(x, y)) } else for (k in -1..1) drawLine(lerp(g2, Color.Black, .22f).copy(alpha = .5f), Offset(x, y), Offset(x + k * u * .04f * q, y - u * .09f * q), u * .012f) }
    val tree = if (night) Color(0xFF14332F) else Color(0xFF2C7349); for ((x, y, s) in listOf(Triple(.035f, .34f, 1.15f), Triple(.10f, .42f, .85f), Triple(.965f, .30f, 1.25f), Triple(.90f, .40f, .8f))) pine(Offset(w * x, foot + (h - foot) * y), u * s, tree)
}

// ==================== THE WILD CARD ====================

private fun DrawScope.drawWildStar(c: Offset, r: Float, alpha: Float = 1f) {
    fun star(r: Float) = Path().apply { for (i in 0..9) { val a = -PI.toFloat() / 2 + i * PI.toFloat() / 5; val q = if (i % 2 == 0) r else r * .46f; val p = c + Offset(cos(a) * q, sin(a) * q); if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }; close() }
    if (alpha < 1f) { drawPath(star(r), Color.White.copy(alpha = alpha)); return }
    drawPath(star(r * 1.14f), Color(0xFF8A5310), style = Stroke(r * .16f, join = androidx.compose.ui.graphics.StrokeJoin.Round)); drawPath(star(r), Brush.verticalGradient(listOf(Color(0xFFFFF0A8), Color(0xFFFFC93C), Color(0xFFF09A1E)), c.y - r, c.y + r)); drawPath(star(r * .62f), Color.White.copy(alpha = .30f))
}
private fun DrawScope.wildFace() {
    val w = size.width; val h = size.height; drawPaper(); val m = w * .055f
    drawRoundRect(Brush.linearGradient(listOf(Color(0xFF7B4FC4), Color(0xFF44257F), Color(0xFF2B1559)), Offset.Zero, Offset(w, h)), Offset(m, m), Size(w - 2 * m, h - 2 * m), CornerRadius(w * .06f)); val c = Offset(w / 2, h / 2)
    for (i in 0..15) { val a = i * PI.toFloat() / 8; val b = a + .10f; drawPath(Path().apply { moveTo(c.x, c.y); lineTo(c.x + cos(a - .1f) * h * .36f, c.y + sin(a - .1f) * h * .36f); lineTo(c.x + cos(b) * h * .36f, c.y + sin(b) * h * .36f); close() }, Color.White.copy(alpha = .07f)) }
    drawRoundRect(Color(0xFFE8B84A), Offset(m * 1.7f, m * 1.7f), Size(w - 3.4f * m, h - 3.4f * m), CornerRadius(w * .045f), style = Stroke((w * .014f).coerceAtLeast(1f)))
    for ((i, p) in listOf(Offset(w * .22f, h * .16f), Offset(w * .78f, h * .16f), Offset(w * .78f, h * .84f), Offset(w * .22f, h * .84f)).withIndex()) { val col = if (i % 2 == 0) Color(0xFFF4EEFF) else Color(0xFFFF8E96); drawPip(i, p, w * .19f, col, turned = i > 1) }
    drawWildStar(c, w * .30f)
}

// ==================== HOW TO PLAY ====================

private fun ease(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
private fun between(a: Offset, b: Offset, k: Float) = a + (b - a) * k
private fun hump(k: Float) = sin(k * PI.toFloat())

internal val TripeaksGuide = listOf(
    GuidePage("One up or one down", "Take any free card that is one higher or one lower than yours. The colour does not matter.", 3.8f) { t, ink ->
        val a = artFor(size.width * .20f, ink); val y = size.height * .14f; val xs = List(3) { size.width * (.12f + .28f * it) }; val mine = Offset(size.width * .40f, size.height * .58f); drawCard(a, Cards.of("7S"), mine)
        listOf("8H" to 0, "2C" to 2, "9S" to 1).forEachIndexed { i, (n, x) -> val k = if (i == 1) 0f else ease(t, if (i == 0) .6f else 1.8f, if (i == 0) 1.2f else 2.4f); drawCard(a, Cards.of(n), between(Offset(xs[x], y), mine, k), 1f, hump(k), hump(k) * 6f) }
        val f = if (t < 1.5f) xs[0] else xs[1]; drawFinger(Offset(f + a.w * .5f, y + a.h * .6f), a.w * .85f, (1f - ease(t, .9f, 1.3f)) + ease(t, 1.5f, 1.7f) * (1f - ease(t, 2.1f, 2.5f)), pressed = t in .4f..1f || t in 1.6f..2.2f)
    },
    GuidePage("Clear all three peaks", "A card is free when nothing lies on it. King and ace go together too.", 3.6f) { t, ink ->
        val a = artFor(size.width * .20f, ink); val c = size.width / 2 - a.w / 2; val y = size.height * .16f; val mine = Offset(size.width * .72f, size.height * .58f); drawCard(a, Cards.of("KC"), mine)
        val free = ease(t, 1.8f, 2.2f); drawCard(a, Cards.of("5D"), Offset(c, y), free); listOf("AH" to -1, "2S" to 1).forEachIndexed { i, (n, q) -> val k = ease(t, .5f + i * .65f, 1.0f + i * .65f); drawCard(a, Cards.of(n), between(Offset(c + q * a.w * .54f, y + a.h * .52f), mine, k), 1f, hump(k)) }
    },
    GuidePage("Long runs score more", "Every card in a row is worth more than the last. Six in a row earn a wild card.", 3.4f) { t, ink ->
        val a = artFor(size.width * .21f, ink); val n = (t / .42f).toInt().coerceAtMost(6); for (i in 0..5) { val on = ease(t, i * .42f + .2f, i * .42f + .45f); drawCookieStar(Offset(size.width * (.15f + .14f * i), size.height * .22f), size.width * .052f * (.8f + .2f * on), 0f, on > .4f) }
        val at = Offset(size.width / 2 - a.w / 2, size.height * .42f); listOf("4H", "5S", "6D", "7C", "8H", "9S", "8D").take(n + 1).forEachIndexed { i, c -> val k = if (i == 0) 1f else ease(t, i * .42f - .1f, i * .42f + .22f); if (k > 0f) drawCard(a, Cards.of(c), at + Offset((1 - k) * a.w * 1.4f, -(1 - k) * a.h * .3f), 1f, hump(k), (i % 3 - 1) * 2.5f) }
        val k = ease(t, 2.7f, 3.0f); if (k > 0f) drawCard(a, null, at + Offset(a.w * 1.3f * k, 0f), 1f, hump(k) * .7f, 6f * k, picture = a.own("wild") { wildFace() })
    },
    GuidePage("Never stuck", "Tap the pack for a new card, or play a wild card: anything fits on it. Undo is free.", 3.2f) { t, ink ->
        val a = artFor(size.width * .22f, ink); val y = size.height * .32f; val deck = Offset(size.width * .12f, y); val mine = Offset(size.width * .39f, y); val wild = Offset(size.width * .66f, y)
        for (i in 0..3) drawCard(a, null, deck - Offset(0f, i * a.h * .012f), 0f); drawCard(a, Cards.of("JD"), mine); val k = ease(t, .6f, 1.1f); if (k > 0f) drawCard(a, Cards.of("4C"), between(deck, mine, k), k, hump(k) * .7f); val q = ease(t, 1.8f, 2.4f); drawSlot(wild, a); drawCard(a, null, between(wild, mine, q), 1f, hump(q), hump(q) * -6f, picture = a.own("wild") { wildFace() })
        val second = t > 1.45f; drawFinger((if (second) wild else deck) + Offset(a.w * .5f, a.h * .6f), a.w * .8f, if (second) 1f - ease(t, 2.1f, 2.5f) else 1f - ease(t, .9f, 1.3f), pressed = t in .4f..1f || t in 1.6f..2.2f)
    }
)

/** Three snowy peaks with a card before each. */
internal fun DrawScope.tripeaksCover(ink: TextMeasurer) {
    val w = size.width; val u = minOf(size.width, size.height); val c = center; val base = c.y + u * .40f; val gap = u * .30f
    clipRect { for (i in listOf(0, 2, 1)) mountain(Offset(c.x + (i - 1) * gap, c.y - u * (if (i == 1) .42f else .30f)), gap * (if (i == 1) 1.0f else .85f), base, false) }
    val a = artFor(u * .27f, ink); listOf("5S" to -1, "7C" to 1, "6H" to 0).forEach { (n, q) -> drawCard(a, Cards.of(n), Offset(c.x + q * a.w * 1.04f - a.w / 2, c.y + u * (if (q == 0) .06f else .0f)), 1f, .3f, q * 7f) }
}
