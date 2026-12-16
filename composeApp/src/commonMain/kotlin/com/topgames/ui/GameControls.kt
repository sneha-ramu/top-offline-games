package com.topgames.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** A row of choices in one cream bar, such as "Computer" or "Two players". */
@Composable
internal fun B5ModePills(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = CircleShape, color = Look.Cream, contentColor = Look.Ink, shadowElevation = 3.dp) {
        Row(Modifier.padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            options.forEachIndexed { i, label ->
                val on = i == selected; val fill by animateColorAsState(if (on) Look.Plum else Look.Cream)
                Surface(onClick = { onSelect(i) }, modifier = Modifier.weight(1f).height(36.dp), shape = CircleShape, color = fill, contentColor = if (on) Color.White else Look.Ink) {
                    Box(Modifier.padding(horizontal = 6.dp), contentAlignment = Alignment.Center) { Text(label, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) }
                }
            }
        }
    }
}

/** How far along this level is, with a word at each end. */
@Composable
internal fun B5TierProgress(left: String, right: String, progress: Float) {
    val full by animateFloatAsState(progress.coerceIn(0f, 1f))
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), color = Look.Cream.copy(alpha = .92f), contentColor = Look.Ink) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(left, Modifier.weight(1f), fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                Text(right, Modifier.padding(start = 8.dp), fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.Bold, color = Look.Accent, maxLines = 1, softWrap = false)
            }
            Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(Look.CreamDeep)) {
                if (full > .01f) Box(Modifier.fillMaxWidth(full).fillMaxHeight().clip(CircleShape).background(Look.Berry))
            }
        }
    }
}

/** Whose turn it is, or what to do now. */
@Composable
internal fun B5TurnPill(text: String, accent: Color) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Surface(shape = CircleShape, color = Look.Cream, contentColor = Look.Ink, shadowElevation = 2.dp) {
            Row(Modifier.padding(horizontal = 14.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(9.dp).clip(CircleShape).background(accent))
                Text(text, Modifier.padding(start = 8.dp), fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** A quiet button under the board. [active] means it is switched on. */
@Composable
internal fun B5ToolButton(label: String, icon: ImageVector, modifier: Modifier, active: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) =
    GameButton(label, icon, modifier, if (active) Look.Plum else Look.Cream, if (active) Color.White else Look.Ink, if (active) Color.White else Look.Accent, enabled, onClick)

/** The one main button under the board. */
@Composable
internal fun B5PrimaryButton(label: String, icon: ImageVector, modifier: Modifier, enabled: Boolean = true, onClick: () -> Unit) =
    GameButton(label, icon, modifier, Look.Plum, Color.White, Color.White, enabled, onClick)

@Composable
private fun GameButton(label: String, icon: ImageVector, modifier: Modifier, fill: Color, words: Color, tint: Color, enabled: Boolean, onClick: () -> Unit) {
    val touch = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick, enabled = enabled, modifier = modifier.height(48.dp).pressSink(touch), interactionSource = touch, shape = RoundedCornerShape(18.dp),
        color = if (enabled) fill else Look.Cream.copy(alpha = .62f), shadowElevation = if (enabled) 3.dp else 0.dp
    ) {
        // On a narrow button the words matter more than the picture.
        BoxWithConstraints(contentAlignment = Alignment.Center) { val roomy = maxWidth > (34 + label.length * 8.6f).dp; Row(Modifier.padding(horizontal = 4.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            if (roomy) Icon(icon, null, Modifier.padding(end = 6.dp).size(18.dp), tint = if (enabled) tint else Look.InkSoft)
            Text(label, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (enabled) words else Look.InkSoft, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
        } }
    }
}

/** A cream button with whatever is put in it, for actions next to the main one. */
@Composable
internal fun QuietButton(
    onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, shape: Shape = RoundedCornerShape(16.dp),
    contentPadding: PaddingValues = PaddingValues(horizontal = 14.dp, vertical = 6.dp), content: @Composable RowScope.() -> Unit
) = Button(
    onClick, modifier, enabled, shape, contentPadding = contentPadding, elevation = ButtonDefaults.buttonElevation(3.dp, 1.dp, 3.dp, 4.dp, 0.dp), content = content,
    colors = ButtonDefaults.buttonColors(Look.Cream, Look.Accent, Look.Cream.copy(alpha = .62f), Look.InkSoft)
)

/** One choice of a few, with its label given as content. */
@Composable
internal fun PickChip(selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, label: @Composable () -> Unit) =
    Surface(onClick = onClick, modifier = modifier.heightIn(min = 38.dp), shape = CircleShape, color = if (selected) Look.Plum else Look.Cream, contentColor = if (selected) Color.White else Look.Ink, shadowElevation = 2.dp) {
        Box(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), contentAlignment = Alignment.Center) { label() }
    }
