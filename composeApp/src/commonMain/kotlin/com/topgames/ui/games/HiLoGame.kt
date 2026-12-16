package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Redo
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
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
import com.topgames.core.games.HiLoPhase.*
import com.topgames.ui.*
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

@Composable
internal fun HiLoGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { HiLoTable(game, state, store, endless) }
}

private val Up = Color(0xFF26A065)
private val Down = Color(0xFFD9483B)
private val Brass = Color(0xFFFFD87A)

private fun times(m: Double) = "×" + ((m * 100).roundToInt() / 100.0).let { v -> val t = v.toString(); if ('.' !in t) "$t.00" else if (t.substringAfter('.').length == 1) t + "0" else t }
private fun percent(p: Double) = "${(p * 100).roundToInt()}%"

/** Places on the table: the open card in the middle, the pack at its right, the run's cards along the top, the ladder at the side. */
private class StreakPlan(val size: Size, d: Density, val wide: Boolean) {
    val cw: Int; val ch: Float; val mid: Offset; val pack: Offset; val reveal: Offset; val ladder: Rect; val trailY: Float; val small = .42f; private val edge: Float; val dp: Float
    init {
        with(d) {
            dp = 1.dp.toPx(); edge = 10.dp.toPx() + 8.dp.toPx(); val w = size.width; val h = size.height
            val ladderW = minOf(w * .26f, 104.dp.toPx())
            ladder = Rect(w - edge - ladderW, edge + 4.dp.toPx(), w - edge, h - edge - 4.dp.toPx())
            val room = ladder.left - edge
            cw = minOf(room * .36f, h * .40f / CARD_RATIO, 132.dp.toPx()).toInt().coerceAtLeast(24); ch = cw * CARD_RATIO
            trailY = edge + ch * small * .5f + 8.dp.toPx()
            mid = Offset(edge + room * .38f, (trailY + ch * small * .5f + h - edge) / 2 - 6.dp.toPx())
            pack = Offset(edge + room * .80f, mid.y - ch * .12f); reveal = Offset(mid.x + cw * .55f, mid.y + ch * .06f)
        }
    }
    fun corner(c: Offset, k: Float = 1f) = Offset((c.x - cw / 2f).roundToInt().toFloat(), (c.y - ch / 2f).roundToInt().toFloat())
    fun trailAt(i: Int, n: Int): Offset { val step = cw * small * .62f; val room = ladder.left - 18f; val x0 = minOf(room - cw * small * .5f - (n - 1) * step, mid.x + cw * .2f); return Offset(maxOf(cw * small * .5f + 24f, x0) + i * step, trailY) }
    fun places(s: HiLoState, wait: (Card) -> Float): List<Placed> = buildList {
        val left = HiLo.left(s).take(7); var z = 0
        left.reversed().forEachIndexed { i, c -> add(Placed(c, corner(pack) + packStep(left.size - 1 - i, cw, 1), false, z++, wait(c))) }
        val past = s.trail.filter { it != s.card && it != s.drawn }.takeLast(6)
        past.forEachIndexed { i, c -> add(Placed(c, corner(trailAt(i, past.size)), true, 100 + z++, wait(c), size = small)) }
        s.card?.let { add(Placed(it, corner(mid), true, 300, wait(it), -.06f, turnWait = .02f)) }
        if (s.phase == LOST) s.drawn?.let { add(Placed(it, corner(reveal), true, 400, wait(it), -.08f, turnWait = .02f, tilt = 7f)) }
    }
}

@Composable
private fun HiLoTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<HiLoState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.chips >= 0 && !it.goalMet }
    var now by remember(session) { mutableStateOf(saved ?: HiLo.new(level, endless, Random.nextLong())) }
    var view by remember(session) { mutableStateOf(now) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer(96); val motion = remember(session) { CardMotion() }; val sparks = remember(session) { Sparks() }
    var plan by remember(session) { mutableStateOf<StreakPlan?>(null) }; var tip by remember(session) { mutableStateOf(0) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    val calm = view === now && !finished; val goal = HiLo.goal(level)
    LaunchedEffect(motion) { motion.landed = { store.playCardSnap() } }

    fun go(next: HiLoState, follow: Long) { tip = 0; now = next; scope.launch { tablePause(follow); view = next } }
    fun start() { if (!calm || !HiLo.canStart(now)) return; val lent = now.loans; val next = HiLo.start(now); if (next.loans > lent) store.showToast("The house lends you ${HiLo.LOAN} more chips."); store.playChipClink(); store.playCardSlide(); motion.next = Flight(.05f); go(next, 450) }
    fun guess(way: Int) {
        if (!calm || !HiLo.canGuess(now, way)) return
        store.playCardSlide(); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); val next = HiLo.guess(now, way)
        motion.next = Flight(-.05f) { c -> if (c == now.card) .30f else 0f }; go(next, 560)
    }
    fun skip() { if (!calm || !HiLo.canSkip(now)) return; store.playCardSlide(); motion.next = Flight(.05f) { c -> if (c == now.card) .22f else 0f }; go(HiLo.skip(now), 420) }
    fun cash() { if (!calm || !HiLo.canCash(now)) return; store.playChipClink(); go(HiLo.cash(now), 80) }
    fun help() { if (!calm || now.phase != RUN) return; now = now.copy(hints = now.hints + 1); view = now; tip = HiLo.advice(now); store.playTap(); scope.launch { tablePause(2600); tip = 0 } }

    // What a guess brought: a lit rung and a clink, or the pot going back to the house.
    LaunchedEffect(session, view.runs, view.streak, view.phase) {
        val s = view; val p = plan ?: return@LaunchedEffect
        when {
            s.phase == LOST -> { store.playEffect(FoleyEffect.WOOD_THUD); sparks.say("Not this time", p.reveal - Offset(0f, p.ch * .7f), Color.White) }
            s.phase == RUN && s.streak > 0 -> { store.playClip("marimba_win_note.wav", (s.streak * 2).coerceAtMost(14), .38f); sparks.burst(rung(p, s.streak - 1, s.endless, goal, s.streak).center, Brass, p.cw * .45f, 10, .9f) }
            s.phase == CASHED -> {
                store.playChipClink(); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                if (s.goalMet) { cheer = "$goal in a row!"; store.playEffect(FoleyEffect.SUGAR_WIN); repeat(3) { i -> sparks.burst(p.mid + Offset((i - 1) * p.cw * .7f, 0f), listOf(Brass, Up, Color(0xFFFF8FB0))[i], p.cw * .6f, 16, 1.2f) } }
                else { sparks.say("+${grouped(s.pot)}", p.mid - Offset(0f, p.ch * .7f), Brass, true); store.playClip("marimba_win_note.wav", 9, .4f) }
                if (endless) { store.updateVaultBestScore(game, s.bestStreak) }
                if (HiLo.reached(s)) { tablePause(1500); cheer = null; finished = true; store.recordVaultWin(game, s.chips, "$goal right in a row!", HiLo.stars(s)) }
            }
        }
    }

    val p0 = if (view.phase == RUN) HiLo.chance(now, 1) else 0.0; val p1 = if (view.phase == RUN) HiLo.chance(now, -1) else 0.0
    CardRoom(
        top = { m, wide -> SlimGoal(m, if (endless) "Endless · best streak ${now.bestStreak}" else "Level $level · $goal right in a row", if (endless) null else (view.streak.toFloat() / goal).coerceIn(0f, 1f), listOf("chips" to grouped(view.chips), "pot" to grouped(if (view.phase == RUN) view.pot else 0)), wide) },
        tools = { m, wide ->
            Column(m, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (now.phase == RUN) {
                    val hi: @Composable (Modifier) -> Unit = { GuessTile(it, Icons.Rounded.KeyboardArrowUp, "Higher", p0, HiLo.pays(now, 1), Up, calm && HiLo.canGuess(now, 1), tip == 1, tip == -1, wide) { guess(1) } }
                    val lo: @Composable (Modifier) -> Unit = { GuessTile(it, Icons.Rounded.KeyboardArrowDown, "Lower", p1, HiLo.pays(now, -1), Down, calm && HiLo.canGuess(now, -1), tip == -1, tip == 1, wide) { guess(-1) } }
                    if (wide) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { hi(Modifier.fillMaxWidth()); lo(Modifier.fillMaxWidth()) } else ToolGrid(Modifier.fillMaxWidth(), false, hi, lo)
                } else Surface(shape = RoundedCornerShape(22.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 6.dp) {
                    val tray: @Composable (Modifier) -> Unit = { t -> ChipTray(HiLo.Stakes, now.stake, { it <= maxOf(now.chips, HiLo.Stakes[0]) }, ink, t, if (wide) 44.dp else 50.dp) { c -> if (calm) { store.playChipClink(); now = HiLo.stake(now, c); view = now } } }
                    if (wide) Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { tray(Modifier.fillMaxWidth()); LookButton("Start a run", Modifier.fillMaxWidth(), height = 48.dp) { start() } }
                    else Row(Modifier.height(64.dp).padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) { tray(Modifier.weight(1f)); LookButton("Start", Modifier.width(110.dp), height = 48.dp) { start() } }
                }
                val skip: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.Redo, "Skip", left = if (now.phase == RUN) HiLo.SKIPS - now.skips else null, ready = calm && HiLo.canSkip(now)) { skip() } }
                val bank: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.Savings, if (HiLo.canCash(now)) "Take ${grouped(now.pot)}" else "Take chips", active = HiLo.canCash(now), ready = calm && HiLo.canCash(now)) { cash() } }
                val bulb: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.Lightbulb, "Hint", active = tip != 0, ready = calm && now.phase == RUN) { help() } }
                val mode: @Composable (Modifier) -> Unit = { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, calm && now.phase != RUN) }
                ToolGrid(Modifier.fillMaxWidth(), wide, skip, bank, bulb, mode)
            }
        }
    ) { wide ->
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val area = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat()); val density = LocalDensity.current; val here = remember(area, density, wide) { StreakPlan(area, density, wide) }
            val art = rememberCardArt(here.cw, CardPrint.CLASSIC, CardBack.FERN); val shown = remember(motion) { arrayOfNulls<Any>(2) }; val focus = remember { FocusRequester() }
            SideEffect {
                plan = here
                if (shown[0] !== now || shown[1] !== here) {
                    val f = motion.next ?: Flight(.05f); motion.next = null; val places = here.places(now, f.wait)
                    motion.settle(places, here.cw.toFloat(), jump = shown[0] == null || shown[1] !== here); shown[0] = now; shown[1] = here
                }
            }
            LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
            val glow = if (view.phase == RUN && calm) rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Restart)) else null
            Felt(FeltLook.LAGOON, Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().semantics { contentDescription = streakWords(view) }.focusRequester(focus).onKeyEvent { e -> if (e.type != KeyEventType.KeyDown) false else when (e.key) { Key.DirectionUp, Key.H -> { guess(1); true }; Key.DirectionDown, Key.L -> { guess(-1); true }; Key.S -> { skip(); true }; Key.C -> { cash(); true }; Key.Enter, Key.Spacebar -> { if (now.phase == RUN) cash() else start(); true }; else -> false } }.focusable()) {
                Canvas(Modifier.fillMaxSize()) {
                    streakCloth(here, ink)
                    ladder(here, view, goal, glow?.value ?: 0f, ink)
                    if (view.phase == LOST) drawRoundRect(Down.copy(alpha = .22f), here.corner(here.reveal) - Offset(6f, 6f), Size(here.cw + 12f, here.ch + 12f), CornerRadius(here.cw * .12f))
                }
                CardLayer(motion, art, Modifier.fillMaxSize()) { c, at -> if (c == view.card && view.phase == RUN && glow != null) drawCardGlow(art, at, .25f + .2f * sin(glow.value * 2 * PI.toFloat()), Color(0xFFFFF4C8)) }
                // The pot under the open card, and how many cards are left over the pack.
                if (view.phase == RUN || view.phase == CASHED) TablePill(Offset(here.mid.x, here.mid.y + here.ch / 2 + 18.dp.value * density.density), if (view.phase == CASHED) "Took ${grouped(view.pot)}" else "Pot ${grouped(view.pot)}", density, if (view.phase == CASHED) Up else null, big = true)
                if (view.phase == LOST) TablePill(Offset(here.mid.x, here.mid.y + here.ch / 2 + 18.dp.value * density.density), "Lost ${grouped(view.stake)}", density, Down)
                TablePill(Offset(here.pack.x, here.pack.y - here.ch / 2 - 14.dp.value * density.density), "${HiLo.left(now).size} left", density)
                if (view.phase != RUN && view.phase != LOST && view.phase != CASHED || view.card == null) Box(Modifier.align(Alignment.Center).offset(x = -(area.width - here.ladder.left).let { with(density) { it.toDp() } } / 2)) { Hello(view.chips <= 0) }
            }
            SparkLayer(sparks, Modifier.fillMaxSize()); Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
        }
    }
}

@Composable
private fun Hello(broke: Boolean) = Surface(shape = RoundedCornerShape(18.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 6.dp) {
    Text(if (broke) "Out of chips? Start, and the house lends you more." else "Choose your stake and start a run", Modifier.widthIn(max = 220.dp).padding(horizontal = 14.dp, vertical = 9.dp), fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.Bold)
}

@Composable
private fun GuessTile(modifier: Modifier, icon: ImageVector, label: String, chance: Double, pays: Double, colour: Color, ready: Boolean, tip: Boolean, other: Boolean, low: Boolean, onClick: () -> Unit) {
    val touch = remember { MutableInteractionSource() }; val k by animateFloatAsState(if (tip) 1.05f else 1f, spring(dampingRatio = .4f, stiffness = 300f)); val on by animateFloatAsState(if (!ready) 0f else if (other) .35f else 1f, tween(160))
    Surface(onClick = onClick, enabled = ready, interactionSource = touch, modifier = modifier.height(if (low) 62.dp else 72.dp).graphicsLayer { scaleX = k; scaleY = k }.pressSink(touch), shape = RoundedCornerShape(22.dp), color = lerp(Look.CreamDeep, colour, on), contentColor = lerp(Look.InkSoft, Color.White, on), shadowElevation = if (ready) 6.dp else 1.dp, border = if (tip) BorderStroke(4.dp, Color(0xFFFFD45E)) else null) {
        Row(Modifier.fillMaxSize().padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            Icon(icon, null, Modifier.size(34.dp))
            Column(Modifier.padding(start = 4.dp)) {
                Text(label, fontSize = 17.sp, lineHeight = 20.sp, fontWeight = FontWeight.Black, maxLines = 1)
                Text(if (pays > 1.0) "${percent(chance)} · ${times(pays)}" else "Can't win", fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }
    }
}

/** The rung for right guess number [i] (0 is the first). Levels show up to the goal; endless always a few above the streak. */
private fun rung(p: StreakPlan, i: Int, endless: Boolean, goal: Int, streak: Int): Rect {
    val n = if (endless) maxOf(streak + 3, 6).coerceAtMost(streak + 3) else goal; val first = if (endless) maxOf(0, streak + 3 - 8) else maxOf(0, n - 10)
    val rows = minOf(n - first, 10); val gap = 4 * p.dp; val h = ((p.ladder.height - 30 * p.dp - gap * (rows - 1)) / rows).coerceAtMost(44 * p.dp)
    val r = i - first; val y = p.ladder.bottom - (r + 1) * h - r * gap
    return Rect(p.ladder.left + 6f, y, p.ladder.right - 6f, y + h)
}

/** The streak ladder: rungs from the bottom up, gold where reached, with what the pot was multiplied by. */
private fun DrawScope.ladder(p: StreakPlan, s: HiLoState, goal: Int, t: Float, ink: TextMeasurer) {
    val l = p.ladder; val endless = s.endless
    drawRoundRect(Color.Black.copy(alpha = .22f), l.topLeft + Offset(2f, 4f), l.size, CornerRadius(14.dp.toPx()))
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF6B4A2E), Color(0xFF3E2716)), l.top, l.bottom), l.topLeft, l.size, CornerRadius(14.dp.toPx()))
    drawRoundRect(Brass.copy(alpha = .55f), l.topLeft, l.size, CornerRadius(14.dp.toPx()), style = Stroke(1.5.dp.toPx()))
    clothWords(if (endless) "Streak" else "Goal", Offset(l.center.x, l.top + 14.dp.toPx()), 13.dp.toPx(), Brass, ink)
    val n = if (endless) s.streak + 3 else goal; val first = if (endless) maxOf(0, s.streak + 3 - 8) else maxOf(0, n - 10)
    for (i in first until n) {
        val r = rung(p, i, endless, goal, s.streak).let { Rect(it.left, it.top + 6.dp.toPx(), it.right, it.bottom + 6.dp.toPx() - 4.dp.toPx()) }
        val done = i < s.streak && s.phase != LOST || i < s.streak && s.phase == LOST; val next = i == s.streak && s.phase == RUN; val top = !endless && i == goal - 1
        val fill = when { done -> Brush.verticalGradient(listOf(Color(0xFFFFE9A8), Color(0xFFE5A93A)), r.top, r.bottom); next -> Brush.verticalGradient(listOf(Color(0xFF3FBFA8), Color(0xFF1C7F70)), r.top, r.bottom); else -> Brush.verticalGradient(listOf(Color(0xFF55402C), Color(0xFF3A2A1C)), r.top, r.bottom) }
        drawRoundRect(Color.Black.copy(alpha = .25f), r.topLeft + Offset(0f, 2f), r.size, CornerRadius(r.height * .3f)); drawRoundRect(fill, r.topLeft, r.size, CornerRadius(r.height * .3f))
        if (next) drawRoundRect(Color.White.copy(alpha = .35f + .35f * sin(t * 2 * PI.toFloat())), r.topLeft, r.size, CornerRadius(r.height * .3f), style = Stroke(2.dp.toPx()))
        if (top) drawRoundRect(Brass, r.topLeft, r.size, CornerRadius(r.height * .3f), style = Stroke(2.dp.toPx()))
        val cap = (r.height * .46f).coerceAtMost(15.dp.toPx()); val ink1 = if (done) Color(0xFF4A2A10) else Color.White.copy(alpha = if (next) 1f else .7f)
        sideWords("${i + 1}", Offset(r.left + 8.dp.toPx(), r.center.y), cap, ink1, ink, weight = FontWeight.Black)
        if (done && i < s.ladder.size) sideWords(times(s.ladder[i]).removePrefix("×").let { "×" + it.take(5) }, Offset(r.right - 7.dp.toPx(), r.center.y), cap * .92f, ink1, ink, right = true)
        else if (top) flag(Offset(r.right - r.height * .55f, r.center.y), r.height * .5f)
    }
}

private fun DrawScope.flag(c: Offset, s: Float) {
    drawLine(Color(0xFFEDE3CC), c + Offset(-s * .4f, s * .7f), c + Offset(-s * .4f, -s * .7f), s * .14f)
    drawPath(Path().apply { moveTo(c.x - s * .35f, c.y - s * .7f); lineTo(c.x + s * .6f, c.y - s * .4f); lineTo(c.x - s * .35f, c.y - s * .05f); close() }, Color(0xFFE5484D))
}

/** Words in the cloth and the ring round the open card. */
private fun DrawScope.streakCloth(p: StreakPlan, ink: TextMeasurer) {
    val gold = Color(0xFFFFE7A8).copy(alpha = .55f); val r = p.cw * .9f
    drawCircle(Color.Black.copy(alpha = .10f), r * 1.05f, p.mid); drawCircle(gold, r * 1.05f, p.mid, style = Stroke(1.5.dp.toPx()))
    clothWords("Equal ranks lose", Offset(p.mid.x, p.mid.y - p.ch * .5f - 26.dp.toPx()).let { if (it.y < p.trailY + p.ch * p.small * .5f + 8.dp.toPx()) Offset(it.x, -100f) else it }, 12.dp.toPx(), gold, ink, FontWeight.Bold)
}

private fun streakWords(s: HiLoState) = buildString {
    append("Higher or lower. ${s.chips} chips. ")
    if (s.card != null) append("The open card is the ${s.card.words}. ")
    if (s.phase == RUN) append("Streak ${s.streak}, pot ${s.pot}. ") else if (s.phase == LOST) append("The ${s.drawn?.words} came: lost. ")
}

// ==================== HOW TO PLAY ====================

private fun ease(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
private fun hump(k: Float) = sin(k * PI.toFloat())
private fun DrawScope.fern(w: Float, ink: TextMeasurer) = artFor(w, ink, CardPrint.CLASSIC, CardBack.FERN)
private fun DrawScope.chip(c: Offset, text: String, s: Float, colour: Color, ink: TextMeasurer) { val m = ink.measure(text, androidx.compose.ui.text.TextStyle(Color.White, fontSize = (s / density).sp / fontScale, fontWeight = FontWeight.Black)); val w = m.size.width + s * 1.2f; val h = m.size.height + s * .3f; drawRoundRect(colour, c - Offset(w / 2, h / 2), Size(w, h), CornerRadius(h / 2)); clothWords(text, c, s, Color.White, ink) }

internal val HiLoGuide = listOf(
    GuidePage("Higher or lower?", "Guess whether the next card is higher or lower. The ace is highest; equal ranks lose.", 3.6f) { t, ink ->
        val a = fern(size.width * .24f, ink); val c = Offset(size.width * .22f, size.height * .2f); drawCard(a, Cards.of("6D"), c); val k = ease(t, 1.2f, 1.7f)
        drawCard(a, Cards.of("JS"), Offset(size.width * .62f, size.height * .2f) + (c - Offset(size.width * .62f, size.height * .2f)) * 0f, k, hump(k) * .6f)
        chip(Offset(size.width * .5f, size.height * .86f), if (t < 1.7f) "Higher?" else "Right!", size.width * .06f, if (t < 1.7f) Color(0xFF4A2A63) else Up, ink)
    },
    GuidePage("The odds are shown", "Each guess shows its chance and what it pays. The less likely, the more it pays.", 3.2f) { t, ink ->
        val a = fern(size.width * .22f, ink); drawCard(a, Cards.of("4C"), Offset(size.width * .39f, size.height * .06f))
        val pulse = .5f + .5f * sin(t * 4f)
        chip(Offset(size.width * .5f, size.height * .70f), "Higher 78% · ×1.24", size.width * .045f, lerp(Up, Color(0xFF1C7A4C), pulse * .3f), ink); chip(Offset(size.width * .5f, size.height * .86f), "Lower 16% · ×6.06", size.width * .045f, Down, ink)
    },
    GuidePage("Climb the streak", "Every right guess climbs a rung and grows the pot. Reach the goal to win the level.", 3.6f) { t, ink ->
        val n = 5; val got = (t / .6f).toInt().coerceAtMost(n)
        for (i in 0 until n) { val r = Rect(size.width * .30f, size.height * (.80f - i * .155f), size.width * .70f, size.height * (.80f - i * .155f) + size.height * .12f); drawRoundRect(if (i < got) Brush.verticalGradient(listOf(Color(0xFFFFE9A8), Color(0xFFE5A93A)), r.top, r.bottom) else Brush.verticalGradient(listOf(Color(0xFF55402C), Color(0xFF3A2A1C)), r.top, r.bottom), r.topLeft, r.size, CornerRadius(r.height * .3f)); sideWords("${i + 1}", Offset(r.left + r.height * .4f, r.center.y), r.height * .5f, if (i < got) Color(0xFF4A2A10) else Color.White, ink, weight = FontWeight.Black); if (i == n - 1) flag(Offset(r.right - r.height * .5f, r.center.y), r.height * .5f) }
    },
    GuidePage("Take your chips", "Take the pot whenever you like. A wrong guess loses this run's stake.", 3.2f) { t, ink ->
        val k = ease(t, .8f, 1.6f); val at = Offset(size.width * .5f, size.height * .3f); val to = Offset(size.width * .5f, size.height * .85f)
        for (i in 0..3) drawChip(at + (to - at) * ease(t, .8f + i * .1f, 1.6f + i * .1f) - Offset((i - 1.5f) * size.width * .15f, 0f), size.width * .06f, listOf(100, 25, 25, 5)[i], ink)
        chip(Offset(size.width * .5f, size.height * .12f), if (k < 1f) "Pot 155" else "+155", size.width * .06f, if (k < 1f) Color(0xFF4A2A63) else Up, ink)
    }
)

/** An open six with a card turning over above it and green and red arrows. */
internal fun DrawScope.hiLoCover(ink: TextMeasurer) {
    val u = minOf(size.width, size.height); val a = fern(u * .36f, ink); val c = Offset(center.x, center.y)
    drawCard(a, Cards.of("7H"), Offset(c.x - a.w * .95f, c.y - a.h / 2), 1f, .2f, -8f); drawCard(a, Cards.of("QS"), Offset(c.x - a.w * .05f, c.y - a.h / 2 - u * .04f), .62f, .6f, 7f)
    val s = u * .085f
    for ((dy, col) in listOf(-1f to Up, 1f to Down)) { val tip = Offset(c.x + a.w * 1.18f, c.y + dy * u * .17f); drawCircle(Color.Black.copy(alpha = .25f), s * 1.25f, tip + Offset(0f, s * .15f)); drawCircle(col, s * 1.2f, tip); drawPath(Path().apply { moveTo(tip.x, tip.y + dy * s * .6f); lineTo(tip.x - s * .6f, tip.y - dy * s * .3f); lineTo(tip.x + s * .6f, tip.y - dy * s * .3f); close() }, Color.White) }
}
