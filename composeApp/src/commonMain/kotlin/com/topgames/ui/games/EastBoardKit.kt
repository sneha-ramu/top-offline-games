package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.ui.Look
import com.topgames.ui.LookIcon

// Small parts shared by Shogi, Xiangqi, Pachisi, Fox & Hounds, Secret Ranks and Mahjong Tiles.
// The player may make any move the rules allow; nothing points at a good move unless the player asks (Hint)
// or turns "Show moves" on here. Every helper starts off. The switch is kept under the same name ("moves")
// as the other board games keep theirs, so one shared options card can take over later without losing it.

/** The switches of one game, kept with the game. */
internal class EastOptions(private val prefs: PuzzlePrefs) {
    /** Light up where a picked piece may go. Off unless the player turns it on. */
    val showMoves get() = prefs.on("moves", false)
    fun setShowMoves(on: Boolean) = prefs.set("moves", on)
    fun on(name: String, usual: Boolean) = prefs.on(name, usual)
    fun set(name: String, on: Boolean) = prefs.set(name, on)
    fun number(name: String, usual: Int) = prefs.number(name, usual)
    fun set(name: String, v: Int) = prefs.set(name, v)
}

@Composable
internal fun rememberEastOptions(store: TopGamesStore, state: TopGamesUiState): EastOptions { val prefs = rememberPuzzlePrefs(store, state); return remember(prefs) { EastOptions(prefs) } }

/** A small round button that opens the game's options card. [extra] adds more switches under "Show moves". */
@Composable
internal fun EastOptionsButton(options: EastOptions, store: TopGamesStore, modifier: Modifier = Modifier, size: Dp = 40.dp, about: String = "Light up where a picked piece can go", moves: Boolean = true, extra: (@Composable ColumnScope.() -> Unit)? = null) {
    var open by remember { mutableStateOf(false) }
    LookIcon(Icons.Rounded.Tune, "Game options", modifier, plain = true, size = size) { store.playTap(); open = true }
    if (open) EastOptionsCard({ open = false }) {
        if (moves) SwitchRow("Show moves", about, options.showMoves) { store.playTap(); options.setShowMoves(it) }
        extra?.invoke(this)
    }
}

/** The options card over the game. Touching beside it closes it. */
@Composable
internal fun EastOptionsCard(onClose: () -> Unit, title: String = "Game options", content: @Composable ColumnScope.() -> Unit) {
    val k = remember { Animatable(0f) }; LaunchedEffect(Unit) { k.animateTo(1f, spring(dampingRatio = .75f, stiffness = 460f)) }
    Popup(alignment = Alignment.Center, onDismissRequest = onClose, properties = PopupProperties(focusable = true)) {
        Surface(Modifier.padding(20.dp).widthIn(max = 380.dp).fillMaxWidth().graphicsLayer { scaleX = .88f + .12f * k.value; scaleY = scaleX; alpha = k.value.coerceIn(0f, 1f) }, shape = RoundedCornerShape(28.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 18.dp, border = BorderStroke(1.dp, Look.Edge)) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) { Text(title, Modifier.weight(1f).padding(start = 4.dp), fontSize = 21.sp, lineHeight = 26.sp, fontWeight = FontWeight.Black); LookIcon(Icons.Rounded.Close, "Close", plain = true, onClick = onClose) }
                content()
            }
        }
    }
}

/**
 * Runs a move's animation from the next frame. A move the computer makes after a pause then never
 * starts animating away from the frame clock, and a new move simply takes over from the last one.
 */
internal class EastFx { var job by mutableStateOf<(suspend () -> Unit)?>(null) }

@Composable
internal fun rememberEastFx(key: Any?): EastFx { val fx = remember(key) { EastFx() }; LaunchedEffect(fx.job) { fx.job?.invoke() }; return fx }

/** Waits about [ms] of frames, so the next step of an animation starts on a frame. */
internal suspend fun eastPause(ms: Int) { val t0 = withFrameNanos { it }; while (withFrameNanos { it } - t0 < ms * 1_000_000L) Unit }

/**
 * The goal of the round in one plain line, on a cream card over the board when a level or game starts.
 * It eases in, stays a moment and fades; it takes no touches, so play can begin at once.
 */
@Composable
internal fun EastGoalBanner(fresh: Boolean, text: String, modifier: Modifier = Modifier) {
    val t = remember { Animatable(1f) }; val scope = rememberCoroutineScope()
    // A round that has just begun shows the goal; it plays out even when the first moves come quickly.
    LaunchedEffect(fresh) { if (fresh) scope.launch { t.snapTo(0f); t.animateTo(1f, androidx.compose.animation.core.tween(3400, easing = androidx.compose.animation.core.LinearEasing)) } }
    val v = t.value; if (v >= 1f || text.isEmpty()) return
    val a = when { v < .09f -> v / .09f; v > .8f -> (1f - v) / .2f; else -> 1f }
    val k = if (v < .09f) .82f + .18f * androidx.compose.animation.core.FastOutSlowInEasing.transform(v / .09f) else 1f
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(text, Modifier.padding(28.dp).graphicsLayer { alpha = a; scaleX = k; scaleY = k; translationY = (1f - k) * 40f }
            .drawBehind {
                val r = androidx.compose.ui.geometry.CornerRadius(size.height / 2f)
                for (i in 4 downTo 1) drawRoundRect(androidx.compose.ui.graphics.Color.Black.copy(alpha = .06f), androidx.compose.ui.geometry.Offset(-i * 1.5f, i * 2.5f), androidx.compose.ui.geometry.Size(size.width + i * 3f, size.height + i * 1f), r)
                drawRoundRect(Look.Cream, cornerRadius = r); drawRoundRect(Look.Honey, cornerRadius = r, style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
            }.padding(horizontal = 20.dp, vertical = 11.dp),
            color = Look.Accent, fontSize = 17.sp, fontWeight = FontWeight.Black, textAlign = androidx.compose.ui.text.style.TextAlign.Center, lineHeight = 21.sp)
    }
}
