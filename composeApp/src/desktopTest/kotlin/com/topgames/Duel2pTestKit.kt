package com.topgames

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.scene.ComposeScenePointer
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsOwner
import androidx.compose.ui.semantics.SemanticsProperties
import com.topgames.core.LocalVaultStorage
import com.topgames.core.TopGamesStore
import com.topgames.core.VaultGame
import com.topgames.ui.games.setFriends

// Helpers for the two-player tests of cricket, penalties, five-a-side, kabaddi, kites and gin rummy.
// They work on a GameScreen or a SportScreen alike.

/** One of the pretend screens, seen from the outside. */
class Duel2pScreen(private val screen: Any) {
    private fun field(name: String) = screen.javaClass.getDeclaredField(name).also { it.isAccessible = true }
    val scene get() = field("scene").get(screen) as ImageComposeScene
    val w get() = field("w").getInt(screen); val h get() = field("h").getInt(screen)
    val store get() = screen.javaClass.getMethod("getStore").invoke(screen) as TopGamesStore
    val game get() = screen.javaClass.getMethod("getGame").invoke(screen) as VaultGame
    fun wait(ms: Int) { screen.javaClass.getMethod("wait", Int::class.javaPrimitiveType).invoke(screen, ms) }
    fun tap(x: Float, y: Float) { screen.javaClass.getMethod("tap", Float::class.javaPrimitiveType, Float::class.javaPrimitiveType).invoke(screen, x, y) }

    /** Switches the open game to two players, first putting [save] where the two-player game is kept. */
    fun friends(save: String? = null) {
        // The game switches over at the next frame and then reads the saved game, so the save goes in first.
        store.setFriends(game.id, true)
        if (save != null) LocalVaultStorage().saveSlot(store.saveSlotFor("${game.id}__friends"), save)
        wait(800)
    }
    /** The two-player game as saved now. */
    fun saved(): String? = store.loadGameJson(store.saveSlotFor("${game.id}__friends"))

    /** Several fingers at once: each is (id, x, y) as parts of the screen; [down] are the ones touching. */
    @OptIn(ExperimentalComposeUiApi::class, androidx.compose.ui.InternalComposeUiApi::class)
    fun fingers(type: PointerEventType, list: List<Triple<Long, Float, Float>>, down: Set<Long> = list.map { it.first }.toSet()) {
        scene.sendPointerEvent(type, list.map { (id, x, y) -> ComposeScenePointer(PointerId(id), Offset(x * w, y * h), id in down, PointerType.Touch) })
    }
    /** Two fingers drag at the same time, from [a0] to [a1] and from [b0] to [b1], over [ms]; [during] runs half way. */
    fun twoDrags(a0: Pair<Float, Float>, a1: Pair<Float, Float>, b0: Pair<Float, Float>, b1: Pair<Float, Float>, ms: Int = 900, during: (() -> Unit)? = null) {
        fun at(p0: Pair<Float, Float>, p1: Pair<Float, Float>, k: Float) = (p0.first + (p1.first - p0.first) * k) to (p0.second + (p1.second - p0.second) * k)
        fingers(PointerEventType.Press, listOf(Triple(1L, a0.first, a0.second))); wait(32)
        fingers(PointerEventType.Press, listOf(Triple(1L, a0.first, a0.second), Triple(2L, b0.first, b0.second))); wait(32)
        val n = (ms / 48).coerceAtLeast(2)
        for (i in 1..n) { val k = i / n.toFloat(); val a = at(a0, a1, k); val b = at(b0, b1, k); fingers(PointerEventType.Move, listOf(Triple(1L, a.first, a.second), Triple(2L, b.first, b.second))); wait(48); if (i == n / 2) during?.invoke() }
        fingers(PointerEventType.Release, listOf(Triple(1L, a1.first, a1.second), Triple(2L, b1.first, b1.second)), setOf(2L)); wait(32)
        fingers(PointerEventType.Release, listOf(Triple(2L, b1.first, b1.second)), emptySet()); wait(64)
    }
    /** Holds a finger at a place without letting go; [id] tells fingers apart. */
    fun hold(id: Long, x: Float, y: Float, others: List<Triple<Long, Float, Float>> = emptyList()) = fingers(PointerEventType.Press, others + Triple(id, x, y))

    /** Where the words [text] are shown (or, with [exact], words that are just [text]), in pixels, or null. */
    fun textAt(text: String, exact: Boolean = false): Rect? {
        fun walk(n: SemanticsNode): Rect? {
            val c = n.config; val words = if (c.contains(SemanticsProperties.Text)) c[SemanticsProperties.Text].map { it.text } else emptyList()
            if (words.any { if (exact) it == text else text in it }) return n.boundsInRoot
            return n.children.firstNotNullOfOrNull { walk(it) }
        }
        return owners(scene).firstNotNullOfOrNull { walk(it.unmergedRootSemanticsNode) }
    }
    /** Taps the middle of the words [text]. */
    fun tapText(text: String, exact: Boolean = false) { val r = textAt(text, exact) ?: error("No text $text"); tap(r.center.x / w, r.center.y / h) }

    private fun owners(root: Any): List<SemanticsOwner> {
        val seen = java.util.Collections.newSetFromMap(java.util.IdentityHashMap<Any, Boolean>()); val out = mutableListOf<SemanticsOwner>()
        val queue = ArrayDeque<Pair<Any, Int>>().apply { add(root to 0) }
        while (queue.isNotEmpty()) {
            val (o, depth) = queue.removeFirst()
            if (!seen.add(o) || depth > 7) continue
            if (o is SemanticsOwner) { out += o; continue }
            if (!o.javaClass.name.startsWith("androidx.compose.ui")) { if (o is Iterable<*>) o.forEach { if (it != null) queue.add(it to depth + 1) }; continue }
            var k: Class<*>? = o.javaClass
            while (k != null && k != Any::class.java) { for (fl in k.declaredFields) { if (fl.type.isPrimitive || java.lang.reflect.Modifier.isStatic(fl.modifiers)) continue; runCatching { fl.isAccessible = true; fl.get(o) }.getOrNull()?.let { queue.add(it to depth + 1) } }; k = k.superclass }
        }
        return out
    }
}
