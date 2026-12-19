package com.topgames.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.currentHour

/** One set of colours for everything around the games: cream cards and plum ink by day, plum cards and cream ink at night. */
internal object Look {
    /** Set at the top of the app. Everything that reads a colour below follows it. */
    var dark by mutableStateOf(false)
    private fun pick(day: Long, night: Long) = Color(if (dark) night else day)

    val Cream get() = pick(0xFFFFF6E9, 0xFF2C2144)
    val CreamDeep get() = pick(0xFFF6E4D3, 0xFF3D2F5B)
    val Ink get() = pick(0xFF3F1B45, 0xFFFBF0E2)
    val InkSoft get() = pick(0xFF7B5A78, 0xFFC4B2D3)
    /** Filled buttons, always under white words. */
    val Plum get() = pick(0xFF7A3E8E, 0xFF9450B0)
    /** Words and icons in the action colour. */
    val Accent get() = pick(0xFF7A3E8E, 0xFFDDB2F2)
    val Berry get() = pick(0xFFD8315B, 0xFFFF7C98)
    val Leaf get() = pick(0xFF1B8A52, 0xFF6CDBA0)
    val Honey = Color(0xFFFFC94A)
    val Edge get() = Color.White.copy(alpha = if (dark) .10f else .70f)
    /** Where pieces lie: a tray, a board, an empty cell in it. */
    val Tray get() = pick(0xFFE9D5C4, 0xFF1B1430)
    val Cell get() = pick(0xFFF9ECDF, 0xFF30254B)

    val scheme get() = if (dark) darkColorScheme(
        primary = Plum, onPrimary = Color.White, secondary = Honey, onSecondary = Color(0xFF3F1B45),
        tertiary = Leaf, onTertiary = Color(0xFF12301F), background = Color(0xFF1B1430), onBackground = Ink,
        surface = Cream, onSurface = Ink, surfaceVariant = CreamDeep, onSurfaceVariant = InkSoft,
        outline = Color(0xFF5C4A7C), surfaceContainerHigh = Cream
    ) else lightColorScheme(
        primary = Plum, onPrimary = Color.White, secondary = Berry, onSecondary = Color.White,
        tertiary = Leaf, onTertiary = Color.White, background = Cream, onBackground = Ink,
        surface = Cream, onSurface = Ink, surfaceVariant = CreamDeep, onSurfaceVariant = InkSoft,
        outline = Color(0xFFD9C2BE), surfaceContainerHigh = Cream
    )
}

/** The sky outside the window: morning or day in the light look, dusk or night in the dark one. */
internal enum class Sky(
    val onSky: Color,
    val top: Color, val middle: Color, val low: Color, val far: Color, val near: Color, val front: Color
) {
    MORNING(Color(0xFF3F1B45), Color(0xFFFFD9B8), Color(0xFFFFE9CF), Color(0xFFFFF4DE), Color(0xFFBFDCA8), Color(0xFF93C48A), Color(0xFF6BA876)),
    DAY(Color(0xFF3F1B45), Color(0xFF93D5F2), Color(0xFFC5EBF8), Color(0xFFEFFAF4), Color(0xFFA6D99A), Color(0xFF74C07C), Color(0xFF4CA069)),
    DUSK(Color.White, Color(0xFF3A2A63), Color(0xFF84497F), Color(0xFFF2A283), Color(0xFFC87596), Color(0xFF8E4C86), Color(0xFF5B3272)),
    NIGHT(Color.White, Color(0xFF141539), Color(0xFF272A5E), Color(0xFF4B4585), Color(0xFF3B3C78), Color(0xFF2A2B5E), Color(0xFF1B1B45));

    val isDark get() = onSky == Color.White

    companion object {
        fun now(dark: Boolean = Look.dark): Sky = currentHour().let { if (dark) (if (it in 15..20) DUSK else NIGHT) else if (it in 4..9) MORNING else DAY }

        fun greeting(): String = when (currentHour()) { in 4..11 -> "Good morning"; in 12..16 -> "Good afternoon"; else -> "Good evening" }
    }
}

/** Sky, sun or moon and three rows of hills. [shift] is 0..1 and slides the hills as the page scrolls. */
internal fun DrawScope.drawSky(sky: Sky, shift: Float = 0f, orbAt: Offset = Offset(.84f, .13f)) {
    val w = size.width; val h = size.height; val unit = minOf(w, h)
    drawRect(Brush.verticalGradient(listOf(sky.top, sky.middle, sky.low), 0f, h * .85f))
    val orb = Offset(w * orbAt.x, h * orbAt.y + shift * h * .05f)
    when (sky) {
        Sky.NIGHT -> {
            drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0x55DCE3FF), Color.Transparent), orb, unit * .30f), unit * .30f, orb)
            drawCircle(Color(0xFFF4F0DC), unit * .075f, orb)
            drawCircle(sky.top.copy(alpha = .94f), unit * .066f, Offset(orb.x + unit * .032f, orb.y - unit * .016f))
        }
        else -> {
            val glow = if (sky == Sky.DUSK) Color(0x66FFB48C) else Color(0x99FFFFFF)
            drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(glow, Color.Transparent), orb, unit * .42f), unit * .42f, orb)
            if (sky != Sky.DUSK) drawCircle(Color(0xFFFFF3C4), unit * .085f, orb)
        }
    }
    if (sky.isDark) for ((i, s) in Stars.withIndex()) {
        drawCircle(Color.White.copy(alpha = if (i % 3 == 0) .75f else .40f), unit * (if (i % 3 == 0) .0030f else .0020f), Offset(w * s.first, h * s.second))
    } else for ((x, y, k) in Clouds) {
        val c = Offset(w * x - shift * w * .05f, h * y); val r = unit * .055f * k
        for ((dx, dy, dr) in Puffs) drawCircle(Color.White.copy(alpha = .62f), r * dr, Offset(c.x + r * dx, c.y + r * dy))
    }
    fun hill(top: Float, dip: Float, flip: Boolean, color: Color) {
        val y = top - shift * .05f * (1.1f - top) * 4f
        val p = Path().apply {
            val a = if (flip) -dip else dip
            moveTo(0f, h * (y + a * .3f))
            cubicTo(w * .25f, h * (y - a), w * .45f, h * (y + a * .8f), w * .64f, h * y)
            cubicTo(w * .80f, h * (y - a * .7f), w * .92f, h * (y - a * .1f), w, h * (y + a * .4f))
            lineTo(w, h); lineTo(0f, h); close()
        }
        drawPath(p, Brush.verticalGradient(listOf(lerp(color, Color.White, .10f), color), h * (y - dip), h * (y + .16f)))
    }
    hill(.74f, .050f, false, sky.far)
    hill(.83f, .045f, true, sky.near)
    hill(.92f, .035f, false, sky.front)
}

private val Stars = kotlin.random.Random(11).let { r -> List(38) { r.nextFloat() to r.nextFloat() * .62f } }
private val Clouds = listOf(Triple(.16f, .10f, 1f), Triple(.60f, .20f, .75f), Triple(.30f, .34f, .6f))
private val Puffs = listOf(Triple(-1.1f, .15f, .7f), Triple(0f, -.2f, 1f), Triple(1.0f, .1f, .75f), Triple(1.9f, .3f, .5f), Triple(-1.9f, .35f, .45f))

/** Sinks a little under the finger. */
@Composable
internal fun Modifier.pressSink(source: MutableInteractionSource): Modifier {
    val down by source.collectIsPressedAsState()
    val k by animateFloatAsState(if (down) .955f else 1f, spring(dampingRatio = .55f, stiffness = 700f))
    return graphicsLayer { scaleX = k; scaleY = k }
}

@Composable
internal fun LookButton(label: String, modifier: Modifier = Modifier, icon: ImageVector? = null, quiet: Boolean = false, height: Dp = 54.dp, onClick: () -> Unit) {
    val touch = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick, modifier = modifier.height(height).pressSink(touch), interactionSource = touch, shape = RoundedCornerShape(height * .40f),
        color = if (quiet) Look.CreamDeep else Look.Plum, contentColor = if (quiet) Look.Ink else Color.White, shadowElevation = if (quiet) 0.dp else 3.dp
    ) {
        Row(Modifier.fillMaxHeight().padding(horizontal = 22.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) { Icon(icon, null, Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)) }
            if (androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.12f) {
                Box(Modifier.weight(1f, fill = false)) { ToolLabel(label, if (quiet) Look.Ink else Color.White, 16) }
            } else Text(label, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
        }
    }
}

@Composable
internal fun LookIcon(icon: ImageVector, label: String, modifier: Modifier = Modifier, on: Boolean = true, size: Dp = 44.dp, plain: Boolean = false, onClick: () -> Unit) {
    val touch = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick, interactionSource = touch, modifier = modifier.size(size).pressSink(touch).semantics { contentDescription = label },
        shape = CircleShape, color = if (plain) Color.Transparent else Look.Cream, shadowElevation = if (plain) 0.dp else 3.dp
    ) {
        Box(contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(size * .50f), tint = if (on) Look.Accent else Look.InkSoft.copy(alpha = .55f)) }
    }
}

@Composable
internal fun LookChip(label: String, selected: Boolean, modifier: Modifier = Modifier, count: Int? = null, onClick: () -> Unit) {
    Surface(
        onClick = onClick, modifier = modifier.height(42.dp), shape = CircleShape,
        color = if (selected) Look.Plum else Look.Cream, contentColor = if (selected) Color.White else Look.Ink,
        shadowElevation = 2.dp
    ) {
        Row(Modifier.fillMaxHeight().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
            if (count != null) Text("  $count", fontSize = 13.sp, color = if (selected) Color.White.copy(alpha = .8f) else Look.InkSoft, maxLines = 1, softWrap = false)
        }
    }
}

@Composable
internal fun LookCard(modifier: Modifier = Modifier, radius: Dp = 24.dp, content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier, shape = RoundedCornerShape(radius), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 5.dp, border = BorderStroke(1.dp, Look.Edge)) {
        Column(content = content)
    }
}
