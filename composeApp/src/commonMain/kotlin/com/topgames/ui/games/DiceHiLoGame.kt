package com.topgames.ui.games

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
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
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lightbulb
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
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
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
internal fun DiceHiLoGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val mode = boardMode(game.id, state)
    key(mode) { DiceHiLoTable(game, state, store, mode) }
}

private val DhHigh = Color(0xFF2FC4A6)
private val DhLow = Color(0xFFFF7A5C)
private val DhGold = Color(0xFFFFD36B)
private val DhSeat = listOf(Color(0xFF2FC4A6), Color(0xFFFF7A5C), Color(0xFFFFC84A), Color(0xFF9C7CFF))
/** Dice Hi-Lo's table: midnight cloth in a chrome rail. */
private val DhCloth = ChanceCloth(Color(0xFF2B4C8C) to Color(0xFF0E1C40), Color(0xFF1A2C58) to Color(0xFF060C1E), ChanceRim.CHROME, Color(0xFFE8EEF6) to Color(0xFF7A8698), Color(0xFF9AA4B4) to Color(0xFF2A3240), Color(0xFF9FD8FF), 66)

/** A multiplier in hundredths, such as 1.34. */
private fun dhX(v: Double): String { val k = kotlin.math.round(v * 100).toInt(); return "${k / 100}.${(k % 100).toString().padStart(2, '0')}" }

/** Where each total sits on the wheel: segments as wide as their chance, 2 at the top running clockwise. */
private fun dhSpan(t: Int): Pair<Float, Float> { val unit = 360f / 58f; var a = 0f; for (k in 2 until t) a += (DiceHiLo.Ways[k]!! + 2) * unit; return a to (DiceHiLo.Ways[t]!! + 2) * unit }
/** The wheel's turn that puts the middle of total [t] under the pointer at the top. */
private fun dhAngle(t: Int) = dhSpan(t).let { -(it.first + it.second / 2) }

@Composable
private fun DiceHiLoTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, mode: BoardMode) {
    val endless = mode == BoardMode.ENDLESS; val two = mode == BoardMode.FRIENDS; val slot = mode.slot(game.id)
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<DiceHiLoState>(store, slot, session) { s -> (if (two) s.people >= 2 else s.people == 1 && s.endless == endless && (endless || s.level == level && !s.goalMet)) && s.chipsBy.size == s.people }
    var now by remember(session) { mutableStateOf(saved ?: DiceHiLo.new(level, endless, Random.nextLong(), if (two) 2 else 1)) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, slot, session, inProgress = !finished) { now }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer(64); val sparks = remember(session) { Sparks() }; val words = remember(session) { Duel2pSay() }
    val dice = rememberDice(2, session); val wheel = remember(session) { Animatable(dhAngle(now.total)) }
    var busy by remember(session) { mutableStateOf(false) }; var cheer by remember(session) { mutableStateOf<String?>(null) }; var hint by remember(session) { mutableStateOf(0) }
    var centre by remember(session) { mutableStateOf(Offset.Zero) }; var radius by remember(session) { mutableStateOf(100f) }
    val glow = remember(session) { Animatable(0f) }
    val lights = rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(3000, easing = LinearEasing)))
    LaunchedEffect(session) { dice.show(now.dice) }
    fun nameOf(p: Int) = if (now.people == 1) "You" else "Player ${p + 1}"

    /** Throws the dice and turns the wheel to the new total, then runs [after]. */
    fun roll(next: DiceHiLoState, after: () -> Unit) {
        busy = true; hint = 0
        scope.launch {
            store.playClip("dice_cup_shake.wav", 0, .45f)
            launch { dice.throwTo(next.dice, 820) { store.playEffect(FoleyEffect.DICE_ROLL) } }
            // The wheel spins at least one full turn and eases onto the total, ticking past each segment.
            val from = wheel.value; var to = dhAngle(next.total); while (to > from - 360f) to -= 360f
            var lastTick = from
            wheel.animateTo(to, tween(1300, easing = CubicBezierEasing(.15f, .7f, .2f, 1f))) { if (kotlin.math.abs(value - lastTick) > 18f) { lastTick = value; store.playClip("wheel_tick.wav", 0, .25f) } }
            store.playClip("wheel_land.wav", 0, .5f)
            now = next; after(); busy = false
        }
    }
    fun start() { if (busy || !DiceHiLo.canStart(now)) return; store.playChipClink(); roll(DiceHiLo.start(now)) { } }
    fun guess(way: Int) {
        val s = now; if (busy || !DiceHiLo.canGuess(s, way)) return; store.playTap(); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        val next = DiceHiLo.guess(s, way)
        roll(next) {
            if (next.step == DiceHiLoStep.RUN) { store.playClip("wheel_note_${(next.streak).coerceIn(1, 8)}.wav", 0, .55f); words.say("×${dhX(DiceHiLo.pays(s.total, way))}", centre - Offset(0f, radius * .55f), DhGold, true)
                sparks.burst(centre, if (way > 0) DhHigh else DhLow, radius * .25f, 12, 1f); scope.launch { glow.snapTo(1f); glow.animateTo(0f, tween(700)) }
                if (next.streak >= 3) { cheer = "${next.streak} in a row!"; scope.launch { tablePause(900); if (cheer == "${next.streak} in a row!") cheer = null } } }
            else { store.playEffect(FoleyEffect.WOOD_THUD); haptic.performHapticFeedback(HapticFeedbackType.LongPress); words.say(if (next.total == s.total) "Same total: lost" else "Lost ${s.pot}", centre - Offset(0f, radius * .55f), Color(0xFFFFB0A8), true) }
        }
    }
    fun cash() {
        val s = now; if (busy || !DiceHiLo.canCash(s)) return
        now = DiceHiLo.cash(s); store.playClip("chance_cash.wav", 0, .6f); store.playChipClink(); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        words.say("+${s.pot}", centre - Offset(0f, radius * .55f), DhGold, true); repeat(3) { i -> sparks.burst(centre + Offset((i - 1) * radius * .4f, 0f), DhGold, radius * .25f, 14, 1.2f) }
    }
    // A level ends when the chips reach the goal.
    LaunchedEffect(session, now.goalMet) {
        val s = now; if (!DiceHiLo.reached(s) || finished) return@LaunchedEffect
        tablePause(900); store.playEffect(FoleyEffect.SUGAR_WIN); cheer = "${s.chipsBy[0]} chips!"; tablePause(1500); cheer = null; finished = true
        store.recordVaultWin(game, s.chipsBy[0], "Level $level won!", DiceHiLo.stars(s))
    }
    LaunchedEffect(session, now.best) { if (endless) store.updateVaultBestScore(game, now.best) }

    val s = now
    CardRoom(
        top = { m, wide ->
            val title = when { two -> "${nameOf(s.seat)} to play · ${s.chips} chips"; endless -> "Endless · best ${s.best} chips"; else -> "Level $level · reach ${DiceHiLo.goal(level)} chips" }
            SlimGoal(m, title, if (two || endless) null else (s.chipsBy[0].toFloat() / DiceHiLo.goal(level)).coerceIn(0f, 1f), listOf("chips" to "${s.chips}", "streak" to "${s.streak}"), wide)
        },
        tools = { m, wide ->
            val hintTile: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.Lightbulb, "Hint", ready = s.step == DiceHiLoStep.RUN && !busy) { store.playTap(); hint = if (DiceHiLo.chance(s.total, 1) >= DiceHiLo.chance(s.total, -1)) 1 else -1 } }
            val people: @Composable (Modifier) -> Unit = { if (!state.dailyModeActive) FriendsTool(it, store, game.id, mode, label = "Friends", ready = !busy && s.step != DiceHiLoStep.RUN) }
            if (two) ToolGrid(m, wide, hintTile, people)
            else ToolGrid(m, wide, hintTile, { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !busy && s.step != DiceHiLoStep.RUN) }, people)
        }
    ) { wide ->
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val density = LocalDensity.current; val dp = density.density; val w = constraints.maxWidth.toFloat(); val h = constraints.maxHeight.toFloat()
            val controls = if (wide) 0f else 150 * dp
            val r = if (wide) minOf(w * .25f, (h - 70 * dp) / 2.3f) else minOf(w * .42f, (h - controls - 90 * dp) / 2.2f); val c = if (wide) Offset(w * .33f, h * .5f + 14 * dp) else Offset(w / 2, 70 * dp + r * 1.08f)
            val ledH = minOf(54 * dp, r * .34f); val leds = if (wide) Rect(w * .62f, h * .1f, w - 20 * dp, h * .1f + ledH) else Rect(c.x - r * .62f, c.y + r * 1.12f, c.x + r * .62f, c.y + r * 1.12f + ledH)
            SideEffect { centre = c; radius = r }
            ChanceFelt(DhCloth, Modifier.fillMaxSize())
            Canvas(Modifier.fillMaxSize().semantics { contentDescription = dhWords(s) }) {
                dhTrail(s, Rect(if (two) w * .68f else 20 * dp, 14 * dp, (if (wide) w * .58f else w) - 20 * dp, 52 * dp), ink, dp)
                dhWheel(c, r, wheel.value, s, if (busy) 0 else hint, glow.value, lights.value, ink, dp)
                withTransformDice(c, r) { DiceDraw(dice, c, r) }
                chanceLed(Rect(leds.left, leds.top, leds.center.x - 6 * dp, leds.bottom), "Pot", "${s.pot}", ink, DhGold, dp)
                chanceLed(Rect(leds.center.x + 6 * dp, leds.top, leds.right, leds.bottom), "Multiplier", "×${dhX(s.mult)}", ink, DhHigh, dp)
                if (two) dhSeats(s, Offset(38 * dp, 34 * dp), ink, dp)
            }
            SparkLayer(sparks, Modifier.fillMaxSize()); Duel2pSayLayer(words, Modifier.fillMaxSize()); Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
            // The controls: chips and Roll between runs; Higher, Lower and Cash out during one.
            Column(Modifier.align(if (wide) Alignment.CenterEnd else Alignment.BottomCenter).then(if (wide) Modifier.width(with(density) { (w * .38f).toDp() }).padding(end = 20.dp, top = 40.dp) else Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (s.step != DiceHiLoStep.RUN) {
                    ChipTray(DiceHiLo.Stakes, s.stake, { it <= maxOf(s.chips, DiceHiLo.Stakes[0]) }, ink, Modifier.fillMaxWidth(), if (wide) 44.dp else 50.dp) { v -> if (!busy) { store.playChipClink(); now = DiceHiLo.stake(now, v) } }
                    LookButton(if (s.chips < DiceHiLo.Stakes[0]) "Borrow 500 and roll" else "Roll · ${minOf(s.stake, s.chips.coerceAtLeast(5))}", Modifier.fillMaxWidth(), height = 54.dp) { start() }
                    if (two && s.runs > 0 && s.step != DiceHiLoStep.BET) LookButton("Pass to ${nameOf((s.seat + 1) % s.people)}", Modifier.fillMaxWidth(), quiet = true, height = 46.dp) { store.playTap(); now = DiceHiLo.pass(now) }
                } else {
                    val guessButton: @Composable (Int, Modifier) -> Unit = { way, m -> val pay = DiceHiLo.pays(s.total, way)
                        LookButton(if (pay <= 0.0) (if (way > 0) "No higher" else "No lower") else "${if (way > 0) "Higher" else "Lower"} ×${dhX(pay)}", m.then(if (hint == way) Modifier.semantics { contentDescription = "Hint: ${if (way > 0) "higher" else "lower"}" } else Modifier), quiet = hint != 0 && hint != way, height = 54.dp) { guess(way) } }
                    if (wide) { guessButton(1, Modifier.fillMaxWidth()); guessButton(-1, Modifier.fillMaxWidth()) }
                    else Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { guessButton(1, Modifier.weight(1f)); guessButton(-1, Modifier.weight(1f)) }
                    LookButton(if (s.streak > 0) "Cash out ${s.pot}" else "Cash out", Modifier.fillMaxWidth(), quiet = s.streak == 0, height = 48.dp) { cash() }
                }
            }
        }
    }
}

/** The dice in the wheel's hub. */
private inline fun DrawScope.withTransformDice(c: Offset, r: Float, block: DrawScope.() -> Unit) = block()
private fun DrawScope.DiceDraw(dice: BoardDice, c: Offset, r: Float) {
    val s = r * .24f
    drawCircle(Color.Black.copy(alpha = .35f), r * .42f, c + Offset(0f, r * .03f))
    drawCircle(Brush.verticalGradient(listOf(Color(0xFF1C2A50), Color(0xFF0A1028)), c.y - r * .4f, c.y + r * .4f), r * .4f, c)
    for (i in 0..1) drawDie(c + Offset((i - .5f) * s * 1.3f, -s * .05f), s, dice.look(i))
}

/** The wheel: eleven segments, as wide as each total's chance. Above the current total glows teal (higher), below coral (lower). */
private fun DrawScope.dhWheel(c: Offset, r: Float, turn: Float, s: DiceHiLoState, hint: Int, glow: Float, lights: Float, ink: TextMeasurer, dp: Float) {
    drawCircle(Color.Black.copy(alpha = .35f), r * 1.08f, c + Offset(0f, r * .04f))
    drawCircle(Brush.linearGradient(listOf(Color(0xFFF2F6FA), Color(0xFF8A96A8), Color(0xFFE2E8F0)), c - Offset(r, r), c + Offset(r, r)), r * 1.06f, c)
    chanceBulbs(Rect(c.x - r * 1.0f, c.y - r * 1.0f, c.x + r * 1.0f, c.y + r * 1.0f), r * 1.0f, 22, r * .028f, lights, s.step == DiceHiLoStep.RUN, DhGold)
    val cur = if (s.step == DiceHiLoStep.RUN) s.total else 0
    rotate(turn, c) {
        for (t in 2..12) { val (a, sweep) = dhSpan(t)
            val base = when { cur == 0 -> lerp(Color(0xFF3A5AA8), Color(0xFF6A3AA8), (t - 2) / 10f); t > cur -> DhHigh; t < cur -> DhLow; else -> Color(0xFF8A93A6) }
            val lit = if (hint != 0 && (hint > 0 && t > cur || hint < 0 && t < cur)) .25f else 0f
            drawArc(com.topgames.ui.SafeBrush.radialGradient(listOf(lerp(base, Color.White, .25f + lit), base, lerp(base, Color.Black, .25f)), c, r), -90f + a, sweep, true, c - Offset(r * .95f, r * .95f), Size(r * 1.9f, r * 1.9f))
            drawArc(Color.White.copy(alpha = .6f), -90f + a, sweep, true, c - Offset(r * .95f, r * .95f), Size(r * 1.9f, r * 1.9f), style = Stroke(1.5f * dp))
            val mid = (-90f + a + sweep / 2) * PI.toFloat() / 180f; val at = c + Offset(cos(mid), sin(mid)) * (r * .72f)
            val arc = sweep * PI.toFloat() / 180f * r * .72f
            rotate(-turn, at) { val m = ink.measure("$t", TextStyle(Color.White, fontSize = (minOf(r * .16f, 24 * dp, arc * .62f) / density).sp / fontScale, fontWeight = FontWeight.Black)); duel2pRimmed(m, at - Offset(m.size.width / 2f, m.size.height / 2f), Color.White, Color(0xFF0A1028), 1.3f * dp)
                if (sweep >= 30f) { val ways = ink.measure("${DiceHiLo.Ways[t]}/36", TextStyle(Color.White.copy(alpha = .85f), fontSize = (minOf(r * .07f, 11 * dp) / density).sp / fontScale, fontWeight = FontWeight.Bold)); drawText(ways, topLeft = at + Offset(-ways.size.width / 2f, m.size.height / 2f - 2 * dp)) } }
        }
    }
    if (glow > 0f) drawCircle(DhGold.copy(alpha = .45f * glow), r * (1f + .1f * (1 - glow)), c, style = Stroke(10 * dp * glow))
    // The pointer at the top.
    val tip = Offset(c.x, c.y - r * .9f); val p = Path().apply { moveTo(tip.x, tip.y); lineTo(tip.x - r * .09f, tip.y - r * .2f); lineTo(tip.x + r * .09f, tip.y - r * .2f); close() }
    drawPath(p, Color.Black.copy(alpha = .3f)); translateDraw(0f, -2 * dp) { drawPath(p, Brush.verticalGradient(listOf(Color(0xFFFFE9A6), DhGold, Color(0xFFB07A1E)), tip.y - r * .2f, tip.y)) }
    drawCircle(Color(0xFFB07A1E), r * .035f, tip - Offset(0f, r * .15f))
}
private inline fun DrawScope.translateDraw(x: Float, y: Float, block: DrawScope.() -> Unit) { drawContext.transform.translate(x, y); block(); drawContext.transform.translate(-x, -y) }

/** The last totals rolled, oldest on the left. */
private fun DrawScope.dhTrail(s: DiceHiLoState, r: Rect, ink: TextMeasurer, dp: Float) {
    val t = s.trail; if (t.isEmpty()) return; val size = minOf(r.height, r.width / 14f); val n = t.size
    t.forEachIndexed { i, v -> val c = Offset(r.right - size / 2 - (n - 1 - i) * size * 1.08f, r.center.y); val prev = t.getOrNull(i - 1)
        val col = if (prev == null) Color(0xFF3A5AA8) else if (v > prev) DhHigh else if (v < prev) DhLow else Color(0xFF8A93A6)
        drawRoundRect(Color.Black.copy(alpha = .3f), Offset(c.x - size * .46f, c.y - size * .42f + 2 * dp), Size(size * .92f, size * .84f), CornerRadius(size * .2f))
        drawRoundRect(col, Offset(c.x - size * .46f, c.y - size * .42f), Size(size * .92f, size * .84f), CornerRadius(size * .2f), alpha = .4f + .6f * (i + 1f) / n)
        val m = ink.measure("$v", TextStyle(Color.White, fontSize = (size * .42f / density).sp / fontScale, fontWeight = FontWeight.Black)); drawText(m, topLeft = c - Offset(m.size.width / 2f, m.size.height / 2f)) }
}

private fun DrawScope.dhSeats(s: DiceHiLoState, at: Offset, ink: TextMeasurer, dp: Float) {
    for (p in 0 until s.people) { val c = Offset(at.x + p * 72 * dp, at.y); val on = p == s.seat
        if (on) drawCircle(DhSeat[p].copy(alpha = .45f), 21 * dp, c); drawFace(p, c, 16 * dp, if (on) Mood.HAPPY else Mood.CALM)
        val m = ink.measure("${s.chipsBy[p]}", TextStyle(Color.White, fontSize = (12 * dp / density).sp / fontScale, fontWeight = FontWeight.Black)); duel2pRimmed(m, Offset(c.x + 20 * dp, c.y - m.size.height / 2f), Color.White, Color(0xFF0A1028), 1.1f * dp) }
}

private fun dhWords(s: DiceHiLoState) = "Dice Hi-Lo. ${s.chips} chips. " + if (s.step == DiceHiLoStep.RUN) "Total ${s.total}. Higher pays ${DiceHiLo.pays(s.total, 1)}, lower pays ${DiceHiLo.pays(s.total, -1)}. Pot ${s.pot}." else "Choose a stake and roll."

// ==================== HOW TO PLAY ====================

private fun DrawScope.dhGuideCloth() { drawRoundRect(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF2B4C8C), Color(0xFF0E1C40)), Offset(size.width * .4f, size.height * .3f), size.maxDimension * .8f), size = size, cornerRadius = CornerRadius(size.height * .08f)) }

internal val DiceHiLoGuide = listOf(
    GuidePage("Two dice, one total", "Roll two dice: the total runs from 2 to 12. Seven comes up most; 2 and 12 least.", 3.0f) { t, ink ->
        dhGuideCloth(); val c = Offset(size.width * .5f, size.height * .5f); val r = size.height * .42f
        dhWheel(c, r, dhAngle(7) - 360f * (1 - parlourEase(t, .2f, 1.6f)), DiceHiLoState(1, seed = 1), 0, 0f, t, ink, size.width / 300f)
    },
    GuidePage("Higher or lower?", "Guess whether the next total is higher or lower. The same total loses.", 3.0f) { t, ink ->
        dhGuideCloth(); val c = Offset(size.width * .5f, size.height * .5f); val r = size.height * .42f; val s = DiceHiLoState(1, seed = 1, step = DiceHiLoStep.RUN, dice = listOf(2, 3))
        dhWheel(c, r, dhAngle(5), s, if (t % 3f < 1.5f) 1 else -1, 0f, t, ink, size.width / 300f)
    },
    GuidePage("Rarer pays more", "Each guess pays by its chance: after a 5, higher pays ×1.36 and lower ×5.91. Right guesses multiply the pot.", 3.4f) { t, ink ->
        dhGuideCloth(); clothWords("×1.36", Offset(size.width * .3f, size.height * .4f), size.width * .1f, DhHigh, ink); clothWords("×5.91", Offset(size.width * .7f, size.height * .4f), size.width * .1f, DhLow, ink)
        val k = parlourEase(t, .6f, 1.8f); clothWords("25 → ${(25 * (1 + k * .36f)).toInt()}", Offset(size.width * .5f, size.height * .75f), size.width * .08f, DhGold, ink)
    },
    GuidePage("Cash out any time", "Bank the pot before a wrong guess takes it. Play chips only: the house lends 500 if you run out.", 3.0f) { t, ink ->
        dhGuideCloth(); val k = parlourHump(parlourEase(t, .3f, 1.3f)); for (i in 0..4) drawChip(Offset(size.width * (.3f + i * .1f), size.height * (.55f - k * .1f * (i % 2))), size.height * .12f, listOf(5, 25, 100, 500, 25)[i], ink)
        clothWords("Cash out", Offset(size.width * .5f, size.height * .2f), size.width * .09f, DhGold, ink)
    }
)

/** The wheel with two dice in the hub. */
internal fun DrawScope.diceHiLoCover(ink: TextMeasurer) {
    val u = minOf(size.width, size.height); val c = center; val r = u * .42f
    dhWheel(c, r, dhAngle(8), DiceHiLoState(1, seed = 1, step = DiceHiLoStep.RUN, dice = listOf(4, 4)), 0, 0f, .3f, ink, u / 300f)
    for (i in 0..1) drawDie(c + Offset((i - .5f) * r * .3f, 0f), r * .24f, restingDie(listOf(3, 5)[i]))
}
