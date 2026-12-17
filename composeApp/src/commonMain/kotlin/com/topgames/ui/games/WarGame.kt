package com.topgames.ui.games

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.LinearEasing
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
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.Style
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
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
import kotlinx.coroutines.launch
import kotlin.random.Random

@Composable
internal fun WarSpeedGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val mode = boardMode(game.id, state)
    key(mode) { WarTable(game, state, store, mode) }
}

private val WarGold = Color(0xFFFFD36B)
private val WarYou = Color(0xFF2FB6A0)
private val WarThem = Color(0xFFE2574C)
/** War's table: storm blue cloth in a copper rail. */
private val WarCloth = CroupierCloth(Color(0xFF4D6C92) to Color(0xFF1B2B47), Color(0xFF2C4262) to Color(0xFF0A1322), RimKind.BRASS, Color(0xFFF0B27A) to Color(0xFF8C4A22), Color(0xFFB0703E) to Color(0xFF4A2410), Color(0xFFFFC98A), 61)

/** Where everything lies. Player 0 sits at the foot, player 1 at the head. Upright the piles are above and below the battle; sideways they stand at its left. */
private class WarPlan(val size: Size, d: Density, val wide: Boolean) {
    val dp = d.density; val edge = 20 * dp; val cw: Int; val ch: Float; val r: Float
    val pile: List<Offset>; val rowY: List<Float>; val rowLeft: Float; val rowRight: Float; val seat: List<Offset>; val gauge: Rect; val mid: Float
    init {
        val w = size.width; val h = size.height
        if (!wide) {
            ch = minOf((h - 2 * edge - 40 * dp) / 4.45f, (w - 2 * edge) / 3.4f * CARD_RATIO, 190 * dp); cw = (ch / CARD_RATIO).toInt().coerceAtLeast(20)
            val gap = ((h - 2 * edge - ch * 4) / 3f).coerceAtLeast(6 * dp)
            pile = listOf(Offset(w / 2 - cw / 2f, h - edge - ch), Offset(w / 2 - cw / 2f, edge))
            rowY = listOf(edge + ch * 2 + gap * 2, edge + ch + gap); mid = edge + ch * 2 + gap * 1.5f
            rowLeft = edge; rowRight = w - edge - 22 * dp
            r = minOf(cw * .30f, 26 * dp)
            seat = listOf(Offset(pile[0].x - r * 2.2f - 8 * dp, pile[0].y + ch * .32f), Offset(pile[1].x - r * 2.2f - 8 * dp, pile[1].y + ch * .32f))
            gauge = Rect(w - edge - 12 * dp, pile[1].y + ch * .15f, w - edge - 2 * dp, pile[0].y + ch * .85f)
        } else {
            ch = minOf((h - 2 * edge - 36 * dp) / 2.3f, (w - 2 * edge) / 7.2f * CARD_RATIO, 200 * dp); cw = (ch / CARD_RATIO).toInt().coerceAtLeast(20)
            val gap = (h - 2 * edge - ch * 2).coerceAtLeast(6 * dp) / 3f
            r = minOf(cw * .30f, 28 * dp)
            val px = edge + r * 2.6f + 10 * dp
            pile = listOf(Offset(px, h - edge - gap - ch), Offset(px, edge + gap)); rowY = listOf(pile[0].y, pile[1].y); mid = h / 2
            rowLeft = px + cw * 1.35f; rowRight = w - edge - 22 * dp
            seat = listOf(Offset(edge + r * 1.3f, pile[0].y + ch * .3f), Offset(edge + r * 1.3f, pile[1].y + ch * .3f))
            gauge = Rect(w - edge - 12 * dp, pile[1].y, w - edge - 2 * dp, pile[0].y + ch)
        }
    }
    /** Left edges of the cards in a player's part of the battle: face-up cards apart, face-down cards close together. */
    fun row(n: Int, up: (Int) -> Boolean): List<Float> {
        if (n == 0) return emptyList()
        val steps = (1 until n).map { if (up(it)) cw * .58f else cw * .22f }; val want = steps.sum() + cw; val room = rowRight - rowLeft
        val k = if (want > room) ((room - cw) / steps.sum().coerceAtLeast(1f)).coerceAtLeast(.1f) else 1f
        val total = steps.sum() * k + cw; var x = ((rowLeft + rowRight) / 2 - total / 2).coerceAtLeast(rowLeft)
        if (!wide) x = minOf(x, size.width / 2 - cw / 2f)
        return List(n) { i -> if (i > 0) x += steps[i - 1] * k; x }
    }
}

private fun warUp(s: WarState, p: Int, i: Int) = i == 0 || i in s.down[p]

@Composable
private fun WarTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, mode: BoardMode) {
    val endless = mode == BoardMode.ENDLESS; val two = mode == BoardMode.FRIENDS; val slot = mode.slot(game.id)
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<WarState>(store, slot, session) { it.two == two && (two || it.endless == endless && (endless || it.level == level)) && (it.phase == WarPhase.SETUP || it.piles.sumOf { p -> p.size } + it.pots.sumOf { p -> p.size } == 52) && (two || endless || it.phase != WarPhase.OVER) }
    var now by remember(session) { mutableStateOf(saved ?: War.new(if (two) 4 else level, endless, two, Random.nextLong())) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, slot, session, inProgress = !finished) { now }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer(64); val motion = remember(session) { CardMotion() }; val sparks = remember(session) { Sparks() }
    val words = remember(session) { Duel2pSay() }
    var plan by remember(session) { mutableStateOf<WarPlan?>(null) }; var dealing by remember(session) { mutableStateOf(false) }; var auto by remember(session) { mutableStateOf(false) }
    var cheer by remember(session) { mutableStateOf<String?>(null) }; var panel by remember(session) { mutableStateOf(saved?.phase == WarPhase.OVER) }
    val face = if (endless) 2 else (level + 1) % CasinoRivals.size
    fun nameOf(p: Int) = if (two) duel2pName(p) else if (p == 0) "You" else CasinoRivals[face].name
    LaunchedEffect(motion) { motion.landed = { store.playCardSnap() } }
    LaunchedEffect(auto) { motion.pace = if (auto) 1.45f else 1f }

    fun apply(next: WarState) {
        val before = now; now = next
        if (next.pots.sumOf { it.size } > before.pots.sumOf { it.size }) store.playCardSlide()
        if (next.phase == WarPhase.WAR && before.phase != WarPhase.WAR || next.wars > before.wars) { store.playClip("tug_drum.wav", next.wars, .55f); haptic.performHapticFeedback(HapticFeedbackType.LongPress); scope.launch { cheer = if (next.wars > 1) "Double war!" else "War!"; tablePause(900); cheer = null } }
    }
    fun canTap(p: Int) = !dealing && !finished && War.canPlay(now, p)
    fun collect() {
        val s = now; if (s.phase != WarPhase.SHOWN) return
        val p = plan; val t = s.taker; val n = s.pots.sumOf { it.size }
        motion.next = Flight(if (t == 1) -.18f else .18f) { c -> (s.pots[0].indexOf(c).takeIf { it >= 0 } ?: s.pots[1].indexOf(c)).coerceAtLeast(0) * .03f }
        apply(War.collect(s))
        if (t >= 0 && p != null) {
            val at = Offset(p.pile[t].x + p.cw / 2f, p.pile[t].y + p.ch * (if (t == 0) -.05f else 1.1f))
            if (t == 0 || two) { store.playClip("marimba_win_note.wav", (now.run.coerceAtMost(8) + if (n > 2) 4 else 0), if (n > 2) .4f else .22f); words.say("+$n", at, if (t == 0) WarGold else Color.White, n > 2) }
            else words.say("+$n", at, Color.White)
            if (n > 2) sparks.burst(at, WarGold, p.cw * .5f, 14, 1.1f)
        }
    }
    fun flip(p: Int) {
        if (now.phase == WarPhase.SHOWN) { collect(); return }
        if (!canTap(p)) return
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        val s = now; motion.next = Flight(.08f) { c -> if (s.phase == WarPhase.WAR) (s.piles[0].indexOf(c).takeIf { it >= 0 } ?: s.piles[1].indexOf(c)).coerceAtLeast(0) * .07f else 0f }
        apply(if (two) War.play(s, p) else War.playBoth(s))
    }
    fun start() {
        if (dealing) return; panel = false
        scope.launch { store.playCardRiffle(); now = War.deal(now); dealing = true }
    }

    // Dealing: one card each in turn from the middle.
    LaunchedEffect(session, dealing) { if (!dealing) return@LaunchedEffect; repeat(9) { tablePause(110); store.playCardSlide() }; tablePause(700); dealing = false }
    // The winner takes the cards after a moment, sooner with the quick flip.
    LaunchedEffect(session, now.step, dealing) {
        val s = now; if (s.phase != WarPhase.SHOWN || dealing) return@LaunchedEffect
        tablePause(if (s.pots.sumOf { it.size } > 2) (if (auto) 900 else 1300) else if (auto) 420 else 780); if (now === s) collect()
    }
    // The quick flip plays every card by itself.
    LaunchedEffect(session, now.step, auto, dealing, panel) {
        val s = now; if (!auto || dealing || finished || !(s.phase == WarPhase.FLIP || s.phase == WarPhase.WAR)) return@LaunchedEffect
        tablePause(if (s.phase == WarPhase.WAR) 520 else 260); if (now === s) apply(War.playBoth(s))
    }
    // The end of a battle.
    LaunchedEffect(session, now.phase) {
        val s = now; if (s.phase != WarPhase.OVER || finished || panel) return@LaunchedEffect
        auto = false; tablePause(500); val p = plan
        if (s.winner == 0 && !two || two && s.winner >= 0) { store.playEffect(FoleyEffect.SUGAR_WIN); haptic.performHapticFeedback(HapticFeedbackType.LongPress); p?.let { q -> repeat(3) { i -> sparks.burst(Offset(q.size.width * (.3f + .2f * i), q.mid), listOf(WarGold, WarYou, Color(0xFFFF9AB8))[i], q.cw * .7f, 16, 1.2f) } } }
        else store.playEffect(FoleyEffect.CARD_SNAP)
        cheer = when { s.winner < 0 -> "A draw!"; two -> "${nameOf(s.winner)} wins!"; s.winner == 0 -> if (s.piles[0].size == 52) "Every card is yours!" else "You win the battle!"; else -> "${nameOf(1)} wins the battle" }
        tablePause(1600); cheer = null
        if (endless) store.updateVaultBestScore(game, s.matches[0])
        if (!endless && !two) {
            finished = true
            if (War.youWon(s)) store.recordVaultWin(game, s.piles[0].size, "Level $level won!", War.stars(s))
            else store.recordVaultLoss(game, if (s.winner < 0) "A draw: 26 each" else "${nameOf(1)} holds more cards", "Luck turns. Every new battle is a fresh shuffle.")
        } else panel = true
    }

    val live = now.phase == WarPhase.FLIP || now.phase == WarPhase.WAR
    CardRoom(
        top = { m, wide ->
            val title = when { two -> "2 players · ${War.limit(now.level)} flips"; endless -> "Endless · battles won ${now.matches[0]}"; else -> "Level $level · win a battle of ${War.limit(level)} flips" }
            SlimGoal(m, title, if (now.limit > 0 && now.phase != WarPhase.SETUP) (now.flips.toFloat() / now.limit).coerceIn(0f, 1f) else null,
                if (now.phase == WarPhase.SETUP) emptyList() else listOf((if (two) "player 1" else "you") to "${now.piles[0].size}", (if (two) "player 2" else nameOf(1).lowercase()) to "${now.piles[1].size}"), wide)
        },
        tools = { m, wide ->
            val flipTile: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.Style, if (now.phase == WarPhase.WAR) "War" else "Flip", ready = !auto && (canTap(0) || now.phase == WarPhase.SHOWN)) { flip(0) } }
            val autoTile: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.FastForward, if (auto) "Stop" else "Quick flip", active = auto, ready = !dealing && now.phase != WarPhase.SETUP && now.phase != WarPhase.OVER) { store.playTap(); auto = !auto } }
            val people: @Composable (Modifier) -> Unit = { if (!state.dailyModeActive) FriendsTool(it, store, game.id, mode, ready = !dealing) }
            if (two) ToolGrid(m, wide, autoTile, people)
            else ToolGrid(m, wide, flipTile, autoTile, { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !dealing && (now.phase == WarPhase.SETUP || now.phase == WarPhase.OVER || now.flips == 0)) }, people)
        }
    ) { wide ->
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val area = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat()); val density = LocalDensity.current; val here = remember(area, density, wide) { WarPlan(area, density, wide) }
            val art = rememberCardArt(here.cw, CardPrint.CLASSIC, CardBack.NIGHT); val shown = remember(motion) { arrayOfNulls<Any>(3) }; val focus = remember { FocusRequester() }
            val share by animateFloatAsState(if (now.phase == WarPhase.SETUP) .5f else now.piles[0].size / now.piles.sumOf { it.size }.coerceAtLeast(1).toFloat(), spring(.8f, 120f))
            SideEffect {
                plan = here
                if (shown[0] !== now || shown[1] !== here || shown[2] != dealing) {
                    val fresh = dealing && (shown[0] as? WarState)?.let { it.phase == WarPhase.SETUP || it.phase == WarPhase.OVER } != false
                    val centre = Offset(here.size.width / 2 - here.cw / 2f, here.mid - here.ch / 2)
                    if (fresh) { var z = 0; for (c in Cards.deck()) motion.put(c, centre + packStep(z, here.cw, 6), false, z++) }
                    val f = motion.next ?: Flight(); motion.next = null
                    motion.settle(warPlaces(here, now, fresh, f), here.cw.toFloat(), jump = !fresh && (shown[0] == null || shown[1] !== here))
                    shown[0] = now; shown[1] = here; shown[2] = dealing
                }
            }
            LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
            val latest by rememberUpdatedState(now); val flipLatest by rememberUpdatedState<(Int) -> Unit>({ flip(it) })
            CroupierFelt(WarCloth, Modifier.fillMaxSize(), print = { r -> warEmblem(Offset(r.center.x, here.mid), minOf(r.width, r.height) * .2f, if (Look.dark) Color.White.copy(alpha = .06f) else Color(0xFF0A1830).copy(alpha = .13f)) })
            WarSheen(Modifier.fillMaxSize())
            Box(
                Modifier.fillMaxSize().semantics { contentDescription = warWords(now, ::nameOf) }.focusRequester(focus)
                    .onKeyEvent { e -> if (e.type != KeyEventType.KeyDown) false else when (e.key) { Key.Spacebar, Key.Enter, Key.F -> { flipLatest(0); true }; Key.J -> { if (two) flipLatest(1); true }; else -> false } }.focusable()
                    .pointerInput(here, two) {
                        awaitEachGesture {
                            val down = awaitFirstDown(); val s = latest
                            if (s.phase == WarPhase.SETUP || s.phase == WarPhase.OVER) return@awaitEachGesture
                            down.consume()
                            // Against the computer the whole table flips your card; two players each touch their own half.
                            val who = if (!two) 0 else if (down.position.y > here.mid) 0 else 1
                            flipLatest(who)
                        }
                    }
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    if (now.phase != WarPhase.SETUP) for (p in 0..1) if (now.piles[p].isEmpty()) drawSlot(here.pile[p], art)
                    warGauge(here, share, two)
                }
                CardLayer(motion, art, Modifier.fillMaxSize()) { c, at ->
                    if (now.phase == WarPhase.SHOWN && now.taker >= 0 && c == War.shown(now, now.taker)) drawCardGlow(art, at, .95f, WarGold)
                }
                Canvas(Modifier.fillMaxSize()) {
                    for (p in 0..1) warSeat(here, p, nameOf(p), two, face, now, ink)
                    warStatus(here, now, two, auto, ::nameOf, ink)
                }
            }
            SparkLayer(sparks, Modifier.fillMaxSize()); Duel2pSayLayer(words, Modifier.fillMaxSize()); Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
            AnimatedVisibility(now.phase == WarPhase.SETUP && !dealing, Modifier.align(Alignment.Center), enter = scaleIn(spring(.65f, 380f), .8f) + fadeIn(), exit = scaleOut(tween(120), .9f) + fadeOut(tween(120))) {
                ParlourPanel("War", if (two) "Two players, one deck. Each touches their own half of the table to flip." else "Flip your top card. The higher card takes both; equal cards mean war.") {
                    LookButton("Deal", Modifier.fillMaxWidth(), height = 50.dp) { start() }
                }
            }
            AnimatedVisibility(panel && now.phase == WarPhase.OVER, Modifier.align(Alignment.Center), enter = scaleIn(spring(.65f, 380f), .8f) + fadeIn(), exit = scaleOut(tween(120), .9f) + fadeOut(tween(120))) {
                val s = now
                ParlourPanel(when { s.winner < 0 -> "A draw"; two -> "${nameOf(s.winner)} wins!"; s.winner == 0 -> "You win the battle!"; else -> "${nameOf(1)} wins the battle" }, "Cards held at the end: ${s.piles[0].size} and ${s.piles[1].size}.") {
                    ParlourScores(listOf("", "Cards", "Wars", "Battles"), List(2) { p -> listOf(nameOf(p), "${s.piles[p].size}", "${s.warsWon[p]}", "${s.matches[p]}") }, mark = if (two) -1 else 0)
                    if (s.draws > 0) Text("Drawn: ${s.draws}", fontSize = 13.sp, color = Look.InkSoft)
                    LookButton("Next battle", Modifier.fillMaxWidth(), height = 50.dp) { start() }
                }
            }
        }
    }
}

private fun warPlaces(p: WarPlan, s: WarState, fresh: Boolean, f: Flight): List<Placed> = buildList {
    if (s.phase == WarPhase.SETUP) { Cards.deck().forEachIndexed { i, c -> add(Placed(c, Offset(p.size.width / 2 - p.cw / 2f, p.mid - p.ch / 2) + packStep(i, p.cw, 6), false, i)) }; return@buildList }
    for (who in 0..1) {
        val pile = s.piles[who]; val n = pile.size
        // The top card lies highest; when dealing, cards leave the middle one at a time, turn about.
        pile.forEachIndexed { i, c -> add(Placed(c, p.pile[who] + packStep(n - 1 - i, p.cw, 6), false, 1000 * who + (n - i), if (fresh) ((25 - i).coerceAtLeast(0) * 2 + who) * .022f else f.wait(c), f.bend)) }
        val pot = s.pots[who]; val xs = p.row(pot.size) { warUp(s, who, it) }
        pot.forEachIndexed { i, c -> val up = warUp(s, who, i); add(Placed(c, Offset(xs[i], p.rowY[who]), up, 3000 + who * 100 + i, f.wait(c), f.bend, turnWait = if (up) .06f else 0f, tilt = if (up) 0f else ((c.id * 37) % 9 - 4) * .8f)) }
    }
}

/** The tally of cards as a brass gauge at the side: your share rises from the foot. */
private fun DrawScope.warGauge(p: WarPlan, share: Float, two: Boolean) {
    val g = p.gauge; val r = CornerRadius(g.width / 2); val dp = p.dp
    drawRoundRect(Color.Black.copy(alpha = .28f), g.topLeft + Offset(0f, 2 * dp), g.size, r)
    drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFF8C5A2A), Color(0xFFF3C98E), Color(0xFF8C5A2A)), g.left - 2 * dp, g.right + 2 * dp), g.topLeft - Offset(2 * dp, 2 * dp), Size(g.width + 4 * dp, g.height + 4 * dp), CornerRadius(g.width / 2 + 2 * dp))
    drawRoundRect(lerp(WarThem, Color.Black, .15f), g.topLeft, g.size, r)
    val y = g.bottom - g.height * share.coerceIn(0f, 1f)
    drawRoundRect(Brush.verticalGradient(listOf(lerp(WarYou, Color.White, .25f), WarYou)), Offset(g.left, y), Size(g.width, g.bottom - y), r)
    drawRoundRect(Color.White.copy(alpha = .30f), g.topLeft + Offset(g.width * .2f, 4 * dp), Size(g.width * .22f, g.height - 8 * dp), CornerRadius(g.width * .11f))
    drawLine(Color.White.copy(alpha = .8f), Offset(g.left - 4 * dp, g.center.y), Offset(g.left, g.center.y), 1.5f * dp)
    drawCircle(Color.White, g.width * .55f, Offset(g.center.x, y)); drawCircle(Color(0xFF8C5A2A), g.width * .55f, Offset(g.center.x, y), style = Stroke(1.5f * dp))
}

/** A player at the table: face, name and how many cards they hold. The head of the table is turned round for a second player. */
private fun DrawScope.warSeat(p: WarPlan, who: Int, name: String, two: Boolean, face: Int, s: WarState, ink: TextMeasurer) {
    if (s.phase == WarPhase.SETUP) return
    val c = p.seat[who]; val pileC = p.pile[who] + Offset(p.cw / 2f, p.ch / 2); val turned = two && who == 1 && !p.wide
    val mood = when { s.phase == WarPhase.OVER -> if (s.winner == who) 1f else -.4f; s.phase == WarPhase.SHOWN && s.taker == who -> .8f; s.phase == WarPhase.SHOWN && s.taker == 1 - who -> -.3f; s.phase == WarPhase.WAR -> .2f; else -> 0f }
    withTransform({ if (turned) rotate(180f, pileC) }) {
        if (two || who == 0) drawFace(if (two) who else 0, c, p.r, if (mood > .5f) Mood.HAPPY else if (mood < -.2f) Mood.SAD else Mood.CALM) else drawRival(face, c, p.r, mood)
        parlourPill(name, c + Offset(0f, p.r * 1.55f + 10 * p.dp), ink, cap = 12f)
        val n = s.piles[who].size
        parlourPill("$n", Offset(pileC.x + p.cw / 2 + 22 * p.dp, pileC.y), ink, if (n <= 5) Look.Berry else Look.Cream, if (n <= 5) Color.White else Look.Ink, 15f)
    }
}

/** One line of what is happening, on the line between the two halves. */
private fun DrawScope.warStatus(p: WarPlan, s: WarState, two: Boolean, auto: Boolean, name: (Int) -> String, ink: TextMeasurer) {
    val line = when (s.phase) {
        WarPhase.SETUP, WarPhase.OVER -> return
        WarPhase.SHOWN -> when { s.taker == -2 -> "Both out of cards"; s.taker == 0 && !two -> "You take ${s.pots.sumOf { it.size }}"; else -> "${name(s.taker)} takes ${s.pots.sumOf { it.size }}" }
        WarPhase.WAR -> when { auto -> "War: three down, one up"; two -> "War! Each lays three down and one up"; else -> "War! Tap to lay three down and one up" }
        WarPhase.FLIP -> when { auto -> "Quick flip"; two -> if (s.placed[0]) "Waiting for ${name(1)}" else if (s.placed[1]) "Waiting for ${name(0)}" else "Each tap your half to flip"; s.flips == 0 -> "Tap the table to flip"; else -> "Flip ${s.flips + 1}${if (s.limit > 0) " of ${s.limit}" else ""}" }
    }
    val at = if (p.wide) Offset((p.rowLeft + p.rowRight) / 2, p.mid) else Offset(p.size.width / 2, p.mid)
    parlourPill(line, at, ink, if (s.phase == WarPhase.WAR) Color(0xFFE2574C) else Look.Cream, if (s.phase == WarPhase.WAR) Color.White else Look.Ink, 14f)
}

/** Two cards crossed in a ring, woven into the cloth. */
private fun DrawScope.warEmblem(c: Offset, r: Float, col: Color) {
    drawCircle(col, r, c, style = Stroke(r * .03f)); drawCircle(col, r * .9f, c, style = Stroke(r * .015f))
    for (a in listOf(-18f, 18f)) rotate(a, c) { drawRoundRect(col, c - Offset(r * .32f, r * .46f), Size(r * .64f, r * .92f), CornerRadius(r * .08f), style = Stroke(r * .03f)) }
    val bolt = Path().apply { moveTo(c.x + r * .08f, c.y - r * .3f); lineTo(c.x - r * .12f, c.y + r * .04f); lineTo(c.x + r * .02f, c.y + r * .04f); lineTo(c.x - r * .08f, c.y + r * .3f); lineTo(c.x + r * .14f, c.y - r * .06f); lineTo(c.x, c.y - r * .06f); close() }
    drawPath(bolt, col)
}

private fun warWords(s: WarState, name: (Int) -> String) = buildString {
    append("War. "); if (s.phase == WarPhase.SETUP) { append("Deal to begin."); return@buildString }
    append("${name(0)} hold${if (name(0) == "You") "" else "s"} ${s.piles[0].size} cards, ${name(1)} ${s.piles[1].size}. ")
    for (p in 0..1) War.shown(s, p)?.let { append("${name(p)} shows the ${it.words}. ") }
    if (s.phase == WarPhase.WAR) append("War. ")
}

// ==================== HOW TO PLAY ====================

private fun DrawScope.warGuideCloth() { drawRoundRect(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF4D6C92), Color(0xFF1B2B47)), Offset(size.width * .4f, size.height * .3f), size.maxDimension * .8f), size = size, cornerRadius = CornerRadius(size.height * .08f)) }
private fun DrawScope.warGuideCards(w: Float, ink: TextMeasurer) = artFor(w, ink, CardPrint.CLASSIC, CardBack.NIGHT)

internal val WarSpeedGuide = listOf(
    GuidePage("Flip your top card", "Each player turns over the top card of their pile at the same time.", 3.0f) { t, ink ->
        warGuideCloth(); val a = warGuideCards(size.width * .2f, ink)
        for (who in 0..1) { val pile = Offset(size.width * (if (who == 0) .18f else .62f), size.height * .55f); for (i in 0..3) drawCard(a, null, pile - Offset(i * 2f, i * 2f), 0f)
            val k = parlourEase(t, .4f + who * .1f, 1.1f + who * .1f); val to = Offset(size.width * (if (who == 0) .26f else .54f), size.height * .1f); drawCard(a, Cards.list("9H JS")[who], pile + (to - pile) * k, k, parlourHump(k) * .6f) }
    },
    GuidePage("Higher takes both", "Aces are highest. The higher card wins both cards for the bottom of its pile.", 3.2f) { t, ink ->
        warGuideCloth(); val a = warGuideCards(size.width * .2f, ink); val k = parlourEase(t, 1.0f, 1.7f)
        val target = Offset(size.width * .62f, size.height * .6f)
        drawWinGlow(Offset(size.width * .64f, size.height * .26f), a.w * 1.4f, 1f - k, WarGold)
        for ((i, c) in Cards.list("9H JS").withIndex()) { val from = Offset(size.width * (if (i == 0) .26f else .54f), size.height * .1f); drawCard(a, c, from + (target - from) * k, 1f, parlourHump(k) * .5f, k * (i - .5f) * 14f) }
        if (k > .9f) clothWords("+2", Offset(size.width * .72f, size.height * .52f), size.width * .09f, WarGold, ink)
    },
    GuidePage("Equal cards mean war", "Each lays three cards face down and one face up. The higher of those takes everything.", 3.8f) { t, ink ->
        warGuideCloth(); val a = warGuideCards(size.width * .15f, ink)
        for (who in 0..1) { val y = size.height * (if (who == 0) .1f else .52f); drawCard(a, Cards.list("7C 7D")[who], Offset(size.width * .06f, y))
            for (i in 0..2) { val k = parlourEase(t, .4f + i * .25f, .8f + i * .25f); if (k > 0f) drawCard(a, null, Offset(size.width * (.28f + i * .1f), y - (1 - k) * size.height * .1f), 0f, parlourHump(k) * .4f) }
            val k = parlourEase(t, 1.4f, 2.0f); if (k > 0f) drawCard(a, Cards.list("QH 4S")[who], Offset(size.width * .66f, y), k, parlourHump(k) * .5f) }
        val w = parlourEase(t, 2.3f, 2.8f); if (w > 0f) { drawWinGlow(Offset(size.width * .66f + a.w / 2, size.height * .1f + a.h / 2), a.w * 1.3f, w, WarGold); clothWords("War!", Offset(size.width * .5f, size.height * .93f), size.width * .08f * (.7f + .3f * w), Color.White, ink) }
    },
    GuidePage("Hold the most cards", "Take every card, or hold the most when the flips run out. Quick flip plays it fast.", 3.2f) { t, ink ->
        warGuideCloth(); val a = warGuideCards(size.width * .16f, ink); val k = parlourEase(t, .3f, 1.6f)
        for (i in 0..9) drawCard(a, null, Offset(size.width * .22f, size.height * .3f) - Offset(i * 2.2f, i * 2.2f), 0f)
        for (i in 0..2) drawCard(a, null, Offset(size.width * .62f, size.height * .3f) - Offset(i * 2.2f, i * 2.2f), 0f)
        val g = Rect(size.width * .86f, size.height * .12f, size.width * .9f, size.height * .88f); drawRoundRect(WarThem, g.topLeft, g.size, CornerRadius(g.width / 2))
        val y = g.bottom - g.height * (.5f + .3f * k); drawRoundRect(WarYou, Offset(g.left, y), Size(g.width, g.bottom - y), CornerRadius(g.width / 2))
        clothWords("${26 + (12 * k).toInt()}", Offset(size.width * .22f + a.w / 2, size.height * .82f), size.width * .07f, Color.White, ink); clothWords("${26 - (12 * k).toInt()}", Offset(size.width * .62f + a.w / 2, size.height * .82f), size.width * .07f, Color.White, ink)
    }
)

/** Two cards meeting head on, with a spark where they clash. */
internal fun DrawScope.warSpeedCover(ink: TextMeasurer) {
    val u = minOf(size.width, size.height); val a = warGuideCards(u * .34f, ink); val c = Offset(center.x, center.y + u * .03f)
    drawWinGlow(c, u * .5f, 1f, Color(0xFFFFC46A))
    drawCard(a, null, Offset(c.x - a.w * 1.35f, c.y - a.h * .45f), 0f, .2f, -16f)
    drawCard(a, Cards.of("AS"), Offset(c.x - a.w * .98f, c.y - a.h * .55f), 1f, .5f, -12f)
    drawCard(a, Cards.of("KH"), Offset(c.x - a.w * .02f, c.y - a.h * .45f), 1f, .5f, 12f)
    for (i in 0 until 10) { val g = i * 36f; val s = polar(Offset(c.x, c.y - a.h * .12f), g, u * .05f); val e = polar(Offset(c.x, c.y - a.h * .12f), g, u * (.10f + (i % 2) * .05f)); drawLine(Color(0xFFFFF1B8), s, e, u * .014f, StrokeCap.Round) }
}

/** A slow pool of light that drifts over the cloth, and a few motes of dust floating up through it. */
@Composable
private fun WarSheen(modifier: Modifier) {
    val t = rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(18000, easing = LinearEasing)))
    Canvas(modifier) {
        val a = t.value * 2 * kotlin.math.PI.toFloat(); val c = Offset(size.width * (.5f + .3f * kotlin.math.cos(a)), size.height * (.45f + .2f * kotlin.math.sin(a * 2))); val r = size.maxDimension * .55f
        drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFBFD8FF).copy(alpha = if (Look.dark) .06f else .1f), Color.Transparent), c, r), r, c)
        for (i in 0 until 14) { val k = (t.value * (1.5f + i % 3 * .5f) + i * .137f) % 1f; val x = size.width * ((i * .618f) % 1f) + kotlin.math.sin(k * 6.28f + i) * size.width * .03f
            drawCircle(Color.White.copy(alpha = .16f * kotlin.math.sin(k * kotlin.math.PI.toFloat())), (1.2f + i % 3) * density, Offset(x, size.height * (1.05f - k * 1.1f))) }
    }
}
