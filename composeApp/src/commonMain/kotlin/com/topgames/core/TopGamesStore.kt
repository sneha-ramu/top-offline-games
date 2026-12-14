package com.topgames.core

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

expect class LocalVaultStorage() {
    fun loadConfigJson(): String?
    fun saveConfigJson(json: String)
}

expect class VaultSoundEngine() {
    fun playTone(freqHz: Double, durationMs: Int = 95)
    fun playMelody(freqsHz: List<Double>, stepMs: Int = 85)
    fun playWin()
    fun startAmbientMusic()
    fun startGameMusic(profile: GameMusicProfile)
    fun stopAmbientMusic()
}

expect fun currentEpochDay(): Long
expect fun currentEpochMillis(): Long

enum class VaultScreen {
    SPLASH, ONBOARDING, HOME, GAME, SETTINGS, PAYWALL
}

enum class OutcomeKind {
    WIN, LOSS, DRAW
}

data class GameOutcomeBanner(
    val id: Long,
    val kind: OutcomeKind,
    val title: String,
    val subtitle: String
)

data class TopGamesUiState(
    val config: TopGamesConfig = TopGamesConfig(),
    val currentScreen: VaultScreen = VaultScreen.SPLASH,
    val activeTab: VaultTab = VaultTab.HOME,
    val activeGame: GameId = GameId.CHESS_BOT,
    val activeVaultGame: VaultGame = GameCatalog500.fromLegacy(GameId.CHESS_BOT),
    val dailyModeActive: Boolean = false,
    val toastMessage: String? = null,
    val activeOutcome: GameOutcomeBanner? = null
)

class TopGamesStore(
    private val storage: LocalVaultStorage = LocalVaultStorage(),
    private val sound: VaultSoundEngine = VaultSoundEngine()
) {
    companion object {
        const val LIFETIME_PRICE = "£4.99"
        const val PRODUCT_ID = "topofflinegames_pro_lifetime"
    }

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val _state = MutableStateFlow(TopGamesUiState(config = loadInitialConfig()))
    val state: StateFlow<TopGamesUiState> = _state.asStateFlow()
    private var outcomeSeq = 1L

    // Menus stay calm and silent; each game starts its own matching procedural soundtrack on launch!

    private fun loadInitialConfig(): TopGamesConfig {
        val raw = storage.loadConfigJson()
        val today = currentEpochDay()
        if (raw.isNullOrBlank()) {
            return TopGamesConfig(lastPlayedEpochDay = today, dailyStreak = 1)
        }
        val parsed = runCatching { json.decodeFromString<TopGamesConfig>(raw) }.getOrElse { TopGamesConfig() }
        val newStreak = when {
            parsed.lastPlayedEpochDay == today -> parsed.dailyStreak.coerceAtLeast(1)
            parsed.lastPlayedEpochDay == today - 1L -> parsed.dailyStreak + 1
            else -> 1
        }
        return parsed.copy(lastPlayedEpochDay = today, dailyStreak = newStreak)
    }

    private fun persist(updated: TopGamesConfig) {
        _state.value = _state.value.copy(config = updated)
        runCatching { storage.saveConfigJson(json.encodeToString(updated)) }
    }

    fun finishSplash() {
        val next = if (_state.value.config.onboardingCompleted) VaultScreen.HOME else VaultScreen.ONBOARDING
        _state.value = _state.value.copy(currentScreen = next)
    }

    fun completeOnboarding() {
        persist(_state.value.config.copy(onboardingCompleted = true))
        _state.value = _state.value.copy(currentScreen = VaultScreen.HOME)
    }

    fun selectTab(tab: VaultTab) {
        sound.stopAmbientMusic()
        _state.value = _state.value.copy(currentScreen = VaultScreen.HOME, activeTab = tab, activeOutcome = null)
    }

    fun openHome() {
        sound.stopAmbientMusic()
        _state.value = _state.value.copy(currentScreen = VaultScreen.HOME, dailyModeActive = false, activeOutcome = null)
    }

    fun openSettings() {
        sound.stopAmbientMusic()
        _state.value = _state.value.copy(currentScreen = VaultScreen.SETTINGS, activeOutcome = null)
    }

    fun openPaywall() {
        sound.stopAmbientMusic()
        _state.value = _state.value.copy(currentScreen = VaultScreen.PAYWALL, activeOutcome = null)
    }

    fun openGame(game: GameId, dailyChallenge: Boolean = false) {
        openVaultGame(GameCatalog500.fromLegacy(game), dailyChallenge)
    }

    fun openVaultGame(game: VaultGame, dailyChallenge: Boolean = false) {
        val cfg = _state.value.config
        val updatedRecents = (listOf(game.id) + cfg.recentGameIds.filterNot { it == game.id }).take(12)
        val prev = cfg.statsByGame[game.id] ?: GameStats()
        val updatedStats = cfg.statsByGame + (game.id to prev.copy(playedCount = prev.playedCount + 1))
        persist(cfg.copy(recentGameIds = updatedRecents, statsByGame = updatedStats))
        _state.value = _state.value.copy(
            currentScreen = VaultScreen.GAME,
            activeGame = game.legacyGameId ?: _state.value.activeGame,
            activeVaultGame = game,
            dailyModeActive = dailyChallenge,
            activeOutcome = null
        )
        if (_state.value.config.musicEnabled) {
            sound.startGameMusic(game.musicProfile)
        } else {
            sound.stopAmbientMusic()
        }
    }

    fun toggleFavorite(game: GameId) = toggleFavoriteGame(GameCatalog500.fromLegacy(game))

    fun toggleFavoriteGame(game: VaultGame) {
        val cfg = _state.value.config
        val favs = if (game.id in cfg.favoriteGameIds) cfg.favoriteGameIds - game.id else cfg.favoriteGameIds + game.id
        persist(cfg.copy(favoriteGameIds = favs))
        showToast(if (game.id in favs) "Pinned ${game.title} to Favorites" else "Removed ${game.title} from Favorites")
    }

    fun recordWin(game: GameId, score: Int = 100, message: String? = null) =
        recordVaultWin(GameCatalog500.fromLegacy(game), score, message)

    fun recordVaultWin(game: VaultGame, score: Int = 100, message: String? = null) {
        if (_state.value.config.soundEnabled) sound.playWin()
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
            activeOutcome = GameOutcomeBanner(
                id = outcomeSeq++,
                kind = OutcomeKind.WIN,
                title = title,
                subtitle = "Lv.${updatedGame.currentLevel} • +$score pts • Tap anywhere to dismiss"
            )
        )
    }

    fun recordLoss(game: GameId, title: String = "Thinking Bot Wins!", subtitle: String = "Tough match — ready for a rematch?") =
        recordVaultLoss(GameCatalog500.fromLegacy(game), title, subtitle)

    fun recordVaultLoss(game: VaultGame, title: String = "Thinking Bot Wins!", subtitle: String = "Tough match — ready for a rematch?") {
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

    fun recordDraw(game: GameId, title: String = "It's a Draw!", subtitle: String = "Evenly matched — tap New Game to play again.") =
        recordVaultDraw(GameCatalog500.fromLegacy(game), title, subtitle)

    fun recordVaultDraw(game: VaultGame, title: String = "It's a Draw!", subtitle: String = "Evenly matched — tap New Game to play again.") {
        if (_state.value.config.soundEnabled) sound.playMelody(listOf(440.0, 440.0), 80)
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
        return List(4) { i -> dailyPool[(day + i * 3) % dailyPool.size] }.distinct()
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

    fun setBotSkill(skill: BotSkillLevel) {
        persist(_state.value.config.copy(botSkillId = skill.id))
        showToast("Thinking Bot: ${skill.label} (${skill.eloTag})")
    }

    fun toggleMusic() {
        val next = !_state.value.config.musicEnabled
        persist(_state.value.config.copy(musicEnabled = next))
        if (next && _state.value.currentScreen == VaultScreen.GAME) {
            sound.startGameMusic(_state.value.activeVaultGame.musicProfile)
        } else {
            sound.stopAmbientMusic()
        }
        showToast(if (next) "Game Music On (${_state.value.activeVaultGame.musicProfile.label})" else "Game Music Muted")
    }

    fun toggleSound() {
        val next = !_state.value.config.soundEnabled
        persist(_state.value.config.copy(soundEnabled = next))
        showToast(if (next) "Game Sound FX On" else "Game Sound FX Muted")
    }

    fun toggleHaptics() {
        val next = !_state.value.config.hapticsEnabled
        persist(_state.value.config.copy(hapticsEnabled = next))
    }

    fun setKidsSafeMode(enabled: Boolean) {
        sound.stopAmbientMusic()
        persist(_state.value.config.copy(kidsSafeModeEnabled = enabled))
        _state.value = _state.value.copy(
            currentScreen = VaultScreen.HOME,
            activeTab = VaultTab.HOME,
            activeOutcome = null
        )
        showToast(if (enabled) "Kids Safe Mode Active (Parent Lock On)" else "Full ${GameCatalog500.allGames.size}-Game Vault Unlocked")
    }

    fun playChime(freqHz: Double) {
        if (_state.value.config.soundEnabled) sound.playTone(freqHz, 165)
    }

    fun playTap() {
        // Soft, quiet tactile cue only when used inside games (never on tabs/navigation)
        if (_state.value.config.soundEnabled) sound.playTone(460.0, 32)
    }

    fun playClack() {
        if (_state.value.config.soundEnabled) sound.playTone(310.0, 50)
    }

    fun playDiceRattle() {
        if (_state.value.config.soundEnabled) sound.playMelody(listOf(520.0, 390.0, 610.0, 440.0, 560.0), 40)
    }

    fun playCardSlide() {
        if (_state.value.config.soundEnabled) sound.playMelody(listOf(340.0, 620.0), 34)
    }

    fun playLadderClimb() {
        if (_state.value.config.soundEnabled) sound.playMelody(listOf(440.0, 523.25, 659.25, 783.99, 1046.50), 54)
    }

    fun playSnakeSlide() {
        if (_state.value.config.soundEnabled) sound.playMelody(listOf(740.0, 622.25, 523.25, 415.30, 311.13, 233.08), 55)
    }

    fun playBubblePop() {
        if (_state.value.config.soundEnabled) sound.playMelody(listOf(480.0, 880.0), 42)
    }

    fun playGood() {
        if (_state.value.config.soundEnabled) sound.playMelody(listOf(523.25, 659.25), 70)
    }

    fun playSad() {
        if (_state.value.config.soundEnabled) sound.playMelody(listOf(392.0, 349.23, 293.66, 261.63), 120)
    }

    fun playError() {
        if (_state.value.config.soundEnabled) sound.playTone(195.0, 100)
    }

    fun showToast(msg: String) {
        _state.value = _state.value.copy(toastMessage = msg)
    }

    fun clearToast() {
        _state.value = _state.value.copy(toastMessage = null)
    }
}
