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
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.*

/**
 * Like [GameScreen], but everything runs on the one thread that draws, and delay() follows the scene's own clock.
 * GameScreen gives its scene no dispatcher, so a game goes on from delay() on another thread, which can lock
 * against the frame being drawn and stop the test for ever (seen once in Darts). The app itself uses the main thread.
 */
@OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
class SportScreen(
    private val name: String, val game: VaultGame, private val dark: Boolean = false, private val w: Int = 1080, private val h: Int = 2340, density: Float = 2.75f,
    guide: Boolean = false, level: Int = 1, keep: Boolean = false, endless: Boolean = false, save: String? = null
) : AutoCloseable {
    val store: TopGamesStore
    private val scene: ImageComposeScene
    private var now = 0L
    private val loop = SceneLoop()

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
        scene = ImageComposeScene(w, h, Density(density), loop) { TopOfflineGamesApp(store) }
        wait(600)
    }

    private fun frame(): org.jetbrains.skia.Image { now += 16_000_000L; loop.runUntil(now / 1_000_000L); val image = scene.render(now); loop.runUntil(now / 1_000_000L); return image }
    fun wait(ms: Int) = repeat(ms / 16) { frame().close(); Thread.sleep(1) }
    private fun at(x: Float, y: Float) = Offset(x * w, y * h)
    fun tap(x: Float, y: Float) { scene.sendPointerEvent(PointerEventType.Press, at(x, y)); wait(48); scene.sendPointerEvent(PointerEventType.Release, at(x, y)); wait(64) }
    fun drag(x0: Float, y0: Float, x1: Float, y1: Float, ms: Int = 320, hold: (() -> Unit)? = null) {
        scene.sendPointerEvent(PointerEventType.Press, at(x0, y0)); wait(32); val n = ms / 16
        for (i in 1..n) { scene.sendPointerEvent(PointerEventType.Move, at(x0 + (x1 - x0) * i / n, y0 + (y1 - y0) * i / n)); wait(16) }
        hold?.invoke(); scene.sendPointerEvent(PointerEventType.Release, at(x1, y1)); wait(64)
    }
    fun press(x: Float, y: Float) = scene.sendPointerEvent(PointerEventType.Press, at(x, y))
    fun release(x: Float, y: Float) = scene.sendPointerEvent(PointerEventType.Release, at(x, y))

    fun shot(what: String) {
        val dir = System.getenv("SHOTS") ?: return
        File(dir, "${name}_${if (dark) "dark" else "light"}_$what.png").writeBytes(frame().encodeToData(EncodedImageFormat.PNG)!!.bytes)
    }

    override fun close() { scene.close(); DesktopVaultTestControl.fixedHour = null }
}

/** Runs the scene's work when asked, on the thread that asks. */
@OptIn(InternalCoroutinesApi::class, ExperimentalCoroutinesApi::class)
private class SceneLoop : CoroutineDispatcher(), Delay {
    private class Timer(val at: Long, val go: () -> Unit)
    private val work = ConcurrentLinkedQueue<Runnable>()
    private val timers = ArrayList<Timer>()
    private var time = 0L

    override fun dispatch(context: CoroutineContext, block: Runnable) { work.add(block) }
    override fun scheduleResumeAfterDelay(timeMillis: Long, continuation: CancellableContinuation<Unit>) {
        synchronized(timers) { timers.add(Timer(time + timeMillis) { with(continuation) { this@SceneLoop.resumeUndispatched(Unit) } }) }
    }

    fun runUntil(now: Long) {
        time = now
        while (true) {
            val due = synchronized(timers) { timers.filter { it.at <= now }.minByOrNull { it.at }?.also { timers.remove(it) } }
            val next = work.poll()
            if (next == null && due == null) return
            next?.run(); due?.go?.invoke()
        }
    }
}
