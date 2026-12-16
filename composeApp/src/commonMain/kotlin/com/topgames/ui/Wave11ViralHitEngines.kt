package com.topgames.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.TopGamesStore
import com.topgames.core.VaultGame
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

// ==================== WAVE 11 ENGINE 28: 4-PLAYER COLOR MATCH CARDS (SKIP / REVERSE / +2 / WILD / +4) ====================
private data class ColorCard(
    val uid: Int,
    val colorIdx: Int, // 0=Red, 1=Blue, 2=Green, 3=Gold, 4=Wild
    val kind: String   // "0".."9", "SKIP", "REV", "+2", "WILD", "+4"
)

@Composable
fun ColorMatch4PCardsEngine(game: VaultGame, store: TopGamesStore) {
    val cardColors = remember {
        listOf(Color(0xFFDC2626), Color(0xFF2563EB), Color(0xFF16A34A), Color(0xFFEAB308), Color(0xFF1E293B))
    }
    val colorNames = remember { listOf("Red", "Blue", "Green", "Gold", "Wild") }
    val seatNames = remember { listOf("You", "West", "North", "East") }

    val sessionKey = store.state.value.gameSessionKey
    val activeLevel = remember(game.id, sessionKey) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val levelProfile = remember(activeLevel) { com.topgames.core.InfiniteLevelDifficulty.forLevel(activeLevel, gameNumber = game.number) }
    var roundSeed by remember(game.id, sessionKey) { mutableStateOf(activeLevel * 17 + 1) }

    fun freshDeck(seed: Int): MutableList<ColorCard> {
        val list = mutableListOf<ColorCard>()
        var id = 1
        for (c in 0..3) {
            for (n in 0..9) list += ColorCard(id++, c, "$n")
            list += ColorCard(id++, c, "SKIP")
            list += ColorCard(id++, c, "REV")
            list += ColorCard(id++, c, "+2")
        }
        repeat(4) { list += ColorCard(id++, 4, "WILD") }
        repeat(3) { list += ColorCard(id++, 4, "+4") }
        list.shuffle(Random(game.number * 97 + seed * 53))
        return list
    }

    var deck by remember(game.id, sessionKey, roundSeed) { mutableStateOf(freshDeck(roundSeed).drop(29)) }
    var hands by remember(game.id, sessionKey, roundSeed) {
        val d = freshDeck(roundSeed)
        val playerCards = if (activeLevel <= 2) 6 else 7
        mutableStateOf(listOf(d.subList(0, playerCards).toList(), d.subList(7, 14).toList(), d.subList(14, 21).toList(), d.subList(21, 28).toList()))
    }
    var topCard by remember(game.id, sessionKey, roundSeed) {
        val first = freshDeck(roundSeed)[28]
        mutableStateOf(if (first.colorIdx == 4) first.copy(colorIdx = 0, kind = "5") else first)
    }
    var activeColor by remember(game.id, sessionKey, roundSeed) { mutableStateOf(topCard.colorIdx.coerceIn(0, 3)) }
    var turn by remember(game.id, sessionKey, roundSeed) { mutableStateOf(0) }
    var direction by remember(game.id, sessionKey, roundSeed) { mutableStateOf(1) } // 1=CW, -1=CCW
    var pendingWildCard by remember(game.id, sessionKey, roundSeed) { mutableStateOf<ColorCard?>(null) }
    var finished by remember(game.id, sessionKey, roundSeed) { mutableStateOf(false) }
    var status by remember(game.id, sessionKey, roundSeed) { mutableStateOf("Lv.$activeLevel ${levelProfile.tier.label} • Tap any lifted glowing card to play!") }

    fun canPlay(card: ColorCard): Boolean =
        card.colorIdx == 4 || card.colorIdx == activeColor || card.kind == topCard.kind

    fun drawCards(seat: Int, count: Int) {
        var curDeck = deck.toMutableList()
        if (curDeck.size < count) curDeck.addAll(freshDeck(roundSeed + seat * 11 + curDeck.size))
        val drawn = curDeck.take(count)
        deck = curDeck.drop(count)
        hands = hands.mapIndexed { idx, h -> if (idx == seat) h + drawn else h }
    }

    fun commitCard(seat: Int, card: ColorCard, chosenColor: Int) {
        val nextHands = hands.mapIndexed { idx, h -> if (idx == seat) h.filterNot { it.uid == card.uid } else h }
        hands = nextHands
        topCard = card
        activeColor = chosenColor
        store.playCardSlide()

        if (nextHands[seat].isEmpty()) {
            finished = true
            if (seat == 0) {
                status = "You Emptied Your Hand — 4P Club Champion!"
                store.recordVaultWin(game, 340 + activeLevel * 55, "${game.title} Lv.$activeLevel Won!")
            } else {
                status = "${seatNames[seat]} cleared their hand first!"
                store.recordVaultLoss(game, "${seatNames[seat]} Won!", "Empty your hand first on Lv.$activeLevel!")
            }
            return
        }

        var nextDir = direction
        var step = 1
        val nextSeatRaw = (seat + nextDir + 4) % 4
        when (card.kind) {
            "REV" -> {
                nextDir = -direction
                direction = nextDir
                status = "${seatNames[seat]} played REVERSE — direction flipped!"
            }
            "SKIP" -> {
                step = 2
                status = "${seatNames[seat]} SKIPPED ${seatNames[nextSeatRaw]}!"
            }
            "+2" -> {
                drawCards(nextSeatRaw, 2)
                step = 2
                status = "${seatNames[seat]} hit ${seatNames[nextSeatRaw]} with +2!"
            }
            "+4" -> {
                drawCards(nextSeatRaw, 4)
                step = 2
                status = "${seatNames[seat]} dropped WILD +4 (${colorNames[chosenColor]})!"
            }
            "WILD" -> status = "${seatNames[seat]} switched suit to ${colorNames[chosenColor]}!"
            else -> status = "${seatNames[seat]} played ${colorNames[chosenColor]} ${card.kind}"
        }
        if (nextHands[seat].size == 1) {
            status += " • LAST CARD!"
            store.playGood(comboStreak = 2)
        }
        turn = (seat + nextDir * step + 8) % 4
    }

    // Smart 3-Seat Turn Loop (Scales speed & aggressiveness with levelProfile.tier!)
    LaunchedEffect(turn, finished, sessionKey, roundSeed) {
        if (!finished && turn != 0) {
            delay(if (activeLevel <= 3) 640L else 500L)
            val oppHand = hands[turn]
            val playable = oppHand.filter { canPlay(it) }
            if (playable.isNotEmpty()) {
                val pick = if (activeLevel <= 2) {
                    playable.firstOrNull { it.kind !in listOf("+4", "+2") } ?: playable.first()
                } else {
                    playable.firstOrNull { it.kind in listOf("+4", "+2", "SKIP", "REV") } ?: playable.first()
                }
                val preferredColor = if (pick.colorIdx == 4) {
                    (0..3).maxByOrNull { c -> oppHand.count { it.colorIdx == c } } ?: 0
                } else pick.colorIdx
                commitCard(turn, pick, preferredColor)
            } else {
                drawCards(turn, 1)
                store.playTap()
                status = "${seatNames[turn]} drew a card."
                turn = (turn + direction + 4) % 4
            }
        }
    }

    val myHand = hands[0]

    Column(
        modifier = Modifier.widthIn(max = 560.dp).fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(
            listOf(
                "Table" to "Lv.$activeLevel ${levelProfile.tier.label}",
                "You (S)" to "${hands[0].size} cards",
                "Active" to "${colorNames[activeColor]} ${if (direction > 0) "↻" else "↺"}"
            )
        )
        Text(
            status,
            fontSize = 11.5.sp, fontWeight = FontWeight.Bold,
            color = if (turn == 0 && !finished) VaultPalette.Gold else Color(0xFFCBD5E1),
            textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis
        )

        // Luxury Mahogany-Rimmed Burgundy Velvet 4-Seat Lounge Table
        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(26.dp),
            color = Color(0xFF3E2311),
            border = BorderStroke(2.5.dp, VaultPalette.Gold.copy(alpha = 0.78f)),
            shadowElevation = 14.dp
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(7.dp)
                    .clip(RoundedCornerShape(19.dp))
                    .background(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF63172F), Color(0xFF360B18), Color(0xFF1A050B))))
                    .border(2.2.dp, cardColors[activeColor].copy(alpha = 0.88f), RoundedCornerShape(19.dp))
            ) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(12.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // North Seat Badge + Fanned Mini Card Backs
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Surface(
                            shape = CircleShape,
                            color = if (turn == 2) VaultPalette.Gold.copy(alpha = 0.28f) else Color(0xAA0B0E14),
                            border = BorderStroke(if (turn == 2) 1.6.dp else 1.dp, if (turn == 2) VaultPalette.Gold else VaultPalette.Gold.copy(alpha = 0.35f))
                        ) {
                            Text(
                                "N • North AI • ${hands[2].size} cards${if (hands[2].size == 1) " ★ LAST!" else ""}",
                                fontSize = 10.5.sp, fontWeight = FontWeight.Black, color = Color.White,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy((-8).dp)) {
                            repeat(hands[2].size.coerceAtMost(7)) {
                                Box(
                                    Modifier
                                        .size(width = 18.dp, height = 24.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(Color(0xFF4A1222))
                                        .border(0.9.dp, VaultPalette.Gold.copy(alpha = 0.72f), RoundedCornerShape(4.dp))
                                )
                            }
                        }
                    }

                    // Middle Row: West — Center Draw + Corner-Indexed Discard — East
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (turn == 1) VaultPalette.Gold.copy(alpha = 0.28f) else Color(0xAA0B0E14),
                            border = BorderStroke(if (turn == 1) 1.6.dp else 1.dp, if (turn == 1) VaultPalette.Gold else VaultPalette.Gold.copy(alpha = 0.35f))
                        ) {
                            Column(Modifier.padding(horizontal = 10.dp, vertical = 7.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("W AI", fontSize = 9.5.sp, fontWeight = FontWeight.Black, color = VaultPalette.Gold)
                                Text("${hands[1].size}", fontSize = 16.sp, fontWeight = FontWeight.Black, color = Color.White)
                            }
                        }

                        // Draw Deck (Burgundy & Gold) + Active 3D Corner-Indexed Discard Card
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            val playerHasNoPlayable = turn == 0 && !finished && myHand.none { canPlay(it) }
                            Surface(
                                onClick = {
                                    if (turn == 0 && !finished && pendingWildCard == null) {
                                        drawCards(0, 1)
                                        store.playCardSlide()
                                        status = "Drew 1 card — passing turn."
                                        turn = (turn + direction + 4) % 4
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xFF4A1222),
                                border = BorderStroke(if (playerHasNoPlayable) 2.8.dp else 2.dp, if (playerHasNoPlayable) Color(0xFFFDE047) else VaultPalette.Gold),
                                shadowElevation = if (playerHasNoPlayable) 10.dp else 6.dp,
                                modifier = Modifier.width(68.dp).height(98.dp)
                            ) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text("DRAW", fontSize = 11.sp, fontWeight = FontWeight.Black, color = VaultPalette.Gold)
                                        Text("${deck.size}", fontSize = 10.sp, color = Color.White.copy(alpha = 0.78f))
                                    }
                                }
                            }

                            val discardBg = cardColors[activeColor]
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = discardBg,
                                border = BorderStroke(3.dp, Color.White),
                                shadowElevation = 10.dp,
                                modifier = Modifier.width(78.dp).height(110.dp)
                            ) {
                                Box(Modifier.fillMaxSize().padding(6.dp)) {
                                    Text(topCard.kind, fontSize = 10.sp, fontWeight = FontWeight.Black, color = Color.White, modifier = Modifier.align(Alignment.TopStart))
                                    Surface(shape = CircleShape, color = Color.White.copy(alpha = 0.94f), modifier = Modifier.size(48.dp).align(Alignment.Center)) {
                                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                            Text(topCard.kind, fontSize = if (topCard.kind.length > 2) 13.sp else 21.sp, fontWeight = FontWeight.Black, color = discardBg)
                                        }
                                    }
                                    Text(topCard.kind, fontSize = 10.sp, fontWeight = FontWeight.Black, color = Color.White, modifier = Modifier.align(Alignment.BottomEnd))
                                }
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (turn == 3) VaultPalette.Gold.copy(alpha = 0.28f) else Color(0xAA0B0E14),
                            border = BorderStroke(if (turn == 3) 1.6.dp else 1.dp, if (turn == 3) VaultPalette.Gold else VaultPalette.Gold.copy(alpha = 0.35f))
                        ) {
                            Column(Modifier.padding(horizontal = 10.dp, vertical = 7.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("E AI", fontSize = 9.5.sp, fontWeight = FontWeight.Black, color = VaultPalette.Gold)
                                Text("${hands[3].size}", fontSize = 16.sp, fontWeight = FontWeight.Black, color = Color.White)
                            }
                        }
                    }

                    // Active Turn & Direction Medallion Pill
                    Surface(
                        shape = CircleShape,
                        color = Color(0xAA0B0E14),
                        border = BorderStroke(1.2.dp, cardColors[activeColor].copy(alpha = 0.88f))
                    ) {
                        Text(
                            "${if (direction == 1) "↻ Clockwise" else "↺ Counter-Clockwise"} • Active: ${colorNames[activeColor]}",
                            fontSize = 10.5.sp, fontWeight = FontWeight.Black, color = VaultPalette.Gold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }

        // Wild Color Picker Strip when player taps a Wild / +4
        pendingWildCard?.let { wc ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (0..3).forEach { cIdx ->
                    Button(
                        onClick = { pendingWildCard = null; commitCard(0, wc, cIdx) },
                        colors = ButtonDefaults.buttonColors(containerColor = cardColors[cIdx], contentColor = Color.White),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).height(40.dp)
                    ) { Text(colorNames[cIdx], fontSize = 11.5.sp, fontWeight = FontWeight.Black) }
                }
            }
        }

        // Player's Interactive Scrollable Card Fan (Lifted Playable Cards + Corner Pips + Holographic Foil on Wilds!)
        Row(
            modifier = Modifier.fillMaxWidth().height(108.dp).horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            myHand.forEach { card ->
                val playable = turn == 0 && !finished && pendingWildCard == null && canPlay(card)
                val bg = cardColors[card.colorIdx]
                val isWild = card.colorIdx == 4
                Surface(
                    onClick = {
                        if (!playable) { store.playError(); return@Surface }
                        if (isWild) pendingWildCard = card else commitCard(0, card, card.colorIdx)
                    },
                    shape = RoundedCornerShape(14.dp),
                    color = if (playable) bg else bg.copy(alpha = 0.46f),
                    border = BorderStroke(if (playable) 2.5.dp else 1.dp, if (isWild && playable) VaultPalette.Gold else if (playable) Color.White else Color.White.copy(alpha = 0.25f)),
                    shadowElevation = if (playable) 10.dp else 1.dp,
                    modifier = Modifier
                        .padding(bottom = if (playable) 10.dp else 0.dp)
                        .width(66.dp)
                        .height(96.dp)
                        .then(if (isWild) Modifier.agslHolographicFoil(timeSec = card.uid * 0.4f, intensity = 0.36f) else Modifier)
                ) {
                    Box(Modifier.fillMaxSize().padding(5.dp)) {
                        Text(
                            card.kind,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Black,
                            color = Color.White,
                            modifier = Modifier.align(Alignment.TopStart)
                        )
                        Surface(
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.94f),
                            modifier = Modifier.size(38.dp).align(Alignment.Center)
                        ) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(
                                    card.kind,
                                    fontSize = if (card.kind.length > 2) 10.5.sp else 17.sp,
                                    fontWeight = FontWeight.Black,
                                    color = if (isWild) Color(0xFF0F172A) else bg
                                )
                            }
                        }
                        Text(
                            card.kind,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Black,
                            color = Color.White,
                            modifier = Modifier.align(Alignment.BottomEnd)
                        )
                    }
                }
            }
        }

        QuietButton(
            onClick = { roundSeed++ },
            modifier = Modifier.fillMaxWidth().height(38.dp),
            shape = RoundedCornerShape(12.dp)
        ) { Text("Deal Fresh 4-Player Match", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
    }
}

// ==================== WAVE 11 ENGINE 29: GRAVITY FRUIT MERGE (REAL 2D CIRCLE GRAVITY + SUIKA MERGE PHYSICS) ====================
private data class FruitOrb(
    val uid: Long,
    val tier: Int, // 0=Cherry .. 9=Giant Watermelon
    val x: Float,
    val y: Float,
    val vx: Float,
    val vy: Float
)

@Composable
fun GravityFruitMergeEngine(game: VaultGame, store: TopGamesStore) {
    val fruitRadii = remember { listOf(0.040f, 0.052f, 0.064f, 0.078f, 0.092f, 0.108f, 0.124f, 0.140f, 0.158f, 0.178f) }
    val fruitColors = remember {
        listOf(
            Color(0xFFEF4444), // 0 Cherry
            Color(0xFFF43F5E), // 1 Strawberry
            Color(0xFFA855F7), // 2 Grape
            Color(0xFFF97316), // 3 Tangerine
            Color(0xFFF59E0B), // 4 Orange
            Color(0xFFDC2626), // 5 Apple
            Color(0xFF84CC16), // 6 Pear
            Color(0xFFFB7185), // 7 Peach
            Color(0xFFEAB308), // 8 Pineapple
            Color(0xFF16A34A)  // 9 Giant Watermelon
        )
    }
    val fruitNames = remember { listOf("Cherry", "Berry", "Grape", "Citrus", "Orange", "Apple", "Pear", "Peach", "Pine", "Melon") }

    var level by remember(game.id) { mutableStateOf(store.statsFor(game).currentLevel) }
    val targetScore = 400 + level * 220
    var fruits by remember(game.id, level) {
        mutableStateOf(
            listOf(
                FruitOrb(101L, 0, 0.28f, 0.93f, 0f, 0f),
                FruitOrb(102L, 2, 0.45f, 0.91f, 0f, 0f),
                FruitOrb(103L, 3, 0.68f, 0.90f, 0f, 0f),
                FruitOrb(104L, 1, 0.56f, 0.80f, 0f, 0f)
            )
        )
    }
    var aimX by remember(game.id, level) { mutableStateOf(0.50f) }
    var nextTier by remember(game.id, level) { mutableStateOf(0) }
    var score by remember(game.id, level) { mutableStateOf(0) }
    var uidSeq by remember(game.id, level) { mutableStateOf(200L) }
    var particles by remember(game.id, level) { mutableStateOf<List<JuiceParticle>>(emptyList()) }
    var dropCount by remember(game.id, level) { mutableStateOf(0) }
    var overflowed by remember(game.id, level) { mutableStateOf(false) }

    fun dropFruitAt(xNorm: Float) {
        if (overflowed) return
        val r = fruitRadii[nextTier]
        val clampedX = xNorm.coerceIn(r + 0.03f, 1f - r - 0.03f)
        fruits = fruits + FruitOrb(uidSeq++, nextTier, clampedX, 0.12f, 0f, 0.004f)
        dropCount++
        nextTier = Random(game.number * 41 + level * 19 + dropCount * 29).nextInt(0, 4)
        store.playTap()
    }

    // 60fps Real 2D Circle Gravity + Rolling + Same-Tier Merge Physics!
    LaunchedEffect(game.id, level, overflowed) {
        val aspect = 0.72f
        while (!overflowed) {
            delay(16L)
            if (particles.isNotEmpty()) particles = stepJuiceParticles(particles, gravity = 0.0012f)
            if (fruits.isEmpty()) continue

            val list = fruits.toMutableList()
            var mergedAny = false
            var highestMergeTier = 0

            repeat(3) {
                for (i in list.indices) {
                    val f = list[i]
                    val r = fruitRadii[f.tier]
                    var vx = f.vx * 0.985f
                    var vy = (f.vy + 0.00055f).coerceAtMost(0.028f)
                    var nx = f.x + vx * 0.33f
                    var ny = f.y + vy * 0.33f * aspect

                    // Glass jar walls & floor
                    if (nx < r + 0.02f) { nx = r + 0.02f; vx = abs(vx) * 0.35f }
                    if (nx > 0.98f - r) { nx = 0.98f - r; vx = -abs(vx) * 0.35f }
                    val floorY = 0.97f - r * aspect
                    if (ny > floorY) { ny = floorY; vy = -abs(vy) * 0.20f; vx *= 0.92f }
                    list[i] = f.copy(x = nx, y = ny, vx = vx, vy = vy)
                }

                // Circle-circle collisions & same-tier merging
                val removed = mutableSetOf<Int>()
                val spawned = mutableListOf<FruitOrb>()
                for (i in 0 until list.size) {
                    if (i in removed) continue
                    for (j in i + 1 until list.size) {
                        if (j in removed) continue
                        val a = list[i]; val b = list[j]
                        val ra = fruitRadii[a.tier]; val rb = fruitRadii[b.tier]
                        val dx = b.x - a.x
                        val dy = (b.y - a.y) / aspect
                        val d = hypot(dx, dy)
                        val minD = ra + rb
                        if (d < minD && d > 0.0001f) {
                            if (a.tier == b.tier && a.tier < fruitRadii.lastIndex) {
                                // MERGE INTO NEXT BIGGER FRUIT!
                                removed += i; removed += j
                                val nt = a.tier + 1
                                val mx = (a.x + b.x) * 0.5f
                                val my = (a.y + b.y) * 0.5f
                                spawned += FruitOrb(uidSeq++, nt, mx, my, (a.vx + b.vx) * 0.3f, -0.005f)
                                score += (nt + 1) * 20
                                mergedAny = true
                                highestMergeTier = max(highestMergeTier, nt)
                                particles = (particles + spawnJuiceBurst(mx, my, fruitColors[nt], count = 14, speed = 0.017f, seed = score + nt * 17)).takeLast(90)
                                break
                            } else {
                                val nx = dx / d; val ny = dy / d
                                val overlap = (minD - d) * 0.50f
                                val rvx = b.vx - a.vx; val rvy = b.vy - a.vy
                                val velAlong = rvx * nx + rvy * ny
                                var avx = a.vx; var avy = a.vy; var bvx = b.vx; var bvy = b.vy
                                if (velAlong < 0f) {
                                    val imp = velAlong * 0.55f
                                    avx += imp * nx; avy += imp * ny
                                    bvx -= imp * nx; bvy -= imp * ny
                                }
                                list[i] = a.copy(x = a.x - nx * overlap, y = a.y - ny * overlap * aspect, vx = avx, vy = avy)
                                list[j] = b.copy(x = b.x + nx * overlap, y = b.y + ny * overlap * aspect, vx = bvx, vy = bvy)
                            }
                        }
                    }
                }
                if (removed.isNotEmpty()) {
                    val kept = list.filterIndexed { idx, _ -> idx !in removed }
                    list.clear()
                    list.addAll(kept)
                    list.addAll(spawned)
                }
            }

            if (mergedAny) {
                store.playCandyCascade(highestMergeTier.coerceIn(0, 7))
                store.updateVaultBestScore(game, score)
                if (score >= targetScore) {
                    store.recordVaultWin(game, score, "${game.title} Lv.$level Harvest!")
                    level += 1
                    continue
                }
            }

            // Overflow check (settled fruit above danger line)
            if (list.any { it.y < 0.16f && abs(it.vy) < 0.002f && dropCount > 5 }) {
                overflowed = true
                store.recordVaultLoss(game, "Fruit Jar Overflowed! Score: $score")
            }
            fruits = list
        }
    }

    val latestDrop by rememberUpdatedState(::dropFruitAt)

    Column(
        modifier = Modifier.widthIn(max = 520.dp).fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Stage" to "Lv.$level", "Score" to "$score / $targetScore", "Next" to fruitNames[nextTier]))
        Text("Drag across the glass jar to position your fruit, then release to drop & fuse matching fruits!", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)

        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val h = maxHeight
            val w = minOf(maxWidth, h * 0.72f)
            Surface(
                modifier = Modifier.size(w, h),
                shape = RoundedCornerShape(24.dp),
                color = Color(0xFF1A172B),
                border = BorderStroke(3.dp, Color(0xFFF59E0B).copy(alpha = 0.65f)),
                shadowElevation = 6.dp
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(game.id, level) {
                            detectDragGestures(
                                onDragStart = { pos -> aimX = (pos.x / size.width).coerceIn(0.08f, 0.92f) },
                                onDrag = { ch, _ -> ch.consume(); aimX = (ch.position.x / size.width).coerceIn(0.08f, 0.92f) },
                                onDragEnd = { latestDrop(aimX) }
                            )
                        }
                        .pointerInput(game.id, level) {
                            detectTapGestures { pos ->
                                aimX = (pos.x / size.width).coerceIn(0.08f, 0.92f)
                                latestDrop(aimX)
                            }
                        }
                ) {
                    val gw = size.width; val gh = size.height
                    // Beveled glass jar vertical specular highlights
                    drawLine(Color.White.copy(alpha = 0.14f), Offset(12f, gh * 0.14f), Offset(12f, gh * 0.94f), strokeWidth = 5f, cap = StrokeCap.Round)
                    drawLine(Color.White.copy(alpha = 0.08f), Offset(gw - 12f, gh * 0.14f), Offset(gw - 12f, gh * 0.94f), strokeWidth = 3f, cap = StrokeCap.Round)
                    // Danger overflow line
                    drawLine(
                        VaultPalette.Coral.copy(alpha = 0.50f),
                        Offset(10f, gh * 0.18f), Offset(gw - 10f, gh * 0.18f),
                        strokeWidth = 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
                    )
                    // Fruit Evolution Ring preview at top of jar
                    fruitColors.forEachIndexed { idx, fc ->
                        val ex = gw * (0.09f + idx * 0.09f)
                        drawCircle(fc, radius = 4.5f + idx * 0.55f, center = Offset(ex, gh * 0.042f))
                    }
                    // Aim vertical drop guideline + poised glossy fruit preview!
                    if (!overflowed) {
                        val ax = aimX * gw
                        drawLine(Color.White.copy(alpha = 0.35f), Offset(ax, gh * 0.12f), Offset(ax, gh * 0.95f), strokeWidth = 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 8f)))
                        val nr = fruitRadii[nextTier] * gw
                        val nc = fruitColors[nextTier]
                        drawCircle(
                            brush = com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White.copy(alpha = 0.65f), nc), center = Offset(ax - nr * 0.3f, gh * 0.11f - nr * 0.3f), radius = nr * 1.4f),
                            radius = nr, center = Offset(ax, gh * 0.11f)
                        )
                    }
                    // Draw all 3D glossy illustrated physics fruits with leaves & cute expressions!
                    fruits.forEach { f ->
                        val r = fruitRadii[f.tier] * gw
                        val cx = f.x * gw; val cy = f.y * gh
                        val col = fruitColors[f.tier]
                        drawCircle(Color.Black.copy(alpha = 0.34f), radius = r, center = Offset(cx + 2f, cy + 4f))
                        drawCircle(
                            brush = com.topgames.ui.SafeBrush.radialGradient(
                                listOf(Color.White.copy(alpha = 0.65f), col, col.copy(alpha = 0.72f)),
                                center = Offset(cx - r * 0.32f, cy - r * 0.32f),
                                radius = r * 1.38f
                            ),
                            radius = r, center = Offset(cx, cy)
                        )
                        drawOval(Color.White.copy(alpha = 0.55f), topLeft = Offset(cx - r * 0.52f, cy - r * 0.58f), size = Size(r * 0.42f, r * 0.24f))
                        // Green leaf & stem
                        drawLine(Color(0xFF78350F), Offset(cx, cy - r * 0.92f), Offset(cx + r * 0.10f, cy - r * 1.18f), 2.5f, cap = StrokeCap.Round)
                        drawOval(Color(0xFF22C55E), topLeft = Offset(cx + r * 0.02f, cy - r * 1.18f), size = Size(r * 0.38f, r * 0.20f))
                        // Cute kawaii eyes & smile
                        drawCircle(Color(0xFF1E293B), radius = (r * 0.10f).coerceAtLeast(1.8f), center = Offset(cx - r * 0.26f, cy - r * 0.04f))
                        drawCircle(Color(0xFF1E293B), radius = (r * 0.10f).coerceAtLeast(1.8f), center = Offset(cx + r * 0.26f, cy - r * 0.04f))
                        drawCircle(Color.White, radius = (r * 0.04f).coerceAtLeast(0.8f), center = Offset(cx - r * 0.28f, cy - r * 0.07f))
                        drawCircle(Color.White, radius = (r * 0.04f).coerceAtLeast(0.8f), center = Offset(cx + r * 0.24f, cy - r * 0.07f))
                    }
                    drawJuiceParticles(particles)
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { dropFruitAt(aimX) }, modifier = Modifier.weight(1.2f).height(40.dp), shape = RoundedCornerShape(12.dp)) {
                Text("Drop ${fruitNames[nextTier]} ↓", fontSize = 12.sp, fontWeight = FontWeight.Black)
            }
            QuietButton(
                onClick = { fruits = emptyList(); score = 0; dropCount = 0; overflowed = false },
                modifier = Modifier.weight(0.8f).height(40.dp), shape = RoundedCornerShape(12.dp)
            ) { Text("Clear Jar", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
        }
    }
}

// ==================== WAVE 11 ENGINE 30: NEON CUBE JUMP DASH (60FPS RHYTHM PLATFORMER) ====================
private data class DashObstacle(val x: Float, val isBlock: Boolean, val h: Float)

@Composable
fun CubeJumpDashEngine(game: VaultGame, store: TopGamesStore) {
    val accent = Color(game.accentHex)
    var level by remember(game.id) { mutableStateOf(store.statsFor(game).currentLevel) }
    var running by remember(game.id, level) { mutableStateOf(false) }
    var cubeY by remember(game.id, level) { mutableStateOf(0f) } // height above ground (0..0.55)
    var cubeVy by remember(game.id, level) { mutableStateOf(0f) }
    var cubeRot by remember(game.id, level) { mutableStateOf(0f) }
    var distance by remember(game.id, level) { mutableStateOf(0) }
    var obstacles by remember(game.id, level) {
        mutableStateOf(listOf(DashObstacle(0.82f, false, 0.10f), DashObstacle(1.30f, true, 0.12f), DashObstacle(1.80f, false, 0.10f)))
    }
    var trail by remember(game.id, level) { mutableStateOf<List<Offset>>(emptyList()) }
    var particles by remember(game.id, level) { mutableStateOf<List<JuiceParticle>>(emptyList()) }
    val targetDist = 450 + level * 150

    fun jumpNow() {
        if (!running) running = true
        if (cubeY <= 0.02f) {
            cubeVy = 0.032f
            store.playBubblePop()
        }
    }

    LaunchedEffect(running, level, game.id) {
        var tick = 0
        while (running) {
            delay(16L)
            tick++
            if (particles.isNotEmpty()) particles = stepJuiceParticles(particles, gravity = 0.0012f)

            var ny = cubeY + cubeVy
            var nvy = cubeVy - 0.0021f
            if (ny <= 0f) {
                ny = 0f; nvy = 0f
                cubeRot = (kotlin.math.round(cubeRot / 90f) * 90f)
            } else {
                cubeRot += 6.2f
            }
            cubeY = ny; cubeVy = nvy
            trail = (trail + Offset(0.22f, 0.76f - ny)).takeLast(14)

            val spd = 0.015f + (level * 0.0012f).coerceAtMost(0.010f)
            val moved = obstacles.map { it.copy(x = it.x - spd) }.filter { it.x > -0.15f }.toMutableList()
            if (moved.isEmpty() || moved.last().x < 0.72f) {
                val rng = Random(game.number * 31 + level * 53 + tick * 17)
                moved += DashObstacle(1.12f + rng.nextFloat() * 0.25f, isBlock = rng.nextBoolean(), h = 0.095f + rng.nextFloat() * 0.035f)
            }

            val hit = moved.any { o ->
                abs(o.x - 0.22f) < 0.055f && ny < o.h * 0.85f
            }
            if (hit) {
                running = false
                particles = spawnJuiceBurst(0.22f, 0.76f - ny, accent, count = 18, speed = 0.020f, seed = tick)
                store.updateVaultBestScore(game, distance)
                store.recordVaultLoss(game, "Crashed at ${distance}m! Tap Jump to retry.")
                distance = 0; cubeY = 0f; cubeVy = 0f; cubeRot = 0f; trail = emptyList()
                obstacles = listOf(DashObstacle(0.90f, false, 0.10f), DashObstacle(1.42f, true, 0.12f))
            } else {
                obstacles = moved
                distance += 2
                if (distance >= targetDist) {
                    running = false
                    store.recordVaultWin(game, distance, "${game.title} Lv.$level Completed!")
                    level += 1
                }
            }
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 540.dp).fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Stage" to "Lv.$level", "Run" to "${distance}m / ${targetDist}m", "Speed" to "${100 + level * 8}%"))
        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(22.dp),
            color = Color(0xFF0A0D1E),
            border = BorderStroke(2.5.dp, accent.copy(alpha = 0.75f))
        ) {
            Canvas(
                modifier = Modifier.fillMaxSize().pointerInput(game.id, level) {
                    detectTapGestures { jumpNow() }
                }
            ) {
                val w = size.width; val h = size.height
                val groundY = h * 0.80f
                // Synthwave twilight sky gradient + glowing retro sun
                drawRect(Brush.verticalGradient(listOf(Color(0xFF0E0929), Color(0xFF1B1245), Color(0xFF0A0D1E))), size = Size(w, groundY))
                drawCircle(
                    com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFEC4899).copy(alpha = 0.45f), Color.Transparent), Offset(w * 0.72f, groundY * 0.45f), w * 0.34f),
                    radius = w * 0.34f, center = Offset(w * 0.72f, groundY * 0.45f)
                )
                // Parallax cyber skyline silhouette with lit neon windows
                val bWidths = listOf(0.14f, 0.11f, 0.16f, 0.12f, 0.15f, 0.13f, 0.19f)
                val bHeights = listOf(0.28f, 0.42f, 0.22f, 0.36f, 0.30f, 0.46f, 0.25f)
                var bx = -((distance * 0.8f) % (w * 0.28f))
                bWidths.forEachIndexed { idx, bwFrac ->
                    val bw = w * bwFrac
                    val bh = groundY * bHeights[idx]
                    drawRect(Color(0xFF101633), Offset(bx, groundY - bh), Size(bw - 4f, bh))
                    drawRect(accent.copy(alpha = 0.25f), Offset(bx, groundY - bh), Size(bw - 4f, bh), style = Stroke(1.2f))
                    bx += bw
                }
                // Glowing neon floor + reflection grid
                drawRect(Color(0xFF151C36), Offset(0f, groundY), Size(w, h - groundY))
                for (k in -4..4) {
                    drawLine(accent.copy(alpha = 0.22f), Offset(w * 0.5f + k * w * 0.08f, groundY), Offset(w * 0.5f + k * w * 0.25f, h), 1.4f)
                }
                drawLine(accent, Offset(0f, groundY), Offset(w, groundY), strokeWidth = 4.5f)

                // Spikes & glowing plasma blocks
                obstacles.forEach { o ->
                    val ox = o.x * w
                    val oh = o.h * h
                    if (o.isBlock) {
                        drawRoundRect(VaultPalette.Coral.copy(alpha = 0.32f), Offset(ox - 22f, groundY - oh - 4f), Size(44f, oh + 4f), CornerRadius(8f, 8f))
                        drawRoundRect(VaultPalette.Coral, Offset(ox - 18f, groundY - oh), Size(36f, oh), CornerRadius(6f, 6f))
                        drawRoundRect(Color.White.copy(alpha = 0.75f), Offset(ox - 18f, groundY - oh), Size(36f, oh), CornerRadius(6f, 6f), style = Stroke(2f))
                    } else {
                        val spike = Path().apply {
                            moveTo(ox, groundY - oh)
                            lineTo(ox + 19f, groundY)
                            lineTo(ox - 19f, groundY)
                            close()
                        }
                        drawPath(spike, VaultPalette.Coral)
                        drawPath(spike, Color.White.copy(alpha = 0.85f), style = Stroke(2.2f))
                    }
                }

                // Glowing ribbon trail
                trail.forEachIndexed { idx, pt ->
                    val f = (idx + 1).toFloat() / (trail.size + 1)
                    drawCircle(accent.copy(alpha = f * 0.52f), radius = 14f * f, center = Offset(pt.x * w, pt.y * h))
                }

                // Rotating 3D-shaded Neon Cube with aura halo
                val cubeSize = 38f
                val cx = w * 0.22f
                val cy = groundY - cubeSize / 2f - cubeY * h
                drawCircle(accent.copy(alpha = 0.26f), radius = cubeSize * 0.9f, center = Offset(cx, cy))
                rotate(degrees = cubeRot, pivot = Offset(cx, cy)) {
                    drawRoundRect(accent, Offset(cx - cubeSize / 2f, cy - cubeSize / 2f), Size(cubeSize, cubeSize), CornerRadius(8f, 8f))
                    drawRoundRect(Color.White.copy(alpha = 0.35f), Offset(cx - cubeSize / 2f + 3f, cy - cubeSize / 2f + 3f), Size(cubeSize - 6f, cubeSize * 0.32f), CornerRadius(5f, 5f))
                    drawRoundRect(Color.White, Offset(cx - cubeSize / 2f, cy - cubeSize / 2f), Size(cubeSize, cubeSize), CornerRadius(8f, 8f), style = Stroke(2.6f))
                    drawCircle(Color(0xFF0F172A), radius = 4.2f, center = Offset(cx + 6f, cy - 3f))
                    drawCircle(Color(0xFF0F172A), radius = 4.2f, center = Offset(cx - 6f, cy - 3f))
                }
                drawJuiceParticles(particles)
            }
        }
        Button(onClick = { jumpNow() }, modifier = Modifier.fillMaxWidth().height(46.dp), shape = RoundedCornerShape(14.dp)) {
            Text(if (running) "TAP ANYWHERE TO JUMP ▲" else "▶ Launch Neon Cube Jump", fontSize = 13.sp, fontWeight = FontWeight.Black)
        }
    }
}

// ==================== WAVE 11 ENGINE 31: SKY TOWER STACK 3D (ISOMETRIC EXTRUDED PRISM SLABS) ====================
private data class StackSlab(val x: Float, val width: Float, val color: Color)

@Composable
fun SkyTowerStackEngine(game: VaultGame, store: TopGamesStore) {
    val palette = remember {
        listOf(
            Color(0xFF38BDF8), Color(0xFF818CF8), Color(0xFFC084FC),
            Color(0xFFF472B6), Color(0xFFFB7185), Color(0xFFFB923C),
            Color(0xFFFACC15), Color(0xFF34D399)
        )
    }
    var level by remember(game.id) { mutableStateOf(store.statsFor(game).currentLevel) }
    val goalFloors = 12 + level * 3
    var stack by remember(game.id, level) {
        mutableStateOf(
            listOf(
                StackSlab(0.50f, 0.56f, palette[0]),
                StackSlab(0.50f, 0.54f, palette[1]),
                StackSlab(0.50f, 0.52f, palette[2])
            )
        )
    }
    var moverX by remember(game.id, level) { mutableStateOf(0.28f) }
    var moverDir by remember(game.id, level) { mutableStateOf(1f) }
    var perfectStreak by remember(game.id, level) { mutableStateOf(0) }
    var particles by remember(game.id, level) { mutableStateOf<List<JuiceParticle>>(emptyList()) }
    var failed by remember(game.id, level) { mutableStateOf(false) }

    LaunchedEffect(game.id, level, failed, stack.size) {
        while (!failed) {
            delay(16L)
            if (particles.isNotEmpty()) particles = stepJuiceParticles(particles, gravity = 0.001f)
            val spd = 0.011f + (stack.size * 0.0005f).coerceAtMost(0.012f)
            var nx = moverX + moverDir * spd
            if (nx > 0.84f) { nx = 0.84f; moverDir = -1f }
            if (nx < 0.16f) { nx = 0.16f; moverDir = 1f }
            moverX = nx
        }
    }

    fun dropSlab() {
        if (failed) {
            stack = listOf(StackSlab(0.50f, 0.56f, palette[0]), StackSlab(0.50f, 0.54f, palette[1]))
            failed = false; perfectStreak = 0
            return
        }
        val top = stack.last()
        val prevL = top.x - top.width / 2f; val prevR = top.x + top.width / 2f
        val curL = moverX - top.width / 2f; val curR = moverX + top.width / 2f
        val ovL = max(prevL, curL); val ovR = min(prevR, curR)
        val overlapW = ovR - ovL
        if (overlapW <= 0.025f) {
            failed = true
            store.recordVaultLoss(game, "Tower Toppled at Floor ${stack.size}! Tap to rebuild.")
            return
        }
        val isPerfect = abs(moverX - top.x) < 0.028f
        val finalW = if (isPerfect) (top.width + 0.02f).coerceAtMost(0.56f) else overlapW
        val finalX = if (isPerfect) top.x else (ovL + ovR) / 2f
        val col = palette[stack.size % palette.size]
        stack = stack + StackSlab(finalX, finalW, col)
        if (isPerfect) {
            perfectStreak++
            particles = (particles + spawnJuiceBurst(finalX, 0.36f, VaultPalette.Gold, count = 18, speed = 0.017f, seed = stack.size * 19)).takeLast(80)
            store.playCandyCascade(perfectStreak.coerceAtMost(7))
        } else {
            perfectStreak = 0
            store.playWoodPieceThud()
        }
        if (stack.size >= goalFloors) {
            store.recordVaultWin(game, stack.size * 30 + perfectStreak * 25, "${game.title} Lv.$level Skyscraper Built!")
            level += 1
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 520.dp).fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Tower" to "Lv.$level", "Floors" to "${stack.size} / $goalFloors", "Perfect" to if (perfectStreak > 0) "★ ${perfectStreak}×" else "—"))
        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(22.dp),
            color = Color(0xFF0C1226),
            border = BorderStroke(2.dp, palette[stack.size % palette.size].copy(alpha = 0.7f))
        ) {
            Canvas(
                modifier = Modifier.fillMaxSize().pointerInput(game.id, level) {
                    detectTapGestures { dropSlab() }
                }
            ) {
                val w = size.width; val h = size.height
                // Rising twilight sky gradient + starlight
                drawRect(Brush.verticalGradient(listOf(Color(0xFF1E1148), Color(0xFF15193D), Color(0xFF0B1022))))
                for (i in 0..12) {
                    drawCircle(Color.White.copy(alpha = 0.25f), 2f + (i % 2), Offset(w * ((i * 29 + 11) % 92 + 4) / 100f, h * ((i * 19 + 7) % 45 + 4) / 100f))
                }
                val slabH = h * 0.068f
                val depthDx = 14f
                val depthDy = 10f
                val visible = stack.takeLast(10)
                val baseY = h * 0.90f

                fun draw3DExtrudedSlab(sx: Float, y: Float, sw: Float, col: Color, highlightBorder: Boolean) {
                    // Right 3D shaded side face
                    val sideFace = Path().apply {
                        moveTo(sx + sw, y)
                        lineTo(sx + sw + depthDx, y - depthDy)
                        lineTo(sx + sw + depthDx, y + slabH - 4f - depthDy)
                        lineTo(sx + sw, y + slabH - 4f)
                        close()
                    }
                    // Top bright illuminated isometric cap
                    val topFace = Path().apply {
                        moveTo(sx, y)
                        lineTo(sx + depthDx, y - depthDy)
                        lineTo(sx + sw + depthDx, y - depthDy)
                        lineTo(sx + sw, y)
                        close()
                    }
                    drawPath(sideFace, col.copy(alpha = 0.52f))
                    drawPath(topFace, Color.White.copy(alpha = 0.34f))
                    drawPath(topFace, col.copy(alpha = 0.88f))
                    drawRoundRect(col, Offset(sx, y), Size(sw, slabH - 4f), CornerRadius(4f, 4f))
                    drawLine(Color.White.copy(alpha = 0.45f), Offset(sx + 2f, y + 1.5f), Offset(sx + sw - 2f, y + 1.5f), 2f)
                    if (highlightBorder) {
                        drawRoundRect(Color.White, Offset(sx, y), Size(sw, slabH - 4f), CornerRadius(4f, 4f), style = Stroke(2.2f))
                    }
                }

                visible.forEachIndexed { idx, s ->
                    val y = baseY - (idx + 1) * slabH
                    val sw = s.width * w
                    val sx = s.x * w - sw / 2f - depthDx * 0.4f
                    draw3DExtrudedSlab(sx, y, sw, s.color, highlightBorder = false)
                }
                if (!failed) {
                    val top = stack.last()
                    val y = baseY - (visible.size + 1) * slabH
                    val sw = top.width * w
                    val sx = moverX * w - sw / 2f - depthDx * 0.4f
                    draw3DExtrudedSlab(sx, y, sw, palette[stack.size % palette.size], highlightBorder = true)
                }
                drawJuiceParticles(particles)
            }
        }
        Button(onClick = { dropSlab() }, modifier = Modifier.fillMaxWidth().height(46.dp), shape = RoundedCornerShape(14.dp)) {
            Text(if (failed) "Rebuild Tower" else "DROP BLOCK ↓", fontSize = 13.5.sp, fontWeight = FontWeight.Black)
        }
    }
}
