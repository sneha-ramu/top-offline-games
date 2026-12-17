package com.topgames.ui.games

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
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
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

@Composable
internal fun PhaseTenGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val mode = boardMode(game.id, state)
    key(mode) { PhaseTenTable(game, state, store, mode) }
}

/** The four colours of the pack, each with its own sign so they never rely on colour alone: sun, leaf, wave, berry. */
private val PhaseHues = listOf(Color(0xFFF2992B), Color(0xFF34A853), Color(0xFF2F80D8), Color(0xFFB83A82))
private val PhaseDeep = listOf(Color(0xFFB0560C), Color(0xFF17672F), Color(0xFF173F86), Color(0xFF6A1748))
private val PhaseGold = Color(0xFFFFD36B)
/** Phase Ten's table: violet cloth in a honey wood rim. */
private val PhaseCloth = CroupierCloth(Color(0xFF6A5AC0) to Color(0xFF2B2172), Color(0xFF3B3080) to Color(0xFF110C30), RimKind.WOOD, Color(0xFFE9C793) to Color(0xFF9C6A34), Color(0xFF7A5634) to Color(0xFF2E1C0E), Color(0xFFFFE3A0), 63)

/** Where everything lies, seen by player [me]: the others along the top, the groups laid in the middle, the deck and discard pile, then the hand. */
private class PhasePlan(val size: Size, d: Density, val wide: Boolean, val players: Int, val me: Int, val needs: List<Int>) {
    val dp = d.density; val e = 10 * dp; val cw: Int; val ch: Float
    val seats: List<Offset>; val handY: Float; val deck: Offset; val pile: Offset; val small: Float; val pileSize: Float
    /** For each player, the place of each of their groups (empty frames until laid). */
    val slots: List<List<Rect>>; val rowFace: List<Offset>; val status: Offset
    init {
        val w = size.width; val h = size.height
        cw = minOf((w - 2 * e) / (if (wide) 9.5f else 5.6f), 96 * dp, (h * (if (wide) .24f else .16f)) / CARD_RATIO).toInt().coerceAtLeast(20); ch = cw * CARD_RATIO
        handY = h - e - ch - 4 * dp
        val others = (1 until players).map { (me + it) % players }
        val seatH = 76 * dp
        seats = List(players) { p -> val i = others.indexOf(p); if (i < 0) Offset(-999f, -999f) else Offset(w * (i + .5f) / others.size, e + seatH / 2) }
        pileSize = if (wide) .9f else .78f
        status = Offset(w / 2, handY - 15 * dp)
        val pc: Float; val tableTop = e + seatH + 6 * dp; val tableLeft: Float; val tableBottom: Float
        if (!wide) {
            pc = status.y - 16 * dp - ch * pileSize / 2
            deck = Offset(w / 2 - cw * .62f - cw / 2f, pc - ch / 2); pile = Offset(w / 2 + cw * .62f - cw / 2f, pc - ch / 2)
            tableLeft = e; tableBottom = pc - ch * pileSize / 2 - 8 * dp
        } else {
            pc = (tableTop + status.y - 14 * dp) / 2
            deck = Offset(e + 4 * dp, pc - ch / 2); pile = Offset(e + 4 * dp + cw * 1.12f, pc - ch / 2)
            tableLeft = e + cw * 2.35f; tableBottom = status.y - 14 * dp
        }
        // One row a player, you last (nearest your hand).
        val order = others + me; val rh = (tableBottom - tableTop) / players
        small = minOf(rh * .80f / ch, .62f)
        val face = 13 * dp; val left = tableLeft + face * 2 + 6 * dp; val right = w - e - 12 * dp
        val slotsBy = HashMap<Int, List<Rect>>(); val faces = HashMap<Int, Offset>()
        order.forEachIndexed { row, p ->
            val top = tableTop + row * rh + (rh - ch * small) / 2; val n = needs[p]; val gap = 8 * dp; val sw = (right - left - gap * (n - 1)) / n
            slotsBy[p] = List(n) { i -> Rect(left + i * (sw + gap), top, left + i * (sw + gap) + sw, top + ch * small) }
            faces[p] = Offset(tableLeft + face, top + ch * small / 2)
        }
        slots = List(players) { slotsBy[it]!! }; rowFace = List(players) { faces[it]!! }
    }
    /** The upper left corner a full size card needs so that, drawn at [scale], its middle is [m]. */
    fun corner(m: Offset) = Offset(m.x - cw / 2f, m.y - ch / 2)
    /** Left edges of the cards in the hand, spread to fit. */
    fun hand(n: Int): List<Float> {
        if (n == 0) return emptyList()
        val room = size.width - 2 * e; val step = if (n == 1) 0f else minOf(cw * .74f, (room - cw) / (n - 1)); val total = step * (n - 1) + cw; val x0 = size.width / 2 - total / 2
        return List(n) { x0 + it * step }
    }
}

private fun phasePicture(a: CardArt, c: Card, ink: TextMeasurer): androidx.compose.ui.graphics.ImageBitmap {
    val key = when { PhaseCards.wild(c) -> "pw"; PhaseCards.skip(c) -> "ps"; else -> "p${PhaseCards.colour(c)}_${PhaseCards.number(c)}" }
    return a.own(key) { phaseFace(c, ink) }
}

@Composable
private fun PhaseTenTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, mode: BoardMode) {
    val endless = mode == BoardMode.ENDLESS; val two = mode == BoardMode.FRIENDS; val slot = mode.slot(game.id)
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<PhaseTenState>(store, slot, session) { s -> (if (two) s.people >= 2 && s.people == s.players else s.people == 1 && s.endless == endless && (endless || s.level == level)) && (s.step == PhaseStep.SETUP || s.hands.size == s.players && s.hands.sumOf { it.size } + s.deck.size + s.pile.size + s.table.sumOf { it.cards.size } == PhaseCards.SIZE) && (two || endless || s.step != PhaseStep.OVER) }
    var now by remember(session) { mutableStateOf(saved ?: PhaseTen.new(level, endless, Random.nextLong()).let { if (two) it.copy(players = 2, people = 2) else it }) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, slot, session, inProgress = !finished) { now }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer(96); val motion = remember(session) { CardMotion() }; val sparks = remember(session) { Sparks() }
    val words = remember(session) { Duel2pSay() }
    var plan by remember(session) { mutableStateOf<PhasePlan?>(null) }
    var sel by remember(session) { mutableStateOf<List<Card>>(emptyList()) }
    var byColour by remember(session) { mutableStateOf(false) }
    var hint by remember(session) { mutableStateOf<Pair<String, Int>?>(null) }   // "deck", "pile" or "group" with its index
    var viewer by remember(session) { mutableStateOf(if (two) -1 else 0) }
    var cheer by remember(session) { mutableStateOf<String?>(null) }; var bubble by remember(session) { mutableStateOf<Pair<Int, String>?>(null) }
    var dealing by remember(session) { mutableStateOf(false) }
    val faces = remember(level, endless) { val l = if (endless) 3 else level; listOf(l % 6, (l + 2) % 6, (l + 4) % 6) }
    val pulse = rememberInfiniteTransition().animateFloat(.35f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse))
    fun human(p: Int) = PhaseTen.human(now, p)
    fun nameOf(p: Int) = if (human(p)) (if (now.people == 1) "You" else "Player ${p + 1}") else CasinoRivals[faces[(p - now.people).coerceIn(0, 2)]].name
    val me = if (two) (if (viewer >= 0) viewer else now.turn) else 0
    val covered = two && (now.step == PhaseStep.DRAW || now.step == PhaseStep.PLAY) && viewer != now.turn
    val mine = now.turn == me && human(me) && !covered && !dealing
    LaunchedEffect(motion) { motion.landed = { store.playCardSnap() } }

    fun say(p: Int, text: String) { val b = p to text; bubble = b; scope.launch { tablePause(1600); if (bubble === b) bubble = null } }
    fun apply(next: PhaseTenState) {
        val before = now; now = next; hint = null
        val p = before.turn; val q = plan
        if (next.laid.getOrNull(p) == true && before.laid.getOrNull(p) == false) {
            store.playClip("chance_bonus.wav", next.phase[p], .5f); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            q?.let { pl -> val r = pl.slots[p].first(); sparks.burst(r.center, PhaseGold, pl.cw * .6f, 16, 1.1f); words.say("Phase ${before.phase[p]} done!", Offset(pl.size.width / 2, r.top - 8 * pl.dp), PhaseGold, true) }
            if (!human(p)) say(p, "Phase ${before.phase[p]} done!")
        } else if (next.table.sumOf { it.cards.size } > before.table.sumOf { it.cards.size }) {
            store.playClip("tile_set.wav", next.tick, .5f)
            q?.let { pl -> val i = next.table.indices.firstOrNull { it < before.table.size && next.table[it].cards.size > before.table[it].cards.size }; if (i != null) { val g = next.table[i]; val r = pl.slots[g.owner][before.table.take(i).count { it.owner == g.owner }]; sparks.burst(r.center, Color.White, pl.cw * .35f, 7, .8f) } }
        }
        if (next.pile.size > before.pile.size && next.pile.lastOrNull()?.let { PhaseCards.skip(it) } == true && next.step != PhaseStep.ROUND && next.step != PhaseStep.OVER) {
            store.playClip("slap_whoosh.wav", 0, .6f); val skipped = next.passed.indexOfFirst { it }
            if (skipped >= 0) q?.let { pl -> val at = if (skipped == me) pl.status - Offset(0f, pl.ch * .3f) else pl.seats[skipped] + Offset(0f, 30 * pl.dp); words.say("${nameOf(skipped)} skipped!", at, Color(0xFFFFB0A8), true) }
            if (!human(p)) say(p, "Skip!")
        }
        if (next.step == PhaseStep.DRAW && before.step == PhaseStep.PLAY && two && next.turn != before.turn) viewer = -1
        if (next.step == PhaseStep.ROUND || next.step == PhaseStep.OVER) { viewer = if (two) -1 else 0; sel = emptyList() }
    }
    fun begin(players: Int? = null, people: Int? = null) {
        if (dealing) return; sel = emptyList()
        scope.launch { store.playCardRiffle(); var s = if (players != null) PhaseTen.seat(now, players, people ?: now.people) else now
            s = if (s.step == PhaseStep.ROUND) PhaseTen.nextHand(s) else PhaseTen.begin(s); viewer = if (two) -1 else 0; now = s; dealing = true }
    }
    fun wrong(text: String, cards: List<Card> = sel) { motion.shake(cards); store.playEffect(FoleyEffect.WOOD_THUD); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); plan?.let { words.say(text, it.status - Offset(0f, it.ch * .55f), Color.White) } }

    // ----- What a person does -----
    fun drawFrom(pile: Boolean) {
        val s = now; if (!mine || s.step != PhaseStep.DRAW) return
        if (pile && !PhaseTen.canTakePile(s)) { wrong(if (s.pile.isEmpty()) "The discard pile is empty" else "A skip can't be picked up", emptyList()); return }
        store.playCardSlide(); motion.next = Flight(.12f); apply(PhaseTen.draw(s, pile))
    }
    fun layPhase() {
        val s = now; if (!mine || s.step != PhaseStep.PLAY || s.laid[me]) return
        val need = PhaseTen.needs(s.phase[me]); val cards = sel
        if (cards.isEmpty()) { wrong("Choose the cards for phase ${s.phase[me]} first", emptyList()); return }
        val made: PhaseTenState? = if (need.size == 1) PhaseTen.layPhase(s, me, listOf(cards)) else {
            var found: PhaseTenState? = null; val n = cards.size
            if (n <= 14) for (mask in 1 until (1 shl n) - 1) { val a = cards.filterIndexed { i, _ -> mask shr i and 1 == 1 }; val b = cards - a.toSet(); found = PhaseTen.layPhase(s, me, listOf(a, b)); if (found != null) break }
            found
        }
        if (made == null) { wrong("These cards don't make ${PhaseTen.words(s.phase[me])}"); return }
        motion.next = Flight(-.1f) { c -> cards.indexOf(c).coerceAtLeast(0) * .04f }; sel = emptyList(); apply(made)
    }
    fun hitGroup(i: Int) {
        val s = now; if (!mine || s.step != PhaseStep.PLAY) return
        if (sel.isEmpty()) return
        if (!s.laid[me]) { wrong("Lay your own phase before adding to groups"); return }
        var t = s; val misfit = mutableListOf<Card>()
        // Cards go on one at a time, lowest first, so a run can grow by several numbers.
        val g = s.table[i]; val order = if (g.kind == PhaseKind.RUN) sel.sortedBy { if (PhaseCards.wild(it)) 99 else if (PhaseCards.number(it) < g.low) -PhaseCards.number(it) else PhaseCards.number(it) } else sel
        for (c in order) { val n = PhaseTen.hit(t, me, c, i); if (n == null) misfit += c else t = n }
        if (t !== s) { motion.next = Flight(-.08f); apply(t) }
        sel = misfit
        if (misfit.isNotEmpty() && t.step == PhaseStep.PLAY) wrong(if (misfit.size == 1) "That card doesn't fit there" else "Those cards don't fit there", misfit) else sel = emptyList()
    }
    fun throwAway() {
        val s = now; if (!mine || s.step != PhaseStep.PLAY) return
        if (sel.size != 1) { wrong(if (sel.isEmpty()) "Choose a card to throw away" else "Throw away one card at a time", sel); return }
        val c = sel.first(); sel = emptyList(); motion.next = Flight(.1f); apply(PhaseTen.discard(s, me, c)!!)
    }
    fun showHint() {
        val s = now; if (!mine) return; store.playTap()
        when (s.step) {
            PhaseStep.DRAW -> hint = (if (PhaseTenBot.wantsPile(s, me)) "pile" else "deck") to 0
            PhaseStep.PLAY -> {
                val hand = s.hands[me]
                if (!s.laid[me]) { val (miss, groups) = PhaseTen.reach(hand, s.phase[me]); if (miss == 0 && PhaseTen.canLay(hand, s.phase[me])) { sel = groups.flatten(); hint = "lay" to 0; return } }
                else { val c = hand.firstOrNull { PhaseTen.hits(s, it).isNotEmpty() && hand.size > 1 }; if (c != null) { sel = listOf(c); hint = "group" to PhaseTen.hits(s, c).first(); return } }
                sel = listOf(PhaseTenBot.pick(s, me, 10)); hint = "pile" to 0
            }
            else -> {}
        }
    }

    LaunchedEffect(session, dealing) { if (!dealing) return@LaunchedEffect; repeat(10) { tablePause(90); store.playCardSlide() }; tablePause(900); dealing = false }
    // Computer players: one step at a time, at a pace a person can follow.
    LaunchedEffect(session, now.tick, dealing) {
        val s = now; if (dealing || human(s.turn) || s.step != PhaseStep.DRAW && s.step != PhaseStep.PLAY) return@LaunchedEffect
        tablePause(if (s.step == PhaseStep.DRAW) 700 else 620)
        val next = withContext(Dispatchers.Default) { PhaseTenBot.act(s, s.turn, if (s.endless) 6 else s.level) }
        if (now === s) { if (next.step == PhaseStep.PLAY && s.step == PhaseStep.DRAW) store.playCardSlide(); motion.next = Flight(.1f); apply(next) }
    }
    // The end of a hand and of the game.
    LaunchedEffect(session, now.step, now.round) {
        val s = now
        if (s.step == PhaseStep.ROUND) { tablePause(300); store.playClip("crowd_clap.wav", 0, .35f); if (s.out >= 0) cheer = "${nameOf(s.out)} ${if (s.out == 0 && s.people == 1) "go" else "goes"} out!"; tablePause(1300); cheer = null }
        if (s.step != PhaseStep.OVER || finished) return@LaunchedEffect
        tablePause(500); val p = plan
        if (human(s.winner)) { store.playEffect(FoleyEffect.SUGAR_WIN); haptic.performHapticFeedback(HapticFeedbackType.LongPress); p?.let { q -> repeat(4) { i -> sparks.burst(Offset(q.size.width * (.2f + .2f * i), q.size.height * .45f), PhaseHues[i], q.cw * .8f, 16, 1.2f) } } } else store.playEffect(FoleyEffect.CARD_SNAP)
        cheer = if (s.people == 1 && s.winner == 0) "You win!" else "${nameOf(s.winner)} ${if (s.people == 1 && s.winner == 0) "win" else "wins"}!"; tablePause(1700); cheer = null
        if (endless) store.updateVaultBestScore(game, s.wins[0])
        if (!endless && !two) { finished = true
            if (PhaseTen.youWon(s)) store.recordVaultWin(game, s.score[0].let { (500 - it).coerceAtLeast(10) }, "Level $level won!", PhaseTen.stars(s))
            else store.recordVaultLoss(game, "${nameOf(s.winner)} finished phase ${s.goal} first", "Lay your phase early, then empty your hand onto the table.")
        }
    }

    CardRoom(
        top = { m, wide ->
            val s = now; val ph = s.phase.getOrNull(me) ?: 1
            val title = when { s.step == PhaseStep.SETUP -> if (two) "Phase Ten · ${s.players} players" else if (endless) "Endless · all ten phases" else "Level $level · finish phase ${PhaseTen.goal(level)} first"
                ph > 10 -> "All ten phases done"; else -> "Phase $ph: ${PhaseTen.words(ph)}" }
            SlimGoal(m, title, if (s.step == PhaseStep.SETUP) null else ((ph - 1).toFloat() / s.goal).coerceIn(0f, 1f),
                if (s.step == PhaseStep.SETUP || s.score.isEmpty()) emptyList() else listOf("hand" to "${s.round}", "points" to "${s.score[me]}"), wide)
        },
        tools = { m, wide ->
            val hintTile: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.Lightbulb, "Hint", ready = mine && (now.step == PhaseStep.DRAW || now.step == PhaseStep.PLAY)) { showHint() } }
            val sortTile: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.AutoMirrored.Rounded.Sort, if (byColour) "By number" else "By colour", ready = !covered) { store.playTap(); byColour = !byColour } }
            val showTile: @Composable (Modifier) -> Unit = { ToolTile(it, if (now.show) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff, "Moves", active = now.show) { store.playTap(); now = now.copy(show = !now.show) } }
            val people: @Composable (Modifier) -> Unit = { if (!state.dailyModeActive) FriendsTool(it, store, game.id, mode, label = "Friends", ready = !dealing) }
            if (two) ToolGrid(m, wide, hintTile, sortTile, showTile, people)
            else ToolGrid(m, wide, hintTile, sortTile, showTile, { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !dealing && (now.step == PhaseStep.SETUP || now.step == PhaseStep.OVER || now.round <= 1 && now.tick < 4)) }, people)
        }
    ) { wide ->
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val area = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat()); val density = LocalDensity.current
            val needs = List(now.players) { p -> PhaseTen.needs(now.phase.getOrNull(p) ?: 1).size.let { n -> if (now.laid.getOrNull(p) == true) now.table.count { it.owner == p }.coerceAtLeast(1) else n } }
            val here = remember(area, density, wide, now.players, me, needs) { PhasePlan(area, density, wide, now.players, me, needs) }
            val art = rememberCardArt(here.cw, CardPrint.CLASSIC, CardBack.GARNET); val shown = remember(motion) { arrayOfNulls<Any>(5) }
            val hand = now.hands.getOrNull(me)?.let { h -> if (byColour) h.sortedBy { if (PhaseCards.plain(it)) PhaseCards.colour(it) * 100 + PhaseCards.number(it) else PhaseCards.order(it) } else h.sortedBy { PhaseCards.order(it) } } ?: emptyList()
            SideEffect {
                plan = here
                if (shown[0] !== now || shown[1] !== here || shown[2] != sel || shown[3] != hand || shown[4] != covered) {
                    val fresh = dealing && (shown[0] as? PhaseTenState)?.let { it.round != now.round || it.step == PhaseStep.SETUP } != false
                    if (fresh) { var z = 0; for (c in PhaseCards.pack()) motion.put(c, here.deck + packStep(z, here.cw, 8), false, z++) }
                    val f = motion.next ?: Flight(); motion.next = null
                    motion.settle(phasePlaces(here, now, me, hand, sel, covered, fresh, f), here.cw.toFloat(), jump = !fresh && (shown[0] == null || shown[1] !== here))
                    shown[0] = now; shown[1] = here; shown[2] = sel; shown[3] = hand; shown[4] = covered
                }
            }
            val latest by rememberUpdatedState(now); val handNow by rememberUpdatedState(hand)
            CroupierFelt(PhaseCloth, Modifier.fillMaxSize(), print = { r -> phaseEmblem(r.center, minOf(r.width, r.height) * .22f, if (Look.dark) Color.White.copy(alpha = .05f) else Color(0xFF120A40).copy(alpha = .12f)) })
            PhaseSheen(Modifier.fillMaxSize())
            Box(
                Modifier.fillMaxSize().semantics { contentDescription = phaseWords(now, me, hand, ::nameOf) }
                    .pointerInput(here, me) {
                        detectTapGestures { at ->
                            val s = latest; if (dealing || s.step != PhaseStep.DRAW && s.step != PhaseStep.PLAY) return@detectTapGestures
                            val h = handNow; val xs = here.hand(h.size)
                            // The hand: the top-most card under the finger.
                            val hit = h.indices.reversed().firstOrNull { i -> val lift = if (h[i] in sel) 18 * here.dp else 0f; at.x >= xs[i] && at.x <= xs[i] + here.cw && at.y >= here.handY - lift && at.y <= here.handY + here.ch }
                            if (hit != null) { val c = h[hit]; store.playTap(); hint = null; sel = if (c in sel) sel - c else sel + c; return@detectTapGestures }
                            val bigW = here.cw * here.pileSize; val bigH = here.ch * here.pileSize
                            fun on(o: Offset) = Rect(o.x + here.cw / 2f - bigW / 2, o.y + here.ch / 2 - bigH / 2, o.x + here.cw / 2f + bigW / 2, o.y + here.ch / 2 + bigH / 2).inflate(6 * here.dp).contains(at)
                            if (on(here.deck)) { if (s.step == PhaseStep.DRAW) drawFrom(false); return@detectTapGestures }
                            if (on(here.pile)) { if (s.step == PhaseStep.DRAW) drawFrom(true) else throwAway(); return@detectTapGestures }
                            // A laid group: add the chosen cards to it.
                            for (p in 0 until s.players) s.table.withIndex().filter { it.value.owner == p }.forEachIndexed { j, g -> val r = here.slots[p].getOrNull(j); if (r != null && r.inflate(6 * here.dp).contains(at)) { hitGroup(g.index); return@detectTapGestures } }
                            if (sel.isNotEmpty() && !s.laid[me] && here.slots[me].any { it.inflate(6 * here.dp).contains(at) }) layPhase()
                        }
                    }
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    phaseSlots(here, now, me, ink)
                    for (p in 0 until now.players) if (p != me) phaseSeat(here, now, p, nameOf(p), faces, pulse.value, ink)
                    if (now.step != PhaseStep.SETUP) { phaseEmpty(here, here.deck); phaseEmpty(here, here.pile) }
                    // Show moves (off unless chosen) and Hint light up where a card can go.
                    val glowDraw = mine && now.step == PhaseStep.DRAW && (now.show || hint != null)
                    if (glowDraw) { val want = hint?.first; if (want != "pile") phaseGlow(here, here.deck, pulse.value); if (want != "deck" && PhaseTen.canTakePile(now)) phaseGlow(here, here.pile, pulse.value) }
                    if (mine && now.step == PhaseStep.PLAY && hint?.first == "pile") phaseGlow(here, here.pile, pulse.value)
                }
                CardLayer(motion, art, Modifier.fillMaxSize(), { phasePicture(art, it, ink) }) { c, at ->
                    if (c in sel) drawCardGlow(art, at, .9f, if (hint != null) PhaseGold else Color.White)
                }
                Canvas(Modifier.fillMaxSize()) {
                    // Groups a chosen card fits on: only when Show moves is on, or after Hint.
                    if (mine && now.step == PhaseStep.PLAY && now.laid[me] && sel.isNotEmpty()) {
                        val targets = if (hint?.first == "group") setOf(hint!!.second) else if (now.show) sel.flatMap { PhaseTen.hits(now, it) }.toSet() else emptySet()
                        for (i in targets) phaseGroupRect(here, now, i)?.let { r -> drawRoundRect(PhaseGold.copy(alpha = .9f * pulse.value), r.topLeft - Offset(4 * here.dp, 4 * here.dp), Size(r.width + 8 * here.dp, r.height + 8 * here.dp), CornerRadius(10 * here.dp), style = Stroke(3 * here.dp)) }
                    }
                    phaseStatus(here, now, me, mine, sel, covered, ::nameOf, ink)
                    bubble?.let { (p, t) -> if (p != me) parlourBubble(t, here.seats[p] + Offset(0f, 46 * here.dp), here.seats[p], 1f, ink) }
                    if (now.step != PhaseStep.SETUP) phaseCount(here, now, ink)
                }
            }
            SparkLayer(sparks, Modifier.fillMaxSize()); Duel2pSayLayer(words, Modifier.fillMaxSize()); Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
            // Lay phase: shown while you are choosing cards for your phase.
            val layShown = mine && now.step == PhaseStep.PLAY && !now.laid[me] && sel.size >= 2
            AnimatedVisibility(layShown, Modifier.align(Alignment.TopCenter).padding(top = with(density) { (here.status.y - here.ch * .62f - 60 * here.dp).coerceAtLeast(0f).toDp() }), enter = slideInVertically { it / 2 } + fadeIn(), exit = slideOutVertically { it / 2 } + fadeOut()) {
                LookButton("Lay phase ${now.phase.getOrNull(me) ?: 1}", Modifier.widthIn(min = 180.dp), height = 46.dp) { layPhase() }
            }
            AnimatedVisibility(now.step == PhaseStep.SETUP && !dealing, Modifier.align(Alignment.Center), enter = scaleIn(spring(.65f, 380f), .8f) + fadeIn(), exit = scaleOut(tween(120), .9f) + fadeOut(tween(120))) {
                PhaseSeats(now, two, endless, level) { players, people -> begin(players, people) }
            }
            AnimatedVisibility((now.step == PhaseStep.ROUND || now.step == PhaseStep.OVER && (two || endless)) && !dealing && cheer == null, Modifier.align(Alignment.Center), enter = scaleIn(spring(.65f, 380f), .8f) + fadeIn(), exit = scaleOut(tween(120), .9f) + fadeOut(tween(120))) {
                val s = now
                ParlourPanel(if (s.step == PhaseStep.OVER) "${nameOf(s.winner)} ${if (s.people == 1 && s.winner == 0) "win" else "wins"}!" else "Hand ${s.round} over", if (s.step == PhaseStep.OVER) "First to finish phase ${s.goal}, with the lowest score." else "Cards left in hand count against you. A laid phase moves you on.", width = 330.dp) {
                    ParlourScores(listOf("", "Phase", "Hand", "Total"), List(s.players) { p -> listOf(nameOf(p), if (s.phase[p] > 10) "done" else "${s.phase[p]}", "+${s.lastScore.getOrElse(p) { 0 }}", "${s.score[p]}") }, mark = if (s.people == 1) 0 else -1)
                    LookButton(if (s.step == PhaseStep.OVER) "New game" else "Next hand", Modifier.fillMaxWidth(), height = 50.dp) { if (s.step == PhaseStep.OVER) { now = now.copy(step = PhaseStep.SETUP) } else begin() }
                }
            }
            if (two) Duel2pCover(covered && !dealing, now.turn % 2, "Pass to ${nameOf(now.turn)}", "Only ${nameOf(now.turn)} should look now. Their hand stays hidden until they are ready.", "Show my cards") { viewer = now.turn; sel = emptyList(); hint = null; store.playTap() }
        }
    }
}

/** A slow sheen drifting over the cloth, like light from a window. */
@Composable
private fun PhaseSheen(modifier: Modifier) {
    val t = rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(16000, easing = LinearEasing)))
    Canvas(modifier) { val a = t.value * 2 * PI.toFloat(); val c = Offset(size.width * (.5f + .32f * cos(a)), size.height * (.42f + .22f * sin(a * 2))); val r = size.maxDimension * .5f
        drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White.copy(alpha = if (Look.dark) .05f else .09f), Color.Transparent), c, r), r, c) }
}

private fun phaseGroupRect(p: PhasePlan, s: PhaseTenState, i: Int): Rect? { val g = s.table.getOrNull(i) ?: return null; val j = s.table.take(i).count { it.owner == g.owner }; return p.slots[g.owner].getOrNull(j) }

private fun phasePlaces(p: PhasePlan, s: PhaseTenState, me: Int, hand: List<Card>, sel: List<Card>, covered: Boolean, fresh: Boolean, f: Flight): List<Placed> = buildList {
    if (s.step == PhaseStep.SETUP || s.hands.isEmpty()) { PhaseCards.pack().forEachIndexed { i, c -> add(Placed(c, p.deck + packStep(i, p.cw, 8), false, i, size = p.pileSize)) }; return@buildList }
    val k = p.pileSize
    s.deck.reversed().forEachIndexed { i, c -> add(Placed(c, p.deck + packStep(i, p.cw, 8), false, i, size = k)) }
    s.pile.forEachIndexed { i, c -> val tilt = ((c.id * 37) % 13 - 6).toFloat(); add(Placed(c, p.pile + packStep(i, p.cw, 8), true, 200 + i, f.wait(c), f.bend, tilt = tilt, size = k)) }
    // The groups on the table, small.
    val sm = p.small; val cwS = p.cw * sm
    for (pl in 0 until s.players) {
        s.table.filter { it.owner == pl }.forEachIndexed { j, g -> val r = p.slots[pl].getOrNull(j) ?: return@forEachIndexed; val n = g.cards.size
            val step = if (n <= 1) 0f else minOf(cwS * .5f, (r.width - cwS) / (n - 1)); val x0 = r.left + (r.width - (step * (n - 1) + cwS)) / 2
            g.cards.forEachIndexed { i, c -> add(Placed(c, p.corner(Offset(x0 + step * i + cwS / 2, r.center.y)), true, 400 + pl * 40 + j * 20 + i, f.wait(c), f.bend, size = sm)) } }
    }
    // Others' hands, face down by their seats.
    for (pl in 0 until s.players) if (pl != me) { val h = s.hands[pl]; val c0 = p.seats[pl]; val n = h.size
        h.forEachIndexed { i, c -> add(Placed(c, p.corner(c0 + Offset((i - (n - 1) / 2f) * p.cw * .09f + 44 * p.dp, 32 * p.dp)), false, 600 + pl * 20 + i, if (fresh) (i * s.players + pl) * .03f else f.wait(c), f.bend, tilt = (i - (n - 1) / 2f) * 3f, size = .36f)) } }
    // Your hand along the foot; chosen cards stand up a little. Under the cover the cards lie face down.
    val xs = p.hand(hand.size)
    hand.forEachIndexed { i, c -> add(Placed(c, Offset(xs[i], p.handY - if (c in sel) 18 * p.dp else 0f), !covered, 800 + i, if (fresh) (i * s.players + me) * .03f else f.wait(c), f.bend)) }
}

/** An empty frame for every group a player still has to lay, saying what goes in it. */
private fun DrawScope.phaseSlots(p: PhasePlan, s: PhaseTenState, me: Int, ink: TextMeasurer) {
    if (s.step == PhaseStep.SETUP || s.phase.isEmpty()) return
    for (pl in 0 until s.players) {
        val face = p.rowFace[pl]; val active = s.turn == pl && (s.step == PhaseStep.DRAW || s.step == PhaseStep.PLAY)
        drawCircle(if (active) PhaseGold else Color.White.copy(alpha = .22f), 13 * p.dp, face)
        val m = ink.measure("${s.phase[pl].coerceAtMost(10)}", TextStyle(if (active) Look.Ink else Color.White, fontSize = (13 * p.dp / density).sp / fontScale, fontWeight = FontWeight.Black))
        drawText(m, topLeft = face - Offset(m.size.width / 2f, m.size.height / 2f))
        if (s.laid[pl]) continue
        PhaseTen.needs(s.phase[pl]).forEachIndexed { i, n -> val r = p.slots[pl].getOrNull(i) ?: return@forEachIndexed
            drawRoundRect(Color.Black.copy(alpha = .14f), r.topLeft, r.size, CornerRadius(9 * p.dp))
            drawRoundRect(Color.White.copy(alpha = .35f), r.topLeft, r.size, CornerRadius(9 * p.dp), style = Stroke(1.5f * p.dp, pathEffect = PathEffect.dashPathEffect(floatArrayOf(7 * p.dp, 5 * p.dp))))
            val t = ink.measure((if (pl == me && s.people == 1) "" else "") + PhaseTen.words(n), TextStyle(Color.White.copy(alpha = .82f), fontSize = (13 * p.dp / density).sp / fontScale, fontWeight = FontWeight.Bold))
            duel2pRimmed(t, r.center - Offset(t.size.width / 2f, t.size.height / 2f), Color.White.copy(alpha = .9f), Color(0xFF1A1240), 1.2f * p.dp)
        }
    }
}

/** A player at the head of the table: face, name, phase and how many cards they hold. */
private fun DrawScope.phaseSeat(p: PhasePlan, s: PhaseTenState, who: Int, name: String, faces: List<Int>, pulse: Float, ink: TextMeasurer) {
    val c = p.seats[who]; val r = 19 * p.dp; val active = s.turn == who && (s.step == PhaseStep.DRAW || s.step == PhaseStep.PLAY)
    val f = c - Offset(30 * p.dp, 0f)
    if (active) { drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(PhaseGold.copy(alpha = .5f * pulse), Color.Transparent), f, r * 2f), r * 2f, f); drawCircle(PhaseGold, r * 1.14f, f, style = Stroke(2.5f * p.dp)) }
    if (PhaseTen.human(s, who)) drawFace(who, f, r, if (s.step == PhaseStep.OVER && s.winner == who) Mood.HAPPY else Mood.CALM)
    else drawRival(faces[(who - s.people).coerceIn(0, 2)], f, r, if (s.step == PhaseStep.OVER) (if (s.winner == who) 1f else -.3f) else if (s.laid.getOrElse(who) { false }) .5f else 0f, if (active) pulse * .6f else 0f)
    val m = ink.measure(name, TextStyle(Color.White, fontSize = (13 * p.dp / density).sp / fontScale, fontWeight = FontWeight.Black))
    duel2pRimmed(m, Offset(f.x + r + 6 * p.dp, c.y - m.size.height - 1 * p.dp), Color.White, Color(0xFF1A1240), 1.3f * p.dp)
    val line = if (s.phase.isEmpty()) "" else if (s.phase[who] > 10) "All done" else "Phase ${s.phase[who]}${if (s.laid.getOrElse(who) { false }) " ✓" else ""}"
    val l = ink.measure(line, TextStyle(PhaseGold, fontSize = (12 * p.dp / density).sp / fontScale, fontWeight = FontWeight.Bold))
    duel2pRimmed(l, Offset(f.x + r + 6 * p.dp, c.y + 1 * p.dp), PhaseGold, Color(0xFF1A1240), 1.2f * p.dp)
}

/** How many cards each pile holds. */
private fun DrawScope.phaseCount(p: PhasePlan, s: PhaseTenState, ink: TextMeasurer) {
    val k = p.pileSize; val below = p.ch * (1 + k) / 2 + 2 * p.dp
    if (s.deck.isNotEmpty()) parlourPill("${s.deck.size}", Offset(p.deck.x + p.cw / 2f, p.deck.y + below), ink, cap = 12f)
}

private fun DrawScope.phaseEmpty(p: PhasePlan, o: Offset) {
    val w = p.cw * p.pileSize; val h = p.ch * p.pileSize; val c = o + Offset(p.cw / 2f, p.ch / 2)
    drawRoundRect(Color.Black.copy(alpha = .16f), Offset(c.x - w / 2, c.y - h / 2), Size(w, h), CornerRadius(8 * p.dp))
    drawRoundRect(Color.White.copy(alpha = .3f), Offset(c.x - w / 2, c.y - h / 2), Size(w, h), CornerRadius(8 * p.dp), style = Stroke(1.5f * p.dp, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6 * p.dp, 5 * p.dp))))
}

private fun DrawScope.phaseGlow(p: PhasePlan, o: Offset, k: Float) {
    val w = p.cw * p.pileSize; val h = p.ch * p.pileSize; val c = o + Offset(p.cw / 2f, p.ch / 2)
    for (i in 0..2) { val g = (4 + i * 4) * p.dp; drawRoundRect(PhaseGold.copy(alpha = k * (.8f - i * .25f)), Offset(c.x - w / 2 - g, c.y - h / 2 - g), Size(w + 2 * g, h + 2 * g), CornerRadius(10 * p.dp + g), style = Stroke(3 * p.dp)) }
}

/** One line saying what happens now, just above the hand. */
private fun DrawScope.phaseStatus(p: PhasePlan, s: PhaseTenState, me: Int, mine: Boolean, sel: List<Card>, covered: Boolean, name: (Int) -> String, ink: TextMeasurer) {
    val line = when {
        s.step == PhaseStep.SETUP || s.step == PhaseStep.ROUND || s.step == PhaseStep.OVER || covered -> return
        !mine -> "${name(s.turn)} ${if (s.step == PhaseStep.DRAW) "draws" else "plays"}…"
        s.step == PhaseStep.DRAW -> "Draw from the deck or the discard pile"
        sel.isEmpty() -> if (s.laid[me]) "Add cards to any group, then throw one away" else "Choose cards for your phase, or throw one away"
        sel.size == 1 -> if (s.laid[me]) "Tap a group to add it, or the discard pile" else "Tap the discard pile to throw it away"
        else -> if (s.laid[me]) "Tap a group to add them" else "${sel.size} cards chosen"
    }
    parlourPill(line, p.status, ink, if (mine) Look.Cream else Color(0xFF2A2060), if (mine) Look.Ink else Color.White, 13f)
}

// ==================== CARDS ====================

/** The sign of colour [k]: sun, leaf, wave or berry. */
internal fun DrawScope.phaseSign(k: Int, c: Offset, r: Float, col: Color) {
    when (k) {
        0 -> { drawCircle(col, r * .48f, c); for (i in 0 until 8) { val a = i * PI.toFloat() / 4; drawLine(col, c + Offset(cos(a), sin(a)) * (r * .66f), c + Offset(cos(a), sin(a)) * r, r * .17f, StrokeCap.Round) } }
        1 -> { val leaf = Path().apply { moveTo(c.x - r * .8f, c.y + r * .8f); cubicTo(c.x - r * .9f, c.y - r * .4f, c.x + r * .1f, c.y - r * 1f, c.x + r * .9f, c.y - r * .9f); cubicTo(c.x + r * .9f, c.y + r * .0f, c.x + r * .3f, c.y + r * .9f, c.x - r * .8f, c.y + r * .8f); close() }; drawPath(leaf, col); drawLine(Color.White.copy(alpha = .6f), c + Offset(-r * .6f, r * .6f), c + Offset(r * .55f, -r * .55f), r * .1f, StrokeCap.Round) }
        2 -> { val drop = Path().apply { moveTo(c.x, c.y - r); cubicTo(c.x + r * .25f, c.y - r * .5f, c.x + r * .75f, c.y - r * .05f, c.x + r * .75f, c.y + r * .3f); cubicTo(c.x + r * .75f, c.y + r * .75f, c.x + r * .4f, c.y + r, c.x, c.y + r); cubicTo(c.x - r * .4f, c.y + r, c.x - r * .75f, c.y + r * .75f, c.x - r * .75f, c.y + r * .3f); cubicTo(c.x - r * .75f, c.y - r * .05f, c.x - r * .25f, c.y - r * .5f, c.x, c.y - r); close() }; drawPath(drop, col); drawCircle(Color.White.copy(alpha = .55f), r * .16f, c + Offset(-r * .3f, r * .25f)) }
        else -> { for ((dx, dy) in listOf(-.42f to .3f, .42f to .3f, 0f to -.22f)) drawCircle(col, r * .42f, c + Offset(dx * r, dy * r)); for ((dx, dy) in listOf(-.42f to .3f, .42f to .3f, 0f to -.22f)) drawCircle(Color.White.copy(alpha = .45f), r * .1f, c + Offset((dx - .14f) * r, (dy - .14f) * r)); drawLine(col, c + Offset(0f, -r * .6f), c + Offset(r * .3f, -r * 1f), r * .14f, StrokeCap.Round) }
    }
}

private fun DrawScope.phaseText(ink: TextMeasurer, text: String, c: Offset, cap: Float, colour: Color, rim: Color, r: Float) {
    val m = ink.measure(text, TextStyle(colour, fontSize = (cap / density).sp / fontScale, fontWeight = FontWeight.Black)); duel2pRimmed(m, c - Offset(m.size.width / 2f, m.size.height / 2f), colour, rim, r)
}

/** One face of the Phase Ten pack, drawn once per size and kept. */
internal fun DrawScope.phaseFace(c: Card, ink: TextMeasurer) {
    val w = size.width; val h = size.height; val m = w * .06f; drawPaper()
    val inner = Path().apply { addRoundRect(RoundRect(m, m, w - m, h - m, CornerRadius(w * .07f))) }
    val k = PhaseCards.colour(c); val wild = PhaseCards.wild(c); val skip = PhaseCards.skip(c)
    val base = when { wild -> Color(0xFF1E1A4A); skip -> Color(0xFFD9473F); else -> PhaseHues[k] }; val deep = when { wild -> Color(0xFF0A0820); skip -> Color(0xFF7A1410); else -> PhaseDeep[k] }
    clipPath(inner) {
        drawRect(Brush.linearGradient(listOf(lerp(base, Color.White, .22f), base, deep), Offset.Zero, Offset(w * .6f, h)))
        // A faint pattern of the colour's sign.
        if (k >= 0) { val s = w * .26f; for (y in -1..6) for (x in -1..4) phaseSign(k, Offset(x * s + (if (y % 2 == 0) 0f else s / 2), y * s * .9f), s * .2f, Color.White.copy(alpha = .10f)) }
        if (wild) for (i in 0..3) rotate(i * 90f + 45f, center) { drawOval(Brush.verticalGradient(listOf(lerp(PhaseHues[i], Color.White, .25f), PhaseHues[i]), center.y - w * .42f, center.y), Offset(center.x - w * .15f, center.y - w * .44f), Size(w * .30f, w * .44f)) }
        drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = .22f), Color.Transparent), 0f, h * .35f), size = Size(w, h * .35f))
    }
    val ring = w * .31f
    when {
        wild -> { drawCircle(Color.Black.copy(alpha = .25f), ring * .78f, center + Offset(0f, w * .02f)); drawCircle(Color(0xFFFFFBF0), ring * .74f, center)
            val star = Path().apply { for (i in 0 until 10) { val a = -PI.toFloat() / 2 + i * PI.toFloat() / 5; val rr = if (i % 2 == 0) ring * .58f else ring * .25f; val pt = center + Offset(cos(a) * rr, sin(a) * rr); if (i == 0) moveTo(pt.x, pt.y) else lineTo(pt.x, pt.y) }; close() }
            drawPath(star, Brush.linearGradient(listOf(PhaseHues[0], PhaseHues[3], PhaseHues[2]), center - Offset(ring, ring), center + Offset(ring, ring)))
            phaseText(ink, "WILD", Offset(w / 2, h * .17f), w * .17f, Color.White, deep, w * .012f); phaseText(ink, "WILD", Offset(w / 2, h * .83f), w * .17f, Color.White, deep, w * .012f) }
        skip -> { drawCircle(Color.Black.copy(alpha = .25f), ring * .8f, center + Offset(0f, w * .02f)); drawCircle(Color(0xFFFFFBF0), ring * .76f, center)
            drawCircle(base, ring * .55f, center, style = Stroke(w * .07f)); drawLine(base, center + Offset(-ring * .39f, ring * .39f), center + Offset(ring * .39f, -ring * .39f), w * .07f)
            phaseText(ink, "SKIP", Offset(w / 2, h * .17f), w * .17f, Color.White, deep, w * .012f); phaseText(ink, "SKIP", Offset(w / 2, h * .83f), w * .17f, Color.White, deep, w * .012f) }
        else -> { val n = PhaseCards.number(c)
            drawCircle(Color.Black.copy(alpha = .25f), ring * .82f, center + Offset(0f, w * .025f)); drawCircle(Color(0xFFFFFBF0), ring * .78f, center); drawCircle(base.copy(alpha = .35f), ring * .78f, center, style = Stroke(w * .02f))
            phaseText(ink, "$n", center + Offset(0f, -w * .01f), w * (if (n >= 10) .40f else .46f), base, deep, w * .016f)
            if (n == 6 || n == 9) drawLine(deep, center + Offset(-w * .09f, ring * .52f), center + Offset(w * .09f, ring * .52f), w * .025f, StrokeCap.Round)
            for (corner in listOf(Offset(w * .17f, h * .11f), Offset(w * .83f, h * .89f))) { val flip = corner.y > h / 2
                rotate(if (flip) 180f else 0f, corner) { phaseText(ink, "$n", corner, w * .2f, Color.White, deep, w * .012f); phaseSign(k, corner + Offset(0f, w * .17f), w * .07f, Color.White) } } }
    }
}

/** Ten little steps rising into a crown, woven into the cloth. */
private fun DrawScope.phaseEmblem(c: Offset, r: Float, col: Color) {
    drawCircle(col, r, c, style = Stroke(r * .03f)); drawCircle(col, r * .9f, c, style = Stroke(r * .012f))
    for (i in 0 until 10) { val x = c.x - r * .6f + i * r * .12f; val top = c.y + r * .35f - i * r * .07f; drawRect(col, Offset(x, top), Size(r * .09f, c.y + r * .42f - top)) }
}

@Composable
private fun PhaseSeats(s: PhaseTenState, two: Boolean, endless: Boolean, level: Int, go: (Int, Int) -> Unit) {
    var n by remember { mutableStateOf(if (two) s.people.coerceAtLeast(2) else s.players) }
    val line = when { two -> "$n people pass one phone. Each finishes ten phases in turn; lowest score among the first to finish wins."
        endless -> "You and ${n - 1} computer ${if (n == 2) "player" else "players"}, all ten phases."
        else -> "You and ${s.players - 1} computer ${if (s.players == 2) "player" else "players"}. Be first to finish phase ${PhaseTen.goal(level)}." }
    ParlourPanel("Phase Ten", line) {
        if (two || endless) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) { for (k in 2..4) LookChip("$k", n == k, Modifier.weight(1f)) { n = k } }
        LookButton("Deal", Modifier.fillMaxWidth(), height = 50.dp) { if (two) go(n, n) else if (endless) go(n, 1) else go(s.players, 1) }
    }
}

private fun phaseWords(s: PhaseTenState, me: Int, hand: List<Card>, name: (Int) -> String) = buildString {
    append("Phase Ten. "); if (s.step == PhaseStep.SETUP || s.phase.isEmpty()) { append("Deal to begin."); return@buildString }
    for (p in 0 until s.players) append("${name(p)}: phase ${s.phase[p]}${if (s.laid[p]) ", laid" else ""}, ${s.hands[p].size} cards. ")
    s.pile.lastOrNull()?.let { append("Discard pile: ${PhaseCards.words(it)}. ") }
    append("Your hand: ${hand.joinToString { PhaseCards.words(it) }}.")
}

// ==================== HOW TO PLAY ====================

private fun DrawScope.phaseGuideCloth() { drawRoundRect(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF6A5AC0), Color(0xFF2B2172)), Offset(size.width * .4f, size.height * .3f), size.maxDimension * .8f), size = size, cornerRadius = CornerRadius(size.height * .08f)) }
private fun DrawScope.phaseGuideCard(c: Card, at: Offset, w: Float, ink: TextMeasurer, lift: Float = 0f, tilt: Float = 0f) {
    val a = artFor(w, ink, CardPrint.CLASSIC, CardBack.GARNET); drawCard(a, null, at, 1f, lift, tilt, picture = phasePicture(a, c, ink))
}
private fun pc(colour: Int, n: Int) = Card(colour * 12 + n - 1)

internal val PhaseTenGuide = listOf(
    GuidePage("Ten phases in order", "Each hand, try to lay your phase: sets of one number, runs in a row, or cards of one colour.", 3.4f) { t, ink ->
        phaseGuideCloth(); val w = size.width * .15f
        val set = listOf(pc(0, 7), pc(2, 7), pc(3, 7)); val run = listOf(pc(1, 3), pc(0, 4), Card(96), pc(3, 6))
        set.forEachIndexed { i, c -> val k = parlourEase(t, .2f + i * .2f, .6f + i * .2f); phaseGuideCard(c, Offset(size.width * (.06f + i * .09f), size.height * (.18f + (1 - k) * .6f)), w, ink, parlourHump(k) * .4f) }
        run.forEachIndexed { i, c -> val k = parlourEase(t, 1f + i * .2f, 1.4f + i * .2f); phaseGuideCard(c, Offset(size.width * (.5f + i * .1f), size.height * (.18f + (1 - k) * .6f)), w, ink, parlourHump(k) * .4f) }
        clothWords("set of 3", Offset(size.width * .22f, size.height * .86f), size.width * .055f, Color.White, ink); clothWords("run of 4", Offset(size.width * .7f, size.height * .86f), size.width * .055f, Color.White, ink)
    },
    GuidePage("Draw, play, throw away", "Take the top card of the deck or the discard pile, lay what you can, then throw one card away.", 3.2f) { t, ink ->
        phaseGuideCloth(); val w = size.width * .18f; val a = artFor(w, ink, CardPrint.CLASSIC, CardBack.GARNET)
        for (i in 0..3) drawCard(a, null, Offset(size.width * .14f, size.height * .12f) - Offset(i * 2f, i * 2f), 0f)
        phaseGuideCard(pc(2, 9), Offset(size.width * .38f, size.height * .12f), w, ink)
        val k = parlourEase(t, .3f, 1f); drawCard(a, null, Offset(size.width * .14f, size.height * .12f) + Offset(size.width * .3f, size.height * .42f) * k, k, parlourHump(k) * .5f, picture = if (k > .5f) phasePicture(a, pc(3, 11), ink) else null)
        val d = parlourEase(t, 1.6f, 2.3f); if (d > 0f) phaseGuideCard(pc(0, 2), Offset(size.width * .66f, size.height * .54f) + Offset(-size.width * .28f, -size.height * .42f) * d, w, ink, parlourHump(d) * .5f, d * 8f)
    },
    GuidePage("Wild and skip cards", "A wild card stands for any number or colour. A skip makes the next player miss a turn.", 3.0f) { t, ink ->
        phaseGuideCloth(); val w = size.width * .22f; val b = parlourHump(parlourEase(t, .2f, 1.2f))
        phaseGuideCard(Card(97), Offset(size.width * .18f, size.height * .16f), w, ink, b * .5f, -6f); phaseGuideCard(Card(105), Offset(size.width * .56f, size.height * .16f), w, ink, (1 - b) * .3f, 6f)
        clothWords("any card", Offset(size.width * .29f, size.height * .88f), size.width * .055f, Color.White, ink); clothWords("miss a turn", Offset(size.width * .67f, size.height * .88f), size.width * .055f, Color.White, ink)
    },
    GuidePage("Add on, go out", "Once your phase is down, add cards to any group. Empty your hand to end it: what others hold counts against them.", 3.6f) { t, ink ->
        phaseGuideCloth(); val w = size.width * .14f
        listOf(pc(1, 4), pc(1, 5), pc(2, 6), pc(0, 7)).forEachIndexed { i, c -> phaseGuideCard(c, Offset(size.width * (.12f + i * .08f), size.height * .14f), w, ink) }
        val k = parlourEase(t, .5f, 1.2f); phaseGuideCard(pc(3, 8), Offset(size.width * (.6f - .16f * k), size.height * (.6f - .46f * k)), w, ink, parlourHump(k) * .5f)
        if (k >= 1f) clothWords("+1", Offset(size.width * .55f, size.height * .1f), size.width * .07f, PhaseGold, ink)
        clothWords("5 · 10 · 15 · 25 points", Offset(size.width * .5f, size.height * .88f), size.width * .05f, Color.White, ink)
    }
)

/** A fan of Phase Ten cards: a run with a wild, and a skip on top. */
internal fun DrawScope.phaseTenCover(ink: TextMeasurer) {
    val u = minOf(size.width, size.height); val w = u * .26f; val c = Offset(center.x, center.y + u * .06f)
    drawWinGlow(c, u * .5f, 1f, PhaseGold)
    listOf(pc(2, 8), pc(0, 9), Card(96), pc(3, 11), Card(104)).forEachIndexed { i, card -> val a = (i - 2) * 13f; val at = c + Offset(sin(a * PI.toFloat() / 180f) * u * .3f, -cos(a * PI.toFloat() / 180f) * u * .3f + u * .18f) - Offset(w / 2, w * CARD_RATIO / 2)
        phaseGuideCard(card, at, w, ink, .3f, a) }
}
