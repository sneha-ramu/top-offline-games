package com.topgames.ui.games

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.LocalCarWash
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.games.CarWash
import com.topgames.core.games.CarWashState
import com.topgames.ui.*
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

// Car Wash, ages 2 to 8: a muddy vehicle rolls in. Rub the sponge to make bubbles, scrub the mud off, rinse with the
// hose, blow it dry and polish it until it sparkles. Then stick stickers anywhere and wave it off with the flag.
// Every tool works at any time; when a job is done the next tool comes up by itself. Each vehicle is a level.

// ==================== LAYOUT ====================

private class CwLay(val size: Size, val wide: Boolean) {
    val w = size.width; val h = size.height
    val box: Rect = if (wide) { val bw = w * .62f; Rect(w * .04f, h * .5f - bw * .27f, w * .04f + bw, h * .5f + bw * .23f) }
        else { val bw = w * .9f; Rect(w * .05f, h * .22f, w * .05f + bw, h * .22f + bw * .5f) }
    val floorY = box.bottom + box.height * .06f
    val cell = box.width / CarWash.COLS
    val toolR = if (wide) min(h * .085f, w * .055f) else min(w * .085f, h * .07f)
    fun tool(i: Int): Offset = if (wide) Offset(w * .86f, h * (.13f + .185f * i)) else Offset(w * (.12f + .19f * i), h * .87f)
    fun sticker(i: Int): Offset = if (wide) Offset(w * (.8f + .1f * (i % 2)), h * (.12f + .2f * (i / 2))) else Offset(w * (.14f + .24f * (i % 4)), h * (.8f + .115f * (i / 4)))
    val stickerR get() = toolR * .82f
    val go: Offset = if (wide) Offset(w * .66f, h * .14f) else Offset(w * .84f, h * .1f)
    val goR = toolR * 1.05f
    fun at(x: Float, y: Float) = Offset(box.left + x * box.width, box.top + y * box.height)
    fun cellAt(p: Offset): Int { val cx = ((p.x - box.left) / cell).toInt(); val cy = ((p.y - box.top) / (box.height / CarWash.ROWS)).toInt(); return if (cx in 0 until CarWash.COLS && cy in 0 until CarWash.ROWS) cy * CarWash.COLS + cx else -1 }
    fun cellsNear(p: Offset, r: Float): List<Int> = (0 until CarWash.CELLS).filter { val c = cellCentre(it); hypot(c.x - p.x, c.y - p.y) < r }
    fun cellCentre(i: Int) = Offset(box.left + (i % CarWash.COLS + .5f) * cell, box.top + (i / CarWash.COLS + .5f) * box.height / CarWash.ROWS)
    fun onBox(p: Offset) = Rect(box.left - cell, box.top - cell, box.right + cell, box.bottom + cell).contains(p)
}

private class CwDrop(val at: Offset, val v: Offset, val born: Float, val kind: Int, val life: Float)

private class CwView {
    var t by mutableFloatStateOf(0f)
    var tool by mutableStateOf(CarWash.SOAP)
    var hand by mutableStateOf<Offset?>(null)
    var toolAt = -9f; var enterAt = 0f; var leaveAt = -9f; var lastSound = -9f; var stepAt = -9f
    val drops = ArrayList<CwDrop>()
    var dragSticker by mutableStateOf<Int?>(null); var dragAt = Offset.Zero
    val wiggle = HashMap<Int, Float>()
    var hintOn by mutableStateOf(false)
}

private val CwPaints = listOf(Color(0xFFE8434F), Color(0xFF3F8FE0), Color(0xFFFFC93C), Color(0xFF4CB04A), Color(0xFFFF8A3D), Color(0xFF9B6CF0), Color(0xFF2EC4B6), Color(0xFFFF6FB0))
private val CwToolSounds = listOf("wash_foam.wav", "pet_scrub.wav", "wash_spray.wav", "wash_dry.wav", "wash_squeak.wav")
private val CwToolNames = listOf("Sponge", "Brush", "Hose", "Dryer", "Polish")
private val CwStepCheers = listOf("Bubbly!", "No more mud!", "Rinsed!", "All dry!", "Sparkly!")

// ==================== THE GAME ====================

@Composable
internal fun CarWashGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { CarWashBoard(game, state, store, endless) }
}

@Composable
private fun CarWashBoard(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<CarWashState>(store, game.id, session) { it.isUsable && it.endless == endless && (endless || it.level == level && !CarWash.won(it)) }
    var now by remember(session) { mutableStateOf(saved ?: CarWash.new(level, endless, Random.nextInt(1, 1_000_000))) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }
    val view = remember(session) { CwView().also { it.tool = CarWash.step(now).coerceAtMost(CarWash.POLISH) } }
    val rng = remember(session) { Random(calmNanos().toInt()) }
    var hint by remember(session) { mutableStateOf<String?>(null) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var grown by remember(session) { mutableStateOf(false) }; var lay by remember { mutableStateOf<CwLay?>(null) }
    fun shout(s: String) { scope.launch { cheer = s; totFrameDelay(1300); if (cheer == s) cheer = null } }

    LaunchedEffect(session) {
        view.enterAt = 0f; store.playClip("doll_toot.wav", 0, .5f)
        var last = 0L
        while (true) withFrameNanos { n -> val dt = if (last == 0L) 0f else ((n - last) / 1e9f).coerceAtMost(.05f); last = n; view.t += dt; view.drops.removeAll { view.t - it.born > it.life } }
    }
    LaunchedEffect(hint) { if (hint != null) { totFrameDelay(9000); hint = null; view.hintOn = false } }

    /** The tool passes over the body at [p]. */
    fun scrub(p: Offset) {
        val l = lay ?: return; val s = now; if (s.stage != 0 || view.t - view.enterAt < .9f) return
        val tool = view.tool; val reach = l.cell * (if (tool == CarWash.HOSE || tool == CarWash.DRY) 2.1f else 1.7f)
        val aim = if (tool == CarWash.HOSE || tool == CarWash.DRY) p - Offset(0f, l.cell * .6f) else p
        val before = CarWash.step(s); val next = CarWash.use(s, tool, l.cellsNear(aim, reach), 22)
        if (next != s) now = next
        // Something to see and hear for every rub.
        val t = view.t
        repeat(2) { val a = rng.nextFloat() * 6.28f; val v = Offset(cos(a), sin(a) * .6f - .8f) * l.cell * (2f + rng.nextFloat() * 2f)
            view.drops += CwDrop(aim + Offset((rng.nextFloat() - .5f) * reach, (rng.nextFloat() - .5f) * reach * .6f), v, t, tool, .6f + rng.nextFloat() * .4f) }
        val gap = if (tool == CarWash.HOSE || tool == CarWash.DRY) .95f else if (tool == CarWash.POLISH) .38f else .3f
        if (t - view.lastSound > gap) { view.lastSound = t; store.playClip(CwToolSounds[tool], rng.nextInt(-1, 2), if (tool == CarWash.HOSE || tool == CarWash.DRY) .4f else .5f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
        val after = CarWash.step(next)
        if (after != before && after > before) {
            view.stepAt = t; hint = null; view.hintOn = false
            store.playClip(if (after == 5) "tot_tada.wav" else "tot_yay.wav", 0, .55f); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            sparks.totConfetti(l.box.center, l.cell * 1.2f, if (after == 5) 4 else 2); shout(CwStepCheers[(after - 1).coerceIn(0, 4)])
            if (after == 5) store.playClip("wash_ting.wav", 0, .6f)
            if (after <= CarWash.POLISH) scope.launch { totFrameDelay(500); view.tool = after; view.toolAt = view.t; store.playClip("tot_boing.wav", after, .4f) }
        }
    }

    fun drive() {
        val l = lay ?: return; val s = now; if (s.stage != 1 || view.leaveAt > view.t - 2f) return
        view.leaveAt = view.t; store.playClip("doll_toot.wav", 2, .65f); store.playClip("tot_yay.wav", 0, .5f); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        sparks.totConfetti(l.box.center, l.cell * 1.4f, 3); shout(listOf("Bye bye!", "Toot toot!", "So shiny!")[rng.nextInt(3)])
        val next = CarWash.drive(s, Random.nextInt(1, 1_000_000))
        scope.launch {
            totFrameDelay(1500)
            if (CarWash.won(next)) { now = next; finished = true; store.playClip("tot_tada.wav", 0, .7f); totFrameDelay(400); store.recordVaultWin(game, 100, "Sparkling clean!", CarWash.stars(next)) }
            else { now = next; view.leaveAt = -9f; view.enterAt = view.t; view.tool = CarWash.SOAP; store.playClip("doll_toot.wav", -2, .5f); store.updateVaultBestScore(game, next.washed) }
        }
    }

    GameTable(
        ratio = { wide -> if (wide) 1.62f else .8f },
        top = { m, _ ->
            val s = now; val step = CarWash.step(s)
            if (endless) GoalCard(m, "Endless  ·  ${s.washed} washed", CarWash.StepNames[step], CarWash.progress(s), badgeIcon = Icons.Rounded.LocalCarWash)
            else GoalCard(m, "Level $level  ·  the ${CarWash.VehicleNames[s.vehicle]}", CarWash.StepNames[step], CarWash.progress(s), badgeIcon = Icons.Rounded.LocalCarWash)
        },
        tools = { m, wide ->
            ToolGrid(m, wide,
                { ToolTile(it, Icons.Rounded.Lightbulb, "Hint", ready = !finished) { store.playTap(); hint = CarWash.hint(now); view.hintOn = true; val st = CarWash.step(now); if (st <= CarWash.POLISH) view.tool = st; if (!endless) now = now.copy(hints = now.hints + 1) } },
                { TotLockTile(it) { grown = true } })
        }
    ) { wide ->
        Box(Modifier.fillMaxSize().calmBoard(28.dp)) {
            val dark = Look.dark; val sprites = remember { MatchSprites() }
            Canvas(Modifier.fillMaxSize()) { val img = sprites.get("cwbay$dark$wide", size.width.toInt(), size.height.toInt()) { drawCwBay(CwLay(size, wide), dark) }; putSprite(img, center, size.width, size.height) }
            Canvas(
                Modifier.fillMaxSize().semantics { val s = now; contentDescription = "A car wash. A ${CarWash.VehicleNames[s.vehicle]} is in. Next: ${CarWash.StepNames[CarWash.step(s)]}. The ${CwToolNames[view.tool]} is in your hand. Rub over the vehicle to use it; tap another tool to change." }
                    .pointerInput(session, wide) {
                        awaitEachGesture {
                            val down = awaitFirstDown(); val l = lay ?: return@awaitEachGesture; val p0 = down.position
                            if (finished) return@awaitEachGesture
                            val s0 = now
                            val toolHit = if (s0.stage == 0) (0 until CarWash.TOOLS).firstOrNull { hypot(p0.x - l.tool(it).x, p0.y - l.tool(it).y) < l.toolR * 1.15f } else null
                            val stickerHit = if (s0.stage == 1) (0 until CarWash.STICKERS).firstOrNull { hypot(p0.x - l.sticker(it).x, p0.y - l.sticker(it).y) < l.stickerR * 1.2f } else null
                            val placed = if (s0.stage == 1) s0.stickers.indices.lastOrNull { val k = s0.stickers[it]; hypot(p0.x - l.at(k.x, k.y).x, p0.y - l.at(k.x, k.y).y) < l.stickerR * .8f } else null
                            val goHit = s0.stage == 1 && hypot(p0.x - l.go.x, p0.y - l.go.y) < l.goR * 1.2f
                            down.consume()
                            if (toolHit != null) { if (view.tool != toolHit) { view.tool = toolHit; view.toolAt = view.t; store.playClip("tot_pick.wav", toolHit, .55f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } }
                            var moved = 0f; var at = p0
                            val rubbing = toolHit == null && stickerHit == null && placed == null && !goHit && s0.stage == 0 && l.onBox(p0)
                            if (rubbing) { view.hand = p0; scrub(p0) }
                            if (stickerHit != null) { view.dragSticker = stickerHit; view.dragAt = p0; store.playClip("tot_pick.wav", stickerHit, .5f) }
                            while (true) {
                                val e = awaitPointerEvent(); val ch = e.changes.firstOrNull { it.id == down.id } ?: break
                                if (!ch.pressed) break
                                moved += ch.positionChange().getDistance(); at = ch.position; ch.consume()
                                if (toolHit != null && moved > 20f && now.stage == 0) { view.hand = at; if (l.onBox(at)) scrub(at) }
                                else if (rubbing || (view.hand != null)) { view.hand = at; if (l.onBox(at)) scrub(at) }
                                if (view.dragSticker != null) view.dragAt = at
                                if (placed != null && moved > 12f) { val nx = (at.x - l.box.left) / l.box.width; val ny = (at.y - l.box.top) / l.box.height; now = CarWash.moveSticker(now, placed, nx, ny) }
                            }
                            view.hand = null
                            val ds = view.dragSticker; view.dragSticker = null
                            when {
                                ds != null -> {
                                    val nx = (at.x - l.box.left) / l.box.width; val ny = (at.y - l.box.top) / l.box.height
                                    if (moved < 20f) { // a tap puts the sticker somewhere nice by itself
                                        val spot = CwStickerSpots[now.stickers.size % CwStickerSpots.size]
                                        now = CarWash.stick(now, ds, spot.x, spot.y, (rng.nextFloat() - .5f) * 30f); store.playClip("tot_sticker.wav", rng.nextInt(-1, 3), .6f)
                                        sparks.burst(l.at(spot.x, spot.y), TotRainbow[ds % TotRainbow.size], l.stickerR, 6, .7f)
                                    } else if (nx in -.02f..1.02f && ny in -.02f..1.02f) { now = CarWash.stick(now, ds, nx, ny, (rng.nextFloat() - .5f) * 30f); store.playClip("tot_sticker.wav", rng.nextInt(-1, 3), .6f); sparks.burst(at, TotRainbow[ds % TotRainbow.size], l.stickerR, 6, .7f) }
                                    else store.playClip("tot_pat.wav", 0, .4f)
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                placed != null && moved < 12f -> { view.wiggle[placed] = view.t; store.playClip("tot_boing.wav", rng.nextInt(0, 5), .45f) }
                                goHit && moved < 30f -> drive()
                                toolHit == null && !rubbing && moved < 24f && s0.stage == 0 && !l.onBox(p0) -> Unit
                            }
                        }
                    }
            ) {
                val l = CwLay(size, wide).also { if (lay?.size != it.size || lay?.wide != it.wide) lay = it }
                val s = now; val t = view.t
                // Rolling in, and away.
                val enter = soft((t - view.enterAt) / .9f); val leave = if (view.leaveAt > 0f) soft((t - view.leaveAt - .25f) / 1.1f) else 0f
                val shiftX = -(1f - enter) * size.width * .9f + leave * size.width * 1.1f
                val roll = ((1f - enter) + leave) * 14f
                drawCwPuddles(l, s, t)
                translate(shiftX, 0f) { drawCwVehicle(l, s, t, roll, view) }
                drawCwDrops(l, view)
                if (s.stage == 0) drawCwTools(l, view, CarWash.step(s), dark) else if (s.stage == 1 && view.leaveAt < 0f) drawCwStickerTray(l, s, view, dark)
                view.dragSticker?.let { k -> drawCwSticker(k, view.dragAt - Offset(0f, l.stickerR * .6f), l.stickerR * 1.1f, sin(t * 6f) * 8f) }
                view.hand?.let { p -> drawCwToolInHand(view.tool, p, l.toolR, t) }
                if (view.hintOn && view.hand == null && s.stage == 0) {
                    val dirty = CarWash.body(s.vehicle).maxByOrNull { i -> when (CarWash.step(s)) { CarWash.SOAP, CarWash.BRUSH -> s.mud[i]; CarWash.HOSE -> s.foam[i]; CarWash.DRY -> s.wet[i]; else -> 100 - s.shine[i] } } ?: 0
                    val k = (t % 1.6f) / 1.6f; val p = l.cellCentre(dirty) + Offset(sin(k * 4f * PI.toFloat()) * l.cell * 1.5f, 0f)
                    drawFinger(p, l.toolR * 1.1f, 1f, true)
                }
                if (view.hintOn && s.stage == 1 && view.leaveAt < 0f) { val k = (t % 1.8f) / 1.8f; val a = l.sticker(0); val b = l.at(.5f, .55f); val e = calmEase(k, .15f, .75f)
                    drawFinger(a + (b - a) * e, l.toolR, 1f - calmEase(k, .85f, 1f), e in .01f..0.99f) }
            }
            SparkLayer(sparks, Modifier.fillMaxSize())
            Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
            Calm3Banner(session, if (endless) "Endless  ·  Wash them all" else "Level $level  ·  Wash the ${CarWash.VehicleNames[now.vehicle]}", "Soap, scrub, rinse, dry and polish", Icons.Rounded.LocalCarWash, below = false)
            CalmHintCard(hint, false) { hint = null; view.hintOn = false }
        }
    }
    CwGrownUps(grown, store, game, endless, state.dailyModeActive, onClose = { grown = false }, onNew = { grown = false; now = CarWash.new(level, endless, Random.nextInt(1, 1_000_000), now.washed); view.enterAt = view.t; view.leaveAt = -9f; view.tool = CarWash.SOAP; store.playClip("doll_toot.wav", 0, .5f) })
}

/** Where a tapped sticker goes by itself: spread over the side of the vehicle. */
private val CwStickerSpots = listOf(Offset(.3f, .62f), Offset(.62f, .6f), Offset(.45f, .7f), Offset(.8f, .62f), Offset(.18f, .66f), Offset(.55f, .5f), Offset(.38f, .52f), Offset(.7f, .72f))

// ==================== THE CAR WASH BAY ====================

private fun DrawScope.drawCwBay(l: CwLay, dark: Boolean) {
    val w = size.width; val h = size.height
    // Tiled wall with a soft light from above.
    drawRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF243A66), Color(0xFF2E4A7A)) else listOf(Color(0xFF9ED8F5), Color(0xFFCDEEFF)), 0f, l.floorY), Offset.Zero, Size(w, l.floorY))
    val tile = min(w, h) * .07f
    var y = 0f; var row = 0
    while (y < l.floorY) { var x = if (row % 2 == 0) 0f else -tile / 2; while (x < w) { drawRoundRect(Color.White.copy(alpha = if (dark) .06f else .25f), Offset(x + tile * .05f, y + tile * .05f), Size(tile * .9f, tile * .9f), CornerRadius(tile * .12f)); x += tile }; y += tile; row++ }
    // A rainbow arch of spinning brushes, standing at the sides.
    val archTop = l.box.top - l.box.height * .5f
    for ((i, c) in listOf(Color(0xFFFF6F91), Color(0xFFFFC93C), Color(0xFF4CB04A), Color(0xFF3FA7E0), Color(0xFF9B6CF0)).withIndex()) {
        val inset = i * min(w, h) * .018f
        drawArc(c.copy(alpha = if (dark) .55f else .8f), 180f, 180f, false, Offset(l.box.left - l.cell * 1.2f + inset, archTop + inset), Size(l.box.width + l.cell * 2.4f - inset * 2, l.box.height * 1.6f), style = Stroke(min(w, h) * .018f))
    }
    for (side in listOf(-1, 1)) {
        val x = if (side < 0) l.box.left - l.cell * .9f else l.box.right + l.cell * .9f; val top = archTop + l.box.height * .8f; val bw = l.cell * 1.1f
        drawRoundRect(Color(0xFF6A7A90), Offset(x - bw * .12f, top - l.cell * .5f), Size(bw * .24f, l.floorY - top + l.cell * .5f), CornerRadius(bw * .1f))
        for (k in 0 until 9) { val yy = top + k * (l.floorY - top) / 9f; drawRoundRect((if (k % 2 == 0) Color(0xFF3FA7E0) else Color(0xFF9EE6FF)).copy(alpha = if (dark) .6f else .9f), Offset(x - bw / 2, yy), Size(bw, (l.floorY - top) / 9f * .8f), CornerRadius(bw * .3f)) }
    }
    // A sign with a little car and bubbles.
    val sign = Rect(w * .5f - l.cell * 2.2f, archTop - l.cell * 1.6f, w * .5f + l.cell * 2.2f, archTop - l.cell * .2f).let { if (it.top < l.cell * .3f) it.translate(0f, l.cell * .3f - it.top) else it }
    drawRoundRect(Color.Black.copy(alpha = .15f), sign.topLeft + Offset(0f, l.cell * .1f), sign.size, CornerRadius(l.cell * .4f))
    drawRoundRect(Color(0xFFFFF4E0), sign.topLeft, sign.size, CornerRadius(l.cell * .4f)); drawRoundRect(Color(0xFFFF6F91), sign.topLeft, sign.size, CornerRadius(l.cell * .4f), style = Stroke(l.cell * .12f))
    for (k in 0 until 5) drawCircle(Color(0xFF9EE6FF), l.cell * (.18f + .06f * (k % 3)), Offset(sign.left + sign.width * (.15f + .18f * k), sign.center.y + (if (k % 2 == 0) -1 else 1) * l.cell * .2f))
    // The floor, with a drain and wet shine.
    drawRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF4A4E66), Color(0xFF363A50)) else listOf(Color(0xFFB8C2CE), Color(0xFF9AA6B4)), l.floorY, h), Offset(0f, l.floorY), Size(w, h - l.floorY))
    drawRect(Color.White.copy(alpha = .35f), Offset(0f, l.floorY), Size(w, l.cell * .08f))
    for (k in 0..8) drawLine(Color.Black.copy(alpha = .07f), Offset(w * .5f + (k - 4) * l.cell * 1.2f, l.floorY), Offset(w * .5f + (k - 4) * l.cell * 3.5f, h), l.cell * .05f)
    val drain = Offset(l.box.center.x, l.floorY + l.cell * .9f)
    drawOval(Color(0xFF5A6476), Offset(drain.x - l.cell * 1.4f, drain.y - l.cell * .3f), Size(l.cell * 2.8f, l.cell * .6f))
    for (k in -3..3) drawLine(Color(0xFF2E3444), Offset(drain.x + k * l.cell * .35f, drain.y - l.cell * .22f), Offset(drain.x + k * l.cell * .35f, drain.y + l.cell * .22f), l.cell * .1f)
    // The tool shelf or the sticker book sit on a soft panel.
    val panel = if (l.wide) Rect(w * .74f, h * .03f, w * .98f, h * .97f) else Rect(w * .03f, h * .755f, w * .97f, h * .985f)
    drawRoundRect(Color.Black.copy(alpha = .12f), panel.topLeft + Offset(0f, l.cell * .12f), panel.size, CornerRadius(l.cell * .8f))
    drawRoundRect(if (dark) Color(0xFF3A3458) else Color(0xFFFFF7EC), panel.topLeft, panel.size, CornerRadius(l.cell * .8f))
}

private fun DrawScope.drawCwPuddles(l: CwLay, s: CarWashState, t: Float) {
    val wetness = CarWash.body(s.vehicle).sumOf { s.wet[it] + s.foam[it] / 2 } / (CarWash.body(s.vehicle).size * 100f)
    if (wetness <= .02f) return
    for (k in 0 until 3) { val c = Offset(l.box.left + l.box.width * (.2f + .3f * k), l.floorY + l.cell * (.5f + .3f * (k % 2))); val r = l.cell * (1.6f + k % 2) * (.4f + wetness)
        drawOval(Color(0xFF9ED8F5).copy(alpha = .45f * wetness.coerceAtMost(1f)), Offset(c.x - r, c.y - r * .2f), Size(r * 2, r * .4f))
        val rip = (t * .7f + k * .33f) % 1f; drawOval(Color.White.copy(alpha = .4f * (1f - rip) * wetness), Offset(c.x - r * rip, c.y - r * .2f * rip), Size(r * 2 * rip + 1f, r * .4f * rip + 1f), style = Stroke(l.cell * .05f)) }
}

// ==================== VEHICLES ====================

/** The body of a vehicle as one path (boxes rounded and joined), in the layout's box. */
private fun cwBodyPath(l: CwLay, kind: Int): Path = Path().apply {
    val b = l.box; val rr = l.cell * .9f
    for (r in CarWash.Shapes[kind]) {
        val rect = Rect(b.left + r[0] * b.width, b.top + r[1] * b.height, b.left + r[2] * b.width, b.top + r[3] * b.height)
        addRoundRect(RoundRect(rect, CornerRadius(min(rr, rect.height * .45f))))
    }
}

private fun DrawScope.drawCwWheel(c: Offset, r: Float, roll: Float) {
    drawCircle(Color(0xFF2A2A34), r, c); drawCircle(Color(0xFF4A4A58), r * .92f, c, style = Stroke(r * .12f))
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFF2F4F8), Color(0xFFAAB2C0)), c - Offset(r * .15f, r * .15f), r * .6f), r * .55f, c)
    rotate(roll * 57f, c) { for (k in 0 until 5) { val a = k * 72f * PI.toFloat() / 180f; drawLine(Color(0xFF8A92A0), c, c + Offset(cos(a), sin(a)) * r * .5f, r * .1f, StrokeCap.Round) } }
    drawCircle(Color(0xFF6A7280), r * .14f, c)
}

private fun DrawScope.drawCwVehicle(l: CwLay, s: CarWashState, t: Float, roll: Float, v: CwView) {
    val b = l.box; val kind = s.vehicle; val paint = CwPaints[s.paint % CwPaints.size]; val e = l.cell * .07f
    fun at(x: Float, y: Float) = l.at(x, y)
    val wheels: List<Pair<Offset, Float>> = when (kind) {
        2 -> listOf(at(.2f, .82f) to b.height * .16f, at(.76f, .72f) to b.height * .3f)
        5 -> listOf(at(.2f, .84f) to b.height * .16f, at(.8f, .84f) to b.height * .16f)
        3 -> listOf(at(.17f, .86f) to b.height * .14f, at(.82f, .86f) to b.height * .14f)
        else -> listOf(at(.22f, .86f) to b.height * .15f, at(.78f, .86f) to b.height * .15f)
    }
    drawToyShadow(Offset(b.center.x, l.floorY - l.cell * .1f), b.width * 1.02f, l.cell * .9f, .3f)
    val body = cwBodyPath(l, kind)
    // Bits behind the body.
    if (kind == 2) { drawRoundRect(Color(0xFF5A5A66), at(.3f, -.12f), Size(l.cell * .45f, b.height * .5f), CornerRadius(l.cell * .1f)); drawCircle(Color(0xFFDDDDDD).copy(alpha = .5f), l.cell * (.4f + .1f * sin(t * 3f)), at(.31f, -.18f) + Offset(l.cell * .2f, 0f)) }
    if (kind == 5) { drawRoundRect(lerp(paint, Color.Black, .25f), at(.02f, .28f), Size(b.width * .12f, b.height * .08f), CornerRadius(l.cell * .1f)); drawLine(Color(0xFF3A3A44), at(.06f, .34f), at(.06f, .52f), l.cell * .15f) }
    drawPath(body, Brush.verticalGradient(listOf(lerp(paint, Color.White, .3f), paint, lerp(paint, Color.Black, .22f)), b.top, b.bottom))
    clipPath(body) {
        // Windows, doors, stripes and lights, by vehicle.
        val glass = Brush.linearGradient(listOf(Color(0xFFDFF4FF), Color(0xFF8EC9EE), Color(0xFFBFE6FF)), at(0f, 0f), at(.3f, .4f))
        fun win(x0: Float, y0: Float, x1: Float, y1: Float) { drawRoundRect(glass, at(x0, y0), Size((x1 - x0) * b.width, (y1 - y0) * b.height), CornerRadius(l.cell * .35f)); drawRoundRect(Color(0xFF2A3A4A).copy(alpha = .4f), at(x0, y0), Size((x1 - x0) * b.width, (y1 - y0) * b.height), CornerRadius(l.cell * .35f), style = Stroke(e)) }
        when (kind) {
            0 -> { win(.27f, .16f, .47f, .42f); win(.5f, .16f, .7f, .42f); drawLine(lerp(paint, Color.Black, .3f), at(.49f, .45f), at(.49f, .8f), e) }
            1 -> { win(.13f, .12f, .4f, .38f); drawRect(lerp(paint, Color.Black, .15f), at(.48f, .4f), Size(b.width * .47f, b.height * .08f)) }
            2 -> { win(.43f, .09f, .74f, .44f); drawRect(lerp(paint, Color.Black, .2f), at(.04f, .58f), Size(b.width * .36f, b.height * .04f)); for (k in 0 until 4) drawLine(Color.Black.copy(alpha = .25f), at(.08f + k * .07f, .5f), at(.08f + k * .07f, .7f), e) }
            3 -> { for (k in 0 until 6) win(.06f + k * .14f, .14f, .17f + k * .14f, .42f); win(.88f, .14f, .96f, .7f); drawRect(Color.White.copy(alpha = .85f), at(.02f, .5f), Size(b.width * .96f, b.height * .06f)) }
            4 -> { win(.08f, .22f, .3f, .44f); win(.36f, .22f, .58f, .44f); win(.76f, .36f, .94f, .56f); for ((i, c) in listOf(Color(0xFFFF8A3D), Color(0xFFFFC93C), Color(0xFF4CB04A)).withIndex()) drawRect(c, at(.03f, .56f + i * .05f), Size(b.width * .7f, b.height * .04f)) }
            else -> { win(.36f, .3f, .6f, .5f); drawCircle(Color.White, b.height * .13f, at(.5f, .7f)); drawCircle(Color(0xFF2A1830), b.height * .1f, at(.5f, .7f), style = Stroke(e)); drawRect(Color.White.copy(alpha = .8f), at(.02f, .6f), Size(b.width * .3f, b.height * .05f)) }
        }
        // Lights.
        drawOval(Color(0xFFFFF2A0), at(.93f, if (kind == 3 || kind == 4) .62f else .56f) - Offset(l.cell * .3f, l.cell * .2f), Size(l.cell * .6f, l.cell * .45f))
        drawOval(Color(0xFFFF6A5A), at(.05f, if (kind == 3 || kind == 4) .62f else .56f) - Offset(l.cell * .25f, l.cell * .2f), Size(l.cell * .5f, l.cell * .4f))
        // Mud, foam and water on top of the paint.
        val ch = b.height / CarWash.ROWS
        // Mud is painted as one layer, so the splashes run together into soft patches that shrink as they wash off.
        val mudCells = CarWash.body(kind).filter { s.mud[it] > 4 }
        if (mudCells.isNotEmpty()) {
            drawContext.canvas.saveLayer(Rect(b.left - l.cell, b.top - l.cell, b.right + l.cell, b.bottom + l.cell), Paint().apply { alpha = .9f })
            for (i in mudCells) { val m = s.mud[i]; val c = l.cellCentre(i) + Offset((scatter(i, 3) - .5f) * l.cell * .35f, (scatter(i, 5) - .5f) * ch * .35f)
                drawCircle(Color(0xFF7A5230), l.cell * (.2f + .55f * m / 100f), c)
                if (m > 35) drawCircle(Color(0xFF7A5230), l.cell * .3f * m / 100f, c + Offset(0f, ch * .45f)) } // a drip
            drawContext.canvas.restore()
            for (i in mudCells) { val m = s.mud[i]; val c = l.cellCentre(i)
                if (m > 45 && scatter(i, 11) < .6f) drawCircle(Color(0xFF5A3A20).copy(alpha = .55f), l.cell * .14f, c + Offset((scatter(i, 7) - .5f) * l.cell * .6f, (scatter(i, 9) - .5f) * ch * .5f))
                if (m > 60 && scatter(i, 15) < .3f) drawCircle(Color(0xFFA87A4A).copy(alpha = .6f), l.cell * .09f, c + Offset((scatter(i, 17) - .5f) * l.cell * .6f, -ch * .2f)) }
        }
        for (i in CarWash.body(kind)) { val wv = s.wet[i]; if (wv <= 10) continue; val c = l.cellCentre(i)
            drawRect(Color(0xFF8ED0FF).copy(alpha = .16f * wv / 100f), c - Offset(l.cell / 2, ch / 2), Size(l.cell, ch))
            if (scatter(i, 13) < .45f) { val dy = ((t * .25f + scatter(i, 17)) % 1f) * ch * .8f; drawOval(Color.White.copy(alpha = .7f * wv / 100f), c + Offset(-l.cell * .08f, -ch * .3f + dy), Size(l.cell * .16f, ch * .24f)) } }
        // A shine sweeps across once it is polished.
        val shineK = CarWash.body(kind).count { s.shine[it] >= 80 } / CarWash.body(kind).size.toFloat()
        if (shineK > .05f) { val x = b.left + ((t * .35f) % 1.6f - .3f) * b.width
            drawPath(Path().apply { moveTo(x, b.top); lineTo(x + l.cell * 1.5f, b.top); lineTo(x - l.cell * 1.5f, b.bottom); lineTo(x - l.cell * 3f, b.bottom); close() }, Color.White.copy(alpha = .35f * shineK)) }
    }
    drawPath(body, lerp(paint, Color.Black, .45f).copy(alpha = .7f), style = Stroke(e * 1.2f, join = StrokeJoin.Round))
    // Foam sits on top and spills over the edges.
    for (i in CarWash.body(kind)) { val f = s.foam[i]; if (f <= 6) continue; val c = l.cellCentre(i); val k = f / 100f
        for (j in 0 until 3) { val p = c + Offset((scatter(i * 3 + j, 21) - .5f) * l.cell, (scatter(i * 3 + j, 23) - .5f) * l.cell * .8f); val r = l.cell * (.22f + .25f * scatter(i * 3 + j, 25)) * (.5f + .5f * k)
            drawCircle(Color.White.copy(alpha = .92f), r, p); drawCircle(Color(0xFFCFE8FF), r, p, style = Stroke(r * .12f)); drawCircle(Color.White, r * .25f, p - Offset(r * .35f, r * .35f)) } }
    // Sparkles on a shiny body.
    for (i in CarWash.body(kind)) { if (s.shine[i] < 80 || scatter(i, 31) > .22f) continue; val tw = sin(t * 3f + i * 1.7f); if (tw < .2f) continue
        drawCwTwinkle(l.cellCentre(i), l.cell * .45f * tw) }
    // Stickers, then the wheels.
    for ((n, k) in s.stickers.withIndex()) { val wig = v.wiggle[n]?.let { (t - it).let { e2 -> if (e2 in 0f..0.5f) sin(e2 * 30f) * 12f * (1f - e2 / .5f) else 0f } } ?: 0f
        drawCwSticker(k.kind, at(k.x, k.y), l.stickerR * .62f, k.turn + wig) }
    for ((c, r) in wheels) drawCwWheel(c, r, roll + t * 0f)
    if (kind == 1) drawRoundRect(lerp(paint, Color.Black, .3f), at(.45f, .38f), Size(b.width * .52f, b.height * .05f), CornerRadius(l.cell * .1f))
}

private fun DrawScope.drawCwTwinkle(c: Offset, r: Float) {
    if (r <= 0f) return
    drawPath(Path().apply { moveTo(c.x, c.y - r); quadraticTo(c.x, c.y, c.x + r, c.y); quadraticTo(c.x, c.y, c.x, c.y + r); quadraticTo(c.x, c.y, c.x - r, c.y); quadraticTo(c.x, c.y, c.x, c.y - r); close() }, Color.White)
    drawCircle(Color(0xFFFFF6C0).copy(alpha = .6f), r * .3f, c)
}

private fun DrawScope.drawCwDrops(l: CwLay, v: CwView) {
    val t = v.t
    for (d in v.drops) { val a = t - d.born; val k = a / d.life; val p = d.at + d.v * a + Offset(0f, if (d.kind == CarWash.HOSE) a * a * l.cell * 9f else -a * l.cell * 1.5f)
        when (d.kind) {
            CarWash.SOAP, CarWash.BRUSH -> { val r = l.cell * (.12f + .12f * scatter(d.born.toInt() * 7 + d.at.x.toInt(), 3)); drawCircle(Color.White.copy(alpha = .85f * (1f - k)), r, p); drawCircle(Color(0xFF9ED8F5).copy(alpha = .8f * (1f - k)), r, p, style = Stroke(r * .15f)) }
            CarWash.HOSE -> drawOval(Color(0xFF6FC0F0).copy(alpha = .8f * (1f - k)), p - Offset(l.cell * .07f, l.cell * .12f), Size(l.cell * .14f, l.cell * .24f))
            CarWash.DRY -> drawLine(Color.White.copy(alpha = .6f * (1f - k)), p, p + Offset(l.cell * .6f, -l.cell * .1f), l.cell * .06f, StrokeCap.Round)
            else -> drawCwTwinkle(p, l.cell * .3f * (1f - k))
        }
    }
}

// ==================== TOOLS AND STICKERS ====================

private fun DrawScope.drawCwTools(l: CwLay, v: CwView, step: Int, dark: Boolean) {
    for (i in 0 until CarWash.TOOLS) {
        val c = l.tool(i); val on = v.tool == i; val pop = if (on) 1f + .1f * soft((v.t - v.toolAt) / .25f).let { sin(it * PI.toFloat()) } else 1f
        val r = l.toolR * pop
        drawCircle(Color.Black.copy(alpha = .14f), r, c + Offset(0f, r * .08f))
        drawCircle(if (on) Color(0xFFFFE27A) else if (dark) Color(0xFF524A70) else Color.White, r, c)
        if (on) drawCircle(Color.White, r, c, style = Stroke(r * .08f))
        if (i < step) drawCircle(Color(0xFF4CB04A), r * .2f, c + Offset(r * .7f, -r * .7f))
        drawCwToolIcon(i, c, r * .72f, v.t)
    }
}

/** A tool drawn in a circle of radius [r]. */
private fun DrawScope.drawCwToolIcon(tool: Int, c: Offset, r: Float, t: Float) {
    when (tool) {
        CarWash.SOAP -> { // a yellow sponge with bubbles
            rotate(-12f, c) { drawRoundRect(Color(0xFFFFD84A), c - Offset(r * .7f, r * .42f), Size(r * 1.4f, r * .84f), CornerRadius(r * .2f)); drawRoundRect(Color(0xFF4CB04A), c - Offset(r * .7f, r * .42f), Size(r * 1.4f, r * .22f), CornerRadius(r * .1f))
                for (k in 0 until 6) drawCircle(Color(0xFFE0B020), r * .07f, c + Offset((scatter(k, 3) - .5f) * r * 1.1f, r * (.05f + .3f * scatter(k, 5)))) }
            for (k in 0 until 3) drawCircle(Color.White, r * (.12f + .05f * k), c + Offset(r * (.4f - .25f * k), -r * (.55f + .15f * k)), style = Stroke(r * .05f))
        }
        CarWash.BRUSH -> { rotate(-25f, c) { drawRoundRect(Color(0xFFB07A4A), c - Offset(r * .75f, r * .35f), Size(r * 1.5f, r * .4f), CornerRadius(r * .15f))
            for (k in 0 until 8) drawLine(Color(0xFF3FA7E0), c + Offset(-r * .65f + k * r * .19f, r * .05f), c + Offset(-r * .65f + k * r * .19f, r * .5f), r * .1f, StrokeCap.Round) } }
        CarWash.HOSE -> { drawRoundRect(Color(0xFF4CB04A), c + Offset(-r * .7f, -r * .2f), Size(r * .9f, r * .4f), CornerRadius(r * .2f)); drawRoundRect(Color(0xFFE8434F), c + Offset(-r * .45f, r * .1f), Size(r * .3f, r * .6f), CornerRadius(r * .1f))
            for (k in 0 until 4) drawCircle(Color(0xFF3FA7E0), r * .1f, c + Offset(r * (.35f + .14f * k), -r * (.1f - .08f * k))) }
        CarWash.DRY -> { drawCircle(Color(0xFF9B6CF0), r * .45f, c - Offset(r * .15f, r * .1f)); drawRoundRect(Color(0xFF9B6CF0), c + Offset(r * .1f, -r * .3f), Size(r * .65f, r * .38f), CornerRadius(r * .1f)); drawRoundRect(Color(0xFF7A4ACC), c + Offset(-r * .35f, r * .2f), Size(r * .28f, r * .55f), CornerRadius(r * .1f))
            for (k in 0 until 3) drawLine(Color(0xFF9ED8F5), c + Offset(r * .85f, -r * (.3f - .15f * k)), c + Offset(r * 1.05f, -r * (.3f - .15f * k)), r * .07f, StrokeCap.Round) }
        else -> { drawPath(Path().apply { moveTo(c.x - r * .7f, c.y + r * .4f); quadraticTo(c.x - r * .4f, c.y - r * .6f, c.x + r * .2f, c.y - r * .5f); quadraticTo(c.x + r * .7f, c.y - r * .2f, c.x + r * .6f, c.y + r * .4f); close() }, Color(0xFFFF8FB0))
            drawCwTwinkle(c + Offset(r * .45f, -r * .55f), r * .3f * (.7f + .3f * sin(t * 5f))); drawCwTwinkle(c + Offset(-r * .55f, -r * .35f), r * .2f) }
    }
}

private fun DrawScope.drawCwToolInHand(tool: Int, p: Offset, r: Float, t: Float) {
    val c = p - Offset(r * .2f, r * .9f)
    drawCircle(Color.White.copy(alpha = .55f), r * .95f, c)
    val jig = if (tool == CarWash.BRUSH) sin(t * 30f) * r * .06f else 0f
    drawCwToolIcon(tool, c + Offset(jig, 0f), r * .9f, t)
    if (tool == CarWash.HOSE) for (k in 0 until 6) { val a = ((t * 3f + k / 6f) % 1f); drawLine(Color(0xFF6FC0F0).copy(alpha = 1f - a), c + Offset(r * .5f, 0f), p + Offset((k - 3) * r * .12f * a, r * .1f * a), r * .08f, StrokeCap.Round) }
}

internal fun DrawScope.drawCwSticker(kind: Int, c: Offset, r: Float, turn: Float = 0f) {
    rotate(turn, c) {
        drawCircle(Color.Black.copy(alpha = .15f), r * 1.02f, c + Offset(r * .05f, r * .08f))
        drawCircle(Color.White, r, c)
        val col = TotRainbow[kind % TotRainbow.size]; val ir = r * .72f
        when (kind) {
            0 -> drawPath(dressStar(c, ir), Color(0xFFFFC93C))
            1 -> drawPath(toyShapePath(4, c, ir * .85f), Color(0xFFFF5A7A))
            2 -> drawPath(Path().apply { moveTo(c.x + ir * .2f, c.y - ir); lineTo(c.x - ir * .5f, c.y + ir * .1f); lineTo(c.x, c.y + ir * .1f); lineTo(c.x - ir * .2f, c.y + ir); lineTo(c.x + ir * .55f, c.y - ir * .15f); lineTo(c.x + ir * .05f, c.y - ir * .15f); close() }, Color(0xFFFFB13B))
            3 -> { for (k in 0 until 5) { val a = k * 1.2566f; drawCircle(Color(0xFFFF8FB0), ir * .38f, c + Offset(cos(a), sin(a)) * (ir * .48f)) }; drawCircle(Color(0xFFFFE27A), ir * .32f, c) }
            4 -> { drawCircle(Color(0xFFFFD84A), ir, c); drawCircle(Color(0xFF2A1830), ir * .11f, c + Offset(-ir * .35f, -ir * .2f)); drawCircle(Color(0xFF2A1830), ir * .11f, c + Offset(ir * .35f, -ir * .2f)); drawArc(Color(0xFF2A1830), 20f, 140f, false, c - Offset(ir * .5f, ir * .3f), Size(ir, ir * .9f), style = Stroke(ir * .1f, cap = StrokeCap.Round)) }
            5 -> for ((i, rc) in listOf(Color(0xFFE8434F), Color(0xFFFFB13B), Color(0xFFFFE27A), Color(0xFF4CB04A), Color(0xFF3FA7E0)).withIndex()) drawArc(rc, 180f, 180f, false, c - Offset(ir * (1f - i * .16f), ir * (.7f - i * .16f)), Size(ir * 2f * (1f - i * .16f), ir * 2f * (1f - i * .16f)), style = Stroke(ir * .15f))
            6 -> { drawCircle(Color(0xFF8A5A3A), ir * .45f, c + Offset(0f, ir * .25f)); for (k in 0 until 4) drawCircle(Color(0xFF8A5A3A), ir * .2f, c + Offset((k - 1.5f) * ir * .38f, -ir * (.35f + (if (k == 1 || k == 2) .18f else 0f)))) }
            else -> { drawCircle(col, ir * .8f, c); drawCircle(Color.White, ir * .4f, c); drawCircle(col, ir * .2f, c) }
        }
        drawCircle(Color.Black.copy(alpha = .08f), r, c, style = Stroke(r * .06f))
    }
}

private fun DrawScope.drawCwStickerTray(l: CwLay, s: CarWashState, v: CwView, dark: Boolean) {
    for (i in 0 until CarWash.STICKERS) { val c = l.sticker(i); val bob = sin(v.t * 2f + i) * l.stickerR * .04f; drawCwSticker(i, c + Offset(0f, bob), l.stickerR, (i - 3.5f) * 4f) }
    // The flag to drive away, with a gentle pulse.
    val p = 1f + .05f * sin(v.t * 4f); val c = l.go; val r = l.goR * p
    drawCircle(Color.Black.copy(alpha = .16f), r, c + Offset(0f, r * .1f)); drawCircle(Color(0xFF4CB04A), r, c); drawCircle(Color.White, r, c, style = Stroke(r * .08f))
    drawLine(Color.White, c + Offset(-r * .35f, -r * .5f), c + Offset(-r * .35f, r * .55f), r * .1f, StrokeCap.Round)
    val flag = Path().apply { moveTo(c.x - r * .3f, c.y - r * .5f); quadraticTo(c.x + r * .1f, c.y - r * .62f + sin(v.t * 6f) * r * .05f, c.x + r * .5f, c.y - r * .45f); lineTo(c.x + r * .5f, c.y + r * .05f); quadraticTo(c.x + r * .1f, c.y - r * .05f, c.x - r * .3f, c.y + r * .05f); close() }
    drawPath(flag, Color.White); clipPath(flag) { for (x in 0 until 4) for (y in 0 until 3) if ((x + y) % 2 == 0) drawRect(Color(0xFF2A1830), Offset(c.x - r * .3f + x * r * .2f, c.y - r * .55f + y * r * .2f), Size(r * .2f, r * .2f)) }
}

// ==================== GROWN-UPS ====================

@Composable
private fun CwGrownUps(open: Boolean, store: TopGamesStore, game: VaultGame, endless: Boolean, daily: Boolean, onClose: () -> Unit, onNew: () -> Unit) {
    if (!open) return
    Box(Modifier.fillMaxSize().background(Color(0xFF140A1E).copy(alpha = .55f)).pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } }, contentAlignment = Alignment.Center) {
        Surface(Modifier.safeDrawingPadding().padding(18.dp).widthIn(max = 460.dp).fillMaxWidth(), shape = RoundedCornerShape(30.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 12.dp, border = BorderStroke(1.dp, Look.Edge)) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("For grown-ups", fontSize = 22.sp, lineHeight = 26.sp, fontWeight = FontWeight.Black)
                        Text("Each level is a new vehicle. Every tool works at any time, and the next one comes up by itself.", color = Look.InkSoft, fontSize = 14.sp, lineHeight = 18.sp)
                    }
                    Surface(onClick = onClose, modifier = Modifier.size(44.dp).semantics { contentDescription = "Close" }, shape = CircleShape, color = Look.CreamDeep) { Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Close, null, Modifier.size(22.dp), tint = Look.Accent) } }
                }
                if (!daily) {
                    Text("Play", color = Look.InkSoft, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    B5ModePills(listOf("Levels", "Endless"), if (endless) 1 else 0) { i -> if ((i == 1) != endless) { store.playTap(); store.setEndless(game.id, i == 1); onClose() } }
                }
                LookButton("Start this one again, muddy", Modifier.fillMaxWidth(), quiet = true) { onNew() }
            }
        }
    }
}

// ==================== GUIDE AND COVER ====================

private fun DrawScope.cwDemo(s: CarWashState, t: Float, tool: Int, hand: Offset? = null) {
    val l = CwLay(size, false); drawCwBay(l, false)
    val v = CwView().also { it.t = t; it.tool = tool; it.toolAt = -9f; it.hand = hand }
    drawCwPuddles(l, s, t); drawCwVehicle(l, s, t, 0f, v)
    if (s.stage == 0) drawCwTools(l, v, CarWash.step(s), false) else drawCwStickerTray(l, s, v, false)
    hand?.let { drawCwToolInHand(tool, it, l.toolR, t) }
}

private fun cwRubbed(level: Int, tool: Int, k: Float): CarWashState {
    var s = CarWash.new(level, false, 7)
    if (tool >= CarWash.BRUSH) s = CarWash.use(s, CarWash.SOAP, CarWash.body(s.vehicle), 100)
    if (tool >= CarWash.HOSE) s = CarWash.use(s, CarWash.BRUSH, CarWash.body(s.vehicle), 100)
    val body = CarWash.body(s.vehicle); val upto = (body.size * k).toInt()
    return CarWash.use(s, tool, body.filter { it % CarWash.COLS < CarWash.COLS * k }.take(maxOf(upto, 0)), 100).copy(stage = 0)
}

internal val CarWashGuide = arcadeGuide(
    GuidePage("Bubbles first", "Rub the sponge over the muddy car to make lots of bubbles.", 3.2f) { t, _ ->
        val l = CwLay(size, false); val k = soft(t, .3f, 2.6f); val p = l.at(k, .55f + .15f * sin(t * 9f))
        cwDemo(cwRubbed(1, CarWash.SOAP, k), t, CarWash.SOAP, p)
    },
    GuidePage("Scrub and rinse", "Scrub the mud away, then spray the bubbles off with the hose.", 3.2f) { t, _ ->
        val l = CwLay(size, false); val k = soft(t, .3f, 2.6f); val p = l.at(k, .55f + .15f * sin(t * 9f))
        cwDemo(cwRubbed(1, CarWash.BRUSH, k), t, CarWash.BRUSH, p)
    },
    GuidePage("Dry and shine", "Blow it dry, then polish it until it sparkles.", 3f) { t, _ ->
        var s = CarWash.new(2, false, 3); val b = CarWash.body(s.vehicle)
        for (tool in 0..3) s = CarWash.use(s, tool, b, 100)
        s = if (t > 1.5f) CarWash.use(s, CarWash.POLISH, b, 100).copy(stage = 0) else s
        val l = CwLay(size, false); cwDemo(s, t, CarWash.POLISH, l.at(((t * .5f) % 1f), .5f))
    },
    GuidePage("Stickers!", "Drag stickers anywhere, then tap the flag to wave it off.", 3f) { t, _ ->
        var s = CarWash.new(3, false, 5); val b = CarWash.body(s.vehicle)
        for (tool in 0..4) s = CarWash.use(s, tool, b, 100)
        val n = (t / .8f).toInt().coerceAtMost(3); for (i in 0 until n) s = CarWash.stick(s, i * 2, CwStickerSpots[i].x, CwStickerSpots[i].y, (i - 1) * 12f)
        cwDemo(s, t, CarWash.POLISH)
        val l = CwLay(size, false); if (n >= 3) drawFinger(l.go + Offset(l.goR * .2f, l.goR * .3f), l.goR, 1f, (t % 1f) < .3f)
    }
)

internal val CarWashCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    // A shiny red car half covered in bubbles, with the sponge.
    val w = size.width; val h = size.height; val m = min(w, h)
    val bw = m * 1.9f; val box = Rect(w / 2 - bw / 2, h * .5f - bw * .27f, w / 2 + bw / 2, h * .5f + bw * .23f)
    val l = CwLay(Size(box.width / .9f, box.width / .9f / .8f), false)
    translate(box.left - l.box.left, box.top - l.box.top) {
        var s = CarWash.new(1, false, 11).copy(paint = 0); val b = CarWash.body(0)
        s = s.copy(mud = List(CarWash.CELLS) { 0 }, foam = List(CarWash.CELLS) { i -> if (i % CarWash.COLS < 7 && i in b) 90 else 0 }, shine = List(CarWash.CELLS) { i -> if (i % CarWash.COLS >= 9 && i in b) 100 else 0 })
        drawCwVehicle(l, s, 1.1f, 0f, CwView())
        drawCwToolIcon(CarWash.SOAP, l.at(.2f, .1f), l.toolR * 1.1f, 0f)
        drawCwTwinkle(l.at(.85f, .1f), l.cell * 1.2f); drawCwTwinkle(l.at(.7f, .3f), l.cell * .7f)
    }
}
