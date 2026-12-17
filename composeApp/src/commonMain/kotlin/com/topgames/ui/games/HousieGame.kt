package com.topgames.ui.games

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

@Composable
internal fun HousieGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val mode = boardMode(game.id, state)
    key(mode) { HousieTable(game, state, store, mode) }
}

/** Ball colours by tens, as in a hall. */
private val HousieTens = listOf(Color(0xFFE24B4B), Color(0xFFF08A24), Color(0xFFE7B41C), Color(0xFF3FA34D), Color(0xFF1F9AA8), Color(0xFF2F6BD8), Color(0xFF7A4FD0), Color(0xFFC0428A), Color(0xFF6B4A2E), Color(0xFF6B4A2E))
private fun housieBall(n: Int) = HousieTens[(if (n == 90) 8 else n / 10).coerceIn(0, 9)]
private val HousieGold = Color(0xFFFFD36B)
private val HousieInk = Color(0xFF2B1A12)
private val HousieDauber = listOf(Color(0xFFE8457A), Color(0xFF2F8FE0), Color(0xFF35B36E), Color(0xFFF2A23A))
/** Housie's hall: peacock-teal cloth in a brass rail. */
private val HousieCloth = ChanceCloth(Color(0xFF1C8A84) to Color(0xFF074442), Color(0xFF0F5250) to Color(0xFF03201F), ChanceRim.BRASS, Color(0xFFF4D488) to Color(0xFFA07228), Color(0xFFB69050) to Color(0xFF4A3010), Color(0xFFFFE0A0), 65)

/** Old hall names for some numbers. */
private val HousieNames = mapOf(1 to "Kelly's eye", 7 to "Lucky seven", 8 to "Garden gate", 9 to "Doctor's orders", 11 to "Legs eleven", 13 to "Unlucky for some", 16 to "Sweet sixteen", 21 to "Key of the door", 22 to "Two little ducks", 27 to "Gateway to heaven", 33 to "All the threes", 44 to "All the fours", 45 to "Halfway there", 50 to "Half a century", 55 to "Snakes alive", 66 to "Clickety click", 77 to "Two little crutches", 88 to "Two fat ladies", 89 to "Nearly there", 90 to "Top of the shop")
private fun housieCall(n: Int) = HousieNames[n] ?: if (n < 10) "On its own, number $n" else "${n / 10} and ${n % 10}, $n"

/** Where things go: the caller with the cage and the ball, the board of 90, the prizes, and the people's tickets. */
private class HousiePlan(val size: Size, d: Density, val wide: Boolean, val people: Int, val bots: Int) {
    val dp = d.density; val e = 10 * dp
    val caller: Rect; val board: Rect; val prizes: Rect; val rivals: Rect; val tickets: List<Rect>
    init {
        val w = size.width; val h = size.height
        if (!wide) {
            caller = Rect(e, e, w - e, e + minOf(h * .22f, 170 * dp))
            rivals = Rect(e, caller.bottom + 4 * dp, w - e, caller.bottom + 4 * dp + 56 * dp)
            val bw = w - 2 * e; board = Rect(e, rivals.bottom + 4 * dp, w - e, rivals.bottom + 4 * dp + minOf(bw / 15f * 6f * .9f, h * .21f))
            prizes = Rect(e, board.bottom + 8 * dp, w - e, board.bottom + 8 * dp + 34 * dp)
            val top = prizes.bottom + 10 * dp; val room = h - e - top; val each = room / people
            val th = minOf(each - 8 * dp, (w - 2 * e) / 9f * 3f * .95f + 40 * dp)
            tickets = List(people) { i -> Rect(e, top + i * each + (each - th) / 2, w - e, top + i * each + (each - th) / 2 + th) }
        } else {
            val left = w * .46f
            caller = Rect(e, e, left - e, e + minOf(h * .34f, 170 * dp))
            board = Rect(e, caller.bottom + 8 * dp, left - e, (caller.bottom + 8 * dp + (left - 2 * e) / 15f * 6f * .7f).coerceAtMost(h - e - 64 * dp))
            rivals = Rect(e, board.bottom + 6 * dp, left - e, h - e)
            prizes = Rect(left + e, e, w - e, e + 34 * dp)
            val top = prizes.bottom + 10 * dp; val room = h - e - top; val cols = if (people > 2) 2 else 1; val rows = (people + cols - 1) / cols
            val cw = (w - left - 2 * e - (cols - 1) * 10 * dp) / cols; val ch = minOf(room / rows - 8 * dp, cw / 9f * 3f + 40 * dp)
            tickets = List(people) { i -> val c = i % cols; val r = i / cols; Rect(left + e + c * (cw + 10 * dp), top + r * (ch + 8 * dp), left + e + c * (cw + 10 * dp) + cw, top + r * (ch + 8 * dp) + ch) }
        }
    }
    /** The cells of a ticket: a strip at the top for the name and the call-out button, then 3 rows of 9. */
    fun head(t: Rect) = minOf(36 * dp, t.height * .26f)
    fun cell(t: Rect, i: Int): Rect { val top = t.top + head(t); val cw = t.width / 9f; val ch = (t.bottom - top) / 3f; val r = i / 9; val c = i % 9; return Rect(t.left + c * cw, top + r * ch, t.left + (c + 1) * cw, top + (r + 1) * ch) }
    fun claim(t: Rect): Rect { val hh = head(t); val bw = minOf(130 * dp, t.width * .36f); return Rect(t.right - bw - 5 * dp, t.top + 4 * dp, t.right - 5 * dp, t.top + hh - 4 * dp) }
    fun ballCentre() = Offset(maxOf(caller.center.x - caller.width * .05f, cage().x + caller.height * .36f + caller.height * .3f * .85f), caller.center.y)
    fun cage() = Offset(caller.left + caller.height * .55f, caller.center.y)
}

@Composable
private fun HousieTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, mode: BoardMode) {
    val endless = mode == BoardMode.ENDLESS; val two = mode == BoardMode.FRIENDS; val slot = mode.slot(game.id)
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<HousieState>(store, slot, session) { s -> (if (two) s.people >= 2 else s.people == 1 && s.endless == endless && (endless || s.level == level)) && (s.step == HousieStep.SETUP || s.tickets.size == s.players && s.tickets.all { Housie.valid(it) }) && (two || endless || s.step != HousieStep.OVER) }
    var now by remember(session) { mutableStateOf(saved ?: Housie.new(level, endless, Random.nextLong()).let { if (two) it.copy(people = 2, players = 4) else it }) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, slot, session, inProgress = !finished) { now }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer(128); val sparks = remember(session) { Sparks() }; val words = remember(session) { Duel2pSay() }
    var plan by remember(session) { mutableStateOf<HousiePlan?>(null) }
    var paused by remember(session) { mutableStateOf(saved?.step == HousieStep.CALLING) }
    var cheer by remember(session) { mutableStateOf<String?>(null) }; var hint by remember(session) { mutableStateOf(false) }
    val roll = remember(session) { Animatable(1f) }; val stamp = remember(session) { mutableStateMapOf<Int, Animatable<Float, *>>() }
    var shake by remember(session) { mutableStateOf<Pair<Int, Int>?>(null) }; val shakeK = remember(session) { Animatable(1f) }
    val spin = rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(2400, easing = LinearEasing)))
    val pulse = rememberInfiniteTransition().animateFloat(.4f, 1f, infiniteRepeatable(tween(700), RepeatMode.Reverse))
    val faces = remember(level, endless) { val l = if (endless) 3 else level; List(7) { (l + it * 2) % 6 } }
    fun human(p: Int) = Housie.human(now, p)
    fun nameOf(p: Int) = if (human(p)) (if (now.people == 1) "You" else "Player ${p + 1}") else CasinoRivals[faces[(p - now.people).coerceIn(0, 6)]].name.let { if ((p - now.people) >= 6) "$it II" else it }
    val beat = if (endless) 2600 else (3400 - level * 90).coerceAtLeast(2300)

    fun apply(next: HousieState) {
        val before = now; now = next
        val q = plan ?: return
        for (k in HousiePrize.entries) if (next.won[k.ordinal] >= 0 && before.won[k.ordinal] < 0) {
            val p = next.won[k.ordinal]; val r = housiePrizeRect(q, k.ordinal)
            sparks.burst(r.center, HousieGold, q.dp * 20, 14, 1.1f); words.say("${nameOf(p)}: ${k.words}!", Offset(q.size.width / 2, r.bottom + 30 * q.dp), HousieGold, true)
            store.playClip("chance_cash.wav", k.ordinal, .55f); if (human(p)) { haptic.performHapticFeedback(HapticFeedbackType.LongPress); store.playClip("crowd_clap.wav", 0, .4f) }
        }
        for (p in next.bogeys.indices) if (next.bogeys[p] > before.bogeys.getOrElse(p) { 0 }) { store.playEffect(FoleyEffect.WOOD_THUD); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            val t = q.tickets.getOrNull(p); words.say("Bogey! No prize there: −${next.price}", t?.let { Offset(it.center.x, it.top) } ?: Offset(q.size.width / 2, q.size.height / 2), Color(0xFFFFB0A8), true) }
    }
    fun deal(players: Int? = null, people: Int? = null) {
        scope.launch { store.playClip("chance_cup.wav", 0, .5f); var s = if (players != null) Housie.seat(now, players, people ?: now.people) else now
            now = Housie.deal(s); paused = false; hint = false; stamp.clear() }
    }
    fun daub(p: Int, cell: Int) {
        val s = now; if (s.step != HousieStep.CALLING) return
        val n = s.tickets[p][cell]; if (n == 0) return
        val next = Housie.daub(s, p, cell)
        if (next == null) { shake = p to cell; scope.launch { shakeK.snapTo(0f); shakeK.animateTo(1f, tween(380)) }; store.playEffect(FoleyEffect.SOFT_TICK); plan?.let { q -> words.say("$n isn't called yet", q.cell(q.tickets[p], cell).center, Color.White) }; return }
        hint = false; now = next
        if (cell in next.marks[p]) { store.playClip("word_marker.wav", n, .55f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); val a = Animatable(0f); stamp[p * 100 + cell] = a; scope.launch { a.animateTo(1f, spring(.5f, 500f)) } }
        else store.playEffect(FoleyEffect.SOFT_TICK)
    }
    fun claim(p: Int) { val s = now; if (s.step != HousieStep.CALLING) return; store.playClip("duel_claim.wav", 0, .5f); apply(Housie.claim(s, p)) }

    // The caller: a ball every few seconds; it rolls out of the cage and settles in the middle.
    LaunchedEffect(session, now.called, now.step, paused) {
        val s = now; if (s.step != HousieStep.CALLING || paused) return@LaunchedEffect
        if (s.called >= 90) { apply(Housie.finish(s)); return@LaunchedEffect }
        tablePause(if (s.called == 0) 900 else beat)
        if (now !== s && now.called != s.called) return@LaunchedEffect
        store.playClip("dice_cup_shake.wav", 0, .3f)
        val next = Housie.call(now); now = next
        store.playClip("bead_note.wav", (Housie.last(next) - 1) / 10, .6f)
        roll.snapTo(0f); roll.animateTo(1f, tween(650, easing = FastOutSlowInEasing))
        for (p in 0 until next.players) if (!human(p) || next.auto) { val i = next.tickets[p].indexOf(Housie.last(next)); if (i >= 0 && human(p)) { val a = Animatable(0f); stamp[p * 100 + i] = a; launch { a.animateTo(1f, spring(.5f, 500f)) } } }
    }
    // Computer players call out a little after their ticket makes a prize.
    LaunchedEffect(session, now.step) {
        if (now.step != HousieStep.CALLING) return@LaunchedEffect
        val ready = HashMap<Int, Int>(); var clock = 0; val r = CardRandom(now.luck * 3 + now.games)
        while (now.step == HousieStep.CALLING) {
            tablePause(100); if (paused) continue; clock += 100
            for (p in now.people until now.players) {
                if (Housie.claimable(now, p).isEmpty()) { ready.remove(p); continue }
                val at = ready.getOrPut(p) { clock + Housie.reaction(now.level, now.endless, p, r) }
                if (clock >= at) { ready.remove(p); apply(Housie.claim(now, p)) }
            }
        }
    }
    // The end of a game.
    LaunchedEffect(session, now.step, now.games) {
        val s = now; if (s.step != HousieStep.OVER || finished) return@LaunchedEffect
        val full = s.won[HousiePrize.FULL_HOUSE.ordinal]
        tablePause(600); if (full >= 0 && human(full)) { store.playEffect(FoleyEffect.SUGAR_WIN); store.playClip("noon_bell.wav", 0, .35f); plan?.let { q -> repeat(4) { i -> sparks.burst(Offset(q.size.width * (.2f + .2f * i), q.size.height * .55f), HousieTens[i * 2], q.dp * 30, 18, 1.3f) } } }
        cheer = if (full < 0) "All 90 called" else "${nameOf(full)}: full house!"; tablePause(1800); cheer = null
        if (endless) store.updateVaultBestScore(game, s.chips[0])
        if (!endless && !two) { finished = true
            if (Housie.youWon(s)) store.recordVaultWin(game, s.chips[0], "Level $level won!", Housie.stars(s))
            else store.recordVaultLoss(game, "Not enough prizes", "Mark numbers quickly and tap Housie! the moment a line or five are done.")
        }
    }

    CardRoom(
        top = { m, wide ->
            val s = now
            val title = when { s.step == HousieStep.SETUP -> if (two) "Housie · ${s.people} players" else if (endless) "Endless · game after game" else "Level $level · win ${Housie.need(level)} prize${if (Housie.need(level) > 1) "s" else ""}"
                else -> "Ball ${s.called} of 90 · ticket ${s.price}" }
            SlimGoal(m, title, if (s.step == HousieStep.SETUP) null else s.called / 90f, if (s.chips.isEmpty()) emptyList() else listOf("chips" to "${s.chips[0]}", "won" to "${s.paid.filterIndexed { i, _ -> s.won[i] == 0 }.sum()}"), wide)
        },
        tools = { m, wide ->
            val pause: @Composable (Modifier) -> Unit = { ToolTile(it, if (paused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause, if (paused) "Go on" else "Pause", active = paused, ready = now.step == HousieStep.CALLING) { store.playTap(); paused = !paused } }
            val auto: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.AutoFixHigh, "Auto", active = now.auto) { store.playTap(); now = now.copy(auto = !now.auto) } }
            val hintTile: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.Lightbulb, "Hint", ready = now.step == HousieStep.CALLING) { store.playTap(); hint = true } }
            val people: @Composable (Modifier) -> Unit = { if (!state.dailyModeActive) FriendsTool(it, store, game.id, mode, label = "Friends") }
            if (two) ToolGrid(m, wide, pause, auto, hintTile, people)
            else ToolGrid(m, wide, pause, auto, hintTile, { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, now.step != HousieStep.CALLING) }, people)
        }
    ) { wide ->
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val area = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat()); val density = LocalDensity.current
            val here = remember(area, density, wide, now.people, now.players) { HousiePlan(area, density, wide, now.people, now.players - now.people) }
            SideEffect { plan = here }
            val latest by rememberUpdatedState(now)
            ChanceFelt(HousieCloth, Modifier.fillMaxSize())
            Canvas(Modifier.fillMaxSize().semantics { contentDescription = housieWords(now, ::nameOf) }.pointerInput(here) {
                detectTapGestures { at -> val s = latest; if (s.step != HousieStep.CALLING) return@detectTapGestures
                    for (p in 0 until s.people) { val t = here.tickets.getOrNull(p) ?: continue
                        if (here.claim(t).inflate(8 * here.dp).contains(at)) { claim(p); return@detectTapGestures }
                        if (t.contains(at)) { val i = (0 until 27).firstOrNull { here.cell(t, it).contains(at) }; if (i != null) daub(p, i); return@detectTapGestures } } }
            }) {
                housieCaller(here, now, roll.value, spin.value, ink)
                housieRivals(here, now, ::nameOf, faces, ink)
                housieBoard(here, now, ink)
                housiePrizes(here, now, ::nameOf, ink)
                for (p in 0 until minOf(now.people, now.tickets.size)) here.tickets.getOrNull(p)?.let { t -> housieTicket(here, now, p, t, nameOf(p), { stamp[p * 100 + it]?.value ?: 1f }, if (shake?.first == p) shake!!.second to shakeK.value else null, hint, pulse.value, ink) }
            }
            SparkLayer(sparks, Modifier.fillMaxSize()); Duel2pSayLayer(words, Modifier.fillMaxSize()); Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
            AnimatedVisibility(now.step == HousieStep.SETUP, Modifier.align(Alignment.Center), enter = scaleIn(spring(.65f, 380f), .8f) + fadeIn(), exit = scaleOut(tween(120), .9f) + fadeOut(tween(120))) {
                HousieSeats(now, two, endless, level) { players, people, price -> now = now.copy(price = price); deal(players, people) }
            }
            AnimatedVisibility(now.step == HousieStep.OVER && (two || endless) && cheer == null, Modifier.align(Alignment.Center), enter = scaleIn(spring(.65f, 380f), .8f) + fadeIn(), exit = scaleOut(tween(120), .9f) + fadeOut(tween(120))) {
                val s = now
                ParlourPanel("Game over", "Prizes paid from a pool of ${Housie.pool(s)} chips.", width = 330.dp) {
                    ParlourScores(listOf("", "Prizes", "Chips"), List(s.players) { p -> listOf(nameOf(p), "${s.won.count { it == p }}", "${s.chips[p]}") }, mark = if (s.people == 1) 0 else -1)
                    LookButton("Next game", Modifier.fillMaxWidth(), height = 50.dp) { deal() }
                }
            }
        }
    }
}

private fun housiePrizeRect(p: HousiePlan, i: Int): Rect { val w = p.prizes.width / 5f; return Rect(p.prizes.left + i * w + 2 * p.dp, p.prizes.top, p.prizes.left + (i + 1) * w - 2 * p.dp, p.prizes.bottom) }

/** The caller's corner: a glass cage of tumbling balls, the ball just called, its old hall name, and the last few balls. */
private fun DrawScope.housieCaller(p: HousiePlan, s: HousieState, k: Float, spin: Float, ink: TextMeasurer) {
    val r = p.caller; val dp = p.dp
    drawRoundRect(Color.Black.copy(alpha = .25f), r.topLeft + Offset(0f, 3 * dp), r.size, CornerRadius(18 * dp))
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF0E3E3C), Color(0xFF041A1A)), r.top, r.bottom), r.topLeft, r.size, CornerRadius(18 * dp))
    drawRoundRect(HousieGold.copy(alpha = .6f), r.topLeft + Offset(3 * dp, 3 * dp), Size(r.width - 6 * dp, r.height - 6 * dp), CornerRadius(15 * dp), style = Stroke(1.2f * dp))
    // The cage: balls tumbling round inside a glass globe on a brass stand.
    val c = p.cage(); val g = r.height * .36f
    drawRect(Brush.horizontalGradient(listOf(Color(0xFF8A6228), HousieGold, Color(0xFF8A6228)), c.x - g * .2f, c.x + g * .2f), Offset(c.x - g * .2f, c.y + g * .8f), Size(g * .4f, g * .3f))
    drawCircle(Color(0xFF021010).copy(alpha = .6f), g, c)
    val left = 90 - s.called
    if (s.step != HousieStep.SETUP) for (i in 0 until minOf(14, left)) { val a = (spin * 2 * PI.toFloat() * (1 + i % 3 * .4f)) + i * 2.4f; val rr = g * (.25f + (i * 37 % 10) / 16f); val bc = c + Offset(cos(a) * rr.coerceAtMost(g * .72f), sin(a) * rr.coerceAtMost(g * .72f) * .9f + g * .1f)
        drawChanceBall(bc, g * .2f, HousieTens[(i * 3) % 9], (i * 37) % 90 + 1, ink, .5f + .5f * sin(a), 1f, false) }
    drawCircle(Color.White.copy(alpha = .12f), g, c); drawCircle(Color.White.copy(alpha = .35f), g, c, style = Stroke(2 * dp))
    drawArc(Color.White.copy(alpha = .55f), 200f, 60f, false, c - Offset(g * .8f, g * .8f), Size(g * 1.6f, g * 1.6f), style = Stroke(3 * dp, cap = StrokeCap.Round))
    // The ball just called rolls from the cage to the middle.
    val n = Housie.last(s); val mid = p.ballCentre(); val br = r.height * .3f
    if (n > 0) {
        val at = c + (mid - c) * k - Offset(0f, br * 1.2f * 4 * k * (1 - k)); drawCircle(Color.Black.copy(alpha = .3f), br * (.6f + .4f * k), mid + Offset(0f, br * .95f), alpha = k)
        drawChanceBall(at, br * (.55f + .45f * k), housieBall(n), n, ink, .5f + .5f * sin((1 - k) * 12f))
        if (k > .8f) { val w = ink.measure(housieCall(n), TextStyle(HousieGold, fontSize = (minOf(13 * dp, r.height * .11f) / density).sp / fontScale, fontWeight = FontWeight.Bold)); duel2pRimmed(w, Offset(mid.x - w.size.width / 2f, mid.y + br + 4 * dp), HousieGold, Color(0xFF041A1A), 1.1f * dp, (k - .8f) * 5f) }
    } else chanceWords(if (s.step == HousieStep.SETUP) "Housie" else "Eyes down…", mid, r.height * .16f, HousieGold, ink)
    // The last five balls.
    // The balls called before it, in a row to its right: as many as fit.
    val room = r.right - 12 * dp - (mid.x + br + 10 * dp); val sr = minOf(r.height * .14f, room / 4.6f)
    val fit = if (sr <= 4 * dp) 0 else ((room - 2 * sr) / (2.2f * sr)).toInt() + 1
    val past = s.balls.take(s.called).dropLast(1).takeLast(fit.coerceIn(0, 5)).reversed()
    past.forEachIndexed { i, b -> drawChanceBall(Offset(r.right - 12 * dp - sr - i * sr * 2.2f, r.top + r.height * .32f), sr, housieBall(b), b, ink, 0f, 1f - i * .12f) }
    if (s.step != HousieStep.SETUP) { val t = ink.measure("$left left", TextStyle(Color.White.copy(alpha = .8f), fontSize = (12 * dp / density).sp / fontScale, fontWeight = FontWeight.Bold)); drawText(t, topLeft = Offset(r.right - 12 * dp - t.size.width, r.bottom - t.size.height - 8 * dp)) }
}

/** The computer players: a face each, with what they have won. */
private fun DrawScope.housieRivals(p: HousiePlan, s: HousieState, name: (Int) -> String, faces: List<Int>, ink: TextMeasurer) {
    val bots = (s.people until s.players).toList(); if (bots.isEmpty() || s.step == HousieStep.SETUP) return
    val r = p.rivals; val dp = p.dp; val each = r.width / bots.size; val fr = minOf(16 * dp, each * .2f, r.height * .3f)
    bots.forEachIndexed { i, q -> val c = Offset(r.left + each * (i + .5f), r.top + fr + 2 * dp)
        val won = s.won.count { it == q }; val near = Housie.claimable(s, q).isNotEmpty()
        drawRival(faces[(q - s.people).coerceIn(0, 6)], c, fr, if (won > 0) .8f else if (near) .5f else 0f)
        val m = ink.measure(name(q), TextStyle(Color.White, fontSize = (11 * dp / density).sp / fontScale, fontWeight = FontWeight.Black)); duel2pRimmed(m, Offset(c.x - m.size.width / 2f, c.y + fr + 1 * dp), Color.White, Color(0xFF041A1A), 1.1f * dp)
        for (j in 0 until won) drawCircle(HousieGold, 3.5f * dp, Offset(c.x + fr + 3 * dp, c.y - fr + j * 8 * dp)) }
}

/** The board of 90: called numbers light up, the last one glows. */
private fun DrawScope.housieBoard(p: HousiePlan, s: HousieState, ink: TextMeasurer) {
    val r = p.board; val dp = p.dp; val called = Housie.calledSet(s); val last = Housie.last(s)
    drawRoundRect(Color.Black.copy(alpha = .3f), r.topLeft + Offset(0f, 2 * dp), r.size, CornerRadius(12 * dp)); drawRoundRect(Color(0xFF052A29), r.topLeft, r.size, CornerRadius(12 * dp))
    val cw = (r.width - 8 * dp) / 15f; val ch = (r.height - 8 * dp) / 6f; val style = TextStyle(Color.White, fontSize = (minOf(ch * .5f, cw * .42f) / density).sp / fontScale, fontWeight = FontWeight.Bold)
    for (n in 1..90) { val i = n - 1; val c = Offset(r.left + 4 * dp + (i % 15 + .5f) * cw, r.top + 4 * dp + (i / 15 + .5f) * ch); val on = n in called
        if (on) drawRoundRect(if (n == last) HousieGold else housieBall(n), c - Offset(cw * .44f, ch * .42f), Size(cw * .88f, ch * .84f), CornerRadius(ch * .3f))
        val m = ink.measure("$n", style.copy(color = if (on) (if (n == last) HousieInk else Color.White) else Color.White.copy(alpha = .28f))); drawText(m, topLeft = c - Offset(m.size.width / 2f, m.size.height / 2f)) }
}

private fun DrawScope.housiePrizes(p: HousiePlan, s: HousieState, name: (Int) -> String, ink: TextMeasurer) {
    if (s.step == HousieStep.SETUP) return
    HousiePrize.entries.forEachIndexed { i, k -> val r = housiePrizeRect(p, i); val w = s.won[i]
        drawRoundRect(Color.Black.copy(alpha = .25f), r.topLeft + Offset(0f, 2 * p.dp), r.size, CornerRadius(r.height / 2))
        drawRoundRect(if (w < 0) Look.Cream else if (Housie.human(s, w)) HousieGold else Color(0xFF1E5250), r.topLeft, r.size, CornerRadius(r.height / 2))
        val top = ink.measure(k.words, TextStyle(if (w >= 0 && !Housie.human(s, w)) Color.White else Look.Ink, fontSize = (minOf(11 * p.dp, r.width * .13f) / density).sp / fontScale, fontWeight = FontWeight.Black))
        val low = ink.measure(if (w < 0) "${Housie.prize(s, k)}" else name(w), TextStyle(if (w >= 0 && !Housie.human(s, w)) HousieGold else Look.Plum, fontSize = (minOf(10.5f * p.dp, r.width * .12f) / density).sp / fontScale, fontWeight = FontWeight.Bold))
        drawText(top, topLeft = Offset(r.center.x - top.size.width / 2f, r.center.y - top.size.height + 1 * p.dp)); drawText(low, topLeft = Offset(r.center.x - low.size.width / 2f, r.center.y - 1 * p.dp)) }
}

/** A paper ticket: a coloured strip with the owner's name and the call-out button, then the 27 cells. Marks are round dabs of ink that splash on. */
private fun DrawScope.housieTicket(p: HousiePlan, s: HousieState, who: Int, t: Rect, name: String, stamp: (Int) -> Float, shake: Pair<Int, Float>?, hint: Boolean, pulse: Float, ink: TextMeasurer) {
    val dp = p.dp; val col = HousieDauber[who % 4]; val hh = p.head(t)
    drawRoundRect(Color.Black.copy(alpha = .3f), t.topLeft + Offset(0f, 4 * dp), t.size, CornerRadius(10 * dp))
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFFFFCF2), Color(0xFFF5ECD6)), t.top, t.bottom), t.topLeft, t.size, CornerRadius(10 * dp))
    drawRoundRect(lerp(col, Color.Black, .15f), t.topLeft, Size(t.width, hh), CornerRadius(10 * dp)); drawRect(lerp(col, Color.Black, .15f), Offset(t.left, t.top + hh / 2), Size(t.width, hh / 2))
    val nm = ink.measure(name, TextStyle(Color.White, fontSize = (minOf(14 * dp, hh * .45f) / density).sp / fontScale, fontWeight = FontWeight.Black)); duel2pRimmed(nm, Offset(t.left + 12 * dp, t.top + hh / 2 - nm.size.height / 2f), Color.White, lerp(col, Color.Black, .6f), 1.1f * dp)
    val chips = ink.measure("${s.chips.getOrElse(who) { 0 }} chips", TextStyle(Color.White.copy(alpha = .9f), fontSize = (minOf(12 * dp, hh * .38f) / density).sp / fontScale, fontWeight = FontWeight.Bold)); drawText(chips, topLeft = Offset(t.left + 20 * dp + nm.size.width, t.top + hh / 2 - chips.size.height / 2f))
    // The call-out button: always there; a claim with no prize is a bogey.
    val b = p.claim(t); val can = s.step == HousieStep.CALLING
    drawRoundRect(Color.Black.copy(alpha = .3f), b.topLeft + Offset(0f, 2 * dp), b.size, CornerRadius(b.height / 2))
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFFFE38A), HousieGold, Color(0xFFD89A1E)), b.top, b.bottom), b.topLeft, b.size, CornerRadius(b.height / 2))
    val bw = ink.measure("Housie!", TextStyle(HousieInk, fontSize = (minOf(15 * dp, b.height * .5f) / density).sp / fontScale, fontWeight = FontWeight.Black)); drawText(bw, topLeft = b.center - Offset(bw.size.width / 2f, bw.size.height / 2f), alpha = if (can) 1f else .5f)
    // Cells.
    val called = Housie.calledSet(s)
    for (i in 0 until 27) { val r = p.cell(t, i); val n = s.tickets[who][i]
        drawRect(Color(0xFFD8C8A6), r.topLeft, r.size, style = Stroke(1 * dp))
        if (n == 0) { drawRect(lerp(col, Color.White, .82f), r.topLeft + Offset(1 * dp, 1 * dp), Size(r.width - 2 * dp, r.height - 2 * dp)); continue }
        val dx = if (shake?.first == i) sin(shake.second * 18f) * (1 - shake.second) * 6 * dp else 0f
        val marked = i in s.marks[who]
        // Under a dab the number shows through in white with a dark rim, so a marked ticket still reads.
        if (marked) { val k = stamp(i); val rr = minOf(r.width, r.height) * .42f * (.4f + .6f * k)
            drawCircle(col.copy(alpha = .85f), rr, r.center); drawCircle(lerp(col, Color.Black, .25f), rr, r.center, style = Stroke(1.5f * dp)); drawCircle(Color.White.copy(alpha = .25f), rr * .35f, r.center - Offset(rr * .3f, rr * .3f))
            if (k < 1f) for (j in 0 until 6) { val a = j * 1.05f; drawCircle(col.copy(alpha = .7f * (1 - k)), rr * .12f, r.center + Offset(cos(a), sin(a)) * (rr * (1.1f + .6f * k))) } }
        val m = ink.measure("$n", TextStyle(if (marked) Color.White else HousieInk, fontSize = (minOf(r.height * .5f, r.width * .42f) / density).sp / fontScale, fontWeight = FontWeight.Black))
        if (marked) duel2pRimmed(m, r.center - Offset(m.size.width / 2f - dx, m.size.height / 2f), Color.White, lerp(col, Color.Black, .6f), 1.2f * dp) else drawText(m, topLeft = r.center - Offset(m.size.width / 2f - dx, m.size.height / 2f))
        if (!marked && hint && n in called) drawCircle(HousieGold.copy(alpha = .7f * pulse), minOf(r.width, r.height) * .44f, r.center, style = Stroke(3 * dp))
    }
}

@Composable
private fun HousieSeats(s: HousieState, two: Boolean, endless: Boolean, level: Int, go: (Int, Int, Int) -> Unit) {
    var people by remember { mutableStateOf(s.people.coerceAtLeast(2)) }; var price by remember { mutableStateOf(s.price) }
    val bots = if (two) 2 else if (endless) 4 else Housie.opponents(level)
    val line = if (two) "$people people, each with a ticket, and 2 computer players. Mark the numbers called, then call out Housie! for a prize." else if (endless) "You and $bots computer players, game after game. Keep your chips growing." else "You and $bots computer players, one ticket each. Win ${Housie.need(level)} of the 5 prizes."
    ParlourPanel("Housie", line) {
        if (two) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) { for (k in 2..4) LookChip("$k", people == k, Modifier.weight(1f)) { people = k } }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) { for (v in Housie.prices()) LookChip("$v chips", price == v, Modifier.weight(1f)) { price = v } }
        LookButton("Buy tickets", Modifier.fillMaxWidth(), height = 50.dp) { if (two) go(people + 2, people, price) else go(1 + bots, 1, price) }
    }
}

private fun housieWords(s: HousieState, name: (Int) -> String) = buildString {
    append("Housie. "); if (s.step == HousieStep.SETUP) { append("Buy tickets to begin."); return@buildString }
    append("Ball ${s.called}: ${Housie.last(s)}. ")
    for (k in HousiePrize.entries) append("${k.words}: ${if (s.won[k.ordinal] < 0) "open" else name(s.won[k.ordinal])}. ")
}

// ==================== HOW TO PLAY ====================

private fun DrawScope.housieGuideCloth() { drawRoundRect(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF1C8A84), Color(0xFF074442)), Offset(size.width * .4f, size.height * .3f), size.maxDimension * .8f), size = size, cornerRadius = CornerRadius(size.height * .08f)) }
private val HousieSample = listOf(4, 0, 23, 0, 41, 0, 60, 0, 85, 0, 15, 0, 34, 47, 0, 68, 0, 88, 7, 0, 28, 0, 49, 0, 0, 73, 90)
private fun DrawScope.housieMini(t: Rect, marks: Set<Int>, ink: TextMeasurer, k: Float = 1f) {
    drawRoundRect(Color(0xFFFFFCF2), t.topLeft, t.size, CornerRadius(t.height * .06f)); val cw = t.width / 9; val ch = t.height / 3
    for (i in 0 until 27) { val r = Rect(t.left + i % 9 * cw, t.top + i / 9 * ch, t.left + (i % 9 + 1) * cw, t.top + (i / 9 + 1) * ch); drawRect(Color(0xFFD8C8A6), r.topLeft, r.size, style = Stroke(1f))
        val n = HousieSample[i]; if (n == 0) { drawRect(Color(0xFFF7D6DC), r.topLeft + Offset(1f, 1f), Size(r.width - 2, r.height - 2)); continue }
        val m = ink.measure("$n", TextStyle(HousieInk, fontSize = (r.height * .45f / density).sp / fontScale, fontWeight = FontWeight.Black)); drawText(m, topLeft = r.center - Offset(m.size.width / 2f, m.size.height / 2f))
        if (i in marks) drawCircle(HousieDauber[0].copy(alpha = .75f), minOf(r.width, r.height) * .42f * k, r.center) }
}

internal val HousieGuide = listOf(
    GuidePage("Numbers are called", "Balls 1 to 90 come out one at a time. Each ticket holds 15 of them in 3 rows.", 3.0f) { t, ink ->
        housieGuideCloth(); val k = parlourEase(t, .2f, 1f); val c = Offset(size.width * (.2f + .3f * k), size.height * (.3f - .15f * parlourHump(k)))
        drawChanceBall(c, size.height * .16f, housieBall(23), 23, ink, .5f + .5f * sin((1 - k) * 12f))
        housieMini(Rect(size.width * .08f, size.height * .55f, size.width * .92f, size.height * .92f), emptySet(), ink)
    },
    GuidePage("Mark your numbers", "Tap a called number on your ticket to mark it, or let Auto daub do it.", 3.0f) { t, ink ->
        housieGuideCloth(); val k = parlourEase(t, .4f, .8f)
        housieMini(Rect(size.width * .08f, size.height * .3f, size.width * .92f, size.height * .75f), setOf(2) + if (k > 0f) setOf(12) else emptySet(), ink)
        drawChanceBall(Offset(size.width * .5f, size.height * .15f), size.height * .11f, housieBall(34), 34, ink)
    },
    GuidePage("Call out for prizes", "Any five marked wins Early five; a whole row wins a line; all fifteen is a full house. Tap Housie! to claim.", 3.4f) { t, ink ->
        housieGuideCloth(); val k = parlourEase(t, .3f, 1.5f); val marks = (0 until 9).filter { HousieSample[it] > 0 }.take((k * 5).toInt() + 1).toSet()
        housieMini(Rect(size.width * .08f, size.height * .3f, size.width * .92f, size.height * .75f), marks, ink)
        if (k >= 1f) clothWords("Top line!", Offset(size.width * .5f, size.height * .15f), size.width * .08f, HousieGold, ink)
    },
    GuidePage("Careful: no bogeys", "Call out without a prize and it costs your ticket price. Ticket money goes back out as prizes.", 3.0f) { t, ink ->
        housieGuideCloth(); val k = parlourHump(parlourEase(t, .3f, 1.3f))
        clothWords("Bogey!", Offset(size.width * .5f, size.height * .3f), size.width * (.1f + .02f * k), Color(0xFFFFB0A8), ink)
        clothWords("15% · 15% · 15% · 15% · 40%", Offset(size.width * .5f, size.height * .7f), size.width * .055f, Color.White, ink)
    }
)

/** A ticket with marks and a ball rolling over it. */
internal fun DrawScope.housieCover(ink: TextMeasurer) {
    val u = minOf(size.width, size.height)
    drawWinGlow(center, u * .5f, 1f, HousieGold)
    rotate(-8f, center) { housieMini(Rect(center.x - u * .42f, center.y - u * .1f, center.x + u * .42f, center.y + u * .2f), setOf(0, 4, 11, 13, 20), ink) }
    drawChanceBall(Offset(center.x + u * .18f, center.y - u * .22f), u * .14f, housieBall(88), 88, ink, .62f)
    drawChanceBall(Offset(center.x - u * .2f, center.y - u * .26f), u * .1f, housieBall(7), 7, ink, .4f)
}
