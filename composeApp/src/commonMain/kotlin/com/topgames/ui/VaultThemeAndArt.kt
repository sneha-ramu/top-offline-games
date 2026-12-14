package com.topgames.ui

import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.TextUnit
import com.topgames.core.GameCategory
import com.topgames.core.GameId
import com.topgames.core.VaultThemeMode

object VaultPalette {
    val ObsidianBg = Color(0xFF0B1020)
    val ObsidianSurface = Color(0xFF141B2F)
    val ObsidianSurfaceAlt = Color(0xFF1C2540)
    val ObsidianOutline = Color(0xFF283352)

    val PaperBg = Color(0xFFFAF8F3)
    val PaperSurface = Color(0xFFFFFFFF)
    val PaperOutline = Color(0xFFE4DFD5)

    val FeltBg = Color(0xFF0B1F19)
    val FeltSurface = Color(0xFF133027)
    val FeltOutline = Color(0xFF244D40)

    val Indigo = Color(0xFF6366F1)
    val Gold = Color(0xFFF59E0B)
    val Emerald = Color(0xFF10B981)
    val Coral = Color(0xFFEF4444)
    val Sky = Color(0xFF0EA5E9)
    val Violet = Color(0xFF8B5CF6)
    val Pink = Color(0xFFEC4899)
}

private val CenteredStyle = LineHeightStyle(
    alignment = LineHeightStyle.Alignment.Center,
    trim = LineHeightStyle.Trim.Both
)

private val VaultTypography: Typography = run {
    val b = Typography()
    fun TextStyle.clean(): TextStyle = copy(lineHeight = TextUnit.Unspecified, lineHeightStyle = CenteredStyle)
    b.copy(
        displayLarge = b.displayLarge.clean(),
        displayMedium = b.displayMedium.clean(),
        displaySmall = b.displaySmall.clean(),
        headlineLarge = b.headlineLarge.clean(),
        headlineMedium = b.headlineMedium.clean(),
        headlineSmall = b.headlineSmall.clean(),
        titleLarge = b.titleLarge.clean(),
        titleMedium = b.titleMedium.clean(),
        titleSmall = b.titleSmall.clean(),
        bodyLarge = b.bodyLarge.clean(),
        bodyMedium = b.bodyMedium.clean(),
        bodySmall = b.bodySmall.clean(),
        labelLarge = b.labelLarge.clean(),
        labelMedium = b.labelMedium.clean(),
        labelSmall = b.labelSmall.clean()
    )
}

@Composable
fun TopOfflineGamesTheme(
    themeMode: VaultThemeMode,
    content: @Composable () -> Unit
) {
    val scheme = when (themeMode) {
        VaultThemeMode.OBSIDIAN_DARK -> darkColorScheme(
            primary = VaultPalette.Indigo,
            onPrimary = Color.White,
            secondary = VaultPalette.Gold,
            onSecondary = Color(0xFF0F172A),
            tertiary = VaultPalette.Emerald,
            onTertiary = Color.White,
            background = VaultPalette.ObsidianBg,
            surface = VaultPalette.ObsidianSurface,
            surfaceVariant = VaultPalette.ObsidianSurfaceAlt,
            onBackground = Color(0xFFF8FAFC),
            onSurface = Color(0xFFF1F5F9),
            onSurfaceVariant = Color(0xFF94A3B8),
            outline = VaultPalette.ObsidianOutline
        )
        VaultThemeMode.DAYLIGHT_PAPER -> lightColorScheme(
            primary = Color(0xFF3E4EB8),
            onPrimary = Color.White,
            secondary = Color(0xFFD97706),
            onSecondary = Color.White,
            tertiary = Color(0xFF059669),
            onTertiary = Color.White,
            background = VaultPalette.PaperBg,
            surface = VaultPalette.PaperSurface,
            surfaceVariant = Color(0xFFF1ECE2),
            onBackground = Color(0xFF111827),
            onSurface = Color(0xFF1F2937),
            onSurfaceVariant = Color(0xFF64748B),
            outline = VaultPalette.PaperOutline
        )
        VaultThemeMode.EMERALD_CLUB -> darkColorScheme(
            primary = Color(0xFFE5B85C),
            onPrimary = Color(0xFF121A17),
            secondary = Color(0xFF34D399),
            onSecondary = Color(0xFF082018),
            tertiary = Color(0xFF38BDF8),
            onTertiary = Color(0xFF082018),
            background = VaultPalette.FeltBg,
            surface = VaultPalette.FeltSurface,
            surfaceVariant = Color(0xFF1A3E33),
            onBackground = Color(0xFFF7F5EE),
            onSurface = Color(0xFFF3F4F6),
            onSurfaceVariant = Color(0xFF9FB8AE),
            outline = VaultPalette.FeltOutline
        )
    }
    MaterialTheme(colorScheme = scheme, typography = VaultTypography, content = content)
}

/**
 * Crisp zero-bloat miniature board artwork drawn dynamically per game so all 50 cards
 * look like bespoke Apple Arcade game posters!
 */
@Composable
fun GameCardArtwork(game: GameId, modifier: Modifier = Modifier) {
    val accent = Color(game.accentHex)
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val pad = minOf(w, h) * 0.14f

        // Rich subtle radial backdrop
        drawRect(
            brush = Brush.linearGradient(
                colors = listOf(accent.copy(alpha = 0.28f), accent.copy(alpha = 0.08f)),
                start = Offset(0f, 0f),
                end = Offset(w, h)
            )
        )

        when (game) {
            GameId.CHESS_BOT, GameId.CHECKERS_BOT, GameId.REVERSI_BOT -> {
                val side = minOf(w, h) * 0.72f
                val left = (w - side) / 2f
                val top = (h - side) / 2f
                val cell = side / 4f
                for (r in 0 until 4) for (c in 0 until 4) {
                    val dark = (r + c) % 2 == 1
                    drawRect(
                        color = if (dark) accent.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.85f),
                        topLeft = Offset(left + c * cell, top + r * cell),
                        size = Size(cell, cell)
                    )
                }
                // Highlight chess crown or disc
                drawCircle(
                    color = if (game == GameId.CHESS_BOT) VaultPalette.Gold else Color(0xFF111827),
                    radius = cell * 0.36f,
                    center = Offset(left + cell * 1.5f, top + cell * 1.5f)
                )
                drawCircle(
                    color = Color.White,
                    radius = cell * 0.36f,
                    center = Offset(left + cell * 2.5f, top + cell * 2.5f)
                )
            }
            GameId.BLOCK_CLEAR, GameId.TANGRAM_FIT -> {
                val cell = minOf(w, h) * 0.18f
                val ox = w * 0.5f - cell * 1.5f
                val oy = h * 0.5f - cell * 1.5f
                val blocks = listOf(0 to 0, 1 to 0, 2 to 0, 1 to 1, 1 to 2, 2 to 2)
                blocks.forEachIndexed { idx, (cx, cy) ->
                    val col = if (idx < 3) accent else VaultPalette.Gold
                    drawRoundRect(
                        color = col,
                        topLeft = Offset(ox + cx * cell + 2f, oy + cy * cell + 2f),
                        size = Size(cell - 4f, cell - 4f),
                        cornerRadius = CornerRadius(6f, 6f)
                    )
                }
            }
            GameId.GEM_CRUSH -> {
                val colors = listOf(VaultPalette.Pink, VaultPalette.Sky, VaultPalette.Gold, VaultPalette.Emerald)
                val step = minOf(w, h) * 0.24f
                val ox = w * 0.5f - step
                val oy = h * 0.5f - step * 0.5f
                for (r in 0 until 2) for (c in 0 until 3) {
                    val cx = ox + c * step
                    val cy = oy + r * step
                    val p = Path().apply {
                        moveTo(cx, cy - step * 0.36f)
                        lineTo(cx + step * 0.36f, cy)
                        lineTo(cx, cy + step * 0.36f)
                        lineTo(cx - step * 0.36f, cy)
                        close()
                    }
                    drawPath(p, color = colors[(r * 3 + c) % colors.size])
                }
            }
            GameId.LIQUID_SORT -> {
                val tubeW = minOf(w, h) * 0.16f
                val tubeH = minOf(w, h) * 0.62f
                val cols = listOf(VaultPalette.Sky, VaultPalette.Pink, VaultPalette.Gold)
                for (i in 0 until 3) {
                    val x = w * 0.5f + (i - 1) * tubeW * 1.6f - tubeW / 2f
                    val y = (h - tubeH) / 2f
                    drawRoundRect(
                        color = cols[i].copy(alpha = 0.85f),
                        topLeft = Offset(x + 2f, y + tubeH * 0.35f),
                        size = Size(tubeW - 4f, tubeH * 0.63f),
                        cornerRadius = CornerRadius(8f, 8f)
                    )
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.8f),
                        topLeft = Offset(x, y),
                        size = Size(tubeW, tubeH),
                        cornerRadius = CornerRadius(10f, 10f),
                        style = Stroke(width = 3f)
                    )
                }
            }
            GameId.CROWN_QUEENS, GameId.SUN_MOON_BINARY, GameId.PATH_ZIP, GameId.COLOR_FLOW -> {
                val side = minOf(w, h) * 0.68f
                val left = (w - side) / 2f
                val top = (h - side) / 2f
                val c = side / 3f
                for (r in 0 until 3) for (col in 0 until 3) {
                    drawRoundRect(
                        color = if ((r + col) % 2 == 0) accent.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.22f),
                        topLeft = Offset(left + col * c + 2f, top + r * c + 2f),
                        size = Size(c - 4f, c - 4f),
                        cornerRadius = CornerRadius(6f, 6f)
                    )
                }
                drawLine(
                    color = VaultPalette.Gold,
                    start = Offset(left + c * 0.5f, top + c * 0.5f),
                    end = Offset(left + c * 2.5f, top + c * 2.5f),
                    strokeWidth = 6f,
                    cap = StrokeCap.Round
                )
                drawCircle(VaultPalette.Gold, radius = c * 0.26f, center = Offset(left + c * 0.5f, top + c * 0.5f))
                drawCircle(Color.White, radius = c * 0.26f, center = Offset(left + c * 2.5f, top + c * 2.5f))
            }
            else -> {
                // Clean geometric emblem matched to category
                val cx = w / 2f
                val cy = h / 2f
                val r = minOf(w, h) * 0.30f
                when (game.category) {
                    GameCategory.BOARD_BOT -> {
                        drawRoundRect(
                            color = accent.copy(alpha = 0.78f),
                            topLeft = Offset(cx - r * 1.15f, cy - r * 0.85f),
                            size = Size(r * 2.3f, r * 1.7f),
                            cornerRadius = CornerRadius(14f, 14f)
                        )
                        drawCircle(Color.White, radius = r * 0.32f, center = Offset(cx - r * 0.42f, cy))
                        drawCircle(VaultPalette.Gold, radius = r * 0.32f, center = Offset(cx + r * 0.42f, cy))
                    }
                    GameCategory.LOGIC_GRID -> {
                        val s = r * 1.9f
                        val c = s / 3f
                        for (row in 0 until 3) for (col in 0 until 3) {
                            drawRoundRect(
                                color = if ((row * 3 + col) % 2 == 0) accent.copy(alpha = 0.82f) else Color.White.copy(alpha = 0.28f),
                                topLeft = Offset(cx - s / 2f + col * c + 2f, cy - s / 2f + row * c + 2f),
                                size = Size(c - 4f, c - 4f),
                                cornerRadius = CornerRadius(6f, 6f)
                            )
                        }
                    }
                    GameCategory.WORD_CIPHER -> {
                        val box = r * 0.72f
                        for (i in 0 until 4) {
                            val bx = cx + (i - 1.5f) * (box + 4f) - box / 2f
                            drawRoundRect(
                                color = if (i == 1) VaultPalette.Emerald else if (i == 2) VaultPalette.Gold else accent.copy(alpha = 0.72f),
                                topLeft = Offset(bx, cy - box / 2f),
                                size = Size(box, box),
                                cornerRadius = CornerRadius(8f, 8f)
                            )
                        }
                    }
                    GameCategory.CARDS_ARCADE -> {
                        // Crisp playing card fan
                        for (i in -1..1) {
                            drawRoundRect(
                                color = if (i == 0) Color.White else accent.copy(alpha = 0.78f),
                                topLeft = Offset(cx + i * r * 0.48f - r * 0.48f, cy - r * 0.72f + kotlin.math.abs(i) * 4f),
                                size = Size(r * 0.96f, r * 1.44f),
                                cornerRadius = CornerRadius(10f, 10f)
                            )
                        }
                        drawCircle(accent, radius = r * 0.22f, center = Offset(cx, cy))
                    }
                    GameCategory.DAILY_VIRAL -> {
                        drawCircle(accent.copy(alpha = 0.85f), radius = r, center = Offset(cx, cy))
                        drawCircle(Color.White.copy(alpha = 0.9f), radius = r * 0.44f, center = Offset(cx, cy))
                    }
                }
            }
        }
    }
}
