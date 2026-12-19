package com.topgames.ui.games

import com.topgames.ui.SafeBrush
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private const val MathTugPi = PI.toFloat()
private val MathTugBlue = Color(0xFF2F6FE0)
private val MathTugRed = Color(0xFFE0453A)
private enum class MathTugStage { READY, COUNT, PLAY, SPLASH }

/** A chalkboard with four answers at each player's end and the playground in the middle. */
private class MathTugLayout(val size: Size, val two: Boolean) {
    val lying = size.width > size.height * 1.1f
    val panels: List<Rect>; val yard: Rect
    init {
        val w = size.width; val h = size.height
        // Lying down: the yard across the top, both boards upright below it, side by side.
        if (lying) { val top = h * .44f; val split = if (two) w * .5f else w * .64f; panels = listOf(Rect(0f, top, split, h), Rect(split, top, w, h)); yard = Rect(0f, 0f, w, top) }
        else if (two) { panels = listOf(Rect(0f, h * .68f, w, h), Rect(0f, 0f, w, h * .32f)); yard = Rect(0f, h * .32f, w, h * .68f) }
        else { panels = listOf(Rect(0f, h * .58f, w, h), Rect(0f, 0f, w, h * .17f)); yard = Rect(0f, h * .17f, w, h * .58f) }
    }
    /** Only the far player in two-player upright play reads their board turned round. */
    fun turn(who: Int) = if (two && !lying && who == 1) 180f else 0f
    /** The panel as its player sees it: its size once turned to face them. */
    fun frame(who: Int): Size { val p = panels[who]; return Size(p.width, p.height) }
    /** A point on the screen in player [who]'s panel, measured from the panel's top left as they see it. */
    fun local(who: Int, p: Offset): Offset {
        val c = panels[who].center; val v = p - c; val a = -turn(who) * MathTugPi / 180f
        val r = Offset(v.x * cos(a) - v.y * sin(a), v.x * sin(a) + v.y * cos(a)); val f = frame(who)
        return r + Offset(f.width / 2, f.height / 2)
    }
    /** Inside a panel frame: the board, the level chip and the four answer tiles. */
    fun board(f: Size, full: Boolean) = if (full) Rect(0f, 0f, f.width, f.height * .4f) else Rect(0f, 0f, f.width, f.height)
    fun chip(f: Size, density: Float) = Rect(10f * density, 8f * density, 10f * density + min(f.width * .5f, 150f * density), 8f * density + 34f * density)
    fun tiles(f: Size, density: Float): List<Rect> {
        val g = 8f * density; val top = f.height * .4f + g; val w = (f.width - g * 3) / 2; val h = (f.height - top - g * 2) / 2
        return List(4) { i -> Rect(g + (i % 2) * (w + g), top + (i / 2) * (h + g), g + (i % 2) * (w + g) + w, top + (i / 2) * (h + g) + h) }
    }
    val pool get() = Offset(yard.center.x, yard.top + yard.height * .7f)
    val reach get() = min(yard.width * .36f, yard.height * 1.2f)
    val kidTall get() = min(yard.height * .5f, yard.width * .2f)
}

private class MathTugScene {
    var clock = 0f; var rope = 0f; var shown = 0f; var stageAt = 0f; var splashBy = -1
    val wrongAt = floatArrayOf(-9f, -9f); val rightAt = floatArrayOf(-9f, -9f); val hold = floatArrayOf(0f, 0f); var botNext = 0f; var botPick = -1; var botShowAt = -9f; var botWasRight = true
    var shout = ""; var shoutAt = -9f; var shoutColour = Color.White; val shake = IntArray(2) { -1 }; val press = IntArray(2) { -1 }; val motes = Motes(140)
}

@Composable
internal fun MathTugGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { MathTugClub(game, state, store, endless) }
}

@Composable
private fun MathTugClub(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<DuoSave<MathTugState>>(store, game.id, session) { d -> d.solo == null || d.solo.endless == endless && (endless || d.solo.level == level) && d.solo.winner < 0 && d.solo.kinds.size == 2 && d.solo.asked.size == 2 }
    var solo by remember(session) { mutableStateOf(saved?.solo ?: MathTugState(level, endless, seed = Random.nextInt(1, 1_000_000))) }
    var duo by remember(session) { mutableStateOf(saved?.duo ?: MathTugState(1, true, true, kinds = listOf(0, 0), seed = Random.nextInt(1, 1_000_000))) }
    var two by remember(session) { mutableStateOf(saved?.two ?: false) }; var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { DuoSave(solo, duo, two) }
    val header = BotSkillLevel.fromId(state.config.botSkillId).ordinal
    key(two) {
        MathTugYard(game, store, if (two) duo else solo, { if (two) duo = it else solo = it }, header, two, endless, finished, state.dailyModeActive, onTwo = { if (it != two) { store.playTap(); two = it } }) { s ->
            if (two || endless) { val n = MathTug.next(s); if (!two) store.updateVaultBestScore(game, n.won * 100); if (two) duo = n else solo = n }
            else { finished = true; if (s.winner == 0) store.recordVaultWin(game, 100 + level * 12 + s.right[0] * 4 - s.wrong[0] * 6, "Super sums!", MathTug.stars(s)) else store.recordVaultLoss(game, "Pulled into the pool", "Pick easier sums with the button on your board, or take a breath before each answer") }
        }
    }
}

@Composable
private fun MathTugYard(game: VaultGame, store: TopGamesStore, now: MathTugState, set: (MathTugState) -> Unit, header: Int, two: Boolean, endless: Boolean, finished: Boolean, daily: Boolean, onTwo: (Boolean) -> Unit, onEnd: (MathTugState) -> Unit) {
    val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer()
    val scene = remember { MathTugScene().also { it.rope = now.rope; it.shown = now.rope } }; val clock = remember { SportClock(1f / 120f) }
    var stage by remember { mutableStateOf(MathTugStage.READY) }; var cheer by remember { mutableStateOf<String?>(null) }; var over by remember { mutableStateOf(false) }
    val latest by rememberUpdatedState(now)
    val strength = now.level + if (endless) now.won else 0
    val rng = remember { Random(now.seed) }
    LaunchedEffect(Unit) { if (now.winner >= 0) { delay(300); onEnd(now) } }
    fun name(who: Int) = if (two) (if (who == 0) "Blue" else "Red") else if (who == 0) "You" else "The computer"
    fun shout(t: String, col: Color) { scene.shout = t; scene.shoutAt = scene.clock; scene.shoutColour = col }
    fun botWait() = MathTug.botTime(latest.kind(0), strength, header) * (.75f + .5f * rng.nextFloat())

    fun begin() { stage = MathTugStage.COUNT; scene.stageAt = scene.clock; shout("Ready…", Color(0xFFFFE6B0)); store.playTap() }

    fun reply(who: Int, pick: Int) {
        val c = scene; if (stage != MathTugStage.PLAY || c.hold[who] > 0f) return
        val (s, right) = MathTug.answer(latest, who, pick); set(s); c.rope = s.rope
        if (right) { c.rightAt[who] = c.clock; store.playClip("mathtug_right.wav", 0, .55f); store.playClip("tug_creak.wav", rng.nextInt(-2, 3), .3f); if (two || who == 0) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
        else { c.wrongAt[who] = c.clock; c.hold[who] = MathTug.HOLD; store.playClip("mathtug_wrong.wav", 0, .5f) }
        val by = MathTug.pulled(s)
        if (by >= 0) {
            stage = MathTugStage.SPLASH; c.stageAt = c.clock; c.splashBy = by
            val p = MathTug.point(s, by); set(p)
            shout(if (two) "${name(by)} pulls!" else if (by == 0) "Splash!" else "Splash!", if (by == 0) MathTugBlue.lit(.45f) else MathTugRed.lit(.4f))
            store.playClip("tug_splash.wav", 0, .7f); store.playClip(if (by == 0 || two) "crowd_cheer.wav" else "crowd_ooh.wav", gain = .45f); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            if (p.winner >= 0) over = true
        }
    }

    SportLoop(clock, !finished) { dt ->
        val c = scene; c.clock += dt; c.motes.step(dt); for (i in 0..1) c.hold[i] = max(0f, c.hold[i] - dt)
        c.shown += (c.rope - c.shown) * min(1f, dt * 7f)
        when (stage) {
            MathTugStage.COUNT -> if (c.clock - c.stageAt > 1.1f) { stage = MathTugStage.PLAY; shout("Pull!", Color(0xFFFFD23F)); store.playClip("ref_whistle.wav", 0, .5f); c.botNext = c.clock + botWait() }
            MathTugStage.PLAY -> if (!two && c.clock >= c.botNext && c.hold[1] <= 0f) {
                // The computer chalks its answer: usually right, sometimes not.
                val q = MathTug.sum(latest.seed, 1, latest.asked[1], latest.kind(1)); val ok = rng.nextFloat() < MathTug.botRight(strength, header)
                val pick = if (ok) q.answer else q.choices.first { it != q.answer }
                c.botPick = pick; c.botShowAt = c.clock; c.botWasRight = ok; store.playClip("mathtug_chalk.wav", 0, .35f)
                reply(1, pick); c.botNext = c.clock + botWait() + if (ok) 0f else MathTug.HOLD
            }
            MathTugStage.SPLASH -> {
                val k = c.clock - c.stageAt
                if (k in .55f..0.6f && c.motes.busy.not()) { val p = c.splashBy; repeat(36) { val a = -MathTugPi * (.1f + .8f * c.motes.rng.nextFloat()); val sp = .5f + c.motes.rng.nextFloat() * .9f; c.motes.add((if (p == 0) .12f else -.12f), 0f, cos(a) * sp, sin(a) * sp, .012f + c.motes.rng.nextFloat() * .018f, 1.1f, if (it % 4 == 0) Color.White else Color(0xFF7CC8F2), pull = 2.2f) } }
                if (k > 2.4f && !over) { c.rope = 0f; c.splashBy = -1; stage = MathTugStage.COUNT; c.stageAt = c.clock; shout("Pull ${latest.mine + latest.theirs + 1}", Color(0xFFFFE6B0)) }
            }
            MathTugStage.READY -> {}
        }
    }
    LaunchedEffect(over) {
        if (!over) return@LaunchedEffect
        delay(2600); val fin = latest
        if (fin.winner == 0 || two) store.playEffect(FoleyEffect.SUGAR_WIN)
        if (two || endless) { cheer = if (two) "${name(fin.winner)} wins the match!" else if (fin.winner == 0) "You win the match!" else "The computer wins"; delay(1700); cheer = null; onEnd(fin); scene.rope = 0f; scene.splashBy = -1; over = false; stage = MathTugStage.READY }
        else onEnd(fin)
    }

    SportTable(
        top = { m, _ ->
            DuoCard(m, if (two) "Two players  ·  Best of 3 pulls" else if (endless) "Endless  ·  Best of 3 pulls" else "Level ${now.level}  ·  Best of 3 pulls",
                Side(if (two) "Blue" else "You", "${now.mine}", scene.splashBy == 0, MathTugBlue) { if (two || endless) PartyWins(now.won) },
                Side(if (two) "Red" else "Computer", "${now.theirs}", scene.splashBy == 1, MathTugRed) { if (two || endless) PartyWins(now.lost) })
        },
        tools = { m, wide -> DuoTools(m, wide, two, { if (stage == MathTugStage.READY) onTwo(it) }, if (daily || two) null else { mm -> EndlessTool(mm, store, game.id, endless, !finished && stage == MathTugStage.READY) }) }, slim = .5f, broad = 1.7f
    ) { _ ->
        Box(Modifier.fillMaxSize()) {
            val dark = Look.dark
            Spacer(Modifier.fillMaxSize().drawWithCache { val lay = MathTugLayout(size, two); val pic = bake(size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1)) { drawMathTugYard(lay, dark) }; onDrawBehind { drawImage(pic) } })
            Canvas(Modifier.fillMaxSize().semantics { contentDescription = "Maths tug of war. Your sum: ${MathTug.sum(now.seed, 0, now.asked[0], now.kind(0)).text}. Pulls ${now.mine} to ${now.theirs}" }
                .arcadeKeys { key, down ->
                    // On a computer: keys 1 to 4 pick the answers, in reading order.
                    val i = when (key) { Key.One, Key.NumPad1 -> 0; Key.Two, Key.NumPad2 -> 1; Key.Three, Key.NumPad3 -> 2; Key.Four, Key.NumPad4 -> 3; Key.Spacebar, Key.Enter -> -2; else -> -1 }
                    if (i == -1) false else { if (down) { if (stage == MathTugStage.READY && !finished && !over) begin() else if (i >= 0) { val q = MathTug.sum(latest.seed, 0, latest.asked[0], latest.kind(0)); scene.press[0] = i; reply(0, q.choices[i]) } }; true }
                }
                .pointerInput(two) {
                    awaitPointerEventScope {
                        while (true) {
                            val e = awaitPointerEvent(); val lay = MathTugLayout(Size(size.width.toFloat(), size.height.toFloat()), two)
                            for (ch in e.changes) {
                                if (!(ch.pressed && !ch.previousPressed)) continue
                                ch.consume()
                                val who = (0..1).firstOrNull { lay.panels[it].contains(ch.position) && (two || it == 0) } ?: continue
                                val p = lay.local(who, ch.position); val f = lay.frame(who)
                                if (lay.chip(f, density).inflate(6f * density).contains(p) && (stage == MathTugStage.READY || stage == MathTugStage.SPLASH)) {
                                    var s = MathTug.setKind(latest, who, latest.kinds[who] + 1); if (!two) s = MathTug.setKind(s, 1, s.kinds[0]); set(s); store.playClip("mathtug_chalk.wav", 2, .4f); continue
                                }
                                if (stage == MathTugStage.READY && !finished && !over) { begin(); continue }
                                val t = lay.tiles(f, density).indexOfFirst { it.contains(p) }
                                if (t >= 0) { val q = MathTug.sum(latest.seed, who, latest.asked[who], latest.kind(who)); scene.press[who] = t; reply(who, q.choices[t]) }
                            }
                        }
                    }
                }) {
                clock.frame; val lay = MathTugLayout(size, two)
                drawMathTugPlay(lay, scene, now, stage, two, ink)
            }
            Cheer(cheer)
        }
    }
}

// ==================== DRAWING ====================

/** Grass, a little paddling pool, the two chalk marks and a fence: drawn once and kept. */
private fun DrawScope.drawMathTugYard(lay: MathTugLayout, dark: Boolean) {
    val y = lay.yard; val rad = CornerRadius(26.dp.toPx())
    drawRoundRect(Color.Black.copy(alpha = .22f), Offset(0f, 6.dp.toPx()), size, rad)
    drawRoundRect(if (dark) Color(0xFF3C3050) else Color(0xFFB98A5A), Offset.Zero, size, rad)
    clipRect(y.left, y.top, y.right, y.bottom) {
        val horizon = y.top + y.height * .36f
        drawRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF1E2650), Color(0xFF5A4A80)) else listOf(Color(0xFF7CC8F2), Color(0xFFD8F0FF)), y.top, horizon), y.topLeft, Size(y.width, horizon - y.top))
        if (dark) for (i in 0 until 24) drawCircle(Color.White.copy(alpha = .4f + .4f * scatter(i, 2)), (.8f + scatter(i, 3)) * density, Offset(y.left + y.width * scatter(i, 4), y.top + (horizon - y.top) * scatter(i, 5)))
        // Trees and a fence behind the grass.
        for (i in 0 until 7) { val x = y.left + y.width * (i + .5f) / 7f; val r = y.height * (.1f + .04f * scatter(i, 6)); drawCircle(if (dark) Color(0xFF2A4A3A) else Color(0xFF5DAA5A), r, Offset(x, horizon - r * .4f)) }
        drawRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF2E5A3A), Color(0xFF1E3E2A)) else listOf(Color(0xFF8BD06A), Color(0xFF5DAA4A)), horizon, y.bottom), Offset(y.left, horizon), Size(y.width, y.bottom - horizon))
        val fence = horizon + 2 * density
        for (i in 0..(y.width / (14 * density)).toInt()) { val x = y.left + i * 14 * density; drawRoundRect(if (dark) Color(0xFFB8A8C8) else Color(0xFFFFFFFF), Offset(x, fence - 16 * density), Size(8 * density, 18 * density), CornerRadius(3 * density)) }
        drawRect(if (dark) Color(0xFFB8A8C8) else Color.White, Offset(y.left, fence - 10 * density), Size(y.width, 3 * density))
        for (i in 0 until 50) drawLine(Color(0xFF3E8A3A).copy(alpha = .5f), Offset(y.left + y.width * scatter(i, 8), horizon + (y.bottom - horizon) * scatter(i, 9)), Offset(y.left + y.width * scatter(i, 8) + 2 * density, horizon + (y.bottom - horizon) * scatter(i, 9) - 5 * density), 1.4f * density)
        // The paddling pool.
        val p = lay.pool; val pw = lay.reach * .5f; val ph = y.height * .14f
        drawOval(Color.Black.copy(alpha = .18f), Offset(p.x - pw, p.y - ph + ph * .3f), Size(pw * 2, ph * 2))
        drawOval(Brush.verticalGradient(listOf(Color(0xFFFF8FB0), Color(0xFFE0507A)), p.y - ph, p.y + ph), Offset(p.x - pw, p.y - ph), Size(pw * 2, ph * 2))
        drawOval(SafeBrush.radialGradient(listOf(Color(0xFFAEE6FF), Color(0xFF3AA8E8)), p, pw), Offset(p.x - pw * .84f, p.y - ph * .7f), Size(pw * 1.68f, ph * 1.4f))
        for (k in 0 until 3) drawArc(Color.White.copy(alpha = .5f), 200f + k * 20f, 60f, false, Offset(p.x - pw * (.3f + .15f * k), p.y - ph * (.3f + .1f * k)), Size(pw * (.6f + .3f * k), ph * (.6f + .2f * k)), style = Stroke(1.5f * density))
        // The chalk marks: pull the flag past yours.
        for (s in listOf(-1f, 1f)) { val x = p.x + s * lay.reach * .62f; drawLine(Color.White.copy(alpha = .85f), Offset(x, horizon + (y.bottom - horizon) * .15f), Offset(x, y.bottom - 4 * density), 4 * density, StrokeCap.Round) }
    }
    // Chalkboards with wooden frames.
    for (who in 0..1) { val r = lay.panels[who]; val m = 6.dp.toPx()
        drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFC8925A), Color(0xFF8A5A30)), r.top, r.bottom), Offset(r.left + m * .5f, r.top + m * .5f), Size(r.width - m, r.height - m), CornerRadius(18.dp.toPx())) }
}

/** The kids, the rope, the flag, splashes and both boards: every frame. */
private fun DrawScope.drawMathTugPlay(lay: MathTugLayout, c: MathTugScene, s: MathTugState, stage: MathTugStage, two: Boolean, ink: TextMeasurer) {
    val y = lay.yard; val t = c.clock; val p = lay.pool; val reach = lay.reach; val kt = lay.kidTall
    val rope = c.shown; val off = -rope * reach * .24f
    val k = t - c.stageAt; val splash = if (stage == MathTugStage.SPLASH) c.splashBy else -1
    val ropeY = p.y - kt * .55f
    clipRect(y.left, y.top, y.right, y.bottom) {
        // The rope and its flag.
        val ends = listOf(p.x - reach * 1.26f + off, p.x + reach * 1.26f + off)
        drawLine(Color.Black.copy(alpha = .2f), Offset(ends[0], ropeY + kt * .5f), Offset(ends[1], ropeY + kt * .5f), 6 * density)
        val sag = if (splash >= 0) 0f else kt * .05f * (1f - MathTug.strain(s))
        val rp = Path().apply { moveTo(ends[0], ropeY); quadraticTo(p.x + off, ropeY + sag, ends[1], ropeY) }
        drawPath(rp, Color(0xFFC8A060), style = Stroke(7 * density, cap = StrokeCap.Round)); drawPath(rp, Color(0xFF8A6A3A), style = Stroke(7 * density, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4 * density, 5 * density))))
        val fx = p.x + off; val flap = sin(t * 9f) * 4 * density
        drawPath(Path().apply { moveTo(fx, ropeY); lineTo(fx - 9 * density + flap, ropeY + 26 * density); lineTo(fx + 9 * density + flap, ropeY + 26 * density); close() }, Color(0xFFFFD23F))
        drawCircle(Color(0xFFE0453A), 4 * density, Offset(fx, ropeY))
        // Two kids a side, leaning back; the losers tumble into the pool.
        for (who in 0..1) {
            val face = if (who == 0) 1f else -1f; val team = if (who == 0) MathTugBlue else MathTugRed
            val pullAge = t - c.rightAt[who]
            val slipAge = t - c.wrongAt[who]
            val pulling = pullAge < .35f
            val slipping = slipAge < .45f
            val effort = sin(MathTugPi * (pullAge / .35f).coerceIn(0f, 1f))
            val slip = sin(MathTugPi * (slipAge / .45f).coerceIn(0f, 1f))
            for (i in 0..1) {
                var x = p.x - face * reach * (.57f + .38f * i) + off
                var footY = p.y + kt * .16f + i * kt * .025f
                var lean = 10f + 5f * abs(rope) + 5f * effort - 11f * slip
                var mood = if (pulling) 1 else if (slipping) 3 else 0
                if (splash >= 0) {
                    if (who == splash) {
                        mood = 2
                        lean *= 1f - glide(k, 0f, .2f)
                        footY -= abs(sin(k * 7f)) * kt * .12f * (1f - glide(k, 1.2f, 2f))
                    } else {
                        val fall = glide(k, i * .09f, .62f + i * .09f)
                        x += face * reach * (.23f + .12f * i) * fall
                        mood = 3
                        footY += kt * (.1f * fall - .12f * sin(MathTugPi * fall))
                        lean += (-64f - lean) * fall
                    }
                }
                drawMathTugKid(Offset(x, footY), kt * (1f - .08f * i), face, team, who * 2 + i, lean, t + i * .7f, mood, ropeY)
            }
        }
        c.motes.each { m -> drawCircle(m.color.copy(alpha = 1f - m.k), m.r * reach * 2f, Offset(p.x + m.x * reach * 2f, p.y + m.y * reach)) }
    }
    // Boards.
    for (who in 0..1) {
        val panel = lay.panels[who]; val f = lay.frame(who); val full = two || who == 0
        withTransform({ rotate(lay.turn(who), panel.center); translate(panel.center.x - f.width / 2, panel.center.y - f.height / 2) }) {
            drawMathTugBoard(lay, c, s, who, f, full, stage, two, ink)
        }
    }
    val big = min(y.width, y.height) * .156f
    drawShout(ink, c.shout, t - c.shoutAt, Offset(y.center.x, y.top + y.height * .152f), big, c.shoutColour, 1.2f)
}

/** One player's chalkboard: the sum, the level chip and four wooden answer tiles. */
private fun DrawScope.drawMathTugBoard(lay: MathTugLayout, c: MathTugScene, s: MathTugState, who: Int, f: Size, full: Boolean, stage: MathTugStage, two: Boolean, ink: TextMeasurer) {
    val m = 10.dp.toPx(); val t = c.clock; val b = lay.board(f, full); val slate = Rect(b.left + m, b.top + m, b.right - m, b.bottom - m * .4f)
    val shakeX = if (t - c.wrongAt[who] < .35f) sin((t - c.wrongAt[who]) * 60f) * 5 * density else 0f
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF2E4A3A), Color(0xFF223828)), slate.top, slate.bottom), slate.topLeft, slate.size, CornerRadius(10.dp.toPx()))
    for (i in 0 until 14) drawCircle(Color.White.copy(alpha = .04f), (8f + 14f * scatter(i, 51)) * density, Offset(slate.left + slate.width * scatter(i, 52), slate.top + slate.height * scatter(i, 53)))
    val q = MathTug.sum(s.seed, who, s.asked[who], s.kind(who))
    val team = if (who == 0) MathTugBlue else MathTugRed
    val chip = lay.chip(f, density).translate(0f, 0f)
    val canPick = stage == MathTugStage.READY || stage == MathTugStage.SPLASH
    if (full || !two) {
        // The level chip: what kind of sums this player gets.
        if (full) { drawRoundRect(team.copy(alpha = if (canPick) 1f else .55f), chip.topLeft + Offset(m * .4f, m * .4f), chip.size, CornerRadius(17.dp.toPx())); boardWords(ink, s.kind(who).label + if (canPick) "  ▸" else "", chip.center + Offset(m * .4f, m * .4f), 13f, Color.White, FontWeight.Bold) }
    }
    val words = when (stage) { MathTugStage.READY -> if (full) "Tap to start" else "Ready"; else -> "${q.text} = ?" }
    // Full boards keep the words under the level chip, so the two never meet.
    // A short board puts the words beside the chip instead.
    val under = chip.bottom + m * .4f; val room = (slate.bottom - under) / density; val beside = full && room < 34f
    val wideSlate = slate.width > slate.height * 2.6f
    val big = if (beside) min(30f, slate.height / density * .36f) else if (full) min(40f, room * .62f) else min(26f, slate.height / density * (if (wideSlate) .42f else .2f))
    val at = if (beside) Offset((chip.right + m * .4f + slate.right) / 2f + shakeX, slate.center.y)
        else Offset(slate.center.x + shakeX, if (full) (under + slate.bottom) / 2f else slate.center.y)
    boardWords(ink, words, at, big, Color(0xFFF6F2E6), FontWeight.Black)
    if (!full) {
        // The computer's board: it chalks its answer and ticks or crosses it.
        val k = t - c.botShowAt
        // A wide board has its label and answer either side of the sum; a tall one stacks them.
        val markAt = if (wideSlate) Offset(slate.right - 46.dp.toPx(), slate.center.y) else Offset(slate.center.x, slate.center.y + slate.height * .2f)
        val labelAt = if (wideSlate) Offset(slate.left + 52.dp.toPx(), slate.center.y) else Offset(slate.center.x, slate.top + 22.dp.toPx())
        if (k in 0f..0.9f && c.botPick >= 0) boardWords(ink, if (c.botWasRight) "✓ ${c.botPick}" else "✗ ${c.botPick}", markAt, 18f, if (c.botWasRight) Color(0xFF9CF09A) else Color(0xFFFF9A8A), FontWeight.Black)
        boardWords(ink, s.kind(1).label, labelAt, 13f, Color.White.copy(alpha = .7f), FontWeight.Bold)
        return
    }
    if (t - c.rightAt[who] < .5f) boardWords(ink, "✓", Offset(slate.right - 26.dp.toPx(), slate.top + 22.dp.toPx()), 26f, Color(0xFF9CF09A))
    // Answer tiles.
    val tiles = lay.tiles(f, density); val held = c.hold[who] > 0f || stage != MathTugStage.PLAY
    for ((i, r) in tiles.withIndex()) {
        val pressed = c.press[who] == i && t - max(c.rightAt[who], c.wrongAt[who]) < .15f; val sink = if (pressed) 3 * density else 0f
        val wrong = t - c.wrongAt[who] < .5f && c.press[who] == i
        val col = if (wrong) Color(0xFFE88A7A) else if (held) Color(0xFFCBB89A) else Color(0xFFF4D9A8)
        drawRoundRect(Color.Black.copy(alpha = .25f), r.topLeft + Offset(0f, 4 * density), r.size, CornerRadius(14.dp.toPx()))
        drawRoundRect(Brush.verticalGradient(listOf(col.lit(.2f), col, col.lit(-.12f)), r.top + sink, r.bottom + sink), r.topLeft + Offset(0f, sink), r.size, CornerRadius(14.dp.toPx()))
        drawRoundRect(Color.White.copy(alpha = .5f), r.topLeft + Offset(r.width * .05f, r.height * .08f + sink), Size(r.width * .9f, r.height * .25f), CornerRadius(10.dp.toPx()))
        if (stage != MathTugStage.READY) boardWords(ink, "${q.choices[i]}", r.center + Offset(0f, sink), min(30f, r.height / density * .45f), Color(0xFF4A2A14).copy(alpha = if (held) .5f else 1f), FontWeight.Black)
    }
}

/**
 * A child side on, leaning back on the rope. [mood]: 0 steady, 1 a big heave, 2 cheering, 3 stumbling forwards.
 * [lean] in degrees, back from the rope; [ropeY] is the height of the rope, which the hands hold.
 */
private fun DrawScope.drawMathTugKid(foot: Offset, h: Float, face: Float, team: Color, n: Int, lean: Float, t: Float, mood: Int, ropeY: Float) {
    val skin = listOf(Color(0xFFF2C7A0), Color(0xFFC98B5E), Color(0xFF8A5A3A), Color(0xFFF0C8A8))[n % 4]; val hair = listOf(Color(0xFF5A3A1E), Color(0xFF1E1410), Color(0xFFE0B050), Color(0xFF8A3A1E))[n % 4]
    drawOval(Color.Black.copy(alpha = .2f), Offset(foot.x - h * .2f, foot.y - h * .03f), Size(h * .4f, h * .06f))
    val a = face * lean * MathTugPi / 180f
    fun up(d: Float, side: Float = 0f) = Offset(foot.x + sin(a) * d * h * -1f + face * side * h, foot.y - cos(a) * d * h)
    val hip = up(.42f); val neck = up(.78f); val head = up(.92f)
    // Legs braced: front foot forwards.
    val front = Offset(foot.x + face * h * .14f, foot.y); val back = Offset(foot.x - face * h * .06f, foot.y)
    for (q in listOf(back, front)) {
        val denim = if (q == front) Color(0xFF385278) else Color(0xFF243453)
        val knee = (hip + q) * .5f + Offset(face * h * (if (q == front) .09f else .04f), 0f)
        drawLine(denim, hip, knee, h * .1f, StrokeCap.Round)
        drawLine(denim, knee, q, h * .075f, StrokeCap.Round)
        drawLine(Color(0xFF242739), q - Offset(face * h * .025f, 0f), q + Offset(face * h * .09f, 0f), h * .064f, StrokeCap.Round)
    }
    // Body.
    drawLine(team, hip, neck, h * .2f, StrokeCap.Round); drawLine(Color.White.copy(alpha = .6f), Offset((hip.x + neck.x) / 2 - h * .06f, (hip.y + neck.y) / 2), Offset((hip.x + neck.x) / 2 + h * .06f, (hip.y + neck.y) / 2), h * .03f)
    // Arms: on the rope, or up in the air to cheer.
    val sh = up(.72f)
    // The grip travels with the rope while the shoulders rock back on each pull.
    for (side in listOf(-1f, 1f)) {
        val hand = when {
            mood == 2 -> sh + Offset(side * h * (.21f + sin(t * 12f) * .04f), -h * .25f)
            lean < -6f -> sh + Offset(face * h * .26f, side * h * .18f)
            else -> Offset(foot.x + face * h * (.15f + side * .065f), ropeY)
        }
        val elbow = (sh + hand) * .5f + Offset(-face * h * .026f, h * (.09f + side * .032f))
        drawLine(team.lit(side * .12f), sh, elbow, h * .087f, StrokeCap.Round)
        drawLine(skin.lit(side * .1f), elbow, hand, h * .066f, StrokeCap.Round)
        drawCircle(skin.lit(-.14f), h * .058f, hand)
        drawCircle(skin, h * .047f, hand - Offset(0f, h * .01f))
    }
    // Head with hair, eye and mouth.
    val hr = h * .13f
    drawCircle(SafeBrush.radialGradient(listOf(skin.lit(.15f), skin, skin.lit(-.15f)), head - Offset(hr * .3f, hr * .3f), hr * 1.4f), hr, head)
    drawArc(hair, 180f + (if (face > 0) -20f else 20f), 200f, true, head - Offset(hr * 1.05f, hr * 1.1f), Size(hr * 2.1f, hr * 1.6f))
    if (n % 2 == 1) drawCircle(hair, hr * .4f, head + Offset(-face * hr * 1.05f, -hr * .1f))
    val eye = head + Offset(face * hr * .45f, -hr * .05f)
    if (mood == 1) drawLine(Color(0xFF241A16), eye - Offset(hr * .15f, hr * .08f), eye + Offset(hr * .15f, 0f), hr * .14f, StrokeCap.Round)
    else { drawCircle(Color.White, hr * .25f, eye); drawCircle(Color(0xFF241A16), hr * .13f, eye + Offset(face * hr * .06f, 0f)) }
    val mouth = head + Offset(face * hr * .55f, hr * .45f)
    when (mood) { 2 -> drawArc(Color(0xFF7A2A20), 0f, 180f, true, mouth - Offset(hr * .25f, hr * .15f), Size(hr * .5f, hr * .4f)); 3 -> drawCircle(Color(0xFF7A2A20), hr * .14f, mouth); 1 -> drawLine(Color(0xFF7A2A20), mouth - Offset(hr * .2f, 0f), mouth + Offset(hr * .15f, 0f), hr * .12f, StrokeCap.Round)
        else -> drawArc(Color(0xFF7A2A20), 20f, 140f, false, mouth - Offset(hr * .2f, hr * .15f), Size(hr * .4f, hr * .25f), style = Stroke(hr * .1f, cap = StrokeCap.Round)) }
    drawCircle(Color(0xFFFF8A8A).copy(alpha = .4f), hr * .2f, head + Offset(face * hr * .2f, hr * .35f))
}

// ==================== HOW TO PLAY AND COVER ====================

private fun DrawScope.mathTugMoment(t: Float, ink: TextMeasurer, s: MathTugState, stage: MathTugStage, setUp: (MathTugScene) -> Unit) {
    val c = MathTugScene(); c.clock = t; c.rope = s.rope; c.shown = s.rope; setUp(c); val lay = MathTugLayout(size, true); drawMathTugYard(lay, Look.dark); drawMathTugPlay(lay, c, s, stage, true, ink)
}

internal val MathTugGuide = listOf(
    GuidePage("Answer to pull", "Tap the right answer on your board. Every right answer pulls the rope towards you.", 3f) { t, ink ->
        val s = MathTugState(1, two = true, seed = 7, rope = .2f * glide(t, 1f, 1.3f)); mathTugMoment(t, ink, s, MathTugStage.PLAY) { c -> c.rightAt[0] = if (t > 1f) 1f else -9f }
        val lay = MathTugLayout(size, true); val f = lay.frame(0); val q = MathTug.sum(7, 0, 0, MathTugKind.ADD10); val i = q.choices.indexOf(q.answer); val tile = lay.tiles(f, density)[i]
        drawFinger(lay.panels[0].center - Offset(f.width / 2, f.height / 2) + tile.center, size.height * .09f, 1f, t in .8f..1.1f)
    },
    GuidePage("Your own sums", "Each board has its own button: Add to 10 for little ones, Big sums for grown ups. Pick before a pull.", 3f) { t, ink ->
        mathTugMoment(t, ink, MathTugState(1, two = true, seed = 3, kinds = listOf(if (t % 3f < 1.5f) 0 else 1, 5)), MathTugStage.READY) { }
    },
    GuidePage("Careful, not quick", "A wrong answer lets the rope slip back and holds your board for a moment.", 2.6f) { t, ink ->
        mathTugMoment(t, ink, MathTugState(1, two = true, seed = 9, rope = -.1f), MathTugStage.PLAY) { c -> c.wrongAt[0] = 1f; c.press[0] = 1; c.hold[0] = if (t in 1f..1.7f) 1f else 0f }
    },
    GuidePage("Into the pool!", "Pull the flag past your chalk mark and the others splash into the pool. Two pulls win.", 3f) { t, ink ->
        mathTugMoment(t, ink, MathTugState(1, two = true, seed = 4, rope = 1f, mine = 1), MathTugStage.SPLASH) { c -> c.splashBy = 0; c.stageAt = 0f; if (t > .6f) repeat(30) { i -> c.motes.add(-.12f + (i % 5) * .03f, 0f, cos(-1.2f - i * .05f) * .8f, sin(-.6f - i * .08f) * .9f, .015f, 1f, Color(0xFF7CC8F2)) }; c.motes.step(min(t - .6f, .9f).coerceAtLeast(0f)) }
    }
)

internal fun DrawScope.drawMathTugCover() {
    val h = min(size.width, size.height) * .9f; val c = center
    drawCircle(Brush.verticalGradient(listOf(Color(0xFF7CC8F2), Color(0xFF8BD06A)), c.y - h / 2, c.y + h / 2), h * .5f, c)
    clipRect(c.x - h / 2, c.y - h / 2, c.x + h / 2, c.y + h / 2) {
        drawRect(Color(0xFF5DAA4A), Offset(c.x - h / 2, c.y + h * .12f), Size(h, h * .4f))
        val ropeY = c.y + h * .02f
        drawLine(Color(0xFFC8A060), Offset(c.x - h * .5f, ropeY), Offset(c.x + h * .5f, ropeY), h * .025f)
        drawMathTugKid(Offset(c.x - h * .28f, c.y + h * .3f), h * .42f, 1f, MathTugBlue, 0, 26f, 0f, 1, ropeY)
        drawMathTugKid(Offset(c.x + h * .28f, c.y + h * .3f), h * .42f, -1f, MathTugRed, 1, 22f, 0f, 3, ropeY)
        val chalk = Rect(c.x - h * .2f, c.y - h * .4f, c.x + h * .2f, c.y - h * .18f)
        drawRoundRect(Color(0xFF8A5A30), chalk.topLeft - Offset(h * .015f, h * .015f), Size(chalk.width + h * .03f, chalk.height + h * .03f), CornerRadius(h * .03f))
        drawRoundRect(Color(0xFF2E4A3A), chalk.topLeft, chalk.size, CornerRadius(h * .02f))
        // A plus, a times and an equals in chalk, without words.
        val m = chalk.center; val s = h * .035f
        drawLine(Color.White, m - Offset(h * .12f + s, 0f), m - Offset(h * .12f - s, 0f), h * .012f, StrokeCap.Round); drawLine(Color.White, m - Offset(h * .12f, s), m - Offset(h * .12f, -s), h * .012f, StrokeCap.Round)
        drawLine(Color.White, m - Offset(s, s), m + Offset(s, s), h * .012f, StrokeCap.Round); drawLine(Color.White, m - Offset(s, -s), m + Offset(s, -s), h * .012f, StrokeCap.Round)
        drawLine(Color.White, m + Offset(h * .12f - s, -s * .4f), m + Offset(h * .12f + s, -s * .4f), h * .012f, StrokeCap.Round); drawLine(Color.White, m + Offset(h * .12f - s, s * .4f), m + Offset(h * .12f + s, s * .4f), h * .012f, StrokeCap.Round)
    }
    drawCircle(Color.White.copy(alpha = .85f), h * .5f, c, style = Stroke(h * .022f))
}
