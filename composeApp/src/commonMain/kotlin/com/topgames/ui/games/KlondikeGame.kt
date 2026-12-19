package com.topgames.ui.games

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Filter1
import androidx.compose.material.icons.rounded.Filter3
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
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

@Composable
internal fun KlondikeGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { KlondikeTable(game, state, store, endless) }
}

@Composable
private fun KlondikeTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<KlondikeState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.columns.size == 7 }
    var now by remember(session) { mutableStateOf(saved ?: Klondike.new(level, endless, deal = if (state.dailyModeActive) currentEpochDay().toInt() else if (endless) Random.nextInt(1, 1_000_000) else level)) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current
    val motion = remember(session) { CardMotion() }; val sparks = remember(session) { Sparks() }
    var hint by remember(session) { mutableStateOf<CardHint?>(null) }; var thinking by remember(session) { mutableStateOf<Job?>(null) }; var goBack by remember(session) { mutableStateOf(0) }
    // A whole way to the end, once a hint has found one. It stays good as long as it is followed, so hints never lead round in circles.
    var line by remember(session) { mutableStateOf<List<KlondikeMove>>(emptyList()) }
    var running by remember(session) { mutableStateOf(false) }; var gathered by remember(session) { mutableStateOf(false) }; var asked by remember(session) { mutableStateOf("") }
    var cheer by remember(session) { mutableStateOf<String?>(null) }; var streak by remember(session) { mutableStateOf(0) }; var table by remember(session) { mutableStateOf(Size.Zero) }
    val won = Klondike.won(now); val busy = running || gathered || won || finished
    LaunchedEffect(motion) { motion.landed = { store.playCardSnap() } }

    fun quiet() { thinking?.cancel(); hint = null; goBack = 0; asked = "" }
    fun play(m: KlondikeMove, fast: Boolean = false) {
        if (!Klondike.allowed(now, m)) return
        line = if (line.firstOrNull() == m) line.drop(1) else emptyList()
        val before = now; now = Klondike.play(now, m)
        if (m == Klondike.turn) { store.playCardSlide(); if (before.stock.isEmpty()) store.playCardRiffle() else { var i = 0; val order = now.waste.takeLast(before.draw).associateWith { i++ * .07f }; motion.next = Flight(.02f) { order[it] ?: 0f } } }
        if (Klondike.isHome(m.to)) {
            val c = Klondike.top(now, m.to)!!; val step = streak++
            scope.launch { delay(if (fast) 170 else 210); motion.at(c)?.let { sparks.burst(it + Offset(table.width * .07f, table.width * .09f), if (c.red) Color(0xFFFFC0B0) else Color(0xFFFFE9A8), table.width * .045f, if (fast) 4 else 8, .8f) }; store.playClip("marimba_win_note.wav", step.coerceAtMost(14), .20f) }
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        } else if (m != Klondike.turn) streak = 0
    }
    fun deal(next: KlondikeState) {
        quiet(); line = emptyList(); scope.launch {
            gathered = true; store.playCardRiffle(); delay(560)
            now = next; motion.next = dealing(next); gathered = false; launch { repeat(9) { delay(if (it == 0) 60 else 105); store.playCardSlide() } }
        }
    }
    LaunchedEffect(session, won) {
        if (!won) return@LaunchedEffect
        quiet(); delay(520); motion.cascade((13 downTo 1).flatMap { r -> (0..3).map { Cards.of(r, it) } }, table, now.deal)
        haptic.performHapticFeedback(HapticFeedbackType.LongPress); launch { repeat(8) { store.playCardSlide(); delay(170) } }
        if (endless) {
            val wins = now.wins + 1; store.updateVaultBestScore(game, wins); cheer = if (wins == 1) "First win!" else "$wins wins!"; store.playEffect(com.topgames.core.FoleyEffect.SUGAR_WIN); delay(2400); cheer = null
            deal(Klondike.new(level, true, now.draw, Random.nextInt(1, 1_000_000), wins))
        } else { delay(1900); finished = true; store.recordVaultWin(game, Klondike.points(now), "Level $level done!", Klondike.stars(now)) }
    }
    // Asks once more before throwing away a game that has begun.
    fun sure(what: String, words: String, act: () -> Unit) { if (now.moves == 0 || asked == what) act() else { asked = what; store.showToast(words); scope.launch { delay(3200); if (asked == what) asked = "" } } }
    fun undo() { if (busy || now.past.isEmpty()) return; val left = goBack - 1; quiet(); line = emptyList(); goBack = left.coerceAtLeast(0); now = Klondike.undo(now); streak = 0; store.playCardSlide() }
    fun help() {
        if (busy || thinking?.isActive == true) return
        quiet(); thinking = scope.launch {
            val h = line.firstOrNull()?.let { KlondikeHelp(it, true, line = line) } ?: withContext(Dispatchers.Default) { KlondikeHints.help(now) }; now = now.copy(hints = now.hints + 1); line = h.line; val m = h.move
            if (m == null) { goBack = h.back; store.showToast(if (h.back > 0) "It can't be won from here. Go back ${h.back} ${if (h.back == 1) "move" else "moves"}." else "Nothing more to do. Start this deal again."); return@launch }
            hint = if (m == Klondike.turn) CardHint(setOfNotNull(now.stock.lastOrNull()), Klondike.STOCK) else { val from = if (m.from == Klondike.WASTE) listOfNotNull(now.waste.lastOrNull()) else if (Klondike.isHome(m.from)) listOfNotNull(Klondike.top(now, m.from)) else now.columns[m.from - Klondike.COLUMN].takeLast(m.count); CardHint(from.toSet(), m.to) }
            store.playTap(); delay(2800); hint = null
        }
    }
    fun finish() { if (busy) return; quiet(); running = true; scope.launch { for (m in Klondike.finishing(now).orEmpty()) { play(m, true); if (Klondike.isHome(m.to)) store.playCardSlide(); delay(if (m == Klondike.turn) 45 else 85) }; running = false } }

    CardRoom(
        top = { m, wide -> SlimGoal(m, if (endless) "Endless · turn ${if (now.draw == 3) "three" else "one"}" else if (now.moves == 0) "Level $level · tap or drag"
            else "Level $level · turn ${if (now.draw == 3) "three cards" else "one card"}", now.home / 52f, if (endless) listOf("home" to "${now.home}/52", "won" to "${now.wins}") else listOf("home" to "${now.home}/52", "moves" to "${now.moves}"), wide) },
        tools = { m, wide ->
            val undo: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.AutoMirrored.Rounded.Undo, "Undo", active = goBack > 0, ready = !busy && now.past.isNotEmpty()) { undo() } }
            val light: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.Lightbulb, "Hint", active = thinking?.isActive == true && hint != null, ready = !busy) { help() } }
            val swap: @Composable (Modifier) -> Unit = { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !running && !gathered) }
            if (endless) ToolGrid(m, wide, undo, light,
                { ToolTile(it, Icons.Rounded.Shuffle, "New", active = asked == "new", ready = !busy) { sure("new", "Tap again for a new deal") { deal(Klondike.new(level, true, now.draw, Random.nextInt(1, 1_000_000), now.wins)) } } },
                { ToolTile(it, if (now.draw == 3) Icons.Rounded.Filter1 else Icons.Rounded.Filter3, if (now.draw == 3) "Turn 1" else "Turn 3", active = asked == "draw", ready = !busy) { sure("draw", "Tap again for a new deal that turns ${if (now.draw == 3) "one card" else "three cards"}") { deal(Klondike.new(level, true, 4 - now.draw, Random.nextInt(1, 1_000_000), now.wins)) } } }, swap)
            else ToolGrid(m, wide, undo, light, { ToolTile(it, Icons.Rounded.Replay, "Start over", active = asked == "again", ready = !busy && now.past.isNotEmpty()) { sure("again", "Tap again to start this deal over") { quiet(); line = emptyList(); now = Klondike.restart(now); store.playCardRiffle() } } }, swap)
        }
    ) { wide ->
        PatienceTable(
            game = now to gathered, plan = { size, d -> table = size; klondikePlan(now, size, d, wide, gathered) }, motion = motion, print = CardPrint.BIG, back = CardBack.ROYAL, baize = BaizeColour.GREEN,
            words = klondikeWords(now),
            pick = { p, i -> Klondike.pick(now, p.key, i) }, drop = { p, i, to -> Klondike.allowed(now, KlondikeMove(p.key, Klondike.pick(now, p.key, i), to.key)) },
            move = { p, i, to -> play(KlondikeMove(p.key, Klondike.pick(now, p.key, i), to.key)); store.playCardSnap() },
            tap = { p, i ->
                if (p.key == Klondike.STOCK) play(Klondike.turn)
                else if (i >= 0) { val m = Klondike.best(now, p.key, i); if (m != null) { store.playCardSlide(); play(m) } else if (Klondike.pick(now, p.key, i) > 0) { motion.shake(p.cards.drop(i)); store.playTap() } }
            },
            hint = hint, locked = busy, touched = { quiet() }, missed = { store.playCardSlide() },
            keys = { k -> when (k) { Key.Z, Key.Backspace -> { undo(); true }; Key.H -> { help(); true }; Key.Spacebar -> { if (!busy) { quiet(); play(Klondike.turn) }; true }; Key.F -> { if (Klondike.canFinish(now)) finish(); true }; else -> false } },
            entrance = if (saved != null) null else { plan -> enter(motion, plan, now, Klondike.STOCK); scope.launch { store.playCardRiffle(); repeat(9) { delay(105); store.playCardSlide() } } }
        )
        SparkLayer(sparks, Modifier.fillMaxSize())
        val ready = remember(now) { Klondike.canFinish(now) }
        if (ready && !busy) LookButton("Finish", Modifier.align(Alignment.BottomCenter).padding(bottom = 28.dp), Icons.Rounded.DoneAll) { finish() }
        Cheer(cheer)
    }
}

/** Dealt in rows from left to right, as by hand. */
private fun dealing(s: KlondikeState): Flight {
    val order = HashMap<Card, Int>(); var n = 0; for (r in 0..6) for (c in r..6) s.columns[c].getOrNull(r)?.let { order[it] = n++ }
    return Flight(-.10f) { c -> order[c]?.let { it * .036f } ?: 0f }
}
private fun enter(motion: CardMotion, plan: CardPlan, s: KlondikeState, stock: Int) {
    val from = plan.piles.first { it.key == stock }.at; val f = dealing(s); var z = 0
    for (c in s.columns.flatten().sortedByDescending { f.wait(it) }) motion.put(c, from, false, z++ + 30)
    motion.settle(plan.places(f.wait, f.bend), plan.cardW.toFloat())
}

/** Upright: homes and stock above the seven columns. Sideways: stock on the left, homes on the right, so the columns get the whole height. */
private fun klondikePlan(s: KlondikeState, size: Size, d: Density, wide: Boolean, gathered: Boolean): CardPlan = with(d) {
    val edge = (BaizeRim + 7.dp).toPx(); val w = size.width - 2 * edge; val h = size.height - 2 * edge
    val across = if (wide) 10.2f else 7f; val gap = if (wide) .11f else .075f
    val cw = minOf(w / (across + gap * (across - 1)), if (wide) h / (CARD_RATIO * 2.75f) else h / (CARD_RATIO * 3.9f), 132.dp.toPx()).toInt().coerceAtLeast(20)
    val ch = cw * CARD_RATIO; val step = if (wide) cw * (1 + gap) else minOf((w - cw) / 6f, cw * 1.22f); val left = if (wide) edge + (w - step * 9.2f - cw) / 2 else edge + (w - step * 6 - cw) / 2
    val homes: (Int) -> Offset; val stock: Offset; val waste: Offset; val columns: Offset; val fan: Offset
    if (wide) {
        stock = Offset(left, edge); waste = Offset(left, edge + ch * 1.10f); fan = Offset(0f, ch * .27f); columns = Offset(left + step * 1.1f, edge)
        homes = { i -> Offset(left + step * (8.2f + i % 2), edge + ch * 1.08f * (i / 2)) }
    } else {
        stock = Offset(left + step * 6, edge); waste = Offset(left + step * (if (s.draw == 3) 4f else 5f), edge); fan = Offset(step * .5f, 0f); columns = Offset(left, edge + ch * 1.15f)
        homes = { i -> Offset(left + step * i, edge) }
    }
    val room = size.height - edge - columns.y - ch
    val glyphs: (Int) -> DrawScope.(Offset) -> Unit = { i -> { c -> drawPip(i, c, cw * .52f, Color.White, alpha = .42f) } }
    val stockGlyph: DrawScope.(Offset) -> Unit = { c -> drawRecycle(c, cw * .22f) }
    if (gathered) return CardPlan(cw, listOf(Pile(Klondike.STOCK, stock, Cards.deck(), { false }) { packStep(it, cw) }) + List(4) { Pile(Klondike.HOME + it, homes(it), emptyList(), slot = glyphs(it)) })
    val shown = if (s.draw == 3) 3 else 1
    CardPlan(cw, buildList {
        add(Pile(Klondike.STOCK, stock, s.stock, { false }, stockGlyph) { packStep(it, cw) })
        add(Pile(Klondike.WASTE, waste, s.waste, slot = null) { i -> val k = (i - (s.waste.size - shown).coerceAtLeast(0)).coerceAtLeast(0); fan * k.toFloat() })
        for (i in 0..3) add(Pile(Klondike.HOME + i, homes(i), (1..s.homes[i]).map { Cards.of(it, i) }, slot = glyphs(i)))
        for (c in 0..6) {
            val cards = s.columns[c]; val hid = s.hidden[c]; var down = minOf(ch * .20f, room * .022f).coerceAtLeast(ch * .12f); var up = minOf(ch * .42f, room * .072f).coerceAtLeast(ch * .30f); val want = down * hid + up * (cards.size - 1 - hid).coerceAtLeast(0)
            // Long columns close up a little, the face-down cards first.
            if (want > room) { down = maxOf(ch * .07f, down - (want - room) / maxOf(hid, 1)); if (hid == 0) down = 0f; up = minOf(up, (room - down * hid) / (cards.size - 1 - hid).coerceAtLeast(1)) }
            add(Pile(Klondike.COLUMN + c, columns + Offset(step * c, 0f), cards, { it >= hid }, slot = {}, tall = ch * .7f, layer = 1) { i -> Offset(0f, if (i <= hid) down * i else down * hid + up * (i - hid)) })
        }
    })
}

private fun klondikeWords(s: KlondikeState) = buildString {
    append("Solitaire. ${s.home} of 52 cards home. Stock ${s.stock.size}. "); s.waste.lastOrNull()?.let { append("Open card ${it.words}. ") }
    s.columns.forEachIndexed { i, c -> append("Column ${i + 1}: "); if (c.isEmpty()) append("empty. ") else append("${s.hidden[i]} face down, ${c.drop(s.hidden[i]).joinToString { it.words }}. ") }
}

// ==================== HOW TO PLAY ====================

private fun ease(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
private fun between(a: Offset, b: Offset, k: Float) = a + (b - a) * k
private fun hump(k: Float) = sin(k * PI.toFloat())

internal val KlondikeGuide = listOf(
    GuidePage("Build down, red on black", "Lay a card on one that is one higher and of the other colour. Drag it, or just tap it.", 3.6f) { t, ink ->
        val a = artFor(size.width * .19f, ink); val x0 = size.width * .17f; val y0 = size.height * .20f; val gap = size.width * .235f; val k = ease(t, .7f, 1.4f)
        val turn = ease(t, 1.6f, 2.0f); val s = a.h * .30f
        drawCard(a, null, Offset(x0, y0), 0f); drawCard(a, Cards.of("KS"), Offset(x0, y0 + s * .5f)); drawCard(a, Cards.of("QH"), Offset(x0, y0 + s * 1.5f))
        drawCard(a, null, Offset(x0 + gap * 2, y0), 0f); drawCard(a, Cards.of("5D"), Offset(x0 + gap * 2, y0 + s * .5f), turn)
        val from = Offset(x0 + gap * 2, y0 + s); val to = Offset(x0, y0 + s * 2.5f); val at = between(from, to, k) - Offset(0f, hump(k) * a.h * .12f)
        drawCard(a, Cards.of("JC"), at, 1f, hump(k)); drawFinger(at + Offset(a.w * .5f, a.h * .62f), a.w * .9f, 1f - ease(t, 1.5f, 1.9f), pressed = t in .5f..1.4f)
    },
    GuidePage("Bring all suits home", "The four places at the top start with an ace and end with a king. Fill them to win.", 3.4f) { t, ink ->
        val a = artFor(size.width * .18f, ink); val gap = size.width * .215f; val x0 = (size.width - gap * 3 - a.w) / 2; val y0 = size.height * .10f
        for (i in 0..3) drawSlot(Offset(x0 + gap * i, y0), a) { drawPip(i, it, a.w * .5f, Color.White, alpha = .6f) }
        listOf("AS", "AH", "2H", "AD", "3H").forEachIndexed { i, n -> val c = Cards.of(n); val k = ease(t, .3f + i * .42f, .8f + i * .42f); val from = Offset(size.width * (.14f + .145f * i), size.height * .62f); val to = Offset(x0 + gap * c.suit, y0); drawCard(a, c, between(from, to, k) + Offset(-hump(k) * a.w * .3f, 0f), 1f, hump(k), hump(k) * 8f) }
    },
    GuidePage("Turn over new cards", "Stuck? Tap the pack. Early levels turn one card at a time, later ones three.", 3.4f) { t, ink ->
        val a = artFor(size.width * .25f, ink); val y = size.height * .22f; val deck = Offset(size.width * .66f, y)
        for (i in 0..3) drawCard(a, null, deck - Offset(0f, i * a.h * .012f), 0f)
        listOf("9C", "4H", "KD").forEachIndexed { i, n -> val k = ease(t, .7f + i * .16f, 1.2f + i * .16f); if (k > 0f) drawCard(a, Cards.of(n), between(deck, Offset(size.width * (.10f + .13f * i), y), k), k, hump(k) * .7f) }
        drawFinger(deck + Offset(a.w * .5f, a.h * .55f), a.w * .75f, 1f - ease(t, 1.3f, 1.7f), pressed = t in .45f..1.0f)
    },
    GuidePage("Every deal can be won", "Undo as often as you like. The hint knows a way to the end, or tells you how far to go back.", 3.2f) { t, ink ->
        val a = artFor(size.width * .20f, ink); val c = Offset(size.width / 2, size.height * .50f); val k = ease(t, .2f, 1.0f)
        listOf("KS", "KH", "KC", "KD").forEachIndexed { i, n -> val q = (i - 1.5f); drawCard(a, Cards.of(n), Offset(c.x - a.w / 2 + q * a.w * .78f * k, c.y - a.h / 2 + q * q * a.h * .045f * k), 1f, .2f, q * 9f * k) }
        val s = ease(t, 1.1f, 1.5f); if (s > 0f) for (i in 0..8) { val at = Offset(size.width * (.10f + i * .10f), size.height * (.09f + .07f * ((i * 5) % 3)) - 10f * s); drawCookieStar(at, a.w * (.10f + .05f * (i % 3)) * s, i * 20f + t * 30f, true) }
    }
)

/** Columns with their backs, as everyone knows the game. */
internal fun DrawScope.klondikeCover(ink: TextMeasurer) {
    val u = minOf(size.width * .86f, size.height * .86f); val a = artFor(u * .40f, ink); val c = center; val s = a.h * .17f
    listOf("AD", "QH", "KS").forEachIndexed { i, n ->
        val x = c.x + (i - 1) * a.w * 1.12f - a.w / 2; val y = c.y - a.h * .5f - s * i * .5f
        for (k in 0 until i + 1) drawCard(a, null, Offset(x, y + s * k * .72f), 0f); drawCard(a, Cards.of(n), Offset(x, y + s * (i + 1) * .72f), tilt = 0f, lift = .25f)
    }
}
