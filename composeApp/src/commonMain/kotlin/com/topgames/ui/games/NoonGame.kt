package com.topgames.ui.games

import com.topgames.ui.SafeBrush
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.BiasAlignment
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
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

private const val NoonPi = PI.toFloat()
private val NoonBlue = Color(0xFF2F6FE0)
private val NoonRed = Color(0xFFE0453A)
private enum class NoonStage { READY, STEADY, WAIT, SHOW }

/** The street in the middle and a big Draw pad at each player's end (one for a game against the computer). */
private class NoonLayout(val size: Size, val two: Boolean) {
    val lying = size.width > size.height * 1.1f
    val street: Rect; val pads: List<Rect?>
    init {
        val w = size.width; val h = size.height
        // Two players lying down sit at the two short ends; one player keeps the pad upright under the street.
        if (lying && two) { street = Rect(w * .23f, 0f, w * .77f, h); pads = listOf(Rect(0f, 0f, w * .22f, h), Rect(w * .78f, 0f, w, h)) }
        else if (two) { street = Rect(0f, h * .2f, w, h * .8f); pads = listOf(Rect(0f, h * .81f, w, h), Rect(0f, 0f, w, h * .19f)) }
        else { street = Rect(0f, 0f, w, h * .75f); pads = listOf(Rect(0f, h * .76f, w, h), null) }
    }
    val ground get() = street.top + street.height * .8f
    val tall get() = min(street.height * .56f, street.width * .40f)
    fun feet(who: Int) = Offset(street.left + street.width * (if (who == 0) .2f else .8f), ground + street.height * .04f)
    fun turn(who: Int) = if (lying && two) (if (who == 0) 90f else -90f) else (if (who == 0) 0f else 180f)
    fun side(p: Offset) = if (lying && two) (if (p.x < size.width / 2) 0 else 1) else if (!two) 0 else (if (p.y > size.height / 2) 0 else 1)
}

private class NoonScene {
    var clock = 0f; var waitAt = 0f; var round = Noon.round(1, 0); val taps = arrayOfNulls<Float>(2); var bot = 99f
    var verdict: NoonVerdict? = null; var shownAt = -9f; var bellAt = -9f; var cuesDone = 0; var cueAt = FloatArray(NoonThing.entries.size) { -9f }
    var shout = ""; var shoutAt = -9f; var shoutColour = Color.White; var note = ""; var noteAt = -9f; var attempt = 0; val press = FloatArray(2)
    val motes = Motes(120)
}

@Composable
internal fun NoonGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { NoonClub(game, state, store, endless) }
}

@Composable
private fun NoonClub(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<DuoSave<NoonState>>(store, game.id, session) { d -> d.solo == null || d.solo.endless == endless && (endless || d.solo.level == level) && d.solo.winner < 0 }
    var solo by remember(session) { mutableStateOf(saved?.solo ?: NoonState(level, endless, seed = Random.nextInt(1, 1_000_000))) }
    var duo by remember(session) { mutableStateOf(saved?.duo ?: NoonState(1, true, true, seed = Random.nextInt(1, 1_000_000))) }
    var two by remember(session) { mutableStateOf(saved?.two ?: false) }; var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { DuoSave(solo, duo, two) }
    val header = BotSkillLevel.fromId(state.config.botSkillId).ordinal
    key(two) {
        NoonStreet(game, store, if (two) duo else solo, { if (two) duo = it else solo = it }, header, two, endless, finished, state.dailyModeActive, onTwo = { if (it != two) { store.playTap(); two = it } }) { s ->
            if (two || endless) { val n = Noon.next(s); if (!two) store.updateVaultBestScore(game, n.won * 100); if (two) duo = n else solo = n }
            else { finished = true; if (s.winner == 0) store.recordVaultWin(game, 100 + level * 12 + (3 - s.theirs) * 30, "Fastest gun in the west!", Noon.stars(s)) else store.recordVaultLoss(game, "Outdrawn", "Keep still through the crows and the wind. Only the bell means draw") }
        }
    }
}

@Composable
private fun NoonStreet(game: VaultGame, store: TopGamesStore, now: NoonState, set: (NoonState) -> Unit, header: Int, two: Boolean, endless: Boolean, finished: Boolean, daily: Boolean, onTwo: (Boolean) -> Unit, onEnd: (NoonState) -> Unit) {
    val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer()
    val scene = remember { NoonScene() }; val clock = remember { SportClock(1f / 120f) }
    var stage by remember { mutableStateOf(NoonStage.READY) }; var cheer by remember { mutableStateOf<String?>(null) }; var over by remember { mutableStateOf(false) }
    val latest by rememberUpdatedState(now)
    val strength = now.level + if (endless) now.won else 0
    LaunchedEffect(Unit) { if (now.winner >= 0) { delay(300); onEnd(now) } }
    fun name(who: Int) = if (two) (if (who == 0) "Blue" else "Red") else if (who == 0) "You" else "The computer"
    fun shout(t: String, col: Color) { scene.shout = t; scene.shoutAt = scene.clock; scene.shoutColour = col }
    fun secs(t: Float) = "${(t * 100).roundToInt() / 100f}".let { if (it.substringAfter('.').length < 2) it + "0" else it }

    fun steady() {
        val c = scene; val s = latest; c.attempt++
        c.round = Noon.round(s.seed, s.rounds * 10 + c.attempt); c.taps.fill(null); c.verdict = null; c.cuesDone = 0; c.bellAt = -9f
        c.bot = if (two) 99f else Noon.botTime(c.round, strength, header, s.seed, s.rounds * 10 + c.attempt)
        c.waitAt = c.clock + 1.3f; stage = NoonStage.STEADY; shout("Steady…", Color(0xFFFFE6B0)); store.playClip("noon_spur.wav", 0, .5f)
    }

    fun settle(v: NoonVerdict) {
        val c = scene; c.verdict = v; c.shownAt = c.clock; stage = NoonStage.SHOW
        val s = Noon.score(latest, v); set(s)
        val w = v.winner; val l = 1 - w
        if (v.end == NoonEnd.EARLY) {
            store.playClip("noon_click.wav", 0, .7f); shout("Too soon!", Color(0xFFFFC46B)); c.note = "${name(l)} drew before the bell"
            if (two || l == 0) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        } else {
            store.playClip("noon_pop.wav", 0, .7f); store.playClip(if (w == 0 || two) "crowd_cheer.wav" else "crowd_ooh.wav", gain = .35f)
            shout(if (two) "${name(w)}!" else if (w == 0) "Bang!" else "Too slow!", if (w == 0) NoonBlue.lit(.5f) else NoonRed.lit(.45f))
            val other = v.times[l]; c.note = if (two && other != null && other >= 0f) "${name(w)} ${secs(v.times[w]!!)} s, ${name(l)} ${secs(other)} s" else "${name(w)} drew in ${secs(v.times[w]!!)} s"
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            val hat = Offset(0f, 0f); repeat(10) { c.motes.add(hat.x, hat.y, (Random.nextFloat() - .5f) * .6f, -Random.nextFloat() * .4f, .015f + Random.nextFloat() * .02f, .8f, Color(0xFFE8D9B8), pull = .3f, kind = l) }
        }
        c.noteAt = c.clock
        if (s.winner >= 0) over = true
    }

    fun tap(who: Int) {
        val c = scene
        when (stage) {
            NoonStage.READY -> if (!finished && latest.winner < 0 && !over) steady()
            NoonStage.WAIT -> if (c.taps[who] == null) { c.taps[who] = c.clock - c.waitAt; c.press[who] = 1f; Noon.judge(c.round, c.taps.toList())?.let { settle(it) } }
            NoonStage.STEADY -> if (c.taps[who] == null) { c.taps[who] = -1f; c.press[who] = 1f; settle(Noon.judge(c.round, c.taps.toList())!!) }
            else -> {}
        }
    }

    SportLoop(clock, !finished) { dt ->
        val c = scene; c.clock += dt; c.motes.step(dt); for (i in 0..1) c.press[i] = max(0f, c.press[i] - dt * 5f)
        when (stage) {
            NoonStage.STEADY -> if (c.clock >= c.waitAt) stage = NoonStage.WAIT
            NoonStage.WAIT -> {
                val t = c.clock - c.waitAt; val r = c.round
                while (c.cuesDone < r.cues.size && t >= r.cues[c.cuesDone].at) {
                    val q = r.cues[c.cuesDone].thing; c.cueAt[q.ordinal] = c.clock; c.cuesDone++
                    when (q) { NoonThing.CROW -> store.playClip("noon_caw.wav", 0, .5f); NoonThing.DOOR -> store.playClip("noon_creak.wav", 0, .5f); NoonThing.WIND -> store.playClip("noon_wind.wav", 0, .45f); NoonThing.TUMBLEWEED -> store.playClip("noon_wind.wav", -4, .3f) }
                }
                if (t >= r.bell && c.bellAt < 0f) { c.bellAt = c.clock; store.playClip("noon_bell.wav", 0, .8f); shout("Draw!", Color(0xFFFFD23F)) }
                if (!two && c.taps[1] == null && t >= c.bot) { c.taps[1] = c.bot; Noon.judge(r, c.taps.toList())?.let { settle(it) } }
                if (stage == NoonStage.WAIT && t > r.bell + Noon.GIVE_UP) { c.note = "Nobody drew. Again!"; c.noteAt = c.clock; steady() }
            }
            NoonStage.SHOW -> if (c.clock - c.shownAt > 2.6f && !over) steady()
            NoonStage.READY -> {}
        }
    }
    LaunchedEffect(over) {
        if (!over) return@LaunchedEffect
        delay(2300); val fin = latest
        if (fin.winner == 0 || two) store.playEffect(FoleyEffect.SUGAR_WIN)
        if (two || endless) { cheer = if (two) "${name(fin.winner)} wins the duel!" else if (fin.winner == 0) "You win the duel!" else "The computer wins"; delay(1700); cheer = null; onEnd(fin); over = false; stage = NoonStage.READY }
        else onEnd(fin)
    }

    SportTable(
        top = { m, _ ->
            DuoCard(m, if (two) "Two players  ·  Best of 5" else if (endless) "Endless  ·  Best of 5" else "Level ${now.level}  ·  Best of 5",
                Side(if (two) "Blue" else "You", "${now.mine}", scene.verdict?.winner == 0, NoonBlue) { if (two || endless) PartyWins(now.won) },
                Side(if (two) "Red" else "Computer", "${now.theirs}", scene.verdict?.winner == 1, NoonRed) { if (two || endless) PartyWins(now.lost) })
        },
        tools = { m, wide -> DuoTools(m, wide, two, { if (stage == NoonStage.READY || stage == NoonStage.SHOW && !over) { stage = NoonStage.READY; onTwo(it) } }, if (daily || two) null else { mm -> EndlessTool(mm, store, game.id, endless, !finished && !over) }) }, slim = .56f, broad = 1.75f
    ) { _ ->
        Box(Modifier.fillMaxSize()) {
            val dark = Look.dark
            Spacer(Modifier.fillMaxSize().drawWithCache { val lay = NoonLayout(size, two); val pic = bake(size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1)) { drawNoonTown(lay, dark) }; onDrawBehind { drawImage(pic) } })
            Canvas(Modifier.fillMaxSize().semantics { contentDescription = "Quick draw street. Wait for the bell, then tap to draw. Rounds ${now.mine} to ${now.theirs}" }
                .arcadeKeys { key, down -> when (key) { Key.Spacebar, Key.Enter, Key.D -> { if (down) tap(0); true }; Key.L -> { if (down && two) tap(1); true }; else -> false } }
                .pointerInput(two) {
                    awaitPointerEventScope {
                        while (true) {
                            val e = awaitPointerEvent(); val lay = NoonLayout(Size(size.width.toFloat(), size.height.toFloat()), two)
                            for (ch in e.changes) if (ch.pressed && !ch.previousPressed) { ch.consume(); tap(if (two) lay.side(ch.position) else 0) }
                        }
                    }
                }) {
                clock.frame; val lay = NoonLayout(size, two)
                drawNoonPlay(lay, scene, stage, two, dark, ink)
            }
            Cheer(cheer)
        }
    }
}

// ==================== DRAWING ====================

/** Sky, mesas, the false-fronted buildings and the dusty street: drawn once and kept. */
private fun DrawScope.drawNoonTown(lay: NoonLayout, dark: Boolean) {
    val r = lay.street; val rad = CornerRadius(26.dp.toPx())
    drawRoundRect(Color.Black.copy(alpha = .22f), Offset(0f, 6.dp.toPx()), size, rad)
    drawRoundRect(if (dark) Color(0xFF3A2A44) else Color(0xFF8A5A34), Offset.Zero, size, rad)
    val g = lay.ground
    clipRect(r.left, r.top, r.right, r.bottom) {
        // Sky: high noon by day, a glowing dusk at night.
        drawRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF2B2350), Color(0xFF9A4A6A), Color(0xFFF29A5A)) else listOf(Color(0xFF3D9BEA), Color(0xFF9ED6F5), Color(0xFFFCE7B8)), r.top, g), r.topLeft, Size(r.width, g - r.top))
        val sun = Offset(r.left + r.width * (if (dark) .5f else .62f), if (dark) g - r.height * .12f else r.top + r.height * .14f)
        drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFFFF4C0).copy(alpha = .8f), Color.Transparent), sun, r.height * .3f), r.height * .3f, sun)
        drawCircle(if (dark) Color(0xFFFFB060) else Color(0xFFFFF6D0), r.height * .06f, sun)
        if (dark) for (i in 0 until 30) drawCircle(Color.White.copy(alpha = .3f + .5f * scatter(i, 3)), (.8f + scatter(i, 4)) * density, Offset(r.left + r.width * scatter(i, 1), r.top + r.height * .4f * scatter(i, 2)))
        // Flat-topped mesas far off.
        val mesa = Path().apply { moveTo(r.left, g); lineTo(r.left, g - r.height * .2f); lineTo(r.left + r.width * .12f, g - r.height * .22f); lineTo(r.left + r.width * .18f, g - r.height * .3f); lineTo(r.left + r.width * .36f, g - r.height * .3f); lineTo(r.left + r.width * .42f, g - r.height * .18f); lineTo(r.left + r.width * .66f, g - r.height * .17f); lineTo(r.left + r.width * .72f, g - r.height * .26f); lineTo(r.left + r.width * .9f, g - r.height * .27f); lineTo(r.left + r.width * .95f, g - r.height * .19f); lineTo(r.right, g - r.height * .19f); lineTo(r.right, g); close() }
        drawPath(mesa, Brush.verticalGradient(if (dark) listOf(Color(0xFF6A3A5A), Color(0xFF4A2A44)) else listOf(Color(0xFFD9885A), Color(0xFFB86A44)), g - r.height * .3f, g))
        // Buildings along the far side of the street.
        val b = r.height * .34f; val base = g - r.height * .04f
        fun shop(x0: Float, x1: Float, high: Float, wall: Color, sign: Boolean, tall: Float = 1f) {
            val top = base - b * high
            drawRect(Color.Black.copy(alpha = .15f), Offset(x0 + 4f, top + 4f), Size(x1 - x0, base - top))
            drawRect(Brush.verticalGradient(listOf(wall.lit(.1f), wall.lit(-.15f)), top, base), Offset(x0, top), Size(x1 - x0, base - top))
            for (k in 1 until ((x1 - x0) / (6 * density)).toInt()) drawLine(Color.Black.copy(alpha = .08f), Offset(x0 + k * 6 * density, top), Offset(x0 + k * 6 * density, base), density)
            drawRect(wall.lit(-.3f), Offset(x0 - 3 * density, top), Size(x1 - x0 + 6 * density, 4 * density))
            // Porch roof and posts.
            val porch = base - b * .42f * tall
            drawRect(wall.lit(-.35f), Offset(x0 - 6 * density, porch), Size(x1 - x0 + 12 * density, 5 * density))
            drawLine(wall.lit(-.4f), Offset(x0, porch), Offset(x0, base), 3 * density); drawLine(wall.lit(-.4f), Offset(x1, porch), Offset(x1, base), 3 * density)
            // A window or two.
            val wy = top + (porch - top) * .3f; val ww = (x1 - x0) * .22f
            for (k in listOf(.22f, .56f)) { val wx = x0 + (x1 - x0) * k; drawRect(Color(0xFF3A2A20), Offset(wx, wy), Size(ww, ww * 1.2f)); drawRect(if (dark) Color(0xFFFFC468).copy(alpha = .8f) else Color(0xFF8FC6E8), Offset(wx + 2 * density, wy + 2 * density), Size(ww - 4 * density, ww * 1.2f - 4 * density)) }
            if (sign) { val sw = (x1 - x0) * .8f; val sy = top + 6 * density; drawRoundRect(Color(0xFFF4E2B8), Offset((x0 + x1) / 2 - sw / 2, sy), Size(sw, 16 * density), CornerRadius(3 * density)) }
        }
        shop(r.left + r.width * .02f, r.left + r.width * .24f, 1.0f, if (dark) Color(0xFF7A5A4A) else Color(0xFFC9925E), false)
        shop(r.left + r.width * .27f, r.left + r.width * .46f, 1.25f, if (dark) Color(0xFF6A4A5A) else Color(0xFFB4664A), true)
        shop(r.left + r.width * .62f, r.left + r.width * .82f, 1.15f, if (dark) Color(0xFF5A5A6A) else Color(0xFF8AA0A8), false)
        // The bell tower in the middle, its bell drawn every frame.
        val tx = r.left + r.width * .54f; val tw = r.width * .1f; val top = base - b * 1.6f
        drawRect(if (dark) Color(0xFFB8A090) else Color(0xFFF2E6D0), Offset(tx - tw / 2, top), Size(tw, base - top))
        drawPath(Path().apply { moveTo(tx - tw * .7f, top); lineTo(tx, top - tw * .8f); lineTo(tx + tw * .7f, top); close() }, Color(0xFF8A3A2A))
        drawRoundRect(Color(0xFF3A2A20), Offset(tx - tw * .3f, top + tw * .15f), Size(tw * .6f, tw * .7f), CornerRadius(tw * .3f, tw * .3f))
        // Water tower on the right.
        val wx = r.left + r.width * .9f; val wt = base - b * 1.25f
        for (k in listOf(-1f, 1f)) drawLine(Color(0xFF5A3A24), Offset(wx + k * r.width * .04f, base), Offset(wx + k * r.width * .028f, wt + b * .3f), 3 * density)
        drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFF9A6A44), Color(0xFF6A4428)), wx - r.width * .05f, wx + r.width * .05f), Offset(wx - r.width * .05f, wt), Size(r.width * .1f, b * .32f), CornerRadius(4 * density))
        drawPath(Path().apply { moveTo(wx - r.width * .06f, wt); lineTo(wx, wt - b * .14f); lineTo(wx + r.width * .06f, wt); close() }, Color(0xFF5A3A24))
        // The street: dust, wheel ruts and stones.
        drawRect(Brush.verticalGradient(if (dark) listOf(Color(0xFFB07A5A), Color(0xFF7A4A3A)) else listOf(Color(0xFFF0CC90), Color(0xFFD8A060)), base, r.bottom), Offset(r.left, base), Size(r.width, r.bottom - base))
        for (k in listOf(.3f, .55f)) drawLine(Color.Black.copy(alpha = .07f), Offset(r.left, base + (r.bottom - base) * k), Offset(r.right, base + (r.bottom - base) * (k + .08f)), 4 * density)
        for (i in 0 until 40) drawCircle(Color(0xFF7A4A2A).copy(alpha = .25f), (1f + 2f * scatter(i, 9)) * density, Offset(r.left + r.width * scatter(i, 7), base + (r.bottom - base) * scatter(i, 8)))
        // Cacti in the dust.
        for ((k, s) in listOf(.05f to .9f, .44f to .6f, .97f to .75f)) { val cx = r.left + r.width * k; val ch = r.height * .14f * s; val cw = ch * .22f; val col = if (dark) Color(0xFF3A6A4A) else Color(0xFF4F9A5A)
            drawRoundRect(col, Offset(cx - cw / 2, base + r.height * .03f - ch), Size(cw, ch), CornerRadius(cw / 2))
            drawRoundRect(col, Offset(cx - cw * 1.6f, base + r.height * .03f - ch * .7f), Size(cw * .7f, ch * .4f), CornerRadius(cw / 2)); drawRect(col, Offset(cx - cw * 1.6f, base + r.height * .03f - ch * .38f), Size(cw * 1.4f, cw * .5f))
            drawRoundRect(col.lit(.2f), Offset(cx - cw * .2f, base + r.height * .03f - ch * .95f), Size(cw * .2f, ch * .8f), CornerRadius(cw)) }
    }
    // A wooden frame round the street.
    drawRect(Color(0xFF5A3A24), Offset(r.left, r.top), Size(r.width, 3 * density)); drawRect(Color(0xFF5A3A24), Offset(r.left, r.bottom - 3 * density), Size(r.width, 3 * density))
}

/** The live part: bell, crow, tumbleweed, wind, the two cowboys, the pads and the words. */
private fun DrawScope.drawNoonPlay(lay: NoonLayout, c: NoonScene, stage: NoonStage, two: Boolean, dark: Boolean, ink: TextMeasurer) {
    val r = lay.street; val t = c.clock; val g = lay.ground; val b = r.height * .34f; val base = g - r.height * .04f
    clipRect(r.left, r.top, r.right, r.bottom) {
        // The bell swings once it rings.
        val tx = r.left + r.width * .54f; val tw = r.width * .1f; val top = base - b * 1.6f; val k = t - c.bellAt
        val swing = if (k in 0f..4f) sin(k * 9f) * 28f * exp(-k * .9f) else 0f
        rotate(swing, Offset(tx, top + tw * .2f)) { val bell = Path().apply { moveTo(tx - tw * .08f, top + tw * .25f); cubicTo(tx - tw * .12f, top + tw * .45f, tx - tw * .24f, top + tw * .62f, tx - tw * .26f, top + tw * .72f); lineTo(tx + tw * .26f, top + tw * .72f); cubicTo(tx + tw * .24f, top + tw * .62f, tx + tw * .12f, top + tw * .45f, tx + tw * .08f, top + tw * .25f); close() }
            drawPath(bell, Brush.horizontalGradient(listOf(Color(0xFFFFE08A), Color(0xFFC98A1E)), tx - tw * .26f, tx + tw * .26f)) }
        if (k in 0f..1.2f) for (i in 0 until 3) { val rr = tw * (.6f + (k * 2.4f + i * .35f) % 1.4f); drawCircle(Color.White.copy(alpha = (.6f * (1f - k / 1.2f))), rr, Offset(tx, top + tw * .5f), style = Stroke(2 * density)) }
        // A crow drops onto the bell tower, caws and goes.
        val ck = t - c.cueAt[NoonThing.CROW.ordinal]
        if (ck in 0f..2.2f) { val land = Offset(tx + tw * .2f, top - tw * .8f); val p = if (ck < .5f) land + Offset((1f - ck / .5f) * r.width * .4f, -(1f - ck / .5f) * r.height * .2f) else if (ck < 1.6f) land else land + Offset(-(ck - 1.6f) * r.width * .7f, -(ck - 1.6f) * r.height * .5f)
            val flap = if (ck < .5f || ck > 1.6f) sin(t * 30f) else 0f; val s = tw * .3f
            drawOval(Color(0xFF1E1A22), p - Offset(s, s * .45f), Size(s * 2f, s * .9f)); drawCircle(Color(0xFF1E1A22), s * .45f, p + Offset(-s * .9f, -s * .3f))
            drawPath(Path().apply { moveTo(p.x - s * 1.3f, p.y - s * .35f); lineTo(p.x - s * 1.75f, p.y - s * (if (ck in 0.6f..1.1f) .55f else .3f)); lineTo(p.x - s * 1.3f, p.y - s * .2f); close() }, Color(0xFFE0A030))
            drawPath(Path().apply { moveTo(p.x - s * .3f, p.y); lineTo(p.x + s * .4f, p.y - s * (.3f + 1.4f * flap)); lineTo(p.x + s * .8f, p.y); close() }, Color(0xFF2E2834)); drawCircle(Color.White, s * .1f, p + Offset(-s, -s * .4f)) }
        // Tumbleweed rolls across.
        val tk = t - c.cueAt[NoonThing.TUMBLEWEED.ordinal]
        if (tk in 0f..2.6f) { val x = r.left - r.width * .1f + r.width * 1.2f * tk / 2.6f; val bounce = abs(sin(tk * 6f)) * r.height * .05f; val rr = r.height * .045f; val p = Offset(x, base + r.height * .07f - rr - bounce)
            drawOval(Color.Black.copy(alpha = .15f), Offset(x - rr, base + r.height * .07f - rr * .2f), Size(rr * 2, rr * .4f))
            rotate(tk * 400f, p) { for (i in 0 until 7) drawArc(Color(0xFF9A7040), i * 50f, 220f, false, p - Offset(rr * (.6f + .06f * i), rr * (.6f + .05f * i)), Size(rr * (1.2f + .12f * i), rr * (1.2f + .1f * i)), style = Stroke(1.6f * density)) } }
        // A gust: streaks of dust.
        val wk = t - c.cueAt[NoonThing.WIND.ordinal]
        if (wk in 0f..2f) for (i in 0 until 9) { val y = base + r.height * (.02f + .14f * scatter(i, 21)) - r.height * .2f * scatter(i, 23); val x = r.left + ((wk * .9f + scatter(i, 22)) % 1.2f - .1f) * r.width; drawLine(Color(0xFFF4E2C0).copy(alpha = .55f * sin(NoonPi * wk / 2f)), Offset(x, y), Offset(x + r.width * .12f, y), 2 * density, StrokeCap.Round) }
        // The saloon doors swing.
        val dk = t - c.cueAt[NoonThing.DOOR.ordinal]; val dx = r.left + r.width * .365f; val dw = r.width * .07f; val dy = base - b * .38f
        val open = if (dk in 0f..2f) sin(dk * 8f) * exp(-dk * 1.6f) else 0f
        for (s in listOf(-1f, 1f)) { val w2 = dw / 2 * (1f - abs(open) * .7f); val x0 = if (s < 0) dx - dw / 2 else dx + dw / 2 - w2
            drawRect(Color(0xFF6A3A20), Offset(x0, dy), Size(w2, b * .26f)); for (j in 1..3) drawLine(Color(0xFF8A5A30), Offset(x0, dy + b * .065f * j), Offset(x0 + w2, dy + b * .065f * j), 1.2f * density) }
        boardWords(ink, "SALOON", Offset(r.left + r.width * .365f, base - b * 1.25f + 14 * density), 11f, Color(0xFF5A2E1A))
        // The cowboys.
        val v = c.verdict; val since = t - c.shownAt
        for (who in 0..1) {
            val wins = v != null && v.winner == who; val loses = v != null && v.winner != who
            val draw = when { v == null -> 0f; v.end == NoonEnd.EARLY && loses -> glide(since, 0f, .12f); v.end == NoonEnd.EARLY -> 0f; wins -> glide(since, 0f, .1f); else -> glide(since, .05f, .25f) * .6f }
            val hat = if (v != null && v.end == NoonEnd.DRAW && loses) since else -1f
            val fumble = if (v != null && v.end == NoonEnd.EARLY && loses) since else -1f
            val tense = if (stage == NoonStage.WAIT) min(1f, (t - c.waitAt) / 3f) else 0f
            drawNoonCowboy(lay.feet(who), lay.tall, if (who == 0) 1f else -1f, who, t + who * 1.7f, draw, hat, fumble, tense, if (wins && v.end == NoonEnd.DRAW) since else -1f, dark)
        }
        c.motes.each { m -> val f = lay.feet(m.kind); drawCircle(m.color.copy(alpha = 1f - m.k), m.r * lay.tall, f + Offset(m.x * lay.tall, -lay.tall * .95f + m.y * lay.tall)) }
    }
    // The pads.
    for (who in 0..1) { val p = lay.pads[who] ?: continue; val col = if (who == 0) NoonBlue else NoonRed
        val bell = c.bellAt > 0f && stage == NoonStage.WAIT
        val (label, sub) = when (stage) { NoonStage.READY -> "Start" to "touch to begin the duel"; NoonStage.STEADY, NoonStage.WAIT -> if (bell) "Draw!" to "tap now!" else "Wait…" to "tap only at the bell"; NoonStage.SHOW -> (if (c.verdict?.winner == who) "Round won" else "Round lost") to "" }
        drawPartyPad(p, if (bell) Color(0xFFE8A11E) else col, ink, label, sub, lay.turn(who), c.press[who], if (bell) .5f + .5f * sin(t * 18f) else 0f, dim = stage == NoonStage.WAIT && !bell) }
    val big = min(r.width, r.height) * .156f
    drawShout(ink, c.shout, t - c.shoutAt, Offset(r.center.x, r.top + r.height * .18f), big, c.shoutColour, if (c.shout == "Steady…") 1.2f else 1.5f)
    val nk = t - c.noteAt
    if (nk in 0f..2.4f && c.note.isNotEmpty()) { val a = 1f - glide(nk, 2f, 2.4f); val at = Offset(r.center.x, r.bottom - r.height * .08f); val w = min(r.width * .9f, (c.note.length * 8.5f + 30f) * density); val h = 28.dp.toPx()
        drawRoundRect(Color(0xFF2A1A10).copy(alpha = .6f * a), at - Offset(w / 2, h / 2), Size(w, h), CornerRadius(h / 2)); boardWords(ink, c.note, at, 14f, Color.White.copy(alpha = a)) }
}

/**
 * A cowboy side on, feet at [f], [tall] high, looking along [face] (1 right, -1 left). [draw] 0..1 brings the gun
 * up; [hat] seconds since his hat was shot off (-1 none); [fumble] seconds since he drew too soon; [fire] seconds
 * since he fired; [tense] 0..1 makes him crouch a little as the wait goes on.
 */
private fun DrawScope.drawNoonCowboy(f: Offset, tall: Float, face: Float, who: Int, t: Float, draw: Float, hat: Float, fumble: Float, tense: Float, fire: Float, dark: Boolean) {
    val h = tall; val team = if (who == 0) NoonBlue else NoonRed; val skin = if (who == 0) Color(0xFFF0C39B) else Color(0xFFB97A52)
    val hatCol = if (who == 0) Color(0xFFD8B07A) else Color(0xFF2A2228); val jeans = if (who == 0) Color(0xFF3A5A8A) else Color(0xFF4A4458); val leather = Color(0xFF7A4A2A)
    fun p(x: Float, y: Float) = Offset(f.x + x * h * face, f.y - y * h)
    val breathe = sin(t * 2.2f) * .004f; val recoil = if (fire in 0f..0.32f) sin(NoonPi * fire / .32f) else 0f
    val crouch = tense * .034f + recoil * .018f; val shock = hat in 0f..1.5f; val sad = fumble >= 0f
    drawOval(Color.Black.copy(alpha = .22f), Offset(f.x - h * .17f, f.y - h * .025f), Size(h * .34f, h * .05f))
    // Legs and boots, a wide stance.
    for ((x0, x1) in listOf(-.04f to -.1f, .04f to .09f)) {
        val knee = p(x1 + .018f + crouch, .29f - crouch * .5f)
        drawLine(jeans, p(x0, .48f - crouch), knee, h * .09f, StrokeCap.Round)
        drawLine(jeans.lit(-.1f), knee, p(x1, .1f), h * .076f, StrokeCap.Round)
        val boot = Path().apply { val a = p(x1 - .045f, .13f); val b2 = p(x1 + .045f, .13f); val c2 = p(x1 + .1f, .0f); val d = p(x1 - .05f, 0f); moveTo(a.x, a.y); lineTo(b2.x, b2.y); lineTo(c2.x, c2.y); lineTo(d.x, d.y); close() }
        drawPath(boot, Color(0xFF4A2A18)); drawLine(Color(0xFFC0C8D0), p(x1 - .06f, .03f), p(x1 - .09f, .03f), h * .012f)
    }
    val y0 = breathe - crouch
    // Back arm, behind the body.
    drawLine(team.lit(-.25f), p(-.03f, .77f + y0), p(-.09f, .6f + y0), h * .06f, StrokeCap.Round); drawLine(team.lit(-.25f), p(-.09f, .6f + y0), p(-.08f, .5f + y0), h * .055f, StrokeCap.Round); drawCircle(skin.lit(-.1f), h * .03f, p(-.08f, .49f + y0))
    // Body: shirt, waistcoat, belt and holster.
    val body = Path().apply { val a = p(-.09f, .8f + y0); val b2 = p(.08f, .8f + y0); val c2 = p(.075f, .47f + y0); val d = p(-.08f, .47f + y0); moveTo(a.x, a.y); lineTo(b2.x, b2.y); lineTo(c2.x, c2.y); lineTo(d.x, d.y); close() }
    drawPath(body, Brush.horizontalGradient(listOf(team.lit(.1f), team.lit(-.15f)), f.x - h * .1f, f.x + h * .1f))
    val vest = Path().apply { val a = p(.0f, .8f + y0); val b2 = p(.075f, .79f + y0); val c2 = p(.07f, .5f + y0); val d = p(.03f, .52f + y0); moveTo(a.x, a.y); lineTo(b2.x, b2.y); lineTo(c2.x, c2.y); lineTo(d.x, d.y); close() }
    drawPath(vest, leather); drawCircle(Color(0xFFFFD23F), h * .014f, p(.045f, .72f + y0))
    drawLine(Color(0xFF3A2414), p(-.085f, .48f + y0), p(.08f, .48f + y0), h * .035f); drawRect(Color(0xFFE6C060), p(.0f, .495f + y0) - Offset(h * .02f, 0f), Size(h * .04f, h * .03f))
    val holster = p(.075f, .44f + y0); drawRoundRect(leather.lit(-.15f), holster - Offset(h * .025f, 0f), Size(h * .05f, h * .13f), CornerRadius(h * .02f))
    val gunOut = draw > .3f || fumble >= 0f
    if (!gunOut) drawRoundRect(Color(0xFF5A3A24), p(.07f, .5f + y0) - Offset(h * .015f, 0f), Size(h * .035f, h * .07f), CornerRadius(h * .01f))
    // Neck scarf and head.
    val head = p(.015f, .9f + y0); val hr = h * .075f
    drawPath(Path().apply { val a = p(-.05f, .82f + y0); val b2 = p(.07f, .82f + y0); val c2 = p(.03f, .74f + y0); moveTo(a.x, a.y); lineTo(b2.x, b2.y); lineTo(c2.x, c2.y); close() }, team.lit(-.35f))
    drawCircle(SafeBrush.radialGradient(listOf(skin.lit(.15f), skin, skin.lit(-.2f)), head - Offset(h * .02f * face, h * .02f), hr * 1.3f), hr, head)
    drawCircle(skin.lit(-.05f), hr * .28f, p(.085f, .895f + y0))
    // Eye: narrowed while waiting, wide when his hat flies or he fumbles; blinks now and then.
    val eye = p(.05f, .915f + y0); val blink = (t % 3.7f) < .12f
    if (shock || sad) { drawCircle(Color.White, hr * .26f, eye); drawCircle(Color(0xFF241A16), hr * .12f, eye + Offset(hr * .05f * face, 0f)) }
    else if (blink) drawLine(Color(0xFF241A16), eye - Offset(hr * .2f, 0f), eye + Offset(hr * .2f, 0f), hr * .08f, StrokeCap.Round)
    else { drawOval(Color.White, eye - Offset(hr * .22f, hr * .12f), Size(hr * .44f, hr * .24f)); drawCircle(Color(0xFF241A16), hr * .1f, eye + Offset(hr * .07f * face, 0f)) }
    drawLine(Color(0xFF3A2414), p(.02f, .955f + y0 - (if (shock) .015f else 0f)), p(.08f, (if (shock || sad) .955f else .94f) + y0), hr * .12f, StrokeCap.Round)
    // Moustache for red, a little smile or frown for blue.
    if (who == 1) drawPath(Path().apply { val a = p(.03f, .87f + y0); val b2 = p(.1f, .875f + y0); val c2 = p(.11f, .85f + y0); val d = p(.06f, .86f + y0); moveTo(a.x, a.y); quadraticTo(b2.x, b2.y, c2.x, c2.y); quadraticTo(d.x, d.y, a.x, a.y); close() }, Color(0xFF1E1410))
    if (shock || sad) drawCircle(Color(0xFF5A2A20), hr * .1f, p(.07f, .855f + y0)) else drawLine(Color(0xFF5A2A20), p(.045f, .86f + y0), p(.08f, .855f + y0), hr * .07f, StrokeCap.Round)
    if (tense > .6f && (t % 2.4f) < 1.4f) { val dp = p(-.02f, .95f + y0) + Offset(0f, (t % 2.4f) * h * .04f); drawCircle(Color(0xFFBFE6FF), hr * .1f, dp) }
    // Hat: on his head, or spinning off if it was shot.
    val hatAt = if (hat >= 0f) head + Offset(-face * h * .35f * min(hat, .9f), -h * (.5f * min(hat, 1f) - .55f * max(0f, hat - .45f) * min(hat, 1f)) ) else head
    val hatTurn = if (hat >= 0f) -face * min(hat, 1f) * 320f else 0f
    rotate(hatTurn, hatAt) {
        val brim = hatAt - Offset(0f, hr * .7f)
        drawOval(hatCol.lit(-.15f), brim - Offset(h * .15f, h * .022f), Size(h * .3f, h * .044f))
        drawRoundRect(Brush.verticalGradient(listOf(hatCol.lit(.15f), hatCol), brim.y - h * .11f, brim.y), brim - Offset(h * .07f, h * .11f), Size(h * .14f, h * .11f), CornerRadius(h * .04f, h * .04f))
        drawRect(team, brim - Offset(h * .07f, h * .03f), Size(h * .14f, h * .022f))
        drawLine(hatCol.lit(-.3f), brim - Offset(0f, h * .11f), brim - Offset(0f, h * .085f), h * .01f)
    }
    // Gun arm: hovering by the holster, then up and level.
    val sh = p(.03f, .77f + y0); val k = draw; val twitch = if (draw == 0f && tense > 0f) sin(t * 13f) * .006f * tense else 0f
    val elbow = p(.07f + .08f * k, .64f + .11f * k + y0); val hand = p(.1f + .17f * k + twitch - recoil * .025f, .53f + .22f * k + y0 + recoil * .038f)
    drawLine(team, sh, elbow, h * .06f, StrokeCap.Round); drawLine(team, elbow, hand, h * .055f, StrokeCap.Round)
    if (fumble >= 0f) {
        // The gun slips out and lands in the dust.
        val fall = min(1f, fumble / .45f); val gp = Offset(hand.x + face * h * .05f * fall, hand.y + (f.y - hand.y - h * .02f) * fall * fall)
        rotate(face * fall * 140f, gp) { drawNoonGun(gp, h, face) }
    } else if (gunOut) drawNoonGun(hand, h, face)
    drawCircle(skin, h * .032f, hand)
    if (fire in 0f..0.25f) { val tip = hand + Offset(face * h * .14f, -h * .025f); val s = h * (.05f + .1f * fire)
        val star = Path(); for (i in 0 until 12) { val a = i * NoonPi / 6; val rr = if (i % 2 == 0) s else s * .45f; val q = tip + Offset(cos(a) * rr * 1.3f, sin(a) * rr); if (i == 0) star.moveTo(q.x, q.y) else star.lineTo(q.x, q.y) }; star.close()
        drawPath(star, Color(0xFFFFE27A).copy(alpha = 1f - fire / .25f)); drawCircle(Color.White.copy(alpha = 1f - fire / .25f), s * .35f, tip) }
    if (fire in 0f..1.4f) for (i in 0 until 3) { val q = hand + Offset(face * h * (.15f + .03f * i), -h * (.03f + fire * .12f + i * .03f)); drawCircle(Color(0xFFEDEDED).copy(alpha = (.5f - fire * .35f).coerceAtLeast(0f)), h * (.02f + fire * .03f + .01f * i), q) }
}

private fun DrawScope.drawNoonGun(hand: Offset, h: Float, face: Float) {
    val x = hand.x; val y = hand.y
    drawRoundRect(Color(0xFF6A4428), Offset(x - h * .015f, y - h * .005f), Size(h * .03f, h * .055f), CornerRadius(h * .01f))
    drawRect(Color(0xFF8A929C), Offset(min(x, x + face * h * .13f), y - h * .035f), Size(h * .13f, h * .025f))
    drawCircle(Color(0xFF6A727C), h * .022f, Offset(x + face * h * .035f, y - h * .022f))
    drawLine(Color(0xFFC0C8D0), Offset(x + face * h * .02f, y - h * .03f), Offset(x + face * h * .12f, y - h * .03f), h * .006f)
}

// ==================== HOW TO PLAY AND COVER ====================

private fun DrawScope.noonMoment(t: Float, ink: TextMeasurer, stage: NoonStage, setUp: (NoonScene) -> Unit) {
    val c = NoonScene(); c.clock = t; setUp(c); val lay = NoonLayout(size, true); drawNoonTown(lay, Look.dark); drawNoonPlay(lay, c, stage, true, Look.dark, ink)
}

internal val NoonGuide = listOf(
    GuidePage("Wait for the bell", "Two gunslingers wait in the street. When the bell rings and Draw! appears, tap your pad.", 3.2f) { t, ink ->
        noonMoment(t, ink, NoonStage.WAIT) { c -> c.waitAt = 0f; c.bellAt = 1.6f; if (t >= 1.6f) { c.shout = "Draw!"; c.shoutAt = 1.6f; c.shoutColour = Color(0xFFFFD23F) } }
    },
    GuidePage("First to draw wins", "The quickest tap shoots the other hat clean off. You see each time to the hundredth.", 3.0f) { t, ink ->
        noonMoment(t, ink, if (t < 1f) NoonStage.WAIT else NoonStage.SHOW) { c -> c.bellAt = .3f; if (t >= 1f) { c.verdict = NoonVerdict(0, NoonEnd.DRAW, listOf(.27f, .41f)); c.shownAt = 1f; c.note = "Blue 0.27 s, Red 0.41 s"; c.noteAt = 1f } }
    },
    GuidePage("Never too soon", "Crows, doors and tumbleweed are not the bell. Draw too soon and the round goes to the other side.", 3.4f) { t, ink ->
        noonMoment(t, ink, if (t < 1.8f) NoonStage.WAIT else NoonStage.SHOW) { c -> c.waitAt = 0f; c.cueAt[NoonThing.TUMBLEWEED.ordinal] = 0f; c.cueAt[NoonThing.CROW.ordinal] = .2f; if (t >= 1.8f) { c.verdict = NoonVerdict(0, NoonEnd.EARLY, listOf(null, -.4f)); c.shownAt = 1.8f; c.shout = "Too soon!"; c.shoutAt = 1.8f } }
    },
    GuidePage("Best of five", "First to three rounds wins the duel. The computer draws a little faster every level.", 2.4f) { t, ink ->
        noonMoment(t, ink, NoonStage.READY) { }
    }
)

internal fun DrawScope.drawNoonCover() {
    val h = min(size.width, size.height) * .9f; val c = center
    drawCircle(Brush.verticalGradient(listOf(Color(0xFF3D9BEA), Color(0xFFFCE7B8)), c.y - h / 2, c.y + h * .2f), h * .5f, c)
    clipRect(c.x - h / 2, c.y - h / 2, c.x + h / 2, c.y + h / 2) {
        drawCircle(Color(0xFFFFF6D0), h * .08f, c + Offset(h * .18f, -h * .28f))
        drawRect(Color(0xFFF0CC90), Offset(c.x - h / 2, c.y + h * .18f), Size(h, h * .4f))
        drawNoonCowboy(c + Offset(-h * .2f, h * .3f), h * .62f, 1f, 0, 1f, 1f, -1f, -1f, 0f, .05f, false)
        drawNoonCowboy(c + Offset(h * .24f, h * .3f), h * .52f, -1f, 1, 2f, .2f, .35f, -1f, 0f, -1f, false)
    }
    drawCircle(Color.White.copy(alpha = .85f), h * .5f, c, style = Stroke(h * .022f))
}
