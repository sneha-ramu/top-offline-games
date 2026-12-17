package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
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
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

// ==================== LOOK ====================

private val KnifeDuelTeam = listOf(Color(0xFF3A86FF), Color(0xFFFF4D5E))
private val KnifeDuelTeamDeep = listOf(Color(0xFF1E4FB0), Color(0xFFB02234))

private class KnifeDuelBounce(val who: Int, val at: Float, val angle: Float, val t0: Float)
private class KnifeDuelScene {
    var run: KnifeDuelRun? = null; var bot: KnifeDuelBot? = null; val motes = List(2) { Motes(160) }
    val hitAt = FloatArray(2) { -9f }; val clashAt = FloatArray(2) { -9f }; val bounces = ArrayList<KnifeDuelBounce>(); val wobble = FloatArray(2) { -9f }
    var roundAt = 0f; var shout = ""; var shoutAt = -9f; var shoutWho = -1
}

@Composable
internal fun KnifeDuelGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { KnifeDuelHall(game, state, store, endless) }
}

@Composable
private fun KnifeDuelHall(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val best = remember(session) { store.statsFor(game).bestScore }
    val saved = rememberSavedGame<DuoSave<KnifeDuelState>>(store, game.id, session) { d -> (d.solo == null || d.solo.isUsable && d.solo.endless == endless && (endless || d.solo.level == level)) && (d.duo == null || d.duo.isUsable) }
    var two by remember(session) { mutableStateOf(!state.dailyModeActive && saved?.two == true) }
    var solo by remember(session) { mutableStateOf(saved?.solo ?: KnifeDuelState(level, 1, Random.nextInt(1, 1_000_000), endless = endless)) }
    var duo by remember(session) { mutableStateOf(saved?.duo ?: KnifeDuelState(1, 2, Random.nextInt(1, 1_000_000))) }
    var finished by remember(session) { mutableStateOf(false) }; var matchOver by remember(session) { mutableIntStateOf(-1) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { DuoSave(solo, duo, two) }
    val header = BotSkillLevel.fromId(state.config.botSkillId).ordinal
    val scene = remember(session) { KnifeDuelScene() }; val clock = remember(session) { GameClock() }
    val ink = rememberTextMeasurer(); val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val dark = Look.dark
    var cheer by remember(session) { mutableStateOf<String?>(null) }; var tick by remember(session) { mutableIntStateOf(0) }
    val now = if (two) duo else solo
    fun set(s: KnifeDuelState) { if (s.mode == 2) duo = s else solo = s }
    fun startRound(s: KnifeDuelState) { val r = KnifeDuelRun(s); scene.run = r; scene.bounces.clear(); scene.motes.forEach { it.clear() }; scene.roundAt = 0f; scene.hitAt.fill(-9f); scene.clashAt.fill(-9f)
        scene.bot = if (s.mode == 1) KnifeDuelBot(1, KnifeDuelBot.skill(s.level + s.matches, header), s.seed + s.round) else null
        scene.shout = "Round ${s.round}"; scene.shoutAt = 0f; scene.shoutWho = -1; tick++ }
    LaunchedEffect(session, two) { matchOver = -1; startRound(now); clock.pause() }
    fun name(who: Int) = if (two) (if (who == 0) "Blue" else "Red") else if (who == 0) "You" else "Computer"
    fun newMatch() { store.playTap(); val s = if (two) KnifeDuelState(1, 2, Random.nextInt(1, 1_000_000)) else KnifeDuelState(level, 1, Random.nextInt(1, 1_000_000), endless = endless); set(s); matchOver = -1; finished = false; startRound(s); clock.pause() }

    fun react(out: List<KnifeDuelHappening>) {
        val r = scene.run ?: return; val t = r.time
        for (e in out) when (e.event) {
            KnifeDuelEvent.THROW -> store.playClip("kduel_throw.wav", e.who, .45f)
            KnifeDuelEvent.STICK -> { scene.hitAt[e.who] = t; scene.wobble[e.who] = t; store.playClip("kduel_thud.wav", (r.knives - e.count) % 4, .6f); if (e.who == 0 || two) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                repeat(7) { val a = (90f + (it - 3) * 18f) * PI.toFloat() / 180f; scene.motes[e.who].add(0f, 1f, cos(a) * 1.1f, sin(a) * 1.1f, .03f + it % 3 * .01f, .45f, Color(0xFFE8C28A), 3f, 0f, 1, 300f) } }
            KnifeDuelEvent.CLASH -> { scene.clashAt[e.who] = t; scene.bounces += KnifeDuelBounce(e.who, t, e.angle, t); store.playClip("kduel_clang.wav", 0, .7f); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                repeat(14) { val a = (90f + (it - 7) * 11f) * PI.toFloat() / 180f; scene.motes[e.who].add(0f, 1.05f, cos(a) * 2.6f, sin(a) * 2.6f, .025f, .4f, Color(0xFFFFE27A), 0f, 0f, 2) } }
            KnifeDuelEvent.CLEAR -> { store.playClip("kduel_split.wav", 0, .7f); repeat(24) { val a = it * .26f; scene.motes[e.who].add(cos(a) * .5f, sin(a) * .5f, cos(a) * 2.2f, sin(a) * 2.2f - 1f, .05f, 1f, Color(0xFFC8955A), 5f, 0f, 1, 500f) } }
            KnifeDuelEvent.ROUND -> { val after = r.next(); scene.shout = if (two) "${name(e.who)} takes the round" else if (e.who == 0) "Round won!" else "Round to the computer"; scene.shoutAt = t; scene.shoutWho = e.who
                store.playClip("kduel_round.wav", 0, .55f)
                scope.launch { knifeDuelWait(1700)
                    if (after.wins[e.who] >= KnifeDuelRules.TO_WIN) {
                        val m = after.copy(round = 1, wins = listOf(0, 0), matches = after.matches + (if (e.who == 0) 1 else 0))
                        store.playClip(if (e.who == 0 || two) "kduel_win.wav" else "kduel_lose.wav", 0, .7f)
                        if (two) { matchOver = e.who; set(m.copy(seed = Random.nextInt(1, 1_000_000))) }
                        else if (after.endless) { if (e.who == 0) { cheer = "Match won! The computer sharpens up"; set(m); knifeDuelWait(1600); cheer = null; startRound(m) } else { finished = true; matchOver = e.who; store.updateVaultBestScore(game, after.points + after.matches * 300)
                            store.recordVaultLoss(game, if (after.points + after.matches * 300 > best && best > 0) "A new best!" else "Match to the computer", "You won ${after.matches} matches for ${after.points + after.matches * 300} points.") } }
                        else { finished = true; matchOver = e.who; if (e.who == 0) store.recordVaultWin(game, after.points + 200, "Match won ${after.wins[0]}–${after.wins[1]}!", KnifeDuelRules.stars(after)) else store.recordVaultLoss(game, "Match to the computer", "Wait for a clear gap in front of you, then throw. Speed matters, but a clash loses the round.") }
                    } else { set(after); startRound(after) } } }
            KnifeDuelEvent.MATCH -> {}
        }
    }
    fun throwFor(who: Int) {
        if (finished || matchOver >= 0) return
        if (clock.waiting) { clock.go() }
        if (scene.roundAt < .7f) return
        val r = scene.run ?: return; val out = ArrayList<KnifeDuelHappening>(); r.throwKnife(who, out); react(out)
    }

    RunClock(clock, alive = state.activeOutcome == null && matchOver < 0, onFrame = { dt -> scene.motes.forEach { it.step(dt) }; scene.roundAt += dt; tick++ }) {
        val r = scene.run ?: return@RunClock; val out = ArrayList<KnifeDuelHappening>()
        if (scene.roundAt < .7f) return@RunClock
        r.step(1f / clock.hz, out); scene.bot?.step(r, out); if (out.isNotEmpty()) react(out)
    }

    ArcadeTable(tall = .52f..0.72f, wide = .9f..1.6f,
        top = { m, _ -> tick.let { _ -> DuoCard(m, if (now.endless && !two) "Match ${now.matches + 1}  ·  first to ${KnifeDuelRules.TO_WIN}" else "Round ${now.round}  ·  first to ${KnifeDuelRules.TO_WIN}", Side(name(0), "${now.wins[0]}", true, KnifeDuelTeam[0]), Side(name(1), "${now.wins[1]}", true, KnifeDuelTeam[1])) } },
        tools = { m, wide -> Column(m, verticalArrangement = Arrangement.spacedBy(if (wide) 10.dp else 8.dp)) {
            if (!state.dailyModeActive) B5ModePills(listOf("Computer", "Two players"), if (two) 1 else 0) { val t2 = it == 1; if (t2 != two) { store.playTap(); two = t2; finished = false } }
            ToolGrid(Modifier.fillMaxWidth(), wide, { ToolTile(it, Icons.Rounded.Replay, "New match") { newMatch() } }, { if (!two && !state.dailyModeActive) EndlessTool(it, store, game.id, endless, true) }) } }
    ) { wideBoard ->
        val shape = RoundedCornerShape(28.dp)
        Box(Modifier.fillMaxSize().clip(shape).border(3.dp, Look.Cream, shape)
            .semantics { contentDescription = "Knife duel. ${name(0)} ${now.wins[0]}, ${name(1)} ${now.wins[1]}. Tap your half to throw a knife into your spinning log." }
            .arcadeKeys { k, d -> if (d) when (k) { Key.Spacebar, Key.DirectionUp, Key.Enter -> { throwFor(0); true }; Key.W -> { if (two) throwFor(1) else throwFor(0); true }; else -> false } else k in listOf(Key.Spacebar, Key.DirectionUp, Key.Enter, Key.W) }
            .pointerInput(session, two) { awaitPointerEventScope { while (true) { val ev = awaitPointerEvent()
                for (c in ev.changes) { if (c.pressed && !c.previousPressed) { val side = size.width > size.height; val who = if (!two) 0 else if (side) (if (c.position.x < size.width / 2) 0 else 1) else (if (c.position.y > size.height / 2) 0 else 1); throwFor(who) }; c.consume() } } } }
        ) {
            Canvas(Modifier.fillMaxSize()) { clock.frame; val r = scene.run ?: return@Canvas
                if (size.width > size.height) { knifeDuelHalf(scene, r, 0, Rect(0f, 0f, size.width / 2, size.height), false, ink, dark, two); knifeDuelHalf(scene, r, 1, Rect(size.width / 2, 0f, size.width, size.height), false, ink, dark, two); drawRect(Look.Cream, Offset(size.width / 2 - 2.dp.toPx(), 0f), Size(4.dp.toPx(), size.height)) }
                else { knifeDuelHalf(scene, r, 0, Rect(0f, size.height / 2, size.width, size.height), false, ink, dark, two); knifeDuelHalf(scene, r, 1, Rect(0f, 0f, size.width, size.height / 2), two, ink, dark, two); drawRect(Look.Cream, Offset(0f, size.height / 2 - 2.dp.toPx()), Size(size.width, 4.dp.toPx())) }
            }
            if (matchOver < 0) StartCard(clock, "Tap to throw", if (two) "Each taps their own half" else "Throw into the gaps", show = !finished, at = BiasAlignment(0f, if (wideBoard) .5f else .55f))
            else Box(Modifier.align(Alignment.Center).padding(24.dp)) { KnifeDuelEndCard(if (two) "${name(matchOver)} wins the match!" else if (matchOver == 0) "Match won!" else "Match to the computer") { newMatch() } }
        }
        Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
    }
}

@Composable
private fun KnifeDuelEndCard(title: String, again: () -> Unit) = androidx.compose.material3.Surface(shape = RoundedCornerShape(28.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 12.dp) {
    Column(Modifier.padding(horizontal = 26.dp, vertical = 20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        androidx.compose.material3.Text(title, fontSize = androidx.compose.ui.unit.TextUnit(24f, androidx.compose.ui.unit.TextUnitType.Sp), fontWeight = androidx.compose.ui.text.font.FontWeight.Black)
        androidx.compose.material3.Button(onClick = again, colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = Look.Plum, contentColor = Color.White)) {
            androidx.compose.material3.Icon(Icons.Rounded.Replay, null); Spacer(Modifier.width(8.dp)); androidx.compose.material3.Text("Play again", fontWeight = androidx.compose.ui.text.font.FontWeight.Bold) }
    }
}

// ==================== DRAWING ====================

/** One player's half: their log and knives, drawn with that player at the bottom; [turned] for the player across the table. */
private fun DrawScope.knifeDuelHalf(scene: KnifeDuelScene, r: KnifeDuelRun, who: Int, area: Rect, turned: Boolean, ink: TextMeasurer, dark: Boolean, two: Boolean) {
    clipRect(area.left, area.top, area.right, area.bottom) { if (turned) rotate(180f, area.center) { knifeDuelSide(scene, r, who, area, ink, dark, two) } else knifeDuelSide(scene, r, who, area, ink, dark, two) }
}

private fun DrawScope.knifeDuelSide(scene: KnifeDuelScene, r: KnifeDuelRun, who: Int, area: Rect, ink: TextMeasurer, dark: Boolean, two: Boolean) {
    val t = r.time; val team = KnifeDuelTeam[who]
    // A circus tent behind: stripes, a spotlight and a wooden floor.
    drawRect(if (dark) Color(0xFF1C1430) else Color(0xFFFFF1DC), area.topLeft, area.size)
    val stripe = area.width / 10f
    for (i in 0 until 11) if (i % 2 == 0) drawRect(if (dark) Color(0xFF2A1E44) else lerp(team, Color.White, .78f), Offset(area.left + i * stripe, area.top), Size(stripe, area.height))
    val logR = min(area.width * .3f, area.height * .3f); val c = Offset(area.center.x, area.top + area.height * .42f)
    drawCircle(SafeBrush.radialGradient(listOf(Color.White.copy(alpha = if (dark) .16f else .5f), Color.Transparent), c, logR * 2.6f), logR * 2.6f, c)
    drawRect(Brush.verticalGradient(listOf(if (dark) Color(0xFF3A2A22) else Color(0xFFC89B6A), if (dark) Color(0xFF241A16) else Color(0xFFA67A4E)), area.bottom - area.height * .16f, area.bottom), Offset(area.left, area.bottom - area.height * .16f), Size(area.width, area.height * .16f))
    if (dark) for (i in 0 until 9) { val p = Offset(area.left + area.width * (i + .5f) / 9f, area.top + area.height * .05f + sin(i * 1.3f) * 4f); val on = ((t * 2f + i) % 3f) < 2f
        drawCircle(Color(0xFFFFE9A8), area.width * .012f, p, alpha = if (on) 1f else .4f); if (on) drawCircle(Color(0xFFFFE9A8), area.width * .04f, p, alpha = .15f) }
    val spinA = r.spin.angle(t) + who * 180f
    val over = r.over; val won = over && r.winner == who; val endK = if (over) ((t - r.endAt) / 1.2f).coerceIn(0f, 1f) else 0f
    val split = won && r.left[who] == 0
    val wob = (t - scene.wobble[who]).let { if (it in 0f..0.18f) sin(it / .18f * PI.toFloat()) * logR * .04f else 0f }
    val lc = c + Offset(0f, -wob)
    // Knives in the log, under the log so their blades vanish into the wood.
    fun knifeAt(a: Float, alpha: Float = 1f, off: Offset = Offset.Zero) { val rad = (a + spinA) * PI.toFloat() / 180f; val dir = Offset(cos(rad), sin(rad)); val tip = lc + off + dir * (logR * .78f); knifeDuelKnife(tip, -dir, logR * 1.05f, if (r.stuck[who].indexOf(a) < r.spin.stuck.size && r.stuck[who].indexOf(a) >= 0) Color(0xFF6A6E78) else team, alpha) }
    if (split) { val k = endK; for ((i, a) in r.stuck[who].withIndex()) { val rad = (a + spinA) * PI.toFloat() / 180f; val side = if (cos(rad) < 0) -1f else 1f; knifeAt(a, 1f - k, Offset(side * k * area.width * .5f, k * k * area.height * .6f + i * 0f)) } }
    else for (a in r.stuck[who]) knifeAt(a)
    // The log: bark, end grain rings, cracks and a coloured band.
    if (split) { val k = endK; for (side in listOf(-1f, 1f)) { val o = lc + Offset(side * k * area.width * .45f, k * k * area.height * .5f); rotate(side * k * 60f, o) { clipRect(if (side < 0) o.x - logR * 1.2f else o.x, o.y - logR * 1.2f, if (side < 0) o.x else o.x + logR * 1.2f, o.y + logR * 1.2f) { knifeDuelLog(o, logR, spinA, team, dark, 1f - k * .5f) } } } }
    else knifeDuelLog(lc, logR, spinA, team, dark, 1f)
    if (r.clashAtFor(scene, who, t)) drawCircle(Color(0xFFFF3B3B), logR * 1.3f, lc, alpha = (1f - (t - scene.clashAt[who]) / .5f).coerceIn(0f, 1f) * .25f)
    // A knife bouncing off after a clash.
    for (b in scene.bounces) if (b.who == who) { val k = t - b.t0; if (k > 1.4f) continue; val start = lc + Offset(0f, logR * 1.05f); val p = start + Offset(k * logR * 1.4f, k * logR * 1.2f + k * k * logR * 6f); val ang = k * 900f
        rotate(ang, p) { knifeDuelKnife(p - Offset(0f, logR * .45f), Offset(0f, -1f), logR * 1.05f, team, 1f) } }
    // The knife in hand, or the one in the air.
    val hand = Offset(area.center.x, area.bottom - area.height * .1f)
    if (r.flying[who] >= 0f) { val k = ((t - r.flying[who]) / KnifeDuelRules.FLY).coerceIn(0f, 1f); val tipFrom = hand - Offset(0f, logR * 1.0f); val tipTo = lc + Offset(0f, logR * .78f); val tip = tipFrom + (tipTo - tipFrom) * k
        for (g in 1..3) knifeDuelKnife(tip + Offset(0f, logR * .25f * g), Offset(0f, -1f), logR * 1.05f, team, .18f / g)
        knifeDuelKnife(tip, Offset(0f, -1f), logR * 1.05f, team, 1f) }
    else if (r.left[who] > 0 && !over) { val k = ((t - r.thrown[who]) / .12f).coerceIn(0f, 1f); val e = 1f - (1f - k) * (1f - k); knifeDuelKnife(hand - Offset(0f, logR * 1.0f) + Offset(0f, (1f - e) * logR * .8f + sin(t * 3f) * logR * .02f), Offset(0f, -1f), logR * 1.05f, team, e) }
    // Knives left, down the side.
    val icon = min(area.height * .05f, area.width * .05f)
    for (i in 0 until r.knives) { val p = Offset(area.left + icon * 1.2f, area.bottom - area.height * .22f - i * icon * 1.25f); val used = i >= r.left[who]
        drawRoundRect(if (used) Color(0xFF8A8A92) else team, p - Offset(icon * .2f, icon * .5f), Size(icon * .4f, icon), CornerRadius(icon * .2f), alpha = if (used) .35f else 1f) }
    // Name and rounds won, then words about the round.
    val s = r.s; boardWords(ink, (if (two) (if (who == 0) "Blue" else "Red") else if (who == 0) "You" else "Computer") + "  ·  ${s.wins[who]}", Offset(area.right - icon * .8f, area.top + icon * 1.2f), icon * .55f / density * 1.6f, Color.White, shadow = true, align = 1f)
    if (scene.roundAt < 1.1f && !over) boardWords(ink, "Round ${s.round}", Offset(area.center.x, c.y), logR * .32f / density, Color.White, shadow = true, alpha = (1f - (scene.roundAt - .6f) / .5f).coerceIn(0f, 1f))
    if (over) { val mine = r.winner == who; val k = ((t - r.endAt) / .3f).coerceIn(0f, 1f)
        boardWords(ink, if (mine) (if (split) "Log split!" else "Round won") else if (r.loser == who && scene.clashAt[who] > 0f && t - scene.clashAt[who] < 3f) "Clang! Round lost" else "Too slow", Offset(area.center.x, area.top + area.height * .14f), logR * .26f / density * (.7f + .3f * k), if (mine) Color(0xFFFFE066) else Color.White, shadow = true, alpha = k) }
    scene.motes[who].each { m -> val p = lc + Offset(m.x, m.y) * logR
        if (m.kind == 2) drawLine(m.color, p, p + Offset(m.vx, m.vy) * (logR * .05f), logR * .025f, StrokeCap.Round, alpha = 1f - m.k) else rotate(m.turn, p) { drawRect(m.color, p - Offset(logR * m.r, logR * m.r * .4f), Size(logR * m.r * 2, logR * m.r * .8f), alpha = 1f - m.k) } }
}

private fun KnifeDuelRun.clashAtFor(scene: KnifeDuelScene, who: Int, t: Float) = t - scene.clashAt[who] in 0f..0.5f

private fun DrawScope.knifeDuelLog(c: Offset, r: Float, spin: Float, team: Color, dark: Boolean, alpha: Float) {
    drawCircle(Color.Black, r * 1.02f, c + Offset(r * .06f, r * .1f), alpha = .3f * alpha)
    rotate(spin, c) {
        drawCircle(Color(0xFF5A3A22), r, c, alpha = alpha)
        for (k in 0 until 24) { val a = k * PI.toFloat() / 12f; drawLine(Color(0xFF3E2716), c + Offset(cos(a), sin(a)) * (r * .9f), c + Offset(cos(a), sin(a)) * r, r * .05f, alpha = alpha) }
        drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFF2CE96), Color(0xFFDDAA6A), Color(0xFFC48A4E)), c - Offset(r * .2f, r * .2f), r), r * .88f, c, alpha = alpha)
        for (k in 1..5) drawCircle(Color(0xFF9A6A3A), r * .88f * k / 6f, c + Offset(r * .02f * k, 0f), style = Stroke(r * .018f), alpha = .55f * alpha)
        drawLine(Color(0xFF7A4E2A), c + Offset(r * .1f, -r * .05f), c + Offset(r * .55f, -r * .3f), r * .025f, StrokeCap.Round, alpha = .6f * alpha)
        drawLine(Color(0xFF7A4E2A), c + Offset(-r * .2f, r * .15f), c + Offset(-r * .5f, r * .5f), r * .02f, StrokeCap.Round, alpha = .5f * alpha)
        drawCircle(team, r * .14f, c, alpha = alpha); drawCircle(Color.White, r * .14f, c, style = Stroke(r * .03f), alpha = .8f * alpha)
        drawCircle(team, r * .97f, c, style = Stroke(r * .05f), alpha = .8f * alpha)
    }
    drawArc(Color.White, 200f, 70f, false, c - Offset(r * .8f, r * .8f), Size(r * 1.6f, r * 1.6f), style = Stroke(r * .05f, cap = StrokeCap.Round), alpha = .3f * alpha)
}

/** A throwing knife with its tip at [tip], pointing along [dir], [len] long. */
private fun DrawScope.knifeDuelKnife(tip: Offset, dir: Offset, len: Float, handle: Color, alpha: Float) {
    if (alpha <= 0f) return
    val n = Offset(-dir.y, dir.x); val bladeEnd = tip - dir * (len * .5f); val w = len * .07f
    val blade = Path().apply { moveTo(tip.x, tip.y); val a = bladeEnd + n * w; val b = bladeEnd - n * (w * .6f); val q = tip - dir * (len * .12f) + n * w; lineTo(q.x, q.y); lineTo(a.x, a.y); lineTo(b.x, b.y); close() }
    drawPath(blade, Brush.linearGradient(listOf(Color(0xFFF4F7FB), Color(0xFFAAB2BE), Color(0xFF7A828E)), bladeEnd + n * w, bladeEnd - n * w), alpha = alpha)
    drawLine(Color.White, tip - dir * (len * .1f) + n * (w * .4f), bladeEnd + n * (w * .4f), len * .012f, alpha = .7f * alpha)
    val g0 = bladeEnd + n * (w * 1.8f); val g1 = bladeEnd - n * (w * 1.8f); drawLine(Color(0xFF3A3A44), g0, g1, len * .05f, StrokeCap.Round, alpha = alpha)
    val h0 = bladeEnd - dir * (len * .03f); val h1 = bladeEnd - dir * (len * .5f)
    drawLine(lerp(handle, Color.Black, .35f), h0, h1, w * 2.1f, StrokeCap.Round, alpha = alpha); drawLine(handle, h0, h1, w * 1.6f, StrokeCap.Round, alpha = alpha)
    for (k in 1..3) { val p = h0 + (h1 - h0) * (k / 4f); drawLine(lerp(handle, Color.Black, .4f), p + n * (w * .8f), p - n * (w * .8f), len * .015f, alpha = alpha) }
    drawLine(Color.White, h0 + n * (w * .4f), h1 + n * (w * .4f), len * .015f, StrokeCap.Round, alpha = .35f * alpha)
}

// ==================== COVER AND GUIDE ====================

internal val KnifeDuelCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    drawRect(Brush.verticalGradient(listOf(Color(0xFF2A1E44), Color(0xFF1C1430))))
    val r = min(size.width, size.height) * .24f
    for ((i, c) in listOf(Offset(size.width * .3f, size.height * .5f), Offset(size.width * .7f, size.height * .5f)).withIndex()) {
        for (a in listOf(30f, 150f, 260f)) { val rad = (a + i * 40f) * PI.toFloat() / 180f; val d = Offset(cos(rad), sin(rad)); knifeDuelKnife(c + d * (r * .78f), d, r * 1.05f, KnifeDuelTeam[i], 1f) }
        knifeDuelLog(c, r, i * 40f, KnifeDuelTeam[i], true, 1f) }
}

private fun DrawScope.knifeDuelDemo(t: Float, stuck: List<Float>, flyK: Float, clash: Boolean, who: Int = 0) {
    val r = min(size.width, size.height) * .22f; val c = Offset(size.width / 2, size.height * .42f); drawRect(if (Look.dark) Color(0xFF1C1430) else Color(0xFFFFF1DC)); val spin = t * 90f
    for (a in stuck) { val rad = (a + spin) * PI.toFloat() / 180f; val d = Offset(cos(rad), sin(rad)); knifeDuelKnife(c + d * (r * .78f), d, r * 1.05f, KnifeDuelTeam[who], 1f) }
    knifeDuelLog(c, r, spin, KnifeDuelTeam[who], Look.dark, 1f)
    val from = Offset(c.x, size.height * .9f - r); val to = c + Offset(0f, r * .78f)
    if (flyK >= 0f) knifeDuelKnife(from + (to - from) * flyK, Offset(0f, -1f), r * 1.05f, KnifeDuelTeam[who], 1f)
    if (clash) drawCircle(Color(0xFFFFE27A), r * .2f, to, alpha = .8f)
}

internal val KnifeDuelGuide = listOf(
    GuidePage("Tap to throw", "Tap your half of the screen to throw a knife into your spinning log.", 3f) { t, _ ->
        val k = ((t % 1.5f) - .5f) / .15f; knifeDuelDemo(t, if (t % 1.5f > .65f) listOf(90f - (t - (t % 1.5f) + .65f) * 90f) else emptyList(), if (k in 0f..1f) k else if (k < 0f) 0f else -1f, false)
        if (t % 1.5f < .55f) drawFinger(Offset(size.width * .65f, size.height * .86f), size.width * .12f, 1f, t % 1.5f > .35f)
    },
    GuidePage("Miss the knives", "A knife that hits another knife bounces off, and you lose the round.", 3f) { t, _ ->
        val k = ((t % 1.5f) - .4f) / .15f; knifeDuelDemo(1f, listOf(0f), if (k in 0f..1f) k else -1f, k >= 1f && k < 3f)
    },
    GuidePage("Fill your log first", "Sink all your knives before your rival does and the log splits: round won.", 3f) { t, _ ->
        val n = min(7, (t / .35f).toInt()); knifeDuelDemo(t, List(n) { it * 51f + 20f }, -1f, false)
    },
    GuidePage("First to five", "Win five rounds to win the match. Play the computer, or a friend on the same phone.", 3f) { t, _ ->
        drawRect(if (Look.dark) Color(0xFF1C1430) else Color(0xFFFFF1DC)); val r = min(size.width, size.height) * .16f
        knifeDuelLog(Offset(size.width * .3f, size.height * .45f), r, t * 90f, KnifeDuelTeam[0], Look.dark, 1f); knifeDuelLog(Offset(size.width * .7f, size.height * .45f), r, t * 90f, KnifeDuelTeam[1], Look.dark, 1f)
        for (i in 0 until 5) { drawCircle(if (i < 3) KnifeDuelTeam[0] else Color.Gray, r * .12f, Offset(size.width * .3f + (i - 2) * r * .35f, size.height * .78f)); drawCircle(if (i < 2) KnifeDuelTeam[1] else Color.Gray, r * .12f, Offset(size.width * .7f + (i - 2) * r * .35f, size.height * .78f)) }
    }
)

/** Waits on the screen's own frames, so it keeps pace with drawing. */
private suspend fun knifeDuelWait(ms: Long) { val t0 = withFrameMillis { it }; while (withFrameMillis { it } - t0 < ms) Unit }
