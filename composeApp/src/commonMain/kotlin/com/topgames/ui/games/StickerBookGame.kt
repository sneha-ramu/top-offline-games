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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.MusicNote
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
import com.topgames.core.games.PlacedSticker
import com.topgames.core.games.StickerBook
import com.topgames.core.games.StickerBookState
import com.topgames.ui.*
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

// Sticker Scenes, ages 2 to 8: a sticker book with six pages (farm, sea, space, city, jungle and snow). Drag stickers
// from the tray anywhere on the page, or just tap one and it hops on by itself. Tap a sticker to make it turn round and
// make its sound, drag it to move it, drag it back to the tray to take it off. Pages are kept exactly; playing opens
// the next page.

// ==================== LAYOUT ====================

private class SbLay(val size: Size, val wide: Boolean) {
    val w = size.width; val h = size.height
    val page = if (wide) Rect(w * .02f, h * .04f, w * .66f, h * .96f) else Rect(w * .03f, h * .025f, w * .97f, h * .68f)
    fun tab(i: Int): Rect = if (wide) { val cw = w * .095f; val ch = h * .12f; val c = i % 3; val r = i / 3; Rect(w * .69f + c * (cw + w * .005f), h * .04f + r * (ch + h * .02f), w * .69f + c * (cw + w * .005f) + cw, h * .04f + r * (ch + h * .02f) + ch) }
        else { val cw = (w * .94f) / 6f; Rect(w * .03f + i * cw + cw * .05f, h * .705f, w * .03f + (i + 1) * cw - cw * .05f, h * .785f) }
    fun slot(i: Int): Offset = if (wide) Offset(w * (.73f + .1f * (i % 3)), h * (.4f + .155f * (i / 3))) else Offset(w * (.03f + .94f * ((i % 6) + .5f) / 6f), h * (.85f + .1f * (i / 6)))
    val trayR = if (wide) min(w * .038f, h * .062f) else min(w * .068f, h * .047f)
    val tray = if (wide) Rect(w * .68f, h * .3f, w * .99f, h * .99f) else Rect(0f, h * .79f, w, h)
    fun r(y: Float) = page.height * (.088f + .05f * y) * (if (wide) .85f else 1f)
    fun at(x: Float, y: Float) = Offset(page.left + x * page.width, page.top + y * page.height)
    fun norm(p: Offset) = Offset((p.x - page.left) / page.width, (p.y - page.top) / page.height)
}

private class SbView {
    var t by mutableFloatStateOf(0f)
    var drag by mutableStateOf<Int?>(null); var dragKind = 0; var dragAt = Offset.Zero
    /** A placed sticker being moved, by id. */
    var moving by mutableStateOf<Int?>(null)
    val popAt = HashMap<Int, Float>(); val wiggle = HashMap<Int, Float>()
    var danceAt = -9f; var pageAt = 0f
    var hintOn by mutableStateOf(false)
    var newScene = -1
}

private val SbThingSounds = mapOf(20 to "bubble_pop.wav", 21 to "doll_toot.wav", 26 to "box_whoosh.wav", 31 to "box_whoosh.wav", 32 to "doll_toot.wav", 33 to "doll_toot.wav", 35 to "balloon_squeak.wav", 18 to "tot_star.wav", 28 to "tot_star.wav", 29 to "tot_star.wav", 36 to "tot_star.wav")
private fun sbSound(kind: Int) = if (kind < StickerBook.ANIMALS) totAnimalVoice(kind) else SbThingSounds[kind] ?: "tot_boing.wav"

// ==================== THE GAME ====================

@Composable
internal fun StickerBookGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { StickerBookBoard(game, state, store, endless) }
}

@Composable
private fun StickerBookBoard(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val kept = rememberKeepsake(store, game.id, session)
    val first = remember(session) { kept.read()?.let { decodeSavedGame(it, StickerBookState.serializer()) }?.takeIf { it.isUsable } }
    var now by remember(session) {
        val start = StickerBook.atLevel((first ?: StickerBookState(level = level)).copy(endless = endless), level)
        val fresh = first != null && first.level < level && !endless && level <= StickerBook.SCENES
        mutableStateOf(if (fresh) start.copy(scene = level - 1) else start.copy(scene = start.scene.coerceAtMost(StickerBook.open(start) - 1)))
    }
    fun keep(s: StickerBookState) { now = s; kept.put(GameSaveJson.encodeToString(StickerBookState.serializer(), s)) }
    var finished by remember(session) { mutableStateOf(false) }; var grown by remember(session) { mutableStateOf(false) }
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current
    val sparks = remember(session) { Sparks() }; val sprites = remember(session) { MatchSprites() }; val view = remember(session) { SbView() }
    val rng = remember(session) { Random(calmNanos().toInt()) }
    var hint by remember(session) { mutableStateOf<String?>(null) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var lay by remember { mutableStateOf<SbLay?>(null) }
    fun shout(s: String) { scope.launch { cheer = s; totFrameDelay(1500); if (cheer == s) cheer = null } }

    LaunchedEffect(session) {
        if (first != null && first.level < level && !endless && level <= StickerBook.SCENES) view.newScene = level - 1
        store.playClip("tot_page.wav", 0, .6f)
        var last = 0L
        while (true) withFrameNanos { n -> val dt = if (last == 0L) 0f else ((n - last) / 1e9f).coerceAtMost(.05f); last = n; view.t += dt }
    }
    LaunchedEffect(hint) { if (hint != null) { totFrameDelay(9000); hint = null; view.hintOn = false } }

    fun played(s: StickerBookState) {
        val next = StickerBook.touch(s); keep(next)
        if (endless && next.play % 25 == 0) store.updateVaultBestScore(game, next.play)
        if (!finished && StickerBook.levelDone(next)) {
            finished = true; val code = StickerBook.nextOpen(next)
            store.playClip("tot_tada.wav", 0, .8f); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            lay?.let { l -> for (k in 0 until 6) sparks.totConfetti(l.at(.12f + .15f * k, .3f + .2f * (k % 2)), l.page.height * .05f, 2) }
            shout(if (code >= 0) "A new page!" else "A present!")
            val title = if (code >= 0) "The ${StickerBook.SceneNames[code]} page is open!" else "A present for your book!"
            scope.launch { totFrameDelay(2300); store.recordVaultWin(game, next.play, title, 3) }
        }
    }

    fun stick(kind: Int, at: Offset?) {
        val l = lay ?: return; val s = now
        val spot = at?.let { l.norm(it) } ?: run { // a tapped sticker finds a spot that is not too crowded
            val page = StickerBook.page(s); var best = Offset(.5f, .6f); var bestD = -1f
            repeat(14) { val p = Offset(.12f + rng.nextFloat() * .76f, .3f + rng.nextFloat() * .58f); val d = page.minOfOrNull { hypot(it.x - p.x, it.y - p.y) } ?: 1f; if (d > bestD) { bestD = d; best = p } }
            best
        }
        val next = StickerBook.place(s, kind, spot.x, spot.y)
        if (next === s) return
        val id = next.nextId - 1; view.popAt[id] = view.t
        store.playClip("tot_sticker.wav", rng.nextInt(-1, 3), .6f); scope.launch { totFrameDelay(180); store.playClip(sbSound(kind), rng.nextInt(-1, 2), .5f) }
        sparks.burst(l.at(spot.x, spot.y), TotRainbow[rng.nextInt(TotRainbow.size)], l.r(spot.y) * .8f, 7, .8f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        played(next)
    }

    fun dance() {
        val l = lay ?: return; val page = StickerBook.page(now); view.danceAt = view.t
        val notes = listOf(60, 64, 67, 72, 67, 64, 60, 65, 69, 72)
        scope.launch { for ((i, k) in page.take(10).withIndex()) { store.playClip("tot_key_${notes[i]}.wav", 0, .45f); if (i < 3) store.playClip(sbSound(k.kind), 0, .35f); totFrameDelay(130) } }
        if (page.isEmpty()) store.playClip("tot_boing.wav", 0, .5f)
        sparks.totConfetti(l.page.center, l.page.height * .04f, 2); played(now)
    }

    GameTable(
        ratio = { wide -> if (wide) 1.62f else .8f },
        top = { m, _ ->
            val s = now; val n = StickerBook.page(s).size; val scene = StickerBook.SceneNames[s.scene].replaceFirstChar { it.uppercase() }
            if (endless) GoalCard(m, "Free play  ·  $scene page", "Every page is open", null, "$n", "stickers")
            else { val code = StickerBook.nextOpen(s); GoalCard(m, "Level $level  ·  Decorate the ${scene.lowercase()} page", if (code >= 0) "Next: the ${StickerBook.SceneNames[code]} page" else "Play for a present", StickerBook.progress(s), "$n", "stickers") }
        },
        tools = { m, wide ->
            ToolGrid(m, wide,
                { ToolTile(it, Icons.Rounded.MusicNote, "Dance") { dance() } },
                { ToolTile(it, Icons.Rounded.Lightbulb, "Hint") { store.playTap(); hint = "Drag a sticker onto the picture, or just tap it. Tap a sticker on the page to make it turn round."; view.hintOn = true } },
                { TotLockTile(it) { grown = true } })
        }
    ) { wide ->
        Box(Modifier.fillMaxSize().calmBoard(28.dp)) {
            val dark = Look.dark
            Canvas(
                Modifier.fillMaxSize().semantics { val s = now; contentDescription = "Sticker book, the ${StickerBook.SceneNames[s.scene]} page, with ${StickerBook.page(s).size} stickers. Drag stickers from the tray onto the picture, or tap them. Tap a sticker on the page to turn it round." }
                    .pointerInput(session, wide) {
                        awaitEachGesture {
                            val down = awaitFirstDown(); val l = lay ?: return@awaitEachGesture; val p0 = down.position; val s0 = now
                            val tray = StickerBook.Trays[s0.scene]
                            val trayHit = tray.indices.firstOrNull { hypot(p0.x - l.slot(it).x, p0.y - l.slot(it).y) < l.trayR * 1.2f }
                            val tabHit = (0 until StickerBook.SCENES).firstOrNull { l.tab(it).contains(p0) }
                            val placed = if (trayHit == null && l.page.contains(p0)) StickerBook.page(s0).lastOrNull { k -> val c = l.at(k.x, k.y); hypot(p0.x - c.x, p0.y - c.y) < l.r(k.y) * 1.05f } else null
                            down.consume()
                            if (trayHit != null) { view.drag = tray[trayHit]; view.dragKind = tray[trayHit]; view.dragAt = p0; store.playClip("tot_pick.wav", trayHit % 5, .5f) }
                            if (placed != null) { view.moving = placed.id; view.dragAt = p0 }
                            var moved = 0f; var at = p0
                            while (true) {
                                val e = awaitPointerEvent(); val ch = e.changes.firstOrNull { it.id == down.id } ?: break
                                if (!ch.pressed) break
                                moved += ch.positionChange().getDistance(); at = ch.position; ch.consume(); view.dragAt = at
                            }
                            val dragKind = view.drag; view.drag = null; val movingId = view.moving; view.moving = null
                            when {
                                dragKind != null -> if (moved < 18f) stick(dragKind, null) else if (l.page.contains(at)) stick(dragKind, at) else store.playClip("tot_pat.wav", 0, .4f)
                                movingId != null && placed != null -> when {
                                    moved < 14f -> { view.wiggle[movingId] = view.t; store.playClip(sbSound(placed.kind), rng.nextInt(-1, 2), .6f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); played(StickerBook.flip(now, movingId)) }
                                    !l.page.contains(at) -> { sparks.burst(at, Color.White, l.trayR, 7, .8f); store.playClip("bubble_pop.wav", 0, .55f); played(StickerBook.remove(now, movingId)) }
                                    else -> { val n = l.norm(at); store.playClip("tot_sticker.wav", 2, .45f); view.popAt[movingId] = view.t - .12f; played(StickerBook.move(now, movingId, n.x, n.y)) }
                                }
                                tabHit != null && moved < 24f -> {
                                    if (tabHit < StickerBook.open(s0)) { if (tabHit != s0.scene) { view.pageAt = view.t; store.playClip("tot_page.wav", tabHit % 4, .6f); keep(StickerBook.scene(s0, tabHit)) } }
                                    else { store.playClip("tot_pat.wav", 0, .45f); view.wiggle[-10 - tabHit] = view.t }
                                }
                                moved < 24f && l.page.contains(p0) -> { sparks.burst(p0, TotRainbow[rng.nextInt(TotRainbow.size)], l.trayR * .6f, 5, .6f); store.playClip("tot_star.wav", rng.nextInt(-2, 5), .35f) }
                            }
                        }
                    }
            ) {
                val l = SbLay(size, wide).also { if (lay?.size != it.size || lay?.wide != it.wide) lay = it }
                val s = now; val t = view.t
                drawSbPage(l, s, view, sprites, dark)
                drawSbTabs(l, s, view, sprites, dark)
                drawSbTray(l, s, view, sprites, dark)
                view.drag?.let { k -> val r = l.r(l.norm(view.dragAt).y.coerceIn(0f, 1f)); scale(1.12f, 1.12f, view.dragAt - Offset(0f, r * .6f)) { sbPut(sprites, k, view.dragAt - Offset(0f, r * .6f), r, false, sin(t * 6f) * 6f) } }
                if (view.hintOn && view.drag == null) { val k = (t % 2f) / 2f; val a = l.slot(0); val b = l.at(.5f, .62f); val e = calmEase(k, .15f, .75f); val p = a + (b - a) * e
                    if (e in .01f..0.99f) sbPut(sprites, StickerBook.Trays[s.scene][0], p - Offset(0f, l.trayR * .6f), l.trayR, false, 0f)
                    drawFinger(p + Offset(l.trayR * .2f, l.trayR * .3f), l.trayR * 1.2f, 1f - calmEase(k, .85f, 1f), e in .01f..0.99f) }
            }
            SparkLayer(sparks, Modifier.fillMaxSize())
            Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
            Calm3Banner(session, if (endless) "Free play  ·  Sticker book" else "Level $level  ·  Sticker book", if (view.newScene >= 0) "A new page: the ${StickerBook.SceneNames[view.newScene]}!" else "Drag stickers anywhere on the page", Icons.Rounded.AutoAwesome, below = false)
            CalmHintCard(hint, false) { hint = null; view.hintOn = false }
        }
    }
    SbGrownUps(grown, store, game, endless, state.dailyModeActive, onClose = { grown = false }, onClear = { grown = false; keep(StickerBook.clear(now)); store.playClip("tot_page.wav", 0, .6f) })
}

/** Stamps a sticker from the sprite book: drawn once per kind and size, then reused. */
private fun DrawScope.sbPut(sprites: MatchSprites, kind: Int, c: Offset, r: Float, flip: Boolean, turn: Float, alpha: Float = 1f) {
    val px = ((r * 3f) / 6f).toInt().coerceAtLeast(4) * 6
    val img = sprites.get("sb/$kind", px, px) { drawSbSticker(kind, center, size.width / 3f) }
    rotate(turn, c) { scale(if (flip) -1f else 1f, 1f, c) { putSprite(img, c, r * 3f, r * 3f, alpha) } }
}

private fun DrawScope.drawSbPage(l: SbLay, s: StickerBookState, v: SbView, sprites: MatchSprites, dark: Boolean) {
    val p = l.page; val corner = CornerRadius(min(p.width, p.height) * .05f); val t = v.t
    drawRoundRect(Color.Black.copy(alpha = .16f), p.topLeft + Offset(0f, p.height * .012f), p.size, corner)
    val clip = Path().apply { addRoundRect(RoundRect(p, corner)) }
    clipPath(clip) {
        val img = sprites.get("sbscene/${s.scene}/$dark", p.width.toInt().coerceAtLeast(8), p.height.toInt().coerceAtLeast(8)) { drawSbScene(s.scene, Rect(Offset.Zero, size), dark) }
        putSprite(img, p.center, p.width, p.height)
        // A little life on every page.
        drawSbAmbient(l, s.scene, t)
        val turnK = soft((t - v.pageAt) / .45f)
        for (k in StickerBook.page(s).sortedBy { it.y }) {
            if (k.id == v.moving) continue
            val c = l.at(k.x, k.y); val r = l.r(k.y)
            val pop = v.popAt[k.id]?.let { (t - it).let { e -> if (e in 0f..0.45f) (.3f + .7f * soft(e / .3f)) + .18f * sin((e / .45f) * PI.toFloat()) else 1f } } ?: 1f
            val wig = v.wiggle[k.id]?.let { (t - it).let { e -> if (e in 0f..0.6f) sin(e * 28f) * 10f * (1f - e / .6f) else 0f } } ?: 0f
            val hop = (t - v.danceAt - StickerBook.page(s).indexOf(k) * .13f).let { e -> if (e in 0f..0.5f) sin(e / .5f * PI.toFloat()) * r * .5f else 0f }
            val bob = sin(t * 1.6f + k.id) * r * .03f
            val cc = c - Offset(0f, hop + bob)
            scale(pop * turnK, pop * turnK, c) { sbPut(sprites, k.kind, cc, r, k.flip, wig + sin(t * 1.1f + k.id * 2f) * 2.5f) }
        }
        v.moving?.let { id -> StickerBook.page(s).firstOrNull { it.id == id }?.let { k -> val r = l.r(l.norm(v.dragAt).y.coerceIn(0f, 1f)) * 1.1f; sbPut(sprites, k.kind, v.dragAt - Offset(0f, r * .5f), r, k.flip, sin(t * 6f) * 5f) } }
        if (StickerBook.page(s).isEmpty()) { // an empty page invites the first sticker with a soft dotted ring
            val c = l.at(.5f, .62f); val r = l.r(.62f) * (1.1f + .06f * sin(t * 3f))
            drawCircle(Color.White.copy(alpha = .7f), r, c, style = Stroke(r * .07f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(r * .22f, r * .16f), t * r)))
        }
    }
    drawRoundRect(Color.White.copy(alpha = .8f), p.topLeft, p.size, corner, style = Stroke(min(p.width, p.height) * .012f))
}

/** Clouds that drift, bubbles that rise, stars that twinkle, snow that falls. */
private fun DrawScope.drawSbAmbient(l: SbLay, scene: Int, t: Float) {
    val p = l.page; val m = min(p.width, p.height)
    when (scene) {
        1 -> for (k in 0 until 10) { val y = p.bottom - ((t * .08f + scatter(k, 3)) % 1f) * p.height; val x = p.left + p.width * scatter(k, 5) + sin(t * 2f + k) * m * .01f; drawCircle(Color.White.copy(alpha = .5f), m * (.008f + .01f * scatter(k, 7)), Offset(x, y), style = Stroke(m * .003f)) }
        2 -> for (k in 0 until 14) { val tw = .5f + .5f * sin(t * 3f + k * 1.7f); drawCircle(Color.White.copy(alpha = tw), m * .006f * tw, Offset(p.left + p.width * scatter(k, 51), p.top + p.height * .6f * scatter(k, 53))) }
        5 -> for (k in 0 until 26) { val y = p.top + ((t * .05f + scatter(k, 61)) % 1f) * p.height; drawCircle(Color.White.copy(alpha = .85f), m * (.004f + .004f * scatter(k, 63)), Offset(p.left + p.width * scatter(k, 65) + sin(t + k) * m * .015f, y)) }
        else -> for (k in 0 until 2) { val x = p.left + ((t * .02f + k * .5f) % 1.3f - .15f) * p.width; drawPuffCloud(Offset(x, p.top + p.height * (.1f + .08f * k)), m * .05f, Color.White.copy(alpha = .85f)) }
    }
}

private fun DrawScope.drawSbTabs(l: SbLay, s: StickerBookState, v: SbView, sprites: MatchSprites, dark: Boolean) {
    val open = StickerBook.open(s); val prog = StickerBook.progress(s)
    for (i in 0 until StickerBook.SCENES) {
        val r0 = l.tab(i); val on = i == s.scene; val locked = i >= open
        val wig = v.wiggle[-10 - i]?.let { (v.t - it).let { e -> if (e in 0f..0.5f) sin(e * 30f) * 6f * (1f - e / .5f) else 0f } } ?: 0f
        val r = if (on) Rect(r0.left, r0.top - r0.height * .06f, r0.right, r0.bottom - r0.height * .06f) else r0
        val corner = CornerRadius(min(r.width, r.height) * .2f)
        rotate(wig, r.center) {
            drawRoundRect(Color.Black.copy(alpha = .15f), r.topLeft + Offset(0f, r.height * .06f), r.size, corner)
            clipPath(Path().apply { addRoundRect(RoundRect(r, corner)) }) {
                val img = sprites.get("sbthumb/$i/$dark", r.width.toInt().coerceAtLeast(8), r.height.toInt().coerceAtLeast(8)) { drawSbScene(i, Rect(Offset.Zero, size), dark) }
                putSprite(img, r.center, r.width, r.height, if (locked) .35f else 1f)
                if (locked) drawRect(Color(0xFFE8E0EE).copy(alpha = .55f), r.topLeft, r.size)
            }
            drawRoundRect(if (on) Color(0xFF9B6CF0) else Color.White, r.topLeft, r.size, corner, style = Stroke(min(r.width, r.height) * (if (on) .08f else .04f)))
            if (locked) { val c = r.center; val lr = min(r.width, r.height) * .16f
                if (i == open) { drawCircle(Color.White, lr * 1.6f, c); drawArc(Color(0xFFFF9A3D), -90f, 360f * prog, false, c - Offset(lr * 1.4f, lr * 1.4f), Size(lr * 2.8f, lr * 2.8f), style = Stroke(lr * .35f, cap = StrokeCap.Round)) }
                drawArc(Color(0xFF7A6A86), 180f, 180f, false, Offset(c.x - lr * .55f, c.y - lr * 1.05f), Size(lr * 1.1f, lr * 1.1f), style = Stroke(lr * .28f))
                drawRoundRect(Color(0xFF8A6AB0), Offset(c.x - lr * .8f, c.y - lr * .5f), Size(lr * 1.6f, lr * 1.25f), CornerRadius(lr * .3f)) }
            if (i == v.newScene && v.t < 8f) { val k = .6f + .4f * sin(v.t * 6f); drawCircle(Color(0xFFFFC93C), min(r.width, r.height) * .1f * k, Offset(r.right - r.width * .1f, r.top + r.width * .1f)) }
        }
    }
}

private fun DrawScope.drawSbTray(l: SbLay, s: StickerBookState, v: SbView, sprites: MatchSprites, dark: Boolean) {
    val tr = l.tray
    drawRoundRect(if (dark) Color(0xFF3A3458) else Color(0xFFFFF7EC), Offset(tr.left + tr.width * .02f, tr.top), Size(tr.width * .96f, tr.height * .98f), CornerRadius(min(tr.width, tr.height) * .12f))
    for ((i, k) in StickerBook.Trays[s.scene].withIndex()) {
        val c = l.slot(i); val bob = sin(v.t * 2f + i * .9f) * l.trayR * .04f
        val lifted = v.drag == k
        sbPut(sprites, k, c + Offset(0f, bob), l.trayR * .82f, false, (i % 3 - 1) * 4f, if (lifted) .35f else 1f)
    }
}

// ==================== GROWN-UPS ====================

@Composable
private fun SbGrownUps(open: Boolean, store: TopGamesStore, game: VaultGame, endless: Boolean, daily: Boolean, onClose: () -> Unit, onClear: () -> Unit) {
    if (!open) return
    Box(Modifier.fillMaxSize().background(Color(0xFF140A1E).copy(alpha = .55f)).pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } }, contentAlignment = Alignment.Center) {
        Surface(Modifier.safeDrawingPadding().padding(18.dp).widthIn(max = 460.dp).fillMaxWidth(), shape = RoundedCornerShape(30.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 12.dp, border = BorderStroke(1.dp, Look.Edge)) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("For grown-ups", fontSize = 22.sp, lineHeight = 26.sp, fontWeight = FontWeight.Black)
                        Text("Every page is kept exactly as it was left. Playing opens the next page.", color = Look.InkSoft, fontSize = 14.sp, lineHeight = 18.sp)
                    }
                    Surface(onClick = onClose, modifier = Modifier.size(44.dp).semantics { contentDescription = "Close" }, shape = CircleShape, color = Look.CreamDeep) { Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Close, null, Modifier.size(22.dp), tint = Look.Accent) } }
                }
                if (!daily) {
                    Text("Play", color = Look.InkSoft, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    B5ModePills(listOf("Pages open by playing", "Every page open"), if (endless) 1 else 0) { i -> if ((i == 1) != endless) { store.playTap(); store.setEndless(game.id, i == 1); onClose() } }
                }
                LookButton("Take every sticker off this page", Modifier.fillMaxWidth(), quiet = true) { onClear() }
            }
        }
    }
}

// ==================== GUIDE AND COVER ====================

private fun DrawScope.sbDemo(s: StickerBookState, t: Float, v: SbView = SbView()) {
    val l = SbLay(size, false); val sprites = MatchSprites(); v.t = t
    drawSbPage(l, s, v, sprites, false); drawSbTabs(l, s, v, sprites, false); drawSbTray(l, s, v, sprites, false)
}

private val SbGuideFarm = StickerBookState(level = 3, scene = 0, nextId = 9, pages = listOf(com.topgames.core.games.StickerPage(0, listOf(PlacedSticker(1, 2, .25f, .7f), PlacedSticker(2, 34, .78f, .48f, true), PlacedSticker(3, 18, .15f, .12f), PlacedSticker(4, 15, .55f, .82f)))))

internal val StickerBookGuide = arcadeGuide(
    GuidePage("Drag a sticker", "Pick a sticker from the tray and put it anywhere on the page. Or just tap it!", 3.2f) { t, _ ->
        val l = SbLay(size, false); val e = calmEase((t % 3.2f) / 3.2f, .15f, .7f)
        val s = if (t > 2.3f) StickerBook.place(SbGuideFarm, 3, .45f, .62f) else SbGuideFarm
        sbDemo(s, t); val a = l.slot(1); val b = l.at(.45f, .62f); val p = a + (b - a) * e
        if (t <= 2.3f) { val sprites = MatchSprites(); sbPut(sprites, 3, p - Offset(0f, l.trayR * .6f), l.r(.6f), false, 0f) }
        drawFinger(p + Offset(l.trayR * .2f, l.trayR * .3f), l.trayR * 1.2f, 1f - soft(t, 2.6f, 3f), t < 2.3f)
    },
    GuidePage("Tap to turn round", "Tap a sticker on the page and it turns round and says hello. Drag it to move it.", 3f) { t, _ ->
        val l = SbLay(size, false); val s = if ((t % 1.5f) > .5f) StickerBook.flip(SbGuideFarm, 1) else SbGuideFarm
        sbDemo(s, t); drawFinger(l.at(.25f, .7f) + Offset(l.trayR * .2f, l.trayR * .3f), l.trayR * 1.2f, 1f, (t % 1.5f) < .45f)
    },
    GuidePage("Take it off", "Drag a sticker back to the tray to take it off the page.", 3f) { t, _ ->
        val l = SbLay(size, false); val e = calmEase(t / 3f, .1f, .7f); val v = SbView()
        val s = if (t > 2.2f) StickerBook.remove(SbGuideFarm, 4) else SbGuideFarm
        if (t <= 2.2f) { v.moving = 4; v.dragAt = l.at(.55f, .82f) + (l.slot(8) - l.at(.55f, .82f)) * e }
        sbDemo(s, t, v); if (t <= 2.2f) drawFinger(v.dragAt + Offset(l.trayR * .2f, l.trayR * .3f), l.trayR * 1.2f, 1f, true)
    },
    GuidePage("New pages", "Playing opens new pages: the sea, space, the city, the jungle and the snow.", 3f) { t, _ ->
        val i = (t / .75f).toInt().coerceIn(0, 3)
        val s = StickerBookState(level = 6, scene = i + 1, nextId = 9, pages = listOf(com.topgames.core.games.StickerPage(i + 1, StickerBook.Trays[i + 1].take(4).mapIndexed { n, k -> PlacedSticker(n + 1, k, .2f + .2f * n, .45f + .12f * (n % 2)) })))
        sbDemo(s, t)
    }
)

internal val StickerBookCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    val w = size.width; val h = size.height; val m = min(w, h)
    val page = Rect(w * .05f, h * .07f, w * .95f, h * .93f)
    drawRect(Color(0xFFFFF2E4), Offset.Zero, size)
    clipPath(Path().apply { addRoundRect(RoundRect(page, CornerRadius(m * .06f))) }) { drawSbScene(1, page, false) }
    drawRoundRect(Color.White, page.topLeft, page.size, CornerRadius(m * .06f), style = Stroke(m * .025f))
    for ((k, x, y) in listOf(Triple(24, .3f, .6f), Triple(20, .62f, .35f), Triple(13, .82f, .62f), Triple(23, .5f, .78f), Triple(21, .15f, .28f))) drawSbSticker(k, Offset(page.left + page.width * x, page.top + page.height * y), m * .15f)
}
