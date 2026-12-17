package com.topgames.ui.games

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.ui.Look
import kotlinx.coroutines.delay

// Small parts shared by Koi Pond, Beat Pads, Flag Atlas and Picture Riddles.
//
//  Calm3Banner(key, "Level 3 · Gather the koi", "Hold a finger in the water")   the goal of a level, shown as it starts

/**
 * The goal of a level in one plain line, on a cream card that slides down over the top of the board when [key] changes,
 * stays for a few seconds and slides away. A tap puts it away at once. It never blocks the board for long.
 */
@Composable
internal fun BoxScope.Calm3Banner(key: Any?, title: String, line: String, icon: ImageVector, modifier: Modifier = Modifier, seconds: Float = 4f, below: Boolean = false) {
    var on by remember(key) { mutableStateOf(true) }
    LaunchedEffect(key) { on = true; val t0 = withFrameNanos { it }; while (on && withFrameNanos { it } - t0 < (seconds * 1e9f).toLong()) Unit; on = false }
    val k by animateFloatAsState(if (on) 1f else 0f, spring(dampingRatio = .72f, stiffness = 260f))
    if (k < .01f) return
    Surface(
        modifier.align(if (below) Alignment.BottomCenter else Alignment.TopCenter).padding(12.dp).widthIn(max = 440.dp)
            .graphicsLayer { alpha = k.coerceIn(0f, 1f); translationY = (1f - k) * (if (below) 34 else -34).dp.toPx(); scaleX = .92f + .08f * k; scaleY = scaleX }
            .clickable { on = false }.semantics { contentDescription = "$title. $line" },
        shape = RoundedCornerShape(22.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 10.dp
    ) {
        Row(Modifier.padding(start = 10.dp, end = 16.dp, top = 9.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
            Box(Modifier.size(38.dp).clip(CircleShape).background(Look.Plum), contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(22.dp), tint = Color.White) }
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(title, fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(line, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, color = Look.InkSoft, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
