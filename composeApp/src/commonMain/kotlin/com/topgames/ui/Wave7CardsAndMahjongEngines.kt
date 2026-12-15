package com.topgames.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.topgames.core.TopGamesStore
import com.topgames.core.VaultGame
import com.topgames.core.currentEpochMillis
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private data class ClassicCard(val rank: Int, val suit: Int) {
    val label: String get() = when (rank) { 1 -> "A"; 11 -> "J"; 12 -> "Q"; 13 -> "K"; else -> "$rank" }
    val suitSym: String get() = listOf("♠", "♥", "♦", "♣")[suit % 4]
    val isRed: Boolean get() = suit == 1 || suit == 2
    val isCourt: Boolean get() = rank in 11..13
    val bjValue: Int get() = if (rank == 1) 11 else rank.coerceAtMost(10)
}

/**
 * Authentic Casino Playing Card with:
 *  - Ivory linen stock gradient + inner hairline frame + cast drop shadow
 *  - Crisp top-left AND 180°-inverted bottom-right rank + suit indices
 *  - Animated 3D Y-axis card flip (180° -> 0°) and spring slide-in from the dealer shoe
 */
@Composable
private fun CrispPlayingCard(
    card: ClassicCard,
    hidden: Boolean = false,
    selected: Boolean = false,
    animateDealFromShoe: Boolean = true,
    dealKey: Any = card,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val border = if (selected) VaultPalette.Gold else if (hidden) Color(0xFFE5B85C) else Color(0xFFD5CCBC)
    val textCol = if (card.isRed) Color(0xFFDC2626) else Color(0xFF0F172A)

    // 240ms parabolic deal flight from top-right dealer shoe on mount
    val dealAnim = remember(dealKey) { Animatable(if (animateDealFromShoe) 0f else 1f) }
    LaunchedEffect(dealKey) {
        if (animateDealFromShoe) {
            dealAnim.snapTo(0f)
            dealAnim.animateTo(1f, tween(durationMillis = 240, easing = FastOutSlowInEasing))
        }
    }

    // Real 3D rotationY card flip when revealing hidden dealer hole card
    val flipDeg by animateFloatAsState(
        targetValue = if (hidden) 180f else 0f,
        animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
        label = "cardFlip"
    )
    val showBack = flipDeg > 90f

    val animMod = modifier.graphicsLayer {
        val p = dealAnim.value
        val parabolicArc = -sin(p * PI).toFloat() * 26f
        translationX = (1f - p) * 56f
        translationY = (1f - p) * -28f + parabolicArc
        rotationZ = (1f - p) * 9f
        scaleX = 0.88f + 0.12f * p
        scaleY = 0.88f + 0.12f * p
        rotationY = flipDeg
        cameraDistance = 14f * density
    }

    @Composable
    fun CardBody() {
        if (showBack) {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { rotationY = 180f }
                    .background(Brush.linearGradient(listOf(Color(0xFF6B1528), Color(0xFF4A1222), Color(0xFF2D0A14))))
                    .padding(4.dp)
                    .border(1.2.dp, VaultPalette.Gold.copy(alpha = 0.78f), RoundedCornerShape(7.dp)),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .padding(3.dp)
                        .border(0.8.dp, VaultPalette.Gold.copy(alpha = 0.35f), RoundedCornerShape(5.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Text("❖", fontSize = 20.sp, color = VaultPalette.Gold)
                }
            }
        } else {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFF6EFE1))))
                    .padding(top = 1.dp)
                    .border(0.8.dp, Color.White.copy(alpha = 0.55f), RoundedCornerShape(9.dp))
                    .padding(3.dp)
                    .border(0.7.dp, Color(0xFFE5DEC9), RoundedCornerShape(7.dp))
                    .padding(horizontal = 4.dp, vertical = 3.dp)
            ) {
                // Top-left authentic corner index (rank + suit)
                Column(modifier = Modifier.align(Alignment.TopStart), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(card.label, fontSize = 13.sp, lineHeight = 13.sp, fontWeight = FontWeight.Black, color = textCol)
                    Text(card.suitSym, fontSize = 10.sp, lineHeight = 10.sp, color = textCol)
                }
                // Center suit pip or royal court crest
                if (card.isCourt) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (card.isRed) Color(0xFFFEE2E2) else Color(0xFFE2E8F0),
                        border = BorderStroke(1.dp, VaultPalette.Gold.copy(alpha = 0.72f)),
                        modifier = Modifier.align(Alignment.Center).size(30.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                when (card.rank) { 13 -> "♚"; 12 -> "♛"; else -> "♞" },
                                fontSize = 17.sp,
                                color = textCol
                            )
                        }
                    }
                } else {
                    Text(
                        card.suitSym,
                        fontSize = if (card.rank == 1) 28.sp else 23.sp,
                        color = textCol,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
                // Inverted (180°) bottom-right corner index (rank + suit)
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .graphicsLayer { rotationZ = 180f },
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(card.label, fontSize = 12.sp, lineHeight = 12.sp, fontWeight = FontWeight.Black, color = textCol)
                    Text(card.suitSym, fontSize = 9.5.sp, lineHeight = 9.5.sp, color = textCol)
                }
            }
        }
    }

    if (onClick != null) {
        Surface(
            onClick = onClick,
            shape = RoundedCornerShape(10.dp),
            color = Color(0xFFFFFDF7),
            border = BorderStroke(if (selected) 2.5.dp else 1.4.dp, border),
            shadowElevation = if (selected) 12.dp else 7.dp,
            modifier = animMod
        ) { CardBody() }
    } else {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = Color(0xFFFFFDF7),
            border = BorderStroke(if (selected) 2.5.dp else 1.4.dp, border),
            shadowElevation = if (selected) 12.dp else 7.dp,
            modifier = animMod
        ) { CardBody() }
    }
}

/**
 * Dynamic overlapping casino hand fan that NEVER clips off-screen even with 5–8 cards!
 * Every card's top-left rank + suit remains 100% visible and legible.
 */
@Composable
private fun FannedCasinoHand(
    cards: List<ClassicCard>,
    hideSecondCard: Boolean,
    dealSeq: Int,
    handKey: String,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(modifier = modifier.fillMaxWidth().height(98.dp), contentAlignment = Alignment.Center) {
        val cardW = 66.dp
        val cardH = 94.dp
        val count = cards.size.coerceAtLeast(1)
        val availW = (maxWidth - 16.dp).coerceAtLeast(cardW)
        val idealStep = cardW + 8.dp
        val step = if (count <= 1) 0.dp
        else minOf(idealStep, ((availW - cardW) / (count - 1)).coerceAtLeast(24.dp))
        val totalW = cardW + step * (count - 1)

        Box(modifier = Modifier.width(totalW).height(cardH)) {
            cards.forEachIndexed { idx, c ->
                val fanTilt = if (count > 2) ((idx - (count - 1) / 2f) * 2.2f) else 0f
                CrispPlayingCard(
                    card = c,
                    hidden = hideSecondCard && idx == 1,
                    animateDealFromShoe = (dealSeq > 1) || (idx >= 2),
                    dealKey = "${handKey}_${dealSeq}_$idx",
                    modifier = Modifier
                        .offset(x = step * idx, y = abs(fanTilt).dp * 0.5f)
                        .width(cardW)
                        .height(cardH)
                        .zIndex(idx.toFloat())
                        .graphicsLayer { rotationZ = fanTilt }
                )
            }
        }
    }
}

@Composable
private fun CasinoChipStack(denomination: Int, color: Color, ringColor: Color, stackHeight: Int, selected: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = Color.Transparent,
        modifier = Modifier.size(46.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val cx = size.width * 0.5f
                val r = size.minDimension * 0.40f
                for (layer in 0 until stackHeight.coerceIn(1, 4)) {
                    val cy = size.height * 0.62f - layer * 4.5f
                    drawCircle(Color.Black.copy(alpha = 0.38f), radius = r, center = Offset(cx + 1.5f, cy + 3.5f))
                    drawCircle(color, radius = r, center = Offset(cx, cy))
                    drawCircle(ringColor, radius = r * 0.78f, center = Offset(cx, cy), style = Stroke(2.4f))
                    for (k in 0 until 6) {
                        val a = k * (PI / 3.0)
                        drawLine(
                            Color.White.copy(alpha = 0.85f),
                            Offset(cx + cos(a).toFloat() * r * 0.78f, cy + sin(a).toFloat() * r * 0.78f),
                            Offset(cx + cos(a).toFloat() * r * 0.98f, cy + sin(a).toFloat() * r * 0.98f),
                            strokeWidth = 3f,
                            cap = StrokeCap.Butt
                        )
                    }
                    if (selected && layer == stackHeight - 1) {
                        drawCircle(VaultPalette.Gold, radius = r + 2.5f, center = Offset(cx, cy), style = Stroke(2.4f))
                    }
                }
            }
            Text(
                "$denomination",
                fontSize = 10.sp,
                fontWeight = FontWeight.Black,
                color = Color.White,
                modifier = Modifier.offset(y = (-(stackHeight - 1) * 2).dp)
            )
        }
    }
}

// ==================== WAVE 7 ENGINE 19: BLACKJACK 21 / HI-LO / WAR / BACCARAT ====================
@Composable
fun BlackjackCasinoEngine(game: VaultGame, store: TopGamesStore) {
    val mode = game.variantTag
    val scope = rememberCoroutineScope()
    var level by remember(game.id) { mutableStateOf(store.statsFor(game).currentLevel) }
    var chips by remember(game.id, level) { mutableStateOf(500) }
    var activeBet by remember(game.id) { mutableStateOf(50) }
    val targetChips = 700 + (level - 1) * 150
    var dealSeq by remember(game.id) { mutableStateOf(1) }

    fun freshDeck(seed: Int): List<ClassicCard> =
        (0..3).flatMap { s -> (1..13).map { r -> ClassicCard(r, s) } }.shuffled(Random(seed))

    fun handTotal(cards: List<ClassicCard>): Int {
        var total = cards.sumOf { it.bjValue }
        var aces = cards.count { it.rank == 1 }
        while (total > 21 && aces > 0) { total -= 10; aces-- }
        return total
    }

    var deck by remember(game.id, dealSeq) { mutableStateOf(freshDeck(game.variantIndex * 53 + dealSeq * 37 + currentEpochMillis().toInt())) }
    var playerHand by remember(game.id, dealSeq) { mutableStateOf(deck.take(2)) }
    var dealerHand by remember(game.id, dealSeq) { mutableStateOf(deck.drop(2).take(2)) }
    var deckPtr by remember(game.id, dealSeq) { mutableStateOf(4) }
    var dealerDrawing by remember(game.id, dealSeq) { mutableStateOf(false) }
    var roundOver by remember(game.id, dealSeq) { mutableStateOf(false) }
    var status by remember(game.id, dealSeq) {
        mutableStateOf(
            when (mode) {
                "HILO" -> "Higher or Lower than ${deck.first().label}?"
                "REDBLACK" -> "Red (♥♦) or Black (♠♣) next?"
                else -> "Bet £$activeBet • Hit for a card or Stand."
            }
        )
    }

    // Play crisp studio card deal sound on every fresh hand
    LaunchedEffect(dealSeq) {
        if (dealSeq > 1) {
            store.playCardRiffle()
            delay(130L)
            store.playCardSlide()
        }
    }

    fun awardChips(delta: Int, msg: String, win: Boolean) {
        chips = (chips + delta).coerceAtLeast(0)
        status = msg
        roundOver = true
        dealerDrawing = false
        if (win) {
            store.playChipClink()
            store.playGood()
        } else {
            store.playError()
        }
        if (chips >= targetChips) {
            store.recordVaultWin(game, chips, "${game.title} Table Lv.$level Cleared!")
            level += 1
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 520.dp).fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Table" to "Lv.$level", "Chips" to "£$chips / £$targetChips", "Hand" to "${handTotal(playerHand)}"))
        Text(
            status,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        // Luxury Mahogany-Rimmed Casino Felt Table with Angled 3D Dealer Shoe, Gold Betting Arc & Chip Stacks
        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFF3E2311),
            border = BorderStroke(2.5.dp, VaultPalette.Gold.copy(alpha = 0.75f)),
            shadowElevation = 14.dp
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(7.dp)
                    .clip(RoundedCornerShape(17.dp))
                    .background(Brush.radialGradient(listOf(Color(0xFF155E40), Color(0xFF0B3826), Color(0xFF061E14))))
                    .border(1.4.dp, VaultPalette.Gold.copy(alpha = 0.45f), RoundedCornerShape(17.dp))
            ) {
                // Casino Felt Table Markings + Top-Right Angled 3D Dealer Shoe Canvas
                Canvas(Modifier.fillMaxSize()) {
                    val w = size.width; val h = size.height
                    // Overhead warm lamp spotlight
                    drawCircle(
                        brush = Brush.radialGradient(listOf(Color.White.copy(alpha = 0.08f), Color.Transparent), Offset(w * 0.5f, h * 0.42f), w * 0.58f),
                        radius = w * 0.58f,
                        center = Offset(w * 0.5f, h * 0.42f)
                    )
                    // Classic semicircular gold table arcs
                    drawArc(
                        color = VaultPalette.Gold.copy(alpha = 0.34f),
                        startAngle = 14f,
                        sweepAngle = 152f,
                        useCenter = false,
                        topLeft = Offset(w * 0.07f, h * 0.16f),
                        size = Size(w * 0.86f, h * 0.44f),
                        style = Stroke(2.2f)
                    )
                    drawArc(
                        color = VaultPalette.Gold.copy(alpha = 0.18f),
                        startAngle = 18f,
                        sweepAngle = 144f,
                        useCenter = false,
                        topLeft = Offset(w * 0.11f, h * 0.19f),
                        size = Size(w * 0.78f, h * 0.38f),
                        style = Stroke(1.3f)
                    )
                    // Central betting circle
                    drawCircle(VaultPalette.Gold.copy(alpha = 0.34f), radius = 26f, center = Offset(w * 0.5f, h * 0.53f), style = Stroke(2.2f))
                    drawCircle(VaultPalette.Gold.copy(alpha = 0.10f), radius = 20f, center = Offset(w * 0.5f, h * 0.53f))

                    // Top-Right 3D Angled Dealer Card Shoe / Deck Stack
                    val shoeW = 36f; val shoeH = 50f
                    val sx = w - shoeW - 14f; val sy = 12f
                    for (stack in 4 downTo 0) {
                        val off = stack * 2.2f
                        drawRoundRect(
                            color = if (stack == 0) Color(0xFF7F1D1D) else Color(0xFFE5DEC9),
                            topLeft = Offset(sx + off, sy + off),
                            size = Size(shoeW, shoeH),
                            cornerRadius = CornerRadius(6f, 6f)
                        )
                    }
                    drawRoundRect(
                        color = VaultPalette.Gold.copy(alpha = 0.72f),
                        topLeft = Offset(sx + 3f, sy + 3f),
                        size = Size(shoeW - 6f, shoeH - 6f),
                        cornerRadius = CornerRadius(4f, 4f),
                        style = Stroke(1.4f)
                    )
                }

                Column(
                    Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // DEALER ZONE
                    val isBlackjackMode = mode != "HILO" && mode != "REDBLACK"
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Surface(shape = CircleShape, color = Color(0xB30B0E14), border = BorderStroke(1.dp, VaultPalette.Gold.copy(alpha = 0.50f))) {
                            val dealerShown = if (roundOver || dealerDrawing || !isBlackjackMode) handTotal(dealerHand) else dealerHand.first().bjValue
                            Text(
                                if (roundOver || dealerDrawing || !isBlackjackMode) "DEALER • $dealerShown" else "DEALER • $dealerShown+",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Black,
                                color = VaultPalette.Gold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 3.dp)
                            )
                        }
                        FannedCasinoHand(
                            cards = dealerHand,
                            hideSecondCard = !roundOver && !dealerDrawing && isBlackjackMode,
                            dealSeq = dealSeq,
                            handKey = "dealer"
                        )
                    }

                    // CENTER TABLE PLAQUE + INTERACTIVE 3D CHIP STACKS
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "BLACKJACK PAYS 3 TO 2 • DEALER STANDS ON 17",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Black,
                            color = VaultPalette.Gold.copy(alpha = 0.74f),
                            letterSpacing = 0.7.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CasinoChipStack(25, Color(0xFFDC2626), Color(0xFFFCA5A5), 2, activeBet == 25) {
                                activeBet = 25; store.playChipClink()
                            }
                            CasinoChipStack(50, Color(0xFF059669), Color(0xFF6EE7B7), 3, activeBet == 50) {
                                activeBet = 50; store.playChipClink()
                            }
                            CasinoChipStack(100, Color(0xFF1E293B), VaultPalette.Gold, 4, activeBet == 100) {
                                activeBet = 100; store.playChipClink()
                            }
                        }
                    }

                    // PLAYER ZONE
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        FannedCasinoHand(
                            cards = playerHand,
                            hideSecondCard = false,
                            dealSeq = dealSeq,
                            handKey = "player"
                        )
                        Surface(
                            shape = CircleShape,
                            color = Color(0xB30B0E14),
                            border = BorderStroke(1.dp, if (handTotal(playerHand) == 21) VaultPalette.Gold else Color.White.copy(alpha = 0.40f))
                        ) {
                            Text(
                                "YOUR HAND • ${handTotal(playerHand)}",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Black,
                                color = if (handTotal(playerHand) == 21) VaultPalette.Gold else Color.White,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }
        }

        // Bottom Action Controls — Always 100% visible with zero bottom clipping!
        Box(modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
            if (roundOver) {
                Button(
                    onClick = { dealSeq++ },
                    colors = ButtonDefaults.buttonColors(containerColor = VaultPalette.Gold, contentColor = Color(0xFF0B0E14)),
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(14.dp)
                ) { Text("Deal Next Hand", fontSize = 14.sp, fontWeight = FontWeight.Black) }
            } else if (mode == "HILO" || mode == "REDBLACK") {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            val nextC = deck[deckPtr % deck.size]
                            playerHand = listOf(playerHand.first(), nextC)
                            store.playCardSlide()
                            val win = if (mode == "HILO") nextC.rank >= playerHand.first().rank else nextC.isRed
                            awardChips(if (win) activeBet else -activeBet / 2, if (win) "Correct! +£$activeBet" else "Missed! -£${activeBet / 2}", win)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = VaultPalette.Gold, contentColor = Color(0xFF0B0E14)),
                        modifier = Modifier.weight(1f).height(48.dp), shape = RoundedCornerShape(14.dp)
                    ) { Text(if (mode == "HILO") "Higher ↑" else "Red ♥♦", fontWeight = FontWeight.Black) }
                    Button(
                        onClick = {
                            val nextC = deck[deckPtr % deck.size]
                            playerHand = listOf(playerHand.first(), nextC)
                            store.playCardSlide()
                            val win = if (mode == "HILO") nextC.rank <= playerHand.first().rank else !nextC.isRed
                            awardChips(if (win) activeBet else -activeBet / 2, if (win) "Correct! +£$activeBet" else "Missed! -£${activeBet / 2}", win)
                        },
                        modifier = Modifier.weight(1f).height(48.dp), shape = RoundedCornerShape(14.dp)
                    ) { Text(if (mode == "HILO") "Lower ↓" else "Black ♠♣", fontWeight = FontWeight.Black) }
                }
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            if (dealerDrawing) return@Button
                            val next = playerHand + deck[deckPtr % deck.size]
                            deckPtr++; playerHand = next
                            store.playCardSlide()
                            if (handTotal(next) > 21) {
                                awardChips(-activeBet, "Bust (${handTotal(next)})! Dealer wins.", false)
                            }
                        },
                        enabled = !dealerDrawing,
                        colors = ButtonDefaults.buttonColors(containerColor = VaultPalette.Gold, contentColor = Color(0xFF0B0E14)),
                        modifier = Modifier.weight(1f).height(48.dp), shape = RoundedCornerShape(14.dp)
                    ) { Text("Hit +Card", fontWeight = FontWeight.Black) }
                    Button(
                        onClick = {
                            if (dealerDrawing) return@Button
                            dealerDrawing = true
                            // Staggered real-casino Dealer reveal + card-by-card slide + sound!
                            scope.launch {
                                store.playCardSlide() // Flip hole card sound
                                delay(260L)
                                var dHand = dealerHand
                                while (handTotal(dHand) < 17) {
                                    dHand = dHand + deck[deckPtr % deck.size]
                                    deckPtr++
                                    dealerHand = dHand
                                    store.playCardSlide()
                                    delay(260L)
                                }
                                val pt = handTotal(playerHand); val dt = handTotal(dHand)
                                val payout = if (pt == 21 && playerHand.size == 2) (activeBet * 3) / 2 else activeBet * 2
                                when {
                                    dt > 21 || pt > dt -> awardChips(payout, "You Beat Dealer ($pt vs $dt)! +£$payout", true)
                                    pt < dt -> awardChips(-activeBet, "Dealer Wins ($dt vs $pt).", false)
                                    else -> awardChips(0, "Push ($pt–$dt) — Bet returned!", true)
                                }
                            }
                        },
                        enabled = !dealerDrawing,
                        modifier = Modifier.weight(1f).height(48.dp), shape = RoundedCornerShape(14.dp)
                    ) { Text(if (dealerDrawing) "Dealer…" else "Stand", fontWeight = FontWeight.Black) }
                }
            }
        }
    }
}

// ==================== WAVE 7 ENGINE 20: SOLITAIRE VARIANTS (GOLF ±1 / PYRAMID 13 / ELEVENS / PAIRS) ====================
@Composable
fun SolitaireVariantsEngine(game: VaultGame, store: TopGamesStore) {
    val rule = game.variantTag
    var level by remember(game.id) { mutableStateOf(store.statsFor(game).currentLevel) }

    val deal = remember(game.id, level) {
        val rng = Random(game.variantIndex * 47 + level * 73 + 11)
        val deck = (0..3).flatMap { s -> (1..13).map { r -> ClassicCard(r, s) } }.shuffled(rng)
        deck.take(15) to deck.drop(15)
    }

    var board by remember(game.id, level) { mutableStateOf<List<ClassicCard?>>(deal.first) }
    var stock by remember(game.id, level) { mutableStateOf(deal.second.drop(1)) }
    var waste by remember(game.id, level) { mutableStateOf(deal.second.first()) }
    var selectedIdx by remember(game.id, level) { mutableStateOf<Int?>(null) }
    var score by remember(game.id, level) { mutableStateOf(0) }

    fun clearIndices(indices: List<Int>) {
        val next = board.toMutableList()
        indices.forEach { next[it] = null }
        board = next; selectedIdx = null; score += 35 * indices.size; store.playCardSlide()
        if (next.all { it == null }) {
            store.recordVaultWin(game, score + 150, "${game.title} Lv.$level Cleared!")
            level += 1
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 520.dp).fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Stage" to "Lv.$level", "Left" to "${board.count { it != null }}", "Stock" to "${stock.size}"))
        Text(
            when (rule) {
                "GOLF" -> "Tap any card ±1 rank from the center Waste card (King wraps to Ace)!"
                "PYRAMID13" -> "Tap 2 cards totaling 13 to clear (Kings clear in 1 tap)!"
                "ELEVENS" -> "Tap 2 cards totaling 11 (or tap a J/Q/K face card) to clear!"
                else -> "Tap 2 cards of the same rank to clear pairs from the velvet felt!"
            },
            fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center
        )

        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFF3E2311),
            border = BorderStroke(2.5.dp, VaultPalette.Gold.copy(alpha = 0.65f)),
            shadowElevation = 12.dp
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(7.dp)
                    .clip(RoundedCornerShape(17.dp))
                    .background(Brush.radialGradient(listOf(Color(0xFF14583C), Color(0xFF0A3323), Color(0xFF061E14))))
                    .border(1.2.dp, VaultPalette.Gold.copy(alpha = 0.35f), RoundedCornerShape(17.dp))
            ) {
                Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (row in 0..2) {
                        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            for (col in 0..4) {
                                val idx = row * 5 + col
                                val card = board[idx]
                                if (card == null) {
                                    Spacer(Modifier.weight(1f).fillMaxHeight())
                                } else {
                                    CrispPlayingCard(
                                        card = card,
                                        selected = selectedIdx == idx,
                                        modifier = Modifier.weight(1f).fillMaxHeight(),
                                        onClick = {
                                            when (rule) {
                                                "GOLF" -> {
                                                    val diff = abs(card.rank - waste.rank)
                                                    if (diff == 1 || diff == 12) { waste = card; clearIndices(listOf(idx)) }
                                                    else store.playError()
                                                }
                                                "PYRAMID13" -> {
                                                    if (card.rank == 13) clearIndices(listOf(idx))
                                                    else if (selectedIdx == null) { selectedIdx = idx; store.playTap() }
                                                    else if (selectedIdx == idx) selectedIdx = null
                                                    else {
                                                        val other = board[selectedIdx!!]
                                                        if (other != null && other.rank + card.rank == 13) clearIndices(listOf(selectedIdx!!, idx))
                                                        else { store.playError(); selectedIdx = null }
                                                    }
                                                }
                                                "ELEVENS" -> {
                                                    if (card.rank >= 11) clearIndices(listOf(idx))
                                                    else if (selectedIdx == null) { selectedIdx = idx; store.playTap() }
                                                    else if (selectedIdx == idx) selectedIdx = null
                                                    else {
                                                        val other = board[selectedIdx!!]
                                                        if (other != null && other.rank + card.rank == 11) clearIndices(listOf(selectedIdx!!, idx))
                                                        else { store.playError(); selectedIdx = null }
                                                    }
                                                }
                                                else -> {
                                                    if (selectedIdx == null) { selectedIdx = idx; store.playTap() }
                                                    else if (selectedIdx == idx) selectedIdx = null
                                                    else {
                                                        val other = board[selectedIdx!!]
                                                        if (other != null && other.rank == card.rank) clearIndices(listOf(selectedIdx!!, idx))
                                                        else { store.playError(); selectedIdx = null }
                                                    }
                                                }
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            if (rule == "GOLF") {
                CrispPlayingCard(waste, modifier = Modifier.width(56.dp).height(76.dp))
                Button(
                    onClick = {
                        if (stock.isNotEmpty()) { waste = stock.first(); stock = stock.drop(1); store.playCardSlide() }
                        else { store.recordVaultLoss(game, "Stock Empty! Try a Fresh Deal."); level += 0 }
                    },
                    enabled = stock.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(containerColor = VaultPalette.Gold, contentColor = Color(0xFF0B0E14)),
                    modifier = Modifier.weight(1f).height(48.dp), shape = RoundedCornerShape(14.dp)
                ) { Text("Draw Stock (${stock.size})", fontWeight = FontWeight.Black) }
            }
            OutlinedButton(onClick = { level += 1 }, modifier = Modifier.weight(1f).height(48.dp), shape = RoundedCornerShape(14.dp)) {
                Text("Fresh Deal", fontWeight = FontWeight.Bold)
            }
        }
    }
}

// ==================== WAVE 7 ENGINE 21: MAHJONG / TRIPLE-TILE 3D EXTRUDED STACK MATCH ====================
@Composable
fun TileMatch3DEngine(game: VaultGame, store: TopGamesStore) {
    val accent = Color(game.accentHex)
    val symbols = remember(game.variantTag) {
        when (game.variantTag) {
            "FRUIT" -> listOf("🍒", "🍋", "🍉", "🍇", "🍊", "🥝")
            "OCEAN" -> listOf("🐚", "⭐", "🦀", "🐳", "🪸", "⚓")
            "SPACE" -> listOf("🚀", "🌙", "🪐", "⭐", "☄️", "🛸")
            "ANIMAL" -> listOf("🐼", "🦊", "🦉", "🐢", "🦁", "🦋")
            "BAKERY" -> listOf("🥐", "🍩", "🧁", "🍰", "🍪", "🥨")
            else -> listOf("🀄", "🎋", "🌸", "💎", "🏮", "🔱")
        }
    }
    var level by remember(game.id) { mutableStateOf(store.statsFor(game).currentLevel) }

    // 18 tiles = 6 exact triples -> guaranteed 100% solvable every level!
    val startTiles = remember(game.id, level) {
        val rng = Random(game.variantIndex * 53 + level * 41 + 17)
        symbols.flatMap { sym -> listOf(sym, sym, sym) }.shuffled(rng)
    }

    var board by remember(game.id, level) { mutableStateOf<List<String?>>(startTiles) }
    var tray by remember(game.id, level) { mutableStateOf<List<String>>(emptyList()) }
    var score by remember(game.id, level) { mutableStateOf(0) }

    Column(
        modifier = Modifier.widthIn(max = 520.dp).fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Stage" to "Lv.$level", "Tiles Left" to "${board.count { it != null }}", "Tray" to "${tray.size} / 7"))
        Text("Tap 3D bamboo tiles into the dock — match 3 identical tiles to pop!", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)

        // Carved Emerald-Baize Parlor Table holding 3D Extruded Mahjong Tiles
        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFF3E2311),
            border = BorderStroke(2.5.dp, VaultPalette.Gold.copy(alpha = 0.65f)),
            shadowElevation = 12.dp
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(7.dp)
                    .clip(RoundedCornerShape(17.dp))
                    .background(Brush.radialGradient(listOf(Color(0xFF144B37), Color(0xFF0A2B1F), Color(0xFF061912))))
                    .padding(12.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (r in 0..2) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            for (c in 0..5) {
                                val idx = r * 6 + c
                                val sym = board[idx]
                                if (sym == null) {
                                    Spacer(Modifier.weight(1f).height(68.dp))
                                } else {
                                    // Authentic 3D Bamboo-Backed Extruded Mahjong Tile!
                                    Surface(
                                        onClick = {
                                            if (tray.size >= 7) return@Surface
                                            val nextBoard = board.toMutableList().apply { this[idx] = null }
                                            val nextTray = (tray + sym).sorted().toMutableList()
                                            val triple = nextTray.groupingBy { it }.eachCount().entries.firstOrNull { it.value >= 3 }?.key
                                            if (triple != null) {
                                                repeat(3) { nextTray.remove(triple) }
                                                score += 60; store.playBubblePop()
                                            } else store.playClack()
                                            board = nextBoard; tray = nextTray
                                            if (nextBoard.all { it == null } && nextTray.isEmpty()) {
                                                store.recordVaultWin(game, score + 140, "${game.title} Lv.$level Cleared!")
                                                level += 1
                                            } else if (nextTray.size >= 7) {
                                                store.recordVaultLoss(game, "Collector Tray Full! Try again.")
                                                board = startTiles; tray = emptyList(); score = 0
                                            }
                                        },
                                        shape = RoundedCornerShape(13.dp),
                                        color = Color(0xFF15803D), // 3D emerald bamboo base extrusion!
                                        shadowElevation = 8.dp,
                                        modifier = Modifier.weight(1f).height(68.dp)
                                    ) {
                                        Box(
                                            Modifier
                                                .fillMaxSize()
                                                .padding(bottom = 5.dp, end = 2.dp)
                                                .clip(RoundedCornerShape(11.dp))
                                                .background(Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFF3E8D2))))
                                                .border(1.5.dp, Color(0xFFD6C2A3), RoundedCornerShape(11.dp)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(sym, fontSize = 25.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 7-Slot Brass-Rimmed Mahogany Collector Tray
        Surface(shape = RoundedCornerShape(18.dp), color = Color(0xFF3E2311), border = BorderStroke(2.dp, VaultPalette.Gold), shadowElevation = 10.dp, modifier = Modifier.fillMaxWidth().height(68.dp)) {
            Row(Modifier.fillMaxSize().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                for (slot in 0 until 7) {
                    val item = tray.getOrNull(slot)
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (item != null) Color(0xFF15803D) else Color(0xFF211006),
                        border = BorderStroke(1.dp, if (item != null) VaultPalette.Gold else Color(0xFF5C3419)),
                        modifier = Modifier.weight(1f).height(50.dp)
                    ) {
                        if (item != null) {
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .padding(bottom = 3.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xFFFFFDF7)),
                                contentAlignment = Alignment.Center
                            ) { Text(item, fontSize = 21.sp) }
                        } else Box(Modifier.fillMaxSize())
                    }
                }
            }
        }
    }
}
