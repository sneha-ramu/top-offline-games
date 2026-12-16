package com.topgames

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.window.ComposeUIViewController
import com.topgames.core.TopGamesStore
import com.topgames.ui.TopOfflineGamesApp
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationDidBecomeActiveNotification
import platform.UIKit.UIApplicationWillResignActiveNotification
import platform.UIKit.UIApplicationWillTerminateNotification
import platform.UIKit.UIUserInterfaceStyle
import platform.UIKit.UIViewController
import platform.UIKit.UIWindow

/** The whole app in one iOS screen. Games are saved whenever the app leaves the front. */
fun MainViewController(): UIViewController {
    val store = TopGamesStore()
    val center = NSNotificationCenter.defaultCenter; val main = NSOperationQueue.mainQueue
    for (name in listOf(UIApplicationWillResignActiveNotification, UIApplicationWillTerminateNotification)) center.addObserverForName(name, null, main) { store.onAppBackgrounded() }
    center.addObserverForName(UIApplicationDidBecomeActiveNotification, null, main) { store.onAppForegrounded() }
    return ComposeUIViewController {
        val state by store.state.collectAsState()
        // Keeps the clock and battery readable when the player picks light or dark themselves.
        LaunchedEffect(state.config.brightnessId) {
            val style = when (state.config.brightnessId) { "dark" -> UIUserInterfaceStyle.UIUserInterfaceStyleDark; "light" -> UIUserInterfaceStyle.UIUserInterfaceStyleLight; else -> UIUserInterfaceStyle.UIUserInterfaceStyleUnspecified }
            UIApplication.sharedApplication.windows.forEach { (it as? UIWindow)?.overrideUserInterfaceStyle = style }
        }
        TopOfflineGamesApp(store)
    }
}
