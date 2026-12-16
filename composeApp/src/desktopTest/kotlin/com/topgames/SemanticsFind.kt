package com.topgames

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsOwner
import androidx.compose.ui.semantics.SemanticsProperties

/** Finds a node whose description starts with [label]; ImageComposeScene keeps its owners internal, so they are read by reflection. */
fun ImageComposeScene.semanticsOwnersCompat(label: String = "Sugar Pop board"): Rect {
    val owners = findOwners(this)
    fun walk(n: SemanticsNode): Rect? {
        val d = n.config.getOrNullCompat()
        if (d.any { it.startsWith(label) }) return n.boundsInRoot
        return n.children.firstNotNullOfOrNull { walk(it) }
    }
    return owners.firstNotNullOfOrNull { walk(it.unmergedRootSemanticsNode) } ?: error("No node labelled $label in ${owners.size} owners")
}

private fun androidx.compose.ui.semantics.SemanticsConfiguration.getOrNullCompat(): List<String> =
    if (contains(SemanticsProperties.ContentDescription)) get(SemanticsProperties.ContentDescription) else emptyList()

private fun findOwners(root: Any): List<SemanticsOwner> {
    val seen = java.util.Collections.newSetFromMap(java.util.IdentityHashMap<Any, Boolean>())
    val out = mutableListOf<SemanticsOwner>()
    val queue = ArrayDeque<Pair<Any, Int>>().apply { add(root to 0) }
    while (queue.isNotEmpty() && out.isEmpty()) {
        val (o, depth) = queue.removeFirst()
        if (!seen.add(o) || depth > 7) continue
        if (o is SemanticsOwner) { out += o; continue }
        if (!o.javaClass.name.startsWith("androidx.compose.ui")) { if (o is Iterable<*>) o.forEach { if (it != null) queue.add(it to depth + 1) }; continue }
        var k: Class<*>? = o.javaClass
        while (k != null && k != Any::class.java) {
            for (f in k.declaredFields) {
                if (f.type.isPrimitive || java.lang.reflect.Modifier.isStatic(f.modifiers)) continue
                runCatching { f.isAccessible = true; f.get(o) }.getOrNull()?.let { queue.add(it to depth + 1) }
            }
            k = k.superclass
        }
    }
    return out
}
