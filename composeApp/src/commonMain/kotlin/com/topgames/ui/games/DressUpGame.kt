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
import androidx.compose.material.icons.rounded.Checkroom
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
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
import com.topgames.core.games.DressPhoto
import com.topgames.core.games.DressState
import com.topgames.core.games.DressUp
import com.topgames.core.games.DressWorn
import com.topgames.ui.*
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

// Dress the Bear, ages 2 to 8: a friend stands in a cosy room by a window. Tap a picture in the drawers below and the
// friend puts it on; tap it again for a new colour. Tap the window and the weather changes: sun, rain, snow, wind or a
// starry night. Two pieces that suit the weather make the friend twirl. The camera takes a photo for the wall. Playing
// opens new clothes and new friends; everything each friend wears is kept.

// ==================== LAYOUT ====================

/** Seven drawers of clothes and one of friends. */
private const val DuTabs = DressUp.FRIENDS_TAB + 1
private const val DuFriends = DressUp.FRIENDS_TAB

private class DuLay(val size: Size, val wide: Boolean) {
    val w = size.width; val h = size.height
    val room = if (wide) Rect(0f, 0f, w * .6f, h) else Rect(0f, 0f, w, h * .64f)
    val tray = if (wide) Rect(w * .6f, 0f, w, h) else Rect(0f, h * .64f, w, h)
    val rw = room.width; val rh = room.height
    val floorY = room.top + rh * .76f
    val s = min(rh * .56f, rw * .6f)
    val friend = Offset(room.left + rw * .5f, floorY + rh * .12f - s * .46f)
    val window = Rect(room.left + rw * .05f, room.top + rh * .07f, room.left + rw * .35f, room.top + rh * .44f)
    val board = Rect(room.left + rw * .67f, room.top + rh * .09f, room.left + rw * .95f, room.top + rh * .40f)
    val m = min(rw, rh)

    fun tab(i: Int): Rect = if (!wide) {
        val pad = tray.width * .025f; val tw = (tray.width - pad * 2) / DuTabs
        Rect(tray.left + pad + i * tw + tw * .05f, tray.top + tray.height * .05f, tray.left + pad + (i + 1) * tw - tw * .05f, tray.top + tray.height * .25f)
    } else {
        val pad = tray.width * .05f; val tw = (tray.width - pad * 2) / 4f; val th = tray.height * .14f; val r = i / 4; val c = i % 4
        Rect(tray.left + pad + c * tw + tw * .05f, tray.top + tray.height * .04f + r * th + th * .05f, tray.left + pad + (c + 1) * tw - tw * .05f, tray.top + tray.height * .04f + (r + 1) * th - th * .05f)
    }
    val drawer = if (!wide) Rect(tray.left + tray.width * .02f, tray.top + tray.height * .29f, tray.right - tray.width * .02f, tray.bottom - tray.height * .03f)
        else Rect(tray.left + tray.width * .04f, tray.top + tray.height * .34f, tray.right - tray.width * .04f, tray.bottom - tray.height * .03f)

    fun cards(n: Int): List<Rect> {
        val a = Rect(drawer.left + drawer.width * .02f, drawer.top + drawer.height * .06f, drawer.right - drawer.width * .02f, drawer.bottom - drawer.height * .06f)
        val cols = if (wide) 3 else if (n <= 6) 6 else (n + 1) / 2
        val rows = (n + cols - 1) / cols
        val cw = a.width / cols; val ch = min(a.height / maxOf(rows, if (wide) 3 else 1), cw * 1.2f)
        val y0 = a.top + (a.height - ch * rows) / 2f; val gap = min(cw, ch) * .06f
        return (0 until n).map { i ->
            val r = i / cols; val inRow = min(cols, n - r * cols); val x0 = a.left + (a.width - cw * inRow) / 2f; val c = i % cols
            Rect(x0 + c * cw + gap, y0 + r * ch + gap, x0 + (c + 1) * cw - gap, y0 + (r + 1) * ch - gap)
        }
    }
    fun inFriend(p: Offset) = abs(p.x - friend.x) < s * .4f && p.y > friend.y - s * .52f && p.y < friend.y + s * .5f
    fun inWindow(p: Offset) = Rect(window.left - m * .02f, window.top - m * .02f, window.right + m * .02f, window.bottom + m * .05f).contains(p)
    fun photoSpot(i: Int): Offset = when (i) { 0 -> Offset(board.left + board.width * .3f, board.top + board.height * .35f); 1 -> Offset(board.left + board.width * .71f, board.top + board.height * .33f); else -> Offset(board.center.x, board.top + board.height * .7f) }
    val photoW get() = board.width * .42f
}

/** What sits in one drawer: -1 takes the piece off; for the friends drawer these are animals. */
private fun duCodes(tab: Int): List<Int> = if (tab == DuFriends) listOf(DressUp.BEAR) + DressUp.Unlocks.filter { it >= 100 }.map { it - 100 }
    else listOf(-1) + DressUp.Items.indices.filter { DressUp.Items[it].slot == tab }

/** Where on the friend each kind of piece sits, for sparkles. */
private fun duAnchor(slot: Int, c: Offset, s: Float): Offset { val g = DressGeo(c, s, 0)
    return when (slot) { DressUp.HEAD -> g.head - Offset(0f, g.r * .9f); DressUp.EYES -> g.head; DressUp.NECK -> Offset(c.x, g.neckY); DressUp.BODY -> g.body; DressUp.FEET -> g.foot(1); DressUp.HAND -> g.hand(1); else -> g.body + Offset(g.bw, 0f) } }

private class DuView {
    var t by mutableFloatStateOf(0f)
    var hopAt = -9f; var twirlAt = -9f; var wearAt = -9f; var wearSlot = -1; var swapAt = -9f
    var weatherFrom = 0; var weatherAt = -9f
    var flashAt = -9f; var photo: DressPhoto? = null
    var drag by mutableStateOf<Int?>(null); var dragAt = Offset.Zero
    val wiggle = HashMap<Int, Float>()
    var newCode = -999; var newAt = -9f
    var hintCode by mutableStateOf<Int?>(null)
    var blinkAt = 0f
    var boardTapAt = -9f
}

// ==================== THE GAME ====================

@Composable
internal fun DressUpGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { DressUpBoard(game, state, store, endless) }
}

@Composable
private fun DressUpBoard(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val kept = rememberKeepsake(store, game.id, session)
    val first = remember(session) { kept.read()?.let { decodeSavedGame(it, DressState.serializer()) }?.takeIf { it.isUsable } }
    var now by remember(session) { mutableStateOf(DressUp.atLevel((first ?: DressUp.start(level, endless)).copy(endless = endless), level)) }
    fun keep(s: DressState) { now = s; kept.put(GameSaveJson.encodeToString(DressState.serializer(), s)) }
    var tab by remember(session) { mutableStateOf(now.tab) }
    var finished by remember(session) { mutableStateOf(false) }
    var grown by remember(session) { mutableStateOf(false) }
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current
    val sparks = remember(session) { Sparks() }; val sprites = remember(session) { MatchSprites() }; val view = remember(session) { DuView() }
    val rng = remember(session) { Random(calmNanos().toInt()) }
    var hint by remember(session) { mutableStateOf<String?>(null) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var lay by remember { mutableStateOf<DuLay?>(null) }
    fun shout(s: String) { scope.launch { cheer = s; totFrameDelay(1500); if (cheer == s) cheer = null } }

    LaunchedEffect(session) {
        // A piece (or a friend) that has just opened shows in its drawer with a sparkle.
        val opened = if (first != null && first.level < level && !endless) DressUp.Unlocks.getOrNull(level - 2) else null
        if (opened != null) { view.newCode = opened; view.newAt = .3f; tab = if (opened >= 100) DuFriends else DressUp.Items[opened].slot }
        store.playClip("doll_rustle.wav", 0, .55f)
        var last = 0L
        while (true) withFrameNanos { n -> val dt = if (last == 0L) 0f else ((n - last) / 1e9f).coerceAtMost(.05f); last = n; view.t += dt }
    }
    LaunchedEffect(hint) { if (hint != null) { totFrameDelay(9000); hint = null; view.hintCode = null } }
    LaunchedEffect(session) { store.playClip(DuWeatherSounds[now.weather], 0, .4f) }

    // ---------- What a touch does ----------
    fun played(s: DressState) {
        if (finished) return
        val next = DressUp.touch(s); keep(next)
        if (endless && next.play % 25 == 0) store.updateVaultBestScore(game, next.play)
        if (!finished && DressUp.levelDone(next)) {
            finished = true; val code = DressUp.nextOpen(next)
            store.playClip("tot_tada.wav", 0, .8f); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            lay?.let { l -> for (k in 0 until 6) sparks.totConfetti(Offset(l.room.left + l.rw * (.15f + .14f * k), l.room.top + l.rh * (.3f + .15f * (k % 2))), l.m * .05f, 2) }
            shout(if (code >= 100) "A new friend!" else "Something new!")
            val title = when { code >= 100 -> "A new friend is coming!"; code == -1 -> "A new colour!"; code == -2 -> "A present!"; else -> "The ${DressUp.Items[code].name} is ready!".replaceFirstChar { it.uppercase() } }
            scope.launch { totFrameDelay(2300); store.recordVaultWin(game, next.play, title, 3) }
        }
    }

    fun choose(code: Int, at: Offset?) {
        val l = lay ?: return; val s = now
        view.hintCode = null
        if (tab == DuFriends) {
            if (code !in DressUp.friends(s)) { shout("Dress up to meet new friends"); view.wiggle[code] = view.t; store.playClip("tot_pat.wav", 0, .45f); return }
            if (code == s.friend) { view.hopAt = view.t; store.playClip(totAnimalVoice(code), rng.nextInt(-1, 2), .6f); played(s); return }
            view.swapAt = view.t; store.playClip("tot_boing.wav", rng.nextInt(0, 3), .5f); store.playClip(totAnimalVoice(code), 0, .6f)
            sparks.totConfetti(l.friend, l.s * .08f, 2); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            played(DressUp.friend(s, code).copy(tab = tab)); return
        }
        if (code == -1) {
            val had = DressUp.outfit(s).any { it.slot == tab }
            if (had) { store.playClip("doll_rustle.wav", 2, .55f); sparks.burst(duAnchor(tab, l.friend, l.s), Color.White, l.s * .05f, 6, .7f); view.wearAt = view.t; view.wearSlot = tab; played(DressUp.takeOff(s, tab).copy(tab = tab)) }
            else store.playClip("tot_pat.wav", 2, .4f)
            return
        }
        if (code !in DressUp.items(s)) { shout("Finish outfits to unlock this"); view.wiggle[code] = view.t; store.playClip("tot_pat.wav", 0, .45f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); return }
        val wasReady = DressUp.ready(s); val worn = DressUp.outfit(s).firstOrNull { it.slot == tab && it.item == code }
        val next = if (worn != null) DressUp.recolour(s, tab) else DressUp.wear(s, code)
        val anchor = duAnchor(tab, l.friend, l.s)
        if (worn != null) { store.playClip("colour_bell.wav", rng.nextInt(-2, 3), .5f); sparks.burst(anchor, TotRainbow[rng.nextInt(TotRainbow.size)], l.s * .06f, 8, .8f) }
        else { store.playClip("doll_rustle.wav", rng.nextInt(-1, 2), .6f); store.playClip("pizza_plop_${1 + rng.nextInt(3)}.wav", 3, .35f); sparks.burst(anchor, Color(0xFFFFF2B0), l.s * .06f, 8, .8f) }
        view.wearAt = view.t; view.wearSlot = tab; haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        played(next.copy(tab = tab))
        if (!wasReady && DressUp.ready(now)) scope.launch {
            totFrameDelay(350); view.twirlAt = view.t; store.playClip("dress_twirl.wav", 0, .55f); store.playClip(totAnimalVoice(now.friend), 2, .5f)
            sparks.totConfetti(l.friend - Offset(0f, l.s * .2f), l.s * .07f, 3); shout("Ready for ${DressUp.Outings[now.weather]}!")
        }
    }

    fun nextWeather() {
        val s = now; view.weatherFrom = s.weather; view.weatherAt = view.t
        val next = DressUp.weather(s, s.weather + 1)
        store.playClip(DuWeatherSounds[next.weather], 0, .5f); store.playClip("tot_page.wav", 2, .35f)
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        lay?.let { l -> sparks.burst(l.window.center, Color.White, l.m * .05f, 7, .8f) }
        played(next)
        if (DressUp.ready(next)) scope.launch { totFrameDelay(700); view.twirlAt = view.t; store.playClip("dress_twirl.wav", 2, .5f) }
    }

    fun snap() {
        val l = lay ?: return; if (view.t - view.flashAt < 1.4f) return
        val s = DressUp.snap(now)
        view.flashAt = view.t; view.photo = s.photos.first()
        store.playClip("dress_shutter.wav", 0, .7f); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        scope.launch { totFrameDelay(250); store.playClip(totAnimalVoice(s.friend), 3, .5f); view.hopAt = view.t; totFrameDelay(1900); store.playClip("tot_pat.wav", 4, .45f); sparks.burst(l.photoSpot(0), Color(0xFFFFE27A), l.m * .04f, 6, .6f) }
        if (endless) store.updateVaultBestScore(game, s.shots)
        played(s)
    }

    fun showHint() {
        val s = now; val bit = 1 shl s.weather
        val want = DressUp.items(s).filter { DressUp.Items[it].suits and bit != 0 && DressUp.outfit(s).none { w -> w.item == it } }
        val pick = want.sortedBy { if (DressUp.outfit(s).any { w -> w.slot == DressUp.Items[it].slot }) 1 else 0 }.firstOrNull()
        val sky = DressUp.WeatherNames[s.weather].replaceFirstChar { it.uppercase() }
        if (pick == null) { hint = "$sky and ready to go! Tap the window for new weather, or take a photo."; view.hintCode = null }
        else { hint = "$sky! Try the ${DressUp.Items[pick].name}."; tab = DressUp.Items[pick].slot; view.hintCode = pick }
    }

    val shownLevel = if (endless) 0 else level
    GameTable(
        ratio = { wide -> if (wide) 1.62f else .8f },
        top = { m, _ ->
            val s = now
            if (endless) GoalCard(m, "Free play  ·  ${TotAnimalNames[s.friend].replaceFirstChar { it.uppercase() }}", "Everything is open", null, "${s.shots}", "photos")
            else {
                val code = DressUp.nextOpen(s)
                GoalCard(m, "Level $shownLevel  ·  Unlock", DressUp.openName(code).replaceFirstChar { it.uppercase() }, DressUp.progress(s), "${DressUp.items(s).size}", "clothes")
            }
        },
        tools = { m, wide ->
            ToolGrid(m, wide,
                { ToolTile(it, Icons.Rounded.PhotoCamera, "Photo", ready = !finished) { snap() } },
                { ToolTile(it, Icons.Rounded.WbSunny, "Weather", ready = !finished) { nextWeather() } },
                { ToolTile(it, Icons.Rounded.Lightbulb, "Hint", ready = !finished) { store.playTap(); showHint() } },
                { TotLockTile(it) { grown = true } })
        }
    ) { wide ->
        Box(Modifier.fillMaxSize().calmBoard(28.dp)) {
            val dark = Look.dark
            Canvas(Modifier.fillMaxSize()) { val img = sprites.get("duroom$dark$wide", size.width.toInt(), size.height.toInt()) { drawDuRoom(DuLay(size, wide), dark) }; putSprite(img, center, size.width, size.height) }
            Canvas(
                Modifier.fillMaxSize().semantics { val s = now; contentDescription = "A ${TotAnimalNames[s.friend]} in a cosy room. Outside it is ${DressUp.WeatherNames[s.weather]}. It is wearing ${DressUp.outfit(s).joinToString { DressUp.Items[it.item].name }.ifEmpty { "nothing yet" }}. Tap the pictures in the drawers to dress it, tap the window to change the weather." }
                    .pointerInput(session, wide) {
                        awaitEachGesture {
                            val down = awaitFirstDown(); if (finished) return@awaitEachGesture
                            val l = lay ?: return@awaitEachGesture; val p0 = down.position
                            val codes = duCodes(tab); val cards = l.cards(codes.size)
                            val hitTab = (0 until DuTabs).firstOrNull { l.tab(it).contains(p0) }
                            val hitCard = cards.indexOfFirst { it.contains(p0) }
                            var moved = 0f; var at = p0
                            down.consume()
                            while (true) {
                                val e = awaitPointerEvent(); val ch = e.changes.firstOrNull { it.id == down.id } ?: break
                                moved += (ch.position - ch.previousPosition).getDistance(); at = ch.position
                                if (hitCard >= 0 && moved > 12.dp.toPx() && tab != DuFriends && codes[hitCard] in DressUp.items(now)) { if (view.drag == null) store.playClip("tot_pick.wav", 0, .5f); view.drag = codes[hitCard]; view.dragAt = at; ch.consume() }
                                if (!ch.pressed) break
                            }
                            val dragged = view.drag
                            view.drag = null
                            if (dragged == null && moved >= 15.dp.toPx() && hitCard >= 0 &&
                                tab != DuFriends && codes[hitCard] >= 0 && codes[hitCard] !in DressUp.items(now)) {
                                choose(codes[hitCard], null)
                            }
                            when {
                                dragged != null -> if (l.inFriend(at)) choose(dragged, at) else store.playClip("tot_pat.wav", 0, .4f)
                                hitTab != null && moved < 15.dp.toPx() -> { if (hitTab != tab) { tab = hitTab; store.playClip("tot_page.wav", hitTab % 4, .45f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } }
                                hitCard >= 0 && moved < 15.dp.toPx() -> choose(codes[hitCard], cards[hitCard].center)
                                moved < 15.dp.toPx() && l.inWindow(p0) -> nextWeather()
                                moved < 15.dp.toPx() && l.inFriend(p0) -> { view.hopAt = view.t; store.playClip("doll_giggle_${rng.nextInt(3)}.wav", 0, .6f); sparks.burst(l.friend - Offset(0f, l.s * .3f), Color(0xFFFF7A9A), l.s * .05f, 5, .6f) }
                                moved < 15.dp.toPx() && l.board.contains(p0) -> { view.boardTapAt = view.t; store.playClip("tot_page.wav", 0, .4f) }
                            }
                        }
                    }
            ) {
                val l = DuLay(size, wide).also { if (lay?.size != it.size || lay?.wide != it.wide) lay = it }
                val s = now; val t = view.t
                drawDuWindow(l, s.weather, view, dark)
                drawDuBoard(l, s, view, sprites, dark)
                drawDuLight(l, s.weather, t, dark)
                drawDuFriend(l, s, view, sprites)
                drawDuTray(l, s, tab, view, sprites, dark)
                view.drag?.let { code ->
                    val anchor = duAnchor(tab, l.friend, l.s)
                    val radius = l.s * (.18f + .018f * sin(t * 6f))
                    drawCircle(Color(0x64FFF2AE), radius, anchor)
                    drawCircle(Color.White, radius, anchor, style = Stroke(l.s * .018f))
                    val r = min(l.cards(1)[0].width, l.cards(1)[0].height) * .9f; val c = view.dragAt - Offset(0f, r * .55f)
                    drawToyShadow(view.dragAt + Offset(0f, r * .1f), r * .8f, r * .25f, .25f)
                    drawDressIcon(code, DressUp.outfit(s).firstOrNull { it.item == code }?.colour ?: 0, Rect(c.x - r / 2, c.y - r / 2, c.x + r / 2, c.y + r / 2), t) }
                drawDuPhotoMoment(l, view, sprites)
                view.hintCode?.let { code -> val i = duCodes(tab).indexOf(code); if (i >= 0) { val card = l.cards(duCodes(tab).size)[i]; val k = (t % 1.6f) / 1.6f
                    drawFinger(card.center + Offset(card.width * .15f, card.height * .1f), card.height * .5f, 1f, k in .2f..0.5f) } }
            }
            SparkLayer(sparks, Modifier.fillMaxSize())
            Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
            Calm3Banner(session, if (endless) "Free play  ·  Dress up" else "Dress up", if (view.newCode != -999) "Something new is in the drawers" else "Try clothes. Tap the window for weather.", Icons.Rounded.Checkroom, below = false)
            CalmHintCard(hint, false) { hint = null; view.hintCode = null }
        }
    }
    DuGrownUps(grown, store, game, endless, state.dailyModeActive, onClose = { grown = false },
        onFresh = { grown = false; keep(DressUp.clear(now)); store.playClip("doll_rustle.wav", 0, .6f) })
}

private val DuWeatherSounds = listOf("pond_bird.wav", "pond_rain.wav", "chime_breeze.wav", "kite_wind.wav", "pond_cricket.wav")

// ==================== THE ROOM ====================

/** The room, drawn once: wallpaper, a picture rail, the floor, a rug, a plant, a lamp, a cork board and the window's hole. */
private fun DrawScope.drawDuRoom(l: DuLay, dark: Boolean) {
    val r = l.room; val m = l.m
    // Wallpaper: soft stripes with little flowers.
    val wall = if (dark) Color(0xFF5B4A7E) else Color(0xFFFFE3D6); val wall2 = if (dark) Color(0xFF524372) else Color(0xFFFFD6C8)
    drawRect(Brush.verticalGradient(listOf(wall.warm(.1f), wall), r.top, l.floorY), r.topLeft, Size(r.width, l.floorY - r.top))
    var x = r.left; var k = 0
    while (x < r.right) { if (k % 2 == 0) drawRect(wall2, Offset(x, r.top), Size(m * .045f, l.floorY - r.top)); x += m * .045f; k++ }
    for (i in 0 until 26) { val p = Offset(r.left + r.width * scatter(i, 3), r.top + (l.floorY - r.top) * (.05f + .85f * scatter(i, 5)))
        if (l.window.inflate(m * .03f).contains(p) || l.board.inflate(m * .03f).contains(p)) continue
        drawPath(toyShapePath(4, p, m * .012f), (if (dark) Color(0xFF7A68A0) else Color(0xFFFFB9A8)).copy(alpha = .8f)) }
    // A rail and the skirting board.
    drawRect(if (dark) Color(0xFF6E5E94) else Color(0xFFFFF3EA), Offset(r.left, r.top + (l.floorY - r.top) * .62f), Size(r.width, m * .014f))
    // Floor boards.
    val floor = Rect(r.left, l.floorY, r.right, r.bottom)
    drawRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF6A4A3A), Color(0xFF4E3428)) else listOf(Color(0xFFE0A86E), Color(0xFFC98A52)), floor.top, floor.bottom), floor.topLeft, floor.size)
    for (i in 0..12) { val fx = r.left + r.width * i / 12f; drawLine(Color.Black.copy(alpha = .08f), Offset(r.left + r.width * .5f + (fx - r.left - r.width * .5f) * .55f, floor.top), Offset(fx, floor.bottom), m * .004f) }
    for (i in 1..3) drawLine(Color.Black.copy(alpha = .06f), Offset(r.left, floor.top + floor.height * i * i / 16f), Offset(r.right, floor.top + floor.height * i * i / 16f), m * .003f)
    drawRect(Brush.verticalGradient(listOf(if (dark) Color(0xFF8C7AAE) else Color.White, if (dark) Color(0xFF6E5E94) else Color(0xFFF2E2D8)), l.floorY - m * .03f, l.floorY), Offset(r.left, l.floorY - m * .03f), Size(r.width, m * .03f))
    // The rug under the friend.
    val rug = Rect(l.friend.x - l.s * .62f, l.friend.y + l.s * .38f, l.friend.x + l.s * .62f, l.friend.y + l.s * .56f)
    drawOval(Color.Black.copy(alpha = .12f), rug.topLeft + Offset(0f, m * .008f), rug.size)
    drawOval(if (dark) Color(0xFF8E5AA8) else Color(0xFFB98BFF), rug.topLeft, rug.size)
    for ((i, f) in listOf(.82f, .62f, .4f).withIndex()) { val rr = Rect(rug.center.x - rug.width * f / 2, rug.center.y - rug.height * f / 2, rug.center.x + rug.width * f / 2, rug.center.y + rug.height * f / 2)
        drawOval(listOf(Color(0xFFFFE27A), Color(0xFFFF8FB0), Color(0xFF9EE6C8))[i].let { if (dark) it.dim(.25f) else it }, rr.topLeft, rr.size, style = Stroke(m * .01f)) }
    // A plant on the left and a lamp on the right.
    val pot = Offset(r.left + r.width * .1f, l.floorY + r.height * .08f); val ps = m * .09f
    for (i in 0 until 7) { val a = -150f + i * 20f; val tip = pot + dressTurn(Offset(ps * 1.3f, 0f), a) - Offset(0f, ps * .4f)
        drawPath(Path().apply { moveTo(pot.x, pot.y - ps * .4f); quadraticTo((pot.x + tip.x) / 2 - ps * .2f, tip.y, tip.x, tip.y); quadraticTo((pot.x + tip.x) / 2 + ps * .2f, (pot.y + tip.y) / 2, pot.x, pot.y - ps * .4f) }, (if (i % 2 == 0) Color(0xFF4FAE4A) else Color(0xFF3F8A4A)).let { if (dark) it.dim(.25f) else it }) }
    drawPath(Path().apply { moveTo(pot.x - ps * .45f, pot.y - ps * .45f); lineTo(pot.x + ps * .45f, pot.y - ps * .45f); lineTo(pot.x + ps * .32f, pot.y + ps * .35f); lineTo(pot.x - ps * .32f, pot.y + ps * .35f); close() }, Brush.horizontalGradient(listOf(Color(0xFFE8803A), Color(0xFFC85A2A)), pot.x - ps * .45f, pot.x + ps * .45f))
    drawRect(Color(0xFFF29A5A), Offset(pot.x - ps * .5f, pot.y - ps * .5f), Size(ps, ps * .12f))
    val lamp = Offset(r.left + r.width * .9f, l.floorY + r.height * .1f); val ls = m * .1f
    drawLine(Color(0xFF6A5A70), lamp, lamp - Offset(0f, ls * 2.1f), m * .008f); drawOval(Color(0xFF6A5A70), Offset(lamp.x - ls * .3f, lamp.y - ls * .06f), Size(ls * .6f, ls * .14f))
    val shade = Path().apply { moveTo(lamp.x - ls * .25f, lamp.y - ls * 2.5f); lineTo(lamp.x + ls * .25f, lamp.y - ls * 2.5f); lineTo(lamp.x + ls * .42f, lamp.y - ls * 2.0f); lineTo(lamp.x - ls * .42f, lamp.y - ls * 2.0f); close() }
    drawPath(shade, Brush.verticalGradient(listOf(Color(0xFFFFE6A8), Color(0xFFFFC96A)), lamp.y - ls * 2.5f, lamp.y - ls * 2f))
    // The cork board.
    val b = l.board
    drawRoundRect(Color.Black.copy(alpha = .14f), b.topLeft + Offset(m * .006f, m * .01f), b.size, CornerRadius(m * .02f))
    drawRoundRect(Color(0xFFB07A4A), b.topLeft, b.size, CornerRadius(m * .02f))
    val cork = Rect(b.left + m * .015f, b.top + m * .015f, b.right - m * .015f, b.bottom - m * .015f)
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFE3B27A), Color(0xFFD29A62)), cork.top, cork.bottom), cork.topLeft, cork.size, CornerRadius(m * .012f))
    for (i in 0 until 60) drawCircle(Color(0xFF9A6A3A).copy(alpha = .35f), m * .003f, Offset(cork.left + cork.width * scatter(i, 41), cork.top + cork.height * scatter(i, 43)))
    if (dark) drawRect(Color(0xFF140A2E).copy(alpha = .18f), r.topLeft, r.size)
}

/** The window: the weather outside (fading from the last), a frame, a sill and curtains that sway in the wind. */
private fun DrawScope.drawDuWindow(l: DuLay, weather: Int, v: DuView, dark: Boolean) {
    val w = l.window; val m = l.m; val t = v.t
    val k = soft((t - v.weatherAt) / .7f)
    clipRect(w.left, w.top, w.right, w.bottom) {
        if (k < 1f) drawDressOutside(v.weatherFrom, w, t)
        drawDressOutside(weather, w, t, k)
        drawRect(Brush.linearGradient(listOf(Color.White.copy(alpha = .22f), Color.Transparent, Color.White.copy(alpha = .1f)), w.topLeft, w.bottomRight), w.topLeft, w.size)
    }
    val frame = if (dark) Color(0xFFD8CCE8) else Color.White; val fw = m * .018f
    drawRect(frame, w.topLeft - Offset(fw, fw), Size(w.width + fw * 2, fw)); drawRect(frame, Offset(w.left - fw, w.bottom), Size(w.width + fw * 2, fw))
    drawRect(frame, Offset(w.left - fw, w.top), Size(fw, w.height)); drawRect(frame, Offset(w.right, w.top), Size(fw, w.height))
    drawRect(frame, Offset(w.center.x - fw * .4f, w.top), Size(fw * .8f, w.height)); drawRect(frame, Offset(w.left, w.top + w.height * .48f), Size(w.width, fw * .8f))
    drawRoundRect(if (dark) Color(0xFFBFB0D6) else Color(0xFFF7EDE6), Offset(w.left - fw * 2.2f, w.bottom + fw * .6f), Size(w.width + fw * 4.4f, fw * 1.4f), CornerRadius(fw * .4f))
    // Curtains, tied back; the wind makes them sway.
    val sway = if (weather == 3) sin(t * 2.4f) * m * .012f else sin(t * .8f) * m * .002f
    for (side in listOf(-1, 1)) {
        val top = Offset(if (side < 0) w.left - fw * 1.5f else w.right + fw * 1.5f, w.top - fw * 2f); val wd = w.width * .2f
        val p = Path().apply { moveTo(top.x, top.y); lineTo(top.x - side * wd, top.y); quadraticTo(top.x - side * wd * .4f + sway, w.top + w.height * .55f, top.x - side * wd * .15f + sway, w.bottom + fw * 3f); lineTo(top.x + side * wd * .25f, w.bottom + fw * 3f); close() }
        drawPath(p, Brush.horizontalGradient(listOf(Color(0xFFFF8FB0), Color(0xFFFFC2D2), Color(0xFFFF8FB0)), top.x - wd, top.x + wd).let { it })
        drawPath(p, Color(0xFFE05A86).copy(alpha = .5f), style = Stroke(m * .003f))
        drawCircle(Color(0xFFFFE27A), m * .01f, Offset(top.x - side * wd * .3f + sway * .6f, w.top + w.height * .58f))
    }
    drawRoundRect(Color(0xFFB07A4A), Offset(w.left - fw * 3f, w.top - fw * 2.6f), Size(w.width + fw * 6f, fw * .9f), CornerRadius(fw))
}

/** The light in the room follows the weather: a sunbeam, a grey rainy day, a cool snowy light, or night with the lamp on. */
private fun DrawScope.drawDuLight(l: DuLay, weather: Int, t: Float, dark: Boolean) {
    val r = l.room; val w = l.window
    when (weather) {
        0 -> { val beam = Path().apply { moveTo(w.left, w.top); lineTo(w.right, w.top); lineTo(w.right + r.width * .3f, l.floorY + r.height * .2f); lineTo(w.left + r.width * .2f, l.floorY + r.height * .2f); close() }
            drawPath(beam, Brush.linearGradient(listOf(Color(0xFFFFF4C0).copy(alpha = .28f), Color.Transparent), w.center, Offset(w.right + r.width * .2f, l.floorY + r.height * .2f))) }
        1 -> drawRect(Color(0xFF6A7A9A).copy(alpha = .1f), r.topLeft, r.size)
        2 -> drawRect(Color(0xFFCFE4FF).copy(alpha = .12f), r.topLeft, r.size)
        3 -> drawRect(Color(0xFFFFB070).copy(alpha = .06f), r.topLeft, r.size)
        else -> { drawRect(Color(0xFF14123A).copy(alpha = if (dark) .12f else .26f), r.topLeft, r.size)
            val lamp = Offset(r.left + r.width * .9f, l.floorY + r.height * .1f - l.m * .225f); val glow = .85f + .1f * sin(t * 1.3f)
            drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFFFD27A).copy(alpha = .5f * glow), Color(0xFFFFD27A).copy(alpha = .12f), Color.Transparent), lamp, l.m * .45f), l.m * .45f, lamp) }
    }
}

/** The cork board with the newest three photos pinned to it. */
private fun DrawScope.drawDuBoard(l: DuLay, s: DressState, v: DuView, sprites: MatchSprites, dark: Boolean) {
    val flying = v.photo != null && v.t - v.flashAt < 2.4f
    val shown = s.photos.drop(if (flying) 1 else 0).take(3)
    val wig = (v.t - v.boardTapAt).let { if (it in 0f..0.5f) sin(it * 30f) * 4f * (1f - it / .5f) else 0f }
    for ((i, p) in shown.withIndex().reversed()) {
        drawDuPolaroid(p, l.photoSpot(i), l.photoW * (if (i == 0) 1f else .9f), (if (i % 2 == 0) -6f else 5f) + wig, sprites, dark)
    }
    if (shown.isEmpty()) { // An empty board waits for a photo: a dotted frame with a little camera.
        val c = l.board.center; val w = l.photoW; val h = w * 1.15f
        drawRoundRect(Color.White.copy(alpha = .5f), Offset(c.x - w / 2, c.y - h / 2), Size(w, h), CornerRadius(w * .06f), style = Stroke(l.m * .006f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(l.m * .015f, l.m * .012f))))
        drawRoundRect(Color.White.copy(alpha = .7f), Offset(c.x - w * .22f, c.y - w * .12f), Size(w * .44f, w * .3f), CornerRadius(w * .05f))
        drawCircle(Color(0xFFD29A62), w * .09f, c + Offset(0f, w * .03f)); drawCircle(Color.White.copy(alpha = .7f), w * .05f, c + Offset(0f, w * .03f))
    }
}

/** A photo: a white frame with the friend in its outfit, in front of that day's weather. */
private fun DrawScope.drawDuPolaroid(p: DressPhoto, c: Offset, w: Float, turn: Float, sprites: MatchSprites, dark: Boolean, pin: Boolean = true) {
    val h = w * 1.18f
    rotate(turn, c) {
        drawRoundRect(Color.Black.copy(alpha = .2f), Offset(c.x - w / 2 + w * .03f, c.y - h / 2 + w * .05f), Size(w, h), CornerRadius(w * .03f))
        drawRoundRect(if (dark) Color(0xFFF2EEF6) else Color.White, Offset(c.x - w / 2, c.y - h / 2), Size(w, h), CornerRadius(w * .03f))
        val pw = (w * .86f).toInt().coerceAtLeast(8)
        val img = sprites.get("duphoto/${p.n}/${p.friend}/${p.weather}/${p.worn.hashCode()}", pw, pw) {
            val box = Rect(0f, 0f, size.width, size.height)
            drawDressOutside(p.weather, box, 2f)
            drawDressFriend(p.friend, Offset(size.width * .5f, size.height * .6f), size.height * .78f, p.worn, 1, 1f)
        }
        putSprite(img, Offset(c.x, c.y - h / 2 + w * .07f + w * .43f), w * .86f, w * .86f)
        if (pin) { val pp = Offset(c.x, c.y - h / 2 + w * .04f); drawCircle(Color.Black.copy(alpha = .2f), w * .05f, pp + Offset(w * .01f, w * .02f)); drawCircle(Color(0xFFE8434F), w * .05f, pp); drawCircle(Color.White.copy(alpha = .6f), w * .018f, pp - Offset(w * .015f, w * .015f)) }
    }
}

/** The photo booth moment: a flash, the photo pops up big, then flies to the board. */
private fun DrawScope.drawDuPhotoMoment(l: DuLay, v: DuView, sprites: MatchSprites) {
    val p = v.photo ?: return; val e = v.t - v.flashAt
    if (e < 0f || e > 2.4f) return
    if (e < .45f) drawRect(Color.White.copy(alpha = (1f - e / .45f) * .85f), l.room.topLeft, l.room.size)
    val pop = soft((e - .15f) / .35f); val fly = soft((e - 1.7f) / .55f)
    if (pop <= 0f) return
    val big = l.m * .5f; val from = Offset(l.room.center.x, l.room.top + l.rh * .42f); val to = l.photoSpot(0)
    val c = from + (to - from) * fly - Offset(0f, sin(fly * PI.toFloat()) * l.m * .1f)
    val w = big + (l.photoW - big) * fly
    val bounce = if (fly == 0f) 1f + .06f * sin(pop * PI.toFloat()) else 1f
    scale(pop * bounce, pop * bounce, c) { drawDuPolaroid(p, c, w, -6f * fly + 3f * (1f - fly) * sin(e * 3f), sprites, false, pin = fly > .9f) }
}

/** The friend, breathing and blinking, hopping when tapped, twirling when ready, and popping in when chosen. */
private fun DrawScope.drawDuFriend(l: DuLay, s: DressState, v: DuView, sprites: MatchSprites) {
    val t = v.t; val c0 = l.friend; val sz = l.s
    val hop = (t - v.hopAt).let { if (it in 0f..0.5f) sin(it / .5f * PI.toFloat()) else 0f }
    val tw = (t - v.twirlAt).let { if (it in 0f..1.1f) it / 1.1f else -1f }
    val swap = (t - v.swapAt).let { if (it in 0f..0.45f) it / .45f else 1f }
    val worn = (t - v.wearAt).let { if (it in 0f..0.3f) sin(it / .3f * PI.toFloat()) else 0f }
    val c = c0 - Offset(0f, hop * sz * .09f + (if (tw >= 0f) sin(tw * PI.toFloat()) * sz * .05f else 0f))
    val breath = 1f + .016f * sin(t * 2.2f) + worn * .035f
    val pose = if (hop > 0f || tw >= 0f || (t - v.twirlAt) in 0f..1.8f) 1 else if ((t % 3.7f) < .14f) 2 else 0
    val cold = s.weather == 2 && DressUp.outfit(s).none { DressUp.Items[it.item].suits and DressUp.SNOW != 0 }
    val shiver = if (cold) sin(t * 40f) * sz * .003f * (if ((t % 2.6f) < .6f) 1f else 0f) else 0f
    val grow = if (swap < 1f) .55f + .45f * soft(swap) + .12f * sin(swap * PI.toFloat()) else 1f
    val flip = if (tw >= 0f) cos(tw * 2f * PI.toFloat()) else 1f
    drawToyShadow(c0 + Offset(0f, sz * .47f), sz * .62f * (1f - hop * .2f), sz * .1f, .25f)
    scale(flip * grow, grow * breath * (1f + worn * .03f), c0 + Offset(0f, sz * .45f)) {
        translate(shiver, 0f) { drawDressFriend(s.friend, c, sz, DressUp.outfit(s), pose, t, sprites) }
    }
    // Rosy cold cheeks and a little puff of breath when it is snowy and nothing warm is on.
    if (cold) { val g = DressGeo(c, sz, pose); val k = (t % 2.6f) / 2.6f
        drawCircle(Color.White.copy(alpha = .5f * (1f - k)), sz * (.02f + .04f * k), g.head + Offset(g.r * .5f + k * sz * .12f, g.r * .35f - k * sz * .05f)) }
}

// ==================== THE DRAWERS ====================

private fun DrawScope.drawDuTray(l: DuLay, s: DressState, tab: Int, v: DuView, sprites: MatchSprites, dark: Boolean) {
    val tr = l.tray; val t = v.t; val m = l.m
    // A wooden chest of drawers.
    drawRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF6A4A5E), Color(0xFF4A3244)) else listOf(Color(0xFFE6B07A), Color(0xFFCB8E58)), tr.top, tr.bottom), tr.topLeft, tr.size)
    drawRect(Color.White.copy(alpha = .25f), tr.topLeft, Size(tr.width, m * .008f))
    for (i in 0 until 9) { val y = tr.top + tr.height * scatter(i, 61); drawLine(Color.Black.copy(alpha = .05f), Offset(tr.left, y), Offset(tr.right, y + m * .01f), m * .004f) }
    val open = DressUp.items(s); val friends = DressUp.friends(s); val worn = DressUp.outfit(s)
    // The tabs.
    for (i in 0 until DuTabs) {
        val r = l.tab(i); val on = i == tab; val lift = if (on) r.height * .06f else 0f
        val rr = Rect(r.left, r.top - lift, r.right, r.bottom - lift); val cr = CornerRadius(min(r.width, r.height) * .25f)
        drawRoundRect(Color.Black.copy(alpha = .16f), rr.topLeft + Offset(0f, r.height * .06f), rr.size, cr)
        drawRoundRect(if (on) Color(0xFFFFF8EE) else (if (dark) Color(0xFF8A6A84) else Color(0xFFF3D2AA)), rr.topLeft, rr.size, cr)
        if (on) drawRoundRect(Color(0xFF9B6CF0), rr.topLeft, rr.size, cr, style = Stroke(m * .006f))
        val inner = Rect(rr.left + rr.width * .1f, rr.top + rr.height * .1f, rr.right - rr.width * .1f, rr.bottom - rr.height * .1f)
        if (i == DuFriends) putTotAnimal(sprites, s.friend, inner.center + Offset(0f, inner.height * .05f), inner.height * .95f, 0)
        else drawDressIcon(listOf(0, 5, 8, 12, 15, 21, 24)[i], 0, inner, t)
        if (worn.any { it.slot == i }) drawCircle(Color(0xFF4CB04A), r.width * .07f, Offset(rr.right - r.width * .14f, rr.top + r.width * .14f))
        val fresh = v.newCode != -999 && t - v.newAt < 8f && i == (if (v.newCode >= 100) DuFriends else DressUp.Items.getOrNull(v.newCode)?.slot)
        if (fresh) drawDressSpark(Offset(rr.right - r.width * .12f, rr.top + r.width * .1f), r.width * .14f, t)
    }
    // The open drawer.
    val d = l.drawer
    drawRoundRect(Color.Black.copy(alpha = .18f), d.topLeft + Offset(0f, m * .006f), d.size, CornerRadius(m * .03f))
    drawRoundRect(if (dark) Color(0xFF3A2838) else Color(0xFFFFF4E4), d.topLeft, d.size, CornerRadius(m * .03f))
    drawRoundRect(Color.Black.copy(alpha = .06f), d.topLeft, Size(d.width, d.height * .1f), CornerRadius(m * .03f))
    val codes = duCodes(tab); val cards = l.cards(codes.size)
    val nextCode = DressUp.nextOpen(s); val prog = DressUp.progress(s)
    for ((i, code) in codes.withIndex()) {
        val r0 = cards[i]
        val wig = v.wiggle[code]?.let { (t - it).let { e -> if (e in 0f..0.5f) sin(e * 34f) * 7f * (1f - e / .5f) else 0f } } ?: 0f
        val locked = if (tab == DuFriends) code !in friends else code >= 0 && code !in open
        val wearing = if (tab == DuFriends) code == s.friend else if (code < 0) worn.none { it.slot == tab } else worn.any { it.item == code }
        val popK = if (!locked && code == v.newCode && t - v.newAt < 8f) 1f + .08f * sin(t * 6f) else 1f
        val r = r0
        rotate(wig, r.center) { scale(popK, popK, r.center) {
            val cr = CornerRadius(min(r.width, r.height) * .2f)
            drawRoundRect(Color.Black.copy(alpha = if (locked) .06f else .14f), r.topLeft + Offset(0f, r.height * .04f), r.size, cr)
            drawRoundRect(if (wearing) Color(0xFFF1E6FF) else if (locked) (if (dark) Color(0xFF4A3A4A) else Color(0xFFF0E6DA)) else Color.White, r.topLeft, r.size, cr)
            if (wearing) drawRoundRect(Color(0xFF9B6CF0), r.topLeft, r.size, cr, style = Stroke(min(r.width, r.height) * .05f))
            val inner = Rect(r.left + r.width * .1f, r.top + r.height * .1f, r.right - r.width * .1f, r.bottom - r.height * .1f)
            when {
                tab == DuFriends -> { if (locked) drawDuSilhouette(inner) { putTotAnimal(sprites, code, inner.center + Offset(0f, inner.height * .04f), inner.height * .95f, 0, alpha = .25f) }
                    else putTotAnimal(sprites, code, inner.center + Offset(0f, inner.height * .04f), inner.height * .95f, if (wearing) 1 else 0) }
                code < 0 -> drawDuHanger(inner, if (dark) Color(0xFF9A8AAE) else Color(0xFF9A7A6A))
                locked -> drawDuSilhouette(inner) { drawDressIcon(code, 0, inner, t) }
                else -> drawDressIcon(code, worn.firstOrNull { it.item == code }?.colour ?: 0, inner, t)
            }
            if (locked) {
                val lc = Offset(r.right - r.width * .2f, r.bottom - r.height * .2f); val lr = min(r.width, r.height) * .13f
                if ((tab == DuFriends && nextCode == 100 + code) || nextCode == code) { drawCircle(Color(0xFFEDE4F5), lr * 1.55f, lc); drawArc(Color(0xFFFF9A3D), -90f, 360f * prog, false, lc - Offset(lr * 1.35f, lr * 1.35f), Size(lr * 2.7f, lr * 2.7f), style = Stroke(lr * .35f, cap = StrokeCap.Round)) }
                drawDuLock(lc, lr)
            }
            if (wearing && code >= 0 && tab != DuFriends) { val cc = Offset(r.right - r.width * .16f, r.top + r.width * .16f); drawCircle(Color(0xFF9B6CF0), r.width * .1f, cc)
                drawPath(Path().apply { moveTo(cc.x - r.width * .05f, cc.y); lineTo(cc.x - r.width * .01f, cc.y + r.width * .04f); lineTo(cc.x + r.width * .055f, cc.y - r.width * .035f) }, Color.White, style = Stroke(r.width * .022f, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
        } }
    }
}

private fun DrawScope.drawDuSilhouette(r: Rect, art: DrawScope.() -> Unit) {
    drawContext.canvas.saveLayer(r.inflate(r.width * .2f), Paint())
    art()
    drawRect(Color(0xFFB8A8C0), r.inflate(r.width * .2f).topLeft, r.inflate(r.width * .2f).size, blendMode = BlendMode.SrcIn)
    drawContext.canvas.restore()
}

private fun DrawScope.drawDuLock(c: Offset, r: Float) {
    drawArc(Color(0xFF7A6A86), 180f, 180f, false, Offset(c.x - r * .55f, c.y - r * 1.05f), Size(r * 1.1f, r * 1.1f), style = Stroke(r * .28f))
    drawRoundRect(Color(0xFF8A6AB0), Offset(c.x - r * .8f, c.y - r * .5f), Size(r * 1.6f, r * 1.25f), CornerRadius(r * .3f))
    drawCircle(Color.White.copy(alpha = .85f), r * .18f, c + Offset(0f, r * .08f))
}

private fun DrawScope.drawDuHanger(r: Rect, col: Color) {
    val c = r.center; val w = r.width * .42f; val e = min(r.width, r.height) * .05f
    drawArc(col, 180f, 270f, false, Offset(c.x - w * .16f, r.top + r.height * .14f), Size(w * .32f, w * .32f), style = Stroke(e, cap = StrokeCap.Round))
    drawPath(Path().apply { moveTo(c.x, r.top + r.height * .14f + w * .32f); lineTo(c.x + w, c.y + r.height * .14f); lineTo(c.x - w, c.y + r.height * .14f); close() }, col, style = Stroke(e, join = StrokeJoin.Round))
}

/** A four-pointed twinkle. */
private fun DrawScope.drawDressSpark(c: Offset, r: Float, t: Float) {
    val k = .7f + .3f * sin(t * 6f)
    drawPath(Path().apply { moveTo(c.x, c.y - r * k); quadraticTo(c.x, c.y, c.x + r * k, c.y); quadraticTo(c.x, c.y, c.x, c.y + r * k); quadraticTo(c.x, c.y, c.x - r * k, c.y); quadraticTo(c.x, c.y, c.x, c.y - r * k); close() }, Color(0xFFFFC93C))
}

// ==================== GROWN-UPS ====================

@Composable
private fun DuGrownUps(open: Boolean, store: TopGamesStore, game: VaultGame, endless: Boolean, daily: Boolean, onClose: () -> Unit, onFresh: () -> Unit) {
    if (!open) return
    Box(Modifier.fillMaxSize().background(Color(0xFF140A1E).copy(alpha = .55f)).then(com.topgames.ui.SwallowTaps), contentAlignment = Alignment.Center) {
        Surface(Modifier.safeDrawingPadding().padding(18.dp).widthIn(max = 460.dp).fillMaxWidth(), shape = RoundedCornerShape(30.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 12.dp, border = BorderStroke(1.dp, Look.Edge)) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("For grown-ups", fontSize = 22.sp, lineHeight = 26.sp, fontWeight = FontWeight.Black)
                        Text("Playing opens new clothes, colours and friends. Every friend keeps its outfit.", color = Look.InkSoft, fontSize = 14.sp, lineHeight = 18.sp)
                    }
                    Surface(onClick = onClose, modifier = Modifier.size(44.dp).semantics { contentDescription = "Close" }, shape = CircleShape, color = Look.CreamDeep) { Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Close, null, Modifier.size(22.dp), tint = Look.Accent) } }
                }
                if (!daily) {
                    Text("Play", color = Look.InkSoft, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    B5ModePills(listOf("Open by playing", "Everything open"), if (endless) 1 else 0) { i -> if ((i == 1) != endless) { store.playTap(); store.setEndless(game.id, i == 1); onClose() } }
                }
                LookButton("Hang this friend's clothes back up", Modifier.fillMaxWidth(), quiet = true) { onFresh() }
            }
        }
    }
}

// ==================== GUIDE AND COVER ====================

/** A small scene for the guide: the friend in the room by the window, with one drawer open. */
private fun DrawScope.duDemo(s: DressState, t: Float, tab: Int, weatherFrom: Int = s.weather, weatherAt: Float = -9f, flashAt: Float = -9f, photo: DressPhoto? = null) {
    val l = DuLay(size, false); drawDuRoom(l, false)
    val v = DuView().also { it.t = t; it.weatherFrom = weatherFrom; it.weatherAt = weatherAt; it.flashAt = flashAt; it.photo = photo }
    val sprites = MatchSprites()
    drawDuWindow(l, s.weather, v, false); drawDuBoard(l, s, v, sprites, false); drawDuLight(l, s.weather, t, false)
    drawDuFriend(l, s, v, sprites); drawDuTray(l, s, tab, v, sprites, false); drawDuPhotoMoment(l, v, sprites)
}

private val DuGuideBear = DressUp.wear(DressUp.start(1, false), 15)

internal val DressUpGuide = arcadeGuide(
    GuidePage("Tap to dress up", "Tap a picture in the drawer and the friend puts it on. Tap it again for a new colour.", 3.2f) { t, _ ->
        val l = DuLay(size, false); val on = t > 1.2f
        val s0 = DressUp.takeOff(DuGuideBear, DressUp.HEAD).copy(tab = DressUp.HEAD)
        duDemo(if (on) DressUp.wear(s0, 2) else s0, t, DressUp.HEAD)
        val card = l.cards(duCodes(DressUp.HEAD).size)[duCodes(DressUp.HEAD).indexOf(2)]
        drawFinger(card.center + Offset(card.width * .1f, card.height * .1f), card.height * .55f, 1f - soft(t, 2.6f, 3f), t in .8f..1.3f)
    },
    GuidePage("Change the weather", "Tap the window for sun, rain, snow, wind or a starry night.", 3.6f) { t, _ ->
        val l = DuLay(size, false); val step = (t / 1.2f).toInt().coerceAtMost(2)
        duDemo(DuGuideBear.copy(weather = listOf(0, 1, 2)[step]), t, DressUp.FEET, listOf(0, 0, 1)[step], step * 1.2f)
        val k = (t % 1.2f) / 1.2f; drawFinger(l.window.center + Offset(l.window.width * .15f, l.window.height * .2f), l.m * .14f, 1f, k < .25f)
    },
    GuidePage("Ready to go!", "Two things that suit the weather make the friend twirl. Wellies and a raincoat for the rain!", 3f) { t, _ ->
        val s = DressUp.wear(DressUp.wear(DuGuideBear, 12), 19).copy(weather = 1)
        val v = (t % 3f); duDemoTwirl(s, v)
    },
    GuidePage("Say cheese!", "The camera takes a photo for the wall. Playing opens new clothes and new friends.", 3.2f) { t, _ ->
        val s = DuGuideBear.copy(weather = 0); val p = DressPhoto(s.friend, 0, DressUp.outfit(s), 1)
        duDemo(s.copy(photos = listOf(p)), t, DuFriends, flashAt = .4f, photo = p)
    }
)

private fun DrawScope.duDemoTwirl(s: DressState, t: Float) {
    val l = DuLay(size, false); drawDuRoom(l, false)
    val v = DuView().also { it.t = t + 5f; it.twirlAt = 5.4f; it.weatherAt = -9f; it.weatherFrom = s.weather }
    val sprites = MatchSprites()
    drawDuWindow(l, s.weather, v, false); drawDuBoard(l, s, v, sprites, false); drawDuLight(l, s.weather, v.t, false)
    drawDuFriend(l, s, v, sprites); drawDuTray(l, s, DressUp.BODY, v, sprites, false)
    if (t > .4f) for (k in 0 until 6) { val a = k * 1.047f + t * 2f; val d = l.s * (.35f + .1f * sin(t * 3f + k)); drawDressSpark(l.friend + Offset(cos(a) * d, sin(a) * d * .8f - l.s * .1f), l.s * .04f, t + k) }
}

internal val DressUpCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    val w = size.width; val h = size.height; val m = min(w, h)
    // A window with snow, and the bear in a woolly hat, scarf and puffy coat.
    val win = Rect(w * .5f - m * .85f, h * .12f, w * .5f - m * .2f, h * .8f)
    clipRect(win.left, win.top, win.right, win.bottom) { drawDressOutside(2, win, 1.3f) }
    drawRoundRect(Color.White, win.topLeft - Offset(m * .02f, m * .02f), Size(win.width + m * .04f, win.height + m * .04f), CornerRadius(m * .03f), style = Stroke(m * .03f))
    drawLine(Color.White, Offset(win.center.x, win.top), Offset(win.center.x, win.bottom), m * .02f)
    val worn = listOf(DressWorn(DressUp.HEAD, 1, 0), DressWorn(DressUp.NECK, 8, 0), DressWorn(DressUp.BODY, 13, 0), DressWorn(DressUp.FEET, 16, 0), DressWorn(DressUp.HAND, 22, 0))
    drawDressFriend(DressUp.BEAR, Offset(w * .5f + m * .22f, h * .5f), m * .9f, worn, 1, .5f)
    for (k in 0 until 5) drawDressSpark(Offset(w * .5f + m * (.55f + .1f * (k % 2)), h * (.15f + .16f * k)), m * .04f, k * .7f)
}
