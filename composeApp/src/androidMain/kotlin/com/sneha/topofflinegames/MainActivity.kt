package com.sneha.topofflinegames

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.topgames.core.AndroidVaultContext
import com.topgames.core.TopGamesStore
import com.topgames.ui.TopOfflineGamesApp

class MainActivity : ComponentActivity() {
    private lateinit var store: TopGamesStore

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        AndroidVaultContext.appContext = applicationContext
        store = TopGamesStore()
        setContent {
            TopOfflineGamesApp(store = store)
        }
    }
}
