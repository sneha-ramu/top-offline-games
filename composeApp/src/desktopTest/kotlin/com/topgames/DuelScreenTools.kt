package com.topgames

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect

/** Where the board whose description starts with [label] lies on the pretend screen, in pixels. */
fun GameScreen.duelBoard(label: String): Rect {
    val f = GameScreen::class.java.getDeclaredField("scene"); f.isAccessible = true
    return (f.get(this) as ImageComposeScene).semanticsOwnersCompat(label)
}
/** The size of the pretend screen in pixels. */
fun GameScreen.duelSize(): Pair<Int, Int> {
    val w = GameScreen::class.java.getDeclaredField("w").also { it.isAccessible = true }.getInt(this); val h = GameScreen::class.java.getDeclaredField("h").also { it.isAccessible = true }.getInt(this)
    return w to h
}
/** Taps a place given in pixels. */
fun GameScreen.duelTap(p: Offset) { val (w, h) = duelSize(); tap(p.x / w, p.y / h) }
fun GameScreen.duelDrag(a: Offset, b: Offset, ms: Int = 320) { val (w, h) = duelSize(); drag(a.x / w, a.y / h, b.x / w, b.y / h, ms) }

/** Where the words [text] are shown on the pretend screen (any text node containing them), in pixels. */
fun GameScreen.duelText(text: String): androidx.compose.ui.geometry.Rect {
    val f = GameScreen::class.java.getDeclaredField("scene"); f.isAccessible = true
    val owners = duelOwners(f.get(this)!!)
    fun walk(n: androidx.compose.ui.semantics.SemanticsNode): androidx.compose.ui.geometry.Rect? {
        val c = n.config; val words = if (c.contains(androidx.compose.ui.semantics.SemanticsProperties.Text)) c[androidx.compose.ui.semantics.SemanticsProperties.Text].map { it.text } else emptyList()
        if (words.any { text in it }) return n.boundsInRoot
        return n.children.firstNotNullOfOrNull { walk(it) }
    }
    return owners.firstNotNullOfOrNull { walk(it.unmergedRootSemanticsNode) } ?: error("No text $text")
}
private fun duelOwners(root: Any): List<androidx.compose.ui.semantics.SemanticsOwner> {
    val seen = java.util.Collections.newSetFromMap(java.util.IdentityHashMap<Any, Boolean>()); val out = mutableListOf<androidx.compose.ui.semantics.SemanticsOwner>()
    val queue = ArrayDeque<Pair<Any, Int>>().apply { add(root to 0) }
    while (queue.isNotEmpty()) {
        val (o, depth) = queue.removeFirst()
        if (!seen.add(o) || depth > 7) continue
        if (o is androidx.compose.ui.semantics.SemanticsOwner) { out += o; continue }
        if (!o.javaClass.name.startsWith("androidx.compose.ui")) { if (o is Iterable<*>) o.forEach { if (it != null) queue.add(it to depth + 1) }; continue }
        var k: Class<*>? = o.javaClass
        while (k != null && k != Any::class.java) { for (fl in k.declaredFields) { if (fl.type.isPrimitive || java.lang.reflect.Modifier.isStatic(fl.modifiers)) continue; runCatching { fl.isAccessible = true; fl.get(o) }.getOrNull()?.let { queue.add(it to depth + 1) } }; k = k.superclass }
    }
    return out
}
/** Taps the middle of the words [text]. */
fun GameScreen.duelTapText(text: String) { val r = duelText(text); duelTap(r.center) }
