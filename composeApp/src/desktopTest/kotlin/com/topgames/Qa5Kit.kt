package com.topgames

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsOwner
import androidx.compose.ui.semantics.SemanticsProperties
import com.topgames.core.VaultGame
import com.topgames.core.VaultScreen
import java.io.File

/**
 * The fifth QA pass: opens a game on the pretend screen, plays its levels the way a player would, takes pictures into
 * SHOTS/<folder>, and writes what it saw (goal lines, levels reached, results, saves) to SHOTS/<folder>/notes.txt.
 */
class Qa5(val folder: String, val game: VaultGame) : AutoCloseable {
    private val dir: File? = System.getenv("SHOTS")?.let { File(it, folder).apply { mkdirs() } }
    private val notes = StringBuilder()
    val problems = ArrayList<String>()

    fun note(s: String) { notes.appendLine(s); println("# qa5 $folder: $s") }
    fun problem(s: String) { problems += s; note("PROBLEM: $s") }

    fun open(what: String, dark: Boolean = false, w: Int = 1080, h: Int = 2340, d: Float = 2.75f, level: Int = 1, endless: Boolean = false, save: String? = null, guide: Boolean = false, keep: Boolean = false): GameScreen {
        qa5Next = Triple(w, h, d)
        return GameScreen("$folder/$what", game, dark, w, h, d, guide, level, keep, endless, save).also { qa5Info[it] = Triple(w, h, d) }
    }

    /** The way each level is looked at: light phone, dark phone, small phone, sideways at night, light phone again. */
    fun looks(level: Int): Triple<Boolean, Triple<Int, Int, Float>, String> = when ((level - 1) % 5) {
        1 -> Triple(true, Triple(1080, 2340, 2.75f), "dark")
        2 -> Triple(false, Triple(720, 1280, 2.1f), "small")
        3 -> Triple(true, Triple(2340, 1080, 2.75f), "side")
        else -> Triple(false, Triple(1080, 2340, 2.75f), "phone")
    }

    /** Opens level [level] with the look for it. */
    fun openLevel(what: String, level: Int, save: String? = null, endless: Boolean = false): GameScreen {
        val (dark, size, _) = looks(level); return open(what, dark, size.first, size.second, size.third, level, endless, save)
    }

    /** Checks the goal line at the start of a level reads "Level N" and something to do. */
    fun goal(s: GameScreen, level: Int) {
        val words = s.qa5Words(); val line = words.firstOrNull { Regex("Level $level +·").containsMatchIn(it) } ?: words.firstOrNull { it.contains("Level $level") }
        if (line != null && "·" !in line) problem("level $level: the goal line has no goal: \"$line\"")
        if (line == null) problem("level $level: no 'Level $level' goal on screen (words: ${words.take(8)})") else note("level $level goal: \"$line\"")
        val capped = words.filter { Regex("(?i)(last level|final level|of \\d+ levels|level \\d+ of \\d+)").containsMatchIn(it) }
        if (capped.isNotEmpty()) problem("level $level: words that look like a level cap: $capped")
    }

    /** One level: its start, the moment before the last move, the last move made on screen by [finish], and the result. */
    fun level(level: Int, start: String?, near: String?, finish: (GameScreen) -> Unit) {
        openLevel("l${level}_a", level, start).use { s -> s.wait(1500); s.shot("start"); goal(s, level) }
        if (near == null) return
        openLevel("l${level}_b", level, near).use { s ->
            s.wait(1200); s.shot("near"); val before = s.store.statsFor(game).currentLevel
            finish(s); var t = 0; while (s.store.state.value.activeOutcome == null && t < 9000) { s.wait(300); t += 300 }
            s.shot("end"); s.wait(1500); s.shot("result")
            val after = s.store.statsFor(game).currentLevel; val out = s.store.state.value.activeOutcome
            if (after == before + 1 && out != null) note("level $level won on screen: \"${out.title}\", ${out.stars} stars, now level $after")
            else problem("level $level not won on screen: level $before -> $after, result ${out?.kind} ${out?.title}")
            if (out != null) { s.store.advanceToNextLevel(game); s.wait(1500); s.shot("next"); goal(s, after) }
        }
    }

    /**
     * One level played on screen. Without [save] the level opens fresh and [moves] plays it from its first move; with
     * [save] a fresh start is pictured first, then the level opens at that moment (just before the end) and [moves]
     * makes the last moves. Then the result must come by itself and move the player to the next level.
     */
    fun play(level: Int, save: String? = null, waitMs: Int = 15000, moves: (GameScreen) -> Unit) {
        if (save != null) openLevel("l${level}_a", level).use { s -> s.wait(1800); s.shot("start"); goal(s, level) }
        openLevel("l$level", level, save).use { s ->
            s.wait(1500); if (save == null) { s.shot("start"); goal(s, level) } else s.shot("near")
            val before = s.store.statsFor(game).currentLevel
            runCatching { moves(s) }.onFailure { problem("level $level: playing stopped: $it ${it.stackTrace.take(4).joinToString(" < ")}") }
            var t = 0; while (s.store.state.value.activeOutcome == null && t < waitMs) { s.wait(250); t += 250 }
            s.shot("end"); s.wait(1500); s.shot("result")
            val after = s.store.statsFor(game).currentLevel; val out = s.store.state.value.activeOutcome
            if (after == before + 1 && out != null) note("level $level won on screen: \"${out.title}\", ${out.stars} stars, now level $after")
            else problem("level $level not won on screen: level $before -> $after, result ${out?.kind} ${out?.title}")
            if (out != null) { s.store.advanceToNextLevel(game); s.wait(1800); s.shot("next"); goal(s, after) }
        }
    }

    /** Endless: its first picture and that it says so. */
    fun endless(save: String? = null, dark: Boolean = false) = open("endless", dark, endless = true, save = save).use { s ->
        s.wait(1500); s.shot("start"); val words = s.qa5Words()
        val line = words.firstOrNull { it.contains("Endless") || it.contains("Free") }
        if (line == null) problem("endless: no Endless/Free words (words: ${words.take(8)})") else note("endless goal: \"$line\"")
    }

    fun guide() = open("guide", guide = true).use { s -> s.wait(1900); s.shot("p1"); s.qa5TapWords("Next"); s.wait(1900); s.shot("p2") }

    /**
     * Save and resume: plays [moves] on a fresh level [level], goes home with the back button, opens the game again and
     * checks the save is exactly as it was. Then New game must start afresh.
     */
    fun resume(level: Int = 2, save: String? = null, kept: String? = null, moves: (GameScreen) -> Unit) = open("resume", level = level, save = save).use { s ->
        s.wait(1500); moves(s); s.wait(900); s.shot("before")
        val slot = kept ?: s.store.saveSlotFor(game.id); val a = s.store.loadGameJson(slot)
        s.store.openHome(); s.wait(900)
        if (s.store.state.value.currentScreen != VaultScreen.HOME) problem("back did not go home")
        val kept = s.store.loadGameJson(slot)
        s.store.openVaultGame(game); s.wait(1500); s.shot("after"); val b = s.store.loadGameJson(slot)
        when {
            a == null -> problem("nothing was saved after playing")
            kept != a -> problem("leaving changed the save")
            b != a -> problem("reopening changed the save:\n  before $a\n  after  $b")
            else -> note("resume: the save came back exactly (${a.length} chars)")
        }
        s.store.startNewGame(game); s.wait(1500); s.shot("new"); val c = s.store.loadGameJson(slot)
        if (kept != null) note("new game: the keepsake ${if (c == a) "is kept" else "changed"} (${c?.length} chars)")
        else if (c != null && c == a) problem("New game kept the old game") else note("new game: starts afresh")
    }

    override fun close() {
        dir?.let { File(it, "notes.txt").writeText(notes.toString() + if (problems.isEmpty()) "\nno problems\n" else "\n${problems.size} problems\n") }
    }
}

val qa5Info = java.util.WeakHashMap<GameScreen, Triple<Int, Int, Float>>()
private var qa5Next = Triple(1080, 2340, 2.75f)
/** Sideways or on a computer, where the game puts its tools beside the board. */
val GameScreen.qa5Wide: Boolean get() = (qa5Info[this] ?: qa5Next).let { (w, h, d) -> w / d > 600f && w > h * 1.05f }

val GameScreen.qa5Density: Float get() = (qa5Info[this] ?: qa5Next).third

/** A key pressed and let go on the keyboard. */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class, androidx.compose.ui.InternalComposeUiApi::class)
fun GameScreen.qa5Key(k: androidx.compose.ui.input.key.Key) {
    val sc = GameScreen::class.java.getDeclaredField("scene").apply { isAccessible = true }.get(this) as ImageComposeScene
    for (t in listOf(androidx.compose.ui.input.key.KeyEventType.KeyDown, androidx.compose.ui.input.key.KeyEventType.KeyUp)) { sc.sendKeyEvent(androidx.compose.ui.input.key.KeyEvent(k, t)); wait(32) }
    wait(64)
}

/** The board (or anything else) whose description or words contain [label], in pixels. */
fun GameScreen.qa5Board(label: String): Rect = qa5Find(label) ?: error("nothing on screen says \"$label\"")

/** The game as it is saved right now. */
inline fun <reified T> GameScreen.qa5Saved(game: VaultGame): T? =
    com.topgames.ui.decodeSavedGame(store.loadGameJson(store.saveSlotFor(game.id)), kotlinx.serialization.serializer<T>())

/** A finger put down on the first point, moved through the others and lifted on the last (pixels). */
fun GameScreen.qa5Path(points: List<Offset>, steps: Int = 6) {
    val (w, h) = duelSize(); fun f(p: Offset) = p.x / w to p.y / h
    val (x0, y0) = f(points.first()); press(x0, y0); wait(32)
    for (k in 1 until points.size) for (i in 1..steps) { val p = points[k - 1] + (points[k] - points[k - 1]) * (i / steps.toFloat()); val (x, y) = f(p); move(x, y); wait(16) }
    val (x1, y1) = f(points.last()); release(x1, y1); wait(64)
}

// Private layouts of the games, reached by reflection so the pictures and the taps always agree with the game.
fun qa5Size(w: Float, h: Float): Long = (w.toRawBits().toLong() shl 32) or (h.toRawBits().toLong() and 0xffffffffL)
fun qa5Size(r: Rect): Long = qa5Size(r.width, r.height)
fun qa5Off(v: Any?): Offset { val p = v as Long; return Offset(Float.fromBits((p ushr 32).toInt()), Float.fromBits((p and 0xffffffffL).toInt())) }
fun qa5Make(cls: String, vararg args: Any?): Any {
    val c = Class.forName("com.topgames.ui.games.$cls")
    val k = c.declaredConstructors.first { it.parameterCount == args.size && it.parameterTypes.none { p -> p.name.contains("DefaultConstructorMarker") } }
    k.isAccessible = true; return k.newInstance(*args)
}
fun Any.qa5(name: String, vararg args: Any?): Any? {
    val getter = "get" + name.replaceFirstChar { it.uppercase() }
    var k: Class<*>? = javaClass
    while (k != null) {
        k.declaredMethods.firstOrNull { m -> m.parameterCount == args.size && (m.name == name || m.name.startsWith("$name-") || m.name == getter || m.name.startsWith("$getter-")) }
            ?.let { it.isAccessible = true; return it.invoke(this, *args) }
        k = k.superclass
    }
    error("no $name on ${javaClass.simpleName}")
}

/** Every word shown on the pretend screen, and every description. */
fun GameScreen.qa5Words(): List<String> {
    val out = ArrayList<String>()
    fun walk(n: SemanticsNode) {
        val c = n.config
        if (c.contains(SemanticsProperties.Text)) out += c[SemanticsProperties.Text].map { it.text }
        if (c.contains(SemanticsProperties.ContentDescription)) out += c[SemanticsProperties.ContentDescription]
        n.children.forEach { walk(it) }
    }
    qa5Owners().forEach { walk(it.unmergedRootSemanticsNode) }
    return out
}

/** Where the first text or description containing [text] is, in pixels, or null. */
fun GameScreen.qa5Find(text: String, exact: Boolean = false): Rect? {
    fun walk(n: SemanticsNode): Rect? {
        val c = n.config
        val words = (if (c.contains(SemanticsProperties.Text)) c[SemanticsProperties.Text].map { it.text } else emptyList()) +
            (if (c.contains(SemanticsProperties.ContentDescription)) c[SemanticsProperties.ContentDescription] else emptyList())
        if (words.any { if (exact) it == text else text in it }) return n.boundsInRoot
        return n.children.firstNotNullOfOrNull { walk(it) }
    }
    return qa5Owners().firstNotNullOfOrNull { walk(it.unmergedRootSemanticsNode) }
}

/** Taps the words [text] if they are on screen; tells whether they were. */
fun GameScreen.qa5TapWords(text: String, exact: Boolean = false): Boolean { val r = qa5Find(text, exact) ?: return false; duelTap(r.center); return true }

/** Taps a place on the board described as [label], given as parts (0..1) of the board. */
fun GameScreen.qa5TapBoard(label: String, x: Float, y: Float) { val r = duelBoard(label); duelTap(Offset(r.left + r.width * x, r.top + r.height * y)) }

private fun GameScreen.qa5Owners(): List<SemanticsOwner> {
    val f = GameScreen::class.java.getDeclaredField("scene"); f.isAccessible = true
    val root = f.get(this) as ImageComposeScene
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
