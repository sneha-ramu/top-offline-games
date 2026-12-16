package com.topgames.ui.games

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

@Composable
internal fun TeenPattiGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { MahalTable(game, state, store, endless) }
}

private val Saffron = Color(0xFFFFC56A)

private class MahalPlan(val size: Size, d: Density, val seats: Int, val wide: Boolean) {
    val felt: androidx.compose.ui.geometry.Rect; val c: Offset; val r: Float; val cw: Int; val ch: Float; val dp: Float; val mine = 1.25f; val theirs = .62f
    init {
        with(d) {
            dp = 1.dp.toPx(); r = minOf(size.width, size.height) * (if (wide) .065f else .062f)
            val side = if (wide) r * 2.2f else r * 1.1f
            felt = androidx.compose.ui.geometry.Rect(side, r * 1.45f, size.width - side, size.height - 4.dp.toPx())
            c = Offset(felt.center.x, felt.top + felt.height * .44f)
            cw = minOf(felt.width * .17f, felt.height * .16f / CARD_RATIO, 76.dp.toPx()).toInt().coerceAtLeast(20); ch = cw * CARD_RATIO
        }
    }
    private fun angle(i: Int): Float { val n = seats - 1; return 165f + (i - .5f) * 210f / n }
    fun seat(i: Int): Offset { val a = angle(i) * PI.toFloat() / 180f; return Offset(felt.center.x + cos(a) * (felt.width / 2 - r * .2f), felt.center.y + sin(a) * (felt.height / 2 - r * .1f)) }
    private fun inward(i: Int, k: Float) = seat(i) + (c - seat(i)) * k
    fun hole(i: Int, k: Int): Offset {
        if (i == 0) { val w = cw * mine; return Offset(c.x - w * 1.5f + k * w * 1.0f, felt.bottom - w * CARD_RATIO - 14 * dp) }
        val at = inward(i, .5f) + Offset(0f, r * .45f); val w = cw * theirs; return Offset(at.x - w * 1.05f + k * w * .55f, at.y - w * CARD_RATIO / 2)
    }
    fun tag(i: Int) = seat(i) + Offset(0f, r * 1.55f)
    val pile get() = Offset(felt.left + felt.width * .2f - cw * .3f, felt.bottom - felt.height * .22f)
}

@Composable
private fun MahalTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<TeenState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && !TeenPatti.reached(it) }
    var now by remember(session) { mutableStateOf(saved ?: TeenPatti.new(level, endless, Random.nextLong())) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer(160); val motion = remember(session) { CardMotion() }; val sparks = remember(session) { Sparks() }
    var plan by remember(session) { mutableStateOf<MahalPlan?>(null) }; var gather by remember(session) { mutableStateOf(false) }; var busy by remember(session) { mutableStateOf(false) }
    var tip by remember(session) { mutableStateOf<Pair<Double, Int>?>(null) }; var cheer by remember(session) { mutableStateOf<String?>(null) }; val goal = TeenPatti.goal(level)
    LaunchedEffect(motion) { motion.landed = { store.playCardSnap() } }
    val yours = now.toAct == 0 && now.ask < 0 && !busy && !gather

    fun move(next: TeenState) {
        val before = now; now = next; tip = null
        val i = before.toAct; val said = next.seats.getOrNull(i)?.said ?: ""
        when { said == "Pack" -> store.playCardSlide(); said == "Seen" -> store.playCardSnap(); said.startsWith("Chaal") || said.startsWith("Raise") || said == "Show" || said == "Side show" || said == "All in" -> store.playChipClink() }
    }
    fun deal() {
        if (busy || finished || now.playing) return
        val lent = now.loans; busy = true; gather = true; store.playCardRiffle()
        scope.launch { tablePause(420); val next = TeenPatti.deal(now); if (next.loans > lent) store.showToast("The house lends you ${TeenPatti.LOAN} more chips."); motion.next = Flight(.04f); now = next; gather = false; busy = false; store.playChipClink() }
    }
    fun you(f: (TeenState) -> TeenState) { if (!yours) return; haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); move(f(now)) }
    fun look() { if (!now.playing || now.you.seen || busy) return; store.playCardSnap(); now = TeenPatti.see(now); tip = null }
    fun help() { if (!yours) return; val s = now; busy = true; store.playTap(); scope.launch { val a = withContext(Dispatchers.Default) { TeenPatti.advice(s) }; busy = false; if (now === s) tip = a } }

    LaunchedEffect(session, now.hand, now.moves, now.playing, gather) {
        val s = now; if (gather || !s.playing || s.toAct <= 0 || s.ask >= 0) return@LaunchedEffect
        tablePause(if (!s.you.live) 300L else 650L + (s.seed + s.moves).mod(4) * 110L)
        val next = withContext(Dispatchers.Default) { TeenPatti.bot(s) }
        if (now === s) move(next)
    }
    LaunchedEffect(session, now.hand, now.playing) {
        val s = now; val p = plan; if (s.playing || s.hand == 0 || p == null) return@LaunchedEffect
        tablePause(400)
        val to = if (s.winner == 0) Offset(p.c.x, p.felt.bottom - 20 * p.dp) else p.seat(s.winner)
        for (j in 0..4) sparks.fly(p.c, to, .5f, j * .05f, .15f, { if (j == 0) store.playChipClink() }) { q, _ -> drawChipPile(q, p.cw * .2f, listOf(25, 5, 100, 25, 5)[j], ink, 1) }
        if (s.winner == 0) { store.playClip("marimba_win_note.wav", 6, .42f); haptic.performHapticFeedback(HapticFeedbackType.LongPress); sparks.burst(to, Saffron, p.cw * .8f, 12, 1f) } else store.playEffect(FoleyEffect.WOOD_THUD)
        if (endless) store.updateVaultBestScore(game, s.best)
        if (TeenPatti.reached(s)) { tablePause(900); cheer = "${grouped(goal)} chips!"; store.playEffect(FoleyEffect.SUGAR_WIN); tablePause(1200); cheer = null; finished = true; store.recordVaultWin(game, s.you.chips, "${grouped(goal)} chips!", TeenPatti.stars(s)) }
    }

    CardRoom(
        top = { m, wide -> SlimGoal(m, if (endless) "Endless · best ${grouped(now.best)}" else "Level $level · reach ${grouped(goal)}", if (endless) null else (now.you.chips.toFloat() / goal).coerceIn(0f, 1f), listOf("chips" to grouped(now.you.chips), "stake" to grouped(if (now.playing) TeenPatti.chaal(now, 0) else TeenPatti.BOOT)), wide) },
        tools = { m, wide ->
            Column(m, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val good = tip?.second
                when {
                    now.ask >= 0 && !busy -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        LookButton("Refuse", Modifier.weight(1f), quiet = true, height = 54.dp) { store.playTap(); move(TeenPatti.answer(now, false)) }
                        LookButton("Accept side show", Modifier.weight(1.4f), height = 54.dp) { store.playCardSnap(); move(TeenPatti.answer(now, true)) }
                    }
                    !now.playing || now.toAct != 0 -> LookButton(if (now.playing) (if (now.you.live) "Waiting for others" else "You packed") else if (now.hand == 0) "Deal the first hand" else "Next hand", Modifier.fillMaxWidth(), quiet = now.playing, height = 54.dp) { deal() }
                    else -> BoxWithConstraints(Modifier.fillMaxWidth()) { val ch = TeenPatti.chaal(now); val tight = !wide && maxWidth < 360.dp; val buttons: @Composable ((Float) -> Modifier, Set<Int>) -> Unit = { mod, only ->
                        if (0 in only) LookButton("Pack", mod(.85f), quiet = good != 0, height = if (wide) 46.dp else 54.dp) { you(TeenPatti::pack) }
                        if (1 in only) LookButton(if (now.you.chips < ch) "All in" else if (tight) "Chaal" else "Chaal ${grouped(ch)}", mod(1.1f), quiet = good != null && good != 1, height = if (wide) 46.dp else 54.dp) { you(TeenPatti::call) }
                        if (2 in only && TeenPatti.canRaise(now) && now.you.chips >= ch * 2) LookButton(if (tight) "Raise" else "Raise ${grouped(ch * 2)}", mod(1.1f), quiet = good != null && good != 2, height = if (wide) 46.dp else 54.dp) { you(TeenPatti::raise) }
                        }
                        if (wide && (2 + (if (TeenPatti.canRaise(now) && now.you.chips >= ch * 2) 1 else 0)) > 2) Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) { Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) { buttons({ Modifier.weight(it) }, setOf(0, 1)) }; buttons({ Modifier.fillMaxWidth() }, setOf(2)) }
                        else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) { buttons({ Modifier.weight(it) }, setOf(0, 1, 2)) }
                    }
                }
                val see: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.Visibility, if (now.you.seen) "Seen" else "See cards", active = !now.you.seen && now.playing && now.you.live, ready = now.playing && now.you.live && !now.you.seen && !busy) { look() } }
                val versus: @Composable (Modifier) -> Unit = { val show = TeenPatti.canShow(now); ToolTile(it, Icons.Rounded.CompareArrows, if (show) "Show" else "Side show", active = good == 3, ready = yours && (show || TeenPatti.canSide(now))) { you { s -> if (TeenPatti.canShow(s)) TeenPatti.show(s) else TeenPatti.side(s) } } }
                val bulb: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.Lightbulb, "Hint", active = tip != null, ready = yours) { help() } }
                val mode: @Composable (Modifier) -> Unit = { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !now.playing && !busy) }
                ToolGrid(Modifier.fillMaxWidth(), wide, see, versus, bulb, mode)
            }
        }
    ) { wide ->
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val area = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat()); val density = LocalDensity.current
            val here = remember(area, density, wide, now.seats.size) { MahalPlan(area, density, now.seats.size, wide) }
            val art = rememberCardArt(here.cw, CardPrint.BIG, CardBack.PETALS); val shown = remember(motion) { arrayOfNulls<Any>(3) }
            SideEffect {
                plan = here
                if (shown[0] !== now || shown[1] !== here || shown[2] != gather) { motion.next = null; motion.settle(mahalPlaces(here, now, gather), here.cw.toFloat(), jump = shown[0] == null || shown[1] !== here); shown[0] = now; shown[1] = here; shown[2] = gather }
            }
            val think = if (now.playing && now.toAct > 0 && !gather) rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(1200, easing = LinearEasing), RepeatMode.Reverse)) else null
            val winCards = if (!now.playing && now.hand > 0 && now.how != "fold") now.seats[now.winner].cards.toSet() else emptySet()
            with(density) { Felt(FeltLook.MAHAL, Modifier.offset(here.felt.left.toDp(), here.felt.top.toDp()).size(here.felt.width.toDp(), here.felt.height.toDp()), FeltShape.OVAL, 12.dp) }
            Box(Modifier.fillMaxSize().semantics { contentDescription = mahalWords(now) }) {
                Canvas(Modifier.fillMaxSize()) {
                    mandala(here.c, here.cw * 1.25f)
                    if (now.pot > 0) drawChipPile(here.c + Offset(0f, here.ch * .15f), here.cw * .24f, now.pot, ink, 7)
                    for (i in 1 until now.seats.size) mahalRival(here, now, i, if (now.toAct == i) think?.value ?: 0f else 0f, ink)
                    yourWords(here, now, ink)
                }
                CardLayer(motion, art, Modifier.fillMaxSize()) { c, at -> if (c in winCards) drawCardGlow(art, at, .9f, Saffron) }
                if (now.playing) TablePill(here.c + Offset(0f, here.ch * .15f + here.cw * .5f + 14 * here.dp), "Pot ${grouped(now.pot)}", density)
                else if (now.hand > 0) { val w = now.winner; val who = if (w == 0) "You win" else "${CasinoRivals[now.seats[w].who].name} wins"; val hand = if (now.how == "fold") "" else " · ${TeenPatti.name(TeenPatti.value(now.seats[w].cards))}"
                    TablePill(Offset(here.c.x, here.hole(0, 0).y - 34 * here.dp), "$who ${grouped(now.pot)}$hand", density, if (w == 0) Look.Leaf else Color(0xFF5C1622), big = w == 0) }
                if (now.ask >= 0) TablePill(here.c - Offset(0f, here.ch * .9f), "${CasinoRivals[now.seats[now.ask].who].name} asks for a side show", density, Color(0xFF7A2A26))
                tip?.let { (e, m) -> TablePill(Offset(here.c.x, here.hole(0, 0).y - 56 * here.dp), if (e < 0) "Look at your cards first" else "${listOf("Pack", "Chaal", "Raise", "Show")[m]} · ${(e * 100).roundToInt()}% to win", density, Color(0xFF2E6F9E)) }
            }
            SparkLayer(sparks, Modifier.fillMaxSize()); Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
        }
    }
}

private fun mahalPlaces(p: MahalPlan, s: TeenState, gather: Boolean): List<Placed> = buildList {
    val all = Cards.deck()
    if (gather || s.hand == 0) { all.forEachIndexed { k, c -> add(Placed(c, p.pile + packStep(k, p.cw, 6), false, k, size = .6f)) }; return@buildList }
    val onTable = HashSet<Int>(); val n = s.seats.size; val order = (1..n).map { (s.button + it) % n }
    for (i in s.seats.indices) {
        val x = s.seats[i]; if (x.cards.isEmpty() || x.folded && s.playing && i !in s.shown) continue
        val up = TeenPatti.showing(s, i)
        x.cards.forEachIndexed { k, c -> onTable += c.id
            add(Placed(c, p.hole(i, k), up, 300 + i * 4 + k, (k * n + order.indexOf(i)) * .06f, tilt = if (i == 0) (k - 1) * 7f else (k - 1) * 12f, size = if (i == 0) p.mine else if (up && !s.playing) .72f else p.theirs, dim = x.folded && !s.playing)) }
    }
    var k = 0; for (c in all) if (c.id !in onTable) add(Placed(c, p.pile + packStep(k, p.cw, 6), false, k++, size = .6f))
}

/** A painted flower in the middle of the cloth, where the pot grows. */
private fun DrawScope.mandala(c: Offset, r: Float) {
    val gold = Saffron.copy(alpha = .28f)
    for (k in 0 until 12) { val a = k * 30f * PI.toFloat() / 180f; val tip = c + Offset(cos(a) * r, sin(a) * r); val l = c + Offset(cos(a - .26f) * r * .45f, sin(a - .26f) * r * .45f); val rr = c + Offset(cos(a + .26f) * r * .45f, sin(a + .26f) * r * .45f)
        drawPath(Path().apply { moveTo(l.x, l.y); quadraticTo(c.x + cos(a) * r * .9f + cos(a - 1.2f) * r * .15f, c.y + sin(a) * r * .9f + sin(a - 1.2f) * r * .15f, tip.x, tip.y); quadraticTo(c.x + cos(a) * r * .9f + cos(a + 1.2f) * r * .15f, c.y + sin(a) * r * .9f + sin(a + 1.2f) * r * .15f, rr.x, rr.y); close() }, gold, style = Stroke(1.4f.dp.toPx())) }
    drawCircle(gold, r * .42f, c, style = Stroke(1.4f.dp.toPx())); drawCircle(gold, r * 1.08f, c, style = Stroke(1.dp.toPx()))
}

private fun DrawScope.mahalRival(p: MahalPlan, s: TeenState, i: Int, think: Float, ink: TextMeasurer) {
    val x = s.seats[i]; val at = p.seat(i); val who = CasinoRivals[x.who % CasinoRivals.size]; val over = !s.playing && s.hand > 0
    val mood = when { over && s.winner == i -> 1f; x.folded -> -.4f; over && i in s.shown -> -.6f; x.seen -> .1f; else -> .3f }
    drawRival(x.who, at, p.r, mood, think, shut = x.folded && s.playing)
    if (over && s.winner == i) drawWinGlow(at, p.r * 2.2f, .7f, Saffron)
    val t = p.tag(i); val style = TextStyle(Look.Ink, fontSize = (13.dp.toPx() / density).sp / fontScale, fontWeight = FontWeight.Black)
    val name = ink.measure(who.name, style); val state = ink.measure(if (x.cards.isEmpty()) who.style else if (x.folded) "Packed" else if (x.seen) "Seen" else "Blind", style.copy(color = Look.Plum, fontWeight = FontWeight.Bold))
    val w = maxOf(name.size.width, state.size.width) + 14.dp.toPx(); val h = name.size.height + state.size.height + 2.dp.toPx()
    drawRoundRect(Color.Black.copy(alpha = .25f), Offset(t.x - w / 2, t.y - h / 2 + 2.dp.toPx()), Size(w, h), CornerRadius(10.dp.toPx()))
    drawRoundRect(if (s.toAct == i && s.playing) Saffron else Look.Cream, Offset(t.x - w / 2, t.y - h / 2), Size(w, h), CornerRadius(10.dp.toPx()))
    drawText(name, topLeft = Offset(t.x - name.size.width / 2f, t.y - h / 2 + 1.dp.toPx())); drawText(state, topLeft = Offset(t.x - state.size.width / 2f, t.y - h / 2 + name.size.height))
    val said = if (x.said == "Boot" || x.said.isEmpty() || !s.playing && x.said != "Show") "" else x.said
    if (said.isNotEmpty()) {
        val m = ink.measure(said, style.copy(color = Color(0xFF2B1D24))); val bw = m.size.width + 14.dp.toPx(); val bh = m.size.height + 6.dp.toPx()
        val right = at.x < p.c.x; val low = at.y > p.c.y - p.ch
        val bx = if (low) (at.x - bw / 2).coerceIn(2.dp.toPx(), size.width - bw - 2.dp.toPx()) else if (right) at.x + p.r * .7f else at.x - p.r * .7f - bw; val by = if (low) at.y - p.r * 1.45f - bh else at.y - p.r * 1.9f
        drawRoundRect(Color.Black.copy(alpha = .2f), Offset(bx, by + 2.dp.toPx()), Size(bw, bh), CornerRadius(bh / 2)); drawRoundRect(if (said == "Pack") Color(0xFFE9E3EE) else if (said.startsWith("Raise")) Color(0xFFFFE7A0) else Color.White, Offset(bx, by), Size(bw, bh), CornerRadius(bh / 2))
        drawText(m, topLeft = Offset(bx + 7.dp.toPx(), by + 3.dp.toPx()))
    }
}

private fun DrawScope.yourWords(p: MahalPlan, s: TeenState, ink: TextMeasurer) {
    val x = s.you; if (x.cards.isEmpty() || !s.playing) return
    val words = when { x.folded -> "You packed"; !x.seen -> "Blind: tap See cards"; s.toAct == 0 -> TeenPatti.name(TeenPatti.value(x.cards)); else -> TeenPatti.name(TeenPatti.value(x.cards)) }
    val m = ink.measure(words, TextStyle(Look.Ink, fontSize = (13.dp.toPx() / density).sp / fontScale, fontWeight = FontWeight.Black)); val w = m.size.width + 16.dp.toPx(); val h = m.size.height + 6.dp.toPx()
    val t = Offset(p.c.x, p.hole(0, 0).y - 26.dp.toPx())
    drawRoundRect(if (s.toAct == 0) Saffron else Look.Cream, Offset(t.x - w / 2, t.y - h / 2), Size(w, h), CornerRadius(h / 2)); drawText(m, topLeft = Offset(t.x - m.size.width / 2f, t.y - m.size.height / 2f))
}

private fun mahalWords(s: TeenState) = buildString {
    append("Teen Patti. You have ${s.you.chips} chips. ")
    if (s.playing) { append("Pot ${s.pot}. "); if (s.you.seen) append("Your cards: ${s.you.cards.joinToString { it.words }}. ") else append("You are playing blind. ") }
    if (s.toAct == 0) append("Your turn: chaal ${TeenPatti.chaal(s)}.")
}

// ==================== HOW TO PLAY ====================

private fun ease(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
private fun DrawScope.petals(w: Float, ink: TextMeasurer) = artFor(w, ink, CardPrint.BIG, CardBack.PETALS)
private fun DrawScope.mahalCloth() { drawRoundRect(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFB8462E), Color(0xFF5C1622)), center, size.maxDimension * .7f), size = size, cornerRadius = CornerRadius(size.height * .45f)) }

internal val TeenPattiGuide = listOf(
    GuidePage("Blind or seen", "Everyone puts in the boot and gets three cards. Play blind, or tap See cards to look.", 3.4f) { t, ink ->
        mahalCloth(); val a = petals(size.width * .2f, ink); val k = ease(t, 1.4f, 2f)
        Cards.list("AH KH QH").forEachIndexed { i, c -> drawCard(a, c, Offset(size.width * (.2f + i * .2f), size.height * .25f), k, 0f, (i - 1) * 8f) }
        drawRival(4, Offset(size.width * .12f, size.height * .2f), size.width * .06f, .3f); drawRival(0, Offset(size.width * .88f, size.height * .2f), size.width * .06f, .1f, think = .6f)
    },
    GuidePage("Chaal to stay in", "Blind, you pay the stake. Seen, you pay twice the stake. Raise to double it, or pack to fold.", 3.2f) { t, ink ->
        mahalCloth(); mandala(Offset(size.width * .5f, size.height * .45f), size.width * .18f)
        for (j in 0..2) drawChipPile(Offset(size.width * (.2f + j * .3f), size.height * (.9f - .45f * ease(t, .4f + j * .3f, 1f + j * .3f))), size.width * .05f, listOf(5, 10, 20)[j], ink, 3)
    },
    GuidePage("The ranks", "Trail beats pure sequence, then sequence, colour, pair and high card. A-K-Q is the top sequence.", 3.6f) { t, ink ->
        mahalCloth(); val a = petals(size.width * .085f, ink); val hands = listOf("QS QH QD", "4C 5C 6C", "9D TS JH", "2H 7H KH", "8S 8C 3D")
        hands.forEachIndexed { r, h -> val y = size.height * (.06f + r * .18f); Cards.list(h).forEachIndexed { i, c -> drawCard(a, c, Offset(size.width * (.12f + i * .08f), y), ease(t, .2f + r * .3f, .5f + r * .3f)) }; sideWords(listOf("Trail", "Pure sequence", "Sequence", "Colour", "Pair")[r], Offset(size.width * .48f, y + a.h / 2f), size.width * .045f, Color.White, ink) }
    },
    GuidePage("Side show and show", "Seen players may ask the one before for a side show. With two left, either may ask for a show.", 3.4f) { t, ink ->
        mahalCloth(); val a = petals(size.width * .14f, ink); val k = ease(t, 1f, 1.6f)
        Cards.list("JH JC 4S").forEachIndexed { i, c -> drawCard(a, c, Offset(size.width * (.08f + i * .12f), size.height * .3f), k) }
        Cards.list("9D 9S AC").forEachIndexed { i, c -> drawCard(a, c, Offset(size.width * (.56f + i * .12f), size.height * .3f), k, 0f, 0f, if (t > 2f) .45f else 0f) }
        if (t > 2f) for (i in 0..2) drawCardGlow(a, Offset(size.width * (.08f + i * .12f), size.height * .3f), .8f, Saffron)
    }
)

/** A trail of aces fanned out with a flower behind. */
internal fun DrawScope.teenPattiCover(ink: TextMeasurer) {
    val u = minOf(size.width, size.height); val a = petals(u * .3f, ink); val c = Offset(center.x, center.y + u * .03f)
    mandala(c, u * .42f); drawWinGlow(c, u * .5f, .6f, Saffron)
    Cards.list("AS AH AD").forEachIndexed { i, card -> val q = i - 1f; drawCard(a, card, Offset(c.x - a.w / 2 + q * a.w * .55f, c.y - a.h / 2 + q * q * a.h * .05f), 1f, .3f, q * 12f) }
}
