package com.topgames.ui.games

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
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
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

@Composable
internal fun SpiderGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { SpiderTable(game, state, store, endless) }
}

private const val STOCK = 10
private const val DONE = 11
private fun suitsWord(n: Int) = when (n) { 1 -> "one suit"; 2 -> "two suits"; else -> "four suits" }

@Composable
private fun SpiderTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<SpiderState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.columns.size == 10 }
    var now by remember(session) { mutableStateOf(saved ?: if (state.dailyModeActive) Spider.new(level, deal = currentEpochDay().toInt()) else if (endless) Spider.new(level, true, 1, Random.nextInt(1, 1_000_000)) else Spider.new(level)) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current
    val motion = remember(session) { CardMotion() }; val sparks = remember(session) { Sparks() }
    var hint by remember(session) { mutableStateOf<CardHint?>(null) }; var thinking by remember(session) { mutableStateOf<Job?>(null) }; var goBack by remember(session) { mutableStateOf(0) }
    // A whole way to the end, once a hint has found one. It stays good as long as it is followed.
    var line by remember(session) { mutableStateOf<List<SpiderMove>>(emptyList()) }
    var gathered by remember(session) { mutableStateOf(false) }; var asked by remember(session) { mutableStateOf("") }
    var cheer by remember(session) { mutableStateOf<String?>(null) }; var table by remember(session) { mutableStateOf(Size.Zero) }
    val ready = Spider.ready(now) >= 0; val won = Spider.won(now); val busy = gathered || won || finished
    LaunchedEffect(motion) { motion.landed = { store.playCardSnap() } }

    fun quiet() { thinking?.cancel(); hint = null; goBack = 0; asked = "" }
    fun play(m: SpiderMove) {
        if (!Spider.allowed(now, m)) return
        line = if (line.firstOrNull() == m) line.drop(1) else emptyList()
        if (m == Spider.Deal) { val row = now.stock.takeLast(10).reversed(); motion.next = Flight(-.08f) { c -> row.indexOf(c).coerceAtLeast(0) * .055f }; scope.launch { repeat(5) { store.playCardSlide(); delay(110) } } }
        now = Spider.play(now, m)
    }
    fun deal(next: SpiderState) {
        quiet(); line = emptyList(); scope.launch {
            gathered = true; store.playCardRiffle(); delay(600)
            now = next; motion.next = dealing(next); gathered = false; launch { repeat(10) { delay(if (it == 0) 60 else 110); store.playCardSlide() } }
        }
    }
    // A whole run, king to ace, flies off the table by itself.
    LaunchedEffect(session, now.columns, gathered) {
        if (gathered || Spider.ready(now) < 0) return@LaunchedEffect
        delay(380); val run = now.columns[Spider.ready(now)].takeLast(13)
        motion.next = Flight(.10f) { c -> if (c in run) (c.rank - 1) * .045f else 0f }; now = Spider.collect(now); val n = now.done.size
        scope.launch { repeat(7) { store.playCardSlide(); delay(88) }; store.playClip("marimba_win_note.wav", (n * 2).coerceAtMost(14), .35f); haptic.performHapticFeedback(HapticFeedbackType.LongPress); motion.at(run.first())?.let { sparks.burst(it + Offset(table.width * .05f, table.width * .06f), Color(0xFFFFE9A8), table.width * .05f, 14, 1f) } }
        if (n < 8) scope.launch { cheer = if (n == 7) "One more!" else "Run complete!"; delay(1100); cheer = null }
    }
    LaunchedEffect(session, won) {
        if (!won) return@LaunchedEffect
        quiet(); delay(1150); motion.cascade((12 downTo 0).flatMap { r -> now.done.map { it[12 - r] } }, table, now.deal)
        haptic.performHapticFeedback(HapticFeedbackType.LongPress); launch { repeat(10) { store.playCardSlide(); delay(170) } }
        if (endless) {
            val wins = now.wins + 1; store.updateVaultBestScore(game, wins); cheer = if (wins == 1) "First win!" else "$wins wins!"; store.playEffect(FoleyEffect.SUGAR_WIN); delay(3000); cheer = null
            deal(Spider.new(level, true, now.suits, Random.nextInt(1, 1_000_000), wins))
        } else { delay(2400); finished = true; store.recordVaultWin(game, Spider.points(now), "Level $level done!", Spider.stars(now)) }
    }
    fun sure(what: String, words: String, act: () -> Unit) { if (now.moves == 0 || asked == what) act() else { asked = what; store.showToast(words); scope.launch { delay(3200); if (asked == what) asked = "" } } }
    fun undo() { if (busy || ready || now.past.isEmpty()) return; val left = goBack - 1; quiet(); line = emptyList(); goBack = left.coerceAtLeast(0); now = Spider.undo(now); store.playCardSlide() }
    fun stock() {
        if (busy || ready) return; quiet()
        if (now.stock.isEmpty()) return
        if (Spider.allowed(now, Spider.Deal)) play(Spider.Deal) else { store.showToast("Put a card on every empty column first."); motion.shake(now.stock.takeLast(1)); store.playTap() }
    }
    fun help() {
        if (busy || ready || thinking?.isActive == true) return
        quiet(); thinking = scope.launch {
            val h = line.firstOrNull()?.let { SpiderHelp(it, line) } ?: withContext(Dispatchers.Default) { SpiderHints.help(now) }
            line = h.line
            val m = h.move
            if (m == null && h.back <= 0) {
                store.showToast("No suggestion yet. Try a different move.")
                return@launch
            }
            now = now.copy(hints = now.hints + 1)
            if (m == null) { goBack = h.back; store.showToast("Nothing useful left here. Go back ${h.back} ${if (h.back == 1) "move" else "moves"}."); return@launch }
            hint = if (m == Spider.Deal) CardHint(now.stock.takeLast(10).toSet(), STOCK) else CardHint(now.columns[m.from].takeLast(m.count).toSet(), m.to)
            store.playTap(); delay(2800); hint = null
        }
    }

    CardRoom(
        top = { m, wide -> SlimGoal(m, "${if (endless) "Endless" else "Level $level"} · ${suitsWord(now.suits)}", now.done.size / 8f, listOf("runs" to "${now.done.size}/8", if (endless) "won" to "${now.wins}" else "moves" to "${now.moves}"), wide) },
        tools = { m, wide ->
            val undo: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.AutoMirrored.Rounded.Undo, "Undo", active = goBack > 0, ready = !busy && !ready && now.past.isNotEmpty()) { undo() } }
            val light: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.Lightbulb, if (thinking?.isActive == true && hint == null) "Looking" else "Hint", active = thinking?.isActive == true, ready = !busy && !ready) { help() } }
            val swap: @Composable (Modifier) -> Unit = { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !gathered) }
            val nextSuits = when (now.suits) { 1 -> 2; 2 -> 4; else -> 1 }
            if (endless) ToolGrid(m, wide, undo, light,
                { ToolTile(it, Icons.Rounded.Shuffle, "New", active = asked == "new", ready = !busy) { sure("new", "Tap again for a new deal") { deal(Spider.new(level, true, now.suits, Random.nextInt(1, 1_000_000), now.wins)) } } },
                { ToolTile(it, Icons.Rounded.Layers, if (nextSuits == 1) "1 suit" else "$nextSuits suits", active = asked == "suits", ready = !busy) { sure("suits", "Tap again for a new deal with ${suitsWord(nextSuits)}") { deal(Spider.new(level, true, nextSuits, Random.nextInt(1, 1_000_000), now.wins)) } } }, swap)
            else ToolGrid(m, wide, undo, light, { ToolTile(it, Icons.Rounded.Replay, "Start over", active = asked == "again", ready = !busy && !ready && now.past.isNotEmpty()) { sure("again", "Tap again to start this deal over") { quiet(); line = emptyList(); now = Spider.restart(now); store.playCardRiffle() } } }, swap)
        }
    ) { wide ->
        PatienceTable(
            game = now to gathered, plan = { size, d -> table = size; spiderPlan(now, size, d, wide, gathered) }, motion = motion, print = CardPrint.NARROW, back = CardBack.GARNET, baize = BaizeColour.BLUE,
            words = spiderWords(now),
            pick = { p, i -> if (p.key < STOCK) Spider.pick(now, p.key, i) else 0 }, drop = { p, i, to -> to.key < STOCK && Spider.allowed(now, SpiderMove(p.key, Spider.pick(now, p.key, i), to.key)) },
            move = { p, i, to -> play(SpiderMove(p.key, Spider.pick(now, p.key, i), to.key)); store.playCardSnap() },
            tap = { p, i ->
                if (p.key == STOCK) stock()
                else if (p.key < STOCK && i >= 0) { val m = Spider.best(now, p.key, i); if (m != null) { store.playCardSlide(); play(m) } else if (i >= now.hidden[p.key]) { motion.shake(p.cards.drop(i)); store.playTap()
                    if (level <= 2) store.showToast("Move onto the next higher rank or an empty column.") } }
            },
            hint = hint, locked = busy || ready, touched = { quiet() }, missed = { store.playCardSlide() },
            keys = { k -> when (k) { Key.Z, Key.Backspace -> { undo(); true }; Key.H -> { help(); true }; Key.Spacebar -> { stock(); true }; else -> false } },
            entrance = if (saved != null) null else { plan -> enter(motion, plan, now); scope.launch { store.playCardRiffle(); repeat(10) { delay(110); store.playCardSlide() } } }
        )
        SparkLayer(sparks, Modifier.fillMaxSize())
        Cheer(cheer)
    }
}

private fun dealing(s: SpiderState): Flight {
    val order = HashMap<Card, Int>(); var n = 0; for (r in 0..5) for (c in 0..9) s.columns[c].getOrNull(r)?.let { order[it] = n++ }
    return Flight(-.08f) { c -> order[c]?.let { it * .021f } ?: 0f }
}
private fun enter(motion: CardMotion, plan: CardPlan, s: SpiderState) {
    val from = plan.piles.first { it.key == STOCK }.at; val f = dealing(s); var z = 0
    for (c in s.columns.flatten().sortedByDescending { f.wait(it) }) motion.put(c, from, false, z++ + 60)
    motion.settle(plan.places(f.wait, f.bend), plan.cardW.toFloat())
}

/** Upright: finished runs and stock above the ten columns. Sideways: both in a column at the right, so the cards get the whole height. */
private fun spiderPlan(s: SpiderState, size: Size, d: Density, wide: Boolean, gathered: Boolean): CardPlan = with(d) {
    val edge = (BaizeRim + (if (wide) 8.dp else 4.dp)).toPx(); val w = size.width - 2 * edge; val across = if (wide) 11.3f else 10f; val gap = if (wide) .09f else .045f
    val cw = minOf(w / (across + gap * (across - 1)), size.height / (CARD_RATIO * (if (wide) 3.0f else 5f)), 118.dp.toPx()).toInt().coerceAtLeast(14); val ch = cw * CARD_RATIO
    val step = if (wide) cw * (1 + gap) else minOf((w - cw) / 9f, cw * 1.14f); val left = edge + (w - step * (if (wide) 10.3f else 9f) - cw) / 2; val top = (BaizeRim + 8.dp).toPx()
    val stock: Offset; val fan: Offset; val done: (Int) -> Offset; val columns: Offset
    if (wide) { val x = left + step * 10.3f; stock = Offset(x, top); fan = Offset(0f, ch * .10f); done = { i -> Offset(x, top + ch * 1.62f + i * minOf(ch * .24f, (size.height - 2 * top - ch * 2.62f) / 7f)) }; columns = Offset(left, top) }
    else { stock = Offset(left + step * 9, top); fan = Offset(-cw * .30f, 0f); done = { i -> Offset(left + i * cw * .46f, top) }; columns = Offset(left, top + ch + 10.dp.toPx()) }
    val room = size.height - top - columns.y - ch
    val packets: (Int) -> Offset = { i -> fan * (i / 10).toFloat() }
    if (gathered) return CardPlan(cw, listOf(Pile(STOCK, stock, (s.columns.flatten() + s.done.flatten() + s.stock), { false })))
    CardPlan(cw, buildList {
        add(Pile(STOCK, stock, s.stock, { false }, if (s.stock.isEmpty()) ({}) else null, step = packets))
        if (s.done.isEmpty()) add(Pile(DONE, done(0), emptyList(), slot = { c -> drawPip(0, c, cw * .5f, Color.White, alpha = .35f) }))
        s.done.forEachIndexed { i, run -> add(Pile(DONE + i, done(i), run.reversed())) }
        for (c in 0..9) {
            val cards = s.columns[c]; val hid = s.hidden[c]; val open = (cards.size - 1 - hid).coerceAtLeast(0); var down = minOf(ch * .22f, room * .025f).coerceAtLeast(ch * .12f); var up = minOf(ch * .56f, room * .070f).coerceAtLeast(ch * .34f); val want = down * hid + up * open
            if (want > room) { down = if (hid == 0) 0f else maxOf(ch * .07f, down - (want - room) / hid); up = minOf(up, (room - down * hid) / open.coerceAtLeast(1)) }
            add(Pile(c, columns + Offset(step * c, 0f), cards, { it >= hid }, slot = {}, tall = ch * .8f, layer = 1) { i -> Offset(0f, if (i <= hid) down * i else down * hid + up * (i - hid)) })
        }
    })
}

private fun spiderWords(s: SpiderState) = buildString {
    append("Spider. ${s.done.size} of 8 runs done. ${s.stock.size / 10} rows of new cards left. ")
    s.columns.forEachIndexed { i, c -> append("Column ${i + 1}: "); if (c.isEmpty()) append("empty. ") else append("${s.hidden[i]} face down, ${c.drop(s.hidden[i]).joinToString { it.words }}. ") }
}

// ==================== HOW TO PLAY ====================

private fun ease(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
private fun between(a: Offset, b: Offset, k: Float) = a + (b - a) * k
private fun hump(k: Float) = sin(k * PI.toFloat())
private fun DrawScope.cardFor(w: Float, ink: TextMeasurer) = artFor(w, ink, CardPrint.BIG, CardBack.GARNET)

internal val SpiderGuide = listOf(
    GuidePage("Build downwards", "Lay a card on one that is one higher. Any suit will do. Drag it, or just tap it.", 3.4f) { t, ink ->
        val a = cardFor(size.width * .19f, ink); val x = size.width * .18f; val y = size.height * .20f; val gap = size.width * .44f; val s = a.h * .32f; val k = ease(t, .7f, 1.4f)
        drawCard(a, null, Offset(x, y), 0f); drawCard(a, Cards.of("9S"), Offset(x, y + s * .5f)); drawCard(a, null, Offset(x + gap, y), 0f); drawCard(a, Cards.of("QH"), Offset(x + gap, y + s * .5f), ease(t, 1.6f, 2f))
        val at = between(Offset(x + gap, y + s), Offset(x, y + s * 1.5f), k) - Offset(0f, hump(k) * a.h * .14f); drawCard(a, Cards.of("8H"), at, 1f, hump(k)); drawFinger(at + Offset(a.w * .5f, a.h * .62f), a.w * .9f, 1f - ease(t, 1.5f, 1.9f), pressed = t in .5f..1.4f)
    },
    GuidePage("Suits move together", "Cards of the same suit in order travel as one. So match suits when you can.", 3.4f) { t, ink ->
        val a = cardFor(size.width * .19f, ink); val x = size.width * .18f; val y = size.height * .12f; val gap = size.width * .44f; val s = a.h * .32f; val k = ease(t, .7f, 1.5f)
        drawCard(a, Cards.of("9S"), Offset(x, y)); val from = Offset(x + gap, y + s); val at = between(from, Offset(x, y + s), k) - Offset(0f, hump(k) * a.h * .14f); drawCard(a, Cards.of("KH"), Offset(x + gap, y))
        listOf("8S", "7S", "6S").forEachIndexed { i, n -> val p = at + Offset(0f, s * i); drawCardGlow(a, p, .7f * (1f - k)); drawCard(a, Cards.of(n), p, 1f, hump(k) * .8f) }
        drawFinger(at + Offset(a.w * .5f, a.h * .2f), a.w * .9f, 1f - ease(t, 1.6f, 2f), pressed = t in .5f..1.5f)
    },
    GuidePage("King to ace flies away", "A whole run of one suit leaves the table. Clear all eight runs to win.", 3.6f) { t, ink ->
        val a = cardFor(size.width * .19f, ink); val x = size.width * .62f; val y = size.height * .07f; val s = a.h * .135f; val home = Offset(size.width * .16f, size.height * .22f)
        drawSlot(home, a) { drawPip(0, it, a.w * .5f, Color.White, alpha = .6f) }
        val ks = (13 downTo 1).map { r -> r to ease(t, .6f + (r - 1) * .07f, 1.05f + (r - 1) * .07f) }
        for ((r, k) in ks.filter { it.second <= 0f }) drawCard(a, Cards.of(r, 0), Offset(x, y + s * (13 - r)))
        for ((r, k) in ks.filter { it.second > 0f }.reversed()) drawCard(a, Cards.of(r, 0), between(Offset(x, y + s * (13 - r)), home, k) - Offset(0f, hump(k) * a.h * .3f), 1f, hump(k) * .8f, hump(k) * -8f)
        val g = ease(t, 2.0f, 2.4f) * (1f - ease(t, 3.1f, 3.5f)); if (g > 0f) for (i in 0..5) { val b = i * PI.toFloat() / 3 + .3f; drawCookieStar(home + Offset(a.w / 2 + cos(b) * a.w * .95f * g, a.h / 2 + sin(b) * a.h * .78f * g), a.w * .13f * g, t * 40f, true) }
    },
    GuidePage("Deal ten more", "Nothing left to do? Tap the pack for a new card on every column. No column may be empty.", 3.2f) { t, ink ->
        val a = cardFor(size.width * .145f, ink); val x = size.width * .08f; val step = size.width * .172f; val y = size.height * .52f; val deck = Offset(size.width * .72f, size.height * .12f)
        for (i in 0..2) drawCard(a, null, deck - Offset(a.w * .3f * i, 0f), 0f)
        listOf("7S", "JH", "4S", "9H", "QS").forEachIndexed { i, n -> drawCard(a, Cards.of(n), Offset(x + step * i, y)) }
        listOf("KS", "5H", "3S", "8S", "2H").forEachIndexed { i, n -> val k = ease(t, .7f + i * .13f, 1.15f + i * .13f); if (k > 0f) drawCard(a, Cards.of(n), between(deck - Offset(a.w * .6f, 0f), Offset(x + step * i, y + a.h * .32f), k), k, hump(k) * .6f) }
        drawFinger(deck + Offset(a.w * .3f, a.h * .55f), a.w * .9f, 1f - ease(t, 1.2f, 1.6f), pressed = t in .4f..1f)
    }
)

/** A fan of spades and the little spider the game is named after. */
internal fun DrawScope.spiderCover(ink: TextMeasurer) {
    val u = minOf(size.width, size.height); val a = cardFor(u * .34f, ink); val c = Offset(center.x, center.y + u * .10f)
    listOf("KS", "QS", "JS", "TS").forEachIndexed { i, n -> val q = i - 1.5f; drawCard(a, Cards.of(n), Offset(c.x - a.w / 2 + q * a.w * .52f, c.y - a.h / 2 + q * q * a.h * .045f), 1f, .2f, q * 9f) }
    spider(Offset(c.x + u * .27f, c.y - u * .30f), u * .085f, c.y - u * .62f)
}

private fun DrawScope.spider(c: Offset, r: Float, ceiling: Float) {
    drawLine(Color.White.copy(alpha = .85f), Offset(c.x, ceiling), c, r * .09f)
    val leg = Stroke(r * .17f, cap = StrokeCap.Round); val skin = Color(0xFF3A2747)
    for (side in listOf(-1f, 1f)) for (i in 0..3) { val y = (i - 1.5f) * r * .42f; drawPath(Path().apply { moveTo(c.x + side * r * .7f, c.y + y * .7f); quadraticTo(c.x + side * r * 1.45f, c.y + y - r * .75f, c.x + side * r * 1.85f, c.y + y * 1.35f + r * .25f) }, skin, style = leg) }
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF8D63A8), Color(0xFF4C2F61)), c - Offset(r * .35f, r * .4f), r * 1.5f), r, c)
    for (side in listOf(-1f, 1f)) { val e = c + Offset(side * r * .36f, r * .02f); drawCircle(Color.White, r * .29f, e); drawCircle(Color(0xFF1E1226), r * .15f, e + Offset(0f, r * .06f)); drawCircle(Color.White, r * .05f, e + Offset(r * .05f, 0f)) }
    drawArc(Color.White, 25f, 130f, false, c + Offset(-r * .26f, r * .24f), Size(r * .52f, r * .36f), style = Stroke(r * .08f, cap = StrokeCap.Round))
}
