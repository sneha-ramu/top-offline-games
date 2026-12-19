package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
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
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** Coins and missions outlive every run: each mission has a step, and finishing it moves it up a step. */
@Serializable internal data class JetPurse(val coins: Int = 0, val steps: List<Int> = listOf(0, 0, 0, 0, 0), val done: Int = 0)

private class JetMission(val words: (Int) -> String, val need: (Int) -> Int, val have: (JetState) -> Int)
private val JetMissions = listOf(
    JetMission({ "Grab $it coins in one run" }, { 40 + it * 40 }, { it.coins }),
    JetMission({ "Fly $it m in one run" }, { 200 + it * 150 }, { it.x.toInt() }),
    JetMission({ "Dodge $it missiles" }, { 2 + it * 2 }, { it.dodged }),
    JetMission({ "Stay off the floor for $it seconds" }, { 5 + it * 3 }, { it.air.toInt() }),
    JetMission({ "Fly $it m without a hit" }, { 150 + it * 100 }, { if (it.fails == 0) it.x.toInt() else 0 })
)

private class JetLab(val wall: Color, val panel: Color, val trim: Color, val glow: Color, val liquid: List<Color>)
private val JetLabs = listOf(
    JetLab(Color(0xFF2B3A55), Color(0xFF34476A), Color(0xFF5C7AA8), Color(0xFF7FE3FF), listOf(Color(0xFF5CFF9D), Color(0xFFFF6BD5), Color(0xFF6BC8FF))),
    JetLab(Color(0xFF27463C), Color(0xFF2F5649), Color(0xFF5E9A7E), Color(0xFFB8FF6B), listOf(Color(0xFFFFD25C), Color(0xFF6BFFE0), Color(0xFFFF7A6B))),
    JetLab(Color(0xFF4A2E2A), Color(0xFF5A3832), Color(0xFFB0705A), Color(0xFFFFB35C), listOf(Color(0xFFFF6B6B), Color(0xFFFFE06B), Color(0xFF9D6BFF))),
    JetLab(Color(0xFF34345A), Color(0xFF3E3E6C), Color(0xFF8080C8), Color(0xFFD0B8FF), listOf(Color(0xFF6BFFFF), Color(0xFFFF9DD8), Color(0xFFB8FF8A)))
)

private class JetView { val motes = Motes(320); var time = 0f; var thrust = 0f; var flash = 0f; var shake = 0f; var lastPuff = 0f; var won = 0f }

@Composable
internal fun JetpackDashGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { JetpackDashBoard(game, state, store, endless) }
}

@Composable
private fun JetpackDashBoard(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val best = remember(session) { store.statsFor(game).bestScore }
    val saved = rememberSavedGame<JetState>(store, game.id, session) { it.isUsable && it.endless == endless && (endless || it.level == level) }
    var run by remember(session) { mutableStateOf(JetRun(saved ?: JetRules.new(level, endless, Random.nextInt(1, 1_000_000)))) }
    val kept = rememberKeepsake(store, game.id, session); var purse by remember(session) { mutableStateOf(kept.read()?.let { decodeSavedGame(it, JetPurse.serializer()) } ?: JetPurse()) }
    fun keep(p: JetPurse) { purse = p; kept.put(GameSaveJson.encodeToString(JetPurse.serializer(), p)) }
    val clock = remember(session) { GameClock() }; val view = remember(session) { JetView() }; val ink = rememberTextMeasurer()
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val dark = Look.dark
    var finished by remember(session) { mutableStateOf(false) }; var metres by remember(session) { mutableIntStateOf(run.metres) }; var coins by remember(session) { mutableIntStateOf(run.state.coins) }
    var cheer by remember(session) { mutableStateOf<String?>(null) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { metres / 10; coins; run.toState() }
    fun shout(s: String, ms: Long = 1000) { scope.launch { cheer = s; jetWait(ms); if (cheer == s) cheer = null } }
    val goal = JetRules.goal(level).toInt()
    var banked by remember(session) { mutableIntStateOf(run.state.coins) }
    fun bank() { val add = run.state.coins - banked; if (add > 0) { banked = run.state.coins; keep(purse.copy(coins = purse.coins + add)) } }
    fun missions() { val s = run.state; var p = purse
        for (k in active(p)) { val step = p.steps[k]; if (JetMissions[k].have(s) >= JetMissions[k].need(step)) { p = p.copy(steps = p.steps.toMutableList().also { it[k] = step + 1 }, done = p.done + 1, coins = p.coins + 25 + step * 10)
            store.playClip("jet_pickup.wav", 2, .5f); shout("Mission done!", 1800) } }
        if (p != purse) keep(p) }

    fun react() {
        for (e in run.events) when (e.event) {
            JetEvent.COIN -> { store.playClip("jet_coin.wav", min(9, (e.count % 10)), .32f); val rng = view.motes.rng; repeat(3) { view.motes.add(e.x, e.y, (rng.nextFloat() - .5f) * 3f, (rng.nextFloat() - .5f) * 3f, .06f, .3f, Color(0xFFFFE27A), 0f, kind = 1) } }
            JetEvent.ZAP, JetEvent.BOOM -> { view.shake = 1f; view.flash = 1f; store.playClip(if (e.event == JetEvent.ZAP) "jet_zap.wav" else "jet_boom.wav", 0, .6f); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                val rng = view.motes.rng; repeat(22) { val a = rng.nextFloat() * 6.283f; val v = 1f + rng.nextFloat() * 4f; view.motes.add(e.x, e.y, cos(a) * v, sin(a) * v, .06f + rng.nextFloat() * .08f, .5f + rng.nextFloat() * .3f, if (e.event == JetEvent.ZAP) Color(0xFF9DF3FF) else listOf(Color(0xFFFFD25C), Color(0xFFFF7A2E), Color(0xFF5A5A66))[rng.nextInt(3)], 2f, kind = 2) }
                if (!endless && run.state.ride == 0 && !run.over) shout("Ouch! Keep going", 900) }
            JetEvent.SHIELD -> { store.playClip("jet_pickup.wav", 0, .5f); shout("Bubble shield!", 900) }
            JetEvent.SHIELD_POP -> { store.playClip("jet_pop.wav", 0, .55f); shout("Shield saved you!", 900) }
            JetEvent.MAGNET -> { store.playClip("jet_pickup.wav", 1, .5f); shout("Coin magnet!", 900) }
            JetEvent.RIDE -> { store.playClip("wing_power.wav", 0, .5f); shout(if (e.count == JetRules.SUIT) "Gravity suit! Tap to flip" else "Hop mech! Tap to leap", 1500) }
            JetEvent.RIDE_OFF -> store.playClip("jet_pop.wav", 2, .55f)
            JetEvent.FLIP -> store.playClip("jet_flip.wav", if (run.state.flip) 3 else 0, .42f)
            JetEvent.HOP -> store.playClip("jet_hop.wav", 0, .45f)
            JetEvent.WARN -> store.playClip("jet_warn.wav", 0, .4f)
            JetEvent.LAUNCH -> store.playClip("jet_launch.wav", 0, .45f)
            JetEvent.DODGE -> {}
            JetEvent.GOAL -> { finished = true; view.won = .001f; bank(); missions(); store.playEffect(FoleyEffect.SUGAR_SPECIAL); haptic.performHapticFeedback(HapticFeedbackType.LongPress); shout("$goal m! Level $level done!", 1500)
                val s = run.toState(); scope.launch { jetWait(1500); store.recordVaultWin(game, s.x.toInt() + s.coins, "Level $level done!", if (s.fails == 0) 3 else if (s.fails <= 2) 2 else 1) } }
            JetEvent.OVER -> { finished = true; bank(); missions(); val n = run.metres; store.updateVaultBestScore(game, n); scope.launch { jetWait(1400); store.recordVaultLoss(game, if (n > best && best > 0) "A new best!" else "Zapped!", "You flew $n m and grabbed ${run.state.coins} coins." + if (best > n) " Your best is $best m." else "") } }
        }
        run.events.clear()
    }

    fun stepView(dt: Float) {
        view.time += dt; view.motes.step(dt); view.flash = max(0f, view.flash - dt * 3f); view.shake = max(0f, view.shake - dt * 3f)
        view.thrust += ((if (run.holding && run.state.ride == 0 && !finished) 1f else 0f) - view.thrust) * min(1f, dt * 12f)
        val s = run.state
        if (view.thrust > .2f && clock.ran) { val rng = view.motes.rng; repeat(2) { view.motes.add(s.x - .32f, s.y + .45f, -run.speed * .3f + (rng.nextFloat() - .5f), 4f + rng.nextFloat() * 3f, .07f + rng.nextFloat() * .06f, .3f, listOf(Color(0xFFFFF0A0), Color(0xFFFFA63A), Color(0xFFFF5A2E))[rng.nextInt(3)], 0f, .2f, kind = 0) }
            view.lastPuff += dt; if (view.lastPuff > .22f) { view.lastPuff = 0f; store.playClip("jet_thrust.wav", 0, .16f) } }
        // Smoke behind missiles in flight.
        for (m in s.missiles) if (m.t >= 0f) { val rng = view.motes.rng; view.motes.add(s.x + run.missileAhead(m) + .6f, m.y + (rng.nextFloat() - .5f) * .1f, run.speed * .8f, (rng.nextFloat() - .5f) * .4f, .1f + rng.nextFloat() * .1f, .6f, Color(0xFFB8BCC8), 0f, .3f, kind = 3) }
        val m = run.metres; if (m != metres) metres = m; if (s.coins != coins) { coins = s.coins; if (coins % 10 == 0) bank() }
        if (m % 50 == 0) missions()
    }
    RunClock(clock, alive = state.activeOutcome == null, onFrame = { dt -> stepView(dt) }) { if (!finished) { run.step(1f / clock.hz); if (run.events.isNotEmpty()) react() } }

    ArcadeTable(tall = .62f..1.0f, wide = 1.2f..1.9f,
        top = { m, wide -> if (endless) GoalCard(m, if (wide) "Distance" else "Distance  ·  Best ${max(best, metres)} m", "$metres m", if (best > 0) min(1f, metres / best.toFloat()) else null, "$coins", "coins")
            else GoalCard(m, "Level $level  ·  Fly $goal m", "$metres m", min(1f, metres / goal.toFloat()), "$coins", "coins") },
        tools = { m, wide -> ToolGrid(m, wide,
            { ToolTile(it, Icons.Rounded.Replay, "Start again", ready = !finished) { store.playTap(); bank(); run = JetRun(JetRules.new(level, endless, Random.nextInt(1, 1_000_000))); banked = 0; metres = 0; coins = 0; view.motes.clear(); clock.pause() } },
            { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !finished) }) }
    ) { _ ->
        val shape = RoundedCornerShape(28.dp)
        Box(Modifier.fillMaxSize().clip(shape).border(3.dp, Look.Cream, shape)
            .arcadeKeys { k, d -> if (k == Key.Spacebar || k == Key.Enter || k in UpKeys) { if (d) { clock.go(); if (!run.holding) run.tap() }; run.holding = d && !finished; true } else false }
            .semantics { contentDescription = "Jetpack dash. Hold to fly up, let go to fall. Dodge the zappers and missiles, grab the coins. $metres metres, $coins coins." }
            .pointerInput(session) { awaitEachGesture {
                val d = awaitFirstDown(); d.consume(); clock.go(); if (!finished) { run.holding = true; run.tap() }
                try {
                    while (true) {
                        val finger = awaitPointerEvent().changes.firstOrNull { it.id == d.id } ?: break
                        if (!finger.pressed || finger.isConsumed) break
                        finger.consume()
                    }
                } finally {
                    run.holding = false
                }
            } }
        ) {
            Canvas(Modifier.fillMaxSize()) { clock.frame; drawJetScene(run, view, dark, ink, endless, level, if (clock.waiting && !finished) purse else null) }
            StartCard(clock, "Hold to fly", "Let go to drop", show = !finished && !clock.ran, at = BiasAlignment(0f, .6f))
        }
        Box(Modifier.align(Alignment.TopCenter).padding(top = 64.dp)) { Cheer(cheer) }
    }
}

private fun active(p: JetPurse) = (0 until JetMissions.size).sortedBy { (it + p.done) % JetMissions.size }.take(3).sorted()

// ==================== DRAWING ====================

private fun DrawScope.drawJetScene(r: JetRun, v: JetView, dark: Boolean, ink: TextMeasurer, endless: Boolean, level: Int, purse: JetPurse?) {
    val s = r.state; val u = size.height / JetRules.H; val me = size.width * .26f
    val lab = JetLabs[(if (endless) (s.x / 400f).toInt() else level - 1) % JetLabs.size]
    val sh = if (v.shake > 0f) Offset(sin(v.time * 60f) * v.shake * u * .12f, cos(v.time * 47f) * v.shake * u * .08f) else Offset.Zero
    fun at(x: Float, y: Float) = Offset(me + (x - s.x) * u, y * u) + sh
    drawJetLab(lab, s.x, u, dark, v.time)
    val viewEnd = s.x + (size.width - me) / u + 1f; val viewStart = s.x - me / u - 1f
    val n0 = floor(viewStart / JetRules.CHUNK).toInt(); val n1 = floor(viewEnd / JetRules.CHUNK).toInt()
    for (n in n0..n1) for (t in r.chunk(n)) { if (t.x > viewEnd + 3f || max(t.x, t.x2) < viewStart - 3f) continue
        when (t.kind) {
            JetRules.ZAPPER -> { val e = JetRules.ends(t, s.time); drawJetZapper(at(e[0], e[1]), at(e[2], e[3]), u, v.time, t.id) }
            JetRules.COIN -> if (!r.isTaken(t.id)) { val pull = s.magnet > 0f && abs(t.x - s.x) < 4.5f && abs(t.y - s.y) < 5f; val p = if (pull) at(t.x + (s.x - t.x) * .15f, t.y + (s.y - t.y) * .15f) else at(t.x, t.y); drawJetCoin(p, u * .22f, v.time + t.id * .3f) }
            JetRules.MISSILE -> {}
            else -> if (!r.isTaken(t.id)) drawJetPickup(t.kind, at(t.x, t.y + sin(v.time * 3f + t.id) * .12f), u * .4f, v.time)
        } }
    // Missiles: a warning at the edge, then the rocket and its smoke.
    v.motes.each { m -> if (m.kind == 3) drawCircle(m.color, m.r * u * (1f + m.k), at(m.x, m.y), alpha = (1f - m.k) * .45f) }
    for (m in s.missiles) {
        if (m.t < 0f) { val c = Offset(size.width - u * .6f, m.y * u); val blink = if (m.t > -.45f) 1f else (.55f + .45f * sin(v.time * 22f)); drawJetWarning(c, u * .42f, blink, m.t > -.45f) }
        else drawJetMissile(at(s.x + r.missileAhead(m), m.y), u * .5f, v.time)
    }
    // The runner, flashing while safe after a hit.
    val alpha = if (s.safe > 0f) (if (sin(v.time * 30f) > 0f) 1f else .35f) else 1f
    drawJetRunner(at(s.x, s.y), u, s, v, alpha)
    v.motes.each { m -> val p = at(m.x, m.y); when (m.kind) {
        0 -> drawCircle(m.color, m.r * u * (1f - m.k * .5f), p, alpha = (1f - m.k) * .9f)
        1 -> drawCircle(m.color, m.r * u, p, alpha = 1f - m.k)
        2 -> drawCircle(m.color, m.r * u * (1f - m.k * .4f), p, alpha = 1f - m.k)
        else -> {} } }
    if (v.flash > 0f) drawRect(Color.White, alpha = v.flash * .35f)
    drawJetHud(r, u, ink, endless, level, lab)
    if (purse != null) drawJetMissions(purse, s, ink)
}

/** The lab: wall panels and windows far back, benches with glowing flasks nearer, then ceiling lamps and the metal floor. */
private fun DrawScope.drawJetLab(lab: JetLab, x: Float, u: Float, dark: Boolean, t: Float) {
    val dim = { c: Color -> if (dark) lerp(c, Color(0xFF06080F), .35f) else lerp(c, Color.White, .08f) }
    drawRect(dim(lab.wall))
    // Far wall: panels and tall windows to the sky outside.
    val pw = u * 3.2f; val off = -(x * u * .35f) % pw
    var px = off - pw
    var i = floor(x * .35f / 3.2f).toInt() - 1
    while (px < size.width + pw) {
        drawRect(dim(lab.panel), Offset(px + u * .08f, u * 1.1f), Size(pw - u * .16f, u * 7.2f))
        for (q in listOf(1.3f, 8.1f)) for (k in 0..3) drawCircle(dim(lab.trim), u * .05f, Offset(px + u * (.3f + k * .85f), u * q))
        if (i % 3 == 0) { val wx = px + pw * .18f; val ww = pw * .64f
            drawRect(if (dark) Color(0xFF0B1230) else Color(0xFF9BD3F5), Offset(wx, u * 2f), Size(ww, u * 4.2f))
            if (dark) for (k in 0 until 8) drawCircle(Color.White, u * .03f, Offset(wx + ww * scatter(i * 9 + k, 7), u * (2.2f + 3.8f * scatter(i * 9 + k, 8))), alpha = .7f)
            else drawPuffCloud(Offset(wx + ww * .4f, u * 3f), u * .5f, Color.White)
            for (k in 1..2) drawLine(dim(lab.trim), Offset(wx + ww * k / 3f, u * 2f), Offset(wx + ww * k / 3f, u * 6.2f), u * .08f)
            drawRect(dim(lab.trim), Offset(wx, u * 2f), Size(ww, u * 4.2f), style = Stroke(u * .12f)) }
        else if (i % 3 == 1) { drawRoundRect(dim(lerp(lab.panel, Color.White, .12f)), Offset(px + pw * .3f, u * 3f), Size(pw * .4f, u * 1.8f), CornerRadius(u * .1f))
            drawCircle(dim(lab.glow), u * .3f, Offset(px + pw * .5f, u * 3.9f), alpha = .5f) }
        px += pw; i++
    }
    // A long pipe along the wall.
    drawRect(dim(lerp(lab.trim, Color.Black, .2f)), Offset(0f, u * 7.3f), Size(size.width, u * .22f))
    // Nearer: benches with flasks.
    val bw = u * 5.5f; var bx = -(x * u * .7f) % bw - bw; var j = floor(x * .7f / 5.5f).toInt() - 1
    while (bx < size.width + bw) {
        if (j % 2 == 0) { drawRect(dim(Color(0xFF8A94A8)), Offset(bx + u * .5f, u * 8.1f), Size(u * 3.2f, u * .22f)); drawRect(dim(Color(0xFF5A6478)), Offset(bx + u * .7f, u * 8.32f), Size(u * .2f, u * .95f)); drawRect(dim(Color(0xFF5A6478)), Offset(bx + u * 3.3f, u * 8.32f), Size(u * .2f, u * .95f))
            for (k in 0..2) { val fc = Offset(bx + u * (1f + k * .9f), u * 7.8f); val liq = lab.liquid[(j + k).mod(3)]
                drawCircle(dim(Color.White.copy(alpha = .5f)), u * .28f, fc); drawCircle(liq, u * .22f, fc + Offset(0f, u * .05f), alpha = .85f); drawRect(dim(Color.White.copy(alpha = .5f)), fc - Offset(u * .07f, u * .55f), Size(u * .14f, u * .35f))
                drawCircle(Color.White, u * .05f, fc + Offset(sin(t * 3f + k) * u * .08f, -u * (.1f + (t * .8f + k * .3f) % .4f)), alpha = .6f)
                if (dark) drawCircle(SafeBrush.radialGradient(listOf(liq.copy(alpha = .35f), Color.Transparent), fc, u * .9f), u * .9f, fc) } }
        bx += bw; j++
    }
    // Ceiling with lamps, floor of metal plate with a hazard stripe.
    drawRect(dim(Color(0xFF3A3F4E)), Offset.Zero, Size(size.width, u * JetRules.CEIL))
    val lw = u * 2.6f; var lx = -(x * u) % lw - lw
    while (lx < size.width + lw) { drawRect(dim(Color(0xFF5A6070)), Offset(lx + lw * .3f, u * .55f), Size(lw * .4f, u * .2f)); drawRect(Color(0xFFFFF4D0), Offset(lx + lw * .33f, u * .72f), Size(lw * .34f, u * .06f), alpha = if (dark) .9f else .6f)
        drawPath(Path().apply { moveTo(lx + lw * .33f, u * .78f); lineTo(lx + lw * .67f, u * .78f); lineTo(lx + lw * .9f, u * 3f); lineTo(lx + lw * .1f, u * 3f); close() }, Color(0xFFFFF4D0), alpha = if (dark) .08f else .05f); lx += lw }
    val fy = u * (JetRules.FLOOR + JetRules.ME); drawRect(dim(Color(0xFF4A5060)), Offset(0f, fy), Size(size.width, size.height - fy))
    val sw = u * .6f; var sx = -(x * u) % (sw * 2) - sw * 2
    while (sx < size.width + sw) { drawPath(Path().apply { moveTo(sx, fy); lineTo(sx + sw, fy); lineTo(sx + sw * .7f, fy + u * .18f); lineTo(sx - sw * .3f, fy + u * .18f); close() }, dim(Color(0xFFFFC83A))); sx += sw * 2 }
    drawRect(Color(0xFF1E2230), Offset(0f, fy + u * .18f), Size(size.width, u * .05f), alpha = .6f)
    val gw = u * 1.2f; var gx = -(x * u) % gw - gw; while (gx < size.width + gw) { drawLine(Color.Black, Offset(gx, fy + u * .25f), Offset(gx, size.height), u * .03f, alpha = .25f); gx += gw }
}

/** A zapper: two metal posts and a crackling bolt between them. */
private fun DrawScope.drawJetZapper(a: Offset, b: Offset, u: Float, t: Float, id: Int) {
    val d = b - a; val len = d.getDistance(); val n = Offset(-d.y / len, d.x / len)
    drawLine(Color(0xFF7FE3FF), a, b, u * .34f, StrokeCap.Round, alpha = .22f)
    for (layer in 0..1) { val p = Path(); val steps = 12
        for (k in 0..steps) { val f = k / steps.toFloat(); val j = if (k == 0 || k == steps) 0f else sin(t * 40f + k * 2.1f + layer * 3f + id) * u * .13f * (1f - abs(f - .5f))
            val q = a + d * f + n * j; if (k == 0) p.moveTo(q.x, q.y) else p.lineTo(q.x, q.y) }
        drawPath(p, if (layer == 0) Color(0xFFBFF6FF) else Color.White, style = Stroke(u * (if (layer == 0) .1f else .04f))) }
    for (e in listOf(a, b)) { drawCircle(Color(0xFF7FE3FF), u * .42f, e, alpha = .25f + .1f * sin(t * 12f)); drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFE8ECF4), Color(0xFF8A94A8), Color(0xFF4A5060)), e - Offset(u * .08f, u * .08f), u * .3f), u * .26f, e); drawCircle(Color(0xFFFFD25C), u * .08f, e) }
}

private fun DrawScope.drawJetCoin(c: Offset, r: Float, t: Float) {
    val w = abs(cos(t * 2.4f)).coerceAtLeast(.18f)
    scale(w, 1f, c) { drawCircle(Color(0xFFB07A10), r, c + Offset(r * .08f, r * .08f)); drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFFFF4B0), Color(0xFFFFC83A), Color(0xFFD9961A)), c - Offset(r * .3f, r * .3f), r * 1.3f), r, c); drawCircle(Color(0xFFFFF4B0), r * .62f, c, style = Stroke(r * .12f), alpha = .8f) }
}

private fun DrawScope.drawJetPickup(kind: Int, c: Offset, r: Float, t: Float) {
    drawCircle(SafeBrush.radialGradient(listOf(Color.White.copy(alpha = .5f), Color.Transparent), c, r * 2f), r * 2f, c)
    when (kind) {
        JetRules.SHIELD -> { drawCircle(Color(0xFF7FD3FF), r, c, alpha = .45f); drawCircle(Color.White, r, c, style = Stroke(r * .12f)); drawCircle(Color.White, r * .25f, c - Offset(r * .35f, r * .35f), alpha = .8f) }
        JetRules.MAGNET -> { drawArc(Color(0xFFE53935), 0f, 180f, false, c - Offset(r * .7f, r * .9f), Size(r * 1.4f, r * 1.4f), style = Stroke(r * .45f)); drawRect(Color(0xFFE8ECF4), c + Offset(-r * .92f, -r * .7f), Size(r * .45f, r * .4f)); drawRect(Color(0xFFE8ECF4), c + Offset(r * .47f, -r * .7f), Size(r * .45f, r * .4f)) }
        else -> { val col = if (kind == JetRules.SUIT) Color(0xFF9D6BFF) else Color(0xFFFF8A3D)
            drawRoundRect(lerp(col, Color.Black, .3f), c - Offset(r, r) + Offset(r * .1f, r * .1f), Size(r * 2, r * 2), CornerRadius(r * .3f)); drawRoundRect(col, c - Offset(r, r), Size(r * 2, r * 2), CornerRadius(r * .3f))
            drawRoundRect(Color.White, c - Offset(r * .8f, r * .8f), Size(r * 1.6f, r * 1.6f), CornerRadius(r * .2f), style = Stroke(r * .08f), alpha = .6f)
            if (kind == JetRules.SUIT) { drawLine(Color.White, c - Offset(0f, r * .55f), c + Offset(0f, r * .55f), r * .16f); drawPath(Path().apply { moveTo(c.x, c.y - r * .7f); lineTo(c.x + r * .3f, c.y - r * .3f); lineTo(c.x - r * .3f, c.y - r * .3f); close() }, Color.White); drawPath(Path().apply { moveTo(c.x, c.y + r * .7f); lineTo(c.x + r * .3f, c.y + r * .3f); lineTo(c.x - r * .3f, c.y + r * .3f); close() }, Color.White) }
            else { drawRoundRect(Color.White, c - Offset(r * .4f, r * .55f), Size(r * .8f, r * .55f), CornerRadius(r * .1f)); drawLine(Color.White, c + Offset(-r * .25f, 0f), c + Offset(-r * .45f, r * .6f), r * .14f); drawLine(Color.White, c + Offset(r * .25f, 0f), c + Offset(r * .45f, r * .6f), r * .14f) } }
    }
}

private fun DrawScope.drawJetWarning(c: Offset, r: Float, blink: Float, locked: Boolean) {
    val p = Path().apply { moveTo(c.x, c.y - r); lineTo(c.x + r * .95f, c.y + r * .75f); lineTo(c.x - r * .95f, c.y + r * .75f); close() }
    drawPath(p, if (locked) Color(0xFFFF3B3B) else Color(0xFFFFB020), alpha = blink); drawPath(p, Color.White, style = Stroke(r * .1f), alpha = blink)
    drawLine(Color.White, c - Offset(0f, r * .45f), c + Offset(0f, r * .2f), r * .16f, StrokeCap.Round, alpha = blink); drawCircle(Color.White, r * .09f, c + Offset(0f, r * .48f), alpha = blink)
}

private fun DrawScope.drawJetMissile(c: Offset, r: Float, t: Float) {
    drawPath(Path().apply { moveTo(c.x + r * 1.1f, c.y); lineTo(c.x + r * 2.4f, c.y - r * .25f); lineTo(c.x + r * 2.4f, c.y + r * .25f); close() }, Color(0xFFFFC83A), alpha = .8f + .2f * sin(t * 40f))
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFF4F4F8), Color(0xFFB8BCC8)), c.y - r * .32f, c.y + r * .32f), Offset(c.x - r * .6f, c.y - r * .32f), Size(r * 1.7f, r * .64f), CornerRadius(r * .3f))
    drawPath(Path().apply { moveTo(c.x - r * 1.1f, c.y); lineTo(c.x - r * .5f, c.y - r * .34f); lineTo(c.x - r * .5f, c.y + r * .34f); close() }, Color(0xFFE53935))
    drawPath(Path().apply { moveTo(c.x + r * .7f, c.y - r * .3f); lineTo(c.x + r * 1.15f, c.y - r * .62f); lineTo(c.x + r * 1.1f, c.y - r * .3f); close() }, Color(0xFFE53935)); drawPath(Path().apply { moveTo(c.x + r * .7f, c.y + r * .3f); lineTo(c.x + r * 1.15f, c.y + r * .62f); lineTo(c.x + r * 1.1f, c.y + r * .3f); close() }, Color(0xFFE53935))
}

/** The runner: a little pilot in an orange suit with a jetpack, or riding the gravity suit or the hop mech. */
private fun DrawScope.drawJetRunner(c: Offset, u: Float, s: JetState, v: JetView, alpha: Float) {
    val r = u * JetRules.ME * 1.25f; val onFloor = s.y >= JetRules.FLOOR - .05f
    if (s.ride == JetRules.MECH) {
        // Big friendly mech: legs, a cabin, the pilot's head in its glass.
        val hop = !onFloor
        for (k in listOf(-1f, 1f)) { val sw = if (hop) .3f * k else sin(v.time * 9f) * .35f * k; drawLine(Color(0xFF5A6070), c + Offset(k * r * .5f, r * .6f), c + Offset(k * r * .5f + sw * r, r * 1.6f), r * .3f, StrokeCap.Round, alpha = alpha); drawRoundRect(Color(0xFF3A3F4E), c + Offset(k * r * .5f + sw * r - r * .3f, r * 1.5f), Size(r * .6f, r * .22f), CornerRadius(r * .1f), alpha = alpha) }
        drawRoundRect(Color(0xFFFF8A3D), c - Offset(r * 1.1f, r * .9f), Size(r * 2.2f, r * 1.6f), CornerRadius(r * .4f), alpha = alpha); drawRoundRect(Color(0xFFBFE8FF), c - Offset(r * .6f, r * .7f), Size(r * 1.2f, r * .8f), CornerRadius(r * .3f), alpha = alpha * .9f)
        drawCircle(Color(0xFFFFD3A8), r * .3f, c - Offset(0f, r * .3f), alpha = alpha); return
    }
    val up = if (s.ride == JetRules.SUIT && s.flip) -1f else 1f
    scale(1f, up, c) {
        val suit = if (s.ride == JetRules.SUIT) Color(0xFF9D6BFF) else Color(0xFFFF8A3D)
        if (s.shield) drawCircle(Color(0xFF7FD3FF), r * 1.7f, c, alpha = .25f + .1f * sin(v.time * 6f))
        if (s.magnet > 0f) drawCircle(Color(0xFFE53935), r * 1.9f, c, style = Stroke(r * .08f), alpha = .4f)
        // Jetpack, then flame.
        drawRoundRect(Color(0xFF8A94A8), c + Offset(-r * 1.05f, -r * .55f), Size(r * .55f, r * 1.1f), CornerRadius(r * .2f), alpha = alpha); drawRoundRect(Color(0xFFE53935), c + Offset(-r * 1.05f, -r * .55f), Size(r * .55f, r * .25f), CornerRadius(r * .1f), alpha = alpha)
        if (v.thrust > .05f) { val fl = r * (.6f + .5f * v.thrust + .15f * sin(v.time * 50f)); drawPath(Path().apply { moveTo(c.x - r * 1.0f, c.y + r * .55f); lineTo(c.x - r * .55f, c.y + r * .55f); lineTo(c.x - r * .78f, c.y + r * .55f + fl); close() }, Color(0xFFFFA63A), alpha = alpha * v.thrust); drawPath(Path().apply { moveTo(c.x - r * .92f, c.y + r * .55f); lineTo(c.x - r * .63f, c.y + r * .55f); lineTo(c.x - r * .78f, c.y + r * .55f + fl * .6f); close() }, Color(0xFFFFF0A0), alpha = alpha * v.thrust) }
        // Draw the far limbs first. The planted boot rests exactly on the lab floor.
        val phase = v.time * 18f
        val grounded = onFloor || (up < 0f && s.y <= JetRules.CEIL + .05f)
        val stride = if (grounded) sin(phase) else -0.45f
        val boot = Color(0xFF27283E)
        val trim = lerp(suit, Color.Black, .28f)
        fun joint(x: Float, y: Float) = c + Offset(x * r, y * r)
        fun segment(a: Offset, b: Offset, shade: Color, w: Float) =
            drawLine(shade, a, b, r * w, StrokeCap.Round, alpha = alpha)
        for (side in -1..1 step 2) {
            val step = stride * side
            val lift = if (grounded) max(0f, cos(phase) * side) * .32f else .12f + side * .095f
            val hip = joint(side * .13f, .18f)
            val knee = joint(.2f + .23f * step, .44f - lift * .6f)
            val ankle = joint(.42f * step - if (grounded) 0f else .28f, .68f - lift)
            val trouser = if (side < 0) trim else suit
            segment(hip, knee, trouser, .28f)
            segment(knee, ankle, trouser, .24f)
            segment(ankle, ankle + Offset(.19f * r, 0f), boot, .24f)
        }
        val reach = if (grounded) .36f * stride else -.3f
        segment(joint(.06f, -.34f), joint(.48f + reach, -.06f), trim, .26f)
        drawRoundRect(suit, joint(-.5f, -.63f), Size(r, r * 1.05f), CornerRadius(r * .28f), alpha = alpha)
        segment(joint(-.38f, .17f), joint(.39f, .17f), boot, .14f)
        val tilt = if (grounded) -.02f * cos(2f * phase) else (s.vy * .011f).coerceIn(-.13f, .13f)
        val helmet = joint(.12f, -.91f + tilt)
        drawCircle(boot, .59f * r, helmet, alpha = alpha)
        drawCircle(suit, .51f * r, helmet, alpha = alpha)
        drawRoundRect(boot, helmet + Offset(-.13f * r, -.26f * r), Size(.78f * r, .55f * r), CornerRadius(.18f * r), alpha = alpha)
        segment(helmet + Offset(.04f * r, -.09f * r), helmet + Offset(.45f * r, -.09f * r), Color(0xFF75E3FC), .18f)
        drawCircle(Color.White, .085f * r, helmet + Offset(.35f * r, -.13f * r), alpha = alpha)
        val elbow = joint(-.12f - reach, -.07f)
        val hand = joint(.22f - reach, -.17f - .18f * v.thrust)
        segment(joint(-.1f, -.41f), elbow, trim, .31f)
        segment(elbow, hand, Color(0xFFFFD78C), .25f)
        drawCircle(boot, .17f * r, hand, alpha = alpha)
    }
}

/** The distance bar along the top in a level, with the finish flag. */
private fun DrawScope.drawJetHud(r: JetRun, u: Float, ink: TextMeasurer, endless: Boolean, level: Int, lab: JetLab) {
    if (endless) return
    val goal = JetRules.goal(level); val k = (r.state.x / goal).coerceIn(0f, 1f); val w = size.width * .5f; val x0 = size.width / 2 - w / 2; val y = u * .38f
    drawRoundRect(Color.Black.copy(alpha = .35f), Offset(x0, y - u * .1f), Size(w, u * .2f), CornerRadius(u * .1f)); drawRoundRect(lab.glow, Offset(x0, y - u * .1f), Size(w * k, u * .2f), CornerRadius(u * .1f))
    drawCircle(Color(0xFFFF8A3D), u * .17f, Offset(x0 + w * k, y)); drawRect(Color.White, Offset(x0 + w, y - u * .3f), Size(u * .3f, u * .2f))
}

/** Before a run: the three missions on the go, on a cream card. */
private fun DrawScope.drawJetMissions(p: JetPurse, s: JetState, ink: TextMeasurer) {
    val w = min(size.width * .86f, size.height * 1.1f); val lh = min(size.height * .065f, w * .1f); val h = lh * 4.4f; val x0 = size.width / 2 - w / 2; val y0 = size.height * .16f
    drawRoundRect(Color.Black.copy(alpha = .25f), Offset(x0 + lh * .1f, y0 + lh * .15f), Size(w, h), CornerRadius(lh * .5f)); drawRoundRect(Look.Cream, Offset(x0, y0), Size(w, h), CornerRadius(lh * .5f))
    val dp = lh / density
    boardWords(ink, "Missions  ·  ${p.coins} coins", Offset(x0 + w / 2, y0 + lh * .65f), dp * .42f, Look.Ink)
    for ((row, k) in active(p).withIndex()) { val m = JetMissions[k]; val need = m.need(p.steps[k]); val y = y0 + lh * (1.6f + row * 1.0f)
        drawCircle(Color(0xFFFFC83A), lh * .2f, Offset(x0 + lh * .6f, y)); boardWords(ink, "${row + 1}", Offset(x0 + lh * .6f, y), dp * .26f, Look.Ink)
        boardWords(ink, m.words(need), Offset(x0 + lh * 1.05f, y), dp * .32f, Look.InkSoft, FontWeight.Bold, align = 0f) }
}

// ==================== COVER AND GUIDE ====================

private fun DrawScope.drawJetDemo(t: Float, x: Float, y: Float, hold: Boolean, things: List<JetThing>, missile: JetMissile? = null, ride: Int = 0, flip: Boolean = false) {
    val u = size.height / JetRules.H; val me = size.width * .26f; fun at(px: Float, py: Float) = Offset(me + (px - x) * u, py * u)
    drawJetLab(JetLabs[0], x, u, Look.dark, t)
    for (th in things) when (th.kind) { JetRules.ZAPPER -> drawJetZapper(at(th.x, th.y), at(th.x2, th.y2), u, t, th.id); JetRules.COIN -> drawJetCoin(at(th.x, th.y), u * .22f, t + th.id * .3f); else -> drawJetPickup(th.kind, at(th.x, th.y), u * .4f, t) }
    if (missile != null) { if (missile.t < 0f) drawJetWarning(Offset(size.width - u * .6f, missile.y * u), u * .42f, 1f, false) else drawJetMissile(at(x + JetRules.START - missile.t * 14f, missile.y), u * .5f, t) }
    val v = JetView().also { it.thrust = if (hold) 1f else 0f; it.time = t }
    drawJetRunner(at(x, y), u, JetState(y = y, ride = ride, flip = flip), v, 1f)
}

private val JetDemoThings = listOf(JetThing(JetRules.ZAPPER, 6f, 2f, 6f, 4.6f, id = 1), JetThing(JetRules.ZAPPER, 9.5f, 6f, 11.5f, 7.6f, id = 2)) + List(7) { JetThing(JetRules.COIN, 3f + it * .55f, 6.4f - sin(it * .5f) * .8f, id = 10 + it) }

internal val JetpackDashCover: DrawScope.(TextMeasurer) -> Unit = { _ -> drawJetDemo(0f, 2.2f, 5f, true, JetDemoThings + JetThing(JetRules.SHIELD, 8f, 3.5f, id = 30)) }

internal val JetpackDashGuide = arcadeGuide(
    GuidePage("Hold to fly", "Hold anywhere to fire the jetpack and rise. Let go and you drop.", 3f) { t, _ ->
        val k = (t % 3f) / 3f; val hold = k < .5f; val y = if (hold) 9.25f - k * 2f * 5f else 4.25f + (k - .5f) * 2f * 5f
        drawJetDemo(t, t * 3f, y, hold, emptyList()); drawFinger(Offset(size.width * .75f, size.height * .7f), size.width * .14f, 1f, hold)
    },
    GuidePage("Dodge the zappers", "Zappers hang between two posts, and some turn. Fly round them and grab the coins.", 3f) { t, _ -> drawJetDemo(t, 1f + t * 1.3f, 6.2f - sin(t * 1.1f) * .6f, sin(t * 3f) > 0f, JetDemoThings) },
    GuidePage("Missiles warn first", "A red sign at the edge means a missile is coming at that height. Move away from it.", 3f) { t, _ -> val k = t % 3f; drawJetDemo(t, t, 5f - (if (k > 1.2f) (k - 1.2f) * 2f else 0f), k > 1.2f, emptyList(), JetMissile(5f, k - 1.25f, 1)) },
    GuidePage("Gadgets and machines", "A bubble takes a hit, a magnet pulls coins in, and machines change how you fly.", 3f) { t, _ ->
        drawJetDemo(t, 2f, if (t % 3f < 1.5f) 9.25f else 1.25f, false, listOf(JetThing(JetRules.SHIELD, 4f, 3f, id = 1), JetThing(JetRules.MAGNET, 5.5f, 5f, id = 2), JetThing(JetRules.MECH, 7f, 3.6f, id = 3)), ride = JetRules.SUIT, flip = t % 3f >= 1.5f)
    }
)

/** Waits on the screen's own frames rather than a timer thread, so it keeps pace with the game and never races drawing. */
private suspend fun jetWait(ms: Long) { val t0 = withFrameMillis { it }; while (withFrameMillis { it } - t0 < ms) Unit }
