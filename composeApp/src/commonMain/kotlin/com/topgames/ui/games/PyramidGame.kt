package com.topgames.ui.games

import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.StrokeCap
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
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
import androidx.compose.ui.input.pointer.changedToUp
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

@Composable
internal fun PyramidGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { PyramidTable(game, state, store, endless) }
}

/** Sizes and places for one table. The pyramid stands in the sky over the dunes; the pack, the open card and the paired cards lie on the sand. */
private class PyramidPlan(size: Size, d: Density, val wide: Boolean) {
    val cw: Int; val ch: Float; val big: Float; val step: Float; val row: Float; val left: Float; val top: Float
    val stock: Offset; val waste: Offset; val out: Offset; val horizon: Float; val fan: Float
    init {
        with(d) {
            val edge = (10.dp + 8.dp).toPx(); val w = size.width - 2 * edge; val h = size.height - 2 * edge
            if (wide) {
                big = 1f; val c = minOf(h * .90f / (CARD_RATIO * 4f), w * .70f / 7.25f, 150.dp.toPx()); cw = c.toInt(); ch = cw * CARD_RATIO; step = cw * 1.07f; row = ch * .5f
                val pw = step * 6 + cw; val side = cw * 2.6f; val gap = (w - pw - side).coerceAtLeast(0f) * .45f
                left = edge + gap * .6f; top = edge + (h - ch * 4f) * .5f
                val x = left + pw + gap + side / 2; val y0 = top + ch * .50f
                stock = Offset(x - cw * .62f, y0); waste = Offset(x - cw * .62f, y0 + ch * 1.62f); out = Offset(x + cw * .70f, y0 + ch * .80f); fan = 0f
                horizon = top + ch * 2.6f
            } else {
                big = 1.42f; val c = minOf(w / 7f * .93f, h / (CARD_RATIO * (4.55f + big)), 104.dp.toPx()); cw = c.toInt(); ch = cw * CARD_RATIO; step = minOf(w / 7f, cw * 1.12f)
                // On a tall phone the rows open out a little, so the pyramid fills the sky instead of huddling at the top.
                row = ch * ((h * .80f / ch - 1.55f - big) / 6f).coerceIn(.5f, .6f); val ph = ch + row * 6
                val pw = step * 6 + cw; left = size.width / 2 - pw / 2
                val spare = h - ph - ch * (.55f + big) - 34.dp.toPx(); top = edge + spare * .30f + ch * .10f
                val y = top + ph + ch * .45f + spare * .40f + ch * big / 2; val gap = cw * big * 1.32f
                stock = Offset(size.width / 2 - gap, y); waste = Offset(size.width / 2 - gap * .08f, y); out = Offset(size.width / 2 + gap, y); fan = cw * big * .17f
                horizon = top + ph * .78f
            }
        }
    }
    fun spot(i: Int) = Offset((left + (Pyramid.Col[i] + (6 - Pyramid.Row[i]) / 2f) * step).roundToInt().toFloat(), (top + Pyramid.Row[i] * row).roundToInt().toFloat())
    private fun corner(c: Offset) = Offset((c.x - cw * big / 2f).roundToInt().toFloat(), (c.y - ch * big / 2f).roundToInt().toFloat())
    val stockAt = corner(stock); val wasteAt = corner(waste); val outAt = corner(out)
    /** Where waste card number [i] (from the bottom) of [n] lies: the last three fan out. */
    fun wasteSpot(i: Int, n: Int) = wasteAt + Offset(fan * (i - (n - 3).coerceAtLeast(0)).coerceAtLeast(0), if (fan == 0f) cw * .14f * (i - (n - 3).coerceAtLeast(0)).coerceAtLeast(0) else 0f)
    fun box(c: Offset) = Rect(c.x - cw * big / 2, c.y - ch * big / 2, c.x + cw * big / 2, c.y + ch * big / 2)
    /** The apex of the card pyramid, for the sun behind it. */
    val apex get() = spot(0) + Offset(cw / 2f, ch * .45f)

    fun places(s: PyramidState, sel: Int?, wait: (Card) -> Float, bend: Float): List<Placed> = buildList {
        val lift = ch * .07f
        for (i in 0..27) if (s.gone shr i and 1 == 0) { val c = s.pyramid[i]; add(Placed(c, spot(i) - Offset(0f, if (sel == i) lift else 0f), true, 100 + i + if (sel == i) 400 else 0, wait(c), bend, dim = !Pyramid.free(s, i))) }
        val stock = s.stock; for (k in stock.indices.reversed()) { val c = stock[k]; val i = stock.size - 1 - k; add(Placed(c, stockAt + packStep(i, (cw * big).toInt(), 4), false, i, wait(c), bend, size = big)) }
        val n = s.at; for (i in 0 until n) { val c = s.talon[i]; add(Placed(c, wasteSpot(i, n) - Offset(0f, if (sel == Pyramid.WASTE && i == n - 1) lift * big else 0f), true, 200 + i, wait(c), bend, size = big)) }
        val o = s.out; for (i in o.indices) { val c = o[i]; val near = i >= o.size - 8; add(Placed(c, outAt, true, 300 + i, wait(c), bend, tilt = if (near) ((c.id * 37) % 9 - 4) * 1.1f else 0f, size = big)) }
    }
}

@Composable
private fun PyramidTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<PyramidState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.pyramid.size == 28 && it.talon.size + it.out.size == 24 + it.gone.countOneBits() }
    var now by remember(session) { mutableStateOf(saved ?: Pyramid.new(level, endless, if (state.dailyModeActive) currentEpochDay().toInt() else if (endless) Random.nextInt(1, 1_000_000) else level)) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val motion = remember(session) { CardMotion() }; val sparks = remember(session) { Sparks() }
    var sel by remember(session) { mutableStateOf<Int?>(null) }; var hint by remember(session) { mutableStateOf<PyramidMove?>(null) }; var thinking by remember(session) { mutableStateOf<Job?>(null) }
    var goBack by remember(session) { mutableStateOf(0) }; var line by remember(session) { mutableStateOf<List<PyramidMove>>(emptyList()) }
    var gathered by remember(session) { mutableStateOf(false) }; var asked by remember(session) { mutableStateOf("") }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var plan by remember(session) { mutableStateOf<PyramidPlan?>(null) }; var table by remember(session) { mutableStateOf(Size.Zero) }
    val won = Pyramid.won(now); val busy = gathered || won || finished; val stuck = Pyramid.stuck(now) && !busy
    LaunchedEffect(motion) { motion.landed = { store.playCardSnap() } }

    fun quiet() { thinking?.cancel(); hint = null; goBack = 0; asked = "" }
    fun play(m: PyramidMove) {
        if (!Pyramid.allowed(now, m)) return
        val p = plan ?: return; line = if (line.firstOrNull() == m) line.drop(1) else emptyList(); sel = null
        val before = now; val next = Pyramid.play(now, m)
        if (m == Pyramid.Turn) {
            if (before.at >= before.talon.size) { store.playCardRiffle(); var i = 0; val order = before.waste.reversed().associateWith { i++ * .018f }; motion.next = Flight(.03f) { order[it] ?: 0f } }
            else { store.playCardSlide(); motion.next = Flight(-.06f) }
        } else {
            val first = Pyramid.card(before, m.a)!!; val at = (if (m.a == Pyramid.WASTE) p.box(p.waste).center else p.spot(m.a) + Offset(p.cw / 2f, p.ch / 2f))
            val n = next.streak; motion.next = Flight(.08f) { c -> if (c == first) 0f else .05f }
            sparks.say(if (m.b == Pyramid.NONE) "King!" else "+${Pyramid.worth(n)}", at, Color(0xFFFFF0B8)); sparks.burst(at, Color(0xFFFFE08A), p.cw * .55f, 7, .8f)
            if (m.b in 0..27) { val q = p.spot(m.b) + Offset(p.cw / 2f, p.ch / 2f); sparks.burst(q, Color(0xFFFFE08A), p.cw * .45f, 5, .7f) }
            store.playCardSlide(); store.playClip("marimba_win_note.wav", (n - 1).coerceAtMost(14), .26f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            if (m.a == 0 || m.b == 0) sparks.burst(p.apex, Color.White, p.cw * .9f, 16, 1f)
        }
        now = next
    }
    fun deal(next: PyramidState) {
        quiet(); line = emptyList(); sel = null; scope.launch {
            gathered = true; store.playCardRiffle(); tablePause(560); now = next; motion.next = pyramidDealing(next); gathered = false; launch { repeat(9) { tablePause(if (it == 0) 60 else 100); store.playCardSlide() } }
        }
    }
    LaunchedEffect(session, won) {
        if (!won) return@LaunchedEffect
        quiet(); sel = null; tablePause(650); val p = plan
        if (p != null) { sparks.burst(p.apex, Color(0xFFFFE08A), p.cw * 1.1f, 22, 1.2f); sparks.say("+${500 + 100 * now.passes}", p.apex, big = true) }
        haptic.performHapticFeedback(HapticFeedbackType.LongPress); store.playEffect(FoleyEffect.SUGAR_WIN)
        motion.cascade(now.out.takeLast(12).reversed() + now.talon, table, now.deal); launch { repeat(7) { store.playCardSlide(); tablePause(160) } }
        if (endless) {
            val wins = now.wins + 1; val total = now.total + now.score; store.updateVaultBestScore(game, total); cheer = if (wins == 1) "Pyramid cleared!" else "$wins pyramids cleared!"; tablePause(2300); cheer = null
            deal(Pyramid.new(level, true, Random.nextInt(1, 1_000_000), wins, total))
        } else { tablePause(1500); finished = true; store.recordVaultWin(game, now.score, "Level $level done!", Pyramid.stars(now)) }
    }
    fun sure(what: String, words: String, act: () -> Unit) { if (now.past.isEmpty() || asked == what) act() else { asked = what; store.showToast(words); scope.launch { tablePause(3200); if (asked == what) asked = "" } } }
    fun undo() { if (busy || now.past.isEmpty()) return; val left = goBack - 1; quiet(); line = emptyList(); sel = null; goBack = left.coerceAtLeast(0); now = Pyramid.undo(now); store.playCardSlide() }
    fun again() { quiet(); line = emptyList(); sel = null; now = Pyramid.restart(now); store.playCardRiffle() }
    fun help() {
        if (busy || thinking?.isActive == true) return
        quiet(); sel = null; thinking = scope.launch {
            val h = if (line.isNotEmpty()) PyramidHelp(line) else withContext(Dispatchers.Default) { PyramidHints.help(now) }
            now = now.copy(hints = now.hints + 1); line = h.line; val m = h.line.firstOrNull()
            if (m == null) { goBack = h.back; store.showToast(if (h.back > 0) "No way to the top from here. Go back ${h.back} ${if (h.back == 1) "step" else "steps"}." else "Start this deal again."); return@launch }
            hint = m; store.playTap(); tablePause(2800); hint = null
        }
    }
    /** A touch on a free card: kings go at once, a second card that makes 13 pairs up, anything else is picked. */
    fun touch(p: Int) {
        val c = Pyramid.card(now, p) ?: return
        if (c.rank == 13) { play(PyramidMove(p)); return }
        val s = sel
        if (s != null && s != p && Pyramid.allowed(now, PyramidMove(s, p))) { play(PyramidMove(s, p)); return }
        sel = if (s == p) null else p; store.playCardSnap()
    }

    CardRoom(
        top = { m, wide -> SlimGoal(m, if (endless) "Endless · pyramid ${now.wins + 1}" else "Level $level · ${pyramidRoundsWords(now.rounds)}", (28 - now.left) / 28f, if (endless) listOf("score" to grouped(now.total + now.score), "cleared" to "${now.wins}") else listOf("score" to grouped(now.score), "cards left" to "${now.left}"), wide) },
        tools = { m, wide ->
            val undo: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.AutoMirrored.Rounded.Undo, "Undo", active = goBack > 0, ready = !busy && now.past.isNotEmpty()) { undo() } }
            val light: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.Lightbulb, "Hint", active = hint != null, ready = !busy) { help() } }
            val swap: @Composable (Modifier) -> Unit = { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !gathered) }
            if (endless) ToolGrid(m, wide, undo, light, { ToolTile(it, Icons.Rounded.Shuffle, "New deal", active = asked == "new", ready = !busy) { sure("new", "Tap again for a new deal") { deal(Pyramid.new(level, true, Random.nextInt(1, 1_000_000), now.wins, now.total)) } } }, swap)
            else ToolGrid(m, wide, undo, light, { ToolTile(it, Icons.Rounded.Replay, "Start over", active = asked == "again", ready = !busy && now.past.isNotEmpty()) { sure("again", "Tap again to start this deal over") { again() } } }, swap)
        }
    ) { wide ->
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val area = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat()); val density = LocalDensity.current; val here = remember(area, density, wide) { PyramidPlan(area, density, wide) }
            val art = rememberCardArt(here.cw, CardPrint.BIG, CardBack.NIGHT); val large = rememberCardArt((here.cw * here.big).roundToInt(), CardPrint.BIG, CardBack.NIGHT)
            val shown = remember(motion) { arrayOfNulls<Any>(4) }; val focus = remember { FocusRequester() }
            SideEffect {
                plan = here; table = area
                if (shown[0] !== now || shown[1] !== here || shown[2] != gathered || shown[3] != sel) {
                    val f = motion.next ?: Flight(); motion.next = null; val w = here.cw.toFloat()
                    if (gathered) motion.settle((now.pyramid + now.talon + now.out).distinct().mapIndexed { i, c -> Placed(c, here.stockAt, false, i, (i % 9) * .02f, size = here.big) }, w)
                    else if (shown[0] == null && saved == null) {
                        val d = pyramidDealing(now); var z = 0
                        for (c in now.pyramid.sortedByDescending { d.wait(it) }) motion.put(c, here.stockAt, false, 30 + z++); for (c in now.talon) motion.put(c, here.stockAt, false, 0)
                        motion.settle(here.places(now, sel, d.wait, d.bend), w); scope.launch { store.playCardRiffle(); repeat(9) { tablePause(100); store.playCardSlide() } }
                    } else motion.settle(here.places(now, sel, f.wait, f.bend), w, jump = shown[0] == null || shown[1] !== here)
                    shown[0] = now; shown[1] = here; shown[2] = gathered; shown[3] = sel
                }
            }
            LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
            PyramidScene(here)
            val glow = if (hint != null || sel != null) rememberInfiniteTransition().animateFloat(.35f, 1f, infiniteRepeatable(tween(520, easing = LinearEasing), RepeatMode.Reverse)) else null
            val off by rememberUpdatedState(busy)
            Box(
                Modifier.fillMaxSize().semantics { contentDescription = pyramidWords(now) }.focusRequester(focus)
                    .onKeyEvent { e -> if (e.type != KeyEventType.KeyDown) false else when (e.key) { Key.Z, Key.Backspace -> { undo(); true }; Key.H -> { help(); true }; Key.Spacebar -> { if (!busy) { quiet(); sel = null; if (Pyramid.canTurn(now)) play(Pyramid.Turn) }; true }; else -> false } }.focusable()
                    .pointerInput(here) {
                        awaitEachGesture {
                            val down = awaitFirstDown(); if (off) return@awaitEachGesture; down.consume(); val at = down.position; val s0 = now
                            fun pyramidAt(q: Offset, grow: Float) = (27 downTo 0).firstOrNull { s0.gone shr it and 1 == 0 && Rect(here.spot(it), Size(here.cw.toFloat(), here.ch)).inflate(grow).contains(q) }
                            fun wasteAt(q: Offset, grow: Float) = s0.at > 0 && Rect(here.wasteSpot(s0.at - 1, s0.at), Size(here.cw * here.big, here.ch * here.big)).inflate(grow).contains(q)
                            val place = listOf(0f, 8.dp.toPx()).firstNotNullOfOrNull { g -> pyramidAt(at, g) ?: if (wasteAt(at, g)) Pyramid.WASTE else null }
                            quiet()
                            if (place == null) {
                                if (here.box(here.stock).inflate(10.dp.toPx()).contains(at)) { sel = null; if (Pyramid.canTurn(now)) play(Pyramid.Turn) else store.playTap() }
                                else if (sel != null) sel = null
                                return@awaitEachGesture
                            }
                            val card = Pyramid.card(s0, place)
                            if (card == null) { motion.shake(listOf(s0.pyramid[place])); store.playTap(); return@awaitEachGesture }
                            // Dragging a card onto its partner pairs them too.
                            val home = motion.at(card) ?: at; var moved = false; var target: Int? = null
                            motion.grab(listOf(card))
                            while (true) {
                                val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break; ch.consume()
                                if (!moved && (ch.position - at).getDistance() > 8.dp.toPx()) moved = true
                                if (moved) {
                                    val to = home + (ch.position - at); motion.follow(listOf(card), to, Offset.Zero); val mid = to + Offset(here.cw / 2f, here.ch * .4f)
                                    target = (Pyramid.open(s0) - place).filter { Pyramid.allowed(s0, PyramidMove(place, it)) }.minByOrNull { q -> ((if (q == Pyramid.WASTE) here.box(here.waste).center else here.spot(q) + Offset(here.cw / 2f, here.ch / 2f)) - mid).getDistance() }
                                        ?.takeIf { q -> ((if (q == Pyramid.WASTE) here.box(here.waste).center else here.spot(q) + Offset(here.cw / 2f, here.ch / 2f)) - mid).getDistance() < here.cw * 1.0f }
                                }
                                if (ch.changedToUp() || !ch.pressed) break
                            }
                            motion.release(listOf(card))
                            val t = target
                            if (moved && t != null) play(PyramidMove(place, t)) else if (!moved) touch(place) else store.playCardSlide()
                        }
                    }
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    val g = glow?.value ?: 0f
                    if (now.stock.isEmpty() && !gathered) drawSlot(here.stockAt, large) { m -> if (now.passes > 0 && now.at > 0) drawRecycle(m, large.w * .22f, Color.White.copy(alpha = .75f)) else drawCircle(Color.White.copy(alpha = .35f), large.w * .12f, m, style = Stroke(large.w * .03f)) }
                    if (now.at == 0 && !gathered) drawSlot(here.wasteAt, large)
                    if (now.out.isEmpty() && !gathered) drawSlot(here.outAt, large) { m -> pyramidThirteen(m, large.w * .30f, Color.White.copy(alpha = .55f)) }
                    if (hint == Pyramid.Turn) drawCardGlow(large, here.stockAt + packStep(now.stock.lastIndex.coerceAtLeast(0), large.w, 4), g)
                }
                CardLayer(motion, art, Modifier.fillMaxSize(), big = large) { c, at ->
                    val g = glow?.value ?: 0f; val h = hint
                    val lit = sel?.let { Pyramid.card(now, it) == c } == true || h != null && h != Pyramid.Turn && listOf(h.a, h.b).any { it != Pyramid.NONE && Pyramid.card(now, it) == c }
                    if (lit) { val inWaste = now.at > 0 && c == now.waste.last(); drawCardGlow(if (inWaste) large else art, at, if (sel != null && h == null) .55f + .45f * g else g, if (sel != null && h == null) Color.White else Color(0xFFFFE27A)) }
                }
                if (!gathered) {
                    if (now.stock.isNotEmpty()) PyramidCount("${now.stock.size}", here.box(here.stock), density)
                    PyramidPasses(now, here, density)
                }
            }
            SparkLayer(sparks, Modifier.fillMaxSize())
            AnimatedVisibility(stuck, Modifier.align(Alignment.BottomCenter).padding(14.dp), enter = slideInVertically { it / 2 } + fadeIn(), exit = slideOutVertically { it / 2 } + fadeOut()) {
                Surface(Modifier.widthIn(max = 420.dp), shape = RoundedCornerShape(24.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 10.dp) {
                    Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("No pairs left", fontWeight = FontWeight.Black, fontSize = 17.sp)
                        Text("Step back and pair differently, or ask for a hint.", fontSize = 14.sp, lineHeight = 18.sp, color = Look.InkSoft)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            LookButton("Step back", Modifier.weight(1f), quiet = true, height = 48.dp) { undo() }
                            if (endless) LookButton("New deal", Modifier.weight(1f), height = 48.dp) { deal(Pyramid.new(level, true, Random.nextInt(1, 1_000_000), now.wins, now.total)) }
                            else LookButton("Start over", Modifier.weight(1f), height = 48.dp) { again() }
                        }
                    }
                }
            }
            Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
        }
    }
}

private fun pyramidRoundsWords(n: Int) = when (n) { 1 -> "one pass"; 2 -> "two passes"; else -> "three passes" }

/** A small number on the corner of the pack. */
@Composable
private fun PyramidCount(text: String, box: Rect, d: Density) = with(d) {
    Surface(Modifier.offset((box.left - 6.dp.toPx()).toDp(), (box.top - 10.dp.toPx()).toDp()).height(24.dp).widthIn(min = 24.dp), shape = CircleShape, color = Look.Cream, contentColor = Look.Ink, shadowElevation = 4.dp) { Box(Modifier.padding(horizontal = 7.dp), contentAlignment = Alignment.Center) { Text(text, fontSize = 13.sp, lineHeight = 15.sp, fontWeight = FontWeight.Black) } }
}

/** How many times the pack may still be gone through: one dot for each pass, the used ones hollow. */
@Composable
private fun PyramidPasses(s: PyramidState, p: PyramidPlan, d: Density) = with(d) {
    val b = p.box(p.stock); val w = 26.dp * s.rounds + 14.dp
    Surface(Modifier.offset((b.center.x).toDp() - w / 2, (b.bottom + 6.dp.toPx()).toDp()).width(w).height(22.dp).semantics { contentDescription = "${s.passes + 1} of ${s.rounds} passes left" }, shape = CircleShape, color = Look.Cream, contentColor = Look.Ink, shadowElevation = 4.dp) {
        Canvas(Modifier.fillMaxSize()) {
            val r = 6.dp.toPx(); val used = s.rounds - 1 - s.passes
            for (i in 0 until s.rounds) { val c = Offset(size.width / 2 + (i - (s.rounds - 1) / 2f) * 26.dp.toPx(), size.height / 2); if (i < used) drawCircle(Look.InkSoft, r, c, style = Stroke(1.6.dp.toPx())) else { drawCircle(Color(0xFFE0A030), r, c); drawCircle(Color(0xFFFFE7A3), r * .45f, c - Offset(r * .25f, r * .25f)) } }
        }
    }
}

private fun pyramidDealing(s: PyramidState): Flight { val order = HashMap<Card, Float>(); for (i in 0..27) order[s.pyramid[i]] = i * .032f; return Flight(.05f) { order[it] ?: 0f } }

private fun pyramidWords(s: PyramidState) = buildString {
    append("Pyramid. ${s.left} cards left. "); s.waste.lastOrNull()?.let { append("Open card ${it.words}. ") }; append("Pack ${s.stock.size}. Free cards: ")
    append((0..27).filter { Pyramid.free(s, it) }.joinToString { s.pyramid[it].words })
}

/** "13" printed like an old coin. */
private fun DrawScope.pyramidThirteen(c: Offset, r: Float, color: Color) {
    drawCircle(color, r, c, style = Stroke(r * .10f)); drawCircle(color.copy(alpha = color.alpha * .5f), r * .80f, c, style = Stroke(r * .05f))
    val p = Path().apply { moveTo(c.x - r * .52f, c.y + r * .38f); lineTo(c.x, c.y - r * .48f); lineTo(c.x + r * .52f, c.y + r * .38f); close() }; drawPath(p, color, style = Stroke(r * .09f))
    drawLine(color, Offset(c.x - r * .26f, c.y - r * .03f), Offset(c.x + r * .26f, c.y - r * .03f), r * .06f)
}

// ==================== THE DESERT ====================

@Composable
private fun PyramidScene(p: PyramidPlan) {
    val dark = Look.dark
    Felt(FeltLook.DUNE, Modifier.fillMaxSize())
    Spacer(Modifier.fillMaxSize().padding(10.dp).drawWithCache {
        val o = 10.dp.toPx(); val round = 22.dp.toPx() - o * .55f; val edge = Path().apply { addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(round))) }
        val image = ImageBitmap(size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1))
        CanvasDrawScope().draw(this, layoutDirection, androidx.compose.ui.graphics.Canvas(image), size) {
            clipPath(edge) { pyramidDesert(p.apex - Offset(o, o), p.horizon - o, dark, p.ch, p.wide) }
            for (i in 0..6) drawPath(edge, Color.Black.copy(alpha = .08f - i * .011f), style = Stroke((2 + i * 2.4f) * 1.dp.toPx()))
        }
        onDrawBehind { drawImage(image) }
    })
    // Over the painted desert, what moves: the sun's rays turn slowly and thin wisps of cloud drift by.
    val drift = rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(90_000, easing = LinearEasing)))
    Spacer(Modifier.fillMaxSize().padding(10.dp).drawWithCache {
        val o = 10.dp.toPx(); val round = 22.dp.toPx() - o * .55f; val edge = Path().apply { addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(round))) }
        val apex = p.apex - Offset(o, o); val horizon = p.horizon - o; val u = p.ch; val sr = u * (if (p.wide) .55f else .62f)
        onDrawBehind {
            val t = drift.value; val w = size.width
            clipPath(edge) {
                val ray = (if (dark) Color.White else Color(0xFFFFF4C8)).copy(alpha = if (dark) .05f else .09f)
                rotate(t * 360f * 3, apex) { for (i in 0 until 12) { val a = i * PI.toFloat() / 6; val d = Offset(cos(a), sin(a)); drawLine(ray, apex + d * (sr * 1.3f), apex + d * (sr * (2.6f + .5f * sin(t * 40f + i))), sr * .22f, StrokeCap.Round) } }
                val wisp = Color.White.copy(alpha = if (dark) .06f else .42f)
                for ((k, y, s) in listOf(Triple(.15f, .20f, 1f), Triple(.62f, .40f, .7f))) {
                    val len = u * 2.4f * s; val x = ((t * 3 + k) % 1f) * (w + len * 2) - len; val cy = (horizon * y).coerceAtLeast(u * .3f)
                    drawOval(wisp, Offset(x, cy), Size(len, u * .16f * s)); drawOval(wisp, Offset(x + len * .22f, cy - u * .07f * s), Size(len * .55f, u * .14f * s))
                }
            }
        }
    })
}

/** A stone pyramid with its lit side on the left, courses of blocks and a gold cap. */
private fun DrawScope.pyramidStone(top: Offset, half: Float, base: Float, night: Boolean, far: Float = 0f) {
    val haze = if (night) Color(0xFF3A3C6E) else Color(0xFFF3D9B0); fun tint(c: Color) = lerp(c, haze, far)
    val lit = tint(if (night) Color(0xFF8A7FA8) else Color(0xFFE8B66E)); val shade = tint(if (night) Color(0xFF4A4472) else Color(0xFFB57A3E))
    val split = top.x + half * .18f
    drawPath(Path().apply { moveTo(top.x, top.y); lineTo(top.x - half, base); lineTo(split, base); close() }, Brush.verticalGradient(listOf(lerp(lit, Color.White, .10f), lit), top.y, base))
    drawPath(Path().apply { moveTo(top.x, top.y); lineTo(split, base); lineTo(top.x + half, base); close() }, Brush.verticalGradient(listOf(shade, lerp(shade, Color.Black, .12f)), top.y, base))
    val rows = ((base - top.y) / (half * .085f)).toInt().coerceIn(6, 26)
    for (i in 1 until rows) { val y = top.y + (base - top.y) * i / rows; val k = (y - top.y) / (base - top.y); drawLine(Color.Black.copy(alpha = .10f * (1f - far)), Offset(top.x - half * k, y), Offset(top.x + half * k, y), (half * .010f).coerceAtLeast(1f)) }
    val cap = (base - top.y) * .09f; drawPath(Path().apply { moveTo(top.x, top.y); lineTo(top.x - half * cap / (base - top.y), top.y + cap); lineTo(top.x + half * cap / (base - top.y), top.y + cap); close() }, tint(if (night) Color(0xFFD9C27A) else Color(0xFFFFE08A)))
}

private fun DrawScope.pyramidPalm(foot: Offset, h: Float, color: Color, lean: Float) {
    val top = foot + Offset(h * lean, -h)
    drawPath(Path().apply { moveTo(foot.x - h * .035f, foot.y); quadraticTo(foot.x + h * lean * .2f, foot.y - h * .5f, top.x - h * .015f, top.y); lineTo(top.x + h * .015f, top.y); quadraticTo(foot.x + h * lean * .2f + h * .03f, foot.y - h * .5f, foot.x + h * .035f, foot.y); close() }, lerp(color, Color(0xFF6A4424), .55f))
    for (i in 0..6) { val a = (-170f + i * 32f) * PI.toFloat() / 180f; val end = top + Offset(cos(a) * h * .48f, sin(a) * h * .30f + h * .16f); val mid = top + Offset(cos(a) * h * .26f, sin(a) * h * .26f - h * .04f)
        drawPath(Path().apply { moveTo(top.x, top.y); quadraticTo(mid.x, mid.y - h * .05f, end.x, end.y); quadraticTo(mid.x, mid.y + h * .03f, top.x, top.y + h * .02f); close() }, lerp(color, Color.White, (i % 3) * .06f)) }
}

/** Sky, sun or moon, stone pyramids on the horizon, an oasis and dunes in front. */
private fun DrawScope.pyramidDesert(apex: Offset, horizon: Float, night: Boolean, u: Float, wide: Boolean) {
    val w = size.width; val h = size.height; val r = Random(9)
    drawRect(Brush.verticalGradient(if (night) listOf(Color(0xFF0D1433), Color(0xFF2A2F66), Color(0xFF6A5A8E)) else listOf(Color(0xFF5DB6EC), Color(0xFFA9DCF2), Color(0xFFFCE3B6)), 0f, horizon))
    // The sun stands behind the top of the card pyramid.
    val sr = u * (if (wide) .55f else .62f)
    drawCircle(SafeBrush.radialGradient(listOf((if (night) Color(0xFFE6ECFF) else Color(0xFFFFF1C2)).copy(alpha = .70f), Color.Transparent), apex, sr * 3.6f), sr * 3.6f, apex)
    for (i in 0 until 16) { val a = i * PI.toFloat() / 8; drawLine((if (night) Color.White else Color(0xFFFFF4C8)).copy(alpha = .16f), apex + Offset(cos(a), sin(a)) * sr * 1.25f, apex + Offset(cos(a), sin(a)) * sr * 2.6f, sr * .10f) }
    drawCircle(if (night) Color(0xFFF1F3FF) else Color(0xFFFFE89A), sr, apex)
    if (night) { drawCircle(Color(0xFFCBD2EA), sr * .18f, apex + Offset(-sr * .32f, sr * .22f)); drawCircle(Color(0xFFCBD2EA), sr * .12f, apex + Offset(sr * .36f, -sr * .26f)); repeat(70) { drawCircle(Color.White.copy(alpha = .25f + r.nextFloat() * .65f), u * (.008f + r.nextFloat() * .016f), Offset(r.nextFloat() * w, r.nextFloat() * horizon * .85f)) } }
    else for ((x, y, s) in listOf(Triple(.12f, .07f, .8f), Triple(.84f, .13f, 1f))) { val c = Offset(w * x, (horizon * y).coerceAtLeast(u * .25f)); for ((dx, dy, q) in listOf(Triple(-.5f, .06f, .18f), Triple(-.16f, -.06f, .27f), Triple(.2f, -.01f, .22f), Triple(.5f, .08f, .15f))) drawCircle(Color.White.copy(alpha = .8f), u * q * s, c + Offset(dx * u * s, dy * u * s)); drawRoundRect(Color.White.copy(alpha = .8f), c + Offset(-.62f * u * s, .05f * u * s), Size(1.2f * u * s, .18f * u * s), CornerRadius(u * .09f * s)) }
    // Stone pyramids far away, two on each side of the cards.
    val base = horizon + u * .06f
    pyramidStone(Offset(w * .10f, horizon - u * .95f), u * 1.05f, base, night, .45f)
    pyramidStone(Offset(w * .90f, horizon - u * 1.25f), u * 1.35f, base, night, .30f)
    pyramidStone(Offset(w * .74f, horizon - u * .70f), u * .75f, base, night, .55f)
    pyramidStone(Offset(w * .26f, horizon - u * .55f), u * .60f, base, night, .60f)
    // An oasis on the left.
    val palm = if (night) Color(0xFF1E3B3E) else Color(0xFF3E8A4A)
    drawOval(if (night) Color(0xFF3B4A86) else Color(0xFF63B8D8), Offset(w * .02f, horizon - u * .02f), Size(u * 1.1f, u * .14f))
    for ((x, s, l) in listOf(Triple(.05f, .9f, -.12f), Triple(.12f, 1.1f, .10f), Triple(.17f, .7f, .18f))) pyramidPalm(Offset(w * x, horizon + u * .02f), u * s, palm, l)
    // Dunes in three layers, the near ones warmer and darker.
    val sand = if (night) listOf(Color(0xFF7A6A9A), Color(0xFF5A4A7A), Color(0xFF3E3160), Color(0xFF2A2046)) else listOf(Color(0xFFF7D9A0), Color(0xFFEDBF77), Color(0xFFDDA05A), Color(0xFFC4813F))
    val layers = listOf(horizon, horizon + (h - horizon) * .22f, horizon + (h - horizon) * .52f)
    for ((i, y) in layers.withIndex()) {
        val p = Path().apply { moveTo(0f, y + u * .10f); val n = 3 + i; for (k in 0 until n) { val x0 = w * k / n; val x1 = w * (k + 1) / n; quadraticTo((x0 + x1) / 2, y - u * (.18f + .10f * ((k + i) % 2)), x1, y + u * (.06f * ((k + i * 2) % 3))) }; lineTo(w, h); lineTo(0f, h); close() }
        drawPath(p, Brush.verticalGradient(listOf(sand[i], sand[i + 1]), y - u * .2f, h))
        // Wind ripples on each dune.
        repeat(10 + i * 6) { val x = r.nextFloat() * w; val yy = y + u * .12f + r.nextFloat() * (h - y) * .35f; val len = u * (.25f + r.nextFloat() * .45f); drawPath(Path().apply { moveTo(x - len / 2, yy); quadraticTo(x, yy - u * .05f, x + len / 2, yy) }, Color.White.copy(alpha = if (night) .07f else .22f), style = Stroke(u * .012f)) }
    }
    drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = if (night) .25f else .08f)), h * .7f, h), Offset(0f, h * .7f), Size(w, h * .3f))
}

// ==================== HOW TO PLAY ====================

private fun pyramidEase(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
private fun pyramidBetween(a: Offset, b: Offset, k: Float) = a + (b - a) * k
private fun pyramidHump(k: Float) = sin(k * PI.toFloat())

/** A small pyramid of cards for the guide: [names] row by row, [gone] fades out. */
private fun DrawScope.pyramidGuideCards(a: CardArt, names: List<String>, top: Offset, gone: Set<Int> = emptySet(), lift: Map<Int, Float> = emptyMap()) {
    val rows = if (names.size >= 6) 3 else 2; val step = a.w * 1.06f; val row = a.h * .5f
    for (i in names.indices) { if (i in gone) continue; val r = Pyramid.Row[i]; if (r >= rows) break; val c = Pyramid.Col[i]; val at = top + Offset((c + (rows - 1 - r) / 2f) * step, r * row); drawCard(a, Cards.of(names[i]), at - Offset(0f, (lift[i] ?: 0f) * a.h * .07f)) }
}

internal val PyramidGuide = listOf(
    GuidePage("Pairs that make 13", "Tap two free cards that add up to 13. Jack is 11, queen is 12.", 3.6f) { t, ink ->
        val a = artFor(size.width * .19f, ink); val top = Offset(size.width / 2 - a.w * 1.56f, size.height * .14f)
        val k = pyramidEase(t, 1.5f, 2.1f); pyramidGuideCards(a, listOf("6C", "TD", "QS", "8H", "2D", "5S"), top, if (k > 0f) setOf(3, 5) else emptySet(), mapOf(3 to pyramidEase(t, .5f, .7f)))
        if (k > 0f) { val out = Offset(size.width * .72f, size.height * .64f); val p1 = top + Offset(0f, a.h * 1f); val p2 = top + Offset(a.w * 2.12f, a.h * 1f); drawCard(a, Cards.of("8H"), pyramidBetween(p1, out, k), 1f, pyramidHump(k)); drawCard(a, Cards.of("5S"), pyramidBetween(p2, out, k), 1f, pyramidHump(k), 6f * k) }
        val f = if (t < 1.0f) top + Offset(a.w * .5f, a.h * 1.6f) else top + Offset(a.w * 2.6f, a.h * 1.6f); drawFinger(f, a.w * .85f, 1f - pyramidEase(t, 1.5f, 1.9f), pressed = t in .3f..0.7f || t in 1.1f..1.5f)
    },
    GuidePage("Kings go alone", "A king is worth 13 by itself: one tap takes it. A card is free when nothing lies on it.", 3.4f) { t, ink ->
        val a = artFor(size.width * .19f, ink); val top = Offset(size.width / 2 - a.w * 1.56f, size.height * .14f)
        val k = pyramidEase(t, .8f, 1.4f); val free = pyramidEase(t, 1.5f, 1.9f)
        pyramidGuideCards(a, listOf("7S", "4H", "9C", "AD", "KH", "3S"), top, if (k > 0f) setOf(4) else emptySet())
        if (free > 0f) drawCardGlow(a, top + Offset(a.w * 1.06f * .5f, a.h * .5f), free)
        if (k > 0f) drawCard(a, Cards.of("KH"), pyramidBetween(top + Offset(a.w * 1.06f, a.h * 1f), Offset(size.width * .72f, size.height * .64f), k), 1f, pyramidHump(k), 8f * k)
        drawFinger(top + Offset(a.w * 1.56f, a.h * 1.6f), a.w * .85f, 1f - pyramidEase(t, .9f, 1.3f), pressed = t in .3f..0.8f)
    },
    GuidePage("Turn the pack", "Tap the pack for a new card. The open card pairs too. The dots show how often you may go through it.", 3.6f) { t, ink ->
        val a = artFor(size.width * .22f, ink); val y = size.height * .52f; val deck = Offset(size.width * .10f, y); val open = Offset(size.width * .40f, y); val goal = Offset(size.width * .52f, size.height * .08f)
        for (i in 0..3) drawCard(a, null, deck - Offset(0f, i * a.h * .012f), 0f); drawCard(a, Cards.of("2C"), goal)
        val k = pyramidEase(t, .5f, 1.0f); val pair = pyramidEase(t, 1.9f, 2.5f)
        if (k > 0f && pair < 1f) drawCard(a, Cards.of("JH"), pyramidBetween(pyramidBetween(deck, open, k), goal, pair), k, pyramidHump(k) * .7f + pyramidHump(pair))
        if (pair >= 1f) pyramidSparkle(goal + Offset(a.w / 2f, a.h / 2f), a.w * .6f, t - 2.5f)
        for (i in 0..2) drawCircle(if (i == 0) Color(0xFFE0A030) else Color.White.copy(alpha = .8f), a.w * .07f, Offset(deck.x + a.w * (.2f + .3f * i), y + a.h * 1.18f))
        drawFinger(if (t < 1.4f) deck + Offset(a.w * .5f, a.h * .6f) else open + Offset(a.w * .5f, a.h * .6f), a.w * .8f, if (t < 1.4f) 1f - pyramidEase(t, 1.0f, 1.3f) else 1f - pyramidEase(t, 2.2f, 2.6f), pressed = t in .3f..0.8f || t in 1.6f..2.1f)
    },
    GuidePage("Reach the top", "Clear every card of the pyramid to win. Undo is free, and the hint knows a way.", 3.2f) { t, ink ->
        val a = artFor(size.width * .19f, ink); val top = Offset(size.width / 2 - a.w * 1.56f, size.height * .18f)
        val n = (t / .45f).toInt().coerceAtMost(5); pyramidGuideCards(a, listOf("AS", "QD", "JC", "5H", "8S", "2H"), top, (5 downTo (6 - n)).toSet())
        val s = pyramidEase(t, 2.4f, 2.9f); if (s > 0f) for (i in 0..8) { val at = Offset(size.width * (.10f + i * .10f), size.height * (.08f + .06f * ((i * 5) % 3)) - 10f * s); drawCookieStar(at, a.w * (.10f + .05f * (i % 3)) * s, i * 20f + t * 30f, true) }
    }
)

private fun DrawScope.pyramidSparkle(c: Offset, r: Float, t: Float) { if (t < 0f || t > .7f) return; val k = t / .7f; for (i in 0..7) { val a = i * PI.toFloat() / 4; drawCircle(Color(0xFFFFE08A).copy(alpha = 1f - k), r * .08f * (1f - k * .5f), c + Offset(cos(a), sin(a)) * r * (.3f + k)) } }

/** A small card pyramid in front of the sun. */
internal fun DrawScope.pyramidCover(ink: TextMeasurer) {
    val u = minOf(size.width, size.height) * .86f; val c = center; val a = artFor(u * .25f, ink); val step = a.w * 1.05f; val row = a.h * .46f
    val apex = Offset(c.x, c.y - row * 1.2f)
    drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFFFE89A), Color(0xFFFFC85A).copy(alpha = .5f), Color.Transparent), apex, u * .42f), u * .42f, apex)
    clipRect { pyramidStone(Offset(c.x, c.y - u * .36f), u * .48f, c.y + u * .30f, false, .1f) }
    listOf("KS", "8D", "5C", "QH", "AS", "9D").forEachIndexed { i, n -> val r = Pyramid.Row[i]; val col = Pyramid.Col[i]; drawCard(a, Cards.of(n), Offset(c.x - a.w / 2 + (col - r / 2f) * step, c.y - a.h * .62f - row * 1.0f + r * row), 1f, .15f) }
}
