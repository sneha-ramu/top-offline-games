package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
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
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private const val BeachVolleyPi = PI.toFloat()
private val BeachVolleyBlue = Color(0xFF1E7FD8)
private val BeachVolleyCoral = Color(0xFFF0603A)
private val BeachVolleyKits = listOf(
    Kit(Color(0xFF1E7FD8), trousers = Color(0xFF15386E), trim = Color(0xFFFFFFFF), skin = Color(0xFFE6B48C), hair = Color(0xFF6B4226), hat = Hat.CAP, hatColour = Color(0xFFFFFFFF), shorts = true, shoes = Color(0xFFE6B48C), number = 1),
    Kit(Color(0xFF1E7FD8), trousers = Color(0xFF15386E), trim = Color(0xFFFFFFFF), skin = Color(0xFFB07A55), hair = Color(0xFF1C1410), hat = Hat.NONE, shorts = true, shoes = Color(0xFFB07A55), number = 2),
    Kit(Color(0xFFF0603A), trousers = Color(0xFF2B2B33), trim = Color(0xFFFFE27A), skin = Color(0xFFC98B5E), hair = Color(0xFF2B1B14), hat = Hat.SUNHAT, hatColour = Color(0xFFF7E6C4), shorts = true, shoes = Color(0xFFC98B5E), number = 7),
    Kit(Color(0xFFF0603A), trousers = Color(0xFF2B2B33), trim = Color(0xFFFFE27A), skin = Color(0xFFEBC3A0), hair = Color(0xFFB8862E), hat = Hat.NONE, shorts = true, shoes = Color(0xFFEBC3A0), number = 9)
)
private enum class BeachVolleyStage { READY, PLAY, POINT }

private class BeachVolleyScene(var rally: BeachVolleyRally) {
    val cam = SportCamera(); val man = CameraMan(V3(0f, 3.4f, -15f), V3(0f, 2.2f, 0f), .8f); var clock = 0f; var camT = 0f
    val motes = Motes(220); val say = Duel2pSay()
    var shout = ""; var shoutAt = -9f; var shoutColour = Color.White; var shake = 0f; var joy = 0f
    val shown = Array(4) { beachVolleyPose(rally.men[it], rally, 0f) }; var ballZ = beachVolleyZ(rally.serverMan); var ballTurn = 0f
    val trail = ArrayList<V3>(); val prints = ArrayList<V3>()
    val keys = HashSet<Key>(); var waveAt = 0f
    val ballPx = arrayOf(Offset.Zero); var wPx = 0f
    /** Where words about the ball go: above it, kept clear of the picture's sides. */
    fun sayAt(up: Float) = Offset(if (wPx > 0f) ballPx[0].x.coerceIn(wPx * .16f, wPx * .84f) else ballPx[0].x, max(60f, ballPx[0].y - up))
}

@Composable
internal fun BeachVolleyGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { BeachVolleyHall(game, state, store, endless) }
}

@Composable
private fun BeachVolleyHall(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<DuoSave<BeachVolleyState>>(store, game.id, session)
    val soloSave = saved?.solo?.takeIf { !it.two && it.endless == endless && (endless || it.level == level) }
    var solo by remember(session) { mutableStateOf(soloSave ?: BeachVolleyState(level, endless, seed = Random.nextInt(1, 1_000_000))) }
    var duo by rememberLocalMatch(store, game.id, session, saved?.duo, BeachVolleyState.serializer(),
        isLocal = { it.two }, hasScore = { it.mine + it.theirs + it.won + it.lost > 0 }
    ) { BeachVolleyState(1, true, true, seed = Random.nextInt(1, 1_000_000)) }
    var two by remember(session) { mutableStateOf(saved?.two ?: false) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { DuoSave(solo, duo, two) }
    val header = BotSkillLevel.fromId(state.config.botSkillId).ordinal
    key(two) {
        BeachVolleyCourt(game, store, if (two) duo else solo, { if (two) duo = it else solo = it }, header, two, endless, finished, state.dailyModeActive, onTwo = { if (it != two) { store.playTap(); two = it } }) { s ->
            if (two || endless) { val n = BeachVolley.next(s); if (!two) store.updateVaultBestScore(game, n.won * 100); if (two) duo = n else solo = n }
            else { finished = true; if (s.winner == 0) store.recordVaultWin(game, 100 + (s.mine - s.theirs) * 8 + level * 10, "Game won!", BeachVolley.stars(s)) else store.recordVaultLoss(game, "Game to the computer", "Tap just as the ball drops to your player, and spike at the very top of the jump") }
        }
    }
}

@Composable
private fun BeachVolleyCourt(game: VaultGame, store: TopGamesStore, now: BeachVolleyState, set: (BeachVolleyState) -> Unit, header: Int, two: Boolean, endless: Boolean, finished: Boolean, daily: Boolean, onTwo: (Boolean) -> Unit, onEnd: (BeachVolleyState) -> Unit) {
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer()
    val strength = now.level + if (endless) now.won else 0
    val skill = floatArrayOf(BeachVolley.mix(strength + 3, header), BeachVolley.mix(strength, header))
    val human = booleanArrayOf(true, two)
    fun rally() = BeachVolleyRally(now.server, if (now.server == 0) now.turn0 else now.turn1, Random.nextInt(), skill, human)
    val scene = remember { BeachVolleyScene(rally()) }; val clock = remember { SportClock(BeachVolley.DT) }
    var stage by remember { mutableStateOf(BeachVolleyStage.READY) }; var cheer by remember { mutableStateOf<String?>(null) }
    val latest by rememberUpdatedState(now)
    LaunchedEffect(Unit) { if (now.winner >= 0) { delay(300); onEnd(now) } }
    fun name(who: Int) = if (two) (if (who == 0) "Blue" else "Coral") else if (who == 0) "You" else "The computer"
    fun shout(text: String, col: Color = Color.White) { scene.shout = text; scene.shoutAt = scene.clock; scene.shoutColour = col }

    fun newRally() {
        val s = latest; scene.rally = BeachVolleyRally(s.server, if (s.server == 0) s.turn0 else s.turn1, Random.nextInt(), skill, human); scene.trail.clear(); stage = BeachVolleyStage.PLAY
        scene.ballZ = beachVolleyZ(scene.rally.serverMan)
        scene.shout = ""
    }

    fun rallyOver(r: BeachVolleyRally) {
        val by = r.winner; val s = BeachVolley.point(latest, by); set(s); stage = BeachVolleyStage.POINT
        val text = when { r.why == BeachVolleyWhy.OUT -> "Out!"; r.why == BeachVolleyWhy.BLOCK -> "Blocked!"; r.lastKind == BeachVolleyEvent.SERVE && r.why == BeachVolleyWhy.IN -> "Ace!"; two -> "${name(by)} scores"; by == 0 -> "Point!"; else -> "Their point" }
        shout(text, if (by == 0) BeachVolleyBlue.lit(.5f) else BeachVolleyCoral.lit(.4f))
        store.playClip("ref_whistle.wav", 0, .35f)
        if (by == 0 || two) store.playClip("crowd_cheer.wav", gain = .45f) else store.playClip("crowd_ooh.wav", gain = .3f)
        scene.joy = 1f
        scope.launch {
            delay(1500)
            if (s.winner >= 0) { if (s.winner == 0 || two) store.playEffect(FoleyEffect.SUGAR_WIN); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                if (two || endless) { cheer = if (two) "${name(s.winner)} wins!" else if (s.winner == 0) "Game won!" else "Game to the computer"; delay(1900); cheer = null }
                onEnd(s); if (!two && !endless) return@launch; delay(40) }
            newRally()
        }
    }

    SportLoop(clock, stage != BeachVolleyStage.READY && !finished) { dt ->
        val c = scene; val r = c.rally; c.clock += dt; c.motes.step(dt); c.say.step(dt); c.shake = max(0f, c.shake - dt * 3f); c.joy = max(0f, c.joy - dt * .4f)
        r.step(dt) { e, team, q ->
            val p = V3(r.bx, r.by, c.ballZ)
            when (e) {
                BeachVolleyEvent.TOSS -> store.playClip("beach_set.wav", -5, .2f)
                BeachVolleyEvent.SERVE -> { store.playClip("beach_spike.wav", 2, .4f + .3f * q); if (human[team]) beachVolleyWord(c, q, team) }
                BeachVolleyEvent.PASS -> { store.playClip("beach_bump.wav", Random.nextInt(-1, 2), .45f + .2f * q); if (human[team]) { beachVolleyWord(c, q, team); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } }
                BeachVolleyEvent.SET -> { store.playClip("beach_set.wav", Random.nextInt(-1, 2), .4f + .2f * q); if (human[team]) beachVolleyWord(c, q, team) }
                BeachVolleyEvent.JUMP -> { store.playClip("beach_jump.wav", 0, .4f); beachVolleyPuff(c, r.men.filter { it.team == team }.maxByOrNull { it.vy }?.x ?: r.bx, 0f, 8) }
                BeachVolleyEvent.SPIKE -> { store.playClip("beach_spike.wav", 0, .55f + .35f * q); c.shake = .5f + .5f * q; c.joy = .6f; haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    repeat(10) { val a = c.motes.rng.nextFloat() * 2 * BeachVolleyPi; c.motes.add(p.x, p.y, cos(a) * 3f, sin(a) * 3f, .05f, .35f, Color(0xFFFFF1B0), kind = 2) }
                    c.say.say(if (q > .8f) "Smash!" else "Spike!", c.sayAt(40f), Color(0xFFFFE27A), big = q > .8f) }
                BeachVolleyEvent.SHOT -> { store.playClip("beach_set.wav", 3, .4f); c.say.say("Shot", c.sayAt(40f), Color.White) }
                BeachVolleyEvent.BLOCK -> { store.playClip("beach_spike.wav", -4, .6f); c.shake = .6f; c.say.say("Block!", c.sayAt(40f), Color(0xFF9EE7FF), big = true) }
                BeachVolleyEvent.NET -> store.playClip("pong_net.wav", -5, .55f)
                BeachVolleyEvent.SAND -> { store.playClip("beach_sand.wav", 0, (.3f + q * .05f).coerceAtMost(.8f)); beachVolleyPuff(c, r.bx, c.ballZ, 18) }
                BeachVolleyEvent.OUT, BeachVolleyEvent.POINT -> {}
            }
        }
        // The ball drifts in depth to whoever plays it, and spins.
        val goalZ = if (!r.served) beachVolleyZ(r.serverMan) else r.receiver?.let { beachVolleyZ(it) } ?: 0f; c.ballZ += (goalZ - c.ballZ) * min(1f, dt * 2.5f); c.ballTurn += r.spin * dt
        if (r.lastKind == BeachVolleyEvent.SPIKE && r.winner < 0 && abs(r.bvx) > 8f) { c.trail += V3(r.bx, r.by, c.ballZ); if (c.trail.size > 14) c.trail.removeAt(0) } else if (c.trail.isNotEmpty()) c.trail.removeAt(0)
        // Feet leave prints in the sand.
        for (m in r.men) if (!m.air && abs(m.vx) > 2f && (c.clock * 6f).toInt() != ((c.clock - dt) * 6f).toInt()) { c.prints += V3(m.x, 0f, beachVolleyZ(m)); if (c.prints.size > 60) c.prints.removeAt(0); if (c.motes.rng.nextFloat() < .4f) beachVolleyPuff(c, m.x, beachVolleyZ(m), 2) }
        // Now and then a wave runs up the beach.
        if (c.clock > c.waveAt) { c.waveAt = c.clock + 5f + c.motes.rng.nextFloat() * 4f; store.playClip("beach_wave.wav", 0, .16f) }
        for (i in 0..3) c.shown[i] = c.shown[i].mix(beachVolleyPose(r.men[i], r, c.clock), min(1f, dt * 18f))
        if (stage == BeachVolleyStage.PLAY && r.winner >= 0 && r.time - r.endAt > .5f) rallyOver(r)
    }

    fun tapFor(team: Int, swipe: Boolean) {
        if (stage == BeachVolleyStage.READY && !finished && latest.winner < 0) { newRally(); store.playTap() }
        if (stage != BeachVolleyStage.PLAY || !human[team]) return
        if (swipe) scene.rally.swipe(team) else scene.rally.tap(team)
    }

    SportTable(
        top = { m, _ ->
            val srv = now.server
            DuoCard(m, (if (two) "Two players" else if (endless) "Endless" else "Level ${now.level}") + "  ·  First to ${now.target}",
                Side(if (two) "Blue" else "You", "${now.mine}", srv == 0, BeachVolleyBlue) { BeachVolleyServeNote(srv == 0, if (two || endless) now.won else -1) },
                Side(if (two) "Coral" else "Computer", "${now.theirs}", srv == 1, BeachVolleyCoral) { BeachVolleyServeNote(srv == 1, if (two || endless) now.lost else -1) })
        },
        tools = { m, wide -> DuoTools(m, wide, two, { if (stage != BeachVolleyStage.POINT) onTwo(it) }, if (daily || two) null else { mm -> EndlessTool(mm, store, game.id, endless, !finished && stage != BeachVolleyStage.POINT) }) }, slim = .56f, broad = 1.9f
    ) { _ ->
        Box(Modifier.fillMaxSize()) {
            Canvas(Modifier.fillMaxSize().sportFrame().semantics { contentDescription = "Beach volleyball. ${now.mine} to ${now.theirs}. Tap to toss. Tap again near the top to serve. Tap to pass, set, jump and spike." }
                .arcadeKeys { key, down ->
                    val map = mapOf(Key.Spacebar to (0 to false), Key.A to (0 to false), Key.S to (0 to true), Key.DirectionUp to (0 to true), Key.L to (1 to false), Key.K to (1 to true), Key.Enter to (0 to false))
                    val (team, swipe) = map[key] ?: return@arcadeKeys false
                    if (down && key !in scene.keys) tapFor(if (two) team else 0, swipe)
                    if (down) scene.keys += key else scene.keys -= key
                    true
                }
                .pointerInput(two) {
                    awaitPointerEventScope {
                        val starts = HashMap<PointerId, Pair<Int, Offset>>()
                        while (true) {
                            val e = awaitPointerEvent()
                            for (ch in e.changes) {
                                if (ch.pressed && !ch.previousPressed) { val team = if (two && ch.position.x > size.width / 2) 1 else 0; starts[ch.id] = team to ch.position; tapFor(team, false) }
                                val st = starts[ch.id]
                                if (st != null && (ch.position - st.second).getDistance() > 34f * density) { tapFor(st.first, true); starts.remove(ch.id) }
                                if (!ch.pressed) starts.remove(ch.id)
                                ch.consume()
                            }
                        }
                    }
                }) {
                clock.frame; drawBeachVolleyScene(scene, ink, two)
            }
            Duel2pSayLayer(scene.say, Modifier.fillMaxSize())
            Cheer(cheer)
            if (stage == BeachVolleyStage.READY && !finished && cheer == null) NotePill(
                when {
                    two -> (if (now.server == 0) "Blue left" else "Coral right") + " · Tap to toss, then tap to serve"
                    now.server == 0 -> "Tap to toss, then tap at the top to serve"
                    else -> "Tap to start · Tap as the ball drops to pass"
                }, BiasAlignment(0f, .78f)
            )
        }
    }
}

private fun beachVolleyZ(m: BeachVolleyMan) = if (m.idx == 0) 1.1f else -1.0f
private fun beachVolleyPuff(c: BeachVolleyScene, x: Float, z: Float, n: Int) { val r = c.motes.rng; repeat(n) { val a = r.nextFloat() * BeachVolleyPi; c.motes.add(x + (r.nextFloat() - .5f) * .3f, .05f, cos(a) * (.6f + r.nextFloat() * 1.4f), sin(a) * (1f + r.nextFloat() * 1.6f), .03f + r.nextFloat() * .04f, .6f + r.nextFloat() * .4f, Color(0xFFE9D3A4), pull = -6f, kind = 1, spin = z) } }
private fun beachVolleyWord(c: BeachVolleyScene, q: Float, team: Int) {
    val (t, col) = when { q > .85f -> "Perfect!" to Color(0xFFFFE27A); q > .55f -> "Good" to Color.White; else -> "Rushed" to Color(0xFFFFB0A0) }
    c.say.say(t, c.sayAt(46f), col, big = q > .85f)
}

@Composable
private fun BeachVolleyServeNote(serving: Boolean, games: Int) = Canvas(Modifier.fillMaxWidth().height(10.dp)) {
    val r = size.height / 2; var x = r
    if (serving) { drawBeachVolleyBall(Offset(r, r), r, 0f); x += r * 3f }
    if (games >= 0) for (i in 0 until min(games, 8)) drawCircle(Color(0xFFE9A91E), r * .8f, Offset(x + i * r * 2.4f, r))
}

// ==================== POSES ====================

private object BeachVolleyPoses {
    private fun v(x: Float, y: Float, z: Float) = V3(x, y, z)
    val pass = Pose(hip = v(0f, .70f, -.06f), lean = v(0f, .42f, .26f), lh = v(-.05f, .78f, .46f), rh = v(.05f, .78f, .46f), lf = v(-.24f, .07f, .10f), rf = v(.24f, .07f, -.10f), nod = -.3f)
    val set = Pose(hip = v(0f, .84f, 0f), lean = v(0f, .50f, .02f), lh = v(-.11f, 1.86f, .16f), rh = v(.11f, 1.86f, .16f), lf = v(-.16f, .07f, .08f), rf = v(.16f, .07f, -.08f), nod = .5f)
    val jump = Pose(hip = v(0f, .92f, 0f), lean = v(0f, .50f, -.04f), lh = v(-.18f, 1.92f, .22f), rh = v(.26f, 1.90f, -.26f), lf = v(-.12f, .14f, .04f), rf = v(.12f, .22f, -.10f), nod = .35f, turn = .5f)
    val spike = Pose(hip = v(0f, .92f, .04f), lean = v(0f, .49f, .12f), lh = v(-.24f, 1.20f, .20f), rh = v(.10f, 1.40f, .62f), lf = v(-.12f, .20f, .10f), rf = v(.12f, .30f, -.14f), nod = -.2f, turn = -.6f)
    val block = Pose(hip = v(0f, .92f, 0f), lean = v(0f, .50f, .03f), lh = v(-.13f, 2.12f, .18f), rh = v(.13f, 2.12f, .18f), lf = v(-.12f, .12f, 0f), rf = v(.12f, .12f, 0f), nod = .25f)
    val toss = Pose(hip = v(0f, .88f, 0f), lean = v(0f, .50f, .02f), turn = .4f, lh = v(-.12f, 1.85f, .30f), rh = v(.28f, 1.70f, -.30f), lf = v(-.14f, .07f, .14f), rf = v(.14f, .07f, -.14f), nod = .45f)
    val serve = Pose(hip = v(0f, .88f, .1f), lean = v(0f, .49f, .14f), turn = -.5f, lh = v(-.28f, 1.05f, .10f), rh = v(.06f, 1.70f, .55f), lf = v(-.14f, .07f, .26f), rf = v(.14f, .14f, -.14f), nod = .1f)
}

private fun beachVolleyPose(m: BeachVolleyMan, r: BeachVolleyRally, t: Float): Pose = when (m.act) {
    BeachVolleyAct.READY -> Moves.ready(t + m.idx)
    BeachVolleyAct.RUN -> Moves.run(m.x / 2.2f, (abs(m.vx) / 5.6f).coerceIn(.3f, 1f))
    BeachVolleyAct.PASS -> BeachVolleyPoses.pass
    BeachVolleyAct.SET -> BeachVolleyPoses.set
    BeachVolleyAct.JUMP -> if (m.vy > 1.5f) Moves.ready(0f).mix(BeachVolleyPoses.jump, glide(m.t, 0f, .2f)) else BeachVolleyPoses.jump
    BeachVolleyAct.SPIKE, BeachVolleyAct.SHOT -> {
        val impact = BeachVolleyPoses.jump.with(rh = V3(.17f, 2.01f, .22f), turn = .08f)
        val follow = BeachVolleyPoses.spike.with(rh = V3(-.18f, 1.08f, .42f), turn = -.62f)
        impact.mix(BeachVolleyPoses.spike, glide(m.t, 0f, .10f)).mix(follow, glide(m.t, .10f, .27f))
    }
    BeachVolleyAct.BLOCK -> BeachVolleyPoses.block
    BeachVolleyAct.TOSS -> BeachVolleyPoses.toss
    BeachVolleyAct.SERVE -> if (r.served) BeachVolleyPoses.serve else Moves.idle(t).with(rh = V3(.10f, 1.05f, .32f), lh = V3(-.10f, 1.05f, .32f))
    BeachVolleyAct.DIVE -> Moves.dive(glide(m.t, 0f, .23f), 0f)
    BeachVolleyAct.JOY -> Moves.cheer(t, m.idx.toFloat())
    BeachVolleyAct.SAD -> Moves.sad
}

// ==================== DRAWING ====================

/** Follow play gently in solo. Keep the net stationary for two players.
 * Limit the actual projected extent as well as the target so a fast serve cannot outrun the camera. */
internal fun fitBeachCourt(
    cam: SportCamera, man: CameraMan, size: Size, r: BeachVolleyRally, ballZ: Float,
    two: Boolean, dt: Float, firstFrame: Boolean
) {
    val aspect = size.width / size.height
    val follow = if (two) 0f else (r.bx * .14f).coerceIn(-1.2f, 1.2f)
    val eye = V3(2.2f + follow, 4.3f, -16f)
    val target = V3(.42f + follow, 1.5f, 0f)
    val zoom = min(1.4f, aspect * if (two) .85f else 1.20f)
    if (firstFrame) man.jump(eye, target, zoom)
    else if (dt > 0f) man.follow(eye, target, zoom, dt, 3.8f)
    cam.mid = if (aspect > 1.1f) .56f else .58f
    man.set(cam, size)
    var scale = 1f
    fun include(pos: V3, radius: Float) {
        val p = cam.at(pos)
        val width = abs(p.x - size.width * .5f) + cam.scale(pos) * radius
        scale = min(scale, size.width * .48f / width)
        if (p.y < size.height * cam.mid) {
            scale = min(scale, size.height * (cam.mid - .07f) / (size.height * cam.mid - p.y + cam.scale(pos) * radius))
        }
    }
    for (m in r.men) include(V3(m.x, m.y + 1.2f, beachVolleyZ(m)), .78f)
    include(V3(r.bx, r.by, ballZ), .55f)
    if (scale < 1f) {
        man.zoom *= scale
        man.set(cam, size)
    }
}

private fun DrawScope.drawBeachVolleyScene(c: BeachVolleyScene, ink: TextMeasurer, two: Boolean) {
    val r = c.rally; val cam = c.cam; val dusk = Look.dark; c.wPx = size.width
    // Frame the entire rally, including the back line on both ends of a portrait screen.
    val frameDt = (c.clock - c.camT).coerceIn(0f, .05f)
    c.camT = c.clock
    fitBeachCourt(cam, c.man, size, r, c.ballZ, two, frameDt, c.camT <= frameDt)
    val sh = if (c.shake > 0f) Offset(sin(c.clock * 70f) * c.shake * size.minDimension * .006f, cos(c.clock * 53f) * c.shake * size.minDimension * .005f) else Offset.Zero
    translate(sh.x, sh.y) {
        drawBeachVolleyWorld(c, cam, dusk)
        drawBeachVolleyCourt(c, cam, dusk)
        // Highlight the active teammate without drawing over their face or the ball.
        val active = if (!r.served) r.serverMan else r.receiver
        if (active != null && r.winner < 0 && (two || active.team == 0)) {
            val foot = V3(active.x, .02f, beachVolleyZ(active))
            val at = cam.at(foot)
            val radius = max(10.dp.toPx(), cam.scale(foot) * .75f)
            val team = if (active.team == 0) BeachVolleyBlue else BeachVolleyCoral
            val start = at - Offset(radius, radius * .26f)
            val span = Size(radius * 2f, radius * .52f)
            drawOval(Color.White, start, span, style = Stroke(4f * density))
            drawOval(team, start, span, style = Stroke(2f * density))
        }
        // People and the net, the far ones first.
        val things = ArrayList<Pair<Float, () -> Unit>>()
        for ((i, m) in r.men.withIndex()) { val z = beachVolleyZ(m); things += z to { drawFigure(cam, V3(m.x, m.y, z), if (m.face > 0f) BeachVolleyPi / 2 else -BeachVolleyPi / 2, c.shown[i], BeachVolleyKits[i], ink = ink, dim = if (dusk) .08f else 0f) } }
        things += 0.01f to { drawBeachVolleyNet(cam, dusk) }
        things += c.ballZ - .05f to { drawBeachVolleyBallIn(c, cam) }
        things.sortedByDescending { it.first }.forEach { it.second() }
        c.motes.each { m -> val p = cam.at(V3(m.x, m.y, m.spin)); val s = cam.scale(V3(m.x, m.y, m.spin)); val col = m.color.copy(alpha = (1f - m.k) * if (m.kind == 2) 1f else .75f)
            if (m.kind == 2) drawLine(col, p, p + Offset(m.vx, -m.vy) * (s * .04f), s * .04f, StrokeCap.Round) else drawCircle(col, (m.r * s).coerceAtLeast(1f), p) }
    }
    // Warm light at dusk, bright haze at noon.
    drawRect(Brush.verticalGradient(if (dusk) listOf(Color(0x22FF8A3D), Color(0x00000000), Color(0x33201040)) else listOf(Color(0x18FFFFFF), Color(0x00000000), Color(0x10F0C080))))
    if (r.time > 0f && r.winner < 0) {
        val side = if (!r.served) r.server else r.side
        val cue = when {
            !two && side == 1 -> if (r.touches == 2) "Tap to block" else "Watch the ball"
            !r.tossed -> "Tap to toss"
            !r.served -> "Tap at the top to serve"
            r.touches == 0 -> "Tap as it drops to pass"
            r.touches == 1 -> "Tap to set"
            r.touches == 2 -> if (r.receiver?.air == true) "Tap to spike" else "Tap to jump"
            else -> "Watch the ball"
        }
        val label = if (!two) cue else (if (side == 0) "Left · " else "Right · ") + cue
        val half = min(size.width * .48f, 131.dp.toPx())
        val centre = Offset(size.width * .5f, size.height - 25.dp.toPx())
        val height = 34.dp.toPx()
        drawRoundRect(Color(0xED172A4F), centre - Offset(half, height / 2), Size(half * 2, height), CornerRadius(height / 2))
        boardWords(ink, label, centre, min(14f, half / density / 9f), Color.White)
    }
    val since = c.clock - c.shoutAt; drawShout(ink, c.shout, since, Offset(size.width / 2, size.height * .24f), min(size.width * .12f, size.height * .075f), c.shoutColour, 1.4f)
}

private val BeachVolleyCrowdCache = HashMap<Boolean, ImageBitmap>()
private fun beachVolleyCrowd(dusk: Boolean) = BeachVolleyCrowdCache.getOrPut(dusk) {
    bake(1024, 200) {
        val rng = Random(23); val rows = 5; val rh = size.height / rows
        for (r in 0 until rows) {
            val y = r * rh; drawRect(Color(0xFFDCE3EA).lit(if (dusk) -.45f else 0f), Offset(0f, y + rh * .75f), Size(size.width, rh * .25f)); drawRect(Color(0xFF8E9AA8).lit(if (dusk) -.4f else 0f), Offset(0f, y + rh * .95f), Size(size.width, rh * .05f))
            val n = 44; val sw = size.width / n
            for (i in 0 until n) {
                if (rng.nextFloat() < .12f) continue
                val x = (i + .5f + (r % 2) * .5f) * sw + (rng.nextFloat() - .5f) * sw * .3f
                val shirt = listOf(Color(0xFFFFFFFF), Color(0xFFFFC93C), Color(0xFF2FB5C9), Color(0xFFFF6F61), Color(0xFF7BC67B), Color(0xFFB57EDC), Color(0xFF3A6FD8), Color(0xFFFF9E3D))[rng.nextInt(8)].lit(if (dusk) -.35f else 0f)
                val face = listOf(Color(0xFFF0C39B), Color(0xFFC98B5E), Color(0xFF8A5A3C), Color(0xFFE0AB80))[rng.nextInt(4)].lit(if (dusk) -.35f else 0f)
                val cy = y + rh * .38f; val k = .85f + rng.nextFloat() * .3f
                drawRoundRect(shirt, Offset(x - sw * .34f * k, cy), Size(sw * .68f * k, rh * .5f), CornerRadius(sw * .28f))
                drawCircle(face, sw * .22f * k, Offset(x, cy - rh * .04f))
                if (rng.nextFloat() < .3f) drawArc(listOf(Color(0xFFF7E6C4), Color(0xFFFF6F61), Color(0xFF2B2B33))[rng.nextInt(3)].lit(if (dusk) -.3f else 0f), 180f, 180f, true, Offset(x - sw * .32f * k, cy - rh * .14f), Size(sw * .64f * k, sw * .4f * k))
                if (rng.nextFloat() < .12f) drawLine(face, Offset(x + sw * .25f, cy + rh * .1f), Offset(x + sw * .45f, cy - rh * .35f), sw * .12f, StrokeCap.Round)
            }
        }
    }
}

private fun DrawScope.drawBeachVolleyWorld(c: BeachVolleyScene, cam: SportCamera, dusk: Boolean) {
    val hz = cam.horizon; val t = c.clock
    // Sky with the sun: high and white at noon, low and orange at dusk.
    drawRect(Brush.verticalGradient(if (dusk) listOf(Color(0xFF2B2160), Color(0xFF8E4A86), Color(0xFFF08A5A), Color(0xFFFFC27A)) else listOf(Color(0xFF3F8FE0), Color(0xFF7DC0F2), Color(0xFFBFE6FA), Color(0xFFE8F7FF)), 0f, hz + 2f), size = Size(size.width, hz + 2f))
    val sun = Offset(size.width * (if (dusk) .72f else .78f), if (dusk) hz - size.height * .06f else hz - size.height * .34f); val sr = size.minDimension * (if (dusk) .09f else .05f)
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf((if (dusk) Color(0xFFFFB46A) else Color.White).copy(alpha = .55f), Color.Transparent), sun, sr * 5f), sr * 5f, sun)
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFFDF2), if (dusk) Color(0xFFFFA860) else Color(0xFFFFF3C2)), sun, sr), sr, sun)
    for (i in 0 until 4) { val x = ((scatter(i, 2) * 1.6f + t * .006f * (1 + i % 2)) % 1.4f - .2f) * size.width; val y = hz - size.height * (.12f + scatter(i, 4) * .25f)
        drawPuffCloud(Offset(x, y), size.minDimension * (.04f + .03f * scatter(i, 6)), (if (dusk) Color(0xFFFFC9B0) else Color.White).copy(alpha = .85f)) }
    // Gulls.
    for (i in 0 until 3) { val x = ((scatter(i, 9) + t * .02f) % 1.2f - .1f) * size.width; val y = hz - size.height * (.2f + .1f * scatter(i, 11)) + sin(t * 2f + i) * 4f; val w = size.minDimension * .016f; val flap = sin(t * 7f + i * 2f) * w * .5f
        drawPath(Path().apply { moveTo(x - w, y - flap); quadraticTo(x - w * .5f, y - w * .6f, x, y); quadraticTo(x + w * .5f, y - w * .6f, x + w, y - flap) }, Color(0xFF2E3442).copy(alpha = .7f), style = Stroke(w * .2f, cap = StrokeCap.Round)) }
    // The sea from the horizon to the shore, with the sun's path glittering on it.
    val shore = cam.at(V3(0f, 0f, 24f)).y
    drawRect(Brush.verticalGradient(if (dusk) listOf(Color(0xFF5A4A8A), Color(0xFF8A5A7A), Color(0xFF3A5A7A)) else listOf(Color(0xFF1F78B8), Color(0xFF2E9BC8), Color(0xFF55C4D6)), hz, shore), Offset(0f, hz), Size(size.width, shore - hz))
    for (i in 0 until 40) { val y = hz + (shore - hz) * (i / 40f).let { it * it }; val x = sun.x + sin(i * 2.3f + t * 1.3f) * size.width * (.02f + .1f * i / 40f); val w = size.width * (.01f + .06f * i / 40f)
        drawLine((if (dusk) Color(0xFFFFC27A) else Color.White).copy(alpha = .35f + .3f * sin(t * 3f + i)), Offset(x - w, y), Offset(x + w, y), 1.2f * density) }
    for (i in 0 until 8) { val y = hz + (shore - hz) * (.2f + i * .1f); val off = ((t * 12f + i * 37f) % size.width); drawLine(Color.White.copy(alpha = .14f), Offset(off - size.width * .2f, y), Offset(off, y), 1.2f * density); drawLine(Color.White.copy(alpha = .12f), Offset(off + size.width * .4f, y), Offset(off + size.width * .55f, y), density) }
    // Foam where the waves run up.
    val run = (sin(t * .7f) * .5f + .5f); val foam = cam.at(V3(0f, 0f, 23f - run * 1.5f)).y
    drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = .0f), Color.White.copy(alpha = .55f), Color(0xFFE6D2A8)), shore - 4f, foam + 6f), Offset(0f, shore - 4f), Size(size.width, foam - shore + 10f))
    // Palms along the beach, swaying.
    for (i in 0 until 7) { val x = -26f + i * 9f + scatter(i, 3) * 3f; val z = 18f + scatter(i, 5) * 4f; beachVolleyPalm(cam, V3(x, 0f, z), t + i, dusk, 1f + scatter(i, 7) * .3f) }
    // The stand behind the court, full of people, and flags on it.
    val crowd = beachVolleyCrowd(dusk); val tl = cam.at(V3(-14f, 3.3f, 10.5f)); val br = cam.at(V3(14f, 0f, 10.5f))
    drawRect(if (dusk) Color(0xFF3A3448) else Color(0xFF9AA6B4), Offset(tl.x, br.y - 2f), Size(br.x - tl.x, (cam.at(V3(0f, 0f, 9.5f)).y - br.y).coerceAtLeast(2f) + 2f))
    if (br.x > tl.x && br.y > tl.y) drawImage(crowd, androidx.compose.ui.unit.IntOffset.Zero, androidx.compose.ui.unit.IntSize(crowd.width, crowd.height), androidx.compose.ui.unit.IntOffset(tl.x.toInt(), tl.y.toInt()), androidx.compose.ui.unit.IntSize((br.x - tl.x).toInt(), (br.y - tl.y).toInt()), filterQuality = FilterQuality.Low)
    for (i in 0 until 6) { val x = -12f + i * 4.8f; val p0 = cam.at(V3(x, 3.3f, 10.5f)); val p1 = cam.at(V3(x, 5.2f, 10.5f)); val s = cam.scale(V3(x, 4f, 10.5f))
        drawLine(Color(0xFFDDDDDD).lit(if (dusk) -.4f else 0f), p0, p1, s * .06f); val col = listOf(Color(0xFFFFC93C), Color(0xFF2FB5C9), Color(0xFFFF6F61))[i % 3].lit(if (dusk) -.25f else 0f)
        val wave = sin(t * 4f + i) * s * .12f; drawPath(Path().apply { moveTo(p1.x, p1.y); quadraticTo(p1.x + s * .5f, p1.y + wave, p1.x + s * 1.1f, p1.y + s * .1f + wave); lineTo(p1.x + s * 1.1f, p1.y + s * .55f + wave); quadraticTo(p1.x + s * .5f, p1.y + s * .45f + wave, p1.x, p1.y + s * .5f); close() }, col) }
    // Sand down to the front of the picture.
    drawRect(Brush.verticalGradient(if (dusk) listOf(Color(0xFFC99A78), Color(0xFFA9785E)) else listOf(Color(0xFFF2DDB2), Color(0xFFE2C28C)), foam, size.height), Offset(0f, foam), Size(size.width, size.height - foam))
    for (i in 0 until 160) { val p = cam.at(V3(scatter(i, 1) * 40f - 20f, 0f, scatter(i, 2) * 18f - 6f)); if (p.y > foam) drawCircle(Color(if (i % 3 == 0) 0x22FFFFFF else 0x18603A10), (cam.scale(V3(0f, 0f, scatter(i, 2) * 18f - 6f)) * .03f).coerceIn(.6f, 3f), p) }
    // Umbrellas at the sides.
    for ((i, x) in listOf(-11.5f, 11.8f).withIndex()) beachVolleyUmbrella(cam, V3(x, 0f, 7.5f), if (i == 0) Color(0xFFFF6F61) else Color(0xFF2FB5C9), dusk)
}

private fun DrawScope.beachVolleyPalm(cam: SportCamera, at: V3, t: Float, dusk: Boolean, k: Float) {
    if (!cam.sees(at, 1f)) return
    val s = cam.scale(at); val base = cam.at(at); val h = 6.5f * k; val sway = sin(t * .8f) * .25f
    val top = cam.at(at + V3(.9f + sway, h, 0f)); val mid = cam.at(at + V3(.15f, h * .55f, 0f))
    val trunk = if (dusk) Color(0xFF4A3426) else Color(0xFF8A6440)
    drawPath(Path().apply { moveTo(base.x, base.y); quadraticTo(mid.x, mid.y, top.x, top.y) }, trunk, style = Stroke(s * .32f, cap = StrokeCap.Round))
    for (i in 0 until 7) { val a = -BeachVolleyPi * .95f + i * BeachVolleyPi * .3f + sin(t * 1.3f + i) * .06f; val len = s * 2.6f
        val tip = top + Offset(cos(a) * len, sin(a) * len * .55f + len * .3f); val ctrl = top + Offset(cos(a) * len * .5f, sin(a) * len * .5f - len * .15f)
        drawPath(Path().apply { moveTo(top.x, top.y); quadraticTo(ctrl.x, ctrl.y, tip.x, tip.y); quadraticTo(ctrl.x + s * .3f, ctrl.y + s * .4f, top.x, top.y) }, if (dusk) Color(0xFF26402E) else Color(0xFF2E8A4A)) }
    drawCircle(if (dusk) Color(0xFF3A2A1E) else Color(0xFF6A4A2A), s * .2f, top + Offset(0f, s * .15f))
}

private fun DrawScope.beachVolleyUmbrella(cam: SportCamera, at: V3, col: Color, dusk: Boolean) {
    if (!cam.sees(at, 1f)) return
    val s = cam.scale(at); val foot = cam.at(at); val top = cam.at(at + V3(0f, 2.3f, 0f)); val c = col.lit(if (dusk) -.3f else 0f)
    drawLine(Color(0xFFEDEDED).lit(if (dusk) -.4f else 0f), foot, top, s * .06f)
    for (i in 0 until 6) { val x0 = top.x - s * 1.3f + i * s * 2.6f / 6; drawPath(Path().apply { moveTo(top.x, top.y - s * .35f); lineTo(x0, top.y + s * .2f); lineTo(x0 + s * 2.6f / 6, top.y + s * .2f); close() }, if (i % 2 == 0) c else Color.White.lit(if (dusk) -.35f else 0f)) }
    drawOval(Color.Black.copy(alpha = .15f), foot - Offset(s * 1.1f, s * .12f), Size(s * 2.2f, s * .24f))
}

private fun DrawScope.drawBeachVolleyCourt(c: BeachVolleyScene, cam: SportCamera, dusk: Boolean) {
    fun line(a: V3, b: V3) { val pa = cam.at(a); val pb = cam.at(b); val s = cam.scale(a.to(b, .5f)) * .06f; drawLine(Color.Black.copy(alpha = .12f), pa + Offset(0f, s * .5f), pb + Offset(0f, s * .5f), s); drawLine(Color(0xFF2B6FE0).lit(if (dusk) -.2f else 0f), pa, pb, s) }
    // Raked sand inside the court, a touch lighter.
    val q = listOf(V3(-8f, 0f, -4f), V3(8f, 0f, -4f), V3(8f, 0f, 4f), V3(-8f, 0f, 4f)).map { cam.at(it) }
    drawPath(Path().apply { moveTo(q[0].x, q[0].y); q.drop(1).forEach { lineTo(it.x, it.y) }; close() }, Color.White.copy(alpha = if (dusk) .05f else .10f))
    for (p in c.prints) { val o = cam.at(p); val s = cam.scale(p); drawOval(Color(0xFF8A6A40).copy(alpha = .16f), o - Offset(s * .07f, s * .02f), Size(s * .14f, s * .04f)) }
    line(V3(-8f, 0f, -4f), V3(8f, 0f, -4f)); line(V3(-8f, 0f, 4f), V3(8f, 0f, 4f)); line(V3(-8f, 0f, -4f), V3(-8f, 0f, 4f)); line(V3(8f, 0f, -4f), V3(8f, 0f, 4f))
    // Shadows of the people and the ball on the sand.
    for (m in c.rally.men) { val p = cam.at(V3(m.x, 0f, beachVolleyZ(m))); val s = cam.scale(V3(m.x, 0f, beachVolleyZ(m))) / (1f + m.y * .6f); drawOval(Color(0xFF5A3A18).copy(alpha = .22f), p - Offset(s * .5f, s * .1f), Size(s * 1f, s * .2f)) }
    val b = V3(c.rally.bx, 0f, c.ballZ); val bp = cam.at(b); val bs = cam.scale(b) * (.22f / (1f + c.rally.by * .25f)); drawOval(Color(0xFF5A3A18).copy(alpha = (.32f - c.rally.by * .03f).coerceAtLeast(.08f)), bp - Offset(bs, bs * .3f), Size(bs * 2f, bs * .6f))
}

private fun DrawScope.drawBeachVolleyNet(cam: SportCamera, dusk: Boolean) {
    val top = BeachVolley.NET; val bottom = top - 1f; val near = -4.6f; val far = 4.6f
    fun post(z: Float) { val a = cam.at(V3(0f, 0f, z)); val b = cam.at(V3(0f, top + .2f, z)); val s = cam.scale(V3(0f, 1f, z)) * .1f
        drawLine(Color(0xFF2A3A5A), a, b, s, StrokeCap.Round); drawLine(Color.White.copy(alpha = .4f), a - Offset(s * .25f, 0f), b - Offset(s * .25f, 0f), s * .25f)
        drawRoundRect(Color(0xFFFFC93C), Offset(b.x - s * .9f, cam.at(V3(0f, 1.6f, z)).y), Size(s * 1.8f, cam.at(V3(0f, .6f, z)).y - cam.at(V3(0f, 1.6f, z)).y), CornerRadius(s * .6f)) }
    post(far)
    // The mesh: cords along and across, a white band on top.
    val n = 8
    for (i in 0..n) { val z = -4f + 8f * i / n; drawLine(Color(0xFF1C1C24).copy(alpha = .36f), cam.at(V3(0f, bottom, z)), cam.at(V3(0f, top, z)), 1.1f * density) }
    for (j in 0..4) { val y = bottom + j / 4f; drawLine(Color(0xFF1C1C24).copy(alpha = .36f), cam.at(V3(0f, y, -4f)), cam.at(V3(0f, y, 4f)), 1.1f * density) }
    val ta = cam.at(V3(0f, top, near + .6f)); val tb = cam.at(V3(0f, top, far - .6f)); val s = cam.scale(V3(0f, top, 0f))
    drawLine(Color.White, ta, tb, s * .07f, StrokeCap.Round); drawLine(Color(0xFF2B6FE0), cam.at(V3(0f, bottom, -4f)), cam.at(V3(0f, bottom, 4f)), s * .04f)
    // The antennas, striped.
    for (z in listOf(-4f, 4f)) for (k in 0 until 8) { val a = cam.at(V3(0f, top - .1f + k * .12f, z)); val b2 = cam.at(V3(0f, top + .02f + k * .12f, z)); drawLine(if (k % 2 == 0) Color(0xFFE0262E) else Color.White, a, b2, s * .03f) }
    post(near)
}

private fun DrawScope.drawBeachVolleyBallIn(c: BeachVolleyScene, cam: SportCamera) {
    val r = c.rally; val p = V3(r.bx, r.by, c.ballZ); if (!cam.sees(p, .5f)) return
    for ((i, q) in c.trail.withIndex()) { val k = i / c.trail.size.toFloat(); drawCircle(Color.White.copy(alpha = .35f * k), cam.scale(q) * BeachVolley.R * 1.5f * k, cam.at(q)) }
    val o = cam.at(p); c.ballPx[0] = o; drawBeachVolleyBall(o, max(if (r.tossed) 6.dp.toPx() else 4.dp.toPx(), cam.scale(p) * BeachVolley.R * 1.7f), c.ballTurn)
}

/** A beach ball of curved panels in yellow, blue and white, lit from the upper left. */
internal fun DrawScope.drawBeachVolleyBall(c: Offset, r: Float, turn: Float) {
    if (r < .5f) return
    drawCircle(Color(0xFF173259), r * 1.15f, c)
    drawCircle(Color(0xFFFFFFFF), r, c)
    clipPath(Path().apply { addOval(Rect(c, r)) }) {
        rotate(turn * 57.3f, c) {
            for ((i, col) in listOf(Color(0xFFFFC93C), Color(0xFF2B6FE0), Color(0xFFFFC93C)).withIndex()) {
                val a = i * 120f; rotate(a, c) { drawPath(Path().apply { moveTo(c.x - r, c.y - r * .1f); cubicTo(c.x - r * .3f, c.y - r * .7f, c.x + r * .3f, c.y - r * .7f, c.x + r, c.y - r * .1f); lineTo(c.x + r, c.y + r * .25f); cubicTo(c.x + r * .3f, c.y - r * .3f, c.x - r * .3f, c.y - r * .3f, c.x - r, c.y + r * .25f); close() }, col) }
            }
        }
    }
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White.copy(alpha = .5f), Color.Transparent, Color.Black.copy(alpha = .28f)), c - Offset(r * .35f, r * .4f), r * 1.6f), r, c)
    drawCircle(Color(0xFF1C2A4A).copy(alpha = .35f), r, c, style = Stroke(r * .06f))
}

// ==================== HOW TO PLAY AND COVER ====================

private fun DrawScope.beachVolleyMoment(t: Float, ink: TextMeasurer, script: (BeachVolleyRally, Float) -> Unit) {
    val r = BeachVolleyRally(0, 0, 4, floatArrayOf(.9f, .9f), booleanArrayOf(false, false)); val c = BeachVolleyScene(r); var k = 0f
    c.man.jump(V3(0f, 3.6f, -14f), V3(0f, 2.1f, 0f), 1f)
    while (k < t) { script(r, k); r.step(BeachVolley.DT); for (i in 0..3) c.shown[i] = c.shown[i].mix(beachVolleyPose(r.men[i], r, k), .15f); val gz = r.receiver?.let { beachVolleyZ(it) } ?: 0f; c.ballZ += (gz - c.ballZ) * .02f; k += BeachVolley.DT }
    c.clock = t; c.camT = t; drawBeachVolleyScene(c, ink, false)
}

internal val BeachVolleyGuide = listOf(
    GuidePage("Tap as it drops", "Your players run to the ball. Tap as it drops to them to pass it, then to set it.", 3.6f) { t, ink ->
        beachVolleyMoment(t + 1.2f, ink) { _, _ -> }
        drawFinger(Offset(size.width * .55f, size.height * .75f), size.height * .1f, 1f, (t % 1.2f) in .4f..0.6f)
    },
    GuidePage("Jump and spike", "On the third touch tap to jump, then tap at the top to spike. Swipe for a soft shot.", 3.8f) { t, ink ->
        beachVolleyMoment(t + 3.2f, ink) { _, _ -> }
        drawFinger(Offset(size.width * .55f, size.height * .75f), size.height * .1f, 1f, (t % 1f) in .3f..0.45f)
    },
    GuidePage("Block at the net", "Tap while they jump to attack, and your player at the net goes up to block.", 3.4f) { t, ink ->
        beachVolleyMoment(t + 5f, ink) { _, _ -> }
    },
    GuidePage("Two players", "First to 15, by two clear. Choose Two players: Blue taps the left half, Coral the right.", 3.0f) { t, ink ->
        beachVolleyMoment(t + 2f, ink) { _, _ -> }
        drawLine(Color.White.copy(alpha = .6f), Offset(size.width / 2, size.height * .1f), Offset(size.width / 2, size.height * .95f), 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f)))
    }
)

internal fun DrawScope.drawBeachVolleyCover() {
    val h = min(size.width, size.height) * .9f; val c = center
    clipPath(Path().apply { addOval(Rect(c, h * .5f)) }) {
        drawRect(Brush.verticalGradient(listOf(Color(0xFF3F8FE0), Color(0xFFBFE6FA)), c.y - h * .5f, c.y + h * .05f), Offset(c.x - h * .5f, c.y - h * .5f), Size(h, h * .55f))
        drawRect(Brush.verticalGradient(listOf(Color(0xFF1F78B8), Color(0xFF55C4D6)), c.y + h * .05f, c.y + h * .17f), Offset(c.x - h * .5f, c.y + h * .05f), Size(h, h * .12f))
        drawRect(Brush.verticalGradient(listOf(Color(0xFFF2DDB2), Color(0xFFE2C28C)), c.y + h * .17f, c.y + h * .5f), Offset(c.x - h * .5f, c.y + h * .17f), Size(h, h * .33f))
        drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White, Color(0xFFFFF3C2).copy(alpha = 0f)), c + Offset(h * .28f, -h * .28f), h * .18f), h * .18f, c + Offset(h * .28f, -h * .28f))
        // The net and a player rising to spike.
        for (i in 0..6) drawLine(Color(0xFF1C1C24).copy(alpha = .6f), c + Offset(-h * .02f + i * h * .006f, -h * .06f + i * h * .02f), c + Offset(-h * .02f + i * h * .006f, h * .06f + i * h * .02f), 1.5f)
        drawLine(Color.White, c + Offset(-h * .03f, -h * .07f), c + Offset(h * .02f, h * .07f), h * .02f)
        drawLine(Color(0xFF2A3A5A), c + Offset(-h * .04f, -h * .1f), c + Offset(-h * .04f, h * .3f), h * .018f)
        val cam = SportCamera().apply { zoom = 1.0f; mid = .5f; fit(Size(h, h)); look(V3(0f, 1.8f, -5.2f), V3(-.4f, 1.9f, 0f)) }
        translate(c.x - h / 2, c.y - h / 2) {
            drawFigure(cam, V3(-1.3f, .7f, 0f), BeachVolleyPi / 2, BeachVolleyPoses.jump, BeachVolleyKits[0])
            drawBeachVolleyBall(cam.at(V3(-.85f, 3.35f, 0f)), cam.scale(V3(-.85f, 3.35f, 0f)) * .14f, .4f)
        }
    }
    drawCircle(Color.White.copy(alpha = .85f), h * .5f, c, style = Stroke(h * .022f))
}
