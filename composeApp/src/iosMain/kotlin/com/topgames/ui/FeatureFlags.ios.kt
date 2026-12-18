package com.topgames.ui

import kotlin.experimental.ExperimentalNativeApi

/** On in debug builds (run from Xcode), off in the App Store build. */
@OptIn(ExperimentalNativeApi::class)
internal actual val CasinoGamesFlag: Boolean = Platform.isDebugBinary
