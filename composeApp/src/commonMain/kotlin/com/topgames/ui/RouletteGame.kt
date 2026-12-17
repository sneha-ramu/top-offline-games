package com.topgames.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AllInclusive
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import com.topgames.ui.games.drawReadable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.FoleyEffect
import com.topgames.core.Roulette
import com.topgames.core.RouletteBall
import com.topgames.core.RouletteState
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

private val Red = Color(0xFFD02C3C)
private val Ebony = Color(0xFF1D1A24)
private val Zero = Color(0xFF12945A)
private val Brass = Color(0xFFE9BF68)
private const val STEP = 360f / 37f

private fun pocketColour(n: Int) = if (n == 0) Zero else if (n in Roulette.Reds) Red else Ebony
private fun colourName(n: Int) = if (n == 0) "green" else if (n in Roulette.Reds) "red" else "black"

@Composable
fun RouletteGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { RouletteTable(game, state, store, endless) }
}

@Composable
private fun RouletteTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey
    val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<RouletteState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) }
    // `table` is settled the moment the ball is thrown, so leaving mid-spin can't undo a result. `shown` is what the player sees.
    var table by remember(session) { mutableStateOf(saved ?: Roulette.new(level, endless)) }
    var shown by remember(session) { mutableStateOf(table) }
    var chip by remember(session) { mutableStateOf(25) }
    var spinning by remember(session) { mutableStateOf(false) }
    var landed by remember(session) { mutableStateOf<Int?>(null) }
    var wonLast by remember(session) { mutableStateOf(0) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { table }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer()
    val run = remember(session) { Animatable(1f) }
    val zoom = remember(session) { Animatable(0f) }
    val land = remember(session) { Animatable(1f) }
    var putSpot by remember(session) { mutableStateOf<String?>(null) }
    var wheel by remember(session) { mutableFloatStateOf(24f) }
    var ball by remember(session) { mutableStateOf(table.history.firstOrNull()) }

    // The wheel always turns a little; it only runs at full frame rate while the ball is rolling.
    LaunchedEffect(session, spinning, state.config.movingWorlds) {
        if (spinning) {
            var last = withFrameNanos { it }
            while (true) withFrameNanos { now -> val dt = ((now - last) / 1e9f).coerceIn(0f, .05f); last = now; wheel = (wheel - dt * (20f + 46f * (1f - run.value))).mod(360f) }
        } else if (state.config.movingWorlds) while (true) { delay(33); wheel = (wheel - .33f).mod(360f) }
    }

    fun put(spot: String) {
        if (spinning || finished) return
        val next = Roulette.bet(table, spot, chip)
        if (next === table) { store.showToast("No chips left to bet. Spin the wheel!"); return }
        table = next; shown = next; landed = null; putSpot = spot
        store.playChipClink(); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        scope.launch { land.snapTo(0f); land.animateTo(1f, spring(dampingRatio = .55f, stiffness = 620f)) }
    }

    fun spin() {
        if (spinning || finished) return
        if (table.bets.isEmpty()) { store.showToast("Put a chip on the table first"); return }
        val n = Roulette.spin(); val back = Roulette.payout(table, n); val had = table.topUps
        spinning = true; landed = null; ball = n
        table = Roulette.settle(table, n)
        scope.launch {
            run.snapTo(0f)
            launch { zoom.animateTo(1f, tween(520, easing = FastOutSlowInEasing)) }
            store.playEffect(FoleyEffect.ROULETTE_SPIN)
            run.animateTo(1f, tween((RouletteBall.SECONDS * 1000).toInt(), easing = LinearEasing))
            landed = n; wonLast = back
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            if (back > 0) { store.playChipClink(); delay(110); store.playChipClink() }
            delay(1350)
            zoom.animateTo(0f, tween(460, easing = FastOutSlowInEasing))
            shown = table; spinning = false
            if (table.topUps > had) store.showToast("The house lends you ${Roulette.TOP_UP} more chips")
            if (Roulette.won(table)) { finished = true; store.recordVaultWin(game, table.chips, "You beat the wheel!", Roulette.stars(table)) }
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val wide = maxWidth > 600.dp && maxWidth > maxHeight * 1.05f
        val small = maxHeight < 560.dp
        val slotSize = if (wide) minOf(maxWidth * .36f, maxHeight - 150.dp).coerceAtLeast(130.dp) else (maxHeight * .25f).coerceIn(120.dp, 210.dp)
        val big = minOf(maxWidth * .97f, maxHeight * (if (wide) .94f else .66f))
        val room = constraints
        var root by remember { mutableStateOf(Offset.Zero) }
        var slot by remember { mutableStateOf(Offset.Zero) }
        val calm = Modifier.graphicsLayer { alpha = 1f - .88f * zoom.value }

        val wheelSlot: @Composable () -> Unit = { Box(Modifier.size(slotSize).onGloballyPositioned { slot = it.positionInRoot() + Offset(it.size.width / 2f, it.size.height / 2f) }) }
        val purse: @Composable (Modifier) -> Unit = { m -> Purse(shown, m) }
        val chips: @Composable (Modifier) -> Unit = { m ->
            Row(m, horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                for (c in Roulette.Chips) {
                    val on = c == chip; val k by animateFloatAsState(if (on) 1f else .80f, spring(dampingRatio = .5f, stiffness = 600f))
                    Canvas(Modifier.size(if (small) 44.dp else 50.dp).clip(CircleShape).clickable(onClickLabel = "Bet $c at a time") { chip = c; store.playChipClink() }.semantics { contentDescription = if (on) "Chip of $c, chosen" else "Chip of $c" }) {
                        if (on) drawCircle(Brass, size.width * .5f)
                        drawChip(center, size.width * .46f * k, c, ink)
                    }
                }
            }
        }
        val buttons: @Composable (Modifier) -> Unit = { m ->
            Row(m, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                B5ToolButton("Undo", Icons.AutoMirrored.Rounded.Undo, Modifier.weight(.9f), enabled = !spinning && shown.order.isNotEmpty()) { table = Roulette.undo(table); shown = table; store.playChipClink() }
                B5ToolButton("Again", Icons.Rounded.Replay, Modifier.weight(.95f), enabled = !spinning && shown.lastOrder.isNotEmpty() && shown.bets.isEmpty()) { table = Roulette.again(table); shown = table; landed = null; store.playChipClink() }
                if (!state.dailyModeActive) B5ToolButton(if (endless) "Levels" else "Endless", if (endless) Icons.Rounded.Flag else Icons.Rounded.AllInclusive, Modifier.weight(1.12f), enabled = !spinning) { store.setEndless(game.id, !endless) }
                B5PrimaryButton("Spin", Icons.Rounded.PlayArrow, Modifier.weight(1f), enabled = !spinning) { spin() }
            }
        }
        val cloth: @Composable (Modifier) -> Unit = { m -> Cloth(shown, landed ?: shown.history.firstOrNull()?.takeIf { shown.bets.isEmpty() }, putSpot, { land.value }, wide, ink, m, ::put) }

        Box(Modifier.fillMaxSize().onGloballyPositioned { root = it.positionInRoot() }, contentAlignment = Alignment.TopCenter) {
            if (wide) Row(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                Column(Modifier.width(slotSize), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically)) {
                    wheelSlot(); Past(shown.history, 8, calm); purse(calm)
                }
                Column(Modifier.weight(1f).fillMaxHeight().then(calm), verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically)) {
                    cloth(Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(max = 460.dp).fillMaxHeight()); chips(Modifier.fillMaxWidth()); buttons(Modifier.fillMaxWidth())
                }
            } else Column(Modifier.widthIn(max = 560.dp).fillMaxSize().padding(horizontal = 10.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    wheelSlot()
                    Column(Modifier.weight(1f).then(calm), verticalArrangement = Arrangement.spacedBy(8.dp)) { purse(Modifier.fillMaxWidth()); Past(shown.history, if (small) 5 else 10) }
                }
                cloth(Modifier.fillMaxWidth().weight(1f).then(calm)); chips(Modifier.fillMaxWidth().then(calm)); buttons(Modifier.fillMaxWidth().padding(bottom = 6.dp).then(calm))
            }

            // One wheel: it sits in its corner and comes forward when the ball is thrown.
            Box(
                Modifier.size(big).graphicsLayer {
                    val z = zoom.value; val home = slot - root; val rw = room.maxWidth.toFloat(); val rh = room.maxHeight.toFloat()
                    val s0 = slotSize.toPx() / size.width; val s = s0 + (1f - s0) * z; scaleX = s; scaleY = s
                    translationX = (home.x - rw / 2) * (1 - z); translationY = (home.y - size.height / 2) * (1 - z) + (rh * .47f - size.height / 2) * z
                }.semantics { contentDescription = landed?.let { "The ball is in $it ${colourName(it)}" } ?: "Roulette wheel" }
            ) { Wheel({ wheel }, ball, { run.value }, ink) }

            val said by animateFloatAsState(if (landed != null && zoom.value > .5f) 1f else 0f, spring(dampingRatio = .6f, stiffness = 500f))
            if (said > .01f) Surface(
                Modifier.align(if (wide) Alignment.Center else Alignment.BottomCenter).padding(bottom = if (wide) 0.dp else 24.dp).graphicsLayer { scaleX = said; scaleY = said; alpha = said.coerceIn(0f, 1f) },
                shape = RoundedCornerShape(28.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 12.dp
            ) {
                val n = landed ?: shown.history.firstOrNull() ?: 0
                Row(Modifier.padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(54.dp).clip(RoundedCornerShape(16.dp)).background(pocketColour(n)), contentAlignment = Alignment.Center) { Text("$n", color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.Black) }
                    Column(Modifier.padding(start = 14.dp)) {
                        Text(if (wonLast > 0) "You get ${grouped(wonLast)}" else "Not this time", fontSize = 21.sp, lineHeight = 25.sp, fontWeight = FontWeight.Black, color = if (wonLast > 0) Look.Leaf else Look.Ink)
                        Text("$n ${colourName(n)}", fontSize = 15.sp, color = Look.InkSoft)
                    }
                }
            }
        }
    }
}

@Composable
private fun Purse(s: RouletteState, modifier: Modifier) {
    Surface(modifier, shape = RoundedCornerShape(20.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 4.dp) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 9.dp)) {
            Text("Your chips", fontSize = 13.sp, lineHeight = 16.sp, color = Look.InkSoft)
            Row(verticalAlignment = Alignment.Bottom) {
                Text(grouped(s.chips), Modifier.weight(1f), fontSize = 25.sp, lineHeight = 29.sp, fontWeight = FontWeight.Black, maxLines = 1)
                if (s.staked > 0) Text("${grouped(s.staked)} bet", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Look.Accent, maxLines = 1)
            }
            if (s.endless) Text("Most ever ${grouped(s.best)}", fontSize = 13.sp, lineHeight = 17.sp, color = Look.InkSoft)
            else {
                val goal = Roulette.goal(s.level); val k by animateFloatAsState(((s.chips + s.staked).toFloat() / goal).coerceIn(.03f, 1f))
                Box(Modifier.padding(top = 4.dp).fillMaxWidth().height(8.dp).clip(CircleShape).background(Look.CreamDeep)) { Box(Modifier.fillMaxWidth(k).fillMaxHeight().clip(CircleShape).background(Look.Berry)) }
                Text("Reach ${grouped(goal)}", Modifier.padding(top = 2.dp), fontSize = 13.sp, lineHeight = 17.sp, color = Look.InkSoft)
            }
        }
    }
}

/** The last numbers, newest first. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Past(history: List<Int>, most: Int, modifier: Modifier = Modifier) {
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        history.take(most).forEachIndexed { i, n ->
            Box(Modifier.size(27.dp).graphicsLayer { alpha = if (i == 0) 1f else .78f }.clip(RoundedCornerShape(9.dp)).background(pocketColour(n)), contentAlignment = Alignment.Center) { Text("$n", color = Color.White, fontSize = 13.sp, lineHeight = 15.sp, fontWeight = FontWeight.Black) }
        }
    }
}

// ==================== THE CLOTH ====================

private fun clothPlaces(w: Float, h: Float, wide: Boolean): Map<String, Rect> = buildMap {
    if (wide) {
        val cw = w / 14f; val rh = h / 4.8f
        put("n0", Rect(0f, 0f, cw, rh * 3))
        for (n in 1..36) { val c = (n - 1) / 3; val r = 2 - (n - 1) % 3; put("n$n", Rect(cw * (c + 1), rh * r, cw * (c + 2), rh * (r + 1))) }
        for (k in 1..3) put("column$k", Rect(cw * 13, rh * (3 - k), w, rh * (4 - k)))
        for (k in 0..2) put("dozen${k + 1}", Rect(cw * (1 + k * 4), rh * 3, cw * (5 + k * 4), rh * 3.9f))
        listOf("low", "even", "red", "black", "odd", "high").forEachIndexed { k, s -> put(s, Rect(cw * (1 + k * 2), rh * 3.9f, cw * (3 + k * 2), h)) }
    } else {
        val rh = h / 14f; val a = w * .185f; val b = w * .125f; val cw = (w - a - b) / 3
        put("n0", Rect(a + b, 0f, w, rh))
        for (n in 1..36) { val r = (n - 1) / 3 + 1; val c = (n - 1) % 3; put("n$n", Rect(a + b + cw * c, rh * r, a + b + cw * (c + 1), rh * (r + 1))) }
        for (k in 1..3) put("column$k", Rect(a + b + cw * (k - 1), rh * 13, a + b + cw * k, h))
        for (k in 0..2) put("dozen${k + 1}", Rect(a, rh * (1 + k * 4), a + b, rh * (5 + k * 4)))
        listOf("low", "even", "red", "black", "odd", "high").forEachIndexed { k, s -> put(s, Rect(0f, rh * (1 + k * 2), a, rh * (3 + k * 2))) }
    }
}

private fun spotWords(spot: String) = when (spot) {
    "low" -> "1–18"; "high" -> "19–36"; "even" -> "Even"; "odd" -> "Odd"; "red" -> "Red"; "black" -> "Black"
    "dozen1" -> "1–12"; "dozen2" -> "13–24"; "dozen3" -> "25–36"; "column1", "column2", "column3" -> "2 to 1"
    else -> spot.drop(1)
}

@Composable
private fun Cloth(s: RouletteState, hit: Int?, putSpot: String?, land: () -> Float, wide: Boolean, ink: TextMeasurer, modifier: Modifier, onPut: (String) -> Unit) {
    val put by rememberUpdatedState(onPut)
    val dark = Look.dark
    Canvas(
        modifier.pointerInput(wide) {
            detectTapGestures { at ->
                val pad = 8.dp.toPx(); clothPlaces(size.width - pad * 2, size.height - pad * 2, wide).entries.firstOrNull { it.value.contains(at - Offset(pad, pad)) }?.let { put(it.key) }
            }
        }.semantics { contentDescription = "Betting table. ${s.bets.entries.joinToString { "${it.value} on ${spotWords(it.key)}" }}" }
    ) {
        val pad = 8.dp.toPx(); val o = Offset(pad, pad)
        drawRoundRect(Color(0xFF6B3D22), size = size, cornerRadius = CornerRadius(22.dp.toPx()))
        drawRoundRect(com.topgames.ui.SafeBrush.radialGradient(if (dark) listOf(Color(0xFF17694A), Color(0xFF0B3D2B)) else listOf(Color(0xFF2BA873), Color(0xFF16805A)), center, size.maxDimension * .7f), o * .5f, Size(size.width - pad, size.height - pad), CornerRadius(18.dp.toPx()))
        val places = clothPlaces(size.width - pad * 2, size.height - pad * 2, wide)
        val line = Color.White.copy(alpha = .60f); val gap = 1.2.dp.toPx(); val round = CornerRadius(6.dp.toPx())
        for ((spot, r0) in places) {
            val r = r0.translate(o).deflate(gap); val number = spot.startsWith("n")
            val fill = when { number -> pocketColour(spot.drop(1).toInt()); spot == "red" -> Red; spot == "black" -> Ebony; else -> Color.White.copy(alpha = .08f) }
            drawRoundRect(fill, r.topLeft, r.size, round)
            if (!number || spot == "n0") drawRoundRect(line, r.topLeft, r.size, round, style = Stroke(1.dp.toPx()))
            val tall = !wide && spot.startsWith("dozen")
            val m = ink.measure(spotWords(spot), TextStyle(Color.White, fontSize = (if (number) min(17f, r.height / density * .62f) else if (spot.startsWith("column")) min(13f, r.width / density * .25f) else if (wide) 14f else 13f).sp / fontScale, fontWeight = FontWeight.Black))
            val at = r.center - Offset(m.size.width / 2f, m.size.height / 2f)
            if (tall) rotate(-90f, r.center) { drawReadable(m, at) } else drawReadable(m, at)
        }
        if (hit != null) places["n$hit"]?.translate(o)?.let { r -> drawRoundRect(Color(0xFFFFE08A), r.topLeft, r.size, round, style = Stroke(3.dp.toPx())) }
        for ((spot, amount) in s.bets) {
            val r = places.getValue(spot).translate(o); val k = if (spot == putSpot) land() else 1f
            val base = min(13.5.dp.toPx(), min(r.width, r.height * 1.5f) * .46f)
            val lift = base * .9f * (1f - k.coerceIn(0f, 1f)); val at = Offset(if (r.width > base * 5) r.right - base * 1.4f else r.center.x, if (!spot.startsWith("n") && r.height > base * 3.6f) r.bottom - base * 1.25f else r.center.y)
            val pile = if (amount >= 500) 3 else if (amount >= 100) 2 else 1
            for (i in 0 until pile) drawChip(at - Offset(0f, lift + i * base * .16f), base * (1f + .35f * (1f - k).coerceIn(-.5f, 1f)), amount, ink, words = i == pile - 1)
        }
    }
}

/** A clay chip with edge stripes. */
internal fun DrawScope.drawChip(at: Offset, r: Float, amount: Int, ink: TextMeasurer, words: Boolean = true) {
    val c = when { amount >= 500 -> Color(0xFF7B45B8); amount >= 100 -> Color(0xFF23242E); amount >= 25 -> Color(0xFF1F9D63); else -> Color(0xFFD8364A) }
    drawCircle(Color.Black.copy(alpha = .28f), r * 1.03f, at + Offset(r * .05f, r * .12f))
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(lerp(c, Color.White, .22f), c), at - Offset(r * .3f, r * .4f), r * 1.6f), r, at)
    for (i in 0 until 6) drawArc(Color.White, i * 60f - 11f, 22f, false, at - Offset(r * .86f, r * .86f), Size(r * 1.72f, r * 1.72f), style = Stroke(r * .26f))
    drawCircle(lerp(c, Color.Black, .12f), r * .68f, at); drawCircle(Color.White.copy(alpha = .85f), r * .66f, at, style = Stroke(r * .05f))
    if (words) { val t = if (amount >= 10000) "${amount / 1000}k" else "$amount"; val m = ink.measure(t, TextStyle(Color.White, fontSize = (r / density * if (t.length > 3) .52f else if (t.length == 3) .66f else .80f).sp / fontScale, fontWeight = FontWeight.Black)); drawReadable(m, at - Offset(m.size.width / 2f, m.size.height / 2f)) }
}

// ==================== THE WHEEL ====================

/** Three layers: the bowl stands still, the rotor turns in its own layer (so nothing is redrawn), the ball runs on top. */
@Composable
internal fun Wheel(turn: () -> Float, pocket: Int?, run: () -> Float, ink: TextMeasurer, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize()) {
        Spacer(Modifier.fillMaxSize().drawWithCache {
            val r = size.minDimension / 2 * .96f; val c = Offset(size.width / 2, size.height / 2)
            val wood = com.topgames.ui.SafeBrush.radialGradient(0f to Color(0xFF3A1A0D), .78f to Color(0xFF5A2A14), .90f to Color(0xFF9A5426), 1f to Color(0xFF5E2D15), center = c, radius = r)
            val rim = Brush.linearGradient(listOf(Color(0xFFFFEBB8), Color(0xFFB9822F), Color(0xFFF7D78C), Color(0xFF8F5E1E)), c - Offset(r, r), c + Offset(r, r))
            onDrawBehind {
                drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.Black.copy(alpha = .45f), Color.Transparent), c + Offset(0f, r * .05f), r * 1.06f), r * 1.06f, c + Offset(0f, r * .05f))
                drawCircle(wood, r, c); drawCircle(rim, r * .985f, c, style = Stroke(r * .030f))
                drawCircle(Color(0x55000000), r * .865f, c, style = Stroke(r * .085f)); drawCircle(Color(0xFFE2A565).copy(alpha = .35f), r * .905f, c, style = Stroke(r * .008f))
                for (i in 0 until 8) rotate(i * 45f + 22f, c) { val y = c.y - r * .80f; val d = r * .030f; val tall = if (i % 2 == 0) 1.6f else 1f; val wide = if (i % 2 == 0) 1f else 1.6f; drawPath(Path().apply { moveTo(c.x, y - d * tall); lineTo(c.x + d * wide, y); lineTo(c.x, y + d * tall); lineTo(c.x - d * wide, y); close() }, rim) }
            }
        })
        Spacer(Modifier.fillMaxSize().graphicsLayer { rotationZ = turn() }.drawWithCache {
            val r = size.minDimension / 2 * .96f; val c = Offset(size.width / 2, size.height / 2)
            val labels = Roulette.Wheel.map { ink.measure("$it", TextStyle(Color.White, fontSize = (r * .078f / density).sp / fontScale, fontWeight = FontWeight.Black)) }
            val gold = Brush.linearGradient(listOf(Color(0xFFFFEFC4), Color(0xFFC08A35), Color(0xFFFFE2A0)), c - Offset(r * .3f, r * .3f), c + Offset(r * .3f, r * .3f))
            val cone = com.topgames.ui.SafeBrush.radialGradient(0f to Color(0xFFB86F38), .55f to Color(0xFF8A4A20), 1f to Color(0xFF4E2410), center = c, radius = r * .44f)
            onDrawBehind {
                fun ring(outer: Float, inner: Float, dim: Float) {
                    val mid = r * (outer + inner) / 2; val thick = r * (outer - inner)
                    Roulette.Wheel.forEachIndexed { i, n -> drawArc(lerp(pocketColour(n), Color.Black, dim), i * STEP - 90f - STEP / 2, STEP + .15f, false, c - Offset(mid, mid), Size(mid * 2, mid * 2), style = Stroke(thick)) }
                }
                ring(.755f, .605f, 0f); ring(.605f, .455f, .38f)
                for (i in 0 until 37) rotate(i * STEP + STEP / 2, c) { drawLine(Color(0xFFE7C173), Offset(c.x, c.y - r * .755f), Offset(c.x, c.y - r * .455f), r * .0085f) }
                for (k in listOf(.757f, .605f, .455f)) drawCircle(gold, r * k, c, style = Stroke(r * .013f))
                labels.forEachIndexed { i, m -> rotate(i * STEP, c) { drawReadable(m, Offset(c.x - m.size.width / 2f, c.y - r * .68f - m.size.height / 2f)) } }
                drawCircle(cone, r * .448f, c)
                for (i in 0 until 8) rotate(i * 45f, c) { drawLine(Color(0xFF3A1A0D).copy(alpha = .35f), Offset(c.x, c.y - r * .12f), Offset(c.x, c.y - r * .44f), r * .006f) }
                for (i in 0 until 4) rotate(i * 90f, c) { drawLine(gold, c, Offset(c.x, c.y - r * .23f), r * .034f, StrokeCap.Round); drawCircle(gold, r * .036f, Offset(c.x, c.y - r * .245f)) }
                drawCircle(gold, r * .105f, c)
            }
        })
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension / 2 * .96f; val c = center
            // Light from the upper left stays still while the wheel turns under it.
            drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White.copy(alpha = .85f), Color.Transparent), c - Offset(r * .035f, r * .045f), r * .075f), r * .075f, c - Offset(r * .035f, r * .045f))
            drawArc(Color.White.copy(alpha = .20f), 200f, 62f, false, c - Offset(r * .93f, r * .93f), Size(r * 1.86f, r * 1.86f), style = Stroke(r * .035f, cap = StrokeCap.Round))
            drawArc(Color.White.copy(alpha = .10f), 195f, 75f, false, c - Offset(r * .60f, r * .60f), Size(r * 1.2f, r * 1.2f), style = Stroke(r * .22f))
            if (pocket == null) return@Canvas
            val u = run(); val h = RouletteBall.height(u)
            fun at(k: Float): Offset {
                val a = (turn() + Roulette.Wheel.indexOf(pocket) * STEP - RouletteBall.ahead(k) - 90f) * PI.toFloat() / 180f
                val d = r * (.535f + (.885f - .535f) * RouletteBall.height(k)); return c + Offset(cos(a) * d, sin(a) * d)
            }
            if (u < .62f) for (i in 1..5) drawCircle(Color.White.copy(alpha = .16f - i * .025f), r * .030f, at((u - i * .0035f).coerceAtLeast(0f)))
            val p = at(u); val b = r * .036f
            drawCircle(Color.Black.copy(alpha = .40f), b * 1.05f, p + Offset(b * .25f, b * (.45f + h * .5f)))
            drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White, Color(0xFFE9E4DA), Color(0xFFB2A999)), p - Offset(b * .35f, b * .4f), b * 1.5f), b, p)
        }
    }
}

// ==================== HOW TO PLAY ====================

internal val RouletteGuide = listOf(
    GuidePage("Put chips on the table", "Choose a chip, then tap the cloth. You can bet on as many places as you like.", 3.6f) { t, ink ->
        val u = size.minDimension; val w = size.width * .84f; val h = size.height * .50f; val o = Offset((size.width - w) / 2, size.height * .12f)
        drawRoundRect(Color(0xFF1B8A60), o - Offset(u * .03f, u * .03f), Size(w + u * .06f, h + u * .06f), CornerRadius(u * .05f))
        val cells = listOf("7", "8", "9", "Red", "Even", "1–18"); val cw = w / 3; val ch = h / 2
        cells.forEachIndexed { i, s ->
            val r = Rect(o + Offset(cw * (i % 3), ch * (i / 3)), Size(cw, ch)).deflate(u * .008f)
            drawRoundRect(when (i) { 0, 2, 3 -> Red; 1 -> Ebony; else -> Color.White.copy(alpha = .12f) }, r.topLeft, r.size, CornerRadius(u * .025f))
            val m = ink.measure(s, TextStyle(Color.White, fontSize = (u * .075f / density).sp / fontScale, fontWeight = FontWeight.Black)); drawReadable(m, r.center - Offset(m.size.width / 2f, m.size.height / 2f))
        }
        fun ease(a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
        for ((i, c) in listOf(5, 25, 100).withIndex()) drawChip(Offset(size.width * (.32f + .18f * i), size.height * .84f), u * .075f, c, ink)
        val from = Offset(size.width * .50f, size.height * .84f)
        for ((to, a) in listOf(Offset(o.x + cw * .78f, o.y + ch * 1.5f) to .5f, Offset(o.x + cw * 1.78f, o.y + ch * .5f) to 1.7f)) { val k = ease(a, a + .5f); if (k > 0f) drawChip(lerpOffset(from, to, k) - Offset(0f, sin(k * PI.toFloat()) * u * .08f), u * .06f, 25, ink) }
        val k1 = ease(.5f, 1f); val k2 = ease(1.7f, 2.2f); val tip = lerpOffset(lerpOffset(from, Offset(o.x + cw * .78f, o.y + ch * 1.5f), k1), Offset(o.x + cw * 1.78f, o.y + ch * .5f), k2)
        drawFinger(tip + Offset(u * .03f, u * .04f), u * .16f, 1f - ease(3f, 3.4f), pressed = t in .45f..1.1f || t in 1.65f..2.3f)
    },
    GuidePage("The ball decides", "Tap Spin. When the ball drops, every place that fits its number wins.", 7f) { t, ink ->
        val r = size.minDimension * .47f; val u = (t / 5.4f).coerceIn(0f, 1f); wheelPicture(center, r, -t * 34f, 17, u, ink)
    },
    GuidePage("Big risk, big win", "Red or black doubles your chips. One single number pays 35 times what you bet.", 4f) { t, ink ->
        val u = size.minDimension; val rows = listOf("Red, odd, 1–18" to 2, "Twelve numbers" to 3, "One number" to 36)
        rows.forEachIndexed { i, (name, back) ->
            val k = ((t - .3f - i * .55f) / .45f).coerceIn(0f, 1f); val y = size.height * (.20f + .30f * i); val w = size.width * .86f; val x = (size.width - w) / 2
            drawRoundRect(Look.Cream, Offset(x, y - u * .10f), Size(w, u * .20f), CornerRadius(u * .07f))
            val m = ink.measure(name, TextStyle(Look.Ink, fontSize = (u * .066f / density).sp / fontScale, fontWeight = FontWeight.Bold)); drawText(m, topLeft = Offset(x + u * .06f, y - m.size.height / 2f))
            if (k > 0f) { drawChip(Offset(x + w - u * .34f, y), u * .055f, 5, ink); val g = ink.measure("→ ${back * 5}", TextStyle(Look.Leaf, fontSize = (u * .075f / density).sp / fontScale, fontWeight = FontWeight.Black)); drawText(g, topLeft = Offset(x + w - u * .25f, y - g.size.height / 2f), alpha = k) }
        }
    },
    GuidePage("Levels or Endless", "Reach the goal to finish a level, or tap Endless and play as long as you like. Chips are only for fun.", 4f) { t, ink ->
        val u = size.minDimension; val k = (t / 2.6f).coerceIn(0f, 1f); val n = (500 + 300 * k).toInt(); val w = size.width * .74f; val x = (size.width - w) / 2
        drawRoundRect(Look.Cream, Offset(x, size.height * .18f), Size(w, u * .52f), CornerRadius(u * .10f))
        val m = ink.measure("$n", TextStyle(Look.Ink, fontSize = (u * .17f / density).sp / fontScale, fontWeight = FontWeight.Black)); drawText(m, topLeft = Offset(size.width / 2 - m.size.width / 2f, size.height * .22f))
        drawRoundRect(Look.CreamDeep, Offset(x + u * .08f, size.height * .18f + u * .35f), Size(w - u * .16f, u * .05f), CornerRadius(u * .03f)); drawRoundRect(Look.Berry, Offset(x + u * .08f, size.height * .18f + u * .35f), Size((w - u * .16f) * (.62f + .38f * k), u * .05f), CornerRadius(u * .03f))
        for (i in 0..3) drawChip(Offset(size.width * (.26f + .16f * i), size.height * .84f - sin(((t * 1.2f - i * .25f) % 2f).coerceIn(0f, 1f) * PI.toFloat()) * u * .05f), u * .07f, Roulette.Chips[i], ink)
    }
)

private fun lerpOffset(a: Offset, b: Offset, k: Float) = a + (b - a) * k

/** The whole wheel in one go, for covers and guides. */
internal fun DrawScope.wheelPicture(c: Offset, r: Float, turn: Float, pocket: Int, u: Float, ink: TextMeasurer) {
    drawCircle(Color.Black.copy(alpha = .25f), r * 1.02f, c + Offset(0f, r * .06f))
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(0f to Color(0xFF3A1A0D), .78f to Color(0xFF5A2A14), .90f to Color(0xFF9A5426), 1f to Color(0xFF5E2D15), center = c, radius = r), r, c); drawCircle(Brass, r * .98f, c, style = Stroke(r * .035f))
    rotate(turn, c) {
        for ((a, b, dim) in listOf(Triple(.755f, .605f, 0f), Triple(.605f, .455f, .38f))) Roulette.Wheel.forEachIndexed { i, n -> val mid = r * (a + b) / 2; drawArc(lerp(pocketColour(n), Color.Black, dim), i * STEP - 90f - STEP / 2, STEP + .2f, false, c - Offset(mid, mid), Size(mid * 2, mid * 2), style = Stroke(r * (a - b))) }
        for (i in 0 until 37) rotate(i * STEP + STEP / 2, c) { drawLine(Color(0xFFE7C173), Offset(c.x, c.y - r * .755f), Offset(c.x, c.y - r * .455f), r * .009f) }
        if (r > 60.dp.toPx()) Roulette.Wheel.forEachIndexed { i, n -> val m = ink.measure("$n", TextStyle(Color.White, fontSize = (r * .078f / density).sp / fontScale, fontWeight = FontWeight.Black)); rotate(i * STEP, c) { drawReadable(m, Offset(c.x - m.size.width / 2f, c.y - r * .68f - m.size.height / 2f)) } }
        drawCircle(Brass, r * .757f, c, style = Stroke(r * .014f)); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFB86F38), Color(0xFF4E2410)), c, r * .45f), r * .45f, c)
        for (i in 0 until 4) rotate(i * 90f, c) { drawLine(Brass, c, Offset(c.x, c.y - r * .23f), r * .036f, StrokeCap.Round); drawCircle(Brass, r * .036f, Offset(c.x, c.y - r * .245f)) }; drawCircle(Brass, r * .11f, c)
    }
    val a = (turn + Roulette.Wheel.indexOf(pocket) * STEP - RouletteBall.ahead(u) - 90f) * PI.toFloat() / 180f; val d = r * (.535f + .35f * RouletteBall.height(u))
    drawCircle(Color.White, r * .045f, c + Offset(cos(a) * d, sin(a) * d))
}
