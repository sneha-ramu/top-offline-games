package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

/** A song to play along with: each note is one of the eight keys, 0 for the low C up to 7 for the high C. */
class TotPianoSong(val name: String, val picture: Int, val notes: IntArray, val phrases: IntArray)

@Serializable
data class TotPianoState(
    val level: Int,
    val endless: Boolean = false,
    val pace: Int = 1,
    val song: Int = 0,
    /** The note to play next. */
    val at: Int = 0,
    /** Free play: no song, every key just sings. */
    val free: Boolean = false,
    /** Keys sing with the animals' own voices instead of piano notes. */
    val voices: Boolean = false,
    val done: Int = 0,
    val played: Int = 0,
    val recent: List<Int> = emptyList(),
    val seed: Int = 1
) {
    val isUsable get() = song in TotPiano.Songs.indices && at in 0..TotPiano.Songs[song].notes.size && pace in 0..2
}

object TotPiano {
    const val KEYS = 8
    /** The midi note of each key: C major from middle C. */
    val Midi = intArrayOf(60, 62, 64, 65, 67, 69, 71, 72)
    /** The animal living on each key. */
    val Animals = intArrayOf(0, 2, 4, 6, 3, 5, 9, 15)
    /** The pictures songs are shown by, drawn by the screen: star, sheep, bun, boat, bridge, cow, bell, sun. */
    const val PIC_STAR = 0; const val PIC_SHEEP = 1; const val PIC_BUN = 2; const val PIC_BOAT = 3; const val PIC_BRIDGE = 4; const val PIC_COW = 5; const val PIC_BELL = 6; const val PIC_SUN = 7

    private fun n(s: String) = s.split(' ').filter { it.isNotEmpty() }.map { "CDEFGABc".indexOf(it[0]).also { k -> require(k >= 0) { it } } }.toIntArray()
    private fun song(name: String, pic: Int, vararg phrases: String): TotPianoSong {
        val parts = phrases.map { n(it) }; val ends = IntArray(parts.size); var sum = 0
        for ((i, p) in parts.withIndex()) { sum += p.size; ends[i] = sum }
        return TotPianoSong(name, pic, parts.flatMap { it.toList() }.toIntArray(), ends)
    }

    /** Old songs everybody knows, all in C so they fit on eight white keys. Shortest first. */
    val Songs: List<TotPianoSong> = listOf(
        song("Hot cross buns", PIC_BUN, "E D C", "E D C", "C C C C D D D D", "E D C"),
        song("Mary had a little lamb", PIC_SHEEP, "E D C D E E E", "D D D", "E G G", "E D C D E E E E", "D D E D C"),
        song("Twinkle twinkle little star", PIC_STAR, "C C G G A A G", "F F E E D D C", "G G F F E E D", "G G F F E E D", "C C G G A A G", "F F E E D D C"),
        song("Row, row, row your boat", PIC_BOAT, "C C C D E", "E D E F G", "c c c G G G E E E C C C", "G F E D C"),
        song("London Bridge", PIC_BRIDGE, "G A G F E F G", "D E F", "E F G", "G A G F E F G", "D G E C"),
        song("Old MacDonald", PIC_COW, "C C C G A A G", "E E D D C", "G C C C G A A G", "E E D D C"),
        song("Jingle bells", PIC_BELL, "E E E", "E E E", "E G C D E", "F F F F F E E E", "E D D E D G"),
        song("Ode to joy", PIC_SUN, "E E F G G F E D", "C C D E E D D", "E E F G G F E D", "C C D E D C C")
    )

    fun songFor(level: Int) = practiceIndex(level, Songs.size, 101)
    /** Songs for each pace in Endless: short ones, any, or the long ones. */
    fun songsFor(pace: Int) = when (pace) { 0 -> listOf(0, 1, 3, 4); 1 -> Songs.indices.toList(); else -> listOf(2, 5, 6, 7) }

    fun new(level: Int, endless: Boolean = false, seed: Int = 1, pace: Int = 1, done: Int = 0, recent: List<Int> = emptyList(), voices: Boolean = false): TotPianoState {
        val pool = songsFor(pace); val song = if (endless) (pool.filter { it !in recent.takeLast(2) }.ifEmpty { pool }).let { it[Random(seed).nextInt(it.size)] } else songFor(level)
        return TotPianoState(level, endless, pace, song, 0, false, voices, done, 0, (recent + song).takeLast(4), seed)
    }

    fun finished(s: TotPianoState) = !s.free && s.at >= Songs[s.song].notes.size
    fun nextKey(s: TotPianoState) = if (s.free || finished(s)) -1 else Songs[s.song].notes[s.at]
    fun progress(s: TotPianoState) = s.at / Songs[s.song].notes.size.toFloat()
    /** Which phrase the song is in, and how many there are. */
    fun phrase(s: TotPianoState): Pair<Int, Int> { val p = Songs[s.song].phrases; return (p.indexOfFirst { s.at < it }.let { if (it < 0) p.size else it + 1 }) to p.size }
    fun phraseEnded(s: TotPianoState) = s.at > 0 && s.at in Songs[s.song].phrases

    /** A key pressed: always plays; in a song only the glowing key moves it on. Returns the new state and whether it was the right key. */
    fun press(s: TotPianoState, key: Int): Pair<TotPianoState, Boolean> {
        if (key !in 0 until KEYS) return s to false
        val n = s.copy(played = s.played + 1)
        if (s.free || finished(s)) return n to false
        return if (Songs[s.song].notes[s.at] == key) n.copy(at = s.at + 1) to true else n to false
    }

    fun hint(s: TotPianoState): String? = if (s.free) "Free play: tap any key and the animals sing. Pick a song picture to play along." else if (finished(s)) null else "Tap the glowing key with the bouncing ball on it."

    /** Endless: the next song. */
    fun next(s: TotPianoState, seed: Int) = new(s.level, true, seed, s.pace, s.done + 1, s.recent, s.voices)

    /** Starts [song] from the beginning, in a level or Endless, or out of free play. */
    fun pick(s: TotPianoState, song: Int) = if (song in Songs.indices) s.copy(song = song, at = 0, free = false) else s
}
