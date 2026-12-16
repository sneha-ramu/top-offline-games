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
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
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
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private const val TugPi = PI.toFloat()
private val TugBlue = Color(0xFF2F6FE0)
private val TugRed = Color(0xFFE0533A)
private enum class TugStage { READY, COUNT, PULL, DONE }
private val TugBlueKits = listOf(Color(0xFFEDBE98), Color(0xFF9A6440), Color(0xFFC98B5E)).mapIndexed { i, skin -> Kit(TugBlue.lit(i * .06f), trousers = Color(0xFF26324A), trim = Color.White, skin = skin, hair = listOf(Color(0xFF6B3F1E), Color(0xFF1A1414), Color(0xFFE0B860))[i], hat = if (i == 1) Hat.CAP else Hat.NONE, hatColour = Color.White, shorts = true, socks = Color.White, shoes = Color(0xFF2B2E36), number = i + 1) }
private val TugRedKits = listOf(Color(0xFFC98B5E), Color(0xFFEDBE98), Color(0xFF7A4B32)).mapIndexed { i, skin -> Kit(TugRed.lit(i * .06f), trousers = Color(0xFF3A2A22), trim = Color(0xFFFFE27A), skin = skin, hair = listOf(Color(0xFF1A1414), Color(0xFFB0522A), Color(0xFF1A1414))[i], hat = if (i == 2) Hat.SUNHAT else Hat.NONE, hatColour = Color(0xFFF4E3B5), shorts = true, socks = Color(0xFFFFE27A), shoes = Color(0xFF2B2E36), number = i + 1) }

/** Where the field and the pull buttons lie. */
private class TugLayout(size: Size, val two: Boolean, density: Float) {
    val wide = size.width > size.height * 1.05f
    val pads = ArrayList<Rect>(); val field: Rect
    init {
        val gap = 8f * density
        if (!wide) { val ph = min(112f * density, size.height * .2f); pads += Rect(0f, size.height - ph, size.width, size.height); if (two) pads += Rect(0f, 0f, size.width, ph); field = Rect(0f, if (two) ph + gap else 0f, size.width, size.height - ph - gap) }
        else { val pw = min(170f * density, size.width * .22f); pads += Rect(0f, 0f, pw, size.height); if (two) pads += Rect(size.width - pw, 0f, size.width, size.height); field = Rect(pw + gap, 0f, if (two) size.width - pw - gap else size.width, size.height) }
    }
    val turned get() = two && !wide
}

private class TugScene {
    var pull = TugPull(); val cam = SportCamera(); var clock = 0f; var since = 0f; val motes = Motes(260)
    var shout = ""; var shoutAt = -9f; var shoutColour = Color.White; val pops = arrayOf(-9f, -9f); val beatPops = arrayOf(-9f, -9f); var beatAt = -9f
    var count = 0; var pressed = BooleanArray(2)
}

@Composable
internal fun TugGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { TugMeadow(game, state, store, endless) }
}

@Composable
private fun TugMeadow(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<DuoSave<TugState>>(store, game.id, session) { d -> d.solo == null || d.solo.endless == endless && (endless || d.solo.level == level) }
    var solo by remember(session) { mutableStateOf(saved?.solo ?: TugState(level, endless, seed = Random.nextInt(1, 1_000_000))) }
    var duo by remember(session) { mutableStateOf(saved?.duo ?: TugState(1, true, true, seed = Random.nextInt(1, 1_000_000))) }
    var two by remember(session) { mutableStateOf(saved?.two ?: false) }; var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { DuoSave(solo, duo, two) }
    val header = BotSkillLevel.fromId(state.config.botSkillId).ordinal
    key(two) {
        TugField(game, store, if (two) duo else solo, { if (two) duo = it else solo = it }, header, two, endless, finished, state.dailyModeActive, onTwo = { if (it != two) { store.playTap(); two = it } }) { s ->
            if (two || endless) { val n = Tug.next(s); if (!two) store.updateVaultBestScore(game, n.won * 100); if (two) duo = n else solo = n }
            else { finished = true; if (s.winner == 0) store.recordVaultWin(game, 120 + level * 12 - s.theirs * 40, "Pulled them in!", Tug.stars(s)) else store.recordVaultLoss(game, "Into the mud", "Tap in time with the drum: a beat tap pulls more than two quick ones") }
        }
    }
}

@Composable
private fun TugField(game: VaultGame, store: TopGamesStore, now: TugState, set: (TugState) -> Unit, header: Int, two: Boolean, endless: Boolean, finished: Boolean, daily: Boolean, onTwo: (Boolean) -> Unit, onEnd: (TugState) -> Unit) {
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer()
    val scene = remember { TugScene() }; val clock = remember { SportClock(Tug.DT) }
    var stage by remember { mutableStateOf(TugStage.READY) }; var cheer by remember { mutableStateOf<String?>(null) }
    val latest by rememberUpdatedState(now)
    val strength = (now.level + if (endless) now.won else 0) + (header - 1) * 2
    val bot = remember(strength, now.round) { TugBot(1, Tug.botRate(strength.coerceAtLeast(1)), Tug.botRhythm(strength.coerceAtLeast(1)), Random.nextInt()) }
    LaunchedEffect(Unit) { if (now.winner >= 0) { delay(300); onEnd(now) } }
    fun name(who: Int) = if (two) (if (who == 0) "Blue" else "Red") else if (who == 0) "You" else "The computer"

    fun newRound() { scene.pull = TugPull(now.seed + now.round); scene.pull.time = -3f; scene.since = 0f; scene.count = 3; stage = TugStage.COUNT; scene.motes.clear(); scene.shout = "3"; scene.shoutAt = scene.clock; scene.shoutColour = Color.White; store.playClip("tug_drum.wav", 0, .6f) }

    fun roundOver(by: Int) {
        val s = Tug.point(latest, if (by == 2) -1 else by); set(s); stage = TugStage.DONE; scene.since = 0f
        scene.shout = when { by == 2 -> "Dead even"; two -> "${name(by)} wins the round"; by == 0 -> "Pulled them in!"; else -> "Into the mud!" }; scene.shoutAt = scene.clock
        scene.shoutColour = if (by == 0) TugBlue.lit(.45f) else if (by == 1) TugRed.lit(.35f) else Color.White
        if (by < 2) { store.playClip("tug_splash.wav", 0, .7f); store.playClip(if (by == 0 || two) "crowd_cheer.wav" else "crowd_ooh.wav", gain = .5f); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            val x = if (by == 0) scene.pull.at + 1.25f else scene.pull.at - 1.25f; val r = scene.motes.rng
            repeat(34) { scene.motes.add(x, .2f, (r.nextFloat() - .5f) * 3f, 2f + r.nextFloat() * 3.5f, .05f + r.nextFloat() * .06f, .9f + r.nextFloat() * .4f, Color(0xFF5A3B22).lit(r.nextFloat() * .2f), pull = -9.8f, kind = 2) } }
        scope.launch {
            delay(2200)
            if (s.winner >= 0) { if (s.winner == 0 || two) store.playEffect(FoleyEffect.SUGAR_WIN)
                if (two || endless) { cheer = if (two) "${name(s.winner)} wins!" else if (s.winner == 0) "You win the match!" else "The computer wins"; delay(1700); cheer = null }
                onEnd(s); if (!two && !endless) return@launch; delay(40) }
            newRound()
        }
    }

    fun heave(team: Int) {
        if (stage != TugStage.PULL) return
        val p = scene.pull; val on = p.tap(team)
        scene.pops[team] = scene.clock; if (on) { scene.beatPops[team] = scene.clock; if (team == 0 || two) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
        store.playClip("tug_creak.wav", if (on) 2 else Random.nextInt(-2, 1), if (on) .45f else .25f)
        val x = if (team == 0) p.at - 1.25f - 1.8f else p.at + 1.25f + 1.8f; val r = scene.motes.rng
        repeat(if (on) 4 else 2) { scene.motes.add(x + (r.nextFloat() - .5f) * 2f, .05f, (if (team == 0) -1f else 1f) * r.nextFloat() * .6f, .4f + r.nextFloat() * .6f, .04f, .5f, Color(0xFF6B8E3A), pull = -3f, kind = 1) }
    }

    SportLoop(clock, stage != TugStage.READY && !finished) { dt ->
        val c = scene; val p = c.pull; c.clock += dt; c.since += dt; c.motes.step(dt)
        if (stage == TugStage.COUNT) {
            p.time += dt; val n = (-p.time).toInt() + 1
            if (p.time >= 0f) { stage = TugStage.PULL; c.shout = "Pull!"; c.shoutAt = c.clock; c.shoutColour = Color(0xFFFFE27A); store.playClip("ref_whistle.wav", 0, .55f) }
            else if (n != c.count) { c.count = n; c.shout = "$n"; c.shoutAt = c.clock; store.playClip("tug_drum.wav", 0, .6f) }
            return@SportLoop
        }
        if (stage == TugStage.PULL && !two) bot.drive(p) { e, _ -> if (e == TugEvent.BEAT_HEAVE) c.beatPops[1] = c.clock; c.pops[1] = c.clock }
        p.step(dt) { e, who ->
            when (e) {
                TugEvent.BEAT -> { c.beatAt = c.clock; if (stage == TugStage.PULL) store.playClip("tug_drum.wav", 0, .32f) }
                TugEvent.WIN -> roundOver(who)
                else -> {}
            }
        }
    }

    SportTable(
        top = { m, _ ->
            DuoCard(m, if (two) "Two players  ·  Best of 3 pulls" else if (endless) "Endless  ·  Best of 3 pulls" else "Level ${now.level}  ·  Best of 3 pulls",
                Side(if (two) "Blue" else "You", "${now.mine}", stage == TugStage.DONE && scene.pull.winner == 0, TugBlue) { if (two || endless) TugWins(now.won) }, Side(if (two) "Red" else "Computer", "${now.theirs}", stage == TugStage.DONE && scene.pull.winner == 1, TugRed) { if (two || endless) TugWins(now.lost) })
        },
        tools = { m, wide -> DuoTools(m, wide, two, { if (stage != TugStage.DONE) onTwo(it) }, if (daily || two) null else { mm -> EndlessTool(mm, store, game.id, endless, !finished && stage != TugStage.DONE) }) }, slim = .56f, broad = 1.8f
    ) { _ ->
        Box(Modifier.fillMaxSize()) {
            Canvas(Modifier.fillMaxSize().semantics { contentDescription = "Tug of war. Pulls ${now.mine} to ${now.theirs}. Tap Pull in time with the drum" }
                .arcadeKeys { key, down ->
                    val team = if (two) (if (key == Key.A || key == Key.S) 0 else if (key == Key.K || key == Key.L) 1 else -1) else if (key in setOf(Key.Spacebar, Key.Enter, Key.A, Key.S, Key.DirectionUp)) 0 else -1
                    if (team < 0) return@arcadeKeys false
                    if (down) { if (stage == TugStage.READY && !finished && latest.winner < 0) newRound() else heave(team) }
                    true
                }
                .pointerInput(two) {
                    awaitPointerEventScope {
                        while (true) {
                            val e = awaitPointerEvent(); val lay = TugLayout(Size(size.width.toFloat(), size.height.toFloat()), two, density)
                            for (ch in e.changes) {
                                if (ch.pressed && !ch.previousPressed) {
                                    var team = -1; for (who in 0 until lay.pads.size) if (lay.pads[who].contains(ch.position)) team = who
                                    if (team < 0 && !two) team = 0
                                    if (team >= 0) { if (stage == TugStage.READY && !finished && latest.winner < 0) { newRound(); store.playTap() } else heave(team); scene.pressed[team] = true }
                                }
                                if (!ch.pressed) scene.pressed.fill(false)
                                ch.consume()
                            }
                        }
                    }
                }) {
                clock.frame; val lay = TugLayout(size, two, density)
                clipRect(lay.field.left, lay.field.top, lay.field.right, lay.field.bottom) { drawTugField(lay, scene, ink, two) }
                for (who in 0 until lay.pads.size) drawTugPad(lay, who, scene, ink)
            }
            Cheer(cheer)
            if (stage == TugStage.READY && !finished && cheer == null) NotePill(if (now.round == 0 && now.won + now.lost == 0) "Touch to pick up the rope" else "Touch to go on", BiasAlignment(0f, .25f))
        }
    }
}

@Composable
private fun TugWins(n: Int) = Canvas(Modifier.fillMaxWidth().height(8.dp)) { val r = size.height / 2; for (i in 0 until min(n, 10)) drawCircle(Color(0xFFE9A91E), r * .9f, Offset(r + i * r * 2.6f, r)); if (n == 0) drawCircle(Look.InkSoft.copy(alpha = .25f), r * .7f, Offset(r, r)) }

// ==================== DRAWING ====================

private fun tugMudShape() = List(41) { val a = it * 2 * TugPi / 40; val wob = 1f + .08f * sin(a * 3f) + .05f * cos(a * 5f); V3(cos(a) * 1.15f * wob, 0f, sin(a) * 1.5f * wob) }
private val TugMud = tugMudShape()
private val TugGrass = listOf(V3(-60f, 0f, -11f), V3(60f, 0f, -11f), V3(60f, 0f, 80f), V3(-60f, 0f, 80f))
private val tugPath = Path()

private fun DrawScope.drawTugField(lay: TugLayout, c: TugScene, ink: TextMeasurer, two: Boolean) {
    val f = lay.field; val dark = Look.dark; val cam = c.cam; val p = c.pull
    // An upright screen looks down on the field from higher up, so the grass fills the tall space and the teams stay large.
    val upright = f.height > f.width * 1.1f
    cam.zoom = if (upright) (f.width / f.height * .95f).coerceIn(.55f, 1f) else (f.width / f.height * 1.05f).coerceIn(.62f, 1.55f); cam.mid = if (upright) .44f else .42f; cam.fit(f.size)
    if (upright) cam.look(V3(0f, 3.3f, -10f), V3(0f, .55f, 0f)) else cam.look(V3(0f, 2.2f, -12.5f), V3(0f, .9f, 0f))
    translate(f.left, f.top) {
        val hz = cam.horizon.coerceIn(0f, f.height)
        // Sky with a soft sun, or a dusk with strings of lights.
        drawRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF14183A), Color(0xFF3D2A5C), Color(0xFFC86A55)) else listOf(Color(0xFF6CB8F0), Color(0xFFB8E0F7), Color(0xFFFFF1D0)), 0f, hz), Offset.Zero, Size(f.width, hz + 2f))
        if (!dark) drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFF7D6), Color(0x00FFF7D6)), Offset(f.width * .8f, hz * .3f), f.width * .25f), f.width * .25f, Offset(f.width * .8f, hz * .3f))
        // Far hills and a row of trees.
        val hill = Path().apply { moveTo(0f, hz); for (i in 0..24) { val x = f.width * i / 24f; lineTo(x, hz - f.height * (.05f + .03f * sin(i * .7f) + .02f * sin(i * 1.9f))) }; lineTo(f.width, hz); close() }
        drawPath(hill, if (dark) Color(0xFF2A2F4A) else Color(0xFF8DBF7A))
        for (i in 0 until 14) { val x = f.width * (i + .5f) / 14f + sin(i * 2.3f) * f.width * .02f; val hgt = f.height * (.07f + .03f * scatter(i, 4)); val col = (if (dark) Color(0xFF1F3A2E) else Color(0xFF3F7A3A)).lit(scatter(i, 9) * .12f)
            drawLine(Color(0xFF5A4230), Offset(x, hz), Offset(x, hz - hgt * .4f), f.width * .006f); drawCircle(col, hgt * .42f, Offset(x, hz - hgt * .62f)); drawCircle(col.lit(.08f), hgt * .3f, Offset(x - hgt * .15f, hz - hgt * .78f)) }
        // Grass, mown in stripes.
        cam.ground(TugGrass, tugPath)?.let { drawPath(it, Brush.verticalGradient(if (dark) listOf(Color(0xFF24452E), Color(0xFF2F5A37)) else listOf(Color(0xFF5DA548), Color(0xFF4C9A3B)), hz, f.height)) }
        for (k in -12..12 step 2) cam.ground(listOf(V3(k * 1.5f, 0f, -6f), V3(k * 1.5f + 1.5f, 0f, -6f), V3(k * 1.5f + 1.5f, 0f, 40f), V3(k * 1.5f, 0f, 40f)), tugPath)?.let { drawPath(it, Color.White.copy(alpha = .05f)) }
        // Bunting on two poles behind.
        val pa = V3(-7f, 0f, 6f); val pb = V3(7f, 0f, 6f); cam.line(this, pa, pa.copy(y = 4f), .08f, Color(0xFFEEE6D8)); cam.line(this, pb, pb.copy(y = 4f), .08f, Color(0xFFEEE6D8))
        for (i in 0 until 18) { val k0 = i / 18f; val k1 = (i + .8f) / 18f; fun along(k: Float) = V3(-7f + 14f * k, 4f - 1.1f * sin(k * TugPi), 6f)
            val a = cam.at(along(k0)); val b = cam.at(along(k1)); val tip = cam.at(along((k0 + k1) / 2).let { it.copy(y = it.y - .45f) })
            val col = listOf(TugRed, Color(0xFFFFD23F), TugBlue, Color(0xFF3FBF7F))[i % 4]; drawPath(Path().apply { moveTo(a.x, a.y); lineTo(b.x, b.y); lineTo(tip.x, tip.y); close() }, col)
            if (dark) drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xCCFFE7A8), Color.Transparent), a, cam.scale(along(k0)) * .35f), cam.scale(along(k0)) * .35f, a) }
        // The mud pit, glossy and bubbling.
        cam.ground(TugMud.map { it.copy(x = it.x * 1.12f, z = it.z * 1.1f) }, tugPath)?.let { drawPath(it, Color(0xFF6B4A2C)) }
        cam.ground(TugMud, tugPath)?.let { drawPath(it, com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF5A3A20), Color(0xFF3E2714)), cam.at(V3(0f, 0f, 0f)), cam.scale(V3(0f, 0f, 0f)) * 1.4f)) }
        for (i in 0 until 6) { val a = i * 1.3f + c.clock * .2f; val pos = V3(cos(a) * .6f * scatter(i, 2), 0f, sin(a) * .8f * scatter(i, 5)); val o = cam.at(pos); val s = cam.scale(pos)
            drawOval(Color.White.copy(alpha = .10f), o - Offset(s * .25f, s * .04f), Size(s * .5f, s * .08f)); val b = (c.clock * .7f + i * .37f) % 1f; if (b < .4f) drawCircle(Color(0xFF7A5634), s * .05f * (b / .4f), o + Offset(s * .3f, 0f), style = Stroke(s * .012f)) }
        // The lines each team must pull the ribbon over.
        for ((sx, col) in listOf(-1f to TugBlue, 1f to TugRed)) { val x = sx * Tug.LINE; cam.line(this, V3(x, .01f, -1.8f), V3(x, .01f, 1.8f), .07f, Color.White.copy(alpha = .9f)); val fl = V3(x, 0f, 1.9f); cam.line(this, fl, fl.copy(y = 1.2f), .04f, Color(0xFFEEE6D8))
            val t0 = cam.at(fl.copy(y = 1.2f)); val t1 = cam.at(fl.copy(y = .9f)); val s = cam.scale(fl) * .4f; val wv = sin(c.clock * 4f + sx) * s * .1f; drawPath(Path().apply { moveTo(t0.x, t0.y); lineTo(t0.x - sx * s + wv, t0.y + s * .2f); lineTo(t1.x - sx * s * .9f + wv, t1.y + s * .1f); lineTo(t1.x, t1.y); close() }, col) }
        // People and rope, far to near.
        val done = p.winner in 0..1; val since = if (done) p.time - p.endAt else 0f
        val people = ArrayList<Pair<Float, () -> Unit>>()
        for (team in 0..1) for (i in 0 until 3) {
            val dir = if (team == 0) -1f else 1f; val loser = done && p.winner != team
            val slip = if (loser && i == 0) glide(since, 0f, .5f) * .8f else 0f
            var x = p.at + dir * (1.25f + i * .95f) - dir * slip; val z = if (i % 2 == 0) -.12f else .12f
            val heave = (1f - glide(c.clock - c.pops[team], 0f, .3f)) * (if (tugStage(c) == 2) 1f else 0f); val e = p.effort[team]
            val pose = when {
                done && !loser -> if (since < .5f) tugPull(.5f, 1f, c.clock + i) else Moves.cheer(c.clock + i * .3f, i.toFloat())
                loser && i == 0 -> tugFall(glide(since, .05f, .45f))
                loser -> tugPull(0f, .3f, c.clock + i).mix(Moves.sad, glide(since, .3f, .8f))
                else -> tugPull(heave, e, c.clock * 2f + i)
            }
            if (loser && i == 0) x -= dir * .3f * glide(since, .05f, .45f)
            val kit = (if (team == 0) TugBlueKits else TugRedKits)[i]; val at = V3(x, 0f, z)
            people += cam.far(at) to { drawFigure(cam, at, if (team == 0) TugPi / 2 else -TugPi / 2, pose, kit, ink = ink, dim = if (loser && i == 0) .25f * glide(since, .2f, .6f) else 0f) }
        }
        // The rope: a sag, a twist pattern, and the red ribbon in its middle.
        val ends = if (done) 3.4f else 4.2f
        val ropeAt = { k: Float -> val x = p.at - ends + 2 * ends * k; V3(x, .98f - .08f * sin(k * TugPi) + if (done) -.25f * sin(k * TugPi) else 0f, 0f) }
        people += cam.far(V3(p.at, 1f, 0f)) - .01f to {
            for (i in 0 until 40) { val a = cam.at(ropeAt(i / 40f)); val b = cam.at(ropeAt((i + 1) / 40f)); val w = cam.scale(ropeAt(i / 40f)) * .05f
                drawLine(Color(0xFF9C7A45), a, b, w * 1.15f, StrokeCap.Round); drawLine(Color(0xFFD9B97A), a, b, w * .8f, StrokeCap.Round)
                if (i % 2 == 0) drawLine(Color(0xFF8A6A38), a + Offset(-w * .3f, -w * .35f), a + Offset(w * .3f, w * .35f), w * .25f) }
            val m = cam.at(ropeAt(.5f)); val s = cam.scale(ropeAt(.5f)); val wv = sin(c.clock * 7f) * s * .04f
            drawPath(Path().apply { moveTo(m.x - s * .06f, m.y); lineTo(m.x + s * .06f, m.y); lineTo(m.x + s * .09f + wv, m.y + s * .38f); lineTo(m.x + wv * .5f, m.y + s * .3f); lineTo(m.x - s * .09f + wv, m.y + s * .38f); close() }, Color(0xFFE0302A))
            drawCircle(Color(0xFFFFE27A), s * .05f, m)
        }
        for ((_, d) in people.sortedByDescending { it.first }) d()
        c.motes.each { m -> val o = cam.at(V3(m.x, m.y, if (m.kind == 2) -.4f else .3f)); val s = cam.scale(V3(m.x, m.y, 0f)); drawCircle(m.color.copy(alpha = 1f - m.k * m.k), m.r * s, o) }
        // On a tall screen, friends watching from the near side, bobbing when their team heaves.
        if (upright) { val n = 9; val hr = f.width / n * .3f
            for (i in 0 until n) { val x = f.width * (i + .5f) / n + (scatter(i, 21) - .5f) * hr; val team = if (i < n / 2) 0 else 1; val bob = (1f - glide(c.clock - c.pops[team], 0f, .35f)) * hr * .35f
                val y = f.height - hr * .9f + scatter(i, 5) * hr * .5f - bob; val shirt = (if (team == 0) TugBlue else TugRed).lit(scatter(i, 8) * .3f - .1f)
                drawRoundRect(shirt, Offset(x - hr * 1.1f, y + hr * .7f), Size(hr * 2.2f, hr * 2.4f), CornerRadius(hr * .8f))
                drawCircle(listOf(Color(0xFFF0C8A0), Color(0xFFC68E62), Color(0xFF8D5A3B), Color(0xFFE6B48C))[i % 4], hr * .78f, Offset(x, y))
                drawArc(listOf(Color(0xFF3A2416), Color(0xFF15110F), Color(0xFFB5672E), Color(0xFF6B4A2A))[(i + 1) % 4], 180f, 180f, true, Offset(x - hr * .8f, y - hr * .82f), Size(hr * 1.6f, hr * 1.3f))
                if (bob > hr * .1f && i % 2 == 0) { drawLine(shirt, Offset(x - hr, y + hr), Offset(x - hr * 1.4f, y - hr * .6f), hr * .4f, StrokeCap.Round); drawLine(shirt, Offset(x + hr, y + hr), Offset(x + hr * 1.4f, y - hr * .6f), hr * .4f, StrokeCap.Round) } } }
        // How the rope stands: a little bar with both lines.
        val bw = min(f.width * .7f, 300.dp.toPx()); val bx = (f.width - bw) / 2; val by = 12.dp.toPx(); val bh = 10.dp.toPx()
        drawRoundRect(Color(0xFF0D1530).copy(alpha = .55f), Offset(bx - 8.dp.toPx(), by - 6.dp.toPx()), Size(bw + 16.dp.toPx(), bh + 12.dp.toPx()), CornerRadius(12.dp.toPx()))
        drawRoundRect(TugBlue, Offset(bx, by), Size(bw / 2, bh), CornerRadius(bh / 2)); drawRoundRect(TugRed, Offset(bx + bw / 2, by), Size(bw / 2, bh), CornerRadius(bh / 2))
        val k = (p.at / Tug.LINE).coerceIn(-1f, 1f); val mx = bx + bw / 2 + k * bw / 2; drawCircle(Color.White, bh * .95f, Offset(mx, by + bh / 2)); drawCircle(Color(0xFFE0302A), bh * .55f, Offset(mx, by + bh / 2))
        if (tugStage(c) == 2) { val left = (Tug.ROUND - p.time).coerceAtLeast(0f); boardWords(ink, "${left.toInt() + 1}", Offset(f.width / 2, by + bh + 16.dp.toPx()), 14f, Color.White, shadow = true) }
        for (team in 0..1) { val t = c.clock - c.beatPops[team]; if (t in 0f..0.7f) { val hd = cam.at(V3(p.at + (if (team == 0) -2.2f else 2.2f), 2.3f + t * .6f, 0f)); val col = if (team == 0) Color(0xFFE3EDFF) else Color(0xFFFFE6E0); boardWords(ink, "Heave!", hd, 18f, col, shadow = true, alpha = 1f - glide(t, .4f, .7f)) } }
        drawShout(ink, c.shout, c.clock - c.shoutAt, Offset(f.width / 2, f.height * .3f), min(f.width * .13f, f.height * .1f), c.shoutColour, if (c.shout.length <= 1) .9f else 1.8f)
        if (lay.turned) rotate(180f, Offset(f.width / 2, f.height / 2)) { drawShout(ink, c.shout, c.clock - c.shoutAt, Offset(f.width / 2, f.height * .3f), min(f.width * .1f, f.height * .08f), c.shoutColour, if (c.shout.length <= 1) .9f else 1.8f) }
    }
}

/** 0 ready, 1 counting, 2 pulling, 3 done; read from the rope's clock. */
private fun tugStage(c: TugScene) = if (c.pull.winner >= 0) 3 else if (c.pull.time < 0f) 1 else 2

/** Leaning back on the rope; [heave] is the snap of a tap, [effort] how hard the team is pulling just now. */
private fun tugPull(heave: Float, effort: Float, t: Float): Pose {
    val e = effort.coerceIn(0f, 1.2f); val back = .20f + .10f * e + .12f * heave; val low = .78f - .06f * e - .05f * heave
    val wob = .01f * sin(t * 3f)
    return Pose(hip = V3(0f, low, -.10f - back * .4f), lean = V3(0f, .46f - back * .2f, -back + wob), lh = V3(-.06f, .98f, .28f - back * .3f), rh = V3(.06f, .98f, .46f - back * .3f),
        lf = V3(-.14f, .07f, .32f), rf = V3(.14f, .07f, -.26f - .05f * e), nod = -.15f - .1f * heave, turn = .1f)
}
/** The front puller of the losing side tips forward into the mud. */
private fun tugFall(k: Float) = Pose(hip = V3(0f, .80f - .55f * k, .2f + .3f * k), lean = V3(0f, .48f - .30f * k, .10f + .38f * k), lh = V3(-.25f, .9f - .75f * k, .45f + .25f * k), rh = V3(.25f, .9f - .75f * k, .45f + .25f * k), lf = V3(-.14f, .07f + .1f * k, 0f), rf = V3(.14f, .07f + .25f * k, -.3f * k), nod = .3f * k)

/** A team's Pull button, with a lamp that beats in time with the drum. */
private fun DrawScope.drawTugPad(lay: TugLayout, who: Int, c: TugScene, ink: TextMeasurer) {
    val r = lay.pads[who]; val col = if (who == 0) TugBlue else TugRed; val flip = who == 1 && lay.turned
    val m = 8.dp.toPx(); val b = Rect(r.left + m, r.top + m, r.right - m, r.bottom - m); val rad = CornerRadius(26.dp.toPx())
    val beat = 1f - glide(c.clock - c.beatAt, 0f, .3f); val hit = 1f - glide(c.clock - c.pops[who], 0f, .15f); val sink = hit * 3.dp.toPx()
    drawRoundRect(Color.Black.copy(alpha = .25f), b.topLeft + Offset(0f, 5.dp.toPx()), b.size, rad)
    drawRoundRect(Brush.verticalGradient(listOf(col.lit(.28f), col.lit(-.22f)), b.top, b.bottom), b.topLeft + Offset(0f, sink), b.size, rad)
    drawRoundRect(Color.White.copy(alpha = .4f), b.topLeft + Offset(0f, sink), b.size, rad, style = Stroke(1.5.dp.toPx()))
    // Rope texture across the button.
    val y = b.center.y + sink; for (i in 0 until 26) { val x = b.left + b.width * (i + .5f) / 26f; drawLine(Color.White.copy(alpha = .12f), Offset(x - 5.dp.toPx(), y - 6.dp.toPx()), Offset(x + 5.dp.toPx(), y + 6.dp.toPx()), 3.dp.toPx()) }
    val lamp = Offset(if (flip) b.right - 34.dp.toPx() else b.left + 34.dp.toPx(), y)
    drawCircle(Color.Black.copy(alpha = .3f), 16.dp.toPx(), lamp); drawCircle(Color(0xFFFFE27A).copy(alpha = .25f + .75f * beat), 12.dp.toPx() * (1f + .25f * beat), lamp)
    rotate(if (flip) 180f else 0f, Offset(b.center.x, y)) { boardWords(ink, "Pull!", Offset(b.center.x, y - 6.dp.toPx()), 22f, Color.White, shadow = true); boardWords(ink, "tap with the drum", Offset(b.center.x, y + 16.dp.toPx()), 12f, Color.White.copy(alpha = .8f)) }
}

// ==================== HOW TO PLAY AND COVER ====================

private fun DrawScope.tugMoment(t: Float, ink: TextMeasurer, two: Boolean, act: (TugScene, Float) -> Unit) {
    val c = TugScene(); c.pull.time = 0f; var k = 0f
    while (k < t) { act(c, k); c.pull.step(Tug.DT) { e, _ -> if (e == TugEvent.BEAT) c.beatAt = k }; c.motes.step(Tug.DT); k += Tug.DT }
    c.clock = t; val lay = TugLayout(size, two, density); drawTugField(lay, c, ink, two); for (who in 0 until lay.pads.size) drawTugPad(lay, who, c, ink)
}

internal val TugGuide = listOf(
    GuidePage("Tap to pull", "Every tap is a heave on the rope. Pull the red ribbon over your line.", 3.2f) { t, ink ->
        var next = .2f
        tugMoment(t, ink, false) { c, k -> if (k >= next) { c.pull.tap(0); c.pops[0] = k; next += .3f } }
        val lay = TugLayout(size, false, density); drawFinger(lay.pads[0].center, size.height * .12f, 1f, (t * 3.33f) % 1f < .4f)
    },
    GuidePage("Keep the beat", "Tap with the drum and the lamp. A tap on the beat pulls more than two quick ones.", 3.4f) { t, ink ->
        tugMoment(t, ink, false) { c, k -> if (abs(c.pull.beatOff(k)) < Tug.DT && k > .3f && c.pops[0] < k - .2f) { c.pull.tap(0); c.pops[0] = k; c.beatPops[0] = k } }
        val lay = TugLayout(size, false, density); drawFinger(lay.pads[0].center, size.height * .12f, 1f, abs(((t / Tug.BEAT) - kotlin.math.round(t / Tug.BEAT))) < .2f)
    },
    GuidePage("Into the mud", "The side that is pulled over goes into the mud. Win two pulls to win.", 3.0f) { t, ink ->
        tugMoment(t + .2f, ink, false) { c, k -> if (k < .01f) c.pull.at = -1.3f; if (c.pull.winner < 0 && k > .1f) c.pull.v = -1.2f }
    },
    GuidePage("Two teams", "Choose Two players. Blue taps below, Red taps above, same drum for both.", 3.0f) { t, ink ->
        var a = .2f; var b = .35f
        tugMoment(t, ink, true) { c, k -> if (k >= a) { c.pull.tap(0); c.pops[0] = k; a += .33f }; if (k >= b) { c.pull.tap(1); c.pops[1] = k; b += .31f } }
    }
)

internal fun DrawScope.drawTugCover() {
    val h = min(size.width, size.height) * .9f; val c = center
    drawCircle(Brush.verticalGradient(listOf(Color(0xFF7CC4F2), Color(0xFFCDEBFA)), c.y - h / 2, c.y), h * .5f, c)
    val ring = Path().apply { addOval(Rect(c - Offset(h * .5f, h * .5f), Size(h, h))) }
    clipPath(ring) {
        drawRect(Color(0xFF55A043), Offset(c.x - h * .5f, c.y + h * .05f), Size(h, h * .45f))
        drawOval(Color(0xFF4A2F18), c + Offset(-h * .16f, h * .1f), Size(h * .32f, h * .12f))
        // Rope and ribbon.
        drawLine(Color(0xFF9C7A45), c + Offset(-h * .5f, -h * .02f), c + Offset(h * .5f, -h * .02f), h * .04f); drawLine(Color(0xFFD9B97A), c + Offset(-h * .5f, -h * .02f), c + Offset(h * .5f, -h * .02f), h * .026f)
        drawPath(Path().apply { moveTo(c.x - h * .02f, c.y - h * .02f); lineTo(c.x + h * .02f, c.y - h * .02f); lineTo(c.x + h * .04f, c.y + h * .1f); lineTo(c.x, c.y + h * .07f); lineTo(c.x - h * .04f, c.y + h * .1f); close() }, Color(0xFFE0302A))
        // Two leaning pullers as round shapes.
        for ((sx, col) in listOf(-1f to TugBlue, 1f to TugRed)) {
            val hip = c + Offset(sx * h * .3f, h * .08f); val head = hip + Offset(sx * h * .12f, -h * .25f)
            drawLine(col, hip, head + Offset(-sx * h * .02f, h * .06f), h * .11f, StrokeCap.Round)
            drawLine(Color(0xFF2B2E36), hip, hip + Offset(-sx * h * .08f, h * .14f), h * .05f, StrokeCap.Round); drawLine(Color(0xFF2B2E36), hip, hip + Offset(sx * h * .06f, h * .14f), h * .05f, StrokeCap.Round)
            drawLine(Color(0xFFE2AE86), head + Offset(-sx * h * .02f, h * .08f), c + Offset(sx * h * .17f, -h * .02f), h * .035f, StrokeCap.Round)
            drawCircle(Color(0xFFE2AE86), h * .06f, head); drawCircle(Color(0xFF2B1B14), h * .012f, head + Offset(-sx * h * .02f, -h * .005f))
        }
    }
    drawCircle(Color.White.copy(alpha = .85f), h * .5f, c, style = Stroke(h * .022f))
}
