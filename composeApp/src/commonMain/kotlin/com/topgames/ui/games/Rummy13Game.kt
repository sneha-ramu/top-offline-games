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
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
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
import kotlin.random.Random

@Composable
internal fun Rummy13Game(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { Rummy13Table(game, state, store, endless) }
}

private val RummyGold = Color(0xFFFFCB6B)
private val RummyBands = listOf(Color(0xFFFFE3A0), Color(0xFFCFE3FF), Color(0xFFC9F0D2))
/** Which faces sit at the table: a different mix on each level. */
private fun rummyFaces(level: Int) = List(6) { (level + it * 5) % CasinoRivals.size }

/** Where everything lies on one table: the others round the top, the piles in the middle, your groups in rows at the foot. */
private class RummyPlan(val size: Size, d: Density, val wide: Boolean, val players: Int) {
    val dp = d.density; val edge = 19 * dp; val cw: Int; val ch: Float; val r: Float; val stock: Offset; val pile: Offset; val wildAt: Offset; val finish: Offset; val foot: Float; val rowGap: Float; val seats: List<Offset>
    init {
        val w = size.width; val h = size.height
        cw = (if (wide) minOf(h * .20f / CARD_RATIO, (w - 2 * edge) / 9.6f) else minOf((w - 2 * edge) / 5.9f, h * .145f / CARD_RATIO)).coerceAtMost(104 * dp).toInt().coerceAtLeast(20); ch = cw * CARD_RATIO
        r = minOf(if (wide) h * .058f else w * .066f, 28 * dp)
        val k = players - 1; val top = edge + r * 1.1f; val side = top + r * (if (wide) 1.6f else 3.1f); val l = edge + r * 1.35f; val rr = w - edge - r * 1.35f
        var plan = when (k) {
            1 -> listOf(Offset(w / 2, top)); 2 -> listOf(Offset(w * .3f, top), Offset(w * .7f, top)); 3 -> listOf(Offset(l, side), Offset(w / 2, top), Offset(rr, side))
            4 -> listOf(Offset(l, side), Offset(w * .36f, top), Offset(w * .64f, top), Offset(rr, side)); else -> listOf(Offset(l, side), Offset(w * .29f, top), Offset(w / 2, top), Offset(w * .71f, top), Offset(rr, side))
        }
        rowGap = ch + 24 * dp; foot = h - edge - ch - 16 * dp
        val mid = w / 2 + cw * .25f; val spanL = mid - cw * 1.8f - 44 * dp; val spanR = mid + cw * 2.6f + 44 * dp
        // The piles sit below every face whose name card would reach into them.
        fun lowOf(ss: List<Offset>) = ss.filter { it.x in spanL..spanR }.maxOfOrNull { it.y + parlourSeatFoot(r, dp) } ?: 0f
        // On a short phone the side faces move up into one row, so the piles keep room above your cards.
        if (!wide && k in 3..4 && lowOf(plan) + ch + 56 * dp > foot - rowGap) plan = List(k) { Offset(w * (it + .5f) / k, top) }
        seats = plan; val low = lowOf(seats)
        // The piles rise when they can, so the line under them clears two rows of your cards.
        val midY = maxOf(minOf(if (wide) h * .38f else h * .43f, foot - rowGap - 40 * dp - ch / 2), low + ch / 2 + 8 * dp)
        stock = Offset(mid - cw * 1.2f, midY - ch / 2); pile = Offset(mid + cw * .2f, midY - ch / 2); wildAt = stock + Offset(-cw * .52f, ch * .14f); finish = Offset(pile.x + cw * 1.35f, pile.y)
    }
    val stockRect get() = Rect(stock, Size(cw.toFloat(), ch)).inflate(8 * dp)
    val pileRect get() = Rect(pile, Size(cw.toFloat(), ch)).inflate(10 * dp)
    val finishRect get() = Rect(finish, Size(cw.toFloat(), ch)).inflate(10 * dp)

    /** Upper left corners of every card of your [groups], in at most two rows, and where each group starts. */
    fun hand(groups: List<List<Card>>): Pair<List<List<Offset>>, List<Int>> {
        val step = cw * .52f; val gap = cw * .32f; val room = size.width - 2 * edge
        fun width(n: Int) = cw + (n - 1) * step
        val rowOf = IntArray(groups.size); var row = 0; var used = 0f
        groups.forEachIndexed { i, g -> val need = width(g.size) + if (used > 0f) gap else 0f; if (used > 0f && used + need > room) { row++; used = 0f }; used += width(g.size) + if (used > 0f) gap else 0f; rowOf[i] = row }
        val rows = (rowOf.maxOrNull() ?: 0) + 1
        if (rows > 2 || wide && rows > 1) { val total = groups.sumOf { it.size }; var c = 0; groups.forEachIndexed { i, g -> rowOf[i] = if (!wide && c >= (total + 1) / 2 && i > 0) 1 else 0; c += g.size } }
        val n = (rowOf.maxOrNull() ?: 0) + 1; val out = groups.map { ArrayList<Offset>() }
        for (rw in 0 until n) {
            val idx = groups.indices.filter { rowOf[it] == rw }; val cards = idx.flatMap { groups[it] }; val breaks = HashSet<Int>(); var c = 0; idx.forEach { breaks += c; c += groups[it].size }
            val xs = parlourFan(cards.size, cw.toFloat(), edge, size.width - edge, .52f, breaks, .32f); val y = foot - (n - 1 - rw) * rowGap; var j = 0
            idx.forEach { gi -> repeat(groups[gi].size) { out[gi] += Offset(xs[j++], y) } }
        }
        return out to rowOf.toList()
    }
    fun handTop(groups: List<List<Card>>) = hand(groups).first.flatten().minOfOrNull { it.y } ?: foot
    fun corner(c: Offset) = Offset(c.x - cw / 2f, c.y - ch / 2)
}

private class RummyBubble(val who: Int, val text: String, val id: Int)

@Composable
private fun Rummy13Table(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<RummyState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && (it.phase == RummyPhase.SETUP || it.hands.size == it.players && it.groups.flatten().toSet() == it.hands[0].toSet()) && !Rummy13.matchOver(it) }
    var now by remember(session) { mutableStateOf(saved ?: Rummy13.new(level, endless, Random.nextLong())) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer(128); val motion = remember(session) { CardMotion() }; val sparks = remember(session) { Sparks() }
    var plan by remember(session) { mutableStateOf<RummyPlan?>(null) }; var sel by remember(session) { mutableStateOf<Card?>(null) }; var dealing by remember(session) { mutableStateOf(false) }; var gather by remember(session) { mutableStateOf(false) }
    var hint by remember(session) { mutableStateOf<Pair<Card?, Int>?>(null) }; var panel by remember(session) { mutableStateOf(saved?.phase == RummyPhase.OVER) }; val bubbles = remember(session) { mutableStateListOf<RummyBubble>() }
    var cheer by remember(session) { mutableStateOf<String?>(null) }; var note by remember(session) { mutableStateOf<String?>(null) }; var dropAsk by remember(session) { mutableStateOf(false) }
    val faces = rummyFaces(if (endless) 4 else level); val skill = if (endless) .7f else RummyBot.skill(level)
    val over = now.phase == RummyPhase.OVER; val setup = now.phase == RummyPhase.SETUP; val yours = now.turn == 0 && !over && !setup && !dealing && !gather && !now.out.getOrElse(0) { false }
    val wild = Rummy13.wildRank(now)
    /** Read live: the touch handler keeps the functions of the first picture. */
    fun mine() = now.turn == 0 && (now.phase == RummyPhase.DRAW || now.phase == RummyPhase.DISCARD) && !dealing && !gather && !now.out.getOrElse(0) { false }
    fun nameOf(p: Int) = if (p == 0) "You" else CasinoRivals[faces[p - 1]].name
    LaunchedEffect(motion) { motion.landed = { store.playCardSnap() } }

    fun say(who: Int, text: String) { val b = RummyBubble(who, text, Random.nextInt()); bubbles.removeAll { it.who == who }; bubbles += b; scope.launch { tablePause(1600); bubbles.removeAll { it.id == b.id } } }
    fun tell(text: String) { note = text; scope.launch { tablePause(2400); if (note == text) note = null } }
    fun apply(next: RummyState) {
        val before = now; hint = null; dropAsk = false; if (sel != null && next.hands.getOrNull(0)?.contains(sel) != true) sel = null
        val p = before.turn
        if (next.phase == RummyPhase.DISCARD && before.phase == RummyPhase.DRAW) { store.playCardSlide(); if (p != 0 && next.fromPile) say(p, "I'll take that") }
        if (next.out.getOrElse(p) { false } && !before.out.getOrElse(p) { false }) { store.playCardSlide(); if (p != 0) say(p, "I drop") }
        if (next.phase == RummyPhase.OVER && next.winner > 0 && next.finish != null) say(next.winner, "Show!")
        now = next
    }
    fun draw(fromPile: Boolean) { if (!mine() || now.phase != RummyPhase.DRAW) return; if (fromPile && !Rummy13.mayTakePile(now)) { tell("A joker on the open pile stays there"); store.playTap(); return }; haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); apply(Rummy13.draw(now, fromPile)) }
    fun throwAway(c: Card) { if (!mine() || now.phase != RummyPhase.DISCARD) return; apply(Rummy13.discard(now, c)) }
    fun declare(with: Card? = null) {
        if (!mine() || now.phase != RummyPhase.DISCARD) { if (mine()) tell("Take a card first, then finish with one"); return }
        val c = with?.takeIf { card -> Rummy13.validShow(now.groups.map { it - card }.filter { it.isNotEmpty() }, Rummy13.wildRank(now)) } ?: Rummy13.finishCard(now)
        if (c == null) { val c0 = with ?: sel; tell(Rummy13.whyNot(now.groups.map { g -> if (c0 != null) g - c0 else g }.filter { it.isNotEmpty() }, Rummy13.wildRank(now))); store.playTap(); return }
        haptic.performHapticFeedback(HapticFeedbackType.LongPress); store.playEffect(FoleyEffect.WOOD_THUD); apply(Rummy13.declare(now, c))
    }
    fun drop() { if (!mine() || !Rummy13.mayDrop(now)) return; if (!dropAsk) { dropAsk = true; tell("Tap Drop again to leave this deal for ${if (now.moves[0] == 0) Rummy13.FIRST_DROP else Rummy13.MIDDLE_DROP} points"); return }; store.playCardSlide(); apply(Rummy13.drop(now)) }
    fun sortHand() { if (now.hands.isEmpty() || over || setup) return; store.playCardRiffle(); now = Rummy13.sort(now) }
    fun tapCard(c: Card) { if (now.phase == RummyPhase.OVER || now.phase == RummyPhase.SETUP || dealing) return; sel = if (sel == c) null else c; store.playCardSlide() }
    fun help() {
        if (!mine()) return; val s = now; val v = RummyBot.view(s, 0); now = now.copy(hints = now.hints + 1); store.playTap()
        val h: Pair<Card?, Int> = if (s.phase == RummyPhase.DRAW) null to (if (Rummy13.mayTakePile(s) && RummyBot.takePile(v, 1f, CardRandom(s.step.toLong()))) 1 else 0)
            else { val (c, show) = RummyBot.discard(v, 1f, CardRandom(s.step.toLong())); if (show && Rummy13.finishCard(s) == null) { now = Rummy13.sort(now); tell("Sorted: now finish with the glowing card") }; c to (if (show) 3 else 2) }
        hint = h; if (h.first != null) sel = h.first; scope.launch { tablePause(3200); if (hint === h) hint = null }
    }
    fun start(players: Int? = null) { if (gather || dealing) return; panel = false; scope.launch { if (!setup) { gather = true; store.playCardRiffle(); tablePause(500) }; now = Rummy13.deal(if (players != null) Rummy13.seat(now, players) else now); dealing = true; gather = false } }

    LaunchedEffect(session, dealing) { if (!dealing) return@LaunchedEffect; store.playCardRiffle(); repeat(12) { tablePause(85); store.playCardSlide() }; tablePause(700); dealing = false }
    LaunchedEffect(session, now.step, dealing, gather, finished) {
        val s = now; if (dealing || gather || finished || s.phase == RummyPhase.OVER || s.phase == RummyPhase.SETUP || s.turn == 0) return@LaunchedEffect
        tablePause(if (s.phase == RummyPhase.DRAW) 640 else 720)
        val next = withContext(Dispatchers.Default) { RummyBot.act(s, skill, CardRandom(s.luck * 31 + s.step)) }
        if (now === s) apply(next)
    }
    LaunchedEffect(session, now.deal, over) {
        if (!over || finished || panel) return@LaunchedEffect
        val s = now; tablePause(1000); val p = plan
        if (s.winner == 0) { store.playClip("marimba_win_note.wav", 6, .42f); haptic.performHapticFeedback(HapticFeedbackType.LongPress); cheer = "Valid show!"; p?.let { sparks.burst(Offset(it.size.width / 2, it.foot), RummyGold, it.cw * .7f, 18, 1.2f) } } else store.playEffect(FoleyEffect.CARD_SNAP)
        tablePause(if (s.winner == 0) 1300 else 2400); cheer = null
        if (endless) store.updateVaultBestScore(game, s.dealsWon)
        if (Rummy13.matchOver(s)) {
            val win = Rummy13.youWon(s); cheer = if (win) "You win the match!" else "${nameOf(s.totals.indices.minBy { s.totals[it] })} wins the match"; if (win) store.playEffect(FoleyEffect.SUGAR_WIN); tablePause(1500); cheer = null; finished = true
            if (win) store.recordVaultWin(game, 200 - s.totals[0].coerceAtMost(199), "Level $level won!", Rummy13.stars(s)) else store.recordVaultLoss(game, "${nameOf(s.totals.indices.minBy { s.totals[it] })} has fewer points", "You had ${s.totals[0]} points. Try the next match.")
        } else panel = true
    }

    CardRoom(
        top = { m, wide -> val best = if (now.totals.isEmpty()) -1 else (1 until now.players).minByOrNull { now.totals[it] } ?: -1
            SlimGoal(m, if (endless) "Endless · deals won ${now.dealsWon}" else "Level $level · deal ${now.deal.coerceAtLeast(1)} of ${Rummy13.deals(level)}", null, if (now.totals.isEmpty()) emptyList() else listOf("you" to "${now.totals[0]}") + (if (best > 0) listOf(nameOf(best) to "${now.totals[best]}") else emptyList()), wide) },
        tools = { m, wide ->
            val canShow = yours && now.phase == RummyPhase.DISCARD && Rummy13.finishCard(now) != null
            ToolGrid(m, wide, { ToolTile(it, Icons.Rounded.SwapVert, "Sort", ready = !over && !setup) { sortHand() } },
                { ToolTile(it, Icons.Rounded.Logout, "Drop", active = dropAsk, ready = yours && Rummy13.mayDrop(now)) { drop() } },
                { ToolTile(it, Icons.Rounded.DoneAll, "Show", active = canShow, ready = yours && now.phase == RummyPhase.DISCARD) { declare(sel) } },
                { ToolTile(it, Icons.Rounded.Lightbulb, "Hint", active = hint != null, ready = yours) { help() } },
                { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !dealing && !gather && (setup || over)) })
        }
    ) { wide ->
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val area = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat()); val density = LocalDensity.current; val here = remember(area, density, wide, now.players) { RummyPlan(area, density, wide, now.players) }
            val art = rememberCardArt(here.cw, CardPrint.CLASSIC, CardBack.ROYAL); val shown = remember(motion) { arrayOfNulls<Any>(5) }; val focus = remember { FocusRequester() }
            val picture = remember(art, wild) { { c: Card -> rummyFace(art, c, wild, ink) } }
            SideEffect {
                plan = here
                if (shown[0] !== now || shown[1] !== here || shown[2] != gather || shown[3] != sel || shown[4] != dealing) {
                    val fresh = dealing && (shown[0] as? RummyState)?.let { it.deal != now.deal || it.phase == RummyPhase.SETUP } != false
                    if (fresh) { var z = 0; for (c in now.hands.flatten()) motion.put(c, here.stock, false, 60 + z++) }
                    motion.settle(rummyPlaces(here, now, sel, gather, fresh), here.cw.toFloat(), jump = !fresh && (shown[0] == null || shown[1] !== here))
                    shown[0] = now; shown[1] = here; shown[2] = gather; shown[3] = sel; shown[4] = dealing
                }
            }
            LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
            val think = if (now.turn != 0 && !over && !setup && !dealing) rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Reverse)) else null
            val pulse = if (hint != null || yours) rememberInfiniteTransition().animateFloat(.30f, 1f, infiniteRepeatable(tween(560, easing = LinearEasing), RepeatMode.Reverse)) else null
            val busy by rememberUpdatedState(dealing || gather || over || setup || now.hands.isEmpty())
            val latest by rememberUpdatedState(now); val selLatest by rememberUpdatedState(sel)
            ParlourFelt(ParlourCloth.INDIGO, Modifier.fillMaxSize(), markAt = Offset(.5f, .42f), mark = { c, r, col -> rummyPaisley(c, r, col) })
            Box(
                Modifier.fillMaxSize().semantics { contentDescription = rummyWords(now, ::nameOf) }.focusRequester(focus).onKeyEvent { e -> if (e.type != KeyEventType.KeyDown) false else when (e.key) {
                    Key.S -> { draw(false); true }; Key.P -> { draw(true); true }; Key.D -> { declare(sel); true }; Key.H -> { help(); true }; Key.O -> { sortHand(); true }
                    Key.DirectionLeft, Key.DirectionRight -> { val cs = now.groups.flatten(); if (cs.isNotEmpty() && !over && !setup) { val i = cs.indexOf(sel); sel = cs[((if (i < 0) 0 else i + if (e.key == Key.DirectionLeft) -1 else 1) + cs.size) % cs.size]; store.playCardSlide() }; true }
                    Key.Enter, Key.Spacebar -> { sel?.let { throwAway(it) }; true }; else -> false } }.focusable()
                    .pointerInput(here) {
                        awaitEachGesture {
                            val down = awaitFirstDown(); if (busy) return@awaitEachGesture
                            val s = latest; val (spots, _) = here.hand(s.groups); val flat = s.groups.indices.flatMap { gi -> s.groups[gi].indices.map { gi to it } }
                            val hit = flat.indices.reversed().firstOrNull { k -> val (gi, ci) = flat[k]; val c = s.groups[gi][ci]; val lift = if (c == selLatest) here.ch * .18f else 0f; Rect(spots[gi][ci] - Offset(0f, lift), Size(here.cw.toFloat(), here.ch)).inflate(3.dp.toPx()).contains(down.position) }
                            down.consume()
                            if (hit == null) {
                                if (s.phase == RummyPhase.DRAW && mine()) { if (here.stockRect.contains(down.position)) draw(false) else if (here.pileRect.contains(down.position)) draw(true) }
                                else if (selLatest != null && here.pileRect.contains(down.position)) throwAway(selLatest!!) else if (selLatest != null && here.finishRect.contains(down.position)) declare(selLatest)
                                return@awaitEachGesture
                            }
                            val (gi0, ci0) = flat[hit]; val card = s.groups[gi0][ci0]; val home = spots[gi0][ci0]; var moved = false; var lost = false; var at = down.position
                            while (true) {
                                val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id }; if (ch == null) { lost = true; break }; ch.consume(); at = ch.position
                                if (!moved && (at - down.position).getDistance() > 9.dp.toPx()) { moved = true; motion.grab(listOf(card)) }
                                if (moved) motion.follow(listOf(card), home + (at - down.position), Offset.Zero)
                                if (ch.changedToUp() || !ch.pressed) break
                            }
                            if (!moved) { if (!lost) tapCard(card); return@awaitEachGesture }
                            motion.release(listOf(card)); if (lost) return@awaitEachGesture
                            val mid = home + (at - down.position) + Offset(here.cw / 2f, here.ch / 2)
                            val mine = latest.turn == 0 && latest.phase == RummyPhase.DISCARD && !dealing
                            when {
                                mine && here.pileRect.inflate(here.cw * .3f).contains(mid) -> throwAway(card)
                                mine && here.finishRect.inflate(here.cw * .3f).contains(mid) -> declare(card)
                                else -> { val (to, idx) = rummyDropTarget(here, latest.groups, card, mid); store.playCardSnap(); now = Rummy13.regroup(latest, card, to, idx); sel = null }
                            }
                        }
                    }
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    if (!setup) rummySlots(here, art, now, yours, sel != null, ink)
                    if (pulse != null && yours && now.phase == RummyPhase.DRAW && (hint == null || hint!!.first == null)) { val take = hint?.second; if (take != 0 && Rummy13.mayTakePile(now)) drawCardGlow(art, here.pile, pulse.value * (if (take == 1) 1f else .5f)); if (take != 1) drawCardGlow(art, here.stock + packStep(now.stock.size.coerceAtMost(30), here.cw, 5), pulse.value * (if (take == 0) 1f else .5f)) }
                    if (now.hands.isNotEmpty()) rummyBands(here, now.groups, wild, ink)
                }
                CardLayer(motion, art, Modifier.fillMaxSize(), picture) { c, at -> if (hint?.first == c) drawCardGlow(art, at, pulse?.value ?: .8f) else if (c == now.drawn && now.turn == 0 && now.phase == RummyPhase.DISCARD) drawCardGlow(art, at, .5f, Color.White) }
                Canvas(Modifier.fillMaxSize()) {
                    for (p in 1 until now.players) { val i = p - 1; val out = now.out.getOrElse(p) { false }
                        parlourSeat(faces[i], here.seats[i], here.r, nameOf(p), if (setup) CasinoRivals[faces[i]].style else if (over) "${now.scores[p]} points" else if (out) "Dropped" else "${now.hands[p].size} cards", ink,
                            mood = if (over) (if (now.winner == p) 1f else -.3f) else if (out) -.5f else 0f, think = if (now.turn == p) think?.value ?: 0f else 0f, active = if (now.turn == p && !over && !setup) 1f else 0f, shut = out && !over, dealer = now.dealer == p && !setup) }
                    for (b in bubbles) if (b.who > 0) here.seats.getOrNull(b.who - 1)?.let { at -> parlourBubble(b.text, at + Offset(0f, -here.r * 1.6f), at, 1f, ink) }
                    rummyStatus(here, now, yours, sel, note, ::nameOf, ink)
                }
            }
            SparkLayer(sparks, Modifier.fillMaxSize()); Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
            AnimatedVisibility(setup && !gather && !dealing, Modifier.align(Alignment.Center), enter = scaleIn(spring(.65f, 380f), .8f) + fadeIn(), exit = scaleOut(tween(120), .9f) + fadeOut(tween(120))) { RummySeats(now.players, endless, level) { n -> start(n) } }
            AnimatedVisibility(panel && over, Modifier.align(Alignment.Center), enter = scaleIn(spring(.65f, 380f), .8f) + fadeIn(), exit = scaleOut(tween(120), .9f) + fadeOut(tween(120))) { RummyPanel(now, ::nameOf, endless) { start() } }
        }
    }
}

/** Where a card dropped at [mid] goes: a group and a place in it, or a new group at the end. */
private fun rummyDropTarget(p: RummyPlan, groups: List<List<Card>>, card: Card, mid: Offset): Pair<Int, Int> {
    val (spots, _) = p.hand(groups); var best: Triple<Int, Int, Float>? = null
    groups.forEachIndexed { gi, g -> g.forEachIndexed { ci, c -> if (c != card) { val cc = spots[gi][ci] + Offset(p.cw / 2f, p.ch / 2); val d = (cc - mid).getDistance(); if (best == null || d < best!!.third) best = Triple(gi, if (mid.x > cc.x) ci + 1 else ci, d) } } }
    val b = best ?: return groups.size to 0
    return if (b.third > p.cw * .9f) groups.size to 0 else b.first to b.second
}

private fun rummyPlaces(p: RummyPlan, s: RummyState, sel: Card?, gather: Boolean, fresh: Boolean): List<Placed> = buildList {
    val all = List(106) { Card(it) }
    if (gather || s.phase == RummyPhase.SETUP) { all.forEachIndexed { i, c -> add(Placed(c, p.stock + packStep(i, p.cw, 6), false, i, (i % 11) * .012f)) }; return@buildList }
    val onTable = HashSet<Int>(); val dealt = HashMap<Card, Float>()
    if (fresh) for (i in 0 until Rummy13.HAND) for (k in 0 until s.players) { val who = (s.dealer + 1 + k) % s.players; s.hands[who].getOrNull(i)?.let { dealt[it] = (i * s.players + k) * (1.1f / (Rummy13.HAND * s.players)) } }
    // The others' cards rest behind their faces; a declared show is laid open in the middle.
    for (q in 1 until s.players) {
        val h = s.hands[q]; val seat = p.seats[q - 1]
        if (s.phase == RummyPhase.OVER && s.winner == q) {
            val groups = Rummy13.Table(h, Rummy13.wildRank(s)).split().let { it.groups + if (it.loose.isEmpty()) emptyList() else listOf(it.loose) }; val k = .62f; val w = p.cw * k; val cards = groups.flatten(); val breaks = HashSet<Int>(); var c = 0; groups.forEach { breaks += c; c += it.size }
            val xs = parlourFan(cards.size, w, p.edge, p.size.width - p.edge, .55f, breaks, .3f); cards.forEachIndexed { i, card -> onTable += card.id; add(Placed(card, p.corner(Offset(xs[i] + w / 2, p.pile.y + p.ch * .5f)), true, 300 + i, i * .03f, size = k)) }
        } else h.forEachIndexed { i, c -> onTable += c.id; add(Placed(c, p.corner(seat), false, 200 + q * 15 + i, dealt[c] ?: 0f, tilt = (i - 6) * 2f, size = .42f)) }
    }
    val (spots, _) = p.hand(s.groups)
    s.groups.forEachIndexed { gi, g -> g.forEachIndexed { ci, c -> onTable += c.id; val lift = if (c == sel) p.ch * .18f else 0f; add(Placed(c, spots[gi][ci] - Offset(0f, lift), true, 500 + gi * 20 + ci, dealt[c] ?: 0f)) } }
    s.finish?.let { onTable += it.id; add(Placed(it, p.finish, false, 150, 0f, .1f, tilt = 4f)) }
    s.wild?.let { onTable += it.id; add(Placed(it, p.wildAt, true, 0, if (fresh) 1.2f else 0f, tilt = -90f)) }
    s.pile.takeLast(6).forEachIndexed { i, c -> onTable += c.id; add(Placed(c, p.pile, true, 100 + i, if (fresh) 1.3f else 0f, .08f, tilt = ((c.id * 37) % 11 - 5) * 1.2f)) }
    s.pile.dropLast(6).forEach { onTable += it.id }
    var k = 0; for (c in s.stock) { onTable += c.id; add(Placed(c, p.stock + packStep(k, p.cw, 6), false, 10 + k++)) }
    for (c in all) if (c.id !in onTable) add(Placed(c, p.pile, true, 99))
}

/** Faces for jokers and wild cards; the rest come from the pack. */
private fun rummyFace(art: CardArt, c: Card, wild: Int, ink: TextMeasurer): ImageBitmap = when {
    Rummy13.printed(c) -> art.own("joker") { rummyJoker(ink) }
    c.rank == wild -> art.own("wild${c.face}") { drawCardFace(c.suit, c.rank, CardPrint.CLASSIC, ink); rummyStar(Offset(size.width * .78f, size.width * .2f), size.width * .13f); drawRoundRect(RummyGold, Offset(size.width * .03f, size.width * .03f), Size(size.width * .94f, size.height - size.width * .06f), CornerRadius(size.width * .08f), style = Stroke(size.width * .025f)) }
    else -> art.face(c)
}

private fun DrawScope.rummyStar(c: Offset, r: Float) {
    val p = Path().apply { for (i in 0 until 10) { val a = (i * 36f - 90f) * kotlin.math.PI.toFloat() / 180f; val d = if (i % 2 == 0) r else r * .45f; val q = c + Offset(kotlin.math.cos(a) * d, kotlin.math.sin(a) * d); if (i == 0) moveTo(q.x, q.y) else lineTo(q.x, q.y) }; close() }
    drawPath(p, Brush.linearGradient(listOf(Color(0xFFFFF0B0), RummyGold, Color(0xFFC08A1E)), c - Offset(r, r), c + Offset(r, r))); drawPath(p, Color(0xFF8A5A10), style = Stroke(r * .1f))
}

/** A printed joker: a jester's cap with three bells over a ruff, the word in both corners. */
private fun DrawScope.rummyJoker(ink: TextMeasurer) {
    drawPaper(); val w = size.width; val h = size.height; val c = Offset(w / 2, h * .56f)
    val cap = listOf(Color(0xFFC81E30), Color(0xFF2C4A94), Color(0xFF23704F))
    for (i in 0..2) { val tip = c + Offset((i - 1) * w * .30f, -h * .30f + (if (i == 1) -h * .05f else 0f)); val p = Path().apply { moveTo(c.x - w * .24f + i * w * .16f, c.y - h * .02f); quadraticTo((c.x + tip.x) / 2 - w * .05f, c.y - h * .2f, tip.x, tip.y); quadraticTo((c.x + tip.x) / 2 + w * .1f, c.y - h * .12f, c.x - w * .08f + i * w * .16f, c.y - h * .02f); close() }; drawPath(p, Brush.verticalGradient(listOf(lerp(cap[i], Color.White, .2f), cap[i]), tip.y, c.y)); drawPath(p, Color(0xFF2B2030), style = Stroke(w * .012f)); drawCircle(RummyGold, w * .05f, tip); drawCircle(Color(0xFF8A5A10), w * .05f, tip, style = Stroke(w * .01f)) }
    drawCircle(Color(0xFFFFE2CC), w * .15f, c + Offset(0f, h * .07f)); drawCircle(Color(0xFF2B2030), w * .02f, c + Offset(-w * .05f, h * .06f)); drawCircle(Color(0xFF2B2030), w * .02f, c + Offset(w * .05f, h * .06f))
    drawArc(Color(0xFFC81E30), 20f, 140f, false, c + Offset(-w * .07f, h * .07f), Size(w * .14f, h * .05f), style = Stroke(w * .018f, cap = StrokeCap.Round))
    drawRoundRect(RummyGold, Offset(w * .2f, c.y - h * .03f), Size(w * .6f, h * .04f), CornerRadius(h * .02f))
    val m = ink.measure("Joker", TextStyle(Color(0xFFC81E30), fontSize = (w * .15f / density).sp / fontScale, fontWeight = FontWeight.Black))
    drawText(m, topLeft = Offset(w / 2 - m.size.width / 2f, h * .07f)); rotate(180f) { drawText(m, topLeft = Offset(w / 2 - m.size.width / 2f, h * .07f)) }
}

private fun DrawScope.rummySlots(p: RummyPlan, art: CardArt, s: RummyState, yours: Boolean, picked: Boolean, ink: TextMeasurer) {
    drawSlot(p.stock, art); drawSlot(p.pile, art)
    if (yours && s.phase == RummyPhase.DISCARD || s.finish != null) drawSlot(p.finish, art) { c -> if (s.finish == null) { val m = ink.measure("Finish", TextStyle(Color.White.copy(alpha = if (picked) .9f else .6f), fontSize = (13.dp.toPx() / density).sp / fontScale, fontWeight = FontWeight.Black)); drawText(m, topLeft = c - Offset(m.size.width / 2f, m.size.height / 2f)) } }
    if (s.wild != null) { val m = ink.measure("Wild", TextStyle(Color.White, fontSize = (13.dp.toPx() / density).sp / fontScale, fontWeight = FontWeight.Black)); val c = Offset(p.wildAt.x + p.cw * .5f - p.ch * .42f, p.stock.y + p.ch + 12 * p.dp); drawRoundRect(Color.Black.copy(alpha = .35f), c - Offset(m.size.width / 2f + 8 * p.dp, m.size.height / 2f), Size(m.size.width + 16 * p.dp, m.size.height.toFloat()), CornerRadius(9 * p.dp)); drawText(m, topLeft = c - Offset(m.size.width / 2f, m.size.height / 2f)) }
}

/** A band under each group, with what it is: pure sequence, sequence, set, or the points it would cost. */
private fun DrawScope.rummyBands(p: RummyPlan, groups: List<List<Card>>, wild: Int, ink: TextMeasurer) {
    val (spots, _) = p.hand(groups); val dp = p.dp
    groups.forEachIndexed { gi, g ->
        if (g.isEmpty()) return@forEachIndexed; val k = Rummy13.kind(g, wild); val x0 = spots[gi].first().x - 3 * dp; val x1 = spots[gi].last().x + p.cw + 3 * dp; val y1 = spots[gi].first().y + p.ch + 16 * dp; val y0 = spots[gi].first().y + p.ch * .5f
        // Long words give way to short ones when a group is narrow, so labels never run into each other.
        val pts = g.sumOf { Rummy13.value(it, wild) }; val style = TextStyle(if (k == Rummy13.BAD) Color.White else Color(0xFF2A1E40), fontSize = (13.dp.toPx() / density).sp / fontScale, fontWeight = FontWeight.Black)
        val words = if (k == Rummy13.BAD) listOf("$pts points", "$pts") else listOf(Rummy13.KindWords[k], if (k == Rummy13.PURE) "Pure" else Rummy13.KindWords[k])
        val m = words.map { ink.measure(it, style) }.firstOrNull { it.size.width + 10 * dp <= x1 - x0 } ?: ink.measure(words.last(), style)
        val bw = maxOf(x1 - x0, m.size.width + 8 * dp); val cx = (x0 + x1) / 2
        drawRoundRect(Color.Black.copy(alpha = .25f), Offset(cx - bw / 2, y0 + 2 * dp), Size(bw, y1 - y0), CornerRadius(9 * dp))
        drawRoundRect(if (k == Rummy13.BAD) Color(0xFF3A2A5E).copy(alpha = .85f) else RummyBands[k], Offset(cx - bw / 2, y0), Size(bw, y1 - y0), CornerRadius(9 * dp))
        drawText(m, topLeft = Offset(cx - m.size.width / 2f, y1 - m.size.height - 1 * dp))
    }
}

private fun DrawScope.rummyStatus(p: RummyPlan, s: RummyState, yours: Boolean, sel: Card?, note: String?, name: (Int) -> String, ink: TextMeasurer) {
    if (s.phase == RummyPhase.SETUP) return
    val dp = p.dp; val y = (p.pile.y + p.ch + p.handTop(s.groups)) / 2 - 4 * dp
    val line = note ?: when {
        s.phase == RummyPhase.OVER -> if (s.winner == 0) "Valid show! You win the deal" else "${name(s.winner)} wins the deal"
        s.out.getOrElse(0) { false } -> "You dropped. The others play on"
        !yours -> "${name(s.turn)} is playing"
        s.phase == RummyPhase.DRAW -> "Take a card from the pile or the stock"
        sel != null -> "Tap the open pile to throw it, or drag it to Finish"
        else -> "Group your cards, then throw one away"
    }
    parlourPill(line, Offset(p.size.width / 2, y), ink, if (s.phase == RummyPhase.OVER && s.winner == 0) Look.Leaf else Look.Cream, if (s.phase == RummyPhase.OVER && s.winner == 0) Color.White else Look.Ink)
}

/** Paisley drops in a ring, painted into the cloth. */
private fun DrawScope.rummyPaisley(c: Offset, r: Float, col: Color) {
    for (i in 0 until 8) rotate(i * 45f, c) { val tip = c + Offset(0f, -r); val p = Path().apply { moveTo(c.x, c.y - r * .35f); cubicTo(c.x + r * .32f, c.y - r * .45f, c.x + r * .22f, c.y - r * .95f, tip.x, tip.y); cubicTo(c.x - r * .05f, c.y - r * .78f, c.x - r * .26f, c.y - r * .55f, c.x, c.y - r * .35f); close() }; drawPath(p, col, style = Stroke(r * .02f)); drawCircle(col, r * .04f, c + Offset(r * .06f, -r * .55f)) }
    drawCircle(col, r * .3f, c, style = Stroke(r * .02f)); drawCircle(col, r * 1.08f, c, style = Stroke(r * .015f))
}

@Composable
private fun RummySeats(players: Int, endless: Boolean, level: Int, go: (Int) -> Unit) {
    var n by remember { mutableStateOf(players) }
    ParlourPanel("Choose your table", "You and ${n - 1} computer ${if (n == 2) "player" else "players"}. ${if (endless) "Deal after deal, as long as you like." else "${Rummy13.deals(level)} deals; the fewest points wins."}") {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) { for (k in 2..6) LookChip("$k", n == k, Modifier.weight(1f)) { n = k } }
        LookButton("Deal", Modifier.fillMaxWidth(), height = 50.dp) { go(n) }
    }
}

@Composable
private fun RummyPanel(s: RummyState, name: (Int) -> String, endless: Boolean, next: () -> Unit) {
    val over = Rummy13.matchOver(s)
    ParlourPanel(if (s.winner == 0) "You win the deal" else "${name(s.winner)} wins the deal", if (s.finish != null) "Losers count their loose cards, at most ${Rummy13.CAP}." else "Everyone else dropped.") {
        ParlourScores(listOf("", "Deal", "Total"), List(s.players) { listOf(name(it) + if (s.out[it]) " (dropped)" else "", if (it == s.winner) "0" else "${s.scores[it]}", "${s.totals[it]}") }, mark = 0)
        Text(if (endless) "Deals won: ${s.dealsWon}" else "Deal ${s.deal} of ${Rummy13.deals(s.level)}", fontSize = 13.sp, color = Look.InkSoft)
        LookButton(if (over) "New match" else "Next deal", Modifier.fillMaxWidth(), height = 50.dp) { next() }
    }
}

private fun rummyWords(s: RummyState, name: (Int) -> String) = buildString {
    append("Rummy with ${s.players} players. "); if (s.phase == RummyPhase.SETUP) { append("Choose how many players."); return@buildString }
    s.wild?.let { append("Wild card: ${if (Rummy13.printed(it)) "aces" else Cards.rankWord(it.rank) + "s"}. ") }; s.pile.lastOrNull()?.let { append("Open card: ${if (Rummy13.printed(it)) "joker" else it.words}. ") }
    val w = Rummy13.wildRank(s); s.groups.forEach { g -> val k = Rummy13.kind(g, w); append(if (k == Rummy13.BAD) "Loose: " else Rummy13.KindWords[k] + ": "); append(g.joinToString { if (Rummy13.printed(it)) "joker" else it.words }); append(". ") }
    append(if (s.turn == 0) "Your turn." else "${name(s.turn)} is playing.")
}

// ==================== HOW TO PLAY ====================

private fun DrawScope.rummyCards(w: Float, ink: TextMeasurer) = artFor(w, ink, CardPrint.CLASSIC, CardBack.ROYAL)
private fun DrawScope.rummyCloth() { drawRoundRect(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF4A68BE), Color(0xFF1A2766)), Offset(size.width * .4f, size.height * .3f), size.maxDimension * .8f), size = size, cornerRadius = CornerRadius(size.height * .08f)) }
private fun DrawScope.rummyGuideBand(x0: Float, x1: Float, y: Float, h: Float, k: Int, ink: TextMeasurer) { drawRoundRect(RummyBands[k], Offset(x0, y), Size(x1 - x0, h), CornerRadius(h * .3f)); clothWords(Rummy13.KindWords[k], Offset((x0 + x1) / 2, y + h * .8f), h * .22f, Color(0xFF2A1E40), ink) }
private fun DrawScope.rummyGuideCard(a: CardArt, c: Card, at: Offset, wild: Int, ink: TextMeasurer, turn: Float = 1f, lift: Float = 0f, tilt: Float = 0f) = drawCard(a, c, at, turn, lift, tilt, picture = if (turn > .5f) rummyFace(a, c, wild, ink) else null)

internal val Rummy13Guide = listOf(
    GuidePage("Group all thirteen", "Make sequences of one suit and sets of one rank. Drag cards between groups; Sort does it for you.", 3.6f) { t, ink ->
        rummyCloth(); val a = rummyCards(size.width * .13f, ink); val y = size.height * .3f; val k = parlourEase(t, .6f, 1.4f)
        rummyGuideBand(size.width * .04f, size.width * .04f + a.w * 2.2f, y + a.h * .55f, a.h * .7f, 0, ink); rummyGuideBand(size.width * .5f, size.width * .5f + a.w * 2.2f, y + a.h * .55f, a.h * .7f, 2, ink)
        Cards.list("4H 5H 6H").forEachIndexed { i, c -> rummyGuideCard(a, c, Offset(size.width * .05f + i * a.w * .6f, y), 0, ink) }
        Cards.list("9S 9D").forEachIndexed { i, c -> rummyGuideCard(a, c, Offset(size.width * .51f + i * a.w * .6f, y), 0, ink) }
        val from = Offset(size.width * .78f, size.height * .66f); val to = Offset(size.width * .51f + 2 * a.w * .6f, y); rummyGuideCard(a, Cards.of("9C"), from + (to - from) * k, 0, ink, 1f, parlourHump(k), (1 - k) * 8f)
    },
    GuidePage("Jokers fill any gap", "Printed jokers and every card of the wild rank stand in for any card, but not in a pure sequence.", 3.4f) { t, ink ->
        rummyCloth(); val a = rummyCards(size.width * .15f, ink); val y = size.height * .26f; val k = parlourEase(t, .5f, 1.2f)
        rummyGuideBand(size.width * .12f, size.width * .12f + a.w * 2.35f, y + a.h * .55f, a.h * .7f, 1, ink)
        listOf(Cards.of("7C"), Card(104), Cards.of("9C")).forEachIndexed { i, c -> rummyGuideCard(a, c, Offset(size.width * .13f + i * a.w * .62f, y - if (i == 1) (1 - k) * a.h * .5f else 0f), 3, ink) }
        rummyGuideCard(a, Cards.of("3H"), Offset(size.width * .66f, y), 3, ink, 1f, .2f * parlourHump(t / 3.4f), 6f)
    },
    GuidePage("Take one, throw one", "Take the open card or one from the stock, then throw one away on the open pile.", 3.2f) { t, ink ->
        rummyCloth(); val a = rummyCards(size.width * .17f, ink); val stock = Offset(size.width * .25f, size.height * .1f); val pile = Offset(size.width * .55f, size.height * .1f)
        for (i in 0..3) drawCard(a, null, stock - Offset(i * 1.5f, i * 1.5f), 0f); rummyGuideCard(a, Cards.of("KD"), pile, 0, ink)
        val k = parlourEase(t, .3f, 1f); val q = parlourEase(t, 1.7f, 2.4f); val hand = Offset(size.width * .3f, size.height * .6f)
        drawCard(a, Cards.of("2S"), stock + (hand - stock) * k, k, parlourHump(k)); rummyGuideCard(a, Cards.of("QC"), Offset(size.width * .55f, size.height * .6f) + (pile - Offset(size.width * .55f, size.height * .6f)) * q, 0, ink, 1f, parlourHump(q), q * 6f)
    },
    GuidePage("Show to win the deal", "With every card grouped, two sequences and one of them pure, drop your last card on Finish.", 3.6f) { t, ink ->
        rummyCloth(); val a = rummyCards(size.width * .1f, ink); val y = size.height * .2f
        Cards.list("AS 2S 3S 7D 8D 9D TD QH QS QC 5C 6C 7C").forEachIndexed { i, c -> rummyGuideCard(a, c, Offset(size.width * .03f + i * a.w * .62f + (if (i >= 3) a.w * .3f else 0f) + (if (i >= 7) a.w * .3f else 0f) + (if (i >= 10) a.w * .3f else 0f), y), 0, ink) }
        val k = parlourEase(t, .8f, 1.5f); val from = Offset(size.width * .45f, size.height * .62f); val to = Offset(size.width * .75f, size.height * .55f); drawCard(a, Cards.of("KH"), from + (to - from) * k, 1f - k, parlourHump(k))
        val q = parlourEase(t, 1.8f, 2.3f); if (q > 0f) { drawWinGlow(Offset(size.width * .5f, size.height * .78f), size.width * .3f, q, RummyGold); clothWords("Valid show!", Offset(size.width * .4f, size.height * .8f), size.width * .065f, Color.White, ink) }
    }
)

/** A pure sequence with a joker beside it. */
internal fun DrawScope.rummy13Cover(ink: TextMeasurer) {
    val u = minOf(size.width, size.height); val a = rummyCards(u * .27f, ink); val c = Offset(center.x, center.y + u * .03f)
    drawWinGlow(c, u * .5f, .5f, RummyGold)
    listOf(Cards.of("4H"), Cards.of("5H"), Cards.of("6H"), Card(104)).forEachIndexed { i, card -> val q = i - 1.5f; rummyGuideCard(a, card, Offset(c.x - a.w / 2 + q * a.w * .55f, c.y - a.h / 2 + q * q * a.h * .04f), 0, ink, 1f, .25f, q * 8f) }
}
