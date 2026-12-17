package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.ui.Look
import kotlinx.coroutines.launch

/**
 * The one-line goal at the start of every level: drops in at the top of the board on a cream ribbon, stays for a few
 * seconds and rises away. A new [key] shows it again (a new level or puzzle). [gone] hides it at once, for the first touch.
 */
@Composable
internal fun BoxScope.LevelGoalRibbon(text: String, key: Any, gone: Boolean = false, icon: ImageVector = Icons.Rounded.Flag, stay: Long = 2800L, top: Int = 12) {
    val k = remember(key) { Animatable(0f) }; val scope = rememberCoroutineScope()
    LaunchedEffect(key) { ribbonWait(250); k.animateTo(1f, spring(dampingRatio = .62f, stiffness = 260f)); ribbonWait(stay); k.animateTo(0f, tween(380)) }
    LaunchedEffect(gone) { if (gone && k.value > 0f) scope.launch { k.animateTo(0f, tween(260)) } }
    if (k.value <= .01f) return
    Surface(
        Modifier.align(Alignment.TopCenter).padding(top = top.dp, start = 16.dp, end = 16.dp).widthIn(max = 420.dp)
            .graphicsLayer { val v = k.value; translationY = (1f - v) * -60.dp.toPx(); alpha = v.coerceIn(0f, 1f); scaleX = .92f + .08f * v; scaleY = scaleX },
        shape = RoundedCornerShape(24.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 10.dp
    ) {
        Row(Modifier.padding(start = 8.dp, end = 18.dp, top = 7.dp, bottom = 7.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Surface(Modifier.size(30.dp), shape = CircleShape, color = Look.Plum, contentColor = Color.White) { Box(contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(18.dp)) } }
            Text(text, fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center, maxLines = 4)
        }
    }
}

/** Waits by frames, so the ribbon keeps time with the pictures it sits on. */
private suspend fun ribbonWait(ms: Long) { val start = withFrameNanos { it }; while (withFrameNanos { it } - start < ms * 1_000_000L) { } }
