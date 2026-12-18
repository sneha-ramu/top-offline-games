package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/*
 * Court Tennis: a broadcast view from high behind the near baseline. Grass, clay and hard courts in a full stadium, by day or
 * under floodlights. Players run to the ball by themselves; you swing with a swipe as the ring closes.
 */

private const val TennisPi = PI.toFloat()
private val TennisBlue = Color(0xFF2F6FE0)
private val TennisRed = Color(0xFFE0533A)
private val TennisBall = Color(0xFFDDF24A)
private val TennisKits = listOf(
    Kit(Color(0xFF2F6FE0), trousers = Color.White, trim = Color.White, skin = Color(0xFFEDBE98), hair = Color(0xFF3A2416), hat = Hat.NONE, shorts = true, socks = Color.White, shoes = Color.White),
    Kit(Color(0xFFE0533A), trousers = Color(0xFF26262C), trim = Color(0xFFFFE27A), skin = Color(0xFFB57A52), hair = Color(0xFF15110F), hat = Hat.CAP, hatColour = Color.White, shorts = true, socks = Color.White, shoes = Color.White)
)
private val TennisUmpire = Kit(Color(0xFF233356), trousers = Color(0xFF2A2A30), trim = Color(0xFFE9D9A6), skin = Color(0xFFD9A27A), hair = Color(0xFF8A8A8A), hat = Hat.SUNHAT, hatColour = Color(0xFFF4F1E8), sleeves = true)
private val TennisWords = listOf("Court Tennis", "Fair play", "Quiet please", "Top spin", "Love all", "Match point")
private val TennisVenues = listOf("Meadow Open", "Terracotta Cup", "Harbour Hard Court")

private var tennisStandsCache: Pair<TextMeasurer, Sport5Stadium>? = null
/** The stands are heavy to make (pictures of the crowd), so one set is kept for each text measurer. */
private fun tennisStands(ink: TextMeasurer): Sport5Stadium = tennisStandsCache?.takeIf { it.first === ink }?.second
    ?: Sport5Stadium(boxBays(17f, -25f, 25f), listOf(V3(-21f, 0f, 28f), V3(21f, 0f, 28f), V3(-21f, 0f, -28f), V3(21f, 0f, -28f)), listOf(TennisBlue, TennisRed, Color(0xFFF3F0E8)), TennisWords, ink, 30f, .8f).also { tennisStandsCache = ink to it }

private class TennisScene(var rally: TennisRally, ink: TextMeasurer) {
    val cam = SportCamera(); val man = CameraMan(V3(0f, 7.8f, -22.5f), V3(0f, 0f, 3f), .6f); var clock = 0f; var started = 0f
    val stands = tennisStands(ink)
    val motes = Motes(90); var shout = ""; var shoutAt = -9f; var shoutColour = Color.White; var call = ""; var joy = 0f
    val words = arrayOf("", ""); val wordsAt = arrayOf(-9f, -9f); val wordsColour = arrayOf(Color.White, Color.White)
    val swipes = HashMap<PointerId, MutableList<Pair<Long, Offset>>>(); val marks = ArrayList<Triple<Float, Float, Float>>()
    val trail = ArrayList<V3>(); var told = false; var bot: TennisBot? = null
    fun say(who: Int, text: String, col: Color) { words[who] = text; wordsAt[who] = clock; wordsColour[who] = col }
}

@Composable
internal fun TennisGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val mode = boardMode(game.id, state)
    key(mode) { TennisMatch(game, state, store, mode) }
}

@Composable
private fun TennisMatch(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, mode: BoardMode) {
    val endless = mode == BoardMode.ENDLESS; val two = mode == BoardMode.FRIENDS; val slot = mode.slot(game.id)
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<TennisState>(store, slot, session) { it.two == two && it.endless == (endless && !two) && (two || endless || it.level == level) }
    var now by remember(session) { mutableStateOf(saved ?: Tennis.new(level, Random.nextInt(1, 1_000_000), endless && !two, two)) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, slot, session, inProgress = !finished) { now }
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer(); val sparks = remember(session) { Sparks() }
    val header = BotSkillLevel.fromId(state.config.botSkillId).ordinal
    fun strength() = now.level + if (endless) now.sets[0] else 0
    fun k() = (Tennis.skill(strength()) + (header - 1) * .12f).coerceIn(0f, 1f)
    fun speeds(): FloatArray = floatArrayOf(6.0f, if (two) 6.0f else TennisBot(1, k(), 1).speed)
    fun rally(s: TennisState) = TennisRally(s.serving, s.deuce, s.second, Tennis.surface(s), Random.nextInt(), speeds())
    val scene = remember(session) { TennisScene(rally(now), ink) }
    val clock = remember(session) { SportClock(Tennis.DT) }
    var cheer by remember(session) { mutableStateOf<String?>(null) }
    var nextAt by remember(session) { mutableStateOf(-1f) }
    var waitServe by remember(session) { mutableStateOf(-1) }
    val latest by rememberUpdatedState(now)
    fun name(who: Int) = if (two) (if (who == 0) "Blue" else "Red") else if (who == 0) "You" else "Computer"
    val names = listOf(name(0), name(1))
    val surface = Tennis.surface(now)
    val goalLine = when {
        two -> "Two players · ${surface.title} · First to ${now.setTo} games"
        endless -> "Endless · ${surface.title} · Set after set"
        else -> "Level ${now.level} · ${TennisVenues[now.surface]} · Win a set to ${now.setTo}"
    }
    val intro = when {
        two -> "Blue swipes low on the screen, Red high"
        endless -> "Endless: win set after set"
        else -> "Level ${now.level} · Win the set, first to ${now.setTo} games"
    }

    fun newRally() {
        val s = latest; scene.rally = rally(s); scene.bot = if (two) null else TennisBot(1, k(), Random.nextInt()); scene.trail.clear(); scene.told = false; nextAt = -1f
    }
    LaunchedEffect(session) { if (now.setWinner >= 0 && (two || endless)) { now = Tennis.nextSet(now, Random.nextInt(1, 1_000_000)); newRally() } else if (scene.bot == null && !two) scene.bot = TennisBot(1, k(), Random.nextInt()) }

    fun setOver(s: TennisState) {
        val w = s.setWinner
        if (two || endless) {
            scope.launch {
                delay(900); cheer = if (two) "${name(w)} wins the set!" else if (w == 0) "Set won!" else "Set to the computer"
                if (w == 0 || two) { store.playEffect(FoleyEffect.SUGAR_WIN); for (i in 0..5) sparks.burst(Offset(140f + i * 120f, 420f), listOf(TennisBall, TennisBlue, Color.White)[i % 3], 70f, 12) }
                delay(2000); cheer = null
                val n = Tennis.nextSet(latest, Random.nextInt(1, 1_000_000)); if (endless && w == 0) store.updateVaultBestScore(game, n.sets[0]); now = n; newRally(); scene.started = scene.clock
            }
        } else {
            finished = true
            scope.launch {
                delay(1500)
                if (w == 0) store.recordVaultWin(game, 100 + (s.games[0] - s.games[1]) * 30 + level * 10, "Set won!", Tennis.stars(s))
                else store.recordVaultLoss(game, "Set to the computer", "Swipe as the ring closes, and aim away from the computer")
            }
        }
    }

    /** The point is decided the moment the ball says so; the words and the next serve follow. */
    fun pointOver(r: TennisRally) {
        val c = scene; c.told = true; val s0 = latest
        if (r.fault) {
            now = s0.copy(second = true); c.shout = "Fault"; c.shoutAt = c.clock; c.shoutColour = Color(0xFFFFE27A); c.call = "Second serve"
            store.playClip("crowd_ooh.wav", gain = .18f); nextAt = c.clock + 1.5f; return
        }
        val by = r.winner; val s = Tennis.point(s0, by); now = s
        val mine = two || by == 0
        c.shout = when (r.why) { TennisWhy.ACE -> "Ace!"; TennisWhy.DOUBLE -> "Double fault"; TennisWhy.OUT -> "Out"; TennisWhy.NET -> "Net"; TennisWhy.WINNER -> if (r.hits > 1) "Winner!" else "Point"; else -> "Point" }
        c.shoutAt = c.clock; c.shoutColour = if (two) (if (by == 0) TennisBlue.lit(.5f) else TennisRed.lit(.45f)) else if (mine) Color(0xFF9CF0B8) else Color(0xFFFFB2A0)
        val gameWon = s.games[0] + s.games[1] != s0.games[0] + s0.games[1]
        c.call = when { s.setWinner >= 0 -> "Game, set, ${names[by]}"; gameWon -> "Game, ${names[by]}  ·  ${s.games[0]}–${s.games[1]}"; else -> Tennis.call(s, names) }
        c.joy = if (mine) 1f else .25f
        store.playClip(if (mine && (r.why == TennisWhy.WINNER || r.why == TennisWhy.ACE)) "crowd_cheer.wav" else if (mine) "crowd_clap.wav" else "crowd_ooh.wav", gain = if (r.hits > 6) .6f else .35f)
        if (mine) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        if (gameWon && mine) for (i in 0..3) sparks.burst(Offset(200f + i * 160f, 300f), listOf(TennisBall, Color.White)[i % 2], 50f, 8)
        if (s.setWinner >= 0) { nextAt = -1f; setOver(s) } else nextAt = c.clock + 1.9f
    }

    fun sound(e: TennisEvent, who: Int, v: Float) {
        val r = scene.rally
        when (e) {
            TennisEvent.HIT -> { val p = r.players[who]; store.playClip(if (p.shot == TennisShot.SERVE) "tennis_serve.wav" else "tennis_hit.wav", if (p.shot == TennisShot.DROP) 3 else if (v > 30f) -1 else 0, (.35f + v * .015f).coerceAtMost(.95f))
                if (who == 0 || two) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                val q = r.lastQuality; val c = scene
                if (p.shot == TennisShot.SERVE && v > 38f) c.say(who, "${(v * 3.6f).toInt()} km/h", Color(0xFFFFE27A))
                else if (q > .9f && (who == 0 || two)) c.say(who, "Perfect!", Color(0xFFFFE27A))
                else if (q < .45f && (who == 0 || two)) c.say(who, if (p.askAt < r.time - .02f) "Early" else "Late", Color(0xFFFFC7B8))
                if (q > .9f) repeat(8) { val a = c.motes.rng.nextFloat() * 6.28f; c.motes.add(r.x, r.y, cos(a) * 1.6f, sin(a) * 1.6f, .03f, .3f, Color(0xFFFFF3A0), spin = r.z) } }
            TennisEvent.BOUNCE -> { store.playClip("tennis_bounce.wav", Random.nextInt(-1, 2), (.25f + v * .04f).coerceAtMost(.7f)); val c = scene
                c.marks += Triple(r.x, r.z, c.clock); if (c.marks.size > 7) c.marks.removeAt(0)
                val dust = when (Tennis.surface(latest)) { TennisSurface.CLAY -> Color(0xFFE3946A); TennisSurface.GRASS -> Color(0xFF9FD27A); else -> Color(0xFFCFE0F5) }
                repeat(if (Tennis.surface(latest) == TennisSurface.CLAY) 10 else 4) { val a = c.motes.rng.nextFloat() * 6.28f; c.motes.add(r.x, .05f, cos(a) * .8f, .6f + c.motes.rng.nextFloat(), .05f, .5f, dust, pull = -3f, grow = .06f, spin = r.z) } }
            TennisEvent.NET -> store.playClip("tennis_net.wav", 0, .55f)
            TennisEvent.TOSS -> store.playClip("tennis_bounce.wav", 5, .12f)
            else -> {}
        }
    }

    /** A finished swipe or tap by [who]: [dx], [dy] in pixels on the screen, [unit] one dp. */
    fun gesture(who: Int, dx: Float, dy: Float, unit: Float) {
        val r = scene.rally; if (finished || r.over || cheer != null) return
        val len = hypot(dx, dy); val tap = len < 14f * unit
        val forward = if (who == 0) -dy else dy
        val aim = if (tap) 0f else (atan2(dx, abs(forward).coerceAtLeast(1f)) / .62f).coerceIn(-1.3f, 1.3f)
        val depth = if (tap) .45f else ((len / unit - 24f) / 130f).coerceIn(0f, 1f)
        if (!r.served) {
            if (r.server != who) return
            if (!r.tossed) { r.toss(::sound); return }
            r.serve(aim, if (tap) .45f else depth, r.tossTiming(), ::sound); return
        }
        if (r.last == who) return
        r.players[who].ask(r.time, aim, depth, if (!tap && forward < 0f) TennisShot.DROP else TennisShot.DRIVE)
    }

    SportLoop(clock, !finished) { dt ->
        val c = scene; val r = c.rally; c.clock += dt; c.motes.step(dt); c.joy = (c.joy - dt * .5f).coerceAtLeast(0f)
        if (cheer == null) {
            for (who in 0..1) { if (who == 1 && !two) continue; TennisReferee.swing(r, who, ::sound) }
            c.bot?.let { b -> b.drive(r, ::sound); TennisReferee.swing(r, 1, ::sound) }
        }
        r.step(dt, ::sound)
        if (r.served && !r.over || r.over && r.time - r.endAt < 1.2f) { val b = V3(r.x, r.y, r.z); if (c.trail.isEmpty() || (c.trail.last() - b).length > .35f) { c.trail += b; if (c.trail.size > 9) c.trail.removeAt(0) } }
        if (r.over && !c.told && r.time - r.endAt > .25f) pointOver(r)
        if (nextAt > 0f && c.clock >= nextAt && !finished) newRally()
        val ws = if (!r.served && !r.tossed && (r.server == 0 || two) && c.clock - c.started > 1.2f && !r.over) r.server else -1; if (ws != waitServe) waitServe = ws
    }

    SportTable(
        top = { m, _ ->
            val s = now; val srv = s.serving
            DuoCard(m, goalLine,
                Side(names[0], "${s.games[0]}", srv == 0, TennisBlue) { TennisPoints(Tennis.shown(s, 0), srv == 0, if (two || endless) s.sets[0] else -1) },
                Side(names[1], "${s.games[1]}", srv == 1, TennisRed) { TennisPoints(Tennis.shown(s, 1), srv == 1, if (two || endless) s.sets[1] else -1) })
        },
        tools = { m, wide ->
            if (state.dailyModeActive) Spacer(m.height(1.dp))
            else ToolGrid(m, wide, { EndlessTool(it, store, game.id, endless, !finished && cheer == null) }, { FriendsTool(it, store, game.id, mode, ready = !finished && cheer == null) })
        }, slim = .55f, broad = 1.9f
    ) { _ ->
        Box(Modifier.fillMaxSize().sportFrame()) {
            Canvas(Modifier.fillMaxSize().semantics { contentDescription = "Court Tennis. Games ${now.games[0]} to ${now.games[1]}. ${Tennis.call(now, names)}. Swipe up to hit, sideways to aim, down for a drop shot" }
                .arcadeKeys { key, down ->
                    if (!down) return@arcadeKeys key in setOf(Key.Spacebar, Key.DirectionUp, Key.DirectionLeft, Key.DirectionRight, Key.DirectionDown, Key.I, Key.J, Key.K, Key.L)
                    val u = 1f
                    when (key) {
                        Key.Spacebar -> gesture(0, 0f, 0f, u); Key.DirectionUp -> gesture(0, 0f, -110f, u); Key.DirectionLeft -> gesture(0, -70f, -90f, u); Key.DirectionRight -> gesture(0, 70f, -90f, u); Key.DirectionDown -> gesture(0, 0f, 80f, u)
                        Key.K -> if (two) gesture(1, 0f, 110f, u); Key.J -> if (two) gesture(1, -70f, 90f, u); Key.L -> if (two) gesture(1, 70f, 90f, u); Key.I -> if (two) gesture(1, 0f, -80f, u)
                        else -> return@arcadeKeys false
                    }
                    true
                }
                .pointerInput(two, session) {
                    awaitPointerEventScope {
                        val owner = HashMap<PointerId, Int>()
                        while (true) {
                            val e = awaitPointerEvent()
                            for (ch in e.changes) {
                                if (ch.pressed && !ch.previousPressed) {
                                    val who = if (two && ch.position.y < size.height * .45f) 1 else 0; owner[ch.id] = who; scene.swipes[ch.id] = mutableListOf(ch.uptimeMillis to ch.position)
                                    // Touching down while serving with the ball in hand throws it up at once.
                                    val r = scene.rally; if (!r.served && r.server == who && !r.tossed && !finished && cheer == null) { r.toss(::sound); owner[ch.id] = who + 10 }
                                }
                                val o = owner[ch.id]
                                if (o != null) {
                                    val who = o % 10; val pts = scene.swipes[ch.id]
                                    if (pts != null && ch.pressed) { pts += ch.uptimeMillis to ch.position; if (pts.size > 30) pts.removeAt(1) }
                                    val start = pts?.firstOrNull()?.second ?: ch.position
                                    val d = ch.position - start; val unit = density
                                    if (ch.pressed && d.getDistance() > 170f * unit) { gesture(who, d.x, d.y, unit); owner.remove(ch.id) }
                                    else if (!ch.pressed) {
                                        // The direction a moment before the lift: a lifting finger rolls.
                                        val lift = ch.uptimeMillis; val keep = pts?.lastOrNull { lift - it.first >= 40 }?.second
                                        val dd = if (keep != null && (keep - start).getDistance() > 30f * unit) Offset(keep.x - start.x, keep.y - start.y).let { k -> val l = d.getDistance(); val kl = k.getDistance().coerceAtLeast(1f); k * (l / kl) } else d
                                        // A plain touch that only tossed the ball does nothing more.
                                        if (!(o >= 10 && dd.getDistance() < 14f * unit)) gesture(who, dd.x, dd.y, unit)
                                        owner.remove(ch.id)
                                    }
                                }
                                if (!ch.pressed) scene.swipes.remove(ch.id)
                                ch.consume()
                            }
                        }
                    }
                }) {
                clock.frame; drawTennis(scene, clock.blend, ink, two, Tennis.surface(now), clock.step)
                for (pts in scene.swipes.values) for (i in 1 until pts.size) drawLine(Color.White.copy(alpha = .55f * i / pts.size), pts[i - 1].second, pts[i].second, 7.dp.toPx() * i / pts.size, StrokeCap.Round)
                drawShout(ink, scene.shout, scene.clock - scene.shoutAt, Offset(size.width / 2, size.height * .30f), min(size.width * .13f, size.height * .085f), scene.shoutColour, 1.7f)
                val ct = scene.clock - scene.shoutAt; if (ct in .25f..2.0f && scene.call.isNotEmpty()) readableText(ink, scene.call, Offset(size.width / 2, size.height * .30f + min(size.width * .11f, size.height * .075f)), min(size.width * .055f, 20.dp.toPx()), Color.White, alpha = glide(ct, .25f, .45f) * (1f - glide(ct, 1.7f, 2.0f)))
                sport5Intro(ink, intro, scene.clock - scene.started, .11f)
            }
            SparkLayer(sparks, Modifier.fillMaxSize()); Cheer(cheer)
            if (cheer == null && !finished && waitServe >= 0)
                NotePill(if (two) "${name(waitServe)}: tap to toss, then swipe to serve" else "Tap to toss, then swipe up to serve", if (two && waitServe == 1) Alignment.TopCenter else Alignment.BottomCenter, 22.dp)
        }
    }
}

/** The points in the game being played, a ball beside the server and dots for sets won. */
@Composable
private fun TennisPoints(points: String, serving: Boolean, sets: Int) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    Text(points, Modifier.clip(CircleShape).background(Look.Ink.copy(alpha = .1f)).padding(horizontal = 9.dp, vertical = 1.dp), fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Black, maxLines = 1)
    Canvas(Modifier.size(10.dp)) { if (serving) { drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFF2FF8A), Color(0xFFB9CC24)), center - Offset(size.width * .15f, size.width * .15f), size.width * .7f), size.width / 2); drawArc(Color.White, -60f, 120f, false, Offset(-size.width * .35f, 0f), size, style = Stroke(size.width * .1f)) } }
    if (sets > 0) Canvas(Modifier.height(10.dp).width((min(sets, 6) * 12).dp)) { for (i in 0 until min(sets, 6)) drawCircle(Color(0xFFE9A91E), size.height * .38f, Offset(size.height * (.5f + i * 1.2f), size.height / 2)) }
}

// ==================== DRAWING ====================

private val tennisPath = Path()
private fun SportCamera.flat(x0: Float, z0: Float, x1: Float, z1: Float, y: Float = 0f) = ground(listOf(V3(x0, y, z0), V3(x1, y, z0), V3(x1, y, z1), V3(x0, y, z1)), tennisPath)

private fun DrawScope.drawTennis(c: TennisScene, blend: Float, ink: TextMeasurer, two: Boolean, surface: TennisSurface, dtStep: Float) {
    val r = c.rally; val night = Look.dark; val cam = c.cam
    val bx = r.px + (r.x - r.px) * blend; val by = r.py + (r.y - r.py) * blend; val bz = r.pz + (r.z - r.pz) * blend
    val tall = size.height > size.width
    val pan = (bx * .22f).coerceIn(-1.6f, 1.6f)
    val zoom = if (tall) (size.width / size.height * .98f).coerceIn(.42f, 1.1f) else (size.width / size.height * .58f).coerceIn(.62f, 1.2f)
    // Stay far enough behind the near player that they are always in the picture, even when pushed deep.
    val eyeY = if (tall) 7.6f else 7.4f; val eyeZ = min(if (tall) -20f else -21.5f, r.players[0].z - (if (tall) 9f else 9.5f)).coerceAtLeast(-24.4f)
    c.man.follow(V3(pan, eyeY, eyeZ), V3(pan * .7f, 0f, if (tall) 3.2f else 1.5f), zoom, dtStep.coerceAtMost(.05f), 2.2f); cam.mid = if (tall) .48f else .42f; c.man.set(cam, size)
    c.stands.sky(this, cam, c.clock, night)
    // The ground round the court, then the stands behind it.
    val (out, court, stripeA, stripeB) = when (surface) {
        TennisSurface.GRASS -> listOf(Color(0xFF3F8A3B), Color(0xFF4E9C45), Color(0xFF4E9C45), Color(0xFF45923F))
        TennisSurface.CLAY -> listOf(Color(0xFFB85E36), Color(0xFFC96D40), Color(0xFFC96D40), Color(0xFFC46A3D))
        TennisSurface.HARD -> listOf(Color(0xFF2E7C61), Color(0xFF2A5EA6), Color(0xFF2A5EA6), Color(0xFF2A5EA6))
    }
    fun lit(col: Color) = if (night) col.lit(-.18f) else col
    c.stands.draw(this, cam, c.clock, c.joy, night)
    cam.flat(-16.4f, -24.4f, 16.4f, 24.4f)?.let { drawPath(it, Brush.verticalGradient(listOf(lit(out).lit(.08f), lit(out)), cam.horizon, size.height)) }
    // Dark green screens behind each baseline.
    for (zz in listOf(-23.5f, 23.5f)) { val a = cam.at(V3(-16f, 2.6f, zz)); val b = cam.at(V3(16f, 0f, zz)); if (cam.sees(V3(0f, 0f, zz), 1f)) drawRect(lit(Color(0xFF1F4A33)), a, Size(b.x - a.x, b.y - a.y)) }
    if (surface == TennisSurface.HARD) cam.flat(-Tennis.DOUBLES_W, -Tennis.HALF_L, Tennis.DOUBLES_W, Tennis.HALF_L)?.let { drawPath(it, lit(court)) }
    else { val n = 12; for (i in 0 until n) { val z0 = -Tennis.HALF_L - 2f + i * (2 * Tennis.HALF_L + 4f) / n; cam.flat(-Tennis.DOUBLES_W - 1.6f, z0, Tennis.DOUBLES_W + 1.6f, z0 + (2 * Tennis.HALF_L + 4f) / n)?.let { drawPath(it, lit(if (i % 2 == 0) stripeA else stripeB)) } } }
    // Wear: bare patches behind the baselines on grass, sweeping marks on clay.
    if (surface == TennisSurface.GRASS) for (zz in listOf(-Tennis.HALF_L, Tennis.HALF_L)) for (k in 0..2) { val w = 2.6f - k * .7f; cam.flat(-w, zz - .9f - k * .2f, w, zz + .9f + k * .2f)?.let { drawPath(it, Color(0xFFC4A86A).copy(alpha = .16f + k * .09f)) } }
    if (surface == TennisSurface.CLAY) for (i in -20..20) cam.flat(i * .55f, -Tennis.HALF_L - 2f, i * .55f + .03f, Tennis.HALF_L + 2f)?.let { drawPath(it, Color.Black.copy(alpha = .035f)) }
    // Lines.
    val w = Color.White.copy(alpha = if (surface == TennisSurface.CLAY) .95f else .9f); val lw = .05f; val y0 = .005f
    for (zz in listOf(-Tennis.HALF_L, Tennis.HALF_L)) cam.line(this, V3(-Tennis.DOUBLES_W, y0, zz), V3(Tennis.DOUBLES_W, y0, zz), lw * 1.4f, w)
    for (xx in listOf(-Tennis.DOUBLES_W, Tennis.DOUBLES_W, -Tennis.HALF_W, Tennis.HALF_W)) cam.line(this, V3(xx, y0, -Tennis.HALF_L), V3(xx, y0, Tennis.HALF_L), lw, w)
    for (zz in listOf(-Tennis.SERVICE, Tennis.SERVICE)) cam.line(this, V3(-Tennis.HALF_W, y0, zz), V3(Tennis.HALF_W, y0, zz), lw, w)
    cam.line(this, V3(0f, y0, -Tennis.SERVICE), V3(0f, y0, Tennis.SERVICE), lw, w)
    for (zz in listOf(-Tennis.HALF_L, Tennis.HALF_L)) cam.line(this, V3(0f, y0, zz), V3(0f, y0, zz - .2f * kotlin.math.sign(zz)), lw, w)
    // Marks left by the ball: clay keeps them, other courts show them a moment.
    for ((mx, mz, at) in c.marks) { val age = c.clock - at; val keep = if (surface == TennisSurface.CLAY) 1f else 1f - glide(age, .5f, 1.4f); if (keep <= 0f) continue
        val g = cam.at(V3(mx, 0f, mz)); val s = cam.scale(V3(mx, 0f, mz)); drawOval((if (surface == TennisSurface.CLAY) Color(0xFF8A4425) else Color.White).copy(alpha = .45f * keep), g - Offset(s * .07f, s * .025f), Size(s * .14f, s * .05f)) }
    if (night) cam.flat(-Tennis.DOUBLES_W - 2f, -Tennis.HALF_L - 3f, Tennis.DOUBLES_W + 2f, Tennis.HALF_L + 3f)?.let { drawPath(it, com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White.copy(alpha = .12f), Color.Transparent), cam.at(V3(0f, 0f, 0f)), (cam.scale(V3(0f, 0f, 0f)) * 16f).coerceAtLeast(1f))) }
    // A soft haze towards the far end gives depth.
    drawRect(Brush.verticalGradient(listOf((if (night) Color(0xFF0B1230) else Color.White).copy(alpha = .22f), Color.Transparent), cam.horizon, cam.horizon + size.height * .25f), Offset(0f, cam.horizon), Size(size.width, size.height * .25f))
    // Where the ball came down last.
    if (r.landAt > 0f && r.time - r.landAt < 1.4f) { val g = cam.at(V3(r.landX, .01f, r.landZ)); val s = cam.scale(V3(r.landX, 0f, r.landZ)); val k = (r.time - r.landAt) / 1.4f
        drawOval((if (r.landOut && r.time - r.endAt < 2f && r.over) Color(0xFFFF6B5A) else Color.White).copy(alpha = .8f * (1f - k)), g - Offset(s * (.18f + k * .25f), s * (.06f + k * .08f)), Size(s * (.36f + k * .5f), s * (.12f + k * .16f)), style = Stroke(s * .025f)) }

    // People, net, chair and ball, far to near.
    val items = ArrayList<Pair<Float, () -> Unit>>()
    for ((i, p) in r.players.withIndex()) {
        val px = p.px + (p.x - p.px) * blend; val pz = p.pz + (p.z - p.pz) * blend; val at = V3(px, 0f, pz); val face = if (i == 0) 0f else TennisPi
        val pose = tennisPose(p, r, i, c.clock)
        items += cam.far(at) to { drawFigure(cam, at, face, pose, TennisKits[i], ink = ink, dim = if (night) .08f else 0f); drawTennisRacket(cam, at, face, pose, i) }
    }
    items += cam.far(V3(0f, .5f, 0f)) to { drawTennisNet(cam, night) }
    items += cam.far(V3(-7.6f, 1f, 0f)) to { drawUmpireChair(cam, c.clock, ink, night) }
    items += cam.far(V3(bx, by, bz)) - .06f to {
        // A streak behind a fast ball, its shadow on the court, and the ball itself drawn a little larger than life so it reads.
        if (c.trail.size > 1) for (i in 1 until c.trail.size) { val a = c.trail[i - 1]; val b = c.trail[i]; val k = i / c.trail.size.toFloat(); drawLine(Color(0xFFF6FFB8).copy(alpha = .28f * k), cam.at(a), cam.at(b), (cam.scale(b) * .05f).coerceAtLeast(2f * density) * k, StrokeCap.Round) }
        if (by > 0f) { val g = cam.at(V3(bx, 0f, bz)); val s = cam.scale(V3(bx, 0f, bz)); val k = 1f / (1f + by * .5f); drawOval(Color.Black.copy(alpha = .30f * k), g - Offset(s * .06f, s * .022f), Size(s * .12f, s * .044f)) }
        drawTennisBall(cam.at(V3(bx, by, bz)), max(cam.scale(V3(bx, by, bz)) * Tennis.R * 1.25f, 3.4f * density), c.clock)
    }
    for ((_, d) in items.sortedByDescending { it.first }) d()
    // A mote keeps its depth in [spin], which only turns it.
    c.motes.each { m -> val q = V3(m.x, m.y, m.spin); if (cam.sees(q, .5f)) drawCircle(m.color.copy(alpha = (1f - m.k) * .8f), max(cam.scale(q) * m.r, 1.2f), cam.at(q)) }
    // Words over the players: shot speed, Perfect, Early or Late.
    for (i in 0..1) { val t = c.clock - c.wordsAt[i]; if (t in 0f..1.1f && c.words[i].isNotEmpty()) { val p = r.players[i]; val o = cam.at(V3(p.x, 2.4f + t * .5f, p.z)); boardWords(ink, c.words[i], o, 15f, c.wordsColour[i], shadow = true, alpha = 1f - glide(t, .7f, 1.1f)) } }
    // The timing ring round a player about to meet the ball: it closes as the ball comes; swipe as it closes.
    for (i in 0..1) { if (i == 1 && !two) continue; val p = r.players[i]
        if (r.served && !r.over && r.last != i && r.meetIn in 0f..1.2f && !p.asked) { val (hx, hz) = r.hand(i); val o = cam.at(V3(hx, r.meetY.coerceIn(.5f, 1.4f), hz)); val k = (r.meetIn / 1.2f).coerceIn(0f, 1f); val now = r.meetIn < .3f
            drawCircle((if (now) Color(0xFFFFE27A) else Color.White).copy(alpha = .9f - .45f * k), 11.dp.toPx() + 42.dp.toPx() * k, o, style = Stroke((if (now) 3.5f else 2.2f) * density))
            if (now) boardWords(ink, "Swing!", o - Offset(0f, 24.dp.toPx()), 14f, Color(0xFFFFE27A), shadow = true) } }
}

/** The net: posts, mesh, a white tape along the top and the strap in the middle. */
private fun DrawScope.drawTennisNet(cam: SportCamera, night: Boolean) {
    val post = Tennis.DOUBLES_W + .914f; val n = 26
    val top = List(n + 1) { i -> val x = -post + 2 * post * i / n; V3(x, if (abs(x) <= 5.03f) Tennis.netHeight(x) else 1.07f, 0f) }
    val p = Path(); top.forEachIndexed { i, v -> val o = cam.at(v); if (i == 0) p.moveTo(o.x, o.y) else p.lineTo(o.x, o.y) }
    val bl = cam.at(V3(post, 0f, 0f)); val br = cam.at(V3(-post, 0f, 0f)); p.lineTo(bl.x, bl.y); p.lineTo(br.x, br.y); p.close()
    drawPath(p, Color(0xFF14161C).copy(alpha = .42f))
    for (i in 0..n * 3) { val x = -post + 2 * post * i / (n * 3); val h = if (abs(x) <= 5.03f) Tennis.netHeight(x) else 1.07f; drawLine(Color.White.copy(alpha = .10f), cam.at(V3(x, h, 0f)), cam.at(V3(x, .02f, 0f)), .8f * density) }
    for (k in 1..5) { val f = k / 6f; val q = Path(); top.forEachIndexed { i, v -> val o = cam.at(V3(v.x, v.y * f, 0f)); if (i == 0) q.moveTo(o.x, o.y) else q.lineTo(o.x, o.y) }; drawPath(q, Color.White.copy(alpha = .09f), style = Stroke(.8f * density)) }
    val tape = Path(); top.forEachIndexed { i, v -> val o = cam.at(v); if (i == 0) tape.moveTo(o.x, o.y) else tape.lineTo(o.x, o.y) }
    drawPath(tape, Color.White, style = Stroke((cam.scale(V3(0f, 1f, 0f)) * .055f).coerceAtLeast(1.6f * density)))
    cam.line(this, V3(0f, .02f, 0f), V3(0f, .914f, 0f), .05f, Color.White.copy(alpha = .9f))
    for (sx in listOf(-post, post)) { cam.line(this, V3(sx, 0f, 0f), V3(sx, 1.12f, 0f), .09f, Color(0xFF1E5A3C)); cam.line(this, V3(sx - .02f, 0f, 0f), V3(sx - .02f, 1.12f, 0f), .03f, Color(0xFF3E8A62)) }
    for (sx in listOf(-5.03f, 5.03f)) cam.line(this, V3(sx, 0f, 0f), V3(sx, 1.07f, 0f), .035f, Color(0xFFE9E4D8))
}

/** The umpire's tall chair beside the net, and the umpire on it. */
private fun DrawScope.drawUmpireChair(cam: SportCamera, t: Float, ink: TextMeasurer, night: Boolean) {
    val x = -7.6f; val wood = if (night) Color(0xFF2F4E3E) else Color(0xFF2E6B4C)
    for ((dx, dz) in listOf(-.35f to -.35f, .35f to -.35f, -.35f to .35f, .35f to .35f)) cam.line(this, V3(x + dx, 0f, dz), V3(x + dx * .7f, 1.75f, dz * .7f), .06f, wood)
    for (h in listOf(.6f, 1.2f)) cam.line(this, V3(x - .3f, h, -.3f), V3(x - .3f, h, .3f), .05f, wood.lit(.1f))
    cam.flat(x - .38f, -.38f, x + .38f, .38f, 1.75f)?.let { drawPath(it, wood.lit(.15f)) }
    cam.line(this, V3(x - .3f, 1.75f, -.3f), V3(x - .3f, 2.55f, -.3f), .05f, wood); cam.line(this, V3(x - .3f, 1.75f, .3f), V3(x - .3f, 2.55f, .3f), .05f, wood)
    val look = .35f * sin(t * .7f)
    val sit = Pose(hip = V3(0f, .55f, -.1f), lean = V3(0f, .5f, .02f), lh = V3(-.2f, .62f, .32f), rh = V3(.2f, .62f, .32f), lf = V3(-.12f, .12f, .45f), rf = V3(.12f, .12f, .45f), head = look, nod = -.05f)
    drawFigure(cam, V3(x, 1.75f, 0f), TennisPi / 2, sit, TennisUmpire, shadow = false, dim = if (night) .1f else 0f)
}

/** The ball: optic yellow felt with a white seam and light from the upper left. */
private fun DrawScope.drawTennisBall(o: Offset, r: Float, t: Float) {
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFFFD0).copy(alpha = .35f), Color.Transparent), o, r * 2.6f), r * 2.6f, o)
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(0f to Color(0xFFF7FF9E), .5f to TennisBall, 1f to Color(0xFF9DAF1C), center = o - Offset(r * .35f, r * .4f), radius = r * 1.6f), r, o)
    if (r > 4f) rotate(t * 400f % 360f, o) { drawArc(Color.White.copy(alpha = .85f), -50f, 100f, false, o - Offset(r * 1.35f, r * .7f), Size(r * 1.4f, r * 1.4f), style = Stroke(r * .14f)); drawArc(Color.White.copy(alpha = .85f), 130f, 100f, false, o + Offset(-r * .05f, -r * .7f), Size(r * 1.4f, r * 1.4f), style = Stroke(r * .14f)) }
}

/** A racket from the right hand: grip, a throat and an oval head with strings. */
private fun DrawScope.drawTennisRacket(cam: SportCamera, place: V3, facing: Float, pose: Pose, who: Int) {
    val cs = cos(facing); val sn = sin(facing); fun world(p: V3) = place + V3(p.x * cs + p.z * sn, p.y, -p.x * sn + p.z * cs)
    val hand = pose.v(11); val d = pose.v(22).let { if (it.length < .01f) V3(0f, 1f, 0f) else it.unit() }
    val grip = world(hand - d * .06f); val neck = world(hand + d * .22f); val tip = world(hand + d * .62f); if (!cam.sees(grip, .5f)) return
    val g = cam.at(grip); val n = cam.at(neck); val t = cam.at(tip); val s = cam.scale(grip)
    val frame = if (who == 0) Color(0xFF1C2A44) else Color(0xFFF2F2F2); val accent = if (who == 0) TennisBlue else TennisRed
    drawLine(Color(0xFF2B2E36), g, cam.at(world(hand + d * .12f)), max(s * .032f, 1.5f), StrokeCap.Round)
    drawLine(frame, cam.at(world(hand + d * .12f)), n, max(s * .022f, 1.2f), StrokeCap.Round)
    val mid = (n + t) / 2f; val len = (t - n).getDistance().coerceAtLeast(1f); val ang = atan2(t.y - n.y, t.x - n.x) * 57.2958f
    // How wide the head looks depends on whether its face turns to us.
    val side = V3(-d.z, 0f, d.x).let { if (it.length < .01f) V3(1f, 0f, 0f) else it.unit() }
    val across = (cam.at(world(hand + d * .42f + side * .13f)) - cam.at(world(hand + d * .42f - side * .13f))).getDistance().coerceIn(len * .25f, len * .85f)
    rotate(ang, mid) {
        drawOval(Color.White.copy(alpha = .16f), mid - Offset(len / 2, across / 2), Size(len, across))
        if (len > 10f) { for (k in 1..6) { val x = mid.x - len / 2 + len * k / 7f; drawLine(Color.White.copy(alpha = .35f), Offset(x, mid.y - across * .44f), Offset(x, mid.y + across * .44f), .6f * density) }
            for (k in 1..4) { val y = mid.y - across / 2 + across * k / 5f; drawLine(Color.White.copy(alpha = .35f), Offset(mid.x - len * .46f, y), Offset(mid.x + len * .46f, y), .6f * density) } }
        drawOval(frame, mid - Offset(len / 2, across / 2), Size(len, across), style = Stroke(max(s * .02f, 1.4f)))
        drawArc(accent, 200f, 140f, false, mid - Offset(len / 2, across / 2), Size(len, across), style = Stroke(max(s * .012f, 1f)))
    }
}

private val TennisCoil = Pose(hip = V3(0f, .82f, -.04f), lean = V3(0f, .48f, .10f), turn = .95f, hipTurn = .5f, lh = V3(-.05f, 1.12f, .40f), rh = V3(.42f, 1.05f, -.38f), lf = V3(-.24f, .07f, .14f), rf = V3(.26f, .07f, -.14f), bat = V3(.25f, .45f, -.85f), head = -.6f)
private val TennisForehand = Track(
    0f to Pose(hip = V3(0f, .84f, .02f), lean = V3(0f, .48f, .12f), turn = .05f, hipTurn = .1f, lh = V3(-.36f, 1.0f, .14f), rh = V3(.44f, .98f, .46f), lf = V3(-.22f, .07f, .20f), rf = V3(.26f, .10f, -.12f), bat = V3(.78f, .12f, .60f)),
    .14f to Pose(hip = V3(0f, .86f, .04f), lean = V3(0f, .49f, .06f), turn = -.75f, hipTurn = -.3f, lh = V3(-.34f, 1.1f, -.05f), rh = V3(-.18f, 1.5f, .30f), lf = V3(-.22f, .07f, .20f), rf = V3(.20f, .18f, -.06f), bat = V3(-.55f, .75f, -.35f), rt = -.5f),
    .45f to Pose(hip = V3(0f, .84f, 0f), lean = V3(0f, .49f, .06f), turn = -.4f, lh = V3(-.3f, 1.0f, .2f), rh = V3(.05f, 1.2f, .3f), lf = V3(-.22f, .07f, .1f), rf = V3(.22f, .07f, -.05f), bat = V3(-.3f, .8f, .4f))
)
private val TennisBackCoil = Pose(hip = V3(0f, .82f, -.04f), lean = V3(0f, .48f, .10f), turn = -1.0f, hipTurn = -.5f, lh = V3(-.38f, 1.0f, -.26f), rh = V3(-.30f, .98f, -.30f), lf = V3(-.26f, .07f, -.14f), rf = V3(.24f, .07f, .14f), bat = V3(-.3f, .5f, -.82f), head = .6f)
private val TennisBackhand = Track(
    0f to Pose(hip = V3(0f, .84f, .02f), lean = V3(0f, .48f, .12f), turn = -.05f, lh = V3(-.42f, .98f, .42f), rh = V3(-.34f, .96f, .40f), lf = V3(-.24f, .10f, -.10f), rf = V3(.20f, .07f, .22f), bat = V3(-.78f, .12f, .60f)),
    .14f to Pose(hip = V3(0f, .86f, .04f), lean = V3(0f, .49f, .06f), turn = .8f, hipTurn = .3f, lh = V3(.18f, 1.5f, .26f), rh = V3(.24f, 1.48f, .22f), lf = V3(-.20f, .18f, -.06f), rf = V3(.22f, .07f, .20f), bat = V3(.55f, .75f, -.35f), lt = -.5f),
    .45f to Pose(hip = V3(0f, .84f, 0f), lean = V3(0f, .49f, .06f), turn = .3f, lh = V3(-.1f, 1.05f, .3f), rh = V3(.05f, 1.15f, .3f), lf = V3(-.22f, .07f, .1f), rf = V3(.22f, .07f, -.05f), bat = V3(-.3f, .8f, .4f))
)
private val TennisTrophy = Pose(hip = V3(0f, .86f, -.02f), lean = V3(0f, .48f, -.10f), turn = .7f, hipTurn = .4f, lh = V3(-.10f, 2.05f, .30f), rh = V3(.30f, 1.55f, -.28f), lf = V3(-.12f, .07f, .24f), rf = V3(.22f, .10f, -.20f), bat = V3(0f, -.55f, -.84f), nod = .45f, head = -.3f)
private val TennisServe = Track(
    0f to Pose(hip = V3(0f, .95f, .10f), lean = V3(0f, .49f, .08f), turn = .1f, lh = V3(-.30f, 1.3f, .2f), rh = V3(.12f, 2.32f, .26f), lf = V3(-.12f, .20f, .30f), rf = V3(.20f, .14f, -.10f), bat = V3(0f, .95f, .30f), nod = .4f),
    .18f to Pose(hip = V3(0f, .84f, .36f), lean = V3(0f, .44f, .26f), turn = -.6f, lh = V3(-.3f, .95f, .3f), rh = V3(-.30f, .75f, .52f), lf = V3(-.12f, .07f, .42f), rf = V3(.16f, .30f, .1f), bat = V3(-.5f, -.6f, .4f), nod = -.1f, rt = -.6f),
    .5f to Pose(hip = V3(0f, .84f, .4f), lean = V3(0f, .48f, .12f), lh = V3(-.06f, 1.0f, .78f), rh = V3(.2f, .98f, .74f), lf = V3(-.24f, .07f, .42f), rf = V3(.24f, .07f, .30f), bat = V3(-.2f, .5f, .85f))
)
private val TennisReady = Pose(hip = V3(0f, .80f, -.04f), lean = V3(0f, .46f, .16f), lh = V3(-.06f, .98f, .40f), rh = V3(.20f, .95f, .36f), lf = V3(-.26f, .07f, .06f), rf = V3(.26f, .07f, .02f), bat = V3(-.25f, .5f, .83f), nod = -.08f)

/** How a player stands: ready, running, coiling as the ball comes, swinging, serving, or after the point. */
private fun tennisPose(p: TennisPlayer, r: TennisRally, who: Int, t: Float): Pose {
    if (r.over && r.time - r.endAt > .35f) { val won = r.winner == who; return if (won) Moves.cheer(t + who, who.toFloat()).with(rh = V3(.36f, 1.9f, .1f), bat = V3(0f, 1f, 0f)) else if (r.winner >= 0) Moves.sad.with(bat = V3(0f, -1f, .2f)) else TennisReady }
    val since = r.time - p.swingAt
    if (since in 0f..TennisServe.end && p.shot == TennisShot.SERVE) return TennisServe.at(since)
    if (since in 0f..TennisForehand.end) return if (p.backhand) TennisBackhand.at(since) else TennisForehand.at(since)
    if (!r.served && r.server == who) {
        if (r.tossed) { val k = glide(r.time - p.tossAt, 0f, .35f); return TennisReady.mix(TennisTrophy, k) }
        return TennisReady.with(hip = V3(0f, .86f, 0f), lean = V3(0f, .49f, .05f), lh = V3(-.12f, 1.0f, .35f), bat = V3(-.1f, .6f, .8f))
    }
    val speed = hypot(p.vx, p.vz)
    val coming = r.served && !r.over && r.last != who && r.meetIn < .7f
    val base = if (speed > .5f) Moves.run(t * (2.2f + speed * .35f) + who, (speed / 6f).coerceIn(.3f, 1f)).with(rh = V3(.32f, 1.05f, .25f), bat = V3(0f, .7f, .7f)) else TennisReady.with(hip = V3(0f, .80f + .02f * sin(t * 5f + who), -.04f))
    if (coming) return base.mix(if (p.backhand) TennisBackCoil else TennisCoil, (1f - r.meetIn / .7f).coerceIn(0f, 1f))
    return base
}

// ==================== HOW TO PLAY AND COVER ====================

/** A short point played out for the guide: the computer serves, the near player answers as [act] says. */
private fun DrawScope.tennisMoment(t: Float, ink: TextMeasurer, surface: TennisSurface, act: (TennisRally, Float) -> Unit) {
    val r = TennisRally(1, true, false, surface, 7, floatArrayOf(6f, 5.5f)); val bot = TennisBot(1, .55f, 5); var k = 0f
    val c = TennisScene(r, ink)
    while (k < t) { act(r, k); bot.drive(r); TennisReferee.swing(r, 0); TennisReferee.swing(r, 1); r.step(Tennis.DT); k += Tennis.DT
        if (r.served) { val b = V3(r.x, r.y, r.z); if (c.trail.isEmpty() || (c.trail.last() - b).length > .35f) { c.trail += b; if (c.trail.size > 9) c.trail.removeAt(0) } } }
    c.clock = t; c.man.jump(V3(0f, 8.6f, -22.8f), V3(0f, 0f, 3.2f), if (size.height > size.width) (size.width / size.height * .98f).coerceIn(.42f, 1.1f) else .9f)
    drawTennis(c, 1f, ink, false, surface, 0f)
}

internal val TennisGuide = listOf(
    GuidePage("Swipe as the ring closes", "Your player runs to the ball by itself. Swipe up just as the ring round the racket closes.", 4.2f) { t, ink ->
        tennisMoment(t, ink, TennisSurface.GRASS) { r, _ -> if (r.last == 1 && r.served && !r.players[0].asked && r.meetIn < TennisReferee.BEST + .01f && r.bounces >= 1) r.players[0].ask(r.time, 0f, .6f, TennisShot.DRIVE) }
        if (t > 1.7f && t < 2.6f) drawFinger(Offset(size.width * .5f, size.height * (.86f - .16f * glide(t, 1.8f, 2.2f))), size.height * .09f, 1f, true)
    },
    GuidePage("Aim with your swipe", "Lean the swipe left or right to send the ball there. A longer swipe hits harder and deeper.", 4.2f) { t, ink ->
        tennisMoment(t, ink, TennisSurface.CLAY) { r, _ -> if (r.last == 1 && r.served && !r.players[0].asked && r.meetIn < TennisReferee.BEST + .01f && r.bounces >= 1) r.players[0].ask(r.time, -1f, .85f, TennisShot.DRIVE) }
        if (t > 1.7f && t < 2.6f) { val k = glide(t, 1.8f, 2.2f); drawFinger(Offset(size.width * (.55f - .18f * k), size.height * (.86f - .18f * k)), size.height * .09f, 1f, true) }
    },
    GuidePage("Tap, then swipe to serve", "Tap to toss the ball up, then swipe as it reaches the top. Land it in the box across the net.", 3.6f) { t, ink ->
        val r = TennisRally(0, true, false, TennisSurface.HARD, 3, floatArrayOf(6f, 6f)); val c = TennisScene(r, ink); var k = 0f
        while (k < t) { if (k > .5f) r.toss(); if (r.tossed && r.tossTiming() >= 0f && !r.served) r.serve(.2f, .75f, 0f); r.step(Tennis.DT); k += Tennis.DT
            if (r.served) { val b = V3(r.x, r.y, r.z); if (c.trail.isEmpty() || (c.trail.last() - b).length > .35f) { c.trail += b; if (c.trail.size > 9) c.trail.removeAt(0) } } }
        c.clock = t; c.man.jump(V3(0f, 8.6f, -22.8f), V3(0f, 0f, 3.2f), if (size.height > size.width) (size.width / size.height * .98f).coerceIn(.42f, 1.1f) else .9f); drawTennis(c, 1f, ink, false, TennisSurface.HARD, 0f)
        if (t in .3f..0.7f) drawFinger(Offset(size.width * .5f, size.height * .82f), size.height * .09f, 1f, true)
        if (t in .85f..1.25f) drawFinger(Offset(size.width * .55f, size.height * (.86f - .14f * glide(t, .9f, 1.1f))), size.height * .09f, 1f, true)
    },
    GuidePage("Down for a drop shot", "Swipe down for a soft drop just over the net. Two players: Blue swipes low on the screen, Red high.", 4.2f) { t, ink ->
        tennisMoment(t, ink, TennisSurface.GRASS) { r, _ -> if (r.last == 1 && r.served && !r.players[0].asked && r.meetIn < TennisReferee.BEST + .01f && r.bounces >= 1) r.players[0].ask(r.time, .4f, .3f, TennisShot.DROP) }
        if (t > 1.7f && t < 2.6f) drawFinger(Offset(size.width * .5f, size.height * (.68f + .14f * glide(t, 1.8f, 2.2f))), size.height * .09f, 1f, true)
    }
)

internal fun DrawScope.drawTennisCover() {
    val h = min(size.width, size.height) * .9f; val c = center
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF3C7BC9), Color(0xFF1F4A8A)), c - Offset(h * .1f, h * .14f), h * .62f), h * .5f, c)
    // A court seen from above, in the circle.
    val l = c.x - h * .26f; val rr = c.x + h * .26f; val tp = c.y - h * .38f; val bt = c.y + h * .38f
    drawRect(Color(0xFF2E7C61), Offset(l - h * .05f, tp - h * .04f), Size(rr - l + h * .1f, bt - tp + h * .08f))
    for (x in listOf(l, rr, l + h * .06f, rr - h * .06f)) drawLine(Color.White.copy(alpha = .8f), Offset(x, tp), Offset(x, bt), h * .008f)
    for (y in listOf(tp, bt, c.y - h * .21f, c.y + h * .21f)) drawLine(Color.White.copy(alpha = .8f), Offset(l + (if (y == tp || y == bt) 0f else h * .06f), y), Offset(rr - (if (y == tp || y == bt) 0f else h * .06f), y), h * .008f)
    drawLine(Color.White.copy(alpha = .8f), Offset(c.x, c.y - h * .21f), Offset(c.x, c.y + h * .21f), h * .008f)
    drawLine(Color(0xFF15181F), Offset(l - h * .06f, c.y), Offset(rr + h * .06f, c.y), h * .022f); drawLine(Color.White, Offset(l - h * .06f, c.y - h * .01f), Offset(rr + h * .06f, c.y - h * .01f), h * .008f)
    // A racket leaning in from the lower right, and the ball flying off it.
    val head = c + Offset(h * .12f, h * .08f)
    drawLine(Color(0xFF2B2E36), c + Offset(h * .27f, h * .33f), c + Offset(h * .36f, h * .46f), h * .05f, StrokeCap.Round)
    drawLine(Color(0xFF1C2A44), head + Offset(h * .08f, h * .14f), c + Offset(h * .28f, h * .34f), h * .03f, StrokeCap.Round)
    rotate(-35f, head) {
        drawOval(Color.White.copy(alpha = .18f), head - Offset(h * .13f, h * .17f), Size(h * .26f, h * .34f))
        for (k in -3..3) { drawLine(Color.White.copy(alpha = .7f), head + Offset(k * h * .032f, -h * .16f), head + Offset(k * h * .032f, h * .16f), h * .004f); drawLine(Color.White.copy(alpha = .7f), head + Offset(-h * .12f, k * h * .042f), head + Offset(h * .12f, k * h * .042f), h * .004f) }
        drawOval(Color(0xFF1C2A44), head - Offset(h * .13f, h * .17f), Size(h * .26f, h * .34f), style = Stroke(h * .026f)); drawArc(TennisBlue, 200f, 140f, false, head - Offset(h * .13f, h * .17f), Size(h * .26f, h * .34f), style = Stroke(h * .012f))
    }
    val b = c + Offset(-h * .14f, -h * .2f)
    for (i in 1..4) drawCircle(Color(0xFFF6FFB8).copy(alpha = .12f * i), h * (.05f - i * .006f), b + Offset(h * .05f * (5 - i), h * .045f * (5 - i)))
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(0f to Color(0xFFF7FF9E), .5f to TennisBall, 1f to Color(0xFF9DAF1C), center = b - Offset(h * .025f, h * .03f), radius = h * .1f), h * .065f, b)
    drawArc(Color.White, -50f, 100f, false, b - Offset(h * .09f, h * .045f), Size(h * .09f, h * .09f), style = Stroke(h * .009f)); drawArc(Color.White, 130f, 100f, false, b - Offset(h * .002f, h * .045f), Size(h * .09f, h * .09f), style = Stroke(h * .009f))
    drawCircle(Color.White.copy(alpha = .85f), h * .5f, c, style = Stroke(h * .022f))
}
