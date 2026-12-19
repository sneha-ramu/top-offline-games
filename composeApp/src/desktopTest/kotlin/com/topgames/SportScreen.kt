package com.topgames

import androidx.compose.runtime.snapshots.Snapshot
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
    guide: Boolean = false, level: Int = 1, keep: Boolean = false, endless: Boolean = false, save: String? = null,
    fontScale: Float = 1f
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
        scene = ImageComposeScene(w, h, Density(density, fontScale), loop) { TopOfflineGamesApp(store) }
        wait(600)
    }

    private var sequence: File? = null
    private var sequenceFrame = 0

    /** Optional filmstrip includes the frames inside taps and swipes, at 32 ms intervals. */
    fun recordTo(folder: File) {
        folder.mkdirs()
        sequence = folder
        sequenceFrame = 0
    }

    private fun frame(): org.jetbrains.skia.Image {
        now += 16_000_000L
        loop.runUntil(now / 1_000_000L)
        // A delayed result can arrive after the sport has stopped requesting frames.
        // Flush writes from our manual dispatcher before the offscreen scene renders.
        Snapshot.sendApplyNotifications()
        val image = scene.render(now)
        loop.runUntil(now / 1_000_000L)
        sequence?.let { folder ->
            val count = sequenceFrame++
            if (count % 2 == 0) File(folder, "${count / 2}.png").writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes)
        }
        return image
    }
    fun wait(ms: Int) = repeat(ms / 16) { frame().close(); Thread.sleep(1) }
    // Swipe force uses the event timestamps. Follow the scene clock even when
    // recording PNGs takes much longer than one simulated frame.
    private fun pointer(type: PointerEventType, where: Offset) =
        scene.sendPointerEvent(type, where, timeMillis = now / 1_000_000L)

    private fun at(x: Float, y: Float) = Offset(x * w, y * h)
    fun tap(x: Float, y: Float) { pointer(PointerEventType.Press, at(x, y)); wait(48); pointer(PointerEventType.Release, at(x, y)); wait(64) }
    fun drag(x0: Float, y0: Float, x1: Float, y1: Float, ms: Int = 320, hold: (() -> Unit)? = null) {
        pointer(PointerEventType.Press, at(x0, y0)); wait(32); val n = ms / 16
        for (i in 1..n) { pointer(PointerEventType.Move, at(x0 + (x1 - x0) * i / n, y0 + (y1 - y0) * i / n)); wait(16) }
        hold?.invoke(); pointer(PointerEventType.Release, at(x1, y1)); wait(64)
    }
    fun press(x: Float, y: Float) = pointer(PointerEventType.Press, at(x, y))
    fun move(x: Float, y: Float) = pointer(PointerEventType.Move, at(x, y))
    fun release(x: Float, y: Float) = pointer(PointerEventType.Release, at(x, y))

    fun descriptionCentre(prefix: String): Offset? {
        val key = androidx.compose.ui.semantics.SemanticsProperties.ContentDescription
        fun find(node: androidx.compose.ui.semantics.SemanticsNode): Offset? {
            if (node.config.contains(key) && node.config[key].any { it.startsWith(prefix) }) return node.boundsInRoot.center
            return node.children.firstNotNullOfOrNull { find(it) }
        }
        return newGameOwners(scene).firstNotNullOfOrNull { find(it.unmergedRootSemanticsNode) }
    }

    fun textCentre(text: String): Offset? {
        val key = androidx.compose.ui.semantics.SemanticsProperties.Text
        fun find(node: androidx.compose.ui.semantics.SemanticsNode): Offset? {
            if (node.config.contains(key) && node.config[key].any { it.text == text }) return node.boundsInRoot.center
            return node.children.firstNotNullOfOrNull { find(it) }
        }
        return newGameOwners(scene).firstNotNullOfOrNull { find(it.unmergedRootSemanticsNode) }
    }

    /** Inspect a live frame even when the optional screenshot directory is disabled. */
    fun inspectFrame(check: (org.jetbrains.skia.Bitmap) -> Unit) {
        frame().use { image ->
            org.jetbrains.skia.Bitmap.makeFromImage(image).use(check)
        }
    }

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
