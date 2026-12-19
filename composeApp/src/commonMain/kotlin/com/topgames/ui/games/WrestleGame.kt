package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.drawscope.translate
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
import androidx.compose.ui.unit.sp
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/*
 * Arm Wrestle: across a wooden table under the lights, your arm against theirs. You see over your own shoulder; the rival
 * faces you and shows every bit of the strain. Tap to push, tap as the ring closes for a power push, rest to get strength back.
 */

private const val WrPi = PI.toFloat()
private val WrBlue = Color(0xFF2F6FE0)
private val WrRed = Color(0xFFE0533A)
private val WrSkins = listOf(Color(0xFFEDBE98), Color(0xFFB57A52), Color(0xFF8A5A3C), Color(0xFFF0C39B), Color(0xFF6F4530))
private val WrHair = listOf(Color(0xFF3A2416), Color(0xFF15110F), Color(0xFFD9A441), Color(0xFF8A3B1E), Color(0xFF2B2B2B))
private val WrShirts = listOf(Color(0xFFE0533A), Color(0xFF2BAE66), Color(0xFF8E5BD6), Color(0xFFF2A33A), Color(0xFF1FA3B8), Color(0xFFD94C8A))

@Composable
internal fun WrestleGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val mode = boardMode(game.id, state)
    key(mode) { WrestleMatch(game, state, store, mode) }
}

private class WrScene {
    var bout = WrestleBout(3f); var bot: WrestleBot? = null; var clock = 0f; var started = 0f
    var shout = ""; var shoutAt = -9f; var shoutColour = Color.White; var call = ""
    var shake = 0f; var lastStrain = 0f; var tapAt = FloatArray(2) { -9f }; var told = false; var count = -1
    val motes = Motes(80)
    fun say(text: String, colour: Color, line: String = "") { shout = text; shoutColour = colour; call = line; shoutAt = clock }
}

@Composable
private fun WrestleMatch(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, mode: BoardMode) {
    val endless = mode == BoardMode.ENDLESS; val two = mode == BoardMode.FRIENDS; val slot = mode.slot(game.id)
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<WrestleState>(store, slot, session) { it.two == two && it.endless == (endless && !two) && (two || endless || it.level == level) }
    var now by remember(session) { mutableStateOf(saved ?: Wrestle.new(level, Random.nextInt(1, 1_000_000), endless && !two, two)) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, slot, session, inProgress = !finished) { now }
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer(); val sparks = remember(session) { Sparks() }
    val scene = remember(session) { WrScene() }
    val clock = remember(session) { SportClock(1f / 120f) }
    var cheer by remember(session) { mutableStateOf<String?>(null) }
    val latest by rememberUpdatedState(now)
    val header = BotSkillLevel.fromId(state.config.botSkillId).ordinal
    val rival = Wrestle.rival(now)
    fun name(who: Int) = if (two) (if (who == 0) "Blue" else "Red") else if (who == 0) "You" else rival
    fun sound(file: String, gain: Float = 1f) = store.playClip(file, 0, gain)
    fun k() = (Wrestle.skill(Wrestle.strength(latest)) + (header - 1) * .12f).coerceIn(0f, 1f)
    val goalLine = when {
        two -> "Two players · First to ${Wrestle.TO_WIN} pins"
        endless -> "Endless · Bout ${now.bout + 1} · Best run ${now.best}"
        else -> "First to ${Wrestle.TO_WIN} pins"
    }
    val intro = if (two) "Red taps above · Blue taps below" else "Tap as the ring closes"
    val reduced = state.config.reduceMotion

    fun newBout() { scene.bout = WrestleBout(3f, Random.nextInt()); scene.bot = if (two) null else WrestleBot(1, k(), Random.nextInt()); scene.told = false; scene.count = -1; scene.started = scene.clock }
    LaunchedEffect(session) { if (latest.winner >= 0) now = Wrestle.next(latest, Random.nextInt(1, 1_000_000)); newBout() }

    fun pinned(w: Int) {
        sound("wrestle_slam.wav"); sound(if (w == 0 || two) "crowd_cheer.wav" else "crowd_ooh.wav", .7f); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        scene.shake = 1f; scene.say("Pinned!", if (w == 0) Color(0xFFFFD45E) else Color.White, "${name(w)} ${if (two || w == 0) "win" else "wins"} the round")
        val n = Wrestle.round(latest, w); now = n
        scope.launch {
            delay(2200)
            val mw = n.winner
            if (mw < 0) { newBout(); return@launch }
            if (two || endless) {
                cheer = if (two) "${name(mw)} wins the bout!" else if (mw == 0) "You beat $rival!" else "$rival wins this one"
                if (mw == 0 || two) { store.playEffect(FoleyEffect.SUGAR_WIN); for (i in 0..5) sparks.burst(Offset(140f + i * 120f, 420f), listOf(Color(0xFFFFD45E), if (mw == 1) WrRed else WrBlue, Color.White)[i % 3], 70f, 12) }
                delay(2300); cheer = null; val nx = Wrestle.next(latest, Random.nextInt(1, 1_000_000)); if (endless) store.updateVaultBestScore(game, nx.best); now = nx; newBout()
            } else {
                finished = true; delay(800)
                if (mw == 0) store.recordVaultWin(game, 100 + level * 10 + (if (n.rounds[1] == 0) 60 else 0), "You beat $rival!", Wrestle.stars(n))
                else store.recordVaultLoss(game, "$rival wins", "Tap as your ring closes for power, and rest a moment when your arm tires")
            }
        }
    }

    fun tap(who: Int) {
        if (finished || cheer != null) return
        if (!two && who == 1) return
        val r = scene.bout.tap(who)
        if (r > 0) { scene.tapAt[who] = scene.clock; if (r == 2) { scene.shake = max(scene.shake, .35f); sound("wrestle_grip.wav", .5f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } else sound("track_step.wav", .25f) }
    }

    SportLoop(clock, true) { dt ->
        val c = scene; c.clock += dt; c.motes.step(dt); c.shake = max(0f, c.shake - dt * 2.5f)
        val b = c.bout
        if (finished || cheer != null) return@SportLoop
        val was = b.winner
        c.bot?.drive(b)
        b.step(dt)
        // Three, two, one, go.
        val n = b.t.toInt(); if (n != c.count && b.t < b.goAt + .5f) { c.count = n; if (n < 3) { c.say("${3 - n}", Color.White); sound("box_bell.wav", .25f) } else { c.say("Go!", Color(0xFFFFD45E)); sound("wrestle_grip.wav"); sound("crowd_go.wav", .5f) } }
        if (b.going && abs(b.push[0] - b.push[1]) < .6f && b.push[0] + b.push[1] > 2.5f && c.clock - c.lastStrain > 1.6f) { sound("wrestle_strain.wav", .5f); c.lastStrain = c.clock }
        if (was < 0 && b.winner >= 0) pinned(b.winner)
    }

    SportTable(
        top = { m, _ ->
            val s = now
            DuoCard(m, goalLine,
                Side(name(0), "${s.rounds[0]}", true, WrBlue) { WrDots(s.rounds[0], WrBlue) },
                Side(name(1), "${s.rounds[1]}", true, WrRed) { WrDots(s.rounds[1], WrRed) })
        },
        tools = { m, wide ->
            if (state.dailyModeActive) Spacer(m.height(1.dp))
            else ToolGrid(m, wide, { EndlessTool(it, store, game.id, endless, !finished && cheer == null) }, { FriendsTool(it, store, game.id, mode, ready = !finished && cheer == null) })
        }, slim = .5f, broad = 1.6f
    ) { _ ->
        Box(Modifier.fillMaxSize().sportFrame()) {
            Canvas(Modifier.fillMaxSize().semantics { contentDescription = "Arm Wrestle against ${name(1)}. Rounds ${now.rounds[0]} to ${now.rounds[1]}. Tap to push; tap as the ring closes for a power push" }
                .arcadeKeys { key, down ->
                    if (!down) return@arcadeKeys key in setOf(Key.Spacebar, Key.K, Key.Enter)
                    when (key) { Key.Spacebar -> tap(0); Key.K, Key.Enter -> if (two) tap(1); else -> return@arcadeKeys false }
                    true
                }
                .pointerInput(two, session) {
                    awaitPointerEventScope {
                        while (true) {
                            val e = awaitPointerEvent()
                            for (ch in e.changes) { if (ch.pressed && !ch.previousPressed) tap(if (two && ch.position.y < size.height / 2f) 1 else 0); ch.consume() }
                        }
                    }
                }) {
                clock.frame
                val sh = if (reduced) 0f else scene.shake; val sx = if (sh > 0f) sin(scene.clock * 70f) * sh * 6f * density else 0f
                translate(sx, 0f) { drawWrestle(scene, now, two, ink, reduced) }
                val ct = scene.clock - scene.shoutAt
                // Count down beside the face so the opponent stays visible through the start.
                val shoutAt = if (scene.call.isEmpty()) Offset(size.width * .78f, size.height * .24f)
                    else Offset(size.width * .5f, size.height * .12f)
                drawShout(ink, scene.shout, ct, shoutAt, min(size.width * .14f, size.height * .09f), scene.shoutColour, if (scene.shout.length <= 3) .9f else 1.8f)
                if (ct in .25f..2.1f && scene.call.isNotEmpty()) readableText(ink, scene.call, Offset(size.width / 2, size.height * .055f), min(size.width * .05f, 19.dp.toPx()), Color.White, alpha = glide(ct, .25f, .45f) * (1f - glide(ct, 1.8f, 2.1f)))
                sport5Intro(ink, intro, scene.clock - scene.started + (if (now.rounds.sum() > 0) 9f else 0f), .052f, 2.8f)
            }
            SparkLayer(sparks, Modifier.fillMaxSize())
            Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
        }
    }
}

@Composable
private fun WrDots(n: Int, col: Color) = Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
    for (i in 0 until Wrestle.TO_WIN) Box(Modifier.size(12.dp).clip(CircleShape).background(if (i < n) col else Look.Ink.copy(alpha = .12f)))
}

// ==================== DRAWING ====================

private fun DrawScope.drawWrestle(c: WrScene, s: WrestleState, two: Boolean, ink: TextMeasurer, reduced: Boolean = false) {
    val w = size.width; val h = size.height; val b = c.bout; val u = min(w, h * .7f); val cx = w / 2; val night = Look.dark
    val look = (s.seed + Wrestle.strength(s)).mod(5); val shirt = if (two) WrRed else WrShirts[(Wrestle.strength(s) + s.seed).mod(WrShirts.size)]
    val skinFar = WrSkins[look]; val hairFar = WrHair[(look + 2) % 5]; val skinNear = WrSkins[0]
    // The hall: warm lights over a dark crowd.
    drawRect(Brush.verticalGradient(listOf(Color(0xFF1A1230), Color(0xFF3A2348), Color(0xFF5A3040)), 0f, h * .55f))
    for (i in 0 until 3) { val x = w * (.2f + .3f * i); drawPath(Path().apply { moveTo(x - w * .03f, 0f); lineTo(x + w * .03f, 0f); lineTo(x + w * .22f, h * .55f); lineTo(x - w * .22f, h * .55f); close() }, Brush.verticalGradient(listOf(Color(0xFFFFE6B0).copy(alpha = .22f), Color.Transparent), 0f, h * .55f)) }
    val r = Random(5); for (row in 0 until 3) for (i in 0 until 16) { val x = (i + .5f + (row % 2) * .5f) * w / 16f; val y = h * (.30f + row * .06f); val bob = if (!reduced && (b.going || b.winner >= 0)) sin(c.clock * (3f + r.nextFloat() * 3f) + i) * h * .004f * (1 + row) else 0f
        drawCircle(Color(0xFF120B1E).copy(alpha = .75f), w * .028f, Offset(x, y + bob)); drawRoundRect(Color(0xFF120B1E).copy(alpha = .75f), Offset(x - w * .035f, y + w * .02f + bob), Size(w * .07f, h * .1f), CornerRadius(w * .02f)) }
    drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color(0xFF2A1A30)), h * .3f, h * .5f), Offset(0f, h * .3f), Size(w, h * .2f))
    // The far wrestler's body behind the table.
    val tableTop = h * .52f; val tableNear = h * .74f
    val lean = -b.angle * w * .03f; val strain = (b.push[1] / 3f).coerceIn(0f, 1f)
    val shL = Offset(cx - u * .30f + lean, h * .36f); val shR = Offset(cx + u * .30f + lean, h * .36f)
    drawPath(Path().apply { moveTo(shL.x, shL.y); quadraticTo(cx + lean, h * .33f, shR.x, shR.y); lineTo(cx + u * .36f, tableTop + 4f); lineTo(cx - u * .36f, tableTop + 4f); close() }, Brush.verticalGradient(listOf(shirt.lit(.08f), shirt.lit(-.25f)), h * .33f, tableTop))
    drawPath(Path().apply { moveTo(cx - u * .08f + lean, h * .345f); lineTo(cx + lean, h * .39f); lineTo(cx + u * .08f + lean, h * .345f) }, shirt.lit(-.35f), style = Stroke(u * .012f))
    // Neck and head with a face that shows the effort.
    val effort = if (b.going) (b.push[0] + b.push[1]).coerceIn(0f, 4f) * .25f else 0f
    val tremor = if (reduced) 0f else sin(c.clock * 32f) * effort
    val head = Offset(cx + lean * 1.4f - u * b.angle * .045f, h * .25f + sin(c.clock * 3f) * u * .006f + effort * u * .027f - strain * h * .005f); val hr = u * .11f
    drawRoundRect(skinFar.lit(-.12f), Offset(head.x - hr * .38f, head.y + hr * .6f), Size(hr * .76f, hr * .8f), CornerRadius(hr * .2f))
    drawWrFace(head, hr, skinFar, hairFar, shirt, strain, b, c.clock, s.two)
    // Table: top, edge and pads.
    val tw0 = u * .62f; val tw1 = u * .98f
    drawPath(Path().apply { moveTo(cx - tw0, tableTop); lineTo(cx + tw0, tableTop); lineTo(cx + tw1, tableNear); lineTo(cx - tw1, tableNear); close() }, Brush.verticalGradient(listOf(Color(0xFF9A6438), Color(0xFFB97A45), Color(0xFFA5683A)), tableTop, tableNear))
    for (i in 0 until 9) { val k = i / 9f; drawLine(Color(0xFF7A4A28).copy(alpha = .35f), Offset(cx - tw0 + (tw0 * 2) * k, tableTop), Offset(cx - tw1 + (tw1 * 2) * k, tableNear), 1.4f * density) }
    drawPath(Path().apply { moveTo(cx - tw1, tableNear); lineTo(cx + tw1, tableNear); lineTo(cx + tw1, tableNear + h * .05f); lineTo(cx - tw1, tableNear + h * .05f); close() }, Color(0xFF6E4024))
    drawRect(Color.White.copy(alpha = .12f), Offset(cx - tw1, tableNear), Size(tw1 * 2, 2f * density))
    val pivot = Offset(cx, h * .63f)
    for ((side, col) in listOf(-1f to WrRed, 1f to WrBlue)) { val pc = Offset(cx + side * u * .42f, h * .63f); drawOval(Color.Black.copy(alpha = .25f), Offset(pc.x - u * .08f, pc.y - u * .02f), Size(u * .16f, u * .06f)); drawOval(col.lit(-.1f), Offset(pc.x - u * .08f, pc.y - u * .035f), Size(u * .16f, u * .06f)); drawOval(col.lit(.15f), Offset(pc.x - u * .065f, pc.y - u * .035f), Size(u * .13f, u * .035f)) }
    // Elbow pads.
    val eFar = Offset(cx - u * .135f, h * .585f)
    val eNear = Offset(cx + u * .12f, h * .68f)
    drawOval(Color(0xFF2B2B33), Offset(eFar.x - u * .09f, eFar.y - u * .03f), Size(u * .18f, u * .06f)); drawOval(Color(0xFF2B2B33), Offset(eNear.x - u * .11f, eNear.y - u * .035f), Size(u * .22f, u * .07f))
    // The far wrestler's other arm rests on the table, hand gripping the peg.
    val spareElbow = Offset(cx + u * .36f, h * .54f)
    val peg = Offset(cx + u * .30f, h * .58f)
    drawWrLimb(shR, spareElbow, u * .077f, u * .056f, skinFar)
    drawWrLimb(spareElbow, peg, u * .055f, u * .042f, skinFar.lit(.06f))
    drawLine(Color(0xFF37344A), peg + Offset(0f, u * .055f), peg - Offset(0f, u * .08f), u * .044f, StrokeCap.Round)
    for (finger in 0..3) {
        val at = peg + Offset(0f, (finger - 1.5f) * u * .021f)
        drawLine(skinFar.lit(-.35f), at - Offset(u * .025f, 0f), at + Offset(u * .03f, 0f), u * .024f, StrokeCap.Round)
        drawLine(skinFar, at - Offset(u * .025f, 0f), at + Offset(u * .03f, 0f), u * .018f, StrokeCap.Round)
    }
    // Locked arms: the grip moves round the middle; at the ends a hand is pinned.
    val phi = b.angle * 1.38f + tremor * .014f; val R = min(h * .19f, u * .33f)
    val grip = pivot + Offset(-sin(phi) * R * 1.1f, -cos(phi) * R)
    drawWrLimb(shL, eFar, u * .085f, u * .07f, skinFar)
    drawWrLimb(eFar, grip, u * .07f, u * .058f, skinFar.lit(.04f))
    drawWrLimb(eNear, grip, u * .085f, u * .062f, skinNear.lit(.04f))
    // Two different cuffs make the linked wrists legible even when the arms overlap.
    for ((elbow, tint) in listOf(eFar to WrRed, eNear to WrBlue)) {
        val dir = (elbow - grip) / (elbow - grip).getDistance().coerceAtLeast(1f)
        val normal = Offset(-dir.y, dir.x) * (u * .057f)
        val band = grip + dir * (u * if (tint == WrRed) .101f else .153f)
        drawLine(tint.lit(-.28f), band - normal, band + normal, .061f * u, StrokeCap.Round)
        drawLine(tint, band - normal, band + normal, .044f * u, StrokeCap.Round)
        drawLine(Color.White.copy(alpha = .8f), band - normal, band, .01f * u, StrokeCap.Round)
    }
    // Fists.
    drawWrFists(grip, u * .076f, skinNear, skinFar, phi)
    if (!reduced && b.going && b.push[0] + b.push[1] > 2f) { val k = (b.push[0] + b.push[1]) / 6f; for (i in 0 until 6) { val a = c.clock * 3f + i * 1.05f; val o = grip + Offset(cos(a) * u * .14f, sin(a) * u * .1f); drawLine(Color.White.copy(alpha = (.25f * k).coerceAtMost(.5f)), o, o + Offset(cos(a) * u * .04f, sin(a) * u * .03f), 2f * density, StrokeCap.Round) } }
    // Over my shoulder: back of head and shoulder at the bottom.
    val nearShirt = WrBlue
    drawWrLimb(Offset(cx + u * .38f, h * 1.02f), eNear, u * .13f, u * .09f, skinNear)
    drawPath(Path().apply { moveTo(cx - u * .7f, h * 1.05f); quadraticTo(cx - u * .35f, h * .82f, cx + u * .05f, h * .86f); quadraticTo(cx + u * .45f, h * .84f, cx + u * .62f, h * 1.05f); close() }, Brush.verticalGradient(listOf(nearShirt.lit(.1f), nearShirt.lit(-.3f)), h * .82f, h))
    val back = Offset(cx - u * .16f, h * .86f)
    drawCircle(Color(0xFF3A2416), u * .13f, back); drawCircle(Color(0xFF4A3020), u * .09f, back - Offset(u * .03f, u * .04f)); drawOval(skinNear.lit(-.1f), Offset(back.x + u * .1f, back.y - u * .02f), Size(u * .04f, u * .06f))
    if (night) drawRect(Color(0xFF0B1230).copy(alpha = .12f))
    // Tug meter: where the hands are between the two pads.
    val mw = min(w * .7f, 320f * density); val my = h * .115f
    drawRoundRect(Color.Black.copy(alpha = .45f), Offset(cx - mw / 2, my - 7f * density), Size(mw, 14f * density), CornerRadius(7f * density))
    drawRoundRect(WrBlue, Offset(cx - mw / 2, my - 5f * density), Size(mw / 2 * (1f + b.angle).coerceIn(0f, 2f), 10f * density), CornerRadius(5f * density))
    drawCircle(Color.White, 9f * density, Offset(cx - mw / 2 + mw * (1f + b.angle) / 2f, my)); drawCircle(Color(0xFFFFD45E), 5f * density, Offset(cx - mw / 2 + mw * (1f + b.angle) / 2f, my))
    // Tap pads with their closing rings, and strength left.
    // Offset opposing pads from the face and grip. The full half-screen remains active.
    val pad = min(40f * density, min(w * .115f, h * .09f))
    val x = if (two) w - pad * 1.82f else cx
    drawWrPad(c, b, 0, Offset(x, h - pad * 1.85f), pad, ink, if (two) "Blue" else "Tap")
    if (two) drawWrPad(c, b, 1, Offset(pad * 1.82f, h * .3f), pad, ink, "Red", flip = true)
    else drawWrStamina(Offset(cx, my + 14f * density), b.stamina[1], WrRed, mw * .5f)
}

private fun DrawScope.drawWrStamina(c: Offset, k: Float, col: Color, w: Float) {
    drawRoundRect(Color.Black.copy(alpha = .35f), Offset(c.x - w / 2, c.y - 3f * density), Size(w, 6f * density), CornerRadius(3f * density))
    drawRoundRect(col, Offset(c.x - w / 2, c.y - 3f * density), Size(w * k, 6f * density), CornerRadius(3f * density))
}

private fun DrawScope.drawWrPad(c: WrScene, b: WrestleBout, who: Int, o: Offset, r: Float, ink: TextMeasurer, label: String, flip: Boolean = false) {
    val col = if (who == 0) WrBlue else WrRed; val lit = c.clock - c.tapAt[who] < .1f; val power = b.t - b.powerAt[who] < .25f
    drawCircle(Color.Black.copy(alpha = .3f), r * 1.05f, o + Offset(0f, 3f * density))
    drawCircle(if (lit) col.lit(.3f) else col, r * (if (lit) .93f else 1f), o)
    drawCircle(Color.White.copy(alpha = .85f), r, o, style = Stroke(2.2f * density))
    // The ring closes on the beat: tap as it touches the pad.
    val ring = b.beat[who]
    val rr = r * (1f + .8f * (1f - ring))
    val window = b.going && b.onBeat(who)
    val cue = if (power) "Power!" else label
    drawCircle((if (power || window) Color(0xFFFFD45E) else Color.White).copy(alpha = .35f + .5f * ring), rr, o, style = Stroke((2f + 3f * ring) * density))
    if (power) drawCircle(Color(0xFFFFD45E).copy(alpha = .6f * (1f - (b.t - b.powerAt[who]) / .25f)), r * 1.5f, o)
    // Strength left, as an arc.
    drawArc(Color.Black.copy(alpha = .35f), 140f, 260f, false, o - Offset(r * 1.35f, r * 1.35f), Size(r * 2.7f, r * 2.7f), style = Stroke(5f * density, cap = StrokeCap.Round))
    drawArc(lerp(Color(0xFFFF6B4A), Color(0xFF7BE07B), b.stamina[who]), 140f, 260f * b.stamina[who], false, o - Offset(r * 1.35f, r * 1.35f), Size(r * 2.7f, r * 2.7f), style = Stroke(5f * density, cap = StrokeCap.Round))
    if (flip) rotate(180f, o) { readableText(ink, cue, o, r * if (power) .36f else .42f, Color.White) } else readableText(ink, cue, o, r * if (power) .36f else .42f, Color.White)
    if (b.stamina[who] < .25f && b.going) { if (flip) rotate(180f, o) { readableText(ink, "Rest a moment", o + Offset(0f, r * 1.75f), 13f * density, Color(0xFFFFB0A0)) } else readableText(ink, "Rest a moment", o - Offset(0f, r * 1.75f), 13f * density, Color(0xFFFFB0A0)) }
}

/** A tapered limb from [a] to [b], rounded at both ends and lit from the upper left. */
private fun DrawScope.drawWrLimb(a: Offset, b: Offset, ra: Float, rb: Float, skin: Color) {
    val d = b - a; val l = d.getDistance().coerceAtLeast(1f); val n = Offset(-d.y / l, d.x / l)
    val p = Path().apply { moveTo(a.x + n.x * ra, a.y + n.y * ra); lineTo(b.x + n.x * rb, b.y + n.y * rb); lineTo(b.x - n.x * rb, b.y - n.y * rb); lineTo(a.x - n.x * ra, a.y - n.y * ra); close() }
    drawPath(p, Brush.linearGradient(listOf(skin.lit(.12f), skin, skin.lit(-.2f)), a + n * ra, a - n * ra))
    drawCircle(skin, ra, a); drawCircle(skin, rb, b)
    drawLine(skin.lit(.25f).copy(alpha = .5f), a + n * (ra * .5f), b + n * (rb * .5f), max(ra, rb) * .18f, StrokeCap.Round)
}

private fun DrawScope.drawWrFists(g: Offset, r: Float, near: Color, far: Color, phi: Float) {
    rotate(-phi * 180f / WrPi, g) {
        drawOval(Color.Black.copy(alpha = .23f), g - Offset(r * 1.13f, r * .9f), Size(2.3f * r, 2.15f * r))
        drawRoundRect(far.lit(-.12f), g - Offset(1.07f * r, r), Size(1.62f * r, 1.95f * r), CornerRadius(.58f * r))
        drawRoundRect(near, g - Offset(.38f * r, .83f * r), Size(1.38f * r, 1.84f * r), CornerRadius(.52f * r))
        for (i in 0..3) {
            val base = g + Offset(-r * (.68f - .03f * i), r * (-.56f + .39f * i))
            val tip = base + Offset(r * (1.12f - i * .055f), r * .09f)
            drawLine(far.lit(-.35f), base, tip, .45f * r, StrokeCap.Round)
            drawLine(far.lit(.09f), base, tip, .35f * r, StrokeCap.Round)
            drawLine(far.lit(.28f), base - Offset(0f, .08f * r), tip - Offset(0f, .08f * r), .065f * r, StrokeCap.Round)
        }
        val base = g + Offset(.7f * r, -.12f * r)
        val tip = g - Offset(.07f * r, .84f * r)
        drawLine(near.lit(-.35f), base, tip, .6f * r, StrokeCap.Round)
        drawLine(near.lit(.08f), base, tip, .5f * r, StrokeCap.Round)
        drawOval(near.lit(.32f), tip - Offset(.13f * r, .14f * r), Size(.28f * r, .25f * r))

    }
}

/** The rival's face: brows down and teeth set as they push, wide eyes when losing, a grin when winning. */
private fun DrawScope.drawWrFace(c: Offset, r: Float, skin: Color, hair: Color, band: Color, strain: Float, b: WrestleBout, t: Float, two: Boolean) {
    val losing = b.angle > .45f; val winning = b.angle < -.45f || b.winner == 1; val tired = b.stamina[1] < .3f
    drawCircle(skin.lit(-.1f), r * 1.02f, c + Offset(0f, r * .04f)); drawCircle(skin, r, c)
    drawCircle(Color(0xFFFF6B6B).copy(alpha = .15f + .35f * strain), r * .25f, c + Offset(-r * .55f, r * .25f)); drawCircle(Color(0xFFFF6B6B).copy(alpha = .15f + .35f * strain), r * .25f, c + Offset(r * .55f, r * .25f))
    // Hair and headband.
    drawArc(hair, 180f, 180f, true, Offset(c.x - r * 1.02f, c.y - r * 1.05f), Size(r * 2.04f, r * 1.6f))
    drawRoundRect(band, Offset(c.x - r * 1.0f, c.y - r * .55f), Size(r * 2f, r * .22f), CornerRadius(r * .1f))
    // Eyes look at the hands.
    for (s in listOf(-1f, 1f)) {
        val e = c + Offset(s * r * .36f, r * .02f); val open = if (strain > .6f && !losing) .45f else if (losing) 1.15f else .85f
        drawOval(Color.White, Offset(e.x - r * .16f, e.y - r * .13f * open), Size(r * .32f, r * .26f * open))
        drawCircle(Color(0xFF2B1A12), r * .08f, e + Offset(-b.angle * r * .05f, r * .05f))
        val tilt = if (losing) -.2f else .1f + .35f * strain
        drawLine(hair.lit(-.2f), e + Offset(-s * r * .2f, -r * .22f - tilt * r * .2f * s * s), e + Offset(s * r * .2f, -r * .22f + tilt * r * .25f), r * .08f, StrokeCap.Round)
    }
    // Mouth.
    val m = c + Offset(0f, r * .5f)
    when {
        winning -> drawArc(Color(0xFF5A1E1E), 10f, 160f, true, Offset(m.x - r * .3f, m.y - r * .2f), Size(r * .6f, r * .36f))
        losing -> drawOval(Color(0xFF5A1E1E), Offset(m.x - r * .12f, m.y - r * .1f), Size(r * .24f, r * .26f))
        strain > .35f -> { drawRoundRect(Color.White, Offset(m.x - r * .28f, m.y - r * .09f), Size(r * .56f, r * .18f), CornerRadius(r * .06f)); drawLine(Color(0xFFBDBDBD), Offset(m.x - r * .26f, m.y), Offset(m.x + r * .26f, m.y), r * .02f) }
        else -> drawLine(Color(0xFF5A1E1E), m - Offset(r * .2f, 0f), m + Offset(r * .2f, 0f), r * .07f, StrokeCap.Round)
    }
    if (tired || strain > .8f) { val y = ((t * .6f) % 1f); drawCircle(Color(0xFFBFE8FF), r * .07f, c + Offset(r * .82f, -r * .2f + y * r * .6f)); drawPath(Path().apply { val o = c + Offset(r * .82f, -r * .32f + y * r * .6f); moveTo(o.x, o.y); lineTo(o.x - r * .06f, o.y + r * .1f); lineTo(o.x + r * .06f, o.y + r * .1f); close() }, Color(0xFFBFE8FF)) }
    drawOval(skin.lit(-.15f), Offset(c.x - r * 1.08f, c.y - r * .1f), Size(r * .2f, r * .32f)); drawOval(skin.lit(-.15f), Offset(c.x + r * .88f, c.y - r * .1f), Size(r * .2f, r * .32f))
}

// ==================== GUIDE AND COVER ====================

private fun DrawScope.guideArms(t: Float, a: Float) {
    val w = size.width; val h = size.height
    drawRect(Brush.verticalGradient(listOf(Color(0xFF3A2348), Color(0xFF5A3040)), 0f, h * .5f), size = Size(w, h * .5f))
    drawPath(Path().apply { moveTo(w * .15f, h * .5f); lineTo(w * .85f, h * .5f); lineTo(w, h * .8f); lineTo(0f, h * .8f); close() }, Color(0xFFB97A45))
    val p = Offset(w / 2, h * .62f); val g = p + Offset(-sin(a * 1.3f) * h * .2f, -cos(a * 1.3f) * h * .18f)
    drawWrLimb(Offset(w * .48f, h * .55f), g, w * .05f, w * .04f, WrSkins[1]); drawWrLimb(Offset(w * .52f, h * .7f), g, w * .06f, w * .045f, WrSkins[0])
    drawWrFists(g, w * .045f, WrSkins[0], WrSkins[1], a * 1.3f)
}

internal val WrestleGuide = listOf(
    GuidePage("Tap to push", "Every tap pushes your arm. Tap quickly to press their hand down to the pad.", 3.6f) { t, _ ->
        guideArms(t, glide(t, .2f, 3f) * .9f); val w = size.width; val h = size.height
        drawCircle(WrBlue, w * .1f, Offset(w / 2, h * .9f)); drawFinger(Offset(w / 2, h * .91f), w * .16f, 1f, (t * 6f).toInt() % 2 == 0)
    },
    GuidePage("Tap as the ring closes", "A ring shrinks onto your pad again and again. A tap just as it touches is a power push.", 3.6f) { t, _ ->
        guideArms(t, .2f); val w = size.width; val h = size.height; val o = Offset(w / 2, h * .9f); val ring = (t / .9f) % 1f
        drawCircle(WrBlue, w * .1f, o); drawCircle(Color.White.copy(alpha = .4f + .5f * ring), w * .1f * (1f + 1.1f * (1f - ring)), o, style = Stroke(4f))
        if (ring > .88f) { drawCircle(Color(0xFFFFD45E).copy(alpha = .6f), w * .15f, o); drawFinger(o + Offset(0f, w * .01f), w * .16f, 1f, true) }
    },
    GuidePage("Rest when you tire", "The arc round your pad is your strength. Tapping wears it down; a short rest fills it again.", 3.8f) { t, _ ->
        guideArms(t, 0f); val w = size.width; val h = size.height; val o = Offset(w / 2, h * .9f); val k = if (t < 2f) 1f - t * .4f else .2f + (t - 2f) * .4f
        drawCircle(WrBlue, w * .1f, o); drawArc(lerp(Color(0xFFFF6B4A), Color(0xFF7BE07B), k), 140f, 260f * k, false, o - Offset(w * .14f, w * .14f), Size(w * .28f, w * .28f), style = Stroke(6f, cap = StrokeCap.Round))
    },
    GuidePage("First to two pins", "Press their hand to the pad to win a round. Two rounds win the bout. Two players tap their own half.", 3.6f) { t, _ ->
        guideArms(t, -glide(t, 0f, 2f)); val w = size.width; val h = size.height
        if (t > 2f) drawCircle(Color(0xFFFFD45E).copy(alpha = .5f), w * .12f, Offset(w * .28f, h * .62f))
    }
)

internal fun DrawScope.drawWrestleCover() {
    val w = size.width; val h = size.height
    drawRect(Brush.verticalGradient(listOf(Color(0xFF2A1840), Color(0xFF6A3048), Color(0xFFB0563C)), 0f, h))
    for (i in 0 until 3) { val x = w * (.2f + .3f * i); drawPath(Path().apply { moveTo(x - w * .03f, 0f); lineTo(x + w * .03f, 0f); lineTo(x + w * .2f, h * .6f); lineTo(x - w * .2f, h * .6f); close() }, Brush.verticalGradient(listOf(Color(0xFFFFE6B0).copy(alpha = .25f), Color.Transparent), 0f, h * .6f)) }
    drawPath(Path().apply { moveTo(w * .05f, h * .62f); lineTo(w * .95f, h * .62f); lineTo(w, h * .9f); lineTo(0f, h * .9f); close() }, Brush.verticalGradient(listOf(Color(0xFF9A6438), Color(0xFFB97A45)), h * .62f, h * .9f))
    drawRect(Color(0xFF6E4024), Offset(0f, h * .9f), Size(w, h * .1f))
    val g = Offset(w * .5f, h * .38f)
    drawWrLimb(Offset(w * .18f, h * .76f), g, w * .1f, w * .075f, WrSkins[0]); drawWrLimb(Offset(w * .82f, h * .72f), g, w * .1f, w * .075f, WrSkins[2])
    drawWrFists(g, w * .085f, WrSkins[0], WrSkins[2], .15f)
    for (i in 0 until 8) { val a = i * WrPi / 4f; drawLine(Color(0xFFFFD45E), g + Offset(cos(a) * w * .16f, sin(a) * w * .16f), g + Offset(cos(a) * w * .22f, sin(a) * w * .22f), w * .018f, StrokeCap.Round) }
}
