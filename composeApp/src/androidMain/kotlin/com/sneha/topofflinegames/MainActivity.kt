package com.sneha.topofflinegames

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.topgames.core.AndroidVaultContext
import com.topgames.core.TopGamesStore
import com.topgames.core.VaultScreen
import com.topgames.core.VaultTab
import com.topgames.ui.TopOfflineGamesApp

class MainActivity : ComponentActivity() {
    private lateinit var store: TopGamesStore

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        AndroidVaultContext.appContext = applicationContext
        store = TopGamesStore()

        // Intercept Android system Back gesture so swiping Back inside any game, Settings,
        // or Paywall returns to the Home Hub instead of closing the app.
        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    val st = store.state.value
                    when (st.currentScreen) {
                        VaultScreen.GAME, VaultScreen.SETTINGS, VaultScreen.PAYWALL -> {
                            store.openHome()
                        }
                        VaultScreen.HOME -> {
                            if (st.activeTab != VaultTab.HOME) {
                                store.selectTab(VaultTab.HOME)
                            } else {
                                isEnabled = false
                                onBackPressedDispatcher.onBackPressed()
                            }
                        }
                        else -> {
                            isEnabled = false
                            onBackPressedDispatcher.onBackPressed()
                        }
                    }
                }
            }
        )

        setContent {
            TopOfflineGamesApp(store = store)
        }
    }
}
