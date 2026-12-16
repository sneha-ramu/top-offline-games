package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.SlowMotionVideo
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.dp
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

// ==================== LOOK ====================

/** Sizes of the cradle in world units: the frame is wide enough for a 45 degree swing. */
private class CradleLay(size: Size, rig: CradleRig) {
    val half = rig.pivot(rig.count - 1) + rig.length * .74f + rig.radius + .35f
    val w = half * 2 + 1.0f; val h = rig.length + rig.radius + 2.35f
    val u = min(size.width / w, size.height * .80f / h)
    val origin = Offset(size.width / 2, (size.height * .80f - h * u) / 2 + .85f * u)
    fun p(x: Float, y: Float) = origin + Offset(x * u, y * u)
    val baseTop = rig.length + rig.radius + .42f
}

/** A ball of the chosen material, lit from the upper left, with the room and the desk reflected in it. */
internal fun DrawScope.drawCradleBall(c: Offset, r: Float, m: CradleMaterial, dark: Boolean) {
    val circle = Path().apply { addOval(Rect(c, r)) }
    when (m) {
        CradleMaterial.STEEL -> {
            drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFDFEFF), Color(0xFFB8C1CE), Color(0xFF5A6370), Color(0xFF2E343D)), c - Offset(r * .35f, r * .45f), r * 1.7f), r, c)
            clipPath(circle) {
                // The desk and the room bent across the lower half, with a crisp horizon.
                val hz = c.y + r * .12f
                drawRect(Brush.verticalGradient(listOf(if (dark) Color(0xFF2B2440) else Color(0xFF6B5A4A), if (dark) Color(0xFF7A6E9A) else Color(0xFFC9B8A2)), hz, c.y + r), Offset(c.x - r, hz), Size(r * 2, r), alpha = .75f)
                drawOval(Color.White.copy(alpha = .35f), Offset(c.x - r * 1.1f, hz - r * .07f), Size(r * 2.2f, r * .14f))
                drawRect(Brush.verticalGradient(listOf(if (dark) Color(0xFF9AA6D6) else Color(0xFFE7F2FF), Color.Transparent), c.y - r, hz), Offset(c.x - r, c.y - r), Size(r * 2, hz - c.y + r), alpha = .55f)
            }
            drawCircle(Color.Black.copy(alpha = .35f), r * .97f, c, style = Stroke(r * .06f))
        }
        CradleMaterial.GLASS -> {
            drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0x33DFF8FF), Color(0x5598DDF0), Color(0xAA3A8FB0)), c - Offset(r * .2f, r * .25f), r * 1.2f), r, c)
            // Light gathered by the glass on its far, lower side.
            drawArc(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White, Color(0x00FFFFFF)), c + Offset(r * .3f, r * .45f), r * .8f), 20f, 120f, true, c - Offset(r * .78f, r * .78f), Size(r * 1.56f, r * 1.56f), alpha = .55f)
            drawCircle(Color(0xFFBFF3FF), r * .96f, c, style = Stroke(r * .07f), alpha = .8f)
            drawCircle(Color(0xFF1F6F8F), r, c, style = Stroke(r * .03f), alpha = .6f)
        }
        CradleMaterial.WOOD -> {
            drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFF2C590), Color(0xFFC07E45), Color(0xFF7A4520), Color(0xFF4A2810)), c - Offset(r * .35f, r * .45f), r * 1.75f), r, c)
            clipPath(circle) { for (k in -3..3) drawArc(Color(0xFF5A3010).copy(alpha = .28f), 200f, 140f, false, Offset(c.x - r * (1.6f + k * .25f), c.y - r * .2f + k * r * .32f), Size(r * (3.2f + k * .5f), r * 1.2f), style = Stroke(r * .05f)) }
        }
    }
    val hl = c - Offset(r * .38f, r * .42f)
    drawOval(Color.White.copy(alpha = if (m == CradleMaterial.WOOD) .55f else .95f), hl - Offset(r * .26f, r * .16f), Size(r * .52f, r * .32f))
    drawCircle(Color.White.copy(alpha = .8f), r * .07f, c + Offset(r * .42f, r * .38f))
}

/** The polished wooden base with the balls' soft shadows and a faint reflection, and the chrome frame on it. */
private fun DrawScope.drawCradle(rig: CradleRig, lay: CradleLay, dark: Boolean, glint: FloatArray, hint: Int, pulse: Float) {
    val u = lay.u; val r = rig.radius * u; val half = lay.half; val bt = lay.baseTop
    // Contact shadow of the whole cradle on the world.
    drawOval(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.Black.copy(alpha = .35f), Color.Transparent), lay.p(0f, bt + .95f), half * u * 1.2f), lay.p(-half - .8f, bt + .55f), Size((half + .8f) * 2 * u, .9f * u))
    // The base: a top face seen a little from above and a front face.
    val top = Rect(lay.p(-half - .5f, bt - .38f), lay.p(half + .5f, bt + .12f))
    val wood = if (dark) listOf(Color(0xFF5E3A28), Color(0xFF3E2416), Color(0xFF26150C)) else listOf(Color(0xFF9A6440), Color(0xFF6E4126), Color(0xFF4A2A16))
    drawRoundRect(Brush.verticalGradient(listOf(wood[1], wood[2]), top.bottom, top.bottom + .5f * u), Offset(top.left, top.bottom - .1f * u), Size(top.width, .6f * u), CornerRadius(.18f * u))
    drawRoundRect(Brush.verticalGradient(listOf(lerp(wood[0], Color.White, .18f), wood[0], wood[1]), top.top, top.bottom), top.topLeft, top.size, CornerRadius(.2f * u))
    for (k in 0..4) drawLine(wood[2].copy(alpha = .25f), Offset(top.left + .3f * u, top.top + top.height * (.25f + k * .14f)), Offset(top.right - .3f * u, top.top + top.height * (.22f + k * .15f)), .02f * u)
    drawLine(Color.White.copy(alpha = .4f), Offset(top.left + .25f * u, top.top + .05f * u), Offset(top.right - .25f * u, top.top + .05f * u), .03f * u, StrokeCap.Round)
    // Each ball's shadow on the base: sharper and darker when it hangs low, soft when it swings up.
    for (i in 0 until rig.count) { val x = rig.x(i); val lift = (rig.length - rig.y(i)) / rig.length; val c = lay.p(x - .1f, bt - .14f)
        drawOval(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.Black.copy(alpha = .45f * (1f - lift * 2.2f).coerceIn(.15f, 1f)), Color.Transparent), c, r * (1.1f + lift * 2f)), c - Offset(r * (1.1f + lift * 2f), r * .32f), Size(r * (2.2f + lift * 4f), r * .64f))
        if (rig.material == CradleMaterial.GLASS) drawCircle(Color.White.copy(alpha = .35f * (1f - lift * 2f).coerceIn(0f, 1f)), r * .28f, c + Offset(r * .2f, 0f)) }
    // The frame: back bar a little higher than the front one, so the strings make a V.
    val chrome = Brush.horizontalGradient(listOf(Color(0xFF6E7684), Color(0xFFF3F6FA), Color(0xFF9AA3B0), Color(0xFF59616E)))
    val back = -.38f; val legW = .16f * u
    for (s in listOf(-1f, 1f)) {
        val bx = s * (half - .05f) * .985f
        drawLine(Color(0xFF8C95A3), lay.p(bx, back), lay.p(bx, bt - .3f), legW * .8f, StrokeCap.Round)
    }
    drawLine(Color(0xFF9AA3B0), lay.p(-half * .985f, back), lay.p(half * .985f, back), legW * .7f, StrokeCap.Round)
    for (i in 0 until rig.count) drawLine(if (dark) Color(0xFF8E96A8) else Color(0xFF9AA0AA), lay.p(rig.pivot(i) * .985f, back), lay.p(rig.x(i), rig.y(i) - rig.radius * .92f), .022f * u)
    // Faint reflections of the balls in the polished top.
    for (i in 0 until rig.count) { val c = lay.p(rig.x(i), bt + (bt - rig.y(i)) * .18f - .1f); scale(1f, -.22f, c) { drawCircle(Color.White.copy(alpha = .10f), r * .9f, c) } }
    for (i in 0 until rig.count) {
        val c = lay.p(rig.x(i), rig.y(i))
        drawCradleBall(c, r, rig.material, dark)
        if (i == hint) drawCircle(Look.Honey, r * (1.15f + .08f * pulse), c, style = Stroke(r * .14f), alpha = .6f + .4f * pulse)
    }
    for (i in 0 until rig.count) drawLine(if (dark) Color(0xFFC8CED8) else Color(0xFF7D8590), lay.p(rig.pivot(i), 0f), lay.p(rig.x(i), rig.y(i) - rig.radius * .92f), .026f * u)
    for (s in listOf(-1f, 1f)) { val fx = s * half; drawLine(Color.Black.copy(alpha = .25f), lay.p(fx + .06f, .05f), lay.p(fx + .06f, bt - .1f), legW * 1.1f, StrokeCap.Round); drawLine(chrome, lay.p(fx, 0f), lay.p(fx, bt - .12f), legW, StrokeCap.Round) }
    drawLine(Color.Black.copy(alpha = .2f), lay.p(-half, .06f), lay.p(half, .06f), legW, StrokeCap.Round)
    drawLine(Brush.verticalGradient(listOf(Color(0xFFF7FAFD), Color(0xFF7B8491)), lay.p(0f, -.08f).y, lay.p(0f, .08f).y), lay.p(-half, 0f), lay.p(half, 0f), legW, StrokeCap.Round)
    for (s in listOf(-1f, 1f)) drawCircle(Color(0xFFE9EDF2), legW * .75f, lay.p(s * half, 0f))
    // A tiny bright glint where two balls just met.
    for (i in 0 until rig.count - 1) if (glint[i] > 0f) { val c = (lay.p(rig.x(i), rig.y(i)) + lay.p(rig.x(i + 1), rig.y(i + 1))) / 2f; val a = glint[i]
        drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White.copy(alpha = a), Color.Transparent), c, r * .9f), r * .9f, c)
        drawLine(Color.White, c - Offset(0f, r * .55f * a), c + Offset(0f, r * .55f * a), r * .05f, alpha = a); drawLine(Color.White, c - Offset(r * .35f * a, 0f), c + Offset(r * .35f * a, 0f), r * .05f, alpha = a) }
}

// ==================== SCREEN ====================

@Composable
internal fun NewtonCradleGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { NewtonCradleBoard(game, state, store, endless) }
}

@Composable
private fun NewtonCradleBoard(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val best = remember(session) { store.statsFor(game).bestScore }
    val saved = rememberSavedGame<CradleState>(store, game.id, session) { it.isUsable && it.endless == endless && (endless || it.level == level && !Cradle.won(it)) }
    var now by remember(session) { mutableStateOf(saved ?: Cradle.new(level, endless, Random.nextInt(1, 1_000_000))) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val dark = Look.dark
    val clock = remember(session) { GameClock() }; val rig = remember(session, now.balls) { CradleRig(now.balls, now.material) }
    val glint = remember(session, now.balls) { FloatArray(now.balls) }; var frame by remember(session) { mutableLongStateOf(0L) }
    var hint by remember(session) { mutableStateOf<String?>(null) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    val voice = remember(session) { CalmVoice(store, 30_000_000L) }; val rng = remember(session) { Random(3) }
    LaunchedEffect(hint) { if (hint != null) { delay(9000); hint = null } }
    LaunchedEffect(now.slow) { clock.pace = if (now.slow) .3f else 1f }
    fun shout(s: String) { scope.launch { cheer = s; delay(1300); if (cheer == s) cheer = null } }

    fun goalReached() {
        val s = Cradle.advance(now); now = s; hint = null
        store.playClip("calm_goal.wav", 0, .6f); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        if (Cradle.won(s)) { finished = true; shout("Perfectly swung!"); scope.launch { delay(1200); store.recordVaultWin(game, s.clicks, "Level $level done!", Cradle.stars(s)) } }
        else { store.updateVaultBestScore(game, s.done); shout("Next: ${Cradle.goalText(s)}") }
    }
    fun hear() {
        for (c in rig.clicks) {
            val m = rig.material.word
            voice.play(voice.pick("cradle_$m", 3, rng), if (rig.material == CradleMaterial.WOOD) rng.nextInt(-1, 2) else 0, .25f + .75f * c.strength, force = true)
            glint[c.at.coerceIn(0, glint.size - 1)] = .4f + .6f * c.strength
            if (!finished) { now = Cradle.click(now, rig.lifted, rig.sinceTouch); if (Cradle.goalDone(now)) goalReached() }
        }
        rig.clicks.clear()
    }
    RunClock(clock, alive = state.activeOutcome == null, onFrame = { dt -> hear(); for (i in glint.indices) glint[i] = (glint[i] - dt * 5f).coerceAtLeast(0f); rig.settle(); frame = clock.frame; if (rig.stir < .003f && glint.all { it == 0f } && hint == null) clock.pause() }) { rig.step(1f / clock.hz) }

    GameTable(
        ratio = { wide -> if (wide) 1.55f else 1.22f },
        top = { m, _ ->
            if (endless) GoalCard(m, "Endless  ·  ${Cradle.goalText(now)}", Cradle.valueText(now), now.progress / now.target.toFloat(), "${now.done}", "done") { CalmPacePills(now.pace) { p -> store.playTap(); now = Cradle.pick(now.copy(pace = p), Random.nextInt(7)); hint = null } }
            else GoalCard(m, "Level $level  ·  ${Cradle.goalText(now)}", Cradle.valueText(now), now.progress / now.target.toFloat(), grouped(now.clicks), if (now.clicks == 1) "click" else "clicks")
        },
        tools = { m, wide ->
            ToolGrid(m, wide,
                { ToolTile(it, Icons.Rounded.Lightbulb, "Hint", ready = !finished) { store.playTap(); hint = Cradle.hint(now); if (!endless) now = now.copy(hints = now.hints + 1); clock.go() } },
                { ToolTile(it, Icons.Rounded.SlowMotionVideo, "Slow", active = now.slow) { store.playTap(); now = now.copy(slow = !now.slow) } },
                { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !finished) })
        }
    ) { _ ->
        val hintBall = if (hint == null) -1 else when (now.goal) { CradleGoal.LIFT -> now.need - 1; CradleGoal.MATERIAL -> if (now.material.ordinal == now.need) 0 else -1; else -> 0 }
        Box(Modifier.fillMaxSize()) {
            Canvas(
                Modifier.fillMaxSize().semantics { contentDescription = "A cradle of ${now.balls} ${now.material.word} balls. Drag a ball outwards and let go." }
                    .pointerInput(session, now.balls) {
                        awaitPointerEventScope {
                            var picked = -1; var downAt = Offset.Zero; var lastT = 0L
                            while (true) {
                                val e = awaitPointerEvent(); val ch = e.changes.firstOrNull() ?: continue
                                val lay = CradleLay(Size(size.width.toFloat(), size.height.toFloat()), rig)
                                val wx = (ch.position.x - lay.origin.x) / lay.u; val wy = (ch.position.y - lay.origin.y) / lay.u
                                if (ch.changedToDown()) { clock.go(); picked = rig.hit(wx, wy) ?: -1; downAt = ch.position; lastT = ch.uptimeMillis; if (picked >= 0) { ch.consume(); store.playClip("cradle_lift.wav", 0, .6f) } }
                                else if (ch.pressed && picked >= 0) {
                                    if (!rig.holding && (ch.position - downAt).getDistance() > lay.u * .12f) { rig.grab(picked, if (picked < (rig.count - 1) / 2f) true else if (picked > (rig.count - 1) / 2f) false else ch.position.x < downAt.x); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                                    if (rig.holding) rig.drag(wx, wy, ((ch.uptimeMillis - lastT) / 1000f).coerceAtLeast(1f / 120f))
                                    lastT = ch.uptimeMillis; ch.consume()
                                } else if (!ch.pressed && picked >= 0) { rig.letGo(); picked = -1; clock.go() }
                            }
                        }
                    }
            ) { frame; drawCradle(rig, CradleLay(size, rig), dark, glint, hintBall, .5f + .5f * sin(rig.angle[0] + clock.time * 6f)) }
            CalmPicker(CradleMaterial.entries.map { it.word.replaceFirstChar { c -> c.uppercase() } }, now.material.ordinal, Modifier.align(Alignment.BottomCenter).widthIn(max = 360.dp).fillMaxWidth(.92f),
                onPick = { i -> store.playTap(); val m = CradleMaterial.entries[i]; rig.material = m; now = now.copy(material = m); voice.play("cradle_${m.word}_1.wav", 0, .5f, force = true) }) { i, on -> drawCradleBall(center, size.minDimension * .42f, CradleMaterial.entries[i], dark) }
            Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
            CalmHintCard(hint) { hint = null }
        }
    }
}

// ==================== COVER AND GUIDE ====================

private fun DrawScope.cradleDemo(angles: List<Float>, m: CradleMaterial = CradleMaterial.STEEL, hint: Int = -1, t: Float = 0f) {
    val rig = CradleRig(angles.size, m); angles.forEachIndexed { i, a -> rig.angle[i] = a }
    drawCradle(rig, CradleLay(Size(size.width, size.height * 1.2f), rig), Look.dark, FloatArray(angles.size), hint, .5f + .5f * sin(t * 6f))
}

internal val NewtonCradleCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    val u = min(size.width * .86f, size.height * .86f)
    translate((size.width - u) / 2f, (size.height - u) / 2f + u * .06f) { val s = Size(u, u); val rig = CradleRig(5, CradleMaterial.STEEL); rig.angle[0] = -.6f
        drawCradle(rig, CradleLay(Size(s.width, s.height * 1.15f), rig), false, FloatArray(5), -1, 0f) }
}

internal val NewtonCradleGuide = arcadeGuide(
    GuidePage("Pull a ball and let go", "Drag a ball out to the side and let it fall. The push runs through the row and out of the far end.", 3.2f) { t, _ ->
        val pull = -.55f * calmEase(t, .2f, 1.0f); val swing = if (t < 1.2f) pull else { val k = t - 1.2f; if (k < .4f) pull * cradleCos01(k / .4f) else 0f }
        val out = if (t > 1.6f) .55f * sin(((t - 1.6f) / 1.6f).coerceIn(0f, 1f) * kotlin.math.PI.toFloat()) else 0f
        cradleDemo(listOf(swing, 0f, 0f, 0f, out), t = t)
        if (t < 1.25f) { val rig = CradleRig(5, CradleMaterial.STEEL); rig.angle[0] = swing; val lay = CradleLay(Size(size.width, size.height * 1.2f), rig); drawFinger(lay.p(rig.x(0), rig.y(0)) + Offset(lay.u * .2f, lay.u * .3f), lay.u * 1.2f, 1f, true) }
    },
    GuidePage("Lift two or three", "Drag an inner ball and the balls beside it come along. Two in, two out.", 3.2f) { t, _ ->
        val a = if (t < 1.4f) -.5f * calmEase(t, .2f, 1f) else 0f; val out = if (t > 1.5f) .5f * sin(((t - 1.5f) / 1.5f).coerceIn(0f, 1f) * kotlin.math.PI.toFloat()) else 0f
        cradleDemo(listOf(a, a, 0f, out, out), hint = 1, t = t)
    },
    GuidePage("Steel, glass or wood", "Each ball sounds and swings in its own way. Wood settles soon; steel goes on and on.", 3f) { t, _ ->
        val m = CradleMaterial.entries[(t / 1f).toInt().coerceIn(0, 2)]; val s = sin(t * 4f); cradleDemo(listOf(if (s < 0) s * .4f else 0f, 0f, 0f, 0f, if (s > 0) s * .4f else 0f), m, t = t)
    },
    GuidePage("Small calm goals", "Each level asks for a few clicks in some way. Slow shows every knock gently.", 3f) { t, _ ->
        val s = sin(t * 1.4f); cradleDemo(listOf(if (s < 0) s * .45f else 0f, if (s < 0) s * .45f else 0f, 0f, if (s > 0) s * .45f else 0f, if (s > 0) s * .45f else 0f), CradleMaterial.GLASS, t = t)
    }
)

private fun cradleCos01(k: Float) = kotlin.math.cos(k.coerceIn(0f, 1f) * kotlin.math.PI.toFloat() / 2f)
