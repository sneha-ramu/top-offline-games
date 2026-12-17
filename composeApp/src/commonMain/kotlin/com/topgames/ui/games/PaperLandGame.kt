package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CropSquare
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Replay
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.dp
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** Paper colours: the player's coral, then the three rivals. */
internal val PaperLandInks = listOf(Color(0xFFFF7A6B), Color(0xFF2FB5A3), Color(0xFF8E7AE6), Color(0xFFF2B33D))
internal val PaperLandNames = listOf("You", "Teal", "Plum", "Honey")

private class PaperView { val dust = Motes(220); var time = 0f; var shake = 0f; val pops = ArrayList<Triple<Int, Int, Float>>()
    fun step(dt: Float) { time += dt; dust.step(dt); shake = max(0f, shake - dt * 2.4f) } }

@Composable
internal fun PaperLandGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { PaperLandBoard(game, state, store, endless) }
}

@Composable
private fun PaperLandBoard(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val best = remember(session) { store.statsFor(game).bestScore }
    val saved = rememberSavedGame<PaperLandState>(store, game.id, session) { it.isUsable && it.endless == endless && (endless || it.level == level) }
    var progress by remember(session) { mutableStateOf(saved ?: PaperLand.new(level, endless, Random.nextInt(1, 1_000_000))) }
    var run by remember(session) { mutableStateOf(PaperRun(PaperLand.strength(progress), progress.seed * 31 + progress.tries * 7 + progress.sheets * 101)) }
    val clock = remember(session) { GameClock(PaperLand.HZ) }; val view = remember(session) { PaperView() }; val sparks = remember(session) { Sparks() }
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val dark = Look.dark
    var finished by remember(session) { mutableStateOf(false) }; var ended by remember(session) { mutableStateOf(false) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var mine by remember(session) { mutableStateOf(0f) }; var tally by remember(session) { mutableStateOf("") }; var left by remember(session) { mutableIntStateOf(PaperLand.ROUND.toInt()) }
    var board by remember { mutableStateOf(Size.Zero) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { progress }
    fun shout(s: String) { scope.launch { cheer = s; delay(1300); if (cheer == s) cheer = null } }
    fun fresh(p: PaperLandState) { progress = p; run = PaperRun(PaperLand.strength(p), p.seed * 31 + p.tries * 7 + p.sheets * 101); ended = false; view.dust.clear(); mine = 0f; left = PaperLand.ROUND.toInt() }

    fun react() {
        val u = min(board.width / run.w, board.height / run.h); val ox = (board.width - u * run.w) / 2; val oy = (board.height - u * run.h) / 2
        fun at(x: Int, y: Int) = Offset(ox + (x + .5f) * u, oy + (y + .5f) * u)
        for (e in run.events) when (e.event) {
            PaperEvent.CLAIM -> { val col = PaperLandInks[e.who - 1]
                if (e.who == 1) { store.playClip("paper_claim.wav", min(6, e.count / 12), .55f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); val c = at(e.x, e.y)
                    sparks.say("+${paperOneDecimal(e.count * 100f / (run.w * run.h))}%", c - Offset(0f, u * 1.8f), Color(0xFFFFE27A), big = e.count > 40); if (e.count > 25) { sparks.burst(c, col, u * 3f, 14, 1.2f); shout(if (e.count > 80) "Huge claim!" else "Nice claim!") } }
                else store.playClip("paper_swipe_brush.wav", Random.nextInt(-2, 2), .16f)
                repeat(min(18, e.count / 2 + 4)) { val r = view.dust.rng; view.dust.add(e.x + .5f, e.y + .5f, (r.nextFloat() - .5f) * 9f, (r.nextFloat() - .8f) * 8f, .16f + r.nextFloat() * .12f, .7f + r.nextFloat() * .4f, col, pull = 14f, kind = 1, spin = (r.nextFloat() - .5f) * 900f) } }
            PaperEvent.KNOCK -> { val col = PaperLandInks[e.who - 1]; store.playClip("paper_crumple.wav", 0, .6f); view.shake = .5f
                repeat(22) { val r = view.dust.rng; view.dust.add(e.x + .5f, e.y + .5f, (r.nextFloat() - .5f) * 14f, (r.nextFloat() - .7f) * 12f, .2f + r.nextFloat() * .2f, .9f + r.nextFloat() * .5f, col, pull = 16f, kind = 1, spin = (r.nextFloat() - .5f) * 1200f) }
                if (e.by == 1) { haptic.performHapticFeedback(HapticFeedbackType.LongPress); store.playClip("duel_claim.wav", 2, .5f); sparks.say("Knocked out ${PaperLandNames[e.who - 1]}!", at(e.x, e.y) - Offset(0f, u * 2f), Color.White, big = true) } }
            PaperEvent.OUT -> { store.playClip("paper_crumple.wav", -3, .75f); view.shake = 1f; haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                repeat(30) { val r = view.dust.rng; view.dust.add(e.x + .5f, e.y + .5f, (r.nextFloat() - .5f) * 16f, (r.nextFloat() - .7f) * 14f, .2f + r.nextFloat() * .25f, 1f + r.nextFloat() * .5f, PaperLandInks[0], pull = 16f, kind = 1, spin = (r.nextFloat() - .5f) * 1200f) }
                shout(if (e.by == 1) "Oops, your own trail!" else "${PaperLandNames[e.by - 1]} cut your trail!") }
            PaperEvent.BACK -> store.playClip("arcade_poof.wav", 3, .2f)
            PaperEvent.TURN -> store.playClip("board_slide.wav", Random.nextInt(2, 6), .12f)
            PaperEvent.WALL -> store.playClip("arcade_bump.wav", 0, .2f)
            PaperEvent.TIME -> {}
        }
        run.events.clear()
        mine = run.share(1); left = max(0, (PaperLand.ROUND - run.clock).toInt()); tally = run.movers.joinToString { "${it.alive}${run.count(it.id)}" }
        if (run.over && !ended) { ended = true; clock.pace = 1f
            val r = run; val pct = r.share(1).toInt()
            if (r.won) { store.playEffect(FoleyEffect.SUGAR_WIN); val stars = PaperLand.stars(true, r.reached, r.clock)
                if (endless) { val n = progress.sheets + 1; store.updateVaultBestScore(game, n); shout("Sheet won! A new sheet"); scope.launch { delay(2200); fresh(progress.copy(sheets = n, tries = 0)) } }
                else { finished = true; shout(if (r.reached) "$pct% of the paper!" else "Most land when time ran out!"); scope.launch { delay(1600); store.recordVaultWin(game, 100 + pct * 4 + r.player.knocks * 25, if (r.reached) "Paper Land is yours!" else "Most land!", stars) } } }
            else { if (r.clock >= PaperLand.ROUND) shout("Time is up")
                if (endless) { finished = true; val n = progress.sheets; store.updateVaultBestScore(game, n); scope.launch { delay(1700); store.recordVaultLoss(game, if (n > best && best > 0) "A new best!" else "Out of the game", "You won $n " + (if (n == 1) "sheet" else "sheets") + "." + if (best > n) " Your best is $best." else "") } }
                else { finished = true; scope.launch { delay(1700); store.recordVaultLoss(game, if (r.clock >= PaperLand.ROUND) "Time is up" else "Knocked out", if (r.clock >= PaperLand.ROUND) "Someone held more land than you. Claim faster next time!" else "You held $pct%. Keep your trail short and come home often.") } } }
        }
    }
    RunClock(clock, alive = state.activeOutcome == null, onFrame = { dt -> react(); view.step(dt) }) { run.step(1f / PaperLand.HZ) }

    val strength = PaperLand.strength(progress)
    ArcadeTable(tall = .66f..0.82f, wide = .66f..0.9f,
        top = { m, _ -> GoalCard(m, if (endless) "Sheet ${progress.sheets + 1}  ·  Best ${max(best, progress.sheets)}  ·  ${left / 60}:${(left % 60).toString().padStart(2, '0')}" else "Level $level  ·  ${left / 60}:${(left % 60).toString().padStart(2, '0')} left",
            "Claim ${run.goal}%", (mine / run.goal).coerceIn(0f, 1f), "${mine.toInt()}%", "yours", low = left < 15) },
        tools = { m, wide -> ToolGrid(m, wide,
            { ToolTile(it, Icons.Rounded.Replay, "Restart", ready = !finished && !run.over) { store.playTap(); fresh(progress.copy(tries = progress.tries + 1)) } },
            { PaperLandScores(it, run, mine, tally) },
            { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !finished) }) }
    ) { _ ->
        val box = RoundedCornerShape(28.dp)
        Box(Modifier.fillMaxSize().clip(box).border(3.dp, Look.Cream, box)
            .semantics { contentDescription = "A sheet of paper squares. Swipe to steer your coral block. Leave your land, then come home to claim everything your trail closes in" }
            .arcadeKeys { k, down -> if (!down) false else when (k) { in LeftKeys -> { clock.go(); run.steer(2); true }; in RightKeys -> { clock.go(); run.steer(0); true }; in UpKeys -> { clock.go(); run.steer(3); true }; in DownKeys -> { clock.go(); run.steer(1); true }; else -> false } }
            .pointerInput(session) { awaitEachGesture {
                val d = awaitFirstDown(); if (finished) return@awaitEachGesture
                clock.go(); var from = d.position; val need = 14.dp.toPx()
                while (true) { val e = awaitPointerEvent(); val c = e.changes.firstOrNull() ?: break; if (!c.pressed) break
                    val dv = c.position - from
                    if (abs(dv.x) > need || abs(dv.y) > need) { run.steer(if (abs(dv.x) > abs(dv.y)) (if (dv.x > 0) 0 else 2) else (if (dv.y > 0) 1 else 3)); from = c.position }
                    c.consume() }
            } }
        ) {
            Canvas(Modifier.fillMaxSize()) { board = size; clock.frame; drawPaperScene(run, view, clock, dark) }
            SparkLayer(sparks, Modifier.fillMaxSize())
            LevelGoalRibbon(if (endless) "Sheet ${progress.sheets + 1}: claim ${run.goal}% of the paper" else "Claim ${run.goal}% of the paper. Swipe to steer", "$level/$endless/${progress.sheets}/${progress.tries}", icon = Icons.Rounded.CropSquare)
            StartCard(clock, "Swipe to start", "Leave your land, loop back home, and the inside is yours", show = !finished && !run.over, at = Alignment.BottomCenter, modifier = Modifier.padding(bottom = 18.dp))
            Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
        }
    }
}

private fun paperOneDecimal(v: Float): String { val t = (v * 10f).toInt().coerceAtLeast(1); return "${t / 10}.${t % 10}" }

/** A small card with each player's share, coloured like their paper. */
@Composable
private fun PaperLandScores(modifier: Modifier, run: PaperRun, mine: Float, tally: String) { if (tally.isEmpty() && mine < 0f) return
    androidx.compose.material3.Surface(modifier, shape = RoundedCornerShape(20.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 6.dp) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            for (m in run.movers) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.size(12.dp).clip(RoundedCornerShape(3.dp)).border(1.5.dp, PaperLandInks[m.id - 1], RoundedCornerShape(3.dp)))
                androidx.compose.material3.Text(PaperLandNames[m.id - 1] + "  " + (if (m.alive) "${(if (m.id == 1) mine else run.share(m.id)).toInt()}%" else "out"), fontSize = androidx.compose.ui.unit.TextUnit(12f, androidx.compose.ui.unit.TextUnitType.Sp), fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, color = if (m.id == 1) Look.Ink else Look.InkSoft, maxLines = 1)
            }
        }
    }
}

// ==================== DRAWING ====================

private fun DrawScope.drawPaperScene(r: PaperRun, v: PaperView, clock: GameClock, dark: Boolean) {
    val u = min(size.width / r.w, size.height / r.h); val ox = (size.width - u * r.w) / 2; val oy = (size.height - u * r.h) / 2
    val t = v.time; val sh = if (v.shake > 0f) sin(t * 42f) * v.shake * u * .25f else 0f
    drawPaperDesk(dark, u, t)
    val o = Offset(ox + sh, oy)
    drawPaperSheet(r, o, u, dark, t, if (clock.waiting) 1f else clock.blend)
    v.dust.each { m -> val c = o + Offset(m.x * u, m.y * u); rotate(m.turn, c) { drawRect(m.color, c - Offset(m.r * u, m.r * u * .7f), Size(m.r * u * 2f, m.r * u * 1.4f), alpha = (1f - m.k).coerceIn(0f, 1f)); drawRect(Color.Black, c - Offset(m.r * u, -m.r * u * .5f), Size(m.r * u * 2f, m.r * u * .2f), alpha = .15f * (1f - m.k)) } }
}

/** A craft table: a cutting mat with its lines, a pencil and paper scraps around the sheet. */
private fun DrawScope.drawPaperDesk(dark: Boolean, u: Float, t: Float) {
    val w = size.width; val h = size.height
    drawRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF1E3A36), Color(0xFF142825)) else listOf(Color(0xFF5FB89A), Color(0xFF3E9C80))))
    for (k in 0..(w / (u * 2)).toInt()) drawLine(Color.White.copy(alpha = if (k % 5 == 0) .18f else .07f), Offset(k * u * 2, 0f), Offset(k * u * 2, h), if (k % 5 == 0) 2f else 1f)
    for (k in 0..(h / (u * 2)).toInt()) drawLine(Color.White.copy(alpha = if (k % 5 == 0) .18f else .07f), Offset(0f, k * u * 2), Offset(w, k * u * 2), if (k % 5 == 0) 2f else 1f)
    if (dark) drawCircle(SafeBrush.radialGradient(listOf(Color(0x33FFE6A8), Color.Transparent), Offset(w * .3f, h * .2f), max(w, h) * .7f), max(w, h) * .7f, Offset(w * .3f, h * .2f))
    drawRect(SafeBrush.radialGradient(listOf(Color.Transparent, Color.Black.copy(alpha = if (dark) .45f else .18f)), Offset(w / 2, h / 2), max(w, h) * .75f))
}

private fun DrawScope.drawPaperSheet(r: PaperRun, o: Offset, u: Float, dark: Boolean, t: Float, blend: Float) {
    val sw = r.w * u; val sh = r.h * u
    // The sheet itself, lifted a little off the mat.
    drawRoundRect(Color.Black.copy(alpha = .25f), o + Offset(u * .2f, u * .35f), Size(sw, sh), CornerRadius(u * .3f))
    drawRoundRect(if (dark) Color(0xFFE9E2D6) else Color(0xFFFFFBF2), o, Size(sw, sh), CornerRadius(u * .3f))
    for (x in 0..r.w) drawLine(Color(0xFF9FC3E8).copy(alpha = if (dark) .35f else .5f), o + Offset(x * u, 0f), o + Offset(x * u, sh), 1f)
    for (y in 0..r.h) drawLine(Color(0xFF9FC3E8).copy(alpha = if (dark) .35f else .5f), o + Offset(0f, y * u), o + Offset(sw, y * u), 1f)
    val lift = u * .22f
    // Land: the side of each raised paper square, then its top, popping up when it was just claimed.
    for (pass in 0..1) for (y in 0 until r.h) for (x in 0 until r.w) { val i = r.cell(x, y); val id = r.own[i]; if (id == 0) continue
        val col = PaperLandInks[id - 1]; val age = r.clock - r.claimAt[i]; val pop = if (age < 0f) 0f else if (age < .35f) (age / .35f - 1f).let { q -> 1f + 2.70158f * q * q * q + 1.70158f * q * q } else 1f
        if (pop <= 0f) continue
        val p = o + Offset(x * u, y * u); val s = u * (.6f + .4f * pop); val c = p + Offset(u / 2, u / 2); val h = lift * pop
        if (pass == 0) { val below = y + 1 < r.h && r.own[r.cell(x, y + 1)] == id; if (!below) drawRect(lerp(col, Color.Black, .35f), Offset(c.x - s / 2, c.y - s / 2 - h + s), Size(s, h)); drawRect(Color.Black.copy(alpha = .12f), Offset(c.x - s / 2 + u * .08f, c.y - s / 2 + u * .1f), Size(s, s)) }
        else { drawRect(col, Offset(c.x - s / 2, c.y - s / 2 - h), Size(s, s))
            val up = y > 0 && r.own[r.cell(x, y - 1)] == id; val leftSame = x > 0 && r.own[r.cell(x - 1, y)] == id
            if (!up) drawRect(Color.White.copy(alpha = .35f), Offset(c.x - s / 2, c.y - s / 2 - h), Size(s, u * .08f))
            if (!leftSame) drawRect(Color.White.copy(alpha = .18f), Offset(c.x - s / 2, c.y - s / 2 - h), Size(u * .07f, s))
            if ((x * 7 + y * 13) % 11 == 0) drawLine(Color.White.copy(alpha = .16f), Offset(c.x - s * .3f, c.y - h), Offset(c.x + s * .2f, c.y - h - s * .2f), u * .04f) } }
    // Trails: a dashed paper strip in a pale tint of their owner.
    for (y in 0 until r.h) for (x in 0 until r.w) { val id = r.trail[r.cell(x, y)]; if (id == 0) continue; val col = PaperLandInks[id - 1]; val p = o + Offset(x * u, y * u)
        drawRect(lerp(col, Color.White, .5f), p + Offset(u * .12f, u * .12f), Size(u * .76f, u * .76f), alpha = .9f)
        drawRect(col, p + Offset(u * .12f, u * .12f), Size(u * .76f, u * .76f), style = Stroke(u * .07f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(u * .14f, u * .1f), t * u)), alpha = .9f) }
    // The players: little paper blocks with faces, sliding between squares.
    for (m in r.movers) if (m.alive) {
        val k = m.progress.coerceIn(0f, 1f); val sx = m.x + PaperLand.DX[m.dir] * k; val sy = m.y + PaperLand.DY[m.dir] * k
        val head = o + Offset((sx + .5f) * u, (sy + .5f) * u)
        drawPaperBlock(head, u, PaperLandInks[m.id - 1], m.dir, t + m.id, m.claimed, m.bump, m.id == 1, dark)
    }
}

/** One player: a folded paper cube with two eyes looking where it goes. The player's own block wears a little crown. */
internal fun DrawScope.drawPaperBlock(c: Offset, u: Float, col: Color, dir: Int, t: Float, joy: Float, bump: Float, you: Boolean, dark: Boolean) {
    val hop = joy * sin(joy / .6f * 3.14f) * u * .5f; val s = u * (1.45f + .03f * sin(t * 6f)); val squash = 1f + bump * .4f
    val top = c - Offset(0f, u * .3f + hop)
    drawOval(Color.Black.copy(alpha = .25f), Offset(c.x - s * .55f, c.y + u * .15f), Size(s * 1.1f, u * .4f))
    val bw = s * squash; val bh = s / squash
    drawRoundRect(lerp(col, Color.Black, .35f), Offset(top.x - bw / 2, top.y - bh / 2 + u * .25f), Size(bw, bh), CornerRadius(u * .18f))
    drawRoundRect(Brush.verticalGradient(listOf(lerp(col, Color.White, .3f), col), top.y - bh / 2, top.y + bh / 2), Offset(top.x - bw / 2, top.y - bh / 2), Size(bw, bh), CornerRadius(u * .18f))
    drawRoundRect(Color.White.copy(alpha = .8f), Offset(top.x - bw / 2, top.y - bh / 2), Size(bw, bh), CornerRadius(u * .18f), style = Stroke(u * .06f))
    drawLine(Color.Black.copy(alpha = .12f), Offset(top.x - bw / 2 + u * .1f, top.y + bh * .05f), Offset(top.x + bw / 2 - u * .1f, top.y - bh * .05f), u * .04f)
    val lx = PaperLand.DX[dir] * u * .12f; val ly = PaperLand.DY[dir] * u * .1f
    for (sd in listOf(-1f, 1f)) { val e = top + Offset(sd * bw * .2f + lx * .6f, -bh * .06f + ly * .6f); drawCircle(Color.White, u * .17f, e); drawCircle(Color(0xFF2A2340), u * .09f, e + Offset(lx, ly)); drawCircle(Color.White, u * .035f, e + Offset(lx - u * .03f, ly - u * .04f)) }
    if (joy > 0f) drawArc(Color(0xFF2A2340), 20f, 140f, false, top + Offset(-u * .16f, bh * .08f), Size(u * .32f, u * .2f), style = Stroke(u * .06f, cap = StrokeCap.Round))
    if (you) { val cr = top - Offset(0f, bh / 2 + u * .12f); val p = Path().apply { moveTo(cr.x - u * .3f, cr.y + u * .12f); lineTo(cr.x - u * .3f, cr.y - u * .12f); lineTo(cr.x - u * .15f, cr.y); lineTo(cr.x, cr.y - u * .2f); lineTo(cr.x + u * .15f, cr.y); lineTo(cr.x + u * .3f, cr.y - u * .12f); lineTo(cr.x + u * .3f, cr.y + u * .12f); close() }
        drawPath(p, Color(0xFFFFD54A)); drawPath(p, Color(0xFFB8860B), style = Stroke(u * .04f)) }
}

// ==================== COVER AND GUIDE ====================

private fun DrawScope.paperDemo(t: Float, cells: Int = 10): Pair<Float, Offset> {
    drawPaperDesk(Look.dark, size.minDimension / 14f, t); val u = min(size.width, size.height * .9f) / (cells + 2f); val o = Offset((size.width - u * cells) / 2, (size.height - u * cells) / 2)
    drawRoundRect(Color.Black.copy(alpha = .25f), o + Offset(u * .2f, u * .35f), Size(u * cells, u * cells), CornerRadius(u * .3f)); drawRoundRect(if (Look.dark) Color(0xFFE9E2D6) else Color(0xFFFFFBF2), o, Size(u * cells, u * cells), CornerRadius(u * .3f))
    for (k in 0..cells) { drawLine(Color(0xFF9FC3E8).copy(alpha = .5f), o + Offset(k * u, 0f), o + Offset(k * u, cells * u), 1f); drawLine(Color(0xFF9FC3E8).copy(alpha = .5f), o + Offset(0f, k * u), o + Offset(cells * u, k * u), 1f) }
    return u to o
}

private fun DrawScope.paperCells(o: Offset, u: Float, cells: List<Pair<Int, Int>>, col: Color, trail: Boolean) {
    for ((x, y) in cells) { val p = o + Offset(x * u, y * u)
        if (trail) { drawRect(lerp(col, Color.White, .5f), p + Offset(u * .12f, u * .12f), Size(u * .76f, u * .76f)); drawRect(col, p + Offset(u * .12f, u * .12f), Size(u * .76f, u * .76f), style = Stroke(u * .07f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(u * .14f, u * .1f)))) }
        else { drawRect(lerp(col, Color.Black, .35f), p + Offset(0f, u * .78f), Size(u, u * .22f)); drawRect(col, p - Offset(0f, u * .22f), Size(u, u)) } }
}

internal val PaperLandCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    val (u, o) = paperDemo(0f, 8)
    paperCells(o, u, (1..3).flatMap { x -> (4..6).map { x to it } } + listOf(4 to 4, 5 to 4, 4 to 5, 5 to 5, 4 to 6, 5 to 6), PaperLandInks[0], false)
    paperCells(o, u, listOf(6 to 4, 6 to 3, 6 to 2, 5 to 2, 4 to 2), PaperLandInks[0], true)
    paperCells(o, u, listOf(5 to 0, 6 to 0, 7 to 0, 6 to 1, 7 to 1), PaperLandInks[1], false)
    drawPaperBlock(o + Offset(3.5f * u, 2.5f * u), u, PaperLandInks[0], 2, 0f, 0f, 0f, true, false)
    drawPaperBlock(o + Offset(1.5f * u, 1.5f * u), u, PaperLandInks[1], 0, 1f, 0f, 0f, false, false)
}

internal val PaperLandGuide = arcadeGuide(
    GuidePage("Swipe to steer", "Your coral block keeps moving. Swipe up, down, left or right to turn.", 3f) { t, _ ->
        val (u, o) = paperDemo(t); paperCells(o, u, (3..5).flatMap { x -> (6..8).map { x to it } }, PaperLandInks[0], false)
        val k = (t / 3f); val x = 4f; val y = 7f - k * 5f; drawPaperBlock(o + Offset((x + .5f) * u, (y + .5f) * u), u, PaperLandInks[0], 3, t, 0f, 0f, true, Look.dark)
        if (t > .6f && t < 1.6f) { val f = matchEase(t, .6f, 1.4f); drawFinger(o + Offset(u * (6f + 2f * f), u * 3f), size.width * .16f, 1f, true) }
    },
    GuidePage("Leave a trail", "Off your land you leave a trail. Come back home to close the loop.", 3.4f) { t, _ ->
        val (u, o) = paperDemo(t); paperCells(o, u, (3..5).flatMap { x -> (6..8).map { x to it } }, PaperLandInks[0], false)
        val path = listOf(5 to 5, 5 to 4, 5 to 3, 6 to 3, 7 to 3, 7 to 4, 7 to 5, 7 to 6, 6 to 6); val n = ((t / 3f) * path.size).toInt().coerceAtMost(path.size - 1)
        paperCells(o, u, path.take(n), PaperLandInks[0], true); val (hx, hy) = path[n]; drawPaperBlock(o + Offset((hx + .5f) * u, (hy + .5f) * u), u, PaperLandInks[0], 0, t, 0f, 0f, true, Look.dark)
    },
    GuidePage("Claim the inside", "Everything your loop closes in turns into your land. Claim the level's share to win.", 3f) { t, _ ->
        val (u, o) = paperDemo(t); val grown = t > .8f
        paperCells(o, u, (3..5).flatMap { x -> (6..8).map { x to it } } + if (grown) (5..7).flatMap { x -> (3..6).map { x to it } } else emptyList(), PaperLandInks[0], false)
        if (!grown) paperCells(o, u, listOf(5 to 5, 5 to 4, 5 to 3, 6 to 3, 7 to 3, 7 to 4, 7 to 5, 7 to 6), PaperLandInks[0], true)
        drawPaperBlock(o + Offset(6.5f * u, 6.5f * u), u, PaperLandInks[0], 2, t, if (grown) (1.4f - t).coerceIn(0f, .6f) else 0f, 0f, true, Look.dark)
    },
    GuidePage("Cut their trails", "Run over a rival's trail to knock them out. Keep your own trail short: if it is cut, you are out.", 3f) { t, _ ->
        val (u, o) = paperDemo(t); paperCells(o, u, (6..8).flatMap { x -> (1..3).map { x to it } }, PaperLandInks[1], false)
        val cut = t > 1.4f; if (!cut) paperCells(o, u, listOf(6 to 4, 6 to 5, 6 to 6, 5 to 6, 4 to 6), PaperLandInks[1], true)
        if (!cut) drawPaperBlock(o + Offset(3.5f * u, 6.5f * u), u, PaperLandInks[1], 2, t, 0f, 0f, false, Look.dark)
        val y = 9f - min(1f, t / 1.4f) * 3.5f; drawPaperBlock(o + Offset(5.5f * u, (y + .5f) * u), u, PaperLandInks[0], 3, t, 0f, 0f, true, Look.dark)
    }
)
