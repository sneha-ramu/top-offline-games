package com.topgames.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.*
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * 10 Bespoke Gaming-Console Worlds eliminating any "templated app" feel across all 5,000 games.
 * Every game resolves to a rich world atmosphere with:
 *  - Custom procedural layered backdrop (mahogany wood grain, emerald felt, synthwave horizon grid,
 *    candy bokeh sky, Kyoto koi ripples, stadium floodlights, storybook clouds, neural mesh, etc.)
 *  - Custom-styled Console Top Stage HUD chrome (beveled glass/brass/neon pills & world emblem)
 *  - Per-game deterministic lighting shift so even sibling titles feel unique!
 */
enum class ConsoleWorldStyle(
    val worldName: String,
    val bgTop: Color,
    val bgMid: Color,
    val bgBottom: Color,
    val chromeBg: Color,
    val chromeBorder: Color,
    val pillAccent: Color,
    val titleColor: Color,
    val icon: ImageVector
) {
    CANDY_WONDERLAND(
        "Candy Studio",
        Color(0xFF2D1248), Color(0xFF1F1137), Color(0xFF120B24),
        Color(0xFF3B1A5E).copy(alpha = 0.88f), Color(0xFFF472B6),
        Color(0xFFF472B6), Color(0xFFFFF1F2), Icons.Rounded.AutoAwesome
    ),
    ROYAL_MAHOGANY_PARLOR(
        "Royal Parlor",
        Color(0xFF2A1810), Color(0xFF1E110B), Color(0xFF120A07),
        Color(0xFF3A2116).copy(alpha = 0.90f), Color(0xFFF59E0B),
        Color(0xFFF59E0B), Color(0xFFFFFBEB), Icons.Rounded.WorkspacePremium
    ),
    EMERALD_CASINO_CLUB(
        "Velvet Club",
        Color(0xFF0A2E22), Color(0xFF072118), Color(0xFF04140F),
        Color(0xFF0E3C2D).copy(alpha = 0.90f), Color(0xFFEAB308),
        Color(0xFF10B981), Color(0xFFECFDF5), Icons.Rounded.Style
    ),
    CYBER_NEON_ARCADE(
        "Neon Arcade",
        Color(0xFF0B0E2B), Color(0xFF130B2E), Color(0xFF060918),
        Color(0xFF17143D).copy(alpha = 0.88f), Color(0xFF38BDF8),
        Color(0xFF38BDF8), Color(0xFFF0F9FF), Icons.Rounded.RocketLaunch
    ),
    SUNLIT_STUDIO_LOGIC(
        "Logic Atelier",
        Color(0xFF111C33), Color(0xFF0E1729), Color(0xFF080E1B),
        Color(0xFF182744).copy(alpha = 0.90f), Color(0xFF60A5FA),
        Color(0xFF38BDF8), Color(0xFFF8FAFC), Icons.Rounded.GridOn
    ),
    COZY_WORD_LIBRARY(
        "Lexicon Lounge",
        Color(0xFF221A17), Color(0xFF191311), Color(0xFF100C0B),
        Color(0xFF302420).copy(alpha = 0.90f), Color(0xFFD97706),
        Color(0xFF10B981), Color(0xFFFEFCE8), Icons.Rounded.MenuBook
    ),
    STADIUM_ARENA_SPORTS(
        "Arena Stadium",
        Color(0xFF102238), Color(0xFF0B1728), Color(0xFF07101C),
        Color(0xFF162F4D).copy(alpha = 0.90f), Color(0xFFF97316),
        Color(0xFFF97316), Color(0xFFFFF7ED), Icons.Rounded.SportsEsports
    ),
    ZEN_KYOTO_SPA(
        "Kyoto Zen",
        Color(0xFF0D262B), Color(0xFF0A1D22), Color(0xFF061317),
        Color(0xFF12343B).copy(alpha = 0.88f), Color(0xFF2DD4BF),
        Color(0xFF2DD4BF), Color(0xFFF0FDFA), Icons.Rounded.Spa
    ),
    KIDS_STORYBOOK_SKY(
        "Storybook Box",
        Color(0xFF1E3A5F), Color(0xFF1A2E52), Color(0xFF13213D),
        Color(0xFF254975).copy(alpha = 0.92f), Color(0xFFFACC15),
        Color(0xFFFACC15), Color(0xFFFFFFFF), Icons.Rounded.Palette
    ),
    COGNITIVE_NEURAL_LAB(
        "Neural Gym",
        Color(0xFF1B123A), Color(0xFF130D2B), Color(0xFF0B081A),
        Color(0xFF261A52).copy(alpha = 0.90f), Color(0xFFA855F7),
        Color(0xFFA855F7), Color(0xFFFAF5FF), Icons.Rounded.Psychology
    )
}

fun resolveConsoleWorld(game: VaultGame): ConsoleWorldStyle {
    return when (game.engineFamily) {
        EngineFamily.KIDS_TAP_COLORING,
        EngineFamily.KIDS_JIGSAW_SNAP,
        EngineFamily.KIDS_TRACING_PAD -> ConsoleWorldStyle.KIDS_STORYBOOK_SKY

        EngineFamily.ASMR_POP_IT_3D,
        EngineFamily.ASMR_NEWTON_CHIMES,
        EngineFamily.ASMR_KINETIC_SAND,
        EngineFamily.CREATIVE_ZEN_CANVAS,
        EngineFamily.MUSIC_INSTRUMENT -> ConsoleWorldStyle.ZEN_KYOTO_SPA

        EngineFamily.GRAVITY_FRUIT_MERGE,
        EngineFamily.SKY_TOWER_STACK -> ConsoleWorldStyle.CANDY_WONDERLAND

        EngineFamily.COLOR_MATCH_CARDS,
        EngineFamily.BLACKJACK_CASINO,
        EngineFamily.SOLITAIRE_VARIANTS,
        EngineFamily.TILE_MATCH_3D,
        EngineFamily.DICE_STRATEGY -> ConsoleWorldStyle.EMERALD_CASINO_CLUB

        EngineFamily.PARTY_TANK_RICOCHET,
        EngineFamily.CUBE_JUMP_DASH,
        EngineFamily.BRICK_ARKANOID,
        EngineFamily.STAR_BLASTER,
        EngineFamily.LANE_RUNNER,
        EngineFamily.BUBBLE_CANNON,
        EngineFamily.BALLZ_BOUNCE,
        EngineFamily.MAZE_CHASE,
        EngineFamily.LASER_OPTICS -> ConsoleWorldStyle.CYBER_NEON_ARCADE

        EngineFamily.PARTY_SUMO_RING,
        EngineFamily.PHYSICS_LAUNCH,
        EngineFamily.SPLIT_PARTY_2P -> ConsoleWorldStyle.STADIUM_ARENA_SPORTS

        EngineFamily.GOMOKU_BOARD,
        EngineFamily.HEX_TERRITORY,
        EngineFamily.TOWER_DEFENSE -> ConsoleWorldStyle.ROYAL_MAHOGANY_PARLOR

        EngineFamily.BOGGLE_SWIPE,
        EngineFamily.ANAGRAM_SCRAMBLE,
        EngineFamily.OFFLINE_TRIVIA -> ConsoleWorldStyle.COZY_WORD_LIBRARY

        EngineFamily.COGNITIVE_GYM,
        EngineFamily.MATH_BLITZ -> ConsoleWorldStyle.COGNITIVE_NEURAL_LAB

        EngineFamily.GRID_DEDUCTION,
        EngineFamily.FLIP_SYMMETRY,
        EngineFamily.PATTERN_CONNECT,
        EngineFamily.ICE_SLIDE_MAZE -> ConsoleWorldStyle.SUNLIT_STUDIO_LOGIC

        EngineFamily.LEGACY_FLAGSHIP -> when (game.legacyGameId) {
            GameId.GEM_CRUSH, GameId.FRUIT_SLICE, GameId.STACK_TOWER, GameId.LINK_2248 -> ConsoleWorldStyle.CANDY_WONDERLAND
            GameId.POOL_8_BALL, GameId.KLONDIKE_SOLITAIRE, GameId.SPIDER_SOLITAIRE,
            GameId.FREECELL_SOLITAIRE, GameId.TRIPEAKS_SOLITAIRE, GameId.MAHJONG_PAIRS,
            GameId.YATZY_DICE -> ConsoleWorldStyle.EMERALD_CASINO_CLUB
            GameId.CHESS_BOT, GameId.CHECKERS_BOT, GameId.REVERSI_BOT, GameId.FOUR_IN_ROW_BOT,
            GameId.LUDO_RACE, GameId.SNAKES_LADDERS, GameId.MANCALA_KALAH, GameId.BACKGAMMON_CLASSIC,
            GameId.DOMINOES_DRAW, GameId.DOTS_AND_BOXES, GameId.NAVAL_GRID, GameId.ULTIMATE_TTT -> ConsoleWorldStyle.ROYAL_MAHOGANY_PARLOR
            GameId.AIR_HOCKEY_2P, GameId.TANK_BATTLE_2P, GameId.BRICK_BREAKER,
            GameId.CLASSIC_SNAKE, GameId.FLAPPY_GLIDE -> ConsoleWorldStyle.CYBER_NEON_ARCADE
            GameId.SUMO_RING_2P, GameId.BASKETBALL_SWIPE, GameId.PRO_DARTS,
            GameId.PENALTY_KICK, GameId.CARROM_FLICK, GameId.MINI_GOLF_9 -> ConsoleWorldStyle.STADIUM_ARENA_SPORTS
            GameId.BUBBLE_WRAP_ZEN, GameId.BAMBOO_CHIMES_ZEN, GameId.NEWTON_CRADLE_ZEN,
            GameId.ZEN_SAND_GARDEN, GameId.FIDGET_SWITCHES_ZEN, GameId.WOODEN_DOMINOES_ZEN,
            GameId.GLOW_MANDALA_ZEN, GameId.PEBBLE_RIPPLE_ZEN -> ConsoleWorldStyle.ZEN_KYOTO_SPA
            GameId.FIVE_LETTER_GUESS, GameId.WORD_LINKS_4X4, GameId.MINI_CROSSWORD,
            GameId.WORD_SEARCH, GameId.LETTER_WHEEL, GameId.SPELLING_HIVE,
            GameId.CRYPTOGRAM_QUOTES, GameId.WORD_RESCUE, GameId.IMPOSTOR_PARTY -> ConsoleWorldStyle.COZY_WORD_LIBRARY
            else -> ConsoleWorldStyle.SUNLIT_STUDIO_LOGIC
        }
    }
}

/**
 * Custom Procedural Console World Backdrop — gives every game its own unmistakable
 * environmental lighting, horizon art, wood/felt/neon/zen texture, and per-game accent glow.
 */
@Composable
fun ConsoleWorldBackdrop(
    world: ConsoleWorldStyle,
    game: VaultGame,
    modifier: Modifier = Modifier
) {
    val accent = Color(game.accentHex)
    val seed = game.number * 37 + game.variantIndex * 13

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        // 1. Rich 3-stop atmospheric base gradient unique to each world
        drawRect(
            brush = Brush.verticalGradient(
                listOf(world.bgTop, world.bgMid, world.bgBottom)
            )
        )

        // 2. Per-game unique ambient aura spotlight (so even sibling games feel visually distinct)
        val spotX = w * (0.25f + ((seed % 50) / 100f))
        drawCircle(
            brush = Brush.radialGradient(
                listOf(accent.copy(alpha = 0.22f), Color.Transparent),
                center = Offset(spotX, h * 0.16f),
                radius = maxOf(w, h) * 0.62f
            ),
            radius = maxOf(w, h) * 0.62f,
            center = Offset(spotX, h * 0.16f)
        )

        // 3. Bespoke environmental world art layer
        when (world) {
            ConsoleWorldStyle.ROYAL_MAHOGANY_PARLOR -> {
                // Warm vertical mahogany wood planks + subtle brass parlor frame border
                val plankW = w / 7f
                for (i in 0..7) {
                    val x = i * plankW
                    drawLine(Color(0xFF4A2A1B).copy(alpha = 0.24f), Offset(x, 0f), Offset(x, h), 2f)
                    drawLine(Color.Black.copy(alpha = 0.22f), Offset(x + 2f, 0f), Offset(x + 2f, h), 1.5f)
                }
                // Warm brass parlor corner trim
                drawRoundRect(
                    color = Color(0xFFF59E0B).copy(alpha = 0.16f),
                    topLeft = Offset(10f, 10f),
                    size = Size(w - 20f, h - 20f),
                    cornerRadius = CornerRadius(24f, 24f),
                    style = Stroke(2f)
                )
            }

            ConsoleWorldStyle.EMERALD_CASINO_CLUB -> {
                // Overhead billiard chandelier spotlight + classic gold double-pinstripe felt rail
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(Color(0xFF10B981).copy(alpha = 0.24f), Color.Transparent),
                        center = Offset(w * 0.5f, h * 0.44f),
                        radius = w * 0.72f
                    ),
                    radius = w * 0.72f,
                    center = Offset(w * 0.5f, h * 0.44f)
                )
                drawRoundRect(
                    color = Color(0xFFEAB308).copy(alpha = 0.22f),
                    topLeft = Offset(12f, 12f),
                    size = Size(w - 24f, h - 24f),
                    cornerRadius = CornerRadius(26f, 26f),
                    style = Stroke(1.8f)
                )
                drawRoundRect(
                    color = Color(0xFFEAB308).copy(alpha = 0.10f),
                    topLeft = Offset(18f, 18f),
                    size = Size(w - 36f, h - 36f),
                    cornerRadius = CornerRadius(22f, 22f),
                    style = Stroke(1f)
                )
            }

            ConsoleWorldStyle.CYBER_NEON_ARCADE -> {
                // Synthwave receding 3D perspective neon floor grid + starfield
                val horizonY = h * 0.64f
                for (i in 0..14) {
                    val sx = ((seed * 19 + i * 97) % 100) / 100f * w
                    val sy = ((seed * 11 + i * 53) % 58) / 100f * h
                    drawCircle(Color.White.copy(alpha = 0.24f), radius = 1.6f + (i % 3), center = Offset(sx, sy))
                }
                // Perspective rays from vanishing point
                for (k in -5..5) {
                    drawLine(
                        color = accent.copy(alpha = 0.16f),
                        start = Offset(w * 0.5f + k * w * 0.04f, horizonY),
                        end = Offset(w * 0.5f + k * w * 0.28f, h),
                        strokeWidth = 1.4f
                    )
                }
                // Horizontal perspective scan lines
                for (r in 0..6) {
                    val t = r / 6f
                    val y = horizonY + (h - horizonY) * (t * t)
                    drawLine(accent.copy(alpha = 0.12f + t * 0.14f), Offset(0f, y), Offset(w, y), 1.3f)
                }
            }

            ConsoleWorldStyle.CANDY_WONDERLAND -> {
                // Floating luminous sugar-bokeh orbs & warm fairy glow
                val bokehColors = listOf(Color(0xFFF472B6), Color(0xFFFACC15), Color(0xFF38BDF8), Color(0xFFA855F7))
                for (i in 0..10) {
                    val bx = ((seed * 23 + i * 73) % 94 + 3) / 100f * w
                    val by = ((seed * 13 + i * 89) % 92 + 4) / 100f * h
                    val br = 24f + (i % 4) * 18f
                    drawCircle(bokehColors[i % bokehColors.size].copy(alpha = 0.09f), br, Offset(bx, by))
                    drawCircle(Color.White.copy(alpha = 0.07f), br * 0.35f, Offset(bx - br * 0.25f, by - br * 0.25f))
                }
            }

            ConsoleWorldStyle.STADIUM_ARENA_SPORTS -> {
                // Twin stadium floodlight beams sweeping diagonally across the arena
                val leftBeam = Path().apply {
                    moveTo(0f, 0f); lineTo(w * 0.52f, h * 0.72f); lineTo(w * 0.12f, h * 0.78f); close()
                }
                val rightBeam = Path().apply {
                    moveTo(w, 0f); lineTo(w * 0.88f, h * 0.78f); lineTo(w * 0.48f, h * 0.72f); close()
                }
                drawPath(leftBeam, Color.White.copy(alpha = 0.045f))
                drawPath(rightBeam, Color.White.copy(alpha = 0.045f))
                // Stadium arc lines
                drawCircle(accent.copy(alpha = 0.11f), w * 0.42f, Offset(w * 0.5f, h * 0.5f), style = Stroke(2f))
            }

            ConsoleWorldStyle.ZEN_KYOTO_SPA -> {
                // Gentle concentric koi-pond ripples + drifting sakura glow dots
                val cx = w * 0.5f
                val cy = h * 0.52f
                for (r in 1..5) {
                    drawCircle(
                        color = Color(0xFF2DD4BF).copy(alpha = 0.09f / r + 0.02f),
                        radius = w * 0.14f * r,
                        center = Offset(cx, cy),
                        style = Stroke(1.6f)
                    )
                }
                for (i in 0..8) {
                    val px = ((seed + i * 67) % 92 + 4) / 100f * w
                    val py = ((seed + i * 43) % 88 + 6) / 100f * h
                    drawCircle(Color(0xFFF9A8D4).copy(alpha = 0.16f), 5f + (i % 3) * 2f, Offset(px, py))
                }
            }

            ConsoleWorldStyle.KIDS_STORYBOOK_SKY -> {
                // Soft painted clouds + twinkling storybook stars
                for (i in 0..10) {
                    val sx = ((seed + i * 71) % 92 + 4) / 100f * w
                    val sy = ((seed + i * 37) % 35 + 4) / 100f * h
                    drawCircle(Color(0xFFFDE047).copy(alpha = 0.30f), 2.5f + (i % 3), Offset(sx, sy))
                }
                // Soft cloud puffs near top corners
                drawCircle(Color.White.copy(alpha = 0.07f), 52f, Offset(w * 0.15f, h * 0.14f))
                drawCircle(Color.White.copy(alpha = 0.07f), 38f, Offset(w * 0.24f, h * 0.15f))
                drawCircle(Color.White.copy(alpha = 0.07f), 56f, Offset(w * 0.86f, h * 0.18f))
                drawCircle(Color.White.copy(alpha = 0.07f), 40f, Offset(w * 0.76f, h * 0.19f))
            }

            ConsoleWorldStyle.COZY_WORD_LIBRARY -> {
                // Subtle leather-book gold filigree rules & warm lamp dust motes
                drawLine(Color(0xFFD97706).copy(alpha = 0.18f), Offset(18f, 18f), Offset(w - 18f, 18f), 1.2f)
                drawLine(Color(0xFFD97706).copy(alpha = 0.18f), Offset(18f, h - 18f), Offset(w - 18f, h - 18f), 1.2f)
                for (i in 0..9) {
                    val mx = ((seed + i * 83) % 90 + 5) / 100f * w
                    val my = ((seed + i * 59) % 90 + 5) / 100f * h
                    drawCircle(Color(0xFFFDE68A).copy(alpha = 0.12f), 3f + (i % 3) * 1.5f, Offset(mx, my))
                }
            }

            ConsoleWorldStyle.COGNITIVE_NEURAL_LAB -> {
                // Connected constellation nodes
                val pts = List(7) { i ->
                    val ang = i * (2.0 * PI / 7.0) + (seed % 10) * 0.15
                    Offset(
                        w * 0.5f + cos(ang).toFloat() * w * 0.38f,
                        h * 0.45f + sin(ang).toFloat() * h * 0.30f
                    )
                }
                for (i in pts.indices) {
                    val next = pts[(i + 2) % pts.size]
                    drawLine(Color(0xFFA855F7).copy(alpha = 0.11f), pts[i], next, 1.4f)
                    drawCircle(Color(0xFFC084FC).copy(alpha = 0.18f), 5f, pts[i])
                }
            }

            ConsoleWorldStyle.SUNLIT_STUDIO_LOGIC -> {
                // Minimalist architectural dot-matrix studio canvas
                val step = 34f
                var y = step
                while (y < h) {
                    var x = step
                    while (x < w) {
                        drawCircle(Color(0xFF93C5FD).copy(alpha = 0.08f), 1.4f, Offset(x, y))
                        x += step
                    }
                    y += step
                }
            }
        }
    }
}

/**
 * Bespoke Console-Level Top Stage Chrome replacing the uniform templated utility header.
 * Dynamically adapts materials, glowing accent rails, world emblem, and level crown to each game!
 */
@Composable
fun ConsoleTopStageBar(
    game: VaultGame,
    world: ConsoleWorldStyle,
    stats: GameStats,
    botSkill: BotSkillLevel,
    musicEnabled: Boolean,
    bgmEnabled: Boolean = false,
    isDesktopStage: Boolean,
    onBack: () -> Unit,
    onCycleBot: () -> Unit,
    onOpenRules: () -> Unit,
    onToggleMusic: () -> Unit,
    onToggleBgm: () -> Unit = {},
    onCycleTheme: () -> Unit
) {
    val accent = Color(game.accentHex)

    Surface(
        color = world.chromeBg,
        shadowElevation = 6.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth().statusBarsPadding()) {
            // Top luminous console accent hairline
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.5.dp)
                    .background(
                        Brush.horizontalGradient(
                            listOf(Color.Transparent, world.chromeBorder, accent, world.chromeBorder, Color.Transparent)
                        )
                    )
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (isDesktopStage) 20.dp else 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Console Back Pill styled with world border
                Surface(
                    onClick = onBack,
                    shape = RoundedCornerShape(14.dp),
                    color = Color.Black.copy(alpha = 0.34f),
                    border = BorderStroke(1.2.dp, world.chromeBorder.copy(alpha = 0.55f)),
                    modifier = Modifier.height(36.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxHeight().padding(horizontal = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = world.titleColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            if (isDesktopStage) "Hub" else "Back",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Black,
                            color = world.titleColor
                        )
                    }
                }

                // World Emblem + Game Title + Level Crown Badge
                Row(
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = accent.copy(alpha = 0.22f),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.65f)),
                        modifier = Modifier.size(30.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(world.icon, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Column(horizontalAlignment = Alignment.Start) {
                        Text(
                            game.title,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Black,
                            color = world.titleColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val tier = InfiniteLevelDifficulty.tierFor(stats.currentLevel)
                        val tierCol = Color(tier.badgeHex)
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                world.worldName.uppercase(),
                                fontSize = 8.5.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 0.4.sp,
                                color = world.pillAccent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Text("•", fontSize = 8.5.sp, color = world.titleColor.copy(alpha = 0.45f))
                            Text(
                                "LV.${stats.currentLevel}",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = world.titleColor.copy(alpha = 0.90f),
                                maxLines = 1,
                                softWrap = false
                            )
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = tierCol.copy(alpha = 0.22f),
                                border = BorderStroke(0.8.dp, tierCol.copy(alpha = 0.65f))
                            ) {
                                Text(
                                    tier.label,
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.Black,
                                    color = tierCol,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                }

                // Right-side Console Action Controls
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (game.supportsThinkingBot && isDesktopStage) {
                        Surface(
                            onClick = onCycleBot,
                            shape = RoundedCornerShape(12.dp),
                            color = VaultPalette.Gold.copy(alpha = 0.20f),
                            border = BorderStroke(1.dp, VaultPalette.Gold.copy(alpha = 0.65f)),
                            modifier = Modifier.height(34.dp)
                        ) {
                            Row(
                                Modifier.fillMaxHeight().padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(Icons.Rounded.SmartToy, null, tint = VaultPalette.Gold, modifier = Modifier.size(14.dp))
                                Text("AI: ${botSkill.label}", fontSize = 11.sp, fontWeight = FontWeight.Black, color = VaultPalette.Gold)
                            }
                        }
                    }
                    ConsoleChromeIconBtn(
                        icon = Icons.Rounded.HelpOutline,
                        desc = "Rules",
                        borderColor = world.chromeBorder,
                        tint = world.titleColor,
                        onClick = onOpenRules
                    )
                    ConsoleChromeIconBtn(
                        icon = if (bgmEnabled) Icons.Rounded.MusicNote else Icons.Rounded.MusicOff,
                        desc = "Toggle parlor music",
                        borderColor = if (bgmEnabled) VaultPalette.Gold else world.chromeBorder.copy(alpha = 0.45f),
                        tint = if (bgmEnabled) VaultPalette.Gold else world.titleColor.copy(alpha = 0.55f),
                        onClick = onToggleBgm
                    )
                    ConsoleChromeIconBtn(
                        icon = if (musicEnabled) Icons.Rounded.VolumeUp else Icons.Rounded.VolumeOff,
                        desc = "Toggle sound effects",
                        borderColor = if (musicEnabled) accent else world.chromeBorder.copy(alpha = 0.45f),
                        tint = if (musicEnabled) accent else world.titleColor.copy(alpha = 0.55f),
                        onClick = onToggleMusic
                    )
                    if (isDesktopStage) {
                        ConsoleChromeIconBtn(
                            icon = Icons.Rounded.Palette,
                            desc = "Theme",
                            borderColor = world.chromeBorder,
                            tint = world.titleColor,
                            onClick = onCycleTheme
                        )
                    }
                }
            }
            HorizontalDivider(thickness = 1.dp, color = world.chromeBorder.copy(alpha = 0.30f))
        }
    }
}

@Composable
private fun ConsoleChromeIconBtn(
    icon: ImageVector,
    desc: String,
    borderColor: Color,
    tint: Color,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = Color.Black.copy(alpha = 0.32f),
        border = BorderStroke(1.dp, borderColor.copy(alpha = 0.55f)),
        modifier = Modifier.size(34.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = desc, tint = tint, modifier = Modifier.size(16.dp))
        }
    }
}
