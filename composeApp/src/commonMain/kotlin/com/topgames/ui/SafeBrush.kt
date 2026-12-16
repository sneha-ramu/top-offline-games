package com.topgames.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode

/**
 * Android throws "ending radius must be > 0" for a radial gradient of radius zero (or NaN), while the
 * desktop draws nothing, so a glow that grows from nothing crashes only on phones. Every game uses
 * SafeBrush.radialGradient instead of Brush.radialGradient: same arguments, radius kept above zero.
 * tools/safe_glows.sh rewrites any Brush.radialGradient that slips back in.
 */
object SafeBrush {
    private fun safe(r: Float) = if (r.isNaN() || r < .01f) .01f else r
    fun radialGradient(colors: List<Color>, center: Offset = Offset.Unspecified, radius: Float = Float.POSITIVE_INFINITY, tileMode: TileMode = TileMode.Clamp): Brush =
        Brush.radialGradient(colors, center, safe(radius), tileMode)
    fun radialGradient(vararg colorStops: Pair<Float, Color>, center: Offset = Offset.Unspecified, radius: Float = Float.POSITIVE_INFINITY, tileMode: TileMode = TileMode.Clamp): Brush =
        Brush.radialGradient(*colorStops, center = center, radius = safe(radius), tileMode = tileMode)
}
