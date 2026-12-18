package com.topgames.ui.games

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalHapticFeedback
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
import com.topgames.core.currentEpochDay
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

@Composable
internal fun CanfieldGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { CanfieldTable(game, state, store, endless) }
}

@Composable
private fun CanfieldTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<CanfieldState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.columns.size == 4 && it.columns.sumOf { c -> c.size } + it.home + it.reserve.size + it.stock.size + it.waste.size == 52 }
    var now by remember(session) { mutableStateOf(saved ?: Canfield.new(level, endless, if (state.dailyModeActive) currentEpochDay().toInt() else if (endless) Random.nextInt(1, 1_000_000) else level)) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer()
    val motion = remember(session) { CardMotion() }; val sparks = remember(session) { Sparks() }
    var hint by remember(session) { mutableStateOf<CardHint?>(null) }; var thinking by remember(session) { mutableStateOf<Job?>(null) }; var goBack by remember(session) { mutableStateOf(0) }
    var line by remember(session) { mutableStateOf<List<CanfieldMove>>(emptyList()) }
    var running by remember(session) { mutableStateOf(false) }; var gathered by remember(session) { mutableStateOf(false) }; var asked by remember(session) { mutableStateOf("") }
    var cheer by remember(session) { mutableStateOf<String?>(null) }; var streak by remember(session) { mutableStateOf(0) }; var table by remember(session) { mutableStateOf(Size.Zero) }
    var layout by remember(session) { mutableStateOf<CardPlan?>(null) }
    val won = Canfield.won(now); val busy = running || gathered || won || finished
    LaunchedEffect(motion) { motion.landed = { store.playCardSnap() } }

    fun quiet() { thinking?.cancel(); hint = null; goBack = 0; asked = "" }
    fun play(m: CanfieldMove, fast: Boolean = false) {
        if (!Canfield.allowed(now, m)) return
        line = if (line.firstOrNull() == m) line.drop(1) else emptyList()
        val before = now; now = Canfield.play(now, m)
        if (m == Canfield.Turn) { if (before.stock.isEmpty()) { store.playCardRiffle(); motion.next = Flight(.04f) { c -> val i = before.waste.indexOf(c); if (i < 0) 0f else (before.waste.size - i) * .01f } } else { store.playCardSlide(); motion.next = Flight(-.06f) { c -> val i = now.waste.indexOf(c); if (i < 0) 0f else (i - now.waste.size + 3).coerceAtLeast(0) * .05f } }; streak = 0; return }
        if (m.count > 1) { val cards = before.columns[m.from - Canfield.COLUMN].takeLast(m.count); motion.next = Flight { c -> val i = cards.indexOf(c); if (i < 0) .12f else i * .016f } }
        if (now.reserve.size < before.reserve.size && m.from != Canfield.RESERVE || before.reserve.size - now.reserve.size > 1) store.playClip("card_flip_snap_02.wav", 0, .45f)
        if (Canfield.isHome(m.to)) {
            val c = Canfield.homeTop(now, m.to)!!; val step = streak++
            scope.launch { tablePause(if (fast) 170 else 210); motion.at(c)?.let { at -> val w = layout?.cardW?.toFloat() ?: (table.width * .12f); sparks.burst(at + Offset(w * .5f, w * .6f), Color(0xFFFFD98A), w * .45f, if (fast) 4 else 8, .8f) }; store.playClip("marimba_win_note.wav", step.coerceAtMost(14), .20f) }
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        } else streak = 0
        if (before.reserve.isNotEmpty() && now.reserve.isEmpty()) { cheer = "Reserve cleared!"; scope.launch { tablePause(1500); if (cheer == "Reserve cleared!") cheer = null } }
    }
    fun deal(next: CanfieldState) {
        quiet(); line = emptyList(); scope.launch {
            gathered = true; store.playCardRiffle(); tablePause(560)
            now = next; motion.next = canfieldDealing(next); gathered = false; launch { repeat(8) { tablePause(if (it == 0) 60 else 100); store.playCardSlide() } }
        }
    }
    LaunchedEffect(session, won) {
        if (!won) return@LaunchedEffect
        quiet(); tablePause(520); motion.cascade((0 until 13).reversed().flatMap { k -> (0..3).map { u -> Cards.of((now.base - 1 + k) % 13 + 1, u) } }, table, now.deal)
        haptic.performHapticFeedback(HapticFeedbackType.LongPress); store.playEffect(FoleyEffect.SUGAR_WIN); launch { repeat(8) { store.playCardSlide(); tablePause(170) } }
        if (endless) {
            val wins = now.wins + 1; val total = now.total + Canfield.points(now); store.updateVaultBestScore(game, total); cheer = if (wins == 1) "First win!" else "$wins wins!"; tablePause(2400); cheer = null
            deal(Canfield.new(level, true, Random.nextInt(1, 1_000_000), wins, total))
        } else { tablePause(1900); finished = true; store.recordVaultWin(game, Canfield.points(now), "Level $level done!", Canfield.stars(now)) }
    }
    fun sure(what: String, words: String, act: () -> Unit) { if (now.moves == 0 || asked == what) act() else { asked = what; store.showToast(words); scope.launch { tablePause(3200); if (asked == what) asked = "" } } }
    fun undo() { if (busy || now.past.isEmpty()) return; val left = goBack - 1; quiet(); line = emptyList(); goBack = left.coerceAtLeast(0); now = Canfield.undo(now); streak = 0; store.playCardSlide() }
    fun help() {
        if (busy || thinking?.isActive == true) return
        quiet(); thinking = scope.launch {
            val h = line.firstOrNull()?.let { CanfieldHelp(it, line = line) } ?: withContext(Dispatchers.Default) { CanfieldHints.help(now) }
            now = now.copy(hints = now.hints + 1); line = h.line; val m = h.move
            if (m == null) { goBack = h.back; store.showToast(if (h.back > 0) "It can't be won from here. Go back ${h.back} ${if (h.back == 1) "move" else "moves"}." else "Start this deal again."); return@launch }
            hint = if (m == Canfield.Turn) CardHint(setOfNotNull(now.stock.lastOrNull()), Canfield.STOCK) else CardHint(if (Canfield.isColumn(m.from)) now.columns[m.from - Canfield.COLUMN].takeLast(m.count).toSet() else setOfNotNull(Canfield.top(now, m.from)), m.to)
            store.playTap(); tablePause(2800); hint = null
        }
    }
    fun finish() { val all = Canfield.finishing(now); if (busy || all == null) return; quiet(); running = true; scope.launch { for (m in all) { play(m, true); if (m != Canfield.Turn) store.playCardSlide(); tablePause(if (m == Canfield.Turn) 150 else 85) }; running = false } }

    CardRoom(
        top = { m, wide -> SlimGoal(m, if (endless) "Endless · bring every card home" else "Level $level · bring all 52 home", now.home / 52f, listOf("home" to "${now.home}/52", "reserve" to "${now.reserve.size}", if (endless) "won" to "${now.wins}" else "base" to Cards.rankSign(now.base)), wide) },
        tools = { m, wide ->
            val undo: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.AutoMirrored.Rounded.Undo, "Undo", active = goBack > 0, ready = !busy && now.past.isNotEmpty()) { undo() } }
            val light: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.Lightbulb, "Hint", active = hint != null, ready = !busy) { help() } }
            val swap: @Composable (Modifier) -> Unit = { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !running && !gathered) }
            if (endless) ToolGrid(m, wide, undo, light, { ToolTile(it, Icons.Rounded.Shuffle, "New deal", active = asked == "new", ready = !busy) { sure("new", "Tap again for a new deal") { deal(Canfield.new(level, true, Random.nextInt(1, 1_000_000), now.wins, now.total)) } } }, swap)
            else ToolGrid(m, wide, undo, light, { ToolTile(it, Icons.Rounded.Replay, "Start over", active = asked == "again", ready = !busy && now.past.isNotEmpty()) { sure("again", "Tap again to start this deal over") { quiet(); line = emptyList(); now = Canfield.restart(now); store.playCardRiffle() } } }, swap)
        }
    ) { wide ->
        PatienceTable(
            game = now to gathered, plan = { size, d -> table = size; canfieldPlan(now, size, d, wide, gathered, ink).also { layout = it } }, motion = motion, print = CardPrint.BIG, back = CardBack.GARNET, baize = BaizeColour.PLUM,
            words = canfieldWords(now),
            pick = { p, i -> Canfield.pick(now, p.key, i) }, drop = { p, i, to -> Canfield.allowed(now, CanfieldMove(p.key, Canfield.pick(now, p.key, i), to.key)) },
            move = { p, i, to -> play(CanfieldMove(p.key, Canfield.pick(now, p.key, i), to.key)); store.playCardSnap() },
            tap = { p, i ->
                if (p.key == Canfield.STOCK) play(Canfield.Turn)
                else if (i >= 0) { val m = Canfield.best(now, p.key, i); if (m != null) { store.playCardSlide(); play(m) } else if (Canfield.pick(now, p.key, i) > 0) { motion.shake(p.cards.drop(i)); store.playTap() } }
            },
            hint = hint, locked = busy, touched = { quiet() }, missed = { store.playCardSlide() },
            keys = { k -> when (k) { Key.Z, Key.Backspace -> { undo(); true }; Key.H -> { help(); true }; Key.Spacebar -> { if (!busy) { quiet(); play(Canfield.Turn) }; true }; Key.F -> { if (Canfield.canFinish(now)) finish(); true }; else -> false } },
            entrance = if (saved != null) null else { plan -> canfieldEnter(motion, plan, now, table); scope.launch { store.playCardRiffle(); repeat(8) { tablePause(105); store.playCardSlide() } } },
            cloth = { CanfieldCloth() }
        )
        SparkLayer(sparks, Modifier.fillMaxSize())
        val ready = remember(now) { Canfield.canFinish(now) }
        if (ready && !busy) LookButton("Finish", Modifier.align(Alignment.BottomCenter).padding(bottom = 28.dp), Icons.Rounded.DoneAll) { finish() }
        Cheer(cheer)
    }
}

/** The reserve first, then the foundation card, then the four piles, as by hand. */
private fun canfieldDealing(s: CanfieldState): Flight {
    val order = HashMap<Card, Int>(); var n = 0; for (c in s.reserve) order[c] = n++; for (u in 0..3) Canfield.homeTop(s, u)?.let { order[it] = n++ }; for (c in s.columns.flatten()) order[c] = n++
    return Flight(-.06f) { c -> order[c]?.let { it * .028f } ?: 0f }
}
private fun canfieldEnter(motion: CardMotion, plan: CardPlan, s: CanfieldState, size: Size) {
    val stock = plan.piles.first { it.key == Canfield.STOCK }.at; val f = canfieldDealing(s); var z = 0
    for (c in (s.reserve + s.columns.flatten() + (0..3).mapNotNull { Canfield.homeTop(s, it) }).sortedByDescending { f.wait(it) }) motion.put(c, stock, false, z++ + 40)
    for (c in s.stock) motion.put(c, stock, false, 0)
    motion.settle(plan.places(f.wait, f.bend), plan.cardW.toFloat())
}

/** Upright: pack, waste and reserve down the left, foundations across the top, the four piles beside the reserve. Sideways: all in one row. */
private fun canfieldPlan(s: CanfieldState, size: Size, d: Density, wide: Boolean, gathered: Boolean, ink: TextMeasurer): CardPlan = with(d) {
    val edge = (BaizeRim + 9.dp).toPx(); val w = size.width - 2 * edge; val h = size.height - 2 * edge
    val across = if (wide) 9f else 5f; val gap = if (wide) .14f else .12f
    val cw = minOf(w / (across + gap * (across - 1)), if (wide) h / (CARD_RATIO * 2.6f) else h / (CARD_RATIO * 4.25f), 124.dp.toPx()).toInt().coerceAtLeast(20)
    val ch = cw * CARD_RATIO; val step = cw * (1 + gap)
    val left = edge + (w - step * (across - 1) - cw) / 2
    val stock: Offset; val waste: Offset; val reserve: Offset; val columns: Offset; val homes: (Int) -> Offset; val wasteFan: Offset
    if (wide) {
        stock = Offset(left, edge); waste = Offset(left, edge + ch * 1.16f); wasteFan = Offset(0f, ch * .22f); reserve = Offset(left + step * 1.15f, edge)
        columns = Offset(left + step * 2.4f, edge); homes = { i -> Offset(left + step * (7 + i % 2), edge + ch * 1.10f * (i / 2)) }
    } else {
        stock = Offset(left, edge); homes = { i -> Offset(left + step * (1 + i), edge) }; waste = Offset(left, edge + ch * 1.18f); wasteFan = Offset(0f, ch * .20f)
        reserve = Offset(left, edge + ch * 2.78f); columns = Offset(left + step, edge + ch * 1.18f)
    }
    val bottom = size.height - edge; val room = bottom - columns.y - ch
    val glyph: (Int) -> DrawScope.(Offset) -> Unit = { u -> { c -> drawPip(u, c + Offset(0f, cw * .14f), cw * .40f, Color.White, alpha = .40f); val t = ink.measure(Cards.rankSign(s.base), TextStyle(color = Color.White.copy(alpha = .62f), fontSize = (cw * .30f / density).sp, fontWeight = FontWeight.Black)); drawText(t, topLeft = c - Offset(t.size.width / 2f, cw * .48f)) } }
    val stockGlyph: DrawScope.(Offset) -> Unit = { c -> if (s.waste.isNotEmpty()) drawRecycle(c, cw * .22f) else drawCircle(Color.White.copy(alpha = .3f), cw * .12f, c, style = Stroke(cw * .03f)) }
    if (gathered) return CardPlan(cw, listOf(Pile(Canfield.STOCK, stock, Cards.deck(), { false }) { packStep(it, cw) }) + List(4) { Pile(Canfield.HOME + it, homes(it), emptyList(), slot = glyph(it)) })
    CardPlan(cw, buildList {
        add(Pile(Canfield.STOCK, stock, s.stock, { false }, stockGlyph) { packStep(it, cw) })
        add(Pile(Canfield.WASTE, waste, s.waste, slot = {}) { i -> wasteFan * (i - (s.waste.size - 3).coerceAtLeast(0)).coerceAtLeast(0).toFloat() })
        add(Pile(Canfield.RESERVE, reserve, s.reserve, { it == s.reserve.lastIndex }, slot = { c -> canfieldCrest(c, cw * .30f, Color.White.copy(alpha = .35f)) }, layer = 1) { i -> Offset(0f, ch * .028f * i) })
        for (u in 0..3) add(Pile(Canfield.HOME + u, homes(u), (0 until s.homes[u]).map { k -> Cards.of((s.base - 1 + k) % 13 + 1, u) }, slot = glyph(u)))
        for (c in 0..3) {
            val cards = s.columns[c]; var up = minOf(ch * .30f, room * .085f).coerceAtLeast(ch * .20f); if (up * (cards.size - 1) > room) up = room / (cards.size - 1).coerceAtLeast(1)
            add(Pile(Canfield.COLUMN + c, columns + Offset(step * c, 0f), cards, slot = { m -> if (s.reserve.isEmpty()) drawCircle(Color.White.copy(alpha = .25f), cw * .12f, m, style = Stroke(cw * .03f)) }, tall = ch * .7f, layer = 2) { i -> Offset(0f, up * i) })
        }
    })
}

private fun canfieldWords(s: CanfieldState) = buildString {
    append("Canfield. Foundations start at ${Cards.rankWord(s.base)}. ${s.home} of 52 cards home. Reserve ${s.reserve.size}${s.reserve.lastOrNull()?.let { ", top card ${it.words}" } ?: ""}. ")
    append("Pack ${s.stock.size}. "); s.waste.lastOrNull()?.let { append("Open card ${it.words}. ") }
    s.columns.forEachIndexed { i, c -> append("Pile ${i + 1}: ${if (c.isEmpty()) "empty" else c.joinToString { it.words }}. ") }
}

// ==================== THE PARLOUR TABLE ====================

/** A gold crest: a crown over a laurel ring, pressed into the reserve's place. */
private fun DrawScope.canfieldCrest(c: Offset, r: Float, ink: Color) {
    drawCircle(ink, r, c, style = Stroke(r * .07f))
    for (k in 0 until 10) { val a = PI.toFloat() * (.15f + .7f * k / 9f); for (side in listOf(-1f, 1f)) { val at = c + Offset(side * cos(a) * r * .78f, sin(a) * r * .78f - r * .1f); drawOval(ink, at - Offset(r * .09f, r * .05f), Size(r * .18f, r * .10f)) } }
    val p = Path().apply { moveTo(c.x - r * .42f, c.y + r * .05f); lineTo(c.x - r * .42f, c.y - r * .35f); lineTo(c.x - r * .2f, c.y - r * .15f); lineTo(c.x, c.y - r * .45f); lineTo(c.x + r * .2f, c.y - r * .15f); lineTo(c.x + r * .42f, c.y - r * .35f); lineTo(c.x + r * .42f, c.y + r * .05f); close() }
    drawPath(p, ink)
}

/** Claret cloth with a gold-leaf border and corner scrolls, and a big faded rosette in the middle; candle-warm at night. */
@Composable
private fun CanfieldCloth() {
    val dark = Look.dark
    // Candlelight: a warm pool that breathes and wavers a little, never still, never busy.
    val flame = rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(9_000, easing = LinearEasing)))
    Felt(FeltLook.PARLOUR, Modifier.fillMaxSize(), rim = BaizeRim)
    Spacer(Modifier.fillMaxSize().padding(BaizeRim).drawWithCache {
        val round = 22.dp.toPx() - BaizeRim.toPx() * .55f; val edge = Path().apply { addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(round))) }
        val gold = Color(0xFFFFD98A).copy(alpha = if (dark) .20f else .34f); val faint = Color(0xFFFFD98A).copy(alpha = if (dark) .05f else .08f); val inset = 7.dp.toPx(); val line = 1.2.dp.toPx()
        onDrawBehind {
            clipPath(edge) {
                val w = size.width; val h = size.height
                val ph = flame.value * 2 * PI.toFloat(); val flicker = .80f + .12f * sin(ph * 3) + .08f * sin(ph * 7 + 1.3f)
                val glowAt = Offset(w * (.5f + .015f * sin(ph * 2)), h * (.55f + .01f * cos(ph * 3)))
                drawRect(SafeBrush.radialGradient(listOf(Color(0xFFFFB060).copy(alpha = (if (dark) .13f else .07f) * flicker), Color.Transparent), glowAt, maxOf(w, h) * .7f))
                // A slow gleam travels round the gold border.
                val gleam = Offset(w / 2 + cos(ph) * w * .55f, h / 2 + sin(ph) * h * .55f)
                drawRect(SafeBrush.radialGradient(listOf(Color(0xFFFFE6A8).copy(alpha = if (dark) .10f else .16f), Color.Transparent), gleam, minOf(w, h) * .35f))
                drawRoundRect(gold, Offset(inset, inset), Size(w - inset * 2, h - inset * 2), CornerRadius(round * .6f), style = Stroke(line))
                drawRoundRect(gold.copy(alpha = gold.alpha * .6f), Offset(inset * 1.7f, inset * 1.7f), Size(w - inset * 3.4f, h - inset * 3.4f), CornerRadius(round * .5f), style = Stroke(line * .7f))
                // Scrolls in the four corners.
                val s = minOf(w, h) * .09f
                for ((cx, cy, turn) in listOf(Triple(inset * 1.7f, inset * 1.7f, 0f), Triple(w - inset * 1.7f, inset * 1.7f, 90f), Triple(w - inset * 1.7f, h - inset * 1.7f, 180f), Triple(inset * 1.7f, h - inset * 1.7f, 270f))) rotate(turn, Offset(cx, cy)) {
                    val o = Offset(cx, cy); val p = Path().apply { moveTo(o.x, o.y + s); cubicTo(o.x + s * .1f, o.y + s * .3f, o.x + s * .3f, o.y + s * .1f, o.x + s, o.y) }
                    drawPath(p, gold, style = Stroke(line * 1.3f)); drawCircle(gold, s * .10f, o + Offset(s * .38f, s * .38f)); drawCircle(gold, s * .2f, o + Offset(s * .38f, s * .38f), style = Stroke(line))
                }
                // The rosette.
                val c = Offset(w * .5f, h * .62f); val r = minOf(w, h) * .30f
                for (k in 0 until 16) { val a = k * PI.toFloat() / 8; drawOval(faint, c + Offset(cos(a) * r * .55f, sin(a) * r * .55f) - Offset(r * .22f, r * .22f), Size(r * .44f, r * .44f), style = Stroke(line * 1.4f)) }
                drawCircle(faint, r, c, style = Stroke(line * 1.6f)); drawCircle(faint, r * .3f, c, style = Stroke(line * 1.2f))
            }
        }
    })
}

// ==================== HOW TO PLAY ====================

private fun canfieldEase(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
private fun canfieldBetween(a: Offset, b: Offset, k: Float) = a + (b - a) * k
private fun canfieldHump(k: Float) = sin(k * PI.toFloat())

internal val CanfieldGuide = listOf(
    GuidePage("The first card sets the start", "The card dealt to the foundations sets where every suit begins. Here it is a seven, so each suit runs 7 to king, then ace to 6.", 3.6f) { t, ink ->
        val a = artFor(size.width * .18f, ink); val gap = size.width * .215f; val x0 = (size.width - gap * 3 - a.w) / 2; val y = size.height * .14f
        for (u in 0..3) drawSlot(Offset(x0 + gap * u, y), a) { drawPip(u, it, a.w * .45f, Color.White, alpha = .5f) }
        drawCard(a, Cards.of("7H"), Offset(x0 + gap, y))
        val k = canfieldEase(t, .8f, 1.5f); drawCard(a, Cards.of("7S"), canfieldBetween(Offset(size.width * .30f, size.height * .62f), Offset(x0, y), k), 1f, canfieldHump(k))
        val k2 = canfieldEase(t, 1.9f, 2.6f); drawCard(a, Cards.of("8H"), canfieldBetween(Offset(size.width * .58f, size.height * .62f), Offset(x0 + gap, y), k2), 1f, canfieldHump(k2))
    },
    GuidePage("Empty the reserve", "Thirteen cards wait in the reserve. Its top card can be played, and a space in the piles fills from it at once.", 3.6f) { t, ink ->
        val a = artFor(size.width * .19f, ink); val rx = size.width * .12f; val y = size.height * .12f
        for (i in 0..5) drawCard(a, null, Offset(rx, y + a.h * .03f * i), 0f)
        val k = canfieldEase(t, .8f, 1.5f); val col = Offset(size.width * .62f, y)
        drawSlot(col, a); drawCard(a, Cards.of("QD"), canfieldBetween(Offset(rx, y + a.h * .18f), col, k), 1f, canfieldHump(k))
        drawCard(a, Cards.of("JS"), Offset(rx, y + a.h * .18f), canfieldEase(t, 1.7f, 2.1f))
        drawFinger(Offset(rx + a.w * .5f, y + a.h * .6f), a.w * .9f, 1f - canfieldEase(t, .8f, 1.1f), pressed = t in .4f..0.85f)
    },
    GuidePage("Down in turn, round the corner", "Build the piles down in alternate colours. They go round the corner too: a king can go on an ace.", 3.2f) { t, ink ->
        val a = artFor(size.width * .19f, ink); val x = size.width * .40f; val y = size.height * .08f
        drawCard(a, Cards.of("2C"), Offset(x, y)); drawCard(a, Cards.of("AH"), Offset(x, y + a.h * .3f))
        val k = canfieldEase(t, .6f, 1.3f); drawCard(a, Cards.of("KS"), canfieldBetween(Offset(size.width * .10f, size.height * .64f), Offset(x, y + a.h * .6f), k), 1f, canfieldHump(k))
    },
    GuidePage("Three at a time", "Turn the pack three cards at a time and play the top one. Go through the pack as often as you like.", 3.4f) { t, ink ->
        val a = artFor(size.width * .2f, ink); val sx = size.width * .14f; val wx = size.width * .46f; val y = size.height * .22f
        drawCard(a, null, Offset(sx, y), 0f)
        listOf("4D", "9S", "6H").forEachIndexed { i, n -> val k = canfieldEase(t, .6f + i * .12f, 1.2f + i * .12f); drawCard(a, Cards.of(n), canfieldBetween(Offset(sx, y), Offset(wx + a.w * .32f * i, y), k), canfieldEase(t, .9f + i * .12f, 1.3f + i * .12f), canfieldHump(k)) }
        drawFinger(Offset(sx + a.w * .5f, y + a.h * .5f), a.w * .9f, 1f - canfieldEase(t, .6f, .9f), pressed = t in .25f..0.65f)
    }
)

/** The reserve squared up beside a foundation started at seven. */
internal fun DrawScope.canfieldCover(ink: TextMeasurer) {
    val u = minOf(size.width * .86f, size.height * .86f); val a = artFor(u * .34f, ink); val c = center
    clipRect {
        drawCircle(Color(0xFFFFD98A).copy(alpha = .25f), u * .42f, c, style = Stroke(u * .012f))
        for (i in 0..4) drawCard(a, null, c - Offset(a.w * 1.05f, a.h * .55f) + Offset(0f, a.h * .03f * i), 0f)
        drawCard(a, Cards.of("QH"), c - Offset(a.w * 1.05f, a.h * .55f - a.h * .15f))
        drawCard(a, Cards.of("7S"), c + Offset(a.w * .05f, -a.h * .65f), 1f, 0f, 5f); drawCard(a, Cards.of("8S"), c + Offset(a.w * .12f, -a.h * .48f), 1f, .3f, 9f)
    }
}
