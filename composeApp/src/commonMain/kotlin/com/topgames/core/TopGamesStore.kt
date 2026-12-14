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
}

expect fun currentEpochDay(): Long
expect fun currentEpochMillis(): Long

enum class VaultScreen {
    SPLASH, ONBOARDING, HOME, GAME, SETTINGS, PAYWALL
}

data class TopGamesUiState(
    val config: TopGamesConfig = TopGamesConfig(),
    val currentScreen: VaultScreen = VaultScreen.SPLASH,
    val activeTab: VaultTab = VaultTab.HOME,
    val activeGame: GameId = GameId.CHESS_BOT,
    val dailyModeActive: Boolean = false,
    val toastMessage: String? = null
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
        playTap()
        _state.value = _state.value.copy(currentScreen = VaultScreen.HOME, activeTab = tab)
    }

    fun openHome() {
        playTap()
        _state.value = _state.value.copy(currentScreen = VaultScreen.HOME, dailyModeActive = false)
    }

    fun openSettings() {
        playTap()
        _state.value = _state.value.copy(currentScreen = VaultScreen.SETTINGS)
    }

    fun openPaywall() {
        playTap()
        _state.value = _state.value.copy(currentScreen = VaultScreen.PAYWALL)
    }

    fun openGame(game: GameId, dailyChallenge: Boolean = false) {
        playTap()
        val cfg = _state.value.config
        val updatedRecents = (listOf(game.id) + cfg.recentGameIds.filterNot { it == game.id }).take(8)
        val prev = cfg.statsByGame[game.id] ?: GameStats()
        val updatedStats = cfg.statsByGame + (game.id to prev.copy(playedCount = prev.playedCount + 1))
        persist(cfg.copy(recentGameIds = updatedRecents, statsByGame = updatedStats))
        _state.value = _state.value.copy(
            currentScreen = VaultScreen.GAME,
            activeGame = game,
            dailyModeActive = dailyChallenge
        )
    }

    fun toggleFavorite(game: GameId) {
        playTap()
        val cfg = _state.value.config
        val favs = if (game.id in cfg.favoriteGameIds) cfg.favoriteGameIds - game.id else cfg.favoriteGameIds + game.id
        persist(cfg.copy(favoriteGameIds = favs))
        showToast(if (game.id in favs) "Pinned ${game.title} to Favorites" else "Removed ${game.title} from Favorites")
    }

    fun recordWin(game: GameId, score: Int = 100, message: String? = null) {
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
        showToast(message ?: "${game.title} Cleared! Lv.${updatedGame.currentLevel} • +$score pts")
    }

    fun updateBestScore(game: GameId, score: Int) {
        val cfg = _state.value.config
        val prev = cfg.statsByGame[game.id] ?: GameStats()
        if (score > prev.bestScore) {
            persist(cfg.copy(statsByGame = cfg.statsByGame + (game.id to prev.copy(bestScore = score))))
        }
    }

    fun statsFor(game: GameId): GameStats = _state.value.config.statsByGame[game.id] ?: GameStats()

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
        playTap()
        persist(_state.value.config.copy(themeModeId = mode.id))
        showToast("Theme: ${mode.label}")
    }

    fun cycleThemeMode() {
        val modes = VaultThemeMode.entries
        val cur = VaultThemeMode.fromId(_state.value.config.themeModeId)
        setThemeMode(modes[(modes.indexOf(cur) + 1) % modes.size])
    }

    fun setBotSkill(skill: BotSkillLevel) {
        playTap()
        persist(_state.value.config.copy(botSkillId = skill.id))
        showToast("Thinking Bot: ${skill.label} (${skill.eloTag})")
    }

    fun toggleSound() {
        val next = !_state.value.config.soundEnabled
        persist(_state.value.config.copy(soundEnabled = next))
        if (next) sound.playTone(587.33, 80)
        showToast(if (next) "Tactile Sound On" else "Sound Muted")
    }

    fun toggleHaptics() {
        val next = !_state.value.config.hapticsEnabled
        persist(_state.value.config.copy(hapticsEnabled = next))
    }

    fun playTap() {
        if (_state.value.config.soundEnabled) sound.playTone(523.25, 45)
    }

    fun playClack() {
        if (_state.value.config.soundEnabled) sound.playTone(310.0, 55)
    }

    fun playGood() {
        if (_state.value.config.soundEnabled) sound.playMelody(listOf(523.25, 659.25), 70)
    }

    fun playError() {
        if (_state.value.config.soundEnabled) sound.playTone(195.0, 110)
    }

    fun showToast(msg: String) {
        _state.value = _state.value.copy(toastMessage = msg)
    }

    fun clearToast() {
        _state.value = _state.value.copy(toastMessage = null)
    }
}
