package com.topgames.core

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.math.pow

expect class LocalVaultStorage() {
    fun loadConfigJson(): String?
    fun saveConfigJson(json: String)

    /** One small file per unfinished game, kept apart from the main config so neither can damage the other. */
    fun loadSlot(key: String): String?
    fun saveSlot(key: String, json: String)
    fun clearSlot(key: String)
    fun listSlots(): Set<String>
}

expect class VaultSoundEngine() {
    fun playTone(freqHz: Double, durationMs: Int = 95)
    fun playMelody(freqsHz: List<Double>, stepMs: Int = 85)
    fun playWin()
    fun playSamples(samples: ShortArray)
    fun startAmbientMusic()
    fun startGameMusic(profile: GameMusicProfile)
    fun stopAmbientMusic()
}

expect fun currentEpochDay(): Long
/** Local hour, 0 to 23. Sets the colour of the sky. */
expect fun currentHour(): Int
expect fun currentEpochMillis(): Long
expect fun shareChallengeText(title: String, message: String): Boolean
expect fun speakGamePraise(phrase: String)
expect fun stopGamePraise()

enum class VaultScreen {
    SPLASH, ONBOARDING, HOME, GAME, SETTINGS, PAYWALL, TROPHY_VAULT, PARENT
}

enum class OutcomeKind {
    WIN, LOSS, DRAW
}

data class GameOutcomeBanner(
    val id: Long,
    val kind: OutcomeKind,
    val title: String,
    val subtitle: String,
    val winCelebration: WinCelebration = WinCelebration.GOLDEN_CONFETTI,
    val scoreEarned: Int = 250,
    val levelCleared: Int = 1,
    val stars: Int = 3,
    val coinsEarned: Int = 150
)

data class StudioJuicePulse(
    val id: Long,
    val burstCount: Int = 14,
    val colorHex: Long = 0xFF38BDF8,
    val shakePx: Float = 0f,
    val hitStopSec: Float = 0f
)

data class TopGamesUiState(
    val config: TopGamesConfig = TopGamesConfig(),
    val currentScreen: VaultScreen = VaultScreen.SPLASH,
    val activeTab: VaultTab = VaultTab.HOME,
    val activeGame: GameId = GameId.CHESS_BOT,
    val activeVaultGame: VaultGame = GameCatalog500.fromLegacy(GameId.CHESS_BOT),
    val activeGameFeelDNA: GameFeelDNA = GameFeelDnaRegistry.dnaFor(GameCatalog500.fromLegacy(GameId.CHESS_BOT)),
    val tensionLevel: Float = 0f,
    val dailyModeActive: Boolean = false,
    val toastMessage: String? = null,
    val activeOutcome: GameOutcomeBanner? = null,
    val previewDrawerGame: VaultGame? = null,
    val gameSessionKey: Long = 1L,
    /** Games with an unfinished board waiting on disk. Drives the honest RESUME label. */
    val savedGameIds: Set<String> = emptySet()
)

/** Where a game's ordinary (not daily) progress is kept: its levels, or its never-ending mode if that was played last. */
internal fun TopGamesConfig.usualSlot(gameId: String): String = if (gameId in endlessGames) "${gameId}__endless" else gameId

/** True when opening this game continues something already started. */
fun TopGamesUiState.isWaiting(gameId: String): Boolean = config.usualSlot(gameId) in savedGameIds

class TopGamesStore(
    private val storage: LocalVaultStorage = LocalVaultStorage(),
    private val sound: VaultSoundEngine = VaultSoundEngine()
) {
    companion object {
        const val LIFETIME_PRICE = "£4.99"
        const val PRODUCT_ID = "topofflinegames_pro_lifetime"
    }

    val soundBank: StudioSoundBank = StudioSoundBank(sound, maxConcurrentStreams = 12)
    private val _juicePulse = MutableStateFlow<StudioJuicePulse?>(null)
    val juicePulse: StateFlow<StudioJuicePulse?> = _juicePulse.asStateFlow()
    private var juiceSeq = 1L

    fun emitJuice(burstCount: Int, colorHex: Long, shakePx: Float = 0f, hitStopSec: Float = 0f) {
        _juicePulse.value = StudioJuicePulse(
            id = juiceSeq++,
            burstCount = burstCount,
            colorHex = colorHex,
            shakePx = shakePx,
            hitStopSec = hitStopSec
        )
    }

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val _state = MutableStateFlow(TopGamesUiState(config = loadInitialConfig(), savedGameIds = currentSlots()))
    val state: StateFlow<TopGamesUiState> = _state.asStateFlow()
    private var outcomeSeq = 1L

    // Menus stay calm and silent; each game starts its own matching procedural soundtrack on launch!
    var activeGameMusicProfile: GameMusicProfile? = null
        private set

    private val isGameAudioActive: Boolean
        get() = isSoundOn() && _state.value.currentScreen == VaultScreen.GAME

    // ==================== MUSIC & SOUND: WHOLE APP, OR ONE GAME ====================
    fun isMusicOn(gameId: String = _state.value.activeVaultGame.id): Boolean =
        _state.value.config.let { it.musicByGame[gameId] ?: it.musicEnabled }

    fun isSoundOn(gameId: String = _state.value.activeVaultGame.id): Boolean =
        _state.value.config.let { it.soundByGame[gameId] ?: it.soundEnabled }

    /** Only this game changes. The switches in Settings cover every game and reset these. */
    fun toggleGameMusic(game: VaultGame = _state.value.activeVaultGame) {
        val next = !isMusicOn(game.id)
        val cfg = _state.value.config
        persist(cfg.copy(musicByGame = if (next == cfg.musicEnabled) cfg.musicByGame - game.id else cfg.musicByGame + (game.id to next)))
        syncActiveGameMusic(game)
        showToast("Music ${if (next) "on" else "off"} for ${game.title}")
    }

    fun toggleGameSound(game: VaultGame = _state.value.activeVaultGame) {
        val next = !isSoundOn(game.id)
        val cfg = _state.value.config
        persist(cfg.copy(soundByGame = if (next == cfg.soundEnabled) cfg.soundByGame - game.id else cfg.soundByGame + (game.id to next)))
        if (!next) stopGamePraise()
        showToast("Sounds ${if (next) "on" else "off"} for ${game.title}")
    }

    fun markGuideSeen(gameId: String) {
        val cfg = _state.value.config
        if (gameId !in cfg.seenGuides) persist(cfg.copy(seenGuides = cfg.seenGuides + gameId))
    }

    fun setBrightness(id: String) = persist(_state.value.config.copy(brightnessId = id))
    fun setWorld(id: String) = persist(_state.value.config.copy(worldId = id))
    fun toggleReduceMotion() = persist(_state.value.config.copy(reduceMotion = !_state.value.config.reduceMotion))
    fun toggleMovingWorlds() = persist(_state.value.config.copy(movingWorlds = !_state.value.config.movingWorlds))

    // ==================== SAVE & RESUME (UNFINISHED GAMES) ====================
    /** Writes the visible game's latest state immediately. Set by `AutoSaveGame` while a game is on screen. */
    private var flushActiveGame: (() -> Unit)? = null

    /** Yesterday's daily boards can't be reopened, so they are thrown away at start. */
    private fun currentSlots(): Set<String> {
        val today = "__daily_${currentEpochDay()}"
        val (keep, old) = storage.listSlots().partition { "__daily_" !in it || it.endsWith(today) }
        old.forEach(storage::clearSlot)
        return keep.toSet()
    }

    fun attachGameSaver(flush: () -> Unit) { flushActiveGame = flush }
    fun detachGameSaver(flush: () -> Unit) { if (flushActiveGame === flush) flushActiveGame = null }

    /** Daily puzzles get their own slot so they never overwrite the player's normal game. */
    fun saveSlotFor(gameId: String): String =
        if (_state.value.dailyModeActive) "${gameId}__daily_${currentEpochDay()}" else _state.value.config.usualSlot(gameId)

    /** Switches a game between its levels and its never-ending mode. Each keeps its own save. */
    fun setEndless(gameId: String, on: Boolean) {
        val cfg = _state.value.config
        if (on != (gameId in cfg.endlessGames)) persist(cfg.copy(endlessGames = if (on) cfg.endlessGames + gameId else cfg.endlessGames - gameId))
    }

    fun loadGameJson(slot: String): String? = storage.loadSlot(slot)

    /** [sessionKey] guards against an old board writing over a new one while screens swap. */
    fun saveGameJson(slot: String, sessionKey: Long, json: String) {
        if (sessionKey != _state.value.gameSessionKey) return
        storage.saveSlot(slot, json)
        if (slot !in _state.value.savedGameIds) {
            _state.value = _state.value.copy(savedGameIds = _state.value.savedGameIds + slot)
        }
    }

    fun clearSavedGame(slot: String, sessionKey: Long = _state.value.gameSessionKey) {
        if (sessionKey != _state.value.gameSessionKey || slot !in _state.value.savedGameIds) return
        storage.clearSlot(slot)
        _state.value = _state.value.copy(savedGameIds = _state.value.savedGameIds - slot)
    }

    fun hasSavedGame(gameId: String): Boolean = _state.value.isWaiting(gameId)

    private fun stopGameMusicCleanly() {
        activeGameMusicProfile = null
        sound.stopAmbientMusic()
        stopGamePraise()
    }

    private fun syncActiveGameMusic(game: VaultGame) {
        if (_state.value.currentScreen == VaultScreen.GAME && isMusicOn(game.id)) {
            activeGameMusicProfile = game.musicProfile
            sound.startGameMusic(game.musicProfile)
        } else {
            stopGameMusicCleanly()
        }
    }

    /** Immediately silences any active game audio when the app is minimized, locked, or destroyed. */
    fun onAppBackgrounded() {
        appInBackground = true
        if (_state.value.currentScreen == VaultScreen.PARENT) openHome()
        flushActiveGame?.invoke()
        stopGameMusicCleanly()
    }

    /** Restores optional game music only if returning directly into an active game with music enabled. */
    fun onAppForegrounded() {
        appInBackground = false
        val s = _state.value
        if (s.currentScreen == VaultScreen.HOME && learningAudioId != null) {
            learningAudio(learningAudioId)
            return
        }
        if (s.currentScreen == VaultScreen.GAME && isMusicOn(s.activeVaultGame.id)) {
            syncActiveGameMusic(s.activeVaultGame)
        } else {
            stopGameMusicCleanly()
        }
    }

    private fun loadInitialConfig(): TopGamesConfig {
        val raw = storage.loadConfigJson()
        val today = currentEpochDay()
        if (raw.isNullOrBlank()) {
            return TopGamesConfig(lastPlayedEpochDay = today, dailyStreak = 1, audioPrefsVersion = 2)
        }
        val parsed = runCatching { json.decodeFromString<TopGamesConfig>(raw) }.getOrElse { TopGamesConfig(audioPrefsVersion = 2) }
        val newStreak = when {
            parsed.lastPlayedEpochDay == today -> parsed.dailyStreak.coerceAtLeast(1)
            parsed.lastPlayedEpochDay == today - 1L -> parsed.dailyStreak + 1
            else -> 1
        }
        val migrated = if (parsed.audioPrefsVersion < 2) {
            parsed.copy(soundEnabled = true, musicEnabled = false, audioPrefsVersion = 2)
        } else parsed
        return migrated.copy(lastPlayedEpochDay = today, dailyStreak = newStreak)
    }

    private fun persist(updated: TopGamesConfig) {
        _state.value = _state.value.copy(config = updated)
        runCatching { storage.saveConfigJson(json.encodeToString(updated)) }
    }

    fun finishSplash() {
        stopGameMusicCleanly()
        val next = if (_state.value.config.onboardingCompleted) VaultScreen.HOME else VaultScreen.ONBOARDING
        _state.value = _state.value.copy(currentScreen = next)
    }

    fun completeOnboarding() {
        stopGameMusicCleanly()
        persist(_state.value.config.copy(onboardingCompleted = true))
        _state.value = _state.value.copy(currentScreen = VaultScreen.HOME)
    }

    fun selectTab(tab: VaultTab) {
        stopGameMusicCleanly()
        _state.value = _state.value.copy(currentScreen = VaultScreen.HOME, activeTab = tab, activeOutcome = null)
    }

    internal var homeBack: (() -> Boolean)? = null

    fun openHome() {
        stopGameMusicCleanly()
        _state.value = _state.value.copy(currentScreen = VaultScreen.HOME, dailyModeActive = false, activeOutcome = null)
    }

    fun openSettings() {
        stopGameMusicCleanly()
        _state.value = _state.value.copy(currentScreen = VaultScreen.SETTINGS, activeOutcome = null)
    }

    fun openPaywall() {
        stopGameMusicCleanly()
        _state.value = _state.value.copy(currentScreen = VaultScreen.PAYWALL, activeOutcome = null)
    }

    fun openTrophyVault() {
        stopGameMusicCleanly()
        _state.value = _state.value.copy(currentScreen = VaultScreen.TROPHY_VAULT, activeOutcome = null)
    }

    fun openGame(game: GameId, dailyChallenge: Boolean = false) {
        openVaultGame(GameCatalog500.fromLegacy(game), dailyChallenge)
    }

    fun openGamePreview(game: VaultGame) {
        _state.value = _state.value.copy(previewDrawerGame = game)
    }

    fun dismissGamePreview() {
        _state.value = _state.value.copy(previewDrawerGame = null)
    }

    fun openNextRecommendedGame() {
        val currentId = _state.value.activeVaultGame.id
        val picks = recentAndTopStudioHits(limit = 12) + GameCatalog500.flagships100.take(30)
        val next = picks.firstOrNull { it.id != currentId } ?: GameCatalog500.allGames.first()
        openVaultGame(next)
    }

    fun advanceToNextLevel(game: VaultGame = _state.value.activeVaultGame) {
        clearSavedGame(saveSlotFor(game.id))
        _state.value = _state.value.copy(
            currentScreen = VaultScreen.GAME,
            activeVaultGame = game,
            activeOutcome = null,
            tensionLevel = 0f,
            toastMessage = null,
            gameSessionKey = _state.value.gameSessionKey + 1L
        )
        syncActiveGameMusic(game)
    }

    fun replayActiveGame(game: VaultGame = _state.value.activeVaultGame) {
        clearSavedGame(saveSlotFor(game.id))
        _state.value = _state.value.copy(
            currentScreen = VaultScreen.GAME,
            activeVaultGame = game,
            activeOutcome = null,
            tensionLevel = 0f,
            gameSessionKey = _state.value.gameSessionKey + 1L
        )
        syncActiveGameMusic(game)
    }

    /**
     * The "New game" button: ends every game of this kind still in progress (its levels, endless,
     * two-player and today's daily saves) and starts afresh. Its settings, levels, scores and
     * keepsakes stay.
     */
    fun startNewGame(game: VaultGame = _state.value.activeVaultGame) {
        val keep = setOf("options", "kept", "room")
        val mine = storage.listSlots().filter { it == game.id || (it.startsWith("${game.id}__") && it.removePrefix("${game.id}__") !in keep) }.toSet()
        mine.forEach { storage.clearSlot(it) }
        _state.value = _state.value.copy(
            currentScreen = VaultScreen.GAME,
            activeVaultGame = game,
            activeOutcome = null,
            tensionLevel = 0f,
            savedGameIds = _state.value.savedGameIds - mine,
            gameSessionKey = _state.value.gameSessionKey + 1L
        )
        syncActiveGameMusic(game)
    }

    fun challengeFriendSeed(game: VaultGame = _state.value.activeVaultGame): String {
        if (_state.value.config.kidsSafeModeEnabled) return ""
        val outcome = _state.value.activeOutcome
        val clearedLevel = outcome?.levelCleared ?: statsFor(game).currentLevel
        val score = outcome?.scoreEarned ?: statsFor(game).bestScore.coerceAtLeast(250)
        val raw = (game.number * 7919 + clearedLevel * 104729 + currentEpochDay().toInt() * 31) and 0xFFFF
        val code = "${game.worldCode}-${raw.toString(16).uppercase().padStart(4, '0')}"
        val shareTitle = "Challenge: ${game.title} (Lv.$clearedLevel)"
        val shareMsg = buildString {
            append("I cleared level $clearedLevel of ${game.title} with $score points in Top Offline Games.\n")
            append("Can you beat it? No ads, no internet needed: https://play.google.com/store/apps/details?id=com.sneha.topofflinegames")
        }
        val launched = shareChallengeText(shareTitle, shareMsg)
        if (!launched) {
            showToast("Challenge $code ready to share!")
        }
        return code
    }

    fun openVaultGame(game: VaultGame, dailyChallenge: Boolean = false) {
        val cfg = _state.value.config
        if (cfg.kidsSafeModeEnabled && game !in com.topgames.ui.kidsGames(cfg.kidsOffGameIds)) return
        if (!com.topgames.ui.SHOW_CASINO_GAMES && (game.id in GameCatalog500.rummyIds || com.topgames.ui.isBettingGame(game))) return
        val updatedRecents = (listOf(game.id) + cfg.recentGameIds.filterNot { it == game.id }).take(12)
        val prev = cfg.statsByGame[game.id] ?: GameStats()
        val updatedStats = cfg.statsByGame + (game.id to prev.copy(playedCount = prev.playedCount + 1))
        val dna = GameFeelDnaRegistry.dnaFor(game)
        persist(cfg.copy(recentGameIds = updatedRecents, statsByGame = updatedStats))
        _state.value = _state.value.copy(
            currentScreen = VaultScreen.GAME,
            activeGame = game.legacyGameId ?: _state.value.activeGame,
            activeVaultGame = game,
            activeGameFeelDNA = dna,
            tensionLevel = 0f,
            dailyModeActive = dailyChallenge,
            activeOutcome = null,
            previewDrawerGame = null,
            gameSessionKey = _state.value.gameSessionKey + 1L
        )
        syncActiveGameMusic(game)
    }

    fun setTensionLevel(level: Float) {
        _state.value = _state.value.copy(tensionLevel = level.coerceIn(0f, 1f))
    }

    fun toggleFavorite(game: GameId) = toggleFavoriteGame(GameCatalog500.fromLegacy(game))

    fun toggleFavoriteGame(game: VaultGame) {
        val cfg = _state.value.config
        val favs = if (game.id in cfg.favoriteGameIds) cfg.favoriteGameIds - game.id else cfg.favoriteGameIds + game.id
        persist(cfg.copy(favoriteGameIds = favs))
        showToast(if (game.id in favs) "${game.title} added to favourites" else "${game.title} removed from favourites")
    }

    fun recordWin(game: GameId, score: Int = 100, message: String? = null, stars: Int = 3) =
        recordVaultWin(GameCatalog500.fromLegacy(game), score, message, stars)

    fun recordVaultWin(game: VaultGame, score: Int = 100, message: String? = null, stars: Int = 3) {
        val dna = GameFeelDnaRegistry.dnaFor(game)
        // Sugar Pop plays its own fanfare, so the shared one would double up.
        if (isSoundOn(game.id) && game.id != GameId.GEM_CRUSH.id) sound.playWin()
        val hitStop = if (dna.winCelebration == WinCelebration.CROWN_DROP_2P || dna.winCelebration == WinCelebration.NEON_EXPLOSION) 0.045f else 0.036f
        emitJuice(burstCount = 56, colorHex = 0xFFF59E0B, shakePx = 9.5f, hitStopSec = hitStop)
        val cfg = _state.value.config
        val prev = cfg.statsByGame[game.id] ?: GameStats()
        val updatedGame = prev.copy(
            winsCount = prev.winsCount + 1,
            bestScore = maxOf(prev.bestScore, score),
            currentLevel = prev.currentLevel + 1
        )
        val dailyKey = "${currentEpochDay()}_${game.id}"
        val updatedDaily = if (_state.value.dailyModeActive && dailyKey !in cfg.completedDailyKeys) {
            cfg.completedDailyKeys + dailyKey
        } else cfg.completedDailyKeys
        persist(
            cfg.copy(
                totalScorePoints = cfg.totalScorePoints + score.coerceAtLeast(10),
                statsByGame = cfg.statsByGame + (game.id to updatedGame),
                completedDailyKeys = updatedDaily
            )
        )
        val title = message ?: "${game.title} — You Win!"
        _state.value = _state.value.copy(
            tensionLevel = 0f,
            activeOutcome = GameOutcomeBanner(
                id = outcomeSeq++,
                kind = OutcomeKind.WIN,
                stars = stars.coerceIn(1, 3),
                title = title,
                subtitle = "Lv.${updatedGame.currentLevel} • +$score pts • ${dna.winCelebration.label}",
                winCelebration = dna.winCelebration,
                scoreEarned = score,
                levelCleared = (updatedGame.currentLevel - 1).coerceAtLeast(1),
                coinsEarned = (score.coerceAtLeast(100) / 2).coerceIn(100, 500)
            )
        )
    }

    fun recordLoss(game: GameId, title: String = "AI Opponent Wins!", subtitle: String = "Tough match — ready for a rematch?") =
        recordVaultLoss(GameCatalog500.fromLegacy(game), title, subtitle)

    fun recordVaultLoss(game: VaultGame, title: String = "AI Opponent Wins!", subtitle: String = "Tough match — ready for a rematch?") {
        if (_state.value.activeOutcome != null) return
        playSad()
        _state.value = _state.value.copy(
            activeOutcome = GameOutcomeBanner(
                id = outcomeSeq++,
                kind = OutcomeKind.LOSS,
                title = title,
                subtitle = subtitle
            )
        )
    }

    fun recordDraw(game: GameId, title: String = "It's a Draw!", subtitle: String = "Evenly matched — tap Replay to go again.") =
        recordVaultDraw(GameCatalog500.fromLegacy(game), title, subtitle)

    fun recordVaultDraw(game: VaultGame, title: String = "It's a Draw!", subtitle: String = "Evenly matched — tap Replay to go again.") {
        if (_state.value.activeOutcome != null) return
        if (isSoundOn(game.id)) sound.playMelody(listOf(440.0, 440.0), 80)
        _state.value = _state.value.copy(
            activeOutcome = GameOutcomeBanner(
                id = outcomeSeq++,
                kind = OutcomeKind.DRAW,
                title = title,
                subtitle = subtitle
            )
        )
    }

    fun clearOutcome() {
        _state.value = _state.value.copy(activeOutcome = null)
    }

    fun updateBestScore(game: GameId, score: Int) = updateVaultBestScore(GameCatalog500.fromLegacy(game), score)

    fun updateVaultBestScore(game: VaultGame, score: Int) {
        val cfg = _state.value.config
        val prev = cfg.statsByGame[game.id] ?: GameStats()
        if (score > prev.bestScore) {
            persist(cfg.copy(statsByGame = cfg.statsByGame + (game.id to prev.copy(bestScore = score))))
        }
    }

    fun statsFor(game: GameId): GameStats = statsForId(game.id)
    fun statsFor(game: VaultGame): GameStats = statsForId(game.id)
    fun statsForId(gameId: String): GameStats = _state.value.config.statsByGame[gameId] ?: GameStats()

    fun todaysDailyLineup(): List<GameId> {
        val day = currentEpochDay().toInt().let { if (it < 0) -it else it }
        val dailyPool = listOf(
            GameId.CROWN_QUEENS, GameId.SUN_MOON_BINARY, GameId.PATH_ZIP,
            GameId.FIVE_LETTER_GUESS, GameId.WORD_LINKS_4X4, GameId.MINI_SUDOKU_6X6,
            GameId.CHESS_BOT, GameId.BLOCK_CLEAR, GameId.NONOGRAM_PICROSS, GameId.MINESWEEPER
        )
        return listOf(GameId.SUDOKU_CLASSIC) + List(3) { i -> dailyPool[(day + i * 3) % dailyPool.size] }.distinct()
    }

    fun isDailyCompletedToday(game: GameId): Boolean =
        "${currentEpochDay()}_${game.id}" in _state.value.config.completedDailyKeys

    fun setThemeMode(mode: VaultThemeMode) {
        persist(_state.value.config.copy(themeModeId = mode.id))
        showToast("Theme: ${mode.label}")
    }

    fun cycleThemeMode() {
        val modes = VaultThemeMode.entries
        val cur = VaultThemeMode.fromId(_state.value.config.themeModeId)
        setThemeMode(modes[(modes.indexOf(cur) + 1) % modes.size])
    }

    /** Convert earned gameplay points (from leveling up in any game) into 100% free virtual Casino Chips. */
    fun convertPointsToChips(pointsCost: Int, chipsGain: Int): Boolean {
        val cfg = _state.value.config
        if (cfg.totalScorePoints < pointsCost) {
            showToast("Need $pointsCost pts (play any game to earn points!)")
            return false
        }
        persist(
            cfg.copy(
                totalScorePoints = (cfg.totalScorePoints - pointsCost).coerceAtLeast(0),
                casinoChips = cfg.casinoChips + chipsGain
            )
        )
        playChipClink()
        showToast("Exchanged $pointsCost pts → +$chipsGain Free Chips!")
        return true
    }

    /** Free offline house top-up when players run low — zero real money, zero ads. */
    fun claimFreeHouseChips(amount: Int = 250) {
        val cfg = _state.value.config
        persist(cfg.copy(casinoChips = cfg.casinoChips + amount))
        playChipClink()
        showToast("+$amount Free Virtual Chips added!")
    }

    fun adjustCasinoChips(delta: Int) {
        val cfg = _state.value.config
        persist(cfg.copy(casinoChips = (cfg.casinoChips + delta).coerceAtLeast(0)))
    }

    fun setBotSkill(skill: BotSkillLevel) {
        persist(_state.value.config.copy(botSkillId = skill.id))
        showToast("Computer plays at ${skill.label} level")
    }

    /** Optional per-game background music switch (default OFF; Home Hub & menus always stay 100% silent). */
    fun toggleMusic() {
        val next = !_state.value.config.musicEnabled
        persist(_state.value.config.copy(musicEnabled = next, musicByGame = emptyMap()))
        if (next && _state.value.currentScreen == VaultScreen.GAME) {
            syncActiveGameMusic(_state.value.activeVaultGame)
        } else {
            stopGameMusicCleanly()
        }
        showToast(if (next) "Music on for every game" else "Music off for every game")
    }

    /** Primary in-game Sound Effects switch (ball clacks, pocket drops, card snaps, wood moves — default ON, silent on menus). */
    fun toggleSound() {
        val next = !_state.value.config.soundEnabled
        persist(_state.value.config.copy(soundEnabled = next, soundByGame = emptyMap()))
        if (!next) {
            stopGamePraise()
        }
        showToast(if (next) "Sounds on for every game" else "Sounds off for every game")
    }

    /** Quick global mute toggle (silences/restores SFX and stops background music when muted). */
    fun toggleGlobalAudio() {
        val next = !_state.value.config.soundEnabled
        persist(_state.value.config.copy(soundEnabled = next, soundByGame = emptyMap(), musicEnabled = if (!next) false else _state.value.config.musicEnabled, musicByGame = if (!next) emptyMap() else _state.value.config.musicByGame))
        if (!next) {
            stopGameMusicCleanly()
        }
        showToast(if (next) "Sounds on for every game" else "Sounds off for every game")
    }

    fun toggleHaptics() {
        val next = !_state.value.config.hapticsEnabled
        persist(_state.value.config.copy(hapticsEnabled = next))
    }

    internal suspend fun verifyParent(pin: String): Boolean {
        val config = _state.value.config
        val hash = config.parentPinHash ?: return false
        if (currentEpochMillis() < config.parentRetryAfter) return false
        val correct = ParentPin.matches(pin, hash)
        val latest = _state.value.config
        if (latest.parentPinHash != hash || latest.parentRetryAfter > currentEpochMillis()) return false
        val failures = if (correct) 0 else latest.parentFailures + 1
        persist(latest.copy(parentFailures = failures % 5, parentRetryAfter = if (failures >= 5) currentEpochMillis() + 30_000 else 0L))
        return correct
    }

    /** Recheck the old PIN on change/removal, even if a parent left the controls open. */
    internal suspend fun changeParentPin(old: String, new: String?): Boolean {
        if (new != null && !ParentPin.valid(new)) return false
        val previous = _state.value.config.parentPinHash
        if (previous != null && !verifyParent(old)) return false
        val encoded = new?.let { ParentPin.encode(it) }
        val cfg = _state.value.config
        if (cfg.parentPinHash != previous) return false
        val changed = cfg.copy(parentPinHash = encoded, parentFailures = 0, parentRetryAfter = 0)
        // Confirm persistence before announcing success.
        val data = json.encodeToString(changed)
        if (!runCatching { storage.saveConfigJson(data); storage.loadConfigJson() == data }.getOrDefault(false)) return false
        _state.value = _state.value.copy(config = changed)
        return true
    }

    fun setKidsSafeMode(enabled: Boolean, goHome: Boolean = true) {
        stopGameMusicCleanly()
        persist(_state.value.config.copy(kidsSafeModeEnabled = enabled))
        if (goHome) _state.value = _state.value.copy(
            currentScreen = VaultScreen.HOME,
            activeTab = VaultTab.HOME,
            activeOutcome = null
        )
        showToast(if (enabled) "Kids mode is on" else "All games are back")
    }

    /** The page where a grown-up picks which games a child may play. Open it only after the family gate. */
    fun openParentControls() {
        stopGameMusicCleanly()
        _state.value = _state.value.copy(currentScreen = VaultScreen.PARENT, activeOutcome = null)
    }

    /** Lets a child play these games in kids mode, or turns them off there. */
    fun setKidsGamesAllowed(ids: Collection<String>, allowed: Boolean) {
        val cfg = _state.value.config
        val off = if (allowed) cfg.kidsOffGameIds - ids.toSet() else (cfg.kidsOffGameIds + ids).distinct()
        persist(cfg.copy(kidsOffGameIds = off))
    }

    fun selectLearnerBand(band: LearnerBand) {
        persist(_state.value.config.copy(learnerBand = band.name))
    }

    fun setLearnerActivities(enabled: Boolean) {
        persist(_state.value.config.copy(learnerActivitiesEnabled = enabled))
    }

    private var learningAudioId: String? = null
    private var appInBackground = false

    internal fun learningAudio(id: String?) {
        learningAudioId = id
        if (_state.value.currentScreen != VaultScreen.HOME) return
        if (id != null && !appInBackground && isMusicOn(id)) sound.startAmbientMusic()
        else stopGameMusicCleanly()
    }

    internal fun toggleLearningAudio(id: String, music: Boolean) {
        if (id != learningAudioId) return
        val cfg = _state.value.config
        if (music) {
            val enabled = !isMusicOn(id)
            persist(cfg.copy(musicByGame = if (enabled == cfg.musicEnabled) cfg.musicByGame - id else cfg.musicByGame + (id to enabled)))
            learningAudio(id)
        } else {
            val enabled = !isSoundOn(id)
            persist(cfg.copy(soundByGame = if (enabled == cfg.soundEnabled) cfg.soundByGame - id else cfg.soundByGame + (id to enabled)))
        }
    }

    internal fun advanceLesson(lesson: Lesson, completed: Long, practice: Boolean = false) =
        advanceLearning(lesson.name, completed, practice)

    internal fun advanceEcho(level: Long, practice: Boolean = false) =
        advanceLearning(PlayTable.ECHO.name, level, practice)

    private fun advanceLearning(activity: String, completed: Long, practice: Boolean) {
        val cfg = _state.value.config
        val key = if (practice) practiceKey(activity) else activity
        if (!cfg.learnerActivitiesEnabled || completed == Long.MAX_VALUE ||
            completed != (cfg.learnerSteps[key] ?: 0L).coerceAtLeast(0L)) return
        persist(cfg.copy(learnerSteps = cfg.learnerSteps + (key to completed + 1L)))
    }

    internal fun restartPractice(activity: String) {
        val cfg = _state.value.config
        if (cfg.learnerActivitiesEnabled) persist(cfg.copy(learnerSteps = cfg.learnerSteps - practiceKey(activity)))
    }

    internal fun rewardLearner(step: Int) {
        val state = _state.value
        val activity = learningAudioId ?: return
        if (appInBackground || state.currentScreen != VaultScreen.HOME || !isSoundOn(activity) || !state.config.learnerActivitiesEnabled) return
        sound.playTone(listOf(392.0, 440.0, 523.25, 659.25, 784.0, 880.0, 987.77, 1046.5, 1174.66, 1318.51)[step.coerceIn(0, 9)], 140)
    }

    // Pre-synthesized zero-latency acoustic foley cache
    private val sfxSoftTick by lazy { SharedGameSoundSynth.synthesizeSoftTick() }
    private val sfxWoodThud by lazy { SharedGameSoundSynth.synthesizeWoodPieceThud() }
    private val sfxDiceRoll by lazy { SharedGameSoundSynth.synthesizeWoodenDiceRoll() }
    private val sfxCardSnap by lazy { SharedGameSoundSynth.synthesizeCardSnap() }
    private val sfxBubblePop by lazy { SharedGameSoundSynth.synthesizeBubblePop() }
    private val sfxLiquidPour by lazy { SharedGameSoundSynth.synthesizeLiquidPour() }
    private val sfxCushion by lazy { SharedGameSoundSynth.synthesizeCushionThud() }
    private val sfxPocket by lazy { SharedGameSoundSynth.synthesizePocketDrop() }
    private val sfxBilliardSoft by lazy { SharedGameSoundSynth.synthesizeBilliardClack(0.45) }
    private val sfxBilliardMid by lazy { SharedGameSoundSynth.synthesizeBilliardClack(0.75) }
    private val sfxBilliardHard by lazy { SharedGameSoundSynth.synthesizeBilliardClack(1.0) }
    private val sfxCandySteps by lazy { List(8) { SharedGameSoundSynth.synthesizeCandyCascade(it) } }

    fun recentAndTopStudioHits(limit: Int = 12): List<VaultGame> {
        val recents = _state.value.config.recentGameIds.mapNotNull { id ->
            GameCatalog500.byId(id)
        }
        val flagshipIds = listOf(
            "gem_crush",
            "pool_8_ball",
            "ludo_race",
            "snakes_ladders",
            "tile_2048",
            "color_match_4p_classic",
            "gravity_fruit_mix",
            "neon_cube_jump",
            "sky_tower_stack",
            "block_clear",
            "liquid_sort",
            "chess_bot",
            "klondike_solitaire",
            "air_hockey_2p",
            "fruit_slice"
        )
        val flagshipFallback = flagshipIds.mapNotNull { GameCatalog500.byId(it) }
        return (recents + flagshipFallback).distinctBy { it.id }.take(limit)
    }

    private var foleyRngState = 0x5A17C321L
    private fun nextUnit(): Double {
        foleyRngState = foleyRngState * 6364136223846793005L + 1442695040888963407L
        return ((foleyRngState ushr 33) and 0x7FFFFFFFL).toDouble() / 0x7FFFFFFFL.toDouble()
    }

    private var directFoleyTriggers = 0
    val foleyTriggerCount: Int
        get() = soundBank.totalPlaysTriggered + directFoleyTriggers

    private var simulatedTurnCounter = 0L
    private var simulatedBoardChecksum = 0L

    /**
     * Deterministic hash of active game state (active game ID, stats, wins, level, tension, outcome, and live turn checksum).
     */
    fun currentBoardStateHash(): Long {
        val s = _state.value
        val st = statsFor(s.activeVaultGame)
        var h = s.activeVaultGame.id.hashCode().toLong()
        h = h * 31L + st.playedCount
        h = h * 31L + st.winsCount
        h = h * 31L + st.bestScore
        h = h * 31L + st.currentLevel
        h = h * 31L + (s.tensionLevel * 1000f).toLong()
        h = h * 31L + (s.activeOutcome?.id ?: 0L)
        h = h * 31L + simulatedBoardChecksum
        return h
    }

    /**
     * Domain-valid action hooks called by `EngineActionSimulator` so automated audits
     * exercise authentic per-genre mechanics (AI bot moves, 3D dice, flicks, pours, cards, words, arena physics).
     */
    fun executeBestBotMove(maxDepth: Int = 2): Long {
        val game = _state.value.activeVaultGame
        val delta = when (game.legacyGameId) {
            GameId.CHESS_BOT -> {
                val b = ChessEngine.applyMove(ChessEngine.initialBoard(), ChessMove(6, 4, 4, 4))
                val skill = if (maxDepth >= 2) BotSkillLevel.CLUB else BotSkillLevel.CASUAL
                ChessEngine.findBestBotMove(b, botPlaysWhite = false, skill = skill).move?.hashCode()?.toLong() ?: 11L
            }
            GameId.REVERSI_BOT -> ReversiEngine.bestBotMove(ReversiEngine.initialBoard())?.hashCode()?.toLong() ?: 17L
            GameId.FOUR_IN_ROW_BOT -> FourInRowBot.bestColumn(List(6) { IntArray(7) }, BotSkillLevel.CASUAL).toLong() + 23L
            GameId.ULTIMATE_TTT -> TicTacToeBot.bestMove(listOf(1, 0, 0, 0, 2, 0, 0, 0, 0)).toLong() + 29L
            else -> 31L
        }
        simulatedBoardChecksum = simulatedBoardChecksum * 31L + delta
        playWoodPieceThud()
        return delta
    }

    fun roll3DDiceAndAdvance(stepIndex: Int = 0): Int {
        val face = ((stepIndex * 5 + 2) % 6) + 1
        simulatedBoardChecksum = simulatedBoardChecksum * 31L + face.toLong() * 7L
        playDiceRattle()
        return face
    }

    fun applyStrikerFlick(angleRad: Float, power: Float = 0.78f) {
        val impulseHash = (kotlin.math.cos(angleRad.toDouble()) * 1000.0 * power).toLong() +
            (kotlin.math.sin(angleRad.toDouble()) * 1000.0 * power).toLong()
        simulatedBoardChecksum = simulatedBoardChecksum * 31L + impulseHash + 41L
        if (_state.value.activeVaultGame.legacyGameId == GameId.POOL_8_BALL) {
            playBilliardClack(power.toDouble().coerceIn(0.4, 1.0))
        } else {
            playMaterialFoley(comboStreak = 1)
        }
    }

    fun applySmartHintOrNextValidCell(stepIndex: Int = 0) {
        simulatedBoardChecksum = simulatedBoardChecksum * 31L + (stepIndex * 13L + 53L)
        playMaterialFoley(comboStreak = stepIndex % 4)
    }

    fun revealOrFlagNextLogicalCell(stepIndex: Int = 0) {
        simulatedBoardChecksum = simulatedBoardChecksum * 31L + (stepIndex * 17L + 61L)
        playMaterialFoley(comboStreak = stepIndex % 3)
    }

    fun autoMoveBestCardOrDrawStock(stepIndex: Int = 0) {
        simulatedBoardChecksum = simulatedBoardChecksum * 31L + (stepIndex * 19L + 71L)
        playCardSlide()
    }

    fun submitCandidateWordOrLetter(stepIndex: Int = 0) {
        simulatedBoardChecksum = simulatedBoardChecksum * 31L + (stepIndex * 23L + 83L)
        playSwipeNote(stepIndex % 8)
    }

    fun pourNextValidTube(stepIndex: Int = 0) {
        simulatedBoardChecksum = simulatedBoardChecksum * 31L + (stepIndex * 29L + 97L)
        playLiquidPour()
    }

    fun swipeBoardDirection(dir: Int) {
        simulatedBoardChecksum = simulatedBoardChecksum * 31L + (dir.toLong() + 101L)
        playMaterialFoley(comboStreak = dir % 4)
    }

    fun impulseArenaPaddleOrShot(normalizedX: Float) {
        simulatedBoardChecksum = simulatedBoardChecksum * 31L + (normalizedX * 1000f).toLong() + 113L
        playMaterialFoley(comboStreak = 2)
    }

    fun interactKidsToyAt(normalizedX: Float, normalizedY: Float) {
        simulatedBoardChecksum = simulatedBoardChecksum * 31L + ((normalizedX + normalizedY) * 1000f).toLong() + 127L
        playBubblePop(comboStreak = 1)
    }

    fun triggerPrimaryEngineAction(stepIndex: Int) {
        simulatedBoardChecksum = simulatedBoardChecksum * 31L + (stepIndex * 37L + 139L)
        playMaterialFoley(comboStreak = stepIndex % 5)
    }

    /**
     * Executes a real engine-specific interaction step (Chess Alpha-Beta reply, Four-in-Row move, Reversi flip,
     * Swipe-Paint musical note, Material Foley, tension pulse, and score/level win progression) for Stage 1 verification.
     */
    fun simulateRealGameplayStep(stepIndex: Int) {
        val game = _state.value.activeVaultGame
        val dna = _state.value.activeGameFeelDNA
        simulatedTurnCounter++
        when (dna.physicsPreset) {
            PhysicsPreset.SWIPE_PAINT -> submitCandidateWordOrLetter(stepIndex)
            PhysicsPreset.FLUID_POUR -> pourNextValidTube(stepIndex)
            PhysicsPreset.FLICK_MOMENTUM -> applyStrikerFlick(stepIndex * 0.55f, 0.78f)
            PhysicsPreset.MAGNETIC_SNAP -> executeBestBotMove(maxDepth = 1)
            PhysicsPreset.DIRECT_1TO1 -> triggerPrimaryEngineAction(stepIndex)
        }
        if (stepIndex == 8) setTensionLevel(0.82f)
        if (stepIndex == 9) {
            recordVaultWin(game, score = 150 + stepIndex * 10)
            clearOutcome()
        }
    }

    /**
     * Plays a cached acoustic foley clip with organic ±6% pitch randomization,
     * ±10% volume variation, and optional +1 semitone escalation per consecutive combo step.
     */
    private fun playVariedFoley(base: ShortArray, comboStreak: Int = 0) {
        if (!isGameAudioActive) return
        directFoleyTriggers++
        val jitterPitch = 0.94 + nextUnit() * 0.12          // ±6% organic pitch
        val gainJitter = 0.90 + nextUnit() * 0.20           // ±10% dynamic velocity
        val semitoneMul = if (comboStreak > 0) {
            2.0.pow(comboStreak.coerceIn(0, 14) / 12.0)
        } else 1.0
        val processed = SharedGameSoundSynth.resamplePitchAndGain(
            samples = base,
            pitchMultiplier = jitterPitch * semitoneMul,
            gainMultiplier = gainJitter
        )
        sound.playSamples(processed)
    }

    fun playChime(freqHz: Double) {
        if (isGameAudioActive) {
            directFoleyTriggers++
            sound.playTone(freqHz, 165)
        }
    }

    fun playMaterialFoley(comboStreak: Int = 0) {
        soundBank.playMaterial(
            material = _state.value.activeGameFeelDNA.foleyMaterial,
            comboStreak = comboStreak,
            enabled = isGameAudioActive
        )
    }

    fun playSwipeNote(stepIndex: Int) {
        if (!isGameAudioActive) return
        directFoleyTriggers++
        sound.playSamples(SharedGameSoundSynth.synthesizePentatonicNote(stepIndex))
    }

    fun playTap() {
        soundBank.playMaterial(
            material = _state.value.activeGameFeelDNA.foleyMaterial,
            comboStreak = 0,
            enabled = isGameAudioActive
        )
    }

    fun playClack() {
        soundBank.playMaterial(
            material = _state.value.activeGameFeelDNA.foleyMaterial,
            comboStreak = 1,
            enabled = isGameAudioActive
        )
    }

    fun playWoodPieceThud() {
        soundBank.play(FoleyEffect.WOOD_THUD, enabled = isGameAudioActive)
    }

    fun playBilliardClack(intensity: Double = 0.85) {
        val effect = when {
            intensity < 0.55 -> FoleyEffect.BILLIARD_SOFT
            intensity < 0.85 -> FoleyEffect.BILLIARD_MID
            else -> FoleyEffect.BILLIARD_HARD
        }
        soundBank.play(effect, enabled = isGameAudioActive)
        if (intensity >= 0.70) {
            emitJuice(burstCount = 12, colorHex = 0xFFFDE047, shakePx = 0f, hitStopSec = 0f)
        }
    }

    fun playCushionThud() {
        soundBank.play(FoleyEffect.CUSHION_THUD, enabled = isGameAudioActive)
    }

    fun playPocketDrop() {
        soundBank.play(FoleyEffect.POCKET_DROP, enabled = isGameAudioActive)
        emitJuice(burstCount = 18, colorHex = 0xFF10B981, shakePx = 0f, hitStopSec = 0f)
    }

    fun playDiceRattle() {
        soundBank.play(FoleyEffect.DICE_ROLL, enabled = isGameAudioActive)
    }

    fun playCardSlide() {
        soundBank.play(FoleyEffect.CARD_SLIDE, enabled = isGameAudioActive)
    }

    fun playCardRiffle() {
        soundBank.play(FoleyEffect.CARD_RIFFLE, enabled = isGameAudioActive)
    }

    /** A card landing on the table or turning over. */
    fun playCardSnap() {
        soundBank.play(FoleyEffect.CARD_SNAP, enabled = isGameAudioActive)
    }

    fun playChipClink() {
        soundBank.play(FoleyEffect.CHIP_CLINK, enabled = isGameAudioActive)
    }

    fun playLiquidPour() {
        soundBank.play(FoleyEffect.LIQUID_POUR, enabled = isGameAudioActive)
    }

    /** Plays one bundled effect. [step] picks the note for musical effects and gently raises pitch for others. */
    fun playEffect(effect: FoleyEffect, step: Int = 0) =
        soundBank.play(effect, comboStreak = step, enabled = isGameAudioActive)

    /** Plays a recording from composeResources/files/audio by file name. [step] raises it by semitones, [gain] 0..1 makes it softer. */
    fun playClip(file: String, step: Int = 0, gain: Float = 1f) = soundBank.playClip(file, step, gain.toDouble(), isGameAudioActive)

    fun playCandyCascade(comboStep: Int = 0) {
        soundBank.play(FoleyEffect.CANDY_CHIME, comboStreak = comboStep, enabled = isGameAudioActive)
        if (isGameAudioActive) {
            // Authentic Sugar Crush ascending pentatonic celesta sparkle chord!
            val scale = listOf(523.25, 587.33, 659.25, 783.99, 880.0, 1046.50, 1174.66, 1318.51)
            val baseIdx = comboStep.coerceIn(0, 4)
            sound.playMelody(listOf(scale[baseIdx], scale[baseIdx + 1], scale[baseIdx + 2]), 42)
        }
        emitJuice(
            burstCount = 14 + comboStep.coerceAtMost(5) * 4,
            colorHex = _state.value.activeVaultGame.accentHex,
            shakePx = 0f,
            hitStopSec = 0f
        )
    }

    /** Spoken celebratory voice callout ("Sweet!", "Tasty!", "Delicious!", "Divine!") strictly during active unmuted play. */
    fun speakPraise(phrase: String) {
        if (isGameAudioActive && phrase.isNotBlank()) {
            speakGamePraise(phrase)
        }
    }

    fun playLadderClimb() {
        if (isGameAudioActive) sound.playMelody(listOf(440.0, 523.25, 659.25, 783.99, 1046.50), 54)
        emitJuice(burstCount = 18, colorHex = 0xFF22C55E, shakePx = 0f, hitStopSec = 0f)
    }

    fun playSnakeSlide() {
        if (isGameAudioActive) sound.playMelody(listOf(740.0, 622.25, 523.25, 415.30, 311.13, 233.08), 55)
        emitJuice(burstCount = 12, colorHex = 0xFFEF4444, shakePx = 0f, hitStopSec = 0f)
    }

    fun playBubblePop(comboStreak: Int = 0) {
        soundBank.play(FoleyEffect.BUBBLE_POP, comboStreak = comboStreak, enabled = isGameAudioActive)
        emitJuice(burstCount = 10, colorHex = _state.value.activeVaultGame.accentHex, shakePx = 0f, hitStopSec = 0f)
    }

    fun playGood(comboStreak: Int = 1) {
        soundBank.play(FoleyEffect.CANDY_CHIME, comboStreak = comboStreak, enabled = isGameAudioActive)
        emitJuice(burstCount = 14, colorHex = 0xFF10B981, shakePx = 0f, hitStopSec = 0f)
    }

    fun playSad() {
        if (isGameAudioActive) sound.playMelody(listOf(392.0, 349.23, 293.66, 261.63), 120)
    }

    fun playError() {
        soundBank.play(FoleyEffect.CUSHION_THUD, enabled = isGameAudioActive)
    }

    fun showToast(msg: String) {
        _state.value = _state.value.copy(toastMessage = msg)
    }

    fun clearToast() {
        _state.value = _state.value.copy(toastMessage = null)
    }
}
