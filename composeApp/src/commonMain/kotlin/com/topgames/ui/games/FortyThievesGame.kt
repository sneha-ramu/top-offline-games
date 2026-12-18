package com.topgames.ui.games

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalHapticFeedback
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
import kotlin.math.sin
import kotlin.random.Random

@Composable
internal fun FortyThievesGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { FortyTable(game, state, store, endless) }
}

@Composable
private fun FortyTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<FortyState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.columns.size == 10 && it.homes.size == 8 && it.columns.sumOf { c -> c.size } + it.home + it.stock.size + it.waste.size == 104 }
    var now by remember(session) { mutableStateOf(saved ?: Forty.new(level, endless, if (state.dailyModeActive) currentEpochDay().toInt() else if (endless) Random.nextInt(1, 1_000_000) else level)) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current
    val motion = remember(session) { CardMotion() }; val sparks = remember(session) { Sparks() }
    var hint by remember(session) { mutableStateOf<CardHint?>(null) }; var thinking by remember(session) { mutableStateOf<Job?>(null) }; var goBack by remember(session) { mutableStateOf(0) }
    var line by remember(session) { mutableStateOf<List<FortyMove>>(emptyList()) }
    var running by remember(session) { mutableStateOf(false) }; var gathered by remember(session) { mutableStateOf(false) }; var asked by remember(session) { mutableStateOf("") }
    var cheer by remember(session) { mutableStateOf<String?>(null) }; var streak by remember(session) { mutableStateOf(0) }; var table by remember(session) { mutableStateOf(Size.Zero) }
    var layout by remember(session) { mutableStateOf<CardPlan?>(null) }
    val won = Forty.won(now); val busy = running || gathered || won || finished; val stuck = !busy && Forty.stuck(now)
    LaunchedEffect(motion) { motion.landed = { store.playCardSnap() } }

    fun quiet() { thinking?.cancel(); hint = null; goBack = 0; asked = "" }
    fun play(m: FortyMove, fast: Boolean = false) {
        if (!Forty.allowed(now, m)) return
        line = if (line.firstOrNull() == m) line.drop(1) else emptyList()
        val before = now; now = Forty.play(now, m)
        if (m == Forty.Turn) { if (before.stock.isEmpty()) { store.playCardRiffle(); motion.next = Flight(.04f) { c -> val i = before.waste.indexOf(c); if (i < 0) 0f else (before.waste.size - i).coerceAtMost(30) * .008f }; cheer = "Last pass"; scope.launch { tablePause(1300); if (cheer == "Last pass") cheer = null } } else { store.playCardSlide(); motion.next = Flight(-.06f) }; streak = 0; return }
        if (Forty.isHome(m.to)) {
            val c = Forty.top(now, m.to)!!; val step = streak++
            scope.launch { tablePause(if (fast) 160 else 200); motion.at(c)?.let { at -> val w = layout?.cardW?.toFloat() ?: (table.width * .08f); sparks.burst(at + Offset(w * .5f, w * .6f), Color(0xFFFFD27A), w * .6f, if (fast) 3 else 7, .8f) }; store.playClip("marimba_win_note.wav", step.coerceAtMost(14), .18f) }
            if (c.rank == 13) { haptic.performHapticFeedback(HapticFeedbackType.LongPress); store.playClip("glass_clink_chime.wav", 0, .35f) } else haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        } else streak = 0
    }
    fun deal(next: FortyState) {
        quiet(); line = emptyList(); scope.launch {
            gathered = true; store.playCardRiffle(); tablePause(560)
            now = next; motion.next = fortyDealing(next); gathered = false; launch { repeat(10) { tablePause(if (it == 0) 60 else 95); store.playCardSlide() } }
        }
    }
    LaunchedEffect(session, won) {
        if (!won) return@LaunchedEffect
        quiet(); tablePause(520); motion.cascade(now.homes.flatMap { it.reversed() }.sortedByDescending { it.rank }, table, now.deal)
        haptic.performHapticFeedback(HapticFeedbackType.LongPress); store.playEffect(FoleyEffect.SUGAR_WIN); launch { repeat(10) { store.playCardSlide(); tablePause(150) } }
        if (endless) {
            val wins = now.wins + 1; val total = now.total + Forty.points(now); store.updateVaultBestScore(game, total); cheer = if (wins == 1) "All the treasure!" else "$wins hoards won!"; tablePause(2400); cheer = null
            deal(Forty.new(level, true, Random.nextInt(1, 1_000_000), wins, total))
        } else { tablePause(1900); finished = true; store.recordVaultWin(game, Forty.points(now), "Level $level done!", Forty.stars(now)) }
    }
    fun sure(what: String, words: String, act: () -> Unit) { if (now.moves == 0 || asked == what) act() else { asked = what; store.showToast(words); scope.launch { tablePause(3200); if (asked == what) asked = "" } } }
    fun undo() { if (busy || now.past.isEmpty()) return; val left = goBack - 1; quiet(); line = emptyList(); goBack = left.coerceAtLeast(0); now = Forty.undo(now); streak = 0; store.playCardSlide() }
    fun again() { quiet(); line = emptyList(); now = Forty.restart(now); store.playCardRiffle() }
    fun help() {
        if (busy || thinking?.isActive == true) return
        quiet(); thinking = scope.launch {
            val h = line.firstOrNull()?.let { FortyHelp(it, line = line) } ?: withContext(Dispatchers.Default) { FortyHints.help(now) }
            now = now.copy(hints = now.hints + 1); line = h.line; val m = h.move
            if (m == null) { goBack = h.back; store.showToast(if (h.back > 0) "It can't be won from here. Go back ${h.back} ${if (h.back == 1) "move" else "moves"}." else "Start this deal again."); return@launch }
            hint = if (m == Forty.Turn) CardHint(setOfNotNull(now.stock.lastOrNull()), Forty.STOCK) else CardHint(setOfNotNull(Forty.top(now, m.from)), m.to)
            store.playTap(); tablePause(2800); hint = null
        }
    }
    fun finish() { val all = Forty.finishing(now); if (busy || all == null) return; quiet(); running = true; scope.launch { for (m in all) { play(m, true); store.playCardSlide(); tablePause(60) }; running = false } }

    CardRoom(
        top = { m, wide -> SlimGoal(m, if (endless) "Endless · bring every card home" else "Level $level · bring all 104 home", now.home / 104f, listOf("home" to "${now.home}/104", "pack" to "${now.stock.size}", if (endless) "won" to "${now.wins}" else if (now.rounds > 1) "pass" to "${now.passes + 1} of ${now.rounds}" else "moves" to "${now.moves}"), wide) },
        tools = { m, wide ->
            val undo: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.AutoMirrored.Rounded.Undo, "Undo", active = goBack > 0 || stuck, ready = !busy && now.past.isNotEmpty()) { undo() } }
            val light: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.Lightbulb, "Hint", active = hint != null, ready = !busy) { help() } }
            val swap: @Composable (Modifier) -> Unit = { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !running && !gathered) }
            if (endless) ToolGrid(m, wide, undo, light, { ToolTile(it, Icons.Rounded.Shuffle, "New deal", active = asked == "new", ready = !busy) { sure("new", "Tap again for a new deal") { deal(Forty.new(level, true, Random.nextInt(1, 1_000_000), now.wins, now.total)) } } }, swap)
            else ToolGrid(m, wide, undo, light, { ToolTile(it, Icons.Rounded.Replay, "Start over", active = asked == "again", ready = !busy && now.past.isNotEmpty()) { sure("again", "Tap again to start this deal over") { again() } } }, swap)
        }
    ) { wide ->
        PatienceTable(
            game = now to gathered, plan = { size, d -> table = size; fortyPlan(now, size, d, wide, gathered).also { layout = it } }, motion = motion, print = CardPrint.NARROW, back = CardBack.NIGHT, baize = BaizeColour.BLUE,
            words = fortyWords(now),
            pick = { p, i -> if (i >= 0 && i == p.cards.lastIndex && (Forty.isColumn(p.key) || p.key == Forty.WASTE)) 1 else 0 }, drop = { p, _, to -> Forty.allowed(now, FortyMove(p.key, to.key)) },
            move = { p, _, to -> play(FortyMove(p.key, to.key)); store.playCardSnap() },
            tap = { p, i ->
                if (p.key == Forty.STOCK) { if (Forty.canTurn(now)) play(Forty.Turn) else store.playTap() }
                else if (i >= 0) { val m = if (i == p.cards.lastIndex) Forty.best(now, p.key) else null; if (m != null) { store.playCardSlide(); play(m) } else if (Forty.isColumn(p.key) || p.key == Forty.WASTE) { motion.shake(p.cards.drop(i)); store.playTap(); if (i < p.cards.lastIndex) store.showToast("Only the last card of a pile can move.") } }
            },
            hint = hint, locked = busy, touched = { quiet() }, missed = { store.playCardSlide() },
            keys = { k -> when (k) { Key.Z, Key.Backspace -> { undo(); true }; Key.H -> { help(); true }; Key.Spacebar -> { if (!busy) { quiet(); play(Forty.Turn) }; true }; Key.F -> { finish(); true }; else -> false } },
            entrance = if (saved != null) null else { plan -> fortyEnter(motion, plan, now); scope.launch { store.playCardRiffle(); repeat(10) { tablePause(95); store.playCardSlide() } } },
            cloth = { FortyCloth() }
        )
        SparkLayer(sparks, Modifier.fillMaxSize())
        val ready = remember(now) { Forty.canFinish(now) }
        if (ready && !busy) LookButton("Finish", Modifier.align(Alignment.BottomCenter).padding(bottom = 28.dp), Icons.Rounded.DoneAll) { finish() }
        AnimatedVisibility(stuck, Modifier.align(Alignment.BottomCenter).padding(14.dp), enter = slideInVertically { it / 2 } + fadeIn(), exit = slideOutVertically { it / 2 } + fadeOut()) {
            Surface(Modifier.widthIn(max = 420.dp), shape = RoundedCornerShape(24.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 10.dp) {
                Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("No moves left", fontWeight = FontWeight.Black, fontSize = 17.sp)
                    Text("Step back and try another way, or ask for a hint: it knows how far to go back.", fontSize = 14.sp, lineHeight = 18.sp, color = Look.InkSoft)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LookButton("Hint", Modifier.weight(1f), quiet = true, height = 48.dp) { help() }
                        if (endless) LookButton("New deal", Modifier.weight(1f), height = 48.dp) { deal(Forty.new(level, true, Random.nextInt(1, 1_000_000), now.wins, now.total)) }
                        else LookButton("Start over", Modifier.weight(1f), height = 48.dp) { again() }
                    }
                }
            }
        }
        Cheer(cheer)
    }
}

/** Row by row across the ten piles, as by hand. */
private fun fortyDealing(s: FortyState): Flight {
    val order = HashMap<Card, Int>(); var n = 0; for (r in 0..3) for (c in 0..9) s.columns[c].getOrNull(r)?.let { order[it] = n++ }
    return Flight(-.06f) { c -> order[c]?.let { it * .018f } ?: 0f }
}
private fun fortyEnter(motion: CardMotion, plan: CardPlan, s: FortyState) {
    val stock = plan.piles.first { it.key == Forty.STOCK }.at; val f = fortyDealing(s); var z = 0
    for (c in s.columns.flatten().sortedByDescending { f.wait(it) }) motion.put(c, stock, false, z++ + 70)
    for (c in s.stock) motion.put(c, stock, false, 0)
    motion.settle(plan.places(f.wait, f.bend), plan.cardW.toFloat())
}

/** Eight foundations, the open card and the pack along the top; the ten piles below, fanned to fit. */
private fun fortyPlan(s: FortyState, size: Size, d: Density, wide: Boolean, gathered: Boolean): CardPlan = with(d) {
    val edge = (BaizeRim + (if (wide) 8.dp else 4.dp)).toPx(); val w = size.width - 2 * edge; val h = size.height - 2 * edge; val gap = if (wide) .10f else .05f
    val cw = minOf(w / (10 + gap * 9), h / (CARD_RATIO * (if (wide) 3.0f else 4.7f)), 112.dp.toPx()).toInt().coerceAtLeast(14); val ch = cw * CARD_RATIO
    val step = minOf((w - cw) / 9f, cw * (1 + gap)); val left = edge + (w - step * 9 - cw) / 2; val top = edge
    val columns = Offset(left, top + ch * 1.14f); val room = size.height - edge - columns.y - ch
    val glyph: (Int) -> DrawScope.(Offset) -> Unit = { f -> { c -> drawPip(f % 4, c, cw * .52f, Color.White, alpha = .38f) } }
    val stock = Offset(left + step * 9, top); val waste = Offset(left + step * 8, top)
    val stockGlyph: DrawScope.(Offset) -> Unit = { c -> if (s.waste.isNotEmpty() && s.passes < s.rounds - 1) drawRecycle(c, cw * .24f) else drawCircle(Color.White.copy(alpha = .3f), cw * .13f, c, style = Stroke(cw * .04f)) }
    if (gathered) return CardPlan(cw, listOf(Pile(Forty.STOCK, stock, Cards.deck(2), { false }) { packStep(it / 3, cw) }) + List(8) { Pile(Forty.HOME + it, Offset(left + step * it, top), emptyList(), slot = glyph(it)) })
    CardPlan(cw, buildList {
        add(Pile(Forty.STOCK, stock, s.stock, { false }, stockGlyph) { packStep(it / 3, cw) })
        add(Pile(Forty.WASTE, waste, s.waste, slot = {}) { i -> packStep((i - (s.waste.size - 4).coerceAtLeast(0)).coerceAtLeast(0), cw) })
        for (f in 0..7) add(Pile(Forty.HOME + f, Offset(left + step * f, top), s.homes[f], slot = glyph(f)))
        for (c in 0..9) {
            val cards = s.columns[c]; var up = minOf(ch * (if (wide) .27f else .40f), room * (if (wide) .09f else .11f)).coerceAtLeast(ch * .18f); if (up * (cards.size - 1) > room) up = room / (cards.size - 1).coerceAtLeast(1)
            add(Pile(Forty.COLUMN + c, columns + Offset(step * c, 0f), cards, slot = { m -> drawCircle(Color.White.copy(alpha = .22f), cw * .14f, m, style = Stroke(cw * .04f)) }, tall = ch * .7f, layer = 1) { i -> Offset(0f, up * i) })
        }
    })
}

private fun fortyWords(s: FortyState) = buildString {
    append("Forty Thieves. ${s.home} of 104 cards home. Pack ${s.stock.size}. "); s.waste.lastOrNull()?.let { append("Open card ${it.words}. ") }
    s.columns.forEachIndexed { i, c -> append("Pile ${i + 1}: ${if (c.isEmpty()) "empty" else c.takeLast(3).joinToString { it.words }}. ") }
}

// ==================== THE TREASURE CAVE ====================

/** Midnight cloth with a gold lattice of eight-pointed stars, a lamp's glow and a scatter of coins in the corner. */
@Composable
private fun FortyCloth() {
    val dark = Look.dark
    // The lamp's glow breathes and a glint runs over the coins, one at a time.
    val lamp = rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(12_000, easing = LinearEasing)))
    Felt(FeltLook.CAVERN, Modifier.fillMaxSize(), rim = BaizeRim)
    Spacer(Modifier.fillMaxSize().padding(BaizeRim).drawWithCache {
        val round = 22.dp.toPx() - BaizeRim.toPx() * .55f; val edge = Path().apply { addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(round))) }
        val gold = Color(0xFFFFD27A).copy(alpha = if (dark) .05f else .075f); val cell = minOf(size.width, size.height) / 5.5f; val line = 1.1.dp.toPx()
        val star = Path().apply { for (k in 0 until 16) { val a = k * PI.toFloat() / 8 - PI.toFloat() / 2; val r = if (k % 2 == 0) cell * .30f else cell * .16f; val x = cos(a) * r; val y = sin(a) * r; if (k == 0) moveTo(x, y) else lineTo(x, y) }; close() }
        val rng = Random(40); val coins = List(14) { Triple(rng.nextFloat(), rng.nextFloat(), rng.nextFloat()) }
        onDrawBehind {
            clipPath(edge) {
                val w = size.width; val h = size.height
                val ph = lamp.value * 2 * PI.toFloat(); val breathe = .78f + .14f * sin(ph * 2) + .08f * sin(ph * 5 + .7f)
                drawRect(SafeBrush.radialGradient(listOf(Color(0xFFFFC870).copy(alpha = (if (dark) .13f else .14f) * breathe), Color.Transparent), Offset(w * (.5f + .01f * sin(ph * 3)), h * .08f), maxOf(w, h) * (.62f + .04f * breathe)))
                var y = cell * .5f; var row = 0
                while (y < h + cell) { var x = if (row % 2 == 0) cell * .5f else cell; while (x < w + cell) { translate(x, y) { drawPath(star, gold, style = Stroke(line)) }; x += cell }; y += cell * .8f; row++ }
                // A little hoard of coins glinting in the lower corner.
                val base = Offset(w * .86f, h * .93f)
                for ((a, b, c) in coins) { val at = base + Offset((a - .5f) * cell * 1.2f, (b - .7f) * cell * .55f); val r = cell * (.07f + .03f * c)
                    drawOval(Color(0xFF8A5A10).copy(alpha = .55f), at - Offset(r, r * .55f) + Offset(0f, r * .18f), Size(r * 2, r * 1.1f)); drawOval(Color(0xFFE8B84A).copy(alpha = if (dark) .45f else .7f), at - Offset(r, r * .55f), Size(r * 2, r * 1.1f)); drawOval(Color(0xFFFFF0B0).copy(alpha = .35f), at - Offset(r * .6f, r * .35f), Size(r * .9f, r * .4f)) }
                // A four-pointed glint on one coin at a time.
                val pick = coins[((lamp.value * 3 * coins.size).toInt()) % coins.size]; val k = (lamp.value * 3 * coins.size) % 1f; val shine = sin(k * PI.toFloat())
                if (shine > .05f) { val at = base + Offset((pick.first - .5f) * cell * 1.2f, (pick.second - .7f) * cell * .55f) - Offset(cell * .03f, cell * .03f); val l = cell * .16f * shine; val g = Color(0xFFFFF6D0).copy(alpha = .85f * shine)
                    drawLine(g, at - Offset(l, 0f), at + Offset(l, 0f), 1.4.dp.toPx()); drawLine(g, at - Offset(0f, l), at + Offset(0f, l), 1.4.dp.toPx()); drawCircle(g, l * .18f, at) }
            }
        }
    })
}

// ==================== HOW TO PLAY ====================

private fun fortyEase(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
private fun fortyBetween(a: Offset, b: Offset, k: Float) = a + (b - a) * k
private fun fortyHump(k: Float) = sin(k * PI.toFloat())

internal val FortyThievesGuide = listOf(
    GuidePage("Down in suit", "Put a card on the next one up of the same suit: the nine of hearts on the ten of hearts.", 3.2f) { t, ink ->
        val a = artFor(size.width * .19f, ink); val x = size.width * .40f; val y = size.height * .08f
        drawCard(a, Cards.of("KS"), Offset(x, y)); drawCard(a, Cards.of("TH"), Offset(x, y + a.h * .28f))
        val k = fortyEase(t, .6f, 1.3f); drawCard(a, Cards.of("9H"), fortyBetween(Offset(size.width * .10f, size.height * .64f), Offset(x, y + a.h * .56f), k), 1f, fortyHump(k))
    },
    GuidePage("One card at a time", "Only the last card of a pile moves, so plan your runs. An empty pile takes any card.", 3.4f) { t, ink ->
        val a = artFor(size.width * .19f, ink); val x0 = size.width * .14f; val x1 = size.width * .62f; val y = size.height * .08f
        drawCard(a, Cards.of("8C"), Offset(x0, y)); drawCard(a, Cards.of("7C"), Offset(x0, y + a.h * .28f)); drawSlot(Offset(x1, y), a) { drawCircle(Color.White.copy(alpha = .3f), a.w * .14f, it, style = Stroke(a.w * .04f)) }
        val k = fortyEase(t, .7f, 1.4f); drawCard(a, Cards.of("7C"), fortyBetween(Offset(x0, y + a.h * .28f), Offset(x1, y), k) - Offset(0f, fortyHump(k) * a.h * .15f), 1f, fortyHump(k))
        drawFinger(fortyBetween(Offset(x0, y + a.h * .28f), Offset(x1, y), k) + Offset(a.w * .5f, a.h * .5f), a.w * .9f, 1f - fortyEase(t, 1.5f, 1.8f), pressed = t in .5f..1.45f)
    },
    GuidePage("Turn the pack one by one", "Each card from the pack can be played or kept on the open pile. At first you may go through the pack twice.", 3.4f) { t, ink ->
        val a = artFor(size.width * .2f, ink); val sx = size.width * .62f; val wx = size.width * .22f; val y = size.height * .22f
        drawCard(a, null, Offset(sx, y), 0f); drawCard(a, Cards.of("2D"), Offset(wx, y))
        val k = fortyEase(t, .7f, 1.4f); drawCard(a, Cards.of("QS"), fortyBetween(Offset(sx, y), Offset(wx, y), k) - Offset(0f, fortyHump(k) * a.h * .2f), fortyEase(t, .9f, 1.3f), fortyHump(k))
        drawFinger(Offset(sx + a.w * .5f, y + a.h * .5f), a.w * .9f, 1f - fortyEase(t, .7f, 1.0f), pressed = t in .3f..0.75f)
    },
    GuidePage("Eight foundations", "Two of every suit, from ace to king. All 104 cards home wins the hoard. Undo is free; the hint finds a way.", 3.4f) { t, ink ->
        val a = artFor(size.width * .105f, ink); val gap = size.width * .112f; val x0 = (size.width - gap * 7 - a.w) / 2; val y = size.height * .18f
        for (f in 0..7) { drawSlot(Offset(x0 + gap * f, y), a) { drawPip(f % 4, it, a.w * .5f, Color.White, alpha = .5f) }; val k = fortyEase(t, .3f + f * .22f, .7f + f * .22f); if (k > 0f) drawCard(a, Cards.of(1, f % 4, f / 4), fortyBetween(Offset(size.width * .5f - a.w / 2, size.height * .66f), Offset(x0 + gap * f, y), k), 1f, fortyHump(k)) }
    }
)

/** Two piles running down in suit, with a ten of each pack's spades. */
internal fun DrawScope.fortyThievesCover(ink: TextMeasurer) {
    val u = minOf(size.width * .86f, size.height * .86f); val a = artFor(u * .30f, ink); val c = center; val s = a.h * .24f
    clipRect {
        drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFFFD27A).copy(alpha = .35f), Color.Transparent), c, u * .5f), u * .5f, c)
        listOf(listOf("KH", "QH", "JH"), listOf("9S", "8S", "7S", "6S")).forEachIndexed { col, names -> val x = c.x + (col - .5f) * a.w * 1.2f - a.w / 2; val y = c.y - a.h * .78f
            names.forEachIndexed { i, n -> drawCard(a, Cards.of(n), Offset(x, y + s * i), 1f, if (i == names.lastIndex) .25f else 0f) } }
    }
}
