package com.topgames.ui

import kotlinx.coroutines.CoroutineDispatcher

/** On iOS the covers are painted on the main thread between frames, a few milliseconds at a time, as before. */
internal actual val CoverPaintDispatcher: CoroutineDispatcher? = null

/** Everything that touches covers runs on the main thread here, so there is nothing to lock. */
internal actual fun <T> locked(lock: Any, block: () -> T): T = block()
