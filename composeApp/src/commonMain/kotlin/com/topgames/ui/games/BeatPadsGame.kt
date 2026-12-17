package com.topgames.ui.games

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.graphicsLayer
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
import androidx.compose.ui.unit.Dp
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.games.BeatPads
import com.topgames.core.games.BeatPadsSaved
import com.topgames.core.games.BeatPadsState
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

// Beat Pads: a little studio box with sixteen rubber pads, a glowing screen and a sixteen-step loop.
// Lessons write a groove on the screen to copy (later ones hide a part to find by ear); Free jam keeps your own beats.

// ==================== LOOK ====================

/** Drums coral, more drums pink, bass blue, keys mint: each row of pads has its own light, and its own word on every pad. */
private val BeatPadsGlow = listOf(Color(0xFFFF8A5C), Color(0xFFFF5FA8), Color(0xFF55A8FF), Color(0xFF39D9A4))
private val BeatPadsLcd = Color(0xFF8DF7DA)

private object BeatPadsBody {
    val top get() = if (Look.dark) Color(0xFF33343F) else Color(0xFFF6F2EC)
    val low get() = if (Look.dark) Color(0xFF1A1B22) else Color(0xFFD9D2C9)
    val edge get() = if (Look.dark) Color(0xFF4C4E5E) else Color(0xFFFFFFFF)
    val well get() = if (Look.dark) Color(0xFF101117) else Color(0xFF2B2A30)
    val label get() = if (Look.dark) Color(0xFFC9C3D6) else Color(0xFF6E6470)
}

/** The box itself: a soft plastic body with a bright rim, four screws and a speaker grille. */
private fun DrawScope.drawBeatPadsBox(t: Float, beat: Float) {
    val r = CornerRadius(26.dp.toPx())
    drawRoundRect(Brush.verticalGradient(listOf(BeatPadsBody.top, BeatPadsBody.low)), cornerRadius = r)
    drawRoundRect(Brush.verticalGradient(listOf(BeatPadsBody.edge.copy(alpha = .9f), Color.Transparent), 0f, 40.dp.toPx()), cornerRadius = r, style = Stroke(2.dp.toPx()))
    drawRoundRect(Color.Black.copy(alpha = .25f), cornerRadius = r, style = Stroke(1.dp.toPx()))
    val s = 9.dp.toPx()
    for (c in listOf(Offset(s * 1.4f, s * 1.4f), Offset(size.width - s * 1.4f, s * 1.4f), Offset(s * 1.4f, size.height - s * 1.4f), Offset(size.width - s * 1.4f, size.height - s * 1.4f))) {
        drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFE6E3EA), Color(0xFF7D7A86)), c - Offset(s * .15f, s * .15f), s * .5f), s * .42f, c)
        drawLine(Color(0xFF5A5763), c - Offset(s * .25f, -s * .1f), c + Offset(s * .25f, -s * .1f), s * .1f)
    }
}

/** One rubber pad: a soft dark well, the pad lit from inside in its row's colour, a bright flash and a ring when it sounds. */
private fun DrawScope.drawBeatPad(color: Color, glow: Float, age: Float, selected: Boolean, down: Float, beat: Float) {
    val r = CornerRadius(size.minDimension * .2f); val inset = size.minDimension * .04f
    drawRoundRect(Color.Black.copy(alpha = .35f), Offset(0f, inset * .9f), Size(size.width, size.height), r)
    drawRoundRect(BeatPadsBody.well, cornerRadius = r)
    val o = Offset(inset, inset * (1f + down * .6f)); val sz = Size(size.width - inset * 2, size.height - inset * 2.2f)
    val base = lerp(Color(0xFF2E2C36), color, .26f + .14f * beat)
    drawRoundRect(Brush.verticalGradient(listOf(lerp(base, Color.White, .1f), base, lerp(base, Color.Black, .25f)), o.y, o.y + sz.height), o, sz, CornerRadius(r.x * .85f))
    if (glow > .01f) {
        val c = o + Offset(sz.width / 2, sz.height / 2)
        drawRoundRect(SafeBrush.radialGradient(listOf(lerp(color, Color.White, .55f).copy(alpha = glow), color.copy(alpha = glow * .85f), color.copy(alpha = glow * .25f)), c, sz.maxDimension * .75f), o, sz, CornerRadius(r.x * .85f))
    }
    // Soft rubber sheen and a fine lip.
    drawRoundRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = .16f), Color.Transparent), o.y, o.y + sz.height * .5f), o + Offset(sz.width * .06f, sz.height * .04f), Size(sz.width * .88f, sz.height * .4f), CornerRadius(r.x * .7f))
    drawRoundRect(lerp(color, Color.White, .3f).copy(alpha = .25f + .5f * glow), o, sz, CornerRadius(r.x * .85f), style = Stroke(size.minDimension * .018f))
    if (age < .5f) { val k = age / .5f; val c = o + Offset(sz.width / 2, sz.height / 2)
        drawRoundRect(color.copy(alpha = (1f - k) * .7f), c - Offset(sz.width * (.5f + k * .12f), sz.height * (.5f + k * .12f)), Size(sz.width * (1f + k * .24f), sz.height * (1f + k * .24f)), CornerRadius(r.x), style = Stroke(size.minDimension * .03f * (1f - k))) }
    if (selected) {
        drawRoundRect(Color.White.copy(alpha = .9f), Offset(-inset * .2f, -inset * .2f), Size(size.width + inset * .4f, size.height + inset * .4f), CornerRadius(r.x * 1.1f), style = Stroke(size.minDimension * .035f))
        drawCircle(Color.White, size.minDimension * .045f, Offset(size.width - size.minDimension * .16f, size.minDimension * .16f))
    }
}

/** A step light: a little square well that glows in the pad's colour when on, with the playing step lit brighter. */
private fun DrawScope.drawBeatStep(color: Color, on: Boolean, here: Float, quarter: Boolean, blink: Float, lit: Float) {
    val r = CornerRadius(size.minDimension * .22f)
    drawRoundRect(Color.Black.copy(alpha = .3f), Offset(0f, size.height * .05f), size, r)
    drawRoundRect(if (quarter) Color(0xFF26252E) else Color(0xFF1C1B22), cornerRadius = r)
    val o = Offset(size.width * .1f, size.height * .1f); val sz = Size(size.width * .8f, size.height * .74f)
    if (on) {
        drawRoundRect(SafeBrush.radialGradient(listOf(lerp(color, Color.White, .5f + .3f * lit), color, lerp(color, Color.Black, .2f)), o + Offset(sz.width * .4f, sz.height * .35f), sz.maxDimension * .8f), o, sz, CornerRadius(r.x * .8f))
        drawRoundRect(Color.White.copy(alpha = .28f), o + Offset(sz.width * .1f, sz.height * .08f), Size(sz.width * .8f, sz.height * .25f), CornerRadius(r.x * .5f))
    } else drawRoundRect(Brush.verticalGradient(if (quarter) listOf(Color(0xFF4A4856), Color(0xFF383644)) else listOf(Color(0xFF3A3944), Color(0xFF2A2932)), o.y, o.y + sz.height), o, sz, CornerRadius(r.x * .8f))
    if (here > .01f) drawRoundRect(Color.White.copy(alpha = .85f * here), cornerRadius = r, style = Stroke(size.minDimension * .08f))
    if (blink > .01f) drawRoundRect(Look.Honey.copy(alpha = blink), Offset(-size.width * .06f, -size.height * .06f), Size(size.width * 1.12f, size.height * 1.12f), CornerRadius(r.x * 1.2f), style = Stroke(size.minDimension * .1f))
}

/** The glass screen: a lesson's groove to copy, written as rows of lights, or in Free jam every pad's loop and a dancing meter. */
private fun DrawScope.drawBeatScreen(s: BeatPadsState, step: Int, playing: Boolean, levels: FloatArray, ink: TextMeasurer, t: Float, blink: Pair<Int, Int>?, blinkK: Float) {
    val r = CornerRadius(14.dp.toPx())
    drawRoundRect(Color.Black.copy(alpha = .4f), Offset(0f, 2.dp.toPx()), size, r)
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF0B1A1E), Color(0xFF07262A), Color(0xFF081619))), cornerRadius = r)
    val pad = 10.dp.toPx(); val inner = Rect(pad, pad, size.width - pad, size.height - pad)
    // A big screen (tablet, computer) writes the groove bigger instead of leaving it small in the middle.
    val sc = (inner.width / 300.dp.toPx()).coerceIn(1f, 1.7f)
    val mono = TextStyle(BeatPadsLcd, fontSize = (11.dp.toPx() * sc / density / fontScale).sp, fontWeight = FontWeight.Bold)
    if (!s.endless) {
        val rows = s.tracks; val labelW = 44.dp.toPx() * sc; val rowH = min(inner.height / max(rows.size, 1), 22.dp.toPx() * sc)
        val top = inner.top + (inner.height - rowH * rows.size) / 2; val cw = (inner.width - labelW) / BeatPads.STEPS
        for ((ri, pad16) in rows.withIndex()) {
            val y = top + ri * rowH; val col = BeatPadsGlow[BeatPads.group(pad16)]; val hidden = pad16 in s.hidden
            val m = ink.measure(BeatPads.Short[pad16] + if (pad16 in 8..11) " bass" else if (pad16 >= 12) " keys" else "", mono.copy(color = col))
            drawText(m, topLeft = Offset(inner.left, y + (rowH - m.size.height) / 2))
            for (k in 0 until BeatPads.STEPS) {
                val c = Offset(inner.left + labelW + (k + .5f) * cw, y + rowH / 2); val rr = min(cw, rowH) * .32f
                val want = BeatPads.on(s.target[pad16], k); val have = BeatPads.on(s.pattern[pad16], k); val seen = !hidden || BeatPads.on(s.shown[pad16], k)
                if (k % 4 == 0) drawCircle(BeatPadsLcd.copy(alpha = .06f), rr * 1.6f, c)
                when {
                    want && seen && have -> { drawCircle(col.copy(alpha = .35f), rr * 1.6f, c); drawCircle(lerp(col, Color.White, .3f), rr, c) }
                    want && seen -> drawCircle(col, rr * .82f, c, style = Stroke(rr * .3f))
                    have && !want && !hidden -> { drawLine(Color(0xFFFF6B6B), c - Offset(rr * .7f, rr * .7f), c + Offset(rr * .7f, rr * .7f), rr * .3f, StrokeCap.Round); drawLine(Color(0xFFFF6B6B), c + Offset(rr * .7f, -rr * .7f), c - Offset(rr * .7f, -rr * .7f), rr * .3f, StrokeCap.Round) }
                    have -> drawCircle(lerp(col, Color.White, .3f), rr * .7f, c)
                    hidden -> drawCircle(BeatPadsLcd.copy(alpha = .22f), rr * .28f, c)
                    else -> drawCircle(BeatPadsLcd.copy(alpha = .14f), rr * .22f, c)
                }
                if (blink != null && blink.first == pad16 && blink.second == k && blinkK > .01f) drawCircle(Look.Honey.copy(alpha = blinkK), rr * 1.5f, c, style = Stroke(rr * .25f))
            }
            if (hidden) drawRoundRect(col.copy(alpha = .75f), Offset(inner.left - 4.dp.toPx(), y + rowH * .5f - m.size.height * .5f - 1.dp.toPx()), Size(m.size.width + 8.dp.toPx(), m.size.height + 2.dp.toPx()), CornerRadius(6.dp.toPx()),
                style = Stroke(1.2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 2.5.dp.toPx()))))
        }
        if (playing) { val x = inner.left + labelW + step * cw; drawRect(BeatPadsLcd.copy(alpha = .14f), Offset(x, top - 3.dp.toPx()), Size(cw, rowH * rows.size + 6.dp.toPx())) }
    } else {
        // Every pad's loop as tiny lights, with a meter that dances to what sounds.
        val cw = inner.width / BeatPads.STEPS; val meterH = inner.height * .42f; val gridH = inner.height - meterH - 6.dp.toPx(); val rh = gridH / BeatPads.PADS
        for (p in 0 until BeatPads.PADS) for (k in 0 until BeatPads.STEPS) if (BeatPads.on(s.pattern[p], k)) {
            val c = Offset(inner.left + (k + .5f) * cw, inner.top + (p + .5f) * rh); drawCircle(BeatPadsGlow[BeatPads.group(p)].copy(alpha = if (playing && k == step) 1f else .75f), min(cw * .3f, rh * .42f), c) }
        if (playing) drawRect(BeatPadsLcd.copy(alpha = .12f), Offset(inner.left + step * cw, inner.top), Size(cw, gridH))
        val by = inner.bottom; val bw = inner.width / BeatPads.PADS
        for (p in 0 until BeatPads.PADS) { val h = (meterH * (.06f + .94f * levels[p])).coerceAtLeast(2.dp.toPx()); val col = BeatPadsGlow[BeatPads.group(p)]
            val segs = (h / (4.dp.toPx())).toInt()
            for (q in 0 until segs) drawRoundRect(col.copy(alpha = .45f + .55f * q / max(segs, 1)), Offset(inner.left + p * bw + bw * .14f, by - (q + 1) * 4.dp.toPx()), Size(bw * .72f, 3.dp.toPx()), CornerRadius(1.dp.toPx())) }
    }
    // Glass: a faint sweep of light across the top.
    drawRoundRect(Brush.linearGradient(listOf(Color.White.copy(alpha = .10f), Color.Transparent), Offset.Zero, Offset(size.width * .5f, size.height)), cornerRadius = r)
    drawRoundRect(Color.White.copy(alpha = .12f), cornerRadius = r, style = Stroke(1.dp.toPx()))
}

// ==================== SCREEN ====================

@Composable
internal fun BeatPadsGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { BeatPadsBoard(game, state, store, endless) }
}

/** What sounds right now: when each pad last played and how loud the meter stands. Not saved, read while drawing. */
private class BeatPadsLive { val hit = FloatArray(BeatPads.PADS) { -9f }; val level = FloatArray(BeatPads.PADS); var stepAt = 0f; var stepLong = .15f }

@Composable
private fun BeatPadsBoard(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<BeatPadsState>(store, game.id, session) { it.isUsable && it.endless == endless && (endless || it.level == level && !BeatPads.matches(it)) }
    var now by remember(session) { mutableStateOf(saved ?: BeatPads.new(level, endless, Random.nextInt(1, 1_000_000))) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current
    val clock = rememberBrainClock(); val live = remember(session) { BeatPadsLive() }; val sparks = remember(session) { Sparks() }
    var playing by remember(session) { mutableStateOf(false) }; var listening by remember(session) { mutableStateOf(false) }; var rec by remember(session) { mutableStateOf(false) }
    var step by remember(session) { mutableIntStateOf(0) }
    var blink by remember(session) { mutableStateOf<Pair<Int, Int>?>(null) }; var blinkAt by remember(session) { mutableStateOf(-9f) }
    var cheer by remember(session) { mutableStateOf<String?>(null) }; var gallery by remember(session) { mutableStateOf(false) }
    val shelf = remember(session) { CalmShelf(store, "${game.id}__beats", BeatPadsSaved.serializer(), 12) }
    val ink = rememberTextMeasurer(); var boxSize by remember { mutableStateOf(Size(1f, 1f)) }
    fun shout(s: String) { scope.launch { cheer = s; delay(1500); if (cheer == s) cheer = null } }

    fun sound(pad: Int, gain: Float = 1f) {
        store.playClip(BeatPads.file(now.kit, pad), 0, (if (BeatPads.group(pad) == 0) .85f else if (BeatPads.group(pad) == 1) .75f else .8f) * gain)
        live.hit[pad] = clock.value; live.level[pad] = 1f
    }
    fun checkDone() {
        if (endless || finished || !BeatPads.matches(now)) return
        finished = true; listening = false; playing = true; shout("Groove matched!"); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        sparks.burst(Offset(boxSize.width / 2, boxSize.height * .3f), BeatPadsLcd, boxSize.width / 10f, 18, 1.1f)
        val s = now
        scope.launch { delay(250); store.playClip("beat_lesson.wav", 0, .7f); delay(2600); playing = false; store.recordVaultWin(game, BeatPads.score(s), "Lesson $level learned!", BeatPads.stars(s)) }
    }

    // The loop: steps keep their time from one clock, so a slow frame never makes the beat stumble.
    LaunchedEffect(playing, listening) {
        if (!playing && !listening) return@LaunchedEffect
        val mark = kotlin.time.TimeSource.Monotonic.markNow(); var at = 0.0; var i = 0
        while (true) {
            val s = now; val k = i % BeatPads.STEPS; val pat = if (listening) s.target else s.pattern
            for (p in 0 until BeatPads.PADS) if (BeatPads.on(pat[p], k)) sound(p, if (k % 4 == 0) 1f else .86f)
            step = k; live.stepAt = clock.value; live.stepLong = (BeatPads.stepDelayMs(s.bpm) / 1000.0).toFloat()
            if (k == BeatPads.STEPS - 1 && playing && !listening) { now = now.copy(bars = now.bars + 1); if (endless) store.updateVaultBestScore(game, now.bars) }
            at += BeatPads.stepDelayMs(s.bpm); i++
            val wait = at - mark.elapsedNow().inWholeMilliseconds
            if (wait > 0) delay(wait.toLong()) else if (wait < -400) { at = mark.elapsedNow().inWholeMilliseconds.toDouble() }
        }
    }
    LaunchedEffect(session) { while (true) { withFrameNanosCompat(); for (p in 0 until BeatPads.PADS) live.level[p] = (live.level[p] * .9f).coerceAtLeast(0f) } }

    fun hitPad(p: Int) {
        sound(p); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        val wasSelected = now.selected == p
        now = now.copy(selected = p)
        if (rec && playing && !listening) {
            val late = clock.value - live.stepAt; val k = if (late < live.stepLong / 2) step else (step + 1) % BeatPads.STEPS
            now = BeatPads.record(now, p, k); checkDone()
        } else if (!wasSelected) store.playTap()
    }
    fun toggleStep(k: Int) {
        if (finished) return
        val was = BeatPads.on(now.pattern[now.selected], k); now = BeatPads.toggle(now, now.selected, k)
        if (!was) sound(now.selected, .8f) else store.playClip("riddle_tap.wav", 0, .35f)
        if (blink?.first == now.selected && blink?.second == k) blink = null
        checkDone()
    }
    fun play() { listening = false; playing = !playing; store.playTap() }
    fun listen() { playing = false; listening = !listening; store.playTap() }
    fun hint() {
        val (n, miss) = BeatPads.hint(now); now = n; blink = miss; blinkAt = clock.value
        store.playClip("riddle_hint.wav", 0, .5f)
        if (miss == null) shout("Every step is right")
    }

    val (right, total) = BeatPads.progress(now)
    val title = if (endless) "Free jam  ·  ${BeatPads.Kits[now.kit]} kit" else "Lesson $level  ·  ${now.name}"
    val value = if (endless) (if (now.bars == 1) "1 loop played" else "${now.bars} loops played") else "$right of $total steps"
    BoxWithConstraints(Modifier.fillMaxSize().beatPadsKeys(onPad = ::hitPad, onPlay = ::play)) {
        // Short phones get a squarer box so the pads stay big enough to hit.
        val tallRatio = when { maxHeight < 660.dp -> .92f; maxHeight < 780.dp -> .78f; else -> .64f }
        GameTable(
            ratio = { wide -> if (wide) 1.5f else tallRatio },
            top = { m, _ -> GoalCard(m, title, value, if (endless) null else right / total.toFloat().coerceAtLeast(1f), "${now.bpm}", "bpm") },
            tools = { m, wide ->
                if (endless) ToolGrid(m, wide,
                    { ToolTile(it, Icons.Rounded.Album, BeatPads.Kits[now.kit]) { now = now.copy(kit = (now.kit + 1) % 3); sound(now.selected) } },
                    { ToolTile(it, Icons.Rounded.Save, "Save") { shelf.keep(session, BeatPadsSaved("Beat ${shelf.items.size + 1}", now.kit, now.bpm, now.pattern)); store.playClip("riddle_right.wav", 0, .45f); shout("Saved to My beats") } },
                    { ToolTile(it, Icons.Rounded.FolderOpen, "My beats") { store.playTap(); gallery = true } },
                    { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless) })
                else ToolGrid(m, wide,
                    { ToolTile(it, Icons.Rounded.Album, BeatPads.Kits[now.kit], ready = !finished) { now = now.copy(kit = (now.kit + 1) % 3); sound(now.selected) } },
                    { ToolTile(it, Icons.Rounded.Lightbulb, "Hint", ready = !finished) { hint() } },
                    { ToolTile(it, Icons.Rounded.Hearing, if (listening) "Stop" else "Listen", active = listening, ready = !finished) { listen() } },
                    { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !finished) })
            }
        ) { wide ->
            Box(Modifier.fillMaxSize().drawBehind { drawBeatPadsBox(clock.value, 0f) }.semantics { contentDescription = "A beat box with sixteen pads and a sixteen step loop. ${if (endless) "Free jam." else "Copy the groove on the screen."}" }) {
                val padsBlock: @Composable (Modifier) -> Unit = { m -> BeatPadsGrid(m, now, clock, live, ::hitPad) }
                val screen: @Composable (Modifier) -> Unit = { m ->
                    Canvas(m.semantics { contentDescription = if (endless) "Screen showing your loop" else "Screen showing the groove to copy: ${now.tracks.joinToString { BeatPads.Names[it] }}" }) {
                        val bk = (1f - (clock.value - blinkAt) / 3f).coerceIn(0f, 1f) * (.6f + .4f * sin(clock.value * 9f))
                        drawBeatScreen(now, step, playing || listening, live.level, ink, clock.value, blink, bk)
                    }
                }
                val transport: @Composable (Modifier, Boolean) -> Unit = { m, row -> BeatPadsTransport(m, row, now, playing, listening, rec, endless, ::play, { rec = !rec; store.playTap() }, { by -> now = BeatPads.tempo(now, by); store.playTap() }) }
                val steps: @Composable (Modifier, Dp) -> Unit = { m, h -> BeatPadsSteps(m, now, step, playing || listening, clock, live, blink, blinkAt, h, ::toggleStep) { if (!finished) { now = now.copy(pattern = now.pattern.toMutableList().also { it[now.selected] = 0 }); store.playTap() } } }
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    val compact = maxHeight < 430.dp
                    // Sideways: screen, transport and steps on the left, the pads on the right. Upright: screen, pads, steps.
                    if (wide) Row(Modifier.fillMaxSize().padding(14.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            screen(Modifier.fillMaxWidth().weight(1f))
                            transport(Modifier.fillMaxWidth().height(if (compact) 38.dp else 46.dp), true)
                            steps(Modifier.fillMaxWidth(), if (compact) 28.dp else 36.dp)
                        }
                        padsBlock(Modifier.fillMaxHeight().weight(1.05f))
                    } else Column(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = if (compact) 10.dp else 14.dp), verticalArrangement = Arrangement.spacedBy(if (compact) 7.dp else 10.dp)) {
                        Row(Modifier.fillMaxWidth().weight(if (endless) .38f else .30f), horizontalArrangement = Arrangement.spacedBy(10.dp)) { screen(Modifier.weight(1f).fillMaxHeight()); transport(Modifier.width(96.dp).fillMaxHeight(), false) }
                        padsBlock(Modifier.fillMaxWidth().weight(if (endless) .48f else .56f))
                        steps(Modifier.fillMaxWidth(), if (compact) 30.dp else 38.dp)
                    }
                }
                SparkLayer(sparks, Modifier.fillMaxSize().onSizeChanged { boxSize = Size(it.width.toFloat(), it.height.toFloat()) })
                Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
                if (!finished) Calm3Banner(if (endless) "jam" else level, if (endless) "Free jam" else "Lesson $level  ·  ${now.name}",
                    if (endless) "Tap pads to play, fill steps to loop. Save the beats you like." else if (now.hidden.isNotEmpty()) "Copy the groove. One part is hidden: tap Listen and find it by ear." else "Fill the steps so your loop matches the groove on the screen.",
                    Icons.Rounded.GraphicEq)
            }
        }
        if (gallery) CalmGallery("My beats", shelf.items, "Beats you save in Free jam wait here. Tap one to play it again.", { gallery = false }, { shelf.drop(session, it) }, { i ->
            val b = shelf.items[i]; now = now.copy(kit = b.kit, bpm = b.bpm, pattern = b.pattern); gallery = false; playing = true; store.playTap()
        }) { b -> drawBeatMini(b) }
    }
}

/** Waits one frame; a tiny helper so the meter can fall back between beats. */
private suspend fun withFrameNanosCompat() { androidx.compose.runtime.withFrameNanos { } }

/** Keys for a computer: 1 2 3 4 / Q W E R / A S D F / Z X C V play the pads, space starts and stops. */
private fun Modifier.beatPadsKeys(onPad: (Int) -> Unit, onPlay: () -> Unit): Modifier = arcadeKeys { key, down ->
    if (!down) return@arcadeKeys false
    val pads = listOf(Key.One, Key.Two, Key.Three, Key.Four, Key.Q, Key.W, Key.E, Key.R, Key.A, Key.S, Key.D, Key.F, Key.Z, Key.X, Key.C, Key.V)
    val i = pads.indexOf(key)
    when { i >= 0 -> { onPad(i); true }; key == Key.Spacebar -> { onPlay(); true }; else -> false }
}

@Composable
private fun BeatPadsGrid(modifier: Modifier, s: BeatPadsState, clock: State<Float>, live: BeatPadsLive, onHit: (Int) -> Unit) {
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val gap = (min(maxWidth.value, maxHeight.value) * .035f).dp
        val cw = (maxWidth - gap * 3) / 4; val ch = minOf(cw, (maxHeight - gap * 3) / 4); val w = minOf(cw, ch * 1.6f)
        Column(Modifier.size(w * 4 + gap * 3, ch * 4 + gap * 3), verticalArrangement = Arrangement.spacedBy(gap)) {
            for (row in 0 until 4) Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                for (col in 0 until 4) { val p = row * 4 + col; BeatPadOne(Modifier.size(w, ch), p, s.selected == p, clock, live, onHit) }
            }
        }
    }
}

@Composable
private fun BeatPadOne(modifier: Modifier, p: Int, selected: Boolean, clock: State<Float>, live: BeatPadsLive, onHit: (Int) -> Unit) {
    var down by remember { mutableStateOf(false) }; val sink by animateFloatAsState(if (down) 1f else 0f, spring(dampingRatio = .45f, stiffness = 900f))
    val color = BeatPadsGlow[BeatPads.group(p)]
    Box(modifier.graphicsLayer { val k = 1f - .06f * sink; scaleX = k; scaleY = k }
        .semantics { contentDescription = "${BeatPads.Names[p]} pad" + if (selected) ", chosen" else "" }
        .pointerInput(p) { awaitPointerEventScope { while (true) { val e = awaitPointerEvent(); val ch = e.changes.first(); if (ch.pressed && !ch.previousPressed) { down = true; onHit(p); ch.consume() } else if (!ch.pressed) down = false } } }) {
        Canvas(Modifier.fillMaxSize()) {
            val t = clock.value; val age = t - live.hit[p]; val glow = exp(-age.coerceAtLeast(0f) * 4.5f)
            drawBeatPad(color, glow, age, selected, sink, 0f)
        }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val short = maxHeight < 52.dp; val small = maxWidth < 58.dp
            val words = BeatPads.Short[p]; val size = if (small) 11.sp else 13.sp
            if (short && p >= 8) Text(androidx.compose.ui.text.buildAnnotatedString { append(words); pushStyle(androidx.compose.ui.text.SpanStyle(color = color, fontSize = 10.sp)); append(if (p < 12) " bass" else " keys"); pop() },
                Modifier.align(Alignment.BottomStart).padding(start = 7.dp, bottom = 5.dp), color = Color.White.copy(alpha = .92f), fontSize = size, lineHeight = 14.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false)
            else {
                Text(words, Modifier.align(Alignment.BottomStart).padding(start = if (small) 6.dp else 9.dp, bottom = if (short) 5.dp else 8.dp), color = Color.White.copy(alpha = .92f), fontSize = size, lineHeight = 15.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false)
                if (p >= 8) Text(if (p < 12) "bass" else "keys", Modifier.align(Alignment.TopStart).padding(start = if (small) 6.dp else 9.dp, top = 6.dp), color = color.copy(alpha = .95f), fontSize = 10.sp, lineHeight = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
            }
        }
    }
}

@Composable
private fun BeatPadsTransport(modifier: Modifier, row: Boolean, s: BeatPadsState, playing: Boolean, listening: Boolean, rec: Boolean, endless: Boolean, onPlay: () -> Unit, onRec: () -> Unit, onTempo: (Int) -> Unit) {
    val touch = remember { MutableInteractionSource() }
    val play: @Composable (Modifier) -> Unit = { m ->
        Surface(onClick = onPlay, interactionSource = touch, modifier = m.pressSink(touch).semantics { contentDescription = if (playing) "Stop the loop" else "Play your loop" },
            shape = RoundedCornerShape(if (row) 14.dp else 18.dp), color = if (playing) Color(0xFF2FBF8F) else Look.Plum, contentColor = Color.White, shadowElevation = 4.dp) {
            if (row) Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Icon(if (playing) Icons.Rounded.Stop else Icons.Rounded.PlayArrow, null, Modifier.size(24.dp)); Spacer(Modifier.width(4.dp))
                Text(if (playing) "Stop" else "Play", fontSize = 14.sp, lineHeight = 16.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false)
            } else Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Icon(if (playing) Icons.Rounded.Stop else Icons.Rounded.PlayArrow, null, Modifier.size(30.dp))
                Text(if (playing) "Stop" else "Play", fontSize = 13.sp, lineHeight = 15.sp, fontWeight = FontWeight.Black)
            }
        }
    }
    val tempo: @Composable (Modifier) -> Unit = { m ->
        Row(m.clip(RoundedCornerShape(12.dp)).background(Color(0xFF15161C)), verticalAlignment = Alignment.CenterVertically) {
            BeatPadsTiny(Icons.Rounded.Remove, "Slower") { onTempo(-4) }
            Text("${s.bpm}", Modifier.weight(1f), color = BeatPadsLcd, fontSize = 14.sp, letterSpacing = (-.3).sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            BeatPadsTiny(Icons.Rounded.Add, "Faster") { onTempo(4) }
        }
    }
    val record: @Composable (Modifier) -> Unit = { m ->
        Surface(onClick = onRec, modifier = m.semantics { contentDescription = if (rec) "Recording pad hits into the loop" else "Record pad hits into the loop" },
            shape = RoundedCornerShape(12.dp), color = if (rec) Color(0xFFE5484D) else Color(0xFF15161C), contentColor = Color.White) {
            Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Rounded.FiberManualRecord, null, Modifier.size(14.dp), tint = if (rec) Color.White else Color(0xFFE5484D)); Spacer(Modifier.width(4.dp)); Text("Rec", fontSize = 13.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false) }
        }
    }
    if (row) Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        play(Modifier.weight(1f).fillMaxHeight()); tempo(Modifier.width(100.dp).fillMaxHeight()); if (endless) record(Modifier.width(70.dp).fillMaxHeight())
    } else Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        play(Modifier.fillMaxWidth().weight(1f)); tempo(Modifier.fillMaxWidth().height(if (endless) 32.dp else 36.dp)); if (endless) record(Modifier.fillMaxWidth().height(30.dp))
    }
}

@Composable
private fun BeatPadsTiny(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) =
    Surface(onClick = onClick, modifier = Modifier.size(28.dp, 36.dp).semantics { contentDescription = label }, color = Color.Transparent, contentColor = BeatPadsLcd) { Box(contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(17.dp)) } }

@Composable
private fun BeatPadsSteps(modifier: Modifier, s: BeatPadsState, step: Int, playing: Boolean, clock: State<Float>, live: BeatPadsLive, blink: Pair<Int, Int>?, blinkAt: Float, cellH: Dp, onToggle: (Int) -> Unit, onClear: () -> Unit) {
    val color = BeatPadsGlow[BeatPads.group(s.selected)]
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(color))
            Text("${BeatPads.Names[s.selected]} steps" + if (!s.endless && s.selected in s.hidden) "  ·  by ear" else "", Modifier.padding(start = 7.dp).weight(1f), color = BeatPadsBody.label, fontSize = 13.sp, fontWeight = FontWeight.Black, maxLines = 1)
            Surface(onClick = onClear, modifier = Modifier.height(30.dp).semantics { contentDescription = "Clear the ${BeatPads.Names[s.selected]} steps" }, shape = CircleShape, color = Color(0xFF15161C), contentColor = BeatPadsLcd) {
                Row(Modifier.padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Rounded.DeleteOutline, null, Modifier.size(16.dp)); Text(" Clear", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
            }
        }
        for (r in 0 until 2) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            for (c in 0 until 8) {
                val k = r * 8 + c
                Box(Modifier.weight(1f).height(cellH).padding(start = if (c == 4) 5.dp else 0.dp).semantics { contentDescription = "Step ${k + 1}" + if (BeatPads.on(s.pattern[s.selected], k)) ", on" else ", off" }
                    .pointerInput(k, s.selected) { awaitPointerEventScope { while (true) { val e = awaitPointerEvent(); val ch = e.changes.first(); if (ch.pressed && !ch.previousPressed) { onToggle(k); ch.consume() } } } }) {
                    Canvas(Modifier.fillMaxSize()) {
                        val t = clock.value; val here = if (playing && k == step) 1f else 0f
                        val bk = if (blink != null && blink.first == s.selected && blink.second == k) (1f - (t - blinkAt) / 3f).coerceIn(0f, 1f) * (.6f + .4f * sin(t * 9f)) else 0f
                        drawBeatStep(color, BeatPads.on(s.pattern[s.selected], k), here, k % 4 == 0, bk, if (here > 0f) exp(-(t - live.stepAt) * 6f) else 0f)
                    }
                }
            }
        }
    }
}

/** A saved beat in the gallery: its loop as rows of coloured lights on the screen glass. */
private fun DrawScope.drawBeatMini(b: BeatPadsSaved) {
    drawRect(Brush.verticalGradient(listOf(Color(0xFF0B1A1E), Color(0xFF07262A))))
    val cw = size.width / 17f; val rh = size.height / 18f
    for (p in 0 until BeatPads.PADS) for (k in 0 until BeatPads.STEPS) { val c = Offset(cw * (k + 1), rh * (p + 1.5f))
        if (BeatPads.on(b.pattern[p], k)) drawCircle(BeatPadsGlow[BeatPads.group(p)], min(cw, rh) * .36f, c) else drawCircle(BeatPadsLcd.copy(alpha = .1f), min(cw, rh) * .14f, c) }
}

// ==================== COVER AND GUIDE ====================

private fun DrawScope.beatPadsDemo(t: Float, glowAt: (Int) -> Float, selected: Int = -1, steps: Int = 0, stepColor: Int = 0, here: Int = -1) {
    val side = min(size.width, size.height * .98f); val o = Offset((size.width - side) / 2, (size.height - side) / 2)
    val gap = side * .035f; val cell = (side - gap * 3) / 4
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF33343F), Color(0xFF1A1B22))), o - Offset(gap, gap), Size(side + gap * 2, side + gap * 2), CornerRadius(side * .08f))
    for (p in 0 until 16) { val x = o.x + (p % 4) * (cell + gap); val y = o.y + (p / 4) * (cell + gap)
        translate(x, y) { clipRect(0f, 0f, cell + gap, cell + gap) {
            val g = glowAt(p); drawBeatPadSized(cell, BeatPadsGlow[BeatPads.group(p)], g, if (g > .9f) 0f else 1f, p == selected) } } }
}

/** [drawBeatPad] for a pad of [cell] pixels drawn inside a larger picture. */
private fun DrawScope.drawBeatPadSized(cell: Float, color: Color, glow: Float, age: Float, selected: Boolean) {
    val r = CornerRadius(cell * .2f); val inset = cell * .04f
    drawRoundRect(Color.Black.copy(alpha = .35f), Offset(0f, inset), Size(cell, cell), r)
    drawRoundRect(Color(0xFF101117), Offset.Zero, Size(cell, cell), r)
    val base = lerp(Color(0xFF2E2C36), color, .18f)
    drawRoundRect(Brush.verticalGradient(listOf(lerp(base, Color.White, .1f), base), inset, cell), Offset(inset, inset), Size(cell - inset * 2, cell - inset * 2.2f), CornerRadius(r.x * .85f))
    if (glow > .01f) drawRoundRect(SafeBrush.radialGradient(listOf(lerp(color, Color.White, .55f).copy(alpha = glow), color.copy(alpha = glow * .8f), color.copy(alpha = glow * .2f)), Offset(cell / 2, cell / 2), cell * .75f), Offset(inset, inset), Size(cell - inset * 2, cell - inset * 2.2f), CornerRadius(r.x * .85f))
    drawRoundRect(lerp(color, Color.White, .3f).copy(alpha = .3f + .5f * glow), Offset(inset, inset), Size(cell - inset * 2, cell - inset * 2.2f), CornerRadius(r.x * .85f), style = Stroke(cell * .02f))
    if (selected) drawRoundRect(Color.White, Offset(-inset * .2f, -inset * .2f), Size(cell + inset * .4f, cell + inset * .4f), CornerRadius(r.x * 1.1f), style = Stroke(cell * .035f))
}

internal val BeatPadsCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    val side = min(size.width, size.height) * .80f
    inset((size.width - side) / 2, (size.height - side) / 2) {
        drawCircle(Color.Black.copy(alpha = .22f), side * .6f, center + Offset(side * .03f, side * .05f))
        beatPadsDemo(0f, { p -> if (p == 0 || p == 5 || p == 10 || p == 15) 1f else if (p == 6) .5f else 0f })
    }
}

internal val BeatPadsGuide = arcadeGuide(
    GuidePage("Tap the pads", "Every pad plays a sound: drums on top, bass and keys below. Play along with your fingers.", 3.2f) { t, _ ->
        val beat = ((t / 3.2f) * 8).toInt(); val order = listOf(0, 3, 1, 3, 0, 8, 1, 13)
        beatPadsDemo(t, { p -> if (order[beat % 8] == p) (1f - ((t / 3.2f * 8) % 1f)).coerceIn(0f, 1f) else 0f })
        val side = min(size.width, size.height * .98f); val o = Offset((size.width - side) / 2, (size.height - side) / 2); val cell = side / 4.1f
        val p = order[beat % 8]; drawFinger(o + Offset((p % 4 + .55f) * cell * 1.03f, (p / 4 + .65f) * cell * 1.03f), cell * .8f, 1f, (t / 3.2f * 8) % 1f < .4f)
    },
    GuidePage("Fill the steps", "Choose a pad, then light steps in the row below. Play loops them round and round.", 3.2f) { t, _ ->
        val n = (t / 3.2f * 6).toInt().coerceAtMost(4); val w = size.width * .9f; val x0 = size.width * .05f; val cw = w / 8f; val y = size.height * .4f
        for (k in 0 until 8) { val on = k % 2 == 0 && k / 2 < n
            translate(x0 + k * cw, y) { clipRect(0f, 0f, cw, cw) { drawBeatStepSized(cw * .9f, BeatPadsGlow[0], on, k == ((t * 4).toInt() % 8)) } } }
        drawFinger(Offset(x0 + (n.coerceAtMost(3) * 2 + .5f) * cw, y + cw * .7f), cw * 1.1f, 1f, (t * 2) % 1f < .5f)
    },
    GuidePage("Copy the groove", "In a lesson the screen shows the groove. Make your loop the same to learn it. Listen plays it to you.", 3.2f) { t, ink ->
        val s = BeatPads.new(3).let { s0 -> val k = (t / 3.2f * 12).toInt(); var q = s0; var n = 0; for (tr in s0.tracks) for (st in 0 until 16) if (BeatPads.on(s0.target[tr], st) && n++ < k) q = BeatPads.toggle(q, tr, st); q }
        drawBeatScreen(s, (t * 5).toInt() % 16, true, FloatArray(16), ink, t, null, 0f)
    },
    GuidePage("Jam and keep it", "Free jam has no goal. Change the kit and the tempo, record as you play, and save the beats you like.", 3.2f) { t, _ ->
        beatPadsDemo(t, { p -> val k = ((t * 2.5f + p * .37f) % 1f); if ((p * 7 + (t * 2.5f).toInt()) % 5 == 0) (1f - k) else 0f })
    }
)

private fun DrawScope.drawBeatStepSized(s: Float, color: Color, on: Boolean, here: Boolean) {
    val r = CornerRadius(s * .22f)
    drawRoundRect(Color(0xFF1C1B22), Offset.Zero, Size(s, s), r)
    if (on) drawRoundRect(SafeBrush.radialGradient(listOf(lerp(color, Color.White, .5f), color), Offset(s * .45f, s * .4f), s * .7f), Offset(s * .1f, s * .1f), Size(s * .8f, s * .74f), CornerRadius(r.x * .8f))
    else drawRoundRect(Color(0xFF33323C), Offset(s * .1f, s * .1f), Size(s * .8f, s * .74f), CornerRadius(r.x * .8f))
    if (here) drawRoundRect(Color.White.copy(alpha = .85f), Offset.Zero, Size(s, s), r, style = Stroke(s * .08f))
}
