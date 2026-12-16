package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/**
 * Piano Rhythm: keys fall down four lanes and each one plays the next note of a real old tune. A key that is missed does not
 * end anything: the song waits at that key until it is played. All tunes are old enough to belong to everybody.
 */
@Serializable data class PianoState(
    val level: Int = 1, val endless: Boolean = false, val seed: Int = 1, val song: Int = 0, val free: Boolean = false, val round: Int = 0,
    val played: Int = 0, val perfect: Int = 0, val good: Int = 0, val waits: Int = 0, val slips: Int = 0, val points: Int = 0, val combo: Int = 0, val longest: Int = 0
) { val isUsable get() = level >= 1 && song in Piano.Songs.indices && played >= 0 && round >= 0 && points >= 0 }

/** [tune] and [bass]: a note and its length in small steps, "r" rests. [rate] steps a second, [beat] steps to one key's height, [hold] steps from which a key is held. */
class PianoSong(val name: String, val by: String, val rate: Float, val beat: Int, val hold: Int, val bar: Int, val tune: String, val bass: String)
class PianoNote(val at: Float, val len: Float, val pitch: Int, val lane: Int, val long: Boolean, val bass: Int, val left: Boolean, val id: Int) { var done = false; var mark = 0; var heldTo = 0f }
enum class PianoEvent { PERFECT, GOOD, FINE, SLIP, WAIT, HELD, END }

object Piano {
    private fun prelude() = listOf("C4 E4 G4 C5 E5", "C4 D4 A4 D5 F5", "B3 D4 G4 D5 F5", "C4 E4 G4 C5 E5", "C4 E4 A4 E5 A5", "C4 D4 F#4 A4 D5", "B3 D4 G4 D5 G5", "B3 C4 E4 G4 C5", "A3 C4 E4 G4 C5", "D4 F#4 A4 C5 F#5", "G3 B3 D4 G4 B4").joinToString(" ") { b -> val n = b.split(" "); "${n[0]} ${n[1]} ${n[2]} ${n[3]} ${n[4]} ${n[2]} ${n[3]} ${n[4]}" } + " C4 E4 G4 C5 E5 G5 C6-4"
    private val moon = "G#3 C#4 E4 ".repeat(8) + "A3 C#4 E4 A3 C#4 E4 A3 D4 F#4 A3 D4 F#4 G#3 C4 F#4 G#3 C#4 E4 G#3 C#4 D#4 F#3 C4 D#4 E3 G#3 C#4 G#3 C#4 E4 G#3 C#4 E4 G#4-3 G#4-3 G#4-6"
    private const val JOY = "E5 E5 F5 G5 G5 F5 E5 D5 C5 C5 D5 E5 "
    val Songs = listOf(
        PianoSong("Twinkle, Twinkle", "Old French tune", 4.2f, 2, 8, 8, "C5 C5 G5 G5 A5 A5 G5-4 F5 F5 E5 E5 D5 D5 C5-4 G5 G5 F5 F5 E5 E5 D5-4 G5 G5 F5 F5 E5 E5 D5-4 C5 C5 G5 G5 A5 A5 G5-4 F5 F5 E5 E5 D5 D5 C5-8", "C-8 F-4 C-4 F-4 C-4 G-4 C-4 C-4 F-4 C-4 G-4 C-4 F-4 C-4 G-4 C-8 F-4 C-4 F-4 C-4 G-4 C-4"),
        PianoSong("Mary Had a Little Lamb", "Lowell Mason", 4.4f, 2, 8, 8, "E5 D5 C5 D5 E5 E5 E5-4 D5 D5 D5-4 E5 G5 G5-4 E5 D5 C5 D5 E5 E5 E5 E5 D5 D5 E5 D5 C5-8", "C-8 C-8 G-8 C-8 C-8 C-8 G-8 C-8"),
        PianoSong("Brother John", "Old French tune", 4.6f, 2, 8, 8, "C5 D5 E5 C5 C5 D5 E5 C5 E5 F5 G5-4 E5 F5 G5-4 G5-1 A5-1 G5-1 F5-1 E5 C5 G5-1 A5-1 G5-1 F5-1 E5 C5 C5 G4 C5-4 C5 G4 C5-8", "C-8 C-8 C-8 C-8 C-8 C-8 G-4 C-4 G-4 C-4"),
        PianoSong("Ode to Joy", "Ludwig van Beethoven", 4.8f, 2, 8, 8, JOY + "E5-3 D5-1 D5-4 " + JOY + "D5-3 C5-1 C5-4 D5 D5 E5 C5 D5 E5-1 F5-1 E5 C5 D5 E5-1 F5-1 E5 D5 C5 D5 G4-4 " + JOY + "D5-3 C5-1 C5-8", "C-8 G-8 C-8 G-8 C-8 G-8 C-4 G-4 C-8 G-8 G-8 E-8 A-4 G-4 C-8 G-8 C-4 G-4 C-8"),
        PianoSong("Cradle Song", "Johannes Brahms", 3.6f, 2, 4, 6, "E4-1 E4-1 G4-4 E4-1 E4-1 G4-4 E4-1 G4-1 C5 B4-3 A4-1 A4 G4 D4-1 E4-1 F4 D4 D4-1 E4-1 F4-4 D4-1 F4-1 B4-1 A4-1 G4 B4 C5-4 C4-1 C4-1 C5-4 A4-1 F4-1 G4-4 E4-1 C4-1 F4 G4 A4 G4-4 C4-1 C4-1 C5-4 A4-1 F4-1 G4-4 E4-1 C4-1 F4 E4 D4 C4-6", "r-2 C-6 C-6 F-6 C-6 G-6 G-6 G-6 C-6 F-6 C-6 F-6 C-6 F-6 C-6 G-6 C-6"),
        PianoSong("Jingle Bells", "James Lord Pierpont", 5.6f, 2, 8, 8, "E5 E5 E5-4 E5 E5 E5-4 E5 G5 C5-3 D5-1 E5-8 F5 F5 F5-3 F5-1 F5 E5 E5 E5-1 E5-1 E5 D5 D5 E5 D5-4 G5-4 E5 E5 E5-4 E5 E5 E5-4 E5 G5 C5-3 D5-1 E5-8 F5 F5 F5-3 F5-1 F5 E5 E5 E5-1 E5-1 G5 G5 F5 D5 C5-8", "C-8 C-8 C-8 C-8 F-8 C-8 D-8 G-8 C-8 C-8 C-8 C-8 F-8 C-8 G-8 C-8"),
        PianoSong("Amazing Grace", "Old hymn tune", 3.9f, 2, 4, 6, "D4 G4-4 B4-1 G4-1 B4-4 A4 G4-4 E4 D4-4 D4 G4-4 B4-1 G4-1 B4-4 A4 D5-6 r-4 B4 D5-4 B4-1 G4-1 B4-4 A4 G4-4 E4 D4-4 D4 G4-4 B4-1 G4-1 B4-4 A4 G4-6", "r-2 G-6 G-6 C-6 G-6 G-6 G-6 D-6 D-6 G-6 G-6 C-6 G-6 G-6 D-6 G-6"),
        PianoSong("Minuet in G", "From Bach's notebook", 5.2f, 2, 6, 6, "D5 G4-1 A4-1 B4-1 C5-1 D5 G4 G4 E5 C5-1 D5-1 E5-1 F#5-1 G5 G4 G4 C5 D5-1 C5-1 B4-1 A4-1 B4 C5-1 B4-1 A4-1 G4-1 F#4 G4-1 A4-1 B4-1 G4-1 A4-6 D5 G4-1 A4-1 B4-1 C5-1 D5 G4 G4 E5 C5-1 D5-1 E5-1 F#5-1 G5 G4 G4 C5 D5-1 C5-1 B4-1 A4-1 B4 C5-1 B4-1 A4-1 G4-1 A4 B4-1 A4-1 G4-1 F#4-1 G4-6", "G-6 G-6 C-6 G-6 A-6 G-6 D-6 D-6 G-6 G-6 C-6 G-6 A-6 G-6 D-6 G-6"),
        PianoSong("Auld Lang Syne", "Old Scottish tune", 4.6f, 2, 6, 8, "C4 F4-3 F4-1 F4 A4 G4-3 F4-1 G4 A4 F4-3 F4-1 A4 C5 D5-6 D5 C5-3 A4-1 A4 F4 G4-3 F4-1 G4 A4 F4-3 D4-1 D4 C4 F4-6 D5 C5-3 A4-1 A4 F4 G4-3 F4-1 G4 D5 C5-3 A4-1 A4 C5 D5-6 D5 C5-3 A4-1 A4 F4 G4-3 F4-1 G4 A4 F4-3 D4-1 D4 C4 F4-6", "r-2 F-8 C-8 F-8 A#-8 F-8 C-8 A#-4 C-4 F-8 F-8 C-8 F-8 A#-8 F-8 C-8 A#-4 C-4 F-6"),
        PianoSong("Greensleeves", "Old English tune", 3.7f, 1, 3, 6, "A4-1 C5 D5-1 E5-1 F5-1 E5-1 D5 B4-1 G4-1 A4-1 B4-1 C5 A4-1 A4-1 G#4-1 A4-1 B4 G#4-1 E4 A4-1 C5 D5-1 E5-1 F5-1 E5-1 D5 B4-1 G4-1 A4-1 B4-1 C5-1 B4-1 A4-1 G#4-1 F#4-1 G#4-1 A4-3 A4-3 G5-3 G5-1 F#5-1 E5-1 D5 B4-1 G4-1 A4-1 B4-1 C5 A4-1 A4-1 G#4-1 A4-1 B4 G#4-1 E4-3 G5-3 G5-1 F#5-1 E5-1 D5 B4-1 G4-1 A4-1 B4-1 C5-1 B4-1 A4-1 G#4-1 F#4-1 G#4-1 A4-6", "r-1 A-6 G-6 F-6 E-6 A-6 G-6 F-3 E-3 A-6 C-6 G-6 F-6 E-6 C-6 G-6 F-3 E-3 A-6"),
        PianoSong("Swan Lake", "Pyotr Tchaikovsky", 4.4f, 2, 4, 8, "E5-4 A4-1 B4-1 C5-1 D5-1 E5-3 C5-1 E5-3 C5-1 E5-3 A4-1 C5-1 A4-1 F4-1 C5-1 A4-6 D5-1 C5-1 B4-4 A4-1 B4-1 C5-1 D5-1 E5-3 C5-1 E5-3 C5-1 E5-3 A4-1 C5-1 A4-1 F4-1 C5-1 A4-8", "A-8 A-8 F-8 D-8 E-8 A-8 F-8 A-8"),
        PianoSong("Oh! Susanna", "Stephen Foster", 6.2f, 2, 6, 8, "C5-1 D5-1 E5 G5 G5-3 A5-1 G5 E5 C5-3 D5-1 E5 E5 D5 C5 D5-6 C5-1 D5-1 E5 G5 G5-3 A5-1 G5 E5 C5-3 D5-1 E5 E5 D5 D5 C5-6 r-2 F5-4 F5-4 A5 A5-4 A5 G5 G5 E5 C5 D5-6 C5-1 D5-1 E5 G5 G5-3 A5-1 G5 E5 C5-3 D5-1 E5 E5 D5 D5 C5-8", "r-2 C-8 C-8 C-8 G-8 C-8 C-8 C-4 G-4 C-8 F-8 F-8 C-8 G-8 C-8 C-8 C-4 G-4 C-8"),
        PianoSong("Canon in D", "Johann Pachelbel", 5.4f, 2, 6, 16, "F#5-4 E5-4 D5-4 C#5-4 B4-4 A4-4 B4-4 C#5-4 A5 F#5-1 G5-1 A5 F#5-1 G5-1 A5-1 A4-1 B4-1 C#5-1 D5-1 E5-1 F#5-1 G5-1 F#5 D5-1 E5-1 F#5 F#4-1 G4-1 A4-1 B4-1 A4-1 G4-1 A4-1 F#4-1 G4-1 A4-1 G4 B4-1 A4-1 G4 F#4-1 E4-1 F#4-1 E4-1 D4-1 E4-1 F#4-1 G4-1 A4-1 B4-1 G4 B4-1 A4-1 B4 C#5-1 D5-1 A4-1 B4-1 C#5-1 D5-1 E5-1 F#5-1 G5-1 A5-1 D5-8", "D-4 A-4 B-4 F#-4 G-4 D-4 G-4 A-4 D-8 A-8 B-8 F#-8 G-8 D-8 G-8 A-8 D-8"),
        PianoSong("Prelude in C", "Johann Sebastian Bach", 5.0f, 1, 4, 8, prelude(), "C-8 D-8 G-8 C-8 A-8 D-8 G-8 C-8 A-8 D-8 G-8 C-8"),
        PianoSong("A Little Night Music", "Wolfgang Amadeus Mozart", 5.2f, 2, 6, 8, "G4-3 D4-1 G4-3 D4-1 G4-1 D4-1 G4-1 B4-1 D5-4 C5-3 A4-1 C5-3 A4-1 C5-1 A4-1 F#4-1 A4-1 D4-4 G4 G4-3 B4-1 A4-1 G4-1 G4-1 F#4-1 F#4-6 A4 A4-3 C5-1 A4-1 F#4-1 A4-1 G4-1 G4-6 G4-3 D4-1 G4-3 D4-1 G4-1 D4-1 G4-1 B4-1 D5-4 C5-3 A4-1 C5-3 A4-1 C5-1 A4-1 F#4-1 A4-1 G4-8", "G-8 G-8 D-8 D-8 G-8 D-8 D-8 G-8 G-8 G-8 D-8 D-8 G-8"),
        PianoSong("Für Elise", "Ludwig van Beethoven", 5.2f, 1, 3, 6, "E5 D#5 E5 D#5 E5 B4 D5 C5 A4-3 C4 E4 A4 B4-3 E4 G#4 B4 C5-3 E4 E5 D#5 E5 D#5 E5 B4 D5 C5 A4-3 C4 E4 A4 B4-3 E4 C5 B4 A4-3 B4 C5 D5 E5-3 G4 F5 E5 D5-3 F4 E5 D5 C5-3 E4 D5 C5 B4-3 E4 E5 D#5 E5 D#5 E5 B4 D5 C5 A4-3 C4 E4 A4 B4-3 E4 C5 B4 A4-6", "r-8 A-6 E-6 A-6 r-6 A-6 E-6 A-6 C-6 G-6 A-6 E-6 r-6 A-6 E-6 A-6"),
        PianoSong("Moonlight", "Ludwig van Beethoven", 3.9f, 1, 3, 12, moon, "C#-12 B-12 A-6 F#-6 G#-6 G#-6 C#-12 C#-6"),
        PianoSong("Spring", "Antonio Vivaldi", 6.6f, 2, 6, 16, "C5 E5 E5 E5 D5-1 C5-1 G5-6 G5-1 F5-1 E5 E5 E5 D5-1 C5-1 G5-6 G5-1 F5-1 E5 F5-1 G5-1 F5 E5 D5-4 B4 C5 E5 E5 E5 D5-1 C5-1 G5-6 G5-1 F5-1 E5 E5 E5 D5-1 C5-1 G5-6 G5-1 F5-1 E5 F5-1 G5-1 F5 E5 D5 G5 C5-8", "r-2 C-8 C-8 C-8 C-8 C-4 G-4 G-8 C-8 C-8 C-8 C-8 C-4 G-4 C-8"),
        PianoSong("The Blue Danube", "Johann Strauss", 3.5f, 1, 3, 3, "C5 C5 E5 G5 G5 G5 G5 r E5 E5 r r C5 C5 E5 G5 G5 G5 G5 r F5 F5 r r B4 B4 D5 A5 A5 A5 A5 r F5 F5 r r B4 B4 D5 A5 A5 A5 A5 r E5 E5 r r C5 C5 E5 G5 C6 C6 C6 r G5 G5 r r C5 C5 E5 G5 C6 C6 C6 r A5 A5 r r D5 D5 F5 A5-3 A5-2 F#5 G5-3 C6-2 E5 E5-2 D5 A5-2 G5 C5-3", "r C-3 C-3 C-3 C-3 C-3 C-3 G-3 G-3 G-3 G-3 G-3 G-3 G-3 G-3 C-3 C-3 C-3 C-3 C-3 C-3 F-3 F-3 D-3 D-3 D-3 C-3 C-3 G-3 G-3 C-3"),
        PianoSong("Turkish March", "Wolfgang Amadeus Mozart", 7.0f, 2, 6, 8, "B4-1 A4-1 G#4-1 A4-1 C5-4 D5-1 C5-1 B4-1 C5-1 E5-4 F5-1 E5-1 D#5-1 E5-1 B5-1 A5-1 G#5-1 A5-1 B5-1 A5-1 G#5-1 A5-1 C6-4 A5 C6 B5 A5 G5 A5 B5 A5 G5 A5 B5 A5 G5 F#5 E5-4 B4-1 A4-1 G#4-1 A4-1 C5-4 D5-1 C5-1 B4-1 C5-1 E5-4 F5-1 E5-1 D#5-1 E5-1 B5-1 A5-1 G#5-1 A5-1 B5-1 A5-1 G#5-1 A5-1 C6-4 A5 B5 C6 B5 A5 G#5 A5 E5 F5 D5 C5-4 B4-4 A4-8", "r-4 A-8 A-8 A-8 A-8 E-8 E-8 B-8 E-8 A-8 A-8 A-8 A-8 A-8 F-4 D-4 E-8 A-8"),
        PianoSong("The Mountain King", "Edvard Grieg", 5.2f, 1, 4, 8, "A4 B4 C5 D5 E5 C5 E5-2 D#5 B4 D#5-2 D5 A#4 D5-2 A4 B4 C5 D5 E5 C5 E5 A5 G5 E5 C5 E5 G5-4 A4 B4 C5 D5 E5 C5 E5-2 D#5 B4 D#5-2 D5 A#4 D5-2 A4 B4 C5 D5 E5 C5 E5 A5 G5 E5 C5 E5 G5-4 E5 F#5 G#5 A5 B5 G#5 B5-2 C6 G#5 C6-2 B5 G#5 B5-2 E5 F#5 G#5 A5 B5 G#5 B5-2 C6 G#5 C6-2 B5-4 A4 B4 C5 D5 E5 C5 E5 A5 G5 E5 C5 E5 A5-4", "A-4 E-4 B-4 A#-4 A-4 E-4 C-4 C-4 A-4 E-4 B-4 A#-4 A-4 E-4 C-4 C-4 E-4 B-4 E-4 B-4 E-4 B-4 E-4 E-4 A-4 E-4 C-4 A-4"),
        PianoSong("Can-can", "Jacques Offenbach", 6.4f, 1, 4, 8, "C5-4 D5 F5 E5 D5 G5-2 G5-2 G5 A5 E5 F5 D5-2 D5-2 D5 F5 E5 D5 C5 C6 B5 A5 G5 F5 E5 D5 C5-4 D5 F5 E5 D5 G5-2 G5-2 G5 A5 E5 F5 D5-2 D5-2 D5 F5 E5 D5 C5 G5 D5 E5 C5-4", "C-4 G-4 C-4 C-4 G-4 G-4 C-4 G-4 C-4 G-4 C-4 C-4 G-4 G-4 C-4 C-4")
    )
    private val Names = mapOf('C' to 0, 'D' to 2, 'E' to 4, 'F' to 5, 'G' to 7, 'A' to 9, 'B' to 11)
    /** Notes without a length last one full key, so short pieces stay easy to read above. */
    private fun read(s: String, usual: Int, bass: Boolean): List<Pair<Int, Int>> = s.trim().split(Regex("\\s+")).map { t ->
        val n = t.substringBefore('-'); val len = t.substringAfter('-', "").toIntOrNull() ?: usual; if (n == "r") -1 to len else { val sharp = if ('#' in n) 1 else 0; (if (bass) 48 else 12 * (n.last().digitToInt() + 1)) + Names.getValue(n[0]) + sharp to len } }

    const val LOW = 48; const val HIGH = 84

    /** Lays the tune on four lanes: it climbs to the right and falls to the left, and quick repeats change hands. With [hands] the low notes get keys of their own. */
    fun notes(song: PianoSong, hands: Boolean): List<PianoNote> {
        val out = ArrayList<PianoNote>(); val low = HashMap<Int, Int>(); var t = 0; for ((p, l) in read(song.bass, song.bar, true)) { if (p >= 0) low[t] = p; t += l }
        t = 0; var lane = 1; var last = -1; var lastAt = -9; var id = 0; var run = 0
        for ((p, l) in read(song.tune, song.beat, false)) {
            if (p >= 0) {
                val quick = t - lastAt < song.beat * 2
                if (last >= 0) { val d = p - last; val jump = if (abs(d) > 7) 3 else if (abs(d) > 3) 2 else 1; var next = lane + (if (d > 0) jump else if (d < 0) -jump else if (quick) (if (run % 2 == 0) 1 else -1) else 0); if (next > 3) next = if (lane == 3) (if (d == 0) 2 else 3 - jump).coerceAtLeast(0) else 3; if (next < 0) next = if (lane == 0) (if (d == 0) 1 else jump).coerceAtMost(3) else 0; if (next == lane && quick) next = if (lane < 2) lane + 1 else lane - 1; run = if (d == 0) run + 1 else 0; lane = next }
                val b = low[t] ?: -1; out += PianoNote(t.toFloat(), l.toFloat(), p, lane, l >= song.hold, if (hands) -1 else b, false, id++)
                if (hands && b >= 0) out += PianoNote(t.toFloat(), song.beat.toFloat(), b, if (lane >= 2) 0 else 3, false, -1, true, id++)
                last = p; lastAt = t
            }
            t += l
        }
        // A low key makes room for a tune key that follows in the same lane.
        if (hands) for (i in out.indices) { val n = out[i]; if (n.left) { val after = out.firstOrNull { it.lane == n.lane && it.at > n.at } ?: continue; if (after.at - n.at < n.len) out[i] = PianoNote(n.at, after.at - n.at, n.pitch, n.lane, false, -1, true, n.id) } }
        return out
    }
    fun long(song: PianoSong) = read(song.tune, song.beat, false).sumOf { it.second }.toFloat()

    fun songOf(level: Int) = (level - 1) % Songs.size
    fun round(level: Int) = (level - 1) / Songs.size
    fun hands(s: PianoState) = !s.free && (if (s.endless) s.round >= 8 else s.level > Songs.size)
    fun pace(s: PianoState) = if (s.free) .95f else if (s.endless) min(1.45f, .85f + s.round * .03f) else min(1.5f, .84f + round(s.level) * .10f + songOf(s.level) * .008f)
    fun new(level: Int, endless: Boolean, seed: Int) = PianoState(level, endless, seed, if (endless) medley(seed, 0) else songOf(level))
    /** Every song comes once before any comes again. */
    fun medley(seed: Int, n: Int): Int { val order = Songs.indices.shuffled(Random(seed * 13 + n / Songs.size)); return order[n % Songs.size] }
    fun next(s: PianoState) = s.copy(song = medley(s.seed, s.round + 1), round = s.round + 1, played = 0, perfect = 0, good = 0, waits = 0, slips = 0)
    fun stars(s: PianoState, notes: Int): Int { val k = (s.perfect + s.good * .7f - s.slips * .5f) / max(1, notes); return if (s.waits <= notes * .06f && k > .62f) 3 else if (s.waits <= notes * .2f && k > .34f) 2 else 1 }
}

/** One song being played. [pos] is where the music is, in steps; a key belongs on the line when pos == its [PianoNote.at]. */
class PianoRun(val start: PianoState) {
    val song = Piano.Songs[start.song]; val notes = Piano.notes(song, Piano.hands(start)); val long = Piano.long(song)
    var pos = 0f; private set
    var next = start.played.coerceIn(0, notes.size - 1); private set
    var waiting = false; private set
    var done = false; private set
    var perfect = start.perfect; private set
    var good = start.good; private set
    var waits = start.waits; private set
    var slips = start.slips; private set
    var points = start.points; private set
    var combo = start.combo; private set
    var longest = start.longest; private set
    val held = arrayOfNulls<PianoNote>(4)
    class Happening(val event: PianoEvent, val note: PianoNote?, val lane: Int)
    val events = ArrayList<Happening>()
    private val pace = Piano.pace(start)
    init { for (i in 0 until next) notes[i].done = true; pos = notes[next].at - song.beat * 3.4f }

    val rate get() = song.rate * pace * (1f + .08f * (pos / long).coerceIn(0f, 1f))
    val progress get() = (next + notes.drop(next).count { it.done }).toFloat() / notes.size
    val played get() = next

    fun step(dt: Float) {
        if (done) return
        val first = notes.getOrNull(next)
        if (first != null && pos >= first.at + min(rate * .26f, song.beat * .34f)) { if (!waiting) { waiting = true; waits++; combo = 0; events += Happening(PianoEvent.WAIT, first, first.lane) }; return }
        waiting = false; pos += rate * dt
        for (l in 0..3) held[l]?.let { n -> n.heldTo = min(n.len, pos - n.at + 0f).coerceAtLeast(n.heldTo); if (pos >= n.at + n.len - song.beat * .3f) { points += 2; events += Happening(PianoEvent.HELD, n, l); held[l] = null } }
        if (next >= notes.size && pos > notes.last().at + max(notes.last().len * .8f, rate * .9f)) { done = true; events += Happening(PianoEvent.END, null, 0) }
    }

    /** A finger comes down in a lane. The key that is next may be played as soon as it is near the line. */
    fun tap(lane: Int): PianoNote? {
        if (done) return null; val first = notes.getOrNull(next) ?: return null
        var n: PianoNote? = null; for (i in next until min(notes.size, next + 4)) { val q = notes[i]; if (!q.done && q.lane == lane && q.at <= first.at + .01f) { n = q; break } }
        val near = song.beat * 1.9f
        if (n == null || n.at - pos > near) { // A touch far from any key does no harm; one beside the right key costs the streak.
            if (first.at - pos < song.beat * .8f) { slips++; combo = 0 }; events += Happening(PianoEvent.SLIP, null, lane); return null }
        val off = abs(n.at - pos) / rate; n.done = true; combo++; longest = max(longest, combo); n.mark = if (off < .085f) 3 else if (off < .17f) 2 else 1
        if (n.mark == 3) perfect++ else if (n.mark == 2) good++
        points += n.mark + min(5, combo / 10); if (n.long) held[lane] = n
        while (next < notes.size && notes[next].done) next++
        events += Happening(if (n.mark == 3) PianoEvent.PERFECT else if (n.mark == 2) PianoEvent.GOOD else PianoEvent.FINE, n, lane); return n
    }
    fun lift(lane: Int) { held[lane] = null }
    fun toState() = start.copy(played = min(next, notes.size - 1), perfect = perfect, good = good, waits = waits, slips = slips, points = points, combo = combo, longest = longest)
}
