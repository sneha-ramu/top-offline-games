package com.topgames.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.*
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

// =====================================================================================
// WORLD SPORTS & HALL CLASSICS (India, UK & US Top-Played):
//   1. Super Over Cricket         (India #1 — 6-Ball Chase, Pitch Timing, Loft/Drive, Sixers!)
//   2. Pub Snooker 147            (UK #1 — Red & Color Break Scoring, Dotted Aim Cue)
//   3. Bingo 75-Ball Hall         (UK & US — 5x5 B-I-N-G-O Card, Ball Caller & Daub)
//   4. American Football FG       (US — Crosswind Goalposts, Oscillating Kick & Yardage)
//   5. Baseball Home Run Derby    (US — Pitch Timing Ring, Fastballs & Stadium Home Runs)
// =====================================================================================

// =====================================================================================
// 1. SUPER OVER CRICKET (India #1)
// =====================================================================================

@Composable
fun SuperOverCricketEngine(game: VaultGame, store: TopGamesStore) {
    val state by store.state.collectAsState()
    val activeLevel = remember(game.id, state.gameSessionKey) {
        store.statsFor(game).currentLevel.coerceAtLeast(1)
    }
    val diff = remember(activeLevel) { InfiniteLevelDifficulty.forLevel(activeLevel, gameNumber = game.number) }
    val targetRuns = (12 + activeLevel * 3).coerceAtMost(32)
    var roundIdx by remember(state.gameSessionKey, activeLevel) { mutableStateOf(0) }
    val matchKey = "${state.gameSessionKey}-$activeLevel-$roundIdx"

    var runs by remember(matchKey) { mutableStateOf(0) }
    var wickets by remember(matchKey) { mutableStateOf(0) } // 2 wickets in Super Over
    var ballsLeft by remember(matchKey) { mutableStateOf(6) }
    var loftShot by remember(matchKey) { mutableStateOf(true) } // true=Loft (6 risk), false=Drive (4 safe)
    var bowling by remember(matchKey) { mutableStateOf(false) }
    var ballProg by remember(matchKey) { mutableStateOf(0f) } // 0 = bowler hand, 0.78..0.88 = sweet spot, 1.0 = stumps
    var callout by remember(matchKey) { mutableStateOf("Tap BOWL, then SWING in the Gold Zone!") }
    var overLog by remember(matchKey) { mutableStateOf<List<String>>(emptyList()) }
    var finished by remember(matchKey) { mutableStateOf(false) }

    val speed = (0.72f + activeLevel * 0.08f).coerceAtMost(1.38f)

    fun recordBall(scored: Int, isOut: Boolean, label: String) {
        bowling = false
        ballProg = 0f
        ballsLeft = (ballsLeft - 1).coerceAtLeast(0)
        runs += scored
        if (isOut) wickets++
        overLog = overLog + label
        callout = label
        if (runs >= targetRuns && !finished) {
            finished = true
            store.playGood(4)
            store.speakPraise("Sixer! Match Won!")
            store.recordVaultWin(game, 320 + runs * 12 + ballsLeft * 35, "Super Over Won! Chased $runs/$targetRuns with $ballsLeft balls left!")
        } else if ((wickets >= 2 || ballsLeft <= 0) && !finished) {
            finished = true
            store.playError()
            store.recordVaultLoss(game, "Innings Over!", "Scored $runs/$wickets (needed $targetRuns). Time the gold zone!")
        }
    }

    LaunchedEffect(matchKey, bowling, finished) {
        if (!bowling || finished) return@LaunchedEffect
        while (bowling && !finished) {
            delay(16L)
            ballProg += speed * 0.016f
            if (ballProg >= 1.02f) {
                store.playError()
                recordBall(0, isOut = true, label = "BOWLED! (W)")
            }
        }
    }

    fun swingBat() {
        if (finished) return
        if (!bowling) {
            bowling = true
            ballProg = 0.05f
            callout = "Ball incoming… Watch the Gold Crease!"
            store.playTap()
            return
        }
        val dist = abs(ballProg - 0.82f)
        when {
            dist <= 0.065f -> {
                val r = if (loftShot) 6 else 4
                store.playGood(if (r == 6) 4 else 2)
                if (r == 6) store.speakPraise("Huge Six!") else store.speakPraise("Cracking Four!")
                recordBall(r, false, if (r == 6) "MASSIVE SIX! (6)" else "CRACKING FOUR! (4)")
            }
            dist <= 0.14f -> {
                val r = if (loftShot) 4 else 2
                store.playGood(1)
                recordBall(r, false, if (r == 4) "BOUNDARY FOUR! (4)" else "GOOD TWO! (2)")
            }
            dist <= 0.23f -> {
                store.playWoodPieceThud()
                recordBall(1, false, "QUICK SINGLE (1)")
            }
            else -> {
                store.playError()
                recordBall(0, isOut = loftShot, label = if (loftShot) "CAUGHT OUT! (W)" else "DOT BALL (0)")
            }
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 390.dp).fillMaxSize().padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf(
            "Runs" to "$runs/$targetRuns",
            "Wkts" to "$wickets/2",
            "Balls" to "$ballsLeft left"
        ))
        B5TierProgress(
            left = "Lv.$activeLevel • ${diff.tier.label} Super Over",
            right = if (overLog.isEmpty()) "6 Balls to Chase" else overLog.joinToString(" "),
            progress = (runs.toFloat() / targetRuns).coerceIn(0.04f, 1f)
        )
        B5TurnPill(callout, if (callout.contains("SIX") || callout.contains("FOUR")) VaultPalette.Emerald else VaultPalette.Gold)

        // Floodlit Cricket Stadium Pitch
        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF14532D),
            shadowElevation = 15.dp,
            border = BorderStroke(2.2.dp, VaultPalette.Gold)
        ) {
            Canvas(Modifier.fillMaxSize()) {
                // Lush stadium outfield rings
                drawRect(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF22C55E), Color(0xFF15803D), Color(0xFF14532D))))
                drawCircle(Color.White.copy(alpha = 0.25f), size.width * 0.48f, Offset(size.width / 2f, size.height * 0.52f), style = Stroke(3f))
                // 22-yard tan cricket pitch strip
                val pw = size.width * 0.34f
                val px = (size.width - pw) / 2f
                drawRoundRect(Color(0xFFD6B98C), Offset(px, size.height * 0.14f), Size(pw, size.height * 0.76f), CornerRadius(12f, 12f))
                // Golden Sweet-Spot Batting Crease Zone
                val sweetY = size.height * 0.75f
                drawRect(VaultPalette.Gold.copy(alpha = 0.35f), Offset(px, sweetY - 22f), Size(pw, 44f))
                drawLine(Color.White, Offset(px, sweetY), Offset(px + pw, sweetY), strokeWidth = 3f)
                // 3 Wooden Stumps at top & bottom
                for (i in -1..1) {
                    drawLine(Color(0xFF78350F), Offset(size.width / 2f + i * 11f, size.height * 0.14f), Offset(size.width / 2f + i * 11f, size.height * 0.18f), strokeWidth = 4f)
                    drawLine(VaultPalette.Gold, Offset(size.width / 2f + i * 13f, size.height * 0.85f), Offset(size.width / 2f + i * 13f, size.height * 0.90f), strokeWidth = 5f)
                }
                // Incoming Red Leather Cricket Ball
                val by = size.height * (0.16f + ballProg * 0.72f)
                val bRad = 9f + ballProg * 10f
                if (bowling || ballProg > 0f) {
                    drawCircle(Color(0xFFDC2626), bRad, Offset(size.width / 2f, by))
                    drawCircle(Color.White, bRad * 0.25f, Offset(size.width / 2f - 3f, by - 3f))
                }
            }
        }

        B5ModePills(listOf("💥 LOFT (Six / Risk)", "🏏 DRIVE (Four / Safe)"), if (loftShot) 0 else 1) {
            loftShot = (it == 0); store.playTap()
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            B5PrimaryButton(if (bowling) "SWING BAT!" else "BOWL BALL", Icons.Rounded.SportsCricket, Modifier.weight(1.35f), enabled = !finished) {
                swingBat()
            }
            B5ToolButton("New", Icons.Rounded.Refresh, Modifier.weight(0.7f)) {
                store.playTap(); roundIdx++
            }
        }
    }
}

// =====================================================================================
// 2. PUB SNOOKER 147 (UK #1 Cue Sport)
// =====================================================================================

private data class SnookerBall(val id: Int, val x: Float, val y: Float, val vx: Float, val vy: Float, val pts: Int, val colorHex: Long, val potted: Boolean = false)

@Composable
fun PubSnooker147Engine(game: VaultGame, store: TopGamesStore) {
    val state by store.state.collectAsState()
    val activeLevel = remember(game.id, state.gameSessionKey) {
        store.statsFor(game).currentLevel.coerceAtLeast(1)
    }
    val diff = remember(activeLevel) { InfiniteLevelDifficulty.forLevel(activeLevel, gameNumber = game.number) }
    val targetBreak = 18 + activeLevel * 6
    var roundIdx by remember(state.gameSessionKey, activeLevel) { mutableStateOf(0) }
    val matchKey = "${state.gameSessionKey}-$activeLevel-$roundIdx"

    var cue by remember(matchKey) { mutableStateOf(Offset(0.50f, 0.78f)) }
    var cueVel by remember(matchKey) { mutableStateOf(Offset.Zero) }
    var balls by remember(matchKey) {
        mutableStateOf(
            listOf(
                SnookerBall(1, 0.50f, 0.26f, 0f, 0f, 1, 0xFFDC2626),
                SnookerBall(2, 0.44f, 0.32f, 0f, 0f, 1, 0xFFDC2626),
                SnookerBall(3, 0.56f, 0.32f, 0f, 0f, 1, 0xFFDC2626),
                SnookerBall(4, 0.36f, 0.46f, 0f, 0f, 2, 0xFFFACC15), // Yellow 2
                SnookerBall(5, 0.64f, 0.46f, 0f, 0f, 3, 0xFF22C55E), // Green 3
                SnookerBall(6, 0.50f, 0.48f, 0f, 0f, 5, 0xFF2563EB), // Blue 5
                SnookerBall(7, 0.50f, 0.16f, 0f, 0f, 7, 0xFF0F172A)  // Black 7
            )
        )
    }
    var aimVec by remember(matchKey) { mutableStateOf(Offset(0f, -0.18f)) }
    var moving by remember(matchKey) { mutableStateOf(false) }
    var breakPts by remember(matchKey) { mutableStateOf(0) }
    var shotsLeft by remember(matchKey) { mutableStateOf(10) }
    var finished by remember(matchKey) { mutableStateOf(false) }

    val pockets = listOf(
        Offset(0.05f, 0.05f), Offset(0.95f, 0.05f),
        Offset(0.04f, 0.50f), Offset(0.96f, 0.50f),
        Offset(0.05f, 0.95f), Offset(0.95f, 0.95f)
    )

    fun shoot() {
        if (moving || finished || shotsLeft <= 0) return
        shotsLeft--
        cueVel = Offset((aimVec.x * 5.8f).coerceIn(-1.1f, 1.1f), (aimVec.y * 5.8f).coerceIn(-1.1f, 1.1f))
        moving = true
        store.playWoodPieceThud()
    }

    LaunchedEffect(matchKey, moving, finished) {
        if (!moving || finished) return@LaunchedEffect
        while (moving && !finished) {
            delay(16L)
            val dt = 0.016f
            var cx = cue.x + cueVel.x * dt
            var cy = cue.y + cueVel.y * dt
            var cvx = cueVel.x * 0.975f
            var cvy = cueVel.y * 0.975f
            if (cx < 0.06f || cx > 0.94f) { cx = cx.coerceIn(0.06f, 0.94f); cvx = -cvx * 0.85f }
            if (cy < 0.06f || cy > 0.94f) { cy = cy.coerceIn(0.06f, 0.94f); cvy = -cvy * 0.85f }

            val nextBalls = balls.map { b ->
                if (b.potted) return@map b
                var bx = b.x + b.vx * dt; var by = b.y + b.vy * dt
                var bvx = b.vx * 0.975f; var bvy = b.vy * 0.975f
                if (bx < 0.06f || bx > 0.94f) { bx = bx.coerceIn(0.06f, 0.94f); bvx = -bvx * 0.85f }
                if (by < 0.06f || by > 0.94f) { by = by.coerceIn(0.06f, 0.94f); bvy = -bvy * 0.85f }
                // Cue-to-ball elastic impulse
                val d = hypot(bx - cx, by - cy)
                if (d < 0.068f && d > 0.001f) {
                    val nx = (bx - cx) / d; val ny = (by - cy) / d
                    val imp = (cvx - bvx) * nx + (cvy - bvy) * ny
                    if (imp > 0f) {
                        bvx += nx * imp * 0.95f; bvy += ny * imp * 0.95f
                        cvx -= nx * imp * 0.55f; cvy -= ny * imp * 0.55f
                        store.playClack()
                    }
                }
                if (pockets.any { hypot(bx - it.x, by - it.y) < 0.075f }) {
                    breakPts += b.pts
                    store.playGood(if (b.pts >= 5) 3 else 1)
                    b.copy(potted = true, vx = 0f, vy = 0f)
                } else {
                    b.copy(x = bx, y = by, vx = bvx, vy = bvy)
                }
            }
            cue = Offset(cx, cy)
            cueVel = Offset(cvx, cvy)
            balls = nextBalls

            if (breakPts >= targetBreak && !finished) {
                finished = true; moving = false
                store.recordVaultWin(game, 340 + breakPts * 12, "Century Break Form! Scored $breakPts pts!")
                return@LaunchedEffect
            }
            val anyRolling = hypot(cvx, cvy) > 0.025f || nextBalls.any { !it.potted && hypot(it.vx, it.vy) > 0.025f }
            if (!anyRolling) {
                moving = false; cueVel = Offset.Zero
                if (shotsLeft <= 0 && !finished) {
                    finished = true
                    store.recordVaultLoss(game, "Frame Over", "Scored $breakPts/$targetBreak pts. Pot high-value colors!")
                }
            }
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 390.dp).fillMaxSize().padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf(
            "Break" to "$breakPts/$targetBreak",
            "Shots" to "$shotsLeft",
            "Left" to "${balls.count { !it.potted }}"
        ))
        B5TierProgress(
            left = "Lv.$activeLevel • ${diff.tier.label} Snooker",
            right = "Red=1 • Blue=5 • Black=7",
            progress = (breakPts.toFloat() / targetBreak).coerceIn(0.04f, 1f)
        )

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .pointerInput(matchKey, moving, finished) {
                    detectDragGestures(
                        onDrag = { change, drag ->
                            if (!moving && !finished) {
                                change.consume()
                                aimVec = Offset(
                                    (aimVec.x - drag.x / size.width).coerceIn(-0.24f, 0.24f),
                                    (aimVec.y - drag.y / size.height).coerceIn(-0.24f, 0.24f)
                                )
                            }
                        },
                        onDragEnd = { shoot() }
                    )
                },
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF0A4D2E),
            shadowElevation = 15.dp,
            border = BorderStroke(3.dp, Color(0xFF78350F))
        ) {
            Canvas(Modifier.fillMaxSize()) {
                drawRect(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF15803D), Color(0xFF064E3B))))
                pockets.forEach { p -> drawCircle(Color(0xFF0B0E14), 17f, Offset(p.x * size.width, p.y * size.height)) }
                val cp = Offset(cue.x * size.width, cue.y * size.height)
                if (!moving && !finished) {
                    val len = hypot(aimVec.x, aimVec.y).coerceAtLeast(0.01f)
                    val ux = aimVec.x / len; val uy = aimVec.y / len
                    drawLine(
                        Color.White.copy(alpha = 0.8f),
                        Offset(cp.x + ux * 16f, cp.y + uy * 16f),
                        Offset(cp.x + aimVec.x * size.width * 1.6f, cp.y + aimVec.y * size.height * 1.6f),
                        strokeWidth = 3f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f))
                    )
                }
                balls.filter { !it.potted }.forEach { b ->
                    val bp = Offset(b.x * size.width, b.y * size.height)
                    drawCircle(Color(b.colorHex), 13f, bp)
                    drawCircle(Color.White.copy(alpha = 0.35f), 4f, Offset(bp.x - 4f, bp.y - 4f))
                }
                drawCircle(Color.White, 13f, cp)
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            B5PrimaryButton("STRIKE CUE", Icons.Rounded.SportsBaseball, Modifier.weight(1.3f), enabled = !moving && !finished && shotsLeft > 0) { shoot() }
            B5ToolButton("New", Icons.Rounded.Refresh, Modifier.weight(0.75f)) { store.playTap(); roundIdx++ }
        }
    }
}

// =====================================================================================
// 3. BINGO 75-BALL HALL (UK & US Classic)
// =====================================================================================

@Composable
fun Bingo75HallEngine(game: VaultGame, store: TopGamesStore) {
    val state by store.state.collectAsState()
    val activeLevel = remember(game.id, state.gameSessionKey) {
        store.statsFor(game).currentLevel.coerceAtLeast(1)
    }
    val diff = remember(activeLevel) { InfiniteLevelDifficulty.forLevel(activeLevel, gameNumber = game.number) }
    var roundIdx by remember(state.gameSessionKey, activeLevel) { mutableStateOf(0) }
    val matchKey = "${state.gameSessionKey}-$activeLevel-$roundIdx"

    val card = remember(matchKey) {
        val rnd = Random(activeLevel * 97 + roundIdx * 31 + 75)
        val cols = List(5) { c -> ((c * 15 + 1)..(c * 15 + 15)).shuffled(rnd).take(5) }
        List(25) { i -> if (i == 12) 0 else cols[i % 5][i / 5] }
    }
    val callDeck = remember(matchKey) { (1..75).shuffled(Random(activeLevel * 53 + roundIdx * 17 + 12)) }
    var drawCount by remember(matchKey) { mutableStateOf(1) }
    var daubed by remember(matchKey) { mutableStateOf(setOf(12)) } // center FREE star
    var finished by remember(matchKey) { mutableStateOf(false) }

    val calledSet = remember(drawCount, callDeck) { callDeck.take(drawCount).toSet() }
    val currentBall = callDeck[(drawCount - 1).coerceIn(0, callDeck.lastIndex)]
    val ballLetter = "BINGO"[(currentBall - 1) / 15]

    fun hasBingo(): Boolean {
        for (r in 0..4) if ((0..4).all { c -> (r * 5 + c) in daubed }) return true
        for (c in 0..4) if ((0..4).all { r -> (r * 5 + c) in daubed }) return true
        if ((0..4).all { i -> (i * 5 + i) in daubed }) return true
        if ((0..4).all { i -> (i * 5 + (4 - i)) in daubed }) return true
        return false
    }

    Column(
        modifier = Modifier.widthIn(max = 390.dp).fillMaxSize().padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf(
            "Ball" to "$ballLetter-$currentBall",
            "Called" to "$drawCount/75",
            "Daubed" to "${daubed.size}/25"
        ))
        B5TierProgress(
            left = "Lv.$activeLevel • ${diff.tier.label} Bingo Hall",
            right = "Complete Any Line → BINGO!",
            progress = (daubed.size / 12f).coerceIn(0.08f, 1f)
        )

        Surface(
            modifier = Modifier.fillMaxWidth().aspectRatio(0.92f),
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFFFAF6EE),
            shadowElevation = 15.dp,
            border = BorderStroke(2.4.dp, VaultPalette.Gold)
        ) {
            Column(Modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                // B I N G O Header
                Row(Modifier.fillMaxWidth().height(34.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("B" to 0xFFDC2626, "I" to 0xFF0284C7, "N" to 0xFF16A34A, "G" to 0xFFD97706, "O" to 0xFF7C3AED).forEach { (ch, hex) ->
                        Surface(modifier = Modifier.weight(1f).fillMaxHeight(), shape = RoundedCornerShape(8.dp), color = Color(hex)) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(ch, fontSize = 18.sp, fontWeight = FontWeight.Black, color = Color.White)
                            }
                        }
                    }
                }
                for (r in 0..4) {
                    Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        for (c in 0..4) {
                            val idx = r * 5 + c
                            val num = card[idx]
                            val isDaub = idx in daubed
                            val isCallable = num in calledSet
                            Surface(
                                onClick = {
                                    if (!finished && !isDaub && isCallable) {
                                        daubed = daubed + idx
                                        store.playChipClink()
                                        if (hasBingo()) {
                                            finished = true
                                            store.playGood(4)
                                            store.speakPraise("Bingo!")
                                            store.recordVaultWin(game, 380 + (75 - drawCount) * 6, "BINGO! Completed a line in $drawCount balls!")
                                        }
                                    } else if (!isDaub) {
                                        store.playError()
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                color = when {
                                    isDaub -> VaultPalette.Gold
                                    isCallable -> Color(0xFFDBEAFE)
                                    else -> Color.White
                                },
                                border = BorderStroke(if (isCallable && !isDaub) 2.dp else 1.dp, if (isCallable && !isDaub) VaultPalette.Sky else Color(0xFFCBD5E1)),
                                modifier = Modifier.weight(1f).fillMaxHeight()
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        if (num == 0) "★" else "$num",
                                        fontSize = if (num == 0) 24.sp else 18.sp,
                                        fontWeight = FontWeight.Black,
                                        color = if (isDaub) Color(0xFF0B0E14) else Color(0xFF0F172A)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            B5PrimaryButton("NEXT BALL", Icons.Rounded.Casino, Modifier.weight(1.3f), enabled = !finished && drawCount < 75) {
                drawCount++; store.playTap()
            }
            B5ToolButton("New Card", Icons.Rounded.Refresh, Modifier.weight(0.8f)) {
                store.playTap(); roundIdx++
            }
        }
    }
}

// =====================================================================================
// 4. AMERICAN FOOTBALL FIELD GOAL (US Favorite)
// =====================================================================================

@Composable
fun AmericanFootballFgEngine(game: VaultGame, store: TopGamesStore) {
    val state by store.state.collectAsState()
    val activeLevel = remember(game.id, state.gameSessionKey) {
        store.statsFor(game).currentLevel.coerceAtLeast(1)
    }
    val diff = remember(activeLevel) { InfiniteLevelDifficulty.forLevel(activeLevel, gameNumber = game.number) }
    var roundIdx by remember(state.gameSessionKey, activeLevel) { mutableStateOf(0) }
    val matchKey = "${state.gameSessionKey}-$activeLevel-$roundIdx"

    var kickNum by remember(matchKey) { mutableStateOf(0) }
    var made by remember(matchKey) { mutableStateOf(0) }
    var phase by remember(matchKey) { mutableStateOf(0f) }
    var wind by remember(matchKey) { mutableStateOf(((activeLevel % 5) - 2) * 0.04f) }
    var callout by remember(matchKey) { mutableStateOf("Time the kicking meter between the uprights!") }
    var finished by remember(matchKey) { mutableStateOf(false) }

    LaunchedEffect(matchKey, finished) {
        while (!finished) {
            delay(16L)
            phase += 0.016f * (2.2f + activeLevel * 0.28f)
        }
    }
    val aimOffset = sin(phase) * 0.36f // -0.36..+0.36

    fun kick() {
        if (finished || kickNum >= 5) return
        kickNum++
        val finalX = aimOffset + wind
        val isGood = abs(finalX) <= 0.145f
        if (isGood) {
            made++
            callout = "IT'S GOOD! +3 PTS! ($made/$kickNum)"
            store.playGood(made)
        } else {
            callout = if (finalX < 0f) "WIDE LEFT!" else "WIDE RIGHT!"
            store.playError()
        }
        wind = (Random(activeLevel * 31 + kickNum * 17).nextFloat() - 0.5f) * (0.06f + activeLevel * 0.015f)
        if (kickNum >= 5 && !finished) {
            finished = true
            if (made >= 3) store.recordVaultWin(game, 260 + made * 60, "Clutch Kicker! Made $made/5 Field Goals!")
            else store.recordVaultLoss(game, "Short of Goal", "Made $made/5 (need 3 to win). Watch the wind!")
        }
    }

    val windMph = (abs(wind) * 140).toInt()
    val windDir = if (wind >= 0f) "→" else "←"

    Column(
        modifier = Modifier.widthIn(max = 390.dp).fillMaxSize().padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf(
            "Made" to "$made/3",
            "Kicks" to "$kickNum/5",
            "Wind" to "$windDir ${windMph}mph"
        ))
        B5TierProgress(
            left = "Lv.$activeLevel • ${25 + kickNum * 5} Yard Line",
            right = "Make 3/5 to Win",
            progress = made / 3f
        )
        B5TurnPill(callout, if (callout.contains("GOOD")) VaultPalette.Emerald else VaultPalette.Gold)

        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF14532D),
            shadowElevation = 15.dp,
            border = BorderStroke(2.2.dp, VaultPalette.Gold)
        ) {
            Canvas(Modifier.fillMaxSize()) {
                drawRect(Brush.verticalGradient(listOf(Color(0xFF0F172A), Color(0xFF1E3A8A))), size = Size(size.width, size.height * 0.48f))
                drawRect(Brush.verticalGradient(listOf(Color(0xFF16A34A), Color(0xFF15803D))), Offset(0f, size.height * 0.48f), Size(size.width, size.height * 0.52f))
                // Golden Y Goalposts
                val cx = size.width / 2f
                val postY = size.height * 0.44f
                val halfW = size.width * 0.16f
                drawLine(VaultPalette.Gold, Offset(cx, size.height * 0.56f), Offset(cx, postY), strokeWidth = 10f)
                drawLine(VaultPalette.Gold, Offset(cx - halfW, postY), Offset(cx + halfW, postY), strokeWidth = 10f)
                drawLine(VaultPalette.Gold, Offset(cx - halfW, postY), Offset(cx - halfW, size.height * 0.14f), strokeWidth = 9f, cap = StrokeCap.Round)
                drawLine(VaultPalette.Gold, Offset(cx + halfW, postY), Offset(cx + halfW, size.height * 0.14f), strokeWidth = 9f, cap = StrokeCap.Round)
                // Aiming arrow
                val ax = cx + aimOffset * size.width
                drawLine(VaultPalette.Sky, Offset(cx, size.height * 0.84f), Offset(ax, size.height * 0.34f), strokeWidth = 5f, cap = StrokeCap.Round)
                // Football on tee
                drawOval(Color(0xFF78350F), Offset(cx - 16f, size.height * 0.80f), Size(32f, 44f))
                drawLine(Color.White, Offset(cx, size.height * 0.815f), Offset(cx, size.height * 0.855f), strokeWidth = 3f)
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            B5PrimaryButton("KICK FIELD GOAL!", Icons.Rounded.SportsFootball, Modifier.weight(1.3f), enabled = !finished && kickNum < 5) { kick() }
            B5ToolButton("New", Icons.Rounded.Refresh, Modifier.weight(0.75f)) { store.playTap(); roundIdx++ }
        }
    }
}

// =====================================================================================
// 5. BASEBALL HOME RUN DERBY (US Favorite)
// =====================================================================================

@Composable
fun BaseballHomeRunEngine(game: VaultGame, store: TopGamesStore) {
    val state by store.state.collectAsState()
    val activeLevel = remember(game.id, state.gameSessionKey) {
        store.statsFor(game).currentLevel.coerceAtLeast(1)
    }
    val diff = remember(activeLevel) { InfiniteLevelDifficulty.forLevel(activeLevel, gameNumber = game.number) }
    val targetHr = 4
    var roundIdx by remember(state.gameSessionKey, activeLevel) { mutableStateOf(0) }
    val matchKey = "${state.gameSessionKey}-$activeLevel-$roundIdx"

    var homeRuns by remember(matchKey) { mutableStateOf(0) }
    var outs by remember(matchKey) { mutableStateOf(0) }
    var pitching by remember(matchKey) { mutableStateOf(false) }
    var pitchProg by remember(matchKey) { mutableStateOf(0f) }
    var callout by remember(matchKey) { mutableStateOf("Tap PITCH, then SWING in the Gold Ring!") }
    var finished by remember(matchKey) { mutableStateOf(false) }

    val speed = (0.78f + activeLevel * 0.09f).coerceAtMost(1.45f)

    LaunchedEffect(matchKey, pitching, finished) {
        if (!pitching || finished) return@LaunchedEffect
        while (pitching && !finished) {
            delay(16L)
            pitchProg += speed * 0.016f
            if (pitchProg >= 1.04f) {
                pitching = false; pitchProg = 0f; outs++
                callout = "STRIKE! Called Out ($outs/3)"
                store.playError()
                if (outs >= 3 && !finished) {
                    finished = true
                    store.recordVaultLoss(game, "3 Outs!", "Hit $homeRuns/$targetHr Home Runs. Swing on gold!")
                }
            }
        }
    }

    fun swing() {
        if (finished) return
        if (!pitching) {
            pitching = true; pitchProg = 0.05f
            callout = "Fastball incoming… SWING!"
            store.playTap()
            return
        }
        val dist = abs(pitchProg - 0.80f)
        pitching = false; pitchProg = 0f
        if (dist <= 0.11f) {
            homeRuns++
            val ft = 395 + ((0.11f - dist) * 900).toInt()
            callout = "HOME RUN! ${ft}ft BOMB! ($homeRuns/$targetHr)"
            store.playGood(homeRuns)
            store.speakPraise("Home Run!")
            if (homeRuns >= targetHr && !finished) {
                finished = true
                store.recordVaultWin(game, 340 + (3 - outs) * 60, "Derby Champion! Crushed $targetHr Home Runs!")
            }
        } else {
            outs++
            callout = "POP OUT! ($outs/3 Outs)"
            store.playError()
            if (outs >= 3 && !finished) {
                finished = true
                store.recordVaultLoss(game, "3 Outs!", "Hit $homeRuns/$targetHr Home Runs. Try again!")
            }
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 390.dp).fillMaxSize().padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf(
            "Home Runs" to "$homeRuns/$targetHr",
            "Outs" to "$outs/3",
            "Tier" to diff.tier.label
        ))
        B5TierProgress(
            left = "Lv.$activeLevel • Home Run Derby",
            right = "Crush $targetHr Home Runs",
            progress = homeRuns.toFloat() / targetHr
        )
        B5TurnPill(callout, if (callout.contains("HOME RUN")) VaultPalette.Emerald else VaultPalette.Gold)

        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF14532D),
            shadowElevation = 15.dp,
            border = BorderStroke(2.2.dp, VaultPalette.Gold)
        ) {
            Canvas(Modifier.fillMaxSize()) {
                drawRect(Brush.verticalGradient(listOf(Color(0xFF1E3A8A), Color(0xFF15803D), Color(0xFF14532D))))
                // Baseball infield dirt arc & home plate
                drawCircle(Color(0xFFB45309), size.width * 0.44f, Offset(size.width / 2f, size.height * 0.85f))
                // Glowing Gold Strike Zone Ring
                val ringCenter = Offset(size.width / 2f, size.height * 0.72f)
                drawCircle(VaultPalette.Gold.copy(alpha = 0.25f), 46f, ringCenter)
                drawCircle(VaultPalette.Gold, 46f, ringCenter, style = Stroke(4f))
                // Incoming Baseball
                if (pitching) {
                    val by = size.height * (0.20f + pitchProg * 0.64f)
                    val rad = 8f + pitchProg * 18f
                    drawCircle(Color.White, rad, Offset(size.width / 2f, by))
                    drawCircle(Color(0xFFDC2626), rad, Offset(size.width / 2f, by), style = Stroke(2.5f))
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            B5PrimaryButton(if (pitching) "SWING!" else "PITCH BALL", Icons.Rounded.SportsBaseball, Modifier.weight(1.3f), enabled = !finished) { swing() }
            B5ToolButton("New", Icons.Rounded.Refresh, Modifier.weight(0.75f)) { store.playTap(); roundIdx++ }
        }
    }
}
