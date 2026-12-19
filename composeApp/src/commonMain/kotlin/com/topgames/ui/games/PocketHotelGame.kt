package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.FoleyEffect
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

private val Boss = Person(Color(0xFFFFD9B8), Color(0xFF6B3A22), Color(0xFFE0455A), Color(0xFF35406B), 0, 4, Color(0xFFE0455A))
private val Helpers = listOf(Boss, Person(Color(0xFF8A5232), Color(0xFF1F1418), Color(0xFF7D4FB0), Color(0xFF3B3357), 2), Person(Color(0xFFFFE2CC), Color(0xFFD9622B), Color(0xFFFFC43D), Color(0xFF4F7FB5), 2), Person(Color(0xFFE3A878), Color(0xFF2A1A1C), Color(0xFFFFFDF7), Color(0xFF2E2A3C), 0))

@Composable
internal fun PocketHotelGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { PocketHotelScreen(game, state, store, endless) }
}

@Composable
private fun PocketHotelScreen(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<HotelState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && !PocketHotel.done(it) }
    val s = remember(session) { saved?.let { PocketHotel.copy(it) } ?: PocketHotel.new(level, Random.nextInt(1, 1_000_000), endless) }
    // The hotel lives in [s] and changes sixty times a second. [still] is a photograph of it, once a second, for the card and the save.
    var still by remember(session) { mutableStateOf(PocketHotel.copy(s)) }; var finished by remember(session) { mutableStateOf(false) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    AutoSaveGame(store, game.id, session, inProgress = endless || !finished) { still }

    val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer(64); val sparks = remember(session) { Sparks() }; val book = rememberSpriteBook(session, Look.dark); val clock = rememberWorldClock(session); val keys = remember(session) { WorldKeys() }; val night = Look.dark
    var floor by remember(session) { mutableStateOf(PocketHotel.floor(s)) }; val cam = remember(session) { floatArrayOf(Float.NaN, 0f) }; val push = remember(session) { floatArrayOf(0f, 0f, 0f, 0f, 0f) }; var room by remember { mutableStateOf(Size(1f, 1f)) }; var unit by remember { mutableFloatStateOf(1f) }
    val beat = remember(session) { floatArrayOf(0f, 0f, 0f, 0f) }; val goal = remember(session) { floatArrayOf(-1f, 0f, -9f) }
    fun iso() = Iso(unit, Offset(room.width / 2 - cam[0] * unit, room.height / 2 - cam[1] * unit))
    fun goTo(x: Float, y: Float) { PocketHotel.send(s, floor, x, y); goal[0] = x; goal[1] = y; goal[2] = clock.time }
    fun goWish() { PocketHotel.wish(s)?.let { (_, x, y) -> goTo(x, y) } }

    fun tell(e: HotelEvent) { val at = iso().p(e.x, e.y, 1.1f); when (e.kind) {
        "coins" -> { if (clock.time - beat[1] > .12f) { beat[1] = clock.time; store.playClip("coins_in.wav", gain = .55f) }; for (k in 0 until minOf(5, 1 + e.n / 5)) sparks.fly(at, Offset(room.width * .88f, -18f), .6f, k * .05f, .16f) { p, _ -> drawCoin(p, unit * .20f) }; sparks.say("+${e.n}", at, Color(0xFFFFE27A)) }
        "bell" -> store.playClip("shop_bell.wav", gain = .8f); "clean" -> { store.playClip("hotel_sweep.wav"); repeat(3) { sparks.burst(iso().p(e.x - .6f + it * .5f, e.y - .5f, .4f), Color(0xFFFFF3B0), unit, 5) }; haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
        "take" -> store.playClip("hotel_cup.wav", gain = if (e.n == PocketHotel.COFFEE) .7f else .3f); "serve" -> { if (e.n == PocketHotel.COFFEE) store.playClip("hotel_cup.wav", 3) else store.playClip("hotel_splash.wav"); sparks.burst(at, Color(0xFFFF9CB4), unit, 4) }
        "heart" -> sparks.fly(at, at - Offset(0f, unit * 1.6f), .9f, 0f, .08f) { p, t -> drawHeart(p, unit * .22f * (1f - .3f * t), alpha = 1f - t * t) }
        "give" -> if (clock.time - beat[2] > .10f) { beat[2] = clock.time; store.playEffect(FoleyEffect.CHIP_CLINK); val a = iso().p(e.x, e.y, .8f); sparks.fly(a, iso().p(e.x, e.y), .25f, 0f, .3f) { p, _ -> drawCoin(p, unit * .16f) } }
        "open" -> { store.playClip("farm_build.wav"); store.playEffect(FoleyEffect.SUGAR_SPECIAL); repeat(6) { sparks.burst(iso().p(e.x + (it % 3 - 1) * .8f, e.y + (it / 3 - .5f), .3f), listOf(Color(0xFFFFD45E), Color(0xFFFF9CB4), Color(0xFF8FDCF7))[it % 3], unit * 1.2f, 6) }; haptic.performHapticFeedback(HapticFeedbackType.LongPress); book.clear() }
        "hotel" -> { cheer = "A new hotel!"; store.playEffect(FoleyEffect.SUGAR_WIN); beat[3] = clock.time; store.updateVaultBestScore(game, s.earned) } } }

    WorldLoop(clock, running = !finished, calm = true) { dt ->
        var vx = push[0] + keys.x; var vy = push[1] + keys.y; val l = hypot(vx, vy); val on = l > .05f
        if (on) { if (l > 1f) { vx /= l; vy /= l }; val a = vx; val b = vy * 1.5f; PocketHotel.push(s, floor, (a + b) / 2f * 1.3f, (b - a) / 2f * 1.3f, dt); goal[0] = -1f }
        if (PocketHotel.step(s, floor, dt, on)) floor = PocketHotel.floor(s)
        s.events.forEach(::tell); s.events.clear(); if (cheer != null && clock.time - beat[3] > 1.6f && !finished) cheer = null
        beat[0] += dt; if (beat[0] > .5f) { beat[0] = 0f; still = PocketHotel.copy(s); if (endless && s.earned > 0) { if (s.earned / 100 != (still.earned - 1) / 100) store.updateVaultBestScore(game, s.earned) } }
        if (PocketHotel.done(s) && !finished) { finished = true; still = PocketHotel.copy(s); cheer = "What a hotel!" }
    }
    LaunchedEffect(finished) { if (finished) { delay(1000); if (endless) return@LaunchedEffect; store.recordVaultWin(game, s.earned + s.happy * 10, "Happy guests!", PocketHotel.stars(s)) } }
    DisposableEffect(session) { onDispose { if (endless) store.updateVaultBestScore(game, s.earned) } }

    WorldTable(
        top = { m, _ -> HotelTop(m, still) },
        tools = { m, wide -> val wish = remember(still) { PocketHotel.wish(still) }
            ToolGrid(m, wide, { ToolTile(it, when (wish?.first) { "pad" -> Icons.Rounded.AddBusiness; "desk" -> Icons.Rounded.RoomService; "cup", "serve", "towel" -> Icons.Rounded.LocalCafe; else -> Icons.Rounded.CleaningServices }, when (wish?.first) { "pad" -> "Open it"; "desk" -> "To the desk"; "cup", "towel" -> "Fetch it"; "serve" -> "Bring it"; "clean" -> "Tidy up"; "tip" -> "Get the tip"; else -> "All done" }, ready = wish != null) { store.playTap(); goWish() } }, { EndlessTool(it, store, game.id, endless, !finished && !state.dailyModeActive) }) }
    ) { _ ->
        Canvas(Modifier.fillMaxSize().semantics { contentDescription = "${PocketHotel.Names[still.theme]}. ${still.guests.size} guests are here. Tap where the manager shall go." }
            .worldKeys(keys) { x, y -> if (x == 0 && y == 0) goWish() }
            .pointerInput(session) { awaitEachGesture {
                val down = awaitFirstDown(); var from = down.position; var far = false; val slop = 10.dp.toPx(); val reach = 46.dp.toPx(); push[4] = 1f; push[2] = from.x; push[3] = from.y
                try {
                    while (true) {
                        val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        c.consume()
                        val delta = c.position - from
                        val length = delta.getDistance()
                        if (length > slop) far = true
                        if (!c.pressed) break
                        if (!far) continue
                        val stick = delta * (reach / length.coerceAtLeast(reach))
                        if (length > reach) {
                            from = c.position - stick
                            push[2] = from.x; push[3] = from.y
                        }
                        push[0] = stick.x / reach; push[1] = stick.y / reach
                    }
                } finally {
                    push[0] = 0f; push[1] = 0f; push[4] = 0f
                }
                if (!far && !finished) { store.playEffect(FoleyEffect.SOFT_TICK); val i = iso(); val g = i.ground(down.position)
                    // Forgiving: a tap on something to do goes to the right spot for it.
                    val pad = s.pads.map { PocketHotel.padAt(it.what) }.firstOrNull { (x, y) -> abs(x - g.x) < .95f && abs(y - g.y) < .95f }; val r = PocketHotel.roomAt(g.x, g.y)
                    when { pad != null -> goTo(pad.first, pad.second); r >= 0 && s.rooms[r].open -> PocketHotel.middle(r).let { (x, y) -> goTo(x, y) }; g.x in 5.2f..8.3f && g.y in 4.6f..6.7f -> goTo(PocketHotel.DESK_X, 5.5f); s.cafe && g.x < 3f && g.y < 1.7f -> goTo(1.75f, 1.4f); s.pool && g.x in 10.1f..12f && g.y in 4.6f..5.8f -> goTo(11f, 4.6f); else -> goTo(g.x, g.y) } }
            } }
        ) {
            clock.frame; room = size; unit = minOf(size.width / 13.4f, size.height / 15f).coerceIn(25.dp.toPx(), 62.dp.toPx())
            val b = PocketHotel.boss(s); val tx = b.x - b.y; val ty = (b.x + b.y) / 2f - .9f; val hw = size.width / 2 / unit; val hh = size.height / 2 / unit
            fun keep(v: Float, lo: Float, hi: Float) = if (lo > hi) (lo + hi) / 2 else v.coerceIn(lo, hi)
 val wx = keep(tx, -13.6f + hw, 13.6f - hw); val wy = keep(ty, -2.9f + hh, 17.6f - hh)
            if (cam[0].isNaN()) { cam[0] = wx; cam[1] = wy } else { cam[0] += (wx - cam[0]) * .07f; cam[1] += (wy - cam[1]) * .07f }
            drawHotel(iso(), s, book, ink, clock.time, night, goal, still.level <= 2 || PocketHotel.wish(s)?.first == "pad")
            if (push[4] > 0f && hypot(push[0], push[1]) > .05f) { val o = Offset(push[2], push[3]); val r = 46.dp.toPx(); drawCircle(Color.White, r, o, .20f); drawCircle(Color.White, r, o, .6f, Stroke(2.dp.toPx())); drawCircle(Color.White, r * .42f, o + Offset(push[0], push[1]) * r, .85f) }
        }
        SparkLayer(sparks, Modifier.fillMaxSize()); Cheer(cheer)
    }
}

@Composable
private fun HotelTop(m: Modifier, s: HotelState) = Surface(m, shape = RoundedCornerShape(24.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 8.dp) {
    Row(Modifier.padding(start = 14.dp, end = 10.dp, top = 9.dp, bottom = 9.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(PocketHotel.Names[s.theme] + if (s.hotel > 1) " ${s.hotel}" else "", fontSize = 17.sp, lineHeight = 21.sp, fontWeight = FontWeight.Black, maxLines = 1)
            @Composable fun line(words: String, have: Int, want: Int) = Row(Modifier.semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) { Text(words, Modifier.width(112.dp), fontSize = 14.sp, lineHeight = 17.sp, fontWeight = FontWeight.Bold, color = Look.InkSoft, maxLines = 1); Box(Modifier.weight(1f).height(10.dp).clip(CircleShape).background(Look.CreamDeep)) { Box(Modifier.fillMaxHeight().fillMaxWidth((have.toFloat() / want.coerceAtLeast(1)).coerceIn(0f, 1f)).clip(CircleShape).background(if (have >= want) Look.Leaf else Look.Accent)) }; Text("${minOf(have, want)}/$want", Modifier.widthIn(min = 44.dp).padding(start = 8.dp), fontSize = 14.sp, lineHeight = 17.sp, fontWeight = FontWeight.Black, color = if (have >= want) Look.Leaf else Look.Ink, maxLines = 1, softWrap = false) }
            if (s.endless) { Text("${grouped(s.happy)} happy guests", fontSize = 14.sp, lineHeight = 17.sp, fontWeight = FontWeight.Bold, color = Look.InkSoft); val open = s.rooms.count { it.open }; line("Rooms", open, 6) } else { line("New things", s.opened, s.wantOpen); line("Happy guests", s.happy, s.wantGuests) }
        }
        Row(Modifier.clip(RoundedCornerShape(18.dp)).background(Look.Plum).padding(horizontal = 12.dp, vertical = 14.dp).semantics(mergeDescendants = true) { contentDescription = "${s.coins} coins" }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) { Canvas(Modifier.size(22.dp)) { drawCoin(center, size.width * .48f) }; Text(grouped(s.coins), color = Color.White, fontSize = 19.sp, lineHeight = 22.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false) }
    }
}

// ==================== DRAWING ====================

private fun DrawScope.drawHotel(i: Iso, s: HotelState, book: SpriteBook, ink: TextMeasurer, t: Float, night: Boolean, goal: FloatArray, arrow: Boolean) {
    val u = i.u; val dp = density; val look = HotelLooks[s.theme]; val su = minOf(u, 2000f / 28f); val k = u / su
    // ---------- outside ----------
    drawHotelLand(i, s.theme, t)
    fun piece(key: String, x: Float, y: Float, w: Float, d: Float, tall: Float, alpha: Float = 1f, paint: DrawScope.(Iso) -> Unit) { val pad = .5f; val o = Offset((d + pad) * su, (tall * Iso.RISE + pad) * su); book.draw(this, "$key$night${s.theme}$su", i.p(x, y) - o * k, (w + d + 2 * pad) * su, o.y + ((w + d) / 2f + pad) * su, k, alpha) { paint(Iso(su, o)) } }
    fun garden(front: Boolean) { for ((x, y, n) in HotelGarden[s.theme]) if ((x > 13f || y > 13f) == front) { val c = i.p(x, y); if (c.x < -3 * u || c.x > size.width + 3 * u || c.y < -u || c.y > size.height + 4 * u) continue; piece("garden$n", x, y, 1f, 1f, 2.8f) { j -> drawGardenThing(s.theme, n, j.p(0f, 0f), su * 1.7f, night) } } }
    garden(false)
    val open = s.rooms.joinToString("") { if (it.open) "1" else "0" } + s.cafe + s.pool; val o = Offset(13.6f * su, 2.8f * su); book.draw(this, "shell$open${s.theme}$night$su", i.p(0f, 0f) - o * k, 27.2f * su, 17.6f * su, k) { drawHotelShell(Iso(su, o), s, look, night) }
    if (s.pool) { for (n in 0..13) { val x = 9.75f + (n * 37 % 25) * .1f; val y = 6.8f + (n * 53 % 44) * .1f; val a = wave(t * .22f + n * .19f); if (a > 0f) { val c = i.p(x, y) + Offset(wave(t * .08f + n * .3f) * u * .15f, 0f); drawArc(Color.White, 190f, 70f, false, c, Size(u * .5f, u * .2f), a * .7f, Stroke(u * .035f, cap = StrokeCap.Round)); drawArc(Color.White, 280f, 70f, false, c + Offset(u * .34f, u * .03f), Size(u * .4f, u * .18f), a * .5f, Stroke(u * .03f, cap = StrokeCap.Round)) } } }
    // ---------- pads to open something ----------
    for (p in s.pads) { val (x, y) = PocketHotel.padAt(p.what); val r = .58f; val can = s.coins >= p.price - p.paid; val glow = if (can) .5f + .5f * wave(t * .8f) else 0f
        patch(i.p(x - r, y - r), i.p(x + r, y - r), i.p(x + r, y + r), i.p(x - r, y + r), Color(0xFF2A1650).copy(alpha = .30f)); val f = p.paid.toFloat() / p.price; if (f > 0f) patch(i.p(x - r, y + r - 2 * r * f), i.p(x + r, y + r - 2 * r * f), i.p(x + r, y + r), i.p(x - r, y + r), Color(0xFF5CC97B)); val e = r + .06f + glow * .06f; val path = Path().apply { for ((n, c) in listOf(i.p(x - e, y - e), i.p(x + e, y - e), i.p(x + e, y + e), i.p(x - e, y + e)).withIndex()) if (n == 0) moveTo(c.x, c.y) else lineTo(c.x, c.y); close() }; drawPath(path, if (can) Color(0xFFFFE27A) else Color.White, style = Stroke(u * .07f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(u * .22f, u * .13f), t * u * .25f), cap = StrokeCap.Round)) }
    // ---------- everything that stands up, from back to front ----------
    class Item(val key: Float, val draw: () -> Unit); val all = ArrayList<Item>(160); fun add(key: Float, draw: () -> Unit) { all += Item(key, draw) }
    fun wall(x: Float, y: Float, along: Boolean, real: Boolean) { val key = if (along) x + y + .25f else x + y + .25f; add(key) { if (real) piece(if (along) "wx" else "wy", x, y, if (along) .5f else .1f, if (along) .1f else .5f, .6f) { hotelWall(it, along, look) } else piece(if (along) "fx" else "fy", x, y, if (along) .5f else .1f, if (along) .1f else .5f, .6f) { hotelFence(it, along) } } }
    for (r in 0..5) { val (x, y) = PocketHotel.corner(r); val on = s.rooms[r].open; val low = r < 3
        if (on) { for (n in 0..5) { if (low) { wall(x, n * .5f, false, true); if (r == 2 || !s.rooms[r + 1].open) wall(x + 3, n * .5f, false, true) } else { wall(n * .5f, y, true, true); if (r == 5 || !s.rooms[r + 1].open) wall(n * .5f, y + 3, true, true) }; if (n !in 2..3) if (low) wall(x + n * .5f, 3f, true, true) else wall(3f, y + n * .5f, false, true) }
            val room = s.rooms[r]; val guest = s.guests.firstOrNull { it.room == r && it.act == PocketHotel.SLEEP }; val cover = look.covers[r]; val messy = room.mess == 2
            add(x + y + 2.05f) { piece("bed$r$messy${guest != null}${room.stars}", x + if (low) .5f else 0f, y + if (low) 0f else .5f, 2f, 2f, 1.3f) { hotelBed(it, !low, cover, look, messy, guest != null, room.stars) }
                if (guest != null) { val p = Folk[guest.who]; hotelSleeper(if (low) i.p(x + 1.25f, .50f, .56f) else i.p(.50f, y + 1.25f, .56f), u * .25f, p, t + guest.id * .37f, ink) } }
            add(x + y + 2.1f) { piece("stand${room.stars}", x + if (low) 2.1f else .05f, y + if (low) .05f else 2.1f, .5f, .5f, 1.1f) { hotelStand(it, look, night, room.stars) } }
            if (messy) add(x + y + 3.4f) { hotelMess(i, x + 1.7f, y + 2.2f, r, room.part) }
            if (room.tip > 0) add(x + y + 4.2f) { val c = i.p(x + if (low) 2.6f else 1.3f, y + if (low) 1.3f else 2.6f); for (n in 0..minOf(4, room.tip / 3)) drawCoin(c + Offset((n % 2) * u * .16f - u * .08f, -n * u * .07f), u * .15f) }
        } else { for (n in 0..5) if (low) wall(x + n * .5f, 3f, true, false) else wall(3f, y + n * .5f, false, false); add(x + y + 3f) { piece("crates${r % 2}", x, y, 3f, 3f, 1.4f) { hotelCrates(it, r) } } } }
    if (s.cafe) { add(1.1f) { piece("counter", 0f, 0f, 3f, 1.2f, 1.7f) { hotelCounter(it, look) } }; PocketHotel.Seats.forEachIndexed { n, (x, y) -> add(x + y - .3f) { piece("chair", x, y, .6f, .6f, .9f) { hotelChair(it, look) } }; add(x + y + .55f) { piece("table", x + .25f, y - .25f, .6f, .6f, .9f) { hotelTable(it, look) }; if (s.guests.any { it.seat == n && it.act == PocketHotel.DRINK }) hotelCup(i.p(x + .5f, y, .58f), u * .14f, t) } } } else for (n in 0..7) { wall(n * .5f, 4f, true, false); if (!s.rooms[0].open) wall(4f, n * .5f, false, false) }
    if (s.pool) { add(16f) { piece("shelf", 10.5f, 5f, 1f, .5f, 1.1f) { hotelShelf(it, look) } }; PocketHotel.Beds.forEachIndexed { n, (x, y) -> add(x + y - .35f) { piece("sun$n", x - .1f, y - .1f, .6f, .5f, .7f) { hotelSunbed(it, n) } } }; for (n in 0..1) add(8.35f + 8f + n * 1.5f) { hotelParasol(i.p(8.35f, 8f + n * 1.5f), u, listOf(Color(0xFFFF7F6B), Color(0xFF3DB8E2))[n]) } } else { for (n in 0..7) wall(9f + n * .5f, 11.5f, true, false); for (n in 0..9) wall(9f, 6.5f + n * .5f, false, false) }
    for (n in 0..4) add(5.5f + n * .5f + 6.35f) { piece("desk$n", 5.5f + n * .5f, 6f, .6f, .6f, 1.5f) { hotelDesk(it, n, look) } }
    for ((n, c) in listOf(5f to 12.5f, 8.5f to 12.5f).withIndex()) add(c.first + c.second + .4f) { piece("plant$n", c.first, c.second, .5f, .5f, 1.5f) { hotelPlant(it, n) } }; add(23.4f) { piece("sofa", 10.5f, 12f, 2f, .6f, .9f) { hotelSofa(it, look) } }; add(20.2f) { piece("gate", 0f, 0f, 13f, 13f, 2f) { hotelGate(it, look, night) } }
    for (n in 0..25) { val x = n * .5f; if (x < 5.7f || x > 8.1f) wall(x, 13f, true, true); wall(13f, x, false, true) }
    // ---------- people ----------
    for (g in s.guests) { val p = Folk[g.who]; when (g.act) { PocketHotel.SLEEP -> {}
        PocketHotel.SWIM -> { val q = t * .10f + g.seat * .33f; add(40f) { }; val x = 11f + .95f * wave(q); val y = 9f + 1.9f * wave(q * .7f + .2f); add(x + y) { hotelSwimmer(i, x, y, p, t, g.seat, wave(q + .25f) < 0f) } }
        PocketHotel.THIRSTY, PocketHotel.DRINK -> add(g.x + g.y) { drawPerson(i.p(g.x, g.y, .16f), u * 1.3f, p, t, hands = if (g.act == PocketHotel.DRINK && wave(t * .3f) > 0f) 1 else 0, floor = false, blink = (t + g.id) % 3.3f < .12f) }
        else -> add(g.x + g.y) { val c = i.p(g.x, g.y); val bags = g.act <= PocketHotel.TO_ROOM || (g.act == PocketHotel.LEAVE); if (bags && g.back) hotelCase(c + Offset((if (g.left) -1 else 1) * u * .30f, -u * .02f), u, g.id); drawPerson(c, u * 1.3f, p, g.walk, g.moving, g.back, g.left, hands = if (g.act == PocketHotel.LEAVE && g.id % 2 == 0) 2 else 0, blink = (t + g.id) % 3.3f < .12f); if (bags && !g.back) hotelCase(c + Offset((if (g.left) -1 else 1) * u * .30f, u * .03f), u, g.id) } } }
    for (w in s.workers) add(w.x + w.y) { val c = i.p(w.x, w.y); val busy = !w.moving && (w.job == 2 && w.aim >= 0 || w.job == 0 && PocketHotel.roomAt(w.x, w.y).let { it >= 0 && s.rooms[it].mess == 2 }); if (w.job == 0) { drawOval(Color(0xFFFFE27A), c - Offset(u * .42f, u * .21f), Size(u * .84f, u * .42f), .55f); drawOval(Color.White, c - Offset(u * .42f, u * .21f), Size(u * .84f, u * .42f), .9f, Stroke(u * .05f)) }
        val still = !w.moving && w.job == 1; drawPerson(c, u * 1.35f, Helpers[w.job], if (busy) t * 1.5f else w.walk, w.moving, if (still) false else w.back, w.left, hands = if (w.count > 0 || busy) 1 else 0, blink = (t + w.job) % 3.7f < .12f)
        val side = if (w.left) -1f else 1f; if (busy) { val a = c + Offset(side * u * (.34f + .16f * wave(t * 1.4f)), -u * .02f); val b = c + Offset(side * u * .22f, -u * .95f); stick(b, a, u * .05f, Color(0xFFB98253)); poly(Color(0xFFF2C14E), a + Offset(-u * .07f, -u * .10f), a + Offset(u * .07f, -u * .10f), a + Offset(u * .17f, u * .09f), a + Offset(-u * .17f, u * .09f)) }
        if (w.count > 0 && (!w.back || w.moving)) for (n in 0 until w.count) { val a = c + Offset(side * u * .24f, -u * (.56f + n * if (w.held == PocketHotel.COFFEE) .20f else .17f)); if (w.held == PocketHotel.COFFEE) hotelCup(a, u * .13f, if (n == w.count - 1) t else 0f) else hotelTowel(a, u * .17f, listOf(Color(0xFF6CC6E8), Color(0xFFFF9CB4), Color(0xFFFFD66B))[n % 3]) } }
    all.sortBy { it.key }; all.forEach { it.draw() }
    garden(true)
    // Taxis stop at the carpet, other cars drive by on the far side of the street.
    run { val q = t % 24f; val x = when { q < 5f -> -16f + 21.2f * (1f - (1f - q / 5f) * (1f - q / 5f)); q < 8f -> 5.2f; else -> 5.2f + (q - 8f) * (q - 8f) * .55f }; if (x < 40f) drawHotelCar(i, x, 17.05f, Color(0xFFFFC83D), true, night); val v = (t + 9f) % 17f; drawHotelCar(i, -18f + v * 3.4f, 18.55f, listOf(Color(0xFFE85D5D), Color(0xFF4FA3DE), Color(0xFF5FBF8A))[((t + 9f) / 17f).toInt() % 3], false, night) }
    // At night it is dark outside, and indoors the lamps are on.
    if (night) { val house = Path().apply { listOf(i.p(0f, 0f, 1.95f), i.p(13f, 0f, 1.95f), i.p(13f, 0f), i.p(13f, 13f), i.p(0f, 13f), i.p(0f, 13f, 1.95f), i.p(0f, 0f, 1.95f)).forEachIndexed { n, c -> if (n == 0) moveTo(c.x, c.y) else lineTo(c.x, c.y) }; close() }
        clipPath(house, ClipOp.Difference) { nightVeil() }; drawPath(house, Color(0xFFD9C6DE), blendMode = BlendMode.Multiply); fun lamp(c: Offset, r: Float, a: Float, col: Color = Color(0xFFFFC766)) = drawOval(com.topgames.ui.SafeBrush.radialGradient(listOf(col.copy(alpha = a), col.copy(alpha = a * .35f), Color.Transparent), c, r), c - Offset(r, r), Size(r * 2, r * 2), blendMode = BlendMode.Overlay)
        lamp(i.p(6.75f, 6.2f, 1f), u * 3.6f, .55f)
        for (r in 0..5) if (s.rooms[r].open) { val (x, y) = PocketHotel.corner(r); lamp(i.p(x + if (r < 3) 2.35f else .35f, y + if (r < 3) .3f else 2.35f, .7f), u * 2.2f, .75f) }
        if (s.cafe) lamp(i.p(1.6f, 1.2f, .9f), u * 2.8f, .6f); if (s.pool) lampGlow(i.p(11f, 9f), u * 2.6f, .22f, Color(0xFF8CEBFF)); for (x in floatArrayOf(5.85f, 8.15f)) lampGlow(i.p(x, 13f, 1.5f), u * 1.3f, .6f) }
    // ---------- signs over heads ----------
    if (goal[0] >= 0f && t - goal[2] < 2.5f && s.workers[0].path.isNotEmpty()) { val q = (t - goal[2]) * 1.6f % 1f; val c = i.p(goal[0], goal[1]); drawOval(Color.White, c - Offset(u * (.2f + q * .4f), u * (.1f + q * .2f)), Size(u * (.4f + q * .8f), u * (.2f + q * .4f)), 1f - q, Stroke(u * .06f)) }
    fun ring(c: Offset, f: Float, color: Color = Color(0xFF5CC97B)) { val r = maxOf(u * .34f, 12f * dp); drawCircle(Color.White, r, c); drawArc(color, -90f, 360f * f.coerceIn(0f, 1f), true, c - Offset(r * .8f, r * .8f), Size(r * 1.6f, r * 1.6f)) }
    val bob = wave(t * .55f) * u * .05f; val br = maxOf(u * .42f, 14f * dp)
    if (s.desk > 0f) ring(i.p(6.75f, 6.2f, 2.0f), s.desk / 1.1f) else s.guests.firstOrNull { it.act == PocketHotel.WAIT && it.y < 7.3f }?.let { g -> val c = i.p(g.x, g.y, 1.65f) + Offset(0f, bob); bubble(c, br); val kx = c + Offset(-br * .30f, 0f); drawCircle(Color(0xFFE9A92E), br * .26f, kx, style = Stroke(br * .16f)); drawLine(Color(0xFFE9A92E), kx + Offset(br * .26f, 0f), c + Offset(br * .58f, 0f), br * .16f, StrokeCap.Round); for (q in floatArrayOf(.36f, .55f)) drawLine(Color(0xFFE9A92E), c + Offset(br * q, 0f), c + Offset(br * q, br * .24f), br * .14f, StrokeCap.Round) }
    for (g in s.guests) if (g.act == PocketHotel.THIRSTY || g.act == PocketHotel.TOWEL) { val c = i.p(g.x, g.y, 1.75f) + Offset(0f, bob); bubble(c, br); if (g.act == PocketHotel.THIRSTY) hotelCup(c + Offset(0f, br * .34f), br * .42f, 0f) else hotelTowel(c + Offset(0f, br * .22f), br * .50f) }
    for (r in 0..5) { val room = s.rooms[r]; if (room.open && room.mess == 2) { val (x, y) = PocketHotel.middle(r); val c = i.p(x - .9f, y - .9f, 1.25f) + Offset(0f, bob); if (room.part > 0f) ring(c, room.part) else { bubble(c, br); stick(c + Offset(br * .30f, -br * .5f), c + Offset(-br * .08f, br * .08f), br * .12f, Color(0xFFB98253)); poly(Color(0xFFF2B53E), c + Offset(-br * .20f, -br * .10f), c + Offset(br * .10f, br * .18f), c + Offset(-br * .18f, br * .56f), c + Offset(-br * .52f, br * .20f)) } } }
    for (p in s.pads) { val (x, y) = PocketHotel.padAt(p.what); val c = i.p(x, y, .06f); val left = p.price - p.paid; val words = grouped(left); val fs = maxOf(u * .34f, 12f * dp); val w = fs * (1.5f + words.length * .62f); drawCoin(c + Offset(-w / 2 + fs * .5f, 0f), fs * .52f); worldText(ink, words, c + Offset(fs * .55f, 0f), fs * 1.1f, if (s.coins >= left) Color(0xFFFFF0A0) else Color.White); val nm = PocketHotel.padName(p.what); val ns = maxOf(u * .28f, 13f * dp); val nw = nm.length * ns * .58f + ns * 1.2f; val at = i.p(x, y, .95f).let { Offset(it.x.coerceIn(nw / 2 + 6f * dp, maxOf(nw / 2 + 6f * dp, size.width - nw / 2 - 6f * dp)), it.y) }; drawRoundRect(Color(0xFF2A1650).copy(alpha = .22f), at - Offset(nw / 2, ns * .78f - 2f * dp), Size(nw, ns * 1.6f), CornerRadius(ns * .8f)); drawRoundRect(Color(0xFFFFF6E8), at - Offset(nw / 2, ns * .8f), Size(nw, ns * 1.6f), CornerRadius(ns * .8f)); worldText(ink, nm, at, ns, Color(0xFF3F1B45), null) }
    PocketHotel.wish(s)?.let { (what, x, y) -> val b = s.workers[0]; if (hypot(b.x - x, b.y - y) > .9f) { val c = i.p(x, y, if (what == "pad") 1.5f else .5f); val m = 26f * dp
        if (c.x < m || c.x > size.width - m || c.y < m * 1.4f || c.y > size.height - m) { val q = Offset(c.x.coerceIn(m, size.width - m), c.y.coerceIn(m * 1.6f, size.height - m)); val d = (c - q).let { if (it.getDistance() < 1f) Offset(0f, -1f) else it / it.getDistance() }; val n = Offset(-d.y, d.x); val a = q + d * (6f * dp * wave(t * .9f)); drawCircle(Color.White, 20f * dp, a); drawCircle(Color(0xFFE0455A), 17f * dp, a); poly(Color.White, a + d * (10f * dp), a - d * (5f * dp) + n * (8f * dp), a - d * (5f * dp) - n * (8f * dp)) }
        else if (arrow) { val a = c - Offset(0f, u * (.55f + .16f * abs(wave(t * .6f)))); for ((g, q) in listOf(1.22f to Color(0xFF7A3E8E), 1f to Color(0xFFFFD45E))) { drawRoundRect(q, a + Offset(-u * .12f * g, -u * .62f - u * .05f * (g - 1) * 5), Size(u * .24f * g, u * .46f), CornerRadius(u * .06f)); poly(q, a + Offset(-u * .30f * g, -u * .26f - u * .05f * (g - 1) * 3), a + Offset(u * .30f * g, -u * .26f - u * .05f * (g - 1) * 3), a + Offset(0f, u * .08f * g)) } } } }
}

// ==================== COVER AND GUIDE ====================

internal fun DrawScope.drawHotelCover(@Suppress("UNUSED_PARAMETER") ink: TextMeasurer) {
    val z = minOf(size.width * .86f, size.height * .86f); val u = z * .155f; val i = Iso(u, Offset(size.width * .5f, size.height * .5f - u * .55f)); val look = HotelLooks[2]; val night = Look.dark
    isoBox(i, 0f, 0f, -.4f, 3f, 3f, .4f, look.low.dim(.15f)); patch(i.p(0f, 0f), i.p(3f, 0f), i.p(3f, 3f), i.p(0f, 3f), look.wood.warm(.5f)); for (k in 1..11) drawLine(look.wood.warm(.1f), i.p(0f, k * .25f), i.p(3f, k * .25f), u * .02f, alpha = .5f)
    val l = i.left(0f, 0f); val r = i.right(0f, 3f); patch(l.at(0f, 0f), l.at(3f, 0f), l.at(3f, 1.9f), l.at(0f, 1.9f), Color(0xFFCDB9F0)); patch(r.at(0f, 0f), r.at(3f, 0f), r.at(3f, 1.9f), r.at(0f, 1.9f), Color(0xFFAE99DC)); for (k in 0..7) patch(l.at(.1f + k * .38f, 0f), l.at(.24f + k * .38f, 0f), l.at(.24f + k * .38f, 1.9f), l.at(.1f + k * .38f, 1.9f), Color.White.copy(alpha = .18f), 0f)
    patch(i.p(-.14f, -.14f, 1.9f), i.p(3f, -.14f, 1.9f), i.p(3f, 0f, 1.9f), i.p(0f, 0f, 1.9f), Color.White); patch(i.p(-.14f, -.14f, 1.9f), i.p(0f, 0f, 1.9f), i.p(0f, 3f, 1.9f), i.p(-.14f, 3f, 1.9f), Color(0xFFF1E8F5)); isoWindow(l, 2.1f, .75f, .62f, .85f, night); isoWindow(r, .5f, .75f, .9f, .85f, night)
    withTransformAt(i.p(.4f, 0f)) { hotelBed(Iso(u, it), false, Color(0xFFE0455A), look, false, true, 2) }; val p = Folk[7]; hotelSleeper(i.p(1.15f, .50f, .56f), u * .27f, p, 1.2f, ink); withTransformAt(i.p(2.15f, .05f)) { hotelStand(Iso(u, it), look, true, 3) }; withTransformAt(i.p(.2f, 2.3f)) { hotelPlant(Iso(u, it), 0) }; drawPerson(i.p(2.35f, 2.15f), u * 1.75f, Boss, hands = 2, left = true); hotelCase(i.p(1.35f, 2.75f), u * 1.1f, 1)
}
private inline fun withTransformAt(o: Offset, paint: (Offset) -> Unit) = paint(o)
private fun DrawScope.guideRoom(u: Float, o: Offset): Iso { val i = Iso(u, o); val look = HotelLooks[0]; isoBox(i, 0f, 0f, -.2f, 4f, 3f, .2f, look.low.dim(.1f)); patch(i.p(0f, 0f), i.p(4f, 0f), i.p(4f, 3f), i.p(0f, 3f), look.floorA); for (x in 0..3) for (y in 0..2) if ((x + y) % 2 == 0) patch(i.p(x.toFloat(), y.toFloat()), i.p(x + 1f, y.toFloat()), i.p(x + 1f, y + 1f), i.p(x.toFloat(), y + 1f), look.floorB); return i }

internal val PocketHotelGuide = pausing(listOf(
    GuidePage("Welcome your guests", "Drag anywhere to walk, or tap a place. Stand behind the desk to give out the keys.", 4f) { t, _ ->
        val u = minOf(size.width / 7.6f, size.height / 5.6f); val i = guideRoom(u, Offset(size.width * .46f, size.height * .26f)); val x = 3.6f - 1.9f * soft(t, .4f, 1.4f); val go = soft(t, 2.7f, 3.9f)
        drawPerson(i.p(x, .55f), u * 1.5f, Boss, t * 2f, t in .4f..1.4f, left = true); for (n in 0..4) hotelDesk(Iso(u, i.p(.6f + n * .5f, 1.0f)), n, HotelLooks[0]); drawPerson(i.p(1.6f + go * 3f, 2.2f), u * 1.4f, Folk[2], t * 2f, go > 0f && go < 1f, go == 0f); hotelCase(i.p(2.0f + go * 3f, 2.3f), u, 0); if (t in 1.5f..2.6f) { val c = i.p(1.7f, 1.2f, 2.0f); drawCircle(Color.White, u * .36f, c); drawArc(Color(0xFF5CC97B), -90f, 360f * ((t - 1.5f) / 1.1f), true, c - Offset(u * .29f, u * .29f), Size(u * .58f, u * .58f)) }; if (t > 2.6f) { val q = soft(t, 2.6f, 3.5f); drawCoin(i.p(1.7f, 1.2f, 1.2f + q), u * .28f) } },
    GuidePage("Tidy up the rooms", "After a nap the room needs a sweep. Just stand in it, and a tip is waiting for you too.", 4f) { t, _ ->
        val u = minOf(size.width / 7.6f, size.height / 5.6f); val i = guideRoom(u, Offset(size.width * .46f, size.height * .26f)); val done = t > 2.9f; hotelBed(Iso(u, i.p(.5f, 0f)), false, Color(0xFFFF8F78), HotelLooks[0], !done, false, 1); hotelStand(Iso(u, i.p(2.2f, .05f)), HotelLooks[0], false, 1); if (!done) hotelMess(i, 1.9f, 2.2f, 0, ((t - 1.4f) / 1.5f).coerceIn(0f, .99f)); val x = 4f - 1.4f * soft(t, .4f, 1.3f); val c = i.p(x, 1.7f); drawPerson(c, u * 1.5f, Boss, t * 2f, t in .4f..1.3f, left = true, hands = if (t in 1.4f..2.9f) 1 else if (done) 3 else 0)
        if (t in 1.4f..2.9f) { val a = c + Offset(-u * (.40f + .18f * wave(t * 1.4f)), 0f); stick(c + Offset(-u * .25f, -u * 1.1f), a, u * .06f, Color(0xFFB98253)); poly(Color(0xFFF2C14E), a + Offset(-u * .08f, -u * .12f), a + Offset(u * .08f, -u * .12f), a + Offset(u * .2f, u * .1f), a + Offset(-u * .2f, u * .1f)) }; if (done) for (k in 0..4) star(i.p(.6f + k * .5f, .8f + k % 2, .8f + .3f * soft(t, 2.9f, 3.6f)), u * .13f, Color(0xFFFFE27A)) },
    GuidePage("Coffee and towels", "Walk past the coffee machine to pick up cups, then carry them to whoever is waiting.", 4f) { t, _ ->
        val u = minOf(size.width / 7.6f, size.height / 5.6f); val i = guideRoom(u, Offset(size.width * .46f, size.height * .26f)); hotelCounter(Iso(u, i.p(-.3f, 0f)), HotelLooks[0]); val q = soft(t, 1.3f, 2.4f); val n = if (t < .5f) 0 else if (t < .9f) 1 else if (t < 2.6f) 2 else 1; val c = i.p(1.2f + 1.0f * q, 1.45f + .25f * q); val g = i.p(3.3f, 1.6f, .1f); hotelChair(Iso(u, i.p(3.3f, 1.6f)), HotelLooks[0]); drawPerson(g, u * 1.35f, Folk[1], t, hands = if (t > 2.8f) 1 else 0, left = true, floor = false); hotelTable(Iso(u, i.p(3.45f, 1.75f)), HotelLooks[0]); drawPerson(c, u * 1.5f, Boss, t * 2f, t in 1.3f..2.4f, hands = 1); for (k in 0 until n) hotelCup(c + Offset(u * .28f, -u * (.64f + k * .22f)), u * .15f, t); if (t > 2.6f) hotelCup(i.p(3.7f, 2.0f, .58f), u * .16f, t); if (t < 2.6f) { val b = i.p(3.3f, 1.6f, 1.9f); bubble(b, u * .42f); hotelCup(b + Offset(0f, u * .14f), u * .17f, 0f) } else drawHeart(i.p(3.3f, 1.6f, 1.8f + .3f * soft(t, 2.6f, 3.6f)), u * .22f) },
    GuidePage("Open something new", "Stand on a marked place to pay for it: more rooms, a café, a pool, and helpers who work for you.", 4f) { t, ink ->
        val u = minOf(size.width / 7.6f, size.height / 5.6f); val i = guideRoom(u, Offset(size.width * .46f, size.height * .26f)); val f = ((t - 1.2f) / 1.1f).coerceIn(0f, 1f); val open = f >= 1f; val x = 2f; val y = 1.7f
        if (!open) { patch(i.p(1.2f, .9f), i.p(2.8f, .9f), i.p(2.8f, 2.5f), i.p(1.2f, 2.5f), Color(0xFF2A1650).copy(alpha = .3f)); patch(i.p(1.2f, 2.5f - 1.6f * f), i.p(2.8f, 2.5f - 1.6f * f), i.p(2.8f, 2.5f), i.p(1.2f, 2.5f), Color(0xFF5CC97B)); drawCoin(i.p(x, y) - Offset(u * .4f, 0f), u * .24f); worldText(ink, "${(40 * (1 - f)).toInt()}", i.p(x, y) + Offset(u * .25f, 0f), u * .42f) } else { val k = soft(t, 2.3f, 2.6f); for (n in 0..5) star(i.p(.6f + n * .6f, 1f + n % 2 * 1.2f, .6f + k), u * .14f * (1f - soft(t, 2.8f, 3.6f)), Color(0xFFFFE27A)); drawPerson(i.p(3.0f, 1.5f), u * 1.45f * k, Helpers[2], t, hands = 2, left = true) }
        drawPerson(i.p(4f - 2.0f * soft(t, .2f, 1.1f), 1.7f), u * 1.5f, Boss, t * 2f, t in .2f..1.1f, left = true, hands = if (open) 3 else 0); if (!open && f > 0f) for (k in 0..2) { val q = (t * 2.4f + k / 3f) % 1f; drawCoin(i.p(x, y, .9f * (1 - q)), u * .16f) } }
))
