package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.Stroke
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
import androidx.compose.material.icons.rounded.SportsTennis
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private const val BadmintonPi = PI.toFloat()
private val BadmintonBlue = Color(0xFF2F6FE0)
private val BadmintonRed = Color(0xFFE0533A)
private val BadmintonKits = listOf(
    Kit(BadmintonBlue, trousers = Color.White, trim = Color.White, skin = Color(0xFFEDBE98), hair = Color(0xFF3A2416), hat = Hat.NONE, shorts = true, socks = Color.White, shoes = Color.White, number = 7),
    Kit(BadmintonRed, trousers = Color(0xFF26262C), trim = Color(0xFFFFE27A), skin = Color(0xFFB57A52), hair = Color(0xFF15110F), hat = Hat.NONE, shorts = true, socks = Color.White, shoes = Color.White, number = 9)
)
private enum class BadmintonStage { READY, PLAY, POINT }

private class BadmintonScene(server: Int, speeds: FloatArray, seed: Int = Random.nextInt()) {
    var rally = BadmintonRally(server, seed, speeds); val cam = SportCamera(); val man = CameraMan(V3(0f, 4.2f, -12.5f), V3(0f, 1.6f, 0f), .8f); var clock = 0f
    val motes = Motes(80); var shout = ""; var shoutAt = -9f; var shoutColour = Color.White
    val call = arrayOf("", ""); val callAt = arrayOf(-9f, -9f); val swipes = HashMap<PointerId, MutableList<Offset>>(); var speeds = speeds; val keysDown = HashSet<Key>()
}

@Composable
internal fun BadmintonGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { BadmintonHall(game, state, store, endless) }
}

@Composable
private fun BadmintonHall(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<DuoSave<BadmintonState>>(store, game.id, session)
    val soloSave = saved?.solo?.takeIf { !it.two && it.endless == endless && (endless || it.level == level) }
    var solo by remember(session) { mutableStateOf(soloSave ?: BadmintonState(level, endless, short = !endless, seed = Random.nextInt(1, 1_000_000))) }
    var duo by rememberLocalMatch(store, game.id, session, saved?.duo, BadmintonState.serializer(),
        isLocal = { it.two }, hasScore = { it.mine + it.theirs + it.won + it.lost > 0 }
    ) { BadmintonState(1, true, true, seed = Random.nextInt(1, 1_000_000)) }
    var two by remember(session) { mutableStateOf(saved?.two ?: false) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { DuoSave(solo, duo, two) }
    val header = BotSkillLevel.fromId(state.config.botSkillId).ordinal
    key(two) {
        BadmintonCourt(game, store, if (two) duo else solo, { if (two) duo = it else solo = it }, header, two, endless, finished, state.dailyModeActive, onTwo = { if (it != two) { store.playTap(); two = it } }) { s ->
            if (two || endless) { val n = Badminton.next(s); if (!two) store.updateVaultBestScore(game, n.won * 100); if (two) duo = n else solo = n }
            else { finished = true; if (s.winner == 0) store.recordVaultWin(game, 100 + (s.mine - s.theirs) * 8 + level * 10, "Game won!", Badminton.stars(s)) else store.recordVaultLoss(game, "Game to the computer", "Drop it short when they stand deep, and smash only when the shuttle is high") }
        }
    }
}

@Composable
private fun BadmintonCourt(game: VaultGame, store: TopGamesStore, now: BadmintonState, set: (BadmintonState) -> Unit, header: Int, two: Boolean, endless: Boolean, finished: Boolean, daily: Boolean, onTwo: (Boolean) -> Unit, onEnd: (BadmintonState) -> Unit) {
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer()
    val strength = now.level + if (endless) now.won else 0
    val bot = remember(strength, header) { BadmintonBot(1, min(1f, max(0f, Badminton.skill(strength) + (header - 1) * .14f)), Random.nextInt()) }
    val speeds = floatArrayOf(3.6f, if (two) 3.6f else bot.speed)
    val scene = remember { BadmintonScene(now.server, speeds) }; val clock = remember { SportClock(Badminton.DT) }
    var stage by remember { mutableStateOf(BadmintonStage.READY) }; var cheer by remember { mutableStateOf<String?>(null) }
    val latest by rememberUpdatedState(now)
    LaunchedEffect(Unit) { if (now.winner >= 0) { delay(300); onEnd(now) } }
    fun name(who: Int) = if (two) (if (who == 0) "Blue" else "Red") else if (who == 0) "You" else "The computer"

    fun newRally() {
        scene.rally = BadmintonRally(latest.server, Random.nextInt(), speeds)
        stage = BadmintonStage.PLAY
        scene.shout = ""
    }

    fun rallyOver(r: BadmintonRally) {
        val by = r.winner; val s = Badminton.point(latest, by); set(s); stage = BadmintonStage.POINT
        scene.shout = when (r.why) { BadmintonWhy.NET -> "Net"; BadmintonWhy.OUT -> "Out"; else -> if (two) "${name(by)} scores" else if (by == 0) "Point!" else "Too far" }
        scene.shoutAt = scene.clock; scene.shoutColour = if (by == 0) BadmintonBlue.lit(.45f) else BadmintonRed.lit(.35f)
        if (by == 0 || two) store.playClip("crowd_clap.wav", gain = if (r.hits > 8) .55f else .32f) else store.playClip("crowd_ooh.wav", gain = .25f)
        scope.launch {
            delay(1300)
            if (s.winner >= 0) { if (s.winner == 0 || two) store.playEffect(FoleyEffect.SUGAR_WIN); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                if (two || endless) { cheer = if (two) "${name(s.winner)} wins the game!" else if (s.winner == 0) "Game won!" else "Game to the computer"; delay(1800); cheer = null }
                onEnd(s); if (!two && !endless) return@launch; delay(40) }
            newRally()
        }
    }

    /** A finished swipe or tap by [who]: a serve when serving, otherwise the shot to play when the shuttle arrives. */
    fun gesture(who: Int, dx: Float, dy: Float, small: Float) {
        val r = scene.rally; if (stage != BadmintonStage.PLAY || r.winner >= 0) return
        val toNet = if (who == 0) dx else -dx
        if (!r.served) { if (r.server == who) r.serve(!(abs(dx) > abs(dy) && toNet > small)) { _, _, v -> store.playClip("shuttle_hit.wav", 0, .4f + v * .01f) }; return }
        val p = r.players[who]
        p.ask(when {
            hypot(dx, dy) < small -> if (r.y > 2.8f && r.vy < 0f) BadmintonShot.SMASH else BadmintonShot.CLEAR
            abs(dy) >= abs(dx) && dy < 0f -> BadmintonShot.CLEAR
            abs(dy) >= abs(dx) -> BadmintonShot.SMASH
            else -> BadmintonShot.DROP
        }, r.time)
        scene.call[who] = when (p.queued) { BadmintonShot.CLEAR -> "Clear"; BadmintonShot.SMASH -> "Smash"; else -> "Drop" }; scene.callAt[who] = scene.clock
    }

    SportLoop(clock, stage != BadmintonStage.READY && !finished) { dt ->
        val c = scene; val r = c.rally; c.clock += dt; c.motes.step(dt)
        val sound: (BadmintonEvent, Int, Float) -> Unit = { e, who, v ->
            when (e) {
                BadmintonEvent.HIT -> { val p = r.players[who]; store.playClip(if (p.shot == BadmintonShot.SMASH) "shuttle_smash.wav" else "shuttle_hit.wav", if (p.shot == BadmintonShot.DROP) 3 else 0, (.3f + v * .02f).coerceAtMost(.9f))
                    if (who == 0 || two) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    if (p.shot == BadmintonShot.SMASH) { c.call[who] = "Smash ${(v * 3.6f).toInt()} km/h"; c.callAt[who] = c.clock; repeat(8) { val a = c.motes.rng.nextFloat() * 6.28f; c.motes.add(r.x, r.y, cos(a) * 1.5f, sin(a) * 1.5f, .03f, .35f, Color(0xFFFFE27A)) } } }
                BadmintonEvent.FLOOR -> store.playClip("shuttle_floor.wav", 0, .6f)
                BadmintonEvent.NET -> store.playClip("pong_net.wav", -3, .5f)
                BadmintonEvent.JUMP -> store.playClip("court_squeak.wav", 2, .35f)
                else -> {}
            }
        }
        for (who in 0..1) {
            if (who == 1 && !two) continue
            val p = r.players[who]
            if (p.queued == BadmintonShot.SMASH && r.y in 3.0f..4.3f && r.vy < 0f && abs(r.x - p.x) < 1.2f && r.last != who) r.jump(who, sound)
            val q = r.reach(who); if (q != null && (p.queued != null || !r.goingOut) && (r.y < 2.75f + p.jump || r.vy > 0f && r.y < 1.2f)) { val tq = r.timing(who); val asked = p.queued != null; r.strike(who, p.queued ?: BadmintonShot.LIFT, q * tq, sound)
                if (asked && tq >= 1f && q > .8f) { c.call[who] = if (p.shot == BadmintonShot.SMASH) c.call[who] else "Perfect!"; c.callAt[who] = c.clock } }
            if (abs(p.vx) > 3.5f && (c.clock * 3f).toInt() != ((c.clock - dt) * 3f).toInt()) store.playClip("court_squeak.wav", Random.nextInt(-2, 3), .12f)
        }
        if (!two && stage != BadmintonStage.READY) bot.drive(r)
        r.step(dt, sound)
        if (stage == BadmintonStage.PLAY && r.winner >= 0 && r.time - r.endAt > .4f) rallyOver(r)
    }

    SportTable(
        top = { m, _ ->
            val srv = now.server
            DuoCard(m, if (two) "Two players  ·  Game to ${now.target}" else if (endless) "Endless  ·  Game to ${now.target}" else "Level ${now.level}  ·  Game to ${now.target}",
                Side(if (two) "Blue" else "You", "${now.mine}", srv == 0, BadmintonBlue) { BadmintonServeNote(srv == 0, if (two || endless) now.won else -1) },
                Side(if (two) "Red" else "Computer", "${now.theirs}", srv == 1, BadmintonRed) { BadmintonServeNote(srv == 1, if (two || endless) now.lost else -1) })
        },
        tools = { m, wide -> DuoTools(m, wide, two, { if (stage != BadmintonStage.POINT) onTwo(it) },
            if (two) { mm -> ToolTile(mm, androidx.compose.material.icons.Icons.Rounded.SportsTennis, if (now.short) "To 11" else "To 21", ready = now.mine + now.theirs == 0) { store.playTap(); set(now.copy(short = !now.short)) } }
            else if (daily) null else { mm -> EndlessTool(mm, store, game.id, endless, !finished && stage != BadmintonStage.POINT) }) }, slim = .56f, broad = 1.9f
    ) { _ ->
        Box(Modifier.fillMaxSize()) {
            Canvas(Modifier.fillMaxSize().sportFrame().semantics { contentDescription = "Badminton. ${now.mine} to ${now.theirs}. Tap to serve. Swipe up to clear, sideways to drop, down to smash" }
                .arcadeKeys { key, down ->
                    val map = mapOf(Key.DirectionUp to (0 to 0), Key.DirectionRight to (0 to 1), Key.DirectionDown to (0 to 2), Key.W to (0 to 0), Key.D to (0 to 1), Key.S to (0 to 2), Key.I to (1 to 0), Key.J to (1 to 1), Key.K to (1 to 2), Key.Spacebar to (0 to 3))
                    val (who, kind) = map[key] ?: return@arcadeKeys false
                    if (down) { if (stage == BadmintonStage.READY && !finished && latest.winner < 0) newRally() else if (who == 0 || two) { val s = if (who == 0) 1f else -1f
                        when (kind) { 0 -> gesture(who, 0f, -1f, .1f); 1 -> gesture(who, s, 0f, .1f); 2 -> gesture(who, 0f, 1f, .1f); else -> gesture(who, 0f, 0f, .1f) } } }
                    true
                }
                .pointerInput(two) {
                    awaitPointerEventScope {
                        val owner = HashMap<PointerId, Int>()
                        while (true) {
                            val e = awaitPointerEvent()
                            for (ch in e.changes) {
                                if (ch.pressed && !ch.previousPressed) { owner[ch.id] = if (two && ch.position.x > size.width / 2) 1 else 0; scene.swipes[ch.id] = mutableListOf(ch.position)
                                    if (stage == BadmintonStage.READY && !finished && latest.winner < 0) { newRally(); store.playTap() } }
                                val who = owner[ch.id]
                                if (who != null) {
                                    val pts = scene.swipes[ch.id]; if (pts != null && ch.pressed) { pts += ch.position; if (pts.size > 24) pts.removeAt(0) }
                                    val d = ch.position - (pts?.firstOrNull() ?: ch.position); val far = 42f * density
                                    if (!ch.pressed || d.getDistance() > far) { gesture(who, d.x, d.y, 14f * density); owner.remove(ch.id) }
                                }
                                if (!ch.pressed) scene.swipes.remove(ch.id)
                                ch.consume()
                            }
                        }
                    }
                }) {
                clock.frame; drawBadmintonHall(scene, clock.blend, ink, two, clock.step)
                for (pts in scene.swipes.values) for (i in 1 until pts.size) drawLine(Color.White.copy(alpha = .5f * i / pts.size), pts[i - 1], pts[i], 6.dp.toPx() * i / pts.size, StrokeCap.Round)
            }
            Cheer(cheer)
            if (stage == BadmintonStage.READY && !finished && cheer == null) NotePill(when {
                two -> (if (now.server == 0) "Blue left" else "Red right") + " · Tap to serve"
                now.server == 0 -> "Tap to serve high · Swipe right for short"
                else -> "Tap to receive"
            }, BiasAlignment(0f, -.6f))
        }
    }
}

/** A small shuttle beside the name of whoever serves, and dots for games won. */
@Composable
private fun BadmintonServeNote(serving: Boolean, games: Int) = Canvas(Modifier.fillMaxWidth().height(10.dp)) {
    val r = size.height / 2; var x = r
    if (serving) { drawCircle(Color(0xFFE9D3A8), r * .55f, Offset(x - r * .4f, r)); drawPath(Path().apply { moveTo(x - r * .1f, r - r * .35f); lineTo(x + r * 1.1f, r - r * .8f); lineTo(x + r * 1.1f, r + r * .8f); lineTo(x - r * .1f, r + r * .35f); close() }, Look.InkSoft.copy(alpha = .55f)); x += r * 3.2f }
    if (games >= 0) for (i in 0 until min(games, 8)) { drawCircle(Color(0xFFE9A91E), r * .7f, Offset(x, r)); x += r * 2.2f }
}

// ==================== DRAWING ====================

private val BadmintonFloor = listOf(V3(-40f, 0f, -14f), V3(40f, 0f, -14f), V3(40f, 0f, 30f), V3(-40f, 0f, 30f))
private val BadmintonCourtMat = listOf(V3(-7.6f, 0f, -3.9f), V3(7.6f, 0f, -3.9f), V3(7.6f, 0f, 3.9f), V3(-7.6f, 0f, 3.9f))
private val badmintonPath = Path()

private fun DrawScope.drawBadmintonHall(c: BadmintonScene, blend: Float, ink: TextMeasurer, two: Boolean, dtStep: Float) {
    val r = c.rally; val dark = Look.dark; val cam = c.cam
    val sx = r.px + (r.x - r.px) * blend; val sy = r.py + (r.y - r.py) * blend
    val tall = size.height > size.width
    // Upright, the camera frames both players (leaning a little towards the shuttle) and zooms to fit them, so neither is ever cut off.
    val pa = r.players[0].x; val pb = r.players[1].x; val mid = ((pa + pb) * .5f * .7f + sx * .15f).coerceIn(-1.6f, 1.6f)
    val aimX = if (tall) mid else (sx * .4f).coerceIn(-2.6f, 2.6f) * .5f
    val need = maxOf(abs(pa - mid), abs(pb - mid), abs(sx - mid)) + 1.25f
    val zoom = if (tall) (6.2f * size.width / size.height / need).coerceIn(.4f, 1f) else (size.width / size.height * .82f).coerceIn(.9f, 1.4f)
    val eye = V3(aimX * (if (tall) 1f else .6f) + .9f, 4.2f, -12.5f)
    val target = V3(aimX, 1.7f, 0f)
    if (c.clock == 0f) c.man.jump(eye, target, zoom)
    else c.man.follow(eye, target, zoom, dtStep.coerceAtMost(.05f), 3.6f)
    cam.mid = if (tall) .52f else .5f
    c.man.set(cam, size)
    val shuttle = cam.at(V3(sx, sy, 0f))
    val extent = maxOf(abs(shuttle.x - size.width * .5f) + 15f * density,
        abs(cam.at(V3(pa, 1.6f, 0f)).x - size.width * .5f) + 14f * density,
        abs(cam.at(V3(pb, 1.6f, 0f)).x - size.width * .5f) + 14f * density)
    val fitX = size.width * .49f / extent
    val fitY = (size.height * cam.mid - 15f * density) / (size.height * cam.mid - shuttle.y).coerceAtLeast(1f)
    if (min(fitX, fitY) < 1f) {
        c.man.zoom *= min(fitX, fitY).coerceAtLeast(.1f)
        c.man.set(cam, size)
    }
    val hz = cam.horizon
    // The hall: back wall with high windows, a lit ceiling band, banners.
    drawRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF151A2E), Color(0xFF242B45)) else listOf(Color(0xFF213551), Color(0xFFB9C9D8)), 0f, hz.coerceAtLeast(1f)), Offset.Zero, Size(size.width, hz.coerceIn(0f, size.height) + 1f))
    val wallTop = cam.at(V3(0f, 9f, 16f)).y; val wallBase = cam.at(V3(0f, 0f, 16f)).y
    drawRect(if (dark) Color(0xFF2B3250) else Color(0xFFE8E2D4), Offset(0f, wallTop), Size(size.width, wallBase - wallTop))
    for (i in -6..6) { val a = cam.at(V3(i * 4.2f - 1.2f, 7.8f, 16f)); val b = cam.at(V3(i * 4.2f + 1.2f, 5.6f, 16f)); drawRect(if (dark) Color(0xFF0E1426) else Color(0xFFBFE0F6), a, Size(b.x - a.x, b.y - a.y)); drawLine((if (dark) Color(0xFF3A4366) else Color.White).copy(alpha = .6f), Offset((a.x + b.x) / 2, a.y), Offset((a.x + b.x) / 2, b.y), density) }
    for ((i, col) in listOf(BadmintonBlue, Color(0xFFFFC93C), BadmintonRed, Color(0xFF3FBF7F)).withIndex()) { val a = cam.at(V3(-9f + i * 6f, 4.6f, 15.9f)); val b = cam.at(V3(-6.6f + i * 6f, 3.2f, 15.9f)); drawRect(col.copy(alpha = .85f), a, Size(b.x - a.x, b.y - a.y)) }
    // Roof trusses, diffused floodlights and the far stand, behind the shuttle.
    val roof = wallTop.coerceIn(0f, size.height * .52f)
    if (roof > 1f) {
        drawRect(Brush.verticalGradient(listOf(Color(0xFF0D192F), Color(0xFF283C5D), Color(0xFF496381)), 0f, roof), size = Size(size.width, roof))
        for (i in -3..3) {
            val x = size.width * (.5f + i * .19f)
            drawLine(Color(0xFF15233B), Offset(x, roof), Offset(x + (x - size.width / 2) * .5f, 0f), size.width * .017f)
            val lamp = Offset(x, roof * .76f)
            val r = size.width * .123f
            drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0x94E9FAFF), Color.Transparent), lamp, r), r, lamp)
            drawLine(Color(0xFFFFFCE9), lamp - Offset(r * .32f, 0f), lamp + Offset(r * .32f, 0f), r * .12f, StrokeCap.Round)
        }
    }
    val seat = size.width / 38f
    for (row in 0..2) for (i in 0..38) {
        val fan = Offset(seat * (i + (row % 2) * .5f), wallBase - seat * (3 - row))
        val shirt = when ((i * 5 + row * 3) % 7) {
            1, 3 -> BadmintonBlue
            2 -> BadmintonRed
            6 -> Color(0xFFF4BB51)
            else -> Color(0xFF20344C)
        }
        drawCircle(shirt, seat * .47f, fan)
        drawCircle(if ((i + row) % 3 == 0) Color(0xFF985638) else Color(0xFFE5A479), seat * .27f, fan - Offset(0f, seat * .43f))
    }
    // Wooden floor and the green court with its lines.
    cam.ground(BadmintonFloor, badmintonPath)?.let { drawPath(it, Brush.verticalGradient(listOf(Color(0xFFB07A48), Color(0xFFD09A62)), hz, size.height)) }
    for (k in -30..30) cam.ground(listOf(V3(k * .6f, 0f, -14f), V3(k * .6f + .02f, 0f, -14f), V3(k * .6f + .02f, 0f, 16f), V3(k * .6f, 0f, 16f)), badmintonPath)?.let { drawPath(it, Color.Black.copy(alpha = .05f)) }
    cam.ground(BadmintonCourtMat, badmintonPath)?.let { drawPath(it, Color(0xFF2F8F5B)) }
    val w = Color.White.copy(alpha = .92f); val lw = .05f; val hx = Badminton.HALF; val hzw = 3.05f; val sz = 2.59f
    for (z in listOf(-hzw, hzw, -sz, sz)) cam.line(this, V3(-hx, .01f, z), V3(hx, .01f, z), lw, w)
    for (x in listOf(-hx, hx, -hx + .76f, hx - .76f, -1.98f, 1.98f)) cam.line(this, V3(x, .01f, -hzw), V3(x, .01f, hzw), lw, w)
    cam.line(this, V3(-hx, .01f, 0f), V3(-1.98f, .01f, 0f), lw, w); cam.line(this, V3(1.98f, .01f, 0f), V3(hx, .01f, 0f), lw, w)
    if (dark) cam.ground(BadmintonCourtMat, badmintonPath)?.let { drawPath(it, com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White.copy(alpha = .14f), Color.Transparent), cam.at(V3(0f, 0f, 0f)), cam.scale(V3(0f, 0f, 0f)) * 7f)) }
    // Shuttle shadow and where it last fell.
    if (sy > 0f) { val g = cam.at(V3(sx, 0f, 0f)); val s = cam.scale(V3(sx, 0f, 0f)); drawOval(Color.Black.copy(alpha = .25f), g - Offset(s * .06f, s * .02f), Size(s * .12f, s * .04f)) }
    if (r.time - r.landAt < 2f && r.landAt > 0f) { val g = cam.at(V3(r.landX, .01f, 0f)); val s = cam.scale(V3(r.landX, 0f, 0f)); drawOval(Color.White.copy(alpha = .5f), g - Offset(s * .3f, s * .08f), Size(s * .6f, s * .16f), style = Stroke(s * .03f)) }
    // Far post, net, near post; players either side.
    val items = ArrayList<Pair<Float, () -> Unit>>()
    for ((i, p) in r.players.withIndex()) {
        val x = p.px + (p.x - p.px) * blend; val at = V3(x, p.jump, 0f); val pose = badmintonPose(p, r, i, c.clock)
        items += cam.far(at) to { drawFigure(cam, at, if (i == 0) BadmintonPi / 2 else -BadmintonPi / 2, pose, BadmintonKits[i], ink = ink); drawBadmintonRacket(cam, at, if (i == 0) BadmintonPi / 2 else -BadmintonPi / 2, pose, i) }
    }
    items += cam.far(V3(0f, 1f, 0f)) to {
        for (z in listOf(-3.05f, 3.05f)) cam.line(this, V3(0f, 0f, z), V3(0f, 1.55f, z), .05f, Color(0xFFDADDE3))
        val a = cam.at(V3(0f, Badminton.NET, -3.05f)); val b = cam.at(V3(0f, Badminton.NET, 3.05f)); val a0 = cam.at(V3(0f, .79f, -3.05f)); val b0 = cam.at(V3(0f, .79f, 3.05f))
        drawPath(Path().apply { moveTo(a.x, a.y); lineTo(b.x, b.y); lineTo(b0.x, b0.y); lineTo(a0.x, a0.y); close() }, Color(0xFF15181F).copy(alpha = .45f))
        for (k in 0..24) { val t = k / 24f; drawLine(Color.White.copy(alpha = .14f), a + (b - a) * t, a0 + (b0 - a0) * t, density * .8f) }
        for (k in 0..4) { val t = k / 4f; drawLine(Color.White.copy(alpha = .14f), a + (a0 - a) * t, b + (b0 - b) * t, density * .8f) }
        drawLine(Color.White, a, b, cam.scale(V3(0f, 1.55f, 0f)) * .04f)
    }
    items += cam.far(V3(sx, sy, 0f)) - .05f to { if (sy > -.01f) drawBadmintonShuttle(cam, V3(sx, max(sy, .02f), 0f), r.angle) }
    for ((_, d) in items.sortedByDescending { it.first }) d()
    c.motes.each { m -> drawCircle(m.color.copy(alpha = 1f - m.k), cam.scale(V3(m.x, m.y, 0f)) * m.r, cam.at(V3(m.x, m.y, 0f))) }
    // Shot calls over the players, and a legend of the three swipes.
    for (i in 0..1) { val t = c.clock - c.callAt[i]; if (t in 0f..1.1f && c.call[i].isNotEmpty()) { val p = r.players[i]; val raw = cam.at(V3(p.x, 3.5f + p.jump + t * .4f, 0f)); val pad = min(62.dp.toPx(), size.width * .48f); val o = raw.copy(x = raw.x.coerceIn(pad, size.width - pad)); boardWords(ink, c.call[i], o, 15f, if (i == 0) BadmintonBlue.lit(.55f) else BadmintonRed.lit(.45f), shadow = true, alpha = 1f - glide(t, .7f, 1.1f)) } }
    // The timing ring: it closes on the player as the shuttle comes; a swipe while it is small hits cleanest.
    for (i in 0..1) { if (i == 1 && !two) continue; val p = r.players[i]
        if (r.served && r.winner < 0 && r.last != i && p.queued == null && r.meetIn < 1.1f) { val o = cam.at(V3(p.x, 2.35f + p.jump, 0f)); val k = (r.meetIn / 1.1f).coerceIn(0f, 1f); val now = r.meetIn < .55f
            drawCircle((if (now) Color(0xFFFFE27A) else Color.White).copy(alpha = .85f - .4f * k), 12.dp.toPx() + 40.dp.toPx() * k, o, style = Stroke((if (now) 3.5f else 2f) * density))
            if (now) boardWords(ink, "Now!", o, 14f, Color(0xFFFFE27A), shadow = true) } }
    // On a tall screen, a near row of fans behind a low board, so the floor below the court is not empty. They jump up after a point.
    if (tall) { val n = 8; val hr = size.width / n * .28f; val boardY = size.height - 40.dp.toPx() - hr * 2.2f; val joy = 1f - glide(c.clock - c.shoutAt, 0f, .9f)
        for (i in 0 until n) { val x = size.width * (i + .5f) / n + (scatter(i, 31) - .5f) * hr; val up = joy * hr * .5f * (.6f + .4f * scatter(i, 3)) * kotlin.math.abs(sin(c.clock * 9f + i))
            val y = boardY - hr * 1.3f + scatter(i, 7) * hr * .4f - up; val shirt = listOf(BadmintonBlue, Color(0xFFFFC93C), BadmintonRed, Color(0xFF3FBF7F), Color(0xFFB07ACF))[i % 5].lit(scatter(i, 11) * .2f - .1f)
            drawRoundRect(shirt, Offset(x - hr * 1.1f, y + hr * .7f), Size(hr * 2.2f, hr * 2.6f), CornerRadius(hr * .8f))
            drawCircle(listOf(Color(0xFFF0C8A0), Color(0xFFC68E62), Color(0xFF8D5A3B), Color(0xFFE6B48C))[i % 4], hr * .78f, Offset(x, y))
            drawArc(listOf(Color(0xFF3A2416), Color(0xFF15110F), Color(0xFFB5672E), Color(0xFF6B4A2A))[(i + 2) % 4], 180f, 180f, true, Offset(x - hr * .8f, y - hr * .82f), Size(hr * 1.6f, hr * 1.3f))
            if (up > hr * .08f) { drawLine(shirt, Offset(x - hr, y + hr), Offset(x - hr * 1.3f, y - hr * .7f), hr * .4f, StrokeCap.Round); drawLine(shirt, Offset(x + hr, y + hr), Offset(x + hr * 1.3f, y - hr * .7f), hr * .4f, StrokeCap.Round) } }
        drawRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF1C2340), Color(0xFF121830)) else listOf(Color(0xFF2E5FAF), Color(0xFF244C8C)), boardY, size.height), Offset(0f, boardY), Size(size.width, size.height - boardY))
        drawLine(Color.White.copy(alpha = .35f), Offset(0f, boardY), Offset(size.width, boardY), 2f * density) }
    if (!r.served && r.time > 0f && (two || r.server == 0)) {
        val instruction = if (!two) "Tap to serve" else if (r.server == 0) "Left · Tap to serve" else "Right · Tap to serve"
        boardWords(ink, instruction, Offset(size.width * .5f, size.height * .22f), 16f, Color.White, shadow = true)
    }
    val ly = size.height - 18.dp.toPx(); val legend = listOf("Up: clear", "Across: drop", "Down: smash")
    for ((i, t) in legend.withIndex()) boardWords(ink, t, Offset(size.width * (i + .5f) / 3f, ly), 13f, Color.White.copy(alpha = .8f), shadow = true)
    val big = min(size.width * .12f, size.height * .09f)
    drawShout(ink, c.shout, c.clock - c.shoutAt, Offset(size.width / 2, size.height * .24f), big, c.shoutColour, 1.5f)
}

/** How a player stands: ready, running to the shuttle, swinging overhead or from low, leaping for a smash, cheering after a point. */
private fun badmintonPose(p: BadmintonPlayer, r: BadmintonRally, who: Int, t: Float): Pose {
    val won = r.winner == who && r.time - r.endAt > .3f; val lost = r.winner >= 0 && r.winner != who && r.time - r.endAt > .3f
    if (won) return Moves.cheer(t + who, who.toFloat()); if (lost) return Moves.sad
    val ready = Pose(hip = V3(0f, .80f, -.04f), lean = V3(0f, .48f, .12f), lh = V3(-.30f, 1.05f, .28f), rh = V3(.30f, 1.25f, .18f), lf = V3(-.24f, .07f, .10f), rf = V3(.24f, .07f, -.08f), bat = V3(.1f, .9f, .2f), nod = -.05f)
    val swing = p.swing
    if (swing > 0f) {
        val k = 1f - swing
        val over = p.shot == BadmintonShot.SMASH || p.shot == BadmintonShot.CLEAR || (p.shot == BadmintonShot.DROP && r.py > 1.9f)
        return if (over) Pose(hip = V3(0f, .86f, 0f), lean = V3(0f, .48f, -.06f + .25f * k), turn = .6f - 1.4f * k, lh = V3(-.30f, 1.55f - .5f * k, .40f), rh = V3(.22f, 2.05f - .9f * k, .10f + .45f * k), lf = V3(-.20f, .07f, .25f), rf = V3(.22f, .07f + .1f * k, -.20f), bat = V3(0f, cos(k * 3f), sin(k * 3f) * .9f), nod = .3f - .4f * k)
        else Pose(hip = V3(0f, .70f, .10f), lean = V3(0f, .42f, .25f), lh = V3(-.30f, .9f, .30f), rh = V3(.30f, .55f + .8f * k, .30f + .2f * k), lf = V3(-.18f, .07f, -.10f), rf = V3(.20f, .09f, .55f), bat = V3(0f, -.4f + 1.4f * k, .9f), nod = -.2f)
    }
    if (p.jump > 0f) return Pose(hip = V3(0f, .92f, 0f), lean = V3(0f, .50f, -.12f), turn = .7f, lh = V3(-.25f, 1.7f, .3f), rh = V3(.25f, 1.95f, -.25f), lf = V3(-.14f, .35f, .08f), rf = V3(.14f, .25f, -.12f), bat = V3(0f, -.2f, -1f), nod = .35f)
    if (abs(p.vx) > .4f) return Moves.run(t * (2.4f + abs(p.vx) * .4f) + who, (abs(p.vx) / 4.5f).coerceIn(.3f, 1f)).with(rh = V3(.32f, 1.25f, .2f), bat = V3(.1f, .9f, .2f))
    return ready.with(hip = V3(0f, .80f + .015f * sin(t * 4f + who), -.04f))
}

/** A racket from the right hand: thin shaft, an oval head with strings. */
private fun DrawScope.drawBadmintonRacket(cam: SportCamera, place: V3, facing: Float, pose: Pose, who: Int) {
    val cs = cos(facing); val sn = sin(facing); fun world(p: V3) = place + V3(p.x * cs + p.z * sn, p.y, -p.x * sn + p.z * cs)
    val hand = pose.v(11); val d = pose.v(22).let { if (it.length < .01f) V3(0f, 1f, 0f) else it.unit() }
    val grip = world(hand); val neck = world(hand + d * .38f); val tip = world(hand + d * .64f); if (!cam.sees(grip, .3f)) return
    val g = cam.at(grip); val n = cam.at(neck); val t = cam.at(tip); val s = cam.scale(grip)
    drawLine(Color(0xFF2B2E36), g, cam.at(world(hand + d * .12f)), s * .03f, StrokeCap.Round); drawLine(Color(0xFF273759), g, n, max(density, s * .012f), StrokeCap.Round)
    val mid = (n + t) / 2f; val len = (t - n).getDistance().coerceAtLeast(1f); val ang = kotlin.math.atan2(t.y - n.y, t.x - n.x) * 57.2958f
    rotate(ang, mid) {
        val w = s * .19f; drawOval(Color.White.copy(alpha = .14f), mid - Offset(len / 2, w / 2), Size(len, w))
        for (k in 1..4) { val x = mid.x - len / 2 + len * k / 5f; drawLine(Color.White.copy(alpha = .35f), Offset(x, mid.y - w * .45f), Offset(x, mid.y + w * .45f), density * .6f) }
        drawLine(Color.White.copy(alpha = .35f), Offset(mid.x - len * .48f, mid.y), Offset(mid.x + len * .48f, mid.y), density * .6f)
        drawOval(if (who == 0) BadmintonBlue.lit(-.2f) else BadmintonRed.lit(-.15f), mid - Offset(len / 2, w / 2), Size(len, w), style = Stroke(max(density, s * .016f)))
    }
}

/** The shuttle: a round cork nose and a skirt of feathers that trails behind it. */
private fun DrawScope.drawBadmintonShuttle(cam: SportCamera, at: V3, angle: Float) {
    if (!cam.sees(at, .3f)) return
    val o = cam.at(at)
    val back = V3(-cos(angle), -sin(angle), 0f)
    val delta = cam.at(at + back * .1f) - o
    val dir = delta / delta.getDistance().coerceAtLeast(.001f)
    val side = Offset(-dir.y, dir.x)
    val unit = max(density, cam.scale(at) * .009f)
    val tail = o + dir * (10f * unit)
    val edge = Color(0xFF152A48)
    val skirt = Path().apply {
        val a = o + side * (1.6f * unit)
        val b = tail + side * (4.6f * unit)
        val d = tail - side * (4.6f * unit)
        val e = o - side * (1.6f * unit)
        moveTo(a.x, a.y)
        lineTo(b.x, b.y)
        lineTo(d.x, d.y)
        lineTo(e.x, e.y)
        close()
    }
    drawPath(skirt, Color.White)
    drawPath(skirt, edge, style = Stroke(1.5f * unit, join = StrokeJoin.Round))
    for (k in -1..1) drawLine(Color(0xFF86A4BA), o, tail + side * (k * 2.4f * unit), .75f * unit)
    drawCircle(edge, 4f * unit, o)
    drawCircle(Color(0xFFFFD445), 2.65f * unit, o)
    drawCircle(Color.White, .95f * unit, o - Offset(unit, unit))
}

// ==================== HOW TO PLAY AND COVER ====================

private fun DrawScope.badmintonMoment(t: Float, ink: TextMeasurer, two: Boolean, act: (BadmintonRally, Float) -> Unit) {
    val c = BadmintonScene(1, floatArrayOf(4.7f, 4.4f), 11); val bot = BadmintonBot(1, .5f, 3); var k = 0f
    while (k < t) {
        val r = c.rally; if (k > .1f && !r.served) r.serve(true); act(r, k); bot.drive(r); val p = r.players[0]
        if (p.queued == BadmintonShot.SMASH && r.y in 3.0f..4.3f && r.vy < 0f && abs(r.x - p.x) < 1.2f && r.last != 0) r.jump(0)
        val q = r.reach(0); if (q != null && (r.y < 2.75f + p.jump || r.vy > 0f && r.y < 1.2f)) r.strike(0, p.queued ?: BadmintonShot.LIFT, q)
        r.step(Badminton.DT); c.motes.step(Badminton.DT); k += Badminton.DT
    }
    c.clock = t; c.man.jump(V3(0f, 4.2f, -12.5f), V3(0f, 1.7f, 0f), if (size.height > size.width) (size.width / size.height * 1.32f).coerceIn(.62f, 1f) else 1f)
    drawBadmintonHall(c, 1f, ink, two, 0f)
}

/** The moment in a guide when the player's shot is asked for: just before the served shuttle comes down. */
private const val BadmintonGuideAsk = 1.55f

internal val BadmintonGuide = listOf(
    GuidePage("Swipe up to clear", "Your player runs to the shuttle by itself. When the ring closes, swipe up for a high clear to the back.", 3.8f) { t, ink ->
        badmintonMoment(t, ink, false) { r, k -> if (k > BadmintonGuideAsk && r.last == 1 && r.players[0].queued == null) r.players[0].ask(BadmintonShot.CLEAR, r.time) }
        if (t in BadmintonGuideAsk - .4f..BadmintonGuideAsk + .3f) drawFinger(Offset(size.width * .3f, size.height * (.72f - .18f * glide(t, BadmintonGuideAsk - .3f, BadmintonGuideAsk))), size.height * .1f, 1f, true)
    },
    GuidePage("Across to drop", "Swipe towards the net for a soft drop. It falls just over the net, far from a rival who stands deep.", 3.8f) { t, ink ->
        badmintonMoment(t, ink, false) { r, k -> if (k > BadmintonGuideAsk && r.last == 1 && r.players[0].queued == null) r.players[0].ask(BadmintonShot.DROP, r.time) }
        if (t in BadmintonGuideAsk - .4f..BadmintonGuideAsk + .3f) drawFinger(Offset(size.width * (.22f + .2f * glide(t, BadmintonGuideAsk - .3f, BadmintonGuideAsk)), size.height * .66f), size.height * .1f, 1f, true)
    },
    GuidePage("Down to smash", "When the shuttle is high, swipe down: your player leaps and smashes it.", 3.6f) { t, ink ->
        badmintonMoment(t, ink, false) { r, k -> if (k > BadmintonGuideAsk - .4f && r.last == 1 && r.players[0].queued == null) r.players[0].ask(BadmintonShot.SMASH, r.time) }
        if (t in BadmintonGuideAsk - .7f..BadmintonGuideAsk) drawFinger(Offset(size.width * .3f, size.height * (.5f + .18f * glide(t, BadmintonGuideAsk - .6f, BadmintonGuideAsk - .2f))), size.height * .1f, 1f, true)
    },
    GuidePage("Two players", "Choose Two players: Blue swipes on the left half of the screen, Red on the right. First to 21, or 11 for a short game.", 3.4f) { t, ink ->
        badmintonMoment(t, ink, true) { r, k -> if (k > BadmintonGuideAsk && r.last == 1 && r.players[0].queued == null) r.players[0].ask(BadmintonShot.CLEAR, r.time) }
    }
)

internal fun DrawScope.drawBadmintonCover() {
    val h = min(size.width, size.height) * .9f; val c = center
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF3FAE70), Color(0xFF1E6B42)), c - Offset(0f, h * .1f), h * .6f), h * .5f, c)
    for (k in -2..2) drawLine(Color.White.copy(alpha = .5f), c + Offset(k * h * .2f, -h * .45f), c + Offset(k * h * .2f, h * .45f), h * .008f)
    // Racket.
    val head = c + Offset(-h * .1f, -h * .05f)
    drawLine(Color(0xFFD0D4DA), head + Offset(h * .1f, h * .13f), c + Offset(h * .22f, h * .34f), h * .02f, StrokeCap.Round); drawLine(Color(0xFF2B2E36), c + Offset(h * .17f, h * .26f), c + Offset(h * .24f, h * .37f), h * .045f, StrokeCap.Round)
    rotate(-35f, head) {
        drawOval(Color.White.copy(alpha = .15f), head - Offset(h * .14f, h * .19f), Size(h * .28f, h * .38f))
        for (k in -3..3) { drawLine(Color.White.copy(alpha = .6f), head + Offset(k * h * .035f, -h * .18f), head + Offset(k * h * .035f, h * .18f), h * .004f); drawLine(Color.White.copy(alpha = .6f), head + Offset(-h * .13f, k * h * .045f), head + Offset(h * .13f, k * h * .045f), h * .004f) }
        drawOval(BadmintonBlue, head - Offset(h * .14f, h * .19f), Size(h * .28f, h * .38f), style = Stroke(h * .025f))
    }
    // Shuttle flying up and away.
    val s = c + Offset(h * .2f, -h * .22f)
    rotate(35f, s) {
        drawPath(Path().apply { moveTo(s.x - h * .025f, s.y); lineTo(s.x - h * .07f, s.y + h * .16f); lineTo(s.x + h * .07f, s.y + h * .16f); lineTo(s.x + h * .025f, s.y); close() }, Color(0xFFF8F8F4))
        for (k in -2..2) drawLine(Color(0xFFB9BCC4), Offset(s.x + k * h * .009f, s.y), Offset(s.x + k * h * .03f, s.y + h * .16f), h * .004f)
        drawCircle(Color(0xFFE9D3A8), h * .035f, s)
    }
    drawCircle(Color.White.copy(alpha = .85f), h * .5f, c, style = Stroke(h * .022f))
}
