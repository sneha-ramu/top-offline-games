package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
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
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.CleaningServices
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
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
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
import com.topgames.core.games.DollHouse
import com.topgames.core.games.DollHouseState
import com.topgames.core.games.DollThing
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

// Dolls House: a house to play in, ages 2 and up. Pick up the family, their pets and toys and put them anywhere; tap
// the house and things happen. Nothing to win or lose: playing opens new rooms, and the house stays exactly as it was left.

private const val DollTabs = 1.9f    // the room buttons under the room, in room units
private const val DollTall = DollHouse.H + DollTabs
private const val DollRoof = 3.8f

/** Room units to the canvas: the room on top, its six buttons below. */
/** [roof] world units of roof above the room: on a tall phone the house gets its gabled roof and chimney. */
private class DollLay(w: Float, h: Float, val roof: Float = 0f) {
    val u = min(w / DollHouse.W, h / (DollTall + roof))
    val o = Offset((w - DollHouse.W * u) / 2, (h - (DollTall + roof) * u) / 2 + roof * u)
    val pen = DollPen(o, u)
    fun room(p: Offset) = Offset((p.x - o.x) / u, (p.y - o.y) / u)
    fun tab(p: Offset): Int { val r = room(p); return if (r.y > DollHouse.H + .05f && r.x in 0f..DollHouse.W) (r.x / (DollHouse.W / DollHouse.ROOMS)).toInt().coerceIn(0, DollHouse.ROOMS - 1) else -1 }
}

private class DollFloat(val x: Float, val y: Float, val kind: Int, val color: Color, val born: Float, val life: Float = 1.6f, val drift: Float = 0f)
private class DollFall(val from: Offset, val born: Float)

/** Everything that moves on screen but is not the house itself. */
private class DollView {
    var t by mutableFloatStateOf(0f)
    val busy = HashMap<String, Float>()
    val floats = ArrayList<DollFloat>()
    val falls = HashMap<Int, DollFall>()
    var held by mutableIntStateOf(-1)
    var hand = Offset.Zero          // the finger, in room units
    var grab = Offset.Zero          // from the finger to the held thing's feet
    var lean = 0f
    var hoverTab = -1
    var newTab = -1; var newAt = -9f
    var lastZ = 0f
    fun start(key: String) { busy[key] = t }
    fun since(key: String) = busy[key]?.let { t - it } ?: -1f
}

private fun dollLength(key: String) = when {
    key.startsWith("thing:") -> 1.3f; key.startsWith("slide:") -> 1.15f
    else -> when (key) { "tap", "bathtap" -> 2.6f; "sinktap" -> 2.2f; "pot" -> 3.2f; "fridge" -> 2.4f; "clock" -> 1.6f; "mobile" -> 3.2f; "mirror" -> 1.3f; "flowers" -> 1.6f; "sprinkler" -> 3.2f; "horse" -> 2.2f; "record" -> 4.2f; "telescope" -> 1.8f; "tree" -> 1.6f; else -> 1.5f }
}

@Composable
internal fun DollHouseGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { DollHouseBoard(game, state, store, endless) }
}

@Composable
private fun DollHouseBoard(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val kept = rememberKeepsake(store, game.id, session)
    val first = remember(session) { kept.read()?.let { decodeSavedGame(it, DollHouseState.serializer()) }?.takeIf { it.isUsable } }
    var house by remember(session) {
        val start = DollHouse.atLevel((first ?: DollHouse.new(level, endless)).copy(endless = endless), level)
        // A room that has just opened is the one to show.
        val opened = if (level < DollHouse.ROOMS) DollHouse.open(start) - 1
            else start.things.firstOrNull { it.id == start.nextId - minOf(start.gifts, DollHouse.ROOMS * 2) +
                (start.gifts - 1) % (DollHouse.ROOMS * 2) }?.room ?: start.room
        mutableStateOf(if (first != null && first.level < level && !endless) start.copy(room = opened) else start.copy(room = start.room.coerceAtMost(DollHouse.open(start) - 1)))
    }
    fun keep(s: DollHouseState) { house = s; kept.put(GameSaveJson.encodeToString(DollHouseState.serializer(), s)) }
    var finished by remember(session) { mutableStateOf(false) }
    var grown by remember(session) { mutableStateOf(false) }
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current
    val sparks = remember(session) { Sparks() }; val sprites = remember { MatchSprites() }; val rng = remember(session) { Random(7) }
    val view = remember(session) { DollView() }; val dark = Look.dark
    val enter = remember(session) { Animatable(0f) }
    var cheer by remember(session) { mutableStateOf<String?>(null) }
    var lay by remember { mutableStateOf<DollLay?>(null) }
    LaunchedEffect(session) {
        if (first != null && first.level < level && !endless) { view.newTab = house.room; view.newAt = 0f }
        store.playClip("tot_page.wav", 0, .6f); enter.animateTo(1f, tween(700, easing = FastOutSlowInEasing))
    }
    LaunchedEffect(session) {
        var last = 0L
        while (true) { withFrameNanos { n -> val dt = if (last == 0L) 0f else ((n - last) / 1e9f).coerceAtMost(.1f); last = n; view.t += dt
            view.floats.removeAll { view.t - it.born > it.life }; view.falls.entries.removeAll { view.t - it.value.born > .5f }
            view.busy.entries.removeAll { view.t - it.value > dollLength(it.key) + .1f }
            // Sleepers breathe out little letters z.
            if (view.t - view.lastZ > 1.4f) { view.lastZ = view.t; house.things.filter { it.room == house.room && it.pose == DollHouse.LIE }.forEach { g -> view.floats += DollFloat(g.x - .1f, g.y - 1.0f, 4, Color(0xFF8A7AB8), view.t, 2.2f, .3f) } }
        } }
    }
    fun shout(s: String) { scope.launch { cheer = s; delay(1600); if (cheer == s) cheer = null } }

    // ---------- What a touch does ----------
    fun played(at: Offset?) {
        keep(DollHouse.touch(house))
        if (endless && house.play % 25 == 0) store.updateVaultBestScore(game, house.play)
        if (!finished && DollHouse.levelDone(house)) {
            finished = true; val newRoom = DollHouse.open(house.copy(level = level + 1)) - 1; val more = level + 1 <= DollHouse.ROOMS - 1
            store.playClip("tot_tada.wav", 0, .8f); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            view.newTab = if (more) newRoom else -1; view.newAt = view.t
            lay?.let { l -> for (k in 0 until 7) sparks.totConfetti(l.pen.at(1.5f + k * 1.5f, 2f + (k % 2) * 2.5f), l.u * .5f, 2) }
            shout(if (more) "A new room!" else "A present!")
            val title = if (more) "${DollHouse.RoomNames[newRoom]} is open!" else "A present for the house!"
            scope.launch { delay(2300); store.recordVaultWin(game, house.play, title, 3) }
        }
    }
    fun float(x: Float, y: Float, kind: Int, n: Int, color: (Int) -> Color, life: Float = 1.6f) { repeat(n) { k -> view.floats += DollFloat(x + (k - (n - 1) / 2f) * .35f, y, kind, color(k), view.t + k * .12f, life, rng.nextFloat() - .5f) } }

    fun tapThing(g: DollThing) {
        view.start("thing:${g.id}"); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        val top = g.y - DollHouse.height(g.kind) * (if (g.pose == DollHouse.LIE) .3f else 1f)
        when (g.kind) {
            DollHouse.CAT -> { store.playClip(if (rng.nextInt(3) == 0) "tot_voice_0.wav" else "doll_purr.wav", 0, .7f); float(g.x, top, 0, 3, { Color(0xFFFF6F91) }) }
            DollHouse.PUPPY -> { store.playClip("tot_voice_1.wav", rng.nextInt(-1, 3), .6f); float(g.x, top, 0, 2, { Color(0xFFFF6F91) }) }
            DollHouse.BALL -> store.playClip("tot_boing.wav", rng.nextInt(-2, 3), .7f)
            DollHouse.TEDDY, DollHouse.DUCKY -> store.playClip("pet_squeak.wav", if (g.kind == DollHouse.DUCKY) 4 else 0, .6f)
            DollHouse.DRUM -> { store.playClip("doll_drum.wav", 0, .75f); float(g.x, top, 1, 1, { TotRainbow[rng.nextInt(TotRainbow.size)] }) }
            DollHouse.GUITAR -> { store.playClip("doll_strum.wav", rng.nextInt(-2, 3), .65f); float(g.x, top, 1, 2, { TotRainbow[(it * 3) % TotRainbow.size] }) }
            DollHouse.ROBOT -> store.playClip("doll_beep.wav", 0, .55f)
            DollHouse.TRAIN, DollHouse.SHIP -> store.playClip("doll_toot.wav", if (g.kind == DollHouse.SHIP) -4 else 0, .6f)
            DollHouse.CAKE -> { store.playClip("tot_yay.wav", 2, .5f); float(g.x, top, 3, 3, { TotRainbow[(it * 2) % TotRainbow.size] }) }
            DollHouse.BOOK -> store.playClip("tot_flip.wav", 0, .6f)
            DollHouse.KITE -> store.playClip("hotel_sweep.wav", 4, .5f)
            DollHouse.TEAPOT -> { store.playClip("hotel_cup.wav", 0, .6f); float(g.x + .3f, top, 2, 2, { Color.White }) }
            else -> if (DollHouse.isPerson(g.kind)) { if (g.pose == DollHouse.LIE) store.playClip("pet_snore.wav", 0, .5f) else { store.playClip("doll_giggle_${(g.kind + rng.nextInt(2)) % 3}.wav", if (g.kind == DollHouse.BABY) 3 else if (g.kind >= DollHouse.MUM) -3 else 0, .6f); float(g.x, top - .2f, 0, 1, { Color(0xFFFF8FA3) }) } }
                   else store.playClip("tot_plonk_${rng.nextInt(1, 4)}.wav", rng.nextInt(-2, 3), .6f)
        }
        played(null)
    }

    fun tapHouse(p: Offset): Boolean {
        val r = house.room; fun inR(x0: Float, y0: Float, x1: Float, y1: Float) = p.x in x0..x1 && p.y in y0..y1
        fun busyOne(k: String, clip: String, step: Int = 0, gain: Float = .6f) { if (view.since(k) !in 0f..(dollLength(k) * .5f)) { view.start(k); store.playClip(clip, step, gain) } }
        // The roof: the chimney puffs, the little bird on the ridge sings.
        if (p.y < -.3f) { if (p.x > 7.6f) busyOne("chimney", "doll_toot.wav") else busyOne("bird", "tot_tone_${rng.nextInt(5, 9)}.wav", 0, .5f); return true }
        fun flip(k: String, clip: String) { keep(DollHouse.toggle(house, "$r/$k")); store.playClip(clip, 0, .6f) }
        when (r) {
            0 -> when {
                inR(1.0f, 4.6f, 2.2f, 5.9f) -> busyOne("tap", "doll_water.wav")
                inR(2.2f, 4.9f, 3.5f, 5.95f) -> { busyOne("pot", "doll_bubble.wav"); float(2.8f, 4.9f, 2, 3, { Color.White }) }
                inR(9.5f, 2.3f, 11.6f, 8.45f) -> busyOne("fridge", "doll_fridge.wav", 0, .55f)
                inR(3.7f, .9f, 5.1f, 3.0f) -> busyOne("clock", "doll_cuckoo.wav")
                inR(4.9f, .5f, 8.5f, 3.4f) -> flip("curtain", "doll_swish.wav")
                else -> return false
            }
            1 -> when {
                inR(6.8f, 4.3f, 8.3f, 6.5f) -> { flip("lamp", "doll_click.wav") }
                inR(8.6f, .6f, 11.6f, 3.6f) -> flip("curtain", "doll_swish.wav")
                inR(2.7f, .3f, 5.3f, 2.7f) -> { busyOne("mobile", "doll_music.wav", 0, .5f); float(4f, 2.2f, 1, 3, { TotRainbow[(it * 2 + 1) % TotRainbow.size] }, 2.2f) }
                else -> return false
            }
            2 -> when {
                inR(1.3f, 5.2f, 2.6f, 6.4f) -> { busyOne("bathtap", "doll_water.wav"); if ("2/bubbles" !in house.on) keep(DollHouse.toggle(house, "2/bubbles")) }
                inR(1.8f, 6.5f, 6.5f, 8.9f) -> { if ("2/bubbles" in house.on) { store.playClip("doll_bloop.wav", rng.nextInt(-3, 4), .6f); float(p.x, 6.6f, 2, 4, { Color.White }, 2.4f) } else { busyOne("bathtap", "doll_water.wav"); keep(DollHouse.toggle(house, "2/bubbles")) } }
                inR(8.6f, 4.8f, 9.7f, 5.8f) -> busyOne("sinktap", "doll_water.wav", 2)
                inR(8.2f, 1.5f, 10.4f, 4.7f) -> { busyOne("mirror", "tot_star.wav", 0, .6f) }
                else -> return false
            }
            3 -> when {
                inR(.2f, 6.6f, 2.2f, 8.9f) -> { busyOne("flowers", "doll_bloom.wav"); float(1.2f, 6.8f, 3, 3, { TotRainbow[(it * 2) % TotRainbow.size] }) }
                inR(5.6f, 8.9f, 6.8f, 10f) -> busyOne("sprinkler", "doll_water.wav", -2)
                inR(7.6f, 0f, 12f, 3.2f) -> { busyOne("tree", "doll_rustle.wav"); float(p.x, p.y, 5, 3, { listOf(Color(0xFF6CCB5F), Color(0xFF8ED46A), Color(0xFFE8434F))[it] }, 2.2f) }
                inR(0f, 0f, 7.6f, 5f) -> { store.playClip("tot_tone_${rng.nextInt(1, 9)}.wav", 0, .4f); float(p.x, p.y, if (dark) 3 else 6, 1, { if (dark) Color(0xFFFFF3B8) else Color(0xFF5BA8E0) }, 2f) }
                else -> return false
            }
            4 -> when {
                inR(7.0f, 6.3f, 9.8f, 9.3f) -> busyOne("horse", "doll_creak.wav")
                inR(2.0f, 0f, 3.2f, 1.4f) -> { flip("stars", "doll_click.wav"); store.playClip("tot_star.wav", 0, .4f) }
                inR(4.4f, .8f, 7.1f, 3.2f) -> { store.playClip("tot_tone_${rng.nextInt(1, 9)}.wav", 0, .4f); float(p.x, p.y, 6, 1, { Color(0xFF5BA8E0) }, 2f) }
                else -> return false
            }
            else -> when {
                inR(.55f, 5.85f, 4.15f, 6.5f) -> { val k = ((p.x - .6f) / .35f).toInt().coerceIn(0, 9); store.playClip("tot_key_${listOf(60, 62, 64, 65, 67, 69, 71, 72, 74, 76)[k]}.wav", 0, .7f); view.floats += DollFloat(.78f + k * .35f, 5.6f, 1, TotRainbow[k % TotRainbow.size], view.t, 1.5f, rng.nextFloat() - .5f) }
                inR(5.8f, 4.6f, 8.1f, 5.65f) -> busyOne("record", "doll_music.wav", -5, .55f)
                inR(9.2f, 5.3f, 11.5f, 9.2f) -> busyOne("telescope", "tot_star.wav", 3)
                inR(0f, 0f, 9.0f, 2.2f) -> flip("lights", "doll_click.wav")
                else -> return false
            }
        }
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); played(p); return true
    }

    fun goRoom(i: Int) {
        if (i == house.room) return
        if (i >= DollHouse.open(house)) { store.playClip("tot_unflip.wav", 0, .5f); shout("Keep playing!"); return }
        store.playClip("tot_page.wav", 0, .55f); keep(house.copy(room = i)); scope.launch { enter.snapTo(.4f); enter.animateTo(1f, tween(420, easing = FastOutSlowInEasing)) }
        if (view.newTab == i) view.newTab = -1
    }

    fun thingAt(p: Offset): DollThing? = house.things.filter { it.room == house.room }.sortedWith(compareBy({ it.y }, { it.id })).lastOrNull { g ->
        val h = DollHouse.height(g.kind); val w = maxOf(DollHouse.width(g.kind), 1.3f) * .5f
        if (g.pose == DollHouse.LIE) p.x in (g.x - .6f)..(g.x + h * .85f) && p.y in (g.y - 1.0f)..(g.y + .3f)
        else { val sitDrop = if (g.pose != DollHouse.STAND && DollHouse.isPerson(g.kind)) h * .3f else 0f; p.x in (g.x - w)..(g.x + w) && p.y in (g.y - h - .25f + sitDrop)..(g.y + .3f) }
    }

    val current by rememberUpdatedState(house)
    GameTable(
        ratio = { wide -> if (wide) DollHouse.W / DollTall else DollHouse.W / (DollTall + DollRoof) },
        top = { m, _ ->
            val s = house; val open = DollHouse.open(s)
            if (endless) GoalCard(m, "Free play  ·  ${DollHouse.RoomNames[s.room]}", "Every room is open", null, "${s.play}", "touches", badgeIcon = null)
            else if (open < DollHouse.ROOMS) GoalCard(m, "Level $level  ·  play to open", "The ${DollHouse.RoomNames[open]}", DollHouse.progress(s), badgeIcon = Icons.Rounded.Home)
            else GoalCard(m, "Level $level  ·  ${DollHouse.RoomNames[s.room]}", "Play for a present", DollHouse.progress(s), badgeIcon = Icons.Rounded.Home)
        },
        tools = { m, wide ->
            ToolGrid(m, wide,
                { ToolTile(it, Icons.Rounded.CleaningServices, "Tidy up") { store.playClip("hotel_sweep.wav", 0, .6f); keep(DollHouse.tidy(house, house.room)); lay?.let { l -> sparks.totConfetti(l.pen.at(6f, 6f), l.u * .5f, 2) } } },
                { TotLockTile(it) { grown = true } })
        }
    ) { wide ->
        Box(Modifier.fillMaxSize()) {
            Canvas(
                Modifier.fillMaxSize().semantics { contentDescription = "A dolls house. The ${DollHouse.RoomNames[house.room]} is open, with ${house.things.count { it.room == house.room }} people, pets and toys to move. Drag them anywhere, tap things in the room, and tap the buttons below to change room." }
                    .pointerInput(session) {
                        awaitEachGesture {
                            val down = awaitFirstDown(); if (finished) return@awaitEachGesture
                            val l = lay ?: return@awaitEachGesture
                            val start = l.room(down.position); var moved = 0f
                            val tab = l.tab(down.position)
                            val got = if (tab < 0 && start.y < DollHouse.H) thingAt(start) else null
                            if (got != null && !finished) {
                                view.held = got.id; view.hand = start; view.grab = Offset(got.x - start.x, got.y - start.y).let { if (got.pose == DollHouse.LIE) Offset(0f, .6f) else Offset(it.x * .5f, it.y.coerceIn(.2f, 1.6f)) }
                                view.lean = 0f; store.playClip(if (DollHouse.alive(got.kind)) "tot_lift.wav" else "tot_pick.wav", rng.nextInt(-1, 2), .55f)
                                if (got.pose != DollHouse.STAND) keep(house.copy(things = house.things.map { if (it.id == got.id) it.copy(seat = -1, pose = DollHouse.STAND) else it }))
                            }
                            while (true) {
                                val e = awaitPointerEvent(); val ch = e.changes.firstOrNull { it.id == down.id } ?: break
                                val d = ch.position - ch.previousPosition; moved += hypot(d.x, d.y)
                                if (view.held >= 0) { val p = l.room(ch.position); view.lean = (view.lean + d.x / l.u * 6f).coerceIn(-14f, 14f); view.hand = Offset(p.x.coerceIn(.3f, DollHouse.W - .3f), p.y.coerceIn(.5f, DollTall - .2f)); view.hoverTab = l.tab(ch.position); ch.consume() }
                                if (!ch.pressed) break
                            }
                            val id = view.held
                            if (id >= 0) {
                                val g = current.things.first { it.id == id }
                                val tabUp = view.hoverTab; view.hoverTab = -1; view.held = -1
                                if (moved < 12.dp.toPx()) { tapThing(g) }
                                else if (tabUp >= 0 && tabUp != current.room) {
                                    if (tabUp < DollHouse.open(current)) { keep(DollHouse.carry(current, id, tabUp)); store.playClip("tot_page.wav", 2, .55f); shout("Off to the ${DollHouse.RoomNames[tabUp]}!"); played(null) }
                                    else { store.playClip("tot_unflip.wav", 0, .5f); view.falls[id] = DollFall(view.hand + view.grab, view.t) }
                                } else {
                                    val feet = view.hand + view.grab
                                    val before = current.things.first { it.id == id }
                                    val next = DollHouse.drop(current, id, feet.x, feet.y.coerceAtMost(DollHouse.FLOOR + .6f))
                                    val landed = next.things.first { it.id == id }
                                    keep(next); view.falls[id] = DollFall(feet, view.t)
                                    when (landed.pose) {
                                        DollHouse.LIE -> store.playClip("pet_snore.wav", 0, .5f)
                                        DollHouse.BATH -> { store.playClip("hotel_splash.wav", 0, .6f); view.floats += DollFloat(landed.x, landed.y - .6f, 2, Color.White, view.t, 1.8f) }
                                        DollHouse.SLIDE -> { view.start("slide:$id"); store.playClip("doll_whee.wav", 0, .6f)
                                            scope.launch { delay(1150); if (current.things.any { it.id == id && it.pose == DollHouse.SLIDE }) { keep(DollHouse.drop(current, id, 7.6f, DollHouse.FLOOR + .2f)); store.playClip("tot_plonk_2.wav", 0, .55f) } } }
                                        DollHouse.SWING -> store.playClip("doll_whee.wav", 3, .5f)
                                        DollHouse.SIT -> store.playClip("tot_snap_${rng.nextInt(1, 4)}.wav", 0, .5f)
                                        else -> store.playClip("tot_plonk_${rng.nextInt(1, 4)}.wav", rng.nextInt(-2, 3), .55f)
                                    }
                                    if (landed.pose != before.pose || abs(landed.x - before.x) + abs(landed.y - before.y) > .5f) played(null)
                                }
                            } else if (moved < 14.dp.toPx()) {
                                if (tab >= 0) goRoom(tab) else if (!finished && start.y < DollHouse.H) tapHouse(start)
                            }
                        }
                    }
            ) {
                val l = DollLay(size.width, size.height, if (wide) 0f else DollRoof).also { if (lay?.u != it.u || lay?.o != it.o) lay = it }
                drawDollHouse(l, house, view, dark, sprites, enter.value)
            }
            SparkLayer(sparks, Modifier.fillMaxSize())
            Cheer(cheer)
        }
    }
    DollGrownUps(grown, store, game, endless, state.dailyModeActive, onClose = { grown = false },
        onTidyAll = { grown = false; keep(DollHouse.atLevel(DollHouse.new(1, endless), house.level).copy(room = house.room, play = house.play, playAtLevel = house.playAtLevel, on = house.on)); store.playClip("hotel_sweep.wav", 0, .6f) })
}

// ==================== DRAWING ====================

/** The gabled roof over the open room: rows of rounded tiles, a chimney that puffs when tapped, a round window, a bird on the ridge. */
private fun DrawScope.drawDollRoof(p: DollPen, roof: Float, t: Float, dark: Boolean, puff: Float, sing: Float) {
    val u = p.u; val k = if (dark) .35f else 0f
    val eave = -.15f; val peak = -roof + .35f; val l0 = p.at(-.45f, eave); val r0 = p.at(DollHouse.W + .45f, eave); val top = p.at(DollHouse.W / 2, peak)
    // The chimney behind the right slope.
    val ch = p.at(9.1f, peak + 1.05f)
    drawRect(Brush.horizontalGradient(listOf(Color(0xFFE38B6A), Color(0xFFB85A40)).map { it.dim(k) }, ch.x, ch.x + u * 1.1f), Offset(ch.x, ch.y - u * 1.1f), Size(u * 1.1f, u * 1.6f))
    for (row in 0..2) for (b in 0..1) drawRect(Color(0xFF9A4632).copy(alpha = .35f), Offset(ch.x + u * (b * .55f + (row % 2) * .27f), ch.y - u * (1.1f - row * .4f)), Size(u * .5f, u * .04f))
    drawRoundRect(Color(0xFF8A3E2C).dim(k), Offset(ch.x - u * .12f, ch.y - u * 1.28f), Size(u * 1.34f, u * .3f), CornerRadius(u * .08f))
    // Smoke: always a lazy curl, a big puff of little clouds when tapped.
    val busy = if (puff in 0f..1.5f) puff / 1.5f else -1f
    for (i in 0 until 5) { val f = ((t * .25f + i / 5f) % 1f); val c = Offset(ch.x + u * .55f + sin(f * 6f + i) * u * .25f + f * u * .6f, ch.y - u * 1.4f - f * u * 2.2f); drawCircle(Color.White.copy(alpha = (if (dark) .18f else .5f) * (1f - f)), u * (.18f + .3f * f), c) }
    if (busy >= 0f) for (i in 0 until 6) { val f = soft(busy, i * .08f, .6f + i * .08f); if (f <= 0f || f >= 1f) continue; val c = Offset(ch.x + u * .55f + (i - 2.5f) * u * .25f * f, ch.y - u * 1.4f - f * u * 2.4f); drawPuffCloud(c, u * (.22f + .25f * f), Color.White.copy(alpha = .85f * (1f - f))) }
    // The roof itself, with an overhang shadow.
    val tri = Path().apply { moveTo(l0.x, l0.y); lineTo(top.x, top.y); lineTo(r0.x, r0.y); close() }
    drawPath(tri, Brush.verticalGradient(listOf(Color(0xFFE8705E), Color(0xFFC24A44)).map { it.dim(k) }, top.y, l0.y))
    clipPath(tri) {
        val rows = 7; for (row in 0 until rows) { val y = peak + (eave - peak) * (row + 1) / rows; val yy = p.at(0f, y).y; val step = .9f; var x = -.5f + (row % 2) * step / 2
            while (x < DollHouse.W + .5f) { val c = Offset(p.at(x, 0f).x, yy); drawArc(Color(0xFF9E3434).copy(alpha = .5f).dim(k), 0f, 180f, false, Offset(c.x - u * step / 2, c.y - u * .32f), Size(u * step, u * .6f), style = Stroke(u * .06f)); drawArc(Color.White.copy(alpha = .12f), 200f, 60f, false, Offset(c.x - u * step / 2 + u * .06f, c.y - u * .3f), Size(u * step * .8f, u * .5f), style = Stroke(u * .05f)); x += step } }
    }
    drawLine(Color(0xFFF7E2C4).dim(k), l0, top, u * .26f, StrokeCap.Round); drawLine(Color(0xFFF7E2C4).dim(k), top, r0, u * .26f, StrokeCap.Round)
    drawLine(Color(0xFF8A5634).copy(alpha = .4f), l0 + Offset(0f, u * .15f), top + Offset(0f, u * .15f), u * .05f); drawLine(Color(0xFF8A5634).copy(alpha = .4f), top + Offset(0f, u * .15f), r0 + Offset(0f, u * .15f), u * .05f)
    // A round window in the gable, warm at night, with a heart in its frame.
    val wc = p.at(DollHouse.W / 2, peak + (eave - peak) * .55f); val wr = u * .8f
    drawCircle(Color(0xFFF7E2C4).dim(k * .5f), wr + u * .16f, wc)
    drawCircle(if (dark) Color(0xFFFFD98A) else Color(0xFFBFE6F7), wr, wc)
    if (dark) drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFE6A0).copy(alpha = .45f), Color.Transparent), wc, wr * 3f), wr * 3f, wc)
    else drawLine(Color.White.copy(alpha = .7f), wc + Offset(-wr * .5f, -wr * .1f), wc + Offset(-wr * .1f, -wr * .5f), u * .1f, StrokeCap.Round)
    drawLine(Color(0xFFF7E2C4).dim(k * .5f), wc - Offset(wr, 0f), wc + Offset(wr, 0f), u * .1f); drawLine(Color(0xFFF7E2C4).dim(k * .5f), wc - Offset(0f, wr), wc + Offset(0f, wr), u * .1f)
    drawRangeStarShape(top + Offset(0f, -u * .05f), u * .28f, Color(0xFFFFD84A))
    // A little round bird on the left slope: hops and sings when tapped.
    val hop = if (sing in 0f..1.2f) abs(sin(sing / 1.2f * PI.toFloat() * 2f)) * u * .4f else abs(sin(t * 1.3f)).let { if (it > .97f) u * .08f else 0f }
    val along = .3f; val b = Offset(l0.x + (top.x - l0.x) * along, l0.y + (top.y - l0.y) * along - u * .32f - hop)
    drawOval(Color.Black.copy(alpha = .15f), Offset(b.x - u * .3f, b.y + u * .26f + hop), Size(u * .6f, u * .12f))
    drawCircle(Color(0xFF6FB7E8).dim(k), u * .34f, b); drawCircle(Color(0xFFFFF0D6).dim(k), u * .2f, b + Offset(u * .08f, u * .1f))
    drawCircle(Color(0xFF2A1830), u * .05f, b + Offset(u * .14f, -u * .1f)); drawPath(Path().apply { moveTo(b.x + u * .3f, b.y - u * .06f); lineTo(b.x + u * .5f, b.y); lineTo(b.x + u * .3f, b.y + u * .06f); close() }, Color(0xFFFFB13B))
    drawPath(Path().apply { moveTo(b.x - u * .28f, b.y - u * .05f); lineTo(b.x - u * .55f, b.y - u * .2f); lineTo(b.x - u * .5f, b.y + u * .05f); close() }, Color(0xFF4F95C8).dim(k))
    if (sing in 0f..1.2f) drawDollNote(b + Offset(u * .5f, -u * (.6f + sing * .6f)), u * .35f, Color(0xFFFF7AA8).copy(alpha = 1f - sing / 1.2f))
}

private fun DrawScope.drawDollHouse(l: DollLay, s: DollHouseState, v: DollView, dark: Boolean, sprites: MatchSprites, enter: Float) {
    val u = l.u; val p = l.pen; val room = s.room; val t = v.t
    val roomRect = Rect(l.o, Size(DollHouse.W * u, DollHouse.H * u))
    if (l.roof > 0f) drawDollRoof(p, l.roof, t, dark, v.since("chimney"), v.since("bird"))
    // The house's frame: painted wood around the room, a soft shadow under it.
    drawRoundRect(Color.Black.copy(alpha = .18f), roomRect.topLeft + Offset(u * .05f, u * .2f), roomRect.size, CornerRadius(u * .55f))
    clipRect(roomRect.left, roomRect.top, roomRect.right, roomRect.bottom) {
        withTransform({ scale(.96f + .04f * enter, .96f + .04f * enter, roomRect.center) }) {
            val img = sprites.get("dollroom$room$dark", roomRect.width.toInt().coerceAtLeast(8), roomRect.height.toInt().coerceAtLeast(8)) { drawDollRoomStill(room, DollPen(Offset.Zero, u), dark) }
            putSprite(img, roomRect.center, roomRect.width, roomRect.height)
            drawDollRoomLive(room, p, s, t, dark) { k -> val st = v.busy[k] ?: return@drawDollRoomLive -1f; ((t - st) / dollLength(k)).let { if (it > 1f) -1f else it } }
            val things = s.things.filter { it.room == room && it.id != v.held }.sortedWith(compareBy({ it.y }, { it.id }))
            for (g in things.filter { it.y < 7.5f }) drawDollOne(g, p, s, v, sprites)
            drawDollRoomFront(room, p, s, t)
            for (g in things.filter { it.y >= 7.5f }) drawDollOne(g, p, s, v, sprites)
            // Night: the room is dimmer where no lamp is on.
            if (dark) { val lit = when (room) { 1 -> "1/lamp" in s.on; 4 -> "4/stars" in s.on; 5 -> "5/lights" in s.on; else -> true }; drawRect(Color(0xFF14102E).copy(alpha = dollDim(true, lit) * .55f), roomRect.topLeft, roomRect.size) }
            else if (room == 1 && "1/curtain" !in s.on) drawRect(Color(0xFF2A1650).copy(alpha = .12f), roomRect.topLeft, roomRect.size)
            drawDollFloats(p, v)
            // A gentle fade as the room changes.
            if (enter < 1f) drawRect(Color.White.copy(alpha = (1f - enter) * .5f), roomRect.topLeft, roomRect.size)
        }
    }
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFF7E2C4), Color(0xFFD9A873))), roomRect.topLeft - Offset(u * .18f, u * .18f), Size(roomRect.width + u * .36f, roomRect.height + u * .36f), CornerRadius(u * .6f), style = Stroke(u * .3f))
    drawRoundRect(Color(0xFF8A5634).copy(alpha = .45f), roomRect.topLeft - Offset(u * .33f, u * .33f), Size(roomRect.width + u * .66f, roomRect.height + u * .66f), CornerRadius(u * .7f), style = Stroke(u * .04f))
    // The room buttons.
    val open = DollHouse.open(s); val tw = DollHouse.W / DollHouse.ROOMS
    for (i in 0 until DollHouse.ROOMS) {
        val x0 = i * tw + .12f; val y0 = DollHouse.H + .38f; val on = i == room; val locked = i >= open; val hover = v.hoverTab == i && v.held >= 0
        val fresh = v.newTab == i; val bob = if (fresh) abs(sin(t * 4f)) * .12f else if (hover) .1f else 0f
        val tl = p.at(x0, y0 - bob); val sz = p.size(tw - .24f, DollTabs - .45f)
        drawRoundRect(Color.Black.copy(alpha = .16f), tl + Offset(0f, u * .1f), sz, CornerRadius(u * .35f))
        val fill = when { on -> DollRooms[i].outside; locked -> Color(0xFFE6DDE8); else -> Color(0xFFFFF7EA) }
        drawRoundRect(Brush.verticalGradient(listOf(fill.warm(.3f), fill), tl.y, tl.y + sz.height), tl, sz, CornerRadius(u * .35f))
        if (on || hover) drawRoundRect(Color.White, tl, sz, CornerRadius(u * .35f), style = Stroke(u * .08f))
        if (fresh) drawRoundRect(Color(0xFFFFC93C).copy(alpha = .6f + .4f * sin(t * 6f)), tl - Offset(u * .06f, u * .06f), Size(sz.width + u * .12f, sz.height + u * .12f), CornerRadius(u * .4f), style = Stroke(u * .1f))
        val c = tl + Offset(sz.width / 2, sz.height / 2)
        withTransform({ if (locked) scale(.85f, .85f, c) }) { drawDollRoomIcon(i, c, sz.height * .78f, if (locked) .35f else 1f) }
        if (locked) { drawCircle(Color(0xFF8A7A9A), u * .26f, c + Offset(sz.width * .28f, sz.height * .22f)); drawRoundRect(Color.White, c + Offset(sz.width * .28f - u * .12f, sz.height * .22f - u * .05f), Size(u * .24f, u * .17f), CornerRadius(u * .04f)); drawArc(Color.White, 180f, 180f, false, c + Offset(sz.width * .28f - u * .08f, sz.height * .22f - u * .18f), Size(u * .16f, u * .2f), style = Stroke(u * .04f)) }
    }
    // The held thing follows the finger, lifted, with its shadow on the floor.
    s.things.firstOrNull { it.id == v.held }?.let { g ->
        val feet = v.hand + v.grab
        val target = DollHouse.nearbySeat(s, g, feet.x, feet.y)
        if (target != null && v.hoverTab < 0) {
            val c = p.at(target.x, target.y + .64f)
            val radius = u * (.57f + .05f * sin(t * 6f))
            drawCircle(Color(0xCD106A62), radius, c)
            drawCircle(Color.White, radius, c, style = Stroke(u * .075f))
            drawLine(Color.White, c - Offset(.25f, 0f) * u, c + Offset(-.05f, .18f) * u, .11f * u, StrokeCap.Round)
            drawLine(Color.White, c + Offset(-.05f, .18f) * u, c + Offset(.28f, -.19f) * u, .11f * u, StrokeCap.Round)
        }
        val rest = DollHouse.restY(room, feet.x, feet.y.coerceAtMost(DollHouse.FLOOR))
        if (feet.y < DollHouse.H) drawOval(Color.Black.copy(alpha = .16f), p.at(feet.x - DollHouse.width(g.kind) * .45f, rest - .08f), p.size(DollHouse.width(g.kind) * .9f, .16f))
        drawDollThingAt(g.copy(pose = DollHouse.STAND), p.at(feet.x, feet.y), p, t, sprites, v, held = true)
    }
}

private fun DrawScope.drawDollOne(g: DollThing, p: DollPen, s: DollHouseState, v: DollView, sprites: MatchSprites) {
    val t = v.t; val u = p.u
    var at = Offset(g.x, g.y)
    v.falls[g.id]?.let { f -> val k = ((t - f.born) / .32f).coerceIn(0f, 1f); val e = 1f - (1f - k) * (1f - k); at = Offset(f.from.x + (g.x - f.from.x) * e, f.from.y + (g.y - f.from.y) * e) }
    // Sliding down the playroom slide: along the chute, then off the end.
    if (g.pose == DollHouse.SLIDE) { val k = (v.since("slide:${g.id}") / dollLength("slide:")).coerceIn(0f, 1f); val q = soft(k)
        at = if (k <= 0f) at else Offset(3.5f + (6.9f - 3.5f) * q, 4.45f + (8.95f - 4.45f) * (q * q * .3f + q * .7f)) }
    val px = p.at(at.x, at.y)
    when {
        g.pose == DollHouse.SWING -> rotate(dollSwing(s, t), p.at(8.75f, DollSwingTop)) { drawDollThingAt(g, px, p, t, sprites, v) }
        g.room == 4 && g.seat == 2 -> rotate(dollRock(v.busy["horse"]?.let { ((t - it) / dollLength("horse")).let { k -> if (k > 1f) -1f else k } } ?: -1f, s, t), p.at(8.4f, 9.0f)) { drawDollThingAt(g, px, p, t, sprites, v) }
        else -> drawDollThingAt(g, px, p, t, sprites, v)
    }
}

private fun DrawScope.drawDollThingAt(g: DollThing, feet: Offset, p: DollPen, t: Float, sprites: MatchSprites, v: DollView, held: Boolean = false) {
    val u = p.u; val k = v.since("thing:${g.id}").let { if (it < 0f || it > dollLength("thing:")) -1f else it / dollLength("thing:") }
    val hop = if (k >= 0f && g.pose == DollHouse.STAND) abs(sin(k * PI.toFloat() * 2f)) * (1f - k) * u * .35f else 0f
    val f = feet - Offset(0f, hop)
    if (g.pose == DollHouse.STAND && !held && DollHouse.isPerson(g.kind)) {
        val w = DollHouse.width(g.kind) * u
        drawOval(Color(0x291C142B), feet - Offset(w * .51f, .11f * u), Size(w, .23f * u))
        drawOval(Color(0x261C142B), feet - Offset(w * .36f, .065f * u), Size(w * .72f, .13f * u))
    }
    when {
        DollHouse.isPerson(g.kind) -> {
            val blink = ((t + g.id * 1.37f) % 4.2f) < .13f
            val drawAt = if (g.pose == DollHouse.LIE) f + Offset(DollHouse.height(g.kind) * u * .8f, 0f) else f
            val sway = if (held) v.lean else if (g.pose == DollHouse.STAND) 1.6f * sin(t * 2.2f + g.id * 1.43f) else 0f
            withTransform({
                rotate(sway, f)
                if (held) scale(1.06f, 1.06f, f)
                else if (g.pose == DollHouse.STAND) scale(1f, 1f + .012f * sin(t * 3.3f + g.id), f)
            }) { drawDoll(g.kind, drawAt, u, g.pose, t, held = held, wave = if (k >= 0f) k else 0f, flip = g.flip, lean = if (held) v.lean else 0f, blink = blink) }
        }
        DollHouse.isPet(g.kind) -> {
            val sz = DollHouse.height(g.kind) * u * 1.25f; val pose = if (k >= 0f || held) 1 else if (((t + g.id) % 3.6f) < .15f) 2 else 0
            val c = f - Offset(0f, sz * .46f)
            val squash = if (k >= 0f) 1f - sin(k * PI.toFloat() * 3f) * .08f * (1f - k) else 1f + sin(t * 2.4f + g.id) * .015f
            withTransform({ if (g.flip) scale(-1f, 1f, c) }) { putTotAnimal(sprites, if (g.kind == DollHouse.CAT) 0 else 1, c, sz, pose, turn = if (held) v.lean else 0f, squash = squash) }
        }
        else -> withTransform({ if (held) rotate(v.lean, f - Offset(0f, DollHouse.height(g.kind) * u * .5f)) }) { drawDollToy(g.kind, f, u, t, if (k >= 0f) k else 0f) }
    }
}

private fun DrawScope.drawDollFloats(p: DollPen, v: DollView) {
    val u = p.u
    for (fl in v.floats) {
        val a = v.t - fl.born; if (a < 0f) continue; val k = (a / fl.life).coerceIn(0f, 1f); val fade = (1f - k) * soft(a, 0f, .15f)
        val c = p.at(fl.x + sin(a * 3f + fl.drift * 6f) * .2f + fl.drift * a * .5f, fl.y - a * (if (fl.kind == 5) -.9f else .9f))
        when (fl.kind) {
            0 -> { val r = u * (.18f + .06f * soft(k, 0f, .2f)); val h = Path().apply { moveTo(c.x, c.y + r); cubicTo(c.x - r * 1.6f, c.y, c.x - r * .7f, c.y - r * 1.2f, c.x, c.y - r * .35f); cubicTo(c.x + r * .7f, c.y - r * 1.2f, c.x + r * 1.6f, c.y, c.x, c.y + r); close() }; drawPath(h, fl.color.copy(alpha = fade)); drawCircle(Color.White.copy(alpha = .6f * fade), r * .2f, c - Offset(r * .4f, r * .25f)) }
            1 -> drawDollNote(c, u * .42f, fl.color.copy(alpha = fade))
            2 -> { drawCircle(Color.White.copy(alpha = .25f * fade), u * .16f, c); drawCircle(Color.White.copy(alpha = .8f * fade), u * .16f, c, style = Stroke(u * .03f)); drawCircle(Color.White.copy(alpha = .9f * fade), u * .04f, c - Offset(u * .06f, u * .06f)) }
            3 -> drawRangeStarShape(c, u * .2f * (1f - k * .4f), fl.color.copy(alpha = fade))
            4 -> { val z = u * (.16f + .1f * k); val zp = Path().apply { moveTo(c.x - z, c.y - z); lineTo(c.x + z, c.y - z); lineTo(c.x - z, c.y + z); lineTo(c.x + z, c.y + z) }; drawPath(zp, fl.color.copy(alpha = fade), style = Stroke(u * .06f, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
            5 -> rotate(a * 200f * (if (fl.drift > 0) 1f else -1f), c) { drawOval(fl.color.copy(alpha = fade), Offset(c.x - u * .14f, c.y - u * .07f), Size(u * .28f, u * .14f)) }
            else -> { drawCircle(fl.color.copy(alpha = .5f * fade), u * (.1f + .3f * k), c, style = Stroke(u * .05f)) }
        }
    }
}

/** A small picture for each room's button. */
private fun DrawScope.drawDollRoomIcon(i: Int, c: Offset, s: Float, alpha: Float) {
    val r = s * .5f
    when (i) {
        0 -> { drawRoundRect(Color(0xFFE0485A).copy(alpha = alpha), Offset(c.x - r * .7f, c.y - r * .3f), Size(r * 1.4f, r * .9f), CornerRadius(r * .2f)); drawRoundRect(Color(0xFFB0303A).copy(alpha = alpha), Offset(c.x - r * .85f, c.y - r * .45f), Size(r * 1.7f, r * .22f), CornerRadius(r * .1f)); for (k in -1..1) drawCircle(Color.White.copy(alpha = .8f * alpha), r * .12f, c + Offset(k * r * .3f, -r * .7f - abs(k) * r * .1f)) }
        1 -> { drawRoundRect(Color(0xFF7A4E2E).copy(alpha = alpha), Offset(c.x - r * .9f, c.y - r * .6f), Size(r * .22f, r * 1.3f), CornerRadius(r * .1f)); drawRoundRect(Color(0xFF9B7FE0).copy(alpha = alpha), Offset(c.x - r * .7f, c.y), Size(r * 1.6f, r * .45f), CornerRadius(r * .15f)); drawRoundRect(Color.White.copy(alpha = alpha), Offset(c.x - r * .68f, c.y - r * .25f), Size(r * .5f, r * .3f), CornerRadius(r * .15f)) }
        2 -> { drawRoundRect(Color.White.copy(alpha = alpha), Offset(c.x - r * .9f, c.y - r * .1f), Size(r * 1.8f, r * .7f), CornerRadius(r * .3f)); drawRoundRect(Color(0xFF8FB8CC).copy(alpha = alpha), Offset(c.x - r * .9f, c.y - r * .1f), Size(r * 1.8f, r * .7f), CornerRadius(r * .3f), style = Stroke(r * .06f)); for (k in 0..3) drawCircle(Color(0xFFBFEFFF).copy(alpha = alpha), r * .16f, c + Offset(-r * .5f + k * r * .32f, -r * .2f)); drawCircle(Color(0xFFFFD84A).copy(alpha = alpha), r * .2f, c + Offset(r * .45f, -r * .45f)) }
        3 -> { drawLine(Color(0xFF3F8A3A).copy(alpha = alpha), c + Offset(0f, r * .8f), c, r * .1f); drawOval(Color(0xFF5AA84A).copy(alpha = alpha), Offset(c.x, c.y + r * .25f), Size(r * .45f, r * .2f)); for (k in 0..4) { val a = k * 1.2566f; drawCircle(Color(0xFFFF7AA8).copy(alpha = alpha), r * .22f, c + Offset(kotlin.math.cos(a), sin(a)) * r * .28f - Offset(0f, r * .1f)) }; drawCircle(Color(0xFFFFE08A).copy(alpha = alpha), r * .16f, c - Offset(0f, r * .1f)) }
        4 -> { val cols = listOf(Color(0xFFE0485A), Color(0xFF3FA7E0), Color(0xFFFFC94A)); val b = r * .62f; for ((k, o) in listOf(Offset(-b * .55f, 0f), Offset(b * .55f, 0f), Offset(0f, -b)).withIndex()) drawRoundRect(cols[k].copy(alpha = alpha), c + o - Offset(b / 2, b / 2 - r * .3f), Size(b, b), CornerRadius(b * .15f)) }
        else -> { drawDollNote(c + Offset(-r * .2f, r * .2f), r * 1.2f, Color(0xFF9B5CF0).copy(alpha = alpha)); drawDollNote(c + Offset(r * .45f, 0f), r * .8f, Color(0xFFE0485A).copy(alpha = alpha)) }
    }
}

// ==================== GROWN-UPS ====================

@Composable
private fun DollGrownUps(open: Boolean, store: TopGamesStore, game: VaultGame, endless: Boolean, daily: Boolean, onClose: () -> Unit, onTidyAll: () -> Unit) {
    if (!open) return
    Box(Modifier.fillMaxSize().background(Color(0xFF140A1E).copy(alpha = .55f)).then(com.topgames.ui.SwallowTaps), contentAlignment = Alignment.Center) {
        Surface(Modifier.safeDrawingPadding().padding(18.dp).widthIn(max = 460.dp).fillMaxWidth(), shape = RoundedCornerShape(30.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 12.dp, border = BorderStroke(1.dp, Look.Edge)) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("For grown-ups", fontSize = 22.sp, lineHeight = 26.sp, fontWeight = FontWeight.Black)
                        Text("Playing opens a new room. Everything stays where it was left.", color = Look.InkSoft, fontSize = 14.sp, lineHeight = 18.sp)
                    }
                    Surface(onClick = onClose, modifier = Modifier.size(44.dp).semantics { contentDescription = "Close" }, shape = CircleShape, color = Look.CreamDeep) { Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Close, null, Modifier.size(22.dp), tint = Look.Accent) } }
                }
                if (!daily) {
                    Text("Play", color = Look.InkSoft, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    B5ModePills(listOf("Rooms open by playing", "Every room open"), if (endless) 1 else 0) { i -> if ((i == 1) != endless) { store.playTap(); store.setEndless(game.id, i == 1); onClose() } }
                }
                LookButton("Put the whole house back", Modifier.fillMaxWidth(), quiet = true) { onTidyAll() }
            }
        }
    }
}

// ==================== GUIDE AND COVER ====================

internal val DollHouseGuide = arcadeGuide(
    GuidePage("Pick them up", "Hold anyone or anything and drag it where you like. Let go to put it down.", 3.4f) { t, _ ->
        val u = size.width / 12f; val p = DollPen(Offset(0f, size.height / 2 - u * 5.5f), u)
        drawRect(Color(0xFFFFF0C8), Offset.Zero, size); drawRect(Color(0xFFE9B97A), Offset(0f, p.at(0f, 8.4f).y), Size(size.width, size.height))
        val k = soft(t, .5f, 2.2f); val x = 3f + 5.5f * k; val lift = sin(k * PI.toFloat()) * 1.6f
        drawDoll(DollHouse.GIRL, p.at(x, 9.15f - lift), u * 1.3f, DollHouse.STAND, t, held = k in .01f..0.99f, lean = if (k in .01f..0.99f) 8f else 0f)
        drawDollToy(DollHouse.BALL, p.at(10f, 9.3f), u * 1.3f, t)
        drawFinger(p.at(x + .2f, 9.15f - lift - 2.2f), u * 1.2f, 1f - soft(t, 2.6f, 3f), pressed = t in .3f..2.3f)
    },
    GuidePage("Tap to play", "Tap the taps, the lamp, the cat and the toys. Everything does something.", 3.2f) { t, _ ->
        val u = size.width / 12f; val p = DollPen(Offset(0f, size.height / 2 - u * 5.5f), u)
        drawRect(Color(0xFFEBDDF7), Offset.Zero, size); drawRect(Color(0xFFD9A273), Offset(0f, p.at(0f, 8.4f).y), Size(size.width, size.height))
        val k = ((t % 1.6f) / 1.6f); val c = p.at(6f, 9.3f) - Offset(0f, u * 1.6f * .46f * 1.3f)
        drawTotAnimal(0, c, u * 1.6f, if (k < .5f) 1 else 0)
        repeat(3) { val a = (k + it * .3f) % 1f; drawCircle(Color(0xFFFF6F91).copy(alpha = 1f - a), u * .2f, p.at(5.4f + it * .6f, 6.6f - a * 1.5f)) }
        drawFinger(p.at(6.3f, 8.2f), u * 1.2f, 1f, pressed = k < .3f)
    },
    GuidePage("Sit, sleep and splash", "Put a doll on a chair, in the bed or in the bath and they settle in.", 3.4f) { t, _ ->
        val u = size.width / 12f; val p = DollPen(Offset(0f, size.height / 2 - u * 5f), u)
        drawRect(Color(0xFFD5F2EC), Offset.Zero, size); drawRect(Color(0xFFEAF4F7), Offset(0f, p.at(0f, 8.4f).y), Size(size.width, size.height))
        val k = soft(t, .4f, 1.6f)
        if (k < 1f) drawDoll(DollHouse.BOY, p.at(3f + 3f * k, 9.15f - sin(k * PI.toFloat()) * 2.4f), u, DollHouse.STAND, t, held = true)
        else drawDoll(DollHouse.BOY, p.at(6f, 7.35f), u, DollHouse.BATH, t)
        // Tiles behind, a deep tub on little gold feet, foam heaped on the water.
        for (y in 0..7) for (x in 0..12) drawRoundRect(Color(0xFFB8E6DC), p.at(x * 1f + .05f + (y % 2) * .5f, y * .95f + .9f), p.size(.9f, .85f), CornerRadius(u * .1f), alpha = .55f)
        for (fx in listOf(4.3f, 7.8f)) drawCircle(Color(0xFFE6B84A), u * .28f, p.at(fx, 8.95f))
        val tub = Path().apply { val a = p.at(3.6f, 6.9f); val b = p.at(8.5f, 6.9f); moveTo(a.x, a.y); lineTo(b.x, b.y); cubicTo(b.x, b.y + u * 1.6f, b.x - u * .5f, b.y + u * 2.0f, b.x - u * 1.2f, b.y + u * 2.0f); lineTo(a.x + u * 1.2f, a.y + u * 2.0f); cubicTo(a.x + u * .5f, a.y + u * 2.0f, a.x, a.y + u * 1.6f, a.x, a.y); close() }
        drawPath(tub, Brush.verticalGradient(listOf(Color.White, Color(0xFFDCEBF2)), p.at(0f, 6.9f).y, p.at(0f, 8.9f).y)); drawPath(tub, Color(0xFF9FB8C6), style = Stroke(u * .07f))
        drawRoundRect(Color(0xFFF2F8FB), p.at(3.45f, 6.75f), p.size(5.2f, .35f), CornerRadius(u * .18f)); drawRoundRect(Color(0xFF9FB8C6), p.at(3.45f, 6.75f), p.size(5.2f, .35f), CornerRadius(u * .18f), style = Stroke(u * .05f))
        if (k >= 1f) { for (i in 0..6) drawCircle(Color.White, u * (.32f + .08f * sin(t * 2f + i)), p.at(4.1f + i * .65f, 6.75f)); for (i in 0..6) drawCircle(Color(0xFFDDEFF7), u * .12f, p.at(4.25f + i * .65f, 6.8f)) }
        if (k >= 1f) repeat(6) { val a = ((t - 1.6f) * .5f + it / 6f) % 1f; drawCircle(Color(0xFFB8E0F5).copy(alpha = (1f - a) * .8f), u * (.16f + .06f * (it % 3)), p.at(4.4f + it * .7f + sin(a * 6f + it) * .2f, 6.4f - a * 3.2f), style = Stroke(u * .05f)) }
    },
    GuidePage("New rooms open", "The more you play, the more rooms open. Tap a room below to go there.", 3.2f) { t, _ ->
        val w = size.width / 6.4f; val y = size.height * .55f
        for (i in 0 until 6) { val c = Offset(w * (.7f + i * 1f), y); val open = i < 2 + (if (t > 1.4f) 1 else 0); val fresh = i == 2 && t > 1.4f
            drawRoundRect(if (open) Color(0xFFFFF7EA) else Color(0xFFE6DDE8), c - Offset(w * .45f, w * .45f + (if (fresh) abs(sin(t * 5f)) * w * .1f else 0f)), Size(w * .9f, w * .9f), CornerRadius(w * .2f))
            drawDollRoomIcon(i, c, w * .6f, if (open) 1f else .35f) }
        if (t > 1.4f) repeat(8) { val a = (t - 1.4f) * 1.2f; val ang = it * .785f; drawCircle(TotRainbow[it % TotRainbow.size].copy(alpha = (1f - a).coerceIn(0f, 1f)), w * .06f, Offset(w * 2.7f, y) + Offset(kotlin.math.cos(ang), sin(ang)) * w * a) }
    }
)

internal val DollHouseCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    val s = minOf(size.width, size.height) * .9f; val c = center
    // A little house with its front open.
    val wall = Rect(c.x - s * .4f, c.y - s * .12f, c.x + s * .4f, c.y + s * .42f)
    val roof = Path().apply { moveTo(c.x - s * .48f, wall.top + s * .02f); lineTo(c.x, c.y - s * .46f); lineTo(c.x + s * .48f, wall.top + s * .02f); close() }
    drawPath(roof, Brush.verticalGradient(listOf(Color(0xFFFF8A8A), Color(0xFFD9433A)), c.y - s * .46f, wall.top)); drawPath(roof, Color(0xFF9A2A2A), style = Stroke(s * .015f, join = StrokeJoin.Round))
    drawCircle(Color(0xFFFFE6A0), s * .07f, Offset(c.x, c.y - s * .22f)); drawCircle(Color(0xFFB57B4A), s * .07f, Offset(c.x, c.y - s * .22f), style = Stroke(s * .015f))
    drawRoundRect(Color(0xFFF7E2C4), wall.topLeft, wall.size, CornerRadius(s * .04f))
    drawRect(Color(0xFFEBDDF7), Offset(wall.left + s * .04f, wall.top + s * .04f), Size(wall.width / 2 - s * .06f, wall.height / 2 - s * .06f)); drawRect(Color(0xFFFFF0C8), Offset(c.x + s * .02f, wall.top + s * .04f), Size(wall.width / 2 - s * .06f, wall.height / 2 - s * .06f))
    drawRect(Color(0xFFD5F2EC), Offset(wall.left + s * .04f, c.y + s * .17f), Size(wall.width / 2 - s * .06f, wall.height / 2 - s * .07f)); drawRect(Color(0xFFCFE9FA), Offset(c.x + s * .02f, c.y + s * .17f), Size(wall.width / 2 - s * .06f, wall.height / 2 - s * .07f))
    val u = s / 14f
    drawDoll(DollHouse.GIRL, Offset(c.x - s * .22f, c.y + s * .13f), u, DollHouse.STAND, 0f, wave = .25f)
    drawDoll(DollHouse.MUM, Offset(c.x + s * .26f, c.y + s * .13f), u * .85f, DollHouse.STAND, 0f, flip = true)
    drawTotAnimal(0, Offset(c.x - s * .2f, c.y + s * .33f), u * 1.6f, 1)
    drawDollToy(DollHouse.BLOCKS, Offset(c.x + s * .2f, c.y + s * .4f), u * 1.4f, 0f)
    drawDollToy(DollHouse.TEDDY, Offset(c.x + s * .07f, c.y + s * .13f), u * 1.2f, 0f)
}
