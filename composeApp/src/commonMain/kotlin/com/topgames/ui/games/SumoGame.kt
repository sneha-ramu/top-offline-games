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
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private const val SumoPi = PI.toFloat()
private val SumoEast = Color(0xFF2C5BB8)
private val SumoWest = Color(0xFFB8322C)
private enum class SumoStage { READY, SALT, PLAY, OUT }

/** Where the ring and the buttons lie. Upright: the ring in the middle, buttons below (and above for two). Wide: buttons at the sides. */
private class SumoLayout(size: Size, val two: Boolean, density: Float) {
    val wide = size.width > size.height * 1.05f
    val pads = ArrayList<Rect>(); val ring: Rect
    init {
        val gap = 8f * density
        if (!wide) {
            val ph = min(104f * density, size.height * .2f)
            pads += Rect(0f, size.height - ph, size.width, size.height); if (two) pads += Rect(0f, 0f, size.width, ph)
            ring = Rect(0f, if (two) ph + gap else 0f, size.width, size.height - ph - gap)
        } else {
            val pw = min(160f * density, size.width * .22f)
            pads += Rect(0f, 0f, pw, size.height); if (two) pads += Rect(size.width - pw, 0f, size.width, size.height)
            ring = Rect(pw + gap, 0f, if (two) size.width - pw - gap else size.width, size.height)
        }
    }
    val turned get() = two && !wide
    /** Push is the big button, Step the smaller one; for a wide screen they sit one above the other. */
    fun push(who: Int): Rect { val p = pads[who]; return if (wide) Rect(p.left, p.top + p.height * .38f, p.right, p.bottom) else if (who == 1) Rect(p.left, p.top, p.left + p.width * .62f, p.bottom) else Rect(p.right - p.width * .62f, p.top, p.right, p.bottom) }
    fun step(who: Int): Rect { val p = pads[who]; return if (wide) Rect(p.left, p.top, p.right, p.top + p.height * .38f) else if (who == 1) Rect(p.left + p.width * .62f, p.top, p.right, p.bottom) else Rect(p.left, p.top, p.right - p.width * .62f, p.bottom) }
    /** Metres on the ring to the screen, seen from the front and a little above. */
    /** How flat the ring looks: an upright phone looks down on it more steeply, so it fills the tall space. */
    val k = if (wide) .5f else .66f
    val s = min(ring.width / (Sumo.RING * 2 + 1.15f), ring.height / ((Sumo.RING * 2 + 1.0f) * k + 3.4f))
    val c = Offset(ring.center.x, ring.top + ring.height * (if (wide) .60f else .58f))
    fun at(x: Float, y: Float, z: Float = 0f) = Offset(c.x + x * s, c.y + y * s * k - z * s)
}

private class SumoScene(masses: FloatArray) {
    var bout = SumoBout(masses); var clock = 0f; var since = 0f; val motes = Motes(220)
    val holding = BooleanArray(2); val stepping = BooleanArray(2); val keys = HashSet<Key>()
    var shout = ""; var shoutAt = -9f; var shoutColour = Color.White; var shake = 0f; var flash = 0f; var winnerOf = -1
}

@Composable
internal fun SumoGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { SumoHall(game, state, store, endless) }
}

@Composable
private fun SumoHall(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<DuoSave<SumoState>>(store, game.id, session) { d -> d.solo == null || d.solo.endless == endless && (endless || d.solo.level == level) }
    var solo by remember(session) { mutableStateOf(saved?.solo ?: SumoState(level, endless, seed = Random.nextInt(1, 1_000_000))) }
    var duo by remember(session) { mutableStateOf(saved?.duo ?: SumoState(1, true, true, seed = Random.nextInt(1, 1_000_000))) }
    var two by remember(session) { mutableStateOf(saved?.two ?: false) }; var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { DuoSave(solo, duo, two) }
    val header = BotSkillLevel.fromId(state.config.botSkillId).ordinal
    key(two) {
        SumoRing(game, store, if (two) duo else solo, { if (two) duo = it else solo = it }, header, two, endless, finished, state.dailyModeActive, onTwo = { if (it != two) { store.playTap(); two = it } }) { s ->
            if (two || endless) { val n = Sumo.next(s); if (!two) store.updateVaultBestScore(game, n.won * 100); if (two) duo = n else solo = n }
            else { finished = true; if (s.winner == 0) store.recordVaultWin(game, 120 + level * 12 - s.theirs * 40, "Bout won!", Sumo.stars(s)) else store.recordVaultLoss(game, "Pushed out", "Hold Push to brace when they charge, and Step aside near the straw") }
        }
    }
}

@Composable
private fun SumoRing(game: VaultGame, store: TopGamesStore, now: SumoState, set: (SumoState) -> Unit, header: Int, two: Boolean, endless: Boolean, finished: Boolean, daily: Boolean, onTwo: (Boolean) -> Unit, onEnd: (SumoState) -> Unit) {
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer()
    val strength = now.level + if (endless) now.won else 0
    val masses = floatArrayOf(1f, if (two) 1f else Sumo.rivalMass(strength))
    val scene = remember { SumoScene(masses) }; val clock = remember { SportClock(Sumo.DT) }
    var stage by remember { mutableStateOf(SumoStage.READY) }; var cheer by remember { mutableStateOf<String?>(null) }
    val latest by rememberUpdatedState(now)
    val bot = remember(strength, header, now.bout) { SumoBot(1, SumoBot.mix(strength, header), Random.nextInt()) }
    LaunchedEffect(Unit) { if (now.winner >= 0) { delay(300); onEnd(now) } }
    fun name(who: Int) = if (two) (if (who == 0) "East" else "West") else if (who == 0) "You" else "The computer"

    fun newBout() {
        scene.bout = SumoBout(masses); scene.motes.clear(); scene.since = 0f; scene.winnerOf = -1; stage = SumoStage.SALT
        scene.shout = "Bout ${latest.mine + latest.theirs + 1}"; scene.shoutAt = scene.clock; scene.shoutColour = Color.White; store.playClip("sumo_drum.wav", 0, .55f)
        // A handful of salt from each side.
        for (side in listOf(-1f, 1f)) repeat(26) { val r = scene.motes.rng; scene.motes.add(side * 1.6f, (r.nextFloat() - .5f) * .3f, -side * (.6f + r.nextFloat() * 1.4f), (r.nextFloat() - .5f) * .8f, .025f + r.nextFloat() * .02f, .9f + r.nextFloat() * .4f, Color.White, pull = 0f, kind = 3) }
    }

    fun boutOver(loser: Int) {
        val by = 1 - loser; val s = Sumo.point(latest, by); set(s); stage = SumoStage.OUT; scene.since = 0f; scene.winnerOf = by
        scene.shout = if (two) "${name(by)} wins the bout" else if (by == 0) "Pushed out!" else "Out!"; scene.shoutAt = scene.clock; scene.shoutColour = if (by == 0) SumoEast.lit(.45f) else SumoWest.lit(.4f)
        store.playClip(if (by == 0 || two) "crowd_cheer.wav" else "crowd_ooh.wav", gain = .5f)
        scope.launch {
            delay(1700)
            if (s.winner >= 0) { if (s.winner == 0 || two) store.playEffect(FoleyEffect.SUGAR_WIN); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                if (two || endless) { cheer = if (two) "${name(s.winner)} wins!" else if (s.winner == 0) "You win the match!" else "The computer wins"; delay(1700); cheer = null }
                onEnd(s); if (!two && !endless) return@launch; delay(40) }
            newBout()
        }
    }

    SportLoop(clock, stage != SumoStage.READY && !finished) { dt ->
        val c = scene; val b = c.bout; c.clock += dt; c.since += dt; c.motes.step(dt); c.shake = max(0f, c.shake - dt * 3f); c.flash = max(0f, c.flash - dt * 3f)
        if (stage == SumoStage.SALT && c.since > 1.5f) { stage = SumoStage.PLAY; c.since = 0f; c.shout = "Go!"; c.shoutAt = c.clock; c.shoutColour = Color(0xFFFFE27A); store.playClip("sumo_stomp.wav", 0, .6f) }
        val live = stage == SumoStage.PLAY
        for (who in 0..1) {
            if (who == 1 && !two) continue
            val k = c.keys; val pushKeys = if (two) (if (who == 0) setOf(Key.A) else setOf(Key.L)) else setOf(Key.Spacebar, Key.A, Key.DirectionUp)
            b.w[who].hold = live && (c.holding[who] || k.any { it in pushKeys })
            if (c.stepping[who]) { b.w[who].step = live; c.stepping[who] = false }
        }
        if (!two && live) bot.drive(b, dt)
        if (!live) for (w in b.w) { w.hold = false; w.step = false }
        b.step(dt) { e, who, v ->
            when (e) {
                SumoEvent.CHARGE -> { store.playClip("sumo_stomp.wav", 0, .3f + .3f * v); sumoDust(c, b.w[who].x, b.w[who].y, 6) }
                SumoEvent.STEP -> { store.playClip("sumo_stomp.wav", 3, .25f); sumoDust(c, b.w[who].x, b.w[who].y, 4) }
                SumoEvent.CLASH -> { store.playClip("sumo_thud.wav", 0, min(1f, .4f + v * .12f)); store.playClip("sumo_slap.wav", 0, .4f); c.shake = min(1f, v * .18f); c.flash = .6f; haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    val m = b.w[0].let { a -> Offset((a.x + b.w[1].x) / 2, (a.y + b.w[1].y) / 2) }; repeat(10) { val a = c.motes.rng.nextFloat() * 2 * SumoPi; c.motes.add(m.x, m.y, cos(a) * 1.4f, sin(a) * .9f, .03f, .35f, Color(0xFFFFF2C4), kind = 4) } }
                SumoEvent.SHOVE -> sumoDust(c, b.w[who].x, b.w[who].y, 5)
                SumoEvent.TEETER -> { store.playClip("crowd_ooh.wav", gain = .28f) }
                SumoEvent.OUT -> { store.playClip("sumo_thud.wav", -3, .8f); sumoDust(c, b.w[who].x, b.w[who].y, 14); haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
            }
        }
        if (live && b.loser >= 0) boutOver(b.loser)
        // Long stand-off: the referee nudges them on.
        if (live && b.time > 25f && b.loser < 0) { for (w in b.w) { val d = hypot(w.x, w.y).coerceAtLeast(.01f); w.vx += w.x / d * .25f * dt; w.vy += w.y / d * .25f * dt } }
    }

    SportTable(
        top = { m, _ ->
            DuoCard(m, if (two) "Two players  ·  Best of 3 bouts" else if (endless) "Endless  ·  Best of 3 bouts" else "Level ${now.level}  ·  Best of 3 bouts",
                Side(if (two) "East" else "You", "${now.mine}", scene.winnerOf == 0, SumoEast) { if (two || endless) SumoWins(now.won) }, Side(if (two) "West" else "Computer", "${now.theirs}", scene.winnerOf == 1, SumoWest) { if (two || endless) SumoWins(now.lost) })
        },
        tools = { m, wide -> DuoTools(m, wide, two, { if (stage != SumoStage.OUT) onTwo(it) }, if (daily || two) null else { mm -> EndlessTool(mm, store, game.id, endless, !finished && stage != SumoStage.OUT) }) }, slim = .56f, broad = 1.75f
    ) { _ ->
        Box(Modifier.fillMaxSize()) {
            Canvas(Modifier.fillMaxSize().semantics { contentDescription = "Sumo ring. Bouts ${now.mine} to ${now.theirs}. Hold Push to gather and let go to charge, tap Step to step aside" }
                .arcadeKeys { key, down ->
                    val used = key in setOf(Key.Spacebar, Key.A, Key.S, Key.K, Key.L, Key.DirectionUp, Key.DirectionRight, Key.DirectionLeft, Key.Enter)
                    if (!used) return@arcadeKeys false
                    if (down) { if (key !in scene.keys) { if (stage == SumoStage.READY && !finished && latest.winner < 0) newBout()
                        val st = if (two) (if (key == Key.S) 0 else if (key == Key.K) 1 else -1) else if (key in setOf(Key.S, Key.Enter, Key.DirectionLeft, Key.DirectionRight)) 0 else -1; if (st >= 0) scene.stepping[st] = true }
                        scene.keys += key } else scene.keys -= key
                    true
                }
                .pointerInput(two) {
                    awaitPointerEventScope {
                        val owner = HashMap<PointerId, Pair<Int, Boolean>>()
                        while (true) {
                            val e = awaitPointerEvent(); val lay = SumoLayout(Size(size.width.toFloat(), size.height.toFloat()), two, density)
                            for (ch in e.changes) {
                                if (ch.pressed && !ch.previousPressed) {
                                    var role: Pair<Int, Boolean>? = null
                                    for (who in 0 until lay.pads.size) { if (lay.push(who).contains(ch.position)) role = who to true else if (lay.step(who).contains(ch.position)) role = who to false }
                                    if (role == null && !two) role = 0 to true
                                    if (role != null) { owner[ch.id] = role
                                        if (stage == SumoStage.READY && !finished && latest.winner < 0) { newBout(); store.playTap() }
                                        else if (role.second) scene.holding[role.first] = true else scene.stepping[role.first] = true }
                                    ch.consume()
                                }
                                val r = owner[ch.id] ?: continue
                                if (!ch.pressed) { owner.remove(ch.id); if (r.second && owner.values.none { it == r }) scene.holding[r.first] = false }
                                ch.consume()
                            }
                        }
                    }
                }) {
                clock.frame; val lay = SumoLayout(size, two, density)
                drawSumoHall(lay, scene, clock.blend, ink)
                for (who in 0 until lay.pads.size) drawSumoPad(lay, who, scene, two, ink)
            }
            Cheer(cheer)
            if (stage == SumoStage.READY && !finished && cheer == null) NotePill(if (now.bout == 0 && now.won + now.lost == 0) "Touch to step into the ring" else "Touch to go on", BiasAlignment(0f, .25f))
        }
    }
}

private fun sumoDust(c: SumoScene, x: Float, y: Float, n: Int) { val r = c.motes.rng; repeat(n) { val a = r.nextFloat() * 2 * SumoPi; c.motes.add(x + cos(a) * .25f, y + sin(a) * .15f, cos(a) * (.3f + r.nextFloat() * .5f), sin(a) * .3f, .08f + r.nextFloat() * .07f, .7f + r.nextFloat() * .4f, Color(0xFFD9B98A), grow = .25f, kind = 1) } }

@Composable
private fun SumoWins(n: Int) = Canvas(Modifier.fillMaxWidth().height(8.dp)) { val r = size.height / 2; for (i in 0 until min(n, 10)) drawCircle(Color(0xFFE9A91E), r * .9f, Offset(r + i * r * 2.6f, r)); if (n == 0) drawCircle(Look.InkSoft.copy(alpha = .25f), r * .7f, Offset(r, r)) }

// ==================== DRAWING ====================

private fun DrawScope.drawSumoHall(lay: SumoLayout, c: SumoScene, blend: Float, ink: TextMeasurer) {
    val dark = Look.dark; val r = lay.ring; val s = lay.s
    // The hall: warm wood and a hanging roof over the ring.
    drawRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF120E16), Color(0xFF2A1F22)) else listOf(Color(0xFF6E4A33), Color(0xFFA77A55)), r.top, r.bottom), r.topLeft, r.size)
    for (k in 0 until 9) { val y = r.top + r.height * (.05f + k * .055f); drawLine(Color.Black.copy(alpha = .10f), Offset(r.left, y), Offset(r.right, y), 1.5f * density) }
    // Stagger the rows so the faces remain separate from the sleeves in front.
    for (row in 2 downTo 0) {
        val y = lay.at(0f, -Sumo.RING - 1.1f - row * .55f, 0f).y - row * s * .19f
        val n = 13 + row * 2
        for (i in 0 until n) {
            val x = r.left + (i + .5f) * r.width / n
            val hue = scatter(i * 7 + row, 3)
            val cloth = when ((i + row) % 4) {
                0 -> Color(0xFF45466A)
                1 -> Color(0xFF7F3C35)
                2 -> Color(0xFF345759)
                else -> Color(0xFF995A31)
            }.lit(if (dark) -.32f else -.07f * row)
            val head = Offset(x, y - s * (.29f + .055f * hue))
            drawRoundRect(cloth, Offset(x - s * .16f, y - s * .21f), Size(s * .32f, s * .29f), CornerRadius(s * .1f))
            drawCircle(Color(0xFF211923), .134f * s, head)
            drawCircle(Color(0xFFBB865E).lit(hue * .28f - if (dark) .48f else .14f), .108f * s, head + Offset(0f, s * .045f))
        }
    }
    // Light pooled on the ring.
    drawOval(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFF1CF).copy(alpha = if (dark) .35f else .22f), Color.Transparent), lay.c, s * 4.2f), lay.c - Offset(s * 4.2f, s * 2.6f), Size(s * 8.4f, s * 5.2f))
    val sh = if (c.shake > 0f) Offset(sin(c.clock * 63f) * c.shake * s * .05f, cos(c.clock * 51f) * c.shake * s * .04f) else Offset.Zero
    // Follow a ring-out without moving the controls or the roof. In the centre the camera stays still.
    val left = min(c.bout.w[0].x, c.bout.w[1].x)
    val right = max(c.bout.w[0].x, c.bout.w[1].x)
    val margin = r.width / (2f * s) - .74f
    val pan = max(0f, right - margin) + min(0f, left + margin)
    translate(sh.x - pan * s, sh.y) {
        // The raised clay square: a top face and two visible sides.
        val h = .55f; val e = Sumo.RING + .55f
        val tl = lay.at(-e, -e, h); val tr = lay.at(e, -e, h); val br = lay.at(e, e, h); val bl = lay.at(-e, e, h); val br0 = lay.at(e, e, 0f); val bl0 = lay.at(-e, e, 0f)
        drawPath(Path().apply { moveTo(bl.x, bl.y); lineTo(br.x, br.y); lineTo(br0.x, br0.y); lineTo(bl0.x, bl0.y); close() }, Brush.verticalGradient(listOf(Color(0xFFB0794E), Color(0xFF7E5232)), bl.y, bl0.y))
        for (k in 1..3) { val y = bl.y + (bl0.y - bl.y) * k / 4f; drawLine(Color.Black.copy(alpha = .12f), Offset(bl.x, y), Offset(br.x, y), density) }
        drawPath(Path().apply { moveTo(tl.x, tl.y); lineTo(tr.x, tr.y); lineTo(br.x, br.y); lineTo(bl.x, bl.y); close() }, com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFE2BE8E), Color(0xFFC99A68)), lay.at(0f, 0f, h), s * 4f))
        // Sand swept just outside the straw, which shows a foot that stepped out.
        val ringC = lay.at(0f, 0f, h)
        drawOval(Color(0xFFEFD9B4), ringC - Offset((Sumo.RING + .45f) * s, (Sumo.RING + .45f) * s * lay.k), Size((Sumo.RING + .45f) * 2 * s, (Sumo.RING + .45f) * s * 2 * lay.k))
        drawOval(Color(0xFFD8AF7D), ringC - Offset(Sumo.RING * s, Sumo.RING * s * lay.k), Size(Sumo.RING * 2 * s, Sumo.RING * s * 2 * lay.k))
        // The straw bales, each a little rounded piece.
        val warn = max(c.bout.w[0].teeter, c.bout.w[1].teeter)
        for (i in 0 until 40) { val a0 = i * 2 * SumoPi / 40; val a1 = a0 + 2 * SumoPi / 40 * .86f; val rr = Sumo.RING + .08f
            val p0 = lay.at(cos(a0) * rr, sin(a0) * rr, h); val p1 = lay.at(cos(a1) * rr, sin(a1) * rr, h); val glow = if (warn > 0f) warn * (.5f + .5f * sin(c.clock * 12f)) else 0f
            drawLine(Color(0xFF6E5228), p0 + Offset(0f, s * .05f), p1 + Offset(0f, s * .05f), s * .15f, StrokeCap.Round)
            drawLine(lerp(Color(0xFFCFB57A), Color(0xFFFFE27A), glow), p0, p1, s * .13f, StrokeCap.Round); drawLine(Color.White.copy(alpha = .35f), p0 - Offset(0f, s * .03f), p1 - Offset(0f, s * .03f), s * .03f, StrokeCap.Round) }
        // The two white start lines.
        for (sx in listOf(-1f, 1f)) drawLine(Color.White.copy(alpha = .92f), lay.at(sx * .45f, -.32f, h), lay.at(sx * .45f, .32f, h), s * .07f)
        // Wrestlers and dust, the far one first.
        c.motes.each { m -> if (m.kind == 1 && m.y < 0f) sumoMote(lay, m, h) }
        val order = c.bout.w.indices.sortedBy { c.bout.w[it].py + (c.bout.w[it].y - c.bout.w[it].py) * blend }
        for (i in order) { val w = c.bout.w[i]; drawSumoWrestler(lay, w.px + (w.x - w.px) * blend, w.py + (w.y - w.py) * blend, h, w, i, c.clock, c.winnerOf) }
        c.motes.each { m -> if (m.kind != 1 || m.y >= 0f) sumoMote(lay, m, h) }
        if (c.flash > 0f) { val a = c.bout.w[0]; val b = c.bout.w[1]; val m = lay.at((a.x + b.x) / 2, (a.y + b.y) / 2, h + 1.1f); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White.copy(alpha = c.flash), Color.Transparent), m, s * .9f), s * .9f, m) }
    }
    // Hanging roof with its four tassels.
    val roofY = r.top + s * .25f; val rw = min(r.width * .8f, s * 7f)
    drawPath(Path().apply { moveTo(lay.c.x - rw / 2, roofY + s * .5f); lineTo(lay.c.x - rw * .38f, roofY); lineTo(lay.c.x + rw * .38f, roofY); lineTo(lay.c.x + rw / 2, roofY + s * .5f); close() }, Brush.verticalGradient(listOf(Color(0xFF3A2A22), Color(0xFF5B4030)), roofY, roofY + s * .5f))
    drawRect(Color(0xFF5B2A7A), Offset(lay.c.x - rw / 2, roofY + s * .5f), Size(rw, s * .22f))
    for (k in 0 until 8) { val x = lay.c.x - rw / 2 + rw * (k + .5f) / 8; drawOval(Color(0xFF4A2266), Offset(x - rw / 16, roofY + s * .6f), Size(rw / 8, s * .22f)) }
    for ((i, col) in listOf(Color(0xFF2E9E5B), Color(0xFFD23C3C), Color(0xFFF2F2F2), Color(0xFF1A1A22)).withIndex()) { val x = lay.c.x + (if (i % 2 == 0) -1 else 1) * rw * (if (i < 2) .48f else .44f); val y = roofY + s * .72f
        drawLine(col.lit(-.2f), Offset(x, y), Offset(x, y + s * .5f), s * .05f); drawPath(Path().apply { moveTo(x, y + s * .4f); lineTo(x - s * .14f, y + s * .95f); lineTo(x + s * .14f, y + s * .95f); close() }, col) }
    val since = c.clock - c.shoutAt; drawShout(ink, c.shout, since, Offset(lay.c.x, r.top + r.height * .105f), min(r.width * .087f, s * .64f), c.shoutColour, 1.5f)
}

private fun DrawScope.sumoMote(lay: SumoLayout, m: Motes.Mote, h: Float) {
    val k = m.k; val s = lay.s
    when (m.kind) {
        1 -> { val p = lay.at(m.x, m.y, h + .1f + k * .3f); drawCircle(m.color.copy(alpha = (1f - k) * .45f), m.r * s, p) }
        3 -> { val p = lay.at(m.x, m.y, h + 1.4f + sin(k * SumoPi) * .9f - k * 1.2f); drawCircle(m.color.copy(alpha = 1f - k * k), m.r * s, p) }
        else -> { val p = lay.at(m.x, m.y, h + 1.1f); drawLine(m.color.copy(alpha = 1f - k), p, p + Offset(m.vx, m.vy) * (s * .12f), s * .05f, StrokeCap.Round) }
    }
}

/** A rikishi: big round belly, the belt with its hanging cords, the oiled topknot, thick arms that move with what he does. */
private fun DrawScope.drawSumoWrestler(lay: SumoLayout, x: Float, y: Float, h: Float, w: SumoBody, who: Int, time: Float, winner: Int) {
    val s = lay.s; val dirX = cos(w.face); val dirY = sin(w.face)
    val skin = if (who == 0) Color(0xFFE7B48E) else Color(0xFFC98B5E); val belt = if (who == 0) SumoEast else SumoWest
    val gait = sin(w.travel * 7.7f + who * SumoPi)
    val crouch = w.stance + .014f * sin(time * 2.2f + who) + abs(gait) * w.stride * .032f
    val lean = .085f + .23f * w.reach + .25f * w.stance - .32f * w.recoil -
        w.teeter * .12f * sin(time * 14f)
    val forward = Offset(dirX, dirY * lay.k)
    val side = Offset(-dirY, dirX * lay.k)
    val near = if (dirX >= 0f) 1f else -1f
    val out = w.teeter > .9f && winner >= 0 && winner != who
    val sq = w.squash
    val foot = lay.at(x, y, h); val hip = lay.at(x - dirX * lean * .2f, y - dirY * lean * .2f, h + .62f - crouch); val chest = lay.at(x + dirX * lean * .45f, y + dirY * lean * .45f, h + 1.15f - crouch * 1.1f)
    val headP = lay.at(x + dirX * lean * .7f, y + dirY * lean * .7f, h + 1.62f - crouch * 1.2f)
    drawOval(Color.Black.copy(alpha = .28f), foot - Offset(s * .55f, s * .14f), Size(s * 1.1f, s * .28f))
    // Alternate the feet in the direction of travel. Pivot the stance with the opponent.
    val drift = Offset(w.vx, w.vy * lay.k) / max(.25f, hypot(w.vx, w.vy))
    fun leg(k: Float) {
        val swing = k * gait * w.stride
        val lift = max(0f, k * cos(w.travel * 7.7f + who * SumoPi)) * w.stride
        val ground = foot + side * (s * k * .31f) + forward * (s * k * .18f) + drift * (s * .16f * swing)
        val ankle = ground - Offset(0f, s * (.04f + .12f * lift))
        val root = hip + side * (s * k * .17f)
        val knee = (ankle + root) * .5f + side * (s * k * .10f) + forward * (s * (.13f + crouch * .48f))
        val shade = if (k == near) skin else skin.lit(-.22f)
        drawLine(shade.lit(-.13f), ankle, knee, s * .24f, StrokeCap.Round)
        drawLine(shade, knee, root, s * .315f, StrokeCap.Round)
        drawLine(shade.lit(-.2f), ankle, ankle + forward * (s * .2f), s * .14f, StrokeCap.Round)
    }
    leg(-near)
    leg(near)
    // Draw the far arm first so that the chest occludes it in profile.
    fun arm(k: Float) {
        val nearArm = k == near
        val shade = if (nearArm) skin else skin.lit(-.22f)
        val shoulder = chest + side * (k * s * .33f) - Offset(0f, s * .08f)
        val guard = chest + side * (k * s * .24f) + forward * (s * (.49f + .16f * w.reach)) +
            Offset(0f, s * (.05f - .09f * w.reach + .04f * gait * k * w.stride))
        val raised = chest + Offset(k * s * .5f, -s * (.68f + .06f * sin(time * 6f)))
        val hand = if (winner == who) raised else guard + (raised - guard) * (.65f * w.recoil)
        val elbow = (shoulder + hand) * .5f + side * (k * s * .16f) +
            Offset(0f, s * (.24f - .17f * w.reach - .18f * w.recoil))
        drawLine(shade.lit(-.30f), shoulder, elbow, s * .275f, StrokeCap.Round)
        drawLine(shade, shoulder, elbow, s * .235f, StrokeCap.Round)
        drawLine(shade.lit(-.26f), elbow, hand, s * .22f, StrokeCap.Round)
        drawLine(shade.lit(.06f), elbow, hand, s * .182f, StrokeCap.Round)
        val wrist = hand + (elbow - hand) * .3f
        drawLine(belt.lit(.15f), wrist, wrist + (elbow - hand) * .12f, s * .19f, StrokeCap.Round)
        drawOval(shade, hand - Offset(.095f * s, .135f * s), Size(.19f * s, .27f * s))
        drawCircle(shade.lit(.13f), s * .055f, hand - forward * (.08f * s))
    }
    arm(-near)
    // Belly and chest, squashed a moment by a hit.
    val bw = s * (1.02f + sq * .1f); val bh = s * (.95f - sq * .08f); val mid = Offset((hip.x + chest.x) / 2, (hip.y + chest.y) / 2 + s * .04f)
    drawOval(com.topgames.ui.SafeBrush.radialGradient(listOf(skin.lit(.22f), skin, skin.lit(-.25f)), mid - Offset(bw * .18f, bh * .22f), bw * .75f), mid - Offset(bw / 2, bh / 2), Size(bw, bh))
    drawOval(com.topgames.ui.SafeBrush.radialGradient(listOf(skin.lit(.15f), skin.lit(-.05f)), chest - Offset(s * .1f, s * .1f), s * .55f), chest - Offset(s * .45f, s * .32f), Size(s * .9f, s * .6f))
    // The belt: a heavy band, its knot or its front, and the stiff cords hanging down.
    val bt = hip.y - s * .06f
    drawRoundRect(belt.lit(-.1f), Offset(hip.x - bw * .5f, bt - s * .14f), Size(bw, s * .24f), CornerRadius(s * .1f))
    drawRoundRect(belt.lit(.18f), Offset(hip.x - bw * .5f, bt - s * .14f), Size(bw, s * .06f), CornerRadius(s * .03f))
    val front = dirY > -.5f
    if (front) for (k in -3..3) { val cx = hip.x + k * s * .07f + dirX * s * .1f; val sway = sin(time * 5f + k) * s * .02f + w.vx * s * -.012f
        drawLine(belt.lit(-.25f), Offset(cx, bt + s * .08f), Offset(cx + sway, bt + s * .42f), s * .035f, StrokeCap.Round) }
    else drawRoundRect(belt.lit(-.2f), Offset(hip.x - s * .12f, bt - s * .2f), Size(s * .24f, s * .34f), CornerRadius(s * .06f))
    // Head, face and topknot.
    val hr = s * .254f
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(skin.lit(.18f), skin.lit(-.12f)), headP - Offset(hr * .3f, hr * .35f), hr * 1.4f), hr, headP)
    drawOval(Color(0xFF15110F), headP - Offset(hr * 1.02f, hr * 1.05f), Size(hr * 2.04f, hr * 1.0f))
    val bun = headP + Offset(-dirX * hr * .25f, -hr * 1.0f); drawOval(Color(0xFF15110F), bun - Offset(hr * .38f, hr * .22f), Size(hr * .76f, hr * .44f)); drawOval(Color.White.copy(alpha = .25f), bun - Offset(hr * .2f, hr * .2f), Size(hr * .3f, hr * .1f))
    if (front) {
        val fx = dirX * hr * .48f; val eyeY = headP.y + hr * .15f; val eye = Color(0xFF2A1A12)
        val angry = w.move == SumoMove.GATHER || w.move == SumoMove.CHARGE
        for (k in listOf(-1f, 1f)) { val ex = headP.x + fx + k * hr * .32f; if (abs(fx + k * hr * .32f) < hr * .95f) {
            if (out) drawLine(eye, Offset(ex - hr * .08f, eyeY - hr * .08f), Offset(ex + hr * .08f, eyeY + hr * .08f), hr * .08f) else drawCircle(eye, hr * .09f, Offset(ex, eyeY))
            drawLine(eye, Offset(ex - hr * .14f, eyeY - hr * (if (angry) .12f else .22f) - k * (if (angry) hr * .08f else 0f)), Offset(ex + hr * .14f, eyeY - hr * (if (angry) .12f else .22f) + k * (if (angry) hr * .08f else 0f)), hr * .07f, StrokeCap.Round) } }
        val my = headP.y + hr * .45f; val mx = headP.x + fx
        when { out -> drawOval(eye, Offset(mx - hr * .1f, my - hr * .08f), Size(hr * .2f, hr * .2f)); angry -> drawLine(eye, Offset(mx - hr * .16f, my), Offset(mx + hr * .16f, my), hr * .07f, StrokeCap.Round); winner == who -> drawArc(eye, 0f, 180f, false, Offset(mx - hr * .18f, my - hr * .14f), Size(hr * .36f, hr * .24f), style = Stroke(hr * .07f)); else -> drawLine(eye, Offset(mx - hr * .1f, my), Offset(mx + hr * .1f, my), hr * .06f, StrokeCap.Round) }
        drawCircle(Color(0xFFFF8A80).copy(alpha = .25f), hr * .18f, Offset(headP.x + fx - hr * .55f, headP.y + hr * .3f)); drawCircle(Color(0xFFFF8A80).copy(alpha = .25f), hr * .18f, Offset(headP.x + fx + hr * .55f, headP.y + hr * .3f))
    }
    arm(near)
    // Gathering strength: a ring that fills under him.
    if (w.move == SumoMove.GATHER) { val g = foot; drawArc(belt.lit(.4f).copy(alpha = .85f), -90f, 360f * w.gather, false, g - Offset(s * .62f, s * .2f), Size(s * 1.24f, s * .4f), style = Stroke(s * .07f, cap = StrokeCap.Round)) }
}

/** A player's two buttons: a big Push to hold, a smaller Step to tap. */
private fun DrawScope.drawSumoPad(lay: SumoLayout, who: Int, c: SumoScene, two: Boolean, ink: TextMeasurer) {
    val col = if (who == 0) SumoEast else SumoWest; val flip = who == 1 && lay.turned; val w = c.bout.w[who]
    fun button(r: Rect, label: String, sub: String, on: Boolean, fill: Float, big: Boolean) {
        val m = 6.dp.toPx(); val b = Rect(r.left + m, r.top + m, r.right - m, r.bottom - m); val rad = CornerRadius(22.dp.toPx())
        drawRoundRect(Color.Black.copy(alpha = .25f), b.topLeft + Offset(0f, 4.dp.toPx()), b.size, rad)
        val top = if (on) b.topLeft + Offset(0f, 2.dp.toPx()) else b.topLeft
        drawRoundRect(Brush.verticalGradient(if (big) listOf(col.lit(.25f), col.lit(-.2f)) else listOf(Color(0xFF4A4F60), Color(0xFF2B2F3A)), top.y, top.y + b.height), top, b.size, rad)
        if (fill > 0f) drawRoundRect(Color.White.copy(alpha = .22f), top, Size(b.width * fill, b.height), rad)
        drawRoundRect(Color.White.copy(alpha = .35f), top, b.size, rad, style = Stroke(1.5.dp.toPx()))
        val mid = Offset(top.x + b.width / 2, top.y + b.height / 2)
        rotate(if (flip) 180f else 0f, mid) { boardWords(ink, label, mid - Offset(0f, 7.dp.toPx()), if (big) 19f else 16f, Color.White, shadow = true); boardWords(ink, sub, mid + Offset(0f, 13.dp.toPx()), 12f, Color.White.copy(alpha = .75f)) }
    }
    button(lay.push(who), "Push", if (w.move == SumoMove.GATHER) "Release" else "Hold", c.holding[who], if (w.move == SumoMove.GATHER) w.gather else 0f, true)
    button(lay.step(who), "Step", "aside", w.move == SumoMove.STEP, 0f, false)
}

// ==================== HOW TO PLAY AND COVER ====================

/** A moment in the ring for the guide, run from the start for [t] seconds with the given wishes. */
private fun DrawScope.sumoMoment(t: Float, ink: TextMeasurer, wish: (SumoBout, Float) -> Unit): SumoScene {
    val c = SumoScene(floatArrayOf(1f, 1f)); val lay = SumoLayout(size, false, density); var k = 0f
    while (k < t) { wish(c.bout, k); c.bout.step(Sumo.DT); c.motes.step(Sumo.DT); k += Sumo.DT }
    c.clock = t; drawSumoHall(lay, c, 1f, ink); for (who in 0 until lay.pads.size) drawSumoPad(lay, who, c, false, ink); return c
}

internal val SumoGuide = listOf(
    GuidePage("Hold to gather", "Hold Push to gather your strength. Let go and you charge at your rival.", 3.4f) { t, ink ->
        sumoMoment(t, ink) { b, k -> b.w[0].hold = k in .3f..1.5f; b.w[1].hold = false }
        val lay = SumoLayout(size, false, density); if (t < 2f) drawFinger(lay.push(0).center, size.height * .12f, 1f, t in .3f..1.5f)
    },
    GuidePage("Brace or step", "Hold Push when they charge and you give less ground. Tap Step to slip aside.", 3.2f) { t, ink ->
        sumoMoment(t, ink) { b, k -> b.w[1].hold = k in .2f..1.0f; b.w[0].step = k in 1.05f..1.07f }
        val lay = SumoLayout(size, false, density); if (t in .8f..1.6f) drawFinger(lay.step(0).center, size.height * .12f, 1f, t > 1.05f)
    },
    GuidePage("Out of the ring", "The first whose middle crosses the straw loses the bout. Win two bouts to win.", 3.0f) { t, ink ->
        sumoMoment(t, ink) { b, k -> if (k < .02f) { b.w[1].x = 1.6f; b.w[0].x = .65f }; b.w[0].hold = k in .1f..1.0f }
    },
    GuidePage("Two players", "Choose Two players. East holds the buttons below, West the ones above.", 3.0f) { t, ink ->
        val c = SumoScene(floatArrayOf(1f, 1f)); val lay = SumoLayout(size, true, density); var k = 0f
        while (k < t) { c.bout.w[0].hold = k % 2f < 1f; c.bout.w[1].hold = (k + .6f) % 2f < 1f; c.bout.step(Sumo.DT); k += Sumo.DT }
        c.clock = t; drawSumoHall(lay, c, 1f, ink); drawSumoPad(lay, 0, c, true, ink); drawSumoPad(lay, 1, c, true, ink)
    }
)

internal fun DrawScope.drawSumoCover() {
    val h = min(size.width, size.height) * .9f; val c = center
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFE9C48F), Color(0xFFB98552)), c - Offset(0f, h * .1f), h * .6f), h * .5f, c)
    drawOval(Color(0xFFD8AF7D), c + Offset(-h * .42f, h * .02f), Size(h * .84f, h * .36f))
    for (i in 0 until 28) { val a0 = i * 2 * SumoPi / 28; val a1 = a0 + 2 * SumoPi / 28 * .85f; val p0 = c + Offset(cos(a0) * h * .42f, h * .2f + sin(a0) * h * .18f); val p1 = c + Offset(cos(a1) * h * .42f, h * .2f + sin(a1) * h * .18f); drawLine(Color(0xFFCFB57A), p0, p1, h * .035f, StrokeCap.Round) }
    val lay = SumoLayout(Size(h * 1.4f, h * 1.1f), false, 1f)
    val a = SumoBody(-.42f, 0f, 1f).apply { face = 0f; move = SumoMove.CHARGE }; val b = SumoBody(.42f, 0f, 1f).apply { face = SumoPi; move = SumoMove.GATHER; gather = .8f; squash = .4f }
    val shift = c + Offset(0f, h * .22f) - lay.at(0f, 0f, .0f)
    translate(shift.x, shift.y) { drawSumoWrestler(lay, b.x, b.y, 0f, b, 1, 0f, -1); drawSumoWrestler(lay, a.x, a.y, 0f, a, 0, 0f, -1) }
    drawCircle(Color.White.copy(alpha = .85f), h * .5f, c, style = Stroke(h * .022f))
}
