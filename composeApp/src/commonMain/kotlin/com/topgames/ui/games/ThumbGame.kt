package com.topgames.ui.games

import com.topgames.ui.SafeBrush
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private const val ThumbPi = PI.toFloat()
private val ThumbBlue = Color(0xFF2F6FE0)
private val ThumbRed = Color(0xFFE0453A)
private val ThumbSkin = listOf(Color(0xFFF0C39B), Color(0xFFB97A52))
private enum class ThumbStage { READY, BOW, PLAY, OVER }

/** The ring in the middle, a fist at each end. Upright on a phone; lying with blue on the left when there is width. */
private class ThumbLayout(size: Size) {
    val lying = size.width > size.height * 1.1f
    val u = if (lying) min(size.width / 4.1f, size.height / 2.25f) else min(size.width / 2.25f, size.height / 4.1f)
    val c = Offset(size.width / 2, size.height / 2)
    fun at(x: Float, y: Float) = if (lying) Offset(c.x - y * u, c.y + x * u) else Offset(c.x + x * u, c.y + y * u)
    /** A slide on the screen, in ring units. */
    fun delta(d: Offset) = if (lying) Offset(d.y / u, -d.x / u) else Offset(d.x / u, d.y / u)
    /** Which side of the screen a finger is on. */
    fun side(p: Offset) = if (lying) (if (p.x < c.x) 0 else 1) else (if (p.y > c.y) 0 else 1)
    /** Degrees to turn the drawings of player [who] so they come from that player's edge. */
    fun turn(who: Int) = (if (lying) 90f else 0f) + if (who == 1) 180f else 0f
    fun facing(who: Int) = if (who == 0) (if (lying) 90f else 0f) else (if (lying) -90f else 180f)
}

private class ThumbScene {
    var bout = ThumbBout(); var clock = 0f; var since = 0f; val motes = Motes(160)
    var shout = ""; var shoutAt = -9f; var shoutColour = Color.White; var shoutFor = -1
    val landAt = floatArrayOf(-9f, -9f); var winnerOf = -1; var bow = 0f
}

@Composable
internal fun ThumbGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { ThumbClub(game, state, store, endless) }
}

@Composable
private fun ThumbClub(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<DuoSave<ThumbState>>(store, game.id, session) { d -> d.solo == null || d.solo.endless == endless && (endless || d.solo.level == level) }
    var solo by remember(session) { mutableStateOf(saved?.solo ?: ThumbState(level, endless, seed = Random.nextInt(1, 1_000_000))) }
    var duo by remember(session) { mutableStateOf(saved?.duo ?: ThumbState(1, true, true, seed = Random.nextInt(1, 1_000_000))) }
    var two by remember(session) { mutableStateOf(saved?.two ?: false) }; var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { DuoSave(solo, duo, two) }
    val header = BotSkillLevel.fromId(state.config.botSkillId).ordinal
    key(two) {
        ThumbRing(game, store, if (two) duo else solo, { if (two) duo = it else solo = it }, header, two, endless, finished, state.dailyModeActive, onTwo = { if (it != two) { store.playTap(); two = it } }) { s ->
            if (two || endless) { val n = Thumb.next(s); if (!two) store.updateVaultBestScore(game, n.won * 100); if (two) duo = n else solo = n }
            else { finished = true; if (s.winner == 0) store.recordVaultWin(game, 120 + level * 12 - s.theirs * 40, "Thumb champion!", Thumb.stars(s)) else store.recordVaultLoss(game, "Pinned down", "Slip away when their thumb rears up, then strike while it lies on the mat") }
        }
    }
}

@Composable
private fun ThumbRing(game: VaultGame, store: TopGamesStore, now: ThumbState, set: (ThumbState) -> Unit, header: Int, two: Boolean, endless: Boolean, finished: Boolean, daily: Boolean, onTwo: (Boolean) -> Unit, onEnd: (ThumbState) -> Unit) {
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer()
    val scene = remember { ThumbScene() }; val clock = remember { SportClock(Thumb.DT) }
    var stage by remember { mutableStateOf(ThumbStage.READY) }; var cheer by remember { mutableStateOf<String?>(null) }
    val latest by rememberUpdatedState(now)
    val strength = now.level + if (endless) now.won else 0
    val bot = remember(strength, header, now.bout) { ThumbBot(1, ThumbBot.mix(strength, header), Random.nextInt()) }
    LaunchedEffect(Unit) { if (now.winner >= 0) { delay(300); onEnd(now) } }
    fun name(who: Int) = if (two) (if (who == 0) "Blue" else "Red") else if (who == 0) "You" else "The computer"
    fun shout(text: String, col: Color, who: Int = -1) { scene.shout = text; scene.shoutAt = scene.clock; scene.shoutColour = col; scene.shoutFor = who }

    fun newBout() {
        scene.bout = ThumbBout(); scene.motes.clear(); scene.since = 0f; scene.winnerOf = -1; stage = ThumbStage.BOW
        shout("Bow!", Color.White); store.playClip("thumb_bell.wav", 0, .5f)
    }

    fun boutOver(by: Int) {
        val s = Thumb.point(latest, by); set(s); stage = ThumbStage.OVER; scene.since = 0f; scene.winnerOf = by
        // Confetti in the winner's colour bursts up from the pin.
        run { val b = scene.bout; val w = b.h[by]; val r = scene.motes.rng; val team = if (by == 0) ThumbBlue else ThumbRed
            repeat(60) { val a = r.nextFloat() * 2 * ThumbPi; val sp = .5f + r.nextFloat() * 1.3f; scene.motes.add(w.x, w.y, cos(a) * sp, sin(a) * sp - .5f, .018f + r.nextFloat() * .014f, 1.2f + r.nextFloat() * .5f, listOf(team.lit(.2f), Color(0xFFFFD23F), Color.White, team.lit(.5f))[it % 4], kind = 2, spin = 320f) } }
        shout(if (two) "${name(by)} wins the bout" else if (by == 0) "Three! Pinned!" else "Pinned!", if (by == 0) ThumbBlue.lit(.45f) else ThumbRed.lit(.4f))
        store.playClip("thumb_bell.wav", 0, .7f); store.playClip(if (by == 0 || two) "crowd_cheer.wav" else "crowd_ooh.wav", gain = .45f); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        scope.launch {
            delay(1800)
            if (s.winner >= 0) { if (s.winner == 0 || two) store.playEffect(FoleyEffect.SUGAR_WIN)
                if (two || endless) { cheer = if (two) "${name(s.winner)} wins!" else if (s.winner == 0) "You win the match!" else "The computer wins"; delay(1700); cheer = null }
                onEnd(s); if (!two && !endless) return@launch; delay(40) }
            newBout()
        }
    }

    fun hear(e: ThumbEvent, who: Int) {
        val b = scene.bout
        when (e) {
            ThumbEvent.STRIKE -> store.playClip("thumb_whoosh.wav", 2, .3f)
            ThumbEvent.MISS -> { scene.landAt[who] = scene.clock; store.playClip("thumb_slam.wav", -2, .35f); thumbDust(scene, b.h[who].x, b.h[who].y, 6) }
            ThumbEvent.LAND -> { scene.landAt[who] = scene.clock; store.playClip("thumb_slam.wav", 0, .75f); thumbDust(scene, b.h[who].x, b.h[who].y, 10); if (who == 0 || two) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
            ThumbEvent.PIN -> { shout("One…", Color(0xFFFFE27A), who); store.playClip("thumb_count.wav", 0, .7f) }
            ThumbEvent.COUNT -> { shout(if (who == 1) "Two…" else "Three!", Color(0xFFFFE27A), b.h.indexOfFirst { it.mode == ThumbMode.ON_TOP }); store.playClip("thumb_count.wav", 2 * who, .75f) }
            ThumbEvent.ESCAPE -> { shout("Wriggled free!", Color.White); store.playClip("thumb_squeak.wav", 0, .6f); store.playClip("crowd_ooh.wav", gain = .3f) }
            ThumbEvent.WIN -> boutOver(who)
        }
    }

    SportLoop(clock, stage != ThumbStage.READY && !finished) { dt ->
        val c = scene; val b = c.bout; c.clock += dt; c.since += dt; c.motes.step(dt)
        if (stage == ThumbStage.BOW) { c.bow = c.since; if (c.since > 1.7f) { stage = ThumbStage.PLAY; c.since = 0f; shout("Wrestle!", Color(0xFFFFE27A)); store.playClip("thumb_count.wav", 5, .6f) }; return@SportLoop }
        if (stage == ThumbStage.PLAY && !two) bot.drive(b, dt) { e, who -> hear(e, who) }
        b.step(dt) { e, who -> hear(e, who) }
    }

    SportTable(
        top = { m, _ ->
            DuoCard(m, if (two) "Two players  ·  Best of 3 bouts" else if (endless) "Endless  ·  Best of 3 bouts" else "Level ${now.level}  ·  Best of 3 bouts",
                Side(if (two) "Blue" else "You", "${now.mine}", scene.winnerOf == 0, ThumbBlue) { if (two || endless) PartyWins(now.won) }, Side(if (two) "Red" else "Computer", "${now.theirs}", scene.winnerOf == 1, ThumbRed) { if (two || endless) PartyWins(now.lost) })
        },
        tools = { m, wide -> DuoTools(m, wide, two, { if (stage != ThumbStage.OVER) onTwo(it) }, if (daily || two) null else { mm -> EndlessTool(mm, store, game.id, endless, !finished && stage != ThumbStage.OVER) }) }, slim = .56f, broad = 1.75f
    ) { _ ->
        Box(Modifier.fillMaxSize().graphicsLayer {
            // A thumb slamming down on the mat gives the ring a little jolt.
            clock.frame; val k = scene.clock - max(scene.landAt[0], scene.landAt[1]); val q = if (k in 0f..0.22f) (1f - k / .22f).let { it * it } else 0f
            translationX = sin(scene.clock * 97f) * q * 4.dp.toPx(); translationY = cos(scene.clock * 83f) * q * 4.dp.toPx()
        }) {
            val dark = Look.dark
            Spacer(Modifier.fillMaxSize().drawWithCache { val lay = ThumbLayout(size); val pic = bake(size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1)) { drawThumbTable(lay, dark) }; onDrawBehind { drawImage(pic) } })
            Canvas(Modifier.fillMaxSize().semantics { contentDescription = "Thumb war ring. Bouts ${now.mine} to ${now.theirs}. Hold and slide to move your thumb, let go to bring it down" }
                .arcadeKeys { key, down ->
                    // On a computer: arrows move, space brings the thumb down.
                    val b = scene.bout; val step = .09f
                    when (key) {
                        Key.DirectionLeft -> { if (down) b.slide(0, -step, 0f); true }; Key.DirectionRight -> { if (down) b.slide(0, step, 0f); true }
                        Key.DirectionUp -> { if (down) b.slide(0, 0f, -step); true }; Key.DirectionDown -> { if (down) b.slide(0, 0f, step); true }
                        Key.Spacebar, Key.Enter -> { if (down) { if (stage == ThumbStage.READY && !finished && latest.winner < 0) newBout() else if (stage == ThumbStage.PLAY) b.press(0) } else if (stage == ThumbStage.PLAY) b.release(0) { e, w -> hear(e, w) }; true }
                        else -> false
                    }
                }
                .pointerInput(two) {
                    awaitPointerEventScope {
                        val owner = HashMap<PointerId, Int>()
                        while (true) {
                            val e = awaitPointerEvent(); val lay = ThumbLayout(Size(size.width.toFloat(), size.height.toFloat()))
                            for (ch in e.changes) {
                                if (ch.pressed && !ch.previousPressed) {
                                    val who = if (two) lay.side(ch.position) else 0
                                    if (owner.values.contains(who)) { ch.consume(); continue }
                                    owner[ch.id] = who
                                    if (stage == ThumbStage.READY && !finished && latest.winner < 0) { newBout(); store.playTap() }
                                    if (stage == ThumbStage.PLAY) scene.bout.press(who)
                                    ch.consume(); continue
                                }
                                val who = owner[ch.id] ?: continue
                                if (stage == ThumbStage.PLAY) { val d = lay.delta(ch.position - ch.previousPosition); scene.bout.slide(who, d.x, d.y) }
                                if (!ch.pressed) { owner.remove(ch.id); if (stage == ThumbStage.PLAY) scene.bout.release(who) { ev, w -> hear(ev, w) } else scene.bout.h[who].held = false }
                                ch.consume()
                            }
                        }
                    }
                }) {
                clock.frame; val lay = ThumbLayout(size)
                drawThumbPlay(lay, scene, clock.blend, stage == ThumbStage.PLAY, two, ink)
            }
            Cheer(cheer)
            if (stage == ThumbStage.READY && !finished && cheer == null) NotePill(if (now.bout == 0 && now.won + now.lost == 0) "Touch to shake hands" else "Touch to go on", BiasAlignment(0f, .35f))
        }
    }
}

private fun thumbDust(c: ThumbScene, x: Float, y: Float, n: Int) { val r = c.motes.rng; repeat(n) { val a = r.nextFloat() * 2 * ThumbPi; c.motes.add(x + cos(a) * .12f, y + sin(a) * .12f, cos(a) * (.4f + r.nextFloat() * .5f), sin(a) * (.4f + r.nextFloat() * .5f), .03f + r.nextFloat() * .03f, .4f + r.nextFloat() * .3f, Color.White, grow = .05f, kind = 1) } }

// ==================== DRAWING ====================

/** A kitchen table and a little wrestling ring on it, ropes and padded posts: drawn once and kept. */
private fun DrawScope.drawThumbTable(lay: ThumbLayout, dark: Boolean) {
    val u = lay.u; val board = Rect(0f, 0f, size.width, size.height); val rad = CornerRadius(26.dp.toPx())
    // The table: pale oak by day, a dim room with a lamp at night.
    drawRoundRect(Brush.linearGradient(if (dark) listOf(Color(0xFF3B2A20), Color(0xFF22170F)) else listOf(Color(0xFFE2BE8E), Color(0xFFC79A66)), board.topLeft, board.bottomRight), board.topLeft, board.size, rad)
    clipPath(Path().apply { addRoundRect(RoundRect(board, rad)) }) {
        for (i in 0 until 26) { val y = size.height * (i + .5f) / 26f; drawLine(Color.Black.copy(alpha = .05f + .05f * scatter(i, 2)), Offset(0f, y + sin(i * 1.7f) * 3f), Offset(size.width, y - sin(i * 1.3f) * 3f), 1.5f * density) }
        for (i in 1 until 4) { val y = size.height * i / 4f; drawLine(Color.Black.copy(alpha = .16f), Offset(0f, y), Offset(size.width, y), 2f * density) }
        drawRect(SafeBrush.radialGradient(listOf(Color(0xFFFFF3D6).copy(alpha = if (dark) .30f else .22f), Color.Transparent), lay.c, u * 2.2f), size = size)
        // The lamp's pool fades to shadow at the table's edges, which draws the eye to the ring.
        val far = max(size.width, size.height) * .75f
        drawRect(SafeBrush.radialGradient(0f to Color.Transparent, .6f to Color.Transparent, 1f to Color.Black.copy(alpha = if (dark) .45f else .22f), center = lay.c, radius = far), size = size)
        // Two faint mug rings, the marks of many friendly matches.
        for (k in 0 until 2) { val p = Offset(size.width * (if (k == 0) .1f else .9f), size.height * (if (k == 0) .12f else .9f)); val r = u * (.2f + .04f * k)
            drawCircle(Color(0xFF6A4020).copy(alpha = if (dark) .18f else .12f), r, p, style = Stroke(u * .025f)); drawArc(Color(0xFF6A4020).copy(alpha = if (dark) .12f else .08f), 30f, 220f, false, p - Offset(r * 1.05f, r * 1.05f), Size(r * 2.1f, r * 2.1f), style = Stroke(u * .012f)) }
    }
    // The ring's apron and mat.
    val e = 1.06f; val tl = lay.at(-e, -e); val br = lay.at(e, e); val mat = Rect(min(tl.x, br.x), min(tl.y, br.y), max(tl.x, br.x), max(tl.y, br.y))
    drawRoundRect(Color.Black.copy(alpha = .30f), mat.topLeft + Offset(u * .03f, u * .06f), mat.size, CornerRadius(u * .06f))
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF2B3A78), Color(0xFF1C2758)), mat.top, mat.bottom), mat.topLeft, mat.size, CornerRadius(u * .06f))
    val inner = Rect(mat.left + u * .07f, mat.top + u * .07f, mat.right - u * .07f, mat.bottom - u * .07f)
    drawRect(SafeBrush.radialGradient(listOf(Color(0xFFF6EEDC), Color(0xFFE0D3B8)), inner.center, inner.width * .8f), inner.topLeft, inner.size)
    for (i in 0 until 60) { val p = Offset(inner.left + inner.width * scatter(i, 31), inner.top + inner.height * scatter(i, 32)); drawCircle(Color(0xFF8A7A5A).copy(alpha = .10f), u * .01f, p) }
    // A printed ring and a star in the middle; blue and red corners.
    drawCircle(Color(0xFFB8322C).copy(alpha = .55f), Thumb.RING * u, lay.c, style = Stroke(u * .025f))
    drawCircle(Color(0xFF2C5BB8).copy(alpha = .35f), Thumb.RING * u * .93f, lay.c, style = Stroke(u * .01f))
    val star = Path(); for (i in 0 until 10) { val a = -ThumbPi / 2 + i * ThumbPi / 5; val r = if (i % 2 == 0) u * .2f else u * .085f; val p = lay.c + Offset(cos(a) * r, sin(a) * r); if (i == 0) star.moveTo(p.x, p.y) else star.lineTo(p.x, p.y) }; star.close()
    drawPath(star, Color(0xFFE9A91E).copy(alpha = .35f))
    // Ropes on three heights, the lowest nearest the mat, and padded posts.
    val posts = listOf(lay.at(-e, -e), lay.at(e, -e), lay.at(e, e), lay.at(-e, e))
    val ropes = listOf(Color(0xFFD23C3C), Color.White, Color(0xFF2C5BB8))
    for ((k, col) in ropes.withIndex()) { val lift = (k - 1) * u * .028f
        for (i in 0 until 4) { val a = posts[i] - Offset(0f, lift); val b = posts[(i + 1) % 4] - Offset(0f, lift); drawLine(Color.Black.copy(alpha = .25f), a + Offset(u * .015f, u * .03f), b + Offset(u * .015f, u * .03f), u * .03f); drawLine(col, a, b, u * .028f, StrokeCap.Round); drawLine(Color.White.copy(alpha = .45f), a - Offset(0f, u * .006f), b - Offset(0f, u * .006f), u * .007f, StrokeCap.Round) } }
    for ((i, p) in posts.withIndex()) { val col = if (i < 2) (if (lay.lying) ThumbBlue else ThumbRed) else (if (lay.lying) ThumbRed else ThumbBlue)
        val corner = if (lay.lying) (if (i == 0 || i == 3) ThumbRed else ThumbBlue) else col
        drawCircle(Color.Black.copy(alpha = .3f), u * .085f, p + Offset(u * .02f, u * .04f)); drawCircle(SafeBrush.radialGradient(listOf(corner.lit(.35f), corner, corner.lit(-.3f)), p - Offset(u * .03f, u * .03f), u * .12f), u * .08f, p); drawCircle(Color.White.copy(alpha = .5f), u * .025f, p - Offset(u * .025f, u * .025f)) }
}

/** The fists, the thumbs, the count and the help words: every frame. */
private fun DrawScope.drawThumbPlay(lay: ThumbLayout, c: ThumbScene, blend: Float, live: Boolean, two: Boolean, ink: TextMeasurer) {
    val u = lay.u; val b = c.bout
    // The one standing taller is drawn last.
    val order = if (b.h[0].mode == ThumbMode.ON_TOP || (b.h[1].mode != ThumbMode.ON_TOP && b.h[0].rear > b.h[1].rear)) listOf(1, 0) else listOf(0, 1)
    // Cameras flash in the crowd round the ring while the thumbs wrestle.
    if (live) for (i in 0 until 4) { val slot = (c.clock * 1.6f + i * .37f).toInt(); val k = (c.clock * 1.6f + i * .37f) % 1f; if (k > .18f) continue
        // Off the ring's corners, clear of the arms: the parts of the table the crowd leans over.
        val q = slot * 4 + i; val p = lay.at((if (scatter(q, 51) < .5f) -1f else 1f) * (.6f + .42f * scatter(q, 52)), (if (scatter(q, 53) < .5f) -1f else 1f) * (1.22f + .6f * scatter(q, 54))); val f = 1f - k / .18f
        drawCircle(SafeBrush.radialGradient(listOf(Color.White.copy(alpha = .8f * f), Color(0xFFFFF4C8).copy(alpha = .3f * f), Color.Transparent), p, u * .22f), u * .22f, p)
        drawLine(Color.White.copy(alpha = f), p - Offset(u * .09f * f, 0f), p + Offset(u * .09f * f, 0f), u * .012f, StrokeCap.Round); drawLine(Color.White.copy(alpha = f), p - Offset(0f, u * .09f * f), p + Offset(0f, u * .09f * f), u * .012f, StrokeCap.Round) }
    // A pin glows in the colour of the thumb on top.
    if (b.pinned >= 0f) { val on = b.h.firstOrNull { it.mode == ThumbMode.ON_TOP }; if (on != null) { val p = lay.at(on.x, on.y); val team = if (on.who == 0) ThumbBlue else ThumbRed; val pulse = .5f + .5f * sin(c.clock * 10f)
        drawCircle(SafeBrush.radialGradient(listOf(team.lit(.3f).copy(alpha = .55f), team.copy(alpha = .2f), Color.Transparent), p, u * (.55f + .08f * pulse)), u * (.55f + .08f * pulse), p)
        drawCircle(team.lit(.5f).copy(alpha = .5f + .3f * pulse), u * (.42f + .05f * pulse), p, style = Stroke(u * .02f)) } }
    // The sleeves run on past the table's edge: keep them on the table.
    clipRect(0f, 0f, size.width, size.height) { for (who in order) drawThumbHand(lay, c, b.h[who], blend) }
    c.motes.each { m -> val p = lay.at(m.x, m.y)
        if (m.kind == 2) rotate(m.turn, p) { drawRect(m.color.copy(alpha = 1f - m.k * m.k), p - Offset(m.r * u, m.r * u * .5f), Size(m.r * u * 2f, m.r * u)) }
        else drawCircle(m.color.copy(alpha = (1f - m.k) * .7f), m.r * u, p) }
    // Help words at each player's end, over their sleeve so they can always be read.
    for (who in 0..1) { if (who == 1 && !two) continue
        // Alone with the phone lying down, the words sit upright along the bottom edge.
        val flat = lay.lying && !two; val at = if (flat) Offset(lay.c.x, size.height - 24.dp.toPx()) else lay.at(0f, if (who == 0) 1.92f else -1.92f); val m = b.h[who]
        val text = when { m.mode == ThumbMode.PINNED -> "Slide hard to wriggle free!"; m.mode == ThumbMode.ON_TOP -> "Hold to press down"; else -> "Hold and slide · let go to pin" }
        rotate(if (flat) 0f else lay.facing(who), at) { drawRoundRect(Color(0xFF1B1430).copy(alpha = .45f), at - Offset(u * .82f, 14.dp.toPx()), Size(u * 1.64f, 28.dp.toPx()), CornerRadius(14.dp.toPx())); boardWords(ink, text, at, 13f, Color.White) } }
    // The count as three lamps by the pin, and the wriggle meter.
    val pin = b.pinned
    if (pin >= 0f) {
        val top = b.h.first { it.mode == ThumbMode.ON_TOP || it.mode == ThumbMode.PINNED }.let { lay.at(it.x, it.y) }
        for (i in 0 until 3) { val p = top + Offset((i - 1) * u * .26f, -u * .46f); val lit = pin * 3f > i + .001f || b.count > i
            // A lamp pops a little bigger the moment it lights.
            val pop = if (lit) (1f + .25f * (1f - ((pin * 3f - i).coerceIn(0f, 1f) * 4f).coerceAtMost(1f))) else 1f; val r = u * .08f * pop
            if (lit) drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFFFE27A).copy(alpha = .7f), Color.Transparent), p, r * 2.4f), r * 2.4f, p)
            drawCircle(Color.Black.copy(alpha = .4f), r * 1.22f, p + Offset(0f, r * .12f)); drawCircle(if (lit) Color(0xFFFFD23F) else Color(0xFF5B5468), r, p)
            drawCircle(Color.White.copy(alpha = if (lit) .7f else .25f), r, p, style = Stroke(r * .12f)); boardWords(ink, "${i + 1}", p, 13f * pop, if (lit) Color(0xFF4A3300) else Color.White) }
        val down = b.h.first { it.mode == ThumbMode.PINNED }; val k = (down.escape / Thumb.ESCAPE).coerceIn(0f, 1f); val at = lay.at(0f, if (down.who == 0) 1.62f else -1.62f)
        val w = u * 1.2f; val h = 10.dp.toPx()
        rotate(lay.facing(down.who), at) { drawRoundRect(Color.Black.copy(alpha = .4f), at - Offset(w / 2 + 3.dp.toPx(), h / 2 + 3.dp.toPx()), Size(w + 6.dp.toPx(), h + 6.dp.toPx()), CornerRadius(h)); drawRoundRect(Color(0xFF7CE38B), at - Offset(w / 2, h / 2), Size(w * k, h), CornerRadius(h / 2)) }
    }
    val big = min(size.width, size.height) * .13f
    val t = c.clock - c.shoutAt; val p = if (c.shoutFor >= 0) b.h[c.shoutFor].let { lay.at(it.x, it.y) + Offset(0f, -u * .75f) } else lay.c
    drawShout(ink, c.shout, t, p.let { Offset(it.x.coerceIn(big * 2, size.width - big * 2), it.y.coerceIn(big, size.height - big)) }, big, c.shoutColour, 1.4f)
}

/** One hand: the sleeve, the fist with its knuckles, and the thumb with a little wrestling mask. */
private fun DrawScope.drawThumbHand(lay: ThumbLayout, c: ThumbScene, a: ThumbHand, blend: Float) {
    val u = lay.u; val who = a.who; val team = if (who == 0) ThumbBlue else ThumbRed; val skin = ThumbSkin[who]
    val dir = if (who == 0) 1f else -1f
    var x = a.px + (a.x - a.px) * blend; var y = a.py + (a.y - a.py) * blend
    if (c.bow > 0f && c.bow < 1.7f && c.bout.time < .01f) { val k = sin(c.bow / 1.7f * ThumbPi * 4f) * (1f - c.bow / 1.7f); x += k * .25f; y += dir * .1f * kotlin.math.abs(k) }
    // The fist follows the thumb a little, so the thumb never stretches like a noodle.
    val home = lay.at(0f, Thumb.baseY(who)); val shift = lay.at(x * .55f, Thumb.baseY(who) + (y - Thumb.baseY(who)) * .22f) - home
    val base = lay.at(-.2f * dir, Thumb.baseY(who) - dir * .12f) + shift; val tip = lay.at(x, y)
    val rear = a.rear; val lift = rear * u * .12f
    // The sleeve and fist, coming in from the player's own end.
    translate(shift.x, shift.y) { rotate(lay.turn(who), lay.at(0f, Thumb.baseY(who))) {
        val f = lay.at(0f, Thumb.baseY(who)).let { if (lay.lying) it else it }
        val cx = lay.c.x; val fy = if (lay.lying) f.y else f.y
        // While turned, draw as if this hand comes from the bottom of an upright screen.
        val fc = Offset(if (lay.lying) f.x else cx, fy)
        val sleeve = Rect(fc.x - u * .46f, fc.y + u * .18f, fc.x + u * .46f, fc.y + u * 2.2f)
        // The sleeve: a soft round tube of cloth with its pattern, creases and a crisp cuff.
        drawRoundRect(Color.Black.copy(alpha = .22f), sleeve.topLeft + Offset(u * .04f, u * .06f), sleeve.size, CornerRadius(u * .14f))
        drawRoundRect(Brush.horizontalGradient(listOf(team.lit(-.45f), team.lit(-.05f), team.lit(.22f), team.lit(.02f), team.lit(-.45f)), sleeve.left, sleeve.right), sleeve.topLeft, sleeve.size, CornerRadius(u * .14f))
        if (who == 0) for (i in 0 until 4) { val sx = sleeve.left + sleeve.width * (i + .5f) / 4; drawLine(Color.White.copy(alpha = .5f), Offset(sx, sleeve.top + u * .12f), Offset(sx, sleeve.bottom), u * .05f) }
        else for (i in 0 until 14) { val sx = sleeve.left + sleeve.width * (.12f + .76f * scatter(i, 5)); val sy = sleeve.top + u * (.18f + 1.7f * scatter(i, 6)); drawCircle(Color(0xFFFFE27A).copy(alpha = .9f), u * .042f, Offset(sx, sy)) }
        for (i in 0 until 3) drawArc(team.lit(-.6f).copy(alpha = .3f), 200f, 140f, false, Offset(sleeve.left + sleeve.width * .12f, sleeve.top + u * (.35f + i * .5f)), Size(sleeve.width * .76f, u * .16f), style = Stroke(u * .016f, cap = StrokeCap.Round))
        drawLine(Color.White.copy(alpha = .18f), Offset(sleeve.center.x + sleeve.width * .12f, sleeve.top + u * .2f), Offset(sleeve.center.x + sleeve.width * .12f, sleeve.bottom), u * .05f, StrokeCap.Round)
        drawRoundRect(Color.Black.copy(alpha = .15f), Offset(sleeve.left, sleeve.top + u * .06f), Size(sleeve.width, u * .13f), CornerRadius(u * .06f))
        drawRoundRect(Brush.verticalGradient(listOf(Color.White, Color(0xFFD6DCE6)), sleeve.top, sleeve.top + u * .14f), Offset(sleeve.left, sleeve.top + u * .01f), Size(sleeve.width, u * .13f), CornerRadius(u * .06f))
        // The fist from above: the back of the hand and four knuckles towards the ring.
        val back = Rect(fc.x - u * .44f, fc.y - u * .30f, fc.x + u * .44f, fc.y + u * .3f)
        drawRoundRect(Color.Black.copy(alpha = .22f), back.topLeft + Offset(u * .03f, u * .06f), back.size, CornerRadius(u * .26f))
        drawRoundRect(SafeBrush.radialGradient(listOf(skin.lit(.16f), skin, skin.lit(-.22f)), back.center - Offset(u * .14f, u * .12f), u * .7f), back.topLeft, back.size, CornerRadius(u * .26f))
        for (i in 0 until 4) { val kx = fc.x - u * .08f + i * u * .14f; val k = Offset(kx, back.top + u * .07f); drawCircle(SafeBrush.radialGradient(listOf(skin.lit(.22f), skin.lit(-.08f)), k - Offset(u * .02f, u * .03f), u * .09f), u * .075f, k); drawArc(skin.lit(-.3f), 200f, 140f, false, k - Offset(u * .04f, u * .02f), Size(u * .08f, u * .06f), style = Stroke(u * .01f)) }
        drawLine(skin.lit(-.25f), Offset(back.left + u * .2f, back.center.y + u * .1f), Offset(back.right - u * .12f, back.center.y + u * .1f), u * .012f, StrokeCap.Round)
    } }
    // Shadow of the thumb on the mat: farther away the higher it stands.
    val sh = Offset(u * .05f + lift * .6f, u * .08f + lift)
    drawLine(Color.Black.copy(alpha = .22f - .08f * rear), base + sh * .3f, tip + sh, u * .28f, StrokeCap.Round)
    // The thumb itself: a thick, rounded finger, a crease at the knuckle.
    val w = u * (.27f + .05f * rear)
    val ang = atan2(tip.y - base.y, tip.x - base.x); val along = Offset(cos(ang), sin(ang)); val side = Offset(-along.y, along.x)
    drawLine(skin.lit(-.28f), base, tip, w * 1.08f, StrokeCap.Round)
    // Shaded across its width, so the thumb reads round rather than flat.
    drawLine(Brush.linearGradient(listOf(skin.lit(-.16f), skin.lit(.1f), skin.lit(.2f), skin, skin.lit(-.2f)), base + side * (w * .5f), base - side * (w * .5f)), base, tip, w, StrokeCap.Round)
    val mid = base + (tip - base) * .45f
    for (k in listOf(-.04f, .03f)) drawArc(skin.lit(-.28f), ang * 180f / ThumbPi + 60f, 60f, false, mid + along * (k * u) - Offset(w * .45f, w * .45f), Size(w * .9f, w * .9f), style = Stroke(u * .012f, cap = StrokeCap.Round))
    // The tip: bigger when reared up, flat when pinned, with a mask and eyes on the rival.
    val pinned = a.mode == ThumbMode.PINNED; val down = a.mode == ThumbMode.DOWN
    val r = w * .62f * (1f + .22f * rear) * (if (pinned) .92f else 1f); val head = tip - sh * .15f
    drawCircle(SafeBrush.radialGradient(listOf(skin.lit(.2f), skin, skin.lit(-.2f)), head - Offset(r * .3f, r * .35f), r * 1.5f), r, head)
    val nail = head + along * (r * .52f); drawOval(Color(0xFFFFE3D6), nail - Offset(r * .32f, r * .32f), Size(r * .64f, r * .64f)); drawOval(Color.White.copy(alpha = .6f), nail - Offset(r * .2f, r * .25f), Size(r * .22f, r * .14f))
    // Mask band across the tip with two eye holes.
    val band = Path().apply { val p1 = head - side * r + along * (r * .1f); val p2 = head + side * r + along * (r * .1f); val p3 = head + side * (r * .95f) - along * (r * .42f); val p4 = head - side * (r * .95f) - along * (r * .42f); moveTo(p1.x, p1.y); lineTo(p2.x, p2.y); lineTo(p3.x, p3.y); lineTo(p4.x, p4.y); close() }
    clipPath(Path().apply { addOval(Rect(head, r)) }) { drawPath(band, team); if (who == 0) drawLine(Color.White, head - along * (r * .42f), head + along * (r * .1f), r * .12f) else drawCircle(Color(0xFFFFE27A), r * .1f, head - along * (r * .16f)) }
    val o = c.bout.h[1 - who]; val look = (lay.at(o.x, o.y) - head).let { v -> val l = v.getDistance().coerceAtLeast(1f); Offset(v.x / l, v.y / l) * (r * .07f) }
    for (s in listOf(-1f, 1f)) { val e = head + side * (s * r * .42f) - along * (r * .16f)
        drawCircle(Color.White, r * .2f, e)
        when { pinned -> { drawLine(Color(0xFF241A16), e - Offset(r * .1f, r * .1f), e + Offset(r * .1f, r * .1f), r * .06f); drawLine(Color(0xFF241A16), e - Offset(r * .1f, -r * .1f), e + Offset(r * .1f, -r * .1f), r * .06f) }
            down -> drawLine(Color(0xFF241A16), e - side * (r * .1f), e + side * (r * .1f), r * .06f, StrokeCap.Round)
            else -> { drawCircle(Color(0xFF241A16), r * .11f, e + look); drawCircle(Color.White, r * .04f, e + look - Offset(r * .03f, r * .03f)) } } }
    // A ring of dust where a thumb came down.
    val t = c.clock - c.landAt[who]; if (t in 0f..0.35f) drawCircle(Color.White.copy(alpha = .6f * (1f - t / .35f)), r * (1.1f + t * 4f), head, style = Stroke(u * .02f))
    // Gathering to strike: a ring that closes in.
    if (a.mode == ThumbMode.STRIKE) { val k = 1f - a.timer / Thumb.STRIKE; drawCircle(team.lit(.4f).copy(alpha = .8f), Thumb.PIN * u * (1.5f - k * .5f), lay.at(a.x, a.y), style = Stroke(u * .014f)) }
    if (down) for (i in 0 until 3) { val ang2 = c.clock * 5f + i * 2.1f; drawCircle(Color(0xFFFFE27A), u * .02f, head + Offset(cos(ang2), sin(ang2) * .5f) * (r * 1.2f) - along * (r * .9f)) }
}

// ==================== HOW TO PLAY AND COVER ====================

private fun DrawScope.thumbMoment(t: Float, ink: TextMeasurer, two: Boolean, act: (ThumbBout, Float) -> Unit) {
    val c = ThumbScene(); var k = 0f
    while (k < t) { act(c.bout, k); c.bout.step(Thumb.DT) { e, who -> if (e == ThumbEvent.LAND || e == ThumbEvent.MISS) c.landAt[who] = k }; c.motes.step(Thumb.DT); k += Thumb.DT }
    c.clock = t; val lay = ThumbLayout(size); drawThumbTable(lay, Look.dark); drawThumbPlay(lay, c, 1f, true, two, ink)
}

internal val ThumbGuide = listOf(
    GuidePage("Hold and slide", "Hold a finger down anywhere on your half and slide. Your thumb follows, so your finger never hides it.", 3.4f) { t, ink ->
        thumbMoment(t, ink, false) { b, k -> b.press(0); b.slide(0, cos(k * 2.2f) * .012f, sin(k * 2.2f) * .008f) }
        val lay = ThumbLayout(size); drawFinger(lay.at(.3f + sin(t * 2.2f) * .3f, 1.75f), size.height * .1f, 1f, true)
    },
    GuidePage("Let go to pin", "Let go and your thumb comes down. Land on theirs and hold it for a count of three.", 3.6f) { t, ink ->
        thumbMoment(t, ink, false) { b, k -> if (k < .02f) { b.h[1].x = .1f; b.h[1].y = .05f; b.h[1].tx = .1f; b.h[1].ty = .05f }; b.press(0); if (k < .7f) b.slide(0, .002f, -.006f); if (k in .70f..0.72f) b.release(0) }
    },
    GuidePage("Slip away", "Their thumb rears up before it comes down. Slide away quickly and it lands on the mat.", 3.2f) { t, ink ->
        thumbMoment(t, ink, false) { b, k -> if (k < .02f) { b.h[1].x = 0f; b.h[1].y = .12f; b.h[1].tx = 0f; b.h[1].ty = .12f; b.h[0].x = 0f; b.h[0].y = .3f; b.h[0].tx = 0f; b.h[0].ty = .3f }; if (k in .5f..0.52f) b.release(1); if (k > .62f && k < .9f) { b.press(0); b.slide(0, .022f, .004f) } }
    },
    GuidePage("Two players", "Choose Two players: Blue holds the bottom half, Red the top. Wriggle hard if you are pinned.", 3.0f) { t, ink ->
        thumbMoment(t, ink, true) { b, k -> b.press(0); b.press(1); b.slide(0, cos(k * 3f) * .01f, -.002f); b.slide(1, sin(k * 2.4f) * .012f, .002f) }
    }
)

internal fun DrawScope.drawThumbCover() {
    val h = min(size.width, size.height) * .9f; val c = center
    drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFF6EEDC), Color(0xFFD9C9A8)), c - Offset(h * .1f, h * .1f), h * .6f), h * .5f, c)
    clipPath(Path().apply { addOval(Rect(c, h * .5f)) }) {
        for ((i, col) in listOf(Color(0xFFD23C3C), Color.White, Color(0xFF2C5BB8)).withIndex()) drawLine(col, Offset(c.x - h / 2, c.y - h * (.36f - i * .05f)), Offset(c.x + h / 2, c.y - h * (.36f - i * .05f)), h * .028f)
        // Two fists and two thumbs crossing, the blue one on top.
        val lay = ThumbLayout(Size(h * 1.3f, h * 1.6f)); val shift = c - Offset(h * .65f, h * .8f) + Offset(0f, h * .08f)
        val s = ThumbScene(); s.bout.h[0].apply { x = .05f; y = -.06f; px = x; py = y }; s.bout.h[1].apply { x = -.05f; y = .1f; px = x; py = y; mode = ThumbMode.PINNED }; s.bout.h[0].mode = ThumbMode.ON_TOP
        withTransform({ translate(shift.x, shift.y) }) { drawThumbHand(lay, s, s.bout.h[1], 1f); drawThumbHand(lay, s, s.bout.h[0], 1f) }
    }
    drawCircle(Color.White.copy(alpha = .85f), h * .5f, c, style = Stroke(h * .022f))
}
