package com.topgames.ui.games

import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalWindowInfo

/** Android supplies this only when a gravity or acceleration sensor is available. */
internal fun interface SteeringSensor {
    fun listen(onDirection: (Int) -> Unit): () -> Unit
}

internal val LocalSteeringSensor = staticCompositionLocalOf<SteeringSensor?> { null }

internal fun tiltDirection(horizontal: Float, previous: Int): Int = when {
    horizontal > 1.65f -> 1
    horizontal < -1.65f -> -1
    previous == 1 && horizontal > .85f -> 1
    previous == -1 && horizontal < -.85f -> -1
    else -> 0
}

@Composable
internal fun TiltSteering(enabled: Boolean, steer: (Int) -> Unit) {
    val sensor = LocalSteeringSensor.current
    val focused = LocalWindowInfo.current.isWindowFocused
    val latest by rememberUpdatedState(steer)
    DisposableEffect(sensor, enabled, focused) {
        val stop = if (enabled && focused) sensor?.listen { latest(it) } else null
        onDispose { stop?.invoke(); latest(0) }
    }
}
