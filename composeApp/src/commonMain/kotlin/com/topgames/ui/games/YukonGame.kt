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
import androidx.compose.ui.graphics.BlendMode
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

@Composable
internal fun YukonGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { YukonTable(game, state, store, endless) }
}

@Composable
private fun YukonTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<YukonState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.columns.size == 7 && it.columns.sumOf { c -> c.size } + it.home == 52 }
    var now by remember(session) { mutableStateOf(saved ?: Yukon.new(level, endless, if (state.dailyModeActive) currentEpochDay().toInt() else if (endless) Random.nextInt(1, 1_000_000) else level)) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current
    val motion = remember(session) { CardMotion() }; val sparks = remember(session) { Sparks() }
    var hint by remember(session) { mutableStateOf<CardHint?>(null) }; var thinking by remember(session) { mutableStateOf<Job?>(null) }; var goBack by remember(session) { mutableStateOf(0) }
    // A whole way to the end, once a hint has found one. It stays good as long as it is followed.
    var line by remember(session) { mutableStateOf<List<YukonMove>>(emptyList()) }
    var running by remember(session) { mutableStateOf(false) }; var gathered by remember(session) { mutableStateOf(false) }; var asked by remember(session) { mutableStateOf("") }
    var cheer by remember(session) { mutableStateOf<String?>(null) }; var streak by remember(session) { mutableStateOf(0) }; var table by remember(session) { mutableStateOf(Size.Zero) }
    var layout by remember(session) { mutableStateOf<CardPlan?>(null) }
    val won = Yukon.won(now); val busy = running || gathered || won || finished
    LaunchedEffect(motion) { motion.landed = { store.playCardSnap() } }

    fun quiet() { thinking?.cancel(); hint = null; goBack = 0; asked = "" }
    fun play(m: YukonMove, fast: Boolean = false) {
        if (!Yukon.allowed(now, m)) return
        line = if (line.firstOrNull() == m) line.drop(1) else emptyList()
        val before = now
        // A long group travels as one, each card a breath after the one under it.
        if (m.count > 1) { val cards = now.columns[m.from - Yukon.COLUMN].takeLast(m.count); motion.next = Flight { c -> val i = cards.indexOf(c); if (i < 0) 0f else i * .016f } }
        now = Yukon.play(now, m)
        if (!Yukon.isHome(m.from) && m.from >= Yukon.COLUMN && now.hidden[m.from - Yukon.COLUMN] < before.hidden[m.from - Yukon.COLUMN]) store.playClip("card_flip_snap_02.wav", 0, .5f)
        if (Yukon.isHome(m.to)) {
            val c = Yukon.top(now, m.to)!!; val step = streak++
            scope.launch { tablePause(if (fast) 170 else 210); motion.at(c)?.let { at -> val w = layout?.cardW?.toFloat() ?: (table.width * .12f); sparks.burst(at + Offset(w * .5f, w * .6f), if (c.red) Color(0xFFFFC0B0) else Color(0xFFDDF7FF), w * .45f, if (fast) 4 else 8, .8f) }; store.playClip("marimba_win_note.wav", step.coerceAtMost(14), .20f) }
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        } else streak = 0
    }
    fun deal(next: YukonState) {
        quiet(); line = emptyList(); scope.launch {
            gathered = true; store.playCardRiffle(); tablePause(560)
            now = next; motion.next = yukonDealing(next); gathered = false; launch { repeat(10) { tablePause(if (it == 0) 60 else 100); store.playCardSlide() } }
        }
    }
    LaunchedEffect(session, won) {
        if (!won) return@LaunchedEffect
        quiet(); tablePause(520); motion.cascade((13 downTo 1).flatMap { r -> (0..3).map { Cards.of(r, it) } }, table, now.deal)
        haptic.performHapticFeedback(HapticFeedbackType.LongPress); launch { repeat(8) { store.playCardSlide(); tablePause(170) } }
        if (endless) {
            val wins = now.wins + 1; store.updateVaultBestScore(game, wins); cheer = if (wins == 1) "First win!" else "$wins wins!"; store.playEffect(FoleyEffect.SUGAR_WIN); tablePause(2400); cheer = null
            deal(Yukon.new(level, true, Random.nextInt(1, 1_000_000), wins))
        } else { store.playEffect(FoleyEffect.SUGAR_WIN); tablePause(1900); finished = true; store.recordVaultWin(game, Yukon.points(now), "Level $level done!", Yukon.stars(now)) }
    }
    // Asks once more before throwing away a game that has begun.
    fun sure(what: String, words: String, act: () -> Unit) { if (now.moves == 0 || asked == what) act() else { asked = what; store.showToast(words); scope.launch { tablePause(3200); if (asked == what) asked = "" } } }
    fun undo() { if (busy || now.past.isEmpty()) return; val left = goBack - 1; quiet(); line = emptyList(); goBack = left.coerceAtLeast(0); now = Yukon.undo(now); streak = 0; store.playCardSlide() }
    fun help() {
        if (busy || thinking?.isActive == true) return
        quiet(); thinking = scope.launch {
            val h = line.firstOrNull()?.let { YukonHelp(it, line = line) } ?: withContext(Dispatchers.Default) { YukonHints.help(now) }
            now = now.copy(hints = now.hints + 1); line = h.line; val m = h.move
            if (m == null) { goBack = h.back; store.showToast(if (h.back > 0) "It can't be won from here. Go back ${h.back} ${if (h.back == 1) "move" else "moves"}." else "Start this deal again."); return@launch }
            hint = CardHint(if (Yukon.isHome(m.from)) setOfNotNull(Yukon.top(now, m.from)) else now.columns[m.from - Yukon.COLUMN].takeLast(m.count).toSet(), m.to)
            store.playTap(); tablePause(2800); hint = null
        }
    }
    fun finish() { val all = Yukon.finishing(now); if (busy || all == null) return; quiet(); running = true; scope.launch { for (m in all) { play(m, true); store.playCardSlide(); tablePause(85) }; running = false } }

    CardRoom(
        top = { m, wide -> SlimGoal(m, if (endless) "Endless" else "Level $level", now.home / 52f, listOf("home" to "${now.home}/52", if (endless) "won" to "${now.wins}" else "moves" to "${now.moves}"), wide) },
        tools = { m, wide ->
            val undo: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.AutoMirrored.Rounded.Undo, "Undo", active = goBack > 0, ready = !busy && now.past.isNotEmpty()) { undo() } }
            val light: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.Lightbulb, "Hint", active = thinking?.isActive == true && hint != null, ready = !busy) { help() } }
            val swap: @Composable (Modifier) -> Unit = { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !running && !gathered) }
            if (endless) ToolGrid(m, wide, undo, light, { ToolTile(it, Icons.Rounded.Shuffle, "New deal", active = asked == "new", ready = !busy) { sure("new", "Tap again for a new deal") { deal(Yukon.new(level, true, Random.nextInt(1, 1_000_000), now.wins)) } } }, swap)
            else ToolGrid(m, wide, undo, light, { ToolTile(it, Icons.Rounded.Replay, "Start over", active = asked == "again", ready = !busy && now.past.isNotEmpty()) { sure("again", "Tap again to start this deal over") { quiet(); line = emptyList(); now = Yukon.restart(now); store.playCardRiffle() } } }, swap)
        }
    ) { wide ->
        PatienceTable(
            game = now to gathered, plan = { size, d -> table = size; yukonPlan(now, size, d, wide, gathered).also { layout = it } }, motion = motion, print = CardPrint.BIG, back = CardBack.GARNET, baize = BaizeColour.TEAL,
            words = yukonWords(now),
            pick = { p, i -> Yukon.pick(now, p.key, i) }, drop = { p, i, to -> Yukon.allowed(now, YukonMove(p.key, Yukon.pick(now, p.key, i), to.key)) },
            move = { p, i, to -> play(YukonMove(p.key, Yukon.pick(now, p.key, i), to.key)); store.playCardSnap() },
            tap = { p, i -> if (i >= 0) { val m = Yukon.best(now, p.key, i); if (m != null) { store.playCardSlide(); play(m) } else if (Yukon.pick(now, p.key, i) > 0) { motion.shake(p.cards.drop(i)); store.playTap() } } },
            hint = hint, locked = busy, touched = { quiet() }, missed = { store.playCardSlide() },
            keys = { k -> when (k) { Key.Z, Key.Backspace -> { undo(); true }; Key.H -> { help(); true }; Key.F -> { finish(); true }; else -> false } },
            entrance = if (saved != null) null else { plan -> yukonEnter(motion, plan, now, table); scope.launch { store.playCardRiffle(); repeat(10) { tablePause(100); store.playCardSlide() } } },
            cloth = { plan -> YukonCloth(plan) }
        )
        SparkLayer(sparks, Modifier.fillMaxSize())
        val ready = remember(now) { Yukon.canFinish(now) }
        if (ready && !busy) LookButton("Finish", Modifier.align(Alignment.BottomCenter).padding(bottom = 28.dp), Icons.Rounded.DoneAll) { finish() }
        Cheer(cheer)
    }
}

/** Dealt row by row from left to right, as by hand. */
private fun yukonDealing(s: YukonState): Flight {
    val order = HashMap<Card, Int>(); var n = 0; for (r in 0..10) for (c in 0..6) s.columns[c].getOrNull(r)?.let { order[it] = n++ }
    return Flight(-.08f) { c -> order[c]?.let { it * .020f } ?: 0f }
}
private fun yukonEnter(motion: CardMotion, plan: CardPlan, s: YukonState, size: Size) {
    val from = Offset(size.width / 2 - plan.cardW / 2f, size.height + plan.cardH * .2f); val f = yukonDealing(s); var z = 0
    for (c in s.columns.flatten().sortedByDescending { f.wait(it) }) motion.put(c, from, false, z++ + 30)
    motion.settle(plan.places(f.wait, f.bend), plan.cardW.toFloat())
}

/** Upright: the four homes above the seven columns. Sideways: homes in a block on the right, so the columns get the whole height. */
private fun yukonPlan(s: YukonState, size: Size, d: Density, wide: Boolean, gathered: Boolean): CardPlan = with(d) {
    val edge = (BaizeRim + 7.dp).toPx(); val w = size.width - 2 * edge; val h = size.height - 2 * edge
    val across = if (wide) 9.6f else 7f; val gap = if (wide) .10f else .07f
    val cw = minOf(w / (across + gap * (across - 1)), if (wide) h / (CARD_RATIO * 3.0f) else h / (CARD_RATIO * 4.3f), 132.dp.toPx()).toInt().coerceAtLeast(20)
    val ch = cw * CARD_RATIO; val step = if (wide) cw * (1 + gap) else minOf((w - cw) / 6f, cw * 1.2f)
    val left = if (wide) edge + (w - step * 8.6f - cw) / 2 else edge + (w - step * 6 - cw) / 2
    val homes: (Int) -> Offset; val columns: Offset
    if (wide) { columns = Offset(left, edge); homes = { i -> Offset(left + step * (7.6f + i % 2), edge + ch * 1.08f * (i / 2) + ch * .1f) } }
    else { columns = Offset(left, edge + ch * 1.16f); homes = { i -> Offset(left + step * (1.5f + i), edge) } }
    val room = size.height - edge - columns.y - ch
    val glyphs: (Int) -> DrawScope.(Offset) -> Unit = { i -> { c -> drawPip(i, c, cw * .52f, Color.White, alpha = .42f) } }
    if (gathered) return CardPlan(cw, listOf(Pile(-1, Offset(size.width / 2 - cw / 2f, size.height * .55f), Cards.deck(), { false }) { packStep(it, cw) }) + List(4) { Pile(Yukon.HOME + it, homes(it), emptyList(), slot = glyphs(it)) })
    CardPlan(cw, buildList {
        for (i in 0..3) add(Pile(Yukon.HOME + i, homes(i), (1..s.homes[i]).map { Cards.of(it, i) }, slot = glyphs(i)))
        for (c in 0..6) {
            val cards = s.columns[c]; val hid = s.hidden[c]; var down = minOf(ch * .17f, room * .03f).coerceAtLeast(ch * .10f); var up = minOf(ch * .40f, room * .075f).coerceAtLeast(ch * .26f); val want = down * hid + up * (cards.size - 1 - hid).coerceAtLeast(0)
            // Long columns close up a little, the face-down cards first.
            if (want > room) { down = maxOf(ch * .06f, down - (want - room) / maxOf(hid, 1)); if (hid == 0) down = 0f; up = minOf(up, (room - down * hid) / (cards.size - 1 - hid).coerceAtLeast(1)) }
            add(Pile(Yukon.COLUMN + c, columns + Offset(step * c, 0f), cards, { it >= hid }, slot = { m -> yukonKingMark(m, cw * .26f) }, tall = ch * .7f, layer = 1) { i -> Offset(0f, if (i <= hid) down * i else down * hid + up * (i - hid)) })
        }
    })
}

/** An empty column takes a king: a small crown pressed into the cloth. */
private fun DrawScope.yukonKingMark(c: Offset, r: Float) {
    val p = Path().apply { moveTo(c.x - r, c.y + r * .5f); lineTo(c.x - r, c.y - r * .35f); lineTo(c.x - r * .5f, c.y + r * .05f); lineTo(c.x, c.y - r * .6f); lineTo(c.x + r * .5f, c.y + r * .05f); lineTo(c.x + r, c.y - r * .35f); lineTo(c.x + r, c.y + r * .5f); close() }
    drawPath(p, Color.White.copy(alpha = .30f)); drawPath(p, Color.White.copy(alpha = .45f), style = Stroke(r * .08f))
}

private fun yukonWords(s: YukonState) = buildString {
    append("Yukon. ${s.home} of 52 cards home. ")
    s.columns.forEachIndexed { i, c -> append("Column ${i + 1}: "); if (c.isEmpty()) append("empty. ") else append("${s.hidden[i]} face down, ${c.drop(s.hidden[i]).joinToString { it.words }}. ") }
}

// ==================== THE NORTHERN TABLE ====================

/** Spruce cloth in a cedar frame, with northern lights drifting over the top and a pole star in the cloth. */
@Composable
private fun YukonCloth(plan: CardPlan) {
    val dark = Look.dark
    // The lights drift slowly all the time, a full sway every half minute.
    val sway = rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(30_000, easing = LinearEasing)))
    Felt(FeltLook.YUKON, Modifier.fillMaxSize(), rim = BaizeRim)
    Spacer(Modifier.fillMaxSize().padding(BaizeRim).drawWithCache {
        val round = 22.dp.toPx() - BaizeRim.toPx() * .55f; val edge = Path().apply { addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(round))) }
        val rng = Random(12); val dots = List(60) { Triple(rng.nextFloat(), rng.nextFloat(), rng.nextFloat()) }
        onDrawBehind {
            clipPath(edge) {
                val w = size.width; val h = size.height
                // Northern lights: soft curtains of green and violet light across the upper half.
                for ((k, col) in listOf(Color(0xFF7CFFC4), Color(0xFF6FE3FF), Color(0xFFC59BFF)).withIndex()) {
                    val ph = sway.value * 2 * PI.toFloat(); val breathe = .75f + .25f * sin(ph * 2 + k * 2.1f); val y0 = h * (.10f + .07f * k) + sin(ph + k) * h * .012f; val band = h * .16f
                    val p = Path().apply { moveTo(0f, y0); for (i in 1..8) { val x = w * i / 8f; quadraticTo(x - w / 16f, y0 + sin(i * 1.3f + k + ph) * h * .05f - band * .3f, x, y0 + cos(i * .9f + k * 2 + ph) * h * .04f) }; lineTo(w, y0 + band); for (i in 8 downTo 1) { val x = w * (i - 1) / 8f; quadraticTo(x + w / 16f, y0 + band + sin(i * 1.1f + k) * h * .03f, x, y0 + band * (.85f + .15f * cos(i + k * 1f))) }; close() }
                    drawPath(p, Brush.verticalGradient(listOf(Color.Transparent, col.copy(alpha = (if (dark) .16f else .10f) * breathe), Color.Transparent), y0 - band * .3f, y0 + band * 1.1f), blendMode = BlendMode.Screen)
                }
                if (dark) for ((x, y, a) in dots) drawCircle(Color.White.copy(alpha = (.10f + .35f * a) * (.6f + .4f * sin(sway.value * 2 * PI.toFloat() * 6 + a * 40f))), (1f + 1.6f * a) * 1.dp.toPx() * .6f, Offset(x * w, y * h * .5f))
                // The pole star woven into the cloth low down.
                val c = Offset(w * .5f, h * .80f); val r = minOf(w, h) * .13f; val ink = if (dark) Color.White.copy(alpha = .06f) else Color(0xFF04303A).copy(alpha = .10f)
                drawCircle(ink, r, c, style = Stroke(r * .03f)); drawCircle(ink, r * .86f, c, style = Stroke(r * .02f))
                for (i in 0 until 8) { val a = i * PI.toFloat() / 4 - PI.toFloat() / 2; val long = if (i % 2 == 0) r * .78f else r * .42f; val sideA = a + PI.toFloat() / 2
                    drawPath(Path().apply { moveTo(c.x + cos(a) * long, c.y + sin(a) * long); lineTo(c.x + cos(sideA) * r * .09f, c.y + sin(sideA) * r * .09f); lineTo(c.x - cos(sideA) * r * .09f, c.y - sin(sideA) * r * .09f); close() }, ink) }
            }
        }
    })
}

// ==================== HOW TO PLAY ====================

private fun yukonEase(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
private fun yukonBetween(a: Offset, b: Offset, k: Float) = a + (b - a) * k
private fun yukonHump(k: Float) = sin(k * PI.toFloat())

internal val YukonGuide = listOf(
    GuidePage("Move whole groups", "Take any open card with all the cards on it, even if they are out of order.", 3.8f) { t, ink ->
        val a = artFor(size.width * .19f, ink); val x0 = size.width * .14f; val x1 = size.width * .62f; val y0 = size.height * .10f; val s = a.h * .30f; val k = yukonEase(t, .9f, 1.7f)
        drawCard(a, null, Offset(x0, y0), 0f); drawCard(a, Cards.of("9S"), Offset(x0, y0 + s * .5f))
        drawCard(a, null, Offset(x1, y0), 0f); drawCard(a, null, Offset(x1, y0 + s * .5f), 0f)
        val turn = yukonEase(t, 1.9f, 2.3f); val from = Offset(x1, y0 + s); val to = Offset(x0, y0 + s * 1.5f); val at = yukonBetween(from, to, k) - Offset(0f, yukonHump(k) * a.h * .1f)
        if (k < 1f) drawCard(a, null, Offset(x1, y0 + s), 0f) else drawCard(a, Cards.of("4C"), Offset(x1, y0 + s), turn)
        listOf("8H", "2D", "KC").forEachIndexed { i, n -> drawCard(a, Cards.of(n), at + Offset(0f, s * i * (if (k < 1f) 1f else 1f)), 1f, yukonHump(k) * .8f) }
        drawFinger(at + Offset(a.w * .5f, a.h * .25f), a.w * .9f, 1f - yukonEase(t, 1.8f, 2.2f), pressed = t in .6f..1.75f)
    },
    GuidePage("Red on black, one lower", "The first card you move must go on one that is one higher and of the other colour.", 3.4f) { t, ink ->
        val a = artFor(size.width * .19f, ink); val y = size.height * .16f; val k = yukonEase(t, .5f, 1.1f); val no = yukonEase(t, 1.6f, 1.9f) * (1f - yukonEase(t, 2.3f, 2.6f))
        drawCard(a, Cards.of("QS"), Offset(size.width * .14f, y)); drawCard(a, Cards.of("QD"), Offset(size.width * .62f, y))
        drawCard(a, Cards.of("JH"), yukonBetween(Offset(size.width * .38f, size.height * .60f), Offset(size.width * .14f, y + a.h * .3f), k), 1f, yukonHump(k))
        val jc = Offset(size.width * .62f + a.w * .5f * sin(no * 18f) * .08f, size.height * .60f - no * a.h * .55f); drawCard(a, Cards.of("JD"), jc, 1f, no * .6f)
        if (no > .3f) { val c = Offset(size.width * .62f + a.w * 1.2f, size.height * .45f); drawCircle(Color(0xFFE5484D), a.w * .16f, c); drawLine(Color.White, c - Offset(a.w * .07f, a.w * .07f), c + Offset(a.w * .07f, a.w * .07f), a.w * .04f); drawLine(Color.White, c + Offset(a.w * .07f, -a.w * .07f), c - Offset(a.w * .07f, -a.w * .07f), a.w * .04f) }
    },
    GuidePage("Kings fill the gaps", "An empty column takes a king, with whatever lies on it.", 3.2f) { t, ink ->
        val a = artFor(size.width * .19f, ink); val y = size.height * .14f; val gapAt = Offset(size.width * .14f, y); drawSlot(gapAt, a) { yukonKingMark(it, a.w * .26f) }
        val k = yukonEase(t, .6f, 1.4f); val from = Offset(size.width * .62f, y + a.h * .25f); val at = yukonBetween(from, gapAt, k) - Offset(0f, yukonHump(k) * a.h * .1f)
        drawCard(a, null, Offset(size.width * .62f, y), 0f); drawCard(a, Cards.of("5H"), Offset(size.width * .62f, y), yukonEase(t, 1.6f, 2.0f))
        listOf("KS", "QH", "JC").forEachIndexed { i, n -> drawCard(a, Cards.of(n), at + Offset(0f, a.h * .3f * i), 1f, yukonHump(k) * .7f) }
    },
    GuidePage("Bring all suits home", "Build each suit from ace to king at the top. Undo as often as you like; the hint knows a way.", 3.4f) { t, ink ->
        val a = artFor(size.width * .18f, ink); val gap = size.width * .215f; val x0 = (size.width - gap * 3 - a.w) / 2; val y0 = size.height * .10f
        for (i in 0..3) drawSlot(Offset(x0 + gap * i, y0), a) { drawPip(i, it, a.w * .5f, Color.White, alpha = .6f) }
        listOf("AS", "AH", "2H", "AD", "AC", "2S").forEachIndexed { i, n -> val c = Cards.of(n); val k = yukonEase(t, .3f + i * .38f, .75f + i * .38f); val from = Offset(size.width * (.08f + .14f * i), size.height * .62f); val to = Offset(x0 + gap * c.suit, y0); drawCard(a, c, yukonBetween(from, to, k) + Offset(-yukonHump(k) * a.w * .3f, 0f), 1f, yukonHump(k), yukonHump(k) * 8f) }
    }
)

/** Open groups of cards that do not follow on, as Yukon lets them lie. */
internal fun DrawScope.yukonCover(ink: TextMeasurer) {
    val u = minOf(size.width * .86f, size.height * .86f); val a = artFor(u * .36f, ink); val c = center; val s = a.h * .22f
    clipRect {
        drawCircle(SafeBrush.radialGradient(listOf(Color(0xFF7CFFC4).copy(alpha = .35f), Color.Transparent), c - Offset(0f, u * .2f), u * .5f), u * .5f, c - Offset(0f, u * .2f))
        listOf(listOf("KS", "QH", "4C"), listOf("9D", "8S", "AH", "JC")).forEachIndexed { col, names ->
            val x = c.x + (col - .5f) * a.w * 1.18f - a.w / 2; val y = c.y - a.h * .75f + col * s * .2f
            drawCard(a, null, Offset(x, y), 0f); names.forEachIndexed { i, n -> drawCard(a, Cards.of(n), Offset(x, y + s * (i + .6f)), 1f, if (i == names.lastIndex) .25f else 0f) }
        }
    }
}
