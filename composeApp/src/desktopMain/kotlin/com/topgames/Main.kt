package com.topgames

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.topgames.core.TopGamesStore
import com.topgames.core.VaultScreen
import com.topgames.core.VaultTab
import com.topgames.ui.TopOfflineGamesApp
import org.jetbrains.compose.resources.painterResource
import topofflinegames.composeapp.generated.resources.Res
import topofflinegames.composeapp.generated.resources.app_icon_vault
import java.awt.Dimension

fun main() = application {
    val store = remember { TopGamesStore() }

    Window(
        onCloseRequest = ::exitApplication,
        title = "Top Offline Games — 50 Ad-Free Games & Thinking Bot",
        icon = painterResource(Res.drawable.app_icon_vault),
        state = rememberWindowState(
            width = 1240.dp,
            height = 820.dp,
            position = WindowPosition(Alignment.Center)
        ),
        onPreviewKeyEvent = { ev ->
            if (ev.type != KeyEventType.KeyDown) return@Window false
            val st = store.state.value
            val mod = ev.isMetaPressed || ev.isCtrlPressed
            when {
                ev.key == Key.Escape -> {
                    if (st.currentScreen == VaultScreen.GAME ||
                        st.currentScreen == VaultScreen.SETTINGS ||
                        st.currentScreen == VaultScreen.PAYWALL
                    ) {
                        store.openHome()
                        true
                    } else false
                }
                mod && ev.key == Key.One -> { store.selectTab(VaultTab.HOME); true }
                mod && ev.key == Key.Two -> { store.selectTab(VaultTab.DAILY); true }
                mod && ev.key == Key.Three -> { store.selectTab(VaultTab.BOARD); true }
                mod && ev.key == Key.Four -> { store.selectTab(VaultTab.LOGIC); true }
                mod && ev.key == Key.Five -> { store.selectTab(VaultTab.WORDS); true }
                mod && ev.key == Key.Six -> { store.selectTab(VaultTab.ARCADE); true }
                mod && ev.key == Key.M -> { store.toggleSound(); true }
                mod && ev.key == Key.T -> { store.cycleThemeMode(); true }
                mod && ev.key == Key.Comma -> { store.openSettings(); true }
                else -> false
            }
        }
    ) {
        LaunchedEffect(window) {
            window.minimumSize = Dimension(880, 640)
        }
        TopOfflineGamesApp(store = store)
    }
}
