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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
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
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.FoleyEffect
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.games.*
import com.topgames.core.games.ColourEvent.What
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

@Composable
internal fun ColourMatchGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { ColourMatchTable(game, state, store, endless) }
}

private fun sorted(hand: List<Card>) = hand.sortedWith(compareBy({ ColourMatch.colour(it).let { k -> if (k < 0) 9 else k } }, { it.id }))

/** Places on one table. Seat 0 is below, 1 at the left, 2 across, 3 at the right: clockwise. */
private class MatchPlan(val size: Size, d: Density, val wide: Boolean) {
    val cw: Int; val ch: Float; val r: Float; val deck: Offset; val heap: Offset; val mid: Offset; val small = .36f; val middle = .86f; private val edge: Float; private val least: Float
    init {
        with(d) {
            edge = (BaizeRim + 6.dp).toPx(); least = 36.dp.toPx(); val w = size.width; val h = size.height
            cw = minOf(if (wide) h * .30f / CARD_RATIO else minOf(w * .240f, h * .205f / CARD_RATIO), 104.dp.toPx()).toInt().coerceAtLeast(18); ch = cw * CARD_RATIO; r = minOf(if (wide) h * .085f else w * .078f, 38.dp.toPx())
            mid = Offset(w / 2, if (wide) h * .415f else h * .405f); deck = mid - Offset(cw * .52f, 0f); heap = mid + Offset(cw * .52f, 0f)
        }
    }
    val faces = with(d) { listOf(Offset(size.width / 2, size.height), Offset(edge + r + 8.dp.toPx(), size.height * (if (wide) .36f else .27f)), if (wide) Offset(size.width / 2 - cw * 1.1f, edge + r + 3.dp.toPx()) else Offset(size.width / 2 - cw * .62f, edge + r + 8.dp.toPx()), Offset(size.width - edge - r - 8.dp.toPx(), size.height * (if (wide) .36f else .27f))) }
    /** The small closed cards beside or under a face. */
    private fun back(p: Int, i: Int, n: Int): Offset { val w = cw * small; val across = p == 2; val room = if (across) cw * 1.35f else r * 2.1f; val step = minOf(w * .42f, (room - w).coerceAtLeast(1f) / (n - 1).coerceAtLeast(1)); return if (across) faces[2] + Offset(r * 1.45f + w / 2 + i * step, 0f) else faces[p] + Offset((i - (n - 1) / 2f) * step, r * 1.78f + ch * small / 2) }
    private fun corner(c: Offset) = Offset((c.x - cw / 2f).roundToInt().toFloat(), (c.y - ch / 2f).roundToInt().toFloat())
    private fun perRow(n: Int): Int { val fit = ((size.width - 2 * edge - cw) / least).toInt() + 1; val rows = ceil(n / fit.toFloat()).toInt().coerceIn(1, if (wide) 1 else 3); return ceil(n / rows.toFloat()).toInt().coerceAtLeast(1) }
    fun rows(n: Int) = ceil(n / perRow(n).toFloat()).toInt().coerceAtLeast(1)
    /** Middle of card [i] of your [n] cards, in up to three rows. */
    fun mine(i: Int, n: Int): Offset {
        val per = perRow(n); val rows = rows(n); val row = i / per; val here = if (row == rows - 1) n - per * (rows - 1) else per; val k = i % per; val room = size.width - 2 * edge - cw * 1.06f
        val step = minOf(cw * .86f, room / (here - 1).coerceAtLeast(1)); return Offset(size.width / 2 + (k - (here - 1) / 2f) * step, size.height - edge - ch * .56f - (rows - 1 - row) * ch * .58f)
    }
    fun handTop(n: Int) = size.height - edge - ch * 1.06f - (rows(n) - 1) * ch * .58f
    fun places(s: ColourState, legal: Set<Card>, yours: Boolean, wait: (Card) -> Float, bend: Float, gathered: Boolean): List<Placed> = buildList {
        if (gathered) { (s.deck + s.heap + s.hands.flatten()).forEachIndexed { i, c -> add(Placed(c, corner(deck), false, i, (i % 7) * .02f, size = middle)) }; return@buildList }
        s.deck.takeLast(16).forEachIndexed { i, c -> add(Placed(c, corner(deck) + packStep(i, cw, 4), false, i, wait(c), size = middle)) }
        s.heap.takeLast(5).forEachIndexed { i, c -> add(Placed(c, corner(heap), true, 100 + i, wait(c), bend, tilt = ((c.id * 53) % 15 - 7) * 1.3f, size = middle)) }
        for (p in 1..3) { val n = s.hands[p].size; s.hands[p].forEachIndexed { i, c -> add(Placed(c, corner(back(p, i, n)), false, 200 + p * 40 + i, wait(c), bend, size = small)) } }
        val hand = sorted(s.hands[0]); hand.forEachIndexed { i, c -> val up = c in legal; add(Placed(c, corner(mine(i, hand.size) - Offset(0f, if (up) ch * .10f else 0f)), true, 400 + i, wait(c), bend, dim = yours && legal.isNotEmpty() && !up)) }
    }
    val deckAt get() = corner(deck)
    fun box(c: Offset, k: Float = 1f) = Rect(c.x - cw * k / 2, c.y - ch * k / 2, c.x + cw * k / 2, c.y + ch * k / 2)
}

private class Bubble(val who: Int, val text: String, val id: Int)

@Composable
private fun ColourMatchTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<ColourState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.hands.size == 4 && it.heap.isNotEmpty() }
    var now by remember(session) { mutableStateOf(saved ?: ColourMatch.new(level, endless, Random.nextLong())) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer(64); val motion = remember(session) { CardMotion() }; val sparks = remember(session) { Sparks() }
    var plan by remember(session) { mutableStateOf<MatchPlan?>(null) }; var hint by remember(session) { mutableStateOf<Pair<Card?, Int>?>(null) }; var gathered by remember(session) { mutableStateOf(false) }; var dealing by remember(session) { mutableStateOf(saved == null) }
    val bubbles = remember(session) { mutableStateListOf<Bubble>() }; val mood = remember(session) { mutableStateListOf(0f, 0f, 0f, 0f) }; var cheer by remember(session) { mutableStateOf<String?>(null) }; var panel by remember(session) { mutableStateOf(false) }
    val over = now.phase == ColourPhase.OVER; val goal = ColourMatch.goal(level); val skill = if (endless) .65f else ColourBot.skill(level)
    val yours = now.turn == 0 && !over && !dealing && !gathered && now.owes < 0; val legal = if (yours) ColourMatch.playable(now).toSet() else emptySet()
    LaunchedEffect(motion) { motion.landed = { store.playCardSnap() } }

    fun say(who: Int, text: String) { val b = Bubble(who, text, Random.nextInt()); bubbles.removeAll { it.who == who }; bubbles += b; scope.launch { delay(1500); bubbles.removeAll { it.id == b.id } } }
    fun feel(who: Int, m: Float) { mood[who] = m; scope.launch { delay(1400); if (mood[who] == m) mood[who] = 0f } }
    /** Shows what just happened: cards fly by themselves, the rest is said in bubbles. */
    fun show(next: ColourState, dealt: List<Card> = emptyList()) {
        val before = now; hint = null; val fresh = next.hands.flatten().toSet() - before.hands.flatten().toSet(); var i = 0; val order = fresh.associateWith { i++ * .10f + if (next.events.any { it.what == What.PLAY }) .30f else 0f }
        motion.next = Flight(.06f) { order[it] ?: 0f }; store.playCardSlide(); if (fresh.size > 1) scope.launch { repeat(fresh.size) { delay(100); store.playCardSlide() } }
        for (e in next.events) when (e.what) {
            What.SKIP -> { say(e.other, "Skipped"); feel(e.other, -1f) }; What.TWO -> { say(e.other, "+2 cards"); feel(e.other, -1f); feel(e.who, 1f) }; What.FOUR -> { say(e.other, "+4 cards"); feel(e.other, -1f); feel(e.who, 1f) }; What.TURN -> say(e.who, "Turn round")
            What.FORGOT -> { say(e.who, "${MatchNames[e.who.coerceIn(0, 3)]}: +2 cards"); feel(e.who, -1f) }; What.CALL -> { say(e.who, "Last card!"); feel(e.who, 1f); store.playClip("marimba_win_note.wav", 8, .35f) }; What.DRAW -> if (e.who != 0 && next.phase != ColourPhase.DREW) feel(e.who, -1f); else -> {}
        }
        val top = next.heap.last(); if (next.events.any { it.what == What.PLAY } && next.phase != ColourPhase.CHOOSE) plan?.let { p ->
            if (ColourMatch.sign(top) != ColourSign.NUMBER) scope.launch { delay(240); sparks.burst(p.heap, MatchColours[next.colour], p.cw * .5f, 14, 1f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
            if (ColourMatch.colour(top) < 0 && next.events[0].who != 0) say(next.events[0].who, ColourMatch.ColourWords[next.colour].replaceFirstChar { it.uppercase() })
        }
        now = next
    }
    fun nextRound() { if (!over || gathered) return; panel = false; scope.launch { gathered = true; store.playCardRiffle(); delay(560); now = ColourMatch.round(now); dealing = true; gathered = false } }
    // Dealing: one card each, seven times round.
    LaunchedEffect(session, dealing) { if (!dealing) return@LaunchedEffect; store.playCardRiffle(); repeat(14) { delay(100); store.playCardSlide() }; delay(700); dealing = false }
    // The others play by themselves, at a calm pace.
    LaunchedEffect(session, now.step, dealing, gathered, finished) {
        if (dealing || gathered || finished || now.phase == ColourPhase.OVER) return@LaunchedEffect
        val luck = CardRandom(now.luck * 31 + now.step)
        if (now.owes >= 0) {
            val p = now.owes
            if (p == 0) { delay(2600); if (now.owes == 0) show(ColourMatch.forgot(now)) }
            else if (ColourBot.calls(level, luck)) { delay(520); show(ColourMatch.call(now, p)) } else { delay(1100); show(ColourMatch.forgot(now)) }
            return@LaunchedEffect
        }
        if (now.turn == 0) return@LaunchedEffect
        delay(if (now.phase == ColourPhase.DREW) 620 else 980)
        val (card, pick) = ColourBot.choose(ColourBot.view(now), skill, luck)
        show(if (card != null) ColourMatch.play(now, card, if (ColourMatch.colour(card) < 0) pick else -1) else if (now.phase == ColourPhase.DREW) ColourMatch.keep(now) else ColourMatch.draw(now))
    }
    LaunchedEffect(session, over) {
        if (!over || finished) return@LaunchedEffect
        delay(520); val w = now.winner; val p = plan
        if (w == 0) { cheer = "You are out!"; store.playEffect(FoleyEffect.SUGAR_WIN); haptic.performHapticFeedback(HapticFeedbackType.LongPress); p?.let { repeat(3) { i -> sparks.burst(it.heap + Offset((i - 1) * it.cw * .9f, 0f), MatchColours[i], it.cw * .6f, 16, 1.3f) } } } else { mood[w] = 1f; cheer = "${MatchNames[w]} is out!"; store.playEffect(FoleyEffect.WOOD_THUD) }
        if (endless) store.updateVaultBestScore(game, now.wins)
        delay(1500); cheer = null
        if (ColourMatch.matchOver(now)) { finished = true; if (w == 0) store.recordVaultWin(game, now.points[0], "Level $level done!", ColourMatch.stars(now)) else store.recordVaultLoss(game, "${MatchNames[w]} wins this one", "You had ${now.points[0]} points. The next deal may be yours.") } else panel = true
    }
    fun take() { if (!yours) return; if (now.phase == ColourPhase.DREW) show(ColourMatch.keep(now)) else if (now.phase == ColourPhase.PLAY) show(ColourMatch.draw(now)) }
    fun lay(c: Card) { if (!yours) return; if (c in legal) { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); show(ColourMatch.play(now, c)) } else { motion.shake(listOf(c)); store.playTap() } }
    fun call() { if (ColourMatch.mayCall(now, 0) && !dealing) show(ColourMatch.call(now, 0)) }
    fun help() { if (!yours || now.phase == ColourPhase.CHOOSE && now.pending == null) return; val v = ColourBot.view(now); val h = if (now.phase == ColourPhase.CHOOSE) null to (0..3).maxByOrNull { k -> v.mine.count { ColourMatch.colour(it) == k } }!! else ColourBot.choose(v, 1f, CardRandom(now.step.toLong())); now = now.copy(hints = now.hints + 1); hint = h; store.playTap(); scope.launch { delay(2800); if (hint === h) hint = null } }

    val rival = (1..3).maxByOrNull { now.points[it] }!!
    CardRoom(
        top = { m, wide -> SlimGoal(m, if (endless) "Endless · round ${now.round}" else "Level $level · first to $goal", if (endless) null else now.points[0] / goal.toFloat(), if (endless) listOf("rounds won" to "${now.wins}", "points" to grouped(now.points[0])) else listOf("you" to "${now.points[0]}", (if (now.points[rival] == 0) "others" else MatchNames[rival]) to "${now.points[rival]}"), wide) },
        tools = { m, wide ->
            val may = ColourMatch.mayCall(now, 0) && !dealing
            ToolGrid(m, wide, { ToolTile(it, Icons.Rounded.Campaign, "Last card", active = may, ready = may) { call() } },
                { ToolTile(it, if (now.phase == ColourPhase.DREW && yours) Icons.Rounded.Check else Icons.Rounded.Style, if (now.phase == ColourPhase.DREW && yours) "Keep it" else "Take one", active = hint != null && hint!!.first == null && now.phase != ColourPhase.CHOOSE, ready = yours && now.phase != ColourPhase.CHOOSE) { take() } },
                { ToolTile(it, Icons.Rounded.Lightbulb, "Hint", active = hint != null, ready = yours) { help() } }, { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !dealing && !gathered) })
        }
    ) { wide ->
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val area = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat()); val density = LocalDensity.current; val here = remember(area, density, wide) { MatchPlan(area, density, wide) }; val art = rememberCardArt(here.cw, CardPrint.CLASSIC, CardBack.PETALS); val shown = remember(motion) { arrayOfNulls<Any>(4) }; val focus = remember { FocusRequester() }
            SideEffect {
                plan = here
                if (shown[0] !== now || shown[1] !== here || shown[2] != gathered || shown[3] != legal) {
                    val f = motion.next ?: Flight(); motion.next = null; val w = here.cw.toFloat(); val round = shown[0] as? ColourState
                    if (dealing && round?.round != now.round) {
                        val turnOf = HashMap<Card, Int>(); for (i in 0 until ColourMatch.START) for (p in 0..3) now.hands[(now.turn + p) % 4].getOrNull(i)?.let { turnOf[it] = i * 4 + p }; turnOf[now.heap.last()] = 29; var z = 0
                        for (c in now.deck.takeLast(16)) motion.put(c, here.deckAt, false, z++); for (c in turnOf.keys.sortedByDescending { turnOf[it] }) motion.put(c, here.deckAt, false, 30 + z++)
                        motion.settle(here.places(now, emptySet(), false, { c -> (turnOf[c] ?: 0) * .048f }, .06f, false), w)
                    } else motion.settle(here.places(now, legal, yours, f.wait, f.bend, gathered), w, jump = shown[0] == null || shown[1] !== here)
                    shown[0] = now; shown[1] = here; shown[2] = gathered; shown[3] = legal
                }
            }
            LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
            val busy by rememberUpdatedState(!yours); val fire by rememberUpdatedState<(Card) -> Unit>({ lay(it) }); val more by rememberUpdatedState({ if (yours && now.phase == ColourPhase.PLAY) take() })
            val waits = hint != null || yours && legal.isEmpty() && now.phase == ColourPhase.PLAY; val pulse = if (waits) rememberInfiniteTransition().animateFloat(.30f, 1f, infiniteRepeatable(tween(560, easing = LinearEasing), RepeatMode.Reverse)) else null
            val flip by animateFloatAsState(now.way.toFloat(), spring(dampingRatio = .7f, stiffness = 120f)); val tint by androidx.compose.animation.animateColorAsState(MatchColours[now.colour], tween(260))
            Baize(BaizeColour.PLUM, Modifier.fillMaxSize(), mark = null)
            Box(
                Modifier.fillMaxSize().semantics { contentDescription = matchWords(now) }.focusRequester(focus).onKeyEvent { e -> if (e.type != KeyEventType.KeyDown) false else when (e.key) { Key.Spacebar -> { take(); true }; Key.L -> { call(); true }; Key.H -> { help(); true }; else -> false } }.focusable()
                    .pointerInput(here) {
                        awaitEachGesture {
                            val down = awaitFirstDown(); if (busy) return@awaitEachGesture; down.consume(); val hand = sorted(now.hands[0]); val up = ColourMatch.playable(now)
                            val i = listOf(1f, 1.10f).firstNotNullOfOrNull { k -> hand.indices.reversed().firstOrNull { here.box(here.mine(it, hand.size) - Offset(0f, if (hand[it] in up) here.ch * .10f else 0f), k).contains(down.position) } }
                            if (i != null) fire(hand[i]) else if (here.box(here.deck, 1.2f).contains(down.position)) more()
                        }
                    }
            ) {
                Canvas(Modifier.fillMaxSize()) { ring(here, tint, now.colour, flip); if (waits && legal.isEmpty() && now.phase == ColourPhase.PLAY || hint != null && hint!!.first == null && now.phase == ColourPhase.PLAY) withTransform({ scale(here.middle, here.middle, here.deck) }) { drawCardGlow(art, here.deckAt + packStep(15, here.cw, 4), pulse?.value ?: 0f) } }
                for (p in 1..3) Player(p, here, now, mood[p], density, now.turn == p && !over && !dealing)
                CardLayer(motion, art, Modifier.fillMaxSize(), { art.match(it, ink) }) { c, at -> if (hint?.first == c) drawCardGlow(art, at, pulse?.value ?: 0f) else if (c in legal) drawCardGlow(art, at, .42f, Color(0xFFFFF4C8)) }
                for (p in 1..3) NameTag(MatchNames[p], here.faces[p] + Offset(0f, here.r * 1.12f), density)
                for (p in 1..3) CountTag("${now.hands[p].size}", here.faces[p] + Offset(here.r * .78f, -here.r * .78f), density, now.hands[p].size == 1)
            }
            val line = when { over || dealing -> null; now.owes == 0 -> "Say last card!"; now.turn != 0 -> "${MatchNames[now.turn]} is playing"; now.phase == ColourPhase.CHOOSE -> null; now.phase == ColourPhase.DREW -> "Play it or keep it"; legal.isEmpty() -> "No match. Take one."
                now.hands[0].size == 2 && ColourMatch.mayCall(now, 0) -> "Call last card first"
                now.step == 0 -> "Match colour or symbol"
                else -> "Your turn" }
            if (line != null) with(density) { val tight = wide && here.handTop(1) - 48.dp.toPx() < here.mid.y + here.ch * .70f; Box(if (tight) Modifier.align(Alignment.TopStart).offset(BaizeRim + 10.dp, BaizeRim + 8.dp) else Modifier.align(Alignment.TopCenter).offset(y = (here.handTop(now.hands[0].size) - here.ch * .06f).toDp() - 38.dp)) { Surface(shape = CircleShape, color = Look.Cream, contentColor = Look.Ink, shadowElevation = 5.dp) { Text(line, Modifier.padding(horizontal = 14.dp, vertical = 5.dp), fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1) } } }
            for (b in bubbles) key(b.id) { Speech(b, here, density) }
            SparkLayer(sparks, Modifier.fillMaxSize()); Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
            AnimatedVisibility(now.phase == ColourPhase.CHOOSE && now.turn == 0, Modifier.align(Alignment.Center), enter = scaleIn(spring(.6f, 420f), .7f) + fadeIn(), exit = scaleOut(tween(120), .8f) + fadeOut(tween(120))) { ColourPick(hint?.second?.takeIf { now.phase == ColourPhase.CHOOSE } ?: -1) { k -> if (now.phase == ColourPhase.CHOOSE) show(ColourMatch.choose(now, k)) } }
            AnimatedVisibility(panel, Modifier.align(Alignment.Center), enter = scaleIn(spring(.65f, 380f), .8f) + fadeIn(), exit = scaleOut(tween(120), .9f) + fadeOut(tween(120))) { RoundPanel(now, endless, goal) { nextRound() } }
        }
    }
}

@Composable
private fun Player(p: Int, here: MatchPlan, s: ColourState, mood: Float, d: Density, active: Boolean) = with(d) {
    val k by animateFloatAsState(if (active) 1f else 0f, tween(220)); val m by animateFloatAsState(mood, tween(200)); val r = here.r; val c = here.faces[p]
    Canvas(Modifier.offset((c.x - r * 1.5f).toDp(), (c.y - r * 1.5f).toDp()).size((r * 3f).toDp())) {
        if (k > .01f) { drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFE27A).copy(alpha = .75f * k), Color.Transparent), center, r * 1.5f), r * 1.5f); drawCircle(Color(0xFFFFD45E).copy(alpha = k), r * 1.14f, style = Stroke(r * .12f)) }
        matchPlayer(p, center, r * (.94f + .06f * k), m)
    }
}

@Composable
private fun NameTag(text: String, at: Offset, d: Density) = with(d) { Box(Modifier.offset(at.x.toDp() - 40.dp, at.y.toDp() - 10.dp).width(80.dp), contentAlignment = Alignment.Center) { Surface(shape = CircleShape, color = Look.Cream, contentColor = Look.Ink, shadowElevation = 3.dp) { Text(text, Modifier.padding(horizontal = 8.dp, vertical = 1.dp), fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1) } } }

@Composable
private fun CountTag(text: String, at: Offset, d: Density, last: Boolean) = with(d) {
    Box(Modifier.offset(at.x.toDp() - 16.dp, at.y.toDp() - 12.dp).width(32.dp), contentAlignment = Alignment.Center) { Surface(Modifier.height(24.dp).widthIn(min = 24.dp), shape = CircleShape, color = if (last) Color(0xFFD2473F) else Look.Cream, contentColor = if (last) Color.White else Look.Ink, shadowElevation = 4.dp) { Box(Modifier.padding(horizontal = 6.dp), contentAlignment = Alignment.Center) { Text(text, fontSize = 14.sp, lineHeight = 16.sp, fontWeight = FontWeight.Black) } } }
}

@Composable
private fun BoxScope.Speech(b: Bubble, here: MatchPlan, d: Density) = with(d) {
    var up by remember { mutableStateOf(false) }; LaunchedEffect(Unit) { up = true }
    val x = here.faces[b.who].x; val y = if (b.who == 0) here.handTop(7) - here.ch * .55f else here.faces[b.who].y - here.r * (if (b.who == 2) -.4f else 2.1f); val left = x < here.size.width * .3f; val right = x > here.size.width * .7f
    AnimatedVisibility(up, Modifier.align(if (left) Alignment.TopStart else if (right) Alignment.TopEnd else Alignment.TopCenter).offset(x = if (left) 14.dp else if (right) (-14).dp else if (b.who == 2) 0.dp else 0.dp, y = y.toDp()), enter = scaleIn(spring(.5f, 420f), .5f) + fadeIn(), exit = fadeOut()) { Surface(shape = RoundedCornerShape(14.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 7.dp) { Text(b.text, Modifier.padding(horizontal = 11.dp, vertical = 6.dp), fontSize = 14.sp, lineHeight = 17.sp, fontWeight = FontWeight.Black, maxLines = 1) } }
}

/** Arrows round the two packs: which way the turns go and which colour counts. */
private fun DrawScope.ring(p: MatchPlan, color: Color, sign: Int, flip: Float) {
    val rx = p.cw * 1.39f; val ry = p.ch * .70f; val w = p.cw * .075f; val k = if (flip < 0) minOf(flip, -.04f) else maxOf(flip, .04f)
    withTransform({ scale(k, 1f, p.mid) }) {
        for ((a, sweep) in listOf(198f to 144f, 18f to 144f)) {
            drawArc(Color.Black.copy(alpha = .22f), a, sweep, false, p.mid - Offset(rx, ry - w * .4f), Size(2 * rx, 2 * ry), style = Stroke(w * 1.5f, cap = StrokeCap.Round)); drawArc(Color.White.copy(alpha = .9f), a, sweep, false, p.mid - Offset(rx, ry), Size(2 * rx, 2 * ry), style = Stroke(w * 1.35f, cap = StrokeCap.Round)); drawArc(color, a, sweep, false, p.mid - Offset(rx, ry), Size(2 * rx, 2 * ry), style = Stroke(w * .90f, cap = StrokeCap.Round))
            val t = (a + sweep) * PI.toFloat() / 180f; val e = p.mid + Offset(cos(t) * rx, sin(t) * ry); val dir = Offset(-sin(t) * rx, cos(t) * ry).let { it / it.getDistance() }; val side = Offset(-dir.y, dir.x)
            fun tip(s: Float) = Path().apply { val o = e + dir * w * .4f; val n = o + dir * w * (2.4f * s); moveTo(n.x, n.y); val l = o + side * w * (1.65f * s) - dir * w * .3f * s; val q = o - side * w * (1.65f * s) - dir * w * .3f * s; lineTo(l.x, l.y); lineTo(q.x, q.y); close() }
            drawPath(tip(1.25f), Color.White.copy(alpha = .9f)); drawPath(tip(.95f), color)
        }
    }
    val b = if (p.wide) p.mid + Offset(rx, 0f) else p.mid - Offset(0f, ry); val r = p.cw * .20f; drawCircle(Color.Black.copy(alpha = .25f), r * 1.12f, b + Offset(0f, r * .12f)); drawCircle(Color.White, r * 1.12f, b); drawCircle(Brush.verticalGradient(listOf(lerp(color, Color.White, .18f), color), b.y - r, b.y + r), r * .94f, b); matchSign(sign, b, r * .56f, Color.White)
}

@Composable
private fun ColourPick(tip: Int, pick: (Int) -> Unit) = Surface(shape = RoundedCornerShape(26.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 14.dp) {
    Column(Modifier.width(252.dp).padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Choose a colour", fontSize = 17.sp, fontWeight = FontWeight.Black)
        for (row in listOf(0..1, 2..3)) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { for (k in row) Surface(onClick = { pick(k) }, modifier = Modifier.weight(1f).height(66.dp), shape = RoundedCornerShape(18.dp), color = MatchColours[k], contentColor = Color.White, border = if (tip == k) androidx.compose.foundation.BorderStroke(4.dp, Look.Ink) else null) { Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) { Canvas(Modifier.size(28.dp)) { matchSign(k, center, size.width * .46f, Color.White) }; Text(ColourMatch.ColourWords[k].replaceFirstChar { it.uppercase() }, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Black) } } }
    }
}

@Composable
private fun RoundPanel(s: ColourState, endless: Boolean, goal: Int, next: () -> Unit) = Surface(shape = RoundedCornerShape(28.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 14.dp) {
    Column(Modifier.width(290.dp).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(if (s.winner == 0) "You win the round" else "${MatchNames[s.winner.coerceIn(0, 3)]} wins the round", fontSize = 19.sp, lineHeight = 23.sp, fontWeight = FontWeight.Black); Text("${s.gained} points for the cards left", fontSize = 14.sp, lineHeight = 17.sp, color = Look.InkSoft)
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) { for (p in 0..3) Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) { Canvas(Modifier.size(50.dp)) { if (p == s.winner) drawCircle(Color(0xFFFFD45E), size.width * .5f); matchPlayer(p, center, size.width * .42f, if (p == s.winner) 1f else 0f) }; Text(MatchNames[p], fontSize = 13.sp, lineHeight = 17.sp, color = Look.InkSoft); Text("${s.points[p]}", fontSize = 18.sp, lineHeight = 21.sp, fontWeight = FontWeight.Black) } }
        if (!endless) Text("First to $goal wins the level", fontSize = 13.sp, lineHeight = 16.sp, color = Look.InkSoft); LookButton("Next round", Modifier.fillMaxWidth(), height = 50.dp) { next() }
    }
}

private fun matchWords(s: ColourState) = buildString {
    append("Colour Match. Open card: ${ColourMatch.words(s.heap.last())}. Colour ${ColourMatch.ColourWords[s.colour]}. "); for (p in 1..3) append("${MatchNames[p]} has ${s.hands[p].size}. "); append(if (s.turn == 0) "Your turn. " else "${MatchNames[s.turn]} is playing. "); append("Your cards: ${sorted(s.hands[0]).joinToString { ColourMatch.words(it) }}.")
}

// ==================== HOW TO PLAY ====================

private fun ease(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
private fun between(a: Offset, b: Offset, k: Float) = a + (b - a) * k
private fun hump(k: Float) = sin(k * PI.toFloat())
private fun DrawScope.cardFor(w: Float, ink: TextMeasurer) = artFor(w, ink, CardPrint.CLASSIC, CardBack.PETALS)
private fun DrawScope.show(a: CardArt, c: Card, at: Offset, ink: TextMeasurer, turn: Float = 1f, lift: Float = 0f, tilt: Float = 0f) = drawCard(a, null, at, turn, lift, tilt, picture = if (turn > .5f) a.match(c, ink) else null)

internal val ColourMatchGuide = listOf(
    GuidePage("Match the open card", "Lay a card with the same colour, number or sign as the open one. Cards that fit light up.", 3.6f) { t, ink ->
        val a = cardFor(size.width * .20f, ink); val heap = Offset(size.width / 2 - a.w / 2, size.height * .08f); show(a, ColourMatch.of(2, 7), heap, ink); val y = size.height * .58f; val k = ease(t, .7f, 1.2f); val q = ease(t, 2.0f, 2.5f)
        listOf(ColourMatch.of(0, 3), ColourMatch.of(2, 4), ColourMatch.of(1, 4), ColourMatch.of(3, 8)).forEachIndexed { i, c -> val m = if (i == 1) k else if (i == 2) q else 0f; val at = between(Offset(size.width * (.06f + .225f * i), y), heap, m); val glow = if (i == 1) 1f - ease(t, .5f, .8f) else if (i == 2) ease(t, 1.3f, 1.6f) * (1f - ease(t, 1.9f, 2.1f)) else 0f; drawCardGlow(a, at, glow * .9f); show(a, c, at, ink, 1f, hump(m), hump(m) * 8f) }
    },
    GuidePage("Signs change the game", "Skip a player, turn round, or make the next one take two. Petal cards choose the colour.", 3.4f) { t, ink ->
        val a = cardFor(size.width * .21f, ink); listOf(ColourMatch.of(0, ColourSign.SKIP), ColourMatch.of(1, ColourSign.TURN), ColourMatch.of(2, ColourSign.TWO), ColourMatch.of(0, ColourSign.CHOOSE)).forEachIndexed { i, c -> val k = ease(t, .15f + i * .35f, .55f + i * .35f); if (k > 0f) show(a, c, Offset(size.width * (.045f + .23f * i), size.height * (.30f + .06f * (i % 2)) + (1 - k) * a.h * .5f), ink, k, hump(k), (i - 1.5f) * 3f) }
    },
    GuidePage("Call your last card", "Down to one card? Press Last card before the next player moves, or take two.", 3.2f) { t, ink ->
        val a = cardFor(size.width * .21f, ink); val k = ease(t, .5f, 1.0f); val heap = Offset(size.width * .66f, size.height * .14f); show(a, ColourMatch.of(3, 2), heap, ink); show(a, ColourMatch.of(3, 6), between(Offset(size.width * .10f, size.height * .40f), heap, k), ink, 1f, hump(k)); show(a, ColourMatch.of(1, 5), Offset(size.width * (.28f - .08f * k), size.height * .42f), ink, 1f, 0f, 3f)
        val m = ease(t, 1.3f, 1.6f); matchPlayer(0, Offset(size.width * .72f, size.height * .74f), size.width * .12f, m); if (m > 0f) { val b = Offset(size.width * .50f, size.height * .70f); withTransform({ scale(m, m, b) }) { drawCookieStar(b, size.width * .055f, t * 40f, true) } }
    },
    GuidePage("Be the first one out", "The winner scores for every card the others still hold. Reach the goal to win the level.", 3.2f) { t, ink ->
        for (p in 0..3) { val x = size.width * (.15f + .235f * p); val win = p == 0; val k = ease(t, .4f, .9f); matchPlayer(p, Offset(x, size.height * .30f - if (win) hump((t * 1.4f) % 1f) * size.height * .03f * k else 0f), size.width * .095f, if (win) k else -k * .9f) }
        val a = cardFor(size.width * .11f, ink); for (p in 1..3) for (i in 0 until p) { val k = ease(t, 1.1f + i * .12f, 1.6f + i * .12f); drawCard(a, null, between(Offset(size.width * (.15f + .235f * p) - a.w / 2 + (i - (p - 1) / 2f) * a.w * .4f, size.height * .50f), Offset(size.width * .15f - a.w / 2, size.height * .62f), k), 0f, hump(k)) }; val m = ease(t, 1.7f, 2.0f); if (m > 0f) drawCookieStar(Offset(size.width * .15f, size.height * .70f), size.width * .07f * m, 0f, true)
    }
)

/** A fan in four colours. */
internal fun DrawScope.colourMatchCover(ink: TextMeasurer) {
    val u = minOf(size.width, size.height); val a = cardFor(u * .36f, ink); val c = Offset(center.x, center.y + u * .03f)
    listOf(ColourMatch.of(0, 7), ColourMatch.of(1, 4), ColourMatch.of(2, ColourSign.TWO), ColourMatch.of(0, ColourSign.CHOOSE)).forEachIndexed { i, card -> val q = i - 1.5f; show(a, card, Offset(c.x - a.w / 2 + q * a.w * .50f, c.y - a.h / 2 + q * q * a.h * .055f), ink, 1f, .25f, q * 11f) }
}
