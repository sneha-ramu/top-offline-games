package com.topgames.ui.games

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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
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
import kotlin.math.sin
import kotlin.random.Random

@Composable
internal fun FreecellGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { FreecellTable(game, state, store, endless) }
}

@Composable
private fun FreecellTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<FreecellState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.columns.size == 8 }
    var now by remember(session) { mutableStateOf(saved ?: Freecell.new(level, endless, if (state.dailyModeActive) currentEpochDay().toInt() else if (endless) Random.nextInt(1, 1_000_000) else level)) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current
    val motion = remember(session) { CardMotion() }; val sparks = remember(session) { Sparks() }
    var hint by remember(session) { mutableStateOf<CardHint?>(null) }; var thinking by remember(session) { mutableStateOf<Job?>(null) }; var goBack by remember(session) { mutableStateOf(0) }
    // A whole way to the end, once a hint has found one. It stays good as long as it is followed.
    var line by remember(session) { mutableStateOf<List<FreecellMove>>(emptyList()) }
    var running by remember(session) { mutableStateOf(false) }; var gathered by remember(session) { mutableStateOf(false) }; var asked by remember(session) { mutableStateOf("") }
    var cheer by remember(session) { mutableStateOf<String?>(null) }; var streak by remember(session) { mutableStateOf(0) }; var table by remember(session) { mutableStateOf(Size.Zero) }
    val won = Freecell.won(now); val busy = running || gathered || won || finished
    LaunchedEffect(motion) { motion.landed = { store.playCardSnap() } }

    fun quiet() { thinking?.cancel(); hint = null; goBack = 0; asked = "" }
    fun play(m: FreecellMove, fast: Boolean = false) {
        if (!Freecell.allowed(now, m)) return
        line = if (line.firstOrNull() == m) line.drop(1) else emptyList()
        // Several cards go one by one through the free cells, so they travel a moment apart.
        if (m.count > 1) { val cards = now.columns[m.from - Freecell.COLUMN].takeLast(m.count); motion.next = Flight { c -> val i = cards.indexOf(c); if (i < 0) 0f else (cards.size - 1 - i) * .03f } }
        now = Freecell.play(now, m)
        if (m.to in Freecell.HOME until Freecell.COLUMN) {
            val c = Freecell.top(now, m.to)!!; val step = streak++
            scope.launch { delay(if (fast) 170 else 210); motion.at(c)?.let { sparks.burst(it + Offset(table.width * .06f, table.width * .08f), if (c.red) Color(0xFFFFC0B0) else Color(0xFFFFE9A8), table.width * .042f, if (fast) 4 else 8, .8f) }; store.playClip("marimba_win_note.wav", step.coerceAtMost(14), .20f) }
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        } else streak = 0
    }
    fun deal(next: FreecellState) {
        quiet(); line = emptyList(); scope.launch {
            gathered = true; store.playCardRiffle(); delay(600)
            now = next; motion.next = dealing(next); gathered = false; launch { repeat(10) { delay(if (it == 0) 60 else 110); store.playCardSlide() } }
        }
    }
    LaunchedEffect(session, won) {
        if (!won) return@LaunchedEffect
        quiet(); delay(520); motion.cascade((13 downTo 1).flatMap { r -> (0..3).map { Cards.of(r, it) } }, table, now.deal)
        haptic.performHapticFeedback(HapticFeedbackType.LongPress); launch { repeat(8) { store.playCardSlide(); delay(170) } }
        if (endless) {
            val wins = now.wins + 1; store.updateVaultBestScore(game, wins); cheer = if (wins == 1) "First win!" else "$wins wins!"; store.playEffect(FoleyEffect.SUGAR_WIN); delay(2400); cheer = null
            deal(Freecell.new(level, true, Random.nextInt(1, 1_000_000), wins))
        } else { delay(1900); finished = true; store.recordVaultWin(game, Freecell.points(now), "Level $level done!", Freecell.stars(now)) }
    }
    fun sure(what: String, words: String, act: () -> Unit) { if (now.moves == 0 || asked == what) act() else { asked = what; store.showToast(words); scope.launch { delay(3200); if (asked == what) asked = "" } } }
    fun undo() { if (busy || now.past.isEmpty()) return; val left = goBack - 1; quiet(); line = emptyList(); goBack = left.coerceAtLeast(0); now = Freecell.undo(now); streak = 0; store.playCardSlide() }
    fun help() {
        if (busy || thinking?.isActive == true) return
        quiet(); thinking = scope.launch {
            val h = line.firstOrNull()?.let { FreecellHelp(it, line = line) } ?: withContext(Dispatchers.Default) { FreecellHints.help(now) }
            line = h.line
            val m = h.move
            if (m == null && h.back <= 0) {
                store.showToast("No suggestion yet. Try a different move.")
                return@launch
            }
            now = now.copy(hints = now.hints + 1)
            if (m == null) { goBack = h.back; store.showToast("Try going back ${h.back} ${if (h.back == 1) "move" else "moves"}."); return@launch }
            hint = CardHint(if (m.from < Freecell.COLUMN) setOfNotNull(Freecell.top(now, m.from)) else now.columns[m.from - Freecell.COLUMN].takeLast(m.count).toSet(), m.to)
            store.playTap(); delay(2800); hint = null
        }
    }
    fun finish() { val all = Freecell.finishing(now); if (busy || all == null) return; quiet(); running = true; scope.launch { for (m in all) { play(m, true); store.playCardSlide(); delay(85) }; running = false } }
    fun refuse(p: Pile, i: Int) {
        motion.shake(p.cards.drop(i)); store.playTap()
        if (p.key >= Freecell.COLUMN) { val c = p.key - Freecell.COLUMN; val n = now.columns[c].size - i; val most = Freecell.most(now, -1); if (n > Freecell.run(now, c) && level <= 2) store.showToast("Build down one rank at a time, alternating red and black.")
            else if (n <= Freecell.run(now, c) && n > most) store.showToast("Only $most ${if (most == 1) "card" else "cards"} can move now. Free a cell to move more.") }
    }

    CardRoom(
        top = { m, wide -> SlimGoal(m, if (endless) "Endless · bring every card home" else "Level $level · bring all 52 home", now.home / 52f, listOf("home" to "${now.home}/52", if (endless) "won" to "${now.wins}" else "moves" to "${now.moves}"), wide) },
        tools = { m, wide ->
            val undo: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.AutoMirrored.Rounded.Undo, "Undo", active = goBack > 0, ready = !busy && now.past.isNotEmpty()) { undo() } }
            val light: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.Lightbulb, "Hint", active = thinking?.isActive == true, ready = !busy) { help() } }
            val swap: @Composable (Modifier) -> Unit = { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !running && !gathered) }
            if (endless) ToolGrid(m, wide, undo, light, { ToolTile(it, Icons.Rounded.Shuffle, "New deal", active = asked == "new", ready = !busy) { sure("new", "Tap again for a new deal") { deal(Freecell.new(level, true, Random.nextInt(1, 1_000_000), now.wins)) } } }, swap)
            else ToolGrid(m, wide, undo, light, { ToolTile(it, Icons.Rounded.Replay, "Start over", active = asked == "again", ready = !busy && now.past.isNotEmpty()) { sure("again", "Tap again to start this deal over") { quiet(); line = emptyList(); now = Freecell.restart(now); store.playCardRiffle() } } }, swap)
        }
    ) { wide ->
        PatienceTable(
            game = now to gathered, plan = { size, d -> table = size; freecellPlan(now, size, d, wide, gathered) }, motion = motion, print = CardPrint.BIG, back = CardBack.FERN, baize = BaizeColour.TEAL,
            words = freecellWords(now),
            pick = { p, i -> Freecell.pick(now, p.key, i) }, drop = { p, i, to -> Freecell.allowed(now, FreecellMove(p.key, Freecell.pick(now, p.key, i), to.key)) },
            move = { p, i, to -> play(FreecellMove(p.key, Freecell.pick(now, p.key, i), to.key)); store.playCardSnap() },
            tap = { p, i -> if (i >= 0) { val m = Freecell.best(now, p.key, i); if (m != null) { store.playCardSlide(); play(m) } else if (p.key !in Freecell.HOME until Freecell.COLUMN) refuse(p, i) } },
            hint = hint, locked = busy, touched = { quiet() }, missed = { store.playCardSlide() },
            keys = { k -> when (k) { Key.Z, Key.Backspace -> { undo(); true }; Key.H -> { help(); true }; Key.F -> { finish(); true }; else -> false } },
            entrance = if (saved != null) null else { plan -> enter(motion, plan, now, table); scope.launch { store.playCardRiffle(); repeat(10) { delay(110); store.playCardSlide() } } }
        )
        SparkLayer(sparks, Modifier.fillMaxSize())
        val ready = remember(now) { Freecell.finishing(now) != null && !won }
        if (ready && !busy) LookButton("Finish", Modifier.align(Alignment.BottomCenter).padding(bottom = 28.dp), Icons.Rounded.DoneAll) { finish() }
        Cheer(cheer)
    }
}

private fun dealing(s: FreecellState): Flight {
    val order = HashMap<Card, Int>(); var n = 0; for (r in 0..6) for (c in 0..7) s.columns[c].getOrNull(r)?.let { order[it] = n++ }
    return Flight(.08f) { c -> order[c]?.let { it * .022f } ?: 0f }
}
private fun pack(size: Size, cw: Int) = Offset(size.width / 2 - cw / 2f, size.height * .72f)
private fun enter(motion: CardMotion, plan: CardPlan, s: FreecellState, table: Size) {
    val from = pack(table, plan.cardW); val f = dealing(s); var z = 0
    for (c in s.columns.flatten().sortedByDescending { f.wait(it) }) motion.put(c, from, false, z++ + 60)
    motion.settle(plan.places(f.wait, f.bend), plan.cardW.toFloat())
}

/** Upright: free cells and homes above the eight columns. Sideways: cells on the left, homes on the right, so the columns get the whole height. */
private fun freecellPlan(s: FreecellState, size: Size, d: Density, wide: Boolean, gathered: Boolean): CardPlan = with(d) {
    val edge = (BaizeRim + 6.dp).toPx(); val w = size.width - 2 * edge; val across = if (wide) 10.5f else 8f; val gap = if (wide) .10f else .06f
    val cw = minOf(w / (across + gap * (across - 1)), if (wide) (size.height - 2 * edge) / (CARD_RATIO * 4.18f) else size.height / (CARD_RATIO * 5f), 128.dp.toPx()).toInt().coerceAtLeast(18); val ch = cw * CARD_RATIO
    val step = if (wide) cw * (1 + gap) else minOf((w - cw) / 7f, cw * 1.18f); val left = edge + (w - step * (if (wide) 9.5f else 7f) - cw) / 2; val top = edge + 2.dp.toPx()
    val cell: (Int) -> Offset; val home: (Int) -> Offset; val columns: Offset
    if (wide) { cell = { i -> Offset(left, top + i * ch * 1.05f) }; home = { i -> Offset(left + step * 9.5f, top + i * ch * 1.05f) }; columns = Offset(left + step * 1.25f, top) }
    else { cell = { i -> Offset(left + step * i, top) }; home = { i -> Offset(left + step * (4 + i), top) }; columns = Offset(left, top + ch + 14.dp.toPx()) }
    if (gathered) return CardPlan(cw, listOf(Pile(Freecell.COLUMN, pack(size, cw), Cards.deck(), { false }, null) { packStep(it, cw) }) + List(4) { Pile(it, cell(it), emptyList()) } + List(4) { i -> Pile(Freecell.HOME + i, home(i), emptyList(), slot = { c -> drawPip(i, c, cw * .52f, Color.White, alpha = .42f) }) })
    val room = size.height - edge - columns.y - ch
    CardPlan(cw, buildList {
        for (i in 0..3) add(Pile(i, cell(i), listOfNotNull(s.cells[i])))
        for (i in 0..3) add(Pile(Freecell.HOME + i, home(i), (1..s.homes[i]).map { Cards.of(it, i) }, slot = { c -> drawPip(i, c, cw * .52f, Color.White, alpha = .42f) }))
        for (c in 0..7) { val cards = s.columns[c]; val up = minOf(ch * .56f, room * .098f, room / (cards.size - 1).coerceAtLeast(1)).coerceAtLeast(minOf(ch * .28f, room / (cards.size - 1).coerceAtLeast(1))); add(Pile(Freecell.COLUMN + c, columns + Offset(step * c, 0f), cards, slot = {}, tall = ch * .7f, layer = 1) { i -> Offset(0f, up * i) }) }
    })
}

private fun freecellWords(s: FreecellState) = buildString {
    append("FreeCell. ${s.home} of 52 cards home. Free cells: ${s.cells.joinToString { it?.words ?: "empty" }}. ")
    s.columns.forEachIndexed { i, c -> append("Column ${i + 1}: ${if (c.isEmpty()) "empty" else c.joinToString { it.words }}. ") }
}

// ==================== HOW TO PLAY ====================

private fun ease(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
private fun between(a: Offset, b: Offset, k: Float) = a + (b - a) * k
private fun hump(k: Float) = sin(k * PI.toFloat())

internal val FreecellGuide = listOf(
    GuidePage("Red on black, downwards", "All cards lie open. Lay a card on one that is one higher and of the other colour.", 3.2f) { t, ink ->
        val a = artFor(size.width * .19f, ink); val x = size.width * .18f; val y = size.height * .20f; val gap = size.width * .44f; val s = a.h * .32f; val k = ease(t, .7f, 1.4f)
        listOf("4C", "TH").forEachIndexed { i, n -> drawCard(a, Cards.of(n), Offset(x, y + s * i)) }; drawCard(a, Cards.of("AD"), Offset(x + gap, y))
        val at = between(Offset(x + gap, y + s), Offset(x, y + s * 2), k) - Offset(0f, hump(k) * a.h * .14f); drawCard(a, Cards.of("9S"), at, 1f, hump(k)); drawFinger(at + Offset(a.w * .5f, a.h * .62f), a.w * .9f, 1f - ease(t, 1.5f, 1.9f), pressed = t in .5f..1.4f)
    },
    GuidePage("Park cards in free cells", "Each of the four cells holds one card. Use them to reach what lies below.", 3.6f) { t, ink ->
        val a = artFor(size.width * .18f, ink); val gap = size.width * .215f; val x0 = (size.width - gap * 3 - a.w) / 2; val y0 = size.height * .08f; val x = x0 + gap * 1.5f; val y = size.height * .52f; val s = a.h * .30f
        for (i in 0..3) drawSlot(Offset(x0 + gap * i, y0), a); drawCard(a, Cards.of("AH"), Offset(x, y), 1f); if (t > 2.0f) drawCardGlow(a, Offset(x, y), ease(t, 2.0f, 2.4f))
        if (t > 2.0f) drawCard(a, Cards.of("AH"), Offset(x, y))
        listOf("7C" to 1, "JD" to 0).forEachIndexed { i, (n, to) -> val k = ease(t, 1.3f - i * .7f, 1.8f - i * .7f); val from = Offset(x, y + s * (i + 1)); drawCard(a, Cards.of(n), between(from, Offset(x0 + gap * to, y0), k), 1f, hump(k)) }
    },
    GuidePage("Bring all suits home", "The four places on the right start with an ace and end with a king. Fill them to win.", 3.4f) { t, ink ->
        val a = artFor(size.width * .18f, ink); val gap = size.width * .215f; val x0 = (size.width - gap * 3 - a.w) / 2; val y0 = size.height * .10f
        for (i in 0..3) drawSlot(Offset(x0 + gap * i, y0), a) { drawPip(i, it, a.w * .5f, Color.White, alpha = .6f) }
        listOf("AC", "AS", "AD", "2C", "2S").forEachIndexed { i, n -> val c = Cards.of(n); val k = ease(t, .3f + i * .42f, .8f + i * .42f); drawCard(a, c, between(Offset(size.width * (.14f + .145f * i), size.height * .62f), Offset(x0 + gap * c.suit, y0), k) + Offset(-hump(k) * a.w * .3f, 0f), 1f, hump(k), hump(k) * 8f) }
    },
    GuidePage("Free cells carry long runs", "With one free cell two cards move together, with four cells five. An empty column doubles that.", 3.4f) { t, ink ->
        val a = artFor(size.width * .19f, ink); val x = size.width * .18f; val y = size.height * .14f; val gap = size.width * .44f; val s = a.h * .31f; val k = ease(t, .7f, 1.4f)
        drawCard(a, Cards.of("JS"), Offset(x, y)); drawCard(a, Cards.of("3D"), Offset(x + gap, y)); val at = between(Offset(x + gap, y + s), Offset(x, y + s), k)
        listOf("TD", "9C", "8H").forEachIndexed { i, n -> val q = ease(t, .7f + (2 - i) * .05f, 1.4f + (2 - i) * .05f); drawCard(a, Cards.of(n), between(Offset(x + gap, y + s * (i + 1)), Offset(x, y + s * (i + 1)), q) - Offset(0f, hump(q) * a.h * .14f), 1f, hump(q)) }
        drawFinger(at + Offset(a.w * .5f, a.h * .2f - hump(k) * a.h * .14f), a.w * .9f, 1f - ease(t, 1.6f, 2f), pressed = t in .5f..1.5f)
    }
)

/** Four aces in a fan: every one of them is in sight from the start. */
internal fun DrawScope.freecellCover(ink: TextMeasurer) {
    val u = minOf(size.width, size.height); val a = artFor(u * .37f, ink); val c = Offset(center.x, center.y + u * .03f)
    listOf("AC", "AH", "AS", "AD").forEachIndexed { i, n -> val q = i - 1.5f; drawCard(a, Cards.of(n), Offset(c.x - a.w / 2 + q * a.w * .50f, c.y - a.h / 2 + q * q * a.h * .055f), 1f, .25f, q * 11f) }
}
