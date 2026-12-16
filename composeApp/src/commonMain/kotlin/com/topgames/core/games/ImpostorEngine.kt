package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

// Impostor: a pass-the-phone party game. Everyone secretly sees the same word, except the impostor, who sees only
// the category. Going round, each player says one clue aloud. Then the group votes for who they think is bluffing.
// A caught impostor still wins the round by naming the secret word.

/** One party: the players, the round being played and the running scores. */
@Serializable
data class ImpostorState(
    val players: Int = 4,
    /** 1, or 2 for big groups when chosen. */
    val impostors: Int = 1,
    /** "Any" or a category name. */
    val pick: String = "Any",
    /** Seconds for the clue round, 0 for no timer. */
    val timer: Int = 0,
    val phase: String = Impostor.SETUP,
    val category: String = "",
    val word: String = "",
    val bad: List<Int> = emptyList(),
    /** Whose turn it is to look at the phone in the pass phase. */
    val viewer: Int = 0,
    /** Who says the first clue. */
    val first: Int = 0,
    val accused: Int = -1,
    /** The impostor's guess at the word, "" before guessing. */
    val guess: String = "",
    val round: Int = 0,
    val rounds: Int = 3,
    val scores: List<Int> = List(4) { 0 },
    /** Words already played, so a party does not repeat them. */
    val used: List<String> = emptyList(),
    val seed: Int = 1,
    val level: Int = 1,
    val endless: Boolean = false,
    val settled: Boolean = false,
)

object Impostor {
    const val SETUP = "setup"; const val PASS = "pass"; const val CLUES = "clues"; const val VOTE = "vote"; const val GUESS = "guess"; const val TALLY = "tally"
    const val MIN = 3; const val MAX = 10
    val Timers = listOf(0, 60, 90, 120, 180)
    /** Each player is an animal, so nobody needs to type names. */
    val Animals = listOf("Fox", "Owl", "Bear", "Frog", "Cat", "Bunny", "Panda", "Duck", "Koala", "Lion")

    data class Category(val name: String, val words: List<String>)

    private var cache: Pair<String, List<Category>>? = null
    /** The categories from the party word list, each line "Name: word, word, ...". */
    fun categories(): List<Category> {
        val text = WordBank.text("party"); cache?.let { if (it.first === text) return it.second }
        val list = text.lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") && ':' in it }.map { l ->
            val (name, rest) = l.split(':', limit = 2); Category(name.trim(), rest.split(',').map { it.trim() }.filter { it.isNotEmpty() }.distinct())
        }.filter { it.words.size >= 6 }
        cache = text to list; return list
    }

    fun roundsFor(level: Int) = if (level <= 2) 3 else if (level <= 10) 4 else 5

    /** A new party for a level, or for Endless. Players and settings come from the last party. */
    fun party(level: Int, endless: Boolean, players: Int, impostors: Int, pick: String, timer: Int, seed: Int): ImpostorState {
        val n = players.coerceIn(MIN, MAX)
        return ImpostorState(n, impostorsFor(n, impostors), pick, timer, SETUP, rounds = if (endless) 0 else roundsFor(level), scores = List(n) { 0 }, seed = seed, level = level, endless = endless)
    }

    /** Two impostors only from six players up. */
    fun impostorsFor(players: Int, wanted: Int) = if (players >= 6) wanted.coerceIn(1, 2) else 1

    /** Changes to the party before the first round. Scores restart when the number of players changes. */
    fun settings(s: ImpostorState, players: Int = s.players, impostors: Int = s.impostors, pick: String = s.pick, timer: Int = s.timer): ImpostorState {
        val n = players.coerceIn(MIN, MAX)
        return s.copy(players = n, impostors = impostorsFor(n, impostors), pick = pick, timer = timer, scores = if (n == s.players) s.scores else List(n) { 0 })
    }

    /** Deals a round: picks the word and the impostors, then passes the phone to the first player. */
    fun deal(s: ImpostorState): ImpostorState {
        val r = Random(s.seed * 31 + s.round * 7919 + s.used.size)
        val all = categories(); val pool = all.filter { s.pick == "Any" || it.name == s.pick }.ifEmpty { all }
        val cat = pool[r.nextInt(pool.size)]
        val fresh = cat.words.filter { it !in s.used }.ifEmpty { cat.words }
        val word = fresh[r.nextInt(fresh.size)]
        val bad = (0 until s.players).shuffled(r).take(s.impostors).sorted()
        // The first clue never comes from an impostor in small groups, so they hear at least one clue first.
        val first = (0 until s.players).filter { s.players > 4 || it !in bad }.let { it[r.nextInt(it.size)] }
        return s.copy(phase = PASS, category = cat.name, word = word, bad = bad, viewer = 0, first = first, accused = -1, guess = "", used = (s.used + word).takeLast(400), settled = false)
    }

    fun isImpostor(s: ImpostorState, player: Int) = player in s.bad

    /** The viewer has seen their card: on to the next player, or to the clues once all have looked. */
    fun seen(s: ImpostorState): ImpostorState = if (s.phase != PASS) s else if (s.viewer + 1 < s.players) s.copy(viewer = s.viewer + 1) else s.copy(phase = CLUES)

    fun toVote(s: ImpostorState) = if (s.phase == CLUES) s.copy(phase = VOTE) else s

    /** The group points at [player]. A caught impostor then gets one guess at the word; otherwise the round is scored. */
    fun vote(s: ImpostorState, player: Int): ImpostorState {
        if (s.phase != VOTE || player !in 0 until s.players) return s
        val v = s.copy(accused = player)
        return if (player in s.bad) v.copy(phase = GUESS) else score(v)
    }

    /** Six words from the category for the impostor to choose from, the secret word among them. */
    fun choices(s: ImpostorState): List<String> {
        val cat = categories().firstOrNull { it.name == s.category } ?: return listOf(s.word)
        val r = Random(s.seed + s.round * 13 + s.word.hashCode())
        return (cat.words.filter { it != s.word }.shuffled(r).take(5) + s.word).shuffled(r)
    }

    fun guess(s: ImpostorState, word: String): ImpostorState = if (s.phase != GUESS) s else score(s.copy(guess = word))

    fun caught(s: ImpostorState) = s.accused in s.bad
    fun stole(s: ImpostorState) = caught(s) && s.guess == s.word

    /** Crew score 1 each for catching an impostor who then misses the word. An impostor scores 2 for slipping by or for naming the word. */
    private fun score(s: ImpostorState): ImpostorState {
        val crewWins = caught(s) && s.guess != s.word
        val sc = s.scores.mapIndexed { i, v -> v + if (i in s.bad) (if (crewWins) 0 else 2) else (if (crewWins) 1 else 0) }
        return s.copy(phase = TALLY, scores = sc, round = s.round + 1)
    }

    fun crewWon(s: ImpostorState) = caught(s) && s.guess != s.word

    /** The party is over after its rounds; Endless never ends. */
    fun done(s: ImpostorState) = !s.endless && s.phase == TALLY && s.round >= s.rounds

    /** Next round with the same players and scores. */
    fun next(s: ImpostorState): ImpostorState = if (s.phase != TALLY || done(s)) s else deal(s.copy(seed = s.seed + 1))

    fun leaders(s: ImpostorState): List<Int> { val top = s.scores.maxOrNull() ?: 0; return s.scores.indices.filter { s.scores[it] == top } }

    fun name(i: Int) = Animals[i % Animals.size]

    /** Words for the result of the round, one short line. */
    fun outcome(s: ImpostorState): String {
        val bad = s.bad.joinToString(" and ") { name(it) }; val many = s.bad.size > 1
        return when {
            !caught(s) -> "${name(s.accused)} was innocent. $bad ${if (many) "were" else "was"} the impostor${if (many) "s" else ""}!"
            stole(s) -> "${name(s.accused)} was caught but named the word. Sneaky!"
            else -> "Caught! ${name(s.accused)} was ${if (many) "an" else "the"} impostor and guessed ${s.guess}."
        }
    }

    fun praise(s: ImpostorState): String { val l = leaders(s); return if (l.size == 1) "${name(l[0])} wins the party!" else "A shared win!" }
}
