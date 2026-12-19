package com.sneha.topofflinegames

import android.os.Build
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Surface
import androidx.compose.runtime.CompositionLocalProvider
import com.topgames.ui.games.LocalSteeringSensor
import com.topgames.ui.games.SteeringSensor
import com.topgames.ui.games.tiltDirection
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.view.WindowCompat
import com.topgames.core.AndroidVaultContext
import com.topgames.core.TopGamesStore
import com.topgames.core.VaultScreen
import com.topgames.ui.TopOfflineGamesApp

class MainActivity : ComponentActivity() {
    private lateinit var store: TopGamesStore

    private fun unlock120HzRefreshRate() {
        runCatching {
            val activeDisplay = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) display else {
                @Suppress("DEPRECATION")
                windowManager.defaultDisplay
            }
            val bestMode = activeDisplay?.supportedModes?.maxByOrNull { it.refreshRate } ?: return
            if (bestMode.refreshRate >= 90f) {
                val lp = window.attributes
                lp.preferredDisplayModeId = bestMode.modeId
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    lp.preferredRefreshRate = bestMode.refreshRate
                }
                window.attributes = lp
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        unlock120HzRefreshRate()
        AndroidVaultContext.appContext = applicationContext
        store = TopGamesStore()

        // Intercept Android system Back gesture so swiping Back inside any game, Settings,
        // or Paywall returns to the Home Hub instead of closing the app.
        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                // Since Android 12 Back on Home only sends the app to the background and keeps this activity alive,
                // so the callback must be switched back on at once; left off, the next Back in a game closed the app.
                fun leaveApp() {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                    isEnabled = true
                }

                override fun handleOnBackPressed() {
                    val st = store.state.value
                    when (st.currentScreen) {
                        VaultScreen.GAME, VaultScreen.PARENT, VaultScreen.SETTINGS, VaultScreen.PAYWALL, VaultScreen.TROPHY_VAULT -> {
                            store.openHome()
                        }
                        VaultScreen.HOME -> {
                            if (store.homeBack?.invoke() != true) leaveApp()
                        }
                        else -> leaveApp()
                    }
                }
            }
        )

        val steering = steeringSensor()
        setContent {
            CompositionLocalProvider(LocalSteeringSensor provides steering) {
                TopOfflineGamesApp(store = store, onLightBarIcons = { light ->
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !light
                    isAppearanceLightNavigationBars = !light
                }
                })
            }
        }
    }

    private fun steeringSensor(): SteeringSensor? {
        val manager = getSystemService(SENSOR_SERVICE) as? SensorManager ?: return null
        val sensor = manager.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return null
        return SteeringSensor { steer ->
            val listener = object : SensorEventListener {
                var filtered = 0f
                var direction = 0
                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
                override fun onSensorChanged(event: SensorEvent) {
                    val x = event.values[0]
                    val y = event.values[1]
                    val horizontal = when (window.decorView.display?.rotation) {
                        Surface.ROTATION_90 -> y
                        Surface.ROTATION_180 -> x
                        Surface.ROTATION_270 -> -y
                        else -> -x
                    }
                    filtered += (horizontal - filtered) * .32f
                    val next = tiltDirection(filtered, direction)
                    if (next != direction) {
                        direction = next
                        steer(next)
                    }
                }
            }
            manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
            val stop: () -> Unit = { manager.unregisterListener(listener) }
            stop
        }
    }

    override fun onPause() {
        super.onPause()
        if (::store.isInitialized) store.onAppBackgrounded()
    }

    override fun onStop() {
        super.onStop()
        if (::store.isInitialized) store.onAppBackgrounded()
    }

    override fun onDestroy() {
        if (::store.isInitialized) store.onAppBackgrounded()
        super.onDestroy()
    }

    override fun onResume() {
        super.onResume()
        if (::store.isInitialized) store.onAppForegrounded()
    }
}
