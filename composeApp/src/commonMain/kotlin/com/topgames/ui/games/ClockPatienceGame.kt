package com.topgames.ui.games

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.FoleyEffect
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.currentEpochDay
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

@Composable
internal fun ClockPatienceGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { ClockPatienceTable(game, state, store, endless) }
}

/** The clock face: the twelve hours on a ring, each card standing with its top to the rim, and the kings in the middle. */
private class ClockPatiencePlan(size: Size, d: Density) {
    val cw: Int; val ch: Float; val c: Offset; val ring: Float; val rim: Float; val fan: Float
    init {
        with(d) {
            val edge = (10.dp + 6.dp).toPx(); val r = (minOf(size.width, size.height) / 2 - edge).coerceAtLeast(40f)
            cw = (r / 4.5f).toInt().coerceIn(14, 96.dp.toPx().toInt()); ch = cw * CARD_RATIO; c = Offset(size.width / 2, size.height / 2)
            ring = cw * 2.45f; fan = ch * .14f; rim = ring + ch * .5f + fan * 3 + cw * .75f
        }
    }
    fun angle(p: Int) = ((p + 1) * 30f - 90f) * PI.toFloat() / 180f
    fun tilt(p: Int) = if (p == ClockPatience.KINGS) 0f else (p + 1) * 30f
    /** The middle of pile [p]. */
    fun spot(p: Int) = if (p == ClockPatience.KINGS) c else c + Offset(cos(angle(p)), sin(angle(p))) * ring
    private fun corner(m: Offset) = Offset((m.x - cw / 2f).roundToInt().toFloat(), (m.y - ch / 2f).roundToInt().toFloat())
    /** Where face-up card [i] under pile [p] shows: fanned out towards the rim (the kings fan downwards). */
    fun under(p: Int, i: Int): Offset = if (p == ClockPatience.KINGS) corner(c) + Offset(0f, fan * (i + 1)) else corner(spot(p)) + Offset(cos(angle(p)), sin(angle(p))) * (fan * (i + 1))
    fun near(at: Offset): Int? = (0..12).minByOrNull { (spot(it) - at).getDistance() }?.takeIf { (spot(it) - at).getDistance() < cw * 1.05f }

    fun places(s: ClockPatienceState, wait: (Card) -> Float, bend: Float): List<Placed> = buildList {
        for (p in 0..12) {
            s.placed[p].forEachIndexed { i, card -> add(Placed(card, under(p, i), true, 10 + (3 - i), wait(card), bend, tilt = tilt(p))) }
            s.piles[p].forEachIndexed { i, card -> add(Placed(card, corner(spot(p)) - Offset(0f, i * cw * .025f), false, 30 + i, wait(card), bend, tilt = tilt(p))) }
        }
        s.hand?.let { h -> add(Placed(h, corner(spot(s.from)) - Offset(0f, ch * .10f + 5 * cw * .025f), true, 200, wait(h), bend, tilt = tilt(s.from), size = 1.12f)) }
    }
}

@Composable
private fun ClockPatienceTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<ClockPatienceState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.piles.size == 13 && it.placed.size == 13 && it.piles.sumOf { p -> p.size } + it.up + (if (it.hand != null) 1 else 0) == 52 }
    var now by remember(session) { mutableStateOf(saved ?: ClockPatience.new(level, endless, if (state.dailyModeActive) currentEpochDay().toInt() else if (endless) Random.nextInt(1, 1_000_000) else level)) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer()
    val motion = remember(session) { CardMotion() }; val sparks = remember(session) { Sparks() }
    var auto by remember(session) { mutableStateOf(false) }; var hint by remember(session) { mutableStateOf(false) }; var gathered by remember(session) { mutableStateOf(false) }
    var cheer by remember(session) { mutableStateOf<String?>(null) }; var asked by remember(session) { mutableStateOf("") }
    var plan by remember(session) { mutableStateOf<ClockPatiencePlan?>(null) }; var table by remember(session) { mutableStateOf(Size.Zero) }
    val over = ClockPatience.over(now); val busy = gathered || finished || over
    LaunchedEffect(motion) { motion.landed = { store.playCardSnap() } }

    fun place() {
        val c = now.hand ?: return; if (gathered || finished) return
        val p = plan; val to = ClockPatience.home(c); val before = now; now = ClockPatience.place(now); hint = false
        motion.next = Flight(.10f) { k -> if (k == c) 0f else .28f }
        store.playCardSlide(); store.playClip("wheel_tick.wav", (to % 6), .22f)
        if (to == ClockPatience.KINGS) { store.playClip("chime_metal_${now.kings * 2 - 1}.wav", 0, .5f); haptic.performHapticFeedback(HapticFeedbackType.LongPress); if (p != null) sparks.say(if (now.kings == 4) "Fourth king" else "King ${now.kings}", p.c - Offset(0f, p.ch * .9f), Color(0xFFFFE2A0)) }
        else haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        if (p != null && before.placed[to].size == 3) { sparks.burst(p.spot(to), Color(0xFFFFE2A0), p.cw * .7f, 9, .9f); store.playClip("marimba_win_note.wav", (to + 2).coerceAtMost(14), .24f) }
    }
    fun refuse(p: Int) { val c = now.hand ?: return; motion.shake(listOf(c)); store.playTap(); now = now.copy(misses = now.misses + 1); store.showToast("The ${Cards.rankWord(c.rank)} goes to ${ClockPatience.hourWords(ClockPatience.home(c))}") }
    fun deal(next: ClockPatienceState) { auto = false; hint = false; scope.launch { gathered = true; store.playCardRiffle(); tablePause(560); now = next; motion.next = clockPatienceDealing(next); gathered = false; launch { repeat(10) { tablePause(if (it == 0) 60 else 95); store.playCardSlide() } } } }
    fun sure(what: String, words: String, act: () -> Unit) { if (now.up == 0 || asked == what || over) act() else { asked = what; store.showToast(words); scope.launch { tablePause(3200); if (asked == what) asked = "" } } }

    // Playing by itself, a calm card every half second.
    LaunchedEffect(auto, now) { if (auto && now.hand != null && !gathered && !finished) { tablePause(if (now.up == 0) 900 else 520); if (auto) place() } }
    LaunchedEffect(session, over) {
        if (!over) return@LaunchedEffect
        auto = false; tablePause(700); val p = plan; val full = ClockPatience.full(now)
        if (full) {
            store.playEffect(FoleyEffect.SUGAR_WIN); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            if (p != null) for (h in 0..11) { sparks.burst(p.spot(h), Color(0xFFFFE2A0), p.cw * .8f, 8, 1f); store.playClip("chime_metal_${h % 8 + 1}.wav", 0, .35f); tablePause(90) }
            cheer = "The whole clock!"
        } else { store.playClip("glass_clink_chime.wav", 0, .4f); cheer = "${now.up} cards turned" }
        tablePause(1800); cheer = null
        if (endless) {
            val total = now.total + ClockPatience.points(now); val clocks = now.clocks + if (full) 1 else 0; store.updateVaultBestScore(game, total)
            deal(ClockPatience.new(level, true, Random.nextInt(1, 1_000_000), clocks, now.games + 1, total))
        } else { finished = true; if (now.up >= now.goal) store.recordVaultWin(game, ClockPatience.points(now), if (full) "The whole clock!" else "${now.up} of 52 turned", ClockPatience.stars(now)) else store.recordVaultLoss(game, "${now.up} of ${now.goal}", "The fourth king came early. The next deal may run all the way round") }
    }

    CardRoom(
        top = { m, wide -> SlimGoal(m, if (endless) "Endless · clock ${now.games + 1}" else "Level $level · turn ${now.goal} cards", now.up / 52f, if (endless) listOf("turned" to "${now.up}/52", "kings" to "${now.kings}/4", "full clocks" to "${now.clocks}") else listOf("turned" to "${now.up}/52", "kings" to "${now.kings}/4", "goal" to "${now.goal}"), wide) },
        tools = { m, wide ->
            val play: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.PlayArrow, if (auto) "Stop" else "Auto", active = auto, ready = !busy) { auto = !auto; store.playTap() } }
            val light: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.Lightbulb, "Hint", active = hint, ready = !busy) { hint = !hint; store.playTap() } }
            val swap: @Composable (Modifier) -> Unit = { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !gathered) }
            if (endless) ToolGrid(m, wide, play, light, { ToolTile(it, Icons.Rounded.Shuffle, "New deal", active = asked == "new", ready = !gathered && !finished) { sure("new", "Tap again for a new deal") { deal(ClockPatience.new(level, true, Random.nextInt(1, 1_000_000), now.clocks, now.games, now.total)) } } }, swap)
            else ToolGrid(m, wide, play, light, { ToolTile(it, Icons.Rounded.Replay, "Redeal", active = asked == "again", ready = !gathered && !finished && now.up > 0) { sure("again", "Tap again to deal this clock again") { deal(ClockPatience.new(level, false, now.deal)) } } }, swap)
        }
    ) { _ ->
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val area = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat()); val density = LocalDensity.current; val here = remember(area, density) { ClockPatiencePlan(area, density) }
            val art = rememberCardArt(here.cw, CardPrint.BIG, CardBack.PETALS); val large = rememberCardArt((here.cw * 1.12f).roundToInt(), CardPrint.BIG, CardBack.PETALS)
            val shown = remember(motion) { arrayOfNulls<Any>(3) }; val focus = remember { FocusRequester() }
            SideEffect {
                plan = here; table = area
                if (shown[0] !== now || shown[1] !== here || shown[2] != gathered) {
                    val f = motion.next ?: Flight(); motion.next = null; val w = here.cw.toFloat()
                    if (gathered) motion.settle(Cards.deck().mapIndexed { i, c -> Placed(c, here.c - Offset(here.cw / 2f, here.ch / 2f), false, i, (i % 13) * .015f) }, w)
                    else if (shown[0] == null && saved == null) {
                        val d = clockPatienceDealing(now); for (c in now.piles.flatten() + listOfNotNull(now.hand)) motion.put(c, here.c - Offset(here.cw / 2f, here.ch / 2f), false, 0)
                        motion.settle(here.places(now, d.wait, d.bend), w); scope.launch { store.playCardRiffle(); repeat(12) { tablePause(85); store.playCardSlide() } }
                    } else motion.settle(here.places(now, f.wait, f.bend), w, jump = shown[0] == null || shown[1] !== here)
                    shown[0] = now; shown[1] = here; shown[2] = gathered
                }
            }
            LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
            val target = now.hand?.let { ClockPatience.home(it) }
            // The hour hand swings round to the hour the card was just turned from (never to where it must go); the minute hand counts the cards turned.
            val wound = remember { floatArrayOf(0f) }
            val playing = now.from
            val hourTo = remember(playing) { if (playing == ClockPatience.KINGS) wound[0] else { var d = ((playing + 1) * 30f - wound[0]) % 360f; if (d > 180f) d -= 360f; if (d < -180f) d += 360f; wound[0] += d; wound[0] } }
            val hourAngle by animateFloatAsState(hourTo, spring(dampingRatio = .55f, stiffness = 90f)); val minuteAngle by animateFloatAsState(now.up * 360f / 52f, tween(500))
            ClockPatienceFace(here, ink, hourAngle, minuteAngle, now)
            val glow = if (hint && target != null) rememberInfiniteTransition().animateFloat(.35f, 1f, infiniteRepeatable(tween(520, easing = LinearEasing), RepeatMode.Reverse)) else null
            val off by rememberUpdatedState(busy || auto)
            Box(
                Modifier.fillMaxSize().semantics { contentDescription = clockPatienceWords(now) }.focusRequester(focus)
                    .onKeyEvent { e -> if (e.type != KeyEventType.KeyDown) false else when (e.key) { Key.Spacebar, Key.Enter -> { if (!busy && !auto) place(); true }; Key.A -> { auto = !auto; true }; else -> false } }.focusable()
                    .pointerInput(here) {
                        awaitEachGesture {
                            val down = awaitFirstDown(); if (off) return@awaitEachGesture; down.consume(); val at = down.position; val c = now.hand ?: return@awaitEachGesture
                            val home = motion.at(c) ?: at; var moved = false; val grab = (here.spot(now.from) - at).getDistance() < here.cw * 1.1f
                            if (grab) motion.grab(listOf(c))
                            while (true) {
                                val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break; ch.consume()
                                if (!moved && (ch.position - at).getDistance() > 8.dp.toPx()) moved = true
                                if (moved && grab) motion.follow(listOf(c), home + (ch.position - at), Offset.Zero)
                                if (ch.changedToUp() || !ch.pressed) { if (grab) motion.release(listOf(c)); val end = ch.position
                                    // A tap anywhere (or on the card) sends it home; a drag or a tap on an hour must find the right one.
                                    val p = if (moved) here.near(if (grab) home + (end - at) + Offset(here.cw / 2f, here.ch / 2f) else end) else here.near(at)?.takeIf { it != now.from }
                                    if (p == null || p == ClockPatience.home(c)) { if (moved && p == null) store.playCardSlide() else place() } else refuse(p)
                                    break }
                            }
                        }
                    }
            ) {
                Canvas(Modifier.fillMaxSize()) { val g = glow?.value; if (g != null && target != null) { val m = here.spot(target); drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFFFE27A).copy(alpha = .55f * g), Color.Transparent), m, here.ch * .9f), here.ch * .9f, m) } }
                CardLayer(motion, art, Modifier.fillMaxSize(), big = large) { c, at -> if (c == now.hand && !busy) drawCircle(SafeBrush.radialGradient(listOf(Color.White.copy(alpha = .40f), Color.Transparent), at + Offset(large.w / 2f, large.h / 2f), large.h * .75f), large.h * .75f, at + Offset(large.w / 2f, large.h / 2f)) }
            }
            SparkLayer(sparks, Modifier.fillMaxSize())
            Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
        }
    }
}

/** Round the clock, one card to each hour then the middle, four times. */
private fun clockPatienceDealing(s: ClockPatienceState): Flight {
    val order = HashMap<Card, Int>(); for (p in 0..12) s.piles[p].forEachIndexed { r, c -> order[c] = r * 13 + p }; s.hand?.let { order[it] = 51 }
    return Flight(.12f) { c -> order[c]?.let { it * .016f } ?: 0f }
}

private fun clockPatienceWords(s: ClockPatienceState) = buildString {
    append("Clock Patience. ${s.up} of 52 cards turned, ${s.kings} of 4 kings out. ")
    s.hand?.let { append("In hand: ${it.words}; it goes to ${ClockPatience.hourWords(ClockPatience.home(it))}. Tap to place it.") } ?: append("The clock has stopped.")
}

// ==================== THE CLOCK FACE ====================

private val ClockPatienceNumerals = listOf("I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X", "XI", "XII")

/** Enamel in a walnut case: a gilt chapter ring with Roman hours and minute marks, a brass boss in the middle, and two hands that move with play. */
@Composable
private fun ClockPatienceFace(p: ClockPatiencePlan, ink: TextMeasurer, hour: Float, minute: Float, s: ClockPatienceState) {
    val dark = Look.dark
    // Light catching the gilt: a soft gleam that goes once round the rim every twenty seconds.
    val gleam = rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(20_000, easing = LinearEasing)))
    Felt(FeltLook.ENAMEL, Modifier.fillMaxSize(), rim = BaizeRim)
    Spacer(Modifier.fillMaxSize().drawWithCache {
        val gold = Color(0xFFFFE2A0); val deep = Color(0xFF8A6420); val line = 1.2.dp.toPx(); val r = p.rim
        val style = TextStyle(color = gold.copy(alpha = if (dark) .75f else .9f), fontSize = (p.cw * .26f / density).sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif)
        val nums = ClockPatienceNumerals.map { ink.measure(it, style) }
        onDrawBehind {
            val c = p.c
            // The dial: a soft darker disc with a gilt rim and an inner ring.
            drawCircle(SafeBrush.radialGradient(listOf(Color.White.copy(alpha = if (dark) .05f else .10f), Color.Black.copy(alpha = .10f), Color.Black.copy(alpha = .28f)), c, r * 1.05f), r * 1.04f, c)
            drawCircle(Brush.sweepGradient(listOf(gold, deep, gold, deep, gold), c), r * 1.04f, c, style = Stroke(line * 3.2f))
            drawCircle(gold.copy(alpha = .55f), r * .985f, c, style = Stroke(line))
            for (k in 0 until 8) { val sweep = 36f - k * 4f
                drawArc(Color(0xFFFFF8E0).copy(alpha = (if (dark) .07f else .10f)), gleam.value * 360f - sweep / 2, sweep, false, c - Offset(r * 1.04f, r * 1.04f), Size(r * 2.08f, r * 2.08f), style = Stroke(line * 3.2f)) }
            // Minute marks, longer on the hours.
            for (k in 0 until 60) { val a = k * 6f * PI.toFloat() / 180f - PI.toFloat() / 2; val long = k % 5 == 0; val o = Offset(cos(a), sin(a))
                drawLine(gold.copy(alpha = if (long) .85f else .45f), c + o * (r * .955f), c + o * (r * (if (long) .905f else .935f)), if (long) line * 1.8f else line * .8f, StrokeCap.Round) }
            // Roman hours, between the marks and the cards.
            for (h in 0 until 12) { val a = p.angle(h); val at = c + Offset(cos(a), sin(a)) * (r * .862f); val t = nums[h]; drawText(t, topLeft = at - Offset(t.size.width / 2f, t.size.height / 2f)) }
            // A ring for the cards to sit on, and the brass boss under the kings.
            drawCircle(gold.copy(alpha = .16f), p.ring, c, style = Stroke(p.cw * .9f)); drawCircle(gold.copy(alpha = .30f), p.ring, c, style = Stroke(line * .8f))
            drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFFFE9B0), Color(0xFFC08A30), Color(0xFF6A4410)), c - Offset(p.cw * .2f, p.cw * .2f), p.ch * .9f), p.ch * .78f, c)
            drawCircle(Color.Black.copy(alpha = .25f), p.ch * .78f, c, style = Stroke(line * 1.2f))
            // The hands: the hour hand points to the hour being played, the minute hand counts the cards.
            val hand = Color(0xFF1E1208).copy(alpha = if (dark) .55f else .75f)
            rotate(minute, c) { val path = Path().apply { moveTo(c.x - p.cw * .06f, c.y); lineTo(c.x, c.y - r * .78f); lineTo(c.x + p.cw * .06f, c.y); close() }; drawPath(path, hand.copy(alpha = hand.alpha * .7f)) }
            rotate(hour, c) { val path = Path().apply { moveTo(c.x - p.cw * .11f, c.y); quadraticTo(c.x - p.cw * .16f, c.y - p.ring * .5f, c.x, c.y - p.ring * .80f); quadraticTo(c.x + p.cw * .16f, c.y - p.ring * .5f, c.x + p.cw * .11f, c.y); close() }; drawPath(path, hand); drawCircle(gold.copy(alpha = .8f), p.cw * .05f, Offset(c.x, c.y - p.ring * .62f)) }
            drawCircle(gold, p.cw * .09f, c); drawCircle(deep, p.cw * .04f, c)
        }
    })
}

// ==================== HOW TO PLAY ====================

private fun clockPatienceEase(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
private fun clockPatienceBetween(a: Offset, b: Offset, k: Float) = a + (b - a) * k
private fun clockPatienceHump(k: Float) = sin(k * PI.toFloat())

private fun DrawScope.clockPatienceMiniDial(c: Offset, r: Float) {
    drawCircle(Color(0xFF3E2A58).copy(alpha = .35f), r, c); drawCircle(Color(0xFFC9A257), r, c, style = Stroke(r * .03f))
    for (k in 0 until 12) { val a = k * PI.toFloat() / 6; val o = Offset(cos(a), sin(a)); drawLine(Color(0xFFC9A257), c + o * (r * .9f), c + o * (r * .98f), r * .03f) }
}

internal val ClockPatienceGuide = listOf(
    GuidePage("A card for every hour", "Aces go to one o'clock, twos to two, up to queens at twelve. Kings live in the middle.", 3.4f) { t, ink ->
        val r = size.minDimension * .40f; val c = Offset(size.width / 2, size.height * .46f); clockPatienceMiniDial(c, r); val a = artFor(r * .30f, ink)
        listOf("AS" to 0, "5H" to 4, "9C" to 8, "QD" to 11).forEachIndexed { i, (n, h) -> val k = clockPatienceEase(t, .3f + i * .55f, .8f + i * .55f); val ang = ((h + 1) * 30f - 90f) * PI.toFloat() / 180f
            val to = c + Offset(cos(ang), sin(ang)) * (r * .66f) - Offset(a.w / 2f, a.h / 2f); drawCard(a, Cards.of(n), clockPatienceBetween(c - Offset(a.w / 2f, a.h / 2f), to, k), 1f, clockPatienceHump(k), (h + 1) * 30f * k) }
        drawCard(a, Cards.of("KH"), c - Offset(a.w / 2f, a.h / 2f))
    },
    GuidePage("Turn and tuck", "Tap to put the card face up under its hour. The top card of that pile turns up next, and so on round the clock.", 3.6f) { t, ink ->
        val a = artFor(size.width * .2f, ink); val p0 = Offset(size.width * .16f, size.height * .22f); val p1 = Offset(size.width * .60f, size.height * .22f)
        drawCard(a, null, p0, 0f); drawCard(a, null, p1, 0f)
        val k = clockPatienceEase(t, .6f, 1.3f); drawCard(a, Cards.of("7D"), clockPatienceBetween(p0 - Offset(0f, a.h * .1f), p1 + Offset(0f, a.h * .22f), k), 1f, clockPatienceHump(k))
        if (k >= 1f) drawCard(a, null, p1, 0f); val flip = clockPatienceEase(t, 1.6f, 2.1f); if (flip > 0f) drawCard(a, Cards.of("3S"), p1 - Offset(0f, a.h * .1f * flip), flip, flip * .6f)
        drawFinger(Offset(size.width * .5f, size.height * .72f), a.w * .9f, 1f - clockPatienceEase(t, .7f, 1.0f), pressed = t in .3f..0.7f)
    },
    GuidePage("Beat the fourth king", "The clock stops when the fourth king comes up. Turn the goal number of cards first; turn all 52 for the whole clock.", 3.4f) { t, ink ->
        val a = artFor(size.width * .17f, ink); val gap = size.width * .2f; val x0 = (size.width - gap * 3 - a.w) / 2; val y = size.height * .26f
        for (i in 0..3) { val k = clockPatienceEase(t, .3f + i * .55f, .7f + i * .55f); drawCard(a, if (k > .5f) Cards.of(13, i) else null, Offset(x0 + gap * i, y - clockPatienceHump(k) * a.h * .2f), k, clockPatienceHump(k)) }
    },
    GuidePage("Sit back if you like", "It is a game of luck, quick and calm. Play for me places every card by itself; show hour lights the right place.", 3.0f) { t, _ ->
        val r = size.minDimension * .36f; val c = Offset(size.width / 2, size.height * .45f); clockPatienceMiniDial(c, r)
        rotate(t * 120f, c) { drawLine(Color(0xFF3A2A18), c, c - Offset(0f, r * .55f), r * .06f, StrokeCap.Round) }
        rotate(t * 360f, c) { drawLine(Color(0xFF3A2A18).copy(alpha = .7f), c, c - Offset(0f, r * .82f), r * .03f, StrokeCap.Round) }
        drawCircle(Color(0xFFC9A257), r * .06f, c)
    }
)

/** A small clock of cards: four hours and a king in the middle. */
internal fun DrawScope.clockPatienceCover(ink: TextMeasurer) {
    val u = minOf(size.width * .86f, size.height * .86f); val a = artFor(u * .24f, ink); val c = center; val r = u * .40f
    clipRect {
        clockPatienceMiniDial(c, u * .48f)
        listOf("QS" to 11, "3H" to 2, "6C" to 5, "9D" to 8).forEach { (n, h) -> val ang = ((h + 1) * 30f - 90f) * PI.toFloat() / 180f; drawCard(a, Cards.of(n), c + Offset(cos(ang), sin(ang)) * (r * .78f) - Offset(a.w / 2f, a.h / 2f), 1f, 0f, (h + 1) * 30f) }
        drawCard(a, Cards.of("KH"), c - Offset(a.w / 2f, a.h / 2f), 1f, .3f)
    }
}
