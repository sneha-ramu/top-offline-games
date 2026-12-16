package com.topgames

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import com.topgames.core.*
import com.topgames.ui.TopOfflineGamesApp
import org.jetbrains.skia.EncodedImageFormat
import java.io.File

/**
 * One game open on a pretend screen: tap it, drag on it, let time pass, take pictures (SHOTS=dir).
 * Places are parts of the screen, 0..1 across and down.
 */
@OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
class GameScreen(
    private val name: String, val game: VaultGame, private val dark: Boolean = false, private val w: Int = 1080, private val h: Int = 2340, density: Float = 2.75f,
    guide: Boolean = false, level: Int = 1, keep: Boolean = false, endless: Boolean = false, save: String? = null
) : AutoCloseable {
    val store: TopGamesStore
    private val scene: ImageComposeScene
    private var now = 0L

    init {
        DesktopVaultTestControl.inMemoryOnlyForTests = true; DesktopVaultTestControl.muteAudioForTests = true
        DesktopVaultTestControl.fixedHour = if (dark) 22 else 13
        if (!keep) {
            DesktopVaultTestControl.clearMemory()
            if (level > 1) LocalVaultStorage().saveConfigJson("""{"hasSeenOnboarding":true,"audioPrefsVersion":2,"statsByGame":{"${game.id}":{"currentLevel":$level}}}""")
        }
        if (save != null) LocalVaultStorage().saveSlot(if (endless) "${game.id}__endless" else game.id, save)
        store = TopGamesStore().also {
            it.finishSplash(); it.completeOnboarding(); if (!guide) it.markGuideSeen(game.id)
            it.setBrightness(if (dark) "dark" else "light"); if (!keep) it.setEndless(game.id, endless); it.openVaultGame(game); it.clearToast()
        }
        scene = ImageComposeScene(w, h, Density(density)) { TopOfflineGamesApp(store) }
        wait(600)
    }

    fun wait(ms: Int) = repeat(ms / 16) { now += 16_000_000L; scene.render(now).close(); Thread.sleep(1) }
    private fun at(x: Float, y: Float) = Offset(x * w, y * h)
    fun tap(x: Float, y: Float) { scene.sendPointerEvent(PointerEventType.Press, at(x, y)); wait(48); scene.sendPointerEvent(PointerEventType.Release, at(x, y)); wait(64) }
    fun drag(x0: Float, y0: Float, x1: Float, y1: Float, ms: Int = 320, hold: (() -> Unit)? = null) {
        scene.sendPointerEvent(PointerEventType.Press, at(x0, y0)); wait(32); val n = ms / 16
        for (i in 1..n) { scene.sendPointerEvent(PointerEventType.Move, at(x0 + (x1 - x0) * i / n, y0 + (y1 - y0) * i / n)); wait(16) }
        hold?.invoke(); scene.sendPointerEvent(PointerEventType.Release, at(x1, y1)); wait(64)
    }
    fun press(x: Float, y: Float) = scene.sendPointerEvent(PointerEventType.Press, at(x, y))
    fun release(x: Float, y: Float) = scene.sendPointerEvent(PointerEventType.Release, at(x, y))
    fun move(x: Float, y: Float) = scene.sendPointerEvent(PointerEventType.Move, at(x, y))

    fun shot(what: String) {
        val dir = System.getenv("SHOTS") ?: return
        now += 16_000_000L
        File(dir, "${name}_${if (dark) "dark" else "light"}_$what.png").writeBytes(scene.render(now).encodeToData(EncodedImageFormat.PNG)!!.bytes)
    }

    override fun close() { scene.close(); DesktopVaultTestControl.fixedHour = null }
}
