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
import com.topgames.core.GameArtworkKind
import com.topgames.core.GameCategory
import com.topgames.core.GameId
import com.topgames.core.VaultGame
import com.topgames.core.VaultThemeMode

object VaultPalette {
    val ObsidianBg = Color(0xFF0B0E14)
    val ObsidianSurface = Color(0xFF151B26)
    val ObsidianSurfaceAlt = Color(0xFF1D2638)
    val ObsidianOutline = Color(0xFF263248)

    val PaperBg = Color(0xFFFAF8F3)
    val PaperSurface = Color(0xFFFFFFFF)
    val PaperOutline = Color(0xFFE4DFD5)

    val FeltBg = Color(0xFF0B1F19)
    val FeltSurface = Color(0xFF133027)
    val FeltOutline = Color(0xFF244D40)

    val Indigo = Color(0xFF6366F1)
    val Gold = Color(0xFFF5B041)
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
                val side = minOf(w, h) * 0.76f
                val left = (w - side) / 2f
                val top = (h - side) / 2f
                val cell = side / 4f
                // Warm Walnut & Brushed Gold Board Frame
                drawRoundRect(Color.Black.copy(alpha = 0.35f), Offset(left - 4f, top - 2f), Size(side + 10f, side + 10f), CornerRadius(10f, 10f))
                drawRoundRect(Color(0xFF3E2311), Offset(left - 5f, top - 5f), Size(side + 10f, side + 10f), CornerRadius(10f, 10f))
                drawRoundRect(VaultPalette.Gold.copy(alpha = 0.78f), Offset(left - 5f, top - 5f), Size(side + 10f, side + 10f), CornerRadius(10f, 10f), style = Stroke(1.8f))
                for (r in 0 until 4) for (c in 0 until 4) {
                    val dark = (r + c) % 2 == 1
                    drawRect(
                        color = if (dark) Color(0xFF5D7A56) else Color(0xFFF3EBD6),
                        topLeft = Offset(left + c * cell, top + r * cell),
                        size = Size(cell, cell)
                    )
                }
                if (game == GameId.CHESS_BOT) {
                    // Crisp Vector Staunton Knight Emblem with soft shadow & gold highlight
                    val kx = w * 0.50f
                    val ky = h * 0.50f
                    val ks = side * 0.74f
                    val shadowKnight = Path().apply {
                        moveTo(kx - ks * 0.30f + 2.5f, ky + ks * 0.38f + 3.5f)
                        lineTo(kx + ks * 0.30f + 2.5f, ky + ks * 0.38f + 3.5f)
                        lineTo(kx + ks * 0.24f + 2.5f, ky + ks * 0.16f + 3.5f)
                        cubicTo(kx + ks * 0.28f + 2.5f, ky - ks * 0.14f + 3.5f, kx + ks * 0.14f + 2.5f, ky - ks * 0.34f + 3.5f, kx - ks * 0.04f + 2.5f, ky - ks * 0.38f + 3.5f)
                        lineTo(kx - ks * 0.12f + 2.5f, ky - ks * 0.44f + 3.5f)
                        lineTo(kx - ks * 0.14f + 2.5f, ky - ks * 0.28f + 3.5f)
                        lineTo(kx - ks * 0.32f + 2.5f, ky - ks * 0.10f + 3.5f)
                        lineTo(kx - ks * 0.24f + 2.5f, ky + ks * 0.02f + 3.5f)
                        lineTo(kx - ks * 0.06f + 2.5f, ky - ks * 0.04f + 3.5f)
                        lineTo(kx - ks * 0.20f + 2.5f, ky + ks * 0.18f + 3.5f)
                        close()
                    }
                    drawPath(shadowKnight, Color.Black.copy(alpha = 0.42f))
                    val knight = Path().apply {
                        moveTo(kx - ks * 0.30f, ky + ks * 0.38f)
                        lineTo(kx + ks * 0.30f, ky + ks * 0.38f)
                        lineTo(kx + ks * 0.24f, ky + ks * 0.16f)
                        cubicTo(kx + ks * 0.28f, ky - ks * 0.14f, kx + ks * 0.14f, ky - ks * 0.34f, kx - ks * 0.04f, ky - ks * 0.38f)
                        lineTo(kx - ks * 0.12f, ky - ks * 0.44f)
                        lineTo(kx - ks * 0.14f, ky - ks * 0.28f)
                        lineTo(kx - ks * 0.32f, ky - ks * 0.10f)
                        lineTo(kx - ks * 0.24f, ky + ks * 0.02f)
                        lineTo(kx - ks * 0.06f, ky - ks * 0.04f)
                        lineTo(kx - ks * 0.20f, ky + ks * 0.18f)
                        close()
                    }
                    drawPath(knight, Brush.linearGradient(listOf(Color(0xFFFFFFFF), Color(0xFFF6EFE0), Color(0xFFD8C6A0))))
                    drawPath(knight, Color(0xFF1E293B), style = Stroke(2.2f))
                    drawCircle(Color(0xFF1E293B), radius = ks * 0.04f, center = Offset(kx - ks * 0.14f, ky - ks * 0.18f))
                    drawRoundRect(VaultPalette.Gold, Offset(kx - ks * 0.32f, ky + ks * 0.34f), Size(ks * 0.64f, ks * 0.09f), CornerRadius(4f, 4f))
                } else {
                    draw3DBoardPawn(Offset(left + cell * 1.5f, top + cell * 1.5f), cell * 0.36f, Color(0xFF1E293B), highlighted = false)
                    draw3DBoardPawn(Offset(left + cell * 2.5f, top + cell * 2.5f), cell * 0.36f, Color(0xFFF8FAFC))
                }
            }
            GameId.BLOCK_CLEAR, GameId.TANGRAM_FIT -> {
                val cell = minOf(w, h) * 0.20f
                val ox = w * 0.5f - cell * 1.5f
                val oy = h * 0.5f - cell * 1.5f
                val blocks = listOf(
                    Triple(0, 0, Color(0xFF38BDF8)), Triple(1, 0, Color(0xFF38BDF8)), Triple(2, 0, Color(0xFF38BDF8)),
                    Triple(1, 1, Color(0xFFF59E0B)), Triple(1, 2, Color(0xFFF59E0B)), Triple(2, 2, Color(0xFFEC4899))
                )
                blocks.forEach { (cx, cy, col) ->
                    val bx = ox + cx * cell + 2f
                    val by = oy + cy * cell + 2f
                    val bs = cell - 4f
                    drawRoundRect(Color.Black.copy(alpha = 0.35f), Offset(bx, by + 3f), Size(bs, bs), CornerRadius(6f, 6f))
                    drawRoundRect(col, Offset(bx, by), Size(bs, bs), CornerRadius(6f, 6f))
                    drawRoundRect(Color.White.copy(alpha = 0.42f), Offset(bx + 2f, by + 2f), Size(bs - 4f, bs * 0.32f), CornerRadius(4f, 4f))
                }
            }
            GameId.GEM_CRUSH -> {
                val step = minOf(w, h) * 0.27f
                val ox = w * 0.5f - step
                val oy = h * 0.5f - step * 0.52f
                for (r in 0 until 2) for (c in 0 until 3) {
                    drawSculptedCandy(
                        type = (r * 3 + c) % 6,
                        special = if (r == 0 && c == 1) 1 else 0,
                        center = Offset(ox + c * step, oy + r * step),
                        cellSize = step * 1.04f
                    )
                }
            }
            GameId.LIQUID_SORT -> {
                val tubeW = minOf(w, h) * 0.17f
                val tubeH = minOf(w, h) * 0.66f
                val palettes = listOf(
                    listOf(Color(0xFF38BDF8), Color(0xFFEC4899)),
                    listOf(Color(0xFFF59E0B), Color(0xFF22C55E)),
                    listOf(Color(0xFFA855F7), Color(0xFF38BDF8))
                )
                for (i in 0 until 3) {
                    val x = w * 0.5f + (i - 1) * tubeW * 1.65f - tubeW / 2f
                    val y = (h - tubeH) / 2f
                    drawRoundRect(Color.Black.copy(alpha = 0.25f), Offset(x, y), Size(tubeW, tubeH), CornerRadius(10f, 10f))
                    drawRoundRect(palettes[i][0], Offset(x + 2.5f, y + tubeH * 0.55f), Size(tubeW - 5f, tubeH * 0.42f), CornerRadius(7f, 7f))
                    drawRoundRect(palettes[i][1], Offset(x + 2.5f, y + tubeH * 0.28f), Size(tubeW - 5f, tubeH * 0.29f), CornerRadius(3f, 3f))
                    drawLine(Color.White.copy(alpha = 0.5f), Offset(x + 4.5f, y + 6f), Offset(x + 4.5f, y + tubeH - 8f), 2.2f, cap = StrokeCap.Round)
                    drawRoundRect(Color.White.copy(alpha = 0.85f), Offset(x, y), Size(tubeW, tubeH), CornerRadius(10f, 10f), style = Stroke(2.6f))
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
            GameId.POOL_8_BALL -> {
                val cx = w / 2f; val cy = h / 2f; val r = minOf(w, h) * 0.125f
                // Emerald felt baize inset + maple cue stick + 3D shaded 8-ball rack
                drawRoundRect(Color(0xFF065F46), Offset(w * 0.14f, h * 0.10f), Size(w * 0.72f, h * 0.80f), CornerRadius(12f, 12f))
                drawRoundRect(Color(0xFF92400E), Offset(w * 0.14f, h * 0.10f), Size(w * 0.72f, h * 0.80f), CornerRadius(12f, 12f), style = Stroke(4f))
                // Maple cue stick entering from bottom-left
                drawLine(Color(0xFFFDE68A), Offset(cx - r * 3.8f, cy + r * 2.8f), Offset(cx - r * 1.1f, cy + r * 0.7f), 5.5f, cap = StrokeCap.Round)
                drawLine(Color(0xFF38BDF8), Offset(cx - r * 1.2f, cy + r * 0.78f), Offset(cx - r * 1.0f, cy + r * 0.62f), 5.5f, cap = StrokeCap.Round)
                val rack = listOf(
                    Offset(cx + r * 0.3f, cy - r * 1.9f) to VaultPalette.Gold,
                    Offset(cx - r * 0.7f, cy - r * 0.3f) to VaultPalette.Sky,
                    Offset(cx + r * 1.3f, cy - r * 0.3f) to VaultPalette.Coral,
                    Offset(cx - r * 1.6f, cy + r * 1.3f) to VaultPalette.Violet,
                    Offset(cx + r * 0.3f, cy + r * 1.3f) to Color(0xFF0F172A),
                    Offset(cx + r * 2.2f, cy + r * 1.3f) to VaultPalette.Emerald
                )
                rack.forEach { (pt, col) ->
                    drawCircle(Color.Black.copy(alpha = 0.35f), r, Offset(pt.x, pt.y + 2.5f))
                    drawCircle(col, radius = r, center = pt)
                    drawCircle(Color.White.copy(alpha = 0.45f), radius = r * 0.28f, center = Offset(pt.x - r * 0.3f, pt.y - r * 0.3f))
                    if (col == Color(0xFF0F172A)) drawCircle(Color.White, radius = r * 0.36f, center = pt)
                }
            }
            GameId.LUDO_RACE -> {
                val side = minOf(w, h) * 0.74f
                val l = (w - side) / 2f; val t = (h - side) / 2f
                val q = side * 0.42f
                drawRoundRect(Color.White, Offset(l, t), Size(side, side), CornerRadius(10f, 10f))
                drawRoundRect(Color(0xFF16A34A), Offset(l + 2f, t + 2f), Size(q, q), CornerRadius(6f, 6f))
                drawRoundRect(Color(0xFFEAB308), Offset(l + side - q - 2f, t + 2f), Size(q, q), CornerRadius(6f, 6f))
                drawRoundRect(Color(0xFFDC2626), Offset(l + 2f, t + side - q - 2f), Size(q, q), CornerRadius(6f, 6f))
                drawRoundRect(Color(0xFF2563EB), Offset(l + side - q - 2f, t + side - q - 2f), Size(q, q), CornerRadius(6f, 6f))
                draw3DBoardPawn(Offset(l + q * 0.5f, t + side - q * 0.5f), side * 0.11f, Color(0xFFEF4444), highlighted = true)
                draw3DBoardPawn(Offset(l + side - q * 0.5f, t + q * 0.5f), side * 0.11f, Color(0xFFFACC15))
                // Center home diamond
                drawRoundRect(Color(0xFF0F172A), Offset(w / 2f - side * 0.11f, h / 2f - side * 0.11f), Size(side * 0.22f, side * 0.22f), CornerRadius(4f, 4f))
                drawCircle(VaultPalette.Gold, side * 0.06f, Offset(w / 2f, h / 2f))
            }
            GameId.SNAKES_LADDERS -> {
                val side = minOf(w, h) * 0.72f
                val l = (w - side) / 2f; val t = (h - side) / 2f
                val cell = side / 3f
                val cols = listOf(Color(0xFFEF4444), Color(0xFFFACC15), Color(0xFF22C55E), Color(0xFF3B82F6))
                for (r in 0..2) for (c in 0..2) {
                    drawRect(cols[(r * 3 + c) % 4].copy(alpha = 0.82f), Offset(l + c * cell, t + r * cell), Size(cell, cell))
                }
                // Diagonal wooden ladder
                drawLine(Color(0xFF78350F), Offset(l + cell * 0.5f, t + side - 6f), Offset(l + cell * 1.4f, t + 6f), 4.5f, cap = StrokeCap.Round)
                drawLine(Color(0xFF78350F), Offset(l + cell * 1.0f, t + side - 6f), Offset(l + cell * 1.9f, t + 6f), 4.5f, cap = StrokeCap.Round)
                for (rung in 1..3) {
                    val f = rung / 4f
                    val y = t + side - 6f - (side - 12f) * f
                    val x = l + cell * (0.5f + 0.9f * f)
                    drawLine(Color(0xFF92400E), Offset(x, y), Offset(x + cell * 0.5f, y), 3f)
                }
                // Playful curved snake
                val snake = Path().apply {
                    moveTo(l + side - 8f, t + 10f)
                    cubicTo(l + side * 0.45f, t + side * 0.35f, l + side * 0.95f, t + side * 0.65f, l + side * 0.60f, t + side - 8f)
                }
                drawPath(snake, Color(0xFF10B981), style = Stroke(7f, cap = StrokeCap.Round))
                drawCircle(Color(0xFF10B981), 6.5f, Offset(l + side - 8f, t + 10f))
            }
            GameId.TILE_2048 -> {
                val side = minOf(w, h) * 0.72f
                val l = (w - side) / 2f; val t = (h - side) / 2f
                val c = side / 2f
                drawRoundRect(Color(0xFF1E293B), Offset(l - 4f, t - 4f), Size(side + 8f, side + 8f), CornerRadius(12f, 12f))
                val tileCols = listOf(Color(0xFFEEE4DA), Color(0xFFF2B179), Color(0xFFF67C5F), Color(0xFFEDC22E))
                for (r in 0..1) for (col in 0..1) {
                    val idx = r * 2 + col
                    val tx = l + col * c + 3f; val ty = t + r * c + 3f; val ts = c - 6f
                    drawRoundRect(tileCols[idx], Offset(tx, ty), Size(ts, ts), CornerRadius(8f, 8f))
                    drawRoundRect(Color.White.copy(alpha = 0.35f), Offset(tx + 2f, ty + 2f), Size(ts - 4f, ts * 0.26f), CornerRadius(5f, 5f))
                }
            }
            GameId.KLONDIKE_SOLITAIRE, GameId.SPIDER_SOLITAIRE, GameId.FREECELL_SOLITAIRE, GameId.TRIPEAKS_SOLITAIRE -> {
                val cw = minOf(w, h) * 0.36f; val ch = cw * 1.40f
                val cx = w / 2f; val cy = h / 2f
                // Left card: Studio Burgundy & Brushed Gold Ornate Back
                val lx = cx - cw * 0.92f; val ly = cy - ch * 0.46f
                drawRoundRect(Color.Black.copy(alpha = 0.36f), Offset(lx + 2.5f, ly + 4f), Size(cw, ch), CornerRadius(8f, 8f))
                drawRoundRect(Color(0xFF4A1222), Offset(lx, ly), Size(cw, ch), CornerRadius(8f, 8f))
                drawRoundRect(VaultPalette.Gold.copy(alpha = 0.85f), Offset(lx, ly), Size(cw, ch), CornerRadius(8f, 8f), style = Stroke(1.8f))
                drawRoundRect(VaultPalette.Gold.copy(alpha = 0.45f), Offset(lx + 4f, ly + 4f), Size(cw - 8f, ch - 8f), CornerRadius(5f, 5f), style = Stroke(1.2f))
                // Center card: Ivory Linen Ace of Spades
                val mx = cx - cw * 0.46f; val my = cy - ch * 0.54f
                drawRoundRect(Color.Black.copy(alpha = 0.38f), Offset(mx + 2.5f, my + 4.5f), Size(cw, ch), CornerRadius(8f, 8f))
                drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFF6EFE1))), Offset(mx, my), Size(cw, ch), CornerRadius(8f, 8f))
                drawRoundRect(Color(0xFFD5CCBC), Offset(mx, my), Size(cw, ch), CornerRadius(8f, 8f), style = Stroke(1.4f))
                val spx = mx + cw * 0.5f; val spy = my + ch * 0.50f; val sr = cw * 0.24f
                val spade = Path().apply {
                    moveTo(spx, spy - sr * 1.2f)
                    cubicTo(spx + sr * 1.3f, spy - sr * 0.1f, spx + sr * 1.1f, spy + sr * 0.85f, spx, spy + sr * 0.45f)
                    cubicTo(spx - sr * 1.1f, spy + sr * 0.85f, spx - sr * 1.3f, spy - sr * 0.1f, spx, spy - sr * 1.2f)
                    close()
                }
                drawPath(spade, Color(0xFF0F172A))
                drawRoundRect(Color(0xFF0F172A), Offset(spx - sr * 0.18f, spy + sr * 0.30f), Size(sr * 0.36f, sr * 0.72f), CornerRadius(2f, 2f))
                drawCircle(Color(0xFF0F172A), radius = cw * 0.08f, center = Offset(mx + cw * 0.22f, my + ch * 0.18f))
                // Right card: Ivory Linen Crimson Diamond
                val rx = cx + cw * 0.04f; val ry = cy - ch * 0.44f
                drawRoundRect(Color.Black.copy(alpha = 0.38f), Offset(rx + 2.5f, ry + 4.5f), Size(cw, ch), CornerRadius(8f, 8f))
                drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFF6EFE1))), Offset(rx, ry), Size(cw, ch), CornerRadius(8f, 8f))
                drawRoundRect(VaultPalette.Gold.copy(alpha = 0.72f), Offset(rx, ry), Size(cw, ch), CornerRadius(8f, 8f), style = Stroke(1.6f))
                val dx = rx + cw * 0.5f; val dy = ry + ch * 0.50f; val dr = cw * 0.27f
                val diamond = Path().apply {
                    moveTo(dx, dy - dr * 1.25f)
                    lineTo(dx + dr * 0.92f, dy)
                    lineTo(dx, dy + dr * 1.25f)
                    lineTo(dx - dr * 0.92f, dy)
                    close()
                }
                drawPath(diamond, Color(0xFFDC2626))
                drawCircle(Color(0xFFDC2626), radius = cw * 0.08f, center = Offset(rx + cw * 0.22f, ry + ch * 0.18f))
            }
            GameId.AIR_HOCKEY_2P -> {
                val rw = w * 0.72f; val rh = h * 0.74f
                val l = (w - rw) / 2f; val t = (h - rh) / 2f
                drawRoundRect(Color(0xFF0C223A), Offset(l, t), Size(rw, rh), CornerRadius(14f, 14f))
                drawRoundRect(Color(0xFF38BDF8), Offset(l, t), Size(rw, rh), CornerRadius(14f, 14f), style = Stroke(3.2f))
                drawLine(Color(0xFF38BDF8).copy(alpha = 0.5f), Offset(w / 2f, t), Offset(w / 2f, t + rh), 2f)
                drawCircle(Color(0xFF38BDF8).copy(alpha = 0.5f), rh * 0.22f, Offset(w / 2f, h / 2f), style = Stroke(2f))
                draw3DBoardPawn(Offset(l + rw * 0.26f, h / 2f), rh * 0.18f, Color(0xFF38BDF8), highlighted = true)
                draw3DBoardPawn(Offset(l + rw * 0.74f, h / 2f), rh * 0.18f, Color(0xFFEF4444), highlighted = true)
                drawCircle(Color.White, rh * 0.09f, Offset(w / 2f, h / 2f))
            }
            GameId.PRO_DARTS -> {
                val cx = w / 2f; val cy = h / 2f; val r = minOf(w, h) * 0.36f
                drawCircle(Color(0xFF111827), radius = r, center = Offset(cx, cy))
                drawCircle(VaultPalette.Coral, radius = r * 0.85f, center = Offset(cx, cy), style = Stroke(5f))
                drawCircle(Color(0xFFFEF3C7), radius = r * 0.62f, center = Offset(cx, cy), style = Stroke(6f))
                drawCircle(VaultPalette.Emerald, radius = r * 0.40f, center = Offset(cx, cy), style = Stroke(5f))
                drawCircle(VaultPalette.Coral, radius = r * 0.18f, center = Offset(cx, cy))
            }
            GameId.BASKETBALL_SWIPE -> {
                val cx = w / 2f; val cy = h / 2f; val r = minOf(w, h) * 0.32f
                drawCircle(Color(0xFFEA580C), radius = r, center = Offset(cx, cy))
                drawLine(Color(0xFF431407), Offset(cx - r, cy), Offset(cx + r, cy), strokeWidth = 3f)
                drawLine(Color(0xFF431407), Offset(cx, cy - r), Offset(cx, cy + r), strokeWidth = 3f)
                drawCircle(Color(0xFF431407), radius = r, center = Offset(cx, cy), style = Stroke(3f))
            }
            GameId.FRUIT_SLICE -> {
                val cx = w / 2f; val cy = h / 2f; val r = minOf(w, h) * 0.28f
                drawCircle(Color(0xFF16A34A), radius = r * 1.08f, center = Offset(cx - r * 0.2f, cy + r * 0.1f))
                drawCircle(Color(0xFFEF4444), radius = r * 0.85f, center = Offset(cx - r * 0.2f, cy + r * 0.1f))
                drawLine(Color.White, Offset(cx - r * 1.4f, cy + r * 1.1f), Offset(cx + r * 1.4f, cy - r * 1.1f), strokeWidth = 5f, cap = StrokeCap.Round)
            }
            GameId.TANK_BATTLE_2P -> {
                val cx = w / 2f; val cy = h / 2f; val r = minOf(w, h) * 0.26f
                drawRoundRect(VaultPalette.Sky, Offset(cx - r * 1.7f, cy - r * 0.65f), Size(r * 1.1f, r * 1.3f), CornerRadius(7f, 7f))
                drawLine(Color.White, Offset(cx - r * 1.15f, cy), Offset(cx - r * 0.2f, cy), strokeWidth = 5f, cap = StrokeCap.Round)
                drawRoundRect(VaultPalette.Coral, Offset(cx + r * 0.6f, cy - r * 0.65f), Size(r * 1.1f, r * 1.3f), CornerRadius(7f, 7f))
                drawLine(Color.White, Offset(cx + r * 1.15f, cy), Offset(cx + r * 0.2f, cy), strokeWidth = 5f, cap = StrokeCap.Round)
                drawCircle(VaultPalette.Gold, radius = r * 0.24f, center = Offset(cx, cy))
            }
            GameId.SUMO_RING_2P -> {
                val cx = w / 2f; val cy = h / 2f; val r = minOf(w, h) * 0.36f
                drawCircle(VaultPalette.Gold.copy(alpha = 0.25f), radius = r, center = Offset(cx, cy))
                drawCircle(VaultPalette.Gold, radius = r, center = Offset(cx, cy), style = Stroke(4f))
                drawCircle(VaultPalette.Sky, radius = r * 0.34f, center = Offset(cx - r * 0.38f, cy))
                drawCircle(VaultPalette.Coral, radius = r * 0.34f, center = Offset(cx + r * 0.38f, cy))
            }
            GameId.PENALTY_KICK -> {
                val cx = w / 2f; val cy = h / 2f; val r = minOf(w, h) * 0.32f
                drawRect(Color.White.copy(alpha = 0.85f), Offset(cx - r * 1.15f, cy - r * 0.85f), Size(r * 2.3f, r * 1.05f), style = Stroke(4f))
                drawCircle(Color.White, radius = r * 0.38f, center = Offset(cx, cy + r * 0.55f))
                drawCircle(Color(0xFF0F172A), radius = r * 0.16f, center = Offset(cx, cy + r * 0.55f))
            }
            GameId.CARROM_FLICK -> {
                val side = minOf(w, h) * 0.68f; val l = (w - side) / 2f; val t = (h - side) / 2f
                drawRoundRect(Color(0xFFFDE68A), Offset(l, t), Size(side, side), CornerRadius(10f, 10f))
                drawRoundRect(Color(0xFF92400E), Offset(l, t), Size(side, side), CornerRadius(10f, 10f), style = Stroke(5f))
                drawCircle(Color(0xFFEC4899), radius = side * 0.13f, center = Offset(w / 2f, h / 2f))
                drawCircle(Color(0xFF0F172A), radius = side * 0.09f, center = Offset(l + 8f, t + 8f))
                drawCircle(Color(0xFF0F172A), radius = side * 0.09f, center = Offset(l + side - 8f, t + 8f))
                drawCircle(Color(0xFF0F172A), radius = side * 0.09f, center = Offset(l + 8f, t + side - 8f))
                drawCircle(Color(0xFF0F172A), radius = side * 0.09f, center = Offset(l + side - 8f, t + side - 8f))
            }
            GameId.FLAPPY_GLIDE -> {
                val cx = w / 2f; val cy = h / 2f; val r = minOf(w, h) * 0.30f
                drawRoundRect(VaultPalette.Emerald, Offset(cx + r * 0.55f, h * 0.08f), Size(r * 0.65f, h * 0.34f), CornerRadius(6f, 6f))
                drawRoundRect(VaultPalette.Emerald, Offset(cx + r * 0.55f, h * 0.60f), Size(r * 0.65f, h * 0.32f), CornerRadius(6f, 6f))
                drawCircle(VaultPalette.Gold, radius = r * 0.52f, center = Offset(cx - r * 0.45f, cy))
                drawCircle(Color.White, radius = r * 0.16f, center = Offset(cx - r * 0.25f, cy - r * 0.14f))
            }
            GameId.LINK_2248 -> {
                val cx = w / 2f; val cy = h / 2f; val r = minOf(w, h) * 0.18f
                val p1 = Offset(cx - r * 1.4f, cy - r * 0.7f)
                val p2 = Offset(cx, cy + r * 0.7f)
                val p3 = Offset(cx + r * 1.4f, cy - r * 0.7f)
                drawLine(Color.White.copy(alpha = 0.85f), p1, p2, strokeWidth = 5f, cap = StrokeCap.Round)
                drawLine(Color.White.copy(alpha = 0.85f), p2, p3, strokeWidth = 5f, cap = StrokeCap.Round)
                drawCircle(VaultPalette.Sky, radius = r * 0.72f, center = p1)
                drawCircle(VaultPalette.Violet, radius = r * 0.72f, center = p2)
                drawCircle(VaultPalette.Pink, radius = r * 0.72f, center = p3)
            }
            GameId.MINI_GOLF_9 -> {
                val cx = w / 2f; val cy = h / 2f; val r = minOf(w, h) * 0.34f
                drawCircle(Color(0xFF0F172A), radius = r * 0.25f, center = Offset(cx + r * 0.35f, cy + r * 0.35f))
                drawLine(Color.White, Offset(cx + r * 0.35f, cy + r * 0.35f), Offset(cx + r * 0.35f, cy - r * 0.85f), strokeWidth = 3.5f)
                val flag = Path().apply {
                    moveTo(cx + r * 0.35f, cy - r * 0.85f)
                    lineTo(cx + r * 1.15f, cy - r * 0.55f)
                    lineTo(cx + r * 0.35f, cy - r * 0.25f)
                    close()
                }
                drawPath(flag, VaultPalette.Coral)
                drawCircle(Color.White, radius = r * 0.22f, center = Offset(cx - r * 0.55f, cy + r * 0.35f))
            }
            GameId.BUBBLE_WRAP_ZEN -> {
                val step = minOf(w, h) * 0.26f
                for (rIdx in -1..1) for (cIdx in -1..1) {
                    val bx = w / 2f + cIdx * step; val by = h / 2f + rIdx * step
                    drawCircle(accent.copy(alpha = 0.82f), radius = step * 0.40f, center = Offset(bx, by))
                    drawCircle(Color.White.copy(alpha = 0.75f), radius = step * 0.14f, center = Offset(bx - step * 0.12f, by - step * 0.12f))
                }
            }
            GameId.BAMBOO_CHIMES_ZEN -> {
                val cx = w / 2f; val cy = h / 2f; val barW = minOf(w, h) * 0.11f
                drawLine(VaultPalette.Gold, Offset(cx - barW * 3.5f, cy - minOf(w, h) * 0.32f), Offset(cx + barW * 3.5f, cy - minOf(w, h) * 0.32f), strokeWidth = 5f, cap = StrokeCap.Round)
                val heights = listOf(0.54f, 0.46f, 0.38f, 0.48f, 0.34f)
                heights.forEachIndexed { idx, hf ->
                    val bx = cx + (idx - 2) * barW * 1.45f - barW / 2f
                    val topY = cy - minOf(w, h) * 0.26f
                    drawRoundRect(accent.copy(alpha = 0.85f), Offset(bx, topY), Size(barW, minOf(w, h) * hf), CornerRadius(6f, 6f))
                }
            }
            GameId.NEWTON_CRADLE_ZEN -> {
                val cx = w / 2f; val cy = h / 2f; val r = minOf(w, h) * 0.10f
                val topY = cy - r * 2.8f
                drawLine(Color.White.copy(alpha = 0.7f), Offset(cx - r * 4.2f, topY), Offset(cx + r * 4.2f, topY), strokeWidth = 4f)
                for (i in -2..2) {
                    val bx = cx + i * r * 2.05f + if (i == 2) r * 1.2f else 0f
                    val by = cy + r * 1.5f - if (i == 2) r * 0.9f else 0f
                    drawLine(Color.White.copy(alpha = 0.55f), Offset(cx + i * r * 2.05f, topY), Offset(bx, by), strokeWidth = 2f)
                    drawCircle(Color(0xFFCBD5E1), radius = r, center = Offset(bx, by))
                }
            }
            GameId.ZEN_SAND_GARDEN -> {
                val cx = w / 2f; val cy = h / 2f; val r = minOf(w, h) * 0.36f
                for (k in -2..2) {
                    val y = cy + k * r * 0.35f
                    drawLine(Color(0xFFFDE68A).copy(alpha = 0.55f), Offset(cx - r * 1.3f, y), Offset(cx + r * 1.3f, y), strokeWidth = 3f, cap = StrokeCap.Round)
                }
                drawCircle(Color(0xFF64748B), radius = r * 0.42f, center = Offset(cx - r * 0.2f, cy))
                drawCircle(Color(0xFF94A3B8), radius = r * 0.24f, center = Offset(cx + r * 0.45f, cy + r * 0.25f))
            }
            GameId.FIDGET_SWITCHES_ZEN -> {
                val cx = w / 2f; val cy = h / 2f; val r = minOf(w, h) * 0.28f
                drawRoundRect(accent.copy(alpha = 0.85f), Offset(cx - r * 1.15f, cy - r * 0.95f), Size(r * 2.3f, r * 0.82f), CornerRadius(20f, 20f))
                drawCircle(Color.White, radius = r * 0.30f, center = Offset(cx + r * 0.65f, cy - r * 0.54f))
                drawRoundRect(Color.White.copy(alpha = 0.25f), Offset(cx - r * 1.15f, cy + r * 0.15f), Size(r * 2.3f, r * 0.82f), CornerRadius(20f, 20f))
                drawCircle(VaultPalette.Gold, radius = r * 0.30f, center = Offset(cx - r * 0.65f, cy + r * 0.56f))
            }
            GameId.WOODEN_DOMINOES_ZEN -> {
                val cx = w / 2f; val cy = h / 2f; val r = minOf(w, h) * 0.24f
                val cols = listOf(VaultPalette.Gold, VaultPalette.Coral, VaultPalette.Sky, VaultPalette.Emerald)
                cols.forEachIndexed { idx, col ->
                    val bx = cx + (idx - 1.5f) * r * 0.85f
                    drawRoundRect(col, Offset(bx - r * 0.22f, cy - r * 0.9f + idx * 3f), Size(r * 0.44f, r * 1.75f), CornerRadius(5f, 5f))
                }
            }
            GameId.GLOW_MANDALA_ZEN -> {
                val cx = w / 2f; val cy = h / 2f; val r = minOf(w, h) * 0.34f
                for (k in 0 until 8) {
                    val a = k * (kotlin.math.PI / 4.0)
                    val px = cx + kotlin.math.cos(a).toFloat() * r * 0.68f
                    val py = cy + kotlin.math.sin(a).toFloat() * r * 0.68f
                    drawLine(accent.copy(alpha = 0.85f), Offset(cx, cy), Offset(px, py), strokeWidth = 4f, cap = StrokeCap.Round)
                    drawCircle(if (k % 2 == 0) VaultPalette.Pink else VaultPalette.Sky, radius = r * 0.22f, center = Offset(px, py))
                }
                drawCircle(Color.White, radius = r * 0.20f, center = Offset(cx, cy))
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
                    GameCategory.PARTY_PHYSICS -> {
                        // Air Hockey neon rink with twin striker mallets
                        drawRoundRect(
                            color = accent.copy(alpha = 0.25f),
                            topLeft = Offset(cx - r * 1.45f, cy - r * 0.92f),
                            size = Size(r * 2.9f, r * 1.84f),
                            cornerRadius = CornerRadius(14f, 14f)
                        )
                        drawRoundRect(
                            color = accent.copy(alpha = 0.85f),
                            topLeft = Offset(cx - r * 1.45f, cy - r * 0.92f),
                            size = Size(r * 2.9f, r * 1.84f),
                            cornerRadius = CornerRadius(14f, 14f),
                            style = Stroke(width = 3.5f)
                        )
                        drawLine(Color.White.copy(alpha = 0.4f), Offset(cx, cy - r * 0.88f), Offset(cx, cy + r * 0.88f), strokeWidth = 2.5f)
                        drawCircle(VaultPalette.Sky, radius = r * 0.34f, center = Offset(cx - r * 0.72f, cy))
                        drawCircle(VaultPalette.Coral, radius = r * 0.34f, center = Offset(cx + r * 0.72f, cy))
                        drawCircle(Color.White, radius = r * 0.20f, center = Offset(cx, cy))
                    }
                    GameCategory.ANTISTRESS_ZEN -> {
                        // Calm expanding concentric zen ripples & glowing pearl
                        drawCircle(accent.copy(alpha = 0.28f), radius = r * 1.25f, center = Offset(cx, cy), style = Stroke(width = 3f))
                        drawCircle(accent.copy(alpha = 0.52f), radius = r * 0.88f, center = Offset(cx, cy), style = Stroke(width = 3.5f))
                        drawCircle(accent.copy(alpha = 0.88f), radius = r * 0.48f, center = Offset(cx, cy))
                        drawCircle(Color.White.copy(alpha = 0.85f), radius = r * 0.16f, center = Offset(cx - r * 0.14f, cy - r * 0.14f))
                    }
                    GameCategory.ACTION_ARCADE -> {
                        drawCircle(accent.copy(alpha = 0.85f), radius = r * 0.9f, center = Offset(cx, cy))
                        drawCircle(Color.White, radius = r * 0.35f, center = Offset(cx, cy))
                    }
                    GameCategory.BRAIN_MEMORY -> {
                        drawCircle(accent.copy(alpha = 0.32f), radius = r * 1.15f, center = Offset(cx, cy), style = Stroke(3.5f))
                        drawCircle(VaultPalette.Gold, radius = r * 0.55f, center = Offset(cx, cy))
                    }
                }
            }
        }
    }
}

/**
 * Universal 500-game bespoke vector card poster renderer (#1–#500).
 * Delegates #1–#70 to GameCardArtwork and renders crisp custom vector icons for all 30 Wave 3–10 kinds!
 */
@Composable
fun VaultGameCardArtwork(game: VaultGame, modifier: Modifier = Modifier) {
    if (game.legacyGameId != null) {
        GameCardArtwork(game = game.legacyGameId, modifier = modifier)
        return
    }
    val accent = Color(game.accentHex)
    val base = MaterialTheme.colorScheme.surface
    Canvas(modifier = modifier) {
        val w = size.width; val h = size.height
        val cx = w / 2f; val cy = h / 2f; val r = minOf(w, h) * 0.32f
        drawRect(
            brush = Brush.linearGradient(
                colors = listOf(accent.copy(alpha = 0.32f), base.copy(alpha = 0.95f), accent.copy(alpha = 0.14f)),
                start = Offset(0f, 0f),
                end = Offset(w, h)
            )
        )
        when (game.artworkKind) {
            GameArtworkKind.BRICK_PADDLE -> {
                val bw = r * 0.65f; val bh = r * 0.32f
                for (row in 0..1) for (col in -1..1) {
                    drawRoundRect(if ((row + col) % 2 == 0) accent else VaultPalette.Gold, Offset(cx + col * (bw + 4f) - bw / 2f, cy - r * 0.95f + row * (bh + 4f)), Size(bw, bh), CornerRadius(5f, 5f))
                }
                drawRoundRect(Color.White, Offset(cx - r * 0.85f, cy + r * 0.65f), Size(r * 1.7f, r * 0.28f), CornerRadius(6f, 6f))
                drawCircle(VaultPalette.Gold, radius = r * 0.18f, center = Offset(cx + r * 0.15f, cy + r * 0.25f))
            }
            GameArtworkKind.SPACE_SHIP -> {
                val p = Path().apply {
                    moveTo(cx, cy - r * 0.95f); lineTo(cx - r * 0.78f, cy + r * 0.72f); lineTo(cx, cy + r * 0.35f); lineTo(cx + r * 0.78f, cy + r * 0.72f); close()
                }
                drawPath(p, accent)
                drawPath(p, Color.White, style = Stroke(2.5f))
                drawLine(VaultPalette.Gold, Offset(cx, cy - r * 1.25f), Offset(cx, cy - r * 0.98f), strokeWidth = 4f, cap = StrokeCap.Round)
            }
            GameArtworkKind.LANE_RUNNER -> {
                drawLine(Color.White.copy(alpha = 0.4f), Offset(cx - r * 0.95f, cy - r), Offset(cx - r * 1.35f, cy + r), strokeWidth = 3f)
                drawLine(Color.White.copy(alpha = 0.4f), Offset(cx + r * 0.95f, cy - r), Offset(cx + r * 1.35f, cy + r), strokeWidth = 3f)
                drawRoundRect(accent, Offset(cx - r * 0.38f, cy - r * 0.2f), Size(r * 0.76f, r * 1.05f), CornerRadius(10f, 10f))
                drawCircle(VaultPalette.Gold, radius = r * 0.22f, center = Offset(cx, cy - r * 0.68f))
            }
            GameArtworkKind.BUBBLE_CANNON -> {
                val cols = listOf(accent, VaultPalette.Gold, VaultPalette.Sky, VaultPalette.Pink)
                for (i in -1..1) drawCircle(cols[(i + 2) % cols.size], radius = r * 0.34f, center = Offset(cx + i * r * 0.7f, cy - r * 0.48f))
                drawCircle(accent, radius = r * 0.38f, center = Offset(cx, cy + r * 0.58f))
                drawLine(Color.White.copy(alpha = 0.7f), Offset(cx, cy + r * 0.18f), Offset(cx + r * 0.3f, cy - r * 0.18f), strokeWidth = 3f, cap = StrokeCap.Round)
            }
            GameArtworkKind.BALLZ_BOUNCE -> {
                drawRoundRect(accent, Offset(cx - r * 1.1f, cy - r * 0.85f), Size(r * 0.8f, r * 0.65f), CornerRadius(7f, 7f))
                drawRoundRect(VaultPalette.Gold, Offset(cx + r * 0.3f, cy - r * 0.85f), Size(r * 0.8f, r * 0.65f), CornerRadius(7f, 7f))
                drawCircle(Color.White, radius = r * 0.22f, center = Offset(cx - r * 0.25f, cy + r * 0.4f))
                drawCircle(Color.White, radius = r * 0.22f, center = Offset(cx + r * 0.22f, cy + r * 0.68f))
            }
            GameArtworkKind.MAZE_CHASE -> {
                drawArc(VaultPalette.Gold, startAngle = 35f, sweepAngle = 290f, useCenter = true, topLeft = Offset(cx - r * 0.8f, cy - r * 0.8f), size = Size(r * 1.6f, r * 1.6f))
                drawCircle(Color.White, radius = r * 0.16f, center = Offset(cx + r * 0.85f, cy))
                drawCircle(accent, radius = r * 0.16f, center = Offset(cx + r * 1.3f, cy))
            }
            GameArtworkKind.GOMOKU_STONES -> {
                drawLine(Color.White.copy(alpha = 0.35f), Offset(cx - r, cy), Offset(cx + r, cy), strokeWidth = 2.5f)
                drawLine(Color.White.copy(alpha = 0.35f), Offset(cx, cy - r), Offset(cx, cy + r), strokeWidth = 2.5f)
                drawCircle(Color(0xFF0F172A), radius = r * 0.36f, center = Offset(cx - r * 0.45f, cy - r * 0.35f))
                drawCircle(Color.White, radius = r * 0.36f, center = Offset(cx + r * 0.45f, cy + r * 0.35f))
                drawCircle(accent, radius = r * 0.32f, center = Offset(cx, cy))
            }
            GameArtworkKind.HEX_TERRITORY -> {
                val cell = r * 0.62f
                for (rr in 0..1) for (cc in 0..2) {
                    drawRoundRect(if ((rr + cc) % 2 == 0) accent else VaultPalette.Coral, Offset(cx + (cc - 1) * (cell + 4f) - cell / 2f, cy + (rr - 0.5f) * (cell + 4f) - cell / 2f), Size(cell, cell), CornerRadius(7f, 7f))
                }
            }
            GameArtworkKind.TOWER_DEFENSE -> {
                drawRoundRect(accent, Offset(cx - r * 0.55f, cy - r * 0.45f), Size(r * 1.1f, r * 1.25f), CornerRadius(8f, 8f))
                drawCircle(VaultPalette.Gold, radius = r * 0.35f, center = Offset(cx, cy - r * 0.55f))
                drawLine(Color.White, Offset(cx, cy - r * 0.55f), Offset(cx + r * 1.05f, cy - r * 0.95f), strokeWidth = 4f, cap = StrokeCap.Round)
            }
            GameArtworkKind.DICE_PAIR -> {
                // Glossy 3D ruby & ivory beveled dice with drop shadows and recessed pips
                val dSize = r * 0.96f
                // Left ivory 3D die
                val lx = cx - r * 1.06f; val ly = cy - r * 0.62f
                drawRoundRect(Color.Black.copy(alpha = 0.42f), Offset(lx + 4f, ly + 6f), Size(dSize, dSize), CornerRadius(11f, 11f))
                drawRoundRect(
                    brush = Brush.linearGradient(listOf(Color(0xFFFFFFFF), Color(0xFFE7E2D4)), Offset(lx, ly), Offset(lx + dSize, ly + dSize)),
                    topLeft = Offset(lx, ly), size = Size(dSize, dSize), cornerRadius = CornerRadius(11f, 11f)
                )
                drawRoundRect(Color.White.copy(alpha = 0.7f), Offset(lx + 1.5f, ly + 1.5f), Size(dSize - 3f, dSize - 3f), CornerRadius(10f, 10f), style = Stroke(1.6f))
                drawCircle(Color(0xFFDC2626), radius = r * 0.16f, center = Offset(lx + dSize * 0.5f, ly + dSize * 0.5f))
                // Right crimson-gold 3D die
                val rx = cx + r * 0.08f; val ry = cy - r * 0.34f
                drawRoundRect(Color.Black.copy(alpha = 0.45f), Offset(rx + 4f, ry + 6f), Size(dSize, dSize), CornerRadius(11f, 11f))
                drawRoundRect(
                    brush = Brush.linearGradient(listOf(Color(0xFFEF4444), Color(0xFF991B1B)), Offset(rx, ry), Offset(rx + dSize, ry + dSize)),
                    topLeft = Offset(rx, ry), size = Size(dSize, dSize), cornerRadius = CornerRadius(11f, 11f)
                )
                drawRoundRect(VaultPalette.Gold.copy(alpha = 0.6f), Offset(rx + 1.5f, ry + 1.5f), Size(dSize - 3f, dSize - 3f), CornerRadius(10f, 10f), style = Stroke(1.6f))
                listOf(0.28f to 0.28f, 0.72f to 0.28f, 0.50f to 0.50f, 0.28f to 0.72f, 0.72f to 0.72f).forEach { (px, py) ->
                    drawCircle(Color(0xFFFFFDF7), radius = r * 0.105f, center = Offset(rx + dSize * px, ry + dSize * py))
                }
            }
            GameArtworkKind.LASER_MIRROR -> {
                drawLine(accent, Offset(cx - r * 1.2f, cy + r * 0.4f), Offset(cx, cy + r * 0.4f), strokeWidth = 5f, cap = StrokeCap.Round)
                drawLine(accent, Offset(cx, cy + r * 0.4f), Offset(cx, cy - r * 0.9f), strokeWidth = 5f, cap = StrokeCap.Round)
                drawLine(Color.White, Offset(cx - r * 0.35f, cy + r * 0.75f), Offset(cx + r * 0.35f, cy + r * 0.05f), strokeWidth = 5f, cap = StrokeCap.Round)
                drawCircle(VaultPalette.Gold, radius = r * 0.28f, center = Offset(cx, cy - r * 0.85f))
            }
            GameArtworkKind.ICE_SLIDE -> {
                drawRoundRect(Color(0xFF38BDF8).copy(alpha = 0.28f), Offset(cx - r, cy - r * 0.8f), Size(r * 2f, r * 1.6f), CornerRadius(12f, 12f))
                drawLine(Color.White.copy(alpha = 0.7f), Offset(cx - r * 0.7f, cy), Offset(cx + r * 0.4f, cy), strokeWidth = 4f, cap = StrokeCap.Round)
                drawCircle(accent, radius = r * 0.38f, center = Offset(cx + r * 0.45f, cy))
            }
            GameArtworkKind.LOGIC_NUMBERS, GameArtworkKind.FLIP_LIGHTS -> {
                val cell = r * 0.62f
                for (rr in 0..1) for (cc in 0..1) {
                    val lit = (rr + cc) % 2 == 0
                    drawRoundRect(if (lit) accent else Color.White.copy(alpha = 0.25f), Offset(cx + (cc - 0.5f) * (cell + 6f) - cell / 2f, cy + (rr - 0.5f) * (cell + 6f) - cell / 2f), Size(cell, cell), CornerRadius(8f, 8f))
                }
            }
            GameArtworkKind.NODE_BRIDGES -> {
                drawLine(VaultPalette.Gold, Offset(cx - r * 0.85f, cy), Offset(cx + r * 0.85f, cy), strokeWidth = 6f, cap = StrokeCap.Round)
                drawCircle(accent, radius = r * 0.42f, center = Offset(cx - r * 0.85f, cy))
                drawCircle(VaultPalette.Emerald, radius = r * 0.42f, center = Offset(cx + r * 0.85f, cy))
            }
            GameArtworkKind.WORD_WHEEL, GameArtworkKind.ANAGRAM_TILES -> {
                for (i in -1..1) {
                    drawRoundRect(if (i == 0) Color(0xFFFDE68A) else accent, Offset(cx + i * r * 0.78f - r * 0.34f, cy - r * 0.38f), Size(r * 0.68f, r * 0.76f), CornerRadius(8f, 8f))
                }
            }
            GameArtworkKind.TRIVIA_GLOBE -> {
                drawCircle(accent.copy(alpha = 0.85f), radius = r * 0.88f, center = Offset(cx, cy))
                drawCircle(Color.White.copy(alpha = 0.8f), radius = r * 0.88f, center = Offset(cx, cy), style = Stroke(3f))
                drawLine(Color.White.copy(alpha = 0.7f), Offset(cx - r * 0.88f, cy), Offset(cx + r * 0.88f, cy), strokeWidth = 2.5f)
                drawCircle(VaultPalette.Gold, radius = r * 0.25f, center = Offset(cx, cy))
            }
            GameArtworkKind.BLACKJACK_CARDS, GameArtworkKind.SOLITAIRE_FAN -> {
                // Emerald felt backdrop glow + fanned ivory Ace of Spades + gold casino chip
                drawCircle(Color(0xFF065F46).copy(alpha = 0.65f), radius = r * 1.45f, center = Offset(cx, cy))
                // Back card (royal crimson/gold card back)
                val bx = cx - r * 0.92f; val by = cy - r * 0.74f; val cw = r * 0.94f; val ch = r * 1.38f
                drawRoundRect(Color.Black.copy(alpha = 0.45f), Offset(bx + 3f, by + 5f), Size(cw, ch), CornerRadius(10f, 10f))
                drawRoundRect(Color(0xFF991B1B), Offset(bx, by), Size(cw, ch), CornerRadius(10f, 10f))
                drawRoundRect(VaultPalette.Gold, Offset(bx + 4f, by + 4f), Size(cw - 8f, ch - 8f), CornerRadius(7f, 7f), style = Stroke(2f))
                // Front ivory Ace card with drop shadow & center spade emblem
                val fx = cx - r * 0.18f; val fy = cy - r * 0.62f
                drawRoundRect(Color.Black.copy(alpha = 0.48f), Offset(fx + 4f, fy + 6f), Size(cw, ch), CornerRadius(10f, 10f))
                drawRoundRect(
                    brush = Brush.linearGradient(listOf(Color(0xFFFFFDF7), Color(0xFFECE6D8)), Offset(fx, fy), Offset(fx + cw, fy + ch)),
                    topLeft = Offset(fx, fy), size = Size(cw, ch), cornerRadius = CornerRadius(10f, 10f)
                )
                drawRoundRect(Color(0xFFD6CEBE), Offset(fx, fy), Size(cw, ch), CornerRadius(10f, 10f), style = Stroke(1.6f))
                // Crisp vector Spade silhouette in center of front card
                val sx = fx + cw * 0.5f; val sy = fy + ch * 0.5f; val sr = cw * 0.28f
                val spade = Path().apply {
                    moveTo(sx, sy - sr * 1.15f)
                    cubicTo(sx + sr * 1.25f, sy - sr * 0.1f, sx + sr * 0.9f, sy + sr * 0.85f, sx, sy + sr * 0.35f)
                    cubicTo(sx - sr * 0.9f, sy + sr * 0.85f, sx - sr * 1.25f, sy - sr * 0.1f, sx, sy - sr * 1.15f)
                    close()
                }
                drawPath(spade, Color(0xFF0F172A))
                drawLine(Color(0xFF0F172A), Offset(sx, sy + sr * 0.25f), Offset(sx, sy + sr * 0.95f), strokeWidth = 3.5f, cap = StrokeCap.Round)
                // Gold striped casino chip in bottom-right corner
                val chipCenter = Offset(cx + r * 0.88f, cy + r * 0.46f)
                drawCircle(Color.Black.copy(alpha = 0.45f), radius = r * 0.42f, center = chipCenter + Offset(2f, 4f))
                drawCircle(VaultPalette.Gold, radius = r * 0.42f, center = chipCenter)
                drawCircle(Color(0xFF92400E), radius = r * 0.30f, center = chipCenter, style = Stroke(2.2f))
                drawCircle(Color(0xFFFFFDF7), radius = r * 0.14f, center = chipCenter)
            }
            GameArtworkKind.MAHJONG_STACK -> {
                drawRoundRect(Color(0xFFCBD5E1), Offset(cx - r * 0.75f, cy - r * 0.62f), Size(r * 1.2f, r * 1.35f), CornerRadius(10f, 10f))
                drawRoundRect(Color(0xFFFFFDF7), Offset(cx - r * 0.55f, cy - r * 0.78f), Size(r * 1.2f, r * 1.35f), CornerRadius(10f, 10f))
                drawCircle(accent, radius = r * 0.32f, center = Offset(cx + r * 0.05f, cy - r * 0.10f))
            }
            GameArtworkKind.BOWLING_PINS, GameArtworkKind.ARCHERY_TARGET -> {
                drawCircle(VaultPalette.Sky, radius = r * 0.95f, center = Offset(cx, cy))
                drawCircle(Color.White, radius = r * 0.62f, center = Offset(cx, cy))
                drawCircle(VaultPalette.Coral, radius = r * 0.32f, center = Offset(cx, cy))
            }
            GameArtworkKind.SPLIT_ARENA_2P -> {
                drawRoundRect(VaultPalette.Coral, Offset(cx - r * 1.05f, cy - r * 0.85f), Size(r * 2.1f, r * 0.72f), CornerRadius(10f, 10f))
                drawRoundRect(accent, Offset(cx - r * 1.05f, cy + r * 0.13f), Size(r * 2.1f, r * 0.72f), CornerRadius(10f, 10f))
            }
            GameArtworkKind.BRAIN_SPARK, GameArtworkKind.MATH_EQUATION -> {
                drawCircle(accent.copy(alpha = 0.28f), radius = r * 1.05f, center = Offset(cx, cy))
                drawCircle(accent, radius = r * 0.62f, center = Offset(cx, cy))
                drawLine(Color.White, Offset(cx - r * 0.32f, cy), Offset(cx + r * 0.32f, cy), strokeWidth = 5f, cap = StrokeCap.Round)
                drawLine(Color.White, Offset(cx, cy - r * 0.32f), Offset(cx, cy + r * 0.32f), strokeWidth = 5f, cap = StrokeCap.Round)
            }
            GameArtworkKind.PIANO_KEYS, GameArtworkKind.BEAT_GRID -> {
                for (i in -2..2) {
                    drawRoundRect(if (i % 2 == 0) Color(0xFFFFFDF7) else accent, Offset(cx + i * r * 0.44f - r * 0.18f, cy - r * 0.75f), Size(r * 0.36f, r * 1.5f), CornerRadius(5f, 5f))
                }
            }
            else -> {
                // PIXEL_CANVAS / FIREWORKS_ZEN / fallback
                for (k in 0 until 8) {
                    val a = k * (kotlin.math.PI / 4.0)
                    val px = cx + kotlin.math.cos(a).toFloat() * r * 0.8f
                    val py = cy + kotlin.math.sin(a).toFloat() * r * 0.8f
                    drawLine(accent, Offset(cx, cy), Offset(px, py), strokeWidth = 4f, cap = StrokeCap.Round)
                    drawCircle(VaultPalette.Gold, radius = r * 0.18f, center = Offset(px, py))
                }
                drawCircle(Color.White, radius = r * 0.22f, center = Offset(cx, cy))
            }
        }
    }
}
