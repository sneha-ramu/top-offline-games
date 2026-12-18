package com.topgames.ui

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

/** Android draws a cover into a picture on any thread, so the painter works in the background and the main thread only shows pictures. */
internal actual val CoverPaintDispatcher: CoroutineDispatcher? = Dispatchers.Default

internal actual fun <T> locked(lock: Any, block: () -> T): T = synchronized(lock, block)
