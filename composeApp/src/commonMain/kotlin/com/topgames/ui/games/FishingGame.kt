package com.topgames.ui.games

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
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
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random
import kotlinx.coroutines.launch

private const val FishingPi = PI.toFloat()
private val FishingKit = Kit(Color(0xFF3E6B48), trousers = Color(0xFF4A4038), trim = Color(0xFFE8C860), skin = Color(0xFFE0AE88), hair = Color(0xFF5A3A22), hat = Hat.SUNHAT, hatColour = Color(0xFFD8C08A), shoes = Color(0xFF3A2A1E), sleeves = true, coat = true)

private class FishingScene(var pond: FishingPond) {
    var clock = 0f; val motes = Motes(200); val say = Duel2pSay()
    var shout = ""; var shoutAt = -9f; var shoutColour = Color.White
    var viewL = -3f; var rodBend = 0f; var rodAngle = .6f; var holdAt = -1f; var pressed = false
    val rings = ArrayList<Pair<Float, Float>>() // where and when a ring spread on the water
    var cardAt = -9f; var fresh = false
    val floatPx = arrayOf(Offset.Zero)
}

/** The picture's frame: metres across and down mapped to pixels. */
private class FishingView(val left: Float, val ppm: Float, val ppy: Float, val surface: Float, val w: Float) {
    fun x(m: Float) = (m - left) * ppm
    fun y(d: Float) = surface + d * ppy
    fun at(m: Float, d: Float) = Offset(x(m), y(d))
}

@Composable
internal fun FishingGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { FishingLakeside(game, state, store, endless) }
}

@Composable
private fun FishingLakeside(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<FishingState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) }
    var now by remember(session) { mutableStateOf(saved ?: FishingState(level, endless, seed = Random.nextInt(1, 1_000_000))) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }
    val dark = Look.dark
    // In endless the spot is the player's choice, kept in the save as the level number.
    val spot = Fishing.spot(now.level); val time = Fishing.time(now.level, dark)
    val goal = if (endless) null else Fishing.goal(now.level, dark)
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer()
    val scene = remember(spot, time) { FishingScene(FishingPond(spot, time, now.seed + now.caught * 13, if (endless) 0f else min(1f, (now.level - 1) / 24f))) }
    val clock = remember { SportClock(Fishing.DT) }
    var tick by remember { mutableStateOf(0) }; var book by remember { mutableStateOf(false) }; var cheer by remember { mutableStateOf<String?>(null) }
    var started by remember { mutableStateOf(false) }
    fun shout(text: String, col: Color = Color.White) { scene.shout = text; scene.shoutAt = scene.clock; scene.shoutColour = col }

    SportLoop(clock, !finished && !book) { dt ->
        val c = scene; val p = c.pond; c.clock += dt; c.motes.step(dt); c.say.step(dt)
        val hold = c.pressed && c.holdAt >= 0f && c.clock - c.holdAt > .22f
        if (p.phase == FishingPhase.WAIT && hold) p.reel(true)
        p.step(dt) { e, v ->
            when (e) {
                FishingEvent.CAST -> { store.playClip("fish_cast.wav", 0, .5f) }
                FishingEvent.PLOP -> { store.playClip("fish_plop.wav", Random.nextInt(-1, 2), .55f); c.rings += v to c.clock; fishingSplash(c, v, 8, 1.2f) }
                FishingEvent.NIBBLE -> { store.playClip("fish_nibble.wav", Random.nextInt(-1, 2), .4f); c.rings += p.floatX to c.clock }
                FishingEvent.BITE -> { store.playClip("fish_nibble.wav", -4, .6f); c.rings += p.floatX to c.clock; haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                FishingEvent.STRIKE -> { store.playClip("fish_strike.wav", 0, .6f); fishingSplash(c, p.floatX, 16, 2f); shout("Fish on!", Color(0xFFFFE27A)); haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
                FishingEvent.MISS -> { c.say.say("Missed it", c.floatPx[0] - Offset(0f, 60f), Color.White) }
                FishingEvent.SPOOK -> { c.say.say("Too soon", c.floatPx[0] - Offset(0f, 60f), Color(0xFFFFC0A8)); store.playClip("fish_splash.wav", 4, .3f) }
                FishingEvent.SURGE -> { store.playClip("fish_splash.wav", Random.nextInt(-2, 2), .25f + .2f * v); if (v > .8f) fishingSplash(c, p.floatX, 10, 1.6f) }
                FishingEvent.SNAP -> { store.playClip("fish_snap.wav", 0, .7f); shout(p.lostWhy, Color(0xFFFFB0A0)); haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
                FishingEvent.SHAKE -> { store.playClip("fish_splash.wav", 0, .5f); shout(p.lostWhy, Color(0xFFFFB0A0)) }
                FishingEvent.REEL -> store.playClip("fish_reel.wav", 2, .2f)
                FishingEvent.LANDED -> {
                    val f = p.landed!!; c.fresh = now.log[f.kind.id] == null; c.cardAt = c.clock
                    store.playClip("fish_catch.wav", 0, .6f); fishingSplash(c, .5f, 24, 2.2f); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    if (c.fresh) store.playEffect(FoleyEffect.SUGAR_WIN)
                    val before = now; now = Fishing.land(now, f.kind, f.kg, goal)
                    if (endless) store.updateVaultBestScore(game, (now.weight * 10).toInt())
                    if (goal != null && !Fishing.met(goal, before) && Fishing.met(goal, now)) scope.launch {
                        kotlinx.coroutines.delay(1600); cheer = "Goal reached!"; store.playEffect(FoleyEffect.SUGAR_WIN); kotlinx.coroutines.delay(1500); cheer = null; finished = true
                        store.recordVaultWin(game, 100 + now.level * 12 + (now.weight * 4).toInt(), goal.text() + ": done!", when { now.caught <= max(1, goal.n) -> 3; now.caught <= goal.n + 3 -> 2; else -> 1 })
                    }
                }
            }
        }
        if (p.phase == FishingPhase.HOOKED && p.reeling && (c.clock * 5).toInt() != ((c.clock - dt) * 5).toInt()) store.playClip("fish_reel.wav", if (p.tension > .8f) 4 else 0, .22f)
        // The rod: back while aiming, a whip forward on the cast, bending under a fish.
        val want = when (p.phase) { FishingPhase.AIM -> 1.9f + p.pull * .7f; FishingPhase.FLY -> .5f; FishingPhase.HOOKED -> .9f; FishingPhase.READY -> 1.25f; else -> .62f }
        c.rodAngle += (want - c.rodAngle) * min(1f, dt * (if (p.phase == FishingPhase.FLY) 14f else 6f))
        c.rodBend += ((if (p.phase == FishingPhase.HOOKED) p.tension.coerceAtMost(1.3f) else if (p.phase == FishingPhase.AIM) p.pull * .4f else 0f) - c.rodBend) * min(1f, dt * 8f)
        c.rings.removeAll { c.clock - it.second > 2.2f }
        if ((c.clock * 6).toInt() != ((c.clock - dt) * 6).toInt()) tick++
    }

    val p = scene.pond; tick
    fun press(at: Offset, size: androidx.compose.ui.unit.IntSize) {
        if (finished || book) return
        if (!started) { started = true }
        scene.pressed = true
        when (p.phase) {
            FishingPhase.READY -> { p.aim(0f); scene.holdAt = -1f }
            FishingPhase.WAIT -> if (p.biting) p.strike { e, _ -> if (e == FishingEvent.STRIKE) { store.playClip("fish_strike.wav", 0, .6f); fishingSplash(scene, p.floatX, 16, 2f); shout("Fish on!", Color(0xFFFFE27A)); haptic.performHapticFeedback(HapticFeedbackType.LongPress) } } else scene.holdAt = scene.clock
            FishingPhase.HOOKED -> p.reel(true)
            FishingPhase.LANDED, FishingPhase.LOST -> { if (scene.clock - max(scene.cardAt, p.phaseT.let { scene.clock - it }) > .6f) { p.again(); store.playTap() } }
            else -> {}
        }
    }
    fun release() {
        val c = scene; c.pressed = false
        when (p.phase) {
            FishingPhase.AIM -> p.cast { _, _ -> store.playClip("fish_cast.wav", 0, .5f) }
            FishingPhase.REEL_IN, FishingPhase.HOOKED -> p.reel(false)
            FishingPhase.WAIT -> if (c.holdAt >= 0f && c.clock - c.holdAt <= .22f) p.strike { e, _ -> if (e == FishingEvent.SPOOK) { c.say.say("Too soon", c.floatPx[0] - Offset(0f, 60f), Color(0xFFFFC0A8)); store.playClip("fish_splash.wav", 4, .3f) } else if (e == FishingEvent.MISS) c.say.say("Nothing there yet", c.floatPx[0] - Offset(0f, 60f), Color.White) }
            else -> {}
        }
        c.holdAt = -1f
    }

    SportTable(
        top = { m, _ ->
            val logged = now.log.size; val all = Fishing.kinds.size
            if (goal == null) GoalCard(m, "Free fishing  ·  ${spot.title}  ·  ${fishingTimeName(time)}", "${now.caught} fish  ·  ${fmtKg(now.weight)}", badge = "$logged/$all", badgeLabel = "kinds")
            else GoalCard(m, "Level ${now.level}  ·  ${spot.title}  ·  ${fishingTimeName(time)}", goal.text(), progress = Fishing.progress(goal, now), badge = "${now.caught}", badgeLabel = "fish")
        },
        tools = { m, wide -> ToolGrid(m, wide,
            { ToolTile(it, Icons.Rounded.MenuBook, "Log book") { store.playTap(); book = true } },
            { if (endless) ToolTile(it, Icons.Rounded.Map, "New spot", ready = p.phase == FishingPhase.READY || p.phase == FishingPhase.WAIT) { store.playTap(); now = now.copy(level = now.level % 4 + 1, seed = now.seed + 1) } },
            { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, p.phase != FishingPhase.HOOKED) }) }, slim = .52f, broad = 1.9f
    ) { _ ->
        Box(Modifier.fillMaxSize()) {
            Canvas(Modifier.fillMaxSize().sportFrame().semantics { contentDescription = "Fishing at the ${spot.title}. Pull back and let go to cast; tap when the float goes under; hold to reel" }
                .arcadeKeys { key, down ->
                    if (key != Key.Spacebar && key != Key.Enter) return@arcadeKeys false
                    if (down && !scene.pressed) { press(Offset.Zero, androidx.compose.ui.unit.IntSize(1, 1)); if (p.phase == FishingPhase.AIM) p.aim(.7f) } else if (!down) release()
                    true
                }
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        var from = Offset.Zero
                        while (true) {
                            val e = awaitPointerEvent(); val ch = e.changes.firstOrNull() ?: continue
                            if (ch.pressed && !ch.previousPressed) { from = ch.position; press(ch.position, size) }
                            else if (ch.pressed && p.phase == FishingPhase.AIM) p.aim((ch.position - from).getDistance() / (size.width * .42f))
                            else if (!ch.pressed && ch.previousPressed) release()
                            ch.consume()
                        }
                    }
                }) {
                clock.frame; drawFishingScene(scene, ink, now, true)
            }
            Duel2pSayLayer(scene.say, Modifier.fillMaxSize())
            Cheer(cheer)
            val note = when {
                !started -> (goal?.text() ?: "Fish for as long as you like") + ". Pull back and let go to cast"
                p.phase == FishingPhase.HOOKED && p.phaseT < 3f -> "Hold to reel, let go when it pulls"
                else -> null
            }
            if (note != null && cheer == null) NotePill(note, BiasAlignment(0f, .92f))
            AnimatedVisibility(book, enter = fadeIn() + scaleIn(initialScale = .92f), exit = fadeOut()) { FishingBook(now) { book = false } }
        }
    }
}

private fun fishingTimeName(t: FishingTime) = when (t) { FishingTime.DAY -> "Day"; FishingTime.DUSK -> "Dusk"; FishingTime.NIGHT -> "Night" }
private fun fishingSplash(c: FishingScene, x: Float, n: Int, power: Float) { val r = c.motes.rng; repeat(n) { val a = FishingPi * (.15f + .7f * r.nextFloat()); c.motes.add(x + (r.nextFloat() - .5f) * .3f, 0f, cos(a) * power * (.4f + r.nextFloat()), -sin(a) * power * (.8f + r.nextFloat()), .03f + r.nextFloat() * .05f, .5f + r.nextFloat() * .4f, Color.White, pull = 9.8f, kind = 1) } }

@Composable
private fun FishingBook(s: FishingState, close: () -> Unit) {
    Box(Modifier.fillMaxSize().background(Color(0xCC0E1A24)).clickable(remember { MutableInteractionSource() }, null) { close() }, contentAlignment = Alignment.Center) {
        Surface(Modifier.fillMaxWidth(.94f).fillMaxHeight(.92f).clickable(remember { MutableInteractionSource() }, null) {}, shape = RoundedCornerShape(26.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 12.dp) {
            Column(Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Log book", fontSize = 22.sp, fontWeight = FontWeight.Black)
                        Text("${s.log.size} of ${Fishing.kinds.size} kinds  ·  ${s.totalFish} fish  ·  heaviest ${fmtKg(s.heaviest)}", fontSize = 13.sp, color = Look.InkSoft, fontWeight = FontWeight.Bold)
                    }
                    IconButton(onClick = close) { Icon(Icons.Rounded.Close, "Close", tint = Look.Ink) }
                }
                Spacer(Modifier.height(8.dp))
                LazyVerticalGrid(GridCells.Adaptive(132.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(Fishing.kinds) { k ->
                        val log = s.log[k.id]
                        Column(Modifier.clip(RoundedCornerShape(16.dp)).background(if (log != null) Color(0xFFDDEFF5) else Look.CreamDeep).padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Canvas(Modifier.fillMaxWidth().height(54.dp)) {
                                drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF8FD0E6), Color(0xFF3A8AB0))), cornerRadius = CornerRadius(12.dp.toPx()), alpha = if (log != null) .55f else .15f)
                                drawFishingFish(center, size.width * .8f / (k.long.coerceAtLeast(1f)), 1f, k, 0f, if (log != null) 1f else 0f)
                            }
                            Text(if (log != null) k.name else "?", fontSize = 14.sp, fontWeight = FontWeight.Black, maxLines = 1, textAlign = TextAlign.Center)
                            Text(if (log != null) "${log.count} caught  ·  best ${fmtKg(log.best)}" else fishingWhere(k), fontSize = 11.sp, color = Look.InkSoft, fontWeight = FontWeight.Bold, maxLines = 2, textAlign = TextAlign.Center, lineHeight = 13.sp)
                        }
                    }
                }
            }
        }
    }
}

private fun fishingWhere(k: FishingKind) = (if (k.water == FishingWater.LAKE) "Lake" else "Sea") + ", " + k.times.joinToString("/") { fishingTimeName(it).lowercase() }

// ==================== DRAWING ====================

private fun DrawScope.drawFishingScene(c: FishingScene, ink: TextMeasurer, s: FishingState, live: Boolean) {
    val p = c.pond; val spot = p.spot; val time = p.time
    val aspect = size.width / size.height; val viewW = (aspect * 13f).coerceIn(9f, 28f)
    val surface = size.height * (if (aspect > 1.2f) .40f else .36f)
    val ppm = size.width / viewW; val ppy = (size.height - surface) * .84f / spot.depth
    val out = p.phase == FishingPhase.WAIT || p.phase == FishingPhase.HOOKED || p.phase == FishingPhase.FLY || p.phase == FishingPhase.REEL_IN
    val goalL = if (out) (p.floatX - viewW * .62f).coerceIn(-3f, max(-3f, p.reach + 4f - viewW)) else -3f
    c.viewL += (goalL - c.viewL) * .06f
    val v = FishingView(c.viewL, ppm, ppy, surface, size.width)
    drawFishingSky(c, v, time, spot)
    drawFishingWater(c, v, time, spot)
    // Fish under the water, then the line and float, then the bank or boat with the angler.
    clipRect(top = v.surface) { for (f in p.fish) drawFishingFish(v.at(f.x, f.y), f.length * ppm * 2.1f, f.dir, f.kind, c.clock + f.x, if (time == FishingTime.NIGHT) .6f else 1f, alphaBody = .92f)
        p.landed?.let { } }
    drawFishingLine(c, v, time)
    drawFishingAngler(c, v, spot, time)
    c.motes.each { m -> drawCircle(Color.White.copy(alpha = (1f - m.k) * .9f), (m.r * ppm).coerceAtLeast(1f), v.at(m.x, m.y)) }
    if (live && p.phase == FishingPhase.HOOKED) drawFishingTension(c, ink)
    if (live && p.phase == FishingPhase.AIM) drawFishingPower(c, ink, v)
    if (p.phase == FishingPhase.LANDED) p.landed?.let { drawFishingCard(c, ink, it) }
    drawShout(ink, c.shout, c.clock - c.shoutAt, Offset(size.width / 2, size.height * .2f), min(size.width * .1f, size.height * .07f), c.shoutColour, 1.6f)
}


private fun DrawScope.drawFishingSky(c: FishingScene, v: FishingView, time: FishingTime, spot: FishingSpot) {
    val hz = v.surface; val t = c.clock
    val sky = when (time) { FishingTime.DAY -> listOf(Color(0xFF4A9AE0), Color(0xFF9CCEF2), Color(0xFFE4F3FA)); FishingTime.DUSK -> listOf(Color(0xFF3A2C6A), Color(0xFFB85A7A), Color(0xFFF7A35A), Color(0xFFFFD58A)); FishingTime.NIGHT -> listOf(Color(0xFF060A1C), Color(0xFF121C3E), Color(0xFF26305A)) }
    drawRect(Brush.verticalGradient(sky, 0f, hz), size = Size(size.width, hz + 1f))
    if (time == FishingTime.NIGHT) for (i in 0 until 80) drawCircle(Color.White.copy(alpha = .3f + .5f * abs(sin(t * (.4f + scatter(i, 3)) + i))), (.6f + scatter(i, 4)) * density, Offset(scatter(i, 1) * size.width, scatter(i, 2) * hz * .85f))
    val orb = when (time) { FishingTime.DAY -> Offset(size.width * .78f, hz * .25f); FishingTime.DUSK -> Offset(size.width * .7f, hz * .86f); FishingTime.NIGHT -> Offset(size.width * .82f, hz * .28f) }
    val orbR = size.minDimension * (if (time == FishingTime.DUSK) .07f else .045f)
    val glow = when (time) { FishingTime.DAY -> Color.White; FishingTime.DUSK -> Color(0xFFFFB86A); FishingTime.NIGHT -> Color(0xFFB8CCFF) }
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(glow.copy(alpha = .5f), Color.Transparent), orb, orbR * 5f), orbR * 5f, orb)
    drawCircle(when (time) { FishingTime.DAY -> Color(0xFFFFFDF0); FishingTime.DUSK -> Color(0xFFFFC46A); FishingTime.NIGHT -> Color(0xFFF2F0E2) }, orbR, orb)
    if (time != FishingTime.NIGHT) for (i in 0 until 4) { val x = ((scatter(i, 2) * 1.4f + t * .005f) % 1.4f - .2f) * size.width; drawPuffCloud(Offset(x, hz * (.15f + .35f * scatter(i, 3))), size.minDimension * (.035f + .03f * scatter(i, 5)), (if (time == FishingTime.DUSK) Color(0xFFFFC2A8) else Color.White).copy(alpha = .85f)) }
    // The far shore: wooded hills on the lake, a headland with a lighthouse at sea.
    val slide = -v.left * v.ppm * .15f; val path = Path()
    val far = when (time) { FishingTime.DAY -> Color(0xFF6E9A86); FishingTime.DUSK -> Color(0xFF6A4A6A); FishingTime.NIGHT -> Color(0xFF141C34) }
    if (spot.water == FishingWater.LAKE) {
        drawRidge(slide, hz, hz * .22f, far, far.lit(-.1f), path) { x -> .5f + .5f * abs(sin(x * 2.3f + 1f)) }
        for (i in 0 until 50) { val x = ((i / 50f) * size.width * 1.2f + slide) % (size.width * 1.2f) - size.width * .1f; val h = hz * (.06f + .05f * scatter(i, 7)); drawPath(Path().apply { moveTo(x, hz - h); lineTo(x + h * .3f, hz); lineTo(x - h * .3f, hz); close() }, far.lit(-.25f)) }
    } else {
        drawRidge(slide, hz, hz * .12f, far.lit(.05f), far, path) { x -> (1f - x).coerceIn(0f, 1f).let { if (it > .55f) .3f + it * .7f else 0f } }
        val lh = Offset(size.width * .14f + slide, hz - hz * .12f); val lw = size.minDimension * .014f
        drawRect(Color(0xFFF2F0EA), Offset(lh.x - lw, lh.y - lw * 9f), Size(lw * 2f, lw * 9f)); drawRect(Color(0xFFD83A30), Offset(lh.x - lw, lh.y - lw * 6f), Size(lw * 2f, lw * 1.6f)); drawRect(Color(0xFFD83A30), Offset(lh.x - lw, lh.y - lw * 2.8f), Size(lw * 2f, lw * 1.6f))
        if (time != FishingTime.DAY) { val a = t * 1.2f; val lamp = Offset(lh.x, lh.y - lw * 10f); drawPath(Path().apply { moveTo(lamp.x, lamp.y); lineTo(lamp.x + cos(a) * size.width, lamp.y - size.height * .05f); lineTo(lamp.x + cos(a) * size.width, lamp.y + size.height * .03f); close() }, Color(0x33FFF2B0)); drawCircle(Color(0xFFFFF2B0), lw * 1.2f, lamp) }
        // A sail far out.
        val sx = ((t * .01f + .5f) % 1.3f - .15f) * size.width; drawPath(Path().apply { moveTo(sx, hz - hz * .1f); lineTo(sx + hz * .05f, hz - 2f); lineTo(sx - hz * .03f, hz - 2f); close() }, Color.White.copy(alpha = if (time == FishingTime.NIGHT) .3f else .9f))
    }
    // Birds by day, bats at dusk.
    if (time != FishingTime.NIGHT) for (i in 0 until 3) { val x = ((scatter(i, 9) + t * .025f) % 1.2f - .1f) * size.width; val y = hz * (.3f + .2f * scatter(i, 11)) + sin(t * 2f + i) * 4f; val w = size.minDimension * .014f; val flap = sin(t * 8f + i * 2f) * w * .5f
        drawPath(Path().apply { moveTo(x - w, y - flap); quadraticTo(x - w * .5f, y - w * .6f, x, y); quadraticTo(x + w * .5f, y - w * .6f, x + w, y - flap) }, Color(0xFF2E3442).copy(alpha = .7f), style = Stroke(w * .2f, cap = StrokeCap.Round)) }
}

private fun DrawScope.drawFishingWater(c: FishingScene, v: FishingView, time: FishingTime, spot: FishingSpot) {
    val t = c.clock; val bottomY = v.y(spot.depth)
    val sea = spot.water == FishingWater.SEA
    val top = when (time) { FishingTime.DAY -> if (sea) Color(0xFF2A8AB8) else Color(0xFF3E8A8A); FishingTime.DUSK -> if (sea) Color(0xFF3A4A7A) else Color(0xFF4A5A6A); FishingTime.NIGHT -> Color(0xFF0E1A34) }
    val deep = when (time) { FishingTime.DAY -> if (sea) Color(0xFF0E3A5E) else Color(0xFF1E4A3E); FishingTime.DUSK -> Color(0xFF1A2440); FishingTime.NIGHT -> Color(0xFF040A18) }
    drawRect(Brush.verticalGradient(listOf(top, deep), v.surface, bottomY), Offset(0f, v.surface), Size(size.width, size.height - v.surface))
    // Light shafts down from the surface by day.
    if (time == FishingTime.DAY) for (i in 0 until 6) { val x = ((scatter(i, 3) * size.width * 1.3f + sin(t * .3f + i) * size.width * .03f) - v.left * v.ppm * .2f) % (size.width * 1.3f) - size.width * .15f; val w = size.width * (.03f + .04f * scatter(i, 4))
        drawPath(Path().apply { moveTo(x, v.surface); lineTo(x + w, v.surface); lineTo(x + w * 2.4f + size.width * .05f, bottomY); lineTo(x + w * .6f + size.width * .05f, bottomY); close() }, Brush.verticalGradient(listOf(Color.White.copy(alpha = .12f), Color.Transparent), v.surface, bottomY)) }
    // The reflection of the sun or moon: a column of glints.
    val glint = when (time) { FishingTime.DAY -> Color.White; FishingTime.DUSK -> Color(0xFFFFC27A); FishingTime.NIGHT -> Color(0xFFD8E2FF) }
    val gx = size.width * (if (time == FishingTime.DUSK) .7f else if (time == FishingTime.NIGHT) .82f else .78f)
    for (i in 0 until 14) { val y = v.surface + i * 2.2f * density; val w = size.width * (.02f + .02f * i / 14f) * (1f + .5f * sin(t * 2f + i)); drawLine(glint.copy(alpha = .5f - i * .03f), Offset(gx - w, y), Offset(gx + w, y), 1.4f * density) }
    // The bottom: mud and weed in the lake, sand, rocks and kelp at sea.
    val bed = Path().apply { moveTo(0f, size.height); for (i in 0..24) { val m = v.left + i / 24f * (size.width / v.ppm); lineTo(v.x(m), v.y(spot.depth - .25f * abs(sin(m * .7f)) - .15f * sin(m * 2.3f))) }; lineTo(size.width, size.height); close() }
    drawPath(bed, Brush.verticalGradient(when (time) { FishingTime.NIGHT -> listOf(Color(0xFF1A1E24), Color(0xFF0A0C10)); else -> if (sea) listOf(Color(0xFFC8B48A), Color(0xFF7A6A4A)) else listOf(Color(0xFF6A5A3A), Color(0xFF3A3020)) }, bottomY - v.ppy, size.height))
    val n0 = v.left.toInt() - 1
    for (i in n0 until n0 + (size.width / v.ppm).toInt() + 3) {
        val m = i.toFloat(); if (m < 1f) continue; val k = scatter(i, 5)
        val base = v.at(m + k, spot.depth - .2f)
        if (k < .45f) { val hgt = (1.0f + 1.6f * scatter(i, 6)) * min(v.ppy, v.ppm * 1.25f) * (if (sea) .8f else 1f); val sway = sin(t * 1.1f + i) * v.ppm * .25f
            drawPath(Path().apply { moveTo(base.x, base.y); quadraticTo(base.x + sway, base.y - hgt * .5f, base.x + sway * 1.6f, base.y - hgt) }, (if (sea) Color(0xFF7A6A2A) else Color(0xFF3E7A3A)).let { if (time == FishingTime.NIGHT) it.lit(-.6f) else it }, style = Stroke(v.ppm * .09f, cap = StrokeCap.Round))
            drawPath(Path().apply { moveTo(base.x + v.ppm * .15f, base.y); quadraticTo(base.x + sway * .6f + v.ppm * .3f, base.y - hgt * .4f, base.x + sway + v.ppm * .2f, base.y - hgt * .7f) }, (if (sea) Color(0xFF8A7A3A) else Color(0xFF4E8A42)).let { if (time == FishingTime.NIGHT) it.lit(-.6f) else it }, style = Stroke(v.ppm * .07f, cap = StrokeCap.Round)) }
        else if (k < .62f) drawOval((if (sea) Color(0xFF8A8478) else Color(0xFF5A5448)).let { if (time == FishingTime.NIGHT) it.lit(-.6f) else it }, base - Offset(v.ppm * .45f, v.ppy * .3f), Size(v.ppm * .9f, v.ppy * .45f))
    }
    // Bubbles rising.
    for (i in 0 until 12) { val m = v.left + scatter(i, 7) * size.width / v.ppm; val k = (t * .15f + scatter(i, 8)) % 1f; val d = spot.depth * (1f - k); drawCircle(Color.White.copy(alpha = .25f * (1f - k)), (1.5f + 2f * scatter(i, 9)) * density, v.at(m + sin(t + i) * .1f, d), style = Stroke(density)) }
    // The surface: a bright line that rolls, with rings where something broke it.
    val wave = Path().apply { moveTo(0f, v.surface); var x = 0f; while (x <= size.width) { lineTo(x, v.surface + sin(x / (v.ppm * 1.6f) + t * 1.8f) * v.ppm * .04f); x += 6f } }
    drawPath(wave, Color.White.copy(alpha = if (time == FishingTime.NIGHT) .3f else .6f), style = Stroke(1.5f * density))
    for ((x, at) in c.rings) { val k = ((c.clock - at) / 2.2f).coerceIn(0f, 1f); val r = (.2f + 1.6f * k) * v.ppm; val cc = v.at(x, 0f); drawOval(Color.White.copy(alpha = .6f * (1f - k)), cc - Offset(r, r * .14f), Size(r * 2f, r * .28f), style = Stroke(1.4f * density)) }
    if (spot.water == FishingWater.LAKE) for (i in 0 until 5) { val m = 5f + scatter(i, 12) * 22f; val p = v.at(m, 0f); if (p.x < -40f || p.x > size.width + 40f) continue; val r = v.ppm * (.35f + .2f * scatter(i, 13))
        drawOval(Color(0xFF3E7A3A).let { if (time == FishingTime.NIGHT) it.lit(-.55f) else it }, p - Offset(r, r * .18f), Size(r * 2f, r * .36f)); if (i % 2 == 0) drawCircle(Color(0xFFF6E0EA).let { if (time == FishingTime.NIGHT) it.lit(-.5f) else it }, r * .2f, p - Offset(-r * .2f, r * .12f)) }
    if (time == FishingTime.NIGHT) for (i in 0 until 10) { val x = (scatter(i, 14) * size.width + sin(t * .4f + i) * 30f); val y = v.surface * (.6f + .35f * scatter(i, 15)) + cos(t * .6f + i) * 12f; val a = (sin(t * 2.4f + i * 1.7f) * .5f + .5f); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFE6FF8A).copy(alpha = .7f * a), Color.Transparent), Offset(x, y), 8f * density), 8f * density, Offset(x, y)) }
}

private fun DrawScope.drawFishingLine(c: FishingScene, v: FishingView, time: FishingTime) {
    val p = c.pond; val tip = fishingTip(c, v)
    val lineCol = if (time == FishingTime.NIGHT) Color(0xCCE8F0FF) else Color(0xDDFFFFFF)
    when (p.phase) {
        FishingPhase.READY, FishingPhase.AIM -> { val hang = tip + Offset(0f, v.ppm * 1.1f); drawLine(lineCol, tip, hang, density); drawFishingFloat(c, hang, time) }
        FishingPhase.FLY -> { val f = v.at(p.floatX, p.floatY); drawPath(Path().apply { moveTo(tip.x, tip.y); quadraticTo((tip.x + f.x) / 2, min(tip.y, f.y) - v.ppm, f.x, f.y) }, lineCol, style = Stroke(density)); drawFishingFloat(c, f, time) }
        FishingPhase.WAIT, FishingPhase.REEL_IN -> {
            val bob = sin(c.clock * 2.2f) * .03f + p.dip * .14f * (if (p.dip > .9f) 2.2f else 1f)
            val f = v.at(p.floatX, bob); val sag = v.ppm * .9f
            drawPath(Path().apply { moveTo(tip.x, tip.y); quadraticTo((tip.x + f.x) / 2, max(tip.y, f.y) + sag * .3f, f.x, f.y - v.ppm * .1f) }, lineCol, style = Stroke(density))
            drawLine(lineCol.copy(alpha = .35f), f, v.at(p.floatX, p.baitDepth), density * .8f)
            fishingHook(v.at(p.floatX, p.baitDepth), v.ppm)
            drawFishingFloat(c, f, time); c.floatPx[0] = f
        }
        FishingPhase.HOOKED -> {
            val fish = p.hooked; val fp = if (fish != null) v.at(fish.x - fish.dir * fish.length * .45f, fish.y) else v.at(p.floatX, 1f)
            val sur = v.at(p.floatX - (p.floatX * .15f), 0f)
            val sag = (1f - p.tension).coerceIn(0f, 1f) * v.ppm * .8f
            drawPath(Path().apply { moveTo(tip.x, tip.y); quadraticTo((tip.x + sur.x) / 2, (tip.y + sur.y) / 2 + sag, sur.x, sur.y) }, if (p.tension > 1f) Color(0xFFFF8A7A) else lineCol, style = Stroke(density * (1f + p.tension * .5f)))
            drawLine(lineCol.copy(alpha = .6f), sur, fp, density)
            if (fish != null) drawFishingFish(v.at(fish.x, fish.y), fish.length * v.ppm * 2.1f, fish.dir, fish.kind, c.clock * 2.5f, if (time == FishingTime.NIGHT) .7f else 1f)
            c.floatPx[0] = sur
        }
        FishingPhase.LANDED, FishingPhase.LOST -> { val hang = tip + Offset(0f, v.ppm * 1.1f); drawLine(lineCol, tip, hang, density); drawFishingFloat(c, hang, time) }
    }
}

private fun DrawScope.fishingHook(at: Offset, ppm: Float) { drawArc(Color(0xFFB8B8C0), 0f, 200f, false, at - Offset(ppm * .05f, ppm * .05f), Size(ppm * .1f, ppm * .1f), style = Stroke(ppm * .015f)); drawCircle(Color(0xFFE8C46A), ppm * .035f, at + Offset(0f, ppm * .02f)) }

private fun DrawScope.drawFishingFloat(c: FishingScene, at: Offset, time: FishingTime) {
    val s = size.minDimension * .022f
    drawOval(Color.White, at - Offset(s * .35f, 0f), Size(s * .7f, s * .9f))
    drawOval(Color(0xFFE8322E), at - Offset(s * .3f, s * .9f), Size(s * .6f, s * 1.0f))
    drawLine(Color(0xFFE8322E), at - Offset(0f, s * .8f), at - Offset(0f, s * 1.5f), s * .18f, StrokeCap.Round)
    if (time == FishingTime.NIGHT) { val tip = at - Offset(0f, s * 1.5f); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xCCB8FF6A), Color.Transparent), tip, s * 1.6f), s * 1.6f, tip); drawCircle(Color(0xFFE6FFB0), s * .22f, tip) }
}

/** Where the rod's tip is on the picture. */
private fun fishingTip(c: FishingScene, v: FishingView): Offset {
    val hand = fishingHand(c, v); val len = 3.3f * v.ppm; val a = c.rodAngle + c.rodBend * .25f
    return hand + Offset(cos(a) * len * .95f, -sin(a) * len * .95f)
}
// The line, grip and projected wrists use the same pivot, including the cast and the reel stroke.
private fun grip(c: FishingScene): V3 {
    val lift = ((c.rodAngle - .6f) / 1.65f).coerceIn(0f, 1f)
    val reel = if (c.pond.phase == FishingPhase.HOOKED && c.pond.reeling) sin(c.clock * 12f) else 0f
    return V3(0f, (if (c.pond.spot.boat) .95f else 1.16f) + lift * .34f + reel * .024f,
        .415f - lift * .20f - .045f * c.rodBend)
}

private fun fishingHand(c: FishingScene, v: FishingView): Offset {
    val hand = grip(c)
    return v.at(-1.05f + hand.z, (if (c.pond.spot.boat) -.15f else -.85f) - hand.y)
}

private fun DrawScope.drawFishingAngler(c: FishingScene, v: FishingView, spot: FishingSpot, time: FishingTime) {
    val night = time == FishingTime.NIGHT; val dim = if (night) .35f else if (time == FishingTime.DUSK) .15f else 0f
    val standY = if (spot.boat) -.15f else -.85f // metres above the water where the feet are
    val feet = v.at(-1.05f, standY)
    // The bank or the boat under the angler.
    when {
        spot.boat -> { val l = v.at(-3.4f, -.35f); val r = v.at(1.0f, -.35f); val keel = v.at(-1.2f, .45f)
            drawPath(Path().apply { moveTo(l.x, l.y); lineTo(r.x, r.y); quadraticTo(r.x - v.ppm * .3f, keel.y, keel.x, keel.y); quadraticTo(l.x + v.ppm * .4f, keel.y, l.x, l.y); close() }, Brush.verticalGradient(listOf(Color(0xFFB8502E).lit(-dim), Color(0xFF6A2A18).lit(-dim)), l.y, keel.y))
            drawLine(Color(0xFFF2E6C8).lit(-dim), l, r, v.ppm * .12f, StrokeCap.Round) }
        spot.water == FishingWater.LAKE -> { val edge = v.x(0f); drawPath(Path().apply { moveTo(-10f, v.y(-.8f)); lineTo(edge - v.ppm * .2f, v.y(-.85f)); quadraticTo(edge + v.ppm * .5f, v.y(-.5f), edge + v.ppm * .9f, v.y(1.6f)); lineTo(edge + v.ppm * .3f, size.height); lineTo(-10f, size.height); close() }, Brush.verticalGradient(listOf(Color(0xFF5E8A3A).lit(-dim * 1.4f), Color(0xFF4A3A22).lit(-dim)), v.y(-.9f), v.y(2f)))
            for (i in 0 until 16) { val x = v.x(-2.6f + i * .2f); val h = v.ppm * (.8f + .7f * scatter(i, 4)); val sway = sin(c.clock * 1.3f + i) * v.ppm * .08f; drawLine(Color(0xFF6E8A3A).lit(-dim * 1.5f), Offset(x, v.y(-.8f)), Offset(x + sway, v.y(-.8f) - h), v.ppm * .04f, StrokeCap.Round); if (i % 4 == 0) drawRoundRect(Color(0xFF6A4A2A).lit(-dim), Offset(x + sway - v.ppm * .04f, v.y(-.8f) - h - v.ppm * .1f), Size(v.ppm * .08f, v.ppm * .25f), CornerRadius(v.ppm * .04f)) } }
        else -> { val edge = v.x(0f); drawRect(Brush.verticalGradient(listOf(Color(0xFF9A948A).lit(-dim * 1.3f), Color(0xFF5A564E).lit(-dim)), v.y(-.85f), size.height), Offset(-10f, v.y(-.85f)), Size(edge + 10f, size.height))
            for (j in 0 until 8) for (i in 0 until 6) { val x = edge - (i + (j % 2) * .5f) * v.ppm * .8f; val y = v.y(-.85f) + j * v.ppm * .45f; drawRect(Color.Black.copy(alpha = .12f), Offset(x - v.ppm * .8f, y), Size(v.ppm * .8f, v.ppm * .45f), style = Stroke(density)) }
            drawRect(Color(0xFF7A746A).lit(-dim), Offset(edge - v.ppm * .3f, v.y(-1.35f)), Size(v.ppm * .3f, v.ppm * .5f)) }
    }
    // A lantern at night beside the angler.
    if (night) { val l = v.at(-2.1f, standY - .3f); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0x88FFC46A), Color.Transparent), l, v.ppm * 2.2f), v.ppm * 2.2f, l); drawRoundRect(Color(0xFFFFD890), l - Offset(v.ppm * .08f, v.ppm * .12f), Size(v.ppm * .16f, v.ppm * .24f), CornerRadius(v.ppm * .04f)) }
    // The angler, side-on, facing the water.
    val h = size.height; val zoom = v.ppm * 8f / h
    val cam = SportCamera().apply { this.zoom = zoom; mid = .5f; fit(size); look(V3(0f, 1f, -8f), V3(0f, 1f, 0f)) }
    val o = cam.at(V3(0f, 0f, 0f)); val p = c.pond
    val castK = ((c.rodAngle - .6f) / 1.6f).coerceIn(0f, 1f)
    val pivot = grip(c)
    val along = V3(0f, sin(c.rodAngle), cos(c.rodAngle))
    val turning = if (p.phase == FishingPhase.HOOKED && p.reeling) .041f else 0f
    val wind = V3(.055f, turning * sin(c.clock * 12f), turning * cos(c.clock * 12f))
    val pose = Pose(hip = V3(0f, if (spot.boat) .65f else .875f, -.055f * c.rodBend),
        lean = V3(0f, .49f, .142f - .09f * castK - .085f * c.rodBend), turn = -.12f * castK,
        lh = pivot + along * .036f - V3(.045f, 0f, 0f), rh = pivot - along * .084f + wind,
        lf = V3(-.14f, .07f, .14f), rf = V3(.14f, .07f, -.12f),
        nod = -.17f + .25f * castK + .08f * c.rodBend)
    translate(feet.x - o.x, feet.y - o.y) { drawFigure(cam, V3(0f, 0f, 0f), FishingPi / 2, pose, FishingKit, dim = dim) }
    // The rod: from the hands to the tip, bent toward the line.
    val hand = fishingHand(c, v)
    drawLine(Color(0xFF624331), hand + Offset(-along.z, along.y) * (v.ppm * .24f), hand, v.ppm * .044f, StrokeCap.Round)
    val tip = fishingTip(c, v); val bendTo = if (p.phase == FishingPhase.HOOKED) v.at(p.floatX, 0f) else tip + Offset(0f, v.ppm)
    val mid = Offset((hand.x + tip.x) / 2, (hand.y + tip.y) / 2); val pullDir = (bendTo - tip).let { it / max(1f, it.getDistance()) }; val ctrl = mid + pullDir * (c.rodBend * v.ppm * .6f)
    drawPath(Path().apply { moveTo(hand.x, hand.y); quadraticTo(ctrl.x, ctrl.y, tip.x, tip.y) }, Color(0xFF2A2A30), style = Stroke(v.ppm * .06f, cap = StrokeCap.Round))
    drawPath(Path().apply { moveTo(hand.x, hand.y); quadraticTo(ctrl.x, ctrl.y, tip.x, tip.y) }, Color(0xFFC8A060).copy(alpha = .5f), style = Stroke(v.ppm * .02f, cap = StrokeCap.Round))
    drawCircle(Color(0xFF9AA0A8), v.ppm * .09f, hand + Offset(v.ppm * .1f, v.ppm * .12f))
}

/** A fish drawn from its kind: body, fins, tail, pattern and eye. [len] is its length in pixels, [dir] 1 faces right. */
internal fun DrawScope.drawFishingFish(at: Offset, len: Float, dir: Float, k: FishingKind, t: Float, light: Float, alphaBody: Float = 1f) {
    if (len < 2f) return
    val sil = light <= 0f
    fun col(c: Long) = if (sil) Color(0xFF2A3A4A) else Color(c).lit(-(1f - light) * .5f)
    val L = len; val H = L * k.tall; val wag = sin(t * (if (k.snake) 5f else 8f)) * (if (k.snake) .12f else .08f)
    scale(if (dir >= 0f) 1f else -1f, 1f, at) {
        translate(at.x, at.y) {
            val nose = Offset(L * .5f, 0f); val tailBase = Offset(-L * .32f, 0f)
            if (k.snake) {
                val body = Path(); val n = 14
                val top = (0..n).map { i -> val u = i / n.toFloat(); val x = L * .5f - u * L; Offset(x, -H * .5f * (1f - u * .6f) + sin(u * 6f + t * 5f) * H * .4f * u) }
                val bot = (0..n).map { i -> val u = i / n.toFloat(); val x = L * .5f - u * L; Offset(x, H * .5f * (1f - u * .6f) + sin(u * 6f + t * 5f) * H * .4f * u) }
                body.moveTo(top[0].x, top[0].y); top.forEach { body.lineTo(it.x, it.y) }; bot.reversed().forEach { body.lineTo(it.x, it.y) }; body.close()
                drawPath(body, Brush.verticalGradient(listOf(col(k.back), col(k.side), col(k.belly)), -H * .5f, H * .5f), alpha = alphaBody)
                drawPath(Path().apply { moveTo(top[3].x, top[3].y); top.drop(3).forEach { lineTo(it.x, it.y - H * .25f) }; bot.reversed().dropLast(3).forEach { lineTo(it.x, it.y + H * .25f) } }, col(k.fin).copy(alpha = .5f), style = Stroke(H * .12f))
                if (k.whiskers) for (s in listOf(-1f, 1f)) drawLine(col(k.back), Offset(L * .47f, H * .1f), Offset(L * .62f, H * (.3f + s * .25f)), max(1f, H * .06f), StrokeCap.Round)
            } else if (k.flat) {
                drawOval(col(k.fin).copy(alpha = .7f), Offset(-L * .45f, -H * .62f), Size(L * .9f, H * 1.24f))
                drawOval(Brush.verticalGradient(listOf(col(k.back), col(k.side)), -H * .5f, H * .5f), Offset(-L * .38f, -H * .5f), Size(L * .82f, H))
                drawPath(Path().apply { moveTo(-L * .36f, 0f); lineTo(-L * .55f, -H * .3f + wag * H); lineTo(-L * .55f, H * .3f + wag * H); close() }, col(k.fin))
            } else {
                val body = Path().apply {
                    moveTo(nose.x, nose.y + H * .05f)
                    cubicTo(L * .42f, -H * .55f, -L * .05f, -H * .62f, tailBase.x, -H * .12f)
                    lineTo(tailBase.x, H * .12f)
                    cubicTo(-L * .05f, H * .55f, L * .38f, H * .5f, nose.x, nose.y + H * .08f); close()
                }
                // Tail, forked or round.
                val ty = wag * H * 2f
                drawPath(Path().apply { moveTo(tailBase.x + L * .02f, -H * .1f); lineTo(-L * .5f, -H * .48f + ty); lineTo(-L * (.5f - .1f * k.fork), ty); lineTo(-L * .5f, H * .48f + ty); lineTo(tailBase.x + L * .02f, H * .1f); close() }, col(k.fin))
                // Back fins: spiny or soft; belly fins.
                if (k.spiky) { drawPath(Path().apply { moveTo(L * .2f, -H * .45f); for (i in 0..5) { lineTo(L * (.18f - i * .05f), -H * (.82f - (i % 2) * .12f)); lineTo(L * (.16f - i * .05f), -H * .5f) }; close() }, col(k.fin)) }
                else drawPath(Path().apply { moveTo(L * .12f, -H * .48f); quadraticTo(L * .0f, -H * .9f, -L * .12f, -H * .44f); close() }, col(k.fin))
                drawPath(Path().apply { moveTo(-L * .05f, H * .42f); quadraticTo(-L * .14f, H * .75f, -L * .2f, H * .35f); close() }, col(k.fin))
                drawPath(body, Brush.verticalGradient(listOf(col(k.back), col(k.side), col(k.belly)), -H * .5f, H * .5f), alpha = alphaBody)
                clipPath(body) {
                    when (k.pattern) {
                        FishingPattern.STRIPES -> for (i in 0 until 7) { val x = L * (.3f - i * .09f); drawLine(col(k.back).copy(alpha = .55f), Offset(x, -H * .6f), Offset(x - L * .05f, -H * .05f), H * .06f) }
                        FishingPattern.BARS -> for (i in 0 until 6) { val x = L * (.25f - i * .1f); drawLine(col(k.back).copy(alpha = .5f), Offset(x, -H * .6f), Offset(x, H * .25f), H * .1f) }
                        FishingPattern.SPOTS -> for (i in 0 until 12) drawOval(col(k.belly).copy(alpha = .55f), Offset(L * (.3f - scatter(i, k.id) * .6f), -H * (.4f - scatter(i, k.id + 9) * .6f)), Size(H * .12f, H * .07f))
                        FishingPattern.DOTS -> for (i in 0 until 18) drawCircle(col(k.back).copy(alpha = .65f), H * .035f, Offset(L * (.3f - scatter(i, k.id) * .62f), -H * (.45f - scatter(i, k.id + 9) * .55f)))
                        FishingPattern.SCALES -> for (i in 0 until 7) for (j in 0 until 3) drawArc(Color.White.copy(alpha = .14f), 90f, 180f, false, Offset(L * (.28f - i * .08f), -H * (.3f - j * .22f)), Size(L * .06f, H * .2f), style = Stroke(max(.6f, H * .02f)))
                        FishingPattern.PLAIN -> {}
                    }
                    drawLine(Color.White.copy(alpha = .22f), Offset(L * .35f, -H * .08f), Offset(tailBase.x, -H * .02f), max(1f, H * .03f))
                    drawOval(Color.White.copy(alpha = .18f), Offset(-L * .1f, -H * .45f), Size(L * .4f, H * .2f))
                }
                // Gill line, the long jaw of a pike or garfish, and whiskers.
                drawArc(Color.Black.copy(alpha = .25f), -70f, 140f, false, Offset(L * .2f, -H * .3f), Size(L * .1f, H * .6f), style = Stroke(max(1f, H * .025f)))
                if (k.beak) drawPath(Path().apply { moveTo(L * .45f, -H * .05f); lineTo(L * .68f, H * .02f); lineTo(L * .45f, H * .1f); close() }, col(k.side))
                if (k.whiskers) for (s in listOf(-1f, 1f)) drawLine(col(k.back), Offset(L * .46f, H * .12f), Offset(L * .58f, H * (.28f + s * .14f)), max(1f, H * .03f), StrokeCap.Round)
            }
            // The eye.
            val eye = if (k.snake) Offset(L * .42f, -H * .12f) else if (k.flat) Offset(L * .26f, -H * .18f) else Offset(L * .36f, -H * .14f)
            val er = max(1.2f, (if (k.snake) H * .22f else H * .1f).coerceAtMost(L * .04f))
            drawCircle(if (sil) Color(0xFF3A4A5A) else Color(0xFFF6F2E0), er, eye); if (!sil) { drawCircle(Color(0xFF14141A), er * .62f, eye); drawCircle(Color.White, er * .25f, eye - Offset(er * .25f, er * .25f)) }
        }
    }
}

private fun DrawScope.drawFishingTension(c: FishingScene, ink: TextMeasurer) {
    val p = c.pond; val w = size.width * .62f; val h = max(10f * density, size.height * .022f); val tl = Offset((size.width - w) / 2, size.height * .06f)
    drawRoundRect(Color.Black.copy(alpha = .45f), tl - Offset(4f, 4f), Size(w + 8f, h + 8f), CornerRadius(h))
    drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFF4CD07A), Color(0xFFFFD23F), Color(0xFFFF4A3A)), tl.x, tl.x + w), tl, Size(w, h), CornerRadius(h / 2), alpha = .35f)
    val k = (p.tension / 1.3f).coerceIn(0f, 1f); val col = if (p.tension > 1f) Color(0xFFFF4A3A) else if (p.tension > .75f) Color(0xFFFFB23F) else Color(0xFF4CD07A)
    val flash = if (p.tension > 1f) (.6f + .4f * sin(c.clock * 30f)) else 1f
    drawRoundRect(col.copy(alpha = flash), tl, Size(w * k, h), CornerRadius(h / 2))
    drawLine(Color.White, Offset(tl.x + w / 1.3f, tl.y - 3f), Offset(tl.x + w / 1.3f, tl.y + h + 3f), 2f * density)
    duel2pText(ink, if (p.tension > 1f) "Let go!" else "Line", Offset(size.width / 2, tl.y + h * 2.4f), h * 1.3f, if (p.tension > 1f) Color(0xFFFFB0A0) else Color.White)
    // The fish's strength left, as a small bar under it.
    drawRoundRect(Color.Black.copy(alpha = .35f), Offset(tl.x, tl.y + h * 3.6f), Size(w * .4f, h * .5f), CornerRadius(h)); drawRoundRect(Color(0xFF9EE7FF), Offset(tl.x, tl.y + h * 3.6f), Size(w * .4f * p.stamina, h * .5f), CornerRadius(h))
}

private fun DrawScope.drawFishingPower(c: FishingScene, ink: TextMeasurer, v: FishingView) {
    val p = c.pond; val hand = fishingHand(c, v); val r = v.ppm * 1.2f
    drawArc(Color.Black.copy(alpha = .3f), 200f, 140f, false, hand - Offset(r, r), Size(r * 2, r * 2), style = Stroke(r * .14f, cap = StrokeCap.Round))
    drawArc(Brush.sweepGradient(listOf(Color(0xFF4CD07A), Color(0xFFFFD23F), Color(0xFFFF7A3A)), hand), 200f, 140f * p.pull, false, hand - Offset(r, r), Size(r * 2, r * 2), style = Stroke(r * .14f, cap = StrokeCap.Round))
    duel2pText(ink, "${(3f + p.pull * (p.reach - 3f)).toInt()} m", hand - Offset(0f, r * 1.35f), r * .4f, Color.White)
}

private fun DrawScope.drawFishingCard(c: FishingScene, ink: TextMeasurer, f: FishingFish) {
    val k = ((c.clock - c.cardAt) / .35f).coerceIn(0f, 1f); val e = 1f - (1f - k) * (1f - k) * (1f - 2.2f * k).coerceAtLeast(0f)
    val w = min(size.width * .86f, size.height * .9f); val h = w * .62f; val tl = Offset((size.width - w) / 2, size.height * .5f - h / 2 + (1f - e) * size.height * .2f)
    drawRoundRect(Color.Black.copy(alpha = .3f * e), tl + Offset(0f, 8f), Size(w, h), CornerRadius(w * .06f))
    drawRoundRect(Color(0xFFFFF7E6).copy(alpha = e), tl, Size(w, h), CornerRadius(w * .06f))
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF8FD0E6), Color(0xFF3A8AB0)), tl.y + h * .1f, tl.y + h * .62f), tl + Offset(w * .05f, h * .08f), Size(w * .9f, h * .56f), CornerRadius(w * .04f), alpha = e)
    val fl = w * .78f / f.kind.long.coerceAtLeast(1f); drawFishingFish(Offset(size.width / 2, tl.y + h * .36f), fl, 1f, f.kind, c.clock * 1.5f, 1f)
    val name = ink.measure(f.kind.name, androidx.compose.ui.text.TextStyle(fontSize = (w * .075f / density).sp, fontWeight = FontWeight.Black, color = Color(0xFF2A1E14)))
    drawText(name, topLeft = Offset(size.width / 2 - name.size.width / 2, tl.y + h * .67f), alpha = e)
    val sub = ink.measure("${fmtKg(f.kg)}  ·  ${(f.length * 100).toInt()} cm" + if (c.fresh) "  ·  New in your log!" else "", androidx.compose.ui.text.TextStyle(fontSize = (w * .042f / density).sp, fontWeight = FontWeight.Bold, color = if (c.fresh) Color(0xFFB8501E) else Color(0xFF6A5A48)))
    drawText(sub, topLeft = Offset(size.width / 2 - sub.size.width / 2, tl.y + h * .82f), alpha = e)
    if (c.fresh) for (i in 0 until 10) { val a = i / 10f * 2 * FishingPi + c.clock; val r = w * .55f * e; drawCircle(Color(0xFFFFD23F).copy(alpha = .6f * e), w * .008f, Offset(size.width / 2 + cos(a) * r, tl.y + h * .4f + sin(a) * r * .5f)) }
}

// ==================== HOW TO PLAY AND COVER ====================

private fun DrawScope.fishingMoment(t: Float, ink: TextMeasurer, spot: FishingSpot, time: FishingTime, script: (FishingPond, FishingScene, Float) -> Unit) {
    val p = FishingPond(spot, time, 21); val c = FishingScene(p); var k = 0f
    while (k < t) { script(p, c, k); p.step(Fishing.DT); val want = when (p.phase) { FishingPhase.AIM -> 1.9f + p.pull * .7f; FishingPhase.FLY -> .5f; FishingPhase.HOOKED -> .9f; FishingPhase.READY -> 1.25f; else -> .62f }
        c.rodAngle += (want - c.rodAngle) * .15f; c.rodBend += ((if (p.phase == FishingPhase.HOOKED) p.tension.coerceAtMost(1.3f) else 0f) - c.rodBend) * .1f; c.clock = k
        val aspect = size.width / size.height; val viewW = (aspect * 13f).coerceIn(9f, 28f); val out = p.phase != FishingPhase.READY && p.phase != FishingPhase.AIM
        c.viewL += ((if (out) (p.floatX - viewW * .62f).coerceIn(-3f, max(-3f, p.reach + 4f - viewW)) else -3f) - c.viewL) * .06f; k += Fishing.DT }
    c.clock = t; drawFishingScene(c, ink, FishingState(1), false)
}

internal val FishingGuide = listOf(
    GuidePage("Pull back to cast", "Touch, pull back and let go. The longer the pull, the further the float lands.", 3.2f) { t, ink ->
        fishingMoment(t, ink, FishingSpot.LAKE_SHORE, FishingTime.DAY) { p, _, k -> if (k < 1.2f) p.aim(k / 1.4f) else if (p.phase == FishingPhase.AIM) p.cast { _, _ -> } }
        if (t < 1.2f) drawFinger(Offset(size.width * (.5f - t * .15f), size.height * (.55f + t * .1f)), size.height * .1f, 1f, true)
    },
    GuidePage("Strike when it goes under", "A fish nibbles first and the float twitches. Tap when the float goes right under.", 3.4f) { t, ink ->
        fishingMoment(t + 1f, ink, FishingSpot.LAKE_SHORE, FishingTime.DUSK) { p, _, k -> if (k < .3f) p.aim(.4f) else if (p.phase == FishingPhase.AIM) p.cast { _, _ -> } }
    },
    GuidePage("Reel with care", "Hold to reel in. When the fish pulls hard and the line goes red, let go or it snaps.", 3.6f) { t, ink ->
        fishingMoment(t + .5f, ink, FishingSpot.SEA_BOAT, FishingTime.DAY) { p, _, k ->
            if (k < .2f) { p.aim(.3f) } else if (p.phase == FishingPhase.AIM) p.cast { _, _ -> }
            if (p.phase == FishingPhase.WAIT && k > 1.2f) { val f = p.fish.minByOrNull { abs(it.x - p.floatX) }; if (f != null) { f.x = p.floatX; f.y = p.baitDepth; f.nibbles = 9 } ; p.strike { _, _ -> } }
            if (p.phase == FishingPhase.HOOKED) p.reel(p.tension < .85f)
        }
        drawFinger(Offset(size.width * .6f, size.height * .8f), size.height * .1f, 1f, (t % 1.5f) < 1f)
    },
    GuidePage("Fill your log book", "${Fishing.kinds.size} kinds of fish live in lake and sea, by day, at dusk and at night. Catch them all.", 3.0f) { t, ink ->
        drawRect(Brush.verticalGradient(listOf(Color(0xFF8FD0E6), Color(0xFF1E5A7E))))
        val list = Fishing.kinds; val cols = 4; val rows = 4; val cw = size.width / cols; val ch = size.height / rows
        for (i in 0 until cols * rows) { val k = list[(i + (t * 2).toInt()) % list.size]; drawFishingFish(Offset(cw * (i % cols + .5f), ch * (i / cols + .5f)), cw * .78f / k.long.coerceAtLeast(1f), if ((i / cols) % 2 == 0) 1f else -1f, k, t * 2f + i, 1f) }
    }
)

internal fun DrawScope.drawFishingCover() {
    val h = min(size.width, size.height) * .9f; val c = center
    clipPath(Path().apply { addOval(Rect(c, h * .5f)) }) {
        drawRect(Brush.verticalGradient(listOf(Color(0xFF3A2C6A), Color(0xFFB85A7A), Color(0xFFFFB86A)), c.y - h * .5f, c.y - h * .08f), Offset(c.x - h * .5f, c.y - h * .5f), Size(h, h * .42f))
        drawCircle(Color(0xFFFFC46A), h * .08f, Offset(c.x + h * .18f, c.y - h * .1f))
        drawRect(Brush.verticalGradient(listOf(Color(0xFF3A6A8A), Color(0xFF0E2A44)), c.y - h * .08f, c.y + h * .5f), Offset(c.x - h * .5f, c.y - h * .08f), Size(h, h * .58f))
        for (i in 0 until 6) drawLine(Color(0xFFFFC27A).copy(alpha = .6f - i * .08f), Offset(c.x + h * (.12f - i * .01f), c.y - h * .07f + i * h * .012f), Offset(c.x + h * (.24f + i * .01f), c.y - h * .07f + i * h * .012f), 2f)
        // The line comes down from the top and a big fish turns at the hook.
        drawLine(Color.White.copy(alpha = .8f), Offset(c.x - h * .3f, c.y - h * .5f), Offset(c.x + h * .02f, c.y - h * .08f), 2.5f)
        drawLine(Color.White.copy(alpha = .5f), Offset(c.x + h * .02f, c.y - h * .08f), Offset(c.x + h * .1f, c.y + h * .14f), 2f)
        val k = Fishing.kinds[4]; drawFishingFish(Offset(c.x - h * .02f, c.y + h * .2f), h * .62f, 1f, k, .4f, 1f)
        drawOval(Color.White, Offset(c.x + h * .005f, c.y - h * .09f), Size(h * .03f, h * .035f)); drawOval(Color(0xFFE8322E), Offset(c.x + h * .007f, c.y - h * .125f), Size(h * .026f, h * .04f))
        for (i in 0 until 9) drawCircle(Color.White.copy(alpha = .4f), h * (.006f + .006f * scatter(i, 2)), Offset(c.x - h * .3f + scatter(i, 3) * h * .6f, c.y + h * (.05f + scatter(i, 4) * .4f)), style = Stroke(1.5f))
    }
    drawCircle(Color.White.copy(alpha = .85f), h * .5f, c, style = Stroke(h * .022f))
}
