package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsRun
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

private enum class Stage { WAIT, BALL, PLAY, PAUSE }
private const val PIf = PI.toFloat()
/** Where the middle of the bat is, from the batter's feet, at the moment each stroke meets the ball: hands plus half a bat along the blade. */
private fun sweetOf(t: Track): V3 {
    val grip = t.at(Moves.HIT).battingGrip()
    return grip.centre + grip.axis * .5f
}
/** Every shot: its name on screen, its stroke, and where the bat meets the ball. */
private class Shot(val name: String, val stroke: Track) { val sweet = sweetOf(stroke) }
/**
 * The shot for a swipe: [deg] the way the ball is sent (0 straight back past the bowler, plus to the off side, minus to the leg side),
 * [loft] in the air, and the ball it meets: a short one is pulled or hooked, a slow spinning one swept.
 */
private fun shotFor(deg: Float, loft: Boolean, d: Delivery): Shot = when {
    deg > 118f -> if (loft) Shot("Upper cut", Moves.cut) else Shot("Late cut", Moves.glance)
    deg > 58f -> if (loft) Shot("Upper cut", Moves.cut) else Shot("Square cut", Moves.cut)
    deg > 14f -> if (loft) Shot("Lofted cover drive", Moves.loft) else Shot("Cover drive", Moves.coverDrive)
    deg >= -14f -> if (loft) Shot("Lofted straight drive", Moves.loft) else Shot("Straight drive", Moves.drive)
    deg >= -50f -> if (loft) Shot("Lofted flick", Moves.loft) else Shot("Flick", Moves.flick)
    deg >= -118f -> when { d.style == 3 || d.style == 1 && d.bz < 5f -> if (loft) Shot("Slog sweep", Moves.sweep) else Shot("Sweep", Moves.sweep); loft || d.bz > 7.4f -> Shot(if (loft) "Hook" else "Pull", if (loft) Moves.hook else Moves.pull); else -> Shot("Pull", Moves.pull) }
    else -> if (loft) Shot("Ramp", Moves.hook) else Shot("Leg glance", Moves.glance)
}
/** The bowler's speed as the screen shows it, in km/h. */
internal fun cricketKmh(d: Delivery) = (d.pace * 6.1f).roundToInt()
/** How the ball was bowled, in a few words: "Fast · Good length · 138 km/h". */
private fun cricketBallWords(d: Delivery) = "${Cricket.Styles[d.style]}  ·  ${when { d.bz < 2.2f -> "Yorker"; d.bz < 4.6f -> "Full"; d.bz < 7.2f -> "Good length"; else -> "Short" }}  ·  ${cricketKmh(d)} km/h"
private val Ours = Kit(Color(0xFF2467E0), trousers = Color(0xFF144FBC), hatColour = Color(0xFF123575), trim = Color(0xFFFFD45E), hat = Hat.HELMET, pads = true, gloves = Color(0xFFF4F2EA), number = 7)
private val OursToo = Kit(Color(0xFF2467E0), trousers = Color(0xFF144FBC), hatColour = Color(0xFF123575), trim = Color(0xFFFFD45E), skin = Color(0xFF9A6440), hat = Hat.HELMET, pads = true, gloves = Color(0xFFF4F2EA), number = 18)
private val OurField = List(11) { Kit(Color(0xFF2467E0), trousers = Color(0xFF144FBC), hatColour = Color(0xFF123575), trim = Color(0xFFFFD45E), skin = Skins[it % 4], hat = if (it == 0) Hat.NONE else Hat.CAP, number = 3 + it * 7 % 40, pads = it == 1, gloves = if (it == 1) Color(0xFFE5A23A) else null) }
private val Skins get() = listOf(Color(0xFFC98B5E), Color(0xFF9A6440), Color(0xFFEDBE98), Color(0xFF7A4B32))
private val TheirColours = listOf(Color(0xFFD8344A), Color(0xFF14966A), Color(0xFFF2A51E), Color(0xFF7E44C4), Color(0xFF1C2C48), Color(0xFF1AA7B8))
private val Official = Kit(Color(0xFFF7F5EF), trousers = Color(0xFF232838), hat = Hat.SUNHAT, hatColour = Color(0xFFF7F3E6), coat = true, sleeves = true, trim = Color(0xFFD9D4C6), shoes = Color(0xFF20222C))
internal val CricketWords = listOf("Howzat", "Play your shot", "Catch it", "Good luck", "Hit the gap", "Well bowled")

/** Everything about the ball being played that is only on screen, not saved. */
private class CricketScene(var state: CricketState) {
    val cam = SportCamera(); val man = CameraMan(V3(.15f, 2.05f, -4.4f), V3(.08f, .95f, 9f), 1.1f)
    val theirs = TheirColours[(state.level + 4) % TheirColours.size]
    val theirMen = List(11) { Kit(theirs, trim = Color.White, skin = Skins[(it + 1) % 4], hat = if (it == 0) Hat.NONE else Hat.CAP, number = 2 + it * 9 % 50, pads = it == 1, gloves = if (it == 1) Color(0xFFF1EDE2) else null) }
    val theirBat = Kit(theirs, trim = Color.White, hat = Hat.HELMET, pads = true, gloves = Color(0xFFF4F2EA), number = 10); val theirBat2 = Kit(theirs, trim = Color.White, skin = Skins[2], hat = Hat.HELMET, pads = true, gloves = Color(0xFFF4F2EA), number = 33)
    /** Seconds since the ball left the hand (below 0 in the run up), or since the bat met it. */
    var t = -9f; var ball: Delivery = Cricket.nextBall(state); var men = Cricket.fielders(state)
    var swung: Float? = null; var stroke: Track = Moves.drive; var sweet = sweetOf(Moves.drive); var strike: Strike? = null; var play: Play? = null; var aim = 0f
    /** A small label in the corner: how the ball was bowled, then the name of the shot. [labelAt] is when it changed. */
    var label = ""; var labelAt = -9f
    var broken: Float? = null; var brokenFar = false; var extra = false; var joy = 0f; var joyGoal = 0f
    var shout = ""; var shoutAt = -9f; var shoutColour = Color.White; var out = false; var revealed = false; var fade = 0f
    val trail = ArrayList<V3>(); var cheered = false; var clock = 0f; var said = 0
    /** How hard the bat was swung, 0..1, and when bat met ball (for the shake, the flash and the timing card). */
    var force = 1f; var hitAt = -9f; var shakeAt = -9f
    /** A boundary: 4 or 6 (0 none), when it came, where the ball crossed the rope and how far a six went. */
    var party = 0; var partyAt = -9f; var crossAt: V3? = null; var landing = 0f
    /** Which way the camera looks while they run: false on the ball, true side on at the batters. A change is a cut, as on television. */
    var onRunners = false
    /** The view of the whole field from high up, with every fielder named: at the start of an over. [tour] fades the names in and out. */
    var touring = false; var intro = 0f; var tour = 0f; var names: List<String> = Cricket.fieldNames(state)
    /** Far away people are drawn a little bigger, so that each fielder stays easy to see. */
    val tallKits = HashMap<Kit, HashMap<Int, Kit>>()
    fun grown(k: Kit, by: Float): Kit { val q = (by * 10f).roundToInt(); if (q <= 10) return k
        return tallKits.getOrPut(k) { HashMap() }.getOrPut(q) { Kit(k.shirt, k.trousers, k.trim, k.skin, k.hair, k.hat, k.hatColour, k.shoes, k.socks, k.shorts, k.pads, k.gloves, k.number, k.sleeves, k.tall * q / 10f, k.coat) } }
    /** The blue side, yours, is batting. You always bat; the computer's innings in a match is played for you without the ground. */
    val homeBats = true
    /** The goal shown as a level or an innings begins, and when it began. */
    var goalText = ""; var goalAt = -99f
    fun yell(text: String, col: Color) { shout = text; shoutAt = clock; shoutColour = col }
    val runs get() = (play?.runs ?: 0) + if (extra) 1 else 0
    fun ballNow(): V3? { val p = play; return when {
        // Through the stumps: it slows down, drops and rolls on behind them.
        p == null && broken != null -> { val w = broken!!; val b = ball.at(ball.timeAt(0f)); V3(b.x + .5f * min(w, 1.2f), (b.y - .6f * w - 4.9f * w * w).coerceAtLeast(.036f), -3.2f * (1f - kotlin.math.exp(-2.6f * w))) }
        t < -.02f -> null; p == null -> ball.at(t); t <= p.metAt || p.ending == Ending.SIX || p.ending == Ending.FOUR -> p.ball(t)
        p.ending == Ending.DROPPED && t < p.metAt -> p.path.last(); else -> thrown(p, t) } }
    /** From the fielder's hand back to the stumps. */
    private fun thrown(p: Play, t: Float): V3? { val go = p.metAt + .55f; if (p.ending == Ending.CAUGHT || t < go) return null; val a = p.path.last().copy(y = 1.7f); val b = V3(.25f, .8f, if (p.toBowler) Cricket.PITCH else 0f); val k = ((t - go) / (p.backAt - go).coerceAtLeast(.1f)).coerceIn(0f, 1f); val far = (b - a).length; return a.to(b, k).let { it.copy(y = it.y + far * .10f * 4 * k * (1 - k)) } }
}

/** The ways to play cricket, all against the computer. [short] fits on a tool button. */
internal enum class CricketPlay(val label: String, val short: String) { LEVELS("Levels", "Levels"), MATCH("Team match", "Match"), SUPER("Super over", "Super over"), ENDLESS("Endless", "Endless") }
private fun cricketFlag(gameId: String, p: CricketPlay) = "${gameId}__play_${p.name.lowercase()}"
/** The way of playing chosen for [gameId]. Daily play is always the levels. */
internal fun cricketPlay(gameId: String, s: TopGamesUiState) = when {
    s.dailyModeActive -> CricketPlay.LEVELS
    cricketFlag(gameId, CricketPlay.MATCH) in s.config.endlessGames -> CricketPlay.MATCH
    cricketFlag(gameId, CricketPlay.SUPER) in s.config.endlessGames -> CricketPlay.SUPER
    gameId in s.config.endlessGames -> CricketPlay.ENDLESS
    else -> CricketPlay.LEVELS
}
/** Chooses how cricket is played. Each way keeps its own game. Cricket has no game for two on one phone, so that switch is always cleared. */
internal fun TopGamesStore.setCricketPlay(gameId: String, p: CricketPlay) {
    setFriends(gameId, false)
    setEndless(cricketFlag(gameId, CricketPlay.MATCH), p == CricketPlay.MATCH); setEndless(cricketFlag(gameId, CricketPlay.SUPER), p == CricketPlay.SUPER); setEndless(gameId, p == CricketPlay.ENDLESS)
}
/** Where a way of playing keeps its game. */
internal fun cricketSlot(gameId: String, p: CricketPlay) = when (p) { CricketPlay.MATCH -> "${gameId}__match"; CricketPlay.SUPER -> "${gameId}__super"; else -> gameId }

/** The one line shown as a level, an innings or a super over begins. */
private fun cricketGoal(s: CricketState) = when {
    s.match > 0 && s.innings == 1 -> "${if (Cricket.isSuperOver(s)) "Super over" else "Your chase"}  ·  Score ${s.target} off ${s.overs * 6} balls"
    s.match > 0 -> if (Cricket.isSuperOver(s)) "Super over  ·  You bat: 6 balls, ${s.wicketsAllowed} wickets" else "Team match  ·  You bat: ${s.overs} overs, ${s.wicketsAllowed} wickets"
    s.endless -> "Endless  ·  Bat until ${s.wicketsAllowed} wickets fall"
    else -> "Level ${s.level}  ·  Score ${s.target} off ${s.overs * 6} balls"
}

@Composable
internal fun CricketGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val play = cricketPlay(game.id, state)
    key(play) { CricketGround(game, state, store, play) }
}

@Composable
private fun CricketGround(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, play: CricketPlay) {
    val endless = play == CricketPlay.ENDLESS; val kind = when (play) { CricketPlay.MATCH -> Cricket.MATCH; CricketPlay.SUPER -> Cricket.SUPER; else -> 0 }; val inMatch = kind > 0; val slot = cricketSlot(game.id, play)
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<CricketState>(store, slot, session) { it.match == kind && (inMatch || it.endless == endless && (endless || it.level == level)) }?.let { Cricket.repair(it) }
    fun fresh(seed: Int) = when (kind) { Cricket.MATCH -> Cricket.match(level, seed); Cricket.SUPER -> Cricket.superOver(level, seed); else -> Cricket.new(level, seed, endless) }
    // `now` holds the result the moment bat and ball decide it; `seen` is what the scoreboard shows so far.
    var now by remember(session) { mutableStateOf(saved ?: fresh(if (state.dailyModeActive) currentEpochDay().toInt() else Random.nextInt(1, 1_000_000))) }
    var seen by remember(session) { mutableStateOf(now) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, slot, session, inProgress = !finished) { now }
    // In a match: 0 you bat, 1 the break between the innings, 2 the result, 3 scores level before a super over,
    // 4 the computer's innings played quickly on a card, 5 the toss.
    fun coverFor(s: CricketState) = when { !s.tossed -> 5; !Cricket.inningsOver(s) -> if (s.bowling) 4 else 0; else -> when (Cricket.result(s)) { null -> 1; 0 -> 3; else -> 2 } }
    var cover by remember(session) { mutableStateOf(if (inMatch) coverFor(now) else 0) }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer(); val sparks = remember(session) { Sparks() }
    val scene = remember(session) { CricketScene(now).also { if (now.balls == 0 && cover == 0) { it.goalText = cricketGoal(now); it.goalAt = 0f } } }; val clock = remember(session) { SportClock() }
    var stage by remember(session) { mutableStateOf(Stage.WAIT) }
    var lofted by remember(session) { mutableStateOf(false) }
    var note by remember(session) { mutableStateOf(if (cover != 0) "" else if (now.balls == 0) "Tap when you are ready" else "Tap to go on") }
    var offer by remember(session) { mutableStateOf(0f) }
    val arena = remember(session) { cricketArena(ink, Ours.shirt, scene.theirs) }
    val best = store.statsFor(game).bestScore / 10

    fun finish() {
        if (inMatch) {
            if (cover != 0) return
            seen = now; note = ""; cover = coverFor(now)
            when (cover) {
                1 -> store.playClip("ref_whistle.wav", gain = .5f)
                3 -> { store.playClip("crowd_ooh.wav", gain = .8f); store.playClip("ref_whistle.wav", gain = .5f) }
                else -> if (Cricket.result(now) == 1) { store.playClip("crowd_cheer.wav", gain = .9f); store.playClip("crowd_horn.wav", gain = .5f); haptic.performHapticFeedback(HapticFeedbackType.LongPress) } else store.playClip("crowd_ooh.wav", gain = .8f)
            }
            return
        }
        if (finished) return; finished = true
        scope.launch {
            delay(700)
            if (endless) { store.updateVaultBestScore(game, now.runs * 10); store.recordVaultLoss(game, if (now.runs >= 50) "What an innings!" else "All out", "You made ${now.runs} runs from ${now.balls} balls") }
            else if (Cricket.won(now)) { store.playClip("crowd_cheer.wav", gain = .8f); store.recordVaultWin(game, now.runs * 10, "Chase done!", Cricket.stars(now)) }
            else store.recordVaultLoss(game, if (now.runs == now.target - 1) "One run short" else "Out of reach", "You needed ${now.needed} more. Aim for the gaps")
        }
    }
    fun nextBall(tapped: Boolean) {
        val c = scene; if (Cricket.over(now)) { finish(); return }
        // The computer's innings in a match is not batted on the ground: its card plays it.
        if (inMatch && (now.bowling || !now.tossed)) { cover = coverFor(now); note = ""; stage = Stage.WAIT; return }
        c.state = now; c.men = Cricket.fielders(now); c.names = Cricket.fieldNames(now); c.strike = null; c.play = null; c.swung = null; c.broken = null; c.extra = false; c.out = false; c.revealed = false; c.joyGoal = 0f; c.trail.clear(); c.said = 0; c.cheered = false; offer = 0f; clock.pace = 1f
        c.party = 0; c.crossAt = null; c.onRunners = false; c.hitAt = -9f; c.shakeAt = -9f; c.intro = 0f; c.touring = false
        // A new over opens on the whole field from high up, every fielder in place and named.
        val fresh = now.balls % 6 == 0
        if (!tapped && fresh) { stage = Stage.WAIT; c.t = -9f; c.ball = Cricket.nextBall(now); c.touring = true; note = "Over ${now.balls / 6 + 1}. Tap when you are ready" }
        else { stage = Stage.BALL; c.ball = Cricket.nextBall(now); c.t = -2.2f; note = if (now.balls < 2 && now.level < 3 && !endless) "Swipe towards a gap when the marker reaches green" else "" }
    }
    fun commit(what: Int, before: CricketState) { now = Cricket.add(before, what) }
    /** The bat starts to come down. */
    fun swing(dir: Float, loft: Boolean, force: Float = .9f) {
        val c = scene; if (c.swung != null || c.t < -.4f || stage != Stage.BALL) return
        if (c.t > c.ball.timeAt(0f)) return
        c.swung = c.t; c.aim = dir; c.force = force; val before = now; val hit = Cricket.strike(before, c.ball, c.t, dir, loft, Cricket.bowlerSkill(before), force); c.strike = hit
        val shot = shotFor(dir * 180f / PIf, loft, c.ball); c.stroke = shot.stroke; c.sweet = shot.sweet
        // The name of the shot only once bat meets ball: a miss is not a shot.
        if (hit.speed != null) { c.label = "${if (hit.clean < .42f) "Edged ${shot.name.replaceFirstChar { it.lowercase() }}" else shot.name}  ·  ${cricketKmh(c.ball)} km/h"; c.labelAt = c.clock }
        store.playClip("dart_throw.wav", -7, .8f)
        if (hit.speed == null) commit(if (Cricket.bowled(c.ball)) Cricket.OUT else 0, before)
        else { val p = Cricket.play(before, hit, c.men); c.play = p; commit(if (p.ending == Ending.CAUGHT) Cricket.OUT else p.runs, before); c.play = null; c.state = before }
    }
    fun extraRun() {
        val c = scene; val p = c.play ?: return; if (c.extra || offer <= 0f) return
        c.extra = true; offer = 0f; store.playTap(); now = Cricket.add(c.state, if (p.extraWorks) p.runs + 1 else Cricket.OUT - p.runs)
    }
    fun reveal(text: String, col: Color, joy: Float) { val c = scene; c.revealed = true; c.yell(text, col); c.joyGoal = joy; seen = now }

    fun step(dt: Float) {
        val c = scene; c.clock += dt; c.joy += (c.joyGoal - c.joy) * dt * 3f; c.fade = (c.fade - dt * 3.2f).coerceAtLeast(0f)
        c.tour += ((if (c.touring) 1f else 0f) - c.tour) * min(1f, dt * 4f)
        if (c.intro > 0f) { c.intro -= dt; if (c.intro <= 0f) c.touring = false }
        when (stage) {
            Stage.WAIT -> { c.t = -9f }
            Stage.BALL -> {
                val old = c.t; c.t += dt; val d = c.ball
                // As the ball leaves the hand: how it was bowled and how fast.
                if (old < 0f && c.t >= 0f) { c.label = cricketBallWords(d); c.labelAt = c.clock }
                if (old < d.bounceAt && c.t >= d.bounceAt && d.bz > 0f) store.playClip("ball_kick.wav", 7, .28f)
                val hit = c.strike
                if (hit?.speed != null && c.t >= hit.at) {
                    val p = Cricket.play(c.state, hit, c.men); c.play = p; c.t = 0f; stage = Stage.PLAY; c.trail.clear(); c.hitAt = c.clock
                    note = if (hit.clean < .42f) "Off the edge" else when (hit.timing) { Timing.PERFECT -> if (c.force > .75f) "Perfect timing" else "Perfect timing. Swipe harder to go further"; Timing.GOOD -> "Good timing"; Timing.EARLY -> "A little early"; else -> "A little late" }
                    // The middle of the bat cracks and the picture jumps; an edge only clicks.
                    val sweet = hit.clean > .78f && c.force > .55f
                    if (hit.clean > .5f) store.playClip("cricket_bat.wav", if (sweet) 0 else -2, if (sweet) 1f else .7f) else store.playClip("cricket_edge.wav")
                    if (sweet) c.shakeAt = c.clock
                    haptic.performHapticFeedback(if (sweet) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove)
                    c.joyGoal = if (hit.clean > .75f) .25f else 0f
                } else {
                    val pass = d.timeAt(Cricket.MEET) + .17f
                    if (c.swung == null && old < pass && c.t >= pass) { c.swung = 99f; commit(if (Cricket.bowled(d)) Cricket.OUT else 0, now) }
                    val at0 = d.timeAt(0f)
                    if (Cricket.bowled(d) && c.t >= at0) { c.broken = 0f; c.out = true; store.playClip("cricket_stumps.wav"); haptic.performHapticFeedback(HapticFeedbackType.LongPress); note = if (hit?.timing == Timing.MISS_EARLY) "Too early" else if (hit != null) "Too late" else ""; reveal("Bowled!", Color(0xFFFF9C8C), .9f); store.playClip("crowd_ooh.wav"); c.t = 0f; stage = Stage.PAUSE }
                    else if (c.t >= d.timeAt(-5.5f)) { store.playClip("glove_catch.wav", gain = .8f); note = if (hit?.timing == Timing.MISS_EARLY) "Too early" else if (hit?.timing == Timing.MISS_LATE) "Too late" else "Left alone"; reveal("", Color.White, 0f); c.t = 0f; stage = Stage.PAUSE }
                }
            }
            Stage.PLAY -> {
                val p = c.play ?: return; val old = c.t; c.t += dt; clock.pace = if (p.ending == Ending.FIELDED && c.t > 1.1f) 1.35f else 1f
                fun passed(x: Float) = old < x && c.t >= x
                c.broken?.let { c.broken = it + dt }
                // React after the crack, before the full boundary or wicket call.
                // Use contact quality alone so the crowd never gives away a catch.
                if (passed(.16f) && c.hitAt == c.shakeAt && p.metAt > .75f) {
                    store.playClip("crowd_clap.wav", gain = .23f)
                }
                if (p.chance > 0f && !c.extra) offer = if (c.t in .45f..(.35f + Cricket.RUN * p.runs + .30f).coerceAtLeast(1.0f)) p.chance else 0f
                if (passed(p.metAt)) when (p.ending) {
                    Ending.SIX -> { boundary(c, p, 6); reveal("SIX!", Color(0xFFFFD34D), 1f); store.playClip("crowd_cheer.wav"); store.playClip("crowd_horn.wav", gain = .55f); haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
                    Ending.FOUR -> { boundary(c, p, 4); reveal("FOUR!", Color(0xFF8FD8FF), .85f); store.playClip("crowd_cheer.wav", gain = .75f); store.playClip("crowd_clap.wav", gain = .6f) }
                    Ending.CAUGHT -> { c.out = true; store.playClip("glove_catch.wav"); reveal("Caught!", Color(0xFFFF9C8C), 1f); store.playClip("crowd_ooh.wav") }
                    else -> store.playClip("glove_catch.wav", gain = .6f)
                }
                if (p.ending == Ending.DROPPED && passed(p.path.lastIndex * Cricket.STEP)) { c.yell("Dropped!", Color(0xFFFFC27A)); store.playClip("crowd_ooh.wav", gain = .8f) }
                if (p.ending == Ending.FIELDED || p.ending == Ending.DROPPED) {
                    for (n in 1..c.runs) if (passed(.35f + Cricket.RUN * n) && !(c.extra && !p.extraWorks && n == c.runs)) store.playClip("wood_piece_lift.wav", n * 2, .7f)
                    val end = if (c.extra && p.extraWorks) maxOf(p.backAt, .35f + Cricket.RUN * c.runs) else p.backAt
                    if (c.extra && !p.extraWorks && passed(p.backAt)) { c.broken = 0f; c.brokenFar = p.toBowler; c.out = true; store.playClip("cricket_stumps.wav"); reveal("Run out!", Color(0xFFFF9C8C), .8f); store.playClip("crowd_ooh.wav") }
                    else if (passed(end) && !c.revealed) { val n = c.runs; reveal(if (n == 0) "" else if (n == 1) "1 run" else "$n runs", Color.White, if (n > 1) .4f else 0f); if (n > 1) store.playClip("crowd_clap.wav", gain = .8f) }
                }
                if (c.revealed) { val wait = if (p.ending == Ending.SIX) 2.3f else if (p.ending == Ending.FOUR) 1.8f else if (c.out) 1.5f else if (c.runs == 0) .25f else .75f; c.said++; if (c.said * dt > wait) { stage = Stage.PAUSE; c.t = 2f } }
            }
            Stage.PAUSE -> {
                c.t += dt; c.broken?.let { c.broken = it + dt }
                val wait = if (c.out && c.play == null) 1.7f else .55f
                if (c.t >= wait) { if (Cricket.over(now)) { c.t = -99f; finish() } else if (!finished) {
                    if (c.play != null) c.fade = 1f
                    if (endless && seen.runs / 50 > c.state.runs / 50) c.yell("${seen.runs / 50 * 50} runs!", Color(0xFFFFD34D))
                    nextBall(false); cameraHome(c, true) } }
            }
        }
        if (c.t > -8f) { c.ballNow()?.let { b -> if (c.trail.isEmpty() || (c.trail.last() - b).length > .22f) { c.trail += b; if (c.trail.size > 16) c.trail.removeAt(0) } } }
        film(c, stage, dt)
    }
    LaunchedEffect(session) { if (Cricket.over(now)) finish() else { if (stage == Stage.WAIT) scene.touring = true; cameraHome(scene, true) } }
    SportLoop(clock, !finished || scene.clock < 2f) { step(it) }

    val live by rememberUpdatedState(stage); val lift by rememberUpdatedState(lofted)
    /** In a match: the card over the ground is put away and play goes on: your innings, the computer's, the super over, or the next match. */
    fun goOn(youFirst: Boolean? = null) {
        if (cover == 0 || cover == 4) return
        val c = scene
        now = when (cover) { 5 -> Cricket.start(now, youFirst ?: true); 1 -> Cricket.chase(now); 3 -> Cricket.breakTie(now); else -> Cricket.rematch(now, Random.nextInt(1, 1_000_000), level) }
        seen = now; store.playTap(); cover = coverFor(now)
        if (cover == 0) { c.fade = 1f; c.yell("", Color.White); c.label = ""; nextBall(false); cameraHome(c, true); c.goalText = cricketGoal(now); c.goalAt = c.clock }
    }
    /** The computer's innings, a ball at a time on its card, quick enough to watch in a few seconds. Skip plays the rest at once. */
    fun skipInnings() { if (cover != 4) return; now = Cricket.finishInnings(now); seen = now; store.playTap(); cover = 0; finish() }
    LaunchedEffect(session, cover) {
        if (cover != 4) return@LaunchedEffect
        delay(900)
        while (cover == 4 && now.bowling && !Cricket.inningsOver(now)) {
            val next = Cricket.autoBall(now); val v = next.log.last(); now = next; seen = next
            when { v < 0 -> store.playClip("cricket_stumps.wav", gain = .55f); v == 6 -> store.playClip("crowd_cheer.wav", gain = .45f); v == 4 -> store.playClip("crowd_clap.wav", gain = .5f); else -> store.playClip("cricket_bat.wav", -3, .35f) }
            delay(if (v == 6 || v == 4 || v < 0) 620 else 380)
        }
        if (cover == 4) { delay(500); cover = 0; finish() }
    }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    SportTable(
        top = { m, wide -> if (inMatch) CricketMatchScore(m, seen, scene.theirs, wide) else CricketScore(m, seen, best) },
        tools = { m, wide ->
            val ready = stage != Stage.PLAY && !finished
            val ways: List<@Composable (Modifier) -> Unit> = if (state.dailyModeActive) emptyList() else listOf { mm -> CricketPlayTool(mm, store, game.id, play, play.short, ready) }
            ToolGrid(m, wide, *(listOf<@Composable (Modifier) -> Unit>({ ToolTile(it, if (lofted) Icons.Rounded.NorthEast else Icons.Rounded.East, if (lofted) "In the air" else "Along ground", active = lofted) { lofted = !lofted; store.playTap() } }) + ways).toTypedArray())
        }
    ) { wide ->
        Box(Modifier.fillMaxSize().sportFrame()) {
            Canvas(
                Modifier.fillMaxSize().semantics { contentDescription = cricketWords(seen) }.focusRequester(focus).focusable()
                    .onKeyEvent { e -> if (e.type != KeyEventType.KeyDown) false else when (e.key) {
                        Key.DirectionUp -> { if (stage == Stage.WAIT) nextBall(true) else swing(0f, lofted); true }
                        Key.DirectionLeft -> { swing(-1.0f, lofted); true }; Key.DirectionRight -> { swing(.95f, lofted); true }; Key.DirectionDown -> { swing(if (scene.aim <= 0f) -2.6f else 2.6f, lofted); true }
                        Key.Spacebar, Key.Enter -> { if (cover == 4) skipInnings() else if (cover != 0 && cover != 5) goOn() else if (stage == Stage.WAIT) nextBall(true) else if (offer > 0f) extraRun(); true }
                        else -> false } }
                    .pointerInput(session) {
                        awaitEachGesture {
                            val down = awaitFirstDown(); down.consume(); var swiped = false
                            if (live == Stage.WAIT) { store.playTap(); nextBall(true) }
                            val need = 22.dp.toPx()
                            while (true) {
                                val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break; ch.consume()
                                if (live == Stage.BALL && !swiped) { val w = ch.position - down.position; if (w.getDistance() > need) {
                                    // A quick, firm swipe swings hard; a slow push only taps it away.
                                    val ms = (ch.uptimeMillis - down.uptimeMillis).coerceAtLeast(8L).toFloat(); val speed = w.getDistance() / density / ms
                                    swiped = true; if (scene.t > -.4f) swing(atan2(w.x, -w.y), lift, ((speed - .07f) / .38f).coerceIn(.3f, 1f)) else swiped = false } }
                                if (!ch.pressed) break
                            }
                        }
                    }
            ) {
                clock.frame; val c = scene; c.man.set(c.cam, size)
                // A sweet hit shakes the picture for a moment.
                val sh = c.clock - c.shakeAt; val amp = if (!state.config.reduceMotion && sh in 0f..CricketShake) 7.dp.toPx() * (1f - sh / CricketShake) * c.force else 0f
                translate(sin(sh * 97f) * amp, cos(sh * 73f) * amp) { drawCricket(c, arena, ink, stage) }
                drawRadar(c, stage)
                val delivering = stage == Stage.BALL && c.t > -.75f
                if (delivering && c.swung == null && cover == 0) drawDeliveryWindow(c, ink)
                drawTimingCard(c, ink)
                if (cover == 0) drawShotLabel(ink, c.label, c.clock - c.labelAt, c.clock - c.hitAt < 1.8f)
                val since = c.clock - c.shoutAt; val big = min(size.width * .20f, size.height * .16f); val at = Offset(size.width / 2, size.height * .25f)
                if (c.party > 0) { if (c.party == 6) drawFireworks(c.clock - c.partyAt, c.state.balls + c.state.seed); drawBanner(since, c.party, at, big) }
                drawShout(ink, c.shout, since, at, big, c.shoutColour, if (c.party > 0) 2.2f else 1.5f)
                if (c.party == 6 && c.landing > 0f && since in .25f..2.1f) readableText(ink, "${c.landing.roundToInt()} metres", at + Offset(0f, big * 1.02f), (big * .30f).coerceAtLeast(15.dp.toPx()), Color(0xFFFFF1C0), alpha = glide(since, .25f, .45f) * (1f - glide(since, 1.8f, 2.1f)))
                if (cover == 0 && stage != Stage.PLAY && !delivering) drawGoalLine(ink, c.goalText, c.clock - c.goalAt)
                if (c.fade > 0f) drawRect(Color(0xFF0A1026).copy(alpha = c.fade * c.fade * .9f))
            }
            SparkLayer(sparks, Modifier.fillMaxSize())
            val k by animateFloatAsState(if (offer > 0f) 1f else 0f, spring(dampingRatio = .6f, stiffness = 500f)); var last by remember { mutableStateOf(0f) }; if (offer > 0f) last = offer
            if (k > .02f) Surface(onClick = ::extraRun, enabled = offer > 0f, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp).graphicsLayer { scaleX = .6f + .4f * k; scaleY = scaleX; alpha = k.coerceIn(0f, 1f) }, shape = CircleShape, color = if (last > .7f) Color(0xFF1E9A57) else if (last > .4f) Color(0xFFD98A12) else Color(0xFFD0384E), contentColor = Color.White, shadowElevation = 10.dp) {
                Row(Modifier.padding(horizontal = 22.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    androidx.compose.material3.Icon(Icons.AutoMirrored.Rounded.DirectionsRun, null, Modifier.size(26.dp))
                    Column { Text("One more run", fontSize = 18.sp, lineHeight = 21.sp, fontWeight = FontWeight.Black); Text(if (last > .7f) "Looks safe" else if (last > .4f) "It will be close" else "Very risky", fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold) }
                }
            }
            else if (cover == 0) NotePill(note)
            if (inMatch) {
                CricketMatchCard(if (cover in 1..3) cover else 0, seen, scene.theirs, level) { goOn() }
                CricketTossCard(cover == 5, now, level) { goOn(it) }
                CricketInningsCard(cover == 4, seen, scene.theirs, level) { skipInnings() }
            }
        }
    }
}

private fun cricketWords(s: CricketState): String = when {
    s.match > 0 && s.bowling -> "The computer bats. It has ${s.runs} for ${s.wickets} after ${Cricket.oversText(s)} overs"
    s.match > 0 && s.innings == 1 -> "You chase. You have ${s.runs} for ${s.wickets} after ${Cricket.oversText(s)} overs and need ${s.needed} from ${s.ballsLeft} balls"
    s.match > 0 -> "You bat first and have ${s.runs} for ${s.wickets} after ${Cricket.oversText(s)} overs, ${s.ballsLeft} balls left"
    s.endless -> "You have ${s.runs} for ${s.wickets}"
    else -> "You have ${s.runs} for ${s.wickets} and need ${s.needed} from ${s.ballsLeft} balls"
}
internal fun cricketArena(ink: TextMeasurer, a: Color, b: Color) = Arena(ovalBays(72f, Cricket.MIDDLE), listOf(14f, -14f, 72f, -72f, 140f, -140f).map { val r = it * PIf / 180f; V3(sin(r) * 104f, 0f, cos(r) * 104f) }, listOf(a, b), CricketWords, ink)

// ==================== SCOREBOARD ====================

@Composable
private fun CricketScore(m: Modifier, s: CricketState, best: Int) = GoalCard(
    m, if (s.endless) "Endless  ·  ${s.wicketsAllowed} wickets" else "Level ${s.level}  ·  Chase ${s.target}",
    badge = if (s.endless) "${maxOf(best, s.runs)}" else "${s.needed}", badgeLabel = if (s.endless) "best" else if (s.ballsLeft == 1) "in 1 ball" else "in ${s.ballsLeft}"
) {
    // The runs jump when they go up: a big jump for a four or a six.
    val pop = remember { Animatable(1f) }; var was by remember { mutableStateOf(s.runs) }
    LaunchedEffect(s.runs) { val gain = s.runs - was; was = s.runs; if (gain > 0) { pop.snapTo(1f + .07f * gain.coerceAtMost(6)); pop.animateTo(1f, spring(dampingRatio = .4f, stiffness = 420f)) } }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column { Row(verticalAlignment = Alignment.Bottom) { Text("${s.runs}", Modifier.graphicsLayer { val k = pop.value; scaleX = k; scaleY = k; transformOrigin = TransformOrigin(0f, 1f) }, fontSize = 29.sp, lineHeight = 31.sp, fontWeight = FontWeight.Black, maxLines = 1); Text("/${s.wickets}", Modifier.padding(bottom = 2.dp), fontSize = 18.sp, lineHeight = 22.sp, color = Look.InkSoft, fontWeight = FontWeight.Black, maxLines = 1) }; Text("${Cricket.oversText(s)} overs", fontSize = 13.sp, lineHeight = 15.sp, color = Look.InkSoft, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
        CricketOverRow(Modifier.weight(1f).height(30.dp), s.thisOver)
    }
}

/** The six balls of this over: runs, a dot or W, on coloured balls with rimmed white words. */
@Composable
private fun CricketOverRow(m: Modifier, balls: List<Int>) {
    val ink = rememberTextMeasurer(); val soft = Look.CreamDeep; val dark = Look.InkSoft
    Canvas(m) {
        val step = min(size.width / 6f, 30.dp.toPx()); val r = step * .42f
        for (i in 0 until 6) {
            val c = Offset(step * (i + .5f), size.height / 2); val v = balls.getOrNull(i)
            if (v == null) { drawCircle(soft, r, c); drawCircle(dark.copy(alpha = .35f), r, c, style = Stroke(1.dp.toPx())); continue }
            val col = if (v < 0) Color(0xFFD8315B) else if (v == 6) Color(0xFF8A3FC4) else if (v == 4) Color(0xFF1F74D8) else if (v > 0) Color(0xFF1B8A52) else Color(0xFF8B7A92)
            drawSportBall(c, r, col); val t = ink.measure(if (v < 0) "W" else if (v == 0) "•" else "$v", TextStyle(fontSize = (r / density * 1.15f).sp / fontScale, fontWeight = FontWeight.Black))
            duel2pRimmed(t, c - Offset(t.size.width / 2f, t.size.height / 2f), Color.White, Duel2pRim, maxOf(1f, r * .09f))
        }
    }
}

// ==================== A MATCH AGAINST THE COMPUTER ====================

/** Run rate in tenths, written as 7.5. */
private fun cricketRate(tenths: Int) = "${tenths / 10}.${tenths % 10}"

/** The scoreboard of a match: both teams, who bats, the balls of this over, the target and the rate the chase needs. */
@Composable
private fun CricketMatchScore(m: Modifier, s: CricketState, theirs: Color, wide: Boolean) = Surface(m, shape = RoundedCornerShape(24.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 8.dp) {
    val chase = s.innings == 1; val superOver = Cricket.isSuperOver(s); val youBat = !s.bowling
    val title = when {
        !s.tossed -> "${if (superOver) "Super over  ·  6 balls" else "Team match  ·  ${s.overs} overs"}  ·  Toss"
        chase && Cricket.inningsOver(s) -> when (Cricket.result(s)) { 1 -> "You won ${Cricket.margin(s)}"; -1 -> "The computer won ${Cricket.margin(s)}"; else -> "Scores level" }
        chase && youBat -> "Target ${s.target}  ·  Need ${s.needed} from ${s.ballsLeft}  ·  Rate ${cricketRate(Cricket.rateTenths(s))}"
        chase -> "Target ${s.target}  ·  The computer needs ${s.needed} from ${s.ballsLeft}"
        Cricket.inningsOver(s) -> "Innings over  ·  ${if (youBat) "The computer needs" else "You need"} ${s.runs + 1}"
        superOver -> "Super over  ·  6 balls, ${s.wicketsAllowed} wickets${if (wide) "" else " each"}"
        else -> "Team match  ·  ${s.overs} overs, ${s.wicketsAllowed} wickets${if (wide) "" else " each"}"
    }
    Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, color = Look.InkSoft, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = if (wide) 2 else 1, overflow = TextOverflow.Ellipsis)
        // Each side: the batting one lit with the balls of the over; the other its score and the target it set, or "Yet to bat".
        fun box(you: Boolean): @Composable (Modifier) -> Unit = { mm ->
            val mine = if (!s.tossed) null else if (you) Cricket.yours(s) else Cricket.theirs(s); val bats = s.tossed && youBat == you
            val line = if (mine == null) "Yet to bat" else if (chase) "Target ${s.target}" else ""
            CricketTeamBox(mm, if (you) "You" else "Computer", if (you) Ours.shirt else theirs, bats, mine?.let { "${it[0]}/${it[1]}" } ?: "", s, line)
        }
        val you = box(true); val them = box(false)
        if (wide) Column(verticalArrangement = Arrangement.spacedBy(6.dp)) { you(Modifier.fillMaxWidth()); them(Modifier.fillMaxWidth()) }
        // The batting side gets a little more room for its name, its score and the balls of the over.
        else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { you(Modifier.weight(if (youBat) 1.2f else 1f)); them(Modifier.weight(if (youBat) 1f else 1.2f)) }
    }
}

/** One team on the match scoreboard. The batting side is lit in its colour and shows the overs and the balls of this over. */
@Composable
private fun CricketTeamBox(m: Modifier, name: String, col: Color, bats: Boolean, score: String, s: CricketState, line: String) {
    val k by animateFloatAsState(if (bats) 1f else 0f)
    // The runs jump when they go up: a big jump for a four or a six.
    val pop = remember { Animatable(1f) }; var was by remember { mutableStateOf(s.runs) }
    LaunchedEffect(s.runs, bats) { val gain = s.runs - was; was = s.runs; if (bats && gain > 0) { pop.snapTo(1f + .07f * gain.coerceAtMost(6)); pop.animateTo(1f, spring(dampingRatio = .4f, stiffness = 420f)) } }
    val rest = Look.CreamDeep
    Box(m.clip(RoundedCornerShape(16.dp)).drawBehind {
        val v = k; drawRect(lerp(rest, col, .24f * v))
        drawRoundRect(col.copy(alpha = v), Offset(1.5.dp.toPx(), 1.5.dp.toPx()), Size(size.width - 3.dp.toPx(), size.height - 3.dp.toPx()), CornerRadius(15.dp.toPx()), style = Stroke(3.dp.toPx()))
    }.padding(horizontal = 11.dp, vertical = 6.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Canvas(Modifier.size(11.dp)) { drawCircle(SafeBrush.radialGradient(listOf(col.lit(.35f), col, col.lit(-.3f)), center - Offset(size.width * .18f, size.height * .18f), size.width * .7f), size.width / 2) }
                Text(name, Modifier.weight(1f), fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (bats && score.isNotEmpty()) Text(score, Modifier.graphicsLayer { val q = pop.value; scaleX = q; scaleY = q; transformOrigin = TransformOrigin(1f, .5f) }, fontSize = 20.sp, lineHeight = 22.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false)
            }
            if (bats) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("${Cricket.oversText(s)} ov", fontSize = 13.sp, lineHeight = 16.sp, color = Look.InkSoft, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                CricketOverRow(Modifier.weight(1f).height(22.dp), s.thisOver)
            // The side not batting: its name has the top line to itself, its score sits beside the target it set.
            } else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(line, Modifier.weight(1f), fontSize = 13.sp, lineHeight = 16.sp, color = Look.InkSoft, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (score.isNotEmpty()) Text(score, fontSize = 17.sp, lineHeight = 18.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false)
            }
        }
    }
}

/**
 * The card over the ground between the innings and at the end of a match: the scores of both teams, what happens next, and one button.
 * [cover] 1 the innings break, 2 the result, 3 scores level before a super over. It catches every touch while it shows.
 */
@Composable
private fun BoxScope.CricketMatchCard(cover: Int, s: CricketState, theirs: Color, level: Int, onGo: () -> Unit) {
    val k by animateFloatAsState(if (cover != 0) 1f else 0f, spring(dampingRatio = .75f, stiffness = 380f))
    // While it fades away it keeps showing what it showed.
    var kept by remember { mutableStateOf(s to cover) }; if (cover != 0) kept = s to cover
    if (k < .01f) return
    val (m, which) = kept; val r = Cricket.result(m); val superOver = Cricket.isSuperOver(m); val needs = m.runs + 1
    val title = when (which) { 1 -> if (superOver) "Super over break" else "Innings break"; 3 -> "It's a tie!"; else -> if (r == 1) "You win!" else "The computer wins" }
    // After the first innings the side that did not bat goes in; after a tie the side that chased bats first in the super over: the same side.
    val youNext = !m.youFirst
    val line = when (which) {
        1 -> if (youNext) "You need $needs from ${m.overs * 6} balls. Your turn to bat." else "The computer needs $needs from ${m.overs * 6} balls. Watch its innings."
        3 -> "Both teams made ${m.target - 1}. A super over decides it, 6 balls and 2 wickets each: ${if (youNext) "you bat" else "the computer bats"} first."
        else -> if (r == 1) "You won ${Cricket.margin(m)}." else "They won ${Cricket.margin(m)}. Hit the gaps, and in the air only when runs are needed fast."
    }
    val button = when (which) { 1 -> if (youNext) "Bat" else "Watch their innings"; 3 -> "Play the super over"; else -> "Play again" }
    val youMood = when (which) { 2 -> if (r == 1) Mood.HAPPY else Mood.SAD; 3 -> Mood.THINK; else -> Mood.HAPPY }
    val themMood = when (which) { 2 -> if (r == 1) Mood.SAD else Mood.HAPPY; 3 -> Mood.THINK; else -> Mood.CALM }
    // Every part of the match so far: the tied ones, then this one. A team match starts with the match itself, then super overs.
    val supers = if (m.match == Cricket.MATCH) m.tied.size else m.tied.size + 1
    fun label(i: Int) = if (m.match == Cricket.MATCH && i == 0) "Match" else if (supers > 1) "Super over ${if (m.match == Cricket.MATCH) i else i + 1}" else "Super over"
    fun ov(b: Int) = "(${b / 6}.${b % 6})"  // overs, as 1.3
    fun score(x: List<Int>?) = if (x == null) "Yet to bat" to "" else "${x[0]}/${x[1]}" to ov(x[2])
    val parts = m.tied.mapIndexed { i, p -> Triple(label(i), score(p.take(3)), score(p.drop(3))) } + Triple(label(m.tied.size), score(Cricket.yours(m)), score(Cricket.theirs(m)))
    BoxWithConstraints(Modifier.matchParentSize().graphicsLayer { alpha = k.coerceIn(0f, 1f) }.background(Brush.verticalGradient(listOf(Color(0xFF0A1026).copy(alpha = .35f), Color(0xFF0A1026).copy(alpha = .72f))))
        .pointerInput(Unit) { awaitEachGesture { val d = awaitFirstDown(); d.consume(); while (true) { val e = awaitPointerEvent(); e.changes.forEach { it.consume() }; if (e.changes.none { it.pressed }) break } } }
        .semantics { contentDescription = "$title. $line" }, contentAlignment = Alignment.Center) {
        // Short boards (a small phone, a phone on its side) get a closer card; narrow ones put the overs under the score.
        val tight = maxHeight < 520.dp; val tiny = maxHeight < 380.dp; val broad = maxWidth > maxHeight; val stack = maxWidth < 420.dp
        val face: @Composable (Int, Mood, Dp) -> Unit = { who, mood, d -> Canvas(Modifier.size(d)) { drawFace(who, center, size.width * .48f, mood) } }
        Surface(Modifier.padding(if (tight) 10.dp else 16.dp).widthIn(max = if (broad) 440.dp else 350.dp).graphicsLayer { scaleX = .86f + .14f * k; scaleY = scaleX; translationY = (1f - k) * 40.dp.toPx() }, shape = RoundedCornerShape(if (tight) 24.dp else 28.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 18.dp, border = BorderStroke(1.dp, Look.Edge)) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = if (tight) 14.dp else 20.dp, vertical = if (tight) 10.dp else 16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(if (tight) 6.dp else 8.dp)) {
                if (!tight) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    face(1, youMood, 54.dp); Text("v", fontSize = 15.sp, fontWeight = FontWeight.Black, color = Look.InkSoft); face(computerFace(level), themMood, 54.dp)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (tight && !tiny) face(1, youMood, 34.dp)
                    Text(title, Modifier.weight(1f, fill = false), fontSize = if (tight) 20.sp else 23.sp, lineHeight = if (tight) 24.sp else 27.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
                    if (tight && !tiny) face(computerFace(level), themMood, 34.dp)
                }
                // The scores, a row for each part of the match.
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Look.CreamDeep).padding(horizontal = 10.dp, vertical = 7.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Spacer(Modifier.weight(.9f))
                        for ((name, col) in listOf("You" to Ours.shirt, "Computer" to theirs)) Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)) {
                            Canvas(Modifier.size(9.dp)) { drawCircle(SafeBrush.radialGradient(listOf(col.lit(.35f), col, col.lit(-.3f)), center - Offset(size.width * .18f, size.height * .18f), size.width * .7f), size.width / 2) }
                            Text(name, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false)
                        }
                    }
                    for ((label, a, b) in parts) Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(label, Modifier.weight(.9f), fontSize = 13.sp, lineHeight = 15.sp, color = Look.InkSoft, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        for ((big, small) in listOf(a, b)) {
                            val score: @Composable () -> Unit = { Text(big, fontSize = if (small.isEmpty()) 14.sp else 19.sp, lineHeight = 22.sp, fontWeight = FontWeight.Black, color = if (small.isEmpty()) Look.InkSoft else Look.Ink, maxLines = 1, softWrap = false) }
                            val overs: @Composable () -> Unit = { if (small.isNotEmpty()) Text(small, fontSize = 13.sp, lineHeight = 15.sp, color = Look.InkSoft, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
                            if (stack) Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) { score(); overs() }
                            else Row(Modifier.weight(1f), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterHorizontally)) { score(); Box(Modifier.padding(bottom = 2.dp)) { overs() } }
                        }
                    }
                }
                Text(line, fontSize = if (tight) 13.sp else 14.sp, lineHeight = if (tight) 17.sp else 19.sp, color = Look.InkSoft, textAlign = TextAlign.Center)
                if (which == 2) { val t = Cricket.tallyAfter(m)
                    Row(Modifier.clip(CircleShape).background(Look.CreamDeep).padding(horizontal = 16.dp, vertical = if (tight) 4.dp else 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Won ${t[0]}", fontSize = 14.sp, fontWeight = FontWeight.Black); Text("·", color = Look.InkSoft); Text("Lost ${t[1]}", fontSize = 14.sp, fontWeight = FontWeight.Black)
                    } }
                LookButton(button, Modifier.fillMaxWidth().padding(top = 2.dp).semantics { contentDescription = button }, height = if (tight) 46.dp else 50.dp, onClick = onGo)
            }
        }
    }
}

/** The veil behind a card: it darkens the ground and catches every touch. */
@Composable
private fun BoxScope.CricketVeil(k: Float, words: String, content: @Composable BoxWithConstraintsScope.() -> Unit) =
    BoxWithConstraints(Modifier.matchParentSize().graphicsLayer { alpha = k.coerceIn(0f, 1f) }.background(Brush.verticalGradient(listOf(Color(0xFF0A1026).copy(alpha = .35f), Color(0xFF0A1026).copy(alpha = .72f))))
        .pointerInput(Unit) { awaitEachGesture { val d = awaitFirstDown(); d.consume(); while (true) { val e = awaitPointerEvent(); e.changes.forEach { it.consume() }; if (e.changes.none { it.pressed }) break } } }
        .semantics { contentDescription = words }, contentAlignment = Alignment.Center, content = content)

@Composable
private fun CricketCardSurface(k: Float, tight: Boolean, content: @Composable ColumnScope.() -> Unit) =
    Surface(Modifier.padding(if (tight) 10.dp else 16.dp).widthIn(max = 350.dp).graphicsLayer { scaleX = .86f + .14f * k; scaleY = scaleX; translationY = (1f - k) * 40.dp.toPx() }, shape = RoundedCornerShape(if (tight) 24.dp else 28.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 18.dp, border = BorderStroke(1.dp, Look.Edge)) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = if (tight) 14.dp else 20.dp, vertical = if (tight) 10.dp else 16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(if (tight) 6.dp else 8.dp), content = content)
    }

/**
 * The toss before a match. You call heads or tails, the coin spins and lands. If you win you choose to bat first or to chase;
 * if the computer wins it chooses. [onGo] is given true when you bat first.
 */
@Composable
private fun BoxScope.CricketTossCard(show: Boolean, s: CricketState, level: Int, onGo: (Boolean) -> Unit) {
    val k by animateFloatAsState(if (show) 1f else 0f, spring(dampingRatio = .75f, stiffness = 380f)); if (k < .01f) return
    var call by remember(s.seed) { mutableStateOf<Boolean?>(null) }; val spin = remember(s.seed) { Animatable(0f) }
    LaunchedEffect(call) { if (call != null) spin.animateTo(1f, tween(1300, easing = FastOutSlowInEasing)) }
    val coin = Cricket.coin(s); val landed = call != null && spin.value >= 1f; val won = landed && call == coin; val theyBat = Cricket.computerBatsFirst(s)
    val title = when { call == null -> "The toss"; !landed -> "Spinning..."; won -> "You won the toss!"; else -> "The computer won the toss" }
    val line = when { call == null -> "Call it: heads or tails?"; !landed -> "You called ${if (call == true) "heads" else "tails"}. Here it comes..."; won -> "It came down ${if (coin) "heads" else "tails"}. Bat first, or let the computer set a target and chase it?"
        else -> "It came down ${if (coin) "heads" else "tails"}. The computer ${if (theyBat) "bats first: watch its innings, then chase the target" else "bowls first: you bat and set the target"}." }
    CricketVeil(k, "$title. $line") {
        val tight = maxHeight < 520.dp
        CricketCardSurface(k, tight) {
            // The coin: it turns over and over, rising and falling, then shows the side it landed on.
            val turns = spin.value * 7.5f; val face = if (call == null) true else if (landed) coin else (turns.toInt() % 2 == 0)
            Box(Modifier.size(if (tight) 64.dp else 86.dp).graphicsLayer { scaleX = if (call == null || landed) 1f else abs(cos(turns * PIf)).coerceAtLeast(.08f); translationY = -sin(spin.value * PIf) * 30.dp.toPx() }, contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val r = size.minDimension / 2; drawCircle(Color.Black.copy(alpha = .18f), r, center + Offset(0f, 3.dp.toPx()))
                    drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFFFF0B0), Color(0xFFF2C14E), Color(0xFFB9811C)), center - Offset(r * .3f, r * .35f), r * 1.3f), r, center)
                    drawCircle(Color(0xFF8A5A10).copy(alpha = .55f), r * .80f, center, style = Stroke(r * .06f)); drawCircle(Color.White.copy(alpha = .45f), r * .96f, center, style = Stroke(r * .04f))
                }
                Text(if (face) "H" else "T", fontSize = if (tight) 26.sp else 34.sp, fontWeight = FontWeight.Black, color = Color(0xFF6E4508))
            }
            Text(title, fontSize = if (tight) 20.sp else 23.sp, lineHeight = if (tight) 24.sp else 27.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
            if (line.isNotEmpty()) Text(line, fontSize = if (tight) 13.sp else 14.sp, lineHeight = if (tight) 17.sp else 19.sp, color = Look.InkSoft, textAlign = TextAlign.Center)
            when {
                call == null -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    LookButton("Heads", Modifier.weight(1f).semantics { contentDescription = "Heads" }, height = 50.dp) { call = true }
                    LookButton("Tails", Modifier.weight(1f).semantics { contentDescription = "Tails" }, height = 50.dp) { call = false }
                }
                !landed -> Spacer(Modifier.height(50.dp))
                won -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    LookButton("Bat first", Modifier.weight(1f).semantics { contentDescription = "Bat first" }, height = 50.dp) { onGo(true) }
                    LookButton("Chase", Modifier.weight(1f).semantics { contentDescription = "Chase" }, height = 50.dp) { onGo(false) }
                }
                else -> { val b = if (theyBat) "Watch their innings" else "Bat"; LookButton(b, Modifier.fillMaxWidth().semantics { contentDescription = b }, height = 50.dp) { onGo(!theyBat) } }
            }
        }
    }
}

/** The computer's innings on a card: the score climbs ball by ball with the balls of the over beside it. Skip plays the rest at once. */
@Composable
private fun BoxScope.CricketInningsCard(show: Boolean, s: CricketState, theirs: Color, level: Int, onSkip: () -> Unit) {
    val k by animateFloatAsState(if (show) 1f else 0f, spring(dampingRatio = .75f, stiffness = 380f))
    var kept by remember { mutableStateOf(s) }; if (show) kept = s
    if (k < .01f) return
    val m = kept; val chase = m.innings == 1; val last = m.log.lastOrNull()
    val pop = remember { Animatable(1f) }
    LaunchedEffect(m.balls) { if (last != null && last > 0) { pop.snapTo(1f + .06f * last.coerceAtMost(6)); pop.animateTo(1f, spring(dampingRatio = .4f, stiffness = 420f)) } }
    val shout = when { last == null -> ""; last < 0 -> "Wicket!"; last == 6 -> "SIX!"; last == 4 -> "FOUR!"; last == 0 -> "Dot ball"; last == 1 -> "1 run"; else -> "$last runs" }
    val line = if (chase) "Target ${m.target}  ·  Needs ${m.needed} from ${m.ballsLeft}" else "${if (Cricket.isSuperOver(m)) "Super over" else "First innings"}  ·  ${m.ballsLeft} balls left"
    CricketVeil(k, "The computer is batting: ${m.runs} for ${m.wickets}. $line") {
        val tight = maxHeight < 520.dp
        CricketCardSurface(k, tight) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Canvas(Modifier.size(if (tight) 34.dp else 46.dp)) { drawFace(computerFace(level), center, size.width * .48f, if (last != null && last < 0) Mood.SAD else if (last != null && last >= 4) Mood.HAPPY else Mood.CALM) }
                Text("The computer bats", fontSize = if (tight) 19.sp else 22.sp, lineHeight = if (tight) 23.sp else 26.sp, fontWeight = FontWeight.Black)
            }
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Canvas(Modifier.padding(bottom = 12.dp).size(12.dp)) { drawCircle(SafeBrush.radialGradient(listOf(theirs.lit(.35f), theirs, theirs.lit(-.3f)), center - Offset(size.width * .18f, size.height * .18f), size.width * .7f), size.width / 2) }
                Text("${m.runs}/${m.wickets}", Modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value }, fontSize = if (tight) 38.sp else 48.sp, lineHeight = if (tight) 42.sp else 52.sp, fontWeight = FontWeight.Black)
                Text("${Cricket.oversText(m)} ov", Modifier.padding(bottom = 8.dp), fontSize = 15.sp, color = Look.InkSoft, fontWeight = FontWeight.Bold)
            }
            CricketOverRow(Modifier.fillMaxWidth().height(30.dp), m.thisOver)
            Text(shout, fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.Black, color = when { last == null -> Look.InkSoft; last < 0 -> Color(0xFFD8315B); last >= 4 -> Color(0xFF6A2CC8); else -> Look.InkSoft })
            Text(line, fontSize = 14.sp, lineHeight = 18.sp, color = Look.InkSoft, textAlign = TextAlign.Center)
            LookButton("Skip", Modifier.fillMaxWidth().semantics { contentDescription = "Skip" }, height = if (tight) 46.dp else 50.dp, onClick = onSkip)
        }
    }
}

/** How the ball was bowled, then the name of the shot, on a small dark label in the top left. [t] is seconds since it changed; [low] moves it under the timing card. */
private fun DrawScope.drawShotLabel(ink: TextMeasurer, text: String, t: Float, low: Boolean) {
    if (text.isEmpty() || t < 0f || t > 3.2f) return
    val a = glide(t, 0f, .18f) * (1f - glide(t, 2.7f, 3.2f)); if (a <= .01f) return
    val px = 13.dp.toPx(); val m = ink.measure(text, TextStyle(fontSize = (px / density / fontScale).sp, fontWeight = FontWeight.Black), softWrap = false, maxLines = 1)
    val radar = min(min(size.width * .125f, size.height * .12f), 56.dp.toPx()); val room = size.width - radar * 2 - 48.dp.toPx()
    val fit = min(1f, room / m.size.width.coerceAtLeast(1)); val h = px * 2.1f; val w = m.size.width * fit + h * .9f
    val o = Offset(12.dp.toPx(), 12.dp.toPx() + if (low) 64.dp.toPx() else 0f)
    drawRoundRect(Color(0xFF10182F).copy(alpha = .78f * a), o, Size(w, h), CornerRadius(h / 2)); drawRoundRect(Color(0xFFFFD34D).copy(alpha = .7f * a), o, Size(w, h), CornerRadius(h / 2), style = Stroke(1.2.dp.toPx()))
    readableText(ink, text, o + Offset(w / 2, h / 2), px * fit, Color.White, alpha = a)
}

/** The button that chooses how to play: levels, a team match, a super over or endless, all against the computer. */
@Composable
private fun CricketPlayTool(m: Modifier, store: TopGamesStore, gameId: String, play: CricketPlay, label: String, ready: Boolean) {
    var asking by remember { mutableStateOf(false) }
    ToolTile(m, Icons.Rounded.SportsCricket, label, ready = ready) { store.playTap(); asking = true }
    if (asking) AskCard("How would you like to play?", "Each way keeps its own game, so nothing is lost.",
        CricketPlay.entries.filter { it != play }.map { p -> p.label to { asking = false; store.playTap(); store.setCricketPlay(gameId, p) } } + ("Keep playing" to { asking = false })) { asking = false }
}

/** The goal as a level, an innings or a super over begins: one line on a dark band under the field map. [t] is seconds since it began. */
private fun DrawScope.drawGoalLine(ink: TextMeasurer, text: String, t: Float) {
    if (text.isEmpty() || t < 0f || t > 4.2f) return
    val a = glide(t, 0f, .35f) * (1f - glide(t, 3.6f, 4.2f)); if (a <= .01f) return
    val px = min(16.dp.toPx(), size.width * .042f); val m = ink.measure(text, TextStyle(fontSize = (px / density / fontScale).sp, fontWeight = FontWeight.Black), softWrap = false, maxLines = 1)
    val fit = min(1f, (size.width - 40.dp.toPx()) / m.size.width.coerceAtLeast(1)); val h = px * 2.3f; val w = m.size.width * fit + h * 1.1f
    val radar = min(min(size.width * .125f, size.height * .12f), 56.dp.toPx())
    val c = Offset(size.width / 2, min(radar * 2 + 30.dp.toPx() + h / 2, size.height * .42f) - (1f - glide(t, 0f, .35f)) * 12.dp.toPx())
    drawRoundRect(Color.Black.copy(alpha = .22f * a), c - Offset(w / 2, h / 2 - 3.dp.toPx()), Size(w, h), CornerRadius(h / 2))
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF26315A), Color(0xFF10182F)), c.y - h / 2, c.y + h / 2), c - Offset(w / 2, h / 2), Size(w, h), CornerRadius(h / 2), alpha = .9f * a)
    drawRoundRect(Color(0xFFFFD34D).copy(alpha = .85f * a), c - Offset(w / 2, h / 2), Size(w, h), CornerRadius(h / 2), style = Stroke(1.5.dp.toPx()))
    readableText(ink, text, c, px * fit, Color.White, alpha = a)
}

// ==================== FILMING ====================

private fun cameraHome(c: CricketScene, cut: Boolean) { val (e, t, z) = if (c.touring) tourView(c) else homeView(); if (cut) c.man.jump(e, t, z) }
/** High over the field, like the camera on a wire at a big match: the whole ground and all eleven fielders. It drifts slowly. */
private fun tourView(c: CricketScene): Triple<V3, V3, Float> {
    // Wide enough across for the deep fielders square of the wicket, and tall enough for the ones behind it, on any screen shape.
    val aspect = c.cam.w / c.cam.h.coerceAtLeast(1f); val zoom = min(.62f * aspect, .66f); val drift = sin(c.clock * .12f) * 5f
    return Triple(V3(drift, 78f, -46f), V3(0f, 0f, 6f), zoom)
}
/** Behind the batter, looking down the pitch at the bowler. */
private fun homeView() = Triple(V3(.18f, 2.15f, -4.7f), V3(.10f, 1.02f, 9f), 1.16f)

/** Keeps the camera on what matters: behind the batter, then after the ball, then across the pitch for the runners. */
private fun film(c: CricketScene, stage: Stage, dt: Float) {
    val p = c.play
    if (c.touring && stage == Stage.WAIT) { val (e, t, z) = tourView(c); c.man.follow(e, t, z, dt, 2.6f); return }
    if (p == null || stage != Stage.PLAY && stage != Stage.PAUSE) { val (e, t, z) = homeView(); val near = if (stage == Stage.BALL && c.t > -.4f) .25f else 0f; c.man.follow(e + V3(0f, -near * .4f, near), t + V3(0f, -near * .3f, 0f), z, dt, 4f); return }
    if (c.t < .10f) return
    val running = p.ending == Ending.FIELDED || p.ending == Ending.DROPPED
    // While they run: side on to the pitch so both batters are seen to cross. A ball hit a long way cuts to them while it rolls,
    // back to the fielder as he gets to it and throws, then to the batters again.
    val runners = running && c.runs > 0 && (c.t > p.metAt + .75f || p.metAt > 2.3f && c.t in 1.25f..(p.metAt - .6f))
    val side = if (p.path.last().x > 0) -1f else 1f
    // Square on to the pitch on a wide screen; on a tall one from fine leg, so the pitch runs up the screen and the batters are bigger.
    val tall = c.cam.h > c.cam.w * 1.15f
    val sideEye = if (tall) V3(side * 12f, 7f, -6f) else V3(side * 21f, 8.5f, 10f); val sideTo = if (tall) V3(0f, .6f, 8f) else V3(0f, .6f, 10f)
    val b = p.ball(min(c.t, p.metAt + .4f)); val far = hypot(b.x, b.z).coerceAtLeast(.5f); val last = p.path.last(); val way = if (far > 4f) V3(b.x / far, 0f, b.z / far) else V3(last.x, 0f, last.z).unit()
    // A high ball: the camera climbs with it and looks between the ball and its shadow, so both stay in the picture with the grass and the rope.
    val back = 7f + far * .10f; val eye = V3(way.x * (far * .52f - back), 3.4f + far * .10f + b.y * .50f, way.z * (far * .52f - back))
    val dist = far * .48f + back; val zoom = min(1.55f + far * .011f, dist / (b.y * 1.5f + 6f)).coerceAtLeast(.5f); val at = V3(b.x, b.y * .56f + .3f, b.z)
    // The first look at the runners after the fielder has the ball glides there, as before; the other changes cut.
    if (runners != c.onRunners) { val glide = runners && c.t > p.metAt; c.onRunners = runners; if (!glide) { if (runners) c.man.jump(sideEye, sideTo, 1.02f) else c.man.jump(eye, at, zoom) } }
    if (runners) c.man.follow(sideEye, sideTo, 1.02f, dt, 3.4f) else c.man.follow(eye, at, zoom, dt, 4.6f)
}

// ==================== DRAWING ====================

private fun arc(z0: Float, z1: Float, r: Float): List<V3> {
    fun half(z: Float) = kotlin.math.sqrt((r * r - (z - Cricket.MIDDLE) * (z - Cricket.MIDDLE)).coerceAtLeast(0f))
    val n = 5
    return List(n + 1) { val z = z0 + (z1 - z0) * it / n; V3(half(z), 0f, z) } + List(n + 1) { val z = z1 + (z0 - z1) * it / n; V3(-half(z), 0f, z) }
}
private val Stripes = List(16) { i -> val w = Cricket.ROPE * 2 / 16; arc(Cricket.MIDDLE - Cricket.ROPE + i * w, Cricket.MIDDLE - Cricket.ROPE + (i + 1) * w, Cricket.ROPE) }
private val Rope = List(97) { val a = it * 2 * PIf / 96; V3(sin(a) * Cricket.ROPE, .10f, Cricket.MIDDLE + cos(a) * Cricket.ROPE) }
private val Whole = List(64) { val a = it * 2 * PIf / 64; V3(sin(a) * 72f, 0f, Cricket.MIDDLE + cos(a) * 72f) }
private val Inner = List(64) { val a = it * 2 * PIf / 64; V3(sin(a) * 27f, 0f, Cricket.MIDDLE + cos(a) * 27f) }
private fun flat(x0: Float, z0: Float, x1: Float, z1: Float) = listOf(V3(x0, 0f, z0), V3(x1, 0f, z0), V3(x1, 0f, z1), V3(x0, 0f, z1))
private val Strip = flat(-1.55f, -2.2f, 1.55f, Cricket.PITCH + 2.2f)
private val Specks = Random(5).let { r -> List(90) { Triple(V3((r.nextFloat() - .5f) * 2.9f, 0f, -1.8f + r.nextFloat() * 23f), r.nextFloat(), r.nextBoolean()) } }
private val Tufts = Random(8).let { r -> List(120) { val x = 1.7f + r.nextFloat() * 5f; Triple(V3(if (r.nextBoolean()) x else -x, 0f, -3f + r.nextFloat() * 20f), r.nextFloat(), r.nextBoolean()) } }
private val work = Path()

private fun DrawScope.drawGroundAndPitch(cam: SportCamera) {
    val hz = cam.horizon.coerceIn(-10f, size.height)
    cam.ground(Whole, work)?.let { drawPath(it, Brush.verticalGradient(listOf(Color(0xFF1C5C33), Color(0xFF2B7A42)), hz, size.height)) }
    Stripes.forEachIndexed { i, s -> cam.ground(s, work)?.let { drawPath(it, if (i % 2 == 0) Color(0xFF3F9F50) else Color(0xFF52B45F)) } }
    // Light falls on the middle and fades outwards.
    cam.ground(Whole, work)?.let { drawPath(it, Brush.verticalGradient(0f to Color(0xFF0B2A3A).copy(alpha = .42f), .25f to Color(0xFF0B2A3A).copy(alpha = .10f), 1f to Color.Transparent, startY = hz, endY = size.height)) }
    for (i in Inner.indices step 2) cam.line(this, Inner[i], Inner[i].to(Inner[(i + 1) % 64], .55f), .16f, Color.White.copy(alpha = .75f))
    for ((p, k, light) in Tufts) if (cam.sees(p, 1.2f) && cam.scale(p) > 70f) { val s = cam.scale(p); val o = cam.at(p); drawLine(if (light) Color(0xFF7FD07F).copy(alpha = .6f) else Color(0xFF2E8443).copy(alpha = .7f), o, o + Offset(s * .012f * (k - .5f), -s * (.020f + .020f * k)), s * .010f, StrokeCap.Round) }
    cam.ground(Strip, work)?.let { drawPath(it, Brush.verticalGradient(listOf(Color(0xFFCBB078), Color(0xFFDFC893)), hz, size.height)) }
    for (w in listOf(.55f, .25f)) cam.ground(flat(-w, 2.2f, w, 17.9f), work)?.let { drawPath(it, Color(0xFFEDDDB0).copy(alpha = .22f)) }
    for ((x, z) in listOf(0f to 5.5f, .2f to 14.4f, -.5f to 1.2f, .5f to 19f)) cam.ground(List(30) { val a = it * 2 * PIf / 30; V3(x + sin(a) * .75f, 0f, z + cos(a) * 1.25f) }, work)?.let { drawPath(it, Color(0xFFA8854F).copy(alpha = .15f)) }
    for ((p, k, light) in Specks) if (cam.sees(p, 1.2f)) { val s = cam.scale(p); if (s > 60f) drawOval(if (light) Color(0xFFF3E6C0).copy(alpha = .5f) else Color(0xFF93713F).copy(alpha = .45f), cam.at(p), Size(s * (.02f + .05f * k), s * (.006f + .012f * k))) }
    for ((z, d) in listOf(0f to 1f, Cricket.PITCH to -1f)) {
        val white = Color.White.copy(alpha = .92f)
        cam.line(this, V3(-1.32f, 0f, z), V3(1.32f, 0f, z), .05f, white); cam.line(this, V3(-1.85f, 0f, z + d * 1.22f), V3(1.85f, 0f, z + d * 1.22f), .05f, white)
        for (x in listOf(-1.32f, 1.32f)) cam.line(this, V3(x, 0f, z - d * 1.3f), V3(x, 0f, z + d * 1.22f), .05f, white)
    }
    var i = 0; while (i < 96) { val a = Rope[i]; val b = Rope[i + 1]; if (cam.sees(a, 1f) && cam.sees(b, 1f)) { cam.line(this, a.copy(y = .0f), b.copy(y = 0f), .5f, Color.Black.copy(alpha = .25f)); cam.line(this, a, b, .34f, if (i % 6 < 3) Color(0xFFF7F4EC) else Color(0xFFE0455C)) }; i++ }
}

/** Three stumps and two bails. [broken] is seconds since they were hit; [from] the way the ball came, -1 or 1 along the pitch. */
private fun DrawScope.drawStumps(cam: SportCamera, z: Float, broken: Float?, from: Float) {
    if (!cam.sees(V3(0f, 0f, z), .8f)) return
    val s = cam.scale(V3(0f, .3f, z)); val b = broken ?: 0f
    if (broken == null) { val o = cam.at(V3(0f, 0f, z)); drawOval(Color.Black.copy(alpha = .28f), o - Offset(s * .17f, s * .025f), Size(s * .36f, s * .06f)) }
    for (i in -1..1) {
        val fall = if (broken == null) 0f else min(1.5f, b * (4.2f + i * .9f)); val away = if (broken == null) 0f else min(1.1f, b * (1.7f + .5f * i)); val hop = if (broken == null) 0f else (b * (1.6f + .3f * i) - 4.9f * b * b).coerceAtLeast(0f)
        val foot = V3(i * .095f + (if (broken == null) 0f else i * min(.5f, b * .8f)), hop, z + from * away); val top = foot + V3(i * sin(fall) * .2f, Cricket.STUMPS_TALL * cos(fall), from * Cricket.STUMPS_TALL * sin(fall)); val w = .038f
        cam.line(this, foot, top, w, Color(0xFFB98342), StrokeCap.Round); cam.line(this, foot.to(top, .02f) - V3(.008f, 0f, 0f), top - V3(.008f, 0f, 0f), w * .38f, Color(0xFFFCE3AE), StrokeCap.Round)
        cam.line(this, foot.to(top, .72f), foot.to(top, .86f), w * 1.04f, Color(0xFF2467E0))
    }
    for (i in listOf(-1f, 1f)) {
        val c = if (broken == null) V3(i * .048f, Cricket.STUMPS_TALL + .012f, z) else V3(i * (.048f + b * .7f), (Cricket.STUMPS_TALL + b * (2.6f + i * .4f) - 4.9f * b * b).coerceAtLeast(.02f), z + from * b * (1.1f + .3f * i))
        val a = b * 13f * i; val d = V3(cos(a) * .05f, sin(a) * .05f, 0f); val lit = if (broken != null) Color(0xFFFF4A4A) else Color(0xFFF0CE8C)
        if (broken != null && b < .9f) drawCircle(Color(0xFFFF6A5A).copy(alpha = .30f * (1f - b)), s * .16f, cam.at(c)); cam.line(this, c - d, c + d, .028f, lit, StrokeCap.Round)
    }
}

private class Seen(val far: Float, val draw: () -> Unit)

private fun DrawScope.drawCricket(c: CricketScene, arena: Arena, ink: TextMeasurer, stage: Stage) {
    val cam = c.cam; val t = c.t; val time = c.clock; val p = c.play
    arena.draw(this, cam, time, c.joy); drawGroundAndPitch(cam)
    val all = ArrayList<Seen>(24)
    val floor = 24.dp.toPx(); val cap = 2.0f + 1.1f * c.tour
    fun grow(at: V3) = (floor / (cam.scale(at + V3(0f, .9f, 0f)) * 1.8f).coerceAtLeast(.01f)).coerceIn(1f, cap)
    fun person(at: V3, face: Float, pose: Pose, kit: Kit, bat: Boolean = false, ball: Color? = null, left: Boolean = false) { if (cam.sees(at, .9f)) { val big = c.grown(kit, grow(at)); all += Seen(cam.far(at)) { drawFigure(cam, at, face, pose, big, withBat = bat, ball = ball, ink = ink, left = left) } } }
    fun towards(a: V3, b: V3) = atan2(b.x - a.x, b.z - a.z)
    val leather = Color(0xFFF6F2EA); val ball = c.ballNow(); val fieldKits = if (!c.homeBats) OurField else c.theirMen; val batKits = if (!c.homeBats) c.theirBat to c.theirBat2 else Ours to OursToo
    val done = p != null && (p.ending == Ending.FIELDED || p.ending == Ending.DROPPED); val pt = if (p != null) t else 0f

    // The field view: a ring of the fielding side's colour under each of the eleven.
    val bowlerAt = V3(c.ball.x0 + .12f, 0f, Cricket.RELEASE_Z + .64f + 8.5f)
    val fieldCol = if (!c.homeBats) Ours.shirt else c.theirs
    if (c.tour > .02f) c.men.forEachIndexed { i, m0 -> val m = if (i == 0) bowlerAt else m0; if (cam.sees(m, 2f)) { val r = .85f * grow(m)
        cam.ground(List(20) { val a = it * 2 * PIf / 20; V3(m.x + sin(a) * r, .01f, m.z + cos(a) * r) }, work)?.let { drawPath(it, fieldCol.copy(alpha = .60f * c.tour)); drawPath(it, Color.White.copy(alpha = .95f * c.tour), style = Stroke(1.6.dp.toPx())) } } }
    // Where the ball will bounce, so there is time to think.
    if (p == null && stage == Stage.BALL && t > -.9f && t < c.ball.bounceAt) drawSpot(cam, V3(c.ball.bx, 0f, c.ball.bz), time, if (c.ball.style == 3) Color(0xFF8CF0FF) else if (c.ball.style == 1) Color(0xFFB8FF9C) else Color(0xFFFFD34D), if (c.ball.style == 2) c.ball.swing.let { if (it > 0) 1f else -1f } else if (c.ball.style == 3) c.ball.turn.let { if (it > 0) 1f else -1f } else 0f, glide(t, -.9f, -.5f))

    // The bowler.
    run {
        val body = Cricket.RELEASE_Z + .64f; val x = c.ball.x0 + .12f
        if (p == null || done.not() && pt < 99f || pt < .5f) {
            val u = if (p == null) (if (stage == Stage.PAUSE) 2f else t) else 9f
            val before = ((-.17f - u) * 5.2f).coerceIn(0f, 8.5f)
            when {
                stage == Stage.WAIT || u < -8f -> person(V3(x, 0f, body + 8.5f), PIf, Moves.idle(time), fieldKits[0], ball = leather)
                u < -.62f -> person(V3(x, 0f, body + before), PIf, Moves.idle(time).mix(Moves.run((2.34f - before) / 2.35f + .02f, .9f), glide(8.5f - before, 0f, 1.1f)), fieldKits[0], ball = leather)
                u < .70f -> person(V3(x, 0f, body + before), PIf, Moves.bowl.at(u).with(nod = .085f * glide(u, -.42f, -.12f) - .30f * glide(u, .05f, .36f)), fieldKits[0], ball = if (u < -.01f) leather else null)
                else -> { val at = V3(x, 0f, body - 2.05f); person(if (p == null) at else at.to(V3(.5f, 0f, Cricket.PITCH + .5f), if (done) glide(pt, .2f, 1.8f) else 0f), if (ball != null) towards(at, ball) else PIf, if (c.out && pt > 0f || c.out && p == null) Moves.cheer(time) else Moves.ready(time), fieldKits[0]) }
            }
        } else { val a = V3(x, 0f, body - 2.05f); val b = V3(.55f, 0f, Cricket.PITCH + .6f); val k = glide(pt, .3f, 1.9f); person(a.to(b, k), if (k < 1f && k > 0f) towards(a, b) else ball?.let { towards(b, it) } ?: PIf, if (k < 1f) Moves.run(pt * 2.2f, .7f) else Moves.ready(time), fieldKits[0]) }
    }
    // The umpire signals: both arms up for six, one arm for four, a finger for out.
    run { val six = c.revealed && p?.ending == Ending.SIX; val four = c.revealed && p?.ending == Ending.FOUR; val pose = Moves.idle(time).let { if (six) it.with(lh = V3(-.22f, 1.95f, .05f), rh = V3(.22f, 1.95f, .05f)) else if (four) it.with(rh = V3(.55f, 1.25f + .1f * sin(time * 9f), .25f + .2f * cos(time * 9f))) else if (c.out && c.revealed) it.with(rh = V3(.12f, 1.95f, .18f)) else it }; person(V3(-.55f, 0f, Cricket.PITCH + 2.4f), PIf, pose, Official) }
    // The others in the field.
    c.men.forEachIndexed { i, m ->
        if (i == 0 || i == 1 && p == null && cam.far(m) < 6f) return@forEachIndexed
        val kit = fieldKits[i % fieldKits.size]
        if (p == null) { person(m, towards(m, V3(0f, 0f, 1f)), if (c.out) Moves.cheer(time, i * .7f) else if (t > -.5f) Moves.ready(time + i) else Moves.idle(time + i * 1.3f), kit); return@forEachIndexed }
        if (i == p.who) {
            val to = p.path[((p.metAt / Cricket.STEP).toInt()).coerceAtMost(p.path.lastIndex)].copy(y = 0f); val way = to - m; val far = way.length; val stop = if (far > .7f) m + way * ((far - .45f) / far) else m; val go = ((pt - .22f) / (p.metAt - .30f).coerceAtLeast(.1f)).coerceIn(0f, 1f)
            val at = if (p.ending == Ending.SIX || p.ending == Ending.FOUR) m.to(to, (go * .86f)) else m.to(stop, go); val face = if (pt < p.metAt + .2f && far > .8f) towards(m, to) else if (ball != null && pt > p.metAt + .5f || done) towards(at, V3(0f, 0f, if (p.toBowler) Cricket.PITCH else 0f)) else towards(at, ball ?: V3.Zero)
            val high = p.ending == Ending.CAUGHT || p.ending == Ending.DROPPED && pt < p.path.lastIndex * Cricket.STEP + .2f; val metY = p.path.last().y
            val pose = when {
                pt > p.metAt + .25f && p.ending == Ending.CAUGHT -> Moves.cheer(time); p.ending == Ending.SIX && pt > p.metAt || p.ending == Ending.FOUR && pt > p.metAt -> Moves.sad
                high && pt > p.metAt - .4f -> if (metY > 1.2f) Moves.catchIt.at(pt - p.metAt) else Moves.pickUp.at(pt - p.metAt)
                done && pt > p.metAt + .18f -> Moves.throwIt.at(pt - p.metAt - .55f); done && pt > p.metAt - .24f -> Moves.pickUp.at(pt - p.metAt)
                go > 0f && go < 1f && far > .6f -> Moves.run((at - m).length / 2.55f, (far / p.metAt.coerceAtLeast(.4f) / 6f).coerceIn(.4f, 1f)); else -> Moves.ready(time)
            }
            person(at, face, pose, kit, ball = if (pt > p.metAt && (p.ending == Ending.CAUGHT || done && pt < p.metAt + .55f)) leather else null)
        } else if (i == 1) { val end = V3(-.5f, 0f, -.7f); val k = glide(pt, .25f, 1.7f); person(m.to(end, k), if (ball != null) towards(end, ball) else 0f, if (c.out) Moves.cheer(time) else if (k < 1f && k > .02f) Moves.run(pt * 2.3f, .8f) else Moves.ready(time), kit) }
        else { val drift = if (ball != null) { val w = p.path.last() - m; m + w.copy(y = 0f).unit() * (min(3.2f, w.flat * .3f) * glide(pt, .4f, 2.2f)) } else m; person(drift, towards(drift, p.ball(pt)), if (c.out && c.revealed) Moves.cheer(time, i * .7f) else if (pt in .4f..2.2f) Moves.run(pt * 1.8f + i, .35f) else Moves.ready(time + i), kit) }
    }
    // Batters and stumps.
    val sw = c.swung; val guardAt = V3(-.50f, 0f, 1.02f); val meet = c.strike?.from ?: c.ball.at(c.ball.timeAt(Cricket.MEET)); val swingT = if (p != null) pt + Cricket.SWING else if (sw != null && sw < 90f) (if (stage == Stage.PAUSE) t + 1f else t - sw) else 0f
    val moved = if (sw == null || sw > 90f) 0f else glide(swingT, -.02f, Cricket.SWING); val to = V3((meet.x - c.sweet.z).coerceIn(-1.05f, -.18f), 0f, (meet.z + c.sweet.x).coerceIn(.35f, 2.1f)); val stand = guardAt.to(to, moved)
    val total = if (p == null || p.ending == Ending.CAUGHT) 0f else if (done) c.runs.toFloat() else 2f
    val gone = if (p == null || total == 0f) 0f else ((pt - .35f) / Cricket.RUN).coerceIn(0f, if (c.extra && !p.extraWorks) min(total, (p.backAt - .35f) / Cricket.RUN).coerceAtMost(total - .06f) else if (done) total else min(2f, p.metAt / Cricket.RUN + .3f))
    val leg = gone % 2f; val along = if (leg <= 1f) leg else 2f - leg; val outward = leg < 1f; val moving = gone > 0f && (gone < total && done || !done && !c.revealed) && !(c.out && c.revealed)
    if (gone > 0f) {
        person(V3(-1.05f, 0f, 1.1f + along * 17.9f), if (outward) 0f else PIf, if (moving) Moves.batRun(along * 17.9f / 2.55f) else if (c.out) Moves.sad.with(bat = V3(0f, -.9f, .3f)) else if (c.revealed && c.joyGoal > .6f) Moves.cheer(time * .6f).with(bat = V3(.1f, .95f, 0f)) else Moves.idle(time).with(bat = V3(.1f, -.95f, .25f)), batKits.first, bat = true)
        person(V3(1.15f, 0f, 19f - along * 17.9f), if (outward) PIf else 0f, if (moving) Moves.batRun(along * 17.9f / 2.55f + .4f) else Moves.idle(time + 2f).with(bat = V3(.1f, -.95f, .25f)), batKits.second, bat = true)
    } else {
        val ready = glide(t, -.55f, -.15f); val pose = if (c.out && (stage == Stage.PAUSE || c.revealed) && t > .5f) Moves.stand.mix(Moves.sad, 1f).with(bat = V3(.2f, -.95f, .1f)) else if (sw != null && sw < 90f) c.stroke.at(swingT) else if (p == null && (stage == Stage.BALL) || sw == 99f && stage == Stage.BALL) Moves.guard(time).mix(Moves.lifted, ready) else Moves.guard(time)
        // Transfer weight over the leading foot. Keep the back toe close to its
        // crease as the pelvis travels to the ball, then let the heel pivot.
        val load = if (sw != null && sw < 90f) 1f - glide(swingT, Cricket.SWING, .46f) else 0f
        val reach = stand - guardAt
        val front = sin(moved * PIf).coerceAtLeast(0f)
        val planted = pose.with(
            lf = pose.v(14) + V3(0f, .09f * front, 0f),
            rf = pose.v(17) + V3(reach.z.coerceIn(-.27f,.27f) * load, 0f, -reach.x.coerceIn(-.22f,.22f) * load),
            hip = pose.v(0) + V3(-.04f * front, -.044f * front, 0f),
            hipTurn = pose.f[6] - .14f * front, turn = pose.f[7] + .10f * front)
        all += Seen(cam.far(stand)) { drawFigure(cam, stand, PIf / 2, planted, batKits.first, withBat = true, ink = ink) }
        person(V3(1.35f, 0f, 19.2f - (if (p == null && t > -.2f) glide(t, -.2f, .6f) * .8f else 0f)), PIf + .5f, Moves.idle(time + 2f).with(bat = V3(.15f, -.95f, .35f)), batKits.second, bat = true)
    }
    all += Seen(cam.far(V3(0f, 0f, 0f))) { drawStumps(cam, 0f, if (c.brokenFar) null else c.broken, -1f) }; all += Seen(cam.far(V3(0f, 0f, Cricket.PITCH))) { drawStumps(cam, Cricket.PITCH, if (c.brokenFar) c.broken else null, 1f) }

    // The ball with its shadow and a light tail.
    if (ball != null && !(stage == Stage.PAUSE && p == null && !c.out)) all += Seen(cam.far(ball) - .05f) {
        val s = cam.scale(ball); val r = maxOf(s * .064f, 4.1.dp.toPx()); val o = cam.at(ball); val g = V3(ball.x, 0f, ball.z); val lift = ball.y
        if (cam.sees(g, .5f) && hypot(ball.x, ball.z - Cricket.MIDDLE) < 70f) { val q = cam.at(g); val w = maxOf(cam.scale(g) * .075f, 3.dp.toPx()) * (1f + lift * .05f); drawOval(Color.Black.copy(alpha = (.45f - lift * .012f).coerceAtLeast(.16f)), q - Offset(w, w * .34f), Size(w * 2, w * .68f)) }
        val n = c.trail.size; for (i in 0 until n) { val q = c.trail[i]; if (cam.sees(q, .6f)) { val k = i / n.toFloat(); val rr = maxOf(cam.scale(q) * .058f, 2.6.dp.toPx()) * (.25f + .7f * k); drawCircle((if (c.ball.style == 3) Color(0xFF9AF2FF) else Color(0xFFFFF1C0)).copy(alpha = .05f + .26f * k), rr, cam.at(q)) } }
        drawCircle(Color.White.copy(alpha = .16f), r * 1.9f, o); drawSportBall(o, r, leather)
        if (r > 5.dp.toPx()) { val a = time * 14f; drawArc(Color(0xFFC0392B), a * 57f, 110f, false, o - Offset(r * .62f, r * .62f), Size(r * 1.24f, r * 1.24f), style = Stroke(r * .13f)) }
    }
    // Flags wave in the crowd after a boundary or a wicket.
    if (c.joy > .2f) for (i in 0 until 30) { val a = i * 2 * PIf / 30 + .05f; val base = V3(sin(a) * 73.6f, 1.5f + (i % 3) * .8f, Cricket.MIDDLE + cos(a) * 73.6f); if (cam.sees(base, 3f)) all += Seen(cam.far(base)) { drawCricketFlag(cam, base, a, time * 1.1f + i * .37f, if (i % 2 == 0) Ours.shirt else c.theirs, c.joy) } }
    all.sortByDescending { it.far }; for (a in all) a.draw()
    // Where the ball crossed the rope: rings run out over the grass.
    c.crossAt?.let { x -> val u = time - c.partyAt; if (u in 0f..1.1f) for (k in 0..2) { val q = u * 1.3f - k * .22f; if (q in 0f..1f) { val rr = 1.2f + 9f * q
        cam.ground(List(28) { val a = it * 2 * PIf / 28; V3(x.x + sin(a) * rr, .02f, x.z + cos(a) * rr) }, work)?.let { drawPath(it, (if (c.party == 6) Color(0xFFFFD34D) else Color(0xFF8FD8FF)).copy(alpha = (1f - q) * .85f), style = Stroke(4.dp.toPx() * (1f - q) + 1f)) } } } }
    // Every fielder named in the field view.
    // Every fielder named in the field view; a name that would sit on another goes under the player's feet instead.
    if (c.tour > .02f) { val px = 13.dp.toPx(); val taken = ArrayList<Rect>(11); c.men.forEachIndexed { i, m0 -> val m = if (i == 0) bowlerAt else m0; if (cam.sees(m, 2f)) { val g = grow(m); val name = c.names.getOrElse(i) { "" }; val half = name.length * px * .34f + 4.dp.toPx()
        val top = cam.at(m + V3(0f, 1.9f * g, 0f)) - Offset(0f, px * 1.1f); val foot = cam.at(m); val side = half + px * 1.2f
        fun box(o: Offset) = Rect(o.x - half, o.y - px * .7f, o.x + half, o.y + px * .7f)
        fun clash(o: Offset): Float { val b = box(o); return taken.sumOf { t -> val r = t.intersect(b); if (r.width > 0f && r.height > 0f) (r.width * r.height).toDouble() else 0.0 }.toFloat() }
        val at = listOf(top, foot + Offset(0f, px * 1.5f), foot + Offset(side, -px * .4f), foot + Offset(-side, -px * .4f), top - Offset(0f, px * 1.4f), foot + Offset(0f, px * 2.9f)).minByOrNull { clash(it) } ?: top
        taken += box(at); readableText(ink, name, at, px, Color.White, alpha = c.tour) } } }
    // A burst of light where the bat met it well.
    val hit = c.strike; if (p != null && hit != null && pt < .22f && hit.clean > .6f && cam.sees(hit.from)) { val k = pt / .22f; val o = cam.at(hit.from); val s = cam.scale(hit.from); for (i in 0 until 9) { val a = i * 2 * PIf / 9 + .3f; val d = Offset(cos(a), sin(a)); drawLine(Color(0xFFFFF3B8).copy(alpha = 1f - k), o + d * (s * (.12f + .35f * k)), o + d * (s * (.22f + .62f * k)), s * .028f * (1f - k) + 1f, StrokeCap.Round) }
        // The middle of the bat: a white ring of light.
        if (time - c.shakeAt < .3f) { drawCircle(Color.White.copy(alpha = (1f - k) * .9f), s * (.10f + .55f * k), o, style = Stroke(s * .05f * (1f - k) + 1f)); drawCircle(Color.White.copy(alpha = (1f - k) * .5f), s * .12f * (1f - k), o) } }
    // An edge: a few splinters and a puff, no light.
    if (p != null && hit != null && pt < .30f && hit.clean <= .42f && cam.sees(hit.from)) { val k = pt / .30f; val o = cam.at(hit.from); val s = cam.scale(hit.from); for (i in 0 until 6) { val a = i * 1.7f + 2.1f; val d = Offset(cos(a), sin(a) - .3f * k); drawLine((if (i % 2 == 0) Color(0xFFE9D5A8) else Color(0xFFB98342)).copy(alpha = 1f - k), o + d * (s * (.05f + .25f * k)), o + d * (s * (.09f + .32f * k)), s * .018f + 1f, StrokeCap.Round) }; drawCircle(Color(0xFFD9CDB8).copy(alpha = .35f * (1f - k)), s * (.06f + .14f * k), o) }
}

private const val CricketShake = .32f

/** What a boundary leaves behind: when, where the ball crossed the rope and, for a six, how far it went. */
private fun boundary(c: CricketScene, p: Play, kind: Int) {
    c.party = kind; c.partyAt = c.clock
    val rope = p.path.indexOfFirst { hypot(it.x, it.z - Cricket.MIDDLE) >= Cricket.ROPE }; c.crossAt = p.path.getOrNull(rope)
    c.landing = if (kind == 6 && rope >= 0) (p.path.drop(rope).firstOrNull { it.y < 2.3f } ?: p.path.last()).let { hypot(it.x, it.z - 1.2f) } else 0f
}

/** A flag on a pole, held up in the crowd. [a] is the angle round the ground, [joy] how hard it waves. */
private fun DrawScope.drawCricketFlag(cam: SportCamera, base: V3, a: Float, time: Float, col: Color, joy: Float) {
    val top = base + V3(0f, 3.1f, 0f); cam.line(this, base, top, .08f, Color(0xFFEDE6D2), StrokeCap.Round)
    val along = V3(cos(a), 0f, -sin(a)); val out = V3(sin(a), 0f, cos(a)); val n = 6; val long = 2.2f; val deep = 1.3f; val k0 = joy.coerceIn(.3f, 1f)
    val upper = ArrayList<Offset>(n + 1); val lower = ArrayList<Offset>(n + 1)
    for (i in 0..n) { val k = i / n.toFloat(); val w = sin(time * (5f + 4f * k0) - k * 4.4f) * .34f * k * k0; val q = top + along * (long * k) + out * (w * .8f) + V3(0f, w * .4f, 0f); upper += cam.at(q); lower += cam.at(q - V3(0f, deep, 0f)) }
    val path = Path().apply { moveTo(upper[0].x, upper[0].y); for (q in upper.drop(1)) lineTo(q.x, q.y); for (q in lower.asReversed()) lineTo(q.x, q.y); close() }
    drawPath(path, Brush.linearGradient(listOf(col.lit(.25f), col, col.lit(-.25f)), upper[0], lower.last())); drawPath(path, Color.White.copy(alpha = .85f), style = Stroke(1.dp.toPx()))
    val mid = Path().apply { for (i in 0..n) { val q = upper[i] + (lower[i] - upper[i]) * .42f; if (i == 0) moveTo(q.x, q.y) else lineTo(q.x, q.y) }; for (i in n downTo 0) { val q = upper[i] + (lower[i] - upper[i]) * .58f; lineTo(q.x, q.y) }; close() }
    drawPath(mid, Color.White.copy(alpha = .9f))
}

/** The band behind "Four!" or "Six!": it sweeps in, a light runs along it, and it sweeps out. */
private fun DrawScope.drawBanner(t: Float, kind: Int, at: Offset, big: Float) {
    if (t < 0f || t > 2.2f) return
    val inn = glide(t, 0f, .20f); val gone = glide(t, 1.85f, 2.2f); val h = big * 1.30f; val w = size.width * 1.6f
    val col = if (kind == 6) Color(0xFF6A2CC8) else Color(0xFF1C64D8); val edge = if (kind == 6) Color(0xFFFFD34D) else Color(0xFFBFE6FF)
    rotate(-5f, at) {
        val x = at.x - w / 2 - (1f - inn) * size.width * 1.4f + gone * size.width * 1.4f; val top = at.y - h / 2
        drawRect(Color.Black.copy(alpha = .28f), Offset(x, top + h * .14f), Size(w, h))
        drawRect(Brush.verticalGradient(listOf(col.lit(.28f), col, col.lit(-.38f)), top, top + h), Offset(x, top), Size(w, h))
        for (i in 0 until 14) { val sx = x + i * w / 14f; drawRect(Color.White.copy(alpha = .06f), Offset(sx, top), Size(w / 28f, h)) }
        drawRect(edge, Offset(x, top), Size(w, h * .07f)); drawRect(edge, Offset(x, top + h * .93f), Size(w, h * .07f))
        val sweep = at.x + (glide(t, .15f, 1.2f) - .5f) * size.width * 1.5f
        drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color.White.copy(alpha = .40f), Color.Transparent), sweep - h, sweep + h), Offset(x, top), Size(w, h))
    }
}

private val FireColours = listOf(Color(0xFFFFD34D), Color(0xFFFF5C8A), Color(0xFF6FE3FF), Color(0xFF8CF0B0), Color(0xFFFFFFFF), Color(0xFFFF9C3D))
/** Fireworks over the stands for a six. [t] is seconds since the ball crossed the rope. */
private fun DrawScope.drawFireworks(t: Float, seed: Int) {
    if (t < 0f || t > 3.4f) return
    val r = Random(seed * 13 + 5); val dot = 2.4.dp.toPx(); val fall = 44.dp.toPx()
    for (b in 0 until 8) {
        val start = b * .27f + r.nextFloat() * .12f; val c = Offset(size.width * (.08f + .84f * r.nextFloat()), size.height * (.06f + .30f * r.nextFloat())); val col = FireColours[r.nextInt(FireColours.size)]
        val big = min(size.width, size.height) * (.11f + .07f * r.nextFloat()); val n = 22 + r.nextInt(10); val u = t - start - .3f
        if (u < -.3f || u > 1.5f) continue
        if (u < 0f) { val k = (u + .3f) / .3f; val from = Offset(c.x, size.height * .62f); val q = from + (c - from) * k; drawLine(col.copy(alpha = .8f), q, q + Offset(0f, 26.dp.toPx() * (1f - .6f * k)), dot * .8f, StrokeCap.Round); drawCircle(Color.White, dot, q); continue }
        val fade = 1f - glide(u, .55f, 1.5f); val spread = big * (1f - exp(-4f * u)); val drop = fall * u * u
        if (u < .14f) drawCircle(Color.White.copy(alpha = (1f - u / .14f) * .7f), big * .28f, c)
        for (i in 0 until n) { val a = i * 2 * PIf / n + b * .7f; val d = Offset(cos(a), sin(a)); val q = c + d * spread + Offset(0f, drop); val tail = c + d * (spread * .70f) + Offset(0f, drop * .7f)
            drawLine(col.copy(alpha = fade * .55f), tail, q, dot * .9f, StrokeCap.Round); drawCircle(lerp(col, Color.White, .45f).copy(alpha = fade), dot * (1f - .4f * glide(u, .6f, 1.5f)), q) }
    }
}

/** After your shot: how well it was timed (early, perfect, late) and how hard it went. */
private fun DrawScope.drawTimingCard(c: CricketScene, ink: TextMeasurer) {
    val hit = c.strike ?: return; val sp = hit.speed ?: return
    val u = c.clock - c.hitAt; if (u < 0f || u > 1.7f) return
    val a = glide(u, 0f, .15f) * (1f - glide(u, 1.4f, 1.7f)); if (a <= .01f) return
    val (best, good, any) = Cricket.windows(Cricket.bowlerSkill(c.state)); val off = hit.at - c.ball.timeAt(Cricket.MEET)
    val pad = 12.dp.toPx(); val w = min(186.dp.toPx(), size.width * .50f); val row = 22.dp.toPx(); val h = row * 2 + 12.dp.toPx(); val o = Offset(pad, pad)
    drawRoundRect(Color(0xFF10182F).copy(alpha = .76f * a), o, Size(w, h), CornerRadius(14.dp.toPx())); drawRoundRect(Color.White.copy(alpha = .25f * a), o, Size(w, h), CornerRadius(14.dp.toPx()), style = Stroke(1.dp.toPx()))
    val label = 13.dp.toPx(); val lw = 64.dp.toPx(); val bx = o.x + lw; val bw = w - lw - 12.dp.toPx(); val bh = 9.dp.toPx(); val y1 = o.y + 6.dp.toPx() + row / 2; val y2 = y1 + row
    readableText(ink, "Timing", Offset(o.x + lw / 2 + 3.dp.toPx(), y1), label, alpha = a); readableText(ink, "Power", Offset(o.x + lw / 2 + 3.dp.toPx(), y2), label, alpha = a)
    val g = good / any * .5f; val b = best / any * .5f
    drawRoundRect(Brush.horizontalGradient(0f to Color(0xFFE0455C), .5f - g to Color(0xFFFFC23D), .5f - b to Color(0xFF3CC46B), .5f + b to Color(0xFF3CC46B), .5f + g to Color(0xFFFFC23D), 1f to Color(0xFFE0455C), startX = bx, endX = bx + bw), Offset(bx, y1 - bh / 2), Size(bw, bh), CornerRadius(bh / 2), alpha = a)
    val mx = bx + bw * ((off / any).coerceIn(-1f, 1f) * .5f + .5f); drawRoundRect(Color.Black.copy(alpha = .45f * a), Offset(mx - 2.5.dp.toPx(), y1 - bh * 1.05f + 1.5.dp.toPx()), Size(5.dp.toPx(), bh * 2.1f), CornerRadius(2.dp.toPx())); drawRoundRect(Color.White.copy(alpha = a), Offset(mx - 2.dp.toPx(), y1 - bh * 1.05f), Size(4.dp.toPx(), bh * 2.1f), CornerRadius(2.dp.toPx()))
    val fill = (sp.length / 33f).coerceIn(.06f, 1f) * glide(u, 0f, .35f)
    drawRoundRect(Color.White.copy(alpha = .18f * a), Offset(bx, y2 - bh / 2), Size(bw, bh), CornerRadius(bh / 2)); drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFF3CC46B), Color(0xFFFFC23D), Color(0xFFFF7A3D)), bx, bx + bw), Offset(bx, y2 - bh / 2), Size(bw * fill, bh), CornerRadius(bh / 2), alpha = a)
}

/** The glowing ring on the pitch where the ball lands. [curl] shows a small arrow for the way it will bend. */
private fun DrawScope.drawSpot(cam: SportCamera, at: V3, time: Float, col: Color, curl: Float, alpha: Float = 1f) {
    fun ring(r: Float) = List(22) { val a = it * 2 * PIf / 22; V3(at.x + sin(a) * r, .005f, at.z + cos(a) * r * 1.5f) }
    val beat = .5f + .5f * sin(time * 6f)
    cam.ground(ring(.26f), work)?.let { drawPath(it, col.copy(alpha = .30f * alpha)); drawPath(it, Color.White.copy(alpha = .95f * alpha), style = Stroke(2.2.dp.toPx())) }
    cam.ground(ring(.10f + .05f * beat), work)?.let { drawPath(it, col.copy(alpha = .95f * alpha)) }
    if (curl != 0f) { val flip = if (cam.eye.z > 10f) -1f else 1f; val o = cam.at(at + V3(curl * .52f, 0f, 0f)); val s = cam.scale(at) * .12f; val d = curl * flip; val a = Path().apply { moveTo(o.x - d * s, o.y - s); lineTo(o.x + d * s, o.y); lineTo(o.x - d * s, o.y + s) }; drawPath(a, Color.White.copy(alpha = alpha), style = Stroke(s * .55f, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
}

/** The ground from above in the corner: where the fielders stand, and the ball once it is hit. */
private fun DrawScope.drawRadar(c: CricketScene, stage: Stage) {
    val r = min(min(size.width * .125f, size.height * .12f), 56.dp.toPx()); val o = Offset(size.width - r - 12.dp.toPx(), r + 12.dp.toPx()); val k = r * .94f / Cricket.ROPE; val flip = 1f
    fun at(p: V3) = o + Offset(p.x * k * flip, -(p.z - Cricket.MIDDLE) * k * flip)
    drawCircle(Color(0xFF10182F).copy(alpha = .62f), r + 4.dp.toPx(), o); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF55B863), Color(0xFF2F8A48)), o, r), r * .97f, o, alpha = .92f); drawCircle(Color.White.copy(alpha = .75f), r * .97f, o, style = Stroke(1.3.dp.toPx())); drawCircle(Color.White.copy(alpha = .35f), 27f * k, o, style = Stroke(1.dp.toPx()))
    drawRoundRect(Color(0xFFE5CF98), at(V3(0f, 0f, 10f)) - Offset(1.6f * k, 11f * k), Size(3.2f * k, 22f * k), CornerRadius(k))
    val p = c.play; c.men.forEachIndexed { i, m -> if (i != 1 || true) { val q = if (p != null && i == p.who) m.to(p.path.last().copy(y = 0f), ((c.t - .22f) / p.metAt.coerceAtLeast(.3f)).coerceIn(0f, 1f)) else m; drawCircle(Color.Black.copy(alpha = .35f), 3.1.dp.toPx(), at(q) + Offset(0f, 1.dp.toPx())); drawCircle(Color.White, 3.1.dp.toPx(), at(q)); drawCircle(if (c.homeBats) c.theirs else Ours.shirt, 2.2.dp.toPx(), at(q)) } }
    val sw = c.swung; if (sw != null && sw < 90f) { val a = c.aim; drawLine(Color(0xFFFFE27A).copy(alpha = .8f), at(V3.Zero), at(V3(sin(a) * 50f, 0f, cos(a) * 50f)), 1.6.dp.toPx(), StrokeCap.Round) }
    if (p != null) c.ballNow()?.let { if (hypot(it.x, it.z - Cricket.MIDDLE) < 68f) { drawCircle(Color.White, 3.2.dp.toPx(), at(it)); drawCircle(Color(0xFFE0455C), 2.1.dp.toPx(), at(it)) } }
}

// ==================== HOW TO PLAY AND COVER ====================

private fun DrawScope.smallGround(draw: (SportCamera) -> Unit, eye: V3, to: V3, zoom: Float) {
    val cam = SportCamera(); cam.zoom = zoom; cam.fit(size); cam.look(eye, to)
    drawRect(Brush.verticalGradient(listOf(Color(0xFF0A1130), Color(0xFF2B3C78)), 0f, cam.horizon)); val hz = cam.horizon
    // A soft wall of people far away.
    val rows = 7; val top = hz - cam.lens * .155f; val rh = (hz - top) / rows; val n = 34
    for (r in 0 until rows) for (i in 0..n) { val x = size.width * (i + (r % 2) * .5f) / n; drawCircle(listOf(Color(0xFF2467E0), Color(0xFFD8344A), Color(0xFFE8E4DA), Color(0xFFF0B63C))[(i * 7 + r * 3) % 4].lit(-.35f + .04f * r), rh * .46f, Offset(x, top + r * rh + rh * .5f)) }
    drawRect(Color(0xFF223A86), Offset(0f, hz - rh * .9f), Size(size.width, rh * 1.0f)); drawGroundAndPitch(cam); draw(cam)
}

internal val CricketGuide = listOf(
    GuidePage("Swipe to hit the ball", "Swipe the way you want the ball to go. Straight ahead, left, right or even behind you.", 3.0f) { t, ink ->
        smallGround({ cam ->
            val d = Delivery(0, 15f, .34f, .16f, 5.2f); val go = t - .5f; val meet = d.timeAt(Cricket.MEET); val sw = go - meet + Cricket.SWING; val b = if (go < meet) d.at(go.coerceAtLeast(0f)) else V3(.1f, .5f, 1.3f) + V3(9f, 3.2f, 15f) * (go - meet)
            drawFigure(cam, V3(.46f, 0f, 19.2f - 2f * glide(go, 0f, .8f)), PIf, Moves.bowl.at(go), Kit(TheirColours[0], hat = Hat.NONE)); drawStumps(cam, Cricket.PITCH, null, 1f)
            val s = cam.scale(b); drawFigure(cam, V3(-.50f, 0f, 1f), PIf / 2, if (sw < 0) Moves.guard(0f).mix(Moves.lifted, glide(go, 0f, .5f)) else Moves.drive.at(sw), Ours, withBat = true, ink = ink); drawStumps(cam, 0f, null, 1f); if (go > 0f) drawSportBall(cam.at(b), maxOf(s * .06f, 3.dp.toPx()), Color(0xFFF6F2EA))
        }, V3(.5f, 2.2f, -4.4f), V3(.35f, 1f, 8f), 1.35f)
        val k = glide(t, 1.15f, 1.45f); val a = Offset(size.width * .66f, size.height * .86f); val e = a + Offset(size.width * .14f, -size.height * .26f); if (t in .9f..2.2f) { val p = a + (e - a) * k; drawLine(Color.White.copy(alpha = .6f), a, p, 6.dp.toPx(), StrokeCap.Round); drawFinger(p, size.height * .17f, 1f - glide(t, 1.8f, 2.2f), t > 1.05f && t < 1.7f) }
    },
    GuidePage("Timing is everything", "Swipe just as the ball reaches the bat. Good timing and a quick, firm swipe send it furthest.", 3.2f) { t, ink ->
        smallGround({ cam ->
            val slow = t * .42f; val d = Delivery(0, 15f, .34f, .16f, 5.2f); val go = d.timeAt(8f) + slow; val meet = d.timeAt(Cricket.MEET); val b = if (go < meet) d.at(go) else V3(.1f, .5f, 1.3f) + V3(0f, 14f, 20f) * (go - meet); val sw = go - meet + Cricket.SWING
            drawStumps(cam, Cricket.PITCH, null, 1f); drawFigure(cam, V3(-.50f, 0f, 1f), PIf / 2, if (sw < 0) Moves.lifted else Moves.loft.at(sw), Ours, withBat = true, ink = ink); drawStumps(cam, 0f, null, 1f)
            val ring = cam.at(V3(.1f, .5f, 1.35f)); val s = cam.scale(V3(.1f, .5f, 1.35f)); if (go < meet) drawCircle(Color(0xFFFFE27A), s * (.10f + (meet - go) * 1.5f), ring, style = Stroke(3.dp.toPx())); if (go > meet) drawShout(ink, "Perfect", (go - meet) / .42f, Offset(size.width * .5f, size.height * .2f), size.height * .14f, Color(0xFFFFD34D)); drawSportBall(cam.at(b), maxOf(cam.scale(b) * .06f, 3.dp.toPx()), Color(0xFFF6F2EA))
        }, V3(.5f, 2.0f, -3.4f), V3(.25f, 1f, 8f), 1.35f)
    },
    GuidePage("Along the ground or high", "Along the ground is safe. Tap the first button to hit in the air: more sixes, but also more catches.", 3.4f) { t, _ ->
        smallGround({ cam ->
            for ((i, at) in listOf(V3(-9f, 0f, 24f), V3(11f, 0f, 30f), V3(2f, 0f, 44f)).withIndex()) drawFigure(cam, at, PIf, Moves.ready(t + i), Kit(TheirColours[0]))
            fun track(x: Float, up: Float, k: Float, col: Color) { var last: Offset? = null; for (i in 0..24) { val q = i / 24f; if (q > k) break; val p = cam.at(V3(x * q, .1f + up * 4 * q * (1 - q), 1f + 50f * q)); last?.let { drawLine(col, it, p, 4.dp.toPx(), StrokeCap.Round) }; last = p }; last?.let { drawSportBall(it, 7.dp.toPx(), Color.White) } }
            track(-13f, .4f, glide(t, .3f, 1.4f), Color(0xFF8CF0B0)); track(12f, 13f, glide(t, 1.4f, 2.8f), Color(0xFFFFD34D))
        }, V3(0f, 5.5f, -6f), V3(0f, 2f, 20f), 1.1f)
    },
    GuidePage("Shots and runs", "Up and right is a cover drive, right a cut, left a pull or a sweep. Hit it and run: the batters swap ends for every run.", 3.4f) { t, ink ->
        smallGround({ cam ->
            val k = (t % 1.7f); val run = glide(t, 1.7f, 3.2f)
            drawStumps(cam, 0f, null, 1f); drawStumps(cam, Cricket.PITCH, null, 1f)
            if (t < 1.7f) drawFigure(cam, V3(-.50f, 0f, 1f), PIf / 2, Moves.coverDrive.at(k * .55f), Ours, withBat = true, ink = ink)
            else { drawFigure(cam, V3(-1.05f, 0f, 1.1f + run * 17.9f), 0f, Moves.batRun(t * 2.3f), Ours, withBat = true, ink = ink); drawFigure(cam, V3(1.15f, 0f, 19f - run * 17.9f), PIf, Moves.batRun(t * 2.3f + .4f), OursToo, withBat = true, ink = ink) }
        }, V3(2.6f, 3.0f, -4.6f), V3(0f, .7f, 9f), 1.2f)
        val label = if (t < 1.7f) "Cover drive  ·  132 km/h" else "1 run"
        readableText(ink, label, Offset(size.width / 2, size.height * .14f), 16.dp.toPx(), Color.White, alpha = glide(t % 1.7f, .2f, .45f))
    }
)

internal fun DrawScope.drawCricketCover(ink: TextMeasurer) {
    val h = min(size.width * .80f, size.height * .86f); val cam = SportCamera(); cam.zoom = h / size.height * 2.05f; cam.fit(size); cam.look(V3(2.4f, 1.5f, 4.4f), V3(-.05f, .98f, .75f)); val c = center
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(0f to Color(0xFF6FD07A), .8f to Color(0xFF2F8F4B), 1f to Color(0xFF1F6E39), center = c - Offset(h * .1f, h * .14f), radius = h * .62f), h * .50f, c); drawCircle(Color.White.copy(alpha = .85f), h * .50f, c, style = Stroke(h * .022f))
    drawStumps(cam, 0f, null, 1f); drawFigure(cam, V3(-.50f, 0f, 1.0f), PIf / 2, Moves.loft.at(.30f), Ours, withBat = true, ink = ink)
    val b = c + Offset(-h * .27f, -h * .27f); for (i in 1..6) drawCircle(Color(0xFFFFF1C0).copy(alpha = .42f - i * .06f), h * (.060f - i * .006f), b + Offset(h * .045f * i, h * (.040f * i + .003f * i * i)))
    drawSportBall(b, h * .075f, Color(0xFFD8344A)); drawArc(Color.White.copy(alpha = .9f), 20f, 130f, false, b - Offset(h * .045f, h * .045f), Size(h * .09f, h * .09f), style = Stroke(h * .009f))
}


/** A live cue for the same bat travel time and contact windows used in the simulation. */
private fun DrawScope.drawDeliveryWindow(c: CricketScene, ink: TextMeasurer) {
    val delta = c.t + Cricket.SWING - c.ball.timeAt(Cricket.MEET)
    val (perfect, good, any) = Cricket.windows(Cricket.bowlerSkill(c.state))
    val span = maxOf(.46f, any * 1.55f)
    if (delta < -span - .3f || delta > any) return
    val compact = size.height < size.width
    val half = min(size.width * (if (compact) .28f else .34f), 158.dp.toPx())
    val x = size.width * (if (compact) .40f else .50f)
    // The stands above the bowler stay clear of the ball, gloves and footwork.
    val h = min(8.dp.toPx(), size.height * .023f)
    val y = size.height * .30f
    val gold = Color(0xFFFFC34D)
    val mint = Color(0xFF39EFAC)
    val base = Color(0xDF10192F)
    fun band(width: Float, height: Float, col: Color) {
        drawRoundRect(col, Offset(x - width, y - height / 2), Size(2 * width, height), CornerRadius(height / 2))
    }
    band(half + h * .7f, h * 2.6f, base)
    band(half, h, Color(0xFF73839F))
    band(half * good / span, h, gold)
    band(half * perfect / span, h * 1.35f, mint)
    val mx = x + half * (delta / span).coerceIn(-1f, 1f)
    drawCircle(base, h * .99f, Offset(mx, y))
    drawCircle(Color.White, h * .74f, Offset(mx, y))
    readableText(ink, if (delta < -good) "Watch the ball" else if (delta <= good) "Swipe!" else "Late",
        Offset(x, y - h * 2.9f), min(15.dp.toPx(), min(size.width * .044f, h * 2f)), Color.White)
}
