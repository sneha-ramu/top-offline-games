package com.topgames.ui.games

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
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
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random

private const val GARAGE = "hill_climb_buggy__garage"

/** What the picture needs besides the drive itself: the camera, dust, the driver's nodding head. */
private class HillView {
    var camX = 0f; var camY = 0f; var fresh = true; var ahead = 0f; var zoom = 1f
    var bobX = 0f; var bobY = 0f; var bobVX = 0f; var bobVY = 0f; var lastVX = 0f; var lastVY = 0f
    val dust = Motes(); val path = Path(); val ground = Path(); val edge = Path()
    var since = 0f; var flagUp = HashMap<Int, Float>(); var needle = 1f; var puff = 0f

    fun step(d: HillDrive, dt: Float, dark: Boolean, reduced: Boolean = false) {
        if (dt <= 0f) return
        val want = d.x + .6f + (d.speed * .22f).coerceIn(-.6f, 3.2f); // Preview the landing slope at speed, without letting short bumps shake the horizon.
        val preview = (d.speed * .20f).coerceIn(0f, 3.6f)
        val ground = d.road.height(d.x + 1.5f) * .58f + d.road.height(d.x + 1.5f + preview) * .42f
        val wantY = ground * .62f + (d.car.y + .9f) * .38f; val wantZoom = if (reduced) 1f else 1f - (d.speed / 60f).coerceIn(0f, .20f) - (d.inAir * .05f).coerceAtMost(.08f)
        if (fresh) { camX = want; camY = wantY; fresh = false; lastVX = d.car.vx; lastVY = d.car.vy } else { camX += (want - camX) * (1 - kotlin.math.exp(-5.5f * dt)); camY += (wantY - camY) * (1 - kotlin.math.exp(-5f * dt)); zoom += (wantZoom - zoom) * (1 - kotlin.math.exp(-1.6f * dt)) }
        // The head hangs on a soft spring and lags behind every push.
        val ax = (d.car.vx - lastVX) / dt; val ay = (d.car.vy - lastVY) / dt; lastVX = d.car.vx; lastVY = d.car.vy
        bobVX += (-ax * .55f - bobX * 260f - bobVX * 15f) * dt; bobVY += (-ay * .42f - bobY * 300f - bobVY * 15f) * dt
        bobX = (bobX + bobVX * dt).coerceIn(-.10f, .10f); bobY = (bobY + bobVY * dt).coerceIn(-.10f, .08f)
        needle += (d.fuel - needle) * (1 - kotlin.math.exp(-9f * dt))
        for (k in (d.flag - 1)..d.flag) if (k > 0) flagUp[k] = ((flagUp[k] ?: 0f) + dt * 2.6f).coerceAtMost(1f)
        val ink = hillInk(d.start.land, dark); val rng = dust.rng
        for (w in listOf(d.rear, d.nose)) if (w.touching) {
            val slip = abs(w.spin * w.r - d.car.vx); if (slip > 1.2f && rng.nextFloat() < dt * 34f || d.speed > 5f && rng.nextFloat() < dt * d.speed * .9f)
                dust.add(w.x - .1f, w.y + w.r * .9f, d.car.vx * .25f - rng.nextFloat() * 1.6f * if (slip > 1.2f) 1.6f else 1f, -.5f - rng.nextFloat() * 1.3f, .06f + rng.nextFloat() * .09f, .45f + rng.nextFloat() * .4f, lerp(ink.band, Color.White, .25f + .3f * rng.nextFloat()), .9f, .28f)
        }
        puff += dt * (3f + 5f * d.driving); if (puff > 1f) { puff = 0f; val k = floatArrayOf(-1.36f, -.42f); dust.add(d.car.worldX(k[0], k[1]), d.car.worldY(k[0], k[1]), d.car.vx * .5f - .6f, -.5f, .03f + .05f * rng.nextFloat(), .5f, Color.White.copy(alpha = .38f), -.8f, .22f) }
        dust.step(dt)
    }
}

@Composable
internal fun HillBuggyGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { HillBuggyBoard(game, state, store, endless) }
}

@Composable
private fun HillBuggyBoard(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    var garage by remember(session) { mutableStateOf(decodeSavedGame(store.loadGameJson(GARAGE), HillGarage.serializer()) ?: HillGarage()) }
    val saved = rememberSavedGame<HillState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.car in Hill.Cars.indices && it.land in Hill.Lands.indices }
    fun fresh() = Hill.new(level, endless, garage.car.takeIf { it in Hill.openCars(level) } ?: 0, garage.land.takeIf { it in Hill.openLands(level) } ?: 0, Random.nextInt(1, 1_000_000))
    var drive by remember(session) { mutableStateOf(HillDrive(saved ?: fresh(), garage)) }
    val clock = remember(session) { GameClock() }; val view = remember(session) { HillView().also { it.needle = drive.fuel } }; val sparks = remember(session) { Sparks() }
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer(); val dark = Look.dark

    var finished by remember(session) { mutableStateOf(false) }
    var metres by remember(session) { mutableIntStateOf(drive.metres) }
    var purse by remember(session) { mutableIntStateOf(garage.coins) }
    var tick by remember(session) { mutableIntStateOf(0) }
    var open by remember(session) { mutableStateOf(false) }
    var cheer by remember(session) { mutableStateOf<String?>(null) }
    var gas by remember(session) { mutableStateOf(false) }; var brake by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { tick; drive.toState() }
    fun keepGarage() = store.saveGameJson(GARAGE, session, GameSaveJson.encodeToString(HillGarage.serializer(), garage))
    fun settle() { garage = garage.copy(coins = purse); keepGarage(); tick++ }
    DisposableEffect(session) { onDispose { garage = garage.copy(coins = purse); keepGarage() } }
    fun shout(s: String) { scope.launch { cheer = s; delay(1100); if (cheer == s) cheer = null } }
    fun restart(s: HillState) { drive = HillDrive(s, garage); view.fresh = true; view.needle = drive.fuel; view.flagUp.clear(); view.dust.clear(); metres = drive.metres; gas = false; brake = false; clock.pause(); tick++ }

    var sinceSave by remember(session) { mutableFloatStateOf(0f) }
    var streak by remember(session) { mutableIntStateOf(0) }; var streakAt by remember(session) { mutableFloatStateOf(0f) }
    fun react() {
        for (e in drive.events) when (e) {
            HillEvent.COIN, HillEvent.GEM -> {
                purse += if (e == HillEvent.GEM) 10 else 1; streak = if (clock.time - streakAt < .8f) (streak + 1).coerceAtMost(9) else 0; streakAt = clock.time
                if (e == HillEvent.GEM) store.playClip("arcade_gem.wav", 0, .9f) else store.playClip("arcade_coin.wav", listOf(0, 0, 2, 2, 4, 4, 5, 7, 7, 9)[streak], .55f)
                drive.lastCoin?.let { c -> repeat(if (c.gem) 12 else 6) { val a = view.dust.rng.nextFloat() * 6.28f; val v = 1.2f + view.dust.rng.nextFloat() * 2f; view.dust.add(c.x, c.y, kotlin.math.cos(a) * v + drive.speed * .5f, sin(a) * v, .05f, .4f, if (c.gem) Color(0xFF9BF2FF) else Color(0xFFFFE58A), 3f, -.05f) } }
            }
            HillEvent.FUEL -> { store.playClip("arcade_fuel.wav", 0, .9f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); shout("Tank full!") }
            HillEvent.FLAG -> { store.playClip("arcade_flag.wav"); store.playClip("marimba_win_note.wav", 0, .55f) }
            HillEvent.THUD -> { store.playClip("arcade_bump.wav", -2, (.35f + drive.thud * .6f).coerceAtMost(1f)); if (drive.thud > .55f) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                if (drive.thud > .95f && drive.downFor < 0f) shout("Big jump!"); for (w in listOf(drive.rear, drive.nose)) repeat(5) { val r = view.dust.rng; view.dust.add(w.x, w.y + w.r, drive.speed * .4f + (r.nextFloat() - .5f) * 4f, -r.nextFloat() * 1.8f, .09f + r.nextFloat() * .10f, .6f, lerp(hillInk(drive.start.land, dark).band, Color.White, .4f), 1.6f, .3f) } }
            HillEvent.BUMP -> { store.playClip("arcade_bump.wav", 3); store.playEffect(FoleyEffect.WOOD_THUD); haptic.performHapticFeedback(HapticFeedbackType.LongPress); shout("Oops, head first!"); if (endless) { finished = true; settle() } }
            HillEvent.EMPTY -> { store.playEffect(FoleyEffect.SUGAR_NO); shout(if (endless) "Out of fuel" else "A friend brings fuel"); if (endless) { finished = true; settle() } }
            HillEvent.BACK -> { view.fresh = true; view.needle = drive.fuel; view.dust.clear(); gas = false; brake = false; metres = drive.metres; tick++; clock.pause() }
            HillEvent.GOAL -> { finished = true; settle(); shout("You made it!"); store.playEffect(FoleyEffect.SUGAR_SPECIAL); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                scope.launch { delay(1500); store.recordVaultWin(game, drive.metres + drive.coins * 2, "Level $level done!", Hill.stars(drive.toState())) } }
            HillEvent.OVER -> { val best = garage.best[drive.start.land] ?: 0; val m = drive.metres; store.updateVaultBestScore(game, m)
                if (m > best) { garage = garage.copy(best = garage.best + (drive.start.land to m)); keepGarage() }
                scope.launch { delay(350); store.recordVaultLoss(game, if (m > best && best > 0) "A new best drive!" else "What a drive!", "$m metres and ${drive.coins} coins." + if (best > m) " Your best here is $best." else " Spend your coins in the garage.") } }
        }
        drive.events.clear()
    }
    RunClock(clock, alive = state.activeOutcome == null && !open, onFrame = { dt ->
        react(); view.step(drive, dt, dark, state.config.reduceMotion); if (drive.metres != metres) metres = drive.metres
        sinceSave += dt; if (sinceSave > 1.5f && !finished) { sinceSave = 0f; settle() }
    }, onPause = { gas = false; brake = false; if (!finished) settle() }) { drive.step(gas, brake) }

    val goal = Hill.goal(level); val land = drive.land.name
    ArcadeTable(
        top = { m, wide ->
            val best = garage.best[drive.start.land] ?: 0
            if (endless) GoalCard(m, if (wide) land else "$land  ·  Best ${grouped(max(best, metres))} m", "${grouped(metres)} m", if (best > 0) metres / best.toFloat() else null, grouped(purse), "coins")
            else GoalCard(m, if (wide) land else "Level $level  ·  $land", if (wide) "$metres / $goal m" else "$metres of $goal m", metres / goal.toFloat(), grouped(purse), "coins")
        },
        tools = { m, wide ->
            ToolGrid(m, wide,
                { ToolTile(it, Icons.Rounded.Garage, "Garage", ready = !finished) { clock.pause(); gas = false; brake = false; settle(); open = true; store.playTap() } },
                { if (endless) ToolTile(it, Icons.Rounded.Replay, "Start again", ready = !finished) { store.playTap(); settle(); val b = garage.best[drive.start.land] ?: 0; if (drive.metres > b) { garage = garage.copy(best = garage.best + (drive.start.land to drive.metres)); store.updateVaultBestScore(game, drive.metres) }; keepGarage(); restart(fresh()) }
                  else ToolTile(it, Icons.Rounded.Flag, "To the flag", ready = !finished) { drive.backToFlag(); react(); store.playClip("arcade_flag.wav") } },
                { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !finished) })
        }
    ) { wide ->
        val shape = RoundedCornerShape(28.dp)
        fun press(id: Boolean, on: Boolean) { if (on) { if (finished) return; clock.go() }; if (id) gas = on else brake = on }
        BoxWithConstraints(Modifier.fillMaxSize().clip(shape).border(3.dp, Look.Cream, shape)
            .arcadeKeys { k, down -> when (k) { in RightKeys, in UpKeys -> { if (down != gas) press(true, down); true }; in LeftKeys, in DownKeys -> { if (down != brake) press(false, down); true }; Key.Spacebar -> { if (down) clock.go(); true }; else -> false } }
        ) {
            Canvas(Modifier.fillMaxSize().semantics { contentDescription = "Hills with your ${drive.spec.name}. $metres metres driven. Hold the right side for gas, the left side to brake" }) {
                clock.frame; drawHills(drive, view, clock, dark, wide, gas, brake, ink, garage)
            }
            // Track each finger at its current position. One thumb can move between pedals.
            Row(Modifier.fillMaxSize().pointerInput(session) {
                try {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            val left = event.changes.any { it.pressed && it.position.x < size.width * .5f }
                            val right = event.changes.any { it.pressed && it.position.x >= size.width * .5f }
                            if ((left && !brake) || (right && !gas)) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            if (left != brake) press(false, left)
                            if (right != gas) press(true, right)
                            event.changes.forEach { it.consume() }
                        }
                    }
                } finally {
                    brake = false
                    gas = false
                }
            }) {
                Box(Modifier.weight(1f).fillMaxHeight().semantics { contentDescription = "Brake" })
                Box(Modifier.weight(1f).fillMaxHeight().semantics { contentDescription = "Gas" })
            }
            val gasDown by animateFloatAsState(if (gas) 1f else 0f, spring(stiffness = 1400f)); val brakeDown by animateFloatAsState(if (brake) 1f else 0f, spring(stiffness = 1400f))
            val ph = minOf(108.dp, maxHeight * .22f); val pw = ph * .78f
            Column(Modifier.align(Alignment.BottomStart).padding(start = 18.dp, bottom = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) { Canvas(Modifier.size(pw, ph)) { drawHillPedal(false, brakeDown) }; PedalName("Brake") }
            Column(Modifier.align(Alignment.BottomEnd).padding(end = 18.dp, bottom = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) { Canvas(Modifier.size(pw, ph)) { drawHillPedal(true, gasDown) }; PedalName("Gas") }
            StartCard(clock, "Hold to drive", "Gas on right · Slide left to brake", show = !open && !finished, at = Alignment.TopCenter, modifier = Modifier.padding(top = 34.dp))
        }
        Box(Modifier.align(Alignment.TopCenter).padding(top = 84.dp)) { Cheer(cheer) }
    }
    if (open) HillGarageCard(garage, level, endless, drive.start.car, drive.start.land, store,
            onBuy = { car, what -> Hill.buy(garage, car, what)?.let { garage = it; purse = it.coins; keepGarage(); store.playChipClink(); store.playEffect(FoleyEffect.SUGAR_POP, it.up(car, what)) } ?: store.playEffect(FoleyEffect.SUGAR_NO) },
            onClose = { car, newLand -> open = false; garage = garage.copy(car = car, land = if (endless) newLand else garage.land); keepGarage(); store.playTap()
                restart(if (endless && newLand != drive.start.land) fresh() else drive.toState().copy(car = car)) })
}

@Composable
private fun PedalName(s: String) = Surface(Modifier.padding(top = 4.dp), shape = CircleShape, color = Look.Cream, contentColor = Look.Ink) { Text(s, Modifier.padding(horizontal = 10.dp, vertical = 1.dp), fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.Black) }

private fun DrawScope.drawHills(d: HillDrive, v: HillView, clock: GameClock, dark: Boolean, wide: Boolean, gas: Boolean, brake: Boolean, ink: TextMeasurer, garage: HillGarage) {
    if (v.fresh) v.step(d, 1e-4f, dark)
    val w = size.width; val h = size.height; val m = (if (wide) w / 17.5f else w / 10.4f) * v.zoom; val k = hillInk(d.start.land, dark); val b = clock.blend; val t = clock.time
    val ox = w * (if (wide) .36f else .40f); val oy = h * (if (wide) .64f else .60f); val path = v.path
    fun px(x: Float) = ox + (x - v.camX) * m
    fun py(y: Float) = oy + (y - v.camY) * m
    drawHillSky(d.start.land, dark, v.camX, m, t, -v.camY * m, oy + m * .3f, path)
    val left = v.camX - ox / m - 1.5f; val right = v.camX + (w - ox) / m + 1.5f; val road = d.road

    // Things behind the road, then the road, so they stand in the grass.
    for (i in hillThingsIn(left - 2f, right + 2f)) if (hillThingHere(i, road)) { val x = hillThingX(i); drawHillThing(d.start.land, k, i, Offset(px(x), py(road.height(x)) + m * .06f), m, t, path) }
    d.goal?.let { g -> if (g in left - 3f..right + 3f) drawHillFinish(Offset(px(g + .8f), py(road.height(g + .8f))), m, t) }
    var f = max(1, ((left - 4f) / Hill.FLAG_GAP).toInt()); while (d.flagX(f) < right + 1f) { val x = d.flagX(f); if (d.goal == null || x < d.goal - 6f) drawHillFlag(Offset(px(x), py(road.height(x))), m * .8f, if (f < d.flag - 1) 1f else if (f <= d.flag) (v.flagUp[f] ?: (if (clock.ran) 0f else 1f)) else 0f, t + f, path, if (f <= d.flag) Color(0xFF4CC36B) else Color(0xFFFF5D6C)); f++ }

    v.ground.rewind(); val dx = HillRoad.DX; var x = kotlin.math.floor(left / dx) * dx; v.ground.moveTo(px(x), h + 10f); while (x < right + dx) { v.ground.lineTo(px(x), py(road.height(x))); x += dx }; v.ground.lineTo(px(x), h + 10f); v.ground.close()
    drawPath(v.ground, Brush.verticalGradient(listOf(k.soil, lerp(k.soil, k.deep, .6f), k.deep), oy - m * 1.5f, oy + m * 6f))
    // Layers, stones and roots in the earth follow the road.
    for ((deep, thick, al) in listOf(Triple(1.25f, .22f, .55f), Triple(2.5f, .34f, .38f), Triple(4.0f, .42f, .26f))) {
        v.edge.rewind(); x = kotlin.math.floor(left / .8f) * .8f; var first = true
        while (x < right + .8f) { val y = road.height(x) * .85f + v.camY * .15f + deep + .12f * sin(x * .9f + deep * 4f); if (first) v.edge.moveTo(px(x), py(y)) else v.edge.lineTo(px(x), py(y)); first = false; x += .8f }
        drawPath(v.edge, k.band.copy(alpha = al), style = Stroke(thick * m, join = StrokeJoin.Round))
    }
    for (i in kotlin.math.floor(left / .9f).toInt()..kotlin.math.floor(right / .9f).toInt()) { val q = scatter(i, 51); if (q < .52f) continue; val sx = i * .9f + scatter(i, 52); val y = road.height(sx) + .65f + 5.2f * scatter(i, 53); val r = m * (.07f + .13f * scatter(i, 54)); val o = Offset(px(sx), py(y))
        drawOval(lerp(k.deep, Color.Black, .25f), o + Offset(-r * 1.25f, -r * .66f), Size(r * 2.5f, r * 1.7f)); drawOval(Brush.verticalGradient(listOf(lerp(k.band, Color.White, .35f), lerp(k.band, k.deep, .35f)), o.y - r, o.y + r), o + Offset(-r * 1.2f, -r * .8f), Size(r * 2.4f, r * 1.55f)) }
    // The turf: a thick soft carpet with a ragged lower edge and a light rim.
    val e = v.edge; e.rewind(); x = kotlin.math.floor(left / dx) * dx; e.moveTo(px(x), py(road.height(x))); val x0 = x; while (x < right + dx) { e.lineTo(px(x), py(road.height(x))); x += dx }
    while (x > x0) { e.lineTo(px(x), py(road.height(x) + .34f + .09f * sin(x * 7.3f) + .05f * sin(x * 17.1f))); x -= dx / 2 }; e.close()
    drawPath(e, lerp(k.deep, Color.Black, .1f), alpha = .28f, style = Stroke(m * .10f)); drawPath(e, Brush.verticalGradient(listOf(k.turf, k.turfDark), oy - m * .8f, oy + m * .9f))
    e.rewind(); x = x0; e.moveTo(px(x), py(road.height(x) + .05f)); while (x < right + dx) { e.lineTo(px(x), py(road.height(x) + .05f)); x += dx }
    drawPath(e, lerp(k.turf, Color.White, .38f), style = Stroke(m * .09f, join = StrokeJoin.Round, cap = StrokeCap.Round))
    if (d.start.land == 0 || d.start.land == 2) for (i in kotlin.math.floor(left / .34f).toInt()..kotlin.math.floor(right / .34f).toInt()) if (scatter(i, 61) > .35f) { val gx = i * .34f + .2f * scatter(i, 62); val o = Offset(px(gx), py(road.height(gx)) + m * .03f); val tall = m * (.10f + .12f * scatter(i, 63)); drawLine(if (i % 2 == 0) k.turf else k.turfDark, o, o + Offset(m * .05f * (scatter(i, 64) - .5f) + sin(t * 2f + i) * m * .012f, -tall), m * .045f, StrokeCap.Round) }

    for (g in road.groupsIn(left, right)) for (c in road.coins(g)) if (c.id !in d.taken) { val o = Offset(px(c.x), py(c.y + sin(t * 2.6f + c.x) * .05f)); if (c.gem) drawHillGem(o, m * .27f, path) else drawHillCoin(o, m * .27f, t * 2.6f + c.x * .5f) }
    for (i in road.cansIn(left, right)) if (-1 - i !in d.taken) { val cx = road.can(i); val o = Offset(px(cx), py(road.height(cx))); val pulse = .5f + .5f * sin(t * 3f); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White.copy(alpha = .30f + .18f * pulse), Color.Transparent), o - Offset(0f, m * .5f), m * .95f), m * .95f, o - Offset(0f, m * .5f)); drawHillCan(o + Offset(0f, -m * .04f * pulse), m * .95f, path) }

    v.dust.each { p -> if (p.r > 0f) drawCircle(p.color, p.r * m, Offset(px(p.x), py(p.y)), alpha = (1f - p.k) * .8f) }
    // Shadow on the road, fainter the higher the car flies.
    val ang = d.car.drawAngle(b); val cx = d.car.drawX(b); val cy = d.car.drawY(b); val gap = (road.height(cx) - cy - .8f).coerceIn(0f, 6f); val sl = kotlin.math.atan(road.slope(cx)) * 180f / PI.toFloat()
    val so = Offset(px(cx), py(road.height(cx)) + m * .06f); drawContext.transform.let { tr -> drawContext.canvas.save(); tr.rotate(sl, so); drawOval(Color.Black.copy(alpha = .30f / (1f + gap)), so + Offset(-m * 1.35f, -m * .10f), Size(m * 2.7f, m * .24f)); drawContext.canvas.restore() }
    val s = d.spec; val co = kotlin.math.cos(d.car.angle); val si = sin(d.car.angle)
    fun hang(wheel: Body) = (-(wheel.x - d.car.x) * si + (wheel.y - d.car.y) * co) - s.hang
    val face = if (d.downFor >= 0f) 2 else if (d.done) 1 else if (d.inAir > .45f) 4 else if (gas && d.speed < 2.5f && d.road.slope(d.x) < -.35f) 3 else 0
    drawHillCar(d.start.car, Offset(px(cx), py(cy)), m, hillWheelDegrees(ang), CarPose(hang(d.rear).coerceIn(-.3f, .3f), hang(d.nose).coerceIn(-.3f, .3f), hillWheelDegrees(d.rear.drawAngle(b)), hillWheelDegrees(d.nose.drawAngle(b)), v.bobX, v.bobY, face, t, d.speed / 12f, dark || d.start.land == 4), path)
    if (d.start.land == 3) for (i in 0 until 34) { val sp = .5f + scatter(i, 71); val sx = (scatter(i, 72) * w - v.camX * m * .3f * sp + sin(t + i) * m * .3f).mod(w); val sy = (scatter(i, 73) * h + t * h * .07f * sp).mod(h * .95f); drawCircle(Color.White, m * .045f * sp, Offset(sx, sy), alpha = .8f) }
    if (d.start.land == 2) for (i in 0 until 12) { val sp = .5f + scatter(i, 71); val o = Offset((scatter(i, 72) * w - v.camX * m * .35f * sp + sin(t * 1.3f + i) * m * .5f).mod(w), (scatter(i, 73) * h + t * h * .06f * sp).mod(h * .8f)); drawContext.canvas.save(); drawContext.transform.rotate(t * 60f * sp + i * 40f, o); drawOval(lerp(k.leaf, Color(0xFFF2B53A), scatter(i, 74)), o - Offset(m * .12f, m * .06f), Size(m * .24f, m * .12f)); drawContext.canvas.restore() }

    // Fuel gauge on the glass.
    val dp = density; val gw = minOf(w * .42f, 170f * dp); val gh = 30f * dp; val go = Offset(14f * dp, 14f * dp); val low = d.fuel < .25f
    drawRoundRect(Color(0xFF2A1844).copy(alpha = .72f), go, Size(gw, gh), CornerRadius(gh / 2)); drawHillCan(go + Offset(gh * .62f, gh * .86f), gh * .70f, path)
    val bx = go.x + gh * 1.12f; val bw = gw - gh * 1.12f - gh * .34f; drawRoundRect(Color.White.copy(alpha = .20f), Offset(bx, go.y + gh * .32f), Size(bw, gh * .36f), CornerRadius(gh * .18f))
    val col = if (low) lerp(Color(0xFFFF5D5D), Color(0xFFFFC0A8), .5f + .5f * sin(t * 8f)) else lerp(Color(0xFFFFC23D), Color(0xFF6EDB6A), ((v.needle - .25f) / .5f).coerceIn(0f, 1f)); if (v.needle > .02f) drawRoundRect(Brush.verticalGradient(listOf(lerp(col, Color.White, .4f), col), go.y + gh * .3f, go.y + gh * .7f), Offset(bx, go.y + gh * .32f), Size(max(gh * .36f, bw * v.needle), gh * .36f), CornerRadius(gh * .18f))
    if (d.downFor < 0f && w > gw + 140f * dp) {
        val speed = (kotlin.math.abs(d.speed) * 3.6f).toInt()
        val badge = Offset(w - 65f * dp, go.y + gh / 2)
        drawRoundRect(Color(0xCB211E36), badge - Offset(51f * dp, gh / 2), Size(102f * dp, gh), CornerRadius(gh / 2))
        val label = when {
            d.inAir > .32f -> "Air  ${(d.inAir * 10).toInt() / 10f}s"
            d.speed < -.4f -> "R · $speed km/h"
            else -> "$speed km/h"
        }
        boardWords(ink, label, badge, 14f, if (d.inAir > .32f) Color(0xFFFFE288) else Color.White)
    }
    // Where the next can stands, when the tank runs low.
    if (d.fuel < .45f && d.downFor < 0f) road.cansIn(d.x, d.x + 160f).firstOrNull { -1 - it !in d.taken }?.let { val far = (road.can(it) - d.x).toInt(); if (far > 6) { val words = "$far m"; val q = Offset(go.x + gw + 10f * dp, go.y); drawRoundRect(Color(0xFF2A1844).copy(alpha = .72f), q, Size(78f * dp, gh), CornerRadius(gh / 2)); boardWords(ink, words, q + Offset(32f * dp, gh / 2), 15f, Color.White); drawLine(Color.White, q + Offset(58f * dp, gh * .34f), q + Offset(64f * dp, gh * .5f), 2.5f * dp, StrokeCap.Round); drawLine(Color.White, q + Offset(58f * dp, gh * .66f), q + Offset(64f * dp, gh * .5f), 2.5f * dp, StrokeCap.Round) } }
}

// ==================== GARAGE ====================

@Composable
private fun HillGarageCard(g: HillGarage, level: Int, endless: Boolean, startCar: Int, startLand: Int, store: TopGamesStore, onBuy: (Int, Int) -> Unit, onClose: (Int, Int) -> Unit) {
    var car by remember { mutableIntStateOf(startCar) }; var land by remember { mutableIntStateOf(startLand) }; val open = car in Hill.openCars(level); val spec = Hill.Cars[car]; val clock by rememberInfiniteTime()
    Box(Modifier.fillMaxSize().background(Color(0xFF1C0F26).copy(alpha = .45f)).pointerInput(Unit) { awaitEachGesture { awaitFirstDown().consume() } }.padding(12.dp), contentAlignment = Alignment.Center) { Surface(Modifier.widthIn(max = 520.dp).fillMaxWidth(), shape = RoundedCornerShape(28.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 14.dp) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Garage", Modifier.weight(1f), fontSize = 22.sp, fontWeight = FontWeight.Black)
                Canvas(Modifier.size(22.dp)) { drawHillCoin(center, size.width * .46f, 0f) }; Text("  ${grouped(g.coins)}", fontSize = 18.sp, fontWeight = FontWeight.Black)
            }
            Box(Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(22.dp))) {
                Canvas(Modifier.fillMaxSize().semantics { contentDescription = spec.name }) {
                    val path = Path(); drawHillSky(if (endless) land else Hill.landOf(level), Look.dark, car * 6f, size.width / 12f, clock, 0f, size.height * .70f, path); val k = hillInk(if (endless) land else Hill.landOf(level), Look.dark); val m = size.height / 3.3f; val y = size.height * .84f
                    drawRect(Brush.verticalGradient(listOf(k.turf, k.turfDark), y, size.height), Offset(0f, y), Size(size.width, size.height)); drawRect(lerp(k.turf, Color.White, .4f), Offset(0f, y), Size(size.width, m * .07f)); drawOval(Color.Black.copy(alpha = .2f), Offset(size.width / 2 - m * 1.3f, y - m * .04f), Size(m * 2.6f, m * .2f))
                    drawHillCar(car, Offset(size.width / 2, y - (spec.hang + spec.wheelBack) * m), m, 0f, CarPose(time = clock, bobY = sin(clock * 5f) * .012f, push = .5f, night = Look.dark), path)
                    if (!open) drawRect(Color(0xFF1C0F26).copy(alpha = .55f))
                }
                if (!open) Row(Modifier.align(Alignment.Center).clip(CircleShape).background(Look.Cream).padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Rounded.Lock, null, Modifier.size(18.dp), tint = Look.Accent); Text("  Opens at level ${spec.openAt}", fontSize = 15.sp, fontWeight = FontWeight.Black) }
                LookIcon(Icons.AutoMirrored.Rounded.ArrowBack, "Car before", Modifier.align(Alignment.CenterStart).padding(8.dp), size = 42.dp) { car = (car + Hill.Cars.size - 1) % Hill.Cars.size; store.playTap() }
                LookIcon(Icons.AutoMirrored.Rounded.ArrowForward, "Next car", Modifier.align(Alignment.CenterEnd).padding(8.dp), size = 42.dp) { car = (car + 1) % Hill.Cars.size; store.playTap() }
            }
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) { Text(spec.name, fontSize = 19.sp, lineHeight = 23.sp, fontWeight = FontWeight.Black); Text(spec.note, color = Look.InkSoft, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold) }
            if (open) for (pair in listOf(listOf(0, 1), listOf(2, 3))) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { for (what in pair) {
                val had = g.up(car, what); val cost = Hill.price(had); val full = had >= Hill.UPS; val can = !full && g.coins >= cost
                Surface(onClick = { if (!full) onBuy(car, what) }, enabled = !full, modifier = Modifier.weight(1f).semantics { contentDescription = "${Hill.UpNames[what]}, step $had of ${Hill.UPS}" + if (full) "" else ", $cost coins" }, shape = RoundedCornerShape(18.dp), color = if (can) Look.CreamDeep else Look.CreamDeep.copy(alpha = .55f), contentColor = Look.Ink) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) { Icon(listOf(Icons.Rounded.Speed, Icons.Rounded.Compress, Icons.Rounded.TripOrigin, Icons.Rounded.LocalGasStation)[what], null, Modifier.size(20.dp), tint = Look.Accent); Text("  ${Hill.UpNames[what]}", Modifier.weight(1f), fontSize = 14.sp, fontWeight = FontWeight.Black, maxLines = 1) }
                        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) { for (i in 0 until Hill.UPS) Box(Modifier.weight(1f).height(7.dp).clip(CircleShape).background(if (i < had) Look.Berry else Look.InkSoft.copy(alpha = .25f))) }
                        Row(verticalAlignment = Alignment.CenterVertically) { if (full) Text("All done", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Look.Leaf) else { Canvas(Modifier.size(15.dp)) { drawHillCoin(center, size.width * .46f, 0f) }; Text(" $cost", fontSize = 14.sp, fontWeight = FontWeight.Black, color = if (can) Look.Ink else Look.InkSoft) } }
                    }
                }
            } }
            if (endless) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) { for (i in Hill.Lands.indices) { val ok = i in Hill.openLands(level)
                Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(if (i == land) Look.Plum else Look.CreamDeep).clickable(enabled = ok) { land = i; store.playTap() }.padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(contentAlignment = Alignment.Center) { Canvas(Modifier.fillMaxWidth().height(40.dp).clip(RoundedCornerShape(11.dp)).semantics { contentDescription = Hill.Lands[i].name }) { val p = Path(); drawHillSky(i, Look.dark, 20f, size.width / 5f, 0f, 0f, size.height * .72f, p); val k = hillInk(i, Look.dark); drawRect(k.turf, Offset(0f, size.height * .80f), Size(size.width, size.height)); if (!ok) drawRect(Color(0xFF1C0F26).copy(alpha = .6f)) }; if (!ok) Icon(Icons.Rounded.Lock, null, Modifier.size(18.dp), tint = Color.White) }
                    Text(if (ok) Hill.Lands[i].name.substringAfterLast(' ').replaceFirstChar { it.uppercase() } else "Level ${Hill.Lands[i].openAt}", color = if (i == land) Color.White else Look.Ink, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
            } }
            LookButton(if (open) "Drive" else "Not open yet", Modifier.fillMaxWidth(), if (open) Icons.Rounded.PlayArrow else Icons.Rounded.Lock) { if (open) onClose(car, land) }
        }
    } }
}

@Composable
private fun rememberInfiniteTime(): State<Float> { val t = remember { mutableFloatStateOf(0f) }; LaunchedEffect(Unit) { val a = withFrameNanos { it }; while (true) withFrameNanos { t.floatValue = (it - a) / 1e9f } }; return t }

// ==================== COVER AND GUIDE ====================

internal val HillBuggyCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    val w = size.width; val h = size.height; val m = h / 4.0f; val k = hillInk(0, Look.dark); val path = Path()
    fun y(x: Float) = h * (.74f - .16f * sin((x / w - .18f) * 3.6f))
    for ((x, i) in listOf(.12f to 3, .90f to 7)) { var n = i; while (scatter(n, 31) >= .30f) n++; drawHillThing(0, k, n, Offset(w * x, y(w * x) + m * .1f), m * .8f, 0f, path) }
    path.moveTo(0f, h); for (i in 0..30) path.lineTo(w * i / 30f, y(w * i / 30f)); path.lineTo(w, h); path.close(); val g = path
    drawPath(g, Brush.verticalGradient(listOf(k.soil, k.deep), h * .6f, h)); val e = Path(); for (i in 0..30) { val q = w * i / 30f; if (i == 0) e.moveTo(q, y(q) + m * .12f) else e.lineTo(q, y(q) + m * .12f) }; drawPath(e, k.turfDark, style = Stroke(m * .34f)); drawPath(e, k.turf, style = Stroke(m * .22f))
    for (i in 0..2) { val q = w * (.70f + .075f * i); drawHillCoin(Offset(q, y(q) - m * .95f - m * .12f * i), m * .24f, 0f) }
    val x = w * .44f; val tilt = kotlin.math.atan2(y(x + m) - y(x - m), 2 * m) * 180f / PI.toFloat()
    drawHillCar(0, Offset(x, y(x) - m * .84f), m, tilt - 4f, CarPose(face = 1, time = 1f, push = .9f), Path())
}

private fun DrawScope.guideLand(at: Float, hill: (Float) -> Float): Pair<Float, HillInk> {
    val k = hillInk(0, Look.dark); val m = size.width / 8.5f; val path = Path(); drawHillSky(0, Look.dark, at, m, at * .2f, 0f, size.height * .66f, path)
    path.rewind(); path.moveTo(0f, size.height); for (i in 0..40) path.lineTo(size.width * i / 40f, hill(size.width * i / 40f)); path.lineTo(size.width, size.height); path.close(); drawPath(path, Brush.verticalGradient(listOf(k.soil, k.deep), size.height * .6f, size.height))
    path.rewind(); for (i in 0..40) { val q = size.width * i / 40f; if (i == 0) path.moveTo(q, hill(q) + m * .12f) else path.lineTo(q, hill(q) + m * .12f) }; drawPath(path, k.turfDark, style = Stroke(m * .36f)); drawPath(path, k.turf, style = Stroke(m * .24f)); return m to k
}

internal val HillBuggyGuide = arcadeGuide(
    GuidePage("Gas right, brake left", "Hold the right side of the picture to drive. Hold the left side to brake and roll back.", 4f) { t, _ ->
        val go = easeIn(t, .4f, 2.2f) ; val stop = easeIn(t, 2.5f, 2.8f); val x = size.width * (.18f + .42f * go); val (m, _) = guideLand(0f) { size.height * .68f }
        drawHillCar(0, Offset(x, size.height * .68f - m * .82f), m, if (t in .4f..1.4f) -4f else if (stop > 0f && t < 3.2f) 4f else 0f, CarPose(backTurn = go * 620f, frontTurn = go * 620f, time = t, push = if (t in .4f..2.4f) .9f else .1f))
        for (g in 0..1) { val pw = size.width * .15f; val ph = size.height * .26f; val on = if (g == 1) t in .4f..2.2f else t in 2.4f..3.4f; drawContext.canvas.save(); drawContext.transform.translate(if (g == 1) size.width - pw * 1.25f else pw * .25f, size.height - ph * 1.08f); drawContext.size.let { old -> drawContext.size = Size(pw, ph); drawHillPedal(g == 1, if (on) 1f else 0f); drawContext.size = old }; drawContext.canvas.restore()
            if (on) drawFinger(Offset(if (g == 1) size.width - pw * .70f else pw * .80f, size.height - ph * .55f), size.width * .12f, 1f, true) }
    },
    GuidePage("Land on your wheels", "In the air, gas tips the car back and the brake tips it forward. Keep the driver's head up.", 3.6f) { t, _ ->
        val hill = { x: Float -> val q = x / size.width; size.height * (if (q < .30f) .72f - .24f * easeIn(q, 0f, .28f) else .80f - .32f * (1f - easeIn(q, .30f, .56f))) }
        val (m, _) = guideLand(0f, hill); val k = (t / 2.6f).coerceIn(0f, 1f); val x = size.width * (.10f + .74f * k); val fly = ((x / size.width - .30f) / .42f).coerceIn(0f, 1f)
        val y = if (fly <= 0f || fly >= 1f) hill(x) else { val a = hill(size.width * .30f); val b = hill(size.width * .72f); a + (b - a) * fly - sin(fly * PI.toFloat()) * size.height * .16f }
        val a = if (fly <= 0f) -26f else if (fly < 1f) -26f + 60f * easeIn(fly, .05f, .6f) - 34f * easeIn(fly, .6f, 1f) else 0f
        drawHillCar(0, Offset(x, y - m * .82f), m, a, CarPose(backTurn = k * 900f, frontTurn = k * 900f, time = t, push = .9f, face = if (fly in .02f.. .98f) 1 else 0))
    },
    GuidePage("Collect coins and fuel", "A red can fills the tank. Coins pay for a better engine, springs, tyres and tank in the garage.", 3.2f) { t, _ ->
        val k = (t / 3.2f); val (m, _) = guideLand(k * 8f) { size.height * .70f }; val x = size.width * .30f; val y = size.height * .70f
        for (i in 0..4) { val q = size.width * (.55f + .13f * i) - k * size.width * .95f; if (q > x + m * .7f) drawHillCoin(Offset(q, y - m * .95f), m * .28f, t * 3f + i) }
        val can = size.width * 1.35f - k * size.width * .95f; if (can > x + m * .9f) drawHillCan(Offset(can, y), m, Path())
        drawHillCar(0, Offset(x, y - m * .82f), m, 0f, CarPose(backTurn = t * 500f, frontTurn = t * 500f, time = t, push = .9f, bobY = sin(t * 9f) * .02f))
    },
    GuidePage("Reach the finish", "If you tip over, you carry on from the last flag. Every level needs no more than one calm drive.", 3.4f) { t, _ ->
        val k = easeIn(t, .1f, 2.4f); val (m, _) = guideLand(0f) { size.height * .72f }; val y = size.height * .72f; drawHillFlag(Offset(size.width * .22f, y), m * .8f, easeIn(t, .3f, .8f), t, Path(), Color(0xFF4CC36B)); drawHillFinish(Offset(size.width * .72f, y), m * .9f, t)
        drawHillCar(0, Offset(size.width * (.08f + .64f * k), y - m * .82f), m, 0f, CarPose(backTurn = k * 1500f, frontTurn = k * 1500f, time = t, push = 1f - k, face = if (t > 2.2f) 1 else 0))
    }
)
