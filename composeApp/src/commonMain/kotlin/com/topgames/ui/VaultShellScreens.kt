package com.topgames.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.*
import kotlinx.coroutines.delay

/** Games laid out for the whole width themselves, without the soft panel around them on wide screens. */
private val VaultGame.fillsScreen get() = id in RebuiltGames

/** The app: one screen at a time, plus short messages that slide in at the bottom. */
@Composable
fun TopOfflineGamesApp(
    store: TopGamesStore,
    autoAdvanceSplash: Boolean = true,
    initialOnboardingPage: Int = 0,
    /** Told whether the clock and battery at the top should be drawn light, so they stay readable. */
    onLightBarIcons: (Boolean) -> Unit = {}
) {
    val state by store.state.collectAsState()
    val place = remember { HomePlace() }
    Look.dark = when (state.config.brightnessId) { "light" -> false; "dark" -> true; else -> isSystemInDarkTheme() }
    val sky = Sky.now()

    val lightIcons = when (state.currentScreen) {
        VaultScreen.ONBOARDING -> false
        else -> sky.isDark
    }
    LaunchedEffect(lightIcons) { onLightBarIcons(lightIcons) }
    LaunchedEffect(state.toastMessage) {
        if (state.toastMessage != null) { delay(2000L); store.clearToast() }
    }

    val haptics = androidx.compose.ui.platform.LocalHapticFeedback
    val hardware = haptics.current
    val silent = remember { object : androidx.compose.ui.hapticfeedback.HapticFeedback {
        override fun performHapticFeedback(hapticFeedbackType: androidx.compose.ui.hapticfeedback.HapticFeedbackType) = Unit
    } }
    MaterialTheme(colorScheme = Look.scheme) {
        Surface(Modifier.fillMaxSize(), color = sky.top, contentColor = Look.Ink) {
            Box(Modifier.fillMaxSize()) {
                AnimatedContent(
                    targetState = state.currentScreen,
                    transitionSpec = { if (state.config.reduceMotion) EnterTransition.None togetherWith ExitTransition.None else (fadeIn(tween(220)) + scaleIn(tween(260, easing = FastOutSlowInEasing), initialScale = .97f)) togetherWith fadeOut(tween(140)) },
                    label = "screen"
                ) { screen ->
                    when (screen) {
                        VaultScreen.SPLASH -> SplashScreen(sky, autoAdvanceSplash, store::finishSplash)
                        VaultScreen.ONBOARDING -> WelcomeScreen(initialOnboardingPage, store::completeOnboarding)
                        VaultScreen.HOME -> HomeScreen(state, store, place)
                        VaultScreen.GAME -> CompositionLocalProvider(haptics provides if (state.config.hapticsEnabled) hardware else silent) {
                            TopOfflineGamesTheme { GameHost(state, store) }
                        }
                        VaultScreen.SETTINGS -> SettingsScreen(state, store)
                        VaultScreen.PAYWALL -> OwnItScreen(state, store)
                        VaultScreen.TROPHY_VAULT -> TrophyScreen(state, store)
                        VaultScreen.PARENT -> ParentScreen(state, store)
                    }
                }
                // Keeps its words while it fades away.
                var words by remember { mutableStateOf("") }
                state.toastMessage?.let { words = it }
                AnimatedVisibility(
                    state.toastMessage != null, enter = fadeIn() + slideInVertically { it }, exit = fadeOut(),
                    modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = if (state.currentScreen == VaultScreen.HOME) 100.dp else 20.dp)
                ) {
                    Surface(shape = RoundedCornerShape(22.dp), color = Look.Ink, contentColor = Look.Cream, shadowElevation = 8.dp) {
                        Text(words, Modifier.padding(horizontal = 20.dp, vertical = 13.dp), fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun GameHost(state: TopGamesUiState, store: TopGamesStore) {
    val game = state.activeVaultGame
    val stats = store.statsFor(game)
    val bot = BotSkillLevel.fromId(state.config.botSkillId)
    val scene = remember(game.id, state.config.worldId, Look.dark) { Scene.forGame(game.id, state.config.worldId, Look.dark) }
    // The picture guide opens by itself once per game, and always from the "?" button.
    var guide by remember(game.id) { mutableStateOf(game.id !in state.config.seenGuides) }
    var askNew by remember(game.id) { mutableStateOf(false) }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 820.dp
        val stage: @Composable BoxScope.() -> Unit = {
            Column(Modifier.fillMaxSize()) {
                GameHeader(
                    game = game, bot = bot,
                    place = if (!state.dailyModeActive && game.id in state.config.endlessGames) "Endless" else "Level ${state.activeOutcome?.takeIf { it.kind == OutcomeKind.WIN }?.levelCleared ?: stats.currentLevel}",
                    musicOn = store.isMusicOn(game.id), soundOn = store.isSoundOn(game.id), wide = wide,
                    onBack = store::openHome, onBot = { store.setBotSkill(BotSkillLevel.entries[(bot.ordinal + 1) % BotSkillLevel.entries.size]) },
                    onMusic = { store.toggleGameMusic(game) }, onSound = { store.toggleGameSound(game) }, onHelp = { guide = true },
                    onNewGame = { askNew = true }
                )
                Box(Modifier.fillMaxWidth().weight(1f).navigationBarsPadding(), contentAlignment = Alignment.TopCenter) {
                    val content: @Composable () -> Unit = {
                        GlobalUnityGameJuiceWrapper(game = game, store = store) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                                key(game.id, state.gameSessionKey) { RenderVaultGame(game = game, state = state, store = store) }
                            }
                        }
                    }
                    if (wide && !game.fillsScreen) Surface(
                        Modifier.padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 16.dp).widthIn(max = 1100.dp).fillMaxSize(),
                        shape = RoundedCornerShape(28.dp), color = (if (Look.dark) Color.Black.copy(alpha = .20f) else Color.White.copy(alpha = .38f)), contentColor = MaterialTheme.colorScheme.onSurface
                    ) { content() } else content()
                }
            }
        }
        CompositionLocalProvider(LocalGameFeelDNA provides state.activeGameFeelDNA) {
            WorldStage(scene, state.config.movingWorlds && !state.config.reduceMotion, content = stage)
        }

        state.activeOutcome?.let { outcome ->
            ResultCard(
                game, outcome, stats.bestScore, reduceMotion = state.config.reduceMotion,
                onNext = { store.advanceToNextLevel(game) }, onAgain = { store.replayActiveGame(game) },
                onShare = if (state.config.kidsSafeModeEnabled) null else ({ store.challengeFriendSeed(game) }), onHome = store::openHome,
                onStar = { i -> store.playEffect(FoleyEffect.SUGAR_POP, i * 2 + 1) }
            )
        }
        if (askNew) NewGameAsk(onKeep = { askNew = false }) { askNew = false; store.startNewGame(game) }
        if (guide) GameGuide(game, firstTime = game.id !in state.config.seenGuides) { guide = false; store.markGuideSeen(game.id) }
    }
}

/** Asked before the "New game" button throws away the game in progress. */
@Composable
private fun NewGameAsk(onKeep: () -> Unit, onNew: () -> Unit) {
    AlertDialog(
        onDismissRequest = onKeep, containerColor = Look.Cream, titleContentColor = Look.Ink, textContentColor = Look.Ink,
        title = { Text("Start a new game?", fontSize = 22.sp, fontWeight = FontWeight.Black) },
        text = { Text("The game you are playing now will end. Your levels, best scores and settings stay.", fontSize = 16.sp, lineHeight = 22.sp) },
        confirmButton = { LookButton("New game", height = 46.dp, onClick = onNew) },
        dismissButton = { TextButton(onKeep) { Text("Keep playing", fontSize = 15.sp, fontWeight = FontWeight.Bold) } }
    )
}
