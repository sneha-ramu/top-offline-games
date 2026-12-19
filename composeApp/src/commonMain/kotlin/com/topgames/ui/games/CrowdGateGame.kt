package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.FoleyEffect
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

@Composable
internal fun CrowdGateGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { CrowdGateScreen(game, state, store, endless) }
}

private fun still(s: CrowdState) = s.copy(doors = s.doors.map { it.copy() }.toMutableList(), blocks = s.blocks.toMutableList())

@Composable
private fun CrowdGateScreen(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<CrowdState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.castle > 0f && it.base > 0f }
    val s = remember(session) { saved?.let { still(it) } ?: CrowdGate.new(level, Random.nextInt(1, 1_000_000), endless) }
    var calm by remember(session) { mutableStateOf(still(s)) }; var finished by remember(session) { mutableStateOf(false) }; var cheer by remember(session) { mutableStateOf<String?>(null) }; var begun by remember(session) { mutableStateOf(saved != null) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { calm }

    val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer(64); val sparks = remember(session) { Sparks() }; val book = rememberSpriteBook(session); val clock = rememberWorldClock(session); val keys = remember(session) { WorldKeys() }; val night = Look.dark
    var room by remember { mutableStateOf(Size(1f, 1f)) }; val hold = remember(session) { floatArrayOf(0f, 0f) }; val last = remember(session) { HashMap<String, Float>() }; val feel = remember(session) { CrowdFeel() }
    fun rarely(what: String, gap: Float, act: () -> Unit) { if (clock.time - (last[what] ?: -9f) >= gap) { last[what] = clock.time; act() } }
    fun champion() { if (CrowdGate.champion(s)) { haptic.performHapticFeedback(HapticFeedbackType.LongPress) } }
    fun tell(e: CrowdEvent) { val v = CrowdView(room); val at = v.p(e.x, e.y, .5f); val u = v.u * v.s(e.y); when (e.kind) {
        "go" -> { feel.kick = 1f; rarely("go", .13f) { store.playClip("crowd_go.wav", (0..3).random(), .40f) } }
        "door" -> { feel.door[e.n] = clock.time; rarely("door", .12f) { store.playEffect(FoleyEffect.SUGAR_POP, (clock.time * 3).toInt() % 6) }; rarely("doorspark", .05f) { sparks.burst(at, Color(0xFF8FDCF7), u, 2) } }
        "plus" -> { store.playEffect(FoleyEffect.SUGAR_POP, 7); sparks.burst(at, Color(0xFFFFE27A), u * 1.3f, 12); sparks.say("+${e.n}", at, Color(0xFFFFE27A)) }
        "puff" -> rarely("puff", .035f) { feel.puff(e.x, e.y, clock.time); rarely("puffs", .10f) { store.playClip("crowd_puff.wav", (0..4).random(), .30f) } }
        "hit" -> { feel.hit = 1f; rarely("hit", .07f) { store.playEffect(FoleyEffect.WOOD_THUD); sparks.burst(v.p(e.x * .6f, CrowdGate.LONG - .4f, .9f), listOf(Color(0xFFE9D8C8), Color(0xFFFF8A7A), Color(0xFFFFE27A)).random(), u * 1.2f, 3) }; if (e.n > 5) { sparks.say("-${e.n}", v.p(0f, CrowdGate.LONG, 2.5f), Color.White, true); haptic.performHapticFeedback(HapticFeedbackType.LongPress) } }
        "ouch" -> { rarely("ouch", .10f) { feel.ouch = 1f; store.playEffect(FoleyEffect.CUSHION_THUD); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); sparks.burst(at, Color(0xFFFF8A7A), u, 5) } }
        "horn" -> rarely("horn", 3f) { store.playClip("crowd_horn.wav", gain = .5f) }
        "champ" -> { store.playEffect(FoleyEffect.SUGAR_SPECIAL); sparks.burst(at, Color(0xFFFFE27A), u * 1.4f, 16) }
        "fall" -> { cheer = if (endless) "Castle ${s.fort} is yours!" else "Castle taken!"; store.playEffect(FoleyEffect.SUGAR_BURST); store.playClip("farm_build.wav"); haptic.performHapticFeedback(HapticFeedbackType.LongPress); for (k in 0..7) sparks.burst(v.p(-3f + k * .9f, CrowdGate.LONG, .6f + k % 3), listOf(Color(0xFFFFD45E), Color(0xFFFF8FB3), Color(0xFF8FDCF7), Color(0xFFE9D8C8))[k % 4], v.u * 1.5f, 10) }
        "next" -> { cheer = null; store.playEffect(FoleyEffect.SUGAR_WIN); store.updateVaultBestScore(game, s.score) } } }

    WorldLoop(clock, running = !finished) { dt ->
        if (keys.x != 0) { hold[1] = (hold[1] + keys.x * dt * 8f).coerceIn(-4.2f, 4.2f); begun = true }; s.aim += (hold[1] - s.aim) * .30f; val fire = hold[0] > 0f || keys.x != 0 || keys.y < 0; if (fire) begun = true
        if (begun) CrowdGate.step(s, dt, fire); for (q in s.events) tell(q); s.events.clear(); feel.step(dt)
        rarely("save", .25f) { calm = still(s) }
        if (!finished && CrowdGate.won(s) && s.fallen > 1.3f) finished = true; if (!finished && CrowdGate.lost(s)) finished = true
    }
    LaunchedEffect(finished) { if (!finished) return@LaunchedEffect; calm = still(s)
        if (CrowdGate.won(s)) { delay(300); store.recordVaultWin(game, s.score + s.base.toInt(), "Castle taken!", CrowdGate.stars(s)) }
        else { store.updateVaultBestScore(game, s.score); delay(600); store.recordVaultLoss(game, if (endless) "${s.fort - 1} castles taken" else "So close!", "Send more runners through the gates before the red ones come down.") } }

    WorldTable(
        top = { m, _ -> Surface(m, shape = RoundedCornerShape(24.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 8.dp) { Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            @Composable fun line(icon: androidx.compose.ui.graphics.vector.ImageVector, words: String, part: Float, color: Color, value: String) = Row(Modifier.semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { Icon(icon, null, Modifier.size(20.dp), tint = color); Text(words, Modifier.width(78.dp), fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false); Box(Modifier.weight(1f).height(14.dp).clip(CircleShape).background(Look.CreamDeep)) { Box(Modifier.fillMaxHeight().fillMaxWidth(part.coerceIn(0f, 1f)).clip(CircleShape).background(color)) }; Text(value, Modifier.widthIn(min = 34.dp), fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false) }
            line(Icons.Rounded.Castle, if (endless) "Castle ${calm.fort}" else "Castle", calm.castle / calm.castleMax, Color(0xFFE0455A), "${kotlin.math.ceil(calm.castle).toInt()}"); line(Icons.Rounded.Favorite, "Our home", calm.base / 100f, Color(0xFF3F8FE0), "${kotlin.math.ceil(calm.base).toInt()}")
        } } },
        tools = { m, wide -> ToolGrid(m, wide, { ToolTile(it, Icons.Rounded.EmojiEvents, if (calm.charge >= CrowdGate.FULL) "Champion!" else "Champion", if (calm.charge >= CrowdGate.FULL) 1 else null, active = calm.charge >= CrowdGate.FULL, ready = calm.charge >= CrowdGate.FULL && !finished) { champion() } }, { ToolTile(it, Icons.Rounded.Pause, "Pause", ready = !finished) { store.playTap(); clock.paused = true } }, { EndlessTool(it, store, game.id, endless, !state.dailyModeActive && !finished) }) }
    ) { _ ->
        Canvas(Modifier.fillMaxSize().semantics { contentDescription = "Hold to send runners, slide to aim. The castle has ${calm.castle.toInt()} left, our home ${calm.base.toInt()}" }
            .worldKeys(keys) { x, y -> if (x == 0 && y == 0) champion() }
            .pointerInput(session) { awaitEachGesture { val down = awaitFirstDown(); fun aim(x: Float) { hold[1] = ((x - room.width / 2) / CrowdView(room).u).coerceIn(-4.2f, 4.2f) }; aim(down.position.x)
                hold[0] = 1f
                try {
                    while (true) {
                        val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if (!c.pressed || c.isConsumed) break
                        c.consume()
                        aim(c.position.x)
                    }
                } finally {
                    hold[0] = 0f
                } } }
        ) { clock.frame; room = size; drawCrowd(CrowdView(size), s, feel, book, ink, clock.time, night, hold[0] > 0f) }
        SparkLayer(sparks, Modifier.fillMaxSize()); Cheer(cheer)
        if (!begun) WorldHint("Hold to send them, slide to aim", Modifier.align(Alignment.BottomCenter).padding(bottom = 116.dp))
        WorldPauseCard(clock)
    }
}

/** Short-lived feelings of the picture: recoil, shaking, puffs of dust. */
private class CrowdFeel { var kick = 0f; var hit = 0f; var ouch = 0f; val door = FloatArray(12) { -9f }; val px = FloatArray(40); val py = FloatArray(40); val pt = FloatArray(40) { -9f }; var next = 0
    fun puff(x: Float, y: Float, t: Float) { px[next] = x; py[next] = y; pt[next] = t; next = (next + 1) % 40 }
    fun step(dt: Float) { kick *= .80f; hit *= .86f; ouch *= .90f } }

// ==================== DRAWING ====================

/** We look along the field from behind and above; what is far away is smaller. */
internal class CrowdView(val size: Size) { val u = minOf(size.width / 10.9f, size.height / 13.4f); private val cx = size.width / 2; private val near = size.height * .905f; private val far = near - minOf(size.height * .66f, u * 13f); private val sky = (far - near * s(22f)) / (1 - s(22f))
    fun s(y: Float) = 30f / (30f + y)
 fun p(x: Float, y: Float, z: Float = 0f): Offset { val k = s(y); return Offset(cx + x * u * k, sky + (near - sky) * k - z * u * k * .92f) } }

internal class CrowdLook(val top: Color, val low: Color, val a: Color, val b: Color, val side: Color, val leaf: Color)
internal val CrowdLooks = listOf(CrowdLook(Color(0xFF8ADCF5), Color(0xFF3FA6DD), Color(0xFFFDF3DF), Color(0xFFF3E0BF), Color(0xFFC99A63), Color(0xFF5DB35A)), CrowdLook(Color(0xFFFFD9A6), Color(0xFFEE9A62), Color(0xFFFFF0DC), Color(0xFFFBDCB8), Color(0xFFB9694A), Color(0xFF7FB04A)), CrowdLook(Color(0xFFBFE3C4), Color(0xFF58A87C), Color(0xFFE6F4C9), Color(0xFFD3E8AC), Color(0xFF8A6A48), Color(0xFF3F9D62)), CrowdLook(Color(0xFFD9D3FA), Color(0xFF8D7FD9), Color(0xFFFBF4FF), Color(0xFFEADFFA), Color(0xFF8A6FC0), Color(0xFFEE8FBB)), CrowdLook(Color(0xFFE2F2FF), Color(0xFF8FC0EA), Color(0xFFFFFFFF), Color(0xFFE7F0FB), Color(0xFF8FA6CB), Color(0xFF5FA58A)))

/** A little runner with a bobble hat, drawn once for each of six steps. [team] 0 ours, seen from behind; 1 theirs, coming towards us. */
internal fun DrawScope.drawRunner(feet: Offset, h: Float, team: Int, step: Float, big: Boolean = false) {
    val c = if (team == 0) Color(0xFF3F8FE8) else Color(0xFFE8475A); val w = wave(step); val bob = abs(wave(step)) * h * .06f; shade(feet + Offset(h * .05f, 0f), h * .26f, h * .09f, .26f)
    val hip = feet - Offset(0f, h * .22f + bob); for (m in intArrayOf(-1, 1)) { val lift = maxOf(0f, m * w) * h * .13f; val foot = feet + Offset(m * h * .10f, -lift); stick(hip + Offset(m * h * .07f, 0f), foot - Offset(0f, h * .03f), h * .10f, c.dim(.35f)); drawOval(Color(0xFF3B3357), foot - Offset(h * .075f, h * .05f), Size(h * .15f, h * .085f)) }
    for (m in intArrayOf(-1, 1)) { val a = hip + Offset(m * h * .19f, -h * .23f); val b = a + Offset(m * h * .05f, h * (.12f - .10f * m * w)); stick(a, b, h * .085f, c.dim(.15f)); drawCircle(Color(0xFFFFD9B8), h * .05f, b) }
    drawRoundRect(Brush.linearGradient(listOf(c.warm(.35f), c, c.dim(.25f)), hip - Offset(h * .18f, h * .34f), hip + Offset(h * .18f, 0f)), hip - Offset(h * .18f, h * .34f), Size(h * .36f, h * .38f), CornerRadius(h * .15f)); if (big) { drawRect(Color(0xFFFFD45E), hip - Offset(h * .18f, h * .08f), Size(h * .36f, h * .07f)) }
    val head = hip - Offset(0f, h * .46f); ball(head, h * .195f, Color(0xFFFFD9B8))
    if (team == 1) for (m in intArrayOf(-1, 1)) { drawOval(Color(0xFF3B2230), head + Offset(m * h * .075f - h * .025f, -h * .0f), Size(h * .05f, h * .075f)); drawLine(Color(0xFF6B2A33), head + Offset(m * h * .035f, -h * .015f), head + Offset(m * h * .12f, -h * .05f), h * .03f, StrokeCap.Round) } else drawArc(Color(0xFF7A4A34), 0f, 180f, true, head - Offset(h * .185f, h * .13f), Size(h * .37f, h * .30f))
    drawArc(Brush.horizontalGradient(listOf(c.warm(.35f), c.dim(.15f)), head.x - h * .2f, head.x + h * .2f), 180f, 180f, true, head - Offset(h * .21f, h * .24f), Size(h * .42f, h * .40f)); drawRoundRect(if (team == 0) Color.White else Color(0xFFFFD9CC), head - Offset(h * .22f, h * .075f), Size(h * .44f, h * .075f), CornerRadius(h * .035f))
    if (big) { val t = head - Offset(0f, h * .20f); val g = if (team == 0) Color(0xFFFFD45E) else Color(0xFFD8C4B8); poly(g, t + Offset(-h * .16f, 0f), t + Offset(-h * .19f, -h * .17f), t + Offset(-h * .07f, -h * .07f), t + Offset(0f, -h * .21f), t + Offset(h * .07f, -h * .07f), t + Offset(h * .19f, -h * .17f)); poly(g, t + Offset(-h * .16f, 0f), t + Offset(h * .07f, -h * .07f), t + Offset(h * .19f, -h * .17f), t + Offset(h * .16f, 0f)); drawCircle(Color(0xFFFF5A7A), h * .03f, t - Offset(0f, h * .04f)) } else ball(head - Offset(0f, h * .25f), h * .065f, if (team == 0) Color(0xFFFFD45E) else Color(0xFF8A2A3C))
}

private fun DrawScope.crowdBox(v: CrowdView, x: Float, y: Float, w: Float, d: Float, h: Float, c: Color, z: Float = 0f) { val a = v.p(x - w / 2, y - d / 2, z); val b = v.p(x + w / 2, y - d / 2, z); val at = v.p(x - w / 2, y - d / 2, z + h); val bt = v.p(x + w / 2, y - d / 2, z + h); val ct = v.p(x + w / 2, y + d / 2, z + h); val dt = v.p(x - w / 2, y + d / 2, z + h); patch(at, bt, ct, dt, c.warm(.30f)); patch(a, b, bt, at, Brush.verticalGradient(listOf(c, c.dim(.18f)), at.y, a.y)); drawLine(Color.White, at, bt, v.u * .03f, alpha = .4f) }

/** The other castle. [hurt] 0 whole, 1 nearly down; [fall] runs from 0 to 1 while it tumbles. */
internal fun DrawScope.drawCrowdCastle(foot: Offset, u: Float, c: Color, hurt: Float, fall: Float, t: Float) {
    val stone = Color(0xFFF1E4D6); fun tower(x: Float, w: Float, h: Float, k: Int) { val q = soft(fall, k * .12f, k * .12f + .6f); if (q >= 1f) return; val o = foot + Offset(x * u, 0f); withTransform({ rotate((if (x < 0f) -1 else 1) * q * 50f, o); translate(0f, q * q * u * 1.6f) }) { val tl = o - Offset(w / 2 * u, h * u)
        drawRoundRect(Brush.horizontalGradient(listOf(stone.warm(.3f), stone, stone.dim(.30f)), tl.x, tl.x + w * u), tl, Size(w * u, h * u), CornerRadius(u * .06f), 1f - q * .5f); for (r in 0 until (h / .42f).toInt()) for (j in 0..2) if ((r + j + k) % 3 == 0) drawRoundRect(stone.dim(.16f), tl + Offset((.12f + j * .3f) * w * u, (.15f + r * .42f) * u), Size(w * u * .22f, u * .13f), CornerRadius(u * .04f), alpha = .8f)
        val win = tl + Offset(w * u * .36f, u * .40f); drawRoundRect(Color(0xFF5A3A4E), win, Size(w * u * .28f, u * .42f), CornerRadius(w * u * .14f)); drawRoundRect(Color(0xFFFFD27A), win + Offset(u * .03f, u * .05f), Size(w * u * .28f - u * .06f, u * .34f), CornerRadius(w * u * .12f), alpha = .8f)
        poly(Brush.horizontalGradient(listOf(c.warm(.25f), c, c.dim(.30f)), tl.x - u * .12f, tl.x + (w + .12f) * u), tl + Offset(-u * .14f, u * .04f), tl + Offset(w * u + u * .14f, u * .04f), tl + Offset(w * u / 2, -u * (.75f + w * .25f))); drawOval(c.dim(.32f), tl + Offset(-u * .14f, -u * .06f), Size(w * u + u * .28f, u * .20f)); val top = tl + Offset(w * u / 2, -u * (.72f + w * .25f)); stick(top, top - Offset(0f, u * .5f), u * .04f, Color(0xFF7A5A50)); val f = wave(t * .8f + k * .3f) * u * .06f; poly(Color(0xFFFFD45E), top - Offset(0f, u * .5f), top + Offset(u * .42f, -u * .40f + f), top + Offset(u * .05f, -u * .20f)) } }
    shade(foot + Offset(u * .3f, 0f), u * 3.4f, u * .5f, .24f); tower(-1.55f, .95f, 2.5f, 1); tower(1.55f, .95f, 2.5f, 2); tower(0f, 1.25f, 3.1f, 0)
    val q = soft(fall, .2f, .9f); if (q < 1f) { val h = 1.55f * (1f - q); val tl = foot - Offset(2.7f * u, h * u); drawRect(Brush.verticalGradient(listOf(stone.warm(.15f), stone.dim(.12f)), tl.y, foot.y), tl, Size(5.4f * u, h * u)); if (q == 0f) { for (k in 0..8) drawRect(stone.warm(.1f), tl + Offset(k * .62f * u, -u * .24f), Size(u * .40f, u * .26f)); for (r in 0..2) for (k in 0..8) if ((r * 2 + k) % 3 == 0) drawRoundRect(stone.dim(.15f), tl + Offset((k * .6f + r * .2f) * u, (.15f + r * .42f) * u), Size(u * .36f, u * .15f), CornerRadius(u * .04f), alpha = .8f)
        val d = foot - Offset(u * .58f, u * 1.18f); drawRoundRect(c.dim(.35f), d - Offset(u * .1f, u * .1f), Size(u * 1.36f, u * 1.28f), CornerRadius(u * .6f)); drawRect(c.dim(.35f), d + Offset(-u * .1f, u * .5f), Size(u * 1.36f, u * .68f)); drawRoundRect(Color(0xFF3B2638), d, Size(u * 1.16f, u * 1.18f), CornerRadius(u * .5f)); drawRect(Color(0xFF3B2638), d + Offset(0f, u * .5f), Size(u * 1.16f, u * .68f)); for (k in 1..3) drawLine(Color(0xFF8A6A58), d + Offset(u * .29f * k, u * .08f), d + Offset(u * .29f * k, u * .5f), u * .05f)
        for (k in 0 until (hurt * 7).toInt()) { val a = tl + Offset(u * (.5f + k * 37 % 43 * .1f), u * (.15f + k * 13 % 7 * .1f)); drawLine(Color(0xFF6B4A50), a, a + Offset(u * .16f, u * .22f), u * .045f); drawLine(Color(0xFF6B4A50), a + Offset(u * .16f, u * .22f), a + Offset(u * .06f, u * .44f), u * .04f); drawLine(Color(0xFF6B4A50), a + Offset(u * .16f, u * .22f), a + Offset(u * .32f, u * .30f), u * .03f) } } }
    if (fall > .3f) for (k in 0..10) { val z = soft(fall, .3f + k % 3 * .1f, .9f); drawRoundRect(stone.dim(.05f + k % 3 * .07f), foot + Offset((-2.6f + k * .52f) * u, -u * (.10f + k % 3 * .12f) * z), Size(u * .5f * z, u * .30f * z), CornerRadius(u * .07f)) }
}

private fun DrawScope.drawCrowdDoor(v: CrowdView, d: CrowdDoor, x: Float, ink: TextMeasurer, flash: Float) {
    val k = v.s(d.y); val u = v.u * k; val a = v.p(x - d.w / 2, d.y); val b = v.p(x + d.w / 2, d.y); val h = 1.75f * u; val full = d.kind == 0 || d.wait <= 0f; val c = if (d.kind == 0) Color(0xFF2E9BE8) else Color(0xFF35B86B); val on = if (full) c else Color(0xFF9AA3B5)
    drawOval(Color(0xFF1E0F3C), a + Offset(0f, -u * .06f), Size(b.x - a.x + u * .5f, u * .24f), .18f)
    drawRect(Brush.verticalGradient(listOf(on.warm(.30f).copy(alpha = .80f), on.copy(alpha = .55f)), a.y - h, a.y), Offset(a.x, a.y - h), Size(b.x - a.x, h)); if (!full) { val f = 1f - d.wait / 4.5f; drawRect(c.copy(alpha = .55f), Offset(a.x, a.y - h * f), Size(b.x - a.x, h * f)) }; drawRect(Color.White.copy(alpha = .20f), Offset(a.x, a.y - h), Size(b.x - a.x, h * .42f)); if (flash > 0f) drawRect(Color.White.copy(alpha = flash * .55f), Offset(a.x, a.y - h), Size(b.x - a.x, h))
    for (e in listOf(a, b)) { drawRoundRect(Brush.horizontalGradient(listOf(Color.White, Color(0xFFD5CFE4)), e.x - u * .13f, e.x + u * .13f), Offset(e.x - u * .13f, e.y - h - u * .12f), Size(u * .26f, h + u * .16f), CornerRadius(u * .1f)); ball(Offset(e.x, e.y - h - u * .18f), u * .17f, on.warm(.1f)) }; drawRoundRect(on.warm(.05f), Offset(a.x, a.y - h - u * .06f), Size(b.x - a.x, u * .15f), CornerRadius(u * .06f))
}
/** The number of a gate. Drawn after everybody, so that nobody runs in front of it and it shines at night. */
private fun DrawScope.drawCrowdNumber(v: CrowdView, d: CrowdDoor, x: Float, ink: TextMeasurer, flash: Float) { val u = v.u * v.s(d.y); val full = d.kind == 0 || d.wait <= 0f; worldText(ink, (if (d.kind == 0) "×" else "+") + d.n, v.p(x, d.y) - Offset(0f, u * .95f), u * (1.02f + flash * .2f), Color.White, if (!full) Color(0xFF5A6274) else if (d.kind == 0) Color(0xFF19558A) else Color(0xFF1D653B)) }

private fun DrawScope.drawCrowdDeck(v: CrowdView, look: CrowdLook, h: Float) { val e = 5.15f; patch(v.p(-e, -1.7f), v.p(e, -1.7f), v.p(e, -1.7f, -2.6f), v.p(-e, -1.7f, -2.6f), Brush.verticalGradient(listOf(look.side, look.side.dim(.4f)), v.p(0f, -1.7f).y, h)); val c = 8; val cw = e * 2 / c
    for (n in 12 downTo -1) for (k in 0 until c) { val y0 = maxOf(n * 2f, -1.7f); val x = -e + k * cw; val col = (if ((n + k) % 2 == 0) look.a else look.b); patch(v.p(x, y0), v.p(x + cw, y0), v.p(x + cw, n * 2f + 2f), v.p(x, n * 2f + 2f), look.b.dim(.10f)); val g = .035f; patch(v.p(x + g, y0 + g), v.p(x + cw - g, y0 + g), v.p(x + cw - g, n * 2f + 2f - g * 2), v.p(x + g, n * 2f + 2f - g * 2), Brush.linearGradient(listOf(col.warm(.25f), col), v.p(x, n * 2f + 2f), v.p(x + cw, y0)), 0f) }
    for (m in intArrayOf(-1, 1)) { val a = v.p(m * e, -1.7f); val b = v.p(m * e, 24f); val inn = if (m < 0) 1 else -1; poly(Color(0xFF1E0F3C).copy(alpha = if (m < 0) .17f else .06f), a, b, v.p(m * e + .6f * inn, 24f), v.p(m * e + .6f * inn, -1.7f)); val at = v.p(m * e, -1.7f, .42f); val bt = v.p(m * e, 24f, .42f); patch(a, b, bt, at, look.side.warm(if (m < 0) .12f else .30f)); patch(at, bt, v.p(m * (e + .26f), 24f, .42f), v.p(m * (e + .26f), -1.7f, .42f), look.side.warm(.55f)); for (n in 9 downTo 0) { val y = -1.1f + n * 2.3f; val z = v.u * v.s(y); val q = v.p(m * (e + .13f), y, .42f); drawRoundRect(Brush.horizontalGradient(listOf(Color.White, Color(0xFFD5CFE4)), q.x - z * .10f, q.x + z * .10f), q - Offset(z * .10f, z * (if (n % 2 == 1) 1.15f else .34f)), Size(z * .20f, z * (if (n % 2 == 1) 1.2f else .4f)), CornerRadius(z * .06f)); ball(q - Offset(0f, z * (if (n % 2 == 1) 1.22f else .42f)), z * .15f, if (n % 2 == 1) Color(0xFFFFD45E) else look.leaf.warm(.15f)) } } }
private val slots = IntArray(96); private val chain = IntArray(1100)
private fun DrawScope.drawCrowd(v: CrowdView, s: CrowdState, feel: CrowdFeel, book: SpriteBook, ink: TextMeasurer, t: Float, night: Boolean, firing: Boolean) {
    val u = v.u; val w = size.width; val h = size.height; val look = CrowdLooks[(s.fort - 1) / 2 % CrowdLooks.size]
    drawRect(Brush.verticalGradient(listOf(look.top, look.low), 0f, h)); for (n in 0..5) puffyCloud(Offset(((n * .23f + t * .004f * (1 + n % 3)) % 1.3f - .15f) * w, h * (.06f + n * .17f)), u * (.7f + n % 3 * .35f), .30f + n % 2 * .15f)
    // Small islands left and right.
    for (n in 0..3) { val m = if (n % 2 == 0) -1 else 1; val y = 3.5f + n * 5.6f; val c = v.p(m * 6.3f, y, -.5f + .08f * wave(t * .12f + n * .3f)); val q = u * v.s(y); drawArc(look.side.dim(.18f), 0f, 180f, true, c - Offset(q * 1.0f, q * .9f), Size(q * 2f, q * 1.9f)); drawOval(look.leaf.warm(.30f), c - Offset(q * 1.05f, q * .42f), Size(q * 2.1f, q * .84f)); drawTree(c + Offset(-m * q * .15f, 0f), q * 1.7f, if (n == 2) 1 else n % 4) }
    // The field: a long tiled deck high up in the air, painted once.
    val e = 5.15f
    book.draw(this, "deck${w.toInt()}x${h.toInt()}${(s.fort - 1) / 2 % CrowdLooks.size}", Offset.Zero, w, h) { drawCrowdDeck(v, look, h) }
    for (m in intArrayOf(-1, 1)) for (n in 0..4) { val y = 1.2f + n * 4.6f; val a = v.p(m * 5.28f, y, 1.5f); val z = u * v.s(y); val f = wave(t * .55f + n * .23f) * z * .07f; poly(if (n % 2 == 0) Color(0xFFFFD45E) else look.leaf.warm(.2f), a, a + Offset(z * .62f, z * .16f + f), a + Offset(z * .02f, z * .40f)) }
    poly(Color(0xFFE8475A).copy(alpha = .16f), v.p(-e, 18.6f), v.p(e, 18.6f), v.p(e, 24f), v.p(-e, 24f)); patch(v.p(-e, .55f), v.p(e, .55f), v.p(e, .75f), v.p(-e, .75f), Color(0xFF3F8FE0).copy(alpha = .75f))
    val aimX = s.aim; if (firing || s.mine.n < 4) for (n in 0..9) { val y = 1.5f + (n + t * 1.6f % 1f) * .75f; drawOval(Color(0xFF3F8FE0), v.p(aimX, y) - Offset(u * .07f, u * .03f), Size(u * .14f, u * .07f), .6f * (1f - n / 10f)) }
    // Castle first, it is the farthest.
    val shake = feel.hit * u * .05f * sin(t * 80f); drawCrowdCastle(v.p(0f, CrowdGate.LONG) + Offset(shake, 0f), u * v.s(CrowdGate.LONG) * 1.28f, Color(0xFFE0455A), 1f - s.castle / s.castleMax, (s.fallen / 1.3f).coerceAtMost(1f), t)
    // Everybody else from far to near, sorted into narrow bands.
    slots.fill(-1); val a = s.mine; val b = s.theirs; fun slot(y: Float) = (95 - ((y + 1f) * 3.9f).toInt()).coerceIn(0, 95)
 for (k in 0 until a.n) { val q = slot(a.y[k]); chain[k] = slots[q]; slots[q] = k }; for (k in 0 until b.n) { val q = slot(b.y[k]); chain[k + 620] = slots[q]; slots[q] = k + 620 }
    val su = minOf(u, 120f) * 1.18f; val frames = Array(12) { n -> book.get(this, "run$n$su", su * .86f, su * 1.2f) { drawRunner(Offset(size.width / 2, size.height * .94f), su, n / 6, n % 6 / 6f) } }
    val late = ArrayList<Pair<Int, () -> Unit>>(); s.doors.forEachIndexed { n, d -> late += slot(d.y) to { drawCrowdDoor(v, d, CrowdGate.doorX(d, s.time), ink, (1f - (t - feel.door[n]) * 5f).coerceIn(0f, 1f)) } }
    for (o in s.blocks) late += slot(o.y) to { drawOval(Color(0xFF1E0F3C), v.p(o.x - o.w / 2 - .1f, o.y - .4f) - Offset(0f, u * .1f), Size((o.w + .7f) * u * v.s(o.y), u * .5f * v.s(o.y)), .18f); crowdBox(v, o.x, o.y, o.w, .9f, .62f, Color(0xFFB9855A)); for (n in 0..(o.w * 1.6f).toInt()) { val x = o.x - o.w / 2 + .2f + n * .62f; if (x < o.x + o.w / 2 - .1f) { val p0 = v.p(x, o.y - .45f, .62f); val p1 = v.p(x + .25f, o.y - .45f, 0f); poly(Color(0xFFFFE08A), p0, p0 + Offset(u * .22f * v.s(o.y), 0f), p1 + Offset(u * .22f * v.s(o.y), 0f), p1) } } }
    late.sortBy { it.first }; var li = 0
    for (q in 0..95) { while (li < late.size && late[li].first <= q) late[li++].second(); var k = slots[q]; while (k >= 0) { val mine = k < 620; val band = if (mine) a else b; val i = if (mine) k else k - 620; val y = band.y[i]; val ks = v.s(y); val at = v.p(band.x[i], y); val big = band.p[i] > 5f
        if (big) { val z = if (mine) 2.1f else 1.75f; drawRunner(at, u * ks * z, if (mine) 0 else 1, t * 1.9f + i * .2f, true); if (!mine || band.p[i] < CrowdGate.CHAMP) { val c = at - Offset(0f, u * ks * z * 1.22f); drawCircle(Color.White, u * ks * .36f, c); worldText(ink, "${band.p[i].toInt()}", c, u * ks * .42f, if (mine) Color(0xFF2E6FC0) else Color(0xFFC03045), null) } }
        else { val f = ((t * 14f + i * 1.7f).toInt() % 6) + if (mine) 0 else 6; val pop = if (band.pop[i] > 0f) 1f - band.pop[i] * 2.4f else 1f; val im = frames[f]; val z = ks * u * 1.18f / su * pop; val iw = (im.width * z).toInt(); val ih = (im.height * z).toInt(); drawImage(im, IntOffset.Zero, IntSize(im.width, im.height), IntOffset((at.x - iw / 2).toInt(), (at.y - ih * .94f).toInt()), IntSize(iw, ih)) }
        k = chain[k] } }
    while (li < late.size) late[li++].second()
    for (n in 0 until 40) { val q = (t - feel.pt[n]) / .38f; if (q in 0f..1f) { val c = v.p(feel.px[n], feel.py[n], .4f); val z = u * v.s(feel.py[n]); for (m in 0..3) { val g = m * 1.57f + n; drawCircle(Color.White, z * .20f * (1f - q), c + Offset(cos(g), sin(g)) * (z * .38f * q), .8f * (1f - q)) } } }
    // Our wall and the little cart that sends the runners.
    for (n in 0..12) crowdBox(v, -4.8f + n * .8f, -1.38f, .62f, .5f, if (n % 2 == 0) .62f else .42f, Color(0xFF6AAEF0)); val c = v.p(aimX, -.1f) + Offset(0f, feel.kick * u * .10f); shade(c + Offset(u * .1f, u * .1f), u * .95f, u * .30f); for (m in intArrayOf(-1, 1)) { drawOval(Color(0xFF3B3357), c + Offset(m * u * .62f - u * .17f, -u * .42f), Size(u * .34f, u * .62f)); drawOval(Color(0xFFFFD45E), c + Offset(m * u * .62f - u * .08f, -u * .24f), Size(u * .16f, u * .28f)) }
    drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFF8CC6FA), Color(0xFF3F8FE8), Color(0xFF2A66B8)), c.x - u * .5f, c.x + u * .5f), c + Offset(-u * .52f, -u * 1.02f), Size(u * 1.04f, u * 1.05f), CornerRadius(u * .3f)); drawOval(Color(0xFFCFE6FF), c + Offset(-u * .52f, -u * 1.25f), Size(u * 1.04f, u * .50f)); drawOval(Color(0xFF24477F), c + Offset(-u * .40f, -u * 1.18f), Size(u * .80f, u * .36f)); star(c + Offset(0f, -u * .42f), u * .24f, Color(0xFFFFD45E))
    if (s.charge >= CrowdGate.FULL) for (n in 0..5) { val g = t * 1.4f + n * 1.047f; star(c + Offset(cos(g) * u * .85f, -u * .7f + sin(g) * u * .30f), u * .10f, Color(0xFFFFE27A)) }
    if (feel.ouch > .03f) drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color(0xFFFF4A5A).copy(alpha = feel.ouch * .38f)), h * .6f, h))
    if (night) { nightVeil(); lampGlow(c - Offset(0f, u), u * 3f, .40f); lampGlow(v.p(0f, 22f, 1f), u * 2.6f, .42f); for (d in s.doors) lampGlow(v.p(CrowdGate.doorX(d, s.time), d.y, .9f), u * v.s(d.y) * d.w * .72f, .30f, Color(0xFF9FE0FF)) }
    s.doors.forEachIndexed { n, d -> drawCrowdNumber(v, d, CrowdGate.doorX(d, s.time), ink, (1f - (t - feel.door[n]) * 5f).coerceIn(0f, 1f)) }
    if (s.castle > 0f) { val at = v.p(0f, CrowdGate.LONG, 3.55f); val z = maxOf(u * .46f, 14f * density); val words = "${kotlin.math.ceil(s.castle).toInt()}"; val bw = z * (1.4f + words.length * .62f); drawRoundRect(Color(0xFF2A1650).copy(alpha = .3f), at - Offset(bw / 2, z * .72f), Size(bw, z * 1.56f), CornerRadius(z * .7f)); drawRoundRect(Color(0xFFE0455A), at - Offset(bw / 2, z * .8f), Size(bw, z * 1.56f), CornerRadius(z * .7f)); drawRoundRect(Color.White, at - Offset(bw / 2, z * .8f), Size(bw, z * 1.56f), CornerRadius(z * .7f), style = Stroke(z * .10f)); worldText(ink, words, at, z, Color.White, null) }
}

// ==================== COVER AND GUIDE ====================

internal fun DrawScope.drawCrowdCover(ink: TextMeasurer) {
    val z = minOf(size.width * .86f, size.height * .86f); val u = z / 8f; val c = Offset(size.width / 2, size.height / 2)
    poly(Brush.verticalGradient(listOf(Color(0xFFFDF3DF), Color(0xFFF0D9B2)), c.y - z * .2f, c.y + z * .5f), c + Offset(-z * .24f, -z * .16f), c + Offset(z * .24f, -z * .16f), c + Offset(z * .50f, z * .46f), c + Offset(-z * .50f, z * .46f)); patch(c + Offset(-z * .50f, z * .46f), c + Offset(z * .50f, z * .46f), c + Offset(z * .50f, z * .5f), c + Offset(-z * .50f, z * .5f), Color(0xFFC99A63)); drawCrowdCastle(c + Offset(0f, -z * .14f), u * .78f, Color(0xFFE0455A), 0f, 0f, .2f)
    val a = c + Offset(-z * .33f, z * .16f); val h = z * .25f; for ((x, y) in listOf(-.14f to .10f, .10f to .09f, -.02f to .05f)) drawRunner(c + Offset(x * z, y * z), z * .17f, 0, x * 9f); drawRect(Brush.verticalGradient(listOf(Color(0xFF7CC8F8).copy(alpha = .9f), Color(0xFF2E9BE8).copy(alpha = .62f)), a.y - h, a.y), a - Offset(0f, h), Size(z * .66f, h)); for (x in floatArrayOf(0f, .66f)) { drawRoundRect(Color.White, a + Offset(x * z - u * .16f, -h - u * .1f), Size(u * .32f, h + u * .16f), CornerRadius(u * .12f)); ball(a + Offset(x * z, -h - u * .2f), u * .22f, Color(0xFF2E9BE8)) }; worldText(ink, "×3", a + Offset(z * .33f, -h * .5f), h * .78f, Color.White, Color(0xFF1B4E86))
    for ((x, y, q) in listOf(Triple(-.20f, .30f, .1f), Triple(.22f, .31f, .4f), Triple(.01f, .37f, .7f), Triple(-.33f, .41f, .3f), Triple(.35f, .42f, .9f))) drawRunner(c + Offset(x * z, y * z), z * .25f, 0, q)
}
private fun DrawScope.crowdGuide(): CrowdView { val v = CrowdView(Size(size.width, size.height * 1.35f)); for (n in -2..22) patch(v.p(-4.4f, n.toFloat()), v.p(4.4f, n.toFloat()), v.p(4.4f, n + 1f), v.p(-4.4f, n + 1f), if (n % 2 == 0) Color(0xFFFDF3DF) else Color(0xFFF3E0BF)); return v }
internal val CrowdGateGuide = pausing(listOf(
    GuidePage("Hold and aim", "Keep your finger down to send runners, and slide to choose their way.", 4f) { t, _ -> val u = minOf(size.width, size.height * 1.2f); val o = Offset(size.width / 2 - u * .5f, 0f); val x = u * (.5f + .20f * wave(t / 4f)); patch(o + Offset(u * .14f, size.height * .08f), o + Offset(u * .86f, size.height * .08f), o + Offset(u * .98f, size.height * .94f), o + Offset(u * .02f, size.height * .94f), Color(0xFFFDF3DF)); for (n in 0..5) { val q = (t * .45f + n / 6f) % 1f; val age = q / .45f; val at = u * (.5f + .20f * wave((t - age) / 4f)); drawRunner(o + Offset(at, size.height * (.72f - q * .58f)), u * (.16f - .05f * q), 0, t * 2f + n * .3f) }; drawRoundRect(Color(0xFF3F8FE8), o + Offset(x - u * .08f, size.height * .70f), Size(u * .16f, u * .13f), CornerRadius(u * .04f)); drawOval(Color(0xFFCFE6FF), o + Offset(x - u * .08f, size.height * .70f - u * .03f), Size(u * .16f, u * .07f)); drawFinger(o + Offset(x, size.height * .84f), u * .14f, 1f, true) },
    GuidePage("Run through the gates", "A times gate copies everybody. A plus gate adds a group, then fills up again.", 4f) { t, ink -> val u = minOf(size.width, size.height * 1.2f); val o = Offset(size.width / 2 - u * .5f, 0f); patch(o + Offset(u * .14f, size.height * .08f), o + Offset(u * .86f, size.height * .08f), o + Offset(u * .98f, size.height * .94f), o + Offset(u * .02f, size.height * .94f), Color(0xFFFDF3DF)); val g = size.height * .52f
        for (m in 0..1) { val x = o.x + u * (.30f + m * .40f); val q = (t * .5f) % 1f; if (q > .42f) for (n in 0..(if (m == 0) 2 else 4)) { val z = (q - .42f) / .58f; drawRunner(Offset(x + (n - (if (m == 0) 1f else 2f)) * u * .06f * minOf(1f, z * 3f), g - z * size.height * .36f + n % 2 * u * .03f), u * .12f, 0, t * 2f + n * .2f) }; val c = if (m == 0) Color(0xFF2E9BE8) else Color(0xFF35B86B); drawRect(c.copy(alpha = .70f), Offset(x - u * .15f, g - u * .20f), Size(u * .30f, u * .20f)); for (e in intArrayOf(-1, 1)) drawRoundRect(Color.White, Offset(x + e * u * .15f - u * .012f, g - u * .22f), Size(u * .024f, u * .23f), CornerRadius(u * .01f)); worldText(ink, if (m == 0) "×3" else "+5", Offset(x, g - u * .10f), u * .13f, Color.White, c.dim(.45f)); if (q <= .42f) drawRunner(Offset(x, size.height * (.92f - q / .42f * .40f)), u * .14f, 0, t * 2f) } },
    GuidePage("Watch out for the red ones", "Where two sides meet, each runner stops one other. Do not let the red ones reach your home.", 4f) { t, _ -> val u = minOf(size.width, size.height * 1.2f); val o = Offset(size.width / 2 - u * .5f, 0f); patch(o + Offset(u * .14f, size.height * .08f), o + Offset(u * .86f, size.height * .08f), o + Offset(u * .98f, size.height * .94f), o + Offset(u * .02f, size.height * .94f), Color(0xFFFDF3DF)); val q = (t / 2f) % 1f; for (n in 0..2) { val x = o.x + u * (.32f + n * .18f); val z = minOf(1f, q * 2f); if (q < .5f) { drawRunner(Offset(x, size.height * (.14f + .30f * z)), u * .13f, 1, t * 2f + n * .3f); drawRunner(Offset(x, size.height * (.88f - .34f * z)), u * .15f, 0, t * 2f + n * .2f) } else { val p = (q - .5f) * 3f; if (p < 1f) for (m in 0..4) { val g = m * 1.257f; drawCircle(Color.White, u * .04f * (1 - p), Offset(x, size.height * .46f) + Offset(cos(g), sin(g)) * (u * .10f * p)) } } }; if (q > .4f) drawRunner(o + Offset(u * .84f, size.height * (1.0f - (q - .4f) * 1.2f)), u * .15f, 0, t * 2f) },
    GuidePage("Call the champion", "After ninety runners the champion is ready. He is as strong as a whole group.", 4f) { t, _ -> val u = minOf(size.width, size.height * 1.2f); val o = Offset(size.width / 2, size.height * .30f); drawCrowdCastle(o, u * .105f, Color(0xFFE0455A), soft(t, 2.4f, 2.8f), 0f, t); val q = soft(t, .4f, 2.5f); drawRunner(Offset(size.width / 2, size.height * (.95f - .55f * q)), u * (.40f - .12f * q), 0, t * 1.6f, true); if (t > 2.4f) for (n in 0..6) { val g = n * .9f; val p = soft(t, 2.4f, 3.2f); star(o + Offset(cos(g), sin(g)) * (u * .26f * p), u * .03f * (1.2f - p), Color(0xFFFFE27A)) } }
))
