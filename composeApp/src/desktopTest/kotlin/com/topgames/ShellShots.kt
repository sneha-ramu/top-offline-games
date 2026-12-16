package com.topgames

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import com.topgames.core.*
import com.topgames.ui.TopOfflineGamesApp
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.*

/** Pictures of every screen around the games, on a phone and on a desktop. Set SHOTS=dir to keep them. */
class ShellShots {
    private fun fresh(hour: Int = 18) = run {
        DesktopVaultTestControl.inMemoryOnlyForTests = true
        DesktopVaultTestControl.muteAudioForTests = true
        DesktopVaultTestControl.clearMemory()
        DesktopVaultTestControl.fixedHour = hour
        TopGamesStore()
    }
    private fun home(hour: Int = 18) = fresh(hour).also { it.finishSplash(); it.completeOnboarding(); it.setBrightness(if (hour in 6..17) "light" else "dark"); it.clearToast() }

    private fun shoot(name: String, s: TopGamesStore, w: Int, h: Int, d: Float, ms: Int = 900, page: Int = 0) {
        val dir = System.getenv("SHOTS") ?: return
        val scene = ImageComposeScene(w, h, Density(d)) { TopOfflineGamesApp(s, autoAdvanceSplash = false, initialOnboardingPage = page) }
        var now = 0L
        repeat(ms / 16) { now += 16_000_000L; scene.render(now).close(); Thread.sleep(2) }
        File(dir, "$name.png").writeBytes(scene.render(now).encodeToData(EncodedImageFormat.PNG)!!.bytes)
        scene.close()
    }
    private fun phone(n: String, s: TopGamesStore, ms: Int = 900, page: Int = 0) = shoot("p_$n", s, 1080, 2340, 2.75f, ms, page)
    private fun desk(n: String, s: TopGamesStore, ms: Int = 900) = shoot("d_$n", s, 1440, 900, 1f, ms)

    @AfterTest fun reset() { DesktopVaultTestControl.fixedHour = null }

    @Test fun screens() {
        phone("splash", fresh(8))
        for (i in 0..2) phone("welcome$i", fresh().also { it.finishSplash() }, page = i)
        for ((n, h) in listOf("morning" to 7, "day" to 13, "dusk" to 18, "night" to 23)) phone("home_$n", home(h))
        desk("home_day", home(13)); desk("home_dusk", home(18))
        val waiting = home(13).also { it.markGuideSeen("gem_crush"); it.openGame(GameId.GEM_CRUSH); it.saveGameJson("gem_crush", it.state.value.gameSessionKey, "{}"); it.openHome() }
        phone("home_waiting", waiting); desk("home_waiting", waiting)
        DesktopVaultTestControl.clearMemory()
        LocalVaultStorage().saveConfigJson("""{"dailyStreak":3,"lastPlayedEpochDay":${currentEpochDay()},"hasSeenOnboarding":true,"audioPrefsVersion":2}""")
        val streak = TopGamesStore().also { it.finishSplash(); it.completeOnboarding() }
        phone("home_streak", streak); desk("home_streak", streak); shoot("s_home_streak", streak, 720, 1280, 2.2f)
        phone("kids", home(13).also { it.setKidsSafeMode(true); it.clearToast() })
        phone("settings", home(18).also { it.openSettings() }); desk("settings", home(13).also { it.openSettings() })
        phone("trophies", home(23).also { it.openTrophyVault() }); phone("own", home(8).also { it.openPaywall() })
        phone("guide", home().also { it.openGame(GameId.GEM_CRUSH) }, 2100); desk("guide", home().also { it.openGame(GameId.GEM_CRUSH) }, 1500)
        for (g in listOf(GameId.CHESS_BOT, GameId.KLONDIKE_SOLITAIRE, GameId.BLOCK_CLEAR, GameId.POOL_8_BALL)) { phone("g_${g.id}", home().also { it.openGame(g) }); desk("g_${g.id}", home().also { it.openGame(g) }) }
        phone("loss", home().also { it.openGame(GameId.CHESS_BOT); it.recordLoss(GameId.CHESS_BOT, "Checkmate", "The computer won this one.") }, 1500)
    }

    @Test fun soundSwitchesWorkForOneGameAndForAll() {
        val s = home(); val sugar = GameCatalog500.fromLegacy(GameId.GEM_CRUSH); val chess = GameCatalog500.fromLegacy(GameId.CHESS_BOT)
        s.openVaultGame(sugar)
        s.toggleGameMusic(); assertTrue(s.isMusicOn(sugar.id)); assertFalse(s.isMusicOn(chess.id), "only this game changes")
        s.toggleGameSound(); assertFalse(s.isSoundOn(sugar.id)); assertTrue(s.isSoundOn(chess.id))
        assertNotNull(s.activeGameMusicProfile, "music plays in this game")
        s.openVaultGame(chess); assertNull(s.activeGameMusicProfile, "and not in the next one")
        s.toggleMusic(); assertTrue(s.isMusicOn(chess.id))
        s.openVaultGame(sugar); s.toggleGameMusic(); s.openVaultGame(chess); s.toggleMusic()
        assertFalse(s.isMusicOn(sugar.id)); assertFalse(s.isMusicOn(chess.id), "the switch for the whole app silences everything")
        s.toggleSound(); assertFalse(s.isSoundOn(chess.id)); assertFalse(s.isSoundOn(sugar.id))
        val again = TopGamesStore(); assertFalse(again.isSoundOn(chess.id), "choices survive a restart")
    }

    @Test fun guideOpensOnceOnly() {
        val s = home(); assertFalse("gem_crush" in s.state.value.config.seenGuides)
        s.markGuideSeen("gem_crush"); s.markGuideSeen("gem_crush")
        assertEquals(listOf("gem_crush"), TopGamesStore().state.value.config.seenGuides)
    }
}

/** Every cover on one sheet. */
class CoverShots {
    @Test fun sheet() {
        val dir = System.getenv("SHOTS") ?: return
        val games = GameCatalog500.uniqueGames
        for ((n, part) in games.chunked(72).withIndex()) {
            val scene = ImageComposeScene(1980, 1290, Density(1f)) { com.topgames.ui.CoverSheet(part) }
            File(dir, "covers_$n.png").writeBytes(scene.render(16_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes); scene.close()
        }
    }
}
